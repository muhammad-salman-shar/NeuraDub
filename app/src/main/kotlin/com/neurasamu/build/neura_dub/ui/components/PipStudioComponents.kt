package com.neurasamu.build.neura_dub.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.PipLayerRenderer
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class PipDragMode {
    NONE, MOVE, RESIZE_ROTATE
}

private enum class PipSubPanel {
    NONE, EDIT, BLEND, CHROMA, DURATION, FILTER, VOLUME, ANIMATION, CROP, CUTOUT, MASK, SPEED
}

/**
 * Interactive InShot-style PIP Stage Overlay:
 * - Renders all active PIP clips cleanly in normal preview AND edit mode.
 * - In PIP edit mode: white selection frame, 4 corner buttons (Red X delete, Edit pencil, Flip <|>, Resize/Rotate ⤢),
 *   1-finger move with magnetic green center snap guides, and 2-finger pinch/rotate.
 */
@Composable
fun InteractivePipStageOverlay(
    pipClips: List<PipClipItem>,
    currentTimeMsState: StateFlow<Long>,
    isPipToolMode: Boolean,
    selectedPipId: String?,
    onSelectPip: (String?) -> Unit,
    onOpenEditSubPanel: () -> Unit,
    onDeletePip: (String) -> Unit,
    onUpdatePip: (String, (PipClipItem) -> PipClipItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (pipClips.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    val pipVideoFrameTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveTimeState.longValue = t }
    }
    // Real-time background IO video frame decoder for active video PIPs (zero UI-thread jank!)
    val hasVideoPips = remember(pipClips) { pipClips.any { !it.isPhoto } }
    LaunchedEffect(hasVideoPips, pipClips, currentTimeMsState) {
        if (!hasVideoPips) return@LaunchedEffect
        var lastDecodedBucket = -1L
        currentTimeMsState.collect { tMs ->
            val bucket = tMs / 40L
            if (bucket == lastDecodedBucket) return@collect
            lastDecodedBucket = bucket
            val activeVideoPips = pipClips.filter {
                !it.isPhoto && it.cutoutPath.isNullOrBlank() && tMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
            }
            if (activeVideoPips.isNotEmpty()) {
                val decodedAny = withContext(Dispatchers.IO) {
                    var changed = false
                    for (pc in activeVideoPips) {
                        if (PipLayerRenderer.prefetchVideoPipFrameIo(context, pc, tMs)) {
                            changed = true
                        }
                    }
                    changed
                }
                if (decodedAny) {
                    pipVideoFrameTick.intValue++
                }
            }
        }
    }

    val latestClips by rememberUpdatedState(pipClips)
    val latestSelectedId by rememberUpdatedState(selectedPipId)
    val latestOnSelect by rememberUpdatedState(onSelectPip)
    val latestOnEdit by rememberUpdatedState(onOpenEditSubPanel)
    val latestOnDelete by rememberUpdatedState(onDeletePip)
    val latestOnUpdate by rememberUpdatedState(onUpdatePip)

    var showSnapH by remember { mutableStateOf(false) }
    var showSnapV by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val handleR = with(density) { 12.dp.toPx() }
        val hitR = with(density) { 26.dp.toPx() }
        val borderStroke = with(density) { 1.6.dp.toPx() }

        val gestureMod = if (isPipToolMode || selectedPipId != null) {
            Modifier.pointerInput(stageW, stageH) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val tNow = currentTimeMsState.value
                    val activeList = latestClips.filter {
                        tNow in it.startTimeMs..(it.startTimeMs + it.durationMs)
                    }
                    if (activeList.isEmpty()) return@awaitEachGesture

                    val rawSel = activeList.find { it.id == latestSelectedId } ?: activeList.last()
                    val sel = UniversalKeyframeEngine.resolvePipClipAt(rawSel, tNow)
                    val (bw, bh) = PipLayerRenderer.computePipBoxSizePx(sel, stageW, stageH)
                    val cx = sel.x * stageW
                    val cy = sel.y * stageH
                    val rad = Math.toRadians(sel.rotationDeg.toDouble())
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    fun corner(lx: Float, ly: Float) = Offset(cx + lx * cosA - ly * sinA, cy + lx * sinA + ly * cosA)

                    val tl = corner(-bw * 0.5f, -bh * 0.5f)
                    val tr = corner(bw * 0.5f, -bh * 0.5f)
                    val bl = corner(-bw * 0.5f, bh * 0.5f)
                    val br = corner(bw * 0.5f, bh * 0.5f)

                    // Check 4 corner buttons first (only when selection chrome is visible)
                    if (isPipToolMode) {
                        if (hypot(downPos.x - tl.x, downPos.y - tl.y) <= hitR) {
                            latestOnDelete(sel.id)
                            down.consume()
                            return@awaitEachGesture
                        }
                        if (hypot(downPos.x - tr.x, downPos.y - tr.y) <= hitR) {
                            latestOnSelect(sel.id)
                            latestOnEdit()
                            down.consume()
                            return@awaitEachGesture
                        }
                        if (hypot(downPos.x - bl.x, downPos.y - bl.y) <= hitR) {
                            latestOnSelect(sel.id)
                            latestOnUpdate(sel.id) { it.copy(flipHorizontal = !it.flipHorizontal) }
                            down.consume()
                            return@awaitEachGesture
                        }
                    }

                    var dragMode = PipDragMode.NONE
                    var targetClipId = sel.id
                    var startHandleDist = 1f
                    var startHandleAngle = 0f
                    var startWidthFrac = sel.widthFrac
                    var startRot = sel.rotationDeg

                    if (isPipToolMode && hypot(downPos.x - br.x, downPos.y - br.y) <= hitR) {
                        dragMode = PipDragMode.RESIZE_ROTATE
                        startHandleDist = hypot(downPos.x - cx, downPos.y - cy).coerceAtLeast(16f)
                        startHandleAngle = Math.toDegrees(atan2((downPos.y - cy).toDouble(), (downPos.x - cx).toDouble())).toFloat()
                        startWidthFrac = sel.widthFrac
                        startRot = sel.rotationDeg
                    } else {
                        // Hit-test active PIP clips using KEYFRAME-RESOLVED coordinates!
                        var hitClip: PipClipItem? = null
                        for (rawCand in activeList.asReversed()) {
                            val cand = UniversalKeyframeEngine.resolvePipClipAt(rawCand, tNow)
                            val (cw, ch) = PipLayerRenderer.computePipBoxSizePx(cand, stageW, stageH)
                            val ccx = cand.x * stageW
                            val ccy = cand.y * stageH
                            val cr = Math.toRadians((-cand.rotationDeg).toDouble())
                            val dx = downPos.x - ccx
                            val dy = downPos.y - ccy
                            val lx = dx * cos(cr).toFloat() - dy * sin(cr).toFloat()
                            val ly = dx * sin(cr).toFloat() + dy * cos(cr).toFloat()
                            if (abs(lx) <= cw * 0.56f && abs(ly) <= ch * 0.56f) {
                                hitClip = cand
                                break
                            }
                        }
                        if (hitClip != null) {
                            targetClipId = hitClip.id
                            latestOnSelect(hitClip.id)
                            dragMode = PipDragMode.MOVE
                        } else {
                            // Anywhere-on-Preview Drag: if a PIP is selected/active, hold & drag ANYWHERE on stage to move/zoom it!
                            targetClipId = sel.id
                            latestOnSelect(sel.id)
                            dragMode = PipDragMode.MOVE
                        }
                    }

                    if (dragMode == PipDragMode.NONE) return@awaitEachGesture

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()

                            if (pressed.size >= 2) {
                                showSnapH = false
                                showSnapV = false
                                latestOnUpdate(targetClipId) { prev ->
                                    prev.copy(
                                        x = (prev.x + pan.x / stageW).coerceIn(-0.55f, 1.55f),
                                        y = (prev.y + pan.y / stageH).coerceIn(-0.55f, 1.55f),
                                        widthFrac = (prev.widthFrac * zoom).coerceIn(0.10f, 2.20f),
                                        rotationDeg = (prev.rotationDeg + rot) % 360f
                                    )
                                }
                            } else if (dragMode == PipDragMode.RESIZE_ROTATE) {
                                val p = pressed.first().position
                                val curDist = hypot(p.x - cx, p.y - cy).coerceAtLeast(16f)
                                val curAngle = Math.toDegrees(atan2((p.y - cy).toDouble(), (p.x - cx).toDouble())).toFloat()
                                val scaleRatio = curDist / startHandleDist
                                val nextWidth = (startWidthFrac * scaleRatio).coerceIn(0.10f, 2.20f)
                                var nextRot = (startRot + (curAngle - startHandleAngle)) % 360f
                                if (abs(nextRot) < 4f) nextRot = 0f
                                latestOnUpdate(targetClipId) { prev ->
                                    prev.copy(widthFrac = nextWidth, rotationDeg = nextRot)
                                }
                            } else if (dragMode == PipDragMode.MOVE && pan != Offset.Zero) {
                                latestOnUpdate(targetClipId) { prev ->
                                    var nx = (prev.x + pan.x / stageW).coerceIn(-0.55f, 1.55f)
                                    var ny = (prev.y + pan.y / stageH).coerceIn(-0.55f, 1.55f)
                                    val snapV = abs(nx - 0.5f) < 0.020f
                                    val snapH = abs(ny - 0.5f) < 0.020f
                                    if (snapV) nx = 0.5f
                                    if (snapH) ny = 0.5f
                                    showSnapV = snapV
                                    showSnapH = snapH
                                    prev.copy(x = nx, y = ny)
                                }
                            }
                            pressed.forEach { it.consume() }
                        }
                    } finally {
                        showSnapH = false
                        showSnapV = false
                    }
                }
            }
        } else {
            Modifier
        }

        Canvas(modifier = Modifier.fillMaxSize().then(gestureMod)) {
            val frameTick = pipVideoFrameTick.intValue
            if (frameTick < 0) Unit
            // 1. Draw all active PIP clips using exact shared export renderer (non-blocking cached video frames)
            drawIntoCanvas { canvas ->
                try {
                    PipLayerRenderer.drawPipClips(
                        canvas = canvas.nativeCanvas,
                        context = context,
                        pipClips = pipClips,
                        globalTimeMs = liveTimeState.longValue,
                        stageW = size.width,
                        stageH = size.height,
                        preferCachedVideoOnly = true
                    )
                } catch (_: Throwable) {}
            }

            // 2. Green magnetic center snap guides while moving
            if (isPipToolMode && showSnapV) {
                drawLine(StudioGreen, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
            }
            if (isPipToolMode && showSnapH) {
                drawLine(StudioGreen, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 2f)
            }

            // 3. InShot-style white border + 4 corner handles for selected PIP (computed in draw phase!)
            val drawTimeMs = liveTimeState.longValue
            val selectedClip = if (isPipToolMode) {
                (pipClips.find { it.id == selectedPipId && drawTimeMs in it.startTimeMs..(it.startTimeMs + it.durationMs) }
                    ?: pipClips.lastOrNull { drawTimeMs in it.startTimeMs..(it.startTimeMs + it.durationMs) })
                    ?.let { UniversalKeyframeEngine.resolvePipClipAt(it, drawTimeMs) }
            } else null
            if (isPipToolMode && selectedClip != null) {
                val (bw, bh) = PipLayerRenderer.computePipBoxSizePx(selectedClip, size.width, size.height)
                val cx = selectedClip.x * size.width
                val cy = selectedClip.y * size.height

                withTransform({
                    translate(cx, cy)
                    rotate(selectedClip.rotationDeg, Offset.Zero)
                }) {
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(-bw * 0.5f, -bh * 0.5f),
                        size = Size(bw, bh),
                        style = Stroke(width = borderStroke)
                    )
                }

                val rad = Math.toRadians(selectedClip.rotationDeg.toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                fun corner(lx: Float, ly: Float) = Offset(cx + lx * cosA - ly * sinA, cy + lx * sinA + ly * cosA)

                val tl = corner(-bw * 0.5f, -bh * 0.5f)
                val tr = corner(bw * 0.5f, -bh * 0.5f)
                val bl = corner(-bw * 0.5f, bh * 0.5f)
                val br = corner(bw * 0.5f, bh * 0.5f)

                // Top-Left: Red X Delete
                drawCircle(Color(0xFFE53935), radius = handleR, center = tl)
                drawLine(Color.White, Offset(tl.x - 5f, tl.y - 5f), Offset(tl.x + 5f, tl.y + 5f), 2.5f, StrokeCap.Round)
                drawLine(Color.White, Offset(tl.x + 5f, tl.y - 5f), Offset(tl.x - 5f, tl.y + 5f), 2.5f, StrokeCap.Round)

                // Top-Right: White Edit Circle
                drawCircle(Color.White, radius = handleR, center = tr)
                drawLine(Color.Black, Offset(tr.x - 4.5f, tr.y + 4.5f), Offset(tr.x + 4.5f, tr.y - 4.5f), 2.5f, StrokeCap.Round)
                drawCircle(Color.Black, radius = 1.6f, center = Offset(tr.x - 5f, tr.y + 5f))

                // Bottom-Left: Flip <|>
                drawCircle(Color.White, radius = handleR, center = bl)
                drawLine(Color.Black, Offset(bl.x, bl.y - 5.5f), Offset(bl.x, bl.y + 5.5f), 2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(bl.x - 6f, bl.y), Offset(bl.x - 2.5f, bl.y - 3.5f), 2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(bl.x - 6f, bl.y), Offset(bl.x - 2.5f, bl.y + 3.5f), 2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(bl.x + 6f, bl.y), Offset(bl.x + 2.5f, bl.y - 3.5f), 2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(bl.x + 6f, bl.y), Offset(bl.x + 2.5f, bl.y + 3.5f), 2f, StrokeCap.Round)

                // Bottom-Right: Resize / Rotate ⤢
                drawCircle(Color.White, radius = handleR, center = br)
                drawLine(Color.Black, Offset(br.x - 5f, br.y - 5f), Offset(br.x + 5f, br.y + 5f), 2.4f, StrokeCap.Round)
                drawLine(Color.Black, Offset(br.x - 5f, br.y - 5f), Offset(br.x - 1f, br.y - 5f), 2.2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(br.x - 5f, br.y - 5f), Offset(br.x - 5f, br.y - 1f), 2.2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(br.x + 5f, br.y + 5f), Offset(br.x + 1f, br.y + 5f), 2.2f, StrokeCap.Round)
                drawLine(Color.Black, Offset(br.x + 5f, br.y + 5f), Offset(br.x + 5f, br.y + 1f), 2.2f, StrokeCap.Round)
            }
        }
    }
}

/**
 * Clean InShot-style PIP Bottom Toolbar (Basics Only):
 * +PIP, Edit, Duration, Split, Delete, Filter, Volume, Animation, Crop, Cutout, Mask, Speed, Replace, Duplicate
 */
@Composable
fun PipToolBottomPanel(
    state: EditSnapshot,
    currentTimeMs: Long,
    totalDurationMs: Long,
    selectedPipId: String?,
    openEditTrigger: Int = 0,
    onSelectPip: (String?) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pipClips = state.pipClips
    val selectedPip = pipClips.find { it.id == selectedPipId } ?: pipClips.lastOrNull()

    var subPanel by remember { mutableStateOf(PipSubPanel.NONE) }
    var replaceMode by remember { mutableStateOf(false) }
    var isCutoutRunning by remember { mutableStateOf(false) }
    var cutoutPct by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openEditTrigger) {
        if (openEditTrigger > 0 && selectedPip != null) {
            subPanel = PipSubPanel.EDIT
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    PipLayerRenderer.importPipMedia(context, uri)
                }
                if (imported != null) {
                    val aspect = (imported.width.toFloat() / imported.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 3.5f)
                    if (replaceMode && selectedPip != null) {
                        replaceMode = false
                        val targetId = selectedPip.id
                        onUpdateEdit { s ->
                            s.copy(pipClips = s.pipClips.map { c ->
                                if (c.id == targetId) {
                                    c.copy(
                                        uriString = imported.localPathOrUri,
                                        isPhoto = imported.isPhoto,
                                        label = imported.label,
                                        aspectRatio = aspect,
                                        sourceDurationMs = imported.durationMs,
                                        cutoutPath = null
                                    )
                                } else c
                            })
                        }
                        statusMsg = "Replaced PIP media"
                    } else {
                        val start = currentTimeMs.coerceIn(0L, (totalDurationMs - 300L).coerceAtLeast(0L))
                        val dur = imported.durationMs.coerceIn(500L, (totalDurationMs - start).coerceAtLeast(500L))
                        val newPip = PipClipItem(
                            id = "pip_${UUID.randomUUID().toString().take(8)}",
                            uriString = imported.localPathOrUri,
                            isPhoto = imported.isPhoto,
                            label = imported.label,
                            startTimeMs = start,
                            durationMs = dur,
                            sourceDurationMs = imported.durationMs,
                            aspectRatio = aspect
                        )
                        onUpdateEdit { s -> s.copy(pipClips = s.pipClips + newPip) }
                        onSelectPip(newPip.id)
                        statusMsg = null
                    }
                } else {
                    statusMsg = "Could not load selected media"
                }
            }
        } else {
            replaceMode = false
        }
    }

    fun updateSelected(transform: (PipClipItem) -> PipClipItem) {
        val id = selectedPip?.id ?: return
        onUpdateEdit { s ->
            s.copy(pipClips = s.pipClips.map { if (it.id == id) transform(it) else it })
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Optional inline sub-editor drawer for Edit / Duration / Filter / Volume / Animation / Crop / Cutout / Mask / Speed
        if (selectedPip != null && subPanel != PipSubPanel.NONE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF22222A))
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PIP · ${subPanel.name.lowercase().replaceFirstChar { it.uppercase() }}",
                        color = StudioCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Close",
                        color = Color(0xFFB8B8C4),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { subPanel = PipSubPanel.NONE }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                when (subPanel) {
                    PipSubPanel.EDIT -> {
                        Text("Opacity: ${(selectedPip.opacity * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.opacity.coerceIn(0.05f, 1f),
                            onValueChange = { v -> updateSelected { it.copy(opacity = v) } },
                            valueRange = 0.05f..1f,
                            modifier = Modifier.height(24.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                        Text("Round Corners: ${(selectedPip.cornerRadius * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.cornerRadius.coerceIn(0f, 0.5f),
                            onValueChange = { v -> updateSelected { it.copy(cornerRadius = v) } },
                            valueRange = 0f..0.5f,
                            modifier = Modifier.height(24.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Border:", color = Color(0xFFA0A0AC), fontSize = 11.sp)
                            listOf(0f to "Off", 2f to "Thin", 4f to "Med", 7f to "Bold").forEach { (bw, lbl) ->
                                PipChip(lbl, abs(selectedPip.borderWidthDp - bw) < 0.5f) {
                                    updateSelected { it.copy(borderWidthDp = bw) }
                                }
                            }
                            listOf(0xFFFFFFFFL, 0xFF00E5FFL, 0xFF000000L, 0xFFFF4081L, 0xFFFFD54FL).forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex.toInt()))
                                        .border(
                                            if (selectedPip.borderColorHex == hex) 2.dp else 1.dp,
                                            if (selectedPip.borderColorHex == hex) StudioCyan else StudioBorder,
                                            CircleShape
                                        )
                                        .clickable {
                                            updateSelected {
                                                it.copy(
                                                    borderColorHex = hex,
                                                    borderWidthDp = if (it.borderWidthDp <= 0.1f) 3f else it.borderWidthDp
                                                )
                                            }
                                        }
                                )
                            }
                        }
                    }

                    PipSubPanel.DURATION -> {
                        val maxDur = (totalDurationMs - selectedPip.startTimeMs).coerceAtLeast(500L).coerceAtMost(30_000L)
                        Text(
                            "Duration: ${String.format(Locale.US, "%.1fs", selectedPip.durationMs / 1000f)}",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                        Slider(
                            value = selectedPip.durationMs.toFloat().coerceIn(300f, maxDur.toFloat()),
                            onValueChange = { v -> updateSelected { it.copy(durationMs = v.toLong().coerceIn(300L, maxDur)) } },
                            valueRange = 300f..maxDur.toFloat().coerceAtLeast(400f),
                            modifier = Modifier.height(26.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                    }

                    PipSubPanel.FILTER -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "original" to "Original", "vivid" to "Vivid", "warm" to "Warm",
                                "cool" to "Cool", "bw" to "B&W", "vintage" to "Vintage",
                                "cinema" to "Cinema", "punch" to "Punch"
                            ).forEach { (id, lbl) ->
                                PipChip(lbl, selectedPip.filterPresetId == id) {
                                    updateSelected { it.copy(filterPresetId = id) }
                                }
                            }
                        }
                    }

                    PipSubPanel.VOLUME -> {
                        Text("PIP Volume: ${(selectedPip.volume * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.volume.coerceIn(0f, 2f),
                            onValueChange = { v -> updateSelected { it.copy(volume = v) } },
                            valueRange = 0f..2f,
                            modifier = Modifier.height(26.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                    }

                    PipSubPanel.ANIMATION -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("In:", color = Color(0xFFA0A0AC), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                            listOf(
                                "none" to "None", "fade" to "Fade", "zoom_in" to "Zoom",
                                "pop" to "Pop", "slide_left" to "Slide L", "slide_right" to "Slide R", "slide_up" to "Slide Up"
                            ).forEach { (id, lbl) ->
                                PipChip(lbl, selectedPip.animationIn == id) {
                                    updateSelected { it.copy(animationIn = id) }
                                }
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Out:", color = Color(0xFFA0A0AC), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                            listOf(
                                "none" to "None", "fade" to "Fade", "zoom_out" to "Zoom Out",
                                "slide_left" to "Slide L", "slide_right" to "Slide R"
                            ).forEach { (id, lbl) ->
                                PipChip(lbl, selectedPip.animationOut == id) {
                                    updateSelected { it.copy(animationOut = id) }
                                }
                            }
                        }
                    }

                    PipSubPanel.CROP -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "free" to "Full", "1_1" to "1:1", "4_5" to "4:5",
                                "9_16" to "9:16", "16_9" to "16:9", "3_4" to "3:4", "4_3" to "4:3"
                            ).forEach { (pid, lbl) ->
                                PipChip(lbl, false) {
                                    if (pid == "free") {
                                        updateSelected { it.copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f) }
                                    } else {
                                        val box = computeCenteredCropForPreset(pid, selectedPip.aspectRatio)
                                        updateSelected {
                                            it.copy(cropLeft = box[0], cropTop = box[1], cropRight = box[2], cropBottom = box[3])
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PipSubPanel.CUTOUT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCutoutRunning) Color(0xFF2B3540) else StudioCyan)
                                    .clickable(enabled = !isCutoutRunning) {
                                        isCutoutRunning = true
                                        cutoutPct = 8
                                        val targetId = selectedPip.id
                                        val fakeClip = VideoClipItem(
                                            id = targetId,
                                            uriString = selectedPip.uriString,
                                            label = selectedPip.label,
                                            durationMs = selectedPip.sourceDurationMs.coerceAtLeast(1000L),
                                            isPhoto = selectedPip.isPhoto
                                        )
                                        scope.launch {
                                            val cutPath = SubjectCutoutEngine.extractCleanCutoutToCache(
                                                context = context,
                                                clip = fakeClip,
                                                startMs = selectedPip.trimStartMs,
                                                durationMs = selectedPip.durationMs,
                                                mode = "person",
                                                cacheTag = "pip_${targetId}_${System.currentTimeMillis()}",
                                                maxDim = if (selectedPip.isPhoto) 1440 else 720,
                                                onProgress = { p -> cutoutPct = (p * 100f).toInt().coerceIn(1, 100) }
                                            )
                                            isCutoutRunning = false
                                            if (cutPath != null) {
                                                onUpdateEdit { s ->
                                                    s.copy(pipClips = s.pipClips.map { c ->
                                                        if (c.id == targetId) c.copy(cutoutPath = cutPath) else c
                                                    })
                                                }
                                                statusMsg = "PIP cutout applied!"
                                            } else {
                                                statusMsg = "Could not detect subject in PIP"
                                            }
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isCutoutRunning) "Cutting $cutoutPct%..." else "Auto Cutout Subject",
                                    color = if (isCutoutRunning) StudioCyan else Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!selectedPip.cutoutPath.isNullOrBlank()) {
                                PipChip("Reset", false) {
                                    updateSelected { it.copy(cutoutPath = null) }
                                }
                            }
                        }
                        if (isCutoutRunning) {
                            LinearProgressIndicator(
                                progress = { (cutoutPct / 100f).coerceIn(0.05f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                color = StudioCyan
                            )
                        }
                    }

                    PipSubPanel.MASK -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "none" to "None", "circle" to "Circle", "rect" to "Rect",
                                "heart" to "Heart", "pill" to "Pill", "teardrop" to "Drop",
                                "triangle" to "Triangle", "star" to "Star"
                            ).forEach { (sid, lbl) ->
                                PipChip(lbl, selectedPip.maskShape == sid) {
                                    updateSelected { it.copy(maskShape = sid) }
                                }
                            }
                        }
                        if (selectedPip.maskShape != "none") {
                            Slider(
                                value = selectedPip.maskFeather.coerceIn(0f, 1f),
                                onValueChange = { v -> updateSelected { it.copy(maskFeather = v) } },
                                valueRange = 0f..1f,
                                modifier = Modifier.height(24.dp),
                                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                            )
                        }
                    }

                    PipSubPanel.SPEED -> {
                        Text(
                            "Speed: ${String.format(Locale.US, "%.2fx", selectedPip.speed)}",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                        Slider(
                            value = selectedPip.speed.coerceIn(0.5f, 2.0f),
                            onValueChange = { v -> updateSelected { it.copy(speed = v) } },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier.height(26.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                    }

                    PipSubPanel.BLEND -> {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "normal" to "Normal",
                                "screen" to "Screen",
                                "multiply" to "Multiply",
                                "overlay" to "Overlay",
                                "add" to "Add",
                                "lighten" to "Lighten",
                                "darken" to "Darken"
                            ).forEach { (id, lbl) ->
                                PipChip(lbl, selectedPip.blendMode.equals(id, ignoreCase = true)) {
                                    updateSelected { it.copy(blendMode = id) }
                                }
                            }
                        }
                        Text("Opacity: ${(selectedPip.opacity * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.opacity.coerceIn(0.05f, 1f),
                            onValueChange = { v -> updateSelected { it.copy(opacity = v) } },
                            valueRange = 0.05f..1f,
                            modifier = Modifier.height(24.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                    }

                    PipSubPanel.CHROMA -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PipChip(if (selectedPip.chromaKeyEnabled) "ON" else "OFF", selectedPip.chromaKeyEnabled) {
                                updateSelected { it.copy(chromaKeyEnabled = !it.chromaKeyEnabled) }
                            }
                            listOf(
                                "Green" to 0xFF00FF00L,
                                "Studio G" to 0xFF00B140L,
                                "Blue" to 0xFF0047ABL,
                                "Black" to 0xFF000000L,
                                "White" to 0xFFFFFFFFL
                            ).forEach { (lbl, hex) ->
                                PipChip(lbl, selectedPip.chromaKeyEnabled && selectedPip.chromaKeyColorHex == hex) {
                                    updateSelected { it.copy(chromaKeyEnabled = true, chromaKeyColorHex = hex) }
                                }
                            }
                        }
                        Text("Intensity: ${(selectedPip.chromaKeyStrength * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.chromaKeyStrength.coerceIn(0f, 1f),
                            onValueChange = { v -> updateSelected { it.copy(chromaKeyEnabled = true, chromaKeyStrength = v) } },
                            valueRange = 0f..1f,
                            modifier = Modifier.height(22.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioGreen, activeTrackColor = StudioGreen)
                        )
                        Text("Feather: ${(selectedPip.chromaKeyFeather * 100).toInt()}%  ·  Spill: ${(selectedPip.chromaKeySpill * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = selectedPip.chromaKeyFeather.coerceIn(0f, 1f),
                                onValueChange = { v -> updateSelected { it.copy(chromaKeyEnabled = true, chromaKeyFeather = v) } },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f).height(22.dp),
                                colors = SliderDefaults.colors(thumbColor = StudioGreen, activeTrackColor = StudioGreen)
                            )
                            Slider(
                                value = selectedPip.chromaKeySpill.coerceIn(0f, 1f),
                                onValueChange = { v -> updateSelected { it.copy(chromaKeyEnabled = true, chromaKeySpill = v) } },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f).height(22.dp),
                                colors = SliderDefaults.colors(thumbColor = StudioGreen, activeTrackColor = StudioGreen)
                            )
                        }
                    }

                    else -> {}
                }
            }
        }

        if (!statusMsg.isNullOrBlank()) {
            Text(statusMsg!!, color = StudioCyan, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 4.dp))
        }

        // Main InShot-style PIP Action Strip: [X] [Scrollable Clean Basic Tools] [✓]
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
                Icon(StudioIcons.CloseCross, "Cancel", tint = Color(0xFFB5B5B5), modifier = Modifier.size(17.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasSel = selectedPip != null
                val canSplit = selectedPip != null && selectedPip.durationMs >= 600L

                PipActionTile("+ PIP", StudioIcons.LayersPip, StudioCyan, enabled = true) {
                    replaceMode = false
                    mediaPicker.launch(arrayOf("image/*", "video/*"))
                }
                PipActionTile("Edit", StudioIcons.EditPencil, if (subPanel == PipSubPanel.EDIT) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.EDIT) PipSubPanel.NONE else PipSubPanel.EDIT
                }
                PipActionTile("Blend", StudioIcons.LayersPip, if (subPanel == PipSubPanel.BLEND) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.BLEND) PipSubPanel.NONE else PipSubPanel.BLEND
                }
                PipActionTile("Chroma", StudioIcons.SparklesMagic, if (subPanel == PipSubPanel.CHROMA || selectedPip?.chromaKeyEnabled == true) StudioGreen else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.CHROMA) PipSubPanel.NONE else PipSubPanel.CHROMA
                }
                PipActionTile("Duration", StudioIcons.SpeedGauge, if (subPanel == PipSubPanel.DURATION) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.DURATION) PipSubPanel.NONE else PipSubPanel.DURATION
                }
                PipActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit) {
                    val src = selectedPip ?: return@PipActionTile
                    val splitAt = if (currentTimeMs > src.startTimeMs + 250L && currentTimeMs < src.startTimeMs + src.durationMs - 250L) {
                        currentTimeMs
                    } else {
                        src.startTimeMs + (src.durationMs / 2L)
                    }
                    val leftDur = (splitAt - src.startTimeMs).coerceAtLeast(250L)
                    val rightDur = (src.startTimeMs + src.durationMs - splitAt).coerceAtLeast(250L)
                    val left = src.copy(durationMs = leftDur)
                    val right = src.copy(
                        id = "pip_${UUID.randomUUID().toString().take(8)}",
                        startTimeMs = splitAt,
                        durationMs = rightDur,
                        trimStartMs = src.trimStartMs + (leftDur * src.speed).toLong()
                    )
                    onUpdateEdit { s ->
                        s.copy(pipClips = s.pipClips.flatMap { if (it.id == src.id) listOf(left, right) else listOf(it) })
                    }
                    onSelectPip(right.id)
                }
                PipActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSel) {
                    val delId = selectedPip?.id ?: return@PipActionTile
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips.filterNot { it.id == delId }) }
                    onSelectPip(null)
                    subPanel = PipSubPanel.NONE
                }
                PipActionTile("Filter", StudioIcons.SparklesMagic, if (subPanel == PipSubPanel.FILTER) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.FILTER) PipSubPanel.NONE else PipSubPanel.FILTER
                }
                PipActionTile("Volume", StudioIcons.VolumeOff, if (subPanel == PipSubPanel.VOLUME) StudioCyan else Color.White, enabled = hasSel && selectedPip?.isPhoto == false) {
                    subPanel = if (subPanel == PipSubPanel.VOLUME) PipSubPanel.NONE else PipSubPanel.VOLUME
                }
                PipActionTile("Animation", StudioIcons.MotionBlurAnim, if (subPanel == PipSubPanel.ANIMATION) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.ANIMATION) PipSubPanel.NONE else PipSubPanel.ANIMATION
                }
                PipActionTile("Crop", StudioIcons.CropFrame, if (subPanel == PipSubPanel.CROP) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.CROP) PipSubPanel.NONE else PipSubPanel.CROP
                }
                PipActionTile("Cutout", StudioIcons.PersonCutout, if (subPanel == PipSubPanel.CUTOUT) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.CUTOUT) PipSubPanel.NONE else PipSubPanel.CUTOUT
                }
                PipActionTile("Mask", StudioIcons.MaskSquareCircle, if (subPanel == PipSubPanel.MASK) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.MASK) PipSubPanel.NONE else PipSubPanel.MASK
                }
                PipActionTile("Speed", StudioIcons.SpeedGauge, if (subPanel == PipSubPanel.SPEED) StudioCyan else Color.White, enabled = hasSel && selectedPip?.isPhoto == false) {
                    subPanel = if (subPanel == PipSubPanel.SPEED) PipSubPanel.NONE else PipSubPanel.SPEED
                }
                PipActionTile("Replace", StudioIcons.BackgroundImage, Color.White, enabled = hasSel) {
                    replaceMode = true
                    mediaPicker.launch(arrayOf("image/*", "video/*"))
                }
                PipActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSel) {
                    val src = selectedPip ?: return@PipActionTile
                    val nextStart = (src.startTimeMs + src.durationMs + 40L).coerceAtMost((totalDurationMs - 300L).coerceAtLeast(0L))
                    val dup = src.copy(
                        id = "pip_${UUID.randomUUID().toString().take(8)}",
                        startTimeMs = nextStart,
                        x = (src.x + 0.04f).coerceAtMost(0.9f),
                        y = (src.y + 0.04f).coerceAtMost(0.9f)
                    )
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips + dup) }
                    onSelectPip(dup.id)
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(StudioIcons.CheckMark, "Done", tint = StudioBg, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun PipActionTile(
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else Color(0xFF4F4F4F),
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            color = if (enabled) Color(0xFFE5E5E5) else Color(0xFF4F4F4F),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PipChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) StudioCyan.copy(alpha = 0.22f) else StudioSurfaceElevated)
            .border(1.dp, if (selected) StudioCyan else StudioBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) StudioCyan else Color(0xFFDCDCE4),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
