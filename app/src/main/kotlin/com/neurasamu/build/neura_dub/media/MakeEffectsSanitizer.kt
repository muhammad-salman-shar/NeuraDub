package com.neurasamu.build.neura_dub.media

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
import com.neurasamu.build.neura_dub.audio.ProceduralSfxSynthesizer
import com.neurasamu.build.neura_dub.model.EffectsMotionGraphicItem
import com.neurasamu.build.neura_dub.model.EffectsOverlayLayer
import com.neurasamu.build.neura_dub.model.EffectsAudioAutomation
import com.neurasamu.build.neura_dub.model.EffectsMaskLayer
import com.neurasamu.build.neura_dub.model.EffectsSfxItem
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxSpec
import com.neurasamu.build.neura_dub.model.EffectsTimelineOp
import com.neurasamu.build.neura_dub.model.EffectsTransitionItem
import com.neurasamu.build.neura_dub.model.EffectsVisualItem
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
        "bloom", "glow", "lens_flare", "vhs", "scanlines", "ripple",
        "embers", "dust", "rain", "snow", "particles",
        "defocus", "blur_in", "blur_out", "invert_flash", "solarize",
        "ghost_echo", "stretch_reveal", "crt_bars", "toon_shade", "cartoon",
        "halftone", "dot_grid", "starfield", "speed_lines", "red_light_leak"
    )

    private val VALID_MODES = setOf("replace", "merge", "patch")
    private val VALID_SELECTIVE_MODES = setOf("none", "bw", "bw_red", "bw_blue", "bw_gold")

    private val VALID_TIMELINE_OPS = setOf(
        "set_photo_duration", "apply_all_photo_duration", "trim_clip", "split_at_ms",
        "delete_clip_index", "duplicate_clip_index", "reorder_clips", "set_clip_speed",
        "set_clip_transition", "apply_all_transitions", "set_clip_volume"
    )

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
        "expo_out", "expo_in", "snappy", "whip", "overshoot"
    )

    private val VALID_FONTS = setOf("bold", "sans", "serif", "condensed", "mono", "display")
    private val VALID_TEXT_ANIMS = setOf(
        "none", "fade", "pop", "slide_left", "slide_right", "slide_up", "slide_down", "typewriter"
    )

    fun parseAndSanitize(rawInput: String): SanitizeResult {
        val cleaned = extractJsonObjectString(rawInput)
            ?: return SanitizeResult.Failure("Code incomplete: paste a valid JSON block starting with { and ending with }.")

        val root = try {
            val elem = lenientJson.parseToJsonElement(cleaned)
            elem as? JsonObject
                ?: return SanitizeResult.Failure("Code format invalid: root must be a JSON object.")
        } catch (_: Exception) {
            return SanitizeResult.Failure("Code incomplete or syntax error: check commas, quotes, and closing braces.")
        }

        val warnings = mutableListOf<String>()
        val schemaVer = root.intAny("schema_version", "schemaVersion") ?: 2
        if (schemaVer > 3) {
            warnings += "Newer schema v$schemaVer adapted to v3 engine."
        }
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

        // 0. Full-Control Timeline Operations (Zero-Touch Commander)
        val timelineOps = mutableListOf<EffectsTimelineOp>()
        root.arrAny("timeline_ops", "timelineOps", "clip_ops", "clipOps")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawOp = normalizeToken(o.strAny("op", "action", "type") ?: "")
            if (rawOp !in VALID_TIMELINE_OPS) return@forEach
            val rawTrans = normalizeToken(o.strAny("transition_type", "transitionType", "transition") ?: "none")
            val safeTrans = if (rawTrans == "none" || rawTrans in VALID_TRANSITIONS) rawTrans else "cross_dissolve"
            timelineOps += EffectsTimelineOp(
                op = rawOp,
                clipIndex = (o.intAny("clip_index", "clipIndex", "index", "from_index") ?: 0).coerceIn(0, 64),
                toIndex = (o.intAny("to_index", "toIndex", "target_index") ?: 0).coerceIn(0, 64),
                durationMs = (o.longAny("duration_ms", "durationMs") ?: 2_000L).coerceIn(100L, 120_000L),
                startRatio = (o.floatAny("start_ratio", "startRatio", "trim_start") ?: 0f).coerceIn(0f, 0.98f),
                endRatio = (o.floatAny("end_ratio", "endRatio", "trim_end") ?: 1f).coerceIn(0.02f, 1f),
                atMs = (o.longAny("at_ms", "atMs", "timestamp_ms", "time_ms") ?: 0L).coerceIn(100L, 3_600_000L),
                speed = (o.floatAny("speed", "rate") ?: 1.0f).coerceIn(0.1f, 4.0f),
                transitionType = safeTrans,
                transitionMs = (o.longAny("transition_ms", "transitionMs", "duration_ms") ?: 350L).coerceIn(150L, 1200L),
                volume = (o.floatAny("volume", "gain") ?: 1.0f).coerceIn(0f, 2.0f),
                muted = o.boolAny("muted", "is_muted", "mute") ?: false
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
            val scale = (o.floatAny("scale", "zoom") ?: 1.0f).coerceIn(0.5f, 2.6f)
            val panX = (o.floatAny("pan_x", "x", "panX") ?: 0f).coerceIn(-0.6f, 0.6f)
            val panY = (o.floatAny("pan_y", "y", "panY") ?: 0f).coerceIn(-0.6f, 0.6f)
            val rot = (o.floatAny("rotation", "rotation_deg", "rotationDeg") ?: 0f).coerceIn(-180f, 180f)
            val tilt = (o.floatAny("tilt", "tilt_deg", "tiltDeg") ?: 0f).coerceIn(-45f, 45f)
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
                easing = ease,
                cubicBezier = parseCubicBezier(o)
            )
        }

        val comboAnims = mutableListOf<EffectsComboAnim>()
        root.arrAny("combo_animations", "animations", "comboAnimations")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawType = normalizeToken(o.strAny("type", "name") ?: return@forEach)
            if (rawType !in VALID_COMBO_ANIMS) {
                warnings += "Skipped unsupported animation: $rawType"
                return@forEach
            }
            val phase = normalizeToken(o.strAny("phase", "mode") ?: "combo")
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 500L).coerceIn(120L, 5000L)
            val rawInt = o.floatAny("intensity", "strength") ?: 65f
            val normInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.05f, 1f) else rawInt.coerceIn(0.05f, 1f)
            val cbId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "combo_${comboAnims.size}"
            comboAnims += EffectsComboAnim(
                id = cbId,
                type = rawType,
                phase = phase,
                startMs = startMs,
                durationMs = durMs,
                intensity = normInt
            )
        }

        // 3. Visual Effects & GPU Shaders (v1 + v2 CapCut Shaders)
        val visualFx = mutableListOf<EffectsVisualItem>()
        root.arrAny("visual_effects", "effects", "shaders", "visualEffects")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            var rawType = normalizeToken(o.strAny("type", "name", "effect") ?: return@forEach)
            if (rawType == "particles") {
                val sub = normalizeToken(o.strAny("particle_type", "style") ?: "embers")
                rawType = if (sub in setOf("embers", "dust", "rain", "snow")) sub else "embers"
            }
            if (rawType == "chromatic_aberration") rawType = "rgb_split"
            if (rawType == "scanlines") rawType = "vhs"
            if (rawType == "glow") rawType = "bloom"
            if (rawType == "cartoon") rawType = "toon_shade"
            if (rawType == "solarize") rawType = "invert_flash"
            if (rawType !in VALID_VISUAL_TYPES) {
                warnings += "Skipped unknown effect: $rawType"
                return@forEach
            }
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 1200L).coerceIn(80L, 3_600_000L)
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
                rgbOffset = rgbOffset
            )
        }

        // 4. Transitions
        val transitions = mutableListOf<EffectsTransitionItem>()
        root.arrAny("transitions")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            var rawType = normalizeToken(o.strAny("type", "name") ?: return@forEach)
            if (rawType == "light_leak_flash") rawType = "light_leak"
            if (rawType !in VALID_TRANSITIONS) {
                warnings += "Skipped unknown transition: $rawType"
                return@forEach
            }
            val atMs = (o.longAny("at_ms", "timestamp_ms", "time_ms", "atMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 350L).coerceIn(100L, 2000L)
            val rawInt = o.floatAny("intensity", "strength") ?: 80f
            val normInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.1f, 1f) else rawInt.coerceIn(0.1f, 1f)
            val trId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "tr_${transitions.size}"
            transitions += EffectsTransitionItem(
                id = trId,type = rawType, atMs = atMs, durationMs = durMs, intensity = normInt)
        }

        // 5. Color Grade & Filters
        val colorObj = root.objAny("color_grade", "color", "adjust", "filter", "colorGrade")
        val colorGrade = if (colorObj != null) {
            val preset = normalizeToken(colorObj.strAny("preset", "lut", "preset_id", "presetId") ?: "original")
            val rawPInt = colorObj.floatAny("preset_intensity", "intensity", "presetIntensity") ?: 100f
            val pInt = if (rawPInt > 1.5f) (rawPInt / 100f).coerceIn(0f, 1f) else rawPInt.coerceIn(0f, 1f)
            EffectsColorGradeSpec(
                enabled = true,
                presetId = preset,
                presetIntensity = pInt,
                exposure = normSigned(colorObj.floatAny("exposure")),
                brightness = normSigned(colorObj.floatAny("brightness", "lightness")),
                contrast = normSigned(colorObj.floatAny("contrast")),
                highlights = normSigned(colorObj.floatAny("highlights", "highlight")),
                shadows = normSigned(colorObj.floatAny("shadows", "shadow")),
                saturation = normSigned(colorObj.floatAny("saturation")),
                vibrance = normSigned(colorObj.floatAny("vibrance")),
                temperature = normSigned(colorObj.floatAny("temperature", "warmth")),
                tint = normSigned(colorObj.floatAny("tint")),
                sharpen = normUnsigned(colorObj.floatAny("sharpen", "sharpness")),
                clarity = normUnsigned(colorObj.floatAny("clarity")),
                vignette = normUnsigned(colorObj.floatAny("vignette")),
                fade = normUnsigned(colorObj.floatAny("fade")),
                grain = normUnsigned(colorObj.floatAny("grain", "film_grain", "filmGrain")),
                hslHueShift = normSigned(colorObj.floatAny("hsl_hue", "hue_shift", "hslHueShift")),
                hslSatShift = normSigned(colorObj.floatAny("hsl_sat", "hslSatShift")),
                hslLumShift = normSigned(colorObj.floatAny("hsl_lum", "hslLumShift"))
            )
        } else {
            EffectsColorGradeSpec(enabled = false)
        }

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

        // 6D. AI Subject Cutout + Silhouette -> Reveal Layers
        val cutoutReveals = mutableListOf<EffectsCutoutRevealItem>()
        root.arrAny("cutout_reveals", "cutouts", "subject_cutouts", "cutoutReveals")?.forEachIndexed { idx, el ->
            val o = el as? JsonObject ?: return@forEachIndexed
            val startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L)
            val durMs = (o.longAny("duration_ms", "durationMs") ?: 2200L).coerceIn(400L, 30_000L)
            val frameMs = (o.longAny("frame_ms", "source_ms", "frameMs") ?: startMs).coerceIn(0L, 3_600_000L)
            val silMs = (o.longAny("silhouette_ms", "silhouette_duration_ms", "silhouetteDurationMs") ?: 800L)
                .coerceIn(0L, durMs)
            cutoutReveals += EffectsCutoutRevealItem(
                id = "cutout_$idx",
                startMs = startMs,
                durationMs = durMs,
                frameMs = frameMs,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: 0).coerceIn(0, 16),
                silhouetteDurationMs = silMs,
                silhouetteColorHex = parseColorHex(o.strAny("silhouette_color")) ?: 0xFF08080A,
                revealStyle = normalizeToken(o.strAny("reveal_style", "reveal") ?: "stretch_blur"),
                startScale = (o.floatAny("start_scale", "scale_from") ?: 0.92f).coerceIn(0.5f, 2.2f),
                endScale = (o.floatAny("end_scale", "scale_to") ?: 1.28f).coerceIn(0.6f, 2.6f),
                offsetX = (o.floatAny("offset_x", "x") ?: 0f).coerceIn(-0.45f, 0.45f),
                offsetY = (o.floatAny("offset_y", "y") ?: 0.04f).coerceIn(-0.45f, 0.45f),
                bgBlur = normUnsigned(o.floatAny("bg_blur", "background_blur")),
                glowColorHex = parseColorHex(o.strAny("glow_color")) ?: 0x00FFFFFF
            )
        }

        // 6E. Procedural Motion Graphics (Dashed Ring, Light Ribbon, Shockwave, Viewfinder, Glow Rays)
        val motionGraphics = mutableListOf<EffectsMotionGraphicItem>()
        root.arrAny("motion_graphics", "graphics", "overlays", "motionGraphics")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawType = normalizeToken(o.strAny("type", "name") ?: return@forEach)
            if (rawType !in VALID_MOTION_GRAPHICS) {
                warnings += "Skipped unknown motion graphic: $rawType"
                return@forEach
            }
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
            val font = normalizeToken(o.strAny("font", "font_id", "fontId") ?: "bold")
                .let { if (it in VALID_FONTS) it else "bold" }
            val animIn = normalizeToken(o.strAny("anim_in", "animation", "animIn") ?: "pop")
                .let { if (it in VALID_TEXT_ANIMS) it else "pop" }
            val animOut = normalizeToken(o.strAny("anim_out", "animOut") ?: "fade")
                .let { if (it in VALID_TEXT_ANIMS) it else "fade" }
            val txtId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "txt_${kineticTexts.size}"
            kineticTexts += EffectsKineticTextSpec(
                id = txtId,
                text = txt,
                startMs = (o.longAny("start_ms", "time_ms", "startMs") ?: 0L).coerceIn(0L, 3_600_000L),
                durationMs = (o.longAny("duration_ms", "durationMs") ?: 2000L).coerceIn(300L, 60_000L),
                syncToBeatIndex = (o.intAny("beat_index", "sync_to_beat", "syncToBeatIndex") ?: -1).coerceIn(-1, 64),
                posX = (o.floatAny("x", "pos_x", "posX") ?: 0.5f).coerceIn(0.1f, 0.9f),
                posY = (o.floatAny("y", "pos_y", "posY") ?: 0.78f).coerceIn(0.1f, 0.92f),
                fontId = font,
                fontSizeSp = (o.floatAny("size", "font_size", "fontSizeSp") ?: 26f).coerceIn(14f, 54f),
                textColorHex = parseColorHex(o.strAny("color", "text_color", "textColor")) ?: 0xFFFFFFFF,
                borderColorHex = parseColorHex(o.strAny("border_color", "stroke_color")) ?: 0xFF000000,
                borderWidthDp = (o.floatAny("border_width", "stroke_width") ?: 2.8f).coerceIn(0f, 8f),
                labelBgColorHex = parseColorHex(o.strAny("bg_color", "label_bg", "background")) ?: 0x00000000,
                shadowEnabled = o.boolAny("shadow", "glow") ?: true,
                animIn = animIn,
                animOut = animOut,
                zOrder = normalizeToken(o.strAny("z_order", "zOrder", "depth") ?: "front")
                    .let { if (it in setOf("behind_subject", "behind", "back", "under_cutout")) "behind_subject" else "front" }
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
        val adjustmentLayers = mutableListOf<EffectsAdjustmentLayer>()
        root.arrAny("adjustment_layers", "adjustmentLayers", "color_layers", "colorLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val st = (o.longAny("start_ms", "startMs", "time_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val dur = (o.longAny("duration_ms", "durationMs") ?: if (endOpt != null) (endOpt - st) else 2_000L)
                .coerceIn(100L, 600_000L)
            val selRaw = normalizeToken(o.strAny("selective_color", "selective_color_mode", "selectiveColorMode", "look") ?: "none")
            val selMode = if (selRaw in VALID_SELECTIVE_MODES) selRaw else "none"
            val aId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "adj_${adjustmentLayers.size}"
            adjustmentLayers += EffectsAdjustmentLayer(
                id = aId,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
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
                grain = (o.floatAny("grain") ?: 0f).coerceIn(0f, 1f)
            )
        }

        val subjectFxLayers = mutableListOf<EffectsSubjectFxLayer>()
        root.arrAny("subject_fx_layers", "subjectFxLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val st = (o.longAny("start_ms", "startMs", "time_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val dur = (o.longAny("duration_ms", "durationMs") ?: if (endOpt != null) (endOpt - st) else 2_000L)
                .coerceIn(100L, 600_000L)
            val sId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "sub_${subjectFxLayers.size}"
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

        val overlayLayers = mutableListOf<EffectsOverlayLayer>()
        root.arrAny("overlay_layers", "overlayLayers", "overlays")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawType = normalizeToken(o.strAny("type", "overlay", "asset", "name") ?: return@forEach)
            val mappedType = when (rawType) {
                "speedlines", "speed_lines_overlay", "manga_speedlines" -> "anime_speedlines"
                "eye_glow", "eye_flare", "red_eyes", "red_eye_glow" -> "red_eye_flare"
                "burn", "film_overlay", "fire_burn" -> "film_burn"
                "light_leak", "gold_leak" -> "light_leak_gold"
                "red_leak", "crimson_leak" -> "light_leak_crimson"
                "bokeh", "orbs" -> "bokeh_orbs"
                "tear", "ripped_paper" -> "paper_tear"
                "flare", "lens_flash" -> "flash_flare"
                "solid", "color_fill" -> "solid_color"
                "gradient", "color_wash" -> "gradient_wash"
                else -> rawType
            }
            if (mappedType !in ProceduralOverlayRenderer.SUPPORTED_OVERLAY_TYPES) {
                warnings += "Skipped unsupported overlay_layer type: $rawType"
                return@forEach
            }
            val rawBlend = normalizeToken(o.strAny("blend_mode", "blendMode", "blend") ?: "screen")
            val blend = if (rawBlend in ProceduralOverlayRenderer.SUPPORTED_BLEND_MODES) rawBlend else "screen"
            val st = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val dur = (o.longAny("duration_ms", "durationMs") ?: if (endOpt != null) (endOpt - st) else 2_000L)
                .coerceIn(100L, 600_000L)
            val rawOp = o.floatAny("opacity", "alpha", "intensity") ?: 0.75f
            val op = if (rawOp > 1.5f) (rawOp / 100f).coerceIn(0.05f, 1f) else rawOp.coerceIn(0.05f, 1f)
            val syncTok = normalizeToken(o.strAny("sync_to", "syncTo") ?: "")
            val syncBeats = (o.boolAny("sync_to_beats", "syncToBeats") ?: false) ||
                syncTok == "audio_beats" || syncTok == "beats"
            val ovId = o.strAny("id")?.take(48)?.ifBlank { null } ?: "ov_${overlayLayers.size}"
            overlayLayers += EffectsOverlayLayer(
                id = ovId,
                type = mappedType,
                blendMode = blend,
                startMs = st,
                durationMs = dur,
                clipIndex = (o.intAny("clip_index", "clipIndex") ?: -1).coerceIn(-1, 64),
                opacity = op,
                fadeInMs = (o.longAny("fade_in_ms", "fadeInMs") ?: 160L).coerceIn(0L, 3_000L),
                fadeOutMs = (o.longAny("fade_out_ms", "fadeOutMs") ?: 200L).coerceIn(0L, 3_000L),
                x = (o.floatAny("x", "pos_x") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                y = (o.floatAny("y", "pos_y") ?: 0.5f).coerceIn(-0.5f, 1.5f),
                scale = (o.floatAny("scale", "size") ?: 1.0f).coerceIn(0.2f, 4.0f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "rotationDeg") ?: 0f).coerceIn(-180f, 180f),
                speed = (o.floatAny("speed") ?: 1.0f).coerceIn(0.1f, 4.0f),
                colorHex = parseColorHex(o.strAny("color", "color_hex", "colorHex")) ?: 0xFFFFFFFF,
                syncToBeats = syncBeats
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
        root.arrAny("mask_layers", "masks", "maskLayers")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val rawShape = normalizeToken(o.strAny("shape", "type", "mask_type") ?: "circle")
            val shape = when (rawShape) {
                "circle", "oval", "ellipse", "radial" -> "circle"
                "rect", "rectangle", "box", "frame" -> "rect"
                "linear", "line", "half", "wipe" -> "linear"
                "split", "bars", "cinematic_bars", "letterbox", "mirror_split" -> "split"
                else -> "circle"
            }
            val st = (o.longAny("start_ms", "startMs", "at_ms") ?: 0L).coerceIn(0L, 3_600_000L)
            val endOpt = o.longAny("end_ms", "endMs")
            val dur = (o.longAny("duration_ms", "durationMs") ?: if (endOpt != null) (endOpt - st) else 2_000L)
                .coerceIn(100L, 600_000L)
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
                width = (o.floatAny("width", "w", "size") ?: 0.65f).coerceIn(0.05f, 1.5f),
                height = (o.floatAny("height", "h", "size") ?: 0.65f).coerceIn(0.05f, 1.5f),
                rotationDeg = (o.floatAny("rotation", "rotation_deg", "angle_deg") ?: 0f).coerceIn(-180f, 180f),
                feather = feather,
                cornerRadius = (o.floatAny("corner_radius", "cornerRadius", "radius") ?: 0.08f).coerceIn(0f, 0.5f),
                invert = o.boolAny("invert", "inverted") ?: false,
                opacity = op,
                bgColorHex = parseColorHex(o.strAny("bg_color", "color", "bgColor")) ?: 0xFF000000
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

        val autoSmoothSlowMo = smoothSlowMo ||
            speedRamps.any { it.speed < 0.92f } ||
            audioFx.slowedReverb

        val spec = MakeEffectsSpec(
            schemaVersion = schemaVer,
            mode = applyMode,
            deleteIds = deleteIds,
            name = name,
            smoothSlowMo = autoSmoothSlowMo,
            timelineOps = timelineOps.take(48),
            cuts = cuts.take(32),
            speedRamps = speedRamps.sortedBy { it.timeMs }.take(24),
            freezeFrames = freezeFrames.sortedBy { it.timestampMs }.take(12),
            reverse = reverseFlag,
            cameraKeyframes = keyframes.sortedBy { it.timeMs }.take(48),
            comboAnimations = comboAnims.take(24),
            visualEffects = visualFx.take(48),
            transitions = transitions.sortedBy { it.atMs }.take(24),
            colorGrade = colorGrade,
            adjustmentLayers = adjustmentLayers.take(32),
            beatSync = beatSync,
            subjectFx = subjectFx,
            subjectFxLayers = subjectFxLayers.take(24),
            collageLayers = collageLayers.take(12),
            cutoutReveals = cutoutReveals.take(6),
            motionGraphics = motionGraphics.take(24),
            overlayLayers = overlayLayers.take(24),
            sfxLayers = sfxLayers.take(24),
            maskLayers = maskLayers.take(16),
            audioAutomations = audioAutomations.take(16),
            kineticTexts = kineticTexts.take(24),
            audioFx = audioFx
        )

        var activeModules = 0
        if (timelineOps.isNotEmpty() || cuts.isNotEmpty() || speedRamps.isNotEmpty() || freezeFrames.isNotEmpty() || smoothSlowMo) activeModules++
        if (keyframes.isNotEmpty() || comboAnims.isNotEmpty()) activeModules++
        if (visualFx.isNotEmpty()) activeModules++
        if (transitions.isNotEmpty()) activeModules++
        if (colorGrade.enabled || adjustmentLayers.isNotEmpty() || subjectFxLayers.isNotEmpty() || deleteIds.isNotEmpty()) activeModules++
        if (beatSync.enabled || subjectFx.enabled || collageLayers.isNotEmpty() || cutoutReveals.isNotEmpty() || motionGraphics.isNotEmpty()) activeModules++
        if (kineticTexts.isNotEmpty() || audioFx.enabled || overlayLayers.isNotEmpty() || sfxLayers.isNotEmpty() || maskLayers.isNotEmpty() || audioAutomations.isNotEmpty()) activeModules++

        if (activeModules == 0) {
            return SanitizeResult.Failure("No valid effects found in JSON. Copy a prompt card and ask AI for a NeuraDub JSON effect.")
        }

        return SanitizeResult.Success(spec = spec, warnings = warnings.distinct(), activeModuleCount = activeModules)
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

    private fun normSigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (kotlin.math.abs(raw) > 1.5f) (raw / 100f).coerceIn(-1f, 1f) else raw.coerceIn(-1f, 1f)
    }

    private fun normUnsigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (raw > 1.5f) (raw / 100f).coerceIn(0f, 1f) else raw.coerceIn(0f, 1f)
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
