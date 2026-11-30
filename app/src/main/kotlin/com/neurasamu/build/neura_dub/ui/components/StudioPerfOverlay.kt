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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.neurasamu.build.neura_dub.audio.WaveformCalibrationStore
import java.util.Locale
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

        var showWaveCalib by remember { mutableStateOf(false) }
        val waveCfg by WaveformCalibrationStore.config.collectAsState()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showWaveCalib = !showWaveCalib }
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (showWaveCalib) "▼ WAVEFORM CALIBRATION DEBUG" else "▶ WAVEFORM CALIBRATION DEBUG",
                color = StudioAmber,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = String.format(Locale.US, "P=%.0f R=%.0fdB C=%.2f", waveCfg.refPercentile, waveCfg.rangeDb, waveCfg.curve),
                color = Color.White,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        if (showWaveCalib) {
            Text(
                text = String.format(
                    Locale.US,
                    "FINAL: WAVE_REF_PERCENTILE=%.1f | WAVE_RANGE_DB=%.1f | WAVE_CURVE=%.2f",
                    waveCfg.refPercentile,
                    waveCfg.rangeDb,
                    waveCfg.curve
                ),
                color = StudioGreen,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Slider(
                value = waveCfg.refPercentile,
                onValueChange = { v -> WaveformCalibrationStore.update { it.copy(refPercentile = v) } },
                valueRange = 5f..95f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = StudioAmber, activeTrackColor = StudioAmber)
            )
            Slider(
                value = waveCfg.rangeDb,
                onValueChange = { v -> WaveformCalibrationStore.update { it.copy(rangeDb = v) } },
                valueRange = 10f..60f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = StudioCyan, activeTrackColor = StudioCyan)
            )
            Slider(
                value = waveCfg.curve,
                onValueChange = { v -> WaveformCalibrationStore.update { it.copy(curve = v) } },
                valueRange = 0.2f..1.5f,
                modifier = Modifier.height(22.dp),
                colors = SliderDefaults.colors(thumbColor = StudioGreen, activeTrackColor = StudioGreen)
            )
        }
    }
}
