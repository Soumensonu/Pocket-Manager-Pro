package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AlertCategory
import com.example.domain.FormatUtils
import com.example.domain.PocketNotificationManager
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel

@Composable
fun UnifiedNotificationCenterModal(
    open: Boolean,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    if (!open) return
    val c = PocketTheme.colors
    val context = LocalContext.current
    var filterCat by remember { mutableStateOf<AlertCategory?>(null) }
    var pasteSmsOpen by remember { mutableStateOf(false) }
    var sampleSmsText by remember {
        mutableStateOf("Rs. 650.00 debited from A/c XX4821 via UPI to Swiggy on ${FormatUtils.todayStr()}. Ref 41928371.")
    }
    var systemNotifsEnabled by remember(open) {
        mutableStateOf(PocketNotificationManager.hasNotificationPermission(context))
    }
    val systemNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        systemNotifsEnabled = granted || PocketNotificationManager.hasNotificationPermission(context)
        if (systemNotifsEnabled) {
            PocketNotificationManager.ensureChannels(context)
            PocketNotificationManager.rescheduleAllActiveRemindersAsync(context)
            viewModel.showToast("System push notifications enabled!")
        } else {
            PocketNotificationManager.openNotificationSettings(context)
        }
    }

    val filteredAlerts = remember(state.unifiedAlerts, filterCat) {
        if (filterCat == null) state.unifiedAlerts
        else state.unifiedAlerts.filter { it.category == filterCat }
    }

    PocketModal(
        open = open,
        onClose = onClose,
        title = "Notification & Alert Center",
        sub = "Important reminders, recurring payments, over-budget alerts, tasks, dues & bank SMS",
        footer = {
            PocketBtn(
                text = "Auto-SMS Access",
                size = BtnSize.SM,
                variant = BtnVariant.OUTLINE,
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        viewModel.showToast("Open Android Settings › Notification Access to enable auto-detection")
                    }
                }
            )
            PocketBtn(
                text = "Close",
                variant = BtnVariant.PRIMARY,
                onClick = onClose
            )
        }
    ) {
        // Android System Push Notification Permission Status Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (systemNotifsEnabled) c.brand50 else c.amberGlow.copy(alpha = 0.14f))
                .border(
                    1.dp,
                    if (systemNotifsEnabled) c.brand600.copy(alpha = 0.35f) else Color(0xFFB4791B).copy(alpha = 0.4f),
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("notification_center_permission_status"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (systemNotifsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                contentDescription = null,
                tint = if (systemNotifsEnabled) c.brand600 else Color(0xFFB4791B),
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (systemNotifsEnabled) "Phone Notifications Active" else "Enable Phone Push Notifications",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = c.ink900
                )
                Text(
                    text = if (systemNotifsEnabled) {
                        "Reminders & Detected Bank SMS ring with sound & vibration"
                    } else {
                        "Allow alerts so scheduled reminders & bank SMS wake your phone"
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink700
                )
            }
            if (systemNotifsEnabled) {
                PocketBadge(text = "ON", tone = BadgeTone.GOOD)
            } else {
                PocketBtn(
                    text = "Enable",
                    size = BtnSize.XS,
                    variant = BtnVariant.PRIMARY,
                    testTag = "notification_center_enable_btn",
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            systemNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PocketNotificationManager.openNotificationSettings(context)
                        }
                    }
                )
            }
        }

        // Filter chips across all alert categories
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val categories: List<Pair<AlertCategory?, String>> = listOf(
                null to "All (${state.unifiedAlerts.size})",
                AlertCategory.REMINDER to "Reminders (${state.unifiedAlerts.count { it.category == AlertCategory.REMINDER }})",
                AlertCategory.RECURRING to "Recurring (${state.unifiedAlerts.count { it.category == AlertCategory.RECURRING }})",
                AlertCategory.BUDGET to "Budgets (${state.unifiedAlerts.count { it.category == AlertCategory.BUDGET }})",
                AlertCategory.AUTO_PAYMENT to "Bank SMS (${state.detectedPayments.size})",
                AlertCategory.DEBT to "Debts (${state.unifiedAlerts.count { it.category == AlertCategory.DEBT }})",
                AlertCategory.TASK to "Tasks (${state.unifiedAlerts.count { it.category == AlertCategory.TASK }})"
            )
            categories.forEach { pair ->
                val cat = pair.first
                val label = pair.second
                val active = filterCat == cat
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) c.brand600 else c.paper200)
                        .clickable { filterCat = cat }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = label,
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (active) Color.White else c.ink800
                    )
                }
            }
        }

        // Auto-Detected Bank / UPI Payments Queue
        if (state.detectedPayments.isNotEmpty() || filterCat == AlertCategory.AUTO_PAYMENT) {
            WellBox(padding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, tint = c.brand600, modifier = Modifier.size(18.dp))
                        Column {
                            Text(
                                text = "Detected Bank / UPI Messages (${state.detectedPayments.size})",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.ink900
                            )
                            Text(
                                text = "One tap to confirm into your ledger",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                    PocketBtn(
                        text = if (pasteSmsOpen) "Hide" else "+ Paste / Test SMS",
                        size = BtnSize.XS,
                        variant = BtnVariant.OUTLINE,
                        onClick = { pasteSmsOpen = !pasteSmsOpen }
                    )
                }

                if (pasteSmsOpen) {
                    Spacer(modifier = Modifier.height(8.dp))
                    PocketInput(
                        value = sampleSmsText,
                        onValueChange = { sampleSmsText = it },
                        placeholder = "Paste bank/UPI message here...",
                        singleLine = false,
                        autoCapitalize = false
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        PocketBtn(
                            text = "Parse & Add to Queue",
                            size = BtnSize.SM,
                            onClick = {
                                viewModel.simulateOrParseSmsToQueue(sampleSmsText)
                                pasteSmsOpen = false
                            }
                        )
                    }
                }

                if (state.detectedPayments.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.detectedPayments.forEach { dp ->
                            PendingSmsQueueItemCard(
                                detected = dp,
                                onDecline = { viewModel.declineDetectedPayment(dp) },
                                onApproveAndProcess = {
                                    onClose()
                                    viewModel.openSmsReviewWizard(dp)
                                }
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                PocketBtn(
                    text = if (pasteSmsOpen) "Hide SMS Parser" else "+ Paste / Test Bank SMS",
                    size = BtnSize.XS,
                    variant = BtnVariant.OUTLINE,
                    onClick = { pasteSmsOpen = !pasteSmsOpen }
                )
            }
            if (pasteSmsOpen) {
                WellBox(padding = 10.dp) {
                    PocketInput(
                        value = sampleSmsText,
                        onValueChange = { sampleSmsText = it },
                        placeholder = "Paste bank/UPI message here...",
                        singleLine = false,
                        autoCapitalize = false
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    PocketBtn(
                        text = "Detect & Queue Payment",
                        size = BtnSize.SM,
                        onClick = {
                            viewModel.simulateOrParseSmsToQueue(sampleSmsText)
                            pasteSmsOpen = false
                        }
                    )
                }
            }
        }

        // Unified Alert Feed
        if (filteredAlerts.isEmpty()) {
            EmptyStateBox(
                title = "All caught up!",
                sub = "No urgent reminders, over-budget warnings, due recurring bills, or overdue debts right now.",
                iconName = "calendar"
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredAlerts.forEach { alert ->
                    val badgeTone = if (alert.isUrgent) BadgeTone.BAD else BadgeTone.WARN
                    val catLabel = alert.category.label.uppercase()
                    val targetScreen = when (alert.targetRoute) {
                        "reminders" -> AppScreen.REMINDERS
                        "recurring" -> AppScreen.RECURRING
                        "budgets" -> AppScreen.BUDGETS
                        "debts" -> AppScreen.DEBTS
                        "tasks" -> AppScreen.TASKS
                        "transactions" -> AppScreen.TRANSACTIONS
                        else -> AppScreen.DASHBOARD
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.paper50)
                            .border(
                                1.dp,
                                if (alert.isUrgent) c.coral.copy(alpha = 0.35f) else c.ink900.copy(alpha = 0.09f),
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onClose()
                                if (alert.category == AlertCategory.AUTO_PAYMENT) {
                                    val matchingSms = state.detectedPayments.find { it.id == alert.entityId }
                                        ?: state.detectedPayments.firstOrNull()
                                    if (matchingSms != null) {
                                        viewModel.openSmsReviewWizard(matchingSms)
                                    } else {
                                        viewModel.navigateTo(targetScreen)
                                    }
                                } else {
                                    viewModel.navigateTo(targetScreen)
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (alert.isUrgent) c.coralSoft else c.amberGlow.copy(alpha = 0.18f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (alert.category) {
                                    AlertCategory.REMINDER -> Icons.Default.Event
                                    AlertCategory.RECURRING -> Icons.Default.Repeat
                                    AlertCategory.BUDGET -> Icons.Default.WarningAmber
                                    AlertCategory.DEBT -> Icons.Default.Payments
                                    AlertCategory.TASK -> Icons.Default.CheckCircleOutline
                                    AlertCategory.AUTO_PAYMENT -> Icons.Default.Sms
                                },
                                contentDescription = catLabel,
                                tint = if (alert.isUrgent) c.coral else Color(0xFFB4791B),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PocketBadge(text = catLabel, tone = badgeTone)
                                if (alert.badgeText.isNotBlank()) {
                                    Text(
                                        text = alert.badgeText,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (alert.isUrgent) c.coral else c.ink700
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = alert.title,
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.ink900
                            )
                            Text(
                                text = alert.subtitle,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        }
                        PocketBtn(
                            text = "Open",
                            size = BtnSize.XS,
                            variant = BtnVariant.OUTLINE,
                            onClick = {
                                onClose()
                                viewModel.navigateTo(targetScreen)
                            }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// GLOBAL SEARCH MODAL (Across all 12+ modules)
// ============================================================================

private data class SearchHit(
    val moduleLabel: String,
    val title: String,
    val subtitle: String,
    val rightValue: String? = null,
    val screen: AppScreen
)

@Composable
fun GlobalSearchModal(
    open: Boolean,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    if (!open) return
    val c = PocketTheme.colors
    var query by remember { mutableStateOf("") }

    val hits = remember(query, state) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else buildList {
            // 1. Transactions
            state.txs.filter {
                "${it.categoryName ?: ""} ${it.parentName ?: ""} ${it.party ?: ""} ${it.note ?: ""} ${it.accountName ?: ""} ${it.amount}".lowercase().contains(q)
            }.take(8).forEach { t ->
                add(
                    SearchHit(
                        moduleLabel = "Transaction",
                        title = t.categoryName ?: t.party ?: "Entry",
                        subtitle = "${t.date} · ${t.accountName ?: ""} ${t.party?.let { "· $it" } ?: ""} ${t.note?.let { "· $it" } ?: ""}",
                        rightValue = "${if (t.type == "income") "+" else "−"}${FormatUtils.money(t.amount)}",
                        screen = AppScreen.TRANSACTIONS
                    )
                )
            }
            // 2. Accounts
            state.accounts.filter {
                "${it.name} ${it.institution ?: ""} ${it.type}".lowercase().contains(q)
            }.forEach { a ->
                add(
                    SearchHit(
                        moduleLabel = "Account",
                        title = a.name,
                        subtitle = "${a.type.uppercase()} ${a.institution?.let { "· $it" } ?: ""}",
                        rightValue = FormatUtils.money(a.balance),
                        screen = AppScreen.ACCOUNTS
                    )
                )
            }
            // 3. People / Contacts
            state.people.filter {
                "${it.name} ${it.company ?: ""} ${it.phone ?: ""} ${it.email ?: ""} ${it.notes ?: ""}".lowercase().contains(q)
            }.forEach { p ->
                add(
                    SearchHit(
                        moduleLabel = "Contact",
                        title = p.name,
                        subtitle = listOfNotNull(p.company, p.phone, p.email).joinToString(" · ").ifBlank { p.kind },
                        rightValue = FormatUtils.money(p.transactionVolume, compact = true),
                        screen = AppScreen.PEOPLE
                    )
                )
            }
            // 4. Debts & Dues
            state.debts.filter {
                "${it.partyName} ${it.phone ?: ""} ${it.reason ?: ""}".lowercase().contains(q)
            }.forEach { d ->
                add(
                    SearchHit(
                        moduleLabel = "Debt & Due",
                        title = "${d.partyName} (${if (d.kind == "receivable") "Receivable" else "Payable"})",
                        subtitle = "Due ${d.dueDate ?: "—"} ${d.reason?.let { "· $it" } ?: ""}",
                        rightValue = FormatUtils.money(d.remaining),
                        screen = AppScreen.DEBTS
                    )
                )
            }
            // 5. Split Groups
            state.groups.filter { g ->
                g.name.lowercase().contains(q) || g.participants.any { it.name.lowercase().contains(q) } ||
                    g.expenses.any { it.title.lowercase().contains(q) }
            }.forEach { g ->
                add(
                    SearchHit(
                        moduleLabel = "Split Group",
                        title = g.name,
                        subtitle = "${g.participants.size} members · ${g.expenses.size} bills",
                        rightValue = FormatUtils.money(g.totalExpense, compact = true),
                        screen = AppScreen.SPLIT
                    )
                )
            }
            // 6. Budgets
            state.budgets.filter { b ->
                b.name.lowercase().contains(q) || b.items.any { it.label.lowercase().contains(q) }
            }.forEach { b ->
                add(
                    SearchHit(
                        moduleLabel = "Budget",
                        title = b.name,
                        subtitle = "${FormatUtils.pct(b.progress)} used of ${FormatUtils.money(b.amount)}",
                        rightValue = FormatUtils.money(b.spent),
                        screen = AppScreen.BUDGETS
                    )
                )
            }
            // 7. Checklists
            state.checklists.filter { cl ->
                cl.title.lowercase().contains(q) || cl.category.lowercase().contains(q) ||
                    cl.items.any { it.title.lowercase().contains(q) }
            }.forEach { cl ->
                add(
                    SearchHit(
                        moduleLabel = "Checklist",
                        title = cl.title,
                        subtitle = "${cl.checkedCount}/${cl.totalCount} items checked",
                        rightValue = if (cl.trackCost) FormatUtils.money(cl.totalEstimatedCost) else null,
                        screen = AppScreen.CHECKLISTS
                    )
                )
            }
            // 8. Reminders
            state.reminders.filter {
                "${it.title} ${it.description ?: ""}".lowercase().contains(q)
            }.forEach { r ->
                add(
                    SearchHit(
                        moduleLabel = "Reminder",
                        title = r.title,
                        subtitle = "${r.remindAt.replace("T", " ")} · ${r.recurrence}",
                        screen = AppScreen.REMINDERS
                    )
                )
            }
            // 9. Recurring Payments
            state.recurringPayments.filter {
                "${it.name} ${it.kind} ${it.personName ?: ""} ${it.note ?: ""}".lowercase().contains(q)
            }.forEach { rp ->
                add(
                    SearchHit(
                        moduleLabel = "Recurring",
                        title = rp.name,
                        subtitle = "${rp.frequency} · Next: ${rp.nextDueDate}",
                        rightValue = FormatUtils.money(rp.amount),
                        screen = AppScreen.RECURRING
                    )
                )
            }
            // 10. Goals
            state.goals.filter {
                "${it.name} ${it.note ?: ""}".lowercase().contains(q)
            }.forEach { g ->
                add(
                    SearchHit(
                        moduleLabel = "Savings Goal",
                        title = g.name,
                        subtitle = "Target ${FormatUtils.money(g.targetAmount)}",
                        rightValue = FormatUtils.money(g.saved),
                        screen = AppScreen.GOALS
                    )
                )
            }
            // 11. Tasks
            state.todos.filter {
                "${it.title} ${it.description ?: ""}".lowercase().contains(q)
            }.forEach { td ->
                add(
                    SearchHit(
                        moduleLabel = "Task",
                        title = td.title,
                        subtitle = "${td.priority.uppercase()} ${td.dueAt?.let { "· Due ${it.take(10)}" } ?: ""}",
                        screen = AppScreen.TASKS
                    )
                )
            }
            // 12. Notes
            state.notes.filter {
                "${it.title} ${it.content} ${it.tagsCsv}".lowercase().contains(q)
            }.forEach { n ->
                add(
                    SearchHit(
                        moduleLabel = "Note",
                        title = n.title,
                        subtitle = n.content.take(70),
                        screen = AppScreen.NOTES
                    )
                )
            }
        }
    }

    PocketModal(
        open = open,
        onClose = onClose,
        title = "Global Search",
        sub = "Search across transactions, contacts, checklists, budgets, debts, groups, reminders & notes",
        footer = {
            PocketBtn(text = "Close", variant = BtnVariant.GHOST, onClick = onClose)
        }
    ) {
        PocketInput(
            value = query,
            onValueChange = { query = it },
            placeholder = "Type a name, merchant, item, tag, or amount..."
        )

        if (query.isBlank()) {
            WellBox(padding = 14.dp) {
                Text(
                    text = "Quick jump to module",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    color = c.ink900
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        AppScreen.REPORTS,
                        AppScreen.CHECKLISTS,
                        AppScreen.PEOPLE,
                        AppScreen.BUDGETS,
                        AppScreen.REMINDERS,
                        AppScreen.RECURRING,
                        AppScreen.DEBTS,
                        AppScreen.SPLIT
                    ).forEach { scr ->
                        PocketBtn(
                            text = scr.label,
                            size = BtnSize.SM,
                            variant = BtnVariant.OUTLINE,
                            onClick = {
                                onClose()
                                viewModel.navigateTo(scr)
                            }
                        )
                    }
                }
            }
        } else if (hits.isEmpty()) {
            EmptyStateBox(
                title = "No matches for \"$query\"",
                sub = "Try searching with a shorter keyword or number"
            )
        } else {
            Text(
                text = "${FormatUtils.bn(hits.size)} result(s) found",
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = c.ink600
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                hits.forEach { hit ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.paper50)
                            .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .clickable {
                                onClose()
                                viewModel.navigateTo(hit.screen)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PocketBadge(text = hit.moduleLabel, tone = BadgeTone.BRAND)
                                Text(
                                    text = hit.title,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hit.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = hit.subtitle,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = c.ink600,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!hit.rightValue.isNullOrBlank()) {
                            Text(
                                text = hit.rightValue,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.ink900
                            )
                        }
                    }
                }
            }
        }
    }
}
