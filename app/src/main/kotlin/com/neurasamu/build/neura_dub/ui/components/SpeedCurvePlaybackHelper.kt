package com.neurasamu.build.neura_dub.ui.components

import kotlin.math.abs
import kotlin.math.exp

/**
 * Build 25: Pure-Kotlin Speed Curve Live Playback Smoother & Hardware/Software Rate Controller.
 * Fixes 1.0x -> 0.1x transition stutter by:
 * 1. Keeping hardware MediaPlayer.playbackParams active down to 0.1x (no abrupt pause + SEEK_CLOSEST spam at 0.5x).
 * 2. Smoothly easing steep speed cliffs (e.g., 1.0x -> 0.1x) over ~75ms so decoder & audio clock glide cleanly.
 * 3. Using non-blocking adaptive step intervals (>= 80ms) ONLY if the device hardware rejects < 0.5x speeds.
 */
object SpeedCurvePlaybackHelper {
    const val MIN_SPEED = 0.1f
    const val MAX_SPEED = 4.0f
    const val DEFAULT_HW_MIN_SPEED = 0.1f
    const val FALLBACK_HW_MIN_SPEED = 0.5f

    /**
     * Exponential smoothing for sudden speed curve cliffs (1.0x -> 0.1x).
     * Returns target directly if already within 0.015x or on first frame.
     */
    fun smoothTransitionSpeed(
        currentSpeed: Float,
        targetSpeed: Float,
        dtMs: Long
    ): Float {
        val target = targetSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (currentSpeed <= 0f) return target
        val cur = currentSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (abs(target - cur) < 0.015f) return target
        val dt = dtMs.coerceIn(1L, 120L).toFloat()
        val tauMs = 75f
        val alpha = (1f - exp((-dt / tauMs).toDouble()).toFloat()).coerceIn(0.08f, 0.85f)
        return (cur + (target - cur) * alpha).coerceIn(MIN_SPEED, MAX_SPEED)
    }

    /**
     * Only enters software step slow-mo if device hardware genuinely cannot play at desiredSpeed.
     */
    fun shouldUseSoftwareStepSlowMo(
        desiredSpeed: Float,
        hwMinSupportedSpeed: Float,
        playbackParamsUnsupported: Boolean
    ): Boolean {
        val s = desiredSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (playbackParamsUnsupported && abs(s - 1.0f) > 0.08f) return true
        return s < hwMinSupportedSpeed - 0.005f
    }

    /**
     * Adaptive step seek cadence when software stepping is required (prevents MediaCodec SEEK_CLOSEST queue flooding).
     */
    fun stepSeekIntervalMs(desiredSpeed: Float): Long {
        val s = desiredSpeed.coerceIn(MIN_SPEED, 0.5f)
        // At 0.1x, a 30fps video advances 1 source frame every ~333ms wall time; seeking every 95-140ms is smooth and queue-safe.
        return (80L + ((0.5f - s) * 140f).toLong()).coerceIn(80L, 145L)
    }
}
