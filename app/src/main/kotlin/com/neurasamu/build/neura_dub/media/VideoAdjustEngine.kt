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
    val hslL: FloatArray,
    val curveMaster: FloatArray = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveRed: FloatArray = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveGreen: FloatArray = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val curveBlue: FloatArray = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val hasCurves: Boolean = false,
    val lutPath: String? = null,
    val lutStrength: Float = 0f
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
        if (hasCurves) return false
        if (!lutPath.isNullOrBlank() && lutStrength > 0.005f) return false
        for (i in 0 until 8) {
            if (abs(hslH[i]) > 0.002f || abs(hslS[i]) > 0.002f || abs(hslL[i]) > 0.002f) return false
        }
        return true
    }
}

object VideoAdjustEngine {

    val DEFAULT_CURVE: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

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

    val HSL_CHANNEL_NAMES: List<String> = listOf(
        "Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Magenta"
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

    private fun toCurveArray(src: List<Float>): FloatArray = FloatArray(5) { i ->
        (src.getOrNull(i) ?: DEFAULT_CURVE[i]).coerceIn(0f, 1f)
    }

    fun isCurveModified(curve: FloatArray): Boolean {
        for (i in 0 until 5) {
            if (abs(curve[i] - DEFAULT_CURVE[i]) > 0.004f) return true
        }
        return false
    }

    fun isCurveListModified(curve: List<Float>): Boolean {
        for (i in 0 until 5) {
            if (abs((curve.getOrNull(i) ?: DEFAULT_CURVE[i]) - DEFAULT_CURVE[i]) > 0.004f) return true
        }
        return false
    }

    fun resolve(state: EditSnapshot): ResolvedAdjustParams = resolveAtTime(state, -1L)

    fun resolveAtTime(state: EditSnapshot, timeMs: Long): ResolvedAdjustParams {
        val preset = FILTER_PRESETS.firstOrNull { it.id == state.filterPresetId } ?: FILTER_PRESETS.first()
        val str = if (preset.id == "original") 0f else state.filterStrength.coerceIn(0f, 1f)

        var brightness = state.brightness + preset.brightness * str
        var contrast = state.contrast + preset.contrast * str
        var warmth = state.warmth + preset.warmth * str
        var saturation = state.saturation + preset.saturation * str
        var highlight = state.highlight + preset.highlight * str
        var shadow = state.shadow + preset.shadow * str
        var vignette = state.vignette + preset.vignette * str
        var sharpness = state.sharpness + preset.sharpness * str

        val hArr = FloatArray(8) { i -> (state.hslHue.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }
        val sArr = FloatArray(8) { i -> (state.hslSat.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }
        val lArr = FloatArray(8) { i -> (state.hslLum.getOrNull(i) ?: 0f).coerceIn(-1f, 1f) }

        val cM = toCurveArray(state.curveMaster)
        val cR = toCurveArray(state.curveRed)
        val cG = toCurveArray(state.curveGreen)
        val cB = toCurveArray(state.curveBlue)

        var activeLutPath: String? = state.lutPath?.takeIf { it.isNotBlank() }
        var activeLutStrength: Float = if (activeLutPath != null) state.lutStrength.coerceIn(0f, 1f) else 0f

        if (timeMs >= 0L) {
            val layers = state.activeEffectsPlan?.adjustmentLayers.orEmpty()
            for (al in layers) {
                if (timeMs in al.startMs..(al.startMs + al.durationMs)) {
                    val op = al.opacity.coerceIn(0f, 1f)
                    if (op <= 0.005f) continue

                    if (al.filterPresetId != "original") {
                        val lp = FILTER_PRESETS.firstOrNull { it.id == al.filterPresetId }
                        if (lp != null) {
                            val lStr = al.filterStrength.coerceIn(0f, 1f) * op
                            brightness += lp.brightness * lStr
                            contrast += lp.contrast * lStr
                            warmth += lp.warmth * lStr
                            saturation += lp.saturation * lStr
                            highlight += lp.highlight * lStr
                            shadow += lp.shadow * lStr
                            vignette += lp.vignette * lStr
                            sharpness += lp.sharpness * lStr
                        }
                    }

                    for (i in 0 until 8) {
                        hArr[i] = (hArr[i] + (al.hslHue.getOrNull(i) ?: 0f) * op).coerceIn(-1f, 1f)
                        sArr[i] = (sArr[i] + (al.hslSat.getOrNull(i) ?: 0f) * op).coerceIn(-1f, 1f)
                        lArr[i] = (lArr[i] + (al.hslLum.getOrNull(i) ?: 0f) * op).coerceIn(-1f, 1f)
                    }

                    for (i in 0 until 5) {
                        val base = DEFAULT_CURVE[i]
                        cM[i] = (cM[i] + ((al.curveMaster.getOrNull(i) ?: base) - base) * op).coerceIn(0f, 1f)
                        cR[i] = (cR[i] + ((al.curveRed.getOrNull(i) ?: base) - base) * op).coerceIn(0f, 1f)
                        cG[i] = (cG[i] + ((al.curveGreen.getOrNull(i) ?: base) - base) * op).coerceIn(0f, 1f)
                        cB[i] = (cB[i] + ((al.curveBlue.getOrNull(i) ?: base) - base) * op).coerceIn(0f, 1f)
                    }

                    if (!al.lutPath.isNullOrBlank() && al.lutStrength > 0.005f) {
                        activeLutPath = al.lutPath
                        activeLutStrength = (al.lutStrength * op).coerceIn(0f, 1f)
                    }
                }
            }
        }

        val hasCurves = isCurveModified(cM) || isCurveModified(cR) || isCurveModified(cG) || isCurveModified(cB)

        return ResolvedAdjustParams(
            brightness = brightness.coerceIn(-0.6f, 0.6f),
            contrast = contrast.coerceIn(0.35f, 2.2f),
            warmth = warmth.coerceIn(-1f, 1f),
            saturation = saturation.coerceIn(0f, 2.4f),
            highlight = highlight.coerceIn(-1f, 1f),
            shadow = shadow.coerceIn(-1f, 1f),
            vignette = vignette.coerceIn(0f, 1f),
            sharpness = sharpness.coerceIn(0f, 1f),
            hslH = hArr,
            hslS = sArr,
            hslL = lArr,
            curveMaster = cM,
            curveRed = cR,
            curveGreen = cG,
            curveBlue = cB,
            hasCurves = hasCurves,
            lutPath = activeLutPath,
            lutStrength = activeLutStrength
        )
    }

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

        val curveMidDelta = (p.curveMaster[2] - 0.5f) * 0.8f
        val c = (p.contrast + p.sharpness * 0.18f + (p.highlight - p.shadow) * 0.15f).coerceIn(0.35f, 2.3f)
        val b = (p.brightness * 1.15f + curveMidDelta + (p.shadow * 0.16f) + (p.highlight * 0.12f) + avgHslL * 0.22f) * 255f
        val rGain = (1f + p.warmth * 0.22f + (p.curveRed[2] - 0.5f) * 0.45f).coerceIn(0.55f, 1.45f)
        val gGain = (1f + p.warmth * 0.04f + (p.curveGreen[2] - 0.5f) * 0.45f).coerceIn(0.55f, 1.45f)
        val bGain = (1f - p.warmth * 0.22f + (p.curveBlue[2] - 0.5f) * 0.45f).coerceIn(0.55f, 1.45f)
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

    const val AGSL_ADJUST_SHADER: String = """
        uniform shader content;
        uniform shader uLutTex;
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
        uniform float uCurvesEnabled;
        uniform float4 uCurveM;
        uniform float4 uCurveR;
        uniform float4 uCurveG;
        uniform float4 uCurveB;
        uniform float4 uCurveEnd;
        uniform float uLutSize;
        uniform float uLutStrength;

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

        float evalCurve5(float x, float4 c03, float c4) {
            float cx = clamp(x, 0.0, 1.0) * 4.0;
            float t = fract(cx);
            float t2 = t * t;
            float t3 = t2 * t;
            float y0 = c03.x;
            float y1 = c03.y;
            float y2 = c03.z;
            float y3 = c03.w;
            float y4 = c4;
            float p0; float p1; float m0; float m1;
            if (cx < 1.0) {
                p0 = y0; p1 = y1;
                m0 = (y1 - y0);
                m1 = 0.5 * (y2 - y0);
            } else if (cx < 2.0) {
                p0 = y1; p1 = y2;
                m0 = 0.5 * (y2 - y0);
                m1 = 0.5 * (y3 - y1);
            } else if (cx < 3.0) {
                p0 = y2; p1 = y3;
                m0 = 0.5 * (y3 - y1);
                m1 = 0.5 * (y4 - y2);
            } else {
                p0 = y3; p1 = y4;
                m0 = 0.5 * (y4 - y2);
                m1 = (y4 - y3);
            }
            float h00 = 2.0 * t3 - 3.0 * t2 + 1.0;
            float h10 = t3 - 2.0 * t2 + t;
            float h01 = -2.0 * t3 + 3.0 * t2;
            float h11 = t3 - t2;
            return clamp(h00 * p0 + h10 * m0 + h01 * p1 + h11 * m1, 0.0, 1.0);
        }

        float3 softRollOff(float3 c, float boostAmt) {
            float3 safe = max(c, float3(0.0));
            if (boostAmt <= 0.005) {
                return clamp(safe, 0.0, 1.0);
            }
            float knee = 0.85;
            float3 over = max(safe - float3(knee), float3(0.0));
            float3 rolled = float3(knee) + 0.15 * (over / (over + float3(0.15)));
            float3 comp = min(safe, float3(knee)) + (rolled - float3(knee));
            return clamp(mix(clamp(safe, 0.0, 1.0), comp, clamp(boostAmt * 1.8, 0.0, 1.0)), 0.0, 1.0);
        }

        float3 sampleLut3D(float3 rgb, float n) {
            float maxIdx = n - 1.0;
            float3 sc = clamp(rgb, 0.0, 1.0) * maxIdx;
            float r0 = floor(sc.r); float r1 = min(r0 + 1.0, maxIdx); float fr = sc.r - r0;
            float g0 = floor(sc.g); float g1 = min(g0 + 1.0, maxIdx); float fg = sc.g - g0;
            float b0 = floor(sc.b); float b1 = min(b0 + 1.0, maxIdx); float fb = sc.b - b0;

            float3 c000 = float3(uLutTex.eval(float2(b0 * n + r0 + 0.5, g0 + 0.5)).rgb);
            float3 c100 = float3(uLutTex.eval(float2(b0 * n + r1 + 0.5, g0 + 0.5)).rgb);
            float3 c010 = float3(uLutTex.eval(float2(b0 * n + r0 + 0.5, g1 + 0.5)).rgb);
            float3 c110 = float3(uLutTex.eval(float2(b0 * n + r1 + 0.5, g1 + 0.5)).rgb);
            float3 c001 = float3(uLutTex.eval(float2(b1 * n + r0 + 0.5, g0 + 0.5)).rgb);
            float3 c101 = float3(uLutTex.eval(float2(b1 * n + r1 + 0.5, g0 + 0.5)).rgb);
            float3 c011 = float3(uLutTex.eval(float2(b1 * n + r0 + 0.5, g1 + 0.5)).rgb);
            float3 c111 = float3(uLutTex.eval(float2(b1 * n + r1 + 0.5, g1 + 0.5)).rgb);

            float3 c00 = mix(c000, c100, fr);
            float3 c10 = mix(c010, c110, fr);
            float3 c01 = mix(c001, c101, fr);
            float3 c11 = mix(c011, c111, fr);
            return mix(mix(c00, c10, fg), mix(c01, c11, fg), fb);
        }

        float3 unpremul(half4 c) {
            float a = clamp(float(c.a), 0.0, 1.0);
            return (a > 0.001) ? clamp(float3(c.rgb) / a, 0.0, 1.0) : float3(0.0);
        }

        half4 main(float2 fragCoord) {
            half4 src = content.eval(fragCoord);
            float alpha = clamp(float(src.a), 0.0, 1.0);
            if (alpha < 0.001) {
                return half4(0.0);
            }
            float3 rgb = clamp(float3(src.rgb) / alpha, 0.0, 1.0);

            if (uSharpen > 0.005) {
                float2 maxC = max(uResolution - float2(0.5), float2(0.0));
                float3 blur = (
                    unpremul(content.eval(clamp(fragCoord + float2(1.4, 0.0), float2(0.0), maxC))) +
                    unpremul(content.eval(clamp(fragCoord - float2(1.4, 0.0), float2(0.0), maxC))) +
                    unpremul(content.eval(clamp(fragCoord + float2(0.0, 1.4), float2(0.0), maxC))) +
                    unpremul(content.eval(clamp(fragCoord - float2(0.0, 1.4), float2(0.0), maxC)))
                ) * 0.25;
                rgb = clamp(rgb + (rgb - blur) * (uSharpen * 2.5), 0.0, 1.0);
            }

            float liftAmt = max(0.0, uBrightness) + max(0.0, uContrast - 1.0) * 0.35 + max(0.0, uHighlight) * 0.6;
            rgb = (rgb - 0.5) * uContrast + 0.5 + float3(uBrightness * 1.15);

            float luma0 = dot(clamp(rgb, 0.0, 1.0), float3(0.2126, 0.7152, 0.0722));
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
            rgb = softRollOff(rgb, liftAmt);

            if (abs(uWarmth) > 0.005) {
                rgb.r += uWarmth * 0.22;
                rgb.g += uWarmth * 0.05;
                rgb.b -= uWarmth * 0.24;
                rgb = clamp(rgb, 0.0, 1.0);
            }

            float luma1 = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            rgb = clamp(mix(float3(luma1), rgb, uSaturation), 0.0, 1.0);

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

            if (uCurvesEnabled > 0.5) {
                rgb.r = evalCurve5(evalCurve5(rgb.r, uCurveM, uCurveEnd.x), uCurveR, uCurveEnd.y);
                rgb.g = evalCurve5(evalCurve5(rgb.g, uCurveM, uCurveEnd.x), uCurveG, uCurveEnd.z);
                rgb.b = evalCurve5(evalCurve5(rgb.b, uCurveM, uCurveEnd.x), uCurveB, uCurveEnd.w);
            }

            if (uLutStrength > 0.005 && uLutSize >= 2.0) {
                float3 lutRgb = sampleLut3D(rgb, uLutSize);
                rgb = mix(rgb, lutRgb, clamp(uLutStrength, 0.0, 1.0));
            }

            if (uVignette > 0.005) {
                float2 uv = fragCoord / max(uResolution, float2(1.0));
                float dist = distance(uv, float2(0.5, 0.5)) * 1.4142;
                float vig = smoothstep(0.32, 1.12, dist);
                rgb *= (1.0 - vig * uVignette * 0.90);
            }

            return half4(half3(clamp(rgb, 0.0, 1.0) * alpha), half(alpha));
        }
    """
}
