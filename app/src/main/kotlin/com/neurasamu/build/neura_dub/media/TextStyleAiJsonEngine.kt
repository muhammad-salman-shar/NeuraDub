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
        } catch (_: Throwable) {}
    }
}
