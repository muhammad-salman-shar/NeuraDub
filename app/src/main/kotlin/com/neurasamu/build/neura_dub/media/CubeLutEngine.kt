package com.neurasamu.build.neura_dub.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Shader
import android.net.Uri
import android.util.LruCache
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

data class ImportedCubeLut(
    val name: String,
    val filePath: String,
    val size: Int
)

data class CachedLutAtlas(
    val path: String,
    val size: Int,
    val bitmap: Bitmap,
    val shader: BitmapShader
)

object CubeLutEngine {

    private const val MAX_GPU_LUT_SIZE = 33

    private val atlasCache = object : LruCache<String, CachedLutAtlas>(8) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: CachedLutAtlas,
            newValue: CachedLutAtlas?
        ) {
            if (evicted && oldValue !== newValue && !oldValue.bitmap.isRecycled) {
                runCatching { oldValue.bitmap.recycle() }
            }
        }
    }

    val neutralLutBitmap: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            setPixel(0, 0, Color.BLACK)
        }
    }

    val neutralLutShader: BitmapShader by lazy {
        BitmapShader(neutralLutBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    fun getLutDir(context: Context): File =
        File(context.filesDir, "cube_luts").apply { mkdirs() }

    fun listSavedLuts(context: Context): List<ImportedCubeLut> {
        val dir = getLutDir(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".cube", ignoreCase = true) && it.length() > 32L }
            ?.sortedByDescending { it.lastModified() }
            ?.map { f ->
                ImportedCubeLut(
                    name = f.nameWithoutExtension.replace('_', ' '),
                    filePath = f.absolutePath,
                    size = peekCubeSize(f) ?: 17
                )
            }
            .orEmpty()
    }

    fun deleteSavedLut(filePath: String): Boolean {
        atlasCache.remove(filePath)
        return runCatching { File(filePath).delete() }.getOrDefault(false)
    }

    fun importCubeLutFromUri(context: Context, uri: Uri, displayNameHint: String? = null): ImportedCubeLut? {
        val rawName = (displayNameHint ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Custom_LUT")
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_ -]"), "")
            .trim()
            .ifBlank { "Custom_LUT_${System.currentTimeMillis() % 10000}" }
            .take(40)
        val safeFileName = rawName.replace(' ', '_') + ".cube"
        val outFile = File(getLutDir(context), safeFileName)
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            val atlas = loadLutAtlas(outFile.absolutePath)
            if (atlas == null) {
                runCatching { outFile.delete() }
                null
            } else {
                ImportedCubeLut(
                    name = rawName,
                    filePath = outFile.absolutePath,
                    size = atlas.size
                )
            }
        } catch (_: Exception) {
            runCatching { outFile.delete() }
            null
        }
    }

    fun findLutPathByName(context: Context, nameOrPath: String?): String? {
        if (nameOrPath.isNullOrBlank()) return null
        val direct = File(nameOrPath)
        if (direct.exists() && direct.isFile) return direct.absolutePath
        val needle = nameOrPath.trim().lowercase()
        return listSavedLuts(context).firstOrNull {
            it.name.lowercase() == needle ||
                File(it.filePath).name.lowercase() == needle ||
                it.name.lowercase().contains(needle)
        }?.filePath
    }

    fun loadLutAtlas(filePath: String?): CachedLutAtlas? {
        if (filePath.isNullOrBlank()) return null
        atlasCache.get(filePath)?.let { cached ->
            if (!cached.bitmap.isRecycled) return cached
        }
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return null
        val parsed = parseCubeFile(file) ?: return null
        val (srcSize, data) = parsed
        val dstSize = srcSize.coerceIn(2, MAX_GPU_LUT_SIZE)
        val bmp = bake2dStripAtlas(srcSize, data, dstSize)
        val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val entry = CachedLutAtlas(filePath, dstSize, bmp, shader)
        atlasCache.put(filePath, entry)
        return entry
    }

    private fun peekCubeSize(file: File): Int? {
        return try {
            BufferedReader(InputStreamReader(FileInputStream(file))).use { br ->
                var linesRead = 0
                while (linesRead < 64) {
                    val line = br.readLine() ?: break
                    linesRead++
                    val trimmed = line.trim()
                    if (trimmed.startsWith("LUT_3D_SIZE", ignoreCase = true)) {
                        return trimmed.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCubeFile(file: File): Pair<Int, FloatArray>? {
        return try {
            var lutSize = 0
            val domMin = floatArrayOf(0f, 0f, 0f)
            val domMax = floatArrayOf(1f, 1f, 1f)
            var values: FloatArray? = null
            var writeIdx = 0

            BufferedReader(InputStreamReader(FileInputStream(file))).use { br ->
                var line = br.readLine()
                while (line != null) {
                    val clean = line.substringBefore('#').trim()
                    if (clean.isNotEmpty()) {
                        val parts = clean.split(Regex("\\s+"))
                        when (parts[0].uppercase()) {
                            "TITLE" -> {}
                            "LUT_3D_SIZE" -> {
                                val s = parts.getOrNull(1)?.toIntOrNull() ?: 0
                                if (s in 2..65) {
                                    lutSize = s
                                    values = FloatArray(s * s * s * 3)
                                }
                            }
                            "DOMAIN_MIN" -> {
                                if (parts.size >= 4) {
                                    domMin[0] = parts[1].toFloatOrNull() ?: 0f
                                    domMin[1] = parts[2].toFloatOrNull() ?: 0f
                                    domMin[2] = parts[3].toFloatOrNull() ?: 0f
                                }
                            }
                            "DOMAIN_MAX" -> {
                                if (parts.size >= 4) {
                                    domMax[0] = parts[1].toFloatOrNull() ?: 1f
                                    domMax[1] = parts[2].toFloatOrNull() ?: 1f
                                    domMax[2] = parts[3].toFloatOrNull() ?: 1f
                                }
                            }
                            else -> {
                                val arr = values
                                if (arr != null && parts.size >= 3 && writeIdx + 2 < arr.size) {
                                    val r = parts[0].toFloatOrNull()
                                    val g = parts[1].toFloatOrNull()
                                    val b = parts[2].toFloatOrNull()
                                    if (r != null && g != null && b != null) {
                                        val spanR = (domMax[0] - domMin[0]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        val spanG = (domMax[1] - domMin[1]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        val spanB = (domMax[2] - domMin[2]).takeIf { abs(it) > 1e-5f } ?: 1f
                                        arr[writeIdx++] = ((r - domMin[0]) / spanR).coerceIn(0f, 1f)
                                        arr[writeIdx++] = ((g - domMin[1]) / spanG).coerceIn(0f, 1f)
                                        arr[writeIdx++] = ((b - domMin[2]) / spanB).coerceIn(0f, 1f)
                                    }
                                }
                            }
                        }
                    }
                    line = br.readLine()
                }
            }

            val arr = values ?: return null
            if (lutSize < 2 || writeIdx < lutSize * lutSize * lutSize * 3) return null
            lutSize to arr
        } catch (_: Exception) {
            null
        }
    }

    private fun bake2dStripAtlas(srcSize: Int, data: FloatArray, dstSize: Int): Bitmap {
        val w = dstSize * dstSize
        val h = dstSize
        val pixels = IntArray(w * h)
        val denom = (dstSize - 1).coerceAtLeast(1).toFloat()

        for (b in 0 until dstSize) {
            val bf = b / denom
            for (g in 0 until dstSize) {
                val gf = g / denom
                for (r in 0 until dstSize) {
                    val rf = r / denom
                    val (outR, outG, outB) = if (srcSize == dstSize) {
                        val idx = ((b * srcSize + g) * srcSize + r) * 3
                        Triple(data[idx], data[idx + 1], data[idx + 2])
                    } else {
                        sampleTrilinear(srcSize, data, rf, gf, bf)
                    }
                    val ri = (outR.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    val gi = (outG.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    val bi = (outB.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
                    pixels[g * w + (b * dstSize + r)] = Color.rgb(ri, gi, bi)
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sampleTrilinear(size: Int, data: FloatArray, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val maxIdx = (size - 1).toFloat()
        val rx = (r.coerceIn(0f, 1f) * maxIdx)
        val gx = (g.coerceIn(0f, 1f) * maxIdx)
        val bx = (b.coerceIn(0f, 1f) * maxIdx)
        val r0 = floor(rx).toInt().coerceIn(0, size - 1)
        val g0 = floor(gx).toInt().coerceIn(0, size - 1)
        val b0 = floor(bx).toInt().coerceIn(0, size - 1)
        val r1 = min(r0 + 1, size - 1)
        val g1 = min(g0 + 1, size - 1)
        val b1 = min(b0 + 1, size - 1)
        val fr = rx - r0
        val fg = gx - g0
        val fb = bx - b0

        fun fetch(ri: Int, gi: Int, bi: Int, ch: Int): Float =
            data[((bi * size + gi) * size + ri) * 3 + ch]

        fun lerpCh(ch: Int): Float {
            val c000 = fetch(r0, g0, b0, ch)
            val c100 = fetch(r1, g0, b0, ch)
            val c010 = fetch(r0, g1, b0, ch)
            val c110 = fetch(r1, g1, b0, ch)
            val c001 = fetch(r0, g0, b1, ch)
            val c101 = fetch(r1, g0, b1, ch)
            val c011 = fetch(r0, g1, b1, ch)
            val c111 = fetch(r1, g1, b1, ch)
            val c00 = c000 + (c100 - c000) * fr
            val c10 = c010 + (c110 - c010) * fr
            val c01 = c001 + (c101 - c001) * fr
            val c11 = c011 + (c111 - c011) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            return c0 + (c1 - c0) * fb
        }

        return Triple(lerpCh(0), lerpCh(1), lerpCh(2))
    }

    /**
     * Maps any sampled ARGB pixel color to its closest of the 8 HSL channels:
     * 0=Red, 1=Orange, 2=Yellow, 3=Green, 4=Cyan, 5=Blue, 6=Purple, 7=Magenta
     */
    fun mapColorToHslChannelIndex(argb: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val hNorm = ((hsv[0] / 360f) % 1f + 1f) % 1f
        val centers = floatArrayOf(0.000f, 0.083f, 0.167f, 0.333f, 0.500f, 0.667f, 0.778f, 0.889f)
        var bestIdx = 0
        var bestDist = 1f
        for (i in centers.indices) {
            val dRaw = abs(hNorm - centers[i])
            val d = min(dRaw, 1f - dRaw)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    data class AiLutRecipe(
        val name: String = "AI_Cinema_LUT",
        val exposure: Float = 0f,           // -1.0 .. +1.0
        val contrast: Float = 0.12f,        // -0.6 .. +0.8
        val saturation: Float = 0.10f,      // -1.0 .. +1.0
        val temperature: Float = 0f,        // -1.0 .. +1.0 (cool -> warm)
        val tint: Float = 0f,               // -1.0 .. +1.0 (green -> magenta)
        val fadeBlack: Float = 0.02f,       // 0.0 .. 0.25 (filmic matte black lift)
        val shadowTintR: Float = 0f,        // -0.35 .. +0.35
        val shadowTintG: Float = 0f,
        val shadowTintB: Float = 0f,
        val highlightTintR: Float = 0f,     // -0.35 .. +0.35
        val highlightTintG: Float = 0f,
        val highlightTintB: Float = 0f
    )

    /**
     * Pure-Kotlin prompt-to-recipe synthesizer (instant offline fallback + baseline for AI LUT JSON).
     */
    fun synthesizeRecipeFromPrompt(prompt: String): AiLutRecipe {
        val q = prompt.lowercase(java.util.Locale.US).trim()
        val baseName = prompt.trim()
            .replace(Regex("[^A-Za-z0-9 ]"), "")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(3)
            .joinToString("_")
            .ifBlank { "AI_Look_${System.currentTimeMillis() % 1000}" }
            .take(28)

        return when {
            "teal" in q || "orange" in q || "blockbuster" in q || "hollywood" in q -> AiLutRecipe(
                name = baseName, contrast = 0.24f, saturation = 0.16f, temperature = 0.10f,
                fadeBlack = 0.03f, shadowTintR = -0.14f, shadowTintG = 0.04f, shadowTintB = 0.16f,
                highlightTintR = 0.18f, highlightTintG = 0.06f, highlightTintB = -0.12f
            )
            "cyber" in q || "neon" in q || "magenta" in q || "night" in q -> AiLutRecipe(
                name = baseName, exposure = -0.05f, contrast = 0.30f, saturation = 0.28f, tint = 0.22f,
                shadowTintR = -0.12f, shadowTintG = 0.06f, shadowTintB = 0.22f,
                highlightTintR = 0.20f, highlightTintG = -0.08f, highlightTintB = 0.18f
            )
            "kodak" in q || "vintage" in q || "retro" in q || "film" in q || "warm" in q || "golden" in q -> AiLutRecipe(
                name = baseName, exposure = 0.04f, contrast = 0.14f, saturation = 0.08f, temperature = 0.28f,
                fadeBlack = 0.07f, shadowTintR = 0.05f, shadowTintG = 0.03f, shadowTintB = -0.06f,
                highlightTintR = 0.14f, highlightTintG = 0.08f, highlightTintB = -0.08f
            )
            "noir" in q || "b&w" in q || "bw" in q || "black" in q || "mono" in q -> AiLutRecipe(
                name = baseName, contrast = 0.36f, saturation = -1.0f, fadeBlack = 0.04f
            )
            "anime" in q || "vibrant" in q || "pop" in q -> AiLutRecipe(
                name = baseName, exposure = 0.06f, contrast = 0.22f, saturation = 0.38f,
                shadowTintB = 0.08f, highlightTintR = 0.06f, highlightTintG = 0.04f
            )
            "moody" in q || "dark" in q || "drama" in q -> AiLutRecipe(
                name = baseName, exposure = -0.12f, contrast = 0.28f, saturation = -0.18f,
                fadeBlack = 0.05f, shadowTintR = -0.06f, shadowTintG = 0.02f, shadowTintB = 0.10f
            )
            "cold" in q || "ice" in q || "blue" in q || "winter" in q -> AiLutRecipe(
                name = baseName, contrast = 0.16f, saturation = -0.05f, temperature = -0.32f,
                shadowTintB = 0.16f, highlightTintB = 0.10f
            )
            else -> AiLutRecipe(
                name = baseName, contrast = 0.18f, saturation = 0.14f, temperature = 0.08f,
                fadeBlack = 0.03f, shadowTintB = 0.06f, highlightTintR = 0.08f
            )
        }
    }

    /**
     * Pure-Kotlin 3D .cube LUT generator (JVM unit-testable, industry-standard Adobe/DaVinci .cube format).
     */
    fun buildCubeLutText(recipe: AiLutRecipe, size: Int = 17): String {
        val n = size.coerceIn(9, 33)
        val sb = StringBuilder(n * n * n * 24 + 128)
        val safeTitle = recipe.name.replace(Regex("[^A-Za-z0-9_ -]"), "").ifBlank { "AI_LUT" }
        sb.append("TITLE \"").append(safeTitle).append("\"\n")
        sb.append("LUT_3D_SIZE ").append(n).append("\n")
        sb.append("DOMAIN_MIN 0.0 0.0 0.0\n")
        sb.append("DOMAIN_MAX 1.0 1.0 1.0\n")

        val expMult = Math.pow(2.0, recipe.exposure.coerceIn(-1.2f, 1.2f).toDouble()).toFloat()
        val con = recipe.contrast.coerceIn(-0.7f, 0.9f)
        val sat = (1.0f + recipe.saturation.coerceIn(-1.0f, 1.2f)).coerceIn(0f, 2.2f)
        val temp = recipe.temperature.coerceIn(-1f, 1f)
        val tint = recipe.tint.coerceIn(-1f, 1f)
        val fade = recipe.fadeBlack.coerceIn(0f, 0.25f)

        val denom = (n - 1).toFloat()
        for (bi in 0 until n) {
            val b0 = bi / denom
            for (gi in 0 until n) {
                val g0 = gi / denom
                for (ri in 0 until n) {
                    val r0 = ri / denom
                    // 1. Exposure
                    var r = (r0 * expMult).coerceIn(0f, 1f)
                    var g = (g0 * expMult).coerceIn(0f, 1f)
                    var b = (b0 * expMult).coerceIn(0f, 1f)

                    // 2. Temperature & Tint
                    r = (r + temp * 0.14f + tint * 0.07f).coerceIn(0f, 1f)
                    g = (g - tint * 0.08f).coerceIn(0f, 1f)
                    b = (b - temp * 0.14f + tint * 0.07f).coerceIn(0f, 1f)

                    // 3. Smooth Filmic S-Curve Contrast
                    fun sCurve(v: Float): Float {
                        val s = v * v * (3f - 2f * v)
                        return (v + (s - v) * con).coerceIn(0f, 1f)
                    }
                    r = sCurve(r)
                    g = sCurve(g)
                    b = sCurve(b)

                    // 4. Shadow / Highlight Split-Tone Color Wheels
                    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val shW = (1f - luma).coerceIn(0f, 1f).let { it * it }
                    val hiW = luma.coerceIn(0f, 1f).let { it * it }
                    r = (r + recipe.shadowTintR.coerceIn(-0.4f, 0.4f) * shW + recipe.highlightTintR.coerceIn(-0.4f, 0.4f) * hiW).coerceIn(0f, 1f)
                    g = (g + recipe.shadowTintG.coerceIn(-0.4f, 0.4f) * shW + recipe.highlightTintG.coerceIn(-0.4f, 0.4f) * hiW).coerceIn(0f, 1f)
                    b = (b + recipe.shadowTintB.coerceIn(-0.4f, 0.4f) * shW + recipe.highlightTintB.coerceIn(-0.4f, 0.4f) * hiW).coerceIn(0f, 1f)

                    // 5. Saturation
                    val l2 = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = (l2 + (r - l2) * sat).coerceIn(0f, 1f)
                    g = (l2 + (g - l2) * sat).coerceIn(0f, 1f)
                    b = (l2 + (b - l2) * sat).coerceIn(0f, 1f)

                    // 6. Filmic Fade / Matte Black Lift
                    r = (fade + r * (1f - fade)).coerceIn(0f, 1f)
                    g = (fade + g * (1f - fade)).coerceIn(0f, 1f)
                    b = (fade + b * (1f - fade)).coerceIn(0f, 1f)

                    sb.append(String.format(java.util.Locale.US, "%.5f %.5f %.5f\n", r, g, b))
                }
            }
        }
        return sb.toString()
    }

    fun generateAndSaveCubeLut(
        context: Context,
        recipe: AiLutRecipe,
        size: Int = 17
    ): ImportedCubeLut? {
        val rawName = recipe.name
            .replace(Regex("[^A-Za-z0-9_ -]"), "")
            .trim()
            .ifBlank { "AI_LUT_${System.currentTimeMillis() % 10000}" }
            .take(36)
        val safeFile = rawName.replace(' ', '_') + ".cube"
        val outFile = File(getLutDir(context), safeFile)
        return try {
            val cubeTxt = buildCubeLutText(recipe.copy(name = rawName), size)
            outFile.writeText(cubeTxt, Charsets.UTF_8)
            atlasCache.remove(outFile.absolutePath)
            ImportedCubeLut(
                name = rawName,
                filePath = outFile.absolutePath,
                size = size.coerceIn(9, 33)
            )
        } catch (_: Exception) {
            null
        }
    }
}
