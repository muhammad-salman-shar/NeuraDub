package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState

import com.neurasamu.build.neura_dub.ui.components.keyframes.KeyframeTimelineLane
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.media.TextTimelineEngine
import com.neurasamu.build.neura_dub.media.TextTimelineConstants
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants
import com.neurasamu.build.neura_dub.audio.InShotWaveformConstants
import com.neurasamu.build.neura_dub.audio.WaveformEnergyCache
import com.neurasamu.build.neura_dub.audio.WaveformPeakCache
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.LiveRecordingState
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

object InShotTimelineConstants {
    const val PX_PER_SECOND_DP = 64f
    const val FILMSTRIP_HEIGHT_DP = 56
    const val PLUS_BUTTON_SIZE_DP = 46
    const val MUTE_BUTTON_WIDTH_DP = 28
    const val HANDLE_WIDTH_DP = 18
    const val PLAYHEAD_WIDTH_DP = 3
    const val MIN_CLIP_DURATION_SEC = 0.1f
    const val SPLIT_DIVIDER_GAP_DP = 2
    const val REANCHOR_ON_RELEASE = true
    val BG_COLOR = Color(0xFF141414)
    val CURTAIN_COLOR = Color(0xE0262626)
    val RULER_TEXT_COLOR = Color(0xFF888888)
}

@Composable
fun InShotCenterTimeline(
    project: StudioProject,
    totalDurationMs: Long,
    currentTimeMsState: StateFlow<Long>,
    isPlaying: Boolean,
    filmstripThumbs: List<Bitmap>,
    clipFilmstrips: Map<String, List<Bitmap>> = emptyMap(),
    showAudioLanes: Boolean,
    selectedVideoClipId: String?,
    isVideoClipSelected: Boolean,
    selectedAudioClipId: String?,
    liveRecording: LiveRecordingState = LiveRecordingState(),
    isRecordMode: Boolean = false,
    sessionRecordedRangeMs: Pair<Long, Long>? = null,
    onUserScrubTimeMs: (Long) -> Unit,
    onPausePlayback: () -> Unit,
    onToggleMuteActiveVideoClip: () -> Unit,
    onAppendVideoClick: () -> Unit,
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
    onCommitReorderedVideoClips: (List<VideoClipItem>, String?) -> Unit = { _, _ -> },
    onMoveAudioClipToTimeAndLane: (String, Long, Int, Float) -> Boolean,
    showTextLanes: Boolean = false,
    selectedTextClipId: String? = null,
    onSelectTextClip: (String?) -> Unit = {},
    onEditTextClip: (String) -> Unit = {},
    onLiveTrimTextClipLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimTextClipRight: (String, Long) -> Unit = { _, _ -> },
    onMoveTextClip: (String, Long, Int) -> Unit = { _, _, _ -> },
    onTapTransitionDot: (Int) -> Unit = {},
    onLiveResizePhotoClip: (String, Long) -> Unit = { _, _ -> },
    showAnimationLanes: Boolean = false,
    selectedAnimationId: String? = null,
    onSelectAnimation: (String?) -> Unit = {},
    onEditAnimation: (String) -> Unit = {},
    onLiveTrimAnimationLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimAnimationRight: (String, Long) -> Unit = { _, _ -> },
    onMoveAnimation: (String, Long, Int) -> Unit = { _, _, _ -> },
    showEffectLanes: Boolean = false,
    selectedEffectId: String? = null,
    onSelectEffect: (String?) -> Unit = {},
    onEditEffect: (String) -> Unit = {},
    onLiveTrimEffectLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimEffectRight: (String, Long) -> Unit = { _, _ -> },
    onTrimEffectEnd: (String) -> Unit = {},
    onMoveEffect: (String, Long, Int) -> Unit = { _, _, _ -> },
    showPipLanes: Boolean = false,
    selectedPipId: String? = null,
    onSelectPip: (String?) -> Unit = {},
    onLiveTrimPipLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimPipRight: (String, Long) -> Unit = { _, _ -> },
    onMovePip: (String, Long, Int) -> Unit = { _, _, _ -> },
    showAdjustmentLanes: Boolean = false,
    selectedAdjustmentId: String? = null,
    onSelectAdjustment: (String?) -> Unit = {},
    onEditAdjustment: (String) -> Unit = {},
    onLiveTrimAdjustmentLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimAdjustmentRight: (String, Long) -> Unit = { _, _ -> },
    onMoveAdjustment: (String, Long, Int) -> Unit = { _, _, _ -> },
    showStickyLanes: Boolean = false,
    selectedStickyId: String? = null,
    onSelectSticky: (String?) -> Unit = {},
    onEditSticky: (String) -> Unit = {},
    onLiveTrimStickyLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimStickyRight: (String, Long) -> Unit = { _, _ -> },
    onMoveSticky: (String, Long, Int) -> Unit = { _, _, _ -> },
    showMaskLanes: Boolean = false,
    selectedMaskId: String? = null,
    onSelectMask: (String?) -> Unit = {},
    onLiveTrimMaskLeft: (String, Long) -> Unit = { _, _ -> },
    onLiveTrimMaskRight: (String, Long) -> Unit = { _, _ -> },
    onMoveMask: (String, Long, Int) -> Unit = { _, _, _ -> },
    showKeyframeLanes: Boolean = false,
    selectedKeyframeId: String? = null,
    onSelectAndJumpKeyframe: (String, Long) -> Unit = { _, _ -> },
    onMoveKeyframe: (String, Long) -> Unit = { _, _ -> }
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Dynamic InShot-style zoom scale with automatic Compose layout-constraint safety guard (safe even for 22,000s+ photos!)
    val totalDurationSec = (totalDurationMs / 1000f).coerceAtLeast(0.1f)
    val maxSafePxPerSecDp = remember(totalDurationSec, density) {
        val maxSafeStripPx = 160_000f // Safely below Compose's 262,142px Constraints limit
        val maxPxPerSec = (maxSafeStripPx / totalDurationSec).coerceAtLeast(0.05f)
        (maxPxPerSec / density.density.coerceAtLeast(1f)).coerceAtLeast(0.02f)
    }
    var timelineZoomScale by remember { mutableFloatStateOf(1.0f) }
    var isPinchZooming by remember { mutableStateOf(false) }
    var pinchAnchorTimeMs by remember { mutableLongStateOf(-1L) }
    val activePxPerSecDp = (InShotTimelineConstants.PX_PER_SECOND_DP * timelineZoomScale)
        .coerceIn(0.02f, maxSafePxPerSecDp)
    val pxPerSecDp = activePxPerSecDp.dp
    val pxPerSec = with(density) { pxPerSecDp.toPx() }.coerceAtLeast(0.05f)
    val latestPxPerSec by rememberUpdatedState(pxPerSec)

    // Measured geometry (never assumed!)
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var playheadCenterXPx by remember { mutableFloatStateOf(0f) }
    var leftControlsMeasuredWidthPx by remember { mutableFloatStateOf(0f) }
    var timelineRootTopInRootPx by remember { mutableFloatStateOf(0f) }
    var audioViewportTopInRootPx by remember { mutableFloatStateOf(0f) }
    var audioViewportBottomInRootPx by remember { mutableFloatStateOf(0f) }
    var videoRowTopInRootPx by remember { mutableFloatStateOf(0f) }
    var videoRowBottomInRootPx by remember { mutableFloatStateOf(0f) }

    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var isUserScrolling by remember { mutableStateOf(false) }
    var isDraggingTrimHandle by remember { mutableStateOf(false) }
    var extraTracksExpanded by remember { mutableStateOf(false) }
    var hoveredAudioLane by remember { mutableStateOf<Int?>(null) }

    // Delegated Root Gesture State (Audio move & Video reorder survive child recompositions)
    var draggingAudioClipId by remember { mutableStateOf<String?>(null) }
    var draggingTextClipId by remember { mutableStateOf<String?>(null) }
    var textViewportTopInRootPx by remember { mutableFloatStateOf(0f) }
    var textViewportBottomInRootPx by remember { mutableFloatStateOf(0f) }
    var audioDragOffsetX by remember { mutableFloatStateOf(0f) }
    var audioDragOffsetY by remember { mutableFloatStateOf(0f) }
    var isAudioDragOverlapping by remember { mutableStateOf(false) }

    var isVideoReorderMode by remember { mutableStateOf(false) }
    var reorderDraftClips by remember { mutableStateOf<List<VideoClipItem>>(emptyList()) }
    var reorderSelectedClipId by remember { mutableStateOf<String?>(null) }
    var reorderInitialFocusIndex by remember { mutableIntStateOf(0) }
    var reorderDragIndex by remember { mutableIntStateOf(-1) }
    var reorderHoverIndex by remember { mutableIntStateOf(-1) }
    var reorderDragOffsetX by remember { mutableFloatStateOf(0f) }
    var draggingAnimId by remember { mutableStateOf<String?>(null) }
    var draggingFxId by remember { mutableStateOf<String?>(null) }
    var draggingAdjId by remember { mutableStateOf<String?>(null) }
    var draggingPipId by remember { mutableStateOf<String?>(null) }
    var draggingMaskId by remember { mutableStateOf<String?>(null) }
    var draggingStickyId by remember { mutableStateOf<String?>(null) }
    var stripViewportTopInRootPx by remember { mutableFloatStateOf(0f) }
    var stripViewportBottomInRootPx by remember { mutableFloatStateOf(0f) }
    val latestHasStripViewport by rememberUpdatedState(
        (showAnimationLanes || showEffectLanes || showAdjustmentLanes || showPipLanes) && !isRecordMode
    )
    var stickyPlusRightInRootPx by remember { mutableFloatStateOf(0f) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                draggingAudioClipId = null
                audioDragOffsetX = 0f
                audioDragOffsetY = 0f
                isVideoReorderMode = false
                reorderDragIndex = -1
                reorderHoverIndex = -1
                reorderDragOffsetX = 0f
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestTotalDurMs by rememberUpdatedState(totalDurationMs)
    val latestClips by rememberUpdatedState(project.effectiveVideoClips())
    val latestAudioClips by rememberUpdatedState(project.editState.audioClips)
    val latestShowTextLanes by rememberUpdatedState(showTextLanes)
    val latestOnUserScrub by rememberUpdatedState(onUserScrubTimeMs)
    val latestOnPause by rememberUpdatedState(onPausePlayback)
    val latestOnSelectAudio by rememberUpdatedState(onSelectAudioClip)
    val latestOnTapVideo by rememberUpdatedState(onTapVideoClip)
    val latestOnDeselectAll by rememberUpdatedState(onDeselectAllClips)
    val latestOnCommitTrim by rememberUpdatedState(onCommitTrimSnapshot)
    val latestOnMoveAudio by rememberUpdatedState(onMoveAudioClipToTimeAndLane)
    val latestOnReorderVideo by rememberUpdatedState(onReorderVideoClips)
    val latestOnCommitReorderedVideo by rememberUpdatedState(onCommitReorderedVideoClips)

    LaunchedEffect(isRecordMode) {
        if (isRecordMode) leftControlsMeasuredWidthPx = 0f
    }
    val latestPlayheadCenterX by rememberUpdatedState(playheadCenterXPx)
    val latestShowAudioLanes by rememberUpdatedState(showAudioLanes)
    val latestIsRecordMode by rememberUpdatedState(isRecordMode)

    fun freshScrollTimeMs(scrollPx: Int = scrollState.value): Long {
        return TimelineCoordinateEngine.scrollToVisibleTimeMs(
            scrollLeftPx = scrollPx.toFloat(),
            playheadXPx = playheadCenterXPx,
            originXPx = latestPlayheadCenterX,
            pxPerSec = pxPerSec,
            clips = latestClips,
            totalDurationMs = latestTotalDurMs
        )
    }

    fun visibleGlobalMsToScrollPx(globalMs: Long): Int {
        return TimelineCoordinateEngine.visibleTimeMsToScrollPx(
            globalMs = globalMs,
            pxPerSec = pxPerSec,
            clips = latestClips
        )
    }

    // 0. Re-anchor scroll on mount (exiting Fullscreen) AND keep pinch-zoom locked to playhead center!
    LaunchedEffect(scrollState.maxValue, pxPerSec, isPinchZooming) {
        if (scrollState.maxValue > 0 && !isUserScrolling && !scrollState.isScrollInProgress && !isDraggingTrimHandle) {
            val anchorMs = if (isPinchZooming && pinchAnchorTimeMs >= 0L) pinchAnchorTimeMs else currentTimeMsState.value
            val targetPx = visibleGlobalMsToScrollPx(anchorMs).coerceIn(0, scrollState.maxValue)
            if (abs(targetPx - scrollState.value) > 1) {
                isProgrammaticScroll = true
                try {
                    scrollState.scrollTo(targetPx)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    // 1. User Swipe / Scroll -> Single Clock from Scroll + Strict Loop Guard + Instant Finger-Up Exact Settle
    LaunchedEffect(scrollState, pxPerSec) {
        var wasUserDragging = false
        snapshotFlow { scrollState.value to scrollState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (scrollPx, inProgress) ->
                if (isProgrammaticScroll || isDraggingTrimHandle || isPinchZooming) {
                    if (!inProgress) {
                        wasUserDragging = false
                        isUserScrolling = false
                    }
                    return@collect
                }
                val endedUserScroll = wasUserDragging && !inProgress
                wasUserDragging = inProgress
                isUserScrolling = inProgress

                // CRITICAL GUARD: Never scrub to 0L on initial mount/remount (e.g. returning from Fullscreen Preview)!
                if (!inProgress && !endedUserScroll) return@collect

                val exactScrollMs = freshScrollTimeMs(scrollPx)
                if (inProgress && latestIsPlaying) {
                    latestOnPause()
                }
                latestOnUserScrub(exactScrollMs)

                if (endedUserScroll) {
                    val exactRulerMs = TimelineCoordinateEngine.rulerTickTimeAtPlayheadMs(
                        scrollLeftPx = scrollPx.toFloat(),
                        playheadXPx = playheadCenterXPx,
                        originXPx = latestPlayheadCenterX,
                        pxPerSec = pxPerSec,
                        totalDurationMs = latestTotalDurMs
                    )
                    TimelineDebugStore.latestScrollTimeMs = exactScrollMs
                    TimelineDebugStore.latestLabelTimeMs = exactScrollMs
                    TimelineDebugStore.latestRulerTickTimeMs = exactRulerMs
                    TimelineDebugStore.recordScrollEndAssertion(exactScrollMs, exactRulerMs)
                    // Finger lifted -> trigger ONE non-overlapping exact SEEK_CLOSEST to frame center!
                    VideoPlaybackController.notifyActiveScrubSettled()
                }
            }
    }

    // 2. Zero-Recomposition Playback & Programmatic Seek -> Derive scroll px strictly from authoritative TimeMs
    LaunchedEffect(currentTimeMsState, isPlaying, pxPerSec) {
        currentTimeMsState.collect { timeMs ->
            if (!isUserScrolling && !scrollState.isScrollInProgress && !isDraggingTrimHandle && !isPinchZooming) {
                val targetScrollPx = visibleGlobalMsToScrollPx(timeMs)
                    .coerceIn(0, scrollState.maxValue)
                val threshold = if (isPlaying) 0 else 1
                if (abs(targetScrollPx - scrollState.value) > threshold) {
                    isProgrammaticScroll = true
                    try {
                        scrollState.scrollTo(targetScrollPx)
                    } finally {
                        isProgrammaticScroll = false
                    }
                }
            }
        }
    }

    // 3. Time-based re-anchoring after layout changes (split, trim, speed, reorder)
    val clips = project.effectiveVideoClips()
    val clipLayoutSig = remember(clips) {
        clips.joinToString("|") { "${it.id}:${it.durationMs}:${it.trimStartRatio}:${it.trimEndRatio}:${it.sourceMinRatio}:${it.sourceMaxRatio}:${it.speed}" }
    }
    LaunchedEffect(clipLayoutSig) {
        if (!isPlaying && !scrollState.isScrollInProgress && !isDraggingTrimHandle) {
            val targetPx = visibleGlobalMsToScrollPx(currentTimeMsState.value).coerceIn(0, scrollState.maxValue)
            if (abs(targetPx - scrollState.value) > 1) {
                isProgrammaticScroll = true
                try {
                    scrollState.scrollTo(targetPx)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    val activeClip = clips.find { it.id == selectedVideoClipId } ?: clips.firstOrNull()
    val isMuted = activeClip?.isMuted ?: false

    val audioClips = project.editState.audioClips
    val allLanes = remember { (AudioTimelineConstants.MAX_AUDIO_TRACKS - 1 downTo 0).toList() }
    val extraCollapsedLanes = emptyList<Int>()
    val visibleLanesToRender = allLanes
    val hasCollapsedBar = false
    val latestVisibleLanes by rememberUpdatedState(visibleLanesToRender)
    val latestHasCollapsedBar by rememberUpdatedState(hasCollapsedBar)

    // Reconcile state IDs vs rendered IDs every render (Task/Bug 2 guard)
    val stateClipIds = remember(clips, audioClips) {
        clips.map { "v:${it.id}" } + audioClips.map { "a:${it.id}" }
    }
    val renderedClipIds = remember(clips, visibleLanesToRender, audioClips, extraCollapsedLanes, extraTracksExpanded) {
        val vIds = clips.map { "v:${it.id}" }
        val aIds = audioClips.filter {
            it.laneIndex in visibleLanesToRender || (!extraTracksExpanded && it.laneIndex in extraCollapsedLanes)
        }.map { "a:${it.id}" }
        vIds + aIds
    }
    LaunchedEffect(stateClipIds, renderedClipIds, selectedVideoClipId, isVideoClipSelected, selectedAudioClipId) {
        val stateSet = stateClipIds.toSet()
        val extra = renderedClipIds.filter { it !in stateSet }
        if (extra.isNotEmpty()) {
            Log.w("NeuraDubTimeline", "Orphan rendered nodes pruned: $extra")
        }
        TimelineDebugStore.latestStateIds = stateClipIds
        TimelineDebugStore.latestRenderedIds = renderedClipIds.filter { it in stateSet }
        TimelineDebugStore.latestSelectedId = when {
            selectedAudioClipId != null -> "audio:$selectedAudioClipId"
            isVideoClipSelected && selectedVideoClipId != null -> "video:$selectedVideoClipId"
            else -> "none"
        }
    }

    val trackHeightDp = AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP.dp
    val trackSpacingDp = AudioTimelineConstants.AUDIO_TRACK_SPACING_DP.dp
    val trackRowHeightPx = with(density) { (trackHeightDp + trackSpacingDp).toPx() }.coerceAtLeast(1f)
    val collapsedBarHeightPx = with(density) { 10.dp.toPx() }

    // Single canonical visible strip width: shrinks/expands immediately on video trim & photo duration edits!
    val fullSourceStripWidthDp = TimelineCoordinateEngine.visibleStripWidthDp(clips, activePxPerSecDp).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InShotTimelineConstants.BG_COLOR)
            .onGloballyPositioned { coords ->
                timelineRootTopInRootPx = coords.positionInRoot().y
            }
            // INSHOT 2-FINGER PINCH-TO-ZOOM (Compresses/expands timeline 0.20x..6.0x around playhead without trimming clips!)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var wasPinching = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                if (!wasPinching) {
                                    wasPinching = true
                                    isPinchZooming = true
                                    if (latestIsPlaying) latestOnPause()
                                    pinchAnchorTimeMs = TimelineCoordinateEngine.scrollToVisibleTimeMs(
                                        scrollLeftPx = scrollState.value.toFloat(),
                                        playheadXPx = latestPlayheadCenterX,
                                        originXPx = latestPlayheadCenterX,
                                        pxPerSec = latestPxPerSec,
                                        clips = latestClips,
                                        totalDurationMs = latestTotalDurMs
                                    )
                                }
                                val zoomChange = event.calculateZoom()
                                if (zoomChange.isFinite() && abs(zoomChange - 1f) > 0.002f) {
                                    val nextScale = (timelineZoomScale * zoomChange).coerceIn(0.20f, 6.0f)
                                    if (abs(nextScale - timelineZoomScale) > 0.001f) {
                                        timelineZoomScale = nextScale
                                    }
                                }
                                pressed.forEach { it.consume() }
                            } else if (wasPinching) {
                                pressed.forEach { it.consume() }
                            }
                        }
                    } finally {
                        if (wasPinching) {
                            val finalAnchor = pinchAnchorTimeMs
                            isPinchZooming = false
                            pinchAnchorTimeMs = -1L
                            if (finalAnchor >= 0L) {
                                latestOnUserScrub(finalAnchor)
                            }
                        }
                    }
                }
            }
            // DELEGATED ROOT GESTURE CONTROLLER WITH POINTER CAPTURE
            .pointerInput(pxPerSec, trackRowHeightPx, showAudioLanes, extraTracksExpanded) {
                val slopPx = with(density) { 8.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val downPos = down.position
                    val downRootX = downPos.x
                    val downRootY = timelineRootTopInRootPx + downPos.y
                    val downTimeMs = System.currentTimeMillis()

                    if (isVideoReorderMode) {
                        return@awaitEachGesture
                    }
                    if (!latestIsRecordMode && stickyPlusRightInRootPx > 0f &&
                        downRootX <= stickyPlusRightInRootPx &&
                        downRootY in (videoRowTopInRootPx - 12f)..(videoRowBottomInRootPx + 12f)
                    ) {
                        return@awaitEachGesture
                    }
                    if (latestShowTextLanes && textViewportBottomInRootPx > textViewportTopInRootPx &&
                        downRootY in textViewportTopInRootPx..textViewportBottomInRootPx
                    ) {
                        return@awaitEachGesture
                    }
                    if (latestHasStripViewport && stripViewportBottomInRootPx > stripViewportTopInRootPx &&
                        downRootY in stripViewportTopInRootPx..stripViewportBottomInRootPx
                    ) {
                        return@awaitEachGesture
                    }

                    val hit = TimelineCoordinateEngine.hitTestModel(
                        touchXPx = downRootX,
                        touchYPx = downRootY,
                        scrollLeftPx = scrollState.value.toFloat(),
                        originXPx = latestPlayheadCenterX,
                        pxPerSec = pxPerSec,
                        showAudioLanes = latestShowAudioLanes && !latestIsRecordMode,
                        audioViewportTopPx = audioViewportTopInRootPx,
                        audioViewportBottomPx = audioViewportBottomInRootPx,
                        videoRowTopPx = videoRowTopInRootPx,
                        videoRowBottomPx = videoRowBottomInRootPx,
                        visibleLanesTopToBottom = latestVisibleLanes,
                        hasCollapsedBar = latestHasCollapsedBar,
                        collapsedBarBottomPx = audioViewportTopInRootPx + collapsedBarHeightPx,
                        rowHeightPx = trackRowHeightPx,
                        audioClips = latestAudioClips,
                        videoClips = latestClips
                    )

                    val hitDesc = when (hit) {
                        is TimelineModelHit.AudioHit -> "Audio[${hit.clip.kind}] id=${hit.clip.id.take(6)} lane=${hit.clip.laneIndex}"
                        is TimelineModelHit.VideoHit -> "Video[${hit.index}] id=${hit.clip.id.take(6)}"
                        TimelineModelHit.CollapsedBarHit -> "CollapsedTracksBar"
                        TimelineModelHit.EmptyHit -> "EmptyTimeline"
                    }
                    TimelineDebugStore.recordTouchHitTest(hitDesc)
                    onHitTestReport(hitDesc)

                    val longPressTimeoutMs = when (hit) {
                        is TimelineModelHit.AudioHit -> AudioTimelineConstants.LONG_PRESS_DRAG_MS // 250ms
                        is TimelineModelHit.VideoHit -> 1500L // Build 24: 1.5s long-press opens persistent in-place reorder mode
                        else -> 250L
                    }

                    val preHoldOutcome = withTimeoutOrNull(longPressTimeoutMs) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!ch.pressed) return@withTimeoutOrNull "UP"
                            if ((ch.position - downPos).getDistance() > slopPx) return@withTimeoutOrNull "MOVED"
                        }
                        "UP"
                    }

                    if (preHoldOutcome == "UP") {
                        val elapsed = System.currentTimeMillis() - downTimeMs
                        if (elapsed < longPressTimeoutMs) {
                            when (hit) {
                                is TimelineModelHit.AudioHit -> {
                                    if (isVideoReorderMode) isVideoReorderMode = false
                                    latestOnSelectAudio(hit.clip.id)
                                }
                                is TimelineModelHit.VideoHit -> {
                                    if (isVideoReorderMode) isVideoReorderMode = false
                                    latestOnTapVideo(hit.clip.id)
                                }
                                TimelineModelHit.CollapsedBarHit -> {
                                    extraTracksExpanded = true
                                }
                                TimelineModelHit.EmptyHit -> {
                                    if (extraTracksExpanded) extraTracksExpanded = false
                                    if (isVideoReorderMode) isVideoReorderMode = false
                                    latestOnDeselectAll()
                                }
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (preHoldOutcome == "MOVED") {
                        // User swiped horizontally before long-press -> let horizontalScroll handle naturally
                        return@awaitEachGesture
                    }

                    // LONG-PRESS UNLOCKED (pointer captured at timeline root — never lost!)
                    when (hit) {
                        is TimelineModelHit.AudioHit -> {
                            val targetAudio = hit.clip
                            latestOnSelectAudio(targetAudio.id)
                            latestOnCommitTrim()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            draggingAudioClipId = targetAudio.id
                            audioDragOffsetX = 0f
                            audioDragOffsetY = 0f
                            isAudioDragOverlapping = false
                            val originStartMs = targetAudio.startMs
                            val originLane = targetAudio.laneIndex
                            val originScrollPx = scrollState.value.toFloat()
                            val clipEffDurMs = targetAudio.effectiveDurationMs()
                            var accumDx = 0f
                            var accumDy = 0f

                            try {
                                drag(pointerId) { change ->
                                    val delta = change.position - change.previousPosition
                                    change.consume()
                                    accumDx += delta.x
                                    accumDy += delta.y
                                    val totalDx = accumDx + (scrollState.value.toFloat() - originScrollPx)
                                    audioDragOffsetX = totalDx
                                    audioDragOffsetY = accumDy

                                    val hoverLane = (originLane + (-accumDy / trackRowHeightPx).roundToInt())
                                        .coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)
                                    hoveredAudioLane = hoverLane

                                    val provStartMs = (originStartMs + ((totalDx / pxPerSec) * 1000.0).toLong()).coerceAtLeast(0L)
                                    val provEndMs = provStartMs + clipEffDurMs
                                    val overlaps = latestAudioClips.any { other ->
                                        other.id != targetAudio.id &&
                                            other.laneIndex == hoverLane &&
                                            provStartMs < other.endMs() &&
                                            provEndMs > other.startMs
                                    }
                                    isAudioDragOverlapping = overlaps

                                    if (change.position.x > viewportWidthPx - 36f) {
                                        coroutineScope.launch {
                                            scrollState.scrollTo((scrollState.value + 18).coerceIn(0, scrollState.maxValue))
                                        }
                                    } else if (change.position.x < 36f) {
                                        coroutineScope.launch {
                                            scrollState.scrollTo((scrollState.value - 18).coerceIn(0, scrollState.maxValue))
                                        }
                                    }
                                }
                                val finalDx = accumDx + (scrollState.value.toFloat() - originScrollPx)
                                val deltaMs = ((finalDx / pxPerSec) * 1000.0).toLong()
                                val laneDelta = (-accumDy / trackRowHeightPx).roundToInt()
                                val reqStartMs = (originStartMs + deltaMs).coerceAtLeast(0L)
                                val reqLane = (originLane + laneDelta).coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)
                                val dropOverlaps = latestAudioClips.any { other ->
                                    other.id != targetAudio.id &&
                                        other.laneIndex == reqLane &&
                                        reqStartMs < other.endMs() &&
                                        (reqStartMs + clipEffDurMs) > other.startMs
                                }
                                if (!dropOverlaps) {
                                    val snapped = latestOnMoveAudio(targetAudio.id, reqStartMs, reqLane, pxPerSec)
                                    if (snapped) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            } finally {
                                draggingAudioClipId = null
                                audioDragOffsetX = 0f
                                audioDragOffsetY = 0f
                                isAudioDragOverlapping = false
                                hoveredAudioLane = null
                            }
                        }

                        is TimelineModelHit.VideoHit -> {
                            // Build 24: Persistent In-Place Reorder Mode — stays open on finger release until Checkmark Save
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (latestIsPlaying) latestOnPause()
                            reorderDraftClips = latestClips
                            reorderSelectedClipId = hit.clip.id
                            reorderInitialFocusIndex = hit.index.coerceIn(0, (latestClips.size - 1).coerceAtLeast(0))
                            reorderDragIndex = -1
                            reorderHoverIndex = -1
                            reorderDragOffsetX = 0f
                            isVideoReorderMode = true
                        }

                        else -> {}
                    }
                }
            }
            .padding(top = 6.dp, bottom = 8.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    viewportWidthPx = coords.size.width.toFloat()
                    playheadCenterXPx = coords.positionInRoot().x + (coords.size.width / 2f)
                }
        ) {
            val timelineViewportWidthDp = maxWidth
            val halfViewportDp = timelineViewportWidthDp / 2f
            val measuredLeftDp = when {
                isRecordMode -> 0.dp
                leftControlsMeasuredWidthPx > 0f -> with(density) { leftControlsMeasuredWidthPx.toDp() }
                else -> 52.dp
            }
            // Exact startSpacer so at scrollState.value == 0, t=0 sits at exact playheadCenterXPx!
            val startSpacerDp = (halfViewportDp - measuredLeftDp).coerceAtLeast(0.dp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(state = scrollState, enabled = !isPinchZooming && draggingAudioClipId == null && draggingTextClipId == null && draggingAnimId == null && draggingFxId == null && draggingAdjId == null && draggingPipId == null && !isVideoReorderMode && !isDraggingTrimHandle),
                verticalAlignment = Alignment.Bottom
            ) {
                Spacer(modifier = Modifier.width(startSpacerDp))

                // Left Clip-Start Control: 50% Icon-Only Mute Button (Plus '+' button is now sticky-pinned on the left viewport edge!)
                if (!isRecordMode) Row(
                    modifier = Modifier
                        .onGloballyPositioned { c ->
                            leftControlsMeasuredWidthPx = c.size.width.toFloat()
                        }
                        .padding(bottom = 18.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // TASK 10: 50% smaller icon-only video mute toggle (28x25dp visual inside 44dp hit box)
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

                // Main Scrollable Track Column: x(t) = ORIGIN + t * PX_PER_SEC
                Column(
                    modifier = Modifier.width(fullSourceStripWidthDp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showTextLanes && !isRecordMode) {
                        val textClips = project.editState.textClips
                        val maxTextLane = (textClips.maxOfOrNull { it.laneIndex } ?: 0)
                            .coerceIn(0, TextTimelineConstants.MAX_TEXT_TRACKS - 1)
                        val laneCount = (maxTextLane + 1).coerceAtLeast(1)
                        val visibleRows = laneCount.coerceAtMost(TextTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL)
                        val textTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val textTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val textTrackRowPx = with(density) { (textTrackH + textTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportHeightDp = (
                            TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                                TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)
                            ).dp
                        val textVScroll = rememberScrollState()

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportHeightDp)
                                .onGloballyPositioned { c ->
                                    textViewportTopInRootPx = c.positionInRoot().y
                                    textViewportBottomInRootPx = textViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = textVScroll,
                                    enabled = laneCount > TextTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL && draggingTextClipId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(textTrackGap)
                            ) {
                                for (laneIdx in 0 until laneCount) {
                                    val laneClips = textClips.filter { it.laneIndex == laneIdx }
                                    val laneHasDrag = laneClips.any { it.id == draggingTextClipId }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(textTrackH)
                                            .zIndex(if (laneHasDrag) 25f else 0f)
                                    ) {
                                        laneClips.forEach { tc ->
                                            key(tc.id) {
                                                TextTimelineClipBox(
                                                    clip = tc,
                                                    allTextClips = textClips,
                                                    isSelected = tc.id == selectedTextClipId,
                                                    pxPerSec = pxPerSec,
                                                    trackRowHeightPx = textTrackRowPx,
                                                    onSelect = { onSelectTextClip(tc.id) },
                                                    onEdit = { onEditTextClip(tc.id) },
                                                    onTrimStart = {
                                                        isDraggingTrimHandle = true
                                                        onCommitTrimSnapshot()
                                                    },
                                                    onTrimEnd = { isDraggingTrimHandle = false },
                                                    onLiveTrimLeft = { dMs -> onLiveTrimTextClipLeft(tc.id, dMs) },
                                                    onLiveTrimRight = { dMs -> onLiveTrimTextClipRight(tc.id, dMs) },
                                                    onDragActiveChanged = { active ->
                                                        draggingTextClipId = if (active) tc.id else null
                                                    },
                                                    onCommitMove = { newStartMs, newLane ->
                                                        onMoveTextClip(tc.id, newStartMs, newLane)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (showAnimationLanes && !isRecordMode) {
                        val animClips = project.editState.activeEffectsPlan?.comboAnimations.orEmpty()
                        val maxAnimLane = animClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val animLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxAnimLane, draggingAnimId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(animLaneCount)
                        val animTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val animTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val animTrackRowPx = with(density) { (animTrackH + animTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val animVScroll = rememberScrollState()
                        val allAnimSpans = remember(animClips) {
                            animClips.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = animVScroll,
                                    enabled = animLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingAnimId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(animTrackGap)
                            ) {
                                for (laneIdx in (animLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                    val laneClips = animClips.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                    val laneHasDrag = laneClips.any { it.id == draggingAnimId }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(animTrackH)
                                            .zIndex(if (laneHasDrag) 25f else 0f)
                                            .background(if (draggingAnimId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                    ) {
                                        laneClips.forEach { ac ->
                                            key(ac.id) {
                                                AnimationTimelineClipBox(
                                                    clip = ac,
                                                    allSpans = allAnimSpans,
                                                    isSelected = ac.id == selectedAnimationId,
                                                    pxPerSec = pxPerSec,
                                                    trackRowHeightPx = animTrackRowPx,
                                                    laneCount = animLaneCount,
                                                    onSelect = { onSelectAnimation(ac.id) },
                                                    onEdit = { onEditAnimation(ac.id) },
                                                    onTrimStart = {
                                                        isDraggingTrimHandle = true
                                                        onCommitTrimSnapshot()
                                                    },
                                                    onTrimEnd = { isDraggingTrimHandle = false },
                                                    onLiveTrimLeft = { dMs -> onLiveTrimAnimationLeft(ac.id, dMs) },
                                                    onLiveTrimRight = { dMs -> onLiveTrimAnimationRight(ac.id, dMs) },
                                                    onDragActiveChanged = { active -> draggingAnimId = if (active) ac.id else null },
                                                    onCommitMove = { newStartMs, newLane -> onMoveAnimation(ac.id, newStartMs, newLane) }
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    } else if (showEffectLanes && !isRecordMode) {
                        val fxClips = project.editState.activeEffectsPlan?.visualEffects.orEmpty()
                        val maxFxLane = fxClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val fxLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxFxLane, draggingFxId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(fxLaneCount)
                        val fxTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val fxTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val fxTrackRowPx = with(density) { (fxTrackH + fxTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val fxVScroll = rememberScrollState()
                        val allFxSpans = remember(fxClips) {
                            fxClips.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = fxVScroll,
                                    enabled = fxLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingFxId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(fxTrackGap)
                            ) {
                                for (laneIdx in (fxLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                    val laneClips = fxClips.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                    val laneHasDrag = laneClips.any { it.id == draggingFxId }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(fxTrackH)
                                            .zIndex(if (laneHasDrag) 25f else 0f)
                                            .background(if (draggingFxId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                    ) {
                                        laneClips.forEach { fx ->
                                            key(fx.id) {
                                                EffectTimelineClipBox(
                                                    clip = fx,
                                                    allSpans = allFxSpans,
                                                    isSelected = fx.id == selectedEffectId,
                                                    pxPerSec = pxPerSec,
                                                    trackRowHeightPx = fxTrackRowPx,
                                                    laneCount = fxLaneCount,
                                                    onSelect = { onSelectEffect(fx.id) },
                                                    onEdit = { onEditEffect(fx.id) },
                                                    onTrimStart = {
                                                        isDraggingTrimHandle = true
                                                        onCommitTrimSnapshot()
                                                    },
                                                    onTrimEnd = { isDraggingTrimHandle = false; onTrimEffectEnd(fx.id) },
                                                    onLiveTrimLeft = { dMs -> onLiveTrimEffectLeft(fx.id, dMs) },
                                                    onLiveTrimRight = { dMs -> onLiveTrimEffectRight(fx.id, dMs) },
                                                    onDragActiveChanged = { active -> draggingFxId = if (active) fx.id else null },
                                                    onCommitMove = { newStartMs, newLane -> onMoveEffect(fx.id, newStartMs, newLane) }
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    } else if (showAdjustmentLanes && !isRecordMode) {
                        val adjLayers = project.editState.activeEffectsPlan?.adjustmentLayers.orEmpty()
                        val maxAdjLane = adjLayers.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val adjLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxAdjLane, draggingAdjId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(adjLaneCount)
                        val adjTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val adjTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val adjTrackRowPx = with(density) { (adjTrackH + adjTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val adjVScroll = rememberScrollState()
                        val allAdjSpans = remember(adjLayers) {
                            adjLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = adjVScroll,
                                    enabled = adjLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingAdjId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(adjTrackGap)
                            ) {
                                for (laneIdx in (adjLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                    val laneClips = adjLayers.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                    val laneHasDrag = laneClips.any { it.id == draggingAdjId }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(adjTrackH)
                                            .zIndex(if (laneHasDrag) 25f else 0f)
                                            .background(if (draggingAdjId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                    ) {
                                        laneClips.forEach { al ->
                                            key(al.id) {
                                                AdjustmentTimelineClipBox(
                                                    layer = al,
                                                    allSpans = allAdjSpans,
                                                    isSelected = al.id == selectedAdjustmentId,
                                                    pxPerSec = pxPerSec,
                                                    trackRowHeightPx = adjTrackRowPx,
                                                    laneCount = adjLaneCount,
                                                    onSelect = { onSelectAdjustment(al.id) },
                                                    onEdit = { onEditAdjustment(al.id) },
                                                    onTrimStart = {
                                                        isDraggingTrimHandle = true
                                                        onCommitTrimSnapshot()
                                                    },
                                                    onTrimEnd = { isDraggingTrimHandle = false },
                                                    onLiveTrimLeft = { dMs -> onLiveTrimAdjustmentLeft(al.id, dMs) },
                                                    onLiveTrimRight = { dMs -> onLiveTrimAdjustmentRight(al.id, dMs) },
                                                    onDragActiveChanged = { active -> draggingAdjId = if (active) al.id else null },
                                                    onCommitMove = { newStartMs, newLane -> onMoveAdjustment(al.id, newStartMs, newLane) }
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    } else if (showStickyLanes && !isRecordMode) {
                        val stickyClips = project.editState.stickyClips
                        val maxStickyLane = stickyClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val stickyLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxStickyLane, draggingStickyId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(stickyLaneCount)
                        val stkTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val stkTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val stkTrackRowPx = with(density) { (stkTrackH + stkTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val stkVScroll = rememberScrollState()
                        val allStickySpans = remember(stickyClips) {
                            stickyClips.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = stkVScroll,
                                    enabled = stickyLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingStickyId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(stkTrackGap)
                            ) {
                                for (laneIdx in (stickyLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                        val laneClips = stickyClips.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                        val laneHasDrag = laneClips.any { it.id == draggingStickyId }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(stkTrackH)
                                                .zIndex(if (laneHasDrag) 25f else 0f)
                                                .background(if (draggingStickyId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                        ) {
                                            laneClips.forEach { sc ->
                                                key(sc.id) {
                                                    StickyTimelineClipBox(
                                                        clip = sc,
                                                        allSpans = allStickySpans,
                                                        isSelected = sc.id == selectedStickyId,
                                                        pxPerSec = pxPerSec,
                                                        trackRowHeightPx = stkTrackRowPx,
                                                        laneCount = stickyLaneCount,
                                                        onSelect = { onSelectSticky(sc.id) },
                                                        onEdit = { onEditSticky(sc.id) },
                                                        onTrimStart = {
                                                            isDraggingTrimHandle = true
                                                            onCommitTrimSnapshot()
                                                        },
                                                        onTrimEnd = { isDraggingTrimHandle = false },
                                                        onLiveTrimLeft = { dMs -> onLiveTrimStickyLeft(sc.id, dMs) },
                                                        onLiveTrimRight = { dMs -> onLiveTrimStickyRight(sc.id, dMs) },
                                                        onDragActiveChanged = { active -> draggingStickyId = if (active) sc.id else null },
                                                        onCommitMove = { newStartMs, newLane -> onMoveSticky(sc.id, newStartMs, newLane) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (showMaskLanes && !isRecordMode) {
                        val maskLayers = project.editState.activeEffectsPlan?.maskLayers.orEmpty()
                        val maxMaskLane = maskLayers.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val maskLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxMaskLane, draggingMaskId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(maskLaneCount)
                        val maskTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val maskTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val maskTrackRowPx = with(density) { (maskTrackH + maskTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val maskVScroll = rememberScrollState()
                        val allMaskSpans = remember(maskLayers) {
                            maskLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = maskVScroll,
                                    enabled = maskLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingMaskId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(maskTrackGap)
                            ) {
                                for (laneIdx in (maskLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                        val laneMasks = maskLayers.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                        val laneHasDrag = laneMasks.any { it.id == draggingMaskId }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(maskTrackH)
                                                .zIndex(if (laneHasDrag) 25f else 0f)
                                                .background(if (draggingMaskId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                        ) {
                                            laneMasks.forEach { ml ->
                                                key(ml.id) {
                                                    MaskTimelineClipBox(
                                                        layer = ml,
                                                        allSpans = allMaskSpans,
                                                        isSelected = ml.id == selectedMaskId,
                                                        pxPerSec = pxPerSec,
                                                        trackRowHeightPx = maskTrackRowPx,
                                                        laneCount = maskLaneCount,
                                                        onSelect = { onSelectMask(ml.id) },
                                                        onTrimStart = {
                                                            isDraggingTrimHandle = true
                                                            onCommitTrimSnapshot()
                                                        },
                                                        onTrimEnd = { isDraggingTrimHandle = false },
                                                        onLiveTrimLeft = { dMs -> onLiveTrimMaskLeft(ml.id, dMs) },
                                                        onLiveTrimRight = { dMs -> onLiveTrimMaskRight(ml.id, dMs) },
                                                        onDragActiveChanged = { active -> draggingMaskId = if (active) ml.id else null },
                                                        onCommitMove = { newStartMs, newLane -> onMoveMask(ml.id, newStartMs, newLane) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (showKeyframeLanes && !isRecordMode) {
                        val kfList = project.editState.activeEffectsPlan?.cameraKeyframes.orEmpty()
                        KeyframeTimelineLane(
                            keyframes = kfList,
                            selectedKeyframeId = selectedKeyframeId,
                            totalDurationMs = totalDurationMs,
                            pxPerSec = pxPerSec,
                            trackHeightDp = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP,
                            onSelectAndJump = onSelectAndJumpKeyframe,
                            onDragStart = {
                                isDraggingTrimHandle = true
                                onCommitTrimSnapshot()
                            },
                            onDragEnd = { isDraggingTrimHandle = false },
                            onMoveKeyframe = onMoveKeyframe
                        )
                    } else if (showPipLanes && !isRecordMode) {
                        val pipClips = project.editState.pipClips
                        val maxPipLane = pipClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                        val pipLaneCount = StripLaneCollisionEngine.computeEffectiveLaneCount(maxPipLane, draggingPipId != null)
                        val visibleRows = StripLaneCollisionEngine.computeVisibleRows(pipLaneCount)
                        val pipTrackH = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp
                        val pipTrackGap = TextTimelineConstants.TEXT_TRACK_SPACING_DP.dp
                        val pipTrackRowPx = with(density) { (pipTrackH + pipTrackGap).toPx() }.coerceAtLeast(1f)
                        val viewportH = (TextTimelineConstants.TEXT_TRACK_HEIGHT_DP * visibleRows +
                            TextTimelineConstants.TEXT_TRACK_SPACING_DP * (visibleRows - 1).coerceAtLeast(0)).dp
                        val pipVScroll = rememberScrollState()
                        val allPipSpans = remember(pipClips) {
                            pipClips.map { StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportH)
                                .onGloballyPositioned { c ->
                                    stripViewportTopInRootPx = c.positionInRoot().y
                                    stripViewportBottomInRootPx = stripViewportTopInRootPx + c.size.height.toFloat()
                                }
                                .verticalScroll(
                                    state = pipVScroll,
                                    enabled = pipLaneCount > StripLaneCollisionEngine.MAX_VISIBLE_STRIP_LANES && draggingPipId == null
                                )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(pipTrackGap)
                            ) {
                                for (laneIdx in (pipLaneCount - 1) downTo 0) {
                                    key(laneIdx) {
                                    val laneClips = pipClips.filter { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) == laneIdx }
                                    val laneHasDrag = laneClips.any { it.id == draggingPipId }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(pipTrackH)
                                            .zIndex(if (laneHasDrag) 25f else 0f)
                                            .background(if (draggingPipId != null) Color.White.copy(alpha = 0.03f) else Color.Transparent, RoundedCornerShape(4.dp))
                                    ) {
                                        laneClips.forEach { pc ->
                                            key(pc.id) {
                                                PipTimelineClipBox(
                                                    clip = pc,
                                                    allSpans = allPipSpans,
                                                    isSelected = pc.id == selectedPipId,
                                                    pxPerSec = pxPerSec,
                                                    trackRowHeightPx = pipTrackRowPx,
                                                    laneCount = pipLaneCount,
                                                    onSelect = { onSelectPip(pc.id) },
                                                    onTrimStart = {
                                                        isDraggingTrimHandle = true
                                                        onCommitTrimSnapshot()
                                                    },
                                                    onTrimEnd = { isDraggingTrimHandle = false },
                                                    onLiveTrimLeft = { dMs -> onLiveTrimPipLeft(pc.id, dMs) },
                                                    onLiveTrimRight = { dMs -> onLiveTrimPipRight(pc.id, dMs) },
                                                    onDragActiveChanged = { active -> draggingPipId = if (active) pc.id else null },
                                                    onCommitMove = { newStartMs, newLane -> onMovePip(pc.id, newStartMs, newLane) }
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    } else if (showAudioLanes && !isRecordMode) {
                        val fixedAudioViewportHeightDp = (
                            AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP * AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL +
                                AudioTimelineConstants.AUDIO_TRACK_SPACING_DP * (AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL - 1)
                            ).dp

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(fixedAudioViewportHeightDp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { c ->
                                        audioViewportTopInRootPx = c.positionInRoot().y
                                        audioViewportBottomInRootPx = audioViewportTopInRootPx + c.size.height.toFloat()
                                    },
                                verticalArrangement = Arrangement.spacedBy(trackSpacingDp)
                            ) {
                                if (hasCollapsedBar) {
                                    val extraClips = audioClips.filter { it.laneIndex in extraCollapsedLanes }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(0xFF232733))
                                            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                                            .clickable { extraTracksExpanded = true }
                                    ) {
                                        extraClips.forEach { ec ->
                                            val sDp = ((ec.startMs / 1000f) * activePxPerSecDp).dp
                                            val wDp = ((ec.effectiveDurationMs() / 1000f) * activePxPerSecDp).coerceAtLeast(6f).dp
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
                                            text = "Collapse extra tracks",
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
                                        val laneHasDraggedClip = clipsInLane.any { it.id == draggingAudioClipId }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(trackHeightDp)
                                                .zIndex(if (laneHasDraggedClip) 20f else 0f)
                                                .background(
                                                    color = when {
                                                        isTargetLane && isAudioDragOverlapping -> StudioRose.copy(alpha = 0.16f)
                                                        isTargetLane -> StudioCyan.copy(alpha = 0.14f)
                                                        else -> Color.Transparent
                                                    },
                                                    shape = RoundedCornerShape(5.dp)
                                                )
                                        ) {
                                            if (liveRecording.isActive && liveRecording.laneIndex == laneIdx) {
                                                val liveStartDp = ((liveRecording.startTimeMs / 1000f) * activePxPerSecDp).dp
                                                val liveWidthDp = ((liveRecording.durationMs / 1000f) * activePxPerSecDp)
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

                                            val trackOriginPx = with(density) { (startSpacerDp + measuredLeftDp).toPx() }

                                            clipsInLane.forEach { ac ->
                                                key(ac.id) {
                                                    val isBeingDragged = draggingAudioClipId == ac.id
                                                    val clipAbsStartPx = trackOriginPx + (ac.startMs / 1000f) * pxPerSec

                                                    AudioCurtainClipBox(
                                                        clip = ac,
                                                        isSelected = ac.id == selectedAudioClipId,
                                                        isDraggingMove = isBeingDragged,
                                                        isDragOverlapping = isBeingDragged && isAudioDragOverlapping,
                                                        dragTx = if (isBeingDragged) audioDragOffsetX else 0f,
                                                        dragTy = if (isBeingDragged) audioDragOffsetY else 0f,
                                                        pxPerSec = pxPerSec,
                                                        scrollState = scrollState,
                                                        clipAbsStartPx = clipAbsStartPx,
                                                        viewportWidthPx = viewportWidthPx,
                                                        onGestureStart = {
                                                            isDraggingTrimHandle = true
                                                            onCommitTrimSnapshot()
                                                        },
                                                        onGestureEnd = {
                                                            isDraggingTrimHandle = false
                                                        },
                                                        onLiveTrimLeft = { deltaMs ->
                                                            onLiveTrimAudioClipLeft(ac.id, deltaMs, pxPerSec)
                                                        },
                                                        onLiveTrimRight = { deltaMs ->
                                                            onLiveTrimAudioClipRight(ac.id, deltaMs, pxPerSec)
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

                    // VIDEO FILMSTRIP ROW (Zero physical gap; 2px split divider drawn inside clip border)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(InShotTimelineConstants.FILMSTRIP_HEIGHT_DP.dp)
                            .onGloballyPositioned { c ->
                                videoRowTopInRootPx = c.positionInRoot().y
                                videoRowBottomInRootPx = videoRowTopInRootPx + c.size.height.toFloat()
                            }
                    ) {
                        if (isVideoReorderMode) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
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
                                            animationSpec = tween(durationMillis = 150),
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
                                        val clipOwnFrames = clipFilmstrips[vClip.id].orEmpty()
                                        val thumbBmp = clipOwnFrames.firstOrNull() ?: TimelineCoordinateEngine.resolveThumbnailForSourceTime(
                                            sourceKey = vClip.uriString ?: vClip.id,
                                            sourceTimeMs = (vClip.trimStartRatio * vClip.durationMs).toLong(),
                                            totalSourceDurationMs = vClip.durationMs,
                                            thumbs = filmstripThumbs
                                        )
                                        val secVal = vClip.visibleDurationMs() / 1000f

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
                                                    .align(Alignment.TopStart)
                                                    .padding(2.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color.Black.copy(alpha = 0.78f))
                                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = vClip.sequenceBadge(idx),
                                                    color = StudioCyan,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold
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
                                                    text = String.format(Locale.US, "%.1fs", secVal),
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
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                            ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .background(Color.Black),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                val videoDiamondTimesMs = buildList {
                                    project.editState.activeEffectsPlan?.cameraKeyframes?.forEach { add(it.timeMs) }
                                    project.editState.activeEffectsPlan?.maskLayers?.forEach { m ->
                                        addAll(UniversalKeyframeEngine.allGlobalTimestampsMs(m.keyframeChannels, m.startMs))
                                    }
                                }.distinct().sorted()
                                var runningClipGlobalStartMs = 0L
                                clips.forEachIndexed { clipIdx, clip ->
                                    val thisClipStartMs = runningClipGlobalStartMs
                                    runningClipGlobalStartMs += clip.visibleDurationMs()
                                    key(clip.id) {
                                        val isSelected = isVideoClipSelected && (clip.id == selectedVideoClipId || clips.size == 1)
                                        CurtainTrimFilmstripClipBox(
                                            clip = clip,
                                            clipIndex = clipIdx,
                                            clipStartGlobalMs = thisClipStartMs,
                                            keyframeGlobalMs = videoDiamondTimesMs,
                                            isSelected = isSelected,
                                            hasSplitDivider = clips.size > 1 && clipIdx > 0,
                                            showAudioModeLabels = showAudioLanes && !isRecordMode,
                                            showOriginalIndigoTint = showAudioLanes && !isRecordMode,
                                            filmstripThumbs = clipFilmstrips[clip.id].orEmpty().ifEmpty { filmstripThumbs },
                                            pxPerSec = pxPerSec,
                                            onHandleGrabbed = {
                                                isDraggingTrimHandle = true
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onCommitTrimSnapshot()
                                            },
                                            onLiveTrim = { newStartRatio, newEndRatio, edgeLocalMs ->
                                                onLiveTrimVideoClip(clip.id, newStartRatio, newEndRatio, edgeLocalMs)
                                            },
                                            onLiveResizePhoto = { newDurMs ->
                                                onLiveResizePhotoClip(clip.id, newDurMs)
                                            },
                                            onHandleReleased = {
                                                isDraggingTrimHandle = false
                                                if (InShotTimelineConstants.REANCHOR_ON_RELEASE) {
                                                    val targetScrollPx = visibleGlobalMsToScrollPx(currentTimeMsState.value)
                                                        .coerceIn(0, scrollState.maxValue)
                                                    val delta = (targetScrollPx - scrollState.value).toFloat()
                                                    if (abs(delta) > 2f) {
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
                            if (clips.size > 1) {
                                var seamCursorMs = 0L
                                for (seamIdx in 0 until clips.lastIndex) {
                                    val cItem = clips[seamIdx]
                                    seamCursorMs += cItem.visibleDurationMs()
                                    val seamXPx = (seamCursorMs / 1000f) * pxPerSec
                                    val seamXDp = with(density) { seamXPx.toDp() }
                                    val hasTrans = cItem.transitionOutType.isNotBlank() && cItem.transitionOutType != "none"
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .offset(x = (seamXDp - 9.dp).coerceAtLeast(0.dp), y = 1.dp)
                                            .size(18.dp)
                                            .clickable { onTapTransitionDot(seamIdx) },
                                        contentAlignment = Alignment.BottomCenter
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(bottom = 1.dp)
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(if (hasTrans) StudioCyan else Color(0xEE1F2430))
                                                .border(
                                                    width = 1.dp,
                                                    color = if (hasTrans) Color.White else Color(0xCCFFFFFF),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(if (hasTrans) 4.dp else 3.dp)
                                                    .clip(CircleShape)
                                                    .background(if (hasTrans) Color(0xFF0A0E14) else Color.White)
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }

                        // InShot Record Mode: translucent coral-red sweep ON TOP of video filmstrip
                        val activeRedSpan: Pair<Long, Long>? = when {
                            liveRecording.isActive && liveRecording.durationMs > 0L ->
                                liveRecording.startTimeMs to (liveRecording.startTimeMs + liveRecording.durationMs)
                            isRecordMode && sessionRecordedRangeMs != null -> sessionRecordedRangeMs
                            else -> null
                        }
                        if (activeRedSpan != null) {
                            val spanDurMs = (activeRedSpan.second - activeRedSpan.first).coerceAtLeast(50L)
                            val sweepStartDp = ((activeRedSpan.first / 1000f) * activePxPerSecDp).dp
                            val sweepWidthDp = ((spanDurMs / 1000f) * activePxPerSecDp).coerceAtLeast(4f).dp
                            Box(
                                modifier = Modifier
                                    .offset(x = sweepStartDp)
                                    .width(sweepWidthDp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFE53935).copy(alpha = 0.58f))
                            )
                        }
                    }

                    // Precision Time Ruler using exact same PX_PER_SEC_DP
                    InShotTimeRuler(
                        totalDurationSec = totalDurationSec,
                        pxPerSecDp = activePxPerSecDp
                    )
                }

                Spacer(modifier = Modifier.width(halfViewportDp))
            }

            // FIXED 3dp WHITE VERTICAL PLAYHEAD LINE AT EXACT HORIZONTAL CENTER (NEVER MOVES!)
            val visibleAudioRows = visibleLanesToRender.size.coerceAtMost(AudioTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL)
            val textVisibleRows = if (showTextLanes && !isRecordMode) {
                val maxTL = (project.editState.textClips.maxOfOrNull { it.laneIndex } ?: 0) + 1
                maxTL.coerceIn(1, TextTimelineConstants.MAX_VISIBLE_TRACKS_BEFORE_SCROLL)
            } else 0
            val animVisibleRows = if (showAnimationLanes && !isRecordMode) {
                val m = project.editState.activeEffectsPlan?.comboAnimations?.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingAnimId != null))
            } else 0
            val fxVisibleRows = if (showEffectLanes && !isRecordMode) {
                val m = project.editState.activeEffectsPlan?.visualEffects?.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingFxId != null))
            } else 0
            val adjVisibleRows = if (showAdjustmentLanes && !isRecordMode) {
                val m = project.editState.activeEffectsPlan?.adjustmentLayers?.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingAdjId != null))
            } else 0
            val pipVisibleRows = if (showPipLanes && !isRecordMode) {
                val m = project.editState.pipClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingPipId != null))
            } else 0
            val stickyVisibleRows = if (showStickyLanes && !isRecordMode) {
                val m = project.editState.stickyClips.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingStickyId != null))
            } else 0
            val maskVisibleRows = if (showMaskLanes && !isRecordMode) {
                val m = project.editState.activeEffectsPlan?.maskLayers?.maxOfOrNull { it.laneIndex.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1) } ?: 0
                StripLaneCollisionEngine.computeVisibleRows(StripLaneCollisionEngine.computeEffectiveLaneCount(m, draggingMaskId != null))
            } else 0
            val stripRowStep = TextTimelineConstants.TEXT_TRACK_HEIGHT_DP + TextTimelineConstants.TEXT_TRACK_SPACING_DP
            val audioExtraHeightDp = when {
                showTextLanes && !isRecordMode && textVisibleRows > 0 -> (textVisibleRows * stripRowStep).dp
                showAnimationLanes && !isRecordMode -> (animVisibleRows * stripRowStep).dp
                showEffectLanes && !isRecordMode -> (fxVisibleRows * stripRowStep).dp
                showAdjustmentLanes && !isRecordMode -> (adjVisibleRows * stripRowStep).dp
                showPipLanes && !isRecordMode -> (pipVisibleRows * stripRowStep).dp
                showStickyLanes && !isRecordMode -> (stickyVisibleRows * stripRowStep).dp
                showMaskLanes && !isRecordMode -> (maskVisibleRows * stripRowStep).dp
                showKeyframeLanes && !isRecordMode -> stripRowStep.dp
                showAudioLanes && !isRecordMode && visibleAudioRows > 0 ->
                    (visibleAudioRows * (AudioTimelineConstants.AUDIO_TRACK_HEIGHT_DP + AudioTimelineConstants.AUDIO_TRACK_SPACING_DP)).dp
                else -> 0.dp
            }
            if (!isVideoReorderMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(InShotTimelineConstants.PLAYHEAD_WIDTH_DP.dp)
                        .height((InShotTimelineConstants.FILMSTRIP_HEIGHT_DP + 16).dp + audioExtraHeightDp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                )
            }

            // Build 24: Sticky Left-Anchored '+' Button — stays pinned on left edge while timeline scrolls freely!
            if (!isRecordMode && !isVideoReorderMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .zIndex(40f)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xF5111319), Color(0xE0111319), Color.Transparent)
                            )
                        )
                        .onGloballyPositioned { c ->
                            stickyPlusRightInRootPx = c.positionInRoot().x + c.size.width.toFloat()
                        }
                        .padding(start = 10.dp, end = 12.dp, bottom = 18.dp, top = 4.dp),
                    contentAlignment = Alignment.Center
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
                }
            }

            // Build 24: Persistent In-Place Clip Reorder Overlay (triggered by 1.5s long press, stays open on finger release, saved via Checkmark)
            if (isVideoReorderMode && reorderDraftClips.isNotEmpty()) {
                val reorderListState = rememberLazyListState()
                LaunchedEffect(isVideoReorderMode, reorderInitialFocusIndex) {
                    if (isVideoReorderMode && reorderDraftClips.isNotEmpty()) {
                        val scrollIdx = (reorderInitialFocusIndex - 1).coerceIn(0, reorderDraftClips.lastIndex)
                        reorderListState.scrollToItem(scrollIdx)
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .zIndex(60f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFA141720))
                        .border(1.dp, StudioCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF252A36))
                                .clickable {
                                    isVideoReorderMode = false
                                    reorderDraftClips = emptyList()
                                    reorderDragIndex = -1
                                    reorderHoverIndex = -1
                                    reorderDragOffsetX = 0f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.CloseCross,
                                contentDescription = "Cancel reorder",
                                tint = Color(0xFFD0D5E0),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "Reorder Clips (${reorderDraftClips.size}) · Hold & drag to move",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(StudioCyan)
                                .clickable {
                                    val finalOrder = reorderDraftClips
                                    val focusId = reorderSelectedClipId
                                    isVideoReorderMode = false
                                    reorderDraftClips = emptyList()
                                    reorderDragIndex = -1
                                    reorderHoverIndex = -1
                                    reorderDragOffsetX = 0f
                                    latestOnCommitReorderedVideo(finalOrder, focusId)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.CheckMark,
                                contentDescription = "Save sequence",
                                tint = Color(0xFF071018),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    val tileStepPx = with(density) { 64.dp.toPx() }.coerceAtLeast(1f)
                    LazyRow(
                        state = reorderListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        userScrollEnabled = reorderDragIndex < 0
                    ) {
                        itemsIndexed(reorderDraftClips, key = { _, item -> item.id }) { idx, vClip ->
                            val isDragged = reorderDragIndex == idx
                            val isSel = reorderSelectedClipId == vClip.id
                            val tileScale by animateFloatAsState(
                                targetValue = if (isDragged) 1.12f else 1.0f,
                                animationSpec = tween(durationMillis = 120),
                                label = "reorderScale"
                            )
                            val clipOwnFrames = clipFilmstrips[vClip.id].orEmpty()
                            val thumbBmp = clipOwnFrames.firstOrNull() ?: TimelineCoordinateEngine.resolveThumbnailForSourceTime(
                                sourceKey = vClip.uriString ?: vClip.id,
                                sourceTimeMs = (vClip.trimStartRatio * vClip.durationMs).toLong(),
                                totalSourceDurationMs = vClip.durationMs,
                                thumbs = filmstripThumbs
                            )
                            val secVal = vClip.visibleDurationMs() / 1000f

                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .zIndex(if (isDragged) 30f else if (isSel) 5f else 0f)
                                    .graphicsLayer {
                                        translationX = if (isDragged) reorderDragOffsetX else 0f
                                        scaleX = tileScale
                                        scaleY = tileScale
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF282C37))
                                    .border(
                                        width = if (isDragged || isSel) 2.2.dp else 1.dp,
                                        color = when {
                                            isDragged -> Color.White
                                            isSel -> StudioCyan
                                            else -> Color.White.copy(alpha = 0.30f)
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .pointerInput(vClip.id) {
                                        detectTapGestures(
                                            onTap = { reorderSelectedClipId = vClip.id }
                                        )
                                    }
                                    .pointerInput(vClip.id, tileStepPx) {
                                        var activeDragIdx = -1
                                        var accumX = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                val curIdx = reorderDraftClips.indexOfFirst { it.id == vClip.id }
                                                if (curIdx >= 0) {
                                                    activeDragIdx = curIdx
                                                    reorderSelectedClipId = vClip.id
                                                    reorderDragIndex = curIdx
                                                    reorderHoverIndex = curIdx
                                                    accumX = 0f
                                                    reorderDragOffsetX = 0f
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                if (activeDragIdx < 0) return@detectDragGesturesAfterLongPress
                                                accumX += dragAmount.x
                                                val slotShift = (accumX / tileStepPx).toInt()
                                                if (slotShift != 0) {
                                                    val nextIdx = (activeDragIdx + slotShift).coerceIn(0, reorderDraftClips.lastIndex)
                                                    if (nextIdx != activeDragIdx) {
                                                        reorderDraftClips = StripLaneCollisionEngine.moveItemInDraft(
                                                            reorderDraftClips,
                                                            activeDragIdx,
                                                            nextIdx
                                                        )
                                                        activeDragIdx = nextIdx
                                                        reorderDragIndex = nextIdx
                                                        reorderHoverIndex = nextIdx
                                                        accumX -= slotShift * tileStepPx
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                                reorderDragOffsetX = accumX
                                            },
                                            onDragEnd = {
                                                activeDragIdx = -1
                                                reorderDragIndex = -1
                                                reorderHoverIndex = -1
                                                reorderDragOffsetX = 0f
                                            },
                                            onDragCancel = {
                                                activeDragIdx = -1
                                                reorderDragIndex = -1
                                                reorderHoverIndex = -1
                                                reorderDragOffsetX = 0f
                                            }
                                        )
                                    }
                            ) {
                                if (thumbBmp != null) {
                                    Image(
                                        bitmap = cachedTimelineImageBitmap(thumbBmp),
                                        contentDescription = vClip.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(3.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (isSel) StudioCyan else Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = if (isSel) Color.Black else Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold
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
                                        text = String.format(Locale.US, "%.1fs", secVal),
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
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

        // Bottom Timecode Row: Isolated scroll read so 60fps scroll NEVER recomposes the timeline!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF222633))
                        .border(1.dp, Color(0xFF3A4154), RoundedCornerShape(5.dp))
                        .clickable {
                            if (latestIsPlaying) latestOnPause()
                            val fps = VideoPlaybackController.activeClipFpsSnapshot
                            val stepped = TimelineCoordinateEngine.stepTimeMsByFrames(
                                currentTimeMsState.value,
                                deltaFrames = -1,
                                fps = fps,
                                totalDurationMs = latestTotalDurMs
                            )
                            latestOnUserScrub(stepped)
                            VideoPlaybackController.notifyActiveScrubSettled()
                        }
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(text = "◀", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                IsolatedFrameAccurateTimecode(
                    scrollState = scrollState,
                    getScrollTimeMs = { px -> freshScrollTimeMs(px) }
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF222633))
                        .border(1.dp, Color(0xFF3A4154), RoundedCornerShape(5.dp))
                        .clickable {
                            if (latestIsPlaying) latestOnPause()
                            val fps = VideoPlaybackController.activeClipFpsSnapshot
                            val stepped = TimelineCoordinateEngine.stepTimeMsByFrames(
                                currentTimeMsState.value,
                                deltaFrames = +1,
                                fps = fps,
                                totalDurationMs = latestTotalDurMs
                            )
                            latestOnUserScrub(stepped)
                            VideoPlaybackController.notifyActiveScrubSettled()
                        }
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(text = "▶", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (isPinchZooming || abs(timelineZoomScale - 1.0f) > 0.06f) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF222633))
                        .border(1.dp, StudioCyan.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable {
                            timelineZoomScale = 1.0f
                        }
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx", timelineZoomScale),
                        color = StudioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = formatInShotTimecode(totalDurationMs / 1000f, showCentiseconds = false),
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
    clipIndex: Int = 0,
    clipStartGlobalMs: Long = 0L,
    keyframeGlobalMs: List<Long> = emptyList(),
    isSelected: Boolean,
    hasSplitDivider: Boolean,
    showAudioModeLabels: Boolean,
    showOriginalIndigoTint: Boolean,
    filmstripThumbs: List<Bitmap>,
    pxPerSec: Float,
    onHandleGrabbed: () -> Unit,
    onLiveTrim: (Float, Float, Long) -> Unit,
    onLiveResizePhoto: (Long) -> Unit = {},
    onHandleReleased: () -> Unit
) {
    val latestClip by rememberUpdatedState(clip)
    val latestOnLiveTrim by rememberUpdatedState(onLiveTrim)
    val latestOnResizePhoto by rememberUpdatedState(onLiveResizePhoto)
    val latestOnGrab by rememberUpdatedState(onHandleGrabbed)
    val latestOnRelease by rememberUpdatedState(onHandleReleased)

    // True InShot Magnetic Ripple width: uses the exact same pure visibleTimeMsToPxFloat equation as ruler & track!
    val visMs = clip.visibleDurationMs()
    val visibleSec = (visMs / 1000f).coerceAtLeast(InShotTimelineConstants.MIN_CLIP_DURATION_SEC)
    val clipDensity = LocalDensity.current
    val visibleWindowWidthDp = with(clipDensity) {
        TimelineCoordinateEngine.visibleTimeMsToPxFloat(visMs, pxPerSec, visMs).toDp()
    }

    Box(
        modifier = Modifier
            .width(visibleWindowWidthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(
                width = if (isSelected) 3.5.dp else 1.dp,
                color = if (isSelected) Color.White else Color(0xFF3A3A3A),
                shape = RoundedCornerShape(8.dp)
            )
    ) {
        // 1. Per-clip real filmstrip thumbnails filling the exact visible clip width
        Row(modifier = Modifier.fillMaxSize()) {
            val tileCount = ceil((visibleWindowWidthDp.value / 56f).toDouble()).toInt().coerceIn(1, 28)
            for (t in 0 until tileCount) {
                val bmp = if (filmstripThumbs.isEmpty()) {
                    null
                } else if (clip.isPhoto || filmstripThumbs.size == 1) {
                    filmstripThumbs.first()
                } else {
                    val frac = if (tileCount <= 1) 0f else t.toFloat() / (tileCount - 1).toFloat()
                    val frameIdx = (frac * (filmstripThumbs.size - 1)).roundToInt().coerceIn(0, filmstripThumbs.lastIndex)
                    filmstripThumbs[frameIdx]
                }
                if (bmp != null) {
                    Image(
                        bitmap = cachedTimelineImageBitmap(bmp),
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
                            .background(if (t % 2 == 0) Color(0xFF1E222B) else Color(0xFF151820))
                    )
                }
            }
        }

        // Inner 2px split divider drawn inside clip bounds (adds 0px to x(t) layout!)
        if (hasSplitDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(InShotTimelineConstants.SPLIT_DIVIDER_GAP_DP.dp)
                    .fillMaxHeight()
                    .background(Color.Black)
            )
        }

        // Build 44: Persistent My Clips sequence pill (#1, #1(03))
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected) 16.dp else 4.dp, top = 3.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .border(0.5.dp, StudioCyan.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = clip.sequenceBadge(clipIndex),
                color = StudioCyan,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        if (showOriginalIndigoTint) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF5C6BC0).copy(alpha = 0.30f))
            )
        }

        if (showAudioModeLabels) {
            val isVolMuted = clip.isAudioExtracted || clip.isMuted || clip.volume <= 0.005f
            val volLabel = if (isVolMuted) "0%" else "${(clip.volume * 100f).roundToInt()}%"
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
                val badgeTint = if (clip.isAudioExtracted || clip.isMuted) Color(0xFFFFB4B4) else Color.White
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = if (isVolMuted) StudioIcons.SpeakerMute else StudioIcons.SpeakerOn,
                        contentDescription = "Volume",
                        tint = badgeTint,
                        modifier = Modifier.size(9.dp)
                    )
                    Text(
                        text = volLabel,
                        color = badgeTint,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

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
                    text = formatInShotTimecode(visibleSec),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // LEFT WHITE HANDLE: Shrink/Restore Video OR Shrink/Extend Photo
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
                                if (c.isPhoto) {
                                    // Drag left handle right -> shorter; drag left -> longer (up to 120s)
                                    val deltaMs = ((-dragAmount.x / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                    val newDur = (c.visibleDurationMs() + deltaMs).coerceIn(100L, 120_000L)
                                    latestOnResizePhoto(newDur)
                                } else {
                                    val spd = c.speed.coerceIn(0.1f, 4.0f)
                                    val durSec = ((c.durationMs / 1000f) / spd).coerceAtLeast(0.2f)
                                    val deltaRatio = dragAmount.x / (durSec * pxPerSec.coerceAtLeast(1f))
                                    val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.005f, 0.9f)
                                    val newStart = (c.trimStartRatio + deltaRatio)
                                        .coerceIn(c.sourceMinRatio, (c.trimEndRatio - minSpanRatio).coerceAtLeast(c.sourceMinRatio))
                                    val edgeMs = (newStart * c.durationMs).toLong()
                                    latestOnLiveTrim(newStart, c.trimEndRatio, edgeMs)
                                }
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
                        .background(Color(0xFF181818))
                )
            }

            // RIGHT WHITE HANDLE: Trim/Restore Video (capped at real duration) OR Extend/Shrink Photo (0.1s..120s)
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
                                if (c.isPhoto) {
                                    // Drag right handle right -> extend up to 120s; drag left -> shrink down to 0.1s
                                    val deltaMs = ((dragAmount.x / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                    val newDur = (c.visibleDurationMs() + deltaMs).coerceIn(100L, 120_000L)
                                    latestOnResizePhoto(newDur)
                                } else {
                                    val spd = c.speed.coerceIn(0.1f, 4.0f)
                                    val durSec = ((c.durationMs / 1000f) / spd).coerceAtLeast(0.2f)
                                    val deltaRatio = dragAmount.x / (durSec * pxPerSec.coerceAtLeast(1f))
                                    val minSpanRatio = (InShotTimelineConstants.MIN_CLIP_DURATION_SEC / durSec).coerceIn(0.005f, 0.9f)
                                    val newEnd = (c.trimEndRatio + deltaRatio)
                                        .coerceIn((c.trimStartRatio + minSpanRatio).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                                    val edgeMs = (newEnd * c.durationMs).toLong()
                                    latestOnLiveTrim(c.trimStartRatio, newEnd, edgeMs)
                                }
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
                        .background(Color(0xFF181818))
                )
            }

            // CapCut-style Keyframe Diamond Markers (◆) rendered directly on the selected video clip!
            if (keyframeGlobalMs.isNotEmpty()) {
                val clipDur = clip.visibleDurationMs().coerceAtLeast(1L)
                val clipEnd = clipStartGlobalMs + clipDur
                val localDiamonds = keyframeGlobalMs.filter { it in clipStartGlobalMs..clipEnd }
                if (localDiamonds.isNotEmpty()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cy = size.height - 9.dp.toPx()
                        val r = 4.8.dp.toPx()
                        localDiamonds.forEach { gMs ->
                            val frac = ((gMs - clipStartGlobalMs).toFloat() / clipDur.toFloat()).coerceIn(0f, 1f)
                            val x = (frac * size.width).coerceIn(r + 2f, (size.width - r - 2f).coerceAtLeast(r + 2f))
                            val path = Path().apply {
                                moveTo(x, cy - r)
                                lineTo(x + r, cy)
                                lineTo(x, cy + r)
                                lineTo(x - r, cy)
                                close()
                            }
                            drawPath(path, color = Color(0xFFFFD54F))
                        }
                    }
                }
            }
        }
    }
}

private val timelineThumbImgCache = java.util.Collections.synchronizedMap(
    java.util.WeakHashMap<Bitmap, androidx.compose.ui.graphics.ImageBitmap>()
)

private fun cachedTimelineImageBitmap(bmp: Bitmap): androidx.compose.ui.graphics.ImageBitmap {
    return timelineThumbImgCache[bmp] ?: bmp.asImageBitmap().also { timelineThumbImgCache[bmp] = it }
}

@Composable
private fun IsolatedTimelineTimecode(
    scrollState: ScrollState,
    getScrollTimeMs: (Int) -> Long,
    showCentiseconds: Boolean
) {
    val ms = getScrollTimeMs(scrollState.value)
    Text(
        text = formatInShotTimecode(ms / 1000f, showCentiseconds),
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 12.sp
    )
}

@Composable
private fun InShotTimeRuler(
    totalDurationSec: Float,
    pxPerSecDp: Float
) {
    val density = LocalDensity.current
    val textPaint = remember(density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(220, 165, 165, 178)
            textSize = with(density) { 9.sp.toPx() }
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }
    val dotPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(150, 150, 150, 165)
            style = android.graphics.Paint.Style.FILL
        }
    }
    val subTickPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(115, 145, 145, 162)
            strokeWidth = 1.5f
        }
    }
    val maxSec = ceil(totalDurationSec.toDouble()).toInt().coerceAtLeast(1)
    val labelStepSec = when {
        pxPerSecDp < 0.15f -> 1800
        pxPerSecDp < 0.45f -> 600
        pxPerSecDp < 1.2f -> 300
        pxPerSecDp < 3.0f -> 120
        pxPerSecDp < 7.0f -> 30
        pxPerSecDp < 18f -> 10
        pxPerSecDp < 32f -> 5
        pxPerSecDp < 110f -> 2
        else -> 1
    }
    val iterStepSec = if (pxPerSecDp < 22f) labelStepSec else 1
    val subDivisions = when {
        pxPerSecDp >= 240f -> 10 // 100ms precision ticks!
        pxPerSecDp >= 130f -> 2  // 500ms ticks
        else -> 1
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(16.dp)
    ) {
        val pxPerSec = pxPerSecDp * density.density
        val textY = size.height * 0.74f
        val dotY = size.height * 0.56f
        val dotR = 1.4.dp.toPx()
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            var sec = 0
            while (sec <= maxSec) {
                val x = sec * pxPerSec
                if (x > size.width + 64f) break
                if (sec % labelStepSec == 0) {
                    native.drawText(formatRulerLabel(sec), x, textY, textPaint)
                } else if (pxPerSecDp >= 22f) {
                    native.drawCircle(x, dotY, dotR, dotPaint)
                }
                if (subDivisions > 1 && sec < maxSec) {
                    for (sub in 1 until subDivisions) {
                        val sx = x + (pxPerSec * sub / subDivisions.toFloat())
                        if (sx > size.width + 32f) break
                        val tickH = if (sub == subDivisions / 2) 6.dp.toPx() else 3.5.dp.toPx()
                        native.drawLine(sx, size.height - tickH, sx, size.height - 1f, subTickPaint)
                    }
                }
                sec += iterStepSec
            }
        }
    }
}

private fun formatRulerLabel(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format("%02d:%02d", mins, secs)
}

@Composable
private fun IsolatedFrameAccurateTimecode(
    scrollState: ScrollState,
    getScrollTimeMs: (Int) -> Long
) {
    val ms = getScrollTimeMs(scrollState.value)
    val fps = VideoPlaybackController.activeClipFpsSnapshot
    Text(
        text = TimelineCoordinateEngine.formatMmSsFf(ms, fps),
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp
    )
}

private fun formatInShotTimecode(seconds: Float, showCentiseconds: Boolean = false): String {
    val safe = seconds.coerceAtLeast(0f)
    val mins = (safe / 60f).toInt()
    val remSec = safe - (mins * 60f)
    return if (showCentiseconds) {
        String.format("%d:%05.2f", mins, remSec)
    } else {
        String.format("%d:%04.1f", mins, remSec)
    }
}

@Composable
private fun AudioCurtainClipBox(
    clip: AudioClipItem,
    isSelected: Boolean,
    isDraggingMove: Boolean,
    isDragOverlapping: Boolean = false,
    dragTx: Float,
    dragTy: Float,
    pxPerSec: Float,
    scrollState: ScrollState,
    clipAbsStartPx: Float,
    viewportWidthPx: Float,
    onGestureStart: () -> Unit,
    onGestureEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Boolean,
    onLiveTrimRight: (Long) -> Boolean
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestOnStart by rememberUpdatedState(onGestureStart)
    val latestOnEnd by rememberUpdatedState(onGestureEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)

    val barColor = if (clip.kind == ClipKind.RECORD) {
        Color(InShotWaveformConstants.RECORD_CLIP_COLOR_HEX)
    } else {
        Color(InShotWaveformConstants.MUSIC_CLIP_COLOR_HEX)
    }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startMs / 1000f) * clipPxPerSecDp).dp
    val rawWidthDp = ((clip.effectiveDurationMs() / 1000f) * clipPxPerSecDp)
        .coerceAtLeast(24f).dp
    val visualInsetDp = (AudioTimelineConstants.SPLIT_VISUAL_GAP_DP / 2f).dp

    val cacheVersion by WaveformEnergyCache.cacheVersion.collectAsState()
    val energy10ms = remember(clip.sourcePathOrUri, cacheVersion) {
        WaveformEnergyCache.getMemory(clip.sourcePathOrUri)
    }
    val isAudioMuted = clip.isMuted || clip.volume <= 0.005f
    val volLabel = if (isAudioMuted) "0%" else "${(clip.volume * 100f).roundToInt()}%"

    val handleWidthDp = 14.dp
    // Live drag state is driven directly by parent gesture controller parameters (zero shadowing)

    val dragAlpha by animateFloatAsState(
        targetValue = when {
            isDraggingMove && isDragOverlapping -> 0.35f
            isDraggingMove -> 0.94f
            else -> 1.0f
        },
        animationSpec = tween(durationMillis = 120),
        label = "audioDragAlpha"
    )

    Box(
        modifier = Modifier
            .zIndex(if (isDraggingMove) 30f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDraggingMove) 1.03f else 1.0f
                scaleY = if (isDraggingMove) 1.03f else 1.0f
                alpha = dragAlpha
            }
            .width(rawWidthDp)
            .fillMaxHeight()
            .padding(horizontal = visualInsetDp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isDraggingMove && isDragOverlapping) StudioRose.copy(alpha = 0.72f) else barColor.copy(alpha = 0.96f))
            .border(
                width = when {
                    isDraggingMove && isDragOverlapping -> 2.dp
                    isSelected || isDraggingMove -> 2.dp
                    else -> 1.dp
                },
                color = when {
                    isDraggingMove && isDragOverlapping -> StudioRose
                    isSelected || isDraggingMove -> Color.White
                    else -> barColor.copy(alpha = 0.65f)
                },
                shape = RoundedCornerShape(6.dp)
            )
    ) {
        // Bucketed Scroll Virtualization: updates only every 180px with 260px overscan (zero scroll lag!)
        BucketedAudioWaveformView(
            scrollState = scrollState,
            clipAbsStartPx = clipAbsStartPx,
            viewportWidthPx = viewportWidthPx,
            energy10ms = energy10ms,
            sourceDurationMs = clip.durationMs,
            trimStartRatio = clip.trimStartRatio,
            trimEndRatio = clip.trimEndRatio,
            speed = clip.speed,
            pxPerSec = pxPerSec,
            isRecorded = clip.kind == ClipKind.RECORD,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = if (isAudioMuted) StudioIcons.SpeakerMute else StudioIcons.SpeakerOn,
                    contentDescription = "Volume",
                    tint = Color(0xFF1F1F28),
                    modifier = Modifier.size(9.dp)
                )
                Text(
                    text = volLabel,
                    color = Color(0xFF1F1F28),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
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


@Composable
private fun TextTimelineClipBox(
    clip: TextClipItem,
    allTextClips: List<TextClipItem>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit,
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestAll by rememberUpdatedState(allTextClips)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(clip.id) { mutableFloatStateOf(0f) }
    var isOverlapping by remember(clip.id) { mutableStateOf(false) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((clip.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(32f).dp
    val handleWidthDp = 12.dp

    val bgColor = when {
        isDragging && isOverlapping -> StudioRose.copy(alpha = 0.72f)
        isSelected -> Color(TextTimelineConstants.TEXT_CLIP_SELECTED_HEX)
        else -> Color(TextTimelineConstants.TEXT_CLIP_COLOR_HEX)
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDragging) 1.03f else 1.0f
                scaleY = if (isDragging) 1.03f else 1.0f
                alpha = if (isDragging && isOverlapping) 0.45f else 1.0f
            }
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isSelected || isDragging) 2.dp else 1.dp,
                color = when {
                    isDragging && isOverlapping -> StudioRose
                    isSelected || isDragging -> Color.White
                    else -> Color(0xFF5D7A55)
                },
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, isSelected) {
                detectTapGestures(
                    onTap = {
                        if (isSelected) latestOnEdit() else latestOnSelect()
                    }
                )
            }
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        latestOnSelect()
                        latestOnTrimStart()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val c = latestClip
                        val dMs = ((accumDx / pxPerSec) * 1000.0).toLong()
                        val targetStart = (c.startMs + dMs).coerceAtLeast(0L)
                        val laneDelta = (accumDy / trackRowHeightPx).roundToInt()
                        val targetLane = (c.laneIndex + laneDelta).coerceIn(0, TextTimelineConstants.MAX_TEXT_TRACKS - 1)
                        val overlaps = TextTimelineEngine.hasOverlap(
                            clips = latestAll,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = c.durationMs,
                            excludeId = c.id
                        )
                        if (!overlaps) {
                            latestOnCommitMove(targetStart, targetLane)
                        }
                        isDragging = false
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDragCancel = {
                        isDragging = false
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val c = latestClip
                        val provStart = (c.startMs + ((accumDx / pxPerSec) * 1000.0).toLong()).coerceAtLeast(0L)
                        val provLane = (c.laneIndex + (accumDy / trackRowHeightPx).roundToInt())
                            .coerceIn(0, TextTimelineConstants.MAX_TEXT_TRACKS - 1)
                        isOverlapping = TextTimelineEngine.hasOverlap(
                            clips = latestAll,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = c.durationMs,
                            excludeId = c.id
                        )
                    }
                )
            }
    ) {
        val padH = if (isSelected) handleWidthDp + 4.dp else 6.dp
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padH),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = clip.text.ifBlank { "Text" },
                color = Color(0xFF131A12),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            // Left trim handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimLeft(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(12.dp)
                        .background(Color(0xFF1F1F24), RoundedCornerShape(1.dp))
                )
            }

            // Right trim handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimRight(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(12.dp)
                        .background(Color(0xFF1F1F24), RoundedCornerShape(1.dp))
                )
            }
        }

        if (isSelected && clip.keyframeChannels.isNotEmpty()) {
            val kTimes = UniversalKeyframeEngine.allGlobalTimestampsMs(clip.keyframeChannels, clip.startMs)
            val dur = clip.durationMs.coerceAtLeast(1L)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height - 6.dp.toPx()
                val r = 4.dp.toPx()
                kTimes.forEach { gMs ->
                    val frac = ((gMs - clip.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    val x = (frac * size.width).coerceIn(r + 2f, (size.width - r - 2f).coerceAtLeast(r + 2f))
                    val path = Path().apply {
                        moveTo(x, cy - r); lineTo(x + r, cy); lineTo(x, cy + r); lineTo(x - r, cy); close()
                    }
                    drawPath(path, color = Color(0xFFFFD54F))
                }
            }
        }
    }
}


@Composable
private fun AdjustmentTimelineClipBox(
    layer: com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float = 96f,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    laneCount: Int = 1,
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestLayer by rememberUpdatedState(layer)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(layer.id) { mutableStateOf(false) }
    var isOverlapping by remember(layer.id) { mutableStateOf(false) }
    var dragTx by remember(layer.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(layer.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((layer.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((layer.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(38f).dp
    val handleWidthDp = 12.dp

    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFDC2626)
        isSelected -> Color(0xFF0D9488)
        else -> Color(0xFF115E59)
    }
    val displayTitle = buildString {
        append(layer.label.ifBlank { "Adjust" })
        when {
            !layer.lutPath.isNullOrBlank() && layer.lutName.isNotBlank() -> append(" · ${layer.lutName.take(10)}")
            layer.filterPresetId != "original" -> append(" · ${layer.filterPresetId.replaceFirstChar { it.uppercase() }}")
            layer.hslHue.any { kotlin.math.abs(it) > 0.01f } || layer.hslSat.any { kotlin.math.abs(it) > 0.01f } || layer.hslLum.any { kotlin.math.abs(it) > 0.01f } -> append(" · HSL")
            com.neurasamu.build.neura_dub.media.VideoAdjustEngine.isCurveListModified(layer.curveMaster) ||
                com.neurasamu.build.neura_dub.media.VideoAdjustEngine.isCurveListModified(layer.curveRed) ||
                com.neurasamu.build.neura_dub.media.VideoAdjustEngine.isCurveListModified(layer.curveGreen) ||
                com.neurasamu.build.neura_dub.media.VideoAdjustEngine.isCurveListModified(layer.curveBlue) -> append(" · Curves")
        }
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDragging) 1.03f else 1.0f
                scaleY = if (isDragging) 1.03f else 1.0f
            }
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isDragging || isSelected) 1.8.dp else 1.dp,
                color = when {
                    isDragging && isOverlapping -> Color(0xFFFCA5A5)
                    isSelected -> Color(0xFF5EEAD4)
                    else -> Color(0xFF2DD4BF).copy(alpha = 0.55f)
                },
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(layer.id, isSelected) {
                detectTapGestures(
                    onTap = {
                        if (isSelected) latestOnEdit() else latestOnSelect()
                    },
                    onDoubleTap = {
                        latestOnSelect()
                        latestOnEdit()
                    }
                )
            }
            .pointerInput(layer.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnSelect()
                        latestOnTrimStart()
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val deltaMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                        val targetMs = (latestLayer.startMs + deltaMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestLayer.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetMs,
                            durationMs = latestLayer.durationMs,
                            excludeId = latestLayer.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) {
                            latestOnCommitMove(targetMs, targetLane)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestLayer.startMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestLayer.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestLayer.durationMs,
                            excludeId = latestLayer.id
                        )
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected) handleWidthDp + 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = StudioIcons.Sliders,
                contentDescription = null,
                tint = Color(0xFFCCFBF1),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = displayTitle,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color(0xFF5EEAD4))
                    .pointerInput(layer.id, pxPerSec) {
                        var accumPx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                accumPx = 0f
                                latestOnTrimStart()
                            },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumPx += dragAmount
                                val dMs = ((accumPx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (kotlin.math.abs(dMs) >= 15L) {
                                    accumPx -= (dMs / 1000f) * pxPerSec
                                    latestOnTrimLeft(dMs)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF042F2E))
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color(0xFF5EEAD4))
                    .pointerInput(layer.id, pxPerSec) {
                        var accumPx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                accumPx = 0f
                                latestOnTrimStart()
                            },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                accumPx += dragAmount
                                val dMs = ((accumPx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (kotlin.math.abs(dMs) >= 15L) {
                                    accumPx -= (dMs / 1000f) * pxPerSec
                                    latestOnTrimRight(dMs)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF042F2E))
                )
            }
        }
    }
}

@Composable
private fun AnimationTimelineClipBox(
    clip: com.neurasamu.build.neura_dub.model.EffectsComboAnim,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float = 96f,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    laneCount: Int = 1,
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var isOverlapping by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(clip.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((clip.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(36f).dp
    val handleWidthDp = 12.dp

    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFDC2626)
        isSelected -> Color(0xFF3B82F6)
        else -> Color(0xFF2563EB)
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDragging) 1.03f else 1.0f
                scaleY = if (isDragging) 1.03f else 1.0f
            }
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isSelected || isDragging) 2.dp else 1.dp,
                color = when {
                    isDragging && isOverlapping -> Color(0xFFFCA5A5)
                    isSelected || isDragging -> Color.White
                    else -> Color(0xFF60A5FA)
                },
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, isSelected) {
                detectTapGestures(
                    onTap = { if (isSelected) latestOnEdit() else latestOnSelect() }
                )
            }
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        latestOnSelect()
                        latestOnTrimStart()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val dMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000.0).toLong()
                        val targetStart = (latestClip.startMs + dMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) {
                            latestOnCommitMove(targetStart, targetLane)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestClip.startMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000.0).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                    }
                )
            }
    ) {
        val padH = if (isSelected) handleWidthDp + 4.dp else 6.dp
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padH),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = clip.type.replace('_', ' '),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimLeft(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(12.dp)
                        .background(Color(0xFF1F1F24), RoundedCornerShape(1.dp))
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimRight(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(12.dp)
                        .background(Color(0xFF1F1F24), RoundedCornerShape(1.dp))
                )
            }
        }
    }
}


@Composable
private fun EffectTimelineClipBox(
    clip: com.neurasamu.build.neura_dub.model.EffectsVisualItem,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float = 96f,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    laneCount: Int = 1,
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var isOverlapping by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(clip.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((clip.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(36f).dp
    val handleWidthDp = 12.dp

    val isSubj = clip.scope == "subject"
    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFDC2626)
        isSubj && isSelected -> Color(0xFF0284C7)
        isSubj -> Color(0xFF0369A1)
        isSelected -> Color(0xFFA855F7)
        else -> Color(0xFF7E22CE)
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                scaleX = if (isDragging) 1.03f else 1.0f
                scaleY = if (isDragging) 1.03f else 1.0f
            }
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isSelected || isDragging) 2.dp else 1.dp,
                color = when {
                    isDragging && isOverlapping -> Color(0xFFFCA5A5)
                    isSelected || isDragging -> Color.White
                    isSubj -> Color(0xFF7DD3FC)
                    else -> Color(0xFFD8B4FE)
                },
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, isSelected) {
                detectTapGestures(
                    onTap = { if (isSelected) latestOnEdit() else latestOnSelect() }
                )
            }
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        latestOnSelect()
                        latestOnTrimStart()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val dMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000.0).toLong()
                        val targetStart = (latestClip.startMs + dMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) {
                            latestOnCommitMove(targetStart, targetLane)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestClip.startMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000.0).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                    }
                )
            }
    ) {
        val padH = if (isSelected) handleWidthDp + 4.dp else 6.dp
        val isCompound = clip.compoundLayers.isNotEmpty() || clip.compoundOverlays.isNotEmpty() || clip.compoundSubjectFx.isNotEmpty()
        val labelTxt = (if (isCompound) "✦ " else if (isSubj) "● " else "") +
            clip.displayName.ifBlank { clip.type.replace('_', ' ') }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padH),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = labelTxt,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimLeft(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.width(2.dp).height(12.dp).background(Color(0xFF1F1F24), RoundedCornerShape(1.dp)))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val deltaMs = ((dragAmount.x / pxPerSec) * 1000.0).toLong()
                                if (deltaMs != 0L) latestOnTrimRight(deltaMs)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.width(2.dp).height(12.dp).background(Color(0xFF1F1F24), RoundedCornerShape(1.dp)))
            }
        }
    }
}


@Composable
private fun PipTimelineClipBox(
    clip: com.neurasamu.build.neura_dub.model.PipClipItem,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float,
    laneCount: Int = 1,
    onSelect: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var isOverlapping by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(clip.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startTimeMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((clip.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(38f).dp
    val handleWidthDp = 12.dp
    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFB91C1C)
        isSelected -> Color(0xFF00B8A9)
        else -> Color(0xFF0F766E)
    }

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                alpha = if (isDragging) 0.92f else 1f
            }
            .width(widthDp)
            .height(TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isDragging && isOverlapping) 2.dp else if (isSelected) 1.6.dp else 1.dp,
                color = if (isDragging && isOverlapping) Color(0xFFFF5252) else if (isSelected) Color.White else Color(0xFF5EEAD4).copy(alpha = 0.6f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, pxPerSec) {
                detectTapGestures(onTap = { latestOnSelect() })
            }
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnSelect()
                        latestOnTrimStart()
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val deltaMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                        val targetStart = (latestClip.startTimeMs + deltaMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) {
                            latestOnCommitMove(targetStart, targetLane)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestClip.startTimeMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                    }
                )
            }
    ) {
        val thumbCtx = LocalContext.current
        var pipThumb by remember(clip.id, clip.uriString, clip.isPhoto) { mutableStateOf(PipStripThumbCache.get(clip.uriString)) }
        LaunchedEffect(clip.id, clip.uriString, clip.isPhoto) {
            if (pipThumb == null && clip.uriString.isNotBlank()) {
                val loaded = withContext(Dispatchers.IO) {
                    PipStripThumbCache.loadOrDecode(thumbCtx, clip.uriString, clip.isPhoto)
                }
                if (loaded != null) pipThumb = loaded
            }
        }
        val bmp = pipThumb
        if (bmp != null && !bmp.isRecycled) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isSelected) handleWidthDp else 1.dp)
            ) {
                val tileCount = ((widthDp.value / 32f).toInt()).coerceIn(1, 24)
                repeat(tileCount) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isSelected) Color(0x2200E5FF) else Color(0x38000000))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = if (isSelected) handleWidthDp + 4.dp else 5.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xAA0A0A0E))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = if (clip.isPhoto) "IMG" else "VID",
                    color = Color(0xFF5EEAD4),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        } else {
            Text(
                text = clip.label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 14.dp)
            )
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimLeft(dMs)
                            }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimRight(dMs)
                            }
                        )
                    }
            )
        }
        if (isSelected && clip.keyframeChannels.isNotEmpty()) {
            val kTimes = UniversalKeyframeEngine.allGlobalTimestampsMs(clip.keyframeChannels, clip.startTimeMs)
            val dur = clip.durationMs.coerceAtLeast(1L)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height - 6.dp.toPx()
                val r = 4.dp.toPx()
                kTimes.forEach { gMs ->
                    val frac = ((gMs - clip.startTimeMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    val x = (frac * size.width).coerceIn(r + 2f, (size.width - r - 2f).coerceAtLeast(r + 2f))
                    val path = Path().apply {
                        moveTo(x, cy - r); lineTo(x + r, cy); lineTo(x, cy + r); lineTo(x - r, cy); close()
                    }
                    drawPath(path, color = Color(0xFFFFD54F))
                }
            }
        }
    }
}


@Composable
private fun BucketedAudioWaveformView(
    scrollState: ScrollState,
    clipAbsStartPx: Float,
    viewportWidthPx: Float,
    energy10ms: FloatArray?,
    sourceDurationMs: Long,
    trimStartRatio: Float,
    trimEndRatio: Float,
    speed: Float,
    pxPerSec: Float,
    isRecorded: Boolean,
    modifier: Modifier = Modifier
) {
    val scrollBucketPx = remember(scrollState) {
        androidx.compose.runtime.derivedStateOf { (scrollState.value / 180) * 180f }
    }
    val basePx = scrollBucketPx.value
    val visStart = (basePx - clipAbsStartPx) - 260f
    val visEnd = (basePx + viewportWidthPx - clipAbsStartPx) + 440f
    InShotTimelineWaveformCanvas(
        energy10ms = energy10ms,
        sourceDurationMs = sourceDurationMs,
        trimStartRatio = trimStartRatio,
        trimEndRatio = trimEndRatio,
        speed = speed,
        pxPerSec = pxPerSec,
        isRecorded = isRecorded,
        visibleStartPxInClip = visStart,
        visibleEndPxInClip = visEnd,
        modifier = modifier
    )
}


private object PipStripThumbCache {
    private val cache = android.util.LruCache<String, android.graphics.Bitmap>(36)

    fun get(uriString: String): android.graphics.Bitmap? {
        val b = cache.get(uriString)
        return if (b != null && !b.isRecycled) b else null
    }

    fun loadOrDecode(context: android.content.Context, uriString: String, isPhoto: Boolean): android.graphics.Bitmap? {
        get(uriString)?.let { return it }
        val bmp = try {
            if (isPhoto) {
                val f = java.io.File(uriString)
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                val raw = if (f.exists() && f.isFile) {
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                } else {
                    val uri = android.net.Uri.parse(uriString)
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        android.graphics.BitmapFactory.decodeFile(uri.path, opts)
                    } else {
                        context.contentResolver.openInputStream(uri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it, null, opts)
                        }
                    }
                }
                raw?.let {
                    val tw = 96
                    val th = ((it.height.toFloat() / it.width.coerceAtLeast(1).toFloat()) * tw).toInt().coerceIn(48, 128)
                    val scaled = android.graphics.Bitmap.createScaledBitmap(it, tw, th, true)
                    if (scaled !== it) it.recycle()
                    scaled
                }
            } else {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    val f = java.io.File(uriString)
                    if (f.exists() && f.isFile) mmr.setDataSource(f.absolutePath)
                    else mmr.setDataSource(context, android.net.Uri.parse(uriString))
                    val frame = mmr.getFrameAtTime(0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    frame?.let {
                        val tw = 96
                        val th = ((it.height.toFloat() / it.width.coerceAtLeast(1).toFloat()) * tw).toInt().coerceIn(48, 128)
                        val scaled = android.graphics.Bitmap.createScaledBitmap(it, tw, th, true)
                        if (scaled !== it) it.recycle()
                        scaled
                    }
                } finally {
                    runCatching { mmr.release() }
                }
            }
        } catch (_: Exception) {
            null
        }
        if (bmp != null) cache.put(uriString, bmp)
        return bmp
    }
}

@Composable
private fun MaskTimelineClipBox(
    layer: com.neurasamu.build.neura_dub.model.EffectsMaskLayer,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float,
    laneCount: Int = 1,
    onSelect: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestLayer by rememberUpdatedState(layer)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(layer.id) { mutableStateOf(false) }
    var isOverlapping by remember(layer.id) { mutableStateOf(false) }
    var dragTx by remember(layer.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(layer.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((layer.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((layer.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(38f).dp
    val handleWidthDp = 12.dp
    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFB91C1C)
        isSelected -> Color(0xFF7C3AED)
        else -> Color(0xFF4C1D95)
    }
    val hasKf = layer.keyframeChannels.values.any { it.keyframes.isNotEmpty() }
    val title = "${if (hasKf) "◆ " else "◎ "}${layer.shape.replaceFirstChar { it.uppercase() }}"

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                alpha = if (isDragging) 0.92f else 1f
            }
            .width(widthDp)
            .height(TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isDragging && isOverlapping) 2.dp else if (isSelected) 1.6.dp else 1.dp,
                color = if (isDragging && isOverlapping) Color(0xFFFF5252) else if (isSelected) Color.White else Color(0xFFC4B5FD).copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(layer.id, pxPerSec) {
                detectTapGestures(onTap = { latestOnSelect() })
            }
            .pointerInput(layer.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnSelect()
                        latestOnTrimStart()
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val deltaMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                        val targetStart = (latestLayer.startMs + deltaMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestLayer.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = latestLayer.durationMs,
                            excludeId = latestLayer.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) {
                            latestOnCommitMove(targetStart, targetLane)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestLayer.startMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestLayer.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestLayer.durationMs,
                            excludeId = latestLayer.id
                        )
                    }
                )
            }
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = if (isSelected) handleWidthDp + 4.dp else 8.dp)
        )
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(layer.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimLeft(dMs)
                            }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(layer.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimRight(dMs)
                            }
                        )
                    }
            )
        }
    }
}


@Composable
private fun StickyTimelineClipBox(
    clip: com.neurasamu.build.neura_dub.model.StickyClipItem,
    allSpans: List<StripLaneCollisionEngine.Span>,
    isSelected: Boolean,
    pxPerSec: Float,
    trackRowHeightPx: Float,
    laneCount: Int = 1,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onTrimStart: () -> Unit,
    onTrimEnd: () -> Unit,
    onLiveTrimLeft: (Long) -> Unit,
    onLiveTrimRight: (Long) -> Unit,
    onDragActiveChanged: (Boolean) -> Unit = {},
    onCommitMove: (Long, Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestClip by rememberUpdatedState(clip)
    val latestAllSpans by rememberUpdatedState(allSpans)
    val latestLaneCount by rememberUpdatedState(laneCount)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestOnTrimLeft by rememberUpdatedState(onLiveTrimLeft)
    val latestOnTrimRight by rememberUpdatedState(onLiveTrimRight)
    val latestOnDragActive by rememberUpdatedState(onDragActiveChanged)
    val latestOnCommitMove by rememberUpdatedState(onCommitMove)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var isOverlapping by remember(clip.id) { mutableStateOf(false) }
    var dragTx by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragTy by remember(clip.id) { mutableFloatStateOf(0f) }

    val clipPxPerSecDp = (pxPerSec / LocalDensity.current.density.coerceAtLeast(1f)).coerceAtLeast(1f)
    val startDp = ((clip.startMs / 1000f) * clipPxPerSecDp).dp
    val widthDp = ((clip.durationMs / 1000f) * clipPxPerSecDp).coerceAtLeast(38f).dp
    val handleWidthDp = 12.dp
    val bgColor = when {
        isDragging && isOverlapping -> Color(0xFFB91C1C)
        isSelected -> Color(0xFFD97706)
        else -> Color(0xFF92400E)
    }
    val prefix = when (clip.kind) {
        "emoji" -> clip.emoji
        "gif" -> "GIF"
        "ai_art" -> "✦"
        "image" -> "IMG"
        else -> "✦"
    }
    val title = "$prefix ${clip.label}"

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 0f)
            .offset(x = startDp)
            .graphicsLayer {
                translationX = dragTx
                translationY = dragTy
                alpha = if (isDragging) 0.92f else 1f
            }
            .width(widthDp)
            .height(TextTimelineConstants.TEXT_TRACK_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(
                width = if (isDragging && isOverlapping) 2.dp else if (isSelected) 1.6.dp else 1.dp,
                color = if (isDragging && isOverlapping) Color(0xFFFF5252) else if (isSelected) Color.White else Color(0xFFFDE68A).copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, pxPerSec) {
                detectTapGestures(
                    onTap = { latestOnSelect() },
                    onDoubleTap = { latestOnEdit() }
                )
            }
            .pointerInput(clip.id, pxPerSec, trackRowHeightPx) {
                var accumDx = 0f
                var accumDy = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnSelect()
                        latestOnTrimStart()
                        accumDx = 0f
                        accumDy = 0f
                        dragTx = 0f
                        dragTy = 0f
                        isOverlapping = false
                        isDragging = true
                        latestOnDragActive(true)
                    },
                    onDragEnd = {
                        val deltaMs = ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                        val targetStart = (latestClip.startMs + deltaMs).coerceAtLeast(0L)
                        val targetLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        val collides = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = targetLane,
                            startMs = targetStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                        if (!collides) latestOnCommitMove(targetStart, targetLane)
                    },
                    onDragCancel = {
                        isDragging = false
                        isOverlapping = false
                        dragTx = 0f
                        dragTy = 0f
                        latestOnDragActive(false)
                        latestOnTrimEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumDx += dragAmount.x
                        accumDy += dragAmount.y
                        dragTx = accumDx
                        dragTy = accumDy
                        val provStart = (latestClip.startMs + ((accumDx / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()).coerceAtLeast(0L)
                        val provLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
                            originLane = latestClip.laneIndex,
                            accumDyPx = accumDy,
                            rowHeightPx = trackRowHeightPx,
                            laneCount = latestLaneCount
                        )
                        isOverlapping = StripLaneCollisionEngine.hasOverlap(
                            spans = latestAllSpans,
                            laneIndex = provLane,
                            startMs = provStart,
                            durationMs = latestClip.durationMs,
                            excludeId = latestClip.id
                        )
                    }
                )
            }
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = if (isSelected) handleWidthDp + 4.dp else 8.dp)
        )
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimLeft(dMs)
                            }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(handleWidthDp)
                    .fillMaxHeight()
                    .background(Color.White)
                    .pointerInput(clip.id, pxPerSec) {
                        detectHorizontalDragGestures(
                            onDragStart = { latestOnTrimStart() },
                            onDragEnd = { latestOnTrimEnd() },
                            onDragCancel = { latestOnTrimEnd() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val dMs = ((dragAmount / pxPerSec.coerceAtLeast(1f)) * 1000f).toLong()
                                if (dMs != 0L) latestOnTrimRight(dMs)
                            }
                        )
                    }
            )
        }
    }
}
