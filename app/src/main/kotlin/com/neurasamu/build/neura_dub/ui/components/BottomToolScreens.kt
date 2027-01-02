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
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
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
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.neurasamu.build.neura_dub.media.CubeLutEngine
import com.neurasamu.build.neura_dub.media.ImportedCubeLut
import com.neurasamu.build.neura_dub.media.VideoAdjustEngine
import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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


private enum class ProAdjustOption(val label: String, val icon: ImageVector) {
    LIGHTNESS("Lightness", StudioIcons.AdjustLightness),
    CONTRAST("Contrast", StudioIcons.AdjustContrast),
    WARMTH("Warmth", StudioIcons.AdjustWarmth),
    SATURATION("Saturation", StudioIcons.AdjustSaturation),
    HSL("HSL", StudioIcons.AdjustHsl),
    CURVES("Curves", StudioIcons.Sliders),
    HIGHLIGHT("Highlight", StudioIcons.AdjustHighlight),
    SHADOW("Shadow", StudioIcons.AdjustShadow),
    VIGNETTE("Vignette", StudioIcons.AdjustVignette),
    SHARPEN("Sharpen", StudioIcons.AdjustSharpen),
    OPACITY("Strength", StudioIcons.CompareSplit)
}

@Composable
fun ProColorAdjustBottomScreen(
    layer: EffectsAdjustmentLayer,
    selectedHslChannel: Int,
    onSelectHslChannel: (Int) -> Unit,
    isHslPickerActive: Boolean,
    sampledHslColorHex: Long?,
    onToggleHslPicker: () -> Unit,
    onDismissHslPicker: () -> Unit,
    onUpdateLayer: ((EffectsAdjustmentLayer) -> EffectsAdjustmentLayer) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(1) } // 0 = Filter, 1 = Adjust, 2 = LUT
    var selectedAdjust by remember { mutableStateOf(ProAdjustOption.LIGHTNESS) }
    var selectedCurveChannel by remember { mutableIntStateOf(0) } // 0=RGB, 1=R, 2=G, 3=B
    var savedLuts by remember { mutableStateOf<List<ImportedCubeLut>>(emptyList()) }
    var lutStatusMsg by remember { mutableStateOf<String?>(null) }
    var showCreateLutDialog by remember { mutableStateOf(false) }
    var createLutPrompt by remember { mutableStateOf("") }

    LaunchedEffect(activeTab) {
        if (activeTab == 2) {
            savedLuts = withContext(Dispatchers.IO) { CubeLutEngine.listSavedLuts(context) }
        }
        if (activeTab != 1 || selectedAdjust != ProAdjustOption.HSL) {
            onDismissHslPicker()
        }
    }

    LaunchedEffect(selectedAdjust) {
        if (selectedAdjust != ProAdjustOption.HSL && isHslPickerActive) {
            onDismissHslPicker()
        }
    }

    val lutImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            lutStatusMsg = "Importing .cube LUT..."
            val nameHint = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
            }
            val imported = withContext(Dispatchers.IO) {
                CubeLutEngine.importCubeLutFromUri(context, uri, nameHint)
            }
            if (imported != null) {
                savedLuts = withContext(Dispatchers.IO) { CubeLutEngine.listSavedLuts(context) }
                onUpdateLayer { l ->
                    l.copy(
                        lutPath = imported.filePath,
                        lutName = imported.name,
                        lutStrength = if (l.lutStrength < 0.05f) 1.0f else l.lutStrength
                    )
                }
                lutStatusMsg = "Loaded ${imported.name} (${imported.size}³)"
            } else {
                lutStatusMsg = "Invalid .cube 3D LUT file"
            }
        }
    }

    fun resetCurrentTool() {
        when (activeTab) {
            0 -> onUpdateLayer { it.copy(filterPresetId = "original", filterStrength = 1.0f) }
            2 -> onUpdateLayer { it.copy(lutPath = null, lutName = "", lutStrength = 1.0f) }
            else -> onUpdateLayer { l ->
                when (selectedAdjust) {
                    ProAdjustOption.LIGHTNESS -> l.copy(brightness = 0f, exposure = 0f)
                    ProAdjustOption.CONTRAST -> l.copy(contrast = 0f)
                    ProAdjustOption.WARMTH -> l.copy(temperature = 0f)
                    ProAdjustOption.SATURATION -> l.copy(saturation = 0f)
                    ProAdjustOption.HSL -> {
                        val nh = List(8) { i -> if (i == selectedHslChannel) 0f else (l.hslHue.getOrNull(i) ?: 0f) }
                        val ns = List(8) { i -> if (i == selectedHslChannel) 0f else (l.hslSat.getOrNull(i) ?: 0f) }
                        val nl = List(8) { i -> if (i == selectedHslChannel) 0f else (l.hslLum.getOrNull(i) ?: 0f) }
                        l.copy(hslHue = nh, hslSat = ns, hslLum = nl)
                    }
                    ProAdjustOption.CURVES -> when (selectedCurveChannel) {
                        1 -> l.copy(curveRed = VideoAdjustEngine.DEFAULT_CURVE)
                        2 -> l.copy(curveGreen = VideoAdjustEngine.DEFAULT_CURVE)
                        3 -> l.copy(curveBlue = VideoAdjustEngine.DEFAULT_CURVE)
                        else -> l.copy(curveMaster = VideoAdjustEngine.DEFAULT_CURVE)
                    }
                    ProAdjustOption.HIGHLIGHT -> l.copy(highlights = 0f)
                    ProAdjustOption.SHADOW -> l.copy(shadows = 0f)
                    ProAdjustOption.VIGNETTE -> l.copy(vignette = 0f)
                    ProAdjustOption.SHARPEN -> l.copy(sharpen = 0f)
                    ProAdjustOption.OPACITY -> l.copy(opacity = 1f)
                }
            }
        }
    }

    fun isOptionModified(opt: ProAdjustOption): Boolean = when (opt) {
        ProAdjustOption.LIGHTNESS -> abs(layer.brightness) > 0.005f || abs(layer.exposure) > 0.005f
        ProAdjustOption.CONTRAST -> abs(layer.contrast) > 0.005f
        ProAdjustOption.WARMTH -> abs(layer.temperature) > 0.005f
        ProAdjustOption.SATURATION -> abs(layer.saturation) > 0.005f
        ProAdjustOption.HSL -> (0 until 8).any { i ->
            abs(layer.hslHue.getOrNull(i) ?: 0f) > 0.005f ||
                abs(layer.hslSat.getOrNull(i) ?: 0f) > 0.005f ||
                abs(layer.hslLum.getOrNull(i) ?: 0f) > 0.005f
        }
        ProAdjustOption.CURVES ->
            VideoAdjustEngine.isCurveListModified(layer.curveMaster) ||
                VideoAdjustEngine.isCurveListModified(layer.curveRed) ||
                VideoAdjustEngine.isCurveListModified(layer.curveGreen) ||
                VideoAdjustEngine.isCurveListModified(layer.curveBlue)
        ProAdjustOption.HIGHLIGHT -> abs(layer.highlights) > 0.005f
        ProAdjustOption.SHADOW -> abs(layer.shadows) > 0.005f
        ProAdjustOption.VIGNETTE -> layer.vignette > 0.005f
        ProAdjustOption.SHARPEN -> layer.sharpen > 0.005f
        ProAdjustOption.OPACITY -> abs(layer.opacity - 1f) > 0.005f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF171717))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Header Bar: [Cancel] [Reset]  |  Filter  Adjust  LUT  |  [Done]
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
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Filter" to 0, "Adjust" to 1, "LUT" to 2).forEach { (title, idx) ->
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
                                .width(36.dp)
                                .height(2.dp)
                                .background(if (sel) Color(0xFF14B8A6) else Color.Transparent)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF14B8A6))
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Confirm",
                    tint = Color(0xFF042F2E),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 2. Tab Body
        when (activeTab) {
            0 -> {
                val isOrig = layer.filterPresetId == "original"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Slider(
                        value = if (isOrig) 0f else layer.filterStrength.coerceIn(0f, 1f),
                        onValueChange = { v -> if (!isOrig) onUpdateLayer { it.copy(filterStrength = v) } },
                        enabled = !isOrig,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF14B8A6),
                            inactiveTrackColor = Color(0xFF3A3A3A)
                        )
                    )
                    Text(
                        text = if (isOrig) "0" else "${(layer.filterStrength * 100f).roundToInt()}",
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
                        val sel = layer.filterPresetId == preset.id
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onUpdateLayer { it.copy(filterPresetId = preset.id) } }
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
                                        color = if (sel) Color(0xFF5EEAD4) else Color(0xFF343434),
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
            }

            2 -> {
                // 3D .cube LUT Importer & Strength Bar (0 MB APK bloat)
                val hasLut = !layer.lutPath.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LUT",
                        color = Color(0xFF9A9A9A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = if (hasLut) layer.lutStrength.coerceIn(0f, 1f) else 0f,
                        onValueChange = { v -> if (hasLut) onUpdateLayer { it.copy(lutStrength = v) } },
                        enabled = hasLut,
                        valueRange = 0f..1f,
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF14B8A6),
                            inactiveTrackColor = Color(0xFF3A3A3A)
                        )
                    )
                    Text(
                        text = if (hasLut) "${(layer.lutStrength * 100f).roundToInt()}%" else "0%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(34.dp)
                    )
                }

                if (!lutStatusMsg.isNullOrBlank()) {
                    Text(
                        text = lutStatusMsg.orEmpty(),
                        color = Color(0xFF5EEAD4),
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // ✦ Create LUT (AI / Procedural 17³ .cube generator)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF2B2312))
                            .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(8.dp))
                            .clickable { showCreateLutDialog = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("✦ Create", color = Color(0xFFFFD54F), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Text("AI LUT", color = Color(0xFFFFECB3), fontSize = 9.sp)
                    }

                    // + Import .cube button
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF134E4A))
                            .border(1.dp, Color(0xFF2DD4BF), RoundedCornerShape(8.dp))
                            .clickable { lutImporter.launch(arrayOf("*/*")) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("+ .cube", color = Color(0xFF5EEAD4), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Import", color = Color(0xFFCCFBF1), fontSize = 9.sp)
                    }

                    // None card
                    val noneSel = layer.lutPath.isNullOrBlank()
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (noneSel) Color(0xFF2A2A2A) else Color(0xFF202020))
                            .border(
                                width = if (noneSel) 1.5.dp else 1.dp,
                                color = if (noneSel) Color.White else Color(0xFF343434),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onUpdateLayer { it.copy(lutPath = null, lutName = "") } }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text("None", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("Off", color = Color(0xFF8E8E8E), fontSize = 9.sp)
                    }

                    // Imported & AI-Created .cube LUTs
                    savedLuts.forEach { lut ->
                        val sel = layer.lutPath == lut.filePath
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) Color(0xFF1E3A3A) else Color(0xFF232323))
                                .border(
                                    width = if (sel) 1.5.dp else 1.dp,
                                    color = if (sel) Color(0xFF5EEAD4) else Color(0xFF383838),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    onUpdateLayer { l ->
                                        l.copy(
                                            lutPath = lut.filePath,
                                            lutName = lut.name,
                                            lutStrength = if (l.lutStrength < 0.05f) 1.0f else l.lutStrength
                                        )
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = lut.name.take(14),
                                color = if (sel) Color.White else Color(0xFFD0D0D0),
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${lut.size}³ LUT",
                                color = if (sel) Color(0xFF5EEAD4) else Color(0xFF8E8E8E),
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                if (showCreateLutDialog) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1F1F28))
                            .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("✦ Create AI 3D LUT (.cube)", color = Color(0xFFFFD54F), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "✕",
                                color = Color(0xFFB0B0BE),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { showCreateLutDialog = false }
                            )
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            value = createLutPrompt,
                            onValueChange = { createLutPrompt = it },
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFFD54F)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF14141A))
                                .border(1.dp, Color(0xFF3A3A48), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            decorationBox = { inner ->
                                if (createLutPrompt.isBlank()) {
                                    Text("e.g. Teal Orange Cinema, Warm Kodak Film, Cyberpunk Neon...", color = Color(0xFF777786), fontSize = 11.sp)
                                }
                                inner()
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Teal Orange", "Kodak Warm", "Cyberpunk Neon", "Moody Dark", "Anime Pop", "Noir B&W").forEach { chip ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF2B2B36))
                                        .clickable { createLutPrompt = chip }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(chip, color = Color(0xFFE0E0EA), fontSize = 10.sp)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFFD54F))
                                .clickable {
                                    val promptText = createLutPrompt.trim().ifBlank { "Teal Orange Cinema" }
                                    scope.launch {
                                        lutStatusMsg = "Generating 17³ .cube LUT..."
                                        val created = withContext(Dispatchers.IO) {
                                            val recipe = CubeLutEngine.synthesizeRecipeFromPrompt(promptText)
                                            CubeLutEngine.generateAndSaveCubeLut(context, recipe, size = 17)
                                        }
                                        if (created != null) {
                                            savedLuts = withContext(Dispatchers.IO) { CubeLutEngine.listSavedLuts(context) }
                                            onUpdateLayer { l ->
                                                l.copy(
                                                    lutPath = created.filePath,
                                                    lutName = created.name,
                                                    lutStrength = 1.0f
                                                )
                                            }
                                            lutStatusMsg = "Created & Applied ${created.name} (17³ .cube)"
                                            showCreateLutDialog = false
                                            createLutPrompt = ""
                                        } else {
                                            lutStatusMsg = "Could not generate LUT"
                                        }
                                    }
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Generate & Apply .cube LUT", color = Color(0xFF141418), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            else -> {
                // Adjust Tab
                when (selectedAdjust) {
                    ProAdjustOption.HSL -> {
                        val curH = layer.hslHue.getOrNull(selectedHslChannel) ?: 0f
                        val curS = layer.hslSat.getOrNull(selectedHslChannel) ?: 0f
                        val curL = layer.hslLum.getOrNull(selectedHslChannel) ?: 0f

                        // 8-Color HSL Channel Dots + Surgical Pencil Video Color-Loupe Picker!
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Pencil (Video Color Picker) Icon — exclusively inside HSL tab
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isHslPickerActive) Color(0xFF14B8A6) else Color(0xFF2B2B2B))
                                    .border(
                                        width = if (isHslPickerActive) 2.dp else 1.dp,
                                        color = if (isHslPickerActive) Color.White else Color(0xFF4A4A4A),
                                        shape = CircleShape
                                    )
                                    .clickable(onClick = onToggleHslPicker),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = StudioIcons.EditPencil,
                                    contentDescription = "Pick HSL color from video",
                                    tint = if (isHslPickerActive) Color(0xFF042F2E) else Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            VideoAdjustEngine.HSL_CHANNEL_COLORS.forEachIndexed { idx, hex ->
                                val sel = selectedHslChannel == idx
                                Box(
                                    modifier = Modifier
                                        .size(23.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (sel) 2.5.dp else 1.dp,
                                            color = if (sel) Color.White else Color.Black.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectHslChannel(idx) }
                                )
                            }
                        }

                        if (isHslPickerActive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Color(
                                                sampledHslColorHex
                                                    ?: VideoAdjustEngine.HSL_CHANNEL_COLORS.getOrElse(selectedHslChannel) { 0xFFE53935L }
                                            )
                                        )
                                        .border(1.dp, Color.White, CircleShape)
                                )
                                Text(
                                    text = "Drag loupe on video · Locked: ${VideoAdjustEngine.HSL_CHANNEL_NAMES.getOrElse(selectedHslChannel) { "Red" }}",
                                    color = Color(0xFF5EEAD4),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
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
                                onUpdateLayer { l ->
                                    val next = List(8) { i -> if (i == selectedHslChannel) v else (l.hslHue.getOrNull(i) ?: 0f) }
                                    l.copy(hslHue = next)
                                }
                            }
                            HslCompactSlider("S", curS) { v ->
                                onUpdateLayer { l ->
                                    val next = List(8) { i -> if (i == selectedHslChannel) v else (l.hslSat.getOrNull(i) ?: 0f) }
                                    l.copy(hslSat = next)
                                }
                            }
                            HslCompactSlider("L", curL) { v ->
                                onUpdateLayer { l ->
                                    val next = List(8) { i -> if (i == selectedHslChannel) v else (l.hslLum.getOrNull(i) ?: 0f) }
                                    l.copy(hslLum = next)
                                }
                            }
                        }
                    }

                    ProAdjustOption.CURVES -> {
                        val activeCurve = when (selectedCurveChannel) {
                            1 -> layer.curveRed
                            2 -> layer.curveGreen
                            3 -> layer.curveBlue
                            else -> layer.curveMaster
                        }
                        val curveColor = when (selectedCurveChannel) {
                            1 -> Color(0xFFEF4444)
                            2 -> Color(0xFF22C55E)
                            3 -> Color(0xFF3B82F6)
                            else -> Color.White
                        }

                        fun updateActiveCurve(nextPts: List<Float>) {
                            onUpdateLayer { l ->
                                when (selectedCurveChannel) {
                                    1 -> l.copy(curveRed = nextPts)
                                    2 -> l.copy(curveGreen = nextPts)
                                    3 -> l.copy(curveBlue = nextPts)
                                    else -> l.copy(curveMaster = nextPts)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    Triple(0, "RGB", Color.White),
                                    Triple(1, "R", Color(0xFFEF4444)),
                                    Triple(2, "G", Color(0xFF22C55E)),
                                    Triple(3, "B", Color(0xFF3B82F6))
                                ).forEach { (chIdx, lbl, col) ->
                                    val sel = selectedCurveChannel == chIdx
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sel) col.copy(alpha = 0.22f) else Color(0xFF242424))
                                            .border(1.dp, if (sel) col else Color(0xFF3A3A3A), RoundedCornerShape(6.dp))
                                            .clickable { selectedCurveChannel = chIdx }
                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                    ) {
                                        Text(lbl, color = col, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF262626))
                                        .clickable { updateActiveCurve(listOf(0f, 0.19f, 0.50f, 0.81f, 1f)) }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("S-Curve", color = Color(0xFFCCCCCC), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF262626))
                                        .clickable { updateActiveCurve(listOf(0.08f, 0.27f, 0.50f, 0.74f, 0.94f)) }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("Matte", color = Color(0xFFCCCCCC), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        InteractiveToneCurveCanvas(
                            points = activeCurve,
                            strokeColor = curveColor,
                            onPointsChange = ::updateActiveCurve
                        )
                    }

                    else -> {
                        val (sliderVal, sliderRange, displayVal) = when (selectedAdjust) {
                            ProAdjustOption.LIGHTNESS -> Triple(
                                layer.brightness.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.brightness * 100f).roundToInt()
                            )
                            ProAdjustOption.CONTRAST -> Triple(
                                layer.contrast.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.contrast * 100f).roundToInt()
                            )
                            ProAdjustOption.WARMTH -> Triple(
                                layer.temperature.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.temperature * 100f).roundToInt()
                            )
                            ProAdjustOption.SATURATION -> Triple(
                                layer.saturation.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.saturation * 100f).roundToInt()
                            )
                            ProAdjustOption.HIGHLIGHT -> Triple(
                                layer.highlights.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.highlights * 100f).roundToInt()
                            )
                            ProAdjustOption.SHADOW -> Triple(
                                layer.shadows.coerceIn(-1f, 1f),
                                -1f..1f,
                                (layer.shadows * 100f).roundToInt()
                            )
                            ProAdjustOption.VIGNETTE -> Triple(
                                layer.vignette.coerceIn(0f, 1f),
                                0f..1f,
                                (layer.vignette * 100f).roundToInt()
                            )
                            ProAdjustOption.SHARPEN -> Triple(
                                layer.sharpen.coerceIn(0f, 1f),
                                0f..1f,
                                (layer.sharpen * 100f).roundToInt()
                            )
                            ProAdjustOption.OPACITY -> Triple(
                                layer.opacity.coerceIn(0f, 1f),
                                0f..1f,
                                (layer.opacity * 100f).roundToInt()
                            )
                            ProAdjustOption.HSL, ProAdjustOption.CURVES -> Triple(0f, -1f..1f, 0)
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
                                    onUpdateLayer { l ->
                                        when (selectedAdjust) {
                                            ProAdjustOption.LIGHTNESS -> l.copy(brightness = v)
                                            ProAdjustOption.CONTRAST -> l.copy(contrast = v)
                                            ProAdjustOption.WARMTH -> l.copy(temperature = v)
                                            ProAdjustOption.SATURATION -> l.copy(saturation = v)
                                            ProAdjustOption.HIGHLIGHT -> l.copy(highlights = v)
                                            ProAdjustOption.SHADOW -> l.copy(shadows = v)
                                            ProAdjustOption.VIGNETTE -> l.copy(vignette = v)
                                            ProAdjustOption.SHARPEN -> l.copy(sharpen = v)
                                            ProAdjustOption.OPACITY -> l.copy(opacity = v)
                                            ProAdjustOption.HSL, ProAdjustOption.CURVES -> l
                                        }
                                    }
                                },
                                valueRange = sliderRange,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color(0xFF14B8A6),
                                    inactiveTrackColor = Color(0xFF3E3E3E)
                                )
                            )
                            Text(
                                text = "$displayVal",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(34.dp)
                            )
                        }
                    }
                }

                // 3. Bottom Adjust Icon Strip (includes HSL + Curves + Strength)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProAdjustOption.entries.forEach { opt ->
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
                                tint = if (sel) Color(0xFF5EEAD4) else Color(0xFF8E8E8E),
                                modifier = Modifier.size(22.dp)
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
                                    .background(if (modified) Color(0xFF5EEAD4) else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveToneCurveCanvas(
    points: List<Float>,
    strokeColor: Color,
    onPointsChange: (List<Float>) -> Unit
) {
    val safePts = remember(points) {
        List(5) { i -> (points.getOrNull(i) ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) }
    }
    var activeHandle by remember { mutableIntStateOf(-1) }

    fun evalHermite(x: Float, pts: List<Float>): Float {
        val cx = x.coerceIn(0f, 1f) * 4f
        val seg = cx.toInt().coerceIn(0, 3)
        val t = (cx - seg).coerceIn(0f, 1f)
        val t2 = t * t
        val t3 = t2 * t
        val y0 = pts[0]; val y1 = pts[1]; val y2 = pts[2]; val y3 = pts[3]; val y4 = pts[4]
        val (p0, p1, m0, m1) = when (seg) {
            0 -> listOf(y0, y1, y1 - y0, 0.5f * (y2 - y0))
            1 -> listOf(y1, y2, 0.5f * (y2 - y0), 0.5f * (y3 - y1))
            2 -> listOf(y2, y3, 0.5f * (y3 - y1), 0.5f * (y4 - y2))
            else -> listOf(y3, y4, 0.5f * (y4 - y2), y4 - y3)
        }
        val h00 = 2f * t3 - 3f * t2 + 1f
        val h10 = t3 - 2f * t2 + t
        val h01 = -2f * t3 + 3f * t2
        val h11 = t3 - t2
        return (h00 * p0 + h10 * m0 + h01 * p1 + h11 * m1).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF101010))
            .border(1.dp, Color(0xFF2E2E2E), RoundedCornerShape(8.dp))
            .pointerInput(safePts) {
                detectTapGestures { pos ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val idx = ((pos.x / w) * 4f).roundToInt().coerceIn(0, 4)
                    val newY = (1f - (pos.y / h)).coerceIn(0f, 1f)
                    val updated = safePts.toMutableList()
                    updated[idx] = newY
                    onPointsChange(updated)
                }
            }
            .pointerInput(safePts) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.coerceAtLeast(1).toFloat()
                        activeHandle = ((offset.x / w) * 4f).roundToInt().coerceIn(0, 4)
                    },
                    onDragEnd = { activeHandle = -1 },
                    onDragCancel = { activeHandle = -1 },
                    onDrag = { change, _ ->
                        change.consume()
                        val idx = activeHandle.takeIf { it in 0..4 } ?: return@detectDragGestures
                        val h = size.height.coerceAtLeast(1).toFloat()
                        val newY = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                        val updated = safePts.toMutableList()
                        updated[idx] = newY
                        onPointsChange(updated)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(108.dp)) {
            val w = size.width
            val h = size.height
            // 4x4 Grid
            for (i in 1..3) {
                val gx = w * (i / 4f)
                val gy = h * (i / 4f)
                drawLine(Color(0xFF262626), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                drawLine(Color(0xFF262626), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            }
            // Identity diagonal
            drawLine(Color(0xFF3E3E3E), Offset(0f, h), Offset(w, 0f), strokeWidth = 1.5f)
            // Smooth spline matching GPU evalCurve5
            val path = Path()
            val steps = 48
            for (s in 0..steps) {
                val xNorm = s / steps.toFloat()
                val yNorm = evalHermite(xNorm, safePts)
                val px = xNorm * w
                val py = (1f - yNorm) * h
                if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color = strokeColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
            // 5 Control Nodes
            for (i in 0..4) {
                val cx = (i / 4f) * w
                val cy = (1f - safePts[i]) * h
                val isAct = activeHandle == i
                drawCircle(color = Color(0xFF101010), radius = if (isAct) 9.5f else 7f, center = Offset(cx, cy))
                drawCircle(color = strokeColor, radius = if (isAct) 9.5f else 7f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
            }
        }
    }
}
