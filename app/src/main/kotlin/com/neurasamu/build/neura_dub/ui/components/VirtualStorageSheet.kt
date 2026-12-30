package com.neurasamu.build.neura_dub.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private object VirtualStorageThumbCache {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    fun get(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
}

/**
 * Reusable Mini Square Preview Thumbnail for Virtual Storage cards & MCP chat attachments.
 */
@Composable
fun VirtualStorageThumbnail(
    item: VirtualStorageItem,
    sizeDp: Dp = 48.dp,
    cornerDp: Dp = 10.dp,
    showBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val kindTint = when (item.kind) {
        VirtualMediaKind.VIDEO -> StudioCyan
        VirtualMediaKind.PHOTO -> StudioAmber
        VirtualMediaKind.AUDIO -> StudioGreen
    }
    var thumbBmp by remember(item.id, item.uriString) {
        mutableStateOf(VirtualStorageThumbCache.get(item.uriString))
    }

    LaunchedEffect(item.id, item.uriString, item.kind) {
        if (thumbBmp != null || item.kind == VirtualMediaKind.AUDIO || item.uriString.isBlank()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(item.uriString)
                if (item.kind == VirtualMediaKind.PHOTO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val maxEdge = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxEdge / (sample * 2) >= 160) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                } else {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(context, uri)
                        mmr.getFrameAtTime(250_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: mmr.getFrameAtTime(0L)
                    } finally {
                        runCatching { mmr.release() }
                    }
                }
            }.getOrNull()
        }
        if (loaded != null && !loaded.isRecycled) {
            VirtualStorageThumbCache.put(item.uriString, loaded)
            thumbBmp = loaded
        }
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(cornerDp))
            .background(kindTint.copy(alpha = 0.14f))
            .border(1.dp, kindTint.copy(alpha = 0.42f), RoundedCornerShape(cornerDp)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumbBmp
        if (bmp != null && !bmp.isRecycled) {
            val img = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = when (item.kind) {
                    VirtualMediaKind.VIDEO -> StudioIcons.VideoFilm
                    VirtualMediaKind.PHOTO -> StudioIcons.BackgroundImage
                    VirtualMediaKind.AUDIO -> StudioIcons.Waveform
                },
                contentDescription = item.kind.name,
                tint = kindTint,
                modifier = Modifier.size((sizeDp.value * 0.44f).dp)
            )
        }

        if (showBadge) {
            val badge = item.sequenceBadge().ifEmpty {
                when (item.kind) {
                    VirtualMediaKind.VIDEO -> "VID"
                    VirtualMediaKind.PHOTO -> "IMG"
                    VirtualMediaKind.AUDIO -> "AUD"
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC090B10))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = badge,
                    color = kindTint,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Build 47: Upgraded Virtual Storage Workspace (`Videos | Photos | Audio | Ref`).
 * Supports real mini square thumbnails, Rename, Delete, Android BackHandler, and Multi-Select picker mode for MCP.
 */
@Composable
fun VirtualStorageWorkspaceScreen(
    items: List<VirtualStorageItem>,
    onImportDeviceMedia: (VirtualFolder, List<DeviceMediaItem>) -> Unit,
    onImportDocumentUris: (VirtualFolder, List<Uri>) -> Unit,
    onRemoveItem: (String) -> Unit,
    onRenameItem: (String, String) -> Unit = { _, _ -> },
    onClearFolder: (VirtualFolder, VirtualMediaKind?) -> Unit,
    aiProviderState: AiProviderUiState = AiProviderUiState(),
    onSaveAndDiscoverAiProvider: (String?, String, AiProviderType, String, String) -> Unit = { _, _, _, _, _ -> },
    onSelectAiProviderProfile: (String) -> Unit = {},
    onDeleteAiProviderProfile: (String) -> Unit = {},
    onSelectAiModel: (String) -> Unit = {},
    selectionMode: Boolean = false,
    initialSelectedIds: Set<String> = emptySet(),
    onConfirmSelection: ((List<VirtualStorageItem>) -> Unit)? = null,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(0) } // 0 = Videos, 1 = Photos, 2 = Audio, 3 = Ref
    val activeFolder = when (activeTab) {
        2 -> VirtualFolder.AUDIO
        3 -> VirtualFolder.REFERENCE
        else -> VirtualFolder.MY
    }
    val activeKindFilter = when (activeTab) {
        0 -> VirtualMediaKind.VIDEO
        1 -> VirtualMediaKind.PHOTO
        2 -> VirtualMediaKind.AUDIO
        else -> null
    }
    var showInAppPickerForFolder by remember { mutableStateOf<VirtualFolder?>(null) }
    var renamingItem by remember { mutableStateOf<VirtualStorageItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf<String?>(null) }
    var selectedIds by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    val clipboard = LocalClipboardManager.current

    BackHandler {
        when {
            renamingItem != null -> renamingItem = null
            showInAppPickerForFolder != null -> showInAppPickerForFolder = null
            else -> onBack()
        }
    }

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
            title = when {
                pickerFolder == VirtualFolder.REFERENCE -> "Pick Reference Video / Photo"
                activeTab == 1 -> "Add Photos to Virtual Storage"
                else -> "Add Videos & Photos to Virtual Storage"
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

    if (renamingItem != null) {
        val target = renamingItem!!
        AlertDialog(
            onDismissRequest = { renamingItem = null },
            containerColor = StudioSurfaceElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text("Rename File", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current: ${target.name}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        singleLine = true,
                        label = { Text("New file name", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = StudioCyan,
                            unfocusedBorderColor = StudioBorder,
                            cursorColor = StudioCyan
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenameItem(target.id, trimmed)
                        }
                        renamingItem = null
                    }
                ) {
                    Text("Save", color = StudioCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingItem = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    val videoItems = remember(items) { items.filter { it.folder == VirtualFolder.MY && it.kind == VirtualMediaKind.VIDEO } }
    val photoItems = remember(items) { items.filter { it.folder == VirtualFolder.MY && it.kind == VirtualMediaKind.PHOTO } }
    val audioItems = remember(items) { items.filter { it.folder == VirtualFolder.AUDIO } }
    val refItems = remember(items) { items.filter { it.folder == VirtualFolder.REFERENCE } }
    val visibleItems = when (activeTab) {
        0 -> videoItems
        1 -> photoItems
        2 -> audioItems
        else -> refItems
    }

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
                    text = if (selectionMode) "Attach from Virtual Storage" else "Virtual Storage",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (selectionMode) {
                        "Tap files to attach (${selectedIds.size} selected)"
                    } else {
                        "Videos · Photos · Audio · Reference"
                    },
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
            if (!selectionMode && visibleItems.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioRose.copy(alpha = 0.14f))
                        .border(1.dp, StudioRose.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .clickable { onClearFolder(activeFolder, activeKindFilter) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Clear", color = StudioRose, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                Triple(0, "Videos (${videoItems.size})", StudioCyan),
                Triple(1, "Photos (${photoItems.size})", StudioAmber),
                Triple(2, "Audio (${audioItems.size})", StudioGreen),
                Triple(3, "Ref (${refItems.size})", StudioViolet)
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
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val accent = when (activeTab) {
                0 -> StudioCyan
                1 -> StudioAmber
                2 -> StudioGreen
                else -> StudioViolet
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent)
                    .clickable {
                        when (activeTab) {
                            2 -> safMultiLauncher.launch(arrayOf("audio/*"))
                            3 -> showInAppPickerForFolder = VirtualFolder.REFERENCE
                            else -> showInAppPickerForFolder = VirtualFolder.MY
                        }
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (activeTab) {
                        0 -> "+ Add Videos"
                        1 -> "+ Add Photos"
                        2 -> "+ Add Audio Files"
                        else -> "+ Pick Reference"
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
                    .clickable {
                        val mimes = when (activeTab) {
                            0 -> arrayOf("video/*")
                            1 -> arrayOf("image/*")
                            2 -> arrayOf("audio/*")
                            else -> arrayOf("video/*", "image/*", "audio/*")
                        }
                        safMultiLauncher.launch(mimes)
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Files",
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

        Spacer(modifier = Modifier.height(6.dp))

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
                        text = when (activeTab) {
                            0 -> "No videos in Virtual Storage"
                            1 -> "No photos in Virtual Storage"
                            2 -> "No audio files in Virtual Storage"
                            else -> "Reference folder is empty"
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
                    val isSelected = item.id in selectedIds
                    val metaText = buildString {
                        if (item.width > 0 && item.height > 0) append("${item.width}x${item.height}")
                        if (item.durationMs > 0L) {
                            if (isNotEmpty()) append(" · ")
                            append(String.format(Locale.US, "%.1fs", item.durationMs / 1000f))
                        }
                        if (item.sizeBytes > 0L) {
                            if (isNotEmpty()) append(" · ")
                            append(String.format(Locale.US, "%.1fMB", item.sizeBytes / (1024f * 1024f)))
                        }
                        if (isEmpty()) append(item.kind.name)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (isSelected) StudioCyan.copy(alpha = 0.14f) else StudioSurfaceElevated)
                            .border(
                                1.dp,
                                if (isSelected) StudioCyan else StudioBorder,
                                RoundedCornerShape(13.dp)
                            )
                            .clickable {
                                if (selectionMode) {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                } else {
                                    val uri = item.storageUri()
                                    clipboard.setText(AnnotatedString(uri))
                                    copiedNotice = "Copied $uri"
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VirtualStorageThumbnail(item = item, sizeDp = 50.dp, cornerDp = 10.dp)

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

                        if (selectionMode) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) StudioCyan else StudioSurface)
                                    .border(1.5.dp, if (isSelected) StudioCyan else StudioBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = StudioIcons.CheckMark,
                                        contentDescription = "Selected",
                                        tint = Color(0xFF07090D),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(StudioCyan.copy(alpha = 0.12f))
                                    .clickable {
                                        renamingItem = item
                                        renameInput = item.name.substringBeforeLast('.')
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = StudioIcons.EditPencil,
                                    contentDescription = "Rename",
                                    tint = StudioCyan,
                                    modifier = Modifier.size(14.dp)
                                )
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
                                    contentDescription = "Delete",
                                    tint = StudioRose,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectionMode && onConfirmSelection != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (selectedIds.isEmpty()) "Select files to attach" else "${selectedIds.size} file(s) selected",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selectedIds.isNotEmpty()) StudioCyan else StudioSurfaceElevated)
                        .clickable(enabled = selectedIds.isNotEmpty()) {
                            val chosen = items.filter { it.id in selectedIds }
                            onConfirmSelection(chosen)
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Continue",
                        color = if (selectedIds.isNotEmpty()) Color(0xFF07090D) else TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
