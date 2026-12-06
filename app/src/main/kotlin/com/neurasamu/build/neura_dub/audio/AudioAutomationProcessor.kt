package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import kotlin.math.PI
import kotlin.math.pow

/**
 * Zero-allocation real-time stereo Low-Pass (muffled underwater sweep) & Volume Automation processor.
 * Uses a cascaded 2-stage 1-pole filter (-12 dB/oct) that is unconditionally stable under rapid
 * per-sample cutoff sweeps, shared 1:1 between MasterAudioMixerEngine (live) and StudioExportEngine (MP4).
 */
object AudioAutomationProcessor {

    const val FULL_OPEN_HZ = 20_000f

    class FilterState {
        var l1: Float = 0f
        var l2: Float = 0f
        var r1: Float = 0f
        var r2: Float = 0f
        var outL: Float = 0f
        var outR: Float = 0f

        fun reset() {
            l1 = 0f; l2 = 0f; r1 = 0f; r2 = 0f; outL = 0f; outR = 0f
        }
    }

    data class EvalPoint(
        val cutoffHz: Float = FULL_OPEN_HZ,
        val volumeMul: Float = 1.0f,
        val activeLowPass: Boolean = false
    )

    fun evaluateAt(
        automations: List<EffectsAudioAutomation>,
        timeMs: Long
    ): EvalPoint {
        if (automations.isEmpty()) return EvalPoint()
        var minCutoff = FULL_OPEN_HZ
        var volMul = 1.0f
        var lpActive = false

        for (i in automations.indices) {
            val a = automations[i]
            val endMs = a.startMs + a.durationMs
            if (timeMs !in a.startMs..endMs) continue
            val u = ((timeMs - a.startMs).toFloat() / a.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val eased = EffectsMotionEngine.ease(u, a.easing, a.cubicBezier).coerceIn(0f, 1f)

            when (a.type) {
                "lowpass_sweep", "muffled", "underwater" -> {
                    val c0 = a.startCutoffHz.coerceIn(120f, FULL_OPEN_HZ).toDouble()
                    val c1 = a.endCutoffHz.coerceIn(120f, FULL_OPEN_HZ).toDouble()
                    // Log-frequency interpolation sounds musically linear to human ears
                    val freq = (c0 * (c1 / c0).pow(eased.toDouble())).toFloat().coerceIn(120f, FULL_OPEN_HZ)
                    if (freq < minCutoff) minCutoff = freq
                    lpActive = true
                }
                "volume_ramp" -> {
                    val v = (a.startVolume + (a.endVolume - a.startVolume) * eased).coerceIn(0f, 2.0f)
                    volMul *= v
                }
            }
            if (a.type != "volume_ramp" && (a.startVolume != 1f || a.endVolume != 1f)) {
                val v = (a.startVolume + (a.endVolume - a.startVolume) * eased).coerceIn(0f, 2.0f)
                volMul *= v
            }
        }
        return EvalPoint(cutoffHz = minCutoff, volumeMul = volMul.coerceIn(0f, 2.5f), activeLowPass = lpActive)
    }

    fun processStereoSample(
        inL: Float,
        inR: Float,
        eval: EvalPoint,
        sampleRate: Int,
        state: FilterState
    ) {
        val gL = inL * eval.volumeMul
        val gR = inR * eval.volumeMul
        if (!eval.activeLowPass || eval.cutoffHz >= 18_500f) {
            // Smoothly track dry signal so re-engaging filter never clicks
            state.l1 += 0.25f * (gL - state.l1)
            state.l2 += 0.25f * (state.l1 - state.l2)
            state.r1 += 0.25f * (gR - state.r1)
            state.r2 += 0.25f * (state.r1 - state.r2)
            state.outL = gL
            state.outR = gR
            return
        }

        val omega = (2.0 * PI * eval.cutoffHz.toDouble() / sampleRate.coerceAtLeast(8000).toDouble()).toFloat()
        val alpha = (omega / (1f + omega)).coerceIn(0.004f, 0.96f)
        state.l1 += alpha * (gL - state.l1)
        state.l2 += alpha * (state.l1 - state.l2)
        state.r1 += alpha * (gR - state.r1)
        state.r2 += alpha * (state.r1 - state.r2)

        // Subtle bass warmth compensation so muffled buildup stays punchy
        val wetBlend = ((18_500f - eval.cutoffHz) / 4_500f).coerceIn(0f, 1f)
        state.outL = gL + (state.l2 * 1.12f - gL) * wetBlend
        state.outR = gR + (state.r2 * 1.12f - gR) * wetBlend
    }
}
