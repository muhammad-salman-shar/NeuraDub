package com.neurasamu.build.neura_dub.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.neurasamu.build.neura_dub.ui.screens.EditorScreen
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
    val undoStack by viewModel.undoStack.collectAsState()
    val redoStack by viewModel.redoStack.collectAsState()
    val playheadRatio by viewModel.playheadRatio.collectAsState()
    val seekTrigger by viewModel.seekTrigger.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isRecordingDub by viewModel.isRecordingDub.collectAsState()
    val liveMicAmplitude by viewModel.liveMicAmplitude.collectAsState()
    val showExitDialog by viewModel.showExitDialog.collectAsState()
    val showExportSheet by viewModel.showExportSheet.collectAsState()
    val exportSettings by viewModel.exportSettings.collectAsState()
    val exportProgress by viewModel.exportProgress.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    val current = activeProject
    if (current == null) {
        HomeScreen(
            drafts = drafts,
            statusBanner = statusBanner,
            onStartProject = viewModel::startNewProject,
            onOpenDraft = viewModel::openExistingDraft,
            onDeleteDraft = viewModel::deleteDraft
        )
    } else {
        EditorScreen(
            project = current,
            dockLevel = dockLevel,
            activeVideoTool = activeVideoTool,
            activeAudioTool = activeAudioTool,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            playheadRatio = playheadRatio,
            seekTrigger = seekTrigger,
            isPlaying = isPlaying,
            isRecordingDub = isRecordingDub,
            liveMicAmplitude = liveMicAmplitude,
            showExitDialog = showExitDialog,
            showExportSheet = showExportSheet,
            exportSettings = exportSettings,
            exportProgress = exportProgress,
            statusBanner = statusBanner,
            onTopLeftBackClick = viewModel::requestTopLeftExit,
            onDockBackClick = { viewModel.navigateDockBack() },
            onOpenVideoEdit = viewModel::openVideoEditMenu,
            onOpenAudioEdit = viewModel::openAudioEditMenu,
            onSelectVideoTool = viewModel::selectVideoTool,
            onSelectAudioTool = viewModel::selectAudioTool,
            onUpdateEdit = viewModel::updateEdit,
            onToggleEnhanceEngine = viewModel::toggleEnhanceEngine,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onTogglePlay = viewModel::togglePlayback,
            onScrub = viewModel::scrubTo,
            onMediaPlayheadTick = viewModel::onMediaPlayheadTick,
            onMediaDurationResolved = viewModel::onMediaDurationResolved,
            onMediaPlaybackCompleted = viewModel::onMediaPlaybackCompleted,
            onMediaPlayerError = viewModel::onMediaPlayerError,
            onStartDubRecording = viewModel::startDubRecording,
            onStopDubRecording = viewModel::stopDubRecording,
            onMicPermissionDenied = viewModel::onMicPermissionDenied,
            onOpenExport = viewModel::openExportSheet,
            onCloseExport = viewModel::closeExportSheet,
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
