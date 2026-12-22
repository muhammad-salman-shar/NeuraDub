package com.neurasamu.build.neura_dub.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.neurasamu.build.neura_dub.data.DeviceMediaItem
import com.neurasamu.build.neura_dub.data.DeviceMediaScanner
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
import java.util.Locale

private data class UnifiedAudioRow(
    val id: String,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val pathOrUri: String,
    val isContentUri: Boolean,
    val sourceItem: MusicLibraryItem
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMusicBottomSheet(
    libraryItems: List<MusicLibraryItem>,
    onBrowseAudioPicked: (Uri) -> Unit,
    onExtractAudioFromVideo: (Uri) -> Unit = {},
    onOpenInAppExtractVideoPicker: (() -> Unit)? = null,
    onUseMusicItem: (MusicLibraryItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var deviceAudios by remember { mutableStateOf<List<DeviceMediaItem>>(emptyList()) }
    var isScanningDevice by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            permissionLauncher.launch(audioPermission)
        }
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            isScanningDevice = true
            deviceAudios = DeviceMediaScanner.loadAllDeviceAudios(context)
            isScanningDevice = false
        }
    }

    val allRows = remember(libraryItems, deviceAudios, searchQuery) {
        val merged = mutableListOf<UnifiedAudioRow>()
        for (lib in libraryItems) {
            merged.add(
                UnifiedAudioRow(
                    id = "lib_${lib.id}",
                    title = lib.title,
                    durationMs = lib.durationMs,
                    sizeBytes = File(lib.localFilePath).takeIf { it.exists() }?.length() ?: 0L,
                    pathOrUri = lib.localFilePath,
                    isContentUri = false,
                    sourceItem = lib
                )
            )
        }
        for (dev in deviceAudios) {
            val cleanTitle = dev.title.substringBeforeLast('.').ifBlank { dev.title }
            val item = MusicLibraryItem(
                id = "dev_${dev.id}",
                title = cleanTitle,
                localFilePath = dev.uri.toString(),
                durationMs = dev.durationMs.coerceAtLeast(500L),
                addedAtMs = dev.dateAddedSec * 1000L
            )
            merged.add(
                UnifiedAudioRow(
                    id = "dev_${dev.id}",
                    title = cleanTitle,
                    durationMs = dev.durationMs,
                    sizeBytes = dev.sizeBytes,
                    pathOrUri = dev.uri.toString(),
                    isContentUri = true,
                    sourceItem = item
                )
            )
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) merged else merged.filter { it.title.contains(q, ignoreCase = true) }
    }

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingItemId by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }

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

    fun togglePreviewFor(row: UnifiedAudioRow) {
        if (playingItemId == row.id && previewPlayer != null) {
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

        stopAndReleasePreview()
        val mp = MediaPlayer()
        previewPlayer = mp
        playingItemId = row.id
        previewProgress = 0f
        try {
            if (row.isContentUri) {
                mp.setDataSource(context, Uri.parse(row.pathOrUri))
            } else {
                val f = File(row.pathOrUri)
                if (!f.exists()) {
                    stopAndReleasePreview()
                    return
                }
                FileInputStream(f).use { fis -> mp.setDataSource(fis.fd) }
            }
            mp.setOnPreparedListener { prepared ->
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
        onDispose { stopAndReleasePreview() }
    }

    LaunchedEffect(playingItemId, isPreviewPlaying) {
        while (isActive && isPreviewPlaying && previewPlayer != null) {
            val mp = previewPlayer ?: break
            try {
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceIn(0, dur)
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

    val videoExtractLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            stopAndReleasePreview()
            onExtractAudioFromVideo(uri)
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
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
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
                        text = "Device Audio (${allRows.size}) | Tap row to preview, tap Use to add",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            stopAndReleasePreview()
                            if (onOpenInAppExtractVideoPicker != null) {
                                onOpenInAppExtractVideoPicker()
                            } else {
                                videoExtractLauncher.launch(arrayOf("video/*"))
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Extract",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = StudioIcons.Folder,
                            contentDescription = "Browse Files",
                            tint = StudioBg,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Browse",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioBg,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(StudioCyan),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { innerTextField ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search device audio by name...",
                                        color = TextMuted,
                                        fontSize = 13.sp
                                    )
                                }
                                innerTextField()
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(imageVector = StudioIcons.CloseCross, contentDescription = "Close", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = StudioBorder)
            Spacer(modifier = Modifier.height(8.dp))

            if (!hasAudioPermission && allRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Audio permission needed to list device songs",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow audio access to browse all MP3/M4A/WAV files on your phone instantly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(
                            onClick = { permissionLauncher.launch(audioPermission) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Allow", color = StudioBg, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (allRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isScanningDevice) "Scanning device audio..." else "No audio files found",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(allRows, key = { it.id }) { row ->
                        val isActiveRow = (playingItemId == row.id)
                        val isRowPlaying = isActiveRow && isPreviewPlaying
                        val durSec = (row.durationMs / 1000L).coerceAtLeast(1L)
                        val durLabel = String.format(Locale.US, "%02d:%02d", durSec / 60L, durSec % 60L)
                        val sizeLabel = if (row.sizeBytes > 0L) {
                            String.format(Locale.US, " | %.1f MB", row.sizeBytes / (1024f * 1024f))
                        } else ""

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { togglePreviewFor(row) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isActiveRow) StudioSurfaceHighest else StudioSurface,
                            border = BorderStroke(
                                1.dp,
                                if (isActiveRow) StudioCyan.copy(alpha = 0.55f) else StudioBorder
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isRowPlaying) StudioRose else StudioCyan.copy(alpha = 0.2f))
                                            .clickable { togglePreviewFor(row) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(imageVector = if (isRowPlaying) StudioIcons.Pause else StudioIcons.Play, contentDescription = if (isRowPlaying) "Pause" else "Play", tint = if (isRowPlaying) Color.White else StudioCyan, modifier = Modifier.size(16.dp))
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$durLabel$sizeLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            stopAndReleasePreview()
                                            onUseMusicItem(row.sourceItem)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Use",
                                            color = StudioBg,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (isActiveRow) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(StudioBorder)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(previewProgress)
                                                .fillMaxHeight()
                                                .background(StudioCyan)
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
}
