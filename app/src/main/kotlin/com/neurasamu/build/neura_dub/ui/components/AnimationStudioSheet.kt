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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.CompoundAnimSubStep
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import java.util.Locale
import java.util.UUID

private const val ANIM_TAG_PREFIX = "[ANIM] "

private const val ANIM_AI_PROMPT = """You are creating a custom motion animation JSON for the SaMuDub Android Video Engine (schema_version 4).
CRITICAL 120FPS CAPCUT / ALIGHT MOTION QUALITY RULE:
- NEVER generate basic, stiff, linear, or low-quality JSON! Every animation, zoom, transition, effect, body FX, and slow-motion curve MUST be crafted for ultra-fluid 120fps Alight Motion / CapCut Pro quality.
- Always use sculpted `cubic_bezier` velocity graphs (e.g. `[0.12, 0.96, 0.18, 1.0]` whip-ease, anticipation + overshoot + settle), enable `"auto_motion_blur": true` + `"shutter_angle": 180` + `"motion_tile": true` + `"motion_tile_mirror": true` for fast motion, and ALWAYS set `"smooth_slow_mo": true` for slow-motion/velocity edits.
Return ONLY valid JSON combining combo_animations (zoom_burst, pop, slide_left, slide_right, swing, shake_in, spin) so they pack into ONE single movable animation clip.

Sample JSON:
{
  "schema_version": 4,
  "mode": "merge",
  "name": "Whip Zoom Slam",
  "combo_animations": [
    { "id": "a1", "type": "zoom_burst", "phase": "combo", "start_ms": 0, "duration_ms": 550, "intensity": 80 },
    { "id": "a2", "type": "shake_in", "phase": "combo", "start_ms": 120, "duration_ms": 430, "intensity": 65 }
  ]
}

Now create the animation I describe below:
[USER REQUEST HERE]"""

private data class AnimPresetOption(
    val id: String,
    val label: String,
    val type: String,
    val phase: String,
    val defaultDurationMs: Long,
    val defaultIntensity: Float
)

private val IN_ANIM_PRESETS = listOf(
    AnimPresetOption("in_zoom_burst", "Zoom Burst", "zoom_burst", "in", 500L, 65f),
    AnimPresetOption("in_slide_left", "Slide Left", "slide_left", "in", 450L, 60f),
    AnimPresetOption("in_slide_right", "Slide Right", "slide_right", "in", 450L, 60f),
    AnimPresetOption("in_shake_in", "Shake In", "shake_in", "in", 450L, 65f),
    AnimPresetOption("in_pop", "Pop In", "pop", "in", 380L, 60f),
    AnimPresetOption("in_spin", "Spin In", "spin", "in", 550L, 70f)
)

private val OUT_ANIM_PRESETS = listOf(
    AnimPresetOption("out_slide_left", "Slide Left Out", "slide_left", "out", 450L, 60f),
    AnimPresetOption("out_slide_right", "Slide Right Out", "slide_right", "out", 450L, 60f),
    AnimPresetOption("out_pop", "Pop Out", "pop", "out", 380L, 55f),
    AnimPresetOption("out_zoom_burst", "Zoom Out", "zoom_burst", "out", 500L, 65f),
    AnimPresetOption("out_spin", "Spin Out", "spin", "out", 500L, 65f)
)

private val COMBO_ANIM_PRESETS = listOf(
    AnimPresetOption("cb_swing", "Pendulum Swing", "swing", "combo", 800L, 60f),
    AnimPresetOption("cb_zoom_burst", "Zoom Punch", "zoom_burst", "combo", 550L, 70f),
    AnimPresetOption("cb_shake_in", "Impact Shake", "shake_in", "combo", 500L, 70f),
    AnimPresetOption("cb_spin", "360 Spin", "spin", "combo", 650L, 70f),
    AnimPresetOption("cb_slide", "Whip Slide", "slide", "combo", 500L, 65f),
    AnimPresetOption("cb_pop", "Bounce Pop", "pop", "combo", 450L, 65f)
)

private fun EditSnapshot.ensureAnimPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Manual Studio Edit")

private fun applyBuiltInComboAnim(
    opt: AnimPresetOption,
    currentTimeMs: Long,
    totalDurMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit
): String {
    return try {
        val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
        val dur = opt.defaultDurationMs.coerceAtMost((totalDurMs - start).coerceAtLeast(150L))
        val newItem = EffectsComboAnim(
            id = "anim_${UUID.randomUUID().toString().take(8)}",
            type = opt.type,
            phase = opt.phase,
            startMs = start,
            durationMs = dur,
            intensity = opt.defaultIntensity,
            displayName = opt.label
        )
        onUpdateEdit { snap ->
            val plan = snap.ensureAnimPlan()
            val spans = plan.comboAnimations.map {
                StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex)
            }
            val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, newItem.startMs, newItem.durationMs) ?: 0
            snap.copy(
                activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + newItem.copy(laneIndex = freeLane)),
                activeEffectsName = "Animation: ${opt.label}"
            )
        }
        onSelectClipId(newItem.id)
        "Added ${opt.label} at ${String.format(Locale.US, "%.2fs", start / 1000f)}"
    } catch (e: Throwable) {
        "Could not add animation: ${e.message ?: "error"}"
    }
}

private fun applyCustomAnimJson(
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
        val resolvedTitle = title.ifBlank { spec.name.ifBlank { "Custom Anim" } }

        // Pack multi-step custom animation JSON into ONE single movable clip!
        val singleClip = if (spec.comboAnimations.size > 1) {
            val baseStart = spec.comboAnimations.minOf { it.startMs }
            val totalSpan = spec.comboAnimations.maxOf { (it.startMs - baseStart) + it.durationMs }
                .coerceIn(250L, (totalDurMs - start).coerceAtLeast(250L))
            val steps = spec.comboAnimations.map { ca ->
                CompoundAnimSubStep(
                    type = ca.type,
                    phase = ca.phase,
                    intensity = ca.intensity,
                    offsetMs = (ca.startMs - baseStart).coerceAtLeast(0L),
                    durationMs = ca.durationMs
                )
            }
            EffectsComboAnim(
                id = "anim_${UUID.randomUUID().toString().take(8)}",
                type = spec.comboAnimations.first().type,
                phase = "combo",
                startMs = start,
                durationMs = totalSpan,
                intensity = 75f,
                displayName = resolvedTitle,
                compoundSteps = steps
            )
        } else if (spec.comboAnimations.size == 1) {
            val ca = spec.comboAnimations.first()
            val dMs = ca.durationMs.coerceIn(150L, (totalDurMs - start).coerceAtLeast(150L))
            ca.copy(
                id = "anim_${UUID.randomUUID().toString().take(8)}",
                startMs = start,
                durationMs = dMs,
                displayName = resolvedTitle
            )
        } else {
            val spanDur = (
                spec.cameraKeyframes.maxOfOrNull { it.timeMs }
                    ?: spec.visualEffects.maxOfOrNull { it.startMs + it.durationMs }
                    ?: 900L
                ).coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
            EffectsComboAnim(
                id = "anim_${UUID.randomUUID().toString().take(8)}",
                type = "zoom_burst",
                phase = "custom",
                startMs = start,
                durationMs = spanDur,
                intensity = 75f,
                displayName = resolvedTitle
            )
        }
        if (spec.cameraKeyframes.isNotEmpty() || spec.visualEffects.isNotEmpty() || spec.overlayLayers.isNotEmpty() || spec.transitions.isNotEmpty()) {
            onApplyJsonEffects(rawJson)
        }
        onUpdateEdit { snap ->
            val plan = snap.ensureAnimPlan()
            val spans = plan.comboAnimations.map {
                StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex)
            }
            val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, singleClip.startMs, singleClip.durationMs) ?: 0
            snap.copy(
                activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + singleClip.copy(laneIndex = freeLane)),
                activeEffectsName = "Animation: $resolvedTitle"
            )
        }
        onSelectClipId(singleClip.id)
        "Added '$resolvedTitle' as single clip"
    } catch (e: Throwable) {
        "Invalid animation JSON: ${e.message ?: "error"}"
    }
}

@Composable
private fun AnimTabPill(
    label: String,
    selected: Boolean,
    accent: Color = StudioCyan,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF1B1B1F))
            .border(1.dp, if (selected) accent else Color(0xFF2D2D34), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFBDBDC4),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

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
    onCancel: () -> Unit = onDone,
    previewThumb: Bitmap? = null,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeAnims = project.editState.activeEffectsPlan?.comboAnimations.orEmpty()
    val myCreatedAnims = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(ANIM_TAG_PREFIX) }
    }

    // Snapshot before opening sheet so left × cancels & reverts cleanly
    val initialSnapshot = remember { project.editState }
    fun revertAndClose() {
        onUpdateEdit { initialSnapshot }
        onCancel()
    }

    val directClip = activeAnims.find { it.id == selectedClipId } ?: activeAnims.lastOrNull()
    if (startInDirectEdit && directClip != null) {
        AnimDirectEditPanel(
            directClip = directClip,
            onUpdateEdit = onUpdateEdit,
            onCancel = { revertAndClose() },
            onConfirm = onDone
        )
        return
    }

    var selectedTab by remember { mutableStateOf("In") }
    var editingPresetId by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var customJson by remember {
        mutableStateOf(
            """{
  "schema_version": 4,
  "mode": "merge",
  "name": "My Custom Anim",
  "combo_animations": [
    { "id": "custom_1", "type": "zoom_burst", "phase": "combo", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 600, "intensity": 72 }
  ]
}"""
        )
    }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 290.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Persistent CapCut-style Top Bar: Left × (Cancel/Revert) · Title · Right ✓ (Confirm)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF25252E))
                    .clickable { revertAndClose() },
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Animations", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Playhead ${String.format(Locale.US, "%.2fs", currentTimeMs / 1000f)} · ${activeAnims.size} clips",
                    color = Color(0xFF8E8E96),
                    fontSize = 10.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Apply", tint = StudioBg, modifier = Modifier.size(16.dp))
            }
        }

        val msg = statusMsg
        if (!msg.isNullOrBlank()) {
            Text(msg, color = StudioCyan, fontSize = 11.sp)
        }

        // Tabs: In · Out · Combo · ✦ Create · My Creates (Create directly after Combo!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("In", "Out", "Combo").forEach { tab ->
                AnimTabPill(
                    label = tab,
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab }
                )
            }
            AnimTabPill(
                label = "✦ Create",
                selected = selectedTab == "Create",
                accent = Color(0xFFFFD54F),
                onClick = {
                    editingPresetId = null
                    selectedTab = "Create"
                }
            )
            AnimTabPill(
                label = "My Creates (${myCreatedAnims.size})",
                selected = selectedTab == "My Creates",
                onClick = { selectedTab = "My Creates" }
            )
        }

        when (selectedTab) {
            "Create" -> {
                AnimJsonCreatorCard(
                    isEditing = editingPresetId != null,
                    customName = customName,
                    customJson = customJson,
                    onNameChange = { customName = it },
                    onJsonChange = { customJson = it },
                    onCopyPrompt = {
                        statusMsg = try {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("SaMuDub Anim Prompt", ANIM_AI_PROMPT))
                            "Animation AI Prompt copied!"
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
                                (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Anim" }
                            }
                            editingPresetId?.let { onDeletePreset(it) }
                            onSavePreset("$ANIM_TAG_PREFIX$title", customJson)
                            statusMsg = applyCustomAnimJson(
                                title, customJson, currentTimeMs, totalDurMs,
                                onApplyJsonEffects, onUpdateEdit, onSelectClipId
                            )
                            selectedTab = "My Creates"
                            editingPresetId = null
                        }
                    },
                    onSaveOnly = {
                        val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                        if (check is SanitizeResult.Failure) {
                            statusMsg = check.reason
                        } else {
                            val title = customName.trim().ifBlank {
                                (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Anim" }
                            }
                            editingPresetId?.let { onDeletePreset(it) }
                            onSavePreset("$ANIM_TAG_PREFIX$title", customJson)
                            selectedTab = "My Creates"
                            editingPresetId = null
                            statusMsg = "Saved '$title' to My Creates"
                        }
                    },
                    onApplyOnly = {
                        val title = customName.trim().ifBlank { "Custom Anim" }
                        statusMsg = applyCustomAnimJson(
                            title, customJson, currentTimeMs, totalDurMs,
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId
                        )
                    }
                )
            }
            "My Creates" -> {
                AnimMyCreatesGrid(
                    presets = myCreatedAnims,
                    previewThumb = previewThumb,
                    onApply = { cleanTitle, json ->
                        statusMsg = applyCustomAnimJson(
                            cleanTitle, json, currentTimeMs, totalDurMs,
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId
                        )
                    },
                    onEdit = { preset, cleanTitle ->
                        editingPresetId = preset.id
                        customName = cleanTitle
                        customJson = preset.jsonCode
                        selectedTab = "Create"
                    },
                    onDelete = { preset, cleanTitle ->
                        onDeletePreset(preset.id)
                        statusMsg = "Deleted '$cleanTitle'"
                    }
                )
            }
            else -> {
                val options = when (selectedTab) {
                    "In" -> IN_ANIM_PRESETS
                    "Out" -> OUT_ANIM_PRESETS
                    else -> COMBO_ANIM_PRESETS
                }
                AnimPresetPreviewGrid(
                    options = options,
                    activeAnims = activeAnims,
                    selectedClipId = selectedClipId,
                    previewThumb = previewThumb,
                    onClearSelected = {
                        val delId = selectedClipId ?: activeAnims.lastOrNull()?.id
                        if (delId != null) {
                            onUpdateEdit { snap ->
                                val plan = snap.ensureAnimPlan()
                                snap.copy(
                                    activeEffectsPlan = plan.copy(
                                        comboAnimations = plan.comboAnimations.filterNot { it.id == delId }
                                    )
                                )
                            }
                            onSelectClipId(null)
                            statusMsg = "Cleared animation"
                        }
                    },
                    onSelectOption = { opt ->
                        statusMsg = applyBuiltInComboAnim(
                            opt, currentTimeMs, totalDurMs, onUpdateEdit, onSelectClipId
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AnimDirectEditPanel(
    directClip: EffectsComboAnim,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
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
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF25252E))
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = directClip.displayName.ifBlank { directClip.type.replace('_', ' ') },
                    color = Color.White,
                    fontSize = 14.sp,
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
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Confirm", tint = StudioBg, modifier = Modifier.size(16.dp))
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
                        val plan = snap.ensureAnimPlan()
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
                        val plan = snap.ensureAnimPlan()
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
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AnimJsonCreatorCard(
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
            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isEditing) "Edit Saved Animation (JSON)" else "Create Custom Animation (JSON)",
                color = StudioCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF22222C))
                    .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onCopyPrompt)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("Copy AI Prompt", color = Color(0xFFFFD54F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        OutlinedTextField(
            value = customName,
            onValueChange = onNameChange,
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
            onValueChange = onJsonChange,
            modifier = Modifier
                .fillMaxWidth()
                .height(125.dp),
            textStyle = TextStyle(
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
                onClick = onApplyAndSave,
                modifier = Modifier.weight(1.15f),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
            ) {
                Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onSaveOnly,
                modifier = Modifier.weight(0.85f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A4C), contentColor = StudioCyan)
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
private fun AnimMyCreatesGrid(
    presets: List<SavedEffectsPreset>,
    previewThumb: Bitmap?,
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
                "No saved custom animations yet. Tap '✦ Create' next to Combo to build & save JSON animations.",
                color = Color(0xFF9A9AA4),
                fontSize = 12.sp
            )
        }
        return
    }
    val rows = presets.chunked(4)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { preset ->
                    val cleanTitle = preset.name.removePrefix(ANIM_TAG_PREFIX)
                    LiveCustomPresetSquareTile(
                        title = cleanTitle,
                        jsonCode = preset.jsonCode,
                        thumbBitmap = previewThumb,
                        accent = StudioCyan,
                        modifier = Modifier.weight(1f),
                        onApply = { onApply(cleanTitle, preset.jsonCode) },
                        onEdit = { onEdit(preset, cleanTitle) },
                        onDelete = { onDelete(preset, cleanTitle) }
                    )
                }
                repeat(4 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AnimPresetPreviewGrid(
    options: List<AnimPresetOption>,
    activeAnims: List<EffectsComboAnim>,
    selectedClipId: String?,
    previewThumb: Bitmap?,
    onClearSelected: () -> Unit,
    onSelectOption: (AnimPresetOption) -> Unit
) {
    val activeSelClip = activeAnims.find { it.id == selectedClipId }
    val cells: List<AnimPresetOption?> = listOf(null) + options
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
                rowItems.forEach { opt ->
                    if (opt == null) {
                        NonePreviewTile(
                            selected = activeSelClip == null,
                            accent = StudioCyan,
                            modifier = Modifier.weight(1f),
                            onClick = onClearSelected
                        )
                    } else {
                        val isSel = activeSelClip?.type == opt.type && activeSelClip.phase == opt.phase
                        LiveAnimationPreviewTile(
                            label = opt.label,
                            animType = opt.type,
                            phase = opt.phase,
                            thumbBitmap = previewThumb,
                            selected = isSel,
                            accent = StudioCyan,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectOption(opt) }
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
