package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualStorageItem

import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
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

/**
 * Live AI Project & Tool Status Inspector (Build 11A Supercharged).
 * Exposes exact timeline state, per-clip camera & flips, camera_keyframes (with tilt & cubic_bezier),
 * active layer IDs + collage/motion_graphics counts, smart-filtered audio beats_ms / strong_beats_ms,
 * and engine capabilities/limits so AI never guesses unsupported types or hits silent caps.
 */
object AiProjectInspector {

    @Volatile
    var virtualStorageSnapshotProvider: () -> List<VirtualStorageItem> = { emptyList() }

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    private val SUPPORTED_VISUAL_FX = listOf(
        "shake", "rotational_shake", "flash", "strobe", "defocus", "blur_in", "blur_out",
        "invert_flash", "ghost_echo", "stretch_reveal", "crt_bars", "toon_shade",
        "motion_blur", "radial_blur", "rgb_split", "glitch", "bloom", "lens_flare",
        "vhs", "ripple", "embers", "dust", "rain", "snow", "halftone", "starfield", "red_light_leak",
        "subject_neon_outline", "subject_aura_glow", "subject_clone_echo",
        "subject_electric_rim", "subject_spotlight_pop", "subject_holo_scan"
    )

    private val SUPPORTED_MOTION_GRAPHICS = listOf(
        "dashed_ring", "light_ribbon", "shockwave_ring", "viewfinder_frame", "glow_rays"
    )

    fun tryExecuteInspectQuery(
        rawInput: String,
        project: StudioProject,
        currentTimeMs: Long,
        lastStatus: String = "",
        lastWarnings: List<String> = emptyList(),
        detectedBeatsMs: List<Long> = emptyList(),
        strongBeatsMs: List<Long> = emptyList(),
        virtualStorageItems: List<VirtualStorageItem> = virtualStorageSnapshotProvider()
    ): String? {
        val cleaned = rawInput.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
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

        return buildStatusJson(
            project = project,
            currentTimeMs = currentTimeMs,
            scopes = scopes,
            lastStatus = lastStatus,
            lastWarnings = lastWarnings,
            detectedBeatsMs = detectedBeatsMs,
            strongBeatsMs = strongBeatsMs,
            virtualStorageItems = virtualStorageItems
        )
    }

    fun buildStatusJson(
        project: StudioProject,
        currentTimeMs: Long,
        scopes: Set<String> = setOf("all"),
        lastStatus: String = "",
        lastWarnings: List<String> = emptyList(),
        detectedBeatsMs: List<Long> = emptyList(),
        strongBeatsMs: List<Long> = emptyList(),
        virtualStorageItems: List<VirtualStorageItem> = virtualStorageSnapshotProvider()
    ): String {
        val all = "all" in scopes || scopes.isEmpty()
        val state = project.editState
        val clips = project.effectiveVideoClips()
        val plan = state.activeEffectsPlan
        val totalVideoDurMs = clips.sumOf { it.visibleDurationMs() }
        val totalAudioEndMs = state.audioClips.maxOfOrNull { it.endMs() } ?: 0L
        val effectiveDurMs = maxOf(totalVideoDurMs, totalAudioEndMs, project.durationMs, 1000L)

        val root = buildJsonObject {
            put("engine", "NeuraDub-v4")
            put("playhead_ms", currentTimeMs.coerceAtLeast(0L))
            put("total_duration_ms", effectiveDurMs)
            put("video_duration_ms", totalVideoDurMs)
            put("audio_duration_ms", totalAudioEndMs)
            if (lastStatus.isNotBlank()) put("last_status", lastStatus)
            if (lastWarnings.isNotEmpty()) {
                put("warnings", buildJsonArray { lastWarnings.forEach { add(JsonPrimitive(it)) } })
                put("last_warnings", buildJsonArray { lastWarnings.forEach { add(JsonPrimitive(it)) } })
            }
            state.lastBakeInfo?.let { bake ->
                if (bake.filePath.isNotBlank()) {
                    put("last_bake", buildJsonObject {
                        put("file_path", bake.filePath)
                        put("scope", bake.scope)
                        put("width", bake.width)
                        put("height", bake.height)
                        put("fps", bake.fps)
                        put("duration_ms", bake.durationMs)
                        put("source_clip_count", bake.sourceClipCount)
                        if (!bake.galleryUri.isNullOrBlank()) put("gallery_uri", bake.galleryUri)
                        put("baked_at_ms", bake.bakedAtMs)
                    })
                }
            }

            if (all || "canvas" in scopes || "camera" in scopes || "timeline" in scopes) {
                put("canvas", buildJsonObject {
                    put("preset_id", state.canvasPresetId)
                    put("aspect_ratio", state.aspectRatio)
                    put("resolved_aspect_ratio", round2(project.resolvedCanvasAspectRatio()))
                    put("fit_mode", state.canvasFitMode)
                    put("bg_mode", state.canvasBgMode)
                    put("bg_color", String.format(Locale.US, "#%06X", state.canvasBgColorHex and 0xFFFFFFL))
                    if (state.canvasBgMode == "gradient") {
                        put("bg_gradient_end", String.format(Locale.US, "#%06X", state.canvasBgGradientEndHex and 0xFFFFFFL))
                    }
                    if (!state.canvasBgImageUri.isNullOrBlank()) {
                        put("bg_image_uri", state.canvasBgImageUri)
                    }
                    put("zoom", round2(state.canvasZoom))
                    put("pan_x", round2(state.canvasPanX))
                    put("pan_y", round2(state.canvasPanY))
                    put("rotation_deg", state.rotationDeg)
                    put("flip_horizontal", state.flipHorizontal)
                    put("mirror_edges", state.canvasMirrorEdges)
                    put("motion_tile", plan?.motionTile == true || state.canvasMirrorEdges)
                    put("motion_tile_mirror", state.canvasMirrorEdges || (plan?.motionTileMirror ?: true))
                    put("auto_motion_blur", plan?.autoMotionBlur == true)
                    put("shutter_angle", round1(plan?.shutterAngle ?: 180f))
                    put("watermark", buildJsonObject {
                        put("enabled", state.watermarkEnabled)
                        put("x", round2(state.watermarkX))
                        put("y", round2(state.watermarkY))
                        put("scale", round2(state.watermarkScale))
                        put("opacity", round2(state.watermarkOpacity))
                    })
                    put("crop", buildJsonObject {
                        put("active", state.hasActiveCrop())
                        put("preset", state.cropAspectPreset)
                        put("left", round2(state.cropLeft))
                        put("top", round2(state.cropTop))
                        put("right", round2(state.cropRight))
                        put("bottom", round2(state.cropBottom))
                    })
                })
            }

            if (all || "timeline" in scopes || "clips" in scopes || "camera" in scopes) {
                var cursorMs = 0L
                put("clips", buildJsonArray {
                    clips.forEachIndexed { idx, c ->
                        val visDur = c.visibleDurationMs()
                        val st = cursorMs
                        cursorMs += visDur
                        add(buildJsonObject {
                            put("index", idx)
                            put("type", if (c.isPhoto) "photo" else "video")
                            put("start_ms", st)
                            put("dur_ms", visDur)
                            put("size", "${c.width}x${c.height}")
                            put("speed", round2(c.speed))
                            put("volume", round2(if (c.isMuted) 0f else c.volume))
                            put("flipped", c.flipX)
                            put("source_start_ms", (c.trimStartRatio.toDouble() * c.durationMs.toDouble()).toLong())
                            put("source_end_ms", (c.trimEndRatio.toDouble() * c.durationMs.toDouble()).toLong())
                            if (c.isReversed) put("reversed", true)
                            if (c.isMuted) put("muted", true)
                            if (c.transitionOutType != "none") {
                                put("transition_out", "${c.transitionOutType} (${c.transitionOutDurationMs}ms)")
                            }
                            put("camera", buildJsonObject {
                                put("fit_mode", c.canvasFitMode)
                                put("pan_x", round2(c.canvasPanX))
                                put("pan_y", round2(c.canvasPanY))
                                put("zoom", round2(c.canvasZoom))
                                val zSl = if (c.canvasZoom <= 1.0f) ((c.canvasZoom.coerceIn(0.5f, 1.0f) - 1.0f) / 0.5f) * 50f else ((c.canvasZoom.coerceIn(1.0f, 3.0f) - 1.0f) / 2.0f) * 100f
                                put("zoom_slider", round1(zSl))
                                put("rotation_deg", round1(c.canvasRotationDeg))
                                put("flip_x", c.flipX)
                                put("flip_y", c.flipY)
                            })
                            val bbox = AiVisualDebugEngine.getCachedSubjectBbox(c.id)
                            if (bbox != null) {
                                put("subject_bbox", buildJsonArray {
                                    add(JsonPrimitive(round2(bbox.minX)))
                                    add(JsonPrimitive(round2(bbox.minY)))
                                    add(JsonPrimitive(round2(bbox.maxX)))
                                    add(JsonPrimitive(round2(bbox.maxY)))
                                })
                                put("face_center", buildJsonArray {
                                    add(JsonPrimitive(round2(bbox.faceCenterX)))
                                    add(JsonPrimitive(round2(bbox.faceCenterY)))
                                })
                            }
                            if (c.chromaKeyEnabled) {
                                put("chroma_key", buildJsonObject {
                                    put("enabled", true)
                                    put("color", String.format(Locale.US, "#%06X", c.chromaKeyColorHex and 0xFFFFFFL))
                                    put("strength", round2(c.chromaKeyStrength))
                                    put("feather", round2(c.chromaKeyFeather))
                                    put("spill", round2(c.chromaKeySpill))
                                })
                            }
                        })
                    }
                })
            }

            if (all || "camera" in scopes) {
                val kfs = plan?.cameraKeyframes.orEmpty()
                put("camera_keyframes_count", kfs.size)
                put("camera_keyframes", buildJsonArray {
                    kfs.forEach { k ->
                        add(buildJsonObject {
                            put("id", k.id)
                            put("time_ms", k.timeMs)
                            put("scale", round2(k.scale))
                            put("pan_x", round2(k.panX))
                            put("pan_y", round2(k.panY))
                            put("rotation", round1(k.rotationDeg))
                            if (kotlin.math.abs(k.tiltDeg) > 0.05f) put("rotate_x", round1(k.tiltDeg))
                            if (kotlin.math.abs(k.rotateYDeg) > 0.05f) put("rotate_y", round1(k.rotateYDeg))
                            if (kotlin.math.abs(k.perspectiveFov - 45f) > 0.1f) put("perspective_fov", round1(k.perspectiveFov))
                            put("easing", k.easing)
                            if (k.cubicBezier.size == 4) {
                                put("cubic_bezier", buildJsonArray {
                                    k.cubicBezier.forEach { b -> add(JsonPrimitive(round2(b))) }
                                })
                            }
                        })
                    }
                })
            }

            if (all || "effects" in scopes || "layers" in scopes) {
                val vfx = plan?.visualEffects.orEmpty()
                val combos = plan?.comboAnimations.orEmpty()
                val adjs = plan?.adjustmentLayers.orEmpty()
                val ovs = plan?.overlayLayers.orEmpty()
                val masks = plan?.maskLayers.orEmpty()
                val cuts = plan?.cutoutReveals.orEmpty()
                val cols = plan?.collageLayers.orEmpty()
                val mgs = plan?.motionGraphics.orEmpty()
                put("active_layers", buildJsonObject {
                    put("visual_effects_count", vfx.size)
                    put("combo_animations_count", combos.size)
                    put("adjustment_layers_count", adjs.size)
                    put("overlay_layers_count", ovs.size)
                    put("mask_layers_count", masks.size)
                    put("cutout_reveals_count", cuts.size)
                    put("collage_layers_count", cols.size)
                    put("motion_graphics_count", mgs.size)
                    put("sfx_layers_count", plan?.sfxLayers?.size ?: 0)
                    put("audio_automation_count", plan?.audioAutomations?.size ?: 0)

                    if (ovs.isNotEmpty()) {
                        put("overlay_layers", buildJsonArray {
                            ovs.take(30).forEach { ov ->
                                add(buildJsonObject {
                                    put("id", ov.id)
                                    put("type", ov.type)
                                    put("blend_mode", ov.blendMode)
                                    put("opacity", round2(ov.opacity))
                                    put("start_ms", ov.startMs)
                                    put("end_ms", ov.startMs + ov.durationMs)
                                })
                            }
                        })
                    }
                    if (vfx.isNotEmpty()) {
                        put("visual_effects", buildJsonArray {
                            vfx.take(30).forEach { fx ->
                                add(buildJsonObject {
                                    put("id", fx.id)
                                    put("type", fx.type)
                                    put("start_ms", fx.startMs)
                                    put("end_ms", fx.startMs + fx.durationMs)
                                    put("dur_ms", fx.durationMs)
                                    put("intensity", fx.intensity)
                                })
                            }
                        })
                    }
                    if (cuts.isNotEmpty()) {
                        put("cutout_reveals", buildJsonArray {
                            cuts.forEach { cut ->
                                add(buildJsonObject {
                                    put("id", cut.id)
                                    put("clip_index", cut.clipIndex)
                                    put("start_ms", cut.startMs)
                                    put("end_ms", cut.startMs + cut.durationMs)
                                    put("dur_ms", cut.durationMs)
                                    put("style", cut.revealStyle)
                                    if (cut.hasEndOffset) {
                                        put("from", "[${round2(cut.offsetX)},${round2(cut.offsetY)}]")
                                        put("to", "[${round2(cut.endOffsetX)},${round2(cut.endOffsetY)}]")
                                    }
                                })
                            }
                        })
                    }
                    if (adjs.isNotEmpty()) {
                        put("adjustment_layers", buildJsonArray {
                            adjs.take(24).forEach { a ->
                                add(buildJsonObject {
                                    put("id", a.id)
                                    put("start_ms", a.startMs)
                                    put("end_ms", a.startMs + a.durationMs)
                                })
                            }
                        })
                    }
                    if (ovs.isNotEmpty()) {
                        put("overlay_layers", buildJsonArray {
                            ovs.take(24).forEach { o ->
                                add(buildJsonObject {
                                    put("id", o.id)
                                    put("type", o.type)
                                    put("start_ms", o.startMs)
                                    put("end_ms", o.startMs + o.durationMs)
                                })
                            }
                        })
                    }
                    if (masks.isNotEmpty()) {
                        put("mask_layers", buildJsonArray {
                            masks.take(24).forEach { m ->
                                add(buildJsonObject {
                                    put("id", m.id)
                                    put("shape", m.shape)
                                    put("start_ms", m.startMs)
                                    put("end_ms", m.startMs + m.durationMs)
                                    put("channels", m.keyframeChannels.size)
                                })
                            }
                        })
                    }
                    if (combos.isNotEmpty()) {
                        put("combo_animations", buildJsonArray {
                            combos.take(24).forEach { cb ->
                                add(buildJsonObject {
                                    put("id", cb.id)
                                    put("type", cb.type)
                                    put("start_ms", cb.startMs)
                                    put("end_ms", cb.startMs + cb.durationMs)
                                })
                            }
                        })
                    }
                })
            }

            if (all || "text" in scopes) {
                put("text_clips", buildJsonArray {
                    state.textClips.take(25).forEach { tc ->
                        add(buildJsonObject {
                            put("id", tc.id)
                            put("text", tc.text.take(40))
                            put("start_ms", tc.startMs)
                            put("end_ms", tc.startMs + tc.durationMs)
                            put("x", round2(tc.posX))
                            put("y", round2(tc.posY))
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
                            put("blend_mode", pc.blendMode)
                            put("opacity", round2(pc.opacity))
                            put("chroma_enabled", pc.chromaKeyEnabled)
                        })
                    }
                })
            }

            if (all || "audio" in scopes || "beats" in scopes) {
                put("audio_clips", buildJsonArray {
                    state.audioClips.forEachIndexed { idx, ac ->
                        add(buildJsonObject {
                            put("index", idx)
                            put("id", ac.id)
                            put("title", ac.title)
                            put("start_ms", ac.startMs)
                            put("end_ms", ac.endMs())
                            put("vol", round2(ac.volume))
                            put("muted", ac.isMuted)
                        })
                    }
                })
                // Expose beats from EITHER external audio tracks OR embedded video audio!
                val beatsOut = if (detectedBeatsMs.isNotEmpty()) detectedBeatsMs else plan?.detectedBeatMs.orEmpty()
                if (beatsOut.isNotEmpty()) {
                    put("audio_beats", buildJsonObject {
                        put("source", if (state.audioClips.isNotEmpty()) "audio_track" else "video_embedded")
                        put("beats_ms", buildJsonArray { beatsOut.take(90).forEach { add(JsonPrimitive(it)) } })
                        if (strongBeatsMs.isNotEmpty()) {
                            put("strong_beats_ms", buildJsonArray { strongBeatsMs.take(32).forEach { add(JsonPrimitive(it)) } })
                        }
                    })
                }
            }

            if (all || "storage" in scopes || "virtual_storage" in scopes || "files" in scopes || "reference" in scopes) {
                fun buildFolderArray(folder: VirtualFolder) = buildJsonArray {
                    virtualStorageItems.filter { it.folder == folder }.forEachIndexed { idx, item ->
                        add(buildJsonObject {
                            put("index", idx)
                            put("id", item.id)
                            put("name", item.name)
                            put("storage_uri", item.storageUri())
                            put("kind", item.kind.name.lowercase(Locale.US))
                            if (item.durationMs > 0L) put("duration_ms", item.durationMs)
                            if (item.width > 0 && item.height > 0) {
                                put("width", item.width)
                                put("height", item.height)
                            }
                        })
                    }
                }
                put("virtual_storage", buildJsonObject {
                    put("my_folder", buildFolderArray(VirtualFolder.MY))
                    put("reference_folder", buildFolderArray(VirtualFolder.REFERENCE))
                    put("total_count", virtualStorageItems.size)
                })
            }

            if (all || "tools" in scopes || "capabilities" in scopes) {
                put("capabilities", buildJsonObject {
                    put("video_tools", buildJsonArray {
                        VideoTool.entries.forEach { t -> add(JsonPrimitive(t.name.lowercase(Locale.US))) }
                    })
                    put("visual_effects", buildJsonArray {
                        SUPPORTED_VISUAL_FX.forEach { add(JsonPrimitive(it)) }
                    })
                    put("overlay_layers", buildJsonArray {
                        StudioContractRegistry.OVERLAY_TYPES.forEach { add(JsonPrimitive(it)) }
                    })
                    put("motion_graphics", buildJsonArray {
                        SUPPORTED_MOTION_GRAPHICS.forEach { add(JsonPrimitive(it)) }
                    })
                    put("timeline_ops", buildJsonArray {
                        StudioContractRegistry.TIMELINE_OPS.forEach { add(JsonPrimitive(it)) }
                    })
                    put("gpu_shaders", buildJsonArray {
                        add(JsonPrimitive("motion_tile"))
                        add(JsonPrimitive("motion_tile_mirror"))
                        add(JsonPrimitive("auto_motion_blur"))
                        add(JsonPrimitive("shutter_angle"))
                        add(JsonPrimitive("true_3d_perspective_rotate_x_rotate_y_fov"))
                    })
                    put("pipeline_ops", buildJsonArray {
                        add(JsonPrimitive("bake_and_reload"))
                    })
                    put("limits", buildJsonObject {
                        put("camera_keyframes", 250)
                        put("cutout_reveals", 24)
                        put("visual_effects", 96)
                        put("overlay_layers", 48)
                        put("motion_graphics", 48)
                        put("adjustment_layers", 64)
                        put("mask_layers", 32)
                    })
                })
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    private fun round2(v: Float): Double = kotlin.math.round(v.toDouble() * 100.0) / 100.0
    private fun round1(v: Float): Double = kotlin.math.round(v.toDouble() * 10.0) / 10.0
}
