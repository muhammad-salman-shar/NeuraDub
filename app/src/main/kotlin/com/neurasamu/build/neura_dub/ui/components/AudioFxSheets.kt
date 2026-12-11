package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.AudioFxConstants
import com.neurasamu.build.neura_dub.audio.ClipFxState
import com.neurasamu.build.neura_dub.audio.VoiceFxPreset
import com.neurasamu.build.neura_dub.model.AudioClipItem
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val FxSheetBg = Color(0xFF141418)
private val FxCardBg = Color(0xFF1E1E26)
private val FxPurple = Color(0xFFB388FF)
private val FxPurpleDeep = Color(0xFF7C4DFF)
private val FxCyan = Color(0xFF22D3EE)
private val FxRose = Color(0xFFFF5E7E)

@Composable
fun ClipVolumeBottomSheet(
    title: String,
    volume: Float,
    isMuted: Boolean,
    onVolumeChangeLive: (Float, Boolean) -> Unit,
    onConfirm: () -> Unit
) {
    val displayVol = if (isMuted) 0f else volume.coerceIn(0f, 2f)
    val volLabel = if (isMuted || displayVol <= 0.005f) "0%" else "${(displayVol * 100f).roundToInt()}%"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(FxSheetBg)
            .border(1.dp, Color(0xFF2B2B36), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = FxPurple,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = volLabel,
                    color = if (isMuted) FxRose else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable {
                            val nextMute = !isMuted
                            val nextVol = if (!nextMute && volume <= 0.01f) 1.0f else volume
                            onVolumeChangeLive(nextVol, nextMute)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 25.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isMuted) FxRose.copy(alpha = 0.25f) else FxCardBg)
                            .border(1.dp, if (isMuted) FxRose else Color(0xFF4A4068), RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) StudioIcons.VolumeOff else StudioIcons.VolumeOn,
                            contentDescription = if (isMuted) "Unmute audio clip" else "Mute audio clip",
                            tint = if (isMuted) FxRose.copy(alpha = 0.72f) else Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(FxPurpleDeep)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = StudioIcons.CheckMark, contentDescription = "Save", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        Slider(
            value = displayVol,
            onValueChange = { v -> onVolumeChangeLive(v, v <= 0.005f) },
            valueRange = 0f..2f,
            modifier = Modifier.height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = FxPurple,
                inactiveTrackColor = Color(0xFF323240)
            )
        )
    }
}

@Composable
fun ClipSpeedBottomSheet(
    title: String,
    speed: Float,
    keepPitch: Boolean,
    showSmoothSlowMo: Boolean = false,
    smoothSlowMo: Boolean = false,
    speedRamps: List<EffectsSpeedRampPoint> = emptyList(),
    clipDurationMs: Long = 5_000L,
    currentTimeMs: Long = 0L,
    onSpeedChange: (Float) -> Unit,
    onKeepPitchToggle: (Boolean) -> Unit,
    onSmoothSlowMoToggle: (Boolean) -> Unit = {},
    onSpeedRampsChange: (List<EffectsSpeedRampPoint>) -> Unit = {},
    onConfirm: () -> Unit
) {
    var showTypeDialog by remember { mutableStateOf(false) }
    var speedInput by remember(speed) { mutableStateOf(formatSpeedValue(speed)) }
    var speedModeTab by remember { mutableStateOf(if (showSmoothSlowMo && speedRamps.size >= 2) "Curve" else "Normal") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(FxSheetBg)
            .border(1.dp, Color(0xFF2B2B36), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: Speed label (tap to type exact value) + Keep Pitch toggle + ✓
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    color = Color(0xFFB5B5C5),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(FxCardBg)
                        .border(1.dp, FxPurple.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable {
                            speedInput = formatSpeedValue(speed)
                            showTypeDialog = true
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${formatSpeedValue(speed)}x",
                        color = FxPurple,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showSmoothSlowMo) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (smoothSlowMo) Color(0xFF0E3A47) else FxCardBg)
                            .border(
                                1.dp,
                                if (smoothSlowMo) Color(0xFF22D3EE) else Color(0xFF3A3A48),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSmoothSlowMoToggle(!smoothSlowMo) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (smoothSlowMo) "Smooth ON" else "Smooth",
                            color = if (smoothSlowMo) Color(0xFF67E8F9) else Color(0xFFB5B5C5),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (keepPitch) FxPurpleDeep else FxCardBg)
                        .border(
                            1.dp,
                            if (keepPitch) FxPurple else Color(0xFF3A3A48),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onKeepPitchToggle(!keepPitch) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (keepPitch) "Keep pitch" else "Pitch OFF",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(FxPurpleDeep)
                        .clickable(onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = StudioIcons.CheckMark, contentDescription = "Save", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (showSmoothSlowMo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Normal", "Curve").forEach { tab ->
                    val sel = speedModeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) FxPurpleDeep else FxCardBg)
                            .border(
                                1.dp,
                                if (sel) FxPurple else Color(0xFF343444),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { speedModeTab = tab }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tab == "Curve" && speedRamps.size >= 2) "Curve Slow-Mo ●" else if (tab == "Curve") "Curve Slow-Mo" else "Normal Speed",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (showSmoothSlowMo && speedModeTab == "Curve") {
            SpeedCurveEditorPanel(
                speedRamps = speedRamps,
                totalDurationMs = clipDurationMs,
                currentTimeMs = currentTimeMs,
                onSpeedRampsChange = onSpeedRampsChange
            )
        } else {
        // Preset chips: 0.1x 0.2x 0.5x 0.75x 1x 1.2x 1.5x 2x 3x 4x
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(AudioFxConstants.SPEED_PRESETS) { preset ->
                val selected = abs(speed - preset) < 0.025f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) FxPurpleDeep else FxCardBg)
                        .border(
                            1.dp,
                            if (selected) FxPurple else Color(0xFF343444),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSpeedChange(preset) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${formatSpeedValue(preset)}x",
                        color = if (selected) Color.White else Color(0xFFC8C8D8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Slider 0.1x .. 4.0x (step 0.05)
        Slider(
            value = speed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED),
            onValueChange = { raw ->
                val stepped = ((raw / AudioFxConstants.SPEED_STEP).roundToInt() * AudioFxConstants.SPEED_STEP)
                    .coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
                onSpeedChange(stepped)
            },
            valueRange = AudioFxConstants.MIN_SPEED..AudioFxConstants.MAX_SPEED,
            modifier = Modifier.height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = FxPurple,
                inactiveTrackColor = Color(0xFF323240)
            )
        )
        }
    }

    if (showTypeDialog) {
        AlertDialog(
            onDismissRequest = { showTypeDialog = false },
            containerColor = FxCardBg,
            title = { Text("Enter Speed (0.1x – 4.0x)", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = speedInput,
                    onValueChange = { speedInput = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("Speed multiplier", color = Color(0xFFB5B5C5)) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = speedInput.trim().toFloatOrNull()
                        if (parsed != null) {
                            onSpeedChange(parsed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED))
                        }
                        showTypeDialog = false
                    }
                ) {
                    Text("Apply", color = FxPurple, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTypeDialog = false }) {
                    Text("Cancel", color = Color(0xFFB5B5C5))
                }
            }
        )
    }
}

@Composable
fun AudioEqFxPanel(
    clip: AudioClipItem,
    applyToAllRecordings: Boolean,
    onToggleApplyToAllRecordings: (Boolean) -> Unit,
    onSelectPreset: (VoiceFxPreset) -> Unit,
    onUpdateEqBand: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onKeepPitchToggle: (Boolean) -> Unit,
    onUpdateFx: ((ClipFxState) -> ClipFxState) -> Unit,
    onConfirm: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Presets", "EQ", "Pitch & Speed", "FX")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(FxSheetBg)
            .border(1.dp, Color(0xFF2B2B36), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Tab bar + Apply to all recordings + ✓
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) FxPurpleDeep else FxCardBg)
                            .clickable { activeTab = idx }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color.White else Color(0xFFB8B8C8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(FxPurpleDeep)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = StudioIcons.CheckMark, contentDescription = "Save", tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }

        // Apply to all recordings toggle row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(FxCardBg)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Apply to all recordings",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Switch(
                checked = applyToAllRecordings,
                onCheckedChange = onToggleApplyToAllRecordings,
                modifier = Modifier.height(26.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = FxPurpleDeep
                )
            )
        }

        when (activeTab) {
            // TAB 0: 21 VOICE/AUDIO PRESETS
            0 -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Presets", color = Color(0xFFC5C5D6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        TabResetPill(onClick = { onSelectPreset(VoiceFxPreset.NORMAL) })
                    }
                    LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(VoiceFxPreset.entries) { preset ->
                        val isSel = clip.fx.presetName == preset.displayName
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) FxPurpleDeep else FxCardBg)
                                .border(
                                    1.dp,
                                    if (isSel) FxPurple else Color(0xFF333342),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectPreset(preset) }
                                .padding(horizontal = 11.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset.displayName,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    }
                }
                }
            }

            // TAB 1: 10-BAND GRAPHIC EQ (±12dB, Reset)
            1 -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("10-Band EQ (±12 dB)", color = Color(0xFFC5C5D6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        TabResetPill(onClick = onResetEq)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 156.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AudioFxConstants.EQ_BAND_LABELS.forEachIndexed { idx, freqLabel ->
                            val gain = clip.eqBands.getOrNull(idx) ?: 0f
                            val typeTag = when (idx) {
                                0 -> "LS"
                                9 -> "HS"
                                else -> "PK"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${freqLabel}Hz",
                                    color = Color(0xFFC8C8D8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(42.dp)
                                )
                                Slider(
                                    value = gain.coerceIn(AudioFxConstants.EQ_MIN_DB, AudioFxConstants.EQ_MAX_DB),
                                    onValueChange = { v -> onUpdateEqBand(idx, (v * 2f).roundToInt() / 2f) },
                                    valueRange = AudioFxConstants.EQ_MIN_DB..AudioFxConstants.EQ_MAX_DB,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = FxCyan,
                                        inactiveTrackColor = Color(0xFF30303E)
                                    )
                                )
                                Text(
                                    text = String.format(Locale.US, "%+.0f (%s)", gain, typeTag),
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    modifier = Modifier.width(52.dp)
                                )
                            }
                        }
                    }
                }
            }

            // TAB 2: PITCH & SPEED
            2 -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pitch & Speed", color = Color(0xFFC5C5D6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        TabResetPill(onClick = {
                            onPitchChange(0f)
                            onSpeedChange(1.0f)
                            onKeepPitchToggle(true)
                        })
                    }
                    FxSliderRow(
                        label = "Pitch",
                        valueText = String.format(Locale.US, "%+.1f st", clip.pitchSemitones),
                        value = clip.pitchSemitones.coerceIn(AudioFxConstants.PITCH_MIN_SEMITONES, AudioFxConstants.PITCH_MAX_SEMITONES),
                        range = AudioFxConstants.PITCH_MIN_SEMITONES..AudioFxConstants.PITCH_MAX_SEMITONES,
                        onValueChange = { v ->
                            val stepped = (v * 10f).roundToInt() / 10f
                            onPitchChange(stepped)
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Speed ${formatSpeedValue(clip.speed)}x",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (clip.keepPitch) FxPurpleDeep else FxCardBg)
                                .border(1.dp, if (clip.keepPitch) FxPurple else Color(0xFF3B3B4A), RoundedCornerShape(8.dp))
                                .clickable { onKeepPitchToggle(!clip.keepPitch) }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (clip.keepPitch) "Keep pitch" else "Pitch OFF",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Ultra slow 0.25x" to 0.25f,
                            "Slow-mo 0.5x" to 0.5f,
                            "Speed-up 1.5x" to 1.5f,
                            "Fast 2x" to 2.0f
                        ).forEach { (label, spd) ->
                            val sel = abs(clip.speed - spd) < 0.03f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) FxPurpleDeep else FxCardBg)
                                    .clickable { onSpeedChange(spd) }
                                    .padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Slider(
                        value = clip.speed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED),
                        onValueChange = { raw ->
                            val stepped = ((raw / AudioFxConstants.SPEED_STEP).roundToInt() * AudioFxConstants.SPEED_STEP)
                                .coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
                            onSpeedChange(stepped)
                        },
                        valueRange = AudioFxConstants.MIN_SPEED..AudioFxConstants.MAX_SPEED,
                        modifier = Modifier.height(26.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = FxPurple,
                            inactiveTrackColor = Color(0xFF323240)
                        )
                    )
                }
            }

            // TAB 3: FX SLIDERS + COMPRESSOR TOGGLE
            else -> {
                val fx = clip.fx
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("FX", color = Color(0xFFC5C5D6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        TabResetPill(onClick = { onUpdateFx { ClipFxState(presetName = "Normal") } })
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 152.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                    FxSliderRow(
                        label = "Bass Boost",
                        valueText = String.format(Locale.US, "%+.1f dB", fx.bassBoostDb),
                        value = fx.bassBoostDb.coerceIn(-12f, 12f),
                        range = -12f..12f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", bassBoostDb = v) } }
                    )
                    FxSliderRow(
                        label = "Treble Boost",
                        valueText = String.format(Locale.US, "%+.1f dB", fx.trebleBoostDb),
                        value = fx.trebleBoostDb.coerceIn(-12f, 12f),
                        range = -12f..12f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", trebleBoostDb = v) } }
                    )
                    FxSliderRow(
                        label = "Reverb",
                        valueText = "${(fx.reverb * 100f).roundToInt()}%",
                        value = fx.reverb.coerceIn(0f, 1f),
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", reverb = v) } }
                    )
                    FxSliderRow(
                        label = "Echo",
                        valueText = "${(fx.echo * 100f).roundToInt()}%",
                        value = fx.echo.coerceIn(0f, 1f),
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", echo = v) } }
                    )
                    FxSliderRow(
                        label = "Distortion",
                        valueText = "${(fx.distortion * 100f).roundToInt()}%",
                        value = fx.distortion.coerceIn(0f, 1f),
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", distortion = v) } }
                    )
                    FxSliderRow(
                        label = "Vibrato / Wave",
                        valueText = "${(fx.vibrato * 100f).roundToInt()}%",
                        value = fx.vibrato.coerceIn(0f, 1f),
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", vibrato = v) } }
                    )
                    FxSliderRow(
                        label = "Ring-Mod",
                        valueText = "${(fx.ringMod * 100f).roundToInt()}%",
                        value = fx.ringMod.coerceIn(0f, 1f),
                        range = 0f..1f,
                        onValueChange = { v -> onUpdateFx { it.copy(presetName = "Custom", ringMod = v) } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Compressor", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = fx.compressorEnabled,
                            onCheckedChange = { on -> onUpdateFx { it.copy(presetName = "Custom", compressorEnabled = on) } },
                            modifier = Modifier.height(26.dp),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = FxPurpleDeep
                            )
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun TabResetPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(FxCardBg)
            .border(1.dp, Color(0xFF3E3E4F), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = StudioIcons.ResetArrow,
            contentDescription = "Reset",
            tint = FxCyan,
            modifier = Modifier.size(12.dp)
        )
        Text("Reset", color = FxCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FxSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color(0xFFC8C8D8), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(24.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = FxPurple,
                inactiveTrackColor = Color(0xFF323240)
            )
        )
    }
}

private fun formatSpeedValue(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return when {
        abs(rounded - rounded.roundToInt()) < 0.005f -> "${rounded.roundToInt()}"
        abs(rounded * 10f - (rounded * 10f).roundToInt()) < 0.05f -> String.format(Locale.US, "%.1f", rounded)
        else -> String.format(Locale.US, "%.2f", rounded)
    }
}
