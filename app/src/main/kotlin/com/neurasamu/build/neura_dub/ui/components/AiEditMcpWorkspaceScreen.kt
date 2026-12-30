package com.neurasamu.build.neura_dub.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Build 22: Full-Screen AI Edit MCP Dual-Window Workspace.
 * - Tab 0 (Live Chat): Top ~40% REAL live StudioVideoSurfacePlayer + Bottom ~60% MCP Agent Chat & Steps.
 * - Tab 1 (Storage): Sandboxed Virtual Storage (`My Folder` + `Reference Folder`).
 * - Tab 2 (AI API): Live BYOK Multi-Provider Discovery & Model Picker.
 */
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
    onClearVirtualStorageFolder: (VirtualFolder) -> Unit,
    onSaveAndDiscoverAiProvider: (String?, String, AiProviderType, String, String) -> Unit,
    onSelectAiProviderProfile: (String) -> Unit,
    onDeleteAiProviderProfile: (String) -> Unit,
    onSelectAiModel: (String) -> Unit,
    onSendMcpMessage: (String) -> Unit,
    onStopMcpAgent: () -> Unit,
    onClearMcpChat: () -> Unit,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Live Split Chat, 1 = Virtual Storage, 2 = AI API
    val currentTimeMs by currentTimeMsState.collectAsState()
    val myCount = remember(virtualStorageItems) { virtualStorageItems.count { it.folder == VirtualFolder.MY } }
    val audioCount = remember(virtualStorageItems) { virtualStorageItems.count { it.folder == VirtualFolder.AUDIO } }
    val refCount = remember(virtualStorageItems) { virtualStorageItems.count { it.folder == VirtualFolder.REFERENCE } }

    if (activeTab == 1) {
        VirtualStorageWorkspaceScreen(
            items = virtualStorageItems,
            onImportDeviceMedia = onImportVirtualStorageMedia,
            onImportDocumentUris = onImportVirtualStorageUris,
            onRemoveItem = onRemoveVirtualStorageItem,
            onClearFolder = onClearVirtualStorageFolder,
            aiProviderState = aiProviderState,
            onSaveAndDiscoverAiProvider = onSaveAndDiscoverAiProvider,
            onSelectAiProviderProfile = onSelectAiProviderProfile,
            onDeleteAiProviderProfile = onDeleteAiProviderProfile,
            onSelectAiModel = onSelectAiModel,
            onBack = { activeTab = 0 }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Compact Top Navigation Bar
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
                    .background(StudioSurfaceElevated)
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Edit MCP",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    text = if (mcpAgentState.isRunning) {
                        mcpAgentState.activeStepStatus.ifBlank { "Executing live steps..." }
                    } else if (activeProject != null) {
                        "${activeProject.title} · Live Sync"
                    } else {
                        "Dual-Window Live Agent Studio"
                    },
                    color = if (mcpAgentState.isRunning) StudioCyan else TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Tab Pills: Live | Storage | AI API
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                McpHeaderPill(
                    label = "Live",
                    selected = activeTab == 0,
                    accent = StudioCyan,
                    onClick = { activeTab = 0 }
                )
                McpHeaderPill(
                    label = "Storage (${myCount + refCount})",
                    selected = activeTab == 1,
                    accent = StudioViolet,
                    onClick = { activeTab = 1 }
                )
                McpHeaderPill(
                    label = "AI API",
                    selected = activeTab == 2,
                    accent = StudioGreen,
                    onClick = { activeTab = 2 }
                )
            }
        }

        if (statusBanner != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioGreen.copy(alpha = 0.14f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusBanner,
                    color = StudioGreen,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (activeTab == 2) {
            AiProviderConfigPanel(
                state = aiProviderState,
                onSaveAndDiscover = onSaveAndDiscoverAiProvider,
                onSelectProfile = onSelectAiProviderProfile,
                onDeleteProfile = onDeleteAiProviderProfile,
                onSelectModel = onSelectAiModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            return
        }

        // =========================================================================
        // DUAL-WINDOW LIVE SPLIT VIEW: TOP (40%) IN-APP PREVIEW + BOTTOM (60%) CHAT
        // =========================================================================

        // WINDOW 1 (TOP): REAL IN-APP LIVE VIDEO PREVIEW
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.40f)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF06080C))
                .border(
                    width = 1.dp,
                    color = if (mcpAgentState.isRunning) StudioCyan.copy(alpha = 0.7f) else StudioBorder,
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            if (activeProject != null && activeProject.effectiveVideoClips().isNotEmpty()) {
                val clips = activeProject.effectiveVideoClips()
                val totalDurMs = activeProject.effectiveTotalDurationMs().coerceAtLeast(1000L)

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

                // Top-left live status badge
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
                            mcpAgentState.activeStepStatus.ifBlank { "AI Editing Live..." }
                        } else {
                            "${activeProject.editState.aspectRatio} · ${clips.size} clips · ${String.format(Locale.US, "%.1fs", totalDurMs / 1000f)}"
                        },
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Bottom live preview transport & Full Editor handoff bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xB8080A10))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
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
                                tint = Color(0xFF090C10),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = "${formatShortTime(currentTimeMs)} / ${formatShortTime(totalDurMs)}",
                            color = TextPrimary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canUndo) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(StudioSurfaceElevated)
                                    .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                                    .clickable(onClick = onUndo)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("Undo", color = StudioAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(StudioCyan.copy(alpha = 0.2f))
                                .border(1.dp, StudioCyan, RoundedCornerShape(7.dp))
                                .clickable(onClick = onOpenFullEditor)
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text("Open Editor", color = StudioCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Empty Stage Waiting for Clips from My Folder
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = StudioIcons.VideoFilm,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Live In-App Preview Window",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "My Folder: $myCount file(s) · Reference: $refCount file(s)",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioSurfaceElevated)
                                .border(1.dp, StudioViolet, RoundedCornerShape(9.dp))
                                .clickable { activeTab = 1 }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text("Open Storage", color = StudioViolet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (myCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(StudioCyan)
                                    .clickable(onClick = onLoadMyFolderIntoPreview)
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text("Load My Folder", color = Color(0xFF090C10), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // WINDOW 2 (BOTTOM): REAL MCP CHAT & LIVE STEP EXECUTION
        McpChatPanel(
            agentState = mcpAgentState,
            providerState = aiProviderState,
            myFolderCount = myCount,
            refFolderCount = refCount,
            audioFolderCount = audioCount,
            hasActiveProject = activeProject != null,
            onSendMessage = onSendMcpMessage,
            onStopAgent = onStopMcpAgent,
            onClearChat = onClearMcpChat,
            onOpenAiApiConfig = { activeTab = 2 },
            onOpenStorageTab = { activeTab = 1 },
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.60f)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun McpHeaderPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else StudioSurface)
            .border(1.dp, if (selected) accent else StudioBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun formatShortTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
