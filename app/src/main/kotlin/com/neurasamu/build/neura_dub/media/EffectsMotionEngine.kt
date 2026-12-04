package com.neurasamu.build.neura_dub.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class FrameEffectEval(
    val hasAnyEffect: Boolean = false,
    val scale: Float = 1.0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val tiltDeg: Float = 0f,
    val rgbSplit: Float = 0f,
    val glitch: Float = 0f,
    val radialBlur: Float = 0f,
    val motionBlur: Float = 0f,
    val bloom: Float = 0f,
    val vhs: Float = 0f,
    val ripple: Float = 0f,
    val fade: Float = 0f,
    val grain: Float = 0f,
    val tint: Float = 0f,
    val bgBlur: Float = 0f,
    val darkSpotlight: Float = 0f,
    val neonOutline: Float = 0f,
    val neonR: Float = 0f,
    val neonG: Float = 0.9f,
    val neonB: Float = 1f,
    val subjectGlow: Float = 0f,
    val flashAlpha: Float = 0f,
    val flashColorArgb: Int = 0xFFFFFFFF.toInt(),
    val lightLeak: Float = 0f,
    val lensFlare: Float = 0f,
    val lumaFade: Float = 0f,
    val embers: Float = 0f,
    val dust: Float = 0f,
    val rain: Float = 0f,
    val snow: Float = 0f,
    val timeSec: Float = 0f
) {
    fun hasShaderFx(): Boolean =
        rgbSplit > 0.004f || glitch > 0.004f || radialBlur > 0.004f ||
            motionBlur > 0.004f || bloom > 0.004f || vhs > 0.004f ||
            ripple > 0.004f || fade > 0.004f || grain > 0.004f ||
            abs(tint) > 0.004f || bgBlur > 0.004f || darkSpotlight > 0.004f ||
            neonOutline > 0.004f || subjectGlow > 0.004f

    fun hasOverlayFx(): Boolean =
        flashAlpha > 0.004f || lightLeak > 0.004f || lensFlare > 0.004f ||
            lumaFade > 0.004f || embers > 0.004f || dust > 0.004f ||
            rain > 0.004f || snow > 0.004f || vhs > 0.02f
}

object EffectsMotionEngine {

    val NEUTRAL = FrameEffectEval()

    fun ease(tRaw: Float, curve: String): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return when (curve) {
            "linear" -> t
            "ease_in" -> t * t * t
            "ease_out" -> 1f - (1f - t).pow(3)
            "bounce" -> {
                val n1 = 7.5625f
                val d1 = 2.75f
                when {
                    t < 1f / d1 -> n1 * t * t
                    t < 2f / d1 -> {
                        val u = t - 1.5f / d1
                        n1 * u * u + 0.75f
                    }
                    t < 2.5f / d1 -> {
                        val u = t - 2.25f / d1
                        n1 * u * u + 0.9375f
                    }
                    else -> {
                        val u = t - 2.625f / d1
                        n1 * u * u + 0.984375f
                    }
                }
            }
            "elastic" -> {
                if (t <= 0f || t >= 1f) t
                else (2.0.pow((-10.0 * t)) * sin((t * 10.0 - 0.75) * (2.0 * PI / 3.0)) + 1.0).toFloat()
            }
            else -> {
                // Smooth cubic ease_in_out
                if (t < 0.5f) 4f * t * t * t
                else 1f - ((-2f * t + 2f).pow(3) / 2f)
            }
        }
    }

    fun sampleSpeedRamp(ramps: List<EffectsSpeedRampPoint>, timeMs: Long): Float {
        if (ramps.isEmpty()) return 1.0f
        if (ramps.size == 1) return ramps[0].speed.coerceIn(0.25f, 4.0f)
        if (timeMs <= ramps.first().timeMs) return ramps.first().speed.coerceIn(0.25f, 4.0f)
        if (timeMs >= ramps.last().timeMs) return ramps.last().speed.coerceIn(0.25f, 4.0f)

        for (i in 0 until ramps.size - 1) {
            val a = ramps[i]
            val b = ramps[i + 1]
            if (timeMs in a.timeMs..b.timeMs) {
                val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                val k = ease((timeMs - a.timeMs) / span, b.easing)
                return (a.speed + (b.speed - a.speed) * k).coerceIn(0.25f, 4.0f)
            }
        }
        return 1.0f
    }

    fun evaluate(plan: CompiledEffectsPlan?, timeMs: Long): FrameEffectEval {
        if (plan == null || plan.isEmpty()) return NEUTRAL

        val tSec = (timeMs.coerceAtLeast(0L) / 1000f)
        var scale = 1.0f
        var panX = 0f
        var panY = 0f
        var rotDeg = 0f
        var tiltDeg = 0f

        // 1. Camera Keyframe Interpolation
        val kfs = plan.cameraKeyframes
        if (kfs.size == 1) {
            val k = kfs[0]
            scale *= k.scale
            panX += k.panX
            panY += k.panY
            rotDeg += k.rotationDeg
            tiltDeg += k.tiltDeg
        } else if (kfs.size >= 2) {
            val first = kfs.first()
            val last = kfs.last()
            when {
                timeMs <= first.timeMs -> {
                    scale *= first.scale; panX += first.panX; panY += first.panY
                    rotDeg += first.rotationDeg; tiltDeg += first.tiltDeg
                }
                timeMs >= last.timeMs -> {
                    scale *= last.scale; panX += last.panX; panY += last.panY
                    rotDeg += last.rotationDeg; tiltDeg += last.tiltDeg
                }
                else -> {
                    for (i in 0 until kfs.size - 1) {
                        val a = kfs[i]
                        val b = kfs[i + 1]
                        if (timeMs in a.timeMs..b.timeMs) {
                            val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                            val p = ease((timeMs - a.timeMs) / span, b.easing)
                            scale *= (a.scale + (b.scale - a.scale) * p)
                            panX += (a.panX + (b.panX - a.panX) * p)
                            panY += (a.panY + (b.panY - a.panY) * p)
                            rotDeg += (a.rotationDeg + (b.rotationDeg - a.rotationDeg) * p)
                            tiltDeg += (a.tiltDeg + (b.tiltDeg - a.tiltDeg) * p)
                            break
                        }
                    }
                }
            }
        }

        // 2. Combo / In / Out Animations
        var radialBlur = 0f
        var motionBlur = 0f
        for (anim in plan.comboAnimations) {
            val end = anim.startMs + anim.durationMs
            if (timeMs in anim.startMs..end) {
                val u = ((timeMs - anim.startMs).toFloat() / anim.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val env = sin(u * PI).toFloat().coerceIn(0f, 1f)
                val amp = anim.intensity.coerceIn(0.05f, 1.0f)
                when (anim.type) {
                    "zoom_burst", "pop" -> {
                        val punch = (1f - ease(u, "ease_out")) * 0.32f * amp
                        scale *= (1f + punch)
                        radialBlur = maxOf(radialBlur, punch * 1.4f)
                    }
                    "slide", "slide_left" -> {
                        panX -= (1f - ease(u, "ease_out")) * 0.28f * amp
                        motionBlur = maxOf(motionBlur, env * amp * 0.55f)
                    }
                    "slide_right" -> {
                        panX += (1f - ease(u, "ease_out")) * 0.28f * amp
                        motionBlur = maxOf(motionBlur, env * amp * 0.55f)
                    }
                    "swing" -> {
                        rotDeg += sin(u * PI * 2.0).toFloat() * 14f * amp * (1f - u * 0.5f)
                    }
                    "shake_in" -> {
                        val decay = (1f - u) * amp
                        panX += sin(u * 42f) * 0.05f * decay
                        panY += cos(u * 37f) * 0.05f * decay
                        rotDeg += sin(u * 31f) * 4.5f * decay
                    }
                    "spin" -> {
                        rotDeg += (1f - ease(u, "ease_out")) * 180f * amp
                        scale *= (1f + env * 0.18f * amp)
                    }
                }
            }
        }

        // 3. Visual Effects & Procedural Particles
        var rgbSplit = 0f
        var glitch = 0f
        var bloom = 0f
        var vhs = 0f
        var ripple = 0f
        var flashAlpha = 0f
        var flashColor = 0xFFFFFFFF.toInt()
        var lensFlare = 0f
        var embers = 0f
        var dust = 0f
        var rain = 0f
        var snow = 0f

        for (fx in plan.visualEffects) {
            val end = fx.startMs + fx.durationMs
            if (timeMs in fx.startMs..end) {
                val u = ((timeMs - fx.startMs).toFloat() / fx.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val amp = (fx.intensity / 100f).coerceIn(0f, 1f)
                val env = if (fx.durationMs <= 600L) (1f - u) else (minOf(u * 5f, (1f - u) * 5f, 1f))
                val freq = fx.speed.coerceIn(0.2f, 4.0f)

                when (fx.type) {
                    "shake" -> {
                        val f = tSec * 38f * freq
                        panX += sin(f) * 0.042f * amp * env
                        panY += cos(f * 1.31f) * 0.036f * amp * env
                        scale *= (1f + 0.06f * amp * env)
                    }
                    "rotational_shake" -> {
                        val f = tSec * 34f * freq
                        rotDeg += sin(f) * 8.5f * amp * env
                        panX += cos(f * 1.17f) * 0.025f * amp * env
                        scale *= (1f + 0.08f * amp * env)
                    }
                    "flash" -> {
                        val a = (1f - u).pow(1.6f) * amp * 0.88f
                        if (a > flashAlpha) {
                            flashAlpha = a
                            flashColor = fx.colorHex.toInt()
                        }
                    }
                    "strobe" -> {
                        val pulse = if (sin(tSec * 28f * freq) > 0f) 1f else 0f
                        val a = pulse * amp * 0.72f
                        if (a > flashAlpha) {
                            flashAlpha = a
                            flashColor = fx.colorHex.toInt()
                        }
                    }
                    "rgb_split" -> rgbSplit = maxOf(rgbSplit, amp * env)
                    "glitch" -> {
                        glitch = maxOf(glitch, amp * env)
                        rgbSplit = maxOf(rgbSplit, amp * env * 0.6f)
                    }
                    "radial_blur" -> radialBlur = maxOf(radialBlur, amp * env)
                    "motion_blur" -> motionBlur = maxOf(motionBlur, amp * env)
                    "bloom" -> bloom = maxOf(bloom, amp)
                    "lens_flare" -> lensFlare = maxOf(lensFlare, amp * env)
                    "vhs" -> vhs = maxOf(vhs, amp)
                    "ripple" -> ripple = maxOf(ripple, amp)
                    "embers" -> embers = maxOf(embers, amp)
                    "dust" -> dust = maxOf(dust, amp)
                    "rain" -> rain = maxOf(rain, amp)
                    "snow" -> snow = maxOf(snow, amp)
                }
            }
        }

        // 4. Cut Transitions
        var lightLeak = 0f
        var lumaFade = 0f
        for (tr in plan.transitions) {
            val half = tr.durationMs / 2L
            val start = tr.atMs - half
            val end = tr.atMs + half
            if (timeMs in start..end) {
                val u = ((timeMs - start).toFloat() / tr.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val peak = sin(u * PI).toFloat().coerceIn(0f, 1f) * tr.intensity
                when (tr.type) {
                    "whip_pan" -> {
                        val dir = if (u < 0.5f) -u * 2f else (1f - u) * 2f
                        panX += dir * 0.35f * tr.intensity
                        motionBlur = maxOf(motionBlur, peak * 0.85f)
                    }
                    "zoom_through" -> {
                        scale *= (1f + peak * 0.55f)
                        radialBlur = maxOf(radialBlur, peak * 0.9f)
                    }
                    "glitch_cut" -> {
                        glitch = maxOf(glitch, peak)
                        rgbSplit = maxOf(rgbSplit, peak * 0.9f)
                    }
                    "light_leak" -> {
                        lightLeak = maxOf(lightLeak, peak)
                        flashAlpha = maxOf(flashAlpha, peak * 0.45f)
                    }
                    "cross_dissolve", "luma_fade" -> {
                        lumaFade = maxOf(lumaFade, peak * 0.78f)
                    }
                    "slide" -> {
                        val dir = if (u < 0.5f) -u * 2f else (1f - u) * 2f
                        panX += dir * 0.5f * tr.intensity
                    }
                }
            }
        }

        // 5. Color Grade Extra Shader Controls & Subject FX
        val cg = plan.colorGrade
        val fade = if (cg.enabled) cg.fade else 0f
        val grain = if (cg.enabled) cg.grain else 0f
        val tint = if (cg.enabled) cg.tint else 0f

        val sf = plan.subjectFx
        val bgBlur = if (sf.enabled) sf.bgBlur else 0f
        val darkSpotlight = if (sf.enabled) sf.darkSpotlight else 0f
        val neonOutline = if (sf.enabled) sf.neonOutline else 0f
        val subjectGlow = if (sf.enabled) sf.subjectGlow else 0f
        val nc = sf.neonColorHex.toInt()
        val neonR = ((nc ushr 16) and 0xFF) / 255f
        val neonG = ((nc ushr 8) and 0xFF) / 255f
        val neonB = (nc and 0xFF) / 255f

        return FrameEffectEval(
            hasAnyEffect = true,
            scale = scale.coerceIn(0.45f, 2.8f),
            panX = panX.coerceIn(-0.8f, 0.8f),
            panY = panY.coerceIn(-0.8f, 0.8f),
            rotationDeg = rotDeg.coerceIn(-360f, 360f),
            tiltDeg = tiltDeg.coerceIn(-45f, 45f),
            rgbSplit = rgbSplit.coerceIn(0f, 1f),
            glitch = glitch.coerceIn(0f, 1f),
            radialBlur = radialBlur.coerceIn(0f, 1f),
            motionBlur = motionBlur.coerceIn(0f, 1f),
            bloom = bloom.coerceIn(0f, 1f),
            vhs = vhs.coerceIn(0f, 1f),
            ripple = ripple.coerceIn(0f, 1f),
            fade = fade.coerceIn(0f, 1f),
            grain = grain.coerceIn(0f, 1f),
            tint = tint.coerceIn(-1f, 1f),
            bgBlur = bgBlur.coerceIn(0f, 1f),
            darkSpotlight = darkSpotlight.coerceIn(0f, 1f),
            neonOutline = neonOutline.coerceIn(0f, 1f),
            neonR = neonR,
            neonG = neonG,
            neonB = neonB,
            subjectGlow = subjectGlow.coerceIn(0f, 1f),
            flashAlpha = flashAlpha.coerceIn(0f, 0.95f),
            flashColorArgb = flashColor,
            lightLeak = lightLeak.coerceIn(0f, 1f),
            lensFlare = lensFlare.coerceIn(0f, 1f),
            lumaFade = lumaFade.coerceIn(0f, 0.9f),
            embers = embers.coerceIn(0f, 1f),
            dust = dust.coerceIn(0f, 1f),
            rain = rain.coerceIn(0f, 1f),
            snow = snow.coerceIn(0f, 1f),
            timeSec = tSec
        )
    }

    /**
     * Deterministic procedural overlay pass (particles, flash, light leak, lens flare, VHS scanlines).
     * Shared 1:1 between Live Preview (Compose Canvas) and MP4 Export (GL Overlay Canvas).
     */
    fun drawEffectsCanvasOverlay(
        canvas: Canvas,
        eval: FrameEffectEval,
        w: Float,
        h: Float
    ) {
        if (!eval.hasOverlayFx()) return
        val t = eval.timeSec
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Rain Streaks
        if (eval.rain > 0.01f) {
            val count = (24 + (eval.rain * 56f).roundToInt()).coerceAtMost(84)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (w * 0.0022f).coerceAtLeast(1.2f)
            paint.color = Color.argb((110 * eval.rain).roundToInt().coerceIn(20, 170), 210, 232, 255)
            for (i in 0 until count) {
                val seed = (i * 173 + 31)
                val xFrac = ((seed * 0.6180339f) % 1f)
                val spd = 0.9f + (i % 5) * 0.22f
                val yFrac = ((seed * 0.371f + t * spd) % 1.15f) - 0.1f
                val x0 = xFrac * w
                val y0 = yFrac * h
                val len = h * (0.045f + (i % 3) * 0.018f)
                canvas.drawLine(x0, y0, x0 - len * 0.18f, y0 + len, paint)
            }
        }

        // 2. Snowflakes
        if (eval.snow > 0.01f) {
            val count = (20 + (eval.snow * 45f).roundToInt()).coerceAtMost(70)
            paint.style = Paint.Style.FILL
            for (i in 0 until count) {
                val seed = i * 97 + 13
                val baseX = ((seed * 0.6180339f) % 1f)
                val spd = 0.14f + (i % 5) * 0.04f
                val yFrac = ((seed * 0.293f + t * spd) % 1.08f) - 0.04f
                val sway = sin(t * 2.2f + i) * 0.025f
                val radius = (w * (0.003f + (i % 4) * 0.0014f)).coerceAtLeast(1.8f)
                paint.color = Color.argb(((135 + (i % 4) * 28) * eval.snow).roundToInt().coerceIn(20, 230), 255, 255, 255)
                canvas.drawCircle(((baseX + sway) * w), yFrac * h, radius, paint)
            }
        }

        // 3. Rising Glowing Embers
        if (eval.embers > 0.01f) {
            val count = (16 + (eval.embers * 38f).roundToInt()).coerceAtMost(58)
            paint.style = Paint.Style.FILL
            for (i in 0 until count) {
                val seed = i * 131 + 19
                val baseX = ((seed * 0.6180339f) % 1f)
                val spd = 0.18f + (i % 4) * 0.06f
                val yFrac = 1.05f - ((seed * 0.413f + t * spd) % 1.12f)
                val drift = sin(t * 3.1f + i * 0.7f) * 0.03f
                val r = (w * (0.0032f + (i % 3) * 0.0016f)).coerceAtLeast(2f)
                val alpha = ((150 + (i % 3) * 35) * eval.embers).roundToInt().coerceIn(25, 245)
                paint.color = Color.argb(alpha, 255, 118 + (i % 4) * 28, 30)
                canvas.drawCircle((baseX + drift) * w, yFrac * h, r, paint)
            }
        }

        // 4. Floating Cinematic Dust Motes
        if (eval.dust > 0.01f) {
            val count = (18 + (eval.dust * 32f).roundToInt()).coerceAtMost(52)
            paint.style = Paint.Style.FILL
            for (i in 0 until count) {
                val seed = i * 83 + 7
                val xFrac = ((seed * 0.6180339f + sin(t * 0.4f + i) * 0.03f) % 1f + 1f) % 1f
                val yFrac = ((seed * 0.317f + cos(t * 0.35f + i) * 0.03f) % 1f + 1f) % 1f
                val r = (w * (0.0024f + (i % 4) * 0.0012f)).coerceAtLeast(1.5f)
                val twinkle = 0.55f + 0.45f * sin(t * 2.5f + i).toFloat()
                paint.color = Color.argb((140 * eval.dust * twinkle).roundToInt().coerceIn(15, 200), 255, 244, 214)
                canvas.drawCircle(xFrac * w, yFrac * h, r, paint)
            }
        }

        // 5. Subtle VHS Horizontal Scanlines
        if (eval.vhs > 0.02f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.color = Color.argb((58 * eval.vhs).roundToInt().coerceIn(8, 90), 0, 0, 0)
            val step = (h / 110f).coerceAtLeast(4f)
            var y = (t * 24f) % step
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += step
            }
        }

        // 6. Warm Light Leak Transition Wash
        if (eval.lightLeak > 0.01f) {
            val grad = RadialGradient(
                w * 0.85f,
                h * 0.25f,
                maxOf(w, h) * 0.9f,
                intArrayOf(
                    Color.argb((195 * eval.lightLeak).roundToInt().coerceIn(0, 220), 255, 168, 68),
                    Color.argb((110 * eval.lightLeak).roundToInt().coerceIn(0, 150), 255, 78, 42),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            paint.shader = grad
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        // 7. Optical Lens Flare Streak
        if (eval.lensFlare > 0.01f) {
            val cx = w * (0.25f + 0.5f * ((sin(t * 1.1f) + 1f) * 0.5f))
            val cy = h * 0.30f
            val flareGrad = RadialGradient(
                cx, cy, w * 0.42f,
                intArrayOf(
                    Color.argb((185 * eval.lensFlare).roundToInt().coerceIn(0, 210), 255, 252, 235),
                    Color.argb((95 * eval.lensFlare).roundToInt().coerceIn(0, 130), 110, 220, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.32f, 1f),
                Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            paint.shader = flareGrad
            canvas.drawCircle(cx, cy, w * 0.42f, paint)
            paint.shader = null
        }

        // 8. Luma Fade / Cross-Dissolve Dip
        if (eval.lumaFade > 0.01f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((235 * eval.lumaFade).roundToInt().coerceIn(0, 240), 0, 0, 0)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // 9. Beat Flash / Strobe Overlay
        if (eval.flashAlpha > 0.01f) {
            paint.style = Paint.Style.FILL
            val r = Color.red(eval.flashColorArgb)
            val g = Color.green(eval.flashColorArgb)
            val b = Color.blue(eval.flashColorArgb)
            paint.color = Color.argb((255 * eval.flashAlpha).roundToInt().coerceIn(0, 245), r, g, b)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }

    /**
     * Unified AGSL RuntimeShader (Android 13+ / API 33+) combining all 9 Adjust sliders +
     * Make Effects GPU FX (RGB Split, Glitch, Radial/Motion Blur, Bloom, VHS, Ripple,
     * Fade, Film Grain, Tint, Subject Radial BG Blur, Dark Spotlight, Sobel Neon Outline).
     */
    const val AGSL_PRO_EFFECTS_SHADER: String = """
        uniform shader content;
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uWarmth;
        uniform float uSaturation;
        uniform float uHighlight;
        uniform float uShadow;
        uniform float uVignette;
        uniform float uSharpen;
        uniform float uRgbSplit;
        uniform float uGlitch;
        uniform float uRadialBlur;
        uniform float uBloom;
        uniform float uRipple;
        uniform float uFade;
        uniform float uGrain;
        uniform float uTint;
        uniform float uBgBlur;
        uniform float uSpotlight;
        uniform float uNeonOutline;
        uniform float3 uNeonColor;
        uniform float uSubjectGlow;

        float hash12(float2 p) {
            float3 p3 = fract(float3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        half4 main(float2 coord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = coord / res;
            float2 sampleCoord = coord;

            // 1. Ripple water distortion
            if (uRipple > 0.005) {
                float2 d = uv - float2(0.5, 0.5);
                float dist = length(d);
                float wave = sin(dist * 34.0 - uTime * 7.5) * uRipple * 10.0;
                sampleCoord += normalize(d + float2(0.0001)) * wave;
            }

            // 2. Glitch horizontal block tear
            if (uGlitch > 0.005) {
                float band = floor(uv.y * 22.0 + floor(uTime * 18.0));
                float rnd = hash12(float2(band, floor(uTime * 24.0)));
                if (rnd > (1.0 - uGlitch * 0.55)) {
                    sampleCoord.x += (rnd - 0.5) * res.x * 0.09 * uGlitch;
                }
            }

            float4 base = content.eval(clamp(sampleCoord, float2(0.0), res));
            float3 rgb = base.rgb;

            // 3. Chromatic Aberration / RGB Split
            if (uRgbSplit > 0.005) {
                float off = uRgbSplit * res.x * 0.016;
                float rS = content.eval(clamp(sampleCoord + float2(off, 0.0), float2(0.0), res)).r;
                float bS = content.eval(clamp(sampleCoord - float2(off, 0.0), float2(0.0), res)).b;
                rgb = float3(rS, rgb.g, bS);
            }

            // 4. Radial Zoom Blur
            if (uRadialBlur > 0.005) {
                float2 dir = (sampleCoord - res * 0.5) * (uRadialBlur * 0.045);
                float3 acc = rgb;
                acc += content.eval(clamp(sampleCoord - dir, float2(0.0), res)).rgb;
                acc += content.eval(clamp(sampleCoord - dir * 2.0, float2(0.0), res)).rgb;
                acc += content.eval(clamp(sampleCoord + dir, float2(0.0), res)).rgb;
                rgb = acc * 0.25;
            }

            // 5. Subject Focus Radial Background Blur
            float centerDist = distance(uv, float2(0.5, 0.46)) * 1.4142;
            if (uBgBlur > 0.005) {
                float mask = smoothstep(0.32, 0.92, centerDist) * uBgBlur;
                if (mask > 0.01) {
                    float stepPx = 3.5 + mask * 8.0;
                    float3 blurCol = (
                        content.eval(clamp(sampleCoord + float2(stepPx, 0.0), float2(0.0), res)).rgb +
                        content.eval(clamp(sampleCoord - float2(stepPx, 0.0), float2(0.0), res)).rgb +
                        content.eval(clamp(sampleCoord + float2(0.0, stepPx), float2(0.0), res)).rgb +
                        content.eval(clamp(sampleCoord - float2(0.0, stepPx), float2(0.0), res)).rgb
                    ) * 0.25;
                    rgb = mix(rgb, blurCol, clamp(mask, 0.0, 0.88));
                }
            }

            // 6. Sharpen
            if (uSharpen > 0.005) {
                float3 sBlur = (
                    content.eval(clamp(sampleCoord + float2(1.2, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(1.2, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(0.0, 1.2), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(0.0, 1.2), float2(0.0), res)).rgb
                ) * 0.25;
                rgb = clamp(rgb + (rgb - sBlur) * (uSharpen * 2.2), 0.0, 1.0);
            }

            // 7. Bloom / Soft Highlight Glow
            if (uBloom > 0.005 || uSubjectGlow > 0.005) {
                float gAmt = max(uBloom, uSubjectGlow * (1.0 - smoothstep(0.25, 0.85, centerDist)));
                float3 gBlur = (
                    content.eval(clamp(sampleCoord + float2(4.0, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(4.0, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(0.0, 4.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(0.0, 4.0), float2(0.0), res)).rgb
                ) * 0.25;
                float3 bright = max(gBlur - float3(0.55), float3(0.0));
                rgb = clamp(rgb + bright * (gAmt * 1.35), 0.0, 1.0);
            }

            // 8. Sobel Neon Subject Outline Glow
            if (uNeonOutline > 0.005) {
                float3 cL = content.eval(clamp(sampleCoord - float2(2.0, 0.0), float2(0.0), res)).rgb;
                float3 cR = content.eval(clamp(sampleCoord + float2(2.0, 0.0), float2(0.0), res)).rgb;
                float3 cU = content.eval(clamp(sampleCoord - float2(0.0, 2.0), float2(0.0), res)).rgb;
                float3 cD = content.eval(clamp(sampleCoord + float2(0.0, 2.0), float2(0.0), res)).rgb;
                float edge = length(cR - cL) + length(cD - cU);
                float subjMask = 1.0 - smoothstep(0.45, 1.05, centerDist);
                float neon = smoothstep(0.22, 0.72, edge) * uNeonOutline * (0.45 + 0.55 * subjMask);
                rgb = clamp(rgb + uNeonColor * neon * 1.15, 0.0, 1.0);
            }

            // 9. Standard Color Grading (Contrast, Brightness, Highlights, Shadows, Warmth, Tint, Saturation, Fade)
            rgb = clamp((rgb - 0.5) * uContrast + 0.5 + float3(uBrightness * 1.15), 0.0, 1.0);
            float luma0 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            if (abs(uHighlight) > 0.005) {
                rgb += (rgb * 0.55 + 0.24) * (uHighlight * smoothstep(0.42, 0.98, luma0));
            }
            if (abs(uShadow) > 0.005) {
                rgb += (0.28 + (1.0 - luma0) * 0.45) * (uShadow * (1.0 - smoothstep(0.04, 0.58, luma0)));
            }
            rgb = clamp(rgb, 0.0, 1.0);
            if (abs(uWarmth) > 0.005) {
                rgb.r = clamp(rgb.r + uWarmth * 0.16, 0.0, 1.0);
                rgb.b = clamp(rgb.b - uWarmth * 0.16, 0.0, 1.0);
            }
            if (abs(uTint) > 0.005) {
                rgb.g = clamp(rgb.g - uTint * 0.14, 0.0, 1.0);
                rgb.r = clamp(rgb.r + uTint * 0.07, 0.0, 1.0);
                rgb.b = clamp(rgb.b + uTint * 0.07, 0.0, 1.0);
            }
            float luma1 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            rgb = clamp(mix(float3(luma1), rgb, uSaturation), 0.0, 1.0);
            if (uFade > 0.005) {
                rgb = mix(rgb, float3(0.14, 0.14, 0.16), uFade * 0.42);
            }

            // 10. Vignette + Dark Spotlight
            float vigAmt = clamp(uVignette + uSpotlight * 0.85, 0.0, 1.3);
            if (vigAmt > 0.005) {
                float vig = smoothstep(0.32, 1.12, centerDist);
                rgb *= (1.0 - vig * vigAmt * 0.78);
            }

            // 11. Subtle Film Grain
            if (uGrain > 0.005) {
                float n = (hash12(coord + float2(uTime * 137.0, uTime * 71.0)) - 0.5) * uGrain * 0.22;
                rgb = clamp(rgb + float3(n), 0.0, 1.0);
            }

            return half4(half3(clamp(rgb, 0.0, 1.0)), half(base.a));
        }
    """
}
