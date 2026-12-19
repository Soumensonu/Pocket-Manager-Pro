package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ProfileMetadata
import com.example.domain.CategorySlice
import com.example.domain.DashboardData
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class ProfileIconChoice(val key: String, val label: String, val vector: ImageVector)

private val PROFILE_ICON_OPTIONS = listOf(
    ProfileIconChoice("person", "Personal", Icons.Default.Person),
    ProfileIconChoice("business", "Business", Icons.Default.Work),
    ProfileIconChoice("family", "Family", Icons.Default.Groups),
    ProfileIconChoice("store", "Store", Icons.Default.Storefront),
    ProfileIconChoice("wallet", "Wallet", Icons.Default.AccountBalanceWallet)
)

private fun resolveProfileIconVector(iconKey: String): ImageVector {
    return PROFILE_ICON_OPTIONS.find { it.key == iconKey.lowercase().trim() }?.vector
        ?: Icons.Default.Person
}

@Composable
fun DashboardScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var profileMenuOpen by remember { mutableStateOf(false) }
    var createProfileOpen by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var newProfileIcon by remember { mutableStateOf("business") }

    var quickReminderOpen by remember { mutableStateOf(false) }
    var qrTitle by remember { mutableStateOf("") }
    var qrDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var qrTime by remember { mutableStateOf("09:00") }
    var qrNotes by remember { mutableStateOf("") }
    var categorySheetSelection by remember { mutableStateOf<Int?>(null) }

    PocketSpeedDialFab(
        fabTestTag = "dashboard_speed_dial_fab",
        contentDescription = "Dashboard quick actions",
        actions = listOf(
            SpeedDialAction(
                label = "Income",
                subLabel = "Record money in",
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                accentColor = Color(0xFF12866A),
                testTag = "fab_action_income",
                onClick = { viewModel.openQuickAdd(QuickMode.INCOME) }
            ),
            SpeedDialAction(
                label = "Expense",
                subLabel = "Record money out",
                icon = Icons.AutoMirrored.Filled.TrendingDown,
                accentColor = Color(0xFFDC4C3F),
                testTag = "fab_action_expense",
                onClick = { viewModel.openQuickAdd(QuickMode.EXPENSE) }
            ),
            SpeedDialAction(
                label = "Transfer",
                subLabel = "Move between accounts",
                icon = Icons.Default.SwapHoriz,
                accentColor = Color(0xFF0E7490),
                testTag = "fab_action_transfer",
                onClick = { viewModel.openQuickAdd(QuickMode.TRANSFER) }
            ),
            SpeedDialAction(
                label = "Quick Reminder",
                subLabel = "Schedule alert or follow-up",
                icon = Icons.Default.Event,
                accentColor = Color(0xFFD97706),
                testTag = "fab_action_quick_reminder",
                onClick = {
                    qrTitle = ""
                    qrDate = FormatUtils.todayStr()
                    qrTime = "09:00"
                    qrNotes = ""
                    quickReminderOpen = true
                }
            )
        )
    )

    val dash = state.dash ?: return
    val s = dash.summary
    val expenseDelta = if (dash.prevExpense > 0) ((dash.monthExpense - dash.prevExpense) / dash.prevExpense) * 100.0 else 0.0

    PocketModal(
        open = quickReminderOpen,
        onClose = { quickReminderOpen = false },
        title = "Quick Reminder",
        sub = "Set a personal or financial reminder right from your dashboard",
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = { quickReminderOpen = false }
            )
            PocketBtn(
                text = "Save Reminder",
                variant = BtnVariant.PRIMARY,
                onClick = {
                    if (!isValidYmdDate(qrDate)) {
                        viewModel.showToast("Please enter a valid date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveReminder(
                        editId = null,
                        title = qrTitle,
                        description = qrNotes,
                        remindAt = "${qrDate.take(10)}T${qrTime.ifBlank { "09:00" }}",
                        recurrence = "none",
                        intervalCount = 1,
                        advanceMinutes = 0
                    )
                    quickReminderOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Reminder title") {
            PocketInput(
                value = qrTitle,
                onValueChange = { qrTitle = it },
                placeholder = "e.g. Pay electricity bill or call bank",
                imeAction = ImeAction.Next
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Date (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = qrDate,
                    onValueChange = { qrDate = it }
                )
            }
            PocketField(label = "Time", modifier = Modifier.weight(1f)) {
                PocketTimePickerInput(
                    value = qrTime,
                    onValueChange = { qrTime = it },
                    testTag = "quick_reminder_time_picker_input"
                )
            }
        }
        PocketField(label = "Notes (optional)") {
            PocketInput(
                value = qrNotes,
                onValueChange = { qrNotes = it },
                placeholder = "Any extra details...",
                singleLine = false,
                imeAction = ImeAction.Done
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Dashboard Top Header with Tactile 3D Profile Switcher Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .shadow(
                        elevation = 5.dp,
                        shape = CircleShape,
                        ambientColor = c.brand600.copy(alpha = 0.25f),
                        spotColor = c.brand600.copy(alpha = 0.3f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(c.paper50, c.paper200)
                        )
                    )
                    .border(1.2.dp, c.brand600.copy(alpha = 0.35f), CircleShape)
                    .clickable { profileMenuOpen = true }
                    .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(c.brand600, c.brand700)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = resolveProfileIconVector(state.activeProfile.icon),
                        contentDescription = state.activeProfile.name,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column {
                    Text(
                        text = "WORKSPACE",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.5.sp,
                        letterSpacing = 0.9.sp,
                        color = c.ink600
                    )
                    Text(
                        text = state.activeProfile.name,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.profiles.size > 1) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.brand50)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${FormatUtils.bn(state.profiles.size)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = c.brand700
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Switch Profile",
                    tint = c.brand600,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.paper50)
                    .border(1.dp, c.ink900.copy(alpha = 0.1f), CircleShape)
                    .clickable { viewModel.navigateTo(AppScreen.SETTINGS) }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ManageAccounts,
                    contentDescription = "Manage profiles",
                    tint = c.brand600,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Manage",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = c.ink800
                )
            }
        }

        // Prominent Pending SMS Review Queue Card at top of Dashboard (Zero Silent Auto-Entry)
        if (state.featureFlags.smartSmsGmailReader && state.detectedPayments.isNotEmpty()) {
            val pendingCount = state.detectedPayments.size
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.amberGlow.copy(alpha = 0.13f))
                    .border(1.5.dp, Color(0xFFB4791B).copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                    .padding(14.dp)
                    .testTag("dashboard_pending_sms_review_card"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFFD97706)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sms,
                            contentDescription = "Pending SMS review",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Pending SMS Review (${FormatUtils.bn(pendingCount)} New)",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = c.ink900
                            )
                        }
                        Text(
                            text = "Not added to balances yet — Decline or Approve & Process each alert",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink700
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.detectedPayments.take(3).forEach { dp ->
                        PendingSmsQueueItemCard(
                            detected = dp,
                            onDecline = { viewModel.declineDetectedPayment(dp) },
                            onApproveAndProcess = { viewModel.openSmsReviewWizard(dp) }
                        )
                    }
                }

                if (pendingCount > 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        PocketBtn(
                            text = "View all ${FormatUtils.bn(pendingCount)} pending SMS",
                            size = BtnSize.XS,
                            variant = BtnVariant.OUTLINE,
                            onClick = { viewModel.openNotificationCenter() }
                        )
                    }
                }
            }
        }

        HeroCardSection(dash = dash, onNavigate = { viewModel.navigateTo(it) })

        // Switch Profile Modal
        PocketModal(
            open = profileMenuOpen,
            onClose = { profileMenuOpen = false },
            title = "Switch Profile",
            sub = "Each profile maintains its own isolated accounts, transactions, budgets, debts & goals",
            footer = {
                PocketBtn(
                    text = "Close",
                    variant = BtnVariant.GHOST,
                    onClick = { profileMenuOpen = false }
                )
                PocketBtn(
                    text = "+ Create New Profile",
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        profileMenuOpen = false
                        newProfileName = ""
                        newProfileIcon = "business"
                        createProfileOpen = true
                    }
                )
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.profiles.forEach { prof ->
                    val isActive = prof.id == state.activeProfile.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isActive) c.brand50 else c.paper200.copy(alpha = 0.55f))
                            .border(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) c.brand600 else c.ink900.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                viewModel.switchProfile(prof.id)
                                profileMenuOpen = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isActive) c.brand600 else c.paper50)
                                .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = resolveProfileIconVector(prof.icon),
                                contentDescription = prof.name,
                                tint = if (isActive) Color.White else c.brand600,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = prof.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = c.ink900
                                )
                                if (isActive) {
                                    PocketBadge(text = "Active", tone = BadgeTone.GOOD)
                                }
                            }
                            Text(
                                text = "Created ${FormatUtils.shortDate(prof.createdAt)}",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                        }
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Active profile",
                                tint = c.brand600,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Switch to ${prof.name}",
                                tint = c.ink600,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Create New Profile Modal from Dashboard
        PocketModal(
            open = createProfileOpen,
            onClose = { createProfileOpen = false },
            title = "Create New Profile",
            sub = "Start a fresh isolated ledger (e.g., Business, Family, Shop, Freelance)",
            footer = {
                PocketBtn(
                    text = "Cancel",
                    variant = BtnVariant.GHOST,
                    onClick = { createProfileOpen = false }
                )
                PocketBtn(
                    text = "Create & Switch",
                    variant = BtnVariant.PRIMARY,
                    onClick = {
                        if (newProfileName.isBlank()) {
                            viewModel.showToast("Enter a profile name", com.example.viewmodel.ToastKind.ERROR)
                        } else {
                            viewModel.createProfile(newProfileName, newProfileIcon)
                            createProfileOpen = false
                        }
                    }
                )
            }
        ) {
            PocketField(label = "Profile name") {
                PocketInput(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    placeholder = "e.g. Business, Family, Shop",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Profile icon") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PROFILE_ICON_OPTIONS.forEach { opt ->
                        val selected = newProfileIcon == opt.key
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) c.brand50 else c.paper200)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) c.brand600 else c.ink900.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable { newProfileIcon = opt.key }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = opt.vector,
                                contentDescription = opt.label,
                                tint = if (selected) c.brand700 else c.ink600,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = opt.label,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (selected) c.brand700 else c.ink800
                            )
                        }
                    }
                }
            }
        }

        // Alert banners
        if (state.featureFlags.goalsAndBudgets && (s.overBudgetCount > 0 || s.budgetProgress > 90.0)) {
            val overNames = dash.budgets.filter { it.progress > 100.0 || it.items.any { item -> item.progress > 100.0 } }
                .joinToString(", ") { it.name }
            AlertBanner(
                text = if (s.overBudgetCount > 0) "OVER BUDGET ALERT: ${FormatUtils.bn(s.overBudgetCount)} budget(s) exceeded ($overNames) — ${FormatUtils.pct(s.budgetProgress)} used."
                else "Active budgets are ${FormatUtils.pct(s.budgetProgress)} used — ${FormatUtils.money(max(0.0, s.budgetTotal - s.budgetSpent))} left to spend.",
                cta = "Open budgets",
                isDanger = s.overBudgetCount > 0 || s.budgetProgress >= 100.0,
                onClick = { viewModel.navigateTo(AppScreen.BUDGETS) }
            )
        }
        if (state.featureFlags.debtsAndLoans && s.overdueCount > 0) {
            AlertBanner(
                text = "${FormatUtils.bn(s.overdueCount)} debt(s) past due — ${FormatUtils.money(s.overdueAmount)} outstanding. Send an SMS/WhatsApp reminder.",
                cta = "Review dues",
                isDanger = true,
                onClick = { viewModel.navigateTo(AppScreen.DEBTS) }
            )
        }
        if (state.featureFlags.splitAndShare && s.splitUnsettled > 1.0) {
            AlertBanner(
                text = "${FormatUtils.money(s.splitUnsettled)} is still unsettled across your split groups.",
                cta = "Settle up",
                isDanger = false,
                onClick = { viewModel.navigateTo(AppScreen.SPLIT) }
            )
        }

        // Quick-access Expense Attribution Report Card (Family Member Report / Staff & Asset Report)
        MemberReportShortcutCard(
            state = state,
            testTag = "dashboard_member_report_card",
            compact = false,
            onClick = { viewModel.navigateTo(AppScreen.MEMBER_REPORT) }
        )

        // 6 Module Feature Cards
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(text = "Your modules at a glance")

            ModuleFeatureCard(
                title = "Accounts",
                caption = "${FormatUtils.bn(dash.accounts.size)} accounts linked",
                iconName = "wallet",
                accentHex = "#0b6b54",
                metrics = listOf(
                    Triple("Net worth", FormatUtils.money(dash.totalBalance, compact = true), BadgeTone.GOOD),
                    Triple("In this month", FormatUtils.money(dash.monthIncome, compact = true), BadgeTone.GOOD),
                    Triple("Out this month", FormatUtils.money(dash.monthExpense, compact = true), BadgeTone.BAD)
                ),
                statusText = if (dash.totalBalance >= 0) "Healthy — all accounts in the green" else "One or more accounts are negative",
                statusTone = if (dash.totalBalance >= 0) BadgeTone.GOOD else BadgeTone.BAD,
                ctaLabel = "Manage accounts",
                onClick = { viewModel.navigateTo(AppScreen.ACCOUNTS) }
            )

            ModuleFeatureCard(
                title = "Transactions",
                caption = "Income, expense & transfer ledger",
                iconName = "arrow-left-right",
                accentHex = "#0e7490",
                metrics = listOf(
                    Triple("Today in", FormatUtils.money(dash.todayIncome, compact = true), BadgeTone.GOOD),
                    Triple("Today out", FormatUtils.money(dash.todayExpense, compact = true), BadgeTone.BAD),
                    Triple("Net today", FormatUtils.money(dash.todayNet, sign = true, compact = true), if (dash.todayNet >= 0) BadgeTone.GOOD else BadgeTone.BAD)
                ),
                statusText = "${if (expenseDelta <= 0) "Spending is down" else "Spending is up"} ${FormatUtils.pct(abs(expenseDelta), 1)} vs last month",
                statusTone = if (expenseDelta <= 0) BadgeTone.GOOD else BadgeTone.WARN,
                progress = if (dash.monthIncome > 0) min(100.0, (dash.monthExpense / dash.monthIncome) * 100.0) else 0.0,
                ctaLabel = "Open ledger",
                onClick = { viewModel.navigateTo(AppScreen.TRANSACTIONS) }
            )

            if (state.featureFlags.goalsAndBudgets) {
                ModuleFeatureCard(
                    title = "Budgets",
                    caption = "${FormatUtils.bn(dash.budgets.size)} active plans",
                    iconName = "folder",
                    accentHex = "#7c3aed",
                    metrics = listOf(
                        Triple("Planned", FormatUtils.money(s.budgetTotal, compact = true), BadgeTone.NEUTRAL),
                        Triple("Spent", FormatUtils.money(s.budgetSpent, compact = true), if (s.budgetProgress > 90) BadgeTone.BAD else BadgeTone.WARN),
                        Triple("Left", FormatUtils.money(max(0.0, s.budgetTotal - s.budgetSpent), compact = true), BadgeTone.GOOD)
                    ),
                    statusText = if (s.budgetProgress > 100) "Over budget — review your plans" else "${FormatUtils.pct(s.budgetProgress)} of the plan used",
                    statusTone = if (s.budgetProgress > 100) BadgeTone.BAD else if (s.budgetProgress > 80) BadgeTone.WARN else BadgeTone.GOOD,
                    progress = s.budgetProgress,
                    ctaLabel = "Open planner",
                    onClick = { viewModel.navigateTo(AppScreen.BUDGETS) }
                )
            }

            if (state.featureFlags.splitAndShare) {
                ModuleFeatureCard(
                    title = "Split & Shares",
                    caption = "${FormatUtils.bn(dash.groups.size)} group expenses",
                    iconName = "users",
                    accentHex = "#2f9e7d",
                    metrics = listOf(
                        Triple("Group spend", FormatUtils.money(dash.groups.sumOf { it.totalExpense }, compact = true), BadgeTone.NEUTRAL),
                        Triple("You get back", FormatUtils.money(max(0.0, dash.groups.sumOf { it.myNet }), compact = true), BadgeTone.GOOD),
                        Triple("Unsettled", FormatUtils.money(s.splitUnsettled, compact = true), if (s.splitUnsettled > 0) BadgeTone.WARN else BadgeTone.GOOD)
                    ),
                    statusText = if (s.splitUnsettled > 0.5) "Some members still owe their share" else "Everything settled up",
                    statusTone = if (s.splitUnsettled > 0.5) BadgeTone.WARN else BadgeTone.GOOD,
                    ctaLabel = "Open groups",
                    onClick = { viewModel.navigateTo(AppScreen.SPLIT) }
                )
            }

            if (state.featureFlags.debtsAndLoans) {
                ModuleFeatureCard(
                    title = "Debts & Dues",
                    caption = "Lending, borrowing & SMS alerts",
                    iconName = "banknote",
                    accentHex = "#b83a55",
                    metrics = listOf(
                        Triple("You receive", FormatUtils.money(s.receivable, compact = true), BadgeTone.GOOD),
                        Triple("You owe", FormatUtils.money(s.payable, compact = true), BadgeTone.BAD),
                        Triple("Overdue", FormatUtils.bn(s.overdueCount), if (s.overdueCount > 0) BadgeTone.BAD else BadgeTone.NEUTRAL)
                    ),
                    statusText = if (s.netDebt >= 0) "Net position: you are owed ${FormatUtils.money(s.netDebt, compact = true)}"
                    else "Net position: you owe ${FormatUtils.money(abs(s.netDebt), compact = true)}",
                    statusTone = if (s.netDebt >= 0) BadgeTone.GOOD else BadgeTone.BAD,
                    ctaLabel = "Manage dues",
                    onClick = { viewModel.navigateTo(AppScreen.DEBTS) }
                )
            }

            if (state.featureFlags.goalsAndBudgets) {
                ModuleFeatureCard(
                    title = "Savings Goals",
                    caption = "${FormatUtils.bn(dash.goals.size)} goals in progress",
                    iconName = "target",
                    accentHex = "#e39a2c",
                    metrics = listOf(
                        Triple("Saved", FormatUtils.money(s.goalSaved, compact = true), BadgeTone.GOOD),
                        Triple("Target", FormatUtils.money(s.goalTarget, compact = true), BadgeTone.NEUTRAL),
                        Triple("To go", FormatUtils.money(max(0.0, s.goalTarget - s.goalSaved), compact = true), BadgeTone.WARN)
                    ),
                    statusText = "${FormatUtils.pct(s.goalProgress)} of all targets reached",
                    statusTone = BadgeTone.GOOD,
                    progress = s.goalProgress,
                    ctaLabel = "Open goals",
                    onClick = { viewModel.navigateTo(AppScreen.GOALS) }
                )
            }
        }

        // Last 14 Days Trend Chart
        Panel {
            PanelHead(
                title = "Last 14 days",
                sub = "Money in versus money out, day by day",
                icon = { Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = c.brand600, modifier = Modifier.size(18.dp)) },
                right = {
                    Text(
                        text = "Full insights →",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = c.brand600,
                        modifier = Modifier.clickable { viewModel.navigateTo(AppScreen.INSIGHTS) }
                    )
                }
            )
            TrendChart(data = dash.trend)
        }

        // Where it went (Interactive Category Donut)
        Panel {
            val monthTotalPaise = remember(dash.monthExpense) {
                MemberExpenseReportEngine.toMinorUnits(dash.monthExpense)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = monthTotalPaise > 0L || dash.categorySplit.isNotEmpty()) {
                        categorySheetSelection = CATEGORY_SHEET_ALL_ID
                    }
                    .testTag("where_it_went_header_btn")
            ) {
                PanelHead(
                    title = "Where it went",
                    sub = "This month by category · Tap to inspect",
                    icon = { PocketIco(name = "folder", tint = c.brand600, size = 18.dp) },
                    right = if (monthTotalPaise > 0L || dash.categorySplit.isNotEmpty()) {
                        {
                            Text(
                                text = "All →",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = c.brand600,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    } else null
                )
            }
            if (dash.categorySplit.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { categorySheetSelection = CATEGORY_SHEET_ALL_ID }
                        .padding(vertical = 4.dp)
                        .testTag("where_it_went_donut_btn")
                ) {
                    DonutChart(
                        data = dash.categorySplit,
                        centerContent = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "SPENT",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 9.5.sp,
                                    color = c.ink600
                                )
                                Text(
                                    text = MemberExpenseReportEngine.formatMinorUnits(monthTotalPaise, compact = true),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = c.ink900
                                )
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    dash.categorySplit.take(5).forEach { slice ->
                        val slicePaise = remember(slice.value) {
                            MemberExpenseReportEngine.toMinorUnits(slice.value)
                        }
                        val sliceBp = remember(slicePaise, monthTotalPaise) {
                            MemberExpenseReportEngine.shareBasisPoints(slicePaise, monthTotalPaise)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { categorySheetSelection = slice.id }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("where_it_went_cat_row_${slice.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(slice.color))
                            )
                            Text(
                                text = slice.name,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = c.ink700,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = MemberExpenseReportEngine.formatMinorUnits(slicePaise, compact = true),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = c.ink900
                            )
                            Text(
                                text = MemberExpenseReportEngine.formatBasisPointsPct(sliceBp),
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600,
                                modifier = Modifier.width(42.dp),
                                textAlign = TextAlign.End
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Open ${slice.name} transactions",
                                tint = c.ink600.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (dash.categorySplit.size > 5) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { categorySheetSelection = CATEGORY_SHEET_ALL_ID }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("where_it_went_all_cats_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "View all ${FormatUtils.bn(dash.categorySplit.size)} categories",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = c.brand600
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "View all categories",
                                tint = c.brand600,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else if (monthTotalPaise > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { categorySheetSelection = CATEGORY_SHEET_ALL_ID }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .testTag("where_it_went_uncategorized_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Uncategorized spending this month",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = c.ink900
                        )
                        Text(
                            text = "${MemberExpenseReportEngine.formatMinorUnits(monthTotalPaise)} · Tap to assign categories",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Inspect uncategorized expenses",
                        tint = c.brand600,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                EmptyStateBox(
                    title = "No spending yet this month",
                    sub = "Add an expense and the breakdown appears here",
                    iconName = "folder"
                )
            }
        }

        // Recent Activity
        Panel {
            PanelHead(
                title = "Recent activity",
                sub = "Your last 6 entries",
                icon = { PocketIco(name = "arrow-left-right", tint = c.brand600, size = 18.dp) },
                right = {
                    Text(
                        text = "See all →",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = c.brand600,
                        modifier = Modifier.clickable { viewModel.navigateTo(AppScreen.TRANSACTIONS) }
                    )
                }
            )
            if (dash.recent.isNotEmpty()) {
                Column {
                    dash.recent.take(6).forEachIndexed { idx, t ->
                        if (idx > 0) {
                            HorizontalDivider(color = c.ink900.copy(alpha = 0.07f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openTransactionDetail(t) }
                                .padding(vertical = 10.dp)
                                .testTag("dashboard_recent_tx_${t.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val iconTint = when (t.type) {
                                "income" -> c.brand600
                                "expense" -> c.coral
                                else -> c.ink700
                            }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(iconTint.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (t.type) {
                                        "income" -> Icons.AutoMirrored.Filled.TrendingDown
                                        "expense" -> Icons.AutoMirrored.Filled.TrendingUp
                                        else -> Icons.Default.SwapHoriz
                                    },
                                    contentDescription = t.type,
                                    tint = iconTint,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = t.categoryName ?: if (t.type == "transfer") "Account transfer" else (t.party ?: "Entry"),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = c.ink900,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (state.featureFlags.notesAndChecklists && t.linkedNoteId != null) {
                                        LinkedNoteCardChip()
                                    }
                                }
                                val subtitle = buildString {
                                    append(FormatUtils.shortDate(t.date))
                                    t.accountName?.let { append(" · $it") }
                                    if (t.type == "transfer" && t.toAccountName != null) append(" → ${t.toAccountName}")
                                    t.note?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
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
                            val prefix = when (t.type) {
                                "income" -> "+"
                                "expense" -> "−"
                                else -> ""
                            }
                            Text(
                                text = "$prefix${FormatUtils.money(t.amount)}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = iconTint
                            )
                        }
                    }
                }
            } else {
                EmptyStateBox(
                    title = "No entries yet",
                    sub = "Use the quick actions above to record your first one"
                )
            }
        }
    }

    CategoryTransactionsSheet(
        selectedCategoryId = categorySheetSelection,
        state = state,
        viewModel = viewModel,
        onSelectCategoryId = { categorySheetSelection = it },
        onDismiss = { categorySheetSelection = null }
    )
}

@Composable
private fun HeroCardSection(
    dash: DashboardData,
    onNavigate: (AppScreen) -> Unit
) {
    val rate = dash.summary.savingsRate
    val todayNet = dash.todayNet
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF10312A), Color(0xFF08130F), Color(0xFF14372E))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PocketIco(name = "wallet", size = 13.dp, tint = Color(0xFF4EE0B0))
                Text(
                    text = "NET WORTH · ${FormatUtils.bn(dash.accounts.size)} ACCOUNTS",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFFE2E9E1)
                )
            }
            Text(
                text = FormatUtils.formatDate(dash.today, withDay = true),
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.55f)
            )
        }

        Text(
            text = FormatUtils.money(dash.totalBalance),
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 34.sp,
            color = Color.White
        )

        // Today pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HeroPill(label = "Today in", value = FormatUtils.money(dash.todayIncome), color = Color(0xFF4EE0B0))
            HeroPill(label = "Today out", value = FormatUtils.money(dash.todayExpense), color = Color(0xFFFF8E80))
            HeroPill(
                label = "Net today",
                value = FormatUtils.money(todayNet, sign = true),
                color = if (todayNet >= 0) Color(0xFFF2B455) else Color(0xFFFF8E80)
            )
        }

        // Horizontal account strip
        if (dash.accounts.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dash.accounts.forEach { a ->
                    val accColor = parseHexColor(a.color, Color(0xFF4EE0B0))
                    Row(
                        modifier = Modifier
                            .widthIn(min = 156.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .clickable { onNavigate(AppScreen.ACCOUNTS) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(accColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            PocketIco(name = a.icon, size = 15.dp, tint = Color.White)
                        }
                        Column {
                            Text(
                                text = a.name,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = Color(0xFFE2E9E1),
                                maxLines = 1
                            )
                            Text(
                                text = FormatUtils.money(a.balance),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Savings rate inset card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PocketRing(
                    value = max(0.0, rate),
                    size = 76.dp,
                    stroke = 7.dp,
                    color = Color(0xFFE39A2C)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${FormatUtils.bn(rate.roundToInt())}%",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                        Text(
                            text = "SAVED",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 8.5.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    HeroSummaryRow("Income this month", FormatUtils.money(dash.monthIncome), Color(0xFF4EE0B0))
                    HeroSummaryRow("Spent this month", FormatUtils.money(dash.monthExpense), Color(0xFFFF8E80))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                    HeroSummaryRow("Left over", FormatUtils.money(dash.monthNet), Color.White, bold = true)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("AVG DAILY SPEND", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), fontFamily = PlusJakartaFontFamily)
                    Text(
                        text = FormatUtils.money(dash.summary.avgDailyExpense),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontFamily = SpaceGroteskFontFamily
                    )
                }
                val vsPrevText = if (dash.prevExpense > 0) {
                    val diffPct = abs(((dash.monthExpense - dash.prevExpense) / dash.prevExpense) * 100.0)
                    "${if (dash.monthExpense <= dash.prevExpense) "−" else "+"}${FormatUtils.pct(diffPct, 1)}"
                } else "—"
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("VS LAST MONTH", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), fontFamily = PlusJakartaFontFamily)
                    Text(
                        text = vsPrevText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dash.monthExpense <= dash.prevExpense) Color(0xFF4EE0B0) else Color(0xFFFF8E80),
                        fontFamily = SpaceGroteskFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPill(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = label, fontFamily = PlusJakartaFontFamily, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.65f))
        Text(text = value, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = color)
    }
}

@Composable
private fun HeroSummaryRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.65f))
        Text(
            text = value,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (bold) 14.sp else 12.5.sp,
            color = color
        )
    }
}

@Composable
private fun AlertBanner(
    text: String,
    cta: String,
    isDanger: Boolean,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    val tint = if (isDanger) c.coral else c.amberGlow
    Panel(padded = false) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tint.copy(alpha = 0.12f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 12.sp,
                color = c.ink900,
                modifier = Modifier.weight(1f)
            )
            PocketBtn(
                text = cta,
                size = BtnSize.SM,
                variant = if (isDanger) BtnVariant.DANGER else BtnVariant.AMBER,
                onClick = onClick
            )
        }
    }
}

@Composable
private fun ModuleFeatureCard(
    title: String,
    caption: String,
    iconName: String,
    accentHex: String,
    metrics: List<Triple<String, String, BadgeTone>>,
    statusText: String,
    statusTone: BadgeTone,
    progress: Double? = null,
    ctaLabel: String,
    onClick: () -> Unit
) {
    val c = PocketTheme.colors
    val accent = parseHexColor(accentHex)

    Panel(padded = false, onClick = onClick) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(Brush.horizontalGradient(listOf(accent, Color.Transparent)))
        )
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    PocketIco(name = iconName, size = 20.dp, tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.ink900
                    )
                    Text(
                        text = caption,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = ctaLabel,
                    tint = c.ink600,
                    modifier = Modifier.size(16.dp)
                )
            }

            WellBox(padding = 10.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    metrics.forEach { (mLabel, mVal, mTone) ->
                        val vColor = when (mTone) {
                            BadgeTone.GOOD -> c.brand600
                            BadgeTone.BAD -> c.coral
                            BadgeTone.WARN -> Color(0xFFB4791B)
                            else -> c.ink900
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mLabel.uppercase(),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = c.ink600,
                                maxLines = 1
                            )
                            Text(
                                text = mVal,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = vColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val stColor = when (statusTone) {
                    BadgeTone.GOOD -> c.brand600
                    BadgeTone.BAD -> c.coral
                    BadgeTone.WARN -> Color(0xFFB4791B)
                    else -> c.ink700
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = statusText,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = stColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (progress != null) {
                        Text(
                            text = "${FormatUtils.bn(progress.roundToInt())}%",
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }
                if (progress != null) {
                    PocketBar(value = progress, color = accent, height = 6.dp)
                }
            }
        }
    }
}

// ============================================================================
// INSIGHTS SCREEN
// ============================================================================

@Composable
fun InsightsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val dash = state.dash ?: return
    val c = PocketTheme.colors
    val context: Context = LocalContext.current
    var daysStr by remember { mutableStateOf("30") }
    val dayCount = daysStr.toIntOrNull() ?: 30
    val toDate = FormatUtils.todayStr()
    val fromDate = FormatUtils.addDays(toDate, -(dayCount - 1))

    val scoped = remember(state.txs, fromDate, toDate) {
        state.txs.filter { it.date in fromDate..toDate }
    }
    val income = scoped.filter { it.type == "income" }.sumOf { it.amount }
    val expense = scoped.filter { it.type == "expense" }.sumOf { it.amount }
    val transfer = scoped.filter { it.type == "transfer" }.sumOf { it.amount }

    val byCategory = remember(scoped) {
        val map = LinkedHashMap<String, CategorySlice>()
        var idx = 1
        scoped.filter { it.type == "expense" }.forEach { t ->
            val name = t.parentName ?: t.categoryName ?: "Uncategorised"
            val cur = map[name]
            if (cur == null) {
                map[name] = CategorySlice(id = idx++, name = name, color = t.categoryColor, value = t.amount)
            } else {
                map[name] = cur.copy(value = cur.value + t.amount)
            }
        }
        map.values.sortedByDescending { it.value }
    }

    val weekdayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val weekdayData = remember(scoped) {
        val totals = DoubleArray(7)
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        scoped.filter { it.type == "expense" }.forEach { t ->
            try {
                val d = sdf.parse(t.date.take(10))
                if (d != null) {
                    cal.time = d
                    val dow = (cal.get(java.util.Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
                    totals[dow] += t.amount
                }
            } catch (_: Exception) {}
        }
        weekdayNames.mapIndexed { i, name -> name to totals[i] }
    }

    val story = remember(scoped, byCategory, weekdayData, income, expense, dayCount, dash, state.goals) {
        if (scoped.isEmpty()) {
            listOf("No activity in this window yet. Widen the range to see your history.")
        } else {
            buildList {
                val rate = if (income > 0) ((income - expense) / income) * 100.0 else 0.0
                val toneDesc = when {
                    rate >= 20 -> ", which is a strong position"
                    rate >= 0 -> ", which is workable"
                    else -> ", meaning spending outpaced income"
                }
                add("You earned ${FormatUtils.money(income)} and spent ${FormatUtils.money(expense)} over the last ${FormatUtils.bn(dayCount)} days — a savings rate of ${FormatUtils.pct(rate, 1)}$toneDesc.")
                byCategory.firstOrNull()?.let { top ->
                    add("Your biggest outflow is ${top.name} at ${FormatUtils.money(top.value)} (${FormatUtils.pct(if (expense > 0) (top.value / expense) * 100.0 else 0.0)} of all spending).")
                }
                val peak = weekdayData.maxByOrNull { it.second }
                if (peak != null && peak.second > 0) {
                    add("${peak.first} is your heaviest spending day (${FormatUtils.money(peak.second)} total).")
                }
                val avg = expense / max(1, dayCount)
                add("Average daily burn is ${FormatUtils.money(avg)}. At this pace a full month costs about ${FormatUtils.money(avg * 30)}.")
                if (dash.summary.overdueCount > 0) {
                    add("${FormatUtils.bn(dash.summary.overdueCount)} debt record(s) are overdue, worth ${FormatUtils.money(dash.summary.overdueAmount)} — worth a reminder today.")
                }
                val nextGoal = state.goals.filter { !it.deadline.isNullOrBlank() && it.saved < it.targetAmount }
                    .minByOrNull { it.deadline!! }
                if (nextGoal != null) {
                    add("Nearest goal deadline: ${nextGoal.name} — ${FormatUtils.money(nextGoal.remaining)} to go, about ${FormatUtils.money(nextGoal.perDayNeeded)} a day.")
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1-tap Expense Attribution Report Entry Card
        MemberReportShortcutCard(
            state = state,
            testTag = "insights_member_report_card",
            compact = false,
            onClick = { viewModel.navigateTo(AppScreen.MEMBER_REPORT) }
        )

        Panel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Full financial summary",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "${FormatUtils.formatDate(fromDate)} – ${FormatUtils.formatDate(toDate)}",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = c.ink600
                    )
                }
                PocketBtn(
                    text = "Export CSV",
                    size = BtnSize.SM,
                    variant = BtnVariant.NEUTRAL,
                    onClick = { viewModel.shareExportFile(context, "transactions") }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SegmentedControl(
                value = daysStr,
                onChange = { daysStr = it },
                options = listOf(
                    SegmentOption("7", "7 days"),
                    SegmentOption("30", "30 days"),
                    SegmentOption("90", "3 months"),
                    SegmentOption("365", "1 year")
                )
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Income",
                    value = FormatUtils.money(income, compact = true),
                    sub = "${FormatUtils.bn(scoped.count { it.type == "income" })} entries",
                    tone = BadgeTone.GOOD,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Expense",
                    value = FormatUtils.money(expense, compact = true),
                    sub = "${FormatUtils.bn(scoped.count { it.type == "expense" })} entries",
                    tone = BadgeTone.BAD,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Net savings",
                    value = FormatUtils.money(income - expense, compact = true),
                    sub = if (income > 0) "Rate ${FormatUtils.pct(((income - expense) / income) * 100.0)}" else "—",
                    tone = if (income - expense >= 0) BadgeTone.GOOD else BadgeTone.BAD,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Transfers",
                    value = FormatUtils.money(transfer, compact = true),
                    sub = "${FormatUtils.money(expense / max(1, dayCount), compact = true)}/day avg",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Written narrative
        Panel {
            PanelHead(
                title = "Written summary",
                sub = "Auto-generated from your live ledger",
                icon = { PocketIco(name = "sparkles", tint = c.brand600, size = 18.dp) }
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                story.forEach { line ->
                    WellBox(padding = 10.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(c.brand500)
                            )
                            Text(
                                text = line,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.5.sp,
                                color = c.ink800
                            )
                        }
                    }
                }
            }
        }

        // Six Month Cashflow
        Panel {
            PanelHead(
                title = "Six month cashflow",
                sub = "Income, expense and what stayed behind",
                icon = { PocketIco(name = "trending-up", tint = c.brand600, size = 18.dp) }
            )
            CashflowChart(data = dash.cashflow)
        }

        // Category breakdown
        Panel {
            PanelHead(
                title = "Category breakdown",
                sub = "Rolled up to main categories",
                right = { PocketBadge(text = "${FormatUtils.bn(byCategory.size)} buckets") }
            )
            if (byCategory.isNotEmpty()) {
                DonutChart(
                    data = byCategory.take(7),
                    centerContent = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("TOTAL", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                            Text(
                                text = FormatUtils.money(expense, compact = true),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.ink900,
                                fontFamily = SpaceGroteskFontFamily
                            )
                        }
                    }
                )
            } else {
                EmptyStateBox(title = "Nothing to break down", sub = "Try a wider date range")
            }
        }

        // Day of week radar
        Panel {
            PanelHead(
                title = "Day of week pattern",
                sub = "Which days drain your wallet"
            )
            CategoryRadar(data = weekdayData)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekdayData.forEach { (dName, dVal) ->
                    WellBox(
                        modifier = Modifier.weight(1f),
                        padding = 6.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = FormatUtils.money(dVal, compact = true),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp,
                                color = c.ink900,
                                maxLines = 1
                            )
                            Text(
                                text = dName,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 9.sp,
                                color = c.ink600
                            )
                        }
                    }
                }
            }
        }

        // Budget vs Actual & Savings Line
        Panel {
            PanelHead(
                title = "Budget vs actual",
                sub = "How closely the plan was followed"
            )
            if (state.budgets.isNotEmpty()) {
                HorizontalBars(
                    data = state.budgets.take(6).map {
                        ComparisonBarRow(name = it.name, planned = it.amount, actual = it.spent)
                    }
                )
            } else {
                EmptyStateBox(title = "No budgets yet", sub = "Create one from the Budgets page")
            }
        }

        Panel {
            PanelHead(
                title = "Savings trend",
                sub = "Monthly surplus over the last 6 months"
            )
            SavingsLine(data = dash.cashflow.map { it.label to it.savings })
        }
    }
}
