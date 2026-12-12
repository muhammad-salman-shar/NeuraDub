package com.neurasamu.build.neura_dub.ui.components.multitrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.KeyframeEvaluator
import com.neurasamu.build.neura_dub.model.LayerBlendMode
import com.neurasamu.build.neura_dub.model.MaskShapeType
import com.neurasamu.build.neura_dub.model.MaskSpace
import com.neurasamu.build.neura_dub.model.TimelineClip
import com.neurasamu.build.neura_dub.model.TimelineTrack
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Unlimited Vertical Multi-Track Timeline with Track Headers (Eye / Mute / Lock),
 * Zoom Controls, Synchronized Horizontal Scrolling, and Keyframe Diamond Markers (◆) on Clips.
 */
@Composable
fun MultiTrackTimelineView(
    tracks: List<TimelineTrack>,
    totalDurationMs: Long,
    currentTimeMsState: StateFlow<Long>,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit,
    onSeekMs: (Long) -> Unit,
    onPausePlayback: () -> Unit,
    onToggleTrackVisible: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onMoveClipMs: (String, Long) -> Unit,
    onAddNewTrackClick: () -> Unit
) {
    val density = LocalDensity.current
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    val pxPerSecDp = (64f * zoomScale).coerceIn(28f, 220f)
    val pxPerSec = with(density) { pxPerSecDp.dp.toPx() }.coerceAtLeast(1f)
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val liveMsState = remember { mutableLongStateOf(currentTimeMsState.value) }
    LaunchedEffect(currentTimeMsState) {
        currentTimeMsState.collect { t -> liveMsState.longValue = t }
    }

    val maxTrackEnd = tracks.flatMap { it.clips }.maxOfOrNull { it.timelineEndMs } ?: 0L
    val timelineDurMs = maxOf(totalDurationMs, maxTrackEnd + 1000L, 4000L)
    val contentWidthDp = ((timelineDurMs / 1000f) * pxPerSecDp + 120f).dp
    val headerWidthDp = 86.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF101015))
            .border(1.dp, Color(0xFF252530), RoundedCornerShape(10.dp))
    ) {
        // Mini Ruler & Zoom Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF16161E))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${tracks.size} Tracks",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(StudioCyan.copy(alpha = 0.18f))
                        .border(1.dp, StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        .clickable(onClick = onAddNewTrackClick)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("+ Overlay Track", color = StudioCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniZoomChip("-") { zoomScale = (zoomScale / 1.35f).coerceIn(0.45f, 3.4f) }
                Text("${(zoomScale * 100).roundToInt()}%", color = Color(0xFFA8A8B8), fontSize = 10.sp)
                MiniZoomChip("+") { zoomScale = (zoomScale * 1.35f).coerceIn(0.45f, 3.4f) }
            }
        }

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clickable(onClick = onAddNewTrackClick)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Tap '+ Overlay Track' to browse any Video or Photo onto an unlimited multi-track layer",
                    color = Color(0xFF9A9AA8),
                    fontSize = 11.5.sp
                )
            }
            return
        }

        // Synchronized Vertical Stack of Unlimited Tracks
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp, max = 185.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().verticalScroll(vScroll)) {
                // Left Fixed Track Headers (Eye / Mute / Lock)
                Column(
                    modifier = Modifier
                        .width(headerWidthDp)
                        .background(Color(0xFF14141B)),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Spacer(Modifier.height(18.dp)) // aligns with time ruler
                    tracks.forEachIndexed { idx, track ->
                        TrackHeaderCell(
                            index = idx + 1,
                            track = track,
                            onToggleVisible = { onToggleTrackVisible(track.trackId) },
                            onToggleMute = { onToggleTrackMute(track.trackId) },
                            onToggleLock = { onToggleTrackLock(track.trackId) }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }

                // Right Horizontally Scrollable Tracks + Time Ruler + Live Playhead
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                ) {
                    Column(
                        modifier = Modifier.width(contentWidthDp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Interactive Time Ruler (Tap/Scrub to seek)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp)
                                .background(Color(0xFF15151D))
                                .pointerInput(pxPerSec, timelineDurMs) {
                                    detectTapGestures { offset ->
                                        onPausePlayback()
                                        val ms = ((offset.x / pxPerSec) * 1000f).toLong().coerceIn(0L, timelineDurMs)
                                        onSeekMs(ms)
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val secStep = if (zoomScale < 0.7f) 2 else 1
                                val totalSecs = (timelineDurMs / 1000L).toInt() + 1
                                for (s in 0..totalSecs step secStep) {
                                    val x = s * pxPerSec
                                    if (x > size.width) break
                                    drawLine(Color(0xFF454555), Offset(x, 6f), Offset(x, size.height), 1.2f)
                                }
                            }
                            val totalSecs = (timelineDurMs / 1000L).toInt() + 1
                            val step = if (zoomScale < 0.7f) 2 else 1
                            for (s in 0..totalSecs step step) {
                                Text(
                                    text = "${s}s",
                                    color = Color(0xFF8C8C9A),
                                    fontSize = 8.5.sp,
                                    modifier = Modifier.offset { IntOffset((s * pxPerSec + 3f).roundToInt(), 1) }
                                )
                            }
                        }

                        // Unlimited Track Rows
                        tracks.forEach { track ->
                            MultiTrackClipLaneRow(
                                track = track,
                                pxPerSec = pxPerSec,
                                selectedClipId = selectedClipId,
                                onSelectClip = onSelectClip,
                                onMoveClipMs = onMoveClipMs
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    // Live Playhead Vertical Needle drawn cleanly without recomposing parent
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val playheadX = (liveMsState.longValue / 1000f) * pxPerSec
                        drawLine(
                            color = Color.White,
                            start = Offset(playheadX, 0f),
                            end = Offset(playheadX, size.height),
                            strokeWidth = 2.4f
                        )
                        drawCircle(
                            color = StudioCyan,
                            radius = 5f,
                            center = Offset(playheadX, 7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniZoomChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFF242430))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TrackHeaderCell(
    index: Int,
    track: TimelineTrack,
    onToggleVisible: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleLock: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (track.isVisible) Color(0xFF1B1B24) else Color(0xFF131318))
            .border(1.dp, Color(0xFF2A2A36), RoundedCornerShape(6.dp))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "T$index · Z${track.zIndex}",
            color = if (track.isVisible) Color.White else Color(0xFF666674),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HeaderFlagPill(if (track.isVisible) "V" else "H", active = track.isVisible, activeColor = StudioCyan, onClick = onToggleVisible)
            HeaderFlagPill(if (track.isMuted) "M" else "A", active = !track.isMuted, activeColor = Color(0xFF8BE28B), onClick = onToggleMute)
            HeaderFlagPill(if (track.isLocked) "L" else "U", active = track.isLocked, activeColor = StudioAmber, onClick = onToggleLock)
        }
    }
}

@Composable
private fun HeaderFlagPill(
    tag: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 21.dp, height = 16.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor.copy(alpha = 0.22f) else Color(0xFF262630))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = tag,
            color = if (active) activeColor else Color(0xFF777786),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun MultiTrackClipLaneRow(
    track: TimelineTrack,
    pxPerSec: Float,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit,
    onMoveClipMs: (String, Long) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .background(if (track.isLocked) Color(0xFF15131A) else Color(0xFF121218))
    ) {
        track.clips.forEach { clip ->
            MultiTrackClipTile(
                clip = clip,
                pxPerSec = pxPerSec,
                isSelected = clip.clipId == selectedClipId,
                isLocked = track.isLocked,
                isVisible = track.isVisible,
                onSelect = { onSelectClip(clip.clipId) },
                onMoveMs = { newStart -> onMoveClipMs(clip.clipId, newStart) }
            )
        }
    }
}

@Composable
private fun MultiTrackClipTile(
    clip: TimelineClip,
    pxPerSec: Float,
    isSelected: Boolean,
    isLocked: Boolean,
    isVisible: Boolean,
    onSelect: () -> Unit,
    onMoveMs: (Long) -> Unit
) {
    val startPx = ((clip.timelineStartMs / 1000f) * pxPerSec).roundToInt()
    val widthPx = ((clip.durationMs / 1000f) * pxPerSec).coerceAtLeast(36f)
    val widthDp = with(LocalDensity.current) { widthPx.toDp() }
    val latestClip by rememberUpdatedState(clip)
    val latestMove by rememberUpdatedState(onMoveMs)
    var dragAccumPx by remember(clip.clipId) { mutableFloatStateOf(0f) }

    val kfTimestamps = remember(clip.keyframeChannels, clip.timelineStartMs) {
        KeyframeEvaluator.allGlobalKeyframeTimestampsMs(clip)
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(startPx + dragAccumPx.roundToInt(), 2) }
            .width(widthDp)
            .height(38.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(
                when {
                    !isVisible -> Color(0xFF1D1D24)
                    isSelected -> Color(0xFF193746)
                    else -> Color(0xFF232332)
                }
            )
            .border(
                width = if (isSelected) 1.6.dp else 1.dp,
                color = if (isSelected) StudioCyan else Color(0xFF3A3A4C),
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onSelect)
            .pointerInput(clip.clipId, isLocked, pxPerSec) {
                if (!isLocked) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumPx = 0f },
                        onDragCancel = { dragAccumPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumPx += dragAmount
                        },
                        onDragEnd = {
                            val deltaMs = ((dragAccumPx / pxPerSec) * 1000f).toLong()
                            dragAccumPx = 0f
                            if (deltaMs != 0L) {
                                latestMove((latestClip.timelineStartMs + deltaMs).coerceAtLeast(0L))
                            }
                        }
                    )
                }
            }
    ) {
        // Clip label & micro-badges (Blend / World-Mask / Blur)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = clip.label,
                color = if (isVisible) Color.White else Color(0xFF7A7A88),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val tags = buildList {
                if (clip.blendMode != LayerBlendMode.NORMAL) add(clip.blendMode.label)
                if (clip.maskConfig.shape != MaskShapeType.NONE) {
                    add(if (clip.maskConfig.space == MaskSpace.WORLD) "W-Mask" else "Mask")
                }
                if (clip.baseBlurRadius > 0.5f) add("Blur")
            }.joinToString(" · ")
            if (tags.isNotEmpty()) {
                Text(
                    text = tags,
                    color = StudioAmber,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Visible Diamond Markers (◆) rendered directly on the clip at every keyframe timestamp
        if (kfTimestamps.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height - 8f
                val r = 5.5f
                kfTimestamps.forEach { globalKfMs ->
                    val localMs = (globalKfMs - clip.timelineStartMs).coerceIn(0L, clip.durationMs)
                    val kx = ((localMs / 1000f) * pxPerSec).coerceIn(r, (size.width - r).coerceAtLeast(r))
                    val diamond = Path().apply {
                        moveTo(kx, cy - r)
                        lineTo(kx + r, cy)
                        lineTo(kx, cy + r)
                        lineTo(kx - r, cy)
                        close()
                    }
                    drawPath(diamond, color = StudioAmber)
                }
            }
        }
    }
}
