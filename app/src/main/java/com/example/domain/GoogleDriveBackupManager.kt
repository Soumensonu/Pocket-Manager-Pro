package com.example.domain

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.example.data.UserAuthManager
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.Scope
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class DriveBackupFileInfo(
    val id: String,
    val name: String,
    val modifiedTimeIso: String,
    val formattedModifiedTime: String,
    val sizeBytes: Long
)

class DriveAuthPermissionException(
    message: String,
    val recoveryIntent: Intent? = null
) : IllegalStateException(message)

object GoogleDriveBackupManager {

    private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3/files"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000

    fun backupFileName(profileId: String): String {
        val safeId = profileId.trim().ifBlank { "default" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
        return "pocket_manager_backup_${safeId}.json"
    }

    private fun acquireAccessToken(context: Context, fallbackEmail: String? = null): String {
        val signedInAccount = GoogleSignIn.getLastSignedInAccount(context)
        val driveScope = Scope(UserAuthManager.DRIVE_APPFOLDER_SCOPE)

        if (signedInAccount != null && !GoogleSignIn.hasPermissions(signedInAccount, driveScope)) {
            throw DriveAuthPermissionException(
                message = "Google Drive AppData permission is needed. Please tap 'Connect Google Account' to grant Drive access.",
                recoveryIntent = UserAuthManager.buildGoogleSignInClient(context).signInIntent
            )
        }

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
                recoveryIntent = e.intent ?: UserAuthManager.buildGoogleSignInClient(context).signInIntent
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
        fallbackEmail: String? = null
    ): DriveBackupFileInfo {
        val token = acquireAccessToken(context, fallbackEmail)
        val fileName = backupFileName(profileId)
        val existingFiles = listMatchingFilesInAppData(token, fileName)
        val primaryExisting = existingFiles.firstOrNull()

        val savedInfo = if (primaryExisting != null) {
            updateExistingFileMedia(token, primaryExisting.id, fileName, jsonContent)
        } else {
            createMultipartFileInAppData(token, fileName, jsonContent)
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
        val fields = URLEncoder.encode("files(id,name,modifiedTime,size)", "UTF-8")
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
                val name = obj.optString("name", fileName)
                val modIso = obj.optString("modifiedTime", "")
                val size = obj.optLong("size", 0L)
                result.add(
                    DriveBackupFileInfo(
                        id = id,
                        name = name,
                        modifiedTimeIso = modIso,
                        formattedModifiedTime = formatIsoTimestamp(modIso),
                        sizeBytes = size
                    )
                )
            }
            result
        } finally {
            conn.disconnect()
        }
    }

    private fun updateExistingFileMedia(
        token: String,
        fileId: String,
        fileName: String,
        jsonContent: String
    ): DriveBackupFileInfo {
        val url = URL("$DRIVE_UPLOAD_API/$fileId?uploadType=media&fields=id,name,modifiedTime,size")
        val payloadBytes = jsonContent.toByteArray(Charsets.UTF_8)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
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
            parseFileInfoResponse(responseText, fileId, fileName, payloadBytes.size.toLong())
        } finally {
            conn.disconnect()
        }
    }

    private fun createMultipartFileInAppData(
        token: String,
        fileName: String,
        jsonContent: String
    ): DriveBackupFileInfo {
        val boundary = "===PocketManagerDriveBoundary_${System.currentTimeMillis()}==="
        val lineEnd = "\r\n"

        val metadataJson = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put("appDataFolder"))
            put("mimeType", "application/json")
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

        val url = URL("$DRIVE_UPLOAD_API?uploadType=multipart&fields=id,name,modifiedTime,size")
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
            parseFileInfoResponse(responseText, "", fileName, jsonContent.toByteArray(Charsets.UTF_8).size.toLong())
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

    private fun parseFileInfoResponse(
        responseText: String,
        fallbackId: String,
        fallbackName: String,
        fallbackSize: Long
    ): DriveBackupFileInfo {
        return try {
            val obj = JSONObject(responseText)
            val id = obj.optString("id", fallbackId)
            val name = obj.optString("name", fallbackName)
            val modIso = obj.optString("modifiedTime", "")
            val size = obj.optLong("size", fallbackSize)
            DriveBackupFileInfo(
                id = id,
                name = name,
                modifiedTimeIso = modIso,
                formattedModifiedTime = formatIsoTimestamp(modIso),
                sizeBytes = size
            )
        } catch (_: Exception) {
            DriveBackupFileInfo(
                id = fallbackId,
                name = fallbackName,
                modifiedTimeIso = "",
                formattedModifiedTime = ExportBackupManager.formatBackupTimestamp(),
                sizeBytes = fallbackSize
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

    private fun formatIsoTimestamp(iso: String): String {
        if (iso.isBlank()) return ExportBackupManager.formatBackupTimestamp()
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
                if (parsedDate != null) {
                    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(parsedDate)
                }
            } catch (_: Exception) {
            }
        }
        return ExportBackupManager.formatBackupTimestamp()
    }
}
