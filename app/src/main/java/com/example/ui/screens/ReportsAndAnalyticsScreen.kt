package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ClientProjectReportBuilder
import com.example.domain.FormatUtils
import com.example.domain.ReportFilterState
import com.example.domain.ReportKpiCard
import com.example.domain.ReportKpiTone
import com.example.domain.ReportModule
import com.example.domain.ReportPdfGenerator
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel

private val ReportEmeraldSurface = Color(0xFF0B1A16)
private val ReportEmeraldElevated = Color(0xFF102A23)
private val ReportMintAccent = Color(0xFF52E0A1)
private val ReportMintSoft = Color(0xFFA7EED0)

private fun iconForReportModule(module: ReportModule, isBusiness: Boolean): ImageVector = when (module) {
    ReportModule.EXECUTIVE -> Icons.Default.Dashboard
    ReportModule.TRANSACTIONS -> Icons.Default.ReceiptLong
    ReportModule.CATEGORY_SUBCATEGORY -> Icons.Default.Category
    ReportModule.ACCOUNT_STATEMENT -> Icons.Default.AccountBalance
    ReportModule.MEMBER_BENEFICIARY -> if (isBusiness) Icons.Default.BusinessCenter else Icons.Default.People
    ReportModule.MONTHLY_CASHFLOW -> Icons.Default.TrendingUp
    ReportModule.MERCHANT_PARTY -> Icons.Default.Storefront
    ReportModule.TAX_EMI_INSURANCE -> Icons.Default.Shield
    ReportModule.SAVINGS_GOAL_LIFECYCLE -> Icons.Default.Savings
    ReportModule.SPLIT_SETTLEMENT -> Icons.Default.Groups
    ReportModule.BUDGETS_VS_ACTUAL -> Icons.Default.PieChart
    ReportModule.DEBTS_DUES -> Icons.Default.RequestQuote
    ReportModule.RECURRING_BILLS -> Icons.Default.EventRepeat
    ReportModule.CHECKLISTS_TASKS -> Icons.Default.Checklist
    ReportModule.CREDIT_CARD_FEES -> Icons.Default.CreditCard
    ReportModule.LOAN_INTEREST_LEDGER -> Icons.Default.Percent
    ReportModule.MEDIATOR_LOANS -> Icons.Default.SwapHoriz
    ReportModule.CLIENT_PROJECTS -> Icons.Default.BusinessCenter
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    val isBusiness = state.activeProfile.isBusinessOrWorkWorkspace()

    val availableModules = remember(state.featureFlags) {
        ReportModule.entries.filter { state.featureFlags.isReportEnabled(it) }
    }
    var selectedModule by remember { mutableStateOf(ReportModule.EXECUTIVE) }
    LaunchedEffect(availableModules) {
        if (selectedModule !in availableModules) {
            selectedModule = availableModules.firstOrNull() ?: ReportModule.EXECUTIVE
        }
    }
    var periodPreset by remember { mutableStateOf("all") } // all, month, 30d, 90d
    var moduleMenuExpanded by remember { mutableStateOf(false) }

    // Contextual secondary filter state
    var filterAccountId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }
    var filterCategoryId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }
    var filterMemberId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }
    var filterGoalId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }
    var filterClientId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }
    val clientProjectsSnap by viewModel.clientProjectController.snapshot.collectAsStateWithLifecycle()

    val today = FormatUtils.todayStr()
    val (dateFrom, dateTo) = remember(periodPreset, today) {
        when (periodPreset) {
            "month" -> "${today.take(7)}-01" to today
            "30d" -> FormatUtils.addDays(today, -29) to today
            "90d" -> FormatUtils.addDays(today, -89) to today
            else -> "" to ""
        }
    }

    val activeFilter = remember(selectedModule, filterAccountId, filterCategoryId, filterMemberId, filterGoalId) {
        ReportFilterState(
            accountId = if (selectedModule == ReportModule.ACCOUNT_STATEMENT || selectedModule == ReportModule.TRANSACTIONS) filterAccountId else null,
            categoryId = if (selectedModule == ReportModule.CATEGORY_SUBCATEGORY) filterCategoryId else null,
            memberId = if (selectedModule == ReportModule.MEMBER_BENEFICIARY) filterMemberId else null,
            goalId = if (selectedModule == ReportModule.SAVINGS_GOAL_LIFECYCLE) filterGoalId else null
        )
    }

    val reportData = remember(state, selectedModule, dateFrom, dateTo, activeFilter, clientProjectsSnap, filterClientId) {
        if (selectedModule == ReportModule.CLIENT_PROJECTS) {
            val periodLabel = if (dateFrom.isBlank() && dateTo.isBlank()) "All time"
            else "${FormatUtils.formatDate(dateFrom)} – ${FormatUtils.formatDate(dateTo)}"
            ClientProjectReportBuilder.buildReport(
                module = selectedModule,
                displayTitle = selectedModule.displayTitle(isBusiness),
                displaySubtitle = selectedModule.displaySubtitle(isBusiness),
                workspaceLabel = "${state.activeProfile.name} Workspace",
                periodLabel = periodLabel,
                generatedDate = FormatUtils.formatDate(today),
                snapshot = clientProjectsSnap,
                filterClientId = filterClientId
            )
        } else {
            ReportPdfGenerator.buildReportData(
                module = selectedModule,
                state = state,
                fromDate = dateFrom,
                toDate = dateTo,
                filter = activeFilter
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Report Selector & Controls Panel
        Panel {
            PanelHead(
                title = "Reports & PDF Studio",
                sub = "All ${availableModules.size} active module reports with on-screen tables, Print PDF & CSV export",
                icon = {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            Text(
                text = "1. Choose feature / module",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = c.ink700
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Full-width Dark-Emerald Dropdown Menu for all 14 Modules
            ExposedDropdownMenuBox(
                expanded = moduleMenuExpanded,
                onExpandedChange = { moduleMenuExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                        .fillMaxWidth()
                        .testTag("report_module_dropdown")
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(ReportEmeraldSurface, ReportEmeraldElevated)
                            )
                        )
                        .border(
                            width = 1.25.dp,
                            color = if (moduleMenuExpanded) ReportMintAccent else ReportMintAccent.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ReportMintAccent.copy(alpha = 0.16f))
                            .border(1.dp, ReportMintAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = iconForReportModule(selectedModule, isBusiness),
                            contentDescription = null,
                            tint = ReportMintAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val selectedDisplayNum = (availableModules.indexOf(selectedModule).takeIf { it >= 0 } ?: 0) + 1
                        Text(
                            text = "$selectedDisplayNum. ${selectedModule.displayTitle(isBusiness)}",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = selectedModule.displaySubtitle(isBusiness),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = ReportMintSoft.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (moduleMenuExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Select report module",
                        tint = ReportMintAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }

                ExposedDropdownMenu(
                    expanded = moduleMenuExpanded,
                    onDismissRequest = { moduleMenuExpanded = false },
                    modifier = Modifier
                        .background(ReportEmeraldSurface)
                        .border(1.dp, ReportMintAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .heightIn(max = 420.dp)
                ) {
                    availableModules.forEachIndexed { idx, mod ->
                        val isSelected = mod == selectedModule
                        DropdownMenuItem(
                            modifier = Modifier
                                .testTag("report_module_option_${mod.id}")
                                .background(
                                    if (isSelected) ReportMintAccent.copy(alpha = 0.14f) else Color.Transparent
                                ),
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSelected) ReportMintAccent.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.06f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForReportModule(mod, isBusiness),
                                        contentDescription = null,
                                        tint = if (isSelected) ReportMintAccent else ReportMintSoft,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "${idx + 1}. ${mod.displayTitle(isBusiness)}",
                                        fontFamily = SoraFontFamily,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = if (isSelected) ReportMintAccent else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = mod.displaySubtitle(isBusiness),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = ReportMintSoft.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = ReportMintAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else null,
                            colors = MenuDefaults.itemColors(
                                textColor = Color.White,
                                leadingIconColor = ReportMintAccent
                            ),
                            onClick = {
                                selectedModule = mod
                                moduleMenuExpanded = false
                            }
                        )
                        if (idx < ReportModule.entries.lastIndex) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                        }
                    }
                }
            }

            // Contextual Secondary Compact Filter Dropdown
            when (selectedModule) {
                ReportModule.ACCOUNT_STATEMENT, ReportModule.TRANSACTIONS -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    val accountOptions = listOf<Pair<Int?, String>>(null to "All Accounts (${FormatUtils.bn(state.accounts.size)})") +
                        state.accounts.map { a ->
                            a.id to "${a.name} · ${FormatUtils.accountTypeLabel(a.type)}"
                        }
                    ReportSecondaryFilterDropdown(
                        label = "Filter by Account",
                        selectedValue = filterAccountId,
                        options = accountOptions,
                        icon = Icons.Default.AccountBalanceWallet,
                        onSelect = { filterAccountId = it },
                        testTag = "report_account_filter_dropdown"
                    )
                }

                ReportModule.CATEGORY_SUBCATEGORY -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    val mainCats = state.categories.sortedBy { it.name.lowercase() }
                    val catOptions = listOf<Pair<Int?, String>>(null to "All Categories (${FormatUtils.bn(mainCats.size)})") +
                        mainCats.map { cat ->
                            cat.id to "${cat.name} (${cat.kind.replaceFirstChar { it.uppercase() }})"
                        }
                    ReportSecondaryFilterDropdown(
                        label = "Filter by Main Category",
                        selectedValue = filterCategoryId,
                        options = catOptions,
                        icon = Icons.Default.Category,
                        onSelect = { filterCategoryId = it },
                        testTag = "report_category_filter_dropdown"
                    )
                }

                ReportModule.MEMBER_BENEFICIARY -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    val allLabel = if (isBusiness) "All Staff, Assets & General" else "All Family Members & General"
                    val genLabel = if (isBusiness) "General Operating Only" else "General Household Only"
                    val memOptions = buildList<Pair<Int?, String>> {
                        add(null to allLabel)
                        add(-1 to genLabel)
                        state.familyMembers.sortedBy { it.name.lowercase() }.forEach { m ->
                            val statusTag = if (m.isActive) "" else " [Inactive]"
                            add(m.id to "${m.name} · ${m.relationship}$statusTag")
                        }
                    }
                    ReportSecondaryFilterDropdown(
                        label = if (isBusiness) "Filter by Staff / Asset / Project" else "Filter by Family Member",
                        selectedValue = filterMemberId,
                        options = memOptions,
                        icon = if (isBusiness) Icons.Default.Work else Icons.Default.Person,
                        onSelect = { filterMemberId = it },
                        testTag = "report_member_filter_dropdown"
                    )
                }

                ReportModule.SAVINGS_GOAL_LIFECYCLE -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    val goalOptions = listOf<Pair<Int?, String>>(null to "All Savings Goals (${FormatUtils.bn(state.goals.size)})") +
                        state.goals.map { g ->
                            g.id to "${g.name} · Target ${FormatUtils.money(g.targetAmount, compact = true)}"
                        }
                    ReportSecondaryFilterDropdown(
                        label = "Filter by Savings Goal",
                        selectedValue = filterGoalId,
                        options = goalOptions,
                        icon = Icons.Default.Flag,
                        onSelect = { filterGoalId = it },
                        testTag = "report_goal_filter_dropdown"
                    )
                }

                ReportModule.CLIENT_PROJECTS -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    val clientOpts = listOf<Pair<Int?, String>>(null to "All Clients (${FormatUtils.bn(clientProjectsSnap.clients.size)})") +
                        clientProjectsSnap.clients.map { cl -> cl.id to cl.name }
                    ReportSecondaryFilterDropdown(
                        label = "Filter by Client",
                        selectedValue = filterClientId,
                        options = clientOpts,
                        icon = Icons.Default.BusinessCenter,
                        onSelect = { filterClientId = it },
                        testTag = "report_client_filter_dropdown"
                    )
                }

                else -> Unit
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Date Period Selector
            Text(
                text = "2. Choose period",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = c.ink700
            )
            Spacer(modifier = Modifier.height(6.dp))
            SegmentedControl(
                value = periodPreset,
                onChange = { periodPreset = it },
                options = listOf(
                    SegmentOption("all", "All time"),
                    SegmentOption("month", "This month"),
                    SegmentOption("30d", "Last 30d"),
                    SegmentOption("90d", "Last 90d")
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Export Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PocketBtn(
                    text = "Save PDF",
                    modifier = Modifier.weight(1f),
                    testTag = "export_pdf_button",
                    size = BtnSize.SM,
                    icon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    onClick = { viewModel.shareReportPdf(context, reportData) }
                )
                PocketBtn(
                    text = "Print PDF",
                    variant = BtnVariant.OUTLINE,
                    modifier = Modifier.weight(1f),
                    testTag = "print_pdf_button",
                    size = BtnSize.SM,
                    icon = { Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    onClick = { ReportPdfGenerator.printReport(context, reportData) }
                )
                PocketBtn(
                    text = "Export CSV",
                    variant = BtnVariant.NEUTRAL,
                    modifier = Modifier.weight(1f),
                    testTag = "export_csv_button",
                    size = BtnSize.SM,
                    icon = { Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    onClick = { viewModel.shareReportCsv(context, reportData) }
                )
            }
        }

        // 2. Clearly Labeled 4 KPI Summary Cards (2x2 Grid — Never Unlabeled!)
        val kpis = reportData.kpiCards
        if (kpis.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    kpis.getOrNull(0)?.let { card ->
                        ReportSummaryKpiCard(
                            card = card,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_card_0")
                        )
                    }
                    kpis.getOrNull(1)?.let { card ->
                        ReportSummaryKpiCard(
                            card = card,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("report_kpi_card_1")
                        )
                    }
                }
                if (kpis.size > 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        kpis.getOrNull(2)?.let { card ->
                            ReportSummaryKpiCard(
                                card = card,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_kpi_card_2")
                            )
                        }
                        kpis.getOrNull(3)?.let { card ->
                            ReportSummaryKpiCard(
                                card = card,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("report_kpi_card_3")
                            )
                        }
                    }
                }
            }
        }

        // 3. Report Table Preview Panel
        Panel(padded = false) {
            // Signature Dark-Emerald Report Header Banner
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(ReportEmeraldSurface, Color(0xFF0E4939))
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = iconForReportModule(reportData.module, isBusiness),
                            contentDescription = null,
                            tint = ReportMintAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = reportData.displayTitle,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(ReportMintAccent.copy(alpha = 0.18f))
                            .border(1.dp, ReportMintAccent.copy(alpha = 0.4f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${FormatUtils.bn(reportData.rows.size)} rows",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            color = ReportMintAccent
                        )
                    }
                }
                Text(
                    text = "${reportData.workspaceLabel} · ${reportData.periodLabel} · ${reportData.filterSummary}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = ReportMintSoft.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Generated ${reportData.generatedDate}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            if (reportData.rows.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateBox(
                        title = "No records in this report window",
                        sub = "Try switching the period filter, clearing the secondary filter, or adding entries to this module."
                    )
                }
            } else {
                val colCount = reportData.headers.size
                val isWideTable = colCount >= 5
                val previewLimit = 150
                val visibleRows = remember(reportData.rows) { reportData.rows.take(previewLimit) }

                if (isWideTable) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.paper100)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            tint = c.ink600,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Swipe table horizontally for all ${FormatUtils.bn(colCount)} columns",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            color = c.ink600
                        )
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val minTableWidth = if (isWideTable) maxOf(maxWidth, 610.dp) else maxWidth
                    val hScroll = rememberScrollState()
                    val colWidths: List<Dp> = if (isWideTable) {
                        listOf(
                            minTableWidth * 0.17f,
                            minTableWidth * 0.28f,
                            minTableWidth * 0.18f,
                            minTableWidth * 0.18f,
                            minTableWidth * 0.19f
                        )
                    } else {
                        listOf(
                            minTableWidth * 0.24f,
                            minTableWidth * 0.30f,
                            minTableWidth * 0.24f,
                            minTableWidth * 0.22f
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (isWideTable) it.horizontalScroll(hScroll) else it }
                            .width(minTableWidth)
                    ) {
                        // Table Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (c.isDark) ReportEmeraldElevated else c.paper200)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            reportData.headers.forEachIndexed { idx, header ->
                                Text(
                                    text = header.uppercase(),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.6.sp,
                                    color = if (c.isDark) ReportMintAccent else c.brand700,
                                    modifier = Modifier
                                        .width(colWidths.getOrElse(idx) { 110.dp } - 6.dp)
                                        .padding(end = 6.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        visibleRows.forEachIndexed { rIdx, row ->
                            if (rIdx > 0) {
                                HorizontalDivider(
                                    color = if (row.isTotalsRow) c.brand600.copy(alpha = 0.4f)
                                    else c.ink900.copy(alpha = 0.06f),
                                    thickness = if (row.isTotalsRow) 1.2.dp else 0.7.dp
                                )
                            }
                            val rowBg = when {
                                row.isTotalsRow -> if (c.isDark) ReportMintAccent.copy(alpha = 0.13f) else c.brand50
                                row.isSectionHeader -> if (c.isDark) ReportEmeraldElevated.copy(alpha = 0.85f) else c.brand50.copy(alpha = 0.55f)
                                row.isHighlight -> c.coralSoft.copy(alpha = if (c.isDark) 0.25f else 0.4f)
                                rIdx % 2 == 1 -> c.paper100.copy(alpha = 0.45f)
                                else -> Color.Transparent
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .padding(horizontal = 12.dp, vertical = if (row.isSectionHeader || row.isTotalsRow) 10.dp else 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (cIdx in 0 until colCount) {
                                    val cell = row.cells.getOrElse(cIdx) { "" }
                                    val isNumericTail = cIdx >= colCount - 2
                                    val textColor = when {
                                        row.isHighlight && isNumericTail -> c.coral
                                        row.isTotalsRow -> if (c.isDark) ReportMintAccent else c.brand700
                                        row.isSectionHeader && cIdx == 0 -> if (c.isDark) ReportMintAccent else c.brand700
                                        else -> c.ink900
                                    }
                                    Text(
                                        text = cell,
                                        fontFamily = if (isNumericTail) SpaceGroteskFontFamily else PlusJakartaFontFamily,
                                        fontWeight = when {
                                            row.isTotalsRow || row.isSectionHeader -> FontWeight.Bold
                                            cIdx == 0 || cIdx == colCount - 1 -> FontWeight.SemiBold
                                            else -> FontWeight.Normal
                                        },
                                        fontSize = if (row.isSectionHeader || row.isTotalsRow) 11.5.sp else 11.sp,
                                        color = textColor,
                                        modifier = Modifier
                                            .width(colWidths.getOrElse(cIdx) { 110.dp } - 6.dp)
                                            .padding(end = 6.dp),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (reportData.rows.size > previewLimit) {
                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                    Text(
                        text = "Showing first ${FormatUtils.bn(previewLimit)} of ${FormatUtils.bn(reportData.rows.size)} rows on screen. Save PDF, Print PDF, and Export CSV include all ${FormatUtils.bn(reportData.rows.size)} rows.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSecondaryFilterDropdown(
    label: String,
    selectedValue: Int?,
    options: List<Pair<Int?, String>>,
    icon: ImageVector,
    onSelect: (Int?) -> Unit,
    testTag: String
) {
    val c = PocketTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val activeLabel = options.find { it.first == selectedValue }?.second
        ?: options.firstOrNull()?.second
        ?: "All"

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = c.ink600
        )
        Spacer(modifier = Modifier.height(4.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(testTag)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (c.isDark) ReportEmeraldElevated else c.brand50.copy(alpha = 0.75f))
                    .border(
                        1.dp,
                        if (expanded) c.brand600 else c.brand600.copy(alpha = 0.35f),
                        RoundedCornerShape(11.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (c.isDark) ReportMintAccent else c.brand700,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = activeLabel,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = if (c.isDark) Color.White else c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = label,
                    tint = if (c.isDark) ReportMintAccent else c.brand700,
                    modifier = Modifier.size(20.dp)
                )
            }

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(if (c.isDark) ReportEmeraldSurface else c.paper50)
                    .border(1.dp, ReportMintAccent.copy(alpha = if (c.isDark) 0.3f else 0.2f), RoundedCornerShape(11.dp))
                    .heightIn(max = 320.dp)
            ) {
                options.forEach { (idVal, textLabel) ->
                    val active = idVal == selectedValue
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = textLabel,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.5.sp,
                                color = when {
                                    active && c.isDark -> ReportMintAccent
                                    active -> c.brand700
                                    c.isDark -> Color.White
                                    else -> c.ink900
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = if (active) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = if (c.isDark) ReportMintAccent else c.brand600,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            onSelect(idVal)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportSummaryKpiCard(
    card: ReportKpiCard,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val accentColor = when (card.tone) {
        ReportKpiTone.GOOD -> if (c.isDark) ReportMintAccent else c.brand600
        ReportKpiTone.BAD -> c.coral
        ReportKpiTone.WARN -> Color(0xFFD9911E)
        ReportKpiTone.BRAND -> if (c.isDark) ReportMintAccent else c.brand700
        ReportKpiTone.NEUTRAL -> c.ink800
    }
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (c.isDark) {
                    Brush.verticalGradient(listOf(ReportEmeraldElevated, ReportEmeraldSurface))
                } else {
                    Brush.verticalGradient(listOf(c.paper50, c.paper100))
                }
            )
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = if (c.isDark) 0.35f else 0.22f),
                shape = shape
            )
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = card.title.uppercase(),
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                letterSpacing = 0.8.sp,
                color = if (c.isDark) ReportMintSoft else c.ink700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = card.value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.5.sp,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = card.subtitle,
            fontFamily = PlusJakartaFontFamily,
            fontSize = 10.5.sp,
            color = if (c.isDark) Color.White.copy(alpha = 0.72f) else c.ink600,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
