package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CustomDropdownKeys
import com.example.domain.CustomReminderTemplate
import com.example.domain.DebtDetail
import com.example.domain.DebtPaymentDetail
import com.example.domain.ExpenseSplitEntry
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GroupDetail
import com.example.domain.GroupExpenseDetail
import com.example.domain.ParticipantDetail
import com.example.domain.ReminderDraftContext
import com.example.domain.ReminderLanguage
import com.example.domain.ReminderTemplatePrefs
import com.example.domain.ReminderTemplateStyle
import com.example.domain.ReminderTemplates
import com.example.domain.SettlementDetail
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun formatSplitPct(pct: Double): String {
    val r = FinanceEngine.round2(pct)
    return if (r == r.toLong().toDouble()) {
        r.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", r).trimEnd('0').trimEnd('.')
    }
}

private fun sanitizePercentInput(raw: String): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder()
    var hasDot = false
    var decimals = 0
    for (ch in raw) {
        if (ch in '0'..'9') {
            if (hasDot) {
                if (decimals < 2) {
                    sb.append(ch)
                    decimals++
                }
            } else {
                sb.append(ch)
            }
        } else if (ch == '.' && !hasDot) {
            if (sb.isEmpty()) sb.append('0')
            sb.append('.')
            hasDot = true
        }
    }
    var out = sb.toString()
    // Prevent unwanted leading zero like "05" -> "5" while allowing "0." or "0"
    while (out.length > 1 && out[0] == '0' && out[1] != '.') {
        out = out.substring(1)
    }
    return out
}

@Composable
fun DebtsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current

    var tab by remember { mutableStateOf("all") } // all, receivable, payable, overdue
    var createOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var selectedPersonId by remember { mutableStateOf<Int?>(null) }
    var partyName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("receivable") }
    var amount by remember { mutableStateOf("") }
    var debtAccountId by remember { mutableStateOf<Int?>(null) }
    var affectAccountBalance by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var alertEnabled by remember { mutableStateOf(true) }
    var alertDaysBefore by remember { mutableStateOf(3) }

    var payFor by remember { mutableStateOf<DebtDetail?>(null) }
    var payAmount by remember { mutableStateOf("") }
    var payMethod by remember { mutableStateOf("cash") }
    var payAccountId by remember { mutableStateOf<Int?>(null) }
    var payDate by remember { mutableStateOf(FormatUtils.todayStr()) }

    var smsFor by remember { mutableStateOf<DebtDetail?>(null) }
    var expandedId by remember { mutableStateOf<Int?>(null) }
    var confirmDeletePayment by remember { mutableStateOf<Pair<Int, DebtPaymentDetail>?>(null) }

    val shown = remember(state.debts, tab) {
        when (tab) {
            "receivable" -> state.debts.filter { it.kind == "receivable" }
            "payable" -> state.debts.filter { it.kind == "payable" }
            "overdue" -> state.debts.filter { it.isOverdue }
            else -> state.debts
        }
    }

    val receivable = state.debts.filter { it.kind == "receivable" }.sumOf { it.remaining }
    val payable = state.debts.filter { it.kind == "payable" }.sumOf { it.remaining }
    val overdue = state.debts.filter { it.isOverdue }
    val upcoming = state.debts.filter { !it.isOverdue && it.daysLeft != null && it.daysLeft <= 7 && it.remaining > 0 }

    fun openCreate(defaultKind: String = "receivable") {
        editId = null
        selectedPersonId = null
        partyName = ""; phone = ""; kind = defaultKind; amount = ""
        affectAccountBalance = true
        debtAccountId = state.accounts.firstOrNull()?.id
        reason = ""; dueDate = ""
        alertEnabled = true; alertDaysBefore = 3
        createOpen = true
    }

    fun openEdit(d: DebtDetail) {
        editId = d.id
        selectedPersonId = d.personId
        partyName = d.partyName; phone = d.phone ?: ""; kind = d.kind; amount = d.amount.toString()
        affectAccountBalance = d.affectAccountBalance
        debtAccountId = d.accountId
        reason = d.reason ?: ""; dueDate = d.dueDate ?: ""
        alertEnabled = d.alertEnabled; alertDaysBefore = d.alertDaysBefore
        createOpen = true
    }

    PocketSpeedDialFab(
        fabTestTag = "debts_speed_dial_fab",
        contentDescription = "New debt or receivable",
        actions = listOf(
            SpeedDialAction(
                label = "Money Lent (Receivable)",
                subLabel = "Someone owes you money",
                icon = Icons.Default.CallReceived,
                accentColor = Color(0xFF12866A),
                testTag = "new_debt_button",
                onClick = { openCreate("receivable") }
            ),
            SpeedDialAction(
                label = "Money Borrowed (Debt)",
                subLabel = "You owe someone money",
                icon = Icons.Default.CallMade,
                accentColor = Color(0xFFDC4C3F),
                testTag = "new_payable_debt_button",
                onClick = { openCreate("payable") }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total receivable",
                value = FormatUtils.money(receivable, compact = true),
                sub = "${FormatUtils.bn(state.debts.count { it.kind == "receivable" })} people",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Total debt",
                value = FormatUtils.money(payable, compact = true),
                sub = "${FormatUtils.bn(state.debts.count { it.kind == "payable" })} payable",
                tone = BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Net position",
                value = FormatUtils.money(receivable - payable, compact = true),
                sub = if (receivable - payable >= 0) "Receivables higher" else "Debts higher",
                tone = if (receivable - payable >= 0) BadgeTone.GOOD else BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Overdue / Upcoming",
                value = "${FormatUtils.bn(overdue.size)} / ${FormatUtils.bn(upcoming.size)}",
                sub = "Dues ${FormatUtils.money(overdue.sumOf { it.remaining }, compact = true)}",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }

        if (overdue.isNotEmpty() || upcoming.isNotEmpty()) {
            Panel(padded = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.amberGlow.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color(0xFFB4791B), modifier = Modifier.size(18.dp))
                    Text(
                        text = buildString {
                            append("SMS / WhatsApp Alert: ")
                            if (overdue.isNotEmpty()) append("${FormatUtils.bn(overdue.size)} overdue. ")
                            if (upcoming.isNotEmpty()) append("${FormatUtils.bn(upcoming.size)} due within 7 days.")
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.ink900,
                        modifier = Modifier.weight(1f)
                    )
                    PocketBtn(
                        text = "Send Reminder",
                        size = BtnSize.SM,
                        variant = BtnVariant.AMBER,
                        testTag = "debts_banner_send_reminder_button",
                        onClick = {
                            val target = overdue.firstOrNull() ?: upcoming.firstOrNull()
                            if (target != null) {
                                smsFor = target
                            }
                        }
                    )
                }
            }
        }

        SegmentedControl(
            value = tab,
            onChange = { tab = it },
            options = listOf(
                SegmentOption("all", "All"),
                SegmentOption("receivable", "Receivable"),
                SegmentOption("payable", "Debt"),
                SegmentOption("overdue", "Overdue")
            )
        )

        if (shown.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = "No debts or dues yet",
                    sub = "Record money you lent or borrowed here — partial payments, deadlines and SMS/WhatsApp reminders are tracked automatically.",
                    iconName = "banknote"
                )
            }
        } else {
            shown.forEach { d ->
                val isOpen = expandedId == d.id
                val clear = d.remaining < 0.5
                val tintColor = if (d.kind == "receivable") c.brand600 else c.coral

                Panel(padded = false) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(tintColor.copy(alpha = 0.1f), Color.Transparent)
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(d.partyName, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = c.ink900)
                                    PocketBadge(
                                        text = FormatUtils.DEBT_KIND_LABEL[d.kind] ?: d.kind,
                                        tone = if (d.kind == "receivable") BadgeTone.GOOD else BadgeTone.BAD
                                    )
                                    if (!d.affectAccountBalance) {
                                        PocketBadge(text = "Ledger Only", tone = BadgeTone.NEUTRAL)
                                    }
                                    if (clear) {
                                        PocketBadge(text = "Settled", tone = BadgeTone.GOOD)
                                    } else if (d.isOverdue) {
                                        PocketBadge(text = "Delayed", tone = BadgeTone.BAD)
                                    } else if (d.daysLeft != null && d.daysLeft <= 7) {
                                        PocketBadge(text = FormatUtils.relativeDay(d.dueDate), tone = BadgeTone.WARN)
                                    }
                                }
                                val sub = buildString {
                                    if (!d.phone.isNullOrBlank()) append("📞 ${FormatUtils.bn(d.phone)}  ")
                                    if (!d.dueDate.isNullOrBlank()) append("Due: ${FormatUtils.formatDate(d.dueDate)}  ")
                                    if (d.affectAccountBalance && !d.accountName.isNullOrBlank()) append("· ${d.accountName}  ")
                                    if (!d.reason.isNullOrBlank()) append("· ${d.reason}")
                                }
                                if (sub.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(sub, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                                }
                            }
                            Row {
                                IconButton(onClick = { viewModel.toggleDebtAlert(d) }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Toggle alert",
                                        tint = if (d.alertEnabled) c.amberGlow else c.ink600.copy(alpha = 0.4f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { openEdit(d) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = c.ink600, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { viewModel.deleteDebt(d.id) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("TOTAL", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text(FormatUtils.money(d.amount), fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.ink900, fontFamily = SpaceGroteskFontFamily)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (d.kind == "receivable") "COLLECTED" else "REPAID", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text(FormatUtils.money(d.paid), fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = c.brand600, fontFamily = SpaceGroteskFontFamily)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("LEFT", fontSize = 9.5.sp, color = c.ink600, fontFamily = PlusJakartaFontFamily)
                                Text(
                                    text = FormatUtils.money(d.remaining),
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (clear) c.brand600 else if (d.kind == "receivable") Color(0xFFB4791B) else c.coral,
                                    fontFamily = SpaceGroteskFontFamily
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        PocketBar(value = d.progress, color = tintColor, height = 7.dp)
                    }

                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!clear) {
                            PocketBtn(
                                text = if (d.kind == "receivable") "Record collection" else "Record payment",
                                size = BtnSize.SM,
                                onClick = {
                                    payFor = d
                                    payAmount = d.remaining.roundToInt().toString()
                                    payMethod = "cash"
                                    payAccountId = null
                                    payDate = FormatUtils.todayStr()
                                }
                            )
                        }
                        PocketBtn(
                            text = "SMS / WhatsApp",
                            size = BtnSize.SM,
                            variant = BtnVariant.OUTLINE,
                            testTag = "debt_remind_button_${d.id}",
                            onClick = {
                                smsFor = d
                            }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        PocketBtn(
                            text = if (isOpen) "Hide" else "History (${FormatUtils.bn(d.payments.size)})",
                            size = BtnSize.XS,
                            variant = BtnVariant.GHOST,
                            onClick = { expandedId = if (isOpen) null else d.id }
                        )
                    }

                    AnimatedVisibility(visible = isOpen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.paper100.copy(alpha = 0.55f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Payment history (${FormatUtils.bn(d.payments.size)})", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink900)
                            if (d.payments.isEmpty()) {
                                Text("No payments recorded yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                d.payments.forEach { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.paper50)
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${FormatUtils.formatDate(p.date)} · ${FormatUtils.METHOD_LABEL[p.method] ?: p.method}${p.account?.let { " · $it" } ?: ""}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.5.sp,
                                            color = c.ink700,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = FormatUtils.money(p.amount),
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = c.ink900
                                            )
                                            IconButton(
                                                onClick = { confirmDeletePayment = d.id to p },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete payment",
                                                    tint = c.coral,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Text("Reminder log (${FormatUtils.bn(d.messages.size)})", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = c.ink900)
                            if (d.messages.isEmpty()) {
                                Text("No reminders sent yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                d.messages.forEach { m ->
                                    WellBox(padding = 10.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(m.phone, fontFamily = SpaceGroteskFontFamily, fontSize = 11.sp, color = c.ink600)
                                            PocketBadge(text = m.provider ?: "SMS", tone = BadgeTone.GOOD)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(m.message, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink800)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Debt Modal
    PocketModal(
        open = createOpen,
        onClose = { createOpen = false },
        title = if (editId != null) "Edit record" else "New debt / Receivable",
        sub = "Set name, amount, deadline and reminder alerts",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { createOpen = false })
            PocketBtn(
                text = "Save",
                onClick = {
                    if (dueDate.isNotBlank() && !isValidYmdDate(dueDate)) {
                        viewModel.showToast("Please enter a valid deadline date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveDebt(
                        editId = editId,
                        partyName = partyName,
                        personId = selectedPersonId,
                        phone = phone,
                        kind = kind,
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        reason = reason,
                        dueDate = dueDate,
                        alertEnabled = alertEnabled,
                        alertDaysBefore = alertDaysBefore,
                        accountId = if (affectAccountBalance) debtAccountId else null,
                        affectAccountBalance = affectAccountBalance
                    )
                    createOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Select person", hint = "Choose from saved contacts or add a new person") {
            CustomizableDropdownField(
                value = selectedPersonId,
                onValueChange = { newId ->
                    selectedPersonId = newId
                    val person = state.people.find { it.id == newId }
                    if (person != null) {
                        partyName = person.name
                        person.phone?.takeIf { it.isNotBlank() }?.let { pPhone ->
                            phone = pPhone
                        }
                    }
                },
                options = listOf(SelectOption<Int?>(null, "Manual entry")) +
                    state.people.map { p ->
                        SelectOption<Int?>(
                            p.id,
                            if (!p.phone.isNullOrBlank()) "${p.name} · ${p.phone}" else p.name
                        )
                    },
                addActionLabel = "+ Add New Person",
                addDialogTitle = "Add New Person",
                addDialogSubtitle = "Saves to People and fills in Name & Phone automatically",
                addInputLabel = "Full Name",
                addInputPlaceholder = "e.g. Rahul Das",
                secondaryInputLabel = "Mobile Number (optional)",
                onAddCustom = { personName, personPhone ->
                    viewModel.addQuickPerson(
                        name = personName,
                        phone = personPhone
                    ) { newId, cleanName, cleanPhone ->
                        selectedPersonId = newId
                        partyName = cleanName
                        if (cleanPhone.isNotBlank()) {
                            phone = cleanPhone
                        }
                    }
                },
                testTag = "debt_person_dropdown"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Name / Institution", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = partyName,
                    onValueChange = { partyName = it },
                    placeholder = "e.g. Rahul Das",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
            PocketField(label = "Mobile number", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = "+91...",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    autoCapitalize = false
                )
            }
        }
        PocketField(label = "Type") {
            SegmentedControl(
                value = kind,
                onChange = { kind = it },
                options = listOf(
                    SegmentOption("receivable", "I receive (Receivable)"),
                    SegmentOption("payable", "I owe (Debt)")
                )
            )
        }
        PocketField(label = "Amount") {
            PocketMoneyInput(value = amount, onValueChange = { amount = it })
        }
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Affect Account Balance",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "Turn OFF for old/pre-existing debts recorded before using this app so your current account balance isn't deducted",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.5.sp,
                        color = c.ink600
                    )
                }
                Switch(
                    checked = affectAccountBalance,
                    onCheckedChange = { enabled ->
                        affectAccountBalance = enabled
                        if (enabled && debtAccountId == null) {
                            debtAccountId = state.accounts.firstOrNull()?.id
                        }
                    },
                    modifier = Modifier.testTag("debt_affect_account_balance_switch")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (affectAccountBalance) {
                PocketField(
                    label = "Linked Account",
                    hint = if (kind == "receivable") "Lent from this account (deducts principal)" else "Borrowed into this account (credits principal)"
                ) {
                    PocketSelect(
                        value = debtAccountId,
                        onValueChange = { debtAccountId = it },
                        options = listOf(SelectOption<Int?>(null, "Select account (optional)")) +
                            state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.brand50.copy(alpha = 0.65f))
                        .border(1.dp, c.brand600.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Recorded in ledger only — your current account balance won't change. You can still pick an account when settling later.",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = c.ink800
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Reason", modifier = Modifier.weight(1f)) {
                PocketInput(value = reason, onValueChange = { reason = it }, placeholder = "e.g. Bike purchase")
            }
            PocketField(label = "Deadline (YYYY-MM-DD)", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    placeholder = FormatUtils.addDays(FormatUtils.todayStr(), 14)
                )
            }
        }
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enable deadline alert", fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = c.ink900)
                Checkbox(checked = alertEnabled, onCheckedChange = { alertEnabled = it })
            }
            PocketField(label = "Remind how many days early") {
                PocketSelect(
                    value = alertDaysBefore,
                    onValueChange = { alertDaysBefore = it },
                    options = listOf(1, 2, 3, 5, 7, 10, 15).map { SelectOption(it, "${FormatUtils.bn(it)} days before") }
                )
            }
        }
    }

    // Record Payment Modal
    PocketModal(
        open = payFor != null,
        onClose = { payFor = null },
        title = if (payFor?.kind == "receivable") "Record collection" else "Record repayment",
        sub = payFor?.let { "${it.partyName} · Left ${FormatUtils.money(it.remaining)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { payFor = null })
            PocketBtn(
                text = "Record",
                onClick = {
                    val target = payFor ?: return@PocketBtn
                    if (!isValidYmdDate(payDate)) {
                        viewModel.showToast("Please enter a valid payment date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.recordDebtPayment(
                        debtId = target.id,
                        amount = payAmount.toDoubleOrNull() ?: 0.0,
                        method = payMethod,
                        accountId = payAccountId,
                        date = payDate
                    )
                    payFor = null
                }
            )
        }
    ) {
        PocketField(label = "Amount") {
            PocketMoneyInput(value = payAmount, onValueChange = { payAmount = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Method", modifier = Modifier.weight(1f)) {
                val (methodOptions, customMethods) = buildStringDropdownOptions(
                    standard = FormatUtils.STANDARD_PAYMENT_METHODS,
                    customValues = state.settings.customDropdownOptions[CustomDropdownKeys.PAYMENT_METHOD].orEmpty(),
                    currentValue = payMethod,
                    labelResolver = FormatUtils::methodLabel
                )
                CustomizableDropdownField(
                    value = payMethod,
                    onValueChange = { payMethod = it },
                    options = methodOptions,
                    customValues = customMethods,
                    onDeleteCustomOption = { removed ->
                        viewModel.removeCustomDropdownOption(CustomDropdownKeys.PAYMENT_METHOD, removed)
                        if (payMethod.equals(removed, ignoreCase = true)) {
                            payMethod = "upi"
                        }
                    },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Payment Method",
                    addDialogSubtitle = "Saved for future payments & settlements",
                    addInputLabel = "Payment Mode Name",
                    addInputPlaceholder = "e.g. Amazon Pay, NEFT, Voucher",
                    onAddCustom = { label, _ ->
                        viewModel.addCustomDropdownOption(CustomDropdownKeys.PAYMENT_METHOD, label)?.let { created ->
                            payMethod = created
                        }
                    },
                    testTag = "debt_payment_method_dropdown"
                )
            }
            PocketField(label = "Date", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = payDate,
                    onValueChange = { payDate = it }
                )
            }
        }
        PocketField(
            label = "Account",
            hint = if (payFor?.kind == "receivable") "Credited to this account" else "Deducted from this account"
        ) {
            PocketSelect(
                value = payAccountId,
                onValueChange = { payAccountId = it },
                options = listOf(SelectOption<Int?>(null, "Without an account")) +
                    state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
    }

    // Multi-Language Payment Reminder Preview Modal (Receivables & Debts)
    val debtReminderDraft = smsFor?.let { d ->
        ReminderDraftContext(
            recipientName = d.partyName,
            phone = d.phone.orEmpty(),
            amount = d.remaining,
            dueDate = d.dueDate,
            purpose = d.reason,
            isOverdue = d.isOverdue,
            isDueToday = d.daysLeft == 0,
            isPayable = d.kind != "receivable",
            debtId = d.id
        )
    }
    PaymentReminderPreviewModal(
        draft = debtReminderDraft,
        state = state,
        viewModel = viewModel,
        onClose = { smsFor = null },
        onSend = { finalPhone, finalMessage, viaWhatsApp ->
            val targetDebt = smsFor ?: return@PaymentReminderPreviewModal
            viewModel.sendNativeReminder(
                context = context,
                debt = targetDebt,
                message = finalMessage,
                viaWhatsApp = viaWhatsApp,
                overridePhone = finalPhone
            )
            smsFor = null
        }
    )

    // Confirm Delete Debt Payment Modal
    PocketModal(
        open = confirmDeletePayment != null,
        onClose = { confirmDeletePayment = null },
        title = "Delete payment?",
        sub = confirmDeletePayment?.second?.let { "${FormatUtils.money(it.amount)} on ${FormatUtils.formatDate(it.date)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { confirmDeletePayment = null })
            PocketBtn(
                text = "Delete",
                variant = BtnVariant.DANGER,
                onClick = {
                    val target = confirmDeletePayment ?: return@PocketBtn
                    viewModel.deleteDebtPayment(paymentId = target.second.id, debtId = target.first)
                    confirmDeletePayment = null
                }
            )
        }
    ) {
        Text(
            text = "Deleting this payment will restore the remaining debt balance and update the linked account balance.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = c.ink700
        )
    }
}

// ============================================================================
// SPLIT & SHARES SCREEN
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    var tab by remember { mutableStateOf("all") } // all, unsettled
    var expandedId by remember(state.groups) { mutableStateOf(state.groups.firstOrNull()?.id) }
    var remindSplitTarget by remember { mutableStateOf<Pair<GroupDetail, ParticipantDetail>?>(null) }

    // Create / Edit group modal state
    var groupOpen by remember { mutableStateOf(false) }
    var editGroupId by remember { mutableStateOf<Int?>(null) }
    var gName by remember { mutableStateOf("") }
    var gType by remember { mutableStateOf("family") }
    var gDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var gDesc by remember { mutableStateOf("") }
    var gPeople by remember {
        mutableStateOf(
            listOf(
                PocketManagerViewModel.ParticipantInput("Me", "", 50.0, true, 0),
                PocketManagerViewModel.ParticipantInput("", "", 50.0, false, 0)
            )
        )
    }

    // Add / Edit Expense modal state
    var expenseFor by remember { mutableStateOf<GroupDetail?>(null) }
    var editExpenseId by remember { mutableStateOf<Int?>(null) }
    var exTitle by remember { mutableStateOf("") }
    var exAmount by remember { mutableStateOf("") }
    var exPaidBy by remember { mutableStateOf<Int?>(null) }
    var exAccount by remember { mutableStateOf<Int?>(null) }
    var exCategory by remember { mutableStateOf<Int?>(null) }
    var exNote by remember { mutableStateOf("") }
    var exSplitMode by remember { mutableStateOf("equal") } // equal, percentage, exclude
    var exIncludedMap by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    var exPercentInputMap by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }

    fun openCreateExpense(g: GroupDetail) {
        expenseFor = g
        editExpenseId = null
        exTitle = ""
        exAmount = ""
        exNote = ""
        exPaidBy = g.participants.find { it.isSelf }?.id ?: g.participants.firstOrNull()?.id
        exAccount = null
        exCategory = null
        exSplitMode = "equal"
        exIncludedMap = g.participants.associate { it.id to true }
        exPercentInputMap = g.participants.associate { it.id to "" }
    }

    fun openEditExpense(g: GroupDetail, e: GroupExpenseDetail) {
        expenseFor = g
        editExpenseId = e.id
        exTitle = e.title
        exAmount = if (e.amount == e.amount.toLong().toDouble()) e.amount.toLong().toString() else e.amount.toString()
        exNote = e.note.orEmpty()
        exPaidBy = e.entity.paidByParticipantId ?: g.participants.firstOrNull()?.id
        exAccount = e.entity.accountId
        exCategory = e.entity.categoryId
        val hasExcluded = e.memberShares.any { !it.included }
        exSplitMode = when (e.splitMode) {
            "percentage" -> "percentage"
            "exclude" -> "exclude"
            else -> if (hasExcluded) "exclude" else "equal"
        }
        val shareById = e.memberShares.associateBy { it.participantId }
        exIncludedMap = g.participants.associate { p ->
            p.id to (shareById[p.id]?.included ?: true)
        }
        exPercentInputMap = g.participants.associate { p ->
            val ms = shareById[p.id]
            val text = if (e.splitMode == "percentage" && ms != null && ms.included && ms.percent > 0.0) {
                formatSplitPct(ms.percent)
            } else {
                ""
            }
            p.id to text
        }
    }

    // Settle modal state
    var settleFor by remember { mutableStateOf<GroupDetail?>(null) }
    var stParticipantId by remember { mutableStateOf<Int?>(null) }
    var stAmount by remember { mutableStateOf("") }
    var stDirection by remember { mutableStateOf("received") }
    var stMethod by remember { mutableStateOf("mobile") }
    var stAccountId by remember { mutableStateOf<Int?>(null) }

    // Add Member modal state
    var addMemberFor by remember { mutableStateOf<GroupDetail?>(null) }
    var newMemName by remember { mutableStateOf("") }
    var newMemPhone by remember { mutableStateOf("") }
    var newMemShare by remember { mutableStateOf("25") }
    var confirmDeleteExpense by remember { mutableStateOf<GroupExpenseDetail?>(null) }
    var confirmDeleteSettlement by remember { mutableStateOf<SettlementDetail?>(null) }

    val totalExpense = state.groups.sumOf { it.totalExpense }
    val myNet = state.groups.sumOf { it.myNet }
    val unsettled = state.groups.sumOf { it.unsettled }
    val shown = if (tab == "unsettled") state.groups.filter { it.unsettled > 0.5 } else state.groups

    PocketSpeedDialFab(
        fabTestTag = "split_speed_dial_fab",
        contentDescription = "Split & shares actions",
        actions = listOf(
            SpeedDialAction(
                label = "New Group Expense",
                subLabel = "Create a split group or trip",
                icon = Icons.Default.Groups,
                accentColor = Color(0xFF0B6B54),
                testTag = "new_group_button",
                onClick = {
                    editGroupId = null
                    gName = ""; gType = "family"; gDate = FormatUtils.todayStr(); gDesc = ""
                    gPeople = listOf(
                        PocketManagerViewModel.ParticipantInput("Me", "", 50.0, true, 0),
                        PocketManagerViewModel.ParticipantInput("", "", 50.0, false, 0)
                    )
                    groupOpen = true
                }
            ),
            SpeedDialAction(
                label = "Settle Up",
                subLabel = "Record payment between members",
                icon = Icons.Default.DoneAll,
                accentColor = Color(0xFFD97706),
                testTag = "settle_up_button",
                onClick = {
                    val targetGroup = state.groups.find { it.id == expandedId }
                        ?: state.groups.firstOrNull { it.unsettled > 0.5 }
                        ?: state.groups.firstOrNull()
                    if (targetGroup == null) {
                        viewModel.showToast("Create a group expense first to settle up", com.example.viewmodel.ToastKind.INFO)
                    } else {
                        settleFor = targetGroup
                        val owingMember = targetGroup.participants.find { it.net < -0.5 }
                            ?: targetGroup.participants.firstOrNull()
                        stParticipantId = owingMember?.id
                        stAmount = if (owingMember != null && owingMember.net < -0.5) {
                            (-owingMember.net).roundToInt().toString()
                        } else ""
                        stDirection = "received"
                        stMethod = "mobile"
                        stAccountId = null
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
                label = "Total group spend",
                value = FormatUtils.money(totalExpense, compact = true),
                sub = "${FormatUtils.bn(state.groups.size)} Groups",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "My net position",
                value = FormatUtils.money(myNet, compact = true),
                sub = if (myNet >= 0) "I am owed" else "I owe",
                tone = if (myNet >= 0) BadgeTone.GOOD else BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Unsettled",
            value = FormatUtils.money(unsettled, compact = true),
            sub = "Still to settle",
            tone = BadgeTone.WARN,
            modifier = Modifier.fillMaxWidth()
        )

        SegmentedControl(
            value = tab,
            onChange = { tab = it },
            options = listOf(
                SegmentOption("all", "All groups"),
                SegmentOption("unsettled", "Has dues")
            )
        )

        if (shown.isEmpty()) {
            Panel {
                EmptyStateBox(
                    title = "No group expenses yet",
                    sub = "When one person pays for a family trip or a friends' outing, this group tracks who owes which share.",
                    iconName = "users"
                )
            }
        } else {
            shown.forEach { g ->
                val isOpen = expandedId == g.id
                val settled = g.unsettled < 0.5
                Panel(padded = false) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedId = if (isOpen) null else g.id }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.ink900),
                            contentAlignment = Alignment.Center
                        ) {
                            PocketIco(
                                name = if (g.type == "family") "home" else if (g.type == "trip") "car" else "users",
                                tint = c.mint
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(g.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = c.ink900)
                                PocketBadge(
                                    text = FormatUtils.GROUP_TYPE_LABEL[g.type] ?: g.type,
                                    tone = if (g.type == "family") BadgeTone.GOOD else BadgeTone.WARN
                                )
                                PocketBadge(
                                    text = if (settled) "All settled" else "${FormatUtils.money(g.unsettled, compact = true)} Dues",
                                    tone = if (settled) BadgeTone.GOOD else BadgeTone.BAD
                                )
                            }
                            Text(
                                text = "${FormatUtils.formatDate(g.eventDate)} · ${FormatUtils.bn(g.participants.size)} members · ${FormatUtils.bn(g.expenses.size)} expenses",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(FormatUtils.money(g.totalExpense, compact = true), fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = c.ink900)
                            Text(
                                text = "Me ${if (g.myNet >= 0) "get" else "pay"} ${FormatUtils.money(abs(g.myNet), compact = true)}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 11.sp,
                                color = if (g.myNet >= 0) c.brand600 else c.coral
                            )
                        }
                    }

                    AnimatedVisibility(visible = isOpen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                            // Members and Shares
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Member shares", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PocketBtn(
                                        text = "Edit group",
                                        size = BtnSize.XS,
                                        variant = BtnVariant.GHOST,
                                        onClick = {
                                            editGroupId = g.id
                                            gName = g.name
                                            gType = g.type
                                            gDate = g.eventDate
                                            gDesc = g.description.orEmpty()
                                            gPeople = g.participants.map { p ->
                                                PocketManagerViewModel.ParticipantInput(
                                                    name = p.name,
                                                    phone = p.phone.orEmpty(),
                                                    sharePercent = p.sharePercent,
                                                    isSelf = p.isSelf,
                                                    id = p.id,
                                                    initialPaid = p.initialPaid
                                                )
                                            }
                                            groupOpen = true
                                        }
                                    )
                                    PocketBtn(
                                        text = "+ Member",
                                        size = BtnSize.XS,
                                        variant = BtnVariant.OUTLINE,
                                        onClick = {
                                            addMemberFor = g
                                            newMemName = ""; newMemPhone = ""; newMemShare = "25"
                                        }
                                    )
                                    PocketBtn(
                                        text = "+ Expense",
                                        size = BtnSize.XS,
                                        testTag = "add_group_expense_${g.id}",
                                        onClick = { openCreateExpense(g) }
                                    )
                                }
                            }

                            g.participants.forEach { p ->
                                val owes = p.net < -0.5
                                WellBox(padding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(p.name, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                                                if (p.isSelf) PocketBadge(text = "Me", tone = BadgeTone.BRAND)
                                                if (g.expenses.isNotEmpty() && p.excludedExpenseCount > 0) {
                                                    PocketBadge(
                                                        text = if (p.includedExpenseCount == 0) "Excluded" else "${FormatUtils.bn(p.excludedExpenseCount)} Excl.",
                                                        tone = BadgeTone.NEUTRAL
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Paid ${FormatUtils.money(p.paid)} / Share ${FormatUtils.money(p.owed)} (${FormatUtils.pct(p.sharePercent, 1)})",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                            if (g.expenses.isNotEmpty() && p.excludedExpenseCount > 0) {
                                                Text(
                                                    text = "Included in ${FormatUtils.bn(p.includedExpenseCount)} · Excluded from ${FormatUtils.bn(p.excludedExpenseCount)} expense${if (p.excludedExpenseCount == 1) "" else "s"}",
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 10.5.sp,
                                                    color = c.ink600
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            PocketBadge(
                                                text = if (owes) "Pays ${FormatUtils.money(-p.net)}"
                                                else if (p.net > 0.5) "Gets ${FormatUtils.money(p.net)}"
                                                else "Clear",
                                                tone = if (owes) BadgeTone.BAD else BadgeTone.GOOD
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    PocketBar(
                                        value = if (p.owed > 0) min(100.0, (p.paid / p.owed) * 100.0) else 100.0,
                                        color = if (owes) c.coral else c.brand600,
                                        height = 5.dp
                                    )
                                    if (owes) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!p.isSelf) {
                                                PocketBtn(
                                                    text = "Remind (WA / SMS)",
                                                    size = BtnSize.XS,
                                                    variant = BtnVariant.OUTLINE,
                                                    testTag = "split_remind_member_${p.id}",
                                                    onClick = { remindSplitTarget = g to p }
                                                )
                                            }
                                            PocketBtn(
                                                text = "Settle",
                                                size = BtnSize.XS,
                                                variant = BtnVariant.INK,
                                                onClick = {
                                                    settleFor = g
                                                    stParticipantId = p.id
                                                    stAmount = (-p.net).roundToInt().toString()
                                                    stDirection = "received"
                                                    stMethod = "upi"
                                                    stAccountId = null
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Expenses list
                            Text("Spending list (${FormatUtils.bn(g.expenses.size)})", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                            if (g.expenses.isEmpty()) {
                                Text("No expenses added yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                g.expenses.forEach { e ->
                                    val excludedCount = e.memberShares.count { !it.included }
                                    val splitModeBadge = when {
                                        e.splitMode == "percentage" -> "Percentage %"
                                        excludedCount > 0 -> "Equal · $excludedCount Excluded"
                                        else -> "Equal Split"
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(c.paper100.copy(alpha = 0.7f))
                                            .border(1.dp, c.ink900.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = e.title,
                                                        fontFamily = PlusJakartaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = c.ink900
                                                    )
                                                    PocketBadge(
                                                        text = splitModeBadge,
                                                        tone = if (e.splitMode == "percentage") BadgeTone.BRAND else if (excludedCount > 0) BadgeTone.WARN else BadgeTone.NEUTRAL
                                                    )
                                                }
                                                Text(
                                                    text = "Paid by: ${e.paidByName ?: "—"}${e.accountName?.let { " · $it" } ?: ""} · ${FormatUtils.shortDate(e.date)}",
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
                                                    text = FormatUtils.money(e.amount),
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    color = c.ink900
                                                )
                                                IconButton(
                                                    onClick = { openEditExpense(g, e) },
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .testTag("edit_group_expense_${e.id}")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit expense", tint = c.ink600, modifier = Modifier.size(15.dp))
                                                }
                                                IconButton(
                                                    onClick = { confirmDeleteExpense = e },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = c.coral, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        }

                                        if (e.memberShares.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                e.memberShares.forEach { ms ->
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(
                                                                if (ms.included) c.brand50.copy(alpha = 0.7f)
                                                                else c.paper200.copy(alpha = 0.8f)
                                                            )
                                                            .border(
                                                                1.dp,
                                                                if (ms.included) c.brand600.copy(alpha = 0.2f)
                                                                else c.ink900.copy(alpha = 0.08f),
                                                                RoundedCornerShape(8.dp)
                                                            )
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = if (ms.included) {
                                                                "${ms.participantName}: ${FormatUtils.money(ms.amount)} (${formatSplitPct(ms.percent)}%)"
                                                            } else {
                                                                "${ms.participantName}: Excluded"
                                                            },
                                                            fontFamily = if (ms.included) SpaceGroteskFontFamily else PlusJakartaFontFamily,
                                                            fontWeight = if (ms.included) FontWeight.SemiBold else FontWeight.Medium,
                                                            fontSize = 10.5.sp,
                                                            textDecoration = if (ms.included) TextDecoration.None else TextDecoration.LineThrough,
                                                            color = if (ms.included) c.brand700 else c.ink600
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Settlements list
                            Text("Settlement history (${FormatUtils.bn(g.settlements.size)})", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                            if (g.settlements.isEmpty()) {
                                Text("No settlements recorded yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                g.settlements.forEach { st ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.paper100.copy(alpha = 0.6f))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (st.direction == "received") "Received from ${st.participantName}" else "Paid to ${st.participantName}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.5.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${FormatUtils.formatDate(st.date)} · ${FormatUtils.methodLabel(st.method)}${st.accountName?.let { " · $it" } ?: ""}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 10.5.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Text(
                                            text = FormatUtils.money(st.amount),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (st.direction == "received") c.brand600 else c.coral
                                        )
                                        IconButton(onClick = { confirmDeleteSettlement = st }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete settlement", tint = c.coral, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                PocketBtn(
                                    text = "Record settlement",
                                    size = BtnSize.SM,
                                    variant = BtnVariant.OUTLINE,
                                    onClick = {
                                        settleFor = g
                                        stParticipantId = g.participants.find { it.net < 0 }?.id ?: g.participants.firstOrNull()?.id
                                        stAmount = ""
                                    }
                                )
                                PocketBtn(
                                    text = "Delete group",
                                    size = BtnSize.SM,
                                    variant = BtnVariant.GHOST,
                                    onClick = { viewModel.deleteSplitGroup(g.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Split Group Modal
    PocketModal(
        open = groupOpen,
        onClose = { groupOpen = false },
        title = if (editGroupId != null) "Edit group" else "New group expense",
        sub = "Decide up front who is in the group and what share everyone owes",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { groupOpen = false })
            PocketBtn(
                text = if (editGroupId != null) "Save changes" else "Create group",
                onClick = {
                    if (gDate.isNotBlank() && !isValidYmdDate(gDate)) {
                        viewModel.showToast("Please enter a valid event date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    viewModel.saveGroup(editGroupId, gName, gType, gDate, gDesc, gPeople)
                    groupOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Group name") {
            PocketInput(
                value = gName,
                onValueChange = { gName = it },
                placeholder = "e.g. Goa trip — friends",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Type", modifier = Modifier.weight(1f)) {
                val (groupTypeOptions, customGroupTypes) = buildStringDropdownOptions(
                    standard = FormatUtils.GROUP_TYPE_LABEL.toList(),
                    customValues = state.settings.customDropdownOptions[CustomDropdownKeys.GROUP_TYPE].orEmpty(),
                    currentValue = gType,
                    labelResolver = FormatUtils::groupTypeLabel
                )
                CustomizableDropdownField(
                    value = gType,
                    onValueChange = { gType = it },
                    options = groupTypeOptions,
                    customValues = customGroupTypes,
                    onDeleteCustomOption = { removed ->
                        viewModel.removeCustomDropdownOption(CustomDropdownKeys.GROUP_TYPE, removed)
                        if (gType.equals(removed, ignoreCase = true)) {
                            gType = "friends"
                        }
                    },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Group Type",
                    addDialogSubtitle = "Save a custom group category for Split & Shares",
                    addInputLabel = "Group Type Name",
                    addInputPlaceholder = "e.g. Flatmates, Event, Road Trip",
                    onAddCustom = { label, _ ->
                        viewModel.addCustomDropdownOption(CustomDropdownKeys.GROUP_TYPE, label)?.let { created ->
                            gType = created
                        }
                    },
                    testTag = "split_group_type_dropdown"
                )
            }
            PocketField(label = "Date", modifier = Modifier.weight(1f)) {
                PocketDateInput(
                    value = gDate,
                    onValueChange = { gDate = it }
                )
            }
        }
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Members & share %", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = c.ink900)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketBtn(
                        text = "Equal split",
                        size = BtnSize.XS,
                        variant = BtnVariant.GHOST,
                        onClick = {
                            val eq = 100.0 / max(1, gPeople.size)
                            gPeople = gPeople.map { it.copy(sharePercent = FinanceEngine.round2(eq)) }
                        }
                    )
                    PocketBtn(
                        text = "+ Add",
                        size = BtnSize.XS,
                        variant = BtnVariant.OUTLINE,
                        onClick = {
                            gPeople = gPeople + PocketManagerViewModel.ParticipantInput("", "", 0.0, false)
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            gPeople.forEachIndexed { idx, p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PocketInput(
                        value = p.name,
                        onValueChange = { v -> gPeople = gPeople.mapIndexed { i, item -> if (i == idx) item.copy(name = v) else item } },
                        placeholder = "Member ${idx + 1}",
                        modifier = Modifier.weight(1.4f),
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                    )
                    PocketInput(
                        value = p.sharePercent.toString(),
                        onValueChange = { v -> gPeople = gPeople.mapIndexed { i, item -> if (i == idx) item.copy(sharePercent = v.toDoubleOrNull() ?: 0.0) else item } },
                        placeholder = "%",
                        modifier = Modifier.weight(0.8f),
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        autoCapitalize = false
                    )
                }
            }
        }
    }

    // Add / Edit Expense Modal with Multi-Mode Split (Equal, Percentage %, Exclude Member)
    val modalGroup = expenseFor?.let { ef -> state.groups.find { it.id == ef.id } ?: ef }
    val modalParticipants = modalGroup?.participants ?: emptyList()
    val parsedExpenseAmt = exAmount.toDoubleOrNull() ?: 0.0
    val includedMembers = modalParticipants.filter { exIncludedMap[it.id] != false }
    val excludedMembersCount = modalParticipants.size - includedMembers.size
    val totalAllocatedPct = includedMembers.sumOf { p ->
        exPercentInputMap[p.id]?.toDoubleOrNull() ?: 0.0
    }
    val pctDiffFrom100 = FinanceEngine.round2(100.0 - totalAllocatedPct)
    val isPctValid = exSplitMode != "percentage" || (includedMembers.isNotEmpty() && abs(pctDiffFrom100) <= 0.01)

    PocketModal(
        open = modalGroup != null,
        onClose = {
            expenseFor = null
            editExpenseId = null
        },
        title = if (editExpenseId != null) "Edit group expense" else "Add group expense",
        sub = modalGroup?.name,
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = {
                    expenseFor = null
                    editExpenseId = null
                }
            )
            PocketBtn(
                text = if (editExpenseId != null) "Save changes" else "Add expense",
                testTag = "save_group_expense_button",
                onClick = {
                    val g = expenseFor ?: return@PocketBtn
                    if (exTitle.isBlank() || parsedExpenseAmt <= 0.0) {
                        viewModel.showToast("Enter an expense title and valid amount", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (includedMembers.isEmpty()) {
                        viewModel.showToast("Include at least one member in this expense", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (exSplitMode == "percentage" && abs(pctDiffFrom100) > 0.01) {
                        val msg = if (pctDiffFrom100 > 0) {
                            "Percentages total ${formatSplitPct(totalAllocatedPct)}% — allocate ${formatSplitPct(pctDiffFrom100)}% more to reach 100%"
                        } else {
                            "Percentages total ${formatSplitPct(totalAllocatedPct)}% — reduce by ${formatSplitPct(-pctDiffFrom100)}% to equal 100%"
                        }
                        viewModel.showToast(msg, com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val equalPct = 100.0 / includedMembers.size
                    val splitEntries = g.participants.map { p ->
                        val inc = exIncludedMap[p.id] != false
                        val pct = when {
                            !inc -> 0.0
                            exSplitMode == "percentage" -> exPercentInputMap[p.id]?.toDoubleOrNull() ?: 0.0
                            else -> FinanceEngine.round2(equalPct)
                        }
                        ExpenseSplitEntry(
                            participantId = p.id,
                            included = inc,
                            percent = pct
                        )
                    }
                    val effectiveMode = if (exSplitMode == "percentage") "percentage" else if (excludedMembersCount > 0) "exclude" else "equal"
                    viewModel.saveGroupExpense(
                        editId = editExpenseId,
                        groupId = g.id,
                        title = exTitle,
                        amount = parsedExpenseAmt,
                        paidByParticipantId = exPaidBy,
                        accountId = exAccount,
                        categoryId = exCategory,
                        note = exNote,
                        splitMode = effectiveMode,
                        splitSharesJson = FinanceEngine.encodeExpenseSplitConfig(splitEntries)
                    )
                    expenseFor = null
                    editExpenseId = null
                }
            )
        }
    ) {
        PocketField(label = "What was the expense") {
            PocketInput(value = exTitle, onValueChange = { exTitle = it }, placeholder = "e.g. Hotel bill")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Amount", modifier = Modifier.weight(1f)) {
                PocketMoneyInput(value = exAmount, onValueChange = { exAmount = it })
            }
            PocketField(label = "Paid by", modifier = Modifier.weight(1f)) {
                CustomizableDropdownField(
                    value = exPaidBy,
                    onValueChange = { exPaidBy = it },
                    options = modalParticipants.map {
                        SelectOption<Int?>(it.id, if (it.isSelf) "${it.name} (You)" else it.name)
                    },
                    addActionLabel = "+ Add New Person",
                    addDialogTitle = "Add Group Member",
                    addDialogSubtitle = modalGroup?.let { "Adds to '${it.name}' and selects them as payer" },
                    addInputLabel = "Member Name",
                    addInputPlaceholder = "e.g. Ananya Roy",
                    secondaryInputLabel = "Mobile Number (optional)",
                    onAddCustom = { memberName, memberPhone ->
                        val gId = modalGroup?.id ?: return@CustomizableDropdownField
                        viewModel.addQuickGroupMember(
                            groupId = gId,
                            name = memberName,
                            phone = memberPhone
                        ) { newId ->
                            exPaidBy = newId
                            exIncludedMap = exIncludedMap.toMutableMap().apply { put(newId, true) }
                        }
                    },
                    testTag = "split_expense_paid_by_dropdown"
                )
            }
        }

        // Multi-Mode Split Selector & Member Controls
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Split Mode & Members",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = c.ink900
                )
                if (exSplitMode == "percentage" && includedMembers.isNotEmpty()) {
                    PocketBtn(
                        text = "Fill Equal %",
                        size = BtnSize.XS,
                        variant = BtnVariant.GHOST,
                        testTag = "split_fill_equal_pct_button",
                        onClick = {
                            val count = includedMembers.size
                            val base = FinanceEngine.round2(100.0 / count)
                            var running = 0.0
                            val updated = exPercentInputMap.toMutableMap()
                            includedMembers.forEachIndexed { idx, p ->
                                val valPct = if (idx == count - 1) FinanceEngine.round2(100.0 - running) else {
                                    running = FinanceEngine.round2(running + base)
                                    base
                                }
                                updated[p.id] = formatSplitPct(valPct)
                            }
                            modalParticipants.filter { exIncludedMap[it.id] == false }.forEach { p ->
                                updated[p.id] = ""
                            }
                            exPercentInputMap = updated
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SegmentedControl(
                value = exSplitMode,
                onChange = { exSplitMode = it },
                options = listOf(
                    SegmentOption("equal", "Equal"),
                    SegmentOption("percentage", "Percentage (%)"),
                    SegmentOption("exclude", "Exclude")
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_split_mode_selector")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Live Summary / Validation Banner
            val bannerBg = when {
                includedMembers.isEmpty() -> c.coralSoft
                exSplitMode == "percentage" && abs(pctDiffFrom100) <= 0.01 -> c.brand50
                exSplitMode == "percentage" && pctDiffFrom100 > 0 -> c.amberGlow.copy(alpha = 0.16f)
                exSplitMode == "percentage" -> c.coralSoft
                else -> c.brand50.copy(alpha = 0.7f)
            }
            val bannerTextColor = when {
                includedMembers.isEmpty() -> c.coral
                exSplitMode == "percentage" && abs(pctDiffFrom100) <= 0.01 -> c.brand700
                exSplitMode == "percentage" && pctDiffFrom100 > 0 -> Color(0xFF9A6700)
                exSplitMode == "percentage" -> c.coral
                else -> c.brand700
            }
            val bannerMessage = when {
                includedMembers.isEmpty() -> "Include at least 1 member to split this expense"
                exSplitMode == "percentage" && abs(pctDiffFrom100) <= 0.01 ->
                    "Total: 100% allocated across ${includedMembers.size} member${if (includedMembers.size == 1) "" else "s"} — ready to save"
                exSplitMode == "percentage" && pctDiffFrom100 > 0 ->
                    "Allocated: ${formatSplitPct(totalAllocatedPct)}% · Remaining: ${formatSplitPct(pctDiffFrom100)}% to reach 100%"
                exSplitMode == "percentage" ->
                    "Allocated: ${formatSplitPct(totalAllocatedPct)}% · Excess: +${formatSplitPct(-pctDiffFrom100)}% over 100%"
                else -> {
                    val perPerson = if (parsedExpenseAmt > 0.0) parsedExpenseAmt / includedMembers.size else 0.0
                    buildString {
                        append("${includedMembers.size} of ${modalParticipants.size} included · ${FormatUtils.money(perPerson)} each")
                        if (excludedMembersCount > 0) append(" · $excludedMembersCount excluded (₹0)")
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(bannerBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = bannerMessage,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = bannerTextColor
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Per-Member Inclusion Toggle + Live Share / Percentage Input
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modalParticipants.forEach { p ->
                    val isIncluded = exIncludedMap[p.id] != false
                    val rawPctStr = exPercentInputMap[p.id].orEmpty()
                    val pctVal = if (!isIncluded) {
                        0.0
                    } else if (exSplitMode == "percentage") {
                        rawPctStr.toDoubleOrNull() ?: 0.0
                    } else {
                        if (includedMembers.isNotEmpty()) 100.0 / includedMembers.size else 0.0
                    }
                    val computedShare = if (!isIncluded || parsedExpenseAmt <= 0.0) {
                        0.0
                    } else {
                        FinanceEngine.round2(parsedExpenseAmt * (pctVal / 100.0))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isIncluded) c.paper50 else c.paper200.copy(alpha = 0.65f))
                            .border(
                                1.dp,
                                if (isIncluded) c.brand600.copy(alpha = 0.22f) else c.ink900.copy(alpha = 0.08f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = isIncluded,
                            onCheckedChange = { checked ->
                                exIncludedMap = exIncludedMap.toMutableMap().apply { put(p.id, checked) }
                                if (!checked) {
                                    exPercentInputMap = exPercentInputMap.toMutableMap().apply { put(p.id, "") }
                                }
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("expense_member_toggle_${p.id}")
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = p.name,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textDecoration = if (isIncluded) TextDecoration.None else TextDecoration.LineThrough,
                                    color = if (isIncluded) c.ink900 else c.ink600,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (p.isSelf) {
                                    PocketBadge(text = "Me", tone = BadgeTone.BRAND)
                                }
                            }
                            Text(
                                text = if (!isIncluded) {
                                    "Excluded · ₹0"
                                } else if (exSplitMode == "percentage") {
                                    "Share: ${FormatUtils.money(computedShare)}"
                                } else {
                                    "Included · ${FormatUtils.money(computedShare)} (${formatSplitPct(pctVal)}%)"
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 11.sp,
                                color = if (isIncluded) c.brand600 else c.ink600
                            )
                        }

                        if (exSplitMode == "percentage" && isIncluded) {
                            PocketInput(
                                value = rawPctStr,
                                onValueChange = { input ->
                                    val clean = sanitizePercentInput(input)
                                    exPercentInputMap = exPercentInputMap.toMutableMap().apply { put(p.id, clean) }
                                },
                                placeholder = "%",
                                modifier = Modifier
                                    .width(84.dp)
                                    .testTag("expense_member_pct_${p.id}"),
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                autoCapitalize = false
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isIncluded) c.brand50 else c.paper200)
                                    .border(
                                        1.dp,
                                        if (isIncluded) c.brand600.copy(alpha = 0.25f) else c.ink900.copy(alpha = 0.1f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable {
                                        val next = !isIncluded
                                        exIncludedMap = exIncludedMap.toMutableMap().apply { put(p.id, next) }
                                        if (!next) {
                                            exPercentInputMap = exPercentInputMap.toMutableMap().apply { put(p.id, "") }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isIncluded) "Included" else "Excluded",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp,
                                    color = if (isIncluded) c.brand700 else c.ink600
                                )
                            }
                        }
                    }
                }
            }
        }

        PocketField(label = "Deduct from account (optional)") {
            PocketSelect(
                value = exAccount,
                onValueChange = { exAccount = it },
                options = listOf(SelectOption<Int?>(null, "Without account")) +
                    state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
        PocketField(label = "Note") {
            PocketInput(value = exNote, onValueChange = { exNote = it }, placeholder = "Details...")
        }
    }

    // Settle Modal
    val activeSettleGroup = settleFor?.let { sf -> state.groups.find { it.id == sf.id } ?: sf }
    PocketModal(
        open = activeSettleGroup != null,
        onClose = { settleFor = null },
        title = "Record settlement",
        sub = "Who paid or received how much",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { settleFor = null })
            PocketBtn(
                text = "Record",
                onClick = {
                    val g = activeSettleGroup ?: return@PocketBtn
                    val pId = stParticipantId ?: return@PocketBtn
                    viewModel.recordGroupSettlement(
                        groupId = g.id,
                        participantId = pId,
                        amount = stAmount.toDoubleOrNull() ?: 0.0,
                        direction = stDirection,
                        method = stMethod,
                        accountId = stAccountId
                    )
                    settleFor = null
                }
            )
        }
    ) {
        PocketField(label = "Member") {
            CustomizableDropdownField(
                value = stParticipantId,
                onValueChange = { stParticipantId = it },
                options = activeSettleGroup?.participants?.map {
                    SelectOption<Int?>(it.id, if (it.isSelf) "${it.name} (You)" else it.name)
                } ?: emptyList(),
                addActionLabel = "+ Add New Person",
                addDialogTitle = "Add Group Member",
                addDialogSubtitle = activeSettleGroup?.let { "Adds to '${it.name}' and selects them" },
                addInputLabel = "Member Name",
                addInputPlaceholder = "e.g. Rohan Verma",
                secondaryInputLabel = "Mobile Number (optional)",
                onAddCustom = { memberName, memberPhone ->
                    val gId = activeSettleGroup?.id ?: return@CustomizableDropdownField
                    viewModel.addQuickGroupMember(
                        groupId = gId,
                        name = memberName,
                        phone = memberPhone
                    ) { newId ->
                        stParticipantId = newId
                    }
                },
                testTag = "split_settle_member_dropdown"
            )
        }
        PocketField(label = "Amount") {
            PocketMoneyInput(value = stAmount, onValueChange = { stAmount = it })
        }
        PocketField(label = "Direction") {
            SegmentedControl(
                value = stDirection,
                onChange = { stDirection = it },
                options = listOf(
                    SegmentOption("received", "I received"),
                    SegmentOption("paid", "I paid")
                )
            )
        }
        PocketField(label = "Payment method") {
            val (settleMethodOptions, customSettleMethods) = buildStringDropdownOptions(
                standard = FormatUtils.STANDARD_PAYMENT_METHODS,
                customValues = state.settings.customDropdownOptions[CustomDropdownKeys.PAYMENT_METHOD].orEmpty(),
                currentValue = stMethod,
                labelResolver = FormatUtils::methodLabel
            )
            CustomizableDropdownField(
                value = stMethod,
                onValueChange = { stMethod = it },
                options = settleMethodOptions,
                customValues = customSettleMethods,
                onDeleteCustomOption = { removed ->
                    viewModel.removeCustomDropdownOption(CustomDropdownKeys.PAYMENT_METHOD, removed)
                    if (stMethod.equals(removed, ignoreCase = true)) {
                        stMethod = "upi"
                    }
                },
                addActionLabel = "+ Add Custom",
                addDialogTitle = "Add Payment Method",
                addDialogSubtitle = "Saved for future payments & settlements",
                addInputLabel = "Payment Mode Name",
                addInputPlaceholder = "e.g. Amazon Pay, NEFT, Voucher",
                onAddCustom = { label, _ ->
                    viewModel.addCustomDropdownOption(CustomDropdownKeys.PAYMENT_METHOD, label)?.let { created ->
                        stMethod = created
                    }
                },
                testTag = "split_settle_method_dropdown"
            )
        }
        PocketField(label = "Record to an account") {
            PocketSelect(
                value = stAccountId,
                onValueChange = { stAccountId = it },
                options = listOf(SelectOption<Int?>(null, "Without an account")) +
                    state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
    }

    // Add Member Modal
    PocketModal(
        open = addMemberFor != null,
        onClose = { addMemberFor = null },
        title = "Add member",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { addMemberFor = null })
            PocketBtn(
                text = "Add",
                onClick = {
                    val g = addMemberFor ?: return@PocketBtn
                    viewModel.addGroupParticipant(g.id, newMemName, newMemPhone, newMemShare.toDoubleOrNull() ?: 25.0, false)
                    addMemberFor = null
                }
            )
        }
    ) {
        PocketField(label = "Name") {
            PocketInput(
                value = newMemName,
                onValueChange = { newMemName = it },
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Phone", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = newMemPhone,
                    onValueChange = { newMemPhone = it },
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    autoCapitalize = false
                )
            }
            PocketField(label = "Share (%)", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = newMemShare,
                    onValueChange = { newMemShare = it },
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    autoCapitalize = false
                )
            }
        }
    }

    // Confirm Delete Group Expense Modal
    PocketModal(
        open = confirmDeleteExpense != null,
        onClose = { confirmDeleteExpense = null },
        title = "Delete group expense?",
        sub = confirmDeleteExpense?.let { "${it.title} · ${FormatUtils.money(it.amount)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { confirmDeleteExpense = null })
            PocketBtn(
                text = "Delete",
                variant = BtnVariant.DANGER,
                onClick = {
                    val target = confirmDeleteExpense ?: return@PocketBtn
                    viewModel.deleteGroupExpense(target.id)
                    confirmDeleteExpense = null
                }
            )
        }
    ) {
        Text(
            text = "Deleting this expense will recalculate member shares and restore the linked account balance.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = c.ink700
        )
    }

    // Confirm Delete Settlement Modal
    PocketModal(
        open = confirmDeleteSettlement != null,
        onClose = { confirmDeleteSettlement = null },
        title = "Delete settlement?",
        sub = confirmDeleteSettlement?.let { "${it.participantName} · ${FormatUtils.money(it.amount)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { confirmDeleteSettlement = null })
            PocketBtn(
                text = "Delete",
                variant = BtnVariant.DANGER,
                onClick = {
                    val target = confirmDeleteSettlement ?: return@PocketBtn
                    viewModel.deleteSettlement(target.id)
                    confirmDeleteSettlement = null
                }
            )
        }
    ) {
        Text(
            text = "Deleting this settlement will update group net balances and restore the linked account balance.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = c.ink700
        )
    }

    // Multi-Language Payment Reminder Preview Modal (Split & Share settlements)
    val splitReminderDraft = remindSplitTarget?.let { (group, participant) ->
        val purposeNote = buildString {
            append("Split share — ${group.name}")
            if (!group.description.isNullOrBlank()) {
                append(" (${group.description})")
            }
        }
        ReminderDraftContext(
            recipientName = participant.name,
            phone = participant.phone.orEmpty(),
            amount = abs(participant.net),
            dueDate = null,
            purpose = purposeNote,
            isOverdue = false,
            isDueToday = false,
            isPayable = false,
            debtId = null,
            splitGroupName = group.name
        )
    }
    PaymentReminderPreviewModal(
        draft = splitReminderDraft,
        state = state,
        viewModel = viewModel,
        onClose = { remindSplitTarget = null },
        onSend = { finalPhone, finalMessage, viaWhatsApp ->
            val target = remindSplitTarget ?: return@PaymentReminderPreviewModal
            viewModel.sendSplitReminder(
                context = context,
                groupName = target.first.name,
                memberName = target.second.name,
                phone = finalPhone,
                message = finalMessage,
                viaWhatsApp = viaWhatsApp
            )
            remindSplitTarget = null
        }
    )
}

// ============================================================================
// MULTI-LANGUAGE PAYMENT REMINDER PREVIEW & QUICK SWITCHER MODAL
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentReminderPreviewModal(
    draft: ReminderDraftContext?,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit,
    onSend: (phone: String, message: String, viaWhatsApp: Boolean) -> Unit
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    val savedTemplatesFlow by viewModel.customReminderTemplates.collectAsState()
    val lastLanguageFlow by viewModel.lastReminderLanguage.collectAsState()

    val allCustomTemplates = remember(savedTemplatesFlow, state.settings.customReminderTemplates) {
        ReminderTemplatePrefs.mergeCustomTemplates(
            savedTemplatesFlow,
            state.settings.customReminderTemplates
        )
    }

    val senderIdentity = remember(state.activeProfile, state.userAuth, state.settings) {
        ReminderTemplates.resolveSenderIdentity(
            activeProfile = state.activeProfile,
            userAuth = state.userAuth,
            settings = state.settings
        )
    }

    var selectedLanguage by remember { mutableStateOf(ReminderLanguage.ENGLISH) }
    var selectedStyle by remember { mutableStateOf(ReminderTemplateStyle.PERSONAL) }
    var selectedCustomId by remember { mutableStateOf<String?>(null) }
    var phoneInput by remember { mutableStateOf("") }
    var messageText by remember { mutableStateOf("") }

    // Inline "Save as Custom Template" panel state
    var saveCustomOpen by remember { mutableStateOf(false) }
    var customTemplateName by remember { mutableStateOf("") }
    var customTemplateBody by remember { mutableStateOf("") }

    LaunchedEffect(draft) {
        if (draft != null) {
            val initialLang = ReminderTemplatePrefs.getPreferredDialogLanguage(
                context = context,
                workspaceDefaultCode = state.settings.defaultReminderLanguage
            )
            val initialStyle = ReminderTemplates.recommendedStyle(draft, senderIdentity)
            selectedLanguage = initialLang
            selectedStyle = initialStyle
            selectedCustomId = null
            phoneInput = draft.phone
            messageText = ReminderTemplates.renderBuiltIn(
                language = initialLang,
                style = initialStyle,
                draft = draft,
                senderIdentity = senderIdentity
            )
            saveCustomOpen = false
            customTemplateName = ""
            customTemplateBody = ""
        }
    }

    fun applyBuiltIn(lang: ReminderLanguage, style: ReminderTemplateStyle) {
        val currentDraft = draft ?: return
        selectedLanguage = lang
        selectedStyle = style
        selectedCustomId = null
        viewModel.setLastUsedReminderLanguage(lang)
        messageText = ReminderTemplates.renderBuiltIn(
            language = lang,
            style = style,
            draft = currentDraft,
            senderIdentity = senderIdentity
        )
    }

    fun applyCustom(template: CustomReminderTemplate) {
        val currentDraft = draft ?: return
        val lang = ReminderLanguage.fromCode(template.languageCode)
        selectedLanguage = lang
        selectedCustomId = template.id
        viewModel.setLastUsedReminderLanguage(lang)
        messageText = ReminderTemplates.renderCustom(
            template = template,
            draft = currentDraft,
            senderIdentity = senderIdentity
        )
    }

    val subtitleText = draft?.let { d ->
        buildString {
            append(d.recipientName)
            append(" · ")
            append(FormatUtils.money(d.amount))
            if (!d.purpose.isNullOrBlank()) {
                append(" · ")
                append(d.purpose.trim())
            }
        }
    }

    PocketModal(
        open = draft != null,
        onClose = onClose,
        title = "Payment Reminder Preview",
        sub = subtitleText,
        footer = {
            PocketBtn(
                text = "Cancel",
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = "Send via SMS",
                size = BtnSize.SM,
                variant = BtnVariant.AMBER,
                testTag = "reminder_send_sms_button",
                onClick = {
                    val cleanPhone = phoneInput.trim()
                    if (cleanPhone.isBlank()) {
                        viewModel.showToast("Enter a mobile number to send SMS", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (messageText.trim().isBlank()) {
                        viewModel.showToast("Reminder message cannot be empty", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    onSend(cleanPhone, messageText.trim(), false)
                }
            )
            PocketBtn(
                text = "Send on WhatsApp",
                size = BtnSize.SM,
                variant = BtnVariant.PRIMARY,
                testTag = "reminder_send_whatsapp_button",
                onClick = {
                    val cleanPhone = phoneInput.trim()
                    if (cleanPhone.isBlank()) {
                        viewModel.showToast("Enter a mobile number for WhatsApp", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (messageText.trim().isBlank()) {
                        viewModel.showToast("Reminder message cannot be empty", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    onSend(cleanPhone, messageText.trim(), true)
                }
            )
        }
    ) {
        val currentDraft = draft ?: return@PocketModal

        // 1. Sender / Workspace Identity & Purpose Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(
                    if (senderIdentity.isBusinessWorkspace) c.amberGlow.copy(alpha = 0.14f)
                    else c.brand50.copy(alpha = 0.7f)
                )
                .border(
                    1.dp,
                    if (senderIdentity.isBusinessWorkspace) c.amberGlow.copy(alpha = 0.35f)
                    else c.brand600.copy(alpha = 0.24f),
                    RoundedCornerShape(13.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (senderIdentity.isBusinessWorkspace) Color(0xFFB4791B) else c.brand600),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (senderIdentity.isBusinessWorkspace) Icons.Default.Storefront else Icons.Default.Person,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Sending as ${senderIdentity.senderName}",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = c.ink900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PocketBadge(
                        text = if (senderIdentity.isBusinessWorkspace) "Business / Shop" else "Personal",
                        tone = if (senderIdentity.isBusinessWorkspace) BadgeTone.WARN else BadgeTone.BRAND
                    )
                }
                val metaLine = buildString {
                    if (!currentDraft.purpose.isNullOrBlank()) {
                        append("Purpose: ${currentDraft.purpose.trim()}")
                    }
                    if (!currentDraft.dueDate.isNullOrBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append("Due: ${FormatUtils.formatDate(currentDraft.dueDate)}")
                    }
                    if (isEmpty()) {
                        append("Includes recipient, sender identity & exact balance")
                    }
                }
                Text(
                    text = metaLine,
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink700,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 2. Recipient Mobile Number
        PocketField(label = "Recipient mobile number") {
            PocketInput(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                placeholder = "e.g. +91 9876543210",
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                autoCapitalize = false,
                modifier = Modifier.testTag("reminder_phone_input")
            )
        }

        // 3. 1-Tap 8-Language Switcher Chip Row
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LANGUAGE (8 OFFLINE TEMPLATES)",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = c.ink600
                )
                Text(
                    text = selectedLanguage.displayLabel,
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = c.brand700
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("reminder_language_chip_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReminderLanguage.entries.forEach { lang ->
                    val isSelected = selectedLanguage == lang
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSelected) c.brand600 else c.paper200.copy(alpha = 0.72f))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) c.brand700 else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                applyBuiltIn(lang, selectedStyle)
                            }
                            .testTag("reminder_lang_${lang.code}")
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.nativeChipLabel,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = if (isSelected) Color.White else c.ink800,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 4. Template Style & Saved Custom Templates Chip Row
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (currentDraft.isPayable) "TEMPLATE & CUSTOM PRESETS" else "TEMPLATE STYLE",
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                color = c.ink600
            )
            val orderedCustomTemplates = remember(allCustomTemplates, selectedLanguage) {
                val matching = allCustomTemplates.filter { it.languageCode == selectedLanguage.code }
                val others = allCustomTemplates.filter { it.languageCode != selectedLanguage.code }
                matching + others
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("reminder_style_chip_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReminderTemplateStyle.entries.forEach { style ->
                    val isSelected = selectedCustomId == null && selectedStyle == style
                    val accent = when (style) {
                        ReminderTemplateStyle.PERSONAL -> c.brand600
                        ReminderTemplateStyle.BUSINESS -> Color(0xFF1D4ED8)
                        ReminderTemplateStyle.URGENT -> c.coral
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) accent else c.paper50)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) accent else c.ink900.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                applyBuiltIn(selectedLanguage, style)
                            }
                            .testTag("reminder_style_${style.key}")
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = style.shortLabel,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = if (isSelected) Color.White else c.ink800,
                            maxLines = 1
                        )
                    }
                }

                orderedCustomTemplates.forEach { custom ->
                    val isSelected = selectedCustomId == custom.id
                    val langChip = ReminderLanguage.fromCode(custom.languageCode).nativeChipLabel
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) c.ink900 else c.paper200.copy(alpha = 0.65f))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) c.ink900 else c.ink900.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { applyCustom(custom) }
                            .testTag("reminder_custom_chip_${custom.id}")
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = null,
                            tint = if (isSelected) c.mint else c.brand600,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (custom.languageCode == selectedLanguage.code) custom.name else "${custom.name} · $langChip",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = if (isSelected) Color.White else c.ink900,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Delete ${custom.name}",
                            tint = if (isSelected) Color.White.copy(alpha = 0.8f) else c.ink600,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    viewModel.deleteCustomReminderTemplate(custom.id)
                                    if (selectedCustomId == custom.id) {
                                        applyBuiltIn(selectedLanguage, selectedStyle)
                                    }
                                }
                        )
                    }
                }
            }
        }

        // 5. Editable Multi-line Message Preview Box
        PocketField(
            label = "Editable message preview",
            hint = "Tweak any wording before opening WhatsApp or SMS"
        ) {
            PocketInput(
                value = messageText,
                onValueChange = { messageText = it },
                placeholder = "Write your payment reminder message...",
                singleLine = false,
                autoCapitalize = false,
                modifier = Modifier
                    .heightIn(min = 120.dp)
                    .testTag("reminder_message_preview_input")
            )
        }

        // 6. Save as Custom Template & Reset Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PocketBtn(
                text = if (saveCustomOpen) "Close Template Saver" else "+ Save as Custom Template",
                size = BtnSize.XS,
                variant = BtnVariant.OUTLINE,
                testTag = "reminder_save_custom_toggle",
                onClick = {
                    if (!saveCustomOpen) {
                        customTemplateName = ""
                        customTemplateBody = ReminderTemplates.templatizePreviewText(
                            editedMessage = messageText,
                            draft = currentDraft,
                            senderIdentity = senderIdentity
                        )
                    }
                    saveCustomOpen = !saveCustomOpen
                }
            )
            PocketBtn(
                text = "Reset",
                size = BtnSize.XS,
                variant = BtnVariant.GHOST,
                onClick = {
                    val activeCustom = allCustomTemplates.find { it.id == selectedCustomId }
                    if (activeCustom != null) {
                        applyCustom(activeCustom)
                    } else {
                        applyBuiltIn(selectedLanguage, selectedStyle)
                    }
                }
            )
        }

        // 7. Inline Save Custom Template Composer (with dynamic placeholder chips)
        AnimatedVisibility(visible = saveCustomOpen) {
            WellBox(padding = 12.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Save Custom Template (${selectedLanguage.nativeChipLabel})",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = c.ink900
                        )
                        PocketBadge(text = "Synced in Backup", tone = BadgeTone.GOOD)
                    }
                    PocketField(label = "Template name") {
                        PocketInput(
                            value = customTemplateName,
                            onValueChange = { customTemplateName = it },
                            placeholder = "e.g. Monthly Shop Bill, Friendly Follow-up",
                            modifier = Modifier.testTag("custom_template_name_input")
                        )
                    }
                    PocketField(
                        label = "Template body (tap placeholders below to insert)",
                        hint = "Placeholders auto-fill for every customer & amount"
                    ) {
                        PocketInput(
                            value = customTemplateBody,
                            onValueChange = { customTemplateBody = it },
                            placeholder = "Hi {Recipient}, please pay {Amount} to {Sender} for {Purpose}...",
                            singleLine = false,
                            autoCapitalize = false,
                            modifier = Modifier
                                .heightIn(min = 84.dp)
                                .testTag("custom_template_body_input")
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReminderTemplates.SUPPORTED_PLACEHOLDERS.forEach { ph ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.brand50)
                                    .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        val sep = if (customTemplateBody.isNotEmpty() && !customTemplateBody.endsWith(" ")) " " else ""
                                        customTemplateBody = "$customTemplateBody$sep$ph"
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "+ $ph",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = c.brand700
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PocketBtn(
                            text = "Cancel",
                            size = BtnSize.XS,
                            variant = BtnVariant.GHOST,
                            onClick = { saveCustomOpen = false }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        PocketBtn(
                            text = "Save Template",
                            size = BtnSize.XS,
                            variant = BtnVariant.PRIMARY,
                            testTag = "confirm_save_custom_template_button",
                            onClick = {
                                val saved = viewModel.saveCustomReminderTemplate(
                                    name = customTemplateName,
                                    language = selectedLanguage,
                                    body = customTemplateBody
                                )
                                if (saved != null) {
                                    saveCustomOpen = false
                                    applyCustom(saved)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
