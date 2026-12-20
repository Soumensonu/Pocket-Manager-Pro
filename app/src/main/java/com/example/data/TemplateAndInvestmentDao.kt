package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateAndInvestmentDao {

    // -------------------------------------------------------------------------
    // Expense Templates
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM expense_templates ORDER BY name COLLATE NOCASE ASC, id DESC")
    fun observeExpenseTemplates(): Flow<List<ExpenseTemplateEntity>>

    @Query("SELECT * FROM expense_templates ORDER BY name COLLATE NOCASE ASC, id DESC")
    suspend fun getExpenseTemplatesList(): List<ExpenseTemplateEntity>

    @Query("SELECT * FROM expense_templates WHERE id = :id LIMIT 1")
    suspend fun getExpenseTemplateById(id: Int): ExpenseTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseTemplate(template: ExpenseTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseTemplates(templates: List<ExpenseTemplateEntity>)

    @Update
    suspend fun updateExpenseTemplate(template: ExpenseTemplateEntity)

    @Query("DELETE FROM expense_templates WHERE id = :id")
    suspend fun deleteExpenseTemplate(id: Int)

    // -------------------------------------------------------------------------
    // Expense Template Items
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM expense_template_items ORDER BY sortOrder ASC, id ASC")
    fun observeAllExpenseTemplateItems(): Flow<List<ExpenseTemplateItemEntity>>

    @Query("SELECT * FROM expense_template_items ORDER BY sortOrder ASC, id ASC")
    suspend fun getExpenseTemplateItemsList(): List<ExpenseTemplateItemEntity>

    @Query("SELECT * FROM expense_template_items WHERE templateId = :templateId ORDER BY sortOrder ASC, id ASC")
    fun observeExpenseItemsByTemplate(templateId: Int): Flow<List<ExpenseTemplateItemEntity>>

    @Query("SELECT * FROM expense_template_items WHERE templateId = :templateId ORDER BY sortOrder ASC, id ASC")
    suspend fun getExpenseItemsByTemplate(templateId: Int): List<ExpenseTemplateItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseTemplateItem(item: ExpenseTemplateItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseTemplateItems(items: List<ExpenseTemplateItemEntity>)

    @Update
    suspend fun updateExpenseTemplateItem(item: ExpenseTemplateItemEntity)

    @Query("DELETE FROM expense_template_items WHERE id = :id")
    suspend fun deleteExpenseTemplateItem(id: Int)

    @Query("DELETE FROM expense_template_items WHERE templateId = :templateId")
    suspend fun deleteExpenseItemsByTemplate(templateId: Int)

    // -------------------------------------------------------------------------
    // Budget Templates
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM budget_templates ORDER BY isDefault DESC, name COLLATE NOCASE ASC, id DESC")
    fun observeBudgetTemplates(): Flow<List<BudgetTemplateEntity>>

    @Query("SELECT * FROM budget_templates ORDER BY isDefault DESC, name COLLATE NOCASE ASC, id DESC")
    suspend fun getBudgetTemplatesList(): List<BudgetTemplateEntity>

    @Query("SELECT * FROM budget_templates WHERE id = :id LIMIT 1")
    suspend fun getBudgetTemplateById(id: Int): BudgetTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetTemplate(template: BudgetTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetTemplates(templates: List<BudgetTemplateEntity>)

    @Update
    suspend fun updateBudgetTemplate(template: BudgetTemplateEntity)

    @Query("DELETE FROM budget_templates WHERE id = :id")
    suspend fun deleteBudgetTemplate(id: Int)

    // -------------------------------------------------------------------------
    // Budget Template Items
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM budget_template_items ORDER BY sortOrder ASC, id ASC")
    fun observeAllBudgetTemplateItems(): Flow<List<BudgetTemplateItemEntity>>

    @Query("SELECT * FROM budget_template_items ORDER BY sortOrder ASC, id ASC")
    suspend fun getBudgetTemplateItemsList(): List<BudgetTemplateItemEntity>

    @Query("SELECT * FROM budget_template_items WHERE templateId = :templateId ORDER BY sortOrder ASC, id ASC")
    fun observeBudgetItemsByTemplate(templateId: Int): Flow<List<BudgetTemplateItemEntity>>

    @Query("SELECT * FROM budget_template_items WHERE templateId = :templateId ORDER BY sortOrder ASC, id ASC")
    suspend fun getBudgetItemsByTemplate(templateId: Int): List<BudgetTemplateItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetTemplateItem(item: BudgetTemplateItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetTemplateItems(items: List<BudgetTemplateItemEntity>)

    @Update
    suspend fun updateBudgetTemplateItem(item: BudgetTemplateItemEntity)

    @Query("DELETE FROM budget_template_items WHERE id = :id")
    suspend fun deleteBudgetTemplateItem(id: Int)

    @Query("DELETE FROM budget_template_items WHERE templateId = :templateId")
    suspend fun deleteBudgetItemsByTemplate(templateId: Int)

    // -------------------------------------------------------------------------
    // Investments
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM investments ORDER BY status ASC, updatedAt DESC, id DESC")
    fun observeInvestments(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments ORDER BY status ASC, updatedAt DESC, id DESC")
    suspend fun getInvestmentsList(): List<InvestmentEntity>

    @Query("SELECT * FROM investments WHERE id = :id LIMIT 1")
    suspend fun getInvestmentById(id: Int): InvestmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestment(investment: InvestmentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestments(investments: List<InvestmentEntity>)

    @Update
    suspend fun updateInvestment(investment: InvestmentEntity)

    @Query("DELETE FROM investments WHERE id = :id")
    suspend fun deleteInvestment(id: Int)

    // -------------------------------------------------------------------------
    // Investment Valuations
    // -------------------------------------------------------------------------

    @Query("SELECT * FROM investment_valuations ORDER BY date DESC, id DESC")
    fun observeAllInvestmentValuations(): Flow<List<InvestmentValuationEntity>>

    @Query("SELECT * FROM investment_valuations ORDER BY date DESC, id DESC")
    suspend fun getInvestmentValuationsList(): List<InvestmentValuationEntity>

    @Query("SELECT * FROM investment_valuations WHERE investmentId = :investmentId ORDER BY date DESC, id DESC")
    fun observeValuationsByInvestment(investmentId: Int): Flow<List<InvestmentValuationEntity>>

    @Query("SELECT * FROM investment_valuations WHERE investmentId = :investmentId ORDER BY date DESC, id DESC")
    suspend fun getValuationsByInvestment(investmentId: Int): List<InvestmentValuationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestmentValuation(valuation: InvestmentValuationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvestmentValuations(valuations: List<InvestmentValuationEntity>)

    @Update
    suspend fun updateInvestmentValuation(valuation: InvestmentValuationEntity)

    @Query("DELETE FROM investment_valuations WHERE id = :id")
    suspend fun deleteInvestmentValuation(id: Int)

    @Query("DELETE FROM investment_valuations WHERE investmentId = :investmentId")
    suspend fun deleteValuationsByInvestment(investmentId: Int)

    // -------------------------------------------------------------------------
    // Bulk clears for restore/reset
    // -------------------------------------------------------------------------

    @Query("DELETE FROM expense_template_items")
    suspend fun clearAllExpenseTemplateItems()

    @Query("DELETE FROM expense_templates")
    suspend fun clearAllExpenseTemplates()

    @Query("DELETE FROM budget_template_items")
    suspend fun clearAllBudgetTemplateItems()

    @Query("DELETE FROM budget_templates")
    suspend fun clearAllBudgetTemplates()

    @Query("DELETE FROM investment_valuations")
    suspend fun clearAllInvestmentValuations()

    @Query("DELETE FROM investments")
    suspend fun clearAllInvestments()
}
