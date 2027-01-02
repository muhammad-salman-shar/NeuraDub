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
        "subject_fire_aura", "subject_neon_outline", "subject_aura_glow", "subject_clone_echo",
        "subject_electric_rim", "subject_bling_sparkle", "subject_doodle_sketch",
        "subject_cyber_plasma", "subject_spotlight_pop", "subject_holo_scan"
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

            if (all || "canvas" in scopes || "camera" in scopes || "crop" in scopes || "background" in scopes || "bg" in scopes || "timeline" in scopes) {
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
                    put("perspective_fov", round1(plan?.perspectiveFov ?: 45f))
                    put("watermark", buildJsonObject {
                        put("enabled", state.watermarkEnabled)
                        put("x", round2(state.watermarkX))
                        put("y", round2(state.watermarkY))
                        put("scale", round2(state.watermarkScale))
                        put("opacity", round2(state.watermarkOpacity))
                    })
                    put("crop", buildJsonObject {
                        val srcW = (clips.firstOrNull()?.width ?: 1920).coerceAtLeast(1)
                        val srcH = (clips.firstOrNull()?.height ?: 1080).coerceAtLeast(1)
                        put("active", state.hasActiveCrop())
                        put("preset", state.cropAspectPreset)
                        put("left", round2(state.cropLeft))
                        put("top", round2(state.cropTop))
                        put("right", round2(state.cropRight))
                        put("bottom", round2(state.cropBottom))
                        put("output_w", kotlin.math.round(srcW * (state.cropRight - state.cropLeft)).toInt().coerceAtLeast(1))
                        put("output_h", kotlin.math.round(srcH * (state.cropBottom - state.cropTop)).toInt().coerceAtLeast(1))
                        put("rotation_deg", state.rotationDeg)
                        put("flip_horizontal", state.flipHorizontal)
                    })
                })
            }

            if (all || "filter" in scopes || "color" in scopes || "adjust" in scopes) {
                put("filter", buildJsonObject {
                    put("preset_id", state.filterPresetId)
                    put("filter_strength", round2(state.filterStrength))
                    put("brightness", round2(state.brightness))
                    put("contrast", round2(state.contrast))
                    put("warmth", round2(state.warmth))
                    put("saturation", round2(state.saturation))
                    put("highlight", round2(state.highlight))
                    put("shadow", round2(state.shadow))
                    put("vignette", round2(state.vignette))
                    put("sharpness", round2(state.sharpness))
                    put("clarity", round2(state.clarity))
                    put("hsl_hue", buildJsonArray { state.hslHue.forEach { add(JsonPrimitive(round2(it))) } })
                    put("hsl_sat", buildJsonArray { state.hslSat.forEach { add(JsonPrimitive(round2(it))) } })
                    put("hsl_lum", buildJsonArray { state.hslLum.forEach { add(JsonPrimitive(round2(it))) } })
                    put("curves_modified", VideoAdjustEngine.isCurveListModified(state.curveMaster) ||
                        VideoAdjustEngine.isCurveListModified(state.curveRed) ||
                        VideoAdjustEngine.isCurveListModified(state.curveGreen) ||
                        VideoAdjustEngine.isCurveListModified(state.curveBlue))
                    if (!state.lutPath.isNullOrBlank()) {
                        put("lut_name", state.lutName)
                        put("lut_strength", round2(state.lutStrength))
                    }
                })
            }

            if (all || "timeline" in scopes || "clips" in scopes || "camera" in scopes || "cutout" in scopes || "chroma" in scopes) {
                var cursorMs = 0L
                put("clips", buildJsonArray {
                    clips.forEachIndexed { idx, c ->
                        val visDur = c.visibleDurationMs()
                        val st = cursorMs
                        cursorMs += visDur
                        add(buildJsonObject {
                            put("index", idx)
                            put("slot_number", idx + 1)
                            put("origin_number", if (c.originSlotNumber > 0) c.originSlotNumber else idx + 1)
                            put("clip_tag", c.sequenceBadge(idx))
                            put("type", if (c.isPhoto) "photo" else "video")
                            put("start_ms", st)
                            put("dur_ms", visDur)
                            put("size", "${c.width}x${c.height}")
                            put("speed", round2(c.speed))
                            put("keep_pitch", c.keepPitch)
                            put("smooth_slow_mo", c.smoothSlowMo)
                            put("stabilize_level", c.stabilizeLevel)
                            if (c.stabilizeLevel != "off") put("stabilize_analyzed", !c.stabilizeTrackPath.isNullOrBlank())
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
                                    put("shadow", round2(c.chromaKeyShadow))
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

            if (all || "effects" in scopes || "layers" in scopes || "animation" in scopes || "animations" in scopes ||
                "mask" in scopes || "masks" in scopes || "cutout" in scopes || "filter" in scopes || "color" in scopes) {
                val vfx = plan?.visualEffects.orEmpty()
                val combos = plan?.comboAnimations.orEmpty()
                val adjs = plan?.adjustmentLayers.orEmpty()
                val ovs = plan?.overlayLayers.orEmpty()
                val subjLayers = plan?.subjectFxLayers.orEmpty()
                val masks = plan?.maskLayers.orEmpty()
                val cuts = plan?.cutoutReveals.orEmpty()
                val cols = plan?.collageLayers.orEmpty()
                val mgs = plan?.motionGraphics.orEmpty()
                val trans = plan?.transitions.orEmpty()
                put("active_layers", buildJsonObject {
                    put("visual_effects_count", vfx.size)
                    put("transitions_count", trans.size)
                    put("combo_animations_count", combos.size)
                    put("adjustment_layers_count", adjs.size)
                    put("overlay_layers_count", ovs.size)
                    put("subject_fx_layers_count", subjLayers.size)
                    put("mask_layers_count", masks.size)
                    put("cutout_reveals_count", cuts.size)
                    put("collage_layers_count", cols.size)
                    put("motion_graphics_count", mgs.size)
                    put("sfx_layers_count", plan?.sfxLayers?.size ?: 0)
                    put("audio_automation_count", plan?.audioAutomations?.size ?: 0)
                    plan?.subjectFx?.let { sf ->
                        if (sf.enabled) {
                            put("subject_fx", buildJsonObject {
                                put("enabled", true)
                                put("bg_blur", round2(sf.bgBlur))
                                put("dark_spotlight", round2(sf.darkSpotlight))
                                put("neon_outline", round2(sf.neonOutline))
                                put("neon_color", String.format(Locale.US, "#%06X", sf.neonColorHex and 0xFFFFFFL))
                                put("subject_glow", round2(sf.subjectGlow))
                            })
                        }
                    }

                    if (ovs.isNotEmpty()) {
                        put("overlay_layers", buildJsonArray {
                            ovs.take(64).forEach { ov ->
                                add(buildJsonObject {
                                    put("id", ov.id)
                                    put("type", ov.type)
                                    put("blend_mode", ov.blendMode)
                                    put("opacity", round2(ov.opacity))
                                    put("start_ms", ov.startMs)
                                    put("end_ms", ov.startMs + ov.durationMs)
                                    put("dur_ms", ov.durationMs)
                                    put("fade_in_ms", ov.fadeInMs)
                                    put("fade_out_ms", ov.fadeOutMs)
                                    if (ov.widthFrac > 0f || ov.heightFrac > 0f) {
                                        put("x", round2(ov.x))
                                        put("y", round2(ov.y))
                                        put("width_frac", round2(ov.widthFrac))
                                        put("height_frac", round2(ov.heightFrac))
                                    }
                                    if (ov.clipIndex >= 0) put("clip_index", ov.clipIndex)
                                    put("color", String.format(Locale.US, "#%06X", ov.colorHex and 0xFFFFFFL))
                                })
                            }
                        })
                        if (ovs.size > 64) {
                            put("overlay_layers_truncated", true)
                            put("overlay_layers_omitted", ovs.size - 64)
                        }
                    }
                    if (vfx.isNotEmpty()) {
                        if (vfx.size > 96) {
                            put("visual_effects_truncated", true)
                            put("visual_effects_omitted", vfx.size - 96)
                        }
                        put("visual_effects", buildJsonArray {
                            vfx.take(96).forEach { fx ->
                                add(buildJsonObject {
                                    put("id", fx.id)
                                    put("type", fx.type)
                                    put("scope", fx.scope)
                                    put("start_ms", fx.startMs)
                                    put("end_ms", fx.startMs + fx.durationMs)
                                    put("dur_ms", fx.durationMs)
                                    put("intensity", round1(fx.intensity))
                                    put("speed", round2(fx.speed))
                                    put("lane_index", fx.laneIndex)
                                    if (fx.clipIndex >= 0) put("clip_index", fx.clipIndex)
                                    put("color", String.format(Locale.US, "#%06X", fx.colorHex and 0xFFFFFFL))
                                    if (fx.keyframeChannels.isNotEmpty()) put("channels", fx.keyframeChannels.size)
                                })
                            }
                        })
                    }
                    if (trans.isNotEmpty()) {
                        put("transitions", buildJsonArray {
                            trans.take(64).forEach { tr ->
                                add(buildJsonObject {
                                    put("id", tr.id)
                                    put("type", tr.type)
                                    put("at_ms", tr.atMs)
                                    put("dur_ms", tr.durationMs)
                                    if (tr.customJson.isNotBlank()) put("is_custom", true)
                                })
                            }
                        })
                    }
                    if (subjLayers.isNotEmpty()) {
                        put("subject_fx_layers", buildJsonArray {
                            subjLayers.take(48).forEach { sl ->
                                add(buildJsonObject {
                                    put("id", sl.id)
                                    put("start_ms", sl.startMs)
                                    put("end_ms", sl.startMs + sl.durationMs)
                                    put("bg_blur", round2(sl.bgBlur))
                                    put("dark_spotlight", round2(sl.darkSpotlight))
                                    put("neon_outline", round2(sl.neonOutline))
                                    put("subject_glow", round2(sl.subjectGlow))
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
                            adjs.take(64).forEach { a ->
                                add(buildJsonObject {
                                    put("id", a.id)
                                    put("label", a.label)
                                    put("preset", a.filterPresetId)
                                    put("filter_strength", round2(a.filterStrength))
                                    put("opacity", round2(a.opacity))
                                    put("start_ms", a.startMs)
                                    put("end_ms", a.startMs + a.durationMs)
                                    put("dur_ms", a.durationMs)
                                    if (a.clipIndex >= 0) put("clip_index", a.clipIndex)
                                    if (a.selectiveColorMode != "none") put("selective_color_mode", a.selectiveColorMode)
                                    if (kotlin.math.abs(a.exposure) > 0.001f) put("exposure", round2(a.exposure))
                                    if (kotlin.math.abs(a.brightness) > 0.001f) put("brightness", round2(a.brightness))
                                    if (kotlin.math.abs(a.contrast) > 0.001f) put("contrast", round2(a.contrast))
                                    if (kotlin.math.abs(a.highlights) > 0.001f) put("highlights", round2(a.highlights))
                                    if (kotlin.math.abs(a.shadows) > 0.001f) put("shadows", round2(a.shadows))
                                    if (kotlin.math.abs(a.saturation) > 0.001f) put("saturation", round2(a.saturation))
                                    if (kotlin.math.abs(a.vibrance) > 0.001f) put("vibrance", round2(a.vibrance))
                                    if (kotlin.math.abs(a.temperature) > 0.001f) put("temperature", round2(a.temperature))
                                    if (kotlin.math.abs(a.tint) > 0.001f) put("tint", round2(a.tint))
                                    if (a.sharpen > 0.001f) put("sharpen", round2(a.sharpen))
                                    if (a.clarity > 0.001f) put("clarity", round2(a.clarity))
                                    if (a.vignette > 0.001f) put("vignette", round2(a.vignette))
                                    if (a.fade > 0.001f) put("fade", round2(a.fade))
                                    if (a.grain > 0.001f) put("grain", round2(a.grain))
                                    if (kotlin.math.abs(a.hueShift) > 0.001f) put("hue_shift", round2(a.hueShift))
                                    if (a.splitToneStrength > 0.001f) {
                                        put("split_tone_strength", round2(a.splitToneStrength))
                                        if (a.shadowColorHex != 0L) put("shadow_color", String.format(Locale.US, "#%06X", a.shadowColorHex and 0xFFFFFFL))
                                        if (a.highlightColorHex != 0L) put("highlight_color", String.format(Locale.US, "#%06X", a.highlightColorHex and 0xFFFFFFL))
                                    }
                                    if (!a.lutPath.isNullOrBlank()) {
                                        put("lut_name", a.lutName)
                                        put("lut_strength", round2(a.lutStrength))
                                    }
                                })
                            }
                        })
                    }
                    if (masks.isNotEmpty()) {
                        put("mask_layers", buildJsonArray {
                            masks.take(48).forEach { m ->
                                add(buildJsonObject {
                                    put("id", m.id)
                                    put("shape", m.shape)
                                    put("x", round2(m.x))
                                    put("y", round2(m.y))
                                    put("width", round2(m.width))
                                    put("height", round2(m.height))
                                    put("rotation_deg", round1(m.rotationDeg))
                                    put("feather", round2(m.feather))
                                    put("corner_radius", round2(m.cornerRadius))
                                    put("invert", m.invert)
                                    put("opacity", round2(m.opacity))
                                    put("mask_space", m.maskSpace)
                                    put("start_ms", m.startMs)
                                    put("end_ms", m.startMs + m.durationMs)
                                    put("channels", m.keyframeChannels.size)
                                })
                            }
                        })
                    }
                    if (combos.isNotEmpty()) {
                        put("combo_animations", buildJsonArray {
                            combos.take(64).forEach { cb ->
                                add(buildJsonObject {
                                    put("id", cb.id)
                                    put("type", cb.type)
                                    put("phase", cb.phase)
                                    put("start_ms", cb.startMs)
                                    put("end_ms", cb.startMs + cb.durationMs)
                                    put("dur_ms", cb.durationMs)
                                    put("intensity", round1(cb.intensity))
                                    put("lane_index", cb.laneIndex)
                                    if (cb.clipIndex >= 0) put("clip_index", cb.clipIndex)
                                    if (cb.keyframeChannels.isNotEmpty()) put("channels", cb.keyframeChannels.size)
                                })
                            }
                        })
                    }
                })
            }

            if (all || "text" in scopes) {
                put("text_clips", buildJsonArray {
                    state.textClips.take(64).forEach { tc ->
                        add(buildJsonObject {
                            put("id", tc.id)
                            put("text", tc.text.take(60))
                            put("start_ms", tc.startMs)
                            put("end_ms", tc.startMs + tc.durationMs)
                            put("dur_ms", tc.durationMs)
                            put("lane_index", tc.laneIndex)
                            put("x", round2(tc.posX))
                            put("y", round2(tc.posY))
                            put("scale", round2(tc.scale))
                            put("rotation_deg", round1(tc.rotationDeg))
                            put("opacity", round2(tc.opacity))
                            put("font_id", tc.fontId)
                            put("font_size", round1(tc.fontSizeSp))
                        put("scale", round2(tc.scale))
                        put("rotate_x", round1(tc.rotateXDeg))
                        put("rotate_y", round1(tc.rotateYDeg))
                        put("wrap_enabled", tc.wrapEnabled)
                            put("anim_in", tc.animIn)
                            put("anim_out", tc.animOut)
                            if (tc.keyframeChannels.isNotEmpty()) put("channels", tc.keyframeChannels.size)
                        })
                    }
                })
            }

            if (all || "pip" in scopes || "camera" in scopes || "crop" in scopes || "mask" in scopes || "cutout" in scopes || "chroma" in scopes || "background" in scopes || "bg" in scopes || "filter" in scopes) {
                put("pip_clips", buildJsonArray {
                    state.pipClips.forEachIndexed { idx, pc ->
                        add(buildJsonObject {
                            put("index", idx)
                            put("id", pc.id)
                            put("type", if (pc.isPhoto) "photo" else "video")
                            put("start_ms", pc.startTimeMs)
                            put("dur_ms", pc.durationMs)
                            put("lane_index", pc.laneIndex)
                            put("x", round2(pc.x))
                            put("y", round2(pc.y))
                            put("width_frac", round2(pc.widthFrac))
                            put("rotation_deg", round1(pc.rotationDeg))
                            put("blend_mode", pc.blendMode)
                            put("opacity", round2(pc.opacity))
                            put("corner_radius", round2(pc.cornerRadius))
                            put("border_width", round1(pc.borderWidthDp))
                            put("speed", round2(pc.speed))
                            put("volume", round2(pc.volume))
                            put("reversed", pc.isReversed)
                            put("speed_ramps_count", pc.effectsPlan?.speedRamps?.size ?: 0)
                            put("chroma_enabled", pc.chromaKeyEnabled)
                            put("camera", buildJsonObject {
                                put("pan_x", round2(pc.canvasPanX))
                                put("pan_y", round2(pc.canvasPanY))
                                put("zoom", round2(pc.canvasZoom))
                                put("rotation_deg", round1(pc.canvasRotationDeg))
                                put("keyframes_count", pc.effectsPlan?.cameraKeyframes?.size ?: 0)
                            })
                            val tfKfTotal = pc.keyframeChannels.values.sumOf { it.keyframes.size }
                            put("transform_keyframes_count", tfKfTotal)
                            if (pc.keyframeChannels.isNotEmpty()) {
                                put("keyframe_channels", buildJsonObject {
                                    pc.keyframeChannels.forEach { (prop, ch) ->
                                        put(prop.name.lowercase(), ch.keyframes.size)
                                    }
                                })
                            }
                            put("crop", buildJsonObject {
                                val pipCropped = pc.cropLeft > 0.002f || pc.cropTop > 0.002f || pc.cropRight < 0.998f || pc.cropBottom < 0.998f
                                put("active", pipCropped)
                                put("preset", pc.cropAspectPreset)
                                put("left", round2(pc.cropLeft))
                                put("top", round2(pc.cropTop))
                                put("right", round2(pc.cropRight))
                                put("bottom", round2(pc.cropBottom))
                                put("rotation_deg", round1(pc.rotationDeg))
                                put("flip_horizontal", pc.flipHorizontal)
                            })
                            put("animation_in", pc.animationIn)
                            put("animation_out", pc.animationOut)
                            put("combo_animations_count", pc.effectsPlan?.comboAnimations?.size ?: 0)
                            put("visual_effects_count", pc.effectsPlan?.visualEffects?.size ?: 0)
                            val pipVfx = pc.effectsPlan?.visualEffects.orEmpty()
                            if (pipVfx.isNotEmpty()) {
                                put("visual_effects", buildJsonArray {
                                    pipVfx.take(32).forEach { pfx ->
                                        add(buildJsonObject {
                                            put("id", pfx.id)
                                            put("type", pfx.type)
                                            put("start_ms", pfx.startMs)
                                            put("dur_ms", pfx.durationMs)
                                            put("intensity", round1(pfx.intensity))
                                        })
                                    }
                                })
                            }
                            put("overlay_layers_count", pc.effectsPlan?.overlayLayers?.size ?: 0)
                            put("mask", buildJsonObject {
                                put("shape", pc.maskShape)
                                put("feather", round2(pc.maskFeather))
                                put("x", round2(pc.maskPosX))
                                put("y", round2(pc.maskPosY))
                                put("rotation_deg", round1(pc.maskRotationDeg))
                                put("space", pc.maskSpace)
                                put("layers_count", pc.effectsPlan?.maskLayers?.size ?: 0)
                            })
                            put("has_cutout", !pc.cutoutPath.isNullOrBlank())
                            if (pc.chromaKeyEnabled) {
                                put("chroma_key", buildJsonObject {
                                    put("enabled", true)
                                    put("color", String.format(Locale.US, "#%06X", pc.chromaKeyColorHex and 0xFFFFFFL))
                                    put("strength", round2(pc.chromaKeyStrength))
                                    put("feather", round2(pc.chromaKeyFeather))
                                    put("shadow", round2(pc.chromaKeyShadow))
                                    put("spill", round2(pc.chromaKeySpill))
                                })
                            }
                            if ((pc.backgroundColorHex ushr 24) > 0L) {
                                put("background_color", String.format(Locale.US, "#%08X", pc.backgroundColorHex and 0xFFFFFFFFL))
                            }
                            put("filter_preset", pc.filterPresetId)
                            put("adjustment_layers_count", pc.effectsPlan?.adjustmentLayers?.size ?: 0)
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
                        put("beats_ms", buildJsonArray { beatsOut.take(240).forEach { add(JsonPrimitive(it)) } })
                        if (strongBeatsMs.isNotEmpty()) {
                            put("strong_beats_ms", buildJsonArray { strongBeatsMs.take(120).forEach { add(JsonPrimitive(it)) } })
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
                            if (item.originClipNumber > 0) {
                                put("origin_number", item.originClipNumber)
                                put("clip_tag", item.sequenceBadge())
                            }
                            if (item.timelineSlots.isNotEmpty()) {
                                put("timeline_slots", buildJsonArray { item.timelineSlots.forEach { s -> add(JsonPrimitive(s)) } })
                            }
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
                    put("audio_folder", buildFolderArray(VirtualFolder.AUDIO))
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

    private fun round2(v: Float): Double = kotlin.math.round(v.toDouble() * 10000.0) / 10000.0
    private fun round1(v: Float): Double = kotlin.math.round(v.toDouble() * 10.0) / 10.0
}
