package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.PipEffectsRuntime
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import com.neurasamu.build.neura_dub.model.PipClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build30Phase3PipTests {

    @Test
    fun hardwareVideoPipSupportsFilterAdjustCropAndBlurWithoutCpuFallback() {
        val styledPip = PipClipItem(
            id = "p1",
            uriString = "content://media/pip1.mp4",
            isPhoto = false,
            startTimeMs = 0L,
            durationMs = 5_000L,
            sourceDurationMs = 5_000L,
            filterPresetId = "cinematic_teal",
            cropLeft = 0.1f,
            cropTop = 0.05f,
            cropRight = 0.9f,
            cropBottom = 0.95f,
            blurRadius = 6f,
            effectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                name = "PipAdjust",
                adjustmentLayers = listOf(EffectsAdjustmentLayer(id = "adj1", startMs = 0L, durationMs = 5_000L, contrast = 0.25f))
            )
        )
        assertTrue(PipEffectsRuntime.shouldUseHardwareVideoPip(styledPip, apiLevel = 33))

        val reversedPip = styledPip.copy(isReversed = true)
        assertFalse(PipEffectsRuntime.shouldUseHardwareVideoPip(reversedPip, apiLevel = 33))
    }

    @Test
    fun activeWindowPoolerCapsConcurrentDecodersAndPrewarmsUpcomingPips() {
        val clips = listOf(
            PipClipItem(id = "far_past", uriString = "content://1", isPhoto = false, startTimeMs = 0L, durationMs = 2_000L),
            PipClipItem(id = "active_1", uriString = "content://2", isPhoto = false, startTimeMs = 4_000L, durationMs = 4_000L),
            PipClipItem(id = "active_2", uriString = "content://3", isPhoto = false, startTimeMs = 5_000L, durationMs = 4_000L),
            PipClipItem(id = "upcoming", uriString = "content://4", isPhoto = false, startTimeMs = 7_500L, durationMs = 3_000L),
            PipClipItem(id = "far_future", uriString = "content://5", isPhoto = false, startTimeMs = 25_000L, durationMs = 3_000L)
        )

        val pooled = PipEffectsRuntime.selectActiveHardwarePipIds(
            pipClips = clips,
            currentTimeMs = 6_000L,
            selectedPipId = null,
            apiLevel = 33,
            maxConcurrent = 3
        )
        assertEquals(setOf("active_1", "active_2", "upcoming"), pooled)
        assertFalse("far_past" in pooled)
        assertFalse("far_future" in pooled)
    }
}
