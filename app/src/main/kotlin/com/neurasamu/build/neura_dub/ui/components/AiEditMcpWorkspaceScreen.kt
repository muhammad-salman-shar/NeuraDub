package com.neurasamu.build.neura_dub.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.MasterAudioMixerEngine
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState
import com.neurasamu.build.neura_dub.model.McpAgentUiState
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

private enum class McpSubView {
    CHAT,
    STORAGE_MANAGE,
    STORAGE_ATTACH_PICKER,
    API_SETTINGS
}

@Composable
fun AiEditMcpWorkspaceScreen(
    activeProject: StudioProject?,
    activeClipIndex: Int,
    isPlaying: Boolean,
    canUndo: Boolean,
    currentTimeMsState: StateFlow<Long>,
    playbackController: VideoPlaybackController,
    masterAudioEngine: MasterAudioMixerEngine,
    statusBanner: String?,
    virtualStorageItems: List<VirtualStorageItem>,
    aiProviderState: AiProviderUiState,
    mcpAgentState: McpAgentUiState,
    onTogglePlay: () -> Unit,
    onSeekMs: (Long) -> Unit = {},
    onUndo: () -> Unit,
    onPlayerReadyChanged: (Boolean) -> Unit,
    onPerfTelemetryTick: (Long?, Long?, Int, Int, Float, Long) -> Unit,
    onClipMetadataResolved: (String, Long, Int, Int) -> Unit,
    onAdvanceToClipIndex: (Int) -> Unit,
    onFrameTimeUpdate: (Long) -> Unit,
    onMediaPlaybackCompleted: () -> Unit,
    onMediaPlayerError: (String) -> Unit,
    onLoadMyFolderIntoPreview: () -> Unit,
    onOpenFullEditor: () -> Unit,
    onImportVirtualStorageMedia: (VirtualFolder, List<DeviceMediaItem>) -> Unit,
    onImportVirtualStorageUris: (VirtualFolder, List<Uri>) -> Unit,
    onRemoveVirtualStorageItem: (String) -> Unit,
    onRenameVirtualStorageItem: (String, String) -> Unit = { _, _ -> },
    onClearVirtualStorageFolder: (VirtualFolder, VirtualMediaKind?) -> Unit,
    onSaveAndDiscoverAiProvider: (String?, String, AiProviderType, String, String) -> Unit,
    onSelectAiProviderProfile: (String) -> Unit,
    onDeleteAiProviderProfile: (String) -> Unit,
    onSelectAiModel: (String) -> Unit,
    onCycleTokenMode: () -> Unit = {},
    onSendMcpMessage: (String, List<String>) -> Unit,
    onStopMcpAgent: () -> Unit,
    onClearMcpChat: () -> Unit,
    onBack: () -> Unit
) {
    var subView by remember { mutableStateOf(McpSubView.CHAT) }
    var showModelMenu by remember { mutableStateOf(false) }
    val hasActiveClips = activeProject != null && activeProject.effectiveVideoClips().isNotEmpty()
    var isPreviewExpanded by remember(hasActiveClips) { mutableStateOf(hasActiveClips) }
    var attachedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val currentTimeMs by currentTimeMsState.collectAsState()

    val attachedItems = remember(attachedIds, virtualStorageItems) {
        attachedIds.mapNotNull { id -> virtualStorageItems.firstOrNull { it.id == id } }
    }

    BackHandler {
        when {
            showModelMenu -> showModelMenu = false
            subView != McpSubView.CHAT -> subView = McpSubView.CHAT
            else -> onBack()
        }
    }

    when (subView) {
        McpSubView.STORAGE_MANAGE -> {
            VirtualStorageWorkspaceScreen(
                items = virtualStorageItems,
                onImportDeviceMedia = onImportVirtualStorageMedia,
                onImportDocumentUris = onImportVirtualStorageUris,
                onRemoveItem = onRemoveVirtualStorageItem,
                onRenameItem = onRenameVirtualStorageItem,
                onClearFolder = onClearVirtualStorageFolder,
                aiProviderState = aiProviderState,
                onSaveAndDiscoverAiProvider = onSaveAndDiscoverAiProvider,
                onSelectAiProviderProfile = onSelectAiProviderProfile,
                onDeleteAiProviderProfile = onDeleteAiProviderProfile,
                onSelectAiModel = onSelectAiModel,
                selectionMode = false,
                onBack = { subView = McpSubView.CHAT }
            )
            return
        }
        McpSubView.STORAGE_ATTACH_PICKER -> {
            VirtualStorageWorkspaceScreen(
                items = virtualStorageItems,
                onImportDeviceMedia = onImportVirtualStorageMedia,
                onImportDocumentUris = onImportVirtualStorageUris,
                onRemoveItem = onRemoveVirtualStorageItem,
                onRenameItem = onRenameVirtualStorageItem,
                onClearFolder = onClearVirtualStorageFolder,
                selectionMode = true,
                initialSelectedIds = attachedIds.toSet(),
                onConfirmSelection = { chosen ->
                    attachedIds = chosen.map { it.id }
                    subView = McpSubView.CHAT
                },
                onBack = { subView = McpSubView.CHAT }
            )
            return
        }
        McpSubView.API_SETTINGS -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioBorder, CircleShape)
                            .clickable { subView = McpSubView.CHAT },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = StudioIcons.BackArrow,
                            contentDescription = "Back",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Models & API Settings",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "OpenRouter · Gemini · Anthropic · SaMu Lab Local",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                AiProviderConfigPanel(
                    state = aiProviderState,
                    onSaveAndDiscover = onSaveAndDiscoverAiProvider,
                    onSelectProfile = onSelectAiProviderProfile,
                    onDeleteProfile = onDeleteAiProviderProfile,
                    onSelectModel = { modelId ->
                        onSelectAiModel(modelId)
                        subView = McpSubView.CHAT
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
            return
        }
        McpSubView.CHAT -> Unit
    }

    val activeProfile = aiProviderState.activeProfile
    val activeModelShort = activeProfile?.selectedModelId
        ?.substringAfterLast('/')
        ?.take(22)
        ?.ifBlank { null }
        ?: "Select Model"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0C10))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF161922))
                    .border(1.dp, StudioBorder, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.BackArrow,
                    contentDescription = "Back",
                    tint = TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF161922))
                        .border(
                            1.dp,
                            if (activeProfile?.selectedModelId.isNullOrBlank()) StudioAmber.copy(alpha = 0.55f) else StudioBorder,
                            RoundedCornerShape(18.dp)
                        )
                        .clickable { showModelMenu = true }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (!activeProfile?.selectedModelId.isNullOrBlank()) StudioGreen else StudioAmber)
                    )
                    Text(
                        text = activeModelShort,
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 155.dp)
                    )
                    Icon(
                        imageVector = StudioIcons.ChevronDown,
                        contentDescription = "Switch Model",
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }

                DropdownMenu(
                    expanded = showModelMenu,
                    onDismissRequest = { showModelMenu = false },
                    modifier = Modifier.background(StudioSurfaceElevated)
                ) {
                    val models = aiProviderState.discoveredModels.take(8)
                    if (models.isNotEmpty()) {
                        models.forEach { m ->
                            val isSel = m.id == activeProfile?.selectedModelId
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = (if (isSel) "● " else "") + m.id.substringAfterLast('/'),
                                        color = if (isSel) StudioCyan else TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    showModelMenu = false
                                    onSelectAiModel(m.id)
                                }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(StudioBorder)
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Configure API / SaMu Lab Local...",
                                color = StudioCyan,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        onClick = {
                            showModelMenu = false
                            subView = McpSubView.API_SETTINGS
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Manage Virtual Storage (${virtualStorageItems.size})",
                                color = TextPrimary,
                                fontSize = 12.5.sp
                            )
                        },
                        onClick = {
                            showModelMenu = false
                            subView = McpSubView.STORAGE_MANAGE
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isPreviewExpanded) StudioCyan.copy(alpha = 0.16f) else Color(0xFF161922))
                    .border(
                        1.dp,
                        if (isPreviewExpanded) StudioCyan else StudioBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { isPreviewExpanded = !isPreviewExpanded }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isPreviewExpanded) "Hide" else "Preview",
                    color = if (isPreviewExpanded) StudioCyan else TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (mcpAgentState.messages.isNotEmpty() && !mcpAgentState.isRunning) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF161922))
                        .border(1.dp, StudioBorder, CircleShape)
                        .clickable(onClick = onClearMcpChat),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.ResetArrow,
                        contentDescription = "New Chat",
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        if (statusBanner != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(StudioGreen.copy(alpha = 0.14f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusBanner,
                    color = StudioGreen,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(visible = isPreviewExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0E1016))
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                if (activeProject != null && activeProject.effectiveVideoClips().isNotEmpty()) {
                    val clips = activeProject.effectiveVideoClips()
                    val totalDurMs = activeProject.effectiveTotalDurationMs().coerceAtLeast(1000L)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        StudioVideoSurfacePlayer(
                            clips = clips,
                            activeClipIndex = activeClipIndex,
                            totalProjectDurationMs = totalDurMs,
                            canvasAspectRatio = activeProject.resolvedCanvasAspectRatio(),
                            editState = activeProject.editState,
                            isPlaying = isPlaying,
                            isProxyReady = true,
                            currentTimeMsState = currentTimeMsState,
                            playbackController = playbackController,
                            masterAudioEngine = masterAudioEngine,
                            getCurrentGlobalTimeMs = { currentTimeMsState.value },
                            onPlayerReadyChanged = onPlayerReadyChanged,
                            onPerfTelemetryTick = onPerfTelemetryTick,
                            onClipMetadataResolved = onClipMetadataResolved,
                            onCanvasGestureTransform = { _, _, _ -> },
                            onAdvanceToClipIndex = onAdvanceToClipIndex,
                            onFrameTimeUpdate = onFrameTimeUpdate,
                            onPlaybackCompleted = onMediaPlaybackCompleted,
                            onPlayerError = onMediaPlayerError,
                            modifier = Modifier.fillMaxSize()
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC0A0D14))
                                .border(1.dp, if (mcpAgentState.isRunning) StudioCyan else StudioBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (mcpAgentState.isRunning) StudioCyan else StudioGreen)
                            )
                            Text(
                                text = if (mcpAgentState.isRunning) {
                                    mcpAgentState.activeStepStatus.ifBlank { "AI Editing..." }
                                } else {
                                    "${activeProject.editState.aspectRatio} · ${clips.size} clips"
                                },
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF131620))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(StudioCyan)
                                .clickable(onClick = onTogglePlay),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) StudioIcons.Pause else StudioIcons.Play,
                                contentDescription = "Play/Pause",
                                tint = Color(0xFF07090D),
                                modifier = Modifier.size(14.dp)
                            )
                        }

                        Slider(
                            value = (currentTimeMs.toFloat() / totalDurMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                onSeekMs((frac * totalDurMs).toLong().coerceIn(0L, totalDurMs))
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = StudioCyan,
                                activeTrackColor = StudioCyan,
                                inactiveTrackColor = Color(0xFF2B3040)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                        )

                        Text(
                            text = "${formatShortTime(currentTimeMs)}/${formatShortTime(totalDurMs)}",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )

                        if (canUndo) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(StudioSurfaceElevated)
                                    .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                                    .clickable(onClick = onUndo),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = StudioIcons.Undo,
                                    contentDescription = "Undo",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioViolet.copy(alpha = 0.2f))
                                .border(1.dp, StudioViolet.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenFullEditor)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Editor",
                                color = StudioViolet,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "No clips on timeline yet",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Attach clips with + or load from Virtual Storage",
                                color = TextSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioCyan)
                                .clickable(onClick = onLoadMyFolderIntoPreview)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Load Storage",
                                color = Color(0xFF07090D),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        McpChatPanel(
            mcpState = mcpAgentState,
            providerState = aiProviderState,
            virtualStorageItems = virtualStorageItems,
            attachedItems = attachedItems,
            onOpenAttachPicker = { subView = McpSubView.STORAGE_ATTACH_PICKER },
            onRemoveAttachedItem = { id -> attachedIds = attachedIds.filterNot { it == id } },
            onClearAttachments = { attachedIds = emptyList() },
            onCycleTokenMode = onCycleTokenMode,
            onSendMessage = onSendMcpMessage,
            onStop = onStopMcpAgent,
            onClearChat = onClearMcpChat,
            onOpenApiConfig = { subView = McpSubView.API_SETTINGS },
            onOpenStorage = { subView = McpSubView.STORAGE_MANAGE },
            compactMode = isPreviewExpanded,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

private fun formatShortTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
