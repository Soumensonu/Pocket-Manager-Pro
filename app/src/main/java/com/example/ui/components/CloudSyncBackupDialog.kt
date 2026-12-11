package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DriveBackupFileInfo
import com.example.domain.GitHubUpdateManager
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily

@Composable
fun NewerCloudBackupDialog(
    cloudFile: DriveBackupFileInfo?,
    activeProfileName: String,
    isRestoring: Boolean,
    onRestoreNow: () -> Unit,
    onKeepLocal: () -> Unit
) {
    if (cloudFile == null) return
    val c = PocketTheme.colors

    val sourceDevice = cloudFile.deviceModel.trim().ifBlank { "another device" }
    val timeLabel = cloudFile.friendlyTimeLabel
    val sizeLabel = if (cloudFile.sizeBytes > 0L) {
        GitHubUpdateManager.formatBytes(cloudFile.sizeBytes)
    } else {
        ""
    }

    PocketModal(
        open = true,
        onClose = {
            if (!isRestoring) {
                onKeepLocal()
            }
        },
        title = if (isRestoring) "Restoring Cloud Backup..." else "New Cloud Backup Available",
        sub = "Google Drive sync · $activeProfileName workspace",
        footer = {
            PocketBtn(
                text = "Keep Local",
                variant = BtnVariant.GHOST,
                size = BtnSize.SM,
                enabled = !isRestoring,
                testTag = "cloud_sync_keep_local_button",
                onClick = onKeepLocal
            )
            PocketBtn(
                text = if (isRestoring) "Restoring..." else "Restore Now",
                variant = BtnVariant.PRIMARY,
                size = BtnSize.SM,
                enabled = !isRestoring,
                testTag = "cloud_sync_restore_now_button",
                icon = {
                    if (isRestoring) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                onClick = onRestoreNow
            )
        }
    ) {
        // Hero dark-slate emerald card showing source device and backup timestamp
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
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(c.brand500, c.brand700))),
                contentAlignment = Alignment.Center
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = null,
                        tint = Color(0xFF4EE0B0),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Updated from $sourceDevice",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color.White
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = buildString {
                            append(timeLabel)
                            if (sizeLabel.isNotBlank()) append(" · $sizeLabel")
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }
                PocketBadge(
                    text = activeProfileName,
                    tone = BadgeTone.BRAND
                )
            }
        }

        // Loading indicator box during restore
        if (isRestoring) {
            WellBox(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = c.brand600
                    )
                    Text(
                        text = "Downloading snapshot from Google Drive and refreshing your local workspace...",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = c.ink800
                    )
                }
            }
        }

        // Restore note
        WellBox(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = c.amberGlow,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Text(
                    text = "Restoring will replace this device's current $activeProfileName data with the newer backup from $sourceDevice. Choose Keep Local to continue using your on-device data.",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = c.ink800
                )
            }
        }
    }
}
