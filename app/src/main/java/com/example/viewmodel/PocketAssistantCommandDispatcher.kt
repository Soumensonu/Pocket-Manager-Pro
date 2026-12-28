package com.example.viewmodel

import android.app.Application
import androidx.room.withTransaction
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.data.DebtPaymentEntity
import com.example.data.GoalTransactionEntity
import com.example.data.PocketDatabase
import com.example.data.ReminderEntity
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.PocketNotificationManager
import com.example.domain.aiimport.AssistantCommand
import com.example.domain.aiimport.AssistantCommandOutcome
import com.example.domain.aiimport.AssistantCommandUndo
import com.example.widget.PocketWidgetUpdater
import java.util.Date

/**
 * Verified Kotlin dispatcher for allowlisted Pocket AI Assistant v2 commands.
 * Reuses existing DAO/Room rules, notification scheduling, widget updates, and
 * captures exact IDs/snapshots for reversible Undo. Zero destructive/admin ops.
 */
internal object PocketAssistantCommandDispatcher {

    suspend fun execute(
        app: Application,
        db: PocketDatabase,
        workspaceName: String,
        state: AppUiState,
        command: AssistantCommand,
        accountOverrideId: Int?,
        onNavigate: (AppScreen) -> Unit,
        onRecalculateDebt: suspend (Int) -> Unit,
        onRecalculateGoal: suspend (Int) -> Unit
    ): AssistantCommandOutcome {
        val dao = db.pocketDao()
        return runCatching {
            when (command) {
                is AssistantCommand.Navigate -> {
                    if (!state.featureFlags.isScreenEnabled(command.targetScreen)) {
                        return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_screen_disabled)
                        )
                    }
                    onNavigate(command.targetScreen)
                    AssistantCommandOutcome.Success(undo = null)
                }

                is AssistantCommand.ToggleChecklistItem -> {
                    val existing = dao.getChecklistItemById(command.itemId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.updateChecklistItem(existing.copy(isChecked = command.targetChecked))
                    dao.getChecklistById(existing.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreChecklistItem(previous = existing)
                    )
                }

                is AssistantCommand.AddChecklistItem -> {
                    val parent = dao.getChecklistById(command.checklistId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val newId = dao.insertChecklistItem(
                        ChecklistItemEntity(
                            checklistId = command.checklistId,
                            title = command.title.trim().replaceFirstChar { it.uppercase() },
                            quantity = command.quantity.trim(),
                            estimatedCost = FinanceEngine.fromPaise(command.estimatedCostPaise.coerceAtLeast(0L))
                        )
                    ).toInt()
                    dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RemoveChecklistItem(
                            itemId = newId,
                            checklistId = command.checklistId
                        )
                    )
                }

                is AssistantCommand.UpdateChecklistItem -> {
                    val existing = dao.getChecklistItemById(command.itemId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val updated = existing.copy(
                        title = command.title?.trim()?.takeIf { it.isNotEmpty() }
                            ?.replaceFirstChar { it.uppercase() } ?: existing.title,
                        quantity = command.quantity?.trim() ?: existing.quantity,
                        estimatedCost = command.estimatedCostPaise?.let {
                            FinanceEngine.fromPaise(it.coerceAtLeast(0L))
                        } ?: existing.estimatedCost
                    )
                    dao.updateChecklistItem(updated)
                    dao.getChecklistById(existing.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreChecklistItem(previous = existing)
                    )
                }

                is AssistantCommand.DeleteChecklistItem -> {
                    val existing = dao.getChecklistItemById(command.itemId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.deleteChecklistItem(command.itemId)
                    dao.getChecklistById(existing.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.ReinsertChecklistItem(item = existing)
                    )
                }

                is AssistantCommand.CompleteReminder -> {
                    val existing = dao.getReminderById(command.reminderId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.updateReminder(
                        existing.copy(
                            isDone = true,
                            completedAt = FormatUtils.nowDateTimeStr(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    PocketNotificationManager.cancelReminder(app, existing.id, workspaceName)
                    var spawnedId: Int? = null
                    if (existing.recurrence != "none") {
                        val nextAt = FormatUtils.advanceReminderDateTime(
                            existing.remindAt,
                            existing.recurrence,
                            existing.intervalCount
                        )
                        val nextDraft = ReminderEntity(
                            title = existing.title,
                            description = existing.description,
                            remindAt = nextAt,
                            recurrence = existing.recurrence,
                            intervalCount = existing.intervalCount,
                            advanceMinutes = existing.advanceMinutes,
                            relatedType = existing.relatedType,
                            relatedId = existing.relatedId
                        )
                        val nid = dao.insertReminder(nextDraft).toInt()
                        spawnedId = nid
                        PocketNotificationManager.scheduleReminder(
                            app,
                            nextDraft.copy(id = nid),
                            workspaceName
                        )
                    }
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreReminder(
                            reminderId = existing.id,
                            prevIsDone = existing.isDone,
                            prevCompletedAt = existing.completedAt,
                            prevRemindAt = existing.remindAt,
                            prevAdvanceMinutes = existing.advanceMinutes,
                            spawnedRecurringId = spawnedId
                        )
                    )
                }

                is AssistantCommand.ReopenReminder -> {
                    val existing = dao.getReminderById(command.reminderId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val reopened = existing.copy(
                        isDone = false,
                        completedAt = null,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.updateReminder(reopened)
                    PocketNotificationManager.scheduleReminder(app, reopened, workspaceName)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreReminder(
                            reminderId = existing.id,
                            prevIsDone = existing.isDone,
                            prevCompletedAt = existing.completedAt,
                            prevRemindAt = existing.remindAt,
                            prevAdvanceMinutes = existing.advanceMinutes
                        )
                    )
                }

                is AssistantCommand.SnoozeReminder -> {
                    val existing = dao.getReminderById(command.reminderId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val safeMin = command.minutes.coerceIn(5, 1440)
                    val nextTime = Date(System.currentTimeMillis() + safeMin * 60_000L)
                    val snoozed = existing.copy(
                        remindAt = FormatUtils.nowDateTimeStr(nextTime),
                        advanceMinutes = 0,
                        isDone = false,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.updateReminder(snoozed)
                    PocketNotificationManager.scheduleReminder(app, snoozed, workspaceName)
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreReminder(
                            reminderId = existing.id,
                            prevIsDone = existing.isDone,
                            prevCompletedAt = existing.completedAt,
                            prevRemindAt = existing.remindAt,
                            prevAdvanceMinutes = existing.advanceMinutes
                        )
                    )
                }

                is AssistantCommand.RecordDebtPayment -> {
                    val debt = dao.getDebtById(command.debtId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val effectiveAccId = accountOverrideId?.takeIf { id ->
                        state.accounts.any { !it.entity.isArchived && it.entity.id == id }
                    }
                    val method = state.accounts.firstOrNull { it.entity.id == effectiveAccId }?.type ?: "cash"
                    val amountDouble = command.amountPaise / 100.0
                    var paymentId = 0
                    db.withTransaction {
                        paymentId = dao.insertDebtPayment(
                            DebtPaymentEntity(
                                debtId = debt.id,
                                amount = amountDouble,
                                method = method,
                                accountId = effectiveAccId,
                                date = command.date.ifBlank { FormatUtils.todayStr() },
                                note = command.note.trim().ifBlank { null },
                                principalPaid = amountDouble
                            )
                        ).toInt()
                    }
                    onRecalculateDebt(debt.id)
                    debt.linkedDebtId?.let { onRecalculateDebt(it) }
                    PocketWidgetUpdater.refreshAllWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = if (paymentId > 0) {
                            AssistantCommandUndo.RemoveDebtPayment(
                                paymentId = paymentId,
                                debtId = debt.id
                            )
                        } else null
                    )
                }

                is AssistantCommand.RecordGoalTransaction -> {
                    val goalDetail = state.goals.firstOrNull { it.entity.id == command.goalId }
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val amountDouble = command.amountPaise / 100.0
                    val effectiveAccId = accountOverrideId?.takeIf { id ->
                        state.accounts.any { !it.entity.isArchived && it.entity.id == id }
                    }
                    when (command.mode) {
                        "deposit" -> {
                            if (effectiveAccId == null) {
                                return@runCatching AssistantCommandOutcome.Failed(
                                    app.getString(R.string.assistant_cmd_err_account_required)
                                )
                            }
                            val acc = state.accounts.firstOrNull { it.entity.id == effectiveAccId }
                            if (acc != null && acc.balance < amountDouble) {
                                return@runCatching AssistantCommandOutcome.Failed(
                                    app.getString(R.string.assistant_cmd_err_insufficient_balance)
                                )
                            }
                        }
                        "withdraw" -> {
                            if (effectiveAccId == null) {
                                return@runCatching AssistantCommandOutcome.Failed(
                                    app.getString(R.string.assistant_cmd_err_account_required)
                                )
                            }
                            if (amountDouble > goalDetail.saved) {
                                return@runCatching AssistantCommandOutcome.Failed(
                                    app.getString(R.string.assistant_cmd_err_insufficient_goal)
                                )
                            }
                        }
                        "spend" -> {
                            if (amountDouble > goalDetail.saved) {
                                return@runCatching AssistantCommandOutcome.Failed(
                                    app.getString(R.string.assistant_cmd_err_insufficient_goal)
                                )
                            }
                        }
                    }
                    val newTxId = dao.insertGoalTransaction(
                        GoalTransactionEntity(
                            goalId = command.goalId,
                            type = command.mode,
                            amount = amountDouble,
                            fromAccountId = if (command.mode == "deposit") effectiveAccId else null,
                            toAccountId = if (command.mode == "withdraw") effectiveAccId else null,
                            categoryId = null,
                            note = command.note.trim().ifBlank { null },
                            date = command.date.ifBlank { FormatUtils.todayStr() }
                        )
                    ).toInt()
                    onRecalculateGoal(command.goalId)
                    PocketWidgetUpdater.refreshAllWidgets(app)
                    AssistantCommandOutcome.Success(
                        undo = if (newTxId > 0) {
                            AssistantCommandUndo.RemoveGoalTransaction(
                                txId = newTxId,
                                goalId = command.goalId
                            )
                        } else null
                    )
                }

                is AssistantCommand.ToggleGoalComplete -> {
                    val existing = dao.getGoalById(command.goalId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    val nextStatus = if (command.targetCompleted) "achieved" else "active"
                    dao.updateGoal(existing.copy(isCompleted = command.targetCompleted, status = nextStatus))
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreGoalStatus(
                            goalId = existing.id,
                            prevCompleted = existing.isCompleted,
                            prevStatus = existing.status
                        )
                    )
                }

                is AssistantCommand.ToggleNotePin -> {
                    val existing = dao.getNoteById(command.noteId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.updateNote(existing.copy(isPinned = command.targetPinned, updatedAt = System.currentTimeMillis()))
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreNotePin(
                            noteId = existing.id,
                            prevPinned = existing.isPinned
                        )
                    )
                }

                is AssistantCommand.ToggleNoteArchive -> {
                    val existing = dao.getNoteById(command.noteId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.updateNote(existing.copy(isArchived = command.targetArchived, updatedAt = System.currentTimeMillis()))
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreNoteArchive(
                            noteId = existing.id,
                            prevArchived = existing.isArchived
                        )
                    )
                }

                is AssistantCommand.ToggleTodo -> {
                    val existing = dao.getTodoById(command.todoId)
                        ?: return@runCatching AssistantCommandOutcome.Failed(
                            app.getString(R.string.assistant_cmd_err_not_found)
                        )
                    dao.updateTodo(
                        existing.copy(
                            isDone = command.targetDone,
                            completedAt = if (command.targetDone) FormatUtils.nowDateTimeStr() else null,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    AssistantCommandOutcome.Success(
                        undo = AssistantCommandUndo.RestoreTodo(
                            todoId = existing.id,
                            prevDone = existing.isDone,
                            prevCompletedAt = existing.completedAt
                        )
                    )
                }
            }
        }.getOrElse {
            AssistantCommandOutcome.Failed(app.getString(R.string.assistant_cmd_err_generic))
        }
    }

    suspend fun undo(
        app: Application,
        db: PocketDatabase,
        workspaceName: String,
        undoData: AssistantCommandUndo,
        onRecalculateDebt: suspend (Int) -> Unit,
        onRecalculateGoal: suspend (Int) -> Unit
    ): Boolean {
        val dao = db.pocketDao()
        return runCatching {
            when (undoData) {
                is AssistantCommandUndo.RestoreChecklistItem -> {
                    dao.updateChecklistItem(undoData.previous)
                    dao.getChecklistById(undoData.previous.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                }

                is AssistantCommandUndo.RemoveChecklistItem -> {
                    dao.deleteChecklistItem(undoData.itemId)
                    dao.getChecklistById(undoData.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                }

                is AssistantCommandUndo.ReinsertChecklistItem -> {
                    dao.insertChecklistItem(undoData.item)
                    dao.getChecklistById(undoData.item.checklistId)?.let { parent ->
                        dao.updateChecklist(parent.copy(updatedAt = System.currentTimeMillis()))
                    }
                    PocketWidgetUpdater.refreshChecklistWidgets(app)
                }

                is AssistantCommandUndo.RestoreReminder -> {
                    undoData.spawnedRecurringId?.let { childId ->
                        dao.deleteReminder(childId)
                        PocketNotificationManager.cancelReminder(app, childId, workspaceName)
                    }
                    val current = dao.getReminderById(undoData.reminderId) ?: return@runCatching false
                    val restored = current.copy(
                        isDone = undoData.prevIsDone,
                        completedAt = undoData.prevCompletedAt,
                        remindAt = undoData.prevRemindAt,
                        advanceMinutes = undoData.prevAdvanceMinutes,
                        updatedAt = System.currentTimeMillis()
                    )
                    dao.updateReminder(restored)
                    if (restored.isDone) {
                        PocketNotificationManager.cancelReminder(app, restored.id, workspaceName)
                    } else {
                        PocketNotificationManager.scheduleReminder(app, restored, workspaceName)
                    }
                }

                is AssistantCommandUndo.RemoveDebtPayment -> {
                    val linkedId = dao.getDebtById(undoData.debtId)?.linkedDebtId
                    dao.deleteDebtPayment(undoData.paymentId)
                    onRecalculateDebt(undoData.debtId)
                    linkedId?.let { onRecalculateDebt(it) }
                    PocketWidgetUpdater.refreshAllWidgets(app)
                }

                is AssistantCommandUndo.RemoveGoalTransaction -> {
                    dao.deleteGoalTransaction(undoData.txId)
                    onRecalculateGoal(undoData.goalId)
                    PocketWidgetUpdater.refreshAllWidgets(app)
                }

                is AssistantCommandUndo.RestoreGoalStatus -> {
                    val existing = dao.getGoalById(undoData.goalId) ?: return@runCatching false
                    dao.updateGoal(
                        existing.copy(
                            isCompleted = undoData.prevCompleted,
                            status = undoData.prevStatus
                        )
                    )
                }

                is AssistantCommandUndo.RestoreNotePin -> {
                    val existing = dao.getNoteById(undoData.noteId) ?: return@runCatching false
                    dao.updateNote(
                        existing.copy(
                            isPinned = undoData.prevPinned,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                is AssistantCommandUndo.RestoreNoteArchive -> {
                    val existing = dao.getNoteById(undoData.noteId) ?: return@runCatching false
                    dao.updateNote(
                        existing.copy(
                            isArchived = undoData.prevArchived,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                is AssistantCommandUndo.RestoreTodo -> {
                    val existing = dao.getTodoById(undoData.todoId) ?: return@runCatching false
                    dao.updateTodo(
                        existing.copy(
                            isDone = undoData.prevDone,
                            completedAt = undoData.prevCompletedAt,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            true
        }.getOrDefault(false)
    }
}
