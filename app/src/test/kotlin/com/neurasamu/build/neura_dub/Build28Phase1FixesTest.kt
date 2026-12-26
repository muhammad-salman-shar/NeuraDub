package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.ui.components.StripLaneCollisionEngine
import com.neurasamu.build.neura_dub.ui.components.computeMaskContourHandlesLocal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build28Phase1FixesTest {

    @Test
    fun maskContourHandlesSitDirectlyOnShapeLines() {
        val rw = 400f
        val rh = 300f
        val halfBand = 90f

        // Linear has rotate handle on y=0 line and no top/bottom/side handles
        val lin = computeMaskContourHandlesLocal("linear", rw, rh, halfBand, 300f, 0f)
        assertNotNull(lin.rotateLine)
        assertEquals(0f, lin.rotateLine!!.second, 0.01f)
        assertNull(lin.top)

        // Split (Mirror) has handles directly on ±halfBand lines
        val sp = computeMaskContourHandlesLocal("split", rw, rh, halfBand, 300f, 0f)
        assertEquals(-halfBand, sp.top!!.second, 0.01f)
        assertEquals(halfBand, sp.bottom!!.second, 0.01f)
        assertNull(sp.right)

        // Triangle side handles sit on slanted edge midpoints (±rw/4, 0)
        val tri = computeMaskContourHandlesLocal("triangle", rw, rh, halfBand, 300f, 0f)
        assertEquals(100f, tri.right!!.first, 0.01f)
        assertEquals(-100f, tri.left!!.first, 0.01f)

        // Heart, teardrop, star, rect, circle all expose 4 on-contour handles
        for (shape in listOf("rect", "circle", "pill", "heart", "teardrop", "star")) {
            val h = computeMaskContourHandlesLocal(shape, rw, rh, halfBand, 300f, 0.1f)
            assertNotNull("$shape top", h.top)
            assertNotNull("$shape bottom", h.bottom)
            assertNotNull("$shape right", h.right)
            assertNotNull("$shape left", h.left)
        }
    }

    @Test
    fun stripLaneEngineSupportsMultiLaneDragUpAndDownCleanly() {
        assertEquals(6, StripLaneCollisionEngine.computeEffectiveLaneCount(maxUsedLane = 4, isDragging = true))
        assertEquals(4, StripLaneCollisionEngine.computeVisibleRows(laneCount = 8))
        val upLane = StripLaneCollisionEngine.computeBottomUpTargetLane(
            originLane = 1,
            accumDyPx = -100f,
            rowHeightPx = 50f,
            laneCount = 6
        )
        assertEquals(3, upLane)
        assertTrue(upLane < StripLaneCollisionEngine.MAX_STRIP_LANES)
    }
}
