package com.neurasamu.build.neura_dub.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.neurasamu.build.neura_dub.ui.theme.StudioViolet
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.ExportResult
import com.neurasamu.build.neura_dub.model.ExportSettings
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.ui.components.StudioIcons
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurface
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ExportScreen(
    project: StudioProject,
    settings: ExportSettings,
    progress: Float,
    stageMessage: String,
    result: ExportResult?,
    errorMessage: String?,
    onCancelOrBackToEditor: () -> Unit,
    onRetryExport: () -> Unit,
    onDoneToHome: () -> Unit,
    onSaveAsMakeItYoursTemplate: () -> String? = { null }
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var templateLinkCopied by remember { mutableStateOf(false) }
    var miniThumb by remember(result?.outputUriString) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(result) {
        if (result != null && !result.format.isAudioOutput) {
            miniThumb = withContext(Dispatchers.IO) {
                StudioExportEngine.extractMiniThumbnail(context, result)
            }
        } else {
            miniThumb = null
        }
    }

    BackHandler {
        onCancelOrBackToEditor()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // TOP BAR
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCancelOrBackToEditor),
                shape = RoundedCornerShape(12.dp),
                color = StudioSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = StudioIcons.BackArrow,
                        contentDescription = "Back to Editor",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = when {
                    errorMessage != null -> "Export Failed"
                    result != null -> "Saved Successfully"
                    else -> "Exporting Master"
                },
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )

            if (result != null) {
                TextButton(onClick = onDoneToHome) {
                    Text("Home", color = StudioCyan, fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }
        }

        // CENTER & BOTTOM CONTENT
        if (errorMessage != null) {
            // ERROR STATE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(StudioSurface)
                    .border(1.dp, StudioRose.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Hardware Encoder Error",
                    style = MaterialTheme.typography.titleLarge,
                    color = StudioRose
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancelOrBackToEditor,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back to Editor", color = TextPrimary)
                    }
                    Button(
                        onClick = onRetryExport,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                    ) {
                        Text("Retry", color = StudioBg, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        } else if (result == null) {
            // ACTIVE HARDWARE ENCODING PROGRESS SCREEN
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(StudioSurface)
                    .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(StudioCyan.copy(alpha = 0.14f))
                        .border(1.5.dp, StudioCyan.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${(progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleLarge,
                        color = StudioCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (settings.format.isAudioOutput) {
                            "${settings.format.title} • 44.1kHz Studio Mix"
                        } else {
                            "${settings.format.title} • ${if (settings.resolutionHeight >= 1440) "2K" else "${settings.resolutionHeight}p"} @ ${settings.fps} FPS"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAmber
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape),
                        color = StudioCyan,
                        trackColor = StudioSurfaceHighest
                    )
                    Text(
                        text = stageMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "Keep screen open while hardware codecs render your master file.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onCancelOrBackToEditor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Cancel Export", color = StudioRose, fontWeight = FontWeight.SemiBold)
            }
        } else {
            // SAVED COMPLETED SCREEN: TOP MINI FRAME + BOTTOM SOCIAL SHARE & SHARE OTHER
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // TOP: CLIP MINI FRAME & FILE DETAILS CARD
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioGreen.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Mini Frame Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF172030), Color(0xFF0E131D))
                                )
                            )
                            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumb = miniThumb
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = "Saved Clip Mini Frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = if (result.format.isAudioOutput) StudioIcons.Waveform else StudioIcons.VideoFilm,
                                    contentDescription = null,
                                    tint = if (result.format.isAudioOutput) StudioAmber else StudioCyan,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = result.format.title.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        // Duration Pill inside Mini Frame
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = String.format("%.1fs", result.durationMs / 1000f),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StudioGreen)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Saved to Gallery",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioGreen
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = result.displayLocation,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${result.resolutionLabel}${if (result.fps > 0) " • ${result.fps} FPS" else ""} • ${formatBytes(result.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                // BOTTOM: SOCIAL SHARE OPTIONS & SHARE OTHER
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "SHARE DIRECTLY TO",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        letterSpacing = 1.1.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SocialShareTile(
                            modifier = Modifier.weight(1f),
                            label = "YouTube",
                            badge = "YT",
                            accent = Color(0xFFFF1744),
                            onClick = {
                                shareExportedMedia(context, result, "com.google.android.youtube")
                            }
                        )
                        SocialShareTile(
                            modifier = Modifier.weight(1f),
                            label = "Instagram",
                            badge = "IG",
                            accent = Color(0xFFE040FB),
                            onClick = {
                                shareExportedMedia(context, result, "com.instagram.android")
                            }
                        )
                        SocialShareTile(
                            modifier = Modifier.weight(1f),
                            label = "TikTok",
                            badge = "TT",
                            accent = StudioCyan,
                            onClick = {
                                shareExportedMedia(context, result, "com.zhiliaoapp.musically")
                            }
                        )
                        SocialShareTile(
                            modifier = Modifier.weight(1f),
                            label = "WhatsApp",
                            badge = "WA",
                            accent = StudioGreen,
                            onClick = {
                                shareExportedMedia(context, result, "com.whatsapp")
                            }
                        )
                    }

                    HorizontalDivider(color = StudioBorder)

                    OutlinedButton(
                        onClick = {
                            val link = onSaveAsMakeItYoursTemplate()
                            if (!link.isNullOrBlank()) {
                                clipboard.setText(AnnotatedString(link))
                                templateLinkCopied = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (templateLinkCopied) "Copied neurasam.com/store Template Link!" else "Save & Copy 'Make It Yours' Link",
                            color = if (templateLinkCopied) StudioGreen else StudioViolet,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = { shareExportedMedia(context, result, null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                    ) {
                        Icon(
                            imageVector = StudioIcons.ExportUpload,
                            contentDescription = "Share Other",
                            tint = StudioBg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Share Other",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioBg,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onCancelOrBackToEditor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Back to Editor", color = TextPrimary)
            }
        }
    }
}

@Composable
private fun SocialShareTile(
    modifier: Modifier = Modifier,
    label: String,
    badge: String,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun shareExportedMedia(
    context: Context,
    result: ExportResult,
    targetPackage: String?
) {
    val uri = Uri.parse(result.outputUriString)
    val baseIntent = Intent(Intent.ACTION_SEND).apply {
        type = result.format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    if (targetPackage != null) {
        val targeted = Intent(baseIntent).apply {
            setPackage(targetPackage)
        }
        try {
            context.startActivity(targeted)
            return
        } catch (_: Exception) {
            // App not installed -> fallback gracefully to Android Share Chooser
        }
    }

    val chooser = Intent.createChooser(baseIntent, "Share ${result.fileName}")
    context.startActivity(chooser)
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB", mb)
}
