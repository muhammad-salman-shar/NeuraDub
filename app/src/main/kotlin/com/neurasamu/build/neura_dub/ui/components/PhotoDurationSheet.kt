package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

private const val MAX_PHOTO_DURATION_MS = 86_400_000L // 24 hours (86,400s)

@Composable
fun PhotoDurationPanel(
    clipLabel: String,
    isPhoto: Boolean,
    durationMs: Long,
    photoCount: Int,
    onDurationChangeMs: (Long) -> Unit,
    onApplyAllPhotosMs: (Long) -> Unit,
    maxDurationMs: Long = if (isPhoto) MAX_PHOTO_DURATION_MS else durationMs.coerceAtLeast(100L)
) {
    val focusManager = LocalFocusManager.current
    val effectiveMaxMs = if (isPhoto) MAX_PHOTO_DURATION_MS else maxDurationMs.coerceAtLeast(100L)
    val clampedMs = durationMs.coerceIn(100L, effectiveMaxMs)
    val sec = clampedMs / 1000f
    val maxSec = (effectiveMaxMs / 1000f).coerceAtLeast(0.1f)

    // For photos, slider covers 0.1s..120s smoothly (or expands dynamically if user typed >120s via keyboard).
    // For videos, slider covers exact 0.1s..originalMaxSec so user can trim down & restore up to full length!
    val sliderMaxSec = if (isPhoto) {
        max(120f, sec * 1.25f).coerceAtMost(86_400f)
    } else {
        maxSec.coerceAtLeast(0.2f)
    }

    var inputText by remember { mutableStateOf(formatDurationInput(sec)) }
    LaunchedEffect(clampedMs, isPhoto, clipLabel) {
        val parsed = inputText.trim().toDoubleOrNull()
        val parsedMs = parsed?.let { (it * 1000.0).roundToLong() }
        if (parsedMs == null || abs(parsedMs - clampedMs) > 60L) {
            inputText = formatDurationInput(sec)
        }
    }

    fun commitTypedDuration() {
        val cleaned = inputText.trim().replace(",", ".")
        val typedSec = cleaned.toDoubleOrNull()
        if (typedSec != null && typedSec.isFinite() && typedSec > 0.0) {
            val targetMs = (typedSec * 1000.0).roundToLong().coerceIn(100L, effectiveMaxMs)
            onDurationChangeMs(targetMs)
            inputText = formatDurationInput(targetMs / 1000f)
        } else {
            inputText = formatDurationInput(sec)
        }
        focusManager.clearFocus()
    }

    val presets = if (isPhoto) {
        listOf(0.5f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f, 30.0f, 60.0f, 300.0f)
    } else {
        listOf(1.0f, 3.0f, 5.0f, 10.0f, 15.0f, 20.0f, 30.0f, 60.0f).filter { it < maxSec - 0.15f }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPhoto) "Photo Duration (Unlimited)" else "Video Clip Duration",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isPhoto) {
                        "$clipLabel • Slider or type any seconds"
                    } else {
                        "$clipLabel • Max: ${formatDurationInput(maxSec)}s"
                    },
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Direct Keyboard Duration Input Box (works for both Photos e.g. 22000s & Videos e.g. 22.5s!)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceHighest)
                        .border(1.dp, StudioCyan.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1 && filtered.length <= 9) {
                                inputText = filtered
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = StudioCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        cursorBrush = SolidColor(StudioCyan),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { commitTypedDuration() }),
                        modifier = Modifier.width(66.dp)
                    )
                    Text(
                        text = "s",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioCyan)
                        .clickable { commitTypedDuration() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Set",
                        color = StudioBg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (isPhoto && photoCount > 1) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioAmber)
                            .clickable { onApplyAllPhotosMs(clampedMs) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "All ($photoCount)",
                            color = StudioBg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Slider(
            value = sec.coerceIn(0.1f, sliderMaxSec),
            onValueChange = { v ->
                val snappedMs = ((v * 10f).roundToLong() * 100L).coerceIn(100L, effectiveMaxMs)
                inputText = formatDurationInput(snappedMs / 1000f)
                onDurationChangeMs(snappedMs)
            },
            valueRange = 0.1f..sliderMaxSec,
            colors = SliderDefaults.colors(
                thumbColor = StudioCyan,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = StudioSurfaceHighest
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isPhoto) {
                val isFull = abs(clampedMs - effectiveMaxMs) < 80L
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isFull) StudioAmber else StudioSurfaceHighest)
                        .border(1.dp, if (isFull) StudioAmber else StudioBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            inputText = formatDurationInput(maxSec)
                            onDurationChangeMs(effectiveMaxMs)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Full (${formatDurationInput(maxSec)}s)",
                        color = if (isFull) StudioBg else StudioAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            presets.forEach { p ->
                val pMs = (p * 1000f).roundToLong().coerceIn(100L, effectiveMaxMs)
                val active = abs(clampedMs - pMs) < 60L
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) StudioCyan else StudioSurfaceHighest)
                        .border(1.dp, if (active) StudioCyan else StudioBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            inputText = formatDurationInput(pMs / 1000f)
                            onDurationChangeMs(pMs)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (p < 1f || p == 1.5f) String.format(Locale.US, "%.1fs", p) else "${p.toInt()}s",
                        color = if (active) StudioBg else TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun formatDurationInput(seconds: Float): String {
    val safe = seconds.coerceAtLeast(0.1f)
    val roundedTenths = (safe * 10.0).roundToLong()
    return if (roundedTenths % 10L == 0L) {
        (roundedTenths / 10L).toString()
    } else {
        String.format(Locale.US, "%.1f", roundedTenths / 10.0)
    }
}
