package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.StudioProject
import com.neurasamu.build.neura_dub.model.VideoTool
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale

object AiProjectInspector {

    private val prettyJson = Json { prettyPrint = true; encodeDefaults = true }

    fun tryExecuteInspectQuery(
        rawInput: String,
        project: StudioProject,
        currentTimeMs: Long,
        lastStatus: String = "",
        lastWarnings: List<String> = emptyList()
    ): String? {
        val cleaned = rawInput.trim()
            .removePrefix("```json").removePrefix("```")
            .removeSuffix("```").trim()
        if (!cleaned.startsWith("{")) return null
        val root = runCatching { Json.parseToJsonElement(cleaned) as? JsonObject }.getOrNull() ?: return null
        val hasInspectKey = root.containsKey("inspect") ||
            (root["action"] as? JsonPrimitive)?.content?.equals("inspect", ignoreCase = true) == true ||
            (root["query"] as? JsonPrimitive)?.content?.equals("status", ignoreCase = true) == true
        if (!hasInspectKey) return null

        val scopes = mutableSetOf<String>()
        when (val elem = root["inspect"] ?: root["scope"] ?: root["scopes"]) {
            is JsonPrimitive -> scopes += elem.content.lowercase(Locale.US).trim()
            is JsonArray -> elem.forEach { item ->
                (item as? JsonPrimitive)?.content?.lowercase(Locale.US)?.trim()?.let { scopes += it }
            }
            else -> scopes += "all"
        }
        if (scopes.isEmpty()) scopes += "all"
        return buildStatusJson(project, currentTimeMs, scopes, lastStatus, lastWarnings)
    }

    fun buildStatusJson(
        project: StudioProject,
        currentTimeMs: Long,
        scopes: Set<String> = setOf("all"),
        lastStatus: String = "",
        lastWarnings: List<String> = emptyList()
    ): String {
        val all = "all" in scopes || scopes.isEmpty()
        val state = project.editState
        val clips = project.effectiveVideoClips()
        val plan = state.activeEffectsPlan
        val totalVideoDurMs = clips.sumOf { it.visibleDurationMs() }
        val effectiveDurMs = maxOf(totalVideoDurMs, project.durationMs, 1000L)

        val root = buildJsonObject {
            put("engine", "NeuraDub-v4")
            put("playhead_ms", currentTimeMs.coerceAtLeast(0L))
            put("total_duration_ms", effectiveDurMs)
            if (lastStatus.isNotBlank()) put("last_status", lastStatus)
            if (lastWarnings.isNotEmpty()) {
                put("last_warnings", buildJsonArray { lastWarnings.forEach { add(JsonPrimitive(it)) } })
            }
            if (all || "canvas" in scopes) {
                put("canvas", buildJsonObject {
                    put("aspect_ratio", state.aspectRatio)
                    put("fit_mode", state.canvasFitMode)
                    put("rotation_deg", state.rotationDeg)
                    put("flip_horizontal", state.flipHorizontal)
                })
            }
            if (all || "timeline" in scopes || "clips" in scopes || "camera" in scopes) {
                var cursorMs = 0L
                put("clips", buildJsonArray {
                    clips.forEachIndexed { idx, c ->
                        val visDur = c.visibleDurationMs()
                        val st = cursorMs; cursorMs += visDur
                        add(buildJsonObject {
                            put("index", idx)
                            put("type", if (c.isPhoto) "photo" else "video")
                            put("start_ms", st)
                            put("dur_ms", visDur)
                            put("size", "${c.width}x${c.height}")
                            put("speed", round2(c.speed))
                            if (c.isReversed) put("reversed", true)
                            if (c.isMuted) put("muted", true)
                            put("camera", buildJsonObject {
                                put("pan_x", round2(c.canvasPanX))
                                put("pan_y", round2(c.canvasPanY))
                                put("zoom", round2(c.canvasZoom))
                                put("rotation_deg", round1(c.canvasRotationDeg))
                            })
                        })
                    }
                })
            }
            if (all || "camera" in scopes) {
                val kfs = plan?.cameraKeyframes.orEmpty()
                put("camera_keyframes", buildJsonArray {
                    kfs.forEach { k ->
                        add(buildJsonObject {
                            put("id", k.id)
                            put("time_ms", k.timeMs)
                            put("scale", round2(k.scale))
                            put("pan_x", round2(k.panX))
                            put("pan_y", round2(k.panY))
                            put("rotation", round1(k.rotationDeg))
                            put("easing", k.easing)
                        })
                    }
                })
            }
            if (all || "effects" in scopes || "layers" in scopes) {
                put("active_layers", buildJsonObject {
                    put("visual_effects_count", plan?.visualEffects?.size ?: 0)
                    put("combo_animations_count", plan?.comboAnimations?.size ?: 0)
                    put("adjustment_layers_count", plan?.adjustmentLayers?.size ?: 0)
                    put("overlay_layers_count", plan?.overlayLayers?.size ?: 0)
                    put("mask_layers_count", plan?.maskLayers?.size ?: 0)
                    put("cutout_reveals_count", plan?.cutoutReveals?.size ?: 0)
                    put("sfx_layers_count", plan?.sfxLayers?.size ?: 0)
                    put("audio_automation_count", plan?.audioAutomations?.size ?: 0)
                })
            }
            if (all || "text" in scopes) {
                put("text_clips", buildJsonArray {
                    state.textClips.take(20).forEach { tc ->
                        add(buildJsonObject {
                            put("id", tc.id)
                            put("text", tc.text.take(40))
                            put("start_ms", tc.startMs)
                            put("end_ms", tc.startMs + tc.durationMs)
                        })
                    }
                })
            }
            if (all || "pip" in scopes) {
                put("pip_clips", buildJsonArray {
                    state.pipClips.forEachIndexed { idx, pc ->
                        add(buildJsonObject {
                            put("index", idx)
                            put("id", pc.id)
                            put("start_ms", pc.startTimeMs)
                            put("dur_ms", pc.durationMs)
                        })
                    }
                })
            }
            if (all || "audio" in scopes) {
                put("audio_clips", buildJsonArray {
                    state.audioClips.forEachIndexed { idx, ac ->
                        add(buildJsonObject {
                            put("index", idx)
                            put("id", ac.id)
                            put("start_ms", ac.startMs)
                            put("end_ms", ac.endMs())
                        })
                    }
                })
            }
            if (all || "tools" in scopes) {
                put("available_video_tools", buildJsonArray {
                    VideoTool.entries.forEach { t -> add(JsonPrimitive(t.name.lowercase(Locale.US))) }
                })
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun round2(v: Float): Double = kotlin.math.round(v.toDouble() * 100.0) / 100.0
    private fun round1(v: Float): Double = kotlin.math.round(v.toDouble() * 10.0) / 10.0
}
