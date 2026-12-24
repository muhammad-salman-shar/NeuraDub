package com.neurasamu.build.neura_dub.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Build 20: Hardware-backed Android Keystore AES-256-GCM vault for BYOK API keys (minSdk 26+, 0 extra deps).
 * Raw API keys are never written to plaintext JSON manifests.
 */
@Singleton
class AiKeystoreVault @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "neura_dub_ai_byok_aes_v1"
        private const val PREFS_NAME = "samudub_ai_keys_enc_v1"
        private const val GCM_TAG_BITS = 128
        private const val IV_PREFIX_SEP = ":"

        fun maskApiKey(rawKey: String): String {
            val k = rawKey.trim()
            if (k.isEmpty()) return ""
            if (k.length <= 8) return "${k.take(2)}***${k.takeLast(2)}"
            return "${k.take(4)}…${k.takeLast(4)}"
        }
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveApiKey(profileId: String, rawApiKey: String): Boolean {
        val cleaned = rawApiKey.trim()
        if (profileId.isBlank()) return false
        if (cleaned.isEmpty()) {
            deleteApiKey(profileId)
            return true
        }
        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(cleaned.toByteArray(StandardCharsets.UTF_8))
            val packed = Base64.encodeToString(iv, Base64.NO_WRAP) +
                IV_PREFIX_SEP +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString("k_$profileId", packed).apply()
            true
        }.getOrDefault(false)
    }

    fun readApiKey(profileId: String): String {
        if (profileId.isBlank()) return ""
        val packed = prefs.getString("k_$profileId", null) ?: return ""
        return runCatching {
            val parts = packed.split(IV_PREFIX_SEP)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    fun hasApiKey(profileId: String): Boolean = readApiKey(profileId).isNotBlank()

    fun deleteApiKey(profileId: String) {
        if (profileId.isBlank()) return
        prefs.edit().remove("k_$profileId").apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }
}
