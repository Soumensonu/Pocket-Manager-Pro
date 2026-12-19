package com.example.viewmodel

import android.content.Context
import androidx.room.withTransaction
import com.example.data.ClientEntity
import com.example.data.ClientProjectEntity
import com.example.data.PocketDatabase
import com.example.data.ProjectExpenseEntity
import com.example.data.ProjectPartnerEntity
import com.example.data.ProjectPaymentEntity
import com.example.domain.ClientProjectEngine
import com.example.domain.ClientRollupSummary
import com.example.domain.ProjectFinancialSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ClientProjectsSnapshot(
    val clients: List<ClientEntity> = emptyList(),
    val clientRollups: List<ClientRollupSummary> = emptyList(),
    val projects: List<ClientProjectEntity> = emptyList(),
    val projectSummaries: List<ProjectFinancialSummary> = emptyList(),
    val payments: List<ProjectPaymentEntity> = emptyList(),
    val expenses: List<ProjectExpenseEntity> = emptyList(),
    val partners: List<ProjectPartnerEntity> = emptyList()
)

/**
 * Modular state & mutation controller for Group C (Client Profiles, Projects & Partner % Share).
 * Keeps PocketManagerViewModel.kt lean by encapsulating all Room v13 queries and mutations here.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ClientProjectController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val activeDbNameFlow: Flow<String>,
    private val currentDbNameProvider: () -> String,
    private val onToast: (String, ToastKind) -> Unit
) {

    private fun toast(message: String, kind: ToastKind = ToastKind.SUCCESS) {
        onToast(message, kind)
    }

    private fun currentDb(): PocketDatabase =
        PocketDatabase.getDatabase(appContext, currentDbNameProvider())

    val selectedClientId = MutableStateFlow<Int?>(null)
    val selectedProjectId = MutableStateFlow<Int?>(null)

    val snapshot: StateFlow<ClientProjectsSnapshot> = activeDbNameFlow
        .flatMapLatest { dbName ->
            val dao = PocketDatabase.getDatabase(appContext, dbName).clientProjectDao()
            combine(
                dao.observeClients(),
                dao.observeProjects(),
                dao.observeProjectPayments(),
                dao.observeProjectExpenses(),
                dao.observeProjectPartners()
            ) { clients, projects, payments, expenses, partners ->
                val clientMap = clients.associateBy { it.id }
                val projectSummaries = projects.map { project ->
                    ClientProjectEngine.computeProjectSummary(
                        project = project,
                        client = clientMap[project.clientId],
                        allPayments = payments,
                        allExpenses = expenses,
                        allPartners = partners
                    )
                }
                val rollups = ClientProjectEngine.computeClientRollups(clients, projectSummaries)
                ClientProjectsSnapshot(
                    clients = clients,
                    clientRollups = rollups,
                    projects = projects,
                    projectSummaries = projectSummaries,
                    payments = payments,
                    expenses = expenses,
                    partners = partners
                )
            }
        }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ClientProjectsSnapshot()
        )

    fun saveClient(
        editId: Int?,
        name: String,
        phone: String,
        notes: String,
        onSaved: (Int) -> Unit = {}
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onToast("Enter a client name", ToastKind.ERROR)
            return
        }
        scope.launch {
            val dao = currentDb().clientProjectDao()
            val id = if (editId != null) {
                val existing = snapshot.value.clients.find { it.id == editId }
                dao.updateClient(
                    ClientEntity(
                        id = editId,
                        name = cleanName,
                        phone = phone.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null },
                        createdAt = existing?.createdAt ?: System.currentTimeMillis()
                    )
                )
                toast("Client profile updated")
                editId
            } else {
                val newId = dao.insertClient(
                    ClientEntity(
                        name = cleanName,
                        phone = phone.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null }
                    )
                ).toInt()
                toast("Client \"$cleanName\" added")
                newId
            }
            onSaved(id)
        }
    }

    fun deleteClient(clientId: Int) {
        scope.launch {
            val db = currentDb()
            db.withTransaction {
                val dao = db.clientProjectDao()
                val projects = dao.getProjectsForClient(clientId)
                for (proj in projects) {
                    dao.deletePaymentsForProject(proj.id)
                    dao.deleteExpensesForProject(proj.id)
                    dao.deletePartnersForProject(proj.id)
                    dao.deleteProject(proj.id)
                }
                dao.deleteClient(clientId)
            }
            if (selectedClientId.value == clientId) selectedClientId.value = null
            toast("Client and linked projects deleted")
        }
    }

    fun saveProject(
        editId: Int?,
        clientId: Int,
        title: String,
        contractValuePaise: Long,
        status: String,
        hasPartners: Boolean,
        notes: String,
        onSaved: (Int) -> Unit = {}
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) {
            onToast("Enter a project title", ToastKind.ERROR)
            return
        }
        if (clientId <= 0) {
            onToast("Select a client first", ToastKind.ERROR)
            return
        }
        scope.launch {
            val db = currentDb()
            val id = db.withTransaction {
                val dao = db.clientProjectDao()
                val cleanStatus = if (status in setOf("active", "completed", "cancelled")) status else "active"
                val projId = if (editId != null) {
                    val existing = snapshot.value.projects.find { it.id == editId }
                    dao.updateProject(
                        ClientProjectEntity(
                            id = editId,
                            clientId = clientId,
                            title = cleanTitle,
                            contractValuePaise = contractValuePaise.coerceAtLeast(0L),
                            status = cleanStatus,
                            hasPartners = hasPartners,
                            notes = notes.trim().ifBlank { null },
                            createdAt = existing?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                    editId
                } else {
                    dao.insertProject(
                        ClientProjectEntity(
                            clientId = clientId,
                            title = cleanTitle,
                            contractValuePaise = contractValuePaise.coerceAtLeast(0L),
                            status = cleanStatus,
                            hasPartners = hasPartners,
                            notes = notes.trim().ifBlank { null }
                        )
                    ).toInt()
                }
                if (hasPartners) {
                    val existingPartners = dao.getProjectPartnersList().filter { it.projectId == projId }
                    if (existingPartners.isEmpty()) {
                        dao.insertPartner(
                            ProjectPartnerEntity(
                                projectId = projId,
                                name = "Myself (Me)",
                                shareBps = ClientProjectEngine.TOTAL_SHARE_BPS,
                                isSelf = true
                            )
                        )
                    }
                }
                projId
            }
            toast(if (editId != null) "Project updated" else "Project \"$cleanTitle\" created")
            onSaved(id)
        }
    }

    fun deleteProject(projectId: Int) {
        scope.launch {
            val db = currentDb()
            db.withTransaction {
                val dao = db.clientProjectDao()
                dao.deletePaymentsForProject(projectId)
                dao.deleteExpensesForProject(projectId)
                dao.deletePartnersForProject(projectId)
                dao.deleteProject(projectId)
            }
            if (selectedProjectId.value == projectId) selectedProjectId.value = null
            toast("Project deleted")
        }
    }

    fun addPayment(
        projectId: Int,
        accountId: Int,
        amountPaise: Long,
        paymentType: String,
        dateMillis: Long,
        note: String,
        onSaved: () -> Unit = {}
    ) {
        if (amountPaise <= 0L) {
            onToast("Enter a valid payment amount", ToastKind.ERROR)
            return
        }
        val cleanType = if (paymentType in setOf("advance", "milestone", "final", "refund")) paymentType else "milestone"
        scope.launch {
            val dao = currentDb().clientProjectDao()
            dao.insertPayment(
                ProjectPaymentEntity(
                    projectId = projectId,
                    accountId = accountId,
                    amountPaise = amountPaise,
                    paymentType = cleanType,
                    dateMillis = dateMillis,
                    note = note.trim().ifBlank { null }
                )
            )
            toast(
                if (cleanType == "refund") "Refund recorded: −${ClientProjectEngine.formatPaise(amountPaise)}"
                else "Payment recorded: +${ClientProjectEngine.formatPaise(amountPaise)}"
            )
            onSaved()
        }
    }

    fun deletePayment(paymentId: Int) {
        scope.launch {
            currentDb().clientProjectDao().deletePayment(paymentId)
            toast("Payment removed")
        }
    }

    fun addExpense(
        projectId: Int,
        accountId: Int?,
        paidByPartnerId: Int?,
        amountPaise: Long,
        expenseKind: String,
        dateMillis: Long,
        note: String,
        onSaved: () -> Unit = {}
    ) {
        if (amountPaise <= 0L) {
            onToast("Enter a valid expense amount", ToastKind.ERROR)
            return
        }
        val cleanKind = if (expenseKind == "recoverable") "recoverable" else "overhead"
        val effectiveAccountId = if (paidByPartnerId != null) null else accountId
        scope.launch {
            val dao = currentDb().clientProjectDao()
            dao.insertExpense(
                ProjectExpenseEntity(
                    projectId = projectId,
                    accountId = effectiveAccountId,
                    paidByPartnerId = paidByPartnerId,
                    amountPaise = amountPaise,
                    expenseKind = cleanKind,
                    dateMillis = dateMillis,
                    note = note.trim().ifBlank { null }
                )
            )
            toast(
                if (cleanKind == "recoverable") "Recoverable expense added (+receivable)"
                else "Overhead expense recorded"
            )
            onSaved()
        }
    }

    fun deleteExpense(expenseId: Int) {
        scope.launch {
            currentDb().clientProjectDao().deleteExpense(expenseId)
            toast("Expense removed")
        }
    }

    fun savePartner(
        editId: Int?,
        projectId: Int,
        name: String,
        phone: String,
        shareBps: Int,
        isSelf: Boolean,
        onSaved: () -> Unit = {}
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            onToast("Enter partner name", ToastKind.ERROR)
            return
        }
        val clampedBps = shareBps.coerceIn(0, ClientProjectEngine.TOTAL_SHARE_BPS)
        scope.launch {
            val dao = currentDb().clientProjectDao()
            if (editId != null) {
                dao.updatePartner(
                    ProjectPartnerEntity(
                        id = editId,
                        projectId = projectId,
                        name = cleanName,
                        phone = phone.trim().ifBlank { null },
                        shareBps = clampedBps,
                        isSelf = isSelf
                    )
                )
                toast("Partner updated")
            } else {
                dao.insertPartner(
                    ProjectPartnerEntity(
                        projectId = projectId,
                        name = cleanName,
                        phone = phone.trim().ifBlank { null },
                        shareBps = clampedBps,
                        isSelf = isSelf
                    )
                )
                toast("Partner \"$cleanName\" added")
            }
            onSaved()
        }
    }

    fun deletePartner(partnerId: Int) {
        scope.launch {
            currentDb().clientProjectDao().deletePartner(partnerId)
            toast("Partner removed")
        }
    }

    fun splitPartnersEqually(projectId: Int) {
        scope.launch {
            val db = currentDb()
            db.withTransaction {
                val dao = db.clientProjectDao()
                val list = dao.getProjectPartnersList().filter { it.projectId == projectId }
                if (list.isEmpty()) return@withTransaction
                val base = ClientProjectEngine.TOTAL_SHARE_BPS / list.size
                val rem = ClientProjectEngine.TOTAL_SHARE_BPS - (base * list.size)
                val residualIdx = list.indexOfFirst { it.isSelf }.takeIf { it >= 0 } ?: 0
                list.forEachIndexed { idx, p ->
                    val share = if (idx == residualIdx) base + rem else base
                    dao.updatePartner(p.copy(shareBps = share))
                }
            }
            toast("Shares split equally to 100%")
        }
    }
}
