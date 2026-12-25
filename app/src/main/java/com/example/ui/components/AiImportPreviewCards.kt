package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccountEntity
import com.example.data.CategoryEntity
import com.example.domain.ChecklistPricing
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.aiimport.AiImportReasonKey
import com.example.domain.aiimport.ParsedImportBudgetPlan
import com.example.domain.aiimport.ParsedImportChecklist
import com.example.domain.aiimport.ParsedImportDebt
import com.example.domain.aiimport.ParsedImportNote
import com.example.domain.aiimport.ParsedImportReminder
import com.example.domain.aiimport.ParsedImportTransaction
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

internal val AiHubBg = Color(0xFF071713)
internal val AiHubCard = Color(0xFF0E241E)
internal val AiHubCardElevated = Color(0xFF132F27)
internal val AiHubBorder = Color(0xFF1F4439)
internal val AiHubMint = Color(0xFF52E0A1)
internal val AiHubMintDark = Color(0xFF062118)
internal val AiHubAmber = Color(0xFFF6C25A)
internal val AiHubCoral = Color(0xFFFF7B6E)
internal val AiHubCyan = Color(0xFF4CC9F0)
internal val AiHubText = Color(0xFFE9F7F1)
internal val AiHubMuted = Color(0xFF88B5A3)

@Composable
internal fun AiImportSectionHeader(
    title: String,
    expanded: Boolean,
    allSelected: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggleExpand)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = AiHubMint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = AiHubText
            )
        }
        TextButton(
            onClick = onToggleSelectAll,
            modifier = Modifier.heightIn(min = 40.dp)
        ) {
            Text(
                text = stringResource(
                    if (allSelected) R.string.ai_import_clear_selection
                    else R.string.ai_import_select_all
                ),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = AiHubMint
            )
        }
    }
}

@Composable
internal fun ParsedChecklistPreviewCard(
    checklist: ParsedImportChecklist,
    selected: Boolean,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) AiHubMint.copy(alpha = 0.65f) else AiHubBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
            .testTag("ai_import_card_${checklist.localKey}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = checklist.title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallPill(text = checklist.category, color = AiHubMint)
                    Text(
                        text = if (checklist.items.size == 1) {
                            stringResource(R.string.ai_import_item_count_one, 1)
                        } else {
                            stringResource(R.string.ai_import_item_count_many, checklist.items.size)
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = AiHubMuted
                    )
                }
            }
            if (checklist.trackCost && checklist.estimatedTotalPaise > 0L) {
                Text(
                    text = stringResource(
                        R.string.ai_import_est_prefix,
                        ChecklistPricing.formatMoneyTotal(checklist.estimatedTotalPaise)
                    ),
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = AiHubAmber
                )
            }
        }

        if (checklist.items.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                checklist.items.take(3).forEach { item ->
                    val qtyText = if (item.quantity.isNotBlank()) {
                        " · ${ChecklistPricing.formatDisplayQuantity(item.quantity)}"
                    } else ""
                    Text(
                        text = "• ${item.title}$qtyText",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (checklist.items.size > 3) {
                    Text(
                        text = stringResource(R.string.ai_import_more_items, checklist.items.size - 3),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = AiHubMint.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParsedTransactionPreviewCard(
    tx: ParsedImportTransaction,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    selected: Boolean,
    effectiveAccountId: Int?,
    effectiveToAccountId: Int?,
    effectiveCategoryId: Int?,
    onToggle: () -> Unit,
    onPickAccount: () -> Unit,
    onPickToAccount: () -> Unit,
    onPickCategory: () -> Unit
) {
    val isTransfer = tx.type == "transfer"
    val sameTransferAccounts = isTransfer && effectiveAccountId != null && effectiveAccountId == effectiveToAccountId
    val transferInvalid = isTransfer && (effectiveToAccountId == null || sameTransferAccounts)

    val amountPrefix = when (tx.type) {
        "income" -> "+"
        "transfer" -> "⇄"
        else -> "−"
    }
    val amountColor = when (tx.type) {
        "income" -> AiHubMint
        "transfer" -> AiHubCyan
        else -> AiHubCoral
    }

    val accName = accounts.firstOrNull { it.id == effectiveAccountId }?.name
    val toAccName = accounts.firstOrNull { it.id == effectiveToAccountId }?.name
    val catName = categories.firstOrNull { it.id == effectiveCategoryId }?.name

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = when {
                    selected -> AiHubMint.copy(alpha = 0.6f)
                    tx.isLikelyDuplicate || transferInvalid -> AiHubAmber.copy(alpha = 0.45f)
                    else -> AiHubBorder
                },
                shape = RoundedCornerShape(12.dp)
            )
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("ai_import_tx_${tx.localKey}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                enabled = !transferInvalid,
                onCheckedChange = { if (!transferInvalid) onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark,
                    disabledUncheckedColor = AiHubMuted.copy(alpha = 0.35f)
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                val primaryLabel = when {
                    tx.party.isNotBlank() -> tx.party
                    tx.note.isNotBlank() -> tx.note
                    isTransfer -> stringResource(R.string.ai_import_tx_type_transfer)
                    else -> tx.categoryNameHint.ifBlank { tx.type.replaceFirstChar { it.uppercase() } }
                }
                Text(
                    text = primaryLabel,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(tx.date)
                        if (tx.party.isNotBlank() && tx.note.isNotBlank()) {
                            append(" · ")
                            append(tx.note)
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
                text = "$amountPrefix${ChecklistPricing.formatMoneyTotal(tx.amountPaise)}",
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = amountColor
            )
        }

        // Inline editable pills for Account / To Account / Category + Duplicate warning
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmallPill(
                text = accName ?: stringResource(R.string.ai_import_select_account),
                color = if (accName != null) AiHubMint else AiHubAmber,
                onClick = onPickAccount
            )
            if (isTransfer) {
                Text(text = "→", color = AiHubMuted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
                SmallPill(
                    text = toAccName ?: stringResource(R.string.ai_import_select_dest_account),
                    color = if (!transferInvalid && toAccName != null) AiHubCyan else AiHubAmber,
                    onClick = onPickToAccount
                )
            } else {
                SmallPill(
                    text = catName ?: stringResource(R.string.ai_import_uncategorized),
                    color = if (catName != null) AiHubText.copy(alpha = 0.85f) else AiHubMuted,
                    onClick = onPickCategory
                )
            }
            if (tx.isLikelyDuplicate) {
                SmallPill(
                    text = stringResource(
                        if (tx.duplicateReasonKey == AiImportReasonKey.DUPLICATE_IN_BATCH) {
                            R.string.ai_import_duplicate_in_batch
                        } else {
                            R.string.ai_import_possible_duplicate
                        }
                    ),
                    color = AiHubAmber,
                    leadingWarning = true
                )
            }
            if (sameTransferAccounts) {
                SmallPill(
                    text = stringResource(R.string.ai_import_same_transfer_err),
                    color = AiHubCoral,
                    leadingWarning = true
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParsedNotePreviewCard(
    note: ParsedImportNote,
    selected: Boolean,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) AiHubMint.copy(alpha = 0.6f) else AiHubBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("ai_import_note_${note.localKey}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = note.title,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = AiHubText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (note.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = stringResource(R.string.ai_import_pinned_badge),
                            tint = AiHubAmber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                if (note.content.isNotBlank()) {
                    Text(
                        text = note.content,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = AiHubMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val tags = note.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(start = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tags.take(4).forEach { tag ->
                    SmallPill(text = "#$tag", color = AiHubMint)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParsedReminderPreviewCard(
    reminder: ParsedImportReminder,
    selected: Boolean,
    onToggle: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = when {
                    selected -> AiHubMint.copy(alpha = 0.6f)
                    reminder.isLikelyDuplicate -> AiHubAmber.copy(alpha = 0.45f)
                    else -> AiHubBorder
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("ai_import_rem_${reminder.localKey}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reminder.title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = AiHubMint,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = reminder.remindAt.replace('T', ' '),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 11.sp,
                        color = AiHubMuted
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.padding(start = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            when (reminder.recurrence) {
                "daily" -> SmallPill(stringResource(R.string.ai_import_rec_daily), AiHubMint)
                "weekly" -> SmallPill(stringResource(R.string.ai_import_rec_weekly), AiHubMint)
                "monthly" -> SmallPill(stringResource(R.string.ai_import_rec_monthly), AiHubMint)
                "yearly" -> SmallPill(stringResource(R.string.ai_import_rec_yearly), AiHubMint)
            }
            if (reminder.advanceMinutes > 0) {
                SmallPill(stringResource(R.string.ai_import_advance_min_fmt, reminder.advanceMinutes), AiHubMuted)
            }
            if (reminder.isLikelyDuplicate) {
                SmallPill(
                    text = stringResource(R.string.ai_import_possible_duplicate),
                    color = AiHubAmber,
                    leadingWarning = true
                )
            }
        }
    }
}

@Composable
internal fun SmallPill(
    text: String,
    color: Color,
    leadingWarning: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .then(
                if (onClick != null) {
                    Modifier
                        .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (leadingWarning) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(11.dp)
            )
        }
        Text(
            text = text,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParsedBudgetPlanPreviewCard(
    plan: ParsedImportBudgetPlan,
    categories: List<CategoryEntity>,
    categoryOverrides: Map<String, Int?>,
    selected: Boolean,
    onToggle: () -> Unit,
    onPickCategory: (catLocalKey: String) -> Unit
) {
    val resolvedCats = plan.categories.map { cat ->
        val effId = if (cat.localKey in categoryOverrides) categoryOverrides[cat.localKey] else cat.resolvedCategoryId
        cat to effId
    }
    val hasDuplicateCat = resolvedCats
        .mapNotNull { (_, id) -> id }
        .let { ids -> ids.size != ids.toSet().size }
    val subItemCount = plan.categories.sumOf { it.items.size }
    val periodLabel = when (plan.period) {
        "event" -> stringResource(R.string.ai_import_period_event)
        "weekly" -> stringResource(R.string.ai_import_period_weekly)
        "yearly" -> stringResource(R.string.ai_import_period_yearly)
        else -> stringResource(R.string.ai_import_period_monthly)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = when {
                    selected -> AiHubMint.copy(alpha = 0.6f)
                    plan.isLikelyDuplicate -> AiHubAmber.copy(alpha = 0.45f)
                    else -> AiHubBorder
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 10.dp)
            .testTag("ai_import_budget_${plan.localKey}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plan.name,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${plan.startDate} → ${plan.endDate}",
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.sp,
                    color = AiHubMuted
                )
            }
            Text(
                text = FormatUtils.money(FinanceEngine.fromPaise(plan.totalPlannedPaise)),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = AiHubMint
            )
        }

        FlowRow(
            modifier = Modifier.padding(start = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SmallPill(
                text = periodLabel,
                color = if (plan.period == "event") AiHubCyan else AiHubMint
            )
            SmallPill(
                text = stringResource(
                    if (plan.shouldGroupWithTemplate) R.string.ai_import_grouped_plan_badge
                    else R.string.ai_import_standalone_badge
                ),
                color = if (plan.shouldGroupWithTemplate) AiHubMint else AiHubMuted
            )
            SmallPill(
                text = stringResource(R.string.ai_import_budget_cat_count, plan.categories.size),
                color = AiHubText.copy(alpha = 0.85f)
            )
            if (subItemCount > 0) {
                SmallPill(
                    text = stringResource(R.string.ai_import_budget_item_count, subItemCount),
                    color = AiHubMuted
                )
            }
            if (hasDuplicateCat) {
                SmallPill(
                    text = stringResource(R.string.ai_import_budget_dup_cat_warn),
                    color = AiHubAmber,
                    leadingWarning = true
                )
            }
            if (plan.isLikelyDuplicate) {
                SmallPill(
                    text = stringResource(R.string.ai_import_possible_duplicate),
                    color = AiHubAmber,
                    leadingWarning = true
                )
            }
        }

        Column(
            modifier = Modifier.padding(start = 48.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            resolvedCats.forEach { (cat, effId) ->
                val matchedName = effId?.let { id -> categories.firstOrNull { it.id == id }?.name }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SmallPill(
                        text = matchedName ?: stringResource(R.string.ai_import_budget_unmatched_cat, cat.categoryNameHint),
                        color = if (matchedName != null) AiHubText.copy(alpha = 0.9f) else AiHubAmber,
                        leadingWarning = matchedName == null,
                        onClick = { onPickCategory(cat.localKey) }
                    )
                    Text(
                        text = FormatUtils.money(FinanceEngine.fromPaise(cat.amountPaise)),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 11.sp,
                        color = AiHubMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParsedDebtPreviewCard(
    debt: ParsedImportDebt,
    accounts: List<AccountEntity>,
    selected: Boolean,
    affectBalance: Boolean,
    effectiveAccountId: Int?,
    onToggle: () -> Unit,
    onToggleLedgerOnly: (ledgerOnly: Boolean) -> Unit,
    onPickAccount: () -> Unit
) {
    val isLent = debt.kind == "receivable"
    val kindColor = if (isLent) AiHubMint else AiHubCoral
    val accName = effectiveAccountId?.let { id -> accounts.firstOrNull { it.id == id }?.name }
    val missingAcc = affectBalance && effectiveAccountId == null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AiHubCardElevated else AiHubCard)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = when {
                    missingAcc && selected -> AiHubCoral
                    selected -> kindColor.copy(alpha = 0.6f)
                    debt.isLikelyDuplicate -> AiHubAmber.copy(alpha = 0.45f)
                    else -> AiHubBorder
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("ai_import_debt_${debt.localKey}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = AiHubMint,
                    uncheckedColor = AiHubMuted,
                    checkmarkColor = AiHubMintDark
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = debt.partyName,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = AiHubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subParts = buildList {
                    debt.dueDate?.let { add(stringResource(R.string.ai_import_debt_due_fmt, it)) }
                    debt.reason?.let { add(it) }
                }
                if (subParts.isNotEmpty()) {
                    Text(
                        text = subParts.joinToString(" · "),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = AiHubMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = FormatUtils.money(FinanceEngine.fromPaise(debt.amountPaise)),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = kindColor
            )
        }

        FlowRow(
            modifier = Modifier.padding(start = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SmallPill(
                text = stringResource(
                    if (isLent) R.string.ai_import_debt_lent else R.string.ai_import_debt_borrowed
                ),
                color = kindColor
            )
            if (debt.matchedPersonId == null) {
                SmallPill(
                    text = stringResource(R.string.ai_import_debt_new_contact),
                    color = AiHubCyan
                )
            }
            if (debt.hasInterest && debt.interestRate > 0.0) {
                val rateText = if (debt.interestRate % 1.0 == 0.0) {
                    debt.interestRate.toLong().toString()
                } else {
                    debt.interestRate.toString()
                }
                val periodText = stringResource(
                    if (debt.ratePeriod == "monthly") R.string.ai_import_debt_interest_monthly
                    else R.string.ai_import_debt_interest_yearly
                )
                SmallPill(
                    text = stringResource(R.string.ai_import_debt_interest_fmt, rateText, periodText),
                    color = AiHubAmber
                )
            }
            if (debt.isLikelyDuplicate) {
                SmallPill(
                    text = stringResource(R.string.ai_import_possible_duplicate),
                    color = AiHubAmber,
                    leadingWarning = true
                )
            }
        }

        if (debt.statusAdjustedNote) {
            Text(
                text = stringResource(R.string.ai_import_debt_status_adjusted),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 10.5.sp,
                color = AiHubAmber,
                modifier = Modifier.padding(start = 48.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.ai_import_debt_ledger_only_label),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = AiHubMuted,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = !affectBalance,
                onCheckedChange = { ledgerOnly -> onToggleLedgerOnly(ledgerOnly) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AiHubMintDark,
                    checkedTrackColor = AiHubMint,
                    uncheckedThumbColor = AiHubText,
                    uncheckedTrackColor = AiHubBorder
                ),
                modifier = Modifier.testTag("ai_import_debt_ledger_switch_${debt.localKey}")
            )
        }

        if (affectBalance) {
            Box(modifier = Modifier.padding(start = 48.dp)) {
                SmallPill(
                    text = accName ?: stringResource(R.string.ai_import_select_account),
                    color = if (accName != null) AiHubMint else AiHubCoral,
                    leadingWarning = accName == null,
                    onClick = onPickAccount
                )
            }
        }
    }
}
