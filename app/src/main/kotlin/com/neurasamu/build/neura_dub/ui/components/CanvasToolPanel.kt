package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.EditSnapshot
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CanvasCardBadge {
    FIT, INSTAGRAM, REELS, YOUTUBE, TIKTOK, CINEMA, NONE
}

private data class InShotCanvasRatioCard(
    val id: String,
    val label: String,
    val cardW: Int,
    val cardH: Int,
    val badge: CanvasCardBadge = CanvasCardBadge.NONE
)

private val INSHOT_CANVAS_CARDS = listOf(
    InShotCanvasRatioCard("fit", "Fit", 48, 52, CanvasCardBadge.FIT),
    InShotCanvasRatioCard("1_1", "1:1", 48, 48, CanvasCardBadge.INSTAGRAM),
    InShotCanvasRatioCard("4_5", "4:5", 44, 54, CanvasCardBadge.INSTAGRAM),
    InShotCanvasRatioCard("9_16", "9:16", 38, 62, CanvasCardBadge.REELS),
    InShotCanvasRatioCard("16_9", "16:9", 58, 34, CanvasCardBadge.YOUTUBE),
    InShotCanvasRatioCard("tiktok_9_16", "9:16", 38, 62, CanvasCardBadge.TIKTOK),
    InShotCanvasRatioCard("3_4", "3:4", 44, 54, CanvasCardBadge.NONE),
    InShotCanvasRatioCard("4_3", "4:3", 52, 40, CanvasCardBadge.NONE),
    InShotCanvasRatioCard("2_3", "2:3", 40, 58, CanvasCardBadge.NONE),
    InShotCanvasRatioCard("3_2", "3:2", 54, 38, CanvasCardBadge.NONE),
    InShotCanvasRatioCard("235_1", "2.35:1", 62, 32, CanvasCardBadge.CINEMA),
    InShotCanvasRatioCard("2_1", "2:1", 58, 34, CanvasCardBadge.NONE),
    InShotCanvasRatioCard("1_2", "1:2", 34, 64, CanvasCardBadge.NONE)
)

/**
 * Maps InShot slider [-50..+100] <-> clip zoom [0.50f..3.00f] with 0 == exact Fit (1.0f).
 */
fun inShotSliderToZoom(sliderVal: Float): Float {
    val s = sliderVal.coerceIn(-50f, 100f)
    return if (s <= 0f) {
        (1.0f + (s / 50f) * 0.5f).coerceIn(0.5f, 1.0f)
    } else {
        (1.0f + (s / 100f) * 2.0f).coerceIn(1.0f, 3.0f)
    }
}

fun zoomToInShotSlider(zoom: Float): Float {
    val z = zoom.coerceIn(0.5f, 3.0f)
    return if (z <= 1.0f) {
        ((z - 1.0f) / 0.5f) * 50f
    } else {
        ((z - 1.0f) / 2.0f) * 100f
    }
}

@Composable
fun CanvasToolPanel(
    state: EditSnapshot,
    activeClipZoom: Float,
    activeClipFitMode: String,
    clipAspectRatio: Float,
    canvasAspectRatio: Float,
    onSelectPreset: (String, String) -> Unit,
    onSetZoom: (Float) -> Unit,
    onAlignStartOrTop: () -> Unit,
    onAlignEndOrBottom: () -> Unit,
    onToggleFitFill: () -> Unit,
    onToggleMirrorEdges: () -> Unit = {},
    onApplyAllClips: () -> Unit,
    hasKeyframeAtPlayhead: Boolean = false,
    keyframeCount: Int = 0,
    onToggleCameraKeyframe: () -> Unit = {},
    onOpenKeyframeStudio: () -> Unit = {},
    onCancel: () -> Unit = {},
    onConfirmDone: () -> Unit
) {
    val isVerticalSlack = clipAspectRatio > canvasAspectRatio + 0.015f
    val sliderValue = zoomToInShotSlider(activeClipZoom)
    val sliderInt = sliderValue.roundToInt()
    val isFilledNow = activeClipFitMode != "fit" || activeClipZoom > 1.04f
    var appliedAllFlash by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF161618))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Exact InShot Header: [✓✓ Apply All]   [Canvas + numeric readout]   [✓ Done (selected clip)]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF23232A))
                        .clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        color = Color(0xFFD0D0DC),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            appliedAllFlash = true
                            onApplyAllClips()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DoubleCheckIcon(
                        tint = if (appliedAllFlash) Color(0xFF4ADE80) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (appliedAllFlash) "Applied to All" else "Canvas",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (sliderInt != 0) {
                    Text(
                        text = if (sliderInt > 0) "+$sliderInt" else "$sliderInt",
                        color = Color(0xFFCCCCCC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Camera Keyframe Diamond Button right inside Canvas/Camera tool!
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (hasKeyframeAtPlayhead) Color(0xFF2B2412) else Color(0xFF23232A)
                        )
                        .border(
                            1.dp,
                            if (hasKeyframeAtPlayhead) Color(0xFFFFC107) else Color(0xFF3A3A46),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(onClick = onToggleCameraKeyframe)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (hasKeyframeAtPlayhead) "◆-" else "◇+",
                        color = if (hasKeyframeAtPlayhead) Color(0xFFFFC107) else Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (keyframeCount > 0) "KF ($keyframeCount)" else "KF",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onConfirmDone)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SingleCheckIcon(
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 2. Exact InShot Controls Row: [|< >| or ↑ ↓]  [====o==== Zoom Slider -50..+100]  [Fit/Fill Icon]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        appliedAllFlash = false
                        onAlignStartOrTop()
                    },
                contentAlignment = Alignment.Center
            ) {
                EdgeSnapArrowIcon(
                    vertical = isVerticalSlack,
                    towardEnd = false,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        appliedAllFlash = false
                        onAlignEndOrBottom()
                    },
                contentAlignment = Alignment.Center
            ) {
                EdgeSnapArrowIcon(
                    vertical = isVerticalSlack,
                    towardEnd = true,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Slider(
                value = sliderValue,
                onValueChange = { v ->
                    appliedAllFlash = false
                    val snapped = if (abs(v) < 2.5f) 0f else v
                    onSetZoom(inShotSliderToZoom(snapped))
                },
                valueRange = -50f..100f,
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color(0xFF4A4A4F)
                )
            )

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        appliedAllFlash = false
                        onToggleFitFill()
                    },
                contentAlignment = Alignment.Center
            ) {
                FitFillCornerIcon(
                    isFilled = isFilledNow,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Mirror Edges (GPU Motion-Tile UV reflection fills empty animation/canvas borders)
            val mirrorOn = state.canvasMirrorEdges
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (mirrorOn) Color(0xFF00E5FF).copy(alpha = 0.20f) else Color(0xFF2A2A2E))
                    .border(
                        1.dp,
                        if (mirrorOn) Color(0xFF00E5FF) else Color(0xFF45454E),
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        appliedAllFlash = false
                        onToggleMirrorEdges()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (mirrorOn) "Mirror ON" else "Mirror",
                    color = if (mirrorOn) Color(0xFF00E5FF) else Color(0xFFD4D4DC),
                    fontSize = 10.5.sp,
                    fontWeight = if (mirrorOn) FontWeight.Bold else FontWeight.Medium
                )
            }
        }

        // 3. Exact InShot Proportional Aspect Ratio Cards (bottom-aligned, crisp white selected card)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            INSHOT_CANVAS_CARDS.forEach { card ->
                val isSelected = state.canvasPresetId == card.id
                val bgColor = if (isSelected) Color.White else Color(0xFF2A2A2E)
                val fgColor = if (isSelected) Color(0xFF141416) else Color(0xFFEAEAEF)

                Column(
                    modifier = Modifier
                        .width(card.cardW.dp)
                        .height(card.cardH.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(bgColor)
                        .border(
                            width = if (isSelected) 1.5.dp else 0.5.dp,
                            color = if (isSelected) Color.White else Color(0xFF3A3A40),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable {
                            appliedAllFlash = false
                            onSelectPreset(card.id, card.label)
                        }
                        .padding(horizontal = 3.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (card.badge != CanvasCardBadge.NONE) {
                        RatioBadgeIcon(
                            badge = card.badge,
                            tint = fgColor,
                            modifier = Modifier
                                .padding(bottom = 2.dp)
                                .size(if (card.cardH <= 36) 12.dp else 15.dp)
                        )
                    }
                    Text(
                        text = card.label,
                        color = fgColor,
                        fontSize = if (card.label.length > 4) 8.5.sp else 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DoubleCheckIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p1 = Path().apply {
            moveTo(w * 0.08f, h * 0.54f)
            lineTo(w * 0.30f, h * 0.76f)
            lineTo(w * 0.68f, h * 0.28f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.36f, h * 0.62f)
            lineTo(w * 0.52f, h * 0.76f)
            lineTo(w * 0.92f, h * 0.28f)
        }
        drawPath(p1, tint, style = stroke)
        drawPath(p2, tint, style = stroke)
    }
}

@Composable
private fun SingleCheckIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val p = Path().apply {
            moveTo(w * 0.16f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.76f)
            lineTo(w * 0.86f, h * 0.26f)
        }
        drawPath(p, tint, style = stroke)
    }
}

@Composable
private fun EdgeSnapArrowIcon(
    vertical: Boolean,
    towardEnd: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        if (!vertical) {
            if (!towardEnd) {
                // |<- (Align Left)
                drawLine(tint, Offset(w * 0.16f, h * 0.20f), Offset(w * 0.16f, h * 0.80f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.54f, h * 0.30f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.54f, h * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
            } else {
                // ->| (Align Right)
                drawLine(tint, Offset(w * 0.84f, h * 0.20f), Offset(w * 0.84f, h * 0.80f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.66f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.66f, h * 0.50f), Offset(w * 0.46f, h * 0.30f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.66f, h * 0.50f), Offset(w * 0.46f, h * 0.70f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        } else {
            if (!towardEnd) {
                // Top bar + up arrow (Align Top)
                drawLine(tint, Offset(w * 0.20f, h * 0.16f), Offset(w * 0.80f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.30f, h * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.34f), Offset(w * 0.70f, h * 0.54f), strokeWidth = sw, cap = StrokeCap.Round)
            } else {
                // Bottom bar + down arrow (Align Bottom)
                drawLine(tint, Offset(w * 0.20f, h * 0.84f), Offset(w * 0.80f, h * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.66f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.66f), Offset(w * 0.30f, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.66f), Offset(w * 0.70f, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun FitFillCornerIcon(isFilled: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.10f
        if (!isFilled) {
            // Inward collapse brackets (currently Fit -> tap to Fill)
            val d = w * 0.22f
            drawLine(tint, Offset(w * 0.12f, h * 0.36f), Offset(w * 0.36f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.36f, h * 0.12f), Offset(w * 0.36f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.88f, h * 0.36f), Offset(w * 0.64f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.64f, h * 0.12f), Offset(w * 0.64f, h * 0.36f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.12f, h * 0.64f), Offset(w * 0.36f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.36f, h * 0.88f), Offset(w * 0.36f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.88f, h * 0.64f), Offset(w * 0.64f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.64f, h * 0.88f), Offset(w * 0.64f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
            if (d < 0f) Unit
        } else {
            // Outward full-frame brackets (currently Filled -> tap to return to Fit)
            drawLine(tint, Offset(w * 0.14f, h * 0.14f), Offset(w * 0.38f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.14f, h * 0.14f), Offset(w * 0.14f, h * 0.38f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.86f, h * 0.14f), Offset(w * 0.62f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.86f, h * 0.14f), Offset(w * 0.86f, h * 0.38f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.14f, h * 0.86f), Offset(w * 0.38f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.14f, h * 0.86f), Offset(w * 0.14f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.86f, h * 0.86f), Offset(w * 0.62f, h * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w * 0.86f, h * 0.86f), Offset(w * 0.86f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun RatioBadgeIcon(badge: CanvasCardBadge, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.11f).coerceAtLeast(1.4f)
        when (badge) {
            CanvasCardBadge.FIT -> {
                // Opposite corner brackets
                drawLine(tint, Offset(w * 0.15f, h * 0.45f), Offset(w * 0.15f, h * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.15f, h * 0.82f), Offset(w * 0.52f, h * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.85f, h * 0.55f), Offset(w * 0.85f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.85f, h * 0.18f), Offset(w * 0.48f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            CanvasCardBadge.INSTAGRAM -> {
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.76f), CornerRadius(w * 0.22f), style = Stroke(sw))
                drawCircle(tint, radius = w * 0.19f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
                drawCircle(tint, radius = w * 0.06f, center = Offset(w * 0.72f, h * 0.28f))
            }
            CanvasCardBadge.REELS -> {
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.14f), Size(w * 0.76f, h * 0.72f), CornerRadius(w * 0.18f), style = Stroke(sw))
                drawLine(tint, Offset(w * 0.14f, h * 0.36f), Offset(w * 0.86f, h * 0.36f), strokeWidth = sw)
                val tri = Path().apply {
                    moveTo(w * 0.42f, h * 0.48f)
                    lineTo(w * 0.42f, h * 0.74f)
                    lineTo(w * 0.65f, h * 0.61f)
                    close()
                }
                drawPath(tri, tint)
            }
            CanvasCardBadge.YOUTUBE -> {
                drawRoundRect(tint, Offset(w * 0.06f, h * 0.18f), Size(w * 0.88f, h * 0.64f), CornerRadius(w * 0.20f))
                val playCol = if (tint == Color(0xFF141416)) Color.White else Color(0xFF2A2A2E)
                val tri = Path().apply {
                    moveTo(w * 0.40f, h * 0.34f)
                    lineTo(w * 0.40f, h * 0.66f)
                    lineTo(w * 0.68f, h * 0.50f)
                    close()
                }
                drawPath(tri, playCol)
            }
            CanvasCardBadge.TIKTOK -> {
                drawLine(tint, Offset(w * 0.56f, h * 0.16f), Offset(w * 0.56f, h * 0.70f), strokeWidth = sw * 1.15f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.56f, h * 0.18f), Offset(w * 0.82f, h * 0.30f), strokeWidth = sw * 1.15f, cap = StrokeCap.Round)
                drawCircle(tint, radius = w * 0.18f, center = Offset(w * 0.40f, h * 0.70f), style = Stroke(sw * 1.1f))
            }
            CanvasCardBadge.CINEMA -> {
                drawRoundRect(tint, Offset(w * 0.08f, h * 0.20f), Size(w * 0.84f, h * 0.60f), CornerRadius(w * 0.10f), style = Stroke(sw))
                drawLine(tint, Offset(w * 0.26f, h * 0.20f), Offset(w * 0.26f, h * 0.80f), strokeWidth = sw * 0.8f)
                drawLine(tint, Offset(w * 0.74f, h * 0.20f), Offset(w * 0.74f, h * 0.80f), strokeWidth = sw * 0.8f)
            }
            CanvasCardBadge.NONE -> Unit
        }
    }
}
