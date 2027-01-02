package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.StickyClipRenderer
import com.neurasamu.build.neura_dub.media.StickyTimelineEngine
import com.neurasamu.build.neura_dub.media.StudioExportEngine
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.ui.components.keyframes.ContextKeyframeRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase8StickyHybridToolTest {

    @Test
    fun stickyTimelineCreateSplitDuplicateMoveAndMotionMathWorkEndToEnd() {
        val c1 = StickyTimelineEngine.createNewStickyClip(
            existing = emptyList(),
            playheadMs = 500L,
            totalDurationMs = 10_000L,
            kind = "vector",
            label = "Crown",
            vectorPresetId = "crown_gold",
            loopAnim = "pulse"
        )
        assertEquals(500L, c1.startMs)
        assertEquals(3_000L, c1.durationMs)
        assertEquals(0, c1.laneIndex)

        val split = StickyTimelineEngine.splitAtPlayhead(listOf(c1), c1.id, 2_000L)
        assertNotNull(split)
        val (afterSplit, right) = split!!
        assertEquals(2, afterSplit.size)
        assertEquals(1_500L, afterSplit[0].durationMs)
        assertEquals(2_000L, right.startMs)
        assertEquals(1_500L, right.durationMs)

        val dup = StickyTimelineEngine.duplicateClip(afterSplit, right.id, 10_000L)
        assertNotNull(dup)
        assertEquals(1, dup!!.second.laneIndex)

        assertFalse(StickyClipRenderer.evaluateMotion(c1, 100L).visible)
        val midEval = StickyClipRenderer.evaluateMotion(c1, 2_000L)
        assertTrue(midEval.visible)
        assertEquals(1.0f, midEval.alpha, 0.01f)
    }

    @Test
    fun offlineAiStickySynthesisAndAiJsonContractWith3dKeyframesAndExportSignature() {
        val synthesized = StickyClipRenderer.synthesizeOfflineAiSticky("Gold Royal Crown")
        assertEquals("crown_gold", synthesized.vectorPresetId)
        assertTrue(synthesized.isAiGenerated)

        val customBadge = StickyClipRenderer.synthesizeOfflineAiSticky("VIP BOSS")
        assertEquals("custom_badge", customBadge.vectorPresetId)
        assertTrue(customBadge.customVectorJson.contains("VIP BOSS"))

        val aiJson = """
        {
          "schema_version": 4,
          "mode": "merge",
          "sticky_clips": [
            {
              "id": "stk_3d_crown",
              "kind": "vector",
              "label": "3D Crown",
              "vector_preset": "crown_gold",
              "start_ms": 0,
              "duration_ms": 4000,
              "scale": 3.5,
              "rotate_x": 30,
              "rotate_y": -90,
              "loop_anim": "spin",
              "keyframes": [
                { "property": "rotate_y", "time_ms": 0, "value": 0, "easing": "linear" },
                { "property": "rotate_y", "time_ms": 4000, "value": 360, "easing": "linear" }
              ]
            }
          ]
        }
        """.trimIndent()

        val parsed = MakeEffectsSanitizer.parseAndSanitize(aiJson) as SanitizeResult.Success
        val snap = MakeEffectsCompiler.compile(EditSnapshot(), parsed.spec, aiJson, emptyList(), 6_000L).updatedSnapshot
        assertEquals(1, snap.stickyClips.size)
        val sc = snap.stickyClips.first()
        assertEquals("stk_3d_crown", sc.id)
        assertEquals(3.5f, sc.scale, 0.01f)
        assertEquals(30f, sc.rotateXDeg, 0.01f)
        assertTrue(sc.keyframeChannels.containsKey(AnimatableProperty.ROTATE_Y))

        val midResolved = UniversalKeyframeEngine.resolveStickyClipAt(sc, 2_000L)
        assertEquals(180f, midResolved.rotateYDeg, 1.5f)

        val ctx = ContextKeyframeRouter.resolveState(
            snapshot = snap,
            timeMs = 1_000L,
            isVideoClipSelected = false,
            isCanvasToolMode = false,
            isTextToolMode = false,
            selectedTextClipId = null,
            isStickyToolMode = true,
            selectedStickyClipId = sc.id,
            isMaskToolMode = false,
            isPipToolMode = false,
            selectedPipClipId = null,
            isEffectToolMode = false,
            selectedEffectClipId = null,
            isAnimToolMode = false,
            selectedAnimClipId = null
        )
        assertEquals("stk_3d_crown", ctx.targetId)
        assertTrue(ctx.isEnabled)

        val sig1 = StudioExportEngine.buildOverlayCacheSignature(snap, false, 100L)
        val sig2 = StudioExportEngine.buildOverlayCacheSignature(snap, false, 200L)
        assertTrue(sig1.contains("Sstk_3d_crown"))
        assertNotEquals(sig1, sig2)
    }
}
