package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientProjectDao {
    // Clients
    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE ASC, id DESC")
    fun observeClients(): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients ORDER BY name COLLATE NOCASE ASC, id DESC")
    suspend fun getClientsList(): List<ClientEntity>

    @Query("SELECT * FROM clients WHERE id = :id LIMIT 1")
    suspend fun getClientById(id: Int): ClientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClient(client: ClientEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClients(clients: List<ClientEntity>)

    @Update
    suspend fun updateClient(client: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteClient(id: Int)

    // Projects
    @Query("SELECT * FROM client_projects ORDER BY createdAt DESC, id DESC")
    fun observeProjects(): Flow<List<ClientProjectEntity>>

    @Query("SELECT * FROM client_projects ORDER BY createdAt DESC, id DESC")
    suspend fun getProjectsList(): List<ClientProjectEntity>

    @Query("SELECT * FROM client_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Int): ClientProjectEntity?

    @Query("SELECT * FROM client_projects WHERE clientId = :clientId")
    suspend fun getProjectsForClient(clientId: Int): List<ClientProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ClientProjectEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjects(projects: List<ClientProjectEntity>)

    @Update
    suspend fun updateProject(project: ClientProjectEntity)

    @Query("DELETE FROM client_projects WHERE id = :id")
    suspend fun deleteProject(id: Int)

    // Project Payments
    @Query("SELECT * FROM project_payments ORDER BY dateMillis DESC, id DESC")
    fun observeProjectPayments(): Flow<List<ProjectPaymentEntity>>

    @Query("SELECT * FROM project_payments ORDER BY dateMillis DESC, id DESC")
    suspend fun getProjectPaymentsList(): List<ProjectPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: ProjectPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<ProjectPaymentEntity>)

    @Query("SELECT * FROM project_payments WHERE id = :id LIMIT 1")
    suspend fun getPaymentById(id: Int): ProjectPaymentEntity?

    @Query("SELECT * FROM project_payments WHERE projectId = :projectId ORDER BY dateMillis DESC, id DESC")
    suspend fun getPaymentsForProject(projectId: Int): List<ProjectPaymentEntity>

    @Query("SELECT * FROM project_payments WHERE accountId = :accountId")
    suspend fun getPaymentsByAccount(accountId: Int): List<ProjectPaymentEntity>

    @Query("UPDATE project_payments SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointPaymentsAccount(oldAccountId: Int, newAccountId: Int)

    @Query("DELETE FROM project_payments WHERE id = :id")
    suspend fun deletePayment(id: Int)

    @Query("DELETE FROM project_payments WHERE projectId = :projectId")
    suspend fun deletePaymentsForProject(projectId: Int)

    // Project Expenses
    @Query("SELECT * FROM project_expenses ORDER BY dateMillis DESC, id DESC")
    fun observeProjectExpenses(): Flow<List<ProjectExpenseEntity>>

    @Query("SELECT * FROM project_expenses ORDER BY dateMillis DESC, id DESC")
    suspend fun getProjectExpensesList(): List<ProjectExpenseEntity>

    @Query("SELECT * FROM project_expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Int): ProjectExpenseEntity?

    @Query("SELECT * FROM project_expenses WHERE projectId = :projectId ORDER BY dateMillis DESC, id DESC")
    suspend fun getExpensesForProject(projectId: Int): List<ProjectExpenseEntity>

    @Query("SELECT * FROM project_expenses WHERE accountId = :accountId")
    suspend fun getExpensesByAccount(accountId: Int): List<ProjectExpenseEntity>

    @Query("UPDATE project_expenses SET accountId = :newAccountId WHERE accountId = :oldAccountId")
    suspend fun repointExpensesAccount(oldAccountId: Int, newAccountId: Int)

    @Query("UPDATE project_expenses SET accountId = NULL WHERE accountId = :accountId")
    suspend fun clearExpensesAccountRefs(accountId: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ProjectExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ProjectExpenseEntity>)

    @Query("DELETE FROM project_expenses WHERE id = :id")
    suspend fun deleteExpense(id: Int)

    @Query("DELETE FROM project_expenses WHERE projectId = :projectId")
    suspend fun deleteExpensesForProject(projectId: Int)

    // Project Partners
    @Query("SELECT * FROM project_partners ORDER BY isSelf DESC, id ASC")
    fun observeProjectPartners(): Flow<List<ProjectPartnerEntity>>

    @Query("SELECT * FROM project_partners ORDER BY isSelf DESC, id ASC")
    suspend fun getProjectPartnersList(): List<ProjectPartnerEntity>

    @Query("SELECT * FROM project_partners WHERE id = :id LIMIT 1")
    suspend fun getPartnerById(id: Int): ProjectPartnerEntity?

    @Query("SELECT * FROM project_partners WHERE projectId = :projectId ORDER BY isSelf DESC, id ASC")
    suspend fun getPartnersForProject(projectId: Int): List<ProjectPartnerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPartner(partner: ProjectPartnerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPartners(partners: List<ProjectPartnerEntity>)

    @Update
    suspend fun updatePartner(partner: ProjectPartnerEntity)

    @Query("DELETE FROM project_partners WHERE id = :id")
    suspend fun deletePartner(id: Int)

    @Query("DELETE FROM project_partners WHERE projectId = :projectId")
    suspend fun deletePartnersForProject(projectId: Int)

    // Bulk clears for restore/reset
    @Query("DELETE FROM project_payments")
    suspend fun clearAllPayments()

    @Query("DELETE FROM project_expenses")
    suspend fun clearAllExpenses()

    @Query("DELETE FROM project_partners")
    suspend fun clearAllPartners()

    @Query("DELETE FROM client_projects")
    suspend fun clearAllProjects()

    @Query("DELETE FROM clients")
    suspend fun clearAllClients()
}
