package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import com.neurasamu.build.neura_dub.model.StickyClipItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class StickyMotionEval(
    val visible: Boolean,
    val alpha: Float = 1f,
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val rotationDeltaDeg: Float = 0f
)

data class MeasuredStickyBounds(
    val centerX: Float,
    val centerY: Float,
    val boxWidth: Float,
    val boxHeight: Float,
    val rotationDeg: Float
)

data class StickyVectorPresetInfo(
    val id: String,
    val label: String,
    val icon: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val defaultLoop: String
)

object StickyTimelineEngine {
    const val MIN_DURATION_MS = 250L
    const val MAX_LANES = 8

    fun findFirstFreeLane(existing: List<StickyClipItem>, startMs: Long, durationMs: Long, excludeId: String? = null): Int {
        val endMs = startMs + durationMs.coerceAtLeast(MIN_DURATION_MS)
        for (lane in 0 until MAX_LANES) {
            val overlaps = existing.any { c ->
                c.id != excludeId && c.laneIndex == lane &&
                    startMs < c.endMs() && endMs > c.startMs
            }
            if (!overlaps) return lane
        }
        return (existing.maxOfOrNull { it.laneIndex }?.plus(1) ?: 0).coerceIn(0, MAX_LANES - 1)
    }

    fun createNewStickyClip(
        existing: List<StickyClipItem>,
        playheadMs: Long,
        totalDurationMs: Long,
        kind: String = "vector",
        label: String = "Sparkle",
        emoji: String = "🔥",
        vectorPresetId: String = "sparkle_burst",
        customVectorJson: String = "",
        filePath: String = "",
        accentColorHex: Long = 0xFF00E5FFL,
        secondaryColorHex: Long = 0xFFFFD54FL,
        loopAnim: String = "pulse",
        isAiGenerated: Boolean = false
    ): StickyClipItem {
        val safeTotal = totalDurationMs.coerceAtLeast(1_000L)
        val start = playheadMs.coerceIn(0L, (safeTotal - MIN_DURATION_MS).coerceAtLeast(0L))
        val dur = minOf(3_000L, (safeTotal - start).coerceAtLeast(MIN_DURATION_MS))
        val lane = findFirstFreeLane(existing, start, dur)
        return StickyClipItem(
            id = "stk_${UUID.randomUUID().toString().take(8)}",
            kind = kind,
            label = label.take(36),
            emoji = emoji,
            vectorPresetId = vectorPresetId,
            customVectorJson = customVectorJson,
            filePath = filePath,
            startMs = start,
            durationMs = dur,
            laneIndex = lane,
            accentColorHex = accentColorHex,
            secondaryColorHex = secondaryColorHex,
            loopAnim = loopAnim,
            isAiGenerated = isAiGenerated
        )
    }

    fun splitAtPlayhead(
        allClips: List<StickyClipItem>,
        selectedId: String?,
        playheadMs: Long
    ): Pair<List<StickyClipItem>, StickyClipItem>? {
        val target = allClips.find { it.id == selectedId } ?: return null
        val endMs = target.endMs()
        if (playheadMs <= target.startMs + 150L || playheadMs >= endMs - 150L) return null
        val leftDur = (playheadMs - target.startMs).coerceAtLeast(MIN_DURATION_MS)
        val rightDur = (endMs - playheadMs).coerceAtLeast(MIN_DURATION_MS)
        val left = target.copy(durationMs = leftDur)
        val right = target.copy(
            id = "stk_${UUID.randomUUID().toString().take(8)}",
            startMs = playheadMs,
            durationMs = rightDur
        )
        val updated = allClips.flatMap { if (it.id == target.id) listOf(left, right) else listOf(it) }
        return updated to right
    }

    fun duplicateClip(
        allClips: List<StickyClipItem>,
        selectedId: String,
        totalDurationMs: Long
    ): Pair<List<StickyClipItem>, StickyClipItem>? {
        val src = allClips.find { it.id == selectedId } ?: return null
        val newStart = (src.startMs + 300L).coerceIn(0L, (totalDurationMs - src.durationMs).coerceAtLeast(0L))
        val lane = findFirstFreeLane(allClips, newStart, src.durationMs)
        val copy = src.copy(
            id = "stk_${UUID.randomUUID().toString().take(8)}",
            startMs = newStart,
            laneIndex = lane
        )
        return (allClips + copy) to copy
    }

    fun trimLeft(clip: StickyClipItem, deltaMs: Long): StickyClipItem {
        val oldEnd = clip.endMs()
        val nextStart = (clip.startMs + deltaMs).coerceIn(0L, (oldEnd - MIN_DURATION_MS).coerceAtLeast(0L))
        return clip.copy(startMs = nextStart, durationMs = (oldEnd - nextStart).coerceAtLeast(MIN_DURATION_MS))
    }

    fun trimRight(clip: StickyClipItem, deltaMs: Long, totalDurationMs: Long): StickyClipItem {
        val maxDur = (totalDurationMs - clip.startMs).coerceAtLeast(MIN_DURATION_MS)
        return clip.copy(durationMs = (clip.durationMs + deltaMs).coerceIn(MIN_DURATION_MS, maxDur))
    }

    fun moveClip(
        clip: StickyClipItem,
        reqStartMs: Long,
        reqLane: Int,
        allClips: List<StickyClipItem>,
        totalDurationMs: Long
    ): StickyClipItem? {
        val clampedStart = reqStartMs.coerceIn(0L, (totalDurationMs - clip.durationMs).coerceAtLeast(0L))
        val clampedLane = reqLane.coerceIn(0, MAX_LANES - 1)
        val clampedEnd = clampedStart + clip.durationMs
        val overlaps = allClips.any { o ->
            o.id != clip.id && o.laneIndex == clampedLane &&
                clampedStart < o.endMs() && clampedEnd > o.startMs
        }
        if (overlaps) return null
        return clip.copy(startMs = clampedStart, laneIndex = clampedLane)
    }
}

object StickyClipRenderer {

    val VECTOR_PRESETS: List<StickyVectorPresetInfo> = listOf(
        StickyVectorPresetInfo("sparkle_burst", "Sparkle", "✦", 0xFFFFD54FL, 0xFF00E5FFL, "pulse"),
        StickyVectorPresetInfo("pulse_heart", "Heart", "♥", 0xFFFF2E63L, 0xFFFF9A9EL, "pulse"),
        StickyVectorPresetInfo("neon_arrow", "Arrow", "➜", 0xFF00E5FFL, 0xFF7C4DFFL, "bounce"),
        StickyVectorPresetInfo("fire_ring", "Fire Ring", "◎", 0xFFFF6D00L, 0xFFFFEA00L, "spin"),
        StickyVectorPresetInfo("subscribe_pill", "Subscribe", "▶", 0xFFE53935L, 0xFFFFFFFFL, "pulse"),
        StickyVectorPresetInfo("crown_gold", "Crown", "♛", 0xFFFFD54FL, 0xFFFF8F00L, "float"),
        StickyVectorPresetInfo("lightning_bolt", "Bolt", "⚡", 0xFFFFEA00L, 0xFF00E5FFL, "wiggle"),
        StickyVectorPresetInfo("check_badge", "Verified", "✓", 0xFF00E676L, 0xFFFFFFFFL, "pulse"),
        StickyVectorPresetInfo("star_spin", "Neon Star", "★", 0xFFE040FBL, 0xFF00E5FFL, "spin"),
        StickyVectorPresetInfo("live_badge", "LIVE", "●", 0xFFFF1744L, 0xFFFFFFFFL, "pulse"),
        StickyVectorPresetInfo("warning_sign", "Alert", "▲", 0xFFFFAB00L, 0xFF1A1A1AL, "wiggle"),
        StickyVectorPresetInfo("boom_comic", "BOOM!", "✸", 0xFFFF3D00L, 0xFFFFEA00L, "bounce")
    )

    val QUICK_EMOJIS: List<String> = listOf(
        "🔥", "😂", "❤️", "✨", "⚡", "👑", "💀", "🚀",
        "🎬", "🎵", "💯", "🤯", "😎", "🤩", "💥", "🎯",
        "💎", "🌈", "🫶", "🙌", "👏", "🎉", "🛸", "🦋"
    )

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && oldValue !== newValue && !oldValue.isRecycled) {
                runCatching { oldValue.recycle() }
            }
        }
    }

    @Suppress("DEPRECATION")
    private val movieCache = LruCache<String, Movie>(10)

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Pure-Kotlin animation evaluator (JVM unit-testable, 1:1 between Preview and Export).
     */
    fun evaluateMotion(clip: StickyClipItem, globalTimeMs: Long): StickyMotionEval {
        val endMs = clip.endMs()
        if (globalTimeMs < clip.startMs || globalTimeMs >= endMs) {
            return StickyMotionEval(visible = false, alpha = 0f)
        }
        val localMs = (globalTimeMs - clip.startMs).coerceAtLeast(0L)
        val remainMs = (endMs - globalTimeMs).coerceAtLeast(0L)
        val inDur = clip.animInDurationMs.coerceIn(80L, 2_000L).toFloat()
        val outDur = clip.animOutDurationMs.coerceIn(80L, 2_000L).toFloat()
        val speed = clip.animSpeed.coerceIn(0.25f, 3.0f)

        var alpha = 1f
        var scale = 1f
        var offX = 0f
        var offY = 0f
        var rotDelta = 0f

        // In animation
        if (localMs < inDur && clip.animIn != "none") {
            val t = (localMs / inDur).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            when (clip.animIn) {
                "pop" -> {
                    val overshoot = if (t < 0.7f) (t / 0.7f) * 1.16f else 1.16f - ((t - 0.7f) / 0.3f) * 0.16f
                    scale *= overshoot.coerceAtLeast(0.05f)
                    alpha *= t.coerceIn(0f, 1f)
                }
                "fade" -> alpha *= ease
                "slide_up" -> {
                    offY += (1f - ease) * 0.12f
                    alpha *= ease
                }
                "zoom_in" -> {
                    scale *= (0.25f + 0.75f * ease)
                    alpha *= ease
                }
                "spin_in" -> {
                    scale *= (0.3f + 0.7f * ease)
                    rotDelta += (1f - ease) * -180f
                    alpha *= ease
                }
            }
        }

        // Out animation
        if (remainMs < outDur && clip.animOut != "none") {
            val t = (remainMs / outDur).coerceIn(0f, 1f)
            val ease = t * t * (3f - 2f * t)
            when (clip.animOut) {
                "fade" -> alpha *= ease
                "pop" -> {
                    scale *= (0.15f + 0.85f * ease)
                    alpha *= ease
                }
                "slide_down" -> {
                    offY += (1f - ease) * 0.12f
                    alpha *= ease
                }
            }
        }

        // Continuous Loop animation
        val sec = (localMs / 1000.0) * speed.toDouble()
        when (clip.loopAnim) {
            "pulse" -> scale *= (1.0 + 0.09 * sin(sec * 2.0 * PI * 1.35)).toFloat()
            "float" -> offY += (0.018 * sin(sec * 2.0 * PI * 0.9)).toFloat()
            "spin" -> rotDelta += ((sec * 120.0) % 360.0).toFloat()
            "wiggle" -> rotDelta += (10.0 * sin(sec * 2.0 * PI * 2.4)).toFloat()
            "bounce" -> offY -= (0.028 * abs(sin(sec * PI * 1.6))).toFloat()
        }

        return StickyMotionEval(
            visible = alpha > 0.005f,
            alpha = alpha.coerceIn(0f, 1f),
            scale = scale.coerceIn(0.05f, 4.0f),
            offsetXFraction = offX,
            offsetYFraction = offY,
            rotationDeltaDeg = rotDelta
        )
    }

    /**
     * Pure-Kotlin offline AI prompt -> custom vector JSON synthesizer.
     * Works 100% offline with zero external API keys, and produces structured vector layers rendered by StickyClipRenderer!
     */
    fun synthesizeOfflineAiSticky(prompt: String): StickyClipItem {
        val q = prompt.lowercase(Locale.US).trim()
        val label = prompt.trim().take(24).ifBlank { "AI Sticker" }
        val accent = when {
            "fire" in q || "flame" in q || "red" in q || "love" in q || "heart" in q -> 0xFFFF3D00L
            "gold" in q || "crown" in q || "star" in q || "sun" in q || "yellow" in q -> 0xFFFFD54FL
            "green" in q || "money" in q || "check" in q || "neon" in q -> 0xFF00E676L
            "purple" in q || "cyber" in q || "magic" in q || "galaxy" in q -> 0xFFE040FBL
            else -> 0xFF00E5FFL
        }
        val secondary = when {
            "fire" in q || "flame" in q -> 0xFFFFEA00L
            "cyber" in q || "neon" in q -> 0xFF00E5FFL
            else -> 0xFFFFFFFFL
        }
        val preset = when {
            "heart" in q || "love" in q -> "pulse_heart"
            "arrow" in q || "point" in q -> "neon_arrow"
            "fire" in q || "ring" in q || "portal" in q -> "fire_ring"
            "sub" in q || "youtube" in q || "follow" in q -> "subscribe_pill"
            "crown" in q || "king" in q || "royal" in q -> "crown_gold"
            "bolt" in q || "thunder" in q || "electric" in q -> "lightning_bolt"
            "check" in q || "verify" in q || "tick" in q -> "check_badge"
            "star" in q || "galaxy" in q -> "star_spin"
            "live" in q || "rec" in q -> "live_badge"
            "warn" in q || "alert" in q || "danger" in q -> "warning_sign"
            "boom" in q || "comic" in q || "pow" in q || "bang" in q -> "boom_comic"
            else -> "custom_badge"
        }
        val badgeText = prompt.trim()
            .replace(Regex("[^A-Za-z0-9!@#&*+\\- ]"), "")
            .trim()
            .uppercase(Locale.US)
            .take(12)
            .ifBlank { "AI ART" }
        val customJson = if (preset == "custom_badge") {
            """{"shape":"star_badge","text":"$badgeText","accent":$accent,"secondary":$secondary}"""
        } else ""

        return StickyClipItem(
            id = "stk_ai_${UUID.randomUUID().toString().take(8)}",
            kind = "vector",
            label = label,
            vectorPresetId = preset,
            customVectorJson = customJson,
            accentColorHex = accent,
            secondaryColorHex = secondary,
            loopAnim = if ("spin" in q || "portal" in q || "ring" in q) "spin" else "pulse",
            isAiGenerated = true
        )
    }

    /**
     * Imports any device image / GIF / WebP into app storage, OR builds a crisp circular die-cut Selfie Avatar sticker!
     */
    fun importStickerFileFromUri(
        context: Context,
        uri: Uri,
        asSelfieAvatar: Boolean = false
    ): Pair<String, String>? {
        val dir = File(context.filesDir, "sticky_assets").apply { mkdirs() }
        val mime = runCatching { context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US) }.getOrDefault("")
        val isGif = !asSelfieAvatar && (mime.contains("gif") || uri.toString().lowercase(Locale.US).endsWith(".gif"))
        if (isGif) {
            val outFile = File(dir, "stk_gif_${System.currentTimeMillis()}.gif")
            return try {
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(outFile).use { out -> inp.copyTo(out) }
                } ?: return null
                "gif" to outFile.absolutePath
            } catch (_: Exception) {
                runCatching { outFile.delete() }
                null
            }
        }

        val rawBmp = try {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                BitmapFactory.decodeStream(inp)
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val outFile = File(dir, "stk_${if (asSelfieAvatar) "avatar" else "img"}_${System.currentTimeMillis()}.png")
        return try {
            val finalBmp = if (asSelfieAvatar) buildDieCutAvatarSticker(rawBmp) else scaleDownSticker(rawBmp, 768)
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            if (finalBmp !== rawBmp && !finalBmp.isRecycled) finalBmp.recycle()
            if (!rawBmp.isRecycled) rawBmp.recycle()
            bitmapCache.remove(outFile.absolutePath)
            (if (asSelfieAvatar) "ai_art" else "image") to outFile.absolutePath
        } catch (_: Exception) {
            if (!rawBmp.isRecycled) rawBmp.recycle()
            runCatching { outFile.delete() }
            null
        }
    }

    private fun scaleDownSticker(src: Bitmap, maxDim: Int): Bitmap {
        val m = max(src.width, src.height)
        if (m <= maxDim) return src
        val ratio = maxDim.toFloat() / m.toFloat()
        val nw = (src.width * ratio).roundToInt().coerceAtLeast(32)
        val nh = (src.height * ratio).roundToInt().coerceAtLeast(32)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    /**
     * Turns a user selfie/photo into a clean studio die-cut circular avatar sticker with white sticker outline & cyan halo.
     */
    private fun buildDieCutAvatarSticker(src: Bitmap): Bitmap {
        val size = 512
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pad = 26f
        val r = (size / 2f) - pad

        // Outer neon cyan aura ring
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 14f
            color = 0xCC00E5FF.toInt()
        }
        c.drawCircle(size / 2f, size / 2f, r + 8f, glowPaint)

        // Classic die-cut crisp white sticker border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        c.drawCircle(size / 2f, size / 2f, r + 4f, borderPaint)

        // Center-crop source photo inside circle
        val circleBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cc = Canvas(circleBmp)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        cc.drawCircle(size / 2f, size / 2f, r - 6f, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        val side = min(src.width, src.height)
        val sx = (src.width - side) / 2
        val sy = (src.height - side) / 2
        val srcRect = android.graphics.Rect(sx, sy, sx + side, sy + side)
        val dstRect = RectF(pad + 6f, pad + 6f, size - pad - 6f, size - pad - 6f)
        cc.drawBitmap(src, srcRect, dstRect, maskPaint)

        c.drawBitmap(circleBmp, 0f, 0f, null)
        circleBmp.recycle()
        return out
    }

    fun drawStickyClip(
        canvas: Canvas,
        clip: StickyClipItem,
        stageWidth: Float,
        stageHeight: Float,
        globalTimeMs: Long
    ): MeasuredStickyBounds? {
        val resolved = UniversalKeyframeEngine.resolveStickyClipAt(clip, globalTimeMs)
        val eval = evaluateMotion(resolved, globalTimeMs)
        if (!eval.visible) return null

        val minDim = min(stageWidth, stageHeight).coerceAtLeast(100f)
        val baseSide = (minDim * 0.24f) * resolved.scale.coerceIn(0.15f, 12.0f)
        val cx = (resolved.posX + eval.offsetXFraction) * stageWidth
        val cy = (resolved.posY + eval.offsetYFraction) * stageHeight
        val totalRotZ = resolved.rotationDeg + eval.rotationDeltaDeg
        val finalAlpha = (resolved.opacity.coerceIn(0f, 1f) * eval.alpha).coerceIn(0f, 1f)
        val localMs = (globalTimeMs - resolved.startMs).coerceAtLeast(0L)

        var boxW = baseSide
        var boxH = baseSide

        canvas.save()
        canvas.translate(cx, cy)
        val rotX = resolved.rotateXDeg.coerceIn(-360f, 360f)
        val rotY = resolved.rotateYDeg.coerceIn(-360f, 360f)
        if (abs(rotX) > 0.05f || abs(rotY) > 0.05f) {
            val cam = Camera()
            cam.setLocation(0f, 0f, -resolved.cameraPerspective.coerceIn(4f, 30f))
            cam.rotateX(rotX)
            cam.rotateY(rotY)
            cam.rotateZ(-totalRotZ)
            val mat = Matrix()
            cam.getMatrix(mat)
            canvas.concat(mat)
        } else {
            canvas.rotate(totalRotZ)
        }
        val fx = if (resolved.flipX) -1f else 1f
        val fy = if (resolved.flipY) -1f else 1f
        canvas.scale(eval.scale * fx, eval.scale * fy)

        val alphaInt = (finalAlpha * 255f).roundToInt().coerceIn(0, 255)
        when (resolved.kind) {
            "emoji" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = baseSide * 0.82f
                    textAlign = Paint.Align.CENTER
                    alpha = alphaInt
                }
                val fm = p.fontMetrics
                val baseline = -(fm.ascent + fm.descent) * 0.5f
                canvas.drawText(resolved.emoji.ifBlank { "🔥" }, 0f, baseline, p)
            }
            "gif" -> {
                val drawn = drawGifFrame(canvas, resolved.filePath, baseSide, localMs, alphaInt)
                if (!drawn) {
                    drawVectorPreset(canvas, "sparkle_burst", resolved.customVectorJson, baseSide, resolved.accentColorHex, resolved.secondaryColorHex, localMs, alphaInt)
                }
            }
            "image", "ai_art" -> {
                val bmp = loadCachedBitmap(resolved.filePath)
                if (bmp != null && !bmp.isRecycled) {
                    val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                    if (ratio >= 1f) {
                        boxW = baseSide
                        boxH = baseSide / ratio
                    } else {
                        boxH = baseSide
                        boxW = baseSide * ratio
                    }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt }
                    canvas.drawBitmap(bmp, null, RectF(-boxW * 0.5f, -boxH * 0.5f, boxW * 0.5f, boxH * 0.5f), p)
                } else {
                    drawVectorPreset(canvas, resolved.vectorPresetId.ifBlank { "sparkle_burst" }, resolved.customVectorJson, baseSide, resolved.accentColorHex, resolved.secondaryColorHex, localMs, alphaInt)
                }
            }
            else -> {
                if (resolved.vectorPresetId == "subscribe_pill" || resolved.vectorPresetId == "live_badge") {
                    boxW = baseSide * 1.45f
                    boxH = baseSide * 0.56f
                }
                drawVectorPreset(
                    canvas = canvas,
                    presetId = resolved.vectorPresetId,
                    customJson = resolved.customVectorJson,
                    side = baseSide,
                    accentHex = resolved.accentColorHex,
                    secondaryHex = resolved.secondaryColorHex,
                    localMs = localMs,
                    alphaInt = alphaInt
                )
            }
        }
        canvas.restore()

        return MeasuredStickyBounds(
            centerX = cx,
            centerY = cy,
            boxWidth = boxW * eval.scale,
            boxHeight = boxH * eval.scale,
            rotationDeg = totalRotZ
        )
    }

    private fun loadCachedBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        bitmapCache.get(path)?.let { if (!it.isRecycled) return it }
        val f = File(path)
        if (!f.exists() || !f.isFile) return null
        val bmp = runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() ?: return null
        bitmapCache.put(path, bmp)
        return bmp
    }

    @Suppress("DEPRECATION")
    private fun drawGifFrame(canvas: Canvas, path: String, side: Float, localMs: Long, alphaInt: Int): Boolean {
        if (path.isBlank()) return false
        val movie = movieCache.get(path) ?: run {
            val f = File(path)
            if (!f.exists() || !f.isFile) return false
            val m = runCatching { FileInputStream(f).use { Movie.decodeStream(it) } }.getOrNull() ?: return false
            movieCache.put(path, m)
            m
        }
        val mw = movie.width().coerceAtLeast(1)
        val mh = movie.height().coerceAtLeast(1)
        val dur = movie.duration().let { if (it <= 0) 1000 else it }
        movie.setTime((localMs % dur.toLong()).toInt())
        val scale = side / max(mw, mh).toFloat()
        canvas.save()
        if (alphaInt < 250) {
            val layerPaint = Paint().apply { alpha = alphaInt }
            canvas.saveLayer(-side, -side, side, side, layerPaint)
        }
        canvas.scale(scale, scale)
        canvas.translate(-mw * 0.5f, -mh * 0.5f)
        movie.draw(canvas, 0f, 0f)
        if (alphaInt < 250) canvas.restore()
        canvas.restore()
        return true
    }

    private fun drawVectorPreset(
        canvas: Canvas,
        presetId: String,
        customJson: String,
        side: Float,
        accentHex: Long,
        secondaryHex: Long,
        localMs: Long,
        alphaInt: Int
    ) {
        val half = side * 0.5f
        val phase = (localMs / 1000.0) * 2.0 * PI
        val c1 = withAlpha(accentHex.toInt(), alphaInt)
        val c2 = withAlpha(secondaryHex.toInt(), alphaInt)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = c1 }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (side * 0.065f).coerceAtLeast(3f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = c2
        }

        if (customJson.isNotBlank()) {
            val customText = runCatching {
                val obj = jsonParser.parseToJsonElement(customJson).jsonObject
                (obj["text"] as? JsonPrimitive)?.content ?: "AI"
            }.getOrDefault("AI")
            fillPaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
            val starPath = buildStarPath(10, half * 0.92f, half * 0.66f)
            canvas.drawPath(starPath, fillPaint)
            canvas.drawPath(starPath, strokePaint)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(0xFF141418.toInt(), alphaInt)
                textSize = side * 0.22f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val fm = tp.fontMetrics
            canvas.drawText(customText.take(10), 0f, -(fm.ascent + fm.descent) * 0.5f, tp)
            return
        }

        when (presetId) {
            "pulse_heart" -> {
                fillPaint.shader = LinearGradient(0f, -half, 0f, half, c1, c2, Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(0f, half * 0.72f)
                    cubicTo(-half * 1.05f, half * 0.05f, -half * 0.85f, -half * 0.92f, 0f, -half * 0.30f)
                    cubicTo(half * 0.85f, -half * 0.92f, half * 1.05f, half * 0.05f, 0f, half * 0.72f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
                strokePaint.color = withAlpha(Color.WHITE, (alphaInt * 0.8f).roundToInt())
                canvas.drawPath(p, strokePaint)
            }
            "neon_arrow" -> {
                fillPaint.shader = LinearGradient(-half, 0f, half, 0f, c2, c1, Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-half * 0.85f, -half * 0.24f)
                    lineTo(half * 0.08f, -half * 0.24f)
                    lineTo(half * 0.08f, -half * 0.62f)
                    lineTo(half * 0.88f, 0f)
                    lineTo(half * 0.08f, half * 0.62f)
                    lineTo(half * 0.08f, half * 0.24f)
                    lineTo(-half * 0.85f, half * 0.24f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
                canvas.drawPath(p, strokePaint)
            }
            "fire_ring" -> {
                strokePaint.strokeWidth = side * 0.11f
                strokePaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
                canvas.drawCircle(0f, 0f, half * 0.76f, strokePaint)
                val sparkP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c2 }
                for (i in 0 until 12) {
                    val a = (i / 12.0) * 2.0 * PI + phase * 0.6
                    val r = half * (0.76f + 0.10f * sin(phase * 2.0 + i).toFloat())
                    canvas.drawCircle((cos(a) * r).toFloat(), (sin(a) * r).toFloat(), side * 0.045f, sparkP)
                }
            }
            "subscribe_pill", "live_badge" -> {
                val pw = side * 0.72f
                val ph = side * 0.28f
                fillPaint.color = c1
                canvas.drawRoundRect(RectF(-pw, -ph, pw, ph), ph, ph, fillPaint)
                strokePaint.strokeWidth = (side * 0.03f).coerceAtLeast(2f)
                canvas.drawRoundRect(RectF(-pw, -ph, pw, ph), ph, ph, strokePaint)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = c2
                    textSize = side * 0.20f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val fm = tp.fontMetrics
                val txt = if (presetId == "live_badge") "● LIVE" else "▶ SUBSCRIBE"
                canvas.drawText(txt, 0f, -(fm.ascent + fm.descent) * 0.5f, tp)
            }
            "crown_gold" -> {
                fillPaint.shader = LinearGradient(0f, -half, 0f, half, c1, c2, Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(-half * 0.80f, half * 0.55f)
                    lineTo(-half * 0.88f, -half * 0.35f)
                    lineTo(-half * 0.32f, half * 0.08f)
                    lineTo(0f, -half * 0.65f)
                    lineTo(half * 0.32f, half * 0.08f)
                    lineTo(half * 0.88f, -half * 0.35f)
                    lineTo(half * 0.80f, half * 0.55f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
                canvas.drawPath(p, strokePaint)
            }
            "lightning_bolt" -> {
                fillPaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
                val p = Path().apply {
                    moveTo(half * 0.14f, -half * 0.88f)
                    lineTo(-half * 0.55f, half * 0.08f)
                    lineTo(-half * 0.02f, half * 0.08f)
                    lineTo(-half * 0.22f, half * 0.88f)
                    lineTo(half * 0.58f, -half * 0.12f)
                    lineTo(half * 0.05f, -half * 0.12f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
                canvas.drawPath(p, strokePaint)
            }
            "check_badge" -> {
                canvas.drawCircle(0f, 0f, half * 0.78f, fillPaint)
                strokePaint.strokeWidth = side * 0.11f
                val p = Path().apply {
                    moveTo(-half * 0.36f, half * 0.02f)
                    lineTo(-half * 0.08f, half * 0.30f)
                    lineTo(half * 0.42f, -half * 0.28f)
                }
                canvas.drawPath(p, strokePaint)
            }
            "star_spin" -> {
                fillPaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
                val star = buildStarPath(5, half * 0.88f, half * 0.40f)
                canvas.drawPath(star, fillPaint)
                canvas.drawPath(star, strokePaint)
            }
            "warning_sign" -> {
                val p = Path().apply {
                    moveTo(0f, -half * 0.80f)
                    lineTo(half * 0.86f, half * 0.68f)
                    lineTo(-half * 0.86f, half * 0.68f)
                    close()
                }
                canvas.drawPath(p, fillPaint)
                canvas.drawPath(p, strokePaint)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = c2
                    textSize = side * 0.46f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("!", 0f, half * 0.42f, tp)
            }
            "boom_comic" -> {
                fillPaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
                val burst = buildStarPath(12, half * 0.94f, half * 0.54f)
                canvas.drawPath(burst, fillPaint)
                canvas.drawPath(burst, strokePaint)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(Color.WHITE, alphaInt)
                    textSize = side * 0.24f
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val fm = tp.fontMetrics
                canvas.drawText("BOOM!", 0f, -(fm.ascent + fm.descent) * 0.5f, tp)
            }
            else -> {
                // Sparkle Burst (4-point animated diamond star + orbiting mini stars)
                fillPaint.shader = LinearGradient(-half, -half, half, half, c1, c2, Shader.TileMode.CLAMP)
                val sparkle = buildStarPath(4, half * 0.88f, half * 0.24f)
                canvas.drawPath(sparkle, fillPaint)
                val mini = buildStarPath(4, half * 0.26f, half * 0.08f)
                canvas.save()
                canvas.translate(half * 0.55f, -half * 0.52f)
                canvas.rotate((phase * 25.0).toFloat())
                canvas.drawPath(mini, fillPaint)
                canvas.restore()
            }
        }
    }

    private fun buildStarPath(points: Int, outerR: Float, innerR: Float): Path {
        val p = Path()
        val total = points * 2
        for (i in 0 until total) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = -PI / 2.0 + (i.toDouble() / total.toDouble()) * 2.0 * PI
            val x = (cos(angle) * r).toFloat()
            val y = (sin(angle) * r).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))
}
