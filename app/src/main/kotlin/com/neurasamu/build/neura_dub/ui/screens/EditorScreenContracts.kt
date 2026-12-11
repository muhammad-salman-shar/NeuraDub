package com.neurasamu.build.neura_dub.ui.screens

import com.neurasamu.build.neura_dub.ui.components.EffectsApplyStage
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import com.neurasamu.build.neura_dub.ui.components.StabilizerToolPanel
import com.neurasamu.build.neura_dub.ui.components.WatermarkEditorPanel
import com.neurasamu.build.neura_dub.ui.components.TextStyleEditorSheet
import com.neurasamu.build.neura_dub.ui.components.MakeEffectsUiState
import com.neurasamu.build.neura_dub.ui.components.MakeEffectsBottomSheetContent
import com.neurasamu.build.neura_dub.ui.components.AnimationActionToolbar
import com.neurasamu.build.neura_dub.ui.components.EffectsActionToolbar
import com.neurasamu.build.neura_dub.ui.components.CropToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.BackgroundToolPanel
import com.neurasamu.build.neura_dub.ui.components.MaskToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.InteractivePipStageOverlay
import com.neurasamu.build.neura_dub.ui.components.PipToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.keyframes.KeyframeStageOverlay
import com.neurasamu.build.neura_dub.ui.components.keyframes.KeyframeToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.keyframes.upsertCameraKeyframe
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.ui.components.computeCenteredCropForPreset
import com.neurasamu.build.neura_dub.ui.components.ManualAnimationStudioSheet
import com.neurasamu.build.neura_dub.ui.components.ManualAudioSfxSheet
import com.neurasamu.build.neura_dub.ui.components.ManualAudioSweepSheet
import com.neurasamu.build.neura_dub.ui.components.ManualCutoutSheet
import com.neurasamu.build.neura_dub.ui.components.ManualEffectsShaderSheet
import com.neurasamu.build.neura_dub.ui.components.EffectsStageOverlay
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.ui.components.TextStageOverlay
import com.neurasamu.build.neura_dub.ui.components.TextActionToolbar
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.media.TextTimelineEngine
import com.neurasamu.build.neura_dub.ui.components.SaMuDubWatermarkOverlay
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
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
import androidx.compose.material3.LinearProgressIndicator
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
import com.neurasamu.build.neura_dub.ui.components.VideoFilterBottomScreen
import com.neurasamu.build.neura_dub.ui.components.BottomToolActionHeader
import com.neurasamu.build.neura_dub.ui.components.AudioClipEditBottomScreen
import com.neurasamu.build.neura_dub.model.ClipKind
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neurasamu.build.neura_dub.audio.MasterAudioMixerEngine
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.LiveRecordingState
import com.neurasamu.build.neura_dub.model.MusicLibraryItem
import com.neurasamu.build.neura_dub.model.PerfTelemetryState
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VideoTool
import com.neurasamu.build.neura_dub.ui.components.AddMusicBottomSheet
import com.neurasamu.build.neura_dub.ui.components.PhotoDurationPanel
import com.neurasamu.build.neura_dub.ui.components.ClipTransitionSheetContent
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.ui.components.AudioEditSheet
import com.neurasamu.build.neura_dub.ui.components.ClipVolumeBottomSheet
import com.neurasamu.build.neura_dub.ui.components.ClipSpeedBottomSheet
import com.neurasamu.build.neura_dub.ui.components.AudioEqFxPanel
import com.neurasamu.build.neura_dub.audio.VoiceFxPreset
import com.neurasamu.build.neura_dub.audio.ClipFxState
import com.neurasamu.build.neura_dub.audio.AudioTimelineEngine
import com.neurasamu.build.neura_dub.ui.components.CanvasToolPanel
import com.neurasamu.build.neura_dub.ui.components.InAppMediaPickerWindow
import com.neurasamu.build.neura_dub.ui.components.InShotCenterTimeline
import com.neurasamu.build.neura_dub.ui.components.RecordBoothPanel
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.components.StudioPerfOverlay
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

class EditorUiState(
    val project: StudioProject,
    val musicLibrary: List<MusicLibraryItem>,
    val savedEffectsPresets: List<SavedEffectsPreset> = emptyList(),
    val effectsApplyState: MakeEffectsUiState = MakeEffectsUiState()
)

class EditorCoreCallbacks(

)

class EditorToolCallbacks(
    val onApplyMakeEffects: (String) -> Unit = {},
    onResetMakeEffects: () -> Unit = {},
    onSaveEffectsPreset: (String, String) -> Unit = { _, _ -> },
    onDeleteEffectsPreset: (String) -> Unit = {},
    onClearEffectsApplyState: () -> Unit = {},
    onCancelBackgroundTask: () -> Unit = {},
    onSetVideoClipSmoothSlowMo: (Boolean) -> Unit = {},
    onSetVideoClipStabilizeLevel: (String) -> Unit = {},
    onAppendMultiMediaClips: (List<DeviceMediaItem>) -> Unit = {},
    onSetPhotoDurationMs: (Long) -> Unit = {},
    onLiveResizePhotoClip: (String, Long) -> Unit = { _, _ -> },
    onApplyAllPhotoDurationMs: (Long) -> Unit = {},
    onSetClipTransition: (Int, String, Long) -> Unit = { _, _, _ -> },
    onApplyAllClipTransitions: (String, Long) -> Unit = { _, _ -> },
    onExtractAudioFromExternalVideo: (Uri) -> Unit = {},
    dockLevel: DockLevel,
    activeVideoTool: VideoTool?,
    activeAudioTool: AudioTool?,
    showAddMusicSheet: Boolean,
    editingAudioClipId: String?,
    isSoloEditPlaying: Boolean,
    soloEditTimeMs: Long,
    applyFxToAllRecordings: Boolean,
    micBoostDb: Float,
    selectedVideoClipId: String?,
    isVideoClipSelected: Boolean,
    selectedAudioClipId: String?,
    activeClipIndex: Int,
    isPlayerReady: Boolean,
    isDspCacheRendering: Boolean,
    perfTelemetry: PerfTelemetryState,
    isMicWarmed: Boolean,
    recordTimerEnabled: Boolean,
    muteOthersWhileRecording: Boolean,
    globalSyncOffsetMs: Int,
    liveRecording: LiveRecordingState,
    sessionRecordedRangeMs: Pair<Long, Long>? = null,
    countdownSeconds: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    currentTimeMsState: StateFlow<Long>,
    playbackController: VideoPlaybackController,
    masterAudioEngine: MasterAudioMixerEngine,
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
    onTogglePerfOverlay: () -> Unit,
    onPerfTelemetryTick: (Long?, Long?, Int, Int, Float, Long) -> Unit,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onTapVideoClip: (String) -> Unit,
    onDeselectAllClips: () -> Unit,
    onCommitTrimSnapshot: () -> Unit,
    onLiveTrimVideoClip: (String, Float, Float, Long) -> Unit,
    onToggleMuteActiveVideoClip: () -> Unit,
    onAppendVideoClip: (Uri, String?, Long?) -> Unit,
    onCloseAddMusicSheet: () -> Unit,
    onBrowseMusicPicked: (Uri) -> Unit,
    onUseMusicLibraryItem: (MusicLibraryItem) -> Unit,
    onSelectAudioClip: (String?) -> Unit,
    onLiveTrimAudioClipLeft: (String, Long, Float) -> Boolean,
    onLiveTrimAudioClipRight: (String, Long, Float) -> Boolean,
    onReorderVideoClips: (Int, Int) -> Unit = { _, _ -> },
    onMoveAudioClipToTimeAndLane: (String, Long, Int, Float) -> Boolean,
    onSetVideoClipVolume: (String, Float) -> Unit,
    onExtractAudioFromVideoClip: (String) -> Unit,
    onUpdateEditingAudioClipLive: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onToggleSoloEditPlayback: () -> Unit,
    onSeekSoloEditTimeMs: (Long) -> Unit,
    onConfirmAudioEditSheet: () -> Unit,
    onDiscardAudioEditSheet: () -> Unit,
    onSetApplyFxToAllRecordings: (Boolean) -> Unit,
    onSetAudioClipVolumeLive: (Float, Boolean) -> Unit,
    onSetAudioClipSpeed: (Float) -> Unit,
    onSetAudioClipKeepPitch: (Boolean) -> Unit,
    onSetVideoClipSpeed: (Float) -> Unit,
    onSetVideoClipKeepPitch: (Boolean) -> Unit,
    onApplyAudioPreset: (VoiceFxPreset) -> Unit,
    onUpdateSelectedAudioEqBand: (Int, Float) -> Unit,
    onResetSelectedAudioEq: () -> Unit,
    onUpdateSelectedAudioPitch: (Float) -> Unit,
    onUpdateSelectedAudioFx: ((ClipFxState) -> ClipFxState) -> Unit,
    onSetMicBoostDb: (Float) -> Unit,
    onToggleHitTestOverlay: () -> Unit,
    onReportHitTestTarget: (String) -> Unit,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectCanvasPreset: (String, String) -> Unit,
    onUpdateCanvasTransform: (Float, Float, Float) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    onToggleSelectedClipEnhanceEngine: () -> Unit,
    onWarmUpMic: () -> Unit,
    onReleaseMicWarmUp: () -> Unit,
    onToggleRecordTimer: () -> Unit,
    onSetMuteOthersWhileRecording: (Boolean) -> Unit,
    onSetGlobalSyncOffsetMs: (Int) -> Unit,
    onStartDubRecordingWithTimer: () -> Unit,
    onStartDubRecordingImmediate: () -> Unit,
    onCancelCountdown: () -> Unit,
    onStopDubRecording: () -> Unit,
    onResetDubRecording: () -> Unit = {},
    onCancelDubRecordingAndClose: () -> Unit = {},
    onConfirmToolEditSession: () -> Unit = {},
    onCancelToolEditSession: () -> Unit = {},
    onMicPermissionDenied: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPausePlayback: () -> Unit,
    onUserScrubTimeMs: (Long) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onMediaPlaybackCompleted: () -> Unit,
    onMediaPlayerError: (String) -> Unit,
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
)
