package com.example.viewmodel

import androidx.room.withTransaction
import com.example.data.*
import com.example.domain.AccountBalance
import com.example.domain.ClientProjectEngine
import com.example.domain.ClientRollupSummary
import com.example.domain.DebtDetail
import com.example.domain.DebtPaymentDetail
import com.example.domain.GoalDetail
import com.example.domain.GoalTxnDetail
import com.example.domain.GroupDetail
import com.example.domain.GroupExpenseDetail
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.ProjectFinancialSummary
import com.example.domain.RecurringPaymentDetail
import com.example.domain.SettlementDetail
import com.example.domain.TxRow

/**
 * Typed delete request targets intercepted before deletion so [SmartDeleteAlertDialog]
 * can show exact financial & relational impact before any DB write happens.
 */
sealed class SmartDeleteTarget {
    data class Account(
        val account: AccountBalance,
        val linkedTransactionCount: Int,
        val linkedOtherRefsCount: Int
    ) : SmartDeleteTarget()

    data class Transaction(
        val tx: TxRow
    ) : SmartDeleteTarget()

    data class Goal(
        val goal: GoalDetail,
        val savedPaise: Long
    ) : SmartDeleteTarget()

    data class GoalTxn(
        val goalId: Int,
        val goalName: String,
        val txn: GoalTxnDetail
    ) : SmartDeleteTarget()

    data class Debt(
        val debt: DebtDetail
    ) : SmartDeleteTarget()

    data class DebtPayment(
        val debtId: Int,
        val partyName: String,
        val debtKind: String,
        val payment: DebtPaymentDetail
    ) : SmartDeleteTarget()

    data class SplitGroup(
        val group: GroupDetail
    ) : SmartDeleteTarget()

    data class SplitExpense(
        val groupName: String,
        val expense: GroupExpenseDetail
    ) : SmartDeleteTarget()

    data class SplitSettlement(
        val groupName: String,
        val settlement: SettlementDetail
    ) : SmartDeleteTarget()

    data class Recurring(
        val plan: RecurringPaymentDetail,
        val linkedTransactionCount: Int
    ) : SmartDeleteTarget()

    data class Budget(
        val id: Int,
        val name: String,
        val bucketCount: Int,
        val spentAmount: Double,
        val planKey: String = "",
        val linkedTaggedTxCount: Int = 0
    ) : SmartDeleteTarget()

    data class BudgetGroup(
        val groupName: String,
        val budgetIds: List<Int>,
        val categoryCount: Int,
        val totalSpentAmount: Double,
        val planKey: String,
        val linkedTaggedTxCount: Int = 0
    ) : SmartDeleteTarget()

    data class Note(
        val note: NoteEntity,
        val linkedTransactionCount: Int
    ) : SmartDeleteTarget()

    data class Checklist(
        val id: Int,
        val title: String,
        val itemCount: Int
    ) : SmartDeleteTarget()

    data class ChecklistItem(
        val item: ChecklistItemEntity,
        val checklistTitle: String
    ) : SmartDeleteTarget()

    data class Reminder(
        val reminder: ReminderEntity
    ) : SmartDeleteTarget()

    data class Todo(
        val todo: TodoEntity
    ) : SmartDeleteTarget()

    data class Person(
        val id: Int,
        val name: String,
        val transactionCount: Int,
        val openDues: Double
    ) : SmartDeleteTarget()

    data class Category(
        val id: Int,
        val name: String,
        val kind: String,
        val isMain: Boolean,
        val subCount: Int,
        val linkedCount: Int
    ) : SmartDeleteTarget()

    data class Client(
        val rollup: ClientRollupSummary
    ) : SmartDeleteTarget()

    data class Project(
        val summary: ProjectFinancialSummary
    ) : SmartDeleteTarget()

    data class ProjectPayment(
        val projectTitle: String,
        val payment: ProjectPaymentEntity
    ) : SmartDeleteTarget()

    data class ProjectExpense(
        val projectTitle: String,
        val expense: ProjectExpenseEntity
    ) : SmartDeleteTarget()

    data class ProjectPartner(
        val projectTitle: String,
        val partner: ProjectPartnerEntity
    ) : SmartDeleteTarget()
}

/**
 * Exact pre-delete snapshots captured before executing any delete/close/transfer action
 * so system-wide UNDO can restore every field inside a single [PocketDatabase.withTransaction].
 */
sealed class UndoableDeleteSnapshot {
    abstract val dbName: String
    abstract val label: String

    data class Transaction(
        override val dbName: String,
        override val label: String,
        val entity: TransactionEntity,
        val previousRecurringPlan: RecurringPaymentEntity?
    ) : UndoableDeleteSnapshot()

    data class TransactionCategoryMove(
        override val dbName: String,
        override val label: String,
        val txId: Int,
        val previousCategoryId: Int?
    ) : UndoableDeleteSnapshot()

    data class AccountPermanent(
        override val dbName: String,
        override val label: String,
        val account: AccountEntity,
        val deletedTransactions: List<TransactionEntity>,
        val previousDebts: List<DebtEntity>,
        val previousDebtPayments: List<DebtPaymentEntity>,
        val previousGoalTxns: List<GoalTransactionEntity>,
        val previousGoals: List<GoalEntity>,
        val previousSettlements: List<SettlementEntity>,
        val previousGroupExpenses: List<GroupExpenseEntity>,
        val previousRecurring: List<RecurringPaymentEntity>,
        val previousProjectExpenses: List<ProjectExpenseEntity>
    ) : UndoableDeleteSnapshot()

    data class AccountTransferAndReassign(
        override val dbName: String,
        override val label: String,
        val deletedAccount: AccountEntity,
        val originalTargetAccount: AccountEntity,
        val previousTransactions: List<TransactionEntity>,
        val previousDebts: List<DebtEntity>,
        val previousDebtPayments: List<DebtPaymentEntity>,
        val previousGoalTxns: List<GoalTransactionEntity>,
        val previousGoals: List<GoalEntity>,
        val previousSettlements: List<SettlementEntity>,
        val previousGroupExpenses: List<GroupExpenseEntity>,
        val previousRecurring: List<RecurringPaymentEntity>,
        val previousProjectPayments: List<ProjectPaymentEntity>,
        val previousProjectExpenses: List<ProjectExpenseEntity>
    ) : UndoableDeleteSnapshot()

    data class Goal(
        override val dbName: String,
        override val label: String,
        val goal: GoalEntity,
        val txns: List<GoalTransactionEntity>,
        val createdReturnTxIds: List<Int> = emptyList()
    ) : UndoableDeleteSnapshot()

    data class GoalTxn(
        override val dbName: String,
        override val label: String,
        val txn: GoalTransactionEntity,
        val previousGoal: GoalEntity?
    ) : UndoableDeleteSnapshot()

    data class Debt(
        override val dbName: String,
        override val label: String,
        val debt: DebtEntity,
        val payments: List<DebtPaymentEntity>,
        val smsLogs: List<SmsLogEntity>,
        val previousCounterpartDebt: DebtEntity? = null
    ) : UndoableDeleteSnapshot()

    data class DebtPayment(
        override val dbName: String,
        override val label: String,
        val payment: DebtPaymentEntity,
        val previousDebt: DebtEntity?,
        val previousLinkedDebt: DebtEntity?
    ) : UndoableDeleteSnapshot()

    data class SplitGroup(
        override val dbName: String,
        override val label: String,
        val group: SplitGroupEntity,
        val participants: List<GroupParticipantEntity>,
        val expenses: List<GroupExpenseEntity>,
        val settlements: List<SettlementEntity>
    ) : UndoableDeleteSnapshot()

    data class SplitExpense(
        override val dbName: String,
        override val label: String,
        val expense: GroupExpenseEntity
    ) : UndoableDeleteSnapshot()

    data class SplitSettlement(
        override val dbName: String,
        override val label: String,
        val settlement: SettlementEntity
    ) : UndoableDeleteSnapshot()

    data class Recurring(
        override val dbName: String,
        override val label: String,
        val plan: RecurringPaymentEntity,
        val unlinkedTransactionIds: List<Int>
    ) : UndoableDeleteSnapshot()

    data class Budget(
        override val dbName: String,
        override val label: String,
        val budget: BudgetEntity,
        val items: List<BudgetItemEntity>
    ) : UndoableDeleteSnapshot()

    data class BudgetGroup(
        override val dbName: String,
        override val label: String,
        val budgets: List<BudgetEntity>,
        val items: List<BudgetItemEntity>
    ) : UndoableDeleteSnapshot()

    data class Note(
        override val dbName: String,
        override val label: String,
        val note: NoteEntity,
        val unlinkedTransactionIds: List<Int>
    ) : UndoableDeleteSnapshot()

    data class Checklist(
        override val dbName: String,
        override val label: String,
        val checklist: ChecklistEntity,
        val items: List<ChecklistItemEntity>
    ) : UndoableDeleteSnapshot()

    data class ChecklistItem(
        override val dbName: String,
        override val label: String,
        val item: ChecklistItemEntity
    ) : UndoableDeleteSnapshot()

    data class Reminder(
        override val dbName: String,
        override val label: String,
        val reminder: ReminderEntity,
        val workspaceName: String
    ) : UndoableDeleteSnapshot()

    data class Todo(
        override val dbName: String,
        override val label: String,
        val todo: TodoEntity
    ) : UndoableDeleteSnapshot()

    data class Person(
        override val dbName: String,
        override val label: String,
        val person: PersonEntity
    ) : UndoableDeleteSnapshot()

    data class Category(
        override val dbName: String,
        override val label: String,
        val categories: List<CategoryEntity>,
        val previousTransactions: List<TransactionEntity>,
        val previousRecurring: List<RecurringPaymentEntity>,
        val previousBudgets: List<BudgetEntity>,
        val previousBudgetItems: List<BudgetItemEntity>,
        val previousGroupExpenses: List<GroupExpenseEntity>,
        val previousGoalTxns: List<GoalTransactionEntity>
    ) : UndoableDeleteSnapshot()

    data class Client(
        override val dbName: String,
        override val label: String,
        val client: ClientEntity,
        val projects: List<ClientProjectEntity>,
        val payments: List<ProjectPaymentEntity>,
        val expenses: List<ProjectExpenseEntity>,
        val partners: List<ProjectPartnerEntity>
    ) : UndoableDeleteSnapshot()

    data class Project(
        override val dbName: String,
        override val label: String,
        val project: ClientProjectEntity,
        val payments: List<ProjectPaymentEntity>,
        val expenses: List<ProjectExpenseEntity>,
        val partners: List<ProjectPartnerEntity>
    ) : UndoableDeleteSnapshot()

    data class ProjectPayment(
        override val dbName: String,
        override val label: String,
        val payment: ProjectPaymentEntity
    ) : UndoableDeleteSnapshot()

    data class ProjectExpense(
        override val dbName: String,
        override val label: String,
        val expense: ProjectExpenseEntity
    ) : UndoableDeleteSnapshot()

    data class ProjectPartner(
        override val dbName: String,
        override val label: String,
        val partner: ProjectPartnerEntity
    ) : UndoableDeleteSnapshot()

    data class ExpenseTemplate(
        override val dbName: String,
        override val label: String,
        val template: ExpenseTemplateEntity,
        val items: List<ExpenseTemplateItemEntity>
    ) : UndoableDeleteSnapshot()

    data class BudgetTemplate(
        override val dbName: String,
        override val label: String,
        val template: BudgetTemplateEntity,
        val items: List<BudgetTemplateItemEntity>
    ) : UndoableDeleteSnapshot()

    data class Investment(
        override val dbName: String,
        override val label: String,
        val investment: InvestmentEntity,
        val valuations: List<InvestmentValuationEntity>
    ) : UndoableDeleteSnapshot()
}

data class PendingUndoEvent(
    val eventId: Long = System.nanoTime(),
    val message: String,
    val snapshot: UndoableDeleteSnapshot
)

object UndoRestoreExecutor {
    suspend fun restore(db: PocketDatabase, snapshot: UndoableDeleteSnapshot) {
        val dao = db.pocketDao()
        val cpDao = db.clientProjectDao()
        db.withTransaction {
            when (snapshot) {
                is UndoableDeleteSnapshot.Transaction -> {
                    dao.insertTransaction(snapshot.entity)
                    snapshot.previousRecurringPlan?.let { dao.updateRecurringPayment(it) }
                }

                is UndoableDeleteSnapshot.TransactionCategoryMove -> {
                    dao.getTransactionById(snapshot.txId)?.let { current ->
                        dao.updateTransaction(current.copy(categoryId = snapshot.previousCategoryId))
                    }
                }

                is UndoableDeleteSnapshot.AccountPermanent -> {
                    dao.insertAccount(snapshot.account)
                    if (snapshot.deletedTransactions.isNotEmpty()) {
                        dao.insertTransactions(snapshot.deletedTransactions)
                    }
                    if (snapshot.previousDebts.isNotEmpty()) {
                        dao.insertDebts(snapshot.previousDebts)
                    }
                    if (snapshot.previousDebtPayments.isNotEmpty()) {
                        dao.insertDebtPayments(snapshot.previousDebtPayments)
                    }
                    if (snapshot.previousGoalTxns.isNotEmpty()) {
                        dao.insertGoalTransactions(snapshot.previousGoalTxns)
                    }
                    if (snapshot.previousGoals.isNotEmpty()) {
                        dao.insertGoals(snapshot.previousGoals)
                    }
                    if (snapshot.previousSettlements.isNotEmpty()) {
                        dao.insertSettlements(snapshot.previousSettlements)
                    }
                    if (snapshot.previousGroupExpenses.isNotEmpty()) {
                        dao.insertGroupExpenses(snapshot.previousGroupExpenses)
                    }
                    if (snapshot.previousRecurring.isNotEmpty()) {
                        dao.insertRecurringPayments(snapshot.previousRecurring)
                    }
                    if (snapshot.previousProjectExpenses.isNotEmpty()) {
                        cpDao.insertExpenses(snapshot.previousProjectExpenses)
                    }
                }

                is UndoableDeleteSnapshot.AccountTransferAndReassign -> {
                    dao.insertAccount(snapshot.deletedAccount)
                    dao.updateAccount(snapshot.originalTargetAccount)
                    if (snapshot.previousTransactions.isNotEmpty()) {
                        dao.insertTransactions(snapshot.previousTransactions)
                    }
                    if (snapshot.previousDebts.isNotEmpty()) {
                        dao.insertDebts(snapshot.previousDebts)
                    }
                    if (snapshot.previousDebtPayments.isNotEmpty()) {
                        dao.insertDebtPayments(snapshot.previousDebtPayments)
                    }
                    if (snapshot.previousGoalTxns.isNotEmpty()) {
                        dao.insertGoalTransactions(snapshot.previousGoalTxns)
                    }
                    if (snapshot.previousGoals.isNotEmpty()) {
                        dao.insertGoals(snapshot.previousGoals)
                    }
                    if (snapshot.previousSettlements.isNotEmpty()) {
                        dao.insertSettlements(snapshot.previousSettlements)
                    }
                    if (snapshot.previousGroupExpenses.isNotEmpty()) {
                        dao.insertGroupExpenses(snapshot.previousGroupExpenses)
                    }
                    if (snapshot.previousRecurring.isNotEmpty()) {
                        dao.insertRecurringPayments(snapshot.previousRecurring)
                    }
                    if (snapshot.previousProjectPayments.isNotEmpty()) {
                        cpDao.insertPayments(snapshot.previousProjectPayments)
                    }
                    if (snapshot.previousProjectExpenses.isNotEmpty()) {
                        cpDao.insertExpenses(snapshot.previousProjectExpenses)
                    }
                }

                is UndoableDeleteSnapshot.Goal -> {
                    snapshot.createdReturnTxIds.forEach { txId ->
                        dao.deleteTransaction(txId)
                    }
                    dao.insertGoal(snapshot.goal)
                    if (snapshot.txns.isNotEmpty()) {
                        dao.insertGoalTransactions(snapshot.txns)
                    }
                }

                is UndoableDeleteSnapshot.GoalTxn -> {
                    dao.insertGoalTransaction(snapshot.txn)
                    snapshot.previousGoal?.let { dao.updateGoal(it) }
                }

                is UndoableDeleteSnapshot.Debt -> {
                    dao.insertDebt(snapshot.debt)
                    if (snapshot.payments.isNotEmpty()) {
                        dao.insertDebtPayments(snapshot.payments)
                    }
                    if (snapshot.smsLogs.isNotEmpty()) {
                        dao.insertSmsLogs(snapshot.smsLogs)
                    }
                    snapshot.previousCounterpartDebt?.let { dao.updateDebt(it) }
                }

                is UndoableDeleteSnapshot.DebtPayment -> {
                    dao.insertDebtPayment(snapshot.payment)
                    snapshot.previousDebt?.let { dao.updateDebt(it) }
                    snapshot.previousLinkedDebt?.let { dao.updateDebt(it) }
                }

                is UndoableDeleteSnapshot.SplitGroup -> {
                    dao.insertSplitGroup(snapshot.group)
                    if (snapshot.participants.isNotEmpty()) {
                        dao.insertGroupParticipants(snapshot.participants)
                    }
                    if (snapshot.expenses.isNotEmpty()) {
                        dao.insertGroupExpenses(snapshot.expenses)
                    }
                    if (snapshot.settlements.isNotEmpty()) {
                        dao.insertSettlements(snapshot.settlements)
                    }
                }

                is UndoableDeleteSnapshot.SplitExpense -> {
                    dao.insertGroupExpense(snapshot.expense)
                }

                is UndoableDeleteSnapshot.SplitSettlement -> {
                    dao.insertSettlement(snapshot.settlement)
                }

                is UndoableDeleteSnapshot.Recurring -> {
                    dao.insertRecurring(snapshot.plan)
                    if (snapshot.unlinkedTransactionIds.isNotEmpty()) {
                        snapshot.unlinkedTransactionIds.chunked(400).forEach { chunk ->
                            dao.restoreTransactionRecurringIds(chunk, snapshot.plan.id)
                        }
                    }
                }

                is UndoableDeleteSnapshot.Budget -> {
                    dao.insertBudget(snapshot.budget)
                    if (snapshot.items.isNotEmpty()) {
                        dao.insertBudgetItems(snapshot.items)
                    }
                }

                is UndoableDeleteSnapshot.BudgetGroup -> {
                    if (snapshot.budgets.isNotEmpty()) {
                        dao.insertBudgets(snapshot.budgets)
                    }
                    if (snapshot.items.isNotEmpty()) {
                        dao.insertBudgetItems(snapshot.items)
                    }
                }

                is UndoableDeleteSnapshot.Note -> {
                    dao.insertNote(snapshot.note)
                    if (snapshot.unlinkedTransactionIds.isNotEmpty()) {
                        snapshot.unlinkedTransactionIds.chunked(400).forEach { chunk ->
                            dao.restoreTransactionLinkedNoteIds(chunk, snapshot.note.id)
                        }
                    }
                }

                is UndoableDeleteSnapshot.Checklist -> {
                    dao.insertChecklist(snapshot.checklist)
                    if (snapshot.items.isNotEmpty()) {
                        dao.insertChecklistItems(snapshot.items)
                    }
                }

                is UndoableDeleteSnapshot.ChecklistItem -> {
                    dao.insertChecklistItem(snapshot.item)
                }

                is UndoableDeleteSnapshot.Reminder -> {
                    dao.insertReminder(snapshot.reminder)
                }

                is UndoableDeleteSnapshot.Todo -> {
                    dao.insertTodo(snapshot.todo)
                }

                is UndoableDeleteSnapshot.Person -> {
                    dao.insertPerson(snapshot.person)
                }

                is UndoableDeleteSnapshot.Category -> {
                    if (snapshot.categories.isNotEmpty()) {
                        dao.insertCategories(snapshot.categories)
                    }
                    if (snapshot.previousTransactions.isNotEmpty()) {
                        dao.insertTransactions(snapshot.previousTransactions)
                    }
                    if (snapshot.previousRecurring.isNotEmpty()) {
                        dao.insertRecurringPayments(snapshot.previousRecurring)
                    }
                    if (snapshot.previousBudgets.isNotEmpty()) {
                        dao.insertBudgets(snapshot.previousBudgets)
                    }
                    if (snapshot.previousBudgetItems.isNotEmpty()) {
                        dao.insertBudgetItems(snapshot.previousBudgetItems)
                    }
                    if (snapshot.previousGroupExpenses.isNotEmpty()) {
                        dao.insertGroupExpenses(snapshot.previousGroupExpenses)
                    }
                    if (snapshot.previousGoalTxns.isNotEmpty()) {
                        dao.insertGoalTransactions(snapshot.previousGoalTxns)
                    }
                }

                is UndoableDeleteSnapshot.Client -> {
                    cpDao.insertClient(snapshot.client)
                    if (snapshot.projects.isNotEmpty()) {
                        cpDao.insertProjects(snapshot.projects)
                    }
                    if (snapshot.payments.isNotEmpty()) {
                        cpDao.insertPayments(snapshot.payments)
                    }
                    if (snapshot.expenses.isNotEmpty()) {
                        cpDao.insertExpenses(snapshot.expenses)
                    }
                    if (snapshot.partners.isNotEmpty()) {
                        cpDao.insertPartners(snapshot.partners)
                    }
                }

                is UndoableDeleteSnapshot.Project -> {
                    cpDao.insertProject(snapshot.project)
                    if (snapshot.payments.isNotEmpty()) {
                        cpDao.insertPayments(snapshot.payments)
                    }
                    if (snapshot.expenses.isNotEmpty()) {
                        cpDao.insertExpenses(snapshot.expenses)
                    }
                    if (snapshot.partners.isNotEmpty()) {
                        cpDao.insertPartners(snapshot.partners)
                    }
                }

                is UndoableDeleteSnapshot.ProjectPayment -> {
                    cpDao.insertPayment(snapshot.payment)
                }

                is UndoableDeleteSnapshot.ProjectExpense -> {
                    cpDao.insertExpense(snapshot.expense)
                }

                is UndoableDeleteSnapshot.ProjectPartner -> {
                    cpDao.insertPartner(snapshot.partner)
                }

                is UndoableDeleteSnapshot.ExpenseTemplate -> {
                    val tplDao = db.templateAndInvestmentDao()
                    tplDao.insertExpenseTemplate(snapshot.template)
                    if (snapshot.items.isNotEmpty()) {
                        tplDao.insertExpenseTemplateItems(snapshot.items)
                    }
                }

                is UndoableDeleteSnapshot.BudgetTemplate -> {
                    val tplDao = db.templateAndInvestmentDao()
                    tplDao.insertBudgetTemplate(snapshot.template)
                    if (snapshot.items.isNotEmpty()) {
                        tplDao.insertBudgetTemplateItems(snapshot.items)
                    }
                }

                is UndoableDeleteSnapshot.Investment -> {
                    val tplDao = db.templateAndInvestmentDao()
                    tplDao.insertInvestment(snapshot.investment)
                    if (snapshot.valuations.isNotEmpty()) {
                        tplDao.insertInvestmentValuations(snapshot.valuations)
                    }
                }
            }
        }
    }

    /** Exact minor-unit formatting helper for Smart Delete impact messages. */
    fun formatPaise(paise: Long): String = MemberExpenseReportEngine.formatMinorUnits(paise)
}
