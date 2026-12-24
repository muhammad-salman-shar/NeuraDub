package com.neurasamu.build.neura_dub.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.data.DeviceMediaScanner
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import androidx.compose.runtime.rememberCoroutineScope
import com.neurasamu.build.neura_dub.media.BlankColorClipGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private enum class VisualMediaFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    PHOTOS("Photos")
}

@Composable
fun InAppMediaPickerWindow(
    isVideoMode: Boolean,
    title: String,
    showRecordVoiceButton: Boolean,
    allowMultiSelect: Boolean = isVideoMode,
    videosOnly: Boolean = false,
    confirmButtonLabel: String = "Start Edit",
    onDismiss: () -> Unit,
    onMediaSelected: (DeviceMediaItem) -> Unit,
    onMultiMediaSelected: ((List<DeviceMediaItem>) -> Unit)? = null,
    onRecordVoiceClick: () -> Unit
) {
    val context = LocalContext.current
    var previewItem by remember { mutableStateOf<DeviceMediaItem?>(null) }
    var gridColumns by remember { mutableIntStateOf(3) }
    val pickerScope = rememberCoroutineScope()
    var showBlankCreator by remember { mutableStateOf(false) }
    var selectedBlankColor by remember { mutableStateOf(0xFF000000L) }
    var selectedBlankLabel by remember { mutableStateOf("Black") }
    var selectedBlankDurMs by remember { mutableStateOf(2_000L) }

    // System Back button returns to main UI (or closes fullscreen preview) instead of closing app!
    BackHandler(enabled = true) {
        if (previewItem != null) {
            previewItem = null
        } else {
            onDismiss()
        }
    }

    val requiredPermissions = remember(isVideoMode, videosOnly) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (isVideoMode) {
                if (videosOnly) arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
                else arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    var hasAnyPermission by remember(requiredPermissions) {
        mutableStateOf(
            requiredPermissions.any { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { resultMap ->
        hasAnyPermission = resultMap.values.any { it }
    }

    var mediaItems by remember { mutableStateOf<List<DeviceMediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember(videosOnly) {
        mutableStateOf(if (videosOnly) VisualMediaFilter.VIDEOS else VisualMediaFilter.ALL)
    }
    val selectedList = remember { mutableStateListOf<DeviceMediaItem>() }

    LaunchedEffect(hasAnyPermission, isVideoMode, videosOnly) {
        if (!hasAnyPermission) {
            isLoading = false
            permLauncher.launch(requiredPermissions)
        } else {
            isLoading = true
            mediaItems = when {
                !isVideoMode -> DeviceMediaScanner.loadAllDeviceAudios(context)
                videosOnly -> DeviceMediaScanner.loadAllDeviceVideos(context)
                else -> DeviceMediaScanner.loadAllDeviceVisualMedia(context)
            }
            isLoading = false
        }
    }

    val filteredItems = remember(mediaItems, searchQuery, activeFilter, isVideoMode) {
        val byTab = if (!isVideoMode) {
            mediaItems
        } else {
            when (activeFilter) {
                VisualMediaFilter.ALL -> mediaItems
                VisualMediaFilter.VIDEOS -> mediaItems.filter { it.isVideo }
                VisualMediaFilter.PHOTOS -> mediaItems.filter { it.isPhoto }
            }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byTab else byTab.filter { it.title.lowercase().contains(q) }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg),
        color = StudioBg
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(StudioSurfaceElevated)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = StudioIcons.BackArrow,
                                contentDescription = "Back",
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = title,
                                color = TextPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isVideoMode) {
                                    "Pinch to resize (${gridColumns}x) | Hold 1.5s to preview"
                                } else {
                                    "${filteredItems.size} items available"
                                },
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isVideoMode && !videosOnly) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (showBlankCreator) StudioCyan else StudioSurfaceElevated)
                                .border(
                                    1.dp,
                                    if (showBlankCreator) StudioCyan else StudioCyan.copy(alpha = 0.55f),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { showBlankCreator = !showBlankCreator }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (showBlankCreator) "Close" else "+ Blank",
                                color = if (showBlankCreator) StudioBg else StudioCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    if (showRecordVoiceButton) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioRose.copy(alpha = 0.16f))
                                .border(1.dp, StudioRose.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onRecordVoiceClick)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = StudioIcons.MicStudio,
                                contentDescription = "Record Voice",
                                tint = StudioRose,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Record",
                                color = StudioRose,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Top Filter Tabs: All | Videos | Photos
                if (isVideoMode && !videosOnly) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VisualMediaFilter.entries.forEach { tab ->
                            val isActive = activeFilter == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isActive) StudioCyan else StudioSurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isActive) StudioCyan else StudioBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { activeFilter = tab }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (isActive) StudioBg else TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                if (isVideoMode && !videosOnly && showBlankCreator) {
                    val blankSwatches = remember {
                        listOf(
                            0xFF000000L to "Black",
                            0xFFFFFFFFL to "White",
                            0xFF00FF00L to "Green",
                            0xFF0000FFL to "Blue",
                            0xFF0F172AL to "Midnight",
                            0xFFEF4444L to "Crimson",
                            0xFF06B6D4L to "Cyan",
                            0xFFF59E0BL to "Gold",
                            0xFF7C3AEDL to "Violet",
                            0xFFEC4899L to "Pink"
                        )
                    }
                    val blankDurs = remember { listOf(1_000L to "1s", 2_000L to "2s", 3_000L to "3s", 5_000L to "5s") }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Blank Color Clip ($selectedBlankLabel)",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                blankDurs.forEach { (dMs, dLbl) ->
                                    val sel = selectedBlankDurMs == dMs
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sel) StudioCyan else StudioBg)
                                            .clickable { selectedBlankDurMs = dMs }
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = dLbl,
                                            color = if (sel) StudioBg else TextSecondary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            blankSwatches.forEach { (hex, name) ->
                                val isSel = selectedBlankColor == hex
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) StudioCyan else Color(0x88FFFFFF),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            selectedBlankColor = hex
                                            selectedBlankLabel = name
                                        }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(StudioCyan)
                                .clickable {
                                    val cHex = selectedBlankColor
                                    val cLbl = "Blank $selectedBlankLabel"
                                    val cDur = selectedBlankDurMs
                                    pickerScope.launch {
                                        val blankItem = withContext(Dispatchers.IO) {
                                            BlankColorClipGenerator.createBlankMediaItem(
                                                context = context,
                                                colorArgb = cHex,
                                                label = cLbl,
                                                durationMs = cDur
                                            )
                                        }
                                        showBlankCreator = false
                                        onMediaSelected(blankItem)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Add Blank Clip (${selectedBlankDurMs / 1000L}s)",
                                color = StudioBg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = if (isVideoMode) "Search videos & photos..." else "Search audio files...",
                            color = TextMuted,
                            fontSize = 12.5.sp
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp)
                )

                // Main Content with 2-finger Pinch-to-Zoom (does NOT interfere with 1-finger fast scroll)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(isVideoMode) {
                            if (!isVideoMode) return@pointerInput
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var zoomAccum = 1f
                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) {
                                        val zoom = event.calculateZoom()
                                        if (zoom != 1f) {
                                            zoomAccum *= zoom
                                            if (zoomAccum > 1.26f) {
                                                gridColumns = (gridColumns - 1).coerceIn(2, 6)
                                                zoomAccum = 1f
                                            } else if (zoomAccum < 0.78f) {
                                                gridColumns = (gridColumns + 1).coerceIn(2, 6)
                                                zoomAccum = 1f
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                ) {
                    when {
                        !hasAnyPermission -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Media permission needed to browse gallery",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = { permLauncher.launch(requiredPermissions) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                                ) {
                                    Text("Grant Permission", color = StudioBg, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        isLoading -> {
                            CircularProgressIndicator(
                                color = StudioCyan,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        filteredItems.isEmpty() -> {
                            Text(
                                text = "No matching media found on device",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        isVideoMode -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = filteredItems,
                                    key = { it.id },
                                    contentType = { if (it.isPhoto) "photo" else "video" }
                                ) { item ->
                                    val copyCount = selectedList.count { it.id == item.id }
                                    VisualMediaGridTile(
                                        item = item,
                                        copyCount = copyCount,
                                        showMultiControls = allowMultiSelect && onMultiMediaSelected != null,
                                        compactMode = gridColumns >= 5,
                                        onAddCopyClick = {
                                            if (allowMultiSelect && onMultiMediaSelected != null) {
                                                if (selectedList.size < 50) {
                                                    selectedList.add(item)
                                                }
                                            } else {
                                                onMediaSelected(item)
                                            }
                                        },
                                        onUnselectAllCopies = {
                                            selectedList.removeAll { it.id == item.id }
                                        },
                                        onLongPressPreview = {
                                            previewItem = item
                                        }
                                    )
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filteredItems, key = { it.id }) { item ->
                                    AudioPickerRow(item = item, onClick = { onMediaSelected(item) })
                                }
                            }
                        }
                    }
                }

                // Bottom Multi-Select Action Bar
                if (isVideoMode && allowMultiSelect && onMultiMediaSelected != null && selectedList.isNotEmpty()) {
                    val photoCount = selectedList.count { it.isPhoto }
                    val videoCount = selectedList.count { it.isVideo }
                    val summary = buildString {
                        if (videoCount > 0) append("$videoCount video${if (videoCount > 1) "s" else ""}")
                        if (videoCount > 0 && photoCount > 0) append(" + ")
                        if (photoCount > 0) append("$photoCount photo${if (photoCount > 1) "s" else ""} (2s each)")
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioSurfaceElevated)
                            .border(1.dp, StudioBorder)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedList.size} selected",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = summary,
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { onMultiMediaSelected(selectedList.toList()) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "$confirmButtonLabel (${selectedList.size})",
                                color = StudioBg,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            // Fullscreen 1.5s Long-Press Preview Overlay
            val activePreview = previewItem
            if (activePreview != null) {
                FullscreenMediaPreviewOverlay(
                    item = activePreview,
                    onClose = { previewItem = null }
                )
            }
        }
    }
}

@Composable
private fun FullscreenMediaPreviewOverlay(
    item: DeviceMediaItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var fullBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri, item.isPhoto) {
        if (item.isPhoto) {
            fullBitmap = DeviceMediaScanner.loadFullPreviewBitmap(context, item.uri)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (item.isPhoto) {
            val bmp = fullBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(
                    color = StudioCyan,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(item.uri)
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                onRelease = { vv ->
                    try { vv.stopPlayback() } catch (_: Exception) {}
                }
            )
        }

        // Top Bar with Back Button
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Color(0xAA000000))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC222632))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.BackArrow,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isPhoto) "Photo Preview" else "Video Preview (${formatPickerDur(item.durationMs)})",
                    color = Color(0xFFB8C0D0),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun VisualMediaGridTile(
    item: DeviceMediaItem,
    copyCount: Int,
    showMultiControls: Boolean,
    compactMode: Boolean,
    onAddCopyClick: () -> Unit,
    onUnselectAllCopies: () -> Unit,
    onLongPressPreview: () -> Unit
) {
    val context = LocalContext.current
    val latestOnAddCopy by rememberUpdatedState(onAddCopyClick)
    val latestOnLongPress by rememberUpdatedState(onLongPressPreview)

    var thumb by remember(item.uri) {
        mutableStateOf(DeviceMediaScanner.getCachedThumbnail(item.uri))
    }

    LaunchedEffect(item.uri) {
        if (thumb == null) {
            thumb = DeviceMediaScanner.loadVideoThumbnail(context, item.uri)
        }
    }

    val isSelected = copyCount > 0
    val cornerRadius = if (compactMode) 6.dp else 9.dp

    Box(
        modifier = Modifier
            .aspectRatio(0.85f)
            .clip(RoundedCornerShape(cornerRadius))
            .background(StudioSurface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) StudioCyan else StudioBorder,
                shape = RoundedCornerShape(cornerRadius)
            )
    ) {
        // Inner gesture surface (separated from top-left X button so tapping X never adds a copy!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val downPos = down.position
                        var moved = false
                        var released = false
                        val startMs = System.currentTimeMillis()
                        while (!released && !moved) {
                            val remaining = 1500L - (System.currentTimeMillis() - startMs)
                            if (remaining <= 0L) break
                            val event = withTimeoutOrNull(remaining) {
                                awaitPointerEvent()
                            }
                            if (event == null) break
                            val ch = event.changes.firstOrNull { it.id == down.id }
                            if (ch == null || !ch.pressed) {
                                released = true
                            } else if ((ch.position - downPos).getDistance() > touchSlop || event.changes.count { it.pressed } > 1) {
                                moved = true
                            }
                        }
                        if (!released && !moved) {
                            latestOnLongPress()
                        } else if (released && !moved) {
                            latestOnAddCopy()
                        }
                    }
                }
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StudioSurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.isPhoto) StudioIcons.SparklesMagic else StudioIcons.Play,
                        contentDescription = item.title,
                        tint = TextMuted,
                        modifier = Modifier.size(if (compactMode) 15.dp else 22.dp)
                    )
                }
            }

            if (!compactMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xB8000000))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (item.isPhoto) "PHOTO" else formatPickerDur(item.durationMs),
                        color = if (item.isPhoto) StudioAmber else Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showMultiControls) {
            // Top-left Cross (×) button: unselects all copies of this media item
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (compactMode) 3.dp else 5.dp)
                        .size(if (compactMode) 19.dp else 24.dp)
                        .clip(CircleShape)
                        .background(StudioRose.copy(alpha = 0.92f))
                        .border(1.2.dp, Color.White, CircleShape)
                        .clickable { onUnselectAllCopies() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = StudioIcons.CloseCross,
                        contentDescription = "Unselect",
                        tint = Color.White,
                        modifier = Modifier.size(if (compactMode) 10.dp else 13.dp)
                    )
                }
            }

            // Top-right Copy Count badge (1×, 2×, 3×...)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (compactMode) 3.dp else 5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSelected) StudioCyan else Color(0x88000000))
                    .border(1.2.dp, if (isSelected) Color.White else Color(0xAAFFFFFF), RoundedCornerShape(999.dp))
                    .padding(
                        horizontal = if (isSelected) (if (compactMode) 4.dp else 6.dp) else (if (compactMode) 7.dp else 9.dp),
                        vertical = if (compactMode) 2.dp else 3.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Text(
                        text = "${copyCount}×",
                        color = StudioBg,
                        fontSize = if (compactMode) 8.5.sp else 10.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioPickerRow(
    item: DeviceMediaItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Waveform,
                    contentDescription = "Audio",
                    tint = StudioCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatPickerDur(item.durationMs),
                    color = TextSecondary,
                    fontSize = 10.5.sp
                )
            }
        }
        Text(
            text = "Use",
            color = StudioCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

private fun formatPickerDur(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(1L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
