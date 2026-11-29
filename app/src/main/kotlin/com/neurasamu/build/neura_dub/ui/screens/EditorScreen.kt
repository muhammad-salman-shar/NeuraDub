package com.neurasamu.build.neura_dub.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VideoTool
import com.neurasamu.build.neura_dub.ui.components.CanvasToolPanel
import com.neurasamu.build.neura_dub.ui.components.InAppMediaPickerWindow
import com.neurasamu.build.neura_dub.ui.components.InShotCenterTimeline
import com.neurasamu.build.neura_dub.ui.components.StudioAudioTrackPlayer
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.components.StudioStackedAudioClipPlayer
import com.neurasamu.build.neura_dub.ui.components.StudioVideoSurfacePlayer
import com.neurasamu.build.neura_dub.ui.components.VideoPlaybackController
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    project: StudioProject,
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    selectedVideoClipId: String?,
    isVideoClipSelected: Boolean,
    selectedAudioClipId: String?,
    activeClipIndex: Int,
    isPlayerReady: Boolean,
    countdownSeconds: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    currentTimeMsState: StateFlow<Long>,
    playbackController: VideoPlaybackController,
    seekTrigger: Int,
    isPlaying: Boolean,
    isFullscreenPreview: Boolean,
    isRecordingDub: Boolean,
    liveMicAmplitude: Float,
    showExitDialog: Boolean,
    showExportSheet: Boolean,
    exportSettings: ExportSettings,
    statusBanner: String?,
    onTopLeftBackClick: () -> Unit,
    onDockBackClick: () -> Unit,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onTapVideoClip: (String) -> Unit,
    onDeselectAllClips: () -> Unit,
    onCommitTrimSnapshot: () -> Unit,
    onLiveTrimVideoClip: (String, Float, Float, Long) -> Unit,
    onToggleMuteActiveVideoClip: () -> Unit,
    onSetAllVideoClipsVolume: (Float, Boolean) -> Unit,
    onAppendVideoClip: (Uri, String?, Long?) -> Unit,
    onAddAudioFile: (Uri, String?, Long?) -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onSelectDubTake: (String, Int) -> Unit,
    onSetMicLatencyOffsetMs: (Int) -> Unit,
    onMoveAudioClip: (String, Float) -> Unit,
    onSplitSelectedAudioClip: () -> Unit,
    onDeleteSelectedAudioClip: () -> Unit,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectCanvasPreset: (String, String) -> Unit,
    onUpdateCanvasTransform: (Float, Float, Float) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onUpdateSelectedVideoClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onToggleSelectedClipEnhanceEngine: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPausePlayback: () -> Unit,
    onUserScrubTimeMs: (Long) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onMediaDurationResolved: (Long) -> Unit,
    onMediaPlaybackCompleted: () -> Unit,
    onMediaPlayerError: (String) -> Unit,
    onStartDubRecordingCountdown: () -> Unit,
    onStartDubRecordingImmediate: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit,
    onOpenExport: () -> Unit,
    onCloseExport: () -> Unit,
    onSetExportFormat: (ExportFormat) -> Unit,
    onSetResolution: (Int) -> Unit,
    onSetFps: (Int) -> Unit,
    onStartExport: () -> Unit,
    onDismissExitDialog: () -> Unit,
    onSaveDraftAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onAutoSaveBackground: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var editorMediaPickerMode by remember { mutableStateOf<ProjectMode?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                onAutoSaveBackground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler {
        if (editorMediaPickerMode != null) {
            editorMediaPickerMode = null
        } else {
            onDockBackClick()
        }
    }

    val activeEditorPicker = editorMediaPickerMode
    if (activeEditorPicker != null) {
        val isVideo = activeEditorPicker == ProjectMode.VIDEO
        InAppMediaPickerWindow(
            isVideoMode = isVideo,
            title = if (isVideo) "Join Another Video" else "Add Audio to Timeline",
            showRecordVoiceButton = !isVideo,
            onDismiss = { editorMediaPickerMode = null },
            onMediaSelected = { item ->
                editorMediaPickerMode = null
                if (isVideo) {
                    onAppendVideoClip(item.uri, item.title, item.durationMs)
                } else {
                    onAddAudioFile(item.uri, item.title, item.durationMs)
                }
            },
            onRecordVoiceClick = {
                editorMediaPickerMode = null
                onSelectAudioTool(AudioTool.RECORD_DUB)
            }
        )
        return
    }

    val totalProjectDurMs = project.effectiveTotalDurationMs()
    val effectiveClips = project.effectiveVideoClips()
    val activeVideoClip = effectiveClips.find { it.id == selectedVideoClipId } ?: effectiveClips.firstOrNull()

    // Lazy background thumbnail extraction (paused while video is playing so playback stays 60fps)
    var filmstripThumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    val uniqueSourceKey = effectiveClips.mapNotNull { it.uriString }.distinct().joinToString("|")
    LaunchedEffect(uniqueSourceKey, isPlaying) {
        if (!isPlaying && uniqueSourceKey.isNotBlank() && filmstripThumbs.isEmpty()) {
            filmstripThumbs = withContext(Dispatchers.IO) {
                MediaMetadataHelper.extractFilmstripThumbnails(context, effectiveClips, totalFrames = 14)
            }
        }
    }

    if (project.mode == ProjectMode.AUDIO_ONLY && !project.mediaUri.isNullOrBlank()) {
        StudioAudioTrackPlayer(
            mediaUri = project.mediaUri,
            baseVolume = activeVideoClip?.volume ?: 1f,
            isBaseMuted = activeVideoClip?.isMuted ?: false,
            editState = project.editState,
            isPlaying = isPlaying,
            seekTrigger = seekTrigger,
            getCurrentGlobalTimeMs = { currentTimeMsState.value },
            onDurationResolved = onMediaDurationResolved,
            onFrameTimeUpdate = onFrameTimeUpdate,
            onPlaybackCompleted = onMediaPlaybackCompleted,
            onPlayerError = onMediaPlayerError
        )
    }

    project.editState.audioClips.forEach { audioClip ->
        androidx.compose.runtime.key(audioClip.id, audioClip.sourcePathOrUri) {
            StudioStackedAudioClipPlayer(
                clip = audioClip,
                baseEditState = project.editState,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                seekTrigger = seekTrigger,
                getCurrentGlobalTimeMs = { currentTimeMsState.value }
            )
        }
    }

    val isAudioSection = (dockLevel == DockLevel.AUDIO_TOOLS) ||
        (dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool != null)
    val selectedAudioClip = project.editState.audioClips.find { it.id == selectedAudioClipId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1E1E1E))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (!isFullscreenPreview) {
            EditorTopBar(
                project = project,
                selectedAudioClip = selectedAudioClip,
                onBackClick = onTopLeftBackClick,
                onExportClick = onOpenExport
            )
        }

        if (statusBanner != null && !isFullscreenPreview) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioGreen.copy(alpha = 0.16f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioGreen
                )
            }
        }

        // CENTER 60FPS VIDEO STAGE PREVIEW + 3-2-1 COUNTDOWN OVERLAY
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDeselectAllClips() })
                }
                .padding(horizontal = if (isFullscreenPreview) 0.dp else 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioStagePreview(
                project = project,
                activeClipIndex = activeClipIndex,
                totalProjectDurMs = totalProjectDurMs,
                currentTimeMsState = currentTimeMsState,
                playbackController = playbackController,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                countdownSeconds = countdownSeconds,
                isVideoClipSelected = isVideoClipSelected,
                isCanvasToolActive = (dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CANVAS),
                liveMicAmplitude = liveMicAmplitude,
                onPlayerReadyChanged = onPlayerReadyChanged,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onUpdateCanvasTransform,
                onAdvanceToClipIndex = onAdvanceToClipIndex,
                onFrameTimeUpdate = onFrameTimeUpdate,
                onPlaybackCompleted = onMediaPlaybackCompleted,
                onPlayerError = onMediaPlayerError
            )
        }

        // INSHOT TRANSPORT ROW
        InShotTransportBar(
            dockLevel = dockLevel,
            project = project,
            selectedAudioClip = selectedAudioClip,
            isVideoClipSelected = isVideoClipSelected,
            isFullscreenPreview = isFullscreenPreview,
            isPlayerReady = isPlayerReady,
            canUndo = canUndo,
            canRedo = canRedo,
            isPlaying = isPlaying,
            onDockBack = onDockBackClick,
            onUndo = onUndo,
            onRedo = onRedo,
            onTogglePlay = onTogglePlay,
            onToggleFullscreen = onToggleFullscreen,
            onKeyframeClick = { onSelectVideoTool(VideoTool.CANVAS) }
        )

        if (!isFullscreenPreview) {
            // DUBBING-ONLY TOOLBAR (Canvas, Filter, PIP, Speed, Split, Delete | Record, + Audio, Mixer, Enhance, Split, Delete)
            StudioToolsRibbon(
                dockLevel = dockLevel,
                activeVideoTool = activeVideoTool,
                activeAudioTool = activeAudioTool,
                activeVideoClip = activeVideoClip,
                selectedAudioClip = selectedAudioClip,
                isVideoClipSelected = isVideoClipSelected,
                project = project,
                isRecordingDub = isRecordingDub,
                countdownSeconds = countdownSeconds,
                onOpenVideoEdit = onOpenVideoEdit,
                onOpenAudioEdit = onOpenAudioEdit,
                onSelectVideoTool = onSelectVideoTool,
                onSelectAudioTool = onSelectAudioTool,
                onDockBackClick = onDockBackClick,
                onOpenInAppAudioBrowser = { editorMediaPickerMode = ProjectMode.AUDIO_ONLY },
                onToggleSelectedClipEnhance = onToggleSelectedClipEnhanceEngine,
                onSelectDubTake = onSelectDubTake,
                onSetMicLatencyOffsetMs = onSetMicLatencyOffsetMs,
                onSetAllVideoClipsVolume = onSetAllVideoClipsVolume,
                onUpdateEdit = onUpdateEdit,
                onSelectCanvasPreset = onSelectCanvasPreset,
                onSetCanvasZoom = onSetCanvasZoom,
                onResetCanvasFraming = onResetCanvasFraming,
                onUpdateSelectedVideoClip = onUpdateSelectedVideoClip,
                onUpdateSelectedAudioClip = onUpdateSelectedAudioClip,
                onStartDubRecordingCountdown = onStartDubRecordingCountdown,
                onStartDubRecordingImmediate = onStartDubRecordingImmediate,
                onStopDubRecording = onStopDubRecording,
                onMicPermissionDenied = onMicPermissionDenied
            )

            // INSHOT NON-DESTRUCTIVE CURTAIN / REVEAL CENTER-PLAYHEAD TIMELINE
            InShotCenterTimeline(
                project = project,
                totalDurationMs = totalProjectDurMs,
                currentTimeMsState = currentTimeMsState,
                isPlaying = isPlaying,
                filmstripThumbs = filmstripThumbs,
                showAudioLanes = isAudioSection,
                selectedVideoClipId = activeVideoClip?.id,
                isVideoClipSelected = isVideoClipSelected,
                selectedAudioClipId = selectedAudioClipId,
                onUserScrubTimeMs = onUserScrubTimeMs,
                onPausePlayback = onPausePlayback,
                onAppendVideoClick = { editorMediaPickerMode = ProjectMode.VIDEO },
                onToggleMuteActiveVideoClip = onToggleMuteActiveVideoClip,
                onTapVideoClip = onTapVideoClip,
                onDeselectAllClips = onDeselectAllClips,
                onLiveTrimVideoClip = onLiveTrimVideoClip,
                onCommitTrimSnapshot = onCommitTrimSnapshot,
                onSelectAudioClip = onSelectAudioClip,
                onMoveAudioClip = onMoveAudioClip
            )
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = onDismissExitDialog,
            containerColor = StudioSurfaceElevated,
            title = {
                Text(
                    text = "Leave Studio?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "Save your progress to Drafts so you can resume dubbing anytime, or discard this project.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = onSaveDraftAndExit,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                ) {
                    Text("Save Draft", color = StudioBg, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onDiscardAndExit) {
                        Text("Discard", color = StudioRose, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = onDismissExitDialog) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            }
        )
    }

    if (showExportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseExport,
            sheetState = sheetState,
            containerColor = StudioSurfaceElevated,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(StudioBorder)
                )
            }
        ) {
            ExportBottomSheetContent(
                project = project,
                settings = exportSettings,
                onSelectFormat = onSetExportFormat,
                onSelectResolution = onSetResolution,
                onSelectFps = onSetFps,
                onStartExport = onStartExport
            )
        }
    }
}

@Composable
private fun EditorTopBar(
    project: StudioProject,
    selectedAudioClip: AudioClipItem?,
    onBackClick: () -> Unit,
    onExportClick: () -> Unit
) {
    val activeEnhance = selectedAudioClip?.enhanceEngineEnabled ?: project.editState.enhanceEngineEnabled
    val clipCount = project.effectiveVideoClips().size

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .clickable(onClick = onBackClick),
                shape = RoundedCornerShape(11.dp),
                color = StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = StudioIcons.BackArrow,
                        contentDescription = "Exit or Save Draft",
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (activeEnhance) StudioAmber else StudioGreen)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "$clipCount Clip(s) • ${if (activeEnhance) "Enhance DSP: ON" else "Normal Audio"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Button(
            onClick = onExportClick,
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = StudioIcons.ExportUpload,
                contentDescription = "Export Video",
                tint = StudioBg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Export",
                style = MaterialTheme.typography.labelMedium,
                color = StudioBg,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun StudioStagePreview(
    project: StudioProject,
    activeClipIndex: Int,
    totalProjectDurMs: Long,
    currentTimeMsState: StateFlow<Long>,
    playbackController: VideoPlaybackController,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    countdownSeconds: Int,
    isVideoClipSelected: Boolean,
    isCanvasToolActive: Boolean,
    liveMicAmplitude: Float,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onCanvasGestureTransform: (Float, Float, Float) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit
) {
    val state = project.editState
    val isAudioOnly = project.mode == ProjectMode.AUDIO_ONLY
    val clips = project.effectiveVideoClips()
    val hasRealVideo = !isAudioOnly && clips.any { !it.uriString.isNullOrBlank() }

    val resolvedRatioFloat = project.resolvedCanvasAspectRatio()
    val stageModifier = if (isAudioOnly) {
        Modifier
            .fillMaxWidth()
            .height(190.dp)
    } else {
        Modifier
            .aspectRatio(resolvedRatioFloat, matchHeightConstraintsFirst = resolvedRatioFloat < 1f)
    }

    Box(
        modifier = stageModifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .border(
                width = 1.dp,
                color = if (isRecordingDub) StudioRose else Color(0xFF2D2D2D),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        if (hasRealVideo) {
            StudioVideoSurfacePlayer(
                clips = clips,
                activeClipIndex = activeClipIndex,
                totalProjectDurationMs = totalProjectDurMs,
                canvasAspectRatio = resolvedRatioFloat,
                editState = state,
                isPlaying = isPlaying,
                playbackController = playbackController,
                getCurrentGlobalTimeMs = { currentTimeMsState.value },
                onPlayerReadyChanged = onPlayerReadyChanged,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onCanvasGestureTransform,
                onAdvanceToClipIndex = onAdvanceToClipIndex,
                onFrameTimeUpdate = onFrameTimeUpdate,
                onPlaybackCompleted = onPlaybackCompleted,
                onPlayerError = onPlayerError,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (state.pipEnabled && !isAudioOnly) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(width = 64.dp, height = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioAmber.copy(alpha = 0.25f))
                    .border(1.dp, StudioAmber, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PIP LAYER",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioAmber,
                    fontSize = 9.sp
                )
            }
        }

        if (!hasRealVideo) {
            val currentMs by currentTimeMsState.collectAsState()
            val ratio = (currentMs.toFloat() / totalProjectDurMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiveStudioWaveform(
                    playheadRatio = ratio,
                    isRecording = isRecordingDub,
                    liveMicAmplitude = liveMicAmplitude,
                    bassBoost = if (state.enhanceEngineEnabled) state.eqBass else 0f,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(54.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isRecordingDub) "REC • LIVE VOICE DUBBING" else project.mediaLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRecordingDub) StudioRose else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (isRecordingDub) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioRose.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "REC • LIVE DUBBING (${(liveMicAmplitude * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 3-2-1 Countdown Overlay before Dub Recording starts
        if (countdownSeconds > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = countdownSeconds.toString(),
                        color = StudioAmber,
                        fontSize = 54.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Get ready to dub...",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (isVideoClipSelected && !isAudioOnly && countdownSeconds == 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Add keyframes for clips",
                    color = Color(0xFFFFD54F),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else if (isCanvasToolActive && !isAudioOnly && countdownSeconds == 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Pinch to zoom in • Drag to move frame",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun LiveStudioWaveform(
    playheadRatio: Float,
    isRecording: Boolean,
    liveMicAmplitude: Float,
    bassBoost: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val barCount = 40
        val gap = size.width / barCount
        val centerY = size.height / 2f
        val gainScale = (1f + (bassBoost / 24f)).coerceIn(0.6f, 1.5f)
        val micBoost = if (isRecording) (0.35f + liveMicAmplitude * 1.4f) else 1f

        for (i in 0 until barCount) {
            val norm = i.toFloat() / barCount
            val wave = abs(sin((norm * 14f) + (playheadRatio * 18f)))
            val barHeight = (size.height * 0.14f + size.height * 0.66f * wave * gainScale * micBoost)
                .coerceAtMost(size.height * 0.94f)
            val x = i * gap + gap * 0.5f
            val isPassed = norm <= playheadRatio
            val color = when {
                isRecording -> StudioRose
                isPassed -> StudioCyan
                else -> StudioBorder
            }
            drawLine(
                color = color,
                start = Offset(x, centerY - barHeight / 2f),
                end = Offset(x, centerY + barHeight / 2f),
                strokeWidth = (gap * 0.52f).coerceAtLeast(3f),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun InShotTransportBar(
    dockLevel: DockLevel,
    project: StudioProject,
    selectedAudioClip: AudioClipItem?,
    isVideoClipSelected: Boolean,
    isFullscreenPreview: Boolean,
    isPlayerReady: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    isPlaying: Boolean,
    onDockBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onKeyframeClick: () -> Unit
) {
    val showBack = when {
        isFullscreenPreview -> true
        selectedAudioClip != null || isVideoClipSelected -> true
        dockLevel == DockLevel.ROOT -> false
        dockLevel == DockLevel.AUDIO_TOOLS -> project.mode == ProjectMode.VIDEO
        else -> true
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E1E1E))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showBack) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2B2B2B))
                        .clickable(onClick = onDockBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.ChevronLeft,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canUndo, onClick = onUndo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) Color.White else Color(0xFF5A5A5A),
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canRedo, onClick = onRedo),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) Color.White else Color(0xFF5A5A5A),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Center: Play / Pause (Shows warm-up spinner until hardware decoder readyState is ready)
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isPlayerReady) Color.White else Color(0xFF5A5A5A))
                .clickable(enabled = isPlayerReady, onClick = onTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            if (!isPlayerReady) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) StudioIcons.Pause else StudioIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color(0xFF141414),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Right: Vector Keyframe Diamond + Fullscreen Toggle (Zero Emojis)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B2B2B))
                    .clickable(onClick = onKeyframeClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.KeyframeDiamond,
                    contentDescription = "Keyframes",
                    tint = if (isVideoClipSelected) Color(0xFFFFD54F) else Color(0xFFAAAAAA),
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B2B2B))
                    .clickable(onClick = onToggleFullscreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CropFrame,
                    contentDescription = "Fullscreen Preview",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioToolsRibbon(
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    activeVideoClip: VideoClipItem?,
    selectedAudioClip: AudioClipItem?,
    isVideoClipSelected: Boolean,
    project: StudioProject,
    isRecordingDub: Boolean,
    countdownSeconds: Int,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onDockBackClick: () -> Unit,
    onOpenInAppAudioBrowser: () -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onSelectDubTake: (String, Int) -> Unit,
    onSetMicLatencyOffsetMs: (Int) -> Unit,
    onSetAllVideoClipsVolume: (Float, Boolean) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectCanvasPreset: (String, String) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onUpdateSelectedVideoClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onStartDubRecordingCountdown: () -> Unit,
    onStartDubRecordingImmediate: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFF1E1E1E)
    ) {
        when (dockLevel) {
            DockLevel.ROOT -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RootDockButton(
                        modifier = Modifier.weight(1f),
                        title = "Video Edit",
                        subtitle = "Canvas, Filter, PIP, Speed, Split & Delete",
                        icon = StudioIcons.VideoFilm,
                        accent = StudioCyan,
                        onClick = onOpenVideoEdit
                    )
                    RootDockButton(
                        modifier = Modifier.weight(1f),
                        title = "Audio Edit",
                        subtitle = "Record Dub, Mixer, Split & Delete",
                        icon = StudioIcons.MicStudio,
                        accent = StudioAmber,
                        onClick = onOpenAudioEdit
                    )
                }
            }

            DockLevel.VIDEO_TOOLS -> {
                val canDelete = isVideoClipSelected && project.effectiveVideoClips().size > 1
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VideoTool.entries) { tool ->
                        val enabled = if (tool == VideoTool.DELETE) canDelete else true
                        val tint = when {
                            tool == VideoTool.DELETE -> if (canDelete) StudioRose else Color(0xFF555555)
                            tool == VideoTool.SPLIT -> StudioCyan
                            else -> Color.White
                        }
                        ToolOptionTile(
                            title = tool.title,
                            icon = videoToolIcon(tool),
                            accent = tint,
                            enabled = enabled,
                            onClick = { onSelectVideoTool(tool) }
                        )
                    }
                }
            }

            DockLevel.AUDIO_TOOLS -> {
                val hasSelectedAudio = selectedAudioClip != null
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(AudioTool.entries) { tool ->
                        val enabled = when (tool) {
                            AudioTool.SPLIT, AudioTool.DELETE -> hasSelectedAudio
                            else -> true
                        }
                        val tint = when (tool) {
                            AudioTool.RECORD_DUB -> StudioAmber
                            AudioTool.ADD_AUDIO -> StudioCyan
                            AudioTool.DELETE -> if (hasSelectedAudio) StudioRose else Color(0xFF555555)
                            AudioTool.SPLIT -> if (hasSelectedAudio) StudioCyan else Color(0xFF555555)
                            else -> Color.White
                        }
                        ToolOptionTile(
                            title = tool.title,
                            icon = audioToolIcon(tool),
                            accent = tint,
                            enabled = enabled,
                            onClick = {
                                if (tool == AudioTool.ADD_AUDIO) {
                                    onOpenInAppAudioBrowser()
                                } else {
                                    onSelectAudioTool(tool)
                                }
                            }
                        )
                    }
                }
            }

            DockLevel.TOOL_DETAIL -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    if (activeVideoTool != null) {
                        VideoToolDetailPanel(
                            tool = activeVideoTool,
                            state = project.editState,
                            activeVideoClip = activeVideoClip,
                            onSelectCanvasPreset = onSelectCanvasPreset,
                            onSetCanvasZoom = onSetCanvasZoom,
                            onResetCanvasFraming = onResetCanvasFraming,
                            onCloseToolDetail = onDockBackClick,
                            onUpdateEdit = onUpdateEdit
                        )
                    } else if (activeAudioTool != null) {
                        AudioToolDetailPanel(
                            tool = activeAudioTool,
                            state = project.editState,
                            selectedClip = selectedAudioClip,
                            baseVideoClip = activeVideoClip,
                            isRecordingDub = isRecordingDub,
                            countdownSeconds = countdownSeconds,
                            onUpdateEdit = onUpdateEdit,
                            onUpdateSelectedClip = onUpdateSelectedAudioClip,
                            onSetAllVideoClipsVolume = onSetAllVideoClipsVolume,
                            onToggleSelectedClipEnhance = onToggleSelectedClipEnhance,
                            onSelectDubTake = onSelectDubTake,
                            onSetMicLatencyOffsetMs = onSetMicLatencyOffsetMs,
                            onStartDubRecordingCountdown = onStartDubRecordingCountdown,
                            onStartDubRecordingImmediate = onStartDubRecordingImmediate,
                            onStopDubRecording = onStopDubRecording,
                            onMicPermissionDenied = onMicPermissionDenied
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RootDockButton(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF282828))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolOptionTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF282828))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (enabled) accent else Color(0xFF555555),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) Color(0xFFB5B5B5) else Color(0xFF555555),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun VideoToolDetailPanel(
    tool: VideoTool,
    state: EditSnapshot,
    activeVideoClip: VideoClipItem?,
    onSelectCanvasPreset: (String, String) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onCloseToolDetail: () -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (tool) {
            VideoTool.CANVAS -> {
                val nativeText = if (activeVideoClip != null && activeVideoClip.height > 0) {
                    "${activeVideoClip.width}x${activeVideoClip.height}"
                } else {
                    "Auto"
                }
                CanvasToolPanel(
                    state = state,
                    nativeRatioText = nativeText,
                    onSelectPreset = onSelectCanvasPreset,
                    onSetZoom = onSetCanvasZoom,
                    onResetFraming = onResetCanvasFraming,
                    onConfirmDone = onCloseToolDetail
                )
            }

            VideoTool.FILTER -> {
                StudioSliderRow(
                    label = "Brightness (${(state.brightness * 100).roundToInt()})",
                    value = state.brightness,
                    range = -0.5f..0.5f,
                    accent = StudioCyan,
                    onValueChange = { v -> onUpdateEdit { it.copy(brightness = v) } }
                )
                StudioSliderRow(
                    label = "Contrast (${(state.contrast * 100).roundToInt()}%) • Saturation (${(state.saturation * 100).roundToInt()}%)",
                    value = state.contrast,
                    range = 0.5f..1.8f,
                    accent = StudioCyan,
                    onValueChange = { v -> onUpdateEdit { it.copy(contrast = v, saturation = v) } }
                )
            }

            VideoTool.PIP -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Picture-in-Picture / Channel Watermark Layer",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Button(
                        onClick = { onUpdateEdit { it.copy(pipEnabled = !it.pipEnabled) } },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.pipEnabled) StudioCyan else StudioSurfaceHighest
                        )
                    ) {
                        Text(
                            text = if (state.pipEnabled) "Active" else "Enable PIP",
                            color = if (state.pipEnabled) StudioBg else TextPrimary
                        )
                    }
                }
            }

            VideoTool.SPEED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                        ChoiceChipPill(
                            label = "${spd}x",
                            selected = state.playbackSpeed == spd,
                            accent = StudioCyan,
                            onClick = { onUpdateEdit { it.copy(playbackSpeed = spd) } }
                        )
                    }
                }
            }

            else -> {}
        }
    }
}

@Composable
private fun AudioToolDetailPanel(
    tool: AudioTool,
    state: EditSnapshot,
    selectedClip: AudioClipItem?,
    baseVideoClip: VideoClipItem?,
    isRecordingDub: Boolean,
    countdownSeconds: Int,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onUpdateSelectedClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onSetAllVideoClipsVolume: (Float, Boolean) -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onSelectDubTake: (String, Int) -> Unit,
    onSetMicLatencyOffsetMs: (Int) -> Unit,
    onStartDubRecordingCountdown: () -> Unit,
    onStartDubRecordingImmediate: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit
) {
    val context = LocalContext.current
    var pendingCountdownStart by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingCountdownStart) {
                pendingCountdownStart = false
                onStartDubRecordingCountdown()
            }
        } else {
            pendingCountdownStart = false
            onMicPermissionDenied()
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (tool) {
            AudioTool.RECORD_DUB, AudioTool.ADD_AUDIO -> {
                // Headphones acoustic isolation hint (Zero Emojis — Vector Headphones Icon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioCyan.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = StudioIcons.Headphones,
                        contentDescription = "Headphones Hint",
                        tint = StudioCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Use wired or Bluetooth headphones so video audio does not leak into mic",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan,
                        fontSize = 10.sp
                    )
                }

                // Multi-Take Chooser if multiple takes were recorded at this spot
                if (selectedClip != null && selectedClip.takes.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Takes:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        selectedClip.takes.forEachIndexed { idx, take ->
                            ChoiceChipPill(
                                label = take.label,
                                selected = selectedClip.activeTakeIndex == idx,
                                accent = StudioAmber,
                                onClick = { onSelectDubTake(selectedClip.id, idx) }
                            )
                        }
                    }
                }

                // Record Controls: 3-2-1 Countdown Record | Hold to Dub
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (isRecordingDub) {
                                onStopDubRecording()
                            } else if (hasMicPermission()) {
                                onStartDubRecordingCountdown()
                            } else {
                                pendingCountdownStart = true
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecordingDub) StudioRose else StudioSurfaceHighest
                        )
                    ) {
                        Icon(
                            imageVector = StudioIcons.MicStudio,
                            contentDescription = "Record with Countdown",
                            tint = if (isRecordingDub) Color.White else StudioAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isRecordingDub -> "Stop Rec"
                                countdownSeconds > 0 -> "Starting ($countdownSeconds)..."
                                else -> "3-2-1 Record"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRecordingDub) Color.White else TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isRecordingDub) StudioRose else StudioAmber)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        if (!hasMicPermission()) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@detectTapGestures
                                        }
                                        onStartDubRecordingImmediate()
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            onStopDubRecording()
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = StudioIcons.Waveform,
                                contentDescription = "Hold to Dub",
                                tint = if (isRecordingDub) Color.White else StudioBg,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRecordingDub) "Release to Save" else "Hold to Dub",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRecordingDub) Color.White else StudioBg,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Bluetooth Sync Latency Compensation Slider (-300ms to +300ms)
                StudioSliderRow(
                    label = "Mic / Bluetooth Sync Offset (${state.micLatencyOffsetMs} ms)",
                    value = state.micLatencyOffsetMs.toFloat(),
                    range = -300f..300f,
                    accent = StudioCyan,
                    onValueChange = { v -> onSetMicLatencyOffsetMs(v.roundToInt()) }
                )
            }

            AudioTool.MIXER -> {
                val origVol = baseVideoClip?.volume ?: 1f
                val origMuted = baseVideoClip?.isMuted ?: false
                val targetDub = selectedClip ?: state.audioClips.lastOrNull()
                val dubVol = targetDub?.volume ?: 1f
                val dubMuted = targetDub?.isMuted ?: false

                // 1. Original Video Audio Volume + 1-Tap Mute Original
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Original Audio: ${if (origMuted) "MUTED" else "${(origVol * 100).roundToInt()}%"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (origMuted) StudioRose else TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            val nextMute = !origMuted
                            onSetAllVideoClipsVolume(if (!nextMute && origVol <= 0.01f) 1.0f else origVol, nextMute)
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (origMuted) StudioRose else StudioSurfaceHighest
                        )
                    ) {
                        Icon(
                            imageVector = if (origMuted) StudioIcons.VolumeOff else StudioIcons.VolumeOn,
                            contentDescription = "Mute Original",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (origMuted) "Unmute Original" else "Mute Original",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
                Slider(
                    value = if (origMuted) 0f else origVol.coerceIn(0f, 2f),
                    onValueChange = { v -> onSetAllVideoClipsVolume(v, v <= 0.01f) },
                    valueRange = 0f..2f,
                    modifier = Modifier.height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = StudioSurfaceHighest
                    )
                )

                // 2. Dubbed Voice Volume Slider + Auto-Ducking
                if (targetDub != null) {
                    StudioSliderRow(
                        label = "Dub Voice (${targetDub.title}): ${if (dubMuted) "MUTED" else "${(dubVol * 100).roundToInt()}%"}",
                        value = if (dubMuted) 0f else dubVol.coerceIn(0f, 2f),
                        range = 0f..2f,
                        accent = StudioAmber,
                        onValueChange = { v -> onUpdateSelectedClip { it.copy(volume = v, isMuted = v <= 0.01f) } }
                    )
                }

                StudioSliderRow(
                    label = "Smart Auto-Duck BGM (${(state.autoDucking * 100).roundToInt()}%)",
                    value = state.autoDucking,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(autoDucking = v) } }
                )
            }

            AudioTool.ENHANCE -> {
                val activeEnhance = selectedClip?.enhanceEngineEnabled ?: state.enhanceEngineEnabled
                val gate = selectedClip?.noiseGate ?: state.noiseGate
                val pitch = selectedClip?.pitchSemitones ?: state.pitchSemitones

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, if (activeEnhance) StudioAmber.copy(alpha = 0.5f) else StudioBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleSelectedClipEnhance)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (activeEnhance) "Studio Enhance DSP: ON" else "Normal Raw Audio",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activeEnhance) StudioAmber else TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = activeEnhance,
                        onCheckedChange = { onToggleSelectedClipEnhance() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioBg,
                            checkedTrackColor = StudioAmber,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = StudioSurfaceHighest
                        )
                    )
                }

                StudioSliderRow(
                    label = "Noise Gate (${(gate * 100).roundToInt()}%)",
                    value = gate,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(noiseGate = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(noiseGate = v, enhanceEngineEnabled = true) }
                        }
                    }
                )

                StudioSliderRow(
                    label = "Voice Pitch Shift (${pitch.roundToInt()} st)",
                    value = pitch,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(pitchSemitones = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(pitchSemitones = v, enhanceEngineEnabled = true) }
                        }
                    }
                )
            }

            else -> {}
        }
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(26.dp),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioSurfaceHighest
            )
        )
    }
}

@Composable
private fun ChoiceChipPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else StudioSurfaceHighest)
            .border(
                1.dp,
                if (selected) accent else StudioBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else TextPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ExportBottomSheetContent(
    project: StudioProject,
    settings: ExportSettings,
    onSelectFormat: (ExportFormat) -> Unit,
    onSelectResolution: (Int) -> Unit,
    onSelectFps: (Int) -> Unit,
    onStartExport: () -> Unit
) {
    val availableFormats = if (project.mode == ProjectMode.VIDEO) {
        listOf(
            ExportFormat.MP4_VIDEO,
            ExportFormat.VIDEO_TO_AUDIO_WAV,
            ExportFormat.VIDEO_TO_AUDIO_M4A
        )
    } else {
        listOf(
            ExportFormat.AUDIO_WAV,
            ExportFormat.AUDIO_M4A
        )
    }

    val resolutionPresets = listOf(
        "2K" to 1440,
        "1080p" to 1080,
        "720p" to 720,
        "480p" to 480,
        "240p" to 240,
        "120p" to 120
    )
    val fpsPresets = listOf(24, 30, 60, 120)

    val estimatedBytes = remember(
        project.effectiveTotalDurationMs(),
        project.editState.playbackSpeed,
        project.editState.aspectRatio,
        settings
    ) {
        StudioExportEngine.estimateOutputFileSizeBytes(project, settings)
    }
    val estimatedSizeLabel = formatEstimatedMbSize(estimatedBytes)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Export Format & Quality",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "48kHz Stereo Master • Zero Watermark",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioGreen
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioCyan.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (settings.format.isAudioOutput) {
                            settings.format.extension.uppercase()
                        } else {
                            "${if (settings.resolutionHeight >= 1440) "2K" else "${settings.resolutionHeight}p"} • ${settings.fps} FPS"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Est. Size: $estimatedSizeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioAmber,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        HorizontalDivider(color = StudioBorder)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "OUTPUT FORMAT",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableFormats.forEach { fmt ->
                    ChoiceChipPill(
                        label = fmt.title,
                        selected = settings.format == fmt,
                        accent = if (fmt.isAudioOutput) StudioAmber else StudioCyan,
                        onClick = { onSelectFormat(fmt) }
                    )
                }
            }
            Text(
                text = settings.format.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        if (!settings.format.isAudioOutput) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "RESOLUTION (2K TO 120P)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${settings.resolutionHeight}p • $estimatedSizeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    resolutionPresets.forEach { (label, heightVal) ->
                        val chipEst = formatEstimatedMbSize(
                            StudioExportEngine.estimateOutputFileSizeBytes(
                                project,
                                settings.copy(resolutionHeight = heightVal)
                            )
                        )
                        ChoiceChipPill(
                            label = "$label ($chipEst)",
                            selected = settings.resolutionHeight == heightVal,
                            accent = StudioCyan,
                            onClick = { onSelectResolution(heightVal) }
                        )
                    }
                }

                Slider(
                    value = settings.resolutionHeight.toFloat(),
                    onValueChange = { onSelectResolution(it.roundToInt()) },
                    valueRange = 120f..1440f,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = StudioSurfaceHighest
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "FRAME RATE (24 – 120 FPS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${settings.fps} FPS • $estimatedSizeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAmber,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    fpsPresets.forEach { fpsVal ->
                        Box(modifier = Modifier.weight(1f)) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectFps(fpsVal) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (settings.fps == fpsVal) StudioAmber.copy(alpha = 0.22f) else StudioSurfaceHighest,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (settings.fps == fpsVal) StudioAmber else StudioBorder
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$fpsVal FPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (settings.fps == fpsVal) StudioAmber else TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Slider(
                    value = settings.fps.toFloat(),
                    onValueChange = { onSelectFps(it.roundToInt()) },
                    valueRange = 24f..120f,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioAmber,
                        activeTrackColor = StudioAmber,
                        inactiveTrackColor = StudioSurfaceHighest
                    )
                )
            }
        }

        Button(
            onClick = onStartExport,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (settings.format.isAudioOutput) StudioAmber else StudioCyan
            )
        ) {
            Text(
                text = if (settings.format.isAudioOutput) {
                    "Save ${settings.format.title} (~$estimatedSizeLabel)"
                } else {
                    "Export ${if (settings.resolutionHeight >= 1440) "2K" else "${settings.resolutionHeight}p"} • ${settings.fps} FPS (~$estimatedSizeLabel)"
                },
                style = MaterialTheme.typography.titleMedium,
                color = StudioBg,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun formatEstimatedMbSize(bytes: Long): String {
    if (bytes < 1024L * 1024L) {
        val kb = (bytes / 1024.0).coerceAtLeast(1.0)
        return String.format("%.0f KB", kb)
    }
    val mb = bytes / (1024.0 * 1024.0)
    return String.format("%.1f MB", mb)
}

private fun videoToolIcon(tool: VideoTool): ImageVector = when (tool) {
    VideoTool.CANVAS -> StudioIcons.CropFrame
    VideoTool.FILTER -> StudioIcons.Sliders
    VideoTool.PIP -> StudioIcons.LayersPip
    VideoTool.SPEED -> StudioIcons.SpeedGauge
    VideoTool.SPLIT -> StudioIcons.Scissors
    VideoTool.DELETE -> StudioIcons.Trash
}

private fun audioToolIcon(tool: AudioTool): ImageVector = when (tool) {
    AudioTool.RECORD_DUB -> StudioIcons.MicStudio
    AudioTool.ADD_AUDIO -> StudioIcons.Waveform
    AudioTool.MIXER -> StudioIcons.VolumeOn
    AudioTool.ENHANCE -> StudioIcons.Sliders
    AudioTool.SPLIT -> StudioIcons.Scissors
    AudioTool.DELETE -> StudioIcons.Trash
}
