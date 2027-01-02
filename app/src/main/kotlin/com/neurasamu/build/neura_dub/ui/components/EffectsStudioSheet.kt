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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.CompoundVisualSubLayer
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val FX_TAG_PREFIX = "[FX] "
private const val SUBJ_FX_TAG_PREFIX = "[SFX] "
private val FX_ACCENT = Color(0xFFC084FC)
private val SUBJ_ACCENT = Color(0xFF38BDF8)

private val SCENE_FX_CATEGORIES: Map<String, List<String>> = linkedMapOf(
    "Glow & Style" to listOf("smooth_bloom", "bloom", "lens_flare", "vhs", "toon_shade", "ripple", "red_light_leak", "stretch_reveal"),
    "Motion & Blur" to listOf("shake", "rotational_shake", "motion_blur", "radial_blur", "blur_in", "blur_out", "defocus"),
    "Glitch & Flash" to listOf("glitch", "rgb_split", "crt_bars", "flash", "strobe", "invert_flash", "ghost_echo"),
    "Particles" to listOf("embers", "dust", "rain", "snow", "halftone", "starfield")
)

private data class SubjectFxOption(
    val type: String,
    val label: String,
    val colorHex: Long,
    val defaultIntensity: Float
)

private val SUBJECT_FX_OPTIONS: List<SubjectFxOption> = listOf(
    SubjectFxOption("subject_fire_aura", "Fire Aura", 0xFFFF6D00L, 86f),
    SubjectFxOption("subject_neon_outline", "Neon Line", 0xFF00E5FFL, 80f),
    SubjectFxOption("subject_clone_echo", "Color Clone", 0xFFFF2E63L, 76f),
    SubjectFxOption("subject_electric_rim", "Current", 0xFF38BDF8L, 82f),
    SubjectFxOption("subject_bling_sparkle", "Bling", 0xFFFFF59DL, 80f),
    SubjectFxOption("subject_doodle_sketch", "Doodle", 0xFFFFFFFFL, 80f),
    SubjectFxOption("subject_cyber_plasma", "Plasma Aura", 0xFFEC4899L, 82f),
    SubjectFxOption("subject_aura_glow", "Energy Aura", 0xFFA855F7L, 78f),
    SubjectFxOption("subject_spotlight_pop", "Spotlight", 0xFFFFD54FL, 76f),
    SubjectFxOption("subject_holo_scan", "Holo Scan", 0xFF22D3EEL, 76f)
)

private val FX_OVERLAY_TYPES = listOf(
    "smoke", "film_burn", "anime_speedlines", "paper_tear",
    "flash_flare", "red_eye_flare", "light_leak_gold",
    "light_leak_crimson", "bokeh_orbs", "vignette_pulse", "gradient_wash"
)

private val FX_BLEND_MODES = listOf("screen", "add", "overlay", "soft_light", "multiply", "lighten", "darken", "normal")

private const val EFFECT_AI_PROMPT = """You are creating a custom visual effect JSON for the SaMuDub Android Video Engine (schema_version 4).
Return ONLY valid JSON. ALL visual_effects, overlay_layers, and subject_fx_layers in your JSON are automatically packed into ONE single movable compound effect clip!
- 120FPS CAPCUT / ALIGHT MOTION PRO MANDATE: NEVER output basic or low-quality effects! Craft layered, ultra-smooth 120fps studio FX with custom curves, micro-bloom/glow, motion blur, mirror-tile safety, and rich SDF Body FX parameters (color, secondary_color, thickness, turbulence, clone_count, spread, glow_radius).
- For full-video Scene FX use: bloom, shake, rotational_shake, rgb_split, glitch, crt_bars, flash, strobe, invert_flash, ghost_echo, motion_blur, radial_blur, defocus, vhs, toon_shade, ripple, embers, dust, rain, snow, halftone, starfield, red_light_leak.
- For character-tracking Body / Subject FX (20fps offline SDF segmentation) use: subject_fire_aura, subject_neon_outline, subject_aura_glow, subject_clone_echo, subject_electric_rim, subject_bling_sparkle, subject_doodle_sketch, subject_cyber_plasma, subject_spotlight_pop, subject_holo_scan.
- Full parametric Body FX controls (optional): "color" (primary hex), "secondary_color" (core/2nd clone hex), "intensity" (0..100), "speed" (0.25..4.0), "thickness" (0.3..2.8), "turbulence" (0..2.8), "clone_count" (1..6), "spread" (0.25..2.8), "glow_radius" (0..2.8), "angle_deg" (-180..180).

Sample JSON (Custom AI Body Effect):
{
  "schema_version": 4,
  "mode": "merge",
  "name": "Inferno Fire Aura",
  "visual_effects": [
    { "id": "fx_1", "type": "subject_fire_aura", "start_ms": 0, "duration_ms": 2000, "intensity": 88, "speed": 1.3, "color": "#FF6D00", "secondary_color": "#FFF59D", "thickness": 1.35, "turbulence": 1.4, "glow_radius": 1.2 },
    { "id": "fx_2", "type": "bloom", "start_ms": 0, "duration_ms": 2000, "intensity": 38 }
  ]
}

Now create the effect I describe below:
[USER REQUEST HERE]"""

fun findFreeEffectLane(
    clips: List<EffectsVisualItem>,
    startMs: Long,
    durationMs: Long,
    excludeId: String? = null,
    maxLanes: Int = StripLaneCollisionEngine.MAX_STRIP_LANES
): Int {
    val endMs = startMs + durationMs.coerceAtLeast(200L)
    for (lane in 0 until maxLanes) {
        val overlaps = clips.any { other ->
            other.id != excludeId &&
                other.laneIndex.coerceIn(0, maxLanes - 1) == lane &&
                startMs < (other.startMs + other.durationMs) &&
                endMs > other.startMs
        }
        if (!overlaps) return lane
    }
    return maxLanes - 1
}

private fun EditSnapshot.ensureFxPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Manual Studio Edit")

/**
 * Packs any multi-layer AI/custom effect JSON (multiple visual_effects + overlay_layers + subject_fx_layers)
 * into ONE SINGLE movable/trimmable composite clip on the 5-lane timeline!
 */
private fun applyCustomFxJson(
    title: String,
    rawJson: String,
    currentTimeMs: Long,
    totalDurMs: Long,
    defaultScope: String,
    onApplyJsonEffects: (String) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit,
    onRequestSubjectMask: (String, Long, Long) -> Unit = { _, _, _ -> }
): String {
    return try {
        val check = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        if (check is SanitizeResult.Failure) return check.reason
        val spec = (check as SanitizeResult.Success).spec
        val start = currentTimeMs.coerceIn(0L, (totalDurMs - 150L).coerceAtLeast(0L))
        val cleanTitle = title.ifBlank { spec.name.ifBlank { "Custom Effect" } }

        val minBase = listOfNotNull(
            spec.visualEffects.minOfOrNull { it.startMs },
            spec.overlayLayers.minOfOrNull { it.startMs },
            spec.subjectFxLayers.minOfOrNull { it.startMs }
        ).minOrNull() ?: 0L

        val maxSpan = listOfNotNull(
            spec.visualEffects.maxOfOrNull { (it.startMs - minBase) + it.durationMs },
            spec.overlayLayers.maxOfOrNull { (it.startMs - minBase) + it.durationMs },
            spec.subjectFxLayers.maxOfOrNull { (it.startMs - minBase) + it.durationMs }
        ).maxOrNull()?.coerceIn(300L, (totalDurMs - start).coerceAtLeast(300L))
            ?: 1400L.coerceAtMost((totalDurMs - start).coerceAtLeast(300L))

        val hasSubjectFx = defaultScope == "subject" ||
            spec.visualEffects.any { OfflineCharacterFxEngine.isSubjectFxType(it.type) } ||
            spec.subjectFxLayers.isNotEmpty()
        val scope = if (hasSubjectFx) "subject" else "scene"

        val clipId = "vfx_${UUID.randomUUID().toString().take(8)}"
        val isMultiLayer = (spec.visualEffects.size + spec.overlayLayers.size + spec.subjectFxLayers.size) > 1

        val subLayers = if (isMultiLayer) {
            spec.visualEffects.map { fx ->
                CompoundVisualSubLayer(
                    type = fx.type,
                    intensity = fx.intensity,
                    speed = fx.speed,
                    colorHex = fx.colorHex,
                    angleDeg = fx.angleDeg,
                    xAmp = fx.xAmp,
                    yAmp = fx.yAmp,
                    sliceSize = fx.sliceSize,
                    rgbOffset = fx.rgbOffset,
                    offsetMs = (fx.startMs - minBase).coerceAtLeast(0L),
                    durationMs = fx.durationMs
                )
            }
        } else emptyList()

        val primaryFx = spec.visualEffects.firstOrNull()
        val packedClip = EffectsVisualItem(
            id = clipId,
            type = if (isMultiLayer) (primaryFx?.type ?: "compound") else (primaryFx?.type ?: if (scope == "subject") "subject_neon_outline" else "bloom"),
            startMs = start,
            durationMs = maxSpan,
            intensity = primaryFx?.intensity ?: 68f,
            speed = primaryFx?.speed ?: 1f,
            colorHex = primaryFx?.colorHex ?: 0xFF00E5FFL,
            displayName = cleanTitle,
            scope = scope,
            compoundLayers = subLayers,
            compoundOverlays = spec.overlayLayers.map { it.copy(startMs = start, durationMs = maxSpan) },
            compoundSubjectFx = spec.subjectFxLayers.map { it.copy(startMs = start, durationMs = maxSpan) }
        )

        if (spec.cameraKeyframes.isNotEmpty() || spec.comboAnimations.isNotEmpty() || spec.colorGrade.enabled) {
            onApplyJsonEffects(rawJson)
        }
        onUpdateEdit { snap ->
            val plan = snap.ensureFxPlan()
            val lane = findFreeEffectLane(plan.visualEffects, start, maxSpan)
            snap.copy(
                activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + packedClip.copy(laneIndex = lane)),
                activeEffectsName = "VFX: $cleanTitle"
            )
        }
        onSelectClipId(clipId)
        if (scope == "subject") {
            onRequestSubjectMask(clipId, start, maxSpan)
        }
        "Added '$cleanTitle' as 1 unified clip"
    } catch (e: Throwable) {
        "Invalid effect JSON: ${e.message ?: "error"}"
    }
}

@Composable
private fun FxTabPill(
    label: String,
    selected: Boolean,
    accent: Color = FX_ACCENT,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF1B1B1F))
            .border(1.dp, if (selected) accent else Color(0xFF2D2D34), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else Color(0xFFBDBDC4),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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
    onStartBackgroundSubjectMask: ((clipId: String, startMs: Long, durationMs: Long) -> Unit)? = null,
    onDone: () -> Unit,
    onCancel: () -> Unit = onDone,
    previewThumb: Bitmap? = null,
    selectedClipId: String? = null,
    startInDirectEdit: Boolean = false,
    onSelectClipId: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val scopeCoroutines = rememberCoroutineScope()
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val activeFx = project.editState.activeEffectsPlan?.visualEffects.orEmpty()
    val activeOverlays = project.editState.activeEffectsPlan?.overlayLayers.orEmpty()

    // Snapshot for left × Cancel/Revert
    val initialSnapshot = remember { project.editState }
    fun revertAndClose() {
        onUpdateEdit { initialSnapshot }
        onCancel()
    }

    val directClip = activeFx.find { it.id == selectedClipId } ?: activeFx.lastOrNull()
    if (startInDirectEdit && directClip != null) {
        FxDirectEditPanel(
            directClip = directClip,
            onUpdateEdit = onUpdateEdit,
            onCancel = { revertAndClose() },
            onConfirm = onDone
        )
        return
    }

    // Dual Mode: "scene" = Scene FX (full frame) | "subject" = Subject FX (offline characters)
    var fxMode by remember { mutableStateOf("scene") }
    var selectedSceneTab by remember { mutableStateOf("Glow & Style") }
    var selectedSubjectTab by remember { mutableStateOf("Characters") }
    var selectedBlend by remember { mutableStateOf("screen") }
    var overlayOpacity by remember { mutableFloatStateOf(0.78f) }
    var showCreateJson by remember { mutableStateOf(false) }
    var editingPresetId by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var customJson by remember {
        mutableStateOf(
            """{
  "schema_version": 4,
  "mode": "merge",
  "name": "Cyber Pulse",
  "visual_effects": [
    { "id": "fx_1", "type": "rgb_split", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 1200, "intensity": 60 },
    { "id": "fx_2", "type": "bloom", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 1200, "intensity": 52 }
  ]
}"""
        )
    }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val myCreatedSceneFx = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(FX_TAG_PREFIX) }
    }
    val myCreatedSubjectFx = remember(savedPresets) {
        savedPresets.filter { it.name.startsWith(SUBJ_FX_TAG_PREFIX) }
    }
    val modeAccent = if (fxMode == "subject") SUBJ_ACCENT else FX_ACCENT

    fun triggerOfflineSubjectMask(clipId: String, startMs: Long, durMs: Long) {
        if (onStartBackgroundSubjectMask != null) {
            statusMsg = "Tracking video characters frame-by-frame in background..."
            onStartBackgroundSubjectMask(clipId, startMs, durMs)
            return
        }
        val activeClip = project.effectiveVideoClips().firstOrNull()
        statusMsg = "Analyzing characters offline..."
        scopeCoroutines.launch {
            val maskPath = OfflineCharacterFxEngine.buildOfflineSubjectMask(
                context = context,
                clip = activeClip,
                startMs = startMs,
                durationMs = durMs,
                tag = clipId
            )
            if (maskPath != null) {
                onUpdateEdit { snap ->
                    val plan = snap.ensureFxPlan()
                    snap.copy(
                        activeEffectsPlan = plan.copy(
                            visualEffects = plan.visualEffects.map {
                                if (it.id == clipId) it.copy(subjectMaskPath = maskPath) else it
                            }
                        )
                    )
                }
                statusMsg = "Character mask locked (Offline AI)"
            } else {
                statusMsg = "Applied Subject FX (fast edge mode)"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 310.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Persistent Top Header: Left × (Cancel) · Scene FX / Subject FX Toggle · Right ✓ (Confirm)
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

            // Dual Mode Segmented Switcher: Scene FX (Full Video) vs Subject FX (Characters)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1C1D24))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("scene" to "Scene FX", "subject" to "Subject FX").forEach { (key, lbl) ->
                    val isSel = fxMode == key
                    val pillAccent = if (key == "subject") SUBJ_ACCENT else FX_ACCENT
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isSel) pillAccent else Color.Transparent)
                            .clickable {
                                fxMode = key
                                showCreateJson = false
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = lbl,
                            color = if (isSel) Color.Black else Color(0xFFB5B5C2),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onDone),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Confirm", tint = StudioBg, modifier = Modifier.size(16.dp))
            }
        }

        val msg = statusMsg
        if (!msg.isNullOrBlank()) {
            Text(msg, color = modeAccent, fontSize = 11.sp)
        }

        // Fixed/Pinned "✦ Create" button on the LEFT + Scrollable Category Row on the RIGHT!
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (showCreateJson) Color(0xFFFFD54F) else Color(0xFFFFD54F).copy(alpha = 0.18f))
                    .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(10.dp))
                    .clickable {
                        if (showCreateJson) {
                            showCreateJson = false
                            editingPresetId = null
                        } else {
                            editingPresetId = null
                            customName = ""
                            if (fxMode == "subject") {
                                customJson = """{
  "schema_version": 4,
  "mode": "merge",
  "name": "Inferno Body Aura",
  "visual_effects": [
    { "id": "sfx_1", "type": "subject_fire_aura", "start_ms": ${currentTimeMs.coerceAtLeast(0L)}, "duration_ms": 2000, "intensity": 88, "speed": 1.25, "color": "#FF6D00", "secondary_color": "#FFF59D", "thickness": 1.3, "turbulence": 1.4, "glow_radius": 1.2 }
  ]
}"""
                            }
                            showCreateJson = true
                        }
                    }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (showCreateJson) "× Close" else "✦ Create",
                    color = if (showCreateJson) Color.Black else Color(0xFFFFD54F),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (fxMode == "scene") {
                    FxTabPill("My Creates (${myCreatedSceneFx.size})", !showCreateJson && selectedSceneTab == "My Creates", FX_ACCENT) {
                        showCreateJson = false; selectedSceneTab = "My Creates"
                    }
                    SCENE_FX_CATEGORIES.keys.forEach { cat ->
                        FxTabPill(cat, !showCreateJson && selectedSceneTab == cat, FX_ACCENT) {
                            showCreateJson = false; selectedSceneTab = cat
                        }
                    }
                    FxTabPill("Overlays", !showCreateJson && selectedSceneTab == "Overlays", FX_ACCENT) {
                        showCreateJson = false; selectedSceneTab = "Overlays"
                    }
                } else {
                    FxTabPill("Characters", !showCreateJson && selectedSubjectTab == "Characters", SUBJ_ACCENT) {
                        showCreateJson = false; selectedSubjectTab = "Characters"
                    }
                    FxTabPill("My Creates (${myCreatedSubjectFx.size})", !showCreateJson && selectedSubjectTab == "My Creates", SUBJ_ACCENT) {
                        showCreateJson = false; selectedSubjectTab = "My Creates"
                    }
                }
            }
        }

        if (showCreateJson) {
            val tagPrefix = if (fxMode == "subject") SUBJ_FX_TAG_PREFIX else FX_TAG_PREFIX
            FxJsonCreatorCard(
                isEditing = editingPresetId != null,
                isSubjectMode = fxMode == "subject",
                customName = customName,
                customJson = customJson,
                onNameChange = { customName = it },
                onJsonChange = { customJson = it },
                onCopyPrompt = {
                    statusMsg = try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("SaMuDub Effect Prompt", EFFECT_AI_PROMPT))
                        "AI Prompt copied (supports Scene FX + Subject FX)!"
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
                        onSavePreset("$tagPrefix$title", customJson)
                        statusMsg = applyCustomFxJson(
                            title, customJson, currentTimeMs, totalDurMs, fxMode,
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId,
                            onRequestSubjectMask = { cid, sMs, dMs -> triggerOfflineSubjectMask(cid, sMs, dMs) }
                        )
                        if (fxMode == "subject") selectedSubjectTab = "My Creates" else selectedSceneTab = "My Creates"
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
                        onSavePreset("$tagPrefix$title", customJson)
                        if (fxMode == "subject") selectedSubjectTab = "My Creates" else selectedSceneTab = "My Creates"
                        showCreateJson = false
                        editingPresetId = null
                        statusMsg = "Saved '$title' to My Creates"
                    }
                },
                onApplyOnly = {
                    val title = customName.trim().ifBlank { "Custom Effect" }
                    statusMsg = applyCustomFxJson(
                        title, customJson, currentTimeMs, totalDurMs, fxMode,
                        onApplyJsonEffects, onUpdateEdit, onSelectClipId,
                        onRequestSubjectMask = { cid, sMs, dMs -> triggerOfflineSubjectMask(cid, sMs, dMs) }
                    )
                }
            )
        } else if (fxMode == "subject") {
            if (selectedSubjectTab == "My Creates") {
                FxMyCreatesGrid(
                    presets = myCreatedSubjectFx,
                    tagPrefix = SUBJ_FX_TAG_PREFIX,
                    accent = SUBJ_ACCENT,
                    previewThumb = previewThumb,
                    onApply = { cleanTitle, json ->
                        statusMsg = applyCustomFxJson(
                            cleanTitle, json, currentTimeMs, totalDurMs, "subject",
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId,
                            onRequestSubjectMask = { cid, sMs, dMs -> triggerOfflineSubjectMask(cid, sMs, dMs) }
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
            } else {
                SubjectFxPreviewGrid(
                    activeFx = activeFx,
                    selectedClipId = selectedClipId,
                    previewThumb = previewThumb,
                    currentTimeMs = currentTimeMs,
                    totalDurMs = totalDurMs,
                    onUpdateEdit = onUpdateEdit,
                    onSelectClipId = onSelectClipId,
                    onTriggerMask = { cid, sMs, dMs -> triggerOfflineSubjectMask(cid, sMs, dMs) },
                    onStatus = { statusMsg = it }
                )
            }
        } else {
            when (selectedSceneTab) {
                "My Creates" -> FxMyCreatesGrid(
                    presets = myCreatedSceneFx,
                    tagPrefix = FX_TAG_PREFIX,
                    accent = FX_ACCENT,
                    previewThumb = previewThumb,
                    onApply = { cleanTitle, json ->
                        statusMsg = applyCustomFxJson(
                            cleanTitle, json, currentTimeMs, totalDurMs, "scene",
                            onApplyJsonEffects, onUpdateEdit, onSelectClipId,
                            onRequestSubjectMask = { cid, sMs, dMs -> triggerOfflineSubjectMask(cid, sMs, dMs) }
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
                    previewThumb = previewThumb,
                    currentTimeMs = currentTimeMs,
                    totalDurMs = totalDurMs,
                    onSelectBlend = { selectedBlend = it },
                    onOpacityChange = { overlayOpacity = it },
                    onUpdateEdit = onUpdateEdit,
                    onSelectClipId = onSelectClipId,
                    onStatus = { statusMsg = it }
                )
                else -> FxPresetPreviewGrid(
                    fxList = SCENE_FX_CATEGORIES[selectedSceneTab].orEmpty(),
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
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun SubjectFxPreviewGrid(
    activeFx: List<EffectsVisualItem>,
    selectedClipId: String?,
    previewThumb: Bitmap?,
    currentTimeMs: Long,
    totalDurMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit,
    onTriggerMask: (String, Long, Long) -> Unit,
    onStatus: (String) -> Unit
) {
    val activeSelFx = activeFx.find { it.id == selectedClipId }
    val cells: List<SubjectFxOption?> = listOf(null) + SUBJECT_FX_OPTIONS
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
                            selected = activeSelFx == null,
                            accent = SUBJ_ACCENT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val delId = selectedClipId ?: activeFx.lastOrNull { it.scope == "subject" }?.id
                                if (delId != null) {
                                    onUpdateEdit { snap ->
                                        val plan = snap.ensureFxPlan()
                                        snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects.filterNot { it.id == delId }))
                                    }
                                    onSelectClipId(null)
                                    onStatus("Cleared Subject FX")
                                }
                            }
                        )
                    } else {
                        val isSel = activeSelFx?.type == opt.type
                        LiveSubjectFxPreviewTile(
                            label = opt.label,
                            fxType = opt.type,
                            accentHex = opt.colorHex,
                            thumbBitmap = previewThumb,
                            selected = isSel,
                            accent = SUBJ_ACCENT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val start = currentTimeMs.coerceIn(0L, (totalDurMs - 200L).coerceAtLeast(0L))
                                val dur = 1800L.coerceAtMost((totalDurMs - start).coerceAtLeast(250L))
                                val clipId = "sfx_${UUID.randomUUID().toString().take(8)}"
                                onUpdateEdit { snap ->
                                    val plan = snap.ensureFxPlan()
                                    val lane = findFreeEffectLane(plan.visualEffects, start, dur)
                                    val item = EffectsVisualItem(
                                        id = clipId,
                                        type = opt.type,
                                        startMs = start,
                                        durationMs = dur,
                                        intensity = opt.defaultIntensity,
                                        colorHex = opt.colorHex,
                                        laneIndex = lane,
                                        displayName = opt.label,
                                        scope = "subject"
                                    )
                                    snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + item))
                                }
                                onSelectClipId(clipId)
                                onTriggerMask(clipId, start, dur)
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

@Composable
private fun FxDirectEditPanel(
    directClip: EffectsVisualItem,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val accent = if (directClip.scope == "subject") SUBJ_ACCENT else FX_ACCENT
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
                    text = "${if (directClip.scope == "subject") "Subject FX" else "Scene FX"} · Lane ${directClip.laneIndex + 1} · ${directClip.durationMs}ms",
                    color = accent,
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
                value = directClip.durationMs.toFloat().coerceIn(200f, 8000f),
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
                valueRange = 200f..8000f,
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
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FxJsonCreatorCard(
    isEditing: Boolean,
    isSubjectMode: Boolean,
    customName: String,
    customJson: String,
    onNameChange: (String) -> Unit,
    onJsonChange: (String) -> Unit,
    onCopyPrompt: () -> Unit,
    onApplyAndSave: () -> Unit,
    onSaveOnly: () -> Unit,
    onApplyOnly: () -> Unit
) {
    val accent = if (isSubjectMode) SUBJ_ACCENT else FX_ACCENT
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141418))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    isEditing -> "Edit Saved Effect (JSON)"
                    isSubjectMode -> "Create Subject FX (Offline AI)"
                    else -> "Create Scene FX (Single-Clip JSON)"
                },
                color = accent,
                fontSize = 12.5.sp,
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
            placeholder = { Text(if (isSubjectMode) "Subject FX name (e.g. Neon Aura)" else "Effect name (e.g. Cyber Glow)", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = accent,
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
                focusedBorderColor = accent,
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
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.Black)
            ) {
                Text("Apply & Save", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onSaveOnly,
                modifier = Modifier.weight(0.85f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B223C), contentColor = accent)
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
private fun FxMyCreatesGrid(
    presets: List<SavedEffectsPreset>,
    tagPrefix: String,
    accent: Color,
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
                "No saved effects here yet. Tap pinned '✦ Create' on the left to build & save single-clip JSON effects.",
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
                    val cleanTitle = preset.name.removePrefix(tagPrefix)
                    LiveCustomPresetSquareTile(
                        title = cleanTitle,
                        jsonCode = preset.jsonCode,
                        thumbBitmap = previewThumb,
                        accent = accent,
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
private fun FxOverlaysPanel(
    selectedBlend: String,
    overlayOpacity: Float,
    activeOverlays: List<EffectsOverlayLayer>,
    previewThumb: Bitmap?,
    currentTimeMs: Long,
    totalDurMs: Long,
    onSelectBlend: (String) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectClipId: (String?) -> Unit,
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
                FxTabPill(bm.replace('_', ' ').uppercase(), selectedBlend == bm, FX_ACCENT) { onSelectBlend(bm) }
            }
        }
        // True 1:1 Animated 4-Column Overlay Preview Grid (packs each overlay onto the 5-lane timeline!)
        val rows = FX_OVERLAY_TYPES.chunked(4)
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { ovType ->
                        val label = ovType.replace('_', ' ').split(' ').joinToString(" ") { w ->
                            w.replaceFirstChar { it.uppercase() }
                        }
                        LiveOverlayPreviewTile(
                            label = label,
                            overlayType = ovType,
                            blendMode = selectedBlend,
                            thumbBitmap = previewThumb,
                            selected = false,
                            accent = FX_ACCENT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val start = currentTimeMs.coerceIn(0L, (totalDurMs - 200L).coerceAtLeast(0L))
                                val dur = 2000L.coerceAtMost((totalDurMs - start).coerceAtLeast(250L))
                                val clipId = "ovfx_${UUID.randomUUID().toString().take(8)}"
                                val layer = EffectsOverlayLayer(
                                    id = "ov_${UUID.randomUUID().toString().take(8)}",
                                    type = ovType,
                                    blendMode = selectedBlend,
                                    startMs = start,
                                    durationMs = dur,
                                    opacity = overlayOpacity
                                )
                                onUpdateEdit { snap ->
                                    val plan = snap.ensureFxPlan()
                                    val lane = findFreeEffectLane(plan.visualEffects, start, dur)
                                    val wrappedClip = EffectsVisualItem(
                                        id = clipId,
                                        type = "overlay_compound",
                                        startMs = start,
                                        durationMs = dur,
                                        intensity = (overlayOpacity * 100f).coerceIn(10f, 100f),
                                        laneIndex = lane,
                                        displayName = label,
                                        scope = "scene",
                                        compoundOverlays = listOf(layer)
                                    )
                                    snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + wrappedClip))
                                }
                                onSelectClipId(clipId)
                                onStatus("Added $label (${selectedBlend.uppercase()}) to timeline")
                            }
                        )
                    }
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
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
                                    val dur = (if (isSmoothBloom) 1600L else 1200L).coerceAtMost((totalDurMs - start).coerceAtLeast(200L))
                                    val clipId = "vfx_${UUID.randomUUID().toString().take(8)}"
                                    onUpdateEdit { snap ->
                                        val plan = snap.ensureFxPlan()
                                        val lane = findFreeEffectLane(plan.visualEffects, start, dur)
                                        val item = EffectsVisualItem(
                                            id = clipId,
                                            type = matchType,
                                            startMs = start,
                                            durationMs = dur,
                                            intensity = if (isSmoothBloom) 48f else 65f,
                                            laneIndex = lane,
                                            displayName = displayLabel,
                                            scope = "scene"
                                        )
                                        snap.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + item))
                                    }
                                    onSelectClipId(clipId)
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
