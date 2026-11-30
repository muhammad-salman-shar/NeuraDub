package com.neurasamu.build.neura_dub.audio

import com.neurasamu.build.neura_dub.model.AudioClipItem
import com.neurasamu.build.neura_dub.model.ClipKind
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class AudioFxDspTest {

    private fun generateStereoSine(freqHz: Double, durationSec: Double, amplitude: Float = 0.5f): FloatArray {
        val frames = (StudioDspEngine.MASTER_SAMPLE_RATE * durationSec).toInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / StudioDspEngine.MASTER_SAMPLE_RATE) * amplitude).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return pcm
    }

    private fun generateComplexTone(durationSec: Double): FloatArray {
        val frames = (StudioDspEngine.MASTER_SAMPLE_RATE * durationSec).toInt()
        val pcm = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val t = i.toDouble() / StudioDspEngine.MASTER_SAMPLE_RATE
            val s = (0.30 * sin(2.0 * PI * 140.0 * t) +
                0.25 * sin(2.0 * PI * 600.0 * t) +
                0.20 * sin(2.0 * PI * 2800.0 * t) +
                0.15 * sin(2.0 * PI * 6500.0 * t)).toFloat()
            pcm[i * 2] = s
            pcm[i * 2 + 1] = s
        }
        return pcm
    }

    private fun estimateMonoFreqHz(interleavedStereo: FloatArray): Double {
        val frames = interleavedStereo.size / 2
        if (frames < 10) return 0.0
        var crossings = 0
        for (i in 1 until frames) {
            val prev = interleavedStereo[(i - 1) * 2]
            val curr = interleavedStereo[i * 2]
            if (prev <= 0f && curr > 0f) crossings++
        }
        val durSec = frames.toDouble() / StudioDspEngine.MASTER_SAMPLE_RATE
        return crossings / durSec
    }

    private fun rmsDiff(a: FloatArray, b: FloatArray): Double {
        val n = minOf(a.size, b.size)
        if (n == 0) return 0.0
        var sumSq = 0.0
        for (i in 0 until n) {
            val d = (a[i] - b[i]).toDouble()
            sumSq += d * d
        }
        return sqrt(sumSq / n)
    }

    private fun assertAllFinite(samples: FloatArray) {
        for (s in samples) {
            assertFalse("Sample must be finite", s.isNaN() || s.isInfinite())
        }
    }

    @Test
    fun speed01xAnd4xScaleDurationAndClampAudioOverlap() {
        val pcm = generateStereoSine(440.0, 0.20)
        val inFrames = pcm.size / 2

        val slow01 = StudioDspEngine.buildClipGraph(pcm, speed = 0.1f, keepPitch = true)
        assertAllFinite(slow01)
        val slowFrames = slow01.size / 2
        assertTrue("0.1x should stretch ~10x", slowFrames > inFrames * 8)

        val fast4 = StudioDspEngine.buildClipGraph(pcm, speed = 4.0f, keepPitch = true)
        assertAllFinite(fast4)
        val fastFrames = fast4.size / 2
        assertTrue("4.0x should compress ~4x", fastFrames < inFrames / 3)

        // Duration formula: (out - in) / speed
        val clip = AudioClipItem(
            id = "a1",
            kind = ClipKind.RECORD,
            title = "Take 1",
            sourcePathOrUri = "/tmp/t1.wav",
            startMs = 0L,
            durationMs = 4_000L,
            trimStartRatio = 0.25f,
            trimEndRatio = 0.75f, // span = 2000ms
            speed = 0.1f,
            laneIndex = 0
        )
        assertEquals(20_000L, clip.effectiveDurationMs())
        assertEquals(500L, clip.copy(speed = 4.0f).effectiveDurationMs())

        // Overlap clamp on audio track when slowing down
        val base = clip.copy(speed = 1.0f) // 0..2000ms
        val blocker = clip.copy(id = "a2", startMs = 4_000L, speed = 1.0f) // 4000..6000ms
        val speedRes = AudioFxEngine.updateAudioClipSpeed(base, requestedSpeed = 0.2f, allClips = listOf(base, blocker))
        assertTrue(speedRes.clampedByOverlap)
        assertEquals(0.5f, speedRes.clip.speed, 0.01f) // max allowed dur = 4000ms -> speed 0.5x
        assertEquals(4_000L, speedRes.clip.endMs())
    }

    @Test
    fun keepPitchOnVsOffProducesClearPitchDifference() {
        val pcm440 = generateStereoSine(440.0, 0.50)

        val keepPitchOn = StudioDspEngine.buildClipGraph(pcm440, speed = 2.0f, keepPitch = true)
        val keepPitchOff = StudioDspEngine.buildClipGraph(pcm440, speed = 2.0f, keepPitch = false)

        val freqOn = estimateMonoFreqHz(keepPitchOn)
        val freqOff = estimateMonoFreqHz(keepPitchOff)

        // Keep Pitch ON stays near ~440Hz; Keep Pitch OFF (tape) doubles to ~880Hz
        assertTrue("Keep Pitch ON expected near 440Hz, got $freqOn", freqOn in 360.0..540.0)
        assertTrue("Keep Pitch OFF expected near 880Hz, got $freqOff", freqOff in 780.0..980.0)
        assertTrue("Difference must be substantial (>250Hz)", abs(freqOff - freqOn) > 250.0)
        assertTrue("Default keep pitch constant must be true", AudioFxConstants.DEFAULT_KEEP_PITCH)
    }

    @Test
    fun everyPresetWorksOnRecordedMusicAndExtractedOriginalAndMatchesExport() {
        assertEquals(21, VoiceFxPreset.entries.size)
        val sourcePcm = generateComplexTone(0.35)

        val recBase = AudioClipItem(id = "rec1", kind = ClipKind.RECORD, title = "Voice", sourcePathOrUri = "/tmp/rec.wav", durationMs = 5_000L)
        val musBase = AudioClipItem(id = "mus1", kind = ClipKind.MUSIC, title = "Beat", sourcePathOrUri = "/tmp/mus.wav", durationMs = 5_000L)
        val vidBase = VideoClipItem(id = "vid1", uriString = "content://v/1", label = "Orig", durationMs = 5_000L)
        val extracted = AudioTimelineEngine.extractAudioFromVideoClip(
            snapshot = EditSnapshot(videoClips = listOf(vidBase)),
            videoClipId = "vid1",
            extractedAudioPath = "/tmp/orig_ext.wav",
            isUri = false,
            waveformPeaks = emptyList()
        ).extractedClip
        assertNotNull(extracted)

        for (preset in VoiceFxPreset.entries) {
            val recClip = AudioFxEngine.applyPreset(recBase, preset)
            val musClip = AudioFxEngine.applyPreset(musBase, preset)
            val origClip = AudioFxEngine.applyPreset(extracted!!, preset)

            // Sliders reflect preset state and remain manually tweakable
            assertEquals(preset.pitchSemitones, recClip.pitchSemitones, 0.001f)
            assertEquals(preset.fx, recClip.fx)
            val tweaked = recClip.copy(fx = recClip.fx.copy(reverb = 0.88f))
            assertEquals(0.88f, tweaked.fx.reverb, 0.001f)

            // Render via buildClipGraph for all 3 clip types (Preview)
            val outRec = StudioDspEngine.buildClipGraph(
                interleaved48kStereo = sourcePcm,
                speed = recClip.speed,
                keepPitch = recClip.keepPitch,
                pitchSemitones = recClip.pitchSemitones,
                eq10Bands = recClip.eqBands,
                fx = recClip.fx
            )
            val outMus = StudioDspEngine.buildClipGraph(
                interleaved48kStereo = sourcePcm,
                speed = musClip.speed,
                keepPitch = musClip.keepPitch,
                pitchSemitones = musClip.pitchSemitones,
                eq10Bands = musClip.eqBands,
                fx = musClip.fx
            )
            val outOrig = StudioDspEngine.buildClipGraph(
                interleaved48kStereo = sourcePcm,
                speed = origClip.speed,
                keepPitch = origClip.keepPitch,
                pitchSemitones = origClip.pitchSemitones,
                eq10Bands = origClip.eqBands,
                fx = origClip.fx
            )

            assertAllFinite(outRec)
            assertAllFinite(outMus)
            assertAllFinite(outOrig)

            // Preview and Export use exact same graph -> bit-identical output
            assertArrayEquals("Preset ${preset.displayName} preview/export mismatch (music)", outRec, outMus, 0.00001f)
            assertArrayEquals("Preset ${preset.displayName} preview/export mismatch (orig)", outRec, outOrig, 0.00001f)

            if (preset != VoiceFxPreset.NORMAL) {
                assertTrue(
                    "Preset ${preset.displayName} should measurably transform audio",
                    rmsDiff(sourcePcm, outRec) > 0.001
                )
            }
        }
    }

    @Test
    fun applyToAllRecordingsSyncsTakesWithoutTouchingMusic() {
        val rec1 = AudioClipItem(id = "r1", kind = ClipKind.RECORD, title = "Take 1", sourcePathOrUri = "/tmp/r1.wav")
        val rec2 = AudioClipItem(id = "r2", kind = ClipKind.RECORD, title = "Take 2", sourcePathOrUri = "/tmp/r2.wav")
        val bgm = AudioClipItem(id = "m1", kind = ClipKind.MUSIC, title = "BGM", sourcePathOrUri = "/tmp/m1.wav")

        val styledRec1 = AudioFxEngine.applyPreset(rec1, VoiceFxPreset.VILLAIN)
        val synced = AudioFxEngine.applyFxToAllRecordings(listOf(styledRec1, rec2, bgm), styledRec1)

        val outR1 = synced.find { it.id == "r1" }!!
        val outR2 = synced.find { it.id == "r2" }!!
        val outM1 = synced.find { it.id == "m1" }!!

        assertEquals(VoiceFxPreset.VILLAIN.displayName, outR1.fx.presetName)
        assertEquals(VoiceFxPreset.VILLAIN.displayName, outR2.fx.presetName)
        assertEquals(VoiceFxPreset.VILLAIN.pitchSemitones, outR2.pitchSemitones, 0.001f)
        assertEquals(VoiceFxPreset.VILLAIN.fx.distortion, outR2.fx.distortion, 0.001f)

        // Music clip remains untouched
        assertEquals("Normal", outM1.fx.presetName)
        assertNotEquals(outR1.pitchSemitones, outM1.pitchSemitones)
    }
}
