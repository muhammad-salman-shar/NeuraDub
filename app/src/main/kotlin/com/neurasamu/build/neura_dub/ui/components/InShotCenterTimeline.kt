package com.neurasamu.build.neura_dub.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.withTimeoutOrNull
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.audio.WaveformPeakCache
import com.neurasamu.build.neura_dub.audio.WaveformEnergyCache
import com.neurasamu.build.neura_dub.audio.InShotWaveformConstants
import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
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
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.LiveRecordingState
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * NON-DESTRUCTIVE CURTAIN / REVEAL TRIM DIAGRAM:
 *
 *  |<- Left Curtain ->|[======== Visible Window ========]|<- Right Curtain ->|
 *  0               inPoint                           outPoint          sourceDuration
 *  [ghost thumbnails] [||  clear video filmstrip   > ] [ghost thumbnails]
 *
 * - Full original filmstrip [sourceMinRatio..sourceMaxRatio] NEVER moves, scales, or crops!
 * - Dragging left handle inward expands Left Curtain (hides start); dragging outward shrinks it (reveals start).
 * - Dragging right handle inward expands Right Curtain (hides end); dragging outward shrinks it (reveals end).
 * - On release, if REANCHOR_ON_RELEASE is true, scroll smoothly eases (200ms) so inPoint aligns to center playhead.
 */
object InShotTimelineConstants {
    const val PX_PER_SECOND_DP = 64f
    const val FILMSTRIP_HEIGHT_DP = 56
    const val PLUS_BUTTON_SIZE_DP = 46
    const val MUTE_BUTTON_WIDTH_DP = 28
    const val HANDLE_WIDTH_DP = 18
    const val PLAYHEAD_WIDTH_DP = 3
    const val MIN_CLIP_DURATION_SEC = 0.1f
    const val SPLIT_DIVIDER_GAP_DP = 3
    const val REANCHOR_ON_RELEASE = true
    val BG_COLOR = Color(0xFF141414)
    val CURTAIN_COLOR = Color(0xE0262626) // rgba(38, 38, 38, 0.88)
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
    liveRecording: LiveRecordingState = LiveRecordingState(),
    onUserScrubTimeMs: (Long) -> Unit,
    onPausePlayback: () -> Unit,
    onAppendVideoClick: () -> Unit,
    onToggleMuteActiveVideoClip: () -> Unit,
    onTapVideoClip: (String) -> Unit,
    onDeselectAllClips: () -> Unit,
    onLiveTrimVideoClip: (String, Float, Float, Long) -> Unit,
    onCommitTrimSnapshot: () -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onLiveTrimAudioClipLeft: (String, Long, Float) -> Boolean,
    onLiveTrimAudioClipRight: (String, Long, Float) -> Boolean,
    proxyStatusChipText: String? = null,
    onHitTestReport: (String) -> Unit = {},
    onReorderVideoClips: (Int, Int) -> Unit = { _, _ -> },
    onMoveAudioClipToTimeAndLane: (String, Long, Int, Float) -> Boolean
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val pxPerSecDp = InShotTimelineConstants.PX_PER_SECOND_DP.dp
    val pxPerSec = with(density) { pxPerSecDp.toPx() }.coerceAtLeast(1f)
    val totalDurationSec = (totalDurationMs / 1000f).coerceAtLeast(0.1f)
    val totalStripWidthPx = (totalDurationSec * pxPerSec).coerceAtLeast(1f)

    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var isDraggingTrimHandle by remember { mutableStateOf(false) }
    var extraTracksExpanded by remember { mutableStateOf(false) }
    var hoveredAudioLane by remember { mutableStateOf<Int?>(null) }
    var isVideoReorderMode by remember { mutableStateOf(false) }
    var reorderDragIndex by remember { mutableIntStateOf(-1) }
    var reorderHoverIndex by remember { mutableIntStateOf(-1) }
    var reorderDragOffsetX by remember { mutableStateOf(0f) }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestTotalDurMs by rememberUpdatedState(totalDurationMs)
    val latestClips by rememberUpdatedState(project.effectiveVideoClips())
    val latestOnUserScrub by rememberUpdatedState(onUserScrubTimeMs)
    val latestOnPause by rememberUpdatedState(onPausePlayback)

    // Convert scroll pixel offset into active visible global timeMs (skipping trimmed curtains)
    fun scrollPxToVisibleGlobalMs(scrollPx: Int): Long {
        val clips = latestClips
        var accFullPx = 0f
        var accVisibleMs = 0L
        for (c in clips) {
            val segSourceSec = ((c.sourceMaxRatio - c.sourceMinRatio).coerceIn(0.01f, 1f) * c.durationMs) / 1000f
            val segFullPx = segSourceSec * pxPerSec
            val leftCurtainPx = (((c.trimStartRatio - c.sourceMinRatio).coerceAtLeast(0f) * c.durationMs) / 1000f) * pxPerSec
            val visiblePx = (c.visibleDurationMs() / 1000f) * pxPerSec

            if (scrollPx <= accFullPx + segFullPx || c == clips.last()) {
                val localPxInSeg = (scrollPx - accFullPx).coerceIn(0f, segFullPx)
                val visibleOffsetPx = (localPxInSeg - leftCurtainPx).coerceIn(0f, visiblePx)
                val visibleOffsetMs = ((visibleOffsetPx / pxPerSec) * 1000f).toLong()
                return (accVisibleMs + visibleOffsetMs).coerceIn(0L, latestTotalDurMs)
            }
            accFullPx += segFullPx
            accVisibleMs += c.visibleDurationMs()
        }
        return 0L
    }

    // Convert visible global timeMs into scroll pixel offset (accounting for left curtains)
    fun visibleGlobalMsToScrollPx(globalMs: Long): Int {
        val clips = latestClips
        var accFullPx = 0f
        var accVisibleMs = 0L
        for (c in clips) {
            val segSourceSec = ((c.sourceMaxRatio - c.sourceMinRatio).coerceIn(0.01f, 1f) * c.durationMs) / 1000f
            val segFullPx = segSourceSec * pxPerSec
            val leftCurtainPx = (((c.trimStartRatio - c.sourceMinRatio).coerceAtLeast(0f) * c.durationMs) / 1000f) * pxPerSec
            val visDurMs = c.visibleDurationMs()

            if (globalMs <= accVisibleMs + visDurMs || c == clips.last()) {
                val offsetInVisMs = (globalMs - accVisibleMs).coerceIn(0L, visDurMs)
                val targetPx = accFullPx + leftCurtainPx + ((offsetInVisMs / 1000f) * pxPerSec)
                return targetPx.roundToInt().coerceAtLeast(0)
            }
            accFullPx += segFullPx
            accVisibleMs += visDurMs
        }
        return 0
    }

    // 1. User Swipe / Scroll -> Update time & live-seek preview video
    LaunchedEffect(scrollState, pxPerSec) {
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, inProgress) ->
                if (isProgrammaticScroll || isDraggingTrimHandle) return@collect
                if (inProgress && latestIsPlaying) {
                    latestOnPause()
                }
                if (inProgress || !latestIsPlaying) {
                    val targetMs = scrollPxToVisibleGlobalMs(scrollPx)
                    latestOnUserScrub(targetMs)
                }
            }
    }

    // 2. Playback -> Drive scrollState smoothly from hardware clock at 60fps
    val currentTimeMs by currentTimeMsState.collectAsState()
    LaunchedEffect(currentTimeMs, isPlaying, pxPerSec) {
        if (isPlaying && !scrollState.isScrollInProgress && !isDraggingTrimHandle) {
            val targetScrollPx = visibleGlobalMsToScrollPx(currentTimeMs)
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

    // Full un-cropped source width across all clips so filmstrip thumbnails NEVER shift during trim
    val fullSourceStripWidthDp = clips.sumOf { c ->
        val spanSec = ((c.sourceMaxRatio - c.sourceMinRatio).coerceIn(0.01f, 1f) * c.durationMs) / 1000.0
        (spanSec * InShotTimelineConstants.PX_PER_SECOND_DP).toInt()
    }.coerceAtLeast(32).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InShotTimelineConstants.BG_COLOR)
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    if (extraTracksExpanded) extraTracksExpanded = false
                    if (isVideoReorderMode) {
                        isVideoReorderMode = false
                        reorderDragIndex = -1
                        reorderHoverIndex = -1
                    }
                    onDeselectAllClips()
                })
            }
            .padding(top = 6.dp, bottom = 8.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val timelineViewportWidthDp = maxWidth
            val halfViewportDp = timelineViewportWidthDp / 2f
            val leftControlsWidthDp = (InShotTimelineConstants.PLUS_BUTTON_SIZE_DP + InShotTimelineConstants.MUTE_BUTTON_WIDTH_DP + 14).dp
            val startSpacerDp = (halfViewportDp - leftControlsWidthDp).coerceAtLeast(8.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.Bottom
            ) {
                Spacer(modifier = Modifier.width(startSpacerDp))

                // Left Controls: Red-Pink Gradient '+' Button & Vector 'Mute Clip' Button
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

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .semantics {
                                contentDescription = if (isMuted) "Unmute video clip" else "Mute video clip"
                            }
                            .clickable(onClick = onToggleMuteActiveVideoClip),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 28.dp, height = 25.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isMuted) StudioRose.copy(alpha = 0.22f) else StudioSurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isMuted) StudioRose else Color(0xFF333333),
                                    RoundedCornerShape(7.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isMuted) StudioIcons.VolumeOff else StudioIcons.VolumeOn,
                                contentDescription = if (isMuted) "Unmute video clip" else "Mute video clip",
                                tint = if (isMuted) StudioRose.copy(alpha = 0.72f) else Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                // Main Scrollable Track Column (Audio Lanes + Non-Destructive Curtain Filmstrip + Ruler)
                Column(
                    modifier = Modifier.width(fullSourceStripWidthDp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // TASK 3, 4, 7 & 8: Keyed audio clips, fixed 3-row viewport + collapsed sliver bar for tracks 4..5
                    LaunchedEffect(audioClips) {
                        val ids = audioClips.map { it.id }
                        if (ids.size != ids.distinct().size) {
                            android.util.Log.w("NeuraDubTimeline", "Duplicate clip IDs in state: $ids")
                        }
                    }

                    if (showAudioLanes) {
                        val allLanes = if (liveRecording.isActive) {
                            (distinctLanes + liveRecording.laneIndex).distinct().sortedDescending().take(AudioTimelineConstants.MAX_AUDIO_TRACKS)
                        } else {
                            distinctLanes.sortedDescending().take(AudioTimelineConstants.MAX_AUDIO_TRACKS)
                        }
                        val topThreeLanes = allLanes.take(3)
                        val extraCollapsedLanes = allLanes.drop(3)

                        val trackHeightDp = AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP.dp
                        val trackSpacingDp = AudioTimelineConstants.AUDIO_TRACK_SPACING_DP.dp
                        val fixedAudioViewportHeightDp = (
                            AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP * AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL +
                                AudioTimelineConstants.AUDIO_TRACK_SPACING_DP * (AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL - 1)
                            ).dp
                        val trackRowHeightPx = with(density) { (trackHeightDp + trackSpacingDp).toPx() }.coerceAtLeast(1f)
                        val visibleLanesToRender = if (extraTracksExpanded) allLanes else topThreeLanes

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(fixedAudioViewportHeightDp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(trackSpacingDp)
                            ) {
                                if (extraCollapsedLanes.isNotEmpty() && !extraTracksExpanded) {
                                    val extraClips = audioClips.filter { it.laneIndex in extraCollapsedLanes }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF232733))
                                            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                            .clickable {
                                                onHitTestReport("HIT CollapsedTracksBar (${extraCollapsedLanes.size} hidden lanes)")
                                                extraTracksExpanded = true
                                            }
                                    ) {
                                        extraClips.forEach { ec ->
                                            val sDp = ((ec.startMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
                                            val wDp = ((ec.effectiveDurationMs() / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).coerceAtLeast(6f).dp
                                            val col = if (ec.kind == ClipKind.RECORD) {
                                                Color(InShotWaveformConstants.RECORD_CLIP_COLOR_HEX)
                                            } else {
                                                StudioCyan
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = sDp)
                                                    .width(wDp)
                                                    .fillMaxHeight()
                                                    .background(col.copy(alpha = 0.85f))
                                            )
                                        }
                                    }
                                } else if (extraCollapsedLanes.isNotEmpty() && extraTracksExpanded) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(StudioCyan.copy(alpha = 0.18f))
                                            .clickable { extraTracksExpanded = false },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "▾ Collapse extra tracks",
                                            color = StudioCyan,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                visibleLanesToRender.forEach { laneIdx ->
                                    key(laneIdx) {
                                        val clipsInLane = audioClips.filter { it.laneIndex == laneIdx }
                                        val isTargetLane = hoveredAudioLane == laneIdx
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(if (extraTracksExpanded) 28.dp else trackHeightDp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    if (isTargetLane) StudioCyan.copy(alpha = 0.14f) else Color.Transparent
                                                )
                                        ) {
                                            if (liveRecording.isActive && liveRecording.laneIndex == laneIdx) {
                                                val liveStartDp = ((liveRecording.startTimeMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
                                                val liveWidthDp = ((liveRecording.durationMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP)
                                                    .coerceAtLeast(14f).dp
                                                Box(
                                                    modifier = Modifier
                                                        .offset(x = liveStartDp)
                                                        .width(liveWidthDp)
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(InShotWaveformConstants.RECORD_CLIP_COLOR_HEX).copy(alpha = 0.95f))
                                                        .border(1.5.dp, Color.White, RoundedCornerShape(8.dp))
                                                ) {
                                                    InShotLiveRecordWaveformCanvas(
                                                        liveRms50ms = liveRecording.livePeaks,
                                                        pxPerSec = pxPerSec,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }

                                            val trackColumnOriginPx = with(density) { (startSpacerDp + leftControlsWidthDp).toPx() }
                                            val viewportWidthPx = with(density) { timelineViewportWidthDp.toPx() }
                                            val scrollValPx = scrollState.value.toFloat()

                                            clipsInLane.forEach { ac ->
                                                key(ac.id) {
                                                    val clipAbsStartPx = trackColumnOriginPx + (ac.startMs / 1000f) * pxPerSec
                                                    val visStartInClip = (scrollValPx - clipAbsStartPx) - 64f
                                                    val visEndInClip = (scrollValPx + viewportWidthPx - clipAbsStartPx) + 64f
                                                    AudioCurtainClipBox(
                                                        clip = ac,
                                                        isSelected = ac.id == selectedAudioClipId,
                                                        pxPerSec = pxPerSec,
                                                        trackRowHeightPx = trackRowHeightPx,
                                                        visibleStartPxInClip = visStartInClip,
                                                        visibleEndPxInClip = visEndInClip,
                                                        onTap = {
                                                            onHitTestReport("HIT AudioClip[${ac.kind}] id=${ac.id.take(6)} lane=${ac.laneIndex}")
                                                            onSelectAudioClip(ac.id)
                                                        },
                                                        onGestureStart = {
                                                            isDraggingTrimHandle = true
                                                            onCommitTrimSnapshot()
                                                        },
                                                        onGestureEnd = {
                                                            isDraggingTrimHandle = false
                                                            hoveredAudioLane = null
                                                        },
                                                        onDragHoverLane = { lane ->
                                                            hoveredAudioLane = lane
                                                        },
                                                        onEdgeAutoScroll = { deltaPx ->
                                                            coroutineScope.launch {
                                                                scrollState.scrollTo((scrollState.value + deltaPx.toInt()).coerceIn(0, scrollState.maxValue))
                                                            }
                                                        },
                                                        onLiveTrimLeft = { deltaMs ->
                                                            onLiveTrimAudioClipLeft(ac.id, deltaMs, pxPerSec)
                                                        },
                                                        onLiveTrimRight = { deltaMs ->
                                                            onLiveTrimAudioClipRight(ac.id, deltaMs, pxPerSec)
                                                        },
                                                        onMoveToTimeAndLane = { reqStartMs, reqLane ->
                                                            hoveredAudioLane = null
                                                            onMoveAudioClipToTimeAndLane(ac.id, reqStartMs, reqLane, pxPerSec)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TASK 9: Video Filmstrip Clips Row + 350ms Long-Press App-Icon Reorder Mode
                    if (isVideoReorderMode) {
                        val reorderScale by animateFloatAsState(
                            targetValue = 1.0f,
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            label = "reorderModeScale"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(InShotTimelineConstants.FILMSTRIP_HEIGHT_DP.dp)
                                .graphicsLayer { scaleX = reorderScale; scaleY = reorderScale }
                                .background(Color(0xFF1A1D26), RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val tileWidthPx = with(density) { 56.dp.toPx() }.coerceAtLeast(1f)
                            clips.forEachIndexed { idx, vClip ->
                                key(vClip.id) {
                                    val isDragged = reorderDragIndex == idx
                                    val tileLift by animateFloatAsState(
                                        targetValue = if (isDragged) 1.1f else 1.0f,
                                        animationSpec = tween(durationMillis = 160),
                                        label = "tileLift"
                                    )
                                    val shiftSlots = when {
                                        reorderDragIndex < 0 || reorderHoverIndex < 0 || isDragged -> 0
                                        reorderDragIndex < reorderHoverIndex && idx in (reorderDragIndex + 1)..reorderHoverIndex -> -1
                                        reorderDragIndex > reorderHoverIndex && idx in reorderHoverIndex until reorderDragIndex -> 1
                                        else -> 0
                                    }
                                    val animatedShiftPx by animateFloatAsState(
                                        targetValue = shiftSlots * tileWidthPx,
                                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                        label = "slotShift"
                                    )
                                    val thumbBmp = filmstripThumbs.getOrNull(idx % filmstripThumbs.size.coerceAtLeast(1))
                                    val secVal = (vClip.visibleDurationMs() / 1000f)

                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .graphicsLayer {
                                                translationX = if (isDragged) reorderDragOffsetX else animatedShiftPx
                                                scaleX = tileLift
                                                scaleY = tileLift
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF282C37))
                                            .border(
                                                width = if (isDragged) 2.dp else 1.dp,
                                                color = if (isDragged) StudioCyan else Color.White.copy(alpha = 0.35f),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .pointerInput(vClip.id, clips.size) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        reorderDragIndex = idx
                                                        reorderHoverIndex = idx
                                                        reorderDragOffsetX = 0f
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        reorderDragOffsetX += dragAmount.x
                                                        val slotDelta = (reorderDragOffsetX / tileWidthPx).roundToInt()
                                                        val nextHover = (idx + slotDelta).coerceIn(0, clips.lastIndex)
                                                        if (nextHover != reorderHoverIndex) {
                                                            reorderHoverIndex = nextHover
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        val from = reorderDragIndex
                                                        val to = reorderHoverIndex
                                                        reorderDragIndex = -1
                                                        reorderHoverIndex = -1
                                                        reorderDragOffsetX = 0f
                                                        isVideoReorderMode = false
                                                        if (from in clips.indices && to in clips.indices && from != to) {
                                                            onReorderVideoClips(from, to)
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        reorderDragIndex = -1
                                                        reorderHoverIndex = -1
                                                        reorderDragOffsetX = 0f
                                                        isVideoReorderMode = false
                                                    }
                                                )
                                            }
                                    ) {
                                        if (thumbBmp != null) {
                                            Image(
                                                bitmap = thumbBmp.asImageBitmap(),
                                                contentDescription = vClip.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(vertical = 1.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = String.format(java.util.Locale.US, "%.1fs", secVal),
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(InShotTimelineConstants.FILMSTRIP_HEIGHT_DP.dp)
                                .background(Color.Black),
                            horizontalArrangement = Arrangement.spacedBy(
                                if (clips.size > 1) InShotTimelineConstants.SPLIT_DIVIDER_GAP_DP.dp else 0.dp
                            )
                        ) {
                            clips.forEachIndexed { clipIdx, clip ->
                                key(clip.id) {
                                    val isSelected = isVideoClipSelected && (clip.id == selectedVideoClipId || clips.size == 1)

                                    CurtainTrimFilmstripClipBox(
                                        clip = clip,
                                        isSelected = isSelected,
                                        showAudioModeLabels = showAudioLanes,
                                        showOriginalIndigoTint = showAudioLanes && clipIdx == 0,
                                        filmstripThumbs = filmstripThumbs,
                                        pxPerSec = pxPerSec,
                                        onTapClip = {
                                            onHitTestReport("HIT VideoClip[${clipIdx}] id=${clip.id.take(6)}")
                                            onTapVideoClip(clip.id)
                                        },
                                        onLongPressEnterReorder = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isVideoReorderMode = true
                                            reorderDragIndex = clipIdx
                                            reorderHoverIndex = clipIdx
                                            reorderDragOffsetX = 0f
                                        },
                                        onHandleGrabbed = {
                                            isDraggingTrimHandle = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onCommitTrimSnapshot()
                                        },
                                        onLiveTrim = { newStartRatio, newEndRatio, edgeLocalMs ->
                                            onLiveTrimVideoClip(clip.id, newStartRatio, newEndRatio, edgeLocalMs)
                                        },
                                        onHandleReleased = {
                                            isDraggingTrimHandle = false
                                            if (InShotTimelineConstants.REANCHOR_ON_RELEASE) {
                                                val targetScrollPx = visibleGlobalMsToScrollPx(currentTimeMsState.value)
                                                    .coerceIn(0, scrollState.maxValue)
                                                val delta = (targetScrollPx - scrollState.value).toFloat()
                                                if (kotlin.math.abs(delta) > 2f) {
                                                    coroutineScope.launch {
                                                        isProgrammaticScroll = true
                                                        try {
                                                            scrollState.animateScrollBy(
                                                                value = delta,
                                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                                            )
                                                        } finally {
                                                            isProgrammaticScroll = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Precision Time Ruler ("00:00 · 00:02 · 00:04" + dot at odd seconds)
                    InShotTimeRuler(
                        totalDurationSec = totalDurationSec,
                        pxPerSecDp = InShotTimelineConstants.PX_PER_SECOND_DP
                    )
                }

                Spacer(modifier = Modifier.width(halfViewportDp))
            }

            // FIXED 3dp WHITE VERTICAL PLAYHEAD LINE AT EXACT HORIZONTAL CENTER (NEVER MOVES!)
            val visibleAudioRows = distinctLanes.size.coerceAtMost(AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL)
            val audioExtraHeightDp = if (showAudioLanes && visibleAudioRows > 0) {
                (visibleAudioRows * (AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP + AudioTimelineConstants.AUDIO_TRACK_SPACING_DP)).dp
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

        if (!proxyStatusChipText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 8.dp, top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1F2430).copy(alpha = 0.90f))
                    .border(1.dp, StudioCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = proxyStatusChipText,
                    color = StudioCyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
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
private fun CurtainTrimFilmstripClipBox(
    clip: VideoClipItem,
    isSelected: Boolean,
    showAudioModeLabels: Boolean,
    showOriginalIndigoTint: Boolean,
    filmstripThumbs: List<Bitmap>,
    pxPerSec: Float,
    onTapClip: () -> Unit,
    onLongPressEnterReorder: () -> Unit = {},
    onHandleGrabbed: () -> Unit,
    onLiveTrim: (Float, Float, Long) -> Unit,
    onHandleReleased: () -> Unit
) {
    val latestClip by rememberUpdatedState(clip)
    val latestOnLiveTrim by rememberUpdatedState(onLiveTrim)
    val latestOnGrab by rememberUpdatedState(onHandleGrabbed)
    val latestOnRelease by rememberUpdatedState(onHandleReleased)

    // Full un-cropped source segment width: NEVER shrinks or moves during trim!
    val segSourceSpan = (clip.sourceMaxRatio - clip.sourceMinRatio).coerceIn(0.01f, 1f)
    val segSourceSec = ((clip.durationMs * segSourceSpan) / 1000f).coerceAtLeast(InShotTimelineConstants.MIN_CLIP_DURATION_SEC)
    val fullSegWidthDp = (segSourceSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp

    // Curtain widths derived directly from [inPoint, outPoint]
    val leftCurtainSec = ((clip.trimStartRatio - clip.sourceMinRatio).coerceAtLeast(0f) * clip.durationMs) / 1000f
    val rightCurtainSec = ((clip.sourceMaxRatio - clip.trimEndRatio).coerceAtLeast(0f) * clip.durationMs) / 1000f
    val visibleSec = (clip.visibleDurationMs() / 1000f).coerceAtLeast(InShotTimelineConstants.MIN_CLIP_DURATION_SEC)

    val leftCurtainWidthDp = (leftCurtainSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp
    val rightCurtainWidthDp = (rightCurtainSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp
    val visibleWindowWidthDp = (visibleSec * InShotTimelineConstants.PX_PER_SECOND_DP).dp

    Box(
        modifier = Modifier
            .width(fullSegWidthDp)
            .fillMaxHeight()
            .background(Color.Black)
            .pointerInput(clip.id) {
                val slopPx = with(density) { 8.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val upBefore350 = withTimeoutOrNull(350L) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) return@withTimeoutOrNull true
                            if ((ch.position - down.position).getDistance() > slopPx) return@withTimeoutOrNull false
                        }
                        false
                    }
                    if (upBefore350 == true) {
                        onTapClip()
                    } else if (upBefore350 == null) {
                        onLongPressEnterReorder()
                    }
                }
            }
    ) {
        // 1. FIXED FULL FILMSTRIP THUMBNAILS (0 to sourceDuration — 0px shift when dragging handles!)
        Row(modifier = Modifier.fillMaxSize()) {
            val tileCount = ceil((segSourceSec / 2f).toDouble()).toInt().coerceAtLeast(1)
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

        if (showOriginalIndigoTint) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF5C6BC0).copy(alpha = 0.30f))
            )
        }

        // 2. LEFT CURTAIN OVERLAY (Covers [sourceMin, inPoint] with rgba(38,38,38,0.88) ghost effect)
        if (leftCurtainWidthDp > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(leftCurtainWidthDp)
                    .fillMaxHeight()
                    .background(InShotTimelineConstants.CURTAIN_COLOR)
            )
        }

        // 3. RIGHT CURTAIN OVERLAY (Covers [outPoint, sourceMax] with rgba(38,38,38,0.88) ghost effect)
        if (rightCurtainWidthDp > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(rightCurtainWidthDp)
                    .fillMaxHeight()
                    .background(InShotTimelineConstants.CURTAIN_COLOR)
            )
        }

        // 4. VISIBLE WINDOW [inPoint, outPoint] WHITE BORDER + HANDLES + DURATION BADGE
        Box(
            modifier = Modifier
                .offset(x = leftCurtainWidthDp)
                .width(visibleWindowWidthDp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (isSelected) 3.5.dp else 1.dp,
                    color = if (isSelected) Color.White else Color(0xFF3A3A3A),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            if (showAudioModeLabels) {
                val volLabel = if (clip.isAudioExtracted || clip.isMuted || clip.volume <= 0.005f) {
                    "🔇0%"
                } else {
                    "🔈${(clip.volume * 100f).roundToInt()}%"
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 3.dp, start = if (isSelected) (InShotTimelineConstants.HANDLE_WIDTH_DP + 4).dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = formatInShotTimecode(visibleSec),
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 3.dp, start = if (isSelected) (InShotTimelineConstants.HANDLE_WIDTH_DP + 4).dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = volLabel,
                        color = if (clip.isAudioExtracted || clip.isMuted) Color(0xFFFFB4B4) else Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isSelected) {
                // Top-Right Duration Badge inside visible window
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = (InShotTimelineConstants.HANDLE_WIDTH_DP + 4).dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = formatInShotTimecode(visibleSec),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // LEFT CURTAIN HANDLE (Pinned to inner edge of Left Curtain)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(InShotTimelineConstants.HANDLE_WIDTH_DP.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                        .background(Color.White)
                        .pointerInput(clip.id, pxPerSec) {
                            detectDragGestures(
                                onDragStart = { latestOnGrab() },
                                onDragEnd = { latestOnRelease() },
                                onDragCancel = { latestOnRelease() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val c = latestClip
                                    val durSec = (c.durationMs / 1000f).coerceAtLeast(0.2f)
                                    val deltaRatio = dragAmount.x / (durSec * pxPerSec)
                                    val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.005f, 0.9f)
                                    val newStart = (c.trimStartRatio + deltaRatio)
                                        .coerceIn(c.sourceMinRatio, (c.trimEndRatio - minSpanRatio).coerceAtLeast(c.sourceMinRatio))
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

                // RIGHT CURTAIN HANDLE (Pinned to inner edge of Right Curtain)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(InShotTimelineConstants.HANDLE_WIDTH_DP.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                        .background(Color.White)
                        .pointerInput(clip.id, pxPerSec) {
                            detectDragGestures(
                                onDragStart = { latestOnGrab() },
                                onDragEnd = { latestOnRelease() },
                                onDragCancel = { latestOnRelease() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val c = latestClip
                                    val durSec = (c.durationMs / 1000f).coerceAtLeast(0.2f)
                                    val deltaRatio = dragAmount.x / (durSec * pxPerSec)
                                    val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.005f, 0.9f)
                                    val newEnd = (c.trimEndRatio + deltaRatio)
                                        .coerceIn((c.trimStartRatio + minSpanRatio).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                                    val edgeMs = (newEnd * c.durationMs).toLong()
                                    latestOnLiveTrim(c.trimStartRatio, newEnd, edgeMs)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(8.dp, 14.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.25f, size.height * 0.15f)
                            lineTo(size.width * 0.80f, size.height * 0.50f)
                            lineTo(size.width * 0.25f, size.height * 0.85f)
                        }
                        drawPath(
                            path = path,
                            color = Color(0xFF1E1E1E),
                            style = Stroke(
                                width = 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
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


@Composable
private fun AudioCurtainClipBox(
    clip: AudioClipItem,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float,
    visibleStartPxInClip: Float,
    visibleEndPxInClip: Float,
    onTap: () -> Unit,
    onGestureStart: () -> Unit,
    onGestureEnd: () -> Unit,
    onDragHoverLane: (Int?) -> Unit = {},
    onEdgeAutoScroll: (Float) -> Unit = {},
    onLiveTrimLeft: (Long) -> Boolean,
    onLiveTrimRight: (Long) -> Boolean,
    onMoveToTimeAndLane: (Long, Int) -> Boolean
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnStart by rememberUpdatedState(onGestureStart)
    val latestOnEnd by rememberUpdatedState(onGestureEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnMove by rememberUpdatedState(onMoveToTimeAndLane)

    val barColor = if (clip.kind == ClipKind.RECORD) {
        Color(InShotWaveformConstants.RECORD_CLIP_COLOR_HEX)
    } else {
        Color(InShotWaveformConstants.MUSIC_CLIP_COLOR_HEX)
    }

    val startDp = ((clip.startMs / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP).dp
    val rawWidthDp = ((clip.effectiveDurationMs() / 1000f) * InShotTimelineConstants.PX_PER_SECOND_DP)
        .coerceAtLeast(24f).dp
    val visualInsetDp = (AudioTimelineConstants.SPLIT_VISUAL_GAP_DP / 2f).dp

    val cacheVersion by WaveformEnergyCache.cacheVersion.collectAsState()
    val energy10ms = remember(clip.sourcePathOrUri, cacheVersion) {
        WaveformEnergyCache.getMemory(clip.sourcePathOrUri)
    }
    val volLabel = if (clip.isMuted || clip.volume <= 0.005f) {
        "🔇0%"
    } else {
        "🔈${(clip.volume * 100f).roundToInt()}%"
    }

    val handleWidthDp = 14.dp
    var isDraggingMove by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableStateOf(0f) }
    var dragTy by remember(clip.id) { mutableStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(clip.id, lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isDraggingMove = false
                dragTx = 0f
                dragTy = 0f
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            isDraggingMove = false
            dragTx = 0f
            dragTy = 0f
        }
    }

    Box(
        modifier = Modifier
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDraggingMove) 1.03f else 1.0f
                scaleY = if (isDraggingMove) 1.03f else 1.0f
                alpha = if (isDraggingMove) 0.90f else 1f
            }
            .width(rawWidthDp)
            .fillMaxHeight()
            .padding(horizontal = visualInsetDp)
            .clip(RoundedCornerShape(8.dp))
            .background(barColor.copy(alpha = 0.96f))
            .border(
                width = if (isSelected) 2.5.dp else 1.dp,
                color = if (isSelected) Color.White else barColor.copy(alpha = 0.65f),
                shape = RoundedCornerShape(8.dp)
            )
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                val tapSlopPx = with(density) { 8.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val downTimeMs = System.currentTimeMillis()
                    var longPressed = false
                    val upBeforeLongPress = withTimeoutOrNull(AudioTimelineConstants.LONG_PRESS_DRAG_MS) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) return@withTimeoutOrNull true
                            val movedDist = (change.position - down.position).getDistance()
                            if (movedDist > tapSlopPx) return@withTimeoutOrNull false
                        }
                        false
                    }

                    if (upBeforeLongPress == true) {
                        val elapsed = System.currentTimeMillis() - downTimeMs
                        if (elapsed < AudioTimelineConstants.LONG_PRESS_DRAG_MS) {
                            latestOnTap()
                        }
                        return@awaitEachGesture
                    }
                    if (upBeforeLongPress == false) {
                        return@awaitEachGesture
                    }

                    longPressed = true
                    isDraggingMove = true
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestOnStart()
                    val originStartMs = latestClip.startMs
                    val originLane = latestClip.laneIndex
                    var accumDx = 0f
                    var accumDy = 0f
                    var lastSnapped = false

                    try {
                        drag(pointerId) { change ->
                            val delta = change.position - change.previousPosition
                            change.consume()
                            accumDx += delta.x
                            accumDy += delta.y
                            dragTx = accumDx
                            dragTy = accumDy
                            val hoverLane = (originLane + (-accumDy / trackRowHeightPx).roundToInt())
                                .coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)
                            onDragHoverLane(hoverLane)
                            if (change.position.x > size.width - 24f) {
                                onEdgeAutoScroll(18f)
                            } else if (change.position.x < 24f) {
                                onEdgeAutoScroll(-18f)
                            }
                        }
                        val deltaMs = ((accumDx / pxPerSec) * 1000f).toLong()
                        val laneDelta = (-accumDy / trackRowHeightPx).roundToInt()
                        val snapped = latestOnMove(
                            (originStartMs + deltaMs).coerceAtLeast(0L),
                            (originLane + laneDelta).coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)
                        )
                        if (snapped && !lastSnapped) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    } finally {
                        dragTx = 0f
                        dragTy = 0f
                        if (longPressed) {
                            isDraggingMove = false
                            latestOnEnd()
                        }
                    }
                }
            }
    ) {
        // Unified InShot RMS Waveform Renderer (fixed time grid, virtualized, crisp pixel-snapped)
        InShotTimelineWaveformCanvas(
            energy10ms = energy10ms,
            sourceDurationMs = clip.durationMs,
            trimStartRatio = clip.trimStartRatio,
            trimEndRatio = clip.trimEndRatio,
            speed = clip.speed,
            pxPerSec = pxPerSec,
            isRecorded = clip.kind == ClipKind.RECORD,
            visibleStartPxInClip = visibleStartPxInClip,
            visibleEndPxInClip = visibleEndPxInClip,
            modifier = Modifier.fillMaxSize()
        )

        // Top-left filename (dark text) & bottom-left volume label
        val textStartPad = if (isSelected) handleWidthDp + 4.dp else 6.dp
        val textEndPad = if (isSelected) handleWidthDp + 4.dp else 6.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = textStartPad, end = textEndPad, top = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = clip.title,
                color = Color(0xFF14141A),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = volLabel,
                color = Color(0xFF1F1F28),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        // Left & Right White Curtain-Trim Handles when selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 7.dp, bottomStart = 7.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        var lastSnapped = false
                        detectDragGestures(
                            onDragStart = {
                                lastSnapped = false
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnStart()
                            },
                            onDragEnd = { latestOnEnd() },
                            onDragCancel = { latestOnEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000f).toLong()
                                if (deltaMs != 0L) {
                                    val snapped = latestOnTrimLeft(deltaMs)
                                    if (snapped && !lastSnapped) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastSnapped = snapped
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF1E1E1E))
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 7.dp, bottomEnd = 7.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        var lastSnapped = false
                        detectDragGestures(
                            onDragStart = {
                                lastSnapped = false
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnStart()
                            },
                            onDragEnd = { latestOnEnd() },
                            onDragCancel = { latestOnEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000f).toLong()
                                if (deltaMs != 0L) {
                                    val snapped = latestOnTrimRight(deltaMs)
                                    if (snapped && !lastSnapped) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    lastSnapped = snapped
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF1E1E1E))
                )
            }
        }
    }
}
