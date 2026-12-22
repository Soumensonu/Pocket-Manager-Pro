package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val type: String = "cash", // cash, bank, mobile, wallet, card
    val institution: String? = null,
    val openingBalance: Double = 0.0,
    val color: String = "#0b6b54",
    val icon: String = "wallet",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val creditLimit: Double = 0.0,
    val statementDate: Int? = null, // Day of month 1..31
    val dueDate: Int? = null // Day of month 1..31
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val kind: String = "expense", // income, expense
    val parentId: Int? = null,
    val color: String = "#0b6b54",
    val icon: String = "tag",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val kind: String = "person", // person, business
    val phone: String? = null,
    val email: String? = null,
    val company: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "family_members")
data class FamilyMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val workspaceId: String = "default",
    val name: String,
    val relationship: String = "Other",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_payments")
data class RecurringPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val kind: String = "subscription", // subscription, emi, premium, bill, other
    val amount: Double = 0.0,
    val frequency: String = "monthly", // weekly, monthly, quarterly, yearly, custom
    val intervalCount: Int = 1,
    val startDate: String? = null, // YYYY-MM-DD
    val nextDueDate: String, // YYYY-MM-DD
    val dueTime: String = "09:00",
    val alertDaysBefore: Int = 3,
    val accountId: Int? = null,
    val categoryId: Int? = null,
    val personId: Int? = null,
    val totalInstallments: Int? = null,
    val paidInstallments: Int = 0,
    val status: String = "active", // active, paused, completed
    val isActive: Boolean = true,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val direction: String = "expense", // expense, income
    val hasInterest: Boolean = false,
    val interestMethod: String = "simple", // simple, compound
    val interestRateBps: Int = 0, // basis points (e.g. 7.5% = 750)
    val ratePeriod: String = "yearly", // monthly, yearly
    val autoPost: Boolean = false,
    val lastPostedPeriodKey: String? = null, // e.g. "2026-12"
    val toAccountId: Int? = null
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String, // income, expense, transfer
    val amount: Double = 0.0,
    val accountId: Int,
    val toAccountId: Int? = null,
    val categoryId: Int? = null,
    val personId: Int? = null,
    val recurringPaymentId: Int? = null,
    val party: String? = null,
    val note: String? = null,
    val date: String, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis(),
    val beneficiaryMemberId: Int? = null,
    val feeAmount: Double = 0.0,
    val feeBearer: String? = null, // "self" or "recoverable"
    val feeKind: String? = null, // "card_fee", "loan_interest", "late_fee", "card_bill_payment"
    val linkedDebtId: Int? = null,
    val linkedNoteId: Int? = null,
    val budgetPlanKey: String? = null
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val period: String = "monthly", // monthly, weekly, yearly, event
    val categoryId: Int? = null,
    val amount: Double = 0.0,
    val startDate: String, // YYYY-MM-DD
    val endDate: String, // YYYY-MM-DD
    val note: String? = null,
    val isLocked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val iconKey: String? = null,
    val templateId: Int? = null
)

@Entity(tableName = "budget_items")
data class BudgetItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val budgetId: Int,
    val subCategoryId: Int? = null,
    val label: String,
    val planned: Double = 0.0,
    val note: String? = null
)

@Entity(tableName = "split_groups")
data class SplitGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val type: String = "family", // family, friends, trip, office, other
    val description: String? = null,
    val eventDate: String, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "group_participants")
data class GroupParticipantEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val groupId: Int,
    val name: String,
    val phone: String? = null,
    val sharePercent: Double = 0.0,
    val isSelf: Boolean = false,
    val initialPaid: Double = 0.0
)

@Entity(tableName = "group_expenses")
data class GroupExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val groupId: Int,
    val title: String,
    val amount: Double = 0.0,
    val paidByParticipantId: Int? = null,
    val accountId: Int? = null,
    val categoryId: Int? = null,
    val date: String, // YYYY-MM-DD
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val splitMode: String = "equal", // equal, percentage, exclude, legacy
    val splitSharesJson: String? = null, // JSON array of {id, included, percent}
    val affectAccountBalance: Boolean = true
)

@Entity(tableName = "settlements")
data class SettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val groupId: Int,
    val participantId: Int,
    val amount: Double = 0.0,
    val direction: String = "received", // received (member -> Me), paid (Me -> member), peer (participantId -> toParticipantId)
    val method: String = "cash", // cash, bank, mobile, other
    val accountId: Int? = null,
    val date: String, // YYYY-MM-DD
    val note: String? = null,
    val toParticipantId: Int? = null
)

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val partyName: String,
    val personId: Int? = null,
    val phone: String? = null,
    val kind: String = "receivable", // receivable, payable
    val amount: Double = 0.0,
    val accountId: Int? = null,
    val reason: String? = null,
    val dueDate: String? = null, // YYYY-MM-DD
    val status: String = "open", // open, partial, paid
    val alertEnabled: Boolean = true,
    val alertDaysBefore: Int = 3,
    val createdAt: Long = System.currentTimeMillis(),
    val affectAccountBalance: Boolean = true,
    val hasInterest: Boolean = false,
    val lenderType: String? = null, // "bank", "govt_group", "local_group", "individual"
    val interestRate: Double = 0.0,
    val ratePeriod: String = "yearly", // "monthly" or "yearly"
    val interestMethod: String = "reducing", // "flat" or "reducing"
    val durationMonths: Int? = null,
    val isMediatorLoan: Boolean = false,
    val linkedDebtId: Int? = null,
    val borrowerName: String? = null
)

@Entity(tableName = "debt_payments")
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val debtId: Int,
    val amount: Double = 0.0,
    val method: String = "cash", // cash, bank, mobile, other
    val accountId: Int? = null,
    val date: String, // YYYY-MM-DD
    val note: String? = null,
    val principalPaid: Double? = null, // Null on legacy rows -> defaults to amount
    val interestPaid: Double = 0.0,
    val lateFeePaid: Double = 0.0,
    val paidOnBehalfOfBorrower: Boolean = false
)

@Entity(tableName = "sms_logs")
data class SmsLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val debtId: Int? = null,
    val phone: String,
    val message: String,
    val status: String = "sent", // draft, sent, failed, scheduled
    val provider: String? = "Native SMS",
    val sentAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val targetAmount: Double = 0.0,
    val deadline: String? = null, // YYYY-MM-DD
    val accountId: Int? = null,
    val color: String = "#b45309",
    val icon: String = "target",
    val fulfillmentPlan: String = "goal_spend", // goal_spend, withdraw, both
    val note: String? = null,
    val status: String = "active", // active, achieved, paused
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "goal_transactions")
data class GoalTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val goalId: Int,
    val type: String, // deposit, withdraw, spend
    val amount: Double = 0.0,
    val fromAccountId: Int? = null,
    val toAccountId: Int? = null,
    val categoryId: Int? = null,
    val note: String? = null,
    val date: String, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String? = null,
    val remindAt: String, // YYYY-MM-DDTHH:mm
    val recurrence: String = "none", // none, daily, weekly, monthly, yearly
    val intervalCount: Int = 1,
    val advanceMinutes: Int = 0,
    val relatedType: String? = null,
    val relatedId: Int? = null,
    val isDone: Boolean = false,
    val completedAt: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "todos")
data class TodoEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String? = null,
    val dueAt: String? = null, // YYYY-MM-DDTHH:mm
    val priority: String = "normal", // low, normal, high, urgent
    val reminderEnabled: Boolean = true,
    val isDone: Boolean = false,
    val completedAt: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String = "Untitled note",
    val content: String = "",
    val tagsCsv: String = "", // comma-separated tags
    val color: String = "#ffffff",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val tags: List<String>
        get() = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(tableName = "checklists")
data class ChecklistEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val category: String = "Shopping / Bazar", // Shopping / Bazar, Study Plan, Travel / Packing, Daily Routine, Work / Project
    val color: String = "#0b6b54",
    val icon: String = "shopping-basket",
    val trackCost: Boolean = true,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "checklist_items")
data class ChecklistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val checklistId: Int,
    val title: String,
    val quantity: String = "",
    val estimatedCost: Double = 0.0,
    val isChecked: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "detected_payments")
data class DetectedPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val senderOrApp: String,
    val rawMessage: String,
    val detectedType: String, // income, expense
    val amount: Double,
    val partyOrMerchant: String,
    val accountHint: String? = null,
    val date: String, // YYYY-MM-DD
    val isImported: Boolean = false,
    val isDismissed: Boolean = false,
    val receivedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)
