package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.R
import com.example.data.GoalTransactionEntity
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GoalPinPrefs
import kotlinx.coroutines.launch

/**
 * Modular ViewModel extension actions for Multi-Goal lifecycle management:
 * edit, atomic goal-to-goal transfer (zero bank balance impact), pin/unpin, pause/resume, complete/reopen.
 * Uses exact Long minor-unit (paise) arithmetic for all transfers and balance checks.
 */
fun PocketManagerViewModel.updateGoal(
    goalId: Int,
    name: String,
    targetAmountPaise: Long,
    deadline: String?,
    color: String,
    icon: String,
    fulfillmentPlan: String,
    note: String?,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanName = name.trim()
    if (cleanName.isBlank() || targetAmountPaise <= 0L) {
        showToast(appCtx.getString(R.string.goal_err_name_target), ToastKind.ERROR)
        return
    }
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val db = activeDatabaseInternal()
        val dao = db.pocketDao()
        val existing = dao.getGoalById(goalId) ?: return@launch
        val updated = existing.copy(
            name = cleanName.replaceFirstChar { it.uppercase() },
            targetAmount = FinanceEngine.fromPaise(targetAmountPaise),
            deadline = deadline?.trim()?.takeIf { it.isNotEmpty() },
            color = color.ifBlank { existing.color },
            icon = icon.ifBlank { existing.icon },
            fulfillmentPlan = fulfillmentPlan.ifBlank { existing.fulfillmentPlan },
            note = note?.trim()?.takeIf { it.isNotEmpty() }
        )
        dao.updateGoal(updated)
        recalculateGoalStatusInternal(goalId)
        if (GoalPinPrefs.getPinnedGoalId(appCtx, profile.dbName) == goalId) {
            bumpGoalPinVersionInternal()
        }
        showToast(appCtx.getString(R.string.goal_toast_updated))
        onSuccess()
    }
}

fun PocketManagerViewModel.transferBetweenGoals(
    sourceGoalId: Int,
    targetGoalId: Int,
    amountPaise: Long,
    note: String?,
    date: String = FormatUtils.todayStr(),
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    if (sourceGoalId == targetGoalId) {
        showToast(appCtx.getString(R.string.goal_err_transfer_dest), ToastKind.ERROR)
        return
    }
    if (amountPaise <= 0L) {
        showToast(appCtx.getString(R.string.goal_err_transfer_amount), ToastKind.ERROR)
        return
    }
    val cleanDate = date.ifBlank { FormatUtils.todayStr() }
    val userNote = note?.trim()?.takeIf { it.isNotEmpty() }

    viewModelScope.launch {
        val db = activeDatabaseInternal()
        val dao = db.pocketDao()

        val result: Pair<String?, String?> = db.withTransaction {
            val sourceGoal = dao.getGoalById(sourceGoalId) ?: return@withTransaction Pair(null, null)
            val targetGoal = dao.getGoalById(targetGoalId) ?: return@withTransaction Pair(null, null)

            val sourceTxns = dao.getGoalTransactionsByGoal(sourceGoalId)
            val depositedPaise = sourceTxns.filter { it.type == "deposit" }.sumOf { FinanceEngine.toPaise(it.amount) }
            val withdrawnPaise = sourceTxns.filter { it.type == "withdraw" }.sumOf { FinanceEngine.toPaise(it.amount) }
            val spentPaise = sourceTxns.filter { it.type == "spend" }.sumOf { FinanceEngine.toPaise(it.amount) }
            val availablePaise = depositedPaise - withdrawnPaise - spentPaise

            if (amountPaise > availablePaise) {
                return@withTransaction Pair(
                    appCtx.getString(
                        R.string.goal_err_transfer_exceeds,
                        FormatUtils.money(FinanceEngine.fromPaise(availablePaise.coerceAtLeast(0L)))
                    ),
                    null
                )
            }

            val transferDouble = FinanceEngine.fromPaise(amountPaise)
            val outNoteBase = appCtx.getString(R.string.goal_txn_transfer_note_out, targetGoal.name)
            val inNoteBase = appCtx.getString(R.string.goal_txn_transfer_note_in, sourceGoal.name)
            val now = System.currentTimeMillis()

            // Null account IDs guarantee bank account balances remain untouched.
            dao.insertGoalTransaction(
                GoalTransactionEntity(
                    goalId = sourceGoalId,
                    type = "withdraw",
                    amount = transferDouble,
                    fromAccountId = null,
                    toAccountId = null,
                    categoryId = null,
                    note = userNote?.let { "$outNoteBase · $it" } ?: outNoteBase,
                    date = cleanDate,
                    createdAt = now
                )
            )
            dao.insertGoalTransaction(
                GoalTransactionEntity(
                    goalId = targetGoalId,
                    type = "deposit",
                    amount = transferDouble,
                    fromAccountId = null,
                    toAccountId = null,
                    categoryId = null,
                    note = userNote?.let { "$inNoteBase · $it" } ?: inNoteBase,
                    date = cleanDate,
                    createdAt = now + 1L
                )
            )
            Pair(null, targetGoal.name)
        }

        val (errMsg, targetName) = result
        if (errMsg != null) {
            showToast(errMsg, ToastKind.ERROR)
            return@launch
        }
        if (targetName == null) return@launch

        recalculateGoalStatusInternal(sourceGoalId)
        recalculateGoalStatusInternal(targetGoalId)
        showToast(
            appCtx.getString(
                R.string.goal_toast_transferred,
                FormatUtils.money(FinanceEngine.fromPaise(amountPaise)),
                targetName
            )
        )
        onSuccess()
    }
}

fun PocketManagerViewModel.pinGoalToDashboard(goalId: Int, goalName: String) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    GoalPinPrefs.setPinnedGoalId(appCtx, profile.dbName, goalId)
    bumpGoalPinVersionInternal()
    showToast(appCtx.getString(R.string.goal_toast_pinned, goalName))
}

fun PocketManagerViewModel.unpinGoalFromDashboard() {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    GoalPinPrefs.setPinnedGoalId(appCtx, profile.dbName, null)
    bumpGoalPinVersionInternal()
    showToast(appCtx.getString(R.string.goal_toast_unpinned))
}

fun PocketManagerViewModel.setGoalPaused(goalId: Int, paused: Boolean) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val dao = activeDaoInternal()
        val goal = dao.getGoalById(goalId) ?: return@launch
        val nextStatus = if (paused) "paused" else "active"
        dao.updateGoal(goal.copy(status = nextStatus, isCompleted = false))
        if (paused) {
            GoalPinPrefs.clearPinnedGoalIfMatches(appCtx, profile.dbName, goalId)
            bumpGoalPinVersionInternal()
        }
        showToast(
            appCtx.getString(
                if (paused) R.string.goal_toast_paused else R.string.goal_toast_resumed,
                goal.name
            )
        )
    }
}

fun PocketManagerViewModel.setGoalCompleted(goalId: Int, completed: Boolean) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch {
        val dao = activeDaoInternal()
        val goal = dao.getGoalById(goalId) ?: return@launch
        val nextStatus = if (completed) "achieved" else "active"
        dao.updateGoal(goal.copy(status = nextStatus, isCompleted = completed))
        if (completed) {
            GoalPinPrefs.clearPinnedGoalIfMatches(appCtx, profile.dbName, goalId)
            bumpGoalPinVersionInternal()
        }
        showToast(
            appCtx.getString(
                if (completed) R.string.goal_toast_completed else R.string.goal_toast_reopened,
                goal.name
            )
        )
    }
}
