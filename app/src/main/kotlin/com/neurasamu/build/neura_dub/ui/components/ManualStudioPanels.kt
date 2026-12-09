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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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

private const val ANIM_PRESET_PREFIX = "[ANIM] "
private const val EFFECT_PRESET_PREFIX = "[FX] "

private const val SAMU_EFFECT_SAMPLE_PROMPT = """You are creating a custom visual effect JSON for the SaMuDub Android Video Engine (schema_version 3).
Below is only a reference sample showing how SaMuDub reads effect JSON. Do not limit your creativity to this sample — follow the user's request freely and combine any visual_effects, camera_keyframes, overlay_layers, or blend styles that best achieve their vision. Return ONLY valid JSON.

Sample JSON:
{
  "schema_version": 3,
  "mode": "merge",
  "name": "Cyber Pulse",
  "visual_effects": [
    { "id": "fx_1", "type": "rgb_split", "start_ms": 0, "duration_ms": 1200, "intensity": 65 },
    { "id": "fx_2", "type": "bloom", "start_ms": 0, "duration_ms": 1200, "intensity": 55 }
  ],
  "overlay_layers": [
    { "id": "ov_1", "type": "bokeh_orbs", "blend_mode": "screen", "start_ms": 0, "duration_ms": 1200, "opacity": 0.45 }
  ]
}

Available visual_effects types include: shake, rotational_shake, motion_blur, radial_blur, blur_in, blur_out, defocus, glitch, rgb_split, crt_bars, flash, strobe, invert_flash, ghost_echo, bloom, lens_flare, vhs, toon_shade, ripple, red_light_leak, stretch_reveal, embers, dust, rain, snow, halftone, starfield.

Now create the effect I describe below:
[USER REQUEST HERE]"""

private data class BuiltInAnimOption(
    val id: String,
    val label: String,
    val type: String,
    val phase: String,
    val defaultDurationMs: Long,
    val defaultIntensity: Float
)

private val BUILT_IN_IN_ANIMS = listOf(
    BuiltInAnimOption("in_zoom_burst", "Zoom Burst", "zoom_burst", "in", 500L, 65f),
    BuiltInAnimOption("in_slide_left", "Slide Left", "slide_left", "in", 450L, 60f),
    BuiltInAnimOption("in_slide_right", "Slide Right", "slide_right", "in", 450L, 60f),
    BuiltInAnimOption("in_shake_in", "Shake In", "shake_in", "in", 450L, 65f),
    BuiltInAnimOption("in_pop", "Pop In", "pop", "in", 380L, 60f),
    BuiltInAnimOption("in_spin", "Spin In", "spin", "in", 550L, 70f)
)

private val BUILT_IN_OUT_ANIMS = listOf(
    BuiltInAnimOption("out_slide_left", "Slide Left Out", "slide_left", "out", 450L, 60f),
    BuiltInAnimOption("out_slide_right", "Slide Right Out", "slide_right", "out", 450L, 60f),
    BuiltInAnimOption("out_pop", "Pop Out", "pop", "out", 380L, 55f),
    BuiltInAnimOption("out_zoom_burst", "Zoom Out", "zoom_burst", "out", 500L, 65f),
    BuiltInAnimOption("out_spin", "Spin Out", "spin", "out", 500L, 65f)
)

private val BUILT_IN_COMBO_ANIMS = listOf(
    BuiltInAnimOption("cb_swing", "Pendulum Swing", "swing", "combo", 800L, 60f),
    BuiltInAnimOption("cb_zoom_burst", "Zoom Punch", "zoom_burst", "combo", 550L, 70f),
    BuiltInAnimOption("cb_shake_in", "Impact Shake", "shake_in", "combo", 500L, 70f),
    BuiltInAnimOption("cb_spin", "360 Spin", "spin", "combo", 650L, 70f),
    BuiltInAnimOption("cb_slide", "Whip Slide", "slide", "combo", 500L, 65f),
    BuiltInAnimOption("cb_pop", "Bounce Pop", "pop", "combo", 450L, 65f)
)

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

/**
 * Full Animation Studio Sheet:
 * - Top "+ Create Animation" button (JSON-powered, Apply & Save directly)
 * - Categorized tabs: [My Creates] [In] [Out] [Combo]
 * - Active Animation Clips strip with Edit / Copy / Paste / Duplicate / Split / Delete
 */
/**
 * Exact Text-style inline toolbar for Animations:
 * [X]  [Add] [Edit] [Split] [Duplicate] [Delete]  [Check]
 */
@Composable
fun ManualAnimationStudioSheet(
    project: StudioProject,
    currentTimeMs: Long,
    savedPresets: List<SavedEffectsPreset>,
    onSavePreset: (String, String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onApplyJsonEffects: (String) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeAnims = project.editState.activeEffectsPlan?.comboAnimations.orEmpty()
    val myCreatedAnims = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(ANIM_PRESET_PREFIX) }
    }

    var selectedTab by remember { mutableStateOf("My Creates") }
    var showCreateJson by remember { mutableStateOf(false) }
    var editingPresetId by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var customJson by remember {
        mutableStateOf(
            """{
  "schema_version": 3,
  "mode": "merge",
  "name": "My Custom Anim",
  "combo_animations": [
    { "id": "custom_1", "type": "zoom_burst", "phase": "combo", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 600, "intensity": 72 }
  ]
}"""
        )
    }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val directClip = activeAnims.find { it.id == selectedClipId } ?: activeAnims.lastOrNull()

    // Direct Edit Mode: opened immediately when tapping Edit on toolbar or tapping a selected blue clip
    if (startInDirectEdit && directClip != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Edit: ${directClip.type.replace('_', ' ')}",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${directClip.phase.uppercase()} · Start ${String.format(Locale.US, "%.2fs", directClip.startMs / 1000f)}",
                        color = StudioCyan,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCyan)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Done", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF17171D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Duration (${directClip.durationMs} ms)", color = Color(0xFFD0D0DA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = directClip.durationMs.toFloat().coerceIn(150f, 5000f),
                    onValueChange = { v ->
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(
                                activeEffectsPlan = plan.copy(
                                    comboAnimations = plan.comboAnimations.map {
                                        if (it.id == directClip.id) it.copy(durationMs = v.toLong()) else it
                                    }
                                )
                            )
                        }
                    },
                    valueRange = 150f..5000f,
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )

                Text("Intensity (${directClip.intensity.toInt()}%)", color = Color(0xFFD0D0DA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = directClip.intensity.coerceIn(10f, 100f),
                    onValueChange = { v ->
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(
                                activeEffectsPlan = plan.copy(
                                    comboAnimations = plan.comboAnimations.map {
                                        if (it.id == directClip.id) it.copy(intensity = v) else it
                                    }
                                )
                            )
                        }
                    },
                    valueRange = 10f..100f,
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        return
    }

    fun addComboAnim(opt: BuiltInAnimOption) {
        val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
        val dur = opt.defaultDurationMs.coerceAtMost((totalDurMs - start).coerceAtLeast(150L))
        val newItem = EffectsComboAnim(
            id = "anim_${UUID.randomUUID().toString().take(8)}",
            type = opt.type,
            phase = opt.phase,
            startMs = start,
            durationMs = dur,
            intensity = opt.defaultIntensity
        )
        onUpdateEdit { snap ->
            val plan = snap.ensurePlan()
            snap.copy(
                activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + newItem),
                activeEffectsName = "Animation: ${opt.label}"
            )
        }
        onSelectClipId(newItem.id)
        statusMsg = "Added ${opt.label} at ${String.format(Locale.US, "%.2fs", start / 1000f)}"
    }

    fun applyCustomAnimJsonToTimeline(title: String, rawJson: String) {
        val check = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        if (check is SanitizeResult.Failure) {
            statusMsg = check.reason
            return
        }
        val spec = (check as SanitizeResult.Success).spec
        val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
        val createdClips = if (spec.comboAnimations.isNotEmpty()) {
            val baseStart = spec.comboAnimations.minOf { it.startMs }
            spec.comboAnimations.map { ca ->
                val rel = (ca.startMs - baseStart).coerceAtLeast(0L)
                val sMs = (start + rel).coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                val dMs = ca.durationMs.coerceIn(150L, (totalDurMs - sMs).coerceAtLeast(150L))
                ca.copy(
                    id = "anim_${UUID.randomUUID().toString().take(8)}",
                    startMs = sMs,
                    durationMs = dMs
                )
            }
        } else {
            // Custom JSON uses camera_keyframes / effects: still add a named clip on the blue track!
            val spanDur = (
                spec.cameraKeyframes.maxOfOrNull { it.timeMs }
                    ?: spec.visualEffects.maxOfOrNull { it.startMs + it.durationMs }
                    ?: 900L
                ).coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
            listOf(
                EffectsComboAnim(
                    id = "anim_${UUID.randomUUID().toString().take(8)}",
                    type = title.ifBlank { spec.name.ifBlank { "Custom Anim" } },
                    phase = "custom",
                    startMs = start,
                    durationMs = spanDur,
                    intensity = 75f
                )
            )
        }
        // Apply full JSON to engine if it carries keyframes/effects/etc.
        if (spec.cameraKeyframes.isNotEmpty() || spec.visualEffects.isNotEmpty() || spec.overlayLayers.isNotEmpty() || spec.transitions.isNotEmpty()) {
            onApplyJsonEffects(rawJson)
        }
        onUpdateEdit { snap ->
            val plan = snap.ensurePlan()
            snap.copy(
                activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + createdClips),
                activeEffectsName = "Animation: $title"
            )
        }
        onSelectClipId(createdClips.lastOrNull()?.id)
        statusMsg = "Added '$title' to timeline"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Primary "+ Create Animation" button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Animations", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Playhead: ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)} | ${activeAnims.size} clips",
                    color = Color(0xFF8E8E96),
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showCreateJson) StudioCyan else StudioCyan.copy(alpha = 0.18f))
                        .border(1.dp, StudioCyan, RoundedCornerShape(10.dp))
                        .clickable {
                            if (showCreateJson) {
                                showCreateJson = false
                                editingPresetId = null
                            } else {
                                editingPresetId = null
                                customName = ""
                                showCreateJson = true
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (showCreateJson) "Close Creator" else "+ Create Animation",
                        color = if (showCreateJson) Color.Black else StudioCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF26262C))
                        .clickable(onClick = onDone)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Done", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg!!, color = StudioCyan, fontSize = 11.sp)
        }

        // JSON Animation Creator Drawer (with Apply & Save, Save, Apply Only)
        if (showCreateJson) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (editingPresetId != null) "Edit Saved Animation (JSON)" else "Create Custom Animation (JSON)",
                    color = StudioCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = { Text("Animation name (e.g. Whip Zoom Pop)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                OutlinedTextField(
                    value = customJson,
                    onValueChange = { customJson = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 200.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color(0xFFE5E5EC)
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                val title = customName.trim().ifBlank {
                                    (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Anim" }
                                }
                                editingPresetId?.let { onDeletePreset(it) }
                                onSavePreset("$ANIM_PRESET_PREFIX$title", customJson)
                                applyCustomAnimJsonToTimeline(title, customJson)
                                selectedTab = "My Creates"
                                showCreateJson = false
                                editingPresetId = null
                            }
                        },
                        modifier = Modifier.weight(1.15f),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
                    ) {
                        Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                val title = customName.trim().ifBlank {
                                    (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Anim" }
                                }
                                editingPresetId?.let { onDeletePreset(it) }
                                onSavePreset("$ANIM_PRESET_PREFIX$title", customJson)
                                selectedTab = "My Creates"
                                showCreateJson = false
                                editingPresetId = null
                                statusMsg = "Saved '$title' to My Creates"
                            }
                        },
                        modifier = Modifier.weight(0.85f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A4C), contentColor = StudioCyan)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val title = customName.trim().ifBlank { "Custom Anim" }
                            applyCustomAnimJsonToTimeline(title, customJson)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282830), contentColor = Color.White)
                    ) {
                        Text("Apply Only", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }

        // Category Tabs: My Creates FIRST, then Engine Built-in Categories
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("My Creates", "In", "Out", "Combo").forEach { tab ->
                CategoryPill(
                    label = if (tab == "My Creates") "My Creates (${myCreatedAnims.size})" else tab,
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab }
                )
            }
        }

        // Category Content
        when (selectedTab) {
            "My Creates" -> {
                if (myCreatedAnims.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF16161B))
                            .padding(14.dp)
                    ) {
                        Text(
                            "No saved custom animations yet. Tap '+ Create Animation' above to build & save JSON animations here.",
                            color = Color(0xFF9A9AA4),
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        myCreatedAnims.forEach { preset ->
                            val cleanTitle = preset.name.removePrefix(ANIM_PRESET_PREFIX)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1A1A20))
                                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cleanTitle,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    // Apply Icon
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(StudioCyan.copy(alpha = 0.16f))
                                            .border(1.dp, StudioCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                            .clickable {
                                                applyCustomAnimJsonToTimeline(cleanTitle, preset.jsonCode)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = StudioIcons.CheckMark,
                                            contentDescription = "Apply",
                                            tint = StudioCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    // Edit Icon
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF25252E))
                                            .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                            .clickable {
                                                editingPresetId = preset.id
                                                customName = cleanTitle
                                                customJson = preset.jsonCode
                                                showCreateJson = true
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = StudioIcons.EditPencil,
                                            contentDescription = "Edit",
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    // Delete Icon
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(StudioRose.copy(alpha = 0.14f))
                                            .border(1.dp, StudioRose.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                            .clickable {
                                                onDeletePreset(preset.id)
                                                statusMsg = "Deleted '$cleanTitle'"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = StudioIcons.Trash,
                                            contentDescription = "Delete",
                                            tint = StudioRose,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val options = when (selectedTab) {
                    "In" -> BUILT_IN_IN_ANIMS
                    "Out" -> BUILT_IN_OUT_ANIMS
                    else -> BUILT_IN_COMBO_ANIMS
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { opt ->
                        Column(
                            modifier = Modifier
                                .width(106.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1C1C22))
                                .border(1.dp, Color(0xFF2F2F38), RoundedCornerShape(10.dp))
                                .clickable { addComboAnim(opt) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(opt.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                "${opt.phase.uppercase()} · ${opt.defaultDurationMs}ms",
                                color = StudioCyan,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * Exact Animation/Text-style inline toolbar for Effects:
 * [X]  [Add] [Edit] [Split] [Duplicate] [Delete]  [Check]
 */
/**
 * Categorized Manual Effects Studio Sheet (matches Animation UI: Direct Edit, My Creates icon list, + Create Effect, Copy AI Prompt)
 */
@Composable
fun ManualEffectsShaderSheet(
    project: StudioProject,
    currentTimeMs: Long,
    savedPresets: List<SavedEffectsPreset> = emptyList(),
    onSavePreset: (String, String) -> Unit = { _, _ -> },
    onDeletePreset: (String) -> Unit = {},
    onApplyJsonEffects: (String) -> Unit = {},
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeFx = project.editState.activeEffectsPlan?.visualEffects.orEmpty()
    val myCreatedFx = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(EFFECT_PRESET_PREFIX) }
    }

    val categories = remember {
        linkedMapOf(
            "Motion & Blur" to listOf("shake", "rotational_shake", "motion_blur", "radial_blur", "blur_in", "blur_out", "defocus"),
            "Glitch & Flash" to listOf("glitch", "rgb_split", "crt_bars", "flash", "strobe", "invert_flash", "ghost_echo"),
            "Glow & Style" to listOf("bloom", "lens_flare", "vhs", "toon_shade", "ripple", "red_light_leak", "stretch_reveal"),
            "Particles" to listOf("embers", "dust", "rain", "snow", "halftone", "starfield")
        )
    }

    var selectedTab by remember { mutableStateOf("My Creates") }
    var showCreateJson by remember { mutableStateOf(false) }
    var editingPresetId by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var customJson by remember {
        mutableStateOf(
            """{
  "schema_version": 3,
  "mode": "merge",
  "name": "My Custom Effect",
  "visual_effects": [
    { "id": "fx_1", "type": "rgb_split", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 1200, "intensity": 60 }
  ]
}"""
        )
    }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val directClip = activeFx.find { it.id == selectedClipId } ?: activeFx.lastOrNull()

    // Direct Edit Mode: opened immediately when tapping Edit on toolbar or tapping a selected purple effect clip
    if (startInDirectEdit && directClip != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Edit: ${directClip.type.replace('_', ' ')}",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "VFX · Start ${String.format(Locale.US, "%.2fs", directClip.startMs / 1000f)}",
                        color = Color(0xFFC084FC),
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioCyan)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text("Done", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF17171D))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Duration (${directClip.durationMs} ms)", color = Color(0xFFD0D0DA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = directClip.durationMs.toFloat().coerceIn(200f, 6000f),
                    onValueChange = { v ->
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(
                                activeEffectsPlan = plan.copy(
                                    visualEffects = plan.visualEffects.map {
                                        if (it.id == directClip.id) it.copy(durationMs = v.toLong()) else it
                                    }
                                )
                            )
                        }
                    },
                    valueRange = 200f..6000f,
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )

                Text("Intensity (${directClip.intensity.toInt()}%)", color = Color(0xFFD0D0DA), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = directClip.intensity.coerceIn(10f, 100f),
                    onValueChange = { v ->
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(
                                activeEffectsPlan = plan.copy(
                                    visualEffects = plan.visualEffects.map {
                                        if (it.id == directClip.id) it.copy(intensity = v) else it
                                    }
                                )
                            )
                        }
                    },
                    valueRange = 10f..100f,
                    colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        return
    }

    fun applyCustomFxJsonToTimeline(title: String, rawJson: String) {
        val check = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        if (check is SanitizeResult.Failure) {
            statusMsg = check.reason
            return
        }
        val spec = (check as SanitizeResult.Success).spec
        val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
        val createdClips = if (spec.visualEffects.isNotEmpty()) {
            val baseStart = spec.visualEffects.minOf { it.startMs }
            spec.visualEffects.map { fx ->
                val rel = (fx.startMs - baseStart).coerceAtLeast(0L)
                val sMs = (start + rel).coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                val dMs = fx.durationMs.coerceIn(200L, (totalDurMs - sMs).coerceAtLeast(200L))
                fx.copy(
                    id = "vfx_${UUID.randomUUID().toString().take(8)}",
                    startMs = sMs,
                    durationMs = dMs
                )
            }
        } else {
            val spanDur = (
                spec.overlayLayers.maxOfOrNull { it.startMs + it.durationMs }
                    ?: spec.cameraKeyframes.maxOfOrNull { it.timeMs }
                    ?: 1200L
                ).coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
            listOf(
                EffectsVisualItem(
                    id = "vfx_${UUID.randomUUID().toString().take(8)}",
                    type = title.ifBlank { spec.name.ifBlank { "Custom FX" } },
                    startMs = start,
                    durationMs = spanDur,
                    intensity = 65f
                )
            )
        }
        if (spec.overlayLayers.isNotEmpty() || spec.cameraKeyframes.isNotEmpty() || spec.transitions.isNotEmpty()) {
            onApplyJsonEffects(rawJson)
        }
        onUpdateEdit { snap ->
            val plan = snap.ensurePlan()
            snap.copy(
                activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + createdClips),
                activeEffectsName = "Effect: $title"
            )
        }
        onSelectClipId(createdClips.lastOrNull()?.id)
        statusMsg = "Added '$title' to timeline"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Small Copy Prompt icon + "+ Create Effect" + Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Effects", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Playhead: ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)} | ${activeFx.size} clips",
                    color = Color(0xFF8E8E96),
                    fontSize = 11.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Small Copy AI Prompt button (sample-based, zero creative restriction)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF23232D))
                        .border(1.dp, StudioBorder, RoundedCornerShape(9.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(SAMU_EFFECT_SAMPLE_PROMPT))
                            statusMsg = "Copied AI Effect sample prompt!"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.Copy,
                        contentDescription = "Copy AI Effect Prompt",
                        tint = StudioCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showCreateJson) StudioCyan else StudioCyan.copy(alpha = 0.18f))
                        .border(1.dp, StudioCyan, RoundedCornerShape(10.dp))
                        .clickable {
                            if (showCreateJson) {
                                showCreateJson = false
                                editingPresetId = null
                            } else {
                                editingPresetId = null
                                customName = ""
                                showCreateJson = true
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (showCreateJson) "Close" else "+ Create",
                        color = if (showCreateJson) Color.Black else StudioCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF26262C))
                        .clickable(onClick = onDone)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("Done", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg!!, color = StudioCyan, fontSize = 11.sp)
        }

        // JSON Effect Creator Drawer (Apply & Save, Save, Apply Only)
        if (showCreateJson) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141418))
                    .border(1.dp, Color(0xFFC084FC).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (editingPresetId != null) "Edit Saved Effect (JSON)" else "Create Custom Effect (JSON)",
                    color = Color(0xFFC084FC),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = { Text("Effect name (e.g. Cyber Glow)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                OutlinedTextField(
                    value = customJson,
                    onValueChange = { customJson = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 200.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color(0xFFE5E5EC)
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioCyan,
                        unfocusedBorderColor = StudioBorder
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                val title = customName.trim().ifBlank {
                                    (check as SanitizeResult.Success).spec.name.ifBlank { "Custom FX" }
                                }
                                editingPresetId?.let { onDeletePreset(it) }
                                onSavePreset("$EFFECT_PRESET_PREFIX$title", customJson)
                                applyCustomFxJsonToTimeline(title, customJson)
                                selectedTab = "My Creates"
                                showCreateJson = false
                                editingPresetId = null
                            }
                        },
                        modifier = Modifier.weight(1.15f),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
                    ) {
                        Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                val title = customName.trim().ifBlank {
                                    (check as SanitizeResult.Success).spec.name.ifBlank { "Custom FX" }
                                }
                                editingPresetId?.let { onDeletePreset(it) }
                                onSavePreset("$EFFECT_PRESET_PREFIX$title", customJson)
                                selectedTab = "My Creates"
                                showCreateJson = false
                                editingPresetId = null
                                statusMsg = "Saved '$title' to My Creates"
                            }
                        },
                        modifier = Modifier.weight(0.85f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A4C), contentColor = StudioCyan)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val title = customName.trim().ifBlank { "Custom FX" }
                            applyCustomFxJsonToTimeline(title, customJson)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282830), contentColor = Color.White)
                    ) {
                        Text("Apply Only", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }

        // Category Tabs: My Creates FIRST, then Built-in Shader Categories
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CategoryPill(
                label = "My Creates (${myCreatedFx.size})",
                selected = selectedTab == "My Creates",
                onClick = { selectedTab = "My Creates" }
            )
            categories.keys.forEach { cat ->
                CategoryPill(cat, selectedTab == cat) { selectedTab = cat }
            }
        }

        if (selectedTab == "My Creates") {
            if (myCreatedFx.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF16161B))
                        .padding(14.dp)
                ) {
                    Text(
                        "No saved custom effects yet. Tap the Copy icon for an AI sample prompt or '+ Create' to add JSON effects.",
                        color = Color(0xFF9A9AA4),
                        fontSize = 12.sp
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    myCreatedFx.forEach { preset ->
                        val cleanTitle = preset.name.removePrefix(EFFECT_PRESET_PREFIX)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A1A20))
                                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = cleanTitle,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(StudioCyan.copy(alpha = 0.16f))
                                        .border(1.dp, StudioCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            applyCustomFxJsonToTimeline(cleanTitle, preset.jsonCode)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(StudioIcons.CheckMark, "Apply", tint = StudioCyan, modifier = Modifier.size(16.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF25252E))
                                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                        .clickable {
                                            editingPresetId = preset.id
                                            customName = cleanTitle
                                            customJson = preset.jsonCode
                                            showCreateJson = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(StudioIcons.EditPencil, "Edit", tint = Color.White, modifier = Modifier.size(15.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(StudioRose.copy(alpha = 0.14f))
                                        .border(1.dp, StudioRose.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                        .clickable {
                                            onDeletePreset(preset.id)
                                            statusMsg = "Deleted '$cleanTitle'"
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(StudioIcons.Trash, "Delete", tint = StudioRose, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories[selectedTab].orEmpty().forEach { fxType ->
                    Column(
                        modifier = Modifier
                            .width(106.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1D1D24))
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                                val item = EffectsVisualItem(
                                    id = "vfx_${UUID.randomUUID().toString().take(8)}",
                                    type = fxType,
                                    startMs = start,
                                    durationMs = 1200L.coerceAtMost((totalDurMs - start).coerceAtLeast(200L)),
                                    intensity = 55f
                                )
                                onUpdateEdit { snap ->
                                    val plan = snap.ensurePlan()
                                    snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + item))
                                }
                                onSelectClipId(item.id)
                                statusMsg = "Added ${fxType.replace('_', ' ')} at ${String.format(Locale.US, "%.2fs", start / 1000f)}"
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(fxType.replace('_', ' '), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("VFX · 1200ms", color = Color(0xFFC084FC), fontSize = 10.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * Categorized Manual Overlays Sheet (Blend Modes + Procedural Overlays)
 */
/**
 * Manual Parametric Mask Sheet (Circle, Rect, Split, Linear + Feather + Invert)
 */
/**
 * Manual AI Subject Cutout & Spotlight Panel
 */
/**
 * Manual Offline 48kHz SFX Synthesizer Sheet (Audio Tool)
 */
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
