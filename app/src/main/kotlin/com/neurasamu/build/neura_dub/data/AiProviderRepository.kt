package com.neurasamu.build.neura_dub.data

import android.content.Context
import com.neurasamu.build.neura_dub.media.ai.AiProviderClient
import com.neurasamu.build.neura_dub.model.AiDiscoveryResult
import com.neurasamu.build.neura_dub.model.AiProviderProfile
import com.neurasamu.build.neura_dub.model.AiProviderStoreManifest
import com.neurasamu.build.neura_dub.model.AiProviderType
import com.neurasamu.build.neura_dub.model.AiProviderUiState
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
class AiProviderRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keystoreVault: AiKeystoreVault
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val storeFile = File(context.filesDir, "samudub_ai_providers_v1.json")

    private val _uiState = MutableStateFlow(AiProviderUiState())
    val uiState: StateFlow<AiProviderUiState> = _uiState.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val manifest = if (storeFile.exists()) {
                runCatching {
                    json.decodeFromString<AiProviderStoreManifest>(storeFile.readText())
                }.getOrDefault(AiProviderStoreManifest())
            } else {
                AiProviderStoreManifest()
            }
            val activeId = manifest.activeProfileId.ifBlank { manifest.profiles.firstOrNull()?.id.orEmpty() }
            _uiState.value = _uiState.value.copy(
                profiles = manifest.profiles,
                activeProfileId = activeId
            )
        }
    }

    suspend fun saveProfileAndDiscover(
        profileId: String?,
        name: String,
        providerType: AiProviderType,
        baseUrl: String,
        rawApiKeyInput: String
    ): AiDiscoveryResult {
        val normUrl = AiProviderClient.normalizeBaseUrl(baseUrl, providerType)
        val cleanName = name.trim().ifBlank { providerType.displayLabel }
        val resolvedId = profileId?.takeIf { it.isNotBlank() }
            ?: "prov_${System.currentTimeMillis() % 1_000_000L}"

        val effectiveKey = if (rawApiKeyInput.isNotBlank()) {
            keystoreVault.saveApiKey(resolvedId, rawApiKeyInput.trim())
            rawApiKeyInput.trim()
        } else {
            keystoreVault.readApiKey(resolvedId)
        }
        val keyMask = AiKeystoreVault.maskApiKey(effectiveKey)

        mutex.withLock {
            val prev = _uiState.value.profiles.toMutableList()
            val idx = prev.indexOfFirst { it.id == resolvedId }
            val nextProfile = if (idx >= 0) {
                prev[idx].copy(
                    name = cleanName,
                    providerType = providerType,
                    baseUrl = normUrl,
                    apiKeyMask = keyMask.ifBlank { prev[idx].apiKeyMask }
                )
            } else {
                AiProviderProfile(
                    id = resolvedId,
                    name = cleanName,
                    providerType = providerType,
                    baseUrl = normUrl,
                    apiKeyMask = keyMask
                )
            }
            if (idx >= 0) prev[idx] = nextProfile else prev += nextProfile
            persistLocked(prev, resolvedId)
            _uiState.value = _uiState.value.copy(
                profiles = prev,
                activeProfileId = resolvedId,
                isDiscovering = true
            )
        }

        val discovery = AiProviderClient.discoverLiveModels(
            providerType = providerType,
            baseUrl = normUrl,
            apiKey = effectiveKey
        )

        mutex.withLock {
            val prev = _uiState.value.profiles.toMutableList()
            val idx = prev.indexOfFirst { it.id == resolvedId }
            if (idx >= 0 && discovery.success) {
                val cur = prev[idx]
                val chosenModel = if (discovery.models.any { it.id == cur.selectedModelId }) {
                    cur.selectedModelId
                } else {
                    discovery.models.firstOrNull { it.supportsVision && it.supportsTools }?.id
                        ?: discovery.models.firstOrNull()?.id.orEmpty()
                }
                prev[idx] = cur.copy(
                    selectedModelId = chosenModel,
                    lastVerifiedAtMs = System.currentTimeMillis(),
                    lastModelCount = discovery.models.size
                )
                persistLocked(prev, resolvedId)
            }
            _uiState.value = _uiState.value.copy(
                profiles = prev,
                activeProfileId = resolvedId,
                discoveredModels = if (discovery.success) discovery.models else _uiState.value.discoveredModels,
                isDiscovering = false,
                lastDiscovery = discovery,
                liveQuota = discovery.quota ?: _uiState.value.liveQuota
            )
        }
        return discovery
    }

    suspend fun refreshActiveProvider(): AiDiscoveryResult? {
        val active = _uiState.value.activeProfile ?: return null
        return saveProfileAndDiscover(
            profileId = active.id,
            name = active.name,
            providerType = active.providerType,
            baseUrl = active.baseUrl,
            rawApiKeyInput = ""
        )
    }

    suspend fun selectProfile(profileId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (_uiState.value.profiles.none { it.id == profileId }) return@withLock
            persistLocked(_uiState.value.profiles, profileId)
            _uiState.value = _uiState.value.copy(
                activeProfileId = profileId,
                discoveredModels = emptyList(),
                lastDiscovery = null,
                liveQuota = null
            )
        }
    }

    suspend fun selectModel(modelId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val activeId = _uiState.value.activeProfileId
            val list = _uiState.value.profiles.toMutableList()
            val idx = list.indexOfFirst { it.id == activeId }
            if (idx < 0) return@withLock
            list[idx] = list[idx].copy(selectedModelId = modelId.trim())
            persistLocked(list, activeId)
            _uiState.value = _uiState.value.copy(profiles = list)
        }
    }

    suspend fun deleteProfile(profileId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            keystoreVault.deleteApiKey(profileId)
            val nextList = _uiState.value.profiles.filterNot { it.id == profileId }
            val nextActive = if (_uiState.value.activeProfileId == profileId) {
                nextList.firstOrNull()?.id.orEmpty()
            } else {
                _uiState.value.activeProfileId
            }
            persistLocked(nextList, nextActive)
            _uiState.value = _uiState.value.copy(
                profiles = nextList,
                activeProfileId = nextActive,
                discoveredModels = if (nextActive != _uiState.value.activeProfileId) emptyList() else _uiState.value.discoveredModels,
                lastDiscovery = null,
                liveQuota = null
            )
        }
    }

    fun readActiveApiKey(): String {
        val activeId = _uiState.value.activeProfile?.id.orEmpty()
        return if (activeId.isNotBlank()) keystoreVault.readApiKey(activeId) else ""
    }

    private fun persistLocked(profiles: List<AiProviderProfile>, activeId: String) {
        runCatching {
            val payload = json.encodeToString(
                AiProviderStoreManifest(activeProfileId = activeId, profiles = profiles)
            )
            val tmp = File(context.filesDir, "samudub_ai_providers_v1.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(payload)
                tmp.delete()
            }
        }
    }
}
