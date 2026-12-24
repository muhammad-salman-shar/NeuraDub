package com.neurasamu.build.neura_dub.media.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.neurasamu.build.neura_dub.audio.AudioBeatDetector
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.McpToolImageAttachment
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class ReferenceAnalysisOutput(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val aspectRatioLabel: String,
    val beatsMs: List<Long>,
    val strongBeatsMs: List<Long>,
    val detectedCutMs: List<Long>,
    val contactSheet: McpToolImageAttachment?
)

/**
 * Build 21: On-Device Visual & Audio Bridge for MCP Tools.
 * Extracts bounded JPEG frames (<=768px) for vision models, analyzes Reference videos
 * (beats + scene cuts + 3x2 contact sheet), and captures 2x2 live preview grids.
 */
object McpVisualBridge {

    suspend fun peekStorageItemImage(
        context: Context,
        item: VirtualStorageItem,
        timeMs: Long = 0L,
        maxDim: Int = 576
    ): McpToolImageAttachment? = withContext(Dispatchers.IO) {
        if (item.kind == VirtualMediaKind.AUDIO) return@withContext null
        val bmp = if (item.kind == VirtualMediaKind.PHOTO) {
            decodePhotoScaled(context, item.uriString, maxDim)
        } else {
            decodeVideoFrameScaled(context, item.uriString, timeMs.coerceAtLeast(0L), maxDim)
        } ?: return@withContext null

        try {
            val b64 = bitmapToJpegBase64(bmp, quality = 74)
            McpToolImageAttachment(
                mimeType = "image/jpeg",
                base64Data = b64,
                caption = "${item.storageUri()} @ ${timeMs}ms (${bmp.width}x${bmp.height})"
            )
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    suspend fun analyzeReferenceVideo(
        context: Context,
        item: VirtualStorageItem
    ): ReferenceAnalysisOutput = withContext(Dispatchers.IO) {
        val dur = item.durationMs.coerceAtLeast(1000L)
        val w = if (item.width > 0) item.width else 1080
        val h = if (item.height > 0) item.height else 1920
        val ratioLabel = inferAspectRatioLabel(w, h)

        val probeClip = VideoClipItem(
            id = "ref_probe_${item.id}",
            uriString = item.uriString,
            label = item.name,
            durationMs = dur,
            width = w,
            height = h,
            isPhoto = (item.kind == VirtualMediaKind.PHOTO)
        )
        val probeProject = StudioProject(
            id = "ref_proj_${item.id}",
            title = item.name,
            mode = ProjectMode.VIDEO,
            mediaUri = item.uriString,
            durationMs = dur,
            editState = EditSnapshot(videoClips = listOf(probeClip))
        )

        val beatsAll = if (item.kind == VirtualMediaKind.VIDEO) {
            runCatching {
                AudioBeatDetector.detectBeatsMs(context, probeProject, dur, threshold = 0.56f, minGapMs = 280L)
            }.getOrDefault(emptyList())
        } else emptyList()

        val beatsStrong = if (item.kind == VirtualMediaKind.VIDEO) {
            runCatching {
                AudioBeatDetector.detectBeatsMs(context, probeProject, dur, threshold = 0.74f, minGapMs = 680L)
            }.getOrDefault(emptyList())
        } else emptyList()

        // Scene cut sampling (up to 18 frames evenly spaced) + 3x2 visual contact sheet
        val cuts = mutableListOf<Long>()
        val sheetFrames = mutableListOf<Pair<Long, Bitmap>>()
        if (item.kind == VirtualMediaKind.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                setRetrieverSource(context, retriever, item.uriString)
                val probeCount = 16
                var prevSig: FloatArray? = null
                val sheetIndices = setOf(0, 3, 6, 9, 12, 15)
                for (i in 0 until probeCount) {
                    val tMs = ((dur * i) / (probeCount - 1).coerceAtLeast(1)).coerceIn(0L, (dur - 20L).coerceAtLeast(0L))
                    val frame = extractFromRetriever(retriever, tMs, 320) ?: continue
                    val sig = computeTinyLumaGrid(frame)
                    if (prevSig != null) {
                        val diff = meanAbsDiff(prevSig, sig)
                        if (diff > 0.21f) cuts += tMs
                    }
                    prevSig = sig
                    if (i in sheetIndices) {
                        sheetFrames += (tMs to frame)
                    } else if (!frame.isRecycled) {
                        frame.recycle()
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }
        } else if (item.kind == VirtualMediaKind.PHOTO) {
            decodePhotoScaled(context, item.uriString, 420)?.let { sheetFrames += (0L to it) }
        }

        val contactSheet = if (sheetFrames.isNotEmpty()) {
            val grid = buildContactGridBitmap(
                headerTitle = "REF: ${item.name} ($ratioLabel · ${String.format(Locale.US, "%.1fs", dur / 1000f)})",
                frames = sheetFrames,
                cols = 3,
                rows = 2
            )
            sheetFrames.forEach { (_, b) -> if (!b.isRecycled) b.recycle() }
            try {
                McpToolImageAttachment(
                    mimeType = "image/jpeg",
                    base64Data = bitmapToJpegBase64(grid, quality = 72),
                    caption = "Reference 3x2 Contact Sheet (${item.storageUri()})"
                )
            } finally {
                if (!grid.isRecycled) grid.recycle()
            }
        } else null

        ReferenceAnalysisOutput(
            durationMs = dur,
            width = w,
            height = h,
            aspectRatioLabel = ratioLabel,
            beatsMs = beatsAll.take(64),
            strongBeatsMs = beatsStrong.take(24),
            detectedCutMs = cuts.take(24),
            contactSheet = contactSheet
        )
    }

    suspend fun captureLivePreviewSheet(
        context: Context,
        project: StudioProject
    ): McpToolImageAttachment? = withContext(Dispatchers.IO) {
        val clips = project.effectiveVideoClips()
        if (clips.isEmpty()) return@withContext null
        val totalDur = clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        val frames = mutableListOf<Pair<Long, Bitmap>>()

        for (i in 0 until 4) {
            val frac = i / 3f
            val tMs = (totalDur * frac).toLong().coerceIn(0L, (totalDur - 1L).coerceAtLeast(0L))
            val (clip, localElapsed) = resolveClipAtGlobalMs(clips, tMs)
            val srcMs = if (clip.isPhoto) 0L else {
                val trimStart = (clip.trimStartRatio * clip.durationMs).toLong()
                (trimStart + (localElapsed * clip.speed.coerceIn(0.1f, 4f)).toLong())
                    .coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
            }
            val bmp = SubjectCutoutEngine.extractFramePreviewBitmap(context, clip, srcMs, maxDim = 360)
            if (bmp != null) frames += (tMs to bmp)
        }
        if (frames.isEmpty()) return@withContext null

        val grid = buildContactGridBitmap(
            headerTitle = "PREVIEW (${project.editState.aspectRatio} · ${clips.size} clips · ${String.format(Locale.US, "%.1fs", totalDur / 1000f)})",
            frames = frames,
            cols = 2,
            rows = 2
        )
        frames.forEach { (_, b) -> if (!b.isRecycled) b.recycle() }
        try {
            McpToolImageAttachment(
                mimeType = "image/jpeg",
                base64Data = bitmapToJpegBase64(grid, quality = 74),
                caption = "Live Timeline 2x2 Preview Sheet"
            )
        } finally {
            if (!grid.isRecycled) grid.recycle()
        }
    }

    private fun resolveClipAtGlobalMs(clips: List<VideoClipItem>, globalMs: Long): Pair<VideoClipItem, Long> {
        var cursor = 0L
        for (c in clips) {
            val vis = c.visibleDurationMs().coerceAtLeast(100L)
            if (globalMs <= cursor + vis) return c to (globalMs - cursor).coerceIn(0L, vis)
            cursor += vis
        }
        val last = clips.last()
        return last to last.visibleDurationMs()
    }

    private fun buildContactGridBitmap(
        headerTitle: String,
        frames: List<Pair<Long, Bitmap>>,
        cols: Int,
        rows: Int
    ): Bitmap {
        val cellW = 240
        val cellH = 180
        val pad = 6
        val headerH = 30
        val gridW = cols * cellW + (cols + 1) * pad
        val gridH = headerH + rows * cellH + (rows + 1) * pad
        val out = Bitmap.createBitmap(gridW, gridH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.parseColor("#0D1017"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 14f
            isFakeBoldText = true
        }
        val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(185, 0, 0, 0) }
        val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f
            isFakeBoldText = true
        }
        canvas.drawText(headerTitle.take(58), pad.toFloat(), 20f, titlePaint)

        frames.take(cols * rows).forEachIndexed { idx, (tMs, bmp) ->
            val r = idx / cols
            val c = idx % cols
            val left = pad + c * (cellW + pad)
            val top = headerH + pad + r * (cellH + pad)
            val dst = Rect(left, top, left + cellW, top + cellH)
            canvas.drawBitmap(bmp, null, dst, null)
            canvas.drawRect(left.toFloat(), (top + cellH - 20).toFloat(), (left + 72).toFloat(), (top + cellH).toFloat(), tagBgPaint)
            canvas.drawText(String.format(Locale.US, "%.2fs", tMs / 1000f), (left + 4).toFloat(), (top + cellH - 6).toFloat(), tagTextPaint)
        }
        return out
    }

    private fun decodePhotoScaled(context: Context, uriStr: String, maxDim: Int): Bitmap? {
        return runCatching {
            val uri = Uri.parse(uriStr)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sample = 1
            while (longest / sample > maxDim * 2) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            scaleDown(raw, maxDim)
        }.getOrNull()
    }

    private fun decodeVideoFrameScaled(context: Context, uriStr: String, timeMs: Long, maxDim: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            setRetrieverSource(context, retriever, uriStr)
            extractFromRetriever(retriever, timeMs, maxDim)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun setRetrieverSource(context: Context, retriever: MediaMetadataRetriever, src: String) {
        if (src.startsWith("content://") || src.startsWith("file://")) {
            retriever.setDataSource(context, Uri.parse(src))
        } else {
            retriever.setDataSource(src)
        }
    }

    private fun extractFromRetriever(retriever: MediaMetadataRetriever, timeMs: Long, maxDim: Int): Bitmap? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxDim, maxDim)
                ?: retriever.getScaledFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, maxDim, maxDim)
        } else {
            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } ?: return null
        return scaleDown(raw, maxDim)
    }

    private fun scaleDown(raw: Bitmap, maxDim: Int): Bitmap {
        val longest = max(raw.width, raw.height).coerceAtLeast(1)
        if (longest <= maxDim) return raw
        val scale = maxDim.toFloat() / longest.toFloat()
        val dw = (raw.width * scale).roundToInt().coerceAtLeast(16)
        val dh = (raw.height * scale).roundToInt().coerceAtLeast(16)
        val scaled = Bitmap.createScaledBitmap(raw, dw, dh, true)
        if (scaled !== raw && !raw.isRecycled) raw.recycle()
        return scaled
    }

    private fun bitmapToJpegBase64(bmp: Bitmap, quality: Int): String {
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 90), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    private fun computeTinyLumaGrid(bmp: Bitmap): FloatArray {
        val tiny = Bitmap.createScaledBitmap(bmp, 16, 12, true)
        val px = IntArray(16 * 12)
        tiny.getPixels(px, 0, 16, 0, 0, 16, 12)
        if (tiny !== bmp && !tiny.isRecycled) tiny.recycle()
        return FloatArray(px.size) { i ->
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        }
    }

    private fun meanAbsDiff(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var acc = 0f
        for (i in a.indices) acc += abs(a[i] - b[i])
        return acc / a.size
    }

    private fun inferAspectRatioLabel(w: Int, h: Int): String {
        val r = w.toFloat() / h.coerceAtLeast(1).toFloat()
        return when {
            abs(r - 9f / 16f) < 0.08f -> "9:16"
            abs(r - 16f / 9f) < 0.08f -> "16:9"
            abs(r - 1f) < 0.08f -> "1:1"
            abs(r - 4f / 5f) < 0.08f -> "4:5"
            abs(r - 3f / 4f) < 0.08f -> "3:4"
            abs(r - 4f / 3f) < 0.08f -> "4:3"
            else -> "${w}x${h}"
        }
    }
}
