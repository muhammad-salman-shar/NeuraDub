package com.neurasamu.build.neura_dub.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class VirtualFolder {
    MY,
    AUDIO,
    REFERENCE;

    fun dirName(): String = when (this) {
        MY -> "my"
        AUDIO -> "audio"
        REFERENCE -> "reference"
    }

    fun displayTitle(): String = when (this) {
        MY -> "My Clips"
        AUDIO -> "Audio"
        REFERENCE -> "Reference Folder"
    }
}

@Serializable
enum class VirtualMediaKind {
    VIDEO,
    PHOTO,
    AUDIO
}

@Serializable
data class VirtualStorageItem(
    val id: String,
    val folder: VirtualFolder,
    val name: String,
    val uriString: String,
    val kind: VirtualMediaKind,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val addedAtMs: Long = 0L,
    val isInternalCopy: Boolean = false,
    val originClipNumber: Int = 0,
    val timelineSlots: List<Int> = emptyList(),
    val isAutoSyncedFromSession: Boolean = false
) {
    fun storageUri(): String = "storage://${folder.dirName()}/$name"

    fun sequenceBadge(): String {
        if (originClipNumber <= 0) return ""
        if (timelineSlots.isEmpty()) return "#$originClipNumber"
        if (timelineSlots.size == 1 && timelineSlots.first() == originClipNumber) return "#$originClipNumber"
        val slotsFormatted = timelineSlots.joinToString(",") { String.format(Locale.US, "%02d", it) }
        return "#$originClipNumber($slotsFormatted)"
    }
}

@Serializable
data class VirtualStorageManifest(
    val version: Int = 1,
    val items: List<VirtualStorageItem> = emptyList()
)

/**
 * Pure-Kotlin URI resolver for NeuraDub Virtual Storage (`storage://my/...`, `storage://reference/...`).
 */
object VirtualStorageUriResolver {

    fun isStorageUri(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return raw.trim().lowercase(Locale.US).startsWith("storage://")
    }

    fun resolve(raw: String?, items: List<VirtualStorageItem>): VirtualStorageItem? {
        if (raw.isNullOrBlank() || items.isEmpty()) return null
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.US)

        if (lower.startsWith("storage://")) {
            val remainder = trimmed.substring("storage://".length).trimStart('/')
            val slashIdx = remainder.indexOf('/')
            if (slashIdx > 0 && slashIdx < remainder.lastIndex) {
                val folderToken = remainder.substring(0, slashIdx).lowercase(Locale.US)
                val fileToken = remainder.substring(slashIdx + 1).trim()
                val targetFolder = when (folderToken) {
                    "my", "my_folder", "my_clips", "clips", "media", "assets", "video", "videos", "photo", "photos", "image", "images" -> VirtualFolder.MY
                    "audio", "audio_folder", "music", "sfx", "sounds" -> VirtualFolder.AUDIO
                    "reference", "ref", "reference_folder", "refs" -> VirtualFolder.REFERENCE
                    else -> null
                }
                if (targetFolder != null) {
                    val scoped = items.filter { it.folder == targetFolder }
                    resolveByNumberTag(fileToken, scoped)?.let { return it }
                    scoped.firstOrNull { it.name.equals(fileToken, ignoreCase = true) }?.let { return it }
                    scoped.firstOrNull { it.id.equals(fileToken, ignoreCase = true) }?.let { return it }
                }
            }
            val tail = remainder.substringAfterLast('/').trim()
            if (tail.isNotEmpty()) {
                items.firstOrNull { it.name.equals(tail, ignoreCase = true) }?.let { return it }
                items.firstOrNull { it.id.equals(tail, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        // Direct #N tag (defaults to My Clips), ID, or exact filename convenience fallback
        resolveByNumberTag(trimmed, items.filter { it.folder == VirtualFolder.MY })?.let { return it }
        items.firstOrNull { it.id.equals(trimmed, ignoreCase = true) }?.let { return it }
        items.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
        return null
    }

    private fun resolveByNumberTag(token: String, scoped: List<VirtualStorageItem>): VirtualStorageItem? {
        val clean = token.trim()
        if (!clean.startsWith("#")) return null
        val digits = clean.drop(1).takeWhile { it.isDigit() }
        if (digits.isEmpty()) return null
        val rest = clean.drop(1 + digits.length)
        if (rest.isNotEmpty() && !(rest.length >= 2 && rest.first() == '(' && rest.last() == ')')) return null
        val num = digits.toIntOrNull() ?: return null
        if (num <= 0) return null
        scoped.firstOrNull { it.originClipNumber == num }?.let { return it }
        return scoped.getOrNull(num - 1)
    }

    fun buildUniqueName(rawTitle: String, kind: VirtualMediaKind, existingNames: Set<String>): String {
        val defaultExt = when (kind) {
            VirtualMediaKind.VIDEO -> "mp4"
            VirtualMediaKind.PHOTO -> "jpg"
            VirtualMediaKind.AUDIO -> "mp3"
        }
        val cleaned = rawTitle.trim()
            .substringAfterLast('/')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "${kind.name.lowercase(Locale.US)}_asset" }

        val dotIdx = cleaned.lastIndexOf('.')
        val (baseRaw, ext) = if (dotIdx in 1 until cleaned.lastIndex && cleaned.length - dotIdx <= 6) {
            cleaned.substring(0, dotIdx).take(40) to cleaned.substring(dotIdx + 1).lowercase(Locale.US)
        } else {
            cleaned.take(40) to defaultExt
        }
        val base = baseRaw.ifBlank { "asset" }
        val lowerExisting = existingNames.map { it.lowercase(Locale.US) }.toSet()

        val firstCandidate = "$base.$ext"
        if (firstCandidate.lowercase(Locale.US) !in lowerExisting) return firstCandidate

        var n = 2
        while (n < 9999) {
            val cand = "${base}_$n.$ext"
            if (cand.lowercase(Locale.US) !in lowerExisting) return cand
            n++
        }
        return "${base}_${System.currentTimeMillis() % 10000}.$ext"
    }
}
