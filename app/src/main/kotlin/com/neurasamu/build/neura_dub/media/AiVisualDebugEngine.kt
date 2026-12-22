package com.neurasamu.build.neura_dub.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class SubjectBboxResult(
    val clipId: String,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val centerX: Float,
    val centerY: Float,
    val faceCenterX: Float,
    val faceCenterY: Float
)

data class ContactSheetExportResult(
    val success: Boolean,
    val displayLocation: String,
    val message: String
)

/**
 * Build 12A: AI Visual Debugging & Spatial Awareness Engine.
 * 1. On-demand cached ML Subject Bounding Box + estimated Face Center (0 MB extra APK size).
 * 2. 1-Tap 3x3 Timestamped Contact Sheet PNG Exporter for instant AI framing/sync checks.
 */
object AiVisualDebugEngine {

    private val bboxCache = ConcurrentHashMap<String, SubjectBboxResult>()

    fun getCachedSubjectBbox(clipId: String): SubjectBboxResult? = bboxCache[clipId]

    suspend fun scanAndCacheProjectSubjects(
        context: Context,
        project: StudioProject
    ): Int = withContext(Dispatchers.IO) {
        val clips = project.effectiveVideoClips()
        var scannedCount = 0
        for (clip in clips.take(24)) {
            if (bboxCache.containsKey(clip.id)) {
                scannedCount++
                continue
            }
            val midMs = (clip.trimStartRatio * clip.durationMs + clip.visibleDurationMs() * 0.35f)
                .toLong()
                .coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
            val path = SubjectCutoutEngine.extractSubjectCutoutToCache(
                context = context,
                clip = clip,
                frameMs = midMs,
                cacheTag = "bbox_${clip.id.take(12)}",
                maxDim = 360
            )
            val bmp = SubjectCutoutEngine.loadCachedBitmap(path) ?: continue
            val res = computeAlphaBbox(clip.id, bmp)
            if (res != null) {
                bboxCache[clip.id] = res
                scannedCount++
            }
        }
        scannedCount
    }

    private fun computeAlphaBbox(clipId: String, bmp: Bitmap): SubjectBboxResult? {
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        var sumX = 0.0
        var sumY = 0.0
        var count = 0
        val step = if (w * h > 90_000) 2 else 1
        var y = 0
        while (y < h) {
            val rowOff = y * w
            var x = 0
            while (x < w) {
                val a = (pixels[rowOff + x] ushr 24) and 0xFF
                if (a > 96) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                    sumX += x
                    sumY += y
                    count++
                }
                x += step
            }
            y += step
        }
        if (count < 24 || maxX <= minX || maxY <= minY) return null
        val nMinX = (minX.toFloat() / w).coerceIn(0f, 1f)
        val nMinY = (minY.toFloat() / h).coerceIn(0f, 1f)
        val nMaxX = (maxX.toFloat() / w).coerceIn(0f, 1f)
        val nMaxY = (maxY.toFloat() / h).coerceIn(0f, 1f)
        val cx = ((sumX / count) / w).toFloat().coerceIn(0f, 1f)
        val cy = ((sumY / count) / h).toFloat().coerceIn(0f, 1f)
        val faceX = ((nMinX + nMaxX) * 0.5f).coerceIn(0f, 1f)
        val faceY = (nMinY + (nMaxY - nMinY) * 0.24f).coerceIn(0f, 1f)
        return SubjectBboxResult(
            clipId = clipId,
            minX = nMinX,
            minY = nMinY,
            maxX = nMaxX,
            maxY = nMaxY,
            centerX = cx,
            centerY = cy,
            faceCenterX = faceX,
            faceCenterY = faceY
        )
    }

    suspend fun exportContactSheetPng(
        context: Context,
        project: StudioProject
    ): ContactSheetExportResult = withContext(Dispatchers.IO) {
        val state = project.editState
        val clips = project.effectiveVideoClips()
        if (clips.isEmpty()) {
            return@withContext ContactSheetExportResult(false, "", "No video/photo clips to snapshot.")
        }
        val totalVideoDurMs = clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        val plan = state.activeEffectsPlan
        val firstClip = clips.first()
        val nativeRatio = (firstClip.width.coerceAtLeast(1).toFloat() / firstClip.height.coerceAtLeast(1).toFloat())
            .coerceIn(0.35f, 2.5f)
        val canvasRatio = when (state.aspectRatio) {
            "16:9" -> 16f / 9f
            "9:16" -> 9f / 16f
            "1:1" -> 1f
            "4:5" -> 4f / 5f
            "3:4" -> 3f / 4f
            "4:3" -> 4f / 3f
            "2.35:1" -> 2.35f
            else -> nativeRatio
        }

        val cols = 3
        val rows = 3
        val cellW = if (canvasRatio >= 1f) 420 else (420f * canvasRatio).roundToInt().coerceIn(240, 420)
        val cellH = if (canvasRatio >= 1f) (420f / canvasRatio).roundToInt().coerceIn(220, 420) else 420
        val pad = 8
        val headerH = 44
        val gridW = cols * cellW + (cols + 1) * pad
        val gridH = headerH + rows * cellH + (rows + 1) * pad

        val gridBmp = Bitmap.createBitmap(gridW, gridH, Bitmap.Config.ARGB_8888)
        val gridCanvas = Canvas(gridBmp)
        gridCanvas.drawColor(Color.parseColor("#0D0F16"))

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 20f
            isFakeBoldText = true
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 15f
        }
        gridCanvas.drawText("NeuraDub 3x3 Contact Sheet", pad.toFloat() + 4f, 28f, headerPaint)
        gridCanvas.drawText(
            String.format(Locale.US, "%s | %.2fs | %d clips", state.aspectRatio, totalVideoDurMs / 1000f, clips.size),
            gridW * 0.44f,
            28f,
            headerSubPaint
        )

        val adj = VideoAdjustEngine.resolve(state)
        val colorFilter = if (!adj.isNeutral()) {
            ColorMatrixColorFilter(VideoAdjustEngine.buildFallbackColorMatrix(adj))
        } else null

        val frameCache = HashMap<String, Bitmap?>()
        val cellBmp = Bitmap.createBitmap(cellW, cellH, Bitmap.Config.ARGB_8888)
        val cellCanvas = Canvas(cellBmp)

        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(195, 10, 12, 18) }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            isFakeBoldText = true
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#2A3042")
            strokeWidth = 2f
        }

        try {
            for (idx in 0 until 9) {
                val frac = idx / 8f
                val tMs = (totalVideoDurMs * frac).toLong().coerceIn(0L, (totalVideoDurMs - 1L).coerceAtLeast(0L))
                val (clipIndex, clip, localElapsedMs) = resolveClipAtTime(clips, tMs)

                if (state.canvasBgMode == "solid_color") {
                    cellCanvas.drawColor(state.canvasBgColorHex.toInt())
                } else {
                    cellCanvas.drawColor(Color.BLACK)
                }

                val srcFrameMs = if (clip.isPhoto) 0L else {
                    val trimStartMs = (clip.trimStartRatio * clip.durationMs).toLong()
                    (trimStartMs + (localElapsedMs * clip.speed.coerceIn(0.2f, 8f)).toLong())
                        .coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
                }
                val cacheKey = if (clip.isPhoto) clip.id else "${clip.id}_${srcFrameMs / 40L}"
                val srcBmp = frameCache.getOrPut(cacheKey) {
                    SubjectCutoutEngine.extractFramePreviewBitmap(context, clip, srcFrameMs, maxDim = 480)
                }

                val fxEval = if (plan != null) {
                    EffectsMotionEngine.evaluateForTimeline(plan, clips, tMs)
                } else EffectsMotionEngine.NEUTRAL

                if (srcBmp != null && !srcBmp.isRecycled) {
                    val bmpRatio = (srcBmp.width.coerceAtLeast(1).toFloat() / srcBmp.height.coerceAtLeast(1).toFloat())
                    val isFit = clip.canvasFitMode == "fit"
                    val baseW: Float
                    val baseH: Float
                    if (isFit) {
                        if (bmpRatio > canvasRatio) {
                            baseW = cellW.toFloat()
                            baseH = cellW.toFloat() / bmpRatio
                        } else {
                            baseH = cellH.toFloat()
                            baseW = cellH.toFloat() * bmpRatio
                        }
                    } else {
                        if (bmpRatio > canvasRatio) {
                            baseH = cellH.toFloat()
                            baseW = cellH.toFloat() * bmpRatio
                        } else {
                            baseW = cellW.toFloat()
                            baseH = cellW.toFloat() / bmpRatio
                        }
                    }
                    val totalScale = (clip.canvasZoom.coerceIn(0.1f, 5f) * fxEval.scale).coerceIn(0.1f, 6f)
                    val effFlipX = state.flipHorizontal xor clip.flipX
                    val effFlipY = clip.flipY
                    val panPxX = (clip.canvasPanX + fxEval.panX) * cellW
                    val panPxY = (clip.canvasPanY + fxEval.panY) * cellH
                    val totalRot = state.rotationDeg.toFloat() + clip.canvasRotationDeg + fxEval.rotationDeg

                    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        if (colorFilter != null) this.colorFilter = colorFilter
                    }
                    cellCanvas.save()
                    cellCanvas.translate(cellW * 0.5f + panPxX, cellH * 0.5f + panPxY)
                    cellCanvas.rotate(totalRot)
                    cellCanvas.scale(
                        totalScale * if (effFlipX) -1f else 1f,
                        totalScale * if (effFlipY) -1f else 1f
                    )
                    val dst = RectF(-baseW * 0.5f, -baseH * 0.5f, baseW * 0.5f, baseH * 0.5f)
                    cellCanvas.drawBitmap(srcBmp, null, dst, imgPaint)
                    cellCanvas.restore()
                }

                if (plan != null) {
                    CapCutLayerRenderer.drawCollageAndCutouts(cellCanvas, plan, tMs, cellW.toFloat(), cellH.toFloat())
                    CapCutLayerRenderer.drawMotionGraphics(cellCanvas, plan, tMs, cellW.toFloat(), cellH.toFloat())
                }

                for (tc in state.textClips) {
                    if (tMs in tc.startMs..(tc.startMs + tc.durationMs)) {
                        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tc.textColorHex.toInt()
                            textSize = (tc.fontSizeSp * (cellW / 360f)).coerceIn(12f, 44f)
                            textAlign = Paint.Align.CENTER
                            isFakeBoldText = tc.isBold
                            setShadowLayer(4f, 0f, 2f, Color.BLACK)
                        }
                        cellCanvas.drawText(tc.text.take(26), tc.posX * cellW, tc.posY * cellH, tp)
                    }
                }

                val label = String.format(Locale.US, "#%d  %.2fs  C%d", idx + 1, tMs / 1000f, clipIndex)
                val tw = badgeTextPaint.measureText(label)
                cellCanvas.drawRoundRect(RectF(6f, 6f, tw + 20f, 30f), 6f, 6f, badgeBgPaint)
                cellCanvas.drawText(label, 13f, 23f, badgeTextPaint)
                cellCanvas.drawRect(0f, 0f, cellW.toFloat(), cellH.toFloat(), borderPaint)

                val r = idx / cols
                val c = idx % cols
                val dx = pad + c * (cellW + pad)
                val dy = headerH + pad + r * (cellH + pad)
                gridCanvas.drawBitmap(cellBmp, dx.toFloat(), dy.toFloat(), null)
            }

            val fileName = "NeuraDub_Grid_${System.currentTimeMillis()}.png"
            val savedPath = saveGridPngToGallery(context, gridBmp, fileName)
            ContactSheetExportResult(
                success = savedPath != null,
                displayLocation = savedPath ?: "",
                message = if (savedPath != null) "3x3 Grid saved: $savedPath" else "Failed to save 3x3 PNG."
            )
        } catch (t: Throwable) {
            ContactSheetExportResult(false, "", "3x3 Grid export failed: ${t.message}")
        } finally {
            if (!cellBmp.isRecycled) cellBmp.recycle()
            if (!gridBmp.isRecycled) gridBmp.recycle()
            frameCache.values.forEach { b -> if (b != null && !b.isRecycled) b.recycle() }
        }
    }

    private fun resolveClipAtTime(clips: List<VideoClipItem>, tMs: Long): Triple<Int, VideoClipItem, Long> {
        var cursor = 0L
        clips.forEachIndexed { idx, clip ->
            val dur = clip.visibleDurationMs().coerceAtLeast(1L)
            if (tMs < cursor + dur || idx == clips.lastIndex) {
                return Triple(idx, clip, (tMs - cursor).coerceIn(0L, dur))
            }
            cursor += dur
        }
        return Triple(0, clips.first(), 0L)
    }

    private fun saveGridPngToGallery(context: Context, bmp: Bitmap, fileName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NeuraDub")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    return "Pictures/NeuraDub/$fileName"
                }
            }
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.cacheDir, "NeuraDub")
                .apply { mkdirs() }
            val f = File(dir, fileName)
            FileOutputStream(f).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 95, out) }
            f.absolutePath
        } catch (_: Throwable) {
            null
        }
    }
}
