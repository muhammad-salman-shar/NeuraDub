package com.neurasamu.build.neura_dub.ui.components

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import java.util.Locale
import java.util.UUID

private const val ANIM_TAG_PREFIX = "[ANIM] "

private data class AnimPresetOption(
    val id: String,
    val label: String,
    val type: String,
    val phase: String,
    val defaultDurationMs: Long,
    val defaultIntensity: Float
)

private fun EditSnapshot.ensureAnimPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 3, name = "Manual Studio Edit")

@Composable
private fun AnimTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) StudioCyan.copy(alpha = 0.20f) else Color(0xFF1B1B1F))
            .border(1.dp, if (selected) StudioCyan else Color(0xFF2D2D34), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) StudioCyan else Color(0xFFBDBDC4),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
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
    previewThumb: Bitmap? = null,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeAnims = project.editState.activeEffectsPlan?.comboAnimations.orEmpty()
    val myCreatedAnims = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(ANIM_TAG_PREFIX) }
    }

    val inAnims = remember {
        listOf(
            AnimPresetOption("in_zoom_burst", "Zoom Burst", "zoom_burst", "in", 500L, 65f),
            AnimPresetOption("in_slide_left", "Slide Left", "slide_left", "in", 450L, 60f),
            AnimPresetOption("in_slide_right", "Slide Right", "slide_right", "in", 450L, 60f),
            AnimPresetOption("in_shake_in", "Shake In", "shake_in", "in", 450L, 65f),
            AnimPresetOption("in_pop", "Pop In", "pop", "in", 380L, 60f),
            AnimPresetOption("in_spin", "Spin In", "spin", "in", 550L, 70f)
        )
    }
    val outAnims = remember {
        listOf(
            AnimPresetOption("out_slide_left", "Slide Left Out", "slide_left", "out", 450L, 60f),
            AnimPresetOption("out_slide_right", "Slide Right Out", "slide_right", "out", 450L, 60f),
            AnimPresetOption("out_pop", "Pop Out", "pop", "out", 380L, 55f),
            AnimPresetOption("out_zoom_burst", "Zoom Out", "zoom_burst", "out", 500L, 65f),
            AnimPresetOption("out_spin", "Spin Out", "spin", "out", 500L, 65f)
        )
    }
    val comboAnims = remember {
        listOf(
            AnimPresetOption("cb_swing", "Pendulum Swing", "swing", "combo", 800L, 60f),
            AnimPresetOption("cb_zoom_burst", "Zoom Punch", "zoom_burst", "combo", 550L, 70f),
            AnimPresetOption("cb_shake_in", "Impact Shake", "shake_in", "combo", 500L, 70f),
            AnimPresetOption("cb_spin", "360 Spin", "spin", "combo", 650L, 70f),
            AnimPresetOption("cb_slide", "Whip Slide", "slide", "combo", 500L, 65f),
            AnimPresetOption("cb_pop", "Bounce Pop", "pop", "combo", 450L, 65f)
        )
    }

    var selectedTab by remember { mutableStateOf("In") }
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
            Spacer(Modifier.height(10.dp))
        }
        return
    }

    fun addComboAnim(opt: AnimPresetOption) {
        try {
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
                val plan = snap.ensureAnimPlan()
                snap.copy(
                    activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + newItem),
                    activeEffectsName = "Animation: ${opt.label}"
                )
            }
            onSelectClipId(newItem.id)
            statusMsg = "Added ${opt.label} at ${String.format(Locale.US, "%.2fs", start / 1000f)}"
        } catch (e: Throwable) {
            statusMsg = "Could not add animation: ${e.message ?: "error"}"
        }
    }

    fun applyCustomAnimJsonToTimeline(title: String, rawJson: String) {
        try {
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
            if (spec.cameraKeyframes.isNotEmpty() || spec.visualEffects.isNotEmpty() || spec.overlayLayers.isNotEmpty() || spec.transitions.isNotEmpty()) {
                onApplyJsonEffects(rawJson)
            }
            onUpdateEdit { snap ->
                val plan = snap.ensureAnimPlan()
                snap.copy(
                    activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + createdClips),
                    activeEffectsName = "Animation: $title"
                )
            }
            onSelectClipId(createdClips.lastOrNull()?.id)
            statusMsg = "Added '$title' to timeline"
        } catch (e: Throwable) {
            statusMsg = "Invalid animation JSON: ${e.message ?: "error"}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 275.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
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
                        text = if (showCreateJson) "Close Creator" else "+ Create",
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
                        .height(140.dp),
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
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                val title = customName.trim().ifBlank {
                                    (check as SanitizeResult.Success).spec.name.ifBlank { "Custom Anim" }
                                }
                                editingPresetId?.let { onDeletePreset(it) }
                                onSavePreset("$ANIM_TAG_PREFIX$title", customJson)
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
                                onSavePreset("$ANIM_TAG_PREFIX$title", customJson)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("My Creates", "In", "Out", "Combo").forEach { tab ->
                AnimTabPill(
                    label = if (tab == "My Creates") "My Creates (${myCreatedAnims.size})" else tab,
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab }
                )
            }
        }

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
                            "No saved custom animations yet. Tap '+ Create' above to build & save JSON animations here.",
                            color = Color(0xFF9A9AA4),
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        myCreatedAnims.forEach { preset ->
                            val cleanTitle = preset.name.removePrefix(ANIM_TAG_PREFIX)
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
                                            .clickable { applyCustomAnimJsonToTimeline(cleanTitle, preset.jsonCode) },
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
            }
            else -> {
                val options = when (selectedTab) {
                    "In" -> inAnims
                    "Out" -> outAnims
                    else -> comboAnims
                }
                val activeSelClip = activeAnims.find { it.id == selectedClipId }
                // CapCut-style 4-column live user-video-frame preview grid (index 0 = None)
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
                                        onClick = {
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
                                        }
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
                                        onClick = { addComboAnim(opt) }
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
        }
        Spacer(Modifier.height(12.dp))
    }
}
