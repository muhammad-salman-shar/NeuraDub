package com.neurasamu.build.neura_dub.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (isVideoMode && allowMultiSelect) {
                                "Tap multiple photos or videos to build timeline"
                            } else {
                                "${filteredItems.size} items available"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp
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

            // Top Filter Tabs: All | Videos | Photos (in Visual Media mode)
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

            // Main Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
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
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredItems, key = { it.id }) { item ->
                                val selIndex = selectedList.indexOfFirst { it.id == item.id }
                                VisualMediaGridTile(
                                    item = item,
                                    selectionOrder = if (selIndex >= 0) selIndex + 1 else 0,
                                    onClick = {
                                        if (allowMultiSelect && onMultiMediaSelected != null) {
                                            if (selIndex >= 0) {
                                                selectedList.removeAt(selIndex)
                                            } else if (selectedList.size < 30) {
                                                selectedList.add(item)
                                            }
                                        } else {
                                            onMediaSelected(item)
                                        }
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
    }
}

@Composable
private fun VisualMediaGridTile(
    item: DeviceMediaItem,
    selectionOrder: Int,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri) {
        thumb = DeviceMediaScanner.loadVideoThumbnail(context, item.uri)
    }

    val isSelected = selectionOrder > 0

    Box(
        modifier = Modifier
            .aspectRatio(0.82f)
            .clip(RoundedCornerShape(10.dp))
            .background(StudioSurface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) StudioCyan else StudioBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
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
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Top-right selection badge (1, 2, 3...)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (isSelected) StudioCyan else Color(0x88000000))
                .border(1.5.dp, if (isSelected) Color.White else Color(0xAAFFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Text(
                    text = "$selectionOrder",
                    color = StudioBg,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Bottom badge: PHOTO or Video Duration
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xB8000000))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (item.isPhoto) "PHOTO 2s" else formatPickerDur(item.durationMs),
                color = if (item.isPhoto) StudioAmber else Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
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
