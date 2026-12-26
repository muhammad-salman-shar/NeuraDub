package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import kotlin.math.roundToInt

@Immutable
data class StudioSliderColors(
    val thumbColor: Color = Color.White,
    val activeTrackColor: Color = StudioCyan,
    val inactiveTrackColor: Color = Color(0xFF2D313D),
    val disabledThumbColor: Color = Color(0xFF6B7280),
    val disabledActiveTrackColor: Color = Color(0xFF4B5563),
    val disabledInactiveTrackColor: Color = Color(0xFF23262F)
)

object StudioSliderDefaults {
    @Composable
    fun colors(
        thumbColor: Color = Color.White,
        activeTrackColor: Color = StudioCyan,
        activeTickColor: Color = Color.Transparent,
        inactiveTrackColor: Color = Color(0xFF2D313D),
        inactiveTickColor: Color = Color.Transparent,
        disabledThumbColor: Color = Color(0xFF6B7280),
        disabledActiveTrackColor: Color = Color(0xFF4B5563),
        disabledActiveTickColor: Color = Color.Transparent,
        disabledInactiveTrackColor: Color = Color(0xFF23262F),
        disabledInactiveTickColor: Color = Color.Transparent
    ): StudioSliderColors = StudioSliderColors(
        thumbColor = thumbColor,
        activeTrackColor = activeTrackColor,
        inactiveTrackColor = inactiveTrackColor,
        disabledThumbColor = disabledThumbColor,
        disabledActiveTrackColor = disabledActiveTrackColor,
        disabledInactiveTrackColor = disabledInactiveTrackColor
    )
}

/**
 * Build 28: Sleek CapCut/InShot-style modern slider with slim pill track,
 * bipolar zero-center fill for negative..positive ranges, and glowing thumb feedback.
 */
@Composable
fun StudioModernSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: StudioSliderColors = StudioSliderDefaults.colors()
) {
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestRange by rememberUpdatedState(valueRange)
    val latestSteps by rememberUpdatedState(steps)
    val latestEnabled by rememberUpdatedState(enabled)

    var widthPx by remember { mutableStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 8.5.dp else 7.dp,
        animationSpec = tween(durationMillis = 110),
        label = "sliderThumbRadius"
    )
    val haloRadiusDp by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 0.dp,
        animationSpec = tween(durationMillis = 120),
        label = "sliderThumbHalo"
    )

    val startVal = valueRange.start
    val endVal = valueRange.endInclusive
    val span = (endVal - startVal).takeIf { it > 0.00001f } ?: 1f
    val clampedFraction = ((value - startVal) / span).coerceIn(0f, 1f)
    val isBipolar = startVal < -0.0001f && endVal > 0.0001f
    val zeroFraction = if (isBipolar) ((-startVal) / span).coerceIn(0f, 1f) else 0f

    fun mapXToValue(xPx: Float, padPx: Float): Float {
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        val rawFrac = ((xPx - padPx) / usable).coerceIn(0f, 1f)
        val rStart = latestRange.start
        val rEnd = latestRange.endInclusive
        val steppedFrac = if (latestSteps > 0) {
            val segs = latestSteps + 1
            (rawFrac * segs).roundToInt().toFloat() / segs.toFloat()
        } else rawFrac
        return (rStart + steppedFrac * (rEnd - rStart)).coerceIn(rStart, rEnd)
    }

    val activeColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
    val inactiveColor = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor
    val thumbColor = if (enabled) {
        if (colors.thumbColor == colors.activeTrackColor) Color.White else colors.thumbColor
    } else colors.disabledThumbColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val padPx = 9.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    isDragging = true
                    down.consume()
                    latestOnChange(mapXToValue(down.position.x, padPx))
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                        if (ch == null || !ch.pressed) {
                            break
                        }
                        ch.consume()
                        latestOnChange(mapXToValue(ch.position.x, padPx))
                    }
                    isDragging = false
                    latestOnFinished?.invoke()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp)) {
            val padPx = 9.dp.toPx()
            val trackH = 4.dp.toPx()
            val cy = size.height * 0.5f
            val trackLeft = padPx
            val trackRight = (size.width - padPx).coerceAtLeast(trackLeft + 1f)
            val trackW = trackRight - trackLeft
            val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)

            // Inactive slim pill track
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(trackLeft, cy - trackH * 0.5f),
                size = Size(trackW, trackH),
                cornerRadius = corner
            )

            // Active fill (bipolar from 0 or standard from left)
            val thumbX = trackLeft + clampedFraction * trackW
            val fillStartX = if (isBipolar) {
                minOf(trackLeft + zeroFraction * trackW, thumbX)
            } else {
                trackLeft
            }
            val fillEndX = if (isBipolar) {
                maxOf(trackLeft + zeroFraction * trackW, thumbX)
            } else {
                thumbX
            }
            val fillW = (fillEndX - fillStartX).coerceAtLeast(0f)
            if (fillW > 0.5f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(fillStartX, cy - trackH * 0.5f),
                    size = Size(fillW, trackH),
                    cornerRadius = corner
                )
            }

            // Subtle center zero-notch for bipolar ranges (-100..+100)
            if (isBipolar) {
                val zx = trackLeft + zeroFraction * trackW
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = 2.dp.toPx(),
                    center = Offset(zx, cy)
                )
            }

            // Soft glow halo on active drag
            val haloPx = haloRadiusDp.toPx()
            if (haloPx > 0.5f) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.24f),
                    radius = haloPx,
                    center = Offset(thumbX, cy)
                )
            }

            // Crisp modern thumb with accent ring
            val rPx = thumbRadiusDp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = rPx + 1.dp.toPx(),
                center = Offset(thumbX, cy + 0.8.dp.toPx())
            )
            drawCircle(
                color = thumbColor,
                radius = rPx,
                center = Offset(thumbX, cy)
            )
            drawCircle(
                color = activeColor,
                radius = rPx,
                center = Offset(thumbX, cy),
                style = Stroke(width = 1.8.dp.toPx())
            )
        }
    }
}
