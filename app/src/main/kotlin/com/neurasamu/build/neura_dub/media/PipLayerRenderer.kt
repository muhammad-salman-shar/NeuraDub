package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.neurasamu.build.neura_dub.model.PipClipItem
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt

data class ImportedPipMedia(
    val localPathOrUri: String,
    val isPhoto: Boolean,
    val label: String,
    val width: Int,
    val height: Int,
    val durationMs: Long
)

/**
 * Shared PIP Media Loader & Canvas Compositor used identically by
 * Live Preview (InteractivePipStageOverlay) and MP4 Export (StudioExportEngine).
 */
object PipLayerRenderer {

    private val photoMemCache = ConcurrentHashMap<String, Bitmap>()
    private val videoFrameCache = ConcurrentHashMap<String, Bitmap>()
    private val retrieverCache = ConcurrentHashMap<String, MediaMetadataRetriever>()

    fun importPipMedia(context: Context, uri: Uri): ImportedPipMedia? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}

            val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            var displayName = "PIP Media"
            try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val n = c.getString(idx)
                            if (!n.isNullOrBlank()) displayName = n.substringBeforeLast('.')
                        }
                    }
                }
            } catch (_: Throwable) {}

            val isVideo = mime.startsWith("video/") ||
                displayName.lowercase().endsWith(".mp4") ||
                displayName.lowercase().endsWith(".mov") ||
                displayName.lowercase().endsWith(".mkv")

            val dir = File(context.filesDir, "pip_media")
            if (!dir.exists()) dir.mkdirs()

            if (!isVideo) {
                val bmp = decodeImageWithExif(context, uri, maxDim = 1600) ?: return null
                val outFile = File(dir, "pip_img_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
                }
                photoMemCache[outFile.absolutePath] = bmp
                ImportedPipMedia(
                    localPathOrUri = outFile.absolutePath,
                    isPhoto = true,
                    label = displayName.ifBlank { "PIP Photo" },
                    width = bmp.width.coerceAtLeast(1),
                    height = bmp.height.coerceAtLeast(1),
                    durationMs = 3000L
                )
            } else {
                // Copy video locally if reasonable size (<= 64MB) so drafts & export always work cleanly
                var resolvedPath = uri.toString()
                try {
                    val outFile = File(dir, "pip_vid_${System.currentTimeMillis()}.mp4")
                    var totalBytes = 0L
                    var tooBig = false
                    context.contentResolver.openInputStream(uri)?.use { ins ->
                        FileOutputStream(outFile).use { fos ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                totalBytes += r
                                if (totalBytes > 64L * 1024L * 1024L) {
                                    tooBig = true
                                    break
                                }
                                fos.write(buf, 0, r)
                            }
                        }
                    }
                    if (!tooBig && outFile.exists() && outFile.length() > 0L) {
                        resolvedPath = outFile.absolutePath
                    } else if (outFile.exists()) {
                        outFile.delete()
                    }
                } catch (_: Throwable) {}

                var w = 720
                var h = 1280
                var durMs = 4000L
                val r = MediaMetadataRetriever()
                try {
                    if (resolvedPath.startsWith("content://") || resolvedPath.startsWith("file://")) {
                        r.setDataSource(context, Uri.parse(resolvedPath))
                    } else {
                        r.setDataSource(resolvedPath)
                    }
                    val rawW = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
                    val rawH = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
                    val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot % 180 != 0) {
                        w = rawH.coerceAtLeast(1)
                        h = rawW.coerceAtLeast(1)
                    } else {
                        w = rawW.coerceAtLeast(1)
                        h = rawH.coerceAtLeast(1)
                    }
                    durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(500L) ?: 4000L
                } catch (_: Throwable) {
                } finally {
                    try { r.release() } catch (_: Throwable) {}
                }

                ImportedPipMedia(
                    localPathOrUri = resolvedPath,
                    isPhoto = false,
                    label = displayName.ifBlank { "PIP Video" },
                    width = w,
                    height = h,
                    durationMs = durMs
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeImageWithExif(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        var orientation = ExifInterface.ORIENTATION_NORMAL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                context.contentResolver.openInputStream(uri)?.use { ins ->
                    orientation = ExifInterface(ins).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            } catch (_: Throwable) {}
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (longest / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return raw
        }
        return try {
            val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (out !== raw && !raw.isRecycled) raw.recycle()
            out
        } catch (_: Throwable) {
            raw
        }
    }

    fun getPipBitmapAt(context: Context?, clip: PipClipItem, globalTimeMs: Long): Bitmap? {
        val elapsedMs = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        if (!clip.cutoutPath.isNullOrBlank()) {
            val cut = SubjectCutoutEngine.loadCutoutFrameAt(clip.cutoutPath, elapsedMs)
            if (cut != null && !cut.isRecycled) return cut
        }
        if (clip.isPhoto) {
            photoMemCache[clip.uriString]?.let { if (!it.isRecycled) return it }
            val loaded = try {
                val f = File(clip.uriString)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)
                else if (context != null && (clip.uriString.startsWith("content://") || clip.uriString.startsWith("file://"))) {
                    decodeImageWithExif(context, Uri.parse(clip.uriString), 1440)
                } else null
            } catch (_: Throwable) {
                null
            }
            if (loaded != null) {
                if (photoMemCache.size > 20) photoMemCache.clear()
                photoMemCache[clip.uriString] = loaded
            }
            return loaded
        }

        // Video PIP frame lookup quantized to 40ms (~25fps) with hardware-scaled OPTION_CLOSEST
        val srcTimeMs = (clip.trimStartMs + (elapsedMs * clip.speed.coerceIn(0.25f, 4f)).toLong())
            .coerceIn(0L, (clip.sourceDurationMs - 30L).coerceAtLeast(0L))
        val bucket = srcTimeMs / 40L
        val key = "${clip.uriString}#$bucket"
        videoFrameCache[key]?.let { if (!it.isRecycled) return it }
        return decodeVideoPipFrame(context, clip.uriString, srcTimeMs, key)
    }

    /**
     * Non-blocking cache lookup for 60fps UI Canvas draw; falls back to nearest cached frame
     * while IO prefetcher decodes the exact bucket in the background.
     */
    fun getCachedPipVideoFrameOrNearest(clip: PipClipItem, globalTimeMs: Long): Bitmap? {
        val elapsedMs = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        val srcTimeMs = (clip.trimStartMs + (elapsedMs * clip.speed.coerceIn(0.25f, 4f)).toLong())
            .coerceIn(0L, (clip.sourceDurationMs - 30L).coerceAtLeast(0L))
        val bucket = srcTimeMs / 40L
        val exactKey = "${clip.uriString}#$bucket"
        videoFrameCache[exactKey]?.let { if (!it.isRecycled) return it }
        // Nearest already-decoded frame for this clip so preview never flickers blank
        val prefix = "${clip.uriString}#"
        var bestBmp: Bitmap? = null
        var bestDist = Long.MAX_VALUE
        for ((k, bmp) in videoFrameCache) {
            if (!k.startsWith(prefix) || bmp.isRecycled) continue
            val b = k.removePrefix(prefix).toLongOrNull() ?: continue
            val d = kotlin.math.abs(b - bucket)
            if (d < bestDist) {
                bestDist = d
                bestBmp = bmp
            }
        }
        return bestBmp
    }

    /**
     * Called on Dispatchers.IO by InteractivePipStageOverlay to decode active video PIP frames
     * smoothly without blocking the Compose UI thread.
     */
    fun prefetchVideoPipFrameIo(context: Context, clip: PipClipItem, globalTimeMs: Long): Boolean {
        if (clip.isPhoto || !clip.cutoutPath.isNullOrBlank()) return false
        val endMs = clip.startTimeMs + clip.durationMs
        if (globalTimeMs !in clip.startTimeMs..endMs) return false
        val elapsedMs = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        val srcTimeMs = (clip.trimStartMs + (elapsedMs * clip.speed.coerceIn(0.25f, 4f)).toLong())
            .coerceIn(0L, (clip.sourceDurationMs - 30L).coerceAtLeast(0L))
        val bucket = srcTimeMs / 40L
        val key = "${clip.uriString}#$bucket"
        if (videoFrameCache[key]?.let { !it.isRecycled } == true) return false
        return decodeVideoPipFrame(context, clip.uriString, srcTimeMs, key) != null
    }

    private fun decodeVideoPipFrame(
        context: Context?,
        uriString: String,
        srcTimeMs: Long,
        cacheKey: String
    ): Bitmap? {
        return try {
            val retriever = retrieverCache.getOrPut(uriString) {
                MediaMetadataRetriever().apply {
                    if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                        if (context != null) setDataSource(context, Uri.parse(uriString))
                    } else {
                        setDataSource(uriString)
                    }
                }
            }
            val raw = synchronized(retriever) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        srcTimeMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        640,
                        640
                    ) ?: retriever.getScaledFrameAtTime(
                        srcTimeMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        640,
                        640
                    )
                } else {
                    retriever.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            } ?: return null

            val longest = maxOf(raw.width, raw.height).coerceAtLeast(1)
            val frame = if (longest > 640) {
                val s = 640f / longest.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * s).toInt().coerceAtLeast(32),
                    (raw.height * s).toInt().coerceAtLeast(32),
                    true
                )
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
                scaled
            } else raw

            if (videoFrameCache.size > 48) {
                val toRemove = videoFrameCache.keys.take(16)
                toRemove.forEach { videoFrameCache.remove(it) }
            }
            videoFrameCache[cacheKey] = frame
            frame
        } catch (_: Throwable) {
            null
        }
    }

    fun computePipBoxSizePx(clip: PipClipItem, stageW: Float, stageH: Float): Pair<Float, Float> {
        val cw = (clip.cropRight - clip.cropLeft).coerceIn(0.08f, 1f)
        val ch = (clip.cropBottom - clip.cropTop).coerceIn(0.08f, 1f)
        val effAspect = (clip.aspectRatio.coerceIn(0.2f, 4.0f) * (cw / ch)).coerceIn(0.2f, 4.0f)
        val boxW = (stageW * clip.widthFrac.coerceIn(0.10f, 1.35f)).coerceAtLeast(36f)
        val boxH = (boxW / effAspect).coerceIn(36f, stageH * 1.45f)
        return boxW to boxH
    }

    fun drawPipClips(
        canvas: Canvas,
        context: Context?,
        pipClips: List<PipClipItem>,
        globalTimeMs: Long,
        stageW: Float,
        stageH: Float,
        preferCachedVideoOnly: Boolean = false
    ) {
        if (pipClips.isEmpty() || stageW <= 2f || stageH <= 2f) return
        for (clip in pipClips) {
            val endMs = clip.startTimeMs + clip.durationMs
            if (globalTimeMs !in clip.startTimeMs..endMs) continue
            drawSinglePip(canvas, context, clip, globalTimeMs, stageW, stageH, preferCachedVideoOnly)
        }
    }

    private fun drawSinglePip(
        canvas: Canvas,
        context: Context?,
        rawClip: PipClipItem,
        globalTimeMs: Long,
        stageW: Float,
        stageH: Float,
        preferCachedVideoOnly: Boolean
    ) {
        val clip = UniversalKeyframeEngine.resolvePipClipAt(rawClip, globalTimeMs)
        val rawBmp = if (preferCachedVideoOnly && !clip.isPhoto && clip.cutoutPath.isNullOrBlank()) {
            getCachedPipVideoFrameOrNearest(clip, globalTimeMs) ?: return
        } else {
            getPipBitmapAt(context, clip, globalTimeMs) ?: return
        }
        if (rawBmp.isRecycled || rawBmp.width <= 0 || rawBmp.height <= 0) return
        val keyedBmp = if (clip.chromaKeyEnabled) {
            ChromaKeyEngine.applyChromaKeyToBitmap(
                rawBmp,
                clip.chromaKeyColorHex,
                clip.chromaKeyStrength,
                clip.chromaKeyFeather,
                clip.chromaKeyShadow,
                clip.chromaKeySpill
            )
        } else rawBmp
        val bmp = if (clip.blurRadius > 0.5f) {
            val blurred = MultiTrackLayerCompositor.applyLayerBlur(keyedBmp, clip.blurRadius, isExport = (stageW > 1100f))
            if (keyedBmp !== rawBmp && blurred !== keyedBmp && !keyedBmp.isRecycled) keyedBmp.recycle()
            blurred
        } else keyedBmp

        val (boxW, boxH) = computePipBoxSizePx(clip, stageW, stageH)
        val halfW = boxW * 0.5f
        val halfH = boxH * 0.5f

        // Compute In/Out animation transform
        val elapsed = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        val remain = (clip.startTimeMs + clip.durationMs - globalTimeMs).coerceAtLeast(0L)
        val animDur = minOf(420L, clip.durationMs / 3L).coerceAtLeast(100L)
        val inT = (elapsed.toFloat() / animDur.toFloat()).coerceIn(0f, 1f)
        val outT = (remain.toFloat() / animDur.toFloat()).coerceIn(0f, 1f)
        val easeIn = 1f - (1f - inT) * (1f - inT)
        val easeOut = 1f - (1f - outT) * (1f - outT)

        var animAlpha = 1f
        var animScale = 1f
        var animDx = 0f
        var animDy = 0f

        when (clip.animationIn) {
            "fade" -> animAlpha *= easeIn
            "zoom_in" -> { animScale *= (0.35f + 0.65f * easeIn); animAlpha *= easeIn }
            "pop" -> animScale *= if (inT < 0.7f) 0.4f + 0.72f * (inT / 0.7f) else 1.12f - 0.12f * ((inT - 0.7f) / 0.3f)
            "slide_left" -> animDx += (1f - easeIn) * stageW * 0.38f
            "slide_right" -> animDx -= (1f - easeIn) * stageW * 0.38f
            "slide_up" -> animDy += (1f - easeIn) * stageH * 0.32f
        }
        when (clip.animationOut) {
            "fade" -> animAlpha *= easeOut
            "zoom_out" -> { animScale *= (0.35f + 0.65f * easeOut); animAlpha *= easeOut }
            "slide_left" -> animDx -= (1f - easeOut) * stageW * 0.38f
            "slide_right" -> animDx += (1f - easeOut) * stageW * 0.38f
        }

        val cx = clip.x.coerceIn(0f, 1f) * stageW + animDx
        val cy = clip.y.coerceIn(0f, 1f) * stageH + animDy
        val finalAlpha = (clip.opacity.coerceIn(0f, 1f) * animAlpha * 255f).roundToInt().coerceIn(0, 255)
        if (finalAlpha <= 1) return

        val srcRect = Rect(
            (clip.cropLeft.coerceIn(0f, 0.92f) * bmp.width).roundToInt().coerceIn(0, bmp.width - 1),
            (clip.cropTop.coerceIn(0f, 0.92f) * bmp.height).roundToInt().coerceIn(0, bmp.height - 1),
            (clip.cropRight.coerceIn(0.08f, 1f) * bmp.width).roundToInt().coerceIn(1, bmp.width),
            (clip.cropBottom.coerceIn(0.08f, 1f) * bmp.height).roundToInt().coerceIn(1, bmp.height)
        )
        val dstRect = RectF(-halfW, -halfH, halfW, halfH)

        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = finalAlpha
            val cf = buildPipFilterMatrix(clip.filterPresetId)
            if (cf != null) colorFilter = ColorMatrixColorFilter(cf)
            val bmKey = clip.blendMode.lowercase()
            if (bmKey != "normal" && bmKey.isNotBlank()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    blendMode = when (bmKey) {
                        "lighten" -> BlendMode.LIGHTEN
                        "screen" -> BlendMode.SCREEN
                        "multiply" -> BlendMode.MULTIPLY
                        "overlay" -> BlendMode.OVERLAY
                        "add" -> BlendMode.PLUS
                        "darken" -> BlendMode.DARKEN
                        else -> BlendMode.SRC_OVER
                    }
                } else {
                    xfermode = PorterDuffXfermode(
                        when (bmKey) {
                            "lighten" -> PorterDuff.Mode.LIGHTEN
                            "screen" -> PorterDuff.Mode.SCREEN
                            "multiply" -> PorterDuff.Mode.MULTIPLY
                            "overlay" -> PorterDuff.Mode.OVERLAY
                            "add" -> PorterDuff.Mode.ADD
                            "darken" -> PorterDuff.Mode.DARKEN
                            else -> PorterDuff.Mode.SRC_OVER
                        }
                    )
                }
            }
        }

        canvas.save()
        try {
            canvas.translate(cx, cy)
            if (clip.rotationDeg != 0f) canvas.rotate(clip.rotationDeg)
            val sx = animScale * (if (clip.flipHorizontal) -1f else 1f)
            canvas.scale(sx, animScale)

            val hasMask = clip.maskShape != "none" && clip.maskShape.isNotBlank()
            val cornerPx = min(boxW, boxH) * clip.cornerRadius.coerceIn(0f, 0.5f)

            if (hasMask) {
                val layer = canvas.saveLayer(-halfW - 24f, -halfH - 24f, halfW + 24f, halfH + 24f, null)
                try {
                    canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
                    val shapePath = ParametricMaskRenderer.buildShapePath(clip.maskShape, boxW, boxH, clip.cornerRadius)
                    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                        val blurPx = min(boxW, boxH) * 0.08f * clip.maskFeather.coerceIn(0f, 1f)
                        if (blurPx >= 1.5f) {
                            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                        }
                    }
                    canvas.drawPath(shapePath, maskPaint)
                } finally {
                    canvas.restoreToCount(layer)
                }
            } else if (cornerPx > 1f) {
                val clipPath = Path().apply {
                    addRoundRect(dstRect, cornerPx, cornerPx, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
            }

            if (clip.borderWidthDp > 0.2f && !hasMask) {
                val borderPx = (clip.borderWidthDp * (stageW / 360f)).coerceIn(1.5f, 24f)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = borderPx
                    color = clip.borderColorHex.toInt()
                    alpha = finalAlpha
                }
                if (cornerPx > 1f) {
                    canvas.drawRoundRect(dstRect, cornerPx, cornerPx, borderPaint)
                } else {
                    canvas.drawRect(dstRect, borderPaint)
                }
            }
        } finally {
            canvas.restore()
            if (bmp !== rawBmp && !bmp.isRecycled) bmp.recycle()
        }
    }

    private fun buildPipFilterMatrix(presetId: String): ColorMatrix? {
        return when (presetId) {
            "vivid" -> ColorMatrix().apply { setSaturation(1.42f) }
            "bw" -> ColorMatrix().apply { setSaturation(0f) }
            "warm" -> ColorMatrix(floatArrayOf(
                1.14f, 0f, 0f, 0f, 8f,
                0f, 1.03f, 0f, 0f, 2f,
                0f, 0f, 0.86f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            ))
            "cool" -> ColorMatrix(floatArrayOf(
                0.88f, 0f, 0f, 0f, -5f,
                0f, 1.02f, 0f, 0f, 2f,
                0f, 0f, 1.16f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            ))
            "vintage" -> ColorMatrix(floatArrayOf(
                0.96f, 0.14f, 0.05f, 0f, 10f,
                0.04f, 0.92f, 0.06f, 0f, 6f,
                0.02f, 0.08f, 0.78f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f
            ))
            "cinema" -> ColorMatrix(floatArrayOf(
                1.12f, 0f, 0f, 0f, -12f,
                0f, 1.08f, 0f, 0f, -8f,
                0f, 0f, 1.15f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            ))
            "punch" -> ColorMatrix(floatArrayOf(
                1.22f, 0f, 0f, 0f, -18f,
                0f, 1.22f, 0f, 0f, -18f,
                0f, 0f, 1.22f, 0f, -18f,
                0f, 0f, 0f, 1f, 0f
            ))
            else -> null
        }
    }
}
