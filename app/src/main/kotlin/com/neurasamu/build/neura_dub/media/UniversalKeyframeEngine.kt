package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.StickyClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import java.util.UUID
import kotlin.math.abs

/**
 * CapCut-style Universal Property-Agnostic Keyframe Engine for ALL Editor Tools:
 * Works seamlessly across Text, Mask, PIP, Animation, Effects, and Main Video clips
 * in both real-time 60fps preview and 1:1 HD/2K MP4 export.
 */
data class KeyframeToggleResult(
    val channels: Map<AnimatableProperty, KeyframeChannel>,
    val added: Boolean
)

object UniversalKeyframeEngine {

    private fun newKfId(): String = "kf_${UUID.randomUUID().toString().take(8)}"

    fun evalProp(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        property: AnimatableProperty,
        localTimeMs: Long,
        baseValue: Float
    ): Float {
        val ch = channels[property] ?: return baseValue
        return KeyframeEvaluator.evaluateChannel(ch, localTimeMs, baseValue)
    }

    fun hasAnyKeyframes(channels: Map<AnimatableProperty, KeyframeChannel>): Boolean =
        channels.values.any { it.keyframes.isNotEmpty() }

    fun hasKeyframeAt(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        localTimeMs: Long,
        toleranceMs: Long = 30L
    ): Boolean = channels.values.any { ch ->
        ch.keyframes.any { abs(it.timeOffsetMs - localTimeMs) <= toleranceMs }
    }

    fun allGlobalTimestampsMs(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        clipStartMs: Long
    ): List<Long> {
        val set = sortedSetOf<Long>()
        channels.values.forEach { ch ->
            ch.keyframes.forEach { kf -> set.add(clipStartMs + kf.timeOffsetMs) }
        }
        return set.toList()
    }

    fun findPrevGlobalMs(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        clipStartMs: Long,
        globalTimeMs: Long,
        toleranceMs: Long = 25L
    ): Long? = allGlobalTimestampsMs(channels, clipStartMs).lastOrNull { it < globalTimeMs - toleranceMs }

    fun findNextGlobalMs(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        clipStartMs: Long,
        globalTimeMs: Long,
        toleranceMs: Long = 25L
    ): Long? = allGlobalTimestampsMs(channels, clipStartMs).firstOrNull { it > globalTimeMs + toleranceMs }

    fun findActiveSegment(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        localTimeMs: Long,
        preferredProperty: AnimatableProperty? = null
    ): ActiveKeyframeSegment? {
        val ordered = buildList {
            preferredProperty?.let { channels[it]?.let { ch -> add(ch) } }
            channels.values.forEach { if (it.property != preferredProperty) add(it) }
        }
        for (ch in ordered) {
            val kfs = ch.keyframes
            if (kfs.size < 2) continue
            for (i in 0 until kfs.lastIndex) {
                val a = kfs[i]
                val b = kfs[i + 1]
                if (localTimeMs in a.timeOffsetMs..b.timeOffsetMs && b.timeOffsetMs > a.timeOffsetMs) {
                    val t = ((localTimeMs - a.timeOffsetMs).toFloat() / (b.timeOffsetMs - a.timeOffsetMs).toFloat()).coerceIn(0f, 1f)
                    return ActiveKeyframeSegment(ch.property, a, b, t)
                }
            }
        }
        return null
    }

    /**
     * Toggles a keyframe snapshot across a group of [propertiesWithCurrentValues] at [localTimeMs].
     * If a keyframe already exists at [localTimeMs], removes it across those properties;
     * otherwise inserts keyframes with the current evaluated values (CapCut diamond tap behavior).
     */
    fun toggleKeyframeBundle(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        localTimeMs: Long,
        propertiesWithCurrentValues: Map<AnimatableProperty, Float>,
        defaultEasing: EasingCurve = EasingCurve.EASE_OUT_1,
        toleranceMs: Long = 30L
    ): KeyframeToggleResult {
        val safeLocal = localTimeMs.coerceAtLeast(0L)
        val existsHere = propertiesWithCurrentValues.keys.any { prop ->
            channels[prop]?.keyframes?.any { abs(it.timeOffsetMs - safeLocal) <= toleranceMs } == true
        }
        val next = channels.toMutableMap()
        if (existsHere) {
            propertiesWithCurrentValues.keys.forEach { prop ->
                val cur = next[prop] ?: return@forEach
                val kept = cur.keyframes.filterNot { abs(it.timeOffsetMs - safeLocal) <= toleranceMs }
                if (kept.isEmpty()) next.remove(prop) else next[prop] = cur.copy(keyframes = kept)
            }
            return KeyframeToggleResult(next, false)
        } else {
            propertiesWithCurrentValues.forEach { (prop, value) ->
                val cur = next[prop]?.keyframes.orEmpty().toMutableList()
                val idx = cur.indexOfFirst { abs(it.timeOffsetMs - safeLocal) <= toleranceMs }
                val clamped = value.coerceIn(prop.minValue, prop.maxValue)
                if (idx >= 0) {
                    cur[idx] = cur[idx].copy(value = clamped)
                } else {
                    cur.add(Keyframe(newKfId(), safeLocal, clamped, defaultEasing))
                }
                next[prop] = KeyframeChannel(prop, cur.sortedBy { it.timeOffsetMs })
            }
            return KeyframeToggleResult(next, true)
        }
    }

    /**
     * Smart Auto-Keyframe helper:
     * If ANY keyframe exists on the clip (or [forceCreate] is true), automatically records/updates
     * all changed [updates] at [localTimeMs] without requiring the user to re-tap the diamond!
     */
    fun autoRecordIfKeyframed(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        localTimeMs: Long,
        updates: Map<AnimatableProperty, Float>,
        forceCreate: Boolean = false,
        defaultEasing: EasingCurve = EasingCurve.EASE_OUT_1,
        toleranceMs: Long = 30L
    ): Map<AnimatableProperty, KeyframeChannel> {
        if (!forceCreate && !hasAnyKeyframes(channels)) return channels
        val safeLocal = localTimeMs.coerceAtLeast(0L)
        val next = channels.toMutableMap()
        updates.forEach { (prop, rawVal) ->
            val clamped = rawVal.coerceIn(prop.minValue, prop.maxValue)
            val cur = next[prop]?.keyframes.orEmpty().toMutableList()
            val idx = cur.indexOfFirst { abs(it.timeOffsetMs - safeLocal) <= toleranceMs }
            if (idx >= 0) {
                cur[idx] = cur[idx].copy(value = clamped)
            } else {
                cur.add(Keyframe(newKfId(), safeLocal, clamped, defaultEasing))
            }
            next[prop] = KeyframeChannel(prop, cur.sortedBy { it.timeOffsetMs })
        }
        return next
    }

    /**
     * Applies an easing curve to ALL channels whose keyframe starts near [segmentStartLocalMs],
     * so picking Bounce 2 or Custom Bezier in the Graph Editor smoothly eases the entire move!
     */
    fun applyEasingAtSegmentStart(
        channels: Map<AnimatableProperty, KeyframeChannel>,
        segmentStartLocalMs: Long,
        curve: EasingCurve,
        toleranceMs: Long = 35L
    ): Map<AnimatableProperty, KeyframeChannel> {
        return channels.mapValues { (_, ch) ->
            ch.copy(
                keyframes = ch.keyframes.map { kf ->
                    if (abs(kf.timeOffsetMs - segmentStartLocalMs) <= toleranceMs) {
                        kf.copy(easingOut = curve)
                    } else kf
                }
            )
        }
    }

    // ---- Typed Resolvers for Live Preview + 1:1 Export Renderers ----

    fun resolveTextClipAt(clip: TextClipItem, globalTimeMs: Long): TextClipItem {
        if (clip.keyframeChannels.isEmpty()) return clip
        val localMs = (globalTimeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
        return clip.copy(
            posX = evalProp(clip.keyframeChannels, AnimatableProperty.POS_X, localMs, clip.posX).coerceIn(-2.5f, 3.5f),
            posY = evalProp(clip.keyframeChannels, AnimatableProperty.POS_Y, localMs, clip.posY).coerceIn(-2.5f, 3.5f),
            scale = evalProp(clip.keyframeChannels, AnimatableProperty.SCALE_X, localMs, clip.scale).coerceIn(0.15f, 16.0f),
            rotationDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATION, localMs, clip.rotationDeg),
            rotateXDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATE_X, localMs, clip.rotateXDeg).coerceIn(-360f, 360f),
            rotateYDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATE_Y, localMs, clip.rotateYDeg).coerceIn(-360f, 360f),
            opacity = evalProp(clip.keyframeChannels, AnimatableProperty.OPACITY, localMs, clip.opacity).coerceIn(0f, 1f),
            letterSpacing = evalProp(clip.keyframeChannels, AnimatableProperty.TEXT_TRACKING, localMs, clip.letterSpacing).coerceIn(-0.15f, 0.8f)
        )
    }

    fun resolveStickyClipAt(clip: StickyClipItem, globalTimeMs: Long): StickyClipItem {
        if (clip.keyframeChannels.isEmpty()) return clip
        val localMs = (globalTimeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
        return clip.copy(
            posX = evalProp(clip.keyframeChannels, AnimatableProperty.POS_X, localMs, clip.posX).coerceIn(-2.5f, 3.5f),
            posY = evalProp(clip.keyframeChannels, AnimatableProperty.POS_Y, localMs, clip.posY).coerceIn(-2.5f, 3.5f),
            scale = evalProp(clip.keyframeChannels, AnimatableProperty.SCALE_X, localMs, clip.scale).coerceIn(0.15f, 12.0f),
            rotationDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATION, localMs, clip.rotationDeg),
            rotateXDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATE_X, localMs, clip.rotateXDeg).coerceIn(-360f, 360f),
            rotateYDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATE_Y, localMs, clip.rotateYDeg).coerceIn(-360f, 360f),
            opacity = evalProp(clip.keyframeChannels, AnimatableProperty.OPACITY, localMs, clip.opacity).coerceIn(0f, 1f)
        )
    }

    fun resolvePipClipAt(clip: PipClipItem, globalTimeMs: Long): PipClipItem {
        if (clip.keyframeChannels.isEmpty()) return clip
        val localMs = (globalTimeMs - clip.startTimeMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
        return clip.copy(
            x = evalProp(clip.keyframeChannels, AnimatableProperty.POS_X, localMs, clip.x).coerceIn(-1.5f, 2.5f),
            y = evalProp(clip.keyframeChannels, AnimatableProperty.POS_Y, localMs, clip.y).coerceIn(-1.5f, 2.5f),
            widthFrac = evalProp(clip.keyframeChannels, AnimatableProperty.SCALE_X, localMs, clip.widthFrac).coerceIn(0.08f, 2.5f),
            rotationDeg = evalProp(clip.keyframeChannels, AnimatableProperty.ROTATION, localMs, clip.rotationDeg),
            opacity = evalProp(clip.keyframeChannels, AnimatableProperty.OPACITY, localMs, clip.opacity).coerceIn(0f, 1f),
            maskPosX = evalProp(clip.keyframeChannels, AnimatableProperty.MASK_POS_X, localMs, clip.maskPosX).coerceIn(-0.5f, 1.5f),
            maskPosY = evalProp(clip.keyframeChannels, AnimatableProperty.MASK_POS_Y, localMs, clip.maskPosY).coerceIn(-0.5f, 1.5f),
            maskRotationDeg = evalProp(clip.keyframeChannels, AnimatableProperty.MASK_ROTATION, localMs, clip.maskRotationDeg),
            maskFeather = evalProp(clip.keyframeChannels, AnimatableProperty.MASK_FEATHER, localMs, clip.maskFeather).coerceIn(0f, 1f),
            blurRadius = evalProp(clip.keyframeChannels, AnimatableProperty.BLUR_RADIUS, localMs, clip.blurRadius).coerceIn(0f, 100f)
        )
    }

    fun resolveMaskAt(mask: EffectsMaskLayer, globalTimeMs: Long): EffectsMaskLayer {
        if (mask.keyframeChannels.isEmpty()) return mask
        val localMs = (globalTimeMs - mask.startMs).coerceIn(0L, mask.durationMs.coerceAtLeast(1L))
        return mask.copy(
            x = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_POS_X, localMs, mask.x).coerceIn(-0.3f, 1.3f),
            y = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_POS_Y, localMs, mask.y).coerceIn(-0.3f, 1.3f),
            width = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_WIDTH, localMs, mask.width).coerceIn(0.05f, 1.8f),
            height = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_HEIGHT, localMs, mask.height).coerceIn(0.05f, 1.8f),
            rotationDeg = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_ROTATION, localMs, mask.rotationDeg),
            feather = evalProp(mask.keyframeChannels, AnimatableProperty.MASK_FEATHER, localMs, mask.feather).coerceIn(0f, 1f),
            opacity = evalProp(mask.keyframeChannels, AnimatableProperty.OPACITY, localMs, mask.opacity).coerceIn(0f, 1f)
        )
    }

    fun resolveVisualFxIntensity(fx: EffectsVisualItem, globalTimeMs: Long): Float {
        if (fx.keyframeChannels.isEmpty()) return fx.intensity
        val localMs = (globalTimeMs - fx.startMs).coerceIn(0L, fx.durationMs.coerceAtLeast(1L))
        return evalProp(fx.keyframeChannels, AnimatableProperty.FX_INTENSITY, localMs, fx.intensity).coerceIn(0f, 100f)
    }

    fun resolveComboAnimIntensity(anim: EffectsComboAnim, globalTimeMs: Long): Float {
        if (anim.keyframeChannels.isEmpty()) return anim.intensity
        val localMs = (globalTimeMs - anim.startMs).coerceIn(0L, anim.durationMs.coerceAtLeast(1L))
        return evalProp(anim.keyframeChannels, AnimatableProperty.FX_INTENSITY, localMs, anim.intensity)
    }
}
