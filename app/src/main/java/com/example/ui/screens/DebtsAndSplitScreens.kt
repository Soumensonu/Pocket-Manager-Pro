package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DebtDetail
import com.example.domain.DebtPaymentDetail
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import com.example.domain.GroupDetail
import com.example.domain.GroupExpenseDetail
import com.example.domain.ParticipantDetail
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
    var partyName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("receivable") }
    var amount by remember { mutableStateOf("") }
    var debtAccountId by remember { mutableStateOf<Int?>(null) }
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
    var smsText by remember { mutableStateOf("") }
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
        partyName = ""; phone = ""; kind = defaultKind; amount = ""; debtAccountId = null; reason = ""; dueDate = ""
        alertEnabled = true; alertDaysBefore = 3
        createOpen = true
    }

    fun openEdit(d: DebtDetail) {
        editId = d.id
        partyName = d.partyName; phone = d.phone ?: ""; kind = d.kind; amount = d.amount.toString(); debtAccountId = d.accountId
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
                        onClick = {
                            val target = overdue.firstOrNull() ?: upcoming.firstOrNull()
                            if (target != null) {
                                smsFor = target
                                smsText = FinanceEngine.smsTemplate(target)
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
                                    if (!d.accountName.isNullOrBlank()) append("· ${d.accountName}  ")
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
                            enabled = !d.phone.isNullOrBlank(),
                            onClick = {
                                smsFor = d
                                smsText = FinanceEngine.smsTemplate(d)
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
                        personId = null,
                        phone = phone,
                        kind = kind,
                        amount = amount.toDoubleOrNull() ?: 0.0,
                        reason = reason,
                        dueDate = dueDate,
                        alertEnabled = alertEnabled,
                        alertDaysBefore = alertDaysBefore,
                        accountId = debtAccountId
                    )
                    createOpen = false
                }
            )
        }
    ) {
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
        PocketField(
            label = "Account (optional — adjusts balance)",
            hint = if (kind == "receivable") "Lent from this account (deducts principal)" else "Borrowed into this account (credits principal)"
        ) {
            PocketSelect(
                value = debtAccountId,
                onValueChange = { debtAccountId = it },
                options = listOf(SelectOption<Int?>(null, "None / Don't affect account")) +
                    state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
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
                PocketSelect(
                    value = payMethod,
                    onValueChange = { payMethod = it },
                    options = FormatUtils.METHOD_LABEL.map { (k, v) -> SelectOption(k, v) }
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

    // SMS / WhatsApp Reminder Modal
    PocketModal(
        open = smsFor != null,
        onClose = { smsFor = null },
        title = "Send Reminder",
        sub = smsFor?.let { "${it.partyName} · ${it.phone ?: ""}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { smsFor = null })
            PocketBtn(
                text = "WhatsApp",
                variant = BtnVariant.PRIMARY,
                onClick = {
                    val d = smsFor ?: return@PocketBtn
                    viewModel.sendNativeReminder(context, d, smsText, viaWhatsApp = true)
                    smsFor = null
                }
            )
            PocketBtn(
                text = "Native SMS",
                variant = BtnVariant.AMBER,
                onClick = {
                    val d = smsFor ?: return@PocketBtn
                    viewModel.sendNativeReminder(context, d, smsText, viaWhatsApp = false)
                    smsFor = null
                }
            )
        }
    ) {
        WellBox(padding = 10.dp) {
            Text(
                text = "Edit the reminder message below and choose Native SMS or WhatsApp. Your sent reminder will be saved in the record's log.",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.5.sp,
                color = c.ink700
            )
        }
        PocketField(label = "Message") {
            PocketInput(value = smsText, onValueChange = { smsText = it }, singleLine = false)
        }
    }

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

@Composable
fun SplitScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var tab by remember { mutableStateOf("all") } // all, unsettled
    var expandedId by remember(state.groups) { mutableStateOf(state.groups.firstOrNull()?.id) }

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

    // Add Expense modal state
    var expenseFor by remember { mutableStateOf<GroupDetail?>(null) }
    var exTitle by remember { mutableStateOf("") }
    var exAmount by remember { mutableStateOf("") }
    var exPaidBy by remember { mutableStateOf<Int?>(null) }
    var exAccount by remember { mutableStateOf<Int?>(null) }
    var exCategory by remember { mutableStateOf<Int?>(null) }
    var exNote by remember { mutableStateOf("") }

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
                                        onClick = {
                                            expenseFor = g
                                            exTitle = ""; exAmount = ""; exNote = ""
                                            exPaidBy = g.participants.find { it.isSelf }?.id ?: g.participants.firstOrNull()?.id
                                            exAccount = null; exCategory = null
                                        }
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
                                            }
                                            Text(
                                                text = "Paid ${FormatUtils.money(p.paid)} / Share ${FormatUtils.money(p.owed)} (${FormatUtils.pct(p.sharePercent, 1)})",
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            PocketBadge(
                                                text = if (owes) "Pays ${FormatUtils.money(-p.net)}"
                                                else if (p.net > 0.5) "Gets ${FormatUtils.money(p.net)}"
                                                else "Clear",
                                                tone = if (owes) BadgeTone.BAD else BadgeTone.GOOD
                                            )
                                            if (owes) {
                                                PocketBtn(
                                                    text = "Settle",
                                                    size = BtnSize.XS,
                                                    variant = BtnVariant.INK,
                                                    onClick = {
                                                        settleFor = g
                                                        stParticipantId = p.id
                                                        stAmount = (-p.net).roundToInt().toString()
                                                        stDirection = "received"
                                                        stMethod = "mobile"
                                                        stAccountId = null
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    PocketBar(
                                        value = if (p.owed > 0) min(100.0, (p.paid / p.owed) * 100.0) else 100.0,
                                        color = if (owes) c.coral else c.brand600,
                                        height = 5.dp
                                    )
                                }
                            }

                            // Expenses list
                            Text("Spending list (${FormatUtils.bn(g.expenses.size)})", fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                            if (g.expenses.isEmpty()) {
                                Text("No expenses added yet", fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                            } else {
                                g.expenses.forEach { e ->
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
                                            Text(e.title, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = c.ink900)
                                            Text("Paid by: ${e.paidByName ?: "—"}${e.accountName?.let { " · $it" } ?: ""}", fontFamily = PlusJakartaFontFamily, fontSize = 10.5.sp, color = c.ink600)
                                        }
                                        Text(FormatUtils.money(e.amount), fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                                        IconButton(onClick = { confirmDeleteExpense = e }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = c.coral, modifier = Modifier.size(15.dp))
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
                                                text = "${FormatUtils.formatDate(st.date)} · ${FormatUtils.METHOD_LABEL[st.method] ?: st.method}${st.accountName?.let { " · $it" } ?: ""}",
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
                PocketSelect(
                    value = gType,
                    onValueChange = { gType = it },
                    options = FormatUtils.GROUP_TYPE_LABEL.map { (k, v) -> SelectOption(k, v) }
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

    // Add Expense Modal
    PocketModal(
        open = expenseFor != null,
        onClose = { expenseFor = null },
        title = "Add group expense",
        sub = expenseFor?.name,
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { expenseFor = null })
            PocketBtn(
                text = "Add expense",
                onClick = {
                    val g = expenseFor ?: return@PocketBtn
                    viewModel.addGroupExpense(
                        groupId = g.id,
                        title = exTitle,
                        amount = exAmount.toDoubleOrNull() ?: 0.0,
                        paidByParticipantId = exPaidBy,
                        accountId = exAccount,
                        categoryId = exCategory,
                        note = exNote
                    )
                    expenseFor = null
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
                PocketSelect(
                    value = exPaidBy,
                    onValueChange = { exPaidBy = it },
                    options = expenseFor?.participants?.map { SelectOption<Int?>(it.id, it.name) } ?: emptyList()
                )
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
    PocketModal(
        open = settleFor != null,
        onClose = { settleFor = null },
        title = "Record settlement",
        sub = "Who paid or received how much",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { settleFor = null })
            PocketBtn(
                text = "Record",
                onClick = {
                    val g = settleFor ?: return@PocketBtn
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
            PocketSelect(
                value = stParticipantId,
                onValueChange = { stParticipantId = it },
                options = settleFor?.participants?.map { SelectOption<Int?>(it.id, it.name) } ?: emptyList()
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
}
