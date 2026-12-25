package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PocketDao {
    // Accounts
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAccountsList(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(accounts: List<AccountEntity>)

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteAccount(id: Int)

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Int): AccountEntity?

    @Query("SELECT * FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun getTransactionsByAccount(accountId: Int): List<TransactionEntity>

    @Query("DELETE FROM transactions WHERE accountId = :accountId OR toAccountId = :accountId")
    suspend fun deleteTransactionsByAccount(accountId: Int)

    @Query("UPDATE transactions SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointTransactionFromAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE transactions SET toAccountId = :newAccountId WHERE toAccountId = :oldAccountId")
    suspend fun repointTransactionToAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE debts SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointDebtAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE debt_payments SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointDebtPaymentAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE goal_transactions SET fromAccountId = :newAccountId WHERE fromAccountId = :oldAccountId")
    suspend fun repointGoalFromAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE goal_transactions SET toAccountId = :newAccountId WHERE toAccountId = :oldAccountId")
    suspend fun repointGoalToAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE goals SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointGoalAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE settlements SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointSettlementAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE group_expenses SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointGroupExpenseAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE recurring_payments SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointRecurringAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE debts SET accountId = NULL WHERE accountId = :id")
    suspend fun clearDebtAccountRefs(id: Int)

    @Query("UPDATE debt_payments SET accountId = NULL WHERE accountId = :id")
    suspend fun clearDebtPaymentAccountRefs(id: Int)

    @Query("UPDATE goal_transactions SET fromAccountId = NULL WHERE fromAccountId = :id")
    suspend fun clearGoalTxnFromAccountRefs(id: Int)

    @Query("UPDATE goal_transactions SET toAccountId = NULL WHERE toAccountId = :id")
    suspend fun clearGoalTxnToAccountRefs(id: Int)

    @Query("UPDATE goals SET accountId = NULL WHERE accountId = :id")
    suspend fun clearGoalAccountRefs(id: Int)

    @Query("UPDATE settlements SET accountId = NULL WHERE accountId = :id")
    suspend fun clearSettlementAccountRefs(id: Int)

    @Query("UPDATE group_expenses SET accountId = NULL WHERE accountId = :id")
    suspend fun clearGroupExpenseAccountRefs(id: Int)

    @Query("UPDATE recurring_payments SET accountId = NULL WHERE accountId = :id")
    suspend fun clearRecurringAccountRefs(id: Int)

    // Categories
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getCategoriesList(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Int)

    @Query("DELETE FROM categories WHERE id = :id OR parentId = :id")
    suspend fun deleteCategoryAndChildren(id: Int)

    @Query("UPDATE categories SET parentId = :newParentId WHERE parentId = :oldParentId")
    suspend fun repointChildCategories(oldParentId: Int, newParentId: Int)

    @Query("UPDATE transactions SET categoryId = :newCatId WHERE categoryId = :oldCatId")
    suspend fun repointTransactionCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE recurring_payments SET categoryId = :newCatId WHERE categoryId = :oldCatId")
    suspend fun repointRecurringCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE budgets SET categoryId = :newCatId WHERE categoryId = :oldCatId")
    suspend fun repointBudgetCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE budget_items SET subCategoryId = :newCatId WHERE subCategoryId = :oldCatId")
    suspend fun repointBudgetItemSubCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE group_expenses SET categoryId = :newCatId WHERE categoryId = :oldCatId")
    suspend fun repointGroupExpenseCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE goal_transactions SET categoryId = :newCatId WHERE categoryId = :oldCatId")
    suspend fun repointGoalTransactionCategory(oldCatId: Int, newCatId: Int)

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :catId")
    suspend fun clearTransactionCategoryRefs(catId: Int)

    @Query("UPDATE recurring_payments SET categoryId = NULL WHERE categoryId = :catId")
    suspend fun clearRecurringCategoryRefs(catId: Int)

    @Query("UPDATE budgets SET categoryId = NULL WHERE categoryId = :catId")
    suspend fun clearBudgetCategoryRefs(catId: Int)

    @Query("UPDATE budget_items SET subCategoryId = NULL WHERE subCategoryId = :catId")
    suspend fun clearBudgetItemSubCategoryRefs(catId: Int)

    @Query("UPDATE group_expenses SET categoryId = NULL WHERE categoryId = :catId")
    suspend fun clearGroupExpenseCategoryRefs(catId: Int)

    @Query("UPDATE goal_transactions SET categoryId = NULL WHERE categoryId = :catId")
    suspend fun clearGoalTransactionCategoryRefs(catId: Int)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :catId")
    suspend fun countTransactionsForCategory(catId: Int): Int

    @Query("SELECT COUNT(*) FROM recurring_payments WHERE categoryId = :catId")
    suspend fun countRecurringForCategory(catId: Int): Int

    @Query("SELECT COUNT(*) FROM budgets WHERE categoryId = :catId")
    suspend fun countBudgetsForCategory(catId: Int): Int

    @Query("SELECT COUNT(*) FROM budget_items WHERE subCategoryId = :catId")
    suspend fun countBudgetItemsForSubCategory(catId: Int): Int

    @Query("SELECT COUNT(*) FROM group_expenses WHERE categoryId = :catId")
    suspend fun countGroupExpensesForCategory(catId: Int): Int

    @Query("SELECT COUNT(*) FROM goal_transactions WHERE categoryId = :catId")
    suspend fun countGoalTransactionsForCategory(catId: Int): Int

    // People
    @Query("SELECT * FROM people ORDER BY name ASC")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people ORDER BY name ASC")
    suspend fun getPeopleList(): List<PersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerson(person: PersonEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeople(people: List<PersonEntity>)

    @Update
    suspend fun updatePerson(person: PersonEntity)

    @Query("SELECT * FROM people WHERE id = :id LIMIT 1")
    suspend fun getPersonById(id: Int): PersonEntity?

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun deletePerson(id: Int)

    // Family Members (Beneficiaries for member-wise expense tracking)
    @Query("SELECT * FROM family_members ORDER BY isActive DESC, id ASC")
    fun observeFamilyMembers(): Flow<List<FamilyMemberEntity>>

    @Query("SELECT * FROM family_members WHERE isActive = 1 ORDER BY id ASC")
    fun observeActiveFamilyMembers(): Flow<List<FamilyMemberEntity>>

    @Query("SELECT * FROM family_members ORDER BY id ASC")
    suspend fun getFamilyMembersList(): List<FamilyMemberEntity>

    @Query("SELECT COUNT(*) FROM family_members")
    suspend fun getFamilyMembersCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFamilyMember(member: FamilyMemberEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFamilyMembers(members: List<FamilyMemberEntity>)

    @Update
    suspend fun updateFamilyMember(member: FamilyMemberEntity)

    @Query("UPDATE family_members SET isActive = :isActive WHERE id = :id")
    suspend fun setFamilyMemberActive(id: Int, isActive: Boolean)

    @Query("SELECT COUNT(*) FROM transactions WHERE beneficiaryMemberId IS NOT NULL")
    suspend fun countTransactionsWithBeneficiary(): Int

    // Recurring Payments
    @Query("SELECT * FROM recurring_payments ORDER BY nextDueDate ASC, id ASC")
    fun observeRecurringPayments(): Flow<List<RecurringPaymentEntity>>

    @Query("SELECT * FROM recurring_payments ORDER BY nextDueDate ASC, id ASC")
    suspend fun getRecurringPaymentsList(): List<RecurringPaymentEntity>

    @Query("SELECT * FROM recurring_payments WHERE id = :id LIMIT 1")
    suspend fun getRecurringById(id: Int): RecurringPaymentEntity?

    @Query("SELECT * FROM recurring_payments WHERE id = :id LIMIT 1")
    suspend fun getRecurringPaymentById(id: Int): RecurringPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurring(payment: RecurringPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurringPayments(payments: List<RecurringPaymentEntity>)

    @Update
    suspend fun updateRecurring(payment: RecurringPaymentEntity)

    @Update
    suspend fun updateRecurringPayment(payment: RecurringPaymentEntity)

    @Query("DELETE FROM recurring_payments WHERE id = :id")
    suspend fun deleteRecurring(id: Int)

    @Query("DELETE FROM recurring_payments WHERE id = :id")
    suspend fun deleteRecurringPayment(id: Int)

    @Query("UPDATE transactions SET recurringPaymentId = NULL WHERE recurringPaymentId = :recurringId")
    suspend fun clearTransactionRecurringId(recurringId: Int)

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    suspend fun getTransactionsList(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Int): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: Int)

    @Query("SELECT * FROM transactions WHERE recurringPaymentId = :recurringId")
    suspend fun getTransactionsByRecurringId(recurringId: Int): List<TransactionEntity>

    @Query("UPDATE transactions SET recurringPaymentId = :recurringId WHERE id IN (:txIds)")
    suspend fun restoreTransactionRecurringIds(txIds: List<Int>, recurringId: Int)

    @Query("UPDATE transactions SET linkedNoteId = :noteId WHERE id = :txId")
    suspend fun updateTransactionLinkedNoteId(txId: Int, noteId: Int?)

    @Query("SELECT * FROM transactions WHERE linkedNoteId = :noteId")
    suspend fun getTransactionsByLinkedNoteId(noteId: Int): List<TransactionEntity>

    @Query("UPDATE transactions SET linkedNoteId = :noteId WHERE id IN (:txIds)")
    suspend fun restoreTransactionLinkedNoteIds(txIds: List<Int>, noteId: Int)

    @Query("UPDATE transactions SET linkedNoteId = NULL WHERE linkedNoteId = :noteId")
    suspend fun clearTransactionLinkedNoteId(noteId: Int)

    @Query("SELECT COUNT(*) FROM transactions WHERE budgetPlanKey = :planKey")
    suspend fun countTransactionsByBudgetPlanKey(planKey: String): Int

    @Query("UPDATE transactions SET budgetPlanKey = :newKey WHERE budgetPlanKey = :oldKey")
    suspend fun renameTransactionBudgetPlanKey(oldKey: String, newKey: String): Int

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getBudgetById(id: Int): BudgetEntity?

    @Query("SELECT * FROM budget_items WHERE budgetId = :budgetId ORDER BY id ASC")
    suspend fun getBudgetItemsByBudget(budgetId: Int): List<BudgetItemEntity>

    // Budgets & Budget Items
    @Query("SELECT * FROM budgets ORDER BY id DESC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY id DESC")
    suspend fun getBudgetsList(): List<BudgetEntity>

    @Query("SELECT * FROM budget_items ORDER BY id ASC")
    fun observeBudgetItems(): Flow<List<BudgetItemEntity>>

    @Query("SELECT * FROM budget_items ORDER BY id ASC")
    suspend fun getBudgetItemsList(): List<BudgetItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudget(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(budgets: List<BudgetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetItems(items: List<BudgetItemEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudget(id: Int)

    @Query("DELETE FROM budget_items WHERE budgetId = :budgetId")
    suspend fun deleteBudgetItemsByBudget(budgetId: Int)

    @Query("SELECT COUNT(*) FROM budgets WHERE templateId = :templateId")
    suspend fun countBudgetsByTemplateId(templateId: Int): Int

    @Query("SELECT COUNT(*) FROM debts WHERE personId = :personId")
    suspend fun countDebtsByPersonId(personId: Int): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE personId = :personId")
    suspend fun countTransactionsByPersonId(personId: Int): Int

    // Split Groups, Participants, Expenses, Settlements
    @Query("SELECT * FROM split_groups ORDER BY id DESC")
    fun observeSplitGroups(): Flow<List<SplitGroupEntity>>

    @Query("SELECT * FROM split_groups ORDER BY id DESC")
    suspend fun getSplitGroupsList(): List<SplitGroupEntity>

    @Query("SELECT * FROM group_participants ORDER BY id ASC")
    fun observeGroupParticipants(): Flow<List<GroupParticipantEntity>>

    @Query("SELECT * FROM group_participants ORDER BY id ASC")
    suspend fun getGroupParticipantsList(): List<GroupParticipantEntity>

    @Query("SELECT * FROM group_expenses ORDER BY id DESC")
    fun observeGroupExpenses(): Flow<List<GroupExpenseEntity>>

    @Query("SELECT * FROM group_expenses ORDER BY id DESC")
    suspend fun getGroupExpensesList(): List<GroupExpenseEntity>

    @Query("SELECT * FROM settlements ORDER BY id DESC")
    fun observeSettlements(): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlements ORDER BY id DESC")
    suspend fun getSettlementsList(): List<SettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplitGroup(group: SplitGroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplitGroups(groups: List<SplitGroupEntity>)

    @Update
    suspend fun updateSplitGroup(group: SplitGroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroupParticipant(participant: GroupParticipantEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroupParticipants(participants: List<GroupParticipantEntity>)

    @Update
    suspend fun updateGroupParticipant(participant: GroupParticipantEntity)

    @Query("SELECT * FROM group_participants WHERE groupId = :groupId ORDER BY id ASC")
    suspend fun getParticipantsByGroup(groupId: Int): List<GroupParticipantEntity>

    @Query("UPDATE group_participants SET sharePercent = :sharePercent WHERE id = :id")
    suspend fun updateParticipantShare(id: Int, sharePercent: Double)

    @Query("UPDATE group_expenses SET paidByParticipantId = NULL WHERE paidByParticipantId = :participantId")
    suspend fun clearExpensePaidByParticipant(participantId: Int)

    @Query("DELETE FROM settlements WHERE participantId = :participantId")
    suspend fun deleteSettlementsByParticipant(participantId: Int)

    @Query("DELETE FROM group_participants WHERE id = :id")
    suspend fun deleteGroupParticipant(id: Int)

    @Query("SELECT * FROM group_expenses WHERE id = :id LIMIT 1")
    suspend fun getGroupExpenseById(id: Int): GroupExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroupExpense(expense: GroupExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroupExpenses(expenses: List<GroupExpenseEntity>)

    @Update
    suspend fun updateGroupExpense(expense: GroupExpenseEntity)

    @Query("DELETE FROM group_expenses WHERE id = :id")
    suspend fun deleteGroupExpense(id: Int)

    @Query("SELECT * FROM split_groups WHERE id = :id LIMIT 1")
    suspend fun getSplitGroupById(id: Int): SplitGroupEntity?

    @Query("SELECT * FROM group_expenses WHERE groupId = :groupId ORDER BY id DESC")
    suspend fun getGroupExpensesByGroup(groupId: Int): List<GroupExpenseEntity>

    @Query("SELECT * FROM settlements WHERE groupId = :groupId ORDER BY id DESC")
    suspend fun getSettlementsByGroup(groupId: Int): List<SettlementEntity>

    @Query("SELECT * FROM settlements WHERE id = :id LIMIT 1")
    suspend fun getSettlementById(id: Int): SettlementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettlement(settlement: SettlementEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettlements(settlements: List<SettlementEntity>)

    @Query("DELETE FROM settlements WHERE id = :id")
    suspend fun deleteSettlement(id: Int)

    @Query("DELETE FROM split_groups WHERE id = :id")
    suspend fun deleteSplitGroup(id: Int)

    @Query("DELETE FROM group_participants WHERE groupId = :groupId")
    suspend fun deleteParticipantsByGroup(groupId: Int)

    @Query("DELETE FROM group_expenses WHERE groupId = :groupId")
    suspend fun deleteExpensesByGroup(groupId: Int)

    @Query("DELETE FROM settlements WHERE groupId = :groupId")
    suspend fun deleteSettlementsByGroup(groupId: Int)

    // Debts, Debt Payments, SMS Logs
    @Query("SELECT * FROM debts ORDER BY id DESC")
    fun observeDebts(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY id DESC")
    suspend fun getDebtsList(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getDebtById(id: Int): DebtEntity?

    @Query("SELECT * FROM debt_payments ORDER BY id ASC")
    fun observeDebtPayments(): Flow<List<DebtPaymentEntity>>

    @Query("SELECT * FROM debt_payments ORDER BY id ASC")
    suspend fun getDebtPaymentsList(): List<DebtPaymentEntity>

    @Query("SELECT * FROM debt_payments WHERE debtId = :debtId ORDER BY id ASC")
    suspend fun getPaymentsByDebt(debtId: Int): List<DebtPaymentEntity>

    @Query("SELECT * FROM sms_logs ORDER BY id ASC")
    fun observeSmsLogs(): Flow<List<SmsLogEntity>>

    @Query("SELECT * FROM sms_logs ORDER BY id ASC")
    suspend fun getSmsLogsList(): List<SmsLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(debts: List<DebtEntity>)

    @Update
    suspend fun updateDebt(debt: DebtEntity)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebt(id: Int)

    @Query("DELETE FROM debt_payments WHERE debtId = :debtId")
    suspend fun deletePaymentsByDebt(debtId: Int)

    @Query("DELETE FROM sms_logs WHERE debtId = :debtId")
    suspend fun deleteSmsByDebt(debtId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtPayment(payment: DebtPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtPayments(payments: List<DebtPaymentEntity>)

    @Query("SELECT * FROM debt_payments WHERE id = :id LIMIT 1")
    suspend fun getDebtPaymentById(id: Int): DebtPaymentEntity?

    @Query("SELECT * FROM sms_logs WHERE debtId = :debtId ORDER BY id ASC")
    suspend fun getSmsLogsByDebt(debtId: Int): List<SmsLogEntity>

    @Query("DELETE FROM debt_payments WHERE id = :id")
    suspend fun deleteDebtPayment(id: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmsLog(log: SmsLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmsLogs(logs: List<SmsLogEntity>)

    // Goals & Goal Transactions
    @Query("SELECT * FROM goals ORDER BY id DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY id DESC")
    suspend fun getGoalsList(): List<GoalEntity>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Int): GoalEntity?

    @Query("SELECT * FROM goal_transactions ORDER BY id ASC")
    fun observeGoalTransactions(): Flow<List<GoalTransactionEntity>>

    @Query("SELECT * FROM goal_transactions ORDER BY id ASC")
    suspend fun getGoalTransactionsList(): List<GoalTransactionEntity>

    @Query("SELECT * FROM goal_transactions WHERE goalId = :goalId ORDER BY id ASC")
    suspend fun getGoalTransactionsByGoal(goalId: Int): List<GoalTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoals(goals: List<GoalEntity>)

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoal(id: Int)

    @Query("DELETE FROM goal_transactions WHERE goalId = :goalId")
    suspend fun deleteGoalTransactionsByGoal(goalId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoalTransaction(txn: GoalTransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoalTransactions(txns: List<GoalTransactionEntity>)

    @Query("SELECT * FROM goal_transactions WHERE id = :id LIMIT 1")
    suspend fun getGoalTransactionById(id: Int): GoalTransactionEntity?

    @Query("DELETE FROM goal_transactions WHERE id = :id")
    suspend fun deleteGoalTransaction(id: Int)

    // Reminders
    @Query("SELECT * FROM reminders ORDER BY remindAt ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY remindAt ASC")
    suspend fun getRemindersList(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getReminderById(id: Int): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminders(reminders: List<ReminderEntity>)

    @Update
    suspend fun updateReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Int)

    // Todos
    @Query("SELECT * FROM todos ORDER BY sortOrder ASC, id DESC")
    fun observeTodos(): Flow<List<TodoEntity>>

    @Query("SELECT * FROM todos ORDER BY sortOrder ASC, id DESC")
    suspend fun getTodosList(): List<TodoEntity>

    @Query("SELECT * FROM todos WHERE id = :id LIMIT 1")
    suspend fun getTodoById(id: Int): TodoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTodo(todo: TodoEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTodos(todos: List<TodoEntity>)

    @Update
    suspend fun updateTodo(todo: TodoEntity)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun deleteTodo(id: Int)

    // Notes
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getNotesList(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getNoteById(id: Int): NoteEntity?

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Int)

    // Checklists & Checklist Items
    @Query("SELECT * FROM checklists ORDER BY updatedAt DESC, id DESC")
    fun observeChecklists(): Flow<List<ChecklistEntity>>

    @Query("SELECT * FROM checklists ORDER BY updatedAt DESC, id DESC")
    suspend fun getChecklistsList(): List<ChecklistEntity>

    @Query("SELECT * FROM checklists WHERE id = :id LIMIT 1")
    suspend fun getChecklistById(id: Int): ChecklistEntity?

    @Query("SELECT * FROM checklist_items ORDER BY isChecked ASC, sortOrder ASC, id ASC")
    fun observeChecklistItems(): Flow<List<ChecklistItemEntity>>

    @Query("SELECT * FROM checklist_items ORDER BY isChecked ASC, sortOrder ASC, id ASC")
    suspend fun getChecklistItemsList(): List<ChecklistItemEntity>

    @Query("SELECT * FROM checklist_items WHERE checklistId = :checklistId ORDER BY sortOrder ASC, id ASC")
    suspend fun getItemsByChecklist(checklistId: Int): List<ChecklistItemEntity>

    @Query("SELECT * FROM checklist_items WHERE id = :id LIMIT 1")
    suspend fun getChecklistItemById(id: Int): ChecklistItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklist(checklist: ChecklistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklists(checklists: List<ChecklistEntity>)

    @Update
    suspend fun updateChecklist(checklist: ChecklistEntity)

    @Query("DELETE FROM checklists WHERE id = :id")
    suspend fun deleteChecklist(id: Int)

    @Query("DELETE FROM checklist_items WHERE checklistId = :checklistId")
    suspend fun deleteItemsByChecklist(checklistId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklistItem(item: ChecklistItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChecklistItems(items: List<ChecklistItemEntity>)

    @Update
    suspend fun updateChecklistItem(item: ChecklistItemEntity)

    @Query("DELETE FROM checklist_items WHERE id = :id")
    suspend fun deleteChecklistItem(id: Int)

    // Detected Payments (Auto SMS / Notification queue)
    @Query("SELECT * FROM detected_payments WHERE isImported = 0 AND isDismissed = 0 ORDER BY receivedAt DESC")
    fun observePendingDetectedPayments(): Flow<List<DetectedPaymentEntity>>

    @Query("SELECT * FROM detected_payments ORDER BY receivedAt DESC")
    suspend fun getDetectedPaymentsList(): List<DetectedPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDetectedPayment(payment: DetectedPaymentEntity): Long

    @Update
    suspend fun updateDetectedPayment(payment: DetectedPaymentEntity)

    @Query("DELETE FROM detected_payments WHERE id = :id")
    suspend fun deleteDetectedPayment(id: Int)

    // Settings
    @Query("SELECT * FROM app_settings WHERE `key` = 'app' LIMIT 1")
    fun observeSettings(): Flow<AppSettingEntity?>

    @Query("SELECT * FROM app_settings")
    suspend fun getSettingsList(): List<AppSettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetting(setting: AppSettingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: List<AppSettingEntity>)

    // Clear all for Restore
    @Query("DELETE FROM detected_payments")
    suspend fun clearDetectedPayments()
    @Query("DELETE FROM checklist_items")
    suspend fun clearChecklistItems()
    @Query("DELETE FROM checklists")
    suspend fun clearChecklists()
    @Query("DELETE FROM sms_logs")
    suspend fun clearSmsLogs()
    @Query("DELETE FROM debt_payments")
    suspend fun clearDebtPayments()
    @Query("DELETE FROM debts")
    suspend fun clearDebts()
    @Query("DELETE FROM settlements")
    suspend fun clearSettlements()
    @Query("DELETE FROM group_expenses")
    suspend fun clearGroupExpenses()
    @Query("DELETE FROM group_participants")
    suspend fun clearGroupParticipants()
    @Query("DELETE FROM split_groups")
    suspend fun clearSplitGroups()
    @Query("DELETE FROM goal_transactions")
    suspend fun clearGoalTransactions()
    @Query("DELETE FROM goals")
    suspend fun clearGoals()
    @Query("DELETE FROM budget_items")
    suspend fun clearBudgetItems()
    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()
    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()
    @Query("DELETE FROM recurring_payments")
    suspend fun clearRecurringPayments()
    @Query("DELETE FROM people")
    suspend fun clearPeople()
    @Query("DELETE FROM family_members")
    suspend fun clearFamilyMembers()
    @Query("DELETE FROM categories")
    suspend fun clearCategories()
    @Query("DELETE FROM accounts")
    suspend fun clearAccounts()
    @Query("DELETE FROM reminders")
    suspend fun clearReminders()
    @Query("DELETE FROM todos")
    suspend fun clearTodos()
    @Query("DELETE FROM notes")
    suspend fun clearNotes()
    @Query("DELETE FROM app_settings")
    suspend fun clearAppSettings()

    @Query("UPDATE transactions SET recurringPaymentId = NULL WHERE recurringPaymentId IS NOT NULL")
    suspend fun clearAllTransactionRecurringRefs()

    @Query("UPDATE transactions SET personId = NULL WHERE personId IS NOT NULL")
    suspend fun clearTransactionPersonRefs()

    @Query("UPDATE debts SET personId = NULL WHERE personId IS NOT NULL")
    suspend fun clearDebtPersonRefs()

    @Query("UPDATE recurring_payments SET personId = NULL WHERE personId IS NOT NULL")
    suspend fun clearRecurringPersonRefs()
}
