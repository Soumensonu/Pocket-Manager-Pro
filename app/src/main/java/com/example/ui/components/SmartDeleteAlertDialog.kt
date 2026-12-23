package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.domain.AccountBalance
import com.example.domain.ClientProjectEngine
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.SmartDeleteTarget
import com.example.viewmodel.UndoRestoreExecutor

private val SdEmeraldBg = Color(0xFF0B1A16)
private val SdEmeraldCard = Color(0xFF102620)
private val SdEmeraldBorder = Color(0xFF21463B)
private val SdMintAccent = Color(0xFF52E0A1)
private val SdMintSoft = Color(0xFFA7EED0)
private val SdAmber = Color(0xFFF3B755)
private val SdCoral = Color(0xFFFF7A6E)

@Composable
fun SmartDeleteAlertDialog(
    target: SmartDeleteTarget?,
    accounts: List<AccountBalance>,
    onDismiss: () -> Unit,
    onConfirmAccountPermanent: (accountId: Int) -> Unit,
    onConfirmAccountTransfer: (accountId: Int, targetAccountId: Int) -> Unit,
    onConfirmGoalReturnToAccount: (goalId: Int, targetAccountId: Int) -> Unit,
    onConfirmGoalDeleteWithoutTransfer: (goalId: Int) -> Unit,
    onConfirmStandardDelete: (SmartDeleteTarget) -> Unit
) {
    if (target == null) return

    // Local selection state for Account Reassign or Goal Return
    val otherAccounts = remember(target, accounts) {
        when (target) {
            is SmartDeleteTarget.Account -> accounts.filter { it.id != target.account.id }
            is SmartDeleteTarget.Goal -> accounts
            else -> emptyList()
        }
    }
    var selectedTargetAccountId by remember(target, otherAccounts) {
        mutableStateOf(
            otherAccounts.firstOrNull { !it.isCreditCard }?.id ?: otherAccounts.firstOrNull()?.id
        )
    }
    var accountPickerExpanded by remember(target) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(SdEmeraldBg, Color(0xFF0E221D))))
                .border(1.2.dp, SdEmeraldBorder, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
                .testTag("smart_delete_alert_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isCritical = target is SmartDeleteTarget.Account ||
                    target is SmartDeleteTarget.Client ||
                    target is SmartDeleteTarget.Project ||
                    target is SmartDeleteTarget.SplitGroup
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background((if (isCritical) SdAmber else SdCoral).copy(alpha = 0.16f))
                        .border(1.dp, (if (isCritical) SdAmber else SdCoral).copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (target is SmartDeleteTarget.Account || target is SmartDeleteTarget.Goal) {
                            Icons.Default.SwapHoriz
                        } else {
                            Icons.Default.WarningAmber
                        },
                        contentDescription = "Impact alert",
                        tint = if (isCritical) SdAmber else SdCoral,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleForTarget(target),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitleForTarget(target),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = SdMintSoft.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Target-specific impact cards & warnings
            when (target) {
                is SmartDeleteTarget.Account -> {
                    val acc = target.account
                    val balFormatted = if (acc.isCreditCard) {
                        "Due ${UndoRestoreExecutor.formatPaise(acc.currentDuePaise)} · Avail ${UndoRestoreExecutor.formatPaise(acc.availableLimitPaise)}"
                    } else {
                        UndoRestoreExecutor.formatPaise(acc.balancePaise)
                    }
                    ImpactSummaryBox(
                        lines = buildList {
                            add((if (acc.isCreditCard) "Card Status" else "Current Balance") to balFormatted)
                            add("Linked Transactions" to "${FormatUtils.bn(target.linkedTransactionCount)} entry(s)")
                            if (target.linkedOtherRefsCount > 0) {
                                add("Debts / Goals / Projects Refs" to "${FormatUtils.bn(target.linkedOtherRefsCount)} record(s)")
                            }
                        }
                    )
                    if (otherAccounts.isNotEmpty()) {
                        ImpactBanner(
                            text = "You can safely transfer the balance and reassign all ${FormatUtils.bn(target.linkedTransactionCount)} transaction(s) to another active account, or delete everything permanently.",
                            isWarning = true
                        )
                        AccountChoiceSelector(
                            label = "Reassign balance & history to:",
                            options = otherAccounts,
                            selectedId = selectedTargetAccountId,
                            expanded = accountPickerExpanded,
                            onExpandedChange = { accountPickerExpanded = it },
                            onSelect = { selectedTargetAccountId = it }
                        )
                    } else {
                        ImpactBanner(
                            text = "Warning: Deleting this account permanently removes all ${FormatUtils.bn(target.linkedTransactionCount)} linked transaction(s) (you can restore with UNDO right after).",
                            isWarning = false
                        )
                    }
                }

                is SmartDeleteTarget.Goal -> {
                    val savedFormatted = UndoRestoreExecutor.formatPaise(target.savedPaise)
                    ImpactSummaryBox(
                        lines = listOf(
                            "Goal Name" to target.goal.name,
                            "Current Saved Balance" to savedFormatted,
                            "Goal History" to "${FormatUtils.bn(target.goal.txns.size)} deposit/withdraw/spend row(s)"
                        )
                    )
                    if (target.savedPaise > 0L && otherAccounts.isNotEmpty()) {
                        ImpactBanner(
                            text = "This goal holds $savedFormatted. Return $savedFormatted cleanly as a Transfer to a Bank/Cash account before closing, or delete without transfer.",
                            isWarning = true
                        )
                        AccountChoiceSelector(
                            label = "Return $savedFormatted to account:",
                            options = otherAccounts,
                            selectedId = selectedTargetAccountId,
                            expanded = accountPickerExpanded,
                            onExpandedChange = { accountPickerExpanded = it },
                            onSelect = { selectedTargetAccountId = it }
                        )
                    } else {
                        ImpactBanner(
                            text = if (target.savedPaise > 0L) {
                                "Warning: Saved balance of $savedFormatted will be removed without creating a transfer back."
                            } else {
                                "No reserved balance left. Closing this goal removes its history safely (recoverable via UNDO)."
                            },
                            isWarning = target.savedPaise > 0L
                        )
                    }
                }

                is SmartDeleteTarget.Transaction -> {
                    val tx = target.tx
                    val amtPaise = MemberExpenseReportEngine.toMinorUnits(tx.amount)
                    val amtFormatted = UndoRestoreExecutor.formatPaise(amtPaise)
                    val accName = tx.accountName ?: "your account"
                    val isCardSource = accounts.find { it.id == tx.accountId }?.isCreditCard == true
                    val impactMessage = when (tx.type) {
                        "expense" -> if (isCardSource) {
                            "Deleting this $amtFormatted card spend will reduce $accName current due by $amtFormatted."
                        } else {
                            "Deleting this $amtFormatted expense will increase $accName balance by $amtFormatted."
                        }
                        "income" -> "Deleting this $amtFormatted income will reduce $accName balance by $amtFormatted."
                        else -> "Deleting this $amtFormatted transfer will add $amtFormatted back to $accName and subtract $amtFormatted from ${tx.toAccountName ?: "destination account"}."
                    }
                    ImpactSummaryBox(
                        lines = listOf(
                            "Amount" to amtFormatted,
                            "Account Impact" to impactMessage
                        )
                    )
                    val linkedWarnings = buildList {
                        if (tx.entity.linkedDebtId != null) {
                            add("Linked to a Debt / Loan record (loan interest or fee ledger will be affected).")
                        }
                        if (!tx.entity.feeKind.isNullOrBlank()) {
                            add("Tagged as ${readableFeeKind(tx.entity.feeKind)} (${tx.entity.feeKind}) — report totals will adjust.")
                        }
                        if (tx.type == "transfer") {
                            add("Internal transfer between two accounts — both account balances will reverse.")
                        }
                        if (tx.entity.recurringPaymentId != null) {
                            add("Linked to a Recurring Schedule — paid installment count and next due date will step back.")
                        }
                        if (tx.linkedNoteId != null) {
                            add("Has a linked Note attached — the note itself remains safe, only this entry is deleted.")
                        }
                    }
                    if (linkedWarnings.isNotEmpty()) {
                        ImpactBanner(
                            text = linkedWarnings.joinToString("\n• ", prefix = "• "),
                            isWarning = true
                        )
                    }
                }

                is SmartDeleteTarget.Note -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Note Title" to target.note.title,
                            "Linked Transactions" to if (target.linkedTransactionCount > 0) {
                                "${FormatUtils.bn(target.linkedTransactionCount)} transaction(s)"
                            } else "None"
                        )
                    )
                    if (target.linkedTransactionCount > 0) {
                        ImpactBanner(
                            text = "This note is linked to ${FormatUtils.bn(target.linkedTransactionCount)} transaction(s). Deleting it will remove the link from those transactions.",
                            isWarning = true
                        )
                    }
                }

                is SmartDeleteTarget.Debt -> {
                    val d = target.debt
                    val remPaise = MemberExpenseReportEngine.toMinorUnits(d.remaining)
                    val paidPaise = MemberExpenseReportEngine.toMinorUnits(d.paid)
                    ImpactSummaryBox(
                        lines = buildList {
                            add("Party" to "${d.partyName} (${if (d.kind == "receivable") "Receivable" else "Payable"})")
                            add("Pending Balance" to UndoRestoreExecutor.formatPaise(remPaise))
                            add("Logged Payments" to "${FormatUtils.bn(d.payments.size)} payment(s) · ${UndoRestoreExecutor.formatPaise(paidPaise)}")
                            if (d.isMediatorLoan && d.linkedDebtId != null) {
                                add("Mediator Link" to "Pass-through linked loan (#${d.linkedDebtId}) will be unlinked")
                            }
                        }
                    )
                    ImpactBanner(
                        text = if (d.affectAccountBalance && d.accountId != null || d.payments.isNotEmpty()) {
                            "Deleting removes ${FormatUtils.bn(d.payments.size)} payment(s) and reverses linked account balance adjustments."
                        } else {
                            "Deleting removes this loan record and all ${FormatUtils.bn(d.payments.size)} payment & ${FormatUtils.bn(d.messages.size)} SMS history row(s)."
                        },
                        isWarning = d.payments.isNotEmpty() || remPaise > 0L
                    )
                }

                is SmartDeleteTarget.DebtPayment -> {
                    val totalPaise = target.payment.totalCashOutPaise
                    ImpactSummaryBox(
                        lines = listOf(
                            "Loan Party" to target.partyName,
                            "Payment Amount" to UndoRestoreExecutor.formatPaise(totalPaise),
                            "Date" to FormatUtils.formatDate(target.payment.date)
                        )
                    )
                    ImpactBanner(
                        text = "Deleting this payment will increase the remaining pending due on ${target.partyName} and update the linked account balance.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.SplitGroup -> {
                    val g = target.group
                    ImpactSummaryBox(
                        lines = listOf(
                            "Group" to g.name,
                            "Group Expenses" to "${FormatUtils.bn(g.expenses.size)} bill(s) · ${FormatUtils.money(g.totalExpense)}",
                            "Settlements" to "${FormatUtils.bn(g.settlements.size)} settlement(s)",
                            "Members" to "${FormatUtils.bn(g.participants.size)} member(s)"
                        )
                    )
                    ImpactBanner(
                        text = "Deleting this group removes ${FormatUtils.bn(g.expenses.size)} split expense(s) and ${FormatUtils.bn(g.settlements.size)} settlement(s), restoring affected account balances.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.SplitExpense -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Group" to target.groupName,
                            "Expense" to target.expense.title,
                            "Amount" to FormatUtils.money(target.expense.amount)
                        )
                    )
                    ImpactBanner(
                        text = "Member split shares will recalculate and any linked account deduction will reverse.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.SplitSettlement -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Group" to target.groupName,
                            "Member" to target.settlement.participantName,
                            "Settlement" to FormatUtils.money(target.settlement.amount)
                        )
                    )
                    ImpactBanner(
                        text = "Group net balances will update and the linked account adjustment will reverse.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.Recurring -> {
                    val p = target.plan
                    ImpactSummaryBox(
                        lines = listOf(
                            "Schedule" to p.name,
                            "Type" to if (p.isIncome) "Recurring Income / Deposit" else "Recurring Bill / EMI",
                            "Posted History" to "${FormatUtils.bn(target.linkedTransactionCount)} linked ledger transaction(s)"
                        )
                    )
                    if (target.linkedTransactionCount > 0) {
                        ImpactBanner(
                            text = "Past posted transactions remain in your account ledger, but their link to this recurring schedule will be cleared.",
                            isWarning = true
                        )
                    }
                }

                is SmartDeleteTarget.Budget -> {
                    val summaryLines = buildList {
                        add("Budget" to target.name)
                        add("Sub-Buckets" to "${FormatUtils.bn(target.bucketCount)} bucket(s)")
                        add("Tracked Spend" to FormatUtils.money(target.spentAmount))
                        if (target.linkedTaggedTxCount > 0) {
                            add(
                                androidx.compose.ui.res.stringResource(com.example.R.string.budget_delete_tagged_row_label) to
                                    FormatUtils.bn(target.linkedTaggedTxCount)
                            )
                        }
                    }
                    ImpactSummaryBox(lines = summaryLines)
                    if (target.linkedTaggedTxCount > 0) {
                        val warningText = if (target.linkedTaggedTxCount == 1) {
                            androidx.compose.ui.res.stringResource(
                                com.example.R.string.budget_delete_tagged_warning_one,
                                target.linkedTaggedTxCount
                            )
                        } else {
                            androidx.compose.ui.res.stringResource(
                                com.example.R.string.budget_delete_tagged_warning_many,
                                target.linkedTaggedTxCount
                            )
                        }
                        ImpactBanner(text = warningText, isWarning = true)
                    }
                }

                is SmartDeleteTarget.BudgetGroup -> {
                    val summaryLines = buildList {
                        add(
                            androidx.compose.ui.res.stringResource(com.example.R.string.budget_group_delete_row_plan) to
                                target.groupName
                        )
                        add(
                            androidx.compose.ui.res.stringResource(com.example.R.string.budget_group_delete_row_categories) to
                                FormatUtils.bn(target.categoryCount)
                        )
                        add("Tracked Spend" to FormatUtils.money(target.totalSpentAmount))
                        if (target.linkedTaggedTxCount > 0) {
                            add(
                                androidx.compose.ui.res.stringResource(com.example.R.string.budget_delete_tagged_row_label) to
                                    FormatUtils.bn(target.linkedTaggedTxCount)
                            )
                        }
                    }
                    ImpactSummaryBox(lines = summaryLines)
                    if (target.linkedTaggedTxCount > 0) {
                        val warningText = if (target.linkedTaggedTxCount == 1) {
                            androidx.compose.ui.res.stringResource(
                                com.example.R.string.budget_delete_tagged_warning_one,
                                target.linkedTaggedTxCount
                            )
                        } else {
                            androidx.compose.ui.res.stringResource(
                                com.example.R.string.budget_delete_tagged_warning_many,
                                target.linkedTaggedTxCount
                            )
                        }
                        ImpactBanner(text = warningText, isWarning = true)
                    }
                }

                is SmartDeleteTarget.GoalTxn -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Goal" to target.goalName,
                            "Entry Type" to target.txn.type.replaceFirstChar { it.uppercase() },
                            "Amount" to FormatUtils.money(target.txn.amount)
                        )
                    )
                    ImpactBanner(
                        text = "Goal progress will recalculate and any linked bank/cash account balance will update.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.Client -> {
                    val r = target.rollup
                    ImpactSummaryBox(
                        lines = listOf(
                            "Client" to r.client.name,
                            "Linked Projects" to "${FormatUtils.bn(r.projectCount)} project(s)",
                            "Remaining Receivable" to ClientProjectEngine.formatPaise(r.totalRemainingPaise)
                        )
                    )
                    if (r.projectCount > 0) {
                        ImpactBanner(
                            text = "Warning: Deleting this client also removes all ${FormatUtils.bn(r.projectCount)} project(s), payments, expenses, and partner settlement records.",
                            isWarning = false
                        )
                    }
                }

                is SmartDeleteTarget.Project -> {
                    val s = target.summary
                    ImpactSummaryBox(
                        lines = listOf(
                            "Project" to s.project.title,
                            "Contract Value" to ClientProjectEngine.formatPaise(s.project.contractValuePaise),
                            "Payments & Expenses" to "${FormatUtils.bn(s.payments.size)} payment(s), ${FormatUtils.bn(s.expenses.size)} expense(s)",
                            "Partner Records" to "${FormatUtils.bn(s.partners.size)} partner share record(s)"
                        )
                    )
                    ImpactBanner(
                        text = "All project payments, expenses, and partner profit-share calculations will be removed.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.ProjectPayment -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Project" to target.projectTitle,
                            "Payment Type" to target.payment.paymentType.replaceFirstChar { it.uppercase() },
                            "Amount" to ClientProjectEngine.formatPaise(target.payment.amountPaise)
                        )
                    )
                }

                is SmartDeleteTarget.ProjectExpense -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Project" to target.projectTitle,
                            "Expense Kind" to target.expense.expenseKind.replaceFirstChar { it.uppercase() },
                            "Amount" to ClientProjectEngine.formatPaise(target.expense.amountPaise)
                        )
                    )
                }

                is SmartDeleteTarget.ProjectPartner -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Project" to target.projectTitle,
                            "Partner" to "${target.partner.name} (${ClientProjectEngine.shareBpsToDisplay(target.partner.shareBps)})"
                        )
                    )
                    ImpactBanner(
                        text = "Remaining partner % shares will need review to total 100%.",
                        isWarning = true
                    )
                }

                is SmartDeleteTarget.Checklist -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Checklist" to target.title,
                            "Checklist Items" to "${FormatUtils.bn(target.itemCount)} item(s)"
                        )
                    )
                }

                is SmartDeleteTarget.ChecklistItem -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Checklist" to target.checklistTitle,
                            "Item" to target.item.title
                        )
                    )
                }

                is SmartDeleteTarget.Reminder -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Reminder" to target.reminder.title,
                            "Scheduled" to target.reminder.remindAt.replace("T", " ")
                        )
                    )
                }

                is SmartDeleteTarget.Todo -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Task" to target.todo.title,
                            "Priority" to target.todo.priority.uppercase()
                        )
                    )
                }

                is SmartDeleteTarget.Person -> {
                    ImpactSummaryBox(
                        lines = listOf(
                            "Contact" to target.name,
                            "Linked Transactions" to "${FormatUtils.bn(target.transactionCount)} entry(s)",
                            "Open Dues" to FormatUtils.money(target.openDues)
                        )
                    )
                }

                is SmartDeleteTarget.Category -> {
                    ImpactSummaryBox(
                        lines = buildList {
                            add("Category" to "${target.name} (${target.kind.uppercase()})")
                            if (target.isMain) {
                                add("Sub-Categories" to "${FormatUtils.bn(target.subCount)} sub-category(ies)")
                            }
                            add("Affected Records" to "${FormatUtils.bn(target.linkedCount)} entry(s) will become Uncategorized")
                        }
                    )
                }
            }

            HorizontalDivider(color = SdEmeraldBorder)

            // Action Buttons
            when {
                target is SmartDeleteTarget.Account && otherAccounts.isNotEmpty() -> {
                    Button(
                        onClick = {
                            val chosen = selectedTargetAccountId ?: otherAccounts.first().id
                            onConfirmAccountTransfer(target.account.id, chosen)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SdMintAccent,
                            contentColor = SdEmeraldBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_transfer_reassign_btn")
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Transfer Balance & Reassign",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { onConfirmAccountPermanent(target.account.id) },
                        border = BorderStroke(1.dp, SdCoral.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SdCoral),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_account_permanent_btn")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Delete Account Permanently",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_cancel_btn")
                    ) {
                        Text("Cancel", fontFamily = PlusJakartaFontFamily, color = SdMintSoft)
                    }
                }

                target is SmartDeleteTarget.Goal && target.savedPaise > 0L && otherAccounts.isNotEmpty() -> {
                    val savedText = UndoRestoreExecutor.formatPaise(target.savedPaise)
                    Button(
                        onClick = {
                            val chosen = selectedTargetAccountId ?: otherAccounts.first().id
                            onConfirmGoalReturnToAccount(target.goal.id, chosen)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SdMintAccent,
                            contentColor = SdEmeraldBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_goal_return_btn")
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Return $savedText to an Account",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { onConfirmGoalDeleteWithoutTransfer(target.goal.id) },
                        border = BorderStroke(1.dp, SdCoral.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SdCoral),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_goal_without_transfer_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Delete Goal Without Transfer",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("smart_delete_cancel_btn")
                    ) {
                        Text("Cancel", fontFamily = PlusJakartaFontFamily, color = SdMintSoft)
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("smart_delete_cancel_btn")
                        ) {
                            Text("Cancel", fontFamily = PlusJakartaFontFamily, color = SdMintSoft)
                        }
                        Button(
                            onClick = { onConfirmStandardDelete(target) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SdCoral,
                                contentColor = Color(0xFF1F0908)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("smart_delete_confirm_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Delete",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImpactSummaryBox(lines: List<Pair<String, String>>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SdEmeraldCard)
            .border(1.dp, SdEmeraldBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        lines.forEach { (k, v) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = k,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = SdMintSoft.copy(alpha = 0.72f),
                    modifier = Modifier.weight(0.42f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = v,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color.White,
                    modifier = Modifier.weight(0.58f)
                )
            }
        }
    }
}

@Composable
private fun ImpactBanner(text: String, isWarning: Boolean) {
    val accent = if (isWarning) SdAmber else SdCoral
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
            .padding(11.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Impact warning",
            tint = accent,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = accent
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountChoiceSelector(
    label: String,
    options: List<AccountBalance>,
    selectedId: Int?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit
) {
    val current = options.find { it.id == selectedId } ?: options.firstOrNull() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            color = SdMintSoft
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SdEmeraldCard)
                    .border(1.dp, SdMintAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("smart_delete_target_account_dropdown"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = current.name,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${current.type.uppercase()} · ${UndoRestoreExecutor.formatPaise(current.balancePaise)}",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = SdMintSoft.copy(alpha = 0.8f)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Select target account",
                    tint = SdMintAccent
                )
            }
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                modifier = Modifier
                    .background(SdEmeraldBg)
                    .border(1.dp, SdEmeraldBorder, RoundedCornerShape(12.dp))
            ) {
                options.forEach { acc ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(acc.name, color = Color.White, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "${acc.type.uppercase()} · ${UndoRestoreExecutor.formatPaise(acc.balancePaise)}",
                                    color = SdMintSoft.copy(alpha = 0.78f),
                                    fontSize = 11.sp
                                )
                            }
                        },
                        onClick = {
                            onSelect(acc.id)
                            onExpandedChange(false)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun titleForTarget(target: SmartDeleteTarget): String = when (target) {
    is SmartDeleteTarget.Account -> "Delete Account \"${target.account.name}\"?"
    is SmartDeleteTarget.Transaction -> "Delete Transaction?"
    is SmartDeleteTarget.Goal -> "Close / Delete Goal?"
    is SmartDeleteTarget.GoalTxn -> "Delete Goal Entry?"
    is SmartDeleteTarget.Debt -> "Delete Debt / Loan Record?"
    is SmartDeleteTarget.DebtPayment -> "Delete Loan Payment?"
    is SmartDeleteTarget.SplitGroup -> "Delete Split Group?"
    is SmartDeleteTarget.SplitExpense -> "Delete Split Expense?"
    is SmartDeleteTarget.SplitSettlement -> "Delete Settlement?"
    is SmartDeleteTarget.Recurring -> "Delete Recurring Schedule?"
    is SmartDeleteTarget.Budget -> "Delete Budget?"
    is SmartDeleteTarget.BudgetGroup -> if (target.categoryCount == 1) {
        androidx.compose.ui.res.stringResource(com.example.R.string.budget_group_delete_title_one, target.groupName)
    } else {
        androidx.compose.ui.res.stringResource(
            com.example.R.string.budget_group_delete_title,
            target.groupName,
            target.categoryCount
        )
    }
    is SmartDeleteTarget.Note -> "Delete Note?"
    is SmartDeleteTarget.Checklist -> "Delete Checklist?"
    is SmartDeleteTarget.ChecklistItem -> "Remove Checklist Item?"
    is SmartDeleteTarget.Reminder -> "Delete Reminder?"
    is SmartDeleteTarget.Todo -> "Delete Task?"
    is SmartDeleteTarget.Person -> "Delete Contact?"
    is SmartDeleteTarget.Category -> "Delete Category?"
    is SmartDeleteTarget.Client -> "Delete Client Profile?"
    is SmartDeleteTarget.Project -> "Delete Project?"
    is SmartDeleteTarget.ProjectPayment -> "Delete Project Payment?"
    is SmartDeleteTarget.ProjectExpense -> "Delete Project Expense?"
    is SmartDeleteTarget.ProjectPartner -> "Remove Project Partner?"
}

@Composable
private fun subtitleForTarget(target: SmartDeleteTarget): String = when (target) {
    is SmartDeleteTarget.Account -> "Review balance & linked entries before action"
    is SmartDeleteTarget.Transaction -> "${FormatUtils.formatDate(target.tx.date)} · ${target.tx.categoryName ?: target.tx.type.replaceFirstChar { it.uppercase() }}"
    is SmartDeleteTarget.Goal -> if (target.savedPaise > 0L) "Handle saved funds cleanly" else "Savings goal impact preview"
    is SmartDeleteTarget.GoalTxn -> FormatUtils.formatDate(target.txn.date)
    is SmartDeleteTarget.Debt -> if (target.debt.isMediatorLoan) "Mediator / Back-to-Back Loan" else "Debts & Dues Ledger"
    is SmartDeleteTarget.DebtPayment -> "${target.partyName} · ${FormatUtils.formatDate(target.payment.date)}"
    is SmartDeleteTarget.SplitGroup -> "${target.group.participants.size} member(s) · ${target.group.expenses.size} bill(s)"
    is SmartDeleteTarget.SplitExpense -> target.groupName
    is SmartDeleteTarget.SplitSettlement -> target.groupName
    is SmartDeleteTarget.Recurring -> "${target.plan.frequency.replaceFirstChar { it.uppercase() }} schedule"
    is SmartDeleteTarget.Budget -> "${target.bucketCount} budget sub-buckets"
    is SmartDeleteTarget.BudgetGroup -> androidx.compose.ui.res.stringResource(
        com.example.R.string.budget_group_delete_subtitle,
        target.categoryCount
    )
    is SmartDeleteTarget.Note -> if (target.linkedTransactionCount > 0) "Linked note warning" else "Personal Notes"
    is SmartDeleteTarget.Checklist -> "${target.itemCount} checklist item(s)"
    is SmartDeleteTarget.ChecklistItem -> target.checklistTitle
    is SmartDeleteTarget.Reminder -> "Scheduled alert"
    is SmartDeleteTarget.Todo -> "To-do task"
    is SmartDeleteTarget.Person -> "Contact profile"
    is SmartDeleteTarget.Category -> "Category management"
    is SmartDeleteTarget.Client -> "Client & project portfolio"
    is SmartDeleteTarget.Project -> target.summary.client?.name ?: "Client project"
    is SmartDeleteTarget.ProjectPayment -> target.projectTitle
    is SmartDeleteTarget.ProjectExpense -> target.projectTitle
    is SmartDeleteTarget.ProjectPartner -> target.projectTitle
}

private fun readableFeeKind(feeKind: String?): String = when (feeKind) {
    "card_fee" -> "Card Processing Fee"
    "loan_interest" -> "Loan Interest"
    "late_fee" -> "Late Fee"
    "card_bill_payment" -> "Credit Card Bill Transfer"
    else -> "Special Tag"
}
