package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import java.util.Locale
import kotlin.math.abs

private data class SpeedCurvePreset(
    val id: String,
    val label: String,
    val points: List<Pair<Float, Float>> // (normTime 0..1, speed 0.2..3.0)
)

private val CURVE_PRESETS = listOf(
    SpeedCurvePreset("none", "None", emptyList()),
    SpeedCurvePreset("montage", "Montage", listOf(0f to 1.0f, 0.22f to 2.2f, 0.50f to 0.35f, 0.78f to 1.8f, 1f to 1.0f)),
    SpeedCurvePreset("hero", "Hero", listOf(0f to 1.4f, 0.30f to 2.4f, 0.55f to 0.30f, 0.78f to 0.45f, 1f to 1.5f)),
    SpeedCurvePreset("bullet", "Bullet", listOf(0f to 2.4f, 0.25f to 0.35f, 0.55f to 0.30f, 0.80f to 0.40f, 1f to 2.2f)),
    SpeedCurvePreset("jump_cut", "Jump Cut", listOf(0f to 0.6f, 0.25f to 2.5f, 0.50f to 0.5f, 0.75f to 2.5f, 1f to 0.6f)),
    SpeedCurvePreset("flash_in", "Flash In", listOf(0f to 2.8f, 0.28f to 1.6f, 0.52f to 0.50f, 0.78f to 0.55f, 1f to 0.85f)),
    SpeedCurvePreset("flash_out", "Flash Out", listOf(0f to 0.65f, 0.30f to 0.45f, 0.60f to 0.90f, 0.82f to 2.2f, 1f to 2.8f))
)

/**
 * CapCut-Style Speed Curve Graph Panel (1:1 synced with CompiledEffectsPlan.speedRamps & AI JSON).
 */
@Composable
fun SpeedCurveEditorPanel(
    speedRamps: List<EffectsSpeedRampPoint>,
    totalDurationMs: Long,
    currentTimeMs: Long,
    onSpeedRampsChange: (List<EffectsSpeedRampPoint>) -> Unit
) {
    val safeDur = totalDurationMs.coerceAtLeast(1000L)
    val latestRamps by rememberUpdatedState(speedRamps)
    val latestOnChange by rememberUpdatedState(onSpeedRampsChange)

    var selectedPresetId by remember { mutableStateOf(if (speedRamps.isEmpty()) "none" else "custom") }
    var activeNodeIdx by remember { mutableIntStateOf(-1) }

    // Ensure editable 5-point list when interacting with curve canvas
    val displayPoints: List<Pair<Float, Float>> = remember(speedRamps, safeDur) {
        if (speedRamps.size >= 2) {
            speedRamps.sortedBy { it.timeMs }.map { pt ->
                (pt.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to pt.speed.coerceIn(0.2f, 3.0f)
            }
        } else {
            listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
        }
    }

    fun emitPoints(pts: List<Pair<Float, Float>>) {
        if (pts.isEmpty()) {
            latestOnChange(emptyList())
            return
        }
        val sorted = pts.sortedBy { it.first }
        val converted = sorted.map { (normT, spd) ->
            EffectsSpeedRampPoint(
                timeMs = (normT.coerceIn(0f, 1f) * safeDur).toLong(),
                speed = spd.coerceIn(0.2f, 3.0f),
                easing = "ease_in_out"
            )
        }
        latestOnChange(converted)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. CapCut-Style Visual Curve Presets
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CURVE_PRESETS) { preset ->
                val isSel = selectedPresetId == preset.id
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSel) Color(0xFF172D38) else Color(0xFF1A1A22))
                        .border(
                            width = if (isSel) 1.5.dp else 1.dp,
                            color = if (isSel) StudioCyan else Color(0xFF2E2E3A),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            selectedPresetId = preset.id
                            activeNodeIdx = -1
                            emitPoints(preset.points)
                        }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Mini visual curve sparkline preview inside card
                    Canvas(modifier = Modifier.size(width = 44.dp, height = 22.dp)) {
                        val w = size.width
                        val h = size.height
                        val midY = h * 0.62f
                        drawLine(
                            color = Color(0xFF3E3E4C),
                            start = Offset(0f, midY),
                            end = Offset(w, midY),
                            strokeWidth = 1.5f
                        )
                        if (preset.points.size >= 2) {
                            val path = Path()
                            preset.points.forEachIndexed { idx, (tx, sp) ->
                                val px = tx * w
                                val py = h - ((sp - 0.2f) / 2.8f).coerceIn(0f, 1f) * (h - 4f) - 2f
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path = path,
                                color = if (isSel) StudioCyan else Color(0xFFC084FC),
                                style = Stroke(width = 3f, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Text(
                        text = preset.label,
                        color = if (isSel) StudioCyan else Color(0xFFD0D0DC),
                        fontSize = 10.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // 2. Interactive 5-Node Bezier Speed Curve Graph
        val selectedLabel = if (activeNodeIdx in displayPoints.indices) {
            "Node ${activeNodeIdx + 1}: ${String.format(Locale.US, "%.2fx", displayPoints[activeNodeIdx].second)}"
        } else {
            "Drag any dot up (fast) or down (smooth slow-mo)"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = selectedLabel, color = Color(0xFF9EA6B6), fontSize = 10.5.sp)
            Text(text = "0.2x – 3.0x", color = StudioCyan, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF121218))
                .border(1.dp, Color(0xFF2B2B38), RoundedCornerShape(12.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .pointerInput(safeDur) {
                        detectDragGestures(
                            onDragStart = { pos ->
                                val pts = if (latestRamps.size >= 2) {
                                    latestRamps.sortedBy { it.timeMs }.map {
                                        (it.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to it.speed.coerceIn(0.2f, 3.0f)
                                    }
                                } else {
                                    listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                                }
                                var bestI = -1
                                var bestDist = Float.MAX_VALUE
                                pts.forEachIndexed { idx, (tx, sp) ->
                                    val px = tx * size.width
                                    val py = size.height - ((sp - 0.2f) / 2.8f).coerceIn(0f, 1f) * size.height
                                    val d = abs(pos.x - px) + abs(pos.y - py)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestI = idx
                                    }
                                }
                                if (bestI >= 0) {
                                    activeNodeIdx = bestI
                                    selectedPresetId = "custom"
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val idx = activeNodeIdx
                                val curPts = (if (latestRamps.size >= 2) {
                                    latestRamps.sortedBy { it.timeMs }.map {
                                        (it.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to it.speed.coerceIn(0.2f, 3.0f)
                                    }
                                } else {
                                    listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                                }).toMutableList()
                                if (idx !in curPts.indices) return@detectDragGestures
                                val newSpeed = (0.2f + (1f - (change.position.y / size.height.coerceAtLeast(1))) * 2.8f)
                                    .coerceIn(0.2f, 3.0f)
                                val newNormX = when (idx) {
                                    0 -> 0f
                                    curPts.lastIndex -> 1f
                                    else -> {
                                        val minX = curPts[idx - 1].first + 0.06f
                                        val maxX = curPts[idx + 1].first - 0.06f
                                        (change.position.x / size.width.coerceAtLeast(1)).coerceIn(minX, maxX)
                                    }
                                }
                                curPts[idx] = newNormX to newSpeed
                                emitPoints(curPts)
                            },
                            onDragEnd = { activeNodeIdx = -1 },
                            onDragCancel = { activeNodeIdx = -1 }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                fun speedToY(sp: Float): Float = h - ((sp - 0.2f) / 2.8f).coerceIn(0f, 1f) * h

                // 1.0x reference line
                val y1x = speedToY(1.0f)
                drawLine(
                    color = Color(0xFF475569),
                    start = Offset(0f, y1x),
                    end = Offset(w, y1x),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                // Live playhead vertical indicator
                val playX = (currentTimeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) * w
                drawLine(
                    color = Color.White.copy(alpha = 0.45f),
                    start = Offset(playX, 0f),
                    end = Offset(playX, h),
                    strokeWidth = 2f
                )

                // Smooth Catmull/Cubic curve path
                val coords = displayPoints.map { (tx, sp) -> Offset(tx * w, speedToY(sp)) }
                if (coords.size >= 2) {
                    val curvePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 0 until coords.lastIndex) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val midX = (p0.x + p1.x) * 0.5f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(coords.last().x, h)
                        lineTo(coords.first().x, h)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(StudioCyan.copy(alpha = 0.26f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = curvePath,
                        color = StudioCyan,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )
                }

                // Draggable nodes
                coords.forEachIndexed { idx, pt ->
                    val isAct = idx == activeNodeIdx
                    drawCircle(
                        color = if (isAct) Color.White else StudioCyan,
                        radius = if (isAct) 12f else 9f,
                        center = pt
                    )
                    drawCircle(
                        color = Color(0xFF121218),
                        radius = if (isAct) 5f else 4f,
                        center = pt
                    )
                }
            }
        }
    }
}
