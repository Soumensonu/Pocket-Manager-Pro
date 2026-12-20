package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "expense_templates")
data class ExpenseTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val iconKey: String = "receipt",
    val defaultAccountId: Int? = null,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Mirrors [TransactionEntity]'s category convention verbatim (single nullable [categoryId],
 * which can point to either a main category or a sub-category; no separate subCategoryId).
 */
@Entity(tableName = "expense_template_items")
data class ExpenseTemplateItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val templateId: Int,
    val categoryId: Int? = null,
    val label: String,
    val amountPaise: Long = 0L,
    val personId: Int? = null,
    val beneficiaryMemberId: Int? = null,
    val note: String? = null,
    val sortOrder: Int = 0
)

@Entity(tableName = "budget_templates")
data class BudgetTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val iconKey: String = "folder",
    val period: String = "monthly", // monthly, weekly, yearly, event
    val isDefault: Boolean = false,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "budget_template_items")
data class BudgetTemplateItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val templateId: Int,
    val categoryId: Int, // main category ID
    val defaultAmountPaise: Long = 0L,
    val sortOrder: Int = 0
)

@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val assetType: String = "mutual_fund", // stock, mutual_fund, gold, property, fd_rd, other
    val linkedAccountId: Int? = null,
    val recurringPaymentId: Int? = null,
    val unitsMilli: Long = 0L,
    val investedPaise: Long = 0L,
    val currentValuePaise: Long = 0L,
    val lastValuationDate: String? = null, // YYYY-MM-DD
    val status: String = "active", // active, closed
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "investment_valuations")
data class InvestmentValuationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val investmentId: Int,
    val date: String, // YYYY-MM-DD
    val valuePaise: Long = 0L,
    val investedPaise: Long = 0L,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
