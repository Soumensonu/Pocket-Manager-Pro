package com.example.domain.aiimport

enum class AiImportModule {
    ALL,
    CHECKLISTS,
    TRANSACTIONS,
    NOTES,
    REMINDERS,
    BUDGETS,
    DEBTS
}

enum class AiPromptMode {
    READY,
    CUSTOM_BASE
}

enum class AiImportErrorType {
    EMPTY_INPUT,
    PAYLOAD_TOO_LARGE,
    FULL_BACKUP_DETECTED,
    INVALID_JSON,
    NO_VALID_ITEMS,
    FILE_READ_ERROR
}

enum class AiImportReasonKey {
    DUPLICATE_EXISTING,
    DUPLICATE_IN_BATCH,
    MISSING_ACCOUNT,
    MISSING_TRANSFER_DEST,
    SAME_TRANSFER_ACCOUNTS
}

val DEFAULT_CHECKLIST_CATEGORIES: List<String> = listOf(
    "Shopping / Bazar",
    "Study Plan",
    "Travel / Packing",
    "Daily Routine",
    "Work / Project",
    "General List"
)

/**
 * Dynamic workspace metadata passed into the AI prompt builder.
 * Intentionally contains ONLY non-sensitive names — never balances,
 * debt amounts, phone numbers, emails, institutions, credit limits, or account numbers.
 */
data class AiImportWorkspaceContext(
    val checklistCategories: List<String> = DEFAULT_CHECKLIST_CATEGORIES,
    val accountNames: List<String> = emptyList(),
    val expenseCategoryNames: List<String> = emptyList(),
    val incomeCategoryNames: List<String> = emptyList(),
    val knownPersonNames: List<String> = emptyList()
)

data class ParsedImportChecklistItem(
    val title: String,
    val quantity: String,
    val estimatedCost: Double,
    val isChecked: Boolean
)

data class ParsedImportChecklist(
    val localKey: String,
    val title: String,
    val category: String,
    val trackCost: Boolean,
    val color: String,
    val icon: String,
    val items: List<ParsedImportChecklistItem>,
    val estimatedTotalPaise: Long
)

data class ParsedImportTransaction(
    val localKey: String,
    val type: String, // income, expense, transfer
    val amount: Double,
    val amountPaise: Long,
    val date: String, // YYYY-MM-DD
    val accountNameHint: String,
    val toAccountNameHint: String,
    val resolvedAccountId: Int?,
    val resolvedToAccountId: Int?,
    val categoryNameHint: String,
    val resolvedCategoryId: Int?,
    val party: String,
    val note: String,
    val isLikelyDuplicate: Boolean = false,
    val duplicateReasonKey: AiImportReasonKey? = null,
    val validationWarningKey: AiImportReasonKey? = null
)

data class ParsedImportNote(
    val localKey: String,
    val title: String,
    val content: String,
    val tagsCsv: String,
    val color: String = "#ffffff",
    val isPinned: Boolean = false
)

data class ParsedImportReminder(
    val localKey: String,
    val title: String,
    val description: String,
    val remindAt: String, // YYYY-MM-DDTHH:mm
    val recurrence: String = "none", // none, daily, weekly, monthly, yearly
    val intervalCount: Int = 1,
    val advanceMinutes: Int = 0,
    val isLikelyDuplicate: Boolean = false
)

data class ParsedImportBudgetItem(
    val label: String,
    val planned: Double,
    val plannedPaise: Long,
    val note: String?
)

data class ParsedImportBudgetCategory(
    val localKey: String,
    val categoryNameHint: String,
    val resolvedCategoryId: Int?,
    val amount: Double,
    val amountPaise: Long,
    val note: String?,
    val items: List<ParsedImportBudgetItem>
)

data class ParsedImportBudgetPlan(
    val localKey: String,
    val name: String,
    val period: String, // monthly, weekly, yearly, event
    val startDate: String, // YYYY-MM-DD
    val endDate: String, // YYYY-MM-DD
    val note: String?,
    val iconKey: String?,
    val categories: List<ParsedImportBudgetCategory>,
    val totalPlannedPaise: Long,
    val shouldGroupWithTemplate: Boolean,
    val isLikelyDuplicate: Boolean = false
)

data class ParsedImportDebt(
    val localKey: String,
    val partyName: String,
    val matchedPersonId: Int?,
    val kind: String, // receivable, payable
    val amount: Double,
    val amountPaise: Long,
    val reason: String?,
    val dueDate: String?, // YYYY-MM-DD
    val phone: String?,
    val hasInterest: Boolean = false,
    val interestRate: Double = 0.0,
    val ratePeriod: String = "yearly", // monthly, yearly
    val interestMethod: String = "reducing", // flat, reducing
    val durationMonths: Int? = null,
    val lenderType: String? = null, // bank, govt_group, local_group, individual
    val affectAccountBalance: Boolean = false,
    val resolvedAccountId: Int? = null,
    val isLikelyDuplicate: Boolean = false,
    val statusAdjustedNote: Boolean = false
)

data class ImportedBatchIds(
    val checklistIds: List<Int> = emptyList(),
    val transactionIds: List<Int> = emptyList(),
    val noteIds: List<Int> = emptyList(),
    val reminderIds: List<Int> = emptyList(),
    val budgetIds: List<Int> = emptyList(),
    val createdTemplateIds: List<Int> = emptyList(),
    val debtIds: List<Int> = emptyList(),
    val createdPersonIds: List<Int> = emptyList()
) {
    val isEmpty: Boolean
        get() = checklistIds.isEmpty() &&
            transactionIds.isEmpty() &&
            noteIds.isEmpty() &&
            reminderIds.isEmpty() &&
            budgetIds.isEmpty() &&
            createdTemplateIds.isEmpty() &&
            debtIds.isEmpty() &&
            createdPersonIds.isEmpty()
}

data class AiImportBatch(
    val checklists: List<ParsedImportChecklist> = emptyList(),
    val transactions: List<ParsedImportTransaction> = emptyList(),
    val notes: List<ParsedImportNote> = emptyList(),
    val reminders: List<ParsedImportReminder> = emptyList(),
    val budgetPlans: List<ParsedImportBudgetPlan> = emptyList(),
    val debts: List<ParsedImportDebt> = emptyList(),
    val warnings: List<String> = emptyList()
) {
    val totalCount: Int
        get() = checklists.size +
            transactions.size +
            notes.size +
            reminders.size +
            budgetPlans.size +
            debts.size
}

sealed interface AiImportParseResult {
    data class Success(val batch: AiImportBatch) : AiImportParseResult
    data class Error(
        val errorType: AiImportErrorType,
        val detail: String? = null
    ) : AiImportParseResult
}
