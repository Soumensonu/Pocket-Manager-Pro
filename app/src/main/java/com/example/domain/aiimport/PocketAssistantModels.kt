package com.example.domain.aiimport

import com.example.data.ChecklistItemEntity
import com.example.viewmodel.AppScreen

enum class AssistantMessageRole {
    USER,
    ASSISTANT
}

enum class AssistantResponseMode {
    ANSWER,
    IMPORT,
    ACTION,
    BOTH
}

enum class AssistantCommandStatus {
    PENDING,
    RUNNING,
    DONE,
    UNDONE,
    FAILED
}

/**
 * Strictly allowlisted safe actions the Pocket AI Assistant may PROPOSE.
 * Every command requires explicit user confirmation before execution.
 * Bulk deletes, whole-entity deletes, PIN/biometric/API edits, backups,
 * restores, and DB resets are intentionally absent and hard-blocked.
 */
sealed interface AssistantCommand {
    data class Navigate(
        val route: String,
        val targetScreen: AppScreen
    ) : AssistantCommand

    data class ToggleChecklistItem(
        val itemId: Int,
        val checklistId: Int,
        val targetChecked: Boolean,
        val label: String,
        val checklistTitle: String
    ) : AssistantCommand

    data class AddChecklistItem(
        val checklistId: Int,
        val title: String,
        val quantity: String,
        val estimatedCostPaise: Long,
        val checklistTitle: String
    ) : AssistantCommand

    data class UpdateChecklistItem(
        val itemId: Int,
        val checklistId: Int,
        val title: String?,
        val quantity: String?,
        val estimatedCostPaise: Long?,
        val label: String,
        val checklistTitle: String
    ) : AssistantCommand

    /** Removes a SINGLE item inside an existing checklist (never the whole checklist). */
    data class DeleteChecklistItem(
        val itemId: Int,
        val checklistId: Int,
        val label: String,
        val checklistTitle: String
    ) : AssistantCommand

    data class CompleteReminder(
        val reminderId: Int,
        val title: String
    ) : AssistantCommand

    data class ReopenReminder(
        val reminderId: Int,
        val title: String
    ) : AssistantCommand

    data class SnoozeReminder(
        val reminderId: Int,
        val title: String,
        val minutes: Int
    ) : AssistantCommand

    data class RecordDebtPayment(
        val debtId: Int,
        val partyName: String,
        val kind: String,
        val amountPaise: Long,
        val accountId: Int?,
        val accountNameHint: String?,
        val date: String,
        val note: String
    ) : AssistantCommand

    data class RecordGoalTransaction(
        val goalId: Int,
        val goalName: String,
        val mode: String, // deposit, withdraw, spend
        val amountPaise: Long,
        val accountId: Int?,
        val accountNameHint: String?,
        val date: String,
        val note: String
    ) : AssistantCommand

    data class ToggleGoalComplete(
        val goalId: Int,
        val goalName: String,
        val targetCompleted: Boolean
    ) : AssistantCommand

    data class ToggleNotePin(
        val noteId: Int,
        val title: String,
        val targetPinned: Boolean
    ) : AssistantCommand

    data class ToggleNoteArchive(
        val noteId: Int,
        val title: String,
        val targetArchived: Boolean
    ) : AssistantCommand

    data class ToggleTodo(
        val todoId: Int,
        val title: String,
        val targetDone: Boolean
    ) : AssistantCommand
}

/** Exact snapshot or inserted ID captured during execution so Undo restores prior state. */
sealed interface AssistantCommandUndo {
    data class RestoreChecklistItem(val previous: ChecklistItemEntity) : AssistantCommandUndo
    data class RemoveChecklistItem(val itemId: Int, val checklistId: Int) : AssistantCommandUndo
    data class ReinsertChecklistItem(val item: ChecklistItemEntity) : AssistantCommandUndo
    data class RestoreReminder(
        val reminderId: Int,
        val prevIsDone: Boolean,
        val prevCompletedAt: String?,
        val prevRemindAt: String,
        val prevAdvanceMinutes: Int,
        val spawnedRecurringId: Int? = null
    ) : AssistantCommandUndo
    data class RemoveDebtPayment(val paymentId: Int, val debtId: Int) : AssistantCommandUndo
    data class RemoveGoalTransaction(val txId: Int, val goalId: Int) : AssistantCommandUndo
    data class RestoreGoalStatus(
        val goalId: Int,
        val prevCompleted: Boolean,
        val prevStatus: String
    ) : AssistantCommandUndo
    data class RestoreNotePin(val noteId: Int, val prevPinned: Boolean) : AssistantCommandUndo
    data class RestoreNoteArchive(val noteId: Int, val prevArchived: Boolean) : AssistantCommandUndo
    data class RestoreTodo(
        val todoId: Int,
        val prevDone: Boolean,
        val prevCompletedAt: String?
    ) : AssistantCommandUndo
}

sealed interface AssistantCommandOutcome {
    data class Success(val undo: AssistantCommandUndo? = null) : AssistantCommandOutcome
    data class Failed(val errorMessage: String) : AssistantCommandOutcome
}

data class AssistantCommandEntry(
    val id: String,
    val command: AssistantCommand,
    val selectedAccountId: Int? = when (command) {
        is AssistantCommand.RecordDebtPayment -> command.accountId
        is AssistantCommand.RecordGoalTransaction -> command.accountId
        else -> null
    },
    val status: AssistantCommandStatus = AssistantCommandStatus.PENDING,
    val errorMessage: String? = null,
    val undoData: AssistantCommandUndo? = null
)

data class AssistantChatMessage(
    val id: String,
    val role: AssistantMessageRole,
    val text: String,
    val attachedImageLabel: String? = null,
    val actionBatch: AiImportBatch? = null,
    val rawImportJson: String? = null,
    val savedBatchIds: ImportedBatchIds? = null,
    val isAutoSaved: Boolean = false,
    val isUndone: Boolean = false,
    val commands: List<AssistantCommandEntry> = emptyList(),
    val blockedCommandCount: Int = 0,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class AssistantParsedResponse(
    val mode: AssistantResponseMode,
    val reply: String,
    val actionBatch: AiImportBatch? = null,
    val rawImportJson: String? = null,
    val importParseError: AiImportParseResult.Error? = null,
    val commands: List<AssistantCommandEntry> = emptyList(),
    val blockedCommandCount: Int = 0
)
