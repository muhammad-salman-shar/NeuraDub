package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.neurasamu.build.neura_dub.media.AiProjectInspector
import com.neurasamu.build.neura_dub.model.PipClipItem
import com.neurasamu.build.neura_dub.model.VideoClipItem
import com.neurasamu.build.neura_dub.model.VirtualFolder
import com.neurasamu.build.neura_dub.model.VirtualMediaKind
import com.neurasamu.build.neura_dub.model.VirtualStorageItem
import com.neurasamu.build.neura_dub.model.VirtualStorageManifest
import com.neurasamu.build.neura_dub.model.VirtualStorageUriResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VirtualStorageRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val manifestFile = File(context.filesDir, "samudub_virtual_storage_v1.json")

    private val _items = MutableStateFlow<List<VirtualStorageItem>>(emptyList())
    val items: StateFlow<List<VirtualStorageItem>> = _items.asStateFlow()

    init {
        AiProjectInspector.virtualStorageSnapshotProvider = { _items.value }
    }

    suspend fun load(): List<VirtualStorageItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = if (manifestFile.exists()) {
                runCatching {
                    json.decodeFromString<VirtualStorageManifest>(manifestFile.readText()).items
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            _items.value = loaded
            loaded
        }
    }

    suspend fun importDeviceMedia(
        folder: VirtualFolder,
        mediaItems: List<DeviceMediaItem>
    ): List<VirtualStorageItem> = withContext(Dispatchers.IO) {
        if (mediaItems.isEmpty()) return@withContext emptyList()
        mutex.withLock {
            val current = _items.value.toMutableList()
            val added = mutableListOf<VirtualStorageItem>()
            for (m in mediaItems) {
                val uriStr = m.uri.toString()
                // Avoid duplicate URI inside the same folder
                if (current.any { it.folder == folder && it.uriString == uriStr }) continue
                val probed = probeUriMetadata(
                    uri = m.uri,
                    fallbackTitle = m.title,
                    fallbackDurationMs = m.durationMs
                )
                val targetFolder = when {
                    folder == VirtualFolder.REFERENCE -> VirtualFolder.REFERENCE
                    probed.kind == VirtualMediaKind.AUDIO -> VirtualFolder.AUDIO
                    else -> VirtualFolder.MY
                }
                if (current.any { it.folder == targetFolder && it.uriString == uriStr }) continue
                val existingNames = current.filter { it.folder == targetFolder }.map { it.name }.toSet()
                val uniqueName = VirtualStorageUriResolver.buildUniqueName(probed.title, probed.kind, existingNames)
                val nextIdx = (current.count { it.folder == targetFolder } + 1)
                val idPrefix = when (targetFolder) {
                    VirtualFolder.MY -> "my"
                    VirtualFolder.AUDIO -> "aud"
                    VirtualFolder.REFERENCE -> "ref"
                }
                val nextOrigin = if (targetFolder == VirtualFolder.MY || targetFolder == VirtualFolder.AUDIO) {
                    (current.filter { it.folder == targetFolder }.maxOfOrNull { it.originClipNumber } ?: 0) + 1
                } else 0
                val item = VirtualStorageItem(
                    id = "${idPrefix}_${System.currentTimeMillis() % 1_000_000L}_$nextIdx",
                    folder = targetFolder,
                    name = uniqueName,
                    uriString = uriStr,
                    kind = probed.kind,
                    durationMs = probed.durationMs,
                    width = probed.width,
                    height = probed.height,
                    sizeBytes = probed.sizeBytes,
                    addedAtMs = System.currentTimeMillis(),
                    isInternalCopy = false,
                    originClipNumber = nextOrigin
                )
                current += item
                added += item
            }
            if (added.isNotEmpty()) {
                persistLocked(current)
            }
            added
        }
    }

    suspend fun importDocumentUris(
        folder: VirtualFolder,
        uris: List<Uri>
    ): List<VirtualStorageItem> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        mutex.withLock {
            val current = _items.value.toMutableList()
            val added = mutableListOf<VirtualStorageItem>()
            for (uri in uris) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val uriStr = uri.toString()
                if (current.any { it.folder == folder && it.uriString == uriStr }) continue
                val probed = probeUriMetadata(uri = uri, fallbackTitle = "", fallbackDurationMs = 0L)
                val targetFolder = when {
                    folder == VirtualFolder.REFERENCE -> VirtualFolder.REFERENCE
                    probed.kind == VirtualMediaKind.AUDIO -> VirtualFolder.AUDIO
                    else -> VirtualFolder.MY
                }
                if (current.any { it.folder == targetFolder && it.uriString == uriStr }) continue
                val existingNames = current.filter { it.folder == targetFolder }.map { it.name }.toSet()
                val uniqueName = VirtualStorageUriResolver.buildUniqueName(probed.title, probed.kind, existingNames)
                val nextIdx = (current.count { it.folder == targetFolder } + 1)
                val idPrefix = when (targetFolder) {
                    VirtualFolder.MY -> "my"
                    VirtualFolder.AUDIO -> "aud"
                    VirtualFolder.REFERENCE -> "ref"
                }
                val nextOrigin = if (targetFolder == VirtualFolder.MY || targetFolder == VirtualFolder.AUDIO) {
                    (current.filter { it.folder == targetFolder }.maxOfOrNull { it.originClipNumber } ?: 0) + 1
                } else 0
                val item = VirtualStorageItem(
                    id = "${idPrefix}_${System.currentTimeMillis() % 1_000_000L}_$nextIdx",
                    folder = targetFolder,
                    name = uniqueName,
                    uriString = uriStr,
                    kind = probed.kind,
                    durationMs = probed.durationMs,
                    width = probed.width,
                    height = probed.height,
                    sizeBytes = probed.sizeBytes,
                    addedAtMs = System.currentTimeMillis(),
                    isInternalCopy = false,
                    originClipNumber = nextOrigin
                )
                current += item
                added += item
            }
            if (added.isNotEmpty()) {
                persistLocked(current)
            }
            added
        }
    }

    suspend fun removeItem(itemId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _items.value.filterNot { it.id == itemId }
            if (next.size != _items.value.size) {
                persistLocked(next)
            }
        }
    }

    suspend fun renameItem(itemId: String, rawNewName: String): VirtualStorageItem? = withContext(Dispatchers.IO) {
        val cleanInput = rawNewName.trim()
        if (cleanInput.isEmpty()) return@withContext null
        mutex.withLock {
            val current = _items.value.toMutableList()
            val idx = current.indexOfFirst { it.id == itemId }
            if (idx < 0) return@withContext null
            val target = current[idx]
            val existingOtherNames = current.filter { it.folder == target.folder && it.id != itemId }.map { it.name }.toSet()
            val unique = VirtualStorageUriResolver.buildUniqueName(cleanInput, target.kind, existingOtherNames)
            val updated = target.copy(name = unique)
            current[idx] = updated
            persistLocked(current)
            updated
        }
    }

    suspend fun clearFolder(folder: VirtualFolder, kindFilter: VirtualMediaKind? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _items.value.filterNot {
                it.folder == folder && (kindFilter == null || it.kind == kindFilter)
            }
            if (next.size != _items.value.size) {
                persistLocked(next)
            }
        }
    }

    suspend fun clearAutoSyncedSessionItems() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _items.value
                .filterNot { it.isAutoSyncedFromSession }
                .map { if (it.timelineSlots.isNotEmpty()) it.copy(timelineSlots = emptyList()) else it }
            if (next != _items.value) {
                persistLocked(next)
            }
        }
    }

    suspend fun syncProjectPipsToMyClips(pips: List<PipClipItem>) = withContext(Dispatchers.IO) {
        if (pips.isEmpty()) return@withContext
        mutex.withLock {
            val current = _items.value.toMutableList()
            var nextOrigin = current.filter { it.folder == VirtualFolder.MY }.maxOfOrNull { it.originClipNumber } ?: 0
            var changed = false
            for (pip in pips) {
                val uriStr = pip.uriString.trim()
                if (uriStr.isBlank()) continue
                if (current.any { it.folder == VirtualFolder.MY && it.uriString == uriStr }) continue
                nextOrigin += 1
                val kind = if (pip.isPhoto) VirtualMediaKind.PHOTO else VirtualMediaKind.VIDEO
                val existingNames = current.filter { it.folder == VirtualFolder.MY }.map { it.name }.toSet()
                val uniqueName = VirtualStorageUriResolver.buildUniqueName(pip.label.ifBlank { "pip_$nextOrigin" }, kind, existingNames)
                current += VirtualStorageItem(
                    id = "my_${System.currentTimeMillis() % 1_000_000L}_p$nextOrigin",
                    folder = VirtualFolder.MY,
                    name = uniqueName,
                    uriString = uriStr,
                    kind = kind,
                    durationMs = pip.sourceDurationMs.coerceAtLeast(pip.durationMs),
                    addedAtMs = System.currentTimeMillis(),
                    isInternalCopy = false,
                    originClipNumber = nextOrigin,
                    isAutoSyncedFromSession = true
                )
                changed = true
            }
            if (changed) persistLocked(current)
        }
    }

    fun resolveUri(raw: String?): VirtualStorageItem? =
        VirtualStorageUriResolver.resolve(raw, _items.value)

    /**
     * Build 44: Auto-registers timeline clips into My Clips (`VirtualFolder.MY`) with persistent
     * origin numbers (#1, #2...) and updates every item's live timeline slot indices so moves
     * display as #1(03) and repeats as #1(01,05).
     */
    suspend fun syncProjectTimelineToMyClips(
        clips: List<VideoClipItem>
    ): Map<String, Int> = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext emptyMap()
        mutex.withLock {
            val current = _items.value.toMutableList()
            var nextOrigin = maxOf(
                current.filter { it.folder == VirtualFolder.MY }.maxOfOrNull { it.originClipNumber } ?: 0,
                clips.maxOfOrNull { it.originSlotNumber } ?: 0
            )
            for (i in current.indices) {
                val it = current[i]
                if (it.folder == VirtualFolder.MY && it.originClipNumber <= 0) {
                    nextOrigin += 1
                    current[i] = it.copy(originClipNumber = nextOrigin)
                }
            }

            val slotsByItemId = mutableMapOf<String, MutableList<Int>>()
            val assignedOriginByClipId = mutableMapOf<String, Int>()

            clips.forEachIndexed { idx, clip ->
                val slot1 = idx + 1
                val uriStr = clip.uriString?.trim().orEmpty()
                if (uriStr.isBlank()) {
                    assignedOriginByClipId[clip.id] = if (clip.originSlotNumber > 0) clip.originSlotNumber else slot1
                    return@forEachIndexed
                }
                var existingIdx = current.indexOfFirst { it.folder == VirtualFolder.MY && it.uriString == uriStr }
                if (existingIdx < 0 && clip.originSlotNumber > 0) {
                    existingIdx = current.indexOfFirst {
                        it.folder == VirtualFolder.MY && it.originClipNumber == clip.originSlotNumber && it.uriString == uriStr
                    }
                }
                val item = if (existingIdx >= 0) {
                    val found = current[existingIdx]
                    val resolvedOrigin = when {
                        found.originClipNumber > 0 -> found.originClipNumber
                        clip.originSlotNumber > 0 -> clip.originSlotNumber
                        else -> {
                            nextOrigin += 1
                            nextOrigin
                        }
                    }
                    if (resolvedOrigin != found.originClipNumber) {
                        val updatedItem = found.copy(originClipNumber = resolvedOrigin)
                        current[existingIdx] = updatedItem
                        updatedItem
                    } else found
                } else {
                    val resolvedOrigin = if (clip.originSlotNumber > 0) {
                        nextOrigin = maxOf(nextOrigin, clip.originSlotNumber)
                        clip.originSlotNumber
                    } else {
                        nextOrigin += 1
                        nextOrigin
                    }
                    val kind = if (clip.isPhoto) VirtualMediaKind.PHOTO else VirtualMediaKind.VIDEO
                    val existingNames = current.filter { it.folder == VirtualFolder.MY }.map { it.name }.toSet()
                    val uniqueName = VirtualStorageUriResolver.buildUniqueName(clip.label, kind, existingNames)
                    val newItem = VirtualStorageItem(
                        id = "my_${System.currentTimeMillis() % 1_000_000L}_${resolvedOrigin}",
                        folder = VirtualFolder.MY,
                        name = uniqueName,
                        uriString = uriStr,
                        kind = kind,
                        durationMs = clip.durationMs.coerceAtLeast(0L),
                        width = clip.width.coerceAtLeast(0),
                        height = clip.height.coerceAtLeast(0),
                        addedAtMs = System.currentTimeMillis(),
                        isInternalCopy = false,
                        originClipNumber = resolvedOrigin,
                        timelineSlots = listOf(slot1),
                        isAutoSyncedFromSession = true
                    )
                    current += newItem
                    newItem
                }
                slotsByItemId.getOrPut(item.id) { mutableListOf() }.add(slot1)
                assignedOriginByClipId[clip.id] = item.originClipNumber
            }

            for (i in current.indices) {
                val it = current[i]
                if (it.folder == VirtualFolder.MY) {
                    val newSlots = slotsByItemId[it.id]?.distinct()?.sorted() ?: emptyList()
                    if (it.timelineSlots != newSlots) {
                        current[i] = it.copy(timelineSlots = newSlots)
                    }
                }
            }

            if (current != _items.value) {
                persistLocked(current)
            }
            assignedOriginByClipId
        }
    }

    /**
     * Build 44: Registers an audio file/URI into Virtual Storage Audio folder (`storage://audio/...`).
     */
    suspend fun registerAudioToVirtualStorage(
        uriString: String,
        title: String,
        durationMs: Long,
        isAutoSynced: Boolean = true
    ): VirtualStorageItem? = withContext(Dispatchers.IO) {
        val cleanUri = uriString.trim()
        if (cleanUri.isBlank()) return@withContext null
        mutex.withLock {
            val current = _items.value.toMutableList()
            current.firstOrNull { it.folder == VirtualFolder.AUDIO && it.uriString == cleanUri }?.let { return@withLock it }
            val existingNames = current.filter { it.folder == VirtualFolder.AUDIO }.map { it.name }.toSet()
            val uniqueName = VirtualStorageUriResolver.buildUniqueName(
                title.ifBlank { "audio_track" },
                VirtualMediaKind.AUDIO,
                existingNames
            )
            val nextOrigin = (current.filter { it.folder == VirtualFolder.AUDIO }.maxOfOrNull { it.originClipNumber } ?: 0) + 1
            val item = VirtualStorageItem(
                id = "aud_${System.currentTimeMillis() % 1_000_000L}_$nextOrigin",
                folder = VirtualFolder.AUDIO,
                name = uniqueName,
                uriString = cleanUri,
                kind = VirtualMediaKind.AUDIO,
                durationMs = durationMs.coerceAtLeast(0L),
                addedAtMs = System.currentTimeMillis(),
                isInternalCopy = false,
                originClipNumber = nextOrigin,
                isAutoSyncedFromSession = isAutoSynced
            )
            current += item
            persistLocked(current)
            item
        }
    }

    private fun persistLocked(next: List<VirtualStorageItem>) {
        _items.value = next
        runCatching {
            val payload = json.encodeToString(VirtualStorageManifest(items = next))
            val tmp = File(context.filesDir, "samudub_virtual_storage_v1.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(manifestFile)) {
                manifestFile.writeText(payload)
                tmp.delete()
            }
        }
    }

    private data class ProbedMeta(
        val title: String,
        val kind: VirtualMediaKind,
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val sizeBytes: Long
    )

    private fun probeUriMetadata(uri: Uri, fallbackTitle: String, fallbackDurationMs: Long): ProbedMeta {
        var displayName = fallbackTitle.trim()
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && displayName.isBlank()) {
                        displayName = cursor.getString(nameIdx).orEmpty()
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        val mime = runCatching { context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US) }.getOrDefault("")
        val lowerName = (displayName.ifBlank { uri.lastPathSegment.orEmpty() }).lowercase(Locale.US)
        val kind = when {
            mime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> VirtualMediaKind.PHOTO
            mime.startsWith("audio/") || lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") ||
                lowerName.endsWith(".m4a") || lowerName.endsWith(".aac") || lowerName.endsWith(".ogg") -> VirtualMediaKind.AUDIO
            else -> VirtualMediaKind.VIDEO
        }

        var width = 0
        var height = 0
        var durMs = fallbackDurationMs.coerceAtLeast(0L)

        if (kind == VirtualMediaKind.PHOTO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, opts)
                    width = opts.outWidth.coerceAtLeast(0)
                    height = opts.outHeight.coerceAtLeast(0)
                }
            }
            if (durMs <= 0L) durMs = 3_000L
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (d > 0L) durMs = d
                if (kind == VirtualMediaKind.VIDEO) {
                    val rw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val rh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (rot == 90 || rot == 270) {
                        width = rh
                        height = rw
                    } else {
                        width = rw
                        height = rh
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        return ProbedMeta(
            title = displayName.ifBlank { "${kind.name.lowercase(Locale.US)}_file" },
            kind = kind,
            durationMs = durMs,
            width = width,
            height = height,
            sizeBytes = sizeBytes
        )
    }
}
