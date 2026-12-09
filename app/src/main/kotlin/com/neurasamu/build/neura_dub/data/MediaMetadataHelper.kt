package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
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
