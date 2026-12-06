package com.neurasamu.build.neura_dub.media

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Parametric Mask Compositor supporting circle, rect, linear, and split masks
 * with smooth feathering, rotation, and invert toggle.
 * Shared 1:1 between Live Preview Canvas and MP4 Export Canvas.
 */
object ParametricMaskRenderer {

    val SUPPORTED_SHAPES = setOf("circle", "rect", "linear", "split")

    fun drawMaskLayers(
        canvas: Canvas,
        plan: CompiledEffectsPlan?,
        globalTimeMs: Long,
        w: Float,
        h: Float
    ) {
        if (plan == null || plan.maskLayers.isEmpty() || w <= 2f || h <= 2f) return

        for (mask in plan.maskLayers) {
            val endMs = mask.startMs + mask.durationMs
            if (globalTimeMs !in mask.startMs..endMs) continue
            val effOpacity = mask.opacity.coerceIn(0f, 1f)
            if (effOpacity <= 0.01f) continue

            drawSingleMask(canvas, mask, w, h, effOpacity)
        }
    }

    private fun drawSingleMask(
        canvas: Canvas,
        mask: EffectsMaskLayer,
        w: Float,
        h: Float,
        opacity: Float
    ) {
        val bg = mask.bgColorHex.toInt()
        val br = Color.red(bg)
        val bgG = Color.green(bg)
        val bb = Color.blue(bg)
        val alphaInt = (255f * opacity).roundToInt().coerceIn(0, 255)
        val feather = mask.feather.coerceIn(0f, 1f)
        val cx = mask.x.coerceIn(0f, 1f) * w
        val cy = mask.y.coerceIn(0f, 1f) * h
        val diag = hypot(w.toDouble(), h.toDouble()).toFloat()

        when (mask.shape) {
            "linear" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val fPx = (diag * 0.28f * feather).coerceAtLeast(2f)
                canvas.save()
                try {
                    canvas.translate(cx, cy)
                    canvas.rotate(mask.rotationDeg)
                    val cOpaque = Color.argb(alphaInt, br, bgG, bb)
                    val cClear = Color.argb(0, br, bgG, bb)
                    paint.shader = if (!mask.invert) {
                        LinearGradient(0f, -fPx, 0f, fPx, cClear, cOpaque, Shader.TileMode.CLAMP)
                    } else {
                        LinearGradient(0f, -fPx, 0f, fPx, cOpaque, cClear, Shader.TileMode.CLAMP)
                    }
                    canvas.drawRect(-diag, -diag, diag, diag, paint)
                } finally {
                    canvas.restore()
                }
            }

            "split" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val halfBand = (min(w, h) * 0.5f * mask.height.coerceIn(0.05f, 1.0f)).coerceAtLeast(6f)
                val fPx = (min(w, h) * 0.16f * feather).coerceAtLeast(2f)
                canvas.save()
                try {
                    canvas.translate(cx, cy)
                    canvas.rotate(mask.rotationDeg)
                    val cOpaque = Color.argb(alphaInt, br, bgG, bb)
                    val cClear = Color.argb(0, br, bgG, bb)
                    val span = (halfBand + fPx).coerceAtLeast(10f)
                    val innerStop = ((halfBand - fPx * 0.5f) / span).coerceIn(0f, 0.96f)

                    if (!mask.invert) {
                        // Video visible inside center strip; top & bottom masked
                        paint.shader = LinearGradient(
                            0f, 0f, 0f, span,
                            intArrayOf(cClear, cClear, cOpaque),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRect(-diag, 0f, diag, diag, paint)
                        paint.shader = LinearGradient(
                            0f, 0f, 0f, -span,
                            intArrayOf(cClear, cClear, cOpaque),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRect(-diag, -diag, diag, 0f, paint)
                    } else {
                        // Center strip masked; top & bottom visible
                        paint.shader = LinearGradient(
                            0f, 0f, 0f, span,
                            intArrayOf(cOpaque, cOpaque, cClear),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRect(-diag, 0f, diag, diag, paint)
                        paint.shader = LinearGradient(
                            0f, 0f, 0f, -span,
                            intArrayOf(cOpaque, cOpaque, cClear),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawRect(-diag, -diag, diag, 0f, paint)
                    }
                } finally {
                    canvas.restore()
                }
            }

            "circle" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val radX = (w * 0.5f * mask.width.coerceIn(0.05f, 1.5f)).coerceAtLeast(12f)
                val radY = (h * 0.5f * mask.height.coerceIn(0.05f, 1.5f)).coerceAtLeast(12f)
                val baseR = min(radX, radY)
                val sx = (radX / baseR).coerceIn(0.25f, 4f)
                val sy = (radY / baseR).coerceIn(0.25f, 4f)
                val outerR = (baseR * (1f + feather * 0.65f)).coerceAtLeast(baseR + 2f)
                val innerStop = (baseR * (1f - feather * 0.45f) / outerR).coerceIn(0f, 0.98f)
                val cOpaque = Color.argb(alphaInt, br, bgG, bb)
                val cClear = Color.argb(0, br, bgG, bb)

                canvas.save()
                try {
                    canvas.translate(cx, cy)
                    if (mask.rotationDeg != 0f) canvas.rotate(mask.rotationDeg)
                    canvas.scale(sx, sy)
                    paint.shader = if (!mask.invert) {
                        RadialGradient(
                            0f, 0f, outerR,
                            intArrayOf(cClear, cClear, cOpaque),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        RadialGradient(
                            0f, 0f, outerR,
                            intArrayOf(cOpaque, cOpaque, cClear),
                            floatArrayOf(0f, innerStop, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(-diag * 2f, -diag * 2f, diag * 2f, diag * 2f, paint)
                } finally {
                    canvas.restore()
                }
            }

            else -> {
                // "rect": offscreen layer with feathered rounded rectangle cutout or fill
                val rw = (w * mask.width.coerceIn(0.05f, 1.4f)).coerceAtLeast(16f)
                val rh = (h * mask.height.coerceIn(0.05f, 1.4f)).coerceAtLeast(16f)
                val corner = (min(rw, rh) * mask.cornerRadius.coerceIn(0f, 0.5f))
                val blurPx = (min(w, h) * 0.08f * feather)

                val layerCount = canvas.saveLayer(0f, 0f, w, h, null)
                try {
                    val rect = RectF(-rw * 0.5f, -rh * 0.5f, rw * 0.5f, rh * 0.5f)
                    if (!mask.invert) {
                        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(alphaInt, br, bgG, bb)
                        }
                        canvas.drawRect(0f, 0f, w, h, bgPaint)

                        val cutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.BLACK
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                            if (blurPx >= 1.5f) {
                                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            }
                        }
                        canvas.save()
                        canvas.translate(cx, cy)
                        if (mask.rotationDeg != 0f) canvas.rotate(mask.rotationDeg)
                        canvas.drawRoundRect(rect, corner, corner, cutPaint)
                        canvas.restore()
                    } else {
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(alphaInt, br, bgG, bb)
                            if (blurPx >= 1.5f) {
                                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                            }
                        }
                        canvas.save()
                        canvas.translate(cx, cy)
                        if (mask.rotationDeg != 0f) canvas.rotate(mask.rotationDeg)
                        canvas.drawRoundRect(rect, corner, corner, fillPaint)
                        canvas.restore()
                    }
                } finally {
                    canvas.restoreToCount(layerCount)
                }
            }
        }
    }
}
