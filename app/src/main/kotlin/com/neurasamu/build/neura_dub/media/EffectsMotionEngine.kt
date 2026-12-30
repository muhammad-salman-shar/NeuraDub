package com.neurasamu.build.neura_dub.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EffectsTransitionItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.TextClipItem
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
    val rotateYDeg: Float = 0f,
    val perspectiveFov: Float = 45f,
    val rgbSplit: Float = 0f,
    val glitch: Float = 0f,
    val radialBlur: Float = 0f,
    val motionBlur: Float = 0f,
    val motionBlurAngleRad: Float = 0f,
    val spinBlur: Float = 0f,
    val motionTile: Boolean = false,
    val motionTileMirror: Boolean = true,
    val glitchSliceScale: Float = 1.0f,
    val rgbOffsetMul: Float = 1.0f,
    val defocus: Float = 0f,
    val invertFlash: Float = 0f,
    val ghostEcho: Float = 0f,
    val stretchReveal: Float = 0f,
    val crtBars: Float = 0f,
    val toonShade: Float = 0f,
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
    val halftone: Float = 0f,
    val starfield: Float = 0f,
    val redLightLeak: Float = 0f,
    val filmstripRoll: Float = 0f,
    val filmstripProgress: Float = 0f,
    val adjBrightness: Float = 0f,
    val adjContrastMul: Float = 1f,
    val adjSaturationMul: Float = 1f,
    val adjWarmth: Float = 0f,
    val adjHighlight: Float = 0f,
    val adjShadow: Float = 0f,
    val adjVignette: Float = 0f,
    val adjSharpen: Float = 0f,
    val hueShift: Float = 0f,
    val splitToneStrength: Float = 0f,
    val shadowTintR: Float = 0f,
    val shadowTintG: Float = 0f,
    val shadowTintB: Float = 0f,
    val highlightTintR: Float = 0f,
    val highlightTintG: Float = 0f,
    val highlightTintB: Float = 0f,
    val hasAdjLayer: Boolean = false,
    val timeSec: Float = 0f
) {
    fun hasShaderFx(): Boolean =
        rgbSplit > 0.004f || glitch > 0.004f || radialBlur > 0.004f ||
            motionBlur > 0.004f || spinBlur > 0.004f || motionTile || defocus > 0.004f || invertFlash > 0.004f ||
            ghostEcho > 0.004f || stretchReveal > 0.004f || crtBars > 0.004f ||
            toonShade > 0.004f || bloom > 0.004f || vhs > 0.004f ||
            ripple > 0.004f || fade > 0.004f || grain > 0.004f ||
            abs(tint) > 0.004f || bgBlur > 0.004f || darkSpotlight > 0.004f ||
            neonOutline > 0.004f || subjectGlow > 0.004f || abs(hueShift) > 0.004f || splitToneStrength > 0.004f || hasAdjLayer

    fun hasOverlayFx(): Boolean =
        flashAlpha > 0.004f || lightLeak > 0.004f || lensFlare > 0.004f ||
            lumaFade > 0.004f || embers > 0.004f || dust > 0.004f ||
            rain > 0.004f || snow > 0.004f || vhs > 0.02f ||
            halftone > 0.004f || starfield > 0.004f || redLightLeak > 0.004f || filmstripRoll > 0.004f
}

object EffectsMotionEngine {

    val NEUTRAL = FrameEffectEval()

    fun evaluateCubicBezier(tRaw: Float, x1Raw: Float, y1: Float, x2Raw: Float, y2: Float): Float {
        val x = tRaw.coerceIn(0f, 1f).toDouble()
        if (x <= 0.0) return 0f
        if (x >= 1.0) return 1f
        val x1 = x1Raw.coerceIn(0f, 1f).toDouble()
        val x2 = x2Raw.coerceIn(0f, 1f).toDouble()
        val ax = 3.0 * x1 - 3.0 * x2 + 1.0
        val bx = 3.0 * x2 - 6.0 * x1
        val cx = 3.0 * x1

        fun sampleX(u: Double): Double = ((ax * u + bx) * u + cx) * u
        fun sampleDx(u: Double): Double = (3.0 * ax * u + 2.0 * bx) * u + cx

        // Newton-Raphson solver with bisection fallback (guaranteed monotonic convergence)
        var u = x
        var converged = false
        for (i in 0 until 8) {
            val err = sampleX(u) - x
            if (kotlin.math.abs(err) < 1e-5) {
                converged = true
                break
            }
            val dx = sampleDx(u)
            if (kotlin.math.abs(dx) < 1e-6) break
            u = (u - err / dx).coerceIn(0.0, 1.0)
        }
        if (!converged) {
            var lo = 0.0
            var hi = 1.0
            u = x
            for (i in 0 until 16) {
                val mid = 0.5 * (lo + hi)
                if (sampleX(mid) < x) lo = mid else hi = mid
                u = mid
            }
        }
        val ay = 3.0 * y1 - 3.0 * y2 + 1.0
        val by = 3.0 * y2 - 6.0 * y1
        val cy = 3.0 * y1
        return (((ay * u + by) * u + cy) * u).toFloat().coerceIn(-0.45f, 1.45f)
    }

    fun ease(tRaw: Float, curve: String, cubicBezier: List<Float>): Float {
        if (cubicBezier.size == 4) {
            return evaluateCubicBezier(tRaw, cubicBezier[0], cubicBezier[1], cubicBezier[2], cubicBezier[3])
        }
        return ease(tRaw, curve)
    }

    fun ease(tRaw: Float, curve: String): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return when (curve) {
            "linear" -> t
            "ease_in", "ease_in_1" -> KeyframeEvaluator.evaluateEasing(EasingCurve.EASE_IN_1, t)
            "ease_in_2" -> KeyframeEvaluator.evaluateEasing(EasingCurve.EASE_IN_2, t)
            "ease_out", "ease_out_1" -> KeyframeEvaluator.evaluateEasing(EasingCurve.EASE_OUT_1, t)
            "ease_out_2" -> KeyframeEvaluator.evaluateEasing(EasingCurve.EASE_OUT_2, t)
            "bounce_1" -> KeyframeEvaluator.evaluateEasing(EasingCurve.BOUNCE_1, t)
            "bounce_2" -> KeyframeEvaluator.evaluateEasing(EasingCurve.BOUNCE_2, t)
            "bounce_3" -> KeyframeEvaluator.evaluateEasing(EasingCurve.BOUNCE_3, t)
            "expo_out" -> evaluateCubicBezier(t, 0.16f, 1.0f, 0.30f, 1.0f)
            "expo_in" -> evaluateCubicBezier(t, 0.70f, 0.0f, 0.84f, 0.0f)
            "snappy" -> evaluateCubicBezier(t, 0.22f, 1.0f, 0.36f, 1.0f)
            "whip" -> evaluateCubicBezier(t, 0.85f, 0.0f, 0.15f, 1.0f)
            "overshoot" -> evaluateCubicBezier(t, 0.34f, 1.40f, 0.64f, 1.0f)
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
                if (t < 0.5f) 4f * t * t * t
                else 1f - ((-2f * t + 2f).pow(3) / 2f)
            }
        }
    }

    fun sampleSpeedRamp(ramps: List<EffectsSpeedRampPoint>, timeMs: Long): Float {
        if (ramps.isEmpty()) return 1.0f
        if (ramps.size == 1) return ramps[0].speed.coerceIn(0.10f, 4.0f)
        if (timeMs <= ramps.first().timeMs) return ramps.first().speed.coerceIn(0.10f, 4.0f)
        if (timeMs >= ramps.last().timeMs) return ramps.last().speed.coerceIn(0.10f, 4.0f)

        for (i in 0 until ramps.size - 1) {
            val a = ramps[i]
            val b = ramps[i + 1]
            if (timeMs in a.timeMs..b.timeMs) {
                val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                val k = ease((timeMs - a.timeMs) / span, b.easing, b.cubicBezier)
                return (a.speed + (b.speed - a.speed) * k).coerceIn(0.10f, 4.0f)
            }
        }
        return 1.0f
    }


    fun mergeClipTransitions(
        plan: CompiledEffectsPlan?,
        clips: List<VideoClipItem>
    ): CompiledEffectsPlan? {
        if (clips.size < 2) return plan
        val clipTransitions = mutableListOf<EffectsTransitionItem>()
        var cursorMs = 0L
        for (i in 0 until clips.size - 1) {
            val clip = clips[i]
            cursorMs += clip.visibleDurationMs()
            val tType = clip.transitionOutType.trim().lowercase()
            if (tType.isNotEmpty() && tType != "none") {
                clipTransitions += EffectsTransitionItem(
                    type = tType,
                    atMs = cursorMs,
                    durationMs = clip.transitionOutDurationMs.coerceIn(120L, 1500L),
                    intensity = 0.88f,
                    customJson = clip.transitionOutCustomJson
                )
            }
        }
        if (clipTransitions.isEmpty()) return plan
        return (plan ?: CompiledEffectsPlan(name = "Clip Transitions")).copy(
            transitions = (plan?.transitions.orEmpty() + clipTransitions)
        )
    }

    fun evaluateForTimeline(
        plan: CompiledEffectsPlan?,
        clips: List<VideoClipItem>,
        timeMs: Long
    ): FrameEffectEval {
        return evaluate(mergeClipTransitions(plan, clips), timeMs)
    }

    /**
     * Evaluates CapCut-style Speed Curve (speed_ramps) multiplier at [timeMs].
     * Smoothly interpolates between keyframed speed nodes with easing; returns 1.0f when no curve is set.
     */
    fun evaluateSpeedCurveMultiplier(plan: CompiledEffectsPlan?, timeMs: Long): Float {
        val ramps = plan?.speedRamps
        if (ramps.isNullOrEmpty()) return 1.0f
        if (ramps.size == 1) return ramps[0].speed.coerceIn(0.1f, 10.0f)
        val sorted = ramps.sortedBy { it.timeMs }
        if (timeMs <= sorted.first().timeMs) return sorted.first().speed.coerceIn(0.1f, 10.0f)
        if (timeMs >= sorted.last().timeMs) return sorted.last().speed.coerceIn(0.1f, 10.0f)
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (timeMs in a.timeMs..b.timeMs) {
                val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                val rawT = ((timeMs - a.timeMs).toFloat() / span).coerceIn(0f, 1f)
                val e = ease(rawT, b.easing)
                return (a.speed + (b.speed - a.speed) * e).coerceIn(0.1f, 10.0f)
            }
        }
        return 1.0f
    }

    private fun evaluateCameraTransformOnly(plan: CompiledEffectsPlan, timeMs: Long): FloatArray {
        var s = 1.0f
        var px = 0f
        var py = 0f
        var r = 0f
        val kfs = plan.cameraKeyframes
        if (kfs.size == 1) {
            val k = kfs[0]
            s *= k.scale; px += k.panX; py += k.panY; r += k.rotationDeg
        } else if (kfs.size >= 2) {
            val first = kfs.first()
            val last = kfs.last()
            when {
                timeMs <= first.timeMs -> { s *= first.scale; px += first.panX; py += first.panY; r += first.rotationDeg }
                timeMs >= last.timeMs -> { s *= last.scale; px += last.panX; py += last.panY; r += last.rotationDeg }
                else -> {
                    for (i in 0 until kfs.size - 1) {
                        val a = kfs[i]
                        val b = kfs[i + 1]
                        if (timeMs in a.timeMs..b.timeMs) {
                            val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                            val p = ease((timeMs - a.timeMs) / span, b.easing, b.cubicBezier)
                            s *= (a.scale + (b.scale - a.scale) * p)
                            px += (a.panX + (b.panX - a.panX) * p)
                            py += (a.panY + (b.panY - a.panY) * p)
                            r += (a.rotationDeg + (b.rotationDeg - a.rotationDeg) * p)
                            break
                        }
                    }
                }
            }
        }
        for (anim in plan.comboAnimations) {
            val end = anim.startMs + anim.durationMs
            if (timeMs in anim.startMs..end) {
                val u = ((timeMs - anim.startMs).toFloat() / anim.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val effU = if (anim.phase == "out") (1f - u) else u
                val env = maxOf(sin(effU * PI).toFloat(), if (effU < 0.08f) 0.55f else 0f).coerceIn(0f, 1f)
                val rawAnimInt = UniversalKeyframeEngine.resolveComboAnimIntensity(anim, timeMs)
                val amp = (if (rawAnimInt > 1.0f) rawAnimInt / 100f else rawAnimInt).coerceIn(0.05f, 1f)
                when (anim.type) {
                    "zoom_burst", "pop" -> s *= (1f + (1f - ease(effU, "ease_out")) * 0.32f * amp)
                    "slide", "slide_left" -> px -= (1f - ease(effU, "ease_out")) * 0.28f * amp
                    "slide_right" -> px += (1f - ease(effU, "ease_out")) * 0.28f * amp
                    "swing" -> r += sin(effU * PI * 2.0).toFloat() * 14f * amp * (1f - effU * 0.5f)
                    "shake_in" -> {
                        val decay = (1f - effU) * amp
                        px += sin(effU * 42f) * 0.05f * decay
                        py += cos(effU * 37f) * 0.05f * decay
                        r += sin(effU * 31f) * 4.5f * decay
                    }
                    "spin" -> {
                        r += (1f - ease(effU, "ease_out")) * 180f * amp
                        s *= (1f + env * 0.18f * amp)
                    }
                }
            }
        }
        return floatArrayOf(s, px, py, r)
    }

    fun evaluate(plan: CompiledEffectsPlan?, timeMs: Long): FrameEffectEval {
        if (plan == null || plan.isEmpty()) return NEUTRAL

        val tSec = (timeMs.coerceAtLeast(0L) / 1000f)
        var scale = 1.0f
        var panX = 0f
        var panY = 0f
        var rotDeg = 0f
        var tiltDeg = 0f
        var rotateYDeg = 0f
        var perspectiveFov = plan.perspectiveFov.coerceIn(20f, 110f)

        // 1. Camera Keyframe Interpolation
        val kfs = plan.cameraKeyframes
        if (kfs.size == 1) {
            val k = kfs[0]
            scale *= k.scale
            panX += k.panX
            panY += k.panY
            rotDeg += k.rotationDeg
            tiltDeg += k.tiltDeg
            rotateYDeg += k.rotateYDeg
            perspectiveFov = k.perspectiveFov
        } else if (kfs.size >= 2) {
            val first = kfs.first()
            val last = kfs.last()
            when {
                timeMs <= first.timeMs -> {
                    scale *= first.scale; panX += first.panX; panY += first.panY
                    rotDeg += first.rotationDeg; tiltDeg += first.tiltDeg
                    rotateYDeg += first.rotateYDeg; perspectiveFov = first.perspectiveFov
                }
                timeMs >= last.timeMs -> {
                    scale *= last.scale; panX += last.panX; panY += last.panY
                    rotDeg += last.rotationDeg; tiltDeg += last.tiltDeg
                    rotateYDeg += last.rotateYDeg; perspectiveFov = last.perspectiveFov
                }
                else -> {
                    for (i in 0 until kfs.size - 1) {
                        val a = kfs[i]
                        val b = kfs[i + 1]
                        if (timeMs in a.timeMs..b.timeMs) {
                            val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toFloat()
                            val p = ease((timeMs - a.timeMs) / span, b.easing, b.cubicBezier)
                            scale *= (a.scale + (b.scale - a.scale) * p)
                            panX += (a.panX + (b.panX - a.panX) * p)
                            panY += (a.panY + (b.panY - a.panY) * p)
                            rotDeg += (a.rotationDeg + (b.rotationDeg - a.rotationDeg) * p)
                            tiltDeg += (a.tiltDeg + (b.tiltDeg - a.tiltDeg) * p)
                            rotateYDeg += (a.rotateYDeg + (b.rotateYDeg - a.rotateYDeg) * p)
                            perspectiveFov = a.perspectiveFov + (b.perspectiveFov - a.perspectiveFov) * p
                            break
                        }
                    }
                }
            }
        }

        // 2. Combo / In / Out Animations
        var radialBlur = 0f
        var motionBlur = 0f
        var motionBlurAngleRad = 0f
        var glitchSliceScale = 1.0f
        var rgbOffsetMul = 1.0f
        fun evalSingleCombo(animType: String, u: Float, env: Float, amp: Float, phase: String = "combo") {
            val effU = if (phase == "out") (1f - u) else u
            val effEnv = if (phase == "out") maxOf(sin(effU * PI).toFloat(), if (effU < 0.08f) 0.55f else 0f).coerceIn(0f, 1f) else env
            when (animType) {
                "zoom_burst", "pop" -> {
                    val punch = (1f - ease(effU, "ease_out")) * 0.32f * amp
                    scale *= (1f + punch)
                    radialBlur = maxOf(radialBlur, punch * 1.4f)
                }
                "slide", "slide_left" -> {
                    panX -= (1f - ease(effU, "ease_out")) * 0.28f * amp
                    motionBlur = maxOf(motionBlur, effEnv * amp * 0.55f)
                }
                "slide_right" -> {
                    panX += (1f - ease(effU, "ease_out")) * 0.28f * amp
                    motionBlur = maxOf(motionBlur, effEnv * amp * 0.55f)
                }
                "swing" -> {
                    rotDeg += sin(effU * PI * 2.0).toFloat() * 14f * amp * (1f - effU * 0.5f)
                }
                "shake_in" -> {
                    val decay = (1f - effU) * amp
                    panX += sin(effU * 42f) * 0.05f * decay
                    panY += cos(effU * 37f) * 0.05f * decay
                    rotDeg += sin(effU * 31f) * 4.5f * decay
                }
                "spin" -> {
                    rotDeg += (1f - ease(effU, "ease_out")) * 180f * amp
                    scale *= (1f + effEnv * 0.18f * amp)
                }
            }
        }
        for (anim in plan.comboAnimations) {
            val end = anim.startMs + anim.durationMs
            if (timeMs in anim.startMs..end) {
                val u = ((timeMs - anim.startMs).toFloat() / anim.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val env = maxOf(sin(u * PI).toFloat(), if (u < 0.08f) 0.55f else 0f).coerceIn(0f, 1f)
                val rawAnimInt = UniversalKeyframeEngine.resolveComboAnimIntensity(anim, timeMs)
                val amp = (if (rawAnimInt > 1.0f) rawAnimInt / 100f else rawAnimInt).coerceIn(0.05f, 1.0f)
                if (anim.compoundSteps.isNotEmpty()) {
                    for (step in anim.compoundSteps) {
                        val sStart = anim.startMs + step.offsetMs.coerceAtLeast(0L)
                        val sDur = if (step.durationMs > 0L) step.durationMs else anim.durationMs
                        if (timeMs in sStart..(sStart + sDur)) {
                            val su = ((timeMs - sStart).toFloat() / sDur.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            val sEnv = maxOf(sin(su * PI).toFloat(), if (su < 0.08f) 0.55f else 0f).coerceIn(0f, 1f)
                            val sBase = if (step.intensity > 1f) step.intensity / 100f else step.intensity
                            evalSingleCombo(step.type, su, sEnv, (sBase * amp / 0.75f).coerceIn(0.05f, 1.2f), anim.phase)
                        }
                    }
                } else {
                    evalSingleCombo(anim.type, u, env, amp, anim.phase)
                }
            }
        }

        // 3. Visual Effects & CapCut v2 Shaders
        var rgbSplit = 0f
        var glitch = 0f
        var defocus = 0f
        var invertFlash = 0f
        var ghostEcho = 0f
        var stretchReveal = 0f
        var crtBars = 0f
        var toonShade = 0f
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
        var halftone = 0f
        var starfield = 0f
        var redLightLeak = 0f
        var filmstripRoll = 0f
        var filmstripProgress = 0f

        val expandedVisuals = ArrayList<com.neurasamu.build.neura_dub.model.EffectsVisualItem>(plan.visualEffects.size + 4)
        for (fx in plan.visualEffects) {
            if (fx.compoundLayers.isNotEmpty()) {
                val parentScale = (fx.intensity / 65f).coerceIn(0.25f, 1.8f)
                for (sub in fx.compoundLayers) {
                    val sStart = fx.startMs + sub.offsetMs.coerceAtLeast(0L)
                    val sDur = if (sub.durationMs > 0L) sub.durationMs.coerceAtMost((fx.durationMs - sub.offsetMs).coerceAtLeast(150L)) else fx.durationMs
                    expandedVisuals += fx.copy(
                        type = sub.type,
                        startMs = sStart,
                        durationMs = sDur,
                        intensity = (sub.intensity * parentScale).coerceIn(5f, 100f),
                        speed = sub.speed,
                        colorHex = sub.colorHex,
                        angleDeg = sub.angleDeg,
                        xAmp = sub.xAmp,
                        yAmp = sub.yAmp,
                        sliceSize = sub.sliceSize,
                        rgbOffset = sub.rgbOffset,
                        compoundLayers = emptyList()
                    )
                }
            } else {
                expandedVisuals += fx
            }
        }

        for (fx in expandedVisuals) {
            val end = fx.startMs + fx.durationMs
            if (timeMs in fx.startMs..end) {
                val u = ((timeMs - fx.startMs).toFloat() / fx.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val amp = (UniversalKeyframeEngine.resolveVisualFxIntensity(fx, timeMs) / 100f).coerceIn(0f, 1f)
                val env = if (fx.durationMs <= 600L) (1f - u * 0.85f) else (minOf(0.70f + u * 3.0f, (1f - u) * 4.5f + 0.15f, 1f)).coerceIn(0f, 1f)
                val freq = fx.speed.coerceIn(0.2f, 10.0f)

                when (fx.type) {
                    "shake" -> {
                        val f = tSec * 38f * freq
                        panX += sin(f) * 0.042f * amp * env * fx.xAmp.coerceIn(0f, 3f)
                        panY += cos(f * 1.31f) * 0.036f * amp * env * fx.yAmp.coerceIn(0f, 3f)
                        val maxAxis = maxOf(fx.xAmp, fx.yAmp).coerceIn(0.3f, 2.2f)
                        scale *= (1f + 0.06f * amp * env * maxAxis)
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
                    "defocus" -> defocus = maxOf(defocus, amp * env)
                    "blur_in" -> defocus = maxOf(defocus, amp * (1f - ease(u, "ease_out")))
                    "blur_out" -> defocus = maxOf(defocus, amp * ease(u, "ease_in"))
                    "invert_flash" -> invertFlash = maxOf(invertFlash, amp * (1f - u).pow(1.3f))
                    "ghost_echo" -> ghostEcho = maxOf(ghostEcho, amp * sin(u * PI).toFloat().coerceIn(0f, 1f))
                    "stretch_reveal" -> stretchReveal = maxOf(stretchReveal, amp * sin(u * PI).toFloat().coerceIn(0f, 1f))
                    "crt_bars" -> crtBars = maxOf(crtBars, amp * env)
                    "toon_shade" -> toonShade = maxOf(toonShade, amp)
                    "rgb_split" -> {
                        rgbSplit = maxOf(rgbSplit, amp * env)
                        rgbOffsetMul = maxOf(rgbOffsetMul, fx.rgbOffset.coerceIn(0.2f, 3f))
                    }
                    "glitch" -> {
                        glitch = maxOf(glitch, amp * env)
                        rgbSplit = maxOf(rgbSplit, amp * env * 0.6f)
                        glitchSliceScale = fx.sliceSize.coerceIn(0.25f, 4f)
                        rgbOffsetMul = maxOf(rgbOffsetMul, fx.rgbOffset.coerceIn(0.2f, 3f))
                    }
                    "radial_blur" -> radialBlur = maxOf(radialBlur, amp * env)
                    "motion_blur" -> {
                        val v = amp * env
                        if (v >= motionBlur) {
                            motionBlur = v
                            motionBlurAngleRad = (fx.angleDeg * PI / 180.0).toFloat()
                        }
                    }
                    "bloom", "smooth_bloom" -> bloom = maxOf(bloom, amp * env)
                    "lens_flare" -> lensFlare = maxOf(lensFlare, amp * env)
                    "vhs" -> vhs = maxOf(vhs, amp)
                    "ripple" -> ripple = maxOf(ripple, amp)
                    "embers" -> embers = maxOf(embers, amp)
                    "dust" -> dust = maxOf(dust, amp)
                    "rain" -> rain = maxOf(rain, amp)
                    "snow" -> snow = maxOf(snow, amp)
                    "halftone", "dot_grid" -> halftone = maxOf(halftone, amp)
                    "starfield", "speed_lines" -> starfield = maxOf(starfield, amp)
                    "red_light_leak" -> redLightLeak = maxOf(redLightLeak, amp * env)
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
                    "blur_transition" -> {
                        defocus = maxOf(defocus, peak * 0.95f)
                    }
                    "invert_cut" -> {
                        invertFlash = maxOf(invertFlash, peak)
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
                    "filmstrip_roll" -> {
                        val dir = if (u < 0.5f) -u * 2f else (1f - u) * 2f
                        panY += dir * 0.65f * tr.intensity
                        motionBlur = maxOf(motionBlur, peak * 0.55f)
                        filmstripRoll = maxOf(filmstripRoll, peak)
                        filmstripProgress = u
                    }
                    "red_light_leak" -> {
                        redLightLeak = maxOf(redLightLeak, peak)
                        flashAlpha = maxOf(flashAlpha, peak * 0.35f)
                    }
                    else -> {
                        val customSpec = if (tr.type.startsWith("custom") || tr.customJson.isNotBlank()) {
                            CustomTransitionEngine.resolveForEval(tr.type, tr.customJson)
                        } else null
                        if (customSpec != null) {
                            val eu = ease(u, customSpec.easing, customSpec.cubicBezier).coerceIn(0f, 1f)
                            val cPeak = sin(eu * PI).toFloat().coerceIn(0f, 1f) * tr.intensity * customSpec.intensity
                            val biDir = if (eu < 0.5f) -eu * 2f else (1f - eu) * 2f
                            if (customSpec.zoomPeak != 0f) {
                                scale *= (1f + customSpec.zoomPeak * cPeak).coerceIn(0.2f, 4.0f)
                            }
                            if (customSpec.panX != 0f) panX += biDir * customSpec.panX * tr.intensity
                            if (customSpec.panY != 0f) panY += biDir * customSpec.panY * tr.intensity
                            if (customSpec.rotationDeg != 0f) rotDeg += biDir * customSpec.rotationDeg * tr.intensity
                            if (customSpec.tiltXDeg != 0f) tiltDeg += biDir * customSpec.tiltXDeg * tr.intensity
                            if (customSpec.rotateYDeg != 0f) rotateYDeg += biDir * customSpec.rotateYDeg * tr.intensity
                            if (customSpec.shakeAmp > 0.01f) {
                                val phase = eu * 28.0
                                panX += sin(phase).toFloat() * 0.045f * customSpec.shakeAmp * cPeak
                                panY += kotlin.math.cos(phase * 1.3).toFloat() * 0.045f * customSpec.shakeAmp * cPeak
                                rotDeg += sin(phase * 0.85).toFloat() * 5.5f * customSpec.shakeAmp * cPeak
                            }
                            if (customSpec.motionBlur > 0.01f) motionBlur = maxOf(motionBlur, cPeak * customSpec.motionBlur)
                            if (customSpec.radialBlur > 0.01f) radialBlur = maxOf(radialBlur, cPeak * customSpec.radialBlur)
                            if (customSpec.defocus > 0.01f) defocus = maxOf(defocus, cPeak * customSpec.defocus)
                            if (customSpec.rgbSplit > 0.01f) rgbSplit = maxOf(rgbSplit, cPeak * customSpec.rgbSplit)
                            if (customSpec.glitch > 0.01f) glitch = maxOf(glitch, cPeak * customSpec.glitch)
                            if (customSpec.flashAlpha > 0.01f) {
                                val fa = cPeak * customSpec.flashAlpha
                                if (fa > flashAlpha) {
                                    flashAlpha = fa
                                    flashColor = customSpec.flashColorHex.toInt()
                                }
                            }
                            if (customSpec.invertFlash > 0.01f) invertFlash = maxOf(invertFlash, cPeak * customSpec.invertFlash)
                            if (customSpec.lightLeak > 0.01f) lightLeak = maxOf(lightLeak, cPeak * customSpec.lightLeak)
                            if (customSpec.redLightLeak > 0.01f) redLightLeak = maxOf(redLightLeak, cPeak * customSpec.redLightLeak)
                            if (customSpec.lumaFade > 0.01f) lumaFade = maxOf(lumaFade, cPeak * customSpec.lumaFade)
                            if (customSpec.bloom > 0.01f) bloom = maxOf(bloom, cPeak * customSpec.bloom)
                            if (customSpec.ripple > 0.01f) ripple = maxOf(ripple, cPeak * customSpec.ripple)
                        }
                    }
                }
            }
        }

        // 5. Cutout background blur boost when a Cutout Reveal is active
        for (cut in plan.cutoutReveals) {
            if (timeMs in cut.startMs..(cut.startMs + cut.durationMs) && cut.bgBlur > 0.01f) {
                defocus = maxOf(defocus, cut.bgBlur * 0.75f)
            }
        }

        // 6. Global + Time-Ranged Adjustment Layers & Subject FX Layers
        val cg = plan.colorGrade
        var fade = if (cg.enabled) cg.fade else 0f
        var grain = if (cg.enabled) cg.grain else 0f
        var tint = if (cg.enabled) cg.tint else 0f

        var adjBrightness = 0f
        var adjContrastMul = 1f
        var adjSaturationMul = 1f
        var adjWarmth = 0f
        var adjHighlight = 0f
        var adjShadow = 0f
        var adjVignette = 0f
        var adjSharpen = 0f
        var hasAdjLayer = false
        var hueShift = 0f
        var splitToneStrength = 0f
        var shadowTintR = 0f
        var shadowTintG = 0f
        var shadowTintB = 0f
        var highlightTintR = 0f
        var highlightTintG = 0f
        var highlightTintB = 0f

        for (al in plan.adjustmentLayers) {
            if (timeMs in al.startMs..(al.startMs + al.durationMs)) {
                val op = al.opacity.coerceIn(0f, 1f)
                if (op > 0.01f) {
                    hasAdjLayer = true
                    adjBrightness += (al.brightness * 0.45f + al.exposure * 0.35f) * op
                    adjContrastMul *= (1f + (al.contrast * 0.65f + al.clarity * 0.22f) * op).coerceIn(0.3f, 2.2f)
                    val satDelta = (al.saturation * 1.0f + al.vibrance * 0.45f) * op
                    adjSaturationMul *= (1f + satDelta).coerceIn(0f, 2.4f)
                    if (al.selectiveColorMode == "bw") {
                        adjSaturationMul *= (1f - op)
                    } else if (al.selectiveColorMode == "bw_red" || al.selectiveColorMode == "bw_blue" || al.selectiveColorMode == "bw_gold") {
                        adjSaturationMul *= (1f - op * 0.72f)
                        adjContrastMul *= (1f + op * 0.18f)
                    }
                    adjWarmth += al.temperature * op
                    adjHighlight += al.highlights * op
                    adjShadow += al.shadows * op
                    adjVignette = maxOf(adjVignette, al.vignette * op)
                    adjSharpen = maxOf(adjSharpen, (al.sharpen + al.clarity * 0.4f) * op)
                    fade = maxOf(fade, al.fade * op)
                    grain = maxOf(grain, al.grain * op)
                    tint += al.tint * op
                    hueShift += al.hueShift * op
                    val stStr = al.splitToneStrength.coerceIn(0f, 1f) * op
                    if (stStr > 0.005f) {
                        if (stStr >= splitToneStrength) {
                            splitToneStrength = stStr
                            if (al.shadowColorHex != 0L) {
                                val sc = al.shadowColorHex.toInt()
                                shadowTintR = android.graphics.Color.red(sc) / 255f
                                shadowTintG = android.graphics.Color.green(sc) / 255f
                                shadowTintB = android.graphics.Color.blue(sc) / 255f
                            }
                            if (al.highlightColorHex != 0L) {
                                val hc = al.highlightColorHex.toInt()
                                highlightTintR = android.graphics.Color.red(hc) / 255f
                                highlightTintG = android.graphics.Color.green(hc) / 255f
                                highlightTintB = android.graphics.Color.blue(hc) / 255f
                            }
                        }
                    }
                }
            }
        }

        val sf = plan.subjectFx
        var bgBlur = if (sf.enabled) sf.bgBlur else 0f
        var darkSpotlight = if (sf.enabled) sf.darkSpotlight else 0f
        var neonOutline = if (sf.enabled) sf.neonOutline else 0f
        var subjectGlow = if (sf.enabled) sf.subjectGlow else 0f
        var nc = sf.neonColorHex.toInt()
        for (sl in plan.subjectFxLayers) {
            if (timeMs in sl.startMs..(sl.startMs + sl.durationMs)) {
                bgBlur = maxOf(bgBlur, sl.bgBlur)
                darkSpotlight = maxOf(darkSpotlight, sl.darkSpotlight)
                if (sl.neonOutline > neonOutline) {
                    neonOutline = sl.neonOutline
                    nc = sl.neonColorHex.toInt()
                }
                subjectGlow = maxOf(subjectGlow, sl.subjectGlow)
            }
        }
        // Also evaluate Subject FX embedded inside Single-Clip Compound Effects!
        for (fx in plan.visualEffects) {
            if (timeMs in fx.startMs..(fx.startMs + fx.durationMs)) {
                val pMul = (fx.intensity / 65f).coerceIn(0.25f, 1.5f)
                for (sl in fx.compoundSubjectFx) {
                    bgBlur = maxOf(bgBlur, (sl.bgBlur * pMul).coerceIn(0f, 1f))
                    darkSpotlight = maxOf(darkSpotlight, (sl.darkSpotlight * pMul).coerceIn(0f, 1f))
                    val no = (sl.neonOutline * pMul).coerceIn(0f, 1f)
                    if (no > neonOutline) {
                        neonOutline = no
                        nc = sl.neonColorHex.toInt()
                    }
                    subjectGlow = maxOf(subjectGlow, (sl.subjectGlow * pMul).coerceIn(0f, 1f))
                }
                // Mild GPU shader assist for Subject FX types even before mask finishes
                if (fx.scope == "subject" || OfflineCharacterFxEngine.isSubjectFxType(fx.type)) {
                    val a = (fx.intensity / 100f).coerceIn(0.1f, 1f)
                    when (fx.type) {
                        "subject_spotlight_pop" -> {
                            bgBlur = maxOf(bgBlur, a * 0.45f)
                            darkSpotlight = maxOf(darkSpotlight, a * 0.55f)
                        }
                        "subject_aura_glow" -> subjectGlow = maxOf(subjectGlow, a * 0.50f)
                        "subject_neon_outline", "subject_electric_rim" -> {
                            if (fx.subjectMaskPath.isNullOrBlank()) {
                                neonOutline = maxOf(neonOutline, a * 0.42f)
                                nc = fx.colorHex.toInt()
                            }
                        }
                        "subject_clone_echo" -> {
                            if (fx.subjectMaskPath.isNullOrBlank()) {
                                ghostEcho = maxOf(ghostEcho, a * 0.35f)
                            }
                        }
                        "subject_holo_scan" -> {
                            if (fx.subjectMaskPath.isNullOrBlank()) {
                                subjectGlow = maxOf(subjectGlow, a * 0.36f)
                                neonOutline = maxOf(neonOutline, a * 0.28f)
                                nc = fx.colorHex.toInt()
                            }
                        }
                    }
                }
            }
        }
        // Camera-Linked Auto Velocity Motion Blur (opt-in via plan.autoMotionBlur)
        var spinBlur = 0f
        if (plan.autoMotionBlur && (plan.cameraKeyframes.size >= 2 || plan.comboAnimations.isNotEmpty())) {
            val dtMs = 8L // 120fps temporal sampling
            val tPrev = (timeMs - dtMs).coerceAtLeast(0L)
            val tNext = timeMs + dtMs
            val spanSec = ((tNext - tPrev).coerceAtLeast(1L) / 1000f)
            val prevCam = evaluateCameraTransformOnly(plan, tPrev)
            val nextCam = evaluateCameraTransformOnly(plan, tNext)
            val shutterMul = (plan.shutterAngle / 180f).coerceIn(0.1f, 2.2f)

            val vPanX = (nextCam[1] - prevCam[1]) / spanSec
            val vPanY = (nextCam[2] - prevCam[2]) / spanSec
            val panSpeed = kotlin.math.hypot(vPanX.toDouble(), vPanY.toDouble()).toFloat()
            if (panSpeed > 0.14f) {
                val autoDir = ((panSpeed - 0.10f) * 0.36f * shutterMul).coerceIn(0f, 1f)
                if (autoDir > motionBlur) {
                    motionBlur = autoDir
                    motionBlurAngleRad = kotlin.math.atan2(vPanY.toDouble(), vPanX.toDouble()).toFloat()
                }
            }
            val vScale = abs(nextCam[0] - prevCam[0]) / (spanSec * scale.coerceAtLeast(0.25f))
            if (vScale > 0.18f) {
                val autoRad = ((vScale - 0.14f) * 0.34f * shutterMul).coerceIn(0f, 1f)
                radialBlur = maxOf(radialBlur, autoRad)
            }
            val vRot = abs(nextCam[3] - prevCam[3]) / spanSec
            if (vRot > 18f) {
                val autoSpin = ((vRot - 14f) / 380f * shutterMul).coerceIn(0f, 1f)
                spinBlur = maxOf(spinBlur, autoSpin)
            }
        }

        val neonR = ((nc ushr 16) and 0xFF) / 255f
        val neonG = ((nc ushr 8) and 0xFF) / 255f
        val neonB = (nc and 0xFF) / 255f

        return FrameEffectEval(
            hasAnyEffect = true,
            scale = scale.coerceIn(0.1f, 5.0f),
            panX = panX.coerceIn(-1.6f, 1.6f),
            panY = panY.coerceIn(-1.6f, 1.6f),
            rotationDeg = rotDeg.coerceIn(-360f, 360f),
            tiltDeg = tiltDeg.coerceIn(-75f, 75f),
            rotateYDeg = rotateYDeg.coerceIn(-75f, 75f),
            perspectiveFov = perspectiveFov.coerceIn(20f, 110f),
            rgbSplit = rgbSplit.coerceIn(0f, 1f),
            glitch = glitch.coerceIn(0f, 1f),
            radialBlur = radialBlur.coerceIn(0f, 1f),
            motionBlur = motionBlur.coerceIn(0f, 1f),
            motionBlurAngleRad = motionBlurAngleRad,
            spinBlur = spinBlur.coerceIn(0f, 1f),
            motionTile = plan.motionTile,
            motionTileMirror = plan.motionTileMirror,
            glitchSliceScale = glitchSliceScale.coerceIn(0.25f, 4f),
            rgbOffsetMul = rgbOffsetMul.coerceIn(0.2f, 3f),
            defocus = defocus.coerceIn(0f, 1f),
            invertFlash = invertFlash.coerceIn(0f, 1f),
            ghostEcho = ghostEcho.coerceIn(0f, 1f),
            stretchReveal = stretchReveal.coerceIn(0f, 1f),
            crtBars = crtBars.coerceIn(0f, 1f),
            toonShade = toonShade.coerceIn(0f, 1f),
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
            halftone = halftone.coerceIn(0f, 1f),
            starfield = starfield.coerceIn(0f, 1f),
            redLightLeak = redLightLeak.coerceIn(0f, 1f),
            filmstripRoll = filmstripRoll.coerceIn(0f, 1f),
            filmstripProgress = filmstripProgress.coerceIn(0f, 1f),
            adjBrightness = adjBrightness.coerceIn(-0.6f, 0.6f),
            adjContrastMul = adjContrastMul.coerceIn(0.35f, 2.2f),
            adjSaturationMul = adjSaturationMul.coerceIn(0f, 2.4f),
            adjWarmth = adjWarmth.coerceIn(-1f, 1f),
            adjHighlight = adjHighlight.coerceIn(-1f, 1f),
            adjShadow = adjShadow.coerceIn(-1f, 1f),
            adjVignette = adjVignette.coerceIn(0f, 1f),
            adjSharpen = adjSharpen.coerceIn(0f, 1f),
            hueShift = hueShift.coerceIn(-1f, 1f),
            splitToneStrength = splitToneStrength.coerceIn(0f, 1f),
            shadowTintR = shadowTintR,
            shadowTintG = shadowTintG,
            shadowTintB = shadowTintB,
            highlightTintR = highlightTintR,
            highlightTintG = highlightTintG,
            highlightTintB = highlightTintB,
            hasAdjLayer = hasAdjLayer,
            timeSec = tSec
        )
    }

    /**
     * Unified overlay pass: Collage Cards -> Subject Cutout Reveals -> Particles -> Motion Graphics -> Flash.
     * Shared 1:1 between Live Preview and MP4 Export.
     */
    fun collectActiveBlendedOverlays(
        plan: CompiledEffectsPlan?,
        globalTimeMs: Long
    ): List<com.neurasamu.build.neura_dub.model.EffectsOverlayLayer> {
        if (plan == null) return emptyList()
        val out = ArrayList<com.neurasamu.build.neura_dub.model.EffectsOverlayLayer>()
        for (layer in plan.overlayLayers) {
            if (GpuBlendModeEngine.isTrueBlend(layer.blendMode) && globalTimeMs in layer.startMs..(layer.startMs + layer.durationMs)) {
                out += layer
            }
        }
        for (fx in plan.visualEffects) {
            if (fx.compoundOverlays.isNotEmpty() && globalTimeMs in fx.startMs..(fx.startMs + fx.durationMs)) {
                val pScale = (fx.intensity / 65f).coerceIn(0.25f, 1.5f)
                for (ov in fx.compoundOverlays) {
                    if (GpuBlendModeEngine.isTrueBlend(ov.blendMode)) {
                        out += ov.copy(
                            startMs = fx.startMs,
                            durationMs = fx.durationMs,
                            opacity = (ov.opacity * pScale).coerceIn(0.05f, 1f)
                        )
                    }
                }
            }
        }
        return out
    }

    fun drawEffectsCanvasOverlay(
        canvas: Canvas,
        eval: FrameEffectEval,
        w: Float,
        h: Float,
        plan: CompiledEffectsPlan? = null,
        globalTimeMs: Long = (eval.timeSec * 1000f).toLong(),
        behindTextClips: List<TextClipItem> = emptyList(),
        skipBlendedOverlays: Boolean = false
    ) {
        val prePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val tPre = eval.timeSec

        // 0A. Starfield / Speed-Lines Backdrop (renders under cutouts for viral intro look)
        if (eval.starfield > 0.01f) {
            val bgAlpha = (235 * eval.starfield).roundToInt().coerceIn(20, 245)
            prePaint.style = Paint.Style.FILL
            prePaint.color = Color.argb(bgAlpha, 4, 5, 10)
            canvas.drawRect(0f, 0f, w, h, prePaint)

            val cx = w * 0.5f
            val cy = h * 0.5f
            val maxR = maxOf(w, h) * 0.78f
            val starCount = (45 + (eval.starfield * 65f).roundToInt()).coerceAtMost(110)
            prePaint.style = Paint.Style.STROKE
            prePaint.strokeCap = Paint.Cap.ROUND
            for (i in 0 until starCount) {
                val angle = ((i * 2.39996f) % (2f * PI.toFloat()))
                val speed = 0.45f + (i % 7) * 0.14f
                val prog = ((i * 0.173f + tPre * speed) % 1f)
                val r0 = maxR * (prog * prog) * 0.85f
                val r1 = maxR * ((prog + 0.08f).coerceAtMost(1f).let { it * it })
                val x0 = cx + cos(angle) * r0
                val y0 = cy + sin(angle) * r0
                val x1 = cx + cos(angle) * r1
                val y1 = cy + sin(angle) * r1
                val sAlpha = ((140 + (prog * 115f)) * eval.starfield).roundToInt().coerceIn(30, 255)
                prePaint.strokeWidth = (1.2f + prog * 2.6f) * (w / 720f).coerceAtLeast(0.7f)
                prePaint.color = Color.argb(sAlpha, 235, 242, 255)
                canvas.drawLine(x0, y0, x1, y1, prePaint)
            }
        }

        // 0B. Halftone Dot-Matrix Grid (renders between background & foreground cutouts)
        if (eval.halftone > 0.01f) {
            val step = (w / 26f).coerceIn(14f, 44f)
            val dotR = (step * 0.24f * (0.65f + 0.35f * eval.halftone)).coerceAtLeast(2.2f)
            val dAlpha = (155 * eval.halftone).roundToInt().coerceIn(20, 190)
            prePaint.style = Paint.Style.FILL
            prePaint.color = Color.argb(dAlpha, 12, 12, 16)
            var y = step * 0.5f
            var rowIdx = 0
            while (y < h) {
                var x = if (rowIdx % 2 == 0) step * 0.5f else step
                while (x < w) {
                    canvas.drawCircle(x, y, dotR, prePaint)
                    x += step
                }
                y += step * 0.88f
                rowIdx++
            }
        }

        // 0C. Multi-Photo Collage PIP Cards -> Depth Text (behind_subject) -> AI Subject Cutout Reveals
        if (plan != null) {
            CapCutLayerRenderer.drawCollagesOnly(canvas, plan, globalTimeMs, w, h)
        }
        if (behindTextClips.isNotEmpty()) {
            for (tc in behindTextClips) {
                TextClipRenderer.drawTextClip(
                    canvas = canvas,
                    clip = tc,
                    stageWidth = w,
                    stageHeight = h,
                    globalTimeMs = globalTimeMs
                )
            }
        }
        if (plan != null) {
            CapCutLayerRenderer.drawCutoutsOnly(canvas, plan, globalTimeMs, w, h)
        }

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

        // 5. Procedural Motion Graphics, Offline Character Subject FX & Single-Clip Compound Overlays
        if (plan != null) {
            CapCutLayerRenderer.drawMotionGraphics(canvas, plan, globalTimeMs, w, h)
            ProceduralOverlayRenderer.drawOverlayLayers(canvas, plan, globalTimeMs, w, h, skipBlended = skipBlendedOverlays)
            // Draw any overlays & Subject FX embedded inside Single-Clip Compound visualEffects
            val embeddedOverlays = ArrayList<com.neurasamu.build.neura_dub.model.EffectsOverlayLayer>()
            for (fx in plan.visualEffects) {
                if (globalTimeMs in fx.startMs..(fx.startMs + fx.durationMs)) {
                    if (fx.scope == "subject" || OfflineCharacterFxEngine.isSubjectFxType(fx.type)) {
                        OfflineCharacterFxEngine.drawSubjectFxOverlay(canvas, fx, globalTimeMs, w, h)
                    }
                    if (fx.compoundOverlays.isNotEmpty()) {
                        val pScale = (fx.intensity / 65f).coerceIn(0.25f, 1.5f)
                        for (ov in fx.compoundOverlays) {
                            embeddedOverlays += ov.copy(
                                startMs = fx.startMs,
                                durationMs = fx.durationMs,
                                opacity = (ov.opacity * pScale).coerceIn(0.05f, 1f)
                            )
                        }
                    }
                }
            }
            if (embeddedOverlays.isNotEmpty()) {
                ProceduralOverlayRenderer.drawOverlayLayers(
                    canvas = canvas,
                    plan = plan.copy(overlayLayers = embeddedOverlays),
                    globalTimeMs = globalTimeMs,
                    w = w,
                    h = h,
                    skipBlended = skipBlendedOverlays
                )
            }
            ParametricMaskRenderer.drawMaskLayers(canvas, plan, globalTimeMs, w, h)
        }

        // 6. Subtle VHS Horizontal Scanlines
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

        // 7. Warm Light Leak Transition Wash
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

        // 7B. Viral Crimson Red Light Leak Flash
        if (eval.redLightLeak > 0.01f) {
            val gradRed = RadialGradient(
                w * 0.18f,
                h * 0.28f,
                maxOf(w, h) * 0.95f,
                intArrayOf(
                    Color.argb((220 * eval.redLightLeak).roundToInt().coerceIn(0, 235), 255, 36, 48),
                    Color.argb((140 * eval.redLightLeak).roundToInt().coerceIn(0, 175), 185, 12, 24),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL
            paint.shader = gradRed
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        // 7C. Vertical Filmstrip Roll Cinematic Bar
        if (eval.filmstripRoll > 0.01f) {
            val barH = h * 0.11f
            val barY = ((1f - eval.filmstripProgress) * (h + barH)) - barH
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((245 * eval.filmstripRoll).roundToInt().coerceIn(40, 255), 8, 8, 10)
            canvas.drawRect(0f, barY, w, barY + barH, paint)
            // Subtle sprocket perforations along top/bottom of filmstrip bar
            paint.color = Color.argb((130 * eval.filmstripRoll).roundToInt().coerceIn(20, 160), 230, 230, 235)
            val notchW = w * 0.045f
            val notchH = barH * 0.18f
            val gap = w * 0.09f
            var nx = gap * 0.4f
            while (nx < w - notchW) {
                canvas.drawRect(nx, barY + barH * 0.14f, nx + notchW, barY + barH * 0.14f + notchH, paint)
                canvas.drawRect(nx, barY + barH * 0.68f, nx + notchW, barY + barH * 0.68f + notchH, paint)
                nx += gap
            }
        }

        // 8. Optical Lens Flare Streak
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

        // 9. Luma Fade / Cross-Dissolve Dip
        if (eval.lumaFade > 0.01f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((235 * eval.lumaFade).roundToInt().coerceIn(0, 240), 0, 0, 0)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // 10. Beat Flash / Strobe Overlay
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
     * Unified AGSL RuntimeShader v2 (Android 13+ / API 33+) combining Adjust sliders +
     * CapCut Pro GPU FX (Defocus Focus Pull, Invert Flash, Ghost Echo, Stretch Reveal,
     * CRT Bars, Cartoon Toon Shade, RGB Split, Glitch, Radial Blur, Bloom, Ripple,
     * Fade, Film Grain, Tint, Subject BG Blur, Spotlight, Sobel Neon Outline).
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
        uniform float uMotionBlur;
        uniform float uMotionBlurAngle;
        uniform float uSpinBlur;
        uniform float uMotionTile;
        uniform float uMotionTileMirror;
        uniform float2 uMtScale;
        uniform float2 uMtPanPx;
        uniform float uMtRotCos;
        uniform float uMtRotSin;
        uniform float2 uMtFlip;
        uniform float uGlitchSlice;
        uniform float uRgbOffset;
        uniform float uDefocus;
        uniform float uInvert;
        uniform float uGhostEcho;
        uniform float uStretch;
        uniform float uCrtBars;
        uniform float uToonShade;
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
        uniform float uHueShift;
        uniform float uSplitTone;
        uniform float3 uShadowTint;
        uniform float3 uHighlightTint;

        float hash12(float2 p) {
            float3 p3 = fract(float3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        float2 foldTileCoord(float2 c, float2 res) {
            if (uMotionTile > 0.5) {
                float2 u = c / res;
                if (uMotionTileMirror > 0.5) {
                    float2 m = u - 2.0 * floor(u * 0.5);
                    u = 1.0 - abs(m - 1.0);
                } else {
                    u = fract(u);
                }
                return clamp(u, float2(0.001), float2(0.999)) * res;
            }
            return clamp(c, float2(0.0), res);
        }

        half4 main(float2 coord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = coord / res;
            float2 sampleCoord = coord;
            if (uMotionTile > 0.5) {
                float2 p = coord - res * 0.5 - uMtPanPx;
                float2 pr = float2(p.x * uMtRotCos + p.y * uMtRotSin, -p.x * uMtRotSin + p.y * uMtRotCos);
                float sx = max(abs(uMtScale.x), 0.001) * ((uMtFlip.x < 0.0) ? -1.0 : 1.0);
                float sy = max(abs(uMtScale.y), 0.001) * ((uMtFlip.y < 0.0) ? -1.0 : 1.0);
                float2 unscaled = float2(pr.x / sx, pr.y / sy);
                sampleCoord = unscaled + res * 0.5;
            }

            // 1. Horizontal Stretch / Wave Reveal
            if (uStretch > 0.005) {
                float sWave = sin(uv.y * 16.0 + uTime * 14.0) * uStretch * res.x * 0.065;
                sampleCoord.x = mix(sampleCoord.x, res.x * 0.5 + (sampleCoord.x - res.x * 0.5) * (1.0 - uStretch * 0.35), uStretch) + sWave;
            }

            // 2. Ripple distortion
            if (uRipple > 0.005) {
                float2 d = uv - float2(0.5, 0.5);
                float dist = length(d);
                float wave = sin(dist * 34.0 - uTime * 7.5) * uRipple * 10.0;
                sampleCoord += normalize(d + float2(0.0001)) * wave;
            }

            // 3. Glitch horizontal tear
            if (uGlitch > 0.005) {
                float band = floor(uv.y * (22.0 / clamp(uGlitchSlice, 0.25, 4.0)) + floor(uTime * 18.0));
                float rnd = hash12(float2(band, floor(uTime * 24.0)));
                if (rnd > (1.0 - uGlitch * 0.55)) {
                    sampleCoord.x += (rnd - 0.5) * res.x * 0.09 * uGlitch;
                }
            }

            // 4. Vertical CRT Pixel Columns Glitch
            if (uCrtBars > 0.005) {
                float col = floor(uv.x * 46.0);
                float cr = hash12(float2(col, floor(uTime * 20.0)));
                if (cr > (1.0 - uCrtBars * 0.65)) {
                    sampleCoord.y += (cr - 0.5) * res.y * 0.14 * uCrtBars;
                }
            }

            float4 base = content.eval(foldTileCoord(sampleCoord, res));
            float3 rgb = base.rgb;

            // 5. Defocus / Gaussian Focus-Pull Blur (9-tap ring)
            if (uDefocus > 0.005) {
                float rad = uDefocus * min(res.x, res.y) * 0.018;
                float3 acc = rgb * 0.20;
                acc += content.eval(clamp(sampleCoord + float2(rad, 0.0), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord - float2(rad, 0.0), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord + float2(0.0, rad), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord - float2(0.0, rad), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord + float2(rad * 0.7, rad * 0.7), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord + float2(-rad * 0.7, rad * 0.7), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord + float2(rad * 0.7, -rad * 0.7), float2(0.0), res)).rgb * 0.10;
                acc += content.eval(clamp(sampleCoord + float2(-rad * 0.7, -rad * 0.7), float2(0.0), res)).rgb * 0.10;
                rgb = acc;
            }

            // 6. Chromatic Aberration / RGB Split
            if (uRgbSplit > 0.005 || uCrtBars > 0.05) {
                float off = max(uRgbSplit, uCrtBars * 0.7) * res.x * 0.016 * clamp(uRgbOffset, 0.2, 3.0);
                float rS = content.eval(clamp(sampleCoord + float2(off, 0.0), float2(0.0), res)).r;
                float bS = content.eval(clamp(sampleCoord - float2(off, 0.0), float2(0.0), res)).b;
                rgb = float3(rS, rgb.g, bS);
            }

            // 7. Ghost / Double-Exposure Zoom Echo
            if (uGhostEcho > 0.005) {
                float2 ghostCoord = res * 0.5 + (sampleCoord - res * 0.5) * (1.0 - uGhostEcho * 0.16);
                float3 ghostRgb = content.eval(clamp(ghostCoord, float2(0.0), res)).rgb;
                rgb = mix(rgb, max(rgb, ghostRgb), uGhostEcho * 0.62);
            }

            // 8. Radial Zoom Blur
            if (uRadialBlur > 0.005) {
                float2 dir = (sampleCoord - res * 0.5) * (uRadialBlur * 0.045);
                float3 acc = rgb;
                acc += content.eval(clamp(sampleCoord - dir, float2(0.0), res)).rgb;
                acc += content.eval(clamp(sampleCoord - dir * 2.0, float2(0.0), res)).rgb;
                acc += content.eval(clamp(sampleCoord + dir, float2(0.0), res)).rgb;
                rgb = acc * 0.25;
            }

            // 8B. Directional Motion Blur (angle_deg or camera pan velocity)
            if (uMotionBlur > 0.005) {
                float2 mDir = float2(cos(uMotionBlurAngle), sin(uMotionBlurAngle)) * (uMotionBlur * min(res.x, res.y) * 0.024);
                float3 mAcc = rgb * 0.28;
                mAcc += content.eval(foldTileCoord(sampleCoord + mDir, res)).rgb * 0.20;
                mAcc += content.eval(foldTileCoord(sampleCoord - mDir, res)).rgb * 0.20;
                mAcc += content.eval(foldTileCoord(sampleCoord + mDir * 2.0, res)).rgb * 0.16;
                mAcc += content.eval(foldTileCoord(sampleCoord - mDir * 2.0, res)).rgb * 0.16;
                rgb = mAcc;
            }

            // 8C. Rotational Spin Motion Blur (camera spin velocity)
            if (uSpinBlur > 0.005) {
                float ang = uSpinBlur * 0.12;
                float2 rel = sampleCoord - res * 0.5;
                float c1 = cos(ang); float s1 = sin(ang);
                float c2 = cos(ang * 0.5); float s2 = sin(ang * 0.5);
                float2 r1 = float2(rel.x * c1 - rel.y * s1, rel.x * s1 + rel.y * c1) + res * 0.5;
                float2 r2 = float2(rel.x * c1 + rel.y * s1, -rel.x * s1 + rel.y * c1) + res * 0.5;
                float2 r3 = float2(rel.x * c2 - rel.y * s2, rel.x * s2 + rel.y * c2) + res * 0.5;
                float2 r4 = float2(rel.x * c2 + rel.y * s2, -rel.x * s2 + rel.y * c2) + res * 0.5;
                rgb = rgb * 0.28
                    + content.eval(foldTileCoord(r3, res)).rgb * 0.20
                    + content.eval(foldTileCoord(r4, res)).rgb * 0.20
                    + content.eval(foldTileCoord(r1, res)).rgb * 0.16
                    + content.eval(foldTileCoord(r2, res)).rgb * 0.16;
            }

            // 9. Subject Focus Radial Background Blur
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

            // 10. Real-Time Cartoon / Anime Cel-Shader (Toon Shade)
            if (uToonShade > 0.005) {
                float levels = mix(10.0, 4.5, uToonShade);
                float3 poster = floor(rgb * levels + 0.5) / levels;
                float3 cL = content.eval(clamp(sampleCoord - float2(1.8, 0.0), float2(0.0), res)).rgb;
                float3 cR = content.eval(clamp(sampleCoord + float2(1.8, 0.0), float2(0.0), res)).rgb;
                float3 cU = content.eval(clamp(sampleCoord - float2(0.0, 1.8), float2(0.0), res)).rgb;
                float3 cD = content.eval(clamp(sampleCoord + float2(0.0, 1.8), float2(0.0), res)).rgb;
                float ink = smoothstep(0.18, 0.48, length(cR - cL) + length(cD - cU));
                float3 toon = poster * (1.0 - ink * 0.78);
                rgb = mix(rgb, toon, uToonShade);
            }

            // 11. Sharpen
            if (uSharpen > 0.005) {
                float3 sBlur = (
                    content.eval(clamp(sampleCoord + float2(1.2, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(1.2, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(0.0, 1.2), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(0.0, 1.2), float2(0.0), res)).rgb
                ) * 0.25;
                rgb = clamp(rgb + (rgb - sBlur) * (uSharpen * 2.2), 0.0, 1.0);
            }

            // 12. Cinematic Soft-Knee Bloom (threshold=0.65, softness=0.80, dual-ring halo)
            if (uBloom > 0.005 || uSubjectGlow > 0.005) {
                float gAmt = max(uBloom, uSubjectGlow * (1.0 - smoothstep(0.25, 0.85, centerDist)));
                float r1 = 4.0 + gAmt * 4.0;
                float r2 = 9.0 + gAmt * 9.0;
                float3 ring1 = (
                    content.eval(clamp(sampleCoord + float2(r1, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(r1, 0.0), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(0.0, r1), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(0.0, r1), float2(0.0), res)).rgb
                ) * 0.25;
                float3 ring2 = (
                    content.eval(clamp(sampleCoord + float2(r2, r2 * 0.7), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord - float2(r2, r2 * 0.7), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(-r2 * 0.7, r2), float2(0.0), res)).rgb +
                    content.eval(clamp(sampleCoord + float2(r2 * 0.7, -r2), float2(0.0), res)).rgb
                ) * 0.25;
                float3 gBlur = ring1 * 0.60 + ring2 * 0.40;
                float luma = dot(gBlur, float3(0.299, 0.587, 0.114));
                float knee = smoothstep(0.32, 0.92, luma);
                float3 bright = max(gBlur - float3(0.38), float3(0.0)) * (0.45 + 0.55 * knee);
                rgb = clamp(rgb + bright * (gAmt * 1.45), 0.0, 1.0);
            }

            // 13. Sobel Neon Subject Outline Glow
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

            // 14. Standard Color Grading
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
            if (abs(uHueShift) > 0.005) {
                float hAng = uHueShift * 3.14159265;
                float cH = cos(hAng);
                float sH = sin(hAng);
                float3 k = float3(0.57735, 0.57735, 0.57735);
                rgb = clamp(rgb * cH + cross(k, rgb) * sH + k * dot(k, rgb) * (1.0 - cH), 0.0, 1.0);
            }
            if (uSplitTone > 0.005) {
                float lumST = dot(rgb, float3(0.2126, 0.7152, 0.0722));
                float shW = (1.0 - smoothstep(0.08, 0.58, lumST)) * uSplitTone * 0.55;
                float hiW = smoothstep(0.42, 0.92, lumST) * uSplitTone * 0.55;
                if (dot(uShadowTint, float3(1.0)) > 0.01) {
                    rgb = mix(rgb, rgb * (float3(0.55) + uShadowTint * 0.90) + uShadowTint * 0.18, shW);
                }
                if (dot(uHighlightTint, float3(1.0)) > 0.01) {
                    rgb = mix(rgb, rgb * (float3(0.55) + uHighlightTint * 0.90) + uHighlightTint * 0.18, hiW);
                }
                rgb = clamp(rgb, 0.0, 1.0);
            }
            float luma1 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            rgb = clamp(mix(float3(luma1), rgb, uSaturation), 0.0, 1.0);
            if (uFade > 0.005) {
                rgb = mix(rgb, float3(0.14, 0.14, 0.16), uFade * 0.42);
            }

            // 15. Invert / Negative Beat Flash
            if (uInvert > 0.005) {
                rgb = mix(rgb, float3(1.0) - rgb, uInvert);
            }

            // 16. Vignette + Dark Spotlight
            float vigAmt = clamp(uVignette + uSpotlight * 0.85, 0.0, 1.3);
            if (vigAmt > 0.005) {
                float vig = smoothstep(0.32, 1.12, centerDist);
                rgb *= (1.0 - vig * vigAmt * 0.78);
            }

            // 17. Film Grain
            if (uGrain > 0.005) {
                float n = (hash12(coord + float2(uTime * 137.0, uTime * 71.0)) - 0.5) * uGrain * 0.22;
                rgb = clamp(rgb + float3(n), 0.0, 1.0);
            }

            return half4(half3(clamp(rgb, 0.0, 1.0)), half(base.a));
        }
    """
}
