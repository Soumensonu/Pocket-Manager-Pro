package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val estimatedVersionCode: Int,
    val releaseName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String
)

enum class InstallLaunchResult {
    LAUNCHED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FILE_MISSING,
    ERROR
}

sealed class OtaUpdateState {
    data object Idle : OtaUpdateState()
    data class Checking(val manual: Boolean) : OtaUpdateState()
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val latestTag: String?
    ) : OtaUpdateState()

    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val showDialog: Boolean
    ) : OtaUpdateState()

    data class Downloading(
        val release: GitHubReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : OtaUpdateState()

    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFilePath: String,
        val needsInstallPermissionHint: Boolean = false
    ) : OtaUpdateState()

    data class Error(
        val message: String,
        val manual: Boolean,
        val release: GitHubReleaseInfo? = null
    ) : OtaUpdateState()
}

/**
 * GitHub Releases In-App OTA Update Checker, APK Downloader & FileProvider Installer.
 */
object GitHubUpdateManager {
    private const val PREFS_NAME = "pocket_ota_update_prefs"
    private const val KEY_LAST_CHECK_AT = "last_auto_check_at_ms"
    private const val STARTUP_RETRY_DEBOUNCE_MS = 15_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<OtaUpdateState>(OtaUpdateState.Idle)
    val state: StateFlow<OtaUpdateState> = _state.asStateFlow()

    @Volatile
    private var hasCompletedStartupCheck = false

    @Volatile
    private var lastStartupAttemptMs = 0L

    @Volatile
    private var dismissedTagInSession: String? = null

    @Volatile
    private var downloadJob: Job? = null

    val installedVersionName: String
        get() = BuildConfig.VERSION_NAME

    val installedVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    val packageId: String
        get() = BuildConfig.APPLICATION_ID

    val repositorySlug: String
        get() = "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"

    /**
     * Runs automatically on app startup. Retries cleanly on resume if an earlier startup
     * attempt failed offline, and immediately shows the update popup when a newer GitHub
     * release APK is detected (unless dismissed with "Later" during the current session).
     */
    fun checkForUpdatesOnStartup(context: Context) {
        if (hasCompletedStartupCheck) return
        val current = _state.value
        if (current is OtaUpdateState.Checking ||
            current is OtaUpdateState.Downloading ||
            current is OtaUpdateState.ReadyToInstall
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastStartupAttemptMs < STARTUP_RETRY_DEBOUNCE_MS) {
            return
        }
        lastStartupAttemptMs = now
        checkForUpdates(context.applicationContext, manual = false)
    }

    /**
     * Queries GitHub Releases `releases/latest` directly.
     * When [manual] is true, bypasses all cooldowns, caches, and in-session dismissals.
     */
    fun checkForUpdates(
        context: Context,
        manual: Boolean,
        onFinishedToast: ((String, Boolean) -> Unit)? = null
    ) {
        val current = _state.value
        if (current is OtaUpdateState.Downloading || current is OtaUpdateState.Checking) {
            return
        }

        val appCtx = context.applicationContext
        val owner = BuildConfig.GITHUB_OWNER.trim()
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (owner.isBlank() || repo.isBlank()) {
            if (manual) {
                val msg = "GitHub repository owner/name is not configured."
                _state.value = OtaUpdateState.Error(msg, manual = true)
                onFinishedToast?.invoke(msg, true)
            }
            return
        }

        if (manual) {
            dismissedTagInSession = null
        }

        _state.value = OtaUpdateState.Checking(manual = manual)

        scope.launch {
            suspend fun notifyToast(msg: String, isErr: Boolean) {
                if (onFinishedToast != null) {
                    withContext(Dispatchers.Main) {
                        onFinishedToast(msg, isErr)
                    }
                }
            }

            try {
                val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    instanceFollowRedirects = true
                    useCaches = false
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("Pragma", "no-cache")
                    setRequestProperty("User-Agent", "PocketManager-Android/${BuildConfig.VERSION_NAME}")
                }

                val code = conn.responseCode
                val responseText = try {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } finally {
                    conn.disconnect()
                }

                if (code == 404) {
                    val msg = "No published Latest Release found (HTTP 404 at $owner/$repo/releases/latest). Ensure the release is published and not a draft or pre-release."
                    if (manual) {
                        _state.value = OtaUpdateState.Error(msg, manual = true)
                        notifyToast(msg, true)
                    } else {
                        _state.value = OtaUpdateState.Idle
                    }
                    return@launch
                }

                if (code !in 200..299 || responseText.isBlank()) {
                    val apiMessage = runCatching { JSONObject(responseText).optString("message").trim() }
                        .getOrDefault("")
                        .takeIf { it.isNotBlank() }
                    val msg = when {
                        code == 403 -> "GitHub API rate limit reached (HTTP 403). Please try again in a few minutes."
                        apiMessage != null -> "GitHub Releases error (HTTP $code): $apiMessage"
                        else -> "Could not query GitHub Releases (HTTP $code) for $owner/$repo."
                    }
                    if (manual) {
                        _state.value = OtaUpdateState.Error(msg, manual = true)
                        notifyToast(msg, true)
                    } else {
                        _state.value = OtaUpdateState.Idle
                    }
                    return@launch
                }

                val json = JSONObject(responseText)
                val tagName = json.optString("tag_name").trim()
                val releaseName = json.optString("name").trim().ifBlank { "Pocket Manager $tagName" }
                val body = json.optString("body").trim()
                val htmlUrl = json.optString("html_url").trim()
                val publishedAt = json.optString("published_at").trim().take(10)

                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkFileName = "pocket-manager-latest.apk"
                var apkSize = 0L

                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name").trim()
                        val dlUrl = asset.optString("browser_download_url").trim()
                        if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank()) {
                            apkUrl = dlUrl
                            apkFileName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putLong(KEY_LAST_CHECK_AT, System.currentTimeMillis()).apply()
                hasCompletedStartupCheck = true

                if (tagName.isBlank()) {
                    val msg = "Latest GitHub Release is missing a valid version tag."
                    if (manual) {
                        _state.value = OtaUpdateState.Error(msg, manual = true)
                        notifyToast(msg, true)
                    } else {
                        _state.value = OtaUpdateState.Idle
                    }
                    return@launch
                }

                val cleanVersion = normalizeVersionString(tagName)
                val explicitBuildCode = extractExplicitBuildCode(releaseName, body)
                val estimatedCode = explicitBuildCode ?: extractFallbackBuildNumber(cleanVersion)

                val isNewer = isRemoteVersionNewer(
                    remoteVersion = cleanVersion,
                    remoteExplicitBuildCode = explicitBuildCode,
                    installedVersion = installedVersionName,
                    installedBuildCode = installedVersionCode
                )

                if (!isNewer) {
                    _state.value = OtaUpdateState.UpToDate(
                        currentVersionName = installedVersionName,
                        currentVersionCode = installedVersionCode,
                        latestTag = tagName
                    )
                    if (manual) {
                        notifyToast("Up to date — installed v$installedVersionName (latest tag: $tagName)", false)
                    }
                    return@launch
                }

                if (apkUrl.isBlank()) {
                    val msg = "Newer tag $tagName found on GitHub, but no .apk asset is attached to that release yet."
                    if (manual) {
                        _state.value = OtaUpdateState.Error(msg, manual = true)
                        notifyToast(msg, true)
                    } else {
                        _state.value = OtaUpdateState.Idle
                    }
                    return@launch
                }

                val release = GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = cleanVersion,
                    estimatedVersionCode = estimatedCode,
                    releaseName = releaseName,
                    releaseNotes = body.ifBlank {
                        "A new Pocket Manager update ($tagName) is ready to install with the latest improvements and fixes."
                    },
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkFileName,
                    apkSizeBytes = apkSize,
                    htmlUrl = htmlUrl,
                    publishedAt = publishedAt
                )

                val shouldShowDialog = manual || dismissedTagInSession != tagName
                _state.value = OtaUpdateState.UpdateAvailable(
                    release = release,
                    showDialog = shouldShowDialog
                )
                if (manual) {
                    notifyToast("New update available: $tagName", false)
                }
            } catch (e: Exception) {
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unable to reach api.github.com"
                val msg = "Network error (${e.javaClass.simpleName}): $detail"
                if (manual) {
                    _state.value = OtaUpdateState.Error(msg, manual = true)
                    notifyToast(msg, true)
                } else {
                    _state.value = OtaUpdateState.Idle
                }
            }
        }
    }

    fun dismissUpdateDialogForLater(context: Context) {
        val current = _state.value
        val release = when (current) {
            is OtaUpdateState.UpdateAvailable -> current.release
            is OtaUpdateState.ReadyToInstall -> current.release
            is OtaUpdateState.Error -> current.release
            else -> null
        }
        if (release != null) {
            dismissedTagInSession = release.tagName
            _state.value = OtaUpdateState.UpdateAvailable(release = release, showDialog = false)
        } else {
            _state.value = OtaUpdateState.Idle
        }
    }

    fun reopenAvailableUpdateDialog() {
        val current = _state.value
        if (current is OtaUpdateState.UpdateAvailable) {
            _state.value = current.copy(showDialog = true)
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val current = _state.value
        if (current is OtaUpdateState.Downloading) {
            _state.value = OtaUpdateState.UpdateAvailable(release = current.release, showDialog = true)
        }
    }

    fun downloadAndInstall(
        context: Context,
        release: GitHubReleaseInfo,
        onInstallResult: (InstallLaunchResult) -> Unit
    ) {
        if (downloadJob?.isActive == true) return
        val appCtx = context.applicationContext

        _state.value = OtaUpdateState.Downloading(
            release = release,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes
        )

        downloadJob = scope.launch {
            val updatesDir = File(appCtx.cacheDir, "updates").apply { mkdirs() }
            val targetApk = File(updatesDir, "pocket-manager-latest.apk")
            val tempApk = File(updatesDir, "pocket-manager-latest.apk.part")

            var conn: HttpURLConnection? = null
            try {
                if (tempApk.exists()) tempApk.delete()

                conn = openConnectionFollowingRedirects(release.apkDownloadUrl)
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }

                val headerLength = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                var lastReportedPct = -1
                var lastEmitTime = 0L

                BufferedInputStream(conn.inputStream, 16 * 1024).use { input ->
                    FileOutputStream(tempApk).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (!isActive) throw CancellationException("Download cancelled")
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val pct = if (headerLength > 0L) {
                                ((downloaded * 100L) / headerLength).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            val now = System.currentTimeMillis()
                            if (pct != lastReportedPct || (now - lastEmitTime) >= 150L) {
                                lastReportedPct = pct
                                lastEmitTime = now
                                _state.value = OtaUpdateState.Downloading(
                                    release = release,
                                    progressPercent = pct,
                                    downloadedBytes = downloaded,
                                    totalBytes = headerLength
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded < 100_000L) {
                    throw IllegalStateException("Downloaded APK file appears incomplete.")
                }

                if (targetApk.exists()) targetApk.delete()
                if (!tempApk.renameTo(targetApk)) {
                    tempApk.copyTo(targetApk, overwrite = true)
                    tempApk.delete()
                }

                val installResult = launchApkInstaller(appCtx, targetApk.absolutePath)
                _state.value = OtaUpdateState.ReadyToInstall(
                    release = release,
                    apkFilePath = targetApk.absolutePath,
                    needsInstallPermissionHint = installResult == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
                )
                withContext(Dispatchers.Main) {
                    onInstallResult(installResult)
                }
            } catch (_: CancellationException) {
                runCatching { if (tempApk.exists()) tempApk.delete() }
                _state.value = OtaUpdateState.UpdateAvailable(release = release, showDialog = true)
            } catch (e: Exception) {
                runCatching { if (tempApk.exists()) tempApk.delete() }
                _state.value = OtaUpdateState.Error(
                    message = "Download failed: ${e.localizedMessage ?: "Network interrupted"}",
                    manual = true,
                    release = release
                )
                withContext(Dispatchers.Main) {
                    onInstallResult(InstallLaunchResult.ERROR)
                }
            } finally {
                runCatching { conn?.disconnect() }
                downloadJob = null
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFilePath: String): InstallLaunchResult {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || apkFile.length() < 100_000L) {
            return InstallLaunchResult.FILE_MISSING
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(permIntent)
                InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
            }.getOrDefault(InstallLaunchResult.ERROR)
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED
        } catch (_: Exception) {
            InstallLaunchResult.ERROR
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes / 1024.0
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0 until 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", "PocketManager-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect location missing (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK")
    }

    /**
     * Strips leading `"v"`, `"V"`, or tag prefixes (e.g. `"release-v1.2.0"` -> `"1.2.0"`).
     */
    internal fun normalizeVersionString(tag: String): String {
        val trimmed = tag.trim()
        val firstDigitIdx = trimmed.indexOfFirst { it.isDigit() }
        if (firstDigitIdx < 0) return trimmed.removePrefix("v").removePrefix("V").trim()
        return trimmed.substring(firstDigitIdx).trim()
    }

    /**
     * Extracts numeric semantic version components from the core version segment
     * (e.g., `"v1.2.15"` -> `[1, 2, 15]`, `"1.2.0-beta.1"` -> `[1, 2, 0]`).
     */
    internal fun parseSemanticVersionParts(version: String): List<Int> {
        val normalized = normalizeVersionString(version)
        val coreSegment = Regex("""^\d+(?:\.\d+)*""").find(normalized)?.value
            ?: return Regex("""\d+""").findAll(normalized).mapNotNull { it.value.toIntOrNull() }.toList()
        return coreSegment.split(".").mapNotNull { it.toIntOrNull() }
    }

    /**
     * Parses explicit Android versionCode / Build number from release notes or title
     * (e.g., `"Build #116"` or `"versionCode: 116"`).
     */
    internal fun extractExplicitBuildCode(releaseName: String, releaseBody: String): Int? {
        val combined = "$releaseName\n$releaseBody"
        val match = Regex("""(?i)(?:build\s*#|versionCode\s*[:=#]?\s*)(\d+)""").find(combined)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractFallbackBuildNumber(cleanVersion: String): Int {
        val parts = parseSemanticVersionParts(cleanVersion)
        return when {
            parts.size >= 3 -> parts[2]
            parts.size == 1 -> parts[0]
            else -> parts.lastOrNull() ?: 1
        }
    }

    /**
     * Semantically compares remote release tag against installed app version (stripping any
     * leading `"v"` prefix) and falls back to explicit `versionCode` comparison on ties.
     */
    internal fun isRemoteVersionNewer(
        remoteVersion: String,
        remoteExplicitBuildCode: Int?,
        installedVersion: String,
        installedBuildCode: Int
    ): Boolean {
        val remoteParts = parseSemanticVersionParts(remoteVersion)
        val localParts = parseSemanticVersionParts(installedVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return remoteExplicitBuildCode != null && remoteExplicitBuildCode > installedBuildCode
    }
}
