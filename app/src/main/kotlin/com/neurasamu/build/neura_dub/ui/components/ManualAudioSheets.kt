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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EffectsSfxItem
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxSpec
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private fun EditSnapshot.ensurePlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 3, name = "Manual Studio Edit")

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    accent: Color = StudioCyan,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.20f) else Color(0xFF1B1B1F))
            .border(1.dp, if (selected) accent else Color(0xFF2D2D34), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFBDBDC4),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun ClipActionPill(
    label: String,
    enabled: Boolean = true,
    accent: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) Color(0xFF222228) else Color(0xFF151519))
            .border(
                1.dp,
                if (enabled) accent.copy(alpha = 0.45f) else Color(0xFF26262C),
                RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) accent else Color(0xFF55555D),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun ManualAudioSfxSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sfxAssets = listOf(
        "whoosh", "whoosh_heavy", "whoosh_fast", "riser", "cinematic_riser",
        "bass_drop", "sub_boom", "impact_hit", "punch_hit", "glitch_zap",
        "camera_shutter", "tape_stop", "heartbeat"
    )
    var volume by remember { mutableFloatStateOf(0.85f) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Sound Effects (48kHz Offline)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        if (!status.isNullOrBlank()) {
            Text(status!!, color = StudioCyan, fontSize = 11.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sfxAssets.forEach { asset ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            status = "Synthesizing ${asset.replace('_', ' ')}..."
                            scope.launch {
                                val dur = ProceduralSfxSynthesizer.defaultDurationMs(asset)
                                val wavFile = withContext(Dispatchers.IO) {
                                    ProceduralSfxSynthesizer.getOrSynthesizeWav(
                                        context = context,
                                        asset = asset,
                                        durationMs = dur,
                                        pitchSemitones = 0f
                                    )
                                }
                                if (wavFile != null && wavFile.exists()) {
                                    val id = "man_sfx_${UUID.randomUUID().toString().take(8)}"
                                    onUpdateEdit { snap ->
                                        val sfxLane = (snap.audioClips.filterNot { it.id.startsWith("ai_sfx_") || it.id.startsWith("man_sfx_") }
                                            .maxOfOrNull { it.laneIndex } ?: -1) + 1
                                        val clip = AudioClipItem(
                                            id = id,
                                            kind = ClipKind.MUSIC,
                                            title = "SFX: ${asset.replace('_', ' ')}",
                                            sourcePathOrUri = wavFile.absolutePath,
                                            isUri = false,
                                            startMs = currentTimeMs.coerceAtLeast(0L),
                                            durationMs = dur,
                                            laneIndex = sfxLane,
                                            volume = volume,
                                            enhanceEngineEnabled = false,
                                            voicePreset = "Raw",
                                            noiseGate = 0f,
                                            deReverb = 0f,
                                            eqBass = 0f,
                                            eqPresence = 0f,
                                            compressorDrive = 0f,
                                            pitchSemitones = 0f
                                        )
                                        val p = snap.ensurePlan()
                                        val sfxSpec = EffectsSfxItem(id = id, asset = asset, startMs = currentTimeMs, durationMs = dur, volume = volume)
                                        snap.copy(
                                            audioClips = snap.audioClips + clip,
                                            activeEffectsPlan = p.copy(sfxLayers = p.sfxLayers + sfxSpec)
                                        )
                                    }
                                    status = "Added ${asset.replace('_', ' ')} at ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)}"
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(asset.replace('_', ' '), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("SFX Volume: ${(volume * 100).toInt()}%", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(value = volume, onValueChange = { volume = it }, valueRange = 0.1f..2.0f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Manual Audio Sweep Sheet (Muffled Lowpass Buildup & Volume Ramp)
 */
@Composable
fun ManualAudioSweepSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val activeSweeps = project.editState.activeEffectsPlan?.audioAutomations.orEmpty()
    var durMs by remember { mutableFloatStateOf(1600f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Audio Sweeps (${activeSweeps.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClipActionPill("Muffled -> Clear (Drop)", accent = StudioCyan) {
                val item = EffectsAudioAutomation(
                    id = "swp_${UUID.randomUUID().toString().take(8)}",
                    type = "lowpass_sweep",
                    startMs = currentTimeMs.coerceAtLeast(0L),
                    durationMs = durMs.toLong(),
                    startCutoffHz = 360f,
                    endCutoffHz = 18_500f,
                    easing = "expo_in"
                )
                onUpdateEdit { snap ->
                    val p = snap.ensurePlan()
                    snap.copy(activeEffectsPlan = p.copy(audioAutomations = p.audioAutomations + item))
                }
            }
            ClipActionPill("Clear -> Underwater", accent = StudioCyan) {
                val item = EffectsAudioAutomation(
                    id = "swp_${UUID.randomUUID().toString().take(8)}",
                    type = "lowpass_sweep",
                    startMs = currentTimeMs.coerceAtLeast(0L),
                    durationMs = durMs.toLong(),
                    startCutoffHz = 18_500f,
                    endCutoffHz = 360f,
                    easing = "ease_out"
                )
                onUpdateEdit { snap ->
                    val p = snap.ensurePlan()
                    snap.copy(activeEffectsPlan = p.copy(audioAutomations = p.audioAutomations + item))
                }
            }
            ClipActionPill("Volume Fade-In Ramp", accent = Color.White) {
                val item = EffectsAudioAutomation(
                    id = "swp_${UUID.randomUUID().toString().take(8)}",
                    type = "volume_ramp",
                    startMs = currentTimeMs.coerceAtLeast(0L),
                    durationMs = durMs.toLong(),
                    startVolume = 0.1f,
                    endVolume = 1.0f,
                    easing = "ease_in_out"
                )
                onUpdateEdit { snap ->
                    val p = snap.ensurePlan()
                    snap.copy(activeEffectsPlan = p.copy(audioAutomations = p.audioAutomations + item))
                }
            }
        }
        Text("Sweep Duration: ${durMs.toInt()} ms", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(value = durMs, onValueChange = { durMs = it }, valueRange = 300f..6000f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))
        if (activeSweeps.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSweeps.forEach { sw ->
                    ClipActionPill("${sw.type.replace('_', ' ')} @ ${String.format(Locale.US, "%.1fs", sw.startMs / 1000f)} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val p = snap.ensurePlan()
                            snap.copy(activeEffectsPlan = p.copy(audioAutomations = p.audioAutomations.filterNot { it.id == sw.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
