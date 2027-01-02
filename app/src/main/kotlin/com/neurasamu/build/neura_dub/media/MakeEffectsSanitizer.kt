package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.media.contract.StudioContractRegistry
import com.neurasamu.build.neura_dub.model.EffectsAudioFxSpec
import com.neurasamu.build.neura_dub.model.EffectsBeatSyncSpec
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.model.EffectsCollageCardItem
import com.neurasamu.build.neura_dub.model.EffectsColorGradeSpec
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxLayer
import com.neurasamu.build.neura_dub.model.EffectsAdjustmentLayer
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsCutAction
import com.neurasamu.build.neura_dub.model.EffectsCutoutRevealItem
import com.neurasamu.build.neura_dub.model.EffectsFreezeFrame
import com.neurasamu.build.neura_dub.model.EffectsKineticTextSpec
import com.neurasamu.build.neura_dub.model.EffectsStickySpec
import com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer
import com.neurasamu.build.neura_dub.model.EffectsMotionGraphicItem
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EditSnapshot
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import com.neurasamu.build.neura_dub.model.EffectsAudioOp
import com.neurasamu.build.neura_dub.model.EffectsCanvasOps
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsSfxItem
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxSpec
import com.neurasamu.build.neura_dub.model.EffectsTimelineOp
import com.neurasamu.build.neura_dub.model.EffectsTransitionItem
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
import com.neurasamu.build.neura_dub.model.AnimatableProperty
import com.neurasamu.build.neura_dub.model.EasingCurve
import com.neurasamu.build.neura_dub.model.EffectsPipKeyframeSpec
import com.neurasamu.build.neura_dub.model.Keyframe
import com.neurasamu.build.neura_dub.model.KeyframeChannel
import com.neurasamu.build.neura_dub.model.MakeEffectsSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

sealed class SanitizeResult {
    data class Success(
        val spec: MakeEffectsSpec,
        val warnings: List<String>,
        val activeModuleCount: Int
    ) : SanitizeResult()

    data class Failure(val reason: String) : SanitizeResult()
}

object MakeEffectsSanitizer {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val VALID_VISUAL_TYPES = setOf(
        "shake", "rotational_shake", "flash", "strobe", "motion_blur",
        "radial_blur", "rgb_split", "chromatic_aberration", "glitch",
        "smooth_bloom", "bloom", "glow", "lens_flare", "vhs", "scanlines", "ripple",
        "embers", "dust", "rain", "snow", "particles",
        "defocus", "blur_in", "blur_out", "invert_flash", "solarize",
        "ghost_echo", "stretch_reveal", "crt_bars", "toon_shade", "cartoon",
        "halftone", "dot_grid", "starfield", "speed_lines", "red_light_leak",
        "subject_fire_aura", "subject_neon_outline", "subject_aura_glow", "subject_clone_echo",
        "subject_electric_rim", "subject_bling_sparkle", "subject_doodle_sketch",
        "subject_cyber_plasma", "subject_spotlight_pop", "subject_holo_scan"
    )

    private val VALID_MODES = setOf("replace", "merge", "patch")
    private val VALID_SELECTIVE_MODES = setOf("none", "bw", "bw_red", "bw_blue", "bw_gold")

    private val VALID_TIMELINE_OPS = setOf(
        "reset_timeline", "set_photo_duration", "apply_all_photo_duration", "trim_clip", "split_at_ms",
        "delete_clip_index", "delete_range_ms", "copy_clip_index", "duplicate_clip_index",
        "reorder_clips", "set_clip_order", "set_clip_speed", "reverse_clip",
        "set_clip_transition", "apply_all_transitions", "set_clip_volume", "set_clip_chroma_key",
        "set_clip_camera", "flip_clip_horizontal", "flip_clip_vertical",
        "add_blank_clip", "screenshot_at_ms",
        "auto_reframe", "motion_track",
        "add_clip_from_storage", "add_pip_from_storage", "set_canvas_bg_from_storage",
        "apply_canvas_to_all", "reset_canvas_framing",
        "reset_clip_camera", "clear_camera_keyframes",
        "set_crop", "reset_crop",
        "clear_combo_animations", "clear_visual_effects", "clear_overlay_layers", "clear_subject_fx",
        "clear_masks", "reset_mask",
        "reset_clip_chroma_key", "enable_cutout", "clear_cutouts",
        "set_background", "reset_background",
        "reset_filter", "clear_adjustment_layers",
        "clear_texts", "clear_speed_ramps", "set_clip_stabilize",
        "split_pip", "copy_pip", "duplicate_pip", "delete_pip"
    )

    private val VALID_AUDIO_OPS = setOf(
        "split_audio_at_ms", "trim_audio", "delete_audio_range", "shift_audio_start_ms",
        "set_audio_volume", "set_audio_speed", "duplicate_audio", "delete_audio_index",
        "sync_video_to_audio_duration", "clamp_audio_to_video", "add_audio_from_storage"
    )

    private val VALID_CANVAS_RATIOS = setOf(
        "16:9", "9:16", "1:1", "4:5", "3:4", "4:3", "2:3", "3:2", "2.35:1", "2:1", "1:2", "original", "fit"
    )

    private val VALID_CANVAS_BG_MODES = setOf("solid_color", "gradient", "blur", "black", "image")
    private val VALID_CANVAS_FIT_MODES = setOf("fit", "fill", "crop")

    /**
     * Simulates timeline_ops & audio_ops against current EditSnapshot to compute the true
     * post-op effective timeline duration BEFORE any beat detection or timestamp clamping.
     */
    fun projectEffectiveDurationMs(
        current: EditSnapshot,
        spec: MakeEffectsSpec,
        fallbackDurationMs: Long = 1_000L
    ): Long {
        val clips = current.videoClips.toMutableList()
        for (op in spec.timelineOps) {
            when (op.op) {
                "set_photo_duration" -> {
                    if (op.clipIndex in clips.indices && clips[op.clipIndex].isPhoto) {
                        clips[op.clipIndex] = clips[op.clipIndex].copy(
                            durationMs = op.durationMs.coerceIn(100L, 600_000L),
                            trimStartRatio = 0f,
                            trimEndRatio = 1f,
                            sourceMinRatio = 0f,
                            sourceMaxRatio = 1f
                        )
                    }
                }
                "apply_all_photo_duration" -> {
                    val dur = op.durationMs.coerceIn(100L, 600_000L)
                    for (i in clips.indices) {
                        if (clips[i].isPhoto) {
                            clips[i] = clips[i].copy(
                                durationMs = dur,
                                trimStartRatio = 0f,
                                trimEndRatio = 1f,
                                sourceMinRatio = 0f,
                                sourceMaxRatio = 1f
                            )
                        }
                    }
                }
                "trim_clip" -> {
                    if (op.clipIndex in clips.indices) {
                        val c = clips[op.clipIndex]
                        val curVis = c.visibleDurationMs().coerceAtLeast(100L)
                        val span = (c.trimEndRatio - c.trimStartRatio).coerceAtLeast(0.0005f)
                        val sR = when {
                            op.startRatio >= 0f -> op.startRatio.coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                            op.startMs > 0L -> (c.trimStartRatio + span * (op.startMs.toFloat() / curVis.toFloat()).coerceIn(0f, 0.98f))
                                .coerceIn(c.sourceMinRatio, c.sourceMaxRatio)
                            else -> c.trimStartRatio
                        }
                        val eR = when {
                            op.endRatio >= 0f -> op.endRatio.coerceIn((sR + 0.001f).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                            op.endMs > 0L -> (c.trimStartRatio + span * (op.endMs.toFloat() / curVis.toFloat()).coerceIn(0.01f, 1f))
                                .coerceIn((sR + 0.001f).coerceAtMost(c.sourceMaxRatio), c.sourceMaxRatio)
                            else -> c.trimEndRatio.coerceAtLeast((sR + 0.001f).coerceAtMost(c.sourceMaxRatio))
                        }
                        clips[op.clipIndex] = c.copy(trimStartRatio = sR, trimEndRatio = eR)
                    }
                }
                "delete_clip_index" -> {
                    if (clips.size > 1 && op.clipIndex in clips.indices) {
                        clips.removeAt(op.clipIndex)
                    }
                }
                "copy_clip_index" -> {
                    if (op.clipIndex in clips.indices && clips.size < 40) {
                        clips.add(op.clipIndex + 1, clips[op.clipIndex])
                    }
                }
                "duplicate_clip_index" -> {
                    if (op.clipIndex in clips.indices && clips.size < 40) {
                        clips.add(clips[op.clipIndex])
                    }
                }
                "set_clip_speed" -> {
                    if (op.clipIndex in clips.indices) {
                        clips[op.clipIndex] = clips[op.clipIndex].copy(speed = op.speed.coerceIn(0.1f, 4.0f))
                    }
                }
            }
        }
        val videoDur = clips.sumOf { it.visibleDurationMs() }
        val audioMaxEnd = current.audioClips.maxOfOrNull { it.endMs() } ?: 0L
        val wantsAudioSync = spec.audioOps.any { it.op == "sync_video_to_audio_duration" }
        val base = if (wantsAudioSync && audioMaxEnd > 0L) maxOf(videoDur, audioMaxEnd) else maxOf(videoDur, audioMaxEnd, fallbackDurationMs)
        return base.coerceAtLeast(1_000L)
    }

    private val VALID_TRANSITIONS = setOf(
        "whip_pan", "zoom_through", "glitch_cut", "light_leak",
        "light_leak_flash", "cross_dissolve", "slide", "luma_fade",
        "blur_transition", "invert_cut", "filmstrip_roll", "red_light_leak"
    )

    private val VALID_COMBO_ANIMS = setOf(
        "slide", "slide_left", "slide_right", "swing",
        "zoom_burst", "shake_in", "spin", "pop"
    )

    private val VALID_MOTION_GRAPHICS = setOf(
        "dashed_ring", "light_ribbon", "shockwave_ring", "viewfinder_frame", "glow_rays"
    )

    private val VALID_EASINGS = setOf(
        "linear", "ease_in", "ease_out", "ease_in_out", "bounce", "elastic",
        "expo_out", "expo_in", "snappy", "whip", "overshoot", "ease_in_1", "ease_in_2", "ease_out_1", "ease_out_2", "bounce_1", "bounce_2", "bounce_3")

    private val VALID_FONTS = setOf(
        "bold", "sans", "serif", "condensed", "mono", "display",
        "thin", "light", "medium", "slab", "casual", "cursive", "wide"
    )
    private val VALID_TEXT_ANIMS = setOf(
        "none", "fade", "pop", "slide_left", "slide_right", "slide_up", "slide_down", "typewriter", "custom_json"
    )

    fun parseAndSanitize(rawInput: String): SanitizeResult {
        val cleaned = extractJsonObjectString(rawInput)
            ?: return SanitizeResult.Failure("Code incomplete: paste a valid JSON block starting with { and ending with }.")

        val rawRoot = try {
            val elem = lenientJson.parseToJsonElement(cleaned)
            elem as? JsonObject
                ?: return SanitizeResult.Failure("Code format invalid: root must be a JSON object.")
        } catch (_: Exception) {
            return SanitizeResult.Failure("Code incomplete or syntax error: check commas, quotes, and closing braces.")
        }
        val root = unwrapRootObject(rawRoot)

        val warnings = mutableListOf<String>()
        val unknownTopKeys = StudioContractRegistry.findUnknownTopLevelKeys(root.keys)
        for (uk in unknownTopKeys.take(8)) {
            warnings += "Unknown top-level key ignored: '$uk'"
        }
        val schemaVer = root.intAny("schema_version", "schemaVersion") ?: 4
        if (schemaVer > StudioContractRegistry.SCHEMA_VERSION) {
            warnings += "Newer schema v$schemaVer adapted to v${StudioContractRegistry.SCHEMA_VERSION} engine."
        }
        val resetTimeline = root.boolAny("reset_timeline", "resetTimeline") ?: false
        val name = root.strAny("name", "title", "preset_name")?.take(48)?.ifBlank { "Custom AI Effect" }
            ?: "Custom AI Effect"
        val rawMode = normalizeToken(root.strAny("mode", "apply_mode", "applyMode") ?: "replace")
        val applyMode = if (rawMode in VALID_MODES) rawMode else "replace"
        val deleteIds = root.arrAny("delete_ids", "deleteIds", "remove_ids", "removeIds")
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.take(48)?.takeIf { s -> s.isNotEmpty() } }
            ?.distinct()
            ?.take(64)
            ?: emptyList()
        val smoothSlowMo = root.boolAny("smooth_slow_mo", "smoothSlowMo", "optical_flow", "smooth_slowmo") ?: false

        // 0A. Canvas Operations (100% Atomic Control: all 13 presets, per-clip/apply-all framing,
        //     zoom_slider [-50..100], edge-align arrows, mirror_edges ON/OFF, BG color/gradient/blur/image, watermark, crop)
        val canvasObj = root.objAny("canvas_ops", "canvasOps", "canvas")
        val rootWatermarkObj = root.objAny("watermark")
        val rootCropObj = root.objAny("crop", "crop_ops", "cropOps", "crop_box", "cropBox")
        val rootBgObj = root.objAny("background", "bg", "add_bg", "canvas_bg", "background_ops")
        val parsedMotionTile = root.boolAny("motion_tile", "motionTile", "mirror_edges", "mirrorEdges")
            ?: canvasObj?.boolAny("motion_tile", "motionTile", "mirror_edges", "mirrorEdges")
        val hasMotionTile = parsedMotionTile != null
        val motionTile = parsedMotionTile ?: false
        val motionTileMirror = (root.boolAny("motion_tile_mirror", "motionTileMirror")
            ?: canvasObj?.boolAny("motion_tile_mirror", "motionTileMirror")) ?: true
        val parsedAutoBlur = root.boolAny("auto_motion_blur", "autoMotionBlur", "velocity_motion_blur")
            ?: canvasObj?.boolAny("auto_motion_blur", "autoMotionBlur", "velocity_motion_blur")
        val hasAutoMotionBlur = parsedAutoBlur != null
        val autoMotionBlur = parsedAutoBlur ?: false
        val parsedShutter = root.floatAny("shutter_angle", "shutterAngle")
            ?: canvasObj?.floatAny("shutter_angle", "shutterAngle")
        val hasShutterAngle = parsedShutter != null
        val shutterAngle = (parsedShutter ?: 180f).coerceIn(15f, 360f)
        val parsedFov = root.floatAny("perspective_fov", "perspectiveFov", "fov")
            ?: canvasObj?.floatAny("perspective_fov", "perspectiveFov", "fov")
        val hasPerspectiveFov = parsedFov != null
        val defaultPerspectiveFov = (parsedFov ?: 45f).coerceIn(20f, 110f)
        val canvasOps = parseCanvasOps(root, canvasObj, rootWatermarkObj, rootCropObj, rootBgObj, hasMotionTile)

        // 0B. Full-Control Timeline Operations (Zero-Touch Commander)
        val timelineOps = mutableListOf<EffectsTimelineOp>()
        // Pre-parse reusable AI custom_transitions definitions (Build 14B + Phase 2 direct placement)
        val definedCustomTransitions = LinkedHashMap<String, CustomClipTransitionSpec>()
        val directCustomTransitions = mutableListOf<EffectsTransitionItem>()
        root.arrAny("custom_transitions", "customTransitions")?.forEachIndexed { cIdx, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val spec = CustomTransitionEngine.parseFromJsonObject(o)
            definedCustomTransitions[spec.id] = spec
            definedCustomTransitions["custom:${spec.id}"] = spec
            definedCustomTransitions[spec.name.trim().lowercase()] = spec
            val hasDirectTiming = o.timeMsAny("at_ms", "timestamp_ms", "time_ms", "start_ms", "atMs", secKeys = arrayOf("at_sec", "time_sec")) != null ||
                o.intAny("clip_index", "clipIndex") != null
            if (hasDirectTiming) {
                val atMs = (o.timeMsAny("at_ms", "timestamp_ms", "time_ms", "start_ms", "atMs", secKeys = arrayOf("at_sec", "time_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
                val durMs = (o.timeMsAny("duration_ms", "durationMs", "dur_ms", secKeys = arrayOf("duration_sec")) ?: spec.durationMs).coerceIn(100L, 2000L)
                val rawInt = o.floatAny("intensity", "strength") ?: spec.intensity
                val normInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.1f, 1f) else rawInt.coerceIn(0.1f, 1f)
                val trId = o.strAny("id")?.take(48)?.ifBlank { null } ?: spec.id.ifBlank { "ctr_$cIdx" }
                directCustomTransitions += EffectsTransitionItem(
                    id = trId,
                    type = "custom:${spec.id}",
                    atMs = atMs,
                    durationMs = durMs,
                    intensity = normInt,
                    clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                    customJson = CustomTransitionEngine.encodeSpec(spec)
                )
            }
        }

        root.arrAny("timeline_ops", "timelineOps", "clip_ops", "clipOps")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawOp = normalizeToken(o.strAny("op", "action", "type", "command") ?: "")
            val resolvedOp = resolveTimelineOp(rawOp)
            if (resolvedOp == null) {
                if (rawOp.isNotEmpty()) warnings += "Skipped unsupported timeline_op: $rawOp"
                return@forEach
            }
            if (resolvedOp != rawOp) warnings += "Auto-mapped timeline_op '$rawOp' -> '$resolvedOp'."
            val rawTrans = normalizeToken(o.strAny("transition_type", "transitionType", "transition") ?: "none")
            val inlineCustomTrObj = o.objAny("custom_transition", "customTransition", "custom")
            val resolvedCustomTrSpec: CustomClipTransitionSpec? = when {
                inlineCustomTrObj != null -> CustomTransitionEngine.parseFromJsonObject(inlineCustomTrObj)
                rawTrans in definedCustomTransitions -> definedCustomTransitions[rawTrans]
                rawTrans == "custom" && CustomTransitionEngine.hasInlineCustomKeys(o) -> CustomTransitionEngine.parseFromJsonObject(o)
                else -> null
            }
            val customTrJson = resolvedCustomTrSpec?.let { CustomTransitionEngine.encodeSpec(it) } ?: ""
            val safeTrans = when {
                resolvedCustomTrSpec != null -> "custom:${resolvedCustomTrSpec.id}"
                rawTrans.startsWith("custom:") -> rawTrans
                rawTrans == "none" -> "none"
                else -> resolveTransition(rawTrans) ?: "cross_dissolve"
            }
            val stMs = (o.timeMsAny("start_ms", "startMs", "from_ms", secKeys = arrayOf("start_sec", "from_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
            val enMs = (o.timeMsAny("end_ms", "endMs", "to_ms", secKeys = arrayOf("end_sec", "to_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
            val durOpMs = (o.timeMsAny("duration_ms", "durationMs", secKeys = arrayOf("duration_sec", "duration_s", "seconds")) ?: 2_000L).coerceIn(100L, 600_000L)
            val atOpMs = (o.timeMsAny("at_ms", "atMs", "timestamp_ms", "time_ms", secKeys = arrayOf("at_sec", "time_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
            val orderList = o.arrAny("order", "clip_order", "sequence", "indices", "new_order")
                ?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }
                ?.filter { it in 0..64 }
                .orEmpty()
            val defaultOpColor = if (resolvedOp == "add_blank_clip") 0xFF000000L else 0xFF00FF00L
            val ckColorHex = parseColorHex(o.strAny("color", "color_hex", "colorHex", "key_color")) ?: defaultOpColor
            fun normCk01(raw: Float): Float = if (raw > 1.5f) (raw / 100f).coerceIn(0f, 1f) else raw.coerceIn(0f, 1f)
            timelineOps += EffectsTimelineOp(
                op = resolvedOp,
                clipIndex = (o.intAny("clip_index", "clipIndex", "index", "from_index", "insert_index")
                    ?: if (resolvedOp == "add_blank_clip") -1 else 0).coerceIn(-1, 64),
                toIndex = (o.intAny("to_index", "toIndex", "target_index") ?: 0).coerceIn(0, 64),
                order = orderList,
                durationMs = durOpMs,
                startRatio = o.floatAny("start_ratio", "startRatio", "trim_start")?.coerceIn(0f, 0.995f) ?: -1f,
                endRatio = o.floatAny("end_ratio", "endRatio", "trim_end")?.coerceIn(0.005f, 1f) ?: -1f,
                atMs = atOpMs,
                startMs = stMs,
                endMs = enMs,
                speed = (o.floatAny("speed", "rate") ?: 1.0f).coerceIn(0.1f, 4.0f),
                transitionType = safeTrans,
                transitionMs = (o.longAny("transition_ms", "transitionMs", "duration_ms") ?: 350L).coerceIn(150L, 1200L),
                volume = (o.floatAny("volume", "gain") ?: 1.0f).coerceIn(0f, 2.0f),
                muted = o.boolAny("muted", "is_muted", "mute") ?: false,
                hasChromaEnabled = o.boolAny("enabled", "chroma_enabled", "active") != null,
                chromaEnabled = o.boolAny("enabled", "chroma_enabled", "active") ?: true,
                hasChromaColor = o.strAny("color", "color_hex", "colorHex", "key_color") != null,
                chromaColorHex = ckColorHex,
                hasChromaStrength = o.floatAny("strength", "intensity", "similarity") != null,
                chromaStrength = normCk01(o.floatAny("strength", "intensity", "similarity") ?: 0.36f).coerceIn(0.02f, 1f),
                hasChromaFeather = o.floatAny("feather", "edge_feather", "smoothness") != null,
                chromaFeather = normCk01(o.floatAny("feather", "edge_feather", "smoothness") ?: 0.22f),
                hasChromaShadow = o.floatAny("shadow", "shadow_tolerance") != null,
                chromaShadow = normCk01(o.floatAny("shadow", "shadow_tolerance") ?: 0.35f),
                hasChromaSpill = o.floatAny("spill", "despill", "spill_suppression") != null,
                chromaSpill = normCk01(o.floatAny("spill", "despill", "spill_suppression") ?: 0.55f),
                hasCameraPanX = o.floatAny("pan_x", "panX", "x", "pos_x") != null,
                cameraPanX = (o.floatAny("pan_x", "panX", "x", "pos_x") ?: 0f).coerceIn(-1.5f, 1.5f),
                hasCameraPanY = o.floatAny("pan_y", "panY", "y", "pos_y") != null,
                cameraPanY = (o.floatAny("pan_y", "panY", "y", "pos_y") ?: 0f).coerceIn(-1.5f, 1.5f),
                hasCameraZoom = o.floatAny("zoom", "scale") != null,
                cameraZoom = (o.floatAny("zoom", "scale") ?: 1.0f).coerceIn(0.1f, 5.0f),
                hasCameraRotation = o.floatAny("rotation_deg", "rotation", "rotate", "angle") != null,
                cameraRotationDeg = (o.floatAny("rotation_deg", "rotation", "rotate", "angle") ?: 0f).coerceIn(-180f, 180f),
                hasCameraFlipX = o.boolAny("flip_x", "flipX", "flip_horizontal", "flipHorizontal", "mirror_x", "flipped", "enabled", "value") != null,
                cameraFlipX = o.boolAny("flip_x", "flipX", "flip_horizontal", "flipHorizontal", "mirror_x", "flipped", "enabled", "value") ?: false,
                hasCameraFlipY = o.boolAny("flip_y", "flipY", "flip_vertical", "flipVertical", "mirror_y", "flipped", "enabled", "value") != null,
                cameraFlipY = o.boolAny("flip_y", "flipY", "flip_vertical", "flipVertical", "mirror_y", "flipped", "enabled", "value") ?: false,
                customTransitionJson = customTrJson,
                reframeAspectRatio = o.strAny("aspect_ratio", "aspectRatio", "ratio", "target_ratio")?.trim().orEmpty(),
                reframeSmooth = (o.floatAny("smooth", "smoothness", "smooth_strength") ?: 0.65f).coerceIn(0f, 1f),
                trackTargetType = normalizeToken(o.strAny("target_type", "targetType", "layer_type", "attach_to") ?: ""),
                trackTargetId = o.strAny("target_id", "targetId", "layer_id", "id")?.take(64).orEmpty(),
                trackSeedX = (o.floatAny("seed_x", "seedX", "track_x", "x") ?: 0.5f).coerceIn(0.02f, 0.98f),
                trackSeedY = (o.floatAny("seed_y", "seedY", "track_y", "y") ?: 0.5f).coerceIn(0.02f, 0.98f),
                storageUri = o.strAny("storage_uri", "storageUri", "uri", "file", "asset")?.trim().orEmpty().take(160),
                pipX = (o.floatAny("x", "pos_x", "posX") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                pipY = (o.floatAny("y", "pos_y", "posY") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                pipWidth = (o.floatAny("width", "width_frac", "widthFrac", "size") ?: 0.44f).coerceIn(0.08f, 2.0f),
                pipOpacity = (o.floatAny("opacity", "alpha") ?: 1.0f).coerceIn(0f, 1f),
                pipBlendMode = GpuBlendModeEngine.normalize(o.strAny("blend_mode", "blendMode", "blend"), fallback = "normal"),
                cropPreset = normalizeCropPreset(o.strAny("preset", "aspect_preset", "crop_preset", "aspect_ratio", "ratio") ?: ""),
                hasCropBounds = (o.floatAny("left", "x1", "crop_left") != null || o.floatAny("top", "y1", "crop_top") != null ||
                    o.floatAny("right", "x2", "crop_right") != null || o.floatAny("bottom", "y2", "crop_bottom") != null),
                cropLeft = (o.floatAny("left", "x1", "crop_left") ?: 0f).coerceIn(0f, 0.92f),
                cropTop = (o.floatAny("top", "y1", "crop_top") ?: 0f).coerceIn(0f, 0.92f),
                cropRight = (o.floatAny("right", "x2", "crop_right") ?: 1f).coerceIn(0.08f, 1f),
                cropBottom = (o.floatAny("bottom", "y2", "crop_bottom") ?: 1f).coerceIn(0.08f, 1f),
                cropRotate90Steps = (o.intAny("rotate_steps", "rotate90_steps") ?: if (o.boolAny("rotate_90", "rotate90") == true) 1 else 0).coerceIn(0, 3),
                toggleFlipHorizontal = o.boolAny("toggle_flip", "toggle_flip_horizontal", "toggleFlip") == true,
                pipIndex = (o.intAny("pip_index", "pipIndex") ?: -1).coerceIn(-1, 32),
                pipId = o.strAny("pip_id", "pipId")?.take(64).orEmpty(),
                bgMode = normalizeToken(o.strAny("mode", "bg_mode", "bgMode") ?: ""),
                hasBgColor = parseColorHex(o.strAny("color", "bg_color", "start_color", "hex")) != null,
                bgColorHex = parseColorHex(o.strAny("color", "bg_color", "start_color", "hex")) ?: 0xFF000000L,
                hasBgGradientEnd = parseColorHex(o.strAny("gradient_end", "bg_gradient_end", "end_color")) != null,
                bgGradientEndHex = parseColorHex(o.strAny("gradient_end", "bg_gradient_end", "end_color")) ?: 0xFF000000L,
                hasKeepPitch = o.boolAny("keep_pitch", "keepPitch", "preserve_pitch") != null,
                keepPitch = o.boolAny("keep_pitch", "keepPitch", "preserve_pitch") ?: true,
                hasSmoothSlowMo = o.boolAny("smooth_slow_mo", "smoothSlowMo", "optical_flow") != null,
                smoothSlowMo = o.boolAny("smooth_slow_mo", "smoothSlowMo", "optical_flow") ?: false,
                stabilizeLevel = when (normalizeToken(o.strAny("level", "stabilize_level", "strength", "mode") ?: "")) {
                    "off", "none", "original", "disable", "disabled" -> "off"
                    "low", "mild", "light", "minimal" -> "low"
                    "standard", "medium", "normal", "balanced" -> "standard"
                    "most_stable", "high", "max", "ultra", "cinematic", "strong" -> "most_stable"
                    else -> if (resolvedOp == "set_clip_stabilize") "standard" else ""
                },
                style = normalizeToken(o.strAny("style", "mode", "cutout_mode", "cutoutMode") ?: "")
            )
        }

        // 0C. Audio Track Operations (Split, Trim, Delete Range, Shift, Volume, Speed, Sync Video to Audio)
        val audioOps = mutableListOf<EffectsAudioOp>()
        root.arrAny("audio_ops", "audioOps", "voiceover_ops")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawOp = normalizeToken(o.strAny("op", "action", "type", "command") ?: "")
            val resolvedOp = resolveAudioOp(rawOp)
            if (resolvedOp == null) {
                if (rawOp.isNotEmpty()) warnings += "Skipped unsupported audio_op: $rawOp"
                return@forEach
            }
            if (resolvedOp != rawOp) warnings += "Auto-mapped audio_op '$rawOp' -> '$resolvedOp'."
            val rawVol = o.floatAny("volume", "gain") ?: 1.0f
            val normVol = if (rawVol > 4.0f) (rawVol / 100f).coerceIn(0f, 4.0f) else rawVol.coerceIn(0f, 4.0f)
            val sRatio = o.floatAny("start_ratio", "startRatio", "trim_start")?.coerceIn(0f, 0.98f) ?: -1f
            val eRatio = o.floatAny("end_ratio", "endRatio", "trim_end")?.coerceIn(0.02f, 1f) ?: -1f
            audioOps += EffectsAudioOp(
                op = resolvedOp,
                trackId = o.strAny("track_id", "trackId", "clip_id", "id")?.take(64) ?: "",
                clipIndex = (o.intAny("clip_index", "clipIndex", "track_index", "index")
                    ?: if (resolvedOp == "clamp_audio_to_video") -1 else 0).coerceIn(-1, 64),
                atMs = (o.timeMsAny("at_ms", "atMs", "timestamp_ms", "time_ms", secKeys = arrayOf("at_sec", "time_sec")) ?: 0L).coerceIn(0L, 3_600_000L),
                startMs = (o.timeMsAny("start_ms", "startMs", "in_ms", "from_ms", secKeys = arrayOf("start_sec", "from_sec")) ?: 0L).coerceIn(0L, 3_600_000L),
                endMs = (o.timeMsAny("end_ms", "endMs", "out_ms", "to_ms", secKeys = arrayOf("end_sec", "to_sec")) ?: 0L).coerceIn(0L, 3_600_000L),
                deltaMs = (o.timeMsAny("delta_ms", "deltaMs", "shift_ms", secKeys = arrayOf("delta_sec", "shift_sec")) ?: 0L).coerceIn(-600_000L, 600_000L),
                startRatio = sRatio,
                endRatio = eRatio,
                volume = normVol,
                muted = o.boolAny("muted", "is_muted", "mute") ?: false,
                speed = (o.floatAny("speed", "rate") ?: 1.0f).coerceIn(0.25f, 4.0f),
                ripple = o.boolAny("ripple", "close_gap") ?: true,
                storageUri = (o.strAny("storage_uri", "storageUri", "audio_uri", "uri", "file") ?: "").trim().take(180),
                laneIndex = (o.intAny("lane_index", "laneIndex", "lane") ?: -1).coerceIn(-1, 8),
                fadeInSec = ((o.timeMsAny("fade_in_ms", "fadeInMs", secKeys = arrayOf("fade_in_sec")) ?: 0L).coerceIn(0L, 15_000L)) / 1000f,
                fadeOutSec = ((o.timeMsAny("fade_out_ms", "fadeOutMs", secKeys = arrayOf("fade_out_sec")) ?: 0L).coerceIn(0L, 15_000L)) / 1000f
            )
        }

        // 1. Cuts / Split / Speed Ramps / Freeze
        val cuts = mutableListOf<EffectsCutAction>()
        root.arrAny("cuts", "splits", "cut_points")?.forEach { el ->
            when (el) {
                is JsonPrimitive -> {
                    val ms = el.longOrNull?.coerceIn(100L, 3_600_000L)
                    if (ms != null) cuts += EffectsCutAction(timestampMs = ms)
                }
                is JsonObject -> {
                    val ms = el.longAny("timestamp_ms", "time_ms", "at_ms", "timestampMs", "timeMs")
                        ?.coerceIn(100L, 3_600_000L)
                    val delAfter = el.longAny("delete_after_ms", "deleteAfterMs")?.coerceIn(0L, 600_000L) ?: 0L
                    if (ms != null) cuts += EffectsCutAction(timestampMs = ms, deleteAfterMs = delAfter)
                }
                else -> {}
            }
        }

        val speedRamps = mutableListOf<EffectsSpeedRampPoint>()
        root.arrAny("speed_ramps", "velocity", "speedRamps")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val tMs = o.longAny("time_ms", "timestamp_ms", "at_ms", "timeMs") ?: return@forEach
            val rawSpd = o.floatAny("speed", "rate") ?: 1.0f
            val clampedSpd = rawSpd.coerceIn(0.20f, 4.0f)
            if (rawSpd != clampedSpd) warnings += "Clamped speed to safe range (0.20x-4.0x)."
            val ease = normalizeToken(o.strAny("easing", "curve") ?: "ease_in_out")
                .let { if (it in VALID_EASINGS) it else "ease_in_out" }
            speedRamps += EffectsSpeedRampPoint(
                timeMs = tMs.coerceIn(0L, 3_600_000L),
                speed = clampedSpd,
                easing = ease,
                cubicBezier = parseCubicBezier(o)
            )
        }

        val freezeFrames = mutableListOf<EffectsFreezeFrame>()
        root.arrAny("freeze_frames", "freezeFrames")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val tMs = o.longAny("timestamp_ms", "time_ms", "at_ms", "timestampMs") ?: return@forEach
            val holdMs = (o.longAny("hold_ms", "duration_ms", "holdMs") ?: 600L).coerceIn(150L, 4000L)
            freezeFrames += EffectsFreezeFrame(timestampMs = tMs.coerceIn(0L, 3_600_000L), holdMs = holdMs)
        }

        val reverseFlag = root.boolAny("reverse") ?: false

        // 2. Camera Keyframes & Combo Animations
        val keyframes = mutableListOf<EffectsCameraKeyframe>()
        root.arrAny("camera_keyframes", "keyframes", "cameraKeyframes")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val tMs = o.longAny("time_ms", "timestamp_ms", "at_ms", "timeMs") ?: return@forEach
            val scale = (o.floatAny("scale", "zoom") ?: 1.0f).coerceIn(0.1f, 5.0f)
            val panX = (o.floatAny("pan_x", "x", "panX") ?: 0f).coerceIn(-1.6f, 1.6f)
            val panY = (o.floatAny("pan_y", "y", "panY") ?: 0f).coerceIn(-1.6f, 1.6f)
            val rot = (o.floatAny("rotation", "rotation_deg", "rotationDeg") ?: 0f).coerceIn(-180f, 180f)
            val tilt = (o.floatAny("rotate_x", "rotateX", "tilt", "tilt_deg", "tiltDeg", "pitch") ?: 0f).coerceIn(-75f, 75f)
            val rotY = (o.floatAny("rotate_y", "rotateY", "yaw", "rotate_y_deg", "rotateYDeg") ?: 0f).coerceIn(-75f, 75f)
            val fov = (o.floatAny("perspective_fov", "perspectiveFov", "fov") ?: defaultPerspectiveFov).coerceIn(20f, 110f)
            val ease = normalizeToken(o.strAny("easing", "curve") ?: "ease_in_out")
                .let { if (it in VALID_EASINGS) it else "ease_in_out" }
            val kfId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "kf_${keyframes.size}"
            keyframes += EffectsCameraKeyframe(
                id = kfId,
                timeMs = tMs.coerceIn(0L, 3_600_000L),
                scale = scale,
                panX = panX,
                panY = panY,
                rotationDeg = rot,
                tiltDeg = tilt,
                rotateYDeg = rotY,
                perspectiveFov = fov,
                easing = ease,
                cubicBezier = parseCubicBezier(o)
            )
        }

        val comboAnims = mutableListOf<EffectsComboAnim>()
        root.arrAny("combo_animations", "animations", "comboAnimations")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val origType = normalizeToken(o.strAny("type", "name") ?: return@forEach)
            val rawType = resolveComboAnim(origType)
            if (rawType == null) {
                warnings += "Skipped unsupported animation: $origType"
                return@forEach
            }
            if (rawType != origType) warnings += "Auto-mapped animation '$origType' -> '$rawType'."
            val rawPhase = normalizeToken(o.strAny("phase", "mode") ?: "combo")
            val phase = if (rawPhase in setOf("in", "out", "combo", "custom")) rawPhase else "combo"
            val rawStartOpt = o.timeMsAny("start_ms", "time_ms", "startMs", secKeys = arrayOf("start_sec", "time_sec"))
            val startMs = (rawStartOpt ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.timeMsAny("end_ms", "endMs", secKeys = arrayOf("end_sec"))
            val rawDurOpt = o.timeMsAny("duration_ms", "durationMs", "dur_ms", secKeys = arrayOf("duration_sec"))
            val durMs = (rawDurOpt ?: if (endOpt != null) (endOpt - startMs) else 500L)
                .coerceIn(120L, 5000L)
            val rawInt = o.floatAny("intensity", "strength") ?: 65f
            val normInt = if (rawInt <= 1.5f) (rawInt * 100f).coerceIn(5f, 100f) else rawInt.coerceIn(5f, 100f)
            val cbId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "combo_${comboAnims.size}"
            val cbLane = (o.intAny("lane_index", "laneIndex", "lane") ?: 0).coerceIn(0, 12)
            val cbLabel = o.strAny("display_name", "displayName", "label")?.take(48).orEmpty()
            val subSteps = o.arrAny("compound_steps", "compoundSteps", "steps")?.mapNotNull { sel ->
                val so = sel as? JsonObject ?: return@mapNotNull null
                val stType = resolveComboAnim(normalizeToken(so.strAny("type", "name") ?: return@mapNotNull null)) ?: return@mapNotNull null
                val sRawInt = so.floatAny("intensity", "strength") ?: 65f
                val sInt = if (sRawInt <= 1.5f) (sRawInt * 100f).coerceIn(5f, 100f) else sRawInt.coerceIn(5f, 100f)
                com.neurasamu.build.neura_dub.model.CompoundAnimSubStep(
                    type = stType,
                    intensity = sInt,
                    offsetMs = (so.longAny("offset_ms", "offsetMs") ?: 0L).coerceIn(0L, 5000L),
                    durationMs = (so.longAny("duration_ms", "durationMs") ?: 0L).coerceIn(0L, 5000L)
                )
            }.orEmpty()
            comboAnims += EffectsComboAnim(
                id = cbId,
                type = rawType,
                phase = phase,
                startMs = startMs,
                durationMs = durMs,
                hasExplicitStartMs = rawStartOpt != null,
                hasExplicitDurationMs = rawDurOpt != null || endOpt != null,
                intensity = normInt,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                laneIndex = cbLane,
                displayName = cbLabel,
                compoundSteps = subSteps,
                keyframeChannels = parseKeyframeChannels(
                    arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                    allowedProps = setOf(AnimatableProperty.FX_INTENSITY),
                    clipStartMs = startMs,
                    clipDurationMs = durMs
                )
            )
        }

        // 3. Visual Effects & GPU Shaders (with Smart Fuzzy Alias & Auto-Routing Rescue)
        val visualFx = mutableListOf<EffectsVisualItem>()
        val autoRoutedOverlays = mutableListOf<EffectsOverlayLayer>()
        val autoRoutedAdjustments = mutableListOf<EffectsAdjustmentLayer>()
        root.arrAny("visual_effects", "effects", "shaders", "visualEffects")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val origType = normalizeToken(o.strAny("type", "name", "effect") ?: return@forEach)
            val startMs = (o.timeMsAny("start_ms", "time_ms", "startMs", secKeys = arrayOf("start_sec", "time_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
            val endOptFx = o.timeMsAny("end_ms", "endMs", secKeys = arrayOf("end_sec"))
            val rawDurFx = o.timeMsAny("duration_ms", "durationMs", "dur_ms", secKeys = arrayOf("duration_sec"))
                ?: if (endOptFx != null) (endOptFx - startMs) else 1200L
            val durMs = rawDurFx.coerceIn(16L, 3_600_000L)
            if (durMs != rawDurFx) warnings += "Clamped visual_effects '$origType' duration_ms: ${rawDurFx}ms -> ${durMs}ms."
            val rawIntensityPre = o.floatAny("intensity", "strength", "amount") ?: 50f
            val normAmpPre = if (rawIntensityPre > 1.5f) (rawIntensityPre / 100f).coerceIn(0.05f, 1f) else rawIntensityPre.coerceIn(0.05f, 1f)
            val fxIdPre = o.strAny("id")?.take(48)?.ifBlank { null } ?: "fx_${visualFx.size}"

            var rawType = origType
            if (rawType == "particles") {
                val sub = normalizeToken(o.strAny("particle_type", "style") ?: "embers")
                rawType = if (sub in setOf("embers", "dust", "rain", "snow")) sub else "embers"
            }
            val resolvedVis = resolveVisualEffect(rawType)
            if (resolvedVis == null) {
                // Smart Auto-Routing: rescue overlay or color-grade effects placed inside visual_effects
                val routedOverlay = resolveOverlayType(rawType)
                if (routedOverlay != null) {
                    autoRoutedOverlays += EffectsOverlayLayer(
                        id = "ov_auto_$fxIdPre",
                        type = routedOverlay,
                        blendMode = GpuBlendModeEngine.normalize(o.strAny("blend_mode", "blendMode", "blend"), fallback = "screen"),
                        startMs = startMs,
                        durationMs = durMs,
                        opacity = normAmpPre,
                        colorHex = parseColorHex(o.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
                    )
                    warnings += "Auto-routed '$origType' -> overlay_layers.$routedOverlay."
                    return@forEach
                }
                if (rawType in setOf("grain", "film_grain", "noise", "vignette", "fade", "bw", "black_and_white", "grayscale", "monochrome")) {
                    autoRoutedAdjustments += EffectsAdjustmentLayer(
                        id = "adj_auto_$fxIdPre",
                        startMs = startMs,
                        durationMs = durMs,
                        opacity = 1.0f,
                        selectiveColorMode = if (rawType in setOf("bw", "black_and_white", "grayscale", "monochrome")) "bw" else "none",
                        grain = if (rawType in setOf("grain", "film_grain", "noise")) normAmpPre else 0f,
                        vignette = if (rawType == "vignette") normAmpPre else 0f,
                        fade = if (rawType == "fade") normAmpPre else 0f
                    )
                    warnings += "Auto-routed '$origType' -> adjustment_layers."
                    return@forEach
                }
                warnings += "Skipped unknown effect: $origType"
                return@forEach
            }
            if (resolvedVis != origType && origType !in setOf("chromatic_aberration", "scanlines", "glow", "cartoon", "solarize", "particles")) {
                warnings += "Auto-mapped effect '$origType' -> '$resolvedVis'."
            }
            rawType = resolvedVis
            val rawIntensity = o.floatAny("intensity", "strength", "amount") ?: 50f
            val clampedIntensity = rawIntensity.coerceIn(0f, 100f)
            if (rawIntensity > 100f) {
                warnings += "Clamped $rawType intensity to 100."
            }
            val spd = (o.floatAny("speed", "frequency") ?: 1.0f).coerceIn(0.2f, 4.0f)
            val col = parseColorHex(o.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
            val syncBeats = (o.strAny("sync_to", "syncTo") == "audio_beats") || (o.boolAny("sync_to_beats", "syncToBeats") == true)
            val fxId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "fx_${visualFx.size}"
            val angleDeg = (o.floatAny("angle_deg", "angle", "blur_angle", "angleDeg") ?: 0f).coerceIn(-180f, 180f)
            val xAmp = (o.floatAny("x_amp", "xAmp", "amp_x") ?: 1.0f).coerceIn(0f, 3.0f)
            val yAmp = (o.floatAny("y_amp", "yAmp", "amp_y") ?: 1.0f).coerceIn(0f, 3.0f)
            val sliceSize = (o.floatAny("slice_size", "sliceSize", "thickness") ?: 1.0f).coerceIn(0.25f, 4.0f)
            val rgbOffset = (o.floatAny("rgb_offset", "rgbOffset", "chroma_offset") ?: 1.0f).coerceIn(0.2f, 3.0f)
            val rawScope = normalizeToken(o.strAny("scope") ?: "")
            val fxScope = when {
                rawType.startsWith("subject_") || rawScope == "subject" -> "subject"
                else -> "scene"
            }
            val secCol = parseColorHex(o.strAny("secondary_color", "secondaryColor", "color2", "core_color")) ?: 0L
            val thickness = (o.floatAny("thickness", "line_width", "flame_size", "aura_size") ?: 1.0f).coerceIn(0.25f, 3.0f)
            val turbulence = (o.floatAny("turbulence", "distortion", "chaos", "flicker") ?: 1.0f).coerceIn(0.0f, 3.0f)
            val cloneCount = (o.intAny("clone_count", "cloneCount", "clones", "echo_count") ?: 2).coerceIn(1, 6)
            val spread = (o.floatAny("spread", "distance", "clone_spread", "radius") ?: 1.0f).coerceIn(0.2f, 3.0f)
            val glowRadius = (o.floatAny("glow_radius", "glowRadius", "glow", "halo") ?: 1.0f).coerceIn(0.0f, 3.0f)
            val rawPlace = normalizeToken(o.strAny("placement", "layer_mode") ?: "outer")
            val placement = if (rawPlace in setOf("outer", "inner", "both")) rawPlace else "outer"
            val fxLane = (o.intAny("lane_index", "laneIndex", "lane") ?: 0).coerceIn(0, 12)
            val fxLabel = o.strAny("display_name", "displayName", "label")?.take(48).orEmpty()
            visualFx += EffectsVisualItem(
                id = fxId,
                type = rawType,
                startMs = startMs,
                durationMs = durMs,
                intensity = clampedIntensity,
                speed = spd,
                colorHex = col,
                syncToBeats = syncBeats,
                angleDeg = angleDeg,
                xAmp = xAmp,
                yAmp = yAmp,
                sliceSize = sliceSize,
                rgbOffset = rgbOffset,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                laneIndex = fxLane,
                displayName = fxLabel,
                scope = fxScope,
                secondaryColorHex = secCol,
                thickness = thickness,
                turbulence = turbulence,
                cloneCount = cloneCount,
                spread = spread,
                glowRadius = glowRadius,
                placement = placement,
                keyframeChannels = parseKeyframeChannels(
                    arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                    allowedProps = setOf(AnimatableProperty.FX_INTENSITY),
                    clipStartMs = startMs,
                    clipDurationMs = durMs
                )
            )
        }

        // 4. Transitions
        val transitions = mutableListOf<EffectsTransitionItem>()
        root.arrAny("transitions")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val origType = normalizeToken(o.strAny("type", "name") ?: "custom")
            val inlineCustomObj = o.objAny("custom", "custom_transition", "customTransition")
            val customSpec: CustomClipTransitionSpec? = when {
                inlineCustomObj != null -> CustomTransitionEngine.parseFromJsonObject(inlineCustomObj)
                origType in definedCustomTransitions -> definedCustomTransitions[origType]
                origType == "custom" || origType.startsWith("custom:") || CustomTransitionEngine.hasInlineCustomKeys(o) ->
                    if (CustomTransitionEngine.hasInlineCustomKeys(o)) CustomTransitionEngine.parseFromJsonObject(o) else null
                else -> null
            }
            val rawType = when {
                customSpec != null -> "custom:${customSpec.id}"
                origType.startsWith("custom:") -> origType
                else -> resolveTransition(origType)
            }
            if (rawType == null) {
                warnings += "Skipped unknown transition: $origType"
                return@forEach
            }
            if (customSpec == null && !origType.startsWith("custom:") && rawType != origType && origType != "light_leak_flash") {
                warnings += "Auto-mapped transition '$origType' -> '$rawType'."
            }
            val atMs = (o.longAny("at_ms", "timestamp_ms", "time_ms", "atMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: customSpec?.durationMs ?: 350L).coerceIn(100L, 2000L)
            val rawInt = o.floatAny("intensity", "strength") ?: (customSpec?.intensity ?: 0.85f)
            val normInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.1f, 1f) else rawInt.coerceIn(0.1f, 1f)
            val trId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "tr_${transitions.size}"
            transitions += EffectsTransitionItem(
                id = trId,
                type = rawType,
                atMs = atMs,
                durationMs = durMs,
                intensity = normInt,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                customJson = customSpec?.let { CustomTransitionEngine.encodeSpec(it) } ?: ""
            )
        }
        // Phase 2 Fix: Materialize standalone custom_transitions entries that carry at_ms/clip_index
        if (directCustomTransitions.isNotEmpty()) {
            val existingIds = transitions.map { it.id }.toSet()
            val existingTypes = transitions.map { it.type }.toSet()
            val usedInTimelineOps = timelineOps.map { it.transitionType }.toSet()
            for (dct in directCustomTransitions) {
                if (dct.id !in existingIds && dct.type !in existingTypes && dct.type !in usedInTimelineOps) {
                    transitions += dct
                }
            }
        }

        // 5. Color Grade & Filters (100% Atomic UI Parity: Preset + Strength + Adjust + 8-Channel HSL + 5-Point Curves + 3D LUT + Reset)
        val colorGrade = parseColorGrade(root)

        // 6A. Auto Beat-Sync
        val beatObj = root.objAny("beat_sync", "beatSync", "auto_beat_sync")
        val rootSyncBeats = normalizeToken(root.strAny("sync_to", "syncTo") ?: "") == "audio_beats"
        val beatSync = if (beatObj != null || rootSyncBeats) {
            val bo = beatObj ?: JsonObject(emptyMap())
            val enabled = bo.boolAny("enabled")
                ?: (normalizeToken(bo.strAny("sync_to", "syncTo") ?: "") == "audio_beats")
                || rootSyncBeats
                || bo.isNotEmpty()
            val rawThr = bo.floatAny("threshold", "beat_threshold") ?: 0.62f
            val thr = if (rawThr > 1.5f) (rawThr / 100f).coerceIn(0.25f, 0.95f) else rawThr.coerceIn(0.25f, 0.95f)
            val minGap = (bo.longAny("min_gap_ms", "minGapMs") ?: 320L).coerceIn(150L, 2000L)
            EffectsBeatSyncSpec(
                enabled = enabled,
                threshold = thr,
                minGapMs = minGap,
                autoCut = bo.boolAny("auto_cut", "autoCut", "cuts") ?: false,
                zoomPunch = normUnsigned(bo.floatAny("zoom_punch", "zoomPunch", "zoom")),
                shakeIntensity = (bo.floatAny("shake", "shake_intensity", "shakeIntensity") ?: 0f).coerceIn(0f, 100f),
                flashIntensity = (bo.floatAny("flash", "flash_intensity", "flashIntensity") ?: 0f).coerceIn(0f, 100f),
                rgbSplitIntensity = (bo.floatAny("rgb_split", "rgbSplit", "chromatic") ?: 0f).coerceIn(0f, 100f),
                invertFlashIntensity = (bo.floatAny("invert_flash", "invertFlash") ?: 0f).coerceIn(0f, 100f),
                ghostEchoIntensity = (bo.floatAny("ghost_echo", "ghostEcho") ?: 0f).coerceIn(0f, 100f)
            )
        } else {
            EffectsBeatSyncSpec(enabled = false)
        }

        // 6B. Subject / Background Smart FX
        val subjObj = root.objAny("subject_fx", "subject", "background_fx", "subjectFx")
        val subjectFx = if (subjObj != null) {
            EffectsSubjectFxSpec(
                enabled = subjObj.boolAny("enabled") ?: true,
                bgBlur = normUnsigned(subjObj.floatAny("bg_blur", "background_blur", "bgBlur")),
                darkSpotlight = normUnsigned(subjObj.floatAny("dark_spotlight", "spotlight", "bg_darken", "darkSpotlight")),
                neonOutline = normUnsigned(subjObj.floatAny("neon_outline", "outline", "neonOutline")),
                neonColorHex = parseColorHex(subjObj.strAny("neon_color", "outline_color", "neonColor")) ?: 0xFF00E5FF,
                subjectGlow = normUnsigned(subjObj.floatAny("subject_glow", "glow", "subjectGlow"))
            )
        } else {
            EffectsSubjectFxSpec(enabled = false)
        }

        // 6C. Multi-Photo / Frame Collage PIP Cards
        val collageLayers = mutableListOf<EffectsCollageCardItem>()
        root.arrAny("collage_layers", "collage", "pip_cards", "collageLayers")?.forEachIndexed { idx, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 2400L).coerceIn(250L, 60_000L)
            val frameMs = (o.longAny("frame_ms", "source_ms", "frameMs") ?: startMs).coerceIn(0L, 3_600_000L)
            val animIn = normalizeToken(o.strAny("anim_in", "animIn") ?: "blur_in")
            val animOut = normalizeToken(o.strAny("anim_out", "animOut") ?: "fade")
            collageLayers += EffectsCollageCardItem(
                id = "card_$idx",
                startMs = startMs,
                durationMs = durMs,
                frameMs = frameMs,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: 0).coerceIn(0, 16),
                syncToBeatIndex = (o.intAny("beat_index", "sync_to_beat", "syncToBeatIndex") ?: -1).coerceIn(-1, 64),
                x = (o.floatAny("x", "pos_x") ?: 0.5f).coerceIn(0.12f, 0.88f),
                y = (o.floatAny("y", "pos_y") ?: 0.5f).coerceIn(0.12f, 0.88f),
                widthFrac = (o.floatAny("width", "width_frac", "w") ?: 0.52f).coerceIn(0.18f, 0.92f),
                heightFrac = (o.floatAny("height", "height_frac", "h") ?: 0.34f).coerceIn(0.14f, 0.85f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg") ?: 0f).coerceIn(-35f, 35f),
                cornerRadiusDp = (o.floatAny("corner_radius", "radius") ?: 10f).coerceIn(0f, 32f),
                animIn = animIn,
                animOut = animOut,
                borderColorHex = parseColorHex(o.strAny("border_color")) ?: 0x44FFFFFF,
                shadowEnabled = o.boolAny("shadow") ?: true
            )
        }

        // 6D. AI Subject Cutout + Silhouette -> Keyframed Motion Reveal Layers
        val cutoutReveals = mutableListOf<EffectsCutoutRevealItem>()
        root.arrAny("cutout_reveals", "cutouts", "subject_cutouts", "cutoutReveals")?.forEachIndexed { idx, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 2200L).coerceIn(150L, 60_000L)
            val frameMs = (o.longAny("frame_ms", "source_ms", "frameMs") ?: startMs).coerceIn(0L, 3_600_000L)
            val silMs = (o.longAny("silhouette_ms", "silhouette_duration_ms", "silhouetteDurationMs") ?: 800L)
                .coerceIn(0L, durMs)
            val cIdx = (o.intAny("clip_index", "clipIndex") ?: 0).coerceIn(0, 64)
            val cutId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "cutout_${cIdx}_${startMs}_$idx"
            val fromX = (o.floatAny("from_x", "start_x", "offset_x", "x") ?: 0f).coerceIn(-1.2f, 1.2f)
            val fromY = (o.floatAny("from_y", "start_y", "offset_y", "y") ?: 0.04f).coerceIn(-1.2f, 1.2f)
            val rawToX = o.floatAny("to_x", "end_x", "end_offset_x")
            val rawToY = o.floatAny("to_y", "end_y", "end_offset_y")
            val hasEnd = rawToX != null || rawToY != null
            val toX = (rawToX ?: fromX).coerceIn(-1.2f, 1.2f)
            val toY = (rawToY ?: fromY).coerceIn(-1.2f, 1.2f)
            val rotStart = (o.floatAny("start_rotation", "rotation_from", "start_rotation_deg", "rotation", "rotation_deg") ?: 0f).coerceIn(-360f, 360f)
            val rotEnd = (o.floatAny("end_rotation", "rotation_to", "end_rotation_deg") ?: rotStart).coerceIn(-360f, 360f)
            val opStartRaw = o.floatAny("start_opacity", "opacity_from", "opacity") ?: 1f
            val opEndRaw = o.floatAny("end_opacity", "opacity_to") ?: opStartRaw
            val opStart = if (opStartRaw > 1.5f) (opStartRaw / 100f).coerceIn(0f, 1f) else opStartRaw.coerceIn(0f, 1f)
            val opEnd = if (opEndRaw > 1.5f) (opEndRaw / 100f).coerceIn(0f, 1f) else opEndRaw.coerceIn(0f, 1f)
            val cutEase = normalizeToken(o.strAny("easing", "curve") ?: "ease_in_out")
                .let { if (it in VALID_EASINGS) it else "ease_in_out" }
            val cutBezier = o.arrAny("cubic_bezier", "cubicBezier", "bezier")
                ?.mapNotNull { (it as? JsonPrimitive)?.content?.toFloatOrNull() }
                ?.take(4)
                ?.takeIf { it.size == 4 }
                ?: emptyList()
            val shAlpha = normUnsigned(o.floatAny("drop_shadow", "shadow_alpha", "drop_shadow_alpha"))
            val shOffY = (o.floatAny("drop_shadow_offset_y", "shadow_offset_y") ?: 0.025f).coerceIn(-0.15f, 0.15f)
            val mbStr = normUnsigned(o.floatAny("motion_blur", "motion_blur_strength"))
            cutoutReveals += EffectsCutoutRevealItem(
                id = cutId,
                startMs = startMs,
                durationMs = durMs,
                frameMs = frameMs,
                clipIndex = cIdx,
                silhouetteDurationMs = silMs,
                silhouetteColorHex = parseColorHex(o.strAny("silhouette_color")) ?: 0xFF08080A,
                revealStyle = run {
                    val isStaticFlag = (o.boolAny("static", "is_static", "static_cutout", "clean") == true) ||
                        (o.boolAny("animated", "animate") == false)
                    val rawStyle = normalizeToken(o.strAny("reveal_style", "reveal", "cutout_mode", "mode") ?: "")
                    when {
                        rawStyle in setOf("clean_background", "background", "bg_only", "static_background") -> "clean_background"
                        rawStyle in setOf("clean_person", "static", "clean", "transparent", "person", "subject", "none", "static_person") -> "clean_person"
                        isStaticFlag -> "clean_person"
                        rawStyle.isNotEmpty() -> rawStyle
                        else -> "stretch_blur"
                    }
                },
                startScale = (o.floatAny("start_scale", "scale_from", "scale") ?: 0.92f).coerceIn(0.2f, 3.0f),
                endScale = (o.floatAny("end_scale", "scale_to") ?: (o.floatAny("start_scale", "scale_from", "scale") ?: 1.28f)).coerceIn(0.2f, 3.5f),
                offsetX = fromX,
                offsetY = fromY,
                hasEndOffset = hasEnd,
                endOffsetX = toX,
                endOffsetY = toY,
                startRotationDeg = rotStart,
                endRotationDeg = rotEnd,
                startOpacity = opStart,
                endOpacity = opEnd,
                easing = cutEase,
                cubicBezier = cutBezier,
                dropShadowAlpha = shAlpha,
                dropShadowOffsetY = shOffY,
                motionBlurStrength = mbStr,
                bgBlur = normUnsigned(o.floatAny("bg_blur", "background_blur")),
                glowColorHex = parseColorHex(o.strAny("glow_color")) ?: 0x00FFFFFF
            )
        }

        // 6E. Procedural Motion Graphics (Dashed Ring, Light Ribbon, Shockwave, Viewfinder, Glow Rays)
        val motionGraphics = mutableListOf<EffectsMotionGraphicItem>()
        root.arrAny("motion_graphics", "graphics", "motionGraphics")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val origType = normalizeToken(o.strAny("type", "name") ?: return@forEach)
            val rawType = resolveMotionGraphic(origType)
            if (rawType == null) {
                warnings += "Skipped unknown motion graphic: $origType"
                return@forEach
            }
            if (rawType != origType) warnings += "Auto-mapped motion_graphic '$origType' -> '$rawType'."
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 700L).coerceIn(150L, 20_000L)
            val rawInt = o.floatAny("intensity", "opacity") ?: 85f
            val normInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.1f, 1f) else rawInt.coerceIn(0.1f, 1f)
            val syncBeats = (o.strAny("sync_to", "syncTo") == "audio_beats") || (o.boolAny("sync_to_beats") == true)
            motionGraphics += EffectsMotionGraphicItem(
                type = rawType,
                startMs = startMs,
                durationMs = durMs,
                syncToBeats = syncBeats,
                x = (o.floatAny("x") ?: 0.5f).coerceIn(0.05f, 0.95f),
                y = (o.floatAny("y") ?: 0.5f).coerceIn(0.05f, 0.95f),
                sizeFrac = (o.floatAny("size", "size_frac") ?: 0.42f).coerceIn(0.12f, 1.2f),
                intensity = normInt,
                colorHex = parseColorHex(o.strAny("color", "color_hex")) ?: 0xFFFFFFFF
            )
        }

        // 7A. Kinetic Texts
        val kineticTexts = mutableListOf<EffectsKineticTextSpec>()
        root.arrAny("kinetic_texts", "texts", "lyrics", "captions", "kineticTexts")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val txt = o.strAny("text", "content", "label")?.trim()?.take(120) ?: return@forEach
            if (txt.isEmpty()) return@forEach
            val font = resolveFont(normalizeToken(o.strAny("font", "font_id", "fontId") ?: "bold"))
            val animIn = resolveTextAnim(normalizeToken(o.strAny("anim_in", "animation", "animIn") ?: "pop"), "pop")
            val animOut = resolveTextAnim(normalizeToken(o.strAny("anim_out", "animOut") ?: "fade"), "fade")
            val txtId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "txt_${kineticTexts.size}"
            val ktStart = (o.timeMsAny("start_ms", "time_ms", "startMs", secKeys = arrayOf("start_sec", "time_sec")) ?: 0L).coerceIn(0L, 3_600_000L)
            val ktEndOpt = o.timeMsAny("end_ms", "endMs", secKeys = arrayOf("end_sec"))
            val ktDur = (o.timeMsAny("duration_ms", "durationMs", secKeys = arrayOf("duration_sec")) ?: if (ktEndOpt != null) (ktEndOpt - ktStart) else 2000L)
                .coerceIn(300L, 600_000L)
            val rawAlignStr = normalizeToken(o.strAny("alignment", "align", "text_align") ?: "")
            val alignInt = when (rawAlignStr) {
                "left", "start" -> 0
                "right", "end" -> 2
                "center", "middle" -> 1
                else -> (o.intAny("alignment", "align") ?: 1).coerceIn(0, 2)
            }
            val rawMaxW = o.floatAny("max_width_ratio", "maxWidthRatio", "max_width", "wrap_width") ?: 0.88f
            val normMaxW = if (rawMaxW > 1.5f) (rawMaxW / 100f).coerceIn(0.30f, 0.95f) else rawMaxW.coerceIn(0.30f, 0.95f)
            kineticTexts += EffectsKineticTextSpec(
                id = txtId,
                text = txt,
                startMs = ktStart,
                durationMs = ktDur,
                syncToBeatIndex = (o.intAny("beat_index", "sync_to_beat", "syncToBeatIndex") ?: -1).coerceIn(-1, 128),
                posX = (o.floatAny("x", "pos_x", "posX") ?: 0.5f).coerceIn(-1.5f, 2.5f),
                posY = (o.floatAny("y", "pos_y", "posY") ?: 0.78f).coerceIn(-1.5f, 2.5f),
                fontId = font,
                fontSizeSp = (o.floatAny("size", "font_size", "fontSizeSp") ?: 26f).coerceIn(12f, 160f),
                textColorHex = parseColorHex(o.strAny("color", "text_color", "textColor")) ?: 0xFFFFFFFF,
                borderColorHex = parseColorHex(o.strAny("border_color", "stroke_color")) ?: 0xFF000000,
                borderWidthDp = (o.floatAny("border_width", "stroke_width") ?: 2.8f).coerceIn(0f, 8f),
                labelBgColorHex = parseColorHex(o.strAny("bg_color", "label_bg", "background")) ?: 0x00000000,
                shadowEnabled = o.boolAny("shadow", "glow") ?: true,
                alignment = alignInt,
                maxWidthRatio = normMaxW,
                animIn = animIn,
                animOut = animOut,
                zOrder = normalizeToken(o.strAny("z_order", "zOrder", "depth") ?: "front")
                    .let { if (it in setOf("behind_subject", "behind", "back", "under_cutout")) "behind_subject" else "front" },
                scale = (o.floatAny("scale", "zoom") ?: 1.0f).coerceIn(0.15f, 14.0f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "rotationDeg", "rotate_z") ?: 0f).coerceIn(-360f, 360f),
                opacity = (o.floatAny("opacity", "alpha") ?: 1.0f).let { if (it > 1.5f) it / 100f else it }.coerceIn(0f, 1f),
                isBold = o.boolAny("is_bold", "isBold", "bold") ?: true,
                isItalic = o.boolAny("is_italic", "isItalic", "italic") ?: false,
                isUnderline = o.boolAny("is_underline", "isUnderline", "underline") ?: false,
                isAllCaps = o.boolAny("is_all_caps", "isAllCaps", "all_caps", "uppercase") ?: false,
                letterSpacing = (o.floatAny("letter_spacing", "letterSpacing", "tracking") ?: 0f).coerceIn(-2f, 12f),
                lineHeightMult = (o.floatAny("line_height_mult", "lineHeightMult", "line_height") ?: 1.15f).coerceIn(0.8f, 2.2f),
                shadowColorHex = parseColorHex(o.strAny("shadow_color", "shadowColor")) ?: 0xB3000000,
                shadowRadius = (o.floatAny("shadow_radius", "shadowRadius") ?: 4f).coerceIn(0f, 16f),
                shadowOffsetX = (o.floatAny("shadow_offset_x", "shadowOffsetX") ?: 0.35f).coerceIn(-2.5f, 2.5f),
                shadowOffsetY = (o.floatAny("shadow_offset_y", "shadowOffsetY") ?: 0.45f).coerceIn(-2.5f, 2.5f),
                labelCornerDp = (o.floatAny("label_corner_dp", "labelCornerDp", "bg_radius") ?: 8f).coerceIn(0f, 24f),
                gradientEnabled = o.boolAny("gradient_enabled", "gradientEnabled")
                    ?: (parseColorHex(o.strAny("gradient_start", "gradientStart")) != null && parseColorHex(o.strAny("gradient_end", "gradientEnd")) != null),
                gradientStartHex = parseColorHex(o.strAny("gradient_start", "gradientStart")) ?: 0xFFFFD54F,
                gradientMidHex = parseColorHex(o.strAny("gradient_mid", "gradientMid")) ?: 0x00000000,
                gradientEndHex = parseColorHex(o.strAny("gradient_end", "gradientEnd")) ?: 0xFFFF4081,
                gradientAngleDeg = (o.floatAny("gradient_angle_deg", "gradientAngleDeg", "gradient_angle") ?: 90f).coerceIn(0f, 360f),
                glowEnabled = o.boolAny("glow_enabled", "glowEnabled")
                    ?: (parseColorHex(o.strAny("glow_color", "glowColor")) != null),
                glowColorHex = parseColorHex(o.strAny("glow_color", "glowColor")) ?: 0xFF00E5FF,
                glowRadius = (o.floatAny("glow_radius", "glowRadius") ?: 10f).coerceIn(0f, 24f),
                skewX = (o.floatAny("skew_x", "skewX", "slant") ?: 0f).coerceIn(-0.45f, 0.45f),
                customStyleName = o.strAny("style_name", "styleName", "preset_name").orEmpty().take(40),
                animInDurationMs = (o.timeMsAny("anim_in_duration_ms", "animInDurationMs") ?: 400L).coerceIn(100L, 2500L),
                animOutDurationMs = (o.timeMsAny("anim_out_duration_ms", "animOutDurationMs") ?: 400L).coerceIn(100L, 2500L),
                customAnimInJson = ((o["custom_anim_in"] as? JsonObject)?.toString() ?: o.strAny("custom_anim_in", "customAnimIn")).orEmpty(),
                customAnimOutJson = ((o["custom_anim_out"] as? JsonObject)?.toString() ?: o.strAny("custom_anim_out", "customAnimOut")).orEmpty(),
                customAnimName = o.strAny("anim_name", "customAnimName").orEmpty().take(40),
                wrapEnabled = o.boolAny("wrap_enabled", "wrapEnabled", "wrap", "wrap_box") ?: false,
                rotateXDeg = (o.floatAny("rotate_x", "rotateX", "tilt_x", "pitch") ?: 0f).coerceIn(-360f, 360f),
                rotateYDeg = (o.floatAny("rotate_y", "rotateY", "yaw") ?: 0f).coerceIn(-360f, 360f),
                cameraPerspective = (o.floatAny("perspective", "camera_perspective", "depth_3d") ?: 12f).coerceIn(4f, 30f),
                keyframeChannels = parseKeyframeChannels(
                    arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                    allowedProps = setOf(
                        AnimatableProperty.POS_X,
                        AnimatableProperty.POS_Y,
                        AnimatableProperty.SCALE_X,
                        AnimatableProperty.ROTATION,
                        AnimatableProperty.ROTATE_X,
                        AnimatableProperty.ROTATE_Y,
                        AnimatableProperty.OPACITY,
                        AnimatableProperty.TEXT_TRACKING
                    ),
                    clipStartMs = ktStart,
                    clipDurationMs = ktDur
                )
            )
        }

        // 7A-2. Hybrid Sticky Clips (Animated Vectors, Emojis, GIF/PNG, AI Stickers + 360° 3D Camera + Keyframes)
        val stickyClips = mutableListOf<EffectsStickySpec>()
        root.arrAny("sticky_clips", "stickyClips", "stickers")?.forEachIndexed { idx, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val st = (o.timeMsAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.timeMsAny("end_ms", "endMs")
            val dur = (o.timeMsAny("duration_ms", "durationMs", "dur_ms") ?: if (endOpt != null) (endOpt - st) else 3_000L)
                .coerceIn(250L, 600_000L)
            val rawKind = normalizeToken(o.strAny("kind", "type") ?: "vector")
            val kind = if (rawKind in setOf("emoji", "vector", "image", "gif", "ai_art")) rawKind else "vector"
            val sId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "ai_stk_$idx"
            stickyClips += EffectsStickySpec(
                id = sId,
                kind = kind,
                label = (o.strAny("label", "name", "title") ?: "Sticker").take(36),
                emoji = (o.strAny("emoji") ?: "🔥").take(8),
                vectorPresetId = normalizeToken(o.strAny("vector_preset", "vectorPresetId", "preset") ?: "sparkle_burst").ifBlank { "sparkle_burst" },
                customVectorJson = ((o["custom_vector"] as? JsonObject)?.toString() ?: o.strAny("custom_vector_json", "customVectorJson")).orEmpty(),
                filePath = o.strAny("file_path", "filePath", "path").orEmpty().take(320),
                startMs = st,
                durationMs = dur,
                posX = (o.floatAny("x", "pos_x", "posX") ?: 0.5f).coerceIn(-1.5f, 2.5f),
                posY = (o.floatAny("y", "pos_y", "posY") ?: 0.5f).coerceIn(-1.5f, 2.5f),
                scale = (o.floatAny("scale", "zoom") ?: 1.0f).coerceIn(0.15f, 12.0f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "rotationDeg", "rotate_z") ?: 0f).coerceIn(-360f, 360f),
                rotateXDeg = (o.floatAny("rotate_x", "rotateX", "tilt_x", "pitch") ?: 0f).coerceIn(-360f, 360f),
                rotateYDeg = (o.floatAny("rotate_y", "rotateY", "yaw") ?: 0f).coerceIn(-360f, 360f),
                cameraPerspective = (o.floatAny("perspective", "camera_perspective") ?: 12f).coerceIn(4f, 30f),
                flipX = o.boolAny("flip_x", "flipX") ?: false,
                flipY = o.boolAny("flip_y", "flipY") ?: false,
                opacity = (o.floatAny("opacity", "alpha") ?: 1f).let { if (it > 1.5f) it / 100f else it }.coerceIn(0f, 1f),
                accentColorHex = parseColorHex(o.strAny("accent_color", "color", "accentColor")) ?: 0xFF00E5FFL,
                secondaryColorHex = parseColorHex(o.strAny("secondary_color", "secondaryColor")) ?: 0xFFFFD54FL,
                animIn = normalizeToken(o.strAny("anim_in", "animIn") ?: "pop").ifBlank { "pop" },
                animOut = normalizeToken(o.strAny("anim_out", "animOut") ?: "fade").ifBlank { "fade" },
                loopAnim = normalizeToken(o.strAny("loop_anim", "loopAnim", "loop") ?: "pulse").ifBlank { "pulse" },
                animSpeed = (o.floatAny("anim_speed", "animSpeed", "speed") ?: 1.0f).coerceIn(0.25f, 3.0f),
                keyframeChannels = parseKeyframeChannels(
                    arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                    allowedProps = setOf(
                        AnimatableProperty.POS_X,
                        AnimatableProperty.POS_Y,
                        AnimatableProperty.SCALE_X,
                        AnimatableProperty.ROTATION,
                        AnimatableProperty.ROTATE_X,
                        AnimatableProperty.ROTATE_Y,
                        AnimatableProperty.OPACITY
                    ),
                    clipStartMs = st,
                    clipDurationMs = dur
                )
            )
        }

        // 7B. Audio Sync & FX
        val audObj = root.objAny("audio_fx", "audio", "sound", "audioFx")
        val audioFx = if (audObj != null) {
            val slowedReverb = audObj.boolAny("slowed_reverb", "slowedReverb") ?: false
            val rawSpd = audObj.floatAny("speed") ?: if (slowedReverb) 0.85f else 1.0f
            val rawPitch = audObj.floatAny("pitch", "pitch_semitones", "pitchSemitones") ?: if (slowedReverb) -2.0f else 0f
            val rawRev = audObj.floatAny("reverb") ?: if (slowedReverb) 65f else 0f
            EffectsAudioFxSpec(
                enabled = true,
                presetName = audObj.strAny("preset", "voice_preset") ?: "",
                bassBoost = normUnsigned(audObj.floatAny("bass_boost", "bass", "bassBoost")),
                trebleBoost = normUnsigned(audObj.floatAny("treble_boost", "treble", "trebleBoost")),
                reverb = normUnsigned(rawRev),
                slowedReverb = slowedReverb,
                speed = rawSpd.coerceIn(0.5f, 2.0f),
                pitchSemitones = rawPitch.coerceIn(-12f, 12f),
                volume = (audObj.floatAny("volume") ?: 1.0f).coerceIn(0f, 2.0f),
                fadeInMs = (audObj.longAny("fade_in_ms", "fadeInMs") ?: 0L).coerceIn(0L, 10_000L),
                fadeOutMs = (audObj.longAny("fade_out_ms", "fadeOutMs") ?: 0L).coerceIn(0L, 10_000L)
            )
        } else {
            EffectsAudioFxSpec(enabled = false)
        }

        // 6B. Time-Ranged / Per-Clip Adjustment Layers & Subject FX Layers
        val adjustmentLayers = autoRoutedAdjustments.toMutableList()
        root.arrAny("adjustment_layers", "adjustmentLayers", "color_layers", "colorLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawAdjStart = o.longAny("start_ms", "startMs", "time_ms")
            val st = (rawAdjStart ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val rawAdjDurOpt = o.longAny("duration_ms", "durationMs", "dur_ms")
            val rawAdjDur = rawAdjDurOpt ?: if (endOpt != null) (endOpt - st) else 2_000L
            val dur = rawAdjDur.coerceIn(16L, 600_000L)
            val selRaw = normalizeToken(o.strAny("selective_color", "selective_color_mode", "selectiveColorMode", "look") ?: "none")
            val selMode = if (selRaw in VALID_SELECTIVE_MODES) selRaw else "none"
            val aId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "adj_${adjustmentLayers.size}"
            if (dur != rawAdjDur) warnings += "Clamped adjustment_layers '$aId' duration_ms: ${rawAdjDur}ms -> ${dur}ms."
            adjustmentLayers += EffectsAdjustmentLayer(
                id = aId,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                hasExplicitStartMs = rawAdjStart != null,
                hasExplicitDurationMs = rawAdjDurOpt != null || endOpt != null,
                opacity = (o.floatAny("opacity", "strength", "intensity") ?: 1f).coerceIn(0f, 1f),
                selectiveColorMode = selMode,
                exposure = (o.floatAny("exposure") ?: 0f).coerceIn(-1f, 1f),
                brightness = (o.floatAny("brightness") ?: 0f).coerceIn(-1f, 1f),
                contrast = (o.floatAny("contrast") ?: 0f).coerceIn(-1f, 1f),
                highlights = (o.floatAny("highlights", "highlight") ?: 0f).coerceIn(-1f, 1f),
                shadows = (o.floatAny("shadows", "shadow") ?: 0f).coerceIn(-1f, 1f),
                saturation = (o.floatAny("saturation") ?: 0f).coerceIn(-1f, 1f),
                vibrance = (o.floatAny("vibrance") ?: 0f).coerceIn(-1f, 1f),
                temperature = (o.floatAny("temperature", "warmth") ?: 0f).coerceIn(-1f, 1f),
                tint = (o.floatAny("tint") ?: 0f).coerceIn(-1f, 1f),
                sharpen = (o.floatAny("sharpen", "sharpness") ?: 0f).coerceIn(0f, 1f),
                clarity = (o.floatAny("clarity") ?: 0f).coerceIn(0f, 1f),
                vignette = (o.floatAny("vignette") ?: 0f).coerceIn(0f, 1f),
                fade = (o.floatAny("fade") ?: 0f).coerceIn(0f, 1f),
                grain = (o.floatAny("grain") ?: 0f).coerceIn(0f, 1f),
                hueShift = (o.floatAny("hue_shift", "hueShift", "hue") ?: 0f).coerceIn(-1f, 1f),
                shadowColorHex = parseColorHex(o.strAny("shadow_color", "shadowColor", "shadow_tint", "shadows_color")) ?: 0x00000000,
                highlightColorHex = parseColorHex(o.strAny("highlight_color", "highlightColor", "highlight_tint", "highlights_color")) ?: 0x00000000,
                splitToneStrength = (o.floatAny("split_tone_strength", "splitToneStrength", "split_tone", "toning_strength") ?: if (o.strAny("shadow_color", "shadowColor", "highlight_color", "highlightColor") != null) 0.75f else 0f).coerceIn(0f, 1f),
                label = (o.strAny("label", "name", "title") ?: "Adjust").take(96),
                filterPresetId = normalizeToken(o.strAny("filter_preset", "filterPreset", "preset") ?: "original").ifBlank { "original" },
                filterStrength = (o.floatAny("filter_strength", "filterStrength") ?: 1f).coerceIn(0f, 1f),
                hslHue = o.arrAny("hsl_hue", "hslHue")?.let { arr -> List(8) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f) } } ?: List(8) { 0f },
                hslSat = o.arrAny("hsl_sat", "hslSat")?.let { arr -> List(8) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f) } } ?: List(8) { 0f },
                hslLum = o.arrAny("hsl_lum", "hslLum")?.let { arr -> List(8) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: 0f).coerceIn(-1f, 1f) } } ?: List(8) { 0f },
                curveMaster = o.arrAny("curve_master", "curveMaster")?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                curveRed = o.arrAny("curve_red", "curveRed")?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                curveGreen = o.arrAny("curve_green", "curveGreen")?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                curveBlue = o.arrAny("curve_blue", "curveBlue")?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                lutPath = o.strAny("lut_path", "lutPath")?.take(240),
                lutName = (o.strAny("lut_name", "lutName") ?: "").take(48),
                lutStrength = (o.floatAny("lut_strength", "lutStrength") ?: 1f).coerceIn(0f, 1f)
            )
        }

        val subjectFxLayers = mutableListOf<EffectsSubjectFxLayer>()
        root.arrAny("subject_fx_layers", "subjectFxLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val st = (o.longAny("start_ms", "startMs", "time_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val rawSubDur = o.longAny("duration_ms", "durationMs", "dur_ms") ?: if (endOpt != null) (endOpt - st) else 2_000L
            val dur = rawSubDur.coerceIn(16L, 600_000L)
            val sId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "sub_${subjectFxLayers.size}"
            if (dur != rawSubDur) warnings += "Clamped subject_fx_layers '$sId' duration_ms: ${rawSubDur}ms -> ${dur}ms."
            subjectFxLayers += EffectsSubjectFxLayer(
                id = sId,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                bgBlur = (o.floatAny("bg_blur", "bgBlur") ?: 0f).coerceIn(0f, 1f),
                darkSpotlight = (o.floatAny("dark_spotlight", "darkSpotlight", "spotlight") ?: 0f).coerceIn(0f, 1f),
                neonOutline = (o.floatAny("neon_outline", "neonOutline") ?: 0f).coerceIn(0f, 1f),
                neonColorHex = parseColorHex(o.strAny("neon_color", "neonColor", "color")) ?: 0xFF00E5FF,
                subjectGlow = (o.floatAny("subject_glow", "subjectGlow", "glow") ?: 0f).coerceIn(0f, 1f)
            )
        }

        val overlayLayers = autoRoutedOverlays.toMutableList()
        root.arrAny("overlay_layers", "overlayLayers", "overlays")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawType = normalizeToken(o.strAny("type", "overlay", "asset", "name") ?: return@forEach)
            val mappedType = resolveOverlayType(rawType)
            if (mappedType == null) {
                // Smart Auto-Routing: if AI placed a visual_effects or motion_graphics token inside overlay_layers, route cleanly instead of dropping!
                val stR = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
                val endR = o.longAny("end_ms", "endMs")
                val durR = (o.longAny("duration_ms", "durationMs") ?: if (endR != null) (endR - stR) else 2_000L)
                    .coerceIn(100L, 600_000L)
                val rawOpR = o.floatAny("opacity", "alpha", "intensity") ?: 0.70f
                val int100 = if (rawOpR > 1.5f) rawOpR.coerceIn(5f, 100f) else (rawOpR * 100f).coerceIn(5f, 100f)
                val colR = parseColorHex(o.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
                val syncR = (o.boolAny("sync_to_beats", "syncToBeats") ?: false) ||
                    normalizeToken(o.strAny("sync_to", "syncTo") ?: "") in setOf("audio_beats", "beats")
                val routedMg = resolveMotionGraphic(rawType)
                if (routedMg != null) {
                    motionGraphics += EffectsMotionGraphicItem(
                        type = routedMg,
                        startMs = stR,
                        durationMs = durR,
                        syncToBeats = syncR,
                        x = (o.floatAny("x", "pos_x") ?: 0.5f).coerceIn(0f, 1f),
                        y = (o.floatAny("y", "pos_y") ?: 0.5f).coerceIn(0f, 1f),
                        sizeFrac = (o.floatAny("size", "scale") ?: 0.48f).coerceIn(0.12f, 1.5f),
                        intensity = (int100 / 100f).coerceIn(0.1f, 1f),
                        colorHex = colR
                    )
                    warnings += "Auto-routed overlay '$rawType' -> motion_graphics.$routedMg."
                    return@forEach
                }
                val routedFx = resolveVisualEffect(rawType)
                if (routedFx != null) {
                    val fxIdR = o.strAny("id")?.take(48)?.ifBlank { null } ?: "fx_ov_${visualFx.size}"
                    visualFx += EffectsVisualItem(
                        id = fxIdR,
                        type = routedFx,
                        startMs = stR,
                        durationMs = durR,
                        intensity = int100,
                        speed = (o.floatAny("speed") ?: 1.0f).coerceIn(0.2f, 4.0f),
                        colorHex = colR,
                        syncToBeats = syncR,
                        clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64)
                    )
                    warnings += "Auto-routed overlay '$rawType' -> visual_effects.$routedFx."
                    return@forEach
                }
                warnings += "Skipped unsupported overlay_layer type: $rawType"
                return@forEach
            }
            if (mappedType != rawType) warnings += "Auto-mapped overlay '$rawType' -> '$mappedType'."
            val ovColorHex = parseColorHex(o.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
            val ovLuma = ((((ovColorHex shr 16) and 0xFFL).toFloat() * 0.299f) +
                (((ovColorHex shr 8) and 0xFFL).toFloat() * 0.587f) +
                ((ovColorHex and 0xFFL).toFloat() * 0.114f)) / 255f
            val defaultBlend = if (mappedType in setOf("solid_color", "color_wash", "letterbox", "vignette", "black_flash") || ovLuma < 0.18f) "normal" else "screen"
            val rawBlendStr = o.strAny("blend_mode", "blendMode", "blend")
            val blend = GpuBlendModeEngine.normalize(rawBlendStr, fallback = defaultBlend)
            val st = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val rawOvDur = o.longAny("duration_ms", "durationMs", "dur_ms") ?: if (endOpt != null) (endOpt - st) else 2_000L
            val dur = rawOvDur.coerceIn(16L, 600_000L)
            val rawOp = o.floatAny("opacity", "alpha", "intensity") ?: 0.75f
            val op = if (rawOp > 1.5f) (rawOp / 100f).coerceIn(0.05f, 1f) else rawOp.coerceIn(0.05f, 1f)
            val syncTok = normalizeToken(o.strAny("sync_to", "syncTo") ?: "")
            val syncBeats = (o.boolAny("sync_to_beats", "syncToBeats") ?: false) ||
                syncTok == "audio_beats" || syncTok == "beats"
            val ovId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "ov_${overlayLayers.size}"
            if (dur != rawOvDur) warnings += "Clamped overlay_layers '$ovId' duration_ms: ${rawOvDur}ms -> ${dur}ms."
            if (!rawBlendStr.isNullOrBlank() && blend == defaultBlend && normalizeToken(rawBlendStr) !in setOf("normal", "src_over", "default", "none", "screen", "add", "plus", "linear_dodge", "lineardodge", "dodge", "multiply", "mul", "overlay", "soft_light", "softlight", "lighten", "max", "darken", "min", "difference", "diff")) {
                warnings += "Unknown blend_mode '$rawBlendStr' on overlay '$ovId' -> fallback '$blend'."
            }
            val hardOverlay = dur <= 300L || mappedType in setOf("solid_color", "color_wash", "letterbox", "black_flash", "white_flash", "flash")
            val defFadeIn = if (hardOverlay) 0L else minOf(120L, dur / 4L)
            val defFadeOut = if (hardOverlay) 0L else minOf(120L, dur / 4L)
            overlayLayers += EffectsOverlayLayer(
                id = ovId,
                type = mappedType,
                blendMode = blend,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                opacity = op,
                fadeInMs = (o.longAny("fade_in_ms", "fadeInMs") ?: defFadeIn).coerceIn(0L, 3_000L),
                fadeOutMs = (o.longAny("fade_out_ms", "fadeOutMs") ?: defFadeOut).coerceIn(0L, 3_000L),
                x = (o.floatAny("x", "pos_x") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                y = (o.floatAny("y", "pos_y") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                scale = (o.floatAny("scale", "size") ?: 1.0f).coerceIn(0.2f, 4.0f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "rotationDeg") ?: 0f).coerceIn(-180f, 180f),
                speed = (o.floatAny("speed") ?: 1.0f).coerceIn(0.1f, 4.0f),
                colorHex = ovColorHex,
                syncToBeats = syncBeats,
                widthFrac = (o.floatAny("width", "w", "width_frac", "widthFrac") ?: 0f).coerceIn(0f, 1.2f),
                heightFrac = (o.floatAny("height", "h", "height_frac", "heightFrac") ?: 0f).coerceIn(0f, 1.2f),
                cornerRadius = (o.floatAny("corner_radius", "cornerRadius", "radius") ?: 0f).coerceIn(0f, 0.5f)
            )
        }

        val sfxLayers = mutableListOf<EffectsSfxItem>()
        root.arrAny("sfx_layers", "sfx", "sfx_tracks", "sound_effects", "sfxLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawAsset = o.strAny("asset", "type", "name", "sound") ?: return@forEach
            val normAsset = ProceduralSfxSynthesizer.normalizeAsset(rawAsset)
            val st = (o.longAny("start_ms", "at_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val dur = (o.longAny("duration_ms", "durationMs") ?: ProceduralSfxSynthesizer.defaultDurationMs(normAsset))
                .coerceIn(140L, 5_000L)
            val rawVol = o.floatAny("volume", "gain") ?: 0.85f
            val vol = if (rawVol > 2.5f) (rawVol / 100f).coerceIn(0.05f, 2.0f) else rawVol.coerceIn(0.05f, 2.0f)
            val pitch = (o.floatAny("pitch", "pitch_semitones", "pitchSemitones") ?: 0f).coerceIn(-12f, 12f)
            val beatIdx = (o.intAny("beat_index", "sync_to_beat_index", "beatIndex") ?: -1).coerceIn(-1, 128)
            val sfxId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "sfx_${sfxLayers.size}"
            sfxLayers += EffectsSfxItem(
                id = sfxId,
                asset = normAsset,
                startMs = st,
                durationMs = dur,
                volume = vol,
                pitchSemitones = pitch,
                syncToBeatIndex = beatIdx
            )
        }

        val maskLayers = mutableListOf<EffectsMaskLayer>()
        var clearMaskLayers = false
        val rootMaskObj = root.objAny("mask")
        val maskElements = mutableListOf<JsonObject>()
        if (rootMaskObj != null) maskElements += rootMaskObj
        root.arrAny("mask_layers", "masks", "maskLayers")?.forEach { el ->
            (el as? JsonObject)?.let { maskElements += it }
        }
        maskElements.forEach { o ->
            if (o.boolAny("clear", "remove") == true) {
                clearMaskLayers = true
                return@forEach
            }
            val rawShape = normalizeToken(o.strAny("shape", "type", "mask_type") ?: "circle")
            if (rawShape == "none" || rawShape == "off") {
                clearMaskLayers = true
                return@forEach
            }
            val shape = when (rawShape) {
                "circle", "oval", "ellipse", "radial" -> "circle"
                "rect", "rectangle", "box", "frame" -> "rect"
                "linear", "line", "half", "wipe" -> "linear"
                "split", "mirror", "bars", "cinematic_bars", "letterbox", "mirror_split" -> "split"
                "heart" -> "heart"
                "pill", "rounded_rect", "capsule" -> "pill"
                "teardrop", "drop" -> "teardrop"
                "triangle", "tri" -> "triangle"
                "star" -> "star"
                else -> {
                    warnings += "Unknown mask shape '$rawShape' mapped to circle."
                    "circle"
                }
            }
            val st = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val rawMaskDur = o.longAny("duration_ms", "durationMs", "dur_ms") ?: if (endOpt != null) (endOpt - st) else 2_000L
            val dur = rawMaskDur.coerceIn(16L, 600_000L)
            if (dur != rawMaskDur) warnings += "Clamped mask_layers '$shape' duration_ms: ${rawMaskDur}ms -> ${dur}ms."
            val rawOp = o.floatAny("opacity", "alpha") ?: 1.0f
            val op = if (rawOp > 1.5f) (rawOp / 100f).coerceIn(0.05f, 1f) else rawOp.coerceIn(0.05f, 1f)
            val rawFeather = o.floatAny("feather", "softness", "blur") ?: 0.18f
            val feather = if (rawFeather > 1.5f) (rawFeather / 100f).coerceIn(0f, 1f) else rawFeather.coerceIn(0f, 1f)
            val mId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "mask_${maskLayers.size}"
            maskLayers += EffectsMaskLayer(
                id = mId,
                shape = shape,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                x = (o.floatAny("x", "pos_x") ?: 0.5f).coerceIn(0f, 1f),
                y = (o.floatAny("y", "pos_y") ?: 0.5f).coerceIn(0f, 1f),
                width = (o.floatAny("width", "w", "size") ?: 0.65f).coerceIn(0.05f, 1.6f),
                height = (o.floatAny("height", "h", "size") ?: 0.65f).coerceIn(0.05f, 1.6f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "angle_deg") ?: 0f).coerceIn(-180f, 180f),
                feather = feather,
                cornerRadius = (o.floatAny("corner_radius", "cornerRadius", "radius") ?: 0.08f).coerceIn(0f, 0.5f),
                invert = o.boolAny("invert", "inverted") ?: false,
                opacity = op,
                bgColorHex = parseColorHex(o.strAny("bg_color", "color", "bgColor")) ?: 0xFF000000,
                maskSpace = normalizeToken(o.strAny("mask_space", "maskSpace", "space") ?: "local")
                    .let { if (it in setOf("world", "screen", "screen_locked")) "world" else "local" },
                keyframeChannels = parseKeyframeChannels(
                    arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                    allowedProps = setOf(
                        AnimatableProperty.MASK_POS_X,
                        AnimatableProperty.MASK_POS_Y,
                        AnimatableProperty.MASK_WIDTH,
                        AnimatableProperty.MASK_HEIGHT,
                        AnimatableProperty.MASK_ROTATION,
                        AnimatableProperty.MASK_FEATHER,
                        AnimatableProperty.OPACITY
                    ),
                    clipStartMs = st,
                    clipDurationMs = dur
                )
            )
        }

        val audioAutomations = mutableListOf<EffectsAudioAutomation>()
        root.arrAny("audio_automation", "audio_automations", "audioAutomation", "audio_sweeps")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawType = normalizeToken(o.strAny("type", "effect", "name") ?: "lowpass_sweep")
            val normType = when (rawType) {
                "lowpass", "lowpass_sweep", "muffled", "muffled_sweep", "underwater", "filter_sweep" -> "lowpass_sweep"
                "volume", "volume_ramp", "gain_ramp", "duck" -> "volume_ramp"
                else -> "lowpass_sweep"
            }
            val st = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val dur = (o.longAny("duration_ms", "durationMs") ?: if (endOpt != null) (endOpt - st) else 2_000L)
                .coerceIn(100L, 120_000L)
            val ease = normalizeToken(o.strAny("easing", "curve") ?: "ease_in_out")
                .let { if (it in VALID_EASINGS) it else "ease_in_out" }
            val aId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "aud_${audioAutomations.size}"
            audioAutomations += EffectsAudioAutomation(
                id = aId,
                type = normType,
                startMs = st,
                durationMs = dur,
                startCutoffHz = (o.floatAny("start_cutoff_hz", "from_hz", "startCutoffHz") ?: 420f).coerceIn(120f, 20_000f),
                endCutoffHz = (o.floatAny("end_cutoff_hz", "to_hz", "endCutoffHz") ?: 18_500f).coerceIn(120f, 20_000f),
                startVolume = (o.floatAny("start_volume", "from_volume", "startVolume") ?: 1.0f).coerceIn(0f, 2.0f),
                endVolume = (o.floatAny("end_volume", "to_volume", "endVolume") ?: 1.0f).coerceIn(0f, 2.0f),
                easing = ease,
                cubicBezier = parseCubicBezier(o)
            )
        }

        val pipKeyframes = parsePipKeyframes(root, warnings, defaultPerspectiveFov)
        val autoSmoothSlowMo = smoothSlowMo ||
            speedRamps.any { it.speed < 0.92f } ||
            audioFx.slowedReverb

        fun <T> capWithWarning(list: List<T>, limit: Int, label: String): List<T> {
            if (list.size > limit) {
                warnings += "Capped $label from ${list.size} to $limit (${list.size - limit} dropped)."
            }
            return list.take(limit)
        }

        val spec = MakeEffectsSpec(
            schemaVersion = schemaVer,
            mode = applyMode,
            resetTimeline = resetTimeline,
            deleteIds = deleteIds,
            name = name,
            smoothSlowMo = autoSmoothSlowMo,
            hasMotionTile = hasMotionTile,
            motionTile = motionTile,
            motionTileMirror = motionTileMirror,
            hasAutoMotionBlur = hasAutoMotionBlur,
            autoMotionBlur = autoMotionBlur,
            hasShutterAngle = hasShutterAngle,
            shutterAngle = shutterAngle,
            hasPerspectiveFov = hasPerspectiveFov,
            perspectiveFov = defaultPerspectiveFov,
            canvasOps = canvasOps,
            timelineOps = capWithWarning(timelineOps, 128, "timeline_ops"),
            audioOps = capWithWarning(audioOps, 128, "audio_ops"),
            cuts = capWithWarning(cuts, 64, "cuts"),
            speedRamps = capWithWarning(speedRamps.sortedBy { it.timeMs }, 64, "speed_ramps"),
            freezeFrames = capWithWarning(freezeFrames.sortedBy { it.timestampMs }, 24, "freeze_frames"),
            reverse = reverseFlag,
            cameraKeyframes = capWithWarning(keyframes.sortedBy { it.timeMs }, 250, "camera_keyframes"),
            comboAnimations = capWithWarning(comboAnims, 64, "combo_animations"),
            visualEffects = capWithWarning(visualFx, 96, "visual_effects"),
            transitions = capWithWarning(transitions.sortedBy { it.atMs }, 64, "transitions"),
            colorGrade = colorGrade,
            adjustmentLayers = capWithWarning(adjustmentLayers, 64, "adjustment_layers"),
            beatSync = beatSync,
            hasSubjectFx = subjObj != null,
            subjectFx = subjectFx,
            subjectFxLayers = capWithWarning(subjectFxLayers, 48, "subject_fx_layers"),
            collageLayers = capWithWarning(collageLayers, 24, "collage_layers"),
            cutoutReveals = capWithWarning(cutoutReveals, 24, "cutout_reveals"),
            motionGraphics = capWithWarning(motionGraphics, 48, "motion_graphics"),
            overlayLayers = capWithWarning(overlayLayers, 48, "overlay_layers"),
            sfxLayers = capWithWarning(sfxLayers, 128, "sfx_layers"),
            clearMaskLayers = clearMaskLayers,
            maskLayers = capWithWarning(maskLayers, 32, "mask_layers"),
            audioAutomations = capWithWarning(audioAutomations, 32, "audio_automation"),
            kineticTexts = capWithWarning(kineticTexts, 160, "kinetic_texts"),
            stickyClips = capWithWarning(stickyClips, 96, "sticky_clips"),
            pipKeyframes = capWithWarning(pipKeyframes, 32, "pip_keyframes"),
            audioFx = audioFx,
            bakeAndReload = run {
                val directBake = root.objAny("bake_and_reload", "bakeAndReload", "precomp")
                val pipelineBake = root.arrAny("pipeline_ops", "pipelineOps")
                    ?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull { o ->
                        val op = normalizeToken(o.strAny("op", "type", "action") ?: "")
                        op in setOf("bake_and_reload", "bake", "precomp", "pre_comp", "auto_export_reload")
                    }
                val bObj = directBake ?: pipelineBake
                if (bObj == null) {
                    com.neurasamu.build.neura_dub.model.EffectsBakeAndReloadSpec()
                } else {
                    val enabled = bObj.boolAny("enabled") ?: true
                    val rawScope = normalizeToken(bObj.strAny("scope", "mode", "range") ?: "full_timeline")
                    val scope = if (rawScope in setOf("clip_range", "range", "clips", "slice")) "clip_range" else "full_timeline"
                    val startIdx = (bObj.intAny("start_clip_index", "startClipIndex", "from_clip_index") ?: 0).coerceIn(0, 128)
                    val endIdx = (bObj.intAny("end_clip_index", "endClipIndex", "to_clip_index") ?: -1).coerceIn(-1, 128)
                    val resH = (bObj.intAny("resolution_height", "resolutionHeight", "height", "resolution") ?: 1080).coerceIn(480, 2160)
                    val fps = (bObj.intAny("fps", "frame_rate", "frameRate") ?: 120).coerceIn(24, 120)
                    val clearFx = bObj.boolAny("clear_applied_fx", "clearAppliedFx", "clear_fx") ?: true
                    val keepAudio = bObj.boolAny("preserve_audio_tracks", "preserveAudioTracks", "keep_audio") ?: true
                    val saveGal = bObj.boolAny("save_to_gallery", "saveToGallery") ?: false
                    val keepUndo = bObj.boolAny("keep_undo_snapshot", "keepUndoSnapshot") ?: true
                    com.neurasamu.build.neura_dub.model.EffectsBakeAndReloadSpec(
                        enabled = enabled,
                        scope = scope,
                        startClipIndex = startIdx,
                        endClipIndex = endIdx,
                        resolutionHeight = resH,
                        fps = fps,
                        clearAppliedFx = clearFx,
                        preserveAudioTracks = keepAudio,
                        saveToGallery = saveGal,
                        keepUndoSnapshot = keepUndo
                    )
                }
            }
        )

        var activeModules = 0
        if (canvasOps.enabled || timelineOps.isNotEmpty() || audioOps.isNotEmpty() || cuts.isNotEmpty() || speedRamps.isNotEmpty() || freezeFrames.isNotEmpty() || smoothSlowMo || motionTile || autoMotionBlur || spec.bakeAndReload.enabled) activeModules++
        if (keyframes.isNotEmpty() || comboAnims.isNotEmpty()) activeModules++
        if (visualFx.isNotEmpty()) activeModules++
        if (transitions.isNotEmpty()) activeModules++
        if (colorGrade.enabled || adjustmentLayers.isNotEmpty() || subjectFxLayers.isNotEmpty() || deleteIds.isNotEmpty()) activeModules++
        if (beatSync.enabled || subjectFx.enabled || collageLayers.isNotEmpty() || cutoutReveals.isNotEmpty() || motionGraphics.isNotEmpty()) activeModules++
        if (kineticTexts.isNotEmpty() || stickyClips.isNotEmpty() || pipKeyframes.isNotEmpty() || audioFx.enabled || overlayLayers.isNotEmpty() || sfxLayers.isNotEmpty() || maskLayers.isNotEmpty() || clearMaskLayers || audioAutomations.isNotEmpty()) activeModules++

        if (activeModules == 0) {
            return SanitizeResult.Failure("No valid effects found in JSON. Copy a prompt card and ask AI for a NeuraDub JSON effect.")
        }

        return SanitizeResult.Success(spec = spec, warnings = warnings.distinct(), activeModuleCount = activeModules)
    }


    private fun parseCanvasOps(
        root: JsonObject,
        canvasObj: JsonObject?,
        rootWatermarkObj: JsonObject?,
        rootCropObj: JsonObject?,
        rootBgObj: JsonObject?,
        hasMotionTile: Boolean
    ): EffectsCanvasOps {
        val canvasOps = if (canvasObj != null || rootWatermarkObj != null || rootCropObj != null || rootBgObj != null || hasMotionTile) {
            val co = canvasObj ?: JsonObject(emptyMap())
            val rawPreset = normalizeToken(co.strAny("preset_id", "presetId", "canvas_preset_id", "canvasPresetId") ?: "")
            val normPreset = when (rawPreset) {
                "fit", "original" -> "fit"
                "1_1", "1:1", "square" -> "1_1"
                "4_5", "4:5" -> "4_5"
                "9_16", "9:16", "reels", "reel", "vertical", "portrait", "shorts" -> "9_16"
                "tiktok_9_16", "tiktok" -> "tiktok_9_16"
                "16_9", "16:9", "youtube", "landscape" -> "16_9"
                "3_4", "3:4" -> "3_4"
                "4_3", "4:3" -> "4_3"
                "2_3", "2:3" -> "2_3"
                "3_2", "3:2" -> "3_2"
                "235_1", "2.35:1", "cinema", "cinematic" -> "235_1"
                "2_1", "2:1" -> "2_1"
                "1_2", "1:2" -> "1_2"
                else -> ""
            }
            val rawAr = (co.strAny("aspect_ratio", "aspectRatio", "ratio") ?: "").trim().lowercase()
            val normAr = when (rawAr) {
                "16_9", "landscape", "youtube" -> "16:9"
                "9_16", "tiktok_9_16", "vertical", "portrait", "reel", "reels", "tiktok", "shorts" -> "9:16"
                "1_1", "square" -> "1:1"
                "4_5" -> "4:5"
                "3_4" -> "3:4"
                "4_3" -> "4:3"
                "2_3" -> "2:3"
                "3_2" -> "3:2"
                "235_1", "cinema", "cinematic" -> "2.35:1"
                "2_1" -> "2:1"
                "1_2" -> "1:2"
                else -> if (rawAr in VALID_CANVAS_RATIOS) rawAr else ""
            }
            val bgSub = co.objAny("background", "bg") ?: rootBgObj
            val rawBg = normalizeToken(
                co.strAny("background_fill", "bg_mode", "bgMode", "background", "bg_fill")
                    ?: bgSub?.strAny("mode", "bg_mode", "type", "fill")
                    ?: ""
            )
            val normBg = when (rawBg) {
                "solid", "color", "solid_color", "green_screen", "chroma" -> "solid_color"
                "gradient", "grad", "linear_gradient" -> "gradient"
                "image", "photo", "picture" -> "image"
                "blur", "blurred", "blur_bg" -> "blur"
                "black", "none", "default", "clear" -> "black"
                else -> if (rawBg in VALID_CANVAS_BG_MODES) rawBg else ""
            }
            val parsedBgHex = parseColorHex(
                co.strAny("bg_color", "background_color", "bgColor", "color", "hex")
                    ?: bgSub?.strAny("color", "bg_color", "start_color", "hex")
            )
            val parsedBgGradEnd = parseColorHex(
                co.strAny("bg_gradient_end", "gradient_end", "bgGradientEnd", "bg_color_end")
                    ?: bgSub?.strAny("gradient_end", "end_color", "bg_gradient_end", "color_end")
            )
            val parsedBgImg = (
                co.strAny("bg_image_uri", "bgImageUri", "bg_storage_uri", "background_image")
                    ?: bgSub?.strAny("image_uri", "bg_image_uri", "storage_uri", "uri", "image")
                    ?: ""
            ).trim()
            val clearBg = (co.boolAny("clear_bg", "clearBg", "reset_bg") == true) ||
                (bgSub?.boolAny("clear", "reset", "clear_bg") == true)
            val effectiveBgMode = when {
                clearBg -> "black"
                normBg.isNotEmpty() -> normBg
                parsedBgImg.isNotEmpty() -> "image"
                parsedBgGradEnd != null -> "gradient"
                parsedBgHex != null -> "solid_color"
                else -> ""
            }
            val rawFit = normalizeToken(co.strAny("fit_mode", "fitMode", "clip_fit", "scale_mode") ?: "")
            val normFit = if (rawFit in VALID_CANVAS_FIT_MODES) rawFit else ""
            val toggleFitFill = co.boolAny("toggle_fit_fill", "toggleFitFill") == true
            val rawAlign = normalizeToken(co.strAny("align", "edge_align", "snap_align") ?: "")
            val normAlign = when (rawAlign) {
                "start", "left", "top", "end", "right", "bottom", "center", "middle" -> rawAlign
                else -> ""
            }
            val resetFraming = co.boolAny("reset_framing", "resetFraming", "reset") == true
            val parsedMirror = co.boolAny("mirror_edges", "mirrorEdges", "motion_tile", "motionTile")
                ?: root.boolAny("mirror_edges", "mirrorEdges", "motion_tile", "motionTile")
            val parsedRot = co.floatAny("rotation_deg", "rotation", "rotationDeg")?.toInt()
            val parsedZoomSlider = co.floatAny("zoom_slider", "zoomSlider")
            val sliderDerivedZoom = parsedZoomSlider?.let { s ->
                val cs = s.coerceIn(-50f, 100f)
                if (cs <= 0f) (1.0f + (cs / 50f) * 0.5f).coerceIn(0.5f, 1.0f)
                else (1.0f + (cs / 100f) * 2.0f).coerceIn(1.0f, 3.0f)
            }
            val parsedZoom = (co.floatAny("zoom", "canvas_zoom", "scale") ?: sliderDerivedZoom)?.coerceIn(0.1f, 5.0f)
            val parsedPanX = co.floatAny("pan_x", "canvas_pan_x", "x")?.coerceIn(-1.5f, 1.5f)
            val parsedPanY = co.floatAny("pan_y", "canvas_pan_y", "y")?.coerceIn(-1.5f, 1.5f)
            val parsedFlip = co.boolAny("flip_horizontal", "flip_h", "flip_x", "mirror", "flipHorizontal")
            val parsedFlipV = co.boolAny("flip_vertical", "flip_v", "flip_y", "flipVertical")
            val applyAll = co.boolAny("apply_all", "applyAll", "apply_all_clips") == true
            val parsedClipIdx = co.intAny("clip_index", "clipIndex") ?: -1
            val effectiveClipIdx = if (applyAll) -1 else parsedClipIdx

            val cropObj = co.objAny("crop", "crop_box", "cropBox") ?: rootCropObj
            val cLeft = (cropObj?.floatAny("left", "x1") ?: co.floatAny("crop_left", "cropLeft"))?.coerceIn(0f, 0.92f)
            val cTop = (cropObj?.floatAny("top", "y1") ?: co.floatAny("crop_top", "cropTop"))?.coerceIn(0f, 0.92f)
            val cRight = (cropObj?.floatAny("right", "x2") ?: co.floatAny("crop_right", "cropRight"))?.coerceIn(0.08f, 1f)
            val cBottom = (cropObj?.floatAny("bottom", "y2") ?: co.floatAny("crop_bottom", "cropBottom"))?.coerceIn(0.08f, 1f)
            val hasCropExplicitBounds = (cLeft != null || cTop != null || cRight != null || cBottom != null)
            val rawCropPreset = cropObj?.strAny("preset", "aspect_preset", "aspect_ratio", "ratio")
                ?: co.strAny("crop_preset", "cropAspectPreset")
            val normCropPreset = if (!rawCropPreset.isNullOrBlank()) normalizeCropPreset(rawCropPreset) else ""
            val hasCropPreset = normCropPreset.isNotEmpty()
            val resetCrop = (cropObj?.boolAny("reset", "reset_crop", "clear") == true) ||
                (co.boolAny("reset_crop", "resetCrop") == true)
            val hasCrop = hasCropExplicitBounds || hasCropPreset || resetCrop
            val cropPreset = normCropPreset.ifBlank { "free" }
            val cropRot90Steps = (cropObj?.intAny("rotate_steps", "rotate90_steps")
                ?: if (cropObj?.boolAny("rotate_90", "rotate90") == true || co.boolAny("rotate_90", "rotate90") == true) 1 else 0)
                .coerceIn(0, 3)
            val cropExplicitRot = cropObj?.intAny("rotation_deg", "rotation", "rotate")
            val finalParsedRot = parsedRot ?: cropExplicitRot
            val cropExplicitFlip = cropObj?.boolAny("flip_horizontal", "flip_h", "flipHorizontal", "flip", "mirror")
            val finalParsedFlip = parsedFlip ?: cropExplicitFlip
            val toggleFlipH = (cropObj?.boolAny("toggle_flip", "toggle_flip_horizontal", "toggleFlip") == true) ||
                (co.boolAny("toggle_flip", "toggle_flip_horizontal", "toggleFlip") == true)

            val wmObj = co.objAny("watermark") ?: rootWatermarkObj
            val wmEnabled = wmObj?.boolAny("enabled", "visible", "show") ?: co.boolAny("watermark_enabled", "watermarkEnabled")
            val wmX = (wmObj?.floatAny("x") ?: co.floatAny("watermark_x", "watermarkX"))?.coerceIn(0f, 0.95f)
            val wmY = (wmObj?.floatAny("y") ?: co.floatAny("watermark_y", "watermarkY"))?.coerceIn(0f, 0.95f)
            val wmScale = (wmObj?.floatAny("scale") ?: co.floatAny("watermark_scale", "watermarkScale"))?.coerceIn(0.4f, 2.2f)
            val wmOpacity = (wmObj?.floatAny("opacity", "alpha") ?: co.floatAny("watermark_opacity", "watermarkOpacity"))?.coerceIn(0.1f, 1.0f)

            val isEnabled = normPreset.isNotEmpty() || normAr.isNotEmpty() || effectiveBgMode.isNotEmpty() ||
                parsedBgHex != null || parsedBgGradEnd != null || parsedBgImg.isNotEmpty() || clearBg ||
                normFit.isNotEmpty() || toggleFitFill || normAlign.isNotEmpty() || resetFraming ||
                parsedMirror != null || finalParsedRot != null || parsedZoom != null ||
                parsedPanX != null || parsedPanY != null || finalParsedFlip != null || parsedFlipV != null ||
                hasCrop || cropRot90Steps > 0 || toggleFlipH ||
                wmEnabled != null || wmX != null || wmY != null || wmScale != null || wmOpacity != null

            EffectsCanvasOps(
                enabled = isEnabled,
                clipIndex = effectiveClipIdx,
                applyAll = applyAll,
                presetId = normPreset,
                aspectRatio = normAr,
                bgMode = effectiveBgMode,
                bgColorHex = parsedBgHex ?: if (rawBg == "green_screen" || rawBg == "chroma") 0xFF00FF00 else 0xFF000000,
                hasBgColor = parsedBgHex != null || rawBg == "green_screen" || rawBg == "chroma",
                bgImageUri = parsedBgImg,
                clearBg = clearBg,
                fitMode = normFit,
                toggleFitFill = toggleFitFill,
                align = normAlign,
                resetFraming = resetFraming,
                hasMirrorEdges = parsedMirror != null,
                mirrorEdges = parsedMirror ?: false,
                hasRotation = finalParsedRot != null,
                rotationDeg = if (finalParsedRot != null) ((finalParsedRot % 360) + 360) % 360 else 0,
                hasZoom = parsedZoom != null,
                zoom = parsedZoom ?: 1.0f,
                hasPanX = parsedPanX != null,
                panX = parsedPanX ?: 0f,
                hasPanY = parsedPanY != null,
                panY = parsedPanY ?: 0f,
                hasFlipHorizontal = finalParsedFlip != null,
                flipHorizontal = finalParsedFlip ?: false,
                hasFlipVertical = parsedFlipV != null,
                flipVertical = parsedFlipV ?: false,
                hasBgGradientEnd = parsedBgGradEnd != null,
                bgGradientEndHex = parsedBgGradEnd ?: 0xFF000000,
                hasCrop = hasCrop,
                hasCropExplicitBounds = hasCropExplicitBounds,
                hasCropPreset = hasCropPreset,
                resetCrop = resetCrop,
                cropLeft = cLeft ?: 0f,
                cropTop = cTop ?: 0f,
                cropRight = (cRight ?: 1f).coerceAtLeast((cLeft ?: 0f) + 0.06f),
                cropBottom = (cBottom ?: 1f).coerceAtLeast((cTop ?: 0f) + 0.06f),
                cropAspectPreset = cropPreset.ifBlank { "free" },
                cropRotate90Steps = cropRot90Steps,
                toggleFlipHorizontal = toggleFlipH,
                hasWatermarkEnabled = wmEnabled != null,
                watermarkEnabled = wmEnabled ?: true,
                hasWatermarkX = wmX != null,
                watermarkX = wmX ?: 0.04f,
                hasWatermarkY = wmY != null,
                watermarkY = wmY ?: 0.04f,
                hasWatermarkScale = wmScale != null,
                watermarkScale = wmScale ?: 1.0f,
                hasWatermarkOpacity = wmOpacity != null,
                watermarkOpacity = wmOpacity ?: 0.88f
            )
        } else {
            EffectsCanvasOps(enabled = false)
        }
        return canvasOps
    }

    private fun parseColorGrade(root: JsonObject): EffectsColorGradeSpec {
        val colorObj = root.objAny("color_grade", "color", "adjust", "filter", "colorGrade")
        val colorGrade = if (colorObj != null) {
            val cgReset = colorObj.boolAny("reset", "reset_all", "reset_filter") == true
            val rawPresetStr = colorObj.strAny("preset", "filter_preset", "preset_id", "presetId")
            val preset = normalizeToken(rawPresetStr ?: "original").ifBlank { "original" }
            val rawPInt = colorObj.floatAny("preset_intensity", "filter_strength", "strength", "intensity", "presetIntensity")
            val pInt = if (rawPInt == null) 1.0f else if (rawPInt > 1.5f) (rawPInt / 100f).coerceIn(0f, 1f) else rawPInt.coerceIn(0f, 1f)
            val expRaw = colorObj.floatAny("exposure")
            val briRaw = colorObj.floatAny("brightness", "lightness")
            val conRaw = colorObj.floatAny("contrast")
            val hiRaw = colorObj.floatAny("highlights", "highlight")
            val shRaw = colorObj.floatAny("shadows", "shadow")
            val satRaw = colorObj.floatAny("saturation")
            val vibRaw = colorObj.floatAny("vibrance")
            val tmpRaw = colorObj.floatAny("temperature", "warmth")
            val tntRaw = colorObj.floatAny("tint")
            val shpRaw = colorObj.floatAny("sharpen", "sharpness")
            val clrRaw = colorObj.floatAny("clarity")
            val vigRaw = colorObj.floatAny("vignette")
            val hslHueArr = colorObj.arrAny("hsl_hue", "hslHue")
            val hslSatArr = colorObj.arrAny("hsl_sat", "hslSat")
            val hslLumArr = colorObj.arrAny("hsl_lum", "hslLum")
            val cMasterArr = colorObj.arrAny("curve_master", "curveMaster")
            val cRedArr = colorObj.arrAny("curve_red", "curveRed")
            val cGreenArr = colorObj.arrAny("curve_green", "curveGreen")
            val cBlueArr = colorObj.arrAny("curve_blue", "curveBlue")
            val lutPathStr = colorObj.strAny("lut_path", "lutPath", "lut_uri")
            val lutNameStr = colorObj.strAny("lut_name", "lutName")
            val clearLut = colorObj.boolAny("clear_lut", "clearLut", "remove_lut") == true
            val rawLutStr = colorObj.floatAny("lut_strength", "lutStrength")
            val lutStr = if (rawLutStr == null) 1.0f else if (rawLutStr > 1.5f) (rawLutStr / 100f).coerceIn(0f, 1f) else rawLutStr.coerceIn(0f, 1f)
            EffectsColorGradeSpec(
                enabled = colorObj.boolAny("enabled") ?: true,
                reset = cgReset,
                hasPreset = rawPresetStr != null,
                presetId = preset,
                hasPresetIntensity = rawPInt != null,
                presetIntensity = pInt,
                hasExposure = expRaw != null,
                exposure = normSigned(expRaw),
                hasBrightness = briRaw != null,
                brightness = normSigned(briRaw),
                hasContrast = conRaw != null,
                contrast = normSigned(conRaw),
                hasHighlights = hiRaw != null,
                highlights = normSigned(hiRaw),
                hasShadows = shRaw != null,
                shadows = normSigned(shRaw),
                hasSaturation = satRaw != null,
                saturation = normSigned(satRaw),
                hasVibrance = vibRaw != null,
                vibrance = normSigned(vibRaw),
                hasTemperature = tmpRaw != null,
                temperature = normSigned(tmpRaw),
                hasTint = tntRaw != null,
                tint = normSigned(tntRaw),
                hasSharpen = shpRaw != null,
                sharpen = normUnsigned(shpRaw),
                hasClarity = clrRaw != null,
                clarity = normUnsigned(clrRaw),
                hasVignette = vigRaw != null,
                vignette = normUnsigned(vigRaw),
                fade = normUnsigned(colorObj.floatAny("fade")),
                grain = normUnsigned(colorObj.floatAny("grain", "film_grain", "filmGrain")),
                hslHueShift = normSigned(colorObj.floatAny("hsl_hue", "hue_shift", "hslHueShift")),
                hslSatShift = normSigned(colorObj.floatAny("hsl_sat", "hslSatShift")),
                hslLumShift = normSigned(colorObj.floatAny("hsl_lum", "hslLumShift")),
                hasHslHue = hslHueArr != null,
                hslHue = hslHueArr?.let { arr -> List(8) { i -> normSigned((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull()) } } ?: List(8) { 0f },
                hasHslSat = hslSatArr != null,
                hslSat = hslSatArr?.let { arr -> List(8) { i -> normSigned((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull()) } } ?: List(8) { 0f },
                hasHslLum = hslLumArr != null,
                hslLum = hslLumArr?.let { arr -> List(8) { i -> normSigned((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull()) } } ?: List(8) { 0f },
                hasCurveMaster = cMasterArr != null,
                curveMaster = cMasterArr?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                hasCurveRed = cRedArr != null,
                curveRed = cRedArr?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                hasCurveGreen = cGreenArr != null,
                curveGreen = cGreenArr?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                hasCurveBlue = cBlueArr != null,
                curveBlue = cBlueArr?.let { arr -> List(5) { i -> ((arr.getOrNull(i) as? JsonPrimitive)?.content?.toFloatOrNull() ?: VideoAdjustEngine.DEFAULT_CURVE[i]).coerceIn(0f, 1f) } } ?: VideoAdjustEngine.DEFAULT_CURVE,
                hasLut = lutPathStr != null || clearLut,
                clearLut = clearLut,
                lutPath = lutPathStr?.take(240),
                lutName = (lutNameStr ?: "").take(48),
                hasLutStrength = rawLutStr != null,
                lutStrength = lutStr
            )
        } else {
            EffectsColorGradeSpec(enabled = false)
        }
        return colorGrade
    }

    private fun parsePipKeyframes(
        root: JsonObject,
        warnings: MutableList<String>,
        defaultPerspectiveFov: Float
    ): List<EffectsPipKeyframeSpec> {
        val pipKeyframes = mutableListOf<EffectsPipKeyframeSpec>()
        val combinedPipEntries = mutableListOf<JsonElement>()
        listOf("pip_keyframes", "pipKeyframes", "pip_animations", "pip_ops", "pipOps").forEach { key ->
            (root[key] as? JsonArray)?.forEach { combinedPipEntries += it }
        }
        combinedPipEntries.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val pipIdx = (o.intAny("pip_index", "pipIndex", "index") ?: 0).coerceIn(0, 32)
            val pipId = o.strAny("pip_id", "pipId", "id")?.take(64) ?: ""
            val rawPipBlend = o.strAny("blend_mode", "blendMode", "blend")
            val blend = if (!rawPipBlend.isNullOrBlank()) GpuBlendModeEngine.normalize(rawPipBlend, fallback = "normal") else ""
            val blurVal = o.floatAny("blur_radius", "blurRadius", "blur")?.coerceIn(0f, 100f)
            val channels = parseKeyframeChannels(
                arr = o.arrAny("keyframes", "keyframe_channels", "kf"),
                allowedProps = setOf(
                    AnimatableProperty.POS_X,
                    AnimatableProperty.POS_Y,
                    AnimatableProperty.SCALE_X,
                    AnimatableProperty.ROTATION,
                    AnimatableProperty.OPACITY,
                    AnimatableProperty.MASK_FEATHER,
                    AnimatableProperty.BLUR_RADIUS
                ),
                clipStartMs = (o.longAny("start_ms", "startMs") ?: 0L).coerceAtLeast(0L),
                clipDurationMs = (o.longAny("duration_ms", "durationMs") ?: 60_000L).coerceAtLeast(100L)
            )
            val camObj = o.objAny("camera")
            val pPanX = camObj?.floatAny("pan_x", "panX", "x") ?: o.floatAny("camera_pan_x", "canvas_pan_x", "pan_x")
            val pPanY = camObj?.floatAny("pan_y", "panY", "y") ?: o.floatAny("camera_pan_y", "canvas_pan_y", "pan_y")
            val pZoom = camObj?.floatAny("zoom", "scale") ?: o.floatAny("camera_zoom", "canvas_zoom", "zoom")
            val pCamRot = camObj?.floatAny("rotation_deg", "rotation", "rotate") ?: o.floatAny("camera_rotation_deg", "canvas_rotation_deg")
            val pResetCam = (camObj?.boolAny("reset") == true) || (o.boolAny("reset_camera", "resetCamera") == true)
            val pClearCamKf = (camObj?.boolAny("clear_keyframes") == true) || (o.boolAny("clear_camera_keyframes", "clearCameraKeyframes") == true)
            val pCamKfs = mutableListOf<EffectsCameraKeyframe>()
            (camObj?.arrAny("keyframes", "camera_keyframes") ?: o.arrAny("camera_keyframes", "cameraKeyframes"))?.forEach { kel ->
                val ko = kel as? JsonObject ?: return@forEach
                val ktMs = ko.longAny("time_ms", "timestamp_ms", "at_ms", "timeMs") ?: return@forEach
                val kEase = normalizeToken(ko.strAny("easing", "curve") ?: "ease_in_out")
                    .let { if (it in VALID_EASINGS) it else "ease_in_out" }
                pCamKfs += EffectsCameraKeyframe(
                    id = ko.strAny("id")?.take(48)?.ifBlank { null } ?: "pkf_${pCamKfs.size}",
                    timeMs = ktMs.coerceIn(0L, 3_600_000L),
                    scale = (ko.floatAny("scale", "zoom") ?: 1.0f).coerceIn(0.1f, 5.0f),
                    panX = (ko.floatAny("pan_x", "x", "panX") ?: 0f).coerceIn(-1.6f, 1.6f),
                    panY = (ko.floatAny("pan_y", "y", "panY") ?: 0f).coerceIn(-1.6f, 1.6f),
                    rotationDeg = (ko.floatAny("rotation", "rotation_deg", "rotationDeg") ?: 0f).coerceIn(-180f, 180f),
                    tiltDeg = (ko.floatAny("rotate_x", "rotateX", "tilt") ?: 0f).coerceIn(-75f, 75f),
                    rotateYDeg = (ko.floatAny("rotate_y", "rotateY", "yaw") ?: 0f).coerceIn(-75f, 75f),
                    perspectiveFov = (ko.floatAny("perspective_fov", "perspectiveFov", "fov") ?: defaultPerspectiveFov).coerceIn(20f, 110f),
                    easing = kEase,
                    cubicBezier = parseCubicBezier(ko)
                )
            }
            val pCropObj = o.objAny("crop", "crop_box", "cropBox")
            val pcL = (pCropObj?.floatAny("left", "x1") ?: o.floatAny("crop_left", "cropLeft"))?.coerceIn(0f, 0.92f)
            val pcT = (pCropObj?.floatAny("top", "y1") ?: o.floatAny("crop_top", "cropTop"))?.coerceIn(0f, 0.92f)
            val pcR = (pCropObj?.floatAny("right", "x2") ?: o.floatAny("crop_right", "cropRight"))?.coerceIn(0.08f, 1f)
            val pcB = (pCropObj?.floatAny("bottom", "y2") ?: o.floatAny("crop_bottom", "cropBottom"))?.coerceIn(0.08f, 1f)
            val pHasExplicitBounds = pcL != null || pcT != null || pcR != null || pcB != null
            val pCropPreset = normalizeCropPreset(pCropObj?.strAny("preset", "aspect_preset", "aspect_ratio", "ratio")
                ?: o.strAny("crop_preset", "cropAspectPreset") ?: "")
            val pResetCrop = (pCropObj?.boolAny("reset", "reset_crop", "clear") == true) || (o.boolAny("reset_crop", "resetCrop") == true)
            val pHasCrop = pHasExplicitBounds || pCropPreset.isNotEmpty() || pResetCrop
            val pRotVal = pCropObj?.floatAny("rotation_deg", "rotation") ?: o.floatAny("rotation_deg", "rotation")
            val pRot90 = (pCropObj?.intAny("rotate_steps") ?: o.intAny("rotate_steps")
                ?: if (pCropObj?.boolAny("rotate_90", "rotate90") == true || o.boolAny("rotate_90", "rotate90") == true) 1 else 0).coerceIn(0, 3)
            val pFlipVal = pCropObj?.boolAny("flip_horizontal", "flip_h", "flip") ?: o.boolAny("flip_horizontal", "flip_h", "flipHorizontal")
            val pToggleFlip = (pCropObj?.boolAny("toggle_flip", "toggle_flip_horizontal") == true) || (o.boolAny("toggle_flip", "toggle_flip_horizontal") == true)

            val pAnimIn = normalizeToken(o.strAny("animation_in", "anim_in", "animationIn") ?: "")
            val pAnimOut = normalizeToken(o.strAny("animation_out", "anim_out", "animationOut") ?: "")
            val pClearAnims = o.boolAny("clear_combo_animations", "clear_animations", "clearAnimations") == true
            val pComboAnims = mutableListOf<EffectsComboAnim>()
            o.arrAny("combo_animations", "animations")?.forEach { ael ->
                val ao = ael as? JsonObject ?: return@forEach
                val at = resolveComboAnim(normalizeToken(ao.strAny("type", "name") ?: return@forEach)) ?: return@forEach
                val aPhase = normalizeToken(ao.strAny("phase", "mode") ?: "combo").let { if (it in setOf("in", "out", "combo", "custom")) it else "combo" }
                val aStart = (ao.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
                val aDur = (ao.longAny("duration_ms", "durationMs") ?: 500L).coerceIn(120L, 5000L)
                val aRawInt = ao.floatAny("intensity", "strength") ?: 65f
                val aInt = if (aRawInt <= 1.5f) (aRawInt * 100f).coerceIn(5f, 100f) else aRawInt.coerceIn(5f, 100f)
                pComboAnims += EffectsComboAnim(
                    id = ao.strAny("id")?.take(48)?.ifBlank { null } ?: "pcombo_${pComboAnims.size}",
                    type = at, phase = aPhase, startMs = aStart, durationMs = aDur, intensity = aInt
                )
            }
            val pClearFx = o.boolAny("clear_visual_effects", "clear_effects", "clearEffects") == true
            val pVisFx = mutableListOf<EffectsVisualItem>()
            o.arrAny("visual_effects", "effects")?.forEach { fel ->
                val fo = fel as? JsonObject ?: return@forEach
                val ft = resolveVisualEffect(normalizeToken(fo.strAny("type", "name", "effect") ?: return@forEach)) ?: return@forEach
                val fStart = (fo.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
                val fDur = (fo.longAny("duration_ms", "durationMs") ?: 1200L).coerceIn(80L, 3_600_000L)
                val fInt = (fo.floatAny("intensity", "strength") ?: 50f).coerceIn(0f, 100f)
                val fSpd = (fo.floatAny("speed", "frequency") ?: 1.0f).coerceIn(0.2f, 4.0f)
                val fCol = parseColorHex(fo.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
                pVisFx += EffectsVisualItem(
                    id = fo.strAny("id")?.take(48)?.ifBlank { null } ?: "pfx_${pVisFx.size}",
                    type = ft, startMs = fStart, durationMs = fDur, intensity = fInt, speed = fSpd,
                    colorHex = fCol, scope = if (ft.startsWith("subject_")) "subject" else "scene"
                )
            }
            val pClearOv = o.boolAny("clear_overlay_layers", "clear_overlays") == true
            val pOvs = mutableListOf<EffectsOverlayLayer>()
            o.arrAny("overlay_layers", "overlays")?.forEach { oel ->
                val oo = oel as? JsonObject ?: return@forEach
                val ot = resolveOverlayType(normalizeToken(oo.strAny("type", "overlay", "name") ?: return@forEach)) ?: return@forEach
                val oStart = (oo.longAny("start_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
                val oDur = (oo.longAny("duration_ms", "durationMs") ?: 2000L).coerceIn(100L, 600_000L)
                val oRawOp = oo.floatAny("opacity", "alpha", "intensity") ?: 0.75f
                val oOp = if (oRawOp > 1.5f) (oRawOp / 100f).coerceIn(0.05f, 1f) else oRawOp.coerceIn(0.05f, 1f)
                pOvs += EffectsOverlayLayer(
                    id = oo.strAny("id")?.take(48)?.ifBlank { null } ?: "pov_${pOvs.size}",
                    type = ot,
                    blendMode = GpuBlendModeEngine.normalize(oo.strAny("blend_mode", "blendMode", "blend"), fallback = "screen"),
                    startMs = oStart, durationMs = oDur, opacity = oOp,
                    colorHex = parseColorHex(oo.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF
                )
            }

            // PiP Mask
            val pMaskObj = o.objAny("mask")
            val rawPMaskShape = pMaskObj?.strAny("shape", "type") ?: o.strAny("mask_shape", "maskShape")
            val normPMaskShape = rawPMaskShape?.let {
                val t = normalizeToken(it)
                when (t) {
                    "none", "off" -> "none"
                    "circle", "oval", "ellipse" -> "circle"
                    "rect", "rectangle", "box" -> "rect"
                    "linear", "line" -> "linear"
                    "split", "mirror", "bars" -> "split"
                    "heart", "pill", "teardrop", "triangle", "star" -> t
                    else -> "circle"
                }
            }
            val pMaskFeatherRaw = pMaskObj?.floatAny("feather", "softness") ?: o.floatAny("mask_feather", "maskFeather")
            val pMaskFeather = pMaskFeatherRaw?.let { if (it > 1.5f) (it / 100f).coerceIn(0f, 1f) else it.coerceIn(0f, 1f) }
            val pMaskX = (pMaskObj?.floatAny("x", "pos_x") ?: o.floatAny("mask_pos_x", "maskPosX"))?.coerceIn(0f, 1f)
            val pMaskY = (pMaskObj?.floatAny("y", "pos_y") ?: o.floatAny("mask_pos_y", "maskPosY"))?.coerceIn(0f, 1f)
            val pMaskRot = (pMaskObj?.floatAny("rotation", "rotation_deg") ?: o.floatAny("mask_rotation_deg", "maskRotationDeg"))?.coerceIn(-180f, 180f)
            val pMaskSpaceStr = pMaskObj?.strAny("mask_space", "space") ?: o.strAny("mask_space", "maskSpace")
            val pMaskSpace = pMaskSpaceStr?.let { if (normalizeToken(it) in setOf("world", "screen")) "world" else "local" }
            val pResetMask = (pMaskObj?.boolAny("reset") == true) || (o.boolAny("reset_mask", "resetMask") == true)
            val pClearMaskLayers = (pMaskObj?.boolAny("clear") == true) || (o.boolAny("clear_masks", "clear_mask_layers") == true)
            val pMaskLayers = mutableListOf<EffectsMaskLayer>()
            o.arrAny("mask_layers", "masks")?.forEach { mel ->
                val mo = mel as? JsonObject ?: return@forEach
                val mShape = normalizeToken(mo.strAny("shape", "type") ?: "circle").let {
                    if (it in setOf("circle", "rect", "linear", "split", "heart", "pill", "teardrop", "triangle", "star")) it else "circle"
                }
                val mRawF = mo.floatAny("feather", "softness") ?: 0.12f
                val mF = if (mRawF > 1.5f) (mRawF / 100f).coerceIn(0f, 1f) else mRawF.coerceIn(0f, 1f)
                pMaskLayers += EffectsMaskLayer(
                    id = mo.strAny("id")?.take(48)?.ifBlank { null } ?: "pmask_${pMaskLayers.size}",
                    shape = mShape,
                    startMs = (mo.longAny("start_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L),
                    durationMs = (mo.longAny("duration_ms", "durationMs") ?: 2000L).coerceIn(100L, 600_000L),
                    x = (mo.floatAny("x", "pos_x") ?: 0.5f).coerceIn(0f, 1f),
                    y = (mo.floatAny("y", "pos_y") ?: 0.5f).coerceIn(0f, 1f),
                    width = (mo.floatAny("width", "w") ?: 0.65f).coerceIn(0.05f, 1.6f),
                    height = (mo.floatAny("height", "h") ?: 0.65f).coerceIn(0.05f, 1.6f),
                    rotationDeg = (mo.floatAny("rotation", "rotation_deg") ?: 0f).coerceIn(-180f, 180f),
                    feather = mF,
                    cornerRadius = (mo.floatAny("corner_radius", "cornerRadius") ?: 0.08f).coerceIn(0f, 0.5f),
                    invert = mo.boolAny("invert", "inverted") ?: false
                )
            }

            // PiP Cutout & Chroma Key
            val pCkObj = o.objAny("chroma_key", "chromaKey", "chroma")
            val pCkEn = pCkObj?.boolAny("enabled", "active") ?: o.boolAny("chroma_enabled", "chromaKeyEnabled")
            val pCkCol = parseColorHex(pCkObj?.strAny("color", "color_hex", "key_color") ?: o.strAny("chroma_color", "chromaKeyColor"))
            val pCkStr = (pCkObj?.floatAny("strength", "intensity") ?: o.floatAny("chroma_strength"))?.let { if (it > 1.5f) (it / 100f).coerceIn(0.02f, 1f) else it.coerceIn(0.02f, 1f) }
            val pCkFth = (pCkObj?.floatAny("feather", "edge_feather") ?: o.floatAny("chroma_feather"))?.let { if (it > 1.5f) (it / 100f).coerceIn(0f, 1f) else it.coerceIn(0f, 1f) }
            val pCkShd = (pCkObj?.floatAny("shadow", "shadow_tolerance") ?: o.floatAny("chroma_shadow"))?.let { if (it > 1.5f) (it / 100f).coerceIn(0f, 1f) else it.coerceIn(0f, 1f) }
            val pCkSpl = (pCkObj?.floatAny("spill", "despill") ?: o.floatAny("chroma_spill"))?.let { if (it > 1.5f) (it / 100f).coerceIn(0f, 1f) else it.coerceIn(0f, 1f) }
            val pResetCk = (pCkObj?.boolAny("reset") == true) || (o.boolAny("reset_chroma_key", "reset_chroma") == true)
            val pCutoutBool = o.boolAny("has_cutout", "enable_cutout", "cutout", "remove_background", "ai_cutout", "static_cutout", "enableCutout", "hasCutout")
            val pCutoutStr = o.strAny("cutout_mode", "cutoutMode", "cutout_type", "cutout")?.let { normalizeToken(it) }.orEmpty()
            val pCutoutOffByStr = pCutoutStr in setOf("none", "off", "false", "clear", "disable", "disabled")
            val pCutoutOnByStr = pCutoutStr in setOf("person", "subject", "clean_person", "static", "clean", "auto", "on", "true", "background", "clean_background", "bg")
            val pClearCutout = (o.boolAny("clear_cutout", "remove_cutout", "clearCutout") == true) || (pCutoutBool == false) || pCutoutOffByStr
            val pEnableCutout = !pClearCutout && ((pCutoutBool == true) || pCutoutOnByStr)
            val pCutoutMode = if (pCutoutStr in setOf("background", "clean_background", "bg")) "background" else "person"
            val pCutoutPath = o.strAny("cutout_path", "cutoutPath")

            // PiP Background
            val pBgCol = parseColorHex(o.strAny("background_color", "bg_color", "backgroundColor"))
            val pClearBg = o.boolAny("clear_background", "clear_bg", "reset_background") == true

            // PiP Filter & Adjustment Layers
            val pFilterPreset = o.strAny("filter_preset", "filterPreset", "filter")?.let { normalizeToken(it) }
            val pClearAdj = o.boolAny("clear_adjustment_layers", "clear_adjustments", "reset_filter") == true
            val pAdjLayers = mutableListOf<EffectsAdjustmentLayer>()
            o.arrAny("adjustment_layers", "adjustments")?.forEach { ael ->
                val ao = ael as? JsonObject ?: return@forEach
                pAdjLayers += EffectsAdjustmentLayer(
                    id = ao.strAny("id")?.take(48)?.ifBlank { null } ?: "padj_${pAdjLayers.size}",
                    startMs = (ao.longAny("start_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L),
                    durationMs = (ao.longAny("duration_ms", "durationMs") ?: 2000L).coerceIn(100L, 600_000L),
                    opacity = (ao.floatAny("opacity", "strength") ?: 1f).coerceIn(0f, 1f),
                    brightness = normSigned(ao.floatAny("brightness", "lightness")),
                    contrast = normSigned(ao.floatAny("contrast")),
                    saturation = normSigned(ao.floatAny("saturation")),
                    temperature = normSigned(ao.floatAny("temperature", "warmth")),
                    highlights = normSigned(ao.floatAny("highlights", "highlight")),
                    shadows = normSigned(ao.floatAny("shadows", "shadow")),
                    vignette = normUnsigned(ao.floatAny("vignette")),
                    sharpen = normUnsigned(ao.floatAny("sharpen", "sharpness")),
                    clarity = normUnsigned(ao.floatAny("clarity")),
                    filterPresetId = normalizeToken(ao.strAny("filter_preset", "preset") ?: "original").ifBlank { "original" },
                    filterStrength = (ao.floatAny("filter_strength") ?: 1f).coerceIn(0f, 1f)
                )
            }

            // PiP Full Internal Controls: Edit, Duration, Speed, Reverse, Volume, Replace, Split/Copy/Duplicate/Delete
            val pPosX = o.floatAny("x", "pos_x", "posX")?.coerceIn(-0.5f, 1.5f)
            val pPosY = o.floatAny("y", "pos_y", "posY")?.coerceIn(-0.5f, 1.5f)
            val pWidthFrac = o.floatAny("width", "width_frac", "widthFrac", "size")?.coerceIn(0.08f, 2.0f)
            val pOpacityRaw = o.floatAny("opacity", "alpha")
            val pOpacity = pOpacityRaw?.let { if (it > 1.5f) (it / 100f).coerceIn(0f, 1f) else it.coerceIn(0f, 1f) }
            val pCornerRad = o.floatAny("corner_radius", "cornerRadius", "radius")?.coerceIn(0f, 0.5f)
            val pBorderW = o.floatAny("border_width", "border_width_dp", "borderWidthDp")?.coerceIn(0f, 24f)
            val pBorderCol = parseColorHex(o.strAny("border_color", "borderColor", "border_color_hex"))
            val pStartMs = o.timeMsAny("start_ms", "startMs", "start_time_ms", secKeys = arrayOf("start_sec"))?.coerceIn(0L, 3_600_000L)
            val rawPDurMs = o.timeMsAny("duration_ms", "durationMs", "dur_ms", secKeys = arrayOf("duration_sec"))
            val pDurMs = rawPDurMs?.coerceIn(100L, 600_000L)
            if (rawPDurMs != null && pDurMs != rawPDurMs) warnings += "Clamped pip_ops '${pipId.ifBlank { "index=$pipIdx" }}' duration_ms: ${rawPDurMs}ms -> ${pDurMs}ms."
            val pTrimStart = o.longAny("trim_start_ms", "trimStartMs")?.coerceIn(0L, 3_600_000L)
            val pLane = o.intAny("lane_index", "laneIndex", "lane")?.coerceIn(0, 12)
            val pSpeed = o.floatAny("speed", "rate")?.coerceIn(0.1f, 4.0f)
            val pClearRamps = o.boolAny("clear_speed_ramps", "clearSpeedRamps") == true
            val pSpeedRamps = mutableListOf<EffectsSpeedRampPoint>()
            o.arrAny("speed_ramps", "speedRamps")?.forEach { rel ->
                val ro = rel as? JsonObject ?: return@forEach
                val rt = ro.longAny("time_ms", "at_ms", "timeMs") ?: return@forEach
                val rs = (ro.floatAny("speed", "rate") ?: 1.0f).coerceIn(0.1f, 4.0f)
                val re = normalizeToken(ro.strAny("easing", "curve") ?: "ease_in_out").let { if (it in VALID_EASINGS) it else "ease_in_out" }
                pSpeedRamps += EffectsSpeedRampPoint(timeMs = rt.coerceIn(0L, 3_600_000L), speed = rs, easing = re)
            }
            val pVolRaw = o.floatAny("volume", "gain")
            val pVol = pVolRaw?.let { if (it > 2.5f) (it / 100f).coerceIn(0f, 2f) else it.coerceIn(0f, 2f) }
            val pRevVal = o.boolAny("is_reversed", "reversed", "reverse")
            val pToggleRev = o.boolAny("toggle_reverse", "toggleReverse") == true
            val pReplaceUri = (o.strAny("replace_uri", "replace_storage_uri", "storage_uri") ?: "").trim().take(160)
            val rawPipAct = normalizeToken(o.strAny("action", "op") ?: "")
            val pAction = when {
                o.boolAny("delete", "remove") == true || rawPipAct in setOf("delete", "remove", "delete_pip") -> "delete"
                o.longAny("split_at_ms", "splitAtMs") != null || rawPipAct in setOf("split", "split_pip") -> "split"
                rawPipAct in setOf("copy", "copy_pip") -> "copy"
                rawPipAct in setOf("duplicate", "dup", "duplicate_pip") -> "duplicate"
                else -> ""
            }
            val pActionAtMs = o.timeMsAny("split_at_ms", "splitAtMs", "at_ms", "atMs", secKeys = arrayOf("at_sec")) ?: -1L

            val hasPipMutation = channels.isNotEmpty() || blend.isNotEmpty() || blurVal != null ||
                pPanX != null || pPanY != null || pZoom != null || pCamRot != null ||
                pResetCam || pClearCamKf || pCamKfs.isNotEmpty() ||
                pHasCrop || pRotVal != null || pRot90 > 0 || pFlipVal != null || pToggleFlip ||
                pAnimIn.isNotEmpty() || pAnimOut.isNotEmpty() || pClearAnims || pComboAnims.isNotEmpty() ||
                pClearFx || pVisFx.isNotEmpty() || pClearOv || pOvs.isNotEmpty() ||
                normPMaskShape != null || pMaskFeather != null || pMaskX != null || pMaskY != null ||
                pMaskRot != null || pMaskSpace != null || pResetMask || pClearMaskLayers || pMaskLayers.isNotEmpty() ||
                pCkEn != null || pCkCol != null || pCkStr != null || pCkFth != null || pCkShd != null ||
                pCkSpl != null || pResetCk || pClearCutout || pEnableCutout || pCutoutPath != null ||
                pBgCol != null || pClearBg || pFilterPreset != null || pClearAdj || pAdjLayers.isNotEmpty() ||
                pPosX != null || pPosY != null || pWidthFrac != null || pOpacity != null ||
                pCornerRad != null || pBorderW != null || pBorderCol != null ||
                pStartMs != null || pDurMs != null || pTrimStart != null || pLane != null ||
                pSpeed != null || pClearRamps || pSpeedRamps.isNotEmpty() || pVol != null ||
                pRevVal != null || pToggleRev || pReplaceUri.isNotEmpty() || pAction.isNotEmpty()
            if (hasPipMutation) {
                pipKeyframes += EffectsPipKeyframeSpec(
                    pipIndex = pipIdx,
                    pipId = pipId,
                    blendMode = blend,
                    blurRadius = blurVal,
                    keyframeChannels = channels,
                    hasCameraPanX = pPanX != null,
                    cameraPanX = (pPanX ?: 0f).coerceIn(-1.5f, 1.5f),
                    hasCameraPanY = pPanY != null,
                    cameraPanY = (pPanY ?: 0f).coerceIn(-1.5f, 1.5f),
                    hasCameraZoom = pZoom != null,
                    cameraZoom = (pZoom ?: 1.0f).coerceIn(0.1f, 5.0f),
                    hasCameraRotation = pCamRot != null,
                    cameraRotationDeg = (pCamRot ?: 0f).coerceIn(-180f, 180f),
                    resetCamera = pResetCam,
                    clearCameraKeyframes = pClearCamKf,
                    cameraKeyframes = pCamKfs,
                    hasCrop = pHasCrop,
                    hasCropExplicitBounds = pHasExplicitBounds,
                    resetCrop = pResetCrop,
                    cropLeft = pcL ?: 0f,
                    cropTop = pcT ?: 0f,
                    cropRight = (pcR ?: 1f).coerceAtLeast((pcL ?: 0f) + 0.06f),
                    cropBottom = (pcB ?: 1f).coerceAtLeast((pcT ?: 0f) + 0.06f),
                    cropAspectPreset = pCropPreset.ifBlank { "free" },
                    hasRotation = pRotVal != null,
                    rotationDeg = pRotVal ?: 0f,
                    rotate90Steps = pRot90,
                    hasFlipHorizontal = pFlipVal != null,
                    flipHorizontal = pFlipVal ?: false,
                    toggleFlipHorizontal = pToggleFlip,
                    animationIn = pAnimIn,
                    animationOut = pAnimOut,
                    clearComboAnimations = pClearAnims,
                    comboAnimations = pComboAnims,
                    clearVisualEffects = pClearFx,
                    visualEffects = pVisFx,
                    clearOverlayLayers = pClearOv,
                    overlayLayers = pOvs,
                    hasMaskShape = normPMaskShape != null,
                    maskShape = normPMaskShape ?: "none",
                    hasMaskFeather = pMaskFeather != null,
                    maskFeather = pMaskFeather ?: 0.05f,
                    hasMaskPosX = pMaskX != null,
                    maskPosX = pMaskX ?: 0.5f,
                    hasMaskPosY = pMaskY != null,
                    maskPosY = pMaskY ?: 0.5f,
                    hasMaskRotation = pMaskRot != null,
                    maskRotationDeg = pMaskRot ?: 0f,
                    hasMaskSpace = pMaskSpace != null,
                    maskSpace = pMaskSpace ?: "local",
                    resetMask = pResetMask,
                    clearMaskLayers = pClearMaskLayers,
                    maskLayers = pMaskLayers,
                    hasChromaEnabled = pCkEn != null,
                    chromaEnabled = pCkEn ?: false,
                    hasChromaColor = pCkCol != null,
                    chromaColorHex = pCkCol ?: 0xFF00FF00L,
                    hasChromaStrength = pCkStr != null,
                    chromaStrength = pCkStr ?: 0.36f,
                    hasChromaFeather = pCkFth != null,
                    chromaFeather = pCkFth ?: 0.22f,
                    hasChromaShadow = pCkShd != null,
                    chromaShadow = pCkShd ?: 0.35f,
                    hasChromaSpill = pCkSpl != null,
                    chromaSpill = pCkSpl ?: 0.55f,
                    resetChromaKey = pResetCk,
                    clearCutout = pClearCutout,
                    enableCutout = pEnableCutout,
                    cutoutMode = pCutoutMode,
                    hasCutoutPath = pCutoutPath != null,
                    cutoutPath = pCutoutPath,
                    hasBgColor = pBgCol != null,
                    backgroundColorHex = pBgCol ?: 0x00000000L,
                    clearBackground = pClearBg,
                    hasFilterPreset = pFilterPreset != null,
                    filterPresetId = pFilterPreset ?: "original",
                    clearAdjustmentLayers = pClearAdj,
                    adjustmentLayers = pAdjLayers,
                    hasPosX = pPosX != null,
                    posX = pPosX ?: 0.5f,
                    hasPosY = pPosY != null,
                    posY = pPosY ?: 0.5f,
                    hasWidthFrac = pWidthFrac != null,
                    widthFrac = pWidthFrac ?: 0.44f,
                    hasOpacity = pOpacity != null,
                    opacity = pOpacity ?: 1.0f,
                    hasCornerRadius = pCornerRad != null,
                    cornerRadius = pCornerRad ?: 0f,
                    hasBorderWidth = pBorderW != null,
                    borderWidthDp = pBorderW ?: 0f,
                    hasBorderColor = pBorderCol != null,
                    borderColorHex = pBorderCol ?: 0xFFFFFFFFL,
                    hasStartTimeMs = pStartMs != null,
                    startTimeMs = pStartMs ?: 0L,
                    hasDurationMs = pDurMs != null,
                    durationMs = pDurMs ?: 3000L,
                    hasTrimStartMs = pTrimStart != null,
                    trimStartMs = pTrimStart ?: 0L,
                    hasLaneIndex = pLane != null,
                    laneIndex = pLane ?: 0,
                    hasSpeed = pSpeed != null,
                    speed = pSpeed ?: 1.0f,
                    clearSpeedRamps = pClearRamps,
                    speedRamps = pSpeedRamps.sortedBy { it.timeMs },
                    hasVolume = pVol != null,
                    volume = pVol ?: 1.0f,
                    hasIsReversed = pRevVal != null,
                    isReversed = pRevVal ?: false,
                    toggleReverse = pToggleRev,
                    replaceStorageUri = pReplaceUri,
                    pipAction = pAction,
                    actionAtMs = pActionAtMs
                )
            }
        }
        return pipKeyframes
    }

    private fun extractJsonObjectString(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (s.startsWith("```")) {
            val firstNl = s.indexOf('\n')
            if (firstNl != -1) s = s.substring(firstNl + 1)
            val endFence = s.lastIndexOf("```")
            if (endFence != -1) s = s.substring(0, endFence)
            s = s.trim()
        }
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return s.substring(start, end + 1).replace(Regex(",\\s*(?=[\\x7D\\]])"), "")
    }

    private fun normalizeToken(raw: String): String =
        raw.trim().lowercase().replace('-', '_').replace(' ', '_')

    private fun normalizeCropPreset(raw: String): String {
        val t = normalizeToken(raw).replace(':', '_')
        return when (t) {
            "free", "custom" -> "free"
            "original", "orig", "source", "fit" -> "original"
            "1_1", "square" -> "1_1"
            "4_5", "portrait" -> "4_5"
            "9_16", "vertical", "reels", "shorts", "tiktok", "story" -> "9_16"
            "16_9", "landscape", "youtube", "widescreen" -> "16_9"
            "3_4" -> "3_4"
            "4_3" -> "4_3"
            "2_3" -> "2_3"
            "3_2" -> "3_2"
            else -> ""
        }
    }

    private fun normSigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (kotlin.math.abs(raw) > 1.5f) (raw / 100f).coerceIn(-1f, 1f) else raw.coerceIn(-1f, 1f)
    }

    private fun normUnsigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (raw > 1.5f) (raw / 100f).coerceIn(0f, 1f) else raw.coerceIn(0f, 1f)
    }

    private fun parseEasingCurveFromJson(o: JsonObject): EasingCurve? {
        val bez = parseCubicBezier(o)
        if (bez.size == 4) {
            return EasingCurve.customBezier(bez[0], bez[1], bez[2], bez[3])
        }
        val raw = o.strAny("easing", "easing_out", "easingOut", "curve") ?: return null
        return when (normalizeToken(raw)) {
            "linear" -> EasingCurve.LINEAR
            "ease_in", "ease_in_1" -> EasingCurve.EASE_IN_1
            "ease_in_2", "expo_in" -> EasingCurve.EASE_IN_2
            "ease_out", "ease_out_1", "ease_in_out", "snappy", "expo_out" -> EasingCurve.EASE_OUT_1
            "ease_out_2", "whip" -> EasingCurve.EASE_OUT_2
            "bounce_1" -> EasingCurve.BOUNCE_1
            "bounce", "bounce_2", "overshoot" -> EasingCurve.BOUNCE_2
            "bounce_3", "elastic" -> EasingCurve.BOUNCE_3
            else -> EasingCurve.EASE_OUT_1
        }
    }

    private fun parseKeyframeChannels(
        arr: JsonArray?,
        allowedProps: Set<AnimatableProperty>,
        clipStartMs: Long,
        clipDurationMs: Long
    ): Map<AnimatableProperty, KeyframeChannel> {
        if (arr == null || arr.isEmpty()) return emptyMap()
        data class RawNode(val rawMs: Long, val hasExplicitOffset: Boolean, val obj: JsonObject, val explicitCurve: EasingCurve?)
        val rawNodes = mutableListOf<RawNode>()
        arr.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val offsetMs = o.longAny("time_offset_ms", "offset_ms", "local_ms", "timeOffsetMs")
            val timeMs = o.longAny("time_ms", "at_ms", "timestamp_ms", "timeMs")
            val chosen = offsetMs ?: timeMs ?: return@forEach
            rawNodes += RawNode(
                rawMs = chosen.coerceAtLeast(0L),
                hasExplicitOffset = (offsetMs != null),
                obj = o,
                explicitCurve = parseEasingCurveFromJson(o)
            )
        }
        if (rawNodes.isEmpty()) return emptyMap()

        // Smart Global->Local auto-normalization: if AI gave absolute clip timestamps (>= clipStartMs), shift to local offset!
        val treatAsGlobal = clipStartMs > 0L &&
            rawNodes.none { it.hasExplicitOffset } &&
            rawNodes.all { it.rawMs in clipStartMs..(clipStartMs + clipDurationMs + 500L) }

        val normalized = rawNodes.mapIndexed { idx, n ->
            val localMs = (if (treatAsGlobal) (n.rawMs - clipStartMs) else n.rawMs).coerceIn(0L, 3_600_000L)
            Triple(idx, localMs, n)
        }.sortedBy { it.second }

        val buckets = mutableMapOf<AnimatableProperty, MutableList<Keyframe>>()
        for (i in normalized.indices) {
            val (origIdx, localMs, node) = normalized[i]
            val o = node.obj
            // Support both CapCut style (easing on start KF) and camera style (easing on target KF)
            val curve = node.explicitCurve
                ?: normalized.getOrNull(i + 1)?.third?.explicitCurve
                ?: EasingCurve.EASE_OUT_1

            fun addIfPresent(prop: AnimatableProperty, rawValue: Float?, percentNormalize: Boolean = false) {
                if (prop !in allowedProps || rawValue == null) return
                val v = if (percentNormalize && rawValue > 1.5f) rawValue / 100f else rawValue
                val clamped = v.coerceIn(prop.minValue, prop.maxValue)
                buckets.getOrPut(prop) { mutableListOf() } += Keyframe(
                    id = "aikf_${prop.name.lowercase()}_$origIdx",
                    timeOffsetMs = localMs,
                    value = clamped,
                    easingOut = curve
                )
            }

            val explicitProp = o.strAny("property", "prop", "channel", "param")?.let { normalizeToken(it) }
            val explicitVal = o.floatAny("value", "val", "v")
            if (!explicitProp.isNullOrBlank() && explicitVal != null) {
                val mappedProp = when (explicitProp) {
                    "pos_x", "posx", "x" -> if (AnimatableProperty.POS_X in allowedProps) AnimatableProperty.POS_X else AnimatableProperty.MASK_POS_X
                    "pos_y", "posy", "y" -> if (AnimatableProperty.POS_Y in allowedProps) AnimatableProperty.POS_Y else AnimatableProperty.MASK_POS_Y
                    "scale", "scale_x", "scalex", "zoom", "width_frac", "widthfrac" -> AnimatableProperty.SCALE_X
                    "rotation", "rotation_deg", "rotationdeg", "angle", "rotate_z" -> if (AnimatableProperty.ROTATION in allowedProps) AnimatableProperty.ROTATION else AnimatableProperty.MASK_ROTATION
                    "rotate_x", "rotatex", "tilt_x", "pitch" -> AnimatableProperty.ROTATE_X
                    "rotate_y", "rotatey", "yaw" -> AnimatableProperty.ROTATE_Y
                    "opacity", "alpha" -> AnimatableProperty.OPACITY
                    "letter_spacing", "letterspacing", "tracking", "text_tracking" -> AnimatableProperty.TEXT_TRACKING
                    "mask_pos_x", "mask_x", "maskposx" -> AnimatableProperty.MASK_POS_X
                    "mask_pos_y", "mask_y", "maskposy" -> AnimatableProperty.MASK_POS_Y
                    "mask_width", "width", "w", "size" -> AnimatableProperty.MASK_WIDTH
                    "mask_height", "height", "h" -> AnimatableProperty.MASK_HEIGHT
                    "mask_rotation", "mask_angle" -> AnimatableProperty.MASK_ROTATION
                    "mask_feather", "feather", "softness" -> AnimatableProperty.MASK_FEATHER
                    "blur", "blur_radius", "blurradius" -> AnimatableProperty.BLUR_RADIUS
                    "fx_intensity", "intensity", "strength", "amount" -> AnimatableProperty.FX_INTENSITY
                    else -> null
                }
                if (mappedProp != null) {
                    val isPct = mappedProp == AnimatableProperty.OPACITY || mappedProp == AnimatableProperty.MASK_FEATHER
                    addIfPresent(mappedProp, explicitVal, percentNormalize = isPct)
                }
            }

            addIfPresent(AnimatableProperty.POS_X, o.floatAny("x", "pos_x", "posX"))
            addIfPresent(AnimatableProperty.POS_Y, o.floatAny("y", "pos_y", "posY"))
            addIfPresent(AnimatableProperty.SCALE_X, o.floatAny("scale", "zoom", "width_frac", "widthFrac"))
            addIfPresent(AnimatableProperty.ROTATION, o.floatAny("rotation", "rotation_deg", "rotationDeg", "angle"))
            addIfPresent(AnimatableProperty.OPACITY, o.floatAny("opacity", "alpha"), percentNormalize = true)
            addIfPresent(AnimatableProperty.TEXT_TRACKING, o.floatAny("letter_spacing", "letterSpacing", "tracking"))
            addIfPresent(AnimatableProperty.MASK_POS_X, o.floatAny("x", "mask_x", "pos_x", "posX"))
            addIfPresent(AnimatableProperty.MASK_POS_Y, o.floatAny("y", "mask_y", "pos_y", "posY"))
            addIfPresent(AnimatableProperty.MASK_WIDTH, o.floatAny("width", "w", "size", "mask_width"))
            addIfPresent(AnimatableProperty.MASK_HEIGHT, o.floatAny("height", "h", "size", "mask_height"))
            addIfPresent(AnimatableProperty.MASK_ROTATION, o.floatAny("rotation", "rotation_deg", "angle_deg", "mask_rotation"))
            addIfPresent(AnimatableProperty.MASK_FEATHER, o.floatAny("feather", "softness"), percentNormalize = true)
            addIfPresent(AnimatableProperty.BLUR_RADIUS, o.floatAny("blur", "blur_radius", "blurRadius"))
            addIfPresent(AnimatableProperty.FX_INTENSITY, o.floatAny("intensity", "strength", "amount"))
        }

        return buckets.mapValues { (prop, list) ->
            KeyframeChannel(prop, list.sortedBy { it.timeOffsetMs }.take(48))
        }
    }

    private fun parseCubicBezier(o: JsonObject): List<Float> {
        val arr = o.arrAny("cubic_bezier", "cubicBezier", "bezier", "graph") ?: return emptyList()
        if (arr.size != 4) return emptyList()
        val nums = arr.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.toFloat() }
        if (nums.size != 4) return emptyList()
        return listOf(
            nums[0].coerceIn(0f, 1f),
            nums[1].coerceIn(-1.5f, 2.5f),
            nums[2].coerceIn(0f, 1f),
            nums[3].coerceIn(-1.5f, 2.5f)
        )
    }

    private fun unwrapRootObject(raw: JsonObject): JsonObject {
        val knownTopKeys = setOf(
            "schema_version", "schemaVersion", "canvas_ops", "canvasOps", "canvas",
            "timeline_ops", "timelineOps", "audio_ops", "audioOps", "visual_effects", "effects",
            "kinetic_texts", "texts", "captions", "sticky_clips", "stickers", "sfx_layers", "sfx", "camera_keyframes",
            "speed_ramps", "transitions", "adjustment_layers", "overlay_layers", "mask_layers",
            "audio_automation", "color_grade", "audio_fx", "beat_sync", "cuts",
            "bake_and_reload", "bakeAndReload", "pipeline_ops", "pipelineOps", "precomp"
        )
        if (raw.keys.any { it in knownTopKeys }) return raw
        for (wrapper in listOf("preset", "edit", "plan", "effects_plan", "data", "config", "project")) {
            val nested = raw[wrapper] as? JsonObject
            if (nested != null && nested.keys.any { it in knownTopKeys }) return nested
        }
        return raw
    }

    private fun resolveTimelineOp(raw: String): String? {
        if (raw in VALID_TIMELINE_OPS) return raw
        return when {
            raw in setOf("reset", "reset_clips", "clear_cuts", "restore_timeline") -> "reset_timeline"
            raw in setOf("extend_photo", "photo_duration", "set_duration", "resize_photo", "stretch_photo", "set_clip_duration") -> "set_photo_duration"
            raw in setOf("set_all_photo_duration", "all_photo_duration", "all_photos_duration") -> "apply_all_photo_duration"
            raw in setOf("trim", "crop_time", "trim_video") -> "trim_clip"
            raw in setOf("split", "cut", "cut_at_ms", "split_clip", "split_video") -> "split_at_ms"
            raw in setOf("delete_clip", "remove_clip", "delete_index", "remove_clip_index") -> "delete_clip_index"
            raw in setOf("delete_range", "cut_range", "remove_range", "delete_time_range", "cut_out") -> "delete_range_ms"
            raw in setOf("copy", "copy_clip", "copy_after", "insert_copy", "clone_after") -> "copy_clip_index"
            raw in setOf("duplicate", "duplicate_clip", "duplicate_to_end", "clone_clip", "append_duplicate") -> "duplicate_clip_index"
            raw in setOf("set_order", "clip_order", "sequence_clips", "resequence_clips", "reorder_sequence", "arrange_clips") -> "set_clip_order"
            raw in setOf("reorder", "move_clip", "swap_clips") -> "reorder_clips"
            raw in setOf("chroma_key", "chroma", "green_screen", "remove_green_screen", "set_chroma_key", "key_color") -> "set_clip_chroma_key"
            raw in setOf("camera", "set_camera", "clip_camera", "camera_transform", "set_clip_transform") -> "set_clip_camera"
            raw in setOf("flip_clip", "mirror_clip", "flip_horizontal", "flip_h", "flip_clip_h", "mirror_horizontal", "mirror_x") -> "flip_clip_horizontal"
            raw in setOf("flip_vertical", "flip_v", "flip_clip_v", "mirror_vertical", "mirror_y") -> "flip_clip_vertical"
            raw in setOf("blank_clip", "add_color_clip", "color_clip", "add_solid_clip", "solid_clip", "insert_blank_clip", "add_black_clip") -> "add_blank_clip"
            raw in setOf("screenshot", "capture_screenshot", "freeze_clip", "capture_frame", "insert_screenshot", "screenshot_clip") -> "screenshot_at_ms"
            raw in setOf("speed", "clip_speed", "set_speed") -> "set_clip_speed"
            raw in setOf("reverse", "reverse_video", "invert_clip", "play_backwards") -> "reverse_clip"
            raw in setOf("transition", "clip_transition", "set_transition") -> "set_clip_transition"
            raw in setOf("all_transitions", "set_all_transitions") -> "apply_all_transitions"
            raw in setOf("volume", "clip_volume", "mute_clip", "set_volume") -> "set_clip_volume"
            raw in setOf("reframe", "auto_reframe_9_16", "smart_reframe", "subject_reframe", "vertical_reframe") -> "auto_reframe"
            raw in setOf("track", "track_object", "track_point", "pin_to_object", "object_track") -> "motion_track"
            raw in setOf("insert_storage_clip", "add_storage_clip", "import_storage_clip", "clip_from_storage") -> "add_clip_from_storage"
            raw in setOf("add_pip", "insert_pip", "pip_from_storage", "add_storage_pip", "overlay_from_storage") -> "add_pip_from_storage"
            raw in setOf("canvas_bg_from_storage", "set_bg_from_storage", "bg_from_storage") -> "set_canvas_bg_from_storage"
            raw in setOf("apply_canvas_all", "canvas_apply_all", "apply_all_canvas") -> "apply_canvas_to_all"
            raw in setOf("reset_canvas", "canvas_reset", "reset_framing") -> "reset_canvas_framing"
            raw in setOf("reset_camera", "camera_reset", "clear_clip_camera") -> "reset_clip_camera"
            raw in setOf("clear_keyframes", "delete_all_camera_keyframes", "reset_camera_keyframes") -> "clear_camera_keyframes"
            raw in setOf("crop", "crop_video", "crop_clip", "set_video_crop", "set_crop_box", "crop_preset") -> "set_crop"
            raw in setOf("clear_crop", "crop_reset", "remove_crop", "uncrop") -> "reset_crop"
            raw in setOf("clear_animations", "reset_animations", "delete_all_animations", "remove_all_animations") -> "clear_combo_animations"
            raw in setOf("clear_effects", "reset_effects", "delete_all_effects", "remove_all_effects", "clear_vfx") -> "clear_visual_effects"
            raw in setOf("clear_overlays", "reset_overlays", "delete_all_overlays") -> "clear_overlay_layers"
            raw in setOf("clear_subject", "reset_subject_fx", "remove_subject_fx") -> "clear_subject_fx"
            raw in setOf("clear_mask", "remove_masks", "delete_all_masks", "remove_mask") -> "clear_masks"
            raw in setOf("mask_reset") -> "reset_mask"
            raw in setOf("reset_chroma_key", "reset_chroma", "clear_chroma_key", "remove_chroma_key") -> "reset_clip_chroma_key"
            raw in setOf("enable_cutout", "static_cutout", "apply_cutout", "cutout_clip", "remove_background", "remove_bg_cutout", "ai_cutout") -> "enable_cutout"
            raw in setOf("clear_cutout", "remove_cutout", "remove_cutouts", "delete_cutouts") -> "clear_cutouts"
            raw in setOf("set_bg", "add_bg", "set_canvas_bg", "background") -> "set_background"
            raw in setOf("reset_bg", "clear_bg", "clear_background", "remove_bg", "remove_background") -> "reset_background"
            raw in setOf("reset_color", "reset_color_grade", "reset_adjust", "clear_filter") -> "reset_filter"
            raw in setOf("clear_adjustments", "delete_all_adjustments", "remove_adjustment_layers") -> "clear_adjustment_layers"
            raw in setOf("clear_text", "delete_all_texts", "remove_all_texts", "clear_captions") -> "clear_texts"
            raw in setOf("reset_speed_ramps", "delete_speed_ramps", "clear_speed_curve") -> "clear_speed_ramps"
            raw in setOf("stabilize", "stabilize_clip", "video_stabilize", "set_stabilize", "gimbal_stabilize") -> "set_clip_stabilize"
            raw in setOf("pip_split") -> "split_pip"
            raw in setOf("pip_copy") -> "copy_pip"
            raw in setOf("pip_duplicate", "dup_pip") -> "duplicate_pip"
            raw in setOf("pip_delete", "remove_pip") -> "delete_pip"
            else -> null
        }
    }

    private fun resolveAudioOp(raw: String): String? {
        if (raw in VALID_AUDIO_OPS) return raw
        return when {
            raw in setOf("split_audio", "cut_audio", "split_at_ms", "split_voiceover") -> "split_audio_at_ms"
            raw in setOf("trim", "trim_voiceover", "trim_track") -> "trim_audio"
            raw in setOf("delete_range", "cut_range", "remove_range", "cut_pause", "remove_silence", "delete_pause", "cut_audio_range") -> "delete_audio_range"
            raw in setOf("shift_audio", "move_audio", "offset_audio", "delay_audio", "set_audio_start_ms") -> "shift_audio_start_ms"
            raw in setOf("audio_volume", "volume", "mute_audio", "gain") -> "set_audio_volume"
            raw in setOf("audio_speed", "speed") -> "set_audio_speed"
            raw in setOf("duplicate_audio_clip", "copy_audio", "clone_audio") -> "duplicate_audio"
            raw in setOf("delete_audio", "remove_audio", "delete_audio_clip", "remove_audio_index") -> "delete_audio_index"
            raw in setOf("sync_to_audio", "match_audio_duration", "extend_to_audio", "fit_video_to_audio", "match_voiceover") -> "sync_video_to_audio_duration"
            raw in setOf("clamp_audio", "trim_audio_to_video", "fit_audio_to_video", "match_audio_to_video", "cut_audio_to_video", "auto_clamp_audio") -> "clamp_audio_to_video"
            raw in setOf("add_audio", "audio_from_storage", "insert_audio", "add_storage_audio", "import_audio_from_storage", "add_music_from_storage") -> "add_audio_from_storage"
            else -> null
        }
    }

    private fun resolveVisualEffect(raw: String): String? {
        if (raw in VALID_VISUAL_TYPES) {
            return when (raw) {
                "chromatic_aberration" -> "rgb_split"
                "scanlines" -> "vhs"
                "glow" -> "bloom"
                "cartoon" -> "toon_shade"
                "solarize" -> "invert_flash"
                else -> raw
            }
        }
        return when {
            raw in setOf("screen_shake", "camera_shake", "impact_shake", "hit_shake", "quake", "jitter", "micro_shake") -> "shake"
            raw in setOf("rotate_shake", "spin_shake", "tilt_shake", "roll_shake") -> "rotational_shake"
            raw in setOf("white_flash", "black_flash", "beat_flash", "impact_flash", "exposure_flash") -> "flash"
            raw in setOf("flicker", "strobe_flash", "blink") -> "strobe"
            raw in setOf("zoom_blur", "spin_blur", "center_blur", "punch_blur") -> "radial_blur"
            raw in setOf("directional_blur", "dir_blur", "linear_blur", "whip_blur", "speed_blur") -> "motion_blur"
            raw in setOf("blur", "gaussian_blur", "soft_blur", "out_of_focus", "focus_blur") -> "defocus"
            raw in setOf("focus_in", "blur_reveal", "focus_pull_in") -> "blur_in"
            raw in setOf("focus_out", "focus_pull_out") -> "blur_out"
            raw in setOf("rgb", "chromatic", "chroma_split", "color_split", "aberration") -> "rgb_split"
            raw in setOf("glitch_burst", "digital_glitch", "pixel_glitch", "datamosh", "distortion", "static") -> "glitch"
            raw in setOf("negative", "invert", "negative_flash") -> "invert_flash"
            raw in setOf("echo", "ghost", "afterimage", "double_exposure", "trail") -> "ghost_echo"
            raw in setOf("stretch", "wave_reveal", "elastic_reveal") -> "stretch_reveal"
            raw in setOf("crt", "tv_bars", "vertical_glitch", "pixel_bars") -> "crt_bars"
            raw in setOf("cel_shade", "anime_outline", "comic", "sketch") -> "toon_shade"
            raw in setOf("dream_glow", "soft_glow", "halation", "highlight_glow") -> "bloom"
            raw in setOf("flare", "anamorphic_flare", "sun_flare") -> "lens_flare"
            raw in setOf("retro", "tape", "vcr", "analog", "crt_scanlines") -> "vhs"
            raw in setOf("wave", "water_ripple", "shockwave", "distort_wave") -> "ripple"
            raw in setOf("sparks", "fire_sparks", "cinders", "ash") -> "embers"
            raw in setOf("motes", "floating_dust", "film_dust") -> "dust"
            raw in setOf("rainfall", "drizzle") -> "rain"
            raw in setOf("snowfall", "flakes") -> "snow"
            raw in setOf("dots", "manga_dots", "comic_dots") -> "halftone"
            raw in setOf("stars", "galaxy", "anime_lines") -> "starfield"
            raw in setOf("red_leak", "crimson_leak", "red_flash") -> "red_light_leak"
            raw in setOf("fire_aura", "body_fire", "subject_fire", "flame_aura", "body_flame", "character_fire", "fire_outline") -> "subject_fire_aura"
            raw in setOf("neon_outline", "character_outline", "body_outline", "person_outline", "body_line") -> "subject_neon_outline"
            raw in setOf("aura", "character_aura", "body_glow", "energy_aura", "body_aura") -> "subject_aura_glow"
            raw in setOf("clone", "body_clone", "character_clone", "subject_echo", "color_clone", "flash_clone", "clone_trail") -> "subject_clone_echo"
            raw in setOf("electric_outline", "lightning_rim", "body_electric", "body_current", "electric_current", "subject_current") -> "subject_electric_rim"
            raw in setOf("bling", "body_bling", "subject_bling", "body_sparkles", "character_sparkles", "contour_sparkles") -> "subject_bling_sparkle"
            raw in setOf("doodle", "body_doodle", "subject_doodle", "sketch_outline", "comic_outline", "hand_drawn_outline") -> "subject_doodle_sketch"
            raw in setOf("cyber_plasma", "body_plasma", "rgb_aura", "plasma_aura", "rainbow_aura", "subject_plasma") -> "subject_cyber_plasma"
            raw in setOf("spotlight_subject", "character_spotlight", "subject_focus") -> "subject_spotlight_pop"
            raw in setOf("hologram", "holo_body", "character_scan") -> "subject_holo_scan"
            "shake" in raw -> "shake"
            "blur" in raw -> if ("radial" in raw || "zoom" in raw) "radial_blur" else "motion_blur"
            "glitch" in raw -> "glitch"
            "flash" in raw -> "flash"
            "rgb" in raw || "chroma" in raw -> "rgb_split"
            "glow" in raw || "bloom" in raw -> "bloom"
            else -> null
        }
    }

    private fun resolveOverlayType(raw: String): String? {
        if (raw in ProceduralOverlayRenderer.SUPPORTED_OVERLAY_TYPES) return raw
        return when {
            raw in setOf("speedlines", "speed_lines_overlay", "manga_speedlines", "anime_lines") -> "anime_speedlines"
            raw in setOf("eye_glow", "eye_flare", "red_eyes", "red_eye_glow") -> "red_eye_flare"
            raw in setOf("burn", "film_overlay", "fire_burn", "fire", "flame") -> "film_burn"
            raw in setOf("light_leak", "gold_leak", "warm_leak", "golden_leak") -> "light_leak_gold"
            raw in setOf("red_leak", "crimson_leak") -> "light_leak_crimson"
            raw in setOf("bokeh", "orbs", "light_orbs", "particles_bokeh") -> "bokeh_orbs"
            raw in setOf("tear", "ripped_paper", "paper_rip") -> "paper_tear"
            raw in setOf("flare", "lens_flash", "optical_flare") -> "flash_flare"
            raw in setOf("solid", "color_fill", "matte", "green_screen") -> "solid_color"
            raw in setOf("gradient", "color_wash", "tint_wash") -> "gradient_wash"
            raw in setOf("fog", "mist", "haze", "clouds", "steam") -> "smoke"
            raw in setOf("dark_vignette", "pulse_vignette") -> "vignette_pulse"
            raw in setOf("rect_flash", "flash_box", "box_flash", "corner_box", "corner_flash") -> "corner_flash_box"
            else -> null
        }
    }

    private fun resolveTransition(raw: String): String? {
        if (raw == "light_leak_flash") return "light_leak"
        if (raw in VALID_TRANSITIONS) return raw
        return when {
            raw in setOf("fade", "dissolve", "crossfade", "cross_fade", "mix", "smooth_cut") -> "cross_dissolve"
            raw in setOf("whip", "swish_pan", "pan", "fast_pan") -> "whip_pan"
            raw in setOf("zoom", "zoom_in", "zoom_out", "crash_zoom", "pull_in") -> "zoom_through"
            raw in setOf("glitch", "digital_cut", "static_cut") -> "glitch_cut"
            raw in setOf("blur", "blur_cut", "gaussian_transition", "focus_transition") -> "blur_transition"
            raw in setOf("invert", "flash_cut", "white_cut") -> "invert_cut"
            raw in setOf("push", "wipe", "slide_left", "slide_right", "slide_up") -> "slide"
            raw in setOf("luma", "fade_black", "dip_to_black", "black_fade") -> "luma_fade"
            raw in setOf("film_roll", "filmstrip", "reel_roll") -> "filmstrip_roll"
            "zoom" in raw -> "zoom_through"
            "whip" in raw || "pan" in raw -> "whip_pan"
            "glitch" in raw -> "glitch_cut"
            "blur" in raw -> "blur_transition"
            "leak" in raw || "burn" in raw -> "light_leak"
            "fade" in raw || "dissolve" in raw -> "cross_dissolve"
            "slide" in raw || "wipe" in raw -> "slide"
            else -> null
        }
    }

    private fun resolveComboAnim(raw: String): String? {
        if (raw in VALID_COMBO_ANIMS) return raw
        return when {
            raw in setOf("zoom", "zoom_in", "punch", "zoom_punch", "pop_in", "impact") -> "zoom_burst"
            raw in setOf("shake", "shake_hit", "bounce_in") -> "shake_in"
            raw in setOf("rotate", "spin_in", "twirl") -> "spin"
            raw in setOf("pendulum", "sway", "rock") -> "swing"
            "slide" in raw -> if ("right" in raw) "slide_right" else "slide_left"
            "zoom" in raw -> "zoom_burst"
            "shake" in raw -> "shake_in"
            "spin" in raw -> "spin"
            "pop" in raw -> "pop"
            else -> null
        }
    }

    private fun resolveMotionGraphic(raw: String): String? {
        if (raw in VALID_MOTION_GRAPHICS) return raw
        return when {
            raw in setOf("ring", "circle_ring", "hud_ring", "dashed_circle") -> "dashed_ring"
            raw in setOf("ribbon", "streak", "neon_line", "light_streak") -> "light_ribbon"
            raw in setOf("shockwave", "pulse_ring", "ripple_ring", "sonic_ring") -> "shockwave_ring"
            raw in setOf("viewfinder", "camera_frame", "rec_frame", "hud_frame") -> "viewfinder_frame"
            raw in setOf("rays", "sun_rays", "light_rays", "god_rays") -> "glow_rays"
            else -> null
        }
    }

    private fun resolveFont(raw: String): String {
        if (raw in VALID_FONTS) return raw
        return when {
            raw in setOf("impact", "heavy", "black", "montserrat", "bebas", "anton") -> "bold"
            raw in setOf("narrow", "tall", "oswald", "compact") -> "condensed"
            raw in setOf("code", "monospace", "courier", "terminal", "tech") -> "mono"
            raw in setOf("georgia", "times", "cinematic", "editorial", "elegant") -> "serif"
            raw in setOf("title", "poster", "headline") -> "display"
            raw in setOf("clean", "regular", "roboto", "inter", "arial") -> "sans"
            else -> "bold"
        }
    }

    private fun resolveTextAnim(raw: String, fallback: String): String {
        if (raw in VALID_TEXT_ANIMS) return raw
        return when {
            raw in setOf("pop_in", "bounce", "scale", "zoom", "zoom_in", "spring", "punch") -> "pop"
            raw in setOf("fade_in", "fade_out", "dissolve", "opacity") -> "fade"
            raw in setOf("type", "typing", "karaoke", "word_by_word", "reveal") -> "typewriter"
            "up" in raw || "rise" in raw -> "slide_up"
            "down" in raw || "drop" in raw -> "slide_down"
            "left" in raw -> "slide_left"
            "right" in raw -> "slide_right"
            else -> fallback
        }
    }

    private fun JsonObject.timeMsAny(vararg msKeys: String, secKeys: Array<String> = emptyArray()): Long? {
        longAny(*msKeys)?.let { return it }
        for (sk in secKeys) {
            val sec = floatAny(sk)
            if (sec != null) return (sec * 1000f).toLong()
        }
        return null
    }

    private fun parseColorHex(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        return try {
            when (clean.length) {
                6 -> (0xFF000000L or clean.toLong(16))
                8 -> clean.toLong(16)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.elemAny(vararg keys: String): JsonElement? {
        for (k in keys) {
            this[k]?.let { return it }
        }
        return null
    }

    private fun JsonObject.strAny(vararg keys: String): String? =
        (elemAny(*keys) as? JsonPrimitive)?.content

    private fun JsonObject.floatAny(vararg keys: String): Float? =
        (elemAny(*keys) as? JsonPrimitive)?.doubleOrNull?.toFloat()

    private fun JsonObject.longAny(vararg keys: String): Long? {
        val p = elemAny(*keys) as? JsonPrimitive ?: return null
        return p.longOrNull ?: p.doubleOrNull?.toLong()
    }

    private fun JsonObject.intAny(vararg keys: String): Int? =
        (elemAny(*keys) as? JsonPrimitive)?.intOrNull

    private fun JsonObject.boolAny(vararg keys: String): Boolean? =
        (elemAny(*keys) as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.arrAny(vararg keys: String): JsonArray? =
        elemAny(*keys) as? JsonArray

    private fun JsonObject.objAny(vararg keys: String): JsonObject? =
        elemAny(*keys) as? JsonObject
}
