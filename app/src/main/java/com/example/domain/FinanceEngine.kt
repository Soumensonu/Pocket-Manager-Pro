package com.example.domain

import com.example.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class AccountBalance(
    val entity: AccountEntity,
    val balance: Double,
    val monthIn: Double,
    val monthOut: Double
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val type: String get() = entity.type
    val institution: String? get() = entity.institution
    val openingBalance: Double get() = entity.openingBalance
    val color: String get() = entity.color
    val icon: String get() = entity.icon
    val isCreditCard: Boolean get() = entity.type.equals("card", ignoreCase = true)
    val creditLimit: Double get() = entity.creditLimit
    val statementDate: Int? get() = entity.statementDate
    val dueDate: Int? get() = entity.dueDate
    val balancePaise: Long get() = MemberExpenseReportEngine.toMinorUnits(balance)
    val creditLimitPaise: Long get() = MemberExpenseReportEngine.toMinorUnits(entity.creditLimit)
    val currentDuePaise: Long get() = if (isCreditCard && balancePaise < 0L) -balancePaise else 0L
    val currentDue: Double get() = currentDuePaise / 100.0
    val availableLimitPaise: Long get() = if (isCreditCard) creditLimitPaise + balancePaise else 0L
    val availableLimit: Double get() = availableLimitPaise / 100.0
}

data class CategoryNode(
    val entity: CategoryEntity,
    val children: List<CategoryEntity>
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val kind: String get() = entity.kind
    val color: String get() = entity.color
    val icon: String get() = entity.icon
}

data class TxRow(
    val entity: TransactionEntity,
    val accountName: String?,
    val toAccountName: String?,
    val personName: String?,
    val categoryName: String?,
    val categoryColor: String,
    val categoryIcon: String,
    val parentName: String?,
    val beneficiaryMemberName: String? = null,
    val beneficiaryMemberRelationship: String? = null
) {
    val id: Int get() = entity.id
    val type: String get() = entity.type
    val amount: Double get() = entity.amount
    val accountId: Int get() = entity.accountId
    val toAccountId: Int? get() = entity.toAccountId
    val categoryId: Int? get() = entity.categoryId
    val personId: Int? get() = entity.personId
    val beneficiaryMemberId: Int? get() = entity.beneficiaryMemberId
    val linkedNoteId: Int? get() = entity.linkedNoteId
    val party: String? get() = entity.party
    val note: String? get() = entity.note
    val date: String get() = entity.date
    val budgetPlanKey: String? get() = entity.budgetPlanKey
}

data class PersonRow(
    val entity: PersonEntity,
    val transactionCount: Int,
    val transactionVolume: Double,
    val totalIncomeFromPerson: Double,
    val totalExpenseToPerson: Double,
    val openReceivable: Double,
    val openPayable: Double,
    val openDues: Double
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val kind: String get() = entity.kind
    val phone: String? get() = entity.phone
    val email: String? get() = entity.email
    val company: String? get() = entity.company
    val notes: String? get() = entity.notes
}

data class GoalTxnDetail(
    val entity: GoalTransactionEntity,
    val fromAccount: String?,
    val toAccount: String?,
    val category: String?
) {
    val id: Int get() = entity.id
    val type: String get() = entity.type
    val amount: Double get() = entity.amount
    val note: String? get() = entity.note
    val date: String get() = entity.date
}

data class GoalDetail(
    val entity: GoalEntity,
    val saved: Double,
    val deposited: Double,
    val withdrawn: Double,
    val spent: Double,
    val remaining: Double,
    val progress: Double,
    val daysLeft: Int?,
    val perDayNeeded: Double,
    val txns: List<GoalTxnDetail>
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val targetAmount: Double get() = entity.targetAmount
    val deadline: String? get() = entity.deadline
    val color: String get() = entity.color
    val icon: String get() = entity.icon
    val fulfillmentPlan: String get() = entity.fulfillmentPlan
    val note: String? get() = entity.note
    val status: String get() = entity.status
    val isCompleted: Boolean get() = entity.isCompleted
}

data class DebtPaymentDetail(
    val entity: DebtPaymentEntity,
    val account: String?
) {
    val id: Int get() = entity.id
    val amount: Double get() = entity.amount
    val method: String get() = entity.method
    val date: String get() = entity.date
    val note: String? get() = entity.note
    val principalPaidPaise: Long
        get() = if (entity.principalPaid != null) {
            MemberExpenseReportEngine.toMinorUnits(entity.principalPaid)
        } else {
            MemberExpenseReportEngine.toMinorUnits(entity.amount)
        }
    val interestPaidPaise: Long get() = MemberExpenseReportEngine.toMinorUnits(entity.interestPaid)
    val lateFeePaidPaise: Long get() = MemberExpenseReportEngine.toMinorUnits(entity.lateFeePaid)
    val totalCashOutPaise: Long get() = principalPaidPaise + interestPaidPaise + lateFeePaidPaise
    val principalPaid: Double get() = principalPaidPaise / 100.0
    val interestPaid: Double get() = interestPaidPaise / 100.0
    val lateFeePaid: Double get() = lateFeePaidPaise / 100.0
    val paidOnBehalfOfBorrower: Boolean get() = entity.paidOnBehalfOfBorrower
}

data class DebtDetail(
    val entity: DebtEntity,
    val paid: Double,
    val remaining: Double,
    val progress: Double,
    val daysLeft: Int?,
    val isOverdue: Boolean,
    val payments: List<DebtPaymentDetail>,
    val messages: List<SmsLogEntity>,
    val accountName: String? = null,
    val principalPaidPaise: Long = 0L,
    val interestPaidPaise: Long = 0L,
    val lateFeePaidPaise: Long = 0L,
    val outOfPocketOnBehalfPaise: Long = 0L,
    val extraRecoverableChargesPaise: Long = 0L,
    val linkedDebtPartyName: String? = null
) {
    val id: Int get() = entity.id
    val partyName: String get() = entity.partyName
    val personId: Int? get() = entity.personId
    val phone: String? get() = entity.phone
    val kind: String get() = entity.kind
    val amount: Double get() = entity.amount
    val accountId: Int? get() = entity.accountId
    val reason: String? get() = entity.reason
    val dueDate: String? get() = entity.dueDate
    val status: String get() = entity.status
    val alertEnabled: Boolean get() = entity.alertEnabled
    val alertDaysBefore: Int get() = entity.alertDaysBefore
    val affectAccountBalance: Boolean get() = entity.affectAccountBalance
    val hasInterest: Boolean get() = entity.hasInterest
    val lenderType: String? get() = entity.lenderType
    val interestRate: Double get() = entity.interestRate
    val ratePeriod: String get() = entity.ratePeriod
    val interestMethod: String get() = entity.interestMethod
    val durationMonths: Int? get() = entity.durationMonths
    val isMediatorLoan: Boolean get() = entity.isMediatorLoan
    val linkedDebtId: Int? get() = entity.linkedDebtId
    val borrowerName: String? get() = entity.borrowerName
    val principalPaid: Double get() = principalPaidPaise / 100.0
    val interestPaid: Double get() = interestPaidPaise / 100.0
    val lateFeePaid: Double get() = lateFeePaidPaise / 100.0
}

data class BudgetItemDetail(
    val entity: BudgetItemEntity,
    val actual: Double,
    val progress: Double,
    val color: String,
    val icon: String
) {
    val id: Int get() = entity.id
    val label: String get() = entity.label
    val planned: Double get() = entity.planned
    val subCategoryId: Int? get() = entity.subCategoryId
}

data class BudgetDetail(
    val entity: BudgetEntity,
    val categoryName: String?,
    val spent: Double,
    val remaining: Double,
    val progress: Double,
    val totalPlanned: Double,
    val items: List<BudgetItemDetail>,
    val txCount: Int,
    val planKey: String = BudgetPlanKeys.planKeyFor(entity),
    /** Plan-level tagged spend whose category fell outside every row's bucketIds; count once per planKey. */
    val unplannedSpentPaise: Long = 0L,
    val unplannedTxCount: Int = 0
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val period: String get() = entity.period
    val categoryId: Int? get() = entity.categoryId
    val amount: Double get() = entity.amount
    val startDate: String get() = entity.startDate
    val endDate: String get() = entity.endDate
    val note: String? get() = entity.note
}

data class ExpenseSplitEntry(
    val participantId: Int,
    val included: Boolean = true,
    val percent: Double = 0.0
)

data class ExpenseMemberShare(
    val participantId: Int,
    val participantName: String,
    val included: Boolean,
    val percent: Double,
    val amount: Double,
    val amountPaise: Long = 0L,
    val isSelf: Boolean = false
)

data class ExpenseObligationLine(
    val debtorParticipantId: Int,
    val debtorName: String,
    val debtorIsSelf: Boolean,
    val creditorParticipantId: Int,
    val creditorName: String,
    val creditorIsSelf: Boolean,
    val amountPaise: Long
) {
    val amount: Double get() = amountPaise / 100.0
}

data class PairwiseSettlementLine(
    val fromParticipantId: Int,
    val fromName: String,
    val fromIsSelf: Boolean,
    val toParticipantId: Int,
    val toName: String,
    val toIsSelf: Boolean,
    val amountPaise: Long
) {
    val amount: Double get() = amountPaise / 100.0
}

data class ParticipantDetail(
    val entity: GroupParticipantEntity,
    val sharePercent: Double,
    val owed: Double,
    val paid: Double,
    val net: Double, // positive = will receive, negative = must pay
    val includedExpenseCount: Int = 0,
    val excludedExpenseCount: Int = 0,
    val owedPaise: Long = 0L,
    val paidPaise: Long = 0L,
    val netPaise: Long = 0L
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val phone: String? get() = entity.phone
    val isSelf: Boolean get() = entity.isSelf
    val initialPaid: Double get() = entity.initialPaid
}

data class GroupExpenseDetail(
    val entity: GroupExpenseEntity,
    val paidByName: String?,
    val accountName: String?,
    val categoryName: String?,
    val memberShares: List<ExpenseMemberShare> = emptyList(),
    val paidByIsSelf: Boolean = true,
    val resolvedPaidByParticipantId: Int? = null,
    val amountPaise: Long = 0L,
    val obligationLines: List<ExpenseObligationLine> = emptyList()
) {
    val id: Int get() = entity.id
    val title: String get() = entity.title
    val amount: Double get() = entity.amount
    val date: String get() = entity.date
    val note: String? get() = entity.note
    val splitMode: String get() = entity.splitMode
    val splitSharesJson: String? get() = entity.splitSharesJson
    val affectAccountBalance: Boolean get() = entity.affectAccountBalance
}

data class SettlementDetail(
    val entity: SettlementEntity,
    val participantName: String,
    val accountName: String?,
    val toParticipantName: String? = null,
    val amountPaise: Long = 0L
) {
    val id: Int get() = entity.id
    val amount: Double get() = entity.amount
    val direction: String get() = entity.direction
    val method: String get() = entity.method
    val date: String get() = entity.date
}

data class GroupDetail(
    val entity: SplitGroupEntity,
    val participants: List<ParticipantDetail>,
    val expenses: List<GroupExpenseDetail>,
    val settlements: List<SettlementDetail>,
    val totalExpense: Double,
    val myNet: Double,
    val unsettled: Double,
    val totalExpensePaise: Long = 0L,
    val myNetPaise: Long = 0L,
    val unsettledPaise: Long = 0L,
    val youGetBackPaise: Long = 0L,
    val youOwePaise: Long = 0L,
    val netPairwiseSettlements: List<PairwiseSettlementLine> = emptyList(),
    val rawPairwiseSettlements: List<PairwiseSettlementLine> = emptyList()
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val type: String get() = entity.type
    val description: String? get() = entity.description
    val eventDate: String get() = entity.eventDate
}

data class RecurringPaymentDetail(
    val entity: RecurringPaymentEntity,
    val accountName: String?,
    val categoryName: String?,
    val personName: String?,
    val daysUntil: Int,
    val overdue: Boolean,
    val dueToday: Boolean,
    val remainingInstallments: Int?
) {
    val id: Int get() = entity.id
    val name: String get() = entity.name
    val kind: String get() = entity.kind
    val amount: Double get() = entity.amount
    val frequency: String get() = entity.frequency
    val intervalCount: Int get() = entity.intervalCount
    val nextDueDate: String get() = entity.nextDueDate
    val dueTime: String get() = entity.dueTime
    val alertDaysBefore: Int get() = entity.alertDaysBefore
    val accountId: Int? get() = entity.accountId
    val categoryId: Int? get() = entity.categoryId
    val personId: Int? get() = entity.personId
    val totalInstallments: Int? get() = entity.totalInstallments
    val paidInstallments: Int get() = entity.paidInstallments
    val isActive: Boolean get() = entity.isActive
    val note: String? get() = entity.note
    val direction: String get() = entity.direction
    val hasInterest: Boolean get() = entity.hasInterest
    val interestMethod: String get() = entity.interestMethod
    val interestRateBps: Int get() = entity.interestRateBps
    val ratePeriod: String get() = entity.ratePeriod
    val autoPost: Boolean get() = entity.autoPost
    val lastPostedPeriodKey: String? get() = entity.lastPostedPeriodKey
    val isIncome: Boolean get() = entity.direction == "income"
}

data class ChecklistDetail(
    val entity: ChecklistEntity,
    val items: List<ChecklistItemEntity>,
    val totalCount: Int,
    val checkedCount: Int,
    val progress: Double,
    val totalEstimatedCost: Double,
    val checkedCost: Double
) {
    val id: Int get() = entity.id
    val title: String get() = entity.title
    val category: String get() = entity.category
    val color: String get() = entity.color
    val icon: String get() = entity.icon
    val trackCost: Boolean get() = entity.trackCost
    val isArchived: Boolean get() = entity.isArchived
}

enum class AlertCategory(val label: String) {
    REMINDER("Reminder"),
    RECURRING("Recurring Bill / EMI"),
    BUDGET("Budget Warning"),
    DEBT("Debt & Receivable"),
    TASK("Task Due"),
    AUTO_PAYMENT("Auto-Detected SMS")
}

data class UnifiedAlertItem(
    val idKey: String,
    val category: AlertCategory,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val isUrgent: Boolean,
    val targetRoute: String,
    val entityId: Int? = null
)

data class TrendPoint(
    val day: String,
    val label: String,
    val income: Double,
    val expense: Double
)

data class CashflowPoint(
    val key: String,
    val label: String,
    val income: Double,
    val expense: Double,
    val savings: Double
)

data class CategorySlice(
    val id: Int,
    val name: String,
    val color: String,
    val value: Double
)

data class PinnedGoalSummary(
    val id: Int,
    val name: String,
    val saved: Double,
    val target: Double,
    val progress: Double,
    val isPinned: Boolean
)

data class DashboardSummary(
    val receivable: Double,
    val payable: Double,
    val netDebt: Double,
    val overdueCount: Int,
    val overdueAmount: Double,
    val goalTarget: Double,
    val goalSaved: Double,
    val goalProgress: Double,
    val budgetTotal: Double,
    val budgetSpent: Double,
    val budgetProgress: Double,
    val overBudgetCount: Int,
    val splitUnsettled: Double,
    val savingsRate: Double,
    val avgDailyExpense: Double,
    val activeEventCount: Int = 0,
    val budgetShowingEventsOnly: Boolean = false,
    val activeGoalCount: Int = 0,
    val achievedGoalCount: Int = 0,
    val pausedGoalCount: Int = 0,
    val pinnedGoalSummary: PinnedGoalSummary? = null
)

data class DashboardData(
    val today: String,
    val accounts: List<AccountBalance>,
    val totalBalance: Double,
    val todayIncome: Double,
    val todayExpense: Double,
    val todayNet: Double,
    val monthIncome: Double,
    val monthExpense: Double,
    val monthNet: Double,
    val prevIncome: Double,
    val prevExpense: Double,
    val trend: List<TrendPoint>,
    val cashflow: List<CashflowPoint>,
    val categorySplit: List<CategorySlice>,
    val goals: List<GoalDetail>,
    val debts: List<DebtDetail>,
    val budgets: List<BudgetDetail>,
    val allBudgets: List<BudgetDetail>,
    val groups: List<GroupDetail>,
    val recent: List<TxRow>,
    val summary: DashboardSummary
)

object CustomDropdownKeys {
    const val RECURRING_TYPE = "recurring_type"
    const val PAYMENT_METHOD = "payment_method"
    const val ACCOUNT_TYPE = "account_type"
    const val GOAL_CATEGORY = "goal_category"
    const val GOAL_FULFILLMENT = "goal_fulfillment"
    const val NOTE_TAG = "note_tag"
    const val CHECKLIST_CATEGORY = "checklist_category"
    const val GROUP_TYPE = "group_type"
}

data class AppSettingsModel(
    val profileName: String = "",
    val profileEmail: String = "",
    val profilePhone: String = "",
    val businessSubtitle: String = "",
    val avatarColor: String = "#0b6b54",
    val theme: String = "light",
    val accent: String = "emerald",
    val currency: String = "INR",
    val digits: String = "western",
    val smsAlertDaysBefore: Int = 3,
    val autoAlerts: Boolean = true,
    val defaultReminderLanguage: String = "en",
    val customReminderTemplates: List<CustomReminderTemplate> = emptyList(),
    val customDropdownOptions: Map<String, List<String>> = emptyMap()
)

object FinanceEngine {
    fun round2(n: Double): Double = (n * 100.0).roundToLong() / 100.0

    fun smsTemplate(d: DebtDetail): String {
        val due = if (!d.dueDate.isNullOrBlank()) " (due date: ${FormatUtils.formatDate(d.dueDate)})" else ""
        return if (d.kind == "receivable") {
            "Hi ${d.partyName}, a gentle reminder from Pocket Manager — you still owe me ${FormatUtils.money(d.remaining)}$due. Please settle it when convenient. Thank you."
        } else {
            "Dear ${d.partyName}, a Pocket Manager reminder — my payment of ${FormatUtils.money(d.remaining)}$due is due. I will settle it shortly. Thank you."
        }
    }

    fun buildCategoryTree(cats: List<CategoryEntity>): List<CategoryNode> {
        val mains = cats.filter { it.parentId == null }
        return mains.map { m ->
            CategoryNode(
                entity = m,
                children = cats.filter { it.parentId == m.id }
            )
        }
    }

    fun toPaise(amount: Double): Long = MemberExpenseReportEngine.toMinorUnits(amount)
    fun fromPaise(paise: Long): Double = paise / 100.0

    fun computeChecklists(
        checklists: List<ChecklistEntity>,
        items: List<ChecklistItemEntity>
    ): List<ChecklistDetail> {
        return checklists.map { cl ->
            val mine = items.filter { it.checklistId == cl.id }
            val total = mine.size
            val checked = mine.count { it.isChecked }
            val progress = if (total > 0) round2((checked.toDouble() / total) * 100.0) else 0.0
            val totalCostPaise = mine.sumOf { toPaise(it.estimatedCost) }
            val checkedCostPaise = mine.filter { it.isChecked }.sumOf { toPaise(it.estimatedCost) }
            ChecklistDetail(
                entity = cl,
                items = mine,
                totalCount = total,
                checkedCount = checked,
                progress = progress,
                totalEstimatedCost = fromPaise(totalCostPaise),
                checkedCost = fromPaise(checkedCostPaise)
            )
        }
    }

    fun computeUnifiedAlerts(
        reminders: List<ReminderEntity>,
        recurring: List<RecurringPaymentDetail>,
        budgets: List<BudgetDetail>,
        debts: List<DebtDetail>,
        todos: List<TodoEntity>,
        detectedPayments: List<DetectedPaymentEntity>
    ): List<UnifiedAlertItem> {
        val today = FormatUtils.todayStr()
        val alerts = mutableListOf<UnifiedAlertItem>()

        // 1. Auto-detected payments waiting for confirmation
        for (dp in detectedPayments) {
            alerts.add(
                UnifiedAlertItem(
                    idKey = "detected-${dp.id}",
                    category = AlertCategory.AUTO_PAYMENT,
                    title = "${if (dp.detectedType == "income") "Received" else "Paid"} ${FormatUtils.money(dp.amount)} · ${dp.partyOrMerchant}",
                    subtitle = "${dp.senderOrApp}: ${dp.rawMessage.take(80)}",
                    badgeText = "Auto SMS",
                    isUrgent = true,
                    targetRoute = "transactions",
                    entityId = dp.id
                )
            )
        }

        // 2. Important & Recurring Reminders (overdue, due today, or within 3 days)
        for (r in reminders.filter { !it.isDone }) {
            val dStr = r.remindAt.take(10)
            val diff = FormatUtils.daysBetween(today, dStr)
            if (diff <= 3) {
                val recTag = if (r.recurrence != "none") " (${FormatUtils.RECURRENCE_LABEL[r.recurrence] ?: r.recurrence})" else ""
                alerts.add(
                    UnifiedAlertItem(
                        idKey = "rem-${r.id}",
                        category = AlertCategory.REMINDER,
                        title = "${r.title}$recTag",
                        subtitle = "${FormatUtils.formatDate(dStr, true)} · ${r.remindAt.drop(11).take(5)} · ${FormatUtils.relativeDay(dStr)}",
                        badgeText = if (diff < 0) "Overdue" else if (diff == 0) "Today" else "${FormatUtils.bn(diff)}d left",
                        isUrgent = diff <= 0,
                        targetRoute = "reminders",
                        entityId = r.id
                    )
                )
            }
        }

        // 3. Over-Budget & High Usage (>80%) Warnings
        for (b in budgets) {
            val overItems = b.items.filter { it.planned > 0 && it.actual > it.planned }
            if (b.progress >= 80.0 || overItems.isNotEmpty()) {
                val isOver = b.progress > 100.0 || overItems.isNotEmpty()
                val subDesc = if (b.progress > 100.0) {
                    "Over budget by ${FormatUtils.money(b.spent - b.amount)} (Spent ${FormatUtils.money(b.spent)} / ${FormatUtils.money(b.amount)})"
                } else if (overItems.isNotEmpty()) {
                    "${overItems.size} sub-bucket(s) exceeded limit (${overItems.joinToString { it.label }})"
                } else {
                    "${FormatUtils.pct(b.progress)} of budget used (${FormatUtils.money(b.remaining)} remaining)"
                }
                alerts.add(
                    UnifiedAlertItem(
                        idKey = "budget-${b.id}",
                        category = AlertCategory.BUDGET,
                        title = "Budget Alert: ${b.name}",
                        subtitle = subDesc,
                        badgeText = if (isOver) "Over Limit!" else "${FormatUtils.pct(b.progress)} used",
                        isUrgent = isOver,
                        targetRoute = "budgets",
                        entityId = b.id
                    )
                )
            }
        }

        // 4. Recurring Payments (EMIs, Subscriptions, Bills)
        for (p in recurring.filter { it.isActive }) {
            if (p.overdue || p.dueToday || p.daysUntil <= p.alertDaysBefore) {
                alerts.add(
                    UnifiedAlertItem(
                        idKey = "rec-${p.id}",
                        category = AlertCategory.RECURRING,
                        title = "${p.name} (${FormatUtils.money(p.amount)})",
                        subtitle = "${FormatUtils.RECURRING_KIND_LABEL[p.kind] ?: p.kind} · Due ${FormatUtils.formatDate(p.nextDueDate)}",
                        badgeText = if (p.overdue) "${FormatUtils.bn(abs(p.daysUntil))}d overdue" else if (p.dueToday) "Due Today" else "${FormatUtils.bn(p.daysUntil)}d left",
                        isUrgent = p.overdue || p.dueToday,
                        targetRoute = "recurring",
                        entityId = p.id
                    )
                )
            }
        }

        // 5. Tasks Due Today / Overdue / Urgent
        for (t in todos.filter { !it.isDone }) {
            val dStr = t.dueAt?.take(10)
            val diff = dStr?.let { FormatUtils.daysBetween(today, it) }
            if ((diff != null && diff <= 1) || t.priority == "urgent") {
                alerts.add(
                    UnifiedAlertItem(
                        idKey = "todo-${t.id}",
                        category = AlertCategory.TASK,
                        title = t.title,
                        subtitle = dStr?.let { "Due ${FormatUtils.formatDate(it)} · ${FormatUtils.relativeDay(it)}" } ?: "Urgent priority task",
                        badgeText = if (diff != null && diff < 0) "Overdue" else if (diff == 0) "Due Today" else "Urgent",
                        isUrgent = (diff != null && diff <= 0) || t.priority == "urgent",
                        targetRoute = "tasks",
                        entityId = t.id
                    )
                )
            }
        }

        // 6. Debts & Receivables
        for (d in debts.filter { it.remaining > 0.5 }) {
            if (d.isOverdue || (d.daysLeft != null && d.daysLeft <= d.alertDaysBefore)) {
                alerts.add(
                    UnifiedAlertItem(
                        idKey = "debt-${d.id}",
                        category = AlertCategory.DEBT,
                        title = "${d.partyName} · ${FormatUtils.money(d.remaining)}",
                        subtitle = "${if (d.kind == "receivable") "Receivable" else "Debt"} · ${d.dueDate?.let { "Due ${FormatUtils.formatDate(it)}" } ?: ""}",
                        badgeText = if (d.isOverdue) "Overdue" else FormatUtils.relativeDay(d.dueDate),
                        isUrgent = d.isOverdue,
                        targetRoute = "debts",
                        entityId = d.id
                    )
                )
            }
        }

        return alerts
    }

    fun computeAccounts(
        accts: List<AccountEntity>,
        txs: List<TransactionEntity>,
        goalTxns: List<GoalTransactionEntity>,
        debtPays: List<DebtPaymentEntity>,
        debts: List<DebtEntity>,
        stls: List<SettlementEntity>,
        gexps: List<GroupExpenseEntity>,
        groupParts: List<GroupParticipantEntity> = emptyList()
    ): List<AccountBalance> {
        val today = FormatUtils.todayStr()
        val monthStart = "${today.take(7)}-01"
        val selfPartIds = groupParts.filter { it.isSelf }.map { it.id }.toSet()

        class MutableBal(
            val entity: AccountEntity,
            var balancePaise: Long,
            var monthInPaise: Long = 0L,
            var monthOutPaise: Long = 0L
        )

        val map = LinkedHashMap<Int, MutableBal>()
        for (a in accts) {
            map[a.id] = MutableBal(a, toPaise(a.openingBalance))
        }

        fun addPaise(id: Int?, amtPaise: Long, monthAmtPaise: Long = 0L) {
            if (id == null) return
            val row = map[id] ?: return
            row.balancePaise += amtPaise
            if (monthAmtPaise > 0L) row.monthInPaise += monthAmtPaise
            if (monthAmtPaise < 0L) row.monthOutPaise += -monthAmtPaise
        }

        for (t in txs) {
            val amtP = toPaise(t.amount)
            val inMonthP = if (t.date in monthStart..today) amtP else 0L
            when (t.type) {
                "income" -> addPaise(t.accountId, amtP, inMonthP)
                "expense" -> addPaise(t.accountId, -amtP, -inMonthP)
                else -> {
                    addPaise(t.accountId, -amtP)
                    addPaise(t.toAccountId, amtP)
                }
            }
        }

        for (g in goalTxns) {
            val amtP = toPaise(g.amount)
            if (g.type == "deposit") addPaise(g.fromAccountId, -amtP)
            if (g.type == "withdraw") addPaise(g.toAccountId, amtP)
        }

        for (d in debts) {
            if (d.affectAccountBalance && d.accountId != null) {
                val amtP = toPaise(d.amount)
                addPaise(d.accountId, if (d.kind == "receivable") -amtP else amtP)
            }
        }

        val debtKind = debts.associate { it.id to it.kind }
        for (p in debtPays) {
            val kind = debtKind[p.debtId]
            val amtP = toPaise(p.amount)
            addPaise(p.accountId, if (kind == "receivable") amtP else -amtP)
        }

        for (st in stls) {
            if (st.direction == "peer") continue
            val amtP = toPaise(st.amount)
            addPaise(st.accountId, if (st.direction == "received") amtP else -amtP)
        }

        for (ge in gexps) {
            val isPaidBySelf = ge.paidByParticipantId == null ||
                selfPartIds.isEmpty() ||
                selfPartIds.contains(ge.paidByParticipantId)
            if (isPaidBySelf && ge.affectAccountBalance && ge.accountId != null) {
                val amtP = toPaise(ge.amount)
                val inMonthP = if (ge.date in monthStart..today) amtP else 0L
                addPaise(ge.accountId, -amtP, -inMonthP)
            }
        }

        return map.values.map {
            AccountBalance(
                entity = it.entity,
                balance = fromPaise(it.balancePaise),
                monthIn = fromPaise(it.monthInPaise),
                monthOut = fromPaise(it.monthOutPaise)
            )
        }
    }

    fun computeGoals(
        goals: List<GoalEntity>,
        txns: List<GoalTransactionEntity>,
        accts: List<AccountEntity>,
        cats: List<CategoryEntity>
    ): List<GoalDetail> {
        val acctName = accts.associate { it.id to it.name }
        val catName = cats.associate { it.id to it.name }
        val today = FormatUtils.todayStr()

        return goals.map { g ->
            val mine = txns.filter { it.goalId == g.id }
            val depositedPaise = mine.filter { it.type == "deposit" }.sumOf { toPaise(it.amount) }
            val withdrawnPaise = mine.filter { it.type == "withdraw" }.sumOf { toPaise(it.amount) }
            val spentPaise = mine.filter { it.type == "spend" }.sumOf { toPaise(it.amount) }
            val savedPaise = depositedPaise - withdrawnPaise - spentPaise
            val targetPaise = toPaise(g.targetAmount)
            val remainingPaise = maxOf(0L, targetPaise - savedPaise)
            val saved = fromPaise(savedPaise)
            val remaining = fromPaise(remainingPaise)
            val progress = if (targetPaise > 0L) min(100.0, (savedPaise.toDouble() / targetPaise.toDouble()) * 100.0) else 0.0
            val daysLeft = g.deadline?.takeIf { it.isNotBlank() }?.let { FormatUtils.daysBetween(today, it) }
            val perDayNeeded = if (daysLeft != null && daysLeft > 0) round2(remaining / daysLeft) else remaining

            GoalDetail(
                entity = g,
                saved = saved,
                deposited = fromPaise(depositedPaise),
                withdrawn = fromPaise(withdrawnPaise),
                spent = fromPaise(spentPaise),
                remaining = remaining,
                progress = round2(progress),
                daysLeft = daysLeft,
                perDayNeeded = perDayNeeded,
                txns = mine.map { t ->
                    GoalTxnDetail(
                        entity = t,
                        fromAccount = t.fromAccountId?.let { acctName[it] },
                        toAccount = t.toAccountId?.let { acctName[it] },
                        category = t.categoryId?.let { catName[it] }
                    )
                }
            )
        }
    }

    fun computeDebts(
        debts: List<DebtEntity>,
        pays: List<DebtPaymentEntity>,
        logs: List<SmsLogEntity>,
        accts: List<AccountEntity>
    ): List<DebtDetail> {
        val acctName = accts.associate { it.id to it.name }
        val debtById = debts.associateBy { it.id }
        val paysByDebt = pays.groupBy { it.debtId }
        val today = FormatUtils.todayStr()

        return debts.map { d ->
            val mine = paysByDebt[d.id].orEmpty()
            val amountPaise = toPaise(d.amount)

            var principalPaidPaise = 0L
            var interestPaidPaise = 0L
            var lateFeePaidPaise = 0L
            var outOfPocketPaise = 0L

            for (p in mine) {
                val pPrin = if (p.principalPaid != null) toPaise(p.principalPaid) else toPaise(p.amount)
                val pInt = toPaise(p.interestPaid)
                val pLate = toPaise(p.lateFeePaid)
                principalPaidPaise += pPrin
                interestPaidPaise += pInt
                lateFeePaidPaise += pLate
                if (p.paidOnBehalfOfBorrower) {
                    outOfPocketPaise += pPrin + pInt + pLate
                }
            }

            // If this is a Mediator Borrower Receivable linked to a Lender Payable loan,
            // any interest + late fee paid out-of-pocket by the user on the lender loan
            // increases the borrower's recoverable balance (without duplicating principal).
            var extraRecoverablePaise = 0L
            var linkedOutOfPocketPaise = 0L
            val linked = d.linkedDebtId?.let { debtById[it] }
            if (d.kind == "receivable" && linked != null && linked.kind == "payable") {
                val linkedPays = paysByDebt[linked.id].orEmpty()
                for (lp in linkedPays) {
                    if (lp.paidOnBehalfOfBorrower) {
                        val lpPrin = if (lp.principalPaid != null) toPaise(lp.principalPaid) else toPaise(lp.amount)
                        val lpInt = toPaise(lp.interestPaid)
                        val lpLate = toPaise(lp.lateFeePaid)
                        linkedOutOfPocketPaise += lpPrin + lpInt + lpLate
                        extraRecoverablePaise += lpInt + lpLate
                    }
                }
            }

            val effectiveTotalDuePaise = amountPaise + extraRecoverablePaise
            val remainingPaise = maxOf(0L, effectiveTotalDuePaise - principalPaidPaise)
            val daysLeft = d.dueDate?.takeIf { it.isNotBlank() }?.let { FormatUtils.daysBetween(today, it) }

            DebtDetail(
                entity = d,
                paid = fromPaise(principalPaidPaise),
                remaining = fromPaise(remainingPaise),
                progress = if (effectiveTotalDuePaise > 0L) {
                    round2(min(100.0, (principalPaidPaise.toDouble() / effectiveTotalDuePaise.toDouble()) * 100.0))
                } else {
                    0.0
                },
                daysLeft = daysLeft,
                isOverdue = daysLeft != null && daysLeft < 0 && remainingPaise > 0L,
                payments = mine.map { p ->
                    DebtPaymentDetail(
                        entity = p,
                        account = p.accountId?.let { acctName[it] }
                    )
                },
                messages = logs.filter { it.debtId == d.id }.reversed(),
                accountName = d.accountId?.let { acctName[it] },
                principalPaidPaise = principalPaidPaise,
                interestPaidPaise = interestPaidPaise,
                lateFeePaidPaise = lateFeePaidPaise,
                outOfPocketOnBehalfPaise = if (d.kind == "receivable") linkedOutOfPocketPaise else outOfPocketPaise,
                extraRecoverableChargesPaise = extraRecoverablePaise,
                linkedDebtPartyName = linked?.partyName ?: d.borrowerName
            )
        }
    }

    fun computeBudgets(
        budgets: List<BudgetEntity>,
        items: List<BudgetItemEntity>,
        txs: List<TransactionEntity>,
        cats: List<CategoryEntity>,
        gexps: List<GroupExpenseEntity> = emptyList(),
        groupParts: List<GroupParticipantEntity> = emptyList()
    ): List<BudgetDetail> {
        val catById = cats.associateBy { it.id }
        val expenseTxs = txs.filter { it.type == "expense" }
        val selfPartIds = groupParts.filter { it.isSelf }.map { it.id }.toSet()
        val accountGroupExps = gexps.filter { ge ->
            val isPaidBySelf = ge.paidByParticipantId == null ||
                selfPartIds.isEmpty() ||
                selfPartIds.contains(ge.paidByParticipantId)
            isPaidBySelf && ge.affectAccountBalance && ge.accountId != null
        }

        val itemsByBudgetId = items.groupBy { it.budgetId }
        val childrenByParentId = cats.filter { it.parentId != null }.groupBy { it.parentId!! }

        val bucketIdsByBudgetId = HashMap<Int, Set<Int>>(budgets.size)
        budgets.forEach { b ->
            val mine = itemsByBudgetId[b.id].orEmpty()
            val bucketIds = mutableSetOf<Int>()
            if (b.categoryId != null) {
                bucketIds.add(b.categoryId)
                childrenByParentId[b.categoryId]?.forEach { bucketIds.add(it.id) }
            }
            mine.forEach { i -> i.subCategoryId?.let { bucketIds.add(it) } }
            bucketIdsByBudgetId[b.id] = bucketIds
        }

        val taggedExpensesByPlanKey = expenseTxs
            .filter { it.budgetPlanKey != null }
            .groupBy { it.budgetPlanKey!! }

        val unplannedByPlanKey = HashMap<String, Pair<Long, Int>>()
        budgets.groupBy { BudgetPlanKeys.planKeyFor(it) }.forEach { (planKey, planRows) ->
            val taggedForPlan = taggedExpensesByPlanKey[planKey].orEmpty()
            if (taggedForPlan.isEmpty()) {
                unplannedByPlanKey[planKey] = 0L to 0
            } else {
                val planStart = planRows.minOf { it.startDate }
                val planEnd = planRows.maxOf { it.endDate }
                var extraPaise = 0L
                var extraCount = 0
                taggedForPlan.forEach { tx ->
                    if (tx.date in planStart..planEnd) {
                        val covered = planRows.any { r ->
                            if (tx.date !in r.startDate..r.endDate) {
                                false
                            } else {
                                val rBuckets = bucketIdsByBudgetId[r.id].orEmpty()
                                rBuckets.isEmpty() || (tx.categoryId != null && rBuckets.contains(tx.categoryId))
                            }
                        }
                        if (!covered) {
                            extraPaise += toPaise(tx.amount)
                            extraCount += 1
                        }
                    }
                }
                unplannedByPlanKey[planKey] = extraPaise to extraCount
            }
        }

        return budgets.map { b ->
            val key = BudgetPlanKeys.planKeyFor(b)
            val isEvent = BudgetPlanKeys.isEventBudget(b)
            val mine = itemsByBudgetId[b.id].orEmpty()
            val bucketIds = bucketIdsByBudgetId[b.id].orEmpty()

            // Tagged expenses match ONLY their assigned planKey.
            // Untagged expenses (and self-paid group expenses) match non-event plans only.
            val eligibleInRange = expenseTxs.filter { tx ->
                tx.date in b.startDate..b.endDate &&
                    if (tx.budgetPlanKey != null) {
                        tx.budgetPlanKey == key
                    } else {
                        !isEvent
                    }
            }
            val relevant = eligibleInRange.filter {
                if (bucketIds.isEmpty()) true else (it.categoryId != null && bucketIds.contains(it.categoryId))
            }

            val eligibleGexpsInRange = if (isEvent) {
                emptyList()
            } else {
                accountGroupExps.filter { it.date in b.startDate..b.endDate }
            }
            val relevantGexps = eligibleGexpsInRange.filter {
                if (bucketIds.isEmpty()) true else (it.categoryId != null && bucketIds.contains(it.categoryId))
            }

            val spentTotalPaise = relevant.sumOf { toPaise(it.amount) } + relevantGexps.sumOf { toPaise(it.amount) }
            val budgetAmountPaise = toPaise(b.amount)

            val detailItems = mine.map { i ->
                val txActualPaise = eligibleInRange.filter { it.categoryId == i.subCategoryId }.sumOf { toPaise(it.amount) }
                val gexpActualPaise = eligibleGexpsInRange.filter { it.categoryId == i.subCategoryId }.sumOf { toPaise(it.amount) }
                val actualPaise = txActualPaise + gexpActualPaise
                val plannedPaise = toPaise(i.planned)
                val subCat = i.subCategoryId?.let { catById[it] }
                BudgetItemDetail(
                    entity = i,
                    actual = fromPaise(actualPaise),
                    progress = if (plannedPaise > 0L) round2(min(999.0, (actualPaise.toDouble() / plannedPaise.toDouble()) * 100.0)) else 0.0,
                    color = subCat?.color ?: "#12866a",
                    icon = subCat?.icon ?: "tag"
                )
            }

            val totalPlannedPaise = if (detailItems.isNotEmpty()) detailItems.sumOf { toPaise(it.planned) } else budgetAmountPaise
            val (unplannedPaise, unplannedCount) = unplannedByPlanKey[key] ?: (0L to 0)
            BudgetDetail(
                entity = b,
                categoryName = b.categoryId?.let { catById[it]?.name },
                spent = fromPaise(spentTotalPaise),
                remaining = fromPaise(budgetAmountPaise - spentTotalPaise),
                progress = if (budgetAmountPaise > 0L) round2(min(999.0, (spentTotalPaise.toDouble() / budgetAmountPaise.toDouble()) * 100.0)) else 0.0,
                totalPlanned = fromPaise(totalPlannedPaise),
                items = detailItems,
                txCount = relevant.size + relevantGexps.size,
                planKey = key,
                unplannedSpentPaise = unplannedPaise,
                unplannedTxCount = unplannedCount
            )
        }
    }

    fun encodeExpenseSplitConfig(entries: List<ExpenseSplitEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(JSONObject().apply {
                put("id", entry.participantId)
                put("included", entry.included)
                put("percent", round2(entry.percent))
            })
        }
        return arr.toString()
    }

    fun parseExpenseSplitConfig(json: String?): Map<Int, ExpenseSplitEntry> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val arr = JSONArray(json)
            val result = LinkedHashMap<Int, ExpenseSplitEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optInt("id", -1)
                if (id <= 0) continue
                val included = o.optBoolean("included", true)
                val percent = o.optDouble("percent", 0.0).takeIf { !it.isNaN() } ?: 0.0
                result[id] = ExpenseSplitEntry(participantId = id, included = included, percent = percent)
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun computeExpenseMemberShares(
        expense: GroupExpenseEntity,
        participants: List<GroupParticipantEntity>
    ): List<ExpenseMemberShare> {
        if (participants.isEmpty()) return emptyList()
        val totalPaise = MemberExpenseReportEngine.toMinorUnits(expense.amount)
        val parsed = parseExpenseSplitConfig(expense.splitSharesJson)

        // Legacy fallback when no per-expense split config exists
        if (parsed.isEmpty()) {
            val weights = participants.map { p -> max(0L, (p.sharePercent * 100.0).roundToLong()) }
            val weightSum = weights.sum()
            val effectiveWeights = if (weightSum > 0L) weights else List(participants.size) { 1L }
            val effectiveSum = effectiveWeights.sum().coerceAtLeast(1L)
            var allocatedPaise = 0L
            return participants.mapIndexed { idx, p ->
                val w = effectiveWeights[idx]
                val sharePaise = if (idx == participants.lastIndex) {
                    (totalPaise - allocatedPaise).coerceAtLeast(0L)
                } else {
                    val raw = (totalPaise * w + effectiveSum / 2L) / effectiveSum
                    allocatedPaise += raw
                    raw
                }
                val pctBp = MemberExpenseReportEngine.shareBasisPoints(w, effectiveSum)
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = true,
                    percent = pctBp / 100.0,
                    amount = sharePaise / 100.0,
                    amountPaise = sharePaise,
                    isSelf = p.isSelf
                )
            }
        }

        val includedParts = participants.filter { p -> parsed[p.id]?.included == true }
        if (includedParts.isEmpty()) {
            return participants.map { p ->
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = false,
                    percent = 0.0,
                    amount = 0.0,
                    amountPaise = 0L,
                    isSelf = p.isSelf
                )
            }
        }

        val isPercentageMode = expense.splitMode == "percentage"
        val pctWeightsBp = if (isPercentageMode) {
            includedParts.map { p -> max(0L, ((parsed[p.id]?.percent ?: 0.0) * 100.0).roundToLong()) }
        } else {
            emptyList()
        }
        val pctWeightSum = pctWeightsBp.sum()
        val usePercentage = isPercentageMode && pctWeightSum > 0L

        val shareMap = LinkedHashMap<Int, Pair<Double, Long>>() // id -> (percent, amountPaise)
        var allocatedPaise = 0L
        includedParts.forEachIndexed { idx, p ->
            val sharePaise: Long
            val pctDouble: Double
            if (usePercentage) {
                val w = pctWeightsBp[idx]
                pctDouble = w / 100.0
                sharePaise = if (idx == includedParts.lastIndex) {
                    (totalPaise - allocatedPaise).coerceAtLeast(0L)
                } else {
                    val raw = (totalPaise * w + pctWeightSum / 2L) / pctWeightSum
                    allocatedPaise += raw
                    raw
                }
            } else {
                val count = includedParts.size.toLong()
                val pctBp = MemberExpenseReportEngine.shareBasisPoints(1L, count)
                pctDouble = pctBp / 100.0
                val base = totalPaise / count
                val rem = totalPaise % count
                sharePaise = if (idx.toLong() < rem) base + 1L else base
                allocatedPaise += sharePaise
            }
            shareMap[p.id] = pctDouble to sharePaise
        }

        return participants.map { p ->
            val pair = shareMap[p.id]
            if (pair != null) {
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = true,
                    percent = pair.first,
                    amount = pair.second / 100.0,
                    amountPaise = pair.second,
                    isSelf = p.isSelf
                )
            } else {
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = false,
                    percent = 0.0,
                    amount = 0.0,
                    amountPaise = 0L,
                    isSelf = p.isSelf
                )
            }
        }
    }

    fun computeGroups(
        groups: List<SplitGroupEntity>,
        parts: List<GroupParticipantEntity>,
        exps: List<GroupExpenseEntity>,
        stls: List<SettlementEntity>,
        accts: List<AccountEntity>,
        cats: List<CategoryEntity>
    ): List<GroupDetail> {
        val acctName = accts.associate { it.id to it.name }
        val catName = cats.associate { it.id to it.name }

        return groups.map { g ->
            val myParts = parts.filter { it.groupId == g.id }
            val myExps = exps.filter { it.groupId == g.id }
            val myStls = stls.filter { it.groupId == g.id }
            val partById = myParts.associateBy { it.id }
            val selfPart = myParts.find { it.isSelf } ?: myParts.firstOrNull()
            val selfId = selfPart?.id

            // Exact Long minor-unit (paise) accumulators
            val initialPaidPaiseMap = myParts.associate { it.id to MemberExpenseReportEngine.toMinorUnits(it.initialPaid) }
            val totalInitialPaidPaise = initialPaidPaiseMap.values.sum()
            val expensesSumPaise = myExps.sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
            val totalExpensePaise = totalInitialPaidPaise + expensesSumPaise

            // Raw un-netted directed obligations: (debtorId -> creditorId) -> amountPaise
            val rawDirected = LinkedHashMap<Pair<Int, Int>, Long>()
            fun addRawDirected(fromId: Int, toId: Int, paise: Long) {
                if (fromId == toId || paise <= 0L) return
                val key = fromId to toId
                rawDirected[key] = (rawDirected[key] ?: 0L) + paise
            }

            // Legacy initialPaid distribution (exact Long)
            val initialOwedPaiseMap = HashMap<Int, Long>()
            if (totalInitialPaidPaise > 0L && myParts.isNotEmpty()) {
                val weights = myParts.map { max(0L, (it.sharePercent * 100.0).roundToLong()) }
                val wSum = weights.sum()
                val effWeights = if (wSum > 0L) weights else List(myParts.size) { 1L }
                val effSum = effWeights.sum().coerceAtLeast(1L)
                for (payer in myParts) {
                    val initPaise = initialPaidPaiseMap[payer.id] ?: 0L
                    if (initPaise <= 0L) continue
                    var alloc = 0L
                    myParts.forEachIndexed { idx, member ->
                        val share = if (idx == myParts.lastIndex) {
                            (initPaise - alloc).coerceAtLeast(0L)
                        } else {
                            val s = (initPaise * effWeights[idx] + effSum / 2L) / effSum
                            alloc += s
                            s
                        }
                        initialOwedPaiseMap[member.id] = (initialOwedPaiseMap[member.id] ?: 0L) + share
                        if (member.id != payer.id) {
                            addRawDirected(member.id, payer.id, share)
                        }
                    }
                }
            }

            val directPaidByExpensePaise = HashMap<Int, Long>()
            val expensesOwedPaiseMap = HashMap<Int, Long>()

            val expenseDetails = myExps.map { e ->
                val expPaise = MemberExpenseReportEngine.toMinorUnits(e.amount)
                val resolvedPayer = e.paidByParticipantId?.let { partById[it] } ?: selfPart
                val payerId = resolvedPayer?.id
                val paidByIsSelf = resolvedPayer?.isSelf ?: true
                val resolvedPayerName = resolvedPayer?.name ?: "Me"
                val shares = computeExpenseMemberShares(e, myParts)

                if (payerId != null) {
                    directPaidByExpensePaise[payerId] = (directPaidByExpensePaise[payerId] ?: 0L) + expPaise
                }

                val obligations = mutableListOf<ExpenseObligationLine>()
                for (ms in shares) {
                    if (ms.included && ms.amountPaise > 0L) {
                        expensesOwedPaiseMap[ms.participantId] =
                            (expensesOwedPaiseMap[ms.participantId] ?: 0L) + ms.amountPaise
                        if (payerId != null && ms.participantId != payerId) {
                            addRawDirected(ms.participantId, payerId, ms.amountPaise)
                            obligations.add(
                                ExpenseObligationLine(
                                    debtorParticipantId = ms.participantId,
                                    debtorName = ms.participantName,
                                    debtorIsSelf = ms.isSelf,
                                    creditorParticipantId = payerId,
                                    creditorName = resolvedPayerName,
                                    creditorIsSelf = paidByIsSelf,
                                    amountPaise = ms.amountPaise
                                )
                            )
                        }
                    }
                }

                GroupExpenseDetail(
                    entity = e,
                    paidByName = resolvedPayerName,
                    accountName = if (paidByIsSelf && e.affectAccountBalance) e.accountId?.let { acctName[it] } else null,
                    categoryName = e.categoryId?.let { catName[it] },
                    memberShares = shares,
                    paidByIsSelf = paidByIsSelf,
                    resolvedPaidByParticipantId = payerId,
                    amountPaise = expPaise,
                    obligationLines = obligations
                )
            }

            // Apply recorded settlements in exact Long paise
            // settlementFlow[fromId to toId] += paise
            val settlementPaidPaise = HashMap<Int, Long>()
            val settlementReceivedPaise = HashMap<Int, Long>()
            val settledDirected = HashMap<Pair<Int, Int>, Long>()

            val settlementDetails = myStls.map { st ->
                val stPaise = MemberExpenseReportEngine.toMinorUnits(st.amount)
                val fromId: Int?
                val toId: Int?
                when (st.direction) {
                    "peer" -> {
                        fromId = st.participantId
                        toId = st.toParticipantId
                    }
                    "paid" -> {
                        // Self paid st.participantId
                        fromId = selfId
                        toId = st.participantId
                    }
                    else -> {
                        // "received": st.participantId paid Self
                        fromId = st.participantId
                        toId = selfId
                    }
                }
                if (fromId != null && toId != null && fromId != toId && stPaise > 0L) {
                    settlementPaidPaise[fromId] = (settlementPaidPaise[fromId] ?: 0L) + stPaise
                    settlementReceivedPaise[toId] = (settlementReceivedPaise[toId] ?: 0L) + stPaise
                    val key = fromId to toId
                    settledDirected[key] = (settledDirected[key] ?: 0L) + stPaise
                }
                SettlementDetail(
                    entity = st,
                    participantName = partById[st.participantId]?.name ?: "?",
                    accountName = if (st.direction != "peer") st.accountId?.let { acctName[it] } else null,
                    toParticipantName = st.toParticipantId?.let { partById[it]?.name },
                    amountPaise = stPaise
                )
            }

            val participants = myParts.map { p ->
                val owedPaise = (initialOwedPaiseMap[p.id] ?: 0L) + (expensesOwedPaiseMap[p.id] ?: 0L)
                val directPaidPaise = (initialPaidPaiseMap[p.id] ?: 0L) + (directPaidByExpensePaise[p.id] ?: 0L)
                val totalPaidPaise = directPaidPaise + (settlementPaidPaise[p.id] ?: 0L)
                val netPaise = totalPaidPaise - owedPaise - (settlementReceivedPaise[p.id] ?: 0L)

                val includedCount = expenseDetails.count { exp ->
                    exp.memberShares.any { it.participantId == p.id && it.included }
                }
                val excludedCount = expenseDetails.count { exp ->
                    exp.memberShares.any { it.participantId == p.id && !it.included }
                }
                val effectiveSharePct = if (totalExpensePaise > 0L) {
                    MemberExpenseReportEngine.shareBasisPoints(owedPaise, totalExpensePaise) / 100.0
                } else {
                    val shareSum = myParts.sumOf { it.sharePercent }
                    if (shareSum > 0.0) round2((p.sharePercent / shareSum) * 100.0)
                    else round2(100.0 / max(1, myParts.size))
                }

                ParticipantDetail(
                    entity = p,
                    sharePercent = effectiveSharePct,
                    owed = owedPaise / 100.0,
                    paid = totalPaidPaise / 100.0,
                    net = netPaise / 100.0,
                    includedExpenseCount = includedCount,
                    excludedExpenseCount = excludedCount,
                    owedPaise = owedPaise,
                    paidPaise = totalPaidPaise,
                    netPaise = netPaise
                )
            }

            // Raw un-netted pairwise obligations (before mutual pair offsetting)
            val rawPairwiseLines = rawDirected.entries
                .mapNotNull { (pair, rawPaise) ->
                    val (fromId, toId) = pair
                    val alreadySettled = settledDirected[pair] ?: 0L
                    val remaining = (rawPaise - alreadySettled).coerceAtLeast(0L)
                    if (remaining <= 0L) return@mapNotNull null
                    val fromP = partById[fromId] ?: return@mapNotNull null
                    val toP = partById[toId] ?: return@mapNotNull null
                    PairwiseSettlementLine(
                        fromParticipantId = fromId,
                        fromName = fromP.name,
                        fromIsSelf = fromP.isSelf,
                        toParticipantId = toId,
                        toName = toP.name,
                        toIsSelf = toP.isSelf,
                        amountPaise = remaining
                    )
                }
                .sortedWith(
                    compareByDescending<PairwiseSettlementLine> { it.fromIsSelf || it.toIsSelf }
                        .thenByDescending { it.amountPaise }
                )

            // Smart Net / Simplified Pairwise Settlements (exact Long paise)
            val remDebt = HashMap<Int, Long>()
            val remCredit = HashMap<Int, Long>()
            for (p in participants) {
                if (p.netPaise < 0L) remDebt[p.id] = -p.netPaise
                else if (p.netPaise > 0L) remCredit[p.id] = p.netPaise
            }

            val netTransfers = LinkedHashMap<Pair<Int, Int>, Long>()

            // Phase 1: Prioritize direct mutual pair offsets so e.g. "You owe Santu ₹500 net" stays natural
            val allPairs = (rawDirected.keys + settledDirected.keys)
                .map { (a, b) -> if (a < b) a to b else b to a }
                .distinct()
            for ((a, b) in allPairs) {
                val aToB = (rawDirected[a to b] ?: 0L) - (settledDirected[a to b] ?: 0L)
                val bToA = (rawDirected[b to a] ?: 0L) - (settledDirected[b to a] ?: 0L)
                val netAtoB = aToB - bToA
                val (debtor, creditor, directNet) = when {
                    netAtoB > 0L -> Triple(a, b, netAtoB)
                    netAtoB < 0L -> Triple(b, a, -netAtoB)
                    else -> continue
                }
                val dRem = remDebt[debtor] ?: 0L
                val cRem = remCredit[creditor] ?: 0L
                if (dRem > 0L && cRem > 0L) {
                    val amt = minOf(dRem, cRem, directNet)
                    if (amt > 0L) {
                        val key = debtor to creditor
                        netTransfers[key] = (netTransfers[key] ?: 0L) + amt
                        remDebt[debtor] = dRem - amt
                        remCredit[creditor] = cRem - amt
                    }
                }
            }

            // Phase 2: Greedy minimum-transfer clearing for any residual multi-party chains
            while (true) {
                val topDebtor = remDebt.entries.filter { it.value > 0L }.maxByOrNull { it.value } ?: break
                val topCreditor = remCredit.entries.filter { it.value > 0L }.maxByOrNull { it.value } ?: break
                val amt = minOf(topDebtor.value, topCreditor.value)
                if (amt <= 0L) break
                val key = topDebtor.key to topCreditor.key
                netTransfers[key] = (netTransfers[key] ?: 0L) + amt
                remDebt[topDebtor.key] = topDebtor.value - amt
                remCredit[topCreditor.key] = topCreditor.value - amt
            }

            val netPairwiseLines = netTransfers.entries
                .mapNotNull { (pair, amtPaise) ->
                    if (amtPaise <= 0L) return@mapNotNull null
                    val fromP = partById[pair.first] ?: return@mapNotNull null
                    val toP = partById[pair.second] ?: return@mapNotNull null
                    PairwiseSettlementLine(
                        fromParticipantId = pair.first,
                        fromName = fromP.name,
                        fromIsSelf = fromP.isSelf,
                        toParticipantId = pair.second,
                        toName = toP.name,
                        toIsSelf = toP.isSelf,
                        amountPaise = amtPaise
                    )
                }
                .sortedWith(
                    compareByDescending<PairwiseSettlementLine> { it.fromIsSelf || it.toIsSelf }
                        .thenByDescending { it.amountPaise }
                )

            val selfDetail = participants.find { it.isSelf }
            val myNetPaise = selfDetail?.netPaise ?: 0L
            val unsettledPaise = netPairwiseLines.sumOf { it.amountPaise }
            val youGetBackPaise = netPairwiseLines.filter { it.toIsSelf }.sumOf { it.amountPaise }
            val youOwePaise = netPairwiseLines.filter { it.fromIsSelf }.sumOf { it.amountPaise }

            GroupDetail(
                entity = g,
                participants = participants,
                totalExpense = totalExpensePaise / 100.0,
                myNet = myNetPaise / 100.0,
                unsettled = unsettledPaise / 100.0,
                expenses = expenseDetails,
                settlements = settlementDetails,
                totalExpensePaise = totalExpensePaise,
                myNetPaise = myNetPaise,
                unsettledPaise = unsettledPaise,
                youGetBackPaise = youGetBackPaise,
                youOwePaise = youOwePaise,
                netPairwiseSettlements = netPairwiseLines,
                rawPairwiseSettlements = rawPairwiseLines
            )
        }
    }

    fun computePeople(
        people: List<PersonEntity>,
        txs: List<TransactionEntity>,
        debts: List<DebtDetail>
    ): List<PersonRow> {
        return people.map { p ->
            val nameLower = p.name.trim().lowercase()
            val personTxs = txs.filter {
                it.personId == p.id || (it.party != null && it.party.trim().lowercase() == nameLower)
            }
            val personDebts = debts.filter {
                it.personId == p.id || it.partyName.trim().lowercase() == nameLower
            }
            val incPaise = personTxs.filter { it.type == "income" }.sumOf { toPaise(it.amount) }
            val expPaise = personTxs.filter { it.type == "expense" }.sumOf { toPaise(it.amount) }
            val volPaise = personTxs.sumOf { toPaise(it.amount) }
            val recPaise = personDebts.filter { it.kind == "receivable" }.sumOf { toPaise(it.remaining) }
            val payPaise = personDebts.filter { it.kind == "payable" }.sumOf { toPaise(it.remaining) }
            PersonRow(
                entity = p,
                transactionCount = personTxs.size,
                transactionVolume = fromPaise(volPaise),
                totalIncomeFromPerson = fromPaise(incPaise),
                totalExpenseToPerson = fromPaise(expPaise),
                openReceivable = fromPaise(recPaise),
                openPayable = fromPaise(payPaise),
                openDues = fromPaise(recPaise + payPaise)
            )
        }
    }

    fun computeRecurring(
        rows: List<RecurringPaymentEntity>,
        accts: List<AccountEntity>,
        cats: List<CategoryEntity>,
        people: List<PersonEntity>
    ): List<RecurringPaymentDetail> {
        val acctName = accts.associate { it.id to it.name }
        val catName = cats.associate { it.id to it.name }
        val personName = people.associate { it.id to it.name }
        val today = FormatUtils.todayStr()

        return rows.map { p ->
            val delta = FormatUtils.daysBetween(today, p.nextDueDate)
            RecurringPaymentDetail(
                entity = p,
                accountName = p.accountId?.let { acctName[it] },
                categoryName = p.categoryId?.let { catName[it] },
                personName = p.personId?.let { personName[it] },
                daysUntil = delta,
                overdue = delta < 0,
                dueToday = delta == 0,
                remainingInstallments = p.totalInstallments?.let { max(0, it - p.paidInstallments) }
            )
        }
    }

    fun computeTransactions(
        txs: List<TransactionEntity>,
        accts: List<AccountEntity>,
        cats: List<CategoryEntity>,
        people: List<PersonEntity>,
        familyMembers: List<FamilyMemberEntity> = emptyList()
    ): List<TxRow> {
        val acctById = accts.associateBy { it.id }
        val catById = cats.associateBy { it.id }
        val personById = people.associateBy { it.id }
        val memberById = familyMembers.associateBy { it.id }

        return txs.map { t ->
            val cat = t.categoryId?.let { catById[it] }
            val parent = cat?.parentId?.let { catById[it] }
            val beneficiary = t.beneficiaryMemberId?.let { memberById[it] }
            TxRow(
                entity = t,
                accountName = acctById[t.accountId]?.name,
                toAccountName = t.toAccountId?.let { acctById[it]?.name },
                personName = t.personId?.let { personById[it]?.name },
                categoryName = cat?.name,
                categoryColor = cat?.color ?: "#2b5049",
                categoryIcon = cat?.icon ?: "tag",
                parentName = parent?.name,
                beneficiaryMemberName = beneficiary?.name,
                beneficiaryMemberRelationship = beneficiary?.relationship
            )
        }
    }

    fun computeDashboard(
        accts: List<AccountBalance>,
        txs: List<TransactionEntity>,
        txRows: List<TxRow>,
        goals: List<GoalDetail>,
        debts: List<DebtDetail>,
        budgets: List<BudgetDetail>,
        groups: List<GroupDetail>,
        cats: List<CategoryEntity>,
        gexps: List<GroupExpenseEntity> = emptyList(),
        groupParts: List<GroupParticipantEntity> = emptyList(),
        pinnedGoalId: Int? = null
    ): DashboardData {
        val today = FormatUtils.todayStr()
        val monthStart = "${today.take(7)}-01"
        val prevMonthStart = try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance().apply {
                time = sdf.parse(monthStart)!!
                add(Calendar.MONTH, -1)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            monthStart
        }

        val catName = cats.associate { it.id to it.name }
        val catColor = cats.associate { it.id to it.color }
        val parentOf = cats.associate { it.id to it.parentId }
        val selfPartIds = groupParts.filter { it.isSelf }.map { it.id }.toSet()

        val accountGroupExps = gexps.filter { ge ->
            val isPaidBySelf = ge.paidByParticipantId == null ||
                selfPartIds.isEmpty() ||
                selfPartIds.contains(ge.paidByParticipantId)
            isPaidBySelf && ge.affectAccountBalance && ge.accountId != null
        }

        val totalBalancePaise = accts.sumOf { toPaise(it.balance) }
        val todayTx = txs.filter { it.date == today }
        val todayGexps = accountGroupExps.filter { it.date == today }
        val todayIncomePaise = todayTx.filter { it.type == "income" }.sumOf { toPaise(it.amount) }
        val todayExpensePaise = todayTx.filter { it.type == "expense" }.sumOf { toPaise(it.amount) } +
            todayGexps.sumOf { toPaise(it.amount) }

        val monthTx = txs.filter { it.date in monthStart..today }
        val monthGexps = accountGroupExps.filter { it.date in monthStart..today }
        val monthIncomePaise = monthTx.filter { it.type == "income" }.sumOf { toPaise(it.amount) }
        val monthExpensePaise = monthTx.filter { it.type == "expense" }.sumOf { toPaise(it.amount) } +
            monthGexps.sumOf { toPaise(it.amount) }

        val prevTx = txs.filter { it.date >= prevMonthStart && it.date < monthStart }
        val prevGexps = accountGroupExps.filter { it.date >= prevMonthStart && it.date < monthStart }
        val prevExpensePaise = prevTx.filter { it.type == "expense" }.sumOf { toPaise(it.amount) } +
            prevGexps.sumOf { toPaise(it.amount) }
        val prevIncomePaise = prevTx.filter { it.type == "income" }.sumOf { toPaise(it.amount) }

        val trend = (13 downTo 0).map { i ->
            val d = FormatUtils.addDays(today, -i)
            val dayRows = txs.filter { it.date == d }
            val dayGexps = accountGroupExps.filter { it.date == d }
            val dayIncPaise = dayRows.filter { it.type == "income" }.sumOf { toPaise(it.amount) }
            val dayExpPaise = dayRows.filter { it.type == "expense" }.sumOf { toPaise(it.amount) } +
                dayGexps.sumOf { toPaise(it.amount) }
            TrendPoint(
                day = d,
                label = "${d.substring(8, 10)}/${d.substring(5, 7)}",
                income = fromPaise(dayIncPaise),
                expense = fromPaise(dayExpPaise)
            )
        }

        val cashflow = (5 downTo 0).map { i ->
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance().apply {
                time = sdf.parse(monthStart)!!
                add(Calendar.MONTH, -i)
            }
            val key = sdf.format(cal.time).take(7)
            val rows = txs.filter { it.date.take(7) == key }
            val gexpRows = accountGroupExps.filter { it.date.take(7) == key }
            val incPaise = rows.filter { it.type == "income" }.sumOf { toPaise(it.amount) }
            val expPaise = rows.filter { it.type == "expense" }.sumOf { toPaise(it.amount) } +
                gexpRows.sumOf { toPaise(it.amount) }
            CashflowPoint(
                key = key,
                label = "${key.substring(5, 7)}/${key.substring(2, 4)}",
                income = fromPaise(incPaise),
                expense = fromPaise(expPaise),
                savings = fromPaise(incPaise - expPaise)
            )
        }

        val byCatPaise = LinkedHashMap<Int, Long>()
        for (t in monthTx.filter { it.type == "expense" && it.categoryId != null }) {
            var cid: Int? = t.categoryId
            var guard = 0
            while (cid != null && parentOf[cid] != null && guard++ < 5) {
                cid = parentOf[cid]
            }
            if (cid != null) {
                byCatPaise[cid] = (byCatPaise[cid] ?: 0L) + toPaise(t.amount)
            }
        }
        for (ge in monthGexps.filter { it.categoryId != null }) {
            var cid: Int? = ge.categoryId
            var guard = 0
            while (cid != null && parentOf[cid] != null && guard++ < 5) {
                cid = parentOf[cid]
            }
            if (cid != null) {
                byCatPaise[cid] = (byCatPaise[cid] ?: 0L) + toPaise(ge.amount)
            }
        }

        val categorySplit = byCatPaise.entries.map { (id, paise) ->
            CategorySlice(
                id = id,
                name = catName[id] ?: "Other",
                color = catColor[id] ?: "#2b5049",
                value = fromPaise(paise)
            )
        }.sortedByDescending { it.value }

        val receivablePaise = debts.filter { it.kind == "receivable" }.sumOf { toPaise(it.remaining) }
        val payablePaise = debts.filter { it.kind == "payable" }.sumOf { toPaise(it.remaining) }
        val overdue = debts.filter { it.isOverdue }
        val overduePaise = overdue.sumOf { toPaise(it.remaining) }
        val activeGoals = goals.filter { it.status == "active" && !it.isCompleted }
        val achievedGoalCount = goals.count { it.status == "achieved" || it.isCompleted }
        val pausedGoalCount = goals.count { it.status == "paused" && !it.isCompleted }
        val goalTargetPaise = activeGoals.sumOf { toPaise(it.targetAmount) }
        val goalSavedPaise = activeGoals.sumOf { toPaise(it.saved) }
        val clampedGoalProgress = if (goalTargetPaise > 0L) {
            round2(((goalSavedPaise.toDouble() / goalTargetPaise.toDouble()) * 100.0).coerceIn(0.0, 100.0))
        } else 0.0
        val pinnedActiveGoal = pinnedGoalId?.let { pid -> activeGoals.find { it.id == pid } }
        val featuredGoal = pinnedActiveGoal ?: if (activeGoals.size == 1) activeGoals.first() else null
        val pinnedGoalSummary = featuredGoal?.let { g ->
            val gTargetP = toPaise(g.targetAmount)
            val gSavedP = toPaise(g.saved)
            val gProg = if (gTargetP > 0L) {
                round2(((gSavedP.toDouble() / gTargetP.toDouble()) * 100.0).coerceIn(0.0, 100.0))
            } else 0.0
            PinnedGoalSummary(
                id = g.id,
                name = g.name,
                saved = fromPaise(gSavedP),
                target = fromPaise(gTargetP),
                progress = gProg,
                isPinned = pinnedActiveGoal != null
            )
        }

        val activeBudgets = budgets.filter { today in it.startDate..it.endDate }
        val activeByPlan = activeBudgets.groupBy { it.planKey }
        val regularPlans = activeByPlan.filterValues { rows ->
            rows.none { BudgetPlanKeys.isEventBudget(it.entity) }
        }
        val eventPlans = activeByPlan.filterValues { rows ->
            rows.any { BudgetPlanKeys.isEventBudget(it.entity) }
        }
        val showingEventsOnly = regularPlans.isEmpty() && eventPlans.isNotEmpty()
        val ringPlans = if (regularPlans.isNotEmpty()) regularPlans else eventPlans

        // Deduplicate rows sharing the same (planKey, categoryId) using exact Long paise math.
        fun planDeduplicatedPaise(rows: List<BudgetDetail>, valueOf: (BudgetDetail) -> Long): Long {
            val byCategory = mutableMapOf<Int, Long>()
            var uncategorizedPaise = 0L
            rows.forEach { row ->
                val p = valueOf(row)
                val cid = row.categoryId
                if (cid == null) {
                    uncategorizedPaise += p
                } else {
                    val prev = byCategory[cid] ?: Long.MIN_VALUE
                    if (p > prev) byCategory[cid] = p
                }
            }
            return byCategory.values.sum() + uncategorizedPaise
        }

        val budgetTotalPaise = ringPlans.values.sumOf { rows ->
            planDeduplicatedPaise(rows) { toPaise(it.amount) }
        }
        val budgetSpentPaise = ringPlans.values.sumOf { rows ->
            val rowsSpentPaise = planDeduplicatedPaise(rows) { toPaise(it.spent) }
            val unplannedPaise = rows.maxOfOrNull { it.unplannedSpentPaise } ?: 0L
            rowsSpentPaise + unplannedPaise
        }
        val activeEventCount = eventPlans.size
        val overBudgetCount = budgets.count { it.progress > 100.0 || it.items.any { item -> item.planned > 0 && item.actual > item.planned } }
        val splitUnsettledPaise = groups.sumOf { toPaise(it.unsettled) }

        val dayOfMonth = max(1, today.takeLast(2).toIntOrNull() ?: 1)

        return DashboardData(
            today = today,
            accounts = accts,
            totalBalance = fromPaise(totalBalancePaise),
            todayIncome = fromPaise(todayIncomePaise),
            todayExpense = fromPaise(todayExpensePaise),
            todayNet = fromPaise(todayIncomePaise - todayExpensePaise),
            monthIncome = fromPaise(monthIncomePaise),
            monthExpense = fromPaise(monthExpensePaise),
            monthNet = fromPaise(monthIncomePaise - monthExpensePaise),
            prevIncome = fromPaise(prevIncomePaise),
            prevExpense = fromPaise(prevExpensePaise),
            trend = trend,
            cashflow = cashflow,
            categorySplit = categorySplit,
            goals = goals,
            debts = debts,
            budgets = if (activeBudgets.isNotEmpty()) activeBudgets else budgets.take(4),
            allBudgets = budgets,
            groups = groups,
            recent = txRows.take(8),
            summary = DashboardSummary(
                receivable = fromPaise(receivablePaise),
                payable = fromPaise(payablePaise),
                netDebt = fromPaise(receivablePaise - payablePaise),
                overdueCount = overdue.size,
                overdueAmount = fromPaise(overduePaise),
                goalTarget = fromPaise(goalTargetPaise),
                goalSaved = fromPaise(goalSavedPaise),
                goalProgress = clampedGoalProgress,
                budgetTotal = fromPaise(budgetTotalPaise),
                budgetSpent = fromPaise(budgetSpentPaise),
                budgetProgress = if (budgetTotalPaise > 0L) round2((budgetSpentPaise.toDouble() / budgetTotalPaise.toDouble()) * 100.0) else 0.0,
                overBudgetCount = overBudgetCount,
                splitUnsettled = fromPaise(splitUnsettledPaise),
                savingsRate = if (monthIncomePaise > 0L) round2(((monthIncomePaise - monthExpensePaise).toDouble() / monthIncomePaise.toDouble()) * 100.0) else 0.0,
                avgDailyExpense = if (monthExpensePaise > 0L) round2(fromPaise(monthExpensePaise) / dayOfMonth) else 0.0,
                activeGoalCount = activeGoals.size,
                achievedGoalCount = achievedGoalCount,
                pausedGoalCount = pausedGoalCount,
                pinnedGoalSummary = pinnedGoalSummary,
                activeEventCount = activeEventCount,
                budgetShowingEventsOnly = showingEventsOnly
            )
        )
    }
}
