package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.provider.OpenableColumns
import com.neurasamu.build.neura_dub.model.VideoClipItem
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

data class ResolvedVideoMetadata(
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

object MediaMetadataHelper {

    // 18MB LRU cache keyed by sourceUri + timeBucket so adding Clip 2 never re-decodes Clip 1!
    private val clipFrameCache = object : LruCache<String, Bitmap>(18 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1024)
    }

    private fun decodePhotoThumbnail(context: Context, uriStr: String, targetPx: Int = 144): Bitmap? {
        val cacheKey = "photo_${uriStr}_$targetPx"
        clipFrameCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        val decoded = try {
            val raw: Bitmap? = if (uriStr.startsWith("content://")) {
                val u = Uri.parse(uriStr)
                val viaBounds = runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (longest / (sample * 2) >= targetPx) sample *= 2
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
                val baseBmp = viaBounds ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { context.contentResolver.loadThumbnail(u, Size(targetPx, targetPx), null) }.getOrNull()
                } else null
                if (baseBmp != null) applyExifRotation(context, u, null, baseBmp) else null
            } else {
                val filePath = if (uriStr.startsWith("file://")) Uri.parse(uriStr).path ?: uriStr else uriStr
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(filePath, bounds)
                val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (longest / (sample * 2) >= targetPx) sample *= 2
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeFile(filePath, opts)?.let { applyExifRotation(context, null, filePath, it) }
            }
            raw?.let { bmp ->
                val scaled = centerCropSquare(bmp, targetPx)
                if (scaled !== bmp) bmp.recycle()
                scaled
            }
        } catch (_: Exception) {
            null
        }
        if (decoded != null && !decoded.isRecycled) {
            clipFrameCache.put(cacheKey, decoded)
        }
        return decoded
    }

    private fun applyExifRotation(context: Context, uri: Uri?, filePath: String?, bmp: Bitmap): Bitmap {
        val orientation = try {
            val exif = when {
                filePath != null -> ExifInterface(filePath)
                uri != null -> context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                else -> null
            }
            exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg == 0f) return bmp
        return try {
            val m = Matrix().apply { postRotate(deg) }
            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            if (rotated !== bmp) bmp.recycle()
            rotated
        } catch (_: Exception) {
            bmp
        }
    }

    private fun centerCropSquare(src: Bitmap, sizePx: Int): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val side = minOf(w, h)
        val x = ((w - side) / 2).coerceAtLeast(0)
        val y = ((h - side) / 2).coerceAtLeast(0)
        val cropped = if (w != h) Bitmap.createBitmap(src, x, y, side, side) else src
        val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun openRetrieverSafe(context: Context, uriStr: String): Pair<MediaMetadataRetriever, android.os.ParcelFileDescriptor?>? {
        val r = MediaMetadataRetriever()
        // 1. Direct local file or file:// URI
        val localPath = if (uriStr.startsWith("file://")) Uri.parse(uriStr).path else uriStr
        if (!localPath.isNullOrBlank()) {
            val f = File(localPath)
            if (f.exists() && f.isFile && f.length() > 0L) {
                if (runCatching { r.setDataSource(f.absolutePath) }.isSuccess) {
                    return r to null
                }
            }
        }
        // 2. Content URI via ParcelFileDescriptor (more reliable on Android 11-15 MediaStore)
        val uri = Uri.parse(uriStr)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            if (runCatching { r.setDataSource(pfd.fileDescriptor) }.isSuccess) {
                return r to pfd
            }
            runCatching { pfd.close() }
        }
        // 3. Fallback Context + Uri
        if (runCatching { r.setDataSource(context, uri) }.isSuccess) {
            return r to null
        }
        runCatching { r.release() }
        return null
    }

    private fun decodeVideoFrame(
        context: Context,
        retriever: MediaMetadataRetriever?,
        uriStr: String,
        timeMs: Long,
        targetPx: Int = 144
    ): Bitmap? {
        val bucketMs = (timeMs.coerceAtLeast(0L) / 250L) * 250L
        val cacheKey = "vid_${uriStr}_${bucketMs}_$targetPx"
        clipFrameCache.get(cacheKey)?.let { if (!it.isRecycled) return it }

        var raw: Bitmap? = null
        if (retriever != null) {
            val timeUs = timeMs.coerceAtLeast(0L) * 1000L
            raw = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetPx * 2,
                        targetPx * 2
                    ) ?: retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST,
                        targetPx * 2,
                        targetPx * 2
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(timeUs)
                }
            } catch (_: Exception) {
                runCatching { retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
            }
        }
        if (raw == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uriStr.startsWith("content://")) {
            raw = runCatching {
                context.contentResolver.loadThumbnail(Uri.parse(uriStr), Size(targetPx * 2, targetPx * 2), null)
            }.getOrNull()
        }
        val finalBmp = raw?.let { bmp ->
            val scaled = centerCropSquare(bmp, targetPx)
            if (scaled !== bmp) bmp.recycle()
            scaled
        }
        if (finalBmp != null && !finalBmp.isRecycled) {
            clipFrameCache.put(cacheKey, finalBmp)
        }
        return finalBmp
    }

    /**
     * Per-clip real thumbnail extractor: every clip (photo or video, joined or split) gets its OWN
     * frame list keyed by clip.id so Clip 2 NEVER shows Clip 1 frames!
     */
    fun extractPerClipFilmstrips(
        context: Context,
        clips: List<VideoClipItem>
    ): Map<String, List<Bitmap>> {
        if (clips.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, List<Bitmap>>(clips.size)
        val openRetrievers = mutableMapOf<String, Pair<MediaMetadataRetriever, android.os.ParcelFileDescriptor?>?>()

        try {
            for ((clipIdx, clip) in clips.withIndex()) {
                val uriStr = clip.playbackSourceString() ?: clip.uriString
                if (uriStr.isNullOrBlank()) {
                    out[clip.id] = listOf(createFallbackStudioTile(clipIdx))
                    continue
                }
                if (clip.isPhoto) {
                    val bmp = decodePhotoThumbnail(context, uriStr, targetPx = 128)
                    out[clip.id] = listOf(bmp ?: createFallbackStudioTile(clipIdx))
                } else {
                    val visMs = clip.visibleDurationMs().coerceAtLeast(300L)
                    val frameCount = ((visMs / 1200L).toInt() + 2).coerceIn(3, 10)
                    val startMs = (clip.trimStartRatio.coerceIn(0f, 0.99f) * clip.durationMs).toLong()
                    val endMs = (clip.trimEndRatio.coerceIn(clip.trimStartRatio + 0.01f, 1f) * clip.durationMs).toLong()
                    val spanMs = (endMs - startMs).coerceAtLeast(100L)

                    val pair = openRetrievers.getOrPut(uriStr) { openRetrieverSafe(context, uriStr) }
                    val retriever = pair?.first

                    val frames = ArrayList<Bitmap>(frameCount)
                    var firstGood: Bitmap? = null
                    for (i in 0 until frameCount) {
                        val frac = if (frameCount <= 1) 0f else i.toFloat() / (frameCount - 1).toFloat()
                        val sampleMs = (startMs + (spanMs * frac).toLong()).coerceIn(0L, (clip.durationMs - 40L).coerceAtLeast(0L))
                        val bmp = decodeVideoFrame(context, retriever, uriStr, sampleMs, targetPx = 128)
                        if (bmp != null) {
                            if (firstGood == null) firstGood = bmp
                            frames.add(bmp)
                        } else if (firstGood != null) {
                            frames.add(firstGood)
                        }
                    }
                    if (frames.isEmpty()) {
                        val fallback0 = decodeVideoFrame(context, retriever, uriStr, 0L, targetPx = 128)
                            ?: createFallbackStudioTile(clipIdx)
                        frames.add(fallback0)
                    }
                    out[clip.id] = frames
                }
            }
        } finally {
            openRetrievers.values.forEach { pair ->
                if (pair != null) {
                    runCatching { pair.first.release() }
                    runCatching { pair.second?.close() }
                }
            }
        }
        return out
    }

    /**
     * Quick single-frame preview thumbnail for HomeScreen Draft cards (LRU cached).
     */
    fun extractDraftPreviewThumbnail(
        context: Context,
        uriStr: String?,
        isPhoto: Boolean
    ): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        return if (isPhoto) {
            decodePhotoThumbnail(context, uriStr, targetPx = 160)
        } else {
            val pair = openRetrieverSafe(context, uriStr)
            try {
                decodeVideoFrame(context, pair?.first, uriStr, 500L, targetPx = 160)
                    ?: decodeVideoFrame(context, pair?.first, uriStr, 0L, targetPx = 160)
            } finally {
                if (pair != null) {
                    runCatching { pair.first.release() }
                    runCatching { pair.second?.close() }
                }
            }
        }
    }

    fun takePersistableReadPermission(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    fun extractVideoMetadata(
        context: Context,
        uri: Uri,
        fallbackName: String,
        fallbackDurationMs: Long
    ): ResolvedVideoMetadata {
        val (name, dur) = extractMediaInfo(context, uri, fallbackName, fallbackDurationMs)
        var outW = 1920
        var outH = 1080
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rawW > 0 && rawH > 0) {
                if (rot % 180 != 0) {
                    outW = rawH
                    outH = rawW
                } else {
                    outW = rawW
                    outH = rawH
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
        return ResolvedVideoMetadata(name, dur, outW, outH)
    }

    fun extractMediaInfo(
        context: Context,
        uri: Uri,
        fallbackName: String,
        fallbackDurationMs: Long
    ): Pair<String, Long> {
        var resolvedName = fallbackName
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) {
                            resolvedName = name
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        var resolvedDuration = fallbackDurationMs
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val parsed = durationStr?.toLongOrNull()
            if (parsed != null && parsed > 0L) {
                resolvedDuration = parsed.coerceAtLeast(1000L)
            }
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        return resolvedName to resolvedDuration
    }

    fun extractFilmstripThumbnails(
        context: Context,
        clips: List<VideoClipItem>,
        totalFrames: Int = 16
    ): List<Bitmap> {
        if (clips.isEmpty()) return emptyList()
        val totalDurationMs = clips.sumOf { clip ->
            val span = (clip.trimEndRatio - clip.trimStartRatio).coerceIn(0.05f, 1f)
            (clip.durationMs * span).toLong().coerceAtLeast(500L)
        }.coerceAtLeast(1000L)

        val result = ArrayList<Bitmap>(totalFrames)
        val retrievers = mutableMapOf<String, MediaMetadataRetriever>()

        try {
            for (i in 0 until totalFrames) {
                val globalRatio = (i + 0.5f) / totalFrames.toFloat()
                val targetGlobalMs = (globalRatio * totalDurationMs).toLong()

                var accMs = 0L
                var matchedClip = clips.last()
                var localClipMs = 0L

                for (clip in clips) {
                    val span = (clip.trimEndRatio - clip.trimStartRatio).coerceIn(0.05f, 1f)
                    val effDur = (clip.durationMs * span).toLong().coerceAtLeast(500L)
                    if (targetGlobalMs <= accMs + effDur || clip == clips.last()) {
                        matchedClip = clip
                        val offsetInTrim = (targetGlobalMs - accMs).coerceIn(0L, effDur)
                        localClipMs = (clip.trimStartRatio * clip.durationMs).toLong() + offsetInTrim
                        break
                    }
                    accMs += effDur
                }

                val uriStr = matchedClip.playbackSourceString() ?: matchedClip.uriString
                var thumb: Bitmap? = null
                if (!uriStr.isNullOrBlank()) {
                    try {
                        if (matchedClip.isPhoto) {
                            val rawPhoto = if (uriStr.startsWith("content://") || uriStr.startsWith("file://")) {
                                val u = Uri.parse(uriStr)
                                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                context.contentResolver.openInputStream(u)?.use {
                                    android.graphics.BitmapFactory.decodeStream(it, null, bounds)
                                }
                                val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                                val sample = (longest / 128).coerceAtLeast(1)
                                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                                context.contentResolver.openInputStream(u)?.use {
                                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                                }
                            } else {
                                android.graphics.BitmapFactory.decodeFile(uriStr)
                            }
                            if (rawPhoto != null) {
                                thumb = Bitmap.createScaledBitmap(rawPhoto, 76, 76, true)
                                if (thumb !== rawPhoto) rawPhoto.recycle()
                            }
                        } else {
                            val retriever = retrievers.getOrPut(uriStr) {
                                MediaMetadataRetriever().apply {
                                    val f = File(uriStr)
                                    if (f.exists() && f.isFile) {
                                        setDataSource(f.absolutePath)
                                    } else {
                                        setDataSource(context, Uri.parse(uriStr))
                                    }
                                }
                            }
                            val rawFrame = retriever.getFrameAtTime(
                                localClipMs * 1000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                            ) ?: retriever.getFrameAtTime(localClipMs * 1000L)
                            if (rawFrame != null) {
                                thumb = Bitmap.createScaledBitmap(rawFrame, 76, 76, true)
                                if (thumb !== rawFrame) {
                                    rawFrame.recycle()
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                result.add(thumb ?: createFallbackStudioTile(i))
            }
        } finally {
            retrievers.values.forEach { r ->
                try {
                    r.release()
                } catch (_: Exception) {
                }
            }
        }
        return result
    }

    fun extractWavPeaks(wavPath: String, barCount: Int = 36): Pair<Long, List<Float>> {
        val file = File(wavPath)
        if (!file.exists() || file.length() <= 44L) {
            return 3000L to List(barCount) { i -> 0.25f + 0.55f * abs(sin(i * 0.45f)) }
        }
        return try {
            val bytes = file.readBytes()
            val sampleRate = ((bytes[24].toInt() and 0xFF) or
                ((bytes[25].toInt() and 0xFF) shl 8) or
                ((bytes[26].toInt() and 0xFF) shl 16) or
                ((bytes[27].toInt() and 0xFF) shl 24)).takeIf { it in 8000..96000 } ?: 44100
            val totalSamples = ((bytes.size - 44) / 2).coerceAtLeast(1)
            val durationMs = ((totalSamples.toLong() * 1000L) / sampleRate).coerceAtLeast(500L)
            val bucketSize = max(1, totalSamples / barCount)

            val peaks = List(barCount) { b ->
                val start = b * bucketSize
                val end = ((b + 1) * bucketSize).coerceAtMost(totalSamples)
                var peak = 0f
                var s = start
                while (s < end) {
                    val idx = 44 + s * 2
                    val lo = bytes[idx].toInt() and 0xFF
                    val hi = bytes[idx + 1].toInt()
                    val v = abs(((hi shl 8) or lo).toShort().toFloat()) / 32768f
                    if (v > peak) peak = v
                    s += 4
                }
                (0.14f + peak * 2.2f).coerceIn(0.14f, 1.0f)
            }
            durationMs to peaks
        } catch (_: Exception) {
            3000L to List(barCount) { i -> 0.25f + 0.55f * abs(sin(i * 0.45f)) }
        }
    }

    fun generateDefaultWaveformPeaks(seed: Int, barCount: Int = 36): List<Float> {
        return List(barCount) { i ->
            val v = abs(sin((i * 0.52f) + seed * 0.7f)) * 0.75f + 0.18f
            v.coerceIn(0.15f, 1.0f)
        }
    }

    private fun createFallbackStudioTile(index: Int): Bitmap {
        val bmp = Bitmap.createBitmap(76, 76, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val shade = if (index % 2 == 0) Color.parseColor("#182232") else Color.parseColor("#131B28")
        canvas.drawColor(shade)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A364B")
            strokeWidth = 3f
        }
        canvas.drawLine(0f, 38f, 76f, 38f, p)
        return bmp
    }
}
