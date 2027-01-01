package com.neurasamu.build.neura_dub.ui.components

import android.graphics.ColorMatrixColorFilter
import android.graphics.Shader
import android.view.View
import java.io.File
import java.io.FileInputStream

import com.neurasamu.build.neura_dub.media.EffectsMotionEngine
import com.neurasamu.build.neura_dub.media.PipEffectsRuntime
import com.neurasamu.build.neura_dub.model.VideoTool

import androidx.compose.ui.draw.clipToBounds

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
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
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
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.viewinterop.AndroidView
import com.neurasamu.build.neura_dub.media.ChromaKeyEngine
import androidx.compose.ui.draw.drawWithContent
import com.neurasamu.build.neura_dub.media.GpuBlendModeEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt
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
    NONE, EDIT, BLEND, VOLUME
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
    isPlaying: Boolean = false,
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
    // Coarse 500ms bucket for active-window HW decoder pooling (never recomposes at 60fps!)
    val coarseWindowBucket = remember { mutableLongStateOf(currentTimeMsState.value / 500L) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t ->
            liveTimeState.longValue = t
            val b = t / 500L
            if (b != coarseWindowBucket.longValue) {
                coarseWindowBucket.longValue = b
            }
        }
    }
    // Build 30: Active-Window Hardware TextureView+MediaPlayer pool (max 3 concurrent, pre-warmed 1.8s ahead)
    val hwVideoPipIds = remember(pipClips, selectedPipId, coarseWindowBucket.longValue) {
        PipEffectsRuntime.selectActiveHardwarePipIds(
            pipClips = pipClips,
            currentTimeMs = coarseWindowBucket.longValue * 500L,
            selectedPipId = selectedPipId,
            apiLevel = Build.VERSION.SDK_INT
        )
    }
    val hwVideoPips = remember(pipClips, hwVideoPipIds) {
        pipClips.filter { it.id in hwVideoPipIds }
    }

    // Fast O(1) Sequential MediaCodec IO fallback ONLY for video PIPs outside HW pool / reverse / custom mask
    val hasCanvasVideoPips = remember(pipClips, hwVideoPipIds) {
        pipClips.any { !it.isPhoto && it.id !in hwVideoPipIds && it.cutoutPath.isNullOrBlank() }
    }
    DisposableEffect(hasCanvasVideoPips) {
        onDispose {
            if (!hasCanvasVideoPips) {
                PipLayerRenderer.releasePreviewVideoDecoders()
            }
        }
    }
    LaunchedEffect(hasCanvasVideoPips, pipClips, hwVideoPipIds, currentTimeMsState) {
        if (!hasCanvasVideoPips) return@LaunchedEffect
        var lastDecodedBucket = -1L
        val keepIds = pipClips.filter { !it.isPhoto && it.id !in hwVideoPipIds }.map { it.id }.toSet()
        PipLayerRenderer.releasePreviewVideoDecoders(keepIds)
        currentTimeMsState.collect { tMs ->
            val bucket = tMs / 33L
            if (bucket == lastDecodedBucket) return@collect
            lastDecodedBucket = bucket
            val activeCanvasVideoPips = pipClips.filter {
                !it.isPhoto && it.id !in hwVideoPipIds && it.cutoutPath.isNullOrBlank() && tMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
            }
            if (activeCanvasVideoPips.isNotEmpty()) {
                val decodedAny = withContext(Dispatchers.IO) {
                    var changed = false
                    for (pc in activeCanvasVideoPips) {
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

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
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

                    // Unsnapped raw position accumulator so magnetic center snap NEVER traps/freezes drag!
                    val targetResolved = activeList.find { it.id == targetClipId }
                        ?.let { UniversalKeyframeEngine.resolvePipClipAt(it, tNow) } ?: sel
                    var rawPosX = targetResolved.x
                    var rawPosY = targetResolved.y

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
                                rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.5f, 2.5f)
                                rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.5f, 2.5f)
                                latestOnUpdate(targetClipId) { prev ->
                                    prev.copy(
                                        x = rawPosX,
                                        y = rawPosY,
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
                                rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.5f, 2.5f)
                                rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.5f, 2.5f)
                                val snapV = abs(rawPosX - 0.5f) < 0.015f
                                val snapH = abs(rawPosY - 0.5f) < 0.015f
                                val outX = if (snapV) 0.5f else rawPosX
                                val outY = if (snapH) 0.5f else rawPosY
                                showSnapV = snapV
                                showSnapH = snapH
                                latestOnUpdate(targetClipId) { prev ->
                                    prev.copy(x = outX, y = outY)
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

        // 0. 60fps Hardware TextureView + MediaPlayer layers for Video PIPs (zero UI/CPU lag!)
        for (hwClip in hwVideoPips) {
            key(hwClip.id, hwClip.uriString) {
                HardwareVideoPipLayer(
                    clip = hwClip,
                    currentTimeMsState = currentTimeMsState,
                    isPlaying = isPlaying,
                    stageW = stageW,
                    stageH = stageH
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize().then(gestureMod)) {
            val frameTick = pipVideoFrameTick.intValue
            if (frameTick < 0) Unit
            // 1. Draw photo/cutout/blend-mode PIP clips using shared export renderer (skipping hardware video PIPs)
            drawIntoCanvas { canvas ->
                try {
                    PipLayerRenderer.drawPipClips(
                        canvas = canvas.nativeCanvas,
                        context = context,
                        pipClips = pipClips,
                        globalTimeMs = liveTimeState.longValue,
                        stageW = size.width,
                        stageH = size.height,
                        preferCachedVideoOnly = true,
                        skipClipIds = hwVideoPipIds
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
    isPipChromaReticleActive: Boolean = false,
    onTogglePipChromaReticle: (Boolean) -> Unit = {},
    onOpenInAppPipPicker: (Boolean) -> Unit = {},
    onOpenPipMainTool: (VideoTool) -> Unit = {},
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pipClips = state.pipClips
    val selectedPip = pipClips.find { it.id == selectedPipId } ?: pipClips.lastOrNull()

    var subPanel by remember { mutableStateOf(PipSubPanel.NONE) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openEditTrigger) {
        if (openEditTrigger > 0 && selectedPip != null) {
            subPanel = PipSubPanel.EDIT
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

                    PipSubPanel.VOLUME -> {
                        Text("Volume: ${(selectedPip.volume * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = selectedPip.volume.coerceIn(0f, 2f),
                            onValueChange = { v -> updateSelected { it.copy(volume = v) } },
                            valueRange = 0f..2f,
                            modifier = Modifier.height(26.dp),
                            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
                        )
                    }

                    PipSubPanel.BLEND -> {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GpuBlendModeEngine.UI_BLEND_MODES.forEach { (id, lbl) ->
                                PipChip(lbl, GpuBlendModeEngine.normalize(selectedPip.blendMode) == id) {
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
                    onOpenInAppPipPicker(false)
                }
                PipActionTile("Edit", StudioIcons.EditPencil, if (subPanel == PipSubPanel.EDIT) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.EDIT) PipSubPanel.NONE else PipSubPanel.EDIT
                }
                PipActionTile("Blend", StudioIcons.LayersPip, if (subPanel == PipSubPanel.BLEND || selectedPip?.blendMode != "normal") StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = if (subPanel == PipSubPanel.BLEND) PipSubPanel.NONE else PipSubPanel.BLEND
                }
                PipActionTile("Camera", StudioIcons.CameraLens, if (selectedPip != null && (selectedPip.canvasZoom != 1f || selectedPip.canvasPanX != 0f || selectedPip.canvasPanY != 0f || selectedPip.canvasRotationDeg != 0f)) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.CAMERA)
                }
                PipActionTile("Crop", StudioIcons.CropFrame, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "crop")) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.CROP)
                }
                PipActionTile("Animation", StudioIcons.MotionBlurAnim, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "animation")) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.ANIMATION)
                }
                PipActionTile("Effects", StudioIcons.SparklesMagic, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "effects")) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.EFFECTS)
                }
                PipActionTile("Mask", StudioIcons.MaskSquareCircle, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "mask")) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.MASK)
                }
                PipActionTile("Cutout", StudioIcons.PersonCutout, if (selectedPip?.chromaKeyEnabled == true || !selectedPip?.cutoutPath.isNullOrBlank()) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.CUTOUT)
                }
                PipActionTile("Filter", StudioIcons.Sliders, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "adjust")) StudioCyan else Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.FILTER)
                }
                PipActionTile("Text", StudioIcons.TextTool, Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.TEXT)
                }
                PipActionTile("Duration", StudioIcons.SpeedGauge, Color.White, enabled = hasSel) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.DURATION)
                }
                PipActionTile("Speed", StudioIcons.SpeedGauge, if (PipEffectsRuntime.hasScopedToolEdits(selectedPip, "speed")) StudioCyan else Color.White, enabled = hasSel && selectedPip?.isPhoto == false) {
                    subPanel = PipSubPanel.NONE
                    onOpenPipMainTool(VideoTool.SPEED)
                }
                PipActionTile("Reverse", StudioIcons.ResetArrow, if (selectedPip?.isReversed == true) StudioCyan else Color.White, enabled = hasSel && selectedPip?.isPhoto == false) {
                    val src = selectedPip ?: return@PipActionTile
                    val nextRev = !src.isReversed
                    updateSelected { it.copy(isReversed = nextRev) }
                    statusMsg = if (nextRev) "PIP Reversed ON" else "PIP Reversed OFF"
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
                PipActionTile("Copy", StudioIcons.Copy, Color.White, enabled = hasSel) {
                    val src = selectedPip ?: return@PipActionTile
                    val startAt = currentTimeMs.coerceIn(0L, (totalDurationMs - 300L).coerceAtLeast(0L))
                    val spans = pipClips.map { StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex) }
                    val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, startAt, src.durationMs, preferredLane = src.laneIndex) ?: (src.laneIndex + 1)
                    val copied = src.copy(
                        id = "pip_${UUID.randomUUID().toString().take(8)}",
                        startTimeMs = startAt,
                        laneIndex = freeLane,
                        x = (src.x + 0.03f).coerceAtMost(0.92f),
                        y = (src.y + 0.03f).coerceAtMost(0.92f)
                    )
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips + copied) }
                    onSelectPip(copied.id)
                    statusMsg = "PIP Copied"
                }
                PipActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSel) {
                    val src = selectedPip ?: return@PipActionTile
                    val nextStart = (src.startTimeMs + src.durationMs + 40L).coerceAtMost((totalDurationMs - 300L).coerceAtLeast(0L))
                    val spans = pipClips.map { StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex) }
                    val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, nextStart, src.durationMs, preferredLane = src.laneIndex) ?: (src.laneIndex + 1)
                    val dup = src.copy(
                        id = "pip_${UUID.randomUUID().toString().take(8)}",
                        startTimeMs = nextStart,
                        laneIndex = freeLane,
                        x = (src.x + 0.04f).coerceAtMost(0.9f),
                        y = (src.y + 0.04f).coerceAtMost(0.9f)
                    )
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips + dup) }
                    onSelectPip(dup.id)
                }
                PipActionTile("Volume", StudioIcons.VolumeOff, if (subPanel == PipSubPanel.VOLUME) StudioCyan else Color.White, enabled = hasSel && selectedPip?.isPhoto == false) {
                    subPanel = if (subPanel == PipSubPanel.VOLUME) PipSubPanel.NONE else PipSubPanel.VOLUME
                }
                PipActionTile("Replace", StudioIcons.BackgroundImage, Color.White, enabled = hasSel) {
                    onOpenInAppPipPicker(true)
                }
                PipActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSel) {
                    val delId = selectedPip?.id ?: return@PipActionTile
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips.filterNot { it.id == delId }) }
                    onSelectPip(null)
                    subPanel = PipSubPanel.NONE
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


/**
 * 60fps Hardware-Decoded Video PIP Layer (TextureView + muted MediaPlayer synced to master timeline clock).
 * Audio is mixed cleanly through MasterAudioMixerEngine so there is zero double-audio or echo.
 */
@Composable
private fun HardwareVideoPipLayer(
    clip: PipClipItem,
    currentTimeMsState: StateFlow<Long>,
    isPlaying: Boolean,
    stageW: Float,
    stageH: Float
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveTimeState.longValue = t }
    }
    val latestClip by rememberUpdatedState(clip)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    val playerHolder = remember(clip.id, clip.uriString) { arrayOfNulls<MediaPlayer>(1) }
    val preparedFlag = remember(clip.id, clip.uriString) { mutableStateOf(false) }

    // Build 30 ZERO-LAG GPU PIP CHAIN: Color Adjust/Filter + Blur + AGSL Chroma Key cached off the frame path!
    val pipColorMatrix = remember(clip.filterPresetId, clip.effectsPlan?.adjustmentLayers) {
        PipEffectsRuntime.resolvePipColorMatrix(clip, clip.startTimeMs)
    }
    val cachedGpuRenderEffect = remember(
        clip.chromaKeyEnabled,
        clip.chromaKeyColorHex,
        clip.chromaKeyStrength,
        clip.chromaKeyFeather,
        clip.chromaKeyShadow,
        clip.chromaKeySpill,
        clip.blurRadius,
        pipColorMatrix
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                var chain: RenderEffect? = null
                if (pipColorMatrix != null) {
                    chain = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(pipColorMatrix))
                }
                if (clip.blurRadius > 0.5f) {
                    val r = clip.blurRadius.coerceIn(0.5f, 35f)
                    val blurFx = RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                    chain = if (chain != null) RenderEffect.createChainEffect(blurFx, chain) else blurFx
                }
                if (clip.chromaKeyEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val sh = RuntimeShader(ChromaKeyEngine.AGSL_CHROMA_KEY_SHADER)
                    val keyInt = clip.chromaKeyColorHex.toInt()
                    sh.setFloatUniform(
                        "uKeyRgb",
                        android.graphics.Color.red(keyInt) / 255f,
                        android.graphics.Color.green(keyInt) / 255f,
                        android.graphics.Color.blue(keyInt) / 255f
                    )
                    sh.setFloatUniform("uStrength", clip.chromaKeyStrength.coerceIn(0f, 1f))
                    sh.setFloatUniform("uFeather", clip.chromaKeyFeather.coerceIn(0f, 1f))
                    sh.setFloatUniform("uShadow", clip.chromaKeyShadow.coerceIn(0f, 1f))
                    sh.setFloatUniform("uSpill", clip.chromaKeySpill.coerceIn(0f, 1f))
                    val ckFx = RenderEffect.createRuntimeShaderEffect(sh, "content")
                    chain = if (chain != null) RenderEffect.createChainEffect(ckFx, chain) else ckFx
                }
                chain?.asComposeRenderEffect()
            } catch (_: Throwable) {
                null
            }
        } else null
    }
    val gpuBlendLayerPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    // Build 30: Instant zero-stall Play/Pause transition (no 2-tick lag, no watchdog false pauses!)
    LaunchedEffect(clip.id, clip.uriString, preparedFlag.value, isPlaying) {
        if (!preparedFlag.value) return@LaunchedEffect
        val mp = playerHolder[0] ?: return@LaunchedEffect
        val c = latestClip
        val tMs = currentTimeMsState.value
        val inWindow = PipEffectsRuntime.isPipActiveAt(c, tMs)
        val targetSrcMs = PipEffectsRuntime.computePipSourceTimeMs(c, tMs)
        try {
            if (isPlaying && inWindow) {
                val spd = PipEffectsRuntime.evaluatePipInstantSpeed(c, tMs).coerceIn(0.25f, 4f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        val params = mp.playbackParams
                        if (abs(params.speed - spd) > 0.02f) {
                            params.speed = spd
                            mp.playbackParams = params
                        }
                    } catch (_: Throwable) {}
                }
                val drift = abs(mp.currentPosition.toLong() - targetSrcMs)
                if (drift > 110L) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        mp.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST_SYNC)
                    } else {
                        mp.seekTo(targetSrcMs.toInt())
                    }
                }
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
                if (inWindow) {
                    val drift = abs(mp.currentPosition.toLong() - targetSrcMs)
                    if (drift > 25L) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            mp.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST)
                        } else {
                            mp.seekTo(targetSrcMs.toInt())
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    // Build 30: Master-clock follower (smooth +/-4% speed nudge during play, coalesced scrub + exact settle when paused)
    LaunchedEffect(clip.id, clip.uriString, preparedFlag.value, currentTimeMsState) {
        if (!preparedFlag.value) return@LaunchedEffect
        var lastHardSeekWall = 0L
        var lastScrubSeekWall = 0L
        var lastAppliedPipSpeed = -1f
        var wasInWindow = false
        var settleJob: kotlinx.coroutines.Job? = null

        try {
            currentTimeMsState.collect { tMs ->
                val mp = playerHolder[0] ?: return@collect
                val c = latestClip
                val inWindow = PipEffectsRuntime.isPipActiveAt(c, tMs)
                if (!inWindow) {
                    wasInWindow = false
                    lastAppliedPipSpeed = -1f
                    settleJob?.cancel()
                    try { if (mp.isPlaying) mp.pause() } catch (_: Throwable) {}
                    return@collect
                }
                val justEnteredWindow = !wasInWindow
                wasInWindow = true

                val now = System.currentTimeMillis()
                val targetSrcMs = PipEffectsRuntime.computePipSourceTimeMs(c, tMs)

                try {
                    if (latestIsPlaying) {
                        settleJob?.cancel()
                        val baseSpd = PipEffectsRuntime.evaluatePipInstantSpeed(c, tMs).coerceIn(0.25f, 4f)
                        val actualPos = mp.currentPosition.toLong()
                        val signedDrift = actualPos - targetSrcMs
                        val absDrift = abs(signedDrift)

                        if ((justEnteredWindow && absDrift > 45L) || (absDrift > 280L && (now - lastHardSeekWall > 700L))) {
                            lastHardSeekWall = now
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                mp.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST_SYNC)
                            } else {
                                mp.seekTo(targetSrcMs.toInt())
                            }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            val targetRate = when {
                                signedDrift > 70L -> (baseSpd * 0.96f).coerceIn(0.25f, 4f)
                                signedDrift < -70L -> (baseSpd * 1.04f).coerceIn(0.25f, 4f)
                                else -> baseSpd
                            }
                            if (lastAppliedPipSpeed < 0f || abs(lastAppliedPipSpeed - targetRate) > 0.025f) {
                                try {
                                    val params = mp.playbackParams
                                    params.speed = targetRate
                                    mp.playbackParams = params
                                    lastAppliedPipSpeed = targetRate
                                } catch (_: Throwable) {}
                            }
                        }
                        if (!mp.isPlaying) mp.start()
                    } else {
                        if (mp.isPlaying) mp.pause()
                        if (now - lastScrubSeekWall >= 55L) {
                            lastScrubSeekWall = now
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                mp.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST_SYNC)
                            } else {
                                mp.seekTo(targetSrcMs.toInt())
                            }
                        }
                        settleJob?.cancel()
                        settleJob = launch {
                            delay(95L)
                            if (!latestIsPlaying) {
                                try {
                                    val m = playerHolder[0] ?: return@launch
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        m.seekTo(targetSrcMs, MediaPlayer.SEEK_CLOSEST)
                                    } else {
                                        m.seekTo(targetSrcMs.toInt())
                                    }
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                } catch (_: Throwable) {}
            }
        } finally {
            settleJob?.cancel()
        }
    }

    DisposableEffect(clip.id, clip.uriString) {
        onDispose {
            try {
                playerHolder[0]?.stop()
                playerHolder[0]?.release()
            } catch (_: Throwable) {}
            playerHolder[0] = null
            preparedFlag.value = false
        }
    }

    val initBox = PipLayerRenderer.computePipBoxSizePx(clip, stageW, stageH)
    val boxW = initBox.first
    val boxH = initBox.second
    val boxWDp = with(density) { boxW.toDp() }
    val boxHDp = with(density) { boxH.toDp() }
    val cornerPx = kotlin.math.min(boxW, boxH) * clip.cornerRadius.coerceIn(0f, 0.5f)
    val clipShape = when {
        clip.maskShape == "circle" -> CircleShape
        cornerPx > 1f -> RoundedCornerShape(with(density) { cornerPx.toDp() })
        else -> RoundedCornerShape(0.dp)
    }
    val borderStrokeDp = if (clip.borderWidthDp > 0.2f && clip.maskShape != "circle") clip.borderWidthDp.dp else 0.dp

    val activeBlendMode = clip.blendMode
    Box(
        modifier = Modifier
            .size(boxWDp, boxHDp)
            .drawWithContent {
                if (GpuBlendModeEngine.isTrueBlend(activeBlendMode)) {
                    GpuBlendModeEngine.applyToPaint(gpuBlendLayerPaint, activeBlendMode)
                    drawIntoCanvas { canvas ->
                        val nc = canvas.nativeCanvas
                        val save = nc.saveLayer(null, gpuBlendLayerPaint)
                        try {
                            drawContent()
                        } finally {
                            nc.restoreToCount(save)
                        }
                    }
                } else {
                    drawContent()
                }
            }
            .graphicsLayer {
                val tMs = liveTimeState.longValue
                val inRange = PipEffectsRuntime.isPipActiveAt(latestClip, tMs)
                if (!inRange) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val resolved = UniversalKeyframeEngine.resolvePipClipAt(latestClip, tMs)
                val (rW, rH) = PipLayerRenderer.computePipBoxSizePx(resolved, stageW, stageH)
                val scaleToResolved = (rW / boxW.coerceAtLeast(1f)).coerceIn(0.1f, 5f)

                val elapsed = (tMs - resolved.startTimeMs).coerceAtLeast(0L)
                val remain = (resolved.startTimeMs + resolved.durationMs - tMs).coerceAtLeast(0L)
                val animDur = minOf(420L, resolved.durationMs / 3L).coerceAtLeast(100L)
                val inT = (elapsed.toFloat() / animDur.toFloat()).coerceIn(0f, 1f)
                val outT = (remain.toFloat() / animDur.toFloat()).coerceIn(0f, 1f)
                val easeIn = 1f - (1f - inT) * (1f - inT)
                val easeOut = 1f - (1f - outT) * (1f - outT)

                var animAlpha = 1f
                var animScale = 1f
                var animDx = 0f
                var animDy = 0f
                when (resolved.animationIn) {
                    "fade" -> animAlpha *= easeIn
                    "zoom_in" -> { animScale *= (0.35f + 0.65f * easeIn); animAlpha *= easeIn }
                    "pop" -> animScale *= if (inT < 0.7f) 0.4f + 0.72f * (inT / 0.7f) else 1.12f - 0.12f * ((inT - 0.7f) / 0.3f)
                    "slide_left" -> animDx += (1f - easeIn) * stageW * 0.38f
                    "slide_right" -> animDx -= (1f - easeIn) * stageW * 0.38f
                    "slide_up" -> animDy += (1f - easeIn) * stageH * 0.32f
                }
                when (resolved.animationOut) {
                    "fade" -> animAlpha *= easeOut
                    "zoom_out" -> { animScale *= (0.35f + 0.65f * easeOut); animAlpha *= easeOut }
                    "slide_left" -> animDx -= (1f - easeOut) * stageW * 0.38f
                    "slide_right" -> animDx += (1f - easeOut) * stageW * 0.38f
                }

                val hwFxEval = resolved.effectsPlan?.let { EffectsMotionEngine.evaluate(it, tMs) }
                val fxZoom = (resolved.canvasZoom.coerceIn(0.1f, 5f) * (hwFxEval?.scale ?: 1f)).coerceIn(0.1f, 5f)
                val fxPanX = (resolved.canvasPanX + (hwFxEval?.panX ?: 0f)) * boxW
                val fxPanY = (resolved.canvasPanY + (hwFxEval?.panY ?: 0f)) * boxH
                val fxRot = resolved.canvasRotationDeg + (hwFxEval?.rotationDeg ?: 0f)
                val fxFade = (1f - (hwFxEval?.fade ?: 0f).coerceIn(0f, 1f))
                val cx = resolved.x * stageW + animDx + fxPanX
                val cy = resolved.y * stageH + animDy + fxPanY
                translationX = cx - boxW * 0.5f
                translationY = cy - boxH * 0.5f
                scaleX = scaleToResolved * animScale * fxZoom * (if (resolved.flipHorizontal) -1f else 1f)
                scaleY = scaleToResolved * animScale * fxZoom
                rotationZ = resolved.rotationDeg + fxRot
                alpha = (resolved.opacity * animAlpha * fxFade).coerceIn(0f, 1f)
                val hasCrop = clip.cropLeft > 0.005f || clip.cropTop > 0.005f || clip.cropRight < 0.995f || clip.cropBottom < 0.995f
                this.shape = clipShape
                this.clip = (clip.maskShape == "circle" || cornerPx > 1f || hasCrop)

                renderEffect = cachedGpuRenderEffect
            }
            .then(
                if (borderStrokeDp > 0.dp) {
                    Modifier.border(borderStrokeDp, Color(clip.borderColorHex.toInt()), clipShape)
                } else Modifier
            )
    ) {
        val cropW = (clip.cropRight - clip.cropLeft).coerceIn(0.08f, 1f)
        val cropH = (clip.cropBottom - clip.cropTop).coerceIn(0.08f, 1f)
        val cropScaleX = 1f / cropW
        val cropScaleY = 1f / cropH
        val cropCenterOffsetX = 0.5f - (clip.cropLeft + clip.cropRight) * 0.5f
        val cropCenterOffsetY = 0.5f - (clip.cropTop + clip.cropBottom) * 0.5f

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (cropW < 0.995f || cropH < 0.995f) {
                        scaleX = cropScaleX
                        scaleY = cropScaleY
                        translationX = cropCenterOffsetX * size.width * cropScaleX
                        translationY = cropCenterOffsetY * size.height * cropScaleY
                    }
                },
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var boundSurface: Surface? = null

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            val surf = Surface(st)
                            boundSurface = surf
                            try {
                                val mp = MediaPlayer()
                                val localFile = File(clip.uriString)
                                if (localFile.exists() && localFile.isFile) {
                                    FileInputStream(localFile).use { fis ->
                                        mp.setDataSource(fis.fd)
                                    }
                                } else if (clip.uriString.startsWith("content://") || clip.uriString.startsWith("file://")) {
                                    mp.setDataSource(ctx, Uri.parse(clip.uriString))
                                } else {
                                    mp.setDataSource(clip.uriString)
                                }
                                mp.setSurface(surf)
                                mp.setVolume(0f, 0f)
                                mp.isLooping = false
                                mp.setOnPreparedListener { readyMp ->
                                    playerHolder[0] = readyMp
                                    preparedFlag.value = true
                                    try {
                                        val tNow = currentTimeMsState.value
                                        val initSrc = PipEffectsRuntime.computePipSourceTimeMs(latestClip, tNow)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            readyMp.seekTo(initSrc, MediaPlayer.SEEK_CLOSEST_SYNC)
                                        } else {
                                            readyMp.seekTo(initSrc.toInt())
                                        }
                                        if (latestIsPlaying && PipEffectsRuntime.isPipActiveAt(latestClip, tNow)) {
                                            readyMp.start()
                                        }
                                    } catch (_: Throwable) {}
                                }
                                mp.prepareAsync()
                            } catch (_: Throwable) {}
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            try {
                                playerHolder[0]?.setSurface(null)
                                playerHolder[0]?.release()
                            } catch (_: Throwable) {}
                            playerHolder[0] = null
                            preparedFlag.value = false
                            try { boundSurface?.release() } catch (_: Throwable) {}
                            boundSurface = null
                            return true
                        }
                    }
                }
            },
            update = { tv ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    if (pipColorMatrix != null) {
                        val p = android.graphics.Paint().apply {
                            colorFilter = ColorMatrixColorFilter(pipColorMatrix)
                        }
                        tv.setLayerType(View.LAYER_TYPE_HARDWARE, p)
                    } else {
                        tv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    }
                    tv.invalidate()
                }
            }
        )
    }
}
