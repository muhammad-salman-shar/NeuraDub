package com.neurasamu.build.neura_dub.ui.components.multitrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.KeyframeEvaluator
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EasingPreset
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import java.util.Locale
import kotlin.math.hypot

/**
 * Interactive Graph / Curve Picker with live thumbnail previews for
 * Linear, Ease In/Out 1-2, Bounce 1-2-3, plus draggable 2-handle Cubic Bezier editor.
 */
@Composable
fun CurveGraphEditorSheet(
    currentCurve: EasingCurve,
    propertyLabel: String,
    normalizedPlayheadT: Float,
    onSelectCurve: (EasingCurve) -> Unit,
    onClose: () -> Unit
) {
    val isCustom = currentCurve.preset == EasingPreset.CUSTOM_BEZIER

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF15151C))
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Curve Graph · $propertyLabel",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isCustom) {
                        String.format(
                            Locale.US,
                            "Cubic Bezier (%.2f, %.2f, %.2f, %.2f)",
                            currentCurve.x1, currentCurve.y1, currentCurve.x2, currentCurve.y2
                        )
                    } else {
                        "Preset: ${currentCurve.preset.label}"
                    },
                    color = StudioCyan,
                    fontSize = 10.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioCyan)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text("Done", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Visual Thumbnail Picker Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EasingPreset.entries.forEach { preset ->
                val curve = if (preset == EasingPreset.CUSTOM_BEZIER && isCustom) {
                    currentCurve
                } else {
                    EasingCurve.fromPreset(preset)
                }
                val selected = currentCurve.preset == preset
                CurvePresetThumbnailCard(
                    label = preset.label,
                    curve = curve,
                    selected = selected,
                    onClick = { onSelectCurve(curve) }
                )
            }
        }

        // Draggable 2-Handle Cubic Bezier Graph (always visible; dragging auto-switches to Custom Bezier)
        DraggableCubicBezierCanvas(
            curve = currentCurve,
            normalizedPlayheadT = normalizedPlayheadT,
            onUpdateCustomCurve = { x1, y1, x2, y2 ->
                onSelectCurve(EasingCurve.customBezier(x1, y1, x2, y2))
            }
        )
    }
}

@Composable
private fun CurvePresetThumbnailCard(
    label: String,
    curve: EasingCurve,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) StudioCyan.copy(alpha = 0.16f) else Color(0xFF1E1E27))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) StudioCyan else Color(0xFF2D2D38),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(
            modifier = Modifier
                .size(width = 52.dp, height = 34.dp)
        ) {
            val padX = 4f
            val padTop = 7f
            val padBot = 5f
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBot).coerceAtLeast(1f)

            // Reference baseline
            drawLine(
                color = Color(0xFF343442),
                start = Offset(padX, size.height - padBot),
                end = Offset(size.width - padX, padTop),
                strokeWidth = 1f
            )
            val path = Path()
            val steps = 28
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val yNorm = KeyframeEvaluator.evaluateEasing(curve, t).coerceIn(-0.35f, 1.35f)
                val px = padX + t * usableW
                val py = (size.height - padBot) - yNorm * usableH
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = if (selected) StudioCyan else Color(0xFFD8D8E4),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
            )
        }
        Text(
            text = label,
            color = if (selected) StudioCyan else Color(0xFFC2C2CE),
            fontSize = 9.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DraggableCubicBezierCanvas(
    curve: EasingCurve,
    normalizedPlayheadT: Float,
    onUpdateCustomCurve: (Float, Float, Float, Float) -> Unit
) {
    var h1x by remember(curve.preset, curve.x1) { mutableFloatStateOf(curve.x1.coerceIn(0f, 1f)) }
    var h1y by remember(curve.preset, curve.y1) { mutableFloatStateOf(curve.y1.coerceIn(-0.6f, 1.8f)) }
    var h2x by remember(curve.preset, curve.x2) { mutableFloatStateOf(curve.x2.coerceIn(0f, 1f)) }
    var h2y by remember(curve.preset, curve.y2) { mutableFloatStateOf(curve.y2.coerceIn(-0.6f, 1.8f)) }
    var activeHandle by remember { mutableIntStateOf(0) } // 1 or 2

    val padX = 24f
    val padY = 26f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E0E13))
            .border(1.dp, Color(0xFF282834), RoundedCornerShape(10.dp))
            .pointerInput(curve.preset) {
                detectDragGestures(
                    onDragStart = { start ->
                        val uw = (size.width - padX * 2f).coerceAtLeast(1f)
                        val uh = (size.height - padY * 2f).coerceAtLeast(1f)
                        val p1 = Offset(padX + h1x * uw, (size.height - padY) - h1y * uh)
                        val p2 = Offset(padX + h2x * uw, (size.height - padY) - h2y * uh)
                        val d1 = hypot((start.x - p1.x).toDouble(), (start.y - p1.y).toDouble())
                        val d2 = hypot((start.x - p2.x).toDouble(), (start.y - p2.y).toDouble())
                        activeHandle = if (d1 <= d2) 1 else 2
                    },
                    onDragEnd = { activeHandle = 0 },
                    onDragCancel = { activeHandle = 0 },
                    onDrag = { change, _ ->
                        change.consume()
                        val uw = (size.width - padX * 2f).coerceAtLeast(1f)
                        val uh = (size.height - padY * 2f).coerceAtLeast(1f)
                        val nx = ((change.position.x - padX) / uw).coerceIn(0f, 1f)
                        val ny = (((size.height - padY) - change.position.y) / uh).coerceIn(-0.5f, 1.75f)
                        if (activeHandle == 1) {
                            h1x = nx; h1y = ny
                        } else if (activeHandle == 2) {
                            h2x = nx; h2y = ny
                        }
                        onUpdateCustomCurve(h1x, h1y, h2x, h2y)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(132.dp)) {
            val uw = (size.width - padX * 2f).coerceAtLeast(1f)
            val uh = (size.height - padY * 2f).coerceAtLeast(1f)
            val origin = Offset(padX, size.height - padY)
            val endPt = Offset(padX + uw, padY)

            // Subtle 4x4 grid
            for (g in 0..4) {
                val gx = padX + uw * (g / 4f)
                val gy = padY + uh * (g / 4f)
                drawLine(Color(0xFF1F1F2B), Offset(gx, padY), Offset(gx, size.height - padY), 1f)
                drawLine(Color(0xFF1F1F2B), Offset(padX, gy), Offset(size.width - padX, gy), 1f)
            }
            // Linear diagonal guide
            drawLine(
                color = Color(0xFF333344),
                start = origin,
                end = endPt,
                strokeWidth = 1.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )

            // Actual evaluated curve (shows exact Bounce / Ease / Custom Bezier math)
            val evalCurve = if (curve.preset == EasingPreset.CUSTOM_BEZIER) {
                EasingCurve.customBezier(h1x, h1y, h2x, h2y)
            } else {
                curve
            }
            val curvePath = Path()
            val steps = 64
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val yv = KeyframeEvaluator.evaluateEasing(evalCurve, t)
                val px = padX + t * uw
                val py = (size.height - padY) - yv * uh
                if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
            }
            drawPath(
                path = curvePath,
                color = StudioCyan,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round)
            )

            // Playhead dot on curve
            val clampedT = normalizedPlayheadT.coerceIn(0f, 1f)
            val dotY = KeyframeEvaluator.evaluateEasing(evalCurve, clampedT)
            val dotPos = Offset(padX + clampedT * uw, (size.height - padY) - dotY * uh)
            drawCircle(StudioAmber, radius = 5.5f, center = dotPos)

            // Draggable Bezier Control Handles
            val p1 = Offset(padX + h1x * uw, (size.height - padY) - h1y * uh)
            val p2 = Offset(padX + h2x * uw, (size.height - padY) - h2y * uh)
            drawLine(StudioRose.copy(alpha = 0.7f), origin, p1, strokeWidth = 1.8f)
            drawLine(StudioAmber.copy(alpha = 0.7f), endPt, p2, strokeWidth = 1.8f)

            drawCircle(StudioRose, radius = if (activeHandle == 1) 11f else 8.5f, center = p1)
            drawCircle(Color.White, radius = 3.5f, center = p1)
            drawCircle(StudioAmber, radius = if (activeHandle == 2) 11f else 8.5f, center = p2)
            drawCircle(Color.White, radius = 3.5f, center = p2)
        }
        Spacer(Modifier.height(1.dp))
    }
}
