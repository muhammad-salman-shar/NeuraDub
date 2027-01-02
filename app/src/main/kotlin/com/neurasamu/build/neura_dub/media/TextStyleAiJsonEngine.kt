package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Color
import com.neurasamu.build.neura_dub.model.TextClipItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

@Serializable
data class SavedTextStylePreset(
    val id: String,
    val name: String,
    val json: String,
    val previewColorHex: Long = 0xFFFFFFFF,
    val previewBgHex: Long = 0xFF1F2230
)

/**
 * AI Text Font & Style Creator Engine ("Create"):
 * - Provides a copy-ready Sample Prompt users paste into any AI (with a reference image or text description at the bottom).
 * - Parses AI-generated JSON (tolerant of markdown fences, #hex colors, camelCase/snake_case) into TextClipItem.
 * - Persists user-created custom style presets locally in SharedPreferences for 1-tap reuse.
 */
object TextStyleAiJsonEngine {

    private const val PREFS_NAME = "samudub_text_style_presets_v1"
    private const val KEY_PRESETS = "saved_presets_json"
    private val jsonCodec = Json { ignoreUnknownKeys = true; isLenient = true }

    val SAMPLE_AI_TEXT_STYLE_PROMPT: String = """
You are a professional motion-graphics typographer for the SaMuDub mobile video editor.
Convert the style description or reference image I provide at the bottom into ONLY a valid JSON object matching this exact schema (no extra prose, only JSON):

{
  "style_name": "Short Creative Name",
  "font_id": "bold | sans | serif | condensed | mono | display | thin | light | medium | slab | casual | cursive | wide",
  "font_size_sp": 30,
  "is_bold": true,
  "is_italic": false,
  "is_underline": false,
  "is_all_caps": true,
  "letter_spacing": 1.2,
  "line_height_mult": 1.12,
  "skew_x": 0.0,
  "alignment": "center | left | right",
  "text_color": "#FFFFFF",
  "gradient_enabled": true,
  "gradient_start": "#FFF59D",
  "gradient_mid": "#FFB300",
  "gradient_end": "#FF3D00",
  "gradient_angle_deg": 90,
  "border_color": "#000000",
  "border_width_dp": 4.0,
  "glow_enabled": true,
  "glow_color": "#FF6D00",
  "glow_radius": 10.0,
  "shadow_enabled": true,
  "shadow_color": "#D9000000",
  "shadow_radius": 6.0,
  "shadow_offset_x": 0.4,
  "shadow_offset_y": 0.65,
  "label_bg_color": "#00000000",
  "label_corner_dp": 10.0,
  "opacity": 1.0,
  "anim_in": "none | fade | pop | slide_left | slide_right | slide_up | slide_down | typewriter",
  "anim_out": "none | fade | pop | slide_left | slide_right | slide_up | slide_down"
}

Rules:
- Use 6-digit "#RRGGBB" or 8-digit "#AARRGGBB" hex colors. Use "#00000000" for transparent label_bg_color or unused gradient_mid.
- skew_x range is -0.35 to 0.35 (e.g. -0.22 for sporty forward slant).
- letter_spacing range is -1.5 to 8.0. border_width_dp range is 0 to 10. glow_radius range is 0 to 20.
- Match the vibe, typography weight, colors, outline, glow, shadow depth, and badge look of my reference as closely as possible.

--- MY STYLE / REFERENCE REQUEST (Edit below or attach a reference image) ---
""".trimIndent()

    val STARTER_STYLE_PRESETS: List<Pair<String, String>> = listOf(
        "Gold 3D" to """{"style_name":"Gold 3D","font_id":"display","font_size_sp":32,"is_bold":true,"is_all_caps":true,"letter_spacing":1.2,"gradient_enabled":true,"gradient_start":"#FFF9C4","gradient_mid":"#FFC107","gradient_end":"#E65100","gradient_angle_deg":90,"border_color":"#2B1400","border_width_dp":4.5,"glow_enabled":true,"glow_color":"#FFB300","glow_radius":9,"shadow_enabled":true,"shadow_color":"#E6000000","shadow_radius":7,"shadow_offset_x":0.45,"shadow_offset_y":0.85,"label_bg_color":"#00000000","anim_in":"pop","anim_out":"fade"}""",
        "Cyber Neon" to """{"style_name":"Cyber Neon","font_id":"condensed","font_size_sp":30,"is_bold":true,"is_italic":true,"is_all_caps":true,"letter_spacing":2.4,"skew_x":-0.18,"gradient_enabled":true,"gradient_start":"#00F5FF","gradient_mid":"#FFFFFF","gradient_end":"#FF00E5","gradient_angle_deg":20,"border_color":"#0A0024","border_width_dp":2.4,"glow_enabled":true,"glow_color":"#00E5FF","glow_radius":14,"shadow_enabled":true,"shadow_color":"#CCFF00E5","shadow_radius":6,"shadow_offset_x":0.5,"shadow_offset_y":0.5,"label_bg_color":"#00000000","anim_in":"slide_up","anim_out":"fade"}""",
        "Viral Pop" to """{"style_name":"Viral Pop","font_id":"display","font_size_sp":31,"is_bold":true,"is_all_caps":true,"letter_spacing":0.6,"text_color":"#FFEB3B","gradient_enabled":false,"border_color":"#000000","border_width_dp":5.2,"glow_enabled":false,"shadow_enabled":true,"shadow_color":"#F0000000","shadow_radius":3.5,"shadow_offset_x":0.9,"shadow_offset_y":1.1,"label_bg_color":"#00000000","anim_in":"pop","anim_out":"pop"}""",
        "Cinema Serif" to """{"style_name":"Cinema Serif","font_id":"serif","font_size_sp":26,"is_bold":false,"is_italic":false,"is_all_caps":true,"letter_spacing":4.2,"text_color":"#F5EFE6","gradient_enabled":false,"border_color":"#00000000","border_width_dp":0.0,"glow_enabled":true,"glow_color":"#66FFE0B2","glow_radius":7,"shadow_enabled":true,"shadow_color":"#B8000000","shadow_radius":5,"shadow_offset_x":0.0,"shadow_offset_y":0.4,"label_bg_color":"#00000000","anim_in":"fade","anim_out":"fade"}"""
    )

    fun extractJsonBlock(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return trimmed
    }

    fun parseAndApplyStyleJson(rawInput: String, base: TextClipItem): Result<Pair<String, TextClipItem>> {
        return try {
            val cleaned = extractJsonBlock(rawInput)
            val root = jsonCodec.parseToJsonElement(cleaned).jsonObject
            val obj = (root["style"] as? JsonObject) ?: (root["text_style"] as? JsonObject) ?: root

            fun strAny(vararg keys: String): String? {
                for (k in keys) {
                    val el = obj[k] as? JsonPrimitive ?: continue
                    val s = el.content.trim()
                    if (s.isNotEmpty() && !s.equals("null", ignoreCase = true)) return s
                }
                return null
            }

            fun floatAny(vararg keys: String): Float? {
                for (k in keys) {
                    val el = obj[k] as? JsonPrimitive ?: continue
                    el.floatOrNull?.let { return it }
                    el.content.trim().toFloatOrNull()?.let { return it }
                }
                return null
            }

            fun boolAny(vararg keys: String): Boolean? {
                for (k in keys) {
                    val el = obj[k] as? JsonPrimitive ?: continue
                    el.booleanOrNull?.let { return it }
                    val c = el.content.trim().lowercase()
                    if (c == "true" || c == "1" || c == "yes") return true
                    if (c == "false" || c == "0" || c == "no") return false
                }
                return null
            }

            fun colorAny(vararg keys: String): Long? {
                for (k in keys) {
                    val el: JsonElement = obj[k] ?: continue
                    val p = el as? JsonPrimitive ?: continue
                    val rawStr = p.content.trim()
                    if (rawStr.isEmpty() || rawStr.equals("none", true) || rawStr.equals("transparent", true)) {
                        return 0x00000000L
                    }
                    parseColorHex(rawStr)?.let { return it }
                    p.longOrNull?.let { return it and 0xFFFFFFFFL }
                }
                return null
            }

            val styleName = strAny("style_name", "styleName", "name", "title") ?: "AI Custom Style"
            val fontIdRaw = strAny("font_id", "fontId", "font", "font_family")?.lowercase()
            val resolvedFontId = when (fontIdRaw) {
                "bold", "sans", "serif", "condensed", "mono", "display",
                "thin", "light", "medium", "slab", "casual", "cursive", "wide" -> fontIdRaw
                "heavy", "black", "impact" -> "display"
                "tall", "narrow" -> "condensed"
                "script", "handwriting", "calligraphy" -> "cursive"
                "code", "typewriter", "monospace" -> "mono"
                "classic", "editorial", "times" -> "serif"
                else -> base.fontId
            }

            val alignRaw = strAny("alignment", "align")?.lowercase()
            val alignInt = when (alignRaw) {
                "left", "start", "0" -> 0
                "right", "end", "2" -> 2
                "center", "middle", "1" -> 1
                else -> (obj["alignment"] as? JsonPrimitive)?.intOrNull?.coerceIn(0, 2) ?: base.alignment
            }

            val validAnimIn = setOf("none", "fade", "pop", "slide_left", "slide_right", "slide_up", "slide_down", "typewriter")
            val validAnimOut = setOf("none", "fade", "pop", "slide_left", "slide_right", "slide_up", "slide_down")
            val animInRaw = strAny("anim_in", "animIn", "animation_in")?.lowercase()
            val animOutRaw = strAny("anim_out", "animOut", "animation_out")?.lowercase()

            val gradStart = colorAny("gradient_start", "gradientStart", "gradient_start_hex")
            val gradMid = colorAny("gradient_mid", "gradientMid", "gradient_mid_hex")
            val gradEnd = colorAny("gradient_end", "gradientEnd", "gradient_end_hex")
            val gradEnabled = boolAny("gradient_enabled", "gradientEnabled")
                ?: (gradStart != null && gradEnd != null)

            val glowCol = colorAny("glow_color", "glowColor", "glow_color_hex")
            val glowRad = floatAny("glow_radius", "glowRadius")
            val glowEnabled = boolAny("glow_enabled", "glowEnabled")
                ?: (glowCol != null && (glowCol ushr 24) > 0L && (glowRad ?: 0f) > 0.5f)

            val applied = base.copy(
                text = strAny("sample_text", "text") ?: base.text,
                fontId = resolvedFontId,
                fontSizeSp = (floatAny("font_size_sp", "fontSizeSp", "font_size") ?: base.fontSizeSp).coerceIn(12f, 64f),
                textColorHex = colorAny("text_color", "textColor", "text_color_hex", "color") ?: base.textColorHex,
                borderColorHex = colorAny("border_color", "borderColor", "stroke_color", "outline_color") ?: base.borderColorHex,
                borderWidthDp = (floatAny("border_width_dp", "borderWidthDp", "stroke_width", "outline_width") ?: base.borderWidthDp).coerceIn(0f, 12f),
                shadowEnabled = boolAny("shadow_enabled", "shadowEnabled") ?: base.shadowEnabled,
                shadowColorHex = colorAny("shadow_color", "shadowColor", "shadow_color_hex") ?: base.shadowColorHex,
                shadowRadius = (floatAny("shadow_radius", "shadowRadius") ?: base.shadowRadius).coerceIn(0f, 16f),
                shadowOffsetX = (floatAny("shadow_offset_x", "shadowOffsetX") ?: base.shadowOffsetX).coerceIn(-2.5f, 2.5f),
                shadowOffsetY = (floatAny("shadow_offset_y", "shadowOffsetY") ?: base.shadowOffsetY).coerceIn(-2.5f, 2.5f),
                labelBgColorHex = colorAny("label_bg_color", "labelBgColor", "background_color", "bg_color") ?: base.labelBgColorHex,
                labelCornerDp = (floatAny("label_corner_dp", "labelCornerDp", "bg_radius") ?: base.labelCornerDp).coerceIn(0f, 24f),
                opacity = (floatAny("opacity", "alpha") ?: base.opacity).coerceIn(0.08f, 1f),
                alignment = alignInt,
                isBold = boolAny("is_bold", "isBold", "bold") ?: base.isBold,
                isItalic = boolAny("is_italic", "isItalic", "italic") ?: base.isItalic,
                isUnderline = boolAny("is_underline", "isUnderline", "underline") ?: base.isUnderline,
                isAllCaps = boolAny("is_all_caps", "isAllCaps", "all_caps", "uppercase") ?: base.isAllCaps,
                letterSpacing = (floatAny("letter_spacing", "letterSpacing", "tracking") ?: base.letterSpacing).coerceIn(-2f, 12f),
                lineHeightMult = (floatAny("line_height_mult", "lineHeightMult", "line_height") ?: base.lineHeightMult).coerceIn(0.8f, 2.2f),
                animIn = if (animInRaw != null && animInRaw in validAnimIn) animInRaw else base.animIn,
                animOut = if (animOutRaw != null && animOutRaw in validAnimOut) animOutRaw else base.animOut,
                gradientEnabled = gradEnabled,
                gradientStartHex = gradStart ?: base.gradientStartHex,
                gradientMidHex = gradMid ?: 0x00000000L,
                gradientEndHex = gradEnd ?: base.gradientEndHex,
                gradientAngleDeg = (floatAny("gradient_angle_deg", "gradientAngleDeg", "gradient_angle") ?: base.gradientAngleDeg).coerceIn(0f, 360f),
                glowEnabled = glowEnabled,
                glowColorHex = glowCol ?: base.glowColorHex,
                glowRadius = (glowRad ?: base.glowRadius).coerceIn(0f, 24f),
                skewX = (floatAny("skew_x", "skewX", "slant") ?: base.skewX).coerceIn(-0.45f, 0.45f),
                customStyleName = styleName
            )
            Result.success(styleName to applied)
        } catch (e: Throwable) {
            Result.failure(IllegalArgumentException("Invalid JSON format: ${e.message ?: "check braces & quotes"}"))
        }
    }

    private fun parseColorHex(raw: String): Long? {
        val s = raw.trim()
        if (s.startsWith("0x", ignoreCase = true)) {
            val hex = s.substring(2)
            val parsed = hex.toLongOrNull(16) ?: return null
            return if (hex.length <= 6) (0xFF000000L or parsed) else (parsed and 0xFFFFFFFFL)
        }
        val withHash = if (s.startsWith("#")) s else if (s.matches(Regex("^[0-9A-Fa-f]{6,8}$"))) "#$s" else return null
        return try {
            Color.parseColor(withHash).toLong() and 0xFFFFFFFFL
        } catch (_: Throwable) {
            null
        }
    }

    fun loadSavedPresets(context: Context): List<SavedTextStylePreset> {
        return try {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PRESETS, null) ?: return emptyList()
            jsonCodec.decodeFromString<List<SavedTextStylePreset>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun savePreset(context: Context, preset: SavedTextStylePreset): List<SavedTextStylePreset> {
        val existing = loadSavedPresets(context).filterNot { it.id == preset.id }
        val updated = (listOf(preset) + existing).take(30)
        persist(context, updated)
        return updated
    }

    fun deletePreset(context: Context, presetId: String): List<SavedTextStylePreset> {
        val updated = loadSavedPresets(context).filterNot { it.id == presetId }
        persist(context, updated)
        return updated
    }

    private fun persist(context: Context, list: List<SavedTextStylePreset>) {
        try {
            val encoded = jsonCodec.encodeToString(list)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PRESETS, encoded)
                .apply()
            com.neurasamu.build.neura_dub.data.PersistentAssetsVault.syncAllToExternalStorageAsync(context)
        } catch (_: Throwable) {}
    }
}


@Serializable
data class SavedTextAnimPreset(
    val id: String,
    val name: String,
    val phase: String = "in", // "in" | "out"
    val json: String
)

data class CustomTextAnimSpec(
    val name: String = "AI Motion",
    val phase: String = "in", // "in" | "out"
    val durationMs: Long = 450L,
    val easing: String = "ease_out",
    val alphaFrom: Float = 0f,
    val alphaTo: Float = 1f,
    val scaleFrom: Float = 0.6f,
    val scaleTo: Float = 1f,
    val offsetXFrom: Float = 0f,
    val offsetXTo: Float = 0f,
    val offsetYFrom: Float = 0.08f,
    val offsetYTo: Float = 0f,
    val rotationFrom: Float = 0f,
    val rotationTo: Float = 0f,
    val typewriter: Boolean = false,
    val shakeAmp: Float = 0f,
    val pulseAmp: Float = 0f,
    val waveFreq: Float = 0f
)

object TextAnimAiJsonEngine {

    private const val PREFS_NAME = "samudub_text_anim_presets_v1"
    private const val KEY_PRESETS = "saved_anim_presets_json"
    private val jsonCodec = Json { ignoreUnknownKeys = true; isLenient = true }
    private val specCache = java.util.concurrent.ConcurrentHashMap<String, CustomTextAnimSpec>()

    val SAMPLE_AI_TEXT_ANIM_PROMPT: String = """
You are a professional kinetic typography motion designer for the SaMuDub video editor.
- 120FPS CAPCUT / ALIGHT MOTION MOTION MANDATE: NEVER generate stiff/linear low-quality text animations! Design silky 120fps kinetic typography with elastic/overshoot/custom curves, smooth settle, micro-rotation/scale inertia, and polished glow/opacity transitions.
Convert the text animation idea or reference I provide at the bottom into ONLY a valid JSON object matching this exact schema (no extra prose, only JSON):

{
  "anim_name": "Elastic Slam",
  "phase": "in | out",
  "duration_ms": 480,
  "easing": "linear | ease_in | ease_out | ease_in_out | bounce | elastic | overshoot",
  "alpha_from": 0.0,
  "alpha_to": 1.0,
  "scale_from": 2.1,
  "scale_to": 1.0,
  "offset_x_from": 0.0,
  "offset_x_to": 0.0,
  "offset_y_from": -0.14,
  "offset_y_to": 0.0,
  "rotation_from": -14.0,
  "rotation_to": 0.0,
  "typewriter": false,
  "shake_amp": 0.015,
  "pulse_amp": 0.0,
  "wave_freq": 0.0
}

Rules:
- offset_x / offset_y are normalized screen fractions (-0.6 to 0.6).
- scale range is 0.1 to 3.0. rotation range is -180 to 180 degrees.
- For "in" animations, values animate from *_from -> *_to at the start of the text clip.
- For "out" animations, values animate from *_from -> *_to at the end of the text clip.
- shake_amp (0..0.06) adds punchy impact tremor; pulse_amp (0..0.35) adds beat bounce; wave_freq (0..6) adds smooth float wave.

--- MY TEXT ANIMATION IDEA / REFERENCE (Edit below) ---
""".trimIndent()

    val STARTER_ANIM_PRESETS: List<Pair<String, String>> = listOf(
        "Elastic Slam" to """{"anim_name":"Elastic Slam","phase":"in","duration_ms":520,"easing":"elastic","alpha_from":0.0,"alpha_to":1.0,"scale_from":2.2,"scale_to":1.0,"offset_y_from":-0.12,"offset_y_to":0.0,"rotation_from":-10,"rotation_to":0,"shake_amp":0.014}""",
        "Whip Spin" to """{"anim_name":"Whip Spin","phase":"in","duration_ms":420,"easing":"overshoot","alpha_from":0.0,"alpha_to":1.0,"scale_from":0.25,"scale_to":1.0,"offset_x_from":-0.38,"offset_x_to":0.0,"rotation_from":-32,"rotation_to":0}""",
        "Bounce Drop" to """{"anim_name":"Bounce Drop","phase":"in","duration_ms":600,"easing":"bounce","alpha_from":0.2,"alpha_to":1.0,"scale_from":0.85,"scale_to":1.0,"offset_y_from":-0.30,"offset_y_to":0.0,"rotation_from":6,"rotation_to":0}""",
        "Zoom Vanish" to """{"anim_name":"Zoom Vanish","phase":"out","duration_ms":380,"easing":"ease_in","alpha_from":1.0,"alpha_to":0.0,"scale_from":1.0,"scale_to":2.1,"rotation_from":0,"rotation_to":12}"""
    )

    fun parseCustomAnimSpec(rawInput: String): Result<CustomTextAnimSpec> {
        if (rawInput.isBlank()) return Result.failure(IllegalArgumentException("Empty animation JSON"))
        specCache[rawInput]?.let { return Result.success(it) }
        return try {
            val cleaned = TextStyleAiJsonEngine.extractJsonBlock(rawInput)
            val root = jsonCodec.parseToJsonElement(cleaned).jsonObject
            val obj = (root["animation"] as? JsonObject) ?: (root["text_animation"] as? JsonObject) ?: root

            fun str(vararg keys: String): String? {
                for (k in keys) {
                    val p = obj[k] as? JsonPrimitive ?: continue
                    val s = p.content.trim()
                    if (s.isNotEmpty() && !s.equals("null", true)) return s
                }
                return null
            }

            fun flt(vararg keys: String): Float? {
                for (k in keys) {
                    val p = obj[k] as? JsonPrimitive ?: continue
                    p.floatOrNull?.let { return it }
                    p.content.trim().toFloatOrNull()?.let { return it }
                }
                return null
            }

            fun bl(vararg keys: String): Boolean? {
                for (k in keys) {
                    val p = obj[k] as? JsonPrimitive ?: continue
                    p.booleanOrNull?.let { return it }
                    val c = p.content.trim().lowercase()
                    if (c == "true" || c == "1") return true
                    if (c == "false" || c == "0") return false
                }
                return null
            }

            val phaseRaw = (str("phase", "type", "direction") ?: "in").lowercase()
            val phase = if (phaseRaw == "out" || phaseRaw == "exit") "out" else "in"
            val spec = CustomTextAnimSpec(
                name = str("anim_name", "animName", "name", "title") ?: "AI Motion",
                phase = phase,
                durationMs = (flt("duration_ms", "durationMs")?.toLong()
                    ?: (flt("duration_sec", "durationSec")?.times(1000f)?.toLong())
                    ?: 450L).coerceIn(120L, 2500L),
                easing = (str("easing", "curve") ?: "ease_out").lowercase(),
                alphaFrom = (flt("alpha_from", "alphaFrom", "opacity_from") ?: if (phase == "in") 0f else 1f).coerceIn(0f, 1f),
                alphaTo = (flt("alpha_to", "alphaTo", "opacity_to") ?: if (phase == "in") 1f else 0f).coerceIn(0f, 1f),
                scaleFrom = (flt("scale_from", "scaleFrom") ?: if (phase == "in") 0.55f else 1f).coerceIn(0.1f, 3.5f),
                scaleTo = (flt("scale_to", "scaleTo") ?: if (phase == "in") 1f else 0.55f).coerceIn(0.1f, 3.5f),
                offsetXFrom = (flt("offset_x_from", "offsetXFrom", "x_from") ?: 0f).coerceIn(-0.8f, 0.8f),
                offsetXTo = (flt("offset_x_to", "offsetXTo", "x_to") ?: 0f).coerceIn(-0.8f, 0.8f),
                offsetYFrom = (flt("offset_y_from", "offsetYFrom", "y_from") ?: 0f).coerceIn(-0.8f, 0.8f),
                offsetYTo = (flt("offset_y_to", "offsetYTo", "y_to") ?: 0f).coerceIn(-0.8f, 0.8f),
                rotationFrom = (flt("rotation_from", "rotationFrom", "rot_from") ?: 0f).coerceIn(-360f, 360f),
                rotationTo = (flt("rotation_to", "rotationTo", "rot_to") ?: 0f).coerceIn(-360f, 360f),
                typewriter = bl("typewriter", "char_reveal") ?: false,
                shakeAmp = (flt("shake_amp", "shakeAmp", "shake") ?: 0f).coerceIn(0f, 0.08f),
                pulseAmp = (flt("pulse_amp", "pulseAmp", "pulse") ?: 0f).coerceIn(0f, 0.45f),
                waveFreq = (flt("wave_freq", "waveFreq", "wave") ?: 0f).coerceIn(0f, 8f)
            )
            if (specCache.size > 48) specCache.clear()
            specCache[rawInput] = spec
            Result.success(spec)
        } catch (e: Throwable) {
            Result.failure(IllegalArgumentException("Invalid Animation JSON: ${e.message ?: "check braces"}"))
        }
    }

    fun applyEasing(tRaw: Float, easing: String): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return when (easing) {
            "linear" -> t
            "ease_in" -> t * t * t
            "ease_in_out" -> if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f
            "overshoot" -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                val u = t - 1f
                1f + c3 * u * u * u + c1 * u * u
            }
            "elastic" -> {
                if (t <= 0f || t >= 1f) t else {
                    val p = 0.35f
                    (Math.pow(2.0, (-10.0 * t)) * kotlin.math.sin((t - p / 4.0) * (2.0 * kotlin.math.PI) / p) + 1.0).toFloat()
                }
            }
            "bounce" -> {
                val n1 = 7.5625f
                val d1 = 2.75f
                when {
                    t < 1f / d1 -> n1 * t * t
                    t < 2f / d1 -> { val u = t - 1.5f / d1; n1 * u * u + 0.75f }
                    t < 2.5f / d1 -> { val u = t - 2.25f / d1; n1 * u * u + 0.9375f }
                    else -> { val u = t - 2.625f / d1; n1 * u * u + 0.984375f }
                }
            }
            else -> 1f - (1f - t) * (1f - t) * (1f - t) // ease_out
        }
    }

    fun loadSavedAnimPresets(context: Context): List<SavedTextAnimPreset> {
        return try {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PRESETS, null) ?: return emptyList()
            jsonCodec.decodeFromString<List<SavedTextAnimPreset>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveAnimPreset(context: Context, preset: SavedTextAnimPreset): List<SavedTextAnimPreset> {
        val existing = loadSavedAnimPresets(context).filterNot { it.id == preset.id }
        val updated = (listOf(preset) + existing).take(30)
        persist(context, updated)
        return updated
    }

    fun deleteAnimPreset(context: Context, presetId: String): List<SavedTextAnimPreset> {
        val updated = loadSavedAnimPresets(context).filterNot { it.id == presetId }
        persist(context, updated)
        return updated
    }

    private fun persist(context: Context, list: List<SavedTextAnimPreset>) {
        try {
            val encoded = jsonCodec.encodeToString(list)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PRESETS, encoded)
                .apply()
            com.neurasamu.build.neura_dub.data.PersistentAssetsVault.syncAllToExternalStorageAsync(context)
        } catch (_: Throwable) {}
    }
}
