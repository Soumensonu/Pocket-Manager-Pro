package com.example.domain.aiimport

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class GeminiModelOption(
    val id: String,
    val displayName: String
)

sealed interface ApiKeyReadResult {
    data class Success(val apiKey: String) : ApiKeyReadResult
    data object Missing : ApiKeyReadResult
    data object Invalidated : ApiKeyReadResult
}

/**
 * Stores the user's Gemini API key encrypted with Android Keystore AES-256-GCM
 * inside dedicated SharedPreferences ("gemini_ai_prefs"). Never logged and
 * never included in ExportBackupManager JSON backups.
 */
class GeminiAiConfigStore(
    context: Context
) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    companion object {
        const val PREFS_NAME = "gemini_ai_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "pm_gemini_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128

        private const val KEY_CIPHERTEXT = "api_key_ciphertext"
        private const val KEY_IV = "api_key_iv"
        private const val KEY_HINT = "api_key_hint"
        private const val KEY_INVALIDATED = "api_key_invalidated"
        private const val KEY_SELECTED_MODEL = "selected_model_id"
        private const val KEY_CACHED_MODELS = "cached_models_json"
        private const val KEY_AUTO_SAVE_LOW_RISK = "assistant_auto_save_low_risk"
        private const val KEY_SHARE_LIVE_AMOUNTS = "assistant_share_live_amounts"

        fun sanitizeModelId(raw: String): String =
            raw.trim().removePrefix("models/").trim()

        private fun buildMaskHint(apiKey: String): String {
            val tail = if (apiKey.length >= 4) apiKey.takeLast(4) else apiKey
            return "••••$tail"
        }
    }

    fun hasApiKey(): Boolean {
        val ct = prefs.getString(KEY_CIPHERTEXT, null)
        val iv = prefs.getString(KEY_IV, null)
        return !ct.isNullOrBlank() && !iv.isNullOrBlank() && !isKeyInvalidated()
    }

    fun isKeyInvalidated(): Boolean =
        prefs.getBoolean(KEY_INVALIDATED, false)

    fun getApiKeyHint(): String? =
        if (hasApiKey()) prefs.getString(KEY_HINT, null)?.takeIf { it.isNotBlank() } else null

    fun saveApiKey(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty()) return false
        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))

            prefs.edit()
                .putString(KEY_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .putString(KEY_HINT, buildMaskHint(clean))
                .putBoolean(KEY_INVALIDATED, false)
                .apply()
            true
        }.getOrDefault(false)
    }

    fun clearApiKey() {
        prefs.edit()
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_IV)
            .remove(KEY_HINT)
            .putBoolean(KEY_INVALIDATED, false)
            .apply()
    }

    fun readApiKey(): String? =
        when (val result = readApiKeyResult()) {
            is ApiKeyReadResult.Success -> result.apiKey
            ApiKeyReadResult.Missing, ApiKeyReadResult.Invalidated -> null
        }

    fun readApiKeyResult(): ApiKeyReadResult {
        val ctB64 = prefs.getString(KEY_CIPHERTEXT, null)
        val ivB64 = prefs.getString(KEY_IV, null)
        if (ctB64.isNullOrBlank() || ivB64.isNullOrBlank()) {
            return if (isKeyInvalidated()) ApiKeyReadResult.Invalidated else ApiKeyReadResult.Missing
        }
        return try {
            val secretKey = loadExistingSecretKey()
            if (secretKey == null) {
                markInvalidated()
                return ApiKeyReadResult.Invalidated
            }
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ctB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            val plain = String(cipher.doFinal(ciphertext), Charsets.UTF_8).trim()
            if (plain.isEmpty()) {
                markInvalidated()
                ApiKeyReadResult.Invalidated
            } else {
                ApiKeyReadResult.Success(plain)
            }
        } catch (_: AEADBadTagException) {
            markInvalidated()
            ApiKeyReadResult.Invalidated
        } catch (_: KeyPermanentlyInvalidatedException) {
            markInvalidated()
            ApiKeyReadResult.Invalidated
        } catch (_: Exception) {
            markInvalidated()
            ApiKeyReadResult.Invalidated
        }
    }

    fun getSelectedModelId(): String =
        sanitizeModelId(prefs.getString(KEY_SELECTED_MODEL, "").orEmpty())

    fun setSelectedModelId(modelId: String) {
        val clean = sanitizeModelId(modelId)
        val editor = prefs.edit()
        if (clean.isEmpty()) {
            editor.remove(KEY_SELECTED_MODEL)
        } else {
            editor.putString(KEY_SELECTED_MODEL, clean)
        }
        editor.apply()
    }

    fun getCachedModels(): List<GeminiModelOption> {
        val raw = prefs.getString(KEY_CACHED_MODELS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<GeminiModelOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = sanitizeModelId(obj.optString("id", ""))
                val displayName = obj.optString("displayName", id).trim().ifBlank { id }
                if (id.isNotEmpty()) {
                    out.add(GeminiModelOption(id = id, displayName = displayName))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun saveCachedModels(models: List<GeminiModelOption>) {
        val arr = JSONArray()
        models.forEach { m ->
            val cleanId = sanitizeModelId(m.id)
            if (cleanId.isNotEmpty()) {
                arr.put(
                    JSONObject().apply {
                        put("id", cleanId)
                        put("displayName", m.displayName.trim().ifBlank { cleanId })
                    }
                )
            }
        }
        prefs.edit().putString(KEY_CACHED_MODELS, arr.toString()).apply()
    }

    fun isReadyForGeneration(): Boolean =
        hasApiKey() && getSelectedModelId().isNotEmpty()

    fun isAutoSaveLowRiskEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_SAVE_LOW_RISK, false)

    fun setAutoSaveLowRiskEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SAVE_LOW_RISK, enabled).apply()
    }

    fun isShareLiveAmountsEnabled(): Boolean =
        prefs.getBoolean(KEY_SHARE_LIVE_AMOUNTS, true)

    fun setShareLiveAmountsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHARE_LIVE_AMOUNTS, enabled).apply()
    }

    private fun markInvalidated() {
        prefs.edit()
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_IV)
            .remove(KEY_HINT)
            .putBoolean(KEY_INVALIDATED, true)
            .apply()
    }

    private fun loadExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        loadExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
