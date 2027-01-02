package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Color
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.neurasamu.build.neura_dub.R
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.TextClipItem
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class MeasuredTextBounds(
    val centerX: Float,
    val centerY: Float,
    val boxWidth: Float,
    val boxHeight: Float,
    val rotationDeg: Float
)

data class NormalizedTextMetrics(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val estimatedLines: Int,
    val strokeBleedPx: Float,
    val slantBleedPx: Float
)

object TextClipRenderer {

    val FONT_OPTIONS: List<Pair<String, String>> = listOf(
        "bold" to "Bold",
        "display" to "Heavy",
        "condensed" to "Tall",
        "sans" to "Sans",
        "serif" to "Serif",
        "mono" to "Mono",
        "thin" to "Thin",
        "light" to "Light",
        "medium" to "Medium",
        "slab" to "Slab",
        "casual" to "Casual",
        "cursive" to "Script",
        "wide" to "Wide"
    )

    fun resolveTypeface(fontId: String, isBold: Boolean, isItalic: Boolean): Typeface {
        val style = when {
            isBold && isItalic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val base = when (fontId.lowercase()) {
            "serif" -> Typeface.SERIF
            "mono" -> Typeface.MONOSPACE
            "condensed" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            "display" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
            "thin" -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
            "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            "slab" -> Typeface.create("serif-monospace", Typeface.NORMAL)
            "casual" -> Typeface.create("casual", Typeface.NORMAL)
            "cursive" -> Typeface.create("cursive", Typeface.NORMAL)
            "wide" -> Typeface.create("sans-serif-black", Typeface.NORMAL)
            "bold" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            else -> Typeface.SANS_SERIF
        }
        return Typeface.create(base, style)
    }

    private fun buildTextPaint(
        clip: TextClipItem,
        stageMinDim: Float,
        alphaScale: Float,
        isStroke: Boolean
    ): TextPaint {
        val basePx = (stageMinDim * (clip.fontSizeSp.coerceIn(12f, 160f) / 360f)) * clip.scale.coerceIn(0.15f, 14.0f)
        val totalAlpha = (clip.opacity.coerceIn(0.05f, 1f) * alphaScale.coerceIn(0f, 1f))
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = basePx.coerceAtLeast(10f)
            typeface = resolveTypeface(clip.fontId, clip.isBold, clip.isItalic)
            isUnderlineText = clip.isUnderline && !isStroke
            letterSpacing = clip.letterSpacing.coerceIn(-2f, 12f) * 0.04f
            if (kotlin.math.abs(clip.skewX) > 0.005f) {
                textSkewX = clip.skewX.coerceIn(-0.45f, 0.45f)
            }
            if (clip.fontId.equals("wide", ignoreCase = true)) {
                textScaleX = 1.22f
            }
            if (isStroke) {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                strokeWidth = (stageMinDim * (clip.borderWidthDp.coerceIn(0f, 12f) / 180f)) * clip.scale.coerceIn(0.2f, 10.0f)
                color = applyAlphaToArgb(clip.borderColorHex.toInt(), totalAlpha)
            } else {
                style = Paint.Style.FILL
                color = applyAlphaToArgb(clip.textColorHex.toInt(), totalAlpha)
                if (clip.shadowEnabled) {
                    val rad = (stageMinDim * (clip.shadowRadius.coerceIn(0f, 16f) / 260f)).coerceAtLeast(1f)
                    val shCol = applyAlphaToArgb(clip.shadowColorHex.toInt(), totalAlpha)
                    setShadowLayer(
                        rad,
                        rad * clip.shadowOffsetX.coerceIn(-2.5f, 2.5f),
                        rad * clip.shadowOffsetY.coerceIn(-2.5f, 2.5f),
                        shCol
                    )
                }
            }
        }
    }

    private fun applyAlphaToArgb(argb: Int, factor: Float): Int {
        val origA = Color.alpha(argb)
        val newA = (origA * factor.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(newA, Color.red(argb), Color.green(argb), Color.blue(argb))
    }

    private fun makeLayout(
        text: String,
        paint: TextPaint,
        maxWidthPx: Int,
        alignment: Int,
        lineMult: Float
    ): StaticLayout {
        val align = when (alignment) {
            0 -> Layout.Alignment.ALIGN_NORMAL
            2 -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_CENTER
        }
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxWidthPx.coerceAtLeast(32))
            .setAlignment(align)
            .setLineSpacing(0f, lineMult.coerceIn(0.8f, 2.2f))
            .setIncludePad(false)
            .build()
    }

    /**
     * Phase 3: Pure-Kotlin precision text metrics estimator (JVM unit-testable, matches drawTextClipResolved geometry).
     * Computes stroke halo, skewX overhang, multi-line wrapping count, and normalized [0..1] stage bounds.
     */
    fun computeStrokePx(clip: TextClipItem, stageMinDim: Float): Float {
        if (clip.borderWidthDp <= 0.1f) return 0f
        return (stageMinDim * (clip.borderWidthDp.coerceIn(0f, 12f) / 180f)) * clip.scale.coerceIn(0.2f, 10.0f)
    }

    fun computeSlantOverhangPx(clip: TextClipItem, textSizePx: Float): Float {
        val sk = kotlin.math.abs(clip.skewX.coerceIn(-0.45f, 0.45f))
        val italicExtra = if (clip.isItalic) 0.18f else 0f
        return textSizePx * (sk + italicExtra) * 0.52f
    }

    fun estimateNormalizedBounds(
        clip: TextClipItem,
        stageWidth: Float,
        stageHeight: Float
    ): NormalizedTextMetrics {
        val safeW = stageWidth.coerceAtLeast(100f)
        val safeH = stageHeight.coerceAtLeast(100f)
        val minDim = minOf(safeW, safeH)
        val textSizePx = ((minDim * (clip.fontSizeSp.coerceIn(12f, 160f) / 360f)) * clip.scale.coerceIn(0.15f, 14.0f)).coerceAtLeast(10f)
        val maxTextW = if (clip.wrapEnabled) (safeW * clip.maxWidthRatio.coerceIn(0.25f, 0.95f)).coerceAtLeast(64f) else 100_000f
        val rawText = (if (clip.isAllCaps) clip.text.uppercase() else clip.text).ifEmpty { "Text" }

        val glyphAdvanceFactor = when (clip.fontId.lowercase()) {
            "condensed" -> 0.46f
            "wide" -> 0.74f
            "mono", "slab" -> 0.62f
            "display", "bold" -> 0.60f
            else -> 0.56f
        }
        val letterExtra = clip.letterSpacing.coerceIn(-2f, 12f) * 0.04f * textSizePx
        val avgCharPx = (textSizePx * glyphAdvanceFactor + letterExtra).coerceAtLeast(textSizePx * 0.25f)

        var totalLines = 0
        var maxLineW = 0f
        for (para in rawText.split('\n')) {
            val pLen = para.length.coerceAtLeast(1)
            val paraW = pLen * avgCharPx
            if (paraW <= maxTextW) {
                totalLines += 1
                maxLineW = max(maxLineW, paraW)
            } else {
                val wrapped = ceil((paraW / maxTextW).toDouble()).toInt().coerceAtLeast(1)
                totalLines += wrapped
                maxLineW = max(maxLineW, maxTextW)
            }
        }
        val lines = totalLines.coerceAtLeast(1)
        val strokePx = computeStrokePx(clip, minDim)
        val slantPx = computeSlantOverhangPx(clip, textSizePx)
        val padX = minDim * 0.028f * clip.scale.coerceIn(0.5f, 2.0f) + strokePx * 0.55f + slantPx
        val padY = minDim * 0.016f * clip.scale.coerceIn(0.5f, 2.0f) + strokePx * 0.55f
        val contentH = lines * textSizePx * clip.lineHeightMult.coerceIn(0.8f, 2.2f)
        val boxW = maxLineW.coerceIn(32f, maxTextW) + padX * 2f
        val boxH = contentH.coerceAtLeast(textSizePx) + padY * 2f
        val wFrac = boxW / safeW
        val hFrac = boxH / safeH
        return NormalizedTextMetrics(
            left = clip.posX - wFrac * 0.5f,
            top = clip.posY - hFrac * 0.5f,
            right = clip.posX + wFrac * 0.5f,
            bottom = clip.posY + hFrac * 0.5f,
            widthFrac = wFrac,
            heightFrac = hFrac,
            estimatedLines = lines,
            strokeBleedPx = strokePx,
            slantBleedPx = slantPx
        )
    }

    fun drawTextClip(
        canvas: Canvas,
        clip: TextClipItem,
        stageWidth: Float,
        stageHeight: Float,
        globalTimeMs: Long
    ): MeasuredTextBounds? {
        return drawTextClipResolved(
            canvas = canvas,
            clip = UniversalKeyframeEngine.resolveTextClipAt(clip, globalTimeMs),
            stageWidth = stageWidth,
            stageHeight = stageHeight,
            globalTimeMs = globalTimeMs
        )
    }

    private fun drawTextClipResolved(
        canvas: Canvas,
        clip: TextClipItem,
        stageWidth: Float,
        stageHeight: Float,
        globalTimeMs: Long
    ): MeasuredTextBounds? {
        val eval = TextTimelineEngine.evaluateAnimation(clip, globalTimeMs)
        if (!eval.visible) return null

        val rawText = if (clip.isAllCaps) clip.text.uppercase() else clip.text
        val fullText = rawText.ifEmpty { "Text" }
        val displayText = if (eval.revealCharFraction < 0.999f) {
            val count = ceil(fullText.length * eval.revealCharFraction.toDouble()).toInt().coerceIn(1, fullText.length)
            fullText.substring(0, count)
        } else {
            fullText
        }

        val minDim = minOf(stageWidth, stageHeight).coerceAtLeast(100f)
        val fillPaint = buildTextPaint(clip, minDim, eval.alpha, isStroke = false)
        // Free-overflow by default: NEVER break words mid-word when scaling giant text/emojis across canvas walls!
        val maxTextW = if (clip.wrapEnabled) {
            (stageWidth * clip.maxWidthRatio.coerceIn(0.25f, 0.95f)).roundToInt().coerceAtLeast(64)
        } else {
            val widestLine = fullText.split('\n').maxOfOrNull { line -> fillPaint.measureText(line) } ?: 64f
            (ceil(widestLine.toDouble()).toInt() + 24).coerceAtLeast(64)
        }
        val fullLayout = makeLayout(fullText, fillPaint, maxTextW, clip.alignment, clip.lineHeightMult)

        var maxLineW = 0f
        for (i in 0 until fullLayout.lineCount) {
            maxLineW = max(maxLineW, fullLayout.getLineWidth(i))
        }
        // Phase 3: +2px sub-pixel guard prevents accidental word-wrap reflow during typewriter/stroke/glow passes
        val tightW = (ceil(maxLineW.toDouble()).toInt() + 2).coerceIn(32, maxTextW)
        val fillLayout = makeLayout(displayText, fillPaint, tightW, clip.alignment, clip.lineHeightMult)

        val strokeBleedPx = computeStrokePx(clip, minDim)
        val slantBleedPx = computeSlantOverhangPx(clip, fillPaint.textSize)
        val padX = minDim * 0.028f * clip.scale.coerceIn(0.5f, 2.0f) + strokeBleedPx * 0.55f + slantBleedPx
        val padY = minDim * 0.016f * clip.scale.coerceIn(0.5f, 2.0f) + strokeBleedPx * 0.55f
        val contentW = tightW.toFloat()
        val contentH = fullLayout.height.toFloat().coerceAtLeast(fillPaint.textSize)
        val boxW = contentW + padX * 2f
        val boxH = contentH + padY * 2f

        // Allow full off-screen wall hiding on all 4 edges (left/right/top/bottom)
        val cx = (clip.posX + eval.offsetXFraction) * stageWidth
        val cy = (clip.posY + eval.offsetYFraction) * stageHeight

        canvas.save()
        canvas.translate(cx, cy)
        val totalRotZ = clip.rotationDeg + eval.rotationDeltaDeg
        val rotX = clip.rotateXDeg.coerceIn(-360f, 360f)
        val rotY = clip.rotateYDeg.coerceIn(-360f, 360f)
        if (kotlin.math.abs(rotX) > 0.05f || kotlin.math.abs(rotY) > 0.05f) {
            val cam = Camera()
            cam.setLocation(0f, 0f, -clip.cameraPerspective.coerceIn(4f, 30f))
            cam.rotateX(rotX)
            cam.rotateY(rotY)
            cam.rotateZ(-totalRotZ)
            val mat = Matrix()
            cam.getMatrix(mat)
            canvas.concat(mat)
        } else {
            canvas.rotate(totalRotZ)
        }
        canvas.scale(eval.scale, eval.scale)

        // 1. Optional Label Background Pill / Box
        val labelArgb = clip.labelBgColorHex.toInt()
        if (Color.alpha(labelArgb) > 4) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyAlphaToArgb(labelArgb, clip.opacity * eval.alpha)
            }
            val rect = RectF(-boxW / 2f, -boxH / 2f, boxW / 2f, boxH / 2f)
            val corner = (minDim * (clip.labelCornerDp / 360f)) * clip.scale.coerceIn(0.5f, 2.0f)
            canvas.drawRoundRect(rect, corner, corner, bgPaint)
        }

        // 2. Optional Neon / Soft Outer Glow Pass (drawn behind stroke & fill)
        canvas.translate(-contentW / 2f, -contentH / 2f)
        if (clip.glowEnabled && clip.glowRadius > 0.5f && Color.alpha(clip.glowColorHex.toInt()) > 4) {
            val glowPx = (minDim * (clip.glowRadius.coerceIn(0.5f, 24f) / 180f) * clip.scale.coerceIn(0.4f, 2.5f)).coerceAtLeast(2f)
            val glowPaint = buildTextPaint(clip, minDim, eval.alpha, isStroke = false).apply {
                clearShadowLayer()
                color = applyAlphaToArgb(clip.glowColorHex.toInt(), clip.opacity.coerceIn(0.05f, 1f) * eval.alpha)
                maskFilter = BlurMaskFilter(glowPx, BlurMaskFilter.Blur.NORMAL)
            }
            val glowLayout = makeLayout(displayText, glowPaint, tightW, clip.alignment, clip.lineHeightMult)
            glowLayout.draw(canvas)
        }

        // 3. Border Stroke Pass (drawn behind fill)
        if (clip.borderWidthDp > 0.1f && Color.alpha(clip.borderColorHex.toInt()) > 4) {
            val strokePaint = buildTextPaint(clip, minDim, eval.alpha, isStroke = true)
            val strokeLayout = makeLayout(displayText, strokePaint, tightW, clip.alignment, clip.lineHeightMult)
            strokeLayout.draw(canvas)
        }

        // 4. Fill Pass (supports 2-stop or 3-stop AI Gradient + Drop Shadow!)
        if (clip.gradientEnabled) {
            val totalA = clip.opacity.coerceIn(0.05f, 1f) * eval.alpha
            val cStart = applyAlphaToArgb(clip.gradientStartHex.toInt(), totalA)
            val cEnd = applyAlphaToArgb(clip.gradientEndHex.toInt(), totalA)
            val hasMid = Color.alpha(clip.gradientMidHex.toInt()) > 4
            val rad = Math.toRadians(clip.gradientAngleDeg.toDouble())
            val dx = kotlin.math.cos(rad).toFloat() * contentW * 0.5f
            val dy = kotlin.math.sin(rad).toFloat() * contentH * 0.5f
            val gCx = contentW * 0.5f
            val gCy = contentH * 0.5f
            val colors = if (hasMid) {
                intArrayOf(cStart, applyAlphaToArgb(clip.gradientMidHex.toInt(), totalA), cEnd)
            } else {
                intArrayOf(cStart, cEnd)
            }
            val stops = if (hasMid) floatArrayOf(0f, 0.5f, 1f) else floatArrayOf(0f, 1f)
            fillPaint.shader = LinearGradient(
                gCx - dx, gCy - dy, gCx + dx, gCy + dy,
                colors, stops, Shader.TileMode.CLAMP
            )
            val gradLayout = makeLayout(displayText, fillPaint, tightW, clip.alignment, clip.lineHeightMult)
            gradLayout.draw(canvas)
        } else {
            fillLayout.draw(canvas)
        }
        canvas.restore()

        return MeasuredTextBounds(
            centerX = cx,
            centerY = cy,
            boxWidth = boxW * eval.scale,
            boxHeight = boxH * eval.scale,
            rotationDeg = clip.rotationDeg + eval.rotationDeltaDeg
        )
    }

    fun loadAppWatermarkBitmap(context: Context): Bitmap? {
        return try {
            // Decode unscaled full-resolution (432x432) launcher artwork so watermark stays 100% razor-sharp at every export resolution
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_foreground, opts)
                ?: BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher, opts)
                ?: return null
            val side = minOf(raw.width, raw.height).coerceAtLeast(64)
            val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            val clipPath = android.graphics.Path().apply {
                addRoundRect(
                    android.graphics.RectF(0f, 0f, side.toFloat(), side.toFloat()),
                    side * 0.22f,
                    side * 0.22f,
                    android.graphics.Path.Direction.CW
                )
            }
            c.save()
            c.clipPath(clipPath)
            // Tightly crop adaptive safe-zone margin (10% inset) so the vibrant S-filmstrip icon fills the badge cleanly
            val inset = (side * 0.10f).toInt()
            val srcRect = android.graphics.Rect(inset, inset, raw.width - inset, raw.height - inset)
            val dstRect = android.graphics.Rect(0, 0, side, side)
            c.drawBitmap(raw, srcRect, dstRect, p)
            c.restore()
            if (raw !== out && !raw.isRecycled) raw.recycle()
            out
        } catch (_: Exception) {
            try {
                BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
            } catch (_: Exception) {
                null
            }
        }
    }

    /**
     * Pure-Kotlin 5-second rolling carpet ("kaleen") reveal curve for SaMuDub text-only watermark.
     * Cycle (5000ms): 0..3750ms open (1.0) -> 3750..4300ms wrap-close (1->0) -> 4300..4450ms tucked (0.0) -> 4450..5000ms unroll-open (0->1).
     */
    fun evaluateWatermarkRollReveal(timeMs: Long): Float {
        val phase = ((timeMs % 5000L) + 5000L) % 5000L
        fun easeInOutCubic(t: Float): Float {
            val c = t.coerceIn(0f, 1f)
            return if (c < 0.5f) 4f * c * c * c else 1f - ((-2f * c + 2f) * (-2f * c + 2f) * (-2f * c + 2f)) / 2f
        }
        return when {
            phase < 3750L -> 1f
            phase < 4300L -> 1f - easeInOutCubic((phase - 3750f) / 550f)
            phase < 4450L -> 0f
            else -> easeInOutCubic((phase - 4450f) / 550f)
        }
    }

    /**
     * Draws text-only SaMuDub watermark with 5-second rolling-carpet ("kaleen") wrap/open loop onto export Canvas.
     * No app icon; zero impact on video frames.
     */
    fun drawSaMuDubWatermark(
        canvas: Canvas,
        state: EditSnapshot,
        logoBitmap: Bitmap? = null,
        stageWidth: Float,
        stageHeight: Float,
        globalTimeMs: Long = 0L
    ) {
        if (!state.watermarkEnabled) return
        val reveal = evaluateWatermarkRollReveal(globalTimeMs)
        if (reveal <= 0.005f) return

        val minDim = minOf(stageWidth, stageHeight).coerceAtLeast(120f)
        val scale = state.watermarkScale.coerceIn(0.6f, 1.8f)
        val alphaFactor = state.watermarkOpacity.coerceIn(0.2f, 1.0f)

        val textSizePx = minDim * 0.036f * scale
        val padH = minDim * 0.020f * scale
        val padV = minDim * 0.011f * scale
        val margin = minDim * 0.024f

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.DITHER_FLAG).apply {
            color = applyAlphaToArgb(Color.WHITE, alphaFactor)
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(
                max(2f, textSizePx * 0.12f),
                max(1f, textSizePx * 0.05f),
                max(1f, textSizePx * 0.05f),
                applyAlphaToArgb(Color.argb(215, 0, 0, 0), alphaFactor)
            )
        }
        val textW = textPaint.measureText("SaMuDub")
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent

        val badgeW = textW + padH * 2f
        val badgeH = textH + padV * 2f

        val availW = (stageWidth - badgeW - margin * 2f).coerceAtLeast(0f)
        val availH = (stageHeight - badgeH - margin * 2f).coerceAtLeast(0f)
        val left = margin + state.watermarkX.coerceIn(0f, 1f) * availW
        val top = margin + state.watermarkY.coerceIn(0f, 1f) * availH

        val revealedW = (badgeW * reveal).coerceAtLeast(2f)
        val clipRight = left + revealedW

        canvas.save()
        canvas.clipRect(left, top - 4f, clipRight, top + badgeH + 4f)

        val bgRect = RectF(left, top, left + badgeW, top + badgeH)
        val corner = badgeH * 0.30f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = applyAlphaToArgb(Color.argb(78, 0, 0, 0), alphaFactor)
        }
        canvas.drawRoundRect(bgRect, corner, corner, bgPaint)

        val baseline = top + badgeH / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText("SaMuDub", left + padH, baseline, textPaint)

        if (reveal in 0.03f..0.97f) {
            val creaseW = max(2.5f, badgeH * 0.14f)
            val creasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = applyAlphaToArgb(Color.argb(175, 220, 245, 255), alphaFactor)
            }
            canvas.drawRoundRect(
                RectF(clipRight - creaseW, top + 1f, clipRight, top + badgeH - 1f),
                creaseW * 0.5f,
                creaseW * 0.5f,
                creasePaint
            )
        }
        canvas.restore()
    }
}
