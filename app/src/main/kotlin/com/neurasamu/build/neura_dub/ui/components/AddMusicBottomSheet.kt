package com.neurasamu.build.neura_dub.ui.components

import android.media.MediaPlayer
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.neurasamu.build.neura_dub.model.MusicLibraryItem
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.io.FileInputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMusicBottomSheet(
    libraryItems: List<MusicLibraryItem>,
    onBrowseAudioPicked: (Uri) -> Unit,
    onUseMusicItem: (MusicLibraryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingItemId by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var previewDurationMs by remember { mutableStateOf(1L) }

    fun stopAndReleasePreview() {
        val mp = previewPlayer
        previewPlayer = null
        isPreviewPlaying = false
        playingItemId = null
        previewProgress = 0f
        if (mp != null) {
            try { mp.stop() } catch (_: Exception) {}
            try { mp.release() } catch (_: Exception) {}
        }
    }

    fun togglePreviewFor(item: MusicLibraryItem) {
        if (playingItemId == item.id && previewPlayer != null) {
            val mp = previewPlayer ?: return
            try {
                if (mp.isPlaying) {
                    mp.pause()
                    isPreviewPlaying = false
                } else {
                    mp.start()
                    isPreviewPlaying = true
                }
            } catch (_: Exception) {
                stopAndReleasePreview()
            }
            return
        }

        // Stop any previous preview before starting a new one
        stopAndReleasePreview()

        val f = File(item.localFilePath)
        if (!f.exists()) return
        val mp = MediaPlayer()
        previewPlayer = mp
        playingItemId = item.id
        previewProgress = 0f
        previewDurationMs = item.durationMs.coerceAtLeast(1L)
        try {
            FileInputStream(f).use { fis ->
                mp.setDataSource(fis.fd)
            }
            mp.setOnPreparedListener { prepared ->
                previewDurationMs = prepared.duration.toLong().coerceAtLeast(1L)
                prepared.start()
                isPreviewPlaying = true
            }
            mp.setOnCompletionListener {
                isPreviewPlaying = false
                previewProgress = 0f
                try { mp.seekTo(0) } catch (_: Exception) {}
            }
            mp.setOnErrorListener { _, _, _ ->
                stopAndReleasePreview()
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            stopAndReleasePreview()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAndReleasePreview()
        }
    }

    LaunchedEffect(playingItemId, isPreviewPlaying) {
        while (isActive && isPreviewPlaying && previewPlayer != null) {
            val mp = previewPlayer ?: break
            try {
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceIn(0, dur)
                previewDurationMs = dur.toLong()
                previewProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            } catch (_: Exception) {
            }
            delay(50L)
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onBrowseAudioPicked(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopAndReleasePreview()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = StudioSurfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(StudioBorder)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.80f)
                .padding(horizontal = 16.dp)
        ) {
            // Top Header: Title "Add Music" + Top-Right "Browse" (Folder icon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Add Music",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Library (${libraryItems.size}) • Tap row to preview, tap Use to add",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Button(
                    onClick = {
                        audioPickerLauncher.launch(
                            arrayOf(
                                "audio/*",
                                "audio/mpeg",
                                "audio/mp4",
                                "audio/x-wav",
                                "audio/wav",
                                "audio/aac",
                                "audio/ogg",
                                "audio/flac"
                            )
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = StudioIcons.Folder,
                        contentDescription = "Browse Files",
                        tint = StudioBg,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Browse",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioBg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            HorizontalDivider(color = StudioBorder)
            Spacer(modifier = Modifier.height(10.dp))

            if (libraryItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.Waveform,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Your Music Library is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap Browse to import MP3, M4A, WAV, AAC, OGG, or FLAC files into app storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(libraryItems, key = { it.id }) { item ->
                        val isActiveRow = (playingItemId == item.id)
                        val isRowPlaying = isActiveRow && isPreviewPlaying

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { togglePreviewFor(item) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActiveRow) StudioSurfaceHighest else StudioSurface,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isActiveRow) StudioCyan.copy(alpha = 0.55f) else StudioBorder
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // LEFT: Single circular Play/Pause toggle button
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (isRowPlaying) StudioCyan else Color(0xFF2E3748))
                                            .clickable { togglePreviewFor(item) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isRowPlaying) StudioIcons.Pause else StudioIcons.Play,
                                            contentDescription = if (isRowPlaying) "Pause Preview" else "Play Preview",
                                            tint = if (isRowPlaying) StudioBg else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    // CENTER: Track title & duration
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = formatMusicDuration(item.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActiveRow) StudioCyan else TextSecondary
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    // RIGHT: "Use" pill button (ONLY way to add track to timeline)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(StudioRose)
                                            .clickable {
                                                stopAndReleasePreview()
                                                onUseMusicItem(item)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Use",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // Thin seekable progress bar under the currently active preview row
                                if (isActiveRow) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Slider(
                                        value = previewProgress,
                                        onValueChange = { ratio ->
                                            previewProgress = ratio
                                            val mp = previewPlayer
                                            if (mp != null) {
                                                try {
                                                    mp.seekTo((ratio * previewDurationMs).toInt())
                                                } catch (_: Exception) {
                                                }
                                            }
                                        },
                                        valueRange = 0f..1f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(20.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = StudioCyan,
                                            activeTrackColor = StudioCyan,
                                            inactiveTrackColor = StudioBorder
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatMusicDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%d:%02d", mins, secs)
}
