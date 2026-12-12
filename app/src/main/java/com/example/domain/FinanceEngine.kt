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
    val parentName: String?
) {
    val id: Int get() = entity.id
    val type: String get() = entity.type
    val amount: Double get() = entity.amount
    val accountId: Int get() = entity.accountId
    val toAccountId: Int? get() = entity.toAccountId
    val categoryId: Int? get() = entity.categoryId
    val personId: Int? get() = entity.personId
    val party: String? get() = entity.party
    val note: String? get() = entity.note
    val date: String get() = entity.date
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
    val accountName: String? = null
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
    val txCount: Int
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
    val amount: Double
)

data class ParticipantDetail(
    val entity: GroupParticipantEntity,
    val sharePercent: Double,
    val owed: Double,
    val paid: Double,
    val net: Double, // positive = will receive, negative = must pay
    val includedExpenseCount: Int = 0,
    val excludedExpenseCount: Int = 0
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
    val memberShares: List<ExpenseMemberShare> = emptyList()
) {
    val id: Int get() = entity.id
    val title: String get() = entity.title
    val amount: Double get() = entity.amount
    val date: String get() = entity.date
    val note: String? get() = entity.note
    val splitMode: String get() = entity.splitMode
    val splitSharesJson: String? get() = entity.splitSharesJson
}

data class SettlementDetail(
    val entity: SettlementEntity,
    val participantName: String,
    val accountName: String?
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
    val unsettled: Double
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
    val avgDailyExpense: Double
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

    fun computeChecklists(
        checklists: List<ChecklistEntity>,
        items: List<ChecklistItemEntity>
    ): List<ChecklistDetail> {
        return checklists.map { cl ->
            val mine = items.filter { it.checklistId == cl.id }
            val total = mine.size
            val checked = mine.count { it.isChecked }
            val progress = if (total > 0) round2((checked.toDouble() / total) * 100.0) else 0.0
            val totalCost = round2(mine.sumOf { it.estimatedCost })
            val checkedCost = round2(mine.filter { it.isChecked }.sumOf { it.estimatedCost })
            ChecklistDetail(
                entity = cl,
                items = mine,
                totalCount = total,
                checkedCount = checked,
                progress = progress,
                totalEstimatedCost = totalCost,
                checkedCost = checkedCost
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
        gexps: List<GroupExpenseEntity>
    ): List<AccountBalance> {
        val today = FormatUtils.todayStr()
        val monthStart = "${today.take(7)}-01"

        class MutableBal(
            val entity: AccountEntity,
            var balance: Double,
            var monthIn: Double = 0.0,
            var monthOut: Double = 0.0
        )

        val map = LinkedHashMap<Int, MutableBal>()
        for (a in accts) {
            map[a.id] = MutableBal(a, a.openingBalance)
        }

        fun add(id: Int?, amt: Double, monthAmt: Double = 0.0) {
            if (id == null) return
            val row = map[id] ?: return
            row.balance += amt
            if (monthAmt > 0) row.monthIn += monthAmt
            if (monthAmt < 0) row.monthOut += -monthAmt
        }

        for (t in txs) {
            val inMonth = if (t.date in monthStart..today) t.amount else 0.0
            when (t.type) {
                "income" -> add(t.accountId, t.amount, inMonth)
                "expense" -> add(t.accountId, -t.amount, -inMonth)
                else -> {
                    add(t.accountId, -t.amount)
                    add(t.toAccountId, t.amount)
                }
            }
        }

        for (g in goalTxns) {
            if (g.type == "deposit") add(g.fromAccountId, -g.amount)
            if (g.type == "withdraw") add(g.toAccountId, g.amount)
        }

        for (d in debts) {
            if (d.affectAccountBalance && d.accountId != null) {
                add(d.accountId, if (d.kind == "receivable") -d.amount else d.amount)
            }
        }

        val debtKind = debts.associate { it.id to it.kind }
        for (p in debtPays) {
            val kind = debtKind[p.debtId]
            add(p.accountId, if (kind == "receivable") p.amount else -p.amount)
        }

        for (st in stls) {
            add(st.accountId, if (st.direction == "received") st.amount else -st.amount)
        }

        for (ge in gexps) {
            val inMonth = if (ge.date in monthStart..today) ge.amount else 0.0
            add(ge.accountId, -ge.amount, -inMonth)
        }

        return map.values.map {
            AccountBalance(
                entity = it.entity,
                balance = round2(it.balance),
                monthIn = round2(it.monthIn),
                monthOut = round2(it.monthOut)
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
            val deposited = mine.filter { it.type == "deposit" }.sumOf { it.amount }
            val withdrawn = mine.filter { it.type == "withdraw" }.sumOf { it.amount }
            val spent = mine.filter { it.type == "spend" }.sumOf { it.amount }
            val saved = round2(deposited - withdrawn - spent)
            val remaining = max(0.0, round2(g.targetAmount - saved))
            val progress = if (g.targetAmount > 0) min(100.0, (saved / g.targetAmount) * 100.0) else 0.0
            val daysLeft = g.deadline?.takeIf { it.isNotBlank() }?.let { FormatUtils.daysBetween(today, it) }
            val perDayNeeded = if (daysLeft != null && daysLeft > 0) round2(remaining / daysLeft) else remaining

            GoalDetail(
                entity = g,
                saved = saved,
                deposited = round2(deposited),
                withdrawn = round2(withdrawn),
                spent = round2(spent),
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
        val today = FormatUtils.todayStr()

        return debts.map { d ->
            val mine = pays.filter { it.debtId == d.id }
            val paid = round2(mine.sumOf { it.amount })
            val remaining = round2(max(0.0, d.amount - paid))
            val daysLeft = d.dueDate?.takeIf { it.isNotBlank() }?.let { FormatUtils.daysBetween(today, it) }

            DebtDetail(
                entity = d,
                paid = paid,
                remaining = remaining,
                progress = if (d.amount > 0) round2(min(100.0, (paid / d.amount) * 100.0)) else 0.0,
                daysLeft = daysLeft,
                isOverdue = daysLeft != null && daysLeft < 0 && remaining > 0.0,
                payments = mine.map { p ->
                    DebtPaymentDetail(
                        entity = p,
                        account = p.accountId?.let { acctName[it] }
                    )
                },
                messages = logs.filter { it.debtId == d.id }.reversed(),
                accountName = d.accountId?.let { acctName[it] }
            )
        }
    }

    fun computeBudgets(
        budgets: List<BudgetEntity>,
        items: List<BudgetItemEntity>,
        txs: List<TransactionEntity>,
        cats: List<CategoryEntity>,
        gexps: List<GroupExpenseEntity> = emptyList()
    ): List<BudgetDetail> {
        val catById = cats.associateBy { it.id }
        val expenseTxs = txs.filter { it.type == "expense" }
        val accountGroupExps = gexps.filter { it.accountId != null }

        return budgets.map { b ->
            val mine = items.filter { it.budgetId == b.id }
            val bucketIds = mutableSetOf<Int>()
            if (b.categoryId != null) {
                bucketIds.add(b.categoryId)
                cats.filter { it.parentId == b.categoryId }.forEach { bucketIds.add(it.id) }
            }
            mine.forEach { i -> i.subCategoryId?.let { bucketIds.add(it) } }

            val inRange = expenseTxs.filter { it.date in b.startDate..b.endDate }
            val relevant = inRange.filter {
                if (bucketIds.isEmpty()) true else (it.categoryId != null && bucketIds.contains(it.categoryId))
            }

            val gexpsInRange = accountGroupExps.filter { it.date in b.startDate..b.endDate }
            val relevantGexps = gexpsInRange.filter {
                if (bucketIds.isEmpty()) true else (it.categoryId != null && bucketIds.contains(it.categoryId))
            }

            val spentTotal = round2(relevant.sumOf { it.amount } + relevantGexps.sumOf { it.amount })

            val detailItems = mine.map { i ->
                val txActual = inRange.filter { it.categoryId == i.subCategoryId }.sumOf { it.amount }
                val gexpActual = gexpsInRange.filter { it.categoryId == i.subCategoryId }.sumOf { it.amount }
                val actual = round2(txActual + gexpActual)
                val subCat = i.subCategoryId?.let { catById[it] }
                BudgetItemDetail(
                    entity = i,
                    actual = actual,
                    progress = if (i.planned > 0) round2(min(999.0, (actual / i.planned) * 100.0)) else 0.0,
                    color = subCat?.color ?: "#12866a",
                    icon = subCat?.icon ?: "tag"
                )
            }

            val totalPlanned = round2(if (detailItems.isNotEmpty()) detailItems.sumOf { it.planned } else b.amount)
            BudgetDetail(
                entity = b,
                categoryName = b.categoryId?.let { catById[it]?.name },
                spent = spentTotal,
                remaining = round2(b.amount - spentTotal),
                progress = if (b.amount > 0) round2(min(999.0, (spentTotal / b.amount) * 100.0)) else 0.0,
                totalPlanned = totalPlanned,
                items = detailItems,
                txCount = relevant.size + relevantGexps.size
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
        val parsed = parseExpenseSplitConfig(expense.splitSharesJson)

        // Legacy fallback when no per-expense split config exists
        if (parsed.isEmpty()) {
            val shareSum = round2(participants.sumOf { it.sharePercent })
            var allocated = 0.0
            return participants.mapIndexed { idx, p ->
                val ratio = if (shareSum > 0.0) p.sharePercent / shareSum else 1.0 / participants.size
                val pct = round2(ratio * 100.0)
                val amt = if (idx == participants.lastIndex) {
                    round2(expense.amount - allocated)
                } else {
                    val raw = round2(expense.amount * ratio)
                    allocated = round2(allocated + raw)
                    raw
                }
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = true,
                    percent = pct,
                    amount = amt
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
                    amount = 0.0
                )
            }
        }

        val isPercentageMode = expense.splitMode == "percentage"
        val rawPctSum = if (isPercentageMode) {
            includedParts.sumOf { p -> max(0.0, parsed[p.id]?.percent ?: 0.0) }
        } else {
            0.0
        }
        val usePercentage = isPercentageMode && rawPctSum > 0.0001

        val shareMap = LinkedHashMap<Int, Pair<Double, Double>>() // id -> (percent, amount)
        var allocated = 0.0
        includedParts.forEachIndexed { idx, p ->
            val ratio = if (usePercentage) {
                max(0.0, parsed[p.id]?.percent ?: 0.0) / rawPctSum
            } else {
                1.0 / includedParts.size
            }
            val pct = if (usePercentage) {
                round2(max(0.0, parsed[p.id]?.percent ?: 0.0))
            } else {
                round2(ratio * 100.0)
            }
            val amt = if (idx == includedParts.lastIndex) {
                round2(expense.amount - allocated)
            } else {
                val raw = round2(expense.amount * ratio)
                allocated = round2(allocated + raw)
                raw
            }
            shareMap[p.id] = pct to amt
        }

        return participants.map { p ->
            val pair = shareMap[p.id]
            if (pair != null) {
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = true,
                    percent = pair.first,
                    amount = pair.second
                )
            } else {
                ExpenseMemberShare(
                    participantId = p.id,
                    participantName = p.name,
                    included = false,
                    percent = 0.0,
                    amount = 0.0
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
            val totalInitialPaid = myParts.sumOf { it.initialPaid }
            val totalExpense = round2(totalInitialPaid + myExps.sumOf { it.amount })
            val shareSum = round2(myParts.sumOf { it.sharePercent })

            val expenseDetails = myExps.map { e ->
                GroupExpenseDetail(
                    entity = e,
                    paidByName = myParts.find { it.id == e.paidByParticipantId }?.name,
                    accountName = e.accountId?.let { acctName[it] },
                    categoryName = e.categoryId?.let { catName[it] },
                    memberShares = computeExpenseMemberShares(e, myParts)
                )
            }

            val participants = myParts.map { p ->
                val legacyShare = if (shareSum > 0) p.sharePercent / shareSum else 1.0 / max(1, myParts.size)
                val initialOwed = round2(totalInitialPaid * legacyShare)
                val expensesOwed = round2(
                    expenseDetails.sumOf { exp ->
                        exp.memberShares.find { it.participantId == p.id }?.amount ?: 0.0
                    }
                )
                val owed = round2(initialOwed + expensesOwed)
                val includedCount = expenseDetails.count { exp ->
                    exp.memberShares.any { it.participantId == p.id && it.included }
                }
                val excludedCount = expenseDetails.count { exp ->
                    exp.memberShares.any { it.participantId == p.id && !it.included }
                }
                val effectiveSharePct = if (totalExpense > 0.0) {
                    round2((owed / totalExpense) * 100.0)
                } else {
                    round2(legacyShare * 100.0)
                }
                val directPaid = round2(p.initialPaid + myExps.filter { it.paidByParticipantId == p.id }.sumOf { it.amount })
                val settledReceived = round2(myStls.filter { it.participantId == p.id && it.direction == "received" }.sumOf { it.amount })
                val settledPaid = round2(myStls.filter { it.participantId == p.id && it.direction == "paid" }.sumOf { it.amount })
                val selfReceivedFromOthers = if (p.isSelf) {
                    round2(myStls.filter { it.participantId != p.id && it.direction == "received" }.sumOf { it.amount })
                } else 0.0
                val selfPaidToOthers = if (p.isSelf) {
                    round2(myStls.filter { it.participantId != p.id && it.direction == "paid" }.sumOf { it.amount })
                } else 0.0
                val paid = round2(directPaid + settledReceived + selfPaidToOthers)
                val net = round2(paid - owed - settledPaid - selfReceivedFromOthers)
                ParticipantDetail(
                    entity = p,
                    sharePercent = effectiveSharePct,
                    owed = owed,
                    paid = paid,
                    net = net,
                    includedExpenseCount = includedCount,
                    excludedExpenseCount = excludedCount
                )
            }

            val self = participants.find { it.isSelf }
            val unsettled = round2(participants.filter { it.net < 0 }.sumOf { -it.net })

            GroupDetail(
                entity = g,
                participants = participants,
                totalExpense = totalExpense,
                myNet = self?.net ?: 0.0,
                unsettled = unsettled,
                expenses = expenseDetails,
                settlements = myStls.map { x ->
                    SettlementDetail(
                        entity = x,
                        participantName = myParts.find { it.id == x.participantId }?.name ?: "?",
                        accountName = x.accountId?.let { acctName[it] }
                    )
                }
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
            val inc = round2(personTxs.filter { it.type == "income" }.sumOf { it.amount })
            val exp = round2(personTxs.filter { it.type == "expense" }.sumOf { it.amount })
            val rec = round2(personDebts.filter { it.kind == "receivable" }.sumOf { it.remaining })
            val pay = round2(personDebts.filter { it.kind == "payable" }.sumOf { it.remaining })
            PersonRow(
                entity = p,
                transactionCount = personTxs.size,
                transactionVolume = round2(personTxs.sumOf { it.amount }),
                totalIncomeFromPerson = inc,
                totalExpenseToPerson = exp,
                openReceivable = rec,
                openPayable = pay,
                openDues = round2(rec + pay)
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
        people: List<PersonEntity>
    ): List<TxRow> {
        val acctById = accts.associateBy { it.id }
        val catById = cats.associateBy { it.id }
        val personById = people.associateBy { it.id }

        return txs.map { t ->
            val cat = t.categoryId?.let { catById[it] }
            val parent = cat?.parentId?.let { catById[it] }
            TxRow(
                entity = t,
                accountName = acctById[t.accountId]?.name,
                toAccountName = t.toAccountId?.let { acctById[it]?.name },
                personName = t.personId?.let { personById[it]?.name },
                categoryName = cat?.name,
                categoryColor = cat?.color ?: "#2b5049",
                categoryIcon = cat?.icon ?: "tag",
                parentName = parent?.name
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
        gexps: List<GroupExpenseEntity> = emptyList()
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

        val accountGroupExps = gexps.filter { it.accountId != null }

        val totalBalance = round2(accts.sumOf { it.balance })
        val todayTx = txs.filter { it.date == today }
        val todayGexps = accountGroupExps.filter { it.date == today }
        val todayIncome = round2(todayTx.filter { it.type == "income" }.sumOf { it.amount })
        val todayExpense = round2(todayTx.filter { it.type == "expense" }.sumOf { it.amount } + todayGexps.sumOf { it.amount })

        val monthTx = txs.filter { it.date in monthStart..today }
        val monthGexps = accountGroupExps.filter { it.date in monthStart..today }
        val monthIncome = round2(monthTx.filter { it.type == "income" }.sumOf { it.amount })
        val monthExpense = round2(monthTx.filter { it.type == "expense" }.sumOf { it.amount } + monthGexps.sumOf { it.amount })

        val prevTx = txs.filter { it.date >= prevMonthStart && it.date < monthStart }
        val prevGexps = accountGroupExps.filter { it.date >= prevMonthStart && it.date < monthStart }
        val prevExpense = round2(prevTx.filter { it.type == "expense" }.sumOf { it.amount } + prevGexps.sumOf { it.amount })
        val prevIncome = round2(prevTx.filter { it.type == "income" }.sumOf { it.amount })

        val trend = (13 downTo 0).map { i ->
            val d = FormatUtils.addDays(today, -i)
            val dayRows = txs.filter { it.date == d }
            val dayGexps = accountGroupExps.filter { it.date == d }
            TrendPoint(
                day = d,
                label = "${d.substring(8, 10)}/${d.substring(5, 7)}",
                income = round2(dayRows.filter { it.type == "income" }.sumOf { it.amount }),
                expense = round2(dayRows.filter { it.type == "expense" }.sumOf { it.amount } + dayGexps.sumOf { it.amount })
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
            val inc = round2(rows.filter { it.type == "income" }.sumOf { it.amount })
            val exp = round2(rows.filter { it.type == "expense" }.sumOf { it.amount } + gexpRows.sumOf { it.amount })
            CashflowPoint(
                key = key,
                label = "${key.substring(5, 7)}/${key.substring(2, 4)}",
                income = inc,
                expense = exp,
                savings = round2(inc - exp)
            )
        }

        val byCat = LinkedHashMap<Int, Double>()
        for (t in monthTx.filter { it.type == "expense" && it.categoryId != null }) {
            var cid: Int? = t.categoryId
            var guard = 0
            while (cid != null && parentOf[cid] != null && guard++ < 5) {
                cid = parentOf[cid]
            }
            if (cid != null) {
                byCat[cid] = round2((byCat[cid] ?: 0.0) + t.amount)
            }
        }
        for (ge in monthGexps.filter { it.categoryId != null }) {
            var cid: Int? = ge.categoryId
            var guard = 0
            while (cid != null && parentOf[cid] != null && guard++ < 5) {
                cid = parentOf[cid]
            }
            if (cid != null) {
                byCat[cid] = round2((byCat[cid] ?: 0.0) + ge.amount)
            }
        }

        val categorySplit = byCat.entries.map { (id, value) ->
            CategorySlice(
                id = id,
                name = catName[id] ?: "Other",
                color = catColor[id] ?: "#2b5049",
                value = value
            )
        }.sortedByDescending { it.value }

        val receivable = round2(debts.filter { it.kind == "receivable" }.sumOf { it.remaining })
        val payable = round2(debts.filter { it.kind == "payable" }.sumOf { it.remaining })
        val overdue = debts.filter { it.isOverdue }
        val goalTarget = round2(goals.sumOf { it.targetAmount })
        val goalSaved = round2(goals.sumOf { it.saved })

        val activeBudgets = budgets.filter { today in it.startDate..it.endDate }
        val budgetTotal = round2(activeBudgets.sumOf { it.amount })
        val budgetSpent = round2(activeBudgets.sumOf { it.spent })
        val overBudgetCount = budgets.count { it.progress > 100.0 || it.items.any { item -> item.planned > 0 && item.actual > item.planned } }

        val dayOfMonth = max(1, today.takeLast(2).toIntOrNull() ?: 1)

        return DashboardData(
            today = today,
            accounts = accts,
            totalBalance = totalBalance,
            todayIncome = todayIncome,
            todayExpense = todayExpense,
            todayNet = round2(todayIncome - todayExpense),
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            monthNet = round2(monthIncome - monthExpense),
            prevIncome = prevIncome,
            prevExpense = prevExpense,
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
                receivable = receivable,
                payable = payable,
                netDebt = round2(receivable - payable),
                overdueCount = overdue.size,
                overdueAmount = round2(overdue.sumOf { it.remaining }),
                goalTarget = goalTarget,
                goalSaved = goalSaved,
                goalProgress = if (goalTarget > 0) round2((goalSaved / goalTarget) * 100.0) else 0.0,
                budgetTotal = budgetTotal,
                budgetSpent = budgetSpent,
                budgetProgress = if (budgetTotal > 0) round2((budgetSpent / budgetTotal) * 100.0) else 0.0,
                overBudgetCount = overBudgetCount,
                splitUnsettled = round2(groups.sumOf { it.unsettled }),
                savingsRate = if (monthIncome > 0) round2(((monthIncome - monthExpense) / monthIncome) * 100.0) else 0.0,
                avgDailyExpense = if (monthExpense > 0) round2(monthExpense / dayOfMonth) else 0.0
            )
        )
    }
}
