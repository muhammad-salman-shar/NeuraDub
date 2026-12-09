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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private fun EditSnapshot.ensureManualPlan(): CompiledEffectsPlan =
    activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 3, name = "Manual Studio Edit")

@Composable
private fun SheetCategoryPill(
    label: String,
    selected: Boolean,
    accent: Color = StudioCyan,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF1D1D24))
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
private fun SheetActionPill(
    label: String,
    accent: Color = Color.White,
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
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun ManualOverlaysSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onDone: () -> Unit
) {
    val totalDurMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
    val overlayTypes = remember {
        listOf(
            "smoke", "film_burn", "anime_speedlines", "paper_tear",
            "flash_flare", "red_eye_flare", "light_leak_gold",
            "light_leak_crimson", "bokeh_orbs", "vignette_pulse", "gradient_wash"
        )
    }
    val blendModes = remember { listOf("screen", "add", "overlay", "normal", "multiply", "difference") }
    var selectedBlend by remember { mutableStateOf("screen") }
    var opacity by remember { mutableFloatStateOf(0.75f) }
    val activeOverlays = project.editState.activeEffectsPlan?.overlayLayers.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Overlays & Blend (${activeOverlays.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            SheetActionPill("Done", accent = StudioCyan, onClick = onDone)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            blendModes.forEach { bm -> SheetCategoryPill(bm.uppercase(), selectedBlend == bm) { selectedBlend = bm } }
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
                                val plan = snap.ensureManualPlan()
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
        Slider(
            value = opacity.coerceIn(0.1f, 1f),
            onValueChange = { opacity = it },
            valueRange = 0.1f..1f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        if (activeOverlays.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeOverlays.forEach { ov ->
                    SheetActionPill("${ov.type.replace('_', ' ')} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensureManualPlan()
                            snap.copy(activeEffectsPlan = plan.copy(overlayLayers = plan.overlayLayers.filterNot { it.id == ov.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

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
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Masks (${activeMasks.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            SheetActionPill("Done", accent = StudioCyan, onClick = onDone)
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
                                val plan = snap.ensureManualPlan()
                                snap.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers + mask))
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Invert Mask", color = Color.White, fontSize = 12.sp)
            Switch(checked = invert, onCheckedChange = { invert = it })
        }
        Text("Edge Feather: ${(feather * 100).toInt()}%", color = Color(0xFFA0A0AA), fontSize = 11.sp)
        Slider(
            value = feather.coerceIn(0f, 0.6f),
            onValueChange = { feather = it },
            valueRange = 0f..0.6f,
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        if (activeMasks.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeMasks.forEach { m ->
                    SheetActionPill("${m.shape} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val plan = snap.ensureManualPlan()
                            snap.copy(activeEffectsPlan = plan.copy(maskLayers = plan.maskLayers.filterNot { it.id == m.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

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
    var progressPct by remember { mutableIntStateOf(0) }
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
            try {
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
                        val p = snap.ensureManualPlan()
                        snap.copy(activeEffectsPlan = p.copy(cutoutReveals = p.cutoutReveals + cut))
                    }
                    status = if (mode == "person") "Person cutout applied (background removed)" else "Background cutout applied (person removed)"
                } else {
                    status = "Could not detect subject on current frame"
                }
            } catch (e: Throwable) {
                isExtracting = false
                status = "Cutout failed: ${e.message ?: "error"}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Cutout", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            SheetActionPill("Done", accent = StudioCyan, onClick = onDone)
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
                    SheetActionPill("$lbl @ ${String.format(Locale.US, "%.1fs", c.startMs / 1000f)} ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val p = snap.ensureManualPlan()
                            snap.copy(activeEffectsPlan = p.copy(cutoutReveals = p.cutoutReveals.filterNot { it.id == c.id }))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
