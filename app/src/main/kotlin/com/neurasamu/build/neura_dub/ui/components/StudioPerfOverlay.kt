package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.audio.WaveformCalibrationStore
import com.neurasamu.build.neura_dub.model.PerfTelemetryState
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs

@Composable
fun StudioPerfOverlay(
    perf: PerfTelemetryState,
    onToggleHitTestOverlay: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(1) } // 0 = Perf, 1 = Timeline Debug
    val tlDebug by TimelineDebugStore.state.collectAsState()

    // Step 0: Refresh Timeline Debug metrics every 200ms
    LaunchedEffect(Unit) {
        while (isActive) {
            TimelineDebugStore.publishNow()
            delay(200L)
        }
    }

    val meta = perf.sourceMeta
    val driftColor = when {
        abs(perf.avDriftMs) > 80L -> StudioRose
        abs(perf.avDriftMs) > 30L -> StudioAmber
        else -> StudioGreen
    }
    val rafColor = if (perf.rafAverageMs > 22f) StudioAmber else StudioGreen

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.86f))
            .border(1.dp, StudioCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Perf Telemetry", "Timeline Debug").forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) StudioCyan.copy(alpha = 0.24f) else Color(0xFF1D222D))
                        .border(1.dp, if (active) StudioCyan else Color(0xFF3A3F4B), RoundedCornerShape(5.dp))
                        .clickable { selectedTab = idx }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = label,
                        color = if (active) StudioCyan else Color(0xFFCCCCCC),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        if (selectedTab == 1) {
            val diffAlert = tlDebug.maxClockDiffMs > 16L || !tlDebug.scrollEndAssertionOk
            val diffColor = if (diffAlert) StudioRose else StudioGreen

            Text(
                text = String.format(
                    Locale.US,
                    "1.Scroll: %.3fs (%dms) | 2.Label: %.3fs (%dms)",
                    tlDebug.scrollTimeMs / 1000f, tlDebug.scrollTimeMs,
                    tlDebug.labelTimeMs / 1000f, tlDebug.labelTimeMs
                ),
                color = Color.White,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = String.format(
                    Locale.US,
                    "3.Video: %.3fs | 4.AudioCtx: %.3fs | 5.RulerTick: %.3fs",
                    tlDebug.videoCurrentTimeMs / 1000f,
                    tlDebug.audioCtxTimeMs / 1000f,
                    tlDebug.rulerTickTimeMs / 1000f
                ),
                color = Color(0xFFDDDDDD),
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "6.MaxDiff: ${tlDebug.maxClockDiffMs}ms (limit <=16ms) | ScrollEnd: ${if (tlDebug.scrollEndAssertionOk) "OK (<1f)" else "FAIL >16ms!"}",
                color = diffColor,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "7.StateIDs(${tlDebug.stateClipIds.size}) vs RenderIDs(${tlDebug.renderedNodeIds.size}) | Orphans: ${tlDebug.orphanCount}",
                color = if (tlDebug.orphanCount > 0) StudioRose else StudioGreen,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "8.Selected: ${tlDebug.selectedClipId} | PX/s=${String.format(Locale.US, "%.2f", tlDebug.pxPerSec)} playheadX=${String.format(Locale.US, "%.1f", tlDebug.playheadXPx)}",
                color = StudioAmber,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "9.TouchHit: ${tlDebug.lastTouchHitTest}",
                color = StudioCyan,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        } else {
            Text(
                text = "DEV PERF (${if (perf.usingProxy) "PROXY 540p CFR" else "DIRECT"}) • ${meta.codec.substringAfter('/')} ${meta.width}x${meta.height} @ ${String.format(Locale.US, "%.1f", meta.fps)}fps",
                color = StudioCyan,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "Drops: %.1f%% (%d) | Seeks: %d", perf.droppedFramePercent, perf.droppedFrames, perf.seekCount),
                    color = if (perf.droppedFramePercent > 3f) StudioRose else Color(0xFFCCCCCC),
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = String.format(Locale.US, "rAF: %.1fms | AV: %+dms", perf.rafAverageMs, perf.avDriftMs),
                    color = driftColor,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleHitTestOverlay() },
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (perf.hitTestOverlayEnabled) "◉ HIT-TEST: ON" else "○ HIT-TEST: OFF",
                    color = if (perf.hitTestOverlayEnabled) StudioGreen else Color(0xFFCCCCCC),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TTFF: ${perf.timeToFirstFrameMs}ms | rAF: ${String.format(Locale.US, "%.1f", perf.rafAverageMs)}ms",
                    color = rafColor,
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
