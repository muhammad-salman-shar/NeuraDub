package com.neurasamu.build.neura_dub.media

import android.graphics.BlendMode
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
import android.os.Build
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Multi-Track Procedural Overlay Renderer with true Blend Modes (Screen, Add, Overlay, Multiply, Difference).
 * Runs identically in live preview Canvas and MP4 export Canvas with zero per-frame bitmap allocations.
 */
object ProceduralOverlayRenderer {

    val SUPPORTED_OVERLAY_TYPES = setOf(
        "smoke", "film_burn", "anime_speedlines", "paper_tear",
        "flash_flare", "red_eye_flare", "light_leak_gold", "light_leak_crimson",
        "bokeh_orbs", "vignette_pulse", "solid_color", "gradient_wash", "corner_flash_box"
    )

    val SUPPORTED_BLEND_MODES = setOf(
        "normal", "screen", "add", "overlay", "multiply", "difference"
    )

    fun drawOverlayLayers(
        canvas: Canvas,
        plan: CompiledEffectsPlan,
        globalTimeMs: Long,
        w: Float,
        h: Float
    ) {
        if (plan.overlayLayers.isEmpty() || w <= 2f || h <= 2f) return

        val beatPulse = computeBeatPulse(plan.detectedBeatMs, globalTimeMs)

        for (layer in plan.overlayLayers) {
            val endMs = layer.startMs + layer.durationMs
            if (globalTimeMs !in layer.startMs..endMs) continue
            val elapsed = (globalTimeMs - layer.startMs).coerceAtLeast(0L)
            val remaining = (endMs - globalTimeMs).coerceAtLeast(0L)
            val dur = layer.durationMs.coerceAtLeast(1L).toFloat()
            val u = (elapsed / dur).coerceIn(0f, 1f)

            val fadeIn = if (layer.fadeInMs > 0L) (elapsed.toFloat() / layer.fadeInMs.toFloat()).coerceIn(0f, 1f) else 1f
            val fadeOut = if (layer.fadeOutMs > 0L) (remaining.toFloat() / layer.fadeOutMs.toFloat()).coerceIn(0f, 1f) else 1f
            val beatBoost = if (layer.syncToBeats) (0.55f + 0.65f * beatPulse) else 1.0f
            val effAlpha = (layer.opacity * fadeIn * fadeOut * beatBoost).coerceIn(0f, 1f)
            if (effAlpha <= 0.01f) continue

            val t = (globalTimeMs / 1000f) * layer.speed.coerceIn(0.1f, 4.0f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            applyBlendMode(paint, layer.blendMode)

            canvas.save()
            try {
                val cx = layer.x.coerceIn(-0.5f, 1.5f) * w
                val cy = layer.y.coerceIn(-0.5f, 1.5f) * h
                if (layer.rotationDeg != 0f || layer.scale != 1.0f) {
                    canvas.translate(cx, cy)
                    if (layer.rotationDeg != 0f) canvas.rotate(layer.rotationDeg)
                    val s = layer.scale.coerceIn(0.2f, 4.0f)
                    if (s != 1.0f) canvas.scale(s, s)
                    canvas.translate(-cx, -cy)
                }

                when (layer.type) {
                    "smoke" -> drawSmoke(canvas, paint, w, h, t, effAlpha, layer.colorHex)
                    "film_burn" -> drawFilmBurn(canvas, paint, w, h, u, t, effAlpha, layer.colorHex)
                    "anime_speedlines" -> drawAnimeSpeedlines(canvas, paint, w, h, cx, cy, t, effAlpha, layer.colorHex)
                    "paper_tear" -> drawPaperTear(canvas, paint, w, h, u, effAlpha, layer.colorHex)
                    "flash_flare" -> drawFlashFlare(canvas, paint, w, h, cx, cy, u, t, effAlpha, layer.colorHex)
                    "red_eye_flare" -> drawRedEyeFlare(canvas, paint, w, h, cx, cy, t, effAlpha, layer.colorHex)
                    "light_leak_gold" -> drawLightLeak(canvas, paint, w, h, u, t, effAlpha, 0xFFFFB74D, 0xFFFF5722)
                    "light_leak_crimson" -> drawLightLeak(canvas, paint, w, h, u, t, effAlpha, 0xFFFF1744, 0xFFB71C1C)
                    "bokeh_orbs" -> drawBokehOrbs(canvas, paint, w, h, t, effAlpha, layer.colorHex)
                    "vignette_pulse" -> drawVignettePulse(canvas, paint, w, h, t, effAlpha, layer.colorHex)
                    "solid_color" -> drawSolidColor(canvas, paint, w, h, effAlpha, layer.colorHex)
                    "gradient_wash" -> drawGradientWash(canvas, paint, w, h, t, effAlpha, layer.colorHex)
                    "corner_flash_box" -> drawCornerFlashBox(canvas, paint, w, h, cx, cy, layer, effAlpha)
                }
            } finally {
                canvas.restore()
            }
        }
    }

    private fun applyBlendMode(paint: Paint, mode: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (mode) {
                "screen" -> BlendMode.SCREEN
                "add" -> BlendMode.PLUS
                "overlay" -> BlendMode.OVERLAY
                "multiply" -> BlendMode.MULTIPLY
                "difference" -> BlendMode.DIFFERENCE
                else -> BlendMode.SRC_OVER
            }
        } else {
            val pd = when (mode) {
                "screen" -> PorterDuff.Mode.SCREEN
                "add" -> PorterDuff.Mode.ADD
                "overlay" -> PorterDuff.Mode.OVERLAY
                "multiply" -> PorterDuff.Mode.MULTIPLY
                "difference" -> PorterDuff.Mode.XOR
                else -> null
            }
            if (pd != null) paint.xfermode = PorterDuffXfermode(pd)
        }
    }

    private fun computeBeatPulse(beats: List<Long>, nowMs: Long): Float {
        if (beats.isEmpty()) return 0f
        var best = 0f
        for (b in beats) {
            val dt = nowMs - b
            if (dt in 0L..260L) {
                val p = exp(-(dt / 85.0)).toFloat()
                if (p > best) best = p
            }
        }
        return best.coerceIn(0f, 1f)
    }

    private fun rgb(colorHex: Long): Triple<Int, Int, Int> {
        val c = colorHex.toInt()
        return Triple(Color.red(c), Color.green(c), Color.blue(c))
    }

    private fun drawSmoke(canvas: Canvas, paint: Paint, w: Float, h: Float, t: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = rgb(colorHex)
        val count = 11
        for (i in 0 until count) {
            val seed = i * 71 + 17
            val bx = (((seed * 0.371f) + t * (0.045f + (i % 4) * 0.018f)) % 1.3f) - 0.15f
            val by = 0.85f - (((seed * 0.219f) + t * (0.065f + (i % 3) * 0.022f)) % 1.15f)
            val rad = min(w, h) * (0.24f + (i % 4) * 0.09f)
            val aCenter = (96f * alpha * (0.65f + 0.35f * sin(t * 1.4f + i))).roundToInt().coerceIn(8, 165)
            paint.shader = RadialGradient(
                bx * w, by * h, rad.coerceAtLeast(10f),
                intArrayOf(Color.argb(aCenter, r, g, b), Color.argb(aCenter / 3, r, g, b), Color.argb(0, r, g, b)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx * w, by * h, rad, paint)
        }
        paint.shader = null
    }

    private fun drawFilmBurn(canvas: Canvas, paint: Paint, w: Float, h: Float, u: Float, t: Float, alpha: Float, colorHex: Long) {
        val pulse = sin(u * PI.toFloat()).coerceIn(0f, 1f) * (0.75f + 0.25f * sin(t * 11f))
        val eff = (alpha * pulse).coerceIn(0f, 1f)
        if (eff <= 0.01f) return
        val (cr, cg, cb) = if (colorHex == 0xFFFFFFFFL) Triple(255, 118, 28) else rgb(colorHex)

        val blobs = arrayOf(
            Triple(0.15f + 0.35f * u, 0.22f, 0.62f),
            Triple(0.88f - 0.30f * u, 0.72f, 0.70f),
            Triple(0.50f + 0.22f * sin(t * 5f), 0.48f, 0.45f)
        )
        for ((fx, fy, fr) in blobs) {
            val rad = min(w, h) * fr
            val aCore = (210f * eff).roundToInt().coerceIn(0, 245)
            val aMid = (135f * eff).roundToInt().coerceIn(0, 200)
            paint.shader = RadialGradient(
                fx * w, fy * h, rad.coerceAtLeast(10f),
                intArrayOf(
                    Color.argb(aCore, 255, 244, 210),
                    Color.argb(aMid, cr, cg, cb),
                    Color.argb(0, cr, (cg / 3).coerceAtLeast(0), 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(fx * w, fy * h, rad, paint)
        }
        paint.shader = null
    }

    private fun drawAnimeSpeedlines(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        t: Float,
        alpha: Float,
        colorHex: Long
    ) {
        val (r, g, b) = rgb(colorHex)
        val diag = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat() * 0.78f
        val lineCount = 56
        val frameTick = (t * 18f).toInt()
        paint.style = Paint.Style.FILL
        val path = Path()
        for (i in 0 until lineCount) {
            val hash = ((i * 2654435761L + frameTick * 97L) and 0xFFFFL).toFloat() / 65535f
            val angle = (i.toFloat() / lineCount) * (2f * PI.toFloat()) + (hash - 0.5f) * 0.05f
            val innerR = diag * (0.34f + hash * 0.24f)
            val outerR = diag * 1.08f
            val spread = 0.008f + (i % 3) * 0.006f
            val a = (215f * alpha * (0.55f + 0.45f * hash)).roundToInt().coerceIn(20, 245)
            paint.color = Color.argb(a, r, g, b)

            path.reset()
            path.moveTo(cx + cos(angle) * innerR, cy + sin(angle) * innerR)
            path.lineTo(cx + cos(angle - spread) * outerR, cy + sin(angle - spread) * outerR)
            path.lineTo(cx + cos(angle + spread) * outerR, cy + sin(angle + spread) * outerR)
            path.close()
            canvas.drawPath(path, paint)
        }
    }

    private fun drawPaperTear(canvas: Canvas, paint: Paint, w: Float, h: Float, u: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = rgb(colorHex)
        val splitY = h * (0.12f + 0.76f * (1f - (1f - u) * (1f - u)))
        val bandH = h * 0.075f
        val path = Path()
        val steps = 28
        path.moveTo(0f, splitY - bandH * 0.5f)
        for (i in 0..steps) {
            val px = (i.toFloat() / steps) * w
            val jag = sin(i * 2.7f + 1.1f) * bandH * 0.28f + cos(i * 5.3f) * bandH * 0.14f
            path.lineTo(px, splitY - bandH * 0.35f + jag)
        }
        for (i in steps downTo 0) {
            val px = (i.toFloat() / steps) * w
            val jag = cos(i * 3.1f + 0.6f) * bandH * 0.30f + sin(i * 6.1f) * bandH * 0.12f
            path.lineTo(px, splitY + bandH * 0.35f + jag)
        }
        path.close()

        paint.style = Paint.Style.FILL
        paint.color = Color.argb((235f * alpha).roundToInt().coerceIn(0, 255), r, g, b)
        canvas.drawPath(path, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (w * 0.005f).coerceAtLeast(2f)
        paint.color = Color.argb((120f * alpha).roundToInt().coerceIn(0, 200), 25, 25, 30)
        canvas.drawPath(path, paint)
    }

    private fun drawFlashFlare(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        u: Float,
        t: Float,
        alpha: Float,
        colorHex: Long
    ) {
        val (r, g, b) = rgb(colorHex)
        val env = exp(-u * 3.6f)
        val eff = (alpha * env).coerceIn(0f, 1f)
        if (eff <= 0.01f) return
        val rad = min(w, h) * (0.48f + 0.32f * u)
        paint.shader = RadialGradient(
            cx, cy, rad.coerceAtLeast(10f),
            intArrayOf(
                Color.argb((250f * eff).roundToInt().coerceIn(0, 255), 255, 255, 255),
                Color.argb((165f * eff).roundToInt().coerceIn(0, 220), r, g, b),
                Color.argb(0, r, g, b)
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, rad, paint)

        // Anamorphic horizontal streak
        paint.shader = LinearGradient(
            0f, cy, w, cy,
            intArrayOf(Color.argb(0, r, g, b), Color.argb((220f * eff).roundToInt(), 255, 255, 255), Color.argb(0, r, g, b)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        val streakH = (h * 0.018f * (0.8f + 0.2f * sin(t * 16f))).coerceAtLeast(4f)
        canvas.drawRect(0f, cy - streakH, w, cy + streakH, paint)
        paint.shader = null
    }

    private fun drawRedEyeFlare(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        t: Float,
        alpha: Float,
        colorHex: Long
    ) {
        val (r, g, b) = if (colorHex == 0xFFFFFFFFL) Triple(255, 24, 48) else rgb(colorHex)
        val flicker = 0.82f + 0.18f * sin(t * 24f)
        val eff = (alpha * flicker).coerceIn(0f, 1f)
        val coreR = min(w, h) * 0.085f

        paint.shader = RadialGradient(
            cx, cy, (coreR * 2.2f).coerceAtLeast(8f),
            intArrayOf(
                Color.argb((255f * eff).roundToInt().coerceIn(0, 255), 255, 240, 240),
                Color.argb((220f * eff).roundToInt().coerceIn(0, 240), r, g, b),
                Color.argb(0, r, 0, 0)
            ),
            floatArrayOf(0f, 0.30f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreR * 2.2f, paint)

        // Razor-sharp 4-point anime star cross + wide horizontal beam
        paint.shader = null
        val beamW = w * 0.42f
        val beamH = (coreR * 0.22f).coerceAtLeast(2.5f)
        val beamPath = Path().apply {
            moveTo(cx - beamW, cy)
            lineTo(cx, cy - beamH)
            lineTo(cx + beamW, cy)
            lineTo(cx, cy + beamH)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((235f * eff).roundToInt().coerceIn(0, 255), r, g, b)
        canvas.drawPath(beamPath, paint)

        val vBeamH = h * 0.16f
        val vPath = Path().apply {
            moveTo(cx, cy - vBeamH)
            lineTo(cx + beamH * 0.8f, cy)
            lineTo(cx, cy + vBeamH)
            lineTo(cx - beamH * 0.8f, cy)
            close()
        }
        paint.color = Color.argb((210f * eff).roundToInt().coerceIn(0, 255), 255, 230, 230)
        canvas.drawPath(vPath, paint)
    }

    private fun drawLightLeak(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        u: Float,
        t: Float,
        alpha: Float,
        colorA: Long,
        colorB: Long
    ) {
        val (r1, g1, b1) = rgb(colorA)
        val (r2, g2, b2) = rgb(colorB)
        val drift = sin(t * 2.4f + u * PI.toFloat()) * 0.12f
        val x0 = (0.12f + drift) * w
        val y0 = (0.20f + 0.15f * cos(t * 1.8f)) * h
        val rad = min(w, h) * 0.85f
        paint.shader = RadialGradient(
            x0, y0, rad.coerceAtLeast(10f),
            intArrayOf(
                Color.argb((195f * alpha).roundToInt().coerceIn(0, 235), r1, g1, b1),
                Color.argb((115f * alpha).roundToInt().coerceIn(0, 180), r2, g2, b2),
                Color.argb(0, r2, g2, b2)
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun drawBokehOrbs(canvas: Canvas, paint: Paint, w: Float, h: Float, t: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = rgb(colorHex)
        for (i in 0 until 16) {
            val seed = i * 53 + 11
            val x = (((seed * 0.618f) + sin(t * 0.6f + i) * 0.04f) % 1f + 1f) % 1f * w
            val y = (((seed * 0.317f) - t * (0.03f + (i % 4) * 0.012f)) % 1f + 1f) % 1f * h
            val rad = min(w, h) * (0.035f + (i % 5) * 0.018f)
            val shimmer = 0.55f + 0.45f * sin(t * 2.2f + i * 1.3f)
            val a = (135f * alpha * shimmer).roundToInt().coerceIn(10, 200)
            paint.shader = RadialGradient(
                x, y, rad.coerceAtLeast(4f),
                intArrayOf(Color.argb(a / 2, 255, 255, 255), Color.argb(a, r, g, b), Color.argb(0, r, g, b)),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(x, y, rad, paint)
        }
        paint.shader = null
    }

    private fun drawVignettePulse(canvas: Canvas, paint: Paint, w: Float, h: Float, t: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = if (colorHex == 0xFFFFFFFFL) Triple(0, 0, 0) else rgb(colorHex)
        val pulse = 0.75f + 0.25f * sin(t * 6.0f)
        val rad = kotlin.math.hypot(w.toDouble(), h.toDouble()).toFloat() * 0.62f
        paint.shader = RadialGradient(
            w * 0.5f, h * 0.5f, rad.coerceAtLeast(10f),
            intArrayOf(Color.argb(0, r, g, b), Color.argb((210f * alpha * pulse).roundToInt().coerceIn(0, 240), r, g, b)),
            floatArrayOf(0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun drawSolidColor(canvas: Canvas, paint: Paint, w: Float, h: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = rgb(colorHex)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((255f * alpha).roundToInt().coerceIn(0, 255), r, g, b)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawGradientWash(canvas: Canvas, paint: Paint, w: Float, h: Float, t: Float, alpha: Float, colorHex: Long) {
        val (r, g, b) = rgb(colorHex)
        val aTop = (185f * alpha).roundToInt().coerceIn(0, 235)
        val shift = sin(t * 1.5f) * h * 0.15f
        paint.shader = LinearGradient(
            0f, shift, w, h + shift,
            intArrayOf(Color.argb(aTop, r, g, b), Color.argb(aTop / 4, r, g, b), Color.argb(0, r, g, b)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    private fun drawCornerFlashBox(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        cx: Float,
        cy: Float,
        layer: EffectsOverlayLayer,
        alpha: Float
    ) {
        val bw = (if (layer.widthFrac > 0.01f) layer.widthFrac else 0.34f).coerceIn(0.04f, 1.2f) * w
        val bh = (if (layer.heightFrac > 0.01f) layer.heightFrac else 0.22f).coerceIn(0.04f, 1.2f) * h
        val rect = RectF(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f)
        val c = layer.colorHex.toInt()
        paint.color = Color.argb(
            (alpha * 255f).roundToInt().coerceIn(0, 255),
            Color.red(c),
            Color.green(c),
            Color.blue(c)
        )
        val corner = min(bw, bh) * layer.cornerRadius.coerceIn(0f, 0.5f)
        if (corner > 1f) {
            canvas.drawRoundRect(rect, corner, corner, paint)
        } else {
            canvas.drawRect(rect, paint)
        }
    }
}
