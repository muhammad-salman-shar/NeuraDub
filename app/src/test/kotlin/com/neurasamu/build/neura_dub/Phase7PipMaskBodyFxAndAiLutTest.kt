package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.CubeLutEngine
import com.neurasamu.build.neura_dub.media.UniversalKeyframeEngine
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.ui.components.keyframes.ContextKeyframeRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7PipMaskBodyFxAndAiLutTest {

    @Test
    fun aiLutRecipeSynthesizesValidCube3dLutTextWithExactGridSize() {
        val recipe = CubeLutEngine.synthesizeRecipeFromPrompt("Teal Orange Hollywood Cinema")
        val cubeTxt = CubeLutEngine.buildCubeLutText(recipe, size = 17)
        val lines = cubeTxt.lines().filter { it.isNotBlank() }

        assertTrue(lines.any { it.startsWith("TITLE ") })
        assertTrue(lines.any { it == "LUT_3D_SIZE 17" })
        val dataLines = lines.filter { it.first().isDigit() }
        assertEquals("17^3 3D LUT must contain 4913 RGB triplets", 17 * 17 * 17, dataLines.size)

        val noir = CubeLutEngine.synthesizeRecipeFromPrompt("Noir B&W High Contrast")
        val noirCube = CubeLutEngine.buildCubeLutText(noir, size = 9)
        val midLine = noirCube.lines().filter { it.isNotBlank() && it.first().isDigit() }[9 * 9 * 4 + 9 * 2 + 7]
        val parts = midLine.split(" ").map { it.toFloat() }
        assertEquals(parts[0], parts[1], 0.002f)
        assertEquals(parts[1], parts[2], 0.002f)
    }

    @Test
    fun multiLayerMaskTimelineSupportsIndependentPerLayerKeyframes() {
        val maskA = EffectsMaskLayer(id = "mask_a", shape = "circle", startMs = 0L, durationMs = 4_000L, laneIndex = 0, x = 0.25f)
        val maskB = EffectsMaskLayer(id = "mask_b", shape = "rect", startMs = 1_000L, durationMs = 4_000L, laneIndex = 1, x = 0.75f)
        val snap = EditSnapshot(
            activeEffectsPlan = CompiledEffectsPlan(
                schemaVersion = 4,
                name = "Mask Multi",
                maskLayers = listOf(maskA, maskB)
            )
        )

        val ctxA = ContextKeyframeRouter.resolveState(
            snapshot = snap,
            timeMs = 1_500L,
            isVideoClipSelected = false,
            isCanvasToolMode = false,
            isTextToolMode = false,
            selectedTextClipId = null,
            isMaskToolMode = true,
            selectedMaskLayerId = "mask_a",
            isPipToolMode = false,
            selectedPipClipId = null,
            isEffectToolMode = false,
            selectedEffectClipId = null,
            isAnimToolMode = false,
            selectedAnimClipId = null
        )
        assertEquals("mask_a", ctxA.targetId)

        val afterKf = ContextKeyframeRouter.toggleKeyframeAtPlayhead(snap, 1_500L, ctxA)
        val updatedA = afterKf.activeEffectsPlan!!.maskLayers.first { it.id == "mask_a" }
        val unchangedB = afterKf.activeEffectsPlan!!.maskLayers.first { it.id == "mask_b" }

        assertTrue("mask_a must have keyframes recorded", UniversalKeyframeEngine.hasAnyKeyframes(updatedA.keyframeChannels))
        assertTrue("mask_b must remain untouched", unchangedB.keyframeChannels.isEmpty())
        assertNotEquals(updatedA.laneIndex, unchangedB.laneIndex)
        assertTrue(updatedA.keyframeChannels.containsKey(AnimatableProperty.MASK_POS_X))
    }
}
