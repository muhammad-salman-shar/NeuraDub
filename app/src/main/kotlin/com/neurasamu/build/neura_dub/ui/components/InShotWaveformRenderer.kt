package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.neurasamu.build.neura_dub.audio.InShotWaveformConstants
import com.neurasamu.build.neura_dub.audio.InShotWaveformMath
import com.neurasamu.build.neura_dub.audio.WaveformCalibrationConfig
import com.neurasamu.build.neura_dub.audio.WaveformCalibrationStore
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class ScaledWaveformMetrics(
    val barWidthPx: Float,
    val pitchPx: Float,
    val stripHeightPx: Float,
    val cornerRadiusPx: Float
)

@Composable
fun rememberInShotWaveformMetrics(): ScaledWaveformMetrics {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(320f)
    return remember(screenWidthPx) {
        val scale = (screenWidthPx / InShotWaveformConstants.REF_SCREEN_WIDTH_PX).coerceIn(0.6f, 2.5f)
        ScaledWaveformMetrics(
            barWidthPx = (InShotWaveformConstants.BASE_BAR_WIDTH_PX * scale).roundToInt().coerceAtLeast(2).toFloat(),
            pitchPx = (InShotWaveformConstants.BASE_BAR_PITCH_PX * scale).coerceAtLeast(3f),
            stripHeightPx = (InShotWaveformConstants.BASE_STRIP_HEIGHT_PX * scale).roundToInt().toFloat(),
            cornerRadiusPx = (InShotWaveformConstants.BAR_CORNER_RADIUS_PX * scale).coerceIn(0f, 1f)
        )
    }
}

/**
 * UNIFIED INSHOT WAVEFORM RENDERER — Mode 1: Timeline Strip (Virtualized, Fixed Time Grid)
 *
 * Bar i always sits at its fixed source-time slot (origin + i * pitchPx), so scrolling,
 * trimming, or curtain reveal NEVER causes bars to jump or shimmer.
 * Only bars intersecting `visibleStartPxInClip .. visibleEndPxInClip` are drawn.
 */
@Composable
fun InShotTimelineWaveformCanvas(
    energy10ms: FloatArray?,
    sourceDurationMs: Long,
    trimStartRatio: Float,
    trimEndRatio: Float,
    speed: Float,
    pxPerSec: Float,
    isRecorded: Boolean,
    visibleStartPxInClip: Float,
    visibleEndPxInClip: Float,
    modifier: Modifier = Modifier
) {
    val metrics = rememberInShotWaveformMetrics()
    val calibration by WaveformCalibrationStore.config.collectAsState()

    val refDb = remember(energy10ms, isRecorded, calibration.refPercentile) {
        if (energy10ms != null && energy10ms.isNotEmpty()) {
            InShotWaveformMath.computeClipStableRefDb(energy10ms, isRecorded, calibration.refPercentile)
        } else {
            InShotWaveformConstants.WAVE_RECORD_FIXED_REF_DB
        }
    }

    Canvas(modifier = modifier) {
        val spd = speed.coerceIn(0.1f, 4.0f)
        val pitchPx = metrics.pitchPx.coerceAtLeast(3f)
        val barW = metrics.barWidthPx
        val sourceSecPerTimelineSec = spd.toDouble()
        val sourceWindowSec = (pitchPx / pxPerSec.coerceAtLeast(1f)) * sourceSecPerTimelineSec

        // Left trim offset in timeline pixels from uncropped source start (t = 0)
        val trimStartSourceSec = (trimStartRatio.coerceIn(0f, 1f) * sourceDurationMs) / 1000.0
        val trimStartTimelinePx = ((trimStartSourceSec / spd) * pxPerSec).toFloat()

        // Virtualize: compute only bars visible inside BOTH clip canvas AND viewport window
        val drawStartInClip = visibleStartPxInClip.coerceIn(0f, size.width)
        val drawEndInClip = visibleEndPxInClip.coerceIn(drawStartInClip, size.width)

        val firstBarIdx = floor((trimStartTimelinePx + drawStartInClip) / pitchPx).toInt().coerceAtLeast(0)
        val lastBarIdx = ceil((trimStartTimelinePx + drawEndInClip) / pitchPx).toInt().coerceAtLeast(firstBarIdx)

        val barColor = Color.White.copy(alpha = InShotWaveformConstants.BAR_ALPHA_ACTIVE)
        val cy = size.height * 0.5f

        for (barIdx in firstBarIdx..lastBarIdx) {
            val xInClip = (barIdx * pitchPx) - trimStartTimelinePx
            if (xInClip + barW < 0f || xInClip > size.width) continue

            val heightRatio = if (energy10ms != null && energy10ms.isNotEmpty()) {
                InShotWaveformMath.computeSingleGridBarHeightRatio(
                    meanSquare10ms = energy10ms,
                    barIndex = barIdx,
                    sourceWindowSec = sourceWindowSec,
                    refDb = refDb,
                    config = calibration
                )
            } else {
                InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO
            }

            drawCrispCenteredBar(
                xPx = xInClip,
                centerYPx = cy,
                stripHeightPx = size.height,
                heightRatio = heightRatio,
                barWidthPx = barW,
                cornerRadiusPx = metrics.cornerRadiusPx,
                color = barColor
            )
        }
    }
}

/**
 * UNIFIED INSHOT WAVEFORM RENDERER — Mode 2: Edit Sheet (Full Source Fit, Dimmed Outer Trim)
 *
 * Fits entire source into one row (barCount = width / pitch).
 * Bars outside `trimStartRatio..trimEndRatio` draw at alpha 0.12; inside at alpha 0.30.
 */
@Composable
fun InShotEditSheetWaveformCanvas(
    energy10ms: FloatArray?,
    sourceDurationMs: Long,
    trimStartRatio: Float,
    trimEndRatio: Float,
    isRecorded: Boolean,
    leftPaddingPx: Float,
    usableWidthPx: Float,
    modifier: Modifier = Modifier
) {
    val metrics = rememberInShotWaveformMetrics()
    val calibration by WaveformCalibrationStore.config.collectAsState()

    Canvas(modifier = modifier) {
        val pitchPx = metrics.pitchPx.coerceAtLeast(3f)
        val barW = metrics.barWidthPx
        val usableW = usableWidthPx.coerceAtLeast(pitchPx)
        val barCount = floor(usableW / pitchPx).toInt().coerceAtLeast(1)
        val totalSrcSec = (sourceDurationMs / 1000.0).coerceAtLeast(0.05)
        val windowSec = totalSrcSec / barCount.toDouble()

        val ratios: FloatArray = if (energy10ms != null && energy10ms.isNotEmpty()) {
            InShotWaveformMath.computeBarHeightRatios(
                meanSquare10ms = energy10ms,
                barCount = barCount,
                sourceWindowSec = windowSec,
                isRecorded = isRecorded,
                config = calibration
            )
        } else {
            FloatArray(barCount) { InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO }
        }

        val activeColor = Color.White.copy(alpha = InShotWaveformConstants.BAR_ALPHA_ACTIVE)
        val dimColor = Color.White.copy(alpha = InShotWaveformConstants.BAR_ALPHA_DIMMED)
        val cy = size.height * 0.5f

        for (i in 0 until barCount) {
            val frac = (i + 0.5f) / barCount.toFloat()
            val inside = frac >= trimStartRatio && frac <= trimEndRatio
            val xPx = leftPaddingPx + i * pitchPx
            drawCrispCenteredBar(
                xPx = xPx,
                centerYPx = cy,
                stripHeightPx = size.height,
                heightRatio = ratios[i],
                barWidthPx = barW,
                cornerRadiusPx = metrics.cornerRadiusPx,
                color = if (inside) activeColor else dimColor
            )
        }
    }
}

/**
 * UNIFIED INSHOT WAVEFORM RENDERER — Mode 3: Live Recording (50ms RMS chunks appended right)
 *
 * Uses the EXACT same fixed -24 dBFS reference and bar geometry so there is ZERO visual jump
 * when recording stops and commits to a clip.
 */
@Composable
fun InShotLiveRecordWaveformCanvas(
    liveRms50ms: List<Float>,
    pxPerSec: Float,
    modifier: Modifier = Modifier
) {
    val metrics = rememberInShotWaveformMetrics()
    val calibration by WaveformCalibrationStore.config.collectAsState()

    Canvas(modifier = modifier) {
        if (liveRms50ms.isEmpty()) return@Canvas
        val pitchPx = metrics.pitchPx.coerceAtLeast(3f)
        val barW = metrics.barWidthPx
        val chunkSec = InShotWaveformConstants.LIVE_RECORD_CHUNK_MS / 1000.0
        val totalSec = liveRms50ms.size * chunkSec
        val barCount = ceil((totalSec * pxPerSec) / pitchPx).toInt().coerceAtLeast(1)
        val windowSec = (pitchPx / pxPerSec.coerceAtLeast(1f)).toDouble()
        val barColor = Color.White.copy(alpha = InShotWaveformConstants.BAR_ALPHA_ACTIVE)
        val cy = size.height * 0.5f

        for (i in 0 until barCount) {
            val xPx = i * pitchPx
            if (xPx > size.width) break
            val t0 = i * windowSec
            val t1 = t0 + windowSec
            val idx0 = floor(t0 / chunkSec).toInt().coerceIn(0, liveRms50ms.lastIndex)
            val idx1 = ceil(t1 / chunkSec).toInt().coerceIn(idx0 + 1, liveRms50ms.size)
            var sumSq = 0.0
            for (k in idx0 until idx1) {
                val r = liveRms50ms[k].toDouble().coerceAtLeast(0.0)
                sumSq += r * r
            }
            val rms = kotlin.math.sqrt(sumSq / (idx1 - idx0).coerceAtLeast(1)).toFloat()
            val db = InShotWaveformMath.rmsToDb(rms)
            val heightRatio = InShotWaveformMath.mapDbToHeightRatio(
                barDb = db,
                refDb = InShotWaveformConstants.WAVE_RECORD_FIXED_REF_DB,
                config = calibration
            )
            drawCrispCenteredBar(
                xPx = xPx,
                centerYPx = cy,
                stripHeightPx = size.height,
                heightRatio = heightRatio,
                barWidthPx = barW,
                cornerRadiusPx = metrics.cornerRadiusPx,
                color = barColor
            )
        }
    }
}

private fun DrawScope.drawCrispCenteredBar(
    xPx: Float,
    centerYPx: Float,
    stripHeightPx: Float,
    heightRatio: Float,
    barWidthPx: Float,
    cornerRadiusPx: Float,
    color: Color
) {
    val snappedX = xPx.roundToInt().toFloat()
    val barH = (stripHeightPx * heightRatio).roundToInt().coerceAtLeast(2).toFloat()
    val snappedTop = (centerYPx - barH * 0.5f).roundToInt().toFloat()
    if (cornerRadiusPx <= 0.1f) {
        drawRect(
            color = color,
            topLeft = Offset(snappedX, snappedTop),
            size = Size(barWidthPx, barH)
        )
    } else {
        drawRoundRect(
            color = color,
            topLeft = Offset(snappedX, snappedTop),
            size = Size(barWidthPx, barH),
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
        )
    }
}
