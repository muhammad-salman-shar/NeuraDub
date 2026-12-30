package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Build44MyClipsAndAudioStorageTests {

    @Test
    fun sequenceBadgesTrackOriginalMovedAndRepeatedSlots() {
        val c1 = VideoClipItem(id = "c1", uriString = "file:///1.mp4", label = "One", durationMs = 2_000L, originSlotNumber = 1)
        val c3 = VideoClipItem(id = "c3", uriString = "file:///3.mp4", label = "Three", durationMs = 2_000L, originSlotNumber = 3)
        assertEquals("#1", c1.sequenceBadge(0))
        assertEquals("#1(03)", c1.sequenceBadge(2))
        assertEquals("#3(01)", c3.sequenceBadge(0))

        val itemSingleMoved = VirtualStorageItem(
            id = "my_1", folder = VirtualFolder.MY, name = "clip1.mp4", uriString = "file:///1.mp4",
            kind = VirtualMediaKind.VIDEO, originClipNumber = 1, timelineSlots = listOf(3)
        )
        assertEquals("#1(03)", itemSingleMoved.sequenceBadge())

        val itemRepeated = itemSingleMoved.copy(timelineSlots = listOf(1, 5))
        assertEquals("#1(01,05)", itemRepeated.sequenceBadge())
    }

    @Test
    fun resolverSupportsHashNumberTagsAndAudioFolder() {
        val storage = listOf(
            VirtualStorageItem(
                id = "my_1", folder = VirtualFolder.MY, name = "hero.mp4", uriString = "file:///hero.mp4",
                kind = VirtualMediaKind.VIDEO, durationMs = 4_000L, originClipNumber = 1, timelineSlots = listOf(3)
            ),
            VirtualStorageItem(
                id = "aud_1", folder = VirtualFolder.AUDIO, name = "phonk_beat.mp3", uriString = "file:///beat.mp3",
                kind = VirtualMediaKind.AUDIO, durationMs = 15_000L, originClipNumber = 1
            )
        )
        assertEquals("my_1", VirtualStorageUriResolver.resolve("storage://my/#1", storage)?.id)
        assertEquals("my_1", VirtualStorageUriResolver.resolve("#1", storage)?.id)
        assertEquals("aud_1", VirtualStorageUriResolver.resolve("storage://audio/phonk_beat.mp3", storage)?.id)
        assertEquals("aud_1", VirtualStorageUriResolver.resolve("storage://audio/#1", storage)?.id)
    }

    @Test
    fun addAudioFromStorageAndAddClipFromStoragePreserveIdentityAndInspectorReportsTags() {
        val storage = listOf(
            VirtualStorageItem(
                id = "my_2", folder = VirtualFolder.MY, name = "intro.mp4", uriString = "file:///intro.mp4",
                kind = VirtualMediaKind.VIDEO, durationMs = 3_000L, width = 1080, height = 1920,
                originClipNumber = 2, timelineSlots = listOf(1)
            ),
            VirtualStorageItem(
                id = "aud_1", folder = VirtualFolder.AUDIO, name = "track.mp3", uriString = "file:///track.mp3",
                kind = VirtualMediaKind.AUDIO, durationMs = 12_000L, originClipNumber = 1
            )
        )
        val base = EditSnapshot(
            videoClips = listOf(
                VideoClipItem(id = "c1", uriString = "file:///first.mp4", label = "First", durationMs = 3_000L, originSlotNumber = 1)
            )
        )
        val json = """
            {
              "schema_version": 4,
              "mode": "merge",
              "timeline_ops": [
                { "op": "add_clip_from_storage", "storage_uri": "storage://my/#2", "clip_index": 0 }
              ],
              "audio_ops": [
                { "op": "add_audio_from_storage", "storage_uri": "storage://audio/#1", "start_ms": 500, "volume": 0.85, "fade_in_ms": 300 }
              ]
            }
        """.trimIndent()
        val parsed = MakeEffectsSanitizer.parseAndSanitize(json) as SanitizeResult.Success
        val res = MakeEffectsCompiler.compile(base, parsed.spec, json, emptyList(), 6_000L, storageItems = storage)

        assertEquals(2, res.updatedSnapshot.videoClips.size)
        assertEquals("#2(01)", res.updatedSnapshot.videoClips[0].sequenceBadge(0))
        assertEquals("#1(02)", res.updatedSnapshot.videoClips[1].sequenceBadge(1))

        assertEquals(1, res.updatedSnapshot.audioClips.size)
        val aud = res.updatedSnapshot.audioClips[0]
        assertEquals("file:///track.mp3", aud.sourcePathOrUri)
        assertEquals(500L, aud.startMs)
        assertEquals(0.85f, aud.volume, 0.01f)
        assertEquals(0.3f, aud.fadeInSec, 0.01f)

        val insp = AiProjectInspector.buildStatusJson(
            project = StudioProject(id = "p", title = "T", mode = ProjectMode.VIDEO, editState = res.updatedSnapshot),
            currentTimeMs = 0L,
            scopes = setOf("timeline", "storage"),
            virtualStorageItems = storage
        )
        assertTrue(insp.contains("\"clip_tag\": \"#2(01)\"") || insp.contains("\"clip_tag\":\"#2(01)\""))
        assertTrue(insp.contains("\"clip_tag\": \"#1(02)\"") || insp.contains("\"clip_tag\":\"#1(02)\""))
        assertTrue(insp.contains("\"audio_folder\""))
        assertTrue(insp.contains("\"timeline_slots\""))
    }
}
