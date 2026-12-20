package com.neurasamu.build.neura_dub.media

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Broadcast-grade YCbCr Chroma Key Engine with Edge Feather, Shadow Tolerance & Spill Suppression:
 * - AGSL RuntimeShader for 60fps live GPU preview on Android 13+ (premultiplied alpha output).
 * - CPU Bitmap processor for legacy Android < 13 photos & PIP layers.
 * - Identical YCbCr math to StudioExportEngine OpenGL fragment shader for 1:1 preview/export parity.
 */
object ChromaKeyEngine {

    val AGSL_CHROMA_KEY_SHADER = """
        uniform shader content;
        uniform float3 uKeyRgb;
        uniform float uStrength;
        uniform float uFeather;
        uniform float uShadow;
        uniform float uSpill;

        float3 rgbToYCbCr(float3 c) {
            float y  =  0.299000 * c.r + 0.587000 * c.g + 0.114000 * c.b;
            float cb = -0.168736 * c.r - 0.331264 * c.g + 0.500000 * c.b;
            float cr =  0.500000 * c.r - 0.418688 * c.g - 0.081312 * c.b;
            return float3(y, cb, cr);
        }

        half4 main(float2 coord) {
            half4 src = content.eval(coord);
            float srcA = float(src.a);
            if (srcA <= 0.002) return half4(0.0);
            float3 rgb = clamp(float3(src.rgb) / max(srcA, 0.001), 0.0, 1.0);

            float3 pixYcc = rgbToYCbCr(rgb);
            float3 keyYcc = rgbToYCbCr(uKeyRgb);

            float keyMax = max(uKeyRgb.r, max(uKeyRgb.g, uKeyRgb.b));
            float keyMin = min(uKeyRgb.r, min(uKeyRgb.g, uKeyRgb.b));
            float keySat = keyMax - keyMin;

            float chromaDist = length(pixYcc.yz - keyYcc.yz);
            float lumaDiff = abs(pixYcc.x - keyYcc.x);
            // Higher shadow tolerance reduces luma penalty so dark folds/shadows on green screen key cleanly
            float lumaW = mix(0.36, 0.04, clamp(uShadow, 0.0, 1.0));
            float yccDist = sqrt(chromaDist * chromaDist + (lumaDiff * lumaW) * (lumaDiff * lumaW));
            float rgbDist = length(rgb - uKeyRgb) * 0.62;
            float dist = (keySat < 0.12) ? rgbDist : yccDist;

            float t0 = 0.025 + clamp(uStrength, 0.0, 1.0) * 0.44;
            float t1 = t0 + 0.02 + clamp(uFeather, 0.0, 1.0) * 0.28;
            float keyAlpha = smoothstep(t0, t1, dist);

            // Spill Suppression (Despill): neutralize key-color bounce on skin, hair & edges
            if (uSpill > 0.005 && keyAlpha > 0.005 && keySat >= 0.12) {
                float spillZone = 1.0 - smoothstep(t0, t1 + 0.26, dist);
                float spillAmt = clamp(uSpill, 0.0, 1.0) * (0.35 + 0.65 * spillZone);
                float origLuma = pixYcc.x;
                if (uKeyRgb.g >= uKeyRgb.r && uKeyRgb.g >= uKeyRgb.b) {
                    float limitG = max(rgb.r, rgb.b);
                    if (rgb.g > limitG) {
                        rgb.g = mix(rgb.g, limitG, spillAmt);
                    }
                } else if (uKeyRgb.b >= uKeyRgb.r && uKeyRgb.b >= uKeyRgb.g) {
                    float limitB = max(rgb.r, rgb.g);
                    if (rgb.b > limitB) {
                        rgb.b = mix(rgb.b, limitB, spillAmt);
                    }
                } else {
                    float limitR = max(rgb.g, rgb.b);
                    if (rgb.r > limitR) {
                        rgb.r = mix(rgb.r, limitR, spillAmt);
                    }
                }
                // Preserve natural luminance so despilled skin/hair never looks dark or muddy
                float newLuma = 0.299 * rgb.r + 0.587 * rgb.g + 0.114 * rgb.b;
                rgb = clamp(rgb + float3(origLuma - newLuma) * 0.45, 0.0, 1.0);
            }

            float finalA = srcA * keyAlpha;
            return half4(half3(rgb * finalA), half(finalA));
        }
    """.trimIndent()

    fun applyChromaKeyToBitmap(
        src: Bitmap,
        keyColorHex: Long,
        strength: Float,
        feather: Float,
        shadow: Float,
        spill: Float
    ): Bitmap {
        val w = src.width.coerceAtLeast(1)
        val h = src.height.coerceAtLeast(1)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val outPx = IntArray(w * h)

        val keyInt = keyColorHex.toInt()
        val kr = Color.red(keyInt) / 255f
        val kg = Color.green(keyInt) / 255f
        val kb = Color.blue(keyInt) / 255f

        val keyY = 0.299f * kr + 0.587f * kg + 0.114f * kb
        val keyCb = -0.168736f * kr - 0.331264f * kg + 0.5f * kb
        val keyCr = 0.5f * kr - 0.418688f * kg - 0.081312f * kb
        val keySat = max(kr, max(kg, kb)) - min(kr, min(kg, kb))

        val lumaW = 0.36f + (0.04f - 0.36f) * shadow.coerceIn(0f, 1f)
        val t0 = 0.025f + strength.coerceIn(0f, 1f) * 0.44f
        val t1 = t0 + 0.02f + feather.coerceIn(0f, 1f) * 0.28f
        val invBand = 1f / (t1 - t0).coerceAtLeast(0.0001f)
        val spClamp = spill.coerceIn(0f, 1f)

        for (i in px.indices) {
            val c = px[i]
            val srcA = ((c ushr 24) and 0xFF) / 255f
            if (srcA <= 0.002f) {
                outPx[i] = 0
                continue
            }
            var r = ((c shr 16) and 0xFF) / 255f
            var g = ((c shr 8) and 0xFF) / 255f
            var b = (c and 0xFF) / 255f

            val y = 0.299f * r + 0.587f * g + 0.114f * b
            val cb = -0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 0.5f * r - 0.418688f * g - 0.081312f * b

            val dist = if (keySat < 0.12f) {
                val dr = r - kr
                val dg = g - kg
                val db = b - kb
                sqrt(dr * dr + dg * dg + db * db) * 0.62f
            } else {
                val dcb = cb - keyCb
                val dcr = cr - keyCr
                val dl = abs(y - keyY) * lumaW
                sqrt(dcb * dcb + dcr * dcr + dl * dl)
            }

            val tt = ((dist - t0) * invBand).coerceIn(0f, 1f)
            val keyAlpha = tt * tt * (3f - 2f * tt)

            if (spClamp > 0.005f && keyAlpha > 0.005f && keySat >= 0.12f) {
                val zt = ((dist - t0) / ((t1 + 0.26f) - t0).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
                val spillZone = 1f - (zt * zt * (3f - 2f * zt))
                val spillAmt = spClamp * (0.35f + 0.65f * spillZone)
                if (kg >= kr && kg >= kb) {
                    val lim = max(r, b)
                    if (g > lim) g += (lim - g) * spillAmt
                } else if (kb >= kr && kb >= kg) {
                    val lim = max(r, g)
                    if (b > lim) b += (lim - b) * spillAmt
                } else {
                    val lim = max(g, b)
                    if (r > lim) r += (lim - r) * spillAmt
                }
                val newY = 0.299f * r + 0.587f * g + 0.114f * b
                val lift = (y - newY) * 0.45f
                r = (r + lift).coerceIn(0f, 1f)
                g = (g + lift).coerceIn(0f, 1f)
                b = (b + lift).coerceIn(0f, 1f)
            }

            val finalA = (srcA * keyAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)
            val ri = (r * 255f + 0.5f).toInt().coerceIn(0, 255)
            val gi = (g * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bi = (b * 255f + 0.5f).toInt().coerceIn(0, 255)
            outPx[i] = (finalA shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    fun sampleNormalizedColorHex(bmp: Bitmap, normX: Float, normY: Float): Long {
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val cx = (normX.coerceIn(0f, 1f) * (w - 1)).toInt()
        val cy = (normY.coerceIn(0f, 1f) * (h - 1)).toInt()
        // Average a 5x5 patch around tap point so video compression noise doesn't skew picked color
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        for (dy in -2..2) {
            val yy = (cy + dy).coerceIn(0, h - 1)
            for (dx in -2..2) {
                val xx = (cx + dx).coerceIn(0, w - 1)
                val p = bmp.getPixel(xx, yy)
                rSum += Color.red(p)
                gSum += Color.green(p)
                bSum += Color.blue(p)
                count++
            }
        }
        val r = (rSum / count.coerceAtLeast(1L)).toInt().coerceIn(0, 255)
        val g = (gSum / count.coerceAtLeast(1L)).toInt().coerceIn(0, 255)
        val b = (bSum / count.coerceAtLeast(1L)).toInt().coerceIn(0, 255)
        return (0xFF000000L) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
