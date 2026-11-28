package com.neurasamu.build.neura_dub.data

import android.content.Context
import com.neurasamu.build.neura_dub.model.StudioProject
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
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DraftRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val draftsFile = File(context.filesDir, "samudub_drafts_v1.json")

    private val _drafts = MutableStateFlow<List<StudioProject>>(emptyList())
    val drafts: StateFlow<List<StudioProject>> = _drafts.asStateFlow()

    init {
        _drafts.value = readDraftsSync()
    }

    private fun readDraftsSync(): List<StudioProject> {
        return try {
            if (!draftsFile.exists()) return emptyList()
            val raw = draftsFile.readText()
            if (raw.isBlank()) return emptyList()
            json.decodeFromString<List<StudioProject>>(raw)
                .sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveOrUpdateDraft(project: StudioProject) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val updatedProject = project.copy(
                    updatedAt = System.currentTimeMillis(),
                    isDraft = true
                )
                val current = _drafts.value.toMutableList()
                val idx = current.indexOfFirst { it.id == updatedProject.id }
                if (idx >= 0) {
                    current[idx] = updatedProject
                } else {
                    current.add(0, updatedProject)
                }
                val sorted = current.sortedByDescending { it.updatedAt }
                _drafts.value = sorted
                writeAtomic(sorted)
            }
        }
    }

    suspend fun deleteDraft(projectId: String) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val filtered = _drafts.value.filterNot { it.id == projectId }
                _drafts.value = filtered
                writeAtomic(filtered)
            }
        }
    }

    private fun writeAtomic(list: List<StudioProject>) {
        try {
            val tmp = File(context.filesDir, "samudub_drafts_v1.tmp")
            tmp.writeText(json.encodeToString(list))
            if (draftsFile.exists()) {
                draftsFile.delete()
            }
            tmp.renameTo(draftsFile)
        } catch (_: Exception) {
            // Safe fallback so app never crashes on storage hiccup
        }
    }
}
