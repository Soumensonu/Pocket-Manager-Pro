package com.example.domain.aiimport

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class AiPromptPreset(
    val id: String,
    val name: String,
    val text: String,
    val updatedAt: Long
)

sealed interface PresetSaveResult {
    data class Success(val preset: AiPromptPreset) : PresetSaveResult
    data object BlankName : PresetSaveResult
    data object BlankText : PresetSaveResult
    data object DuplicateName : PresetSaveResult
    data object LimitReached : PresetSaveResult
    data object NotFound : PresetSaveResult
}

/**
 * Lightweight SharedPreferences-backed store for per-module saved Base Schema
 * custom prompt presets. Reuses the existing "ai_import_prompt_prefs" file so
 * no Room schema migration is required and existing saved draft text is preserved.
 */
class AiPromptPresetStore(
    private val prefs: SharedPreferences
) {
    companion object {
        const val PREFS_NAME = "ai_import_prompt_prefs"
        const val MAX_PRESET_NAME_LENGTH = 28
        const val MAX_PRESETS_PER_MODULE = 20

        private fun presetsKey(module: AiImportModule): String = "presets_${module.name}"
        private fun activePresetKey(module: AiImportModule): String = "active_preset_${module.name}"
    }

    fun loadPresets(module: AiImportModule): List<AiPromptPreset> {
        val raw = prefs.getString(presetsKey(module), null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<AiPromptPreset>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val name = obj.optString("name", "").trim()
                val text = obj.optString("text", "")
                val updatedAt = obj.optLong("updatedAt", 0L)
                if (id.isNotEmpty() && name.isNotEmpty() && text.isNotBlank()) {
                    out.add(AiPromptPreset(id = id, name = name, text = text, updatedAt = updatedAt))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun loadActivePresetId(module: AiImportModule): String? {
        val savedId = prefs.getString(activePresetKey(module), null)?.takeIf { it.isNotBlank() }
            ?: return null
        val exists = loadPresets(module).any { it.id == savedId }
        if (!exists) {
            prefs.edit().remove(activePresetKey(module)).apply()
            return null
        }
        return savedId
    }

    fun setActivePresetId(module: AiImportModule, presetId: String?) {
        val editor = prefs.edit()
        if (presetId.isNullOrBlank()) {
            editor.remove(activePresetKey(module))
        } else {
            editor.putString(activePresetKey(module), presetId)
        }
        editor.apply()
    }

    fun saveNewPreset(
        module: AiImportModule,
        name: String,
        text: String
    ): PresetSaveResult {
        val cleanName = name.trim().take(MAX_PRESET_NAME_LENGTH)
        if (cleanName.isEmpty()) return PresetSaveResult.BlankName
        if (text.isBlank()) return PresetSaveResult.BlankText

        val existing = loadPresets(module)
        if (existing.size >= MAX_PRESETS_PER_MODULE) return PresetSaveResult.LimitReached
        val normName = cleanName.lowercase(Locale.ROOT)
        if (existing.any { it.name.trim().lowercase(Locale.ROOT) == normName }) {
            return PresetSaveResult.DuplicateName
        }

        val created = AiPromptPreset(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            text = text,
            updatedAt = System.currentTimeMillis()
        )
        persistPresets(module, existing + created, activeId = created.id)
        return PresetSaveResult.Success(created)
    }

    fun updatePreset(
        module: AiImportModule,
        id: String,
        name: String? = null,
        text: String? = null
    ): PresetSaveResult {
        val existing = loadPresets(module)
        val idx = existing.indexOfFirst { it.id == id }
        if (idx < 0) return PresetSaveResult.NotFound
        val current = existing[idx]

        val nextName = if (name != null) {
            val clean = name.trim().take(MAX_PRESET_NAME_LENGTH)
            if (clean.isEmpty()) return PresetSaveResult.BlankName
            val norm = clean.lowercase(Locale.ROOT)
            val clash = existing.any { it.id != id && it.name.trim().lowercase(Locale.ROOT) == norm }
            if (clash) return PresetSaveResult.DuplicateName
            clean
        } else {
            current.name
        }

        val nextText = if (text != null) {
            if (text.isBlank()) return PresetSaveResult.BlankText
            text
        } else {
            current.text
        }

        val updated = current.copy(
            name = nextName,
            text = nextText,
            updatedAt = System.currentTimeMillis()
        )
        val nextList = existing.toMutableList().apply { this[idx] = updated }
        persistPresets(module, nextList, activeId = loadActivePresetId(module))
        return PresetSaveResult.Success(updated)
    }

    fun deletePreset(module: AiImportModule, id: String) {
        val existing = loadPresets(module)
        val nextList = existing.filterNot { it.id == id }
        val activeId = prefs.getString(activePresetKey(module), null)
        val nextActive = if (activeId == id) null else activeId
        persistPresets(module, nextList, activeId = nextActive)
    }

    private fun persistPresets(
        module: AiImportModule,
        presets: List<AiPromptPreset>,
        activeId: String?
    ) {
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("text", p.text)
                    put("updatedAt", p.updatedAt)
                }
            )
        }
        val editor = prefs.edit().putString(presetsKey(module), arr.toString())
        if (activeId.isNullOrBlank()) {
            editor.remove(activePresetKey(module))
        } else {
            editor.putString(activePresetKey(module), activeId)
        }
        editor.apply()
    }
}
