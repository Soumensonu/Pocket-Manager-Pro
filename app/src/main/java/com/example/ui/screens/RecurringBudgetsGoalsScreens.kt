package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.BudgetDetail
import com.example.domain.CustomDropdownKeys
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GoalDetail
import com.example.domain.GoalTxnDetail
import com.example.domain.RecurringPaymentDetail
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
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

    var activeTab by remember { mutableStateOf("active") } // active, paused
    var kindFilter by remember { mutableStateOf("all") }

    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("subscription") }
    var amount by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("monthly") }
    var intervalCount by remember { mutableStateOf("1") }
    var nextDueDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var dueTime by remember { mutableStateOf("09:00") }
    var alertDaysBefore by remember { mutableStateOf(3) }
    var accountId by remember { mutableStateOf<Int?>(null) }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var totalInstallments by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    var paying by remember { mutableStateOf<RecurringPaymentDetail?>(null) }
    var payAmount by remember { mutableStateOf("") }
    var payAccountId by remember { mutableStateOf<Int?>(null) }
    var payNote by remember { mutableStateOf("") }

    val activePayments = state.recurringPayments.filter { it.isActive }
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
    val dueSoon = activePayments.filter { it.daysUntil in 0..it.alertDaysBefore }
    val overdue = activePayments.filter { it.overdue }

    val visible = state.recurringPayments.filter { p ->
        (if (activeTab == "active") p.isActive else !p.isActive) &&
            (kindFilter == "all" || p.kind == kindFilter)
    }

    PocketSpeedDialFab(
        fabTestTag = "add_recurring_button",
        contentDescription = "Add recurring payment",
        onDirectClick = {
            editId = null
            name = ""; kind = "subscription"; amount = ""; frequency = "monthly"; intervalCount = "1"
            nextDueDate = FormatUtils.todayStr(); dueTime = "09:00"; alertDaysBefore = 3
            accountId = state.accounts.firstOrNull()?.id; categoryId = null; totalInstallments = ""; note = ""
            modalOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Active schedules",
                value = FormatUtils.bn(activePayments.size),
                sub = "Subscriptions, EMIs & bills",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Monthly run rate",
                value = FormatUtils.money(monthlyRunRate, compact = true),
                sub = "Normalised monthly",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Due soon",
            value = FormatUtils.bn(dueSoon.size),
            sub = "${FormatUtils.bn(overdue.size)} overdue",
            tone = if (dueSoon.isNotEmpty() || overdue.isNotEmpty()) BadgeTone.WARN else BadgeTone.GOOD,
            modifier = Modifier.fillMaxWidth()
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
                    SegmentOption("active", "Active"),
                    SegmentOption("paused", "Paused / Done")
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
                    title = if (activeTab == "active") "No recurring payments yet" else "No paused schedules",
                    sub = "Add subscriptions, EMIs, insurance premiums or regular bills. Nothing is auto-charged; you confirm every payment.",
                    iconName = "repeat"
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
                                    .background(c.brand50),
                                contentAlignment = Alignment.Center
                            ) {
                                PocketIco(
                                    name = if (p.kind == "emi") "credit-card" else if (p.kind == "premium") "shield-check" else "repeat",
                                    tint = c.brand600
                                )
                            }
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(p.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = c.ink900)
                                    PocketBadge(
                                        text = FormatUtils.RECURRING_KIND_LABEL[p.kind] ?: p.kind,
                                        tone = if (p.kind == "emi") BadgeTone.WARN else BadgeTone.NEUTRAL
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
                        IconButton(onClick = { viewModel.deleteRecurringPayment(p.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    WellBox(padding = 10.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("SCHEDULED AMOUNT", fontSize = 9.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text(FormatUtils.money(p.amount), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = SpaceGroteskFontFamily)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("NEXT DUE", fontSize = 9.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text("${FormatUtils.formatDate(p.nextDueDate)} · ${p.dueTime}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = PlusJakartaFontFamily)
                            }
                        }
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
                        if (p.totalInstallments != null) {
                            PocketBadge(text = "${FormatUtils.bn(p.paidInstallments)}/${FormatUtils.bn(p.totalInstallments)} installments", tone = BadgeTone.BRAND)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

    // Add / Edit Recurring Modal
    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit recurring schedule" else "Add recurring payment",
        sub = "Payments are recorded only when you confirm them",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Save schedule",
                onClick = {
                    if (!isValidYmdDate(nextDueDate)) {
                        viewModel.showToast("Please enter a valid next due date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveRecurringPayment(
                        editId = editId,
                        name = name,
                        kind = kind,
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        frequency = frequency,
                        intervalCount = intervalCount.toIntOrNull() ?: 1,
                        nextDueDate = nextDueDate,
                        dueTime = dueTime,
                        alertDaysBefore = alertDaysBefore,
                        accountId = accountId,
                        categoryId = categoryId,
                        personId = null,
                        totalInstallments = totalInstallments.toIntOrNull(),
                        note = note
                    )
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Payment name") {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "e.g. Netflix, Car Loan, Insurance",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Type", modifier = Modifier.weight(1f)) {
                val (recurringOptions, customRecurring) = buildStringDropdownOptions(
                    standard = FormatUtils.RECURRING_KIND_LABEL.toList(),
                    customValues = state.settings.customDropdownOptions[CustomDropdownKeys.RECURRING_TYPE].orEmpty(),
                    currentValue = kind,
                    labelResolver = FormatUtils::recurringKindLabel
                )
                CustomizableDropdownField(
                    value = kind,
                    onValueChange = { kind = it },
                    options = recurringOptions,
                    customValues = customRecurring,
                    onDeleteCustomOption = { removed ->
                        viewModel.removeCustomDropdownOption(CustomDropdownKeys.RECURRING_TYPE, removed)
                        if (kind.equals(removed, ignoreCase = true)) {
                            kind = "subscription"
                        }
                    },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Recurring Payment Type",
                    addDialogSubtitle = "Saved for all future recurring bills & subscriptions",
                    addInputLabel = "Payment Type Name",
                    addInputPlaceholder = "e.g. Gym Membership, Society Dues",
                    onAddCustom = { label, _ ->
                        viewModel.addCustomDropdownOption(CustomDropdownKeys.RECURRING_TYPE, label)?.let { created ->
                            kind = created
                        }
                    },
                    testTag = "recurring_type_dropdown"
                )
            }
            PocketField(label = "Amount", modifier = Modifier.weight(1f)) {
                PocketMoneyInput(
                    value = amount,
                    onValueChange = { amount = it },
                    imeAction = ImeAction.Next
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Frequency", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = frequency,
                    onValueChange = { frequency = it },
                    options = FormatUtils.RECURRING_FREQ_LABEL.map { (k, v) -> SelectOption(k, v) }
                )
            }
            PocketField(label = "Next due date", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = nextDueDate,
                    onValueChange = { nextDueDate = it }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Reminder time", modifier = Modifier.weight(1f)) {
                PocketTimePickerInput(
                    value = dueTime,
                    onValueChange = { dueTime = it },
                    testTag = "recurring_due_time_picker"
                )
            }
            PocketField(label = "Pay from account", modifier = Modifier.weight(1f)) {
                PocketSelect(
                    value = accountId,
                    onValueChange = { accountId = it },
                    options = state.accounts.map { SelectOption<Int?>(it.id, it.name) }
                )
            }
        }
        PocketField(label = "EMI installments (optional)") {
            PocketInput(
                value = totalInstallments,
                onValueChange = { totalInstallments = it },
                placeholder = "e.g. 24",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                autoCapitalize = false,
                imeAction = ImeAction.Done
            )
        }
    }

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
    }
}

// ============================================================================
// BUDGETS SCREEN
// ============================================================================

@Composable
fun BudgetsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var filter by remember { mutableStateOf("all") } // all, active, event, over
    var modalOpen by remember { mutableStateOf(false) }

    val expenseCats = remember(state.categories) { state.categories.filter { it.kind == "expense" } }
    var bName by remember { mutableStateOf("") }
    var bPeriod by remember { mutableStateOf("monthly") }
    var bCategoryId by remember(expenseCats) { mutableStateOf(expenseCats.firstOrNull()?.id) }
    var bAmount by remember { mutableStateOf("") }
    var bStartDate by remember { mutableStateOf("${FormatUtils.todayStr().take(7)}-01") }
    var bEndDate by remember { mutableStateOf(FormatUtils.addDays("${FormatUtils.todayStr().take(7)}-01", 30)) }
    var bNote by remember { mutableStateOf("") }
    var bItems by remember { mutableStateOf<List<PocketManagerViewModel.BudgetItemInput>>(emptyList()) }

    val total = state.budgets.sumOf { it.amount }
    val spent = state.budgets.sumOf { it.spent }
    val today = FormatUtils.todayStr()

    val shown = remember(state.budgets, filter, today) {
        when (filter) {
            "active" -> state.budgets.filter { today in it.startDate..it.endDate }
            "event" -> state.budgets.filter { it.period == "event" }
            "over" -> state.budgets.filter { it.progress > 100.0 }
            else -> state.budgets
        }
    }

    val selectedMainCat = expenseCats.find { it.id == bCategoryId }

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

    PocketSpeedDialFab(
        fabTestTag = "budgets_speed_dial_fab",
        contentDescription = "New budget plan",
        actions = listOf(
            SpeedDialAction(
                label = "Monthly Budget",
                subLabel = "Plan regular monthly category limits",
                icon = Icons.Default.CalendarMonth,
                accentColor = Color(0xFF0B6B54),
                testTag = "new_budget_button",
                onClick = { openBudgetModal("monthly") }
            ),
            SpeedDialAction(
                label = "Event Budget",
                subLabel = "Wedding, festival, trip or celebration",
                icon = Icons.Default.Celebration,
                accentColor = Color(0xFF7C3AED),
                testTag = "new_event_budget_button",
                onClick = { openBudgetModal("event") }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total budget",
                value = FormatUtils.money(total, compact = true),
                sub = "${FormatUtils.bn(state.budgets.size)} plans",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Already spent",
                value = FormatUtils.money(spent, compact = true),
                sub = "Used ${FormatUtils.pct(if (total > 0) (spent / total) * 100.0 else 0.0)}",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Remaining",
            value = FormatUtils.money(total - spent, compact = true),
            sub = "Against plan",
            tone = if (total - spent >= 0) BadgeTone.GOOD else BadgeTone.BAD,
            modifier = Modifier.fillMaxWidth()
        )

        SegmentedControl(
            value = filter,
            onChange = { filter = it },
            options = listOf(
                SegmentOption("all", "All"),
                SegmentOption("active", "Active"),
                SegmentOption("event", "Event budget"),
                SegmentOption("over", "Over limit")
            )
        )

        if (shown.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = "No budgets yet",
                    sub = "Create an event budget (such as a wedding or trip) or a monthly household budget broken down by sub-categories.",
                    iconName = "folder"
                )
            }
        } else {
            shown.forEach { b ->
                val over = b.progress > 100.0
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
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(b.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = c.ink900)
                                    PocketBadge(
                                        text = FormatUtils.PERIOD_LABEL[b.period] ?: b.period,
                                        tone = if (b.period == "event") BadgeTone.WARN else BadgeTone.BRAND
                                    )
                                    if (over) PocketBadge(text = "Over limit", tone = BadgeTone.BAD)
                                }
                                Text(
                                    text = "${b.categoryName?.let { "Main: $it · " } ?: ""}${FormatUtils.bn(b.items.size)} sub-buckets · ${FormatUtils.relativeDay(b.endDate)}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            }
                            IconButton(onClick = { viewModel.deleteBudget(b.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete budget", tint = c.coral, modifier = Modifier.size(16.dp))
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
                                Text(FormatUtils.money(b.spent), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (over) c.coral else c.ink900, fontFamily = SpaceGroteskFontFamily)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("BUDGET", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text(FormatUtils.money(b.amount), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink700, fontFamily = SpaceGroteskFontFamily)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        PocketBar(value = min(b.progress, 100.0), color = if (over) c.coral else c.brand600, height = 8.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${FormatUtils.pct(b.progress)} used", fontFamily = PlusJakartaFontFamily, fontSize = 11.sp, color = if (over) c.coral else c.ink600)
                            Text(
                                text = if (over) "${FormatUtils.money(b.spent - b.amount)} over" else "${FormatUtils.money(b.remaining)} left",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 11.sp,
                                color = if (over) c.coral else c.brand600
                            )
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
    var tab by remember { mutableStateOf("all") } // all, active, done
    var expandedId by remember { mutableStateOf<Int?>(null) }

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

    // Goal Tx Modal state
    var txGoal by remember { mutableStateOf<GoalDetail?>(null) }
    var txMode by remember { mutableStateOf("deposit") } // deposit, withdraw, spend
    var txAmount by remember { mutableStateOf("") }
    var txAccountId by remember { mutableStateOf<Int?>(null) }
    var txNote by remember { mutableStateOf("") }
    var confirmDeleteGoalTxn by remember { mutableStateOf<Pair<Int, GoalTxnDetail>?>(null) }

    val targetTotal = state.goals.sumOf { it.targetAmount }
    val savedTotal = state.goals.sumOf { it.saved }
    val spentTotal = state.goals.sumOf { it.spent }

    val shown = when (tab) {
        "active" -> state.goals.filter { it.saved < it.targetAmount }
        "done" -> state.goals.filter { it.saved >= it.targetAmount }
        else -> state.goals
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
                    val firstGoal = state.goals.firstOrNull { it.saved < it.targetAmount } ?: state.goals.firstOrNull()
                    if (firstGoal != null) {
                        txGoal = firstGoal
                        txMode = "deposit"
                        txAmount = ""
                        txNote = ""
                        txAccountId = state.accounts.firstOrNull()?.id
                    } else {
                        viewModel.openQuickAdd(QuickMode.GOAL)
                    }
                }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total target",
                value = FormatUtils.money(targetTotal, compact = true),
                sub = "${FormatUtils.bn(state.goals.size)} Goals",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Saved",
                value = FormatUtils.money(savedTotal, compact = true),
                sub = if (targetTotal > 0) "${FormatUtils.pct((savedTotal / targetTotal) * 100.0)} complete" else "—",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Spent on goal",
            value = FormatUtils.money(spentTotal, compact = true),
            sub = "Direct goal spend",
            tone = BadgeTone.WARN,
            modifier = Modifier.fillMaxWidth()
        )

        SegmentedControl(
            value = tab,
            onChange = { tab = it },
            options = listOf(
                SegmentOption("all", "All goals"),
                SegmentOption("active", "Active"),
                SegmentOption("done", "Completed")
            )
        )

        if (shown.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = "No goals yet",
                    sub = "Open a goal for a laptop, a trip, an emergency fund or a bike and deposit towards it regularly.",
                    iconName = "target"
                )
            }
        } else {
            shown.forEach { g ->
                val done = g.saved >= g.targetAmount && g.targetAmount > 0
                val isOpen = expandedId == g.id
                val gCol = parseHexColor(g.color)

                Panel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PocketRing(
                            value = g.progress,
                            size = 76.dp,
                            stroke = 7.dp,
                            color = gCol,
                            trackColor = c.ink900.copy(alpha = 0.1f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${FormatUtils.bn(g.progress.roundToInt())}%",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = c.ink900
                                )
                                Text(
                                    text = if (done) "Reached" else "Saved",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 8.5.sp,
                                    color = c.ink600
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(g.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = c.ink900)
                                if (done) PocketBadge(text = "Completed", tone = BadgeTone.GOOD)
                            }
                            Text(
                                text = "Target ${FormatUtils.money(g.targetAmount)}${g.deadline?.let { " · ${FormatUtils.relativeDay(it)}" } ?: ""}",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WellBox(modifier = Modifier.weight(1f), padding = 6.dp) {
                                    Text("SAVED", fontSize = 8.5.sp, color = c.ink600)
                                    Text(FormatUtils.money(g.saved, compact = true), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.brand600, fontFamily = SpaceGroteskFontFamily)
                                }
                                WellBox(modifier = Modifier.weight(1f), padding = 6.dp) {
                                    Text("LEFT", fontSize = 8.5.sp, color = c.ink600)
                                    Text(FormatUtils.money(g.remaining, compact = true), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB4791B), fontFamily = SpaceGroteskFontFamily)
                                }
                                WellBox(modifier = Modifier.weight(1f), padding = 6.dp) {
                                    Text("PER DAY", fontSize = 8.5.sp, color = c.ink600)
                                    Text(FormatUtils.money(g.perDayNeeded, compact = true), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = SpaceGroteskFontFamily)
                                }
                            }
                        }

                        IconButton(onClick = { viewModel.deleteGoal(g.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete goal", tint = c.coral, modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    PocketBar(value = min(g.progress, 100.0), color = gCol, height = 8.dp)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketBtn(
                            text = "Deposit",
                            size = BtnSize.SM,
                            onClick = {
                                txGoal = g; txMode = "deposit"; txAmount = ""; txNote = ""
                                txAccountId = state.accounts.firstOrNull()?.id
                            }
                        )
                        PocketBtn(
                            text = "Withdraw",
                            size = BtnSize.SM,
                            variant = BtnVariant.OUTLINE,
                            enabled = g.saved > 0,
                            onClick = {
                                txGoal = g; txMode = "withdraw"; txAmount = ""; txNote = ""
                                txAccountId = state.accounts.firstOrNull()?.id
                            }
                        )
                        PocketBtn(
                            text = "Goal spend",
                            size = BtnSize.SM,
                            variant = BtnVariant.AMBER,
                            enabled = g.saved > 0,
                            onClick = {
                                txGoal = g; txMode = "spend"; txAmount = ""; txNote = ""
                            }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        PocketBtn(
                            text = if (isOpen) "Hide" else "Txns (${FormatUtils.bn(g.txns.size)})",
                            size = BtnSize.XS,
                            variant = BtnVariant.GHOST,
                            onClick = { expandedId = if (isOpen) null else g.id }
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
                                Text("No deposits or withdrawals yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                g.txns.reversed().forEach { t ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.paper100.copy(alpha = 0.6f))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when (t.type) {
                                                    "deposit" -> "Deposit from ${t.fromAccount ?: "Account"}"
                                                    "withdraw" -> "Withdraw to ${t.toAccount ?: "Account"}"
                                                    else -> "Spent on goal"
                                                },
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
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${if (t.type == "deposit") "+" else "−"}${FormatUtils.money(t.amount)}",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp,
                                                color = if (t.type == "deposit") c.brand600 else c.coral
                                            )
                                            IconButton(
                                                onClick = { confirmDeleteGoalTxn = g.id to t },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete goal transaction",
                                                    tint = c.coral,
                                                    modifier = Modifier.size(15.dp)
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

    // Goal Transaction Modal with Live Preview
    PocketModal(
        open = txGoal != null,
        onClose = { txGoal = null },
        title = txGoal?.let { "${it.name} · Transactions" } ?: "",
        sub = txGoal?.let { "Saved ${FormatUtils.money(it.saved)} · Left ${FormatUtils.money(it.remaining)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { txGoal = null })
            PocketBtn(
                text = "Confirm",
                onClick = {
                    val g = txGoal ?: return@PocketBtn
                    viewModel.recordGoalTransaction(
                        goalId = g.id,
                        mode = txMode,
                        amount = txAmount.toDoubleOrNull() ?: 0.0,
                        accountId = txAccountId,
                        categoryId = null,
                        date = FormatUtils.todayStr(),
                        note = txNote,
                        onSuccess = { txGoal = null }
                    )
                }
            )
        }
    ) {
        SegmentedControl(
            value = txMode,
            onChange = { txMode = it },
            options = listOf(
                SegmentOption("deposit", "Deposit"),
                SegmentOption("withdraw", "Withdraw"),
                SegmentOption("spend", "Goal spend")
            )
        )
        PocketField(label = "Amount") {
            PocketMoneyInput(value = txAmount, onValueChange = { txAmount = it })
        }
        if (txMode != "spend") {
            PocketField(
                label = if (txMode == "deposit") "Deposit from which account" else "Which account receives the money"
            ) {
                PocketSelect(
                    value = txAccountId,
                    onValueChange = { txAccountId = it },
                    options = state.accounts.map { SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
                )
            }
        }
        PocketField(label = "Note") {
            PocketInput(value = txNote, onValueChange = { txNote = it }, placeholder = "Reason...")
        }

        val previewAmt = txAmount.toDoubleOrNull() ?: 0.0
        val currentGoal = txGoal
        if (previewAmt > 0 && currentGoal != null) {
            val previewAcc = state.accounts.find { it.id == txAccountId }
            val nextSaved = if (txMode == "deposit") currentGoal.saved + previewAmt else max(0.0, currentGoal.saved - previewAmt)
            WellBox(padding = 12.dp) {
                Text("LIVE PREVIEW", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.ink600)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Saved after entry", fontSize = 11.sp, color = c.ink600)
                        Text(FormatUtils.money(nextSaved), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.brand600, fontFamily = SpaceGroteskFontFamily)
                    }
                    if (txMode != "spend" && previewAcc != null) {
                        val nextAccBal = if (txMode == "deposit") previewAcc.balance - previewAmt else previewAcc.balance + previewAmt
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${previewAcc.name} after", fontSize = 11.sp, color = c.ink600)
                            Text(FormatUtils.money(nextAccBal), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = SpaceGroteskFontFamily)
                        }
                    }
                }
            }
        }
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
                        viewModel.showToast("Please enter a valid deadline date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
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
                        targetAmount = gTarget.toDoubleOrNull() ?: 0.0,
                        deadline = gDeadline,
                        color = gColor,
                        icon = gIcon,
                        fulfillmentPlan = gPlan,
                        note = combinedNote,
                        initialDeposit = gInitDep.toDoubleOrNull() ?: 0.0,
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
                PocketMoneyInput(value = gTarget, onValueChange = { gTarget = it })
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
                GOAL_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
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
                    PocketMoneyInput(value = gInitDep, onValueChange = { gInitDep = it })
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

    // Confirm Delete Goal Transaction Modal
    PocketModal(
        open = confirmDeleteGoalTxn != null,
        onClose = { confirmDeleteGoalTxn = null },
        title = "Delete goal transaction?",
        sub = confirmDeleteGoalTxn?.second?.let { "${FormatUtils.money(it.amount)} on ${FormatUtils.formatDate(it.date)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { confirmDeleteGoalTxn = null })
            PocketBtn(
                text = "Delete",
                variant = BtnVariant.DANGER,
                onClick = {
                    val target = confirmDeleteGoalTxn ?: return@PocketBtn
                    viewModel.deleteGoalTransaction(txId = target.second.id, goalId = target.first)
                    confirmDeleteGoalTxn = null
                }
            )
        }
    ) {
        Text(
            text = "Deleting this transaction will recalculate the goal's saved progress and restore the linked account balance.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = c.ink700
        )
    }
}
