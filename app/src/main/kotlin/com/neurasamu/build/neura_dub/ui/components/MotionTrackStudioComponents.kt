package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import kotlinx.coroutines.flow.StateFlow

private data class TrackTargetItem(
    val type: String,
    val id: String,
    val label: String
)

private val REFRAME_RATIO_OPTIONS = listOf(
    "9:16" to "9:16 Reels",
    "4:5" to "4:5 Feed",
    "1:1" to "1:1 Square",
    "16:9" to "16:9 Wide"
)

/**
 * Interactive stage crosshair reticle for Build 18 Motion Tracking.
 * Tap or drag anywhere on the preview stage to place the ZNCC patch tracking anchor.
 */
@Composable
fun MotionTrackStageOverlay(
    seedX: Float,
    seedY: Float,
    onSeedChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val latestOnChange by rememberUpdatedState(onSeedChange)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(stageW, stageH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val nx0 = (down.position.x / stageW).coerceIn(0.04f, 0.96f)
                        val ny0 = (down.position.y / stageH).coerceIn(0.04f, 0.96f)
                        latestOnChange(nx0, ny0)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.firstOrNull { it.pressed } ?: break
                            val nx = (active.position.x / stageW).coerceIn(0.04f, 0.96f)
                            val ny = (active.position.y / stageH).coerceIn(0.04f, 0.96f)
                            latestOnChange(nx, ny)
                            active.consume()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = seedX.coerceIn(0.04f, 0.96f) * size.width
                val cy = seedY.coerceIn(0.04f, 0.96f) * size.height
                val boxHalf = (minOf(size.width, size.height) * 0.085f).coerceIn(22f, 54f)
                val bracket = boxHalf * 0.45f
                val strokeW = 3.2f

                // Outer translucent dark halo for contrast on bright scenes
                drawCircle(
                    color = Color.Black.copy(alpha = 0.45f),
                    radius = boxHalf * 1.15f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4f)
                )
                // Target ring
                drawCircle(
                    color = StudioCyan.copy(alpha = 0.78f),
                    radius = boxHalf * 0.55f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2f)
                )
                // Center dot
                drawCircle(
                    color = StudioAmber,
                    radius = 4.5f,
                    center = Offset(cx, cy)
                )
                // Crosshair ticks
                drawLine(StudioCyan, Offset(cx - boxHalf - 8f, cy), Offset(cx - boxHalf * 0.65f, cy), strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(cx + boxHalf * 0.65f, cy), Offset(cx + boxHalf + 8f, cy), strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(cx, cy - boxHalf - 8f), Offset(cx, cy - boxHalf * 0.65f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(cx, cy + boxHalf * 0.65f), Offset(cx, cy + boxHalf + 8f), strokeWidth = 2.2f, cap = StrokeCap.Round)

                // 4 corner brackets
                val l = cx - boxHalf
                val r = cx + boxHalf
                val t = cy - boxHalf
                val b = cy + boxHalf
                // Top-Left
                drawLine(StudioCyan, Offset(l, t), Offset(l + bracket, t), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(l, t), Offset(l, t + bracket), strokeWidth = strokeW, cap = StrokeCap.Round)
                // Top-Right
                drawLine(StudioCyan, Offset(r, t), Offset(r - bracket, t), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(r, t), Offset(r, t + bracket), strokeWidth = strokeW, cap = StrokeCap.Round)
                // Bottom-Left
                drawLine(StudioCyan, Offset(l, b), Offset(l + bracket, b), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(l, b), Offset(l, b - bracket), strokeWidth = strokeW, cap = StrokeCap.Round)
                // Bottom-Right
                drawLine(StudioCyan, Offset(r, b), Offset(r - bracket, b), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(StudioCyan, Offset(r, b), Offset(r, b - bracket), strokeWidth = strokeW, cap = StrokeCap.Round)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0D1118))
                    .border(1.dp, StudioCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Track Anchor ${(seedX * 100).toInt()}%, ${(seedY * 100).toInt()}% · Drag to aim",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Bottom Studio Tool Panel for Build 18:
 * - Tab 0: 1-Tap Auto-Reframe (16:9 -> 9:16 / 4:5 / 1:1 / 16:9 subject-locked camera pan)
 * - Tab 1: Object Motion Track (Bidirectional ZNCC -> PiP / Text / Mask KeyframeChannels)
 */
@Composable
fun MotionTrackToolPanel(
    state: EditSnapshot,
    currentTimeMsState: StateFlow<Long>?,
    seedX: Float,
    seedY: Float,
    onResetSeed: () -> Unit,
    onRunAutoReframe: (targetAspectRatio: String, smoothStrength: Float) -> Unit,
    onRunMotionTrack: (targetType: String, targetId: String, seedX: Float, seedY: Float, seedTimeMs: Long, keepOffset: Boolean) -> Unit,
    onConfirm: () -> Unit
) {
    val targets = remember(state.pipClips, state.textClips, state.activeEffectsPlan?.maskLayers) {
        buildList {
            state.pipClips.forEachIndexed { idx, p ->
                add(TrackTargetItem("pip", p.id, "PiP: ${p.label.ifBlank { "#${idx + 1}" }.take(14)}"))
            }
            state.textClips.forEachIndexed { idx, t ->
                val txt = t.text.replace('\n', ' ').trim().ifBlank { "#${idx + 1}" }.take(14)
                add(TrackTargetItem("text", t.id, "Text: $txt"))
            }
            state.activeEffectsPlan?.maskLayers.orEmpty().forEachIndexed { idx, m ->
                add(TrackTargetItem("mask", m.id, "Mask: ${m.shape.replaceFirstChar { it.uppercase() }} #${idx + 1}"))
            }
        }
    }

    var activeTab by remember { mutableIntStateOf(if (targets.isNotEmpty()) 1 else 0) }
    var selectedRatio by remember {
        mutableStateOf(
            if (state.aspectRatio in setOf("9:16", "4:5", "1:1", "16:9")) state.aspectRatio else "9:16"
        )
    }
    var smoothStrength by remember { mutableFloatStateOf(0.65f) }
    var selectedTargetKey by remember(targets) {
        mutableStateOf(targets.firstOrNull()?.let { "${it.type}:${it.id}" } ?: "")
    }
    var keepOffset by remember { mutableStateOf(true) }

    val selectedTarget = targets.firstOrNull { "${it.type}:${it.id}" == selectedTargetKey } ?: targets.firstOrNull()
    val activeReframeKfCount = state.activeEffectsPlan?.cameraKeyframes?.count { it.id.startsWith("reframe_") } ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(Color(0xFF141418))
            .border(1.dp, Color(0xFF262630), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Motion Track & Auto-Reframe",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (activeTab == 0) {
                        if (activeReframeKfCount > 0) "Subject-locked · $activeReframeKfCount camera keyframes active"
                        else "Offline AI subject lock · Zero black bars"
                    } else {
                        "Drag crosshair on video, pick layer & lock motion"
                    },
                    color = if (activeReframeKfCount > 0 && activeTab == 0) StudioGreen else Color(0xFF8E8E9C),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(StudioCyan.copy(alpha = 0.16f))
                    .border(1.dp, StudioCyan.copy(alpha = 0.6f), CircleShape)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Mode switcher tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0 to "Auto-Reframe", 1 to "Motion Track (${targets.size})").forEach { (idx, title) ->
                val sel = activeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) StudioCyan.copy(alpha = 0.18f) else Color(0xFF1E1E26))
                        .border(
                            width = 1.dp,
                            color = if (sel) StudioCyan else Color(0xFF2D2D38),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { activeTab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (sel) StudioCyan else Color(0xFFB8B8C8),
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        if (activeTab == 0) {
            // Auto-Reframe Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                REFRAME_RATIO_OPTIONS.forEach { (ratio, lbl) ->
                    val sel = selectedRatio == ratio
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (sel) StudioCyan.copy(alpha = 0.2f) else Color(0xFF1F1F28))
                            .border(1.dp, if (sel) StudioCyan else Color(0xFF30303D), RoundedCornerShape(9.dp))
                            .clickable { selectedRatio = ratio }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = lbl,
                            color = if (sel) StudioCyan else Color(0xFFD0D0DC),
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Camera Smoothness", color = Color(0xFFC8C8D6), fontSize = 11.sp)
                    Text("${(smoothStrength * 100).toInt()}%", color = StudioCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = smoothStrength,
                    onValueChange = { smoothStrength = it.coerceIn(0f, 1f) },
                    valueRange = 0f..1f,
                    modifier = Modifier.height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = Color(0xFF2D2D3A)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(StudioCyan)
                    .clickable { onRunAutoReframe(selectedRatio, smoothStrength) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "1-Tap Auto-Reframe ($selectedRatio)",
                    color = Color(0xFF090C10),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            // Object Motion Track Controls
            if (targets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1C1C24))
                        .border(1.dp, Color(0xFF2E2E3A), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Add a PiP, Text, or Mask layer first, then open Track to pin it onto any moving object in the video.",
                        color = Color(0xFFA0A0B0),
                        fontSize = 11.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    targets.forEach { item ->
                        val k = "${item.type}:${item.id}"
                        val sel = selectedTarget != null && "${selectedTarget.type}:${selectedTarget.id}" == k
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (sel) StudioAmber.copy(alpha = 0.2f) else Color(0xFF1F1F28))
                                .border(1.dp, if (sel) StudioAmber else Color(0xFF30303D), RoundedCornerShape(9.dp))
                                .clickable { selectedTargetKey = k }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = item.label,
                                color = if (sel) StudioAmber else Color(0xFFD0D0DC),
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (keepOffset) StudioCyan.copy(alpha = 0.16f) else Color(0xFF1E1E26))
                            .border(1.dp, if (keepOffset) StudioCyan else Color(0xFF2F2F3B), RoundedCornerShape(9.dp))
                            .clickable { keepOffset = !keepOffset }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (keepOffset) "Pin: Keep Offset" else "Pin: Snap to Center",
                            color = if (keepOffset) StudioCyan else Color(0xFFC0C0D0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF1E1E26))
                            .border(1.dp, Color(0xFF2F2F3B), RoundedCornerShape(9.dp))
                            .clickable(onClick = onResetSeed)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Center (${(seedX * 100).toInt()}%, ${(seedY * 100).toInt()}%)",
                            color = Color(0xFFD0D0DC),
                            fontSize = 11.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(StudioAmber)
                        .clickable {
                            val t = selectedTarget ?: return@clickable
                            val seedMs = currentTimeMsState?.value ?: 0L
                            onRunMotionTrack(t.type, t.id, seedX, seedY, seedMs, keepOffset)
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Track Object & Lock ${selectedTarget?.label ?: "Layer"}",
                        color = Color(0xFF090C10),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
