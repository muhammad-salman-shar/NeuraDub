package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt

/**
 * Reusable bottom screen header with mandatory Cancel (✕) and Confirm/Save (✓) actions.
 * Nothing is permanently committed until (✓) is clicked; (✕) discards staged edits.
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
        // Cancel / Revert (✕)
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
            Text("✕", color = StudioRose, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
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
            // Confirm / Save (✓)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .semantics { contentDescription = "Save edit" }
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Text("✓", color = StudioBg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun VideoFilterBottomScreen(
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BottomToolActionHeader(
            title = "Color & Filter",
            subtitle = "Tap ✓ to save • ✕ to discard",
            onCancel = onCancel,
            onConfirm = onConfirm
        )
        Column {
            Text(
                text = "Brightness (${(state.brightness * 100).roundToInt()})",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Slider(
                value = state.brightness,
                onValueChange = { v -> onUpdateEdit { it.copy(brightness = v) } },
                valueRange = -0.5f..0.5f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
        }
        Column {
            Text(
                text = "Contrast (${(state.contrast * 100).roundToInt()}%) • Saturation (${(state.saturation * 100).roundToInt()}%)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Slider(
                value = state.contrast,
                onValueChange = { v -> onUpdateEdit { it.copy(contrast = v, saturation = v) } },
                valueRange = 0.5f..1.8f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
        }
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
            subtitle = "Tap ✓ to save • ✕ to discard",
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
