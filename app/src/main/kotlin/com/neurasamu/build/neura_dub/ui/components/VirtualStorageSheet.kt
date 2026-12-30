package com.neurasamu.build.neura_dub.ui.components

import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import java.util.Locale

/**
 * Build 19: Sandboxed Virtual Storage Workspace (`My Folder` + `Reference Folder`).
 * Grants AI access ONLY to files explicitly placed here via `storage://my/...` and `storage://reference/...`.
 */
@Composable
fun VirtualStorageWorkspaceScreen(
    items: List<VirtualStorageItem>,
    onImportDeviceMedia: (VirtualFolder, List<DeviceMediaItem>) -> Unit,
    onImportDocumentUris: (VirtualFolder, List<Uri>) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearFolder: (VirtualFolder) -> Unit,
    aiProviderState: AiProviderUiState = AiProviderUiState(),
    onSaveAndDiscoverAiProvider: (String?, String, AiProviderType, String, String) -> Unit = { _, _, _, _, _ -> },
    onSelectAiProviderProfile: (String) -> Unit = {},
    onDeleteAiProviderProfile: (String) -> Unit = {},
    onSelectAiModel: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(0) } // 0 = My Clips, 1 = Audio, 2 = Reference, 3 = AI Models
    val activeFolder = when (activeTab) {
        1 -> VirtualFolder.AUDIO
        2 -> VirtualFolder.REFERENCE
        else -> VirtualFolder.MY
    }
    var showInAppPickerForFolder by remember { mutableStateOf<VirtualFolder?>(null) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    val safMultiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onImportDocumentUris(activeFolder, uris)
        }
    }

    val pickerFolder = showInAppPickerForFolder
    if (pickerFolder != null) {
        InAppMediaPickerWindow(
            isVideoMode = true,
            title = if (pickerFolder == VirtualFolder.MY) {
                "Add Clips & Photos to My Folder"
            } else {
                "Pick Reference Video / Photo"
            },
            showRecordVoiceButton = false,
            onDismiss = { showInAppPickerForFolder = null },
            onMediaSelected = { item ->
                showInAppPickerForFolder = null
                onImportDeviceMedia(pickerFolder, listOf(item))
            },
            onMultiMediaSelected = { selected ->
                showInAppPickerForFolder = null
                onImportDeviceMedia(pickerFolder, selected)
            },
            onRecordVoiceClick = {}
        )
        return
    }

    val myItems = remember(items) { items.filter { it.folder == VirtualFolder.MY } }
    val audioItems = remember(items) { items.filter { it.folder == VirtualFolder.AUDIO } }
    val refItems = remember(items) { items.filter { it.folder == VirtualFolder.REFERENCE } }
    val visibleItems = when (activeFolder) {
        VirtualFolder.MY -> myItems
        VirtualFolder.AUDIO -> audioItems
        VirtualFolder.REFERENCE -> refItems
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
    ) {
        // Top Header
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
                    .clickable(onClick = onBack),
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
                    text = "AI Edit MCP · Virtual Storage",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Sandboxed workspace · My Clips, Audio & Reference",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
            if (activeTab != 3 && visibleItems.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioRose.copy(alpha = 0.14f))
                        .border(1.dp, StudioRose.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onClearFolder(activeFolder) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Clear", color = StudioRose, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 4 Workspace Tabs: My Clips | Audio | Ref | AI API (BYOK)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val activeModelShort = if (!aiProviderState.activeProfile?.selectedModelId.isNullOrBlank()) "●" else ""
            listOf(
                Triple(0, "My (${myItems.size})", StudioCyan),
                Triple(1, "Audio (${audioItems.size})", StudioGreen),
                Triple(2, "Ref (${refItems.size})", StudioViolet),
                Triple(3, "AI $activeModelShort".trim(), StudioAmber)
            ).forEach { (tabIdx, label, accent) ->
                val selected = activeTab == tabIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selected) accent.copy(alpha = 0.18f) else StudioSurface)
                        .border(1.dp, if (selected) accent else StudioBorder, RoundedCornerShape(11.dp))
                        .clickable { activeTab = tabIdx }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) accent else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeTab == 3) {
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

        // Action Buttons: Add from Gallery (Multi) + System File Picker (SAF)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val accent = when (activeFolder) {
                VirtualFolder.MY -> StudioCyan
                VirtualFolder.AUDIO -> StudioGreen
                VirtualFolder.REFERENCE -> StudioViolet
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent)
                    .clickable {
                        if (activeFolder == VirtualFolder.AUDIO) {
                            safMultiLauncher.launch(arrayOf("audio/*"))
                        } else {
                            showInAppPickerForFolder = activeFolder
                        }
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (activeFolder) {
                        VirtualFolder.MY -> "+ Add Clips / Photos"
                        VirtualFolder.AUDIO -> "+ Add Audio Files"
                        VirtualFolder.REFERENCE -> "+ Pick Reference Video"
                    },
                    color = Color(0xFF090C10),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, RoundedCornerShape(11.dp))
                    .clickable { safMultiLauncher.launch(arrayOf("video/*", "image/*", "audio/*")) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Files (SAF)",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (copiedNotice != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(StudioGreen.copy(alpha = 0.14f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = copiedNotice!!,
                    color = StudioGreen,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Info Card explaining URI protocol & upcoming Build 20-22 live MCP chat
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurface)
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(
                text = when (activeFolder) {
                    VirtualFolder.MY -> "My Clips auto-syncs with your timeline (#1, #1(03) when moved). AI sees storage://my/<name> or storage://my/#1 for main timeline, PiP, or backgrounds."
                    VirtualFolder.AUDIO -> "Audio Storage exposes music & SFX as storage://audio/<name> or storage://audio/#1. AI can place tracks directly via audio_ops.add_audio_from_storage."
                    VirtualFolder.REFERENCE -> "Place target reference videos here (storage://reference/<name>) for Reference Cloner & MCP visual analysis."
                },
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        // File List
        if (visibleItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = StudioIcons.Folder,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = when (activeFolder) {
                            VirtualFolder.MY -> "My Clips is empty"
                            VirtualFolder.AUDIO -> "Audio Storage is empty"
                            VirtualFolder.REFERENCE -> "Reference Folder is empty"
                        },
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(visibleItems, key = { it.id }) { item ->
                    val kindTint = when (item.kind) {
                        VirtualMediaKind.VIDEO -> StudioCyan
                        VirtualMediaKind.PHOTO -> StudioAmber
                        VirtualMediaKind.AUDIO -> StudioGreen
                    }
                    val metaText = buildString {
                        append(item.kind.name)
                        if (item.width > 0 && item.height > 0) append(" · ${item.width}x${item.height}")
                        if (item.durationMs > 0L) append(" · ${String.format(Locale.US, "%.1fs", item.durationMs / 1000f)}")
                        if (item.sizeBytes > 0L) append(" · ${String.format(Locale.US, "%.1fMB", item.sizeBytes / (1024f * 1024f))}")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(kindTint.copy(alpha = 0.16f))
                                .border(1.dp, kindTint.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            val seqTag = item.sequenceBadge()
                            Text(
                                text = if (seqTag.isNotEmpty()) seqTag else item.kind.name.take(3),
                                color = kindTint,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.storageUri(),
                                color = StudioCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = metaText,
                                color = TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioSurface)
                                .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    val uri = item.storageUri()
                                    clipboard.setText(AnnotatedString(uri))
                                    copiedNotice = "Copied $uri"
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("URI", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(StudioRose.copy(alpha = 0.12f))
                                .clickable { onRemoveItem(item.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.Trash,
                                contentDescription = "Remove",
                                tint = StudioRose,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
