package com.neurasamu.build.neura_dub.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.neurasamu.build.neura_dub.ui.screens.EditorScreen
import com.neurasamu.build.neura_dub.ui.screens.ExportScreen
import com.neurasamu.build.neura_dub.ui.screens.HomeScreen

@Composable
fun SaMuDubAppRoot(
    viewModel: StudioViewModel = hiltViewModel()
) {
    val drafts by viewModel.drafts.collectAsState()
    val activeProject by viewModel.activeProject.collectAsState()
    val dockLevel by viewModel.dockLevel.collectAsState()
    val activeVideoTool by viewModel.activeVideoTool.collectAsState()
    val activeAudioTool by viewModel.activeAudioTool.collectAsState()
    val selectedVideoClipId by viewModel.selectedVideoClipId.collectAsState()
    val selectedAudioClipId by viewModel.selectedAudioClipId.collectAsState()
    val undoStack by viewModel.undoStack.collectAsState()
    val redoStack by viewModel.redoStack.collectAsState()
    val seekTrigger by viewModel.seekTrigger.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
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

    val current = activeProject
    when {
        current == null -> {
            HomeScreen(
                drafts = drafts,
                statusBanner = statusBanner,
                onStartProject = { mode, uri, title, dur, rec ->
                    viewModel.startNewProject(mode, uri, title, dur, rec)
                },
                onOpenDraft = viewModel::openExistingDraft,
                onDeleteDraft = viewModel::deleteDraft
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
                onDoneToHome = viewModel::closeExportScreenToHome
            )
        }
        else -> {
            EditorScreen(
                project = current,
                dockLevel = dockLevel,
                activeVideoTool = activeVideoTool,
                activeAudioTool = activeAudioTool,
                selectedVideoClipId = selectedVideoClipId,
                selectedAudioClipId = selectedAudioClipId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                playheadRatioState = viewModel.playheadRatio,
                seekTrigger = seekTrigger,
                isPlaying = isPlaying,
                isRecordingDub = isRecordingDub,
                liveMicAmplitude = liveMicAmplitude,
                showExitDialog = showExitDialog,
                showExportSheet = showExportSheet,
                exportSettings = exportSettings,
                statusBanner = statusBanner,
                onTopLeftBackClick = viewModel::requestTopLeftExit,
                onDockBackClick = { viewModel.navigateDockBack() },
                onSelectVideoClip = viewModel::selectVideoClip,
                onAppendVideoClip = { uri, title, dur ->
                    viewModel.appendVideoClip(uri, title, dur)
                },
                onAddAudioFile = viewModel::addAudioFileToTimeline,
                onSelectAudioClip = viewModel::selectAudioClip,
                onMoveAudioClip = viewModel::moveAudioClip,
                onSplitSelectedAudioClip = viewModel::splitSelectedAudioClipAtPlayhead,
                onDeleteSelectedAudioClip = viewModel::deleteSelectedAudioClip,
                onOpenVideoEdit = viewModel::openVideoEditMenu,
                onOpenAudioEdit = viewModel::openAudioEditMenu,
                onSelectVideoTool = viewModel::selectVideoTool,
                onSelectAudioTool = viewModel::selectAudioTool,
                onUpdateEdit = viewModel::updateEdit,
                onSelectCanvasPreset = viewModel::selectCanvasPreset,
                onUpdateCanvasTransform = viewModel::updateCanvasTransform,
                onSetCanvasZoom = viewModel::setCanvasZoom,
                onResetCanvasFraming = viewModel::resetCanvasFraming,
                onUpdateSelectedVideoClip = viewModel::updateSelectedVideoClip,
                onUpdateSelectedAudioClip = viewModel::updateSelectedAudioClip,
                onToggleSelectedClipEnhanceEngine = viewModel::toggleSelectedClipEnhanceEngine,
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onTogglePlay = viewModel::togglePlayback,
                onScrub = viewModel::scrubTo,
                onClipMetadataResolved = viewModel::onClipMetadataResolved,
                onMediaPlayheadTick = viewModel::onMediaPlayheadTick,
                onMediaDurationResolved = viewModel::onMediaDurationResolved,
                onMediaPlaybackCompleted = viewModel::onMediaPlaybackCompleted,
                onMediaPlayerError = viewModel::onMediaPlayerError,
                onStartDubRecording = viewModel::startDubRecording,
                onStopDubRecording = viewModel::stopDubRecording,
                onMicPermissionDenied = viewModel::onMicPermissionDenied,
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
        }
    }
}
