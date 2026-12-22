package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CameraToolPanel(
    panX: Float, panY: Float, zoom: Float, rotationDeg: Float,
    hasKeyframeAtPlayhead: Boolean, keyframeCount: Int,
    onPanXChange: (Float) -> Unit, onPanYChange: (Float) -> Unit,
    onZoomChange: (Float) -> Unit, onRotationChange: (Float) -> Unit,
    onReset: () -> Unit, onToggleKeyframe: () -> Unit,
    onCancel: () -> Unit, onConfirm: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Position", "Zoom", "Rotate")

    Column(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF141418)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF25252E)).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Row(modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(Color(0xFF1C1D24)).border(1.dp, StudioBorder, RoundedCornerShape(11.dp)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                tabs.forEachIndexed { idx, label ->
                    val sel = selectedTab == idx
                    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) StudioCyan else Color.Transparent).clickable { selectedTab = idx }.padding(horizontal = 11.dp, vertical = 5.dp)) {
                        Text(text = label, color = if (sel) Color.Black else Color(0xFFB8B8C4), fontSize = 11.sp, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (hasKeyframeAtPlayhead) Color(0xFF2B2412) else Color(0xFF23232A)).border(1.dp, if (hasKeyframeAtPlayhead) Color(0xFFFFC107) else StudioBorder, RoundedCornerShape(8.dp)).clickable(onClick = onToggleKeyframe).padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(text = if (hasKeyframeAtPlayhead) "\u25C6-" else "\u25C7+", color = if (hasKeyframeAtPlayhead) Color(0xFFFFC107) else StudioCyan, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                    if (keyframeCount > 0) Text("$keyframeCount", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(StudioCyan).clickable(onClick = onConfirm), contentAlignment = Alignment.Center) {
                    Icon(StudioIcons.CheckMark, "Confirm", tint = StudioBg, modifier = Modifier.size(16.dp))
                }
            }
        }
        when (selectedTab) {
            0 -> {
                CameraLensRuler("X axis", panX * 100f, -150f..150f, 0f, 0.35f, 10f, { v -> "${v.roundToInt()}" }, { v -> onPanXChange((v / 100f).coerceIn(-1.5f, 1.5f)) })
                CameraLensRuler("Y axis", panY * 100f, -150f..150f, 0f, 0.35f, 10f, { v -> "${v.roundToInt()}" }, { v -> onPanYChange((v / 100f).coerceIn(-1.5f, 1.5f)) })
            }
            1 -> CameraLensRuler("Zoom", zoom * 100f, 10f..500f, 100f, 0.55f, 25f, { v -> "${v.roundToInt()}%" }, { v -> onZoomChange((v / 100f).coerceIn(0.1f, 5.0f)) })
            2 -> CameraLensRuler("Rotate", rotationDeg, -180f..180f, 0f, 0.38f, 15f, { v -> "${v.roundToInt()}\u00B0" }, { v -> onRotationChange(v.coerceIn(-180f, 180f)) })
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF1F2028)).border(1.dp, StudioBorder, RoundedCornerShape(8.dp)).clickable(onClick = onReset).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(StudioIcons.ResetArrow, "Reset", tint = Color.White, modifier = Modifier.size(13.dp))
                Text("Reset", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(text = "X:${(panX * 100f).roundToInt()}  Y:${(panY * 100f).roundToInt()}  Z:${(zoom * 100f).roundToInt()}%  R:${rotationDeg.roundToInt()}\u00B0", color = Color(0xFF9EA0AE), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun CameraLensRuler(
    label: String, value: Float, valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float, stepPerPx: Float, majorStep: Float,
    formatValue: (Float) -> String, onValueChange: (Float) -> Unit
) {
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color(0xFFD6D8E2), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(formatValue(value), color = if (abs(value - defaultValue) < 0.6f) Color.White else StudioCyan, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B1C23)).border(1.dp, Color(0xFF2B2D38), RoundedCornerShape(10.dp))
                .pointerInput(valueRange, stepPerPx, defaultValue) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        var next = (latestValue - dragAmount * stepPerPx).coerceIn(valueRange.start, valueRange.endInclusive)
                        if (abs(next - defaultValue) < 0.75f && abs(dragAmount) < 4f) next = defaultValue
                        latestOnChange(next)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width * 0.5f
                val pxPerUnit = 1f / stepPerPx.coerceAtLeast(0.05f)
                val minorStep = (majorStep / 5f).coerceAtLeast(1f)
                val halfUnitsVisible = (size.width * 0.5f) / pxPerUnit
                val minTick = ((value - halfUnitsVisible) / minorStep).toInt() - 1
                val maxTick = ((value + halfUnitsVisible) / minorStep).toInt() + 1
                for (t in minTick..maxTick) {
                    val tickVal = t * minorStep
                    if (tickVal < valueRange.start - 0.01f || tickVal > valueRange.endInclusive + 0.01f) continue
                    val x = centerX + (tickVal - value) * pxPerUnit
                    if (x < 4f || x > size.width - 4f) continue
                    val isMajor = abs(tickVal % majorStep) < 0.05f || abs(abs(tickVal % majorStep) - majorStep) < 0.05f
                    val isZero = abs(tickVal - defaultValue) < 0.05f
                    val distRatio = (abs(x - centerX) / (size.width * 0.5f)).coerceIn(0f, 1f)
                    val alpha = (1f - distRatio * 0.72f).coerceIn(0.18f, 1f)
                    val tickH = when { isZero -> size.height * 0.56f; isMajor -> size.height * 0.44f; else -> size.height * 0.24f }
                    val tickColor = when {
                        isZero -> Color(0xFFFFC107).copy(alpha = alpha)
                        isMajor -> Color.White.copy(alpha = alpha * 0.9f)
                        else -> Color(0xFF9EA2B2).copy(alpha = alpha * 0.65f)
                    }
                    val topY = (size.height - tickH) * 0.5f
                    drawLine(tickColor, Offset(x, topY), Offset(x, topY + tickH), strokeWidth = if (isMajor || isZero) 2.dp.toPx() else 1.2.dp.toPx(), cap = StrokeCap.Round)
                }
                drawLine(StudioCyan, Offset(centerX, 4.dp.toPx()), Offset(centerX, size.height - 4.dp.toPx()), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
fun CameraStageOverlay(
    panX: Float, panY: Float, zoom: Float, rotationDeg: Float,
    clipAspectRatio: Float, canvasAspectRatio: Float, isFitMode: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val safeVid = clipAspectRatio.coerceIn(0.1f, 4.0f)
            val safeCan = canvasAspectRatio.coerceIn(0.1f, 4.0f)
            val fillScaleX = if (isFitMode) { if (safeVid < safeCan) safeVid / safeCan else 1.0f } else { if (safeVid > safeCan) safeVid / safeCan else 1.0f }
            val fillScaleY = if (isFitMode) { if (safeVid > safeCan) safeCan / safeVid else 1.0f } else { if (safeVid < safeCan) safeCan / safeVid else 1.0f }
            val halfW = (w * 0.5f) * fillScaleX * zoom.coerceIn(0.1f, 5.0f)
            val halfH = (h * 0.5f) * fillScaleY * zoom.coerceIn(0.1f, 5.0f)
            val cx = w * 0.5f + panX * w
            val cy = h * 0.5f + panY * h
            val rad = Math.toRadians(rotationDeg.toDouble())
            val cosR = cos(rad).toFloat(); val sinR = sin(rad).toFloat()
            fun corner(dx: Float, dy: Float): Offset {
                val rx = dx * cosR - dy * sinR
                val ry = dx * sinR + dy * cosR
                return Offset(cx + rx, cy + ry)
            }
            val tl = corner(-halfW, -halfH); val tr = corner(halfW, -halfH)
            val br = corner(halfW, halfH); val bl = corner(-halfW, halfH)
            val boxPath = Path().apply { moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close() }
            drawPath(boxPath, Color(0xFF38BDF8), style = Stroke(width = 1.8.dp.toPx()))
            drawCircle(Color(0xFF38BDF8).copy(alpha = 0.85f), radius = 3.dp.toPx(), center = Offset(cx, cy))
        }
        val isModified = abs(rotationDeg) > 0.4f || abs(zoom - 1.0f) > 0.01f || abs(panX) > 0.005f || abs(panY) > 0.005f
        if (isModified) {
            val badgeText = when {
                abs(rotationDeg) > 0.4f -> "${rotationDeg.roundToInt()}\u00B0"
                abs(zoom - 1.0f) > 0.01f -> "${(zoom * 100f).roundToInt()}%"
                else -> "X:${(panX * 100f).roundToInt()}  Y:${(panY * 100f).roundToInt()}"
            }
            Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xCC11131A)).border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(badgeText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
