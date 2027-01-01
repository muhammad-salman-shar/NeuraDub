package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.PipClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4ExportParityTest {

    @Test
    fun pipExportAudioTrimSupports01xSlowMoReverseAndSpeedCurves() {
        val slowPip = PipClipItem(
            id = "p_slow",
            uriString = "file:///slow.mp4",
            label = "Slow",
            startTimeMs = 1000L,
            durationMs = 2000L,
            trimStartMs = 1000L,
            sourceDurationMs = 10_000L,
            speed = 0.1f,
            isReversed = false
        )
        val slowTrim = StudioExportEngine.computePipExportAudioTrim(slowPip)
        assertEquals(0.1f, slowTrim.effSpeed, 0.001f)
        assertEquals(0.10f, slowTrim.trimStartRatio, 0.002f)
        assertEquals(0.12f, slowTrim.trimEndRatio, 0.002f)

        // Reversed PiP: forward window [1000..3000] maps to reversed source slice [7000..9000]
        val revPip = slowPip.copy(id = "p_rev", speed = 1.0f, isReversed = true)
        val revTrim = StudioExportEngine.computePipExportAudioTrim(revPip)
        assertEquals(0.70f, revTrim.trimStartRatio, 0.005f)
        assertEquals(0.90f, revTrim.trimEndRatio, 0.005f)
        assertEquals(1.0f, revTrim.effSpeed, 0.001f)

        // Speed-curved PiP: 0.5x ramp over 2000ms consumes ~1000ms of source
        val curvedPip = slowPip.copy(
            id = "p_curve",
            speed = 1.0f,
            trimStartMs = 0L,
            effectsPlan = CompiledEffectsPlan(
                speedRamps = listOf(
                    EffectsSpeedRampPoint(timeMs = 0L, speed = 0.5f),
                    EffectsSpeedRampPoint(timeMs = 2000L, speed = 0.5f)
                )
            )
        )
        val curvedTrim = StudioExportEngine.computePipExportAudioTrim(curvedPip)
        assertTrue("Expected integrated span ~0.10, got ${curvedTrim.trimEndRatio}", curvedTrim.trimEndRatio in 0.08f..0.12f)
        assertTrue("Expected effective speed ~0.5x, got ${curvedTrim.effSpeed}", curvedTrim.effSpeed in 0.45f..0.55f)
    }

    @Test
    fun exportOverlaySignatureUsesHalfOpenPipWindowsAndInvalidatesScopedPlans() {
        val pip1 = PipClipItem(
            id = "p1",
            uriString = "file:///p1.mp4",
            label = "PiP 1",
            startTimeMs = 1000L,
            durationMs = 2000L,
            sourceDurationMs = 10_000L,
            isPhoto = true
        )
        val pip2 = pip1.copy(id = "p2", startTimeMs = 3000L)
        val snap = EditSnapshot(pipClips = listOf(pip1, pip2))

        val sigBeforeSplice = StudioExportEngine.buildOverlayCacheSignature(snap, hasEffectsPlan = false, globalTimeMs = 2999L)
        val sigAtSplice = StudioExportEngine.buildOverlayCacheSignature(snap, hasEffectsPlan = false, globalTimeMs = 3000L)

        assertTrue("At 2999ms only p1 should be active: $sigBeforeSplice", sigBeforeSplice.contains("Pp1") && !sigBeforeSplice.contains("Pp2"))
        assertTrue("At 3000ms only p2 should be active (no 1-frame overlap): $sigAtSplice", sigAtSplice.contains("Pp2") && !sigAtSplice.contains("Pp1"))

        val fxPhotoPip = pip1.copy(id = "p_fx", effectsPlan = CompiledEffectsPlan())
        val fxSnap = EditSnapshot(pipClips = listOf(fxPhotoPip))
        val sigA = StudioExportEngine.buildOverlayCacheSignature(fxSnap, hasEffectsPlan = false, globalTimeMs = 1500L)
        val sigB = StudioExportEngine.buildOverlayCacheSignature(fxSnap, hasEffectsPlan = false, globalTimeMs = 1533L)
        assertNotEquals("Scoped PiP effectsPlan must invalidate overlay cache per timestamp", sigA, sigB)
        assertFalse(sigA.isEmpty())
    }
}
