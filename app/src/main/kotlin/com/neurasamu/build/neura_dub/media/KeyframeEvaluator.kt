package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EasingPreset
import com.neurasamu.build.neura_dub.model.EvaluatedClipFrame
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.TimelineClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow

data class ActiveKeyframeSegment(
    val property: AnimatableProperty,
    val startKeyframe: Keyframe,
    val endKeyframe: Keyframe,
    val normalizedT: Float
)

/**
 * Universal Property-Agnostic Keyframe & Easing Math Engine.
 * Shared identically by 60fps real-time preview and final OpenGL HD/2K export.
 */
object KeyframeEvaluator {

    /**
     * Evaluates a normalized easing curve at [t] in [0f, 1f].
     * Guarantees exact boundary fidelity: f(0) = 0, f(1) = 1.
     * Supports overshoot/spring values > 1 or < 0 for BOUNCE_1/2/3 and CUSTOM_BEZIER.
     */
    fun evaluateEasing(curve: EasingCurve, t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val x = t.toDouble()
        return when (curve.preset) {
            EasingPreset.LINEAR -> t
            EasingPreset.EASE_IN_1 -> (x * x).toFloat() // Quadratic ease-in
            EasingPreset.EASE_IN_2 -> (x * x * x * x).toFloat() // Quartic ease-in
            EasingPreset.EASE_OUT_1 -> (1.0 - (1.0 - x).pow(3.0)).toFloat() // Cubic ease-out
            EasingPreset.EASE_OUT_2 -> (1.0 - (1.0 - x).pow(5.0)).toFloat() // Quintic ease-out
            EasingPreset.EASE_IN_OUT -> {
                if (x < 0.5) (4.0 * x * x * x).toFloat()
                else (1.0 - (-2.0 * x + 2.0).pow(3.0) / 2.0).toFloat()
            }
            EasingPreset.BOUNCE_1 -> dampedSpring(x, damping = 5.2, omega = 1.5 * PI)
            EasingPreset.BOUNCE_2 -> dampedSpring(x, damping = 4.2, omega = 2.5 * PI)
            EasingPreset.BOUNCE_3 -> dampedSpring(x, damping = 3.2, omega = 3.5 * PI)
            EasingPreset.CUSTOM_BEZIER -> solveCubicBezierY(
                xTarget = x,
                x1 = curve.x1.toDouble().coerceIn(0.0, 1.0),
                y1 = curve.y1.toDouble(),
                x2 = curve.x2.toDouble().coerceIn(0.0, 1.0),
                y2 = curve.y2.toDouble()
            )
        }
    }

    /**
     * Damped harmonic overshoot spring normalized so f(0)=0 and f(1)=1.
     * Ideal for smooth character shake, sliding card pop, and beat-pulse motion.
     */
    private fun dampedSpring(t: Double, damping: Double, omega: Double): Float {
        val raw = 1.0 - exp(-damping * t) * cos(omega * t)
        val rawAtOne = 1.0 - exp(-damping) * cos(omega)
        val norm = if (abs(rawAtOne) > 1e-6) raw / rawAtOne else raw
        // Tiny endpoint blend over final 5% to guarantee C0 smoothness at t=1
        return if (t > 0.95) {
            val blend = (t - 0.95) / 0.05
            (norm * (1.0 - blend) + 1.0 * blend).toFloat()
        } else {
            norm.toFloat()
        }
    }

    /**
     * Exact Cubic Bezier solver: finds u in [0, 1] such that B_x(u) == xTarget
     * using Newton-Raphson iterations with guaranteed bisection fallback, then returns B_y(u).
     */
    fun solveCubicBezierY(
        xTarget: Double,
        x1: Double,
        y1: Double,
        x2: Double,
        y2: Double
    ): Float {
        if (xTarget <= 0.0) return 0f
        if (xTarget >= 1.0) return 1f

        val cx = 3.0 * x1
        val bx = 3.0 * (x2 - x1) - cx
        val ax = 1.0 - cx - bx

        val cy = 3.0 * y1
        val by = 3.0 * (y2 - y1) - cy
        val ay = 1.0 - cy - by

        fun sampleX(u: Double): Double = ((ax * u + bx) * u + cx) * u
        fun sampleY(u: Double): Double = ((ay * u + by) * u + cy) * u
        fun sampleDX(u: Double): Double = (3.0 * ax * u + 2.0 * bx) * u + cx

        // Newton-Raphson fast path
        var u = xTarget
        for (iter in 0 until 8) {
            val err = sampleX(u) - xTarget
            if (abs(err) < 1e-6) return sampleY(u).toFloat()
            val d = sampleDX(u)
            if (abs(d) < 1e-6) break
            val next = u - err / d
            if (next < 0.0 || next > 1.0) break
            u = next
        }

        // Guaranteed monotonic bisection fallback
        var lo = 0.0
        var hi = 1.0
        u = xTarget
        for (iter in 0 until 24) {
            val xVal = sampleX(u)
            if (abs(xVal - xTarget) < 1e-6) break
            if (xVal < xTarget) lo = u else hi = u
            u = 0.5 * (lo + hi)
        }
        return sampleY(u).toFloat()
    }

    /**
     * Deterministic O(log N) binary search keyframe channel evaluator.
     * Clamps to first/last value outside bounds; returns [fallbackValue] if channel has no keyframes.
     */
    fun evaluateChannel(
        channel: KeyframeChannel?,
        clipLocalTimeMs: Long,
        fallbackValue: Float = channel?.property?.defaultValue ?: 0f
    ): Float {
        val kfs = channel?.keyframes ?: return fallbackValue
        if (kfs.isEmpty()) return fallbackValue
        if (kfs.size == 1) return kfs[0].value

        val first = kfs.first()
        if (clipLocalTimeMs <= first.timeOffsetMs) return first.value
        val last = kfs.last()
        if (clipLocalTimeMs >= last.timeOffsetMs) return last.value

        // Binary search for index lo where kfs[lo].timeOffsetMs <= clipLocalTimeMs < kfs[lo + 1].timeOffsetMs
        var lo = 0
        var hi = kfs.lastIndex
        while (lo + 1 < hi) {
            val mid = (lo + hi) ushr 1
            if (kfs[mid].timeOffsetMs <= clipLocalTimeMs) lo = mid else hi = mid
        }

        val kfA = kfs[lo]
        val kfB = kfs[hi]
        val span = (kfB.timeOffsetMs - kfA.timeOffsetMs).toFloat()
        if (span <= 0.0001f) return kfB.value
        val rawT = ((clipLocalTimeMs - kfA.timeOffsetMs).toFloat() / span).coerceIn(0f, 1f)
        val easedT = evaluateEasing(kfA.easingOut, rawT)
        return kfA.value + (kfB.value - kfA.value) * easedT
    }

    fun evaluateProperty(
        clip: TimelineClip,
        property: AnimatableProperty,
        clipLocalTimeMs: Long
    ): Float {
        val ch = clip.keyframeChannels[property]
        val base = clip.baseValueOf(property)
        return evaluateChannel(ch, clipLocalTimeMs, base)
    }

    /**
     * Evaluates every animatable channel on [clip] at [globalTimeMs].
     */
    fun evaluateClipAt(clip: TimelineClip, globalTimeMs: Long): EvaluatedClipFrame {
        val localMs = (globalTimeMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)
        val srcSpan = (clip.sourceOutMs - clip.sourceInMs).coerceAtLeast(1L)
        val srcMs = (clip.sourceInMs + (localMs.toDouble() * clip.speed.coerceIn(0.1f, 10f)).toLong())
            .coerceIn(clip.sourceInMs, clip.sourceInMs + srcSpan)

        return EvaluatedClipFrame(
            clipId = clip.clipId,
            localTimeMs = localMs,
            sourceTimeMs = srcMs,
            posX = evaluateProperty(clip, AnimatableProperty.POS_X, localMs),
            posY = evaluateProperty(clip, AnimatableProperty.POS_Y, localMs),
            scaleX = evaluateProperty(clip, AnimatableProperty.SCALE_X, localMs).coerceIn(0.05f, 8.0f),
            scaleY = evaluateProperty(clip, AnimatableProperty.SCALE_Y, localMs).coerceIn(0.05f, 8.0f),
            rotationDeg = evaluateProperty(clip, AnimatableProperty.ROTATION, localMs),
            opacity = evaluateProperty(clip, AnimatableProperty.OPACITY, localMs).coerceIn(0f, 1f),
            maskShape = clip.maskConfig.shape,
            maskSpace = clip.maskConfig.space,
            maskPosX = evaluateProperty(clip, AnimatableProperty.MASK_POS_X, localMs),
            maskPosY = evaluateProperty(clip, AnimatableProperty.MASK_POS_Y, localMs),
            maskRotationDeg = evaluateProperty(clip, AnimatableProperty.MASK_ROTATION, localMs),
            maskScale = evaluateProperty(clip, AnimatableProperty.MASK_SCALE, localMs).coerceIn(0.05f, 2.0f),
            maskFeather = evaluateProperty(clip, AnimatableProperty.MASK_FEATHER, localMs).coerceIn(0f, 1f),
            maskInverted = clip.maskConfig.inverted,
            blurRadius = evaluateProperty(clip, AnimatableProperty.BLUR_RADIUS, localMs).coerceIn(0f, 100f),
            glowIntensity = evaluateProperty(clip, AnimatableProperty.GLOW_INTENSITY, localMs).coerceIn(0f, 100f),
            chromaStrength = evaluateProperty(clip, AnimatableProperty.CHROMA_STRENGTH, localMs).coerceIn(0f, 100f),
            volume = evaluateProperty(clip, AnimatableProperty.VOLUME, localMs).coerceIn(0f, 2f),
            textTracking = evaluateProperty(clip, AnimatableProperty.TEXT_TRACKING, localMs),
            textColorAlpha = evaluateProperty(clip, AnimatableProperty.TEXT_COLOR_ALPHA, localMs).coerceIn(0f, 1f),
            blendMode = clip.blendMode
        )
    }

    /**
     * Collects deduplicated sorted keyframe timestamps (in global timeline ms) across all channels on [clip].
     */
    fun allGlobalKeyframeTimestampsMs(clip: TimelineClip): List<Long> {
        val set = sortedSetOf<Long>()
        clip.keyframeChannels.values.forEach { ch ->
            ch.keyframes.forEach { kf ->
                set.add(clip.timelineStartMs + kf.timeOffsetMs)
            }
        }
        return set.toList()
    }

    fun findPreviousKeyframeGlobalMs(clip: TimelineClip, globalTimeMs: Long, toleranceMs: Long = 20L): Long? {
        return allGlobalKeyframeTimestampsMs(clip).lastOrNull { it < globalTimeMs - toleranceMs }
    }

    fun findNextKeyframeGlobalMs(clip: TimelineClip, globalTimeMs: Long, toleranceMs: Long = 20L): Long? {
        return allGlobalKeyframeTimestampsMs(clip).firstOrNull { it > globalTimeMs + toleranceMs }
    }

    /**
     * Finds the active segment between two keyframes at [globalTimeMs] for the Curve/Graph Editor.
     */
    fun findActiveSegmentAt(
        clip: TimelineClip,
        globalTimeMs: Long,
        preferredProperty: AnimatableProperty? = null
    ): ActiveKeyframeSegment? {
        val localMs = globalTimeMs - clip.timelineStartMs
        val orderedChannels = buildList {
            preferredProperty?.let { clip.keyframeChannels[it]?.let { ch -> add(ch) } }
            clip.keyframeChannels.values.forEach { if (it.property != preferredProperty) add(it) }
        }
        for (ch in orderedChannels) {
            val kfs = ch.keyframes
            if (kfs.size < 2) continue
            for (i in 0 until kfs.lastIndex) {
                val a = kfs[i]
                val b = kfs[i + 1]
                if (localMs >= a.timeOffsetMs && localMs <= b.timeOffsetMs && b.timeOffsetMs > a.timeOffsetMs) {
                    val t = ((localMs - a.timeOffsetMs).toFloat() / (b.timeOffsetMs - a.timeOffsetMs).toFloat()).coerceIn(0f, 1f)
                    return ActiveKeyframeSegment(ch.property, a, b, t)
                }
            }
        }
        return null
    }
}
