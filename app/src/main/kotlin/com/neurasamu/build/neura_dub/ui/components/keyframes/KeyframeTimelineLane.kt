package com.neurasamu.build.neura_dub.ui.components.keyframes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.ui.components.InShotTimelineConstants
import com.neurasamu.build.neura_dub.ui.components.TextTimelineConstants
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan

@Composable
fun KeyframeTimelineLane(
    keyframes: List<EffectsCameraKeyframe>,
    selectedKeyframeId: String?,
    totalDurationMs: Long,
    pxPerSec: Float,
    onSelectAndJump: (String, Long) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onMoveKeyframe: (String, Long) -> Unit
) {
    val trackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
    val sorted = remember(keyframes) { keyframes.sortedBy { it.timeMs } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackH)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF151924))
    ) {
        // Subtle connecting interpolation rail between first and last diamond
        if (sorted.size >= 2) {
            val firstDp = ((sorted.first().timeMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
            val spanDp = (((sorted.last().timeMs - sorted.first().timeMs) / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP)
                .coerceAtLeast(4f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = firstDp)
                    .height(2.dp)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(width = spanDp, height = 2.dp)
                        .background(StudioCyan.copy(alpha = 0.55f))
                )
            }
        } else if (sorted.isEmpty()) {
            Text(
                text = "Tap + Keyframe below or pinch preview to add diamond",
                color = Color(0xFF7B859A),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        sorted.forEach { kf ->
            key(kf.id.ifBlank { "kf_${kf.timeMs}" }) {
                KeyframeDiamondMarker(
                    kf = kf,
                    isSelected = kf.id == selectedKeyframeId,
                    totalDurationMs = totalDurationMs,
                    pxPerSec = pxPerSec,
                    onSelectAndJump = onSelectAndJump,
                    onDragStart = onDragStart,
                    onDragEnd = onDragEnd,
                    onMoveKeyframe = onMoveKeyframe
                )
            }
        }
    }
}

@Composable
private fun KeyframeDiamondMarker(
    kf: EffectsCameraKeyframe,
    isSelected: Boolean,
    totalDurationMs: Long,
    pxPerSec: Float,
    onSelectAndJump: (String, Long) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onMoveKeyframe: (String, Long) -> Unit
) {
    val latestKf by rememberUpdatedState(kf)
    val latestSelect by rememberUpdatedState(onSelectAndJump)
    val latestStart by rememberUpdatedState(onDragStart)
    val latestEnd by rememberUpdatedState(onDragEnd)
    val latestMove by rememberUpdatedState(onMoveKeyframe)

    var isDragging by remember(kf.id) { mutableStateOf(false) }
    var dragTx by remember(kf.id) { mutableFloatStateOf(0f) }

    val markerSizeDp = 26.dp
    val centerXDp = ((kf.timeMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
    val leftDp = (centerXDp - markerSizeDp / 2).coerceAtLeast((-10).dp)

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 12f else 4f)
            .offset(x = leftDp, y = ((TextTimelineConstants.TEXT_TRACK_HEIGHT_DP - 26f) * 0.5f).dp)
            .graphicsLayer { translationX = dragTx }
            .size(markerSizeDp)
            .pointerInput(kf.id, pxPerSec) {
                detectTapGestures(
                    onTap = { latestSelect(latestKf.id, latestKf.timeMs) }
                )
            }
            .pointerInput(kf.id, pxPerSec, totalDurationMs) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dragTx = 0f
                        latestStart()
                        latestSelect(latestKf.id, latestKf.timeMs)
                    },
                    onDragEnd = {
                        val deltaMs = ((dragTx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                        val targetMs = (latestKf.timeMs + deltaMs).coerceIn(0L, totalDurationMs.coerceAtLeast(100L))
                        isDragging = false
                        dragTx = 0f
                        latestMove(latestKf.id, targetMs)
                        latestEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        dragTx = 0f
                        latestEnd()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragTx += dragAmount
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            val p = Path().apply {
                moveTo(w * 0.5f, 1.5f)
                lineTo(w - 1.5f, h * 0.5f)
                lineTo(w * 0.5f, h - 1.5f)
                lineTo(1.5f, h * 0.5f)
                close()
            }
            val fill = if (isSelected || isDragging) StudioAmber else StudioCyan
            drawPath(path = p, color = fill)
            drawPath(
                path = p,
                color = Color.White,
                style = Stroke(width = if (isSelected || isDragging) 2.2f else 1.3f)
            )
        }
    }
}
