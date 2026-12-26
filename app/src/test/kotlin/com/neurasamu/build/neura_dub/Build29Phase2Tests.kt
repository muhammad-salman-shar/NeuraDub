package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.audio.StudioDspEngine
import com.neurasamu.build.neura_dub.media.SubjectCutoutEngine
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class Build29Phase2Tests {

    @Test
    fun chunkedCutoutSplits35SecondVideoInto10sProgressiveWindows() {
        val chunks = SubjectCutoutEngine.computeChunkWindows(totalDurationMs = 35_000L, chunkSizeMs = 10_000L)
        assertEquals(4, chunks.size)
        assertEquals(0L to 10_000L, chunks[0].startOffsetMs to chunks[0].endOffsetMs)
        assertEquals(10_000L to 20_000L, chunks[1].startOffsetMs to chunks[1].endOffsetMs)
        assertEquals(20_000L to 30_000L, chunks[2].startOffsetMs to chunks[2].endOffsetMs)
        assertEquals(30_000L to 35_000L, chunks[3].startOffsetMs to chunks[3].endOffsetMs)
    }

    @Test
    fun wsolaTimeStretchProducesExactDurationForSlowAndFastSpeeds() {
        val n = 24_000 // 0.5s at 48kHz
        val tone = FloatArray(n) { i -> (0.5 * sin(2.0 * PI * 440.0 * i / 48_000.0)).toFloat() }

        val halfSpeed = StudioDspEngine.timeStretchWsola(tone, 0.5f)
        assertEquals(48_000, halfSpeed.size)
        assertTrue(halfSpeed.all { it.isFinite() && it in -1f..1f })

        val doubleSpeed = StudioDspEngine.timeStretchWsola(tone, 2.0f)
        assertEquals(12_000, doubleSpeed.size)
        assertTrue(doubleSpeed.all { it.isFinite() && it in -1f..1f })
    }

    @Test
    fun slowMoBakeValidationRejectsStaleOrMissingFiles() {
        val clip = VideoClipItem(
            id = "c1",
            uriString = "content://test/1",
            label = "Clip",
            durationMs = 10_000L,
            speed = 0.5f,
            smoothSlowMo = true,
            slowMoBakedPath = "/nonexistent/path.mp4",
            slowMoBakedSpeed = 0.5f
        )
        assertFalse(clip.hasValidSlowMoBake())
    }
}
