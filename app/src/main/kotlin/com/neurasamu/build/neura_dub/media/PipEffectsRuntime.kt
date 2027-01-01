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
    /**
     * Phase 3: Half-open [startTimeMs, startTimeMs + durationMs) active window check so
     * back-to-back PiPs on the same lane never overlap for 1 frame at the splice boundary.
     */
    fun isPipActiveAt(clip: PipClipItem, globalTimeMs: Long): Boolean {
        val safeDur = clip.durationMs.coerceAtLeast(1L)
        return globalTimeMs >= clip.startTimeMs && globalTimeMs < (clip.startTimeMs + safeDur)
    }

    fun computePipSourceTimeMs(clip: PipClipItem, globalTimeMs: Long): Long {
        val maxElapsed = clip.durationMs.coerceAtLeast(0L)
        val elapsedMs = (globalTimeMs - clip.startTimeMs).coerceIn(0L, maxElapsed)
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

    const val MAX_CONCURRENT_HW_PIPS = 3
    const val HW_PIP_PREWARM_BEFORE_MS = 1_800L
    const val HW_PIP_KEEP_AFTER_MS = 900L

    /**
     * Build 30: Expanded 60fps Hardware TextureView+MediaPlayer routing.
     * Filters, Color Adjustments, GPU Blur, Crop, Blend Modes & API 33+ Chroma Key ALL stay on 60fps HW surface!
     * Falls back to O(1) Sequential MediaCodec Canvas ONLY for Reverse, custom non-rect/circle masks,
     * pre-API-33 Chroma Key, or Canvas-only procedural FX overlays.
     */
    fun shouldUseHardwareVideoPip(clip: PipClipItem, apiLevel: Int): Boolean {
        if (clip.isPhoto || !clip.cutoutPath.isNullOrBlank() || clip.uriString.isBlank()) return false
        if (clip.isReversed) return false
        val stdMask = clip.maskShape.isBlank() || clip.maskShape == "none" || clip.maskShape == "circle" || clip.maskShape == "rect"
        val chromaOk = !clip.chromaKeyEnabled || apiLevel >= 33
        val blurOk = clip.blurRadius <= 0.5f || apiLevel >= 31
        val plan = clip.effectsPlan
        val hasCanvasOnlyPlanFx = plan != null && (
            plan.visualEffects.isNotEmpty() ||
                plan.overlayLayers.isNotEmpty() ||
                plan.maskLayers.isNotEmpty() ||
                plan.collageLayers.isNotEmpty() ||
                plan.motionGraphics.isNotEmpty()
            )
        return stdMask && chromaOk && blurOk && !hasCanvasOnlyPlanFx
    }

    /**
     * Build 30: Active-Window Hardware Decoder Pooler.
     * Mounts HW MediaPlayer+TextureView ONLY for video PiPs near [currentTimeMs] (pre-warmed 1.8s ahead)
     * or currently selected, capped at [maxConcurrent] so mid-range GPUs never hit MediaCodec starvation.
     */
    fun selectActiveHardwarePipIds(
        pipClips: List<PipClipItem>,
        currentTimeMs: Long,
        selectedPipId: String?,
        apiLevel: Int,
        maxConcurrent: Int = MAX_CONCURRENT_HW_PIPS
    ): Set<String> {
        val candidates = pipClips.filter { c ->
            if (!shouldUseHardwareVideoPip(c, apiLevel)) return@filter false
            val endMs = c.startTimeMs + c.durationMs
            val inPrewarmWindow = currentTimeMs in (c.startTimeMs - HW_PIP_PREWARM_BEFORE_MS)..(endMs + HW_PIP_KEEP_AFTER_MS)
            inPrewarmWindow || c.id == selectedPipId
        }
        if (candidates.size <= maxConcurrent) {
            return candidates.map { it.id }.toSet()
        }
        return candidates
            .sortedBy { c ->
                val endMs = c.startTimeMs + c.durationMs
                val isActiveNow = currentTimeMs in c.startTimeMs..endMs
                val dist = when {
                    isActiveNow -> 0L
                    currentTimeMs < c.startTimeMs -> c.startTimeMs - currentTimeMs
                    else -> currentTimeMs - endMs
                }
                val priorityPenalty = when {
                    isActiveNow -> 0L
                    c.id == selectedPipId -> 500L
                    else -> 2_000L
                }
                priorityPenalty + dist
            }
            .take(maxConcurrent)
            .map { it.id }
            .toSet()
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
