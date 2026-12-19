package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val phone: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "client_projects")
data class ClientProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val clientId: Int,
    val title: String,
    val contractValuePaise: Long = 0L,
    val status: String = "active", // active, completed, cancelled
    val hasPartners: Boolean = false,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_payments")
data class ProjectPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val projectId: Int,
    val accountId: Int,
    val amountPaise: Long = 0L,
    val paymentType: String = "advance", // advance, milestone, final, refund
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String? = null
)

@Entity(tableName = "project_expenses")
data class ProjectExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val projectId: Int,
    val accountId: Int? = null, // nullable if paid out-of-pocket by a partner
    val paidByPartnerId: Int? = null, // nullable = Me
    val amountPaise: Long = 0L,
    val expenseKind: String = "overhead", // overhead or recoverable
    val dateMillis: Long = System.currentTimeMillis(),
    val note: String? = null
)

@Entity(tableName = "project_partners")
data class ProjectPartnerEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val projectId: Int,
    val name: String,
    val phone: String? = null,
    val shareBps: Int = 0, // basis points, e.g. 6000 = 60.00%, total 10000
    val isSelf: Boolean = false
)
