package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.EffectsAudioFxSpec
import com.neurasamu.build.neura_dub.model.EffectsBeatSyncSpec
import com.neurasamu.build.neura_dub.model.EffectsCameraKeyframe
import com.neurasamu.build.neura_dub.model.EffectsColorGradeSpec
import com.neurasamu.build.neura_dub.model.EffectsComboAnim
import com.neurasamu.build.neura_dub.model.EffectsCutAction
import com.neurasamu.build.neura_dub.model.EffectsFreezeFrame
import com.neurasamu.build.neura_dub.model.EffectsKineticTextSpec
import com.neurasamu.build.neura_dub.model.EffectsSpeedRampPoint
import com.neurasamu.build.neura_dub.model.EffectsSubjectFxSpec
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
        "embers", "dust", "rain", "snow", "particles"
    )

    private val VALID_TRANSITIONS = setOf(
        "whip_pan", "zoom_through", "glitch_cut", "light_leak",
        "light_leak_flash", "cross_dissolve", "slide", "luma_fade"
    )

    private val VALID_COMBO_ANIMS = setOf(
        "slide", "slide_left", "slide_right", "swing",
        "zoom_burst", "shake_in", "spin", "pop"
    )

    private val VALID_EASINGS = setOf(
        "linear", "ease_in", "ease_out", "ease_in_out", "bounce", "elastic"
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
        val schemaVer = root.intAny("schema_version", "schemaVersion") ?: 1
        if (schemaVer > 1) {
            warnings += "Newer schema v$schemaVer adapted to v1 engine."
        }
        val name = root.strAny("name", "title", "preset_name")?.take(48)?.ifBlank { "Custom AI Effect" }
            ?: "Custom AI Effect"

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
            val clampedSpd = rawSpd.coerceIn(0.25f, 4.0f)
            if (rawSpd != clampedSpd) warnings += "Clamped speed to safe range (0.25x-4.0x)."
            val ease = normalizeToken(o.strAny("easing", "curve") ?: "ease_in_out")
                .let { if (it in VALID_EASINGS) it else "ease_in_out" }
            speedRamps += EffectsSpeedRampPoint(
                timeMs = tMs.coerceIn(0L, 3_600_000L),
                speed = clampedSpd,
                easing = ease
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
            keyframes += EffectsCameraKeyframe(
                timeMs = tMs.coerceIn(0L, 3_600_000L),
                scale = scale,
                panX = panX,
                panY = panY,
                rotationDeg = rot,
                tiltDeg = tilt,
                easing = ease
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
            comboAnims += EffectsComboAnim(
                type = rawType,
                phase = phase,
                startMs = startMs,
                durationMs = durMs,
                intensity = normInt
            )
        }

        // 3. Visual Effects & GPU Shaders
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
            visualFx += EffectsVisualItem(
                type = rawType,
                startMs = startMs,
                durationMs = durMs,
                intensity = clampedIntensity,
                speed = spd,
                colorHex = col,
                syncToBeats = syncBeats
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
            transitions += EffectsTransitionItem(type = rawType, atMs = atMs, durationMs = durMs, intensity = normInt)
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
                rgbSplitIntensity = (bo.floatAny("rgb_split", "rgbSplit", "chromatic") ?: 0f).coerceIn(0f, 100f)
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
            kineticTexts += EffectsKineticTextSpec(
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
                animOut = animOut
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

        val spec = MakeEffectsSpec(
            schemaVersion = schemaVer,
            name = name,
            cuts = cuts.take(32),
            speedRamps = speedRamps.sortedBy { it.timeMs }.take(24),
            freezeFrames = freezeFrames.sortedBy { it.timestampMs }.take(12),
            reverse = reverseFlag,
            cameraKeyframes = keyframes.sortedBy { it.timeMs }.take(48),
            comboAnimations = comboAnims.take(24),
            visualEffects = visualFx.take(40),
            transitions = transitions.sortedBy { it.atMs }.take(24),
            colorGrade = colorGrade,
            beatSync = beatSync,
            subjectFx = subjectFx,
            kineticTexts = kineticTexts.take(24),
            audioFx = audioFx
        )

        var activeModules = 0
        if (cuts.isNotEmpty() || speedRamps.isNotEmpty() || freezeFrames.isNotEmpty()) activeModules++
        if (keyframes.isNotEmpty() || comboAnims.isNotEmpty()) activeModules++
        if (visualFx.isNotEmpty()) activeModules++
        if (transitions.isNotEmpty()) activeModules++
        if (colorGrade.enabled) activeModules++
        if (beatSync.enabled || subjectFx.enabled) activeModules++
        if (kineticTexts.isNotEmpty() || audioFx.enabled) activeModules++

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

    /** Accepts either -1..1 or -100..100 and normalizes safely to -1..1. */
    private fun normSigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (kotlin.math.abs(raw) > 1.5f) (raw / 100f).coerceIn(-1f, 1f) else raw.coerceIn(-1f, 1f)
    }

    /** Accepts either 0..1 or 0..100 and normalizes safely to 0..1. */
    private fun normUnsigned(raw: Float?): Float {
        if (raw == null) return 0f
        return if (raw > 1.5f) (raw / 100f).coerceIn(0f, 1f) else raw.coerceIn(0f, 1f)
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
