package com.neurasamu.build.neura_dub.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neurasamu.build.neura_dub.audio.StudioAudioRecorder
import com.neurasamu.build.neura_dub.data.DraftRepository
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.DubTakeOption
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportResult
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VideoTool
import com.neurasamu.build.neura_dub.ui.components.VideoPlaybackController
import com.neurasamu.build.neura_dub.ui.components.resolveGlobalTimeMsToClip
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
import kotlin.math.abs

@HiltViewModel
class StudioViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val draftRepository: DraftRepository
) : ViewModel() {

    companion object {
        const val RIPPLE_DELETE = true
        const val MIN_SPLIT_EDGE_MS = 100L
    }

    private val audioRecorder = StudioAudioRecorder(appContext)
    val playbackController = VideoPlaybackController()

    private var activeExportJob: Job? = null
    private var debouncedDraftSaveJob: Job? = null
    private var countdownJob: Job? = null
    private var lastGestureUndoMs: Long = 0L

    val drafts: StateFlow<List<StudioProject>> = draftRepository.drafts

    private val _activeProject = MutableStateFlow<StudioProject?>(null)
    val activeProject: StateFlow<StudioProject?> = _activeProject.asStateFlow()

    private val _dockLevel = MutableStateFlow(DockLevel.ROOT)
    val dockLevel: StateFlow<DockLevel> = _dockLevel.asStateFlow()

    private val _activeVideoTool = MutableStateFlow<VideoTool?>(null)
    val activeVideoTool: StateFlow<VideoTool?> = _activeVideoTool.asStateFlow()

    private val _activeAudioTool = MutableStateFlow<AudioTool?>(null)
    val activeAudioTool: StateFlow<AudioTool?> = _activeAudioTool.asStateFlow()

    private val _selectedVideoClipId = MutableStateFlow<String?>(null)
    val selectedVideoClipId: StateFlow<String?> = _selectedVideoClipId.asStateFlow()

    private val _isVideoClipSelected = MutableStateFlow(false)
    val isVideoClipSelected: StateFlow<Boolean> = _isVideoClipSelected.asStateFlow()

    private val _selectedAudioClipId = MutableStateFlow<String?>(null)
    val selectedAudioClipId: StateFlow<String?> = _selectedAudioClipId.asStateFlow()

    private val _activeClipIndex = MutableStateFlow(0)
    val activeClipIndex: StateFlow<Int> = _activeClipIndex.asStateFlow()

    private val _currentTimeMs = MutableStateFlow(0L)
    val currentTimeMs: StateFlow<Long> = _currentTimeMs.asStateFlow()

    private val _isPlayerReady = MutableStateFlow(true)
    val isPlayerReady: StateFlow<Boolean> = _isPlayerReady.asStateFlow()

    private val _countdownSeconds = MutableStateFlow(0)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds.asStateFlow()

    private val _undoStack = MutableStateFlow<List<EditSnapshot>>(emptyList())
    val undoStack: StateFlow<List<EditSnapshot>> = _undoStack.asStateFlow()

    private val _redoStack = MutableStateFlow<List<EditSnapshot>>(emptyList())
    val redoStack: StateFlow<List<EditSnapshot>> = _redoStack.asStateFlow()

    private val _seekTrigger = MutableStateFlow(0)
    val seekTrigger: StateFlow<Int> = _seekTrigger.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isFullscreenPreview = MutableStateFlow(false)
    val isFullscreenPreview: StateFlow<Boolean> = _isFullscreenPreview.asStateFlow()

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
        resolvedDurationMs: Long? = null,
        openRecordBoothImmediately: Boolean = false,
        videoWidth: Int = 1920,
        videoHeight: Int = 1080
    ) {
        val label = customTitle ?: uri?.lastPathSegment?.substringAfterLast('/') ?: if (mode == ProjectMode.VIDEO) {
            "Anime_Scene_Dub_${(100..999).random()}.mp4"
        } else {
            "Voiceover_Session_${(100..999).random()}.wav"
        }
        val initialDur = resolvedDurationMs ?: if (mode == ProjectMode.VIDEO) 24_000L else 45_000L
        val firstClip = VideoClipItem(
            id = UUID.randomUUID().toString(),
            uriString = uri?.toString(),
            label = label,
            durationMs = initialDur,
            width = videoWidth.coerceAtLeast(1),
            height = videoHeight.coerceAtLeast(1)
        )
        val initialAudioClips = if (mode == ProjectMode.AUDIO_ONLY && uri != null) {
            listOf(
                AudioClipItem(
                    id = UUID.randomUUID().toString(),
                    title = label.substringBeforeLast('.'),
                    sourcePathOrUri = uri.toString(),
                    isUri = true,
                    startMs = 0L,
                    durationMs = initialDur,
                    laneIndex = 0,
                    enhanceEngineEnabled = false,
                    waveformPeaks = MediaMetadataHelper.generateDefaultWaveformPeaks(1)
                )
            )
        } else {
            emptyList()
        }

        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = label.substringBeforeLast('.').ifBlank { "SaMuDub Project" },
            mode = mode,
            mediaUri = uri?.toString(),
            mediaLabel = label,
            durationMs = initialDur,
            updatedAt = System.currentTimeMillis(),
            isDraft = true,
            editState = EditSnapshot(
                videoClips = listOf(firstClip),
                aspectRatio = if (mode == ProjectMode.AUDIO_ONLY) "AUDIO" else "Fit",
                canvasPresetId = "fit",
                canvasZoom = 1.0f,
                canvasPanX = 0f,
                canvasPanY = 0f,
                audioClips = initialAudioClips
            )
        )
        openProjectInternal(
            project = project,
            saveImmediately = true,
            openRecordBoothImmediately = openRecordBoothImmediately
        )

        if (mode == ProjectMode.VIDEO && uri != null) {
            viewModelScope.launch {
                val meta = MediaMetadataHelper.extractVideoMetadata(appContext, uri, label, initialDur)
                onClipMetadataResolved(firstClip.id, meta.durationMs, meta.width, meta.height)
            }
        }
    }

    fun openExistingDraft(project: StudioProject) {
        openProjectInternal(project, saveImmediately = false, openRecordBoothImmediately = false)
    }

    private fun openProjectInternal(
        project: StudioProject,
        saveImmediately: Boolean,
        openRecordBoothImmediately: Boolean
    ) {
        activeExportJob?.cancel()
        debouncedDraftSaveJob?.cancel()
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        _activeProject.value = project
        _selectedVideoClipId.value = project.effectiveVideoClips().firstOrNull()?.id
        _isVideoClipSelected.value = false
        _selectedAudioClipId.value = project.editState.audioClips.lastOrNull()?.id
        _activeClipIndex.value = 0
        _currentTimeMs.value = 0L
        _isPlayerReady.value = project.mediaUri.isNullOrBlank()
        _isFullscreenPreview.value = false

        if (openRecordBoothImmediately) {
            _dockLevel.value = DockLevel.TOOL_DETAIL
            _activeVideoTool.value = null
            _activeAudioTool.value = AudioTool.RECORD_DUB
        } else {
            _dockLevel.value = if (project.mode == ProjectMode.AUDIO_ONLY) DockLevel.AUDIO_TOOLS else DockLevel.ROOT
            _activeVideoTool.value = null
            _activeAudioTool.value = null
        }

        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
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

    private fun scheduleDebouncedDraftSave(updated: StudioProject) {
        debouncedDraftSaveJob?.cancel()
        debouncedDraftSaveJob = viewModelScope.launch {
            delay(600L)
            draftRepository.saveOrUpdateDraft(updated)
        }
    }

    fun onPlayerReadyChanged(ready: Boolean) {
        _isPlayerReady.value = ready
    }

    fun userScrubToTimeMs(targetMs: Long) {
        val current = _activeProject.value ?: return
        val totalDur = current.effectiveTotalDurationMs()
        val safeMs = targetMs.coerceIn(0L, totalDur)
        _currentTimeMs.value = safeMs

        val clips = current.effectiveVideoClips()
        val (clipIdx, _, localMs) = resolveGlobalTimeMsToClip(clips, safeMs)
        if (_activeClipIndex.value != clipIdx) {
            _activeClipIndex.value = clipIdx
        }
        playbackController.seekLocalMsCoalesced(localMs)
        _seekTrigger.value += 1
    }

    fun pausePlayback() {
        if (_isPlaying.value) {
            _isPlaying.value = false
        }
    }

    fun toggleFullscreenPreview() {
        _isFullscreenPreview.value = !_isFullscreenPreview.value
    }

    fun tapVideoClip(clipId: String) {
        _selectedVideoClipId.value = clipId
        _isVideoClipSelected.value = true
        _selectedAudioClipId.value = null
    }

    fun deselectAllClips() {
        _isVideoClipSelected.value = false
        _selectedAudioClipId.value = null
    }

    fun commitTrimSnapshot() {
        val current = _activeProject.value ?: return
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)
        _redoStack.value = emptyList()
    }

    fun liveTrimVideoClip(
        clipId: String,
        newStartRatio: Float,
        newEndRatio: Float,
        edgeLocalMs: Long
    ) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val updatedClips = clips.map { c ->
            if (c.id == clipId) {
                c.copy(
                    trimStartRatio = newStartRatio.coerceIn(c.sourceMinRatio, c.sourceMaxRatio),
                    trimEndRatio = newEndRatio.coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                )
            } else {
                c
            }
        }
        val newTotalDur = updatedClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)

        val updatedProject = current.copy(
            durationMs = newTotalDur,
            editState = current.editState.copy(videoClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updatedProject
        if (_currentTimeMs.value > newTotalDur) {
            _currentTimeMs.value = newTotalDur
        }
        playbackController.seekLocalMsCoalesced(edgeLocalMs.toInt())
        scheduleDebouncedDraftSave(updatedProject)
    }

    /**
     * Non-Destructive SPLIT at current playhead:
     * Divides the video clip (and any overlapping audio clip) into two independent
     * segments sharing the same source URI without copying or re-encoding.
     */
    fun canSplitVideoAtPlayhead(): Boolean {
        val current = _activeProject.value ?: return false
        val playheadMs = _currentTimeMs.value
        var accMs = 0L
        for (c in current.effectiveVideoClips()) {
            val visDur = c.visibleDurationMs()
            if (playheadMs >= accMs && playheadMs <= accMs + visDur) {
                val offset = playheadMs - accMs
                return offset >= MIN_SPLIT_EDGE_MS && offset <= (visDur - MIN_SPLIT_EDGE_MS)
            }
            accMs += visDur
        }
        return false
    }

    fun splitVideoClipAtPlayhead() {
        val current = _activeProject.value ?: return
        val playheadMs = _currentTimeMs.value
        val clips = current.effectiveVideoClips()
        var accMs = 0L
        var splitDone = false
        val newClips = mutableListOf<VideoClipItem>()
        var newlySelectedId: String? = null

        for (c in clips) {
            val visDur = c.visibleDurationMs()
            if (!splitDone && playheadMs >= accMs && playheadMs <= accMs + visDur) {
                val offsetInVis = playheadMs - accMs
                if (offsetInVis >= MIN_SPLIT_EDGE_MS && offsetInVis <= (visDur - MIN_SPLIT_EDGE_MS)) {
                    val splitRatio = (c.trimStartRatio + (offsetInVis.toFloat() / c.durationMs.toFloat()))
                        .coerceIn(c.trimStartRatio + 0.005f, c.trimEndRatio - 0.005f)
                    val leftPart = c.copy(
                        trimEndRatio = splitRatio,
                        sourceMaxRatio = splitRatio
                    )
                    val rightId = UUID.randomUUID().toString()
                    val rightPart = c.copy(
                        id = rightId,
                        label = "${c.label} (2)",
                        trimStartRatio = splitRatio,
                        sourceMinRatio = splitRatio
                    )
                    newClips.add(leftPart)
                    newClips.add(rightPart)
                    newlySelectedId = rightId
                    splitDone = true
                } else {
                    newClips.add(c)
                }
            } else {
                newClips.add(c)
            }
            accMs += visDur
        }

        if (!splitDone) {
            showBanner("Move playhead at least 0.1s away from clip edges to split")
            return
        }

        // Also split any audio clip spanning across playheadMs
        val updatedAudio = current.editState.audioClips.flatMap { ac ->
            val effDur = ac.effectiveDurationMs()
            val relOffset = playheadMs - ac.startMs
            if (relOffset >= MIN_SPLIT_EDGE_MS && relOffset <= effDur - MIN_SPLIT_EDGE_MS) {
                val splitAudioRatio = ac.trimStartRatio + (relOffset.toFloat() / ac.durationMs.toFloat())
                val firstHalf = ac.copy(trimEndRatio = splitAudioRatio)
                val secondHalf = ac.copy(
                    id = UUID.randomUUID().toString(),
                    title = "${ac.title} (2)",
                    startMs = playheadMs,
                    trimStartRatio = splitAudioRatio
                )
                listOf(firstHalf, secondHalf)
            } else {
                listOf(ac)
            }
        }

        updateEdit {
            it.copy(
                videoClips = newClips,
                audioClips = updatedAudio
            )
        }
        if (newlySelectedId != null) {
            _selectedVideoClipId.value = newlySelectedId
            _isVideoClipSelected.value = true
        }
        showBanner("Split clip at playhead")
    }

    /**
     * Deletes the selected video clip (Ripple Delete closes the gap automatically).
     */
    fun deleteSelectedVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (!_isVideoClipSelected.value || clips.size <= 1) {
            showBanner(if (clips.size <= 1) "Cannot delete the only remaining video clip" else "Tap a clip first to delete")
            return
        }
        val targetId = _selectedVideoClipId.value ?: return
        val targetIdx = clips.indexOfFirst { it.id == targetId }
        if (targetIdx < 0) return

        var deletedStartGlobalMs = 0L
        for (i in 0 until targetIdx) {
            deletedStartGlobalMs += clips[i].visibleDurationMs()
        }
        val deletedDurMs = clips[targetIdx].visibleDurationMs()

        val remainingClips = clips.filterNot { it.id == targetId }
        val newTotalDur = remainingClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)

        // Ripple-shift audio clips that started after the deleted segment
        val updatedAudio = if (RIPPLE_DELETE) {
            current.editState.audioClips.map { ac ->
                if (ac.startMs >= deletedStartGlobalMs + deletedDurMs) {
                    ac.copy(startMs = (ac.startMs - deletedDurMs).coerceAtLeast(0L))
                } else {
                    ac
                }
            }
        } else {
            current.editState.audioClips
        }

        updateEdit {
            it.copy(
                videoClips = remainingClips,
                audioClips = updatedAudio
            )
        }
        _activeProject.value = _activeProject.value?.copy(durationMs = newTotalDur)
        _selectedVideoClipId.value = remainingClips.getOrNull(targetIdx.coerceAtMost(remainingClips.lastIndex))?.id
        _isVideoClipSelected.value = false
        _activeClipIndex.value = targetIdx.coerceIn(0, remainingClips.lastIndex)
        if (_currentTimeMs.value > newTotalDur) {
            _currentTimeMs.value = newTotalDur
        }
        showBanner("Clip deleted (Ripple closed gap)")
    }

    fun toggleMuteActiveVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id ?: return
        val target = clips.find { it.id == targetId } ?: return
        val nextMute = !target.isMuted
        updateSelectedVideoClip {
            it.copy(
                isMuted = nextMute,
                volume = if (!nextMute && it.volume <= 0.01f) 1.0f else it.volume
            )
        }
        showBanner(if (nextMute) "Original Video Audio Muted" else "Original Video Audio Unmuted")
    }

    fun setAllVideoClipsVolume(volume: Float, mute: Boolean) {
        val current = _activeProject.value ?: return
        val updatedClips = current.effectiveVideoClips().map { c ->
            c.copy(volume = volume.coerceIn(0f, 2f), isMuted = mute)
        }
        updateEdit { it.copy(videoClips = updatedClips) }
    }

    fun selectCanvasPreset(presetId: String, aspectRatioLabel: String) {
        updateEdit {
            it.copy(
                canvasPresetId = presetId,
                aspectRatio = aspectRatioLabel,
                canvasPanX = 0f,
                canvasPanY = 0f,
                canvasZoom = if (presetId == "fit") 1.0f else it.canvasZoom
            )
        }
    }

    fun updateCanvasTransform(zoom: Float, panX: Float, panY: Float) {
        val current = _activeProject.value ?: return
        val clampedZoom = zoom.coerceIn(0.25f, 4.0f)
        val clampedPanX = panX.coerceIn(-1.2f, 1.2f)
        val clampedPanY = panY.coerceIn(-1.2f, 1.2f)
        val old = current.editState
        if (old.canvasZoom == clampedZoom && old.canvasPanX == clampedPanX && old.canvasPanY == clampedPanY) return

        val now = System.currentTimeMillis()
        if (now - lastGestureUndoMs > 750L) {
            _undoStack.value = (_undoStack.value + old).takeLast(40)
            _redoStack.value = emptyList()
            lastGestureUndoMs = now
        }

        val updated = current.copy(
            editState = old.copy(
                canvasZoom = clampedZoom,
                canvasPanX = clampedPanX,
                canvasPanY = clampedPanY
            ),
            updatedAt = now
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
    }

    fun setCanvasZoom(zoom: Float) {
        val current = _activeProject.value ?: return
        updateCanvasTransform(zoom, current.editState.canvasPanX, current.editState.canvasPanY)
    }

    fun resetCanvasFraming() {
        updateEdit {
            it.copy(
                canvasZoom = 1.0f,
                canvasPanX = 0f,
                canvasPanY = 0f
            )
        }
    }

    fun updateSelectedVideoClip(transform: (VideoClipItem) -> VideoClipItem) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id ?: return
        val updatedClips = clips.map { c ->
            if (c.id == targetId) transform(c) else c
        }
        updateEdit { it.copy(videoClips = updatedClips) }
    }

    fun appendVideoClip(
        uri: Uri,
        titleOverride: String? = null,
        durationOverrideMs: Long? = null,
        widthOverride: Int = 1920,
        heightOverride: Int = 1080
    ) {
        val current = _activeProject.value ?: return
        MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
        val (name, durMs) = if (titleOverride != null && durationOverrideMs != null) {
            titleOverride to durationOverrideMs
        } else {
            MediaMetadataHelper.extractMediaInfo(
                context = appContext,
                uri = uri,
                fallbackName = "Joined_Clip_${current.effectiveVideoClips().size + 1}.mp4",
                fallbackDurationMs = 10_000L
            )
        }
        val newClip = VideoClipItem(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            label = name,
            durationMs = durMs,
            width = widthOverride,
            height = heightOverride
        )
        val existing = current.effectiveVideoClips()
        val updatedList = existing + newClip
        val newTotalDur = updatedList.sumOf { it.visibleDurationMs() }
        updateEdit { it.copy(videoClips = updatedList) }
        _selectedVideoClipId.value = newClip.id
        _isVideoClipSelected.value = true
        _activeProject.value = _activeProject.value?.copy(
            durationMs = newTotalDur,
            mediaUri = current.mediaUri ?: uri.toString()
        )
        showBanner("Joined clip: $name")
    }

    fun addAudioFileToTimeline(uri: Uri, titleOverride: String? = null, durationOverrideMs: Long? = null) {
        val current = _activeProject.value ?: return
        MediaMetadataHelper.takePersistableReadPermission(appContext, uri)
        val (name, durMs) = if (titleOverride != null && durationOverrideMs != null) {
            titleOverride to durationOverrideMs
        } else {
            MediaMetadataHelper.extractMediaInfo(
                context = appContext,
                uri = uri,
                fallbackName = "Audio_Track_${current.editState.audioClips.size + 1}.mp3",
                fallbackDurationMs = 8_000L
            )
        }
        val totalDur = current.effectiveTotalDurationMs()
        val startMs = _currentTimeMs.value.coerceIn(0L, totalDur)
        val nextLane = (current.editState.audioClips.maxOfOrNull { it.laneIndex } ?: -1) + 1
        val newAudioClip = AudioClipItem(
            id = UUID.randomUUID().toString(),
            title = name.substringBeforeLast('.'),
            sourcePathOrUri = uri.toString(),
            isUri = true,
            startMs = startMs,
            durationMs = durMs,
            laneIndex = nextLane,
            enhanceEngineEnabled = false,
            waveformPeaks = MediaMetadataHelper.generateDefaultWaveformPeaks(nextLane + 2)
        )
        updateEdit { it.copy(audioClips = it.audioClips + newAudioClip) }
        _selectedAudioClipId.value = newAudioClip.id
        _isVideoClipSelected.value = false
        showBanner("Audio added on Lane ${nextLane + 1}")
    }

    fun selectAudioClip(clipId: String?) {
        val currentId = _selectedAudioClipId.value
        if (clipId == null || currentId == clipId) {
            _selectedAudioClipId.value = null
            if (_dockLevel.value == DockLevel.TOOL_DETAIL &&
                _activeAudioTool.value in listOf(AudioTool.MIXER, AudioTool.ENHANCE)
            ) {
                _activeAudioTool.value = null
                _dockLevel.value = DockLevel.AUDIO_TOOLS
            }
        } else {
            _selectedAudioClipId.value = clipId
            _isVideoClipSelected.value = false
        }
    }

    fun selectDubTake(clipId: String, takeIndex: Int) {
        val current = _activeProject.value ?: return
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == clipId && takeIndex in ac.takes.indices) {
                val chosen = ac.takes[takeIndex]
                ac.copy(
                    activeTakeIndex = takeIndex,
                    title = chosen.label,
                    sourcePathOrUri = chosen.wavPath,
                    durationMs = chosen.durationMs,
                    trimStartRatio = 0f,
                    trimEndRatio = 1f,
                    waveformPeaks = chosen.waveformPeaks
                )
            } else {
                ac
            }
        }
        updateEdit { it.copy(audioClips = updatedClips) }
        showBanner("Switched to Take ${takeIndex + 1}")
    }

    fun setMicLatencyOffsetMs(offsetMs: Int) {
        updateEdit { it.copy(micLatencyOffsetMs = offsetMs.coerceIn(-300, 300)) }
    }

    fun moveAudioClip(clipId: String, deltaRatio: Float) {
        val current = _activeProject.value ?: return
        val totalDur = current.effectiveTotalDurationMs()
        val deltaMs = (deltaRatio * totalDur).toLong()
        if (deltaMs == 0L) return
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == clipId) {
                val maxStart = (totalDur - 200L).coerceAtLeast(0L)
                ac.copy(startMs = (ac.startMs + deltaMs).coerceIn(0L, maxStart))
            } else {
                ac
            }
        }
        val updated = current.copy(
            editState = current.editState.copy(audioClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
    }

    fun splitSelectedAudioClipAtPlayhead() {
        val current = _activeProject.value ?: return
        val selId = _selectedAudioClipId.value ?: return
        val target = current.editState.audioClips.find { it.id == selId } ?: return
        val playheadMs = _currentTimeMs.value

        val effDur = target.effectiveDurationMs()
        val relOffset = playheadMs - target.startMs
        if (relOffset < MIN_SPLIT_EDGE_MS || relOffset > effDur - MIN_SPLIT_EDGE_MS) {
            showBanner("Move playhead inside the selected audio clip to split")
            return
        }

        val splitRatio = target.trimStartRatio + (relOffset.toFloat() / target.durationMs.toFloat())
        val firstHalf = target.copy(trimEndRatio = splitRatio)
        val secondHalf = target.copy(
            id = UUID.randomUUID().toString(),
            title = "${target.title} (2)",
            startMs = playheadMs,
            trimStartRatio = splitRatio,
            laneIndex = target.laneIndex + 1
        )
        val newList = current.editState.audioClips.flatMap { ac ->
            if (ac.id == selId) listOf(firstHalf, secondHalf) else listOf(ac)
        }
        updateEdit { it.copy(audioClips = newList) }
        _selectedAudioClipId.value = secondHalf.id
        showBanner("Split audio clip at playhead")
    }

    fun deleteSelectedAudioClip() {
        val current = _activeProject.value ?: return
        val selId = _selectedAudioClipId.value ?: return
        val filtered = current.editState.audioClips.filterNot { it.id == selId }
        updateEdit {
            it.copy(
                audioClips = filtered,
                latestDubWavPath = filtered.lastOrNull { c -> !c.isUri }?.sourcePathOrUri
            )
        }
        _selectedAudioClipId.value = filtered.lastOrNull()?.id
        if (_dockLevel.value == DockLevel.TOOL_DETAIL) {
            _activeAudioTool.value = null
            _dockLevel.value = DockLevel.AUDIO_TOOLS
        }
        showBanner("Audio clip deleted")
    }

    fun toggleSelectedClipEnhanceEngine() {
        val current = _activeProject.value ?: return
        val selId = _selectedAudioClipId.value
        if (selId != null) {
            val target = current.editState.audioClips.find { it.id == selId } ?: return
            val nextEnabled = !target.enhanceEngineEnabled
            updateSelectedAudioClip { it.copy(enhanceEngineEnabled = nextEnabled) }
            showBanner(if (nextEnabled) "Clip Enhance DSP: ON" else "Clip Audio: NORMAL (Raw)")
        } else {
            val nextEnabled = !current.editState.enhanceEngineEnabled
            updateEdit { it.copy(enhanceEngineEnabled = nextEnabled) }
            showBanner(if (nextEnabled) "Studio Enhance Engine: ON" else "Audio Mode: NORMAL (Raw)")
        }
    }

    fun updateSelectedAudioClip(transform: (AudioClipItem) -> AudioClipItem) {
        val current = _activeProject.value ?: return
        val targetId = _selectedAudioClipId.value ?: current.editState.audioClips.lastOrNull()?.id ?: return
        _selectedAudioClipId.value = targetId
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == targetId) transform(ac) else ac
        }
        updateEdit { it.copy(audioClips = updatedClips) }
    }

    fun openVideoEditMenu() {
        _selectedAudioClipId.value = null
        _activeAudioTool.value = null
        _activeVideoTool.value = null
        _dockLevel.value = DockLevel.VIDEO_TOOLS
    }

    fun openAudioEditMenu() {
        _isVideoClipSelected.value = false
        _activeVideoTool.value = null
        _activeAudioTool.value = null
        _dockLevel.value = DockLevel.AUDIO_TOOLS
    }

    fun selectVideoTool(tool: VideoTool) {
        when (tool) {
            VideoTool.SPLIT -> splitVideoClipAtPlayhead()
            VideoTool.DELETE -> deleteSelectedVideoClip()
            else -> {
                _selectedAudioClipId.value = null
                _activeVideoTool.value = tool
                _activeAudioTool.value = null
                _dockLevel.value = DockLevel.TOOL_DETAIL
            }
        }
    }

    fun selectAudioTool(tool: AudioTool) {
        when (tool) {
            AudioTool.SPLIT -> splitSelectedAudioClipAtPlayhead()
            AudioTool.DELETE -> deleteSelectedAudioClip()
            else -> {
                if (tool == AudioTool.MIXER && _selectedAudioClipId.value == null) {
                    _selectedAudioClipId.value = _activeProject.value?.editState?.audioClips?.lastOrNull()?.id
                }
                _activeAudioTool.value = tool
                _activeVideoTool.value = null
                _dockLevel.value = DockLevel.TOOL_DETAIL
            }
        }
    }

    fun navigateDockBack(): Boolean {
        val currentProject = _activeProject.value ?: return false
        if (_isFullscreenPreview.value) {
            _isFullscreenPreview.value = false
            return true
        }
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
                if (_selectedAudioClipId.value != null || _isVideoClipSelected.value) {
                    _selectedAudioClipId.value = null
                    _isVideoClipSelected.value = false
                } else if (currentProject.mode == ProjectMode.AUDIO_ONLY) {
                    _showExitDialog.value = true
                } else {
                    _activeVideoTool.value = null
                    _activeAudioTool.value = null
                    _dockLevel.value = DockLevel.ROOT
                }
                true
            }
            DockLevel.ROOT -> {
                if (_isVideoClipSelected.value) {
                    _isVideoClipSelected.value = false
                } else {
                    _showExitDialog.value = true
                }
                true
            }
        }
    }

    fun requestTopLeftExit() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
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
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Saved to Drafts")
        }
    }

    fun discardAndCloseEditor() {
        val current = _activeProject.value ?: return
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.deleteDraft(current.id)
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Draft discarded")
        }
    }

    fun autoSaveOnBackground() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        if (_isRecordingDub.value) {
            stopDubRecording()
        }
        val current = _activeProject.value ?: return
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
        }
    }

    fun updateEdit(transform: (EditSnapshot) -> EditSnapshot) {
        val current = _activeProject.value ?: return
        val oldSnapshot = current.editState
        val newSnapshot = transform(oldSnapshot)
        if (oldSnapshot == newSnapshot) return

        val now = System.currentTimeMillis()
        if (now - lastGestureUndoMs > 450L) {
            _undoStack.value = (_undoStack.value + oldSnapshot).takeLast(40)
            _redoStack.value = emptyList()
            lastGestureUndoMs = now
        }

        val updated = current.copy(
            editState = newSnapshot,
            updatedAt = now
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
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
        scheduleDebouncedDraftSave(updated)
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
        scheduleDebouncedDraftSave(updated)
    }

    fun togglePlayback() {
        val current = _activeProject.value ?: return
        if (_isRecordingDub.value) {
            stopDubRecording()
        }
        val next = !_isPlaying.value
        val totalDur = current.effectiveTotalDurationMs()
        if (next && _currentTimeMs.value >= totalDur - 60L) {
            _currentTimeMs.value = 0L
            _activeClipIndex.value = 0
            playbackController.seekLocalMsCoalesced(0)
            _seekTrigger.value += 1
        }
        _isPlaying.value = next

        val hasRealMedia = current.effectiveVideoClips().any { !it.uriString.isNullOrBlank() }
        if (next && !hasRealMedia) {
            viewModelScope.launch {
                while (_isPlaying.value && _activeProject.value != null) {
                    delay(16L)
                    val spd = _activeProject.value?.editState?.playbackSpeed ?: 1f
                    val nextMs = _currentTimeMs.value + (16L * spd).toLong()
                    if (nextMs >= totalDur) {
                        _currentTimeMs.value = totalDur
                        _isPlaying.value = false
                    } else {
                        _currentTimeMs.value = nextMs
                    }
                }
            }
        }
    }

    fun onFrameTimeUpdate(globalTimeMs: Long) {
        _currentTimeMs.value = globalTimeMs.coerceAtLeast(0L)
    }

    fun onAdvanceToClipIndex(nextIndex: Int) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (nextIndex in clips.indices) {
            _activeClipIndex.value = nextIndex
        }
    }

    fun onClipMetadataResolved(clipId: String, durationMs: Long, width: Int, height: Int) {
        val current = _activeProject.value ?: return
        val updatedClips = current.effectiveVideoClips().map { c ->
            if (c.id == clipId) {
                c.copy(
                    durationMs = if (durationMs > 0L) durationMs else c.durationMs,
                    width = if (width > 0) width else c.width,
                    height = if (height > 0) height else c.height
                )
            } else {
                c
            }
        }
        val newTotal = updatedClips.sumOf { it.visibleDurationMs() }
        _activeProject.value = current.copy(
            durationMs = newTotal,
            editState = current.editState.copy(videoClips = updatedClips)
        )
    }

    fun onMediaDurationResolved(durationMs: Long) {
        val current = _activeProject.value ?: return
        if (durationMs > 0L && current.durationMs != durationMs) {
            _activeProject.value = current.copy(durationMs = durationMs)
        }
    }

    fun onMediaPlaybackCompleted() {
        _isPlaying.value = false
    }

    fun onMediaPlayerError(message: String) {
        val current = _activeProject.value ?: return
        _isPlaying.value = false
        _activeProject.value = current.copy(mediaUri = null)
        showBanner(message)
    }

    private var recordingStartPlayheadMs: Long = 0L

    fun startDubRecordingWithCountdown() {
        if (_isRecordingDub.value || _countdownSeconds.value > 0) return
        _isPlaying.value = false
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                _countdownSeconds.value = sec
                delay(650L)
            }
            _countdownSeconds.value = 0
            startDubRecordingImmediate()
        }
    }

    fun startDubRecordingImmediate() {
        val current = _activeProject.value ?: return
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        if (_isRecordingDub.value) return

        val latencyOffset = current.editState.micLatencyOffsetMs.toLong()
        recordingStartPlayheadMs = (_currentTimeMs.value - latencyOffset).coerceAtLeast(0L)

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
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        if (!_isRecordingDub.value) return
        _isRecordingDub.value = false
        _isPlaying.value = false
        _liveMicAmplitude.value = 0f

        viewModelScope.launch {
            val savedPath = audioRecorder.stopRecording()
            val current = _activeProject.value ?: return@launch
            if (savedPath != null) {
                val (wavDurMs, peaks) = MediaMetadataHelper.extractWavPeaks(savedPath)
                val takeNum = current.editState.dubTakeCount + 1

                // Check if user recorded another take at the same timeline position (within 400ms)
                val existingSameSpot = current.editState.audioClips.find { ac ->
                    !ac.isUri && abs(ac.startMs - recordingStartPlayheadMs) <= 400L
                }

                if (existingSameSpot != null) {
                    val existingTakes = existingSameSpot.takes.ifEmpty {
                        listOf(
                            DubTakeOption(
                                takeId = UUID.randomUUID().toString(),
                                label = "Take 1",
                                wavPath = existingSameSpot.sourcePathOrUri,
                                durationMs = existingSameSpot.durationMs,
                                waveformPeaks = existingSameSpot.waveformPeaks
                            )
                        )
                    }
                    val newTakeIndex = existingTakes.size
                    val newTake = DubTakeOption(
                        takeId = UUID.randomUUID().toString(),
                        label = "Take ${newTakeIndex + 1}",
                        wavPath = savedPath,
                        durationMs = wavDurMs,
                        waveformPeaks = peaks
                    )
                    val updatedTakes = existingTakes + newTake
                    val updatedClips = current.editState.audioClips.map { ac ->
                        if (ac.id == existingSameSpot.id) {
                            ac.copy(
                                title = newTake.label,
                                sourcePathOrUri = savedPath,
                                durationMs = wavDurMs,
                                trimStartRatio = 0f,
                                trimEndRatio = 1f,
                                waveformPeaks = peaks,
                                takes = updatedTakes,
                                activeTakeIndex = newTakeIndex
                            )
                        } else {
                            ac
                        }
                    }
                    updateEdit {
                        it.copy(
                            dubTakeCount = takeNum,
                            latestDubWavPath = savedPath,
                            audioClips = updatedClips
                        )
                    }
                    _selectedAudioClipId.value = existingSameSpot.id
                    userScrubToTimeMs(recordingStartPlayheadMs)
                    showBanner("Saved ${newTake.label} (${String.format("%.1fs", wavDurMs / 1000f)})")
                } else {
                    val nextLane = (current.editState.audioClips.maxOfOrNull { it.laneIndex } ?: -1) + 1
                    val firstTake = DubTakeOption(
                        takeId = UUID.randomUUID().toString(),
                        label = "Take 1",
                        wavPath = savedPath,
                        durationMs = wavDurMs,
                        waveformPeaks = peaks
                    )
                    val newDubClip = AudioClipItem(
                        id = UUID.randomUUID().toString(),
                        title = String.format("%02d • Take 1", takeNum),
                        sourcePathOrUri = savedPath,
                        isUri = false,
                        startMs = recordingStartPlayheadMs,
                        durationMs = wavDurMs,
                        laneIndex = nextLane,
                        enhanceEngineEnabled = current.editState.enhanceEngineEnabled,
                        voicePreset = current.editState.voicePreset,
                        noiseGate = current.editState.noiseGate,
                        deReverb = current.editState.deReverb,
                        eqBass = current.editState.eqBass,
                        eqPresence = current.editState.eqPresence,
                        compressorDrive = current.editState.compressorDrive,
                        pitchSemitones = current.editState.pitchSemitones,
                        waveformPeaks = peaks,
                        takes = listOf(firstTake),
                        activeTakeIndex = 0
                    )
                    updateEdit {
                        it.copy(
                            dubTakeCount = takeNum,
                            latestDubWavPath = savedPath,
                            audioClips = it.audioClips + newDubClip
                        )
                    }
                    _selectedAudioClipId.value = newDubClip.id
                    userScrubToTimeMs(recordingStartPlayheadMs)
                    showBanner("Recorded Dub #${String.format("%02d", takeNum)} (${String.format("%.1fs", wavDurMs / 1000f)})")
                }
            } else {
                showBanner("Recording too short — hold or speak longer")
            }
        }
    }

    fun onMicPermissionDenied() {
        showBanner("Microphone permission required to record voice dubs")
    }

    fun openExportSheet() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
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
        _exportStageMessage.value = "Starting 48kHz stereo hardware export..."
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
