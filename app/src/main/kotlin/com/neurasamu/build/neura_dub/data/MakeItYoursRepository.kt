package com.neurasamu.build.neura_dub.data

import android.content.Context
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplate
import com.neurasamu.build.neura_dub.model.MakeItYoursTemplateStore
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
class MakeItYoursRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val mutex = Mutex()
    private val storeFile = File(context.filesDir, "samudub_make_it_yours_templates_v1.json")

    private val _templates = MutableStateFlow<List<MakeItYoursTemplate>>(emptyList())
    val templates: StateFlow<List<MakeItYoursTemplate>> = _templates.asStateFlow()

    suspend fun load(): List<MakeItYoursTemplate> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = if (storeFile.exists()) {
                runCatching {
                    json.decodeFromString<MakeItYoursTemplateStore>(storeFile.readText()).templates
                }.getOrDefault(emptyList())
            } else emptyList()
            _templates.value = loaded
            loaded
        }
    }

    suspend fun saveTemplate(template: MakeItYoursTemplate) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = listOf(template) + _templates.value.filterNot { it.id == template.id }
            persistLocked(next.take(60))
        }
    }

    suspend fun deleteTemplate(templateId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = _templates.value.filterNot { it.id == templateId }
            if (next.size != _templates.value.size) {
                persistLocked(next)
            }
        }
    }

    private fun persistLocked(next: List<MakeItYoursTemplate>) {
        _templates.value = next
        runCatching {
            val payload = json.encodeToString(MakeItYoursTemplateStore(templates = next))
            val tmp = File(context.filesDir, "samudub_make_it_yours_templates_v1.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(payload)
                tmp.delete()
            }
        }
    }
}
