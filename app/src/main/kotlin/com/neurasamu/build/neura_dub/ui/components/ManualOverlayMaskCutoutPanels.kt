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
import androidx.compose.material3.LinearProgressIndicator
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import kotlinx.coroutines.flow.StateFlow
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
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.neurasamu.build.neura_dub.media.ChromaKeyEngine
import kotlin.math.roundToInt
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
        Text(label, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ManualCutoutSheet(
    project: StudioProject,
    currentTimeMs: Long,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    selectedPipClipId: String? = null,
    externalCutoutRunning: Boolean = false,
    externalCutoutPercent: Int = 0,
    onStartBackgroundCutout: ((clipIndex: Int, mode: String, pipClipId: String?) -> Unit)? = null,
    onOpenBackgroundTool: () -> Unit = {},
    isChromaReticleActive: Boolean = false,
    onToggleChromaReticle: (Boolean) -> Unit = {},
    onCompareHoldChanged: (Boolean) -> Unit = {},
    onCancel: () -> Unit = {},
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val targetPip = selectedPipClipId?.let { pid -> project.editState.pipClips.find { it.id == pid } }
    val clips = project.effectiveVideoClips()

    val (activeClipIdx, activeClip, clipStartGlobalMs) = remember(clips, currentTimeMs) {
        var acc = 0L
        var foundIdx = 0
        var foundStart = 0L
        for (i in clips.indices) {
            val dur = clips[i].visibleDurationMs()
            if (currentTimeMs < acc + dur || i == clips.lastIndex) {
                foundIdx = i
                foundStart = acc
                break
            }
            acc += dur
        }
        Triple(foundIdx, clips.getOrNull(foundIdx), foundStart)
    }

    var selectedTab by remember {
        mutableIntStateOf(if ((targetPip?.chromaKeyEnabled ?: activeClip?.chromaKeyEnabled) == true) 1 else 0)
    }
    val plan = project.editState.activeEffectsPlan
    val cutouts = plan?.cutoutReveals.orEmpty()
    var isExtracting by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }

    fun updateActiveClip(transform: (com.neurasamu.build.neura_dub.model.VideoClipItem) -> com.neurasamu.build.neura_dub.model.VideoClipItem) {
        if (targetPip != null) {
            val pid = targetPip.id
            onUpdateEdit { snap ->
                snap.copy(pipClips = snap.pipClips.map { pc ->
                    if (pc.id != pid) pc
                    else {
                        val proxy = com.neurasamu.build.neura_dub.model.VideoClipItem(
                            id = pc.id,
                            uriString = pc.uriString,
                            label = pc.label,
                            durationMs = pc.sourceDurationMs.coerceAtLeast(pc.durationMs),
                            isPhoto = pc.isPhoto,
                            chromaKeyEnabled = pc.chromaKeyEnabled,
                            chromaKeyColorHex = pc.chromaKeyColorHex,
                            chromaKeyStrength = pc.chromaKeyStrength,
                            chromaKeyFeather = pc.chromaKeyFeather,
                            chromaKeyShadow = pc.chromaKeyShadow,
                            chromaKeySpill = pc.chromaKeySpill
                        )
                        val updated = transform(proxy)
                        pc.copy(
                            chromaKeyEnabled = updated.chromaKeyEnabled,
                            chromaKeyColorHex = updated.chromaKeyColorHex,
                            chromaKeyStrength = updated.chromaKeyStrength,
                            chromaKeyFeather = updated.chromaKeyFeather,
                            chromaKeyShadow = updated.chromaKeyShadow,
                            chromaKeySpill = updated.chromaKeySpill
                        )
                    }
                })
            }
            return
        }
        val targetId = activeClip?.id ?: return
        onUpdateEdit { snap ->
            val list = if (snap.videoClips.isNotEmpty()) snap.videoClips else project.effectiveVideoClips()
            snap.copy(videoClips = list.map { c -> if (c.id == targetId) transform(c) else c })
        }
    }

    val effectiveExtracting = isExtracting || externalCutoutRunning
    val effectiveProgressPct = if (externalCutoutRunning) externalCutoutPercent else progressPct

    fun runCutout(mode: String) {
        if (onStartBackgroundCutout != null) {
            onToggleChromaReticle(false)
            onStartBackgroundCutout(activeClipIdx, mode, targetPip?.id)
            status = "Running 10s-chunked cutout in background — first 10s plays as soon as ready!"
            return
        }
        if (targetPip != null) {
            val pip = targetPip
            onToggleChromaReticle(false)
            isExtracting = true
            progressPct = 6
            status = if (pip.isPhoto) {
                if (mode == "person") "Running Offline Neural Cutout on PIP (HD)..." else "Isolating PIP background (HD)..."
            } else {
                if (mode == "person") "Tracking PIP subject frame-by-frame (Offline AI)..." else "Extracting PIP background..."
            }
            scope.launch {
                try {
                    val synthClip = com.neurasamu.build.neura_dub.model.VideoClipItem(
                        id = pip.id,
                        uriString = pip.uriString,
                        label = pip.label,
                        isPhoto = pip.isPhoto,
                        durationMs = pip.sourceDurationMs.coerceAtLeast(pip.durationMs)
                    )
                    val path = SubjectCutoutEngine.extractCleanCutoutToCache(
                        context = context,
                        clip = synthClip,
                        startMs = pip.trimStartMs,
                        durationMs = pip.durationMs.coerceAtLeast(300L),
                        mode = mode,
                        cacheTag = "pip_${pip.id}_${System.currentTimeMillis()}",
                        maxDim = if (pip.isPhoto) 1600 else 960,
                        onProgress = { p -> progressPct = (p * 100f).toInt().coerceIn(1, 100) }
                    )
                    isExtracting = false
                    if (path != null) {
                        val pid = pip.id
                        onUpdateEdit { snap ->
                            snap.copy(pipClips = snap.pipClips.map { pc ->
                                if (pc.id == pid) pc.copy(cutoutPath = path) else pc
                            })
                        }
                        status = if (mode == "person") "Neural Cutout applied to PIP!" else "PIP background isolated!"
                    } else {
                        status = "Could not detect subject clearly."
                    }
                } catch (e: Throwable) {
                    isExtracting = false
                    status = "Cutout error: ${e.message ?: "failed"}"
                }
            }
            return
        }
        val clip = activeClip ?: return
        onToggleChromaReticle(false)
        isExtracting = true
        progressPct = 6
        status = if (clip.isPhoto) {
            if (mode == "person") "Running Offline Neural Cutout (HD)..." else "Isolating background (HD)..."
        } else {
            if (mode == "person") "Tracking subject frame-by-frame (Offline AI)..." else "Extracting background frame-by-frame..."
        }
        scope.launch {
            try {
                val clipVisDur = clip.visibleDurationMs().coerceAtLeast(300L)
                val clipTrimStartMs = (clip.trimStartRatio * clip.durationMs).toLong().coerceAtLeast(0L)
                val path = SubjectCutoutEngine.extractCleanCutoutToCache(
                    context = context,
                    clip = clip,
                    startMs = clipTrimStartMs,
                    durationMs = clipVisDur,
                    mode = mode,
                    cacheTag = "${project.id}_${clip.id}_${System.currentTimeMillis()}",
                    maxDim = if (clip.isPhoto) 2048 else 1080,
                    onProgress = { p -> progressPct = (p * 100f).toInt().coerceIn(1, 100) }
                )
                isExtracting = false
                if (path != null) {
                    val styleToken = if (mode == "person") "clean_person" else "clean_background"
                    val cut = EffectsCutoutRevealItem(
                        id = "cut_${UUID.randomUUID().toString().take(8)}",
                        startMs = clipStartGlobalMs,
                        durationMs = clipVisDur,
                        frameMs = clipTrimStartMs,
                        clipIndex = activeClipIdx,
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
                        val nonClean = p.cutoutReveals.filterNot {
                            (it.revealStyle == "clean_person" || it.revealStyle == "clean_background") &&
                                it.clipIndex == activeClipIdx
                        }
                        snap.copy(activeEffectsPlan = p.copy(cutoutReveals = nonClean + cut))
                    }
                    status = if (mode == "person") {
                        "Neural Cutout applied to Clip #${activeClipIdx + 1}!"
                    } else {
                        "Background isolated on Clip #${activeClipIdx + 1}!"
                    }
                } else {
                    status = "Could not detect subject clearly."
                }
            } catch (e: Throwable) {
                isExtracting = false
                status = "Cutout error: ${e.message ?: "failed"}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 290.dp)
            .background(Color(0xFF141418))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Persistent CapCut-style Top Bar: Left × (Cancel/Revert) · Tabs · Right ✓ (Confirm)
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
                    .clickable {
                        onToggleChromaReticle(false)
                        onCancel()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color.White, modifier = Modifier.size(15.dp))
            }

            // Segmented Mode Switcher: AI Cutout | Chroma Key
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1C1D24))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 0) StudioCyan else Color.Transparent)
                        .clickable {
                            selectedTab = 0
                            onToggleChromaReticle(false)
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        "AI Cutout",
                        color = if (selectedTab == 0) Color.Black else Color(0xFFB5B5C2),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 1) Color(0xFF4ADE80) else Color.Transparent)
                        .clickable {
                            selectedTab = 1
                            onToggleChromaReticle(true)
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        if ((targetPip?.chromaKeyEnabled ?: activeClip?.chromaKeyEnabled) == true) "Chroma • ON" else "Chroma Key",
                        color = if (selectedTab == 1) Color.Black else Color(0xFFB5B5C2),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Hold-to-Compare Original button
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF23242D))
                        .border(1.dp, StudioBorder, CircleShape)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                onCompareHoldChanged(true)
                                waitForUpOrCancellation()
                                onCompareHoldChanged(false)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.CompareBeforeAfter, "Compare", tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(StudioCyan)
                        .clickable {
                            onToggleChromaReticle(false)
                            onDone()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(StudioIcons.CheckMark, "Confirm", tint = StudioBg, modifier = Modifier.size(16.dp))
                }
            }
        }

        if (selectedTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { runCutout("person") },
                    enabled = !effectiveExtracting,
                    modifier = Modifier.weight(1f).height(42.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color.Black)
                ) {
                    Text(
                        text = if (effectiveExtracting) "Cutout $effectiveProgressPct%" else "Cutout Subject",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
                Button(
                    onClick = { runCutout("background") },
                    enabled = !effectiveExtracting,
                    modifier = Modifier.weight(1f).height(42.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF282832), contentColor = Color.White)
                ) {
                    Text(
                        text = if (effectiveExtracting) "Chunking..." else "Keep Background",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }

            if (effectiveExtracting) {
                LinearProgressIndicator(
                    progress = { (effectiveProgressPct / 100f).coerceIn(0.02f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                    color = StudioCyan,
                    trackColor = Color(0xFF2A2A34)
                )
            }

            if (!status.isNullOrBlank()) {
                Text(status!!, color = StudioCyan, fontSize = 11.5.sp)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (targetPip == null) {
                    SheetActionPill("Add BG (Color / Image)", accent = StudioCyan, onClick = onOpenBackgroundTool)
                }
                if (targetPip != null) {
                    if (!targetPip.cutoutPath.isNullOrBlank()) {
                        val pipIdx = project.editState.pipClips.indexOfFirst { it.id == targetPip.id }.coerceAtLeast(0)
                        SheetActionPill("Cutout #${pipIdx + 1} ×", accent = StudioRose) {
                            val pid = targetPip.id
                            onUpdateEdit { snap ->
                                snap.copy(pipClips = snap.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(cutoutPath = null) else pc
                                })
                            }
                            status = "PIP #${pipIdx + 1} cutout removed"
                        }
                    }
                } else {
                    val cutoutClipIndices = cutouts.map { it.clipIndex }.distinct().sorted()
                    cutoutClipIndices.forEach { cIdx ->
                        SheetActionPill("Cutout #${cIdx + 1} ×", accent = StudioRose) {
                            onUpdateEdit { snap ->
                                val p = snap.ensureManualPlan()
                                snap.copy(
                                    activeEffectsPlan = p.copy(
                                        cutoutReveals = p.cutoutReveals.filterNot { it.clipIndex == cIdx }
                                    )
                                )
                            }
                            status = "Clip #${cIdx + 1} cutout removed"
                        }
                    }
                }
            }
        } else {
            val ckEnabled = targetPip?.chromaKeyEnabled ?: (activeClip?.chromaKeyEnabled ?: false)
            val ckColorHex = targetPip?.chromaKeyColorHex ?: (activeClip?.chromaKeyColorHex ?: 0xFF00FF00L)
            val ckStrength = targetPip?.chromaKeyStrength ?: (activeClip?.chromaKeyStrength ?: 0.36f)
            val ckFeather = targetPip?.chromaKeyFeather ?: (activeClip?.chromaKeyFeather ?: 0.22f)
            val ckShadow = targetPip?.chromaKeyShadow ?: (activeClip?.chromaKeyShadow ?: 0.35f)
            val ckSpill = targetPip?.chromaKeySpill ?: (activeClip?.chromaKeySpill ?: 0.55f)

            // Compact Chroma Key Action Bar: [Color Swatch + Pick on Video Reticle] + [ON/OFF Switch]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1D1D24))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(ckColorHex.toInt()))
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isChromaReticleActive) Color(0xFF4ADE80) else Color(0xFF292B36))
                            .border(1.dp, if (isChromaReticleActive) Color(0xFF4ADE80) else StudioBorder, RoundedCornerShape(8.dp))
                            .clickable { onToggleChromaReticle(!isChromaReticleActive) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isChromaReticleActive) "⊕ Reticle Active" else "⊕ Pick on Video",
                            color = if (isChromaReticleActive) Color.Black else Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Switch(
                    checked = ckEnabled,
                    onCheckedChange = { on -> updateActiveClip { it.copy(chromaKeyEnabled = on) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color(0xFF4ADE80))
                )
            }

            // Quick Key Color Presets
            val presets = listOf(
                "Green" to 0xFF00FF00L,
                "Studio G" to 0xFF00B140L,
                "Blue" to 0xFF0047ABL,
                "Black" to 0xFF000000L,
                "White" to 0xFFFFFFFFL
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                presets.forEach { (label, hex) ->
                    val sel = ckColorHex == hex && ckEnabled
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) Color(0xFF28342C) else Color(0xFF1D1D24))
                            .border(1.dp, if (sel) Color(0xFF4ADE80) else StudioBorder, RoundedCornerShape(8.dp))
                            .clickable {
                                updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyColorHex = hex) }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                        )
                        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            @Composable
            fun ChromaSliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = Color(0xFFDCDCE2), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text("${(value * 100f).roundToInt()}%", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = value.coerceIn(0f, 1f),
                        onValueChange = onChange,
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF4ADE80),
                            inactiveTrackColor = Color(0xFF33333D)
                        )
                    )
                }
            }

            ChromaSliderRow("Intensity", ckStrength) { v ->
                updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyStrength = v) }
            }
            ChromaSliderRow("Edge Feather", ckFeather) { v ->
                updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyFeather = v) }
            }
            ChromaSliderRow("Shadow Tolerance", ckShadow) { v ->
                updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyShadow = v) }
            }
            ChromaSliderRow("Spill Suppression (Despill)", ckSpill) { v ->
                updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeySpill = v) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (targetPip == null) {
                    SheetActionPill("Add BG (Color / Image)", accent = StudioCyan, onClick = onOpenBackgroundTool)
                }
                if (targetPip != null) {
                    if (ckEnabled) {
                        val pipIdx = project.editState.pipClips.indexOfFirst { it.id == targetPip.id }.coerceAtLeast(0)
                        SheetActionPill("Chroma #${pipIdx + 1} ×", accent = StudioRose) {
                            updateActiveClip {
                                it.copy(
                                    chromaKeyEnabled = false,
                                    chromaKeyColorHex = 0xFF00FF00L,
                                    chromaKeyStrength = 0.36f,
                                    chromaKeyFeather = 0.22f,
                                    chromaKeyShadow = 0.35f,
                                    chromaKeySpill = 0.55f
                                )
                            }
                            onToggleChromaReticle(false)
                            status = "PIP #${pipIdx + 1} chroma removed"
                        }
                    }
                } else {
                    val chromaClips = clips.mapIndexedNotNull { idx, c -> if (c.chromaKeyEnabled) idx to c.id else null }
                    chromaClips.forEach { (cIdx, cid) ->
                        SheetActionPill("Chroma #${cIdx + 1} ×", accent = StudioRose) {
                            onUpdateEdit { snap ->
                                val list = if (snap.videoClips.isNotEmpty()) snap.videoClips else project.effectiveVideoClips()
                                snap.copy(videoClips = list.map { c ->
                                    if (c.id == cid) {
                                        c.copy(
                                            chromaKeyEnabled = false,
                                            chromaKeyColorHex = 0xFF00FF00L,
                                            chromaKeyStrength = 0.36f,
                                            chromaKeyFeather = 0.22f,
                                            chromaKeyShadow = 0.35f,
                                            chromaKeySpill = 0.55f
                                        )
                                    } else c
                                })
                            }
                            if (cid == activeClip?.id) onToggleChromaReticle(false)
                            status = "Clip #${cIdx + 1} chroma removed"
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/**
 * CapCut/InShot-style Live On-Preview Draggable Chroma Key Crosshair Reticle (+).
 * Draws directly on top of the live video stage so dragging samples exact screen pixels in real time
 * for both Main Video Chroma Key and PIP Chroma Key!
 */
@Composable
fun ChromaKeyReticleStageOverlay(
    sourceUriOrPath: String?,
    isPhoto: Boolean,
    sourceDurationMs: Long,
    trimStartRatio: Float,
    sampleTimeMs: Long,
    sampledColorHex: Long,
    badgeLabel: String = "Drag reticle on screen color",
    onSampleColorHex: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    var normX by remember(sourceUriOrPath) { mutableFloatStateOf(0.25f) }
    var normY by remember(sourceUriOrPath) { mutableFloatStateOf(0.32f) }
    var frameBmp by remember(sourceUriOrPath, sampleTimeMs / 400L) { mutableStateOf<android.graphics.Bitmap?>(null) }

    LaunchedEffect(sourceUriOrPath, isPhoto, sampleTimeMs / 400L) {
        if (sourceUriOrPath.isNullOrBlank()) return@LaunchedEffect
        val tempClip = com.neurasamu.build.neura_dub.model.VideoClipItem(
            id = "reticle_sample",
            label = "reticle_sample",
            uriString = sourceUriOrPath,
            isPhoto = isPhoto,
            durationMs = sourceDurationMs.coerceAtLeast(1000L),
            trimStartRatio = trimStartRatio
        )
        val localMs = ((trimStartRatio * sourceDurationMs).toLong() + sampleTimeMs)
            .coerceIn(0L, sourceDurationMs.coerceAtLeast(100L))
        frameBmp = SubjectCutoutEngine.extractFramePreviewBitmap(context, tempClip, localMs, maxDim = 420)
    }

    fun pickAt(px: Float, py: Float) {
        val nx = (px / boxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
        val ny = (py / boxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
        normX = nx
        normY = ny
        val bmp = frameBmp
        if (bmp != null && !bmp.isRecycled) {
            val hex = ChromaKeyEngine.sampleNormalizedColorHex(bmp, nx, ny)
            onSampleColorHex(hex)
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .pointerInput(frameBmp, boxSize) {
                detectTapGestures { pos -> pickAt(pos.x, pos.y) }
            }
            .pointerInput(frameBmp, boxSize) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pickAt(change.position.x, change.position.y)
                }
            }
    ) {
        // Top live color pill + Done button
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xD912131A))
                .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(sampledColorHex.toInt()))
                    .border(1.5.dp, Color.White, CircleShape)
            )
            Text(
                text = badgeLabel,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "×",
                color = Color(0xFF4ADE80),
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 4.dp)
            )
        }

        // Precision Draggable Crosshair Reticle Ring (+) with Outer Sampled Color Halo
        val reticleSizeDp = 52.dp
        val halfPx = with(androidx.compose.ui.platform.LocalDensity.current) { (reticleSizeDp / 2).roundToPx() }
        val cx = (normX * boxSize.width).roundToInt() - halfPx
        val cy = (normY * boxSize.height).roundToInt() - halfPx

        Box(
            modifier = Modifier
                .offset { IntOffset(cx, cy) }
                .size(reticleSizeDp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.45f
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                drawCircle(
                    color = Color(sampledColorHex.toInt()),
                    radius = r,
                    center = center,
                    style = Stroke(width = 6.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = r + 3.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = r - 3.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                val arm = 8.dp.toPx()
                drawLine(Color.White, Offset(center.x - arm, center.y), Offset(center.x + arm, center.y), strokeWidth = 1.8.dp.toPx())
                drawLine(Color.White, Offset(center.x, center.y - arm), Offset(center.x, center.y + arm), strokeWidth = 1.8.dp.toPx())
            }
        }
    }
}
