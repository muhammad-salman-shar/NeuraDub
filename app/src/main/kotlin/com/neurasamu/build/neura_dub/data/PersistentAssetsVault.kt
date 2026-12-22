package com.neurasamu.build.neura_dub.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.neurasamu.build.neura_dub.media.SavedTextAnimPreset
import com.neurasamu.build.neura_dub.media.SavedTextStylePreset
import com.neurasamu.build.neura_dub.model.SavedEffectsPreset
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

@Serializable
data class NeuraDubVaultBundle(
    val schemaVersion: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val effectsPresets: List<SavedEffectsPreset> = emptyList(),
    val textStylePresets: List<SavedTextStylePreset> = emptyList(),
    val textAnimPresets: List<SavedTextAnimPreset> = emptyList()
)

data class VaultRestoreSummary(
    val effectsCount: Int,
    val stylesCount: Int,
    val animsCount: Int
) {
    val total: Int get() = effectsCount + stylesCount + animsCount
}

/**
 * Uninstall-safe persistent vault for user-created effects, templates, text styles & animations.
 * Mirrors JSON automatically to Download/NeuraDub_Vault/neuradub_vault_v1.json via MediaStore.Downloads
 * (survives app uninstall on Android 10-15) and restores automatically on reinstall or via 1-tap file pick.
 */
object PersistentAssetsVault {

    private const val VAULT_FILENAME = "neuradub_vault_v1.json"
    private const val VAULT_SUBDIR = "NeuraDub_Vault"
    private const val EFFECTS_FILE = "neuradub_saved_effects_presets.json"
    private const val STYLE_PREFS = "samudub_text_style_presets_v1"
    private const val STYLE_KEY = "saved_presets_json"
    private const val ANIM_PREFS = "samudub_text_anim_presets_v1"
    private const val ANIM_KEY = "saved_anim_presets_json"

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun syncAllToExternalStorageAsync(context: Context) {
        val appCtx = context.applicationContext
        ioExecutor.execute {
            runCatching { writeVaultNow(appCtx) }
        }
    }

    fun readLocalBundle(context: Context): NeuraDubVaultBundle {
        val effects = readLocalEffects(context)
        val styles = readLocalStyles(context)
        val anims = readLocalAnims(context)
        return NeuraDubVaultBundle(
            updatedAtMs = System.currentTimeMillis(),
            effectsPresets = effects,
            textStylePresets = styles,
            textAnimPresets = anims
        )
    }

    fun writeVaultNow(context: Context): Boolean {
        val bundle = readLocalBundle(context)
        if (bundle.effectsPresets.isEmpty() && bundle.textStylePresets.isEmpty() && bundle.textAnimPresets.isEmpty()) {
            return false
        }
        val payload = json.encodeToString(bundle)
        var wroteAny = false

        // 1. Android 10+ Scoped Storage public Downloads/NeuraDub_Vault (zero extra permissions, survives uninstall)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wroteAny = writeToMediaStoreDownloads(context, payload) || wroteAny
        }

        // 2. Direct public Documents/NeuraDub_Vault fallback (works on API < 29 and devices allowing direct access)
        runCatching {
            @Suppress("DEPRECATION")
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val vaultDir = File(docsDir, VAULT_SUBDIR).apply { mkdirs() }
            val outFile = File(vaultDir, VAULT_FILENAME)
            val tmp = File(vaultDir, "$VAULT_FILENAME.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(outFile)) {
                outFile.writeText(payload)
                tmp.delete()
            }
            wroteAny = true
        }
        return wroteAny
    }

    /**
     * Runs once on startup: if local stores are empty (fresh reinstall), searches shared storage
     * (MediaStore Downloads + Documents/NeuraDub_Vault) and automatically merges everything back.
     */
    fun autoRestoreIfEmpty(context: Context): VaultRestoreSummary {
        val local = readLocalBundle(context)
        val rawExternal = findExternalVaultJson(context) ?: return VaultRestoreSummary(0, 0, 0)
        val external = runCatching { json.decodeFromString<NeuraDubVaultBundle>(rawExternal) }.getOrNull()
            ?: return VaultRestoreSummary(0, 0, 0)

        if (local.effectsPresets.isNotEmpty() && local.textStylePresets.isNotEmpty() && local.textAnimPresets.isNotEmpty()) {
            return VaultRestoreSummary(0, 0, 0)
        }
        return mergeIntoLocalStores(context, external)
    }

    /**
     * Explicit 1-tap restore when user picks neuradub_vault_v1.json from Download/NeuraDub_Vault
     * after a clean reinstall (bypasses Android 11+ cross-UID Scoped Storage restriction).
     */
    fun restoreFromUri(context: Context, uri: Uri): VaultRestoreSummary? {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        val bundle = runCatching { json.decodeFromString<NeuraDubVaultBundle>(raw) }.getOrNull()
            ?: return null

        val summary = mergeIntoLocalStores(context, bundle)
        syncAllToExternalStorageAsync(context)
        return summary
    }

    private fun mergeIntoLocalStores(context: Context, incoming: NeuraDubVaultBundle): VaultRestoreSummary {
        val existingEffects = readLocalEffects(context)
        val existingEffectIds = existingEffects.map { it.id }.toSet()
        val newEffects = incoming.effectsPresets.filter { it.id !in existingEffectIds }
        if (newEffects.isNotEmpty()) {
            val merged = (existingEffects + newEffects).sortedByDescending { it.createdAtMs }.take(80)
            val f = File(context.filesDir, EFFECTS_FILE)
            val tmp = File(context.filesDir, "$EFFECTS_FILE.tmp")
            tmp.writeText(json.encodeToString(merged))
            if (!tmp.renameTo(f)) {
                f.writeText(json.encodeToString(merged))
                tmp.delete()
            }
        }

        val existingStyles = readLocalStyles(context)
        val existingStyleIds = existingStyles.map { it.id }.toSet()
        val newStyles = incoming.textStylePresets.filter { it.id !in existingStyleIds }
        if (newStyles.isNotEmpty()) {
            val merged = (existingStyles + newStyles).take(60)
            context.getSharedPreferences(STYLE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(STYLE_KEY, json.encodeToString(merged))
                .apply()
        }

        val existingAnims = readLocalAnims(context)
        val existingAnimIds = existingAnims.map { it.id }.toSet()
        val newAnims = incoming.textAnimPresets.filter { it.id !in existingAnimIds }
        if (newAnims.isNotEmpty()) {
            val merged = (existingAnims + newAnims).take(60)
            context.getSharedPreferences(ANIM_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(ANIM_KEY, json.encodeToString(merged))
                .apply()
        }

        return VaultRestoreSummary(
            effectsCount = newEffects.size,
            stylesCount = newStyles.size,
            animsCount = newAnims.size
        )
    }

    private fun writeToMediaStoreDownloads(context: Context, payload: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relPath = "${Environment.DIRECTORY_DOWNLOADS}/$VAULT_SUBDIR/"

        // 1. Try overwriting existing file owned by current install
        val existingUri = queryLatestVaultUri(context)
        if (existingUri != null) {
            val overwritten = runCatching {
                resolver.openOutputStream(existingUri, "wt")?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            if (overwritten) return true
        }

        // 2. Insert a fresh vault file in Download/NeuraDub_Vault/
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, VAULT_FILENAME)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        }.getOrDefault(false)
    }

    private fun queryLatestVaultUri(context: Context): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("neuradub_vault_v1%.json")
        val sort = "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        return runCatching {
            context.contentResolver.query(collection, projection, selection, args, sort)?.use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(MediaStore.Downloads._ID))
                    ContentUris.withAppendedId(collection, id)
                } else null
            }
        }.getOrNull()
    }

    private fun findExternalVaultJson(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = queryLatestVaultUri(context)
            if (uri != null) {
                val txt = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return runCatching {
            @Suppress("DEPRECATION")
            val docsFile = File(
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), VAULT_SUBDIR),
                VAULT_FILENAME
            )
            if (docsFile.exists() && docsFile.canRead()) docsFile.readText().takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    private fun readLocalEffects(context: Context): List<SavedEffectsPreset> {
        val f = File(context.filesDir, EFFECTS_FILE)
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<SavedEffectsPreset>>(f.readText()) }.getOrDefault(emptyList())
    }

    private fun readLocalStyles(context: Context): List<SavedTextStylePreset> {
        val raw = context.getSharedPreferences(STYLE_PREFS, Context.MODE_PRIVATE)
            .getString(STYLE_KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedTextStylePreset>>(raw) }.getOrDefault(emptyList())
    }

    private fun readLocalAnims(context: Context): List<SavedTextAnimPreset> {
        val raw = context.getSharedPreferences(ANIM_PREFS, Context.MODE_PRIVATE)
            .getString(ANIM_KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedTextAnimPreset>>(raw) }.getOrDefault(emptyList())
    }
}
