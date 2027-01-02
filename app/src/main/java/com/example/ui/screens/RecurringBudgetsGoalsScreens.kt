package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.BudgetTemplateEntity
import com.example.data.BudgetTemplateItemEntity
import com.example.domain.BudgetDetail
import com.example.domain.BudgetPlanKeys
import com.example.domain.BudgetTemplatePctPrefs
import com.example.domain.CustomDropdownKeys
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GoalDetail
import com.example.domain.GoalTxnDetail
import com.example.domain.InterestDepositEngine
import com.example.domain.RecurringPaymentDetail
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.AppUiState
import com.example.viewmodel.BudgetTemplateAllocationInput
import com.example.viewmodel.BudgetTemplateWithItems
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import com.example.viewmodel.ToastKind
import com.example.viewmodel.applyBudgetTemplate
import com.example.viewmodel.budgetPaiseToExactDouble
import com.example.viewmodel.formatBudgetPaiseForInput
import com.example.viewmodel.formatBudgetTemplatePaise
import com.example.viewmodel.isMonthlyHouseholdTemplate
import com.example.viewmodel.monthlyHouseholdSuggestedBps
import com.example.viewmodel.observeBudgetTemplatesWithItems
import com.example.viewmodel.parseBudgetTemplateAmountPaise
import com.example.viewmodel.pinGoalToDashboard
import com.example.viewmodel.postRecurringIncomeOrInterest
import com.example.viewmodel.requestDeleteBudget
import com.example.viewmodel.requestDeleteBudgetGroup
import com.example.viewmodel.requestDeleteGoal
import com.example.viewmodel.requestDeleteGoalTransaction
import com.example.viewmodel.requestDeleteRecurringPayment
import com.example.viewmodel.saveGroupedBudgetPlan
import com.example.viewmodel.setGoalCompleted
import com.example.viewmodel.setGoalPaused
import com.example.viewmodel.toggleRecurringAutoPost
import com.example.viewmodel.transferBetweenGoals
import com.example.viewmodel.unpinGoalFromDashboard
import com.example.viewmodel.updateBudgetLimit
import com.example.viewmodel.updateGoal
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ============================================================================
// RECURRING PAYMENTS SCREEN
// ============================================================================

@Composable
fun RecurringScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current

    var activeTab by remember { mutableStateOf("active") } // active, income, paused
    var kindFilter by remember { mutableStateOf("all") }

    var sheetOpen by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<RecurringPaymentDetail?>(null) }
    var initialSheetDirection by remember { mutableStateOf("expense") }

    var paying by remember { mutableStateOf<RecurringPaymentDetail?>(null) }
    var payAmount by remember { mutableStateOf("") }
    var payAccountId by remember { mutableStateOf<Int?>(null) }
    var payNote by remember { mutableStateOf("") }

    val searchOpenRecurringId by viewModel.searchOpenRecurringId.collectAsStateWithLifecycle()
    LaunchedEffect(searchOpenRecurringId, state.recurringPayments) {
        val targetId = searchOpenRecurringId ?: return@LaunchedEffect
        val plan = state.recurringPayments.find { it.id == targetId }
        if (plan != null) {
            activeTab = when {
                !plan.isActive -> "paused"
                plan.isIncome -> "income"
                else -> "active"
            }
            editingSchedule = plan
            initialSheetDirection = plan.direction
            sheetOpen = true
            viewModel.consumeSearchOpenRecurringId()
        }
    }

    val todayStr = FormatUtils.todayStr()
    val activePayments = state.recurringPayments.filter { it.isActive && !it.isIncome }
    val activeIncomePlans = state.recurringPayments.filter { it.isActive && it.isIncome }
    val dueManualIncome = remember(state.recurringPayments, todayStr) {
        state.recurringPayments.filter { InterestDepositEngine.isDueForManualReview(it.entity, todayStr) }
    }
    val monthlyRunRate = activePayments.sumOf { p ->
        val mult = when (p.frequency) {
            "weekly" -> 52.0 / 12.0
            "monthly" -> 1.0
            "quarterly" -> 1.0 / 3.0
            "yearly" -> 1.0 / 12.0
            else -> 1.0 / max(1, p.intervalCount)
        }
        p.amount * mult
    }
    val monthlyIncomePaise = activeIncomePlans.sumOf { p ->
        InterestDepositEngine.previewPosting(p.entity, todayStr).postingAmountPaise
    }
    val dueSoon = state.recurringPayments.filter { it.isActive && it.daysUntil in 0..it.alertDaysBefore }
    val overdue = state.recurringPayments.filter { it.isActive && it.overdue }

    val visible = state.recurringPayments.filter { p ->
        val tabMatch = when (activeTab) {
            "active" -> p.isActive && !p.isIncome
            "income" -> p.isActive && p.isIncome
            else -> !p.isActive
        }
        tabMatch && (kindFilter == "all" || p.kind == kindFilter)
    }

    PocketSpeedDialFab(
        fabTestTag = "add_recurring_button",
        contentDescription = "Add recurring schedule",
        onDirectClick = {
            editingSchedule = null
            initialSheetDirection = if (activeTab == "income") "income" else "expense"
            sheetOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Monthly bills",
                value = FormatUtils.money(monthlyRunRate, compact = true),
                sub = "${FormatUtils.bn(activePayments.size)} active bills",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Monthly income",
                value = InterestDepositEngine.formatPaise(monthlyIncomePaise),
                sub = "${FormatUtils.bn(activeIncomePlans.size)} deposits / income",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Due soon",
            value = FormatUtils.bn(dueSoon.size),
            sub = "${FormatUtils.bn(overdue.size)} overdue · ${FormatUtils.bn(dueManualIncome.size)} awaiting review",
            tone = if (dueSoon.isNotEmpty() || overdue.isNotEmpty()) BadgeTone.WARN else BadgeTone.GOOD,
            modifier = Modifier.fillMaxWidth()
        )

        InterestDepositDueReviewCard(
            duePlans = dueManualIncome,
            viewModel = viewModel,
            onEdit = { plan ->
                editingSchedule = plan
                initialSheetDirection = plan.direction
                sheetOpen = true
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedControl(
                value = activeTab,
                onChange = { activeTab = it },
                options = listOf(
                    SegmentOption("active", "Bills"),
                    SegmentOption("income", "Income (${activeIncomePlans.size})"),
                    SegmentOption("paused", "Paused")
                )
            )
            PocketBtn(
                text = "Export .ics",
                size = BtnSize.SM,
                variant = BtnVariant.NEUTRAL,
                onClick = { viewModel.shareExportFile(context, "ics") }
            )
        }

        if (visible.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = when (activeTab) {
                        "active" -> "No recurring bills yet"
                        "income" -> "No income or deposits yet"
                        else -> "No paused schedules"
                    },
                    sub = if (activeTab == "income") {
                        "Add recurring salary or interest-bearing deposits with Simple or Compound math and Auto-Post control."
                    } else {
                        "Add subscriptions, EMIs, insurance premiums or regular bills. Nothing is auto-charged; you confirm every payment."
                    },
                    iconName = if (activeTab == "income") "coins" else "repeat"
                )
            }
        } else {
            visible.forEach { p ->
                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (p.isIncome) Color(0xFF102620) else c.brand50),
                                contentAlignment = Alignment.Center
                            ) {
                                PocketIco(
                                    name = when {
                                        p.isIncome && p.hasInterest -> "coins"
                                        p.isIncome -> "wallet"
                                        p.kind == "emi" -> "credit-card"
                                        p.kind == "premium" -> "shield-check"
                                        else -> "repeat"
                                    },
                                    tint = if (p.isIncome) Color(0xFF52E0A1) else c.brand600
                                )
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(p.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = c.ink900)
                                    PocketBadge(
                                        text = when {
                                            p.isIncome && p.hasInterest -> "Deposit"
                                            p.isIncome -> "Income"
                                            else -> FormatUtils.RECURRING_KIND_LABEL[p.kind] ?: p.kind
                                        },
                                        tone = when {
                                            p.isIncome -> BadgeTone.GOOD
                                            p.kind == "emi" -> BadgeTone.WARN
                                            else -> BadgeTone.NEUTRAL
                                        }
                                    )
                                }
                                Text(
                                    text = FormatUtils.RECURRING_FREQ_LABEL[p.frequency] ?: p.frequency,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = c.ink600
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    editingSchedule = p
                                    initialSheetDirection = p.direction
                                    sheetOpen = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit schedule", tint = c.brand600, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.requestDeleteRecurringPayment(p.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    WellBox(padding = 10.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = if (p.isIncome && p.hasInterest) "PRINCIPAL BALANCE" else "SCHEDULED AMOUNT",
                                    fontSize = 9.sp,
                                    color = c.ink600,
                                    fontFamily = PlusJakartaFontFamily
                                )
                                Text(FormatUtils.money(p.amount), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = SpaceGroteskFontFamily)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("NEXT DUE", fontSize = 9.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text("${FormatUtils.formatDate(p.nextDueDate)} · ${p.dueTime}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = PlusJakartaFontFamily)
                            }
                        }
                    }

                    if (p.isIncome) {
                        Spacer(modifier = Modifier.height(8.dp))
                        RecurringIncomeCardStrip(
                            plan = p,
                            onToggleAutoPost = { enabled ->
                                viewModel.toggleRecurringAutoPost(p.id, enabled)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketBadge(
                            text = if (p.overdue) "${FormatUtils.bn(abs(p.daysUntil))} days overdue"
                            else if (p.dueToday) "Due today"
                            else FormatUtils.relativeDay(p.nextDueDate),
                            tone = if (p.overdue) BadgeTone.BAD else if (p.dueToday) BadgeTone.WARN else BadgeTone.GOOD
                        )
                        p.accountName?.let { PocketBadge(text = it) }
                        p.categoryName?.let { PocketBadge(text = it, tone = BadgeTone.BRAND) }
                        p.entity.toAccountId?.let { targetId ->
                            state.accounts.find { it.id == targetId }?.name?.let { targetName ->
                                PocketBadge(
                                    text = stringResource(R.string.recurring_sip_badge, targetName),
                                    tone = BadgeTone.GOOD
                                )
                            }
                        }
                        if (p.totalInstallments != null) {
                            PocketBadge(text = "${FormatUtils.bn(p.paidInstallments)}/${FormatUtils.bn(p.totalInstallments)} installments", tone = BadgeTone.BRAND)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (p.isIncome) {
                            PocketBtn(
                                text = if (p.hasInterest) "Post interest" else "Post income",
                                size = BtnSize.SM,
                                onClick = { viewModel.postRecurringIncomeOrInterest(p.id) }
                            )
                        } else {
                            PocketBtn(
                                text = "Record payment",
                                size = BtnSize.SM,
                                onClick = {
                                    paying = p
                                    payAmount = p.amount.toString()
                                    payAccountId = p.accountId ?: state.accounts.firstOrNull()?.id
                                    payNote = ""
                                }
                            )
                        }
                        PocketBtn(
                            text = if (p.isActive) "Pause" else "Resume",
                            size = BtnSize.SM,
                            variant = BtnVariant.NEUTRAL,
                            onClick = { viewModel.mutateRecurringSchedule(p.id, if (p.isActive) "pause" else "resume") }
                        )
                        if (p.isActive) {
                            PocketBtn(
                                text = "Skip once",
                                size = BtnSize.SM,
                                variant = BtnVariant.GHOST,
                                onClick = { viewModel.mutateRecurringSchedule(p.id, "skip") }
                            )
                        }
                    }
                }
            }
        }
    }

    // Dark-Emerald Add / Edit Recurring Bill & Income / Interest Deposit Sheet
    RecurringIncomeFormSheet(
        open = sheetOpen,
        editing = editingSchedule,
        initialDirection = initialSheetDirection,
        state = state,
        viewModel = viewModel,
        onDismiss = {
            sheetOpen = false
            editingSchedule = null
        }
    )

    // Confirm Payment Modal
    PocketModal(
        open = paying != null,
        onClose = { paying = null },
        title = "Record ${paying?.name ?: "payment"}",
        sub = "Confirm actual amount and account; a linked expense will be added",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { paying = null })
            PocketBtn(
                text = "Confirm payment",
                onClick = {
                    val p = paying ?: return@PocketBtn
                    viewModel.recordRecurringPayment(
                        id = p.id,
                        amount = payAmount.toDoubleOrNull() ?: 0.0,
                        accountId = payAccountId,
                        note = payNote
                    )
                    paying = null
                }
            )
        }
    ) {
        PocketField(label = "Actual amount") {
            PocketMoneyInput(value = payAmount, onValueChange = { payAmount = it })
        }
        PocketField(label = "Paid from") {
            PocketSelect(
                value = payAccountId,
                onValueChange = { payAccountId = it },
                options = state.accounts.map { SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
        PocketField(label = "Note") {
            PocketInput(value = payNote, onValueChange = { payNote = it }, placeholder = "Optional payment reference")
        }
        paying?.categoryName?.takeIf { it.isNotBlank() }?.let { catLabel ->
            Text(
                text = stringResource(R.string.recurring_pay_category_hint, catLabel),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.5.sp,
                color = c.ink600
            )
        }
    }
}

// ============================================================================
// BUDGETS SCREEN
// ============================================================================

private data class BudgetGroupKey(
    val templateId: Int,
    val startDate: String,
    val endDate: String
)

private sealed class BudgetListEntry {
    data class Group(
        val key: BudgetGroupKey,
        val rows: List<BudgetDetail>
    ) : BudgetListEntry()

    data class Single(
        val budget: BudgetDetail
    ) : BudgetListEntry()
}

private fun doubleToExactPaise(amount: Double): Long {
    if (!amount.isFinite()) return 0L
    return runCatching {
        BigDecimal.valueOf(amount)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }.getOrDefault(0L)
}

private fun deduplicatedSpentPaise(rows: List<BudgetDetail>): Long {
    val byCat = mutableMapOf<Int, Long>()
    var uncategorizedPaise = 0L
    rows.forEach { row ->
        val p = doubleToExactPaise(row.spent)
        val cid = row.categoryId
        if (cid == null) {
            uncategorizedPaise += p
        } else {
            val prev = byCat[cid] ?: 0L
            if (p > prev) byCat[cid] = p
        }
    }
    return byCat.values.sum() + uncategorizedPaise
}

private fun nextMonthDateRange(startDate: String): Pair<String, String> {
    val base = runCatching { LocalDate.parse(startDate) }.getOrElse { LocalDate.now() }
    val nextMonth = YearMonth.from(base).plusMonths(1)
    return nextMonth.atDay(1).toString() to nextMonth.atEndOfMonth().toString()
}

private data class EditingGroupTarget(
    val templateId: Int,
    val planTitle: String,
    val iconKey: String?,
    val period: String,
    val rows: List<BudgetDetail>,
    val suggestedBpsByCatId: Map<Int, Int>
)

private data class RepeatBudgetTarget(
    val bundle: BudgetTemplateWithItems,
    val prefill: RepeatBudgetPrefill,
    val standaloneOriginal: BudgetDetail? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    var filter by remember { mutableStateOf("active") } // active, all, event, over, completed
    var modalOpen by remember { mutableStateOf(false) }
    var templatesOpen by remember { mutableStateOf(false) }
    var templatesInitialTab by remember { mutableStateOf("monthly") }
    var expandedGroupKeys by remember { mutableStateOf<Set<BudgetGroupKey>>(emptySet()) }
    var editingRowBudget by remember { mutableStateOf<BudgetDetail?>(null) }
    var editRowName by remember { mutableStateOf("") }
    var editRowAmount by remember { mutableStateOf("") }
    var editingGroupTarget by remember { mutableStateOf<EditingGroupTarget?>(null) }
    var repeatTarget by remember { mutableStateOf<RepeatBudgetTarget?>(null) }

    val templatesFlow = remember(viewModel) { viewModel.observeBudgetTemplatesWithItems() }
    val savedTemplates by templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val templatesById = remember(savedTemplates) {
        savedTemplates.associateBy { it.template.id }
    }

    val expenseCats = remember(state.categories) { state.categories.filter { it.kind == "expense" } }
    var bName by remember { mutableStateOf("") }
    var bPeriod by remember { mutableStateOf("monthly") }
    var bCategoryId by remember(expenseCats) { mutableStateOf(expenseCats.firstOrNull()?.id) }
    var bAmount by remember { mutableStateOf("") }
    var bStartDate by remember { mutableStateOf("${FormatUtils.todayStr().take(7)}-01") }
    var bEndDate by remember { mutableStateOf(FormatUtils.addDays("${FormatUtils.todayStr().take(7)}-01", 30)) }
    var bNote by remember { mutableStateOf("") }
    var bItems by remember { mutableStateOf<List<PocketManagerViewModel.BudgetItemInput>>(emptyList()) }

    fun resolveGroupSuggestedBps(templateId: Int, rows: List<BudgetDetail>): Map<Int, Int> {
        val saved = BudgetTemplatePctPrefs.getSuggestedBpsMap(context, state.activeProfile.dbName, templateId)
        if (saved.isNotEmpty()) return saved
        val bundle = templatesById[templateId]
        if (bundle != null && isMonthlyHouseholdTemplate(bundle.template)) {
            val map = LinkedHashMap<Int, Int>()
            rows.forEach { row ->
                val cid = row.categoryId ?: return@forEach
                val catName = row.categoryName ?: expenseCats.find { it.id == cid }?.name
                val bps = monthlyHouseholdSuggestedBps(catName)
                if (bps > 0) map[cid] = bps
            }
            return map
        }
        return emptyMap()
    }

    fun openBudgetModal(periodPreset: String) {
        bName = ""
        bPeriod = periodPreset
        val defaultCat = if (periodPreset == "event") {
            expenseCats.find { it.name.contains("Event", ignoreCase = true) } ?: expenseCats.firstOrNull()
        } else {
            expenseCats.firstOrNull()
        }
        bCategoryId = defaultCat?.id
        bAmount = ""
        if (periodPreset == "event") {
            val st = FormatUtils.todayStr()
            bStartDate = st
            bEndDate = FormatUtils.addDays(st, 21)
        } else {
            val st = "${FormatUtils.todayStr().take(7)}-01"
            bStartDate = st
            bEndDate = FormatUtils.addDays(st, 30)
        }
        bNote = ""
        bItems = defaultCat?.children?.map {
            PocketManagerViewModel.BudgetItemInput(it.name, it.id, 0.0)
        } ?: emptyList()
        modalOpen = true
    }

    if (templatesOpen) {
        BudgetTemplatesScreen(
            state = state,
            viewModel = viewModel,
            initialTab = templatesInitialTab,
            onOpenSingleCustom = {
                templatesOpen = false
                openBudgetModal(if (templatesInitialTab == "event") "event" else "monthly")
            },
            onClose = { templatesOpen = false }
        )
        return
    }

    val today = FormatUtils.todayStr()

    val shown = remember(state.budgets, filter, today) {
        when (filter) {
            "active" -> state.budgets.filter { it.endDate >= today }
            "completed" -> state.budgets.filter { it.endDate < today }
            "event" -> state.budgets.filter { BudgetPlanKeys.isEventBudget(it.entity) }
            "over" -> state.budgets.filter { it.progress > 100.0 }
            else -> state.budgets
        }
    }

    val displayEntries = remember(shown) {
        val out = mutableListOf<BudgetListEntry>()
        val emittedGroups = mutableSetOf<BudgetGroupKey>()
        val groupMap = shown
            .filter { it.entity.templateId != null }
            .groupBy { BudgetGroupKey(it.entity.templateId!!, it.startDate, it.endDate) }
        shown.forEach { b ->
            val tid = b.entity.templateId
            if (tid == null) {
                out += BudgetListEntry.Single(b)
            } else {
                val key = BudgetGroupKey(tid, b.startDate, b.endDate)
                if (emittedGroups.add(key)) {
                    out += BudgetListEntry.Group(key, groupMap[key].orEmpty())
                }
            }
        }
        out
    }

    val completedCount = remember(state.budgets, today) {
        val expired = state.budgets.filter { it.endDate < today }
        val groupCount = expired.filter { it.entity.templateId != null }
            .map { BudgetGroupKey(it.entity.templateId!!, it.startDate, it.endDate) }
            .distinct()
            .size
        val singleCount = expired.count { it.entity.templateId == null }
        groupCount + singleCount
    }

    val totalPaise = remember(shown) {
        shown.sumOf { doubleToExactPaise(it.amount) }
    }
    val spentPaise = remember(shown) {
        val grouped = shown.filter { it.entity.templateId != null }
            .groupBy { BudgetGroupKey(it.entity.templateId!!, it.startDate, it.endDate) }
            .values
            .sumOf { rows ->
                deduplicatedSpentPaise(rows) + (rows.maxOfOrNull { it.unplannedSpentPaise } ?: 0L)
            }
        val standalone = shown.filter { it.entity.templateId == null }
            .sumOf { doubleToExactPaise(it.spent) + it.unplannedSpentPaise }
        grouped + standalone
    }
    val total = budgetPaiseToExactDouble(totalPaise)
    val spent = budgetPaiseToExactDouble(spentPaise)
    val planCount = displayEntries.size
    val planCountLabel = if (planCount == 1) {
        stringResource(R.string.budget_plan_count_one)
    } else {
        stringResource(R.string.budget_plan_count_many, planCount)
    }

    val selectedMainCat = expenseCats.find { it.id == bCategoryId }

    PocketSpeedDialFab(
        fabTestTag = "budgets_speed_dial_fab",
        contentDescription = "New budget plan",
        actions = listOf(
            SpeedDialAction(
                label = "Monthly Budget",
                subLabel = stringResource(R.string.budget_tpl_fab_monthly_sub),
                icon = Icons.Default.CalendarMonth,
                accentColor = Color(0xFF0B6B54),
                testTag = "new_budget_button",
                onClick = {
                    templatesInitialTab = "monthly"
                    templatesOpen = true
                }
            ),
            SpeedDialAction(
                label = "Event Budget",
                subLabel = stringResource(R.string.budget_tpl_fab_event_sub),
                icon = Icons.Default.Celebration,
                accentColor = Color(0xFF7C3AED),
                testTag = "new_event_budget_button",
                onClick = {
                    templatesInitialTab = "event"
                    templatesOpen = true
                }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total budget",
                value = FormatUtils.money(total, compact = true),
                sub = planCountLabel,
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Already spent",
                value = FormatUtils.money(spent, compact = true),
                sub = "Used ${FormatUtils.pct(if (totalPaise > 0L) (spentPaise.toDouble() / totalPaise.toDouble()) * 100.0 else 0.0)}",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatCard(
                label = "Remaining",
                value = formatBudgetTemplatePaise(totalPaise - spentPaise),
                sub = "Against plan",
                tone = if (totalPaise - spentPaise >= 0L) BadgeTone.GOOD else BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
            PocketBtn(
                text = stringResource(R.string.budget_tpl_button),
                size = BtnSize.SM,
                variant = BtnVariant.OUTLINE,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = {
                    templatesInitialTab = if (filter == "event") "event" else "monthly"
                    templatesOpen = true
                },
                testTag = "budgets_open_templates_button"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            CompactAiImportButton(
                onClick = onOpenAiImport,
                testTag = "budgets_ai_import_button"
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("budgets_filter_bar")
        ) {
            SegmentedControl(
                value = filter,
                onChange = { filter = it },
                options = listOf(
                    SegmentOption("active", stringResource(R.string.budget_filter_active)),
                    SegmentOption("all", stringResource(R.string.budget_filter_all)),
                    SegmentOption("event", stringResource(R.string.budget_filter_event)),
                    SegmentOption("over", stringResource(R.string.budget_filter_over)),
                    SegmentOption("completed", stringResource(R.string.budget_filter_completed))
                )
            )
        }

        if (displayEntries.isEmpty()) {
            Panel {
                if (filter == "active") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmptyStateBox(
                            title = stringResource(R.string.budget_active_empty_title),
                            sub = stringResource(R.string.budget_active_empty_sub),
                            iconName = "folder"
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PocketBtn(
                                text = stringResource(R.string.budget_active_empty_create_cta),
                                size = BtnSize.SM,
                                onClick = {
                                    templatesInitialTab = "monthly"
                                    templatesOpen = true
                                },
                                testTag = "budgets_empty_create_button"
                            )
                            if (completedCount > 0) {
                                PocketBtn(
                                    text = stringResource(R.string.budget_active_empty_completed_cta, completedCount),
                                    size = BtnSize.SM,
                                    variant = BtnVariant.OUTLINE,
                                    onClick = { filter = "completed" },
                                    testTag = "budgets_empty_view_completed_button"
                                )
                            }
                        }
                    }
                } else {
                    EmptyStateBox(
                        title = "No budgets yet",
                        sub = "Create an event budget (such as a wedding or festival) or a monthly household budget from ready-made templates.",
                        iconName = "folder"
                    )
                }
            }
        } else {
            displayEntries.forEach { entry ->
                when (entry) {
                    is BudgetListEntry.Group -> {
                        val rows = entry.rows
                        val templateBundle = templatesById[entry.key.templateId]
                        val groupTitle = templateBundle?.template?.name
                            ?: stringResource(R.string.budget_tpl_default_group_name)
                        val iconKey = templateBundle?.template?.iconKey
                            ?: rows.firstOrNull()?.entity?.iconKey
                            ?: "wallet"
                        val period = rows.firstOrNull()?.period ?: "monthly"
                        val isEvent = period.equals("event", ignoreCase = true)
                        val isExpired = entry.key.endDate < today
                        val groupPlannedPaise = rows.sumOf { doubleToExactPaise(it.amount) }
                        val groupUnplannedPaise = rows.maxOfOrNull { it.unplannedSpentPaise } ?: 0L
                        val groupUnplannedCount = rows.maxOfOrNull { it.unplannedTxCount } ?: 0
                        val groupSpentPaise = deduplicatedSpentPaise(rows) + groupUnplannedPaise
                        val groupRemainingPaise = groupPlannedPaise - groupSpentPaise
                        val groupProgress = if (groupPlannedPaise > 0L) {
                            (groupSpentPaise.toDouble() / groupPlannedPaise.toDouble()) * 100.0
                        } else 0.0
                        val over = groupSpentPaise > groupPlannedPaise && groupPlannedPaise > 0L
                        val expanded = entry.key in expandedGroupKeys
                        val catCountLabel = if (rows.size == 1) {
                            stringResource(R.string.budget_group_category_count_one)
                        } else {
                            stringResource(R.string.budget_group_category_count_many, rows.size)
                        }

                        Panel(padded = false) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                (if (over) c.coral else c.brand500).copy(alpha = 0.11f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .clickable {
                                        expandedGroupKeys = if (expanded) {
                                            expandedGroupKeys - entry.key
                                        } else {
                                            expandedGroupKeys + entry.key
                                        }
                                    }
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.12f))
                                                .border(1.dp, c.mint.copy(alpha = 0.3f), RoundedCornerShape(11.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = budgetTemplateIcon(iconKey),
                                                contentDescription = stringResource(
                                                    R.string.budget_tpl_icon_badge_desc,
                                                    stringResource(budgetTemplateIconLabelRes(iconKey))
                                                ),
                                                tint = if (c.isDark) c.mint else c.brand600,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = groupTitle,
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = c.ink900,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingGroupTarget = EditingGroupTarget(
                                                    templateId = entry.key.templateId,
                                                    planTitle = groupTitle,
                                                    iconKey = iconKey,
                                                    period = period,
                                                    rows = rows,
                                                    suggestedBpsByCatId = resolveGroupSuggestedBps(entry.key.templateId, rows)
                                                )
                                            },
                                            modifier = Modifier.testTag("budget_group_edit_button_${entry.key.templateId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = stringResource(R.string.budget_group_edit_desc),
                                                tint = if (c.isDark) c.mint else c.brand600,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.requestDeleteBudgetGroup(
                                                    groupName = groupTitle,
                                                    rows = rows,
                                                    totalSpentAmount = budgetPaiseToExactDouble(groupSpentPaise)
                                                )
                                            },
                                            modifier = Modifier.testTag("budget_group_delete_button_${entry.key.templateId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.budget_group_delete_desc),
                                                tint = c.coral,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                expandedGroupKeys = if (expanded) {
                                                    expandedGroupKeys - entry.key
                                                } else {
                                                    expandedGroupKeys + entry.key
                                                }
                                            },
                                            modifier = Modifier.testTag("budget_group_expand_button_${entry.key.templateId}")
                                        ) {
                                            Icon(
                                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = stringResource(
                                                    if (expanded) R.string.budget_group_collapse_desc
                                                    else R.string.budget_group_expand_desc
                                                ),
                                                tint = c.ink700,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PocketBadge(
                                        text = FormatUtils.PERIOD_LABEL[period] ?: period,
                                        tone = if (isEvent) BadgeTone.WARN else BadgeTone.BRAND
                                    )
                                    if (isExpired) {
                                        PocketBadge(
                                            text = stringResource(
                                                if (groupSpentPaise <= groupPlannedPaise) {
                                                    R.string.budget_status_achieved
                                                } else {
                                                    R.string.budget_status_ended_over
                                                }
                                            ),
                                            tone = if (groupSpentPaise <= groupPlannedPaise) BadgeTone.GOOD else BadgeTone.BAD
                                        )
                                    } else if (over) {
                                        PocketBadge(text = "Over limit", tone = BadgeTone.BAD)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$catCountLabel · ${FormatUtils.formatDate(entry.key.startDate)} – ${FormatUtils.formatDate(entry.key.endDate)}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!isEvent) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        PocketBtn(
                                            text = stringResource(R.string.budget_repeat_button),
                                            size = BtnSize.SM,
                                            variant = BtnVariant.OUTLINE,
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Replay,
                                                    contentDescription = stringResource(R.string.budget_repeat_desc),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            },
                                            onClick = {
                                                val (nextStart, nextEnd) = nextMonthDateRange(entry.key.startDate)
                                                val allocs = rows.mapNotNull { r ->
                                                    val cid = r.categoryId ?: return@mapNotNull null
                                                    BudgetTemplateAllocationInput(
                                                        categoryId = cid,
                                                        categoryName = r.categoryName ?: r.name,
                                                        amountPaise = doubleToExactPaise(r.amount)
                                                    )
                                                }
                                                val fallbackBundle = templateBundle ?: BudgetTemplateWithItems(
                                                    template = BudgetTemplateEntity(
                                                        id = entry.key.templateId,
                                                        name = groupTitle,
                                                        iconKey = iconKey,
                                                        period = period,
                                                        isDefault = false
                                                    ),
                                                    items = allocs.mapIndexed { idx, a ->
                                                        BudgetTemplateItemEntity(
                                                            templateId = entry.key.templateId,
                                                            categoryId = a.categoryId,
                                                            defaultAmountPaise = a.amountPaise,
                                                            sortOrder = idx
                                                        )
                                                    }
                                                )
                                                repeatTarget = RepeatBudgetTarget(
                                                    bundle = fallbackBundle,
                                                    prefill = RepeatBudgetPrefill(
                                                        period = period,
                                                        startDate = nextStart,
                                                        endDate = nextEnd,
                                                        note = rows.firstOrNull()?.note,
                                                        allocations = allocs
                                                    )
                                                )
                                            },
                                            testTag = "budget_group_repeat_button_${entry.key.templateId}"
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text(
                                            text = stringResource(R.string.budget_group_spent_label),
                                            fontSize = 9.5.sp,
                                            color = c.ink600,
                                            fontFamily = PlusJakartaFontFamily
                                        )
                                        Text(
                                            text = formatBudgetTemplatePaise(groupSpentPaise),
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (over) c.coral else c.ink900,
                                            fontFamily = SpaceGroteskFontFamily
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = stringResource(R.string.budget_group_remaining_label),
                                            fontSize = 9.5.sp,
                                            color = c.ink600,
                                            fontFamily = PlusJakartaFontFamily
                                        )
                                        Text(
                                            text = formatBudgetTemplatePaise(abs(groupRemainingPaise)),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (over) c.coral else if (c.isDark) c.mint else c.brand600,
                                            fontFamily = SpaceGroteskFontFamily
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = stringResource(R.string.budget_group_planned_label),
                                            fontSize = 9.5.sp,
                                            color = c.ink600,
                                            fontFamily = PlusJakartaFontFamily
                                        )
                                        Text(
                                            text = formatBudgetTemplatePaise(groupPlannedPaise),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.ink700,
                                            fontFamily = SpaceGroteskFontFamily
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                PocketBar(
                                    value = min(groupProgress, 100.0),
                                    color = if (over) c.coral else c.brand600,
                                    height = 8.dp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.budget_group_used_label, FormatUtils.pct(groupProgress)),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = if (over) c.coral else c.ink600
                                    )
                                    Text(
                                        text = if (over) {
                                            stringResource(R.string.budget_group_over_label, formatBudgetTemplatePaise(groupSpentPaise - groupPlannedPaise))
                                        } else {
                                            stringResource(R.string.budget_group_left_label, formatBudgetTemplatePaise(groupRemainingPaise))
                                        },
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 11.sp,
                                        color = if (over) c.coral else c.brand600
                                    )
                                }
                            }

                            AnimatedVisibility(visible = expanded) {
                                Column {
                                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rows.forEachIndexed { idx, b ->
                                            val rowOver = b.progress > 100.0
                                            val rowPlannedPaise = doubleToExactPaise(b.amount)
                                            val rowSpentPaise = doubleToExactPaise(b.spent)
                                            val rowRemPaise = rowPlannedPaise - rowSpentPaise
                                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = b.name,
                                                            fontFamily = SoraFontFamily,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            color = c.ink900,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (b.categoryName != null && !b.categoryName.equals(b.name, ignoreCase = true)) {
                                                            Text(
                                                                text = b.categoryName,
                                                                fontFamily = PlusJakartaFontFamily,
                                                                fontSize = 10.5.sp,
                                                                color = c.ink600
                                                            )
                                                        }
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = {
                                                                editingRowBudget = b
                                                                editRowName = b.name
                                                                editRowAmount = formatBudgetPaiseForInput(rowPlannedPaise)
                                                            }
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Edit,
                                                                contentDescription = stringResource(R.string.budget_row_edit_desc),
                                                                tint = if (c.isDark) c.mint else c.brand600,
                                                                modifier = Modifier.size(17.dp)
                                                            )
                                                        }
                                                        IconButton(onClick = { viewModel.requestDeleteBudget(b.id) }) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = stringResource(R.string.budget_row_delete_desc),
                                                                tint = c.coral,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                PocketBar(
                                                    value = min(b.progress, 100.0),
                                                    color = if (rowOver) c.coral else c.brand600,
                                                    height = 5.dp
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "${formatBudgetTemplatePaise(rowSpentPaise)} / ${formatBudgetTemplatePaise(rowPlannedPaise)}",
                                                        fontFamily = SpaceGroteskFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        color = if (rowOver) c.coral else c.ink800
                                                    )
                                                    Text(
                                                        text = if (rowOver) {
                                                            stringResource(R.string.budget_group_over_label, formatBudgetTemplatePaise(rowSpentPaise - rowPlannedPaise))
                                                        } else {
                                                            stringResource(R.string.budget_group_left_label, formatBudgetTemplatePaise(rowRemPaise))
                                                        },
                                                        fontFamily = SpaceGroteskFontFamily,
                                                        fontSize = 11.sp,
                                                        color = if (rowOver) c.coral else c.brand600
                                                    )
                                                }
                                            }
                                            if (idx < rows.lastIndex) {
                                                HorizontalDivider(color = c.ink900.copy(alpha = 0.06f))
                                            }
                                        }
                                        if (groupUnplannedPaise > 0L) {
                                            HorizontalDivider(color = c.ink900.copy(alpha = 0.06f))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        (if (c.isDark) Color(0xFFF2B455) else Color(0xFFD97706))
                                                            .copy(alpha = if (c.isDark) 0.14f else 0.10f)
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                                    .testTag("budget_group_unplanned_row"),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(R.string.budget_unplanned_tagged_label),
                                                        fontFamily = PlusJakartaFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp,
                                                        color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)
                                                    )
                                                    if (groupUnplannedCount > 0) {
                                                        Text(
                                                            text = if (groupUnplannedCount == 1) {
                                                                stringResource(R.string.budget_unplanned_tagged_count_one, groupUnplannedCount)
                                                            } else {
                                                                stringResource(R.string.budget_unplanned_tagged_count_many, groupUnplannedCount)
                                                            },
                                                            fontFamily = PlusJakartaFontFamily,
                                                            fontSize = 10.5.sp,
                                                            color = c.ink600
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = formatBudgetTemplatePaise(groupUnplannedPaise),
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp,
                                                    color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is BudgetListEntry.Single -> {
                        val b = entry.budget
                        val isEvent = b.period.equals("event", ignoreCase = true)
                        val isExpired = b.endDate < today
                        val singlePlannedPaise = doubleToExactPaise(b.amount)
                        val singleSpentPaise = doubleToExactPaise(b.spent) + b.unplannedSpentPaise
                        val singleRemPaise = singlePlannedPaise - singleSpentPaise
                        val singleProgress = if (singlePlannedPaise > 0L) {
                            min(999.0, (singleSpentPaise.toDouble() / singlePlannedPaise.toDouble()) * 100.0)
                        } else 0.0
                        val over = singleProgress > 100.0
                        Panel(padded = false) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                (if (over) c.coral else c.brand500).copy(alpha = 0.1f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val iconKey = b.entity.iconKey
                                            if (!iconKey.isNullOrBlank()) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.12f))
                                                        .border(1.dp, c.mint.copy(alpha = 0.28f), CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = budgetTemplateIcon(iconKey),
                                                        contentDescription = stringResource(
                                                            R.string.budget_tpl_icon_badge_desc,
                                                            stringResource(budgetTemplateIconLabelRes(iconKey))
                                                        ),
                                                        tint = if (c.isDark) c.mint else c.brand600,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                b.name,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                color = c.ink900,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            PocketBadge(
                                                text = FormatUtils.PERIOD_LABEL[b.period] ?: b.period,
                                                tone = if (isEvent) BadgeTone.WARN else BadgeTone.BRAND
                                            )
                                            if (isExpired) {
                                                PocketBadge(
                                                    text = stringResource(
                                                        if (singleSpentPaise <= singlePlannedPaise) {
                                                            R.string.budget_status_achieved
                                                        } else {
                                                            R.string.budget_status_ended_over
                                                        }
                                                    ),
                                                    tone = if (singleSpentPaise <= singlePlannedPaise) BadgeTone.GOOD else BadgeTone.BAD
                                                )
                                            } else if (over) {
                                                PocketBadge(text = "Over limit", tone = BadgeTone.BAD)
                                            }
                                        }
                                        val metaLine = if (b.items.isEmpty() && b.categoryName != null) {
                                            stringResource(
                                                R.string.budget_card_main_only_meta,
                                                b.categoryName,
                                                FormatUtils.relativeDay(b.endDate)
                                            )
                                        } else {
                                            "${b.categoryName?.let { "Main: $it · " } ?: ""}${FormatUtils.bn(b.items.size)} sub-buckets · ${FormatUtils.relativeDay(b.endDate)}"
                                        }
                                        Text(
                                            text = metaLine,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.5.sp,
                                            color = c.ink600
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                editingRowBudget = b
                                                editRowName = b.name
                                                editRowAmount = formatBudgetPaiseForInput(doubleToExactPaise(b.amount))
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = stringResource(R.string.budget_row_edit_desc),
                                                tint = if (c.isDark) c.mint else c.brand600,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        IconButton(onClick = { viewModel.requestDeleteBudget(b.id) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.budget_row_delete_desc),
                                                tint = c.coral,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (!isEvent) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        PocketBtn(
                                            text = stringResource(R.string.budget_repeat_button),
                                            size = BtnSize.SM,
                                            variant = BtnVariant.OUTLINE,
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Replay,
                                                    contentDescription = stringResource(R.string.budget_repeat_desc),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            },
                                            onClick = {
                                                val (nextStart, nextEnd) = nextMonthDateRange(b.startDate)
                                                val cid = b.categoryId ?: expenseCats.firstOrNull()?.id ?: return@PocketBtn
                                                val alloc = BudgetTemplateAllocationInput(
                                                    categoryId = cid,
                                                    categoryName = b.categoryName ?: b.name,
                                                    amountPaise = singlePlannedPaise
                                                )
                                                val wrapper = BudgetTemplateWithItems(
                                                    template = BudgetTemplateEntity(
                                                        id = 0,
                                                        name = b.name,
                                                        iconKey = b.entity.iconKey ?: "wallet",
                                                        period = b.period,
                                                        isDefault = false
                                                    ),
                                                    items = listOf(
                                                        BudgetTemplateItemEntity(
                                                            templateId = 0,
                                                            categoryId = cid,
                                                            defaultAmountPaise = singlePlannedPaise,
                                                            sortOrder = 0
                                                        )
                                                    )
                                                )
                                                repeatTarget = RepeatBudgetTarget(
                                                    bundle = wrapper,
                                                    prefill = RepeatBudgetPrefill(
                                                        period = b.period,
                                                        startDate = nextStart,
                                                        endDate = nextEnd,
                                                        note = b.note,
                                                        allocations = listOf(alloc)
                                                    ),
                                                    standaloneOriginal = b
                                                )
                                            },
                                            testTag = "budget_single_repeat_button_${b.id}"
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text("SPENT", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                        Text(formatBudgetTemplatePaise(singleSpentPaise), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (over) c.coral else c.ink900, fontFamily = SpaceGroteskFontFamily)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("BUDGET", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                        Text(formatBudgetTemplatePaise(singlePlannedPaise), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink700, fontFamily = SpaceGroteskFontFamily)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                PocketBar(value = min(singleProgress, 100.0), color = if (over) c.coral else c.brand600, height = 8.dp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${FormatUtils.pct(singleProgress)} used", fontFamily = PlusJakartaFontFamily, fontSize = 11.sp, color = if (over) c.coral else c.ink600)
                                    Text(
                                        text = if (over) "${formatBudgetTemplatePaise(singleSpentPaise - singlePlannedPaise)} over" else "${formatBudgetTemplatePaise(singleRemPaise)} left",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 11.sp,
                                        color = if (over) c.coral else c.brand600
                                    )
                                }
                                if (b.unplannedSpentPaise > 0L) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                (if (c.isDark) Color(0xFFF2B455) else Color(0xFFD97706))
                                                    .copy(alpha = if (c.isDark) 0.14f else 0.10f)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.budget_unplanned_tagged_label),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)
                                        )
                                        Text(
                                            text = formatBudgetTemplatePaise(b.unplannedSpentPaise),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309)
                                        )
                                    }
                                }
                            }

                            if (b.items.isNotEmpty()) {
                                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("SUB-CATEGORY BREAKDOWN", fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = c.ink600)
                                    b.items.forEach { it ->
                                        val itemOver = it.actual > it.planned && it.planned > 0
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(it.label, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = c.ink800)
                                                Text(
                                                    text = "${FormatUtils.money(it.actual)} / ${FormatUtils.money(it.planned)}",
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.5.sp,
                                                    color = if (itemOver) c.coral else c.ink900
                                                )
                                            }
                                            PocketBar(value = min(it.progress, 100.0), color = if (itemOver) c.coral else parseHexColor(it.color), height = 5.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Whole-Plan Edit Sheet for grouped template budgets
    editingGroupTarget?.let { target ->
        EditGroupedBudgetSheet(
            planTitle = target.planTitle,
            iconKey = target.iconKey,
            period = target.period,
            rowsInput = target.rows,
            suggestedBpsByCatId = target.suggestedBpsByCatId,
            state = state,
            onClose = { editingGroupTarget = null },
            onSave = { newTitle, newStartDate, newEndDate, newNote, updatedRows ->
                val first = target.rows.first()
                viewModel.saveGroupedBudgetPlan(
                    originalRows = target.rows.map { it.entity },
                    templateId = target.templateId,
                    planTitle = newTitle,
                    period = target.period,
                    iconKey = target.iconKey,
                    oldStartDate = first.startDate,
                    oldEndDate = first.endDate,
                    newStartDate = newStartDate,
                    newEndDate = newEndDate,
                    note = newNote,
                    rows = updatedRows,
                    onSuccess = { editingGroupTarget = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    // 1-Tap Repeat Sheet (next calendar month pre-fill)
    repeatTarget?.let { target ->
        BudgetTemplateApplySheet(
            bundle = target.bundle,
            state = state,
            repeatPrefill = target.prefill,
            onDismiss = { repeatTarget = null },
            onApply = { newPeriod, newStartDate, newEndDate, newNote, allocations, addedCategoryIdsToSave ->
                val standalone = target.standaloneOriginal
                if (standalone != null) {
                    val cleanNote = newNote.orEmpty()
                    if (allocations.size == 1) {
                        val alloc = allocations.first()
                        val scaledItems = if (standalone.items.isNotEmpty() && standalone.amount > 0.0) {
                            val origTotalPaise = doubleToExactPaise(standalone.amount)
                            val newTotalPaise = alloc.amountPaise
                            val mapped = standalone.items.map { item ->
                                val itemPaise = doubleToExactPaise(item.planned)
                                val scaledPaise = if (origTotalPaise > 0L) {
                                    BigDecimal.valueOf(itemPaise)
                                        .multiply(BigDecimal.valueOf(newTotalPaise))
                                        .divide(BigDecimal.valueOf(origTotalPaise), 0, RoundingMode.HALF_UP)
                                        .longValueExact()
                                } else 0L
                                PocketManagerViewModel.BudgetItemInput(
                                    label = item.label,
                                    subCategoryId = item.subCategoryId,
                                    planned = budgetPaiseToExactDouble(scaledPaise)
                                )
                            }
                            mapped
                        } else emptyList()
                        viewModel.createBudget(
                            name = standalone.name,
                            period = newPeriod,
                            categoryId = alloc.categoryId,
                            amount = budgetPaiseToExactDouble(alloc.amountPaise),
                            startDate = newStartDate,
                            endDate = newEndDate,
                            note = cleanNote,
                            items = scaledItems
                        )
                    } else {
                        allocations.forEach { alloc ->
                            viewModel.createBudget(
                                name = alloc.categoryName,
                                period = newPeriod,
                                categoryId = alloc.categoryId,
                                amount = budgetPaiseToExactDouble(alloc.amountPaise),
                                startDate = newStartDate,
                                endDate = newEndDate,
                                note = cleanNote,
                                items = emptyList()
                            )
                        }
                    }
                    repeatTarget = null
                } else {
                    viewModel.applyBudgetTemplate(
                        template = target.bundle.template,
                        period = newPeriod,
                        startDate = newStartDate,
                        endDate = newEndDate,
                        note = newNote,
                        allocations = allocations,
                        addedCategoryIdsToSave = addedCategoryIdsToSave,
                        onSuccess = { repeatTarget = null }
                    )
                }
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }


    // Edit Individual Budget Limit Modal (works for both grouped rows and standalone cards)
    PocketModal(
        open = editingRowBudget != null,
        onClose = { editingRowBudget = null },
        title = stringResource(R.string.budget_edit_modal_title),
        sub = stringResource(R.string.budget_edit_modal_sub),
        footer = {
            PocketBtn(
                text = stringResource(R.string.budget_tpl_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = { editingRowBudget = null }
            )
            PocketBtn(
                text = stringResource(R.string.budget_edit_save_button),
                onClick = {
                    val target = editingRowBudget ?: return@PocketBtn
                    val parsedPaise = parseBudgetTemplateAmountPaise(editRowAmount) ?: 0L
                    viewModel.updateBudgetLimit(
                        budget = target.entity,
                        newName = editRowName,
                        newAmountPaise = parsedPaise,
                        onSuccess = { editingRowBudget = null }
                    )
                },
                testTag = "budget_edit_save_button"
            )
        }
    ) {
        PocketField(label = stringResource(R.string.budget_edit_name_label)) {
            PocketInput(
                value = editRowName,
                onValueChange = { editRowName = it }
            )
        }
        PocketField(label = stringResource(R.string.budget_edit_amount_label)) {
            PocketMoneyInput(
                value = editRowAmount,
                onValueChange = { editRowAmount = it }
            )
        }
    }

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = "New budget plan",
        sub = "Pick a main category and split the money across its sub-categories",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Create budget",
                onClick = {
                    if (!isValidYmdDate(bStartDate) || !isValidYmdDate(bEndDate)) {
                        viewModel.showToast("Please enter valid start and end dates (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.createBudget(
                        name = bName,
                        period = bPeriod,
                        categoryId = bCategoryId,
                        amount = bAmount.toDoubleOrNull() ?: 0.0,
                        startDate = bStartDate,
                        endDate = bEndDate,
                        note = bNote,
                        items = bItems
                    )
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Budget name") {
            PocketInput(
                value = bName,
                onValueChange = { bName = it },
                placeholder = "e.g. Event budget — sister's wedding",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Type", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = bPeriod,
                    onValueChange = { bPeriod = it },
                    options = FormatUtils.PERIOD_LABEL.map { (k, v) -> SelectOption(k, v) }
                )
            }
            PocketField(label = "Main category", modifier = Modifier.weight(1f)) {
                CustomizableDropdownField(
                    value = bCategoryId,
                    onValueChange = { newCatId ->
                        bCategoryId = newCatId
                        val cat = expenseCats.find { it.id == newCatId }
                        bItems = cat?.children?.map {
                            PocketManagerViewModel.BudgetItemInput(it.name, it.id, 0.0)
                        } ?: emptyList()
                    },
                    options = expenseCats.map { SelectOption<Int?>(it.id, it.name) },
                    placeholder = "Select category",
                    addActionLabel = "+ Add New Category",
                    addDialogTitle = "Add New Category",
                    addDialogSubtitle = "Creates a new expense category in ${state.activeProfile.name} and selects it",
                    addInputLabel = "Category Name",
                    addInputPlaceholder = "e.g. Festival Shopping, Home Renovation",
                    onAddCustom = { catName, _ ->
                        viewModel.addQuickCategory(
                            name = catName,
                            kind = "expense",
                            parentId = null
                        ) { newCatId ->
                            bCategoryId = newCatId
                            bItems = emptyList()
                        }
                    },
                    testTag = "budget_category_dropdown"
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Start date (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = bStartDate,
                    onValueChange = { bStartDate = it }
                )
            }
            PocketField(label = "End date (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = bEndDate,
                    onValueChange = { bEndDate = it }
                )
            }
        }
        PocketField(label = "Total budget") {
            PocketMoneyInput(
                value = bAmount,
                onValueChange = { bAmount = it },
                imeAction = if (bItems.isNotEmpty()) ImeAction.Next else ImeAction.Done
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketBtn(
                text = "Event preset (21 days)",
                size = BtnSize.XS,
                variant = BtnVariant.OUTLINE,
                onClick = {
                    bPeriod = "event"
                    bStartDate = FormatUtils.todayStr()
                    bEndDate = FormatUtils.addDays(bStartDate, 21)
                }
            )
            if (bItems.isNotEmpty()) {
                PocketBtn(
                    text = "Split equally",
                    size = BtnSize.XS,
                    variant = BtnVariant.NEUTRAL,
                    onClick = {
                        val amt = bAmount.toDoubleOrNull() ?: 0.0
                        val n = bItems.size
                        if (amt > 0 && n > 0) {
                            val base = floor(amt / n / 50.0) * 50.0
                            bItems = bItems.mapIndexed { idx, item ->
                                item.copy(planned = if (idx == 0) amt - base * (n - 1) else base)
                            }
                        }
                    }
                )
            }
        }
        if (selectedMainCat != null && bItems.isNotEmpty()) {
            WellBox(padding = 10.dp) {
                Text("Sub-category allocations", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink900)
                Spacer(modifier = Modifier.height(6.dp))
                bItems.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(item.label, fontFamily = PlusJakartaFontFamily, fontSize = 12.sp, color = c.ink800, modifier = Modifier.weight(1f))
                        PocketMoneyInput(
                            value = if (item.planned == 0.0) "" else item.planned.roundToInt().toString(),
                            onValueChange = { v ->
                                bItems = bItems.mapIndexed { i, it ->
                                    if (i == idx) it.copy(planned = v.toDoubleOrNull() ?: 0.0) else it
                                }
                            },
                            imeAction = if (idx < bItems.lastIndex) ImeAction.Next else ImeAction.Done,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// SAVINGS GOALS SCREEN
// ============================================================================

private val GOAL_COLORS = listOf("#b45309", "#0b6b54", "#7c3aed", "#0e7490", "#be123c", "#1d4ed8", "#e2574c")
private val GOAL_ICONS = listOf("target", "laptop", "gift", "bike", "shield-check", "home", "graduation-cap", "car")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var tab by remember { mutableStateOf("active") } // active, achieved, paused, all
    var expandedId by remember { mutableStateOf<Int?>(null) }
    var openMenuGoalId by remember { mutableStateOf<Int?>(null) }

    // Create goal state
    var createOpen by remember { mutableStateOf(false) }
    var gName by remember { mutableStateOf("") }
    var gTarget by remember { mutableStateOf("") }
    var gDeadline by remember { mutableStateOf("") }
    var gColor by remember { mutableStateOf("#b45309") }
    var gIcon by remember { mutableStateOf("target") }
    var gPlan by remember { mutableStateOf("goal_spend") }
    var gCategory by remember { mutableStateOf("Emergency Fund") }
    var gInitDep by remember { mutableStateOf("") }
    var gFromAcc by remember { mutableStateOf<Int?>(null) }
    var gNote by remember { mutableStateOf("") }

    // Goal Sheet states
    var txGoal by remember { mutableStateOf<GoalDetail?>(null) }
    var txInitialMode by remember { mutableStateOf("deposit") }
    var editingGoal by remember { mutableStateOf<GoalDetail?>(null) }
    var transferSourceGoal by remember { mutableStateOf<GoalDetail?>(null) }

    val searchOpenGoalId by viewModel.searchOpenGoalId.collectAsStateWithLifecycle()
    LaunchedEffect(searchOpenGoalId, state.goals) {
        val targetId = searchOpenGoalId ?: return@LaunchedEffect
        val goal = state.goals.find { it.id == targetId }
        if (goal != null) {
            txGoal = goal
            txInitialMode = "deposit"
            viewModel.consumeSearchOpenGoalId()
        }
    }

    val pinnedGoalId = state.dash?.summary?.pinnedGoalSummary?.takeIf { it.isPinned }?.id
    val activeGoals = remember(state.goals) {
        state.goals.filter { it.status == "active" && !it.isCompleted }
    }
    val achievedGoals = remember(state.goals) {
        state.goals.filter { it.status == "achieved" || it.isCompleted }
    }
    val pausedGoals = remember(state.goals) {
        state.goals.filter { it.status == "paused" && !it.isCompleted }
    }

    val activeTargetPaise = remember(activeGoals) {
        activeGoals.sumOf { FinanceEngine.toPaise(it.targetAmount) }
    }
    val activeSavedPaise = remember(activeGoals) {
        activeGoals.sumOf { FinanceEngine.toPaise(it.saved) }
    }
    val activeProgressPct = if (activeTargetPaise > 0L) {
        ((activeSavedPaise.toDouble() / activeTargetPaise.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    } else 0.0

    val shown = remember(tab, activeGoals, achievedGoals, pausedGoals, state.goals) {
        when (tab) {
            "active" -> activeGoals
            "achieved" -> achievedGoals
            "paused" -> pausedGoals
            else -> state.goals
        }
    }

    PocketSpeedDialFab(
        fabTestTag = "goals_speed_dial_fab",
        contentDescription = "Savings goal actions",
        actions = listOf(
            SpeedDialAction(
                label = "New Savings Goal",
                subLabel = "Create a target with deadline",
                icon = Icons.Default.TrackChanges,
                accentColor = Color(0xFF0B6B54),
                testTag = "new_goal_button",
                onClick = {
                    gName = ""; gTarget = ""; gDeadline = FormatUtils.addDays(FormatUtils.todayStr(), 90)
                    gColor = "#b45309"; gIcon = "target"; gPlan = "goal_spend"; gCategory = "Emergency Fund"
                    gInitDep = ""; gFromAcc = state.accounts.firstOrNull()?.id; gNote = ""
                    createOpen = true
                }
            ),
            SpeedDialAction(
                label = "Quick Deposit",
                subLabel = "Add savings towards an existing goal",
                icon = Icons.Default.Savings,
                accentColor = Color(0xFFD97706),
                testTag = "quick_goal_deposit_button",
                onClick = {
                    val firstGoal = activeGoals.firstOrNull() ?: state.goals.firstOrNull()
                    if (firstGoal != null) {
                        txGoal = firstGoal
                        txInitialMode = "deposit"
                    } else {
                        viewModel.openQuickAdd(QuickMode.GOAL)
                    }
                }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = stringResource(R.string.goal_summary_active_count_label),
                value = FormatUtils.bn(activeGoals.size),
                sub = if (activeGoals.size == 1) {
                    stringResource(R.string.goal_summary_active_count_one)
                } else {
                    stringResource(R.string.goal_summary_active_count_many, activeGoals.size)
                },
                modifier = Modifier.weight(0.85f)
            )
            StatCard(
                label = stringResource(R.string.goal_summary_reserved_label),
                value = FormatUtils.money(FinanceEngine.fromPaise(activeSavedPaise), compact = true),
                sub = stringResource(R.string.goal_summary_reserved_hint),
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1.15f)
            )
        }
        StatCard(
            label = stringResource(R.string.goal_summary_progress_label),
            value = FormatUtils.pct(activeProgressPct),
            sub = stringResource(
                R.string.goal_summary_progress_sub,
                FormatUtils.money(FinanceEngine.fromPaise(activeSavedPaise), compact = true),
                FormatUtils.money(FinanceEngine.fromPaise(activeTargetPaise), compact = true)
            ),
            tone = BadgeTone.WARN,
            modifier = Modifier.fillMaxWidth()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("goals_filter_bar")
        ) {
            SegmentedControl(
                value = tab,
                onChange = { tab = it },
                options = listOf(
                    SegmentOption("active", stringResource(R.string.goal_tab_active)),
                    SegmentOption("achieved", stringResource(R.string.goal_tab_achieved)),
                    SegmentOption("paused", stringResource(R.string.goal_tab_paused)),
                    SegmentOption("all", stringResource(R.string.goal_tab_all))
                )
            )
        }

        if (shown.isEmpty()) {
            Panel {
                if (tab == "active") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmptyStateBox(
                            title = stringResource(R.string.goal_empty_active_title),
                            sub = stringResource(R.string.goal_empty_active_sub),
                            iconName = "target"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PocketBtn(
                                text = stringResource(R.string.goal_empty_create_cta),
                                size = BtnSize.SM,
                                onClick = {
                                    gName = ""; gTarget = ""; gDeadline = FormatUtils.addDays(FormatUtils.todayStr(), 90)
                                    gColor = "#b45309"; gIcon = "target"; gPlan = "goal_spend"; gCategory = "Emergency Fund"
                                    gInitDep = ""; gFromAcc = state.accounts.firstOrNull()?.id; gNote = ""
                                    createOpen = true
                                },
                                testTag = "goals_empty_add_button"
                            )
                            if (achievedGoals.isNotEmpty()) {
                                PocketBtn(
                                    text = stringResource(R.string.goal_empty_view_achieved_cta, achievedGoals.size),
                                    size = BtnSize.SM,
                                    variant = BtnVariant.OUTLINE,
                                    onClick = { tab = "achieved" },
                                    testTag = "goals_empty_view_achieved_button"
                                )
                            }
                            if (pausedGoals.isNotEmpty()) {
                                PocketBtn(
                                    text = stringResource(R.string.goal_empty_view_paused_cta, pausedGoals.size),
                                    size = BtnSize.SM,
                                    variant = BtnVariant.OUTLINE,
                                    onClick = { tab = "paused" },
                                    testTag = "goals_empty_view_paused_button"
                                )
                            }
                        }
                    }
                } else {
                    EmptyStateBox(
                        title = stringResource(R.string.goal_empty_filtered_title),
                        sub = stringResource(R.string.goal_empty_filtered_sub),
                        iconName = "target"
                    )
                }
            }
        } else {
            shown.forEach { g ->
                val isAchieved = g.status == "achieved" || g.isCompleted
                val isPaused = g.status == "paused" && !g.isCompleted
                val isActive = !isAchieved && !isPaused
                val isPinned = pinnedGoalId == g.id && isActive
                val isOpen = expandedId == g.id
                val ringColor = goalAccentForStatus(g.status, g.isCompleted)
                val savedPaise = FinanceEngine.toPaise(g.saved)
                val targetPaise = FinanceEngine.toPaise(g.targetAmount)
                val remainingPaise = max(0L, targetPaise - savedPaise)
                val clampedProgress = if (targetPaise > 0L) {
                    ((savedPaise.toDouble() / targetPaise.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                } else 0.0
                val ringLabel = when {
                    isAchieved -> stringResource(R.string.goal_ring_reached)
                    isPaused -> stringResource(R.string.goal_ring_paused)
                    else -> stringResource(R.string.goal_ring_saved)
                }

                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GoalCanvasProgressRing(
                            progressPercent = clampedProgress,
                            ringColor = ringColor,
                            centerLabel = ringLabel,
                            size = 74.dp,
                            strokeWidth = 7.dp
                        )

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = goalIconVector(g.icon),
                                    contentDescription = stringResource(goalIconLabelRes(g.icon)),
                                    tint = parseHexColor(g.color),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = g.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = c.ink900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (isPinned || isAchieved || isPaused) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isPinned) {
                                        PocketBadge(
                                            text = stringResource(R.string.goal_badge_pinned),
                                            tone = BadgeTone.WARN
                                        )
                                    }
                                    if (isAchieved) {
                                        PocketBadge(
                                            text = stringResource(R.string.goal_badge_achieved),
                                            tone = BadgeTone.GOOD
                                        )
                                    }
                                    if (isPaused) {
                                        PocketBadge(
                                            text = stringResource(R.string.goal_badge_paused),
                                            tone = BadgeTone.NEUTRAL
                                        )
                                    }
                                }
                            }

                            if (!g.deadline.isNullOrBlank()) {
                                val deadlineText = buildString {
                                    append(FormatUtils.relativeDay(g.deadline))
                                    if (isActive && g.perDayNeeded > 0.0) {
                                        append(" · ")
                                        append(
                                            stringResource(
                                                R.string.goal_stat_per_day,
                                                FormatUtils.money(g.perDayNeeded, compact = true)
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = deadlineText,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = c.ink600,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { openMenuGoalId = g.id },
                                modifier = Modifier.testTag("goal_menu_button_${g.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.goal_menu_desc),
                                    tint = c.ink700,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = openMenuGoalId == g.id,
                                onDismissRequest = { openMenuGoalId = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.goal_menu_edit)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    onClick = {
                                        openMenuGoalId = null
                                        editingGoal = g
                                    }
                                )
                                if (savedPaise > 0L && state.goals.size >= 2) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.goal_menu_transfer)) },
                                        leadingIcon = {
                                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            openMenuGoalId = null
                                            transferSourceGoal = g
                                        }
                                    )
                                }
                                if (isActive) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (isPinned) R.string.goal_menu_unpin else R.string.goal_menu_pin
                                                )
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        onClick = {
                                            openMenuGoalId = null
                                            if (isPinned) {
                                                viewModel.unpinGoalFromDashboard()
                                            } else {
                                                viewModel.pinGoalToDashboard(g.id, g.name)
                                            }
                                        }
                                    )
                                }
                                if (!isAchieved) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (isPaused) R.string.goal_menu_resume else R.string.goal_menu_pause
                                                )
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            openMenuGoalId = null
                                            viewModel.setGoalPaused(g.id, paused = !isPaused)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (isAchieved) R.string.goal_menu_reopen else R.string.goal_menu_complete
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (isAchieved) Icons.Default.Replay else Icons.Default.CheckCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        openMenuGoalId = null
                                        viewModel.setGoalCompleted(g.id, completed = !isAchieved)
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.goal_menu_delete),
                                            color = c.coral
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = c.coral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        openMenuGoalId = null
                                        viewModel.requestDeleteGoal(g.id)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WellBox(modifier = Modifier.weight(1f), padding = 7.dp) {
                            Text(stringResource(R.string.goal_stat_saved), fontSize = 8.5.sp, color = c.ink600)
                            Text(
                                FormatUtils.money(FinanceEngine.fromPaise(savedPaise), compact = true),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ringColor,
                                fontFamily = SpaceGroteskFontFamily
                            )
                        }
                        WellBox(modifier = Modifier.weight(1f), padding = 7.dp) {
                            Text(stringResource(R.string.goal_stat_target), fontSize = 8.5.sp, color = c.ink600)
                            Text(
                                FormatUtils.money(FinanceEngine.fromPaise(targetPaise), compact = true),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.ink900,
                                fontFamily = SpaceGroteskFontFamily
                            )
                        }
                        WellBox(modifier = Modifier.weight(1f), padding = 7.dp) {
                            Text(stringResource(R.string.goal_stat_remaining), fontSize = 8.5.sp, color = c.ink600)
                            Text(
                                FormatUtils.money(FinanceEngine.fromPaise(remainingPaise), compact = true),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (remainingPaise == 0L && targetPaise > 0L) {
                                    if (c.isDark) c.mint else c.brand600
                                } else Color(0xFFB4791B),
                                fontFamily = SpaceGroteskFontFamily
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    PocketBar(value = clampedProgress, color = ringColor, height = 6.dp)
                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PocketBtn(
                            text = stringResource(R.string.goal_action_add_money),
                            size = BtnSize.SM,
                            onClick = {
                                txGoal = g
                                txInitialMode = "deposit"
                            },
                            testTag = "goal_add_money_button_${g.id}"
                        )
                        PocketBtn(
                            text = stringResource(R.string.goal_action_withdraw),
                            size = BtnSize.SM,
                            variant = BtnVariant.OUTLINE,
                            enabled = savedPaise > 0L,
                            onClick = {
                                txGoal = g
                                txInitialMode = "withdraw"
                            },
                            testTag = "goal_withdraw_button_${g.id}"
                        )
                        PocketBtn(
                            text = stringResource(R.string.goal_action_spend),
                            size = BtnSize.SM,
                            variant = BtnVariant.AMBER,
                            enabled = savedPaise > 0L,
                            onClick = {
                                txGoal = g
                                txInitialMode = "spend"
                            },
                            testTag = "goal_spend_button_${g.id}"
                        )
                        PocketBtn(
                            text = if (isOpen) {
                                stringResource(R.string.goal_action_hide)
                            } else {
                                stringResource(R.string.goal_action_txns, FormatUtils.bn(g.txns.size))
                            },
                            size = BtnSize.XS,
                            variant = BtnVariant.GHOST,
                            onClick = { expandedId = if (isOpen) null else g.id },
                            testTag = "goal_txns_toggle_${g.id}"
                        )
                    }

                    AnimatedVisibility(visible = isOpen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                            if (g.txns.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.goal_txn_empty),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            } else {
                                val fallbackAcc = stringResource(R.string.goal_txn_account_fallback)
                                g.txns.reversed().forEach { t ->
                                    val isInternalTransfer = t.entity.fromAccountId == null &&
                                        t.entity.toAccountId == null &&
                                        (t.type == "deposit" || t.type == "withdraw")
                                    val entryLabel = when {
                                        isInternalTransfer && t.type == "withdraw" ->
                                            stringResource(R.string.goal_txn_internal_out)
                                        isInternalTransfer && t.type == "deposit" ->
                                            stringResource(R.string.goal_txn_internal_in)
                                        t.type == "deposit" ->
                                            stringResource(R.string.goal_txn_deposit_from, t.fromAccount ?: fallbackAcc)
                                        t.type == "withdraw" ->
                                            stringResource(R.string.goal_txn_withdraw_to, t.toAccount ?: fallbackAcc)
                                        else ->
                                            stringResource(R.string.goal_txn_spend)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.paper100.copy(alpha = 0.6f))
                                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entryLabel,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${FormatUtils.formatDate(t.date)}${t.note?.let { " · $it" } ?: ""}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 10.5.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "${if (t.type == "deposit") "+" else "−"}${FormatUtils.money(t.amount)}",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = if (t.type == "deposit") {
                                                    if (c.isDark) c.mint else c.brand600
                                                } else c.coral
                                            )
                                            IconButton(
                                                onClick = { viewModel.requestDeleteGoalTransaction(txnId = t.id, goalId = g.id) }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = stringResource(R.string.goal_txn_delete_desc),
                                                    tint = c.coral,
                                                    modifier = Modifier.size(18.dp)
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
        }
    }

    // Add Money / Withdraw / Spend Sheet (non-swipe-dismissible + sticky footer + discard guard)
    txGoal?.let { target ->
        GoalTxnSheet(
            goal = target,
            initialMode = txInitialMode,
            state = state,
            onClose = { txGoal = null },
            onConfirm = { mode, amount, accountId, note ->
                viewModel.recordGoalTransaction(
                    goalId = target.id,
                    mode = mode,
                    amount = amount,
                    accountId = accountId,
                    categoryId = null,
                    date = FormatUtils.todayStr(),
                    note = note,
                    onSuccess = { txGoal = null }
                )
            }
        )
    }

    // Edit Goal Sheet
    editingGoal?.let { target ->
        EditGoalSheet(
            goal = target,
            state = state,
            viewModel = viewModel,
            onClose = { editingGoal = null },
            onSave = { name, targetPaise, deadline, color, icon, plan, note ->
                viewModel.updateGoal(
                    goalId = target.id,
                    name = name,
                    targetAmountPaise = targetPaise,
                    deadline = deadline,
                    color = color,
                    icon = icon,
                    fulfillmentPlan = plan,
                    note = note,
                    onSuccess = { editingGoal = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    // Move Between Goals Sheet (atomic paired transfer with null account IDs)
    transferSourceGoal?.let { source ->
        GoalTransferSheet(
            sourceGoal = source,
            allGoals = state.goals,
            onClose = { transferSourceGoal = null },
            onConfirm = { destId, amountPaise, note ->
                viewModel.transferBetweenGoals(
                    sourceGoalId = source.id,
                    targetGoalId = destId,
                    amountPaise = amountPaise,
                    note = note,
                    onSuccess = { transferSourceGoal = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    // Create Goal Modal
    PocketModal(
        open = createOpen,
        onClose = { createOpen = false },
        title = "New savings goal",
        sub = "Set the target, deadline and what happens when the goal is met",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { createOpen = false })
            PocketBtn(
                text = "Create goal",
                onClick = {
                    if (gDeadline.isNotBlank() && !isValidYmdDate(gDeadline)) {
                        viewModel.showToast("Please enter a valid deadline date (YYYY-MM-DD)", ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val combinedNote = buildString {
                        if (gCategory.isNotBlank()) append("Category: $gCategory")
                        if (gNote.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(gNote.trim())
                        }
                    }
                    viewModel.createGoal(
                        name = gName,
                        targetAmount = parseBudgetTemplateAmountPaise(gTarget)?.let { FinanceEngine.fromPaise(it) } ?: 0.0,
                        deadline = gDeadline,
                        color = gColor,
                        icon = gIcon,
                        fulfillmentPlan = gPlan,
                        note = combinedNote,
                        initialDeposit = parseBudgetTemplateAmountPaise(gInitDep)?.let { FinanceEngine.fromPaise(it) } ?: 0.0,
                        fromAccountId = gFromAcc
                    )
                    createOpen = false
                }
            )
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Goal name", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = gName,
                    onValueChange = { gName = it },
                    placeholder = "e.g. New Laptop",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Target amount", modifier = Modifier.weight(1f)) {
                PocketMoneyInput(value = gTarget, onValueChange = { gTarget = it }, placeholder = "")
            }
        }
        PocketField(label = "Goal category / type") {
            val (goalCatOptions, customGoalCats) = buildStringDropdownOptions(
                standard = FormatUtils.STANDARD_GOAL_CATEGORIES.map { it to it },
                customValues = state.settings.customDropdownOptions[CustomDropdownKeys.GOAL_CATEGORY].orEmpty(),
                currentValue = gCategory
            )
            CustomizableDropdownField(
                value = gCategory,
                onValueChange = { gCategory = it },
                options = goalCatOptions,
                customValues = customGoalCats,
                onDeleteCustomOption = { removed ->
                    viewModel.removeCustomDropdownOption(CustomDropdownKeys.GOAL_CATEGORY, removed)
                    if (gCategory.equals(removed, ignoreCase = true)) {
                        gCategory = "Emergency Fund"
                    }
                },
                addActionLabel = "+ Add Custom",
                addDialogTitle = "Add Goal Category",
                addDialogSubtitle = "Save a custom savings goal category for reuse",
                addInputLabel = "Category Name",
                addInputPlaceholder = "e.g. Startup Fund, Parents' Gift",
                onAddCustom = { label, _ ->
                    viewModel.addCustomDropdownOption(CustomDropdownKeys.GOAL_CATEGORY, label)?.let { created ->
                        gCategory = created
                    }
                },
                testTag = "goal_category_dropdown"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Deadline (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = gDeadline,
                    onValueChange = { gDeadline = it }
                )
            }
            PocketField(label = "When goal is met", modifier = Modifier.weight(1f)) {
                val (planOptions, customPlans) = buildStringDropdownOptions(
                    standard = FormatUtils.FULFILLMENT_LABEL.toList(),
                    customValues = state.settings.customDropdownOptions[CustomDropdownKeys.GOAL_FULFILLMENT].orEmpty(),
                    currentValue = gPlan,
                    labelResolver = FormatUtils::fulfillmentLabel
                )
                CustomizableDropdownField(
                    value = gPlan,
                    onValueChange = { gPlan = it },
                    options = planOptions,
                    customValues = customPlans,
                    onDeleteCustomOption = { removed ->
                        viewModel.removeCustomDropdownOption(CustomDropdownKeys.GOAL_FULFILLMENT, removed)
                        if (gPlan.equals(removed, ignoreCase = true)) {
                            gPlan = "goal_spend"
                        }
                    },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Fulfillment Plan",
                    addDialogSubtitle = "Customize what happens when this goal is achieved",
                    addInputLabel = "Fulfillment Plan",
                    addInputPlaceholder = "e.g. Reinvest in FD, Gift to Family",
                    onAddCustom = { label, _ ->
                        viewModel.addCustomDropdownOption(CustomDropdownKeys.GOAL_FULFILLMENT, label)?.let { created ->
                            gPlan = created
                        }
                    },
                    testTag = "goal_fulfillment_dropdown"
                )
            }
        }
        PocketField(label = "Colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MULTI_GOAL_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parseHexColor(hex))
                            .border(if (gColor == hex) 2.dp else 0.dp, c.ink900, RoundedCornerShape(8.dp))
                            .clickable { gColor = hex }
                    )
                }
            }
        }
        WellBox(padding = 10.dp) {
            Text("Opening deposit (Optional)", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink900)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Amount", modifier = Modifier.weight(1f)) {
                    PocketMoneyInput(value = gInitDep, onValueChange = { gInitDep = it }, placeholder = "")
                }
                PocketField(label = "From account", modifier = Modifier.weight(1f)) {
                    PocketSelect(
                        value = gFromAcc,
                        onValueChange = { gFromAcc = it },
                        options = state.accounts.map { SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
                    )
                }
            }
        }
    }
}

