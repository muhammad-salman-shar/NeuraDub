package com.neurasamu.build.neura_dub.ui.screens

import com.neurasamu.build.neura_dub.model.AiProviderUiState
import com.neurasamu.build.neura_dub.model.McpAgentUiState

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
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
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
    val effectsApplyState: MakeEffectsUiState = MakeEffectsUiState(),
    val dockLevel: DockLevel,
    val activeVideoTool: VideoTool?,
    val activeAudioTool: AudioTool?,
    val showAddMusicSheet: Boolean,
    val editingAudioClipId: String?,
    val isSoloEditPlaying: Boolean,
    val soloEditTimeMs: Long,
    val applyFxToAllRecordings: Boolean,
    val micBoostDb: Float,
    val selectedVideoClipId: String?,
    val isVideoClipSelected: Boolean,
    val selectedAudioClipId: String?,
    val activeClipIndex: Int,
    val isPlayerReady: Boolean,
    val isDspCacheRendering: Boolean,
    val perfTelemetry: PerfTelemetryState,
    val isMicWarmed: Boolean,
    val recordTimerEnabled: Boolean,
    val muteOthersWhileRecording: Boolean,
    val globalSyncOffsetMs: Int,
    val liveRecording: LiveRecordingState,
    val sessionRecordedRangeMs: Pair<Long, Long>? = null,
    val countdownSeconds: Int,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val currentTimeMsState: StateFlow<Long>,
    val playbackController: VideoPlaybackController,
    val masterAudioEngine: MasterAudioMixerEngine,
    val isPlaying: Boolean,
    val isFullscreenPreview: Boolean,
    val isRecordingDub: Boolean,
    val liveMicAmplitude: Float,
    val showExitDialog: Boolean,
    val showExportSheet: Boolean,
    val exportSettings: ExportSettings,
    val statusBanner: String?,
    val canRevertBake: Boolean = false,
    val mcpAgentState: McpAgentUiState = McpAgentUiState(),
    val aiProviderState: AiProviderUiState = AiProviderUiState(),
    val virtualStorageMyCount: Int = 0,
    val virtualStorageRefCount: Int = 0
)

class EditorCoreCallbacks(
    val onApplyMakeEffects: (String) -> Unit = {},
    val onResetMakeEffects: () -> Unit = {},
    val onRevertLastBake: () -> Unit = {},
    val onSaveEffectsPreset: (String, String) -> Unit = { _, _ -> },
    val onDeleteEffectsPreset: (String) -> Unit = {},
    val onClearEffectsApplyState: () -> Unit = {},
    val onCancelBackgroundTask: () -> Unit = {},
    val onStartChunkedCutout: (Int, String, String?) -> Unit = { _, _, _ -> },
    val onStartSubjectMaskExtraction: (String, Long, Long, String?) -> Unit = { _, _, _, _ -> },
    val onSetVideoClipSmoothSlowMo: (Boolean) -> Unit = {},
    val onSetVideoClipStabilizeLevel: (String) -> Unit = {},
    val onRunAutoReframe: (String, Float) -> Unit = { _, _ -> },
    val onRunMotionTrack: (String, String, Float, Float, Long, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    val onSendMcpMessage: (String) -> Unit = {},
    val onStopMcpAgent: () -> Unit = {},
    val onClearMcpChat: () -> Unit = {},
    val onOpenMcpWorkspaceFromEditor: () -> Unit = {},
    val onAppendMultiMediaClips: (List<DeviceMediaItem>) -> Unit = {},
    val onSetPhotoDurationMs: (Long) -> Unit = {},
    val onLiveResizePhotoClip: (String, Long) -> Unit = { _, _ -> },
    val onApplyAllPhotoDurationMs: (Long) -> Unit = {},
    val onSetClipTransition: (Int, String, Long) -> Unit = { _, _, _ -> },
    val onApplyAllClipTransitions: (String, Long) -> Unit = { _, _ -> },
    val onExtractAudioFromExternalVideo: (Uri) -> Unit = {},
    val onTopLeftBackClick: () -> Unit,
    val onDockBackClick: () -> Unit,
    val onTogglePerfOverlay: () -> Unit,
    val onPerfTelemetryTick: (Long?, Long?, Int, Int, Float, Long) -> Unit,
    val onPlayerReadyChanged: (Boolean) -> Unit,
    val onTapVideoClip: (String) -> Unit,
    val onDeselectAllClips: () -> Unit,
    val onCommitTrimSnapshot: () -> Unit,
    val onLiveTrimVideoClip: (String, Float, Float, Long) -> Unit,
    val onToggleMuteActiveVideoClip: () -> Unit,
    val onAppendVideoClip: (Uri, String?, Long?) -> Unit,
    val onCloseAddMusicSheet: () -> Unit,
    val onBrowseMusicPicked: (Uri) -> Unit,
    val onUseMusicLibraryItem: (MusicLibraryItem) -> Unit,
    val onSelectAudioClip: (String?) -> Unit,
    val onLiveTrimAudioClipLeft: (String, Long, Float) -> Boolean,
    val onLiveTrimAudioClipRight: (String, Long, Float) -> Boolean,
    val onReorderVideoClips: (Int, Int) -> Unit = { _, _ -> },
    val onCommitReorderedVideoClips: (List<VideoClipItem>, String?) -> Unit = { _, _ -> },
    val onMoveAudioClipToTimeAndLane: (String, Long, Int, Float) -> Boolean,
    val onSetVideoClipVolume: (String, Float) -> Unit,
    val onExtractAudioFromVideoClip: (String) -> Unit,
    val onUpdateEditingAudioClipLive: ((AudioClipItem) -> AudioClipItem) -> Unit,
    val onToggleSoloEditPlayback: () -> Unit,
    val onSeekSoloEditTimeMs: (Long) -> Unit,
    val onConfirmAudioEditSheet: () -> Unit,
    val onDiscardAudioEditSheet: () -> Unit,
    val onSetApplyFxToAllRecordings: (Boolean) -> Unit,
    val onSetAudioClipVolumeLive: (Float, Boolean) -> Unit,
    val onSetAudioClipSpeed: (Float) -> Unit,
    val onSetAudioClipKeepPitch: (Boolean) -> Unit,
    val onSetVideoClipSpeed: (Float) -> Unit,
    val onSetVideoClipKeepPitch: (Boolean) -> Unit,
    val onApplyAudioPreset: (VoiceFxPreset) -> Unit,
    val onUpdateSelectedAudioEqBand: (Int, Float) -> Unit,
    val onResetSelectedAudioEq: () -> Unit
)

class EditorToolCallbacks(
    val onUpdateSelectedAudioPitch: (Float) -> Unit,
    val onUpdateSelectedAudioFx: ((ClipFxState) -> ClipFxState) -> Unit,
    val onSetMicBoostDb: (Float) -> Unit,
    val onToggleHitTestOverlay: () -> Unit,
    val onReportHitTestTarget: (String) -> Unit,
    val onOpenVideoEdit: () -> Unit,
    val onOpenAudioEdit: () -> Unit,
    val onSelectVideoTool: (VideoTool) -> Unit,
    val onSelectAudioTool: (AudioTool) -> Unit,
    val onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    val onSelectCanvasPreset: (String, String) -> Unit,
    val onUpdateCanvasTransform: (Float, Float, Float) -> Unit,
    val onSetCanvasZoom: (Float) -> Unit,
    val onResetCanvasFraming: () -> Unit,
    val onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit,
    val onToggleSelectedClipEnhanceEngine: () -> Unit,
    val onWarmUpMic: () -> Unit,
    val onReleaseMicWarmUp: () -> Unit,
    val onToggleRecordTimer: () -> Unit,
    val onSetMuteOthersWhileRecording: (Boolean) -> Unit,
    val onSetGlobalSyncOffsetMs: (Int) -> Unit,
    val onStartDubRecordingWithTimer: () -> Unit,
    val onStartDubRecordingImmediate: () -> Unit,
    val onCancelCountdown: () -> Unit,
    val onStopDubRecording: () -> Unit,
    val onResetDubRecording: () -> Unit = {},
    val onCancelDubRecordingAndClose: () -> Unit = {},
    val onConfirmToolEditSession: () -> Unit = {},
    val onCancelToolEditSession: () -> Unit = {},
    val onMicPermissionDenied: () -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onTogglePlay: () -> Unit,
    val onToggleFullscreen: () -> Unit,
    val onPausePlayback: () -> Unit,
    val onUserScrubTimeMs: (Long) -> Unit,
    val onAdvanceToClipIndex: (Int) -> Unit,
    val onFrameTimeUpdate: (Long) -> Unit,
    val onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    val onMediaPlaybackCompleted: () -> Unit,
    val onMediaPlayerError: (String) -> Unit,
    val onOpenExport: () -> Unit,
    val onCloseExport: () -> Unit,
    val onSetExportFormat: (ExportFormat) -> Unit,
    val onSetResolution: (Int) -> Unit,
    val onSetFps: (Int) -> Unit,
    val onStartExport: () -> Unit,
    val onDismissExitDialog: () -> Unit,
    val onSaveDraftAndExit: () -> Unit,
    val onDiscardAndExit: () -> Unit,
    val onAutoSaveBackground: () -> Unit
)
