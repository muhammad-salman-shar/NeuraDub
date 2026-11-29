package com.neurasamu.build.neura_dub.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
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
import com.neurasamu.build.neura_dub.ui.components.StudioAudioTrackPlayer
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.components.StudioStackedAudioClipPlayer
import com.neurasamu.build.neura_dub.ui.components.StudioVideoSurfacePlayer
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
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
    selectedAudioClipId: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    playheadRatioState: StateFlow<Float>,
    seekTrigger: Int,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    liveMicAmplitude: Float,
    showExitDialog: Boolean,
    showExportSheet: Boolean,
    exportSettings: ExportSettings,
    statusBanner: String?,
    onTopLeftBackClick: () -> Unit,
    onDockBackClick: () -> Unit,
    onSelectVideoClip: (String) -> Unit,
    onAppendVideoClip: (Uri, String?, Long?) -> Unit,
    onAddAudioFile: (Uri, String?, Long?) -> Unit,
    onSelectAudioClip: (String?) -> Unit,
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
    onScrub: (Float) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onMediaPlayheadTick: (Float) -> Unit,
    onMediaDurationResolved: (Long) -> Unit,
    onMediaPlaybackCompleted: () -> Unit,
    onMediaPlayerError: (String) -> Unit,
    onStartDubRecording: () -> Unit,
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

    var filmstripThumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    LaunchedEffect(effectiveClips.map { it.id }) {
        filmstripThumbs = withContext(Dispatchers.IO) {
            MediaMetadataHelper.extractFilmstripThumbnails(context, effectiveClips, totalFrames = 18)
        }
    }

    if (project.mode == ProjectMode.AUDIO_ONLY && !project.mediaUri.isNullOrBlank()) {
        val playheadRatio by playheadRatioState.collectAsState()
        StudioAudioTrackPlayer(
            mediaUri = project.mediaUri,
            baseVolume = activeVideoClip?.volume ?: 1f,
            isBaseMuted = activeVideoClip?.isMuted ?: false,
            editState = project.editState,
            isPlaying = isPlaying,
            playheadRatio = playheadRatio,
            seekTrigger = seekTrigger,
            onDurationResolved = onMediaDurationResolved,
            onPlayheadTick = onMediaPlayheadTick,
            onPlaybackCompleted = onMediaPlaybackCompleted,
            onPlayerError = onMediaPlayerError
        )
    }

    project.editState.audioClips.forEach { audioClip ->
        androidx.compose.runtime.key(audioClip.id) {
            val playheadRatio by playheadRatioState.collectAsState()
            StudioStackedAudioClipPlayer(
                clip = audioClip,
                baseEditState = project.editState,
                projectDurationMs = totalProjectDurMs,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                playheadRatio = playheadRatio,
                seekTrigger = seekTrigger
            )
        }
    }

    val isAudioSection = (dockLevel == DockLevel.AUDIO_TOOLS) ||
        (dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool != null)
    val selectedAudioClip = project.editState.audioClips.find { it.id == selectedAudioClipId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            project = project,
            selectedAudioClip = selectedAudioClip,
            onBackClick = onTopLeftBackClick,
            onExportClick = onOpenExport
        )

        if (statusBanner != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioGreen.copy(alpha = 0.16f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioGreen
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioStagePreview(
                project = project,
                totalProjectDurMs = totalProjectDurMs,
                playheadRatioState = playheadRatioState,
                seekTrigger = seekTrigger,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                isCanvasToolActive = (dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CANVAS),
                liveMicAmplitude = liveMicAmplitude,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onUpdateCanvasTransform,
                onPlayheadTick = onMediaPlayheadTick,
                onPlaybackCompleted = onMediaPlaybackCompleted,
                onPlayerError = onMediaPlayerError
            )
        }

        InShotTransportBar(
            dockLevel = dockLevel,
            project = project,
            selectedAudioClip = selectedAudioClip,
            canUndo = canUndo,
            canRedo = canRedo,
            isPlaying = isPlaying,
            playheadRatioState = playheadRatioState,
            totalDurationMs = totalProjectDurMs,
            onDockBack = onDockBackClick,
            onUndo = onUndo,
            onRedo = onRedo,
            onTogglePlay = onTogglePlay
        )

        StudioToolsRibbon(
            dockLevel = dockLevel,
            activeVideoTool = activeVideoTool,
            activeAudioTool = activeAudioTool,
            activeVideoClip = activeVideoClip,
            selectedAudioClip = selectedAudioClip,
            project = project,
            isRecordingDub = isRecordingDub,
            onOpenVideoEdit = onOpenVideoEdit,
            onOpenAudioEdit = onOpenAudioEdit,
            onSelectVideoTool = onSelectVideoTool,
            onSelectAudioTool = onSelectAudioTool,
            onDockBackClick = onDockBackClick,
            onOpenInAppAudioBrowser = { editorMediaPickerMode = ProjectMode.AUDIO_ONLY },
            onToggleSelectedClipEnhance = onToggleSelectedClipEnhanceEngine,
            onSplitSelectedAudioClip = onSplitSelectedAudioClip,
            onDeleteSelectedAudioClip = onDeleteSelectedAudioClip,
            onUpdateEdit = onUpdateEdit,
            onSelectCanvasPreset = onSelectCanvasPreset,
            onSetCanvasZoom = onSetCanvasZoom,
            onResetCanvasFraming = onResetCanvasFraming,
            onUpdateSelectedVideoClip = onUpdateSelectedVideoClip,
            onUpdateSelectedAudioClip = onUpdateSelectedAudioClip,
            onStartDubRecording = onStartDubRecording,
            onStopDubRecording = onStopDubRecording,
            onMicPermissionDenied = onMicPermissionDenied
        )

        InShotBottomTimeline(
            project = project,
            totalDurationMs = totalProjectDurMs,
            playheadRatioState = playheadRatioState,
            filmstripThumbs = filmstripThumbs,
            showAudioLanes = isAudioSection,
            selectedVideoClipId = activeVideoClip?.id,
            selectedAudioClipId = selectedAudioClipId,
            onScrub = onScrub,
            onAppendVideoClick = { editorMediaPickerMode = ProjectMode.VIDEO },
            onSelectVideoClip = onSelectVideoClip,
            onSelectAudioClip = onSelectAudioClip,
            onMoveAudioClip = onMoveAudioClip
        )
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
    totalProjectDurMs: Long,
    playheadRatioState: StateFlow<Float>,
    seekTrigger: Int,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    isCanvasToolActive: Boolean,
    liveMicAmplitude: Float,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onCanvasGestureTransform: (Float, Float, Float) -> Unit,
    onPlayheadTick: (Float) -> Unit,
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
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .border(
                width = 1.5.dp,
                color = if (isRecordingDub) StudioRose else StudioBorder,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        if (hasRealVideo) {
            val playheadRatio by playheadRatioState.collectAsState()
            StudioVideoSurfacePlayer(
                clips = clips,
                totalProjectDurationMs = totalProjectDurMs,
                canvasAspectRatio = resolvedRatioFloat,
                editState = state,
                isPlaying = isPlaying,
                playheadRatio = playheadRatio,
                seekTrigger = seekTrigger,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onCanvasGestureTransform,
                onPlayheadTick = onPlayheadTick,
                onPlaybackCompleted = onPlaybackCompleted,
                onPlayerError = onPlayerError,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top-Left Telemetry Pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val ratioDisplay = if (state.canvasPresetId == "fit") {
                val first = clips.firstOrNull()
                if (first != null && first.height > 0) "Fit (${first.width}x${first.height})" else "Fit"
            } else {
                state.aspectRatio
            }
            Text(
                text = if (isAudioOnly) {
                    "AUDIO STUDIO • ${state.audioClips.size} LANE(S)"
                } else {
                    "$ratioDisplay • ${(state.canvasZoom * 100).roundToInt()}% • ${state.playbackSpeed}x"
                },
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan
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
            val playheadRatio by playheadRatioState.collectAsState()
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiveStudioWaveform(
                    playheadRatio = playheadRatio,
                    isRecording = isRecordingDub,
                    liveMicAmplitude = liveMicAmplitude,
                    bassBoost = if (state.enhanceEngineEnabled) state.eqBass else 0f,
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(54.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isRecordingDub) "● RECORDING VOICE DUB..." else project.mediaLabel,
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
                    text = "● LIVE DUBBING (${(liveMicAmplitude * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (isCanvasToolActive && !isAudioOnly && state.captionText.isBlank()) {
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

        if (state.captionText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp, start = 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = state.captionText,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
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
    canUndo: Boolean,
    canRedo: Boolean,
    isPlaying: Boolean,
    playheadRatioState: StateFlow<Float>,
    totalDurationMs: Long,
    onDockBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit
) {
    val showBack = when {
        selectedAudioClip != null -> true
        dockLevel == DockLevel.ROOT -> false
        dockLevel == DockLevel.AUDIO_TOOLS -> project.mode == ProjectMode.VIDEO
        else -> true
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showBack) {
                Surface(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDockBack),
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = StudioIcons.ChevronLeft,
                            contentDescription = "Back",
                            tint = StudioCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canUndo, onClick = onUndo),
                shape = RoundedCornerShape(8.dp),
                color = if (canUndo) StudioSurfaceElevated else StudioSurface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = StudioIcons.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) TextPrimary else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canRedo, onClick = onRedo),
                shape = RoundedCornerShape(8.dp),
                color = if (canRedo) StudioSurfaceElevated else StudioSurface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = StudioIcons.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) TextPrimary else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onTogglePlay),
            shape = CircleShape,
            color = StudioCyan
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) StudioIcons.Pause else StudioIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = StudioBg,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        IsolatedTimecodeDisplay(
            playheadRatioState = playheadRatioState,
            totalDurationMs = totalDurationMs
        )
    }
}

@Composable
private fun IsolatedTimecodeDisplay(
    playheadRatioState: StateFlow<Float>,
    totalDurationMs: Long
) {
    val playheadRatio by playheadRatioState.collectAsState()
    val currentSec = (totalDurationMs / 1000f) * playheadRatio
    val totalSec = totalDurationMs / 1000f

    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = formatTimecode(currentSec),
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = formatTimecode(totalSec),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun StudioToolsRibbon(
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    activeVideoClip: VideoClipItem?,
    selectedAudioClip: AudioClipItem?,
    project: StudioProject,
    isRecordingDub: Boolean,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onDockBackClick: () -> Unit,
    onOpenInAppAudioBrowser: () -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onSplitSelectedAudioClip: () -> Unit,
    onDeleteSelectedAudioClip: () -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectCanvasPreset: (String, String) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onUpdateSelectedVideoClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onStartDubRecording: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = StudioSurface,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, StudioBorder)
    ) {
        AnimatedContent(
            targetState = listOf(dockLevel, activeVideoTool, activeAudioTool, selectedAudioClip?.id),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "ToolsRibbonTransition"
        ) { _ ->
            when (dockLevel) {
                DockLevel.ROOT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RootDockButton(
                            modifier = Modifier.weight(1f),
                            title = "Video Edit",
                            subtitle = "Canvas, Volume, Trim, Speed & Color",
                            icon = StudioIcons.VideoFilm,
                            accent = StudioCyan,
                            onClick = onOpenVideoEdit
                        )
                        RootDockButton(
                            modifier = Modifier.weight(1f),
                            title = "Audio Edit",
                            subtitle = "Add Audio, Record Dub & Volume",
                            icon = StudioIcons.MicStudio,
                            accent = StudioAmber,
                            onClick = onOpenAudioEdit
                        )
                    }
                }

                DockLevel.VIDEO_TOOLS -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(VideoTool.entries) { tool ->
                            ToolOptionTile(
                                title = tool.title,
                                icon = videoToolIcon(tool),
                                accent = StudioCyan,
                                onClick = { onSelectVideoTool(tool) }
                            )
                        }
                    }
                }

                DockLevel.AUDIO_TOOLS -> {
                    if (selectedAudioClip != null) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                ToolOptionTile(
                                    title = "+ Add Audio",
                                    icon = StudioIcons.Waveform,
                                    accent = StudioCyan,
                                    onClick = onOpenInAppAudioBrowser
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Record Dub",
                                    icon = StudioIcons.MicStudio,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.RECORD_DUB) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Volume",
                                    icon = StudioIcons.Sliders,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.CLIP_VOLUME) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = if (selectedAudioClip.enhanceEngineEnabled) "Enhance: ON" else "Normal Audio",
                                    icon = StudioIcons.Waveform,
                                    accent = if (selectedAudioClip.enhanceEngineEnabled) StudioGreen else TextSecondary,
                                    onClick = onToggleSelectedClipEnhance
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Noise & Reverb",
                                    icon = StudioIcons.Waveform,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.NOISE_REVERB) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "5-Band EQ",
                                    icon = StudioIcons.Sliders,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.FIVE_BAND_EQ) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Compressor",
                                    icon = StudioIcons.SpeedGauge,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.COMPRESSOR) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Pitch / Voice",
                                    icon = StudioIcons.MicStudio,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.PITCH_FORMANT) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Split",
                                    icon = StudioIcons.Scissors,
                                    accent = StudioCyan,
                                    onClick = onSplitSelectedAudioClip
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Delete",
                                    icon = StudioIcons.Trash,
                                    accent = StudioRose,
                                    onClick = onDeleteSelectedAudioClip
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                ToolOptionTile(
                                    title = "+ Add Audio",
                                    icon = StudioIcons.Waveform,
                                    accent = StudioCyan,
                                    onClick = onOpenInAppAudioBrowser
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Record Dub",
                                    icon = StudioIcons.MicStudio,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.RECORD_DUB) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Volume",
                                    icon = StudioIcons.Sliders,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.CLIP_VOLUME) }
                                )
                            }
                            item {
                                ToolOptionTile(
                                    title = "Auto-Ducking",
                                    icon = StudioIcons.Sliders,
                                    accent = StudioAmber,
                                    onClick = { onSelectAudioTool(AudioTool.AUTO_DUCKING) }
                                )
                            }
                        }
                    }
                }

                DockLevel.TOOL_DETAIL -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp)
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
                                onUpdateEdit = onUpdateEdit,
                                onUpdateSelectedVideoClip = onUpdateSelectedVideoClip
                            )
                        } else if (activeAudioTool != null) {
                            AudioToolDetailPanel(
                                tool = activeAudioTool,
                                state = project.editState,
                                selectedClip = selectedAudioClip,
                                baseVideoClip = activeVideoClip,
                                isRecordingDub = isRecordingDub,
                                onUpdateEdit = onUpdateEdit,
                                onUpdateSelectedClip = onUpdateSelectedAudioClip,
                                onUpdateBaseVideoClip = onUpdateSelectedVideoClip,
                                onToggleSelectedClipEnhance = onToggleSelectedClipEnhance,
                                onStartDubRecording = onStartDubRecording,
                                onStopDubRecording = onStopDubRecording,
                                onMicPermissionDenied = onMicPermissionDenied
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InShotBottomTimeline(
    project: StudioProject,
    totalDurationMs: Long,
    playheadRatioState: StateFlow<Float>,
    filmstripThumbs: List<Bitmap>,
    showAudioLanes: Boolean,
    selectedVideoClipId: String?,
    selectedAudioClipId: String?,
    onScrub: (Float) -> Unit,
    onAppendVideoClick: () -> Unit,
    onSelectVideoClip: (String) -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onMoveAudioClip: (String, Float) -> Unit
) {
    val density = LocalDensity.current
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
            .background(Color(0xFF0A0D12))
            .padding(top = 6.dp, bottom = 8.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (showAudioLanes && selectedAudioClipId != null) {
                                onSelectAudioClip(null)
                            }
                            val newRatio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onScrub(newRatio)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaRatio = dragAmount / size.width.toFloat()
                        onScrub((playheadRatioState.value + deltaRatio).coerceIn(0f, 1f))
                    }
                }
        ) {
            val totalWidthDp = maxWidth
            val plusButtonWidthDp = 42.dp
            val trackStartPaddingDp = 50.dp
            val trackAvailableWidthDp = (totalWidthDp - trackStartPaddingDp - 10.dp).coerceAtLeast(120.dp)
            val trackAvailableWidthPx = with(density) { trackAvailableWidthDp.toPx() }.coerceAtLeast(1f)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (showAudioLanes) {
                    if (distinctLanes.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = trackStartPaddingDp, end = 10.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurfaceElevated.copy(alpha = 0.65f))
                                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tap '+ Add Audio' or 'Record Dub' to land audio tracks here",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        distinctLanes.forEach { laneIdx ->
                            val clipsInLane = audioClips.filter { it.laneIndex == laneIdx }
                            val laneColor = lanePalette[laneIdx % lanePalette.size]

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = trackStartPaddingDp, end = 10.dp)
                                    .height(34.dp)
                            ) {
                                clipsInLane.forEach { ac ->
                                    val isSelected = ac.id == selectedAudioClipId
                                    val startFrac = (ac.startMs.toFloat() / totalDurationMs.coerceAtLeast(1L).toFloat())
                                        .coerceIn(0f, 0.94f)
                                    val widthFrac = (ac.durationMs.toFloat() / totalDurationMs.coerceAtLeast(1L).toFloat())
                                        .coerceIn(0.14f, 1f - startFrac)

                                    val offsetX = trackAvailableWidthDp * startFrac
                                    val barWidth = (trackAvailableWidthDp * widthFrac).coerceAtLeast(58.dp)

                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                IntOffset(
                                                    with(density) { offsetX.toPx() }.roundToInt(),
                                                    0
                                                )
                                            }
                                            .width(barWidth)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(laneColor.copy(alpha = if (isSelected) 0.95f else 0.78f))
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) Color.White else laneColor,
                                                shape = RoundedCornerShape(7.dp)
                                            )
                                            .pointerInput(ac.id) {
                                                detectTapGestures(
                                                    onTap = { onSelectAudioClip(ac.id) }
                                                )
                                            }
                                            .pointerInput(ac.id) {
                                                detectHorizontalDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    onSelectAudioClip(ac.id)
                                                    onMoveAudioClip(ac.id, dragAmount / trackAvailableWidthPx)
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color.Black.copy(alpha = 0.45f))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = if (ac.isMuted) "${ac.title} (MUTE)" else ac.title,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (ac.isMuted) StudioRose else Color.White,
                                                    fontSize = 9.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Canvas(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(0.78f)
                                            ) {
                                                val peaks = ac.waveformPeaks.ifEmpty {
                                                    List(20) { 0.4f }
                                                }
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
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = plusButtonWidthDp, height = 46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioRose)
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

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioSurfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (showAudioLanes) StudioViolet.copy(alpha = 0.65f) else StudioBorder,
                                shape = RoundedCornerShape(8.dp)
                            )
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (filmstripThumbs.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = project.mediaLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            } else {
                                filmstripThumbs.forEach { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }

                        if (showAudioLanes) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(StudioViolet.copy(alpha = 0.28f))
                            )
                        }

                        val clips = project.effectiveVideoClips()
                        Row(modifier = Modifier.fillMaxSize()) {
                            clips.forEach { vClip ->
                                val span = (vClip.trimEndRatio - vClip.trimStartRatio).coerceIn(0.05f, 1f)
                                val weight = ((vClip.durationMs * span) / totalDurationMs.coerceAtLeast(1L).toFloat())
                                    .coerceAtLeast(0.05f)
                                val isSel = vClip.id == selectedVideoClipId
                                Box(
                                    modifier = Modifier
                                        .weight(weight)
                                        .fillMaxHeight()
                                        .border(
                                            width = if (isSel && clips.size > 1) 1.5.dp else 0.dp,
                                            color = if (isSel && clips.size > 1) StudioCyan else Color.Transparent
                                        )
                                        .clickable { onSelectVideoClip(vClip.id) }
                                        .padding(4.dp)
                                ) {
                                    val volLabel = if (vClip.isMuted) "MUTE" else "${(vClip.volume * 100).roundToInt()}%"
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "🔊 $volLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (vClip.isMuted) StudioRose else Color.White,
                                            fontSize = 8.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = trackStartPaddingDp, end = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val totalSec = totalDurationMs / 1000f
                    for (step in 0..5) {
                        val t = (totalSec * (step / 5f))
                        Text(
                            text = formatRulerSeconds(t),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            // Isolated Playhead Needle so ONLY this 2dp line moves during playback
            IsolatedPlayheadNeedle(
                playheadRatioState = playheadRatioState,
                trackStartPaddingPx = with(density) { trackStartPaddingDp.toPx() },
                trackAvailableWidthPx = trackAvailableWidthPx,
                needleHeightDp = if (showAudioLanes) (46 + (distinctLanes.size.coerceAtLeast(1) * 39)) else 52
            )
        }
    }
}

@Composable
private fun IsolatedPlayheadNeedle(
    playheadRatioState: StateFlow<Float>,
    trackStartPaddingPx: Float,
    trackAvailableWidthPx: Float,
    needleHeightDp: Int
) {
    val playheadRatio by playheadRatioState.collectAsState()
    val xPx = (trackStartPaddingPx + (trackAvailableWidthPx * playheadRatio.coerceIn(0f, 1f))).roundToInt()
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, 0) }
            .width(2.dp)
            .height(needleHeightDp.dp)
            .background(Color.White)
    )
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
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(18.dp)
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
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(82.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun ClipVolumeMuteControl(
    clipTitle: String,
    volume: Float,
    isMuted: Boolean,
    accent: Color,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$clipTitle • ${if (isMuted) "MUTED (0%)" else "Volume ${(volume * 100).roundToInt()}%"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isMuted) StudioRose else TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onToggleMute,
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isMuted) StudioRose else StudioSurfaceHighest
                )
            ) {
                Text(
                    text = if (isMuted) "Unmute" else "Mute",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMuted) Color.White else TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Slider(
            value = if (isMuted) 0f else volume.coerceIn(0f, 2f),
            onValueChange = { newVal -> onVolumeChange(newVal) },
            valueRange = 0f..2.0f,
            modifier = Modifier.height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = if (isMuted) StudioRose else accent,
                activeTrackColor = if (isMuted) StudioRose else accent,
                inactiveTrackColor = StudioSurfaceHighest
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "0% Mute" to 0f,
                "50%" to 0.5f,
                "100%" to 1.0f,
                "150%" to 1.5f,
                "200%" to 2.0f
            ).forEach { (label, presetVal) ->
                ChoiceChipPill(
                    label = label,
                    selected = if (presetVal == 0f) isMuted else (!isMuted && abs(volume - presetVal) < 0.05f),
                    accent = if (presetVal == 0f) StudioRose else accent,
                    onClick = {
                        if (presetVal == 0f) {
                            if (!isMuted) onToggleMute()
                        } else {
                            onVolumeChange(presetVal)
                        }
                    }
                )
            }
        }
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
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onUpdateSelectedVideoClip: ((VideoClipItem) -> VideoClipItem) -> Unit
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

            VideoTool.VOLUME -> {
                ClipVolumeMuteControl(
                    clipTitle = activeVideoClip?.label ?: "Video Audio",
                    volume = activeVideoClip?.volume ?: 1f,
                    isMuted = activeVideoClip?.isMuted ?: false,
                    accent = StudioCyan,
                    onVolumeChange = { v ->
                        onUpdateSelectedVideoClip { it.copy(volume = v, isMuted = v <= 0.01f) }
                    },
                    onToggleMute = {
                        onUpdateSelectedVideoClip {
                            val nextMute = !it.isMuted
                            it.copy(
                                isMuted = nextMute,
                                volume = if (!nextMute && it.volume <= 0.01f) 1.0f else it.volume
                            )
                        }
                    }
                )
            }

            VideoTool.TRIM_SPLIT -> {
                StudioSliderRow(
                    label = "Trim Start (${(state.trimStartRatio * 100).roundToInt()}%)",
                    value = state.trimStartRatio,
                    range = 0f..0.8f,
                    accent = StudioCyan,
                    onValueChange = { v -> onUpdateEdit { it.copy(trimStartRatio = v.coerceAtMost(it.trimEndRatio - 0.05f)) } }
                )
                StudioSliderRow(
                    label = "Trim End (${(state.trimEndRatio * 100).roundToInt()}%)",
                    value = state.trimEndRatio,
                    range = 0.2f..1f,
                    accent = StudioCyan,
                    onValueChange = { v -> onUpdateEdit { it.copy(trimEndRatio = v.coerceAtLeast(it.trimStartRatio + 0.05f)) } }
                )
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

            VideoTool.ROTATE_FLIP -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onUpdateEdit { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) } },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rotate 90° (${state.rotationDeg}°)", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = { onUpdateEdit { it.copy(flipHorizontal = !it.flipHorizontal) } },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (state.flipHorizontal) "Flipped: ON" else "Mirror Flip", color = StudioCyan)
                    }
                }
            }

            VideoTool.COLOR_CLARITY -> {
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

            VideoTool.PIP_OVERLAY -> {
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

            VideoTool.CAPTIONS -> {
                var draftCaption by remember(state.captionText) { mutableStateOf(state.captionText) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftCaption,
                        onValueChange = { draftCaption = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Enter Urdu / English subtitle...") }
                    )
                    Button(
                        onClick = { onUpdateEdit { it.copy(captionText = draftCaption) } },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                    ) {
                        Text("Apply", color = StudioBg, fontWeight = FontWeight.Bold)
                    }
                }
            }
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
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onUpdateSelectedClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onUpdateBaseVideoClip: ((VideoClipItem) -> VideoClipItem) -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onStartDubRecording: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit
) {
    val context = LocalContext.current
    var pendingTapStart by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingTapStart) {
                pendingTapStart = false
                onStartDubRecording()
            }
        } else {
            pendingTapStart = false
            onMicPermissionDenied()
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    val activeEnhance = selectedClip?.enhanceEngineEnabled ?: state.enhanceEngineEnabled

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tool != AudioTool.CLIP_VOLUME) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceElevated)
                    .border(
                        1.dp,
                        if (activeEnhance) StudioAmber.copy(alpha = 0.5f) else StudioBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(onClick = onToggleSelectedClipEnhance)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (activeEnhance) "Enhance Audio Engine: ON" else "Normal Audio Mode (Raw)",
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
        }

        when (tool) {
            AudioTool.RECORD_DUB, AudioTool.ADD_AUDIO -> {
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
                                onStartDubRecording()
                            } else {
                                pendingTapStart = true
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecordingDub) StudioRose else StudioSurfaceHighest
                        )
                    ) {
                        Icon(
                            imageVector = StudioIcons.MicStudio,
                            contentDescription = "Tap Record",
                            tint = if (isRecordingDub) Color.White else StudioAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRecordingDub) "Stop Tap" else "Tap Record",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRecordingDub) Color.White else TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.15f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isRecordingDub) StudioRose else StudioAmber)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        if (!hasMicPermission()) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@detectTapGestures
                                        }
                                        onStartDubRecording()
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
                                text = if (isRecordingDub) "Release to Land" else "Hold to Dub",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRecordingDub) Color.White else StudioBg,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            AudioTool.CLIP_VOLUME -> {
                val targetAudio = selectedClip ?: state.audioClips.lastOrNull()
                if (targetAudio != null) {
                    ClipVolumeMuteControl(
                        clipTitle = targetAudio.title,
                        volume = targetAudio.volume,
                        isMuted = targetAudio.isMuted,
                        accent = StudioAmber,
                        onVolumeChange = { v ->
                            onUpdateSelectedClip { it.copy(volume = v, isMuted = v <= 0.01f) }
                        },
                        onToggleMute = {
                            onUpdateSelectedClip {
                                val nextMute = !it.isMuted
                                it.copy(
                                    isMuted = nextMute,
                                    volume = if (!nextMute && it.volume <= 0.01f) 1.0f else it.volume
                                )
                            }
                        }
                    )
                } else {
                    ClipVolumeMuteControl(
                        clipTitle = baseVideoClip?.label ?: "Base Audio Track",
                        volume = baseVideoClip?.volume ?: 1f,
                        isMuted = baseVideoClip?.isMuted ?: false,
                        accent = StudioAmber,
                        onVolumeChange = { v ->
                            onUpdateBaseVideoClip { it.copy(volume = v, isMuted = v <= 0.01f) }
                        },
                        onToggleMute = {
                            onUpdateBaseVideoClip {
                                val nextMute = !it.isMuted
                                it.copy(
                                    isMuted = nextMute,
                                    volume = if (!nextMute && it.volume <= 0.01f) 1.0f else it.volume
                                )
                            }
                        }
                    )
                }
            }

            AudioTool.NOISE_REVERB -> {
                val gate = selectedClip?.noiseGate ?: state.noiseGate
                val rev = selectedClip?.deReverb ?: state.deReverb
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
                    label = "Room De-Reverb (${(rev * 100).roundToInt()}%)",
                    value = rev,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(deReverb = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(deReverb = v, enhanceEngineEnabled = true) }
                        }
                    }
                )
            }

            AudioTool.FIVE_BAND_EQ -> {
                val bass = selectedClip?.eqBass ?: state.eqBass
                val pres = selectedClip?.eqPresence ?: state.eqPresence
                StudioSliderRow(
                    label = "Sub & Bass Punch (${bass.roundToInt()} dB)",
                    value = bass,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(eqBass = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(eqBass = v, enhanceEngineEnabled = true) }
                        }
                    }
                )
                StudioSliderRow(
                    label = "Vocal Presence & Air (${pres.roundToInt()} dB)",
                    value = pres,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(eqPresence = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(eqPresence = v, eqAir = v, enhanceEngineEnabled = true) }
                        }
                    }
                )
            }

            AudioTool.COMPRESSOR -> {
                val comp = selectedClip?.compressorDrive ?: state.compressorDrive
                StudioSliderRow(
                    label = "Studio Limiter & Punch (${(comp * 100).roundToInt()}%)",
                    value = comp,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(compressorDrive = v, enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(compressorDrive = v, enhanceEngineEnabled = true) }
                        }
                    }
                )
            }

            AudioTool.PITCH_FORMANT -> {
                val activePreset = selectedClip?.voicePreset ?: state.voicePreset
                val activePitch = selectedClip?.pitchSemitones ?: state.pitchSemitones
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Studio Clean" to 0f,
                        "Anime Hero" to 2.5f,
                        "Deep Villain" to -4.5f,
                        "Narrator Pro" to -1.5f
                    ).forEach { (preset, pitchVal) ->
                        ChoiceChipPill(
                            label = preset,
                            selected = activePreset == preset,
                            accent = StudioAmber,
                            onClick = {
                                if (selectedClip != null) {
                                    onUpdateSelectedClip {
                                        it.copy(
                                            enhanceEngineEnabled = true,
                                            voicePreset = preset,
                                            pitchSemitones = pitchVal
                                        )
                                    }
                                } else {
                                    onUpdateEdit {
                                        it.copy(
                                            enhanceEngineEnabled = true,
                                            voicePreset = preset,
                                            pitchSemitones = pitchVal
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
                StudioSliderRow(
                    label = "Pitch Shift (${activePitch.roundToInt()} st)",
                    value = activePitch,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v ->
                        if (selectedClip != null) {
                            onUpdateSelectedClip { it.copy(pitchSemitones = v, voicePreset = "Custom", enhanceEngineEnabled = true) }
                        } else {
                            onUpdateEdit { it.copy(pitchSemitones = v, voicePreset = "Custom", enhanceEngineEnabled = true) }
                        }
                    }
                )
            }

            AudioTool.AUTO_DUCKING -> {
                StudioSliderRow(
                    label = "Auto-Duck Original BGM (${(state.autoDucking * 100).roundToInt()}%)",
                    value = state.autoDucking,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(autoDucking = v) } }
                )
                StudioSliderRow(
                    label = "Original Dialogue Suppress (${(state.vocalSuppression * 100).roundToInt()}%)",
                    value = state.vocalSuppression,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(vocalSuppression = v) } }
                )
            }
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
            modifier = Modifier.height(28.dp),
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
                    text = "Real Hardware MediaCodec • Zero Watermark",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioGreen
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioCyan.copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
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
                        text = "Custom: ${settings.resolutionHeight}p",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    resolutionPresets.forEach { (label, heightVal) ->
                        ChoiceChipPill(
                            label = label,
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
                        text = "${settings.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAmber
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
                    "Save ${settings.format.title}"
                } else {
                    "Export ${if (settings.resolutionHeight >= 1440) "2K" else "${settings.resolutionHeight}p"} • ${settings.fps} FPS MP4"
                },
                style = MaterialTheme.typography.titleMedium,
                color = StudioBg,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun formatTimecode(seconds: Float): String {
    val safe = seconds.coerceAtLeast(0f)
    val mins = (safe / 60f).toInt()
    val remSec = safe - (mins * 60f)
    return String.format("%d:%04.1f", mins, remSec)
}

private fun formatRulerSeconds(seconds: Float): String {
    val safe = seconds.coerceAtLeast(0f).toInt()
    val mins = safe / 60
    val secs = safe % 60
    return String.format("%02d:%02d", mins, secs)
}

private fun videoToolIcon(tool: VideoTool): ImageVector = when (tool) {
    VideoTool.CANVAS -> StudioIcons.CropFrame
    VideoTool.VOLUME -> StudioIcons.Sliders
    VideoTool.TRIM_SPLIT -> StudioIcons.Scissors
    VideoTool.SPEED -> StudioIcons.SpeedGauge
    VideoTool.ROTATE_FLIP -> StudioIcons.RotateIcon
    VideoTool.COLOR_CLARITY -> StudioIcons.Sliders
    VideoTool.PIP_OVERLAY -> StudioIcons.LayersPip
    VideoTool.CAPTIONS -> StudioIcons.Subtitles
}
