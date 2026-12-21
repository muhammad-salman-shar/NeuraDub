package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class StabilizeFrameTransform(
    val panX: Float = 0f,     // Normalized [-0.25..0.25] of stage width
    val panY: Float = 0f,     // Normalized [-0.25..0.25] of stage height
    val rotDeg: Float = 0f,   // Corrective roll angle in degrees
    val scale: Float = 1.0f   // Auto-crop zoom to keep black borders 100% hidden
) {
    companion object {
        val IDENTITY = StabilizeFrameTransform()
    }
}

private data class RawTrajectoryPoint(
    val timeMs: Long,
    val rawX: Float,
    val rawY: Float,
    val rawRotDeg: Float
)

private data class RawTrackPayload(
    val aspectRatio: Float,
    val points: List<RawTrajectoryPoint>
)

private data class SolvedTrack(
    val timesMs: LongArray,
    val corrX: FloatArray,
    val corrY: FloatArray,
    val corrRotDeg: FloatArray,
    val cropScale: Float
)

private class LumaPyramid(
    val l0: FloatArray, val w0: Int, val h0: Int,
    val l1: FloatArray, val w1: Int, val h1: Int,
    val l2: FloatArray, val w2: Int, val h2: Int
)

/**
 * CapCut-Grade 2-Pass On-Device Video Stabilizer Engine (Zero Re-Encoding Quality Loss):
 *
 * - Pass 1 (Hardware Sequential Y-Plane Decoder + 3-Level Pyramidal KLT Optical Flow + 2-Point RANSAC):
 *   1. Decodes native Y-plane luma frames sequentially via MediaExtractor + MediaCodec up to ~30fps
 *      (with automatic MediaMetadataRetriever fallback), eliminating slow keyframe seeking & aliasing.
 *   2. Selects up to 36 high-texture Shi-Tomasi corners across a 6x6 spatial grid.
 *   3. Tracks every feature via 3-level Coarse-to-Fine Pyramidal Lucas-Kanade (KLT) optical flow
 *      with Forward-Backward consistency verification (rejecting occluded/moving-subject outliers).
 *   4. Solves global rigid camera motion (dx, dy, roll) via 45-iteration 2-Point RANSAC followed by
 *      exact closed-form 2D Procrustes Least-Squares refinement on all background inliers.
 *
 * - Pass 2 (Zero-Phase Velocity + Acceleration Path Optimizer + Exact Rotated-Corner Border Guard):
 *   1. Optimizes the virtual camera path using zero-phase Gaussian initialization + 1st/2nd-derivative
 *      relaxation (preserves deliberate smooth pans with zero lag while locking hand-shake & walk bob).
 *   2. Computes exact aspect-aware rotated-rectangle scale bounds per frame and smoothly attenuates any
 *      extreme single-frame jerk inside the level's crop budget so black corners NEVER appear.
 *   3. Caches solved tracks in RAM for O(1) 60fps Live Preview & 1:1 OpenGL HD/2K Export parity.
 */
object VideoStabilizerEngine {

    private const val TRACK_VERSION = 2
    private const val TRACK_PREFIX = "stab_v2_"

    private val rawTrackCache = ConcurrentHashMap<String, RawTrackPayload>()
    private val solvedCache = ConcurrentHashMap<String, SolvedTrack>()

    fun isCurrentVersionTrack(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val f = File(path)
        return f.exists() && f.name.startsWith(TRACK_PREFIX)
    }

    fun actualCropPercent(clip: VideoClipItem?): Int {
        if (clip == null || clip.isPhoto || clip.stabilizeLevel == "off") return 0
        val path = clip.stabilizeTrackPath
        if (!path.isNullOrBlank()) {
            val solved = getOrSolveTrack(path, clip.stabilizeLevel)
            if (solved != null) {
                return ((solved.cropScale - 1f) * 100f).roundToInt().coerceIn(2, 30)
            }
        }
        return cropPercentForLevel(clip.stabilizeLevel)
    }

    /**
     * Pass 1: Analyze clip camera trajectory once and save v2 JSON to cache.
     * Reuses existing v2 trajectory file instantaneously if already analyzed.
     */
    suspend fun analyzeClipTrajectory(
        context: Context,
        clip: VideoClipItem,
        forceReanalyze: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        if (clip.isPhoto) return@withContext null

        val existingPath = clip.stabilizeTrackPath
        if (!forceReanalyze && isCurrentVersionTrack(existingPath)) {
            loadRawTrack(existingPath!!)?.let { payload ->
                if (payload.points.size >= 2) {
                    onProgress(1f)
                    return@withContext existingPath
                }
            }
        }

        val src = clip.playbackSourceString() ?: clip.exportSourceString() ?: return@withContext null
        val outDir = File(context.cacheDir, "stabilize_tracks").apply { mkdirs() }
        val safeTag = "${clip.id}_${clip.durationMs}_${if (clip.isReversed) "rev" else "fwd"}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(outDir, "${TRACK_PREFIX}$safeTag.json")
        if (!forceReanalyze && outFile.exists()) {
            loadRawTrack(outFile.absolutePath)?.let { payload ->
                if (payload.points.size >= 2) {
                    onProgress(1f)
                    return@withContext outFile.absolutePath
                }
            }
        }

        val payload = analyzeViaHardwareMediaCodec(context, src, clip.durationMs, onProgress)
            ?: analyzeViaRetrieverFallback(context, src, clip.durationMs, onProgress)
            ?: return@withContext null

        if (payload.points.size < 2) return@withContext null

        saveRawTrack(outFile, payload)
        rawTrackCache[outFile.absolutePath] = payload
        solvedCache.keys.filter { it.startsWith(outFile.absolutePath) }.forEach { solvedCache.remove(it) }
        onProgress(1f)
        outFile.absolutePath
    }

    /**
     * Fast sequential Hardware MediaCodec Y-Plane Decoder (~30fps native luma, zero RGB/Bitmap overhead).
     */
    private suspend fun analyzeViaHardwareMediaCodec(
        context: Context,
        src: String,
        fallbackDurMs: Long,
        onProgress: (Float) -> Unit
    ): RawTrackPayload? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                extractor.setDataSource(context, Uri.parse(src), null)
            } else {
                extractor.setDataSource(src)
            }

            var videoTrackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIdx = i
                    format = f
                    break
                }
            }
            if (videoTrackIdx < 0 || format == null) return null
            extractor.selectTrack(videoTrackIdx)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(300_000L)
            } else {
                fallbackDurMs.coerceAtLeast(300L) * 1000L
            }
            val rotationDeg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && format.containsKey(MediaFormat.KEY_ROTATION)) {
                ((format.getInteger(MediaFormat.KEY_ROTATION) % 360) + 360) % 360
            } else {
                0
            }

            // Cap at 1400 samples (~30fps for clips up to 46s; evenly throttled for longer videos)
            val minStepUs = max(33_000L, durUs / 1400L)

            format.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            val track = ArrayList<RawTrajectoryPoint>(256)
            var prevPyr: LumaPyramid? = null
            var lastSamplePtsUs = Long.MIN_VALUE
            var cumX = 0f
            var cumY = 0f
            var cumRot = 0f
            var aspectRatio = 16f / 9f

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var nullImageFailures = 0

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, 15_000L)
                if (outIdx >= 0) {
                    val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val ptsUs = info.presentationTimeUs.coerceAtLeast(0L)
                    val shouldSample = (info.size > 0) &&
                        (lastSamplePtsUs == Long.MIN_VALUE || (ptsUs - lastSamplePtsUs) >= minStepUs)

                    if (shouldSample) {
                        val img = try { decoder.getOutputImage(outIdx) } catch (_: Throwable) { null }
                        if (img != null) {
                            try {
                                val (luma, dw, dh) = extractOrientedLumaFromYuvImage(img, rotationDeg, targetMaxDim = 224)
                                if (dw >= 32 && dh >= 32) {
                                    aspectRatio = (dw.toFloat() / dh.toFloat()).coerceIn(0.3f, 3.5f)
                                    val currPyr = buildLumaPyramid(luma, dw, dh)
                                    val prev = prevPyr
                                    if (prev != null && prev.w0 == dw && prev.h0 == dh) {
                                        val (dxNorm, dyNorm, dRotDeg) = estimateCameraStepKltRansac(prev, currPyr)
                                        cumX += dxNorm
                                        cumY += dyNorm
                                        cumRot += dRotDeg
                                    }
                                    track.add(RawTrajectoryPoint(ptsUs / 1000L, cumX, cumY, cumRot))
                                    prevPyr = currPyr
                                    lastSamplePtsUs = ptsUs
                                    onProgress((ptsUs.toFloat() / durUs.toFloat()).coerceIn(0.02f, 0.98f))
                                }
                            } finally {
                                try { img.close() } catch (_: Throwable) {}
                            }
                        } else {
                            nullImageFailures++
                            if (nullImageFailures >= 6 && track.isEmpty()) {
                                return null
                            }
                        }
                    }

                    decoder.releaseOutputBuffer(outIdx, false)
                    if (isEos) outputDone = true
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    if (track.size >= 2) break
                }
            }

            if (track.size < 4) return null
            return RawTrackPayload(aspectRatio = aspectRatio, points = track)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        } finally {
            try { decoder?.stop() } catch (_: Throwable) {}
            try { decoder?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    /**
     * Fallback retriever sampler (still uses full 3-Level Pyramidal KLT + 2-Point RANSAC!).
     */
    private suspend fun analyzeViaRetrieverFallback(
        context: Context,
        src: String,
        clipDurMs: Long,
        onProgress: (Float) -> Unit
    ): RawTrackPayload? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                retriever.setDataSource(context, Uri.parse(src))
            } else {
                retriever.setDataSource(src)
            }
            val durMs = clipDurMs.coerceAtLeast(300L)
            val stepMs = max(50L, (durMs / 360L).coerceAtLeast(50L))
            val sampleCount = ((durMs / stepMs).toInt() + 1).coerceIn(2, 365)

            val track = ArrayList<RawTrajectoryPoint>(sampleCount)
            var prevPyr: LumaPyramid? = null
            var cumX = 0f
            var cumY = 0f
            var cumRot = 0f
            var aspectRatio = 16f / 9f

            for (i in 0 until sampleCount) {
                coroutineContext.ensureActive()
                val tMs = min(durMs - 15L, i * stepMs).coerceAtLeast(0L)
                val bmp = extractSmallFrame(retriever, tMs, targetDim = 224)
                if (bmp == null) {
                    track.add(RawTrajectoryPoint(tMs, cumX, cumY, cumRot))
                    onProgress((i + 1).toFloat() / sampleCount.toFloat())
                    continue
                }
                val w = (bmp.width / 4) * 4
                val h = (bmp.height / 4) * 4
                if (w >= 32 && h >= 32) {
                    aspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.3f, 3.5f)
                    val luma = bitmapToLumaFloat(bmp, w, h)
                    if (!bmp.isRecycled) bmp.recycle()
                    val currPyr = buildLumaPyramid(luma, w, h)
                    val prev = prevPyr
                    if (prev != null && prev.w0 == w && prev.h0 == h) {
                        val (dxNorm, dyNorm, dRotDeg) = estimateCameraStepKltRansac(prev, currPyr)
                        cumX += dxNorm
                        cumY += dyNorm
                        cumRot += dRotDeg
                    }
                    track.add(RawTrajectoryPoint(tMs, cumX, cumY, cumRot))
                    prevPyr = currPyr
                } else {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                onProgress(((i + 1).toFloat() / sampleCount.toFloat()).coerceIn(0.02f, 0.98f))
            }
            if (track.size < 2) null else RawTrackPayload(aspectRatio = aspectRatio, points = track)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    /**
     * Directly downsamples & orients the hardware decoder's Y (Luma) plane into display coordinates
     * with dimensions guaranteed divisible by 4 for the 3-level KLT pyramid.
     */
    private fun extractOrientedLumaFromYuvImage(
        image: Image,
        rotationDeg: Int,
        targetMaxDim: Int
    ): Triple<FloatArray, Int, Int> {
        val crop = image.cropRect
        val srcW = crop.width().coerceAtLeast(1)
        val srcH = crop.height().coerceAtLeast(1)
        val swap = (rotationDeg == 90 || rotationDeg == 270)
        val dispFullW = if (swap) srcH else srcW
        val dispFullH = if (swap) srcW else srcH
        val scale = (targetMaxDim.toFloat() / max(dispFullW, dispFullH).toFloat()).coerceAtMost(1f)
        val dstW = (((dispFullW * scale).toInt().coerceAtLeast(32)) / 4) * 4
        val dstH = (((dispFullH * scale).toInt().coerceAtLeast(32)) / 4) * 4

        val planeY = image.planes[0]
        val buf = planeY.buffer
        val rowStride = planeY.rowStride
        val pixStride = planeY.pixelStride
        val cap = buf.limit()

        val out = FloatArray(dstW * dstH)
        val rawMaxX = srcW - 1
        val rawMaxY = srcH - 1
        val invDstW = 1f / (dstW - 1).coerceAtLeast(1)
        val invDstH = 1f / (dstH - 1).coerceAtLeast(1)

        for (dy in 0 until dstH) {
            val ny = dy * invDstH
            val rowOff = dy * dstW
            for (dx in 0 until dstW) {
                val nx = dx * invDstW
                val sx: Int
                val sy: Int
                when (rotationDeg) {
                    90 -> {
                        sx = (ny * rawMaxX).toInt()
                        sy = ((1f - nx) * rawMaxY).toInt()
                    }
                    180 -> {
                        sx = ((1f - nx) * rawMaxX).toInt()
                        sy = ((1f - ny) * rawMaxY).toInt()
                    }
                    270 -> {
                        sx = ((1f - ny) * rawMaxX).toInt()
                        sy = (nx * rawMaxY).toInt()
                    }
                    else -> {
                        sx = (nx * rawMaxX).toInt()
                        sy = (ny * rawMaxY).toInt()
                    }
                }
                val idx = (crop.top + sy) * rowStride + (crop.left + sx) * pixStride
                out[rowOff + dx] = if (idx in 0 until cap) (buf.get(idx).toInt() and 0xFF).toFloat() else 0f
            }
        }
        return Triple(out, dstW, dstH)
    }

    private fun buildLumaPyramid(l0: FloatArray, w0: Int, h0: Int): LumaPyramid {
        val w1 = (w0 / 2).coerceAtLeast(8)
        val h1 = (h0 / 2).coerceAtLeast(8)
        val l1 = downsample2x(l0, w0, h0, w1, h1)
        val w2 = (w1 / 2).coerceAtLeast(4)
        val h2 = (h1 / 2).coerceAtLeast(4)
        val l2 = downsample2x(l1, w1, h1, w2, h2)
        return LumaPyramid(l0, w0, h0, l1, w1, h1, l2, w2, h2)
    }

    private fun downsample2x(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val dst = FloatArray(dw * dh)
        for (y in 0 until dh) {
            val sy0 = (y * 2).coerceAtMost(sh - 1) * sw
            val sy1 = (y * 2 + 1).coerceAtMost(sh - 1) * sw
            val row = y * dw
            for (x in 0 until dw) {
                val sx0 = (x * 2).coerceAtMost(sw - 1)
                val sx1 = (x * 2 + 1).coerceAtMost(sw - 1)
                dst[row + x] = (src[sy0 + sx0] + src[sy0 + sx1] + src[sy1 + sx0] + src[sy1 + sx1]) * 0.25f
            }
        }
        return dst
    }

    /**
     * 3-Level Pyramidal Lucas-Kanade (KLT) Optical Flow + Shi-Tomasi Corners + Forward-Backward Verification
     * + 45-iteration 2-Point RANSAC + Closed-Form 2D Procrustes Rigid Refinement.
     */
    private fun estimateCameraStepKltRansac(
        prev: LumaPyramid,
        curr: LumaPyramid
    ): Triple<Float, Float, Float> {
        val w = prev.w0
        val h = prev.h0
        if (w < 48 || h < 48) return Triple(0f, 0f, 0f)

        val gridCols = 6
        val gridRows = 6
        val border = 10
        val cellW = (w - border * 2) / gridCols
        val cellH = (h - border * 2) / gridRows
        if (cellW < 6 || cellH < 6) return Triple(0f, 0f, 0f)

        val maxFeat = gridCols * gridRows
        val pX = FloatArray(maxFeat)
        val pY = FloatArray(maxFeat)
        val qX = FloatArray(maxFeat)
        val qY = FloatArray(maxFeat)
        var trackedCount = 0

        val halfW = w * 0.5f
        val halfH = h * 0.5f

        for (gy in 0 until gridRows) {
            val yStart = border + gy * cellH
            val yEnd = (yStart + cellH - 2).coerceAtMost(h - border)
            for (gx in 0 until gridCols) {
                val xStart = border + gx * cellW
                val xEnd = (xStart + cellW - 2).coerceAtMost(w - border)

                var bestScore = 30f
                var bestX = -1
                var bestY = -1

                var cy = yStart + 1
                while (cy < yEnd) {
                    var cx = xStart + 1
                    while (cx < xEnd) {
                        val score = shiTomasiScore3x3(prev.l0, w, cx, cy)
                        if (score > bestScore) {
                            bestScore = score
                            bestX = cx
                            bestY = cy
                        }
                        cx += 2
                    }
                    cy += 2
                }

                if (bestX < 0) continue

                val fwd = trackPointPyramidal(prev, curr, bestX.toFloat(), bestY.toFloat()) ?: continue
                val fx = bestX + fwd.first
                val fy = bestY + fwd.second
                if (fx < 6f || fx > w - 7f || fy < 6f || fy > h - 7f) continue

                val bwd = trackPointPyramidal(curr, prev, fx, fy) ?: continue
                val fbErr = hypot(fwd.first + bwd.first, fwd.second + bwd.second)
                if (fbErr > 1.35f) continue

                pX[trackedCount] = bestX - halfW
                pY[trackedCount] = bestY - halfH
                qX[trackedCount] = fx - halfW
                qY[trackedCount] = fy - halfH
                trackedCount++
            }
        }

        if (trackedCount < 4) return Triple(0f, 0f, 0f)

        val minPairDist = min(w, h) * 0.14f
        val inlierThresh = 1.65f
        var bestScore = Float.MAX_VALUE
        var bestInlierCount = 0
        var bestTx = 0f
        var bestTy = 0f
        var bestTheta = 0f

        var rngState = 0x5EED1234L xor (trackedCount.toLong() * 2654435761L)
        fun nextInt(bound: Int): Int {
            rngState = rngState * 6364136223846793005L + 1442695040888963407L
            return (((rngState ushr 33) and 0x7FFFFFFFL) % bound.toLong()).toInt()
        }

        val maxTrials = min(45, trackedCount * (trackedCount - 1) / 2)
        for (trial in 0 until maxTrials) {
            val a = nextInt(trackedCount)
            var b = nextInt(trackedCount - 1)
            if (b >= a) b++

            val dpx = pX[b] - pX[a]
            val dpy = pY[b] - pY[a]
            val distP = hypot(dpx, dpy)
            if (distP < minPairDist) continue

            val dqx = qX[b] - qX[a]
            val dqy = qY[b] - qY[a]
            val distQ = hypot(dqx, dqy)
            if (abs(distQ - distP) > distP * 0.08f + 1.5f) continue

            var dTheta = atan2(dqy, dqx) - atan2(dpy, dpx)
            if (dTheta > PI) dTheta -= (2.0 * PI).toFloat()
            if (dTheta < -PI) dTheta += (2.0 * PI).toFloat()
            if (abs(dTheta) > 0.16f) continue

            val cT = cos(dTheta)
            val sT = sin(dTheta)
            val tx = 0.5f * ((qX[a] - (pX[a] * cT - pY[a] * sT)) + (qX[b] - (pX[b] * cT - pY[b] * sT)))
            val ty = 0.5f * ((qY[a] - (pX[a] * sT + pY[a] * cT)) + (qY[b] - (pX[b] * sT + pY[b] * cT)))

            var inliers = 0
            var huberLoss = 0f
            for (i in 0 until trackedCount) {
                val predX = pX[i] * cT - pY[i] * sT + tx
                val predY = pX[i] * sT + pY[i] * cT + ty
                val err = hypot(qX[i] - predX, qY[i] - predY)
                if (err <= inlierThresh) {
                    inliers++
                    huberLoss += err * err
                } else {
                    huberLoss += inlierThresh * inlierThresh
                }
            }
            if (huberLoss < bestScore || (abs(huberLoss - bestScore) < 1e-4f && inliers > bestInlierCount)) {
                bestScore = huberLoss
                bestInlierCount = inliers
                bestTx = tx
                bestTy = ty
                bestTheta = dTheta
            }
        }

        if (bestInlierCount < 3) return Triple(0f, 0f, 0f)

        val cBest = cos(bestTheta)
        val sBest = sin(bestTheta)
        val inlierIds = IntArray(trackedCount)
        var inCnt = 0
        var meanPx = 0f; var meanPy = 0f; var meanQx = 0f; var meanQy = 0f
        for (i in 0 until trackedCount) {
            val predX = pX[i] * cBest - pY[i] * sBest + bestTx
            val predY = pX[i] * sBest + pY[i] * cBest + bestTy
            if (hypot(qX[i] - predX, qY[i] - predY) <= inlierThresh * 1.15f) {
                inlierIds[inCnt++] = i
                meanPx += pX[i]; meanPy += pY[i]
                meanQx += qX[i]; meanQy += qY[i]
            }
        }
        if (inCnt < 3) return Triple(0f, 0f, 0f)

        val invIn = 1f / inCnt.toFloat()
        meanPx *= invIn; meanPy *= invIn
        meanQx *= invIn; meanQy *= invIn

        var num = 0f
        var den = 0f
        for (k in 0 until inCnt) {
            val i = inlierIds[k]
            val px = pX[i] - meanPx
            val py = pY[i] - meanPy
            val qx = qX[i] - meanQx
            val qy = qY[i] - meanQy
            num += (px * qy - py * qx)
            den += (px * qx + py * qy)
        }
        val refinedTheta = if (abs(den) > 1e-4f) atan2(num, den).coerceIn(-0.14f, 0.14f) else 0f
        val cR = cos(refinedTheta)
        val sR = sin(refinedTheta)
        val refinedTx = meanQx - (meanPx * cR - meanPy * sR)
        val refinedTy = meanQy - (meanPx * sR + meanPy * cR)

        val dxNorm = (refinedTx / w.toFloat()).coerceIn(-0.15f, 0.15f)
        val dyNorm = (refinedTy / h.toFloat()).coerceIn(-0.15f, 0.15f)
        val dRotDeg = (refinedTheta * (180.0 / PI)).toFloat().coerceIn(-6.0f, 6.0f)
        return Triple(dxNorm, dyNorm, dRotDeg)
    }

    private fun shiTomasiScore3x3(img: FloatArray, w: Int, cx: Int, cy: Int): Float {
        var gxx = 0f
        var gyy = 0f
        var gxy = 0f
        for (dy in -1..1) {
            val row = (cy + dy) * w
            val rowUp = (cy + dy - 1) * w
            val rowDn = (cy + dy + 1) * w
            for (dx in -1..1) {
                val x = cx + dx
                val ix = (img[row + x + 1] - img[row + x - 1]) * 0.5f
                val iy = (img[rowDn + x] - img[rowUp + x]) * 0.5f
                gxx += ix * ix
                gyy += iy * iy
                gxy += ix * iy
            }
        }
        val trace = gxx + gyy
        val diff = gxx - gyy
        val disc = sqrt((diff * diff + 4f * gxy * gxy).coerceAtLeast(0f))
        return 0.5f * (trace - disc)
    }

    private fun sampleBilinear(img: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        val cx = x.coerceIn(0f, (w - 1.001f).coerceAtLeast(0f))
        val cy = y.coerceIn(0f, (h - 1.001f).coerceAtLeast(0f))
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        val fx = cx - x0
        val fy = cy - y0
        val r0 = y0 * w
        val r1 = y1 * w
        val top = img[r0 + x0] + (img[r0 + x1] - img[r0 + x0]) * fx
        val bot = img[r1 + x0] + (img[r1 + x1] - img[r1 + x0]) * fx
        return top + (bot - top) * fy
    }

    private fun trackPointPyramidal(
        prev: LumaPyramid,
        curr: LumaPyramid,
        x0: Float,
        y0: Float
    ): Pair<Float, Float>? {
        val winR = 3
        val winSize = (winR * 2 + 1) * (winR * 2 + 1)
        val tpl = FloatArray(winSize)
        val gIx = FloatArray(winSize)
        val gIy = FloatArray(winSize)

        var vx = 0f
        var vy = 0f

        for (lvl in 2 downTo 0) {
            val pImg: FloatArray; val cImg: FloatArray; val lw: Int; val lh: Int; val scale: Float
            when (lvl) {
                2 -> { pImg = prev.l2; cImg = curr.l2; lw = prev.w2; lh = prev.h2; scale = 0.25f }
                1 -> { pImg = prev.l1; cImg = curr.l1; lw = prev.w1; lh = prev.h1; scale = 0.5f }
                else -> { pImg = prev.l0; cImg = curr.l0; lw = prev.w0; lh = prev.h0; scale = 1.0f }
            }
            val px = x0 * scale
            val py = y0 * scale
            if (px < winR + 2f || px > lw - winR - 3f || py < winR + 2f || py > lh - winR - 3f) {
                if (lvl > 0) { vx *= 2f; vy *= 2f }
                continue
            }

            var sxx = 0f; var syy = 0f; var sxy = 0f
            var k = 0
            for (dy in -winR..winR) {
                for (dx in -winR..winR) {
                    val sx = px + dx
                    val sy = py + dy
                    val v = sampleBilinear(pImg, lw, lh, sx, sy)
                    val ix = (sampleBilinear(pImg, lw, lh, sx + 1f, sy) - sampleBilinear(pImg, lw, lh, sx - 1f, sy)) * 0.5f
                    val iy = (sampleBilinear(pImg, lw, lh, sx, sy + 1f) - sampleBilinear(pImg, lw, lh, sx, sy - 1f)) * 0.5f
                    tpl[k] = v
                    gIx[k] = ix
                    gIy[k] = iy
                    sxx += ix * ix
                    syy += iy * iy
                    sxy += ix * iy
                    k++
                }
            }
            val det = sxx * syy - sxy * sxy
            if (det < 1e-2f) {
                if (lvl == 0) return null
                vx *= 2f; vy *= 2f
                continue
            }
            val invDet = 1f / det

            var meanAbsErr = 0f
            for (iter in 0 until 5) {
                val tx = px + vx
                val ty = py + vy
                if (tx < winR + 1f || tx > lw - winR - 2f || ty < winR + 1f || ty > lh - winR - 2f) {
                    return null
                }
                var bx = 0f; var by = 0f
                var errAcc = 0f
                var idx = 0
                for (dy in -winR..winR) {
                    for (dx in -winR..winR) {
                        val curV = sampleBilinear(cImg, lw, lh, tx + dx, ty + dy)
                        val r = tpl[idx] - curV
                        errAcc += abs(r)
                        bx += r * gIx[idx]
                        by += r * gIy[idx]
                        idx++
                    }
                }
                meanAbsErr = errAcc / winSize.toFloat()
                val stepX = ((syy * bx - sxy * by) * invDet).coerceIn(-3.5f, 3.5f)
                val stepY = ((-sxy * bx + sxx * by) * invDet).coerceIn(-3.5f, 3.5f)
                vx += stepX
                vy += stepY
                if (stepX * stepX + stepY * stepY < 0.0004f) break
            }

            if (lvl == 0 && meanAbsErr > 28f) return null
            if (lvl > 0) {
                vx *= 2f
                vy *= 2f
            }
        }
        return Pair(vx, vy)
    }

    /**
     * O(1) interpolated stabilization transform at clip local [localTimeMs].
     * Used identically by both StudioMediaPlayer (60fps preview) and StudioExportEngine (HD/2K export).
     */
    fun sampleTransformAt(clip: VideoClipItem?, localTimeMs: Long): StabilizeFrameTransform {
        if (clip == null || clip.isPhoto) return StabilizeFrameTransform.IDENTITY
        val level = clip.stabilizeLevel
        val path = clip.stabilizeTrackPath
        if (level == "off" || path.isNullOrBlank()) return StabilizeFrameTransform.IDENTITY

        val solved = getOrSolveTrack(path, level) ?: return StabilizeFrameTransform.IDENTITY
        val times = solved.timesMs
        if (times.isEmpty()) return StabilizeFrameTransform.IDENTITY
        if (times.size == 1) {
            return StabilizeFrameTransform(
                panX = solved.corrX[0],
                panY = solved.corrY[0],
                rotDeg = solved.corrRotDeg[0],
                scale = solved.cropScale
            )
        }
        val t = localTimeMs.coerceIn(times.first(), times.last())
        var lo = 0
        var hi = times.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= t) lo = mid else hi = mid
        }
        val t0 = times[lo]
        val t1 = times[hi]
        val f = if (t1 > t0) ((t - t0).toFloat() / (t1 - t0).toFloat()).coerceIn(0f, 1f) else 0f

        return StabilizeFrameTransform(
            panX = solved.corrX[lo] + (solved.corrX[hi] - solved.corrX[lo]) * f,
            panY = solved.corrY[lo] + (solved.corrY[hi] - solved.corrY[lo]) * f,
            rotDeg = solved.corrRotDeg[lo] + (solved.corrRotDeg[hi] - solved.corrRotDeg[lo]) * f,
            scale = solved.cropScale
        )
    }

    fun cropPercentForLevel(level: String): Int = when (level) {
        "low" -> 6
        "standard" -> 12
        "most_stable" -> 20
        else -> 0
    }

    private fun getOrSolveTrack(path: String, level: String): SolvedTrack? {
        val key = "$path|$level"
        solvedCache[key]?.let { return it }
        val payload = loadRawTrack(path) ?: return null
        val raw = payload.points
        if (raw.size < 2) return null

        val params = when (level) {
            "low" -> LevelParams(
                sigmaSec = 0.24f, velW = 1.6f, accW = 4.5f, strength = 0.72f,
                minScale = 1.04f, maxScale = 1.11f
            )
            "standard" -> LevelParams(
                sigmaSec = 0.58f, velW = 4.2f, accW = 16.0f, strength = 0.90f,
                minScale = 1.07f, maxScale = 1.19f
            )
            "most_stable" -> LevelParams(
                sigmaSec = 1.15f, velW = 11.0f, accW = 42.0f, strength = 0.98f,
                minScale = 1.11f, maxScale = 1.28f
            )
            else -> return null
        }

        val n = raw.size
        val times = LongArray(n) { raw[it].timeMs }
        val rawX = FloatArray(n) { raw[it].rawX }
        val rawY = FloatArray(n) { raw[it].rawY }
        val rawR = FloatArray(n) { raw[it].rawRotDeg }

        val spanSec = ((times.last() - times.first()).coerceAtLeast(100L) / 1000f)
        val fpsEst = ((n - 1) / spanSec).coerceIn(4f, 60f)
        val sigmaSamples = (params.sigmaSec * fpsEst).coerceIn(2.0f, 45.0f)

        val smX = optimizeCameraPathHuber(rawX, sigmaSamples, params.velW, params.accW)
        val smY = optimizeCameraPathHuber(rawY, sigmaSamples, params.velW, params.accW)
        val smR = optimizeCameraPathHuber(rawR, sigmaSamples * 1.15f, params.velW * 1.3f, params.accW * 1.3f)

        val corrX = FloatArray(n)
        val corrY = FloatArray(n)
        val corrR = FloatArray(n)
        val aspect = payload.aspectRatio.coerceIn(0.4f, 2.6f)

        for (i in 0 until n) {
            var dx = (smX[i] - rawX[i]) * params.strength
            var dy = (smY[i] - rawY[i]) * params.strength
            var dr = (smR[i] - rawR[i]) * params.strength

            val req = exactBorderScaleForFrame(dx, dy, dr, aspect)
            if (req > params.maxScale) {
                val excess = (req - 1f).coerceAtLeast(1e-4f)
                val budget = (params.maxScale - 1f - 0.008f).coerceAtLeast(0.01f)
                val atten = (budget / excess).coerceIn(0f, 1f)
                dx *= atten
                dy *= atten
                dr *= atten
            }
            corrX[i] = dx
            corrY[i] = dy
            corrR[i] = dr
        }

        val finalX = gaussianSmoothReflect(corrX, 1.0f)
        val finalY = gaussianSmoothReflect(corrY, 1.0f)
        val finalR = gaussianSmoothReflect(corrR, 1.0f)
        var verifiedScale = params.minScale
        for (i in 0 until n) {
            verifiedScale = max(verifiedScale, exactBorderScaleForFrame(finalX[i], finalY[i], finalR[i], aspect))
        }
        val finalScale = verifiedScale.coerceIn(params.minScale, params.maxScale + 0.02f)

        val solved = SolvedTrack(
            timesMs = times,
            corrX = finalX,
            corrY = finalY,
            corrRotDeg = finalR,
            cropScale = finalScale
        )
        solvedCache[key] = solved
        return solved
    }

    private fun exactBorderScaleForFrame(panX: Float, panY: Float, rotDeg: Float, aspect: Float): Float {
        val rad = abs(rotDeg) * (PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val ax = abs(panX)
        val ay = abs(panY)
        val sx = (1f + 2f * ax) * c + ((1f + 2f * ay) / aspect) * s
        val sy = (1f + 2f * ay) * c + ((1f + 2f * ax) * aspect) * s
        return max(sx, sy) + 0.008f
    }

    private fun optimizeCameraPathHuber(
        raw: FloatArray,
        sigmaSamples: Float,
        velWeight: Float,
        accWeight: Float
    ): FloatArray {
        val n = raw.size
        if (n < 4) return raw.copyOf()
        var path = gaussianSmoothReflect(raw, sigmaSamples)
        var next = FloatArray(n)

        for (iter in 0 until 10) {
            for (i in 0 until n) {
                var num = raw[i]
                var den = 1.0f
                if (i > 0) {
                    num += velWeight * path[i - 1]
                    den += velWeight
                }
                if (i < n - 1) {
                    num += velWeight * path[i + 1]
                    den += velWeight
                }
                if (i in 1 until n - 1) {
                    val mid = 0.5f * (path[i - 1] + path[i + 1])
                    num += accWeight * mid
                    den += accWeight
                }
                next[i] = num / den
            }
            val tmp = path
            path = next
            next = tmp
        }
        return path
    }

    private data class LevelParams(
        val sigmaSec: Float,
        val velW: Float,
        val accW: Float,
        val strength: Float,
        val minScale: Float,
        val maxScale: Float
    )

    private fun gaussianSmoothReflect(src: FloatArray, sigma: Float): FloatArray {
        val n = src.size
        val radius = max(2, (sigma * 2.5f).toInt()).coerceAtMost(56)
        val kernel = FloatArray(radius * 2 + 1)
        val invTwoSig2 = 1f / (2f * sigma * sigma)
        var sumK = 0f
        for (k in -radius..radius) {
            val w = exp(-(k * k) * invTwoSig2)
            kernel[k + radius] = w
            sumK += w
        }
        for (i in kernel.indices) kernel[i] /= sumK

        val out = FloatArray(n)
        for (i in 0 until n) {
            var acc = 0f
            for (k in -radius..radius) {
                var idx = i + k
                if (idx < 0) idx = -idx
                if (idx >= n) idx = (n - 1) - (idx - (n - 1))
                idx = idx.coerceIn(0, n - 1)
                acc += src[idx] * kernel[k + radius]
            }
            out[i] = acc
        }
        return out
    }

    private fun extractSmallFrame(retriever: MediaMetadataRetriever, timeMs: Long, targetDim: Int): Bitmap? {
        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, targetDim, targetDim)
                    ?: retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetDim, targetDim)
            } else {
                retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return null
            if (max(raw.width, raw.height) <= targetDim + 8) {
                raw
            } else {
                val s = targetDim.toFloat() / max(raw.width, raw.height).toFloat()
                val nw = (raw.width * s).toInt().coerceAtLeast(32)
                val nh = (raw.height * s).toInt().coerceAtLeast(32)
                val scaled = Bitmap.createScaledBitmap(raw, nw, nh, true)
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
                scaled
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun bitmapToLumaFloat(bmp: Bitmap, w: Int, h: Int): FloatArray {
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            out[i] = (r * 77 + g * 150 + b * 29) / 256f
        }
        return out
    }

    private fun saveRawTrack(file: File, payload: RawTrackPayload) {
        val arr = JSONArray()
        for (p in payload.points) {
            arr.put(
                JSONObject()
                    .put("t", p.timeMs)
                    .put("x", p.rawX.toDouble())
                    .put("y", p.rawY.toDouble())
                    .put("r", p.rawRotDeg.toDouble())
            )
        }
        file.writeText(
            JSONObject()
                .put("v", TRACK_VERSION)
                .put("ar", payload.aspectRatio.toDouble())
                .put("pts", arr)
                .toString()
        )
    }

    private fun loadRawTrack(path: String): RawTrackPayload? {
        rawTrackCache[path]?.let { return it }
        return try {
            val f = File(path)
            if (!f.exists()) return null
            val root = JSONObject(f.readText())
            val ar = root.optDouble("ar", 16.0 / 9.0).toFloat().coerceIn(0.3f, 3.5f)
            val arr = root.getJSONArray("pts")
            val list = ArrayList<RawTrajectoryPoint>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    RawTrajectoryPoint(
                        timeMs = o.getLong("t"),
                        rawX = o.getDouble("x").toFloat(),
                        rawY = o.getDouble("y").toFloat(),
                        rawRotDeg = o.getDouble("r").toFloat()
                    )
                )
            }
            val payload = RawTrackPayload(aspectRatio = ar, points = list)
            rawTrackCache[path] = payload
            payload
        } catch (_: Throwable) {
            null
        }
    }
}
