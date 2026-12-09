package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * On-device AI Subject Cutout & Frame Extractor for Make Effects v2.
 * Uses Google Play Services ML Kit Subject Segmentation (near-zero APK bloat)
 * with a clean center-saliency soft cutout fallback if Play Services model is offline.
 */
object SubjectCutoutEngine {

    private val bitmapMemCache = ConcurrentHashMap<String, Bitmap>()

    /**
     * Resolves either a single PNG path or a frame-by-frame sequence descriptor ("seq:<dir>|<stepMs>|<count>").
     */
    fun loadCutoutFrameAt(path: String?, elapsedMs: Long): Bitmap? {
        if (path.isNullOrBlank()) return null
        if (!path.startsWith("seq:")) return loadCachedBitmap(path)
        val parts = path.removePrefix("seq:").split("|")
        if (parts.size < 3) return null
        val dir = parts[0]
        val stepMs = parts[1].toLongOrNull()?.coerceAtLeast(40L) ?: 160L
        val count = parts[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
        val idx = (elapsedMs.coerceAtLeast(0L) / stepMs).toInt().coerceIn(0, count - 1)
        return loadCachedBitmap("$dir/f_$idx.png")
    }

    /**
     * Extracts either a single clean cutout (for photos) or a frame-by-frame ML cutout sequence (for videos).
     * mode: "person" keeps only the subject; "background" removes the subject and keeps only the background.
     */
    suspend fun extractCleanCutoutToCache(
        context: Context,
        clip: VideoClipItem?,
        startMs: Long,
        durationMs: Long,
        mode: String,
        cacheTag: String,
        maxDim: Int = 540,
        onProgress: (Float) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        if (clip == null) return@withContext null
        val isBgMode = mode == "background"

        if (clip.isPhoto) {
            onProgress(0.25f)
            val raw = extractVideoFrame(context, clip, startMs, maxDim) ?: return@withContext null
            val fg = segmentSubjectWithMlKit(raw) ?: buildFallbackSoftCutout(raw)
            val finalBmp = if (isBgMode) subtractForegroundFromRaw(raw, fg) else fg
            if (fg !== finalBmp && !fg.isRecycled) fg.recycle()
            if (raw !== finalBmp && !raw.isRecycled) raw.recycle()
            onProgress(1f)
            return@withContext saveBitmapToCache(context, finalBmp, "clean_${mode}_${cacheTag}.png", isPng = true)
        }

        // Video: Frame-by-frame ML segmentation sequence (~6 fps, capped at 36 frames for fast on-device speed)
        val spanMs = durationMs.coerceIn(400L, 12_000L)
        val stepMs = (spanMs / 36L).coerceAtLeast(160L)
        val frameCount = ((spanMs / stepMs).toInt() + 1).coerceIn(1, 36)

        val seqDir = File(File(context.cacheDir, "make_effects_assets"), "seq_${mode}_${cacheTag}")
        if (!seqDir.exists()) seqDir.mkdirs()

        val src = clip.playbackSourceString() ?: return@withContext null
        val retriever = MediaMetadataRetriever()
        val options = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        val segmenter = try { SubjectSegmentation.getClient(options) } catch (_: Throwable) { null }

        var savedCount = 0
        try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                retriever.setDataSource(context, Uri.parse(src))
            } else {
                retriever.setDataSource(src)
            }
            for (i in 0 until frameCount) {
                val sampleMs = (startMs + i * stepMs).coerceIn(0L, (clip.durationMs - 50L).coerceAtLeast(0L))
                val rawBmp = retriever.getFrameAtTime(sampleMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(sampleMs * 1000L)
                    ?: continue
                val scaled = scaleDownIfNeeded(rawBmp, maxDim)
                val fg = if (segmenter != null) {
                    segmentBitmapWithClient(segmenter, scaled) ?: buildFallbackSoftCutout(scaled)
                } else {
                    buildFallbackSoftCutout(scaled)
                }
                val finalBmp = if (isBgMode) subtractForegroundFromRaw(scaled, fg) else fg
                val outFile = File(seqDir, "f_$savedCount.png")
                FileOutputStream(outFile).use { fos ->
                    finalBmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
                }
                if (savedCount < 16) {
                    bitmapMemCache[outFile.absolutePath] = finalBmp
                } else if (!finalBmp.isRecycled) {
                    finalBmp.recycle()
                }
                if (fg !== finalBmp && !fg.isRecycled) fg.recycle()
                if (scaled !== finalBmp && !scaled.isRecycled) scaled.recycle()
                savedCount++
                onProgress((i + 1).toFloat() / frameCount.toFloat())
            }
        } catch (_: Exception) {
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try { segmenter?.close() } catch (_: Exception) {}
        }

        if (savedCount <= 0) return@withContext null
        "seq:${seqDir.absolutePath}|$stepMs|$savedCount"
    }

    private suspend fun segmentBitmapWithClient(
        segmenter: com.google.mlkit.vision.segmentation.subject.SubjectSegmenter,
        src: Bitmap
    ): Bitmap? = withTimeoutOrNull(4500L) {
        suspendCancellableCoroutine { cont ->
            try {
                val input = InputImage.fromBitmap(src, 0)
                segmenter.process(input)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.foregroundBitmap)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Throwable) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    private fun subtractForegroundFromRaw(raw: Bitmap, fg: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(raw, 0f, 0f, null)
        val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        c.drawBitmap(fg, null, android.graphics.Rect(0, 0, raw.width, raw.height), erasePaint)
        return out
    }

    fun loadCachedBitmap(path: String?): Bitmap? {
        if (path.isNullOrBlank()) return null
        bitmapMemCache[path]?.let { if (!it.isRecycled) return it }
        val f = File(path)
        if (!f.exists()) return null
        val bmp = try {
            BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Exception) {
            null
        }
        if (bmp != null) {
            if (bitmapMemCache.size > 20) {
                bitmapMemCache.clear()
            }
            bitmapMemCache[path] = bmp
        }
        return bmp
    }

    suspend fun extractFrameToCache(
        context: Context,
        clip: VideoClipItem?,
        frameMs: Long,
        cacheTag: String,
        maxDim: Int = 720
    ): String? = withContext(Dispatchers.IO) {
        if (clip == null) return@withContext null
        val raw = extractVideoFrame(context, clip, frameMs, maxDim) ?: return@withContext null
        saveBitmapToCache(context, raw, "frame_${cacheTag}_${frameMs}.jpg", isPng = false)
    }

    suspend fun extractSubjectCutoutToCache(
        context: Context,
        clip: VideoClipItem?,
        frameMs: Long,
        cacheTag: String,
        maxDim: Int = 720
    ): String? = withContext(Dispatchers.IO) {
        if (clip == null) return@withContext null
        val raw = extractVideoFrame(context, clip, frameMs, maxDim) ?: return@withContext null
        val cutout = segmentSubjectWithMlKit(raw) ?: buildFallbackSoftCutout(raw)
        if (cutout !== raw && !raw.isRecycled) {
            raw.recycle()
        }
        saveBitmapToCache(context, cutout, "cutout_${cacheTag}_${frameMs}.png", isPng = true)
    }

    private fun extractVideoFrame(
        context: Context,
        clip: VideoClipItem,
        frameMs: Long,
        maxDim: Int
    ): Bitmap? {
        val src = clip.playbackSourceString() ?: return null
        if (clip.isPhoto) {
            return try {
                val bmp = if (src.startsWith("content://") || src.startsWith("file://")) {
                    val uri = Uri.parse(src)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    }
                    val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    val sample = (longest / maxDim.coerceAtLeast(360)).coerceAtLeast(1)
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } else {
                    BitmapFactory.decodeFile(src)
                } ?: return null
                scaleDownIfNeeded(bmp, maxDim)
            } catch (_: Exception) {
                null
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                retriever.setDataSource(context, Uri.parse(src))
            } else {
                retriever.setDataSource(src)
            }
            val clampedMs = frameMs.coerceIn(0L, (clip.durationMs - 50L).coerceAtLeast(0L))
            val bmp = retriever.getFrameAtTime(clampedMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
                ?: return null
            scaleDownIfNeeded(bmp, maxDim)
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private suspend fun segmentSubjectWithMlKit(src: Bitmap): Bitmap? {
        return withTimeoutOrNull(7500L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val options = SubjectSegmenterOptions.Builder()
                        .enableForegroundBitmap()
                        .build()
                    val segmenter = SubjectSegmentation.getClient(options)
                    val input = InputImage.fromBitmap(src, 0)
                    segmenter.process(input)
                        .addOnSuccessListener { result ->
                            val fg = result.foregroundBitmap
                            try { segmenter.close() } catch (_: Exception) {}
                            if (cont.isActive) cont.resume(fg)
                        }
                        .addOnFailureListener {
                            try { segmenter.close() } catch (_: Exception) {}
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    /**
     * Graceful portrait-ellipse feathered fallback if device lacks Play Services ML Kit model.
     */
    private fun buildFallbackSoftCutout(src: Bitmap): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        maskPaint.shader = RadialGradient(
            w * 0.5f,
            h * 0.48f,
            minOf(w, h) * 0.48f,
            intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
            floatArrayOf(0f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        c.drawBitmap(src, 0f, 0f, imgPaint)
        return out
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bmp
        val scale = maxDim.toFloat() / longest.toFloat()
        val nw = (w * scale).toInt().coerceAtLeast(64)
        val nh = (h * scale).toInt().coerceAtLeast(64)
        val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
        if (scaled !== bmp && !bmp.isRecycled) bmp.recycle()
        return scaled
    }

    private fun saveBitmapToCache(
        context: Context,
        bmp: Bitmap,
        fileName: String,
        isPng: Boolean
    ): String? {
        return try {
            val dir = File(context.cacheDir, "make_effects_assets")
            if (!dir.exists()) dir.mkdirs()
            val out = File(dir, fileName)
            FileOutputStream(out).use { fos ->
                if (isPng) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                } else {
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
            }
            bitmapMemCache[out.absolutePath] = bmp
            out.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
