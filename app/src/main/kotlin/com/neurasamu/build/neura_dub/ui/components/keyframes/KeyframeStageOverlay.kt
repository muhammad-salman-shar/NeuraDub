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
    val currentTimeMs by currentTimeMsState.collectAsState()
    val density = LocalDensity.current
    val latestTimeMs by rememberUpdatedState(currentTimeMs)
    val latestUpsert by rememberUpdatedState(onUpsertTransformAtTime)

    var showSnapH by remember { mutableStateOf(false) }
    var showSnapV by remember { mutableStateOf(false) }

    val eval = remember(keyframes, currentTimeMs) {
        interpolateCameraKeyframes(keyframes, currentTimeMs)
    }
    val onExisting = remember(keyframes, currentTimeMs) {
        keyframes.any { abs(it.timeMs - currentTimeMs) <= 120L }
    }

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
                                    latestUpsert(latestTimeMs, zoom, dpx, dpy, rot)
                                    val cur = interpolateCameraKeyframes(keyframes, latestTimeMs)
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

            // Live Keyframe Transform HUD Pill at top-left
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xB810141D))
                    .border(
                        1.dp,
                        if (onExisting) StudioAmber else StudioCyan.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val tag = if (onExisting) "◆ KF" else "◇ LIVE"
                val txt = String.format(
                    Locale.US,
                    "%s · %.2fx · %.0f°",
                    tag,
                    eval.scale,
                    eval.rotationDeg
                )
                Text(
                    text = txt,
                    color = if (onExisting) StudioAmber else StudioCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
