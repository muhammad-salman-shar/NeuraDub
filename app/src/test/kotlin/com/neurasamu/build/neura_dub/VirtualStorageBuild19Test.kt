package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.media.MakeEffectsCompiler
import com.neurasamu.build.neura_dub.media.MakeEffectsSanitizer
import com.neurasamu.build.neura_dub.media.SanitizeResult
import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualStorageBuild19Test {

    private val sampleStorage = listOf(
        VirtualStorageItem(
            id = "my_1",
            folder = VirtualFolder.MY,
            name = "broll_city.mp4",
            uriString = "content://media/external/video/101",
            kind = VirtualMediaKind.VIDEO,
            durationMs = 4500L,
            width = 1920,
            height = 1080
        ),
        VirtualStorageItem(
            id = "my_2",
            folder = VirtualFolder.MY,
            name = "logo_glow.png",
            uriString = "content://media/external/images/202",
            kind = VirtualMediaKind.PHOTO,
            durationMs = 3000L,
            width = 1024,
            height = 1024
        ),
        VirtualStorageItem(
            id = "ref_1",
            folder = VirtualFolder.REFERENCE,
            name = "viral_edit.mp4",
            uriString = "content://media/external/video/303",
            kind = VirtualMediaKind.VIDEO,
            durationMs = 12000L,
            width = 1080,
            height = 1920
        )
    )

    @Test
    fun resolverHandlesExactAliasesAndUniqueNameGeneration() {
        assertTrue(VirtualStorageUriResolver.isStorageUri("storage://my/broll_city.mp4"))
        assertFalse(VirtualStorageUriResolver.isStorageUri("content://media/1"))

        assertEquals("my_1", VirtualStorageUriResolver.resolve("storage://my/broll_city.mp4", sampleStorage)?.id)
        assertEquals("my_2", VirtualStorageUriResolver.resolve("storage://my/LOGO_GLOW.PNG", sampleStorage)?.id)
        assertEquals("ref_1", VirtualStorageUriResolver.resolve("storage://ref/viral_edit.mp4", sampleStorage)?.id)
        assertEquals("ref_1", VirtualStorageUriResolver.resolve("storage://reference/ref_1", sampleStorage)?.id)
        assertNull(VirtualStorageUriResolver.resolve("storage://my/nonexistent.mp4", sampleStorage))

        val unique = VirtualStorageUriResolver.buildUniqueName(
            rawTitle = "broll_city.mp4",
            kind = VirtualMediaKind.VIDEO,
            existingNames = setOf("broll_city.mp4", "broll_city_2.mp4")
        )
        assertEquals("broll_city_3.mp4", unique)
    }

    @Test
    fun inspectorExposesVirtualStorageFoldersAndCounts() {
        val proj = StudioProject(
            id = "p1",
            title = "Test",
            mode = ProjectMode.VIDEO,
            mediaUri = "content://test/0",
            mediaLabel = "Main",
            durationMs = 5000L,
            editState = EditSnapshot(
                videoClips = listOf(VideoClipItem(id = "v0", uriString = "content://test/0", label = "Main", durationMs = 5000L))
            )
        )
        val json = AiProjectInspector.buildStatusJson(
            project = proj,
            currentTimeMs = 1000L,
            scopes = setOf("storage"),
            virtualStorageItems = sampleStorage
        )
        assertTrue(json.contains("\"virtual_storage\""))
        assertTrue(json.contains("\"my_folder\""))
        assertTrue(json.contains("\"reference_folder\""))
        assertTrue(json.contains("storage://my/broll_city.mp4"))
        assertTrue(json.contains("storage://reference/viral_edit.mp4"))
        assertTrue(json.contains("\"total_count\": 3"))
    }

    @Test
    fun manualJsonStorageOpsInsertClipsPipsAndCanvasBackground() {
        val raw = """
            {
              "schema_version": 4,
              "timeline_ops": [
                { "op": "add_clip_from_storage", "storage_uri": "storage://my/broll_city.mp4", "clip_index": -1 },
                { "op": "add_pip_from_storage", "storage_uri": "storage://my/logo_glow.png", "start_ms": 500, "duration_ms": 2500, "x": 0.25, "y": 0.20, "width": 0.35, "blend_mode": "screen", "opacity": 0.85 },
                { "op": "set_canvas_bg_from_storage", "storage_uri": "storage://my/logo_glow.png" }
              ]
            }
        """.trimIndent()

        val res = MakeEffectsSanitizer.parseAndSanitize(raw)
        assertTrue(res is SanitizeResult.Success)
        val spec = (res as SanitizeResult.Success).spec
        assertEquals(3, spec.timelineOps.size)
        assertEquals("add_clip_from_storage", spec.timelineOps[0].op)
        assertEquals("add_pip_from_storage", spec.timelineOps[1].op)
        assertEquals("set_canvas_bg_from_storage", spec.timelineOps[2].op)

        val baseState = EditSnapshot(
            videoClips = listOf(VideoClipItem(id = "v0", uriString = "content://main/0", label = "Main", durationMs = 5000L))
        )
        val compiled = MakeEffectsCompiler.compile(
            current = baseState,
            spec = spec,
            rawJson = raw,
            detectedBeatsMs = emptyList(),
            totalDurationMs = 5000L,
            storageItems = sampleStorage
        )

        val snap = compiled.updatedSnapshot
        assertEquals(2, snap.videoClips.size)
        assertEquals("content://media/external/video/101", snap.videoClips[1].uriString)
        assertEquals(4500L, snap.videoClips[1].durationMs)
        assertFalse(snap.videoClips[1].isPhoto)

        assertEquals(1, snap.pipClips.size)
        val pip = snap.pipClips[0]
        assertEquals("content://media/external/images/202", pip.uriString)
        assertTrue(pip.isPhoto)
        assertEquals(500L, pip.startTimeMs)
        assertEquals(2500L, pip.durationMs)
        assertEquals("screen", pip.blendMode)
        assertEquals(0.85f, pip.opacity, 0.01f)

        assertEquals("image", snap.canvasBgMode)
        assertEquals("content://media/external/images/202", snap.canvasBgImageUri)

        assertTrue(StudioContractRegistry.TIMELINE_OPS.contains("add_clip_from_storage"))
        assertTrue(StudioContractRegistry.TIMELINE_OPS.contains("add_pip_from_storage"))
        assertNotNull(StudioContractRegistry.buildAutoContractAddendum().contains("storage://my/"))
    }
}
