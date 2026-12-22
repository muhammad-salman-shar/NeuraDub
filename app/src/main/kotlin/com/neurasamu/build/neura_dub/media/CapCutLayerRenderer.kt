package com.neurasamu.build.neura_dub.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsCollageCardItem
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem
import com.neurasamu.build.neura_dub.model.EffectsMotionGraphicItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared 1:1 Canvas compositor for CapCut-style multi-photo collage PIP cards,
 * AI subject cutout silhouette->reveal animations, and procedural motion graphics.
 * Used identically by both EffectsStageOverlay (Live) and StudioExportEngine (MP4 Export).
 */
object CapCutLayerRenderer {

    fun drawCollagesOnly(
        canvas: Canvas,
        plan: CompiledEffectsPlan?,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        if (plan == null || plan.collageLayers.isEmpty()) return
        for (card in plan.collageLayers) {
            drawCollageCard(canvas, card, timeMs, w, h)
        }
    }

    fun drawCutoutsOnly(
        canvas: Canvas,
        plan: CompiledEffectsPlan?,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        if (plan == null || plan.cutoutReveals.isEmpty()) return
        for (cutout in plan.cutoutReveals) {
            if (cutout.revealStyle == "clean_person" || cutout.revealStyle == "clean_background") continue
            drawCutoutReveal(canvas, cutout, timeMs, w, h)
        }
    }

    fun drawCollageAndCutouts(
        canvas: Canvas,
        plan: CompiledEffectsPlan?,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        drawCollagesOnly(canvas, plan, timeMs, w, h)
        drawCutoutsOnly(canvas, plan, timeMs, w, h)
    }

    fun drawMotionGraphics(
        canvas: Canvas,
        plan: CompiledEffectsPlan?,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        if (plan == null || plan.motionGraphics.isEmpty()) return
        for (mg in plan.motionGraphics) {
            val endMs = mg.startMs + mg.durationMs
            if (timeMs !in mg.startMs..endMs) continue
            val u = ((timeMs - mg.startMs).toFloat() / mg.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            when (mg.type) {
                "dashed_ring" -> drawDashedRing(canvas, mg, u, w, h)
                "light_ribbon" -> drawLightRibbon(canvas, mg, u, w, h)
                "shockwave_ring" -> drawShockwaveRing(canvas, mg, u, w, h)
                "viewfinder_frame" -> drawViewfinderFrame(canvas, mg, u, w, h)
                "glow_rays" -> drawGlowRays(canvas, mg, u, w, h)
            }
        }
    }

    private fun drawCollageCard(
        canvas: Canvas,
        card: EffectsCollageCardItem,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        val endMs = card.startMs + card.durationMs
        if (timeMs !in card.startMs..endMs) return

        val bmp = SubjectCutoutEngine.loadCachedBitmap(card.cachedImagePath) ?: return
        val inDur = minOf(380L, card.durationMs / 3L).coerceAtLeast(100L)
        val outDur = minOf(300L, card.durationMs / 4L).coerceAtLeast(80L)
        val inU = ((timeMs - card.startMs).toFloat() / inDur.toFloat()).coerceIn(0f, 1f)
        val outU = ((endMs - timeMs).toFloat() / outDur.toFloat()).coerceIn(0f, 1f)
        val easedIn = EffectsMotionEngine.ease(inU, "ease_out")

        var alpha = (easedIn * outU).coerceIn(0f, 1f)
        var animScale = 1f
        var offsetX = 0f
        var offsetY = 0f

        when (card.animIn) {
            "pop" -> animScale = 0.65f + 0.35f * EffectsMotionEngine.ease(inU, "bounce")
            "slide_left" -> offsetX = (1f - easedIn) * w * 0.32f
            "slide_right" -> offsetX = -(1f - easedIn) * w * 0.32f
            "slide_up" -> offsetY = (1f - easedIn) * h * 0.28f
            else -> {
                // blur_in / focus pull card arrival
                animScale = 1.18f - 0.18f * easedIn
            }
        }

        val cx = card.x * w + offsetX
        val cy = card.y * h + offsetY
        val cardW = card.widthFrac * w * animScale
        val cardH = card.heightFrac * h * animScale
        val rect = RectF(-cardW / 2f, -cardH / 2f, cardW / 2f, cardH / 2f)
        val corner = (card.cornerRadiusDp * (w / 360f)).coerceIn(0f, 48f)

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(card.rotationDeg)

        if (card.shadowEnabled) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((120 * alpha).roundToInt().coerceIn(0, 160), 0, 0, 0)
            }
            val shRect = RectF(rect.left + 6f, rect.top + 10f, rect.right + 6f, rect.bottom + 10f)
            canvas.drawRoundRect(shRect, corner, corner, shadowPaint)
        }

        val clipPath = Path().apply { addRoundRect(rect, corner, corner, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        // Center-crop source bitmap inside card rect
        val srcRect = computeCenterCropRect(bmp.width, bmp.height, cardW / cardH.coerceAtLeast(1f))
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
        }
        canvas.drawBitmap(bmp, srcRect, rect, imgPaint)

        // Soft focus-pull shimmer during blur_in entry
        if (card.animIn == "blur_in" && inU < 0.85f) {
            val blurPulse = (1f - inU / 0.85f) * 0.35f
            val hazePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb((180 * blurPulse).roundToInt().coerceIn(0, 140), 255, 255, 255)
            }
            canvas.drawRect(rect, hazePaint)
        }
        canvas.restore()

        val borderAlpha = ((card.borderColorHex ushr 24) and 0xFFL).toInt()
        if (borderAlpha > 4) {
            val bc = card.borderColorHex.toInt()
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (w * 0.004f).coerceAtLeast(1.5f)
                color = Color.argb(
                    (borderAlpha * alpha).roundToInt().coerceIn(0, 255),
                    Color.red(bc),
                    Color.green(bc),
                    Color.blue(bc)
                )
            }
            canvas.drawRoundRect(rect, corner, corner, borderPaint)
        }

        canvas.restore()
    }

    private fun drawCutoutReveal(
        canvas: Canvas,
        cutout: EffectsCutoutRevealItem,
        timeMs: Long,
        w: Float,
        h: Float
    ) {
        val endMs = cutout.startMs + cutout.durationMs
        if (timeMs !in cutout.startMs..endMs) return

        // Clean Person / Background cutout mode: zero black silhouette, zero forced zoom animation, frame-by-frame video support
        if (cutout.revealStyle == "clean_person" || cutout.revealStyle == "clean_background") {
            val frameBmp = SubjectCutoutEngine.loadCutoutFrameAt(cutout.cachedCutoutPath, timeMs - cutout.startMs) ?: return
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.BLACK
            }
            canvas.drawRect(0f, 0f, w, h, bgPaint)
            val fitScale = min(w / frameBmp.width.coerceAtLeast(1).toFloat(), h / frameBmp.height.coerceAtLeast(1).toFloat())
            val drawW = frameBmp.width * fitScale
            val drawH = frameBmp.height * fitScale
            val left = (w - drawW) / 2f
            val top = (h - drawH) / 2f
            val cleanPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(frameBmp, null, RectF(left, top, left + drawW, top + drawH), cleanPaint)
            return
        }

        val bmp = SubjectCutoutEngine.loadCutoutFrameAt(cutout.cachedCutoutPath, timeMs - cutout.startMs) ?: return
        val elapsed = timeMs - cutout.startMs
        val totalU = (elapsed.toFloat() / cutout.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val outU = ((endMs - timeMs).toFloat() / minOf(260L, cutout.durationMs / 4L).coerceAtLeast(60L).toFloat()).coerceIn(0f, 1f)
        val inU = (elapsed.toFloat() / 220f).coerceIn(0f, 1f)

        fun evalCutoutEase(u: Float): Float {
            val t = u.coerceIn(0f, 1f)
            if (cutout.cubicBezier.size == 4) {
                val x1 = cutout.cubicBezier[0].coerceIn(0f, 1f)
                val y1 = cutout.cubicBezier[1]
                val x2 = cutout.cubicBezier[2].coerceIn(0f, 1f)
                val y2 = cutout.cubicBezier[3]
                // Newton-Raphson / binary solve for cubic bezier x(s) = t
                var lo = 0f
                var hi = 1f
                var s = t
                for (iter in 0 until 8) {
                    val omt = 1f - s
                    val bx = 3f * omt * omt * s * x1 + 3f * omt * s * s * x2 + s * s * s
                    if (bx < t) lo = s else hi = s
                    s = (lo + hi) * 0.5f
                }
                val omt = 1f - s
                return (3f * omt * omt * s * y1 + 3f * omt * s * s * y2 + s * s * s).coerceIn(-0.4f, 1.4f)
            }
            return EffectsMotionEngine.ease(t, cutout.easing)
        }

        val easedU = evalCutoutEase(totalU)
        val scale = cutout.startScale + (cutout.endScale - cutout.startScale) * easedU
        val fitScale = min(w / bmp.width.coerceAtLeast(1).toFloat(), h / bmp.height.coerceAtLeast(1).toFloat())
        val drawW = bmp.width * fitScale * scale
        val drawH = bmp.height * fitScale * scale
        val curOffX = if (cutout.hasEndOffset) {
            cutout.offsetX + (cutout.endOffsetX - cutout.offsetX) * easedU
        } else {
            cutout.offsetX
        }
        val curOffY = if (cutout.hasEndOffset) {
            cutout.offsetY + (cutout.endOffsetY - cutout.offsetY) * easedU
        } else {
            cutout.offsetY
        }
        val curRot = cutout.startRotationDeg + (cutout.endRotationDeg - cutout.startRotationDeg) * easedU
        val curOp = (cutout.startOpacity + (cutout.endOpacity - cutout.startOpacity) * easedU).coerceIn(0f, 1f)
        val cx = w * (0.5f + curOffX)
        val cy = h * (0.5f + curOffY)

        val silDur = cutout.silhouetteDurationMs.coerceIn(0L, cutout.durationMs)
        val revealTransMs = 260L
        val revealProgress = if (silDur <= 0L) {
            1f
        } else {
            ((elapsed - silDur).toFloat() / revealTransMs.toFloat()).coerceIn(0f, 1f)
        }

        // Horizontal stretch burst right at the silhouette -> real cutout reveal moment
        var stretchX = 1f
        if (cutout.revealStyle == "stretch_blur" && revealProgress in 0.01f..0.99f) {
            stretchX = 1f + sin(revealProgress * PI).toFloat() * 0.42f
        }

        val alpha = (inU * outU * curOp).coerceIn(0f, 1f)
        val dstRect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)

        canvas.save()
        canvas.translate(cx, cy)
        if (kotlin.math.abs(curRot) > 0.05f) {
            canvas.rotate(curRot)
        }
        canvas.scale(stretchX, 1f)

        // Optional Per-Cutout Drop Shadow (gives 3D floating depth above background)
        if (cutout.dropShadowAlpha > 0.01f) {
            val shOffY = h * cutout.dropShadowOffsetY
            val shOffX = w * 0.012f
            val shPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.alpha = (220 * cutout.dropShadowAlpha * alpha).roundToInt().coerceIn(0, 210)
                colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
            }
            val shRect = RectF(dstRect.left + shOffX, dstRect.top + shOffY, dstRect.right + shOffX, dstRect.bottom + shOffY)
            canvas.drawBitmap(bmp, null, shRect, shPaint)
        }

        // Optional Velocity-Based Cutout Motion Blur Trail when gliding from (from_x/y) -> (to_x/y)
        if (cutout.motionBlurStrength > 0.02f && cutout.hasEndOffset && revealProgress > 0.05f) {
            val prevU = evalCutoutEase((totalU - 0.035f).coerceIn(0f, 1f))
            val dxPx = (curOffX - (cutout.offsetX + (cutout.endOffsetX - cutout.offsetX) * prevU)) * w
            val dyPx = (curOffY - (cutout.offsetY + (cutout.endOffsetY - cutout.offsetY) * prevU)) * h
            val speedMag = kotlin.math.hypot(dxPx.toDouble(), dyPx.toDouble()).toFloat()
            if (speedMag > 2.5f) {
                val blurFactor = cutout.motionBlurStrength.coerceIn(0f, 1f)
                for (step in 1..3) {
                    val frac = step * 0.42f * blurFactor
                    val ghostRect = RectF(
                        dstRect.left - dxPx * frac,
                        dstRect.top - dyPx * frac,
                        dstRect.right - dxPx * frac,
                        dstRect.bottom - dyPx * frac
                    )
                    val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        this.alpha = (255 * alpha * revealProgress * (0.28f / step) * blurFactor).roundToInt().coerceIn(0, 120)
                    }
                    canvas.drawBitmap(bmp, null, ghostRect, ghostPaint)
                }
            }
        }

        // Optional neon/soft halo glow behind subject cutout
        val glowAlpha = ((cutout.glowColorHex ushr 24) and 0xFFL).toInt()
        if (glowAlpha > 8) {
            val gc = cutout.glowColorHex.toInt()
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.alpha = (glowAlpha * alpha * 0.65f).roundToInt().coerceIn(0, 220)
                colorFilter = PorterDuffColorFilter(gc, PorterDuff.Mode.SRC_IN)
            }
            val gRect = RectF(dstRect.left - 8f, dstRect.top - 8f, dstRect.right + 8f, dstRect.bottom + 8f)
            canvas.drawBitmap(bmp, null, gRect, glowPaint)
        }

        // Phase 1: Solid Silhouette (e.g. iconic black CapCut silhouette before beat drop)
        if (revealProgress < 0.99f) {
            val silColor = cutout.silhouetteColorHex.toInt()
            val silPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.alpha = (255 * alpha * (1f - revealProgress * 0.85f)).roundToInt().coerceIn(0, 255)
                colorFilter = PorterDuffColorFilter(silColor, PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(bmp, null, dstRect, silPaint)
        }

        // Phase 2: Crisp Real Subject Reveal
        if (revealProgress > 0.01f) {
            val realPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.alpha = (255 * alpha * revealProgress).roundToInt().coerceIn(0, 255)
            }
            canvas.drawBitmap(bmp, null, dstRect, realPaint)
        }

        canvas.restore()
    }

    private fun drawDashedRing(
        canvas: Canvas,
        mg: EffectsMotionGraphicItem,
        u: Float,
        w: Float,
        h: Float
    ) {
        val env = sin(u * PI).toFloat().coerceIn(0f, 1f)
        val cx = mg.x * w
        val cy = mg.y * h
        val baseR = min(w, h) * mg.sizeFrac * 0.5f
        val radius = baseR * (0.55f + 0.65f * EffectsMotionEngine.ease(u, "ease_out"))
        val c = mg.colorHex.toInt()
        val alpha = (240 * mg.intensity * env).roundToInt().coerceIn(0, 255)

        val dashLen = (radius * 0.14f).coerceAtLeast(8f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (w * 0.006f).coerceAtLeast(2.4f)
            color = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
            pathEffect = DashPathEffect(floatArrayOf(dashLen, dashLen * 0.72f), u * 120f)
        }
        canvas.save()
        canvas.rotate(u * 42f, cx, cy)
        canvas.drawCircle(cx, cy, radius, paint)

        // Subtle inner secondary ring
        paint.strokeWidth *= 0.55f
        paint.alpha = (alpha * 0.5f).roundToInt()
        canvas.drawCircle(cx, cy, radius * 0.76f, paint)
        canvas.restore()
    }

    private fun drawLightRibbon(
        canvas: Canvas,
        mg: EffectsMotionGraphicItem,
        u: Float,
        w: Float,
        h: Float
    ) {
        val env = sin(u * PI).toFloat().coerceIn(0f, 1f)
        val c = mg.colorHex.toInt()
        val alpha = (235 * mg.intensity * env).roundToInt().coerceIn(0, 255)

        val sweepY = h * (0.18f + 0.64f * u)
        val curveAmp = h * 0.14f * mg.sizeFrac
        val path = Path().apply {
            moveTo(-w * 0.1f, sweepY + curveAmp)
            cubicTo(
                w * 0.28f, sweepY - curveAmp,
                w * 0.72f, sweepY + curveAmp * 1.15f,
                w * 1.1f, sweepY - curveAmp * 0.6f
            )
        }

        // Outer soft glow ribbon
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (w * 0.048f).coerceAtLeast(16f)
            color = Color.argb((alpha * 0.34f).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))
        }
        canvas.drawPath(path, glowPaint)

        // Crisp glowing core ribbon
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (w * 0.012f).coerceAtLeast(4f)
            color = Color.argb(alpha, 255, 255, 255)
        }
        canvas.drawPath(path, corePaint)
    }

    private fun drawShockwaveRing(
        canvas: Canvas,
        mg: EffectsMotionGraphicItem,
        u: Float,
        w: Float,
        h: Float
    ) {
        val cx = mg.x * w
        val cy = mg.y * h
        val maxR = min(w, h) * mg.sizeFrac * 0.85f
        val r = maxR * EffectsMotionEngine.ease(u, "ease_out")
        val c = mg.colorHex.toInt()
        val alpha = (225 * mg.intensity * (1f - u).pow(1.4f)).roundToInt().coerceIn(0, 255)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ((w * 0.014f) * (1f - u * 0.65f)).coerceAtLeast(2f)
            color = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
        }
        canvas.drawCircle(cx, cy, r, paint)
    }

    private fun drawViewfinderFrame(
        canvas: Canvas,
        mg: EffectsMotionGraphicItem,
        u: Float,
        w: Float,
        h: Float
    ) {
        val env = minOf(u * 4f, (1f - u) * 4f, 1f).coerceIn(0f, 1f)
        val c = mg.colorHex.toInt()
        val alpha = (210 * mg.intensity * env).roundToInt().coerceIn(0, 255)
        val pad = min(w, h) * 0.07f
        val arm = min(w, h) * 0.085f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (w * 0.005f).coerceAtLeast(2f)
            color = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
        }

        // 4 corner brackets
        canvas.drawLine(pad, pad, pad + arm, pad, paint)
        canvas.drawLine(pad, pad, pad, pad + arm, paint)
        canvas.drawLine(w - pad, pad, w - pad - arm, pad, paint)
        canvas.drawLine(w - pad, pad, w - pad, pad + arm, paint)
        canvas.drawLine(pad, h - pad, pad + arm, h - pad, paint)
        canvas.drawLine(pad, h - pad, pad, h - pad - arm, paint)
        canvas.drawLine(w - pad, h - pad, w - pad - arm, h - pad, paint)
        canvas.drawLine(w - pad, h - pad, w - pad, h - pad - arm, paint)

        // Center crosshair
        val cx = w * 0.5f
        val cy = h * 0.5f
        val ch = arm * 0.25f
        canvas.drawLine(cx - ch, cy, cx + ch, cy, paint)
        canvas.drawLine(cx, cy - ch, cx, cy + ch, paint)
    }

    private fun drawGlowRays(
        canvas: Canvas,
        mg: EffectsMotionGraphicItem,
        u: Float,
        w: Float,
        h: Float
    ) {
        val env = sin(u * PI).toFloat().coerceIn(0f, 1f)
        val c = mg.colorHex.toInt()
        val alpha = (115 * mg.intensity * env).roundToInt().coerceIn(0, 160)
        val grad = LinearGradient(
            0f, 0f, w * 0.7f, h * 0.7f,
            intArrayOf(
                Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c)),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = grad
        }
        canvas.save()
        canvas.rotate(-12f + u * 8f, w * 0.2f, 0f)
        canvas.drawRect(-w * 0.2f, -h * 0.2f, w * 1.2f, h * 1.2f, paint)
        canvas.restore()
    }

    private fun computeCenterCropRect(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        return if (srcAspect > targetAspect) {
            val cropW = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / targetAspect.coerceAtLeast(0.1f)).roundToInt().coerceIn(1, srcH)
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }
    }
}
