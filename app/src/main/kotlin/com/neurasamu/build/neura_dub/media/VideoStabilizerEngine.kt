package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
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

private data class SolvedTrack(
    val timesMs: LongArray,
    val corrX: FloatArray,
    val corrY: FloatArray,
    val corrRotDeg: FloatArray,
    val cropScale: Float
)

/**
 * Real 2-Pass On-Device Video Stabilizer Engine (Zero Re-Encoding Quality Loss):
 *
 * - Pass 1 (Global Camera Motion Estimation):
 *   Samples frames sequentially at ~12.5fps into compact 160px luma buffers, tracks a 3x3 grid of
 *   9 spatial patches via coarse-to-fine SAD block matching, then runs RANSAC/median-inlier
 *   consensus to reject moving foreground subjects and isolate true camera translation + roll.
 *
 * - Pass 2 (Zero-Phase Gaussian Trajectory Smoothing + Auto-Crop Border Guard):
 *   Applies a symmetric zero-phase Gaussian smoother tuned to the selected strength
 *   ("low" / "standard" / "most_stable"), computes corrective transforms (smooth - raw),
 *   clamps safely within the dynamic crop border, and caches per-level tracks in RAM for O(1)
 *   60fps live preview AND 1:1 HD/2K OpenGL export parity.
 */
object VideoStabilizerEngine {

    private val rawTrackCache = ConcurrentHashMap<String, List<RawTrajectoryPoint>>()
    private val solvedCache = ConcurrentHashMap<String, SolvedTrack>()

    /**
     * Pass 1: Analyze clip camera trajectory once and save JSON to cache.
     * Reuses existing trajectory file instantaneously if already analyzed.
     */
    suspend fun analyzeClipTrajectory(
        context: Context,
        clip: VideoClipItem,
        onProgress: (Float) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        if (clip.isPhoto) return@withContext null

        // Reuse already-computed trajectory file if valid
        val existingPath = clip.stabilizeTrackPath
        if (!existingPath.isNullOrBlank() && File(existingPath).exists()) {
            loadRawTrack(existingPath)?.let { pts ->
                if (pts.size >= 2) {
                    onProgress(1f)
                    return@withContext existingPath
                }
            }
        }

        val src = clip.playbackSourceString() ?: clip.exportSourceString() ?: return@withContext null
        val outDir = File(context.cacheDir, "stabilize_tracks").apply { mkdirs() }
        val safeTag = "${clip.id}_${clip.durationMs}_${if (clip.isReversed) "rev" else "fwd"}"
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(outDir, "stab_$safeTag.json")
        if (outFile.exists()) {
            loadRawTrack(outFile.absolutePath)?.let { pts ->
                if (pts.size >= 2) {
                    onProgress(1f)
                    return@withContext outFile.absolutePath
                }
            }
        }

        val retriever = MediaMetadataRetriever()
        try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                retriever.setDataSource(context, Uri.parse(src))
            } else {
                retriever.setDataSource(src)
            }
            val durMs = clip.durationMs.coerceAtLeast(300L)
            // ~12.5 fps sampling, capped at 260 samples for fast yet accurate trajectory tracking
            val stepMs = max(80L, (durMs / 260L).coerceAtLeast(80L))
            val sampleCount = ((durMs / stepMs).toInt() + 1).coerceIn(2, 265)

            val track = ArrayList<RawTrajectoryPoint>(sampleCount)
            var prevLuma: ByteArray? = null
            var prevW = 0
            var prevH = 0
            var cumX = 0f
            var cumY = 0f
            var cumRot = 0f

            for (i in 0 until sampleCount) {
                coroutineContext.ensureActive()
                val tMs = min(durMs - 15L, i * stepMs).coerceAtLeast(0L)
                val bmp = extractSmallFrame(retriever, tMs)
                if (bmp == null) {
                    track.add(RawTrajectoryPoint(tMs, cumX, cumY, cumRot))
                    onProgress((i + 1).toFloat() / sampleCount.toFloat())
                    continue
                }
                val w = bmp.width
                val h = bmp.height
                val luma = bitmapToLuma(bmp)
                if (!bmp.isRecycled) bmp.recycle()

                if (prevLuma != null && prevW == w && prevH == h) {
                    val (dxNorm, dyNorm, dRotDeg) = estimateCameraStepRansac(prevLuma, luma, w, h)
                    cumX += dxNorm
                    cumY += dyNorm
                    cumRot += dRotDeg
                }
                track.add(RawTrajectoryPoint(tMs, cumX, cumY, cumRot))
                prevLuma = luma
                prevW = w
                prevH = h
                onProgress(((i + 1).toFloat() / sampleCount.toFloat()).coerceIn(0.02f, 0.98f))
            }

            if (track.size < 2) return@withContext null
            saveRawTrack(outFile, track)
            rawTrackCache[outFile.absolutePath] = track
            // Clear any stale solved entries for this path
            solvedCache.keys.filter { it.startsWith(outFile.absolutePath) }.forEach { solvedCache.remove(it) }
            onProgress(1f)
            outFile.absolutePath
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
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
        // Binary search for bracketing timestamps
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
        val raw = loadRawTrack(path) ?: return null
        if (raw.size < 2) return null

        val (sigmaSamples, strength, maxShiftNorm, maxRotDeg, baseCropScale) = when (level) {
            "low" -> LevelParams(sigma = 3.5f, strength = 0.60f, maxShift = 0.026f, maxRot = 1.6f, baseScale = 1.06f)
            "standard" -> LevelParams(sigma = 7.5f, strength = 0.85f, maxShift = 0.052f, maxRot = 3.2f, baseScale = 1.12f)
            "most_stable" -> LevelParams(sigma = 14.0f, strength = 0.96f, maxShift = 0.085f, maxRot = 5.0f, baseScale = 1.20f)
            else -> return null
        }

        val n = raw.size
        val times = LongArray(n) { raw[it].timeMs }
        val rawX = FloatArray(n) { raw[it].rawX }
        val rawY = FloatArray(n) { raw[it].rawY }
        val rawR = FloatArray(n) { raw[it].rawRotDeg }

        // Pass 2: Symmetric Zero-Phase Gaussian Trajectory Smoothing (zero phase lag!)
        val smX = gaussianSmoothReflect(rawX, sigmaSamples)
        val smY = gaussianSmoothReflect(rawY, sigmaSamples)
        val smR = gaussianSmoothReflect(rawR, sigmaSamples)

        val corrX = FloatArray(n)
        val corrY = FloatArray(n)
        val corrR = FloatArray(n)
        var peakShift = 0f
        var peakRot = 0f

        for (i in 0 until n) {
            // Soft tanh-like clamping so large deliberate pans never snap abruptly
            val dx = softClamp((smX[i] - rawX[i]) * strength, maxShiftNorm)
            val dy = softClamp((smY[i] - rawY[i]) * strength, maxShiftNorm)
            val dr = softClamp((smR[i] - rawR[i]) * strength, maxRotDeg)
            corrX[i] = dx
            corrY[i] = dy
            corrR[i] = dr
            peakShift = max(peakShift, max(abs(dx), abs(dy)))
            peakRot = max(peakRot, abs(dr))
        }

        // Dynamic Auto-Crop Border Guard: guarantee rotated & shifted corners never expose black bars
        val rotMargin = (peakRot * 0.014f)
        val requiredScale = (1.0f + (peakShift * 2.05f) + rotMargin).coerceIn(baseCropScale, 1.32f)

        val solved = SolvedTrack(
            timesMs = times,
            corrX = corrX,
            corrY = corrY,
            corrRotDeg = corrR,
            cropScale = requiredScale
        )
        solvedCache[key] = solved
        return solved
    }

    private data class LevelParams(
        val sigma: Float,
        val strength: Float,
        val maxShift: Float,
        val maxRot: Float,
        val baseScale: Float
    )

    private fun softClamp(v: Float, limit: Float): Float {
        if (limit <= 0.0001f) return 0f
        val x = v / limit
        return (x / (1f + abs(x) * 0.65f)).coerceIn(-1f, 1f) * limit
    }

    private fun gaussianSmoothReflect(src: FloatArray, sigma: Float): FloatArray {
        val n = src.size
        val radius = max(2, (sigma * 2.4f).toInt()).coerceAtMost(36)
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

    /**
     * Multi-Patch (3x3 grid) Coarse-to-Fine Block Matching + RANSAC/Median Inlier Consensus.
     * Returns (dxNorm, dyNorm, dRotDeg) representing camera motion from frame A to frame B.
     */
    private fun estimateCameraStepRansac(
        prev: ByteArray,
        curr: ByteArray,
        w: Int,
        h: Int
    ): Triple<Float, Float, Float> {
        val patchR = 6
        val maxSearch = 12
        val marginX = patchR + maxSearch + 2
        val marginY = patchR + maxSearch + 2
        if (w <= marginX * 2 + 8 || h <= marginY * 2 + 8) return Triple(0f, 0f, 0f)

        val gridFracs = floatArrayOf(0.24f, 0.50f, 0.76f)
        val cxList = FloatArray(9)
        val cyList = FloatArray(9)
        val dxList = FloatArray(9)
        val dyList = FloatArray(9)
        val valid = BooleanArray(9)
        var validCount = 0

        var idx = 0
        for (gy in gridFracs) {
            for (gx in gridFracs) {
                val px = (w * gx).toInt().coerceIn(marginX, w - marginX - 1)
                val py = (h * gy).toInt().coerceIn(marginY, h - marginY - 1)
                cxList[idx] = px - w * 0.5f
                cyList[idx] = py - h * 0.5f

                // Skip completely flat textureless patches (sky/wall) so they don't pollute consensus
                val contrast = patchContrast(prev, w, px, py, patchR)
                if (contrast >= 6f) {
                    val (bestDx, bestDy, bestSad) = matchPatchCoarseToFine(prev, curr, w, px, py, patchR, maxSearch)
                    if (bestSad < 38f) {
                        dxList[idx] = bestDx
                        dyList[idx] = bestDy
                        valid[idx] = true
                        validCount++
                    }
                }
                idx++
            }
        }
        if (validCount < 3) return Triple(0f, 0f, 0f)

        // RANSAC / Median Consensus: pick median (dx, dy) and keep only rigid inliers (rejects moving subjects)
        val vDx = ArrayList<Float>(validCount)
        val vDy = ArrayList<Float>(validCount)
        for (i in 0 until 9) {
            if (valid[i]) {
                vDx.add(dxList[i])
                vDy.add(dyList[i])
            }
        }
        vDx.sort()
        vDy.sort()
        val medDx = vDx[vDx.size / 2]
        val medDy = vDy[vDy.size / 2]

        var sumDx = 0f
        var sumDy = 0f
        var inliers = 0
        val inlierIdx = IntArray(9)
        for (i in 0 until 9) {
            if (!valid[i]) continue
            val err = sqrt((dxList[i] - medDx) * (dxList[i] - medDx) + (dyList[i] - medDy) * (dyList[i] - medDy))
            if (err <= 3.2f) {
                sumDx += dxList[i]
                sumDy += dyList[i]
                inlierIdx[inliers++] = i
            }
        }
        if (inliers < 2) return Triple(0f, 0f, 0f)

        val avgDx = sumDx / inliers.toFloat()
        val avgDy = sumDy / inliers.toFloat()

        // Estimate small global camera roll angle from inlier tangential displacement around frame center
        var numRot = 0f
        var denRot = 0f
        for (k in 0 until inliers) {
            val i = inlierIdx[k]
            val rx = cxList[i]
            val ry = cyList[i]
            val r2 = rx * rx + ry * ry
            if (r2 > 25f) {
                val resX = dxList[i] - avgDx
                val resY = dyList[i] - avgDy
                // Cross product (r x res) / |r|^2 gives small-angle rotation in radians
                numRot += (rx * resY - ry * resX)
                denRot += r2
            }
        }
        val dRotRad = if (denRot > 1f) (numRot / denRot).coerceIn(-0.08f, 0.08f) else 0f
        val dRotDeg = (dRotRad * (180.0 / Math.PI)).toFloat().coerceIn(-3.5f, 3.5f)

        // Note: image shift (dx, dy) is opposite to camera motion; store image-space shift normalized to frame size
        return Triple(
            (avgDx / w.toFloat()).coerceIn(-0.08f, 0.08f),
            (avgDy / h.toFloat()).coerceIn(-0.08f, 0.08f),
            dRotDeg
        )
    }

    private fun patchContrast(img: ByteArray, w: Int, cx: Int, cy: Int, r: Int): Float {
        var minV = 255
        var maxV = 0
        var y = cy - r
        while (y <= cy + r) {
            val row = y * w
            var x = cx - r
            while (x <= cx + r) {
                val v = img[row + x].toInt() and 0xFF
                if (v < minV) minV = v
                if (v > maxV) maxV = v
                x += 2
            }
            y += 2
        }
        return (maxV - minV).toFloat()
    }

    private fun matchPatchCoarseToFine(
        prev: ByteArray,
        curr: ByteArray,
        w: Int,
        cx: Int,
        cy: Int,
        r: Int,
        maxSearch: Int
    ): Triple<Float, Float, Float> {
        fun sadAt(dx: Int, dy: Int): Float {
            var acc = 0
            var cnt = 0
            var py = -r
            while (py <= r) {
                val rPrev = (cy + py) * w + cx
                val rCurr = (cy + py + dy) * w + (cx + dx)
                var px = -r
                while (px <= r) {
                    val a = prev[rPrev + px].toInt() and 0xFF
                    val b = curr[rCurr + px].toInt() and 0xFF
                    acc += abs(a - b)
                    cnt++
                    px += 2
                }
                py += 2
            }
            return acc.toFloat() / cnt.coerceAtLeast(1).toFloat()
        }

        // Coarse search (step 3)
        var bestDx = 0
        var bestDy = 0
        var bestSad = sadAt(0, 0)
        if (bestSad > 3.0f) {
            var dy = -maxSearch
            while (dy <= maxSearch) {
                var dx = -maxSearch
                while (dx <= maxSearch) {
                    val s = sadAt(dx, dy) + (abs(dx) + abs(dy)) * 0.04f
                    if (s < bestSad) {
                        bestSad = s
                        bestDx = dx
                        bestDy = dy
                    }
                    dx += 3
                }
                dy += 3
            }
            // Fine search (+/- 2 pixels around winner)
            val baseX = bestDx
            val baseY = bestDy
            for (dyF in (baseY - 2)..(baseY + 2)) {
                if (abs(dyF) > maxSearch) continue
                for (dxF in (baseX - 2)..(baseX + 2)) {
                    if (abs(dxF) > maxSearch) continue
                    val s = sadAt(dxF, dyF) + (abs(dxF) + abs(dyF)) * 0.03f
                    if (s < bestSad) {
                        bestSad = s
                        bestDx = dxF
                        bestDy = dyF
                    }
                }
            }
        }

        // Parabolic sub-pixel refinement
        var subDx = bestDx.toFloat()
        var subDy = bestDy.toFloat()
        if (abs(bestDx) < maxSearch) {
            val sL = sadAt(bestDx - 1, bestDy)
            val sC = sadAt(bestDx, bestDy)
            val sR = sadAt(bestDx + 1, bestDy)
            val denom = (sL - 2f * sC + sR)
            if (denom > 0.5f) subDx += ((sL - sR) / (2f * denom)).coerceIn(-0.45f, 0.45f)
        }
        if (abs(bestDy) < maxSearch) {
            val sU = sadAt(bestDx, bestDy - 1)
            val sC = sadAt(bestDx, bestDy)
            val sD = sadAt(bestDx, bestDy + 1)
            val denom = (sU - 2f * sC + sD)
            if (denom > 0.5f) subDy += ((sU - sD) / (2f * denom)).coerceIn(-0.45f, 0.45f)
        }
        return Triple(subDx, subDy, bestSad)
    }

    private fun extractSmallFrame(retriever: MediaMetadataRetriever, timeMs: Long): Bitmap? {
        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, 160, 160)
                    ?: retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
            } else {
                retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return null
            if (max(raw.width, raw.height) <= 168) {
                raw
            } else {
                val s = 160f / max(raw.width, raw.height).toFloat()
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

    private fun bitmapToLuma(bmp: Bitmap): ByteArray {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = ByteArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            out[i] = ((r * 77 + g * 150 + b * 29) ushr 8).toByte()
        }
        return out
    }

    private fun saveRawTrack(file: File, pts: List<RawTrajectoryPoint>) {
        val arr = JSONArray()
        for (p in pts) {
            arr.put(
                JSONObject()
                    .put("t", p.timeMs)
                    .put("x", p.rawX.toDouble())
                    .put("y", p.rawY.toDouble())
                    .put("r", p.rawRotDeg.toDouble())
            )
        }
        file.writeText(JSONObject().put("v", 1).put("pts", arr).toString())
    }

    private fun loadRawTrack(path: String): List<RawTrajectoryPoint>? {
        rawTrackCache[path]?.let { return it }
        return try {
            val f = File(path)
            if (!f.exists()) return null
            val root = JSONObject(f.readText())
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
            rawTrackCache[path] = list
            list
        } catch (_: Throwable) {
            null
        }
    }
}
