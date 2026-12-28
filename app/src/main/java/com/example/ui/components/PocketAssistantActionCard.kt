package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.FormatUtils
import com.example.domain.aiimport.AiImportBatch
import com.example.domain.aiimport.AssistantChatMessage
import com.example.domain.aiimport.ParsedImportTransaction
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * Resolves a safe [SelectedAiImportPayload] from an [AiImportBatch] for 1-tap Save All.
 * Transactions lacking a valid source account or transfers with missing/identical destination
 * are excluded so Room never receives invalid records (users can remap them in Import Hub).
 */
internal fun buildAssistantSavePayload(
    batch: AiImportBatch,
    fallbackAccountId: Int?
): SelectedAiImportPayload {
    val validTxs = batch.transactions.mapNotNull { tx ->
        val effAcc = tx.resolvedAccountId ?: fallbackAccountId ?: return@mapNotNull null
        if (tx.type == "transfer") {
            val dest = tx.resolvedToAccountId ?: return@mapNotNull null
            if (dest == effAcc) return@mapNotNull null
        }
        tx.copy(resolvedAccountId = effAcc)
    }
    return SelectedAiImportPayload(
        checklists = batch.checklists,
        transactions = validTxs,
        notes = batch.notes,
        reminders = batch.reminders,
        budgetPlans = batch.budgetPlans,
        debts = batch.debts
    )
}

internal fun SelectedAiImportPayload.totalItems(): Int =
    checklists.size + transactions.size + notes.size + reminders.size + budgetPlans.size + debts.size

@Composable
internal fun PocketAssistantActionCard(
    message: AssistantChatMessage,
    currencySymbol: String,
    fallbackAccountId: Int?,
    onSaveAll: (SelectedAiImportPayload) -> Unit,
    onUndo: () -> Unit,
    onReviewInImportHub: (String) -> Unit
) {
    val batch = message.actionBatch
    val rawJson = message.rawImportJson

    // Fallback error card when JSON was returned but failed AiImportParser validation
    if (batch == null && !rawJson.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AiHubCardElevated)
                .border(1.dp, AiHubCoral.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(12.dp)
                .testTag("assistant_action_parse_error_card"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = AiHubCoral,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.assistant_action_parse_err),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    color = AiHubText
                )
            }
            OutlinedButton(
                onClick = { onReviewInImportHub(rawJson) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AiHubMint),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("assistant_error_review_import_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.assistant_review_import_btn),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
        return
    }

    if (batch == null) return

    val savePayload = buildAssistantSavePayload(batch, fallbackAccountId)
    val saveableCount = savePayload.totalItems()
    val isSavedActive = message.savedBatchIds != null && !message.savedBatchIds.isEmpty && !message.isUndone

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AiHubCardElevated)
            .border(
                width = 1.dp,
                color = when {
                    isSavedActive -> AiHubMint.copy(alpha = 0.5f)
                    message.isUndone -> AiHubBorder
                    else -> AiHubMint.copy(alpha = 0.28f)
                },
                shape = RoundedCornerShape(14.dp)
            )
            .padding(12.dp)
            .testTag("assistant_action_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Module count pills row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (batch.checklists.isNotEmpty()) {
                ActionModulePill(
                    count = batch.checklists.size,
                    singularRes = R.string.assistant_pill_checklists,
                    pluralRes = R.string.assistant_pill_checklists_pl
                )
            }
            if (batch.transactions.isNotEmpty()) {
                ActionModulePill(
                    count = batch.transactions.size,
                    singularRes = R.string.assistant_pill_txs,
                    pluralRes = R.string.assistant_pill_txs_pl
                )
            }
            if (batch.notes.isNotEmpty()) {
                ActionModulePill(
                    count = batch.notes.size,
                    singularRes = R.string.assistant_pill_notes,
                    pluralRes = R.string.assistant_pill_notes_pl
                )
            }
            if (batch.reminders.isNotEmpty()) {
                ActionModulePill(
                    count = batch.reminders.size,
                    singularRes = R.string.assistant_pill_reminders,
                    pluralRes = R.string.assistant_pill_reminders_pl
                )
            }
            if (batch.budgetPlans.isNotEmpty()) {
                ActionModulePill(
                    count = batch.budgetPlans.size,
                    singularRes = R.string.assistant_pill_budgets,
                    pluralRes = R.string.assistant_pill_budgets_pl
                )
            }
            if (batch.debts.isNotEmpty()) {
                ActionModulePill(
                    count = batch.debts.size,
                    singularRes = R.string.assistant_pill_debts,
                    pluralRes = R.string.assistant_pill_debts_pl
                )
            }
        }

        // Compact per-item preview lines
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            batch.checklists.forEach { cl ->
                val totalLine = if (cl.trackCost && cl.estimatedTotalPaise > 0L) {
                    val amt = cl.estimatedTotalPaise / 100.0
                    " • ${FormatUtils.money(amt)}"
                } else ""
                val sampleItem = cl.items.firstOrNull()?.let { item ->
                    val qtyPrefix = if (item.quantity.isNotBlank()) "${item.quantity} × " else ""
                    val pricePart = if (cl.trackCost && item.estimatedCost > 0.0) {
                        " ${FormatUtils.money(item.estimatedCost)}"
                    } else ""
                    "$qtyPrefix${item.title}$pricePart"
                }.orEmpty()
                ActionPreviewRow(
                    title = "${cl.title}$totalLine",
                    subtitle = buildString {
                        append("${cl.items.size} items")
                        if (sampleItem.isNotBlank()) append(" • $sampleItem")
                    },
                    accentDot = AiHubMint
                )
            }

            batch.transactions.forEach { tx ->
                ActionPreviewRow(
                    title = formatTxPreviewTitle(tx, currencySymbol),
                    subtitle = listOfNotNull(
                        tx.categoryNameHint.takeIf { it.isNotBlank() },
                        tx.party.takeIf { it.isNotBlank() },
                        tx.date
                    ).joinToString(" • "),
                    accentDot = when (tx.type) {
                        "income" -> AiHubMint
                        "transfer" -> AiHubCyan
                        else -> AiHubCoral
                    },
                    isDuplicate = tx.isLikelyDuplicate
                )
            }

            batch.notes.forEach { note ->
                ActionPreviewRow(
                    title = note.title,
                    subtitle = note.content.replace('\n', ' ').take(72),
                    accentDot = AiHubCyan
                )
            }

            batch.reminders.forEach { rem ->
                ActionPreviewRow(
                    title = rem.title,
                    subtitle = rem.remindAt.replace('T', ' '),
                    accentDot = AiHubAmber,
                    isDuplicate = rem.isLikelyDuplicate
                )
            }

            batch.budgetPlans.forEach { bp ->
                val planned = bp.totalPlannedPaise / 100.0
                ActionPreviewRow(
                    title = "${bp.name} • ${FormatUtils.money(planned)}",
                    subtitle = "${bp.period} • ${bp.startDate}",
                    accentDot = AiHubMint,
                    isDuplicate = bp.isLikelyDuplicate
                )
            }

            batch.debts.forEach { debt ->
                val dirLabel = if (debt.kind == "receivable") "+" else "−"
                ActionPreviewRow(
                    title = "${debt.partyName} • $dirLabel${FormatUtils.money(debt.amount)}",
                    subtitle = listOfNotNull(
                        debt.kind,
                        debt.reason?.takeIf { it.isNotBlank() }?.take(42)
                    ).joinToString(" • "),
                    accentDot = if (debt.kind == "receivable") AiHubMint else AiHubAmber,
                    isDuplicate = debt.isLikelyDuplicate,
                    tagText = if (!debt.affectAccountBalance) stringResource(R.string.assistant_ledger_only_tag) else null
                )
            }
        }

        // Action footer: Saved / Auto-saved + Undo OR Save All + Review
        when {
            isSavedActive -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AiHubMint.copy(alpha = 0.14f))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = AiHubMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(
                                if (message.isAutoSaved) R.string.assistant_autosaved_badge
                                else R.string.assistant_saved_badge
                            ),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = AiHubMint
                        )
                    }

                    TextButton(
                        onClick = onUndo,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("assistant_action_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Undo,
                            contentDescription = null,
                            tint = AiHubAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.assistant_undo_btn),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = AiHubAmber
                        )
                    }
                }
            }

            message.isUndone -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AiHubBorder.copy(alpha = 0.5f))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_undone_badge),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp,
                            color = AiHubMuted
                        )
                    }
                    if (!rawJson.isNullOrBlank()) {
                        TextButton(
                            onClick = { onReviewInImportHub(rawJson) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("assistant_undone_review_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.assistant_review_import_btn),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = AiHubMint
                            )
                        }
                    }
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { if (saveableCount > 0) onSaveAll(savePayload) },
                        enabled = saveableCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        color = if (saveableCount > 0) AiHubMint else AiHubBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("assistant_save_all_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                tint = if (saveableCount > 0) AiHubMintDark else AiHubMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.assistant_save_all_cta, saveableCount),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (saveableCount > 0) AiHubMintDark else AiHubMuted
                            )
                        }
                    }

                    if (!rawJson.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onReviewInImportHub(rawJson) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AiHubText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("assistant_review_import_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = AiHubMint,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.assistant_review_import_btn),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = AiHubText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionModulePill(
    count: Int,
    singularRes: Int,
    pluralRes: Int
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(AiHubMint.copy(alpha = 0.14f))
            .border(1.dp, AiHubMint.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = stringResource(if (count == 1) singularRes else pluralRes, count),
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            color = AiHubMint
        )
    }
}

@Composable
private fun ActionPreviewRow(
    title: String,
    subtitle: String,
    accentDot: androidx.compose.ui.graphics.Color,
    isDuplicate: Boolean = false,
    tagText: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(AiHubCard)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accentDot)
            )
            Text(
                text = title,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = AiHubText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (tagText != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AiHubBorder.copy(alpha = 0.6f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = tagText,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AiHubMuted
                    )
                }
            }
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = AiHubMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 13.dp)
            )
        }
        if (isDuplicate) {
            Row(
                modifier = Modifier.padding(start = 13.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = AiHubAmber,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = stringResource(R.string.assistant_possible_dup),
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = AiHubAmber
                )
            }
        }
    }
}

private fun formatTxPreviewTitle(
    tx: ParsedImportTransaction,
    currencySymbol: String
): String {
    val amt = FormatUtils.money(tx.amount)
    return when (tx.type) {
        "income" -> "+$amt${if (tx.note.isNotBlank()) " • ${tx.note}" else ""}"
        "transfer" -> "⇄ $amt (${tx.accountNameHint.ifBlank { "?" }} → ${tx.toAccountNameHint.ifBlank { "?" }})"
        else -> "−$amt${if (tx.note.isNotBlank()) " • ${tx.note}" else ""}"
    }
}
