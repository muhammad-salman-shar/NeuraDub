package com.neurasamu.build.neura_dub.ui.screens

import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState

import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import com.neurasamu.build.neura_dub.ui.components.ImportTemplateCodeDialog
import com.neurasamu.build.neura_dub.ui.components.VirtualStorageWorkspaceScreen
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.data.MediaMetadataHelper
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.components.InAppMediaPickerWindow
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioAmberDeep
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioCyanDeep
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun HomeScreen(
    drafts: List<StudioProject>,
    statusBanner: String?,
    onStartProject: (ProjectMode, Uri?, String?, Long?, Boolean) -> Unit,
    onStartMultiMediaProject: (List<DeviceMediaItem>) -> Unit = {},
    onStartBlankProject: () -> Unit = {},
    onOpenDraft: (StudioProject) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onRestoreVaultUri: (Uri) -> Unit = {},
    virtualStorageItems: List<VirtualStorageItem> = emptyList(),
    onImportVirtualStorageMedia: (VirtualFolder, List<DeviceMediaItem>) -> Unit = { _, _ -> },
    onImportVirtualStorageUris: (VirtualFolder, List<Uri>) -> Unit = { _, _ -> },
    onRemoveVirtualStorageItem: (String) -> Unit = {},
    onRenameVirtualStorageItem: (String, String) -> Unit = { _, _ -> },
    onClearVirtualStorageFolder: (VirtualFolder, VirtualMediaKind?) -> Unit = { _, _ -> },
    aiProviderState: AiProviderUiState = AiProviderUiState(),
    onSaveAndDiscoverAiProvider: (String?, String, AiProviderType, String, String) -> Unit = { _, _, _, _, _ -> },
    onSelectAiProviderProfile: (String) -> Unit = {},
    onDeleteAiProviderProfile: (String) -> Unit = {},
    onSelectAiModel: (String) -> Unit = {},
    onOpenAiEditMcp: () -> Unit = {},
    savedTemplates: List<MakeItYoursTemplate> = emptyList(),
    onOpenMakeItYoursTemplate: (MakeItYoursTemplate) -> Unit = {},
    onDeleteSavedTemplate: (String) -> Unit = {},
    onImportTemplateCodeOrLink: (String) -> Unit = {}
) {
    var pickerMode by remember { mutableStateOf<ProjectMode?>(null) }
    var isVirtualStorageOpen by remember { mutableStateOf(false) }
    var showImportTemplateDialog by remember { mutableStateOf(false) }

    if (showImportTemplateDialog) {
        ImportTemplateCodeDialog(
            onDismiss = { showImportTemplateDialog = false },
            onImportRaw = onImportTemplateCodeOrLink
        )
    }

    if (isVirtualStorageOpen) {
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
            onBack = { isVirtualStorageOpen = false }
        )
        return
    }

    val vaultRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onRestoreVaultUri(uri)
        }
    }

    val activePicker = pickerMode
    if (activePicker != null) {
        val isVideo = activePicker == ProjectMode.VIDEO
        InAppMediaPickerWindow(
            isVideoMode = isVideo,
            title = if (isVideo) "All Videos & Photos" else "All Device Audios & Record",
            showRecordVoiceButton = !isVideo,
            onDismiss = { pickerMode = null },
            onMediaSelected = { item ->
                pickerMode = null
                if (isVideo) {
                    onStartMultiMediaProject(listOf(item))
                } else {
                    onStartProject(
                        activePicker,
                        item.uri,
                        item.title,
                        item.durationMs,
                        false
                    )
                }
            },
            onMultiMediaSelected = if (isVideo) {
                { items ->
                    pickerMode = null
                    onStartMultiMediaProject(items)
                }
            } else null,
            onRecordVoiceClick = {
                pickerMode = null
                onStartProject(
                    ProjectMode.AUDIO_ONLY,
                    null,
                    "Voice_Dub_${(100..999).random()}.wav",
                    45_000L,
                    true
                )
            }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimalist Brand Header + Top-Right Virtual Storage Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "SaMu",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Dub",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = StudioCyan
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                            .clickable { isVirtualStorageOpen = true }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.Folder,
                            contentDescription = "Virtual Storage",
                            tint = StudioCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Storage",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (virtualStorageItems.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(StudioCyan.copy(alpha = 0.22f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${virtualStorageItems.size}",
                                    color = StudioCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioBorder, CircleShape)
                            .clickable {
                                vaultRestoreLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = StudioIcons.BookmarkSave,
                            contentDescription = "Restore Saved Vault",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

        if (statusBanner != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioGreen.copy(alpha = 0.14f))
                    .border(1.dp, StudioGreen.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3-Tile Action Row: Video | Audio | AI Edit MCP (Virtual Storage Workspace)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MinimalActionTile(
                        modifier = Modifier.weight(1f),
                        label = "Video",
                        icon = StudioIcons.VideoFilm,
                        gradient = Brush.linearGradient(
                            listOf(StudioCyan.copy(alpha = 0.22f), StudioCyanDeep.copy(alpha = 0.06f))
                        ),
                        accent = StudioCyan,
                        onClick = { pickerMode = ProjectMode.VIDEO }
                    )

                    MinimalActionTile(
                        modifier = Modifier.weight(1f),
                        label = "Audio",
                        icon = StudioIcons.MicStudio,
                        gradient = Brush.linearGradient(
                            listOf(StudioAmber.copy(alpha = 0.22f), StudioAmberDeep.copy(alpha = 0.06f))
                        ),
                        accent = StudioAmber,
                        onClick = { pickerMode = ProjectMode.AUDIO_ONLY }
                    )

                    MinimalActionTile(
                        modifier = Modifier.weight(1f),
                        label = if (virtualStorageItems.isEmpty()) "AI Edit MCP" else "MCP (${virtualStorageItems.size})",
                        icon = StudioIcons.AiEditChip,
                        gradient = Brush.linearGradient(
                            listOf(StudioViolet.copy(alpha = 0.26f), StudioCyan.copy(alpha = 0.08f))
                        ),
                        accent = StudioViolet,
                        onClick = onOpenAiEditMcp
                    )
                }
            }

            // Build 45: Make It Yours Templates & Link/Code Importer
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (savedTemplates.isEmpty()) "Make It Yours" else "Templates (${savedTemplates.size})",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(StudioViolet.copy(alpha = 0.16f))
                                .border(1.dp, StudioViolet.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable { showImportTemplateDialog = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "+ Paste Link / Code",
                                color = StudioViolet,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (savedTemplates.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            lazyRowItems(savedTemplates, key = { it.id }) { tpl ->
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(StudioSurfaceElevated)
                                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                                        .clickable { onOpenMakeItYoursTemplate(tpl) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = tpl.title.take(20),
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${tpl.requiredSlots.size} clips · ${tpl.aspectRatio}",
                                        color = StudioCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (drafts.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(StudioSurface)
                                .border(1.dp, StudioBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.VideoFilm,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            } else {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                items(drafts, key = { it.id }) { draft ->
                    MinimalDraftPreviewCard(
                        project = draft,
                        onOpen = { onOpenDraft(draft) },
                        onDelete = { onDeleteDraft(draft.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(92.dp)) }
        }
        }

        // Prominent Bottom-Center "+ Start Edit" Blank 0-Clip Editor CTA
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(StudioCyan, Color(0xFF5B8CFF), StudioViolet)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(28.dp))
                .clickable(onClick = onStartBlankProject)
                .padding(horizontal = 26.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(0x2807090D)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    color = Color(0xFF07090D),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Text(
                text = "Start Edit",
                color = Color(0xFF07090D),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun MinimalActionTile(
    modifier: Modifier = Modifier,
    label: String,
    icon: ImageVector,
    gradient: Brush,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(126.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(StudioSurface)
            .background(gradient)
            .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MinimalDraftPreviewCard(
    project: StudioProject,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = project.mode == ProjectMode.VIDEO
    val accent = if (isVideo) StudioCyan else StudioAmber
    val firstClip = project.editState.videoClips.firstOrNull()
    val thumbUri = firstClip?.playbackSourceString() ?: firstClip?.uriString ?: project.mediaUri
    val thumbIsPhoto = firstClip?.isPhoto ?: false
    val clipCount = project.editState.videoClips.size.coerceAtLeast(if (isVideo) 1 else 0)
    val durLabel = formatMinimalDur(project.effectiveTotalDurationMs())

    var previewBmp by remember(project.id, thumbUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(project.id, thumbUri, isVideo) {
        if (isVideo && !thumbUri.isNullOrBlank()) {
            previewBmp = withContext(Dispatchers.IO) {
                MediaMetadataHelper.extractDraftPreviewThumbnail(context, thumbUri, thumbIsPhoto)
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Small Draft Video / Photo Preview Thumbnail
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBmp
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = project.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (isVideo) StudioIcons.VideoFilm else StudioIcons.MicStudio,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = durLabel,
                        color = Color.White,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = project.title,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isVideo && clipCount > 1) "$durLabel • $clipCount" else durLabel,
                    color = TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = StudioIcons.Trash,
                    contentDescription = "Delete",
                    tint = StudioRose.copy(alpha = 0.78f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

private fun formatMinimalDur(ms: Long): String {
    val sec = (ms.coerceAtLeast(0L) / 1000L)
    val m = sec / 60L
    val s = sec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
