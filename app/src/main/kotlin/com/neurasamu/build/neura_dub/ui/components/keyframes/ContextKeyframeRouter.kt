package com.neurasamu.build.neura_dub.ui.components.keyframes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EasingPreset
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.StickyClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import kotlin.math.abs

enum class ActiveKeyframeContext {
    NONE,
    VIDEO_CAMERA,
    TEXT,
    STICKY,
    MASK,
    PIP,
    VISUAL_EFFECT,
    COMBO_ANIM
}

data class ContextKeyframeState(
    val context: ActiveKeyframeContext = ActiveKeyframeContext.NONE,
    val targetId: String? = null,
    val isEnabled: Boolean = false,
    val hasKeyframeAtPlayhead: Boolean = false,
    val hasAnyKeyframes: Boolean = false,
    val canEditCurve: Boolean = false,
    val currentCurve: EasingCurve = EasingCurve.EASE_OUT_1,
    val segmentLabel: String = "Motion",
    val normalizedSegmentT: Float = 0.5f,
    val segmentStartLocalMs: Long = 0L,
    val cameraSegmentEndId: String? = null
)

object ContextKeyframeRouter {

    private const val KF_SNAP_TOLERANCE_MS = 75L

    fun curveFromLegacy(easing: String, cubicBezier: List<Float>): EasingCurve {
        if (cubicBezier.size == 4) {
            return EasingCurve.customBezier(cubicBezier[0], cubicBezier[1], cubicBezier[2], cubicBezier[3])
        }
        return when (easing.lowercase()) {
            "linear" -> EasingCurve.LINEAR
            "ease_in", "ease_in_1" -> EasingCurve.EASE_IN_1
            "ease_in_2" -> EasingCurve.EASE_IN_2
            "ease_out", "ease_out_1" -> EasingCurve.EASE_OUT_1
            "ease_out_2" -> EasingCurve.EASE_OUT_2
            "bounce_1" -> EasingCurve.BOUNCE_1
            "bounce", "bounce_2" -> EasingCurve.BOUNCE_2
            "bounce_3" -> EasingCurve.BOUNCE_3
            else -> EasingCurve.EASE_OUT_1
        }
    }

    fun curveToLegacy(curve: EasingCurve): Pair<String, List<Float>> {
        return if (curve.preset == EasingPreset.CUSTOM_BEZIER) {
            "custom" to listOf(curve.x1, curve.y1, curve.x2, curve.y2)
        } else {
            curve.preset.name.lowercase() to emptyList()
        }
    }

    fun resolveState(
        snapshot: EditSnapshot,
        timeMs: Long,
        isVideoClipSelected: Boolean,
        isCanvasToolMode: Boolean = false,
        isTextToolMode: Boolean,
        selectedTextClipId: String?,
        isStickyToolMode: Boolean = false,
        selectedStickyClipId: String? = null,
        isMaskToolMode: Boolean,
        selectedMaskLayerId: String? = null,
        isPipToolMode: Boolean,
        selectedPipClipId: String?,
        isEffectToolMode: Boolean,
        selectedEffectClipId: String?,
        isAnimToolMode: Boolean,
        selectedAnimClipId: String?
    ): ContextKeyframeState {
        // 1. Text Tool (selected text clip or active text at playhead)
        if (isTextToolMode) {
            val clip = snapshot.textClips.find { it.id == selectedTextClipId }
                ?: snapshot.textClips.lastOrNull { timeMs in it.startMs..it.endMs() }
                ?: return ContextKeyframeState(ActiveKeyframeContext.TEXT, isEnabled = false)
            val localMs = (timeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(clip.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(clip.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.TEXT,
                targetId = clip.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(clip.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "Text · ${seg?.property?.label ?: "Motion"}",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 1B. Sticky Tool (selected sticky clip or active sticky at playhead)
        if (isStickyToolMode) {
            val clip = snapshot.stickyClips.find { it.id == selectedStickyClipId }
                ?: snapshot.stickyClips.lastOrNull { timeMs in it.startMs..it.endMs() }
                ?: return ContextKeyframeState(ActiveKeyframeContext.STICKY, isEnabled = false)
            val localMs = (timeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(clip.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(clip.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.STICKY,
                targetId = clip.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(clip.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "Sticky · ${seg?.property?.label ?: "Motion"}",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 2. Mask Tool (selected mask layer or active mask at playhead)
        if (isMaskToolMode) {
            val masks = snapshot.activeEffectsPlan?.maskLayers.orEmpty()
            val mask = masks.find { it.id == selectedMaskLayerId }
                ?: masks.lastOrNull { timeMs in it.startMs..(it.startMs + it.durationMs) }
                ?: masks.lastOrNull()
                ?: return ContextKeyframeState(ActiveKeyframeContext.MASK, isEnabled = false)
            val localMs = (timeMs - mask.startMs).coerceIn(0L, mask.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(mask.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(mask.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.MASK,
                targetId = mask.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(mask.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "Mask · ${seg?.property?.label ?: "Motion"}",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 3. PIP Tool (selected PIP clip or active PIP at playhead)
        if (isPipToolMode) {
            val pip = snapshot.pipClips.find { it.id == selectedPipClipId }
                ?: snapshot.pipClips.lastOrNull { timeMs in it.startTimeMs..(it.startTimeMs + it.durationMs) }
                ?: return ContextKeyframeState(ActiveKeyframeContext.PIP, isEnabled = false)
            val localMs = (timeMs - pip.startTimeMs).coerceIn(0L, pip.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(pip.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(pip.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.PIP,
                targetId = pip.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(pip.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "PIP · ${seg?.property?.label ?: "Motion"}",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 4. Visual Effects Tool
        if (isEffectToolMode) {
            val fx = snapshot.activeEffectsPlan?.visualEffects?.find { it.id == selectedEffectClipId }
                ?: snapshot.activeEffectsPlan?.visualEffects?.lastOrNull { timeMs in it.startMs..(it.startMs + it.durationMs) }
                ?: return ContextKeyframeState(ActiveKeyframeContext.VISUAL_EFFECT, isEnabled = false)
            val localMs = (timeMs - fx.startMs).coerceIn(0L, fx.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(fx.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(fx.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.VISUAL_EFFECT,
                targetId = fx.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(fx.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "Effect Intensity",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 5. Animation Tool
        if (isAnimToolMode) {
            val anim = snapshot.activeEffectsPlan?.comboAnimations?.find { it.id == selectedAnimClipId }
                ?: snapshot.activeEffectsPlan?.comboAnimations?.lastOrNull { timeMs in it.startMs..(it.startMs + it.durationMs) }
                ?: return ContextKeyframeState(ActiveKeyframeContext.COMBO_ANIM, isEnabled = false)
            val localMs = (timeMs - anim.startMs).coerceIn(0L, anim.durationMs.coerceAtLeast(1L))
            val atHere = UniversalKeyframeEngine.hasKeyframeAt(anim.keyframeChannels, localMs, KF_SNAP_TOLERANCE_MS)
            val seg = UniversalKeyframeEngine.findActiveSegment(anim.keyframeChannels, localMs)
            return ContextKeyframeState(
                context = ActiveKeyframeContext.COMBO_ANIM,
                targetId = anim.id,
                isEnabled = true,
                hasKeyframeAtPlayhead = atHere,
                hasAnyKeyframes = UniversalKeyframeEngine.hasAnyKeyframes(anim.keyframeChannels),
                canEditCurve = seg != null,
                currentCurve = seg?.startKeyframe?.easingOut ?: EasingCurve.EASE_OUT_1,
                segmentLabel = "Animation Intensity",
                normalizedSegmentT = seg?.normalizedT ?: 0.5f,
                segmentStartLocalMs = seg?.startKeyframe?.timeOffsetMs ?: 0L
            )
        }

        // 6. Main Video Camera Keyframes (CapCut default when video clip is selected or user taps diamond)
        val camKfs = snapshot.activeEffectsPlan?.cameraKeyframes.orEmpty().sortedBy { it.timeMs }
        val atHere = camKfs.any { abs(it.timeMs - timeMs) <= KF_SNAP_TOLERANCE_MS }
        var segEnd: EffectsCameraKeyframe? = null
        var segT = 0.5f
        for (i in 0 until camKfs.lastIndex) {
            val a = camKfs[i]
            val b = camKfs[i + 1]
            if (timeMs in a.timeMs..b.timeMs && b.timeMs > a.timeMs) {
                segEnd = b
                segT = ((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).toFloat()).coerceIn(0f, 1f)
                break
            }
        }
        return ContextKeyframeState(
            context = ActiveKeyframeContext.VIDEO_CAMERA,
            targetId = "video_camera",
            isEnabled = isVideoClipSelected || isCanvasToolMode || camKfs.isNotEmpty(),
            hasKeyframeAtPlayhead = atHere,
            hasAnyKeyframes = camKfs.isNotEmpty(),
            canEditCurve = segEnd != null,
            currentCurve = segEnd?.let { curveFromLegacy(it.easing, it.cubicBezier) } ?: EasingCurve.EASE_OUT_1,
            segmentLabel = "Video Motion",
            normalizedSegmentT = segT,
            cameraSegmentEndId = segEnd?.id
        )
    }

    /**
     * In-Place CapCut Diamond Action:
     * If a keyframe exists at [timeMs] -> REMOVES it (◆- -> ◇+).
     * If none exists -> ADDS one with the current evaluated state (◇+ -> ◆-).
     */
    fun toggleKeyframeAtPlayhead(
        snapshot: EditSnapshot,
        timeMs: Long,
        ctxState: ContextKeyframeState
    ): EditSnapshot {
        val targetId = ctxState.targetId
        return when (ctxState.context) {
            ActiveKeyframeContext.TEXT -> {
                val clip = snapshot.textClips.find { it.id == targetId } ?: return snapshot
                val localMs = (timeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
                val ev = UniversalKeyframeEngine.resolveTextClipAt(clip, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = clip.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(
                        AnimatableProperty.POS_X to ev.posX,
                        AnimatableProperty.POS_Y to ev.posY,
                        AnimatableProperty.SCALE_X to ev.scale,
                        AnimatableProperty.ROTATION to ev.rotationDeg,
                        AnimatableProperty.OPACITY to ev.opacity
                    ),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                snapshot.copy(textClips = snapshot.textClips.map {
                    if (it.id == clip.id) it.copy(keyframeChannels = res.channels) else it
                })
            }

            ActiveKeyframeContext.STICKY -> {
                val clip = snapshot.stickyClips.find { it.id == targetId } ?: return snapshot
                val localMs = (timeMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
                val ev = UniversalKeyframeEngine.resolveStickyClipAt(clip, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = clip.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(
                        AnimatableProperty.POS_X to ev.posX,
                        AnimatableProperty.POS_Y to ev.posY,
                        AnimatableProperty.SCALE_X to ev.scale,
                        AnimatableProperty.ROTATION to ev.rotationDeg,
                        AnimatableProperty.ROTATE_X to ev.rotateXDeg,
                        AnimatableProperty.ROTATE_Y to ev.rotateYDeg,
                        AnimatableProperty.OPACITY to ev.opacity
                    ),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                snapshot.copy(stickyClips = snapshot.stickyClips.map {
                    if (it.id == clip.id) it.copy(keyframeChannels = res.channels) else it
                })
            }

            ActiveKeyframeContext.MASK -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val mask = plan.maskLayers.find { it.id == targetId } ?: plan.maskLayers.lastOrNull() ?: return snapshot
                val localMs = (timeMs - mask.startMs).coerceIn(0L, mask.durationMs.coerceAtLeast(1L))
                val ev = UniversalKeyframeEngine.resolveMaskAt(mask, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = mask.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(
                        AnimatableProperty.MASK_POS_X to ev.x,
                        AnimatableProperty.MASK_POS_Y to ev.y,
                        AnimatableProperty.MASK_WIDTH to ev.width,
                        AnimatableProperty.MASK_HEIGHT to ev.height,
                        AnimatableProperty.MASK_ROTATION to ev.rotationDeg,
                        AnimatableProperty.MASK_FEATHER to ev.feather,
                        AnimatableProperty.OPACITY to ev.opacity
                    ),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                val updatedMasks = plan.maskLayers.map { if (it.id == mask.id) mask.copy(keyframeChannels = res.channels) else it }
                snapshot.copy(activeEffectsPlan = plan.copy(maskLayers = updatedMasks))
            }

            ActiveKeyframeContext.PIP -> {
                val pip = snapshot.pipClips.find { it.id == targetId } ?: return snapshot
                val localMs = (timeMs - pip.startTimeMs).coerceIn(0L, pip.durationMs.coerceAtLeast(1L))
                val ev = UniversalKeyframeEngine.resolvePipClipAt(pip, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = pip.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(
                        AnimatableProperty.POS_X to ev.x,
                        AnimatableProperty.POS_Y to ev.y,
                        AnimatableProperty.SCALE_X to ev.widthFrac,
                        AnimatableProperty.ROTATION to ev.rotationDeg,
                        AnimatableProperty.OPACITY to ev.opacity,
                        AnimatableProperty.MASK_FEATHER to ev.maskFeather,
                        AnimatableProperty.BLUR_RADIUS to ev.blurRadius
                    ),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                snapshot.copy(pipClips = snapshot.pipClips.map {
                    if (it.id == pip.id) it.copy(keyframeChannels = res.channels) else it
                })
            }

            ActiveKeyframeContext.VISUAL_EFFECT -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val fx = plan.visualEffects.find { it.id == targetId } ?: return snapshot
                val localMs = (timeMs - fx.startMs).coerceIn(0L, fx.durationMs.coerceAtLeast(1L))
                val curInt = UniversalKeyframeEngine.resolveVisualFxIntensity(fx, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = fx.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(AnimatableProperty.FX_INTENSITY to curInt),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                snapshot.copy(activeEffectsPlan = plan.copy(
                    visualEffects = plan.visualEffects.map {
                        if (it.id == fx.id) it.copy(keyframeChannels = res.channels) else it
                    }
                ))
            }

            ActiveKeyframeContext.COMBO_ANIM -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val anim = plan.comboAnimations.find { it.id == targetId } ?: return snapshot
                val localMs = (timeMs - anim.startMs).coerceIn(0L, anim.durationMs.coerceAtLeast(1L))
                val curInt = UniversalKeyframeEngine.resolveComboAnimIntensity(anim, timeMs)
                val res = UniversalKeyframeEngine.toggleKeyframeBundle(
                    channels = anim.keyframeChannels,
                    localTimeMs = localMs,
                    propertiesWithCurrentValues = mapOf(AnimatableProperty.FX_INTENSITY to curInt),
                    toleranceMs = KF_SNAP_TOLERANCE_MS
                )
                snapshot.copy(activeEffectsPlan = plan.copy(
                    comboAnimations = plan.comboAnimations.map {
                        if (it.id == anim.id) it.copy(keyframeChannels = res.channels) else it
                    }
                ))
            }

            ActiveKeyframeContext.VIDEO_CAMERA -> {
                val plan = snapshot.activeEffectsPlan ?: CompiledEffectsPlan(name = "Keyframes")
                val list = plan.cameraKeyframes.toMutableList()
                val nearIdx = list.indexOfFirst { abs(it.timeMs - timeMs) <= KF_SNAP_TOLERANCE_MS }
                if (nearIdx >= 0) {
                    list.removeAt(nearIdx)
                    snapshot.copy(activeEffectsPlan = plan.copy(cameraKeyframes = list.sortedBy { it.timeMs }))
                } else {
                    val sample = interpolateCameraKeyframes(list, timeMs)
                    val created = EffectsCameraKeyframe(
                        id = "kf_${UUID.randomUUID().toString().take(8)}",
                        timeMs = timeMs.coerceAtLeast(0L),
                        scale = sample.scale,
                        panX = sample.panX,
                        panY = sample.panY,
                        rotationDeg = sample.rotationDeg,
                        easing = "ease_out_1"
                    )
                    list += created
                    snapshot.copy(activeEffectsPlan = plan.copy(cameraKeyframes = list.sortedBy { it.timeMs }))
                }
            }

            ActiveKeyframeContext.NONE -> snapshot
        }
    }

    fun applyCurveToActiveSegment(
        snapshot: EditSnapshot,
        ctxState: ContextKeyframeState,
        curve: EasingCurve
    ): EditSnapshot {
        val targetId = ctxState.targetId
        return when (ctxState.context) {
            ActiveKeyframeContext.TEXT -> snapshot.copy(textClips = snapshot.textClips.map { tc ->
                if (tc.id == targetId) tc.copy(
                    keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                        tc.keyframeChannels, ctxState.segmentStartLocalMs, curve
                    )
                ) else tc
            })

            ActiveKeyframeContext.STICKY -> snapshot.copy(stickyClips = snapshot.stickyClips.map { sc ->
                if (sc.id == targetId) sc.copy(
                    keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                        sc.keyframeChannels, ctxState.segmentStartLocalMs, curve
                    )
                ) else sc
            })

            ActiveKeyframeContext.MASK -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val targetMask = plan.maskLayers.find { it.id == targetId } ?: plan.maskLayers.lastOrNull() ?: return snapshot
                val updated = targetMask.copy(
                    keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                        targetMask.keyframeChannels, ctxState.segmentStartLocalMs, curve
                    )
                )
                snapshot.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers.map { if (it.id == targetMask.id) updated else it }))
            }

            ActiveKeyframeContext.PIP -> snapshot.copy(pipClips = snapshot.pipClips.map { pc ->
                if (pc.id == targetId) pc.copy(
                    keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                        pc.keyframeChannels, ctxState.segmentStartLocalMs, curve
                    )
                ) else pc
            })

            ActiveKeyframeContext.VISUAL_EFFECT -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                snapshot.copy(activeEffectsPlan = plan.copy(
                    visualEffects = plan.visualEffects.map { fx ->
                        if (fx.id == targetId) fx.copy(
                            keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                                fx.keyframeChannels, ctxState.segmentStartLocalMs, curve
                            )
                        ) else fx
                    }
                ))
            }

            ActiveKeyframeContext.COMBO_ANIM -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                snapshot.copy(activeEffectsPlan = plan.copy(
                    comboAnimations = plan.comboAnimations.map { an ->
                        if (an.id == targetId) an.copy(
                            keyframeChannels = UniversalKeyframeEngine.applyEasingAtSegmentStart(
                                an.keyframeChannels, ctxState.segmentStartLocalMs, curve
                            )
                        ) else an
                    }
                ))
            }

            ActiveKeyframeContext.VIDEO_CAMERA -> {
                val plan = snapshot.activeEffectsPlan ?: return snapshot
                val endId = ctxState.cameraSegmentEndId ?: return snapshot
                val (easingName, bez) = curveToLegacy(curve)
                snapshot.copy(activeEffectsPlan = plan.copy(
                    cameraKeyframes = plan.cameraKeyframes.map { kf ->
                        if (kf.id == endId) kf.copy(easing = easingName, cubicBezier = bez) else kf
                    }
                ))
            }

            ActiveKeyframeContext.NONE -> snapshot
        }
    }

    // ---- Smart Auto-Keyframe Recorders for Direct Manipulation in Every Tool ----

    fun autoRecordStickyChange(
        rawClip: StickyClipItem,
        resolvedBefore: StickyClipItem,
        after: StickyClipItem,
        globalTimeMs: Long
    ): StickyClipItem {
        if (!UniversalKeyframeEngine.hasAnyKeyframes(rawClip.keyframeChannels)) return after
        val localMs = (globalTimeMs - rawClip.startMs).coerceIn(0L, rawClip.durationMs.coerceAtLeast(1L))
        val deltas = mutableMapOf<AnimatableProperty, Float>()
        if (abs(after.posX - resolvedBefore.posX) > 0.00001f) deltas[AnimatableProperty.POS_X] = after.posX
        if (abs(after.posY - resolvedBefore.posY) > 0.00001f) deltas[AnimatableProperty.POS_Y] = after.posY
        if (abs(after.scale - resolvedBefore.scale) > 0.0001f) deltas[AnimatableProperty.SCALE_X] = after.scale
        if (abs(after.rotationDeg - resolvedBefore.rotationDeg) > 0.005f) deltas[AnimatableProperty.ROTATION] = after.rotationDeg
        if (abs(after.rotateXDeg - resolvedBefore.rotateXDeg) > 0.005f) deltas[AnimatableProperty.ROTATE_X] = after.rotateXDeg
        if (abs(after.rotateYDeg - resolvedBefore.rotateYDeg) > 0.005f) deltas[AnimatableProperty.ROTATE_Y] = after.rotateYDeg
        if (abs(after.opacity - resolvedBefore.opacity) > 0.0005f) deltas[AnimatableProperty.OPACITY] = after.opacity
        if (deltas.isEmpty()) {
            return after.copy(
                posX = rawClip.posX,
                posY = rawClip.posY,
                scale = rawClip.scale,
                rotationDeg = rawClip.rotationDeg,
                rotateXDeg = rawClip.rotateXDeg,
                rotateYDeg = rawClip.rotateYDeg,
                opacity = rawClip.opacity,
                keyframeChannels = rawClip.keyframeChannels
            )
        }
        if (AnimatableProperty.POS_X in deltas || AnimatableProperty.POS_Y in deltas) {
            deltas[AnimatableProperty.POS_X] = after.posX
            deltas[AnimatableProperty.POS_Y] = after.posY
        }
        val nextCh = UniversalKeyframeEngine.autoRecordIfKeyframed(
            channels = rawClip.keyframeChannels,
            localTimeMs = localMs,
            updates = deltas,
            toleranceMs = KF_SNAP_TOLERANCE_MS
        )
        return after.copy(
            posX = rawClip.posX,
            posY = rawClip.posY,
            scale = rawClip.scale,
            rotationDeg = rawClip.rotationDeg,
            rotateXDeg = rawClip.rotateXDeg,
            rotateYDeg = rawClip.rotateYDeg,
            opacity = rawClip.opacity,
            keyframeChannels = nextCh
        )
    }

    fun autoRecordTextChange(
        raw: TextClipItem,
        resolvedBefore: TextClipItem,
        after: TextClipItem,
        globalTimeMs: Long
    ): TextClipItem {
        if (!UniversalKeyframeEngine.hasAnyKeyframes(raw.keyframeChannels)) return after
        val localMs = (globalTimeMs - raw.startMs).coerceIn(0L, raw.durationMs.coerceAtLeast(1L))
        val deltas = mutableMapOf<AnimatableProperty, Float>()
        if (abs(after.posX - resolvedBefore.posX) > 0.00001f) deltas[AnimatableProperty.POS_X] = after.posX
        if (abs(after.posY - resolvedBefore.posY) > 0.00001f) deltas[AnimatableProperty.POS_Y] = after.posY
        if (abs(after.scale - resolvedBefore.scale) > 0.0001f) deltas[AnimatableProperty.SCALE_X] = after.scale
        if (abs(after.rotationDeg - resolvedBefore.rotationDeg) > 0.005f) deltas[AnimatableProperty.ROTATION] = after.rotationDeg
        if (abs(after.opacity - resolvedBefore.opacity) > 0.0005f) deltas[AnimatableProperty.OPACITY] = after.opacity
        if (abs(after.letterSpacing - resolvedBefore.letterSpacing) > 0.0005f) deltas[AnimatableProperty.TEXT_TRACKING] = after.letterSpacing
        if (deltas.isEmpty()) {
            return after.copy(
                posX = raw.posX,
                posY = raw.posY,
                scale = raw.scale,
                rotationDeg = raw.rotationDeg,
                opacity = raw.opacity,
                letterSpacing = raw.letterSpacing,
                keyframeChannels = raw.keyframeChannels
            )
        }
        // Keep X & Y coupled whenever moving so slow axis movement never snaps back
        if (AnimatableProperty.POS_X in deltas || AnimatableProperty.POS_Y in deltas) {
            deltas[AnimatableProperty.POS_X] = after.posX
            deltas[AnimatableProperty.POS_Y] = after.posY
        }
        val nextCh = UniversalKeyframeEngine.autoRecordIfKeyframed(
            channels = raw.keyframeChannels,
            localTimeMs = localMs,
            updates = deltas,
            toleranceMs = KF_SNAP_TOLERANCE_MS
        )
        return after.copy(
            posX = raw.posX,
            posY = raw.posY,
            scale = raw.scale,
            rotationDeg = raw.rotationDeg,
            opacity = raw.opacity,
            letterSpacing = raw.letterSpacing,
            keyframeChannels = nextCh
        )
    }

    fun autoRecordPipChange(
        raw: PipClipItem,
        resolvedBefore: PipClipItem,
        after: PipClipItem,
        globalTimeMs: Long
    ): PipClipItem {
        if (!UniversalKeyframeEngine.hasAnyKeyframes(raw.keyframeChannels)) return after
        val localMs = (globalTimeMs - raw.startTimeMs).coerceIn(0L, raw.durationMs.coerceAtLeast(1L))
        val deltas = mutableMapOf<AnimatableProperty, Float>()
        if (abs(after.x - resolvedBefore.x) > 0.00001f) deltas[AnimatableProperty.POS_X] = after.x
        if (abs(after.y - resolvedBefore.y) > 0.00001f) deltas[AnimatableProperty.POS_Y] = after.y
        if (abs(after.widthFrac - resolvedBefore.widthFrac) > 0.0001f) deltas[AnimatableProperty.SCALE_X] = after.widthFrac
        if (abs(after.rotationDeg - resolvedBefore.rotationDeg) > 0.005f) deltas[AnimatableProperty.ROTATION] = after.rotationDeg
        if (abs(after.opacity - resolvedBefore.opacity) > 0.0005f) deltas[AnimatableProperty.OPACITY] = after.opacity
        if (abs(after.maskFeather - resolvedBefore.maskFeather) > 0.0005f) deltas[AnimatableProperty.MASK_FEATHER] = after.maskFeather
        if (abs(after.blurRadius - resolvedBefore.blurRadius) > 0.02f) deltas[AnimatableProperty.BLUR_RADIUS] = after.blurRadius
        if (deltas.isEmpty()) {
            return after.copy(
                x = raw.x,
                y = raw.y,
                widthFrac = raw.widthFrac,
                rotationDeg = raw.rotationDeg,
                opacity = raw.opacity,
                maskFeather = raw.maskFeather,
                blurRadius = raw.blurRadius,
                keyframeChannels = raw.keyframeChannels
            )
        }
        // Keep X & Y coupled whenever moving so slow diagonal drags never freeze/snap back
        if (AnimatableProperty.POS_X in deltas || AnimatableProperty.POS_Y in deltas) {
            deltas[AnimatableProperty.POS_X] = after.x
            deltas[AnimatableProperty.POS_Y] = after.y
        }
        val nextCh = UniversalKeyframeEngine.autoRecordIfKeyframed(
            channels = raw.keyframeChannels,
            localTimeMs = localMs,
            updates = deltas,
            toleranceMs = KF_SNAP_TOLERANCE_MS
        )
        return after.copy(
            x = raw.x,
            y = raw.y,
            widthFrac = raw.widthFrac,
            rotationDeg = raw.rotationDeg,
            opacity = raw.opacity,
            maskFeather = raw.maskFeather,
            blurRadius = raw.blurRadius,
            keyframeChannels = nextCh
        )
    }

    fun autoRecordMaskChange(
        raw: EffectsMaskLayer,
        resolvedBefore: EffectsMaskLayer,
        after: EffectsMaskLayer,
        globalTimeMs: Long
    ): EffectsMaskLayer {
        if (!UniversalKeyframeEngine.hasAnyKeyframes(raw.keyframeChannels)) return after
        val localMs = (globalTimeMs - raw.startMs).coerceIn(0L, raw.durationMs.coerceAtLeast(1L))
        val deltas = mutableMapOf<AnimatableProperty, Float>()
        if (abs(after.x - resolvedBefore.x) > 0.0005f) deltas[AnimatableProperty.MASK_POS_X] = after.x
        if (abs(after.y - resolvedBefore.y) > 0.0005f) deltas[AnimatableProperty.MASK_POS_Y] = after.y
        if (abs(after.width - resolvedBefore.width) > 0.001f) deltas[AnimatableProperty.MASK_WIDTH] = after.width
        if (abs(after.height - resolvedBefore.height) > 0.001f) deltas[AnimatableProperty.MASK_HEIGHT] = after.height
        if (abs(after.rotationDeg - resolvedBefore.rotationDeg) > 0.05f) deltas[AnimatableProperty.MASK_ROTATION] = after.rotationDeg
        if (abs(after.feather - resolvedBefore.feather) > 0.002f) deltas[AnimatableProperty.MASK_FEATHER] = after.feather
        if (abs(after.opacity - resolvedBefore.opacity) > 0.002f) deltas[AnimatableProperty.OPACITY] = after.opacity
        if (deltas.isEmpty()) return after
        val nextCh = UniversalKeyframeEngine.autoRecordIfKeyframed(
            channels = raw.keyframeChannels,
            localTimeMs = localMs,
            updates = deltas,
            toleranceMs = KF_SNAP_TOLERANCE_MS
        )
        return after.copy(
            x = raw.x,
            y = raw.y,
            width = raw.width,
            height = raw.height,
            rotationDeg = raw.rotationDeg,
            feather = raw.feather,
            opacity = raw.opacity,
            keyframeChannels = nextCh
        )
    }
}

/**
 * CapCut-style In-Place Transport Bar Diamond Button (◇+ / ◆-) + optional Curve Graph pill (∿).
 * Never opens a big modal window on tap — directly adds/removes a diamond on the active timeline clip!
 */
@Composable
fun SmartTransportKeyframeControls(
    snapshot: EditSnapshot,
    currentTimeMsState: StateFlow<Long>,
    isVideoClipSelected: Boolean,
    isCanvasToolMode: Boolean = false,
    isTextToolMode: Boolean,
    selectedTextClipId: String?,
    isStickyToolMode: Boolean = false,
    selectedStickyClipId: String? = null,
    isMaskToolMode: Boolean,
    selectedMaskLayerId: String? = null,
    isPipToolMode: Boolean,
    selectedPipClipId: String?,
    isEffectToolMode: Boolean,
    selectedEffectClipId: String?,
    isAnimToolMode: Boolean,
    selectedAnimClipId: String?,
    isGraphOpen: Boolean,
    onToggleKeyframe: (ContextKeyframeState, Long) -> Unit,
    onToggleGraph: (ContextKeyframeState) -> Unit
) {
    var ctxState by remember(
        snapshot, isVideoClipSelected, isCanvasToolMode, isTextToolMode, selectedTextClipId, isStickyToolMode, selectedStickyClipId,
        isMaskToolMode, isPipToolMode, selectedPipClipId,
        isEffectToolMode, selectedEffectClipId, isAnimToolMode, selectedAnimClipId
    ) {
        mutableStateOf(
            ContextKeyframeRouter.resolveState(
                snapshot = snapshot,
                timeMs = currentTimeMsState.value,
                isVideoClipSelected = isVideoClipSelected,
                isCanvasToolMode = isCanvasToolMode,
                isTextToolMode = isTextToolMode,
                selectedTextClipId = selectedTextClipId,
                isStickyToolMode = isStickyToolMode,
                selectedStickyClipId = selectedStickyClipId,
                isMaskToolMode = isMaskToolMode,
            selectedMaskLayerId = selectedMaskLayerId,
                isPipToolMode = isPipToolMode,
                selectedPipClipId = selectedPipClipId,
                isEffectToolMode = isEffectToolMode,
                selectedEffectClipId = selectedEffectClipId,
                isAnimToolMode = isAnimToolMode,
                selectedAnimClipId = selectedAnimClipId
            )
        )
    }
    LaunchedEffect(
        currentTimeMsState, snapshot, isVideoClipSelected, isCanvasToolMode, isTextToolMode, selectedTextClipId, isStickyToolMode, selectedStickyClipId,
        isMaskToolMode, isPipToolMode, selectedPipClipId,
        isEffectToolMode, selectedEffectClipId, isAnimToolMode, selectedAnimClipId
    ) {
        currentTimeMsState.collect { tMs ->
            val next = ContextKeyframeRouter.resolveState(
                snapshot = snapshot,
                timeMs = tMs,
                isVideoClipSelected = isVideoClipSelected,
                isCanvasToolMode = isCanvasToolMode,
                isTextToolMode = isTextToolMode,
                selectedTextClipId = selectedTextClipId,
                isStickyToolMode = isStickyToolMode,
                selectedStickyClipId = selectedStickyClipId,
                isMaskToolMode = isMaskToolMode,
            selectedMaskLayerId = selectedMaskLayerId,
                isPipToolMode = isPipToolMode,
                selectedPipClipId = selectedPipClipId,
                isEffectToolMode = isEffectToolMode,
                selectedEffectClipId = selectedEffectClipId,
                isAnimToolMode = isAnimToolMode,
                selectedAnimClipId = selectedAnimClipId
            )
            // Only recompose transport diamond when button state/icon actually changes (0 recomps/sec during playback!)
            val cur = ctxState
            if (cur.segmentLabel != next.segmentLabel ||
                cur.isEnabled != next.isEnabled ||
                cur.hasKeyframeAtPlayhead != next.hasKeyframeAtPlayhead ||
                cur.hasAnyKeyframes != next.hasAnyKeyframes ||
                cur.canEditCurve != next.canEditCurve ||
                cur.currentCurve != next.currentCurve
            ) {
                ctxState = next
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (ctxState.canEditCurve || isGraphOpen) {
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (isGraphOpen) StudioCyan.copy(alpha = 0.24f) else Color(0xFF23232D))
                    .border(1.dp, if (isGraphOpen) StudioCyan else Color(0xFF3A3A48), RoundedCornerShape(7.dp))
                    .clickable { onToggleGraph(ctxState) }
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "∿",
                    color = if (isGraphOpen) StudioCyan else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val onKf = ctxState.hasKeyframeAtPlayhead
        val activeTint = when {
            !ctxState.isEnabled -> Color(0xFF666672)
            onKf -> StudioAmber
            ctxState.hasAnyKeyframes -> Color.White
            else -> Color(0xFFE0E0EA)
        }

        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (onKf) StudioAmber.copy(alpha = 0.16f) else Color.Transparent)
                .clickable(enabled = ctxState.isEnabled) {
                    onToggleKeyframe(ctxState, currentTimeMsState.value)
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(20.dp)) {
                val cx = size.width * 0.44f
                val cy = size.height * 0.52f
                val r = size.minDimension * 0.31f
                val diamond = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                if (onKf) {
                    drawPath(diamond, color = activeTint)
                } else {
                    drawPath(diamond, color = activeTint, style = Stroke(width = 2.1f))
                }
                // CapCut mini "+" (add) or "-" (remove) badge at top-right of diamond
                val bx = size.width * 0.80f
                val by = size.height * 0.22f
                val arm = 3.2f
                drawLine(
                    color = if (onKf) Color(0xFFFF6B6B) else activeTint,
                    start = Offset(bx - arm, by),
                    end = Offset(bx + arm, by),
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round
                )
                if (!onKf) {
                    drawLine(
                        color = activeTint,
                        start = Offset(bx, by - arm),
                        end = Offset(bx, by + arm),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
