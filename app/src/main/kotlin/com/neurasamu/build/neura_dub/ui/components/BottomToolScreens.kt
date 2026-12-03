package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.VideoAdjustEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reusable bottom screen header with Cancel and Confirm vector icon actions (zero emojis).
 */
@Composable
fun BottomToolActionHeader(
    title: String,
    subtitle: String? = null,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    extraAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(StudioSurfaceHighest)
                .border(1.dp, StudioRose.copy(alpha = 0.55f), CircleShape)
                .semantics { contentDescription = "Cancel edit" }
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = StudioIcons.CloseCross,
                contentDescription = "Cancel",
                tint = StudioRose,
                modifier = Modifier.size(16.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    fontSize = 9.sp
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            extraAction?.invoke()
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .semantics { contentDescription = "Save edit" }
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Save",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private enum class AdjustOption(val label: String, val icon: ImageVector) {
    LIGHTNESS("Lightness", StudioIcons.AdjustLightness),
    CONTRAST("Contrast", StudioIcons.AdjustContrast),
    WARMTH("Warmth", StudioIcons.AdjustWarmth),
    SATURATION("Saturation", StudioIcons.AdjustSaturation),
    HSL("HSL", StudioIcons.AdjustHsl),
    HIGHLIGHT("Highlight", StudioIcons.AdjustHighlight),
    SHADOW("Shadow", StudioIcons.AdjustShadow),
    VIGNETTE("Vignette", StudioIcons.AdjustVignette),
    SHARPEN("Sharpen", StudioIcons.AdjustSharpen)
}

@Composable
fun VideoFilterBottomScreen(
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(1) } // 0 = Filter, 1 = Adjust
    var selectedAdjust by remember { mutableStateOf(AdjustOption.LIGHTNESS) }
    var selectedHslChannel by remember { mutableIntStateOf(0) }

    fun resetCurrentTool() {
        if (activeTab == 0) {
            onUpdateEdit { it.copy(filterPresetId = "original", filterStrength = 1.0f) }
            return
        }
        onUpdateEdit { s ->
            when (selectedAdjust) {
                AdjustOption.LIGHTNESS -> s.copy(brightness = 0f)
                AdjustOption.CONTRAST -> s.copy(contrast = 1f)
                AdjustOption.WARMTH -> s.copy(warmth = 0f)
                AdjustOption.SATURATION -> s.copy(saturation = 1f)
                AdjustOption.HSL -> {
                    val nh = List(8) { i -> if (i == selectedHslChannel) 0f else (s.hslHue.getOrNull(i) ?: 0f) }
                    val ns = List(8) { i -> if (i == selectedHslChannel) 0f else (s.hslSat.getOrNull(i) ?: 0f) }
                    val nl = List(8) { i -> if (i == selectedHslChannel) 0f else (s.hslLum.getOrNull(i) ?: 0f) }
                    s.copy(hslHue = nh, hslSat = ns, hslLum = nl)
                }
                AdjustOption.HIGHLIGHT -> s.copy(highlight = 0f)
                AdjustOption.SHADOW -> s.copy(shadow = 0f)
                AdjustOption.VIGNETTE -> s.copy(vignette = 0f)
                AdjustOption.SHARPEN -> s.copy(sharpness = 0f)
            }
        }
    }

    fun isOptionModified(opt: AdjustOption): Boolean = when (opt) {
        AdjustOption.LIGHTNESS -> abs(state.brightness) > 0.005f
        AdjustOption.CONTRAST -> abs(state.contrast - 1f) > 0.005f
        AdjustOption.WARMTH -> abs(state.warmth) > 0.005f
        AdjustOption.SATURATION -> abs(state.saturation - 1f) > 0.005f
        AdjustOption.HSL -> (0 until 8).any { i ->
            abs(state.hslHue.getOrNull(i) ?: 0f) > 0.005f ||
                abs(state.hslSat.getOrNull(i) ?: 0f) > 0.005f ||
                abs(state.hslLum.getOrNull(i) ?: 0f) > 0.005f
        }
        AdjustOption.HIGHLIGHT -> abs(state.highlight) > 0.005f
        AdjustOption.SHADOW -> abs(state.shadow) > 0.005f
        AdjustOption.VIGNETTE -> state.vignette > 0.005f
        AdjustOption.SHARPEN -> state.sharpness > 0.005f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF171717))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. InShot Header Bar: [Cancel] [Reset]  |  Filter  Adjust  |  [Checkmark]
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
                        .clip(CircleShape)
                        .clickable(onClick = onCancel),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "Cancel",
                        tint = Color(0xFFB5B5B5),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(onClick = ::resetCurrentTool),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.ResetArrow,
                        contentDescription = "Reset",
                        tint = Color(0xFFD8D8D8),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Filter" to 0, "Adjust" to 1).forEach { (title, idx) ->
                    val sel = activeTab == idx
                    Column(
                        modifier = Modifier
                            .clickable { activeTab = idx }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            color = if (sel) Color.White else Color(0xFF9A9A9A),
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(2.dp)
                                .background(if (sel) Color.White else Color.Transparent)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Confirm",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 2. Active Slider Area
        if (activeTab == 0) {
            val isOrig = state.filterPresetId == "original"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Slider(
                    value = if (isOrig) 0f else state.filterStrength.coerceIn(0f, 1f),
                    onValueChange = { v -> if (!isOrig) onUpdateEdit { it.copy(filterStrength = v) } },
                    enabled = !isOrig,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0xFF3A3A3A)
                    )
                )
                Text(
                    text = if (isOrig) "0" else "${(state.filterStrength * 100f).roundToInt()}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(28.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VideoAdjustEngine.FILTER_PRESETS.forEach { preset ->
                    val sel = state.filterPresetId == preset.id
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onUpdateEdit { it.copy(filterPresetId = preset.id) }
                            }
                            .padding(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(preset.previewColorHex))
                                .border(
                                    width = if (sel) 2.dp else 1.dp,
                                    color = if (sel) Color.White else Color(0xFF343434),
                                    shape = RoundedCornerShape(8.dp)
                                )
                        )
                        Text(
                            text = preset.label,
                            color = if (sel) Color.White else Color(0xFF9A9A9A),
                            fontSize = 10.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        } else {
            if (selectedAdjust == AdjustOption.HSL) {
                // 8-Color HSL Channel Dots + H / S / L Sliders
                val curH = state.hslHue.getOrNull(selectedHslChannel) ?: 0f
                val curS = state.hslSat.getOrNull(selectedHslChannel) ?: 0f
                val curL = state.hslLum.getOrNull(selectedHslChannel) ?: 0f

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VideoAdjustEngine.HSL_CHANNEL_COLORS.forEachIndexed { idx, hex ->
                        val sel = selectedHslChannel == idx
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (sel) 2.5.dp else 1.dp,
                                    color = if (sel) Color.White else Color.Black.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable { selectedHslChannel = idx }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HslCompactSlider("H", curH) { v ->
                        onUpdateEdit { s ->
                            val next = List(8) { i -> if (i == selectedHslChannel) v else (s.hslHue.getOrNull(i) ?: 0f) }
                            s.copy(hslHue = next)
                        }
                    }
                    HslCompactSlider("S", curS) { v ->
                        onUpdateEdit { s ->
                            val next = List(8) { i -> if (i == selectedHslChannel) v else (s.hslSat.getOrNull(i) ?: 0f) }
                            s.copy(hslSat = next)
                        }
                    }
                    HslCompactSlider("L", curL) { v ->
                        onUpdateEdit { s ->
                            val next = List(8) { i -> if (i == selectedHslChannel) v else (s.hslLum.getOrNull(i) ?: 0f) }
                            s.copy(hslLum = next)
                        }
                    }
                }
            } else {
                val (sliderVal, sliderRange, displayVal) = when (selectedAdjust) {
                    AdjustOption.LIGHTNESS -> Triple(
                        state.brightness.coerceIn(-0.5f, 0.5f),
                        -0.5f..0.5f,
                        (state.brightness * 100f).roundToInt()
                    )
                    AdjustOption.CONTRAST -> Triple(
                        state.contrast.coerceIn(0.4f, 1.8f),
                        0.4f..1.8f,
                        ((state.contrast - 1f) * 62.5f).roundToInt()
                    )
                    AdjustOption.WARMTH -> Triple(
                        state.warmth.coerceIn(-1f, 1f),
                        -1f..1f,
                        (state.warmth * 50f).roundToInt()
                    )
                    AdjustOption.SATURATION -> Triple(
                        state.saturation.coerceIn(0f, 2f),
                        0f..2f,
                        ((state.saturation - 1f) * 50f).roundToInt()
                    )
                    AdjustOption.HIGHLIGHT -> Triple(
                        state.highlight.coerceIn(-1f, 1f),
                        -1f..1f,
                        (state.highlight * 50f).roundToInt()
                    )
                    AdjustOption.SHADOW -> Triple(
                        state.shadow.coerceIn(-1f, 1f),
                        -1f..1f,
                        (state.shadow * 50f).roundToInt()
                    )
                    AdjustOption.VIGNETTE -> Triple(
                        state.vignette.coerceIn(0f, 1f),
                        0f..1f,
                        (state.vignette * 100f).roundToInt()
                    )
                    AdjustOption.SHARPEN -> Triple(
                        state.sharpness.coerceIn(0f, 1f),
                        0f..1f,
                        (state.sharpness * 100f).roundToInt()
                    )
                    AdjustOption.HSL -> Triple(0f, -1f..1f, 0)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Slider(
                        value = sliderVal,
                        onValueChange = { v ->
                            onUpdateEdit { s ->
                                when (selectedAdjust) {
                                    AdjustOption.LIGHTNESS -> s.copy(brightness = v)
                                    AdjustOption.CONTRAST -> s.copy(contrast = v)
                                    AdjustOption.WARMTH -> s.copy(warmth = v)
                                    AdjustOption.SATURATION -> s.copy(saturation = v)
                                    AdjustOption.HIGHLIGHT -> s.copy(highlight = v)
                                    AdjustOption.SHADOW -> s.copy(shadow = v)
                                    AdjustOption.VIGNETTE -> s.copy(vignette = v)
                                    AdjustOption.SHARPEN -> s.copy(sharpness = v)
                                    AdjustOption.HSL -> s
                                }
                            }
                        },
                        valueRange = sliderRange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color(0xFF3E3E3E)
                        )
                    )
                    Text(
                        text = "$displayVal",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(30.dp)
                    )
                }
            }

            // 3. InShot Bottom Icon Strip (9 Adjust Options Only)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AdjustOption.entries.forEach { opt ->
                    val sel = selectedAdjust == opt
                    val modified = isOptionModified(opt)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedAdjust = opt }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = opt.icon,
                            contentDescription = opt.label,
                            tint = if (sel) Color.White else Color(0xFF8E8E8E),
                            modifier = Modifier.size(23.dp)
                        )
                        Text(
                            text = opt.label,
                            color = if (sel) Color.White else Color(0xFF8E8E8E),
                            fontSize = 10.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (modified) Color.White else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HslCompactSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = Color(0xFFCCCCCC),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(14.dp)
        )
        Slider(
            value = value.coerceIn(-1f, 1f),
            onValueChange = onValueChange,
            valueRange = -1f..1f,
            modifier = Modifier
                .weight(1f)
                .height(22.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color(0xFF3A3A3A)
            )
        )
        Text(
            text = "${(value * 50f).roundToInt()}",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(26.dp)
        )
    }
}

@Composable
fun VideoPipBottomScreen(
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BottomToolActionHeader(
            title = "PIP / Watermark Layer",
            subtitle = null,
            onCancel = onCancel,
            onConfirm = onConfirm
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Picture-in-Picture Overlay",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Button(
                onClick = { onUpdateEdit { it.copy(pipEnabled = !it.pipEnabled) } },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.pipEnabled) StudioCyan else StudioSurfaceHighest
                )
            ) {
                Text(
                    text = if (state.pipEnabled) "Active" else "Enable PIP",
                    color = if (state.pipEnabled) StudioBg else TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun AudioClipEditBottomScreen(
    clip: AudioClipItem,
    onToggleEnhance: () -> Unit,
    onUpdateClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BottomToolActionHeader(
            title = "Audio Clip Settings",
            subtitle = clip.title,
            onCancel = onCancel,
            onConfirm = onConfirm
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, if (clip.enhanceEngineEnabled) StudioAmber.copy(alpha = 0.5f) else StudioBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleEnhance)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (clip.enhanceEngineEnabled) "Enhance DSP: ON" else "Normal Raw Audio",
                style = MaterialTheme.typography.labelMedium,
                color = if (clip.enhanceEngineEnabled) StudioAmber else TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Switch(
                checked = clip.enhanceEngineEnabled,
                onCheckedChange = { onToggleEnhance() },
                colors = SwitchDefaults.colors(checkedThumbColor = StudioBg, checkedTrackColor = StudioAmber)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Fade In (${String.format(Locale.US, "%.1fs", clip.fadeInSec)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Slider(
                    value = clip.fadeInSec,
                    onValueChange = { v -> onUpdateClip { it.copy(fadeInSec = v) } },
                    valueRange = 0f..3f,
                    modifier = Modifier.height(20.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Fade Out (${String.format(Locale.US, "%.1fs", clip.fadeOutSec)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Slider(
                    value = clip.fadeOutSec,
                    onValueChange = { v -> onUpdateClip { it.copy(fadeOutSec = v) } },
                    valueRange = 0f..3f,
                    modifier = Modifier.height(20.dp),
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
            }
        }
    }
}
