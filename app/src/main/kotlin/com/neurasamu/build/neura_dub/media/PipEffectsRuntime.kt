package com.neurasamu.build.neura_dub.media

import android.graphics.ColorMatrix
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import kotlin.math.roundToLong

/**
 * Build 26: Pure-Kotlin runtime helpers for PiP Main-Tool parity:
 * - Speed + Speed Curve + Reverse source timestamp integration (preview + export 1:1)
 * - Hardware TextureView vs Canvas renderer routing
 * - PiP-scoped Adjustment Layer + Filter ColorMatrix resolution
 */
object PipEffectsRuntime {

    /**
     * Computes source media timestamp (ms) for a PiP clip at [globalTimeMs],
     * supporting constant speed (0.1x..4.0x), scoped Speed Curves (speedRamps), and isReversed.
     */
    fun computePipSourceTimeMs(clip: PipClipItem, globalTimeMs: Long): Long {
        val elapsedMs = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        val baseSpeed = clip.speed.coerceIn(0.1f, 4.0f)
        val ramps = clip.effectsPlan?.speedRamps.orEmpty()
        val integratedMs = if (ramps.size >= 2 && elapsedMs > 0L) {
            val steps = (elapsedMs / 40L).toInt().coerceIn(8, 36)
            val dt = elapsedMs.toDouble() / steps.toDouble()
            var acc = 0.0
            for (i in 0 until steps) {
                val sampleRelMs = ((i + 0.5) * dt).roundToLong()
                val mul = EffectsMotionEngine.evaluateSpeedCurveMultiplier(clip.effectsPlan, sampleRelMs)
                acc += dt * (baseSpeed * mul).coerceIn(0.1f, 4.0f).toDouble()
            }
            acc.roundToLong()
        } else {
            (elapsedMs.toDouble() * baseSpeed.toDouble()).roundToLong()
        }

        val maxSrc = (clip.sourceDurationMs - 30L).coerceAtLeast(0L)
        val forwardMs = (clip.trimStartMs + integratedMs).coerceIn(0L, maxSrc)
        return if (clip.isReversed && maxSrc > 0L) {
            (maxSrc - forwardMs).coerceIn(0L, maxSrc)
        } else {
            forwardMs
        }
    }

    /**
     * Instantaneous playback speed multiplier for hardware video PiP MediaPlayer sync.
     */
    fun evaluatePipInstantSpeed(clip: PipClipItem, globalTimeMs: Long): Float {
        val baseSpeed = clip.speed.coerceIn(0.1f, 4.0f)
        val ramps = clip.effectsPlan?.speedRamps.orEmpty()
        if (ramps.size < 2) return baseSpeed
        val relMs = (globalTimeMs - clip.startTimeMs).coerceAtLeast(0L)
        val mul = EffectsMotionEngine.evaluateSpeedCurveMultiplier(clip.effectsPlan, relMs)
        return (baseSpeed * mul).coerceIn(0.1f, 4.0f)
    }

    /**
     * Decides whether a Video PiP can stay on 60fps Hardware TextureView+MediaPlayer,
     * or should route through PipLayerRenderer Canvas for pixel-exact Adjust/FX/Mask/Crop/Reverse parity.
     */
    fun shouldUseHardwareVideoPip(clip: PipClipItem, apiLevel: Int): Boolean {
        if (clip.isPhoto || !clip.cutoutPath.isNullOrBlank() || clip.uriString.isBlank()) return false
        if (clip.isReversed) return false
        val stdMask = clip.maskShape.isBlank() || clip.maskShape == "none" || clip.maskShape == "circle" || clip.maskShape == "rect"
        val chromaOk = !clip.chromaKeyEnabled || apiLevel >= 33
        val cropNone = clip.cropLeft <= 0.01f && clip.cropTop <= 0.01f && clip.cropRight >= 0.99f && clip.cropBottom >= 0.99f
        val filterNone = clip.filterPresetId.isBlank() || clip.filterPresetId == "original"
        val plan = clip.effectsPlan
        val hasCanvasPlanFx = plan != null && (
            plan.adjustmentLayers.isNotEmpty() ||
                plan.visualEffects.isNotEmpty() ||
                plan.overlayLayers.isNotEmpty() ||
                plan.maskLayers.isNotEmpty() ||
                plan.collageLayers.isNotEmpty() ||
                plan.motionGraphics.isNotEmpty()
            )
        return stdMask && chromaOk && cropNone && filterNone && clip.blurRadius <= 0.5f && !hasCanvasPlanFx
    }

    /**
     * Builds combined ColorMatrix for a PiP's scoped AdjustmentLayers + filterPresetId.
     * Returns null when neutral (zero overhead fast path).
     */
    fun resolvePipColorMatrix(clip: PipClipItem, globalTimeMs: Long): ColorMatrix? {
        val plan = clip.effectsPlan
        val hasAdjustLayers = plan != null && plan.adjustmentLayers.isNotEmpty()
        val hasPreset = clip.filterPresetId.isNotBlank() && clip.filterPresetId != "original"
        if (!hasAdjustLayers && !hasPreset) return null

        val synthetic = EditSnapshot(
            filterPresetId = clip.filterPresetId,
            activeEffectsPlan = plan
        )
        val resolved = VideoAdjustEngine.resolveAtTime(synthetic, globalTimeMs)
        if (resolved.isNeutral()) return null
        return VideoAdjustEngine.buildFallbackColorMatrix(resolved)
    }

    /** Returns true when a PiP clip has active edits inside a given scoped plan tool. */
    fun hasScopedToolEdits(clip: PipClipItem?, toolName: String): Boolean {
        if (clip == null) return false
        val plan: CompiledEffectsPlan? = clip.effectsPlan
        return when (toolName) {
            "adjust" -> clip.filterPresetId != "original" || (plan?.adjustmentLayers?.isNotEmpty() == true)
            "effects" -> (plan?.visualEffects?.isNotEmpty() == true) || (plan?.overlayLayers?.isNotEmpty() == true)
            "animation" -> clip.animationIn != "none" || clip.animationOut != "none" || (plan?.comboAnimations?.isNotEmpty() == true)
            "crop" -> clip.cropLeft > 0.005f || clip.cropTop > 0.005f || clip.cropRight < 0.995f || clip.cropBottom < 0.995f
            "mask" -> (clip.maskShape.isNotBlank() && clip.maskShape != "none") || (plan?.maskLayers?.isNotEmpty() == true)
            "speed" -> kotlin.math.abs(clip.speed - 1.0f) > 0.02f || ((plan?.speedRamps?.size ?: 0) >= 2)
            else -> false
        }
    }
}
