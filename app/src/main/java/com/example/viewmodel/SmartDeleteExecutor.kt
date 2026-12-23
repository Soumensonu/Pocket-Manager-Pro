package com.example.viewmodel

import androidx.room.withTransaction
import com.example.data.*
import com.example.domain.AccountBalance
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine

/**
 * Pure persistence & impact-inspection executor for Smart Pre-Delete alerts and
 * System-Wide UNDO snapshots. Kept separate from [PocketManagerViewModel] to
 * preserve modularity and keep the ViewModel file size manageable.
 */
object SmartDeleteExecutor {

    private fun toPaise(amount: Double): Long = MemberExpenseReportEngine.toMinorUnits(amount)

    suspend fun buildAccountTarget(
        db: PocketDatabase,
        account: AccountBalance
    ): SmartDeleteTarget.Account {
        val dao = db.pocketDao()
        val cpDao = db.clientProjectDao()
        val txCount = dao.getTransactionsByAccount(account.id).size
        val debtCount = dao.getDebtsList().count { it.accountId == account.id }
        val debtPayCount = dao.getDebtPaymentsList().count { it.accountId == account.id }
        val goalTxnCount = dao.getGoalTransactionsList().count {
            it.fromAccountId == account.id || it.toAccountId == account.id
        }
        val recCount = dao.getRecurringPaymentsList().count { it.accountId == account.id }
        val grpExpCount = dao.getGroupExpensesList().count { it.accountId == account.id }
        val stlCount = dao.getSettlementsList().count { it.accountId == account.id }
        val projPayCount = cpDao.getPaymentsByAccount(account.id).size
        val projExpCount = cpDao.getExpensesByAccount(account.id).size
        val otherRefs = debtCount + debtPayCount + goalTxnCount + recCount + grpExpCount + stlCount + projPayCount + projExpCount
        return SmartDeleteTarget.Account(
            account = account,
            linkedTransactionCount = txCount,
            linkedOtherRefsCount = otherRefs
        )
    }

    suspend fun buildRecurringTarget(
        db: PocketDatabase,
        plan: com.example.domain.RecurringPaymentDetail
    ): SmartDeleteTarget.Recurring {
        val linkedCount = db.pocketDao().getTransactionsByRecurringId(plan.id).size
        return SmartDeleteTarget.Recurring(
            plan = plan,
            linkedTransactionCount = linkedCount
        )
    }

    suspend fun buildNoteTarget(
        db: PocketDatabase,
        note: NoteEntity
    ): SmartDeleteTarget.Note {
        val linkedCount = db.pocketDao().getTransactionsByLinkedNoteId(note.id).size
        return SmartDeleteTarget.Note(
            note = note,
            linkedTransactionCount = linkedCount
        )
    }

    suspend fun buildPersonTarget(
        db: PocketDatabase,
        person: com.example.domain.PersonRow,
        openDues: Double
    ): SmartDeleteTarget.Person {
        val txCount = db.pocketDao().getTransactionsList().count { it.personId == person.id }
        return SmartDeleteTarget.Person(
            id = person.id,
            name = person.name,
            transactionCount = txCount,
            openDues = openDues
        )
    }

    suspend fun buildCategoryTarget(
        db: PocketDatabase,
        catId: Int
    ): SmartDeleteTarget.Category? {
        val dao = db.pocketDao()
        val all = dao.getCategoriesList()
        val cat = all.find { it.id == catId } ?: return null
        val children = if (cat.parentId == null) all.filter { it.parentId == catId } else emptyList()
        val ids = (listOf(cat.id) + children.map { it.id }).toSet()
        val txCount = dao.getTransactionsList().count { it.categoryId in ids }
        val recCount = dao.getRecurringPaymentsList().count { it.categoryId in ids }
        val budCount = dao.getBudgetsList().count { it.categoryId in ids }
        val budItemCount = dao.getBudgetItemsList().count { it.subCategoryId in ids }
        val grpCount = dao.getGroupExpensesList().count { it.categoryId in ids }
        val goalTxnCount = dao.getGoalTransactionsList().count { it.categoryId in ids }
        return SmartDeleteTarget.Category(
            id = cat.id,
            name = cat.name,
            kind = cat.kind,
            isMain = cat.parentId == null,
            subCount = children.size,
            linkedCount = txCount + recCount + budCount + budItemCount + grpCount + goalTxnCount
        )
    }

    suspend fun executeAccountPermanentDelete(
        db: PocketDatabase,
        dbName: String,
        accountId: Int
    ): UndoableDeleteSnapshot.AccountPermanent? {
        val dao = db.pocketDao()
        val cpDao = db.clientProjectDao()
        return db.withTransaction {
            val acc = dao.getAccountById(accountId) ?: return@withTransaction null
            val txs = dao.getTransactionsByAccount(accountId)
            val debts = dao.getDebtsList().filter { it.accountId == accountId }
            val debtPays = dao.getDebtPaymentsList().filter { it.accountId == accountId }
            val goalTxns = dao.getGoalTransactionsList().filter {
                it.fromAccountId == accountId || it.toAccountId == accountId
            }
            val goals = dao.getGoalsList().filter { it.accountId == accountId }
            val settlements = dao.getSettlementsList().filter { it.accountId == accountId }
            val groupExpenses = dao.getGroupExpensesList().filter { it.accountId == accountId }
            val recurring = dao.getRecurringPaymentsList().filter { it.accountId == accountId }
            val projExpenses = cpDao.getExpensesByAccount(accountId)

            dao.deleteTransactionsByAccount(accountId)
            dao.clearDebtAccountRefs(accountId)
            dao.clearDebtPaymentAccountRefs(accountId)
            dao.clearGoalTxnFromAccountRefs(accountId)
            dao.clearGoalTxnToAccountRefs(accountId)
            dao.clearGoalAccountRefs(accountId)
            dao.clearSettlementAccountRefs(accountId)
            dao.clearGroupExpenseAccountRefs(accountId)
            dao.clearRecurringAccountRefs(accountId)
            cpDao.clearExpensesAccountRefs(accountId)
            dao.deleteAccount(accountId)

            UndoableDeleteSnapshot.AccountPermanent(
                dbName = dbName,
                label = "Account \"${acc.name}\"",
                account = acc,
                deletedTransactions = txs,
                previousDebts = debts,
                previousDebtPayments = debtPays,
                previousGoalTxns = goalTxns,
                previousGoals = goals,
                previousSettlements = settlements,
                previousGroupExpenses = groupExpenses,
                previousRecurring = recurring,
                previousProjectExpenses = projExpenses
            )
        }
    }

    suspend fun executeAccountTransferAndReassign(
        db: PocketDatabase,
        dbName: String,
        oldAccountId: Int,
        targetAccountId: Int
    ): UndoableDeleteSnapshot.AccountTransferAndReassign? {
        if (oldAccountId == targetAccountId) return null
        val dao = db.pocketDao()
        val cpDao = db.clientProjectDao()
        return db.withTransaction {
            val oldAcc = dao.getAccountById(oldAccountId) ?: return@withTransaction null
            val targetAcc = dao.getAccountById(targetAccountId) ?: return@withTransaction null

            val txs = dao.getTransactionsByAccount(oldAccountId)
            val debts = dao.getDebtsList().filter { it.accountId == oldAccountId }
            val debtPays = dao.getDebtPaymentsList().filter { it.accountId == oldAccountId }
            val goalTxns = dao.getGoalTransactionsList().filter {
                it.fromAccountId == oldAccountId || it.toAccountId == oldAccountId
            }
            val goals = dao.getGoalsList().filter { it.accountId == oldAccountId }
            val settlements = dao.getSettlementsList().filter { it.accountId == oldAccountId }
            val groupExpenses = dao.getGroupExpensesList().filter { it.accountId == oldAccountId }
            val recurring = dao.getRecurringPaymentsList().filter { it.accountId == oldAccountId }
            val projPayments = cpDao.getPaymentsByAccount(oldAccountId)
            val projExpenses = cpDao.getExpensesByAccount(oldAccountId)

            val combinedOpeningPaise = toPaise(targetAcc.openingBalance) + toPaise(oldAcc.openingBalance)
            dao.updateAccount(targetAcc.copy(openingBalance = combinedOpeningPaise / 100.0))

            dao.repointTransactionFromAccount(oldAccountId, targetAccountId)
            dao.repointTransactionToAccount(oldAccountId, targetAccountId)
            dao.repointDebtAccount(oldAccountId, targetAccountId)
            dao.repointDebtPaymentAccount(oldAccountId, targetAccountId)
            dao.repointGoalFromAccount(oldAccountId, targetAccountId)
            dao.repointGoalToAccount(oldAccountId, targetAccountId)
            dao.repointGoalAccount(oldAccountId, targetAccountId)
            dao.repointSettlementAccount(oldAccountId, targetAccountId)
            dao.repointGroupExpenseAccount(oldAccountId, targetAccountId)
            dao.repointRecurringAccount(oldAccountId, targetAccountId)
            cpDao.repointPaymentsAccount(oldAccountId, targetAccountId)
            cpDao.repointExpensesAccount(oldAccountId, targetAccountId)
            dao.deleteAccount(oldAccountId)

            UndoableDeleteSnapshot.AccountTransferAndReassign(
                dbName = dbName,
                label = "Account \"${oldAcc.name}\" → \"${targetAcc.name}\"",
                deletedAccount = oldAcc,
                originalTargetAccount = targetAcc,
                previousTransactions = txs,
                previousDebts = debts,
                previousDebtPayments = debtPays,
                previousGoalTxns = goalTxns,
                previousGoals = goals,
                previousSettlements = settlements,
                previousGroupExpenses = groupExpenses,
                previousRecurring = recurring,
                previousProjectPayments = projPayments,
                previousProjectExpenses = projExpenses
            )
        }
    }

    suspend fun executeGoalReturnToAccount(
        db: PocketDatabase,
        dbName: String,
        goalId: Int,
        targetAccountId: Int
    ): UndoableDeleteSnapshot.Goal? {
        val dao = db.pocketDao()
        return db.withTransaction {
            val goal = dao.getGoalById(goalId) ?: return@withTransaction null
            val txns = dao.getGoalTransactionsByGoal(goalId)
            val today = FormatUtils.todayStr()

            val fundedByAcc = linkedMapOf<Int, Long>()
            var totalSpentPaise = 0L
            for (t in txns) {
                val p = toPaise(t.amount)
                when (t.type) {
                    "deposit" -> if (t.fromAccountId != null) {
                        fundedByAcc[t.fromAccountId] = (fundedByAcc[t.fromAccountId] ?: 0L) + p
                    }
                    "withdraw" -> if (t.toAccountId != null) {
                        fundedByAcc[t.toAccountId] = (fundedByAcc[t.toAccountId] ?: 0L) - p
                    }
                    "spend" -> totalSpentPaise += p
                }
            }

            val createdTxIds = ArrayList<Int>()

            // Preserve any direct goal spends as expenses so source accounts never inflate artificially
            var remainingSpentToAllocate = totalSpentPaise
            if (remainingSpentToAllocate > 0L) {
                for (accId in fundedByAcc.keys.toList()) {
                    if (remainingSpentToAllocate <= 0L) break
                    val avail = fundedByAcc[accId] ?: 0L
                    if (avail > 0L) {
                        val take = minOf(avail, remainingSpentToAllocate)
                        fundedByAcc[accId] = avail - take
                        remainingSpentToAllocate -= take
                        val expId = dao.insertTransaction(
                            TransactionEntity(
                                type = "expense",
                                amount = take / 100.0,
                                accountId = accId,
                                party = goal.name,
                                note = "Direct spend from closed goal: ${goal.name}",
                                date = today
                            )
                        ).toInt()
                        createdTxIds.add(expId)
                    }
                }
            }

            // For source accounts different from targetAccountId, emit a clean transfer to targetAccountId
            for ((srcAccId, netRemaining) in fundedByAcc) {
                if (netRemaining > 0L && srcAccId != targetAccountId) {
                    val txId = dao.insertTransaction(
                        TransactionEntity(
                            type = "transfer",
                            amount = netRemaining / 100.0,
                            accountId = srcAccId,
                            toAccountId = targetAccountId,
                            party = goal.name,
                            note = "Returned from closed goal: ${goal.name}",
                            date = today
                        )
                    ).toInt()
                    createdTxIds.add(txId)
                }
            }

            dao.deleteGoalTransactionsByGoal(goalId)
            dao.deleteGoal(goalId)

            UndoableDeleteSnapshot.Goal(
                dbName = dbName,
                label = "Goal \"${goal.name}\"",
                goal = goal,
                txns = txns,
                createdReturnTxIds = createdTxIds
            )
        }
    }

    suspend fun executeGoalDeleteWithoutTransfer(
        db: PocketDatabase,
        dbName: String,
        goalId: Int
    ): UndoableDeleteSnapshot.Goal? {
        val dao = db.pocketDao()
        return db.withTransaction {
            val goal = dao.getGoalById(goalId) ?: return@withTransaction null
            val txns = dao.getGoalTransactionsByGoal(goalId)
            dao.deleteGoalTransactionsByGoal(goalId)
            dao.deleteGoal(goalId)
            UndoableDeleteSnapshot.Goal(
                dbName = dbName,
                label = "Goal \"${goal.name}\"",
                goal = goal,
                txns = txns
            )
        }
    }

    suspend fun executeStandardDelete(
        db: PocketDatabase,
        dbName: String,
        workspaceName: String,
        target: SmartDeleteTarget
    ): UndoableDeleteSnapshot? {
        val dao = db.pocketDao()
        val cpDao = db.clientProjectDao()
        return db.withTransaction {
            when (target) {
                is SmartDeleteTarget.Transaction -> {
                    val tx = dao.getTransactionById(target.tx.id) ?: return@withTransaction null
                    var prevPlan: RecurringPaymentEntity? = null
                    if (tx.recurringPaymentId != null) {
                        val plan = dao.getRecurringPaymentById(tx.recurringPaymentId)
                        if (plan != null) {
                            prevPlan = plan
                            val newPaid = (plan.paidInstallments - 1).coerceAtLeast(0)
                            val steppedBack = FormatUtils.stepBackDate(plan.nextDueDate, plan.frequency, plan.intervalCount)
                            val newNextDueDate = when {
                                newPaid == 0 && !plan.startDate.isNullOrBlank() && tx.date < plan.nextDueDate -> plan.startDate
                                tx.date < steppedBack -> tx.date
                                else -> steppedBack
                            }
                            val shouldReactivate = (plan.status == "completed" || !plan.isActive) &&
                                (plan.totalInstallments == null || newPaid < plan.totalInstallments)
                            dao.updateRecurringPayment(
                                plan.copy(
                                    paidInstallments = newPaid,
                                    nextDueDate = newNextDueDate,
                                    status = if (shouldReactivate) "active" else plan.status,
                                    isActive = if (shouldReactivate) true else plan.isActive,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    dao.deleteTransaction(tx.id)
                    UndoableDeleteSnapshot.Transaction(
                        dbName = dbName,
                        label = "${tx.type.replaceFirstChar { it.uppercase() }} (${FormatUtils.money(tx.amount)})",
                        entity = tx,
                        previousRecurringPlan = prevPlan
                    )
                }

                is SmartDeleteTarget.GoalTxn -> {
                    val txn = dao.getGoalTransactionById(target.txn.id) ?: return@withTransaction null
                    val prevGoal = dao.getGoalById(txn.goalId)
                    dao.deleteGoalTransaction(txn.id)
                    recalculateGoalStatus(dao, txn.goalId)
                    UndoableDeleteSnapshot.GoalTxn(
                        dbName = dbName,
                        label = "Goal entry (${FormatUtils.money(txn.amount)})",
                        txn = txn,
                        previousGoal = prevGoal
                    )
                }

                is SmartDeleteTarget.Debt -> {
                    val debt = dao.getDebtById(target.debt.id) ?: return@withTransaction null
                    val payments = dao.getPaymentsByDebt(debt.id)
                    val smsLogs = dao.getSmsLogsByDebt(debt.id)
                    val counterpart = debt.linkedDebtId?.let { dao.getDebtById(it) }
                    if (counterpart != null && counterpart.linkedDebtId == debt.id) {
                        dao.updateDebt(counterpart.copy(linkedDebtId = null, isMediatorLoan = false))
                    }
                    dao.deletePaymentsByDebt(debt.id)
                    dao.deleteSmsByDebt(debt.id)
                    dao.deleteDebt(debt.id)
                    UndoableDeleteSnapshot.Debt(
                        dbName = dbName,
                        label = "Loan / Debt (${debt.partyName})",
                        debt = debt,
                        payments = payments,
                        smsLogs = smsLogs,
                        previousCounterpartDebt = counterpart
                    )
                }

                is SmartDeleteTarget.DebtPayment -> {
                    val payment = dao.getDebtPaymentById(target.payment.id) ?: return@withTransaction null
                    val prevDebt = dao.getDebtById(target.debtId)
                    val prevLinked = prevDebt?.linkedDebtId?.let { dao.getDebtById(it) }
                    dao.deleteDebtPayment(payment.id)
                    recalculateDebtStatus(dao, target.debtId)
                    prevLinked?.let { recalculateDebtStatus(dao, it.id) }
                    UndoableDeleteSnapshot.DebtPayment(
                        dbName = dbName,
                        label = "Loan payment (${FormatUtils.money(payment.amount)})",
                        payment = payment,
                        previousDebt = prevDebt,
                        previousLinkedDebt = prevLinked
                    )
                }

                is SmartDeleteTarget.SplitGroup -> {
                    val grp = dao.getSplitGroupById(target.group.id) ?: return@withTransaction null
                    val parts = dao.getParticipantsByGroup(grp.id)
                    val exps = dao.getGroupExpensesByGroup(grp.id)
                    val stls = dao.getSettlementsByGroup(grp.id)
                    dao.deleteSettlementsByGroup(grp.id)
                    dao.deleteExpensesByGroup(grp.id)
                    dao.deleteParticipantsByGroup(grp.id)
                    dao.deleteSplitGroup(grp.id)
                    UndoableDeleteSnapshot.SplitGroup(
                        dbName = dbName,
                        label = "Split Group \"${grp.name}\"",
                        group = grp,
                        participants = parts,
                        expenses = exps,
                        settlements = stls
                    )
                }

                is SmartDeleteTarget.SplitExpense -> {
                    val exp = dao.getGroupExpenseById(target.expense.id) ?: return@withTransaction null
                    dao.deleteGroupExpense(exp.id)
                    UndoableDeleteSnapshot.SplitExpense(
                        dbName = dbName,
                        label = "Shared expense \"${exp.title}\"",
                        expense = exp
                    )
                }

                is SmartDeleteTarget.SplitSettlement -> {
                    val stl = dao.getSettlementById(target.settlement.id) ?: return@withTransaction null
                    dao.deleteSettlement(stl.id)
                    UndoableDeleteSnapshot.SplitSettlement(
                        dbName = dbName,
                        label = "Settlement (${FormatUtils.money(stl.amount)})",
                        settlement = stl
                    )
                }

                is SmartDeleteTarget.Recurring -> {
                    val plan = dao.getRecurringById(target.plan.id) ?: return@withTransaction null
                    val linkedTxIds = dao.getTransactionsByRecurringId(plan.id).map { it.id }
                    dao.clearTransactionRecurringId(plan.id)
                    dao.deleteRecurringPayment(plan.id)
                    UndoableDeleteSnapshot.Recurring(
                        dbName = dbName,
                        label = "Schedule \"${plan.name}\"",
                        plan = plan,
                        unlinkedTransactionIds = linkedTxIds
                    )
                }

                is SmartDeleteTarget.Budget -> {
                    val budget = dao.getBudgetById(target.id) ?: return@withTransaction null
                    val items = dao.getBudgetItemsByBudget(budget.id)
                    dao.deleteBudgetItemsByBudget(budget.id)
                    dao.deleteBudget(budget.id)
                    UndoableDeleteSnapshot.Budget(
                        dbName = dbName,
                        label = "Budget \"${budget.name}\"",
                        budget = budget,
                        items = items
                    )
                }

                is SmartDeleteTarget.BudgetGroup -> {
                    val deletedBudgets = mutableListOf<BudgetEntity>()
                    val deletedItems = mutableListOf<BudgetItemEntity>()
                    target.budgetIds.distinct().forEach { budgetId ->
                        val b = dao.getBudgetById(budgetId) ?: return@forEach
                        val items = dao.getBudgetItemsByBudget(budgetId)
                        deletedBudgets += b
                        deletedItems += items
                        dao.deleteBudgetItemsByBudget(budgetId)
                        dao.deleteBudget(budgetId)
                    }
                    if (deletedBudgets.isEmpty()) return@withTransaction null
                    UndoableDeleteSnapshot.BudgetGroup(
                        dbName = dbName,
                        label = "${target.groupName} (${deletedBudgets.size} categories)",
                        budgets = deletedBudgets,
                        items = deletedItems
                    )
                }

                is SmartDeleteTarget.Note -> {
                    val note = dao.getNoteById(target.note.id) ?: return@withTransaction null
                    val linkedTxIds = dao.getTransactionsByLinkedNoteId(note.id).map { it.id }
                    dao.clearTransactionLinkedNoteId(note.id)
                    dao.deleteNote(note.id)
                    UndoableDeleteSnapshot.Note(
                        dbName = dbName,
                        label = "Note \"${note.title}\"",
                        note = note,
                        unlinkedTransactionIds = linkedTxIds
                    )
                }

                is SmartDeleteTarget.Checklist -> {
                    val cl = dao.getChecklistById(target.id) ?: return@withTransaction null
                    val items = dao.getItemsByChecklist(cl.id)
                    dao.deleteItemsByChecklist(cl.id)
                    dao.deleteChecklist(cl.id)
                    UndoableDeleteSnapshot.Checklist(
                        dbName = dbName,
                        label = "Checklist \"${cl.title}\"",
                        checklist = cl,
                        items = items
                    )
                }

                is SmartDeleteTarget.ChecklistItem -> {
                    val item = dao.getChecklistItemById(target.item.id) ?: return@withTransaction null
                    dao.deleteChecklistItem(item.id)
                    UndoableDeleteSnapshot.ChecklistItem(
                        dbName = dbName,
                        label = "Checklist item \"${item.title}\"",
                        item = item
                    )
                }

                is SmartDeleteTarget.Reminder -> {
                    val rem = dao.getReminderById(target.reminder.id) ?: return@withTransaction null
                    dao.deleteReminder(rem.id)
                    UndoableDeleteSnapshot.Reminder(
                        dbName = dbName,
                        label = "Reminder \"${rem.title}\"",
                        reminder = rem,
                        workspaceName = workspaceName
                    )
                }

                is SmartDeleteTarget.Todo -> {
                    val todo = dao.getTodoById(target.todo.id) ?: return@withTransaction null
                    dao.deleteTodo(todo.id)
                    UndoableDeleteSnapshot.Todo(
                        dbName = dbName,
                        label = "Task \"${todo.title}\"",
                        todo = todo
                    )
                }

                is SmartDeleteTarget.Person -> {
                    val person = dao.getPersonById(target.id) ?: return@withTransaction null
                    dao.deletePerson(person.id)
                    UndoableDeleteSnapshot.Person(
                        dbName = dbName,
                        label = "Contact \"${person.name}\"",
                        person = person
                    )
                }

                is SmartDeleteTarget.Category -> {
                    val all = dao.getCategoriesList()
                    val cat = all.find { it.id == target.id } ?: return@withTransaction null
                    val children = all.filter { it.parentId == cat.id }
                    val catsToDelete = listOf(cat) + children
                    val catIds = catsToDelete.map { it.id }.toSet()

                    val prevTxs = dao.getTransactionsList().filter { it.categoryId in catIds }
                    val prevRecs = dao.getRecurringPaymentsList().filter { it.categoryId in catIds }
                    val prevBuds = dao.getBudgetsList().filter { it.categoryId in catIds }
                    val prevBudItems = dao.getBudgetItemsList().filter { it.subCategoryId in catIds }
                    val prevGrpExps = dao.getGroupExpensesList().filter { it.categoryId in catIds }
                    val prevGoalTxns = dao.getGoalTransactionsList().filter { it.categoryId in catIds }

                    for (child in children) {
                        PocketDatabase.clearAllCategoryReferences(dao, child.id)
                    }
                    PocketDatabase.clearAllCategoryReferences(dao, cat.id)
                    dao.deleteCategoryAndChildren(cat.id)

                    UndoableDeleteSnapshot.Category(
                        dbName = dbName,
                        label = "Category \"${cat.name}\"",
                        categories = catsToDelete,
                        previousTransactions = prevTxs,
                        previousRecurring = prevRecs,
                        previousBudgets = prevBuds,
                        previousBudgetItems = prevBudItems,
                        previousGroupExpenses = prevGrpExps,
                        previousGoalTxns = prevGoalTxns
                    )
                }

                is SmartDeleteTarget.Client -> {
                    val client = cpDao.getClientById(target.rollup.client.id) ?: return@withTransaction null
                    val projs = cpDao.getProjectsForClient(client.id)
                    val allPay = ArrayList<ProjectPaymentEntity>()
                    val allExp = ArrayList<ProjectExpenseEntity>()
                    val allPart = ArrayList<ProjectPartnerEntity>()
                    for (proj in projs) {
                        allPay.addAll(cpDao.getPaymentsForProject(proj.id))
                        allExp.addAll(cpDao.getExpensesForProject(proj.id))
                        allPart.addAll(cpDao.getPartnersForProject(proj.id))
                        cpDao.deletePaymentsForProject(proj.id)
                        cpDao.deleteExpensesForProject(proj.id)
                        cpDao.deletePartnersForProject(proj.id)
                        cpDao.deleteProject(proj.id)
                    }
                    cpDao.deleteClient(client.id)
                    UndoableDeleteSnapshot.Client(
                        dbName = dbName,
                        label = "Client \"${client.name}\"",
                        client = client,
                        projects = projs,
                        payments = allPay,
                        expenses = allExp,
                        partners = allPart
                    )
                }

                is SmartDeleteTarget.Project -> {
                    val proj = cpDao.getProjectById(target.summary.project.id) ?: return@withTransaction null
                    val pays = cpDao.getPaymentsForProject(proj.id)
                    val exps = cpDao.getExpensesForProject(proj.id)
                    val parts = cpDao.getPartnersForProject(proj.id)
                    cpDao.deletePaymentsForProject(proj.id)
                    cpDao.deleteExpensesForProject(proj.id)
                    cpDao.deletePartnersForProject(proj.id)
                    cpDao.deleteProject(proj.id)
                    UndoableDeleteSnapshot.Project(
                        dbName = dbName,
                        label = "Project \"${proj.title}\"",
                        project = proj,
                        payments = pays,
                        expenses = exps,
                        partners = parts
                    )
                }

                is SmartDeleteTarget.ProjectPayment -> {
                    val pay = cpDao.getPaymentById(target.payment.id) ?: return@withTransaction null
                    cpDao.deletePayment(pay.id)
                    UndoableDeleteSnapshot.ProjectPayment(
                        dbName = dbName,
                        label = "Project payment (${FormatUtils.money(pay.amountPaise / 100.0)})",
                        payment = pay
                    )
                }

                is SmartDeleteTarget.ProjectExpense -> {
                    val exp = cpDao.getExpenseById(target.expense.id) ?: return@withTransaction null
                    cpDao.deleteExpense(exp.id)
                    UndoableDeleteSnapshot.ProjectExpense(
                        dbName = dbName,
                        label = "Project expense (${FormatUtils.money(exp.amountPaise / 100.0)})",
                        expense = exp
                    )
                }

                is SmartDeleteTarget.ProjectPartner -> {
                    val part = cpDao.getPartnerById(target.partner.id) ?: return@withTransaction null
                    cpDao.deletePartner(part.id)
                    UndoableDeleteSnapshot.ProjectPartner(
                        dbName = dbName,
                        label = "Partner \"${part.name}\"",
                        partner = part
                    )
                }

                is SmartDeleteTarget.Account, is SmartDeleteTarget.Goal -> null
            }
        }
    }

    suspend fun recalculateGoalStatus(dao: PocketDao, goalId: Int) {
        val goal = dao.getGoalById(goalId) ?: return
        val txns = dao.getGoalTransactionsByGoal(goalId)
        val deposited = txns.filter { it.type == "deposit" }.sumOf { it.amount }
        val withdrawn = txns.filter { it.type == "withdraw" }.sumOf { it.amount }
        val spent = txns.filter { it.type == "spend" }.sumOf { it.amount }
        val saved = com.example.domain.FinanceEngine.round2(deposited - withdrawn - spent)
        val achieved = goal.targetAmount > 0 && saved >= goal.targetAmount
        val newStatus = when {
            achieved -> "achieved"
            goal.status == "achieved" -> "active"
            else -> goal.status
        }
        val newCompleted = achieved
        if (goal.status != newStatus || goal.isCompleted != newCompleted) {
            dao.updateGoal(goal.copy(status = newStatus, isCompleted = newCompleted))
        }
    }

    suspend fun recalculateDebtStatus(dao: PocketDao, debtId: Int) {
        val debt = dao.getDebtById(debtId) ?: return
        val payments = dao.getPaymentsByDebt(debtId)
        val principalPaidPaise = payments.sumOf { p ->
            if (p.principalPaid != null) toPaise(p.principalPaid) else toPaise(p.amount)
        }
        var extraRecoverablePaise = 0L
        if (debt.kind == "receivable" && debt.linkedDebtId != null) {
            val linkedPays = dao.getPaymentsByDebt(debt.linkedDebtId)
            for (lp in linkedPays) {
                if (lp.paidOnBehalfOfBorrower) {
                    extraRecoverablePaise += toPaise(lp.interestPaid) + toPaise(lp.lateFeePaid)
                }
            }
        }
        val effectiveDuePaise = toPaise(debt.amount) + extraRecoverablePaise
        val newStatus = when {
            effectiveDuePaise > 0L && principalPaidPaise >= effectiveDuePaise -> "paid"
            principalPaidPaise > 0L -> "partial"
            else -> "open"
        }
        if (debt.status != newStatus) {
            dao.updateDebt(debt.copy(status = newStatus))
        }
    }
}
