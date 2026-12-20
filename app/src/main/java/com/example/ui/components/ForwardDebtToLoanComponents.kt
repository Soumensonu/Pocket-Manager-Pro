package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AccountBalance
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.ForwardDebtToLoanHelper

private val FwdEmeraldBg = Color(0xFF0B1A16)
private val FwdEmeraldCard = Color(0xFF102620)
private val FwdEmeraldBorder = Color(0xFF21463B)
private val FwdMintAccent = Color(0xFF52E0A1)
private val FwdMintSoft = Color(0xFFA7EED0)
private val FwdCoral = Color(0xFFFF7A6E)
private val FwdAmber = Color(0xFFF3B755)

/**
 * Reusable dark-emerald & mint section rendered inside the receivable
 * "Record collection" dialog so users can optionally forward collected funds
 * directly to an active Loan or Credit Card account as a linked transfer.
 */
@Composable
fun ForwardDebtToLoanSection(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    sourceAccountId: Int?,
    allAccounts: List<AccountBalance>,
    targetAccountId: Int?,
    onTargetAccountChange: (Int?) -> Unit,
    forwardAmountText: String,
    onForwardAmountChange: (String) -> Unit,
    collectedTotalPaise: Long,
    modifier: Modifier = Modifier
) {
    val eligibleTargets = remember(allAccounts, sourceAccountId) {
        allAccounts.filter { ForwardDebtToLoanHelper.isEligibleTarget(it, sourceAccountId) }
    }
    val hasSourceAccount = sourceAccountId != null && sourceAccountId > 0
    val effectiveTarget = eligibleTargets.find { it.id == targetAccountId }
    val forwardPaise = remember(forwardAmountText) {
        MemberExpenseReportEngine.toMinorUnits(forwardAmountText.toDoubleOrNull() ?: 0.0)
    }
    val collectedFormatted = remember(collectedTotalPaise) {
        MemberExpenseReportEngine.formatMinorUnits(collectedTotalPaise)
    }
    val hasAmountError = enabled && hasSourceAccount && eligibleTargets.isNotEmpty() &&
        (forwardPaise <= 0L || (collectedTotalPaise > 0L && forwardPaise > collectedTotalPaise))

    val toggleCd = stringResource(R.string.forward_debt_toggle_content_desc)
    val iconCd = stringResource(R.string.forward_debt_icon_content_desc)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FwdEmeraldBg)
            .border(
                width = 1.dp,
                color = if (enabled) FwdMintAccent.copy(alpha = 0.55f) else FwdEmeraldBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(12.dp)
            .testTag("forward_debt_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Toggle Row (48.dp min touch target)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onToggle(!enabled) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("forward_debt_toggle_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (enabled) FwdMintAccent.copy(alpha = 0.18f) else FwdEmeraldCard)
                    .border(
                        width = 1.dp,
                        color = if (enabled) FwdMintAccent.copy(alpha = 0.45f) else FwdEmeraldBorder,
                        shape = RoundedCornerShape(10.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = iconCd,
                    tint = if (enabled) FwdMintAccent else FwdMintSoft.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.forward_debt_toggle_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.forward_debt_toggle_subtitle),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.5.sp,
                    color = FwdMintSoft.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = FwdEmeraldBg,
                    checkedTrackColor = FwdMintAccent,
                    uncheckedThumbColor = FwdMintSoft.copy(alpha = 0.75f),
                    uncheckedTrackColor = FwdEmeraldCard,
                    uncheckedBorderColor = FwdEmeraldBorder
                ),
                modifier = Modifier
                    .semantics { contentDescription = toggleCd }
                    .testTag("forward_debt_toggle_switch")
            )
        }

        AnimatedVisibility(visible = enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = FwdEmeraldBorder)

                when {
                    !hasSourceAccount -> {
                        InfoBanner(
                            text = stringResource(R.string.forward_debt_no_source_account),
                            tint = FwdAmber,
                            tag = "forward_debt_no_source_msg"
                        )
                    }

                    eligibleTargets.isEmpty() -> {
                        InfoBanner(
                            text = stringResource(R.string.forward_debt_no_eligible_accounts),
                            tint = FwdAmber,
                            tag = "forward_debt_no_eligible_msg"
                        )
                    }

                    else -> {
                        // Target Loan / Credit Card Account Picker
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.forward_debt_target_label),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = FwdMintSoft
                            )
                            val options = eligibleTargets.map { acct ->
                                val detail = if (acct.isCreditCard) {
                                    stringResource(
                                        R.string.forward_debt_summary_card_due,
                                        MemberExpenseReportEngine.formatMinorUnits(acct.currentDuePaise, compact = true),
                                        MemberExpenseReportEngine.formatMinorUnits(acct.availableLimitPaise, compact = true)
                                    )
                                } else {
                                    stringResource(
                                        R.string.forward_debt_summary_balance,
                                        FormatUtils.money(acct.balance, compact = true)
                                    )
                                }
                                SelectOption<Int?>(
                                    value = acct.id,
                                    label = "${acct.name} · $detail"
                                )
                            }
                            PocketSelect(
                                value = effectiveTarget?.id,
                                onValueChange = onTargetAccountChange,
                                options = options,
                                placeholder = stringResource(R.string.forward_debt_target_placeholder),
                                modifier = Modifier.testTag("forward_debt_target_select")
                            )
                        }

                        // Optional Editable Forward Amount Input
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.forward_debt_amount_label),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = FwdMintSoft
                            )
                            PocketMoneyInput(
                                value = forwardAmountText,
                                onValueChange = onForwardAmountChange,
                                placeholder = stringResource(R.string.forward_debt_amount_placeholder),
                                modifier = Modifier.testTag("forward_debt_amount_input")
                            )
                            Text(
                                text = if (hasAmountError) {
                                    stringResource(R.string.forward_debt_error_invalid_amount)
                                } else {
                                    stringResource(R.string.forward_debt_amount_hint, collectedFormatted)
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = if (hasAmountError) FwdCoral else FwdMintSoft.copy(alpha = 0.68f),
                                modifier = Modifier.testTag("forward_debt_amount_hint")
                            )
                        }

                        // Live Preview Pill
                        if (effectiveTarget != null && forwardPaise > 0L && forwardPaise <= collectedTotalPaise) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FwdEmeraldCard,
                                border = BorderStroke(1.dp, FwdMintAccent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (effectiveTarget.isCreditCard) {
                                            Icons.Default.CreditCard
                                        } else {
                                            Icons.Default.AccountBalance
                                        },
                                        contentDescription = iconCd,
                                        tint = FwdMintAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.forward_debt_summary_preview,
                                            MemberExpenseReportEngine.formatMinorUnits(forwardPaise),
                                            effectiveTarget.name
                                        ),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.5.sp,
                                        color = FwdMintAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("forward_debt_preview_text")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoBanner(
    text: String,
    tint: Color,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.1f))
            .border(1.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.WarningAmber,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.sp,
            color = tint
        )
    }
}
