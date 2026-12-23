package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.PocketDatabase
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.PocketNotificationManager
import com.example.widget.PocketWidgetUpdater
import kotlinx.coroutines.launch

/**
 * Modular ViewModel extension functions connecting UI delete triggers ->
 * [SmartDeleteAlertDialog] impact preview -> [SmartDeleteExecutor] ->
 * [PendingUndoEvent] -> [UndoRestoreExecutor].
 */

fun PocketManagerViewModel.requestDeleteTransaction(txId: Int) {
    val tx = uiState.value.txs.find { it.id == txId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Transaction(tx))
}

fun PocketManagerViewModel.requestDeleteAccount(accountId: Int) {
    val account = uiState.value.accounts.find { it.id == accountId } ?: return
    viewModelScope.launch {
        val target = SmartDeleteExecutor.buildAccountTarget(activeDatabaseInternal(), account)
        setPendingDeleteTargetInternal(target)
    }
}

fun PocketManagerViewModel.requestDeleteGoal(goalId: Int) {
    val goal = uiState.value.goals.find { it.id == goalId } ?: return
    val savedPaise = MemberExpenseReportEngine.toMinorUnits(goal.saved)
    setPendingDeleteTargetInternal(SmartDeleteTarget.Goal(goal = goal, savedPaise = savedPaise))
}

fun PocketManagerViewModel.requestDeleteGoalTransaction(txnId: Int, goalId: Int = 0) {
    val goals = uiState.value.goals
    val parent = if (goalId > 0) {
        goals.find { it.id == goalId }
    } else {
        goals.find { g -> g.txns.any { it.id == txnId } }
    } ?: return
    val txn = parent.txns.find { it.id == txnId } ?: return
    setPendingDeleteTargetInternal(
        SmartDeleteTarget.GoalTxn(
            goalId = parent.id,
            goalName = parent.name,
            txn = txn
        )
    )
}

fun PocketManagerViewModel.requestDeleteDebt(debtId: Int) {
    val debt = uiState.value.debts.find { it.id == debtId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Debt(debt))
}

fun PocketManagerViewModel.requestDeleteDebtPayment(paymentId: Int, debtId: Int) {
    val debt = uiState.value.debts.find { it.id == debtId } ?: return
    val payment = debt.payments.find { it.id == paymentId } ?: return
    setPendingDeleteTargetInternal(
        SmartDeleteTarget.DebtPayment(
            debtId = debt.id,
            partyName = debt.partyName,
            debtKind = debt.kind,
            payment = payment
        )
    )
}

fun PocketManagerViewModel.requestDeleteSplitGroup(groupId: Int) {
    val grp = uiState.value.groups.find { it.id == groupId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.SplitGroup(grp))
}

fun PocketManagerViewModel.requestDeleteGroupExpense(expenseId: Int) {
    val groups = uiState.value.groups
    for (grp in groups) {
        val exp = grp.expenses.find { it.id == expenseId }
        if (exp != null) {
            setPendingDeleteTargetInternal(SmartDeleteTarget.SplitExpense(grp.name, exp))
            return
        }
    }
}

fun PocketManagerViewModel.requestDeleteSettlement(settlementId: Int) {
    val groups = uiState.value.groups
    for (grp in groups) {
        val stl = grp.settlements.find { it.id == settlementId }
        if (stl != null) {
            setPendingDeleteTargetInternal(SmartDeleteTarget.SplitSettlement(grp.name, stl))
            return
        }
    }
}

fun PocketManagerViewModel.requestDeleteRecurringPayment(id: Int) {
    val plan = uiState.value.recurringPayments.find { it.id == id } ?: return
    viewModelScope.launch {
        val target = SmartDeleteExecutor.buildRecurringTarget(activeDatabaseInternal(), plan)
        setPendingDeleteTargetInternal(target)
    }
}

fun PocketManagerViewModel.requestDeleteBudget(id: Int) {
    val budget = uiState.value.budgets.find { it.id == id } ?: return
    val planKey = com.example.domain.BudgetPlanKeys.planKeyFor(budget.entity)
    viewModelScope.launch {
        val linkedCount = activeDatabaseInternal().pocketDao().countTransactionsByBudgetPlanKey(planKey)
        setPendingDeleteTargetInternal(
            SmartDeleteTarget.Budget(
                id = budget.id,
                name = budget.name,
                bucketCount = budget.items.size,
                spentAmount = budget.spent,
                planKey = planKey,
                linkedTaggedTxCount = linkedCount
            )
        )
    }
}

fun PocketManagerViewModel.requestDeleteBudgetGroup(
    groupName: String,
    rows: List<com.example.domain.BudgetDetail>,
    totalSpentAmount: Double
) {
    if (rows.isEmpty()) return
    val planKey = com.example.domain.BudgetPlanKeys.planKeyFor(rows.first().entity)
    viewModelScope.launch {
        val linkedCount = activeDatabaseInternal().pocketDao().countTransactionsByBudgetPlanKey(planKey)
        setPendingDeleteTargetInternal(
            SmartDeleteTarget.BudgetGroup(
                groupName = groupName,
                budgetIds = rows.map { it.id },
                categoryCount = rows.size,
                totalSpentAmount = totalSpentAmount,
                planKey = planKey,
                linkedTaggedTxCount = linkedCount
            )
        )
    }
}

fun PocketManagerViewModel.requestDeleteNote(id: Int) {
    val note = uiState.value.notes.find { it.id == id } ?: return
    viewModelScope.launch {
        val target = SmartDeleteExecutor.buildNoteTarget(activeDatabaseInternal(), note)
        setPendingDeleteTargetInternal(target)
    }
}

fun PocketManagerViewModel.requestDeleteChecklist(id: Int) {
    val cl = uiState.value.checklists.find { it.id == id } ?: return
    setPendingDeleteTargetInternal(
        SmartDeleteTarget.Checklist(
            id = cl.id,
            title = cl.title,
            itemCount = cl.totalCount
        )
    )
}

fun PocketManagerViewModel.requestDeleteChecklistItem(itemId: Int) {
    for (cl in uiState.value.checklists) {
        val item = cl.items.find { it.id == itemId }
        if (item != null) {
            setPendingDeleteTargetInternal(
                SmartDeleteTarget.ChecklistItem(
                    item = item,
                    checklistTitle = cl.title
                )
            )
            return
        }
    }
}

fun PocketManagerViewModel.requestDeleteReminder(id: Int) {
    val rem = uiState.value.reminders.find { it.id == id } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Reminder(rem))
}

fun PocketManagerViewModel.requestDeleteTodo(id: Int) {
    val todo = uiState.value.todos.find { it.id == id } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Todo(todo))
}

fun PocketManagerViewModel.requestDeletePerson(id: Int) {
    val person = uiState.value.people.find { it.id == id } ?: return
    val openDues = uiState.value.debts
        .filter { it.personId == id && it.status != "paid" }
        .sumOf { it.remaining }
    viewModelScope.launch {
        val target = SmartDeleteExecutor.buildPersonTarget(activeDatabaseInternal(), person, openDues)
        setPendingDeleteTargetInternal(target)
    }
}

fun PocketManagerViewModel.requestDeleteCategory(id: Int) {
    viewModelScope.launch {
        val target = SmartDeleteExecutor.buildCategoryTarget(activeDatabaseInternal(), id)
        if (target != null) {
            setPendingDeleteTargetInternal(target)
        }
    }
}

fun PocketManagerViewModel.requestDeleteClient(clientId: Int) {
    val rollup = clientProjectController.snapshot.value.clientRollups.find { it.client.id == clientId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Client(rollup))
}

fun PocketManagerViewModel.requestDeleteProject(projectId: Int) {
    val summary = clientProjectController.snapshot.value.projectSummaries.find { it.project.id == projectId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.Project(summary))
}

fun PocketManagerViewModel.requestDeleteProjectPayment(paymentId: Int, projectTitle: String) {
    val payment = clientProjectController.snapshot.value.payments.find { it.id == paymentId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.ProjectPayment(projectTitle, payment))
}

fun PocketManagerViewModel.requestDeleteProjectExpense(expenseId: Int, projectTitle: String) {
    val expense = clientProjectController.snapshot.value.expenses.find { it.id == expenseId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.ProjectExpense(projectTitle, expense))
}

fun PocketManagerViewModel.requestDeleteProjectPartner(partnerId: Int, projectTitle: String) {
    val partner = clientProjectController.snapshot.value.partners.find { it.id == partnerId } ?: return
    setPendingDeleteTargetInternal(SmartDeleteTarget.ProjectPartner(projectTitle, partner))
}

// ============================================================================
// CONFIRMATION HANDLERS & SYSTEM-WIDE UNDO RESTORATION
// ============================================================================

fun PocketManagerViewModel.confirmAccountPermanentDelete(accountId: Int) {
    dismissPendingDelete()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val snap = SmartDeleteExecutor.executeAccountPermanentDelete(
            db = activeDatabaseInternal(),
            dbName = profile.dbName,
            accountId = accountId
        ) ?: return@launch
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "${snap.label} permanently deleted",
                snapshot = snap
            )
        )
    }
}

fun PocketManagerViewModel.confirmAccountTransferAndReassign(accountId: Int, targetAccountId: Int) {
    dismissPendingDelete()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val snap = SmartDeleteExecutor.executeAccountTransferAndReassign(
            db = activeDatabaseInternal(),
            dbName = profile.dbName,
            oldAccountId = accountId,
            targetAccountId = targetAccountId
        ) ?: return@launch
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "Transferred & deleted: ${snap.label}",
                snapshot = snap
            )
        )
    }
}

fun PocketManagerViewModel.confirmGoalReturnToAccount(goalId: Int, targetAccountId: Int) {
    dismissPendingDelete()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val snap = SmartDeleteExecutor.executeGoalReturnToAccount(
            db = activeDatabaseInternal(),
            dbName = profile.dbName,
            goalId = goalId,
            targetAccountId = targetAccountId
        ) ?: return@launch
        com.example.domain.GoalPinPrefs.clearPinnedGoalIfMatches(appContextInternal(), profile.dbName, goalId)
        bumpGoalPinVersionInternal()
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "${snap.label} closed & funds returned",
                snapshot = snap
            )
        )
    }
}

fun PocketManagerViewModel.confirmGoalDeleteWithoutTransfer(goalId: Int) {
    dismissPendingDelete()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val snap = SmartDeleteExecutor.executeGoalDeleteWithoutTransfer(
            db = activeDatabaseInternal(),
            dbName = profile.dbName,
            goalId = goalId
        ) ?: return@launch
        com.example.domain.GoalPinPrefs.clearPinnedGoalIfMatches(appContextInternal(), profile.dbName, goalId)
        bumpGoalPinVersionInternal()
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "${snap.label} deleted",
                snapshot = snap
            )
        )
    }
}

fun PocketManagerViewModel.confirmStandardDelete(target: SmartDeleteTarget) {
    dismissPendingDelete()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val snap = SmartDeleteExecutor.executeStandardDelete(
            db = activeDatabaseInternal(),
            dbName = profile.dbName,
            workspaceName = profile.name,
            target = target
        ) ?: return@launch

        when (target) {
            is SmartDeleteTarget.Transaction -> clearDetailSelectionAfterDelete(txId = target.tx.id)
            is SmartDeleteTarget.Note -> clearDetailSelectionAfterDelete(noteId = target.note.id)
            is SmartDeleteTarget.Reminder -> {
                PocketNotificationManager.cancelReminder(appContextInternal(), target.reminder.id, profile.name)
            }
            is SmartDeleteTarget.Client -> {
                if (clientProjectController.selectedClientId.value == target.rollup.client.id) {
                    clientProjectController.selectedClientId.value = null
                    clientProjectController.selectedProjectId.value = null
                }
            }
            is SmartDeleteTarget.Project -> {
                if (clientProjectController.selectedProjectId.value == target.summary.project.id) {
                    clientProjectController.selectedProjectId.value = null
                }
            }
            else -> Unit
        }

        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "${snap.label} deleted",
                snapshot = snap
            )
        )
    }
}

fun PocketManagerViewModel.undoLastDelete(snapshot: UndoableDeleteSnapshot) {
    viewModelScope.launch {
        val appCtx = appContextInternal()
        val db = PocketDatabase.getDatabase(appCtx, snapshot.dbName)
        UndoRestoreExecutor.restore(db, snapshot)

        if (snapshot is UndoableDeleteSnapshot.Reminder && !snapshot.reminder.isDone) {
            PocketNotificationManager.scheduleReminder(
                appCtx,
                snapshot.reminder,
                snapshot.workspaceName
            )
        }

        PocketWidgetUpdater.refreshAllWidgets(appCtx)
        showToast("${snapshot.label} restored", ToastKind.SUCCESS)
    }
}

/**
 * Single-tap category reassignment from [CategoryTransactionsSheet].
 * Preserves every other transaction field (amount, account, party, note, linkedNoteId,
 * fee, beneficiary, recurring link, timestamps) and emits a global [PendingUndoEvent].
 */
fun PocketManagerViewModel.moveTransactionCategory(txId: Int, newCategoryId: Int?) {
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val db = activeDatabaseInternal()
        val dao = db.pocketDao()
        val existing = dao.getTransactionById(txId) ?: return@launch
        if (existing.categoryId == newCategoryId) {
            showToast("Transaction is already in this category", ToastKind.INFO)
            return@launch
        }

        val allCats = uiState.value.allCategoriesFlat
        val oldCatName = existing.categoryId?.let { oldId ->
            allCats.find { it.id == oldId }?.name
        } ?: "Uncategorized"
        val newCatName = newCategoryId?.let { targetId ->
            allCats.find { it.id == targetId }?.name
        } ?: "Uncategorized"

        dao.updateTransaction(existing.copy(categoryId = newCategoryId))
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        emitPendingUndoEventInternal(
            PendingUndoEvent(
                message = "Moved to \"$newCatName\"",
                snapshot = UndoableDeleteSnapshot.TransactionCategoryMove(
                    dbName = profile.dbName,
                    label = "Category ($oldCatName)",
                    txId = existing.id,
                    previousCategoryId = existing.categoryId
                )
            )
        )
    }
}
