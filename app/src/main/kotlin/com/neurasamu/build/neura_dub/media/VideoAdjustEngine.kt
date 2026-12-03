package com.neurasamu.build.neura_dub.media

import android.graphics.ColorMatrix
import com.neurasamu.build.neura_dub.model.EditSnapshot
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class VideoFilterPreset(
    val id: String,
    val label: String,
    val previewColorHex: Long,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val warmth: Float = 0f,
    val saturation: Float = 0f,
    val highlight: Float = 0f,
    val shadow: Float = 0f,
    val vignette: Float = 0f,
    val sharpness: Float = 0f
)

data class ResolvedAdjustParams(
    val brightness: Float,
    val contrast: Float,
    val warmth: Float,
    val saturation: Float,
    val highlight: Float,
    val shadow: Float,
    val vignette: Float,
    val sharpness: Float,
    val hslH: FloatArray,
    val hslS: FloatArray,
    val hslL: FloatArray
) {
    fun isNeutral(): Boolean {
        if (abs(brightness) > 0.002f) return false
        if (abs(contrast - 1f) > 0.002f) return false
        if (abs(warmth) > 0.002f) return false
        if (abs(saturation - 1f) > 0.002f) return false
        if (abs(highlight) > 0.002f) return false
        if (abs(shadow) > 0.002f) return false
        if (vignette > 0.002f) return false
        if (sharpness > 0.002f) return false
        for (i in 0 until 8) {
            if (abs(hslH[i]) > 0.002f || abs(hslS[i]) > 0.002f || abs(hslL[i]) > 0.002f) return false
        }
        return true
    }
}

object VideoAdjustEngine {

    val HSL_CHANNEL_COLORS: List<Long> = listOf(
        0xFFE53935, // Red
        0xFFFB8C00, // Orange
        0xFFFDD835, // Yellow
        0xFF43A047, // Green
        0xFF00ACC1, // Cyan
        0xFF1E88E5, // Blue
        0xFF8E24AA, // Purple
        0xFFD81B60  // Magenta
    )

    val FILTER_PRESETS: List<VideoFilterPreset> = listOf(
        VideoFilterPreset("original", "Original", 0xFF3A3A3A),
        VideoFilterPreset("vivid", "Vivid", 0xFFE94E77, brightness = 0.03f, contrast = 0.22f, saturation = 0.38f, sharpness = 0.22f),
        VideoFilterPreset("anime", "Anime", 0xFF00BCD4, brightness = 0.04f, contrast = 0.26f, saturation = 0.45f, highlight = 0.12f, sharpness = 0.35f),
        VideoFilterPreset("cinematic", "Cinema", 0xFF2E5C6E, contrast = 0.24f, warmth = -0.18f, saturation = -0.14f, shadow = -0.18f, vignette = 0.32f),
        VideoFilterPreset("warm", "Warm", 0xFFD9822B, brightness = 0.03f, contrast = 0.10f, warmth = 0.42f, saturation = 0.14f),
        VideoFilterPreset("cool", "Cool", 0xFF3B82F6, contrast = 0.12f, warmth = -0.45f, saturation = 0.08f, highlight = 0.08f),
        VideoFilterPreset("moody", "Moody", 0xFF4B5563, brightness = -0.06f, contrast = 0.28f, warmth = -0.12f, saturation = -0.28f, shadow = -0.24f, vignette = 0.40f),
        VideoFilterPreset("golden", "Golden", 0xFFEAB308, brightness = 0.04f, contrast = 0.14f, warmth = 0.55f, highlight = 0.20f, vignette = 0.18f),
        VideoFilterPreset("noir", "Noir", 0xFF262626, contrast = 0.35f, saturation = -1.0f, shadow = -0.18f, vignette = 0.35f)
    )

    fun resolve(state: EditSnapshot): ResolvedAdjustParams {
        val preset = FILTER_PRESETS.firstOrNull { it.id == state.filterPresetId } ?: FILTER_PRESETS.first()
        val str = if (preset.id == "original") 0f else state.filterStrength.coerceIn(0f, 1f)

        val hArr = FloatArray(8) { i -> (state.hslHue.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }
        val sArr = FloatArray(8) { i -> (state.hslSat.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }
        val lArr = FloatArray(8) { i -> (state.hslLum.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }

        return ResolvedAdjustParams(
            brightness = (state.brightness + preset.brightness * str).coerceIn(-0.6f, 0.6f),
            contrast = (state.contrast + preset.contrast * str).coerceIn(0.35f, 2.2f),
            warmth = (state.warmth + preset.warmth * str).coerceIn(-1f, 1f),
            saturation = (state.saturation + preset.saturation * str).coerceIn(0f, 2.4f),
            highlight = (state.highlight + preset.highlight * str).coerceIn(-1f, 1f),
            shadow = (state.shadow + preset.shadow * str).coerceIn(-1f, 1f),
            vignette = (state.vignette + preset.vignette * str).coerceIn(0f, 1f),
            sharpness = (state.sharpness + preset.sharpness * str).coerceIn(0f, 1f),
            hslH = hArr,
            hslS = sArr,
            hslL = lArr
        )
    }

    /**
     * Fallback ColorMatrix for Android 12 (API 31-32) when AGSL RuntimeShader (API 33+) is unavailable.
     */
    fun buildFallbackColorMatrix(p: ResolvedAdjustParams): ColorMatrix {
        val cm = ColorMatrix()
        val avgHslS = p.hslS.average().toFloat()
        val avgHslL = p.hslL.average().toFloat()
        val avgHslH = p.hslH.average().toFloat()

        val effSat = (p.saturation + avgHslS * 0.65f).coerceIn(0f, 2.5f)
        cm.setSaturation(effSat)

        if (abs(avgHslH) > 0.01f) {
            val angle = avgHslH * 0.78f
            val c = cos(angle.toDouble()).toFloat()
            val s = sin(angle.toDouble()).toFloat()
            val hueM = ColorMatrix(
                floatArrayOf(
                    0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                    0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                    0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            cm.postConcat(hueM)
        }

        val c = (p.contrast + p.sharpness * 0.18f + (p.highlight - p.shadow) * 0.15f).coerceIn(0.35f, 2.3f)
        val b = (p.brightness * 1.15f + (p.shadow * 0.16f) + (p.highlight * 0.12f) + avgHslL * 0.22f) * 255f
        val rGain = (1f + p.warmth * 0.22f).coerceIn(0.65f, 1.35f)
        val gGain = (1f + p.warmth * 0.04f).coerceIn(0.85f, 1.15f)
        val bGain = (1f - p.warmth * 0.22f).coerceIn(0.65f, 1.35f)
        val tBase = (-0.5f * c + 0.5f) * 255f + b

        val toneM = ColorMatrix(
            floatArrayOf(
                c * rGain, 0f, 0f, 0f, tBase + p.warmth * 16f,
                0f, c * gGain, 0f, 0f, tBase,
                0f, 0f, c * bGain, 0f, tBase - p.warmth * 16f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(toneM)
        return cm
    }

    /**
     * Android 13+ (API 33+) real-time AGSL RuntimeShader matching OpenGL ES 2.0 export 1:1.
     */
    const val AGSL_ADJUST_SHADER: String = """
        uniform shader content;
        uniform float2 uResolution;
        uniform float uBrightness;
        uniform float uContrast;
        uniform float uWarmth;
        uniform float uSaturation;
        uniform float uHighlight;
        uniform float uShadow;
        uniform float uVignette;
        uniform float uSharpen;
        uniform float4 uHslH0;
        uniform float4 uHslH1;
        uniform float4 uHslS0;
        uniform float4 uHslS1;
        uniform float4 uHslL0;
        uniform float4 uHslL1;

        float3 rgbToHsv(float3 c) {
            float4 K = float4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
            float4 p = mix(float4(c.bg, K.wz), float4(c.gb, K.xy), step(c.b, c.g));
            float4 q = mix(float4(p.xyw, c.r), float4(c.r, p.yzx), step(p.x, c.r));
            float d = q.x - min(q.w, q.y);
            float e = 1.0e-5;
            return float3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
        }

        float3 hsvToRgb(float3 c) {
            float4 K = float4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
            float3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
            return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
        }

        float hueWeight(float h, float center, float width) {
            float d = abs(h - center);
            d = min(d, 1.0 - d);
            return clamp(1.0 - d / width, 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
            half4 src = content.eval(fragCoord);
            float3 rgb = float3(src.rgb);

            // 1. Sharpen (5-tap unsharp mask)
            if (uSharpen > 0.005) {
                float3 blur = (
                    float3(content.eval(fragCoord + float2(1.4, 0.0)).rgb) +
                    float3(content.eval(fragCoord - float2(1.4, 0.0)).rgb) +
                    float3(content.eval(fragCoord + float2(0.0, 1.4)).rgb) +
                    float3(content.eval(fragCoord - float2(0.0, 1.4)).rgb)
                ) * 0.25;
                rgb = clamp(rgb + (rgb - blur) * (uSharpen * 2.5), 0.0, 1.0);
            }

            // 2. Lightness & Contrast
            rgb = (rgb - 0.5) * uContrast + 0.5 + float3(uBrightness * 1.15);
            rgb = clamp(rgb, 0.0, 1.0);

            // 3. Highlight & Shadow
            float luma0 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            if (abs(uHighlight) > 0.005) {
                float hiMask = smoothstep(0.42, 0.98, luma0);
                rgb += (rgb * 0.55 + 0.24) * (uHighlight * hiMask);
            }
            if (abs(uShadow) > 0.005) {
                float shMask = 1.0 - smoothstep(0.02, 0.58, luma0);
                if (uShadow > 0.0) {
                    rgb += float3(uShadow * 0.36 * shMask);
                } else {
                    rgb *= (1.0 + uShadow * 0.72 * shMask);
                }
            }
            rgb = clamp(rgb, 0.0, 1.0);

            // 4. Warmth
            if (abs(uWarmth) > 0.005) {
                rgb.r += uWarmth * 0.22;
                rgb.g += uWarmth * 0.05;
                rgb.b -= uWarmth * 0.24;
                rgb = clamp(rgb, 0.0, 1.0);
            }

            // 5. Saturation
            float luma1 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            rgb = clamp(mix(float3(luma1), rgb, uSaturation), 0.0, 1.0);

            // 6. 8-Channel Selective HSL
            float3 hsv = rgbToHsv(rgb);
            float satGate = smoothstep(0.03, 0.16, hsv.y);
            if (satGate > 0.001) {
                float w0 = hueWeight(hsv.x, 0.000, 0.085);
                float w1 = hueWeight(hsv.x, 0.083, 0.085);
                float w2 = hueWeight(hsv.x, 0.167, 0.110);
                float w3 = hueWeight(hsv.x, 0.333, 0.145);
                float w4 = hueWeight(hsv.x, 0.500, 0.130);
                float w5 = hueWeight(hsv.x, 0.667, 0.120);
                float w6 = hueWeight(hsv.x, 0.778, 0.110);
                float w7 = hueWeight(hsv.x, 0.889, 0.110);

                float dH = w0 * uHslH0.x + w1 * uHslH0.y + w2 * uHslH0.z + w3 * uHslH0.w +
                           w4 * uHslH1.x + w5 * uHslH1.y + w6 * uHslH1.z + w7 * uHslH1.w;
                float dS = w0 * uHslS0.x + w1 * uHslS0.y + w2 * uHslS0.z + w3 * uHslS0.w +
                           w4 * uHslS1.x + w5 * uHslS1.y + w6 * uHslS1.z + w7 * uHslS1.w;
                float dL = w0 * uHslL0.x + w1 * uHslL0.y + w2 * uHslL0.z + w3 * uHslL0.w +
                           w4 * uHslL1.x + w5 * uHslL1.y + w6 * uHslL1.z + w7 * uHslL1.w;

                hsv.x = fract(hsv.x + dH * 0.14 * satGate);
                hsv.y = clamp(hsv.y * (1.0 + dS * 0.95 * satGate), 0.0, 1.0);
                hsv.z = clamp(hsv.z + dL * 0.42 * satGate, 0.0, 1.0);
                rgb = hsvToRgb(hsv);
            }

            // 7. Vignette
            if (uVignette > 0.005) {
                float2 uv = fragCoord / max(uResolution, float2(1.0));
                float dist = distance(uv, float2(0.5, 0.5)) * 1.4142;
                float vig = smoothstep(0.32, 1.12, dist);
                rgb *= (1.0 - vig * uVignette * 0.90);
            }

            return half4(half3(clamp(rgb, 0.0, 1.0)), src.a);
        }
    """
}
