package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 100% Offline Character Understanding & Subject FX Engine.
 * - Uses bundled offline ML Kit Selfie Segmentation (zero forced cloud downloads) + smart fallback.
 * - Extracts character alpha silhouettes & edge contours so Subject FX (Neon Outline, Aura Glow,
 *   Clone Echo, Electric Rim, Spotlight Pop, Holo Scan) hug actual people/characters in the video.
 * - Identical rendering in live preview Canvas and MP4 export Canvas.
 */
object OfflineCharacterFxEngine {

    val SUBJECT_FX_TYPES = setOf(
        "subject_neon_outline",
        "subject_aura_glow",
        "subject_clone_echo",
        "subject_electric_rim",
        "subject_spotlight_pop",
        "subject_holo_scan"
    )

    data class SubjectMaskFrame(
        val alphaMask: Bitmap,
        val outlineMask: Bitmap
    )

    private val frameCache = ConcurrentHashMap<String, SubjectMaskFrame>()
    private val seqMetaCache = ConcurrentHashMap<String, Pair<Int, Int>>() // dir -> (fps, frameCount)

    fun isSubjectFxType(type: String): Boolean = type in SUBJECT_FX_TYPES || type.startsWith("subject_")

    /**
     * Extracts offline character alpha masks for a clip segment (video key-sampled at 10fps or photo single frame).
     * Never forces network downloads; falls back gracefully if ML Kit returns empty mask.
     */
    suspend fun buildOfflineSubjectMask(
        context: Context,
        clip: VideoClipItem?,
        startMs: Long,
        durationMs: Long,
        tag: String
    ): String? = withContext(Dispatchers.IO) {
        if (clip == null) return@withContext null
        val src = clip.exportSourceString() ?: clip.playbackSourceString() ?: return@withContext null

        val segOptions = SelfieSegmenterOptions.Builder()
            .setDetectorMode(if (clip.isPhoto) SelfieSegmenterOptions.SINGLE_IMAGE_MODE else SelfieSegmenterOptions.STREAM_MODE)
            .build()
        val segmenter = try { Segmentation.getClient(segOptions) } catch (_: Throwable) { null }

        try {
            if (clip.isPhoto) {
                val raw = decodeSourceFrame(context, clip, src, 0L, 480) ?: return@withContext null
                val maskBmp = extractCharacterAlphaBitmap(raw, segmenter)
                if (!raw.isRecycled) raw.recycle()
                val outFile = File(File(context.cacheDir, "subject_fx_masks").apply { mkdirs() }, "subj_${tag}.png")
                FileOutputStream(outFile).use { fos ->
                    maskBmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
                }
                if (!maskBmp.isRecycled) maskBmp.recycle()
                return@withContext outFile.absolutePath
            }

            val seqDir = File(File(context.cacheDir, "subject_fx_masks"), "seq_$tag").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            val sampleFps = 8
            val safeDur = durationMs.coerceIn(300L, 12_000L)
            val totalFrames = ((safeDur * sampleFps) / 1000L).toInt().coerceIn(2, 96)
            val clipTrimStartMs = (clip.trimStartRatio * clip.durationMs).toLong().coerceAtLeast(0L)

            val ret = MediaMetadataRetriever()
            try {
                if (src.startsWith("content://") || src.startsWith("file://")) {
                    ret.setDataSource(context, Uri.parse(src))
                } else {
                    ret.setDataSource(src)
                }
                var saved = 0
                for (i in 0 until totalFrames) {
                    val localMs = (clipTrimStartMs + startMs + (i * 1000L) / sampleFps)
                        .coerceIn(0L, (clip.durationMs - 40L).coerceAtLeast(0L))
                    val raw = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            ret.getScaledFrameAtTime(localMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 384)
                        } else {
                            ret.getFrameAtTime(localMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        }
                    } catch (_: Throwable) { null }
                    if (raw != null) {
                        val maskBmp = extractCharacterAlphaBitmap(raw, segmenter)
                        if (!raw.isRecycled) raw.recycle()
                        val fOut = File(seqDir, String.format("f_%04d.png", saved))
                        FileOutputStream(fOut).use { fos ->
                            maskBmp.compress(Bitmap.CompressFormat.PNG, 85, fos)
                        }
                        if (!maskBmp.isRecycled) maskBmp.recycle()
                        saved++
                    }
                }
                if (saved == 0) return@withContext null
                File(seqDir, "meta.txt").writeText("$sampleFps,$saved")
                seqMetaCache[seqDir.absolutePath] = sampleFps to saved
                return@withContext seqDir.absolutePath
            } finally {
                try { ret.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
            null
        } finally {
            try { segmenter?.close() } catch (_: Throwable) {}
        }
    }

    private suspend fun extractCharacterAlphaBitmap(
        src: Bitmap,
        segmenter: com.google.mlkit.vision.segmentation.Segmenter?
    ): Bitmap {
        val w = src.width.coerceAtLeast(32)
        val h = src.height.coerceAtLeast(32)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        var gotMask = false

        if (segmenter != null) {
            val mask = withTimeoutOrNull(3_000L) {
                suspendCancellableCoroutine<com.google.mlkit.vision.segmentation.SegmentationMask?> { cont ->
                    try {
                        segmenter.process(InputImage.fromBitmap(src, 0))
                            .addOnSuccessListener { m -> if (cont.isActive) cont.resume(m) }
                            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    } catch (_: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (mask != null) {
                val mw = mask.width
                val mh = mask.height
                val buf = mask.buffer
                buf.rewind()
                val conf = FloatArray(mw * mh)
                var fgCount = 0
                for (i in conf.indices) {
                    val v = buf.float
                    conf[i] = v
                    if (v > 0.45f) fgCount++
                }
                val coverage = fgCount.toFloat() / conf.size.coerceAtLeast(1).toFloat()
                if (coverage in 0.02f..0.94f) {
                    for (y in 0 until h) {
                        val sy = ((y.toFloat() / h) * (mh - 1)).toInt().coerceIn(0, mh - 1)
                        val rowOff = y * w
                        for (x in 0 until w) {
                            val sx = ((x.toFloat() / w) * (mw - 1)).toInt().coerceIn(0, mw - 1)
                            val c = conf[sy * mw + sx]
                            val a = (((c - 0.35f) / 0.35f).coerceIn(0f, 1f) * 255f).roundToInt()
                            px[rowOff + x] = (a shl 24) or 0x00FFFFFF
                        }
                    }
                    gotMask = true
                }
            }
        }

        if (!gotMask) {
            // Fast offline center-salience fallback silhouette if ML Kit finds no person
            val srcPx = IntArray(w * h)
            src.getPixels(srcPx, 0, w, 0, 0, w, h)
            val cx = w * 0.5f
            val cy = h * 0.52f
            val rx = w * 0.30f
            val ry = h * 0.42f
            for (y in 0 until h) {
                val dy = (y - cy) / ry
                val rowOff = y * w
                for (x in 0 until w) {
                    val dx = (x - cx) / rx
                    val d = kotlin.math.sqrt(dx * dx + dy * dy)
                    val a = ((1f - ((d - 0.72f) / 0.35f).coerceIn(0f, 1f)) * 255f).roundToInt()
                    px[rowOff + x] = (a shl 24) or 0x00FFFFFF
                }
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun decodeSourceFrame(
        context: Context,
        clip: VideoClipItem,
        src: String,
        timeMs: Long,
        maxDim: Int
    ): Bitmap? {
        return try {
            if (clip.isPhoto) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val f = File(src)
                val raw = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, opts)
                else context.contentResolver.openInputStream(Uri.parse(src))?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                raw?.let { scaleDown(it, maxDim) }
            } else {
                val ret = MediaMetadataRetriever()
                try {
                    if (src.startsWith("content://") || src.startsWith("file://")) {
                        ret.setDataSource(context, Uri.parse(src))
                    } else {
                        ret.setDataSource(src)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        ret.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxDim, maxDim)
                    } else {
                        ret.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }
                } finally {
                    try { ret.release() } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun scaleDown(bmp: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bmp.width, bmp.height)
        if (longest <= maxDim) return bmp
        val s = maxDim.toFloat() / longest.toFloat()
        val nw = (bmp.width * s).roundToInt().coerceAtLeast(32)
        val nh = (bmp.height * s).roundToInt().coerceAtLeast(32)
        val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
        if (scaled !== bmp && !bmp.isRecycled) bmp.recycle()
        return scaled
    }

    fun loadMaskFrameAt(path: String?, elapsedMs: Long): SubjectMaskFrame? {
        if (path.isNullOrBlank()) return null
        val f = File(path)
        if (!f.exists()) return null
        val targetFile = if (f.isDirectory) {
            val meta = seqMetaCache.getOrPut(path) {
                try {
                    val parts = File(f, "meta.txt").readText().trim().split(",")
                    parts[0].toInt().coerceIn(1, 30) to parts[1].toInt().coerceAtLeast(1)
                } catch (_: Throwable) {
                    8 to 1
                }
            }
            val idx = ((elapsedMs.coerceAtLeast(0L) * meta.first) / 1000L).toInt().coerceIn(0, meta.second - 1)
            File(f, String.format("f_%04d.png", idx))
        } else {
            f
        }
        if (!targetFile.exists()) return null
        val key = targetFile.absolutePath
        frameCache[key]?.let {
            if (!it.alphaMask.isRecycled && !it.outlineMask.isRecycled) return it
        }
        val alphaBmp = try { BitmapFactory.decodeFile(key) } catch (_: Throwable) { null } ?: return null
        val outlineBmp = buildContourOutlineBitmap(alphaBmp)
        if (frameCache.size > 24) {
            val firstKey = frameCache.keys.firstOrNull()
            if (firstKey != null) frameCache.remove(firstKey)
        }
        val pair = SubjectMaskFrame(alphaBmp, outlineBmp)
        frameCache[key] = pair
        return pair
    }

    private fun buildContourOutlineBitmap(alphaMask: Bitmap): Bitmap {
        val w = alphaMask.width
        val h = alphaMask.height
        val src = IntArray(w * h)
        alphaMask.getPixels(src, 0, w, 0, 0, w, h)
        val edge = IntArray(w * h)
        val rad = max(2, min(w, h) / 72)
        for (y in rad until h - rad) {
            val rowOff = y * w
            for (x in rad until w - rad) {
                val aC = (src[rowOff + x] ushr 24) and 0xFF
                if (aC < 120) continue
                val aL = (src[rowOff + x - rad] ushr 24) and 0xFF
                val aR = (src[rowOff + x + rad] ushr 24) and 0xFF
                val aU = (src[(y - rad) * w + x] ushr 24) and 0xFF
                val aD = (src[(y + rad) * w + x] ushr 24) and 0xFF
                val minNeighbor = min(min(aL, aR), min(aU, aD))
                val edgeStrength = (aC - minNeighbor).coerceIn(0, 255)
                if (edgeStrength > 40) {
                    val outA = (edgeStrength * 1.4f).roundToInt().coerceIn(0, 255)
                    edge[rowOff + x] = (outA shl 24) or 0x00FFFFFF
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(edge, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Draws Subject FX (Neon Outline, Aura Glow, Clone Echo, Electric Rim, Spotlight Pop, Holo Scan)
     * strictly mapped to the detected offline character mask (works identically in Preview & Export!).
     */
    fun drawSubjectFxOverlay(
        canvas: Canvas,
        fx: EffectsVisualItem,
        globalTimeMs: Long,
        w: Float,
        h: Float
    ) {
        val endMs = fx.startMs + fx.durationMs
        if (globalTimeMs !in fx.startMs..endMs) return

        val elapsedMs = (globalTimeMs - fx.startMs).coerceAtLeast(0L)
        val tSec = globalTimeMs / 1000f
        val amp = (fx.intensity / 100f).coerceIn(0.1f, 1.0f)
        val speed = fx.speed.coerceIn(0.3f, 5f)
        val pulse = 0.72f + 0.28f * sin(tSec * 5.2f * speed)
        val maskFrame = loadMaskFrameAt(fx.subjectMaskPath, elapsedMs)
        val dst = RectF(0f, 0f, w, h)
        val colorInt = if (fx.colorHex == 0xFFFFFFFFL || fx.colorHex == 0L) 0xFF00E5FF.toInt() else fx.colorHex.toInt()
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)

        if (maskFrame == null) {
            // Instant stylish fallback halo while offline character mask initializes
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            if (fx.type == "subject_spotlight_pop") {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((120 * amp).roundToInt().coerceIn(20, 180), 0, 0, 0)
                canvas.drawRect(dst, paint)
            } else {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(4f, w * 0.01f) * amp
                paint.color = Color.argb((185 * amp * pulse).roundToInt().coerceIn(40, 240), r, g, b)
                canvas.drawOval(w * 0.24f, h * 0.14f, w * 0.76f, h * 0.90f, paint)
            }
            return
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        when (fx.type) {
            "subject_neon_outline" -> {
                // Soft outer neon bloom + crisp inner outline hugging the character contour
                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, r, g, b), PorterDuff.Mode.SRC_IN)
                paint.alpha = (165 * amp * pulse).roundToInt().coerceIn(40, 235)
                val spread = max(2.5f, w * 0.008f) * amp
                for (ang in 0 until 6) {
                    val rad = ang * (PI / 3.0)
                    canvas.save()
                    canvas.translate((cos(rad) * spread).toFloat(), (sin(rad) * spread).toFloat())
                    canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
                    canvas.restore()
                }
                paint.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
                paint.alpha = (230 * amp).roundToInt().coerceIn(70, 255)
                canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
            }

            "subject_aura_glow" -> {
                // Pulsing anime energy aura expanding outward from character silhouette
                val layers = 4
                for (i in layers downTo 1) {
                    val s = 1f + (i * 0.032f * amp) * (0.85f + 0.25f * sin(tSec * 6f * speed - i))
                    paint.colorFilter = PorterDuffColorFilter(Color.argb(255, r, g, b), PorterDuff.Mode.SRC_IN)
                    paint.alpha = ((95f / i) * amp * pulse).roundToInt().coerceIn(18, 175)
                    canvas.save()
                    canvas.scale(s, s, w * 0.5f, h * 0.52f)
                    canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
                    canvas.restore()
                }
            }

            "subject_clone_echo" -> {
                // Split ghost silhouette clones radiating left & right from the character
                val shift = w * 0.085f * amp * (0.45f + 0.55f * sin(tSec * 4.2f * speed).let { it * it })
                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, 255, 50, 120), PorterDuff.Mode.SRC_IN)
                paint.alpha = (135 * amp).roundToInt().coerceIn(30, 185)
                canvas.save(); canvas.translate(-shift, 0f)
                canvas.drawBitmap(maskFrame.alphaMask, null, dst, paint)
                canvas.restore()

                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, 0, 229, 255), PorterDuff.Mode.SRC_IN)
                paint.alpha = (135 * amp).roundToInt().coerceIn(30, 185)
                canvas.save(); canvas.translate(shift, 0f)
                canvas.drawBitmap(maskFrame.alphaMask, null, dst, paint)
                canvas.restore()
            }

            "subject_electric_rim" -> {
                // High-voltage jittering cyan/gold rim sparks around character outline
                val jx = sin(tSec * 48f * speed) * w * 0.008f * amp
                val jy = cos(tSec * 39f * speed) * h * 0.008f * amp
                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, 56, 189, 248), PorterDuff.Mode.SRC_IN)
                paint.alpha = (220 * amp).roundToInt().coerceIn(60, 255)
                canvas.save(); canvas.translate(jx, jy)
                canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
                canvas.restore()

                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, 250, 204, 21), PorterDuff.Mode.SRC_IN)
                paint.alpha = (195 * amp).roundToInt().coerceIn(50, 255)
                canvas.save(); canvas.translate(-jx * 1.2f, -jy * 1.2f)
                canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
                canvas.restore()
            }

            "subject_spotlight_pop" -> {
                // Darkens ONLY the background while keeping the detected character untouched & highlighted!
                val saveId = canvas.saveLayer(dst, null)
                val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.argb((175 * amp).roundToInt().coerceIn(30, 215), 4, 6, 12)
                }
                canvas.drawRect(dst, dimPaint)
                val punchPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                }
                canvas.drawBitmap(maskFrame.alphaMask, null, dst, punchPaint)
                canvas.restoreToCount(saveId)

                // Subtle rim light on character edge
                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, 255, 244, 214), PorterDuff.Mode.SRC_IN)
                paint.alpha = (95 * amp).roundToInt().coerceIn(20, 150)
                canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
            }

            else -> { // "subject_holo_scan"
                val saveId = canvas.saveLayer(dst, null)
                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, r, g, b), PorterDuff.Mode.SRC_IN)
                paint.alpha = (90 * amp).roundToInt().coerceIn(20, 145)
                canvas.drawBitmap(maskFrame.alphaMask, null, dst, paint)

                val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                    style = Paint.Style.FILL
                }
                val bandY = ((tSec * 0.55f * speed) % 1.2f - 0.1f) * h
                scanPaint.shader = LinearGradient(
                    0f, bandY - h * 0.08f, 0f, bandY + h * 0.08f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((230 * amp).roundToInt(), r, g, b), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(dst, scanPaint)
                canvas.restoreToCount(saveId)

                paint.colorFilter = PorterDuffColorFilter(Color.argb(255, r, g, b), PorterDuff.Mode.SRC_IN)
                paint.alpha = (210 * amp * pulse).roundToInt().coerceIn(50, 245)
                canvas.drawBitmap(maskFrame.outlineMask, null, dst, paint)
            }
        }
    }
}
