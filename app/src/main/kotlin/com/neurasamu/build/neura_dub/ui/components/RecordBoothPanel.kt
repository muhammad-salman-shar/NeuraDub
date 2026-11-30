package com.neurasamu.build.neura_dub.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioBorder
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceElevated
import com.neurasamu.build.neura_dub.ui.theme.StudioSurfaceHighest
import com.neurasamu.build.neura_dub.ui.theme.TextMuted
import com.neurasamu.build.neura_dub.ui.theme.TextPrimary
import com.neurasamu.build.neura_dub.ui.theme.TextSecondary
import kotlin.math.roundToInt

object RecordBoothConstants {
    const val HOLD_THRESHOLD_MS = 300L
    const val TIMER_COUNTDOWN_SECONDS = 3
    const val SYNC_OFFSET_MIN_MS = -500
    const val SYNC_OFFSET_MAX_MS = 500
}

@Composable
fun RecordBoothPanel(
    isMicWarmed: Boolean,
    isRecording: Boolean,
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
    var permissionDenied by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        permissionDenied = !granted
        if (granted) {
            onWarmUpMic()
        } else {
            onPermissionDeniedBanner()
        }
    }

    // Request mic permission ONCE on panel open & warm up raw 48kHz AudioRecord stream
    LaunchedEffect(Unit) {
        if (hasMicPermission) {
            onWarmUpMic()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onReleaseMicWarmUp()
        }
    }

    val latestIsRecording by rememberUpdatedState(isRecording)
    val latestCountdown by rememberUpdatedState(countdownSeconds)
    val latestTimerEnabled by rememberUpdatedState(timerEnabled)
    val latestMicWarmed by rememberUpdatedState(isMicWarmed)
    val latestHasPerm by rememberUpdatedState(hasMicPermission)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (permissionDenied && !hasMicPermission) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioRose.copy(alpha = 0.16f))
                    .border(1.dp, StudioRose.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Mic permission denied. Enable it in App Settings.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioRose),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Settings", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Main Row: TIMER Toggle (Left) | BIG RED RECORD BUTTON (Center) | CLOSE X (Right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // TIMER Toggle Button (ON = "3s" amber badge, OFF = grey)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (timerEnabled) StudioAmber.copy(alpha = 0.22f) else StudioSurfaceHighest)
                    .border(
                        1.dp,
                        if (timerEnabled) StudioAmber else StudioBorder,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable(enabled = !isRecording) { onToggleTimer() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = StudioIcons.Timer,
                        contentDescription = "3s Timer Toggle",
                        tint = if (timerEnabled) StudioAmber else TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (timerEnabled) "3s" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (timerEnabled) StudioAmber else TextMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // CENTER: BIG RED ROUND RECORD BUTTON (SINGLE UNIFIED POINTER GESTURE HANDLER)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                !hasMicPermission || !isMicWarmed -> Color(0xFF4A252A)
                                isRecording -> StudioRose
                                else -> Color(0xFFE53935)
                            }
                        )
                        .border(
                            width = 3.dp,
                            color = if (isRecording) Color.White else Color(0xFFFF8A80),
                            shape = CircleShape
                        )
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()

                                if (!latestHasPerm) {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }
                                if (!latestMicWarmed) {
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }

                                // If counting down -> tap cancels countdown immediately
                                if (latestCountdown > 0) {
                                    onCancelCountdown()
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }

                                // If already recording (tap mode) -> tap stops recording
                                if (latestIsRecording) {
                                    onStopRecording()
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }

                                // TIMER ON -> start 3-2-1 countdown (tap mode, hold ignored)
                                if (latestTimerEnabled) {
                                    onStartRecordingWithTimer()
                                    waitForUpOrCancellation()
                                    return@awaitEachGesture
                                }

                                // TIMER OFF -> start immediately on pointerdown
                                val downTimeMs = System.currentTimeMillis()
                                onStartRecordingImmediate()

                                // Wait for pointerup OR pointercancel (both treated identically)
                                waitForUpOrCancellation()
                                val pressDurationMs = System.currentTimeMillis() - downTimeMs

                                // >= 300ms = Hold mode -> stop on release
                                // < 300ms = Tap mode -> keep recording until next tap
                                if (pressDurationMs >= RecordBoothConstants.HOLD_THRESHOLD_MS) {
                                    onStopRecording()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        !isMicWarmed && hasMicPermission -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = Color.White,
                                strokeWidth = 2.2.dp
                            )
                        }
                        countdownSeconds > 0 -> {
                            Text(
                                text = countdownSeconds.toString(),
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        isRecording -> {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.White)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = StudioIcons.MicStudio,
                                contentDescription = "Record Voice",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (isRecording) "Tap to stop" else "Tap to record · Hold to talk",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isRecording) StudioRose else TextSecondary,
                    fontSize = 10.sp
                )
            }

            // CLOSE X Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceHighest)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .clickable {
                        if (isRecording) onStopRecording()
                        onClosePanel()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.Close,
                    contentDescription = "Close Record Panel",
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Setting: "Mute others while recording" (default ON) + Bluetooth Sync Offset (-500..+500ms)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioSurfaceElevated)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Mute others while recording",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
            Switch(
                checked = muteOthersWhileRecording,
                onCheckedChange = onToggleMuteOthers,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioBg,
                    checkedTrackColor = StudioCyan,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = StudioSurfaceHighest
                )
            )
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Sync offset (${if (syncOffsetMs >= 0) "+" else ""}$syncOffsetMs ms)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Wired headphones recommended (BT adds 150-300ms)",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioCyan,
                    fontSize = 9.sp
                )
            }
            Slider(
                value = syncOffsetMs.toFloat(),
                onValueChange = { onSetSyncOffsetMs(it.roundToInt()) },
                valueRange = RecordBoothConstants.SYNC_OFFSET_MIN_MS.toFloat()..RecordBoothConstants.SYNC_OFFSET_MAX_MS.toFloat(),
                modifier = Modifier.height(24.dp),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCyan,
                    activeTrackColor = StudioCyan,
                    inactiveTrackColor = StudioSurfaceHighest
                )
            )
        }
    }
}
