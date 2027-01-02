package com.neurasamu.build.neura_dub.ui

import com.neurasamu.build.neura_dub.model.McpTokenMode

import com.neurasamu.build.neura_dub.media.OfflineCharacterFxEngine

import com.neurasamu.build.neura_dub.media.slowmo.SmoothSlowMoBakeEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.ai.AgentConversationTurn
import com.neurasamu.build.neura_dub.media.ai.McpAgentRunner
import com.neurasamu.build.neura_dub.media.ai.McpToolRegistry
import com.neurasamu.build.neura_dub.media.ai.McpVisualBridge
import com.neurasamu.build.neura_dub.model.AiErrorKind
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.McpPlanStepStatus
import com.neurasamu.build.neura_dub.model.McpPlannedStep
import com.neurasamu.build.neura_dub.model.McpChatMessage
import com.neurasamu.build.neura_dub.model.McpChatRole
import com.neurasamu.build.neura_dub.model.McpToolCall
import com.neurasamu.build.neura_dub.model.McpToolExecutionResult
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

import com.neurasamu.build.neura_dub.data.AiProviderRepository
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState

import com.neurasamu.build.neura_dub.data.VirtualStorageRepository
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualStorageItem

import com.neurasamu.build.neura_dub.media.MotionTrackingEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import kotlin.math.roundToLong

import com.neurasamu.build.neura_dub.media.VideoStabilizerEngine

import android.content.Context
import android.net.Uri
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import android.os.Build
import android.media.MediaCodec
import android.media.AudioFormat
import android.media.MediaMuxer
import android.media.MediaFormat
import android.media.MediaExtractor
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neurasamu.build.neura_dub.audio.MasterAudioMixerEngine
import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.audio.WaveformEnergyCache
import com.neurasamu.build.neura_dub.audio.WaveformPeakCache
import com.neurasamu.build.neura_dub.audio.AudioTimelineEngine
import com.neurasamu.build.neura_dub.audio.VoiceFxPreset
import com.neurasamu.build.neura_dub.audio.ClipFxState
import com.neurasamu.build.neura_dub.audio.AudioFxEngine
import com.neurasamu.build.neura_dub.audio.AudioFxConstants
import com.neurasamu.build.neura_dub.audio.AudioTimelineConstants
import com.neurasamu.build.neura_dub.audio.AudioEditSheetSession
import com.neurasamu.build.neura_dub.audio.StudioAudioRecorder
import com.neurasamu.build.neura_dub.data.DraftRepository
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
import com.neurasamu.build.neura_dub.data.MusicLibraryRepository
import com.neurasamu.build.neura_dub.ui.components.MakeEffectsUiState
import com.neurasamu.build.neura_dub.ui.components.EffectsApplyStage
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.reverse.ReverseClipEngine
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.data.EffectsPresetRepository
import com.neurasamu.build.neura_dub.data.MakeItYoursRepository
import com.neurasamu.build.neura_dub.media.MakeItYoursEngine
import com.neurasamu.build.neura_dub.media.MakeItYoursShareCodec
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import com.neurasamu.build.neura_dub.model.TemplateAudioOverride
import com.neurasamu.build.neura_dub.model.TemplatePickedClip
import com.neurasamu.build.neura_dub.audio.AudioBeatDetector
import com.neurasamu.build.neura_dub.media.PreviewProxyTranscoder
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.media.StudioNotificationHelper
import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.AudioTool
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.DockLevel
import com.neurasamu.build.neura_dub.model.DubTakeOption
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ExportFormat
import com.neurasamu.build.neura_dub.model.ExportResult
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.LiveRecordingState
import com.neurasamu.build.neura_dub.model.MusicLibraryItem
import com.neurasamu.build.neura_dub.model.PerfTelemetryState
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VideoTool
import com.neurasamu.build.neura_dub.ui.components.RecordBoothConstants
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

@HiltViewModel
class StudioViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val draftRepository: DraftRepository,
    private val musicLibraryRepository: MusicLibraryRepository,
    private val effectsPresetRepository: EffectsPresetRepository,
    private val virtualStorageRepository: VirtualStorageRepository,
    private val aiProviderRepository: AiProviderRepository,
    private val makeItYoursRepository: MakeItYoursRepository
) : ViewModel() {

    companion object {
        const val RIPPLE_DELETE = true
        const val MIN_SPLIT_EDGE_MS = 100L
        const val DSP_CACHE_DEBOUNCE_MS = 250L
        private const val PREFS_NAME = "samudub_studio_prefs"
        private const val KEY_SYNC_OFFSET_MS = "global_sync_offset_ms"
        private const val KEY_RECORD_TIMER = "record_timer_enabled"
        private const val KEY_MUTE_OTHERS = "mute_others_while_recording"
    }

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audioRecorder = StudioAudioRecorder(appContext)
    val masterAudioEngine = MasterAudioMixerEngine(appContext)
    val playbackController = VideoPlaybackController()
    val virtualStorageItems: StateFlow<List<VirtualStorageItem>> = virtualStorageRepository.items
    val aiProviderState: StateFlow<AiProviderUiState> = aiProviderRepository.uiState
    val savedTemplates: StateFlow<List<MakeItYoursTemplate>> = makeItYoursRepository.templates
    private val _activeMakeItYoursTemplate = MutableStateFlow<MakeItYoursTemplate?>(null)
    val activeMakeItYoursTemplate: StateFlow<MakeItYoursTemplate?> = _activeMakeItYoursTemplate.asStateFlow()

    init {
        viewModelScope.launch {
            virtualStorageRepository.load()
            aiProviderRepository.load()
            makeItYoursRepository.load()
        }
    }

    fun openMakeItYoursTemplate(template: MakeItYoursTemplate) {
        _activeMakeItYoursTemplate.value = template
    }

    fun closeMakeItYoursTemplate() {
        _activeMakeItYoursTemplate.value = null
    }

    fun deleteSavedTemplate(templateId: String) {
        viewModelScope.launch {
            makeItYoursRepository.deleteTemplate(templateId)
            showBanner("Template removed")
        }
    }

    fun saveCurrentProjectAsMakeItYoursTemplate(customTitle: String? = null): String? {
        val current = _activeProject.value ?: return null
        val tpl = MakeItYoursEngine.extractFromProject(
            project = current,
            customTitle = customTitle,
            storageItems = virtualStorageRepository.items.value
        )
        viewModelScope.launch {
            makeItYoursRepository.saveTemplate(tpl)
        }
        val shareLink = MakeItYoursShareCodec.encodeShareLink(tpl)
        showBanner("Saved template '${tpl.title}' & copied link!")
        return shareLink
    }

    fun importTemplateFromCodeOrLink(rawTextOrUrl: String) {
        val decoded = MakeItYoursShareCodec.extractAndDecode(rawTextOrUrl)
        if (decoded == null) {
            showBanner("No valid NeuraDub template code found")
            return
        }
        viewModelScope.launch {
            makeItYoursRepository.saveTemplate(decoded)
        }
        _activeMakeItYoursTemplate.value = decoded
        showBanner("Loaded template: ${decoded.title}")
    }

    fun instantiateMakeItYoursTemplate(
        template: MakeItYoursTemplate,
        pickedClips: List<TemplatePickedClip>,
        textOverrides: Map<String, String>,
        audioOverride: TemplateAudioOverride?
    ) {
        if (pickedClips.isEmpty()) return
        viewModelScope.launch {
            val resolvedAudio = if (audioOverride != null && audioOverride.beatResnap) {
                val beats = withContext(Dispatchers.IO) {
                    runCatching {
                        val tempAudioClip = AudioClipItem(
                            id = "miy_beat_probe",
                            kind = ClipKind.MUSIC,
                            title = audioOverride.title,
                            sourcePathOrUri = audioOverride.uriString,
                            isUri = true,
                            startMs = 0L,
                            durationMs = audioOverride.durationMs.coerceAtLeast(1_000L)
                        )
                        val tempProj = StudioProject(
                            id = "miy_probe",
                            title = "Beat Probe",
                            mode = ProjectMode.AUDIO_ONLY,
                            durationMs = audioOverride.durationMs.coerceAtLeast(1_000L),
                            editState = EditSnapshot(audioClips = listOf(tempAudioClip))
                        )
                        AudioBeatDetector.detectBeatsMs(appContext, tempProj, audioOverride.durationMs.coerceAtLeast(1_000L))
                    }.getOrDefault(emptyList())
                }
                audioOverride.copy(detectedBeatsMs = beats)
            } else audioOverride

            val result = MakeItYoursEngine.instantiate(
                template = template,
                pickedMedia = pickedClips,
                textOverrides = textOverrides,
                replacementAudio = resolvedAudio,
                storageItems = virtualStorageRepository.items.value
            )
            _activeMakeItYoursTemplate.value = null
            openProjectInternal(
                project = result.project,
                saveImmediately = true,
                openRecordBoothImmediately = false
            )
            val videoClipsOnly = result.project.effectiveVideoClips().filter { !it.isPhoto && !it.uriString.isNullOrBlank() }
            if (videoClipsOnly.isEmpty()) {
                _perfTelemetry.value = _perfTelemetry.value.copy(isProxyReady = true, proxyProgress = 1f)
                _isPlayerReady.value = true
                scheduleAudioCacheRebuild(result.project, debounceMs = 0L)
            } else {
                videoClipsOnly.forEach { vc ->
                    vc.uriString?.let { u -> prepareProxyAndAudioCacheForClip(vc.id, Uri.parse(u)) }
                }
            }
            val snapNote = if (result.beatResnappedCuts > 0) " · ${result.beatResnappedCuts} beat-snapped cuts" else ""
            showBanner("Created '${result.project.title}'$snapNote")
        }
    }

    fun saveAndDiscoverAiProvider(
        profileId: String?,
        name: String,
        providerType: AiProviderType,
        baseUrl: String,
        rawApiKey: String
    ) {
        viewModelScope.launch {
            val res = aiProviderRepository.saveProfileAndDiscover(
                profileId = profileId,
                name = name,
                providerType = providerType,
                baseUrl = baseUrl,
                rawApiKeyInput = rawApiKey
            )
            showBanner(res.message)
        }
    }

    fun selectAiProviderProfile(profileId: String) {
        viewModelScope.launch {
            aiProviderRepository.selectProfile(profileId)
        }
    }

    fun deleteAiProviderProfile(profileId: String) {
        viewModelScope.launch {
            aiProviderRepository.deleteProfile(profileId)
            showBanner("Removed AI provider profile")
        }
    }

    fun selectAiModel(modelId: String) {
        viewModelScope.launch {
            aiProviderRepository.selectModel(modelId)
            showBanner("Active AI model: $modelId")
        }
    }

    fun setMcpMaxSteps(steps: Int) {
        _mcpAgentState.value = _mcpAgentState.value.copy(maxSteps = steps.coerceIn(0, 60))
    }

    fun cycleMcpTokenMode() {
        val next = _mcpAgentState.value.tokenMode.next()
        _mcpAgentState.value = _mcpAgentState.value.copy(tokenMode = next)
        showBanner("AI Mode: ${next.shortLabel} — ${next.detail}")
    }

    fun setMcpTokenMode(mode: McpTokenMode) {
        _mcpAgentState.value = _mcpAgentState.value.copy(tokenMode = mode)
    }

    fun clearMcpChat() {
        mcpAgentJob?.cancel()
        mcpAgentJob = null
        mcpConversationHistory.clear()
        _mcpAgentState.value = McpAgentUiState(
            maxSteps = _mcpAgentState.value.maxSteps,
            tokenMode = _mcpAgentState.value.tokenMode
        )
    }

    fun openMcpWorkspace(fromEditor: Boolean = false) {
        pausePlayback()
        mcpOpenedFromEditor = fromEditor
        _isMcpWorkspaceOpen.value = true
    }

    fun closeMcpWorkspace() {
        pausePlayback()
        _isMcpWorkspaceOpen.value = false
        if (!mcpOpenedFromEditor && _activeProject.value != null) {
            saveDraftAndCloseEditor()
        }
        mcpOpenedFromEditor = false
    }

    fun openFullEditorFromMcp() {
        pausePlayback()
        mcpOpenedFromEditor = false
        _isMcpWorkspaceOpen.value = false
    }

    fun loadMyFolderIntoMcpPreview() {
        val created = createProjectFromStorageUris()
        if (created == null) {
            showBanner("Add at least 1 video or photo to My Folder first")
        } else {
            showBanner("Loaded ${created.effectiveVideoClips().size} clip(s) into Live Preview")
        }
    }

    fun stopMcpAgent() {
        mcpAgentJob?.cancel()
        mcpAgentJob = null
        _mcpAgentState.value = _mcpAgentState.value.copy(
            isRunning = false,
            activeStepStatus = "",
            liveSteps = emptyList()
        )
        showBanner("AI Agent stopped")
    }

    fun sendMcpUserMessage(rawText: String, attachedItemIds: List<String> = emptyList()) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() && attachedItemIds.isEmpty()) return

        val provState = aiProviderRepository.uiState.value
        val activeProfile = provState.activeProfile
        val apiKey = aiProviderRepository.readActiveApiKey()
        val isLocalEndpoint = activeProfile != null && com.neurasamu.build.neura_dub.media.ai.AiProviderClient.isLocalOrPrivateEndpoint(activeProfile.baseUrl)
        if (activeProfile == null || (apiKey.isBlank() && !isLocalEndpoint) || activeProfile.selectedModelId.isBlank()) {
            val err = "Connect a provider and select a live model in API Settings first."
            _mcpAgentState.value = _mcpAgentState.value.copy(
                messages = _mcpAgentState.value.messages + McpChatMessage(
                    id = "err_${System.currentTimeMillis()}",
                    role = McpChatRole.SYSTEM_ERROR,
                    text = err,
                    errorKind = AiErrorKind.MISSING_KEY_OR_URL
                ),
                lastError = err
            )
            return
        }

        val displayPrompt = prompt.ifBlank { "Edit using the attached media files." }
        val userMsg = McpChatMessage(
            id = "u_${System.currentTimeMillis()}",
            role = McpChatRole.USER,
            text = displayPrompt,
            attachedItemIds = attachedItemIds
        )
        _mcpAgentState.value = _mcpAgentState.value.copy(
            messages = _mcpAgentState.value.messages + userMsg,
            isRunning = true,
            activeStepStatus = "Connecting to ${activeProfile.selectedModelId}...",
            currentStepIndex = 0,
            liveSteps = emptyList(),
            planSteps = emptyList(),
            planComplexity = "",
            lastError = null
        )

        val tokenMode = _mcpAgentState.value.tokenMode
        val selectedModelMeta = provState.discoveredModels.firstOrNull { it.id == activeProfile.selectedModelId }
        val modelVisionCapable = selectedModelMeta?.supportsVision ?: true
        val allowVision = modelVisionCapable && tokenMode != McpTokenMode.ECONOMY
        val maxSteps = when (tokenMode) {
            McpTokenMode.ECONOMY -> if (_mcpAgentState.value.maxSteps > 0) _mcpAgentState.value.maxSteps.coerceAtMost(8) else 10
            else -> _mcpAgentState.value.maxSteps
        }

        mcpAgentJob?.cancel()
        mcpAgentJob = viewModelScope.launch {
            val storageList = virtualStorageRepository.items.value
            val attachedItems = attachedItemIds.mapNotNull { id -> storageList.firstOrNull { it.id == id } }
            val videoCount = storageList.count { it.folder == VirtualFolder.MY && it.kind == VirtualMediaKind.VIDEO }
            val photoCount = storageList.count { it.folder == VirtualFolder.MY && it.kind == VirtualMediaKind.PHOTO }
            val audioCount = storageList.count { it.folder == VirtualFolder.AUDIO }
            val refCount = storageList.count { it.folder == VirtualFolder.REFERENCE }
            val proj = _activeProject.value
            val workspaceHint = buildString {
                append("Token Mode: ${tokenMode.name} (${tokenMode.detail})\n")
                if (tokenMode == McpTokenMode.ECONOMY) {
                    append("ECONOMY MODE: Keep replies ultra-concise, minimize tool calls, batch all edits into a single apply_studio_json call.\n")
                }
                append("Active Project: ")
                if (proj != null) {
                    val clipsNow = proj.effectiveVideoClips()
                    val clipTags = clipsNow.mapIndexed { i, c -> c.sequenceBadge(i) }.joinToString(", ")
                    append("${proj.title} (${clipsNow.size} clips [$clipTags], ${proj.effectiveTotalDurationMs()}ms, aspect=${proj.editState.aspectRatio}, audioTracks=${proj.editState.audioClips.size})")
                } else {
                    append("None open yet")
                }
                append("\nVirtual Storage: Videos=$videoCount, Photos=$photoCount, Audio=$audioCount, Reference=$refCount.")
            }

            val enrichedPrompt = if (attachedItems.isNotEmpty()) {
                val manifest = attachedItems.joinToString("\n") { item ->
                    val dur = if (item.durationMs > 0L) " (${item.durationMs}ms)" else ""
                    "- ${item.storageUri()} [${item.kind.name}$dur]"
                }
                "$displayPrompt\n\n[Attached Virtual Storage Files]\n$manifest"
            } else {
                displayPrompt
            }

            val attachedVisionImages = if (allowVision && attachedItems.isNotEmpty()) {
                val imgCap = if (tokenMode == McpTokenMode.PRO_VISION) 6 else 3
                val dimCap = if (tokenMode == McpTokenMode.PRO_VISION) 640 else 448
                attachedItems
                    .filter { it.kind != VirtualMediaKind.AUDIO }
                    .take(imgCap)
                    .mapNotNull { item ->
                        McpVisualBridge.peekStorageItemImage(appContext, item, timeMs = 0L, maxDim = dimCap)
                    }
            } else {
                emptyList()
            }

            val historyWindow = when (tokenMode) {
                McpTokenMode.ECONOMY -> 14
                McpTokenMode.BALANCED -> 32
                McpTokenMode.PRO_VISION -> 48
            }

            val runResult = McpAgentRunner.runAgentTurn(
                providerType = activeProfile.providerType,
                baseUrl = activeProfile.baseUrl,
                apiKey = apiKey,
                modelId = activeProfile.selectedModelId,
                allowVisionImages = allowVision,
                workspaceHint = workspaceHint,
                priorHistory = mcpConversationHistory.takeLast(historyWindow),
                userMessage = enrichedPrompt,
                userImages = attachedVisionImages,
                maxSteps = maxSteps,
                onStatusUpdate = { stepIdx, status ->
                    _mcpAgentState.value = _mcpAgentState.value.copy(
                        currentStepIndex = stepIdx,
                        activeStepStatus = status
                    )
                },
                onStepRecorded = { step ->
                    _mcpAgentState.value = _mcpAgentState.value.copy(
                        liveSteps = _mcpAgentState.value.liveSteps + step
                    )
                },
                toolExecutor = { tc -> executeMcpToolCall(tc) }
            )

            mcpConversationHistory.clear()
            mcpConversationHistory.addAll(runResult.updatedHistory.takeLast(48))

            val finalPlan = _mcpAgentState.value.planSteps.map { ps ->
                if (runResult.success && ps.status != McpPlanStepStatus.FAILED) {
                    ps.copy(status = McpPlanStepStatus.COMPLETED)
                } else ps
            }
            val replyMsg = McpChatMessage(
                id = "a_${System.currentTimeMillis()}",
                role = if (runResult.success) McpChatRole.ASSISTANT else McpChatRole.SYSTEM_ERROR,
                text = runResult.finalText,
                steps = runResult.steps,
                planSteps = finalPlan,
                complexity = _mcpAgentState.value.planComplexity,
                errorKind = runResult.errorKind
            )
            _mcpAgentState.value = _mcpAgentState.value.copy(
                messages = _mcpAgentState.value.messages + replyMsg,
                isRunning = false,
                activeStepStatus = "",
                liveSteps = emptyList(),
                planSteps = emptyList(),
                planComplexity = "",
                lastQuota = runResult.lastQuota ?: _mcpAgentState.value.lastQuota,
                lastError = if (runResult.success) null else runResult.finalText
            )
        }
    }

    private suspend fun executeMcpToolCall(tc: McpToolCall): McpToolExecutionResult {
        val t0 = System.currentTimeMillis()
        val args = runCatching {
            mcpJsonParser.parseToJsonElement(tc.argumentsJson.ifBlank { "{}" }) as? JsonObject
        }.getOrNull() ?: buildJsonObject {}

        fun argStr(key: String): String = (args[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        fun argLong(key: String, def: Long = 0L): Long = (args[key] as? JsonPrimitive)?.longOrNull ?: def

        return when (tc.name) {
            McpToolRegistry.TOOL_STORAGE_LIST -> {
                val filter = argStr("folder").lowercase()
                val allItems = virtualStorageRepository.items.value
                val filtered = when (filter) {
                    "my", "my_clips" -> allItems.filter { it.folder == VirtualFolder.MY }
                    "audio", "music", "sfx" -> allItems.filter { it.folder == VirtualFolder.AUDIO }
                    "reference", "ref" -> allItems.filter { it.folder == VirtualFolder.REFERENCE }
                    else -> allItems
                }
                val outObj = buildJsonObject {
                    put("ok", true)
                    put("total_count", filtered.size)
                    put("items", buildJsonArray {
                        filtered.forEach { item ->
                            add(buildJsonObject {
                                put("id", item.id)
                                put("folder", item.folder.dirName())
                                put("name", item.name)
                                put("storage_uri", item.storageUri())
                                if (item.originClipNumber > 0) {
                                    put("origin_number", item.originClipNumber)
                                    put("clip_tag", item.sequenceBadge())
                                }
                                if (item.timelineSlots.isNotEmpty()) {
                                    put("timeline_slots", buildJsonArray { item.timelineSlots.forEach { s -> add(kotlinx.serialization.json.JsonPrimitive(s)) } })
                                }
                                put("kind", item.kind.name.lowercase())
                                put("duration_ms", item.durationMs)
                                put("width", item.width)
                                put("height", item.height)
                            })
                        }
                    })
                }
                McpToolExecutionResult(
                    toolCallId = tc.id,
                    toolName = tc.name,
                    success = true,
                    outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                    summary = "Listed ${filtered.size} file(s) in Virtual Storage",
                    elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }

            McpToolRegistry.TOOL_STORAGE_PEEK_IMAGE -> {
                val uri = argStr("storage_uri")
                val timeMs = argLong("time_ms", 0L)
                val item = virtualStorageRepository.resolveUri(uri)
                if (item == null) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"File not found in Virtual Storage: $uri"}""",
                        summary = "Not found: $uri",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                } else {
                    val img = McpVisualBridge.peekStorageItemImage(appContext, item, timeMs)
                    if (img == null) {
                        McpToolExecutionResult(
                            toolCallId = tc.id,
                            toolName = tc.name,
                            success = false,
                            outputJson = """{"ok":false,"error":"Could not decode visual frame from ${item.storageUri()}"}""",
                            summary = "Decode failed: ${item.name}",
                            elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        )
                    } else {
                        val outObj = buildJsonObject {
                            put("ok", true)
                            put("storage_uri", item.storageUri())
                            put("caption", img.caption)
                        }
                        McpToolExecutionResult(
                            toolCallId = tc.id,
                            toolName = tc.name,
                            success = true,
                            outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                            summary = "Inspected frame from ${item.name}",
                            images = listOf(img),
                            elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        )
                    }
                }
            }

            McpToolRegistry.TOOL_REFERENCE_ANALYZE -> {
                val uri = argStr("storage_uri")
                val item = if (uri.isNotBlank()) {
                    virtualStorageRepository.resolveUri(uri)
                } else {
                    virtualStorageRepository.items.value.firstOrNull {
                        it.folder == VirtualFolder.REFERENCE && it.kind != VirtualMediaKind.AUDIO
                    }
                }
                if (item == null) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"No reference video/photo found in Reference Folder."}""",
                        summary = "Reference folder empty",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                } else {
                    val analysis = McpVisualBridge.analyzeReferenceVideo(appContext, item)
                    val outObj = buildJsonObject {
                        put("ok", true)
                        put("storage_uri", item.storageUri())
                        put("name", item.name)
                        put("duration_ms", analysis.durationMs)
                        put("width", analysis.width)
                        put("height", analysis.height)
                        put("aspect_ratio", analysis.aspectRatioLabel)
                        put("beats_ms", buildJsonArray { analysis.beatsMs.forEach { add(JsonPrimitive(it)) } })
                        put("strong_beats_ms", buildJsonArray { analysis.strongBeatsMs.forEach { add(JsonPrimitive(it)) } })
                        put("detected_cut_ms", buildJsonArray { analysis.detectedCutMs.forEach { add(JsonPrimitive(it)) } })
                    }
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = true,
                        outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                        summary = "Analyzed ${item.name} (${analysis.beatsMs.size} beats, ${analysis.detectedCutMs.size} cuts)",
                        images = listOfNotNull(analysis.contactSheet),
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                }
            }

            McpToolRegistry.TOOL_PROJECT_INSPECT -> {
                val scope = argStr("scope").ifBlank { "all" }
                val proj = _activeProject.value
                if (proj == null) {
                    val myCount = virtualStorageRepository.items.value.count { it.folder == VirtualFolder.MY }
                    val refCount = virtualStorageRepository.items.value.count { it.folder == VirtualFolder.REFERENCE }
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = true,
                        outputJson = """{"ok":true,"active_project":null,"my_folder_count":$myCount,"reference_folder_count":$refCount,"hint":"Call create_project_from_storage to load clips from My Folder."}""",
                        summary = "No active project open (My=$myCount, Ref=$refCount)",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                } else {
                    val scopeLower = scope.lowercase()
                    val wantsBeats = scopeLower == "all" || scopeLower == "audio" || scopeLower == "beats"
                    val hasAudioSrc = proj.editState.audioClips.any { !it.isMuted && it.volume > 0.02f } ||
                        proj.effectiveVideoClips().any { !it.isPhoto }
                    val effDurForBeats = maxOf(
                        proj.effectiveVideoClips().sumOf { it.visibleDurationMs() },
                        proj.editState.audioClips.maxOfOrNull { it.endMs() } ?: 0L,
                        proj.durationMs,
                        1000L
                    )
                    val freshBeats = if (wantsBeats && hasAudioSrc) {
                        AudioBeatDetector.detectBeatsMs(appContext, proj, effDurForBeats, threshold = 0.56f, minGapMs = 280L)
                    } else emptyList()
                    val freshStrongBeats = if (wantsBeats && hasAudioSrc) {
                        AudioBeatDetector.detectBeatsMs(appContext, proj, effDurForBeats, threshold = 0.74f, minGapMs = 680L)
                    } else emptyList()
                    val statusJson = AiProjectInspector.buildStatusJson(
                        project = proj,
                        currentTimeMs = _currentTimeMs.value,
                        scopes = setOf(scope),
                        detectedBeatsMs = freshBeats,
                        strongBeatsMs = freshStrongBeats,
                        virtualStorageItems = virtualStorageRepository.items.value
                    )
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = true,
                        outputJson = statusJson,
                        summary = "Inspected live project ($scope)",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                }
            }

            McpToolRegistry.TOOL_CREATE_PROJECT -> {
                val csv = argStr("storage_uris_csv")
                val titleArg = argStr("title")
                val requestedUris = csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val created = createProjectFromStorageUris(requestedUris, titleArg)
                if (created == null) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"No video or photo clips found in My Folder to create a project."}""",
                        summary = "My Folder has no video/photo clips",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                } else {
                    val outObj = buildJsonObject {
                        put("ok", true)
                        put("project_id", created.id)
                        put("title", created.title)
                        put("clip_count", created.effectiveVideoClips().size)
                        put("duration_ms", created.effectiveTotalDurationMs())
                    }
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = true,
                        outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                        summary = "Opened project '${created.title}' (${created.effectiveVideoClips().size} clips)",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                }
            }

            McpToolRegistry.TOOL_REPORT_PLAN -> {
                val complexity = argStr("complexity").ifBlank { "Custom" }
                val rawSteps = when (val sEl = args["steps_json"]) {
                    is kotlinx.serialization.json.JsonArray -> sEl.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    is JsonPrimitive -> {
                        val txt = sEl.contentOrNull.orEmpty().trim()
                        val parsedArr = runCatching { mcpJsonParser.parseToJsonElement(txt) as? kotlinx.serialization.json.JsonArray }.getOrNull()
                        if (parsedArr != null) {
                            parsedArr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        } else {
                            txt.lines().map { it.trim().trimStart('-', '*', '•', ' ').trim() }.filter { it.isNotEmpty() }
                        }
                    }
                    else -> emptyList()
                }.take(24)
                val activeStep = (args["active_step"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 1
                val completedSteps = (args["completed_steps"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
                val builtPlan = rawSteps.mapIndexed { idx, title ->
                    val stepNum = idx + 1
                    val status = when {
                        stepNum <= completedSteps -> McpPlanStepStatus.COMPLETED
                        activeStep > 0 && stepNum == activeStep -> McpPlanStepStatus.IN_PROGRESS
                        else -> McpPlanStepStatus.PENDING
                    }
                    McpPlannedStep(index = stepNum, title = title, status = status)
                }
                if (builtPlan.isNotEmpty()) {
                    _mcpAgentState.value = _mcpAgentState.value.copy(
                        planSteps = builtPlan,
                        planComplexity = complexity
                    )
                }
                val outObj = buildJsonObject {
                    put("ok", true)
                    put("complexity", complexity)
                    put("planned_step_count", builtPlan.size)
                }
                McpToolExecutionResult(
                    toolCallId = tc.id,
                    toolName = tc.name,
                    success = true,
                    outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                    summary = "Planned ${builtPlan.size} dynamic step(s) ($complexity)",
                    elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }

            McpToolRegistry.TOOL_APPLY_EDIT_PATCH -> {
                val rawPatch = when (val pEl = args["patch_json"]) {
                    is JsonPrimitive -> pEl.contentOrNull.orEmpty()
                    is JsonObject -> mcpJsonParser.encodeToString(JsonObject.serializer(), pEl)
                    else -> ""
                }
                val stepTitle = argStr("step_title")
                val (ok, summaryText) = applyMakeEffectsJsonForAgent(rawPatch)
                val curPlan = _mcpAgentState.value.planSteps
                if (curPlan.isNotEmpty()) {
                    val activeIdx = curPlan.indexOfFirst { it.status == McpPlanStepStatus.IN_PROGRESS }
                        .takeIf { it >= 0 }
                        ?: curPlan.indexOfFirst { it.status == McpPlanStepStatus.PENDING }
                    if (activeIdx >= 0) {
                        val updatedPlan = curPlan.mapIndexed { idx, ps ->
                            when {
                                idx == activeIdx -> ps.copy(status = if (ok) McpPlanStepStatus.COMPLETED else McpPlanStepStatus.FAILED)
                                ok && idx == activeIdx + 1 && ps.status == McpPlanStepStatus.PENDING -> ps.copy(status = McpPlanStepStatus.IN_PROGRESS)
                                else -> ps
                            }
                        }
                        _mcpAgentState.value = _mcpAgentState.value.copy(planSteps = updatedPlan)
                    }
                }
                val finalSummary = if (stepTitle.isNotBlank()) "$stepTitle — $summaryText" else summaryText
                val outObj = buildJsonObject {
                    put("ok", ok)
                    put("summary", finalSummary)
                }
                McpToolExecutionResult(
                    toolCallId = tc.id,
                    toolName = tc.name,
                    success = ok,
                    outputJson = mcpJsonParser.encodeToString(JsonObject.serializer(), outObj),
                    summary = finalSummary,
                    elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }

            McpToolRegistry.TOOL_CAPTURE_PREVIEW -> {
                val proj = _activeProject.value
                if (proj == null) {
                    McpToolExecutionResult(
                        toolCallId = tc.id,
                        toolName = tc.name,
                        success = false,
                        outputJson = """{"ok":false,"error":"No active project open to capture."}""",
                        summary = "No active project to preview",
                        elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    )
                } else {
                    val sheet = McpVisualBridge.captureLivePreviewSheet(appContext, proj)
                    if (sheet == null) {
                        McpToolExecutionResult(
                            toolCallId = tc.id,
                            toolName = tc.name,
                            success = false,
                            outputJson = """{"ok":false,"error":"Could not render live preview frames."}""",
                            summary = "Preview capture failed",
                            elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        )
                    } else {
                        McpToolExecutionResult(
                            toolCallId = tc.id,
                            toolName = tc.name,
                            success = true,
                            outputJson = """{"ok":true,"caption":"${sheet.caption}"}""",
                            summary = "Captured live 2x2 timeline preview",
                            images = listOf(sheet),
                            elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        )
                    }
                }
            }

            McpToolRegistry.TOOL_UNDO_LAST -> {
                val hadUndo = _undoStack.value.isNotEmpty()
                if (hadUndo) undo()
                McpToolExecutionResult(
                    toolCallId = tc.id,
                    toolName = tc.name,
                    success = hadUndo,
                    outputJson = if (hadUndo) """{"ok":true,"message":"Reverted last edit checkpoint."}""" else """{"ok":false,"error":"Undo stack is empty."}""",
                    summary = if (hadUndo) "Undid last edit step" else "Nothing to undo",
                    elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }

            else -> McpToolExecutionResult(
                toolCallId = tc.id,
                toolName = tc.name,
                success = false,
                outputJson = """{"ok":false,"error":"Unknown MCP tool: ${tc.name}"}""",
                summary = "Unknown tool: ${tc.name}",
                elapsedMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            )
        }
    }

    fun createProjectFromStorageUris(storageUris: List<String> = emptyList(), title: String = ""): StudioProject? {
        val allStorage = virtualStorageRepository.items.value
        val chosen = if (storageUris.isNotEmpty()) {
            storageUris.mapNotNull { VirtualStorageUriResolver.resolve(it, allStorage) }
                .filter { it.kind != VirtualMediaKind.AUDIO }
        } else {
            allStorage.filter { it.folder == VirtualFolder.MY && it.kind != VirtualMediaKind.AUDIO }
        }
        if (chosen.isEmpty()) return null

        val clips = chosen.map { item ->
            val isPhoto = item.kind == VirtualMediaKind.PHOTO
            val durMs = if (isPhoto) {
                if (item.durationMs in 100L..600_000L) item.durationMs else 3_000L
            } else {
                item.durationMs.coerceAtLeast(500L)
            }
            VideoClipItem(
                id = UUID.randomUUID().toString(),
                uriString = item.uriString,
                label = item.name,
                durationMs = durMs,
                width = if (item.width > 0) item.width else 1080,
                height = if (item.height > 0) item.height else 1920,
                isPhoto = isPhoto
            )
        }
        val totalDur = clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(1_000L)
        val projectTitle = title.ifBlank { chosen.first().name.substringBeforeLast('.').ifBlank { "AI MCP Edit" } }
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = projectTitle,
            mode = ProjectMode.VIDEO,
            mediaUri = chosen.first().uriString,
            durationMs = totalDur,
            editState = EditSnapshot(videoClips = clips)
        )
        _activeProject.value = project
        syncProjectMediaWithVirtualStorage(project, resetSessionFirst = true)
        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
        _selectedVideoClipId.value = clips.firstOrNull()?.id
        _isVideoClipSelected.value = true
        _selectedAudioClipId.value = null
        _currentTimeMs.value = 0L
        scheduleDebouncedDraftSave(project)
        scheduleAudioCacheRebuild(project)
        return project
    }

    private suspend fun applyMakeEffectsJsonForAgent(rawJson: String): Pair<Boolean, String> {
        val current = _activeProject.value ?: return false to "No active project open. Call create_project_from_storage first."
        val sanitized = MakeEffectsSanitizer.parseAndSanitize(rawJson)
        if (sanitized is SanitizeResult.Failure) {
            return false to "Invalid JSON patch: ${sanitized.reason}"
        }
        val spec = (sanitized as SanitizeResult.Success).spec
        val preOpDurMs = maxOf(
            current.effectiveVideoClips().sumOf { it.visibleDurationMs() },
            current.editState.audioClips.maxOfOrNull { it.endMs() } ?: 0L,
            current.durationMs,
            1000L
        )
        val totalDurMs = MakeEffectsSanitizer.projectEffectiveDurationMs(
            current = current.editState.copy(videoClips = current.effectiveVideoClips()),
            spec = spec,
            fallbackDurationMs = preOpDurMs
        )
        val needsBeats = spec.beatSync.enabled ||
            spec.visualEffects.any { it.syncToBeats } ||
            spec.overlayLayers.any { it.syncToBeats } ||
            spec.sfxLayers.any { it.syncToBeatIndex >= 0 } ||
            spec.kineticTexts.any { it.syncToBeatIndex >= 0 }
        val detectedBeats = if (needsBeats) {
            AudioBeatDetector.detectBeatsMs(appContext, current, totalDurMs, spec.beatSync.threshold, spec.beatSync.minGapMs)
        } else emptyList()

        val videoClipsNow = current.effectiveVideoClips()
        val collagePaths = mutableMapOf<String, String>()
        val cutoutPaths = mutableMapOf<String, String>()
        for (card in spec.collageLayers) {
            val clip = videoClipsNow.getOrNull(card.clipIndex) ?: videoClipsNow.firstOrNull() ?: continue
            SubjectCutoutEngine.extractFrameToCache(appContext, clip, card.frameMs, "${current.id}_${card.id}")
                ?.let { collagePaths[card.id] = it }
        }
        for (cut in spec.cutoutReveals) {
            val clip = videoClipsNow.getOrNull(cut.clipIndex) ?: videoClipsNow.firstOrNull() ?: continue
            val isCleanStatic = cut.revealStyle == "clean_person" || cut.revealStyle == "clean_background"
            val extracted = if (isCleanStatic) {
                val mode = if (cut.revealStyle == "clean_background") "background" else "person"
                SubjectCutoutEngine.extractCleanCutoutChunked(
                    context = appContext,
                    clip = clip,
                    startMs = 0L,
                    durationMs = cut.durationMs.coerceAtLeast(clip.visibleDurationMs()),
                    mode = mode,
                    cacheTag = "${current.id}_clean_${cut.id}_${System.currentTimeMillis()}",
                    maxDim = if (clip.isPhoto) 1800 else 640
                )
            } else {
                SubjectCutoutEngine.extractSubjectCutoutToCache(appContext, clip, cut.frameMs, "${current.id}_${cut.id}")
            }
            extracted?.let { cutoutPaths[cut.id] = it }
        }

        val oldSnap = current.editState
        val timelineMediaPaths = mutableMapOf<Int, String>()
        if (spec.timelineOps.any { it.op == "add_blank_clip" || it.op == "screenshot_at_ms" }) {
            withContext(Dispatchers.IO) {
                spec.timelineOps.forEachIndexed { opIdx, op ->
                    when (op.op) {
                        "add_blank_clip" -> {
                            val f = com.neurasamu.build.neura_dub.media.BlankColorClipGenerator.generateBlankColorPng(appContext, op.chromaColorHex)
                            if (f.exists()) timelineMediaPaths[opIdx] = f.absolutePath
                        }
                        "screenshot_at_ms" -> {
                            com.neurasamu.build.neura_dub.media.BlankColorClipGenerator.captureFrameFromTimeline(appContext, oldSnap.videoClips, op.atMs)
                                ?.let { timelineMediaPaths[opIdx] = it.filePath }
                        }
                    }
                }
            }
        }

        val summary = MakeEffectsCompiler.compile(
            current = oldSnap,
            spec = spec,
            rawJson = rawJson,
            detectedBeatsMs = detectedBeats,
            totalDurationMs = totalDurMs,
            collageImagePaths = collagePaths,
            cutoutImagePaths = cutoutPaths,
            timelineMediaPaths = timelineMediaPaths,
            storageItems = virtualStorageRepository.items.value
        )

        var nextSnap = summary.updatedSnapshot
        val reframeOp = spec.timelineOps.lastOrNull { it.op == "auto_reframe" }
        if (reframeOp != null && nextSnap.videoClips.isNotEmpty()) {
            val ratio = reframeOp.reframeAspectRatio.ifBlank { "9:16" }
            MotionTrackingEngine.computeAutoReframeForTimeline(appContext, nextSnap.videoClips, ratio, reframeOp.reframeSmooth)
                ?.let { nextSnap = MotionTrackingEngine.applyAutoReframeToEditSnapshot(nextSnap, it) }
        }
        if (spec.timelineOps.any { it.op == "set_clip_stabilize" } && nextSnap.videoClips.isNotEmpty()) {
            val stabClips = nextSnap.videoClips.toMutableList()
            for (i in stabClips.indices) {
                val c = stabClips[i]
                if (!c.isPhoto && c.stabilizeLevel != "off" && !VideoStabilizerEngine.isCurrentVersionTrack(c.stabilizeTrackPath)) {
                    val trackPath = VideoStabilizerEngine.analyzeClipTrajectory(appContext, c) {}
                    if (trackPath != null) stabClips[i] = c.copy(stabilizeTrackPath = trackPath)
                }
            }
            nextSnap = nextSnap.copy(videoClips = stabClips)
        }

        nextSnap = applyPendingStaticCutouts(current.id, nextSnap, summary.pendingPipCutouts, summary.pendingClipCutouts)

        _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
        _redoStack.value = emptyList()

        val videoDurAfter = nextSnap.videoClips.sumOf { it.visibleDurationMs() }
        val audioDurAfter = nextSnap.audioClips.maxOfOrNull { it.endMs() } ?: 0L
        val newDur = maxOf(videoDurAfter, audioDurAfter, if (videoDurAfter > 0L) 100L else current.durationMs)
        val updatedProject = current.copy(
            durationMs = newDur,
            editState = nextSnap,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updatedProject
        masterAudioEngine.remapVideoClipOffsets(updatedProject)
        scheduleDebouncedDraftSave(updatedProject)
        scheduleAudioCacheRebuild(updatedProject, debounceMs = 0L)

        val warnNote = if (summary.warnings.isNotEmpty()) " (Warnings: ${summary.warnings.take(2).joinToString("; ")})" else ""
        return true to "Applied ${spec.name.ifBlank { "Edit Patch" }} · ${nextSnap.videoClips.size} clips · ${newDur}ms$warnNote"
    }

    fun importToVirtualStorageFromMedia(folder: VirtualFolder, mediaItems: List<DeviceMediaItem>) {
        if (mediaItems.isEmpty()) return
        viewModelScope.launch {
            val added = virtualStorageRepository.importDeviceMedia(folder, mediaItems)
            if (added.isNotEmpty()) {
                showBanner("Added ${added.size} file(s) to ${folder.displayTitle()}")
            } else {
                showBanner("Selected file(s) already in ${folder.displayTitle()}")
            }
        }
    }

    fun importToVirtualStorageFromUris(folder: VirtualFolder, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = virtualStorageRepository.importDocumentUris(folder, uris)
            if (added.isNotEmpty()) {
                showBanner("Imported ${added.size} file(s) into ${folder.displayTitle()}")
            } else {
                showBanner("File(s) already in ${folder.displayTitle()}")
            }
        }
    }

    fun removeVirtualStorageItem(itemId: String) {
        viewModelScope.launch {
            virtualStorageRepository.removeItem(itemId)
        }
    }

    fun renameVirtualStorageItem(itemId: String, newName: String) {
        viewModelScope.launch {
            val updated = virtualStorageRepository.renameItem(itemId, newName)
            if (updated != null) showBanner("Renamed to ${updated.name}")
        }
    }

    fun clearVirtualStorageFolder(folder: VirtualFolder, kindFilter: VirtualMediaKind? = null) {
        viewModelScope.launch {
            virtualStorageRepository.clearFolder(folder, kindFilter)
            val label = when {
                folder == VirtualFolder.MY && kindFilter == VirtualMediaKind.VIDEO -> "Videos"
                folder == VirtualFolder.MY && kindFilter == VirtualMediaKind.PHOTO -> "Photos"
                else -> folder.displayTitle()
            }
            showBanner("Cleared $label")
        }
    }

    private fun clearSessionVirtualStorageAsync() {
        viewModelScope.launch {
            virtualStorageRepository.clearAutoSyncedSessionItems()
        }
    }

    private fun syncProjectMediaWithVirtualStorage(project: StudioProject, resetSessionFirst: Boolean = false) {
        val clips = project.effectiveVideoClips()
        val pips = project.editState.pipClips
        val audios = project.editState.audioClips
        viewModelScope.launch {
            if (resetSessionFirst) {
                virtualStorageRepository.clearAutoSyncedSessionItems()
            }
            if (clips.isNotEmpty()) {
                val assigned = virtualStorageRepository.syncProjectTimelineToMyClips(clips)
                if (assigned.isNotEmpty()) {
                    val live = _activeProject.value
                    if (live != null && live.id == project.id) {
                        var changed = false
                        val tagged = live.editState.videoClips.map { c ->
                            val num = assigned[c.id]
                            if (num != null && num > 0 && c.originSlotNumber != num) {
                                changed = true
                                c.copy(originSlotNumber = num)
                            } else c
                        }
                        if (changed) {
                            _activeProject.value = live.copy(editState = live.editState.copy(videoClips = tagged))
                        }
                    }
                }
            }
            if (pips.isNotEmpty()) {
                virtualStorageRepository.syncProjectPipsToMyClips(pips)
            }
            for (ac in audios) {
                if (ac.sourcePathOrUri.isNotBlank() && !ac.id.startsWith("ai_sfx_")) {
                    virtualStorageRepository.registerAudioToVirtualStorage(
                        uriString = ac.sourcePathOrUri,
                        title = ac.title,
                        durationMs = ac.durationMs,
                        isAutoSynced = true
                    )
                }
            }
        }
    }

    private var activeExportJob: Job? = null
    private var debouncedDraftSaveJob: Job? = null
    private var debouncedCacheRebuildJob: Job? = null
    private var proxyBuildJob: Job? = null
    private var audioOnlyClockJob: Job? = null
    private var countdownJob: Job? = null
    private var lastGestureUndoMs: Long = 0L
    private var audioEditSession: AudioEditSheetSession? = null

    val drafts: StateFlow<List<StudioProject>> = draftRepository.drafts
    val musicLibrary: StateFlow<List<MusicLibraryItem>> = musicLibraryRepository.libraryItems

    private val _savedEffectsPresets = MutableStateFlow<List<SavedEffectsPreset>>(emptyList())
    val savedEffectsPresets: StateFlow<List<SavedEffectsPreset>> = _savedEffectsPresets.asStateFlow()

    private val _effectsApplyState = MutableStateFlow(MakeEffectsUiState())
    val effectsApplyState: StateFlow<MakeEffectsUiState> = _effectsApplyState.asStateFlow()
    private var preMakeEffectsSnapshot: EditSnapshot? = null
    private var preBakeSnapshot: EditSnapshot? = null
    private val _canRevertBake = MutableStateFlow(false)
    val canRevertBake: StateFlow<Boolean> = _canRevertBake.asStateFlow()
    private var makeEffectsJob: Job? = null
    private var reverseClipJob: Job? = null
    private var stabilizeClipJob: Job? = null
    private var motionTrackJob: Job? = null
    private var mcpAgentJob: Job? = null
    private var cutoutJob: Job? = null
    private var slowMoBakeJob: Job? = null
    private var subjectMaskJob: Job? = null
    private val _mcpAgentState = MutableStateFlow(McpAgentUiState())
    val mcpAgentState: StateFlow<McpAgentUiState> = _mcpAgentState.asStateFlow()
    private val _isMcpWorkspaceOpen = MutableStateFlow(false)
    val isMcpWorkspaceOpen: StateFlow<Boolean> = _isMcpWorkspaceOpen.asStateFlow()
    private var mcpOpenedFromEditor: Boolean = false
    private val mcpConversationHistory = mutableListOf<AgentConversationTurn>()
    private val mcpJsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _activeProject = MutableStateFlow<StudioProject?>(null)
    val activeProject: StateFlow<StudioProject?> = _activeProject.asStateFlow()

    private val _dockLevel = MutableStateFlow(DockLevel.ROOT)

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                com.neurasamu.build.neura_dub.data.PersistentAssetsVault.autoRestoreIfEmpty(appContext)
            }
            _savedEffectsPresets.value = effectsPresetRepository.loadPresets()
        }
    }

    fun restoreAssetsFromVaultUri(uri: Uri) {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                com.neurasamu.build.neura_dub.data.PersistentAssetsVault.restoreFromUri(appContext, uri)
            }
            if (summary != null) {
                _savedEffectsPresets.value = effectsPresetRepository.loadPresets()
                showBanner(
                    if (summary.total > 0) {
                        "Restored ${summary.effectsCount} templates, ${summary.stylesCount} styles, ${summary.animsCount} anims"
                    } else {
                        "Vault synced — all saved presets already present"
                    }
                )
            } else {
                showBanner("Invalid vault file (pick Download/NeuraDub_Vault/neuradub_vault_v1.json)")
            }
        }
    }
    val dockLevel: StateFlow<DockLevel> = _dockLevel.asStateFlow()

    private val _activeVideoTool = MutableStateFlow<VideoTool?>(null)
    val activeVideoTool: StateFlow<VideoTool?> = _activeVideoTool.asStateFlow()

    private val _activeAudioTool = MutableStateFlow<AudioTool?>(null)
    val activeAudioTool: StateFlow<AudioTool?> = _activeAudioTool.asStateFlow()

    private val _showAddMusicSheet = MutableStateFlow(false)
    val showAddMusicSheet: StateFlow<Boolean> = _showAddMusicSheet.asStateFlow()

    private val _editingAudioClipId = MutableStateFlow<String?>(null)
    val editingAudioClipId: StateFlow<String?> = _editingAudioClipId.asStateFlow()

    private val _isSoloEditPlaying = MutableStateFlow(false)
    val isSoloEditPlaying: StateFlow<Boolean> = _isSoloEditPlaying.asStateFlow()

    private val _soloEditTimeMs = MutableStateFlow(0L)
    val soloEditTimeMs: StateFlow<Long> = _soloEditTimeMs.asStateFlow()

    private val _applyFxToAllRecordings = MutableStateFlow(false)
    val applyFxToAllRecordings: StateFlow<Boolean> = _applyFxToAllRecordings.asStateFlow()

    private val _micBoostDb = MutableStateFlow(12.0f)
    val micBoostDb: StateFlow<Float> = _micBoostDb.asStateFlow()

    @Volatile
    private var pendingProxySwap: Pair<String, String>? = null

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

    private val _isDspCacheRendering = MutableStateFlow(false)
    val isDspCacheRendering: StateFlow<Boolean> = _isDspCacheRendering.asStateFlow()

    private val _perfTelemetry = MutableStateFlow(PerfTelemetryState())
    val perfTelemetry: StateFlow<PerfTelemetryState> = _perfTelemetry.asStateFlow()

    private val _isMicWarmed = MutableStateFlow(false)
    val isMicWarmed: StateFlow<Boolean> = _isMicWarmed.asStateFlow()

    private val _recordTimerEnabled = MutableStateFlow(prefs.getBoolean(KEY_RECORD_TIMER, false))
    val recordTimerEnabled: StateFlow<Boolean> = _recordTimerEnabled.asStateFlow()

    private val _muteOthersWhileRecording = MutableStateFlow(prefs.getBoolean(KEY_MUTE_OTHERS, true))
    val muteOthersWhileRecording: StateFlow<Boolean> = _muteOthersWhileRecording.asStateFlow()

    private val _globalSyncOffsetMs = MutableStateFlow(prefs.getInt(KEY_SYNC_OFFSET_MS, 0))
    val globalSyncOffsetMs: StateFlow<Int> = _globalSyncOffsetMs.asStateFlow()

    private val _liveRecording = MutableStateFlow(LiveRecordingState())
    val liveRecording: StateFlow<LiveRecordingState> = _liveRecording.asStateFlow()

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

    override fun onCleared() {
        super.onCleared()
        audioRecorder.releaseWarmUp()
        masterAudioEngine.release()
    }

    fun togglePerfOverlay() {
        val cur = _perfTelemetry.value
        _perfTelemetry.value = cur.copy(overlayVisible = !cur.overlayVisible)
    }

    fun onPerfTelemetryTick(
        ttffMs: Long?,
        readyMs: Long?,
        droppedDelta: Int,
        seekCount: Int,
        rafMs: Float,
        driftMs: Long
    ) {
        val cur = _perfTelemetry.value
        // CRITICAL PERF GUARD: Never emit 60fps/150ms telemetry updates to SaMuDubAppRoot unless Dev Overlay is visible!
        if (!cur.overlayVisible && ttffMs == null && readyMs == null) return
        _perfTelemetry.value = cur.copy(
            timeToFirstFrameMs = ttffMs ?: cur.timeToFirstFrameMs,
            canPlayThroughMs = readyMs ?: cur.canPlayThroughMs,
            droppedFrames = cur.droppedFrames + droppedDelta,
            seekCount = seekCount,
            rafAverageMs = rafMs,
            avDriftMs = driftMs
        )
    }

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
        val firstIsPhoto = (mode == ProjectMode.VIDEO) && isPhotoSource(uri, label)
        val photoDefaultDurMs = 3_000L
        val firstClip = VideoClipItem(
            id = UUID.randomUUID().toString(),
            uriString = uri?.toString(),
            label = label,
            durationMs = if (firstIsPhoto) photoDefaultDurMs else initialDur,
            width = videoWidth.coerceAtLeast(1),
            height = videoHeight.coerceAtLeast(1),
            isPhoto = firstIsPhoto
        )
        val initialAudioClips = if (mode == ProjectMode.AUDIO_ONLY && uri != null) {
            listOf(
                AudioClipItem(
                    id = UUID.randomUUID().toString(),
                    kind = ClipKind.MUSIC,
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
            durationMs = if (firstIsPhoto) firstClip.durationMs else initialDur,
            updatedAt = System.currentTimeMillis(),
            isDraft = true,
            editState = EditSnapshot(
                videoClips = listOf(firstClip),
                aspectRatio = if (mode == ProjectMode.AUDIO_ONLY) "AUDIO" else "Fit",
                canvasPresetId = "fit",
                canvasZoom = 1.0f,
                canvasPanX = 0f,
                canvasPanY = 0f,
                audioClips = initialAudioClips,
                micLatencyOffsetMs = _globalSyncOffsetMs.value
            )
        )
        openProjectInternal(
            project = project,
            saveImmediately = true,
            openRecordBoothImmediately = openRecordBoothImmediately
        )

        if (mode == ProjectMode.VIDEO && uri != null && !firstIsPhoto) {
            prepareProxyAndAudioCacheForClip(firstClip.id, uri)
        } else if (firstIsPhoto) {
            _perfTelemetry.value = _perfTelemetry.value.copy(isProxyReady = true, proxyProgress = 1f)
            _isPlayerReady.value = true
            scheduleAudioCacheRebuild(project, debounceMs = 0L)
        } else {
            project.editState.audioClips.forEach { ensureWaveformPeaksCachedForClip(it) }
        scheduleAudioCacheRebuild(project, debounceMs = 0L)
        }
    }

    fun openExistingDraft(project: StudioProject) {
        openProjectInternal(project, saveImmediately = false, openRecordBoothImmediately = false)
        val firstClip = project.effectiveVideoClips().firstOrNull()
        val uriStr = firstClip?.uriString
        if (project.mode == ProjectMode.VIDEO && firstClip != null && !firstClip.isPhoto && !uriStr.isNullOrBlank()) {
            prepareProxyAndAudioCacheForClip(firstClip.id, Uri.parse(uriStr))
        } else {
            scheduleAudioCacheRebuild(project, debounceMs = 0L)
        }
    }

    private fun prepareProxyAndAudioCacheForClip(clipId: String, uri: Uri) {
        proxyBuildJob?.cancel()
        pendingProxySwap = null
        // TASK 1: Never block editor on import — open & play original immediately
        _perfTelemetry.value = _perfTelemetry.value.copy(
            isProxyReady = true,
            proxyProgress = 0f,
            usingProxy = false,
            droppedFrames = 0,
            droppedFramePercent = 0f,
            proxyStatusNote = "Probing 2s playback..."
        )

        proxyBuildJob = viewModelScope.launch {
            try {
                val meta = PreviewProxyTranscoder.inspectVideoMetadata(appContext, uri)
                VideoPlaybackController.setActiveClipFps(meta.fps)
                _perfTelemetry.value = _perfTelemetry.value.copy(sourceMeta = meta)
                onClipMetadataResolved(clipId, meta.durationMs, meta.width, meta.height)

                val probe = PreviewProxyTranscoder.runTwoSecondDropFrameProbe(appContext, uri, meta)
                _perfTelemetry.value = _perfTelemetry.value.copy(
                    droppedFramePercent = probe.droppedPercent,
                    proxyStatusNote = probe.reason
                )

                var resolvedProxyPath: String? = null
                if (!probe.needsProxy) {
                    _perfTelemetry.value = _perfTelemetry.value.copy(
                        isProxyReady = true,
                        proxyProgress = 1f,
                        usingProxy = false,
                        proxyStatusNote = probe.reason
                    )
                } else if (!probe.hasHardwareAvcEncoder) {
                    _perfTelemetry.value = _perfTelemetry.value.copy(
                        isProxyReady = true,
                        proxyProgress = 1f,
                        usingProxy = false,
                        needsNativeExoPlayerNote = probe.droppedPercent > 3.0f,
                        proxyStatusNote = "No HW H.264 encoder available — playing original"
                    )
                    showBanner("Hardware H.264 encoder unavailable; playing original")
                } else {
                    val proxyFile = PreviewProxyTranscoder.getOrBuildPreviewProxy(
                        context = appContext,
                        sourceUri = uri,
                        meta = meta,
                        onProgress = { pct ->
                            _perfTelemetry.value = _perfTelemetry.value.copy(
                                proxyProgress = pct.coerceIn(0.01f, 0.99f),
                                proxyStatusNote = "Optimizing ${(pct * 100).toInt()}%"
                            )
                        }
                    )
                    if (proxyFile != null && proxyFile.exists()) {
                        resolvedProxyPath = proxyFile.absolutePath
                    }
                }

                val extractedWav = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    StudioDspEngine.getOrExtractVideoAudioWav(
                        context = appContext,
                        clipId = clipId,
                        uriString = uri.toString(),
                        durationMs = meta.durationMs.coerceAtLeast(1000L)
                    )
                }
                if (extractedWav != null) {
                    WaveformEnergyCache.getOrBuildEnergy10ms(
                        context = appContext,
                        sourcePathOrUri = extractedWav.absolutePath,
                        isUri = false,
                        durationMs = meta.durationMs.coerceAtLeast(1000L)
                    )
                    WaveformPeakCache.getOrExtractPeaks(
                        context = appContext,
                        sourcePathOrUri = extractedWav.absolutePath,
                        isUri = false,
                        durationMs = meta.durationMs.coerceAtLeast(1000L)
                    )
                }

                val cur = _activeProject.value
                if (cur != null) {
                    val updatedClips = cur.effectiveVideoClips().map { c ->
                        if (c.id == clipId) {
                            c.copy(
                                extractedAudioWavPath = extractedWav?.absolutePath ?: c.extractedAudioWavPath,
                                width = if (meta.width > 0 && meta.height > 0) meta.width else c.width,
                                height = if (meta.width > 0 && meta.height > 0) meta.height else c.height,
                                durationMs = if (meta.durationMs > 0L) meta.durationMs else c.durationMs
                            )
                        } else {
                            c
                        }
                    }
                    val updatedProject = cur.copy(
                        durationMs = updatedClips.sumOf { it.visibleDurationMs() },
                        editState = cur.editState.copy(videoClips = updatedClips)
                    )
                    _activeProject.value = updatedProject
                    scheduleAudioCacheRebuild(updatedProject, debounceMs = 0L)
                }

                if (resolvedProxyPath != null) {
                    if (!_isPlaying.value && !_isRecordingDub.value) {
                        applyProxySwapPreservingPlayhead(clipId, resolvedProxyPath)
                    } else {
                        pendingProxySwap = Pair(clipId, resolvedProxyPath)
                        _perfTelemetry.value = _perfTelemetry.value.copy(
                            proxyProgress = 1f,
                            proxyStatusNote = "540p HW proxy ready (swaps on pause)"
                        )
                    }
                } else {
                    _perfTelemetry.value = _perfTelemetry.value.copy(
                        isProxyReady = true,
                        proxyProgress = 1f
                    )
                }
            } catch (_: CancellationException) {
            } catch (_: Exception) {
                _perfTelemetry.value = _perfTelemetry.value.copy(
                    isProxyReady = true,
                    proxyProgress = 1f,
                    usingProxy = false,
                    proxyStatusNote = "Original active"
                )
                _activeProject.value?.let { scheduleAudioCacheRebuild(it, debounceMs = 0L) }
            }
        }
    }

    private fun applyProxySwapPreservingPlayhead(clipId: String, proxyPath: String) {
        val current = _activeProject.value ?: return
        val savedPlayheadMs = _currentTimeMs.value
        val updatedClips = current.effectiveVideoClips().map { c ->
            if (c.id == clipId) c.copy(proxyFilePath = proxyPath) else c
        }
        val updated = current.copy(editState = current.editState.copy(videoClips = updatedClips))
        _activeProject.value = updated
        _currentTimeMs.value = savedPlayheadMs
        _seekTrigger.value += 1
        val verifiedGop = PreviewProxyTranscoder.measureMaxGopMsFromFile(java.io.File(proxyPath))
        VideoPlaybackController.setActiveClipFps(PreviewProxyTranscoder.PROXY_CFR_FPS.toFloat())
        _perfTelemetry.value = _perfTelemetry.value.copy(
            isProxyReady = true,
            proxyProgress = 1f,
            usingProxy = true,
            proxyGopMs = verifiedGop,
            proxyStatusNote = "Short-GOP Proxy (GOP ${verifiedGop}ms)"
        )
    }

    private fun scheduleAudioCacheRebuild(project: StudioProject, debounceMs: Long = DSP_CACHE_DEBOUNCE_MS) {
        debouncedCacheRebuildJob?.cancel()
        debouncedCacheRebuildJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            _isDspCacheRendering.value = true
            try {
                masterAudioEngine.rebuildCache(project)
                if (_isPlaying.value && !_isRecordingDub.value) {
                    masterAudioEngine.startFrom(_currentTimeMs.value, viewModelScope) {
                        onMediaPlaybackCompleted()
                    }
                }
            } finally {
                _isDspCacheRendering.value = false
            }
        }
    }

    private fun openProjectInternal(
        project: StudioProject,
        saveImmediately: Boolean,
        openRecordBoothImmediately: Boolean
    ) {
        activeExportJob?.cancel()
        debouncedDraftSaveJob?.cancel()
        debouncedCacheRebuildJob?.cancel()
        proxyBuildJob?.cancel()
        audioOnlyClockJob?.cancel()
        countdownJob?.cancel()
        cutoutJob?.cancel()
        slowMoBakeJob?.cancel()
        subjectMaskJob?.cancel()
        masterAudioEngine.pause()

        _countdownSeconds.value = 0
        _liveRecording.value = LiveRecordingState()
        _showAddMusicSheet.value = false
        _activeProject.value = project
        syncProjectMediaWithVirtualStorage(project)
        _selectedVideoClipId.value = project.effectiveVideoClips().firstOrNull()?.id
        _isVideoClipSelected.value = false
        _selectedAudioClipId.value = null
        _activeClipIndex.value = 0
        _currentTimeMs.value = 0L
        _sessionRecordedRangeMs.value = null
        com.neurasamu.build.neura_dub.ui.components.TimelineDebugStore.latestScrollTimeMs = 0L
        com.neurasamu.build.neura_dub.ui.components.TimelineDebugStore.latestLabelTimeMs = 0L
        com.neurasamu.build.neura_dub.ui.components.TimelineDebugStore.latestRulerTickTimeMs = 0L
        _isPlayerReady.value = project.mediaUri.isNullOrBlank() || project.mode == ProjectMode.AUDIO_ONLY
        _perfTelemetry.value = PerfTelemetryState(
            overlayVisible = _perfTelemetry.value.overlayVisible,
            isProxyReady = true
        )
        _isFullscreenPreview.value = false

        if (openRecordBoothImmediately) {
            _dockLevel.value = DockLevel.TOOL_DETAIL
            _activeVideoTool.value = null
            _activeAudioTool.value = AudioTool.RECORD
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

    // --- ADD MUSIC BOTTOM SHEET & LIBRARY ---
    fun openAddMusicSheet() {
        pausePlayback()
        _showAddMusicSheet.value = true
    }

    fun closeAddMusicSheet() {
        _showAddMusicSheet.value = false
    }

    fun importMusicUriToLibrary(uri: Uri) {
        viewModelScope.launch {
            val added = musicLibraryRepository.importAudioUriToLibrary(uri)
            if (added != null) {
                val audUri = if (added.localFilePath.startsWith("content://") || added.localFilePath.startsWith("file://")) {
                    added.localFilePath
                } else {
                    Uri.fromFile(File(added.localFilePath)).toString()
                }
                virtualStorageRepository.registerAudioToVirtualStorage(audUri, added.title, added.durationMs)
                showBanner("Added to Library: ${added.title}")
            } else {
                showBanner("Could not import selected audio file")
            }
        }
    }

    /*
     * Finds the first free audio lane (0, 1, 2, ...) where no existing clip overlaps [startMs, endMs].
     */
    private fun findFirstFreeAudioLane(
        existingClips: List<AudioClipItem>,
        startMs: Long,
        durationMs: Long
    ): Int {
        val endMs = startMs + durationMs.coerceAtLeast(100L)
        for (lane in 0 until AudioTimelineConstants.MAX_AUDIO_TRACKS) {
            val overlaps = existingClips.any { c ->
                if (c.laneIndex != lane) return@any false
                val cStart = c.startMs
                val cEnd = c.startMs + c.effectiveDurationMs()
                startMs < cEnd && endMs > cStart
            }
            if (!overlaps) return lane
        }
        return AudioTimelineConstants.MAX_AUDIO_TRACKS - 1
    }

    /**
     * Adds a MusicLibraryItem ONLY when user taps "Use":
     * - Places at playhead on first free audio lane (no overlap).
     * - Default volume 100%.
     * - Auto-trims out-point if it extends beyond video end (non-destructive so curtain can reveal later).
     */
    fun reorderVideoClips(fromIndex: Int, toIndex: Int) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val reordered = AudioTimelineEngine.reorderVideoClips(clips, fromIndex, toIndex)
        if (reordered == clips) return
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)
        var targetStartMs = 0L
        for (i in 0 until toIndex.coerceIn(0, reordered.lastIndex)) {
            targetStartMs += reordered[i].visibleDurationMs()
        }
        val updated = current.copy(
            editState = current.editState.copy(videoClips = reordered),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        masterAudioEngine.remapVideoClipOffsets(updated)
        scheduleAudioCacheRebuild(updated, debounceMs = 0L)
        syncProjectMediaWithVirtualStorage(updated)
        _activeClipIndex.value = toIndex.coerceIn(0, reordered.lastIndex)
        userScrubToTimeMs(targetStartMs)
        scheduleDebouncedDraftSave(updated)
    }

    fun commitReorderedVideoClips(reordered: List<VideoClipItem>, focusClipId: String? = null) {
        val current = _activeProject.value ?: return
        val existing = current.effectiveVideoClips()
        if (reordered.size != existing.size || reordered == existing) return
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)
        _redoStack.value = emptyList()
        val targetIdx = if (focusClipId != null) {
            reordered.indexOfFirst { it.id == focusClipId }.takeIf { it >= 0 } ?: 0
        } else {
            _activeClipIndex.value.coerceIn(0, reordered.lastIndex)
        }
        var targetStartMs = 0L
        for (i in 0 until targetIdx) {
            targetStartMs += reordered[i].visibleDurationMs()
        }
        val updated = current.copy(
            editState = current.editState.copy(videoClips = reordered),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        masterAudioEngine.remapVideoClipOffsets(updated)
        scheduleAudioCacheRebuild(updated, debounceMs = 0L)
        syncProjectMediaWithVirtualStorage(updated)
        _activeClipIndex.value = targetIdx
        userScrubToTimeMs(targetStartMs)
        scheduleDebouncedDraftSave(updated)
        showBanner("Clip sequence saved")
    }

    fun useMusicLibraryItem(item: MusicLibraryItem) {
        val current = _activeProject.value ?: return
        _showAddMusicSheet.value = false

        val videoEndMs = current.effectiveTotalDurationMs()
        val playheadMs = _currentTimeMs.value.coerceIn(0L, videoEndMs)
        val rawDurMs = item.durationMs.coerceAtLeast(500L)

        // Phase 2 Fix: Preserve full audio length when attaching to short/new timelines (no silent 2000ms clamp)
        val trimEndRatio = 1.0f
        val effectiveDurMs = (rawDurMs * trimEndRatio).toLong().coerceAtLeast(100L)
        val usedLanes = current.editState.audioClips.map { it.laneIndex }.distinct()
        val freeLane = findFirstFreeAudioLane(current.editState.audioClips, playheadMs, effectiveDurMs)
        if (usedLanes.size >= AudioTimelineConstants.MAX_AUDIO_TRACKS && freeLane !in usedLanes) {
            showBanner("Max 5 audio tracks")
            return
        }

        val fileUriString = if (item.localFilePath.startsWith("content://") || item.localFilePath.startsWith("file://")) {
            item.localFilePath
        } else {
            Uri.fromFile(File(item.localFilePath)).toString()
        }
        val newMusicClip = AudioClipItem(
            id = UUID.randomUUID().toString(),
            kind = ClipKind.MUSIC,
            title = item.title,
            sourcePathOrUri = fileUriString,
            isUri = true,
            startMs = playheadMs,
            durationMs = rawDurMs,
            trimStartRatio = 0f,
            trimEndRatio = trimEndRatio,
            laneIndex = freeLane,
            volume = 1.0f,
            enhanceEngineEnabled = false,
            waveformPeaks = MediaMetadataHelper.generateDefaultWaveformPeaks(freeLane + 3)
        )
        updateEdit { it.copy(audioClips = it.audioClips + newMusicClip) }
        _selectedAudioClipId.value = newMusicClip.id
        _isVideoClipSelected.value = false
        ensureWaveformPeaksCachedForClip(newMusicClip)
        showBanner("Added '${item.title}' on Track ${freeLane + 1}")
    }

    // --- RECORD BOOTH (48kHz RAW PCM, WARM STREAM, TIMER 3s, SYNC OFFSET, MUTE OTHERS) ---
    fun warmUpMic() {
        viewModelScope.launch {
            _isMicWarmed.value = false
            val ready = audioRecorder.warmUp()
            _isMicWarmed.value = ready
            if (!ready) {
                showBanner("Microphone unavailable on this device")
            }
        }
    }

    fun releaseMicWarmUp() {
        if (!_isRecordingDub.value) {
            audioRecorder.releaseWarmUp()
            _isMicWarmed.value = false
        }
    }

    fun toggleRecordTimer() {
        val next = !_recordTimerEnabled.value
        _recordTimerEnabled.value = next
        prefs.edit().putBoolean(KEY_RECORD_TIMER, next).apply()
    }

    fun setMuteOthersWhileRecording(enabled: Boolean) {
        _muteOthersWhileRecording.value = enabled
        prefs.edit().putBoolean(KEY_MUTE_OTHERS, enabled).apply()
        if (_isRecordingDub.value) {
            masterAudioEngine.setMasterDuckForRecording(enabled)
        }
    }

    fun setGlobalSyncOffsetMs(offsetMs: Int) {
        val clamped = offsetMs.coerceIn(
            RecordBoothConstants.SYNC_OFFSET_MIN_MS,
            RecordBoothConstants.SYNC_OFFSET_MAX_MS
        )
        _globalSyncOffsetMs.value = clamped
        prefs.edit().putInt(KEY_SYNC_OFFSET_MS, clamped).apply()
        updateEdit(rebuildAudio = false) { it.copy(micLatencyOffsetMs = clamped) }
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _countdownSeconds.value = 0
    }

    private var recordingStartPlayheadMs: Long = 0L
    private var stagedToolSnapshot: EditSnapshot? = null
    private var lastRecordedClipIdInSession: String? = null
    private val _sessionRecordedRangeMs = MutableStateFlow<Pair<Long, Long>?>(null)
    val sessionRecordedRangeMs: StateFlow<Pair<Long, Long>?> = _sessionRecordedRangeMs.asStateFlow()

    fun startDubRecordingWithTimer() {
        if (_isRecordingDub.value || _countdownSeconds.value > 0) return
        pausePlayback()
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (sec in RecordBoothConstants.TIMER_COUNTDOWN_SECONDS downTo 1) {
                _countdownSeconds.value = sec
                delay(750L)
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

        recordingStartPlayheadMs = _currentTimeMs.value
        val freeLane = findFirstFreeAudioLane(current.editState.audioClips, recordingStartPlayheadMs, 1000L)

        // Temporarily mute original + all audio tracks via masterDuck (without altering clip volumes)
        if (_muteOthersWhileRecording.value) {
            masterAudioEngine.setMasterDuckForRecording(true)
        }

        val started = audioRecorder.startRecording(
            projectId = current.id,
            scope = viewModelScope,
            onLivePeak50ms = { peak, elapsedMs ->
                _liveMicAmplitude.value = peak
                val curLive = _liveRecording.value
                val nextPeaks = curLive.livePeaks + peak
                _liveRecording.value = curLive.copy(
                    isActive = true,
                    durationMs = elapsedMs,
                    livePeaks = nextPeaks
                )
            },
            onError = { msg ->
                masterAudioEngine.setMasterDuckForRecording(false)
                _isRecordingDub.value = false
                _liveRecording.value = LiveRecordingState()
                _liveMicAmplitude.value = 0f
                showBanner(msg)
            }
        )

        if (started) {
            _isRecordingDub.value = true
            _liveRecording.value = LiveRecordingState(
                isActive = true,
                startTimeMs = recordingStartPlayheadMs,
                durationMs = 50L,
                laneIndex = freeLane,
                livePeaks = listOf(0.2f)
            )
            // Start video picture & master clock simultaneously for lip-sync
            if (!_isPlaying.value) {
                masterAudioEngine.syncPositionMs(recordingStartPlayheadMs)
                masterAudioEngine.startFrom(recordingStartPlayheadMs, viewModelScope) {
                    stopDubRecording()
                }
                _isPlaying.value = true
            }
        } else {
            masterAudioEngine.setMasterDuckForRecording(false)
        }
    }

    fun resetDubRecording() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        masterAudioEngine.setMasterDuckForRecording(false)
        audioRecorder.cancelRecording()
        _isRecordingDub.value = false
        pausePlayback()
        _liveMicAmplitude.value = 0f
        _liveRecording.value = LiveRecordingState()

        val staleId = lastRecordedClipIdInSession
        lastRecordedClipIdInSession = null
        _sessionRecordedRangeMs.value = null
        if (staleId != null) {
            updateEdit { snap ->
                snap.copy(audioClips = snap.audioClips.filterNot { it.id == staleId })
            }
            if (_selectedAudioClipId.value == staleId) {
                _selectedAudioClipId.value = null
            }
        }
        userScrubToTimeMs(recordingStartPlayheadMs)
        warmUpMic()
    }

    fun cancelDubRecordingAndClose() {
        if (_isRecordingDub.value) {
            audioRecorder.cancelRecording()
            _isRecordingDub.value = false
            pausePlayback()
        }
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        masterAudioEngine.setMasterDuckForRecording(false)
        _liveMicAmplitude.value = 0f
        _liveRecording.value = LiveRecordingState()
        lastRecordedClipIdInSession = null
        _sessionRecordedRangeMs.value = null
        cancelToolEditSession()
    }

    fun stopDubRecording() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        masterAudioEngine.setMasterDuckForRecording(false)

        if (!_isRecordingDub.value) {
            val curLiveRec = _liveRecording.value
        if (curLiveRec.isActive && curLiveRec.durationMs > 0L) {
            _sessionRecordedRangeMs.value = curLiveRec.startTimeMs to (curLiveRec.startTimeMs + curLiveRec.durationMs)
        }
        _liveRecording.value = LiveRecordingState()
            _liveMicAmplitude.value = 0f
            return
        }
        _isRecordingDub.value = false
        pausePlayback()
        _liveMicAmplitude.value = 0f
        _liveRecording.value = LiveRecordingState()

        viewModelScope.launch {
            val result = try {
                audioRecorder.stopRecording()
            } finally {
                _liveRecording.value = LiveRecordingState()
                _liveMicAmplitude.value = 0f
            }
            val current = _activeProject.value ?: return@launch

            // Re-warm mic immediately if user is still inside Record panel
            if (_dockLevel.value == DockLevel.TOOL_DETAIL && _activeAudioTool.value == AudioTool.RECORD) {
                warmUpMic()
            }

            if (result != null) {
                if (result.hadBufferUnderrun) {
                    showBanner("Audio buffer underrun detected during recording")
                }

                WaveformEnergyCache.getOrBuildEnergy10ms(
                    context = appContext,
                    sourcePathOrUri = result.wavPath,
                    isUri = false,
                    durationMs = result.durationMs
                )
                val (_, peaks) = MediaMetadataHelper.extractWavPeaks(result.wavPath)
                val recNumber = current.editState.audioClips.count { it.kind == ClipKind.RECORD } + 1

                // SYNC FORMULA: clip.start = recordStartTime - estimatedLatency - userSyncOffset
                val syncedStartMs = (recordingStartPlayheadMs - result.estimatedLatencyMs - _globalSyncOffsetMs.value)
                    .coerceAtLeast(0L)

                val usedRecLanes = current.editState.audioClips.map { it.laneIndex }.distinct()
                val rawFreeLane = findFirstFreeAudioLane(
                    existingClips = current.editState.audioClips,
                    startMs = syncedStartMs,
                    durationMs = result.durationMs
                )
                if (usedRecLanes.size >= AudioTimelineConstants.MAX_AUDIO_TRACKS && rawFreeLane !in usedRecLanes) {
                    showBanner("Max 5 audio tracks")
                    return@launch
                }
                val freeLane = rawFreeLane.coerceIn(0, AudioTimelineConstants.MAX_AUDIO_TRACKS - 1)

                val firstTake = DubTakeOption(
                    takeId = UUID.randomUUID().toString(),
                    label = "Rec $recNumber",
                    wavPath = result.wavPath,
                    durationMs = result.durationMs,
                    waveformPeaks = peaks
                )
                val boostDb = 0f // Keep recorded clip 100% raw & distortion-free
                val rawPcm48 = StudioDspEngine.readWavFileTo48kStereoFloat(
                    wavFile = java.io.File(result.wavPath),
                    trimStartRatio = 0f,
                    trimEndRatio = 1f
                )
                if (rawPcm48 != null && rawPcm48.isNotEmpty()) {
                    var peakAbs = 0f
                    var sumSq = 0.0
                    for (s in rawPcm48) {
                        val a = kotlin.math.abs(s)
                        if (a > peakAbs) peakAbs = a
                        sumSq += s.toDouble() * s.toDouble()
                    }
                    val rmsVal = kotlin.math.sqrt(sumSq / rawPcm48.size).toFloat()
                    val rawPeakDb = (20.0 * kotlin.math.log10(peakAbs.toDouble() + 1e-9)).toFloat()
                    val rawRmsDb = (20.0 * kotlin.math.log10(rmsVal.toDouble() + 1e-9)).toFloat()
                    android.util.Log.i(
                        "NeuraDubRec",
                        String.format(
                            java.util.Locale.US,
                            "Rec %d RAW: peak=%.1f dBFS, rms=%.1f dBFS | BOOST (+%.1f dB): peak=%.1f dBFS, rms=%.1f dBFS",
                            recNumber, rawPeakDb, rawRmsDb, boostDb, rawPeakDb + boostDb, rawRmsDb + boostDb
                        )
                    )
                }

                // TASK 5: Raw recording — NO enhance/denoise/EQ/compressor applied automatically
                val newRecClip = AudioClipItem(
                    id = UUID.randomUUID().toString(),
                    kind = ClipKind.RECORD,
                    title = "Rec $recNumber",
                    sourcePathOrUri = result.wavPath,
                    isUri = false,
                    startMs = syncedStartMs,
                    durationMs = result.durationMs,
                    laneIndex = freeLane,
                    volume = 1.0f,
                    inputGainDb = boostDb,
                    enhanceEngineEnabled = false,
                    voicePreset = "Normal",
                    noiseGate = 0f,
                    deReverb = 0f,
                    eqBass = 0f,
                    eqPresence = 0f,
                    compressorDrive = 0f,
                    pitchSemitones = 0f,
                    waveformPeaks = peaks,
                    takes = listOf(firstTake),
                    activeTakeIndex = 0
                )

                updateEdit {
                    it.copy(
                        dubTakeCount = it.dubTakeCount + 1,
                        latestDubWavPath = result.wavPath,
                        audioClips = it.audioClips + newRecClip
                    )
                }
                lastRecordedClipIdInSession = newRecClip.id
                _sessionRecordedRangeMs.value = syncedStartMs to (syncedStartMs + result.durationMs)
                _selectedAudioClipId.value = newRecClip.id
                userScrubToTimeMs((syncedStartMs + result.durationMs).coerceAtMost(current.effectiveTotalDurationMs()))
                // Clean InShot review state without toast clutter
            } else {
                showBanner("Recording too short — speak longer")
            }
        }
    }

    fun onMicPermissionDenied() {
        showBanner("Microphone permission required — tap Settings to enable")
    }

    // --- COPY (UP TRACK) & DUPLICATE (RIGHT ON SAME TRACK) ---
    fun copySelectedAudioClip() {
        val current = _activeProject.value ?: return
        val res = AudioTimelineEngine.copyAudioClipUp(
            audioClips = current.editState.audioClips,
            selectedClipId = _selectedAudioClipId.value
        )
        if (!res.changed) {
            res.message?.let { showBanner(it) }
            return
        }
        updateEdit { it.copy(audioClips = res.clips) }
        _selectedAudioClipId.value = res.selectedClipId
        _isVideoClipSelected.value = false
        res.message?.let { showBanner(it) }
    }

    fun duplicateSelectedAudioClip() {
        val current = _activeProject.value ?: return
        val res = AudioTimelineEngine.duplicateAudioClipRight(
            audioClips = current.editState.audioClips,
            selectedClipId = _selectedAudioClipId.value
        )
        if (!res.changed) {
            res.message?.let { showBanner(it) }
            return
        }
        updateEdit { it.copy(audioClips = res.clips) }
        _selectedAudioClipId.value = res.selectedClipId
        _isVideoClipSelected.value = false
        res.message?.let { showBanner(it) }
    }

    fun ensureWaveformPeaksCachedForClip(clip: AudioClipItem) {
        viewModelScope.launch {
            WaveformEnergyCache.getOrBuildEnergy10ms(
                context = appContext,
                sourcePathOrUri = clip.sourcePathOrUri,
                isUri = clip.isUri,
                durationMs = clip.durationMs
            )
            val cached = WaveformPeakCache.getCached(clip.sourcePathOrUri)
            if (cached != null) {
                applyCachedPeaksToSource(clip.sourcePathOrUri, cached)
            }
        }
    }

    private fun applyCachedPeaksToSource(sourceKey: String, peaks: List<Float>) {
        val cur = _activeProject.value ?: return
        if (cur.editState.audioClips.none { it.sourcePathOrUri == sourceKey }) return
        val updated = cur.editState.audioClips.map { c ->
            if (c.sourcePathOrUri == sourceKey) c.copy(waveformPeaks = peaks) else c
        }
        _activeProject.value = cur.copy(editState = cur.editState.copy(audioClips = updated))
    }

    // --- PLAYBACK, SCRUBBING, TRIM, SPLIT, DELETE ---
    fun onPlayerReadyChanged(ready: Boolean) {
        _isPlayerReady.value = ready
    }

    fun userScrubToTimeMs(targetMs: Long) {
        val current = _activeProject.value ?: return
        val totalDur = current.effectiveTotalDurationMs()
        val safeMs = targetMs.coerceIn(0L, totalDur)
        _currentTimeMs.value = safeMs
        masterAudioEngine.syncPositionMs(safeMs)

        if (_isPlaying.value && !_isRecordingDub.value) {
            pausePlayback()
            masterAudioEngine.syncPositionMs(safeMs)
        }

        val clips = current.effectiveVideoClips()
        val (clipIdx, targetClip, localMs) = resolveGlobalTimeMsToClip(clips, safeMs)
        if (_activeClipIndex.value != clipIdx) {
            _activeClipIndex.value = clipIdx
        }
        if (!targetClip.isPhoto) {
            // Strictly coalesced SEEK_CLOSEST_SYNC while dragging; never flood or bypass queue via _seekTrigger!
            playbackController.seekLocalMsCoalesced(localMs, forceImmediate = false)
        }
    }

    fun pausePlayback() {
        val wasPlaying = _isPlaying.value
        // Lock playing=false FIRST so no stray Choreographer frame can advance playhead after Pause!
        if (wasPlaying) {
            _isPlaying.value = false
        }
        audioOnlyClockJob?.cancel()
        audioOnlyClockJob = null
        val current = _activeProject.value
        val totalDur = current?.effectiveTotalDurationMs() ?: Long.MAX_VALUE
        // Phase 1 Fix: Capture the exact audible DAC timestamp at the instant AudioTrack stops
        val dacStoppedMs = if (wasPlaying && masterAudioEngine.isPlaying()) {
            masterAudioEngine.pauseAndReturnExactMs()
        } else {
            masterAudioEngine.pause()
            _currentTimeMs.value
        }
        val exactStoppedMs = dacStoppedMs.coerceIn(0L, totalDur)
        masterAudioEngine.syncPositionMs(exactStoppedMs)
        _currentTimeMs.value = exactStoppedMs
        if (current != null) {
            val clips = current.effectiveVideoClips()
            if (clips.isNotEmpty()) {
                val (clipIdx, targetClip, localMs) = resolveGlobalTimeMsToClip(clips, exactStoppedMs)
                if (_activeClipIndex.value != clipIdx) {
                    _activeClipIndex.value = clipIdx
                }
                if (!targetClip.isPhoto) {
                    playbackController.pauseImmediateAndSeekExact(localMs)
                }
            }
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
        scheduleAudioCacheRebuild(updatedProject)
    }

    fun splitVideoClipAtPlayhead(explicitScrollTimeMs: Long? = null) {
        val current = _activeProject.value ?: return
        val playheadMs = explicitScrollTimeMs ?: _currentTimeMs.value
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
                    val minRatioGuard = (MIN_SPLIT_EDGE_MS.toDouble() / c.durationMs.coerceAtLeast(1000L).toDouble()).toFloat()
                    val srcOffsetMs = offsetInVis.toDouble() * c.speed.coerceIn(0.1f, 4.0f).toDouble()
                    val splitRatio = (c.trimStartRatio.toDouble() + (srcOffsetMs / c.durationMs.coerceAtLeast(1000L).toDouble()))
                        .toFloat()
                        .coerceIn(c.trimStartRatio + minRatioGuard, c.trimEndRatio - minRatioGuard)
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

        // Keep independent audio/voiceover tracks untouched when splitting a video clip
        updateEdit {
            it.copy(
                videoClips = newClips
            )
        }
        if (newlySelectedId != null) {
            _selectedVideoClipId.value = newlySelectedId
            _isVideoClipSelected.value = true
            val exactSplitMs = newClips.takeWhile { it.id != newlySelectedId }.sumOf { it.visibleDurationMs() }
            _currentTimeMs.value = exactSplitMs
            masterAudioEngine.syncPositionMs(exactSplitMs)
        }
        showBanner("Split clip at playhead")
    }

    fun deleteSelectedVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.size <= 1) {
            showBanner("Cannot delete the only remaining video clip")
            return
        }
        val selectedId = _selectedVideoClipId.value
        val fallbackId = resolveGlobalTimeMsToClip(
            clips,
            _currentTimeMs.value.coerceAtLeast(0L)
        ).second.id
        val resolvedIdx = clips.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.id == fallbackId }.takeIf { it >= 0 }
            ?: return
        val targetId = clips[resolvedIdx].id

        if (_isPlaying.value) {
            masterAudioEngine.pause()
            _isPlaying.value = false
        }

        var deletedStartGlobalMs = 0L
        for (i in 0 until resolvedIdx) {
            deletedStartGlobalMs += clips[i].visibleDurationMs()
        }
        val deletedDurMs = clips[resolvedIdx].visibleDurationMs()

        val remainingClips = clips.filterNot { it.id == targetId }
        val newTotalDur = remainingClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)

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

        updateEdit(rebuildAudio = false) {
            it.copy(
                videoClips = remainingClips,
                audioClips = updatedAudio
            )
        }
        val updatedProject = _activeProject.value?.copy(durationMs = newTotalDur)
        _activeProject.value = updatedProject
        if (updatedProject != null) {
            scheduleAudioCacheRebuild(updatedProject, debounceMs = 0L)
        }
        _selectedVideoClipId.value = remainingClips.getOrNull(resolvedIdx.coerceAtMost(remainingClips.lastIndex))?.id
        _isVideoClipSelected.value = false
        _activeClipIndex.value = resolvedIdx.coerceIn(0, remainingClips.lastIndex)
        if (_currentTimeMs.value > newTotalDur) {
            _currentTimeMs.value = newTotalDur
        }
        masterAudioEngine.syncPositionMs(_currentTimeMs.value)
        val (newIdx, _, newLocalMs) = resolveGlobalTimeMsToClip(remainingClips, _currentTimeMs.value)
        _activeClipIndex.value = newIdx
        playbackController.seekLocalMsCoalesced(newLocalMs, forceImmediate = true)
        _seekTrigger.value += 1
        showBanner("Clip deleted")
    }

    /**
     * Copy: inserts an exact clone IMMEDIATELY AFTER the selected clip (between clip N and clip N+1).
     */
    fun copySelectedVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.isEmpty()) return
        if (clips.size >= 40) {
            showBanner("Maximum 40 video clips reached")
            return
        }
        val selectedId = _selectedVideoClipId.value
        val fallbackId = resolveGlobalTimeMsToClip(clips, _currentTimeMs.value.coerceAtLeast(0L)).second.id
        val resolvedIdx = clips.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.id == fallbackId }.takeIf { it >= 0 }
            ?: 0
        val src = clips[resolvedIdx]
        val clone = src.copy(id = UUID.randomUUID().toString())
        val updatedClips = clips.toMutableList().apply {
            add(resolvedIdx + 1, clone)
        }
        val newTotalDur = updatedClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        updateEdit(rebuildAudio = false) { it.copy(videoClips = updatedClips) }
        val updatedProj = _activeProject.value?.copy(durationMs = newTotalDur)
        _activeProject.value = updatedProj
        if (updatedProj != null) scheduleAudioCacheRebuild(updatedProj, debounceMs = 0L)
        _selectedVideoClipId.value = clone.id
        _isVideoClipSelected.value = true
        _activeClipIndex.value = resolvedIdx + 1
        showBanner("Copied clip right after #${resolvedIdx + 1}")
    }

    /**
     * Duplicate: appends an exact clone AT THE VERY END of all clips in the timeline.
     */
    fun duplicateSelectedVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.isEmpty()) return
        if (clips.size >= 40) {
            showBanner("Maximum 40 video clips reached")
            return
        }
        val selectedId = _selectedVideoClipId.value
        val fallbackId = resolveGlobalTimeMsToClip(clips, _currentTimeMs.value.coerceAtLeast(0L)).second.id
        val resolvedIdx = clips.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.id == fallbackId }.takeIf { it >= 0 }
            ?: 0
        val src = clips[resolvedIdx]
        val clone = src.copy(id = UUID.randomUUID().toString())
        val updatedClips = clips + clone
        val newTotalDur = updatedClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        updateEdit(rebuildAudio = false) { it.copy(videoClips = updatedClips) }
        val updatedProj = _activeProject.value?.copy(durationMs = newTotalDur)
        _activeProject.value = updatedProj
        if (updatedProj != null) scheduleAudioCacheRebuild(updatedProj, debounceMs = 0L)
        _selectedVideoClipId.value = clone.id
        _isVideoClipSelected.value = true
        _activeClipIndex.value = updatedClips.lastIndex
        showBanner("Duplicated clip at end (#${updatedClips.size})")
    }

    fun toggleMuteActiveVideoClip() {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id ?: return
        val target = clips.find { it.id == targetId } ?: return
        if (target.isAudioExtracted) {
            showBanner("Audio extracted — original video audio is locked at 0%")
            return
        }
        val nextMute = !target.isMuted
        updateSelectedVideoClip {
            it.copy(
                isMuted = nextMute,
                volume = if (!nextMute && it.volume <= 0.01f) 1.0f else it.volume
            )
        }
        showBanner(if (nextMute) "Original Video Audio Muted" else "Original Video Audio Unmuted")
    }

    fun setVideoClipVolume(clipId: String, volume: Float) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val target = clips.find { it.id == clipId } ?: return
        if (target.isAudioExtracted) return
        val clamped = volume.coerceIn(0f, 4f)
        val muted = clamped <= 0.005f
        masterAudioEngine.setLiveClipGain(clipId, clamped, muted)
        val updated = clips.map { c ->
            if (c.id == clipId) c.copy(volume = clamped, isMuted = muted) else c
        }
        updateEdit(rebuildAudio = false) { it.copy(videoClips = updated) }
    }

    fun extractAudioFromVideoClip(videoClipId: String) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val target = clips.find { it.id == videoClipId } ?: return
        if (target.isAudioExtracted) {
            showBanner("Audio already extracted")
            return
        }

        val cachedWavPath = target.extractedAudioWavPath?.takeIf { File(it).exists() }
        if (cachedWavPath != null) {
            commitExtractAudioWithPath(current, clips, target.id, cachedWavPath, isUri = false)
            return
        }

        // Fallback: extract WAV on IO thread if import pre-extraction is still running
        val uriStr = target.uriString
        if (uriStr.isNullOrBlank()) {
            showBanner("No audio track found in video clip")
            return
        }
        viewModelScope.launch {
            val wavFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                StudioDspEngine.getOrExtractVideoAudioWav(
                    context = appContext,
                    clipId = target.id,
                    uriString = uriStr,
                    durationMs = target.durationMs
                )
            }
            val latest = _activeProject.value ?: return@launch
            val latestClips = latest.effectiveVideoClips()
            if (wavFile != null) {
                commitExtractAudioWithPath(latest, latestClips, target.id, wavFile.absolutePath, isUri = false)
            } else {
                commitExtractAudioWithPath(latest, latestClips, target.id, uriStr, isUri = true)
            }
        }
    }

    private fun commitExtractAudioWithPath(
        current: StudioProject,
        effectiveVideos: List<VideoClipItem>,
        videoClipId: String,
        audioSourcePath: String,
        isUri: Boolean
    ) {
        val baseSnapshot = current.editState.copy(videoClips = effectiveVideos)
        val cachedPeaks = WaveformPeakCache.getCached(audioSourcePath)
            ?: MediaMetadataHelper.generateDefaultWaveformPeaks(7)
        val result = AudioTimelineEngine.extractAudioFromVideoClip(
            snapshot = baseSnapshot,
            videoClipId = videoClipId,
            extractedAudioPath = audioSourcePath,
            isUri = isUri,
            waveformPeaks = cachedPeaks
        )
        val extracted = result.extractedClip
        if (extracted == null) {
            showBanner("Cannot extract audio (max ${AudioTimelineConstants.MAX_AUDIO_TRACKS} tracks reached)")
            return
        }
        updateEdit { result.snapshot }
        _selectedAudioClipId.value = extracted.id
        _isVideoClipSelected.value = false
        ensureWaveformPeaksCachedForClip(extracted)
        showBanner("Extracted audio to Track ${extracted.laneIndex + 1}")
    }

    fun setAllVideoClipsVolume(volume: Float, mute: Boolean) {
        val current = _activeProject.value ?: return
        val updatedClips = current.effectiveVideoClips().map { c ->
            if (c.isAudioExtracted) c.copy(volume = 0f, isMuted = true)
            else c.copy(volume = volume.coerceIn(0f, 2f), isMuted = mute)
        }
        updateEdit { it.copy(videoClips = updatedClips) }
    }

    private fun resolveClipIdAtPlayhead(clips: List<VideoClipItem>, timeMs: Long): String? {
        if (clips.isEmpty()) return null
        var cursorMs = 0L
        for (c in clips) {
            val endMs = cursorMs + c.visibleDurationMs().coerceAtLeast(1L)
            if (timeMs < endMs) return c.id
            cursorMs = endMs
        }
        return clips.lastOrNull()?.id
    }

    private fun resolveCanvasTargetClipId(current: StudioProject): String? {
        val clips = current.effectiveVideoClips()
        // Always target the clip currently visible under the playhead so editing Clip N never leaks to Clip 0
        return resolveClipIdAtPlayhead(clips, _currentTimeMs.value)
            ?: clips.getOrNull(_activeClipIndex.value)?.id
            ?: _selectedVideoClipId.value
            ?: clips.firstOrNull()?.id
    }

    fun selectCanvasPreset(presetId: String, aspectRatioLabel: String) {
        val current = _activeProject.value ?: return
        val targetId = resolveCanvasTargetClipId(current)
        updateEdit(rebuildAudio = false) { old ->
            val clips = current.effectiveVideoClips().map { c ->
                if (c.id == targetId) {
                    c.copy(canvasFitMode = "fit", canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f)
                } else c
            }
            old.copy(
                videoClips = clips,
                canvasPresetId = presetId,
                aspectRatio = if (presetId == "fit") "Fit" else aspectRatioLabel,
                canvasFitMode = "fit"
            )
        }
    }

    fun updateCanvasTransform(zoom: Float, panX: Float, panY: Float) {
        val current = _activeProject.value ?: return
        val clampedZoom = zoom.coerceIn(0.5f, 3.0f)
        val clampedPanX = panX.coerceIn(-1.5f, 1.5f)
        val clampedPanY = panY.coerceIn(-1.5f, 1.5f)
        val old = current.editState
        val targetId = resolveCanvasTargetClipId(current)
        val clips = current.effectiveVideoClips()
        val target = clips.find { it.id == targetId }
        if (target != null && target.canvasZoom == clampedZoom && target.canvasPanX == clampedPanX && target.canvasPanY == clampedPanY) return

        val now = System.currentTimeMillis()
        if (now - lastGestureUndoMs > 750L) {
            _undoStack.value = (_undoStack.value + old).takeLast(40)
            _redoStack.value = emptyList()
            lastGestureUndoMs = now
        }

        val updatedClips = clips.map { c ->
            if (c.id == targetId) {
                c.copy(canvasZoom = clampedZoom, canvasPanX = clampedPanX, canvasPanY = clampedPanY)
            } else c
        }
        val updated = current.copy(
            editState = old.copy(videoClips = updatedClips),
            updatedAt = now
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
    }

    fun setCanvasZoom(zoom: Float) {
        val current = _activeProject.value ?: return
        val targetId = resolveCanvasTargetClipId(current)
        val target = current.effectiveVideoClips().find { it.id == targetId }
        updateCanvasTransform(zoom, target?.canvasPanX ?: 0f, target?.canvasPanY ?: 0f)
    }

    fun resetCanvasFraming() {
        val current = _activeProject.value ?: return
        val targetId = resolveCanvasTargetClipId(current)
        updateEdit(rebuildAudio = false) { old ->
            val updatedClips = current.effectiveVideoClips().map { c ->
                if (c.id == targetId) {
                    c.copy(canvasZoom = 1.0f, canvasPanX = 0f, canvasPanY = 0f, canvasFitMode = "fit")
                } else c
            }
            old.copy(videoClips = updatedClips)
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
        val appendedIsPhoto = isPhotoSource(uri, name)
        val newClip = VideoClipItem(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            label = name,
            durationMs = if (appendedIsPhoto) 2_000L else durMs,
            width = widthOverride,
            height = heightOverride,
            isPhoto = appendedIsPhoto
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
        prepareProxyAndAudioCacheForClip(newClip.id, uri)
        showBanner("Joined clip: $name")
    }

    fun selectAudioClip(clipId: String?) {
        val currentId = _selectedAudioClipId.value
        if (clipId == null || currentId == clipId) {
            _selectedAudioClipId.value = null
            if (_dockLevel.value == DockLevel.TOOL_DETAIL &&
                _activeAudioTool.value?.requiresClip == true
            ) {
                _activeAudioTool.value = null
                _dockLevel.value = DockLevel.AUDIO_TOOLS
            }
        } else {
            _selectedAudioClipId.value = clipId
            _isVideoClipSelected.value = false
        }
    }

    fun liveTrimAudioClipLeft(
        clipId: String,
        requestedTimelineDeltaMs: Long,
        pxPerSec: Float
    ): Boolean {
        val current = _activeProject.value ?: return false
        val clips = current.editState.audioClips
        val target = clips.find { it.id == clipId } ?: return false
        val res = AudioTimelineEngine.trimAudioClipLeft(
            clip = target,
            requestedTimelineDeltaMs = requestedTimelineDeltaMs,
            allClips = clips,
            playheadMs = _currentTimeMs.value,
            videoEndMs = current.effectiveTotalDurationMs(),
            pxPerSec = pxPerSec
        )
        val updatedClips = clips.map { if (it.id == clipId) res.clip else it }
        val updated = current.copy(
            editState = current.editState.copy(audioClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
        scheduleAudioCacheRebuild(updated)
        return res.snapped
    }

    fun liveTrimAudioClipRight(
        clipId: String,
        requestedTimelineDeltaMs: Long,
        pxPerSec: Float
    ): Boolean {
        val current = _activeProject.value ?: return false
        val clips = current.editState.audioClips
        val target = clips.find { it.id == clipId } ?: return false
        val res = AudioTimelineEngine.trimAudioClipRight(
            clip = target,
            requestedTimelineDeltaMs = requestedTimelineDeltaMs,
            allClips = clips,
            playheadMs = _currentTimeMs.value,
            videoEndMs = current.effectiveTotalDurationMs(),
            pxPerSec = pxPerSec
        )
        val updatedClips = clips.map { if (it.id == clipId) res.clip else it }
        val updated = current.copy(
            editState = current.editState.copy(audioClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
        scheduleAudioCacheRebuild(updated)
        return res.snapped
    }

    fun moveAudioClipToTimeAndLane(
        clipId: String,
        requestedStartMs: Long,
        requestedLaneIndex: Int,
        pxPerSec: Float
    ): Boolean {
        val current = _activeProject.value ?: return false
        val clips = current.editState.audioClips
        val target = clips.find { it.id == clipId } ?: return false
        val res = AudioTimelineEngine.moveAudioClip(
            clip = target,
            requestedStartMs = requestedStartMs,
            requestedLaneIndex = requestedLaneIndex,
            allClips = clips,
            playheadMs = _currentTimeMs.value,
            videoEndMs = current.effectiveTotalDurationMs(),
            pxPerSec = pxPerSec
        )
        if (!res.accepted) return false
        val updatedClips = clips.map { if (it.id == clipId) res.clip else it }
        val updated = current.copy(
            editState = current.editState.copy(audioClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
        scheduleAudioCacheRebuild(updated)
        return res.snapped
    }

    fun canSplitAudioAtPlayhead(): Boolean {
        val current = _activeProject.value ?: return false
        return AudioTimelineEngine.resolveSplittableClip(
            audioClips = current.editState.audioClips,
            selectedClipId = _selectedAudioClipId.value,
            playheadMs = _currentTimeMs.value
        ) != null
    }

    fun splitSelectedAudioClipAtPlayhead(explicitScrollTimeMs: Long? = null) {
        val current = _activeProject.value ?: return
        val freshTimeMs = explicitScrollTimeMs ?: _currentTimeMs.value
        val res = AudioTimelineEngine.splitAudioClip(
            audioClips = current.editState.audioClips,
            selectedClipId = _selectedAudioClipId.value,
            playheadMs = freshTimeMs
        )
        if (res == null) {
            showBanner("Move playhead at least 0.1s inside an audio clip to split")
            return
        }
        updateEdit { it.copy(audioClips = res.clips) }
        _selectedAudioClipId.value = res.secondHalf.id
        showBanner("Split audio clip at playhead")
    }

    fun deleteSelectedAudioClip() {
        val current = _activeProject.value ?: return
        val res = AudioTimelineEngine.deleteAudioClip(
            audioClips = current.editState.audioClips,
            selectedClipId = _selectedAudioClipId.value
        )
        if (!res.changed) return
        updateEdit {
            it.copy(
                audioClips = res.clips,
                latestDubWavPath = res.clips.lastOrNull { c -> !c.isUri }?.sourcePathOrUri
            )
        }
        _selectedAudioClipId.value = null
        if (_dockLevel.value == DockLevel.TOOL_DETAIL) {
            _activeAudioTool.value = null
            _dockLevel.value = DockLevel.AUDIO_TOOLS
        }
        res.message?.let { showBanner(it) }
    }

    // --- AUDIO EDIT SHEET (LIVE TRIM / FADE / VOLUME / SOLO PLAY / CONFIRM / DISCARD) ---
    fun openAudioEditSheet(clipId: String? = _selectedAudioClipId.value) {
        val current = _activeProject.value ?: return
        val targetId = clipId ?: return
        val clip = current.editState.audioClips.find { it.id == targetId } ?: return
        pausePlayback()
        masterAudioEngine.stopSolo()
        audioEditSession = AudioEditSheetSession(clipId = targetId, initialSnapshot = current.editState)
        _selectedAudioClipId.value = targetId
        _editingAudioClipId.value = targetId
        _isSoloEditPlaying.value = false
        _soloEditTimeMs.value = 0L
        ensureWaveformPeaksCachedForClip(clip)
    }

    fun updateEditingAudioClipLive(transform: (AudioClipItem) -> AudioClipItem) {
        val current = _activeProject.value ?: return
        val editId = _editingAudioClipId.value ?: return
        var updatedClip: AudioClipItem? = null
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == editId) {
                val next = transform(ac).let { c ->
                    val maxFade = AudioTimelineEngine.maxFadeSecForClip(c)
                    c.copy(
                        fadeInSec = c.fadeInSec.coerceIn(0f, maxFade),
                        fadeOutSec = c.fadeOutSec.coerceIn(0f, maxFade)
                    )
                }
                updatedClip = next
                next
            } else ac
        }
        val nextProject = current.copy(
            editState = current.editState.copy(audioClips = updatedClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = nextProject
        updatedClip?.let {
            masterAudioEngine.updateSoloLiveClip(it)
            if (_soloEditTimeMs.value > it.effectiveDurationMs()) {
                _soloEditTimeMs.value = it.effectiveDurationMs()
            }
        }
    }

    fun toggleSoloEditPlayback() {
        val current = _activeProject.value ?: return
        val editId = _editingAudioClipId.value ?: return
        val clip = current.editState.audioClips.find { it.id == editId } ?: return
        if (_isSoloEditPlaying.value) {
            masterAudioEngine.stopSolo()
            _isSoloEditPlaying.value = false
            return
        }
        val startMs = if (_soloEditTimeMs.value >= clip.effectiveDurationMs() - 60L) 0L else _soloEditTimeMs.value
        _soloEditTimeMs.value = startMs
        _isSoloEditPlaying.value = true
        masterAudioEngine.startSoloClip(
            initialClip = clip,
            globalSnapshot = current.editState,
            startLocalMs = startMs,
            scope = viewModelScope,
            onTimeUpdate = { localMs -> _soloEditTimeMs.value = localMs },
            onCompleted = { _isSoloEditPlaying.value = false }
        )
    }

    fun seekSoloEditTimeMs(localMs: Long) {
        val current = _activeProject.value ?: return
        val editId = _editingAudioClipId.value ?: return
        val clip = current.editState.audioClips.find { it.id == editId } ?: return
        val clamped = localMs.coerceIn(0L, clip.effectiveDurationMs())
        _soloEditTimeMs.value = clamped
        if (_isSoloEditPlaying.value) {
            masterAudioEngine.startSoloClip(
                initialClip = clip,
                globalSnapshot = current.editState,
                startLocalMs = clamped,
                scope = viewModelScope,
                onTimeUpdate = { t -> _soloEditTimeMs.value = t },
                onCompleted = { _isSoloEditPlaying.value = false }
            )
        }
    }

    fun confirmAudioEditSheet() {
        val current = _activeProject.value ?: return
        val session = audioEditSession
        masterAudioEngine.stopSolo()
        _isSoloEditPlaying.value = false
        if (session != null) {
            val undoSnap = session.buildCommitUndoSnapshot(current.editState)
            if (undoSnap != null) {
                _undoStack.value = (_undoStack.value + undoSnap).takeLast(40)
                _redoStack.value = emptyList()
            }
        }
        audioEditSession = null
        _editingAudioClipId.value = null
        scheduleDebouncedDraftSave(current)
        scheduleAudioCacheRebuild(current, debounceMs = 0L)
    }

    fun discardAudioEditSheet() {
        val current = _activeProject.value ?: return
        val session = audioEditSession
        masterAudioEngine.stopSolo()
        _isSoloEditPlaying.value = false
        if (session != null) {
            val restored = current.copy(
                editState = session.discardSnapshot(),
                updatedAt = System.currentTimeMillis()
            )
            _activeProject.value = restored
            scheduleDebouncedDraftSave(restored)
            scheduleAudioCacheRebuild(restored, debounceMs = 0L)
        }
        audioEditSession = null
        _editingAudioClipId.value = null
    }

    fun toggleSelectedClipEnhanceEngine() {
        val current = _activeProject.value ?: return
        val selId = _selectedAudioClipId.value ?: return
        val target = current.editState.audioClips.find { it.id == selId } ?: return
        val nextEnabled = !target.enhanceEngineEnabled
        updateSelectedAudioClip { it.copy(enhanceEngineEnabled = nextEnabled) }
        showBanner(if (nextEnabled) "Clip Enhance DSP: ON" else "Clip Audio: NORMAL (Raw)")
    }

    fun updateSelectedAudioClip(transform: (AudioClipItem) -> AudioClipItem) {
        val current = _activeProject.value ?: return
        val targetId = _selectedAudioClipId.value ?: return
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == targetId) transform(ac) else ac
        }
        updateEdit { it.copy(audioClips = updatedClips) }
    }

    fun setApplyFxToAllRecordings(enabled: Boolean) {
        _applyFxToAllRecordings.value = enabled
        if (enabled) {
            val current = _activeProject.value ?: return
            val targetId = _selectedAudioClipId.value ?: return
            val target = current.editState.audioClips.find { it.id == targetId } ?: return
            val synced = AudioFxEngine.applyFxToAllRecordings(current.editState.audioClips, target)
            updateEdit { it.copy(audioClips = synced) }
            showBanner("Applied voice FX to all recorded takes")
        }
    }

    fun setMicBoostDb(db: Float) {
        _micBoostDb.value = db.coerceIn(0f, 24f)
    }

    fun toggleHitTestOverlay() {
        val cur = _perfTelemetry.value
        _perfTelemetry.value = cur.copy(hitTestOverlayEnabled = !cur.hitTestOverlayEnabled)
    }

    fun reportHitTestTarget(info: String) {
        if (_perfTelemetry.value.hitTestOverlayEnabled) {
            _perfTelemetry.value = _perfTelemetry.value.copy(lastHitTestInfo = info)
        }
    }

    fun setAudioClipVolumeLive(volume: Float, isMuted: Boolean) {
        val current = _activeProject.value ?: return
        val targetId = _selectedAudioClipId.value ?: return
        val clamped = volume.coerceIn(0f, 2f)
        masterAudioEngine.setLiveClipGain(targetId, clamped, isMuted)
        val updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == targetId) ac.copy(volume = clamped, isMuted = isMuted) else ac
        }
        updateEdit(rebuildAudio = false) { it.copy(audioClips = updatedClips) }
    }

    fun setAudioClipSpeed(requestedSpeed: Float) {
        val current = _activeProject.value ?: return
        val targetId = _selectedAudioClipId.value ?: return
        val clips = current.editState.audioClips
        val target = clips.find { it.id == targetId } ?: return
        val res = AudioFxEngine.updateAudioClipSpeed(target, requestedSpeed, clips)
        val updatedClips = clips.map { if (it.id == targetId) res.clip else it }
        updateEdit { it.copy(audioClips = updatedClips) }
        if (res.clampedByOverlap) {
            showBanner("Speed clamped to avoid overlap with next clip")
        }
    }

    fun setAudioClipKeepPitch(keepPitch: Boolean) {
        updateSelectedAudioClipWithOptionalRecordSync { it.copy(keepPitch = keepPitch) }
    }

    fun setVideoClipSpeed(requestedSpeed: Float) {
        val current = _activeProject.value ?: return
        val clamped = requestedSpeed.coerceIn(AudioFxConstants.MIN_SPEED, AudioFxConstants.MAX_SPEED)
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id ?: return
        var targetSmoothEnabled = false
        val updatedClips = clips.map { c ->
            if (c.id == targetId) {
                targetSmoothEnabled = c.smoothSlowMo
                val keepBake = c.hasValidSlowMoBake() && kotlin.math.abs(c.slowMoBakedSpeed - clamped) <= 0.02f
                c.copy(
                    speed = clamped,
                    slowMoBakedPath = if (keepBake) c.slowMoBakedPath else null,
                    slowMoBakedSpeed = if (keepBake) c.slowMoBakedSpeed else 1.0f
                )
            } else c
        }
        val newTotalDur = updatedClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        updateEdit(rebuildAudio = false) { it.copy(videoClips = updatedClips) }
        val latest = _activeProject.value
        if (latest != null) {
            val synced = latest.copy(durationMs = newTotalDur)
            _activeProject.value = synced
            if (_currentTimeMs.value > newTotalDur) {
                _currentTimeMs.value = newTotalDur
            }
            scheduleAudioCacheRebuild(synced, debounceMs = 180L)
            if (targetSmoothEnabled && clamped < 0.98f) {
                scheduleSmoothSlowMoBake(targetId)
            } else {
                slowMoBakeJob?.cancel()
            }
        }
    }

    fun setVideoClipKeepPitch(keepPitch: Boolean) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id ?: return
        val updatedClips = clips.map { c ->
            if (c.id == targetId) c.copy(keepPitch = keepPitch) else c
        }
        updateEdit(rebuildAudio = false) { it.copy(videoClips = updatedClips) }
        _activeProject.value?.let { scheduleAudioCacheRebuild(it, debounceMs = 120L) }
    }

    fun applyAudioPreset(preset: VoiceFxPreset) {
        updateSelectedAudioClipWithOptionalRecordSync { ac ->
            AudioFxEngine.applyPreset(ac, preset)
        }
        showBanner("Preset: ${preset.displayName}")
    }

    fun updateSelectedAudioEqBand(bandIdx: Int, gainDb: Float) {
        if (bandIdx !in 0..9) return
        val clamped = gainDb.coerceIn(AudioFxConstants.EQ_MIN_DB, AudioFxConstants.EQ_MAX_DB)
        updateSelectedAudioClipWithOptionalRecordSync { ac ->
            val nextBands = List(10) { i -> if (i == bandIdx) clamped else (ac.eqBands.getOrNull(i) ?: 0f) }
            ac.copy(eqBands = nextBands, fx = ac.fx.copy(presetName = "Custom"))
        }
    }

    fun resetSelectedAudioEq() {
        updateSelectedAudioClipWithOptionalRecordSync { ac ->
            ac.copy(eqBands = List(10) { 0f })
        }
        showBanner("10-Band EQ reset")
    }

    fun updateSelectedAudioPitch(semitones: Float) {
        val clamped = semitones.coerceIn(AudioFxConstants.PITCH_MIN_SEMITONES, AudioFxConstants.PITCH_MAX_SEMITONES)
        updateSelectedAudioClipWithOptionalRecordSync { ac ->
            ac.copy(pitchSemitones = clamped, fx = ac.fx.copy(presetName = "Custom"))
        }
    }

    fun updateSelectedAudioFx(transform: (ClipFxState) -> ClipFxState) {
        updateSelectedAudioClipWithOptionalRecordSync { ac ->
            ac.copy(fx = transform(ac.fx))
        }
    }

    private fun updateSelectedAudioClipWithOptionalRecordSync(transform: (AudioClipItem) -> AudioClipItem) {
        val current = _activeProject.value ?: return
        val targetId = _selectedAudioClipId.value ?: return
        var modifiedTarget: AudioClipItem? = null
        var updatedClips = current.editState.audioClips.map { ac ->
            if (ac.id == targetId) {
                val next = transform(ac)
                modifiedTarget = next
                next
            } else ac
        }
        val mt = modifiedTarget ?: return
        if (_applyFxToAllRecordings.value) {
            updatedClips = AudioFxEngine.applyFxToAllRecordings(updatedClips, mt)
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

    fun confirmToolEditSession() {
        val current = _activeProject.value
        val snap = stagedToolSnapshot
        if (current != null && snap != null && snap != current.editState) {
            _undoStack.value = (_undoStack.value + snap).takeLast(40)
            _redoStack.value = emptyList()
            scheduleDebouncedDraftSave(current)
            scheduleAudioCacheRebuild(current)
        }
        stagedToolSnapshot = null
        lastRecordedClipIdInSession = null
        _sessionRecordedRangeMs.value = null
        if (_activeVideoTool.value != null) {
            _activeVideoTool.value = null
            _dockLevel.value = DockLevel.VIDEO_TOOLS
        } else if (_activeAudioTool.value != null) {
            _activeAudioTool.value = null
            _dockLevel.value = DockLevel.AUDIO_TOOLS
        }
    }

    fun cancelToolEditSession() {
        val current = _activeProject.value
        val snap = stagedToolSnapshot
        if (current != null && snap != null) {
            val reverted = current.copy(
                durationMs = snap.videoClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L),
                editState = snap,
                updatedAt = System.currentTimeMillis()
            )
            _activeProject.value = reverted
            scheduleDebouncedDraftSave(reverted)
            scheduleAudioCacheRebuild(reverted)
        }
        stagedToolSnapshot = null
        if (_activeVideoTool.value != null) {
            _activeVideoTool.value = null
            _dockLevel.value = DockLevel.VIDEO_TOOLS
        } else if (_activeAudioTool.value != null) {
            _activeAudioTool.value = null
            _dockLevel.value = DockLevel.AUDIO_TOOLS
        }
    }

    fun selectVideoTool(tool: VideoTool) {
        when (tool) {
            VideoTool.SPLIT -> splitVideoClipAtPlayhead()
            VideoTool.SCREENSHOT -> capturePlayheadScreenshotClip()
            VideoTool.COPY -> copySelectedVideoClip()
            VideoTool.DUPLICATE -> duplicateSelectedVideoClip()
            VideoTool.DELETE -> deleteSelectedVideoClip()
            VideoTool.REVERSE -> reverseSelectedVideoClip()
            else -> {
                stagedToolSnapshot = _activeProject.value?.editState
                _selectedAudioClipId.value = null
                _activeVideoTool.value = tool
                _activeAudioTool.value = null
                _dockLevel.value = DockLevel.TOOL_DETAIL
            }
        }
    }

    fun capturePlayheadScreenshotClip() {
        val proj = _activeProject.value ?: return
        val clips = proj.effectiveVideoClips()
        if (clips.isEmpty()) return
        val playheadMs = _currentTimeMs.value.coerceAtLeast(0L)
        showBanner("Capturing frame...")
        viewModelScope.launch {
            val captured = withContext(Dispatchers.IO) {
                com.neurasamu.build.neura_dub.media.BlankColorClipGenerator.captureFrameFromTimeline(
                    context = appContext,
                    clips = clips,
                    globalTimeMs = playheadMs
                )
            }
            if (captured == null) {
                showBanner("Could not capture frame at playhead")
                return@launch
            }
            val latest = _activeProject.value ?: return@launch
            val curClips = latest.effectiveVideoClips().toMutableList()
            var cursorMs = 0L
            var inserted = false
            var shotClip = VideoClipItem(
                id = UUID.randomUUID().toString(),
                uriString = Uri.fromFile(File(captured.filePath)).toString(),
                label = "Screenshot",
                durationMs = 2_000L,
                width = captured.width,
                height = captured.height,
                isPhoto = true,
                volume = 0f,
                isMuted = true,
                isAudioExtracted = true
            )
            for (i in curClips.indices) {
                val c = curClips[i]
                val vis = c.visibleDurationMs().coerceAtLeast(80L)
                val endMs = cursorMs + vis
                if (playheadMs >= cursorMs + 40L && playheadMs <= endMs - 40L) {
                    // Inherit source clip framing so freeze-frame matches playhead pixel-for-pixel
                    shotClip = shotClip.copy(
                        canvasZoom = c.canvasZoom,
                        canvasPanX = c.canvasPanX,
                        canvasPanY = c.canvasPanY,
                        canvasFitMode = c.canvasFitMode,
                        canvasRotationDeg = c.canvasRotationDeg,
                        flipHorizontal = c.flipHorizontal,
                        flipVertical = c.flipVertical
                    )
                    val frac = ((playheadMs - cursorMs).toDouble() / vis.toDouble()).coerceIn(0.001, 0.999)
                    val span = (c.trimEndRatio.toDouble() - c.trimStartRatio.toDouble()).coerceAtLeast(0.0005)
                    val splitR = (c.trimStartRatio.toDouble() + span * frac).toFloat()
                        .coerceIn(c.trimStartRatio + 0.0002f, c.trimEndRatio - 0.0002f)
                    val left = c.copy(trimEndRatio = splitR, sourceMaxRatio = splitR)
                    val right = c.copy(
                        id = UUID.randomUUID().toString(),
                        label = "${c.label} (Cut)",
                        trimStartRatio = splitR,
                        sourceMinRatio = splitR
                    )
                    curClips[i] = left
                    curClips.add(i + 1, shotClip)
                    curClips.add(i + 2, right)
                    inserted = true
                    break
                } else if (playheadMs <= endMs) {
                    shotClip = shotClip.copy(
                        canvasZoom = c.canvasZoom,
                        canvasPanX = c.canvasPanX,
                        canvasPanY = c.canvasPanY,
                        canvasFitMode = c.canvasFitMode,
                        canvasRotationDeg = c.canvasRotationDeg,
                        flipHorizontal = c.flipHorizontal,
                        flipVertical = c.flipVertical
                    )
                    val insertIdx = if (playheadMs <= cursorMs + 40L) i else (i + 1).coerceAtMost(curClips.size)
                    curClips.add(insertIdx, shotClip)
                    inserted = true
                    break
                }
                cursorMs = endMs
            }
            if (!inserted) curClips.add(shotClip)

            val newTotalDur = curClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(1_000L)
            updateEdit { it.copy(videoClips = curClips) }
            _selectedVideoClipId.value = shotClip.id
            _isVideoClipSelected.value = true
            _activeProject.value = _activeProject.value?.copy(durationMs = newTotalDur)
            showBanner("Screenshot freeze-frame added (2.0s)")
        }
    }

    fun reverseSelectedVideoClip() {
        val proj = _activeProject.value ?: return
        val clips = proj.effectiveVideoClips()
        if (clips.isEmpty()) return
        val selectedId = _selectedVideoClipId.value
        val fallbackId = resolveGlobalTimeMsToClip(
            clips,
            _currentTimeMs.value.coerceAtLeast(0L)
        ).second.id
        val resolvedIdx = clips.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.id == fallbackId }.takeIf { it >= 0 }
            ?: 0
        val target = clips[resolvedIdx]
        if (target.isPhoto) {
            showBanner("Photos cannot be reversed")
            return
        }

        // Instant lossless restore back to original forward clip
        if (target.isReversed) {
            val latestClips = clips.toMutableList()
            val oldSnap = proj.editState
            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()
            val restoredDur = if (target.preReverseDurationMs > 0L) target.preReverseDurationMs else target.durationMs
            val restoredStart = target.preReverseTrimStart.coerceIn(0f, 0.98f)
            val restoredEnd = target.preReverseTrimEnd.coerceIn(restoredStart + 0.01f, 1f)
            latestClips[resolvedIdx] = target.copy(
                isReversed = false,
                durationMs = restoredDur,
                trimStartRatio = restoredStart,
                trimEndRatio = restoredEnd,
                sourceMinRatio = restoredStart,
                sourceMaxRatio = restoredEnd
            )
            val nextSnap = oldSnap.copy(videoClips = latestClips)
            val nextProj = proj.copy(
                editState = nextSnap,
                durationMs = maxOf(latestClips.sumOf { it.visibleDurationMs() }, 100L),
                updatedAt = System.currentTimeMillis()
            )
            _activeProject.value = nextProj
            scheduleDebouncedDraftSave(nextProj)
            scheduleAudioCacheRebuild(nextProj)
            showBanner("Clip restored to forward (original quality)")
            return
        }

        reverseClipJob?.cancel()
        reverseClipJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.05f,
                statusLine = "Reversing"
            )
            val res = ReverseClipEngine.reverseClipToMp4(appContext, target) { p ->
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = (0.10f + p * 0.85f).coerceIn(0.10f, 0.96f),
                    statusLine = "Reversing clip (${(p * 100).toInt()}%)..."
                )
            }
            if (res == null) {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.ERROR,
                    progress = 0f,
                    statusLine = "Could not reverse this clip."
                )
                showBanner("Could not reverse this clip")
                return@launch
            }
            val latest = _activeProject.value ?: return@launch
            val latestClips = latest.effectiveVideoClips().toMutableList()
            val curIdx = latestClips.indexOfFirst { it.id == target.id }
            if (curIdx !in latestClips.indices) return@launch
            val oldSnap = latest.editState
            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()

            val cur = latestClips[curIdx]
            latestClips[curIdx] = cur.copy(
                reversedFilePath = res.outputPath,
                preReverseTrimStart = cur.trimStartRatio,
                preReverseTrimEnd = cur.trimEndRatio,
                preReverseDurationMs = cur.durationMs,
                durationMs = res.durationMs,
                width = res.width,
                height = res.height,
                trimStartRatio = 0f,
                trimEndRatio = 1f,
                sourceMinRatio = 0f,
                sourceMaxRatio = 1f,
                isReversed = true
            )
            val nextSnap = oldSnap.copy(videoClips = latestClips)
            val nextProj = latest.copy(
                editState = nextSnap,
                durationMs = maxOf(latestClips.sumOf { it.visibleDurationMs() }, 100L),
                updatedAt = System.currentTimeMillis()
            )
            _activeProject.value = nextProj
            scheduleDebouncedDraftSave(nextProj)
            scheduleAudioCacheRebuild(nextProj)
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.APPLIED,
                progress = 1f,
                statusLine = "Clip reversed in HD!"
            )
            showBanner("Clip reversed in HD!")
        }
    }

    fun selectAudioTool(tool: AudioTool) {
        if (tool == AudioTool.SPLIT) {
            splitSelectedAudioClipAtPlayhead()
            return
        }
        if (tool.requiresClip && _selectedAudioClipId.value == null) return
        when (tool) {
            AudioTool.MUSIC -> openAddMusicSheet()
            AudioTool.EDIT -> openAudioEditSheet(_selectedAudioClipId.value)
            AudioTool.DELETE -> deleteSelectedAudioClip()
            AudioTool.COPY -> copySelectedAudioClip()
            AudioTool.DUPLICATE -> duplicateSelectedAudioClip()
            else -> {
                stagedToolSnapshot = _activeProject.value?.editState
                _activeAudioTool.value = tool
                _activeVideoTool.value = null
                _dockLevel.value = DockLevel.TOOL_DETAIL
            }
        }
    }

    fun navigateDockBack(): Boolean {
        val currentProject = _activeProject.value ?: return false
        if (_editingAudioClipId.value != null) {
            discardAudioEditSheet()
            return true
        }
        if (_showAddMusicSheet.value) {
            _showAddMusicSheet.value = false
            return true
        }
        if (_isFullscreenPreview.value) {
            _isFullscreenPreview.value = false
            return true
        }
        return when (_dockLevel.value) {
            DockLevel.TOOL_DETAIL -> {
                if (_isRecordingDub.value) stopDubRecording()
                confirmToolEditSession()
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
        if (_isRecordingDub.value) stopDubRecording()
        pausePlayback()
        _showExitDialog.value = true
    }

    fun dismissExitDialog() {
        _showExitDialog.value = false
    }

    fun saveDraftAndCloseEditor() {
        val current = _activeProject.value ?: return
        pausePlayback()
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
            virtualStorageRepository.clearAutoSyncedSessionItems()
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Saved to Drafts")
        }
    }

    fun discardAndCloseEditor() {
        val current = _activeProject.value ?: return
        pausePlayback()
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.deleteDraft(current.id)
            virtualStorageRepository.clearAutoSyncedSessionItems()
            _showExitDialog.value = false
            _activeProject.value = null
            showBanner("Draft discarded · session storage cleared")
        }
    }

    fun autoSaveOnBackground() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        if (_isRecordingDub.value) stopDubRecording()
        pausePlayback()
        val current = _activeProject.value ?: return
        debouncedDraftSaveJob?.cancel()
        viewModelScope.launch {
            draftRepository.saveOrUpdateDraft(current)
        }
    }

    fun updateEdit(
        rebuildAudio: Boolean = true,
        transform: (EditSnapshot) -> EditSnapshot
    ) {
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
        if (oldSnapshot.videoClips != newSnapshot.videoClips || oldSnapshot.audioClips != newSnapshot.audioClips) {
            syncProjectMediaWithVirtualStorage(updated)
        }
        scheduleDebouncedDraftSave(updated)
        val pipAudioChanged = oldSnapshot.pipClips.map {
            listOf(it.id, it.uriString, it.isPhoto, it.startTimeMs, it.durationMs, it.trimStartMs, it.speed, it.volume)
        } != newSnapshot.pipClips.map {
            listOf(it.id, it.uriString, it.isPhoto, it.startTimeMs, it.durationMs, it.trimStartMs, it.speed, it.volume)
        }
        val audioChanged = oldSnapshot.audioClips != newSnapshot.audioClips ||
            oldSnapshot.videoClips != newSnapshot.videoClips ||
            pipAudioChanged ||
            oldSnapshot.playbackSpeed != newSnapshot.playbackSpeed ||
            oldSnapshot.enhanceEngineEnabled != newSnapshot.enhanceEngineEnabled ||
            oldSnapshot.voicePreset != newSnapshot.voicePreset ||
            oldSnapshot.noiseGate != newSnapshot.noiseGate ||
            oldSnapshot.deReverb != newSnapshot.deReverb ||
            oldSnapshot.eqBass != newSnapshot.eqBass ||
            oldSnapshot.eqLowMid != newSnapshot.eqLowMid ||
            oldSnapshot.eqMid != newSnapshot.eqMid ||
            oldSnapshot.eqPresence != newSnapshot.eqPresence ||
            oldSnapshot.eqAir != newSnapshot.eqAir ||
            oldSnapshot.compressorDrive != newSnapshot.compressorDrive ||
            oldSnapshot.pitchSemitones != newSnapshot.pitchSemitones ||
            oldSnapshot.formantShift != newSnapshot.formantShift ||
            oldSnapshot.autoDucking != newSnapshot.autoDucking ||
            oldSnapshot.vocalSuppression != newSnapshot.vocalSuppression
        if (rebuildAudio && audioChanged) {
            scheduleAudioCacheRebuild(updated)
        }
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
        if (_selectedAudioClipId.value != null && previous.audioClips.none { it.id == _selectedAudioClipId.value }) {
            _selectedAudioClipId.value = null
            if (_dockLevel.value == DockLevel.TOOL_DETAIL) {
                _activeAudioTool.value = null
                _dockLevel.value = DockLevel.AUDIO_TOOLS
            }
        }
        scheduleDebouncedDraftSave(updated)
        scheduleAudioCacheRebuild(updated)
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
        scheduleAudioCacheRebuild(updated)
    }

    fun togglePlayback() {
        val current = _activeProject.value ?: return
        if (_isRecordingDub.value) {
            stopDubRecording()
            return
        }
        val next = !_isPlaying.value
        if (!next) {
            pausePlayback()
            return
        }

        if (current.mode == ProjectMode.VIDEO && !_isPlayerReady.value) {
            return
        }

        val totalDur = current.effectiveTotalDurationMs()
        if (_currentTimeMs.value >= totalDur - 50L) {
            _currentTimeMs.value = 0L
            _activeClipIndex.value = 0
            playbackController.seekLocalMsCoalesced(0)
            _seekTrigger.value += 1
        }

        val startPlayMs = _currentTimeMs.value.coerceIn(0L, totalDur)
        val playClips = current.effectiveVideoClips()
        if (playClips.isNotEmpty()) {
            val (clipIdx, targetClip, localMs) = resolveGlobalTimeMsToClip(playClips, startPlayMs)
            if (_activeClipIndex.value != clipIdx) {
                _activeClipIndex.value = clipIdx
            }
            if (!targetClip.isPhoto) {
                playbackController.seekLocalMsCoalesced(localMs, forceImmediate = true)
            }
        }
        masterAudioEngine.syncPositionMs(startPlayMs)
        masterAudioEngine.startFrom(startPlayMs, viewModelScope) {
            onMediaPlaybackCompleted()
        }
        _isPlaying.value = true

        val hasRealVideo = current.mode == ProjectMode.VIDEO &&
            current.effectiveVideoClips().any { !it.uriString.isNullOrBlank() }

        if (!hasRealVideo) {
            audioOnlyClockJob?.cancel()
            audioOnlyClockJob = viewModelScope.launch {
                while (_isPlaying.value && _activeProject.value != null) {
                    if (!_isPlaying.value) break
                    _currentTimeMs.value = masterAudioEngine.currentClockTimeMs()
                    delay(8L) // 120fps playhead tick
                }
            }
        }
    }

    fun onFrameTimeUpdate(globalTimeMs: Long) {
        // Strict guard: never let a queued VSync frame overwrite playhead after Pause!
        if (!_isPlaying.value) return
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
                val safeW = if (width > 0 && height > 0) width else c.width
                val safeH = if (width > 0 && height > 0) height else c.height
                c.copy(
                    durationMs = if (durationMs > 0L) durationMs else c.durationMs,
                    width = safeW,
                    height = safeH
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

    fun onMediaPlaybackCompleted() {
        audioOnlyClockJob?.cancel()
        audioOnlyClockJob = null
        masterAudioEngine.pause()
        _isPlaying.value = false
    }

    fun onMediaPlayerError(message: String) {
        val current = _activeProject.value ?: return
        pausePlayback()
        _activeProject.value = current.copy(mediaUri = null)
        showBanner(message)
    }

    fun openExportSheet() {
        countdownJob?.cancel()
        _countdownSeconds.value = 0
        if (_isRecordingDub.value) stopDubRecording()
        pausePlayback()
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
        StudioNotificationHelper.showSavingInProgress(
            context = appContext,
            projectTitle = current.title,
            progressPercent = 2,
            stageText = "Preparing export..."
        )
        activeExportJob = viewModelScope.launch {
            var lastNotifPct = 2
            var lastNotifTimeMs = 0L
            try {
                val res = StudioExportEngine.exportProject(
                    context = appContext,
                    project = current,
                    settings = chosenSettings,
                    onProgress = { pct, stage ->
                        _exportProgress.value = pct
                        _exportStageMessage.value = stage
                        val pctInt = (pct * 100f).toInt().coerceIn(0, 99)
                        val nowMs = System.currentTimeMillis()
                        if (pctInt >= lastNotifPct + 3 || nowMs - lastNotifTimeMs >= 350L) {
                            lastNotifPct = pctInt
                            lastNotifTimeMs = nowMs
                            StudioNotificationHelper.showSavingInProgress(
                                context = appContext,
                                projectTitle = current.title,
                                progressPercent = pctInt,
                                stageText = stage
                            )
                        }
                    }
                )
                _exportProgress.value = 1.0f
                _exportResult.value = res
                virtualStorageRepository.clearAutoSyncedSessionItems()
                StudioNotificationHelper.showSavedComplete(
                    context = appContext,
                    projectTitle = current.title,
                    outputLabel = chosenSettings.format.title
                )
            } catch (_: CancellationException) {
                StudioNotificationHelper.cancelSavingProgress(appContext)
            } catch (e: Exception) {
                val errMsg = e.message ?: "Hardware encoder could not finish this clip."
                _exportError.value = errMsg
                StudioNotificationHelper.showSaveFailed(
                    context = appContext,
                    projectTitle = current.title,
                    reason = errMsg
                )
            }
        }
    }

    fun closeExportScreenToEditor() {
        activeExportJob?.cancel()
        StudioNotificationHelper.cancelSavingProgress(appContext)
        activeExportJob = null
        _isExportScreenOpen.value = false
        _exportResult.value = null
        _exportError.value = null
    }

    fun closeExportScreenToHome() {
        activeExportJob?.cancel()
        StudioNotificationHelper.cancelSavingProgress(appContext)
        activeExportJob = null
        _isExportScreenOpen.value = false
        _exportResult.value = null
        _exportError.value = null
        _activeProject.value = null
        clearSessionVirtualStorageAsync()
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

    fun stabilizeSelectedVideoClip(level: String) {
        val proj = _activeProject.value ?: return
        val clips = proj.effectiveVideoClips()
        if (clips.isEmpty()) return
        val selectedId = _selectedVideoClipId.value
        val fallbackId = resolveGlobalTimeMsToClip(
            clips,
            _currentTimeMs.value.coerceAtLeast(0L)
        ).second.id
        val resolvedIdx = clips.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            ?: clips.indexOfFirst { it.id == fallbackId }.takeIf { it >= 0 }
            ?: 0
        val target = clips[resolvedIdx]
        if (target.isPhoto) {
            showBanner("Stabilize works on video clips")
            return
        }

        val normalizedLevel = when (level) {
            "low", "standard", "most_stable" -> level
            else -> "off"
        }

        // Turning OFF or reusing an up-to-date v2 KLT+RANSAC track is instantaneous!
        if (normalizedLevel == "off" || VideoStabilizerEngine.isCurrentVersionTrack(target.stabilizeTrackPath)) {
            stabilizeClipJob?.cancel()
            stabilizeClipJob = null
            _effectsApplyState.value = MakeEffectsUiState()
            applyClipStabilizeUpdate(target.id, normalizedLevel, target.stabilizeTrackPath)
            showBanner(
                when (normalizedLevel) {
                    "low" -> "Stabilize: Low applied"
                    "standard" -> "Stabilize: Standard applied"
                    "most_stable" -> "Stabilize: Most Stable applied"
                    else -> "Stabilize: Original restored"
                }
            )
            return
        }

        stabilizeClipJob?.cancel()
        stabilizeClipJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.04f,
                statusLine = "Stabilizing"
            )
            val trackPath = VideoStabilizerEngine.analyzeClipTrajectory(appContext, target) { p ->
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = (0.04f + p * 0.94f).coerceIn(0.04f, 0.99f),
                    statusLine = "Stabilizing (${(p * 100).toInt()}%)"
                )
            }
            if (trackPath == null) {
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner("Could not analyze clip motion")
                return@launch
            }
            applyClipStabilizeUpdate(target.id, normalizedLevel, trackPath)
            _effectsApplyState.value = MakeEffectsUiState()
            showBanner("Stabilize (${normalizedLevel.replace('_', ' ')}) applied")
        }
    }

    private fun applyClipStabilizeUpdate(clipId: String, level: String, trackPath: String?) {
        val latest = _activeProject.value ?: return
        val latestClips = latest.effectiveVideoClips().toMutableList()
        val idx = latestClips.indexOfFirst { it.id == clipId }
        if (idx !in latestClips.indices) return
        val oldSnap = latest.editState
        _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
        _redoStack.value = emptyList()
        latestClips[idx] = latestClips[idx].copy(
            stabilizeLevel = level,
            stabilizeTrackPath = trackPath
        )
        val nextProj = latest.copy(
            editState = oldSnap.copy(videoClips = latestClips),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = nextProj
        scheduleDebouncedDraftSave(nextProj)
    }

    fun cancelActiveBackgroundTask() {
        reverseClipJob?.cancel()
        reverseClipJob = null
        stabilizeClipJob?.cancel()
        stabilizeClipJob = null
        motionTrackJob?.cancel()
        motionTrackJob = null
        cutoutJob?.cancel()
        cutoutJob = null
        slowMoBakeJob?.cancel()
        slowMoBakeJob = null
        subjectMaskJob?.cancel()
        subjectMaskJob = null
        mcpAgentJob?.cancel()
        mcpAgentJob = null
        _mcpAgentState.value = _mcpAgentState.value.copy(isRunning = false, activeStepStatus = "")
        makeEffectsJob?.cancel()
        makeEffectsJob = null
        _effectsApplyState.value = MakeEffectsUiState()
        showBanner("Task stopped")
    }

    fun runAutoReframe(targetAspectRatio: String = "9:16", smoothStrength: Float = 0.65f) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.isEmpty()) {
            showBanner("No video clip to reframe")
            return
        }
        motionTrackJob?.cancel()
        motionTrackJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.05f,
                statusLine = "Auto-Reframing to $targetAspectRatio..."
            )
            val reframe = MotionTrackingEngine.computeAutoReframeForTimeline(
                context = appContext,
                clips = clips,
                targetAspectRatio = targetAspectRatio,
                smoothStrength = smoothStrength
            ) { p ->
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = (0.05f + p * 0.92f).coerceIn(0.05f, 0.98f),
                    statusLine = "Auto-Reframe $targetAspectRatio (${(p * 100).toInt()}%)"
                )
            }
            if (reframe == null) {
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner("Auto-Reframe could not analyze video frames")
                return@launch
            }
            val latest = _activeProject.value ?: return@launch
            val oldSnap = latest.editState
            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()
            val nextSnap = MotionTrackingEngine.applyAutoReframeToEditSnapshot(oldSnap, reframe)
            val nextProj = latest.copy(editState = nextSnap, updatedAt = System.currentTimeMillis())
            _activeProject.value = nextProj
            scheduleDebouncedDraftSave(nextProj)
            _effectsApplyState.value = MakeEffectsUiState()
            showBanner("Auto-Reframe $targetAspectRatio ready (${reframe.keyframes.size} camera keyframes)")
        }
    }

    fun runMotionTrackOnTarget(
        targetType: String,
        targetId: String,
        seedX: Float,
        seedY: Float,
        seedTimeMs: Long,
        keepRelativeOffset: Boolean = true
    ) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.isEmpty()) {
            showBanner("No video clip to track")
            return
        }
        val normType = targetType.trim().lowercase()
        val snap = current.editState
        val totalDur = current.effectiveTotalDurationMs()
        val (winStart, winEnd, initX, initY) = when (normType) {
            "pip" -> {
                val p = snap.pipClips.firstOrNull { it.id == targetId } ?: snap.pipClips.firstOrNull()
                    ?: run { showBanner("Add a PiP layer first to track"); return }
                QuadTrackBounds(p.startTimeMs, p.startTimeMs + p.durationMs, p.x, p.y)
            }
            "text" -> {
                val t = snap.textClips.firstOrNull { it.id == targetId } ?: snap.textClips.firstOrNull()
                    ?: run { showBanner("Add a Text layer first to track"); return }
                QuadTrackBounds(t.startMs, t.endMs(), t.posX, t.posY)
            }
            "mask" -> {
                val m = snap.activeEffectsPlan?.maskLayers?.firstOrNull { it.id == targetId }
                    ?: snap.activeEffectsPlan?.maskLayers?.firstOrNull()
                    ?: run { showBanner("Add a Mask layer first to track"); return }
                QuadTrackBounds(m.startMs, m.startMs + m.durationMs, m.x, m.y)
            }
            else -> {
                showBanner("Select a PiP, Text, or Mask layer to track")
                return
            }
        }
        val safeStart = winStart.coerceIn(0L, totalDur)
        val safeEnd = winEnd.coerceIn(safeStart + 100L, totalDur.coerceAtLeast(safeStart + 100L))
        val offsetX = if (keepRelativeOffset) (initX - seedX) else 0f
        val offsetY = if (keepRelativeOffset) (initY - seedY) else 0f
        val propX = if (normType == "mask") AnimatableProperty.MASK_POS_X else AnimatableProperty.POS_X
        val propY = if (normType == "mask") AnimatableProperty.MASK_POS_Y else AnimatableProperty.POS_Y

        motionTrackJob?.cancel()
        motionTrackJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.05f,
                statusLine = "Tracking object..."
            )
            val result = MotionTrackingEngine.trackPointAcrossTimeline(
                context = appContext,
                clips = clips,
                windowStartMs = safeStart,
                windowEndMs = safeEnd,
                seedTimeMs = seedTimeMs.coerceIn(safeStart, safeEnd),
                seedX = seedX,
                seedY = seedY,
                targetStartMs = safeStart,
                propX = propX,
                propY = propY
            ) { p ->
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = (0.05f + p * 0.92f).coerceIn(0.05f, 0.98f),
                    statusLine = "Motion Tracking (${(p * 100).toInt()}%)"
                )
            }
            if (result == null || result.keyframeCount == 0) {
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner("Motion tracking could not lock onto frames")
                return@launch
            }
            val latest = _activeProject.value ?: return@launch
            val oldSnap = latest.editState
            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()
            val nextSnap = MotionTrackingEngine.applyTrackToEditSnapshot(
                snapshot = oldSnap,
                targetType = normType,
                targetId = targetId,
                trackResult = result,
                offsetX = offsetX,
                offsetY = offsetY
            )
            val nextProj = latest.copy(editState = nextSnap, updatedAt = System.currentTimeMillis())
            _activeProject.value = nextProj
            scheduleDebouncedDraftSave(nextProj)
            _effectsApplyState.value = MakeEffectsUiState()
            showBanner("Tracked ${normType.uppercase()} (${result.keyframeCount} keyframes)")
        }
    }

    private data class QuadTrackBounds(val startMs: Long, val endMs: Long, val initX: Float, val initY: Float)

    fun clearEffectsApplyState() {
        _effectsApplyState.value = MakeEffectsUiState()
    }

    fun applyMakeEffectsJson(rawJson: String) {
        val current = _activeProject.value ?: return
        makeEffectsJob?.cancel()
        makeEffectsJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.VALIDATING,
                progress = 0.22f,
                statusLine = "Validating Code..."
            )
            delay(140L)

            val sanitized = MakeEffectsSanitizer.parseAndSanitize(rawJson)
            if (sanitized is SanitizeResult.Failure) {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.ERROR,
                    progress = 0f,
                    statusLine = sanitized.reason
                )
                return@launch
            }

            val ok = sanitized as SanitizeResult.Success
            val spec = ok.spec

            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.56f,
                statusLine = if (spec.beatSync.enabled) "Loading Effects & Detecting Audio Beats..." else "Loading Effects..."
            )

            val preOpDurMs = maxOf(
                current.effectiveVideoClips().sumOf { it.visibleDurationMs() },
                current.editState.audioClips.maxOfOrNull { it.endMs() } ?: 0L,
                current.durationMs,
                1000L
            )
            val totalDurMs = MakeEffectsSanitizer.projectEffectiveDurationMs(
                current = current.editState.copy(videoClips = current.effectiveVideoClips()),
                spec = spec,
                fallbackDurationMs = preOpDurMs
            )

            val needsBeats = spec.beatSync.enabled ||
                spec.visualEffects.any { it.syncToBeats } ||
                spec.overlayLayers.any { it.syncToBeats } ||
                spec.sfxLayers.any { it.syncToBeatIndex >= 0 } ||
                spec.kineticTexts.any { it.syncToBeatIndex >= 0 }

            val detectedBeats = if (needsBeats) {
                AudioBeatDetector.detectBeatsMs(
                    context = appContext,
                    project = current,
                    totalDurationMs = totalDurMs,
                    threshold = spec.beatSync.threshold,
                    minGapMs = spec.beatSync.minGapMs
                )
            } else {
                emptyList()
            }

            val videoClipsNow = current.effectiveVideoClips()
            val collagePaths = mutableMapOf<String, String>()
            val cutoutPaths = mutableMapOf<String, String>()

            if (spec.collageLayers.isNotEmpty() && videoClipsNow.isNotEmpty()) {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.68f,
                    statusLine = "Extracting Collage Cards..."
                )
                for (card in spec.collageLayers) {
                    val clip = videoClipsNow.getOrNull(card.clipIndex) ?: videoClipsNow.first()
                    val path = SubjectCutoutEngine.extractFrameToCache(
                        context = appContext,
                        clip = clip,
                        frameMs = card.frameMs,
                        cacheTag = "${current.id}_${card.id}"
                    )
                    if (path != null) collagePaths[card.id] = path
                }
            }

            if (spec.cutoutReveals.isNotEmpty() && videoClipsNow.isNotEmpty()) {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.78f,
                    statusLine = "Running AI Subject Cutout..."
                )
                for (cut in spec.cutoutReveals) {
                    val clip = videoClipsNow.getOrNull(cut.clipIndex) ?: videoClipsNow.first()
                    val isCleanStatic = cut.revealStyle == "clean_person" || cut.revealStyle == "clean_background"
                    val path = if (isCleanStatic) {
                        val mode = if (cut.revealStyle == "clean_background") "background" else "person"
                        SubjectCutoutEngine.extractCleanCutoutChunked(
                            context = appContext,
                            clip = clip,
                            startMs = 0L,
                            durationMs = cut.durationMs.coerceAtLeast(clip.visibleDurationMs()),
                            mode = mode,
                            cacheTag = "${current.id}_clean_${cut.id}_${System.currentTimeMillis()}",
                            maxDim = if (clip.isPhoto) 1800 else 640
                        )
                    } else {
                        SubjectCutoutEngine.extractSubjectCutoutToCache(
                            context = appContext,
                            clip = clip,
                            frameMs = cut.frameMs,
                            cacheTag = "${current.id}_${cut.id}"
                        )
                    }
                    if (path != null) cutoutPaths[cut.id] = path
                }
            }

            val sfxWavPaths = mutableMapOf<String, String>()
            if (spec.sfxLayers.isNotEmpty()) {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.83f,
                    statusLine = "Synthesizing Sound Effects..."
                )
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    for (sfx in spec.sfxLayers) {
                        val f = com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer.getOrSynthesizeWav(
                            context = appContext,
                            asset = sfx.asset,
                            durationMs = sfx.durationMs,
                            pitchSemitones = sfx.pitchSemitones
                        )
                        if (f != null && f.exists()) {
                            sfxWavPaths[sfx.id] = f.absolutePath
                        }
                    }
                }
            }

            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.APPLYING,
                progress = 0.88f,
                statusLine = "Applying to Timeline..."
            )
            delay(100L)

            val latestProject = _activeProject.value ?: return@launch
            if (preMakeEffectsSnapshot == null) {
                preMakeEffectsSnapshot = latestProject.editState
            }
            val oldSnap = latestProject.editState
            val timelineMediaPaths = mutableMapOf<Int, String>()
            if (spec.timelineOps.any { it.op == "add_blank_clip" || it.op == "screenshot_at_ms" }) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    spec.timelineOps.forEachIndexed { opIdx, op ->
                        when (op.op) {
                            "add_blank_clip" -> {
                                val f = com.neurasamu.build.neura_dub.media.BlankColorClipGenerator.generateBlankColorPng(
                                    context = appContext,
                                    colorArgb = op.chromaColorHex
                                )
                                if (f.exists()) timelineMediaPaths[opIdx] = f.absolutePath
                            }
                            "screenshot_at_ms" -> {
                                val cap = com.neurasamu.build.neura_dub.media.BlankColorClipGenerator.captureFrameFromTimeline(
                                    context = appContext,
                                    clips = oldSnap.videoClips,
                                    globalTimeMs = op.atMs
                                )
                                if (cap != null) timelineMediaPaths[opIdx] = cap.filePath
                            }
                        }
                    }
                }
            }
            val summary = MakeEffectsCompiler.compile(
                current = oldSnap,
                spec = spec,
                rawJson = rawJson,
                detectedBeatsMs = detectedBeats,
                totalDurationMs = totalDurMs,
                collageImagePaths = collagePaths,
                cutoutImagePaths = cutoutPaths,
                sfxWavPaths = sfxWavPaths,
                timelineMediaPaths = timelineMediaPaths,
                storageItems = virtualStorageRepository.items.value
            )

            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()

            val videoDurAfter = summary.updatedSnapshot.videoClips.sumOf { it.visibleDurationMs() }
            val audioDurAfter = summary.updatedSnapshot.audioClips.maxOfOrNull { it.endMs() } ?: 0L
            val newDur = maxOf(videoDurAfter, audioDurAfter, if (videoDurAfter > 0L) 100L else latestProject.durationMs)

            // Phase 3: Execute on-device Reverse Clip using exact IDs tracked sequentially during timeline_ops
            val reverseIndices = buildSet {
                if (spec.reverse) {
                    summary.updatedSnapshot.videoClips.indices.forEach { add(it) }
                }
                val idSet = summary.pendingReverseClipIds.toSet()
                summary.updatedSnapshot.videoClips.forEachIndexed { idx, clip ->
                    if (clip.id in idSet) add(idx)
                }
            }
            var finalSnapAfterReverse = applyPendingStaticCutouts(
                projectId = latestProject.id,
                snapshot = summary.updatedSnapshot,
                pendingPipCutouts = summary.pendingPipCutouts,
                pendingClipCutouts = summary.pendingClipCutouts
            )
            if (reverseIndices.isNotEmpty() && finalSnapAfterReverse.videoClips.isNotEmpty()) {
                val mutableClips = finalSnapAfterReverse.videoClips.toMutableList()
                for (rIdx in reverseIndices) {
                    if (rIdx in mutableClips.indices && !mutableClips[rIdx].isPhoto) {
                        _effectsApplyState.value = MakeEffectsUiState(
                            stage = EffectsApplyStage.LOADING,
                            progress = 0.92f,
                            statusLine = "Reversing Clip #${rIdx + 1}..."
                        )
                        val rRes = ReverseClipEngine.reverseClipToMp4(appContext, mutableClips[rIdx])
                        if (rRes != null) {
                            val c = mutableClips[rIdx]
                            mutableClips[rIdx] = if (!c.isReversed) {
                                c.copy(
                                    reversedFilePath = rRes.outputPath,
                                    preReverseTrimStart = c.trimStartRatio,
                                    preReverseTrimEnd = c.trimEndRatio,
                                    preReverseDurationMs = c.durationMs,
                                    durationMs = rRes.durationMs,
                                    width = rRes.width,
                                    height = rRes.height,
                                    trimStartRatio = 0f,
                                    trimEndRatio = 1f,
                                    sourceMinRatio = 0f,
                                    sourceMaxRatio = 1f,
                                    isReversed = true
                                )
                            } else {
                                val rStart = c.preReverseTrimStart.coerceIn(0f, 0.98f)
                                val rEnd = c.preReverseTrimEnd.coerceIn(rStart + 0.01f, 1f)
                                c.copy(
                                    isReversed = false,
                                    durationMs = if (c.preReverseDurationMs > 0L) c.preReverseDurationMs else c.durationMs,
                                    trimStartRatio = rStart,
                                    trimEndRatio = rEnd,
                                    sourceMinRatio = rStart,
                                    sourceMaxRatio = rEnd
                                )
                            }
                        }
                    }
                }
                finalSnapAfterReverse = finalSnapAfterReverse.copy(videoClips = mutableClips)
            }

            // Auto-analyze 2-pass video stabilization for clips updated via set_clip_stabilize
            if (spec.timelineOps.any { it.op == "set_clip_stabilize" } && finalSnapAfterReverse.videoClips.isNotEmpty()) {
                val stabClips = finalSnapAfterReverse.videoClips.toMutableList()
                for (i in stabClips.indices) {
                    val c = stabClips[i]
                    if (!c.isPhoto && c.stabilizeLevel != "off" && !VideoStabilizerEngine.isCurrentVersionTrack(c.stabilizeTrackPath)) {
                        _effectsApplyState.value = MakeEffectsUiState(
                            stage = EffectsApplyStage.LOADING,
                            progress = 0.92f,
                            statusLine = "AI Stabilizing Clip #${i + 1} (${c.stabilizeLevel})..."
                        )
                        val trackPath = VideoStabilizerEngine.analyzeClipTrajectory(appContext, c) {}
                        if (trackPath != null) stabClips[i] = c.copy(stabilizeTrackPath = trackPath)
                    }
                }
                finalSnapAfterReverse = finalSnapAfterReverse.copy(videoClips = stabClips)
            }

            // Build 18: Execute AI JSON Auto-Reframe & Motion Track timeline_ops
            val reframeOp = spec.timelineOps.lastOrNull { it.op == "auto_reframe" }
            if (reframeOp != null && finalSnapAfterReverse.videoClips.isNotEmpty()) {
                val ratio = reframeOp.reframeAspectRatio.ifBlank { "9:16" }
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.94f,
                    statusLine = "AI Auto-Reframing to $ratio..."
                )
                val reframeRes = MotionTrackingEngine.computeAutoReframeForTimeline(
                    context = appContext,
                    clips = finalSnapAfterReverse.videoClips,
                    targetAspectRatio = ratio,
                    smoothStrength = reframeOp.reframeSmooth
                )
                if (reframeRes != null) {
                    finalSnapAfterReverse = MotionTrackingEngine.applyAutoReframeToEditSnapshot(finalSnapAfterReverse, reframeRes)
                }
            }
            val trackOps = spec.timelineOps.filter { it.op == "motion_track" }
            for (tOp in trackOps) {
                val tType = tOp.trackTargetType.ifBlank {
                    when {
                        finalSnapAfterReverse.pipClips.isNotEmpty() -> "pip"
                        finalSnapAfterReverse.textClips.isNotEmpty() -> "text"
                        else -> "mask"
                    }
                }
                val (wStart, wEnd) = when (tType) {
                    "pip" -> finalSnapAfterReverse.pipClips.firstOrNull { it.id == tOp.trackTargetId || tOp.trackTargetId.isBlank() }
                        ?.let { it.startTimeMs to (it.startTimeMs + it.durationMs) } ?: (0L to newDur)
                    "text" -> finalSnapAfterReverse.textClips.firstOrNull { it.id == tOp.trackTargetId || tOp.trackTargetId.isBlank() }
                        ?.let { it.startMs to it.endMs() } ?: (0L to newDur)
                    else -> finalSnapAfterReverse.activeEffectsPlan?.maskLayers?.firstOrNull { it.id == tOp.trackTargetId || tOp.trackTargetId.isBlank() }
                        ?.let { it.startMs to (it.startMs + it.durationMs) } ?: (0L to newDur)
                }
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.96f,
                    statusLine = "AI Motion Tracking ${tType.uppercase()}..."
                )
                val propX = if (tType == "mask") AnimatableProperty.MASK_POS_X else AnimatableProperty.POS_X
                val propY = if (tType == "mask") AnimatableProperty.MASK_POS_Y else AnimatableProperty.POS_Y
                val tRes = MotionTrackingEngine.trackPointAcrossTimeline(
                    context = appContext,
                    clips = finalSnapAfterReverse.videoClips,
                    windowStartMs = wStart,
                    windowEndMs = wEnd,
                    seedTimeMs = if (tOp.atMs > 0L) tOp.atMs else wStart,
                    seedX = tOp.trackSeedX,
                    seedY = tOp.trackSeedY,
                    targetStartMs = wStart,
                    propX = propX,
                    propY = propY
                )
                if (tRes != null) {
                    finalSnapAfterReverse = MotionTrackingEngine.applyTrackToEditSnapshot(
                        snapshot = finalSnapAfterReverse,
                        targetType = tType,
                        targetId = tOp.trackTargetId,
                        trackResult = tRes
                    )
                }
            }

            val updatedProject = latestProject.copy(
                durationMs = newDur,
                editState = finalSnapAfterReverse,
                updatedAt = System.currentTimeMillis()
            )
            _activeProject.value = updatedProject
            syncProjectMediaWithVirtualStorage(updatedProject)
            scheduleDebouncedDraftSave(updatedProject)

            var finalProjectAfterBake = updatedProject
            var bakeSummaryTag: String? = null
            val runtimeWarnings = (ok.warnings + summary.warnings).toMutableList()

            val bakeSpec = spec.bakeAndReload
            if (bakeSpec.enabled) {
                if (bakeSpec.keepUndoSnapshot) {
                    preBakeSnapshot = updatedProject.editState
                    _canRevertBake.value = true
                }
                val allClips = updatedProject.effectiveVideoClips()
                val isClipRange = bakeSpec.scope == "clip_range" && allClips.isNotEmpty()
                val sliceStart = if (isClipRange) bakeSpec.startClipIndex.coerceIn(0, allClips.lastIndex) else 0
                val sliceEnd = if (isClipRange) {
                    (if (bakeSpec.endClipIndex < 0) allClips.lastIndex else bakeSpec.endClipIndex)
                        .coerceIn(sliceStart, allClips.lastIndex)
                } else {
                    (allClips.lastIndex).coerceAtLeast(0)
                }
                val isFullTimeline = !isClipRange || (sliceStart == 0 && sliceEnd == allClips.lastIndex)
                val targetClips = if (isClipRange) allClips.subList(sliceStart, sliceEnd + 1) else allClips
                val bakeProject = if (isFullTimeline) {
                    updatedProject
                } else {
                    val sliceDur = targetClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(500L)
                    updatedProject.copy(
                        durationMs = sliceDur,
                        editState = updatedProject.editState.copy(
                            videoClips = targetClips,
                            audioClips = if (bakeSpec.preserveAudioTracks && !bakeSpec.saveToGallery) emptyList() else updatedProject.editState.audioClips
                        )
                    )
                }

                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.94f,
                    statusLine = "Baking pre-comp MP4 (${bakeSpec.resolutionHeight}p ${bakeSpec.fps}fps)..."
                )

                val bakeOutcome = runCatching {
                    StudioExportEngine.bakeProjectToInternalMp4(
                        context = appContext,
                        project = bakeProject,
                        settings = ExportSettings(
                            format = ExportFormat.MP4_VIDEO,
                            resolutionHeight = bakeSpec.resolutionHeight,
                            fps = bakeSpec.fps
                        ),
                        saveToGallery = bakeSpec.saveToGallery,
                        onProgress = { p, msg ->
                            _effectsApplyState.value = MakeEffectsUiState(
                                stage = EffectsApplyStage.LOADING,
                                progress = (0.94f + p * 0.05f).coerceIn(0.94f, 0.99f),
                                statusLine = msg
                            )
                        }
                    )
                }

                val bakeRes = bakeOutcome.getOrNull()
                if (bakeRes != null) {
                    val bakedUriStr = Uri.fromFile(java.io.File(bakeRes.filePath)).toString()
                    val bakedClip = com.neurasamu.build.neura_dub.model.VideoClipItem(
                        id = "baked_${UUID.randomUUID().toString().take(8)}",
                        uriString = bakedUriStr,
                        proxyFilePath = bakeRes.filePath,
                        label = if (isFullTimeline) "Baked_${bakeRes.height}p" else "Baked_${sliceStart + 1}-${sliceEnd + 1}",
                        durationMs = bakeRes.durationMs.coerceAtLeast(500L),
                        width = bakeRes.width,
                        height = bakeRes.height,
                        isPhoto = false,
                        isMuted = bakeSpec.preserveAudioTracks
                    )
                    val replacedClips = if (isFullTimeline || allClips.isEmpty()) {
                        listOf(bakedClip)
                    } else {
                        allClips.subList(0, sliceStart) + bakedClip + allClips.subList(sliceEnd + 1, allClips.size)
                    }
                    val bakeInfo = com.neurasamu.build.neura_dub.model.BakedPrecompInfo(
                        filePath = bakeRes.filePath,
                        scope = if (isFullTimeline) "full_timeline" else "clip_range",
                        width = bakeRes.width,
                        height = bakeRes.height,
                        fps = bakeRes.fps,
                        durationMs = bakeRes.durationMs,
                        sourceClipCount = targetClips.size.coerceAtLeast(1),
                        galleryUri = bakeRes.galleryUriString,
                        bakedAtMs = System.currentTimeMillis()
                    )
                    var postBakeSnap = updatedProject.editState.copy(
                        videoClips = replacedClips,
                        audioClips = if (bakeSpec.preserveAudioTracks) updatedProject.editState.audioClips else emptyList(),
                        lastBakeInfo = bakeInfo
                    )
                    if (bakeSpec.clearAppliedFx) {
                        postBakeSnap = postBakeSnap.copy(
                            activeEffectsPlan = null,
                            activeEffectsName = null,
                            activeEffectsJson = "",
                            filterPresetId = "original",
                            brightness = 0f,
                            contrast = 1f,
                            warmth = 0f,
                            saturation = 1f,
                            highlight = 0f,
                            shadow = 0f,
                            vignette = 0f,
                            sharpness = 0f,
                            clarity = 0f,
                            hslHue = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                            hslSat = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                            hslLum = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
                            rotationDeg = 0,
                            flipHorizontal = false,
                            canvasZoom = 1f,
                            canvasPanX = 0f,
                            canvasPanY = 0f,
                            cropLeft = 0f,
                            cropTop = 0f,
                            cropRight = 1f,
                            cropBottom = 1f,
                            textClips = if (isFullTimeline) emptyList() else postBakeSnap.textClips,
                            pipClips = if (isFullTimeline) emptyList() else postBakeSnap.pipClips,
                            captionText = if (isFullTimeline) "" else postBakeSnap.captionText
                        )
                    }
                    _undoStack.value = (_undoStack.value + updatedProject.editState).takeLast(40)
                    val bakedVideoDur = replacedClips.sumOf { it.visibleDurationMs() }
                    val bakedAudioDur = postBakeSnap.audioClips.maxOfOrNull { it.endMs() } ?: 0L
                    val postBakeDur = maxOf(bakedVideoDur, bakedAudioDur, 500L)
                    finalProjectAfterBake = updatedProject.copy(
                        mediaUri = if (isFullTimeline) bakedUriStr else updatedProject.mediaUri,
                        durationMs = postBakeDur,
                        editState = postBakeSnap,
                        updatedAt = System.currentTimeMillis()
                    )
                    _activeProject.value = finalProjectAfterBake
                    scheduleDebouncedDraftSave(finalProjectAfterBake)
                    scheduleAudioCacheRebuild(finalProjectAfterBake)
                    bakeSummaryTag = "baked ${bakeRes.width}x${bakeRes.height}@${bakeRes.fps}fps"
                } else {
                    val errMsg = bakeOutcome.exceptionOrNull()?.message ?: "Unknown render error"
                    runtimeWarnings += "bake_and_reload failed (Stage 1 edits kept intact): $errMsg"
                }
            }

            if (bakeSummaryTag == null && (reverseIndices.isNotEmpty() || spec.audioFx.enabled || summary.appliedCuts > 0 || summary.appliedTimelineOps > 0 || summary.appliedAudioOps > 0 || spec.audioOps.isNotEmpty() || spec.speedRamps.isNotEmpty() || summary.addedSfxCount > 0 || spec.sfxLayers.isNotEmpty() || spec.audioAutomations.isNotEmpty())) {
                scheduleAudioCacheRebuild(finalProjectAfterBake)
            }

            val parts = mutableListOf<String>()
            if (summary.detectedBeatCount > 0) parts += "${summary.detectedBeatCount} beats"
            if (summary.appliedCanvasOps) parts += "canvas"
            if (summary.appliedTimelineOps > 0) parts += "${summary.appliedTimelineOps} ops"
            if (summary.appliedAudioOps > 0) parts += "${summary.appliedAudioOps} audio ops"
            if (summary.appliedCuts > 0) parts += "${summary.appliedCuts} cuts"
            if (summary.totalFxCount > 0) parts += "${summary.totalFxCount} FX"
            if (summary.addedSfxCount > 0) parts += "${summary.addedSfxCount} SFX"
            if (summary.addedTextCount > 0) parts += "${summary.addedTextCount} texts"
            if (bakeSummaryTag != null) parts += bakeSummaryTag
            val detail = if (parts.isNotEmpty()) " (${parts.joinToString(", ")})" else ""

            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.APPLIED,
                progress = 1f,
                statusLine = "Applied: ${spec.name}$detail",
                warnings = runtimeWarnings.distinct(),
                appliedPresetName = spec.name
            )
            showBanner(if (bakeSummaryTag != null) "Baked & Reloaded (${bakeSummaryTag})" else "Applied ${spec.name}")
        }
    }

    fun revertLastBake() {
        val current = _activeProject.value ?: return
        val snap = preBakeSnapshot ?: return
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)
        _redoStack.value = emptyList()
        val videoDur = snap.videoClips.sumOf { it.visibleDurationMs() }
        val audioDur = snap.audioClips.maxOfOrNull { it.endMs() } ?: 0L
        val restoredDur = maxOf(videoDur, audioDur, if (videoDur > 0L) 100L else current.durationMs)
        val restored = current.copy(
            durationMs = restoredDur,
            editState = snap,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = restored
        preBakeSnapshot = null
        _canRevertBake.value = false
        scheduleDebouncedDraftSave(restored)
        scheduleAudioCacheRebuild(restored)
        showBanner("Reverted baked pre-comp to pre-bake timeline")
    }

    fun resetMakeEffects() {
        val current = _activeProject.value ?: return
        val baseline = preMakeEffectsSnapshot
        val restored = if (baseline != null) {
            baseline
        } else {
            current.editState.copy(
                activeEffectsPlan = null,
                activeEffectsName = null,
                activeEffectsJson = "",
                filterPresetId = "original",
                brightness = 0f,
                contrast = 1f,
                warmth = 0f,
                saturation = 1f,
                highlight = 0f,
                shadow = 0f,
                vignette = 0f,
                sharpness = 0f,
                clarity = 0f
            )
        }
        _undoStack.value = (_undoStack.value + current.editState).takeLast(40)
        _redoStack.value = emptyList()
        val newDur = if (restored.videoClips.isNotEmpty()) {
            restored.videoClips.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        } else {
            current.durationMs
        }
        val updated = current.copy(
            durationMs = newDur,
            editState = restored,
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updated
        preMakeEffectsSnapshot = null
        _effectsApplyState.value = MakeEffectsUiState()
        scheduleDebouncedDraftSave(updated)
        scheduleAudioCacheRebuild(updated)
        showBanner("Effects reset to original")
    }

    fun saveEffectsPreset(name: String, jsonCode: String) {
        if (jsonCode.isBlank()) return
        viewModelScope.launch {
            val preset = SavedEffectsPreset(
                id = UUID.randomUUID().toString(),
                name = name.trim().take(32).ifBlank { "Custom Preset" },
                jsonCode = jsonCode
            )
            _savedEffectsPresets.value = effectsPresetRepository.savePreset(preset)
            showBanner("Saved preset: ${preset.name}")
        }
    }

    fun deleteEffectsPreset(id: String) {
        viewModelScope.launch {
            _savedEffectsPresets.value = effectsPresetRepository.deletePreset(id)
        }
    }

    fun setVideoClipSmoothSlowMo(enabled: Boolean) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        val targetId = _selectedVideoClipId.value ?: clips.firstOrNull()?.id
        val targetClip = clips.firstOrNull { it.id == targetId } ?: clips.firstOrNull()
        val updatedClips = clips.map { c ->
            if (targetId == null || c.id == targetId) {
                c.copy(
                    smoothSlowMo = enabled,
                    slowMoBakedPath = if (enabled) c.slowMoBakedPath else null,
                    slowMoBakedSpeed = if (enabled) c.slowMoBakedSpeed else 1.0f
                )
            } else c
        }
        val oldSnap = current.editState
        val newSnap = oldSnap.copy(
            videoClips = updatedClips,
            smoothSlowMoEnabled = enabled
        )
        _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
        _redoStack.value = emptyList()
        val updated = current.copy(editState = newSnap, updatedAt = System.currentTimeMillis())
        _activeProject.value = updated
        scheduleDebouncedDraftSave(updated)
        if (enabled && targetClip != null && !targetClip.isPhoto && targetClip.speed < 0.98f) {
            scheduleSmoothSlowMoBake(targetClip.id)
        } else {
            slowMoBakeJob?.cancel()
            showBanner(if (enabled) "Smooth Slow-Mo ON (set speed < 1.0x to bake)" else "Smooth Slow-Mo off")
        }
    }

    private fun scheduleSmoothSlowMoBake(clipId: String) {
        slowMoBakeJob?.cancel()
        slowMoBakeJob = viewModelScope.launch {
            delay(380L)
            val current = _activeProject.value ?: return@launch
            val target = current.effectiveVideoClips().firstOrNull { it.id == clipId } ?: return@launch
            if (target.isPhoto || !target.smoothSlowMo || target.speed >= 0.98f) return@launch
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.04f,
                statusLine = "Slow-Mo"
            )
            val result = SmoothSlowMoBakeEngine.bakeSmoothSlowMoMp4(appContext, target) { p ->
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = (0.04f + p * 0.94f).coerceIn(0.04f, 0.99f),
                    statusLine = "Slow-Mo"
                )
            }
            if (result != null) {
                val latest = _activeProject.value ?: return@launch
                val nextClips = latest.effectiveVideoClips().map { c ->
                    if (c.id == clipId && c.smoothSlowMo && kotlin.math.abs(c.speed - result.bakedSpeed) <= 0.02f) {
                        c.copy(slowMoBakedPath = result.outputPath, slowMoBakedSpeed = result.bakedSpeed)
                    } else c
                }
                val synced = latest.copy(
                    editState = latest.editState.copy(videoClips = nextClips),
                    updatedAt = System.currentTimeMillis()
                )
                _activeProject.value = synced
                scheduleDebouncedDraftSave(synced)
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner("Smooth Slow-Mo baked (${String.format("%.2fx", result.bakedSpeed)})")
            } else {
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner("Smooth Slow-Mo fallback active")
            }
        }
    }

    /**
     * Build 29: 10s-Chunked Background Cutout (Main Video & PiP).
     * Applies every 10s chunk immediately (10s -> 20s -> 30s -> 100%) while running in viewModelScope
     * and displaying live percentage in the Undo/Redo transport pill.
     */
    /**
     * Phase 1 Fix: Executes explicit static AI cutouts for PiPs (`pip_ops.has_cutout: true`)
     * and main timeline clips (`timeline_ops.op = "enable_cutout"`) without triggering animations.
     */
    private suspend fun applyPendingStaticCutouts(
        projectId: String,
        snapshot: EditSnapshot,
        pendingPipCutouts: List<Pair<String, String>>,
        pendingClipCutouts: List<Pair<Int, String>>
    ): EditSnapshot {
        if (pendingPipCutouts.isEmpty() && pendingClipCutouts.isEmpty()) return snapshot
        var nextSnap = snapshot

        if (pendingPipCutouts.isNotEmpty()) {
            val updatedPips = nextSnap.pipClips.toMutableList()
            for ((pipId, mode) in pendingPipCutouts) {
                val pIdx = updatedPips.indexOfFirst { it.id == pipId }
                if (pIdx < 0) continue
                val pip = updatedPips[pIdx]
                if (pip.uriString.isBlank()) continue
                val synthClip = VideoClipItem(
                    id = pip.id,
                    uriString = pip.uriString,
                    label = pip.label,
                    isPhoto = pip.isPhoto,
                    durationMs = pip.sourceDurationMs.coerceAtLeast(pip.durationMs),
                    speed = pip.speed
                )
                val outPath = SubjectCutoutEngine.extractCleanCutoutChunked(
                    context = appContext,
                    clip = synthClip,
                    startMs = pip.trimStartMs,
                    durationMs = pip.durationMs.coerceAtLeast(300L),
                    mode = mode,
                    cacheTag = "pip_${pip.id}_${System.currentTimeMillis()}",
                    maxDim = if (pip.isPhoto) 1600 else 640
                )
                if (!outPath.isNullOrBlank()) {
                    updatedPips[pIdx] = pip.copy(cutoutPath = outPath)
                }
            }
            nextSnap = nextSnap.copy(pipClips = updatedPips)
        }

        if (pendingClipCutouts.isNotEmpty() && nextSnap.videoClips.isNotEmpty()) {
            val clips = nextSnap.videoClips
            val basePlan = nextSnap.activeEffectsPlan ?: CompiledEffectsPlan(name = "Cutout")
            val nextCutouts = basePlan.cutoutReveals.toMutableList()
            for ((cIdx, mode) in pendingClipCutouts) {
                if (cIdx !in clips.indices) continue
                val clip = clips[cIdx]
                var clipStartMs = 0L
                for (i in 0 until cIdx) clipStartMs += clips[i].visibleDurationMs()
                val clipDurMs = clip.visibleDurationMs().coerceAtLeast(300L)
                val outPath = SubjectCutoutEngine.extractCleanCutoutChunked(
                    context = appContext,
                    clip = clip,
                    startMs = 0L,
                    durationMs = clipDurMs,
                    mode = mode,
                    cacheTag = "${projectId}_static_clip_${cIdx}_${System.currentTimeMillis()}",
                    maxDim = if (clip.isPhoto) 1800 else 640
                )
                if (!outPath.isNullOrBlank()) {
                    val revealStyle = if (mode == "background") "clean_background" else "clean_person"
                    val cutId = "static_cutout_clip_$cIdx"
                    nextCutouts.removeAll {
                        it.id == cutId || (it.clipIndex == cIdx && (it.revealStyle == "clean_person" || it.revealStyle == "clean_background"))
                    }
                    nextCutouts += EffectsCutoutRevealItem(
                        id = cutId,
                        startMs = clipStartMs,
                        durationMs = clipDurMs,
                        frameMs = 0L,
                        clipIndex = cIdx,
                        silhouetteDurationMs = 0L,
                        revealStyle = revealStyle,
                        startScale = 1f,
                        endScale = 1f,
                        offsetX = 0f,
                        offsetY = 0f,
                        cachedCutoutPath = outPath
                    )
                }
            }
            nextSnap = nextSnap.copy(activeEffectsPlan = basePlan.copy(cutoutReveals = nextCutouts))
        }

        return nextSnap
    }

    fun startChunkedCutout(clipIndex: Int, mode: String, pipClipId: String? = null) {
        val proj = _activeProject.value ?: return
        cutoutJob?.cancel()

        if (pipClipId != null) {
            val pip = proj.editState.pipClips.firstOrNull { it.id == pipClipId } ?: return
            val oldSnap = proj.editState
            _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
            _redoStack.value = emptyList()
            cutoutJob = viewModelScope.launch {
                _effectsApplyState.value = MakeEffectsUiState(
                    stage = EffectsApplyStage.LOADING,
                    progress = 0.03f,
                    statusLine = "PIP Cutout"
                )
                val synthClip = VideoClipItem(
                    id = pip.id,
                    uriString = pip.uriString,
                    label = pip.label,
                    isPhoto = pip.isPhoto,
                    durationMs = pip.sourceDurationMs.coerceAtLeast(pip.durationMs),
                    speed = pip.speed
                )
                val finalPath = SubjectCutoutEngine.extractCleanCutoutChunked(
                    context = appContext,
                    clip = synthClip,
                    startMs = pip.trimStartMs,
                    durationMs = pip.durationMs.coerceAtLeast(300L),
                    mode = mode,
                    cacheTag = "pip_${pip.id}_${System.currentTimeMillis()}",
                    maxDim = if (pip.isPhoto) 1600 else 720,
                    onProgress = { pct, _, _ ->
                        _effectsApplyState.value = MakeEffectsUiState(
                            stage = EffectsApplyStage.LOADING,
                            progress = pct.coerceIn(0.03f, 0.99f),
                            statusLine = "PIP Cutout"
                        )
                    },
                    onChunkReady = { seqPath, coveredMs, isFinal ->
                        val latest = _activeProject.value ?: return@extractCleanCutoutChunked
                        val nextSnap = latest.editState.copy(
                            pipClips = latest.editState.pipClips.map { pc ->
                                if (pc.id == pipClipId) pc.copy(cutoutPath = seqPath) else pc
                            }
                        )
                        val updated = latest.copy(editState = nextSnap, updatedAt = System.currentTimeMillis())
                        _activeProject.value = updated
                        if (isFinal) scheduleDebouncedDraftSave(updated)
                        else showBanner("PIP Cutout ready up to ${(coveredMs / 1000L).coerceAtLeast(1L)}s")
                    }
                )
                _effectsApplyState.value = MakeEffectsUiState()
                showBanner(if (finalPath != null) "PIP Cutout complete (100%)" else "Could not detect PIP subject")
            }
            return
        }

        val clips = proj.effectiveVideoClips()
        val safeIdx = clipIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
        val targetClip = clips.getOrNull(safeIdx) ?: return
        var clipStartGlobalMs = 0L
        for (i in 0 until safeIdx) clipStartGlobalMs += clips[i].visibleDurationMs()
        val clipVisDur = targetClip.visibleDurationMs().coerceAtLeast(300L)
        val clipTrimStartMs = if (targetClip.hasValidSlowMoBake()) 0L
            else (targetClip.trimStartRatio * targetClip.durationMs).toLong().coerceAtLeast(0L)
        val styleToken = if (mode == "person") "clean_person" else "clean_background"
        val cutId = "cut_${UUID.randomUUID().toString().take(8)}"

        val oldSnap = proj.editState
        _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
        _redoStack.value = emptyList()

        cutoutJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.03f,
                statusLine = "Cutout"
            )
            val finalPath = SubjectCutoutEngine.extractCleanCutoutChunked(
                context = appContext,
                clip = targetClip,
                startMs = clipTrimStartMs,
                durationMs = clipVisDur,
                mode = mode,
                cacheTag = "${proj.id}_${targetClip.id}_${System.currentTimeMillis()}",
                maxDim = if (targetClip.isPhoto) 2048 else 720,
                onProgress = { pct, _, _ ->
                    _effectsApplyState.value = MakeEffectsUiState(
                        stage = EffectsApplyStage.LOADING,
                        progress = pct.coerceIn(0.03f, 0.99f),
                        statusLine = "Cutout"
                    )
                },
                onChunkReady = { seqPath, coveredMs, isFinal ->
                    val latest = _activeProject.value ?: return@extractCleanCutoutChunked
                    val snap = latest.editState
                    val plan = snap.activeEffectsPlan ?: CompiledEffectsPlan(schemaVersion = 4, name = "Manual Edit")
                    val cut = EffectsCutoutRevealItem(
                        id = cutId,
                        startMs = clipStartGlobalMs,
                        durationMs = if (isFinal) clipVisDur else coveredMs.coerceIn(300L, clipVisDur),
                        frameMs = clipTrimStartMs,
                        clipIndex = safeIdx,
                        silhouetteDurationMs = 0L,
                        revealStyle = styleToken,
                        startScale = 1.0f,
                        endScale = 1.0f,
                        offsetX = 0f,
                        offsetY = 0f,
                        bgBlur = 0f,
                        glowColorHex = 0x00000000,
                        cachedCutoutPath = seqPath
                    )
                    val nonClean = plan.cutoutReveals.filterNot {
                        (it.revealStyle == "clean_person" || it.revealStyle == "clean_background") &&
                            it.clipIndex == safeIdx
                    }
                    val nextSnap = snap.copy(activeEffectsPlan = plan.copy(cutoutReveals = nonClean + cut))
                    val updated = latest.copy(editState = nextSnap, updatedAt = System.currentTimeMillis())
                    _activeProject.value = updated
                    if (isFinal) {
                        scheduleDebouncedDraftSave(updated)
                    } else {
                        showBanner("Cutout #${safeIdx + 1} ready: ${(coveredMs / 1000L).coerceAtLeast(1L)}s / ${(clipVisDur / 1000L).coerceAtLeast(1L)}s")
                    }
                }
            )
            _effectsApplyState.value = MakeEffectsUiState()
            showBanner(if (finalPath != null) "Cutout applied to Clip #${safeIdx + 1} (100%)" else "Could not detect subject clearly")
        }
    }

    /**
     * Build 31: Persistent viewModelScope Frame-by-Frame Video Body Effects Character Tracker.
     * Survives closing EffectsStudioSheet (✓ Done), tracks moving video characters at 12fps via
     * HW FastSequentialVideoDecoder + SelfieSegmenter raw-size mask across multi-clip timelines & PiPs.
     */
    fun startSubjectMaskExtraction(
        effectClipId: String,
        startMs: Long,
        durationMs: Long,
        pipClipId: String? = null
    ) {
        val proj = _activeProject.value ?: return
        subjectMaskJob?.cancel()

        val targetClips: List<VideoClipItem>
        val localStartMs: Long
        if (pipClipId != null) {
            val pip = proj.editState.pipClips.firstOrNull { it.id == pipClipId } ?: return
            targetClips = listOf(
                VideoClipItem(
                    id = pip.id,
                    uriString = pip.uriString,
                    label = pip.label,
                    isPhoto = pip.isPhoto,
                    durationMs = pip.sourceDurationMs.coerceAtLeast(pip.durationMs),
                    trimStartRatio = (pip.trimStartMs.toFloat() / pip.sourceDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 0.98f),
                    trimEndRatio = ((pip.trimStartMs + (pip.durationMs * pip.speed).toLong()).toFloat() / pip.sourceDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0.02f, 1f),
                    speed = pip.speed
                )
            )
            localStartMs = (startMs - pip.startTimeMs).coerceAtLeast(0L)
        } else {
            targetClips = proj.effectiveVideoClips()
            localStartMs = startMs.coerceAtLeast(0L)
        }
        if (targetClips.isEmpty()) return

        subjectMaskJob = viewModelScope.launch {
            _effectsApplyState.value = MakeEffectsUiState(
                stage = EffectsApplyStage.LOADING,
                progress = 0.04f,
                statusLine = "Body FX"
            )
            val finalPath = OfflineCharacterFxEngine.buildOfflineSubjectMaskTimelineChunked(
                context = appContext,
                clips = targetClips,
                startGlobalMs = localStartMs,
                durationMs = durationMs.coerceAtLeast(300L),
                tag = "${effectClipId}_${System.currentTimeMillis()}",
                onProgress = { pct ->
                    _effectsApplyState.value = MakeEffectsUiState(
                        stage = EffectsApplyStage.LOADING,
                        progress = pct.coerceIn(0.04f, 0.99f),
                        statusLine = "Body FX"
                    )
                },
                onChunkReady = { maskToken, isFinal ->
                    val latest = _activeProject.value ?: return@buildOfflineSubjectMaskTimelineChunked
                    val snap = latest.editState
                    val nextSnap = if (pipClipId != null) {
                        snap.copy(
                            pipClips = snap.pipClips.map { pc ->
                                if (pc.id != pipClipId) pc
                                else {
                                    val pPlan = pc.effectsPlan ?: return@map pc
                                    pc.copy(
                                        effectsPlan = pPlan.copy(
                                            visualEffects = pPlan.visualEffects.map { fx ->
                                                if (fx.id == effectClipId) fx.copy(subjectMaskPath = maskToken) else fx
                                            }
                                        )
                                    )
                                }
                            }
                        )
                    } else {
                        val plan = snap.activeEffectsPlan ?: return@buildOfflineSubjectMaskTimelineChunked
                        snap.copy(
                            activeEffectsPlan = plan.copy(
                                visualEffects = plan.visualEffects.map { fx ->
                                    if (fx.id == effectClipId) fx.copy(subjectMaskPath = maskToken) else fx
                                }
                            )
                        )
                    }
                    val updated = latest.copy(editState = nextSnap, updatedAt = System.currentTimeMillis())
                    _activeProject.value = updated
                    if (isFinal) scheduleDebouncedDraftSave(updated)
                }
            )
            _effectsApplyState.value = MakeEffectsUiState()
            if (finalPath != null) {
                showBanner("Body FX character tracking locked (100%)")
            }
        }
    }

    fun startBlankProject() {
        val projectTitle = "Untitled_Edit_${(100..999).random()}"
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = projectTitle,
            mode = ProjectMode.VIDEO,
            mediaUri = null,
            mediaLabel = "Blank Timeline",
            durationMs = 5_000L,
            isBlankCanvas = true,
            editState = EditSnapshot(videoClips = emptyList())
        )
        _activeProject.value = project
        clearSessionVirtualStorageAsync()
        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
        _selectedVideoClipId.value = null
        _isVideoClipSelected.value = false
        _selectedAudioClipId.value = null
        _currentTimeMs.value = 0L
        _isPlaying.value = false
        _isExportScreenOpen.value = false
        _dockLevel.value = DockLevel.ROOT
        _activeVideoTool.value = null
        _activeAudioTool.value = null
        _perfTelemetry.value = _perfTelemetry.value.copy(isProxyReady = true, proxyProgress = 1f)
        _isPlayerReady.value = true
        _exportSettings.value = _exportSettings.value.copy(format = ExportFormat.MP4_VIDEO)
        scheduleDebouncedDraftSave(project)
        showBanner("Blank timeline ready — tap + to add clips or open AI Edit")
    }

    fun startNewProjectWithMedia(items: List<DeviceMediaItem>) {
        if (items.isEmpty()) return
        val first = items.first()
        if (items.size == 1 && !first.isPhoto && !first.isVideo) {
            startNewProject(ProjectMode.AUDIO_ONLY, first.uri, first.title, first.durationMs, false)
            return
        }
        val clips = items.mapIndexed { idx, item ->
            MediaMetadataHelper.takePersistableReadPermission(appContext, item.uri)
            val isPhoto = item.isPhoto
            val durMs = if (isPhoto) {
                if (item.durationMs in 100L..600_000L) item.durationMs else 3_000L
            } else {
                item.durationMs.coerceAtLeast(500L)
            }
            VideoClipItem(
                id = UUID.randomUUID().toString(),
                uriString = item.uri.toString(),
                label = item.title.ifBlank { if (isPhoto) "Photo_${idx + 1}.jpg" else "Clip_${idx + 1}.mp4" },
                durationMs = durMs,
                width = item.width.coerceAtLeast(1),
                height = item.height.coerceAtLeast(1),
                isPhoto = isPhoto
            )
        }
        val totalDur = clips.sumOf { it.visibleDurationMs() }.coerceAtLeast(1_000L)
        val projectTitle = first.title.substringBeforeLast('.').ifBlank { "NeuraDub Edit" }
        val project = StudioProject(
            id = UUID.randomUUID().toString(),
            title = projectTitle,
            mode = ProjectMode.VIDEO,
            mediaUri = first.uri.toString(),
            durationMs = totalDur,
            editState = EditSnapshot(videoClips = clips)
        )
        _activeProject.value = project
        syncProjectMediaWithVirtualStorage(project, resetSessionFirst = true)
        _undoStack.value = emptyList()
        _redoStack.value = emptyList()
        _selectedVideoClipId.value = clips.firstOrNull()?.id
        _isVideoClipSelected.value = true
        _selectedAudioClipId.value = null
        _currentTimeMs.value = 0L
        _isPlaying.value = false
        _isExportScreenOpen.value = false
        _dockLevel.value = DockLevel.VIDEO_TOOLS
        _activeVideoTool.value = null
        _activeAudioTool.value = null
        scheduleDebouncedDraftSave(project)

        _exportSettings.value = _exportSettings.value.copy(format = ExportFormat.MP4_VIDEO)
        val videoClipsOnly = clips.filter { !it.isPhoto && !it.uriString.isNullOrBlank() }
        if (videoClipsOnly.isEmpty()) {
            _perfTelemetry.value = _perfTelemetry.value.copy(isProxyReady = true, proxyProgress = 1f)
            _isPlayerReady.value = true
            scheduleAudioCacheRebuild(project, debounceMs = 0L)
        } else {
            videoClipsOnly.forEach { vc ->
                vc.uriString?.let { u -> prepareProxyAndAudioCacheForClip(vc.id, Uri.parse(u)) }
            }
        }
        val pCount = clips.count { it.isPhoto }
        val vCount = clips.count { !it.isPhoto }
        showBanner("Loaded ${clips.size} clip(s): ${vCount}V / ${pCount}P")
    }

    fun appendMultipleMediaClips(items: List<DeviceMediaItem>) {
        val current = _activeProject.value ?: return
        if (items.isEmpty()) return
        val newClips = items.mapIndexed { idx, item ->
            MediaMetadataHelper.takePersistableReadPermission(appContext, item.uri)
            val isPhoto = item.isPhoto
            val durMs = if (isPhoto) {
                if (item.durationMs in 100L..600_000L) item.durationMs else 3_000L
            } else {
                item.durationMs.coerceAtLeast(500L)
            }
            VideoClipItem(
                id = UUID.randomUUID().toString(),
                uriString = item.uri.toString(),
                label = item.title.ifBlank { if (isPhoto) "Photo_${idx + 1}.jpg" else "Joined_${idx + 1}.mp4" },
                durationMs = durMs,
                width = item.width.coerceAtLeast(1),
                height = item.height.coerceAtLeast(1),
                isPhoto = isPhoto
            )
        }
        val existing = current.effectiveVideoClips()
        val updatedList = existing + newClips
        val newTotalDur = updatedList.sumOf { it.visibleDurationMs() }.coerceAtLeast(1_000L)
        updateEdit { it.copy(videoClips = updatedList) }
        _selectedVideoClipId.value = newClips.first().id
        _isVideoClipSelected.value = true
        _activeProject.value = _activeProject.value?.copy(
            durationMs = newTotalDur,
            isBlankCanvas = false,
            mediaUri = current.mediaUri ?: newClips.first().uriString
        )
        newClips.filter { !it.isPhoto && !it.uriString.isNullOrBlank() }.forEach { vc ->
            vc.uriString?.let { u -> prepareProxyAndAudioCacheForClip(vc.id, Uri.parse(u)) }
        }
        showBanner("Added ${newClips.size} clip(s) to timeline")
    }

    private fun isPhotoSource(uri: Uri?, label: String?): Boolean {
        if (uri != null) {
            val mime = try { appContext.contentResolver.getType(uri) } catch (_: Exception) { null }
            if (mime != null && mime.startsWith("image/", ignoreCase = true)) return true
        }
        val low = (label ?: uri?.toString() ?: "").lowercase()
        return low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") ||
            low.endsWith(".webp") || low.endsWith(".heic") || low.endsWith(".bmp")
    }

    fun liveResizePhotoClip(clipId: String, newDurationMs: Long) {
        val current = _activeProject.value ?: return
        val clamped = newDurationMs.coerceIn(100L, 86_400_000L)
        val clips = current.effectiveVideoClips()
        var changed = false
        val updated = clips.map { c ->
            val treatAsPhoto = c.isPhoto || isPhotoSource(c.uriString?.let { Uri.parse(it) }, c.label)
            if (c.id == clipId && treatAsPhoto) {
                changed = true
                c.copy(
                    durationMs = clamped,
                    trimStartRatio = 0f,
                    trimEndRatio = 1f,
                    sourceMinRatio = 0f,
                    sourceMaxRatio = 1f,
                    isPhoto = true
                )
            } else c
        }
        if (!changed) return
        val newTotalDur = updated.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        val updatedProj = current.copy(
            durationMs = newTotalDur,
            editState = current.editState.copy(videoClips = updated),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updatedProj
        if (_currentTimeMs.value > newTotalDur) {
            _currentTimeMs.value = newTotalDur
        }
        scheduleDebouncedDraftSave(updatedProj)
        scheduleAudioCacheRebuild(updatedProj)
    }

    fun setPhotoClipDuration(durationMs: Long) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.isEmpty()) return

        val selected = clips.find { it.id == _selectedVideoClipId.value }
        val targetClip = selected ?: run {
            val playhead = _currentTimeMs.value
            var acc = 0L
            var underHead: VideoClipItem? = null
            for (c in clips) {
                val vis = c.visibleDurationMs()
                if (playhead in acc..(acc + vis)) {
                    underHead = c
                    break
                }
                acc += vis
            }
            underHead ?: clips.firstOrNull()
        } ?: return

        _selectedVideoClipId.value = targetClip.id
        _isVideoClipSelected.value = true

        val treatAsPhoto = targetClip.isPhoto || isPhotoSource(targetClip.uriString?.let { Uri.parse(it) }, targetClip.label)
        if (treatAsPhoto) {
            liveResizePhotoClip(targetClip.id, durationMs.coerceIn(100L, 86_400_000L))
            return
        }

        // Video clip non-destructive duration control:
        // Can trim down to 0.1s AND expand/restore all the way back to full available clip source length (e.g. 27s -> 22s -> 25s -> 27s)!
        val maxSpan = (targetClip.sourceMaxRatio - targetClip.sourceMinRatio).coerceIn(0.005f, 1.0f)
        val spd = targetClip.speed.coerceIn(0.1f, 4.0f)
        val srcDurMs = targetClip.durationMs.coerceAtLeast(100L)
        val maxAvailableMs = ((srcDurMs.toDouble() * maxSpan.toDouble()) / spd.toDouble())
            .roundToLong()
            .coerceAtLeast(100L)
        val clampedVideoMs = durationMs.coerceIn(100L, maxAvailableMs)
        val desiredSpanRatio = ((clampedVideoMs.toDouble() * spd.toDouble()) / srcDurMs.toDouble())
            .toFloat()
            .coerceIn(0.005f, maxSpan)

        var newStart = targetClip.trimStartRatio.coerceIn(targetClip.sourceMinRatio, targetClip.sourceMaxRatio)
        var newEnd = newStart + desiredSpanRatio
        if (newEnd > targetClip.sourceMaxRatio) {
            newEnd = targetClip.sourceMaxRatio
            newStart = (newEnd - desiredSpanRatio).coerceAtLeast(targetClip.sourceMinRatio)
        }

        val updated = clips.map { c ->
            if (c.id == targetClip.id) {
                c.copy(
                    trimStartRatio = newStart.coerceIn(c.sourceMinRatio, c.sourceMaxRatio),
                    trimEndRatio = newEnd.coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                )
            } else c
        }
        val newTotalDur = updated.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        val updatedProj = current.copy(
            durationMs = newTotalDur,
            editState = current.editState.copy(videoClips = updated),
            updatedAt = System.currentTimeMillis()
        )
        _activeProject.value = updatedProj
        if (_currentTimeMs.value > newTotalDur) {
            _currentTimeMs.value = newTotalDur
        }
        scheduleDebouncedDraftSave(updatedProj)
        scheduleAudioCacheRebuild(updatedProj)
    }

    fun applyDurationToAllPhotos(durationMs: Long) {
        val current = _activeProject.value ?: return
        val clamped = durationMs.coerceIn(100L, 86_400_000L)
        val clips = current.effectiveVideoClips()
        var photoCount = 0
        val updated = clips.map { c ->
            if (c.isPhoto || isPhotoSource(c.uriString?.let { Uri.parse(it) }, c.label)) {
                photoCount++
                c.copy(
                    durationMs = clamped,
                    trimStartRatio = 0f,
                    trimEndRatio = 1f,
                    sourceMinRatio = 0f,
                    sourceMaxRatio = 1f
                )
            } else c
        }
        if (photoCount == 0) {
            showBanner("No photos on timeline to update")
            return
        }
        val newTotalDur = updated.sumOf { it.visibleDurationMs() }.coerceAtLeast(100L)
        val oldSnap = current.editState
        _undoStack.value = (_undoStack.value + oldSnap).takeLast(40)
        _redoStack.value = emptyList()
        val newSnap = oldSnap.copy(videoClips = updated)
        val updatedProj = current.copy(durationMs = newTotalDur, editState = newSnap, updatedAt = System.currentTimeMillis())
        _activeProject.value = updatedProj
        scheduleDebouncedDraftSave(updatedProj)
        val secStr = String.format(java.util.Locale.US, "%.1fs", clamped / 1000f)
        showBanner("Applied $secStr to all $photoCount photo(s)")
    }

    fun setClipTransition(clipIndex: Int, type: String, durationMs: Long) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clipIndex !in 0 until clips.lastIndex) return
        val cleanType = type.trim().lowercase().ifBlank { "none" }
        val safeDur = durationMs.coerceIn(120L, 1500L)
        val customJson = com.neurasamu.build.neura_dub.media.CustomTransitionEngine.getSavedJsonByType(appContext, cleanType)
        val updated = clips.mapIndexed { idx, c ->
            if (idx == clipIndex) c.copy(
                transitionOutType = cleanType,
                transitionOutDurationMs = safeDur,
                transitionOutCustomJson = customJson
            ) else c
        }
        updateEdit { it.copy(videoClips = updated) }
    }

    fun applyTransitionToAllClips(type: String, durationMs: Long) {
        val current = _activeProject.value ?: return
        val clips = current.effectiveVideoClips()
        if (clips.size < 2) return
        val cleanType = type.trim().lowercase().ifBlank { "none" }
        val safeDur = durationMs.coerceIn(120L, 1500L)
        val customJson = com.neurasamu.build.neura_dub.media.CustomTransitionEngine.getSavedJsonByType(appContext, cleanType)
        val updated = clips.mapIndexed { idx, c ->
            if (idx < clips.lastIndex) c.copy(
                transitionOutType = cleanType,
                transitionOutDurationMs = safeDur,
                transitionOutCustomJson = customJson
            ) else c
        }
        updateEdit { it.copy(videoClips = updated) }
        showBanner("Applied transition to all ${clips.lastIndex} cut(s)")
    }

    fun extractAudioFromExternalVideoUri(videoUri: Uri) {
        val current = _activeProject.value ?: return
        _showAddMusicSheet.value = false
        showBanner("Extracting clean audio from video...")
        viewModelScope.launch(Dispatchers.IO) {
            val outDir = File(appContext.cacheDir, "extracted_video_audio").apply { mkdirs() }
            val outWavFile = File(outDir, "ext_audio_${System.currentTimeMillis()}.wav")
            var extractedDurMs = 0L
            var waveformPeaks: List<Float> = MediaMetadataHelper.generateDefaultWaveformPeaks(1)
            var success = false

            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(appContext, videoUri, null)
                var audioTrackIdx = -1
                var audioFmt: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        audioFmt = fmt
                        break
                    }
                }

                if (audioTrackIdx >= 0 && audioFmt != null) {
                    extractor.selectTrack(audioTrackIdx)
                    val mime = audioFmt.getString(MediaFormat.KEY_MIME) ?: "audio/mp4a-latm"
                    var srcRate = if (audioFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        audioFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                    } else 48_000
                    var srcCh = if (audioFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        audioFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                    } else 2
                    var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

                    decoder = MediaCodec.createDecoderByType(mime)
                    decoder.configure(audioFmt, null, null, 0)
                    decoder.start()

                    val pcmOut = ByteArrayOutputStream()
                    val bufInfo = MediaCodec.BufferInfo()
                    var inputDone = false
                    var outputDone = false
                    var cycles = 0
                    val maxDurationUs = 180_000_000L // cap at 3 minutes for fast safe memory

                    while (!outputDone && cycles < 45_000) {
                        cycles++
                        if (!inputDone) {
                            val inIdx = decoder.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)
                                if (inBuf != null) {
                                    val sz = extractor.readSampleData(inBuf, 0)
                                    val pts = extractor.sampleTime
                                    if (sz < 0 || pts > maxDurationUs) {
                                        decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        inputDone = true
                                    } else {
                                        decoder.queueInputBuffer(inIdx, 0, sz, pts.coerceAtLeast(0L), 0)
                                        extractor.advance()
                                    }
                                }
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(bufInfo, 10_000L)
                        if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val outFmt = decoder.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        } else if (outIdx >= 0) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && bufInfo.size > 0) {
                                val chunk = ByteArray(bufInfo.size)
                                outBuf.position(bufInfo.offset)
                                outBuf.limit(bufInfo.offset + bufInfo.size)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }

                    val rawBytes = pcmOut.toByteArray()
                    val isFloatPcm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
                    val bytesPerSample = if (isFloatPcm) 4 else 2
                    val totalSrcFrames = rawBytes.size / (bytesPerSample * srcCh)

                    if (totalSrcFrames > 64) {
                        val targetRate = 48_000
                        val targetCh = 2
                        val step = srcRate.toDouble() / targetRate.toDouble()
                        val outFrames = (totalSrcFrames / step).toInt().coerceAtLeast(1)
                        val outPcmBytes = ByteArray(outFrames * targetCh * 2)

                        // Compute 120 clean waveform bars while resampling
                        val peakBins = 120
                        val peaksArr = FloatArray(peakBins)
                        val framesPerBin = (outFrames / peakBins).coerceAtLeast(1)

                        val floatBuf = if (isFloatPcm) {
                            ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                        } else null

                        fun readSample(frameIdx: Int, ch: Int): Float {
                            val clampedF = frameIdx.coerceIn(0, totalSrcFrames - 1)
                            val clampedC = ch.coerceIn(0, srcCh - 1)
                            return if (floatBuf != null) {
                                floatBuf.get(clampedF * srcCh + clampedC).coerceIn(-1f, 1f)
                            } else {
                                val bytePos = (clampedF * srcCh + clampedC) * 2
                                val lo = rawBytes[bytePos].toInt() and 0xFF
                                val hi = rawBytes[bytePos + 1].toInt()
                                (((hi shl 8) or lo).toShort().toFloat() / 32768f).coerceIn(-1f, 1f)
                            }
                        }

                        var outByteIdx = 0
                        for (i in 0 until outFrames) {
                            val srcPos = i * step
                            val idx0 = srcPos.toInt().coerceIn(0, totalSrcFrames - 1)
                            val idx1 = (idx0 + 1).coerceIn(0, totalSrcFrames - 1)
                            val frac = (srcPos - idx0).toFloat()

                            val l = readSample(idx0, 0) * (1f - frac) + readSample(idx1, 0) * frac
                            val r = if (srcCh > 1) {
                                readSample(idx0, 1) * (1f - frac) + readSample(idx1, 1) * frac
                            } else l

                            val bin = (i / framesPerBin).coerceIn(0, peakBins - 1)
                            val amp = kotlin.math.max(kotlin.math.abs(l), kotlin.math.abs(r))
                            if (amp > peaksArr[bin]) peaksArr[bin] = amp

                            val sL = (l * 32767f).toInt().coerceIn(-32768, 32767)
                            val sR = (r * 32767f).toInt().coerceIn(-32768, 32767)
                            outPcmBytes[outByteIdx++] = (sL and 0xFF).toByte()
                            outPcmBytes[outByteIdx++] = ((sL shr 8) and 0xFF).toByte()
                            outPcmBytes[outByteIdx++] = (sR and 0xFF).toByte()
                            outPcmBytes[outByteIdx++] = ((sR shr 8) and 0xFF).toByte()
                        }

                        // Write standard 44-byte RIFF/WAVE header + 48kHz Stereo 16-bit PCM data
                        val dataSize = outPcmBytes.size
                        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                            put("RIFF".toByteArray(Charsets.US_ASCII))
                            putInt(36 + dataSize)
                            put("WAVE".toByteArray(Charsets.US_ASCII))
                            put("fmt ".toByteArray(Charsets.US_ASCII))
                            putInt(16)
                            putShort(1) // PCM
                            putShort(targetCh.toShort())
                            putInt(targetRate)
                            putInt(targetRate * targetCh * 2)
                            putShort((targetCh * 2).toShort())
                            putShort(16)
                            put("data".toByteArray(Charsets.US_ASCII))
                            putInt(dataSize)
                        }.array()

                        FileOutputStream(outWavFile).use { fos ->
                            fos.write(header)
                            fos.write(outPcmBytes)
                        }
                        extractedDurMs = ((outFrames.toLong() * 1000L) / targetRate).coerceAtLeast(500L)
                        waveformPeaks = peaksArr.map { it.coerceIn(0.08f, 1.0f) }
                        success = outWavFile.exists() && outWavFile.length() > 1024L
                    }
                }
            } catch (_: Exception) {
                success = false
            } finally {
                try { decoder?.stop() } catch (_: Exception) {}
                try { decoder?.release() } catch (_: Exception) {}
                try { extractor.release() } catch (_: Exception) {}
            }

            withContext(Dispatchers.Main) {
                if (!success) {
                    showBanner("No readable audio track found in selected video")
                    return@withContext
                }
                val title = MediaMetadataHelper.extractMediaInfo(
                    context = appContext,
                    uri = videoUri,
                    fallbackName = "Extracted_Audio",
                    fallbackDurationMs = extractedDurMs.coerceAtLeast(1000L)
                ).first.substringBeforeLast('.').ifBlank { "Extracted Audio" }
                val durMs = extractedDurMs.coerceAtLeast(1000L)
                val latest = _activeProject.value ?: return@withContext
                val startAtMs = _currentTimeMs.value.coerceAtLeast(0L)
                val freeLane = findFirstFreeAudioLane(latest.editState.audioClips, startAtMs, durMs)
                val newAudioClip = AudioClipItem(
                    id = UUID.randomUUID().toString(),
                    kind = ClipKind.MUSIC,
                    title = "$title (Audio)",
                    sourcePathOrUri = outWavFile.absolutePath,
                    isUri = false,
                    startMs = startAtMs,
                    durationMs = durMs,
                    laneIndex = freeLane,
                    enhanceEngineEnabled = false,
                    waveformPeaks = waveformPeaks
                )
                updateEdit { snap ->
                    snap.copy(audioClips = snap.audioClips + newAudioClip)
                }
                _activeProject.value?.let { scheduleAudioCacheRebuild(it) }
                _selectedAudioClipId.value = newAudioClip.id
                _dockLevel.value = DockLevel.AUDIO_TOOLS
                showBanner("Clean audio extracted: ${newAudioClip.title}")
            }
        }
    }
}
