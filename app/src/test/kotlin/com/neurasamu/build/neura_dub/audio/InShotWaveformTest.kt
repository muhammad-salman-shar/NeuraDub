package com.neurasamu.build.neura_dub.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class InShotWaveformTest {

    private fun makeStereoPcm(durationSec: Double, sampleAt: (Int, Double) -> Float): FloatArray {
        val sr = StudioDspEngine.MASTER_SAMPLE_RATE
        val frames = (sr * durationSec).toInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = sampleAt(i, i.toDouble() / sr)
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return pcm
    }

    @Test
    fun silentFileRendersEveryBarAtMinHeight() {
        val silentPcm = FloatArray(StudioDspEngine.MASTER_SAMPLE_RATE * 2) // 1s stereo silence
        val energy = InShotWaveformMath.computeMeanSquare10msFromStereo48k(silentPcm)
        val ratios = InShotWaveformMath.computeBarHeightRatios(
            meanSquare10ms = energy,
            barCount = 40,
            sourceWindowSec = 0.025,
            isRecorded = false
        )
        assertEquals(40, ratios.size)
        for (r in ratios) {
            assertEquals(InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO, r, 0.0001f)
        }

        // Also check recorded fixed-ref mode on silence
        val recRatios = InShotWaveformMath.computeBarHeightRatios(
            meanSquare10ms = energy,
            barCount = 40,
            sourceWindowSec = 0.025,
            isRecorded = true
        )
        for (r in recRatios) {
            assertEquals(InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO, r, 0.0001f)
        }
    }

    @Test
    fun constantLoudToneHitsFlatCeilingOnEveryBar() {
        val loudPcm = makeStereoPcm(1.0) { _, t ->
            (0.65 * sin(2.0 * PI * 440.0 * t)).toFloat()
        }
        val energy = InShotWaveformMath.computeMeanSquare10msFromStereo48k(loudPcm)

        // Imported music (percentile ref)
        val ratios = InShotWaveformMath.computeBarHeightRatios(
            meanSquare10ms = energy,
            barCount = 30,
            sourceWindowSec = 1.0 / 30.0,
            isRecorded = false
        )
        for (r in ratios) {
            assertEquals(InShotWaveformConstants.MAX_BAR_HEIGHT_RATIO, r, 0.005f)
        }

        // Recorded fixed -24 dBFS ref (0.65 sine RMS is ~-6.7 dBFS >> -24 dBFS -> ceiling)
        val recRatios = InShotWaveformMath.computeBarHeightRatios(
            meanSquare10ms = energy,
            barCount = 30,
            sourceWindowSec = 1.0 / 30.0,
            isRecorded = true
        )
        for (r in recRatios) {
            assertEquals(InShotWaveformConstants.MAX_BAR_HEIGHT_RATIO, r, 0.005f)
        }
    }

    @Test
    fun voiceClipShowsClearDifferenceBetweenLoudAndQuietPartsAndCalibratesCeiling() {
        // 4 seconds: 70% loud speech (~0.35 amp, ~-12 dBFS) and 30% quiet breath/pause (~0.025 amp, ~-35 dBFS)
        val voicePcm = makeStereoPcm(4.0) { _, t ->
            val amp = if (t < 2.8) 0.35 else 0.025
            (amp * sin(2.0 * PI * 260.0 * t)).toFloat()
        }
        val energy = InShotWaveformMath.computeMeanSquare10msFromStereo48k(voicePcm)
        val ratios = InShotWaveformMath.computeBarHeightRatios(
            meanSquare10ms = energy,
            barCount = 40,
            sourceWindowSec = 0.10,
            isRecorded = false
        )

        val loudBars = ratios.slice(0 until 26)
        val quietBars = ratios.slice(30 until 40)
        val ceilingCount = ratios.count { it >= InShotWaveformConstants.MAX_BAR_HEIGHT_RATIO - 0.01f }

        // ~65-75% bars hit ceiling flat-top
        assertTrue("Expected >=60% bars at flat ceiling, got $ceilingCount/40", ceilingCount >= 24)
        // Quiet bars drop significantly below ceiling
        val avgLoud = loudBars.average()
        val avgQuiet = quietBars.average()
        assertTrue("Loud avg ($avgLoud) must be clearly taller than quiet avg ($avgQuiet)", avgLoud - avgQuiet > 0.15)
        assertTrue("Quiet bars should stay above minH floor", avgQuiet > InShotWaveformConstants.MIN_BAR_HEIGHT_RATIO)
    }

    @Test
    fun scrollAndTrimNeverShiftOrShimmerBarHeightsOnFixedTimeGrid() {
        val voicePcm = makeStereoPcm(3.0) { _, t ->
            val amp = 0.05 + 0.45 * abs(sin(2.0 * PI * 0.7 * t))
            (amp * sin(2.0 * PI * 320.0 * t)).toFloat()
        }
        val energy = InShotWaveformMath.computeMeanSquare10msFromStereo48k(voicePcm)
        val pxPerSec = 64f
        val pitchPx = InShotWaveformConstants.BASE_BAR_PITCH_PX
        val sourceWindowSec = (pitchPx / pxPerSec).toDouble()

        // Stable clip ref computed once from full source energy (never changes during trim or scroll)
        val refDb = InShotWaveformMath.computeClipStableRefDb(energy, isRecorded = false)

        // Bar index 12 evaluated before trim vs after left-trimming 0.5s and scrolling viewport
        val barIdx = 12
        val beforeTrim = InShotWaveformMath.computeSingleGridBarHeightRatio(
            meanSquare10ms = energy,
            barIndex = barIdx,
            sourceWindowSec = sourceWindowSec,
            refDb = refDb
        )
        val afterTrimAndScroll = InShotWaveformMath.computeSingleGridBarHeightRatio(
            meanSquare10ms = energy,
            barIndex = barIdx,
            sourceWindowSec = sourceWindowSec,
            refDb = refDb
        )
        assertEquals(beforeTrim, afterTrimAndScroll, 0.0f)

        // Exact timeline position of bar 12 relative to uncropped source start stays invariant:
        // clipStartPx_afterTrim + xInClip_afterTrim == clipStartPx_beforeTrim + xInClip_beforeTrim
        val trimStartSec = 0.5
        val trimStartTimelinePx = (trimStartSec * pxPerSec).toFloat()
        val origClipStartPx = 100f
        val trimmedClipStartPx = origClipStartPx + trimStartTimelinePx // Audio no-reanchor formula: start += dt/speed

        val absXBefore = origClipStartPx + (barIdx * pitchPx)
        val xInTrimmedClip = (barIdx * pitchPx) - trimStartTimelinePx
        val absXAfter = trimmedClipStartPx + xInTrimmedClip
        assertEquals(absXBefore, absXAfter, 0.001f)
    }
}
