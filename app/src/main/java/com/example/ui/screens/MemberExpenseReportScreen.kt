package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.FormatUtils
import com.example.domain.MemberComparisonRow
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.ReportPeriodPreset
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import com.example.viewmodel.SettingsSection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberExpenseReportScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()

    var selectedPreset by remember { mutableStateOf(ReportPeriodPreset.THIS_MONTH) }
    var customStartDate by remember {
        mutableStateOf(
            MemberExpenseReportEngine.resolveDateRange(ReportPeriodPreset.THIS_MONTH, "", "").startDate
                ?: FormatUtils.addDays(FormatUtils.todayStr(), -29)
        )
    }
    var customEndDate by remember { mutableStateOf(FormatUtils.todayStr()) }

    val activeRange = remember(selectedPreset, customStartDate, customEndDate) {
        MemberExpenseReportEngine.resolveDateRange(selectedPreset, customStartDate, customEndDate)
    }

    val summary = remember(state.txs, state.familyMembers, activeRange) {
        MemberExpenseReportEngine.buildSummary(
            txs = state.txs,
            members = state.familyMembers,
            range = activeRange
        )
    }

    var selectedMemberId by remember(state.activeProfile.id) { mutableStateOf<Int?>(null) }

    // Keep a sensible default selection whenever selectable members or period changes
    LaunchedEffect(summary.selectableMembers) {
        val currentId = selectedMemberId
        if (currentId == null || summary.selectableMembers.none { it.memberId == currentId }) {
            selectedMemberId = summary.rankedMembers.firstOrNull()?.memberId
                ?: summary.selectableMembers.firstOrNull()?.memberId
        }
    }

    val memberDetail = remember(selectedMemberId, state.txs, state.familyMembers, activeRange, summary.specificExpensePaise) {
        val id = selectedMemberId ?: return@remember null
        MemberExpenseReportEngine.buildMemberDetail(
            memberId = id,
            txs = state.txs,
            members = state.familyMembers,
            range = activeRange,
            periodSpecificTotalPaise = summary.specificExpensePaise
        )
    }

    val specificLabel = if (isBusinessWorkspace) "Staff / Asset / Project" else "Member-Specific"
    val specificSectionTitle = if (isBusinessWorkspace) "Staff, Assets & Projects Comparison" else "All Members Comparison"
    val detailSectionTitle = if (isBusinessWorkspace) "Detailed Entity Breakdown" else "Individual Member Breakdown"

    PocketSpeedDialFab(
        fabTestTag = "member_report_add_expense_fab",
        contentDescription = "Add expense",
        actions = listOf(
            SpeedDialAction(
                label = "New Expense",
                subLabel = if (isBusinessWorkspace) "Tag general or staff/asset expense" else "Tag general or member expense",
                icon = Icons.AutoMirrored.Filled.TrendingDown,
                accentColor = Color(0xFFDC4C3F),
                testTag = "member_report_quick_expense",
                onClick = { viewModel.openQuickAdd(QuickMode.EXPENSE) }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --------------------------------------------------------------------
        // TIME-PERIOD FILTER BAR PANEL
        // --------------------------------------------------------------------
        Panel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isBusinessWorkspace) "Staff & Asset Report" else "Family Member Report",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink900
                        )
                        PocketBadge(
                            text = if (isBusinessWorkspace) "Business" else "Personal",
                            tone = BadgeTone.BRAND
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = activeRange.displayLabel,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = c.ink600
                    )
                }
                PocketBtn(
                    text = if (isBusinessWorkspace) "Manage List" else "Members",
                    size = BtnSize.XS,
                    variant = BtnVariant.OUTLINE,
                    testTag = "member_report_manage_list_button",
                    onClick = {
                        viewModel.navigateTo(AppScreen.SETTINGS)
                        viewModel.openSettingsSection(SettingsSection.WORKSPACES_CATEGORIES)
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                ReportPeriodPreset.entries.forEach { preset ->
                    val selected = selectedPreset == preset
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("report_period_${preset.tag}")
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) c.brand600 else c.paper200.copy(alpha = 0.7f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) c.brand700 else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable { selectedPreset = preset }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = if (selected) Color.White else c.ink800
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedPreset == ReportPeriodPreset.CUSTOM,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PocketField(label = "Start date", modifier = Modifier.weight(1f)) {
                            PocketDateInput(
                                value = customStartDate,
                                onValueChange = { customStartDate = it },
                                placeholder = "YYYY-MM-DD",
                                modifier = Modifier.testTag("report_custom_start_date")
                            )
                        }
                        PocketField(label = "End date", modifier = Modifier.weight(1f)) {
                            PocketDateInput(
                                value = customEndDate,
                                onValueChange = { customEndDate = it },
                                placeholder = "YYYY-MM-DD",
                                modifier = Modifier.testTag("report_custom_end_date")
                            )
                        }
                    }
                }
            }
        }

        // --------------------------------------------------------------------
        // SECTION A — GENERAL VS. SPECIFIC EXPENSE SUMMARY CARD
        // --------------------------------------------------------------------
        Panel(padded = false) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dark emerald hero strip with Total Workspace Expenses (exact sum: General + Specific)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF0A241D), Color(0xFF123F32))
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TOTAL WORKSPACE EXPENSES",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                letterSpacing = 1.1.sp,
                                color = Color(0xFF9EE4CE)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = MemberExpenseReportEngine.formatMinorUnits(summary.totalExpensePaise),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp,
                                color = Color.White,
                                modifier = Modifier.testTag("report_total_workspace_expense")
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${FormatUtils.bn(summary.totalExpenseCount)} ${if (summary.totalExpenseCount == 1) "entry" else "entries"}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "General + Specific",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // General Expenses Card
                        AttributionSummaryTile(
                            title = "General Expenses",
                            subtitle = if (isBusinessWorkspace) "General business overhead" else "Household & shared",
                            amountText = MemberExpenseReportEngine.formatMinorUnits(summary.generalExpensePaise),
                            pctText = MemberExpenseReportEngine.formatBasisPointsPct(summary.generalShareBp),
                            count = summary.generalExpenseCount,
                            accentColor = Color(0xFFD97706),
                            icon = Icons.Default.HomeWork,
                            testTag = "report_general_expense_tile",
                            modifier = Modifier.weight(1f)
                        )

                        // Member-Specific / Staff-Asset-Project Expenses Card
                        AttributionSummaryTile(
                            title = "$specificLabel Expenses",
                            subtitle = if (isBusinessWorkspace) "Attributed to specific item" else "Attributed to a member",
                            amountText = MemberExpenseReportEngine.formatMinorUnits(summary.specificExpensePaise),
                            pctText = MemberExpenseReportEngine.formatBasisPointsPct(summary.specificShareBp),
                            count = summary.specificExpenseCount,
                            accentColor = c.brand600,
                            icon = if (isBusinessWorkspace) Icons.Default.Badge else Icons.Default.People,
                            testTag = "report_specific_expense_tile",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Dual proportional split bar (General vs Specific)
                    if (summary.totalExpensePaise > 0L) {
                        val genWeight = (summary.generalShareBp.coerceAtLeast(0L) / 10_000f).coerceIn(0f, 1f)
                        val specWeight = (1f - genWeight).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.paper200)
                            ) {
                                if (genWeight > 0.005f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(genWeight)
                                            .background(Color(0xFFD97706))
                                    )
                                }
                                if (specWeight > 0.005f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(specWeight)
                                            .background(c.brand600)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFD97706))
                                    )
                                    Text(
                                        text = "General ${MemberExpenseReportEngine.formatBasisPointsPct(summary.generalShareBp)}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = c.ink700
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(c.brand600)
                                    )
                                    Text(
                                        text = "$specificLabel ${MemberExpenseReportEngine.formatBasisPointsPct(summary.specificShareBp)}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = c.ink700
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.paper200.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = c.brand600,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isBusinessWorkspace) {
                                "General business overhead is kept separate and never mixed into staff, asset, or project totals."
                            } else {
                                "General household expenses are kept separate and never mixed into individual family member totals."
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink700
                        )
                    }
                }
            }
        }

        // --------------------------------------------------------------------
        // SECTION B — ALL MEMBERS / ENTITIES COMPARISON
        // --------------------------------------------------------------------
        Panel {
            PanelHead(
                title = specificSectionTitle,
                sub = if (summary.rankedMembers.isNotEmpty()) {
                    "Ranked by spend · Tap any row to view full breakdown below"
                } else {
                    if (isBusinessWorkspace) "Compare spending across staff, assets & projects" else "Compare spending across family members"
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Leaderboard,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                },
                right = {
                    if (summary.rankedMembers.isNotEmpty()) {
                        PocketBadge(
                            text = "${FormatUtils.bn(summary.rankedMembers.size)} with spend",
                            tone = BadgeTone.BRAND
                        )
                    }
                }
            )

            if (summary.rankedMembers.isEmpty()) {
                EmptyStateBox(
                    title = if (isBusinessWorkspace) {
                        "No staff, asset, or project expenses in this period"
                    } else {
                        "No member-specific expenses in this period"
                    },
                    sub = if (isBusinessWorkspace) {
                        "When recording an expense, choose 'Specific Person / Asset / Project' to see comparisons here."
                    } else {
                        "When recording an expense, switch to 'Member-specific' to track spending per family member."
                    },
                    iconName = if (isBusinessWorkspace) "briefcase" else "users"
                )
            } else {
                val maxMemberPaise = summary.rankedMembers.maxOf { it.totalPaise }.coerceAtLeast(1L)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    summary.rankedMembers.forEachIndexed { idx, row ->
                        val isSelected = selectedMemberId == row.memberId
                        val barPct = ((row.totalPaise * 100L) / maxMemberPaise).toDouble().coerceIn(0.0, 100.0)
                        val rankColor = when (idx) {
                            0 -> c.brand600
                            1 -> Color(0xFF0E7490)
                            2 -> Color(0xFF7C3AED)
                            else -> Color(0xFFD97706)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .testTag("comparison_member_${row.memberId}")
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) c.brand50 else c.paper50
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) c.brand600 else c.ink900.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { selectedMemberId = row.memberId }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(rankColor.copy(alpha = if (row.isActive) 0.14f else 0.08f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = memberCategoryIcon(isBusinessWorkspace, row.relationship),
                                        contentDescription = row.name,
                                        tint = if (row.isActive) rankColor else c.ink600,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "#${FormatUtils.bn(idx + 1)}",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = rankColor
                                        )
                                        Text(
                                            text = row.name,
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!row.isActive) {
                                            PocketBadge(text = "Inactive", tone = BadgeTone.NEUTRAL)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!row.relationship.equals(row.name, ignoreCase = true)) {
                                            Text(
                                                text = row.relationship,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                            Text("·", fontSize = 11.sp, color = c.ink600)
                                        }
                                        Text(
                                            text = "${FormatUtils.bn(row.txCount)} ${if (row.txCount == 1) "expense" else "expenses"}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink600
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MemberExpenseReportEngine.formatMinorUnits(row.totalPaise),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        color = c.ink900
                                    )
                                    Text(
                                        text = "${MemberExpenseReportEngine.formatBasisPointsPct(row.shareOfSpecificBp)} of specific",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        color = rankColor
                                    )
                                }
                            }

                            PocketBar(
                                value = barPct,
                                color = if (row.isActive) rankColor else c.ink600.copy(alpha = 0.5f),
                                height = 6.dp
                            )
                        }
                    }
                }
            }
        }

        // --------------------------------------------------------------------
        // SECTION C — INDIVIDUAL MEMBER / ENTITY DETAILED REPORT
        // --------------------------------------------------------------------
        Panel {
            PanelHead(
                title = detailSectionTitle,
                sub = if (isBusinessWorkspace) {
                    "Period trends, category split & chronological expenses"
                } else {
                    "Monthly trends, category split & chronological expenses"
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.PersonSearch,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            if (summary.selectableMembers.isEmpty()) {
                EmptyStateBox(
                    title = if (isBusinessWorkspace) "No staff, assets or projects added yet" else "No family members added yet",
                    sub = if (isBusinessWorkspace) {
                        "Add staff, vehicles, machines, or project sites in Settings → Workspaces & Categories."
                    } else {
                        "Add family members in Settings → Workspaces & Categories to track individual spending."
                    },
                    iconName = if (isBusinessWorkspace) "briefcase" else "users"
                )
            } else {
                // Quick selector chip strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    summary.selectableMembers.forEach { m ->
                        val selected = selectedMemberId == m.memberId
                        Row(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag("detail_selector_chip_${m.memberId}")
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) c.brand600 else c.paper200.copy(alpha = 0.7f))
                                .border(
                                    width = 1.dp,
                                    color = if (selected) c.brand700 else c.ink900.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable { selectedMemberId = m.memberId }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = memberCategoryIcon(isBusinessWorkspace, m.relationship),
                                contentDescription = null,
                                tint = if (selected) Color.White else c.ink700,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (!m.isActive) "${m.name} (Inactive)" else m.name,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = if (selected) Color.White else c.ink800
                            )
                        }
                    }
                }

                // Compact dropdown fallback when list is long (> 4 items)
                if (summary.selectableMembers.size > 4) {
                    Spacer(modifier = Modifier.height(8.dp))
                    PocketSelect(
                        value = selectedMemberId,
                        onValueChange = { if (it != null) selectedMemberId = it },
                        options = summary.selectableMembers.map { m ->
                            val suffix = buildString {
                                if (!m.relationship.equals(m.name, ignoreCase = true)) append(" (${m.relationship})")
                                if (!m.isActive) append(" · Inactive")
                                if (m.totalPaise > 0L) append(" — ${MemberExpenseReportEngine.formatMinorUnits(m.totalPaise, compact = true)}")
                            }
                            SelectOption<Int?>(m.memberId, "${m.name}$suffix")
                        },
                        placeholder = if (isBusinessWorkspace) "Jump to staff, asset, or project" else "Jump to family member"
                    )
                }

                if (memberDetail != null) {
                    Spacer(modifier = Modifier.height(14.dp))

                    // Individual Period Summary + Quick Comparison Stats (This Month / Last Month / This Year)
                    WellBox(padding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = memberDetail.name,
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = c.ink900
                                    )
                                    if (!memberDetail.relationship.equals(memberDetail.name, ignoreCase = true)) {
                                        PocketBadge(text = memberDetail.relationship, tone = BadgeTone.BRAND)
                                    }
                                    if (!memberDetail.isActive) {
                                        PocketBadge(text = "Inactive", tone = BadgeTone.NEUTRAL)
                                    }
                                }
                                Text(
                                    text = "${activeRange.displayLabel} · ${FormatUtils.bn(memberDetail.periodTxCount)} ${if (memberDetail.periodTxCount == 1) "expense" else "expenses"}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = c.ink600
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = MemberExpenseReportEngine.formatMinorUnits(memberDetail.periodTotalPaise),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = c.coral,
                                    modifier = Modifier.testTag("detail_member_period_total")
                                )
                                if (memberDetail.periodTotalPaise > 0L) {
                                    Text(
                                        text = "${MemberExpenseReportEngine.formatBasisPointsPct(memberDetail.shareOfSpecificBp)} of specific",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        color = c.brand600
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                        Spacer(modifier = Modifier.height(10.dp))

                        // Quick comparison stats: This Month, Last Month, This Year
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickPeriodStatBox(
                                label = "THIS MONTH",
                                value = MemberExpenseReportEngine.formatMinorUnits(memberDetail.thisMonthPaise, compact = true),
                                highlight = selectedPreset == ReportPeriodPreset.THIS_MONTH,
                                modifier = Modifier.weight(1f)
                            )
                            QuickPeriodStatBox(
                                label = "LAST MONTH",
                                value = MemberExpenseReportEngine.formatMinorUnits(memberDetail.lastMonthPaise, compact = true),
                                highlight = selectedPreset == ReportPeriodPreset.LAST_MONTH,
                                modifier = Modifier.weight(1f)
                            )
                            QuickPeriodStatBox(
                                label = "THIS YEAR",
                                value = MemberExpenseReportEngine.formatMinorUnits(memberDetail.thisYearPaise, compact = true),
                                highlight = selectedPreset == ReportPeriodPreset.THIS_YEAR,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Category-wise Breakdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Category-wise Breakdown",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.ink900
                        )
                        if (memberDetail.categoryBreakdown.isNotEmpty()) {
                            PocketBadge(
                                text = "${FormatUtils.bn(memberDetail.categoryBreakdown.size)} categories",
                                tone = BadgeTone.NEUTRAL
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (memberDetail.categoryBreakdown.isEmpty()) {
                        WellBox(padding = 14.dp) {
                            Text(
                                text = "No expenses recorded for ${memberDetail.name} during ${activeRange.displayLabel}.",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = c.ink600,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            memberDetail.categoryBreakdown.forEach { cat ->
                                val catColor = parseHexColor(cat.colorHex, c.brand600)
                                val pctDouble = (cat.shareBp.toDouble() / 100.0).coerceIn(0.0, 100.0)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.paper50)
                                        .border(1.dp, c.ink900.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(catColor)
                                        )
                                        Text(
                                            text = cat.categoryName,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            color = c.ink900,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${FormatUtils.bn(cat.txCount)}×",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 10.5.sp,
                                            color = c.ink600
                                        )
                                        Text(
                                            text = MemberExpenseReportEngine.formatMinorUnits(cat.totalPaise),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = c.ink900
                                        )
                                        Text(
                                            text = MemberExpenseReportEngine.formatBasisPointsPct(cat.shareBp),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = catColor,
                                            modifier = Modifier.widthIn(min = 38.dp),
                                            textAlign = TextAlign.End
                                        )
                                    }
                                    PocketBar(value = pctDouble, color = catColor, height = 5.dp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Chronological Transaction History
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Expense History",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.ink900
                        )
                        PocketBadge(
                            text = "${FormatUtils.bn(memberDetail.transactions.size)} ${if (memberDetail.transactions.size == 1) "entry" else "entries"}",
                            tone = BadgeTone.NEUTRAL
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (memberDetail.transactions.isEmpty()) {
                        EmptyStateBox(
                            title = "No transactions in this period",
                            sub = "Try switching the time period filter above (e.g. This Year or All Time) to view past entries.",
                            iconName = "arrow-left-right"
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.paper50)
                                .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        ) {
                            memberDetail.transactions.forEachIndexed { idx, tx ->
                                if (idx > 0) {
                                    HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
                                }
                                val catColor = parseHexColor(tx.categoryColor, c.brand600)
                                val catDisplay = when {
                                    !tx.parentName.isNullOrBlank() && !tx.categoryName.isNullOrBlank() && tx.parentName != tx.categoryName ->
                                        "${tx.parentName} › ${tx.categoryName}"
                                    !tx.categoryName.isNullOrBlank() -> tx.categoryName
                                    !tx.parentName.isNullOrBlank() -> tx.parentName
                                    else -> "Expense"
                                }
                                val txPaise = MemberExpenseReportEngine.toMinorUnits(tx.amount)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .testTag("member_report_tx_${tx.id}")
                                        .clickable { viewModel.openEditTransaction(tx) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(catColor.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketIco(
                                            name = tx.categoryIcon.ifBlank { "tag" },
                                            size = 17.dp,
                                            tint = catColor
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = tx.party?.takeIf { it.isNotBlank() } ?: catDisplay,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = c.ink900,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(FormatUtils.formatDate(tx.date))
                                                append(" · ")
                                                append(catDisplay)
                                                if (!tx.accountName.isNullOrBlank()) {
                                                    append(" · Paid from ")
                                                    append(tx.accountName)
                                                }
                                            },
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink600,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!tx.note.isNullOrBlank()) {
                                            Text(
                                                text = tx.note!!,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink700,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Text(
                                        text = "−${MemberExpenseReportEngine.formatMinorUnits(txPaise)}",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = c.coral
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttributionSummaryTile(
    title: String,
    subtitle: String,
    amountText: String,
    pctText: String,
    count: Int,
    accentColor: Color,
    icon: ImageVector,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.08f))
            .border(1.dp, accentColor.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = pctText,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = accentColor
                )
            }
        }
        Text(
            text = title,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            color = c.ink900,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = amountText,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = c.ink900,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$subtitle · ${FormatUtils.bn(count)} ${if (count == 1) "entry" else "entries"}",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 10.sp,
            color = c.ink600,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickPeriodStatBox(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlight) c.brand50 else c.paper50)
            .border(
                width = 1.dp,
                color = if (highlight) c.brand600.copy(alpha = 0.35f) else c.ink900.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 0.6.sp,
            color = if (highlight) c.brand700 else c.ink600,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = c.ink900,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun memberCategoryIcon(isBusinessWorkspace: Boolean, relationship: String): ImageVector {
    if (!isBusinessWorkspace) return Icons.Default.Person
    val relLower = relationship.lowercase()
    return when {
        "vehicle" in relLower || "car" in relLower || "truck" in relLower || "bike" in relLower -> Icons.Default.DirectionsCar
        "machine" in relLower || "equipment" in relLower -> Icons.Default.Build
        "project" in relLower || "site" in relLower -> Icons.Default.Work
        "shop" in relLower || "branch" in relLower || "store" in relLower -> Icons.Default.Storefront
        "material" in relLower || "item" in relLower -> Icons.Default.Inventory2
        else -> Icons.Default.Badge
    }
}

/**
 * Clean, prominent 1-tap entry card for Dashboard, Transactions, and Insights screens.
 * Displays this month's General vs Member/Entity spend using exact Long minor-unit math.
 */
@Composable
fun MemberReportShortcutCard(
    state: AppUiState,
    testTag: String,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    val isBusinessWorkspace = state.activeProfile.isBusinessOrWorkWorkspace()
    val thisMonthRange = remember {
        MemberExpenseReportEngine.resolveDateRange(ReportPeriodPreset.THIS_MONTH, "", "")
    }
    val monthSummary = remember(state.txs, state.familyMembers, thisMonthRange) {
        MemberExpenseReportEngine.buildSummary(state.txs, state.familyMembers, thisMonthRange)
    }

    val title = if (isBusinessWorkspace) "Staff & Asset Report" else "Family Member Report"
    val specificLabel = if (isBusinessWorkspace) "Staff / Asset / Project" else "Member-Specific"
    val topRow = monthSummary.rankedMembers.firstOrNull()
    val subtitle = when {
        topRow != null -> "This month · Top: ${topRow.name} (${MemberExpenseReportEngine.formatMinorUnits(topRow.totalPaise, compact = true)})"
        isBusinessWorkspace -> "General vs. staff, asset & project expense breakdown"
        else -> "General household vs. member-specific expense breakdown"
    }

    Panel(padded = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .testTag(testTag)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = if (compact) 12.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(listOf(c.brand500, c.brand700))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isBusinessWorkspace) Icons.Default.Badge else Icons.Default.SupervisedUserCircle,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = c.ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PocketBadge(
                            text = if (isBusinessWorkspace) "Business" else "Personal",
                            tone = BadgeTone.BRAND
                        )
                    }
                    Text(
                        text = subtitle,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Open $title",
                    tint = c.brand600,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (!compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFD97706).copy(alpha = 0.09f))
                            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "GENERAL (THIS MO.)",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = Color(0xFFB45309),
                            maxLines = 1
                        )
                        Text(
                            text = MemberExpenseReportEngine.formatMinorUnits(monthSummary.generalExpensePaise, compact = true),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.ink900,
                            maxLines = 1
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.brand600.copy(alpha = 0.09f))
                            .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "${specificLabel.uppercase()} (THIS MO.)",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = c.brand700,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = MemberExpenseReportEngine.formatMinorUnits(monthSummary.specificExpensePaise, compact = true),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.ink900,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

