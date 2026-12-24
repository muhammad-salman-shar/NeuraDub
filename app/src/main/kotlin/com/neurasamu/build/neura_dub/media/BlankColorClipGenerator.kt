package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class CapturedFrameResult(
    val filePath: String,
    val width: Int,
    val height: Int
)

object BlankColorClipGenerator {

    fun generateBlankColorPng(
        context: Context,
        colorArgb: Long,
        width: Int = 1080,
        height: Int = 1920
    ): File {
        val safeW = width.coerceIn(256, 1920)
        val safeH = height.coerceIn(256, 1920)
        val solidColor = (colorArgb or 0xFF000000L).toInt()
        val hex = String.format(Locale.US, "%06X", solidColor and 0xFFFFFF)
        val outDir = File(context.filesDir, "blank_clips").apply { mkdirs() }
        val outFile = File(outDir, "blank_${hex}_${safeW}x${safeH}.png")
        if (outFile.exists() && outFile.length() > 128L) {
            return outFile
        }
        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(solidColor)
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
        return outFile
    }

    fun createBlankMediaItem(
        context: Context,
        colorArgb: Long,
        label: String,
        durationMs: Long = 2_000L,
        width: Int = 1080,
        height: Int = 1920
    ): DeviceMediaItem {
        val file = generateBlankColorPng(context, colorArgb, width, height)
        val nowSec = System.currentTimeMillis() / 1000L
        return DeviceMediaItem(
            id = -System.currentTimeMillis(),
            uri = Uri.fromFile(file),
            title = label,
            durationMs = durationMs.coerceIn(100L, 600_000L),
            sizeBytes = file.length(),
            dateAddedSec = nowSec,
            isVideo = false,
            width = width,
            height = height,
            isPhoto = true
        )
    }

    fun captureFrameFromTimeline(
        context: Context,
        clips: List<VideoClipItem>,
        globalTimeMs: Long
    ): CapturedFrameResult? {
        if (clips.isEmpty()) return null
        var cursorMs = 0L
        var targetClip = clips.last()
        var offsetInClipMs = 0L
        for (c in clips) {
            val vis = c.visibleDurationMs().coerceAtLeast(80L)
            if (globalTimeMs <= cursorMs + vis) {
                targetClip = c
                offsetInClipMs = (globalTimeMs - cursorMs).coerceIn(0L, vis)
                break
            }
            cursorMs += vis
        }
        return captureFrameFromClip(context, targetClip, offsetInClipMs)
    }

    fun captureFrameFromClip(
        context: Context,
        clip: VideoClipItem,
        offsetInClipMs: Long
    ): CapturedFrameResult? {
        val outDir = File(context.filesDir, "captured_frames").apply { mkdirs() }
        val outFile = File(outDir, "shot_${System.currentTimeMillis()}.png")

        if (clip.isPhoto) {
            val src = clip.uriString ?: return null
            val bmp = decodePhotoBitmap(context, src) ?: return null
            return try {
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                CapturedFrameResult(outFile.absolutePath, bmp.width.coerceAtLeast(1), bmp.height.coerceAtLeast(1))
            } catch (_: Exception) {
                null
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

        val src = clip.exportSourceString() ?: clip.playbackSourceString() ?: return null
        val trimStartMs = (clip.trimStartRatio.toDouble() * clip.durationMs.toDouble()).toLong().coerceAtLeast(0L)
        val trimEndMs = (clip.trimEndRatio.toDouble() * clip.durationMs.toDouble()).toLong()
            .coerceAtLeast(trimStartMs + 50L)
        val localMs = (trimStartMs + (offsetInClipMs.toDouble() * clip.speed.toDouble()).toLong())
            .coerceIn(trimStartMs, trimEndMs)
        val localUs = localMs * 1000L

        val retriever = MediaMetadataRetriever()
        var frame: Bitmap? = null
        return try {
            val localFile = File(src)
            if (localFile.exists() && localFile.isFile) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(src))
            }
            frame = retriever.getFrameAtTime(localUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(localUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            val bmp = frame ?: return null
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            CapturedFrameResult(outFile.absolutePath, bmp.width.coerceAtLeast(1), bmp.height.coerceAtLeast(1))
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try {
                if (frame != null && !frame.isRecycled) frame.recycle()
            } catch (_: Exception) {}
        }
    }

    private fun decodePhotoBitmap(context: Context, uriStr: String): Bitmap? {
        return try {
            val f = File(uriStr)
            if (f.exists() && f.isFile) {
                BitmapFactory.decodeFile(f.absolutePath)
            } else {
                val uri = Uri.parse(uriStr)
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    BitmapFactory.decodeFile(uri.path)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
