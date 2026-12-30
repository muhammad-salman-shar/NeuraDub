package com.neurasamu.build.neura_dub.ui

import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.ui.components.AiEditMcpWorkspaceScreen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.neurasamu.build.neura_dub.ui.components.MakeItYoursScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.neurasamu.build.neura_dub.ui.screens.EditorScreen
import com.neurasamu.build.neura_dub.ui.screens.EditorToolCallbacks
import com.neurasamu.build.neura_dub.ui.screens.EditorCoreCallbacks
import com.neurasamu.build.neura_dub.ui.screens.EditorUiState
import com.neurasamu.build.neura_dub.ui.screens.ExportScreen
import com.neurasamu.build.neura_dub.ui.screens.HomeScreen

@Composable
fun SaMuDubAppRoot(
    viewModel: StudioViewModel = hiltViewModel(),
    incomingTemplatePayload: String? = null,
    onConsumeIncomingTemplatePayload: () -> Unit = {}
) {
    LaunchedEffect(incomingTemplatePayload) {
        if (!incomingTemplatePayload.isNullOrBlank()) {
            viewModel.importTemplateFromCodeOrLink(incomingTemplatePayload)
            onConsumeIncomingTemplatePayload()
        }
    }
    val drafts by viewModel.drafts.collectAsState()
    val musicLibrary by viewModel.musicLibrary.collectAsState()
    val savedEffectsPresets by viewModel.savedEffectsPresets.collectAsState()
    val effectsApplyState by viewModel.effectsApplyState.collectAsState()
    val canRevertBake by viewModel.canRevertBake.collectAsState()
    val activeProject by viewModel.activeProject.collectAsState()
    val dockLevel by viewModel.dockLevel.collectAsState()
    val activeVideoTool by viewModel.activeVideoTool.collectAsState()
    val activeAudioTool by viewModel.activeAudioTool.collectAsState()
    val showAddMusicSheet by viewModel.showAddMusicSheet.collectAsState()
    val editingAudioClipId by viewModel.editingAudioClipId.collectAsState()
    val isSoloEditPlaying by viewModel.isSoloEditPlaying.collectAsState()
    val soloEditTimeMs by viewModel.soloEditTimeMs.collectAsState()
    val applyFxToAllRecordings by viewModel.applyFxToAllRecordings.collectAsState()
    val micBoostDb by viewModel.micBoostDb.collectAsState()
    val selectedVideoClipId by viewModel.selectedVideoClipId.collectAsState()
    val isVideoClipSelected by viewModel.isVideoClipSelected.collectAsState()
    val selectedAudioClipId by viewModel.selectedAudioClipId.collectAsState()
    val activeClipIndex by viewModel.activeClipIndex.collectAsState()
    val isPlayerReady by viewModel.isPlayerReady.collectAsState()
    val isDspCacheRendering by viewModel.isDspCacheRendering.collectAsState()
    val perfTelemetry by viewModel.perfTelemetry.collectAsState()
    val isMicWarmed by viewModel.isMicWarmed.collectAsState()
    val recordTimerEnabled by viewModel.recordTimerEnabled.collectAsState()
    val muteOthersWhileRecording by viewModel.muteOthersWhileRecording.collectAsState()
    val globalSyncOffsetMs by viewModel.globalSyncOffsetMs.collectAsState()
    val liveRecording by viewModel.liveRecording.collectAsState()
    val sessionRecordedRangeMs by viewModel.sessionRecordedRangeMs.collectAsState()
    val countdownSeconds by viewModel.countdownSeconds.collectAsState()
    val undoStack by viewModel.undoStack.collectAsState()
    val redoStack by viewModel.redoStack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isFullscreenPreview by viewModel.isFullscreenPreview.collectAsState()
    val isRecordingDub by viewModel.isRecordingDub.collectAsState()
    val liveMicAmplitude by viewModel.liveMicAmplitude.collectAsState()
    val showExitDialog by viewModel.showExitDialog.collectAsState()
    val showExportSheet by viewModel.showExportSheet.collectAsState()
    val exportSettings by viewModel.exportSettings.collectAsState()
    val isExportScreenOpen by viewModel.isExportScreenOpen.collectAsState()
    val exportProgress by viewModel.exportProgress.collectAsState()
    val exportStageMessage by viewModel.exportStageMessage.collectAsState()
    val exportResult by viewModel.exportResult.collectAsState()
    val exportError by viewModel.exportError.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()
    val virtualStorageItems by viewModel.virtualStorageItems.collectAsState()
    val aiProviderState by viewModel.aiProviderState.collectAsState()
    val mcpAgentState by viewModel.mcpAgentState.collectAsState()
    val isMcpWorkspaceOpen by viewModel.isMcpWorkspaceOpen.collectAsState()
    val savedTemplates by viewModel.savedTemplates.collectAsState()
    val activeMakeItYoursTemplate by viewModel.activeMakeItYoursTemplate.collectAsState()

    val current = activeProject
    val openTemplate = activeMakeItYoursTemplate
    when {
        openTemplate != null -> {
            MakeItYoursScreen(
                template = openTemplate,
                virtualStorageItems = virtualStorageItems,
                onCreateEdit = { clips, texts, aud ->
                    viewModel.instantiateMakeItYoursTemplate(openTemplate, clips, texts, aud)
                },
                onBack = viewModel::closeMakeItYoursTemplate
            )
        }
        isMcpWorkspaceOpen -> {
            AiEditMcpWorkspaceScreen(
                activeProject = current,
                activeClipIndex = activeClipIndex,
                isPlaying = isPlaying,
                canUndo = undoStack.isNotEmpty(),
                currentTimeMsState = viewModel.currentTimeMs,
                playbackController = viewModel.playbackController,
                masterAudioEngine = viewModel.masterAudioEngine,
                statusBanner = statusBanner,
                virtualStorageItems = virtualStorageItems,
                aiProviderState = aiProviderState,
                mcpAgentState = mcpAgentState,
                onTogglePlay = viewModel::togglePlayback,
                onSeekMs = viewModel::userScrubToTimeMs,
                onUndo = viewModel::undo,
                onPlayerReadyChanged = viewModel::onPlayerReadyChanged,
                onPerfTelemetryTick = viewModel::onPerfTelemetryTick,
                onClipMetadataResolved = viewModel::onClipMetadataResolved,
                onAdvanceToClipIndex = viewModel::onAdvanceToClipIndex,
                onFrameTimeUpdate = viewModel::onFrameTimeUpdate,
                onMediaPlaybackCompleted = viewModel::onMediaPlaybackCompleted,
                onMediaPlayerError = viewModel::onMediaPlayerError,
                onLoadMyFolderIntoPreview = viewModel::loadMyFolderIntoMcpPreview,
                onOpenFullEditor = viewModel::openFullEditorFromMcp,
                onImportVirtualStorageMedia = viewModel::importToVirtualStorageFromMedia,
                onImportVirtualStorageUris = viewModel::importToVirtualStorageFromUris,
                onRemoveVirtualStorageItem = viewModel::removeVirtualStorageItem,
                onRenameVirtualStorageItem = viewModel::renameVirtualStorageItem,
                onClearVirtualStorageFolder = { f, k -> viewModel.clearVirtualStorageFolder(f, k) },
                onSaveAndDiscoverAiProvider = viewModel::saveAndDiscoverAiProvider,
                onSelectAiProviderProfile = viewModel::selectAiProviderProfile,
                onDeleteAiProviderProfile = viewModel::deleteAiProviderProfile,
                onSelectAiModel = viewModel::selectAiModel,
                onCycleTokenMode = viewModel::cycleMcpTokenMode,
                onSendMcpMessage = { text, ids -> viewModel.sendMcpUserMessage(text, ids) },
                onStopMcpAgent = viewModel::stopMcpAgent,
                onClearMcpChat = viewModel::clearMcpChat,
                onBack = viewModel::closeMcpWorkspace
            )
        }
        current == null -> {
            HomeScreen(
                drafts = drafts,
                statusBanner = statusBanner,
                onStartProject = { mode, uri, title, dur, rec ->
                    viewModel.startNewProject(mode, uri, title, dur, rec)
                },
                onStartMultiMediaProject = viewModel::startNewProjectWithMedia,
                onStartBlankProject = viewModel::startBlankProject,
                onOpenDraft = viewModel::openExistingDraft,
                onDeleteDraft = viewModel::deleteDraft,
                onRestoreVaultUri = viewModel::restoreAssetsFromVaultUri,
                virtualStorageItems = virtualStorageItems,
                onImportVirtualStorageMedia = viewModel::importToVirtualStorageFromMedia,
                onImportVirtualStorageUris = viewModel::importToVirtualStorageFromUris,
                onRemoveVirtualStorageItem = viewModel::removeVirtualStorageItem,
                onRenameVirtualStorageItem = viewModel::renameVirtualStorageItem,
                onClearVirtualStorageFolder = { f, k -> viewModel.clearVirtualStorageFolder(f, k) },
                aiProviderState = aiProviderState,
                onSaveAndDiscoverAiProvider = viewModel::saveAndDiscoverAiProvider,
                onSelectAiProviderProfile = viewModel::selectAiProviderProfile,
                onDeleteAiProviderProfile = viewModel::deleteAiProviderProfile,
                onSelectAiModel = viewModel::selectAiModel,
                onOpenAiEditMcp = { viewModel.openMcpWorkspace(fromEditor = false) },
                savedTemplates = savedTemplates,
                onOpenMakeItYoursTemplate = viewModel::openMakeItYoursTemplate,
                onDeleteSavedTemplate = viewModel::deleteSavedTemplate,
                onImportTemplateCodeOrLink = viewModel::importTemplateFromCodeOrLink
            )
        }
        isExportScreenOpen -> {
            ExportScreen(
                project = current,
                settings = exportSettings,
                progress = exportProgress,
                stageMessage = exportStageMessage,
                result = exportResult,
                errorMessage = exportError,
                onCancelOrBackToEditor = viewModel::closeExportScreenToEditor,
                onRetryExport = viewModel::startExportRender,
                onDoneToHome = viewModel::closeExportScreenToHome,
                onSaveAsMakeItYoursTemplate = { viewModel.saveCurrentProjectAsMakeItYoursTemplate() }
            )
        }
        else -> {
            EditorScreen(
                uiState = EditorUiState(
                    project = current,
                    musicLibrary = musicLibrary,
                    savedEffectsPresets = savedEffectsPresets,
                    effectsApplyState = effectsApplyState,
                    dockLevel = dockLevel,
                    activeVideoTool = activeVideoTool,
                    activeAudioTool = activeAudioTool,
                    showAddMusicSheet = showAddMusicSheet,
                    editingAudioClipId = editingAudioClipId,
                    isSoloEditPlaying = isSoloEditPlaying,
                    soloEditTimeMs = soloEditTimeMs,
                    applyFxToAllRecordings = applyFxToAllRecordings,
                    micBoostDb = micBoostDb,
                    selectedVideoClipId = selectedVideoClipId,
                    isVideoClipSelected = isVideoClipSelected,
                    selectedAudioClipId = selectedAudioClipId,
                    activeClipIndex = activeClipIndex,
                    isPlayerReady = isPlayerReady,
                    isDspCacheRendering = isDspCacheRendering,
                    perfTelemetry = perfTelemetry,
                    isMicWarmed = isMicWarmed,
                    recordTimerEnabled = recordTimerEnabled,
                    muteOthersWhileRecording = muteOthersWhileRecording,
                    globalSyncOffsetMs = globalSyncOffsetMs,
                    liveRecording = liveRecording,
                    sessionRecordedRangeMs = sessionRecordedRangeMs,
                    countdownSeconds = countdownSeconds,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    currentTimeMsState = viewModel.currentTimeMs,
                    playbackController = viewModel.playbackController,
                    masterAudioEngine = viewModel.masterAudioEngine,
                    isPlaying = isPlaying,
                    isFullscreenPreview = isFullscreenPreview,
                    isRecordingDub = isRecordingDub,
                    liveMicAmplitude = liveMicAmplitude,
                    showExitDialog = showExitDialog,
                    showExportSheet = showExportSheet,
                    exportSettings = exportSettings,
                    statusBanner = statusBanner,
                    canRevertBake = canRevertBake,
                    mcpAgentState = mcpAgentState,
                    aiProviderState = aiProviderState,
                    virtualStorageMyCount = virtualStorageItems.count { it.folder == VirtualFolder.MY },
                    virtualStorageRefCount = virtualStorageItems.count { it.folder == VirtualFolder.REFERENCE }
                ),
                coreCallbacks = EditorCoreCallbacks(
                    onApplyMakeEffects = viewModel::applyMakeEffectsJson,
                    onResetMakeEffects = viewModel::resetMakeEffects,
                    onRevertLastBake = viewModel::revertLastBake,
                    onSaveEffectsPreset = viewModel::saveEffectsPreset,
                    onDeleteEffectsPreset = viewModel::deleteEffectsPreset,
                    onClearEffectsApplyState = viewModel::clearEffectsApplyState,
                    onCancelBackgroundTask = viewModel::cancelActiveBackgroundTask,
                    onStartChunkedCutout = viewModel::startChunkedCutout,
                    onStartSubjectMaskExtraction = viewModel::startSubjectMaskExtraction,
                    onSetVideoClipSmoothSlowMo = viewModel::setVideoClipSmoothSlowMo,
                    onSetVideoClipStabilizeLevel = viewModel::stabilizeSelectedVideoClip,
                    onRunAutoReframe = { ratio, smooth -> viewModel.runAutoReframe(ratio, smooth) },
                    onRunMotionTrack = { tType, tId, sx, sy, seedMs, keepOff ->
                        viewModel.runMotionTrackOnTarget(tType, tId, sx, sy, seedMs, keepOff)
                    },
                    onSendMcpMessage = { text -> viewModel.sendMcpUserMessage(text) },
                    onStopMcpAgent = viewModel::stopMcpAgent,
                    onClearMcpChat = viewModel::clearMcpChat,
                    onOpenMcpWorkspaceFromEditor = { viewModel.openMcpWorkspace(fromEditor = true) },
                    onAppendMultiMediaClips = viewModel::appendMultipleMediaClips,
                    onSetPhotoDurationMs = viewModel::setPhotoClipDuration,
                    onLiveResizePhotoClip = viewModel::liveResizePhotoClip,
                    onApplyAllPhotoDurationMs = viewModel::applyDurationToAllPhotos,
                    onSetClipTransition = viewModel::setClipTransition,
                    onApplyAllClipTransitions = viewModel::applyTransitionToAllClips,
                    onExtractAudioFromExternalVideo = viewModel::extractAudioFromExternalVideoUri,
                    onTopLeftBackClick = viewModel::requestTopLeftExit,
                    onDockBackClick = { viewModel.navigateDockBack() },
                    onTogglePerfOverlay = viewModel::togglePerfOverlay,
                    onPerfTelemetryTick = viewModel::onPerfTelemetryTick,
                    onPlayerReadyChanged = viewModel::onPlayerReadyChanged,
                    onTapVideoClip = viewModel::tapVideoClip,
                    onDeselectAllClips = viewModel::deselectAllClips,
                    onCommitTrimSnapshot = viewModel::commitTrimSnapshot,
                    onLiveTrimVideoClip = viewModel::liveTrimVideoClip,
                    onToggleMuteActiveVideoClip = viewModel::toggleMuteActiveVideoClip,
                    onAppendVideoClip = { uri, title, dur ->
                    viewModel.appendVideoClip(uri, title, dur)
                },
                    onCloseAddMusicSheet = viewModel::closeAddMusicSheet,
                    onBrowseMusicPicked = viewModel::importMusicUriToLibrary,
                    onUseMusicLibraryItem = viewModel::useMusicLibraryItem,
                    onSelectAudioClip = viewModel::selectAudioClip,
                    onLiveTrimAudioClipLeft = viewModel::liveTrimAudioClipLeft,
                    onLiveTrimAudioClipRight = viewModel::liveTrimAudioClipRight,
                    onReorderVideoClips = viewModel::reorderVideoClips,
                    onCommitReorderedVideoClips = viewModel::commitReorderedVideoClips,
                    onMoveAudioClipToTimeAndLane = viewModel::moveAudioClipToTimeAndLane,
                    onSetVideoClipVolume = viewModel::setVideoClipVolume,
                    onExtractAudioFromVideoClip = viewModel::extractAudioFromVideoClip,
                    onUpdateEditingAudioClipLive = viewModel::updateEditingAudioClipLive,
                    onToggleSoloEditPlayback = viewModel::toggleSoloEditPlayback,
                    onSeekSoloEditTimeMs = viewModel::seekSoloEditTimeMs,
                    onConfirmAudioEditSheet = viewModel::confirmAudioEditSheet,
                    onDiscardAudioEditSheet = viewModel::discardAudioEditSheet,
                    onSetApplyFxToAllRecordings = viewModel::setApplyFxToAllRecordings,
                    onSetAudioClipVolumeLive = viewModel::setAudioClipVolumeLive,
                    onSetAudioClipSpeed = viewModel::setAudioClipSpeed,
                    onSetAudioClipKeepPitch = viewModel::setAudioClipKeepPitch,
                    onSetVideoClipSpeed = viewModel::setVideoClipSpeed,
                    onSetVideoClipKeepPitch = viewModel::setVideoClipKeepPitch,
                    onApplyAudioPreset = viewModel::applyAudioPreset,
                    onUpdateSelectedAudioEqBand = viewModel::updateSelectedAudioEqBand,
                    onResetSelectedAudioEq = viewModel::resetSelectedAudioEq
                ),
                toolCallbacks = EditorToolCallbacks(
                    onUpdateSelectedAudioPitch = viewModel::updateSelectedAudioPitch,
                    onUpdateSelectedAudioFx = viewModel::updateSelectedAudioFx,
                    onSetMicBoostDb = viewModel::setMicBoostDb,
                    onToggleHitTestOverlay = viewModel::toggleHitTestOverlay,
                    onReportHitTestTarget = viewModel::reportHitTestTarget,
                    onOpenVideoEdit = viewModel::openVideoEditMenu,
                    onOpenAudioEdit = viewModel::openAudioEditMenu,
                    onSelectVideoTool = viewModel::selectVideoTool,
                    onSelectAudioTool = viewModel::selectAudioTool,
                    onUpdateEdit = { transform -> viewModel.updateEdit(rebuildAudio = true, transform = transform) },
                    onSelectCanvasPreset = viewModel::selectCanvasPreset,
                    onUpdateCanvasTransform = viewModel::updateCanvasTransform,
                    onSetCanvasZoom = viewModel::setCanvasZoom,
                    onResetCanvasFraming = viewModel::resetCanvasFraming,
                    onUpdateSelectedAudioClip = viewModel::updateSelectedAudioClip,
                    onToggleSelectedClipEnhanceEngine = viewModel::toggleSelectedClipEnhanceEngine,
                    onWarmUpMic = viewModel::warmUpMic,
                    onReleaseMicWarmUp = viewModel::releaseMicWarmUp,
                    onToggleRecordTimer = viewModel::toggleRecordTimer,
                    onSetMuteOthersWhileRecording = viewModel::setMuteOthersWhileRecording,
                    onSetGlobalSyncOffsetMs = viewModel::setGlobalSyncOffsetMs,
                    onStartDubRecordingWithTimer = viewModel::startDubRecordingWithTimer,
                    onStartDubRecordingImmediate = viewModel::startDubRecordingImmediate,
                    onCancelCountdown = viewModel::cancelCountdown,
                    onStopDubRecording = viewModel::stopDubRecording,
                    onResetDubRecording = viewModel::resetDubRecording,
                    onCancelDubRecordingAndClose = viewModel::cancelDubRecordingAndClose,
                    onConfirmToolEditSession = viewModel::confirmToolEditSession,
                    onCancelToolEditSession = viewModel::cancelToolEditSession,
                    onMicPermissionDenied = viewModel::onMicPermissionDenied,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onTogglePlay = viewModel::togglePlayback,
                    onToggleFullscreen = viewModel::toggleFullscreenPreview,
                    onPausePlayback = viewModel::pausePlayback,
                    onUserScrubTimeMs = viewModel::userScrubToTimeMs,
                    onAdvanceToClipIndex = viewModel::onAdvanceToClipIndex,
                    onFrameTimeUpdate = viewModel::onFrameTimeUpdate,
                    onClipMetadataResolved = viewModel::onClipMetadataResolved,
                    onMediaPlaybackCompleted = viewModel::onMediaPlaybackCompleted,
                    onMediaPlayerError = viewModel::onMediaPlayerError,
                    onOpenExport = viewModel::openExportSheet,
                    onCloseExport = viewModel::closeExportSheet,
                    onSetExportFormat = viewModel::setExportFormat,
                    onSetResolution = viewModel::setExportResolution,
                    onSetFps = viewModel::setExportFps,
                    onStartExport = viewModel::startExportRender,
                    onDismissExitDialog = viewModel::dismissExitDialog,
                    onSaveDraftAndExit = viewModel::saveDraftAndCloseEditor,
                    onDiscardAndExit = viewModel::discardAndCloseEditor,
                    onAutoSaveBackground = viewModel::autoSaveOnBackground
                )
            )
        }
    }
}
