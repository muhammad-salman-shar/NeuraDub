package com.neurasamu.build.neura_dub

import com.neurasamu.build.neura_dub.media.ai.AiProviderClient
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.McpTokenMode
import com.neurasamu.build.neura_dub.model.ProjectMode
import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Build47UpgradeTest {

    @Test
    fun localAndSamuLabHttpUrlsNormalizeWithoutHttpsForcing() {
        assertEquals(
            "http://127.0.0.1:8080/v1",
            AiProviderClient.normalizeBaseUrl("127.0.0.1:8080/v1/", AiProviderType.OPENAI_COMPATIBLE)
        )
        assertEquals(
            "http://localhost:11434/v1",
            AiProviderClient.normalizeBaseUrl("localhost:11434/v1", AiProviderType.OPENAI_COMPATIBLE)
        )
        assertEquals(
            "http://192.168.1.42:8000",
            AiProviderClient.normalizeBaseUrl("192.168.1.42:8000", AiProviderType.OPENAI_COMPATIBLE)
        )
        assertTrue(AiProviderClient.isLocalOrPrivateEndpoint("http://127.0.0.1:8080/v1"))
        assertTrue(AiProviderClient.isLocalOrPrivateEndpoint("http://192.168.0.10:8080/v1"))
        assertFalse(AiProviderClient.isLocalOrPrivateEndpoint("https://openrouter.ai/api/v1"))

        val headersNoKey = AiProviderClient.buildAuthHeaders(AiProviderType.OPENAI_COMPATIBLE, "", "http://127.0.0.1:8080/v1")
        assertFalse(headersNoKey.containsKey("Authorization"))
    }

    @Test
    fun blankCanvasProjectReturnsZeroEffectiveClipsSafely() {
        val blank = StudioProject(
            id = "blank_1",
            title = "Untitled",
            mode = ProjectMode.VIDEO,
            mediaUri = null,
            durationMs = 5_000L,
            isBlankCanvas = true,
            editState = EditSnapshot(videoClips = emptyList())
        )
        assertTrue(blank.effectiveVideoClips().isEmpty())
        assertEquals(5_000L, blank.effectiveTotalDurationMs())

        val legacy = StudioProject(
            id = "legacy_1",
            title = "Legacy",
            mode = ProjectMode.VIDEO,
            mediaUri = "content://media/video/1",
            durationMs = 8_000L,
            editState = EditSnapshot(videoClips = emptyList())
        )
        assertEquals(1, legacy.effectiveVideoClips().size)
    }

    @Test
    fun virtualStorageResolvesVideoAndPhotoBucketAliases() {
        val items = listOf(
            VirtualStorageItem(
                id = "v1",
                folder = VirtualFolder.MY,
                name = "intro.mp4",
                uriString = "content://video/1",
                kind = VirtualMediaKind.VIDEO
            ),
            VirtualStorageItem(
                id = "p1",
                folder = VirtualFolder.MY,
                name = "cover.png",
                uriString = "content://image/1",
                kind = VirtualMediaKind.PHOTO
            )
        )
        assertEquals("v1", VirtualStorageUriResolver.resolve("storage://videos/intro.mp4", items)?.id)
        assertEquals("p1", VirtualStorageUriResolver.resolve("storage://photos/cover.png", items)?.id)
    }

    @Test
    fun mcpTokenModeCyclesAcrossAllThreeStates() {
        assertEquals(McpTokenMode.BALANCED, McpTokenMode.ECONOMY.next())
        assertEquals(McpTokenMode.PRO_VISION, McpTokenMode.BALANCED.next())
        assertEquals(McpTokenMode.ECONOMY, McpTokenMode.PRO_VISION.next())
    }
}
