package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.ui.components.StripLaneCollisionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build24TimelineUxTest {

    @Test
    fun fourLaneCollisionBlocksOverlapAndAutoAssignsFreeLanes() {
        val a0 = EffectsComboAnim(id = "a0", startMs = 0L, durationMs = 2000L, laneIndex = 0)
        val a1 = EffectsComboAnim(id = "a1", startMs = 500L, durationMs = 2000L, laneIndex = 1)
        val a2 = EffectsComboAnim(id = "a2", startMs = 500L, durationMs = 2000L, laneIndex = 2)
        val spans = listOf(a0, a1, a2).map {
            StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex)
        }

        // Dropping onto lane 0 over a0 triggers collision (RED state -> snap-back)
        assertTrue(StripLaneCollisionEngine.hasOverlap(spans, laneIndex = 0, startMs = 1000L, durationMs = 1000L, excludeId = "a1"))
        // Adjacent touch (end == start) is NOT an overlap
        assertFalse(StripLaneCollisionEngine.hasOverlap(spans, laneIndex = 0, startMs = 2000L, durationMs = 1000L, excludeId = "a1"))

        // Auto-picks 4th lane (index 3) when lanes 0..2 are occupied
        assertEquals(3, StripLaneCollisionEngine.findFirstFreeLane(spans, startMs = 1000L, durationMs = 800L))

        // When all 4 lanes are occupied at that time, returns null (prevents merge/overlap)
        val adj4 = (0 until 4).map { lane ->
            EffectsAdjustmentLayer(id = "adj_$lane", startMs = 0L, durationMs = 3000L, laneIndex = lane)
        }.map { StripLaneCollisionEngine.Span(it.id, it.startMs, it.durationMs, it.laneIndex) }
        assertNull(StripLaneCollisionEngine.findFirstFreeLane(adj4, startMs = 1000L, durationMs = 500L))
    }

    @Test
    fun persistentReorderDraftMovesClipsDeterministically() {
        val clips = listOf("clip_1", "clip_2", "clip_3", "clip_4", "clip_5")
        val movedForward = StripLaneCollisionEngine.moveItemInDraft(clips, fromIndex = 3, toIndex = 1)
        assertEquals(listOf("clip_1", "clip_4", "clip_2", "clip_3", "clip_5"), movedForward)

        val movedBack = StripLaneCollisionEngine.moveItemInDraft(movedForward, fromIndex = 0, toIndex = 4)
        assertEquals(listOf("clip_4", "clip_2", "clip_3", "clip_5", "clip_1"), movedBack)
    }
}
