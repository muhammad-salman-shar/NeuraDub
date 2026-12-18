package com.neurasamu.build.neura_dub.ui.components.keyframes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs

/**
 * Direct Stage Gesture Overlay for Keyframe Mode:
 * 1-finger drag pans X/Y, 2-finger pinch/rotate scales & rotates the active keyframe
 * (or auto-inserts a new keyframe at the current playhead) with magnetic center snap guides.
 */
@Composable
fun KeyframeStageOverlay(
    keyframes: List<EffectsCameraKeyframe>,
    currentTimeMsState: StateFlow<Long>,
    onUpsertTransformAtTime: (timeMs: Long, scaleMul: Float, dPanX: Float, dPanY: Float, dRotDeg: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val latestKeyframes by rememberUpdatedState(keyframes)
    val latestUpsert by rememberUpdatedState(onUpsertTransformAtTime)

    var showSnapH by remember { mutableStateOf(false) }
    var showSnapV by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(stageW, stageH) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                val pan = event.calculatePan()
                                val zoom = if (pressed.size >= 2) event.calculateZoom() else 1f
                                val rot = if (pressed.size >= 2) event.calculateRotation() else 0f

                                if (pan != Offset.Zero || abs(zoom - 1f) > 0.002f || abs(rot) > 0.05f) {
                                    val dpx = pan.x / stageW
                                    val dpy = pan.y / stageH
                                    latestUpsert(currentTimeMsState.value, zoom, dpx, dpy, rot)
                                    val cur = interpolateCameraKeyframes(latestKeyframes, currentTimeMsState.value)
                                    showSnapV = abs(cur.panX + dpx) < 0.018f
                                    showSnapH = abs(cur.panY + dpy) < 0.018f
                                    pressed.forEach { it.consume() }
                                }
                            }
                        } finally {
                            showSnapH = false
                            showSnapV = false
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (showSnapV) {
                    drawLine(StudioGreen, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
                }
                if (showSnapH) {
                    drawLine(StudioGreen, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 2f)
                }
            }

            // Isolated HUD pill: only recomposes the tiny pill (throttled), NEVER the full stage!
            KeyframeTransformHudPill(
                keyframes = keyframes,
                currentTimeMsState = currentTimeMsState,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }
    }
}

@Composable
private fun KeyframeTransformHudPill(
    keyframes: List<EffectsCameraKeyframe>,
    currentTimeMsState: StateFlow<Long>,
    modifier: Modifier = Modifier
) {
    val liveMs by currentTimeMsState.collectAsState()
    val eval = remember(keyframes, liveMs / 50L) {
        interpolateCameraKeyframes(keyframes, liveMs)
    }
    val onExisting = remember(keyframes, liveMs / 50L) {
        keyframes.any { abs(it.timeMs - liveMs) <= 120L }
    }
    val badgeColor = if (onExisting) StudioAmber else StudioCyan
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC12121A))
            .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = String.format(
                Locale.US,
                "%s %.0f%%  X:%.0f  Y:%.0f  R:%.0f°",
                if (onExisting) "◆" else "◇",
                eval.scale * 100f,
                eval.panX * 100f,
                eval.panY * 100f,
                eval.rotationDeg
            ),
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
