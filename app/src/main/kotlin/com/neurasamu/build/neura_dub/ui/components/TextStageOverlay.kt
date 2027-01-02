package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.neurasamu.build.neura_dub.media.MeasuredTextBounds
import com.neurasamu.build.neura_dub.media.TextClipRenderer
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TextStageOverlay(
    textClips: List<TextClipItem>,
    currentTimeMsState: StateFlow<Long>,
    isTextModeActive: Boolean,
    selectedTextClipId: String?,
    onSelectTextClip: (String?) -> Unit,
    onEditTextClip: (String) -> Unit,
    onDeleteTextClip: (String) -> Unit,
    onUpdateTextClip: (String, (TextClipItem) -> TextClipItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (textClips.isEmpty()) return

    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveTimeState.longValue = t }
    }
    val density = LocalDensity.current
    val latestClips by rememberUpdatedState(textClips)
    val latestSelectedId by rememberUpdatedState(selectedTextClipId)
    val latestOnSelect by rememberUpdatedState(onSelectTextClip)
    val latestOnUpdate by rememberUpdatedState(onUpdateTextClip)

    var showSnapCenterX by remember { mutableStateOf(false) }
    var showSnapCenterY by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val latestBoundsMap = remember { mutableMapOf<String, MeasuredTextBounds>() }

        // 1. Pixel-exact Android Canvas layer (shared 1:1 with Export)
        Canvas(modifier = Modifier.fillMaxSize()) {
            latestBoundsMap.clear()
            val sorted = textClips.sortedBy { it.laneIndex }
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (clip in sorted) {
                    val b = TextClipRenderer.drawTextClip(
                        canvas = native,
                        clip = clip,
                        stageWidth = size.width,
                        stageHeight = size.height,
                        globalTimeMs = liveTimeState.longValue
                    )
                    if (b != null) {
                        latestBoundsMap[clip.id] = b
                    }
                }
            }

            // Center snap guide lines while dragging
            if (isTextModeActive && showSnapCenterX) {
                drawLine(
                    color = StudioCyan.copy(alpha = 0.85f),
                    start = Offset(size.width / 2f, 0f),
                    end = Offset(size.width / 2f, size.height),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
            if (isTextModeActive && showSnapCenterY) {
                drawLine(
                    color = StudioCyan.copy(alpha = 0.85f),
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }

        // 2. Interactive Selection & Anywhere-on-Preview Drag/Pinch/Rotate Overlay (active in Text Mode)
        if (isTextModeActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(stageW, stageH) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val hitOnDown = latestClips
                                .sortedByDescending { it.laneIndex }
                                .firstOrNull { c ->
                                    val b = latestBoundsMap[c.id] ?: return@firstOrNull false
                                    pointInRotatedBox(downPos.x, downPos.y, b, padPx = 18f)
                                }

                            val activeTargetId = hitOnDown?.id
                                ?: latestSelectedId?.takeIf { id -> latestClips.any { it.id == id } }
                                ?: latestClips.lastOrNull { latestBoundsMap.containsKey(it.id) }?.id

                            if (hitOnDown != null && hitOnDown.id != latestSelectedId) {
                                latestOnSelect(hitOnDown.id)
                            }
                            if (activeTargetId == null) return@awaitEachGesture

                            val initClip = latestClips.find { it.id == activeTargetId }
                                ?.let { UniversalKeyframeEngine.resolveTextClipAt(it, currentTimeMsState.value) }
                            var rawPosX = initClip?.posX ?: 0.5f
                            var rawPosY = initClip?.posY ?: 0.5f
                            var movedPx = 0f
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    val pan = event.calculatePan()
                                    val zoom = if (pressed.size >= 2) event.calculateZoom() else 1f
                                    val rot = if (pressed.size >= 2) event.calculateRotation() else 0f
                                    movedPx += hypot(pan.x, pan.y)

                                    if (pressed.size >= 2) {
                                        showSnapCenterX = false
                                        showSnapCenterY = false
                                        rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.2f, 2.2f)
                                        rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.2f, 2.2f)
                                        latestOnUpdate(activeTargetId) { prev ->
                                            prev.copy(
                                                posX = rawPosX,
                                                posY = rawPosY,
                                                scale = (prev.scale * zoom).coerceIn(0.15f, 14.0f),
                                                rotationDeg = (prev.rotationDeg + rot) % 360f
                                            )
                                        }
                                        pressed.forEach { it.consume() }
                                    } else if (pan != Offset.Zero && movedPx > 3f) {
                                        rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.2f, 2.2f)
                                        rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.2f, 2.2f)
                                        val snapX = abs(rawPosX - 0.5f) < 0.015f
                                        val snapY = abs(rawPosY - 0.5f) < 0.015f
                                        val outX = if (snapX) 0.5f else rawPosX
                                        val outY = if (snapY) 0.5f else rawPosY
                                        showSnapCenterX = snapX
                                        showSnapCenterY = snapY
                                        latestOnUpdate(activeTargetId) { prev ->
                                            prev.copy(posX = outX, posY = outY)
                                        }
                                        pressed.forEach { it.consume() }
                                    }
                                }
                            } finally {
                                showSnapCenterX = false
                                showSnapCenterY = false
                            }
                            // Only change selection on a clean tap (no drag)
                            if (movedPx < 8f && hitOnDown != null) {
                                latestOnSelect(hitOnDown.id)
                            }
                        }
                    }
            )

            val selectedClip = textClips.find { it.id == selectedTextClipId }?.let { UniversalKeyframeEngine.resolveTextClipAt(it, liveTimeState.longValue) }
            val selBounds = selectedClip?.let { latestBoundsMap[it.id] }
            if (selectedClip != null && selBounds != null) {
                val padPx = with(density) { 10.dp.toPx() }
                val handleSizeDp = 24.dp
                val handleSizePx = with(density) { handleSizeDp.toPx() }
                // Cap selection frame visually so corner handles stay reachable even on full-screen giant emojis!
                val boxW = (selBounds.boxWidth + padPx * 2f).coerceIn(with(density) { 56.dp.toPx() }, stageW * 1.15f)
                val boxH = (selBounds.boxHeight + padPx * 2f).coerceIn(with(density) { 36.dp.toPx() }, stageH * 1.15f)
                val totalW = boxW + handleSizePx
                val totalH = boxH + handleSizePx
                val leftPx = (selBounds.centerX - totalW / 2f).roundToInt()
                val topPx = (selBounds.centerY - totalH / 2f).roundToInt()

                Box(
                    modifier = Modifier
                        .offset { IntOffset(leftPx, topPx) }
                        .size(with(density) { totalW.toDp() }, with(density) { totalH.toDp() })
                        .graphicsLayer { rotationZ = selectedClip.rotationDeg }
                ) {
                    // Draggable body with white selection border
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(with(density) { boxW.toDp() }, with(density) { boxH.toDp() })
                            .border(1.5.dp, Color.White)
                            .pointerInput(selectedClip.id, stageW, stageH) {
                                var rawBodyX = 0.5f
                                var rawBodyY = 0.5f
                                detectDragGestures(
                                    onDragStart = {
                                        val rawCur = latestClips.find { it.id == selectedClip.id }
                                        val cur = rawCur?.let { UniversalKeyframeEngine.resolveTextClipAt(it, currentTimeMsState.value) }
                                        rawBodyX = cur?.posX ?: 0.5f
                                        rawBodyY = cur?.posY ?: 0.5f
                                    },
                                    onDragEnd = {
                                        showSnapCenterX = false
                                        showSnapCenterY = false
                                    },
                                    onDragCancel = {
                                        showSnapCenterX = false
                                        showSnapCenterY = false
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val rawCur = latestClips.find { it.id == selectedClip.id } ?: return@detectDragGestures
                                        val cur = UniversalKeyframeEngine.resolveTextClipAt(rawCur, currentTimeMsState.value)
                                        val rad = (cur.rotationDeg * PI / 180.0)
                                        val stageDx = (dragAmount.x * cos(rad) - dragAmount.y * sin(rad)).toFloat()
                                        val stageDy = (dragAmount.x * sin(rad) + dragAmount.y * cos(rad)).toFloat()
                                        rawBodyX = (rawBodyX + stageDx / stageW).coerceIn(-1.2f, 2.2f)
                                        rawBodyY = (rawBodyY + stageDy / stageH).coerceIn(-1.2f, 2.2f)
                                        val snapX = abs(rawBodyX - 0.5f) < 0.015f
                                        val snapY = abs(rawBodyY - 0.5f) < 0.015f
                                        val outX = if (snapX) 0.5f else rawBodyX
                                        val outY = if (snapY) 0.5f else rawBodyY
                                        showSnapCenterX = snapX
                                        showSnapCenterY = snapY
                                        latestOnUpdate(cur.id) { it.copy(posX = outX, posY = outY) }
                                    }
                                )
                            }
                    )

                    // Top-Left: Delete Handle (X)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .border(1.2.dp, StudioRose, CircleShape)
                            .clickable { onDeleteTextClip(selectedClip.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = StudioIcons.CloseCross,
                            contentDescription = "Delete text",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    // Top-Right: Edit Handle (Pencil)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .border(1.2.dp, Color.White, CircleShape)
                            .clickable { onEditTextClip(selectedClip.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = StudioIcons.EditPencil,
                            contentDescription = "Edit text",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }

                    // Bottom-Right: Resize & Rotate Handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .pointerInput(selectedClip.id) {
                                var startScale = 1f
                                var startRot = 0f
                                var startDist = 1f
                                var startAngle = 0f
                                var curOffsetX = 0f
                                var curOffsetY = 0f

                                detectDragGestures(
                                    onDragStart = {
                                        val rawCur = latestClips.find { it.id == selectedClip.id } ?: return@detectDragGestures
                                        val cur = UniversalKeyframeEngine.resolveTextClipAt(rawCur, currentTimeMsState.value)
                                        startScale = cur.scale
                                        startRot = cur.rotationDeg
                                        curOffsetX = boxW / 2f
                                        curOffsetY = boxH / 2f
                                        startDist = hypot(curOffsetX, curOffsetY).coerceAtLeast(24f)
                                        startAngle = atan2(curOffsetY, curOffsetX)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val rawCur = latestClips.find { it.id == selectedClip.id } ?: return@detectDragGestures
                                        val cur = UniversalKeyframeEngine.resolveTextClipAt(rawCur, currentTimeMsState.value)
                                        curOffsetX += dragAmount.x
                                        curOffsetY += dragAmount.y
                                        val dist = hypot(curOffsetX, curOffsetY).coerceAtLeast(20f)
                                        val angle = atan2(curOffsetY, curOffsetX)
                                        val scaleFactor = (dist / startDist).coerceIn(0.15f, 8.0f)
                                        val nextScale = (startScale * scaleFactor).coerceIn(0.15f, 14.0f)
                                        val deltaDeg = ((angle - startAngle) * 180.0 / PI).toFloat()
                                        var nextRot = (startRot + deltaDeg) % 360f
                                        if (abs(nextRot) < 4f) nextRot = 0f
                                        latestOnUpdate(cur.id) {
                                            it.copy(scale = nextScale, rotationDeg = nextRot)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = StudioIcons.ResizeRotate,
                            contentDescription = "Resize and rotate",
                            tint = Color(0xFF141418),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun pointInRotatedBox(
    px: Float,
    py: Float,
    b: MeasuredTextBounds,
    padPx: Float
): Boolean {
    val dx = px - b.centerX
    val dy = py - b.centerY
    val rad = (-b.rotationDeg * PI / 180.0)
    val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
    val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
    val halfW = b.boxWidth / 2f + padPx
    val halfH = b.boxHeight / 2f + padPx
    return abs(lx) <= halfW && abs(ly) <= halfH
}
