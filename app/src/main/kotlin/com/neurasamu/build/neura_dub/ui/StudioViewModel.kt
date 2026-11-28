package com.neurasamu.build.neura_dub.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neurasamu.build.neura_dub.audio.StudioAudioRecorder
import com.neurasamu.build.neura_dub.data.DraftRepository
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportResult
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoTool
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class StudioViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val draftRepository: DraftRepository
) : ViewModel() {

    private val audioRecorder = StudioAudioRecorder(appContext)
    private var activeExportJob: Job? = null

    val drafts: StateFlow<List<StudioProject>> = draftRepository.drafts

    private val _activeProject = MutableStateFlow<StudioProject?>(null)
    val activeProject: StateFlow<StudioProject?> = _activeProject.asStateFlow()

    private val _dockLevel = MutableStateFlow(DockLevel.ROOT)
    val dockLevel: StateFlow<DockLevel> = _dockLevel.asStateFlow()

    private val _activeVideoTool = MutableStateFlow<VideoTool?>(null)
    val activeVideoTool: StateFlow<VideoTool?> = _activeVideoTool.asStateFlow()

    private val _activeAudioTool = MutableStateFlow<AudioTool?>(null)
    val activeAudioTool: StateFlow<AudioTool?> = _activeAudioTool.asStateFlow()

    private val _undoStack = MutableStateFlow<List<EditSnapshot>>(emptyList())
    val undoStack: StateFlow<List<EditSnapshot>> = _undoStack.asStateFlow()

    private val _redoStack = MutableStateFlow<List<EditSnapshot>>(emptyList())
    val redoStack: StateFlow<List<EditSnapshot>> = _redoStack.asStateFlow()

    private val _playheadRatio = MutableStateFlow(0f)
    val playheadRatio: StateFlow<Float> = _playheadRatio.asStateFlow()

    private val _seekTrigger = MutableStateFlow(0)
    val seekTrigger: StateFlow<Int> = _seekTrigger.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isRecordingDub = MutableStateFlow(false)
    val isRecordingDub: StateFlow<Boolean> = _isRecordingDub.asStateFlow()

    private val _liveMicAmplitude = MutableStateFlow(0f)
    val liveMicAmplitude: StateFlow<Float> = _liveMicAmplitude.asStateFlow()

    private val _showExitDialog = MutableStateFlow(false)
    val showExitDialog: StateFlow<Boolean> = _showExitDialog.asStateFlow()

    private val _showExportSheet = MutableStateFlow(false)
    val showExportSheet: StateFlow<Boolean> = _showExportSheet.asStateFlow()

    private val _exportSettings = MutableStateFlow(ExportSettings())
    val exportSettings: StateFlow<ExportSettings> = _exportSettings.asStateFlow()

    // Dedicated Export Screen State
    private val _isExportScreenOpen = MutableStateFlow(false)
    val isExportScreenOpen: StateFlow<Boolean> = _isExportScreenOpen.asStateFlow()

    private val _exportProgress = MutableStateFlow(0f)
    val exportProgress: StateFlow<Float> = _exportProgress.asStateFlow()

    private val _exportStageMessage = MutableStateFlow("Initializing hardware studio...")
    val exportStageMessage: StateFlow<String> = _exportStageMessage.asStateFlow()

    private val _exportResult = MutableStateFlow<ExportResult?>(null)
    val exportResult: StateFlow<ExportResult?> = _exportResult.asStateFlow()

    private val _exportError = MutableStateFlow<String?>(null)
    val exportError: StateFlow<String?> = _exportError.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun startNewProject(
        mode: ProjectMode,
        uri: Uri?,
        customTitle: String? = null,
        resolvedDurationMs: Long? = null
    ) {
        val label = customTitle ?: uri?.lastPathSegment?.substringAfterLast('/') ?: if (mode == ProjectMode.VIDEO) {
            "Anime_Scene_Dub_${(100..999).random()}.mp4"
        } else {
            "Voiceover_Session_${(100..999).random()}.wav"
        }
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = label.substringBeforeLast('.').ifBlank { "SaMuDub Project" },
            mode = mode,
            mediaUri = uri?.toString(),
            mediaLabel = label,
            durationMs = resolvedDurationMs ?: if (mode == ProjectMode.VIDEO) 24_000L else 45_000L,
            updatedAt = System.currentTimeMillis(),
            isDraft = true,
            editState = if (mode == ProjectMode.AUDIO_ONLY) {
                EditSnapshot(aspectRatio = "AUDIO")
            } else {
                EditSnapshot()
            }
        )
        openProjectInternal(project, saveImmediately = true)
    }

    fun openExistingDraft(project: StudioProject) {
        openProjectInternal(project, saveImmediately = false)
    }

    private fun openProjectInternal(project: StudioProject, saveImmediately: Boolean) {
        activeExportJob?.cancel()
        _activeProject.value = project
        _dockLevel.value = if (project.mode == ProjectMode.AUDIO_ONLY) DockLevel.AUDIO_TOOLS else DockLevel.ROOT
        _activeVideoTool.value = null
        _activeAudioTool.value = null
        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
        _playheadRatio.value = 0f
        _seekTrigger.value = 0
        _isPlaying.value = false
        _isRecordingDub.value = false
        _liveMicAmplitude.value = 0f
        _showExitDialog.value = false
        _showExportSheet.value = false
        _isExportScreenOpen.value = false
        _exportResult.value = null
        _exportError.value = null
        _exportSettings.value = _exportSettings.value.copy(
            format = if (project.mode == ProjectMode.AUDIO_ONLY) ExportFormat.AUDIO_WAV else ExportFormat.MP4_VIDEO
        )
        if (saveImmediately) {
            viewModelScope.launch {
                draftRepository.saveOrUpdateDraft(project)
            }
        }
    }

    fun deleteDraft(projectId: String) {
        viewModelScope.launch {
            draftRepository.deleteDraft(projectId)
        }
    }

    fun openVideoEditMenu() {
        _activeAudioTool.value = null
        _activeVideoTool.value = null
        _dockLevel.value = DockLevel.VIDEO_TOOLS
    }

    fun openAudioEditMenu() {
        _activeVideoTool.value = null
        _activeAudioTool.value = null
        _dockLevel.value = DockLevel.AUDIO_TOOLS
    }

    fun selectVideoTool(tool: VideoTool) {
        _activeVideoTool.value = tool
        _activeAudioTool.value = null
        _dockLevel.value = DockLevel.TOOL_DETAIL
    }

    fun selectAudioTool(tool: AudioTool) {
        _activeAudioTool.value = tool
        _activeVideoTool.value = null
        _dockLevel.value = DockLevel.TOOL_DETAIL
    }

    fun navigateDockBack(): Boolean {
        val currentProject = _activeProject.value ?: return false
        return when (_dockLevel.value) {
            DockLevel.TOOL_DETAIL -> {
                if (_activeVideoTool.value != null) {
                    _activeVideoTool.value = null
                    _dockLevel.value = DockLevel.VIDEO_TOOLS
                } else {
                    _activeAudioTool.value = null
                    _dockLevel.value = DockLevel.AUDIO_TOOLS
                }
                true
            }
            DockLevel.VIDEO_TOOLS, DockLevel.AUDIO_TOOLS -> {
                if (currentProject.mode == ProjectMode.AUDIO_ONLY) {
                    _showExitDialog.value = true
                } else {
                    _activeVideoTool.value = null
                    _activeAudioTool.value = null
                    _dockLevel.value = DockLevel.ROOT
                }
                true
            }
            DockLevel.ROOT -> {
                _showExitDialog.value = true
                true
            }
        }
    }

    fun requestTopLeftExit() {
        if (_isRecordingDub.value) {
            stopDubRecording()
        }
        _isPlaying.value = false
        _showExitDialog.value = true
    }

    fun dismissExitDialog() {
        _showExitDialog.value = false
    }

    fun saveDraftAndCloseEditor() {
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Saved to Drafts")
        }
    }

    fun discardAndCloseEditor() {
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            draftRepository.deleteDraft(current.id)
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Draft discarded")
        }
    }

    fun autoSaveOnBackground() {
        if (_isRecordingDub.value) {
            stopDubRecording()
        }
        val current = _activeProject.value ?: return
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
        }
    }

    fun updateEdit(transform: (EditSnapshot) -> EditSnapshot) {
        val current = _activeProject.value ?: return
        val oldSnapshot = current.editState
        val newSnapshot = transform(oldSnapshot)
        if (oldSnapshot == newSnapshot) return

        _undoStack.value = (_undoStack.value + oldSnapshot).takeLast(40)
        _redoStack.value = emptyList()

        val updated = current.copy(
            editState = newSnapshot,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(updated)
        }
    }

    fun toggleEnhanceEngine() {
        val current = _activeProject.value ?: return
        val nextEnabled = !current.editState.enhanceEngineEnabled
        updateEdit { it.copy(enhanceEngineEnabled = nextEnabled) }
        showBanner(
            if (nextEnabled) "Studio Enhance Engine: ENABLED (DSP Active)"
            else "Audio Mode: NORMAL (Raw Mic Bypass)"
        )
    }

    fun undo() {
        val current = _activeProject.value ?: return
        val history = _undoStack.value
        if (history.isEmpty()) return

        val previous = history.last()
        _undoStack.value = history.dropLast(1)
        _redoStack.value = (_redoStack.value + current.editState).takeLast(40)

        val updated = current.copy(
            editState = previous,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(updated)
        }
    }

    fun redo() {
        val current = _activeProject.value ?: return
        val future = _redoStack.value
        if (future.isEmpty()) return

        val next = future.last()
        _redoStack.value = future.dropLast(1)
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)

        val updated = current.copy(
            editState = next,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(updated)
        }
    }

    fun togglePlayback() {
        val current = _activeProject.value ?: return
        if (_isRecordingDub.value) {
            stopDubRecording()
        }
        val next = !_isPlaying.value
        if (next && _playheadRatio.value >= current.editState.trimEndRatio) {
            _playheadRatio.value = current.editState.trimStartRatio
            _seekTrigger.value += 1
        }
        _isPlaying.value = next

        if (next && current.mediaUri == null) {
            viewModelScope.launch {
                while (_isPlaying.value && _activeProject.value?.mediaUri == null) {
                    delay(50L)
                    val trimStart = _activeProject.value?.editState?.trimStartRatio ?: 0f
                    val trimEnd = _activeProject.value?.editState?.trimEndRatio ?: 1f
                    val spd = _activeProject.value?.editState?.playbackSpeed ?: 1f
                    val cur = _playheadRatio.value + (0.004f * spd)
                    _playheadRatio.value = if (cur >= trimEnd) trimStart else cur
                }
            }
        }
    }

    fun scrubTo(ratio: Float) {
        _playheadRatio.value = ratio.coerceIn(0f, 1f)
        _seekTrigger.value += 1
    }

    fun onMediaPlayheadTick(ratio: Float) {
        _playheadRatio.value = ratio.coerceIn(0f, 1f)
    }

    fun onMediaDurationResolved(durationMs: Long) {
        val current = _activeProject.value ?: return
        if (durationMs > 0L && current.durationMs != durationMs) {
            _activeProject.value = current.copy(durationMs = durationMs)
        }
    }

    fun onMediaPlaybackCompleted() {
        val trimStart = _activeProject.value?.editState?.trimStartRatio ?: 0f
        _isPlaying.value = false
        _playheadRatio.value = trimStart
        _seekTrigger.value += 1
    }

    fun onMediaPlayerError(message: String) {
        val current = _activeProject.value ?: return
        _isPlaying.value = false
        _activeProject.value = current.copy(mediaUri = null)
        showBanner(message)
    }

    fun startDubRecording() {
        val current = _activeProject.value ?: return
        if (_isRecordingDub.value) return

        val started = audioRecorder.startRecording(
            projectId = current.id,
            scope = viewModelScope,
            onAmplitude = { amp -> _liveMicAmplitude.value = amp },
            onError = { msg ->
                _isRecordingDub.value = false
                _liveMicAmplitude.value = 0f
                showBanner(msg)
            }
        )
        if (started) {
            _isRecordingDub.value = true
            if (!_isPlaying.value) {
                togglePlayback()
            }
        }
    }

    fun stopDubRecording() {
        if (!_isRecordingDub.value) return
        _isRecordingDub.value = false
        _isPlaying.value = false
        _liveMicAmplitude.value = 0f

        viewModelScope.launch {
            val savedPath = audioRecorder.stopRecording()
            if (savedPath != null) {
                updateEdit {
                    it.copy(
                        dubTakeCount = it.dubTakeCount + 1,
                        latestDubWavPath = savedPath
                    )
                }
                val modeTag = if (_activeProject.value?.editState?.enhanceEngineEnabled == true) {
                    "Enhanced DSP"
                } else {
                    "Normal Raw"
                }
                showBanner("Dub take captured ($modeTag)")
            } else {
                showBanner("Recording too short — hold or speak longer")
            }
        }
    }

    fun onMicPermissionDenied() {
        showBanner("Microphone permission required to record voice dubs")
    }

    fun openExportSheet() {
        if (_isRecordingDub.value) stopDubRecording()
        _isPlaying.value = false
        val current = _activeProject.value
        if (current != null) {
            val defaultFmt = if (current.mode == ProjectMode.AUDIO_ONLY) {
                if (_exportSettings.value.format == ExportFormat.AUDIO_M4A) ExportFormat.AUDIO_M4A else ExportFormat.AUDIO_WAV
            } else {
                if (_exportSettings.value.format in listOf(
                        ExportFormat.MP4_VIDEO,
                        ExportFormat.VIDEO_TO_AUDIO_WAV,
                        ExportFormat.VIDEO_TO_AUDIO_M4A
                    )
                ) {
                    _exportSettings.value.format
                } else {
                    ExportFormat.MP4_VIDEO
                }
            }
            _exportSettings.value = _exportSettings.value.copy(format = defaultFmt)
        }
        _showExportSheet.value = true
    }

    fun closeExportSheet() {
        _showExportSheet.value = false
    }

    fun setExportFormat(format: ExportFormat) {
        _exportSettings.value = _exportSettings.value.copy(format = format)
    }

    fun setExportResolution(height: Int) {
        _exportSettings.value = _exportSettings.value.copy(
            resolutionHeight = height.coerceIn(120, 1440)
        )
    }

    fun setExportFps(fps: Int) {
        _exportSettings.value = _exportSettings.value.copy(
            fps = fps.coerceIn(24, 120)
        )
    }

    fun startExportRender() {
        val current = _activeProject.value ?: return
        activeExportJob?.cancel()

        _showExportSheet.value = false
        _isExportScreenOpen.value = true
        _exportProgress.value = 0.02f
        _exportStageMessage.value = "Starting hardware export..."
        _exportResult.value = null
        _exportError.value = null

        val chosenSettings = _exportSettings.value
        activeExportJob = viewModelScope.launch {
            try {
                val res = StudioExportEngine.exportProject(
                    context = appContext,
                    project = current,
                    settings = chosenSettings,
                    onProgress = { pct, stage ->
                        _exportProgress.value = pct
                        _exportStageMessage.value = stage
                    }
                )
                _exportProgress.value = 1.0f
                _exportResult.value = res
            } catch (_: CancellationException) {
                // User cancelled export
            } catch (e: Exception) {
                _exportError.value = e.message ?: "Hardware encoder could not finish this clip."
            }
        }
    }

    fun closeExportScreenToEditor() {
        activeExportJob?.cancel()
        activeExportJob = null
        _isExportScreenOpen.value = false
        _exportResult.value = null
        _exportError.value = null
    }

    fun closeExportScreenToHome() {
        activeExportJob?.cancel()
        activeExportJob = null
        _isExportScreenOpen.value = false
        _exportResult.value = null
        _exportError.value = null
        _activeProject.value = null
    }

    private fun showBanner(message: String) {
        viewModelScope.launch {
            _statusBanner.value = message
            delay(2800L)
            if (_statusBanner.value == message) {
                _statusBanner.value = null
            }
        }
    }
}
