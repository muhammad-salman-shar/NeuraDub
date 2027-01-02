package com.neurasamu.build.neura_dub.media

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import java.util.UUID

/**
 * Custom AI & User Programmable Clip Transitions (Build 14B).
 * Supports 3D camera motion (zoom, whip-pan, spin, tilt_x, rotate_y), custom easing / cubic-bezier,
 * and GPU shader peaks (motion blur, radial blur, defocus, RGB split, glitch, flash, invert,
 * light leaks, luma fade, bloom, ripple, shake) — rendered 1:1 in both Live Preview & 60fps Export.
 */
@Serializable
data class CustomClipTransitionSpec(
    val id: String = "custom_${UUID.randomUUID().toString().take(8)}",
    val name: String = "Custom Transition",
    val durationMs: Long = 400L,
    val intensity: Float = 0.9f,
    val easing: String = "ease_in_out",
    val cubicBezier: List<Float> = emptyList(),
    // Motion & 3D Camera deltas at cut peak
    val zoomPeak: Float = 0f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val tiltXDeg: Float = 0f,
    val rotateYDeg: Float = 0f,
    val shakeAmp: Float = 0f,
    // Shader FX peaks at cut seam
    val motionBlur: Float = 0f,
    val radialBlur: Float = 0f,
    val defocus: Float = 0f,
    val rgbSplit: Float = 0f,
    val glitch: Float = 0f,
    val flashAlpha: Float = 0f,
    val flashColorHex: Long = 0xFFFFFFFFL,
    val invertFlash: Float = 0f,
    val lightLeak: Float = 0f,
    val redLightLeak: Float = 0f,
    val lumaFade: Float = 0f,
    val bloom: Float = 0f,
    val ripple: Float = 0f
)

object CustomTransitionEngine {
    private const val PREFS_NAME = "neuradub_custom_transitions_v1"
    private const val KEY_LIST_JSON = "custom_transitions_list_json"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Volatile
    private var memoryCache: List<CustomClipTransitionSpec> = emptyList()

    fun loadAll(context: Context): List<CustomClipTransitionSpec> {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_LIST_JSON, null).orEmpty()
            val list = if (raw.isBlank()) emptyList() else json.decodeFromString<List<CustomClipTransitionSpec>>(raw)
            memoryCache = list
            list
        } catch (_: Exception) {
            memoryCache
        }
    }

    fun saveCustomTransition(context: Context, spec: CustomClipTransitionSpec): List<CustomClipTransitionSpec> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == spec.id }
        if (idx >= 0) current[idx] = spec else current.add(0, spec)
        val trimmed = current.take(40)
        memoryCache = trimmed
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_LIST_JSON, json.encodeToString(trimmed)).apply()
        } catch (_: Exception) {}
        return trimmed
    }

    fun deleteCustomTransition(context: Context, id: String): List<CustomClipTransitionSpec> {
        val updated = loadAll(context).filterNot { it.id == id }
        memoryCache = updated
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_LIST_JSON, json.encodeToString(updated)).apply()
        } catch (_: Exception) {}
        return updated
    }

    fun encodeSpec(spec: CustomClipTransitionSpec): String {
        return try {
            json.encodeToString(spec)
        } catch (_: Exception) {
            ""
        }
    }

    fun decodeSpec(rawJson: String): CustomClipTransitionSpec? {
        if (rawJson.isBlank()) return null
        return try {
            json.decodeFromString<CustomClipTransitionSpec>(rawJson)
        } catch (_: Exception) {
            parseFromRawJson(rawJson).getOrNull()
        }
    }

    fun getSavedJsonByType(context: Context, type: String): String {
        if (!type.startsWith("custom:")) return ""
        val id = type.removePrefix("custom:").trim()
        val found = loadAll(context).firstOrNull { it.id == id } ?: return ""
        return encodeSpec(found)
    }

    fun resolveForEval(type: String, embeddedJson: String): CustomClipTransitionSpec? {
        if (embeddedJson.isNotBlank()) {
            decodeSpec(embeddedJson)?.let { return it }
        }
        if (type.startsWith("custom:")) {
            val id = type.removePrefix("custom:").trim()
            memoryCache.firstOrNull { it.id == id }?.let { return it }
        }
        return null
    }

    fun parseFromRawJson(rawInput: String): Result<CustomClipTransitionSpec> {
        val cleaned = extractJsonObject(rawInput)
            ?: return Result.failure(IllegalArgumentException("No valid JSON object found"))
        return try {
            val el = json.parseToJsonElement(cleaned)
            val obj = el as? JsonObject
                ?: return Result.failure(IllegalArgumentException("Root JSON must be an object"))
            val nested = (obj["custom_transition"] as? JsonObject)
                ?: (obj["customTransition"] as? JsonObject)
                ?: (obj["transition"] as? JsonObject)
                ?: obj
            Result.success(parseFromJsonObject(nested))
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid JSON: ${e.message ?: "parse error"}"))
        }
    }

    fun parseFromJsonObject(o: JsonObject): CustomClipTransitionSpec {
        fun str(vararg keys: String): String? {
            for (k in keys) {
                val v = (o[k] as? JsonPrimitive)?.content?.trim()
                if (!v.isNullOrEmpty()) return v
            }
            return null
        }
        fun flt(vararg keys: String): Float? {
            for (k in keys) {
                val v = (o[k] as? JsonPrimitive)?.floatOrNull
                if (v != null) return v
            }
            return null
        }
        fun lng(vararg keys: String): Long? {
            for (k in keys) {
                val v = (o[k] as? JsonPrimitive)?.longOrNull
                if (v != null) return v
            }
            return null
        }
        fun norm01(v: Float?): Float {
            val raw = v ?: return 0f
            return if (raw > 1.5f) (raw / 100f).coerceIn(0f, 1f) else raw.coerceIn(0f, 1f)
        }
        fun parseHexColor(raw: String?): Long {
            val s = raw?.trim()?.removePrefix("#")?.removePrefix("0x")?.removePrefix("0X") ?: return 0xFFFFFFFFL
            return try {
                when (s.length) {
                    6 -> (0xFF000000L or s.toLong(16))
                    8 -> s.toLong(16)
                    else -> 0xFFFFFFFFL
                }
            } catch (_: Exception) {
                0xFFFFFFFFL
            }
        }
        val bez = (o["cubic_bezier"] as? JsonArray ?: o["cubicBezier"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.floatOrNull }
            ?.take(4)
            ?.takeIf { it.size == 4 }
            .orEmpty()

        val rawId = str("id")?.lowercase(Locale.US)?.replace(Regex("[^a-z0-9_-]"), "_")
            ?.take(36)?.ifBlank { null }
            ?: "tr_${UUID.randomUUID().toString().take(8)}"
        val rawName = str("name", "title", "label")?.take(28) ?: "AI Transition"
        val dur = (lng("duration_ms", "durationMs") ?: 400L).coerceIn(120L, 1500L)
        val rawInt = flt("intensity", "strength") ?: 0.92f
        val safeInt = if (rawInt > 1.5f) (rawInt / 100f).coerceIn(0.1f, 1f) else rawInt.coerceIn(0.1f, 1f)

        return CustomClipTransitionSpec(
            id = rawId,
            name = rawName,
            durationMs = dur,
            intensity = safeInt,
            easing = (str("easing", "curve") ?: "ease_in_out").lowercase(Locale.US),
            cubicBezier = bez,
            zoomPeak = (flt("zoom_peak", "zoomPeak", "zoom", "scale_peak") ?: 0f).coerceIn(-0.6f, 2.5f),
            panX = (flt("pan_x", "panX", "whip_x", "slide_x") ?: 0f).coerceIn(-1.2f, 1.2f),
            panY = (flt("pan_y", "panY", "whip_y", "slide_y") ?: 0f).coerceIn(-1.2f, 1.2f),
            rotationDeg = (flt("rotation_deg", "rotationDeg", "spin_deg", "rotation") ?: 0f).coerceIn(-360f, 360f),
            tiltXDeg = (flt("tilt_x_deg", "tiltXDeg", "rotate_x", "tilt") ?: 0f).coerceIn(-75f, 75f),
            rotateYDeg = (flt("rotate_y_deg", "rotateYDeg", "rotate_y", "flip_y_deg") ?: 0f).coerceIn(-75f, 75f),
            shakeAmp = norm01(flt("shake_amp", "shakeAmp", "shake")),
            motionBlur = norm01(flt("motion_blur", "motionBlur")),
            radialBlur = norm01(flt("radial_blur", "radialBlur", "zoom_blur")),
            defocus = norm01(flt("defocus", "blur", "focus_blur")),
            rgbSplit = norm01(flt("rgb_split", "rgbSplit", "chromatic_aberration")),
            glitch = norm01(flt("glitch")),
            flashAlpha = norm01(flt("flash_alpha", "flashAlpha", "flash")),
            flashColorHex = parseHexColor(str("flash_color", "flashColor", "color")),
            invertFlash = norm01(flt("invert_flash", "invertFlash", "invert")),
            lightLeak = norm01(flt("light_leak", "lightLeak")),
            redLightLeak = norm01(flt("red_light_leak", "redLightLeak")),
            lumaFade = norm01(flt("luma_fade", "lumaFade", "fade_black")),
            bloom = norm01(flt("bloom", "glow")),
            ripple = norm01(flt("ripple", "wave"))
        )
    }

    fun hasInlineCustomKeys(o: JsonObject): Boolean {
        val keys = setOf(
            "zoom_peak", "zoomPeak", "pan_x", "panX", "pan_y", "panY",
            "rotation_deg", "rotationDeg", "spin_deg", "tilt_x_deg", "rotate_x",
            "rotate_y_deg", "rotate_y", "shake_amp", "motion_blur", "radial_blur",
            "rgb_split", "flash_alpha", "flash_color", "invert_flash", "bloom", "ripple"
        )
        return o.keys.any { it in keys }
    }

    private fun extractJsonObject(raw: String): String? {
        val s = raw.indexOf('{')
        val e = raw.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return raw.substring(s, e + 1)
    }

    fun buildAiPromptTemplate(): String = """
Create a custom NeuraDub Clip Transition JSON matching my transition idea below.
- 120FPS CAPCUT / ALIGHT MOTION TRANSITION MANDATE: NEVER output stiff linear cuts or low-quality transitions! Craft fluid 120fps velocity-curved transitions with sculpted `cubic_bezier` easing (e.g. `[0.12, 0.96, 0.18, 1.0]`), directional `motion_blur`/`radial_blur`, subtle `rgb_split`/`bloom`/`light_leak`, and multi-axis zoom/pan/3D-tilt inertia.
Rules:
- Output ONLY one raw JSON object (no markdown fences or extra text).
- Set "name" to a short, fitting title (2-4 words, max 28 chars) that matches the exact transition you design (NEVER copy a placeholder name).
- Tune only the parameters needed for the requested transition; set unused effects to 0.0.
Schema (replace example ranges with values crafted for my idea):
{
  "name": "<SHORT NAME MATCHING YOUR TRANSITION>",
  "duration_ms": 380,
  "intensity": 0.92,
  "easing": "ease_in_out",
  "cubic_bezier": [0.22, 1.0, 0.36, 1.0],
  "zoom_peak": 0.0,
  "pan_x": 0.0,
  "pan_y": 0.0,
  "rotation_deg": 0.0,
  "tilt_x_deg": 0.0,
  "rotate_y_deg": 0.0,
  "shake_amp": 0.0,
  "motion_blur": 0.0,
  "radial_blur": 0.0,
  "defocus": 0.0,
  "rgb_split": 0.0,
  "glitch": 0.0,
  "flash_alpha": 0.0,
  "flash_color": "#FFFFFF",
  "invert_flash": 0.0,
  "light_leak": 0.0,
  "red_light_leak": 0.0,
  "luma_fade": 0.0,
  "bloom": 0.0,
  "ripple": 0.0
}
Describe the transition style I want: [TYPE YOUR TRANSITION IDEA HERE]
""".trimIndent()
}
