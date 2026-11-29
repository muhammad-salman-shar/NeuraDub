package com.neurasamu.build.neura_dub.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.ceil
import kotlin.math.roundToInt

// Tunable InShot Timeline Constants
object InShotTimelineConstants {
    const val PX_PER_SECOND_DP = 64f
    const val FILMSTRIP_HEIGHT_DP = 56
    const val PLUS_BUTTON_SIZE_DP = 46
    const val MUTE_BUTTON_WIDTH_DP = 48
    const val HANDLE_WIDTH_DP = 18
    const val PLAYHEAD_WIDTH_DP = 3
    const val MIN_CLIP_DURATION_SEC = 0.1f
    val BG_COLOR = Color(0xFF141414)
    val RULER_TEXT_COLOR = Color(0xFF888888)
}

@Composable
fun InShotCenterTimeline(
    project: StudioProject,
    totalDurationMs: Long,
    currentTimeMsState: StateFlow<Long>,
    isPlaying: Boolean,
    filmstripThumbs: List<Bitmap>,
    showAudioLanes: Boolean,
    selectedVideoClipId: String?,
    isVideoClipSelected: Boolean,
    selectedAudioClipId: String?,
    onUserScrubTimeMs: (Long) -> Unit,
    onPausePlayback: () -> Unit,
    onAppendVideoClick: () -> Unit,
    onToggleMuteActiveVideoClip: () -> Unit,
    onTapVideoClip: (String) -> Unit,
    onDeselectAllClips: () -> Unit,
    onLiveTrimVideoClip: (String, Float, Float, Long) -> Unit,
    onCommitTrimSnapshot: () -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onMoveAudioClip: (String, Float) -> Unit
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    val pxPerSecDp = InShotTimelineConstants.PX_PER_SECOND_DP.dp
    val pxPerSec = with(density) { pxPerSecDp.toPx() }.coerceAtLeast(1f)
    val totalDurationSec = (totalDurationMs / 1000f).coerceAtLeast(0.1f)
    val totalStripWidthDp = (totalDurationSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp
    val totalStripWidthPx = (totalDurationSec * pxPerSec).coerceAtLeast(1f)

    // Guard flag so programmatic scroll during playback NEVER triggers user-seek
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestTotalDurMs by rememberUpdatedState(totalDurationMs)
    val latestOnUserScrub by rememberUpdatedState(onUserScrubTimeMs)
    val latestOnPause by rememberUpdatedState(onPausePlayback)

    // 1. User Swipe / Scroll -> Update time & live-seek preview video at 60fps
    LaunchedEffect(scrollState, pxPerSec) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, inProgress) ->
                if (isProgrammaticScroll) return@collect
                if (inProgress && latestIsPlaying) {
                    latestOnPause()
                }
                if (inProgress || !latestIsPlaying) {
                    val timeSec = (scrollPx.toFloat() / pxPerSec).coerceIn(0f, latestTotalDurMs / 1000f)
                    val targetMs = (timeSec * 1000f).toLong().coerceIn(0L, latestTotalDurMs)
                    latestOnUserScrub(targetMs)
                }
            }
    }

    // 2. Playback -> Drive scrollState smoothly from hardware clock at 60fps
    val currentTimeMs by currentTimeMsState.collectAsState()
    LaunchedEffect(currentTimeMs, isPlaying, pxPerSec) {
        if (isPlaying && !scrollState.isScrollInProgress) {
            val targetScrollPx = ((currentTimeMs / 1000f) * pxPerSec)
                .roundToInt()
                .coerceIn(0, scrollState.maxValue)
            isProgrammaticScroll = true
            try {
                scrollState.scrollTo(targetScrollPx)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    val clips = project.effectiveVideoClips()
    val activeClip = clips.find { it.id == selectedVideoClipId } ?: clips.firstOrNull()
    val isMuted = activeClip?.isMuted ?: false

    val audioClips = project.editState.audioClips
    val distinctLanes = audioClips.map { it.laneIndex }.distinct().sortedDescending()
    val lanePalette = listOf(
        Color(0xFFE57373),
        Color(0xFF9575CD),
        Color(0xFF4DB6AC),
        Color(0xFFFFB74D)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InShotTimelineConstants.BG_COLOR)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDeselectAllClips() })
            }
            .padding(top = 6.dp, bottom = 8.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val halfViewportDp = maxWidth / 2f
            val leftControlsWidthDp = (InShotTimelineConstants.PLUS_BUTTON_SIZE_DP + InShotTimelineConstants.MUTE_BUTTON_WIDTH_DP + 14).dp
            val startSpacerDp = (halfViewportDp - leftControlsWidthDp).coerceAtLeast(8.dp)

            // Horizontally Scrollable Timeline Track (Filmstrip + Ruler + Stacked Audio Lanes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.Bottom
            ) {
                Spacer(modifier = Modifier.width(startSpacerDp))

                // Left Controls: Red-Pink Gradient '+' Button & 'Mute Clip' Button
                Row(
                    modifier = Modifier.padding(bottom = 18.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(InShotTimelineConstants.PLUS_BUTTON_SIZE_DP.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFF2E63), Color(0xFFFF5E7E))
                                )
                            )
                            .clickable(onClick = onAppendVideoClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Column(
                        modifier = Modifier
                            .width(InShotTimelineConstants.MUTE_BUTTON_WIDTH_DP.dp)
                            .height(InShotTimelineConstants.PLUS_BUTTON_SIZE_DP.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (isMuted) StudioRose.copy(alpha = 0.22f) else StudioSurfaceElevated)
                            .border(
                                1.dp,
                                if (isMuted) StudioRose else Color(0xFF333333),
                                RoundedCornerShape(9.dp)
                            )
                            .clickable(onClick = onToggleMuteActiveVideoClip)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isMuted) "🔇" else "🔊",
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (isMuted) "Unmute" else "Mute Clip",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMuted) StudioRose else TextSecondary,
                            fontSize = 8.sp,
                            maxLines = 1
                        )
                    }
                }

                // Main Scrollable Track Column (Audio Lanes if in Audio mode + Video Filmstrip + Ruler)
                Column(
                    modifier = Modifier.width(totalStripWidthDp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Stacked Audio Lanes (Only visible in Audio section)
                    if (showAudioLanes && distinctLanes.isNotEmpty()) {
                        distinctLanes.forEach { laneIdx ->
                            val clipsInLane = audioClips.filter { it.laneIndex == laneIdx }
                            val laneColor = lanePalette[laneIdx % lanePalette.size]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                            ) {
                                clipsInLane.forEach { ac ->
                                    val isSel = ac.id == selectedAudioClipId
                                    val startDp = ((ac.startMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
                                    val widthDp = ((ac.durationMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP)
                                        .coerceAtLeast(28f).dp

                                    Box(
                                        modifier = Modifier
                                            .offset(x = startDp)
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(laneColor.copy(alpha = if (isSel) 0.96f else 0.80f))
                                            .border(
                                                width = if (isSel) 2.5.dp else 1.dp,
                                                color = if (isSel) Color.White else laneColor,
                                                shape = RoundedCornerShape(7.dp)
                                            )
                                            .pointerInput(ac.id) {
                                                detectTapGestures(onTap = { onSelectAudioClip(ac.id) })
                                            }
                                            .pointerInput(ac.id, totalStripWidthPx) {
                                                detectHorizontalDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    onSelectAudioClip(ac.id)
                                                    onMoveAudioClip(ac.id, dragAmount / totalStripWidthPx)
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ac.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Canvas(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(0.75f)
                                            ) {
                                                val peaks = ac.waveformPeaks.ifEmpty { List(16) { 0.4f } }
                                                val step = size.width / peaks.size
                                                val cy = size.height / 2f
                                                for (i in peaks.indices) {
                                                    val h = (size.height * peaks[i]).coerceAtLeast(3f)
                                                    val x = i * step + step * 0.5f
                                                    drawLine(
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        start = Offset(x, cy - h / 2f),
                                                        end = Offset(x, cy + h / 2f),
                                                        strokeWidth = (step * 0.45f).coerceAtLeast(2f),
                                                        cap = StrokeCap.Round
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Video Filmstrip Clips Row (64dp per second, Tap to Select + Live Trim Handles)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(InShotTimelineConstants.FILMSTRIP_HEIGHT_DP.dp)
                            .background(Color.Black)
                    ) {
                        clips.forEach { clip ->
                            val span = (clip.trimEndRatio - clip.trimStartRatio).coerceIn(0.01f, 1f)
                            val effSec = ((clip.durationMs * span) / 1000f).coerceAtLeast(InShotTimelineConstants.MIN_CLIP_DURATION_SEC)
                            val clipWidthDp = (effSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp
                            val isSelected = isVideoClipSelected && (clip.id == selectedVideoClipId || clips.size == 1)

                            VideoFilmstripClipBox(
                                clip = clip,
                                clipWidthDp = clipWidthDp,
                                effectiveSec = effSec,
                                isSelected = isSelected,
                                showAudioTint = showAudioLanes,
                                filmstripThumbs = filmstripThumbs,
                                pxPerSec = pxPerSec,
                                onTapClip = { onTapVideoClip(clip.id) },
                                onHandleGrabbed = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onCommitTrimSnapshot()
                                },
                                onLiveTrim = { newStartRatio, newEndRatio, edgeLocalMs ->
                                    onLiveTrimVideoClip(clip.id, newStartRatio, newEndRatio, edgeLocalMs)
                                }
                            )
                        }
                    }

                    // Precision Time Ruler ("00:00 · 00:02 · 00:04" + dot at odd seconds)
                    InShotTimeRuler(
                        totalDurationSec = totalDurationSec,
                        pxPerSecDp = InShotTimelineConstants.PX_PER_SECOND_DP
                    )
                }

                // Right 50% Viewport Padding so the last frame can scroll to center playhead
                Spacer(modifier = Modifier.width(halfViewportDp))
            }

            // FIXED 3dp WHITE VERTICAL PLAYHEAD LINE AT EXACT HORIZONTAL CENTER (NEVER MOVES!)
            val audioExtraHeightDp = if (showAudioLanes && distinctLanes.isNotEmpty()) {
                (distinctLanes.size * 38).dp
            } else {
                0.dp
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(InShotTimelineConstants.PLAYHEAD_WIDTH_DP.dp)
                    .height((InShotTimelineConstants.FILMSTRIP_HEIGHT_DP + 16).dp + audioExtraHeightDp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White)
            )
        }

        // Bottom Timecode Row: Bold White Current Time (Left) | Grey Total Duration (Right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatInShotTimecode(currentTimeMs / 1000f),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp
            )
            Text(
                text = formatInShotTimecode(totalDurationMs / 1000f),
                style = MaterialTheme.typography.labelMedium,
                color = InShotTimelineConstants.RULER_TEXT_COLOR,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun VideoFilmstripClipBox(
    clip: VideoClipItem,
    clipWidthDp: androidx.compose.ui.unit.Dp,
    effectiveSec: Float,
    isSelected: Boolean,
    showAudioTint: Boolean,
    filmstripThumbs: List<Bitmap>,
    pxPerSec: Float,
    onTapClip: () -> Unit,
    onHandleGrabbed: () -> Unit,
    onLiveTrim: (Float, Float, Long) -> Unit
) {
    val latestClip by rememberUpdatedState(clip)
    val latestOnLiveTrim by rememberUpdatedState(onLiveTrim)
    val latestOnGrab by rememberUpdatedState(onHandleGrabbed)

    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .width(clipWidthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(
                width = if (isSelected) 3.5.dp else 1.dp,
                color = if (isSelected) Color.White else Color(0xFF2E2E2E),
                shape = RoundedCornerShape(8.dp)
            )
            .pointerInput(clip.id) {
                detectTapGestures(onTap = { onTapClip() })
            }
    ) {
        // Filmstrip Thumbnails Row
        Row(modifier = Modifier.fillMaxSize()) {
            val tileCount = ceil((effectiveSec / 2f).toDouble()).toInt().coerceAtLeast(1)
            for (t in 0 until tileCount) {
                val bmp = if (filmstripThumbs.isNotEmpty()) {
                    filmstripThumbs[t % filmstripThumbs.size]
                } else {
                    null
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (t % 2 == 0) Color(0xFF1E1E1E) else Color(0xFF161616))
                    )
                }
            }
        }

        if (showAudioTint) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioViolet.copy(alpha = 0.28f))
            )
        }

        // Top-Right Duration Badge inside selected clip (matching video_3.mp4)
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = (InShotTimelineConstants.HANDLE_WIDTH_DP + 4).dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = formatInShotTimecode(effectiveSec),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // LEFT TRIM HANDLE (White rounded bar with '|' icon)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(InShotTimelineConstants.HANDLE_WIDTH_DP.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = {
                                dragAccumPx = 0f
                                latestOnGrab()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val c = latestClip
                                val durSec = (c.durationMs / 1000f).coerceAtLeast(0.2f)
                                val deltaRatio = dragAmount.x / (durSec * pxPerSec)
                                val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.01f, 0.9f)
                                val newStart = (c.trimStartRatio + deltaRatio)
                                    .coerceIn(0f, (c.trimEndRatio - minSpanRatio).coerceAtLeast(0f))
                                val edgeMs = (newStart * c.durationMs).toLong()
                                latestOnLiveTrim(newStart, c.trimEndRatio, edgeMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF1E1E1E))
                )
            }

            // RIGHT TRIM HANDLE (White rounded bar with '>' chevron icon)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(InShotTimelineConstants.HANDLE_WIDTH_DP.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = {
                                dragAccumPx = 0f
                                latestOnGrab()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val c = latestClip
                                val durSec = (c.durationMs / 1000f).coerceAtLeast(0.2f)
                                val deltaRatio = dragAmount.x / (durSec * pxPerSec)
                                val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.01f, 0.9f)
                                val newEnd = (c.trimEndRatio + deltaRatio)
                                    .coerceIn((c.trimStartRatio + minSpanRatio).coerceAtMost(1f), 1f)
                                val edgeMs = (newEnd * c.durationMs).toLong()
                                latestOnLiveTrim(c.trimStartRatio, newEnd, edgeMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(8.dp, 14.dp)) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.25f, size.height * 0.15f)
                        lineTo(size.width * 0.80f, size.height * 0.50f)
                        lineTo(size.width * 0.25f, size.height * 0.85f)
                    }
                    drawPath(
                        path = path,
                        color = Color(0xFF1E1E1E),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun InShotTimeRuler(
    totalDurationSec: Float,
    pxPerSecDp: Float
) {
    val maxSec = ceil(totalDurationSec.toDouble()).toInt().coerceAtLeast(1)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        for (sec in 0..maxSec) {
            val offsetDp = (sec * pxPerSecDp).dp
            if (sec % 2 == 0) {
                Text(
                    text = formatRulerLabel(sec),
                    color = InShotTimelineConstants.RULER_TEXT_COLOR,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.offset(x = offsetDp)
                )
            } else {
                Text(
                    text = "·",
                    color = InShotTimelineConstants.RULER_TEXT_COLOR,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.offset(x = offsetDp)
                )
            }
        }
    }
}

private fun formatRulerLabel(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format("%02d:%02d", mins, secs)
}

private fun formatInShotTimecode(seconds: Float): String {
    val safe = seconds.coerceAtLeast(0f)
    val mins = (safe / 60f).toInt()
    val remSec = safe - (mins * 60f)
    return String.format("%d:%04.1f", mins, remSec)
}
