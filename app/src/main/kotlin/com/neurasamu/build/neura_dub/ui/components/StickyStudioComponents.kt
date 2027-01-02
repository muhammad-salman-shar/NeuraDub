package com.neurasamu.build.neura_dub.ui.components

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.MeasuredStickyBounds
import com.neurasamu.build.neura_dub.media.StickyClipRenderer
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.StickyClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults

@Composable
fun StickyStageOverlay(
    stickyClips: List<StickyClipItem>,
    currentTimeMsState: StateFlow<Long>,
    isStickyModeActive: Boolean,
    selectedStickyClipId: String?,
    onSelectStickyClip: (String?) -> Unit,
    onEditStickyClip: (String) -> Unit,
    onDeleteStickyClip: (String) -> Unit,
    onUpdateStickyClip: (String, (StickyClipItem) -> StickyClipItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (stickyClips.isEmpty()) return

    val liveTimeState = remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveTimeState.longValue = t }
    }

    val density = LocalDensity.current
    val boundsMap = remember { HashMap<String, MeasuredStickyBounds>() }
    var showSnapX by remember { mutableStateOf(false) }
    var showSnapY by remember { mutableStateOf(false) }

    val latestClips by rememberUpdatedState(stickyClips)
    val latestSelectedId by rememberUpdatedState(selectedStickyClipId)
    val latestOnSelect by rememberUpdatedState(onSelectStickyClip)
    val latestOnUpdate by rememberUpdatedState(onUpdateStickyClip)

    BoxWithConstraints(modifier = modifier.fillMaxSize().clipToBounds()) {
        val stageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val stageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val tMs = liveTimeState.longValue
            boundsMap.clear()
            drawIntoCanvas { c ->
                val native = c.nativeCanvas
                for (clip in stickyClips.sortedBy { it.laneIndex }) {
                    val m = StickyClipRenderer.drawStickyClip(native, clip, size.width, size.height, tMs)
                    if (m != null) boundsMap[clip.id] = m
                }
            }
            if (isStickyModeActive && showSnapX) {
                drawLine(StudioGreen, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
            }
            if (isStickyModeActive && showSnapY) {
                drawLine(StudioGreen, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 2f)
            }
        }

        if (isStickyModeActive) {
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
                                    val b = boundsMap[c.id] ?: return@firstOrNull false
                                    stickyPointInBox(downPos.x, downPos.y, b, padPx = 20f)
                                }
                            val activeTargetId = hitOnDown?.id
                                ?: latestSelectedId?.takeIf { id -> latestClips.any { it.id == id } }
                                ?: latestClips.lastOrNull { boundsMap.containsKey(it.id) }?.id

                            if (hitOnDown != null && hitOnDown.id != latestSelectedId) {
                                latestOnSelect(hitOnDown.id)
                            }
                            if (activeTargetId == null) return@awaitEachGesture

                            val initClip = latestClips.find { it.id == activeTargetId }
                                ?.let { UniversalKeyframeEngine.resolveStickyClipAt(it, currentTimeMsState.value) }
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
                                        showSnapX = false
                                        showSnapY = false
                                        rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.5f, 2.5f)
                                        rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.5f, 2.5f)
                                        latestOnUpdate(activeTargetId) { prev ->
                                            prev.copy(
                                                posX = rawPosX,
                                                posY = rawPosY,
                                                scale = (prev.scale * zoom).coerceIn(0.15f, 12.0f),
                                                rotationDeg = (prev.rotationDeg + rot) % 360f
                                            )
                                        }
                                        pressed.forEach { it.consume() }
                                    } else if (pan != Offset.Zero && movedPx > 3f) {
                                        rawPosX = (rawPosX + pan.x / stageW).coerceIn(-1.5f, 2.5f)
                                        rawPosY = (rawPosY + pan.y / stageH).coerceIn(-1.5f, 2.5f)
                                        val sx = abs(rawPosX - 0.5f) < 0.015f
                                        val sy = abs(rawPosY - 0.5f) < 0.015f
                                        showSnapX = sx
                                        showSnapY = sy
                                        latestOnUpdate(activeTargetId) { prev ->
                                            prev.copy(posX = if (sx) 0.5f else rawPosX, posY = if (sy) 0.5f else rawPosY)
                                        }
                                        pressed.forEach { it.consume() }
                                    }
                                }
                            } finally {
                                showSnapX = false
                                showSnapY = false
                            }
                            if (movedPx < 8f && hitOnDown != null) {
                                latestOnSelect(hitOnDown.id)
                            }
                        }
                    }
            )

            val selectedClip = stickyClips.find { it.id == selectedStickyClipId }
                ?.let { UniversalKeyframeEngine.resolveStickyClipAt(it, liveTimeState.longValue) }
            val selBounds = selectedClip?.let { boundsMap[it.id] }
            if (selectedClip != null && selBounds != null) {
                val padPx = with(density) { 10.dp.toPx() }
                val handleSizeDp = 24.dp
                val handleSizePx = with(density) { handleSizeDp.toPx() }
                val boxW = (selBounds.boxWidth + padPx * 2f).coerceIn(with(density) { 56.dp.toPx() }, stageW * 1.1f)
                val boxH = (selBounds.boxHeight + padPx * 2f).coerceIn(with(density) { 56.dp.toPx() }, stageH * 1.1f)
                val totalW = boxW + handleSizePx
                val totalH = boxH + handleSizePx
                val leftPx = (selBounds.centerX - totalW / 2f).roundToInt()
                val topPx = (selBounds.centerY - totalH / 2f).roundToInt()

                Box(
                    modifier = Modifier
                        .offset { IntOffset(leftPx, topPx) }
                        .size(with(density) { totalW.toDp() }, with(density) { totalH.toDp() })
                        .graphicsLayer { rotationZ = selBounds.rotationDeg }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(with(density) { boxW.toDp() }, with(density) { boxH.toDp() })
                            .border(1.5.dp, StudioCyan)
                    )
                    // Top-Left: Delete
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .border(1.2.dp, StudioRose, CircleShape)
                            .clickable { onDeleteStickyClip(selectedClip.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(StudioIcons.CloseCross, "Delete", tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    // Top-Right: Edit
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .border(1.2.dp, Color.White, CircleShape)
                            .clickable { onEditStickyClip(selectedClip.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(StudioIcons.EditPencil, "Edit", tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    // Bottom-Left: Flip Horizontal
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .size(handleSizeDp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .border(1.2.dp, StudioCyan, CircleShape)
                            .clickable { latestOnUpdate(selectedClip.id) { it.copy(flipX = !it.flipX) } },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⇄", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                                var curX = 0f
                                var curY = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        val cur = latestClips.find { it.id == selectedClip.id }
                                            ?.let { UniversalKeyframeEngine.resolveStickyClipAt(it, currentTimeMsState.value) }
                                            ?: return@detectDragGestures
                                        startScale = cur.scale
                                        startRot = cur.rotationDeg
                                        curX = boxW / 2f
                                        curY = boxH / 2f
                                        startDist = hypot(curX, curY).coerceAtLeast(24f)
                                        startAngle = atan2(curY, curX)
                                    },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        curX += drag.x
                                        curY += drag.y
                                        val dist = hypot(curX, curY).coerceAtLeast(20f)
                                        val ang = atan2(curY, curX)
                                        val nextScale = (startScale * (dist / startDist).coerceIn(0.15f, 8.0f)).coerceIn(0.15f, 12.0f)
                                        var nextRot = (startRot + ((ang - startAngle) * 180.0 / PI).toFloat()) % 360f
                                        if (abs(nextRot) < 4f) nextRot = 0f
                                        latestOnUpdate(selectedClip.id) { it.copy(scale = nextScale, rotationDeg = nextRot) }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(StudioIcons.ResizeRotate, "Resize", tint = Color(0xFF141418), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

private fun stickyPointInBox(px: Float, py: Float, b: MeasuredStickyBounds, padPx: Float): Boolean {
    val dx = px - b.centerX
    val dy = py - b.centerY
    val rad = (-b.rotationDeg * PI / 180.0)
    val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
    val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
    return abs(lx) <= b.boxWidth * 0.5f + padPx && abs(ly) <= b.boxHeight * 0.5f + padPx
}

@Composable
fun StickyActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddSticky: () -> Unit,
    onOpenAiCreator: () -> Unit,
    onImportStickerFile: () -> Unit,
    onImportSelfieAvatar: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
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
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StickyActionTile("Add", StudioIcons.SparklesMagic, StudioCyan, true, onAddSticky)
            StickyActionTile("✦ AI Art", StudioIcons.AiEditChip, Color(0xFFFFD54F), true, onOpenAiCreator)
            StickyActionTile("Avatar", StudioIcons.PersonCutout, Color(0xFFA78BFA), true, onImportSelfieAvatar)
            StickyActionTile("GIF/PNG", StudioIcons.BackgroundImage, Color(0xFF5EEAD4), true, onImportStickerFile)
            StickyActionTile("Edit", StudioIcons.EditPencil, Color.White, hasSelectedClip, onEditSelected)
            StickyActionTile("Split", StudioIcons.Scissors, StudioCyan, canSplit, onSplitSelected)
            StickyActionTile("Copy", StudioIcons.Duplicate, Color.White, hasSelectedClip, onDuplicateSelected)
            StickyActionTile("Delete", StudioIcons.Trash, StudioRose, hasSelectedClip, onDeleteSelected)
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

@Composable
private fun StickyActionTile(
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
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(icon, label, tint = if (enabled) tint else Color(0xFF555562), modifier = Modifier.size(18.dp))
        Text(label, color = if (enabled) Color.White else Color(0xFF5E5E6A), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun StickyEditorPanel(
    clip: StickyClipItem,
    initialTab: Int = 0,
    onUpdateClip: ((StickyClipItem) -> StickyClipItem) -> Unit,
    onAddAiSticky: (String) -> Unit,
    onImportStickerFile: () -> Unit,
    onImportSelfieAvatar: () -> Unit,
    onDone: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var aiPrompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF17171D))
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Tab bar + Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Packs" to 0, "✦ AI / Avatar" to 1, "Motion" to 2, "3D Cam" to 3).forEach { (title, idx) ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) StudioCyan.copy(alpha = 0.22f) else Color(0xFF23232C))
                            .border(1.dp, if (sel) StudioCyan else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { activeTab = idx }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(title, color = if (sel) StudioCyan else Color(0xFFB5B5C2), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
                Icon(StudioIcons.CheckMark, "Done", tint = StudioBg, modifier = Modifier.size(16.dp))
            }
        }

        when (activeTab) {
            // TAB 0: Offline Animated Vector Packs + Emoji
            0 -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StickyClipRenderer.VECTOR_PRESETS.forEach { preset ->
                            val sel = clip.kind == "vector" && clip.vectorPresetId == preset.id
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (sel) Color(0xFF1F3840) else Color(0xFF23232E))
                                    .border(1.dp, if (sel) StudioCyan else Color(0xFF343442), RoundedCornerShape(9.dp))
                                    .clickable {
                                        onUpdateClip {
                                            it.copy(
                                                kind = "vector",
                                                label = preset.label,
                                                vectorPresetId = preset.id,
                                                customVectorJson = "",
                                                accentColorHex = preset.accentHex,
                                                secondaryColorHex = preset.secondaryHex,
                                                loopAnim = preset.defaultLoop
                                            )
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(preset.icon, color = Color(preset.accentHex), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(preset.label, color = Color.White, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StickyClipRenderer.QUICK_EMOJIS.forEach { em ->
                            val sel = clip.kind == "emoji" && clip.emoji == em
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) StudioCyan.copy(alpha = 0.25f) else Color(0xFF23232E))
                                    .border(1.dp, if (sel) StudioCyan else Color.Transparent, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onUpdateClip { it.copy(kind = "emoji", emoji = em, label = em, customVectorJson = "") }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(em, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }

            // TAB 1: ✦ Create AI Sticker + Selfie Die-Cut Avatar + Import GIF/PNG
            1 -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        value = aiPrompt,
                        onValueChange = { aiPrompt = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                        cursorBrush = SolidColor(Color(0xFFFFD54F)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF121218))
                            .border(1.dp, Color(0xFFFFD54F).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        decorationBox = { inner ->
                            if (aiPrompt.isBlank()) {
                                Text("Describe sticker (e.g. Gold Crown, Neon Fire Ring, BOOM Comic, VIP Badge...)", color = Color(0xFF777786), fontSize = 11.sp)
                            }
                            inner()
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFFD54F))
                                .clickable {
                                    onAddAiSticky(aiPrompt.trim().ifBlank { "Neon Sparkle VIP" })
                                    aiPrompt = ""
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✦ Generate AI Sticker", color = Color(0xFF141418), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2E2248))
                                .border(1.dp, Color(0xFFA78BFA), RoundedCornerShape(8.dp))
                                .clickable(onClick = onImportSelfieAvatar)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Selfie Avatar", color = Color(0xFFE9D5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF134E4A))
                                .border(1.dp, StudioCyan, RoundedCornerShape(8.dp))
                                .clickable(onClick = onImportStickerFile)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("GIF / PNG", color = Color(0xFFCCFBF1), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // TAB 2: Motion (In / Out / Loop / Speed)
            2 -> {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Loop:", color = Color(0xFFA8A8B8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        listOf("none", "pulse", "float", "spin", "wiggle", "bounce").forEach { lp ->
                            val sel = clip.loopAnim == lp
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) StudioCyan else Color(0xFF252530))
                                    .clickable { onUpdateClip { it.copy(loopAnim = lp) } }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(lp.replaceFirstChar { it.uppercase() }, color = if (sel) StudioBg else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("In:", color = Color(0xFFA8A8B8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        listOf("none", "pop", "fade", "slide_up", "zoom_in", "spin_in").forEach { aIn ->
                            val sel = clip.animIn == aIn
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) Color.White else Color(0xFF252530))
                                    .clickable { onUpdateClip { it.copy(animIn = aIn) } }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(aIn.replace('_', ' '), color = if (sel) StudioBg else Color(0xFFD0D0DC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    StickyCompactSlider("Speed", clip.animSpeed.coerceIn(0.25f, 3.0f), 0.25f..3.0f, String.format(Locale.US, "%.1fx", clip.animSpeed)) { v ->
                        onUpdateClip { it.copy(animSpeed = v) }
                    }
                }
            }

            // TAB 3: 360° 3D Sticky Camera
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("360° 3D Sticky Camera", color = StudioCyan, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (clip.flipX) StudioCyan else Color(0xFF262632))
                                    .clickable { onUpdateClip { it.copy(flipX = !it.flipX) } }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text("Flip H", color = if (clip.flipX) StudioBg else Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF262632))
                                    .clickable {
                                        onUpdateClip {
                                            it.copy(posX = 0.5f, posY = 0.5f, scale = 1.0f, rotationDeg = 0f, rotateXDeg = 0f, rotateYDeg = 0f, opacity = 1f, flipX = false, flipY = false)
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text("Reset", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    StickyCompactSlider("Zoom", clip.scale.coerceIn(0.15f, 12.0f), 0.15f..12.0f, "${(clip.scale * 100f).roundToInt()}%") { v ->
                        onUpdateClip { it.copy(scale = v) }
                    }
                    StickyCompactSlider("Rot Z", clip.rotationDeg.coerceIn(-360f, 360f), -360f..360f, "${clip.rotationDeg.roundToInt()}°") { v ->
                        onUpdateClip { it.copy(rotationDeg = v) }
                    }
                    StickyCompactSlider("3D X", clip.rotateXDeg.coerceIn(-180f, 180f), -180f..180f, "${clip.rotateXDeg.roundToInt()}°") { v ->
                        onUpdateClip { it.copy(rotateXDeg = v) }
                    }
                    StickyCompactSlider("3D Y", clip.rotateYDeg.coerceIn(-180f, 180f), -180f..180f, "${clip.rotateYDeg.roundToInt()}°") { v ->
                        onUpdateClip { it.copy(rotateYDeg = v) }
                    }
                    StickyCompactSlider("Alpha", clip.opacity.coerceIn(0.05f, 1.0f), 0.05f..1.0f, "${(clip.opacity * 100f).roundToInt()}%") { v ->
                        onUpdateClip { it.copy(opacity = v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickyCompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = Color(0xFFB5B5C5), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(42.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).height(24.dp),
            colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
        )
        Text(display, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
    }
}
