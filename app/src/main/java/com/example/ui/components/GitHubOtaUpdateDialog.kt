package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GitHubReleaseInfo
import com.example.domain.GitHubUpdateManager
import com.example.domain.InstallLaunchResult
import com.example.domain.OtaUpdateState
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
fun GitHubOtaUpdateDialog(
    otaState: OtaUpdateState,
    onToast: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val c = PocketTheme.colors

    val release: GitHubReleaseInfo? = when (otaState) {
        is OtaUpdateState.UpdateAvailable -> if (otaState.showDialog) otaState.release else null
        is OtaUpdateState.Downloading -> otaState.release
        is OtaUpdateState.ReadyToInstall -> otaState.release
        is OtaUpdateState.Error -> if (otaState.manual) otaState.release else null
        else -> null
    }
    if (release == null) return

    val isDownloading = otaState is OtaUpdateState.Downloading
    val isReady = otaState is OtaUpdateState.ReadyToInstall
    val isError = otaState is OtaUpdateState.Error

    val cleanedNotes = release.releaseNotes
        .replace("**", "")
        .replace("`", "")
        .trim()

    PocketModal(
        open = true,
        onClose = {
            if (isDownloading) {
                GitHubUpdateManager.cancelDownload()
            } else {
                GitHubUpdateManager.dismissUpdateDialogForLater(context)
            }
        },
        title = when {
            isDownloading -> "Downloading Update..."
            isReady -> "Update Ready to Install"
            isError -> "Update Download Interrupted"
            else -> "Update Available"
        },
        sub = release.releaseName,
        footer = {
            when (otaState) {
                is OtaUpdateState.Downloading -> {
                    PocketBtn(
                        text = "Cancel Download",
                        variant = BtnVariant.GHOST,
                        size = BtnSize.SM,
                        testTag = "ota_cancel_download_button",
                        onClick = { GitHubUpdateManager.cancelDownload() }
                    )
                }

                is OtaUpdateState.ReadyToInstall -> {
                    PocketBtn(
                        text = "Later",
                        variant = BtnVariant.GHOST,
                        size = BtnSize.SM,
                        testTag = "ota_later_button",
                        onClick = { GitHubUpdateManager.dismissUpdateDialogForLater(context) }
                    )
                    PocketBtn(
                        text = "Install Update",
                        variant = BtnVariant.PRIMARY,
                        size = BtnSize.SM,
                        testTag = "ota_install_now_button",
                        icon = {
                            Icon(
                                imageVector = Icons.Default.InstallMobile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            when (GitHubUpdateManager.launchApkInstaller(context, otaState.apkFilePath)) {
                                InstallLaunchResult.LAUNCHED -> {
                                    onToast("Opening Android installer — your data stays 100% safe", false)
                                }
                                InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                                    onToast("Allow 'Install unknown apps' for Pocket Manager, then tap Install Update", false)
                                }
                                InstallLaunchResult.FILE_MISSING -> {
                                    GitHubUpdateManager.downloadAndInstall(context, release) { res ->
                                        if (res == InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                                            onToast("Allow 'Install unknown apps' for Pocket Manager to finish installing", false)
                                        }
                                    }
                                }
                                InstallLaunchResult.ERROR -> {
                                    onToast("Could not launch installer on this device", true)
                                }
                            }
                        }
                    )
                }

                else -> {
                    PocketBtn(
                        text = "Later",
                        variant = BtnVariant.GHOST,
                        size = BtnSize.SM,
                        testTag = "ota_later_button",
                        onClick = { GitHubUpdateManager.dismissUpdateDialogForLater(context) }
                    )
                    PocketBtn(
                        text = if (isError) "Retry Update" else "Update Now",
                        variant = BtnVariant.PRIMARY,
                        size = BtnSize.SM,
                        testTag = "ota_update_now_button",
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            GitHubUpdateManager.downloadAndInstall(context, release) { result ->
                                when (result) {
                                    InstallLaunchResult.LAUNCHED -> {
                                        onToast("APK downloaded — launching system installer", false)
                                    }
                                    InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                                        onToast("Enable 'Allow from this source' and return to install", false)
                                    }
                                    InstallLaunchResult.ERROR -> {
                                        onToast("Update download or install encountered an error", true)
                                    }
                                    InstallLaunchResult.FILE_MISSING -> Unit
                                }
                            }
                        }
                    )
                }
            }
        }
    ) {
        // Version comparison hero badge row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0E2C24), Color(0xFF061511))
                    )
                )
                .border(1.dp, Color(0xFF4EE0B0).copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(c.brand500, c.brand700))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.NewReleases,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PocketBadge(
                        text = "v${GitHubUpdateManager.installedVersionName}",
                        tone = BadgeTone.DARK
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "to",
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(14.dp)
                    )
                    PocketBadge(
                        text = release.tagName,
                        tone = BadgeTone.BRAND
                    )
                }
                val sizeLabel = GitHubUpdateManager.formatBytes(release.apkSizeBytes)
                val metaText = buildString {
                    append(release.apkFileName)
                    if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
                    if (release.publishedAt.isNotBlank()) append(" · ${release.publishedAt}")
                }
                Text(
                    text = metaText,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }

        // Download progress bar
        if (otaState is OtaUpdateState.Downloading) {
            WellBox(padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Downloading APK directly...",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "${otaState.progressPercent}%",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.brand600
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                PocketBar(
                    value = otaState.progressPercent.toDouble(),
                    color = c.brand500,
                    height = 9.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
                val dlStr = GitHubUpdateManager.formatBytes(otaState.downloadedBytes).ifBlank { "0 KB" }
                val totStr = GitHubUpdateManager.formatBytes(otaState.totalBytes)
                Text(
                    text = if (totStr.isNotBlank()) "$dlStr of $totStr downloaded" else "$dlStr downloaded",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink600
                )
            }
        }

        // Ready-to-install hint
        if (otaState is OtaUpdateState.ReadyToInstall) {
            WellBox(padding = 12.dp) {
                Text(
                    text = if (otaState.needsInstallPermissionHint) {
                        "APK downloaded! Enable 'Allow from this source' in Android Settings, then tap Install Update below. All your existing accounts, transactions, and backups stay 100% intact."
                    } else {
                        "APK downloaded and ready! Tap Install Update to upgrade seamlessly in-place with zero data loss."
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    color = c.brand700
                )
            }
        }

        // Error banner if download failed
        if (otaState is OtaUpdateState.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.coralSoft)
                    .border(1.dp, c.coral.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = c.coral,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = otaState.message,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.coral
                )
            }
        }

        // Release notes box
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "WHAT'S NEW",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                color = c.ink600
            )
            WellBox(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                Text(
                    text = cleanedNotes,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = c.ink800
                )
            }
        }
    }
}
