package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.net.Uri
import com.neurasamu.build.neura_dub.model.MusicLibraryItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private val libraryDir = File(context.filesDir, "music_library").apply { mkdirs() }
    private val indexFile = File(libraryDir, "library_index.json")

    private val _libraryItems = MutableStateFlow<List<MusicLibraryItem>>(emptyList())
    val libraryItems: StateFlow<List<MusicLibraryItem>> = _libraryItems.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        try {
            if (!indexFile.exists()) return
            val raw = indexFile.readText()
            val parsed = json.decodeFromString<List<MusicLibraryItem>>(raw)
                .filter { File(it.localFilePath).exists() }
                .sortedByDescending { it.addedAtMs }
            _libraryItems.value = parsed
        } catch (_: Exception) {
            _libraryItems.value = emptyList()
        }
    }

    private fun persistToDisk(items: List<MusicLibraryItem>) {
        try {
            indexFile.writeText(json.encodeToString(items))
        } catch (_: Exception) {
        }
    }

    suspend fun importAudioUriToLibrary(uri: Uri): MusicLibraryItem? = withContext(Dispatchers.IO) {
        try {
            val (displayName, durationMs) = MediaMetadataHelper.extractMediaInfo(
                context = context,
                uri = uri,
                fallbackName = "Track_${System.currentTimeMillis() % 10000}.m4a",
                fallbackDurationMs = 10_000L
            )
            val ext = displayName.substringAfterLast('.', "m4a").lowercase().take(5)
            val safeId = UUID.randomUUID().toString()
            val destFile = File(libraryDir, "lib_${safeId}.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            } ?: return@withContext null

            if (!destFile.exists() || destFile.length() == 0L) return@withContext null

            val resolvedDur = MediaMetadataHelper.extractMediaInfo(
                context = context,
                uri = Uri.fromFile(destFile),
                fallbackName = displayName,
                fallbackDurationMs = durationMs
            ).second

            val item = MusicLibraryItem(
                id = safeId,
                title = displayName.substringBeforeLast('.').ifBlank { displayName },
                localFilePath = destFile.absolutePath,
                durationMs = resolvedDur.coerceAtLeast(500L),
                addedAtMs = System.currentTimeMillis()
            )

            val updated = listOf(item) + _libraryItems.value
            _libraryItems.value = updated
            persistToDisk(updated)
            item
        } catch (_: Exception) {
            null
        }
    }
}
