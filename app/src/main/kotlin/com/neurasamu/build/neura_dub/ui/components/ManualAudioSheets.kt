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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private fun EditSnapshot.ensureAudioPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 3, name = "Manual Studio Edit")

@Composable
private fun AudioActionPill(
    label: String,
    accent: Color = StudioCyan,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF222228))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
    val sfxAssets = remember {
        listOf(
            "whoosh", "whoosh_heavy", "whoosh_fast", "riser", "cinematic_riser",
            "bass_drop", "sub_boom", "impact_hit", "punch_hit", "glitch_zap",
            "camera_shutter", "tape_stop", "heartbeat"
        )
    }
    var volume by remember { mutableFloatStateOf(0.85f) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Offline SFX Studio", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            AudioActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        if (!status.isNullOrBlank()) {
            Text(status!!, color = StudioCyan, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sfxAssets.forEach { asset ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            scope.launch {
                                try {
                                    val wavFile = withContext(Dispatchers.IO) {
                                        ProceduralSfxSynthesizer.getOrGenerateSfxWav(context, asset)
                                    }
                                    if (wavFile != null && wavFile.exists()) {
                                        val dur = ProceduralSfxSynthesizer.durationMsFor(asset)
                                        val clip = AudioClipItem(
                                            id = "sfx_${UUID.randomUUID().toString().take(8)}",
                                            kind = ClipKind.MUSIC,
                                            label = "SFX: ${asset.replace('_', ' ')}",
                                            sourcePathOrUri = wavFile.absolutePath,
                                            isUri = false,
                                            startTimeMs = currentTimeMs.coerceAtLeast(0L),
                                            sourceDurationMs = dur,
                                            volume = volume
                                        )
                                        onUpdateEdit { snap ->
                                            snap.copy(audioClips = snap.audioClips + clip)
                                        }
                                        status = "Added ${asset.replace('_', ' ')} at ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)}"
                                    }
                                } catch (e: Throwable) {
                                    status = "SFX error: ${e.message ?: "failed"}"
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
        Slider(
            value = volume.coerceIn(0.1f, 2.0f),
            onValueChange = { volume = it },
            valueRange = 0.1f..2.0f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun ManualAudioSweepSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeSweeps = project.editState.activeEffectsPlan?.audioAutomations.orEmpty()
    var durMs by remember { mutableFloatStateOf(1600f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Audio Sweeps (${activeSweeps.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            AudioActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "lowpass_in" to "Muffled → Clear",
                "lowpass_out" to "Clear → Muffled",
                "volume_fade_in" to "Volume Swell In",
                "volume_fade_out" to "Volume Fade Out"
            ).forEach { (kind, label) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            val start = currentTimeMs.coerceIn(0L, (totalDurMs - 300L).coerceAtLeast(0L))
                            val span = durMs.toLong().coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
                            val auto = EffectsAudioAutomation(
                                id = "swp_${UUID.randomUUID().toString().take(8)}",
                                type = kind,
                                startMs = start,
                                durationMs = span
                            )
                            onUpdateEdit { snap ->
                                val plan = snap.ensureAudioPlan()
                                snap.copy(activeEffectsPlan = plan.copy(audioAutomations = plan.audioAutomations + auto))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("Sweep Duration: ${durMs.toInt()} ms", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(
            value = durMs.coerceIn(300f, 6000f),
            onValueChange = { durMs = it },
            valueRange = 300f..6000f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        if (activeSweeps.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSweeps.forEach { sw ->
                    AudioActionPill("${sw.type.replace('_', ' ')} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensureAudioPlan()
                            snap.copy(activeEffectsPlan = plan.copy(audioAutomations = plan.audioAutomations.filterNot { it.id == sw.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
