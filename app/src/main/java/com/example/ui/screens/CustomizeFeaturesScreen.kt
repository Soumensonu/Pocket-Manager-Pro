package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeatureFlagKey
import com.example.data.FeatureFlags
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily

private val CustomizeEmeraldBg = Color(0xFF0B1A16)
private val CustomizeEmeraldCard = Color(0xFF102620)
private val CustomizeEmeraldBorder = Color(0xFF21463B)
private val CustomizeMintAccent = Color(0xFF52E0A1)
private val CustomizeMintSoft = Color(0xFFA7EED0)
private val CustomizeMutedText = Color(0xFF9CB8AE)

private fun iconForFeatureFlag(key: FeatureFlagKey): ImageVector = when (key) {
    FeatureFlagKey.SMART_SMS_GMAIL_READER -> Icons.Default.Sms
    FeatureFlagKey.CREDIT_CARDS -> Icons.Default.CreditCard
    FeatureFlagKey.DEBTS_AND_LOANS -> Icons.Default.Payments
    FeatureFlagKey.SPLIT_AND_SHARE -> Icons.Default.Groups
    FeatureFlagKey.GOALS_AND_BUDGETS -> Icons.Default.TrackChanges
    FeatureFlagKey.RECURRING_AND_DEPOSITS -> Icons.Default.EventRepeat
    FeatureFlagKey.CLIENT_PROJECTS -> Icons.Default.BusinessCenter
    FeatureFlagKey.NOTES_AND_CHECKLISTS -> Icons.Default.StickyNote2
    FeatureFlagKey.INVESTMENTS -> Icons.Default.TrendingUp
}

@Composable
fun CustomizeFeaturesScreen(
    workspaceName: String,
    flags: FeatureFlags,
    onToggleFlag: (FeatureFlagKey, Boolean) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(CustomizeEmeraldBg, Color(0xFF0E211C))
                )
            )
            .border(1.dp, CustomizeEmeraldBorder, RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("customize_features_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header banner
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CustomizeMintAccent.copy(alpha = 0.16f))
                        .border(1.dp, CustomizeMintAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DashboardCustomize,
                        contentDescription = "Customize Features",
                        tint = CustomizeMintAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Features",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Workspace: $workspaceName",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = CustomizeMintSoft.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(CustomizeMintAccent.copy(alpha = 0.16f))
                    .border(1.dp, CustomizeMintAccent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("customize_features_count_badge")
            ) {
                Text(
                    text = "${flags.enabledCount}/${flags.totalCount} ON",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = CustomizeMintAccent
                )
            }
        }

        // Reassuring helper note
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CustomizeEmeraldCard)
                .border(1.dp, CustomizeEmeraldBorder, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = "Data safety notice",
                tint = CustomizeMintAccent,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Text(
                text = "Turn off modules you don't use to keep menus and dashboards simple. Your saved data is never deleted.",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = CustomizeMintSoft.copy(alpha = 0.92f)
            )
        }

        // 8 Module toggle switches
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FeatureFlagKey.entries.forEach { key ->
                val enabled = flags.isEnabled(key)
                FeatureFlagToggleRow(
                    flagKey = key,
                    enabled = enabled,
                    onToggle = { next -> onToggleFlag(key, next) }
                )
            }
        }

        // Always-on core essentials reminder
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E241E))
                .border(1.dp, CustomizeEmeraldBorder.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Core features always visible",
                tint = CustomizeMutedText,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "Always visible: Dashboard, Accounts, Transactions, Basic Reports, Backup/Restore, and Settings.",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = CustomizeMutedText
            )
        }

        // Reset All button
        OutlinedButton(
            onClick = onResetAll,
            enabled = !flags.allEnabled,
            shape = RoundedCornerShape(14.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (flags.allEnabled) CustomizeEmeraldBorder else CustomizeMintAccent.copy(alpha = 0.65f)
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = CustomizeMintAccent,
                disabledContentColor = CustomizeMutedText.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("reset_feature_flags_button")
        ) {
            Icon(
                imageVector = Icons.Default.RestartAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Reset All to Default (All ON)",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun FeatureFlagToggleRow(
    flagKey: FeatureFlagKey,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) CustomizeEmeraldCard else Color(0xFF0D1D19))
            .border(
                width = 1.dp,
                color = if (enabled) CustomizeMintAccent.copy(alpha = 0.32f) else CustomizeEmeraldBorder.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(
                role = Role.Switch,
                onClickLabel = "Toggle ${flagKey.title}"
            ) { onToggle(!enabled) }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("feature_toggle_row_${flagKey.prefKey}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (enabled) CustomizeMintAccent.copy(alpha = 0.14f)
                    else Color.White.copy(alpha = 0.05f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = iconForFeatureFlag(flagKey),
                contentDescription = flagKey.title,
                tint = if (enabled) CustomizeMintAccent else CustomizeMutedText.copy(alpha = 0.65f),
                modifier = Modifier.size(19.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = flagKey.title,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = if (enabled) Color.White else CustomizeMutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = flagKey.description,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = if (enabled) CustomizeMintSoft.copy(alpha = 0.78f) else CustomizeMutedText.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CustomizeEmeraldBg,
                checkedTrackColor = CustomizeMintAccent,
                checkedBorderColor = CustomizeMintAccent,
                uncheckedThumbColor = CustomizeMutedText,
                uncheckedTrackColor = Color(0xFF17312A),
                uncheckedBorderColor = CustomizeEmeraldBorder
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .semantics { contentDescription = "${flagKey.title} switch" }
                .testTag("feature_toggle_${flagKey.prefKey}")
        )
    }
}
