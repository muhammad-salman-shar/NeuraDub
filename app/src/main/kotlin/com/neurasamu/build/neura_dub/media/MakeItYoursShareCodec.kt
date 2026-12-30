package com.neurasamu.build.neura_dub.media

import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Build 45: Zero-server viral share codec for "Make It Yours" templates.
 * - Code format: `NDT1:<gzip-url-safe-base64>`
 * - Link format: `https://neurasam.com/store?tpl=NDT1:<payload>`
 *   If NeuraDub is installed, Android deep-link opens "Make It Yours" directly.
 *   If NOT installed, the browser opens https://neurasam.com/store to download NeuraDub.
 */
object MakeItYoursShareCodec {

    const val STORE_BASE_URL = "https://neurasam.com/store"
    const val CODE_PREFIX = "NDT1:"
    private const val MAX_DECOMPRESSED_BYTES = 512 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        prettyPrint = false
    }

    fun encodeCode(template: MakeItYoursTemplate): String {
        val portable = stripDevicePaths(template)
        val rawBytes = json.encodeToString(portable).toByteArray(Charsets.UTF_8)
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(rawBytes) }
        return CODE_PREFIX + encodeBase64Url(baos.toByteArray())
    }

    fun encodeShareLink(template: MakeItYoursTemplate): String {
        val code = encodeCode(template)
        return "$STORE_BASE_URL?tpl=$code"
    }

    fun buildCaptionSnippet(template: MakeItYoursTemplate): String {
        val link = encodeShareLink(template)
        val slots = template.requiredSlots.size.coerceAtLeast(1)
        return "Make this edit with your own $slots clip${if (slots > 1) "s" else ""} on NeuraDub:\n$link"
    }

    fun containsTemplateToken(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return extractCodeToken(raw) != null
    }

    fun extractCodeToken(raw: String): String? {
        val normalized = raw
            .replace("%3A", ":", ignoreCase = true)
            .replace("%2D", "-", ignoreCase = true)
            .replace("%5F", "_", ignoreCase = true)
        val m = Regex("NDT1:[A-Za-z0-9_-]{12,}").find(normalized)
        return m?.value
    }

    fun extractAndDecode(rawTextOrUrl: String): MakeItYoursTemplate? {
        val token = extractCodeToken(rawTextOrUrl) ?: return null
        val payload = token.removePrefix(CODE_PREFIX)
        return runCatching {
            val gzBytes = decodeBase64Url(payload) ?: return null
            val out = ByteArrayOutputStream()
            GZIPInputStream(ByteArrayInputStream(gzBytes)).use { gis ->
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = gis.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_DECOMPRESSED_BYTES) return null
                    out.write(buf, 0, read)
                }
            }
            val decodedJson = out.toString(Charsets.UTF_8.name())
            json.decodeFromString<MakeItYoursTemplate>(decodedJson)
        }.getOrNull()
    }

    private fun stripDevicePaths(template: MakeItYoursTemplate): MakeItYoursTemplate {
        val cleanPips = template.pipSlots.map { bp ->
            bp.copy(
                clip = bp.clip.copy(
                    uriString = if (bp.sourceSlotNumber > 0) "" else bp.assetStorageUri,
                    cutoutPath = null
                )
            )
        }
        val cleanAudio = template.audioBlueprint?.let { ab ->
            ab.copy(
                fallbackUri = if (ab.storageUri.isNotBlank()) "" else ab.fallbackUri
            )
        }
        return template.copy(
            pipSlots = cleanPips,
            audioBlueprint = cleanAudio
        )
    }

    // Pure-Kotlin RFC-4648 URL-safe Base64 (no padding) so it works on all Android APIs + JVM JUnit
    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun encodeBase64Url(data: ByteArray): String {
        val sb = StringBuilder((data.size * 4 + 2) / 3)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val has1 = i + 1 < data.size
            val has2 = i + 2 < data.size
            val b1 = if (has1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) data[i + 2].toInt() and 0xFF else 0
            sb.append(B64_ALPHABET[(b0 ushr 2) and 0x3F])
            sb.append(B64_ALPHABET[((b0 and 0x03) shl 4) or ((b1 ushr 4) and 0x0F)])
            if (has1) sb.append(B64_ALPHABET[((b1 and 0x0F) shl 2) or ((b2 ushr 6) and 0x03)])
            if (has2) sb.append(B64_ALPHABET[b2 and 0x3F])
            i += 3
        }
        return sb.toString()
    }

    private fun decodeBase64Url(text: String): ByteArray? {
        val clean = text.trim().trimEnd('=')
        if (clean.isEmpty()) return null
        val out = ByteArrayOutputStream((clean.length * 3) / 4)
        var buf = 0
        var bits = 0
        for (ch in clean) {
            val v = when (ch) {
                in 'A'..'Z' -> ch.code - 'A'.code
                in 'a'..'z' -> ch.code - 'a'.code + 26
                in '0'..'9' -> ch.code - '0'.code + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> return null
            }
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buf ushr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
