package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.CategoryEntity
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.aiimport.GeminiModelOption
import com.example.domain.statement.StatementDraftRow
import com.example.domain.statement.StatementRowKind
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily

internal data class StatementMerchantBucketGroup(
    val merchantKey: String,
    val displayName: String,
    val txType: String,
    val categoryId: Int?,
    val count: Int,
    val totalAmountPaise: Long,
    val selectedCount: Int,
    val rowIds: List<String>
)

@Composable
internal fun StatementCompactBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StatementInlineActionChip(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (filled) accent.copy(alpha = 0.22f) else AiHubCard,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 40.dp)
            .border(
                1.dp,
                if (filled) accent.copy(alpha = 0.65f) else AiHubBorder,
                RoundedCornerShape(9.dp)
            )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = if (filled) accent else AiHubText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun StatementMerchantGroupCard(
    group: StatementMerchantBucketGroup,
    categoriesById: Map<Int, CategoryEntity>,
    rememberRule: Boolean,
    alwaysAskMode: Boolean,
    onToggleSelectAll: () -> Unit,
    onToggleRemember: (Boolean) -> Unit,
    onToggleAlwaysAsk: (Boolean) -> Unit,
    onChangeType: (String) -> Unit,
    onPickCategory: () -> Unit
) {
    val totalStr = FormatUtils.money(FinanceEngine.fromPaise(group.totalAmountPaise))
    val catLabel = group.categoryId?.let { categoriesById[it]?.name } ?: stringResource(R.string.statement_uncategorized)
    val allChecked = group.selectedCount == group.count && group.count > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AiHubCardElevated)
            .border(1.dp, AiHubMint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = allChecked,
                onCheckedChange = { onToggleSelectAll() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    checkmarkColor = AiHubMintDark,
                    uncheckedColor = AiHubMuted
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.displayName,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.statement_group_meta, group.count, totalStr),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = AiHubMuted
                )
            }
            StatementCompactBadge(label = stringResource(R.string.statement_badge_rule), color = AiHubMint)
        }

        // Inline Type & Category controls affecting ALL rows in this group
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "expense" to R.string.statement_type_expense,
                "income" to R.string.statement_type_income,
                "transfer" to R.string.statement_type_transfer
            ).forEach { (typeVal, strRes) ->
                val isSel = group.txType == typeVal
                StatementInlineActionChip(
                    label = stringResource(strRes),
                    accent = if (typeVal == "income") AiHubMint else if (typeVal == "transfer") AiHubCyan else AiHubAmber,
                    filled = isSel,
                    onClick = { onChangeType(typeVal) }
                )
            }
            if (group.txType != "transfer") {
                StatementInlineActionChip(
                    label = "${stringResource(R.string.statement_pick_category)}: $catLabel",
                    accent = AiHubMint,
                    filled = group.categoryId != null,
                    onClick = onPickCategory
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleRemember(!rememberRule) }
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = rememberRule,
                    onCheckedChange = onToggleRemember,
                    colors = CheckboxDefaults.colors(
                        checkedColor = AiHubMint,
                        checkmarkColor = AiHubMintDark,
                        uncheckedColor = AiHubMuted
                    )
                )
                Text(
                    text = stringResource(R.string.statement_remember_rule),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = AiHubText
                )
            }

            if (rememberRule) {
                StatementInlineActionChip(
                    label = stringResource(R.string.statement_mixed_always_ask),
                    accent = AiHubAmber,
                    filled = alwaysAskMode,
                    onClick = { onToggleAlwaysAsk(!alwaysAskMode) }
                )
            }
        }
    }
}

@Composable
internal fun StatementRowReviewCard(
    row: StatementDraftRow,
    categoriesById: Map<Int, CategoryEntity>,
    accountsById: Map<Int, AccountEntity>,
    showRememberToggle: Boolean,
    rememberRule: Boolean,
    alwaysAskMode: Boolean,
    onToggleSelect: () -> Unit,
    onChangeType: (String) -> Unit,
    onPickCategory: () -> Unit,
    onPickDestAccount: () -> Unit,
    onToggleRemember: (Boolean) -> Unit = {},
    onToggleAlwaysAsk: (Boolean) -> Unit = {},
    savedAsAlwaysAsk: Boolean = false,
    onQuickSaveAlwaysAsk: (() -> Unit)? = null
) {
    val amtStr = FormatUtils.money(FinanceEngine.fromPaise(row.amountPaise))
    val amountColor = when (row.txType) {
        "income" -> AiHubMint
        "transfer" -> AiHubCyan
        else -> AiHubText
    }
    val catLabel = row.categoryId?.let { categoriesById[it]?.name } ?: stringResource(R.string.statement_uncategorized)
    val toAccLabel = row.toAccountId?.let { accountsById[it]?.name } ?: stringResource(R.string.statement_account_placeholder)
    val srcAccName = accountsById[row.sourceAccountId]?.name.orEmpty()
    val borderColor = when {
        row.crossStatementPairRowId != null -> AiHubCyan.copy(alpha = 0.5f)
        row.inferredKind == StatementRowKind.EMI_REVIEW -> AiHubAmber.copy(alpha = 0.55f)
        row.isDuplicateSuspect -> AiHubCoral.copy(alpha = 0.45f)
        else -> AiHubBorder
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(AiHubCardElevated)
            .border(1.dp, borderColor, RoundedCornerShape(13.dp))
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = row.selected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    checkmarkColor = AiHubMintDark,
                    uncheckedColor = AiHubMuted
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.displayMerchant,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(row.date)
                        if (srcAccName.isNotBlank()) {
                            append(" • ")
                            append(srcAccName)
                        }
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = AiHubMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = (if (row.txType == "income") "+" else if (row.txType == "expense") "−" else "") + amtStr,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = amountColor
            )
        }

        // Tags row
        val hasBadges = row.inferredKind == StatementRowKind.EMI_REVIEW ||
            row.crossStatementPairRowId != null ||
            row.inferredKind == StatementRowKind.REFUND ||
            row.inferredKind == StatementRowKind.CASHBACK ||
            row.inferredKind == StatementRowKind.FEE_OR_INTEREST ||
            row.inferredKind == StatementRowKind.CARD_BILL_PAYMENT ||
            row.isDuplicateSuspect ||
            row.matchedRuleId != null
        if (hasBadges) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (row.matchedRuleId != null) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_rule), AiHubMint)
                }
                if (row.inferredKind == StatementRowKind.EMI_REVIEW) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_emi), AiHubAmber)
                }
                if (row.crossStatementPairRowId != null) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_paired), AiHubCyan)
                }
                if (row.inferredKind == StatementRowKind.CARD_BILL_PAYMENT) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_bill_pay), AiHubCyan)
                }
                if (row.inferredKind == StatementRowKind.REFUND) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_refund), AiHubMint)
                }
                if (row.inferredKind == StatementRowKind.CASHBACK) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_cashback), AiHubMint)
                }
                if (row.inferredKind == StatementRowKind.FEE_OR_INTEREST) {
                    StatementCompactBadge(stringResource(R.string.statement_badge_fee), AiHubCoral)
                }
                if (row.isDuplicateSuspect) {
                    StatementCompactBadge(
                        label = row.duplicateReason ?: stringResource(R.string.statement_badge_duplicate),
                        color = AiHubCoral
                    )
                }
            }
        }

        // Scrubbed narration snippet (never raw sensitive identifiers)
        if (row.scrubbedNarration.isNotBlank() && row.scrubbedNarration != row.displayMerchant) {
            Text(
                text = row.scrubbedNarration,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = AiHubMuted.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Inline Type & Category / To Account editors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "expense" to R.string.statement_type_expense,
                "income" to R.string.statement_type_income,
                "transfer" to R.string.statement_type_transfer
            ).forEach { (typeVal, strRes) ->
                StatementInlineActionChip(
                    label = stringResource(strRes),
                    accent = if (typeVal == "income") AiHubMint else if (typeVal == "transfer") AiHubCyan else AiHubAmber,
                    filled = row.txType == typeVal,
                    onClick = { onChangeType(typeVal) }
                )
            }
            if (row.txType == "transfer") {
                val missingDest = row.selected && (row.toAccountId == null || row.toAccountId == row.sourceAccountId)
                StatementInlineActionChip(
                    label = "${stringResource(R.string.statement_pick_dest_account)}: $toAccLabel",
                    accent = if (missingDest) AiHubCoral else AiHubCyan,
                    filled = true,
                    onClick = onPickDestAccount
                )
            } else {
                StatementInlineActionChip(
                    label = "${stringResource(R.string.statement_pick_category)}: $catLabel",
                    accent = AiHubMint,
                    filled = row.categoryId != null,
                    onClick = onPickCategory
                )
            }
        }

        if (showRememberToggle && row.merchantKey.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleRemember(!rememberRule) }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rememberRule,
                        onCheckedChange = onToggleRemember,
                        colors = CheckboxDefaults.colors(
                            checkedColor = AiHubMint,
                            checkmarkColor = AiHubMintDark,
                            uncheckedColor = AiHubMuted
                        )
                    )
                    Text(
                        text = stringResource(R.string.statement_remember_rule),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted
                    )
                }
                if (rememberRule) {
                    StatementInlineActionChip(
                        label = stringResource(R.string.statement_mixed_always_ask),
                        accent = AiHubAmber,
                        filled = alwaysAskMode,
                        onClick = { onToggleAlwaysAsk(!alwaysAskMode) }
                    )
                } else if (onQuickSaveAlwaysAsk != null) {
                    StatementInlineActionChip(
                        label = stringResource(
                            if (savedAsAlwaysAsk) R.string.statement_saved_always_ask_badge
                            else R.string.statement_save_always_ask_btn
                        ),
                        accent = AiHubAmber,
                        filled = savedAsAlwaysAsk,
                        onClick = onQuickSaveAlwaysAsk
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatementPdfPasswordDialog(
    isInvalidAttempt: Boolean,
    onUnlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            password = ""
            onDismiss()
        },
        containerColor = AiHubCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, null, tint = AiHubMint, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.statement_pdf_pw_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AiHubText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        if (isInvalidAttempt) R.string.statement_pdf_pw_invalid else R.string.statement_pdf_pw_required
                    ),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = if (isInvalidAttempt) AiHubCoral else AiHubMuted
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.statement_pdf_pw_label)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(
                                    if (visible) R.string.statement_pdf_pw_hide else R.string.statement_pdf_pw_show
                                ),
                                tint = AiHubMuted
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        cursorColor = AiHubMint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_pdf_password_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pw = password
                    password = ""
                    onUnlock(pw)
                },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("statement_pdf_password_unlock_btn")
            ) {
                Text(
                    text = stringResource(R.string.statement_pdf_pw_unlock),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (password.isNotEmpty()) AiHubMint else AiHubMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                password = ""
                onDismiss()
            }) {
                Text(
                    text = stringResource(R.string.statement_cancel_btn),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            }
        }
    )
}

@Composable
internal fun StatementScannedPdfDialog(
    pageCount: Int,
    isScanning: Boolean,
    errorMessage: String?,
    onScanPages: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    val maxSelectable = pageCount.coerceIn(1, 20)
    var selectedPages by remember(pageCount) {
        mutableStateOf<Set<Int>>(if (maxSelectable >= 1) setOf(0) else emptySet())
    }

    AlertDialog(
        onDismissRequest = { if (!isScanning) onDismiss() },
        containerColor = AiHubCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WarningAmber, null, tint = AiHubAmber, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.statement_scanned_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AiHubText
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.statement_scanned_body, pageCount.coerceAtLeast(1)),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = AiHubMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (idx in 0 until maxSelectable) {
                        val isSel = idx in selectedPages
                        StatementInlineActionChip(
                            label = stringResource(R.string.statement_scanned_page_chip, idx + 1),
                            accent = AiHubMint,
                            filled = isSel,
                            onClick = {
                                if (!isScanning) {
                                    selectedPages = when {
                                        isSel -> selectedPages - idx
                                        selectedPages.size < 2 -> selectedPages + idx
                                        else -> selectedPages.drop(1).toSet() + idx
                                    }
                                }
                            }
                        )
                    }
                }
                if (isScanning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = AiHubMint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.statement_scanned_rendering),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = AiHubMint
                        )
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = AiHubCoral
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onScanPages(selectedPages.sorted()) },
                enabled = !isScanning && selectedPages.isNotEmpty()
            ) {
                Text(
                    text = stringResource(R.string.statement_scanned_scan_btn, selectedPages.size),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (!isScanning && selectedPages.isNotEmpty()) AiHubMint else AiHubMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isScanning) {
                Text(
                    text = stringResource(R.string.statement_cancel_btn),
                    fontFamily = PlusJakartaFontFamily,
                    color = AiHubMuted
                )
            }
        }
    )
}

@Composable
internal fun StatementOfflinePromptDialog(
    merchantCount: Int,
    promptText: String,
    copied: Boolean,
    errorMessage: String?,
    onCopyPrompt: () -> Unit,
    onApplyJson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pastedReply by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = AiHubMint, modifier = Modifier.size(19.dp))
                Text(
                    text = stringResource(R.string.statement_offline_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AiHubText
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.statement_offline_sub, merchantCount),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    color = AiHubMuted
                )
                Surface(
                    onClick = onCopyPrompt,
                    shape = RoundedCornerShape(10.dp),
                    color = AiHubMint.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.dp, AiHubMint.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = AiHubMint,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (copied) R.string.statement_offline_copied else R.string.statement_offline_copy_btn
                            ),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = AiHubMint
                        )
                    }
                }
                OutlinedTextField(
                    value = pastedReply,
                    onValueChange = { pastedReply = it },
                    placeholder = { Text(stringResource(R.string.statement_offline_paste_hint), fontSize = 12.sp) },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = AiHubText),
                    minLines = 4,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiHubMint,
                        unfocusedBorderColor = AiHubBorder,
                        focusedTextColor = AiHubText,
                        unfocusedTextColor = AiHubText,
                        cursorColor = AiHubMint
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(errorMessage, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = AiHubCoral)
                }
                if (promptText.length > 0) {
                    Text(
                        text = "${promptText.length} chars",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = AiHubMuted.copy(alpha = 0.7f)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApplyJson(pastedReply) },
                enabled = pastedReply.isNotBlank()
            ) {
                Text(
                    text = stringResource(R.string.statement_offline_apply_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (pastedReply.isNotBlank()) AiHubMint else AiHubMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.statement_cancel_btn), fontFamily = PlusJakartaFontFamily, color = AiHubMuted)
            }
        }
    )
}

@Composable
internal fun StatementSwitchModelDialog(
    models: List<GeminiModelOption>,
    currentModelId: String,
    onSelectModel: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCard,
        title = {
            Text(
                text = stringResource(R.string.statement_switch_model_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText
            )
        },
        text = {
            if (models.isEmpty()) {
                Text(
                    text = stringResource(R.string.statement_switch_model_empty),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    color = AiHubMuted
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    models.forEach { m ->
                        val selected = m.id == currentModelId
                        Surface(
                            onClick = { onSelectModel(m.id) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AiHubMint.copy(alpha = 0.16f) else AiHubCardElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, if (selected) AiHubMint else AiHubBorder, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = m.displayName,
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = AiHubText
                                    )
                                    Text(
                                        text = m.id,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = AiHubMuted
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.Check, null, tint = AiHubMint, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.statement_open_settings_btn), fontFamily = SoraFontFamily, color = AiHubMint)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.statement_cancel_btn), fontFamily = PlusJakartaFontFamily, color = AiHubMuted)
            }
        }
    )
}

@Composable
internal fun StatementOptionListDialog(
    title: String,
    options: List<Triple<Int?, String, String?>>, // id, label, optional subtitle
    selectedId: Int?,
    allowClear: Boolean = false,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiHubCard,
        title = {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = AiHubText
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (allowClear) {
                    Surface(
                        onClick = { onSelect(null) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedId == null) AiHubMint.copy(alpha = 0.16f) else AiHubCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (selectedId == null) AiHubMint else AiHubBorder, RoundedCornerShape(10.dp))
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                text = stringResource(R.string.statement_picker_clear),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 13.sp,
                                color = AiHubMuted
                            )
                        }
                    }
                    HorizontalDivider(color = AiHubBorder)
                }
                options.forEach { (id, label, sub) ->
                    val isSel = id == selectedId
                    Surface(
                        onClick = { onSelect(id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) AiHubMint.copy(alpha = 0.16f) else AiHubCardElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, if (isSel) AiHubMint else AiHubBorder, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (sub != null) Icons.Rounded.AccountBalance else Icons.Rounded.Link,
                                contentDescription = null,
                                tint = if (isSel) AiHubMint else AiHubMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = AiHubText
                                )
                                if (!sub.isNullOrBlank()) {
                                    Text(
                                        text = sub,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = AiHubMuted
                                    )
                                }
                            }
                            if (isSel) {
                                Icon(Icons.Rounded.Check, null, tint = AiHubMint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.statement_cancel_btn), fontFamily = PlusJakartaFontFamily, color = AiHubMuted)
            }
        }
    )
}
