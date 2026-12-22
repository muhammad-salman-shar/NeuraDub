package com.neurasamu.build.neura_dub.data

import android.content.Context
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EffectsPresetRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private fun storeFile(): File = File(context.filesDir, "neuradub_saved_effects_presets.json")

    suspend fun loadPresets(): List<SavedEffectsPreset> = withContext(Dispatchers.IO) {
        val f = storeFile()
        if (!f.exists()) return@withContext emptyList()
        try {
            json.decodeFromString<List<SavedEffectsPreset>>(f.readText())
                .sortedByDescending { it.createdAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun savePreset(preset: SavedEffectsPreset): List<SavedEffectsPreset> = withContext(Dispatchers.IO) {
        val current = loadPresets().filterNot { it.id == preset.id }
        val updated = (listOf(preset) + current).take(40)
        writeAtomic(updated)
        updated
    }

    suspend fun deletePreset(id: String): List<SavedEffectsPreset> = withContext(Dispatchers.IO) {
        val updated = loadPresets().filterNot { it.id == id }
        writeAtomic(updated)
        updated
    }

    private fun writeAtomic(list: List<SavedEffectsPreset>) {
        val f = storeFile()
        val tmp = File(context.filesDir, "neuradub_saved_effects_presets.tmp")
        tmp.writeText(json.encodeToString(list))
        if (!tmp.renameTo(f)) {
            f.writeText(json.encodeToString(list))
            tmp.delete()
        }
        PersistentAssetsVault.syncAllToExternalStorageAsync(context)
    }
}
