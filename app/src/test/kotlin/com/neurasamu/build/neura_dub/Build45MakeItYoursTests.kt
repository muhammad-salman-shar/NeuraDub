package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.MakeItYoursEngine
import com.neurasamu.build.neura_dub.media.MakeItYoursShareCodec
import com.neurasamu.build.neura_dub.model.CompiledEffectsPlan
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.TemplateAudioOverride
import com.neurasamu.build.neura_dub.model.TemplatePickedClip
import com.neurasamu.build.neura_dub.model.TextClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Build45MakeItYoursTests {

    private fun sampleReferenceProject(): StudioProject {
        val c1 = VideoClipItem(
            id = "c1", uriString = "content://ref/1.mp4", label = "Hero", durationMs = 6_000L,
            trimStartRatio = 0f, trimEndRatio = 0.3333f, width = 1080, height = 1920, originSlotNumber = 1
        )
        val c2 = VideoClipItem(
            id = "c2", uriString = "content://ref/2.mp4", label = "Action", durationMs = 4_000L,
            trimStartRatio = 0f, trimEndRatio = 0.5f, width = 1080, height = 1920, originSlotNumber = 2
        )
        // Clip #1 repeated at cut 3 from a later offset!
        val c1Repeat = VideoClipItem(
            id = "c3", uriString = "content://ref/1.mp4", label = "Hero", durationMs = 6_000L,
            trimStartRatio = 0.5f, trimEndRatio = 0.8333f, width = 1080, height = 1920, originSlotNumber = 1
        )
        val plan = CompiledEffectsPlan(
            schemaVersion = 4,
            name = "Phonk Edit",
            visualEffects = listOf(
                EffectsVisualItem(id = "fx_cut2", type = "shake", startMs = 2_000L, durationMs = 600L, intensity = 70f)
            )
        )
        val texts = listOf(
            TextClipItem(id = "t_main", text = "GOJO", startMs = 200L, durationMs = 1_400L, fontSizeSp = 48f),
            TextClipItem(id = "t_dec", text = "01", startMs = 0L, durationMs = 800L, fontSizeSp = 18f)
        )
        val pips = listOf(
            PipClipItem(
                id = "p_user", uriString = "content://ref/1.mp4", isPhoto = false,
                label = "Cutout", startTimeMs = 2_000L, durationMs = 1_500L, cutoutPath = "/data/cache/old_cutout.png"
            )
        )
        return StudioProject(
            id = "proj_ref",
            title = "Gojo Phonk",
            mode = ProjectMode.VIDEO,
            editState = EditSnapshot(
                videoClips = listOf(c1, c2, c1Repeat),
                aspectRatio = "9:16",
                canvasPresetId = "9_16",
                textClips = texts,
                pipClips = pips,
                activeEffectsPlan = plan
            )
        )
    }

    @Test
    fun shareLinkRoundTripsFromMessyCaptionAndPointsToNeurasamStore() {
        val tpl = MakeItYoursEngine.extractFromProject(sampleReferenceProject())
        val link = MakeItYoursShareCodec.encodeShareLink(tpl)
        assertTrue(link.startsWith("https://neurasam.com/store?tpl=NDT1:"))

        val messyCaption = "🔥 Insane edit!! Try it yourself 👇 $link #edit #neuradub"
        val decoded = MakeItYoursShareCodec.extractAndDecode(messyCaption)
        assertNotNull(decoded)
        assertEquals(tpl.title, decoded!!.title)
        assertEquals(2, decoded.requiredSlots.size) // Deduplicated #1 and #2
        assertEquals(3, decoded.timelineBlueprint.size) // 3 cuts (#1, #2, #1)
        assertEquals(2, decoded.requiredSlots[0].usageCount)
        // Stale device cutout path must be stripped in share payload
        assertNull(decoded.pipSlots.first().clip.cutoutPath)
        assertTrue(decoded.pipSlots.first().needsCutout)
    }

    @Test
    fun instantiateHandlesPhotoInVideoMismatchAutoRepeatTextAutoFitAndBeatResnap() {
        val tpl = MakeItYoursEngine.extractFromProject(sampleReferenceProject())
        val editableTitleId = tpl.textSlots.first { it.editableInTemplate }.clip.id
        // Decorative "01" should NOT be editable
        assertEquals(1, tpl.textSlots.count { it.editableInTemplate })

        val picked = listOf(
            // User gives a Landscape PHOTO for Slot #1 (video slot)
            TemplatePickedClip("content://user/photo1.jpg", "Me.jpg", isPhoto = true, durationMs = 3_000L, width = 1920, height = 1080),
            // User gives a SHORT 1.2s Video for Slot #2 (2.0s slot)
            TemplatePickedClip("content://user/short2.mp4", "Clip2.mp4", isPhoto = false, durationMs = 1_200L, width = 1080, height = 1920)
        )
        val audioOverride = TemplateAudioOverride(
            uriString = "content://user/new_beat.mp3",
            title = "New Track",
            durationMs = 20_000L,
            beatResnap = true,
            // Shift cut 1 boundary from 2000ms -> 2200ms (within +-25%)
            detectedBeatsMs = listOf(0L, 2_200L, 4_200L, 6_200L)
        )

        val res = MakeItYoursEngine.instantiate(
            template = tpl,
            pickedMedia = picked,
            textOverrides = mapOf(editableTitleId to "MUHAMMAD SALMAN SHAR"),
            replacementAudio = audioOverride
        )

        val clips = res.project.editState.videoClips
        assertEquals(3, clips.size)
        // Auto-repeat slot #1 at cut 1 and cut 3 -> #1 and #1(03)
        assertEquals("#1", clips[0].sequenceBadge(0))
        assertEquals("#2", clips[1].sequenceBadge(1))
        assertEquals("#1(03)", clips[2].sequenceBadge(2))

        // Photo in 9:16 slot with landscape source -> auto-fill + exact snapped duration + speed 1.0 + Ken Burns keyframes
        assertTrue(clips[0].isPhoto)
        assertEquals("fill", clips[0].canvasFitMode)
        assertEquals(1.0f, clips[0].speed, 0.01f)
        assertEquals(2_200L, clips[0].visibleDurationMs())
        assertTrue(res.project.editState.activeEffectsPlan!!.cameraKeyframes.size >= 2)

        // Short video clip slowed smoothly so visible duration still hits cut target (~2000ms)
        assertTrue(clips[1].speed < 0.7f)
        assertTrue(clips[1].visibleDurationMs() >= 1_850L)

        // Beat re-snap moved cut 2 start from 2000ms -> 2200ms, so anchored FX shifted to 2200ms!
        assertEquals(1, res.beatResnappedCuts)
        val fx = res.project.editState.activeEffectsPlan!!.visualEffects.first { it.id == "fx_cut2" }
        assertEquals(2_200L, fx.startMs)

        // Long replacement text auto-shrunk font size safely below 48sp
        val mainText = res.project.editState.textClips.first { it.text == "MUHAMMAD SALMAN SHAR" }
        assertTrue("Expected auto-fit fontSize < 30f, got ${mainText.fontSizeSp}", mainText.fontSizeSp < 30f && mainText.fontSizeSp >= 14f)

        // User-slot PiP swapped to user's #1 clip with null cutoutPath + flagged for fresh cutout
        assertEquals(1, res.pendingCutoutPipIds.size)
        assertEquals("content://user/photo1.jpg", res.project.editState.pipClips.first().uriString)
        assertNull(res.project.editState.pipClips.first().cutoutPath)
    }
}
