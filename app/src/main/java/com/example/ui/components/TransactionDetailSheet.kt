package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.TxRow
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.createAndLinkNoteToTransaction
import com.example.viewmodel.linkNoteToTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SheetEmeraldBg = Color(0xFF0B1A16)
private val SheetEmeraldCard = Color(0xFF102620)
private val SheetMintAccent = Color(0xFF52E0A1)
private val SheetMintSoft = Color(0xFFA7EED0)
private val SheetCoral = Color(0xFFFF7A6E)
private val SheetAmber = Color(0xFFF3B755)
private val SheetBorder = Color(0xFF21463B)

private fun formatCreatedTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return try {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(epochMs))
    } catch (_: Exception) {
        ""
    }
}

private fun feeKindReadable(feeKind: String?): String? = when (feeKind) {
    "card_fee", "processing_fee" -> "Processing / Convenience Fee"
    "loan_interest" -> "Loan Interest"
    "late_fee" -> "Late Fee"
    "card_bill_payment" -> "Credit Card Bill Payment (Transfer)"
    null, "" -> null
    else -> feeKind.replace("_", " ").replaceFirstChar { it.titlecase() }
}

/**
 * Reusable dark-emerald & mint ModalBottomSheet for inspecting, modifying,
 * converting to split expense, or deleting any real transaction row.
 * Shared across Home Dashboard, Transactions Screen, and Account Detail History.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    tx: TxRow?,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onDismiss: () -> Unit,
    onBeforeModify: () -> Unit = {},
    onAfterAction: () -> Unit = {}
) {
    if (tx == null) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showDetails by remember(tx.id) { mutableStateOf(false) }
    var showConvertDialog by remember(tx.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(tx.id) { mutableStateOf(false) }
    var showLinkNotePicker by remember(tx.id) { mutableStateOf(false) }
    var showNoteEditor by remember(tx.id) { mutableStateOf(false) }
    var editingExistingNote by remember(tx.id) { mutableStateOf(false) }
    val linkedNote = remember(tx.linkedNoteId, state.notes) {
        tx.linkedNoteId?.let { id -> state.notes.find { it.id == id } }
    }

    // Convert to Split Expense state
    var selectedGroupId by remember(tx.id, state.groups) {
        mutableStateOf(state.groups.firstOrNull()?.id)
    }
    val activeGroup = state.groups.find { it.id == selectedGroupId }
    var paidByParticipantId by remember(tx.id, activeGroup?.id) {
        mutableStateOf(
            activeGroup?.participants?.find { it.isSelf }?.id
                ?: activeGroup?.participants?.firstOrNull()?.id
        )
    }
    var splitAffectBalance by remember(tx.id) { mutableStateOf(true) }

    val amountPaise = remember(tx.amount) { MemberExpenseReportEngine.toMinorUnits(tx.amount) }
    val amountFormatted = remember(amountPaise) { MemberExpenseReportEngine.formatMinorUnits(amountPaise) }
    val feePaise = remember(tx.entity.feeAmount) { MemberExpenseReportEngine.toMinorUnits(tx.entity.feeAmount) }

    val isIncome = tx.type == "income"
    val isExpense = tx.type == "expense"
    val isTransfer = tx.type == "transfer"
    val isLinkedDebt = tx.entity.linkedDebtId != null
    val hasFeeKind = !tx.entity.feeKind.isNullOrBlank()
    val canConvertToSplit = isExpense && !isLinkedDebt && tx.entity.recurringPaymentId == null

    val accentColor = when {
        isIncome -> SheetMintAccent
        isExpense -> SheetCoral
        else -> Color(0xFF6DD3C9)
    }
    val amountPrefix = when {
        isIncome -> "+"
        isExpense -> "−"
        else -> ""
    }
    val headerTitle = when {
        !tx.categoryName.isNullOrBlank() -> tx.categoryName
        isTransfer -> "Account Transfer"
        !tx.party.isNullOrBlank() -> tx.party!!
        else -> tx.type.replaceFirstChar { it.titlecase() }
    }
    val accountSummary = if (isTransfer && !tx.toAccountName.isNullOrBlank()) {
        "${tx.accountName ?: "Account"} → ${tx.toAccountName}"
    } else {
        tx.accountName ?: "Account"
    }
    val createdTime = remember(tx.entity.createdAt) { formatCreatedTimestamp(tx.entity.createdAt) }
    val dateWithTime = remember(tx.date, createdTime) {
        val d = FormatUtils.formatDate(tx.date, withDay = true)
        if (createdTime.isNotBlank()) "$d · $createdTime" else d
    }
    val linkedDebtLabel = remember(tx.entity.linkedDebtId, state.debts) {
        tx.entity.linkedDebtId?.let { id ->
            state.debts.find { it.id == id }?.let { "${it.partyName} (${if (it.kind == "receivable") "Receivable" else "Payable"})" }
                ?: "Debt #$id"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetEmeraldBg,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SheetMintAccent.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Summary Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SheetEmeraldCard)
                    .border(1.dp, SheetBorder, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isIncome -> Icons.AutoMirrored.Filled.TrendingDown
                            isExpense -> Icons.AutoMirrored.Filled.TrendingUp
                            else -> Icons.Default.SwapHoriz
                        },
                        contentDescription = tx.type,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = headerTitle,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$accountSummary · ${FormatUtils.shortDate(tx.date)}",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = SheetMintSoft.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "$amountPrefix$amountFormatted",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = accentColor
                )
            }

            // 2 Clear Primary Buttons: Details & Modify
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showDetails = !showDetails },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showDetails) SheetMintAccent.copy(alpha = 0.22f) else SheetEmeraldCard,
                        contentColor = SheetMintAccent
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SheetMintAccent.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tx_sheet_details_btn")
                ) {
                    Icon(
                        imageVector = if (showDetails) Icons.Default.ExpandLess else Icons.Default.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showDetails) "Hide Details" else "Details",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }

                Button(
                    onClick = {
                        onDismiss()
                        onBeforeModify()
                        viewModel.openEditTransaction(tx)
                        onAfterAction()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SheetMintAccent,
                        contentColor = SheetEmeraldBg
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tx_sheet_modify_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Modify",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }

            // Expandable Full Read-Only Breakdown
            AnimatedVisibility(visible = showDetails) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SheetEmeraldCard)
                        .border(1.dp, SheetBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                        .testTag("tx_sheet_details_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "TRANSACTION BREAKDOWN",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = SheetMintAccent
                    )
                    DetailLine(
                        label = "Type",
                        value = tx.type.replaceFirstChar { it.titlecase() } +
                            (feeKindReadable(tx.entity.feeKind)?.let { " · $it" } ?: "")
                    )
                    val categoryText = when {
                        isTransfer -> "Internal Transfer"
                        !tx.parentName.isNullOrBlank() && !tx.categoryName.isNullOrBlank() && tx.parentName != tx.categoryName ->
                            "${tx.parentName} › ${tx.categoryName}"
                        !tx.categoryName.isNullOrBlank() -> tx.categoryName!!
                        else -> "Uncategorized"
                    }
                    DetailLine(label = "Category", value = categoryText)
                    DetailLine(label = "Account", value = accountSummary)
                    DetailLine(label = "Amount", value = "$amountPrefix$amountFormatted")
                    DetailLine(label = "Date / Time", value = dateWithTime)
                    if (!tx.party.isNullOrBlank() || !tx.personName.isNullOrBlank()) {
                        DetailLine(
                            label = "Party / Merchant",
                            value = listOfNotNull(
                                tx.party?.takeIf { it.isNotBlank() },
                                tx.personName?.takeIf { it.isNotBlank() && !it.equals(tx.party, ignoreCase = true) }
                            ).joinToString(" · ")
                        )
                    }
                    if (!tx.beneficiaryMemberName.isNullOrBlank()) {
                        DetailLine(
                            label = "Beneficiary",
                            value = buildString {
                                append(tx.beneficiaryMemberName)
                                if (!tx.beneficiaryMemberRelationship.isNullOrBlank() &&
                                    !tx.beneficiaryMemberRelationship.equals(tx.beneficiaryMemberName, ignoreCase = true)
                                ) {
                                    append(" (${tx.beneficiaryMemberRelationship})")
                                }
                            }
                        )
                    }
                    if (!tx.note.isNullOrBlank()) {
                        DetailLine(label = "Reference / Note", value = tx.note!!)
                    }
                    if (feePaise > 0L) {
                        val bearer = if (tx.entity.feeBearer == "recoverable") "Recoverable" else "My Expense"
                        DetailLine(
                            label = "Processing Fee",
                            value = "${MemberExpenseReportEngine.formatMinorUnits(feePaise)} ($bearer)"
                        )
                    }
                    val linkStatus = buildString {
                        if (linkedDebtLabel != null) append("Linked Debt: $linkedDebtLabel")
                        if (tx.entity.recurringPaymentId != null) {
                            if (isNotEmpty()) append(" · ")
                            append("Recurring Schedule #${tx.entity.recurringPaymentId}")
                        }
                        if (isEmpty()) append("Standalone entry")
                    }
                    DetailLine(label = "Link / Split Status", value = linkStatus)
                    if (state.featureFlags.notesAndChecklists && linkedNote != null) {
                        val wc = noteWordCount(linkedNote.content)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Linked Note",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = SheetMintSoft.copy(alpha = 0.72f),
                                modifier = Modifier.weight(0.42f)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .clickable {
                                        editingExistingNote = true
                                        showNoteEditor = true
                                    }
                                    .testTag("tx_sheet_open_linked_note_chip")
                            ) {
                                LinkedNoteCardChip(
                                    label = "${linkedNote.title} ($wc w)"
                                )
                            }
                        }
                    }
                }
            }

            // Link / View Long Note Action Row
            if (state.featureFlags.notesAndChecklists) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SheetEmeraldCard)
                    .border(
                        1.dp,
                        if (linkedNote != null) SheetMintAccent.copy(alpha = 0.5f) else SheetBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        if (linkedNote != null) {
                            editingExistingNote = true
                            showNoteEditor = true
                        } else {
                            showLinkNotePicker = true
                        }
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("tx_sheet_link_note_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = "Link note",
                    tint = SheetMintAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (linkedNote != null) linkedNote.title else "Link Note",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (linkedNote != null) {
                            "${noteWordCount(linkedNote.content)} words · Tap to read or edit"
                        } else {
                            "Attach an existing Note or create a new long note"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = SheetMintSoft.copy(alpha = 0.78f)
                    )
                }
                if (linkedNote != null) {
                    TextButton(
                        onClick = { showLinkNotePicker = true },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Change", color = SheetMintAccent, fontSize = 11.5.sp)
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = SheetMintAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            } // end notesAndChecklists guard

            // Secondary Actions: Convert to Split Expense + Delete
            HorizontalDivider(color = SheetBorder)

            if (state.featureFlags.splitAndShare) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canConvertToSplit) SheetEmeraldCard else SheetEmeraldCard.copy(alpha = 0.45f))
                    .border(
                        1.dp,
                        if (canConvertToSplit) SheetMintAccent.copy(alpha = 0.35f) else SheetBorder,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable(enabled = canConvertToSplit) {
                        showConvertDialog = true
                    }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("tx_sheet_convert_split_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = "Convert to split expense",
                    tint = if (canConvertToSplit) SheetMintAccent else Color.White.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Convert to Split Expense",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = if (canConvertToSplit) Color.White else Color.White.copy(alpha = 0.45f)
                    )
                    Text(
                        text = when {
                            canConvertToSplit -> "Move into a Split & Share group without double-counting"
                            isTransfer -> "Disabled for transfers"
                            isIncome -> "Only standalone expenses can be split"
                            isLinkedDebt -> "Disabled for loan / debt-linked transactions"
                            else -> "Disabled for recurring schedule entries"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = SheetMintSoft.copy(alpha = if (canConvertToSplit) 0.72f else 0.4f)
                    )
                }
                if (canConvertToSplit) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = SheetMintAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            } // end splitAndShare guard

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SheetCoral.copy(alpha = 0.12f))
                    .border(1.dp, SheetCoral.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                    .clickable { showDeleteConfirm = true }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("tx_sheet_delete_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete transaction",
                    tint = SheetCoral,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Delete Transaction",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = SheetCoral
                    )
                    Text(
                        text = if (isLinkedDebt || hasFeeKind || isTransfer) {
                            "Linked / transfer entry — confirmation warning will be shown"
                        } else {
                            "Removes entry and updates account balance immediately"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }

    // Inline Convert to Split Expense Dialog
    if (showConvertDialog) {
        val selectedPayer = activeGroup?.participants?.find { it.id == paidByParticipantId }
            ?: activeGroup?.participants?.find { it.isSelf }
        val isPayerSelf = selectedPayer?.isSelf ?: true

        AlertDialog(
            onDismissRequest = { showConvertDialog = false },
            containerColor = SheetEmeraldBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = {
                Text(
                    text = "Convert to Split Expense",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Moves $amountFormatted from your standalone ledger into a Split Group atomically inside a single database transaction.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = SheetMintSoft.copy(alpha = 0.85f)
                    )
                    if (state.groups.isEmpty()) {
                        Text(
                            text = "No Split & Share groups exist yet. Create a group in Split & Shares first.",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = SheetAmber
                        )
                    } else {
                        PocketField(label = "Select Split Group") {
                            PocketSelect(
                                value = selectedGroupId,
                                onValueChange = { newId ->
                                    selectedGroupId = newId
                                    val g = state.groups.find { it.id == newId }
                                    paidByParticipantId = g?.participants?.find { it.isSelf }?.id
                                        ?: g?.participants?.firstOrNull()?.id
                                },
                                options = state.groups.map {
                                    SelectOption(it.id, "${it.name} (${it.participants.size} members)")
                                }
                            )
                        }
                        if (activeGroup != null && activeGroup.participants.isNotEmpty()) {
                            PocketField(label = "Paid By") {
                                PocketSelect(
                                    value = paidByParticipantId,
                                    onValueChange = { paidByParticipantId = it },
                                    options = activeGroup.participants.map { p ->
                                        SelectOption(p.id, if (p.isSelf) "${p.name} (Me)" else p.name)
                                    }
                                )
                            }
                            if (isPayerSelf) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Affect Account Balance",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Keeps ${tx.accountName ?: "account"} balance exact",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.5.sp,
                                            color = SheetMintSoft.copy(alpha = 0.72f)
                                        )
                                    }
                                    Switch(
                                        checked = splitAffectBalance,
                                        onCheckedChange = { splitAffectBalance = it }
                                    )
                                }
                            } else {
                                Text(
                                    text = "Paid externally by ${selectedPayer?.name ?: "member"} — your account balance will not be deducted.",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = SheetAmber
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = activeGroup != null && activeGroup.participants.isNotEmpty(),
                    onClick = {
                        val grpId = selectedGroupId ?: return@TextButton
                        showConvertDialog = false
                        viewModel.convertTransactionToSplitExpense(
                            txId = tx.id,
                            groupId = grpId,
                            paidByParticipantId = paidByParticipantId,
                            affectAccountBalance = splitAffectBalance,
                            onSuccess = {
                                onDismiss()
                                onAfterAction()
                            }
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tx_sheet_convert_confirm_btn")
                ) {
                    Text(
                        text = "Convert",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (activeGroup != null) SheetMintAccent else Color.White.copy(alpha = 0.35f)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConvertDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaFontFamily,
                        color = SheetMintSoft
                    )
                }
            }
        )
    }

    // Delete Confirmation Dialog (with explicit warning for linked / transfer / fee rows)
    if (showDeleteConfirm) {
        val warningText = when {
            isLinkedDebt -> "Warning: This entry is linked to a Debt / Loan record (${linkedDebtLabel ?: "loan"}). Deleting it changes your bank balance without deleting the debt payment history record—verify your loan ledger afterward."
            tx.entity.feeKind == "card_bill_payment" -> "Warning: This is a Credit Card Bill Payment transfer. Deleting it will restore the source bank balance and re-increase the card due."
            hasFeeKind -> "Warning: This is a recorded ${feeKindReadable(tx.entity.feeKind) ?: "fee"} entry. Deleting it removes the charge from your expenses and reports."
            isTransfer -> "Warning: This is an internal transfer between two accounts. Deleting it will reverse both account balances."
            tx.entity.recurringPaymentId != null -> "This entry is linked to a recurring schedule. Deleting it will step back the schedule's paid count and due date."
            else -> "Delete this $amountFormatted ${tx.type} entry from ${tx.accountName ?: "your account"}? Your account balance will update immediately."
        }

        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SheetEmeraldBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = if (isLinkedDebt || hasFeeKind || isTransfer) SheetAmber else SheetCoral
                )
            },
            title = {
                Text(
                    text = "Delete Transaction?",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = warningText,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = if (isLinkedDebt || hasFeeKind || isTransfer) SheetAmber else SheetMintSoft.copy(alpha = 0.9f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTransaction(tx.id)
                        onDismiss()
                        onAfterAction()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tx_sheet_delete_confirm_btn")
                ) {
                    Text(
                        text = "Delete",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = SheetCoral
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = PlusJakartaFontFamily,
                        color = SheetMintSoft
                    )
                }
            }
        )
    }

    LinkNotePickerDialog(
        open = showLinkNotePicker,
        notes = state.notes,
        currentLinkedNoteId = tx.linkedNoteId,
        onDismiss = { showLinkNotePicker = false },
        onSelectNote = { noteId ->
            viewModel.linkNoteToTransaction(tx.id, noteId)
        },
        onCreateNew = {
            editingExistingNote = false
            showNoteEditor = true
        }
    )

    NoteReaderEditorDialog(
        open = showNoteEditor,
        existingNote = if (editingExistingNote) linkedNote else null,
        initialTitleSuggestion = "$headerTitle · ${FormatUtils.shortDate(tx.date)}",
        onDismiss = { showNoteEditor = false },
        onSave = { title, content, tagsCsv ->
            val currentExisting = if (editingExistingNote) linkedNote else null
            if (currentExisting != null) {
                viewModel.saveNote(
                    editId = currentExisting.id,
                    title = title,
                    content = content,
                    tagsInput = tagsCsv,
                    color = currentExisting.color,
                    isPinned = currentExisting.isPinned
                )
            } else {
                viewModel.createAndLinkNoteToTransaction(
                    txId = tx.id,
                    title = title,
                    content = content,
                    tagsCsv = tagsCsv
                )
            }
        },
        onUnlink = if (editingExistingNote && linkedNote != null) {
            { viewModel.linkNoteToTransaction(tx.id, null) }
        } else null
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            color = SheetMintSoft.copy(alpha = 0.72f),
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = Color.White,
            modifier = Modifier.weight(0.58f)
        )
    }
}
