package com.neurasamu.build.neura_dub.media

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Full InShot-style Parametric Mask Compositor:
 * Supports linear, split (mirror), rect (with corner radius), circle, heart, pill, teardrop, triangle, star
 * with smooth feathering, rotation, aspect stretch, and invert toggle.
 * Shared 1:1 between Live Preview and MP4 Export.
 */
object ParametricMaskRenderer {

    val SUPPORTED_SHAPES = setOf(
        "linear", "split", "rect", "circle", "heart", "pill", "teardrop", "triangle", "star"
    )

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
            val resolvedMask = UniversalKeyframeEngine.resolveMaskAt(mask, globalTimeMs)
            val effOpacity = resolvedMask.opacity.coerceIn(0f, 1f)
            if (effOpacity <= 0.01f) continue
            drawSingleMask(canvas, resolvedMask, w, h, effOpacity)
        }
    }

    /**
     * Build 26: Transparent alpha masking for PiP layers (cuts out masked-out regions via DST_OUT
     * so the main video cleanly shows through underneath, supporting all 9 shapes + feather + invert).
     */
    fun applyAlphaMaskLayers(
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
            val resolvedMask = UniversalKeyframeEngine.resolveMaskAt(mask, globalTimeMs)
            val effOpacity = resolvedMask.opacity.coerceIn(0f, 1f)
            if (effOpacity <= 0.01f) continue
            val cutLayerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            }
            val maskSave = canvas.saveLayer(0f, 0f, w, h, cutLayerPaint)
            try {
                drawSingleMask(canvas, resolvedMask.copy(bgColorHex = 0xFFFFFFFFL), w, h, effOpacity)
            } finally {
                canvas.restoreToCount(maskSave)
            }
        }
    }

    fun buildShapePath(shape: String, rw: Float, rh: Float, cornerRatio: Float): Path {
        val hw = rw * 0.5f
        val hh = rh * 0.5f
        val path = Path()
        when (shape) {
            "circle" -> {
                path.addOval(RectF(-hw, -hh, hw, hh), Path.Direction.CW)
            }
            "pill" -> {
                val r = min(hw, hh)
                path.addRoundRect(RectF(-hw, -hh, hw, hh), r, r, Path.Direction.CW)
            }
            "triangle" -> {
                path.moveTo(0f, -hh)
                path.lineTo(hw, hh)
                path.lineTo(-hw, hh)
                path.close()
            }
            "star" -> {
                val outerRx = hw
                val outerRy = hh
                val innerRx = hw * 0.42f
                val innerRy = hh * 0.42f
                for (i in 0 until 10) {
                    val angle = (-90.0 + i * 36.0) * PI / 180.0
                    val rx = if (i % 2 == 0) outerRx else innerRx
                    val ry = if (i % 2 == 0) outerRy else innerRy
                    val px = (cos(angle) * rx).toFloat()
                    val py = (sin(angle) * ry).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            "heart" -> {
                path.moveTo(0f, hh * 0.92f)
                path.cubicTo(-hw * 1.15f, hh * 0.25f, -hw * 1.05f, -hh * 0.78f, -hw * 0.42f, -hh * 0.88f)
                path.cubicTo(-hw * 0.14f, -hh * 0.94f, 0f, -hh * 0.62f, 0f, -hh * 0.46f)
                path.cubicTo(0f, -hh * 0.62f, hw * 0.14f, -hh * 0.94f, hw * 0.42f, -hh * 0.88f)
                path.cubicTo(hw * 1.05f, -hh * 0.78f, hw * 1.15f, hh * 0.25f, 0f, hh * 0.92f)
                path.close()
            }
            "teardrop" -> {
                path.moveTo(0f, -hh)
                path.cubicTo(hw * 0.55f, -hh * 0.22f, hw, hh * 0.12f, hw, hh * 0.40f)
                path.cubicTo(hw, hh * 0.82f, hw * 0.55f, hh, 0f, hh)
                path.cubicTo(-hw * 0.55f, hh, -hw, hh * 0.82f, -hw, hh * 0.40f)
                path.cubicTo(-hw, hh * 0.12f, -hw * 0.55f, -hh * 0.22f, 0f, -hh)
                path.close()
            }
            else -> {
                val c = min(rw, rh) * cornerRatio.coerceIn(0f, 0.5f)
                path.addRoundRect(RectF(-hw, -hh, hw, hh), c, c, Path.Direction.CW)
            }
        }
        return path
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
                val halfBand = (min(w, h) * 0.5f * mask.height.coerceIn(0.05f, 1.2f)).coerceAtLeast(6f)
                val fPx = (min(w, h) * 0.18f * feather).coerceAtLeast(2f)
                canvas.save()
                try {
                    canvas.translate(cx, cy)
                    canvas.rotate(mask.rotationDeg)
                    val cOpaque = Color.argb(alphaInt, br, bgG, bb)
                    val cClear = Color.argb(0, br, bgG, bb)
                    val span = (halfBand + fPx).coerceAtLeast(10f)
                    val innerStop = ((halfBand - fPx * 0.5f) / span).coerceIn(0f, 0.96f)
                    if (!mask.invert) {
                        paint.shader = LinearGradient(0f, 0f, 0f, span, intArrayOf(cClear, cClear, cOpaque), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                        canvas.drawRect(-diag, 0f, diag, diag, paint)
                        paint.shader = LinearGradient(0f, 0f, 0f, -span, intArrayOf(cClear, cClear, cOpaque), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                        canvas.drawRect(-diag, -diag, diag, 0f, paint)
                    } else {
                        paint.shader = LinearGradient(0f, 0f, 0f, span, intArrayOf(cOpaque, cOpaque, cClear), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                        canvas.drawRect(-diag, 0f, diag, diag, paint)
                        paint.shader = LinearGradient(0f, 0f, 0f, -span, intArrayOf(cOpaque, cOpaque, cClear), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                        canvas.drawRect(-diag, -diag, diag, 0f, paint)
                    }
                } finally {
                    canvas.restore()
                }
            }

            "circle" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val radX = (w * 0.5f * mask.width.coerceIn(0.05f, 1.8f)).coerceAtLeast(12f)
                val radY = (h * 0.5f * mask.height.coerceIn(0.05f, 1.8f)).coerceAtLeast(12f)
                val baseR = min(radX, radY)
                val sx = (radX / baseR).coerceIn(0.2f, 5f)
                val sy = (radY / baseR).coerceIn(0.2f, 5f)
                val outerR = (baseR * (1f + feather * 0.70f)).coerceAtLeast(baseR + 2f)
                val innerStop = (baseR * (1f - feather * 0.45f) / outerR).coerceIn(0f, 0.98f)
                val cOpaque = Color.argb(alphaInt, br, bgG, bb)
                val cClear = Color.argb(0, br, bgG, bb)
                canvas.save()
                try {
                    canvas.translate(cx, cy)
                    if (mask.rotationDeg != 0f) canvas.rotate(mask.rotationDeg)
                    canvas.scale(sx, sy)
                    paint.shader = if (!mask.invert) {
                        RadialGradient(0f, 0f, outerR, intArrayOf(cClear, cClear, cOpaque), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                    } else {
                        RadialGradient(0f, 0f, outerR, intArrayOf(cOpaque, cOpaque, cClear), floatArrayOf(0f, innerStop, 1f), Shader.TileMode.CLAMP)
                    }
                    canvas.drawRect(-diag * 2f, -diag * 2f, diag * 2f, diag * 2f, paint)
                } finally {
                    canvas.restore()
                }
            }

            else -> {
                // rect, heart, pill, teardrop, triangle, star
                val rw = (w * mask.width.coerceIn(0.06f, 1.8f)).coerceAtLeast(18f)
                val rh = (h * mask.height.coerceIn(0.06f, 1.8f)).coerceAtLeast(18f)
                val blurPx = (min(w, h) * 0.10f * feather)
                val path = buildShapePath(mask.shape, rw, rh, mask.cornerRadius)

                val layerCount = canvas.saveLayer(0f, 0f, w, h, null)
                try {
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
                        canvas.drawPath(path, cutPaint)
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
                        canvas.drawPath(path, fillPaint)
                        canvas.restore()
                    }
                } finally {
                    canvas.restoreToCount(layerCount)
                }
            }
        }
    }
}
