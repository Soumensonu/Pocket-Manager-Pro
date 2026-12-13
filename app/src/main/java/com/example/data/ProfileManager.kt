package com.example.data

import android.content.Context
import com.example.domain.FormatUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ProfileMetadata(
    val id: String,
    val name: String,
    val icon: String,
    val dbName: String,
    val createdAt: String,
    val workspaceType: String = "" // "personal", "business", or "" (legacy auto-detect)
) {
    companion object {
        const val DEFAULT_ID = "default"
        const val DEFAULT_DB_NAME = "pocket_manager.db"
        const val LEGACY_DB_NAME = "pocket_manager_os.db"
        const val TYPE_PERSONAL = "personal"
        const val TYPE_BUSINESS = "business"

        val DEFAULT = ProfileMetadata(
            id = DEFAULT_ID,
            name = "Personal",
            icon = "person",
            dbName = DEFAULT_DB_NAME,
            createdAt = "2025-01-01",
            workspaceType = TYPE_PERSONAL
        )

        private val BUSINESS_WORKSPACE_KEYWORDS = listOf(
            "shop", "store", "business", "work", "office", "mart", "traders",
            "enterprise", "agency", "clinic", "pharmacy", "medical", "hardware",
            "garments", "electronics", "kirana", "cafe", "restaurant", "studio",
            "works", "services", "company", "pvt", "llp", "wholesale", "retail",
            "factory", "workshop", "farm", "contractor", "construction",
            "logistics", "transport", "salon", "boutique", "bakery", "hotel",
            "dairy", "freelance"
        )
    }

    fun isBusinessOrWorkWorkspace(): Boolean {
        val explicit = workspaceType.trim().lowercase()
        if (explicit == TYPE_BUSINESS) return true
        if (explicit == TYPE_PERSONAL) return false
        val iconKey = icon.trim().lowercase()
        if (iconKey == "business" || iconKey == "store" || iconKey == "work") return true
        val lowerName = name.trim().lowercase()
        return BUSINESS_WORKSPACE_KEYWORDS.any { kw -> lowerName.contains(kw) }
    }
}

class ProfileManager private constructor(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        ensureDefaultProfileMigrated()
    }

    @Synchronized
    private fun ensureDefaultProfileMigrated() {
        // Safely migrate legacy "pocket_manager_os.db" file to "pocket_manager.db" if present on disk
        val legacyDbFile = appContext.getDatabasePath(ProfileMetadata.LEGACY_DB_NAME)
        val defaultDbFile = appContext.getDatabasePath(ProfileMetadata.DEFAULT_DB_NAME)
        if (legacyDbFile.exists() && !defaultDbFile.exists()) {
            defaultDbFile.parentFile?.mkdirs()
            for (suffix in listOf("", "-wal", "-shm")) {
                val src = appContext.getDatabasePath("${ProfileMetadata.LEGACY_DB_NAME}$suffix")
                val dst = appContext.getDatabasePath("${ProfileMetadata.DEFAULT_DB_NAME}$suffix")
                if (src.exists()) {
                    try {
                        src.copyTo(dst, overwrite = true)
                        src.delete()
                    } catch (_: Exception) {
                    }
                }
            }
        }

        val existing = loadProfilesInternal()
        if (existing.isEmpty()) {
            val defaultProfile = ProfileMetadata(
                id = ProfileMetadata.DEFAULT_ID,
                name = "Personal",
                icon = "person",
                dbName = ProfileMetadata.DEFAULT_DB_NAME,
                createdAt = FormatUtils.todayStr(),
                workspaceType = ProfileMetadata.TYPE_PERSONAL
            )
            saveProfilesInternal(listOf(defaultProfile))
            prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, defaultProfile.id).apply()
        } else {
            val activeId = prefs.getString(KEY_ACTIVE_PROFILE_ID, null)
            if (activeId == null || existing.none { it.id == activeId }) {
                prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, existing.first().id).apply()
            }
        }
    }

    @Synchronized
    fun getProfiles(): List<ProfileMetadata> {
        val list = loadProfilesInternal()
        return if (list.isEmpty()) listOf(ProfileMetadata.DEFAULT) else list
    }

    @Synchronized
    fun getActiveProfile(): ProfileMetadata {
        val profiles = getProfiles()
        val activeId = prefs.getString(KEY_ACTIVE_PROFILE_ID, ProfileMetadata.DEFAULT_ID)
        return profiles.find { it.id == activeId } ?: profiles.first()
    }

    @Synchronized
    fun createProfile(
        name: String,
        icon: String = "person",
        workspaceType: String = ""
    ): ProfileMetadata {
        val cleanName = name.trim().ifBlank { "New Profile" }
        val cleanIcon = icon.trim().ifBlank { "person" }
        val cleanType = workspaceType.trim().lowercase().let {
            if (it == ProfileMetadata.TYPE_PERSONAL || it == ProfileMetadata.TYPE_BUSINESS) it else ""
        }
        val uuid = UUID.randomUUID().toString().replace("-", "").take(10).lowercase()
        val newProfile = ProfileMetadata(
            id = "prof_$uuid",
            name = cleanName,
            icon = cleanIcon,
            dbName = "pocket_manager_$uuid.db",
            createdAt = FormatUtils.todayStr(),
            workspaceType = cleanType
        )
        val updated = getProfiles() + newProfile
        saveProfilesInternal(updated)
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, newProfile.id).apply()
        // Pre-initialize and seed the new database
        PocketDatabase.getDatabase(appContext, newProfile.dbName)
        return newProfile
    }

    @Synchronized
    fun renameProfile(
        id: String,
        newName: String,
        newIcon: String,
        newWorkspaceType: String = ""
    ): ProfileMetadata? {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) return null
        val cleanType = newWorkspaceType.trim().lowercase().let {
            if (it == ProfileMetadata.TYPE_PERSONAL || it == ProfileMetadata.TYPE_BUSINESS) it else ""
        }
        val profiles = getProfiles()
        var updatedProfile: ProfileMetadata? = null
        val updatedList = profiles.map { prof ->
            if (prof.id == id) {
                prof.copy(
                    name = cleanName,
                    icon = newIcon.trim().ifBlank { prof.icon },
                    workspaceType = cleanType.ifBlank { prof.workspaceType }
                ).also { updatedProfile = it }
            } else {
                prof
            }
        }
        if (updatedProfile != null) {
            saveProfilesInternal(updatedList)
        }
        return updatedProfile
    }

    @Synchronized
    fun switchProfile(id: String): ProfileMetadata? {
        val target = getProfiles().find { it.id == id } ?: return null
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, target.id).apply()
        // Ensure database instance is ready
        PocketDatabase.getDatabase(appContext, target.dbName)
        return target
    }

    @Synchronized
    fun deleteProfile(id: String): Boolean {
        val profiles = getProfiles()
        if (profiles.size <= 1) return false
        val target = profiles.find { it.id == id } ?: return false

        val remaining = profiles.filterNot { it.id == id }
        saveProfilesInternal(remaining)

        val currentActiveId = prefs.getString(KEY_ACTIVE_PROFILE_ID, null)
        if (currentActiveId == id) {
            val nextActive = remaining.first()
            prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, nextActive.id).apply()
            PocketDatabase.getDatabase(appContext, nextActive.dbName)
        }

        // Safely close Room instance and remove SQLite database files on disk
        PocketDatabase.closeAndRemoveDatabase(target.dbName)
        appContext.deleteDatabase(target.dbName)
        return true
    }

    private fun loadProfilesInternal(): List<ProfileMetadata> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<ProfileMetadata>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                val icon = obj.optString("icon", "person").trim().ifBlank { "person" }
                val dbName = obj.optString("dbName").trim()
                val createdAt = obj.optString("createdAt", FormatUtils.todayStr()).trim()
                val workspaceType = obj.optString("workspaceType", "").trim()
                if (id.isNotBlank() && name.isNotBlank() && dbName.isNotBlank()) {
                    result.add(
                        ProfileMetadata(
                            id = id,
                            name = name,
                            icon = icon,
                            dbName = dbName,
                            createdAt = createdAt,
                            workspaceType = workspaceType
                        )
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveProfilesInternal(profiles: List<ProfileMetadata>) {
        val arr = JSONArray()
        for (p in profiles) {
            val obj = JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("icon", p.icon)
                put("dbName", p.dbName)
                put("createdAt", p.createdAt)
                put("workspaceType", p.workspaceType)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PROFILES_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "pocket_profiles_prefs"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"

        @Volatile
        private var INSTANCE: ProfileManager? = null

        fun getInstance(context: Context): ProfileManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ProfileManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
