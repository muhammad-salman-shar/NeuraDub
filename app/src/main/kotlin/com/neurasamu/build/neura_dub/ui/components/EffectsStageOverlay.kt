package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
    val currentTimeMs by currentTimeMsState.collectAsState()
    val eval = EffectsMotionEngine.evaluate(effectsPlan, currentTimeMs)
    val hasLayers = effectsPlan.collageLayers.isNotEmpty() ||
        effectsPlan.cutoutReveals.isNotEmpty() ||
        effectsPlan.motionGraphics.isNotEmpty() ||
        effectsPlan.overlayLayers.isNotEmpty() ||
        effectsPlan.maskLayers.isNotEmpty() ||
        behindTextClips.isNotEmpty()
    if (!eval.hasOverlayFx() && !hasLayers) return

    Canvas(modifier = modifier.fillMaxSize()) {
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
