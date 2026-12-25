package com.neurasamu.build.neura_dub.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

private const val SPEED_MIN = 0.1f

/** Pure-Kotlin safe drag-X clamp preventing empty-range IllegalArgumentException when dots are close. */
internal fun safeClampCurveNodeX(rawX: Float, prevX: Float, nextX: Float, minGapNorm: Float): Float {
    val gap = minGapNorm.coerceIn(0.002f, 0.03f)
    val minX = prevX + gap
    val maxX = nextX - gap
    return if (minX <= maxX) {
        rawX.coerceIn(minX, maxX)
    } else {
        ((prevX + nextX) * 0.5f).coerceIn(0f, 1f)
    }
}

internal fun computeCurveMinGapNorm(durationMs: Long): Float {
    val safeDur = durationMs.coerceAtLeast(500L).toFloat()
    return (160f / safeDur).coerceIn(0.004f, 0.018f)
}
private const val SPEED_MAX = 10.0f
private val CurveCyan = Color(0xFF22B8EB)
private val StandardOrange = Color(0xFFF59E42)

private data class SpeedCurvePreset(
    val id: String,
    val label: String,
    val points: List<Pair<Float, Float>>
)

private val CURVE_PRESETS = listOf(
    SpeedCurvePreset("montage", "Montage", listOf(0f to 1.0f, 0.22f to 3.2f, 0.50f to 0.35f, 0.78f to 2.6f, 1f to 1.0f)),
    SpeedCurvePreset("hero", "Hero", listOf(0f to 1.5f, 0.28f to 4.0f, 0.52f to 0.30f, 0.76f to 0.45f, 1f to 2.2f)),
    SpeedCurvePreset("bullet", "Bullet", listOf(0f to 3.8f, 0.24f to 0.35f, 0.54f to 0.30f, 0.78f to 0.40f, 1f to 3.5f)),
    SpeedCurvePreset("jump_cut", "Jump Cut", listOf(0f to 0.55f, 0.25f to 4.5f, 0.50f to 0.45f, 0.75f to 4.5f, 1f to 0.55f)),
    SpeedCurvePreset("flash_in", "Flash In", listOf(0f to 6.0f, 0.28f to 2.2f, 0.55f to 0.50f, 0.80f to 0.65f, 1f to 1.0f)),
    SpeedCurvePreset("flash_out", "Flash Out", listOf(0f to 0.70f, 0.32f to 0.45f, 0.62f to 1.2f, 0.84f to 4.0f, 1f to 6.0f))
)

/**
 * Logarithmic mapping between speed (0.2x .. 10.0x) and normalized [0..1]
 * so 1.0x sits cleanly near center and slow-mo (0.2x..1.0x) has fine precision.
 */
private fun speedToLogNorm(speed: Float): Float {
    val s = speed.coerceIn(SPEED_MIN, SPEED_MAX)
    return ((ln(s.toDouble()) - ln(SPEED_MIN.toDouble())) /
        (ln(SPEED_MAX.toDouble()) - ln(SPEED_MIN.toDouble()))).toFloat().coerceIn(0f, 1f)
}

private fun logNormToSpeed(norm: Float): Float {
    val n = norm.coerceIn(0f, 1f).toDouble()
    val raw = exp(ln(SPEED_MIN.toDouble()) + n * (ln(SPEED_MAX.toDouble()) - ln(SPEED_MIN.toDouble()))).toFloat()
    return raw.coerceIn(SPEED_MIN, SPEED_MAX)
}

private fun formatDurSec(ms: Long): String {
    val safeSec = (ms.coerceAtLeast(100L) / 1000.0)
    val mins = (safeSec / 60.0).toInt()
    val rem = safeSec - mins * 60.0
    return String.format(Locale.US, "%d:%04.1f", mins, rem)
}

private fun evaluateCurveSpeedAtNorm(pts: List<Pair<Float, Float>>, normT: Float): Float {
    if (pts.isEmpty()) return 1.0f
    if (pts.size == 1) return pts[0].second.coerceIn(SPEED_MIN, SPEED_MAX)
    val t = normT.coerceIn(0f, 1f)
    if (t <= pts.first().first) return pts.first().second
    if (t >= pts.last().first) return pts.last().second
    for (i in 0 until pts.lastIndex) {
        val (t0, s0) = pts[i]
        val (t1, s1) = pts[i + 1]
        if (t in t0..t1) {
            val u = ((t - t0) / (t1 - t0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
            // Smooth cosine/hermite easing matching cubic curve visual
            val e = u * u * (3f - 2f * u)
            val logS0 = speedToLogNorm(s0)
            val logS1 = speedToLogNorm(s1)
            return logNormToSpeed(logS0 + (logS1 - logS0) * e)
        }
    }
    return 1.0f
}

private fun estimateCurveDurationMs(origDurMs: Long, pts: List<Pair<Float, Float>>): Long {
    if (pts.size < 2) return origDurMs
    val steps = 64
    val dt = origDurMs.toDouble() / steps.toDouble()
    var acc = 0.0
    for (i in 0 until steps) {
        val midNorm = (i + 0.5f) / steps.toFloat()
        val spd = evaluateCurveSpeedAtNorm(pts, midNorm).coerceIn(SPEED_MIN, SPEED_MAX)
        acc += dt / spd.toDouble()
    }
    return acc.toLong().coerceAtLeast(100L)
}

/**
 * Full Video Speed Panel matching exact Standard + Curve workflow:
 *  - Header: Reset (↺) | [Standard | Curve] pill switch | Confirm (✓)
 *  - Standard: Orange striped ruler slider (0.2x..10x), live readout, Smooth toggle, Keep Pitch, Total duration
 *  - Curve: 0.2x..10x cyan Bezier spline, video filmstrip scrubber + white playhead,
 *           dynamic center (+/-) dot button, Smooth toggle, Preset drawer, live Total duration
 */
@Composable
fun ProVideoSpeedPanel(
    speed: Float,
    keepPitch: Boolean,
    smoothSlowMo: Boolean,
    speedRamps: List<EffectsSpeedRampPoint>,
    clipDurationMs: Long,
    currentTimeMs: Long,
    filmstripThumbs: List<Bitmap>,
    onSpeedChange: (Float) -> Unit,
    onKeepPitchToggle: (Boolean) -> Unit,
    onSmoothSlowMoToggle: (Boolean) -> Unit,
    onSpeedRampsChange: (List<EffectsSpeedRampPoint>) -> Unit,
    onSeekMs: (Long) -> Unit,
    onConfirm: () -> Unit
) {
    val safeDur = clipDurationMs.coerceAtLeast(500L)
    var activeTab by remember { mutableStateOf(if (speedRamps.size >= 2) "Curve" else "Standard") }
    var showPresets by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(Color(0xFF141418))
            .border(1.dp, Color(0xFF262630), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top Header: Reset (↺) | [Standard | Curve] | Confirm (✓)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (activeTab == "Curve") {
                            val flat = listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                            onSpeedRampsChange(
                                flat.map { (nt, sp) ->
                                    EffectsSpeedRampPoint((nt * safeDur).toLong(), sp, "ease_in_out")
                                }
                            )
                        } else {
                            onSpeedChange(1.0f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.ResetArrow,
                    contentDescription = "Reset Speed",
                    tint = Color(0xFFD8D8E0),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Segmented Standard | Curve pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF23232B))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("Standard", "Curve").forEach { tab ->
                    val sel = activeTab == tab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) Color.White else Color.Transparent)
                            .clickable {
                                activeTab = tab
                                showPresets = false
                                if (tab == "Curve" && speedRamps.size < 2) {
                                    val initFlat = listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                                    onSpeedRampsChange(
                                        initFlat.map { (nt, sp) ->
                                            EffectsSpeedRampPoint((nt * safeDur).toLong(), sp, "ease_in_out")
                                        }
                                    )
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab,
                            color = if (sel) Color.Black else Color(0xFFD8D8E0),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Apply Speed",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        if (activeTab == "Standard") {
            StandardSpeedRulerPanel(
                speed = speed,
                keepPitch = keepPitch,
                smoothSlowMo = smoothSlowMo,
                clipDurationMs = safeDur,
                onSpeedChange = { newSpd ->
                    if (speedRamps.isNotEmpty()) onSpeedRampsChange(emptyList())
                    onSpeedChange(newSpd)
                },
                onKeepPitchToggle = onKeepPitchToggle,
                onSmoothSlowMoToggle = onSmoothSlowMoToggle
            )
        } else {
            CurveSpeedTimelinePanel(
                speedRamps = speedRamps,
                totalDurationMs = safeDur,
                currentTimeMs = currentTimeMs,
                filmstripThumbs = filmstripThumbs,
                smoothSlowMo = smoothSlowMo,
                showPresets = showPresets,
                onTogglePresets = { showPresets = !showPresets },
                onSmoothSlowMoToggle = onSmoothSlowMoToggle,
                onSpeedRampsChange = onSpeedRampsChange,
                onSeekMs = onSeekMs
            )
        }
    }
}

@Composable
private fun StandardSpeedRulerPanel(
    speed: Float,
    keepPitch: Boolean,
    smoothSlowMo: Boolean,
    clipDurationMs: Long,
    onSpeedChange: (Float) -> Unit,
    onKeepPitchToggle: (Boolean) -> Unit,
    onSmoothSlowMoToggle: (Boolean) -> Unit
) {
    val latestOnChange by rememberUpdatedState(onSpeedChange)
    val norm = speedToLogNorm(speed)
    val targetDurMs = (clipDurationMs / speed.coerceIn(SPEED_MIN, SPEED_MAX)).toLong().coerceAtLeast(100L)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Floating current speed value above thumb
        Box(modifier = Modifier.fillMaxWidth().height(20.dp)) {
            Text(
                text = String.format(Locale.US, "%.2fx", speed),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Orange striped ruler slider bar (0.2x .. 10x)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val f = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val spd = (logNormToSpeed(f) * 20f).toInt() / 20f
                        latestOnChange(spd.coerceIn(SPEED_MIN, SPEED_MAX))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val spd = (logNormToSpeed(f) * 20f).toInt() / 20f
                        latestOnChange(spd.coerceIn(SPEED_MIN, SPEED_MAX))
                    }
                }
        ) {
            val barH = 18.dp.toPx()
            val barTop = (size.height - barH) * 0.5f
            val corner = CornerRadius(barH * 0.5f, barH * 0.5f)
            val thumbX = (norm * size.width).coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())

            // Track background
            drawRoundRect(
                color = Color(0xFF2A241E),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barH),
                cornerRadius = corner
            )
            // Filled orange track
            drawRoundRect(
                color = StandardOrange,
                topLeft = Offset(0f, barTop),
                size = Size(thumbX, barH),
                cornerRadius = corner
            )
            // Subtle ruler hatch ticks across bar
            val tickCount = 36
            val step = size.width / tickCount
            for (i in 1 until tickCount) {
                val tx = i * step
                drawLine(
                    color = if (tx <= thumbX) Color.Black.copy(alpha = 0.22f) else StandardOrange.copy(alpha = 0.28f),
                    start = Offset(tx, barTop + 3f),
                    end = Offset(tx - 4f, barTop + barH - 3f),
                    strokeWidth = 2f
                )
            }
            // White thumb knob
            drawCircle(
                color = Color.White,
                radius = 10.dp.toPx(),
                center = Offset(thumbX, size.height * 0.5f)
            )
        }

        // Tick labels: 0.2   1   2   5   10
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0.1x" to 0.1f, "0.5x" to 0.5f, "1x" to 1.0f, "2x" to 2.0f, "5x" to 5.0f, "10x" to 10.0f).forEach { (lbl, v) ->
                val isClose = abs(speed - v) < 0.08f
                Text(
                    text = lbl,
                    color = if (isClose) StandardOrange else Color(0xFF9A9AA8),
                    fontSize = 10.5.sp,
                    fontWeight = if (isClose) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.clickable { onSpeedChange(v) }
                )
            }
        }

        // Bottom row: Smooth toggle + Keep Pitch | Total 0:08.0 -> 0:08.0
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmoothSpeedToggleButton(
                    enabled = smoothSlowMo,
                    onClick = { onSmoothSlowMoToggle(!smoothSlowMo) }
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (keepPitch) Color(0xFF282040) else Color(0xFF22222A))
                        .border(
                            1.dp,
                            if (keepPitch) Color(0xFFA855F7) else Color(0xFF363644),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onKeepPitchToggle(!keepPitch) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (keepPitch) "Keep pitch" else "Pitch OFF",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = "Total ${formatDurSec(clipDurationMs)} → ${formatDurSec(targetDurMs)}",
                color = Color(0xFF9EA6B6),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CurveSpeedTimelinePanel(
    speedRamps: List<EffectsSpeedRampPoint>,
    totalDurationMs: Long,
    currentTimeMs: Long,
    filmstripThumbs: List<Bitmap>,
    smoothSlowMo: Boolean,
    showPresets: Boolean,
    onTogglePresets: () -> Unit,
    onSmoothSlowMoToggle: (Boolean) -> Unit,
    onSpeedRampsChange: (List<EffectsSpeedRampPoint>) -> Unit,
    onSeekMs: (Long) -> Unit
) {
    val safeDur = totalDurationMs.coerceAtLeast(500L)
    val latestRamps by rememberUpdatedState(speedRamps)
    val latestOnChange by rememberUpdatedState(onSpeedRampsChange)
    val latestOnSeek by rememberUpdatedState(onSeekMs)

    val displayPoints: List<Pair<Float, Float>> = remember(speedRamps, safeDur) {
        if (speedRamps.size >= 2) {
            speedRamps.sortedBy { it.timeMs }.map { pt ->
                (pt.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to pt.speed.coerceIn(SPEED_MIN, SPEED_MAX)
            }
        } else {
            listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
        }
    }

    val playNorm = (currentTimeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    var draggingNodeIdx by remember { mutableIntStateOf(-1) }

    // Find dot closest to current playhead (tight dynamic tolerance so dots can be placed ~0.25-0.4s apart)
    val minGapNorm = remember(safeDur) { computeCurveMinGapNorm(safeDur) }
    val nearNodeIdx = remember(displayPoints, playNorm, draggingNodeIdx, minGapNorm) {
        if (draggingNodeIdx in displayPoints.indices) {
            draggingNodeIdx
        } else {
            var bestI = -1
            var bestD = (minGapNorm * 1.15f).coerceIn(0.005f, 0.018f)
            displayPoints.forEachIndexed { idx, (tx, _) ->
                val d = abs(tx - playNorm)
                if (d < bestD) {
                    bestD = d
                    bestI = idx
                }
            }
            bestI
        }
    }

    val isOnExistingDot = nearNodeIdx in displayPoints.indices
    val canDeleteDot = isOnExistingDot && displayPoints.size > 2 && nearNodeIdx != 0 && nearNodeIdx != displayPoints.lastIndex
    val activeSpeedAtPlayhead = if (isOnExistingDot) {
        displayPoints[nearNodeIdx].second
    } else {
        evaluateCurveSpeedAtNorm(displayPoints, playNorm)
    }
    val estDurMs = remember(displayPoints, safeDur) { estimateCurveDurationMs(safeDur, displayPoints) }

    fun emitPoints(pts: List<Pair<Float, Float>>) {
        val sorted = pts.sortedBy { it.first }
        latestOnChange(
            sorted.map { (nt, sp) ->
                EffectsSpeedRampPoint(
                    timeMs = (nt.coerceIn(0f, 1f) * safeDur).toLong(),
                    speed = sp.coerceIn(SPEED_MIN, SPEED_MAX),
                    easing = "ease_in_out"
                )
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Optional Preset Strip when user taps "Preset" button
        AnimatedVisibility(visible = showPresets) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CURVE_PRESETS.forEach { preset ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1F1F28))
                            .border(1.dp, Color(0xFF343444), RoundedCornerShape(8.dp))
                            .clickable {
                                emitPoints(preset.points)
                                onTogglePresets()
                            }
                            .padding(vertical = 5.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Canvas(modifier = Modifier.size(width = 34.dp, height = 18.dp)) {
                            val w = size.width
                            val h = size.height
                            val p = Path()
                            preset.points.forEachIndexed { idx, (tx, sp) ->
                                val px = tx * w
                                val py = h - speedToLogNorm(sp) * (h - 4f) - 2f
                                if (idx == 0) p.moveTo(px, py) else p.lineTo(px, py)
                            }
                            drawPath(p, color = CurveCyan, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                        }
                        Text(
                            text = preset.label,
                            color = Color(0xFFE0E0EA),
                            fontSize = 9.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Main Interactive Curve Graph + Filmstrip Scrubber
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101015))
                .border(1.dp, Color(0xFF252532), RoundedCornerShape(10.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Upper Graph Canvas (112dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // 10.0 / 0.2 axis labels
                    Text(
                        text = "10.0",
                        color = Color(0xFF6B7280),
                        fontSize = 9.5.sp,
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 4.dp)
                    )
                    Text(
                        text = "0.2",
                        color = Color(0xFF6B7280),
                        fontSize = 9.5.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp)
                    )
                    // Floating live speed badge at top center when editing or hovering dot
                    Text(
                        text = String.format(Locale.US, "%.2fx", activeSpeedAtPlayhead),
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xBB16161F))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 14.dp)
                            .pointerInput(safeDur) {
                                detectTapGestures { pos ->
                                    val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    latestOnSeek((nx * safeDur).toLong())
                                }
                            }
                            .pointerInput(safeDur) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        val pts = if (latestRamps.size >= 2) {
                                            latestRamps.sortedBy { it.timeMs }.map {
                                                (it.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to it.speed.coerceIn(SPEED_MIN, SPEED_MAX)
                                            }
                                        } else {
                                            listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                                        }
                                        var bestI = -1
                                        var bestDist = 34.dp.toPx()
                                        pts.forEachIndexed { idx, (tx, sp) ->
                                            val px = tx * size.width
                                            val py = size.height * (1f - speedToLogNorm(sp))
                                            val d = abs(pos.x - px) + abs(pos.y - py)
                                            if (d < bestDist) {
                                                bestDist = d
                                                bestI = idx
                                            }
                                        }
                                        draggingNodeIdx = bestI
                                        if (bestI >= 0) {
                                            latestOnSeek((pts[bestI].first * safeDur).toLong())
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val idx = draggingNodeIdx
                                        if (idx < 0) {
                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            latestOnSeek((nx * safeDur).toLong())
                                            return@detectDragGestures
                                        }
                                        val curPts = (if (latestRamps.size >= 2) {
                                            latestRamps.sortedBy { it.timeMs }.map {
                                                (it.timeMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) to it.speed.coerceIn(SPEED_MIN, SPEED_MAX)
                                            }
                                        } else {
                                            listOf(0f to 1f, 0.25f to 1f, 0.50f to 1f, 0.75f to 1f, 1f to 1f)
                                        }).toMutableList()
                                        if (idx !in curPts.indices) return@detectDragGestures

                                        val yNorm = (1f - (change.position.y / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                                        val newSpd = logNormToSpeed(yNorm)
                                        val newX = when (idx) {
                                            0 -> 0f
                                            curPts.lastIndex -> 1f
                                            else -> {
                                                val rawX = change.position.x / size.width.coerceAtLeast(1)
                                                safeClampCurveNodeX(
                                                    rawX = rawX,
                                                    prevX = curPts[idx - 1].first,
                                                    nextX = curPts[idx + 1].first,
                                                    minGapNorm = computeCurveMinGapNorm(safeDur)
                                                )
                                            }
                                        }
                                        curPts[idx] = newX to newSpd
                                        emitPoints(curPts)
                                        latestOnSeek((newX * safeDur).toLong())
                                    },
                                    onDragEnd = { draggingNodeIdx = -1 },
                                    onDragCancel = { draggingNodeIdx = -1 }
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        fun spToY(sp: Float): Float = h * (1f - speedToLogNorm(sp))

                        // Top & Bottom subtle guide rails + 1.0x center dashed reference
                        drawLine(Color(0xFF23232E), Offset(0f, 0f), Offset(w, 0f), strokeWidth = 1.5f)
                        drawLine(Color(0xFF23232E), Offset(0f, h), Offset(w, h), strokeWidth = 1.5f)
                        val y1x = spToY(1.0f)
                        drawLine(
                            color = Color(0xFF475569),
                            start = Offset(0f, y1x),
                            end = Offset(w, y1x),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )

                        // Smooth cyan cubic Bezier curve
                        val coords = displayPoints.map { (tx, sp) -> Offset(tx * w, spToY(sp)) }
                        if (coords.size >= 2) {
                            val path = Path().apply {
                                moveTo(coords.first().x, coords.first().y)
                                for (i in 0 until coords.lastIndex) {
                                    val p0 = coords[i]
                                    val p1 = coords[i + 1]
                                    val midX = (p0.x + p1.x) * 0.5f
                                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = CurveCyan,
                                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                            )
                        }

                        // Vertical white playhead through graph
                        val pxPlay = playNorm * w
                        drawLine(
                            color = Color.White,
                            start = Offset(pxPlay, -14.dp.toPx()),
                            end = Offset(pxPlay, h + 14.dp.toPx()),
                            strokeWidth = 3f
                        )

                        // Sleek compact curve nodes (smaller dots for tight multi-dot edits)
                        coords.forEachIndexed { idx, pt ->
                            val isActive = idx == nearNodeIdx
                            if (isActive) {
                                drawCircle(color = Color.White, radius = 7.5.dp.toPx(), center = pt)
                                drawCircle(color = CurveCyan, radius = 5.dp.toPx(), center = pt)
                            } else {
                                drawCircle(color = CurveCyan, radius = 4.6.dp.toPx(), center = pt)
                            }
                        }
                    }
                }

                // Lower Video Filmstrip Scrubber (36dp) synced 1:1 with graph X-axis
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1D1D24))
                        .pointerInput(safeDur) {
                            detectTapGestures { pos ->
                                val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                latestOnSeek((nx * safeDur).toLong())
                            }
                        }
                        .pointerInput(safeDur) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                latestOnSeek((nx * safeDur).toLong())
                            }
                        }
                ) {
                    if (filmstripThumbs.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            val strip = filmstripThumbs.take(10)
                            strip.forEach { bmp ->
                                if (!bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                    // Continuing white playhead line across filmstrip
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pxPlay = playNorm * size.width
                        drawLine(
                            color = Color.White,
                            start = Offset(pxPlay, 0f),
                            end = Offset(pxPlay, size.height),
                            strokeWidth = 3f
                        )
                    }
                }
            }
        }

        // Total duration right-aligned under filmstrip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "Total ${formatDurSec(safeDur)} → ${formatDurSec(estDurMs)}",
                color = Color(0xFF9EA6B6),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Bottom Action Bar: Smooth (left) | Dynamic +/- Add/Delete Dot (center) | Preset (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmoothSpeedToggleButton(
                enabled = smoothSlowMo,
                onClick = { onSmoothSlowMoToggle(!smoothSlowMo) }
            )

            // Dynamic (+) / (-) Circle Button (up to 24 tightly-spaced dots)
            val actionEnabled = if (isOnExistingDot) canDeleteDot else displayPoints.size < 24
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (actionEnabled) CurveCyan else Color(0xFF3A3A44))
                    .clickable(enabled = actionEnabled) {
                        val cur = displayPoints.toMutableList()
                        if (isOnExistingDot && canDeleteDot) {
                            cur.removeAt(nearNodeIdx)
                            emitPoints(cur)
                        } else if (!isOnExistingDot) {
                            val insertX = playNorm.coerceIn(0.005f, 0.995f)
                            val insertSpd = evaluateCurveSpeedAtNorm(cur, insertX)
                            cur.add(insertX to insertSpd)
                            emitPoints(cur)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isOnExistingDot) "−" else "+",
                    color = if (actionEnabled) Color.Black else Color(0xFF7B7B86),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Preset Button (right)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onTogglePresets)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (showPresets) CurveCyan.copy(alpha = 0.22f) else Color(0xFF23232C))
                        .border(1.dp, if (showPresets) CurveCyan else Color(0xFF3E3E4E), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        val p = Path().apply {
                            moveTo(0f, size.height * 0.7f)
                            cubicTo(size.width * 0.35f, 0f, size.width * 0.65f, size.height, size.width, size.height * 0.3f)
                        }
                        drawPath(p, color = if (showPresets) CurveCyan else Color.White, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
                    }
                }
                Text(
                    text = "Preset",
                    color = if (showPresets) CurveCyan else Color(0xFFD0D0DC),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SmoothSpeedToggleButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (enabled) CurveCyan.copy(alpha = 0.22f) else Color(0xFF23232C))
                .border(1.dp, if (enabled) CurveCyan else Color(0xFF3E3E4E), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(16.dp)) {
                val col = if (enabled) CurveCyan else Color(0xFFB5B5C5)
                drawCircle(color = col.copy(alpha = 0.45f), radius = size.minDimension * 0.44f, style = Stroke(width = 1.8f))
                drawCircle(color = col, radius = size.minDimension * 0.26f, center = Offset(size.width * 0.58f, size.height * 0.5f), style = Stroke(width = 2.0f))
            }
        }
        Text(
            text = if (enabled) "Smooth ON" else "Smooth",
            color = if (enabled) CurveCyan else Color(0xFFB5B5C5),
            fontSize = 10.sp,
            fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium
        )
    }
}
