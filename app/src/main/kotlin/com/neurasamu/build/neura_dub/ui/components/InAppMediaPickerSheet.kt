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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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

@Composable
fun InAppMediaPickerWindow(
    isVideoMode: Boolean,
    title: String,
    showRecordVoiceButton: Boolean,
    onDismiss: () -> Unit,
    onMediaSelected: (DeviceMediaItem) -> Unit,
    onRecordVoiceClick: () -> Unit
) {
    val context = LocalContext.current
    val requiredPermission = remember(isVideoMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (isVideoMode) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember(requiredPermission) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    var mediaItems by remember { mutableStateOf<List<DeviceMediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(hasPermission, isVideoMode) {
        if (!hasPermission) {
            isLoading = false
            permLauncher.launch(requiredPermission)
        } else {
            isLoading = true
            mediaItems = if (isVideoMode) {
                DeviceMediaScanner.loadAllDeviceVideos(context)
            } else {
                DeviceMediaScanner.loadAllDeviceAudios(context)
            }
            isLoading = false
        }
    }

    val filteredItems = remember(mediaItems, searchQuery) {
        if (searchQuery.isBlank()) mediaItems
        else mediaItems.filter { it.title.contains(searchQuery.trim(), ignoreCase = true) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onDismiss),
                        shape = RoundedCornerShape(11.dp),
                        color = StudioSurfaceElevated,
                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = StudioIcons.BackArrow,
                                contentDescription = "Close",
                                tint = TextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${filteredItems.size} ${if (isVideoMode) "Videos" else "Audio Files"} • Latest to Oldest",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isVideoMode) StudioCyan else StudioAmber
                        )
                    }
                }
            }

            // Direct Record Voiceover Button inside Audio Browser Window
            if (showRecordVoiceButton) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onRecordVoiceClick),
                    shape = RoundedCornerShape(14.dp),
                    color = StudioAmber.copy(alpha = 0.16f),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, StudioAmber)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(StudioAmber),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = StudioIcons.MicStudio,
                                    contentDescription = "Record Voice",
                                    tint = StudioBg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Record Voiceover Now",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Open studio mic booth directly without picking a file",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioAmber
                                )
                            }
                        }
                        Text(
                            text = "REC ●",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioRose,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Quick Search Filter
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                placeholder = {
                    Text(
                        text = if (isVideoMode) "Search all videos..." else "Search all audio files...",
                        color = TextMuted
                    )
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (!hasPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isVideoMode) "Allow Video Access" else "Allow Audio Access",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Grant storage access so SaMuDub can display all your saved ${if (isVideoMode) "videos" else "audio tracks"} right here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { permLauncher.launch(requiredPermission) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                        ) {
                            Text("Allow Access", color = StudioBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = if (isVideoMode) StudioCyan else StudioAmber)
                }
            } else if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isVideoMode) "No videos found on device." else "No audio files found on device.",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary
                    )
                }
            } else if (isVideoMode) {
                // Clean 3-Column InShot-Style All-Videos Grid (Latest to Oldest, No Folders)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        VideoGridTile(
                            item = item,
                            onClick = { onMediaSelected(item) }
                        )
                    }
                }
            } else {
                // Clean All-Audio Flat List (Latest to Oldest, No Folders)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        AudioListTile(
                            item = item,
                            onClick = { onMediaSelected(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoGridTile(
    item: DeviceMediaItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id) {
        thumb = DeviceMediaScanner.loadVideoThumbnail(context, item)
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.VideoFilm,
                    contentDescription = null,
                    tint = StudioCyan.copy(alpha = 0.7f),
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Bottom gradient bar with duration & filename
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatMediaDuration(item.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun AudioListTile(
    item: DeviceMediaItem,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = StudioSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioAmber.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Waveform,
                    contentDescription = null,
                    tint = StudioAmber,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${formatMediaDuration(item.durationMs)} • ${formatFileSize(item.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioAmber)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Use",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioBg,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun formatMediaDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(1L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%02d:%02d", mins, secs)
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Audio"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.0f KB", kb)
    return String.format("%.1f MB", kb / 1024.0)
}
