package com.neurasamu.build.neura_dub.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoTool
import com.neurasamu.build.neura_dub.ui.components.StudioAudioTrackPlayer
import com.neurasamu.build.neura_dub.ui.components.StudioDubVoicePlayer
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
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
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    project: StudioProject,
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    canUndo: Boolean,
    canRedo: Boolean,
    playheadRatio: Float,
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
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onToggleEnhanceEngine: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit,
    onScrub: (Float) -> Unit,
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
    val lifecycleOwner = LocalLifecycleOwner.current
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
        onDockBackClick()
    }

    if (project.mode == ProjectMode.AUDIO_ONLY && !project.mediaUri.isNullOrBlank()) {
        StudioAudioTrackPlayer(
            mediaUri = project.mediaUri,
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

    if (!project.editState.latestDubWavPath.isNullOrBlank()) {
        StudioDubVoicePlayer(
            dubWavPath = project.editState.latestDubWavPath,
            editState = project.editState,
            projectDurationMs = project.durationMs,
            isPlaying = isPlaying,
            isRecordingDub = isRecordingDub,
            playheadRatio = playheadRatio,
            seekTrigger = seekTrigger
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        EditorTopBar(
            project = project,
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
                    .padding(horizontal = 12.dp, vertical = 6.dp)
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
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioStagePreview(
                project = project,
                playheadRatio = playheadRatio,
                seekTrigger = seekTrigger,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                liveMicAmplitude = liveMicAmplitude,
                onDurationResolved = onMediaDurationResolved,
                onPlayheadTick = onMediaPlayheadTick,
                onPlaybackCompleted = onMediaPlaybackCompleted,
                onPlayerError = onMediaPlayerError
            )
        }

        TimelineScrubberPanel(
            project = project,
            playheadRatio = playheadRatio,
            isPlaying = isPlaying,
            onTogglePlay = onTogglePlay,
            onScrub = onScrub
        )

        Spacer(modifier = Modifier.height(6.dp))

        UndoRedoActionBar(
            project = project,
            dockLevel = dockLevel,
            activeVideoTool = activeVideoTool,
            activeAudioTool = activeAudioTool,
            canUndo = canUndo,
            canRedo = canRedo,
            onDockBack = onDockBackClick,
            onUndo = onUndo,
            onRedo = onRedo
        )

        BottomStudioDock(
            project = project,
            dockLevel = dockLevel,
            activeVideoTool = activeVideoTool,
            activeAudioTool = activeAudioTool,
            isRecordingDub = isRecordingDub,
            onOpenVideoEdit = onOpenVideoEdit,
            onOpenAudioEdit = onOpenAudioEdit,
            onSelectVideoTool = onSelectVideoTool,
            onSelectAudioTool = onSelectAudioTool,
            onUpdateEdit = onUpdateEdit,
            onToggleEnhanceEngine = onToggleEnhanceEngine,
            onStartDubRecording = onStartDubRecording,
            onStopDubRecording = onStopDubRecording,
            onMicPermissionDenied = onMicPermissionDenied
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
    onBackClick: () -> Unit,
    onExportClick: () -> Unit
) {
    val engineTag = if (project.editState.enhanceEngineEnabled) {
        "Enhance DSP: ON"
    } else {
        "Normal Audio"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onBackClick),
                shape = RoundedCornerShape(12.dp),
                color = StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = StudioIcons.BackArrow,
                        contentDescription = "Exit or Save Draft",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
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
                            .background(
                                if (project.editState.enhanceEngineEnabled) StudioAmber else StudioGreen
                            )
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "$engineTag • ${project.editState.voicePreset}",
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
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = StudioIcons.ExportUpload,
                contentDescription = "Export Video",
                tint = StudioBg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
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
    playheadRatio: Float,
    seekTrigger: Int,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    liveMicAmplitude: Float,
    onDurationResolved: (Long) -> Unit,
    onPlayheadTick: (Float) -> Unit,
    onPlaybackCompleted: () -> Unit,
    onPlayerError: (String) -> Unit
) {
    val state = project.editState
    val isAudioOnly = project.mode == ProjectMode.AUDIO_ONLY
    val hasRealVideo = !isAudioOnly && !project.mediaUri.isNullOrBlank()

    val ratioFloat = when (state.aspectRatio) {
        "9:16" -> 9f / 16f
        "1:1" -> 1f
        "4:5" -> 4f / 5f
        else -> 16f / 9f
    }

    val brightnessOverlay = state.brightness.coerceIn(-0.5f, 0.5f)
    val stageModifier = if (isAudioOnly) {
        Modifier
            .fillMaxWidth()
            .height(210.dp)
    } else {
        Modifier
            .aspectRatio(ratioFloat, matchHeightConstraintsFirst = ratioFloat < 1f)
            .graphicsLayer {
                rotationZ = state.rotationDeg.toFloat()
                scaleX = if (state.flipHorizontal) -1f else 1f
            }
    }

    Box(
        modifier = stageModifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF141B29), Color(0xFF0D111A))
                )
            )
            .border(
                width = 1.5.dp,
                color = if (isRecordingDub) StudioRose else StudioBorder,
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        if (hasRealVideo && project.mediaUri != null) {
            StudioVideoSurfacePlayer(
                mediaUri = project.mediaUri,
                editState = state,
                isPlaying = isPlaying,
                playheadRatio = playheadRatio,
                seekTrigger = seekTrigger,
                onDurationResolved = onDurationResolved,
                onPlayheadTick = onPlayheadTick,
                onPlaybackCompleted = onPlaybackCompleted,
                onPlayerError = onPlayerError,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            if (brightnessOverlay != 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (brightnessOverlay > 0f) Color.White.copy(alpha = brightnessOverlay * 0.35f)
                            else Color.Black.copy(alpha = -brightnessOverlay * 0.55f)
                        )
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isAudioOnly) {
                    if (state.enhanceEngineEnabled) "AUDIO BOOTH • ENHANCE ON" else "AUDIO BOOTH • NORMAL RAW"
                } else {
                    "${state.aspectRatio} • ${state.playbackSpeed}x • ${if (state.enhanceEngineEnabled) "DSP ON" else "NORMAL"}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (state.enhanceEngineEnabled) StudioCyan else TextPrimary
            )
        }

        if (state.pipEnabled && !isAudioOnly) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(width = 68.dp, height = 44.dp)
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
                        .height(64.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isRecordingDub) "● RECORDING LIVE VOICE..." else project.mediaLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRecordingDub) StudioRose else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.enhanceEngineEnabled) {
                        "Enhance Engine: ON • ${state.voicePreset} • Gate ${(state.noiseGate * 100).roundToInt()}%"
                    } else {
                        "Enhance Engine: OFF (Normal Raw Voice)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        } else if (isRecordingDub) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioRose.copy(alpha = 0.92f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "● LIVE DUBBING (${(liveMicAmplitude * 100).roundToInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (state.captionText.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp, start = 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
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
        val barCount = 42
        val gap = size.width / barCount
        val centerY = size.height / 2f
        val gainScale = (1f + (bassBoost / 24f)).coerceIn(0.6f, 1.5f)
        val micBoost = if (isRecording) (0.35f + liveMicAmplitude * 1.4f) else 1f

        for (i in 0 until barCount) {
            val norm = i.toFloat() / barCount
            val wave = kotlin.math.abs(sin((norm * 14f) + (playheadRatio * 18f)))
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
private fun TimelineScrubberPanel(
    project: StudioProject,
    playheadRatio: Float,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onScrub: (Float) -> Unit
) {
    val totalSec = (project.durationMs / 1000f)
    val currentSec = totalSec * playheadRatio

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                modifier = Modifier
                    .size(34.dp)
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
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Slider(
                value = playheadRatio,
                onValueChange = onScrub,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = StudioSurfaceHighest
                )
            )

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = String.format("%.1fs / %.1fs", currentSec, totalSec),
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioCyan.copy(alpha = 0.14f))
                    .border(1.dp, StudioCyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = if (project.mode == ProjectMode.VIDEO) "V1 • Original Clip & BGM" else "A1 • Base Audio Track",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioAmber.copy(alpha = 0.16f))
                    .border(1.dp, StudioAmber.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val dubLabel = if (project.editState.dubTakeCount > 0) {
                    "DUB • ${project.editState.dubTakeCount} Take (${if (project.editState.enhanceEngineEnabled) "Enhanced" else "Normal"})"
                } else {
                    "DUB • Ready to Record"
                }
                Text(
                    text = dubLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UndoRedoActionBar(
    project: StudioProject,
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    canUndo: Boolean,
    canRedo: Boolean,
    onDockBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    val showDockBack = when (dockLevel) {
        DockLevel.ROOT -> false
        DockLevel.AUDIO_TOOLS -> project.mode == ProjectMode.VIDEO
        DockLevel.VIDEO_TOOLS, DockLevel.TOOL_DETAIL -> true
    }

    val breadcrumb = when (dockLevel) {
        DockLevel.ROOT -> "STUDIO WORKSPACE"
        DockLevel.VIDEO_TOOLS -> "VIDEO EDIT"
        DockLevel.AUDIO_TOOLS -> "AUDIO DUB & DSP"
        DockLevel.TOOL_DETAIL -> activeVideoTool?.title?.uppercase()
            ?: activeAudioTool?.title?.uppercase()
            ?: "TOOL"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showDockBack) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onDockBack),
                    shape = RoundedCornerShape(10.dp),
                    color = StudioSurfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = StudioIcons.ChevronLeft,
                            contentDescription = "Back",
                            tint = StudioCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Back",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = breadcrumb,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                letterSpacing = 0.8.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = canUndo, onClick = onUndo),
                shape = RoundedCornerShape(10.dp),
                color = if (canUndo) StudioSurfaceElevated else StudioSurface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (canUndo) StudioBorder else StudioBorder.copy(alpha = 0.4f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = StudioIcons.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) TextPrimary else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Undo",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canUndo) TextPrimary else TextMuted
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = canRedo, onClick = onRedo),
                shape = RoundedCornerShape(10.dp),
                color = if (canRedo) StudioSurfaceElevated else StudioSurface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (canRedo) StudioBorder else StudioBorder.copy(alpha = 0.4f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = StudioIcons.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) TextPrimary else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Redo",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (canRedo) TextPrimary else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomStudioDock(
    project: StudioProject,
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    isRecordingDub: Boolean,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onToggleEnhanceEngine: () -> Unit,
    onStartDubRecording: () -> Unit,
    onStopDubRecording: () -> Unit,
    onMicPermissionDenied: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = StudioSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
    ) {
        AnimatedContent(
            targetState = Triple(dockLevel, activeVideoTool, activeAudioTool),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "BottomDockTransition"
        ) { (level, vTool, aTool) ->
            when (level) {
                DockLevel.ROOT -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RootDockButton(
                            modifier = Modifier.weight(1f),
                            title = "Video Edit",
                            subtitle = "Trim, Crop, Speed, Color & PIP",
                            icon = StudioIcons.VideoFilm,
                            accent = StudioCyan,
                            onClick = onOpenVideoEdit
                        )
                        RootDockButton(
                            modifier = Modifier.weight(1f),
                            title = "Audio Edit",
                            subtitle = "Tap/Hold Dub, Normal & Enhance DSP",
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
                            .padding(vertical = 14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(AudioTool.entries) { tool ->
                            ToolOptionTile(
                                title = tool.title,
                                icon = audioToolIcon(tool),
                                accent = StudioAmber,
                                onClick = { onSelectAudioTool(tool) }
                            )
                        }
                    }
                }

                DockLevel.TOOL_DETAIL -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (vTool != null) {
                            VideoToolDetailPanel(
                                tool = vTool,
                                state = project.editState,
                                onUpdateEdit = onUpdateEdit
                            )
                        } else if (aTool != null) {
                            AudioToolDetailPanel(
                                tool = aTool,
                                state = project.editState,
                                isRecordingDub = isRecordingDub,
                                onUpdateEdit = onUpdateEdit,
                                onToggleEnhanceEngine = onToggleEnhanceEngine,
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
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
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
            .width(88.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VideoToolDetailPanel(
    tool: VideoTool,
    state: EditSnapshot,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (tool) {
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

            VideoTool.CROP_RATIO -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("16:9", "9:16", "1:1", "4:5").forEach { ratio ->
                        ChoiceChipPill(
                            label = ratio,
                            selected = state.aspectRatio == ratio,
                            accent = StudioCyan,
                            onClick = { onUpdateEdit { it.copy(aspectRatio = ratio) } }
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
private fun EnhanceEngineHeaderBar(
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurfaceElevated)
            .border(
                1.dp,
                if (enabled) StudioAmber.copy(alpha = 0.5f) else StudioBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (enabled) "Enhance Audio Engine: ON" else "Normal Audio Mode (DSP OFF)",
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) StudioAmber else TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (enabled) "Studio Noise Gate, 5-Band EQ & Limiter active" else "Raw unedited microphone voice",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioBg,
                checkedTrackColor = StudioAmber,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = StudioSurfaceHighest
            )
        )
    }
}

@Composable
private fun AudioToolDetailPanel(
    tool: AudioTool,
    state: EditSnapshot,
    isRecordingDub: Boolean,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onToggleEnhanceEngine: () -> Unit,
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        EnhanceEngineHeaderBar(
            enabled = state.enhanceEngineEnabled,
            onToggle = onToggleEnhanceEngine
        )

        when (tool) {
            AudioTool.RECORD_DUB -> {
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
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecordingDub) StudioRose else StudioSurfaceHighest
                        )
                    ) {
                        Icon(
                            imageVector = StudioIcons.MicStudio,
                            contentDescription = "Tap Record",
                            tint = if (isRecordingDub) Color.White else StudioAmber,
                            modifier = Modifier.size(18.dp)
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
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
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
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRecordingDub) "Release to Sync" else "Hold to Dub",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isRecordingDub) Color.White else StudioBg,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            AudioTool.NOISE_REVERB -> {
                StudioSliderRow(
                    label = "Noise Gate (${(state.noiseGate * 100).roundToInt()}%)",
                    value = state.noiseGate,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(noiseGate = v, enhanceEngineEnabled = true) } }
                )
                StudioSliderRow(
                    label = "Room De-Reverb (${(state.deReverb * 100).roundToInt()}%)",
                    value = state.deReverb,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(deReverb = v, enhanceEngineEnabled = true) } }
                )
            }

            AudioTool.FIVE_BAND_EQ -> {
                StudioSliderRow(
                    label = "Sub & Bass Punch (${state.eqBass.roundToInt()} dB)",
                    value = state.eqBass,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(eqBass = v, enhanceEngineEnabled = true) } }
                )
                StudioSliderRow(
                    label = "Vocal Presence & Air (${state.eqPresence.roundToInt()} dB)",
                    value = state.eqPresence,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(eqPresence = v, eqAir = v, enhanceEngineEnabled = true) } }
                )
            }

            AudioTool.COMPRESSOR -> {
                StudioSliderRow(
                    label = "Studio Limiter & Punch (${(state.compressorDrive * 100).roundToInt()}%)",
                    value = state.compressorDrive,
                    range = 0f..1f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(compressorDrive = v, enhanceEngineEnabled = true) } }
                )
            }

            AudioTool.PITCH_FORMANT -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Studio Clean" to (0f to 0f),
                        "Anime Hero" to (2.5f to 0.2f),
                        "Deep Villain" to (-4.5f to -0.45f),
                        "Narrator Pro" to (-1.5f to -0.15f)
                    ).forEach { (preset, pf) ->
                        ChoiceChipPill(
                            label = preset,
                            selected = state.voicePreset == preset,
                            accent = StudioAmber,
                            onClick = {
                                onUpdateEdit {
                                    it.copy(
                                        enhanceEngineEnabled = true,
                                        voicePreset = preset,
                                        pitchSemitones = pf.first,
                                        formantShift = pf.second
                                    )
                                }
                            }
                        )
                    }
                }
                StudioSliderRow(
                    label = "Pitch Shift (${state.pitchSemitones.roundToInt()} st)",
                    value = state.pitchSemitones,
                    range = -12f..12f,
                    accent = StudioAmber,
                    onValueChange = { v -> onUpdateEdit { it.copy(pitchSemitones = v, voicePreset = "Custom", enhanceEngineEnabled = true) } }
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
            modifier = Modifier.height(32.dp),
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
            .padding(horizontal = 12.dp, vertical = 7.dp)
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

        // FORMAT SELECTOR (MP4 Video, Video to Audio WAV/M4A, or Studio Audio WAV/M4A)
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

        // Video Resolution & FPS controls only shown when exporting MP4 Video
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

private fun videoToolIcon(tool: VideoTool): ImageVector = when (tool) {
    VideoTool.TRIM_SPLIT -> StudioIcons.Scissors
    VideoTool.SPEED -> StudioIcons.SpeedGauge
    VideoTool.CROP_RATIO -> StudioIcons.CropFrame
    VideoTool.ROTATE_FLIP -> StudioIcons.RotateIcon
    VideoTool.COLOR_CLARITY -> StudioIcons.Sliders
    VideoTool.PIP_OVERLAY -> StudioIcons.LayersPip
    VideoTool.CAPTIONS -> StudioIcons.Subtitles
}

private fun audioToolIcon(tool: AudioTool): ImageVector = when (tool) {
    AudioTool.RECORD_DUB -> StudioIcons.MicStudio
    AudioTool.NOISE_REVERB -> StudioIcons.Waveform
    AudioTool.FIVE_BAND_EQ -> StudioIcons.Sliders
    AudioTool.COMPRESSOR -> StudioIcons.SpeedGauge
    AudioTool.PITCH_FORMANT -> StudioIcons.MicStudio
    AudioTool.AUTO_DUCKING -> StudioIcons.Waveform
}
