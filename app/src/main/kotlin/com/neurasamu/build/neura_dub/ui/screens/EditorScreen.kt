package com.neurasamu.build.neura_dub.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import com.neurasamu.build.neura_dub.ui.components.InteractiveCropBoxOverlay
import com.neurasamu.build.neura_dub.ui.components.InteractiveMaskStageOverlay

import com.neurasamu.build.neura_dub.media.PipLayerRenderer

import androidx.compose.runtime.rememberUpdatedState

import com.neurasamu.build.neura_dub.ui.components.StripLaneCollisionEngine

import com.neurasamu.build.neura_dub.ui.components.MotionTrackStageOverlay
import com.neurasamu.build.neura_dub.ui.components.MotionTrackToolPanel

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
import com.neurasamu.build.neura_dub.ui.components.MultiTrackStageBridge
import com.neurasamu.build.neura_dub.ui.components.MultiTrackStageOverlay
import com.neurasamu.build.neura_dub.ui.components.WatermarkEditorPanel
import com.neurasamu.build.neura_dub.ui.components.TextAiCreateAnimSheet
import com.neurasamu.build.neura_dub.ui.components.TextAiCreateStyleSheet
import com.neurasamu.build.neura_dub.ui.components.VideoStageColorEyedropperOverlay
import com.neurasamu.build.neura_dub.ui.components.TextStyleEditorSheet
import com.neurasamu.build.neura_dub.ui.components.MakeEffectsUiState
import com.neurasamu.build.neura_dub.ui.components.MakeEffectsBottomSheetContent
import com.neurasamu.build.neura_dub.ui.components.AnimationActionToolbar
import androidx.compose.runtime.mutableIntStateOf
import com.neurasamu.build.neura_dub.ui.components.AdjustActionToolbar
import com.neurasamu.build.neura_dub.ui.components.EffectsActionToolbar
import com.neurasamu.build.neura_dub.ui.components.ProColorAdjustBottomScreen
import com.neurasamu.build.neura_dub.ui.components.CropToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.BackgroundToolPanel
import com.neurasamu.build.neura_dub.ui.components.MaskToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.InteractivePipStageOverlay
import com.neurasamu.build.neura_dub.ui.components.PipToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.keyframes.KeyframeStageOverlay
import com.neurasamu.build.neura_dub.ui.components.keyframes.KeyframeToolBottomPanel
import com.neurasamu.build.neura_dub.ui.components.keyframes.upsertCameraKeyframe
import com.neurasamu.build.neura_dub.ui.components.keyframes.ContextKeyframeRouter
import com.neurasamu.build.neura_dub.ui.components.keyframes.ContextKeyframeState
import com.neurasamu.build.neura_dub.ui.components.keyframes.SmartTransportKeyframeControls
import com.neurasamu.build.neura_dub.ui.components.multitrack.CurveGraphEditorSheet
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.ui.components.computeCenteredCropForPreset
import com.neurasamu.build.neura_dub.ui.components.ManualAnimationStudioSheet
import com.neurasamu.build.neura_dub.ui.components.ManualAudioSfxSheet
import com.neurasamu.build.neura_dub.ui.components.ManualAudioSweepSheet
import com.neurasamu.build.neura_dub.ui.components.ManualCutoutSheet
import com.neurasamu.build.neura_dub.ui.components.ChromaKeyReticleStageOverlay
import com.neurasamu.build.neura_dub.ui.components.ManualEffectsShaderSheet
import com.neurasamu.build.neura_dub.ui.components.EffectsStageOverlay
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.ui.components.TextStageOverlay
import com.neurasamu.build.neura_dub.ui.components.TextActionToolbar
import com.neurasamu.build.neura_dub.media.StickyClipRenderer
import com.neurasamu.build.neura_dub.media.StickyTimelineEngine
import com.neurasamu.build.neura_dub.model.StickyClipItem
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.ui.components.StickyActionToolbar
import com.neurasamu.build.neura_dub.ui.components.StickyEditorPanel
import com.neurasamu.build.neura_dub.ui.components.StickyStageOverlay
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.neurasamu.build.neura_dub.media.GpuBlendModeEngine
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
import com.neurasamu.build.neura_dub.ui.components.CameraToolPanel
import com.neurasamu.build.neura_dub.ui.components.CameraStageOverlay
import com.neurasamu.build.neura_dub.media.AiProjectInspector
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
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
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
    uiState: EditorUiState,
    coreCallbacks: EditorCoreCallbacks,
    toolCallbacks: EditorToolCallbacks
) {
    with(uiState) {
        val activeVideoTool = uiState.activeVideoTool
        val activeAudioTool = uiState.activeAudioTool
        val editingAudioClipId = uiState.editingAudioClipId
        val selectedVideoClipId = uiState.selectedVideoClipId
        val selectedAudioClipId = uiState.selectedAudioClipId
        val sessionRecordedRangeMs = uiState.sessionRecordedRangeMs
        val statusBanner = uiState.statusBanner
        with(coreCallbacks) {
            with(toolCallbacks) {

    val context = LocalContext.current
    val editorScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showJoinVideoPicker by remember { mutableStateOf(false) }
    var showExtractVideoPicker by remember { mutableStateOf(false) }
    var showPipMediaPicker by remember { mutableStateOf(false) }
    var pipPickerReplaceMode by remember { mutableStateOf(false) }
    var pipSubToolOwnerId by remember { mutableStateOf<String?>(null) }
    var pipSubToolReturnSnapshot by remember { mutableStateOf<EditSnapshot?>(null) }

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
        if (showJoinVideoPicker) {
            showJoinVideoPicker = false
        } else if (showExtractVideoPicker) {
            showExtractVideoPicker = false
        } else if (showPipMediaPicker) {
            showPipMediaPicker = false
        } else if (pipSubToolOwnerId != null) {
            val returnSnap = pipSubToolReturnSnapshot
            if (returnSnap != null) onUpdateEdit { returnSnap }
            pipSubToolOwnerId = null
            pipSubToolReturnSnapshot = null
            onSelectVideoTool(VideoTool.PIP)
        } else {
            onDockBackClick()
        }
    }

    if (showJoinVideoPicker) {
        InAppMediaPickerWindow(
            isVideoMode = true,
            title = "Add Videos & Photos",
            showRecordVoiceButton = false,
            allowMultiSelect = true,
            confirmButtonLabel = "Add",
            onDismiss = { showJoinVideoPicker = false },
            onMediaSelected = { item ->
                showJoinVideoPicker = false
                onAppendMultiMediaClips(listOf(item))
            },
            onMultiMediaSelected = { items ->
                showJoinVideoPicker = false
                onAppendMultiMediaClips(items)
            },
            onRecordVoiceClick = {}
        )
        return
    }

    if (showExtractVideoPicker) {
        InAppMediaPickerWindow(
            isVideoMode = true,
            title = "Extract Audio from Video",
            showRecordVoiceButton = false,
            allowMultiSelect = false,
            videosOnly = true,
            confirmButtonLabel = "Extract",
            onDismiss = { showExtractVideoPicker = false },
            onMediaSelected = { item ->
                showExtractVideoPicker = false
                onExtractAudioFromExternalVideo(item.uri)
            },
            onRecordVoiceClick = {}
        )
        return
    }

    val totalProjectDurMs = project.effectiveTotalDurationMs()
    val effectiveClips = project.effectiveVideoClips()
    val activeVideoClip = effectiveClips.find { it.id == selectedVideoClipId } ?: effectiveClips.firstOrNull()

    // Per-clip LRU-cached thumbnail extraction (each clip owns its own frames — Clip 2 never clones Clip 1!)
    var clipFilmstrips by remember { mutableStateOf<Map<String, List<Bitmap>>>(emptyMap()) }
    var filmstripThumbs by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var lastFilmstripKey by remember { mutableStateOf("") }
    val uniqueSourceKey = effectiveClips.joinToString("|") {
        "${it.id}:${it.playbackSourceString() ?: it.uriString}:${it.isPhoto}:${it.durationMs}:${(it.trimStartRatio * 100).toInt()}:${(it.trimEndRatio * 100).toInt()}"
    }
    LaunchedEffect(uniqueSourceKey, isRecordingDub) {
        if (!isRecordingDub && uniqueSourceKey.isNotBlank() && uniqueSourceKey != lastFilmstripKey) {
            val extractedMap = withContext(Dispatchers.IO) {
                MediaMetadataHelper.extractPerClipFilmstrips(context, effectiveClips)
            }
            if (extractedMap.isNotEmpty()) {
                clipFilmstrips = extractedMap
                filmstripThumbs = effectiveClips.flatMap { c -> extractedMap[c.id].orEmpty() }
                lastFilmstripKey = uniqueSourceKey
            }
        }
    }

    val isAudioSection = (dockLevel == DockLevel.AUDIO_TOOLS) ||
        (dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool != null)
    val selectedAudioClip = project.editState.audioClips.find { it.id == selectedAudioClipId }

    val canPlayNow = perfTelemetry.isProxyReady && isPlayerReady && !isDspCacheRendering
    var isCompareOriginalHeld by remember { mutableStateOf(false) }
    var isWatermarkEditorOpen by remember { mutableStateOf(false) }
    var activeTransitionDotIndex by remember { mutableStateOf<Int?>(null) }
    val isFilterAdjustMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.FILTER
    val isCanvasToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CANVAS
    val isCameraToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CAMERA
    val isCutoutToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CUTOUT
    val isCropToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CROP
    val isMaskToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.MASK
    val isBgToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.BACKGROUND
    val isPipToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.PIP
    val isKeyframeToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.KEYFRAME
    val isTrackToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.TRACK
    var trackSeedX by remember { mutableStateOf(0.5f) }
    var trackSeedY by remember { mutableStateOf(0.45f) }
    var isMainChromaReticleActive by remember { mutableStateOf(false) }
    var isPipChromaReticleActive by remember { mutableStateOf(false) }
    val videoToolsListState = rememberLazyListState()
    val audioToolsListState = rememberLazyListState()
    var selectedKeyframeId by remember { mutableStateOf<String?>(null) }
    var isInlineCurveGraphOpen by remember { mutableStateOf(false) }
    var selectedPipClipId by remember { mutableStateOf<String?>(null) }

    if (showPipMediaPicker) {
        val pipPickerContext = LocalContext.current
        val projDurForPip = project.effectiveTotalDurationMs().coerceAtLeast(1000L)
        InAppMediaPickerWindow(
            isVideoMode = true,
            title = if (pipPickerReplaceMode) "Replace PIP Media" else "Add PIP Video or Photo",
            showRecordVoiceButton = false,
            allowMultiSelect = false,
            confirmButtonLabel = if (pipPickerReplaceMode) "Replace" else "Add PIP",
            onDismiss = { showPipMediaPicker = false },
            onMediaSelected = { item ->
                val isReplace = pipPickerReplaceMode
                showPipMediaPicker = false
                editorScope.launch {
                    val imported = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        PipLayerRenderer.importPipMedia(pipPickerContext, item.uri)
                    }
                    if (imported != null) {
                        val aspect = (imported.width.toFloat() / imported.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 3.5f)
                        if (isReplace && selectedPipClipId != null) {
                            val targetId = selectedPipClipId
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { c ->
                                    if (c.id == targetId) {
                                        c.copy(
                                            uriString = imported.localPathOrUri,
                                            isPhoto = imported.isPhoto,
                                            label = imported.label,
                                            aspectRatio = aspect,
                                            sourceDurationMs = imported.durationMs,
                                            cutoutPath = null
                                        )
                                    } else c
                                })
                            }
                        } else {
                            val start = currentTimeMsState.value.coerceIn(0L, (projDurForPip - 300L).coerceAtLeast(0L))
                            val dur = imported.durationMs.coerceIn(500L, (projDurForPip - start).coerceAtLeast(500L))
                            val newId = "pip_${java.util.UUID.randomUUID().toString().take(8)}"
                            onUpdateEdit { s ->
                                val spans = s.pipClips.map {
                                    StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex)
                                }
                                val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, start, dur) ?: 0
                                val newPip = PipClipItem(
                                    id = newId,
                                    uriString = imported.localPathOrUri,
                                    isPhoto = imported.isPhoto,
                                    label = imported.label,
                                    startTimeMs = start,
                                    durationMs = dur,
                                    sourceDurationMs = imported.durationMs,
                                    aspectRatio = aspect,
                                    laneIndex = freeLane
                                )
                                s.copy(pipClips = s.pipClips + newPip)
                            }
                            selectedPipClipId = newId
                        }
                    }
                }
            },
            onRecordVoiceClick = {}
        )
        return
    }

    var selectedMultiTrackClipId by remember { mutableStateOf<String?>(null) }
    var isMultiTrackMaskEdit by remember { mutableStateOf(false) }
    var pipEditOpenTrigger by remember { mutableStateOf(0) }
    val isTextToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.TEXT
    var selectedTextClipId by remember { mutableStateOf<String?>(null) }
    val isStickyToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.STICKY
    var selectedStickyClipId by remember { mutableStateOf<String?>(null) }
    var isStickyEditorOpen by remember { mutableStateOf(false) }
    var stickyEditorInitialTab by remember { mutableIntStateOf(0) }
    var stickyImportAsSelfieAvatar by remember { mutableStateOf(false) }
    val stickyScope = rememberCoroutineScope()
    val stickyFilePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val asAvatar = stickyImportAsSelfieAvatar
            stickyScope.launch {
                val res = withContext(Dispatchers.IO) {
                    StickyClipRenderer.importStickerFileFromUri(context, uri, asSelfieAvatar = asAvatar)
                }
                if (res != null) {
                    val (kind, path) = res
                    val created = StickyTimelineEngine.createNewStickyClip(
                        existing = project.editState.stickyClips,
                        playheadMs = currentTimeMsState.value,
                        totalDurationMs = totalProjectDurMs,
                        kind = kind,
                        label = if (asAvatar) "Selfie Avatar" else if (kind == "gif") "Animated GIF" else "Sticker",
                        filePath = path,
                        loopAnim = if (kind == "gif") "none" else "pulse"
                    )
                    onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips + created) }
                    selectedStickyClipId = created.id
                }
            }
        }
    }
    var selectedMaskLayerId by remember { mutableStateOf<String?>(null) }
    var isTextStyleEditorOpen by remember { mutableStateOf(false) }
    var isTextCreateStyleOpen by remember { mutableStateOf(false) }
    var isTextCreateAnimOpen by remember { mutableStateOf(false) }
    var textColorPickerTarget by remember { mutableStateOf<String?>(null) } // "text" | "border" | "label" 
    val isAnimToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.ANIMATION
    var selectedAnimClipId by remember { mutableStateOf<String?>(null) }
    var isAnimPickerOpen by remember { mutableStateOf(false) }
    var isAnimDirectEditOpen by remember { mutableStateOf(false) }
    val isEffectToolMode = dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.EFFECTS
    var selectedEffectClipId by remember { mutableStateOf<String?>(null) }
    var isEffectPickerOpen by remember { mutableStateOf(false) }
    var isEffectDirectEditOpen by remember { mutableStateOf(false) }
    var selectedAdjustLayerId by remember { mutableStateOf<String?>(null) }
    var isAdjustEditorOpen by remember { mutableStateOf(false) }
    var adjustEditBackup by remember { mutableStateOf<com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer?>(null) }
    var adjustWasAutoCreated by remember { mutableStateOf(false) }
    var selectedHslChannel by remember { mutableIntStateOf(0) }
    var isHslColorPickerActive by remember { mutableStateOf(false) }
    var hslSampledColorHex by remember { mutableStateOf<Long?>(null) }

    val activePipSubToolId = pipSubToolOwnerId?.takeIf { pid ->
        dockLevel == DockLevel.TOOL_DETAIL &&
            activeVideoTool in setOf(
                VideoTool.FILTER,
                VideoTool.ANIMATION,
                VideoTool.EFFECTS,
                VideoTool.CROP,
                VideoTool.MASK,
                VideoTool.CUTOUT,
                VideoTool.TEXT,
                VideoTool.DURATION,
                VideoTool.SPEED,
                VideoTool.CAMERA
            ) &&
            project.editState.pipClips.any { it.id == pid }
    }
    val activePipSubToolTarget = activePipSubToolId?.let { pid ->
        project.editState.pipClips.find { it.id == pid }
    }
    val (pipAwareProject, pipAwareOnUpdate) = withPipEffectsProxy(project, activePipSubToolId, onUpdateEdit)

    fun enterPipSubTool(tool: VideoTool) {
        val owner = selectedPipClipId ?: project.editState.pipClips.lastOrNull()?.id ?: return
        pipSubToolOwnerId = owner
        pipSubToolReturnSnapshot = project.editState
        selectedPipClipId = owner
        onSelectVideoTool(tool)
    }

    fun finishPipSubToolOrMain(confirm: Boolean) {
        val owner = pipSubToolOwnerId
        if (owner != null) {
            if (!confirm) {
                val snapBack = pipSubToolReturnSnapshot
                if (snapBack != null) onUpdateEdit { snapBack }
            }
            pipSubToolOwnerId = null
            pipSubToolReturnSnapshot = null
            selectedPipClipId = owner
            onSelectVideoTool(VideoTool.PIP)
        } else if (confirm) {
            onConfirmToolEditSession()
        } else {
            onCancelToolEditSession()
        }
    }

    LaunchedEffect(activeVideoTool, dockLevel) {
        if (dockLevel != DockLevel.TOOL_DETAIL || activeVideoTool == null) {
            pipSubToolOwnerId = null
            pipSubToolReturnSnapshot = null
        }
    }

    LaunchedEffect(isFilterAdjustMode, activePipSubToolId) {
        if (!isFilterAdjustMode) {
            isCompareOriginalHeld = false
            isAdjustEditorOpen = false
            isHslColorPickerActive = false
            adjustEditBackup = null
            adjustWasAutoCreated = false
            selectedAdjustLayerId = null
        } else {
            val targetPip = activePipSubToolTarget
            val existing = pipAwareProject.editState.activeEffectsPlan?.adjustmentLayers.orEmpty()
            if (existing.isEmpty()) {
                val newId = "adj_${java.util.UUID.randomUUID().toString().take(8)}"
                val startMs = targetPip?.startTimeMs ?: 0L
                val durMs = (targetPip?.durationMs ?: totalProjectDurMs).coerceAtLeast(1000L)
                val newLayer = com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer(
                    id = newId,
                    startMs = startMs,
                    durationMs = durMs,
                    label = "Adjust 1"
                )
                pipAwareOnUpdate { s ->
                    val plan = s.activeEffectsPlan
                        ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "Color Grade")
                    s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers + newLayer))
                }
                selectedAdjustLayerId = newId
                adjustEditBackup = null
                adjustWasAutoCreated = true
                isAdjustEditorOpen = true
            } else {
                val tNow = currentTimeMsState.value
                val atPlayhead = existing.firstOrNull { tNow in it.startMs..(it.startMs + it.durationMs) } ?: existing.first()
                selectedAdjustLayerId = atPlayhead.id
                isAdjustEditorOpen = false
            }
        }
    }
    LaunchedEffect(isTextToolMode) {
        if (!isTextToolMode) {
            isTextStyleEditorOpen = false
            isTextCreateStyleOpen = false
            isTextCreateAnimOpen = false
            textColorPickerTarget = null
            selectedTextClipId = null
        } else if (selectedTextClipId == null) {
            selectedTextClipId = project.editState.textClips.firstOrNull()?.id
        }
    }
    LaunchedEffect(isAnimToolMode, activePipSubToolId) {
        if (!isAnimToolMode) {
            isAnimPickerOpen = false
            isAnimDirectEditOpen = false
            selectedAnimClipId = null
        } else if (selectedAnimClipId == null) {
            selectedAnimClipId = pipAwareProject.editState.activeEffectsPlan?.comboAnimations?.firstOrNull()?.id
        }
    }
    LaunchedEffect(isKeyframeToolMode) {
        if (!isKeyframeToolMode) selectedKeyframeId = null
    }
    LaunchedEffect(isCutoutToolMode) {
        if (!isCutoutToolMode) isMainChromaReticleActive = false
    }
    LaunchedEffect(isPipToolMode, activePipSubToolId) {
        if (!isPipToolMode) {
            if (activePipSubToolId == null) {
                selectedPipClipId = null
            }
            isPipChromaReticleActive = false
        } else if (selectedPipClipId == null) {
            selectedPipClipId = project.editState.pipClips.firstOrNull()?.id
        }
    }
    LaunchedEffect(isEffectToolMode, activePipSubToolId) {
        if (!isEffectToolMode) {
            isEffectPickerOpen = false
            isEffectDirectEditOpen = false
            selectedEffectClipId = null
        } else if (selectedEffectClipId == null) {
            selectedEffectClipId = pipAwareProject.editState.activeEffectsPlan?.visualEffects?.firstOrNull()?.id
        }
    }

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
                watermarkEditorOpen = isWatermarkEditorOpen,
                watermarkEnabled = project.editState.watermarkEnabled,
                onBackClick = onTopLeftBackClick,
                onToggleWatermarkEditor = { isWatermarkEditorOpen = !isWatermarkEditorOpen },
                onExportClick = onOpenExport
            )
        }

        // Status feedback moved to bottom toast & left transport progress pill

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
                masterAudioEngine = masterAudioEngine,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                isDspCacheRendering = isDspCacheRendering,
                perfTelemetry = perfTelemetry,
                countdownSeconds = countdownSeconds,
                isVideoClipSelected = isVideoClipSelected,
                isCanvasToolActive = (dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.CANVAS),
                isCameraToolActive = isCameraToolMode,
                isTrackToolMode = isTrackToolMode,
                trackSeedX = trackSeedX,
                trackSeedY = trackSeedY,
                onUpdateTrackSeed = { nx, ny -> trackSeedX = nx; trackSeedY = ny },
                isCropToolActive = isCropToolMode && activePipSubToolTarget == null,
                onUpdateCrop = { l, t, r, b ->
                    onUpdateEdit { s -> s.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b) }
                },
                activePipCropTarget = if (isCropToolMode) activePipSubToolTarget else null,
                onUpdatePipCrop = { pid, l, t, r, b ->
                    onUpdateEdit { s ->
                        s.copy(pipClips = s.pipClips.map { pc ->
                            if (pc.id == pid) pc.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b) else pc
                        })
                    }
                },
                isMaskToolActive = isMaskToolMode && activePipSubToolTarget == null,
                selectedMaskLayerId = selectedMaskLayerId,
                activePipMaskTarget = if (isMaskToolMode) activePipSubToolTarget else null,
                editingPipBadgeLabel = activePipSubToolTarget?.label,
                isPipToolMode = isPipToolMode,
                isKeyframeToolMode = isKeyframeToolMode || (
                    (isVideoClipSelected || isCanvasToolMode || isCameraToolMode) &&
                    !isTextToolMode && !isStickyToolMode && !isMaskToolMode && !isPipToolMode && !isCropToolMode && !isCutoutToolMode && !isAudioSection &&
                    project.editState.activeEffectsPlan?.cameraKeyframes?.isNotEmpty() == true
                ),
                isMainChromaReticleActive = isCutoutToolMode && activePipSubToolTarget == null && isMainChromaReticleActive,
                onMainChromaColorSampled = { pickedHex ->
                    val targetId = activeVideoClip?.id ?: project.effectiveVideoClips().firstOrNull()?.id
                    if (targetId != null) {
                        onUpdateEdit { s ->
                            val list = if (s.videoClips.isNotEmpty()) s.videoClips else project.effectiveVideoClips()
                            s.copy(videoClips = list.map { c ->
                                if (c.id == targetId) c.copy(chromaKeyEnabled = true, chromaKeyColorHex = pickedHex) else c
                            })
                        }
                    }
                },
                onDismissMainChromaReticle = { isMainChromaReticleActive = false },
                isPipChromaReticleActive = ((isPipToolMode || (isCutoutToolMode && activePipSubToolTarget != null)) && isPipChromaReticleActive && (activePipSubToolId ?: selectedPipClipId) != null),
                onPipChromaColorSampled = { pickedHex ->
                    val pid = selectedPipClipId ?: return@StudioStagePreview
                    onUpdateEdit { s ->
                        s.copy(pipClips = s.pipClips.map { pc ->
                            if (pc.id == pid) pc.copy(chromaKeyEnabled = true, chromaKeyColorHex = pickedHex) else pc
                        })
                    }
                },
                onDismissPipChromaReticle = { isPipChromaReticleActive = false },
                onUpsertKeyframeTransform = { timeMs, scaleMul, dPanX, dPanY, dRot ->
                    var newId: String? = null
                    onUpdateEdit { s ->
                        val (nextSnap, id) = upsertCameraKeyframe(s, timeMs) { k ->
                            var nx = (k.panX + dPanX).coerceIn(-0.6f, 0.6f)
                            var ny = (k.panY + dPanY).coerceIn(-0.6f, 0.6f)
                            if (kotlin.math.abs(nx) < 0.015f) nx = 0f
                            if (kotlin.math.abs(ny) < 0.015f) ny = 0f
                            var nr = (k.rotationDeg + dRot) % 360f
                            if (kotlin.math.abs(nr) < 2.5f) nr = 0f
                            k.copy(
                                scale = (k.scale * scaleMul).coerceIn(0.5f, 3.0f),
                                panX = nx,
                                panY = ny,
                                rotationDeg = nr
                            )
                        }
                        newId = id
                        nextSnap
                    }
                    if (newId != null) selectedKeyframeId = newId
                },
                selectedPipClipId = selectedPipClipId,
                onSelectPipClip = { id -> selectedPipClipId = id },
                onOpenPipEdit = { pipEditOpenTrigger += 1 },
                onDeletePipClip = { id ->
                    onUpdateEdit { s -> s.copy(pipClips = s.pipClips.filterNot { it.id == id }) }
                    if (selectedPipClipId == id) selectedPipClipId = null
                },
                onUpdatePipClip = { id, transform ->
                    val tMs = currentTimeMsState.value
                    onUpdateEdit { s ->
                        s.copy(pipClips = s.pipClips.map { pc ->
                            if (pc.id == id) {
                                val resolved = UniversalKeyframeEngine.resolvePipClipAt(pc, tMs)
                                val after = transform(resolved)
                                ContextKeyframeRouter.autoRecordPipChange(pc, resolved, after, tMs)
                            } else pc
                        })
                    }
                },
                onUpdateMask = { transform ->
                    val tMs = currentTimeMsState.value
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        if (plan.maskLayers.isEmpty()) return@pipAwareOnUpdate s
                        val rawMask = plan.maskLayers.find { it.id == selectedMaskLayerId } ?: plan.maskLayers.last()
                        val resolved = UniversalKeyframeEngine.resolveMaskAt(rawMask, tMs)
                        val after = transform(resolved)
                        val recorded = ContextKeyframeRouter.autoRecordMaskChange(rawMask, resolved, after, tMs)
                        val updated = plan.maskLayers.map { if (it.id == rawMask.id) recorded else it }
                        s.copy(activeEffectsPlan = plan.copy(maskLayers = updated))
                    }
                },
                bypassColorAdjust = isCompareOriginalHeld,
                isTextToolMode = isTextToolMode,
                selectedTextClipId = selectedTextClipId,
                onSelectTextClip = { id -> selectedTextClipId = id },
                onEditTextClip = { id ->
                    selectedTextClipId = id
                    isTextStyleEditorOpen = true
                },
                onDeleteTextClip = { id ->
                    onUpdateEdit { s -> s.copy(textClips = s.textClips.filterNot { it.id == id }) }
                    if (selectedTextClipId == id) {
                        selectedTextClipId = null
                        isTextStyleEditorOpen = false
                    }
                },
                onUpdateTextClip = { id, transform ->
                    val tMs = currentTimeMsState.value
                    onUpdateEdit { s ->
                        s.copy(textClips = s.textClips.map { tc ->
                            if (tc.id == id) {
                                val resolved = UniversalKeyframeEngine.resolveTextClipAt(tc, tMs)
                                val after = transform(resolved)
                                ContextKeyframeRouter.autoRecordTextChange(tc, resolved, after, tMs)
                            } else tc
                        })
                    }
                },
                isStickyToolMode = isStickyToolMode,
                selectedStickyClipId = selectedStickyClipId,
                onSelectStickyClip = { id -> selectedStickyClipId = id },
                onEditStickyClip = { id ->
                    selectedStickyClipId = id
                    stickyEditorInitialTab = 0
                    isStickyEditorOpen = true
                },
                onDeleteStickyClip = { id ->
                    onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips.filterNot { it.id == id }) }
                    if (selectedStickyClipId == id) {
                        selectedStickyClipId = null
                        isStickyEditorOpen = false
                    }
                },
                onUpdateStickyClip = { id, transform ->
                    val tMs = currentTimeMsState.value
                    onUpdateEdit { s ->
                        s.copy(stickyClips = s.stickyClips.map { sc ->
                            if (sc.id == id) {
                                val resolved = UniversalKeyframeEngine.resolveStickyClipAt(sc, tMs)
                                val after = transform(resolved)
                                ContextKeyframeRouter.autoRecordStickyChange(sc, resolved, after, tMs)
                            } else sc
                        })
                    }
                },
                colorPickerTargetLabel = when {
                    isFilterAdjustMode && isAdjustEditorOpen && isHslColorPickerActive ->
                        "HSL · ${com.neurasamu.build.neura_dub.media.VideoAdjustEngine.HSL_CHANNEL_NAMES.getOrElse(selectedHslChannel) { "Color" }}"
                    textColorPickerTarget != null -> textColorPickerTarget?.replaceFirstChar { it.uppercase() }
                    else -> null
                },
                colorPickerInitialHex = when {
                    isFilterAdjustMode && isAdjustEditorOpen && isHslColorPickerActive ->
                        hslSampledColorHex ?: com.neurasamu.build.neura_dub.media.VideoAdjustEngine.HSL_CHANNEL_COLORS.getOrElse(selectedHslChannel) { 0xFFE53935L }
                    else -> project.editState.textClips.find { it.id == selectedTextClipId }?.let { tc ->
                        when (textColorPickerTarget) {
                            "border" -> tc.borderColorHex
                            "label" -> tc.labelBgColorHex
                            else -> tc.textColorHex
                        }
                    } ?: 0xFFFFFFFFL
                },
                onColorPickerSampled = { pickedArgb ->
                    if (isFilterAdjustMode && isAdjustEditorOpen && isHslColorPickerActive) {
                        hslSampledColorHex = pickedArgb
                        selectedHslChannel = com.neurasamu.build.neura_dub.media.CubeLutEngine.mapColorToHslChannelIndex(pickedArgb.toInt())
                    } else {
                        val selId = selectedTextClipId
                        val target = textColorPickerTarget
                        if (selId != null && target != null) {
                            onUpdateEdit { s ->
                                s.copy(textClips = s.textClips.map { tc ->
                                    if (tc.id == selId) {
                                        when (target) {
                                            "border" -> tc.copy(borderColorHex = pickedArgb, borderWidthDp = tc.borderWidthDp.coerceAtLeast(2.2f))
                                            "label" -> tc.copy(labelBgColorHex = (0xE6000000L or (pickedArgb and 0x00FFFFFFL)))
                                            else -> tc.copy(textColorHex = pickedArgb, gradientEnabled = false)
                                        }
                                    } else tc
                                })
                            }
                        }
                    }
                },
                onColorPickerDismiss = {
                    if (isFilterAdjustMode && isAdjustEditorOpen && isHslColorPickerActive) {
                        isHslColorPickerActive = false
                    } else {
                        textColorPickerTarget = null
                    }
                },
                liveMicAmplitude = liveMicAmplitude,
                onPlayerReadyChanged = onPlayerReadyChanged,
                onPerfTelemetryTick = onPerfTelemetryTick,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onUpdateCanvasTransform,
                onAdvanceToClipIndex = onAdvanceToClipIndex,
                onFrameTimeUpdate = onFrameTimeUpdate,
                onPlaybackCompleted = onMediaPlaybackCompleted,
                multiTrackBridge = MultiTrackStageBridge(
                    tracks = project.editState.multiTracks,
                    selectedClipId = selectedMultiTrackClipId,
                    isMaskEditActive = isMultiTrackMaskEdit,
                    onSelectClip = { selectedMultiTrackClipId = it },
                    onUpdateTracks = { updatedTracks ->
                        onUpdateEdit { it.copy(multiTracks = updatedTracks) }
                    }
                ),
                onPlayerError = onMediaPlayerError
            )
            if (statusBanner != null && !isFullscreenPreview) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE618181F))
                        .border(1.dp, Color(0xFF343442), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = statusBanner,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val activeTaskRunning = effectsApplyState.stage == EffectsApplyStage.VALIDATING ||
            effectsApplyState.stage == EffectsApplyStage.LOADING ||
            effectsApplyState.stage == EffectsApplyStage.APPLYING
        val bgTaskLabel = when {
            activeTaskRunning -> effectsApplyState.statusLine.ifBlank { "Working" }
            isDspCacheRendering -> "Speed Sync"
            else -> null
        }
        val bgTaskPct = when {
            activeTaskRunning -> (effectsApplyState.progress * 100f).toInt().coerceIn(1, 99)
            else -> null
        }
        if (isFullscreenPreview) {
            FullscreenPreviewScrubBar(
                currentTimeMsState = currentTimeMsState,
                totalDurationMs = totalProjectDurMs,
                onScrubToMs = onUserScrubTimeMs
            )
        }
        InShotTransportBar(
            dockLevel = dockLevel,
            project = project,
            selectedAudioClip = selectedAudioClip,
            isVideoClipSelected = isVideoClipSelected,
            isFullscreenPreview = isFullscreenPreview,
            isRecordMode = (dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool == AudioTool.RECORD),
            isFilterAdjustMode = isFilterAdjustMode,
            isCompareOriginalHeld = isCompareOriginalHeld,
            onCompareHoldChanged = { held -> isCompareOriginalHeld = held },
            isRecordingDub = isRecordingDub,
            canPlayNow = canPlayNow,
            canUndo = canUndo,
            canRedo = canRedo,
            isPlaying = isPlaying,
            backgroundTaskLabel = bgTaskLabel,
            backgroundTaskPercent = bgTaskPct,
            canCancelBackgroundTask = activeTaskRunning,
            onCancelBackgroundTask = onCancelBackgroundTask,
            onDockBack = onDockBackClick,
            onUndo = onUndo,
            onRedo = onRedo,
            onTogglePlay = onTogglePlay,
            onToggleFullscreen = onToggleFullscreen,
            onKeyframeClick = { onSelectVideoTool(VideoTool.KEYFRAME) },
            keyframeSlot = {
                SmartTransportKeyframeControls(
                    snapshot = project.editState,
                    currentTimeMsState = currentTimeMsState,
                    isVideoClipSelected = isVideoClipSelected,
                    isCanvasToolMode = isCanvasToolMode || isCameraToolMode,
                    isTextToolMode = isTextToolMode,
                    selectedTextClipId = selectedTextClipId,
                    isStickyToolMode = isStickyToolMode,
                    selectedStickyClipId = selectedStickyClipId,
                    isMaskToolMode = isMaskToolMode,
                selectedMaskLayerId = selectedMaskLayerId,
                    isPipToolMode = isPipToolMode,
                    selectedPipClipId = selectedPipClipId,
                    isEffectToolMode = isEffectToolMode,
                    selectedEffectClipId = selectedEffectClipId,
                    isAnimToolMode = isAnimToolMode,
                    selectedAnimClipId = selectedAnimClipId,
                    isGraphOpen = isInlineCurveGraphOpen,
                    onToggleKeyframe = { ctxState, tMs ->
                        onUpdateEdit { s -> ContextKeyframeRouter.toggleKeyframeAtPlayhead(s, tMs, ctxState) }
                    },
                    onToggleGraph = {
                        isInlineCurveGraphOpen = !isInlineCurveGraphOpen
                    }
                )
            }
        )

        if (!isFullscreenPreview && isInlineCurveGraphOpen) {
            val liveCurveMs by currentTimeMsState.collectAsState()
            val liveCtx = ContextKeyframeRouter.resolveState(
                snapshot = project.editState,
                timeMs = liveCurveMs,
                isVideoClipSelected = isVideoClipSelected,
                isCanvasToolMode = isCanvasToolMode,
                isTextToolMode = isTextToolMode,
                selectedTextClipId = selectedTextClipId,
                isStickyToolMode = isStickyToolMode,
                selectedStickyClipId = selectedStickyClipId,
                isMaskToolMode = isMaskToolMode,
                selectedMaskLayerId = selectedMaskLayerId,
                isPipToolMode = isPipToolMode,
                selectedPipClipId = selectedPipClipId,
                isEffectToolMode = isEffectToolMode,
                selectedEffectClipId = selectedEffectClipId,
                isAnimToolMode = isAnimToolMode,
                selectedAnimClipId = selectedAnimClipId
            )
            if (liveCtx.canEditCurve) {
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                    CurveGraphEditorSheet(
                        currentCurve = liveCtx.currentCurve,
                        propertyLabel = liveCtx.segmentLabel,
                        normalizedPlayheadT = liveCtx.normalizedSegmentT,
                        onSelectCurve = { nextCurve ->
                            onUpdateEdit { s -> ContextKeyframeRouter.applyCurveToActiveSegment(s, liveCtx, nextCurve) }
                        },
                        onClose = { isInlineCurveGraphOpen = false }
                    )
                }
            } else {
                isInlineCurveGraphOpen = false
            }
        }

        if (!isFullscreenPreview && isWatermarkEditorOpen) {
            WatermarkEditorPanel(
                state = project.editState,
                onUpdateEdit = onUpdateEdit,
                onClose = { isWatermarkEditorOpen = false }
            )
        }

        if (!isFullscreenPreview) {
            val editingAudioClip = project.editState.audioClips.find { it.id == editingAudioClipId }
            val canSplitAudio = if (isAudioSection && !isPlaying) {
                AudioTimelineEngine.resolveSplittableClip(
                    audioClips = project.editState.audioClips,
                    selectedClipId = selectedAudioClipId,
                    playheadMs = currentTimeMsState.value
                ) != null
            } else {
                selectedAudioClipId != null
            }

            if (editingAudioClip != null) {
                AudioEditSheet(
                    clip = editingAudioClip,
                    soloTimeMs = soloEditTimeMs,
                    isSoloPlaying = isSoloEditPlaying,
                    onToggleSoloPlay = onToggleSoloEditPlayback,
                    onSeekSoloMs = onSeekSoloEditTimeMs,
                    onLiveUpdateClip = onUpdateEditingAudioClipLive,
                    onConfirm = onConfirmAudioEditSheet,
                    onDiscard = onDiscardAudioEditSheet
                )
            } else if (isAudioSection && isVideoClipSelected && activeVideoClip != null) {
                OriginalVideoAudioControlBar(
                    clip = activeVideoClip,
                    onVolumeChange = { vol -> onSetVideoClipVolume(activeVideoClip.id, vol) },
                    onExtractAudio = { onExtractAudioFromVideoClip(activeVideoClip.id) }
                )
            } else if (isCropToolMode) {
                val pipCrop = activePipSubToolTarget
                if (pipCrop != null) {
                    val pipSrcW = (1080f * pipCrop.aspectRatio.coerceIn(0.25f, 3.5f)).roundToInt().coerceAtLeast(100)
                    val pipSrcH = 1080
                    val pipRatio = pipSrcW.toFloat() / pipSrcH.toFloat()
                    val pipCropState = project.editState.copy(
                        cropLeft = pipCrop.cropLeft,
                        cropTop = pipCrop.cropTop,
                        cropRight = pipCrop.cropRight,
                        cropBottom = pipCrop.cropBottom,
                        cropAspectPreset = pipCrop.cropAspectPreset,
                        rotationDeg = pipCrop.rotationDeg.roundToInt(),
                        flipHorizontal = pipCrop.flipHorizontal
                    )
                    val pid = pipCrop.id
                    CropToolBottomPanel(
                        state = pipCropState,
                        sourceWidth = pipSrcW,
                        sourceHeight = pipSrcH,
                        onRotate90 = {
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(rotationDeg = (pc.rotationDeg + 90f) % 360f) else pc
                                })
                            }
                        },
                        onFlipHorizontal = {
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(flipHorizontal = !pc.flipHorizontal) else pc
                                })
                            }
                        },
                        onSelectAspectPreset = { presetId ->
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { pc ->
                                    if (pc.id != pid) pc
                                    else if (presetId == "free") pc.copy(cropAspectPreset = "free")
                                    else {
                                        val box = computeCenteredCropForPreset(presetId, pipRatio)
                                        pc.copy(
                                            cropAspectPreset = presetId,
                                            cropLeft = box[0],
                                            cropTop = box[1],
                                            cropRight = box[2],
                                            cropBottom = box[3]
                                        )
                                    }
                                })
                            }
                        },
                        onResetCrop = {
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(
                                        cropLeft = 0f,
                                        cropTop = 0f,
                                        cropRight = 1f,
                                        cropBottom = 1f,
                                        cropAspectPreset = "free"
                                    ) else pc
                                })
                            }
                        },
                        onCancel = { finishPipSubToolOrMain(confirm = false) },
                        onConfirm = { finishPipSubToolOrMain(confirm = true) }
                    )
                } else {
                    val cropClipW = (activeVideoClip?.width ?: 1920).coerceAtLeast(1)
                    val cropClipH = (activeVideoClip?.height ?: 1080).coerceAtLeast(1)
                    val cropClipRatio = cropClipW.toFloat() / cropClipH.toFloat()
                    CropToolBottomPanel(
                        state = project.editState,
                        sourceWidth = cropClipW,
                        sourceHeight = cropClipH,
                        onRotate90 = {
                            onUpdateEdit { s -> s.copy(rotationDeg = (s.rotationDeg + 90) % 360) }
                        },
                        onFlipHorizontal = {
                            onUpdateEdit { s -> s.copy(flipHorizontal = !s.flipHorizontal) }
                        },
                        onSelectAspectPreset = { presetId ->
                            onUpdateEdit { s ->
                                if (presetId == "free") {
                                    s.copy(cropAspectPreset = "free")
                                } else {
                                    val box = computeCenteredCropForPreset(presetId, cropClipRatio)
                                    s.copy(
                                        cropAspectPreset = presetId,
                                        cropLeft = box[0],
                                        cropTop = box[1],
                                        cropRight = box[2],
                                        cropBottom = box[3]
                                    )
                                }
                            }
                        },
                        onResetCrop = {
                            onUpdateEdit { s ->
                                s.copy(
                                    cropLeft = 0f,
                                    cropTop = 0f,
                                    cropRight = 1f,
                                    cropBottom = 1f,
                                    cropAspectPreset = "free"
                                )
                            }
                        },
                        onCancel = onCancelToolEditSession,
                        onConfirm = onConfirmToolEditSession
                    )
                }
            } else if (isMaskToolMode) {
                val liveMaskPanelMs by currentTimeMsState.collectAsState()
                MaskToolBottomPanel(
                    state = pipAwareProject.editState,
                    totalDurationMs = totalProjectDurMs,
                    currentTimeMs = liveMaskPanelMs,
                    selectedMaskId = selectedMaskLayerId,
                    onSelectMask = { id -> selectedMaskLayerId = id },
                    onUpdateEdit = pipAwareOnUpdate,
                    onCancel = {
                        selectedMaskLayerId = null
                        finishPipSubToolOrMain(confirm = false)
                    },
                    onConfirm = {
                        selectedMaskLayerId = null
                        finishPipSubToolOrMain(confirm = true)
                    }
                )
            } else if (isKeyframeToolMode) {
                val liveKfMs by currentTimeMsState.collectAsState()
                KeyframeToolBottomPanel(
                    state = project.editState,
                    currentTimeMs = liveKfMs,
                    selectedKeyframeId = selectedKeyframeId,
                    onSelectKeyframe = { id -> selectedKeyframeId = id },
                    onJumpToMs = { ms -> onSeekSoloEditTimeMs(ms) },
                    onUpdateEdit = onUpdateEdit,
                    onCancel = {
                        selectedKeyframeId = null
                        onCancelToolEditSession()
                    },
                    onConfirm = {
                        selectedKeyframeId = null
                        onConfirmToolEditSession()
                    }
                )
            } else if (isPipToolMode) {
                val livePipMs by currentTimeMsState.collectAsState()
                PipToolBottomPanel(
                    state = project.editState,
                    currentTimeMs = livePipMs,
                    totalDurationMs = totalProjectDurMs,
                    selectedPipId = selectedPipClipId,
                    openEditTrigger = pipEditOpenTrigger,
                    onSelectPip = { id -> selectedPipClipId = id },
                    isPipChromaReticleActive = isPipChromaReticleActive,
                    onTogglePipChromaReticle = { active -> isPipChromaReticleActive = active },
                    onOpenInAppPipPicker = { isReplace ->
                        pipPickerReplaceMode = isReplace
                        showPipMediaPicker = true
                    },
                    onOpenPipMainTool = { targetTool ->
                        enterPipSubTool(targetTool)
                    },
                    onUpdateEdit = onUpdateEdit,
                    onCancel = {
                        selectedPipClipId = null
                        isPipChromaReticleActive = false
                        onCancelToolEditSession()
                    },
                    onConfirm = {
                        selectedPipClipId = null
                        isPipChromaReticleActive = false
                        onConfirmToolEditSession()
                    }
                )
            } else if (isCutoutToolMode) {
                val liveCutMs by currentTimeMsState.collectAsState()
                val pipCutId = activePipSubToolId
                val bgCutoutRunning = activeTaskRunning && effectsApplyState.statusLine.contains("Cutout", ignoreCase = true)
                ManualCutoutSheet(
                    project = project,
                    currentTimeMs = liveCutMs,
                    onUpdateEdit = onUpdateEdit,
                    selectedPipClipId = pipCutId,
                    externalCutoutRunning = bgCutoutRunning,
                    externalCutoutPercent = (effectsApplyState.progress * 100f).toInt().coerceIn(0, 100),
                    onStartBackgroundCutout = { cIdx, mode, pid ->
                        onStartChunkedCutout(cIdx, mode, pid)
                    },
                    onOpenBackgroundTool = {
                        isMainChromaReticleActive = false
                        isPipChromaReticleActive = false
                        onSelectVideoTool(VideoTool.BACKGROUND)
                    },
                    isChromaReticleActive = if (pipCutId != null) isPipChromaReticleActive else isMainChromaReticleActive,
                    onToggleChromaReticle = { active ->
                        if (pipCutId != null) isPipChromaReticleActive = active else isMainChromaReticleActive = active
                    },
                    onCompareHoldChanged = { held -> isCompareOriginalHeld = held },
                    onCancel = {
                        isMainChromaReticleActive = false
                        isPipChromaReticleActive = false
                        isCompareOriginalHeld = false
                        finishPipSubToolOrMain(confirm = false)
                    },
                    onDone = {
                        isMainChromaReticleActive = false
                        isPipChromaReticleActive = false
                        isCompareOriginalHeld = false
                        finishPipSubToolOrMain(confirm = true)
                    }
                )
            } else if (isBgToolMode) {
                BackgroundToolPanel(
                    state = project.editState,
                    onUpdateEdit = onUpdateEdit,
                    onCancel = onCancelToolEditSession,
                    onConfirm = onConfirmToolEditSession
                )
            } else if (isStickyToolMode) {
                val selSticky = project.editState.stickyClips.find { it.id == selectedStickyClipId }
                    ?: project.editState.stickyClips.lastOrNull()
                if (isStickyEditorOpen && selSticky != null) {
                    StickyEditorPanel(
                        clip = selSticky,
                        initialTab = stickyEditorInitialTab,
                        onUpdateClip = { transform ->
                            val tMs = currentTimeMsState.value
                            onUpdateEdit { s ->
                                s.copy(stickyClips = s.stickyClips.map { sc ->
                                    if (sc.id == selSticky.id) {
                                        val resolved = UniversalKeyframeEngine.resolveStickyClipAt(sc, tMs)
                                        val after = transform(resolved)
                                        ContextKeyframeRouter.autoRecordStickyChange(sc, resolved, after, tMs)
                                    } else sc
                                })
                            }
                        },
                        onAddAiSticky = { prompt ->
                            val aiBase = StickyClipRenderer.synthesizeOfflineAiSticky(prompt)
                            val placed = StickyTimelineEngine.createNewStickyClip(
                                existing = project.editState.stickyClips,
                                playheadMs = currentTimeMsState.value,
                                totalDurationMs = totalProjectDurMs,
                                kind = aiBase.kind,
                                label = aiBase.label,
                                vectorPresetId = aiBase.vectorPresetId,
                                customVectorJson = aiBase.customVectorJson,
                                accentColorHex = aiBase.accentColorHex,
                                secondaryColorHex = aiBase.secondaryColorHex,
                                loopAnim = aiBase.loopAnim,
                                isAiGenerated = true
                            )
                            onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips + placed) }
                            selectedStickyClipId = placed.id
                        },
                        onImportStickerFile = {
                            stickyImportAsSelfieAvatar = false
                            stickyFilePicker.launch(arrayOf("image/*"))
                        },
                        onImportSelfieAvatar = {
                            stickyImportAsSelfieAvatar = true
                            stickyFilePicker.launch(arrayOf("image/*"))
                        },
                        onDone = { isStickyEditorOpen = false }
                    )
                } else {
                    val canSplitSticky = StickyTimelineEngine.splitAtPlayhead(
                        allClips = project.editState.stickyClips,
                        selectedId = selSticky?.id,
                        playheadMs = currentTimeMsState.value
                    ) != null
                    StickyActionToolbar(
                        hasSelectedClip = selSticky != null,
                        canSplit = canSplitSticky,
                        onAddSticky = {
                            val newStk = StickyTimelineEngine.createNewStickyClip(
                                existing = project.editState.stickyClips,
                                playheadMs = currentTimeMsState.value,
                                totalDurationMs = totalProjectDurMs
                            )
                            onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips + newStk) }
                            selectedStickyClipId = newStk.id
                            stickyEditorInitialTab = 0
                            isStickyEditorOpen = true
                        },
                        onOpenAiCreator = {
                            if (selSticky == null) {
                                val newStk = StickyTimelineEngine.createNewStickyClip(
                                    existing = project.editState.stickyClips,
                                    playheadMs = currentTimeMsState.value,
                                    totalDurationMs = totalProjectDurMs
                                )
                                onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips + newStk) }
                                selectedStickyClipId = newStk.id
                            } else {
                                selectedStickyClipId = selSticky.id
                            }
                            stickyEditorInitialTab = 1
                            isStickyEditorOpen = true
                        },
                        onImportStickerFile = {
                            stickyImportAsSelfieAvatar = false
                            stickyFilePicker.launch(arrayOf("image/*"))
                        },
                        onImportSelfieAvatar = {
                            stickyImportAsSelfieAvatar = true
                            stickyFilePicker.launch(arrayOf("image/*"))
                        },
                        onEditSelected = {
                            if (selSticky != null) {
                                selectedStickyClipId = selSticky.id
                                stickyEditorInitialTab = 0
                                isStickyEditorOpen = true
                            }
                        },
                        onSplitSelected = {
                            val res = StickyTimelineEngine.splitAtPlayhead(
                                allClips = project.editState.stickyClips,
                                selectedId = selSticky?.id,
                                playheadMs = currentTimeMsState.value
                            )
                            if (res != null) {
                                onUpdateEdit { s -> s.copy(stickyClips = res.first) }
                                selectedStickyClipId = res.second.id
                            }
                        },
                        onDuplicateSelected = {
                            val id = selSticky?.id ?: return@StickyActionToolbar
                            val res = StickyTimelineEngine.duplicateClip(project.editState.stickyClips, id, totalProjectDurMs)
                            if (res != null) {
                                onUpdateEdit { s -> s.copy(stickyClips = res.first) }
                                selectedStickyClipId = res.second.id
                            }
                        },
                        onDeleteSelected = {
                            val id = selSticky?.id ?: return@StickyActionToolbar
                            onUpdateEdit { s -> s.copy(stickyClips = s.stickyClips.filterNot { it.id == id }) }
                            selectedStickyClipId = null
                        },
                        onCancel = {
                            isStickyEditorOpen = false
                            selectedStickyClipId = null
                            finishPipSubToolOrMain(confirm = false)
                        },
                        onConfirm = {
                            isStickyEditorOpen = false
                            selectedStickyClipId = null
                            finishPipSubToolOrMain(confirm = true)
                        }
                    )
                }
            } else if (isTextToolMode) {
                val selTextClip = project.editState.textClips.find { it.id == selectedTextClipId }
                if (isTextCreateStyleOpen) {
                    TextAiCreateStyleSheet(
                        clip = selTextClip,
                        onApplyStyledClip = { styled ->
                            if (selTextClip != null) {
                                onUpdateEdit { s ->
                                    s.copy(textClips = s.textClips.map { tc ->
                                        if (tc.id == selTextClip.id) styled.copy(id = tc.id, startMs = tc.startMs, durationMs = tc.durationMs, posX = tc.posX, posY = tc.posY, keyframeChannels = tc.keyframeChannels) else tc
                                    })
                                }
                            } else {
                                val baseNew = TextTimelineEngine.createNewTextClip(
                                    existingClips = project.editState.textClips,
                                    playheadMs = currentTimeMsState.value,
                                    totalDurationMs = totalProjectDurMs,
                                    initialText = styled.text.ifBlank { "Text" }
                                )
                                val merged = styled.copy(
                                    id = baseNew.id,
                                    startMs = baseNew.startMs,
                                    durationMs = baseNew.durationMs,
                                    laneIndex = baseNew.laneIndex,
                                    posX = baseNew.posX,
                                    posY = baseNew.posY
                                )
                                onUpdateEdit { s -> s.copy(textClips = s.textClips + merged) }
                                selectedTextClipId = merged.id
                            }
                        },
                        onClose = { isTextCreateStyleOpen = false }
                    )
                } else if (isTextCreateAnimOpen && selTextClip != null) {
                    TextAiCreateAnimSheet(
                        clip = selTextClip,
                        onApplyCustomAnim = { phase, animJson, name, durMs ->
                            onUpdateEdit { s ->
                                s.copy(textClips = s.textClips.map { tc ->
                                    if (tc.id == selTextClip.id) {
                                        if (phase == "out") {
                                            tc.copy(animOut = "custom_json", customAnimOutJson = animJson, animOutDurationMs = durMs, customAnimName = name)
                                        } else {
                                            tc.copy(animIn = "custom_json", customAnimInJson = animJson, animInDurationMs = durMs, customAnimName = name)
                                        }
                                    } else tc
                                })
                            }
                        },
                        onClose = {
                            isTextCreateAnimOpen = false
                            isTextStyleEditorOpen = true
                        }
                    )
                } else if (isTextStyleEditorOpen && selTextClip != null) {
                    TextStyleEditorSheet(
                        clip = selTextClip,
                        onUpdateClip = { transform ->
                            onUpdateEdit { s ->
                                s.copy(textClips = s.textClips.map { tc ->
                                    if (tc.id == selTextClip.id) transform(tc) else tc
                                })
                            }
                        },
                        onOpenCreateStyle = {
                            textColorPickerTarget = null
                            isTextStyleEditorOpen = false
                            isTextCreateStyleOpen = true
                        },
                        onOpenCreateAnim = {
                            textColorPickerTarget = null
                            isTextStyleEditorOpen = false
                            isTextCreateAnimOpen = true
                        },
                        onStartColorPicker = { target ->
                            textColorPickerTarget = target
                        },
                        onDone = {
                            textColorPickerTarget = null
                            isTextStyleEditorOpen = false
                        }
                    )
                } else {
                    val canSplitText = TextTimelineEngine.splitAtPlayhead(
                        allClips = project.editState.textClips,
                        selectedId = selectedTextClipId,
                        playheadMs = currentTimeMsState.value
                    ) != null
                    TextActionToolbar(
                        hasSelectedClip = selTextClip != null,
                        canSplit = canSplitText,
                        onAddText = {
                            val newClip = TextTimelineEngine.createNewTextClip(
                                existingClips = project.editState.textClips,
                                playheadMs = currentTimeMsState.value,
                                totalDurationMs = totalProjectDurMs,
                                initialText = "Text"
                            )
                            onUpdateEdit { s -> s.copy(textClips = s.textClips + newClip) }
                            selectedTextClipId = newClip.id
                            isTextStyleEditorOpen = true
                        },
                        onCreateStyle = {
                            isTextStyleEditorOpen = false
                            isTextCreateStyleOpen = true
                        },
                        onEditSelected = {
                            if (selTextClip != null) isTextStyleEditorOpen = true
                        },
                        onSplitSelected = {
                            val res = TextTimelineEngine.splitAtPlayhead(
                                allClips = project.editState.textClips,
                                selectedId = selectedTextClipId,
                                playheadMs = currentTimeMsState.value
                            )
                            if (res != null) {
                                onUpdateEdit { s -> s.copy(textClips = res.clips) }
                                selectedTextClipId = res.secondHalf.id
                            }
                        },
                        onDuplicateSelected = {
                            val selId = selectedTextClipId ?: return@TextActionToolbar
                            val res = TextTimelineEngine.duplicateClip(project.editState.textClips, selId)
                            if (res != null) {
                                onUpdateEdit { s -> s.copy(textClips = res.first) }
                                selectedTextClipId = res.second.id
                            }
                        },
                        onDeleteSelected = {
                            val selId = selectedTextClipId ?: return@TextActionToolbar
                            onUpdateEdit { s -> s.copy(textClips = s.textClips.filterNot { it.id == selId }) }
                            selectedTextClipId = null
                        },
                        onCancel = {
                            isTextStyleEditorOpen = false
                            selectedTextClipId = null
                            finishPipSubToolOrMain(confirm = false)
                        },
                        onConfirm = {
                            isTextStyleEditorOpen = false
                            selectedTextClipId = null
                            finishPipSubToolOrMain(confirm = true)
                        }
                    )
                }
            } else if (isAnimToolMode && isAnimPickerOpen) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF141418)
                ) {
                    ManualAnimationStudioSheet(
                        project = pipAwareProject,
                        currentTimeMs = currentTimeMsState.value,
                        savedPresets = savedEffectsPresets,
                        onSavePreset = onSaveEffectsPreset,
                        onDeletePreset = onDeleteEffectsPreset,
                        onApplyJsonEffects = onApplyMakeEffects,
                        onUpdateEdit = pipAwareOnUpdate,
                        onDone = {
                            isAnimPickerOpen = false
                            isAnimDirectEditOpen = false
                        },
                        previewThumb = filmstripThumbs.firstOrNull(),
                        selectedClipId = selectedAnimClipId,
                        startInDirectEdit = isAnimDirectEditOpen,
                        onSelectClipId = { id -> selectedAnimClipId = id }
                    )
                }
            } else if (isEffectToolMode && isEffectPickerOpen) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF141418)
                ) {
                    ManualEffectsShaderSheet(
                        project = pipAwareProject,
                        currentTimeMs = currentTimeMsState.value,
                        savedPresets = savedEffectsPresets,
                        onSavePreset = onSaveEffectsPreset,
                        onDeletePreset = onDeleteEffectsPreset,
                        onApplyJsonEffects = onApplyMakeEffects,
                        onUpdateEdit = pipAwareOnUpdate,
                        onStartBackgroundSubjectMask = { fxClipId, sMs, dMs ->
                            onStartSubjectMaskExtraction(fxClipId, sMs, dMs, activePipSubToolId)
                        },
                        onDone = {
                            isEffectPickerOpen = false
                            isEffectDirectEditOpen = false
                        },
                        previewThumb = filmstripThumbs.firstOrNull(),
                        selectedClipId = selectedEffectClipId,
                        startInDirectEdit = isEffectDirectEditOpen,
                        onSelectClipId = { id -> selectedEffectClipId = id }
                    )
                }
            } else if (isAnimToolMode) {
                val animClips = pipAwareProject.editState.activeEffectsPlan?.comboAnimations.orEmpty()
                val selAnimClip = animClips.find { it.id == selectedAnimClipId }
                val canSplitAnim = selAnimClip != null && selAnimClip.durationMs >= 260L
                AnimationActionToolbar(
                    hasSelectedClip = selAnimClip != null,
                    canSplit = canSplitAnim,
                    onAddAnimation = {
                        isAnimDirectEditOpen = false
                        isAnimPickerOpen = true
                    },
                    onEditSelected = {
                        if (selAnimClip != null) {
                            isAnimDirectEditOpen = true
                            isAnimPickerOpen = true
                        }
                    },
                    onSplitSelected = {
                        val src = selAnimClip ?: return@AnimationActionToolbar
                        val curMsNow = currentTimeMsState.value
                        val splitAt = if (curMsNow > src.startMs + 120L && curMsNow < src.startMs + src.durationMs - 120L) {
                            curMsNow
                        } else {
                            src.startMs + (src.durationMs / 2L)
                        }
                        val left = src.copy(durationMs = (splitAt - src.startMs).coerceAtLeast(120L))
                        val right = src.copy(
                            id = "anim_${java.util.UUID.randomUUID().toString().take(8)}",
                            startMs = splitAt,
                            durationMs = (src.startMs + src.durationMs - splitAt).coerceAtLeast(120L)
                        )
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            val updated = plan.comboAnimations.flatMap { if (it.id == src.id) listOf(left, right) else listOf(it) }
                            s.copy(activeEffectsPlan = plan.copy(comboAnimations = updated))
                        }
                        selectedAnimClipId = right.id
                    },
                    onDuplicateSelected = {
                        val src = selAnimClip ?: return@AnimationActionToolbar
                        val nextStart = (src.startMs + src.durationMs + 40L).coerceAtMost((totalProjectDurMs - 150L).coerceAtLeast(0L))
                        val spans = animClips.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, nextStart, src.durationMs, preferredLane = src.laneIndex)
                            ?: return@AnimationActionToolbar
                        val dup = src.copy(
                            id = "anim_${java.util.UUID.randomUUID().toString().take(8)}",
                            startMs = nextStart,
                            laneIndex = freeLane
                        )
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            s.copy(activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations + dup))
                        }
                        selectedAnimClipId = dup.id
                    },
                    onDeleteSelected = {
                        val delId = selAnimClip?.id ?: return@AnimationActionToolbar
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            s.copy(activeEffectsPlan = plan.copy(comboAnimations = plan.comboAnimations.filterNot { it.id == delId }))
                        }
                        selectedAnimClipId = null
                    },
                    onCancel = {
                        isAnimPickerOpen = false
                        selectedAnimClipId = null
                        finishPipSubToolOrMain(confirm = false)
                    },
                    onConfirm = {
                        isAnimPickerOpen = false
                        selectedAnimClipId = null
                        finishPipSubToolOrMain(confirm = true)
                    }
                )
            } else if (isEffectToolMode) {
                val fxClips = pipAwareProject.editState.activeEffectsPlan?.visualEffects.orEmpty()
                val selFxClip = fxClips.find { it.id == selectedEffectClipId }
                val canSplitFx = selFxClip != null && selFxClip.durationMs >= 320L
                EffectsActionToolbar(
                    hasSelectedClip = selFxClip != null,
                    canSplit = canSplitFx,
                    onAddEffect = {
                        isEffectDirectEditOpen = false
                        isEffectPickerOpen = true
                    },
                    onEditSelected = {
                        if (selFxClip != null) {
                            isEffectDirectEditOpen = true
                            isEffectPickerOpen = true
                        }
                    },
                    onSplitSelected = {
                        val src = selFxClip ?: return@EffectsActionToolbar
                        val curMsNow = currentTimeMsState.value
                        val splitAt = if (curMsNow > src.startMs + 150L && curMsNow < src.startMs + src.durationMs - 150L) {
                            curMsNow
                        } else {
                            src.startMs + (src.durationMs / 2L)
                        }
                        val left = src.copy(durationMs = (splitAt - src.startMs).coerceAtLeast(150L))
                        val right = src.copy(
                            id = "vfx_${java.util.UUID.randomUUID().toString().take(8)}",
                            startMs = splitAt,
                            durationMs = (src.startMs + src.durationMs - splitAt).coerceAtLeast(150L)
                        )
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            val updated = plan.visualEffects.flatMap { if (it.id == src.id) listOf(left, right) else listOf(it) }
                            s.copy(activeEffectsPlan = plan.copy(visualEffects = updated))
                        }
                        selectedEffectClipId = right.id
                    },
                    onDuplicateSelected = {
                        val src = selFxClip ?: return@EffectsActionToolbar
                        val nextStart = (src.startMs + src.durationMs + 40L).coerceAtMost((totalProjectDurMs - 200L).coerceAtLeast(0L))
                        val spans = fxClips.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        val freeLane = StripLaneCollisionEngine.findFirstFreeLane(spans, nextStart, src.durationMs, preferredLane = src.laneIndex)
                            ?: return@EffectsActionToolbar
                        val dup = src.copy(
                            id = "vfx_${java.util.UUID.randomUUID().toString().take(8)}",
                            startMs = nextStart,
                            laneIndex = freeLane
                        )
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            s.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects + dup))
                        }
                        selectedEffectClipId = dup.id
                    },
                    onDeleteSelected = {
                        val delId = selFxClip?.id ?: return@EffectsActionToolbar
                        pipAwareOnUpdate { s ->
                            val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                            s.copy(activeEffectsPlan = plan.copy(visualEffects = plan.visualEffects.filterNot { it.id == delId }))
                        }
                        selectedEffectClipId = null
                    },
                    onCancel = {
                        isEffectPickerOpen = false
                        isEffectDirectEditOpen = false
                        selectedEffectClipId = null
                        finishPipSubToolOrMain(confirm = false)
                    },
                    onConfirm = {
                        isEffectPickerOpen = false
                        isEffectDirectEditOpen = false
                        selectedEffectClipId = null
                        finishPipSubToolOrMain(confirm = true)
                    }
                )
            } else if (isFilterAdjustMode) {
                val adjLayers = pipAwareProject.editState.activeEffectsPlan?.adjustmentLayers.orEmpty()
                val selAdj = adjLayers.find { it.id == selectedAdjustLayerId }
                if (isAdjustEditorOpen && selAdj != null) {
                    ProColorAdjustBottomScreen(
                        layer = selAdj,
                        selectedHslChannel = selectedHslChannel,
                        onSelectHslChannel = { selectedHslChannel = it },
                        isHslPickerActive = isHslColorPickerActive,
                        sampledHslColorHex = hslSampledColorHex,
                        onToggleHslPicker = { isHslColorPickerActive = !isHslColorPickerActive },
                        onDismissHslPicker = { isHslColorPickerActive = false },
                        onUpdateLayer = { transform ->
                            val targetId = selAdj.id
                            pipAwareOnUpdate { s ->
                                val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                val updated = plan.adjustmentLayers.map { al ->
                                    if (al.id == targetId) transform(al) else al
                                }
                                s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = updated))
                            }
                        },
                        onCancel = {
                            isHslColorPickerActive = false
                            val targetId = selAdj.id
                            val backup = adjustEditBackup
                            if (adjustWasAutoCreated) {
                                pipAwareOnUpdate { s ->
                                    val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                    s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers.filterNot { it.id == targetId }))
                                }
                                isAdjustEditorOpen = false
                                adjustWasAutoCreated = false
                                finishPipSubToolOrMain(confirm = false)
                            } else {
                                if (backup != null) {
                                    pipAwareOnUpdate { s ->
                                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                        s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers.map { if (it.id == targetId) backup else it }))
                                    }
                                }
                                adjustEditBackup = null
                                isAdjustEditorOpen = false
                            }
                        },
                        onConfirm = {
                            isHslColorPickerActive = false
                            adjustEditBackup = null
                            adjustWasAutoCreated = false
                            isAdjustEditorOpen = false
                        }
                    )
                } else {
                    val canSplitAdj = selAdj != null && selAdj.durationMs >= 320L
                    AdjustActionToolbar(
                        hasSelectedClip = selAdj != null,
                        canSplit = canSplitAdj,
                        onAddAdjust = {
                            val tNow = currentTimeMsState.value.coerceIn(0L, (totalProjectDurMs - 200L).coerceAtLeast(0L))
                            val remMs = (totalProjectDurMs - tNow).coerceAtLeast(1000L)
                            val durMs = remMs.coerceAtMost(4_000L).coerceAtLeast(1_000L)
                            val newId = "adj_${java.util.UUID.randomUUID().toString().take(8)}"
                            val nextIdx = adjLayers.size + 1
                            val adjSpans = adjLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                            val freeAdjLane = StripLaneCollisionEngine.findFirstFreeLane(adjSpans, tNow, durMs) ?: return@AdjustActionToolbar
                            val newLayer = com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer(
                                id = newId,
                                startMs = tNow,
                                durationMs = durMs,
                                laneIndex = freeAdjLane,
                                label = "Adjust $nextIdx"
                            )
                            pipAwareOnUpdate { s ->
                                val plan = s.activeEffectsPlan
                                    ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "Color Grade")
                                s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers + newLayer))
                            }
                            selectedAdjustLayerId = newId
                            adjustEditBackup = null
                            adjustWasAutoCreated = false
                            isAdjustEditorOpen = true
                        },
                        onEditSelected = {
                            if (selAdj != null) {
                                adjustEditBackup = selAdj
                                adjustWasAutoCreated = false
                                isAdjustEditorOpen = true
                            }
                        },
                        onSplitSelected = {
                            val src = selAdj ?: return@AdjustActionToolbar
                            val curMsNow = currentTimeMsState.value
                            val splitAt = if (curMsNow > src.startMs + 150L && curMsNow < src.startMs + src.durationMs - 150L) {
                                curMsNow
                            } else {
                                src.startMs + (src.durationMs / 2L)
                            }
                            val left = src.copy(durationMs = (splitAt - src.startMs).coerceAtLeast(150L))
                            val right = src.copy(
                                id = "adj_${java.util.UUID.randomUUID().toString().take(8)}",
                                startMs = splitAt,
                                durationMs = (src.startMs + src.durationMs - splitAt).coerceAtLeast(150L)
                            )
                            pipAwareOnUpdate { s ->
                                val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                val updated = plan.adjustmentLayers.flatMap { if (it.id == src.id) listOf(left, right) else listOf(it) }
                                s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = updated))
                            }
                            selectedAdjustLayerId = right.id
                        },
                        onDuplicateSelected = {
                            val src = selAdj ?: return@AdjustActionToolbar
                            val nextStart = (src.startMs + src.durationMs + 40L).coerceAtMost((totalProjectDurMs - 200L).coerceAtLeast(0L))
                            val adjSpans = adjLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                            val freeAdjLane = StripLaneCollisionEngine.findFirstFreeLane(adjSpans, nextStart, src.durationMs, preferredLane = src.laneIndex)
                                ?: return@AdjustActionToolbar
                            val dup = src.copy(
                                id = "adj_${java.util.UUID.randomUUID().toString().take(8)}",
                                startMs = nextStart,
                                laneIndex = freeAdjLane,
                                label = "${src.label.take(18)} Copy"
                            )
                            pipAwareOnUpdate { s ->
                                val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers + dup))
                            }
                            selectedAdjustLayerId = dup.id
                        },
                        onDeleteSelected = {
                            val delId = selAdj?.id ?: return@AdjustActionToolbar
                            pipAwareOnUpdate { s ->
                                val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                                s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = plan.adjustmentLayers.filterNot { it.id == delId }))
                            }
                            selectedAdjustLayerId = null
                        },
                        onCancel = {
                            isHslColorPickerActive = false
                            isAdjustEditorOpen = false
                            selectedAdjustLayerId = null
                            finishPipSubToolOrMain(confirm = false)
                        },
                        onConfirm = {
                            isHslColorPickerActive = false
                            isAdjustEditorOpen = false
                            selectedAdjustLayerId = null
                            finishPipSubToolOrMain(confirm = true)
                        }
                    )
                }
            } else {
                StudioToolsRibbon(
                    dockLevel = dockLevel,
                    activeVideoTool = activeVideoTool,
                    activeAudioTool = activeAudioTool,
                    activeVideoClip = activeVideoClip,
                    selectedPipClipId = activePipSubToolId ?: selectedPipClipId,
                    selectedAudioClip = selectedAudioClip,
                    isVideoClipSelected = isVideoClipSelected,
                    canSplitAudio = canSplitAudio,
                    project = project,
                    currentTimeMsState = currentTimeMsState,
                    filmstripThumbs = filmstripThumbs,
                    onSeekMs = onUserScrubTimeMs,
                    videoToolsListState = videoToolsListState,
                    audioToolsListState = audioToolsListState,
                    isMicWarmed = isMicWarmed,
                    isRecordingDub = isRecordingDub,
                    countdownSeconds = countdownSeconds,
                    recordTimerEnabled = recordTimerEnabled,
                    muteOthersWhileRecording = muteOthersWhileRecording,
                    globalSyncOffsetMs = globalSyncOffsetMs,
                    onOpenVideoEdit = onOpenVideoEdit,
                    onOpenAudioEdit = onOpenAudioEdit,
                    onOpenAiEdit = coreCallbacks.onOpenMcpWorkspaceFromEditor,
                    onSelectVideoTool = onSelectVideoTool,
                    onSelectAudioTool = onSelectAudioTool,
                    onDockBackClick = onDockBackClick,
                    onToggleSelectedClipEnhance = onToggleSelectedClipEnhanceEngine,
                    onWarmUpMic = onWarmUpMic,
                    onReleaseMicWarmUp = onReleaseMicWarmUp,
                    onToggleRecordTimer = onToggleRecordTimer,
                    onSetMuteOthersWhileRecording = onSetMuteOthersWhileRecording,
                    onSetGlobalSyncOffsetMs = onSetGlobalSyncOffsetMs,
                    onStartDubRecordingWithTimer = onStartDubRecordingWithTimer,
                    onStartDubRecordingImmediate = onStartDubRecordingImmediate,
                    onCancelCountdown = onCancelCountdown,
                    hasRecordedTake = sessionRecordedRangeMs != null,
                    onStopDubRecording = onStopDubRecording,
                    onResetDubRecording = onResetDubRecording,
                    onCancelDubRecordingAndClose = onCancelDubRecordingAndClose,
                    onConfirmToolEditSession = { finishPipSubToolOrMain(confirm = true) },
                    onCancelToolEditSession = { finishPipSubToolOrMain(confirm = false) },
                    onMicPermissionDenied = onMicPermissionDenied,
                    onUpdateEdit = onUpdateEdit,
                    onSelectCanvasPreset = onSelectCanvasPreset,
                    onSetCanvasZoom = onSetCanvasZoom,
                    onResetCanvasFraming = onResetCanvasFraming,
                    applyFxToAllRecordings = applyFxToAllRecordings,
                    onSetApplyFxToAllRecordings = onSetApplyFxToAllRecordings,
                    onSetAudioClipVolumeLive = onSetAudioClipVolumeLive,
                    onSetAudioClipSpeed = onSetAudioClipSpeed,
                    onSetAudioClipKeepPitch = onSetAudioClipKeepPitch,
                    onSetVideoClipSpeed = onSetVideoClipSpeed,
                    onSetVideoClipKeepPitch = onSetVideoClipKeepPitch,
            onSetVideoClipSmoothSlowMo = onSetVideoClipSmoothSlowMo,
                    onSetVideoClipStabilizeLevel = onSetVideoClipStabilizeLevel,
                    trackSeedX = trackSeedX,
                    trackSeedY = trackSeedY,
                    onResetTrackSeed = { trackSeedX = 0.5f; trackSeedY = 0.45f },
                    onRunAutoReframe = onRunAutoReframe,
                    onRunMotionTrack = onRunMotionTrack,
            onSetPhotoDurationMs = onSetPhotoDurationMs,
            onApplyAllPhotoDurationMs = onApplyAllPhotoDurationMs,
                    onApplyAudioPreset = onApplyAudioPreset,
                    onUpdateSelectedAudioEqBand = onUpdateSelectedAudioEqBand,
                    onResetSelectedAudioEq = onResetSelectedAudioEq,
                    onUpdateSelectedAudioPitch = onUpdateSelectedAudioPitch,
                    onUpdateSelectedAudioFx = onUpdateSelectedAudioFx,
                    onUpdateSelectedAudioClip = onUpdateSelectedAudioClip
                )
            }

            if (!((isAnimToolMode && isAnimPickerOpen) || (isEffectToolMode && isEffectPickerOpen))) {
            InShotCenterTimeline(
                project = if (activePipSubToolId != null && (isAnimToolMode || isEffectToolMode || isFilterAdjustMode)) pipAwareProject else project,
                totalDurationMs = totalProjectDurMs,
                currentTimeMsState = currentTimeMsState,
                isPlaying = isPlaying,
                filmstripThumbs = filmstripThumbs,
                clipFilmstrips = clipFilmstrips,
                showAudioLanes = isAudioSection,
                selectedVideoClipId = activeVideoClip?.id,
                isVideoClipSelected = isVideoClipSelected,
                selectedAudioClipId = selectedAudioClipId,
                liveRecording = liveRecording,
                isRecordMode = (dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool == AudioTool.RECORD),
                sessionRecordedRangeMs = sessionRecordedRangeMs,
                onUserScrubTimeMs = onUserScrubTimeMs,
                onPausePlayback = onPausePlayback,
                onAppendVideoClick = { showJoinVideoPicker = true },
                onToggleMuteActiveVideoClip = onToggleMuteActiveVideoClip,
                onTapVideoClip = onTapVideoClip,
                onDeselectAllClips = onDeselectAllClips,
                onLiveTrimVideoClip = onLiveTrimVideoClip,
                onCommitTrimSnapshot = onCommitTrimSnapshot,
                proxyStatusChipText = if (perfTelemetry.proxyProgress in 0.01f..0.98f) {
                    "Optimizing ${(perfTelemetry.proxyProgress * 100).roundToInt()}%"
                } else null,
                onHitTestReport = onReportHitTestTarget,
                onReorderVideoClips = onReorderVideoClips,
                onCommitReorderedVideoClips = coreCallbacks.onCommitReorderedVideoClips,
                onTapTransitionDot = { seamIdx -> activeTransitionDotIndex = seamIdx },
                onLiveResizePhotoClip = onLiveResizePhotoClip,
                onSelectAudioClip = onSelectAudioClip,
                onLiveTrimAudioClipLeft = onLiveTrimAudioClipLeft,
                onLiveTrimAudioClipRight = onLiveTrimAudioClipRight,
                onMoveAudioClipToTimeAndLane = onMoveAudioClipToTimeAndLane,
                showTextLanes = isTextToolMode && !isTextStyleEditorOpen,
                selectedTextClipId = selectedTextClipId,
                onSelectTextClip = { id -> selectedTextClipId = id },
                onEditTextClip = { id ->
                    selectedTextClipId = id
                    isTextStyleEditorOpen = true
                },
                onLiveTrimTextClipLeft = { id, deltaMs ->
                    onUpdateEdit { s ->
                        val updated = s.textClips.map { tc ->
                            if (tc.id == id) TextTimelineEngine.trimLeft(tc, deltaMs, s.textClips) else tc
                        }
                        s.copy(textClips = updated)
                    }
                },
                onLiveTrimTextClipRight = { id, deltaMs ->
                    onUpdateEdit { s ->
                        val updated = s.textClips.map { tc ->
                            if (tc.id == id) TextTimelineEngine.trimRight(tc, deltaMs, s.textClips, totalProjectDurMs) else tc
                        }
                        s.copy(textClips = updated)
                    }
                },
                onMoveTextClip = { id, reqStartMs, reqLane ->
                    onUpdateEdit { s ->
                        val target = s.textClips.find { it.id == id } ?: return@onUpdateEdit s
                        val moved = TextTimelineEngine.moveClip(target, reqStartMs, reqLane, s.textClips, totalProjectDurMs)
                            ?: return@onUpdateEdit s
                        s.copy(textClips = s.textClips.map { tc -> if (tc.id == id) moved else tc })
                    }
                },
                showAnimationLanes = isAnimToolMode && !isAnimPickerOpen,
                selectedAnimationId = selectedAnimClipId,
                onSelectAnimation = { id -> selectedAnimClipId = id },
                onEditAnimation = { id ->
                    selectedAnimClipId = id
                    isAnimDirectEditOpen = true
                    isAnimPickerOpen = true
                },
                onLiveTrimAnimationLeft = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.comboAnimations.map { ac ->
                            if (ac.id == id) {
                                val oldEnd = ac.startMs + ac.durationMs
                                val newStart = (ac.startMs + deltaMs).coerceIn(0L, (oldEnd - 150L).coerceAtLeast(0L))
                                ac.copy(startMs = newStart, durationMs = (oldEnd - newStart).coerceAtLeast(150L))
                            } else ac
                        }
                        s.copy(activeEffectsPlan = plan.copy(comboAnimations = updated))
                    }
                },
                onLiveTrimAnimationRight = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.comboAnimations.map { ac ->
                            if (ac.id == id) {
                                val maxDur = (totalProjectDurMs - ac.startMs).coerceAtLeast(150L)
                                val newDur = (ac.durationMs + deltaMs).coerceIn(150L, maxDur)
                                ac.copy(durationMs = newDur)
                            } else ac
                        }
                        s.copy(activeEffectsPlan = plan.copy(comboAnimations = updated))
                    }
                },
                onMoveAnimation = { id, reqStartMs, reqLane ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val moving = plan.comboAnimations.find { it.id == id } ?: return@pipAwareOnUpdate s
                        val clamped = reqStartMs.coerceIn(0L, (totalProjectDurMs - moving.durationMs).coerceAtLeast(0L))
                        val desiredLane = reqLane.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1)
                        val spans = plan.comboAnimations.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        if (StripLaneCollisionEngine.hasOverlap(spans, desiredLane, clamped, moving.durationMs, excludeId = id)) {
                            return@pipAwareOnUpdate s
                        }
                        val updated = plan.comboAnimations.map { ac ->
                            if (ac.id == id) ac.copy(startMs = clamped, laneIndex = desiredLane) else ac
                        }
                        s.copy(activeEffectsPlan = plan.copy(comboAnimations = updated))
                    }
                },
                showAdjustmentLanes = isFilterAdjustMode,
                selectedAdjustmentId = selectedAdjustLayerId,
                onSelectAdjustment = { id -> selectedAdjustLayerId = id },
                onEditAdjustment = { id ->
                    val target = pipAwareProject.editState.activeEffectsPlan?.adjustmentLayers?.find { it.id == id }
                    selectedAdjustLayerId = id
                    adjustEditBackup = target
                    adjustWasAutoCreated = false
                    isAdjustEditorOpen = true
                },
                onLiveTrimAdjustmentLeft = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.adjustmentLayers.map { al ->
                            if (al.id == id) {
                                val endMs = al.startMs + al.durationMs
                                val newStart = (al.startMs + deltaMs).coerceIn(0L, (endMs - 150L).coerceAtLeast(0L))
                                al.copy(startMs = newStart, durationMs = (endMs - newStart).coerceAtLeast(150L))
                            } else al
                        }
                        s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = updated))
                    }
                },
                onLiveTrimAdjustmentRight = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.adjustmentLayers.map { al ->
                            if (al.id == id) {
                                val maxDur = (totalProjectDurMs - al.startMs).coerceAtLeast(150L)
                                val newDur = (al.durationMs + deltaMs).coerceIn(150L, maxDur)
                                al.copy(durationMs = newDur)
                            } else al
                        }
                        s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = updated))
                    }
                },
                onMoveAdjustment = { id, reqStartMs, reqLane ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val moving = plan.adjustmentLayers.find { it.id == id } ?: return@pipAwareOnUpdate s
                        val clamped = reqStartMs.coerceIn(0L, (totalProjectDurMs - moving.durationMs).coerceAtLeast(0L))
                        val desiredLane = reqLane.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1)
                        val spans = plan.adjustmentLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        if (StripLaneCollisionEngine.hasOverlap(spans, desiredLane, clamped, moving.durationMs, excludeId = id)) {
                            return@pipAwareOnUpdate s
                        }
                        val updated = plan.adjustmentLayers.map { al ->
                            if (al.id == id) al.copy(startMs = clamped, laneIndex = desiredLane) else al
                        }
                        s.copy(activeEffectsPlan = plan.copy(adjustmentLayers = updated))
                    }
                },
                showEffectLanes = isEffectToolMode && !isEffectPickerOpen,
                selectedEffectId = selectedEffectClipId,
                onSelectEffect = { id -> selectedEffectClipId = id },
                onEditEffect = { id ->
                    selectedEffectClipId = id
                    isEffectDirectEditOpen = true
                    isEffectPickerOpen = true
                },
                onLiveTrimEffectLeft = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.visualEffects.map { fx ->
                            if (fx.id == id) {
                                val oldEnd = fx.startMs + fx.durationMs
                                val newStart = (fx.startMs + deltaMs).coerceIn(0L, (oldEnd - 200L).coerceAtLeast(0L))
                                fx.copy(startMs = newStart, durationMs = (oldEnd - newStart).coerceAtLeast(200L))
                            } else fx
                        }
                        s.copy(activeEffectsPlan = plan.copy(visualEffects = updated))
                    }
                },
                onLiveTrimEffectRight = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.visualEffects.map { fx ->
                            if (fx.id == id) {
                                val maxDur = (totalProjectDurMs - fx.startMs).coerceAtLeast(200L)
                                val newDur = (fx.durationMs + deltaMs).coerceIn(200L, maxDur)
                                fx.copy(durationMs = newDur)
                            } else fx
                        }
                        s.copy(activeEffectsPlan = plan.copy(visualEffects = updated))
                    }
                },
                onTrimEffectEnd = { id ->
                    val fx = pipAwareProject.editState.activeEffectsPlan?.visualEffects?.find { it.id == id }
                    if (fx != null && com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine.isSubjectFxType(fx.type)) {
                        onStartSubjectMaskExtraction(fx.id, fx.startMs, fx.durationMs, activePipSubToolId)
                    }
                },
                onMoveEffect = { id, reqStartMs, reqLane ->
                    var movedBodyFx: Pair<Long, Long>? = null
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val moving = plan.visualEffects.find { it.id == id } ?: return@pipAwareOnUpdate s
                        val clamped = reqStartMs.coerceIn(0L, (totalProjectDurMs - moving.durationMs).coerceAtLeast(0L))
                        val desiredLane = reqLane.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1)
                        val spans = plan.visualEffects.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        if (StripLaneCollisionEngine.hasOverlap(spans, desiredLane, clamped, moving.durationMs, excludeId = id)) {
                            return@pipAwareOnUpdate s
                        }
                        if (com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine.isSubjectFxType(moving.type)) {
                            movedBodyFx = clamped to moving.durationMs
                        }
                        val updated = plan.visualEffects.map { fx ->
                            if (fx.id == id) fx.copy(startMs = clamped, laneIndex = desiredLane) else fx
                        }
                        s.copy(activeEffectsPlan = plan.copy(visualEffects = updated))
                    }
                    movedBodyFx?.let { (ns, nd) ->
                        onStartSubjectMaskExtraction(id, ns, nd, activePipSubToolId)
                    }
                },
                showStickyLanes = isStickyToolMode && !isStickyEditorOpen,
                selectedStickyId = selectedStickyClipId,
                onSelectSticky = { id -> selectedStickyClipId = id },
                onEditSticky = { id ->
                    selectedStickyClipId = id
                    stickyEditorInitialTab = 0
                    isStickyEditorOpen = true
                },
                onLiveTrimStickyLeft = { id, deltaMs ->
                    onUpdateEdit { s ->
                        s.copy(stickyClips = s.stickyClips.map { sc ->
                            if (sc.id == id) StickyTimelineEngine.trimLeft(sc, deltaMs) else sc
                        })
                    }
                },
                onLiveTrimStickyRight = { id, deltaMs ->
                    onUpdateEdit { s ->
                        s.copy(stickyClips = s.stickyClips.map { sc ->
                            if (sc.id == id) StickyTimelineEngine.trimRight(sc, deltaMs, totalProjectDurMs) else sc
                        })
                    }
                },
                onMoveSticky = { id, reqStartMs, reqLane ->
                    onUpdateEdit { s ->
                        val target = s.stickyClips.find { it.id == id } ?: return@onUpdateEdit s
                        val moved = StickyTimelineEngine.moveClip(target, reqStartMs, reqLane, s.stickyClips, totalProjectDurMs)
                            ?: return@onUpdateEdit s
                        s.copy(stickyClips = s.stickyClips.map { sc -> if (sc.id == id) moved else sc })
                    }
                },
                showMaskLanes = isMaskToolMode,
                selectedMaskId = selectedMaskLayerId,
                onSelectMask = { id -> selectedMaskLayerId = id },
                onLiveTrimMaskLeft = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.maskLayers.map { ml ->
                            if (ml.id == id) {
                                val oldEnd = ml.startMs + ml.durationMs
                                val newStart = (ml.startMs + deltaMs).coerceIn(0L, (oldEnd - 250L).coerceAtLeast(0L))
                                ml.copy(startMs = newStart, durationMs = (oldEnd - newStart).coerceAtLeast(250L))
                            } else ml
                        }
                        s.copy(activeEffectsPlan = plan.copy(maskLayers = updated))
                    }
                },
                onLiveTrimMaskRight = { id, deltaMs ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val updated = plan.maskLayers.map { ml ->
                            if (ml.id == id) {
                                val maxDur = (totalProjectDurMs - ml.startMs).coerceAtLeast(250L)
                                ml.copy(durationMs = (ml.durationMs + deltaMs).coerceIn(250L, maxDur))
                            } else ml
                        }
                        s.copy(activeEffectsPlan = plan.copy(maskLayers = updated))
                    }
                },
                onMoveMask = { id, reqStartMs, reqLane ->
                    pipAwareOnUpdate { s ->
                        val plan = s.activeEffectsPlan ?: return@pipAwareOnUpdate s
                        val moving = plan.maskLayers.find { it.id == id } ?: return@pipAwareOnUpdate s
                        val clamped = reqStartMs.coerceIn(0L, (totalProjectDurMs - moving.durationMs).coerceAtLeast(0L))
                        val desiredLane = reqLane.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1)
                        val spans = plan.maskLayers.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
                        if (StripLaneCollisionEngine.hasOverlap(spans, desiredLane, clamped, moving.durationMs, excludeId = id)) {
                            return@pipAwareOnUpdate s
                        }
                        val updated = plan.maskLayers.map { ml ->
                            if (ml.id == id) ml.copy(startMs = clamped, laneIndex = desiredLane) else ml
                        }
                        s.copy(activeEffectsPlan = plan.copy(maskLayers = updated))
                    }
                },
                showKeyframeLanes = isKeyframeToolMode,
                selectedKeyframeId = selectedKeyframeId,
                onSelectAndJumpKeyframe = { id, ms -> selectedKeyframeId = id; onSeekSoloEditTimeMs(ms) },
                onMoveKeyframe = { id, newMs ->
                    onUpdateEdit { s ->
                        val plan = s.activeEffectsPlan ?: return@onUpdateEdit s
                        val updated = plan.cameraKeyframes.map { kf ->
                            if (kf.id == id) kf.copy(timeMs = newMs.coerceIn(0L, totalProjectDurMs.coerceAtLeast(100L))) else kf
                        }.sortedBy { it.timeMs }
                        s.copy(activeEffectsPlan = plan.copy(cameraKeyframes = updated))
                    }
                },
                showPipLanes = isPipToolMode,
                selectedPipId = selectedPipClipId,
                onSelectPip = { id -> selectedPipClipId = id },
                onLiveTrimPipLeft = { id, deltaMs ->
                    onUpdateEdit { s ->
                        val updated = s.pipClips.map { pc ->
                            if (pc.id == id) {
                                val oldEnd = pc.startTimeMs + pc.durationMs
                                val newStart = (pc.startTimeMs + deltaMs).coerceIn(0L, (oldEnd - 300L).coerceAtLeast(0L))
                                pc.copy(startTimeMs = newStart, durationMs = (oldEnd - newStart).coerceAtLeast(300L))
                            } else pc
                        }
                        s.copy(pipClips = updated)
                    }
                },
                onLiveTrimPipRight = { id, deltaMs ->
                    onUpdateEdit { s ->
                        val updated = s.pipClips.map { pc ->
                            if (pc.id == id) {
                                val maxDur = (totalProjectDurMs - pc.startTimeMs).coerceAtLeast(300L)
                                val newDur = (pc.durationMs + deltaMs).coerceIn(300L, maxDur)
                                pc.copy(durationMs = newDur)
                            } else pc
                        }
                        s.copy(pipClips = updated)
                    }
                },
                onMovePip = { id, reqStartMs, reqLane ->
                    onUpdateEdit { s ->
                        val moving = s.pipClips.find { it.id == id } ?: return@onUpdateEdit s
                        val clamped = reqStartMs.coerceIn(0L, (totalProjectDurMs - moving.durationMs).coerceAtLeast(0L))
                        val desiredLane = reqLane.coerceIn(0, StripLaneCollisionEngine.MAX_STRIP_LANES - 1)
                        val spans = s.pipClips.map { StripLaneCollisionEngine.Span(it.id, it.startTimeMs, it.durationMs, it.laneIndex) }
                        if (StripLaneCollisionEngine.hasOverlap(spans, desiredLane, clamped, moving.durationMs, excludeId = id)) {
                            return@onUpdateEdit s
                        }
                        val updated = s.pipClips.map { pc ->
                            if (pc.id == id) pc.copy(startTimeMs = clamped, laneIndex = desiredLane) else pc
                        }
                        s.copy(pipClips = updated)
                    }
                }
            )
            }
        }
    }

    val isManualVideoSheet = false // Cutout now renders inline below live preview for on-screen Chroma Key reticle!
    val isManualAudioSheet = dockLevel == DockLevel.TOOL_DETAIL && activeAudioTool in setOf(
        AudioTool.SFX, AudioTool.SWEEP
    )
    if (isManualVideoSheet || isManualAudioSheet) {
        androidx.compose.runtime.key(activeVideoTool, activeAudioTool) {
        val manualSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                if (isAnimToolMode && isAnimPickerOpen) {
                    isAnimPickerOpen = false
                    isAnimDirectEditOpen = false
                } else if (isEffectToolMode && isEffectPickerOpen) {
                    isEffectPickerOpen = false
                    isEffectDirectEditOpen = false
                } else {
                    onConfirmToolEditSession()
                }
            },
            sheetState = manualSheetState,
            containerColor = StudioSurfaceElevated,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StudioBorder)
                )
            }
        ) {
            when {
                activeVideoTool == VideoTool.ANIMATION -> {
                    val (pipProxyProject, pipProxyOnUpdate) = withPipEffectsProxy(project, selectedPipClipId, onUpdateEdit)
                    ManualAnimationStudioSheet(
                        project = pipProxyProject,
                        currentTimeMs = currentTimeMsState.value,
                        savedPresets = savedEffectsPresets,
                        onSavePreset = onSaveEffectsPreset,
                        onDeletePreset = onDeleteEffectsPreset,
                        onApplyJsonEffects = onApplyMakeEffects,
                        onUpdateEdit = pipProxyOnUpdate,
                        onDone = {
                            isAnimPickerOpen = false
                            isAnimDirectEditOpen = false
                        },
                        selectedClipId = selectedAnimClipId,
                        startInDirectEdit = isAnimDirectEditOpen,
                        onSelectClipId = { id -> selectedAnimClipId = id }
                    )
                }
                activeVideoTool == VideoTool.EFFECTS -> {
                    val (pipProxyProject, pipProxyOnUpdate) = withPipEffectsProxy(project, selectedPipClipId, onUpdateEdit)
                    ManualEffectsShaderSheet(
                        project = pipProxyProject,
                        currentTimeMs = currentTimeMsState.value,
                        savedPresets = savedEffectsPresets,
                        onSavePreset = onSaveEffectsPreset,
                        onDeletePreset = onDeleteEffectsPreset,
                        onApplyJsonEffects = onApplyMakeEffects,
                        onUpdateEdit = pipProxyOnUpdate,
                        onStartBackgroundSubjectMask = { fxClipId, sMs, dMs ->
                            onStartSubjectMaskExtraction(fxClipId, sMs, dMs, selectedPipClipId)
                        },
                        onDone = {
                            isEffectPickerOpen = false
                            isEffectDirectEditOpen = false
                        },
                        selectedClipId = selectedEffectClipId,
                        startInDirectEdit = isEffectDirectEditOpen,
                        onSelectClipId = { id -> selectedEffectClipId = id }
                    )
                }
                activeVideoTool == VideoTool.CUTOUT -> ManualCutoutSheet(
                    project = project,
                    currentTimeMs = currentTimeMsState.value,
                    onUpdateEdit = onUpdateEdit,
                    onOpenBackgroundTool = { onSelectVideoTool(VideoTool.BACKGROUND) },
                    onDone = onConfirmToolEditSession
                )
                activeAudioTool == AudioTool.SFX -> ManualAudioSfxSheet(
                    project = project,
                    currentTimeMs = currentTimeMsState.value,
                    onUpdateEdit = onUpdateEdit,
                    onDone = onConfirmToolEditSession
                )
                activeAudioTool == AudioTool.SWEEP -> ManualAudioSweepSheet(
                    project = project,
                    currentTimeMs = currentTimeMsState.value,
                    onUpdateEdit = onUpdateEdit,
                    onDone = onConfirmToolEditSession
                )
            }
        }
        }
    }

    if (dockLevel == DockLevel.TOOL_DETAIL && activeVideoTool == VideoTool.MAKE_EFFECTS) {
        val fxSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onConfirmToolEditSession,
            sheetState = fxSheetState,
            containerColor = StudioSurfaceElevated,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(StudioBorder)
                )
            }
        ) {
            val debugUiScope = rememberCoroutineScope()
            var liveBeatSummary by remember(project.id, project.editState.audioClips.size, project.editState.videoClips.size) {
                mutableStateOf("")
            }
            var liveDetectedBeatsMs by remember(project.id, project.editState.audioClips.size) {
                mutableStateOf<List<Long>>(emptyList())
            }
            var liveStrongBeatsMs by remember(project.id, project.editState.audioClips.size) {
                mutableStateOf<List<Long>>(emptyList())
            }
            val audioMaxEndForBeats = project.editState.audioClips.maxOfOrNull { it.endMs() } ?: 0L
            val audioSigForBeats = project.editState.audioClips.joinToString(",") { "${it.id}:${it.endMs()}" }
            val totalForBeats = maxOf(
                project.effectiveVideoClips().sumOf { it.visibleDurationMs() },
                audioMaxEndForBeats,
                project.durationMs,
                1000L
            )
            val hasEmbeddedVideoAudio = project.effectiveVideoClips().any { !it.isPhoto }
            LaunchedEffect(project.id, totalForBeats, audioSigForBeats, hasEmbeddedVideoAudio) {
                if (project.editState.audioClips.isNotEmpty() || hasEmbeddedVideoAudio) {
                    val bAll = com.neurasamu.build.neura_dub.audio.AudioBeatDetector.detectBeatsMs(
                        context = context,
                        project = project,
                        totalDurationMs = totalForBeats,
                        threshold = 0.56f,
                        minGapMs = 280L
                    )
                    val bStrong = com.neurasamu.build.neura_dub.audio.AudioBeatDetector.detectBeatsMs(
                        context = context,
                        project = project,
                        totalDurationMs = totalForBeats,
                        threshold = 0.74f,
                        minGapMs = 680L
                    )
                    liveDetectedBeatsMs = bAll
                    liveStrongBeatsMs = bStrong
                } else {
                    liveDetectedBeatsMs = emptyList()
                    liveStrongBeatsMs = emptyList()
                }
                liveBeatSummary = com.neurasamu.build.neura_dub.audio.AudioBeatDetector.buildBeatPromptSummary(
                    context = context,
                    project = project,
                    totalDurationMs = totalForBeats
                )
            }
            val livePlanJson = remember(project.editState.activeEffectsPlan) {
                com.neurasamu.build.neura_dub.media.MakeEffectsCompiler.exportCurrentPlanJson(
                    project.editState.activeEffectsPlan
                )
            }
            val liveVideoClips = project.effectiveVideoClips()
            val liveAudioClips = project.editState.audioClips
            val liveVideoDurMs = liveVideoClips.sumOf { it.visibleDurationMs() }
            val liveAudioMaxEndMs = liveAudioClips.maxOfOrNull { it.endMs() } ?: 0L
            val liveEffectiveDurMs = maxOf(liveVideoDurMs, liveAudioMaxEndMs, project.durationMs, 1000L)
            val firstW = liveVideoClips.firstOrNull()?.width ?: 1080
            val firstH = liveVideoClips.firstOrNull()?.height ?: 1920
            val (liveCanvasW, liveCanvasH, liveCanvasOrient) = when (project.editState.aspectRatio) {
                "16:9" -> Triple(1920, 1080, "Landscape 16:9")
                "9:16" -> Triple(1080, 1920, "Vertical 9:16")
                "1:1" -> Triple(1080, 1080, "Square 1:1")
                "4:5" -> Triple(1080, 1350, "Portrait 4:5")
                "3:4" -> Triple(1080, 1440, "Portrait 3:4")
                "4:3" -> Triple(1440, 1080, "Landscape 4:3")
                "2.35:1" -> Triple(1920, 816, "Cinematic 2.35:1")
                else -> Triple(firstW, firstH, if (firstW >= firstH) "Landscape (${project.editState.aspectRatio})" else "Vertical (${project.editState.aspectRatio})")
            }
            val liveBgLabel = if (project.editState.canvasBgMode == "solid_color") {
                String.format(java.util.Locale.US, "solid_color #%06X", project.editState.canvasBgColorHex and 0xFFFFFFL)
            } else {
                project.editState.canvasBgMode
            }
            val liveCanvasSummary = "$liveCanvasOrient (${liveCanvasW}x${liveCanvasH}) | fit=${project.editState.canvasFitMode} | bg=$liveBgLabel"
            var clipCursorMs = 0L
            val liveClipSummary = liveVideoClips.mapIndexed { i, c ->
                val kind = if (c.isPhoto) "Photo" else "Video"
                val vis = c.visibleDurationMs()
                val startAt = clipCursorMs
                clipCursorMs += vis
                val spd = String.format(java.util.Locale.US, "%.2fx", c.speed)
                "[$i] $kind start=${startAt}ms dur=${vis}ms speed=$spd (${c.width}x${c.height})"
            }.joinToString("; ")
            val liveAudioSummary = liveAudioClips.mapIndexed { i, a ->
                val eff = a.effectiveDurationMs()
                "[$i] track_id=${a.id} name=\"${a.title}\" start=${a.startMs}ms dur=${eff}ms end=${a.endMs()}ms vol=${(a.volume * 100).toInt()}%"
            }.joinToString("; ")
            val liveSafeZoneSummary = buildString {
                append("x in 0.08..0.92, y in 0.08..0.92, use max_width_ratio 0.72..0.88")
                if (project.editState.watermarkEnabled) {
                    val wx = String.format(java.util.Locale.US, "%.2f", project.editState.watermarkX)
                    val wy = String.format(java.util.Locale.US, "%.2f", project.editState.watermarkY)
                    append(" | AVOID watermark at x=$wx, y=$wy")
                }
            }
            MakeEffectsBottomSheetContent(
                activeEffectsName = project.editState.activeEffectsName,
                videoDurationMs = liveEffectiveDurMs,
                videoWidth = liveCanvasW,
                videoHeight = liveCanvasH,
                clipCount = liveVideoClips.size.coerceAtLeast(1),
                clipSummary = liveClipSummary,
                beatSummary = liveBeatSummary,
                canvasSummary = liveCanvasSummary,
                audioSummary = liveAudioSummary,
                safeZoneSummary = liveSafeZoneSummary,
                currentPlanJson = livePlanJson,
                inspectorDefaultJson = AiProjectInspector.buildStatusJson(
                    project = project,
                    currentTimeMs = currentTimeMsState.value,
                    scopes = setOf("all"),
                    lastStatus = effectsApplyState.statusLine,
                    lastWarnings = effectsApplyState.warnings,
                    detectedBeatsMs = liveDetectedBeatsMs,
                    strongBeatsMs = liveStrongBeatsMs
                ),
                onRunInspectQuery = { rawQuery ->
                    AiProjectInspector.tryExecuteInspectQuery(
                        rawInput = rawQuery,
                        project = project,
                        currentTimeMs = currentTimeMsState.value,
                        lastStatus = effectsApplyState.statusLine,
                        lastWarnings = effectsApplyState.warnings,
                        detectedBeatsMs = liveDetectedBeatsMs,
                        strongBeatsMs = liveStrongBeatsMs
                    )
                },
                onExportContactSheet = { onDone ->
                    debugUiScope.launch {
                        val res = com.neurasamu.build.neura_dub.media.AiVisualDebugEngine.exportContactSheetPng(
                            context = context,
                            project = project
                        )
                        onDone(res.message)
                    }
                },
                onScanSubjectBboxes = { onDone ->
                    debugUiScope.launch {
                        val count = com.neurasamu.build.neura_dub.media.AiVisualDebugEngine.scanAndCacheProjectSubjects(
                            context = context,
                            project = project
                        )
                        onDone("Scanned subject_bbox & face_center for $count clip(s). Output JSON refreshed!")
                    }
                },
                initialJsonCode = project.editState.activeEffectsJson,
                savedPresets = savedEffectsPresets,
                applyState = effectsApplyState,
                canRevertBake = canRevertBake,
                onRevertLastBake = onRevertLastBake,
                onApplyJson = onApplyMakeEffects,
                onResetEffects = onResetMakeEffects,
                onSavePreset = onSaveEffectsPreset,
                onDeletePreset = onDeleteEffectsPreset,
                onClearStatus = onClearEffectsApplyState,
                onClose = onConfirmToolEditSession,
                mcpAgentState = uiState.mcpAgentState,
                aiProviderState = uiState.aiProviderState,
                virtualStorageMyCount = uiState.virtualStorageMyCount,
                virtualStorageRefCount = uiState.virtualStorageRefCount,
                onSendMcpMessage = coreCallbacks.onSendMcpMessage,
                onStopMcpAgent = coreCallbacks.onStopMcpAgent,
                onClearMcpChat = coreCallbacks.onClearMcpChat,
                onOpenMcpWorkspace = coreCallbacks.onOpenMcpWorkspaceFromEditor
            )
        }
    }

    if (showAddMusicSheet) {
        AddMusicBottomSheet(
            libraryItems = musicLibrary,
            onBrowseAudioPicked = onBrowseMusicPicked,
            onExtractAudioFromVideo = onExtractAudioFromExternalVideo,
            onOpenInAppExtractVideoPicker = {
                onCloseAddMusicSheet()
                showExtractVideoPicker = true
            },
            onUseMusicItem = onUseMusicLibraryItem,
            onDismiss = onCloseAddMusicSheet
        )
    }

    val transitionIdx = activeTransitionDotIndex
    if (transitionIdx != null && transitionIdx in 0 until effectiveClips.lastIndex) {
        val seamClip = effectiveClips[transitionIdx]
        ModalBottomSheet(
            onDismissRequest = { activeTransitionDotIndex = null },
            containerColor = StudioSurfaceElevated
        ) {
            ClipTransitionSheetContent(
                clipIndex = transitionIdx,
                currentType = seamClip.transitionOutType,
                currentDurationMs = seamClip.transitionOutDurationMs,
                onSelectTransition = { tType, tDur ->
                    onSetClipTransition(transitionIdx, tType, tDur)
                },
                onApplyAllTransitions = { tType, tDur ->
                    onApplyAllClipTransitions(tType, tDur)
                    activeTransitionDotIndex = null
                },
                onClose = { activeTransitionDotIndex = null }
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
        }
    }
}

@Composable
private fun EditorTopBar(
    project: StudioProject,
    selectedAudioClip: AudioClipItem?,
    watermarkEditorOpen: Boolean,
    watermarkEnabled: Boolean,
    onBackClick: () -> Unit,
    onToggleWatermarkEditor: () -> Unit,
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
                        text = "$clipCount Clip(s) • 48kHz Master",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(if (watermarkEditorOpen) StudioCyan.copy(alpha = 0.22f) else StudioSurfaceElevated)
                .border(
                    1.dp,
                    when {
                        watermarkEditorOpen -> StudioCyan
                        watermarkEnabled -> StudioCyan.copy(alpha = 0.45f)
                        else -> StudioBorder
                    },
                    RoundedCornerShape(9.dp)
                )
                .clickable(onClick = onToggleWatermarkEditor)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = StudioIcons.WatermarkBadge,
                contentDescription = "Watermark",
                tint = if (watermarkEditorOpen || watermarkEnabled) StudioCyan else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "WM",
                style = MaterialTheme.typography.labelSmall,
                color = if (watermarkEditorOpen || watermarkEnabled) StudioCyan else TextSecondary,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Button(
            onClick = onExportClick,
            shape = RoundedCornerShape(11.dp),
            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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
    masterAudioEngine: MasterAudioMixerEngine,
    isPlaying: Boolean,
    isRecordingDub: Boolean,
    isDspCacheRendering: Boolean,
    perfTelemetry: PerfTelemetryState,
    countdownSeconds: Int,
    isVideoClipSelected: Boolean,
    isCanvasToolActive: Boolean,
    isCameraToolActive: Boolean = false,
    isCropToolActive: Boolean = false,
    onUpdateCrop: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    activePipCropTarget: PipClipItem? = null,
    onUpdatePipCrop: (String, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    isMaskToolActive: Boolean = false,
    selectedMaskLayerId: String? = null,
    activePipMaskTarget: PipClipItem? = null,
    editingPipBadgeLabel: String? = null,
    isPipToolMode: Boolean = false,
    isKeyframeToolMode: Boolean = false,
    onUpsertKeyframeTransform: (Long, Float, Float, Float, Float) -> Unit = { _, _, _, _, _ -> },
    isTrackToolMode: Boolean = false,
    trackSeedX: Float = 0.5f,
    trackSeedY: Float = 0.45f,
    onUpdateTrackSeed: (Float, Float) -> Unit = { _, _ -> },
    selectedPipClipId: String? = null,
    onSelectPipClip: (String?) -> Unit = {},
    onOpenPipEdit: () -> Unit = {},
    onDeletePipClip: (String) -> Unit = {},
    onUpdatePipClip: (String, (PipClipItem) -> PipClipItem) -> Unit = { _, _ -> },
    onUpdateMask: ((EffectsMaskLayer) -> EffectsMaskLayer) -> Unit = {},
    bypassColorAdjust: Boolean = false,
    isTextToolMode: Boolean = false,
    selectedTextClipId: String? = null,
    onSelectTextClip: (String?) -> Unit = {},
    onEditTextClip: (String) -> Unit = {},
    onDeleteTextClip: (String) -> Unit = {},
    onUpdateTextClip: (String, (TextClipItem) -> TextClipItem) -> Unit = { _, _ -> },
    isStickyToolMode: Boolean = false,
    selectedStickyClipId: String? = null,
    onSelectStickyClip: (String?) -> Unit = {},
    onEditStickyClip: (String) -> Unit = {},
    onDeleteStickyClip: (String) -> Unit = {},
    onUpdateStickyClip: (String, (StickyClipItem) -> StickyClipItem) -> Unit = { _, _ -> },
    colorPickerTargetLabel: String? = null,
    colorPickerInitialHex: Long = 0xFFFFFFFFL,
    onColorPickerSampled: (Long) -> Unit = {},
    onColorPickerDismiss: () -> Unit = {},
    isMainChromaReticleActive: Boolean = false,
    onMainChromaColorSampled: (Long) -> Unit = {},
    onDismissMainChromaReticle: () -> Unit = {},
    isPipChromaReticleActive: Boolean = false,
    onPipChromaColorSampled: (Long) -> Unit = {},
    onDismissPipChromaReticle: () -> Unit = {},
    liveMicAmplitude: Float,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onPerfTelemetryTick: (Long?, Long?, Int, Int, Float, Long) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onCanvasGestureTransform: (Float, Float, Float) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onPlaybackCompleted: () -> Unit,
    multiTrackBridge: MultiTrackStageBridge? = null,
    onPlayerError: (String) -> Unit
) {
    val state = project.editState
    val isAudioOnly = project.mode == ProjectMode.AUDIO_ONLY
    val clips = project.effectiveVideoClips()
    val hasRealVideo = !isAudioOnly && clips.any { !it.uriString.isNullOrBlank() }

    val resolvedRatioFloat = if (isCropToolActive) project.primaryNativeAspectRatio() else project.resolvedCanvasAspectRatio()
    val stageModifier = if (isAudioOnly) {
        Modifier
            .fillMaxWidth()
            .height(190.dp)
    } else {
        Modifier
            .aspectRatio(resolvedRatioFloat, matchHeightConstraintsFirst = resolvedRatioFloat < 1f)
    }

    val hasTrueBlendLayers = remember(state.pipClips, state.activeEffectsPlan) {
        state.pipClips.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) } ||
            (state.activeEffectsPlan?.overlayLayers?.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) } == true) ||
            (state.activeEffectsPlan?.visualEffects?.any { fx ->
                fx.compoundOverlays.any { GpuBlendModeEngine.isTrueBlend(it.blendMode) }
            } == true)
    }

    Box(
        modifier = stageModifier
            .clip(RoundedCornerShape(12.dp))
            .graphicsLayer {
                compositingStrategy = if (hasTrueBlendLayers) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .background(Color.Black)
            .border(
                width = 1.dp,
                color = Color(0xFF2D2D2D),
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
                isCanvasGestureEnabled = isCanvasToolActive,
                isCropToolActive = isCropToolActive,
                onUpdateCrop = onUpdateCrop,
                isMaskToolActive = isMaskToolActive,
                selectedMaskLayerId = selectedMaskLayerId,
                onUpdateMask = onUpdateMask,
                isPlaying = isPlaying,
                isProxyReady = perfTelemetry.isProxyReady,
                bypassColorAdjust = bypassColorAdjust,
                currentTimeMsState = currentTimeMsState,
                playbackController = playbackController,
                masterAudioEngine = masterAudioEngine,
                getCurrentGlobalTimeMs = { currentTimeMsState.value },
                onPlayerReadyChanged = onPlayerReadyChanged,
                onPerfTelemetryTick = onPerfTelemetryTick,
                onClipMetadataResolved = onClipMetadataResolved,
                onCanvasGestureTransform = onCanvasGestureTransform,
                onAdvanceToClipIndex = onAdvanceToClipIndex,
                onFrameTimeUpdate = onFrameTimeUpdate,
                onPlaybackCompleted = onPlaybackCompleted,
                onPlayerError = onPlayerError,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Phase 1 rule: NEVER show a blocking "Preparing video" overlay — original plays immediately & swaps silently!

        if (isCanvasToolActive && !isAudioOnly) {
            Text(
                text = "Pinch to zoom in.",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            )
        }

        if (perfTelemetry.overlayVisible) {
            StudioPerfOverlay(
                perf = perfTelemetry,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .fillMaxWidth(0.92f)
            )
        }

        // DSP sync status now shown in compact left transport pill

        if (!isAudioOnly) {
            val depthCutoutsActive = !bypassColorAdjust && (state.activeEffectsPlan?.cutoutReveals?.isNotEmpty() == true)
            val behindSubjectTexts = if (depthCutoutsActive) {
                state.textClips.filter { it.zOrder == "behind_subject" }.sortedBy { it.laneIndex }
            } else {
                emptyList()
            }
            val foregroundTexts = if (depthCutoutsActive) {
                state.textClips.filter { it.zOrder != "behind_subject" }
            } else {
                state.textClips
            }
            val mergedStageEffectsPlan = remember(state.activeEffectsPlan, clips) {
                com.neurasamu.build.neura_dub.media.EffectsMotionEngine.mergeClipTransitions(
                    state.activeEffectsPlan,
                    clips
                )
            }
            EffectsStageOverlay(
                effectsPlan = mergedStageEffectsPlan,
                currentTimeMsState = currentTimeMsState,
                bypassEffects = bypassColorAdjust,
                behindTextClips = behindSubjectTexts,
                modifier = Modifier.fillMaxSize()
            )
            TextStageOverlay(
                textClips = foregroundTexts,
                currentTimeMsState = currentTimeMsState,
                isTextModeActive = isTextToolMode,
                selectedTextClipId = selectedTextClipId,
                onSelectTextClip = onSelectTextClip,
                onEditTextClip = onEditTextClip,
                onDeleteTextClip = onDeleteTextClip,
                onUpdateTextClip = onUpdateTextClip,
                modifier = Modifier.fillMaxSize()
            )
            StickyStageOverlay(
                stickyClips = state.stickyClips,
                currentTimeMsState = currentTimeMsState,
                isStickyModeActive = isStickyToolMode,
                selectedStickyClipId = selectedStickyClipId,
                onSelectStickyClip = onSelectStickyClip,
                onEditStickyClip = onEditStickyClip,
                onDeleteStickyClip = onDeleteStickyClip,
                onUpdateStickyClip = onUpdateStickyClip,
                modifier = Modifier.fillMaxSize()
            )
            SaMuDubWatermarkOverlay(
                state = state,
                currentTimeMsState = currentTimeMsState,
                modifier = Modifier.fillMaxSize()
            )
            InteractivePipStageOverlay(
                pipClips = state.pipClips,
                currentTimeMsState = currentTimeMsState,
                isPlaying = isPlaying,
                isPipToolMode = isPipToolMode,
                selectedPipId = selectedPipClipId,
                onSelectPip = onSelectPipClip,
                onOpenEditSubPanel = onOpenPipEdit,
                onDeletePip = onDeletePipClip,
                onUpdatePip = onUpdatePipClip,
                modifier = Modifier.fillMaxSize()
            )
            // Build 26: Full-Screen PiP Crop reusing exact InteractiveCropBoxOverlay (main video untouched!)
            if (activePipCropTarget != null) {
                val cropCtx = LocalContext.current
                val liveCropMs by currentTimeMsState.collectAsState()
                val frameBucket = liveCropMs / 150L
                val cropBmpState = remember(activePipCropTarget.id, activePipCropTarget.uriString) {
                    mutableStateOf<android.graphics.Bitmap?>(null)
                }
                LaunchedEffect(activePipCropTarget.id, activePipCropTarget.uriString, frameBucket) {
                    val bmp = withContext(Dispatchers.IO) {
                        PipLayerRenderer.getPipBitmapAt(cropCtx, activePipCropTarget, liveCropMs)
                    }
                    if (bmp != null && !bmp.isRecycled) {
                        cropBmpState.value = bmp
                    }
                }
                val dispBmp = cropBmpState.value
                val srcW = dispBmp?.width?.coerceAtLeast(1) ?: (1080f * activePipCropTarget.aspectRatio.coerceIn(0.25f, 3.5f)).roundToInt().coerceAtLeast(100)
                val srcH = dispBmp?.height?.coerceAtLeast(1) ?: 1080
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (dispBmp != null && !dispBmp.isRecycled) {
                        Image(
                            bitmap = dispBmp.asImageBitmap(),
                            contentDescription = "Crop PIP",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = activePipCropTarget.rotationDeg
                                    scaleX = if (activePipCropTarget.flipHorizontal) -1f else 1f
                                }
                        )
                    }
                    InteractiveCropBoxOverlay(
                        cropLeft = activePipCropTarget.cropLeft,
                        cropTop = activePipCropTarget.cropTop,
                        cropRight = activePipCropTarget.cropRight,
                        cropBottom = activePipCropTarget.cropBottom,
                        cropAspectPreset = activePipCropTarget.cropAspectPreset,
                        sourceWidth = srcW,
                        sourceHeight = srcH,
                        onCropChange = { l, t, r, b ->
                            onUpdatePipCrop(activePipCropTarget.id, l, t, r, b)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            // Build 26: Interactive PiP Mask reusing exact InteractiveMaskStageOverlay positioned on PiP box
            if (activePipMaskTarget != null) {
                val liveMaskMs by currentTimeMsState.collectAsState()
                val resolvedPip = UniversalKeyframeEngine.resolvePipClipAt(activePipMaskTarget, liveMaskMs)
                val resolvedMask = (activePipMaskTarget.effectsPlan?.maskLayers?.find { it.id == selectedMaskLayerId } ?: activePipMaskTarget.effectsPlan?.maskLayers?.lastOrNull())?.let {
                    UniversalKeyframeEngine.resolveMaskAt(it, liveMaskMs)
                }
                if (resolvedMask != null) {
                    val densityMask = LocalDensity.current
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val stW = with(densityMask) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val stH = with(densityMask) { maxHeight.toPx() }.coerceAtLeast(1f)
                        val (bwPx, bhPx) = PipLayerRenderer.computePipBoxSizePx(resolvedPip, stW, stH)
                        val bwDp = with(densityMask) { bwPx.toDp() }
                        val bhDp = with(densityMask) { bhPx.toDp() }
                        val leftPx = resolvedPip.x * stW - bwPx * 0.5f
                        val topPx = resolvedPip.y * stH - bhPx * 0.5f
                        Box(
                            modifier = Modifier
                                .size(bwDp, bhDp)
                                .graphicsLayer {
                                    translationX = leftPx
                                    translationY = topPx
                                    rotationZ = resolvedPip.rotationDeg
                                }
                        ) {
                            InteractiveMaskStageOverlay(
                                activeMask = resolvedMask,
                                onUpdateMask = onUpdateMask,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
            if (!editingPipBadgeLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC0D1B2A))
                        .border(1.dp, StudioCyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "PIP · ${editingPipBadgeLabel.take(22)}",
                        color = StudioCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            if (multiTrackBridge != null && multiTrackBridge.tracks.isNotEmpty()) {
                MultiTrackStageOverlay(
                    bridge = multiTrackBridge,
                    currentTimeMsState = currentTimeMsState,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isCameraToolActive) {
                val camClip = state.videoClips.getOrNull(activeClipIndex) ?: state.videoClips.firstOrNull()
                val camClipRatio = camClip?.nativeAspectRatio() ?: resolvedRatioFloat
                CameraStageOverlay(
                    panX = camClip?.canvasPanX ?: 0f,
                    panY = camClip?.canvasPanY ?: 0f,
                    zoom = camClip?.canvasZoom ?: 1.0f,
                    rotationDeg = camClip?.canvasRotationDeg ?: 0f,
                    clipAspectRatio = camClipRatio,
                    canvasAspectRatio = resolvedRatioFloat,
                    isFitMode = (camClip?.canvasFitMode ?: "fit") == "fit",
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isKeyframeToolMode) {
                KeyframeStageOverlay(
                    keyframes = state.activeEffectsPlan?.cameraKeyframes.orEmpty(),
                    currentTimeMsState = currentTimeMsState,
                    onUpsertTransformAtTime = onUpsertKeyframeTransform,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isTrackToolMode) {
                MotionTrackStageOverlay(
                    seedX = trackSeedX,
                    seedY = trackSeedY,
                    onSeedChange = onUpdateTrackSeed,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (colorPickerTargetLabel != null) {
                VideoStageColorEyedropperOverlay(
                    clips = clips,
                    activeClipIndex = activeClipIndex,
                    currentTimeMsState = currentTimeMsState,
                    targetLabel = colorPickerTargetLabel,
                    initialColorHex = colorPickerInitialHex,
                    onColorPicked = onColorPickerSampled,
                    onDismiss = onColorPickerDismiss,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isMainChromaReticleActive) {
                val activeC = clips.getOrNull(activeClipIndex) ?: clips.firstOrNull()
                val liveRetMs by currentTimeMsState.collectAsState()
                ChromaKeyReticleStageOverlay(
                    sourceUriOrPath = activeC?.playbackSourceString() ?: activeC?.exportSourceString(),
                    isPhoto = activeC?.isPhoto == true,
                    sourceDurationMs = activeC?.durationMs ?: 1000L,
                    trimStartRatio = activeC?.trimStartRatio ?: 0f,
                    sampleTimeMs = liveRetMs,
                    sampledColorHex = activeC?.chromaKeyColorHex ?: 0xFF00FF00L,
                    badgeLabel = "Drag reticle on background color",
                    onSampleColorHex = onMainChromaColorSampled,
                    onDismiss = onDismissMainChromaReticle,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isPipChromaReticleActive) {
                val selPip = state.pipClips.find { it.id == selectedPipClipId }
                val liveRetMs by currentTimeMsState.collectAsState()
                if (selPip != null) {
                    ChromaKeyReticleStageOverlay(
                        sourceUriOrPath = selPip.uriString,
                        isPhoto = selPip.isPhoto,
                        sourceDurationMs = selPip.durationMs,
                        trimStartRatio = 0f,
                        sampleTimeMs = (liveRetMs - selPip.startTimeMs).coerceAtLeast(0L),
                        sampledColorHex = selPip.chromaKeyColorHex,
                        badgeLabel = "Drag reticle on PIP chroma color",
                        onSampleColorHex = onPipChromaColorSampled,
                        onDismiss = onDismissPipChromaReticle,
                        modifier = Modifier.fillMaxSize()
                    )
                }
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
        } else if (false && isRecordingDub) {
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

        // Big Animated Scale-Fade 3-2-1 Countdown Overlay on Preview
        if (countdownSeconds > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = countdownSeconds,
                    transitionSpec = {
                        (scaleIn(initialScale = 1.45f, animationSpec = tween(260)) + fadeIn(tween(220)))
                            .togetherWith(fadeOut(tween(150)))
                    },
                    label = "CountdownScaleFade"
                ) { sec ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = sec.toString(),
                            color = StudioAmber,
                            fontSize = 72.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Tap record button to cancel",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp
                        )
                    }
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
    isRecordMode: Boolean = false,
    isFilterAdjustMode: Boolean = false,
    isCompareOriginalHeld: Boolean = false,
    onCompareHoldChanged: (Boolean) -> Unit = {},
    isRecordingDub: Boolean = false,
    canPlayNow: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    isPlaying: Boolean,
    backgroundTaskLabel: String? = null,
    backgroundTaskPercent: Int? = null,
    canCancelBackgroundTask: Boolean = false,
    onCancelBackgroundTask: () -> Unit = {},
    onDockBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onKeyframeClick: () -> Unit,
    keyframeSlot: (@Composable () -> Unit)? = null
) {
    // Record Mode transport bar: centered Play icon when not recording, clean minimal strip when recording (1000200986-1000200988)
    if (isRecordMode) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(Color(0xFF1A1A1A)),
            contentAlignment = Alignment.Center
        ) {
            if (!isRecordingDub) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canPlayNow, onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) StudioIcons.Pause else StudioIcons.Play,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        return
    }

    val showCheckmarkDone = dockLevel == DockLevel.VIDEO_TOOLS || dockLevel == DockLevel.AUDIO_TOOLS

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        var showStopTaskDialog by remember { mutableStateOf(false) }
        if (showStopTaskDialog && backgroundTaskLabel != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showStopTaskDialog = false },
                containerColor = Color(0xFF1F1F26),
                title = {
                    Text(
                        text = "Stop '${backgroundTaskLabel.substringBefore("(").trim()}'?",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = "This background process is still running. Stop it now?",
                        color = Color(0xFFB5B5C4),
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            showStopTaskDialog = false
                            onCancelBackgroundTask()
                        }
                    ) {
                        Text("Stop", color = StudioRose, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { showStopTaskDialog = false }
                    ) {
                        Text("Cancel", color = Color(0xFFD0D0DC))
                    }
                }
            )
        }

        // Left: Compact [spinner 10% | ×] progress pill when heavy task runs, else Undo / Redo
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (backgroundTaskLabel != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF282832))
                        .border(1.dp, Color(0xFF3E3E4E), RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        color = StudioCyan,
                        strokeWidth = 1.8.dp
                    )
                    val shortTag = backgroundTaskLabel.substringBefore("(").trim().take(10)
                    Text(
                        text = if (backgroundTaskPercent != null) "$shortTag ${backgroundTaskPercent}%" else shortTag.ifBlank { "Sync" },
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (canCancelBackgroundTask) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3E3E4E))
                                .clickable { showStopTaskDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.CloseCross,
                                contentDescription = "Stop Task",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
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
                    tint = if (canUndo) Color.White else Color(0xFF4F4F4F),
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
                    tint = if (canRedo) Color.White else Color(0xFF4F4F4F),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Center: Strictly locked center Play / Pause icon (never shifts when keyframe/curve buttons appear!)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(36.dp)
                .clip(CircleShape)
                .clickable(enabled = canPlayNow, onClick = onTogglePlay),
            contentAlignment = Alignment.Center
        ) {
            if (!canPlayNow) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) StudioIcons.Pause else StudioIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Right: Keyframe / Fullscreen + clean white ✓ checkmark (exact InShot 1000200985.jpg)
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (keyframeSlot != null) {
                keyframeSlot()
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onKeyframeClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.KeyframeDiamond,
                        contentDescription = "Keyframes",
                        tint = if (isVideoClipSelected) Color(0xFFFFD54F) else Color(0xFF707070),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            if (isFilterAdjustMode && !isFullscreenPreview) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isCompareOriginalHeld) StudioCyan.copy(alpha = 0.25f) else Color.Transparent)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                onCompareHoldChanged(true)
                                try {
                                    waitForUpOrCancellation()
                                } finally {
                                    onCompareHoldChanged(false)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CompareBeforeAfter,
                        contentDescription = "Compare original",
                        tint = if (isCompareOriginalHeld) StudioCyan else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (showCheckmarkDone || isFullscreenPreview) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDockBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = StudioIcons.CheckMark, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleFullscreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CropFrame,
                        contentDescription = "Fullscreen Preview",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
    selectedPipClipId: String? = null,
    selectedAudioClip: AudioClipItem?,
    isVideoClipSelected: Boolean,
    canSplitAudio: Boolean,
    project: StudioProject,
    currentTimeMsState: StateFlow<Long>? = null,
    filmstripThumbs: List<android.graphics.Bitmap> = emptyList(),
    onSeekMs: (Long) -> Unit = {},
    videoToolsListState: LazyListState = rememberLazyListState(),
    audioToolsListState: LazyListState = rememberLazyListState(),
    isMicWarmed: Boolean,
    isRecordingDub: Boolean,
    countdownSeconds: Int,
    recordTimerEnabled: Boolean,
    muteOthersWhileRecording: Boolean,
    globalSyncOffsetMs: Int,
    onOpenVideoEdit: () -> Unit,
    onOpenAudioEdit: () -> Unit,
    onOpenAiEdit: () -> Unit = {},
    onSelectVideoTool: (VideoTool) -> Unit,
    onSelectAudioTool: (AudioTool) -> Unit,
    onDockBackClick: () -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onWarmUpMic: () -> Unit,
    onReleaseMicWarmUp: () -> Unit,
    onToggleRecordTimer: () -> Unit,
    onSetMuteOthersWhileRecording: (Boolean) -> Unit,
    onSetGlobalSyncOffsetMs: (Int) -> Unit,
    onStartDubRecordingWithTimer: () -> Unit,
    onStartDubRecordingImmediate: () -> Unit,
    onCancelCountdown: () -> Unit,
    hasRecordedTake: Boolean = false,
    onStopDubRecording: () -> Unit,
    onResetDubRecording: () -> Unit = {},
    onCancelDubRecordingAndClose: () -> Unit = {},
    onConfirmToolEditSession: () -> Unit = {},
    onCancelToolEditSession: () -> Unit = {},
    onMicPermissionDenied: () -> Unit,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit,
    onSelectCanvasPreset: (String, String) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    applyFxToAllRecordings: Boolean,
    onSetApplyFxToAllRecordings: (Boolean) -> Unit,
    onSetAudioClipVolumeLive: (Float, Boolean) -> Unit,
    onSetAudioClipSpeed: (Float) -> Unit,
    onSetAudioClipKeepPitch: (Boolean) -> Unit,
    onSetVideoClipSpeed: (Float) -> Unit,
    onSetVideoClipKeepPitch: (Boolean) -> Unit,
    onSetVideoClipSmoothSlowMo: (Boolean) -> Unit = {},
    onSetVideoClipStabilizeLevel: (String) -> Unit = {},
    trackSeedX: Float = 0.5f,
    trackSeedY: Float = 0.45f,
    onResetTrackSeed: () -> Unit = {},
    onRunAutoReframe: (String, Float) -> Unit = { _, _ -> },
    onRunMotionTrack: (String, String, Float, Float, Long, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onSetPhotoDurationMs: (Long) -> Unit = {},
    onApplyAllPhotoDurationMs: (Long) -> Unit = {},
    onApplyAudioPreset: (VoiceFxPreset) -> Unit,
    onUpdateSelectedAudioEqBand: (Int, Float) -> Unit,
    onResetSelectedAudioEq: () -> Unit,
    onUpdateSelectedAudioPitch: (Float) -> Unit,
    onUpdateSelectedAudioFx: ((ClipFxState) -> ClipFxState) -> Unit,
    onUpdateSelectedAudioClip: ((AudioClipItem) -> AudioClipItem) -> Unit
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
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RootDockButton(
                        modifier = Modifier.weight(1f),
                        title = "Video Edit",
                        subtitle = "Cut, FX, Text",
                        icon = StudioIcons.VideoFilm,
                        accent = StudioCyan,
                        onClick = onOpenVideoEdit
                    )
                    RootDockButton(
                        modifier = Modifier.weight(1f),
                        title = "Audio Edit",
                        subtitle = "Music, Mic, EQ",
                        icon = StudioIcons.MicStudio,
                        accent = StudioAmber,
                        onClick = onOpenAudioEdit
                    )
                    RootDockButton(
                        modifier = Modifier.weight(1f),
                        title = "AI Edit",
                        subtitle = "MCP Agent",
                        icon = StudioIcons.SparklesMagic,
                        accent = StudioViolet,
                        onClick = onOpenAiEdit
                    )
                }
            }

            DockLevel.VIDEO_TOOLS -> {
                val canDelete = project.editState.videoClips.size > 1
                ZeroLagVideoToolsRibbon(
                    listState = videoToolsListState,
                    canDelete = canDelete,
                    onSelectVideoTool = onSelectVideoTool
                )
            }

            // EXACT AUDIO MODE TOOLBAR: [Music] [Record] | [Edit] [Volume] [Split] [Delete] [Speed] [EQ] [Copy] [Duplicate]
            DockLevel.AUDIO_TOOLS -> {
                ZeroLagAudioToolsRibbon(
                    listState = audioToolsListState,
                    hasSelectedAudio = selectedAudioClip != null,
                    canSplitAudio = canSplitAudio,
                    onSelectAudioTool = onSelectAudioTool
                )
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
                            selectedPipClipId = selectedPipClipId,
                            totalDurationMs = project.effectiveTotalDurationMs().coerceAtLeast(1000L),
                            currentTimeMsState = currentTimeMsState,
                            filmstripThumbs = filmstripThumbs,
                            onSeekMs = onSeekMs,
                            onSelectCanvasPreset = onSelectCanvasPreset,
                            onSetCanvasZoom = onSetCanvasZoom,
                            onResetCanvasFraming = onResetCanvasFraming,
                            onSetVideoClipSpeed = onSetVideoClipSpeed,
                            onSetVideoClipKeepPitch = onSetVideoClipKeepPitch,
            onSetVideoClipSmoothSlowMo = onSetVideoClipSmoothSlowMo,
                    onSetVideoClipStabilizeLevel = onSetVideoClipStabilizeLevel,
                            trackSeedX = trackSeedX,
                            trackSeedY = trackSeedY,
                            onResetTrackSeed = onResetTrackSeed,
                            onRunAutoReframe = onRunAutoReframe,
                            onRunMotionTrack = onRunMotionTrack,
                            onSetPhotoDurationMs = onSetPhotoDurationMs,
                            onApplyAllPhotoDurationMs = onApplyAllPhotoDurationMs,
                            onOpenCropTool = { onSelectVideoTool(VideoTool.CROP) },
                            onCloseToolDetail = onConfirmToolEditSession,
                            onCancelToolDetail = onCancelToolEditSession,
                            onUpdateEdit = onUpdateEdit
                        )
                    } else if (activeAudioTool != null) {
                        AudioToolDetailPanel(
                            tool = activeAudioTool,
                            selectedClip = selectedAudioClip,
                            isMicWarmed = isMicWarmed,
                            isRecordingDub = isRecordingDub,
                            countdownSeconds = countdownSeconds,
                            recordTimerEnabled = recordTimerEnabled,
                            muteOthersWhileRecording = muteOthersWhileRecording,
                            globalSyncOffsetMs = globalSyncOffsetMs,
                            onWarmUpMic = onWarmUpMic,
                            onReleaseMicWarmUp = onReleaseMicWarmUp,
                            onToggleRecordTimer = onToggleRecordTimer,
                            onSetMuteOthersWhileRecording = onSetMuteOthersWhileRecording,
                            onSetGlobalSyncOffsetMs = onSetGlobalSyncOffsetMs,
                            onStartDubRecordingWithTimer = onStartDubRecordingWithTimer,
                            onStartDubRecordingImmediate = onStartDubRecordingImmediate,
                            onCancelCountdown = onCancelCountdown,
                            hasRecordedTake = hasRecordedTake,
                            onStopDubRecording = onStopDubRecording,
                            onResetDubRecording = onResetDubRecording,
                            onCancelDubRecordingAndClose = onCancelDubRecordingAndClose,
                            onMicPermissionDenied = onMicPermissionDenied,
                            onCancelPanel = onCancelToolEditSession,
                            onClosePanel = onConfirmToolEditSession,
                            applyFxToAllRecordings = applyFxToAllRecordings,
                            onSetApplyFxToAllRecordings = onSetApplyFxToAllRecordings,
                            onSetAudioClipVolumeLive = onSetAudioClipVolumeLive,
                            onSetAudioClipSpeed = onSetAudioClipSpeed,
                            onSetAudioClipKeepPitch = onSetAudioClipKeepPitch,
                            onApplyAudioPreset = onApplyAudioPreset,
                            onUpdateSelectedAudioEqBand = onUpdateSelectedAudioEqBand,
                            onResetSelectedAudioEq = onResetSelectedAudioEq,
                            onUpdateSelectedAudioPitch = onUpdateSelectedAudioPitch,
                            onUpdateSelectedAudioFx = onUpdateSelectedAudioFx,
                            onToggleSelectedClipEnhance = onToggleSelectedClipEnhance,
                            onUpdateSelectedClip = onUpdateSelectedAudioClip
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
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(7.dp))
        Column {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

private val CACHED_VIDEO_RIBBON_TOOLS: List<VideoTool> = VideoTool.entries.filter { it != VideoTool.KEYFRAME }
private val CACHED_AUDIO_CLIP_TOOLS: List<AudioTool> = listOf(
    AudioTool.EDIT,
    AudioTool.VOLUME,
    AudioTool.SPLIT,
    AudioTool.DELETE,
    AudioTool.SPEED,
    AudioTool.EQ,
    AudioTool.COPY,
    AudioTool.DUPLICATE
)

/** Build 24: Decoupled, pre-warmed zero-lag Tools Ribbon — never recomposes on playback ticks or builds ImageVectors mid-fling. */
@Composable
private fun ZeroLagVideoToolsRibbon(
    listState: LazyListState,
    canDelete: Boolean,
    onSelectVideoTool: (VideoTool) -> Unit
) {
    val latestSelect by rememberUpdatedState(onSelectVideoTool)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            CACHED_VIDEO_RIBBON_TOOLS.forEach { videoToolIcon(it) }
        }
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = CACHED_VIDEO_RIBBON_TOOLS,
            key = { it.name },
            contentType = { "tool_tile" }
        ) { tool ->
            val enabled = if (tool == VideoTool.DELETE) canDelete else true
            val tint = when {
                tool == VideoTool.DELETE -> if (canDelete) StudioRose else Color(0xFF555555)
                tool == VideoTool.MAKE_EFFECTS || tool == VideoTool.TRACK || tool == VideoTool.SPLIT -> StudioCyan
                else -> Color.White
            }
            val icon = remember(tool) { videoToolIcon(tool) }
            val clickAction: () -> Unit = remember(tool) { { latestSelect(tool) } }
            ToolOptionTile(
                title = tool.title,
                icon = icon,
                accent = tint,
                enabled = enabled,
                onClick = clickAction
            )
        }
    }
}

@Composable
private fun ZeroLagAudioToolsRibbon(
    listState: LazyListState,
    hasSelectedAudio: Boolean,
    canSplitAudio: Boolean,
    onSelectAudioTool: (AudioTool) -> Unit
) {
    val latestSelect by rememberUpdatedState(onSelectAudioTool)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            AudioTool.entries.forEach { audioToolIcon(it) }
        }
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "MUSIC", contentType = "tool_tile") {
            ToolOptionTile(
                title = AudioTool.MUSIC.title,
                icon = remember { audioToolIcon(AudioTool.MUSIC) },
                accent = Color(0xFFC78BFF),
                enabled = true,
                onClick = remember<() -> Unit> { { latestSelect(AudioTool.MUSIC) } }
            )
        }
        item(key = "RECORD", contentType = "tool_tile") {
            ToolOptionTile(
                title = AudioTool.RECORD.title,
                icon = remember { audioToolIcon(AudioTool.RECORD) },
                accent = Color(0xFFFF6E63),
                enabled = true,
                onClick = remember<() -> Unit> { { latestSelect(AudioTool.RECORD) } }
            )
        }
        item(key = "SFX", contentType = "tool_tile") {
            ToolOptionTile(
                title = AudioTool.SFX.title,
                icon = remember { audioToolIcon(AudioTool.SFX) },
                accent = StudioCyan,
                enabled = true,
                onClick = remember<() -> Unit> { { latestSelect(AudioTool.SFX) } }
            )
        }
        item(key = "SWEEP", contentType = "tool_tile") {
            ToolOptionTile(
                title = AudioTool.SWEEP.title,
                icon = remember { audioToolIcon(AudioTool.SWEEP) },
                accent = Color(0xFF7CE8A5),
                enabled = true,
                onClick = remember<() -> Unit> { { latestSelect(AudioTool.SWEEP) } }
            )
        }
        item(key = "DIVIDER", contentType = "divider") {
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(1.dp)
                    .height(32.dp)
                    .background(Color(0xFF3A3A3A))
            )
        }
        items(
            items = CACHED_AUDIO_CLIP_TOOLS,
            key = { it.name },
            contentType = { "tool_tile" }
        ) { tool ->
            val toolEnabled = if (tool == AudioTool.SPLIT) canSplitAudio else hasSelectedAudio
            val tint = when {
                !toolEnabled -> Color(0xFF555555)
                tool == AudioTool.DELETE -> StudioRose
                tool == AudioTool.SPLIT -> StudioCyan
                else -> Color.White
            }
            val icon = remember(tool) { audioToolIcon(tool) }
            val clickAction: () -> Unit = remember(tool) { { latestSelect(tool) } }
            ToolOptionTile(
                title = tool.title,
                icon = icon,
                accent = tint,
                enabled = toolEnabled,
                onClick = clickAction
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
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (enabled) accent else Color(0xFF4F4F4F),
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            color = if (enabled) Color(0xFFE0E0E0) else Color(0xFF4F4F4F),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun VideoToolDetailPanel(
    tool: VideoTool,
    state: EditSnapshot,
    activeVideoClip: VideoClipItem?,
    selectedPipClipId: String? = null,
    totalDurationMs: Long = 5_000L,
    currentTimeMsState: StateFlow<Long>? = null,
    filmstripThumbs: List<android.graphics.Bitmap> = emptyList(),
    onSeekMs: (Long) -> Unit = {},
    onSelectCanvasPreset: (String, String) -> Unit,
    onSetCanvasZoom: (Float) -> Unit,
    onResetCanvasFraming: () -> Unit,
    onSetVideoClipSpeed: (Float) -> Unit,
    onSetVideoClipKeepPitch: (Boolean) -> Unit,
    onSetVideoClipSmoothSlowMo: (Boolean) -> Unit = {},
    onSetVideoClipStabilizeLevel: (String) -> Unit = {},
    trackSeedX: Float = 0.5f,
    trackSeedY: Float = 0.45f,
    onResetTrackSeed: () -> Unit = {},
    onRunAutoReframe: (String, Float) -> Unit = { _, _ -> },
    onRunMotionTrack: (String, String, Float, Float, Long, Boolean) -> Unit = { _, _, _, _, _, _ -> },
    onSetPhotoDurationMs: (Long) -> Unit = {},
    onApplyAllPhotoDurationMs: (Long) -> Unit = {},
    onCloseToolDetail: () -> Unit,
    onOpenCropTool: () -> Unit = {},
    onCancelToolDetail: () -> Unit = onCloseToolDetail,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (tool) {
            VideoTool.CANVAS -> {
                val liveCanvasMs = currentTimeMsState?.collectAsState()?.value ?: 0L
                val targetClip = run {
                    var cMs = 0L
                    var found: VideoClipItem? = null
                    for (vc in state.videoClips) {
                        val eMs = cMs + vc.visibleDurationMs().coerceAtLeast(1L)
                        if (liveCanvasMs < eMs) {
                            found = vc
                            break
                        }
                        cMs = eMs
                    }
                    found ?: activeVideoClip ?: state.videoClips.firstOrNull()
                }
                val targetClipId = targetClip?.id
                val clipRatio = targetClip?.nativeAspectRatio() ?: (16f / 9f)
                val canvasRatio = when (state.canvasPresetId) {
                    "1_1" -> 1f
                    "4_5" -> 4f / 5f
                    "9_16", "tiktok_9_16" -> 9f / 16f
                    "16_9" -> 16f / 9f
                    "3_4" -> 3f / 4f
                    "4_3" -> 4f / 3f
                    "2_3" -> 2f / 3f
                    "3_2" -> 3f / 2f
                    "235_1" -> 2.35f
                    "2_1" -> 2f
                    "1_2" -> 0.5f
                    else -> clipRatio
                }.coerceIn(0.15f, 4.0f)

                fun updateTargetClipFraming(transform: (VideoClipItem) -> VideoClipItem) {
                    onUpdateEdit { s ->
                        val updated = s.videoClips.map { c ->
                            if (c.id == targetClipId) transform(c) else c
                        }
                        s.copy(videoClips = updated)
                    }
                }

                CanvasToolPanel(
                    state = state,
                    activeClipZoom = targetClip?.canvasZoom ?: 1.0f,
                    activeClipFitMode = targetClip?.canvasFitMode ?: "fit",
                    clipAspectRatio = clipRatio,
                    canvasAspectRatio = canvasRatio,
                    onSelectPreset = onSelectCanvasPreset,
                    onSetZoom = { z ->
                        val cz = z.coerceIn(0.5f, 3.0f)
                        updateTargetClipFraming { it.copy(canvasZoom = cz) }
                    },
                    onAlignStartOrTop = {
                        updateTargetClipFraming { c ->
                            val z = c.canvasZoom.coerceIn(0.5f, 3.0f)
                            val isVert = clipRatio > canvasRatio + 0.015f
                            if (isVert) {
                                val drawnH = (canvasRatio / clipRatio) * z
                                val shift = if (drawnH <= 1f) -((1f - drawnH) * 0.5f) else ((drawnH - 1f) * 0.5f)
                                c.copy(canvasPanY = shift.coerceIn(-1.5f, 1.5f))
                            } else {
                                val drawnW = (clipRatio / canvasRatio).coerceAtMost(1f) * z
                                val shift = if (drawnW <= 1f) -((1f - drawnW) * 0.5f) else ((drawnW - 1f) * 0.5f)
                                c.copy(canvasPanX = shift.coerceIn(-1.5f, 1.5f))
                            }
                        }
                    },
                    onAlignEndOrBottom = {
                        updateTargetClipFraming { c ->
                            val z = c.canvasZoom.coerceIn(0.5f, 3.0f)
                            val isVert = clipRatio > canvasRatio + 0.015f
                            if (isVert) {
                                val drawnH = (canvasRatio / clipRatio) * z
                                val shift = if (drawnH <= 1f) ((1f - drawnH) * 0.5f) else -((drawnH - 1f) * 0.5f)
                                c.copy(canvasPanY = shift.coerceIn(-1.5f, 1.5f))
                            } else {
                                val drawnW = (clipRatio / canvasRatio).coerceAtMost(1f) * z
                                val shift = if (drawnW <= 1f) ((1f - drawnW) * 0.5f) else -((drawnW - 1f) * 0.5f)
                                c.copy(canvasPanX = shift.coerceIn(-1.5f, 1.5f))
                            }
                        }
                    },
                    onToggleFitFill = {
                        updateTargetClipFraming { c ->
                            val currentlyFilled = c.canvasFitMode != "fit" || c.canvasZoom > 1.04f
                            if (currentlyFilled) {
                                c.copy(canvasFitMode = "fit", canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f)
                            } else {
                                val fillRatio = maxOf(canvasRatio / clipRatio, clipRatio / canvasRatio)
                                val targetZ = if (fillRatio > 1.03f) fillRatio.coerceIn(1.0f, 3.0f) else 1.35f
                                c.copy(canvasFitMode = "fit", canvasZoom = targetZ, canvasPanX = 0f, canvasPanY = 0f)
                            }
                        }
                    },
                    onToggleMirrorEdges = {
                        onUpdateEdit { s -> s.copy(canvasMirrorEdges = !s.canvasMirrorEdges) }
                    },
                    onApplyAllClips = {
                        val srcZoom = targetClip?.canvasZoom ?: 1.0f
                        val srcPanX = targetClip?.canvasPanX ?: 0f
                        val srcPanY = targetClip?.canvasPanY ?: 0f
                        val srcFit = targetClip?.canvasFitMode ?: "fit"
                        onUpdateEdit { s ->
                            s.copy(
                                videoClips = s.videoClips.map { c ->
                                    c.copy(
                                        canvasZoom = srcZoom,
                                        canvasPanX = srcPanX,
                                        canvasPanY = srcPanY,
                                        canvasFitMode = srcFit
                                    )
                                }
                            )
                        }
                    },
                    hasKeyframeAtPlayhead = run {
                        val tNow = currentTimeMsState?.collectAsState()?.value ?: 0L
                        state.activeEffectsPlan?.cameraKeyframes?.any { kotlin.math.abs(it.timeMs - tNow) <= 75L } == true
                    },
                    keyframeCount = state.activeEffectsPlan?.cameraKeyframes?.size ?: 0,
                    onToggleCameraKeyframe = {
                        val tNow = currentTimeMsState?.value ?: 0L
                        val ctx = ContextKeyframeRouter.resolveState(
                            snapshot = state,
                            timeMs = tNow,
                            isVideoClipSelected = true,
                            isCanvasToolMode = true,
                            isTextToolMode = false,
                            selectedTextClipId = null,
                            isMaskToolMode = false,
                            isPipToolMode = false,
                            selectedPipClipId = null,
                            isEffectToolMode = false,
                            selectedEffectClipId = null,
                            isAnimToolMode = false,
                            selectedAnimClipId = null
                        )
                        onUpdateEdit { s -> ContextKeyframeRouter.toggleKeyframeAtPlayhead(s, tNow, ctx) }
                    },
                    onCancel = onCancelToolDetail,
                    onConfirmDone = onCloseToolDetail
                )
            }

            VideoTool.CAMERA -> {
                val targetClip = activeVideoClip ?: state.videoClips.firstOrNull()
                val liveCamMs = currentTimeMsState?.collectAsState()?.value ?: 0L
                val pipTarget: com.neurasamu.build.neura_dub.model.PipClipItem? = selectedPipClipId?.let { pid ->
                    state.pipClips.find { it.id == pid }
                }
                val isPipTarget = pipTarget != null
                val camKfs = if (isPipTarget) {
                    pipTarget!!.effectsPlan?.cameraKeyframes.orEmpty()
                } else {
                    state.activeEffectsPlan?.cameraKeyframes.orEmpty()
                }
                val hasKfNow = camKfs.any { kotlin.math.abs(it.timeMs - liveCamMs) <= 75L }
                fun updateCamClip(transform: (VideoClipItem) -> VideoClipItem) {
                    val tid = targetClip?.id ?: return
                    onUpdateEdit { s ->
                        val updated = s.videoClips.map { c -> if (c.id == tid) transform(c) else c }
                        var nextSnap = s.copy(videoClips = updated)
                        val afterClip = updated.find { it.id == tid }
                        if (afterClip != null && (nextSnap.activeEffectsPlan?.cameraKeyframes?.isNotEmpty() == true)) {
                            val (kfSnap, _) = com.neurasamu.build.neura_dub.ui.components.keyframes.upsertCameraKeyframe(nextSnap, liveCamMs) { k ->
                                k.copy(
                                    scale = afterClip.canvasZoom.coerceIn(0.1f, 5.0f),
                                    panX = afterClip.canvasPanX.coerceIn(-1.5f, 1.5f),
                                    panY = afterClip.canvasPanY.coerceIn(-1.5f, 1.5f),
                                    rotationDeg = afterClip.canvasRotationDeg.coerceIn(-180f, 180f)
                                )
                            }
                            nextSnap = kfSnap
                        }
                        nextSnap
                    }
                }
                fun updatePipCamClip(transform: (com.neurasamu.build.neura_dub.model.PipClipItem) -> com.neurasamu.build.neura_dub.model.PipClipItem) {
                    val pid = selectedPipClipId ?: return
                    onUpdateEdit { s ->
                        val curPip = s.pipClips.find { it.id == pid }
                        if (curPip != null) {
                            val transformedPip = transform(curPip)
                            val curPlan = transformedPip.effectsPlan
                            if (curPlan != null && curPlan.cameraKeyframes.isNotEmpty()) {
                                val fakeSnap = s.copy(activeEffectsPlan = curPlan)
                                val (kfSnap, _) = com.neurasamu.build.neura_dub.ui.components.keyframes.upsertCameraKeyframe(fakeSnap, liveCamMs) { k ->
                                    k.copy(
                                        scale = transformedPip.canvasZoom.coerceIn(0.1f, 5.0f),
                                        panX = transformedPip.canvasPanX.coerceIn(-1.5f, 1.5f),
                                        panY = transformedPip.canvasPanY.coerceIn(-1.5f, 1.5f),
                                        rotationDeg = transformedPip.canvasRotationDeg.coerceIn(-180f, 180f)
                                    )
                                }
                                val newPip = transformedPip.copy(effectsPlan = kfSnap.activeEffectsPlan)
                                s.copy(pipClips = s.pipClips.map { pc -> if (pc.id == pid) newPip else pc })
                            } else {
                                s.copy(pipClips = s.pipClips.map { pc -> if (pc.id == pid) transformedPip else pc })
                            }
                        } else {
                            s
                        }
                    }
                }
                fun applyCamPanX(v: Float) {
                    val cv = v.coerceIn(-1.5f, 1.5f)
                    if (isPipTarget) updatePipCamClip { it.copy(canvasPanX = cv) }
                    else updateCamClip { it.copy(canvasPanX = cv) }
                }
                fun applyCamPanY(v: Float) {
                    val cv = v.coerceIn(-1.5f, 1.5f)
                    if (isPipTarget) updatePipCamClip { it.copy(canvasPanY = cv) }
                    else updateCamClip { it.copy(canvasPanY = cv) }
                }
                fun applyCamZoom(v: Float) {
                    val cv = v.coerceIn(0.1f, 5.0f)
                    if (isPipTarget) updatePipCamClip { it.copy(canvasZoom = cv) }
                    else updateCamClip { it.copy(canvasZoom = cv) }
                }
                fun applyCamRot(v: Float) {
                    val cv = v.coerceIn(-180f, 180f)
                    if (isPipTarget) updatePipCamClip { it.copy(canvasRotationDeg = cv) }
                    else updateCamClip { it.copy(canvasRotationDeg = cv) }
                }
                val camPanX = if (isPipTarget) pipTarget!!.canvasPanX else (targetClip?.canvasPanX ?: 0f)
                val camPanY = if (isPipTarget) pipTarget!!.canvasPanY else (targetClip?.canvasPanY ?: 0f)
                val camZoom = if (isPipTarget) pipTarget!!.canvasZoom else (targetClip?.canvasZoom ?: 1.0f)
                val camRotDeg = if (isPipTarget) pipTarget!!.canvasRotationDeg else (targetClip?.canvasRotationDeg ?: 0f)
                CameraToolPanel(
                    panX = camPanX,
                    panY = camPanY,
                    zoom = camZoom,
                    rotationDeg = camRotDeg,
                    hasKeyframeAtPlayhead = hasKfNow,
                    keyframeCount = camKfs.size,
                    onPanXChange = { v -> applyCamPanX(v) },
                    onPanYChange = { v -> applyCamPanY(v) },
                    onZoomChange = { v -> applyCamZoom(v) },
                    onRotationChange = { v -> applyCamRot(v) },
                    onReset = {
                        if (isPipTarget) {
                            updatePipCamClip { it.copy(canvasPanX = 0f, canvasPanY = 0f, canvasZoom = 1.0f, canvasRotationDeg = 0f) }
                        } else {
                            updateCamClip { it.copy(canvasPanX = 0f, canvasPanY = 0f, canvasZoom = 1.0f, canvasRotationDeg = 0f) }
                        }
                    },
                    onToggleKeyframe = {
                        if (isPipTarget) {
                            val pid = selectedPipClipId
                            if (pid != null) {
                                onUpdateEdit { s ->
                                    val curPip = s.pipClips.find { it.id == pid }
                                    if (curPip != null) {
                                        val curPlan = curPip.effectsPlan ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "PiP Camera")
                                        val fakeSnap = s.copy(activeEffectsPlan = curPlan)
                                        val tNow = currentTimeMsState?.value ?: 0L
                                        val (kfSnap, _) = com.neurasamu.build.neura_dub.ui.components.keyframes.upsertCameraKeyframe(fakeSnap, tNow) { k ->
                                            k.copy(
                                                scale = curPip.canvasZoom.coerceIn(0.1f, 5.0f),
                                                panX = curPip.canvasPanX.coerceIn(-1.5f, 1.5f),
                                                panY = curPip.canvasPanY.coerceIn(-1.5f, 1.5f),
                                                rotationDeg = curPip.canvasRotationDeg.coerceIn(-180f, 180f)
                                            )
                                        }
                                        s.copy(pipClips = s.pipClips.map { pc ->
                                            if (pc.id == pid) pc.copy(effectsPlan = kfSnap.activeEffectsPlan) else pc
                                        })
                                    } else {
                                        s
                                    }
                                }
                            }
                        } else {
                            onUpdateEdit { s ->
                                val tNow = currentTimeMsState?.value ?: 0L
                                val ctx = ContextKeyframeRouter.resolveState(
                                    snapshot = s,
                                    timeMs = tNow,
                                    isVideoClipSelected = true,
                                    isCanvasToolMode = true,
                                    isTextToolMode = false,
                                    selectedTextClipId = null,
                                    isMaskToolMode = false,
                                    isPipToolMode = false,
                                    selectedPipClipId = null,
                                    isEffectToolMode = false,
                                    selectedEffectClipId = null,
                                    isAnimToolMode = false,
                                    selectedAnimClipId = null
                                )
                                ContextKeyframeRouter.toggleKeyframeAtPlayhead(s, tNow, ctx)
                            }
                        }
                    },
                    onCancel = onCancelToolDetail,
                    onConfirm = onCloseToolDetail
                )
            }

            VideoTool.FILTER -> {
                val (proxyState, proxyU) = withPipEffectsProxyState(state, selectedPipClipId, onUpdateEdit)
                VideoFilterBottomScreen(
                    state = proxyState,
                    onUpdateEdit = proxyU,
                    onCancel = onCancelToolDetail,
                    onConfirm = onCloseToolDetail
                )
            }

            VideoTool.SPEED -> {
                val pipTarget: PipClipItem? = selectedPipClipId?.let { pid ->
                    state.pipClips.find { it.id == pid }
                }
                val liveNowMs = currentTimeMsState?.collectAsState()?.value ?: 0L
                val clipSpeed = pipTarget?.speed ?: (activeVideoClip?.speed ?: state.playbackSpeed)
                val clipKeepPitch = if (pipTarget != null) true else (activeVideoClip?.keepPitch ?: true)
                val clipTitle = if (pipTarget != null) "PIP · ${pipTarget.label}" else (activeVideoClip?.label ?: "Video Speed")
                val clipSmoothSlowMo = if (pipTarget != null) (pipTarget.effectsPlan?.smoothSlowMo ?: false) else (activeVideoClip?.smoothSlowMo ?: state.smoothSlowMoEnabled)
                val clipSpeedRamps = if (pipTarget != null) pipTarget.effectsPlan?.speedRamps.orEmpty() else state.activeEffectsPlan?.speedRamps.orEmpty()
                val clipDurMs = pipTarget?.durationMs?.coerceAtLeast(300L) ?: totalDurationMs
                val sheetCurMs = if (pipTarget != null) (liveNowMs - pipTarget.startTimeMs).coerceIn(0L, clipDurMs) else liveNowMs
                ClipSpeedBottomSheet(
                    title = clipTitle,
                    speed = clipSpeed,
                    keepPitch = clipKeepPitch,
                    showSmoothSlowMo = pipTarget == null,
                    smoothSlowMo = clipSmoothSlowMo,
                    speedRamps = clipSpeedRamps,
                    clipDurationMs = clipDurMs,
                    currentTimeMs = sheetCurMs,
                    filmstripThumbs = filmstripThumbs,
                    onSpeedChange = { v ->
                        if (pipTarget != null) {
                            val pid = pipTarget.id
                            onUpdateEdit { snap ->
                                snap.copy(pipClips = snap.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(speed = v.coerceIn(0.1f, 4.0f)) else pc
                                })
                            }
                        } else {
                            onSetVideoClipSpeed(v)
                        }
                    },
                    onKeepPitchToggle = { if (pipTarget == null) onSetVideoClipKeepPitch(it) },
                    onSmoothSlowMoToggle = { if (pipTarget == null) onSetVideoClipSmoothSlowMo(it) },
                    onSpeedRampsChange = { ramps ->
                        val hasSlowDip = ramps.any { it.speed < 0.95f }
                        if (pipTarget != null) {
                            val pid = pipTarget.id
                            onUpdateEdit { snap ->
                                snap.copy(pipClips = snap.pipClips.map { pc ->
                                    if (pc.id != pid) pc
                                    else {
                                        val plan = pc.effectsPlan
                                            ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "PiP Speed Curve")
                                        pc.copy(
                                            effectsPlan = plan.copy(
                                                speedRamps = ramps,
                                                smoothSlowMo = plan.smoothSlowMo || hasSlowDip
                                            )
                                        )
                                    }
                                })
                            }
                        } else {
                            onUpdateEdit { snap ->
                                val plan = snap.activeEffectsPlan
                                    ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "Speed Curve Edit")
                                snap.copy(
                                    activeEffectsPlan = plan.copy(
                                        speedRamps = ramps,
                                        smoothSlowMo = plan.smoothSlowMo || hasSlowDip
                                    ),
                                    smoothSlowMoEnabled = snap.smoothSlowMoEnabled || hasSlowDip
                                )
                            }
                        }
                    },
                    onSeekMs = { targetMs ->
                        if (pipTarget != null) onSeekMs(pipTarget.startTimeMs + targetMs) else onSeekMs(targetMs)
                    },
                    onConfirm = onCloseToolDetail
                )
            }

            VideoTool.STABILIZE -> {
                StabilizerToolPanel(
                    currentLevel = activeVideoClip?.stabilizeLevel ?: "off",
                    hasAnalyzedTrack = com.neurasamu.build.neura_dub.media.VideoStabilizerEngine.isCurrentVersionTrack(activeVideoClip?.stabilizeTrackPath),
                    actualCropPercent = com.neurasamu.build.neura_dub.media.VideoStabilizerEngine.actualCropPercent(activeVideoClip),
                    isPhotoClip = activeVideoClip?.isPhoto == true,
                    onSelectLevel = onSetVideoClipStabilizeLevel,
                    onConfirm = onCloseToolDetail
                )
            }
            VideoTool.TRACK -> {
                MotionTrackToolPanel(
                    state = state,
                    currentTimeMsState = currentTimeMsState,
                    seedX = trackSeedX,
                    seedY = trackSeedY,
                    onResetSeed = onResetTrackSeed,
                    onRunAutoReframe = onRunAutoReframe,
                    onRunMotionTrack = onRunMotionTrack,
                    onConfirm = onCloseToolDetail
                )
            }
            VideoTool.DURATION -> {
                val pipDurTarget = selectedPipClipId?.let { pid -> state.pipClips.find { it.id == pid } }
                if (pipDurTarget != null) {
                    val maxPipDurMs = (totalDurationMs - pipDurTarget.startTimeMs).coerceAtLeast(500L)
                    val pid = pipDurTarget.id
                    BottomToolActionHeader(
                        title = "PIP Duration",
                        onCancel = onCancelToolDetail,
                        onConfirm = onCloseToolDetail
                    )
                    PhotoDurationPanel(
                        clipLabel = "PIP · ${pipDurTarget.label}",
                        isPhoto = pipDurTarget.isPhoto,
                        durationMs = pipDurTarget.durationMs,
                        photoCount = 0,
                        onDurationChangeMs = { newDur ->
                            onUpdateEdit { s ->
                                s.copy(pipClips = s.pipClips.map { pc ->
                                    if (pc.id == pid) pc.copy(durationMs = newDur.coerceIn(300L, maxPipDurMs)) else pc
                                })
                            }
                        },
                        onApplyAllPhotosMs = {},
                        maxDurationMs = maxPipDurMs
                    )
                } else {
                    val photoCount = state.videoClips.count { it.isPhoto }
                    val targetClip = activeVideoClip ?: state.videoClips.firstOrNull()
                    val isTargetPhoto = targetClip?.isPhoto == true
                    val maxClipDurMs = if (targetClip == null || isTargetPhoto) {
                        86_400_000L
                    } else {
                        val span = (targetClip.sourceMaxRatio - targetClip.sourceMinRatio).coerceIn(0.005f, 1.0f)
                        val spd = targetClip.speed.coerceIn(0.1f, 4.0f)
                        ((targetClip.durationMs.toDouble() * span.toDouble()) / spd.toDouble())
                            .toLong()
                            .coerceAtLeast(100L)
                    }
                    BottomToolActionHeader(
                        title = if (isTargetPhoto) "Photo Duration" else "Clip Duration",
                        onCancel = onCancelToolDetail,
                        onConfirm = onCloseToolDetail
                    )
                    PhotoDurationPanel(
                        clipLabel = targetClip?.label ?: "No Clip Selected",
                        isPhoto = isTargetPhoto,
                        durationMs = targetClip?.visibleDurationMs() ?: 2_000L,
                        photoCount = photoCount,
                        onDurationChangeMs = onSetPhotoDurationMs,
                        onApplyAllPhotosMs = onApplyAllPhotoDurationMs,
                        maxDurationMs = maxClipDurMs
                    )
                }
            }

            else -> {}
        }
    }
}

@Composable
private fun AudioToolDetailPanel(
    tool: AudioTool,
    selectedClip: AudioClipItem?,
    isMicWarmed: Boolean,
    isRecordingDub: Boolean,
    hasRecordedTake: Boolean = false,
    countdownSeconds: Int,
    recordTimerEnabled: Boolean,
    muteOthersWhileRecording: Boolean,
    globalSyncOffsetMs: Int,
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
    onMicPermissionDenied: () -> Unit,
    onCancelPanel: () -> Unit = {},
    onClosePanel: () -> Unit,
    applyFxToAllRecordings: Boolean,
    onSetApplyFxToAllRecordings: (Boolean) -> Unit,
    onSetAudioClipVolumeLive: (Float, Boolean) -> Unit,
    onSetAudioClipSpeed: (Float) -> Unit,
    onSetAudioClipKeepPitch: (Boolean) -> Unit,
    onApplyAudioPreset: (VoiceFxPreset) -> Unit,
    onUpdateSelectedAudioEqBand: (Int, Float) -> Unit,
    onResetSelectedAudioEq: () -> Unit,
    onUpdateSelectedAudioPitch: (Float) -> Unit,
    onUpdateSelectedAudioFx: ((ClipFxState) -> ClipFxState) -> Unit,
    onToggleSelectedClipEnhance: () -> Unit,
    onUpdateSelectedClip: ((AudioClipItem) -> AudioClipItem) -> Unit
) {
    when (tool) {
        AudioTool.RECORD -> {
            RecordBoothPanel(
                isMicWarmed = isMicWarmed,
                isRecording = isRecordingDub,
                hasRecordedTake = hasRecordedTake,
                countdownSeconds = countdownSeconds,
                timerEnabled = recordTimerEnabled,
                muteOthersWhileRecording = muteOthersWhileRecording,
                syncOffsetMs = globalSyncOffsetMs,
                onWarmUpMic = onWarmUpMic,
                onReleaseMicWarmUp = onReleaseMicWarmUp,
                onToggleTimer = onToggleRecordTimer,
                onToggleMuteOthers = onSetMuteOthersWhileRecording,
                onSetSyncOffsetMs = onSetGlobalSyncOffsetMs,
                onStartRecordingImmediate = onStartDubRecordingImmediate,
                onStartRecordingWithTimer = onStartDubRecordingWithTimer,
                onCancelCountdown = onCancelCountdown,
                onStopRecording = onStopDubRecording,
                onResetRecording = onResetDubRecording,
                onCancelAndClose = onCancelDubRecordingAndClose,
                onPermissionDeniedBanner = onMicPermissionDenied,
                onClosePanel = onClosePanel
            )
        }

        AudioTool.EDIT -> {
            val clip = selectedClip ?: return
            AudioClipEditBottomScreen(
                clip = clip,
                onToggleEnhance = onToggleSelectedClipEnhance,
                onUpdateClip = onUpdateSelectedClip,
                onCancel = onCancelPanel,
                onConfirm = onClosePanel
            )
        }

        AudioTool.VOLUME -> {
            val clip = selectedClip ?: return
            BottomToolActionHeader(
                title = "Volume",
                subtitle = clip.title,
                onCancel = onCancelPanel,
                onConfirm = onClosePanel
            )
            ClipVolumeBottomSheet(
                title = clip.title,
                volume = clip.volume,
                isMuted = clip.isMuted,
                onVolumeChangeLive = onSetAudioClipVolumeLive,
                onConfirm = onClosePanel
            )
        }

        AudioTool.SPEED -> {
            val clip = selectedClip ?: return
            BottomToolActionHeader(
                title = "Speed & Pitch",
                subtitle = clip.title,
                onCancel = onCancelPanel,
                onConfirm = onClosePanel
            )
            ClipSpeedBottomSheet(
                title = clip.title,
                speed = clip.speed,
                keepPitch = clip.keepPitch,
                onSpeedChange = onSetAudioClipSpeed,
                onKeepPitchToggle = onSetAudioClipKeepPitch,
                onConfirm = onClosePanel
            )
        }

        AudioTool.EQ -> {
            val clip = selectedClip ?: return
            BottomToolActionHeader(
                title = "Studio EQ & FX",
                subtitle = clip.title,
                onCancel = onCancelPanel,
                onConfirm = onClosePanel
            )
            AudioEqFxPanel(
                clip = clip,
                applyToAllRecordings = applyFxToAllRecordings,
                onToggleApplyToAllRecordings = onSetApplyFxToAllRecordings,
                onSelectPreset = onApplyAudioPreset,
                onUpdateEqBand = onUpdateSelectedAudioEqBand,
                onResetEq = onResetSelectedAudioEq,
                onPitchChange = onUpdateSelectedAudioPitch,
                onSpeedChange = onSetAudioClipSpeed,
                onKeepPitchToggle = onSetAudioClipKeepPitch,
                onUpdateFx = onUpdateSelectedAudioFx,
                onConfirm = onClosePanel
            )
        }

        else -> {}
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
                    val tierSharpTag = when {
                        settings.resolutionHeight >= 1440 -> "2K → 4K Super-Sharp"
                        settings.resolutionHeight >= 1080 -> "1080p → 2K Super-Sharp"
                        settings.resolutionHeight >= 720 -> "720p → 1080p Super-Sharp"
                        settings.resolutionHeight >= 480 -> "480p → 720p Super-Sharp"
                        else -> "${settings.resolutionHeight}p CAS Sharp"
                    }
                    Text(
                        text = "RESOLUTION • $tierSharpTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${if (settings.resolutionHeight >= 1440) "2K" else "${settings.resolutionHeight}p"} • $estimatedSizeLabel",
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
                        text = "MASTER MOTION & FX FPS (24 – 120)",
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
                Text(
                    text = "Effects, animations, keyframes & speed curves render at exact ${settings.fps} FPS while preserving native video cadence.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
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
    VideoTool.CAMERA -> StudioIcons.CameraLens
    VideoTool.KEYFRAME -> StudioIcons.KeyframeDiamond
    VideoTool.CROP -> StudioIcons.CropFrame
    VideoTool.ANIMATION -> StudioIcons.MotionBlurAnim
    VideoTool.EFFECTS -> StudioIcons.SparklesMagic
    VideoTool.MASK -> StudioIcons.MaskSquareCircle
    VideoTool.CUTOUT -> StudioIcons.PersonCutout
    VideoTool.BACKGROUND -> StudioIcons.BackgroundImage
    VideoTool.FILTER -> StudioIcons.Sliders
    VideoTool.TEXT -> StudioIcons.TextTool
    VideoTool.STICKY -> StudioIcons.SparklesMagic
    VideoTool.MAKE_EFFECTS -> StudioIcons.AiEditChip
    VideoTool.PIP -> StudioIcons.LayersPip
    VideoTool.SPEED -> StudioIcons.SpeedGauge
    VideoTool.REVERSE -> StudioIcons.ResetArrow
    VideoTool.STABILIZE -> StudioIcons.StabilizeGimbal
    VideoTool.TRACK -> StudioIcons.KeyframeDiamond
    VideoTool.DURATION -> StudioIcons.SpeedGauge
    VideoTool.SPLIT -> StudioIcons.Scissors
    VideoTool.SCREENSHOT -> StudioIcons.CameraLens
    VideoTool.COPY -> StudioIcons.Copy
    VideoTool.DUPLICATE -> StudioIcons.Duplicate
    VideoTool.DELETE -> StudioIcons.Trash
}

private fun audioToolIcon(tool: AudioTool): ImageVector = when (tool) {
    AudioTool.MUSIC -> StudioIcons.Waveform
    AudioTool.RECORD -> StudioIcons.MicStudio
    AudioTool.SFX -> StudioIcons.SparklesMagic
    AudioTool.SWEEP -> StudioIcons.Sliders
    AudioTool.EDIT -> StudioIcons.Sliders
    AudioTool.VOLUME -> StudioIcons.VolumeOn
    AudioTool.SPLIT -> StudioIcons.Scissors
    AudioTool.DELETE -> StudioIcons.Trash
    AudioTool.SPEED -> StudioIcons.SpeedGauge
    AudioTool.EQ -> StudioIcons.Sliders
    AudioTool.COPY -> StudioIcons.Copy
    AudioTool.DUPLICATE -> StudioIcons.Duplicate
}


@Composable
private fun OriginalVideoAudioControlBar(
    clip: VideoClipItem,
    onVolumeChange: (Float) -> Unit,
    onExtractAudio: () -> Unit
) {
    val isExtracted = clip.isAudioExtracted
    val displayVol = if (isExtracted || clip.isMuted) 0f else clip.volume.coerceIn(0f, 2f)
    val volText = if (isExtracted || clip.isMuted || displayVol <= 0.005f) {
        "0%"
    } else {
        "${(displayVol * 100f).roundToInt()}%"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioSurfaceElevated)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isExtracted) "Audio extracted" else "Original Video Volume",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isExtracted) Color(0xFFFFB4B4) else Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = volText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isExtracted) Color(0xFF8E8E9E) else StudioCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = displayVol,
                onValueChange = { v -> if (!isExtracted) onVolumeChange(v) },
                enabled = !isExtracted,
                valueRange = 0f..2f,
                modifier = Modifier.height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = if (isExtracted) Color(0xFF555562) else Color.White,
                    activeTrackColor = if (isExtracted) Color(0xFF444452) else Color(0xFF7C4DFF),
                    inactiveTrackColor = Color(0xFF2D2D38)
                )
            )
        }

        Button(
            onClick = onExtractAudio,
            enabled = !isExtracted,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF7C4DFF),
                disabledContainerColor = Color(0xFF2C2C36)
            )
        ) {
            Text(
                text = if (isExtracted) "Extracted" else "Extract Audio",
                style = MaterialTheme.typography.labelSmall,
                color = if (isExtracted) Color(0xFF8E8E9E) else Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}


@Composable
private fun FullscreenPreviewScrubBar(
    currentTimeMsState: StateFlow<Long>,
    totalDurationMs: Long,
    onScrubToMs: (Long) -> Unit
) {
    val currentMs by currentTimeMsState.collectAsState()
    val safeTotal = totalDurationMs.coerceAtLeast(100L)
    val clampedMs = currentMs.coerceIn(0L, safeTotal)

    fun fmt(ms: Long): String {
        val totalSec = ms / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        val tenths = (ms % 1000L) / 100L
        return String.format(java.util.Locale.US, "%02d:%02d.%d", mins, secs, tenths)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xE6141418))
            .padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = fmt(clampedMs),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        androidx.compose.material3.Slider(
            value = clampedMs.toFloat(),
            onValueChange = { onScrubToMs(it.toLong().coerceIn(0L, safeTotal)) },
            valueRange = 0f..safeTotal.toFloat(),
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = StudioCyan,
                activeTrackColor = StudioCyan,
                inactiveTrackColor = Color(0xFF3A3A46)
            )
        )
        Text(
            text = fmt(safeTotal),
            color = Color(0xFFA0A0B0),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// Build 26B-2: PiP-scoped effects plan proxy helper
// When a PiP clip is selected, panels (Animation/Effects/Filter/Adjust/etc.) that read or
// mutate project.editState.activeEffectsPlan should operate on the PiP clip's isolated
// effectsPlan instead of the global main-timeline plan. This helper returns a
// (proxyProject, proxyOnUpdateEdit) pair that transparently redirects that read/write path
// to the selected PiP's plan while leaving all other state fields untouched.
private fun withPipEffectsProxy(
    project: StudioProject,
    selectedPipClipId: String?,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit
): Pair<StudioProject, ((EditSnapshot) -> EditSnapshot) -> Unit> {
    val (proxyState, proxyU) = withPipEffectsProxyState(project.editState, selectedPipClipId, onUpdateEdit)
    return project.copy(editState = proxyState) to proxyU
}

private fun withPipEffectsProxyState(
    state: EditSnapshot,
    selectedPipClipId: String?,
    onUpdateEdit: ((EditSnapshot) -> EditSnapshot) -> Unit
): Pair<EditSnapshot, ((EditSnapshot) -> EditSnapshot) -> Unit> {
    val pipId = selectedPipClipId ?: return state to onUpdateEdit
    val pip = state.pipClips.find { it.id == pipId } ?: return state to onUpdateEdit
    val pipPlan = pip.effectsPlan
        ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "PiP Effects")
    val proxyState = state.copy(
        activeEffectsPlan = pipPlan,
        filterPresetId = pip.filterPresetId
    )
    val proxyOnUpdate: ((EditSnapshot) -> EditSnapshot) -> Unit = { transform ->
        onUpdateEdit { snap ->
            val curPip = snap.pipClips.find { it.id == pipId } ?: return@onUpdateEdit snap
            val curPlan = curPip.effectsPlan
                ?: com.neurasamu.build.neura_dub.model.CompiledEffectsPlan(schemaVersion = 4, name = "PiP Effects")
            val proxySnap = snap.copy(
                activeEffectsPlan = curPlan,
                filterPresetId = curPip.filterPresetId
            )
            val transformed = transform(proxySnap)
            val newPipPlan = transformed.activeEffectsPlan
            snap.copy(
                pipClips = snap.pipClips.map { pc ->
                    if (pc.id == pipId) pc.copy(
                        effectsPlan = newPipPlan,
                        filterPresetId = transformed.filterPresetId
                    ) else pc
                }
            )
        }
    }
    return proxyState to proxyOnUpdate
}

