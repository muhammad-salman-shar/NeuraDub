package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.TextClipItem
import kotlinx.coroutines.flow.StateFlow

@Composable
fun EffectsStageOverlay(
    effectsPlan: CompiledEffectsPlan?,
    currentTimeMsState: StateFlow<Long>,
    bypassEffects: Boolean = false,
    behindTextClips: List<TextClipItem> = emptyList(),
    modifier: Modifier = Modifier
) {
    if (bypassEffects || effectsPlan == null || effectsPlan.isEmpty()) return

    // Early bailout: if only cameraKeyframes / speedRamps / colorGrade exist, zero canvas work is needed!
    val hasCanvasRelevantItems = remember(effectsPlan, behindTextClips) {
        effectsPlan.collageLayers.isNotEmpty() ||
            effectsPlan.cutoutReveals.isNotEmpty() ||
            effectsPlan.motionGraphics.isNotEmpty() ||
            effectsPlan.overlayLayers.isNotEmpty() ||
            effectsPlan.maskLayers.isNotEmpty() ||
            effectsPlan.visualEffects.isNotEmpty() ||
            effectsPlan.subjectFxLayers.isNotEmpty() ||
            effectsPlan.transitions.isNotEmpty() ||
            effectsPlan.comboAnimations.isNotEmpty() ||
            behindTextClips.isNotEmpty()
    }
    if (!hasCanvasRelevantItems) return

    // Draw-phase only time state: NEVER recomposes this composable at 60fps!
    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveTimeState.longValue = t }
    }

    val hasLayers = remember(effectsPlan, behindTextClips) {
        effectsPlan.collageLayers.isNotEmpty() ||
            effectsPlan.cutoutReveals.isNotEmpty() ||
            effectsPlan.motionGraphics.isNotEmpty() ||
            effectsPlan.overlayLayers.isNotEmpty() ||
            effectsPlan.maskLayers.isNotEmpty() ||
            effectsPlan.subjectFxLayers.isNotEmpty() ||
            effectsPlan.visualEffects.any { it.scope == "subject" || it.compoundOverlays.isNotEmpty() } ||
            behindTextClips.isNotEmpty()
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val currentTimeMs = liveTimeState.longValue
        val eval = EffectsMotionEngine.evaluate(effectsPlan, currentTimeMs)
        if (!eval.hasOverlayFx() && !hasLayers) return@Canvas
        drawIntoCanvas { canvas ->
            try {
                EffectsMotionEngine.drawEffectsCanvasOverlay(
                    canvas = canvas.nativeCanvas,
                    eval = eval,
                    w = size.width,
                    h = size.height,
                    plan = effectsPlan,
                    globalTimeMs = currentTimeMs,
                    behindTextClips = behindTextClips
                )
            } catch (_: Throwable) {
            }
        }
    }
}
