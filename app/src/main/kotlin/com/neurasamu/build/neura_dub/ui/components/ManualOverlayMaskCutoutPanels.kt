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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
    onOpenBackgroundTool: () -> Unit = {},
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clips = project.effectiveVideoClips()

    // Resolve the ACTUAL clip under the playhead (not always clip 0!)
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

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = AI Cutout, 1 = Chroma Key
    val plan = project.editState.activeEffectsPlan
    val cutouts = plan?.cutoutReveals.orEmpty()
    var isExtracting by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }

    // Eyedropper frame bitmap for Pro Chroma Key
    var eyedropperBmp by remember(activeClip?.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var pickerNormX by remember(activeClip?.id) { mutableFloatStateOf(0.15f) }
    var pickerNormY by remember(activeClip?.id) { mutableFloatStateOf(0.20f) }
    var pickerBoxSize by remember { mutableStateOf(IntSize(1, 1)) }

    LaunchedEffect(selectedTab, activeClip?.id, currentTimeMs) {
        if (selectedTab == 1 && activeClip != null) {
            val localMs = ((activeClip.trimStartRatio * activeClip.durationMs).toLong() +
                ((currentTimeMs - clipStartGlobalMs).coerceAtLeast(0L) * activeClip.speed).toLong())
                .coerceIn(0L, activeClip.durationMs.coerceAtLeast(0L))
            eyedropperBmp = SubjectCutoutEngine.extractFramePreviewBitmap(context, activeClip, localMs, maxDim = 480)
        }
    }

    fun updateActiveClip(transform: (com.neurasamu.build.neura_dub.model.VideoClipItem) -> com.neurasamu.build.neura_dub.model.VideoClipItem) {
        val targetId = activeClip?.id ?: return
        onUpdateEdit { snap ->
            val list = if (snap.videoClips.isNotEmpty()) snap.videoClips else project.effectiveVideoClips()
            snap.copy(videoClips = list.map { c -> if (c.id == targetId) transform(c) else c })
        }
    }

    fun runCutout(mode: String) {
        val clip = activeClip ?: return
        isExtracting = true
        progressPct = 6
        status = if (clip.isPhoto) {
            if (mode == "person") "Running On-Device Neural Cutout (HD)..." else "Isolating clean background (HD)..."
        } else {
            if (mode == "person") "Tracking subject frame-by-frame (Neural AI)..." else "Extracting clean background frame-by-frame..."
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
                        "Real Neural Cutout applied to clip #${activeClipIdx + 1}! Add BG anytime."
                    } else {
                        "Background isolated on clip #${activeClipIdx + 1}!"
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
            .heightIn(max = 500.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Cutout & Chroma Key", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Clip #${activeClipIdx + 1} · On-Device Neural AI & Pro YCbCr Keyer",
                    color = Color(0xFF9A9AA6),
                    fontSize = 11.sp
                )
            }
            SheetActionPill("Done", accent = StudioCyan, onClick = onDone)
        }

        // Mode Tabs: [AI Cutout]  [Chroma Key]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SheetCategoryPill(
                label = "AI Cutout",
                selected = selectedTab == 0,
                accent = StudioCyan,
                onClick = { selectedTab = 0 }
            )
            SheetCategoryPill(
                label = if (activeClip?.chromaKeyEnabled == true) "Chroma Key • ON" else "Chroma Key",
                selected = selectedTab == 1,
                accent = Color(0xFF4ADE80),
                onClick = { selectedTab = 1 }
            )
        }

        if (selectedTab == 0) {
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
                        text = if (isExtracting) "Processing $progressPct%" else "Cutout Subject",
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
                        text = if (isExtracting) "Please wait..." else "Keep Background",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            if (isExtracting) {
                LinearProgressIndicator(
                    progress = { (progressPct / 100f).coerceIn(0.02f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                    color = StudioCyan,
                    trackColor = Color(0xFF2A2A34)
                )
            }

            if (!status.isNullOrBlank()) {
                Text(status!!, color = StudioCyan, fontSize = 12.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionPill("Add BG (Color / Image)", accent = StudioCyan, onClick = onOpenBackgroundTool)
                if (cutouts.isNotEmpty()) {
                    SheetActionPill("Remove Cutout ×", accent = StudioRose) {
                        onUpdateEdit { snap ->
                            val p = snap.ensureManualPlan()
                            snap.copy(activeEffectsPlan = p.copy(cutoutReveals = emptyList()))
                        }
                        status = "Cutout removed"
                    }
                }
            }
        } else {
            // PRO CHROMA KEY TAB
            val ckEnabled = activeClip?.chromaKeyEnabled ?: false
            val ckColorHex = activeClip?.chromaKeyColorHex ?: 0xFF00FF00L
            val ckStrength = activeClip?.chromaKeyStrength ?: 0.36f
            val ckFeather = activeClip?.chromaKeyFeather ?: 0.22f
            val ckShadow = activeClip?.chromaKeyShadow ?: 0.35f
            val ckSpill = activeClip?.chromaKeySpill ?: 0.55f

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1D1D24))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(ckColorHex.toInt()))
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                    Column {
                        Text("Enable Chroma Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Real-time YCbCr Keyer + Despill", color = Color(0xFF9A9AA6), fontSize = 10.sp)
                    }
                }
                Switch(
                    checked = ckEnabled,
                    onCheckedChange = { on -> updateActiveClip { it.copy(chromaKeyEnabled = on) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Color(0xFF4ADE80))
                )
            }

            // Interactive Frame Eyedropper Picker
            val frameBmp = eyedropperBmp
            if (frameBmp != null) {
                val frameRatio = (frameBmp.width.toFloat() / frameBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.6f, 2.2f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Color Picker — tap or drag on frame to sample background",
                        color = Color(0xFFBDBDC4),
                        fontSize = 11.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(118.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black)
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(118.dp)
                                .aspectRatio(frameRatio)
                                .onSizeChanged { pickerBoxSize = it }
                                .pointerInput(frameBmp) {
                                    detectTapGestures { pos ->
                                        val nx = (pos.x / pickerBoxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (pos.y / pickerBoxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        pickerNormX = nx
                                        pickerNormY = ny
                                        val sampled = ChromaKeyEngine.sampleNormalizedColorHex(frameBmp, nx, ny)
                                        updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyColorHex = sampled) }
                                    }
                                }
                                .pointerInput(frameBmp) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val pos = change.position
                                        val nx = (pos.x / pickerBoxSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (pos.y / pickerBoxSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        pickerNormX = nx
                                        pickerNormY = ny
                                        val sampled = ChromaKeyEngine.sampleNormalizedColorHex(frameBmp, nx, ny)
                                        updateActiveClip { it.copy(chromaKeyEnabled = true, chromaKeyColorHex = sampled) }
                                    }
                                }
                        ) {
                            Image(
                                bitmap = frameBmp.asImageBitmap(),
                                contentDescription = "Chroma Color Picker Frame",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            val cxPx = (pickerNormX * pickerBoxSize.width).roundToInt() - 14
                            val cyPx = (pickerNormY * pickerBoxSize.height).roundToInt() - 14
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(cxPx, cyPx) }
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(ckColorHex.toInt()).copy(alpha = 0.55f))
                                    .border(2.5.dp, Color.White, CircleShape)
                            )
                        }
                    }
                }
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (label, hex) ->
                    val sel = ckColorHex == hex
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                        )
                        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Pro Sliders: Intensity, Edge Feather, Shadow, Spill Suppression
            @Composable
            fun ChromaSliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = Color(0xFFDCDCE2), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text("${(value * 100f).roundToInt()}%", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = value.coerceIn(0f, 1f),
                        onValueChange = onChange,
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth().height(26.dp),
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionPill("Add BG (Color / Image)", accent = StudioCyan, onClick = onOpenBackgroundTool)
                if (ckEnabled) {
                    SheetActionPill("Reset Chroma", accent = StudioRose) {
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
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
