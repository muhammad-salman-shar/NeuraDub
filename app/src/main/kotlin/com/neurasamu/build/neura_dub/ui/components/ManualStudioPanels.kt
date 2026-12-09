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
import com.neurasamu.build.neura_dub.ui.theme.StudioIcons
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
import androidx.compose.ui.platform.LocalContext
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
fun AnimationActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddAnimation: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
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
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimActionTile("Add", StudioIcons.SparklesMagic, Color(0xFF5FA8FF), enabled = true, onClick = onAddAnimation)
                AnimActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                AnimActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                AnimActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                AnimActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AnimActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else Color(0xFF4F4F4F),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (enabled) Color(0xFFE5E5E5) else Color(0xFF4F4F4F),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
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
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeAnims = project.editState.activeEffectsPlan?.comboAnimations.orEmpty()
    val myCreatedAnims = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(ANIM_PRESET_PREFIX) }
    }

    var selectedTab by remember { mutableStateOf("My Creates") }
    var showCreateJson by remember { mutableStateOf(false) }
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

    var selectedAnimId by remember(activeAnims.size) {
        mutableStateOf(activeAnims.lastOrNull()?.id)
    }
    var clipboardAnim by remember { mutableStateOf<EffectsComboAnim?>(null) }
    var isEditingSelected by remember { mutableStateOf(false) }

    val selectedAnim = activeAnims.find { it.id == selectedAnimId }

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
        selectedAnimId = newItem.id
        statusMsg = "Added ${opt.label} at ${String.format(Locale.US, "%.2fs", start / 1000f)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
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
                        .clickable { showCreateJson = !showCreateJson }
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

        // JSON Animation Creator Drawer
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
                Text("Create Custom Animation (JSON)", color = StudioCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                onSavePreset("$ANIM_PRESET_PREFIX$title", customJson)
                                onApplyJsonEffects(customJson)
                                selectedTab = "My Creates"
                                showCreateJson = false
                                statusMsg = "Saved & Applied '$title' to My Creates"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
                    ) {
                        Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val check = MakeEffectsSanitizer.parseAndSanitize(customJson)
                            if (check is SanitizeResult.Failure) {
                                statusMsg = check.reason
                            } else {
                                onApplyJsonEffects(customJson)
                                statusMsg = "Applied JSON Animation"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282830), contentColor = Color.White)
                    ) {
                        Text("Apply Only", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }

        // Category Columns / Tabs: My Creates FIRST, then Engine Built-in Categories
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

        // Category Items Grid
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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        myCreatedAnims.forEach { preset ->
                            val cleanTitle = preset.name.removePrefix(ANIM_PRESET_PREFIX)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1A1A20))
                                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ClipActionPill("Apply", accent = StudioCyan) {
                                        onApplyJsonEffects(preset.jsonCode)
                                        statusMsg = "Applied '$cleanTitle'"
                                    }
                                    ClipActionPill("Delete", accent = StudioRose) {
                                        onDeletePreset(preset.id)
                                        statusMsg = "Deleted '$cleanTitle'"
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

        // Active Animation Clips Track (Copy, Paste, Duplicate, Split, Edit, Delete)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF141418))
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Timeline Animation Clips (${activeAnims.size})",
                color = Color(0xFFD0D0D8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (activeAnims.isEmpty()) {
                Text(
                    "Tap any animation above to place a clip at playhead.",
                    color = Color(0xFF7A7A84),
                    fontSize = 11.sp
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeAnims.sortedBy { it.startMs }.forEach { clip ->
                        val isSel = clip.id == selectedAnimId
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) StudioCyan.copy(alpha = 0.22f) else Color(0xFF1E1E25))
                                .border(1.dp, if (isSel) StudioCyan else Color(0xFF31313B), RoundedCornerShape(8.dp))
                                .clickable { selectedAnimId = clip.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "${clip.type.replace('_', ' ')} (${clip.phase})",
                                color = if (isSel) StudioCyan else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${String.format(Locale.US, "%.2f", clip.startMs / 1000f)}s · ${clip.durationMs}ms",
                                color = Color(0xFF9A9AA4),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            // Audio/Text-style Clip Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClipActionPill("Edit", enabled = selectedAnim != null, accent = StudioCyan) {
                    isEditingSelected = !isEditingSelected
                }
                ClipActionPill("Copy", enabled = selectedAnim != null) {
                    clipboardAnim = selectedAnim
                    statusMsg = "Copied animation clip"
                }
                ClipActionPill("Paste", enabled = clipboardAnim != null, accent = StudioCyan) {
                    val src = clipboardAnim ?: return@ClipActionPill
                    val pasted = src.copy(
                        id = "anim_${UUID.randomUUID().toString().take(8)}",
                        startMs = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                    )
                    onUpdateEdit { snap ->
                        val plan = snap.ensurePlan()
                        snap.copy(activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + pasted))
                    }
                    selectedAnimId = pasted.id
                    statusMsg = "Pasted at ${String.format(Locale.US, "%.2fs", pasted.startMs / 1000f)}"
                }
                ClipActionPill("Duplicate", enabled = selectedAnim != null) {
                    val src = selectedAnim ?: return@ClipActionPill
                    val nextStart = (src.startMs + src.durationMs + 50L).coerceAtMost((totalDurMs - 150L).coerceAtLeast(0L))
                    val dup = src.copy(
                        id = "anim_${UUID.randomUUID().toString().take(8)}",
                        startMs = nextStart
                    )
                    onUpdateEdit { snap ->
                        val plan = snap.ensurePlan()
                        snap.copy(activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + dup))
                    }
                    selectedAnimId = dup.id
                    statusMsg = "Duplicated animation clip"
                }
                ClipActionPill("Split", enabled = selectedAnim != null && selectedAnim.durationMs >= 260L, accent = StudioCyan) {
                    val src = selectedAnim ?: return@ClipActionPill
                    val splitAt = if (currentTimeMs > src.startMs + 120L && currentTimeMs < src.startMs + src.durationMs - 120L) {
                        currentTimeMs
                    } else {
                        src.startMs + (src.durationMs / 2L)
                    }
                    val leftDur = (splitAt - src.startMs).coerceAtLeast(120L)
                    val rightDur = (src.startMs + src.durationMs - splitAt).coerceAtLeast(120L)
                    val left = src.copy(durationMs = leftDur)
                    val right = src.copy(
                        id = "anim_${UUID.randomUUID().toString().take(8)}",
                        startMs = splitAt,
                        durationMs = rightDur
                    )
                    onUpdateEdit { snap ->
                        val plan = snap.ensurePlan()
                        val updated = plan.comboAnimations.flatMap { if (it.id == src.id) listOf(left, right) else listOf(it) }
                        snap.copy(activeEffectsPlan = plan.copy(comboAnimations = updated))
                    }
                    selectedAnimId = right.id
                    statusMsg = "Split animation clip"
                }
                ClipActionPill("Delete", enabled = selectedAnim != null, accent = StudioRose) {
                    val delId = selectedAnim?.id ?: return@ClipActionPill
                    onUpdateEdit { snap ->
                        val plan = snap.ensurePlan()
                        snap.copy(activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations.filterNot { it.id == delId }))
                    }
                    selectedAnimId = activeAnims.firstOrNull { it.id != delId }?.id
                    isEditingSelected = false
                    statusMsg = "Deleted animation clip"
                }
            }

            // Inline Clip Parameter Editor when "Edit" is toggled
            if (isEditingSelected && selectedAnim != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1B1B22))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Edit: ${selectedAnim.type.replace('_', ' ')} | Start ${String.format(Locale.US, "%.2fs", selectedAnim.startMs / 1000f)} | Dur ${selectedAnim.durationMs}ms | Intensity ${selectedAnim.intensity.toInt()}%",
                        color = StudioCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("Duration (${selectedAnim.durationMs} ms)", color = Color(0xFFB5B5BE), fontSize = 10.sp)
                    Slider(
                        value = selectedAnim.durationMs.toFloat().coerceIn(150f, 5000f),
                        onValueChange = { v ->
                            onUpdateEdit { snap ->
                                val plan = snap.ensurePlan()
                                snap.copy(
                                    activeEffectsPlan = plan.copy(
                                        comboAnimations = plan.comboAnimations.map {
                                            if (it.id == selectedAnim.id) it.copy(durationMs = v.toLong()) else it
                                        }
                                    )
                                )
                            }
                        },
                        valueRange = 150f..5000f,
                        colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                    )
                    Text("Intensity (${selectedAnim.intensity.toInt()}%)", color = Color(0xFFB5B5BE), fontSize = 10.sp)
                    Slider(
                        value = selectedAnim.intensity.coerceIn(10f, 100f),
                        onValueChange = { v ->
                            onUpdateEdit { snap ->
                                val plan = snap.ensurePlan()
                                snap.copy(
                                    activeEffectsPlan = plan.copy(
                                        comboAnimations = plan.comboAnimations.map {
                                            if (it.id == selectedAnim.id) it.copy(intensity = v) else it
                                        }
                                    )
                                )
                            }
                        },
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * Categorized Manual VFX Shaders Panel (Shake/Blur, Glitch/RGB, Glow/Retro, Particles)
 */
@Composable
fun ManualEffectsShaderSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val categories = remember {
        linkedMapOf(
            "Motion & Blur" to listOf("shake", "rotational_shake", "motion_blur", "radial_blur", "blur_in", "blur_out", "defocus"),
            "Glitch & Flash" to listOf("glitch", "rgb_split", "crt_bars", "flash", "strobe", "invert_flash", "ghost_echo"),
            "Glow & Style" to listOf("bloom", "lens_flare", "vhs", "toon_shade", "ripple", "red_light_leak", "stretch_reveal"),
            "Particles" to listOf("embers", "dust", "rain", "snow", "halftone", "starfield")
        )
    }
    var selectedCat by remember { mutableStateOf("Motion & Blur") }
    var intensity by remember { mutableFloatStateOf(55f) }
    var durationMs by remember { mutableFloatStateOf(1200f) }
    val activeFx = project.editState.activeEffectsPlan?.visualEffects.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("VFX Shaders (${activeFx.size} active)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.keys.forEach { cat ->
                CategoryPill(cat, selectedCat == cat) { selectedCat = cat }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories[selectedCat].orEmpty().forEach { fxType ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
                            val item = EffectsVisualItem(
                                id = "vfx_${UUID.randomUUID().toString().take(8)}",
                                type = fxType,
                                startMs = start,
                                durationMs = durationMs.toLong().coerceAtMost((totalDurMs - start).coerceAtLeast(150L)),
                                intensity = intensity
                            )
                            onUpdateEdit { snap ->
                                val plan = snap.ensurePlan()
                                snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + item))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(fxType.replace('_', ' '), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("Intensity: ${intensity.toInt()}%  |  Duration: ${durationMs.toInt()}ms", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 10f..100f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))
        Slider(value = durationMs, onValueChange = { durationMs = it }, valueRange = 200f..6000f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))

        if (activeFx.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeFx.forEach { fx ->
                    ClipActionPill("${fx.type.replace('_', ' ')} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects.filterNot { it.id == fx.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Categorized Manual Overlays Sheet (Blend Modes + Procedural Overlays)
 */
@Composable
fun ManualOverlaysSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val overlayTypes = listOf(
        "smoke", "film_burn", "anime_speedlines", "paper_tear",
        "flash_flare", "red_eye_flare", "light_leak_gold",
        "light_leak_crimson", "bokeh_orbs", "vignette_pulse", "gradient_wash"
    )
    val blendModes = listOf("screen", "add", "overlay", "normal", "multiply", "difference")
    var selectedBlend by remember { mutableStateOf("screen") }
    var opacity by remember { mutableFloatStateOf(0.75f) }
    val activeOverlays = project.editState.activeEffectsPlan?.overlayLayers.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Overlays & Blend (${activeOverlays.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            blendModes.forEach { bm -> CategoryPill(bm.uppercase(), selectedBlend == bm) { selectedBlend = bm } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            overlayTypes.forEach { ovType ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            val start = currentTimeMs.coerceIn(0L, (totalDurMs - 200L).coerceAtLeast(0L))
                            val layer = EffectsOverlayLayer(
                                id = "ov_${UUID.randomUUID().toString().take(8)}",
                                type = ovType,
                                blendMode = selectedBlend,
                                startMs = start,
                                durationMs = 2000L.coerceAtMost((totalDurMs - start).coerceAtLeast(200L)),
                                opacity = opacity
                            )
                            onUpdateEdit { snap ->
                                val plan = snap.ensurePlan()
                                snap.copy(activeEffectsPlan = plan.copy(overlayLayers = plan.overlayLayers + layer))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(ovType.replace('_', ' '), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text("Opacity: ${(opacity * 100).toInt()}%", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))
        if (activeOverlays.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeOverlays.forEach { ov ->
                    ClipActionPill("${ov.type.replace('_', ' ')} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(activeEffectsPlan = plan.copy(overlayLayers = plan.overlayLayers.filterNot { it.id == ov.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Manual Parametric Mask Sheet (Circle, Rect, Split, Linear + Feather + Invert)
 */
@Composable
fun ManualMaskSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    var feather by remember { mutableFloatStateOf(0.12f) }
    var invert by remember { mutableStateOf(false) }
    val activeMasks = project.editState.activeEffectsPlan?.maskLayers.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Masks (${activeMasks.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("circle" to "Circle", "rect" to "Rectangle", "split" to "Cinematic Split", "linear" to "Linear").forEach { (shape, label) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1D1D24))
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            val start = currentTimeMs.coerceIn(0L, (totalDurMs - 200L).coerceAtLeast(0L))
                            val mask = EffectsMaskLayer(
                                id = "msk_${UUID.randomUUID().toString().take(8)}",
                                shape = shape,
                                startMs = start,
                                durationMs = 3000L.coerceAtMost((totalDurMs - start).coerceAtLeast(200L)),
                                feather = feather,
                                invert = invert
                            )
                            onUpdateEdit { snap ->
                                val plan = snap.ensurePlan()
                                snap.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers + mask))
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Invert Mask", color = Color.White, fontSize = 12.sp)
            Switch(checked = invert, onCheckedChange = { invert = it })
        }
        Text("Edge Feather: ${(feather * 100).toInt()}%", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(value = feather, onValueChange = { feather = it }, valueRange = 0f..0.6f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan))
        if (activeMasks.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeMasks.forEach { m ->
                    ClipActionPill("${m.shape} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensurePlan()
                            snap.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers.filterNot { it.id == m.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Manual AI Subject Cutout & Spotlight Panel
 */
@Composable
fun ManualCutoutSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plan = project.editState.activeEffectsPlan
    val cutouts = plan?.cutoutReveals.orEmpty()
    var isExtracting by remember { mutableStateOf(false) }
    var progressPct by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }

    fun runCutout(mode: String) {
        val clip = project.effectiveVideoClips().firstOrNull() ?: return
        isExtracting = true
        progressPct = 5
        status = if (clip.isPhoto) {
            if (mode == "person") "Cutting out person..." else "Removing person (keeping background)..."
        } else {
            if (mode == "person") "Extracting frame-by-frame person cutout..." else "Extracting frame-by-frame background..."
        }
        scope.launch {
            val totalDur = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
            val start = currentTimeMs.coerceIn(0L, (totalDur - 400L).coerceAtLeast(0L))
            val dur = (totalDur - start).coerceIn(400L, 12_000L)
            val path = SubjectCutoutEngine.extractCleanCutoutToCache(
                context = context,
                clip = clip,
                startMs = start,
                durationMs = dur,
                mode = mode,
                cacheTag = "${project.id}_${System.currentTimeMillis()}",
                onProgress = { p -> progressPct = (p * 100f).toInt().coerceIn(1, 100) }
            )
            isExtracting = false
            if (path != null) {
                val styleToken = if (mode == "person") "clean_person" else "clean_background"
                val cut = EffectsCutoutRevealItem(
                    id = "cut_${UUID.randomUUID().toString().take(8)}",
                    startMs = start,
                    durationMs = dur,
                    frameMs = start,
                    clipIndex = 0,
                    silhouetteDurationMs = 0L,
                    revealStyle = styleToken,
                    startScale = 1.0f,
                    endScale = 1.0f,
                    offsetX = 0f,
                    offsetY = 0f,
                    bgBlur = 0f,
                    glowColorHex = 0x00000000,
                    cachedCutoutPath = path
                )
                onUpdateEdit { snap ->
                    val p = snap.ensurePlan()
                    snap.copy(activeEffectsPlan = p.copy(cutoutReveals = p.cutoutReveals + cut))
                }
                status = if (mode == "person") "Person cutout applied (background removed)" else "Background cutout applied (person removed)"
            } else {
                status = "Could not detect subject on current frame"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Cutout", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            ClipActionPill("Done", accent = StudioCyan, onClick = onDone)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { runCutout("person") },
                enabled = !isExtracting,
                modifier = Modifier.weight(1f).height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
            ) {
                Text(
                    text = if (isExtracting) "Processing $progressPct%" else "Person",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Button(
                onClick = { runCutout("background") },
                enabled = !isExtracting,
                modifier = Modifier.weight(1f).height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282832), contentColor = Color.White)
            ) {
                Text(
                    text = if (isExtracting) "Please wait..." else "Background",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        if (!status.isNullOrBlank()) {
            Text(status!!, color = StudioCyan, fontSize = 12.sp)
        }

        if (cutouts.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cutouts.forEach { c ->
                    val lbl = when (c.revealStyle) {
                        "clean_person" -> "Person"
                        "clean_background" -> "Background"
                        else -> "Cutout"
                    }
                    ClipActionPill("$lbl @ ${String.format(Locale.US, "%.1fs", c.startMs / 1000f)} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val p = snap.ensurePlan()
                            snap.copy(activeEffectsPlan = p.copy(cutoutReveals = p.cutoutReveals.filterNot { it.id == c.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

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
