package com.example.domain

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.UserAuthManager
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class DriveBackupFileInfo(
    val id: String,
    val name: String,
    val modifiedTimeIso: String,
    val formattedModifiedTime: String,
    val sizeBytes: Long,
    val modifiedTimeMillis: Long = 0L,
    val deviceId: String = "",
    val deviceModel: String = "",
    val updatedAtMillis: Long = 0L
) {
    /** Best canonical timestamp for cloud freshness comparison. */
    val effectiveTimestampMillis: Long
        get() = when {
            updatedAtMillis > 0L -> updatedAtMillis
            modifiedTimeMillis > 0L -> modifiedTimeMillis
            else -> GoogleDriveBackupManager.parseIsoToMillis(modifiedTimeIso)
        }

    val friendlyTimeLabel: String
        get() {
            val ts = effectiveTimestampMillis
            return if (ts > 0L) {
                GoogleDriveBackupManager.formatFriendlyTimestamp(ts)
            } else {
                formattedModifiedTime.ifBlank { ExportBackupManager.formatBackupTimestamp() }
            }
        }
}

data class DriveSyncStatusSnapshot(
    val autoBackupEnabled: Boolean = true,
    val hasPendingBackup: Boolean = false,
    val isBackgroundSyncing: Boolean = false,
    val localLastModifiedMillis: Long = 0L,
    val lastSyncedCloudMillis: Long = 0L,
    val lastSyncedDeviceModel: String = "",
    val localDeviceId: String = "",
    val localDeviceModel: String = ""
)

/**
 * Persistent SharedPreferences store for device identity, auto-backup preference,
 * and per-profile Google Drive sync timestamps.
 */
object DriveSyncPrefs {
    private const val PREFS_NAME = "pocket_drive_sync_prefs"
    private const val KEY_DEVICE_ID = "device_uuid"
    private const val KEY_AUTO_BACKUP_ENABLED = "auto_backup_enabled"
    private const val KEY_AUTO_BACKUP_EXPLICIT = "auto_backup_explicitly_set"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun safeProfileKey(profileId: String): String =
        profileId.trim().ifBlank { "default" }.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun getOrCreateDeviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)?.trim()
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        p.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun getDeviceModel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        if (model.isBlank() && manufacturer.isBlank()) return "Android Device"
        if (manufacturer.isBlank()) return model
        if (model.isBlank()) return manufacturer.replaceFirstChar { it.titlecase(Locale.US) }
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model.replaceFirstChar { it.titlecase(Locale.US) }
        } else {
            val cleanMfg = manufacturer.replaceFirstChar { it.titlecase(Locale.US) }
            "$cleanMfg $model"
        }
    }

    fun isAutoBackupEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_AUTO_BACKUP_ENABLED, true)
    }

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_AUTO_BACKUP_ENABLED, enabled)
            .putBoolean(KEY_AUTO_BACKUP_EXPLICIT, true)
            .apply()
    }

    /** Ensures Auto-Backup defaults to ON when the user connects Google unless they explicitly turned it off. */
    fun ensureEnabledDefaultOnGoogleConnect(context: Context) {
        val p = prefs(context)
        if (!p.getBoolean(KEY_AUTO_BACKUP_EXPLICIT, false)) {
            p.edit().putBoolean(KEY_AUTO_BACKUP_ENABLED, true).apply()
        }
    }

    fun getLocalLastModified(context: Context, profileId: String): Long =
        prefs(context).getLong("local_last_modified_${safeProfileKey(profileId)}", 0L)

    fun setLocalLastModified(context: Context, profileId: String, timestampMs: Long) {
        prefs(context).edit()
            .putLong("local_last_modified_${safeProfileKey(profileId)}", timestampMs)
            .apply()
    }

    fun getLastSyncedCloudTimestamp(context: Context, profileId: String): Long =
        prefs(context).getLong("last_synced_cloud_ts_${safeProfileKey(profileId)}", 0L)

    fun setLastSyncedCloudMetadata(
        context: Context,
        profileId: String,
        timestampMs: Long,
        deviceModel: String
    ) {
        val k = safeProfileKey(profileId)
        prefs(context).edit()
            .putLong("last_synced_cloud_ts_$k", timestampMs)
            .putString("last_synced_device_$k", deviceModel.trim())
            .putBoolean("pending_cloud_backup_$k", false)
            .apply()
    }

    fun getLastSyncedDeviceModel(context: Context, profileId: String): String =
        prefs(context).getString("last_synced_device_${safeProfileKey(profileId)}", "").orEmpty()

    fun getDismissedCloudTimestamp(context: Context, profileId: String): Long =
        prefs(context).getLong("dismissed_cloud_ts_${safeProfileKey(profileId)}", 0L)

    fun setDismissedCloudTimestamp(context: Context, profileId: String, timestampMs: Long) {
        prefs(context).edit()
            .putLong("dismissed_cloud_ts_${safeProfileKey(profileId)}", timestampMs)
            .apply()
    }

    fun hasPendingCloudBackup(context: Context, profileId: String): Boolean =
        prefs(context).getBoolean("pending_cloud_backup_${safeProfileKey(profileId)}", false)

    fun setPendingCloudBackup(context: Context, profileId: String, pending: Boolean) {
        prefs(context).edit()
            .putBoolean("pending_cloud_backup_${safeProfileKey(profileId)}", pending)
            .apply()
    }

    fun snapshot(
        context: Context,
        profileId: String,
        isBackgroundSyncing: Boolean = false
    ): DriveSyncStatusSnapshot {
        return DriveSyncStatusSnapshot(
            autoBackupEnabled = isAutoBackupEnabled(context),
            hasPendingBackup = hasPendingCloudBackup(context, profileId),
            isBackgroundSyncing = isBackgroundSyncing,
            localLastModifiedMillis = getLocalLastModified(context, profileId),
            lastSyncedCloudMillis = getLastSyncedCloudTimestamp(context, profileId),
            lastSyncedDeviceModel = getLastSyncedDeviceModel(context, profileId),
            localDeviceId = getOrCreateDeviceId(context),
            localDeviceModel = getDeviceModel()
        )
    }
}

class DriveAuthPermissionException(
    message: String,
    val recoveryIntent: Intent? = null
) : IllegalStateException(message)

object GoogleDriveBackupManager {

    private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3/files"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val CLOCK_SKEW_TOLERANCE_MS = 2_500L

    fun backupFileName(profileId: String): String {
        val safeId = profileId.trim().ifBlank { "default" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "pocket_manager_backup_${safeId}.json"
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Wraps/enriches the exported backup JSON with non-breaking cross-device sync metadata
     * (`deviceId`, `deviceModel`, `updatedAt`) while preserving 100% compatibility with
     * `ExportBackupManager.restoreBackupJson`.
     */
    fun attachSyncMetadataToJson(
        rawBackupJson: String,
        deviceId: String,
        deviceModel: String,
        updatedAtMillis: Long
    ): String {
        return try {
            val root = JSONObject(rawBackupJson)
            root.put("deviceId", deviceId)
            root.put("deviceModel", deviceModel)
            root.put("updatedAt", updatedAtMillis)
            root.put("syncMeta", JSONObject().apply {
                put("deviceId", deviceId)
                put("deviceModel", deviceModel)
                put("updatedAt", updatedAtMillis)
            })
            root.toString()
        } catch (_: Exception) {
            rawBackupJson
        }
    }

    /**
     * Extracts embedded `deviceId`, `deviceModel`, and `updatedAt` from a downloaded JSON backup
     * (used as a fallback if Drive appProperties were absent on older backups).
     */
    fun extractSyncMetadataFromJson(rawBackupJson: String): Triple<String, String, Long> {
        return try {
            val root = JSONObject(rawBackupJson)
            val meta = root.optJSONObject("syncMeta")
            val deviceId = meta?.optString("deviceId", "")?.takeIf { it.isNotBlank() }
                ?: root.optString("deviceId", "")
            val deviceModel = meta?.optString("deviceModel", "")?.takeIf { it.isNotBlank() }
                ?: root.optString("deviceModel", "")
            val updatedAt = meta?.optLong("updatedAt", 0L)?.takeIf { it > 0L }
                ?: root.optLong("updatedAt", 0L)
            Triple(deviceId, deviceModel, updatedAt)
        } catch (_: Exception) {
            Triple("", "", 0L)
        }
    }

    /**
     * Determines whether a discovered cloud backup should trigger the "New Cloud Backup Available"
     * alert dialog on this device.
     */
    fun shouldPromptForCloudBackup(
        context: Context,
        profileId: String,
        cloudFile: DriveBackupFileInfo
    ): Boolean {
        val cloudTs = cloudFile.effectiveTimestampMillis
        if (cloudTs <= 0L) return false

        val dismissedTs = DriveSyncPrefs.getDismissedCloudTimestamp(context, profileId)
        if (dismissedTs > 0L && kotlin.math.abs(cloudTs - dismissedTs) <= CLOCK_SKEW_TOLERANCE_MS) {
            return false
        }

        val lastSyncedTs = DriveSyncPrefs.getLastSyncedCloudTimestamp(context, profileId)
        if (cloudTs <= lastSyncedTs + CLOCK_SKEW_TOLERANCE_MS) {
            return false
        }

        val localModifiedTs = DriveSyncPrefs.getLocalLastModified(context, profileId)
        val localDeviceId = DriveSyncPrefs.getOrCreateDeviceId(context)
        val isFromDifferentDevice = cloudFile.deviceId.isNotBlank() && cloudFile.deviceId != localDeviceId

        // Prompt if newer than lastSynced AND (newer than local changes OR created by a different device)
        return cloudTs > localModifiedTs + CLOCK_SKEW_TOLERANCE_MS || isFromDifferentDevice
    }

    private fun acquireAccessToken(context: Context, fallbackEmail: String? = null): String {
        val signedInAccount = GoogleSignIn.getLastSignedInAccount(context)

        val resolvedEmail = signedInAccount?.email?.takeIf { it.isNotBlank() }
            ?: fallbackEmail?.takeIf { it.isNotBlank() }
            ?: throw DriveAuthPermissionException(
                message = "Please connect your Google Account first to use Google Drive Cloud Backup.",
                recoveryIntent = UserAuthManager.buildGoogleSignInClient(context).signInIntent
            )

        val androidAccount = signedInAccount?.account ?: Account(resolvedEmail, "com.google")
        val scopeStr = "oauth2:${UserAuthManager.DRIVE_APPFOLDER_SCOPE}"

        return try {
            GoogleAuthUtil.getToken(context.applicationContext, androidAccount, scopeStr)
        } catch (e: UserRecoverableAuthException) {
            throw DriveAuthPermissionException(
                message = "Google Drive authorization required — please grant access and try again.",
                recoveryIntent = e.intent ?: UserAuthManager.buildDriveGoogleSignInClient(context).signInIntent
            )
        } catch (e: Exception) {
            throw IllegalStateException(
                "Could not authenticate with Google Drive (${e.localizedMessage ?: "Auth error"}). Verify internet & OAuth setup in Google Cloud Console.",
                e
            )
        }
    }

    fun findProfileBackupFile(
        context: Context,
        profileId: String,
        fallbackEmail: String? = null
    ): DriveBackupFileInfo? {
        val token = acquireAccessToken(context, fallbackEmail)
        val fileName = backupFileName(profileId)
        val existingList = listMatchingFilesInAppData(token, fileName)
        return existingList.firstOrNull()
    }

    fun uploadProfileBackup(
        context: Context,
        profileId: String,
        jsonContent: String,
        fallbackEmail: String? = null,
        deviceId: String = DriveSyncPrefs.getOrCreateDeviceId(context),
        deviceModel: String = DriveSyncPrefs.getDeviceModel(),
        updatedAtMillis: Long = System.currentTimeMillis()
    ): DriveBackupFileInfo {
        val token = acquireAccessToken(context, fallbackEmail)
        val fileName = backupFileName(profileId)
        val existingFiles = listMatchingFilesInAppData(token, fileName)
        val primaryExisting = existingFiles.firstOrNull()

        val enrichedJson = attachSyncMetadataToJson(
            rawBackupJson = jsonContent,
            deviceId = deviceId,
            deviceModel = deviceModel,
            updatedAtMillis = updatedAtMillis
        )

        val savedInfo = if (primaryExisting != null) {
            updateExistingFileMultipart(
                token = token,
                fileId = primaryExisting.id,
                fileName = fileName,
                jsonContent = enrichedJson,
                deviceId = deviceId,
                deviceModel = deviceModel,
                updatedAtMillis = updatedAtMillis
            )
        } else {
            createMultipartFileInAppData(
                token = token,
                fileName = fileName,
                jsonContent = enrichedJson,
                deviceId = deviceId,
                deviceModel = deviceModel,
                updatedAtMillis = updatedAtMillis
            )
        }

        // Clean up any older duplicate files with the same name in appDataFolder
        if (existingFiles.size > 1) {
            for (extra in existingFiles.drop(1)) {
                runCatching { deleteFileFromAppData(token, extra.id) }
            }
        }

        return savedInfo
    }

    fun downloadProfileBackup(
        context: Context,
        profileId: String,
        knownFileId: String? = null,
        fallbackEmail: String? = null
    ): String {
        val token = acquireAccessToken(context, fallbackEmail)
        val fileName = backupFileName(profileId)
        val targetId = knownFileId?.takeIf { it.isNotBlank() }
            ?: listMatchingFilesInAppData(token, fileName).firstOrNull()?.id
            ?: throw IllegalStateException("No cloud backup found in Google Drive for this profile ($fileName).")

        val url = URL("$DRIVE_FILES_API/$targetId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }

        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                val errBody = readErrorStream(conn)
                throw IllegalStateException("Failed to download backup from Google Drive (HTTP $code): $errBody")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun listMatchingFilesInAppData(token: String, fileName: String): List<DriveBackupFileInfo> {
        val query = "name = '$fileName' and 'appDataFolder' in parents and trashed = false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val fields = URLEncoder.encode("files(id,name,modifiedTime,size,appProperties)", "UTF-8")
        val orderBy = URLEncoder.encode("modifiedTime desc", "UTF-8")

        val url = URL("$DRIVE_FILES_API?spaces=appDataFolder&q=$encodedQuery&fields=$fields&orderBy=$orderBy&pageSize=10")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }

        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readErrorStream(conn)
                throw IllegalStateException("Google Drive query failed (HTTP $code): $errBody")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val filesArr = root.optJSONArray("files") ?: JSONArray()
            val result = mutableListOf<DriveBackupFileInfo>()
            for (i in 0 until filesArr.length()) {
                val obj = filesArr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                if (id.isBlank()) continue
                result.add(parseFileObject(obj, id, fileName, 0L))
            }
            result
        } finally {
            conn.disconnect()
        }
    }

    private fun buildAppPropertiesJson(
        deviceId: String,
        deviceModel: String,
        updatedAtMillis: Long
    ): JSONObject {
        // Google Drive appProperties values must be short UTF-8 strings (<=124 bytes each key+value)
        return JSONObject().apply {
            put("deviceId", deviceId.take(64))
            put("deviceModel", deviceModel.take(64))
            put("updatedAt", updatedAtMillis.toString())
        }
    }

    private fun updateExistingFileMultipart(
        token: String,
        fileId: String,
        fileName: String,
        jsonContent: String,
        deviceId: String,
        deviceModel: String,
        updatedAtMillis: Long
    ): DriveBackupFileInfo {
        val boundary = "===PocketManagerDrivePatch_${System.currentTimeMillis()}==="
        val lineEnd = "\r\n"

        val metadataJson = JSONObject().apply {
            put("name", fileName)
            put("mimeType", "application/json")
            put("appProperties", buildAppPropertiesJson(deviceId, deviceModel, updatedAtMillis))
        }.toString()

        val multipartBody = buildString {
            append("--$boundary$lineEnd")
            append("Content-Type: application/json; charset=UTF-8$lineEnd$lineEnd")
            append(metadataJson)
            append(lineEnd)
            append("--$boundary$lineEnd")
            append("Content-Type: application/json; charset=UTF-8$lineEnd$lineEnd")
            append(jsonContent)
            append(lineEnd)
            append("--$boundary--$lineEnd")
        }
        val payloadBytes = multipartBody.toByteArray(Charsets.UTF_8)

        val fields = URLEncoder.encode("id,name,modifiedTime,size,appProperties", "UTF-8")
        val url = URL("$DRIVE_UPLOAD_API/$fileId?uploadType=multipart&fields=$fields")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("Content-Type", "multipart/related; boundary=\"$boundary\"")
            setFixedLengthStreamingMode(payloadBytes.size)
        }

        return try {
            conn.outputStream.use { out ->
                out.write(payloadBytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readErrorStream(conn)
                throw IllegalStateException("Google Drive backup update failed (HTTP $code): $errBody")
            }
            val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseFileInfoResponse(
                responseText = responseText,
                fallbackId = fileId,
                fallbackName = fileName,
                fallbackSize = jsonContent.toByteArray(Charsets.UTF_8).size.toLong(),
                fallbackDeviceId = deviceId,
                fallbackDeviceModel = deviceModel,
                fallbackUpdatedAt = updatedAtMillis
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun createMultipartFileInAppData(
        token: String,
        fileName: String,
        jsonContent: String,
        deviceId: String,
        deviceModel: String,
        updatedAtMillis: Long
    ): DriveBackupFileInfo {
        val boundary = "===PocketManagerDriveBoundary_${System.currentTimeMillis()}==="
        val lineEnd = "\r\n"

        val metadataJson = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put("appDataFolder"))
            put("mimeType", "application/json")
            put("appProperties", buildAppPropertiesJson(deviceId, deviceModel, updatedAtMillis))
        }.toString()

        val multipartBody = buildString {
            append("--$boundary$lineEnd")
            append("Content-Type: application/json; charset=UTF-8$lineEnd$lineEnd")
            append(metadataJson)
            append(lineEnd)
            append("--$boundary$lineEnd")
            append("Content-Type: application/json; charset=UTF-8$lineEnd$lineEnd")
            append(jsonContent)
            append(lineEnd)
            append("--$boundary--$lineEnd")
        }
        val payloadBytes = multipartBody.toByteArray(Charsets.UTF_8)

        val fields = URLEncoder.encode("id,name,modifiedTime,size,appProperties", "UTF-8")
        val url = URL("$DRIVE_UPLOAD_API?uploadType=multipart&fields=$fields")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=\"$boundary\"")
            setFixedLengthStreamingMode(payloadBytes.size)
        }

        return try {
            conn.outputStream.use { out ->
                out.write(payloadBytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readErrorStream(conn)
                throw IllegalStateException("Google Drive backup upload failed (HTTP $code): $errBody")
            }
            val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseFileInfoResponse(
                responseText = responseText,
                fallbackId = "",
                fallbackName = fileName,
                fallbackSize = jsonContent.toByteArray(Charsets.UTF_8).size.toLong(),
                fallbackDeviceId = deviceId,
                fallbackDeviceModel = deviceModel,
                fallbackUpdatedAt = updatedAtMillis
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun deleteFileFromAppData(token: String, fileId: String) {
        val url = URL("$DRIVE_FILES_API/$fileId")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "DELETE"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    private fun parseFileObject(
        obj: JSONObject,
        fallbackId: String,
        fallbackName: String,
        fallbackSize: Long,
        fallbackDeviceId: String = "",
        fallbackDeviceModel: String = "",
        fallbackUpdatedAt: Long = 0L
    ): DriveBackupFileInfo {
        val id = obj.optString("id", fallbackId)
        val name = obj.optString("name", fallbackName)
        val modIso = obj.optString("modifiedTime", "")
        val modMillis = parseIsoToMillis(modIso)
        val size = obj.optLong("size", fallbackSize)
        val appProps = obj.optJSONObject("appProperties")
        val deviceId = appProps?.optString("deviceId", "")?.takeIf { it.isNotBlank() } ?: fallbackDeviceId
        val deviceModel = appProps?.optString("deviceModel", "")?.takeIf { it.isNotBlank() } ?: fallbackDeviceModel
        val updatedAt = appProps?.optString("updatedAt", "")?.toLongOrNull()?.takeIf { it > 0L }
            ?: fallbackUpdatedAt.takeIf { it > 0L }
            ?: modMillis

        return DriveBackupFileInfo(
            id = id,
            name = name,
            modifiedTimeIso = modIso,
            formattedModifiedTime = formatIsoTimestamp(modIso),
            sizeBytes = size,
            modifiedTimeMillis = modMillis,
            deviceId = deviceId,
            deviceModel = deviceModel,
            updatedAtMillis = updatedAt
        )
    }

    private fun parseFileInfoResponse(
        responseText: String,
        fallbackId: String,
        fallbackName: String,
        fallbackSize: Long,
        fallbackDeviceId: String = "",
        fallbackDeviceModel: String = "",
        fallbackUpdatedAt: Long = 0L
    ): DriveBackupFileInfo {
        return try {
            val obj = JSONObject(responseText)
            parseFileObject(
                obj = obj,
                fallbackId = fallbackId,
                fallbackName = fallbackName,
                fallbackSize = fallbackSize,
                fallbackDeviceId = fallbackDeviceId,
                fallbackDeviceModel = fallbackDeviceModel,
                fallbackUpdatedAt = fallbackUpdatedAt
            )
        } catch (_: Exception) {
            val ts = fallbackUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            DriveBackupFileInfo(
                id = fallbackId,
                name = fallbackName,
                modifiedTimeIso = "",
                formattedModifiedTime = formatFriendlyTimestamp(ts),
                sizeBytes = fallbackSize,
                modifiedTimeMillis = ts,
                deviceId = fallbackDeviceId,
                deviceModel = fallbackDeviceModel,
                updatedAtMillis = ts
            )
        }
    }

    private fun readErrorStream(conn: HttpURLConnection): String {
        return try {
            val stream = conn.errorStream ?: return "Unknown error"
            val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            val json = JSONObject(raw)
            val errObj = json.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() } ?: raw.take(180)
        } catch (_: Exception) {
            "HTTP ${runCatching { conn.responseCode }.getOrDefault(500)}"
        }
    }

    fun parseIsoToMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (p in patterns) {
            try {
                val parser = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsedDate = parser.parse(iso)
                if (parsedDate != null) return parsedDate.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    fun formatFriendlyTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return try {
            val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
            val nowCal = Calendar.getInstance()
            val timePart = SimpleDateFormat("h:mm a", Locale.US).format(Date(timestampMs))

            val sameYear = targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
            val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
            when {
                sameYear && dayDiff == 0 -> "Today, $timePart"
                sameYear && dayDiff == 1 -> "Yesterday, $timePart"
                else -> SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Date(timestampMs))
            }
        } catch (_: Exception) {
            ExportBackupManager.formatBackupTimestamp()
        }
    }

    private fun formatIsoTimestamp(iso: String): String {
        val ms = parseIsoToMillis(iso)
        return if (ms > 0L) {
            formatFriendlyTimestamp(ms)
        } else {
            ExportBackupManager.formatBackupTimestamp()
        }
    }
}
