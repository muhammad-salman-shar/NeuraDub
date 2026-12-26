package com.neurasamu.build.neura_dub.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.neurasamu.build.neura_dub.ui.components.StudioModernSlider as Slider
import com.neurasamu.build.neura_dub.ui.components.StudioSliderDefaults as SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.roundToInt

object RecordBoothConstants {
    const val HOLD_THRESHOLD_MS = 300L
    const val TIMER_COUNTDOWN_SECONDS = 3
    const val SYNC_OFFSET_MIN_MS = -500
    const val SYNC_OFFSET_MAX_MS = 500
}

/**
 * 100% InShot-style Record Booth Panel:
 * - Ready: "Record (?)" + right ✓ | Left: Solo/OFF | Center: 66dp white-ring red circle | Right: Timer (3s/OFF)
 * - Recording: "Record" only | Center: white-ring red stop square (■)
 * - Take Recorded: Left ✕ (discard) & ↺ (reset/re-record) | Center "Record (?)" | Right ✓ (save)
 */
@Composable
fun RecordBoothPanel(
    isMicWarmed: Boolean,
    isRecording: Boolean,
    hasRecordedTake: Boolean = false,
    countdownSeconds: Int,
    timerEnabled: Boolean,
    muteOthersWhileRecording: Boolean,
    syncOffsetMs: Int,
    onWarmUpMic: () -> Unit,
    onReleaseMicWarmUp: () -> Unit,
    onToggleTimer: () -> Unit,
    onToggleMuteOthers: (Boolean) -> Unit,
    onSetSyncOffsetMs: (Int) -> Unit,
    onStartRecordingImmediate: () -> Unit,
    onStartRecordingWithTimer: () -> Unit,
    onCancelCountdown: () -> Unit,
    onStopRecording: () -> Unit,
    onResetRecording: () -> Unit = {},
    onCancelAndClose: () -> Unit = {},
    onPermissionDeniedBanner: () -> Unit,
    onClosePanel: () -> Unit
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onWarmUpMic() else onPermissionDeniedBanner()
    }

    LaunchedEffect(hasMicPermission) {
        if (hasMicPermission) onWarmUpMic()
    }
    DisposableEffect(Unit) {
        onDispose { onReleaseMicWarmUp() }
    }

    var showSyncDrawer by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    val btnScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1.0f,
        animationSpec = tween(durationMillis = 130),
        label = "inShotRecScale"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E1E1E))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // TOP ROW: [✕] [↺] (when take recorded) | "Record (?)" | [✓] (when not actively recording)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        ) {
            if (!isRecording && hasRecordedTake) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onCancelAndClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = StudioIcons.CloseCross, contentDescription = "Discard", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onResetRecording),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = StudioIcons.ResetArrow, contentDescription = "Reset", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clickable(enabled = !isRecording) { showSyncDrawer = !showSyncDrawer },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (countdownSeconds > 0) "Record (${countdownSeconds}s)" else "Record",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!isRecording) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .border(1.dp, Color(0xFF6A6A6A), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("?", color = Color(0xFF8A8A8A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (!isRecording) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClosePanel),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = StudioIcons.CheckMark, contentDescription = "Confirm", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        // CENTER CONTROLS ROW: [Solo/OFF]   [ 66dp White Ring Red Circle / Square ]   [Timer OFF/3s]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Left: Mute-others / Solo Rec toggle
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleMuteOthers(!muteOthersWhileRecording) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (muteOthersWhileRecording) StudioIcons.VolumeOff else StudioIcons.VolumeOn,
                        contentDescription = "Solo Rec",
                        tint = if (muteOthersWhileRecording) StudioCyan else Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = if (muteOthersWhileRecording) "SOLO" else "OFF",
                        color = if (muteOthersWhileRecording) StudioCyan else Color(0xFF9E9E9E),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Center: 66dp InShot White-Ring Record/Stop Button
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .graphicsLayer {
                        scaleX = btnScale
                        scaleY = btnScale
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF1E1E1E))
                    .border(2.5.dp, Color.White, CircleShape)
                    .pointerInput(hasMicPermission, timerEnabled, isRecording) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            isPressed = true
                            val downMs = System.currentTimeMillis()
                            if (!hasMicPermission) {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                isPressed = false
                                return@awaitEachGesture
                            }
                            var startedByHold = false
                            val wasAlreadyRecording = isRecording
                            if (!wasAlreadyRecording && !timerEnabled) {
                                onStartRecordingImmediate()
                                startedByHold = true
                            }
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                if (ch == null || !ch.pressed) break
                                ch.consume()
                            }
                            isPressed = false
                            val heldMs = System.currentTimeMillis() - downMs
                            if (wasAlreadyRecording) {
                                onStopRecording()
                            } else if (timerEnabled) {
                                onStartRecordingWithTimer()
                            } else if (startedByHold && heldMs >= 260L) {
                                onStopRecording()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isRecording) 24.dp else 52.dp)
                        .clip(if (isRecording) RoundedCornerShape(5.dp) else CircleShape)
                        .background(Color(0xFFF03E3E))
                )
            }

            // Right: Countdown Timer toggle (hidden during active recording just like 1000200987)
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isRecording) {
                        if (countdownSeconds > 0) onCancelCountdown() else onToggleTimer()
                    }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!isRecording) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (countdownSeconds > 0) {
                            Text(
                            text = "${countdownSeconds}s",
                            color = if (timerEnabled || countdownSeconds > 0) StudioCyan else Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        } else {
                            Icon(imageVector = StudioIcons.TimerClock, contentDescription = "Timer", tint = if (timerEnabled || countdownSeconds > 0) StudioCyan else Color.White, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = if (timerEnabled) "3s ON" else "OFF",
                            color = if (timerEnabled) StudioCyan else Color(0xFF9E9E9E),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(24.dp))
                }
            }
        }

        // Collapsible Mic Sync Drawer (opens when tapping "Record ?")
        if (showSyncDrawer && !isRecording) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioSurfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Sync ${if (syncOffsetMs >= 0) "+" else ""}${syncOffsetMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Slider(
                    value = syncOffsetMs.toFloat(),
                    onValueChange = { onSetSyncOffsetMs(it.roundToInt()) },
                    valueRange = -300f..300f,
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCyan,
                        activeTrackColor = StudioCyan,
                        inactiveTrackColor = StudioSurfaceHighest
                    )
                )
            }
        }
    }
}
