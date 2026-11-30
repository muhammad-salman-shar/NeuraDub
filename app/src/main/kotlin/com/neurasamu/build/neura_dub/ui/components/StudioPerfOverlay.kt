package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.model.PerfTelemetryState
import com.neurasamu.build.neura_dub.ui.theme.StudioAmber
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioGreen
import com.neurasamu.build.neura_dub.ui.theme.StudioRose
import kotlin.math.abs

@Composable
fun StudioPerfOverlay(
    perf: PerfTelemetryState,
    modifier: Modifier = Modifier
) {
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
            .background(Color.Black.copy(alpha = 0.80f))
            .border(1.dp, StudioCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "DEV PERF TELEMETRY (${if (perf.usingProxy) "PROXY 960p CFR" else "DIRECT"})",
            color = StudioCyan,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "SRC: ${meta.codec.substringAfter('/')} ${meta.width}x${meta.height} @ ${String.format("%.1f", meta.fps)}fps ${String.format("%.1f", meta.bitrateMbps)}Mbps [${if (meta.isVfr) "VFR" else "CFR"}]",
            color = Color.White,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "TTFF: ${perf.timeToFirstFrameMs}ms | Ready: ${perf.canPlayThroughMs}ms",
                color = Color(0xFFCCCCCC),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Drops: ${perf.droppedFrames} | Seeks: ${perf.seekCount}",
                color = if (perf.droppedFrames > 5) StudioAmber else Color(0xFFCCCCCC),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "rAF: ${String.format("%.1f", perf.rafAverageMs)}ms",
                color = rafColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Text(
            text = "AV Drift (Video vs 48kHz Audio Clock): ${if (perf.avDriftMs >= 0) "+" else ""}${perf.avDriftMs}ms",
            color = driftColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
