package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ClientEntity
import com.example.data.ClientProjectEntity
import com.example.data.ProjectPartnerEntity
import com.example.domain.ClientProjectEngine
import com.example.domain.FormatUtils
import com.example.domain.ProjectFinancialSummary
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.ClientProjectController
import com.example.viewmodel.PocketManagerViewModel

private val CpEmeraldBg = Color(0xFF0B1A16)
private val CpEmeraldCard = Color(0xFF102620)
private val CpEmeraldBorder = Color(0xFF21463B)
private val CpMint = Color(0xFF52E0A1)
private val CpMintSoft = Color(0xFFA7EED0)
private val CpAmber = Color(0xFFF3B755)
private val CpCoral = Color(0xFFFF7A6E)

@Composable
fun ClientProjectsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val controller = viewModel.clientProjectController
    val snap by controller.snapshot.collectAsStateWithLifecycle()
    val selectedClientId by controller.selectedClientId.collectAsStateWithLifecycle()
    val selectedProjectId by controller.selectedProjectId.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("projects") } // projects, clients

    var showClientModal by remember { mutableStateOf(false) }
    var editingClient by remember { mutableStateOf<ClientEntity?>(null) }

    var showProjectModal by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ClientProjectEntity?>(null) }
    var presetClientId by remember { mutableStateOf<Int?>(null) }

    val selectedProjectSummary = selectedProjectId?.let { pid ->
        snap.projectSummaries.find { it.project.id == pid }
    }
    val selectedClientRollup = selectedClientId?.let { cid ->
        snap.clientRollups.find { it.client.id == cid }
    }

    if (selectedProjectSummary != null) {
        BackHandler { controller.selectedProjectId.value = null }
        ProjectDetailView(
            summary = selectedProjectSummary,
            state = state,
            controller = controller,
            onBack = { controller.selectedProjectId.value = null },
            onEditProject = {
                editingProject = selectedProjectSummary.project
                presetClientId = selectedProjectSummary.project.clientId
                showProjectModal = true
            }
        )
    } else if (selectedClientRollup != null) {
        BackHandler { controller.selectedClientId.value = null }
        val clientProjects = snap.projectSummaries.filter { it.project.clientId == selectedClientRollup.client.id }
        ClientProfileView(
            rollup = selectedClientRollup,
            projects = clientProjects,
            onBack = { controller.selectedClientId.value = null },
            onEditClient = {
                editingClient = selectedClientRollup.client
                showClientModal = true
            },
            onDeleteClient = { controller.deleteClient(selectedClientRollup.client.id) },
            onAddProject = {
                editingProject = null
                presetClientId = selectedClientRollup.client.id
                showProjectModal = true
            },
            onOpenProject = { projId -> controller.selectedProjectId.value = projId }
        )
    } else {
        // Overview: Clients & Projects Hub
        val totalContractPaise = snap.projectSummaries.sumOf { it.project.contractValuePaise }
        val totalRemainingPaise = snap.projectSummaries.sumOf { it.remainingReceivablePaise }
        val totalProfitPaise = snap.projectSummaries.sumOf { it.netProfitPaise }
        val activeProjectsCount = snap.projects.count { it.status == "active" }

        PocketSpeedDialFab(
            fabTestTag = "add_client_project_fab",
            contentDescription = if (activeTab == "clients") "Add client" else "Add project",
            onDirectClick = {
                if (activeTab == "clients" || snap.clients.isEmpty()) {
                    editingClient = null
                    showClientModal = true
                } else {
                    editingProject = null
                    presetClientId = snap.clients.firstOrNull()?.id
                    showProjectModal = true
                }
            }
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 2x2 Dark-Emerald KPI Strip
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                CpMetricCard(
                    label = "TOTAL CONTRACT",
                    value = ClientProjectEngine.formatPaise(totalContractPaise),
                    sub = "$activeProjectsCount active projects",
                    accent = CpMint,
                    modifier = Modifier.weight(1f)
                )
                CpMetricCard(
                    label = "REMAINING DUE",
                    value = ClientProjectEngine.formatPaise(totalRemainingPaise),
                    sub = "${snap.clients.size} clients",
                    accent = if (totalRemainingPaise > 0L) CpAmber else CpMint,
                    modifier = Modifier.weight(1f)
                )
            }
            CpMetricCard(
                label = "TOTAL NET PROFIT",
                value = ClientProjectEngine.formatPaise(totalProfitPaise, signed = true),
                sub = "Total Received minus Overhead expenses",
                accent = if (totalProfitPaise >= 0L) CpMint else CpCoral,
                modifier = Modifier.fillMaxWidth()
            )

            // Action Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentedControl(
                    value = activeTab,
                    onChange = { activeTab = it },
                    options = listOf(
                        SegmentOption("projects", "Projects (${snap.projects.size})"),
                        SegmentOption("clients", "Clients (${snap.clients.size})")
                    )
                )
                TextButton(
                    onClick = {
                        editingClient = null
                        showClientModal = true
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_add_client_btn")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = CpMint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Client", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = CpMint)
                }
            }

            if (activeTab == "clients") {
                if (snap.clientRollups.isEmpty()) {
                    CpEmptyPanel(
                        title = "No clients yet",
                        subtitle = "Add your first client profile (with phonebook pick) to start tracking contracts, advances & partner shares.",
                        ctaLabel = "Add Client",
                        onCta = {
                            editingClient = null
                            showClientModal = true
                        }
                    )
                } else {
                    snap.clientRollups.forEach { rollup ->
                        ClientSummaryCard(
                            name = rollup.client.name,
                            phone = rollup.client.phone,
                            projectCount = rollup.projectCount,
                            contractPaise = rollup.totalContractPaise,
                            remainingPaise = rollup.totalRemainingPaise,
                            profitPaise = rollup.totalProfitPaise,
                            onClick = { controller.selectedClientId.value = rollup.client.id },
                            modifier = Modifier.testTag("client_card_${rollup.client.id}")
                        )
                    }
                }
            } else {
                if (snap.projectSummaries.isEmpty()) {
                    CpEmptyPanel(
                        title = if (snap.clients.isEmpty()) "Start with a client" else "No projects yet",
                        subtitle = if (snap.clients.isEmpty()) {
                            "Create a client profile first, then add projects with milestones, overhead/recoverable expenses, and optional partner splits."
                        } else {
                            "Add a project to track contract value, advances, recoverable expenses, and partner profit shares."
                        },
                        ctaLabel = if (snap.clients.isEmpty()) "Add Client" else "Add Project",
                        onCta = {
                            if (snap.clients.isEmpty()) {
                                editingClient = null
                                showClientModal = true
                            } else {
                                editingProject = null
                                presetClientId = snap.clients.firstOrNull()?.id
                                showProjectModal = true
                            }
                        }
                    )
                } else {
                    snap.projectSummaries.forEach { summary ->
                        ProjectSummaryCard(
                            summary = summary,
                            onClick = { controller.selectedProjectId.value = summary.project.id },
                            modifier = Modifier.testTag("project_card_${summary.project.id}")
                        )
                    }
                }
            }
        }
    }

    // Add / Edit Client Dialog (with native PickContact() auto-fill)
    if (showClientModal) {
        ClientFormDialog(
            editing = editingClient,
            onDismiss = {
                showClientModal = false
                editingClient = null
            },
            onSave = { name, phone, notes ->
                controller.saveClient(
                    editId = editingClient?.id,
                    name = name,
                    phone = phone,
                    notes = notes
                ) {
                    showClientModal = false
                    editingClient = null
                }
            }
        )
    }

    // Add / Edit Project Dialog
    if (showProjectModal) {
        ProjectFormDialog(
            editing = editingProject,
            clients = snap.clients,
            presetClientId = presetClientId,
            onDismiss = {
                showProjectModal = false
                editingProject = null
            },
            onSave = { clientId, title, contractPaise, status, hasPartners, notes ->
                controller.saveProject(
                    editId = editingProject?.id,
                    clientId = clientId,
                    title = title,
                    contractValuePaise = contractPaise,
                    status = status,
                    hasPartners = hasPartners,
                    notes = notes
                ) { savedId ->
                    showProjectModal = false
                    editingProject = null
                    controller.selectedProjectId.value = savedId
                }
            }
        )
    }
}

@Composable
private fun ClientProfileView(
    rollup: com.example.domain.ClientRollupSummary,
    projects: List<ProjectFinancialSummary>,
    onBack: () -> Unit,
    onEditClient: () -> Unit,
    onDeleteClient: () -> Unit,
    onAddProject: () -> Unit,
    onOpenProject: (Int) -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("client_profile_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CpMint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rollup.client.name,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!rollup.client.phone.isNullOrBlank()) {
                    Text(rollup.client.phone!!, fontFamily = PlusJakartaFontFamily, fontSize = 12.sp, color = CpMintSoft)
                }
            }
            IconButton(onClick = onEditClient) {
                Icon(Icons.Default.Edit, contentDescription = "Edit client", tint = CpMint)
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete client", tint = CpCoral)
            }
        }

        if (!rollup.client.notes.isNullOrBlank()) {
            Text(
                text = rollup.client.notes!!,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.sp,
                color = CpMintSoft.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CpEmeraldCard)
                    .border(1.dp, CpEmeraldBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CpMetricCard(
                label = "TOTAL CONTRACT",
                value = ClientProjectEngine.formatPaise(rollup.totalContractPaise),
                sub = "${rollup.projectCount} projects",
                accent = CpMint,
                modifier = Modifier.weight(1f)
            )
            CpMetricCard(
                label = "REMAINING DUE",
                value = ClientProjectEngine.formatPaise(rollup.totalRemainingPaise),
                sub = "Received ${ClientProjectEngine.formatPaise(rollup.totalReceivedPaise)}",
                accent = if (rollup.totalRemainingPaise > 0L) CpAmber else CpMint,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = onAddProject,
            colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("client_add_project_btn")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Project for ${rollup.client.name}", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
        }

        if (projects.isEmpty()) {
            CpEmptyPanel(
                title = "No projects for this client",
                subtitle = "Tap Add Project above to track contract value, advances, expenses, and partner splits.",
                ctaLabel = "Add Project",
                onCta = onAddProject
            )
        } else {
            projects.forEach { summary ->
                ProjectSummaryCard(
                    summary = summary,
                    onClick = { onOpenProject(summary.project.id) }
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = CpEmeraldBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text("Delete Client?", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Deletes \"${rollup.client.name}\" along with all ${rollup.projectCount} linked projects, payments, expenses, and partner entries.",
                    color = CpAmber
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteClient()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Delete", color = CpCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = CpMintSoft)
                }
            }
        )
    }
}

@Composable
private fun ProjectDetailView(
    summary: ProjectFinancialSummary,
    state: AppUiState,
    controller: ClientProjectController,
    onBack: () -> Unit,
    onEditProject: () -> Unit
) {
    val p = summary.project
    var showAddPayment by remember { mutableStateOf(false) }
    var showAddExpense by remember { mutableStateOf(false) }
    var showPartnerModal by remember { mutableStateOf(false) }
    var editingPartner by remember { mutableStateOf<ProjectPartnerEntity?>(null) }
    var confirmDeleteProject by remember { mutableStateOf(false) }

    val accountNameMap = remember(state.accounts) { state.accounts.associate { it.id to it.name } }
    val partnerNameMap = remember(summary.partners) { summary.partners.associate { it.id to it.name } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("project_detail_back_btn")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CpMint)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p.title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${summary.client?.name ?: "Client"} · ${p.status.replaceFirstChar { it.titlecase() }}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = CpMintSoft
                )
            }
            IconButton(onClick = onEditProject) {
                Icon(Icons.Default.Edit, contentDescription = "Edit project", tint = CpMint)
            }
            IconButton(onClick = { confirmDeleteProject = true }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = CpCoral)
            }
        }

        // Exact Paise KPIs
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CpMetricCard(
                label = "CONTRACT VALUE",
                value = ClientProjectEngine.formatPaise(p.contractValuePaise),
                sub = "Received ${ClientProjectEngine.formatPaise(summary.totalReceivedPaise)}",
                accent = CpMint,
                modifier = Modifier.weight(1f)
            )
            CpMetricCard(
                label = "REMAINING DUE",
                value = ClientProjectEngine.formatPaise(summary.remainingReceivablePaise),
                sub = "+ Recov ${ClientProjectEngine.formatPaise(summary.recoverableTotalPaise)}",
                accent = if (summary.remainingReceivablePaise > 0L) CpAmber else CpMint,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CpMetricCard(
                label = "OVERHEAD",
                value = ClientProjectEngine.formatPaise(summary.overheadTotalPaise),
                sub = "Recov: ${ClientProjectEngine.formatPaise(summary.recoverableTotalPaise)}",
                accent = CpCoral,
                modifier = Modifier.weight(1f)
            )
            CpMetricCard(
                label = "NET PROFIT",
                value = ClientProjectEngine.formatPaise(summary.netProfitPaise, signed = true),
                sub = "Proj: ${ClientProjectEngine.formatPaise(summary.projectedProfitPaise, signed = true)}",
                accent = if (summary.netProfitPaise >= 0L) CpMint else CpCoral,
                modifier = Modifier.weight(1f)
            )
        }

        // Payments Section
        CpSectionCard(
            title = "Advances & Milestones (${summary.payments.size})",
            actionLabel = "+ Payment",
            onAction = { showAddPayment = true },
            actionTag = "project_add_payment_btn"
        ) {
            if (summary.payments.isEmpty()) {
                Text("No advances or milestones recorded yet.", fontSize = 12.sp, color = CpMintSoft.copy(alpha = 0.7f))
            } else {
                summary.payments.forEach { pay ->
                    val isRefund = pay.paymentType == "refund"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CpEmeraldBg)
                            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pay.paymentType.replaceFirstChar { it.titlecase() },
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = Color.White
                            )
                            Text(
                                text = listOfNotNull(
                                    ClientProjectEngine.formatDateMillis(pay.dateMillis),
                                    accountNameMap[pay.accountId],
                                    pay.note
                                ).joinToString(" · "),
                                fontSize = 10.5.sp,
                                color = CpMintSoft.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (isRefund) "−${ClientProjectEngine.formatPaise(pay.amountPaise)}"
                            else "+${ClientProjectEngine.formatPaise(pay.amountPaise)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isRefund) CpCoral else CpMint
                        )
                        IconButton(onClick = { controller.deletePayment(pay.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete payment", tint = CpCoral.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Expenses Section (Overhead vs Recoverable)
        CpSectionCard(
            title = "Project Expenses (${summary.expenses.size})",
            actionLabel = "+ Expense",
            onAction = { showAddExpense = true },
            actionTag = "project_add_expense_btn"
        ) {
            if (summary.expenses.isEmpty()) {
                Text("No overhead or recoverable expenses yet.", fontSize = 12.sp, color = CpMintSoft.copy(alpha = 0.7f))
            } else {
                summary.expenses.forEach { exp ->
                    val isRecov = exp.expenseKind == "recoverable"
                    val paidByLabel = exp.paidByPartnerId?.let { partnerNameMap[it] ?: "Partner" }
                        ?: (exp.accountId?.let { accountNameMap[it] } ?: "Me")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CpEmeraldBg)
                            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRecov) "Recoverable · $paidByLabel" else "Overhead · $paidByLabel",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = if (isRecov) CpAmber else Color.White
                            )
                            Text(
                                text = listOfNotNull(
                                    ClientProjectEngine.formatDateMillis(exp.dateMillis),
                                    exp.note
                                ).joinToString(" · "),
                                fontSize = 10.5.sp,
                                color = CpMintSoft.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = ClientProjectEngine.formatPaise(exp.amountPaise),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isRecov) CpAmber else CpCoral
                        )
                        IconButton(onClick = { controller.deleteExpense(exp.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = CpCoral.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Partners & Final Settlement Section (only when Has Partners? is ON)
        if (p.hasPartners) {
            CpSectionCard(
                title = "Partner % Share & Settlement",
                actionLabel = "+ Partner",
                onAction = {
                    editingPartner = null
                    showPartnerModal = true
                },
                actionTag = "project_add_partner_btn"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Allocated: ${ClientProjectEngine.shareBpsToDisplay(summary.partnerShareTotalBps)}",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (summary.hasValidPartnerSplit) CpMint else CpAmber
                    )
                    if (summary.partners.size >= 2) {
                        TextButton(
                            onClick = { controller.splitPartnersEqually(p.id) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Split Equally (100%)", fontSize = 11.sp, color = CpMint)
                        }
                    }
                }
                if (!summary.hasValidPartnerSplit) {
                    Text(
                        text = "Partner shares currently total ${ClientProjectEngine.shareBpsToDisplay(summary.partnerShareTotalBps)}. Adjust to 100% for exact final settlement.",
                        fontSize = 11.sp,
                        color = CpAmber
                    )
                }
                summary.partnerSettlements.forEach { line ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CpEmeraldBg)
                            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${line.partner.name} (${ClientProjectEngine.shareBpsToDisplay(line.partner.shareBps)})",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color.White
                                )
                                if (!line.partner.phone.isNullOrBlank()) {
                                    Text(line.partner.phone!!, fontSize = 10.5.sp, color = CpMintSoft.copy(alpha = 0.72f))
                                }
                            }
                            IconButton(onClick = {
                                editingPartner = line.partner
                                showPartnerModal = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit partner", tint = CpMint, modifier = Modifier.size(16.dp))
                            }
                            if (!line.partner.isSelf || summary.partners.size > 1) {
                                IconButton(onClick = { controller.deletePartner(line.partner.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete partner", tint = CpCoral, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        CpLine("Out-of-pocket reimbursement", ClientProjectEngine.formatPaise(line.totalReimbursementPaise), CpAmber)
                        CpLine("Profit share (${ClientProjectEngine.shareBpsToDisplay(line.partner.shareBps)})", ClientProjectEngine.formatPaise(line.profitSharePaise, signed = true), if (line.profitSharePaise >= 0L) CpMint else CpCoral)
                        HorizontalDivider(color = CpEmeraldBorder)
                        CpLine("Total Payout", ClientProjectEngine.formatPaise(line.totalPayoutPaise, signed = true), Color.White)
                    }
                }
            }
        }
    }

    if (showAddPayment) {
        ProjectPaymentDialog(
            accounts = state.accounts,
            onDismiss = { showAddPayment = false },
            onSave = { accountId, paise, type, note ->
                controller.addPayment(p.id, accountId, paise, type, System.currentTimeMillis(), note) {
                    showAddPayment = false
                }
            }
        )
    }

    if (showAddExpense) {
        ProjectExpenseDialog(
            accounts = state.accounts,
            partners = if (p.hasPartners) summary.partners else emptyList(),
            onDismiss = { showAddExpense = false },
            onSave = { accountId, partnerId, paise, kind, note ->
                controller.addExpense(p.id, accountId, partnerId, paise, kind, System.currentTimeMillis(), note) {
                    showAddExpense = false
                }
            }
        )
    }

    if (showPartnerModal) {
        PartnerFormDialog(
            editing = editingPartner,
            onDismiss = {
                showPartnerModal = false
                editingPartner = null
            },
            onSave = { name, phone, shareBps, isSelf ->
                controller.savePartner(editingPartner?.id, p.id, name, phone, shareBps, isSelf) {
                    showPartnerModal = false
                    editingPartner = null
                }
            }
        )
    }

    if (confirmDeleteProject) {
        AlertDialog(
            onDismissRequest = { confirmDeleteProject = false },
            containerColor = CpEmeraldBg,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            title = { Text("Delete Project?", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
            text = { Text("Deletes \"${p.title}\" and all its payments, expenses, and partner records.", color = CpAmber) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteProject = false
                    controller.deleteProject(p.id)
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Delete", color = CpCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteProject = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = CpMintSoft)
                }
            }
        )
    }
}

@Composable
private fun ClientSummaryCard(
    name: String,
    phone: String?,
    projectCount: Int,
    contractPaise: Long,
    remainingPaise: Long,
    profitPaise: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(CpEmeraldCard)
            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(CpMint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.BusinessCenter, contentDescription = name, tint = CpMint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = listOfNotNull(phone, "$projectCount projects").joinToString(" · "),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = CpMintSoft.copy(alpha = 0.8f)
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = CpMint)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Contract ${ClientProjectEngine.formatPaise(contractPaise)}", fontSize = 11.sp, color = CpMintSoft)
            Text("Due ${ClientProjectEngine.formatPaise(remainingPaise)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (remainingPaise > 0L) CpAmber else CpMint)
            Text("Profit ${ClientProjectEngine.formatPaise(profitPaise, signed = true)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (profitPaise >= 0L) CpMint else CpCoral)
        }
    }
}

@Composable
private fun ProjectSummaryCard(
    summary: ProjectFinancialSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = summary.project
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(CpEmeraldCard)
            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(p.title, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${summary.client?.name ?: "Client"} · ${p.status.replaceFirstChar { it.titlecase() }}" +
                        if (p.hasPartners) " · ${summary.partners.size} partners" else "",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = CpMintSoft.copy(alpha = 0.8f)
                )
            }
            Text(
                text = ClientProjectEngine.formatPaise(p.contractValuePaise),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = CpMint
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Recd: ${ClientProjectEngine.formatPaise(summary.totalReceivedPaise)}", fontSize = 11.sp, color = CpMintSoft)
            Text("Due: ${ClientProjectEngine.formatPaise(summary.remainingReceivablePaise)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (summary.remainingReceivablePaise > 0L) CpAmber else CpMint)
            Text("Net: ${ClientProjectEngine.formatPaise(summary.netProfitPaise, signed = true)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (summary.netProfitPaise >= 0L) CpMint else CpCoral)
        }
    }
}

@Composable
private fun ClientFormDialog(
    editing: ClientEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, notes: String) -> Unit
) {
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var phone by remember(editing?.id) { mutableStateOf(editing?.phone ?: "") }
    var notes by remember(editing?.id) { mutableStateOf(editing?.notes ?: "") }
    val launchPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedName.isNotBlank()) name = pickedName
        if (pickedPhone.isNotBlank()) phone = pickedPhone
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CpEmeraldBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(if (editing != null) "Edit Client Profile" else "Add Client Profile", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = launchPicker,
                    colors = ButtonDefaults.buttonColors(containerColor = CpMint.copy(alpha = 0.16f), contentColor = CpMint),
                    border = BorderStroke(1.dp, CpMint.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("client_pick_contact_btn")
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick from Phone Contacts", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                PocketField(label = "Client Name") {
                    PocketInput(value = name, onValueChange = { name = it }, placeholder = "e.g. Acme Studio", capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
                }
                PocketField(label = "Phone (optional)") {
                    PocketInput(value = phone, onValueChange = { phone = it }, placeholder = "+91...", keyboardType = KeyboardType.Phone, autoCapitalize = false, imeAction = ImeAction.Next)
                }
                PocketField(label = "Notes (optional)") {
                    PocketInput(value = notes, onValueChange = { notes = it }, placeholder = "Billing details or preferences", singleLine = false, imeAction = ImeAction.Done)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_client_btn")
            ) {
                Text("Save", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = CpMintSoft)
            }
        }
    )
}

@Composable
private fun ProjectFormDialog(
    editing: ClientProjectEntity?,
    clients: List<ClientEntity>,
    presetClientId: Int?,
    onDismiss: () -> Unit,
    onSave: (clientId: Int, title: String, contractPaise: Long, status: String, hasPartners: Boolean, notes: String) -> Unit
) {
    var clientId by remember(editing?.id, presetClientId) {
        mutableStateOf(editing?.clientId ?: presetClientId ?: clients.firstOrNull()?.id ?: 0)
    }
    var title by remember(editing?.id) { mutableStateOf(editing?.title ?: "") }
    var contractStr by remember(editing?.id) {
        mutableStateOf(editing?.contractValuePaise?.let { ClientProjectEngine.paiseToEditableString(it) } ?: "")
    }
    var status by remember(editing?.id) { mutableStateOf(editing?.status ?: "active") }
    var hasPartners by remember(editing?.id) { mutableStateOf(editing?.hasPartners ?: false) }
    var notes by remember(editing?.id) { mutableStateOf(editing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CpEmeraldBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(if (editing != null) "Edit Project" else "New Client Project", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Client") {
                    PocketSelect(
                        value = clientId,
                        onValueChange = { clientId = it },
                        options = clients.map { SelectOption(it.id, it.name) }
                    )
                }
                PocketField(label = "Project Title") {
                    PocketInput(value = title, onValueChange = { title = it }, placeholder = "e.g. Website Redesign Phase 1", capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
                }
                PocketField(label = "Contract Value") {
                    PocketMoneyInput(value = contractStr, onValueChange = { contractStr = it }, imeAction = ImeAction.Next)
                }
                PocketField(label = "Status") {
                    PocketSelect(
                        value = status,
                        onValueChange = { status = it },
                        options = listOf(
                            SelectOption("active", "Active"),
                            SelectOption("completed", "Completed"),
                            SelectOption("cancelled", "Cancelled")
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Has Partners?", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                        Text("Track % profit share & reimbursements", fontSize = 10.5.sp, color = CpMintSoft.copy(alpha = 0.78f))
                    }
                    Switch(
                        checked = hasPartners,
                        onCheckedChange = { hasPartners = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpEmeraldBg, checkedTrackColor = CpMint),
                        modifier = Modifier.testTag("project_has_partners_switch")
                    )
                }
                PocketField(label = "Notes (optional)") {
                    PocketInput(value = notes, onValueChange = { notes = it }, placeholder = "Scope, milestones, terms", singleLine = false, imeAction = ImeAction.Done)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(clientId, title, ClientProjectEngine.parsePaiseInput(contractStr), status, hasPartners, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_project_btn")
            ) {
                Text("Save", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = CpMintSoft)
            }
        }
    )
}

@Composable
private fun ProjectPaymentDialog(
    accounts: List<com.example.domain.AccountBalance>,
    onDismiss: () -> Unit,
    onSave: (accountId: Int, paise: Long, type: String, note: String) -> Unit
) {
    var amountStr by remember { mutableStateOf("") }
    var paymentType by remember { mutableStateOf("advance") }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: 1) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CpEmeraldBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Record Project Payment", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Payment Type") {
                    PocketSelect(
                        value = paymentType,
                        onValueChange = { paymentType = it },
                        options = listOf(
                            SelectOption("advance", "Advance"),
                            SelectOption("milestone", "Milestone"),
                            SelectOption("final", "Final"),
                            SelectOption("refund", "Refund (−)")
                        )
                    )
                }
                PocketField(label = "Amount") {
                    PocketMoneyInput(value = amountStr, onValueChange = { amountStr = it }, imeAction = ImeAction.Next)
                }
                PocketField(label = "Account") {
                    PocketSelect(
                        value = accountId,
                        onValueChange = { accountId = it },
                        options = accounts.map { SelectOption(it.id, it.name) }
                    )
                }
                PocketField(label = "Note (optional)") {
                    PocketInput(value = note, onValueChange = { note = it }, placeholder = "e.g. Phase 1 sign-off", imeAction = ImeAction.Done)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(accountId, ClientProjectEngine.parsePaiseInput(amountStr), paymentType, note) },
                colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = CpMintSoft)
            }
        }
    )
}

@Composable
private fun ProjectExpenseDialog(
    accounts: List<com.example.domain.AccountBalance>,
    partners: List<ProjectPartnerEntity>,
    onDismiss: () -> Unit,
    onSave: (accountId: Int?, partnerId: Int?, paise: Long, kind: String, note: String) -> Unit
) {
    var amountStr by remember { mutableStateOf("") }
    var expenseKind by remember { mutableStateOf("overhead") }
    var paidByPartnerId by remember { mutableStateOf<Int?>(null) }
    var accountId by remember { mutableStateOf<Int?>(accounts.firstOrNull()?.id) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CpEmeraldBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Add Project Expense", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Expense Kind") {
                    PocketSelect(
                        value = expenseKind,
                        onValueChange = { expenseKind = it },
                        options = listOf(
                            SelectOption("overhead", "Overhead (reduces profit)"),
                            SelectOption("recoverable", "Recoverable (billed to client)")
                        )
                    )
                }
                PocketField(label = "Amount") {
                    PocketMoneyInput(value = amountStr, onValueChange = { amountStr = it }, imeAction = ImeAction.Next)
                }
                if (partners.isNotEmpty()) {
                    PocketField(label = "Paid By") {
                        val opts = listOf(SelectOption<Int?>(null, "Myself / My Account")) +
                            partners.map { SelectOption<Int?>(it.id, it.name) }
                        PocketSelect(
                            value = paidByPartnerId,
                            onValueChange = { paidByPartnerId = it },
                            options = opts
                        )
                    }
                }
                if (paidByPartnerId == null && accounts.isNotEmpty()) {
                    PocketField(label = "Account") {
                        PocketSelect(
                            value = accountId,
                            onValueChange = { accountId = it },
                            options = accounts.map { SelectOption<Int?>(it.id, it.name) }
                        )
                    }
                }
                PocketField(label = "Note (optional)") {
                    PocketInput(value = note, onValueChange = { note = it }, placeholder = "e.g. Domain, travel, contractor", imeAction = ImeAction.Done)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(accountId, paidByPartnerId, ClientProjectEngine.parsePaiseInput(amountStr), expenseKind, note) },
                colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = CpMintSoft)
            }
        }
    )
}

@Composable
private fun PartnerFormDialog(
    editing: ProjectPartnerEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, shareBps: Int, isSelf: Boolean) -> Unit
) {
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var phone by remember(editing?.id) { mutableStateOf(editing?.phone ?: "") }
    var shareStr by remember(editing?.id) {
        mutableStateOf(editing?.shareBps?.let { ClientProjectEngine.shareBpsToInput(it) } ?: "")
    }
    var isSelf by remember(editing?.id) { mutableStateOf(editing?.isSelf ?: false) }
    val launchPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedName.isNotBlank()) name = pickedName
        if (pickedPhone.isNotBlank()) phone = pickedPhone
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CpEmeraldBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(if (editing != null) "Edit Partner" else "Add Partner", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = launchPicker,
                    colors = ButtonDefaults.buttonColors(containerColor = CpMint.copy(alpha = 0.16f), contentColor = CpMint),
                    border = BorderStroke(1.dp, CpMint.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pick from Phone Contacts", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                PocketField(label = "Partner Name") {
                    PocketInput(value = name, onValueChange = { name = it }, placeholder = "e.g. Rohan Roy", capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
                }
                PocketField(label = "Phone (optional)") {
                    PocketInput(value = phone, onValueChange = { phone = it }, placeholder = "+91...", keyboardType = KeyboardType.Phone, autoCapitalize = false, imeAction = ImeAction.Next)
                }
                PocketField(label = "Profit Share (%)") {
                    PocketInput(
                        value = shareStr,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) shareStr = clean
                        },
                        placeholder = "e.g. 40 or 33.33",
                        keyboardType = KeyboardType.Decimal,
                        autoCapitalize = false,
                        imeAction = ImeAction.Done
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("This is Me (Self)", fontSize = 12.5.sp, color = Color.White)
                    Switch(
                        checked = isSelf,
                        onCheckedChange = { isSelf = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = CpEmeraldBg, checkedTrackColor = CpMint)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, ClientProjectEngine.percentToShareBps(shareStr), isSelf) },
                colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", color = CpMintSoft)
            }
        }
    )
}

@Composable
private fun CpMetricCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CpEmeraldCard)
            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, letterSpacing = 0.7.sp, color = CpMintSoft.copy(alpha = 0.8f))
        Text(value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, fontFamily = PlusJakartaFontFamily, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CpSectionCard(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CpEmeraldCard)
            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp).testTag(actionTag)) {
                Text(actionLabel, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = CpMint)
            }
        }
        content()
    }
}

@Composable
private fun CpEmptyPanel(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCta: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CpEmeraldCard)
            .border(1.dp, CpEmeraldBorder, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.BusinessCenter, contentDescription = null, tint = CpMint, modifier = Modifier.size(34.dp))
        Text(title, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
        Text(subtitle, fontFamily = PlusJakartaFontFamily, fontSize = 12.sp, color = CpMintSoft.copy(alpha = 0.8f))
        Button(
            onClick = onCta,
            colors = ButtonDefaults.buttonColors(containerColor = CpMint, contentColor = CpEmeraldBg),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(ctaLabel, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CpLine(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = CpMintSoft.copy(alpha = 0.8f))
        Text(value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = valueColor)
    }
}
