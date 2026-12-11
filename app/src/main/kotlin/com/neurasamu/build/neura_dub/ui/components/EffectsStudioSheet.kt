package com.neurasamu.build.neura_dub.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import java.util.Locale
import java.util.UUID

private const val FX_TAG_PREFIX = "[FX] "
private val FX_ACCENT = Color(0xFFC084FC)

private val FX_CATEGORIES: Map<String, List<String>> = linkedMapOf(
    "Glow & Style" to listOf("smooth_bloom", "bloom", "lens_flare", "vhs", "toon_shade", "ripple", "red_light_leak", "stretch_reveal"),
    "Motion & Blur" to listOf("shake", "rotational_shake", "motion_blur", "radial_blur", "blur_in", "blur_out", "defocus"),
    "Glitch & Flash" to listOf("glitch", "rgb_split", "crt_bars", "flash", "strobe", "invert_flash", "ghost_echo"),
    "Particles" to listOf("embers", "dust", "rain", "snow", "halftone", "starfield")
)

private val FX_OVERLAY_TYPES = listOf(
    "smoke", "film_burn", "anime_speedlines", "paper_tear",
    "flash_flare", "red_eye_flare", "light_leak_gold",
    "light_leak_crimson", "bokeh_orbs", "vignette_pulse", "gradient_wash"
)

private val FX_BLEND_MODES = listOf("screen", "add", "overlay", "normal", "multiply", "difference")

private const val EFFECT_AI_PROMPT = """You are creating a custom visual effect JSON for the SaMuDub Android Video Engine (schema_version 3).
Return ONLY valid JSON combining any visual_effects, camera_keyframes, or overlay_layers that best achieve the request.

Sample JSON:
{
  "schema_version": 3,
  "mode": "merge",
  "name": "Cyber Pulse",
  "visual_effects": [
    { "id": "fx_1", "type": "rgb_split", "start_ms": 0, "duration_ms": 1200, "intensity": 65 },
    { "id": "fx_2", "type": "bloom", "start_ms": 0, "duration_ms": 1200, "intensity": 55 }
  ]
}

Now create the effect I describe below:
[USER REQUEST HERE]"""

private fun EditSnapshot.ensureFxPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 3, name = "Manual Studio Edit")

private fun applyCustomFxJson(
    title: String,
    rawJson: String,
    currentTimeMs: Long,
    totalDurMs: Long,
    onApplyJsonEffects: (String) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit
): String {
    return try {
        val check = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        if (check is SanitizeResult.Failure) return check.reason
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
                spec.overlayLayers.maxOfOrNull { it.durationMs }
                    ?: spec.cameraKeyframes.maxOfOrNull { it.timeMs }
                    ?: 1200L
                ).coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
            listOf(
                EffectsVisualItem(
                    id = "vfx_${UUID.randomUUID().toString().take(8)}",
                    type = title.ifBlank { spec.name.ifBlank { "bloom" } },
                    startMs = start,
                    durationMs = spanDur,
                    intensity = 65f
                )
            )
        }
        if (spec.overlayLayers.isNotEmpty() || spec.cameraKeyframes.isNotEmpty() || spec.comboAnimations.isNotEmpty()) {
            onApplyJsonEffects(rawJson)
        }
        onUpdateEdit { snap ->
            val plan = snap.ensureFxPlan()
            snap.copy(
                activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + createdClips),
                activeEffectsName = "VFX: $title"
            )
        }
        onSelectClipId(createdClips.lastOrNull()?.id)
        "Added '$title' to timeline"
    } catch (e: Throwable) {
        "Invalid effect JSON: ${e.message ?: "error"}"
    }
}

@Composable
private fun FxTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FX_ACCENT.copy(alpha = 0.22f) else Color(0xFF1B1B1F))
            .border(1.dp, if (selected) FX_ACCENT else Color(0xFF2D2D34), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) FX_ACCENT else Color(0xFFBDBDC4),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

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
    previewThumb: Bitmap? = null,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeFx = project.editState.activeEffectsPlan?.visualEffects.orEmpty()
    val activeOverlays = project.editState.activeEffectsPlan?.overlayLayers.orEmpty()
    val myCreatedFx = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(FX_TAG_PREFIX) }
    }

    val directClip = activeFx.find { it.id == selectedClipId } ?: activeFx.lastOrNull()
    if (startInDirectEdit && directClip != null) {
        FxDirectEditPanel(
            directClip = directClip,
            onUpdateEdit = onUpdateEdit,
            onDone = onDone
        )
        return
    }

    var selectedBlend by remember { mutableStateOf("screen") }
    var overlayOpacity by remember { mutableFloatStateOf(0.75f) }
    var selectedTab by remember { mutableStateOf("Glow & Style") }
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 275.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FxHeaderRow(
            currentTimeMs = currentTimeMs,
            activeCount = activeFx.size,
            showCreateJson = showCreateJson,
            onToggleCreate = {
                if (showCreateJson) {
                    showCreateJson = false
                    editingPresetId = null
                } else {
                    editingPresetId = null
                    customName = ""
                    showCreateJson = true
                }
            },
            onDone = onDone
        )

        val msg = statusMsg
        if (!msg.isNullOrBlank()) {
            Text(msg, color = StudioCyan, fontSize = 11.sp)
        }

        if (showCreateJson) {
            FxJsonCreatorCard(
                isEditing = editingPresetId != null,
                customName = customName,
                customJson = customJson,
                onNameChange = { customName = it },
                onJsonChange = { customJson = it },
                onCopyPrompt = {
                    statusMsg = try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("SaMuDub Effect Prompt", EFFECT_AI_PROMPT))
                        "AI Prompt copied!"
                    } catch (_: Throwable) {
                        "Could not copy prompt"
                    }
                },
                onApplyAndSave = {
                    val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                    if (check is SanitizeResult.Failure) {
                        statusMsg = check.reason
                    } else {
                        val title = customName.trim().ifBlank {
                            (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Effect" }
                        }
                        editingPresetId?.let { onDeletePreset(it) }
                        onSavePreset("$FX_TAG_PREFIX$title", customJson)
                        statusMsg = applyCustomFxJson(
                            title, customJson, currentTimeMs, totalDurMs,
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId
                        )
                        selectedTab = "My Creates"
                        showCreateJson = false
                        editingPresetId = null
                    }
                },
                onSaveOnly = {
                    val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                    if (check is SanitizeResult.Failure) {
                        statusMsg = check.reason
                    } else {
                        val title = customName.trim().ifBlank {
                            (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Effect" }
                        }
                        editingPresetId?.let { onDeletePreset(it) }
                        onSavePreset("$FX_TAG_PREFIX$title", customJson)
                        selectedTab = "My Creates"
                        showCreateJson = false
                        editingPresetId = null
                        statusMsg = "Saved '$title' to My Creates"
                    }
                },
                onApplyOnly = {
                    val title = customName.trim().ifBlank { "Custom Effect" }
                    statusMsg = applyCustomFxJson(
                        title, customJson, currentTimeMs, totalDurMs,
                        onApplyJsonEffects, onUpdateEdit, onSelectClipId
                    )
                }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FxTabPill("My Creates (${myCreatedFx.size})", selectedTab == "My Creates") { selectedTab = "My Creates" }
            FX_CATEGORIES.keys.forEach { cat ->
                FxTabPill(cat, selectedTab == cat) { selectedTab = cat }
            }
            FxTabPill("Overlays (${activeOverlays.size})", selectedTab == "Overlays") { selectedTab = "Overlays" }
        }

        when (selectedTab) {
            "My Creates" -> FxMyCreatesList(
                presets = myCreatedFx,
                onApply = { cleanTitle, json ->
                    statusMsg = applyCustomFxJson(
                        cleanTitle, json, currentTimeMs, totalDurMs,
                        onApplyJsonEffects, onUpdateEdit, onSelectClipId
                    )
                },
                onEdit = { preset, cleanTitle ->
                    editingPresetId = preset.id
                    customName = cleanTitle
                    customJson = preset.jsonCode
                    showCreateJson = true
                },
                onDelete = { preset, cleanTitle ->
                    onDeletePreset(preset.id)
                    statusMsg = "Deleted '$cleanTitle'"
                }
            )
            "Overlays" -> FxOverlaysPanel(
                selectedBlend = selectedBlend,
                overlayOpacity = overlayOpacity,
                activeOverlays = activeOverlays,
                currentTimeMs = currentTimeMs,
                totalDurMs = totalDurMs,
                onSelectBlend = { selectedBlend = it },
                onOpacityChange = { overlayOpacity = it },
                onUpdateEdit = onUpdateEdit,
                onStatus = { statusMsg = it }
            )
            else -> FxPresetPreviewGrid(
                fxList = FX_CATEGORIES[selectedTab].orEmpty(),
                activeFx = activeFx,
                selectedClipId = selectedClipId,
                previewThumb = previewThumb,
                currentTimeMs = currentTimeMs,
                totalDurMs = totalDurMs,
                onUpdateEdit = onUpdateEdit,
                onSelectClipId = onSelectClipId,
                onStatus = { statusMsg = it }
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FxDirectEditPanel(
    directClip: EffectsVisualItem,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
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
                    text = "Edit VFX: ${directClip.type.replace('_', ' ')}",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Start ${String.format(Locale.US, "%.2fs", directClip.startMs / 1000f)} · ${directClip.durationMs}ms",
                    color = FX_ACCENT,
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
                        val plan = snap.ensureFxPlan()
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
                        val plan = snap.ensureFxPlan()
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
}

@Composable
private fun FxHeaderRow(
    currentTimeMs: Long,
    activeCount: Int,
    showCreateJson: Boolean,
    onToggleCreate: () -> Unit,
    onDone: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Effects Studio", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Playhead: ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)} | $activeCount clips",
                color = Color(0xFF8E8E96),
                fontSize = 11.sp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (showCreateJson) FX_ACCENT else FX_ACCENT.copy(alpha = 0.18f))
                    .border(1.dp, FX_ACCENT, RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleCreate)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (showCreateJson) "Close Creator" else "+ Create",
                    color = if (showCreateJson) Color.Black else FX_ACCENT,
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
}

@Composable
private fun FxJsonCreatorCard(
    isEditing: Boolean,
    customName: String,
    customJson: String,
    onNameChange: (String) -> Unit,
    onJsonChange: (String) -> Unit,
    onCopyPrompt: () -> Unit,
    onApplyAndSave: () -> Unit,
    onSaveOnly: () -> Unit,
    onApplyOnly: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141418))
            .border(1.dp, FX_ACCENT.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isEditing) "Edit Saved Effect (JSON)" else "Create Custom Effect (JSON)",
                color = FX_ACCENT,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF22222C))
                    .border(1.dp, StudioCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopyPrompt)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("Copy AI Prompt", color = StudioCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        OutlinedTextField(
            value = customName,
            onValueChange = onNameChange,
            placeholder = { Text("Effect name (e.g. Cyber Glow)", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = FX_ACCENT,
                unfocusedBorderColor = StudioBorder
            )
        )
        OutlinedTextField(
            value = customJson,
            onValueChange = onJsonChange,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = Color(0xFFE5E5EC)
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FX_ACCENT,
                unfocusedBorderColor = StudioBorder
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onApplyAndSave,
                modifier = Modifier.weight(1.15f),
                colors = ButtonDefaults.buttonColors(containerColor = FX_ACCENT, contentColor = Color.Black)
            ) {
                Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onSaveOnly,
                modifier = Modifier.weight(0.85f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B223C), contentColor = FX_ACCENT)
            ) {
                Text("Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onApplyOnly,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282830), contentColor = Color.White)
            ) {
                Text("Apply Only", fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun FxMyCreatesList(
    presets: List<SavedEffectsPreset>,
    onApply: (String, String) -> Unit,
    onEdit: (SavedEffectsPreset, String) -> Unit,
    onDelete: (SavedEffectsPreset, String) -> Unit
) {
    if (presets.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF16161B))
                .padding(14.dp)
        ) {
            Text(
                "No saved custom effects yet. Tap '+ Create' above to build & save JSON effects here.",
                color = Color(0xFF9A9AA4),
                fontSize = 12.sp
            )
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        presets.forEach { preset ->
            val cleanTitle = preset.name.removePrefix(FX_TAG_PREFIX)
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
                            .clickable { onApply(cleanTitle, preset.jsonCode) },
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
                            .clickable { onEdit(preset, cleanTitle) },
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
                            .clickable { onDelete(preset, cleanTitle) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(StudioIcons.Trash, "Delete", tint = StudioRose, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FxOverlaysPanel(
    selectedBlend: String,
    overlayOpacity: Float,
    activeOverlays: List<EffectsOverlayLayer>,
    currentTimeMs: Long,
    totalDurMs: Long,
    onSelectBlend: (String) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onStatus: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FX_BLEND_MODES.forEach { bm ->
                FxTabPill(bm.uppercase(), selectedBlend == bm) { onSelectBlend(bm) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FX_OVERLAY_TYPES.forEach { ovType ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1C1C22))
                        .border(1.dp, Color(0xFF2F2F38), RoundedCornerShape(10.dp))
                        .clickable {
                            val start = currentTimeMs.coerceIn(0L, (totalDurMs - 200L).coerceAtLeast(0L))
                            val layer = EffectsOverlayLayer(
                                id = "ov_${UUID.randomUUID().toString().take(8)}",
                                type = ovType,
                                blendMode = selectedBlend,
                                startMs = start,
                                durationMs = 2000L.coerceAtMost((totalDurMs - start).coerceAtLeast(200L)),
                                opacity = overlayOpacity
                            )
                            onUpdateEdit { snap ->
                                val plan = snap.ensureFxPlan()
                                snap.copy(activeEffectsPlan = plan.copy(overlayLayers = plan.overlayLayers + layer))
                            }
                            onStatus("Added overlay ${ovType.replace('_', ' ')} (${selectedBlend.uppercase()})")
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(ovType.replace('_', ' '), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("Overlay Opacity: ${(overlayOpacity * 100).toInt()}%", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(
            value = overlayOpacity.coerceIn(0.1f, 1f),
            onValueChange = onOpacityChange,
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        if (activeOverlays.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activeOverlays.forEach { ov ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF222228))
                            .border(1.dp, StudioRose.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable {
                                onUpdateEdit { snap ->
                                    val plan = snap.ensureFxPlan()
                                    snap.copy(activeEffectsPlan = plan.copy(overlayLayers = plan.overlayLayers.filterNot { it.id == ov.id }))
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("${ov.type.replace('_', ' ')} ×", color = StudioRose, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FxPresetPreviewGrid(
    fxList: List<String>,
    activeFx: List<EffectsVisualItem>,
    selectedClipId: String?,
    previewThumb: Bitmap?,
    currentTimeMs: Long,
    totalDurMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit,
    onStatus: (String) -> Unit
) {
    val activeSelFx = activeFx.find { it.id == selectedClipId }
    val cells: List<String?> = listOf(null) + fxList
    val rows = cells.chunked(4)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { fxType ->
                    if (fxType == null) {
                        NonePreviewTile(
                            selected = activeSelFx == null,
                            accent = FX_ACCENT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val delId = selectedClipId ?: activeFx.lastOrNull()?.id
                                if (delId != null) {
                                    onUpdateEdit { snap ->
                                        val plan = snap.ensureFxPlan()
                                        snap.copy(
                                            activeEffectsPlan = plan.copy(
                                                visualEffects = plan.visualEffects.filterNot { it.id == delId }
                                            )
                                        )
                                    }
                                    onSelectClipId(null)
                                    onStatus("Cleared effect")
                                }
                            }
                        )
                    } else {
                        val isSmoothBloom = fxType == "smooth_bloom"
                        val displayLabel = if (isSmoothBloom) {
                            "Smooth Bloom"
                        } else {
                            fxType.replace('_', ' ')
                                .split(' ')
                                .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                        }
                        val matchType = if (isSmoothBloom) "bloom" else fxType
                        val isSel = activeSelFx?.type == matchType
                        LiveVfxPreviewTile(
                            label = displayLabel,
                            fxType = fxType,
                            thumbBitmap = previewThumb,
                            selected = isSel,
                            accent = FX_ACCENT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                try {
                                    val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                                    val item = EffectsVisualItem(
                                        id = "vfx_${UUID.randomUUID().toString().take(8)}",
                                        type = matchType,
                                        startMs = start,
                                        durationMs = (if (isSmoothBloom) 1600L else 1200L).coerceAtMost((totalDurMs - start).coerceAtLeast(200L)),
                                        intensity = if (isSmoothBloom) 48f else 65f
                                    )
                                    onUpdateEdit { snap ->
                                        val plan = snap.ensureFxPlan()
                                        snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + item))
                                    }
                                    onSelectClipId(item.id)
                                    onStatus("Applied $displayLabel")
                                } catch (e: Throwable) {
                                    onStatus("Could not add effect: ${e.message ?: "error"}")
                                }
                            }
                        )
                    }
                }
                repeat(4 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
