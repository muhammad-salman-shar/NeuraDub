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
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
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
    private val chromaKeyCache = object : LinkedHashMap<String, Bitmap>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 16
    }
    private val retrieverCache = ConcurrentHashMap<String, MediaMetadataRetriever>()
    private val exportSequentialDecoders = ConcurrentHashMap<String, SequentialPipVideoDecoder>()
    private val previewSequentialDecoders = ConcurrentHashMap<String, SequentialPipVideoDecoder>()
    private val previewDecoderLocks = ConcurrentHashMap<String, Any>()
    private const val PREVIEW_FRAME_BUCKET_MS = 33L

    fun releasePreviewVideoDecoders(keepClipIds: Set<String> = emptySet()) {
        val toDrop = previewSequentialDecoders.keys.filter { it !in keepClipIds }
        for (id in toDrop) {
            previewSequentialDecoders.remove(id)?.let { dec ->
                val lock = previewDecoderLocks.remove(id) ?: dec
                synchronized(lock) {
                    try { dec.release() } catch (_: Throwable) {}
                }
            }
        }
    }

    /**
     * Opens fast sequential hardware decoders for all video PIP clips before export starts.
     * Eliminates O(GOP) MediaMetadataRetriever random keyframe seeks (10x-30x faster export!).
     */
    fun beginExportSession(context: Context, pipClips: List<PipClipItem>) {
        endExportSession()
        for (clip in pipClips) {
            if (clip.isPhoto || !clip.cutoutPath.isNullOrBlank() || clip.uriString.isBlank()) continue
            try {
                val dec = SequentialPipVideoDecoder(
                    context = context,
                    uriString = clip.uriString,
                    startTrimMs = clip.trimStartMs.coerceAtLeast(0L),
                    maxDim = 720
                )
                if (dec.open()) {
                    exportSequentialDecoders[clip.id] = dec
                } else {
                    dec.release()
                }
            } catch (_: Throwable) {}
        }
    }

    fun endExportSession() {
        exportSequentialDecoders.values.forEach {
            try { it.release() } catch (_: Throwable) {}
        }
        exportSequentialDecoders.clear()
    }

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

        val srcTimeMs = PipEffectsRuntime.computePipSourceTimeMs(clip, globalTimeMs)

        // Fast-path during Export: O(1) sequential MediaCodec hardware decoder (no random keyframe seek!)
        exportSequentialDecoders[clip.id]?.let { seqDec ->
            seqDec.frameAtMs(srcTimeMs)?.let { if (!it.isRecycled) return it }
        }

        // Video PIP frame lookup quantized to 33ms (~30fps) buckets
        val bucket = srcTimeMs / PREVIEW_FRAME_BUCKET_MS
        val key = "${clip.uriString}#$bucket"
        videoFrameCache[key]?.let { if (!it.isRecycled) return it }
        return decodeVideoPipFrame(context, clip.uriString, srcTimeMs, key, fastSync = false)
    }

    /**
     * Non-blocking cache lookup for 60fps UI Canvas draw; falls back to nearest cached frame
     * while IO prefetcher decodes the exact bucket in the background.
     */
    fun getCachedPipVideoFrameOrNearest(clip: PipClipItem, globalTimeMs: Long): Bitmap? {
        val srcTimeMs = PipEffectsRuntime.computePipSourceTimeMs(clip, globalTimeMs)
        val bucket = srcTimeMs / PREVIEW_FRAME_BUCKET_MS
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
     * Build 30: Fast O(1) Sequential MediaCodec Preview Prefetcher (30fps, zero random keyframe stalls!)
     * Falls back to MediaMetadataRetriever only if hardware MediaCodec cannot open the stream or clip is reversed.
     */
    fun prefetchVideoPipFrameIo(context: Context, clip: PipClipItem, globalTimeMs: Long): Boolean {
        if (clip.isPhoto || !clip.cutoutPath.isNullOrBlank()) return false
        val endMs = clip.startTimeMs + clip.durationMs
        if (globalTimeMs !in clip.startTimeMs..endMs) return false
        val srcTimeMs = PipEffectsRuntime.computePipSourceTimeMs(clip, globalTimeMs)
        val bucket = srcTimeMs / PREVIEW_FRAME_BUCKET_MS
        val key = "${clip.uriString}#$bucket"
        if (videoFrameCache[key]?.let { !it.isRecycled } == true) return false

        if (!clip.isReversed) {
            val seqBmp = decodePreviewSequentialFrame(context, clip, srcTimeMs)
            if (seqBmp != null && !seqBmp.isRecycled) {
                if (videoFrameCache.size > 40) {
                    val toRemove = videoFrameCache.keys.take(12)
                    toRemove.forEach { videoFrameCache.remove(it) }
                }
                videoFrameCache[key] = seqBmp
                return true
            }
        }
        return decodeVideoPipFrame(context, clip.uriString, srcTimeMs, key, fastSync = true) != null
    }

    private fun decodePreviewSequentialFrame(
        context: Context,
        clip: PipClipItem,
        srcTimeMs: Long
    ): Bitmap? {
        val lock = previewDecoderLocks.computeIfAbsent(clip.id) { Any() }
        return synchronized(lock) {
            try {
                var dec = previewSequentialDecoders[clip.id]
                if (dec == null) {
                    if (previewSequentialDecoders.size >= 3) {
                        val oldestKey = previewSequentialDecoders.keys.firstOrNull { it != clip.id }
                        if (oldestKey != null) {
                            previewSequentialDecoders.remove(oldestKey)?.let { old ->
                                try { old.release() } catch (_: Throwable) {}
                            }
                        }
                    }
                    val fresh = SequentialPipVideoDecoder(
                        context = context,
                        uriString = clip.uriString,
                        startTrimMs = srcTimeMs.coerceAtLeast(0L),
                        maxDim = 540
                    )
                    if (fresh.open()) {
                        previewSequentialDecoders[clip.id] = fresh
                        dec = fresh
                    } else {
                        fresh.release()
                        return@synchronized null
                    }
                }
                val raw = dec.frameAtMs(srcTimeMs) ?: return@synchronized null
                if (raw.isRecycled) return@synchronized null
                raw.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun decodeVideoPipFrame(
        context: Context?,
        uriString: String,
        srcTimeMs: Long,
        cacheKey: String,
        fastSync: Boolean = false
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
            val optPrimary = if (fastSync) MediaMetadataRetriever.OPTION_CLOSEST_SYNC else MediaMetadataRetriever.OPTION_CLOSEST
            val raw = synchronized(retriever) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(srcTimeMs * 1000L, optPrimary, 540, 540)
                        ?: retriever.getScaledFrameAtTime(srcTimeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 540, 540)
                } else {
                    retriever.getFrameAtTime(srcTimeMs * 1000L, optPrimary)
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
        preferCachedVideoOnly: Boolean = false,
        skipClipIds: Set<String> = emptySet()
    ) {
        if (pipClips.isEmpty() || stageW <= 2f || stageH <= 2f) return
        for (clip in pipClips) {
            if (clip.id in skipClipIds) continue
            if (!PipEffectsRuntime.isPipActiveAt(clip, globalTimeMs)) continue
            drawSinglePipClip(canvas, context, clip, globalTimeMs, stageW, stageH, preferCachedVideoOnly, forceNormalBlend = false)
        }
    }

    fun drawSinglePipClip(
        canvas: Canvas,
        context: Context?,
        rawClip: PipClipItem,
        globalTimeMs: Long,
        stageW: Float,
        stageH: Float,
        preferCachedVideoOnly: Boolean = false,
        forceNormalBlend: Boolean = false
    ): Boolean {
        val clip = UniversalKeyframeEngine.resolvePipClipAt(rawClip, globalTimeMs)
        val rawBmp = if (preferCachedVideoOnly && !clip.isPhoto && clip.cutoutPath.isNullOrBlank()) {
            getCachedPipVideoFrameOrNearest(clip, globalTimeMs) ?: return false
        } else {
            getPipBitmapAt(context, clip, globalTimeMs) ?: return false
        }
        if (rawBmp.isRecycled || rawBmp.width <= 0 || rawBmp.height <= 0) return false
        var chromaFromCache = false
        val keyedBmp = if (clip.chromaKeyEnabled) {
            val cKey = "${System.identityHashCode(rawBmp)}_${rawBmp.width}x${rawBmp.height}_" +
                "${clip.chromaKeyColorHex}_${(clip.chromaKeyStrength * 100f).roundToInt()}_" +
                "${(clip.chromaKeyFeather * 100f).roundToInt()}_${(clip.chromaKeyShadow * 100f).roundToInt()}_" +
                "${(clip.chromaKeySpill * 100f).roundToInt()}"
            val cached = synchronized(chromaKeyCache) { chromaKeyCache[cKey] }
            if (cached != null && !cached.isRecycled) {
                chromaFromCache = true
                cached
            } else {
                val computed = ChromaKeyEngine.applyChromaKeyToBitmap(
                    rawBmp,
                    clip.chromaKeyColorHex,
                    clip.chromaKeyStrength,
                    clip.chromaKeyFeather,
                    clip.chromaKeyShadow,
                    clip.chromaKeySpill
                )
                if (computed !== rawBmp && !computed.isRecycled) {
                    synchronized(chromaKeyCache) { chromaKeyCache[cKey] = computed }
                    chromaFromCache = true
                }
                computed
            }
        } else rawBmp
        val bmp = if (clip.blurRadius > 0.5f) {
            val blurred = MultiTrackLayerCompositor.applyLayerBlur(keyedBmp, clip.blurRadius, isExport = (stageW > 1100f))
            if (!chromaFromCache && keyedBmp !== rawBmp && blurred !== keyedBmp && !keyedBmp.isRecycled) keyedBmp.recycle()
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

        // Build 26: Evaluate PiP-scoped effects plan (Adjust, Effects, Animations, Parametric Masks)
        val scopedPlan = clip.effectsPlan
        val fxEval = scopedPlan?.let { EffectsMotionEngine.evaluate(it, globalTimeMs) }
        val fxFadeAlpha = (1f - (fxEval?.fade ?: 0f).coerceIn(0f, 1f))
        val cx = clip.x.coerceIn(-1.5f, 2.5f) * stageW + animDx
        val cy = clip.y.coerceIn(-1.5f, 2.5f) * stageH + animDy
        val finalAlpha = (clip.opacity.coerceIn(0f, 1f) * animAlpha * fxFadeAlpha * 255f).roundToInt().coerceIn(0, 255)
        if (finalAlpha <= 1) return false

        val srcRect = Rect(
            (clip.cropLeft.coerceIn(0f, 0.92f) * bmp.width).roundToInt().coerceIn(0, bmp.width - 1),
            (clip.cropTop.coerceIn(0f, 0.92f) * bmp.height).roundToInt().coerceIn(0, bmp.height - 1),
            (clip.cropRight.coerceIn(0.08f, 1f) * bmp.width).roundToInt().coerceIn(1, bmp.width),
            (clip.cropBottom.coerceIn(0.08f, 1f) * bmp.height).roundToInt().coerceIn(1, bmp.height)
        )
        val dstRect = RectF(-halfW, -halfH, halfW, halfH)

        val camPanX = clip.canvasPanX.coerceIn(-1.5f, 1.5f) + (fxEval?.panX ?: 0f)
        val camPanY = clip.canvasPanY.coerceIn(-1.5f, 1.5f) + (fxEval?.panY ?: 0f)
        val camZoom = (clip.canvasZoom.coerceIn(0.1f, 5.0f) * (fxEval?.scale ?: 1f)).coerceIn(0.1f, 5.0f)
        val camRotDeg = clip.canvasRotationDeg + (fxEval?.rotationDeg ?: 0f)
        val hasCamera = camPanX != 0f || camPanY != 0f || camZoom != 1f || camRotDeg != 0f

        val hasPlanMasks = scopedPlan?.maskLayers?.isNotEmpty() == true
        val hasLegacyMask = clip.maskShape != "none" && clip.maskShape.isNotBlank()
        val hasMask = hasPlanMasks || hasLegacyMask
        val hasScopedOverlayFx = scopedPlan != null && fxEval != null && (
            fxEval.hasOverlayFx() ||
                scopedPlan.visualEffects.isNotEmpty() ||
                scopedPlan.overlayLayers.isNotEmpty() ||
                scopedPlan.motionGraphics.isNotEmpty()
            )
        val applyCanvasBlend = !forceNormalBlend && GpuBlendModeEngine.isTrueBlend(clip.blendMode)
        // Phase 3: Isolate group alpha/blend into a single offscreen layer whenever masks, scoped overlays,
        // or borders coexist with partial opacity/blend — prevents opaque FX leakage and alpha double-fading!
        val isolateGroupLayer = hasMask || (finalAlpha < 255 && (hasScopedOverlayFx || clip.borderWidthDp > 0.2f)) || (applyCanvasBlend && hasScopedOverlayFx)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = if (isolateGroupLayer) 255 else finalAlpha
            val adjMatrix = PipEffectsRuntime.resolvePipColorMatrix(clip, globalTimeMs)
            val legacyMatrix = if (adjMatrix == null) buildPipFilterMatrix(clip.filterPresetId) else null
            val cf = adjMatrix ?: legacyMatrix
            if (cf != null) colorFilter = ColorMatrixColorFilter(cf)
            if (applyCanvasBlend && !isolateGroupLayer) {
                GpuBlendModeEngine.applyToPaint(this, clip.blendMode)
            }
        }

        fun drawPipContentAndFx() {
            if (hasCamera) {
                canvas.save()
                canvas.clipRect(dstRect)
                if (camRotDeg != 0f) canvas.rotate(camRotDeg)
                if (camZoom != 1f) canvas.scale(camZoom, camZoom)
                if (camPanX != 0f || camPanY != 0f) canvas.translate(camPanX * boxW, camPanY * boxH)
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
                canvas.restore()
            } else {
                canvas.drawBitmap(bmp, srcRect, dstRect, bmpPaint)
            }
            if (hasScopedOverlayFx && scopedPlan != null && fxEval != null) {
                canvas.save()
                canvas.clipRect(dstRect)
                canvas.translate(-halfW, -halfH)
                try {
                    EffectsMotionEngine.drawEffectsCanvasOverlay(
                        canvas = canvas,
                        eval = fxEval,
                        w = boxW,
                        h = boxH,
                        plan = scopedPlan.copy(maskLayers = emptyList()),
                        globalTimeMs = globalTimeMs,
                        behindTextClips = emptyList()
                    )
                } catch (_: Throwable) {}
                canvas.restore()
            }
        }

        canvas.save()
        try {
            canvas.translate(cx, cy)
            if (clip.rotationDeg != 0f) canvas.rotate(clip.rotationDeg)
            val sx = animScale * (if (clip.flipHorizontal) -1f else 1f)
            canvas.scale(sx, animScale)

            val cornerPx = min(boxW, boxH) * clip.cornerRadius.coerceIn(0f, 0.5f)

            fun drawBorderIfNeeded(borderAlpha: Int) {
                if (clip.borderWidthDp > 0.2f && !hasMask) {
                    val borderPx = (clip.borderWidthDp * (stageW / 360f)).coerceIn(1.5f, 24f)
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = borderPx
                        color = clip.borderColorHex.toInt()
                        alpha = borderAlpha
                    }
                    if (cornerPx > 1f) {
                        canvas.drawRoundRect(dstRect, cornerPx, cornerPx, borderPaint)
                    } else {
                        canvas.drawRect(dstRect, borderPaint)
                    }
                }
            }

            if (isolateGroupLayer) {
                val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = finalAlpha
                    if (applyCanvasBlend) GpuBlendModeEngine.applyToPaint(this, clip.blendMode)
                }
                val layer = canvas.saveLayer(-halfW - 28f, -halfH - 28f, halfW + 28f, halfH + 28f, layerPaint)
                try {
                    if (!hasMask && cornerPx > 1f) {
                        val clipPath = Path().apply { addRoundRect(dstRect, cornerPx, cornerPx, Path.Direction.CW) }
                        canvas.save()
                        canvas.clipPath(clipPath)
                        drawPipContentAndFx()
                        canvas.restore()
                    } else {
                        drawPipContentAndFx()
                    }
                    if (hasPlanMasks && scopedPlan != null) {
                        canvas.save()
                        canvas.translate(-halfW, -halfH)
                        ParametricMaskRenderer.applyAlphaMaskLayers(canvas, scopedPlan, globalTimeMs, boxW, boxH)
                        canvas.restore()
                    } else if (hasLegacyMask) {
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
                    }
                    drawBorderIfNeeded(255)
                } finally {
                    canvas.restoreToCount(layer)
                }
            } else if (cornerPx > 1f) {
                val clipPath = Path().apply {
                    addRoundRect(dstRect, cornerPx, cornerPx, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                drawPipContentAndFx()
                canvas.restore()
                drawBorderIfNeeded(finalAlpha)
            } else {
                drawPipContentAndFx()
                drawBorderIfNeeded(finalAlpha)
            }
        } finally {
            canvas.restore()
            if (bmp !== rawBmp && !(chromaFromCache && bmp === keyedBmp) && !bmp.isRecycled) bmp.recycle()
        }
        return true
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


/**
 * Fast Sequential Hardware MediaCodec Decoder for Video PIP Export.
 * Decodes forward in stream order (O(1) per frame) instead of random keyframe seeking,
 * converting YUV420 directly into a reused ARGB_8888 Bitmap with zero GC churn.
 */
private class SequentialPipVideoDecoder(
    private val context: Context,
    private val uriString: String,
    private val startTrimMs: Long,
    private val maxDim: Int = 720
) {
    private var extractor: MediaExtractor? = null
    private var decoder: MediaCodec? = null
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var outputDone = false
    private var rotationDeg = 0
    private var currentPtsMs = -1L
    private var reusableBmp: Bitmap? = null
    private var reusablePixels: IntArray? = null

    fun open(): Boolean {
        return try {
            val ex = MediaExtractor()
            if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                ex.setDataSource(context, Uri.parse(uriString), null)
            } else {
                ex.setDataSource(uriString)
            }
            var trackIdx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                    trackIdx = i
                    fmt = f
                    break
                }
            }
            if (trackIdx < 0 || fmt == null) {
                ex.release()
                return false
            }
            ex.selectTrack(trackIdx)
            if (startTrimMs > 0L) {
                ex.seekTo(startTrimMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }
            rotationDeg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && fmt.containsKey(MediaFormat.KEY_ROTATION)) {
                ((fmt.getInteger(MediaFormat.KEY_ROTATION) % 360) + 360) % 360
            } else 0
            fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return false
            val dec = MediaCodec.createDecoderByType(mime)
            dec.configure(fmt, null, null, 0)
            dec.start()
            extractor = ex
            decoder = dec
            true
        } catch (_: Throwable) {
            release()
            false
        }
    }

    fun frameAtMs(targetMs: Long): Bitmap? {
        val ex = extractor ?: return null
        val dec = decoder ?: return null

        // If already at or slightly ahead of targetMs, reuse current frame in O(1)
        if (reusableBmp != null && currentPtsMs >= 0L && (targetMs <= currentPtsMs + 18L || outputDone)) {
            return reusableBmp
        }

        // If target jumped backwards significantly (e.g. loop/split), rewind once
        if (currentPtsMs >= 0L && targetMs + 250L < currentPtsMs) {
            try {
                ex.seekTo(targetMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                dec.flush()
                inputDone = false
                outputDone = false
                currentPtsMs = -1L
            } catch (_: Throwable) {}
        }

        var safetyLoops = 0
        while (!outputDone && safetyLoops < 160) {
            safetyLoops++
            if (!inputDone) {
                val inIdx = dec.dequeueInputBuffer(4_000L)
                if (inIdx >= 0) {
                    val inBuf = dec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        val sz = ex.readSampleData(inBuf, 0)
                        if (sz < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = ex.sampleTime.coerceAtLeast(0L)
                            dec.queueInputBuffer(inIdx, 0, sz, pts, 0)
                            ex.advance()
                        }
                    }
                }
            }

            val outIdx = dec.dequeueOutputBuffer(info, 6_000L)
            if (outIdx >= 0) {
                val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                val ptsMs = info.presentationTimeUs / 1000L
                val isCloseEnough = info.size > 0 && (ptsMs + 18L >= targetMs || isEos)
                if (isCloseEnough) {
                    val img = try { dec.getOutputImage(outIdx) } catch (_: Throwable) { null }
                    if (img != null) {
                        try {
                            convertYuvImageToBitmap(img)
                            currentPtsMs = ptsMs
                        } finally {
                            try { img.close() } catch (_: Throwable) {}
                        }
                    }
                }
                dec.releaseOutputBuffer(outIdx, false)
                if (isEos) outputDone = true
                if (isCloseEnough && reusableBmp != null) {
                    return reusableBmp
                }
            } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone && reusableBmp != null) {
                break
            }
        }
        return reusableBmp
    }

    private fun convertYuvImageToBitmap(image: Image) {
        val crop = image.cropRect
        val srcW = crop.width().coerceAtLeast(1)
        val srcH = crop.height().coerceAtLeast(1)
        val swap = (rotationDeg == 90 || rotationDeg == 270)
        val dispW = if (swap) srcH else srcW
        val dispH = if (swap) srcW else srcH
        val scale = (maxDim.toFloat() / maxOf(dispW, dispH).toFloat()).coerceAtMost(1f)
        val dstW = (dispW * scale).toInt().coerceAtLeast(32)
        val dstH = (dispH * scale).toInt().coerceAtLeast(32)

        val bmp = reusableBmp?.takeIf { !it.isRecycled && it.width == dstW && it.height == dstH }
            ?: Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888).also { reusableBmp = it }
        val px = reusablePixels?.takeIf { it.size == dstW * dstH }
            ?: IntArray(dstW * dstH).also { reusablePixels = it }

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRow = yPlane.rowStride; val yPix = yPlane.pixelStride
        val uRow = uPlane.rowStride; val uPix = uPlane.pixelStride
        val vRow = vPlane.rowStride; val vPix = vPlane.pixelStride
        val yLim = yBuf.limit(); val uLim = uBuf.limit(); val vLim = vBuf.limit()

        val rawMaxX = srcW - 1
        val rawMaxY = srcH - 1
        val invW = 1f / (dstW - 1).coerceAtLeast(1)
        val invH = 1f / (dstH - 1).coerceAtLeast(1)

        for (dy in 0 until dstH) {
            val ny = dy * invH
            val rowOff = dy * dstW
            for (dx in 0 until dstW) {
                val nx = dx * invW
                val sx: Int
                val sy: Int
                when (rotationDeg) {
                    90 -> { sx = (ny * rawMaxX).toInt(); sy = ((1f - nx) * rawMaxY).toInt() }
                    180 -> { sx = ((1f - nx) * rawMaxX).toInt(); sy = ((1f - ny) * rawMaxY).toInt() }
                    270 -> { sx = ((1f - ny) * rawMaxX).toInt(); sy = (nx * rawMaxY).toInt() }
                    else -> { sx = (nx * rawMaxX).toInt(); sy = (ny * rawMaxY).toInt() }
                }
                val fx = crop.left + sx
                val fy = crop.top + sy
                val yi = fy * yRow + fx * yPix
                val cX = fx ushr 1
                val cY = fy ushr 1
                val ui = cY * uRow + cX * uPix
                val vi = cY * vRow + cX * vPix

                val yv = if (yi in 0 until yLim) (yBuf.get(yi).toInt() and 0xFF) else 16
                val uv = if (ui in 0 until uLim) (uBuf.get(ui).toInt() and 0xFF) else 128
                val vv = if (vi in 0 until vLim) (vBuf.get(vi).toInt() and 0xFF) else 128

                val c = (yv - 16).coerceAtLeast(0)
                val d = uv - 128
                val e = vv - 128
                val r = ((298 * c + 409 * e + 128) shr 8).coerceIn(0, 255)
                val g = ((298 * c - 100 * d - 208 * e + 128) shr 8).coerceIn(0, 255)
                val b = ((298 * c + 516 * d + 128) shr 8).coerceIn(0, 255)
                px[rowOff + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bmp.setPixels(px, 0, dstW, 0, 0, dstW, dstH)
    }

    fun release() {
        try { decoder?.stop() } catch (_: Throwable) {}
        try { decoder?.release() } catch (_: Throwable) {}
        try { extractor?.release() } catch (_: Throwable) {}
        decoder = null
        extractor = null
        try { if (reusableBmp?.isRecycled == false) reusableBmp?.recycle() } catch (_: Throwable) {}
        reusableBmp = null
        reusablePixels = null
    }
}
