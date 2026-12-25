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
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.PairwiseSettlementLine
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.requestDeleteDebt
import com.example.viewmodel.requestDeleteDebtPayment
import com.example.viewmodel.requestDeleteGroupExpense
import com.example.viewmodel.requestDeleteSettlement
import com.example.viewmodel.requestDeleteSplitGroup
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
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    val context = LocalContext.current

    var tab by remember { mutableStateOf("all") } // all, receivable, payable, overdue
    var createOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var selectedPersonId by remember { mutableStateOf<Int?>(null) }
    var partyName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val launchDebtContactPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedPhone.isNotBlank()) {
            phone = pickedPhone
        }
        if (partyName.isBlank() && pickedName.isNotBlank()) {
            partyName = pickedName
        }
    }
    var kind by remember { mutableStateOf("receivable") }
    var amount by remember { mutableStateOf("") }
    var debtAccountId by remember { mutableStateOf<Int?>(null) }
    var affectAccountBalance by remember { mutableStateOf(true) }
    var reason by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var alertEnabled by remember { mutableStateOf(true) }
    var alertDaysBefore by remember { mutableStateOf(3) }

    // Interest-Bearing & Mediator / Back-to-Back Loan state
    var hasInterest by remember { mutableStateOf(false) }
    var lenderType by remember { mutableStateOf("Bank") }
    var interestRate by remember { mutableStateOf("") }
    var ratePeriod by remember { mutableStateOf("yearly") } // yearly, monthly
    var interestMethod by remember { mutableStateOf("reducing") } // reducing, flat
    var durationMonths by remember { mutableStateOf("") }
    var isMediatorLoan by remember { mutableStateOf(false) }
    var linkedDebtId by remember { mutableStateOf<Int?>(null) }
    var borrowerName by remember { mutableStateOf("") }
    var borrowerPhone by remember { mutableStateOf("") }
    var createLinkedBorrowerLoan by remember { mutableStateOf(true) }
    val launchBorrowerContactPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedPhone.isNotBlank()) borrowerPhone = pickedPhone
        if (borrowerName.isBlank() && pickedName.isNotBlank()) borrowerName = pickedName
    }

    var payFor by remember { mutableStateOf<DebtDetail?>(null) }
    var payAmount by remember { mutableStateOf("") }
    var payInterestAmount by remember { mutableStateOf("") }
    var payLateFeeAmount by remember { mutableStateOf("") }
    var payOnBehalfOfBorrower by remember { mutableStateOf(false) }
    var payNote by remember { mutableStateOf("") }
    var payMethod by remember { mutableStateOf("cash") }
    var payAccountId by remember { mutableStateOf<Int?>(null) }
    var payDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var forwardEnabled by remember { mutableStateOf(false) }
    var forwardTargetAccountId by remember { mutableStateOf<Int?>(null) }
    var forwardAmountText by remember { mutableStateOf("") }
    var forwardAmountEdited by remember { mutableStateOf(false) }

    var smsFor by remember { mutableStateOf<DebtDetail?>(null) }
    var smsDraftOverride by remember { mutableStateOf<ReminderDraftContext?>(null) }
    var settledPromptDebt by remember { mutableStateOf<Pair<DebtDetail, ReminderDraftContext>?>(null) }
    var expandedId by remember { mutableStateOf<Int?>(null) }
    val searchOpenDebtId by viewModel.searchOpenDebtId.collectAsStateWithLifecycle()

    val shown = remember(state.debts, tab) {
        when (tab) {
            "receivable" -> state.debts.filter { it.kind == "receivable" }
            "payable" -> state.debts.filter { it.kind == "payable" }
            "overdue" -> state.debts.filter { it.isOverdue }
            else -> state.debts
        }
    }

    val receivablePaise = state.debts.filter { it.kind == "receivable" }.sumOf { MemberExpenseReportEngine.toMinorUnits(it.remaining) }
    val payablePaise = state.debts.filter { it.kind == "payable" }.sumOf { MemberExpenseReportEngine.toMinorUnits(it.remaining) }
    val netDebtPaise = receivablePaise - payablePaise
    val overdue = state.debts.filter { it.isOverdue }
    val overduePaise = overdue.sumOf { MemberExpenseReportEngine.toMinorUnits(it.remaining) }
    val upcoming = state.debts.filter { !it.isOverdue && it.daysLeft != null && it.daysLeft <= 7 && MemberExpenseReportEngine.toMinorUnits(it.remaining) > 0L }

    fun openCreate(defaultKind: String = "receivable") {
        editId = null
        selectedPersonId = null
        partyName = ""; phone = ""; kind = defaultKind; amount = ""
        affectAccountBalance = true
        debtAccountId = state.accounts.firstOrNull()?.id
        reason = ""; dueDate = ""
        alertEnabled = true; alertDaysBefore = 3
        hasInterest = false; lenderType = "Bank"; interestRate = ""
        ratePeriod = "yearly"; interestMethod = "reducing"; durationMonths = ""
        isMediatorLoan = false; linkedDebtId = null
        borrowerName = ""; borrowerPhone = ""; createLinkedBorrowerLoan = true
        createOpen = true
    }

    fun openEdit(d: DebtDetail) {
        editId = d.id
        selectedPersonId = d.personId
        val amtPaise = MemberExpenseReportEngine.toMinorUnits(d.amount)
        partyName = d.partyName; phone = d.phone ?: ""; kind = d.kind
        amount = when {
            amtPaise == 0L -> ""
            amtPaise % 100L == 0L -> (amtPaise / 100L).toString()
            else -> String.format(java.util.Locale.US, "%.2f", amtPaise / 100.0)
        }
        affectAccountBalance = d.affectAccountBalance
        debtAccountId = d.accountId
        reason = d.reason ?: ""; dueDate = d.dueDate ?: ""
        alertEnabled = d.alertEnabled; alertDaysBefore = d.alertDaysBefore
        hasInterest = d.hasInterest
        lenderType = d.lenderType?.takeIf { it.isNotBlank() } ?: "Bank"
        interestRate = if (d.interestRate > 0.0) {
            if (d.interestRate % 1.0 == 0.0) d.interestRate.toLong().toString() else d.interestRate.toString()
        } else ""
        ratePeriod = d.ratePeriod.ifBlank { "yearly" }
        interestMethod = d.interestMethod.ifBlank { "reducing" }
        durationMonths = d.durationMonths?.takeIf { it > 0 }?.toString() ?: ""
        isMediatorLoan = d.isMediatorLoan
        linkedDebtId = d.linkedDebtId
        borrowerName = d.borrowerName ?: ""
        borrowerPhone = ""
        createLinkedBorrowerLoan = false
        createOpen = true
    }

    LaunchedEffect(searchOpenDebtId, state.debts) {
        val targetId = searchOpenDebtId ?: return@LaunchedEffect
        val debt = state.debts.find { it.id == targetId }
        if (debt != null) {
            expandedId = debt.id
            openEdit(debt)
            viewModel.consumeSearchOpenDebtId()
        }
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
                value = FormatUtils.money(receivablePaise / 100.0, compact = true),
                sub = "${FormatUtils.bn(state.debts.count { it.kind == "receivable" })} people",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Total debt",
                value = FormatUtils.money(payablePaise / 100.0, compact = true),
                sub = "${FormatUtils.bn(state.debts.count { it.kind == "payable" })} payable",
                tone = BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Net position",
                value = FormatUtils.money(netDebtPaise / 100.0, compact = true),
                sub = if (netDebtPaise >= 0L) "Receivables higher" else "Debts higher",
                tone = if (netDebtPaise >= 0L) BadgeTone.GOOD else BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Overdue / Upcoming",
                value = "${FormatUtils.bn(overdue.size)} / ${FormatUtils.bn(upcoming.size)}",
                sub = "Dues ${FormatUtils.money(overduePaise / 100.0, compact = true)}",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            CompactAiImportButton(
                onClick = onOpenAiImport,
                testTag = "debts_ai_import_button"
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
                                    if (d.hasInterest && d.interestRate > 0.0) {
                                        val rateStr = if (d.interestRate % 1.0 == 0.0) d.interestRate.toLong().toString() else d.interestRate.toString()
                                        val perStr = if (d.ratePeriod == "monthly") "/mo" else " p.a."
                                        PocketBadge(
                                            text = "$rateStr%$perStr ${if (d.interestMethod == "flat") "Flat" else "Red."}",
                                            tone = BadgeTone.WARN
                                        )
                                    }
                                    if (d.isMediatorLoan || d.linkedDebtId != null) {
                                        PocketBadge(
                                            text = "Mediator${d.linkedDebtPartyName?.let { " ↔ $it" } ?: d.borrowerName?.let { " ↔ $it" } ?: ""}",
                                            tone = BadgeTone.BRAND
                                        )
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
                                    if (!d.lenderType.isNullOrBlank()) append("· ${d.lenderType}  ")
                                    if (!d.reason.isNullOrBlank()) append("· ${d.reason}")
                                }
                                if (sub.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(sub, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                                }
                                if (d.interestPaidPaise > 0L || d.lateFeePaidPaise > 0L || d.outOfPocketOnBehalfPaise > 0L || d.extraRecoverableChargesPaise > 0L) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = buildString {
                                            if (d.interestPaidPaise > 0L) append("Interest paid: ${MemberExpenseReportEngine.formatMinorUnits(d.interestPaidPaise)}  ")
                                            if (d.lateFeePaidPaise > 0L) append("Late fee: ${MemberExpenseReportEngine.formatMinorUnits(d.lateFeePaidPaise)}  ")
                                            if (d.outOfPocketOnBehalfPaise > 0L) append("Paid on behalf: ${MemberExpenseReportEngine.formatMinorUnits(d.outOfPocketOnBehalfPaise)}  ")
                                            if (d.extraRecoverableChargesPaise > 0L) append("+${MemberExpenseReportEngine.formatMinorUnits(d.extraRecoverableChargesPaise)} recoverable charges")
                                        }.trim(),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.brand700
                                    )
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
                                IconButton(onClick = { viewModel.requestDeleteDebt(d.id) }, modifier = Modifier.size(30.dp)) {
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
                                testTag = "debt_record_payment_btn_${d.id}",
                                onClick = {
                                    payFor = d
                                    payAmount = if (d.hasInterest && d.kind == "payable") "" else d.remaining.roundToInt().toString()
                                    payInterestAmount = ""
                                    payLateFeeAmount = ""
                                    payOnBehalfOfBorrower = false
                                    payNote = ""
                                    payMethod = "cash"
                                    payAccountId = d.accountId ?: state.accounts.firstOrNull()?.id
                                    payDate = FormatUtils.todayStr()
                                    forwardEnabled = false
                                    forwardTargetAccountId = null
                                    forwardAmountText = ""
                                    forwardAmountEdited = false
                                }
                            )
                        }
                        PocketBtn(
                            text = if (clear) "Send Thank You / Receipt" else "SMS / WhatsApp",
                            size = BtnSize.SM,
                            variant = if (clear) BtnVariant.PRIMARY else BtnVariant.OUTLINE,
                            testTag = if (clear) "debt_thank_you_button_${d.id}" else "debt_remind_button_${d.id}",
                            onClick = {
                                smsDraftOverride = null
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${FormatUtils.formatDate(p.date)} · ${FormatUtils.METHOD_LABEL[p.method] ?: p.method}${p.account?.let { " · $it" } ?: ""}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.5.sp,
                                                color = c.ink700
                                            )
                                            if (p.interestPaidPaise > 0L || p.lateFeePaidPaise > 0L || p.paidOnBehalfOfBorrower) {
                                                Text(
                                                    text = buildString {
                                                        append("P: ${MemberExpenseReportEngine.formatMinorUnits(p.principalPaidPaise)}")
                                                        if (p.interestPaidPaise > 0L) append(" · Int: ${MemberExpenseReportEngine.formatMinorUnits(p.interestPaidPaise)}")
                                                        if (p.lateFeePaidPaise > 0L) append(" · Fee: ${MemberExpenseReportEngine.formatMinorUnits(p.lateFeePaidPaise)}")
                                                        if (p.paidOnBehalfOfBorrower) append(" · On behalf (Exp ₹0)")
                                                    },
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 10.sp,
                                                    color = c.brand700
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = MemberExpenseReportEngine.formatMinorUnits(p.totalCashOutPaise),
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = c.ink900
                                            )
                                            IconButton(
                                                onClick = { viewModel.requestDeleteDebtPayment(paymentId = p.id, debtId = d.id) },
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
                    if (isMediatorLoan && kind == "payable" && editId == null && createLinkedBorrowerLoan && borrowerName.isBlank()) {
                        viewModel.showToast("Enter the borrower's name for the linked Receivable loan", com.example.viewmodel.ToastKind.ERROR)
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
                        affectAccountBalance = affectAccountBalance,
                        hasInterest = hasInterest,
                        lenderType = if (hasInterest) lenderType else null,
                        interestRate = interestRate.toDoubleOrNull() ?: 0.0,
                        ratePeriod = ratePeriod,
                        interestMethod = interestMethod,
                        durationMonths = durationMonths.toIntOrNull(),
                        isMediatorLoan = isMediatorLoan,
                        linkedDebtId = linkedDebtId,
                        borrowerName = borrowerName,
                        borrowerPhone = borrowerPhone,
                        createLinkedBorrowerLoan = isMediatorLoan && kind == "payable" && editId == null && createLinkedBorrowerLoan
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
                    autoCapitalize = false,
                    trailingIcon = {
                        ContactPickerIconButton(
                            onClick = launchDebtContactPicker,
                            testTag = "debt_pick_contact_btn"
                        )
                    }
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
        // Interest-Bearing Loan Section
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Has Interest?",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "Track bank/group/private loan rate, period & Principal vs Interest split",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600
                    )
                }
                Switch(
                    checked = hasInterest,
                    onCheckedChange = { hasInterest = it },
                    modifier = Modifier.testTag("debt_has_interest_switch")
                )
            }
            if (hasInterest) {
                Spacer(modifier = Modifier.height(10.dp))
                PocketField(label = "Lender Type") {
                    PocketSelect(
                        value = lenderType,
                        onValueChange = { lenderType = it },
                        options = listOf("Bank", "Govt Group", "Local Group", "Individual")
                            .map { SelectOption(it, it) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PocketField(label = "Interest Rate (%)", modifier = Modifier.weight(1f)) {
                        PocketMoneyInput(
                            value = interestRate,
                            onValueChange = { interestRate = it },
                            placeholder = "e.g. 12"
                        )
                    }
                    PocketField(label = "Duration (months)", modifier = Modifier.weight(1f)) {
                        PocketInput(
                            value = durationMonths,
                            onValueChange = { raw -> durationMonths = raw.filter { it.isDigit() }.take(3) },
                            placeholder = "e.g. 24",
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        )
                    }
                }
                PocketField(label = "Rate Period") {
                    SegmentedControl(
                        value = ratePeriod,
                        onChange = { ratePeriod = it },
                        options = listOf(
                            SegmentOption("yearly", "Per Year"),
                            SegmentOption("monthly", "Per Month")
                        )
                    )
                }
                PocketField(label = "Calculation Method") {
                    SegmentedControl(
                        value = interestMethod,
                        onChange = { interestMethod = it },
                        options = listOf(
                            SegmentOption("reducing", "Reducing Balance"),
                            SegmentOption("flat", "Flat Rate")
                        )
                    )
                }
            }
        }

        // Mediator / Back-to-Back Loan Section
        WellBox(padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mediator / Pass-Through Loan",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = c.ink900
                    )
                    Text(
                        text = "Link a Lender Payable loan ↔ Borrower Receivable loan (zero fake expense)",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        color = c.ink600
                    )
                }
                Switch(
                    checked = isMediatorLoan,
                    onCheckedChange = { isMediatorLoan = it },
                    modifier = Modifier.testTag("debt_is_mediator_switch")
                )
            }
            if (isMediatorLoan) {
                Spacer(modifier = Modifier.height(10.dp))
                if (kind == "payable" && editId == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-create paired Receivable Loan",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = c.ink900,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = createLinkedBorrowerLoan,
                            onCheckedChange = { createLinkedBorrowerLoan = it },
                            modifier = Modifier.testTag("debt_auto_create_linked_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (kind == "payable" && editId == null && createLinkedBorrowerLoan) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PocketField(label = "Borrower Name", modifier = Modifier.weight(1f)) {
                            PocketInput(
                                value = borrowerName,
                                onValueChange = { borrowerName = it },
                                placeholder = "Actual borrower",
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                            )
                        }
                        PocketField(label = "Borrower Phone", modifier = Modifier.weight(1f)) {
                            PocketInput(
                                value = borrowerPhone,
                                onValueChange = { borrowerPhone = it },
                                placeholder = "+91...",
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                                autoCapitalize = false,
                                trailingIcon = {
                                    ContactPickerIconButton(
                                        onClick = launchBorrowerContactPicker,
                                        testTag = "debt_borrower_pick_contact_btn"
                                    )
                                }
                            )
                        }
                    }
                } else {
                    val candidateDebts = state.debts.filter { it.id != editId && it.kind != kind }
                    PocketField(label = "Link to Existing Paired Loan") {
                        PocketSelect(
                            value = linkedDebtId,
                            onValueChange = { newLinkId ->
                                linkedDebtId = newLinkId
                                candidateDebts.find { it.id == newLinkId }?.let { other ->
                                    if (borrowerName.isBlank()) borrowerName = other.partyName
                                }
                            },
                            options = listOf(SelectOption<Int?>(null, "None (not linked yet)")) +
                                candidateDebts.map { other ->
                                    SelectOption<Int?>(
                                        other.id,
                                        "${other.partyName} · ${if (other.kind == "receivable") "Receivable" else "Payable"} (${FormatUtils.money(other.remaining)})"
                                    )
                                }
                        )
                    }
                }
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

    // Record Payment Modal (supports Principal / Interest / Late Fee split & Mediator on-behalf payment)
    val payTarget = payFor
    val showInterestSplit = payTarget != null && (payTarget.hasInterest || payTarget.isMediatorLoan || payTarget.kind == "payable")
    val principalPaiseInput = MemberExpenseReportEngine.toMinorUnits(payAmount.toDoubleOrNull() ?: 0.0)
    val interestPaiseInput = if (showInterestSplit) MemberExpenseReportEngine.toMinorUnits(payInterestAmount.toDoubleOrNull() ?: 0.0) else 0L
    val lateFeePaiseInput = if (showInterestSplit) MemberExpenseReportEngine.toMinorUnits(payLateFeeAmount.toDoubleOrNull() ?: 0.0) else 0L
    val totalCashOutPaiseInput = principalPaiseInput + interestPaiseInput + lateFeePaiseInput
    val isMediatorPayable = payTarget != null && payTarget.kind == "payable" && (payTarget.isMediatorLoan || payTarget.linkedDebtId != null)
    val mediatorBorrowerLabel = payTarget?.linkedDebtPartyName ?: payTarget?.borrowerName ?: "Borrower"

    PocketModal(
        open = payTarget != null,
        onClose = { payFor = null },
        title = if (payTarget?.kind == "receivable") "Record collection" else "Record repayment",
        sub = payTarget?.let { "${it.partyName} · Left ${FormatUtils.money(it.remaining)}" },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { payFor = null })
            PocketBtn(
                text = if (totalCashOutPaiseInput > 0L) "Record ${MemberExpenseReportEngine.formatMinorUnits(totalCashOutPaiseInput)}" else "Record",
                testTag = "debt_payment_confirm_btn",
                onClick = {
                    val target = payTarget ?: return@PocketBtn
                    if (!isValidYmdDate(payDate)) {
                        viewModel.showToast("Please enter a valid payment date (YYYY-MM-DD)", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (totalCashOutPaiseInput <= 0L) {
                        viewModel.showToast("Enter a principal, interest, or late fee amount", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val principalDouble = principalPaiseInput / 100.0
                    val interestDouble = interestPaiseInput / 100.0
                    val lateFeeDouble = lateFeePaiseInput / 100.0
                    val isReceivableCollection = target.kind == "receivable"
                    var confirmedForwardTargetId: Int? = null
                    var confirmedForwardAmountDouble: Double? = null
                    if (isReceivableCollection && forwardEnabled) {
                        val srcId = payAccountId
                        if (srcId == null || srcId <= 0) {
                            viewModel.showToast(context.getString(com.example.R.string.forward_debt_no_source_account), com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        val eligibleTargets = state.accounts.filter {
                            com.example.viewmodel.ForwardDebtToLoanHelper.isEligibleTarget(it, srcId)
                        }
                        if (eligibleTargets.isEmpty()) {
                            viewModel.showToast(context.getString(com.example.R.string.forward_debt_no_eligible_accounts), com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        val chosenTarget = eligibleTargets.find { it.id == forwardTargetAccountId }
                        if (chosenTarget == null) {
                            viewModel.showToast(context.getString(com.example.R.string.forward_debt_error_missing_target), com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        if (chosenTarget.id == srcId) {
                            viewModel.showToast(context.getString(com.example.R.string.forward_debt_error_self_transfer), com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        val fwdPaise = MemberExpenseReportEngine.toMinorUnits(forwardAmountText.toDoubleOrNull() ?: 0.0)
                        if (fwdPaise <= 0L || fwdPaise > totalCashOutPaiseInput) {
                            viewModel.showToast(context.getString(com.example.R.string.forward_debt_error_invalid_amount), com.example.viewmodel.ToastKind.ERROR)
                            return@PocketBtn
                        }
                        confirmedForwardTargetId = chosenTarget.id
                        confirmedForwardAmountDouble = fwdPaise / 100.0
                    }
                    val settlesFullBalance = target.remaining > 0.5 && principalDouble >= target.remaining - 0.5
                    val newSettledTotal = target.paid + principalDouble
                    val recordedDate = payDate
                    viewModel.recordDebtPayment(
                        debtId = target.id,
                        amount = totalCashOutPaiseInput / 100.0,
                        method = payMethod,
                        accountId = payAccountId,
                        date = recordedDate,
                        note = payNote,
                        principalPaid = principalDouble,
                        interestPaid = interestDouble,
                        lateFeePaid = lateFeeDouble,
                        paidOnBehalfOfBorrower = isMediatorPayable && payOnBehalfOfBorrower,
                        forwardToAccountId = confirmedForwardTargetId,
                        forwardAmount = confirmedForwardAmountDouble
                    )
                    payFor = null
                    if (settlesFullBalance) {
                        val receiptDraft = ReminderDraftContext(
                            recipientName = target.partyName,
                            phone = target.phone.orEmpty(),
                            amount = newSettledTotal,
                            dueDate = target.dueDate,
                            purpose = target.reason,
                            isOverdue = false,
                            isDueToday = false,
                            isPayable = target.kind != "receivable",
                            debtId = target.id,
                            isSettled = true,
                            settledAmount = newSettledTotal,
                            settledDate = recordedDate
                        )
                        settledPromptDebt = target to receiptDraft
                    }
                }
            )
        }
    ) {
        if (showInterestSplit) {
            PocketField(
                label = "Principal Paid (reduces loan)",
                hint = "Enter 0 for an interest-only payment"
            ) {
                PocketMoneyInput(value = payAmount, onValueChange = { payAmount = it }, placeholder = "0")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PocketField(label = "Interest Paid", modifier = Modifier.weight(1f)) {
                    PocketMoneyInput(value = payInterestAmount, onValueChange = { payInterestAmount = it }, placeholder = "0")
                }
                PocketField(label = "Late Fee (opt.)", modifier = Modifier.weight(1f)) {
                    PocketMoneyInput(value = payLateFeeAmount, onValueChange = { payLateFeeAmount = it }, placeholder = "0")
                }
            }
            WellBox(padding = 10.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Cash Outflow",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = c.ink700
                    )
                    Text(
                        text = MemberExpenseReportEngine.formatMinorUnits(totalCashOutPaiseInput),
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.brand700
                    )
                }
                if (interestPaiseInput > 0L || lateFeePaiseInput > 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isMediatorPayable && payOnBehalfOfBorrower) {
                            "Expense = ₹0 · Interest & late fee added to $mediatorBorrowerLabel's recoverable balance"
                        } else {
                            "Interest auto-logged as Loan Interest expense · Principal reduces debt only"
                        },
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = c.brand700
                    )
                }
            }
            if (isMediatorPayable) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.brand50)
                        .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .clickable { payOnBehalfOfBorrower = !payOnBehalfOfBorrower }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = payOnBehalfOfBorrower,
                        onCheckedChange = { payOnBehalfOfBorrower = it },
                        modifier = Modifier.testTag("debt_paid_on_behalf_checkbox")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Paid from my pocket on behalf of $mediatorBorrowerLabel",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = c.ink900
                        )
                        Text(
                            text = "Deducts full cash from your bank, keeps Expense = ₹0, and adds interest/late fee to $mediatorBorrowerLabel's receivable.",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }
            }
        } else {
            PocketField(label = "Amount") {
                PocketMoneyInput(value = payAmount, onValueChange = { payAmount = it })
            }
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
            hint = if (payTarget?.kind == "receivable") "Credited to this account" else "Deducted from this account"
        ) {
            PocketSelect(
                value = payAccountId,
                onValueChange = { newAccId ->
                    payAccountId = newAccId
                    if (forwardTargetAccountId == newAccId) {
                        forwardTargetAccountId = null
                    }
                },
                options = listOf(SelectOption<Int?>(null, "Without an account")) +
                    state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
        if (payTarget?.kind == "receivable") {
            LaunchedEffect(totalCashOutPaiseInput, forwardEnabled, forwardAmountEdited) {
                if (forwardEnabled && !forwardAmountEdited) {
                    forwardAmountText = when {
                        totalCashOutPaiseInput <= 0L -> ""
                        totalCashOutPaiseInput % 100L == 0L -> (totalCashOutPaiseInput / 100L).toString()
                        else -> String.format(java.util.Locale.US, "%.2f", totalCashOutPaiseInput / 100.0)
                    }
                }
            }
            ForwardDebtToLoanSection(
                enabled = forwardEnabled,
                onToggle = { turnOn ->
                    forwardEnabled = turnOn
                    if (turnOn) {
                        if (!forwardAmountEdited || forwardAmountText.isBlank()) {
                            forwardAmountText = when {
                                totalCashOutPaiseInput <= 0L -> ""
                                totalCashOutPaiseInput % 100L == 0L -> (totalCashOutPaiseInput / 100L).toString()
                                else -> String.format(java.util.Locale.US, "%.2f", totalCashOutPaiseInput / 100.0)
                            }
                            forwardAmountEdited = false
                        }
                        if (forwardTargetAccountId == null || forwardTargetAccountId == payAccountId) {
                            forwardTargetAccountId = state.accounts.firstOrNull {
                                com.example.viewmodel.ForwardDebtToLoanHelper.isEligibleTarget(it, payAccountId)
                            }?.id
                        }
                    }
                },
                sourceAccountId = payAccountId,
                allAccounts = state.accounts,
                targetAccountId = forwardTargetAccountId,
                onTargetAccountChange = { forwardTargetAccountId = it },
                forwardAmountText = forwardAmountText,
                onForwardAmountChange = {
                    forwardAmountText = it
                    forwardAmountEdited = true
                },
                collectedTotalPaise = totalCashOutPaiseInput
            )
        }
        PocketField(label = "Note (optional)") {
            PocketInput(value = payNote, onValueChange = { payNote = it }, placeholder = "e.g. Monthly installment")
        }
    }

    // Multi-Language Payment Reminder / Thank You Receipt Preview Modal (Receivables & Debts)
    val debtReminderDraft = smsDraftOverride ?: smsFor?.let { d ->
        val isSettled = d.remaining < 0.5
        val settledAmt = if (d.paid > 0.0) d.paid else d.amount
        val latestPayDate = d.payments.maxByOrNull { it.date }?.date ?: FormatUtils.todayStr()
        ReminderDraftContext(
            recipientName = d.partyName,
            phone = d.phone.orEmpty(),
            amount = if (isSettled) settledAmt else d.remaining,
            dueDate = d.dueDate,
            purpose = d.reason,
            isOverdue = if (isSettled) false else d.isOverdue,
            isDueToday = if (isSettled) false else d.daysLeft == 0,
            isPayable = d.kind != "receivable",
            debtId = d.id,
            isSettled = isSettled,
            settledAmount = settledAmt,
            settledDate = if (isSettled) latestPayDate else null
        )
    }
    PaymentReminderPreviewModal(
        draft = debtReminderDraft,
        state = state,
        viewModel = viewModel,
        onClose = {
            smsFor = null
            smsDraftOverride = null
        },
        onSend = { finalPhone, finalMessage, viaWhatsApp ->
            val targetDebt = smsFor ?: return@PaymentReminderPreviewModal
            val latestDebt = state.debts.find { it.id == targetDebt.id } ?: targetDebt
            viewModel.sendNativeReminder(
                context = context,
                debt = latestDebt,
                message = finalMessage,
                viaWhatsApp = viaWhatsApp,
                overridePhone = finalPhone
            )
            smsFor = null
            smsDraftOverride = null
        }
    )

    // Quick Post-Settlement Prompt ("Send Thank You Receipt")
    PostSettlementReceiptPromptModal(
        draft = settledPromptDebt?.second,
        onDismiss = { settledPromptDebt = null },
        onSendThankYou = {
            val target = settledPromptDebt ?: return@PostSettlementReceiptPromptModal
            settledPromptDebt = null
            smsFor = target.first
            smsDraftOverride = target.second
        }
    )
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
    var splitDraftOverride by remember { mutableStateOf<ReminderDraftContext?>(null) }
    var settledPromptSplit by remember { mutableStateOf<Triple<GroupDetail, ParticipantDetail, ReminderDraftContext>?>(null) }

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
    var gPeoplePctInputs by remember { mutableStateOf(listOf("50", "50")) }

    // Add / Edit Expense modal state
    var expenseFor by remember { mutableStateOf<GroupDetail?>(null) }
    var editExpenseId by remember { mutableStateOf<Int?>(null) }
    var exTitle by remember { mutableStateOf("") }
    var exAmount by remember { mutableStateOf("") }
    var exPaidBy by remember { mutableStateOf<Int?>(null) }
    var exAccount by remember { mutableStateOf<Int?>(null) }
    var exAffectAccountBalance by remember { mutableStateOf(true) }
    var exCategory by remember { mutableStateOf<Int?>(null) }
    var exNote by remember { mutableStateOf("") }
    var exSplitMode by remember { mutableStateOf("equal") } // equal, percentage, exclude
    var exIncludedMap by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    var exPercentInputMap by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var showRawSettlementsMap by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }

    fun formatPaiseInput(paise: Long): String {
        val absP = abs(paise)
        val major = absP / 100L
        val minor = absP % 100L
        return if (minor == 0L) major.toString() else "$major.${minor.toString().padStart(2, '0')}"
    }

    fun openCreateExpense(g: GroupDetail) {
        expenseFor = g
        editExpenseId = null
        exTitle = ""
        exAmount = ""
        exNote = ""
        exPaidBy = g.participants.find { it.isSelf }?.id ?: g.participants.firstOrNull()?.id
        exAccount = state.accounts.firstOrNull()?.id
        exAffectAccountBalance = exAccount != null
        exCategory = null
        exSplitMode = "equal"
        exIncludedMap = g.participants.associate { it.id to true }
        exPercentInputMap = g.participants.associate { it.id to "" }
    }

    fun openEditExpense(g: GroupDetail, e: GroupExpenseDetail) {
        expenseFor = g
        editExpenseId = e.id
        exTitle = e.title
        exAmount = formatPaiseInput(e.amountPaise)
        exNote = e.note.orEmpty()
        exPaidBy = e.resolvedPaidByParticipantId ?: e.entity.paidByParticipantId
            ?: g.participants.find { it.isSelf }?.id ?: g.participants.firstOrNull()?.id
        exAccount = e.entity.accountId
        exAffectAccountBalance = e.paidByIsSelf && e.affectAccountBalance && e.entity.accountId != null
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
    var stToParticipantId by remember { mutableStateOf<Int?>(null) }
    var stAmount by remember { mutableStateOf("") }
    var stDirection by remember { mutableStateOf("received") } // received, paid, peer
    var stMethod by remember { mutableStateOf("upi") }
    var stAccountId by remember { mutableStateOf<Int?>(null) }

    fun openSettleFromLine(
        g: GroupDetail,
        fromId: Int,
        fromIsSelf: Boolean,
        toId: Int,
        toIsSelf: Boolean,
        amountPaise: Long
    ) {
        settleFor = g
        stAmount = formatPaiseInput(amountPaise)
        stMethod = "upi"
        when {
            fromIsSelf -> {
                stDirection = "paid"
                stParticipantId = toId
                stToParticipantId = null
                stAccountId = state.accounts.firstOrNull()?.id
            }
            toIsSelf -> {
                stDirection = "received"
                stParticipantId = fromId
                stToParticipantId = null
                stAccountId = state.accounts.firstOrNull()?.id
            }
            else -> {
                stDirection = "peer"
                stParticipantId = fromId
                stToParticipantId = toId
                stAccountId = null
            }
        }
    }

    // Add Member modal state
    var addMemberFor by remember { mutableStateOf<GroupDetail?>(null) }
    var newMemName by remember { mutableStateOf("") }
    var newMemPhone by remember { mutableStateOf("") }
    var newMemShare by remember { mutableStateOf("") }
    val launchMemberContactPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedPhone.isNotBlank()) {
            newMemPhone = pickedPhone
        }
        if (newMemName.isBlank() && pickedName.isNotBlank()) {
            newMemName = pickedName
        }
    }

    val totalExpensePaise = state.groups.sumOf { it.totalExpensePaise }
    val totalYouGetBackPaise = state.groups.sumOf { it.youGetBackPaise }
    val totalYouOwePaise = state.groups.sumOf { it.youOwePaise }
    val totalUnsettledPaise = state.groups.sumOf { it.unsettledPaise }
    val shown = if (tab == "unsettled") state.groups.filter { it.unsettledPaise > 50L } else state.groups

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
                    gPeoplePctInputs = listOf("50", "50")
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
                        ?: state.groups.firstOrNull { it.unsettledPaise > 50L }
                        ?: state.groups.firstOrNull()
                    if (targetGroup == null) {
                        viewModel.showToast("Create a group expense first to settle up", com.example.viewmodel.ToastKind.INFO)
                    } else {
                        val firstLine = targetGroup.netPairwiseSettlements.firstOrNull()
                        if (firstLine != null) {
                            openSettleFromLine(
                                g = targetGroup,
                                fromId = firstLine.fromParticipantId,
                                fromIsSelf = firstLine.fromIsSelf,
                                toId = firstLine.toParticipantId,
                                toIsSelf = firstLine.toIsSelf,
                                amountPaise = firstLine.amountPaise
                            )
                        } else {
                            settleFor = targetGroup
                            val otherMember = targetGroup.participants.find { !it.isSelf }
                                ?: targetGroup.participants.firstOrNull()
                            stParticipantId = otherMember?.id
                            stToParticipantId = null
                            stAmount = ""
                            stDirection = "received"
                            stMethod = "upi"
                            stAccountId = state.accounts.firstOrNull()?.id
                        }
                    }
                }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Overall You Get Back vs You Owe cards
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "You get back",
                value = MemberExpenseReportEngine.formatMinorUnits(totalYouGetBackPaise, compact = true),
                sub = if (totalYouGetBackPaise > 0L) "Owed to you" else "No receivables",
                tone = BadgeTone.GOOD,
                modifier = Modifier
                    .weight(1f)
                    .testTag("split_summary_you_get_back")
            )
            StatCard(
                label = "You owe",
                value = MemberExpenseReportEngine.formatMinorUnits(totalYouOwePaise, compact = true),
                sub = if (totalYouOwePaise > 0L) "To pay others" else "All clear",
                tone = if (totalYouOwePaise > 0L) BadgeTone.BAD else BadgeTone.GOOD,
                modifier = Modifier
                    .weight(1f)
                    .testTag("split_summary_you_owe")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total group spend",
                value = MemberExpenseReportEngine.formatMinorUnits(totalExpensePaise, compact = true),
                sub = "${FormatUtils.bn(state.groups.size)} Groups",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Unsettled",
                value = MemberExpenseReportEngine.formatMinorUnits(totalUnsettledPaise, compact = true),
                sub = if (totalUnsettledPaise > 0L) "Still to settle" else "All settled",
                tone = if (totalUnsettledPaise > 0L) BadgeTone.WARN else BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }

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
                            Text(
                                text = MemberExpenseReportEngine.formatMinorUnits(g.totalExpensePaise, compact = true),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = c.ink900
                            )
                            Text(
                                text = when {
                                    g.myNetPaise > 50L -> "You get ${MemberExpenseReportEngine.formatMinorUnits(g.myNetPaise, compact = true)}"
                                    g.myNetPaise < -50L -> "You owe ${MemberExpenseReportEngine.formatMinorUnits(-g.myNetPaise, compact = true)}"
                                    else -> "You're settled"
                                },
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = if (g.myNetPaise >= -50L) c.brand600 else c.coral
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

                            // Smart Net vs Raw Settlement Summary Card
                            val showRawSettlements = showRawSettlementsMap[g.id] == true
                            val activeSettlementLines = if (showRawSettlements) {
                                g.rawPairwiseSettlements
                            } else {
                                g.netPairwiseSettlements
                            }
                            WellBox(padding = 12.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Settlement Summary",
                                            fontFamily = SoraFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = c.ink900
                                        )
                                        Text(
                                            text = if (showRawSettlements) "Raw un-netted obligations" else "Simplified net pairwise transfers",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.5.sp,
                                            color = c.ink600
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(c.paper200)
                                            .padding(2.dp)
                                            .testTag("split_settlement_mode_toggle_${g.id}"),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        listOf(false to "Net", true to "Raw").forEach { (rawMode, label) ->
                                            val active = showRawSettlements == rawMode
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(if (active) c.ink900 else Color.Transparent)
                                                    .clickable {
                                                        showRawSettlementsMap = showRawSettlementsMap.toMutableMap().apply {
                                                            put(g.id, rawMode)
                                                        }
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.5.sp,
                                                    color = if (active) Color.White else c.ink700
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Group-level You Get Back vs You Owe pills
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.brand50.copy(alpha = 0.75f))
                                            .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "You get",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = c.brand700
                                        )
                                        Text(
                                            text = MemberExpenseReportEngine.formatMinorUnits(g.youGetBackPaise),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = c.brand700
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (g.youOwePaise > 0L) c.coralSoft else c.paper100)
                                            .border(
                                                1.dp,
                                                if (g.youOwePaise > 0L) c.coral.copy(alpha = 0.3f) else c.ink900.copy(alpha = 0.08f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "You owe",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            color = if (g.youOwePaise > 0L) c.coral else c.ink600
                                        )
                                        Text(
                                            text = MemberExpenseReportEngine.formatMinorUnits(g.youOwePaise),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (g.youOwePaise > 0L) c.coral else c.ink700
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                if (activeSettlementLines.isEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "All settled up — no pending transfers in this group.",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            color = c.brand700
                                        )
                                        val settledPeers = g.participants.filter { !it.isSelf && (it.paidPaise > 50L || it.owedPaise > 50L) }
                                        if (g.expenses.isNotEmpty() && settledPeers.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                settledPeers.forEach { sp ->
                                                    PocketBtn(
                                                        text = "Send Thank You / Receipt · ${sp.name}",
                                                        size = BtnSize.XS,
                                                        variant = BtnVariant.PRIMARY,
                                                        testTag = "split_summary_receipt_${g.id}_${sp.id}",
                                                        onClick = {
                                                            splitDraftOverride = null
                                                            remindSplitTarget = g to sp
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        activeSettlementLines.forEach { line ->
                                            val amtLabel = MemberExpenseReportEngine.formatMinorUnits(line.amountPaise)
                                            val suffix = if (!showRawSettlements) " net" else ""
                                            val summaryText = when {
                                                line.fromIsSelf -> "You owe ${line.toName} $amtLabel$suffix"
                                                line.toIsSelf -> "${line.fromName} owes You $amtLabel$suffix"
                                                else -> "${line.fromName} owes ${line.toName} $amtLabel$suffix"
                                            }
                                            val lineAccent = when {
                                                line.fromIsSelf -> c.coral
                                                line.toIsSelf -> c.brand700
                                                else -> Color(0xFF9A6700)
                                            }
                                            val lineBg = when {
                                                line.fromIsSelf -> c.coralSoft.copy(alpha = 0.65f)
                                                line.toIsSelf -> c.brand50.copy(alpha = 0.7f)
                                                else -> c.amberGlow.copy(alpha = 0.14f)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(lineBg)
                                                    .border(1.dp, lineAccent.copy(alpha = 0.24f), RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = summaryText,
                                                        fontFamily = PlusJakartaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = lineAccent
                                                    )
                                                    Text(
                                                        text = when {
                                                            line.fromIsSelf -> "Pay ${line.toName} · updates your selected account"
                                                            line.toIsSelf -> "Collect from ${line.fromName} · updates your account"
                                                            else -> "Direct member transfer · your accounts unaffected"
                                                        },
                                                        fontFamily = PlusJakartaFontFamily,
                                                        fontSize = 10.sp,
                                                        color = c.ink600
                                                    )
                                                }
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (line.toIsSelf) {
                                                        val debtorPart = g.participants.find { it.id == line.fromParticipantId }
                                                        if (debtorPart != null) {
                                                            PocketBtn(
                                                                text = "Remind",
                                                                size = BtnSize.XS,
                                                                variant = BtnVariant.OUTLINE,
                                                                onClick = {
                                                                    splitDraftOverride = null
                                                                    remindSplitTarget = g to debtorPart
                                                                }
                                                            )
                                                        }
                                                    }
                                                    PocketBtn(
                                                        text = "Mark Settled",
                                                        size = BtnSize.XS,
                                                        variant = BtnVariant.INK,
                                                        testTag = "split_settle_line_${g.id}_${line.fromParticipantId}_${line.toParticipantId}",
                                                        onClick = {
                                                            openSettleFromLine(
                                                                g = g,
                                                                fromId = line.fromParticipantId,
                                                                fromIsSelf = line.fromIsSelf,
                                                                toId = line.toParticipantId,
                                                                toIsSelf = line.toIsSelf,
                                                                amountPaise = line.amountPaise
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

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
                                            gPeoplePctInputs = g.participants.map { p ->
                                                if (p.sharePercent > 0.0) formatSplitPct(p.sharePercent) else ""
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
                                            newMemName = ""; newMemPhone = ""; newMemShare = ""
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
                                                    onClick = {
                                                        splitDraftOverride = null
                                                        remindSplitTarget = g to p
                                                    }
                                                )
                                            }
                                            PocketBtn(
                                                text = "Settle",
                                                size = BtnSize.XS,
                                                variant = BtnVariant.INK,
                                                onClick = {
                                                    if (p.isSelf) {
                                                        val topCreditor = g.netPairwiseSettlements.firstOrNull { it.fromIsSelf }
                                                        if (topCreditor != null) {
                                                            openSettleFromLine(
                                                                g = g,
                                                                fromId = topCreditor.fromParticipantId,
                                                                fromIsSelf = true,
                                                                toId = topCreditor.toParticipantId,
                                                                toIsSelf = false,
                                                                amountPaise = topCreditor.amountPaise
                                                            )
                                                        } else {
                                                            val creditor = g.participants.firstOrNull { !it.isSelf && it.netPaise > 0L }
                                                                ?: g.participants.firstOrNull { !it.isSelf }
                                                            settleFor = g
                                                            stParticipantId = creditor?.id ?: p.id
                                                            stToParticipantId = null
                                                            stAmount = formatPaiseInput(-p.netPaise)
                                                            stDirection = "paid"
                                                            stMethod = "upi"
                                                            stAccountId = state.accounts.firstOrNull()?.id
                                                        }
                                                    } else {
                                                        settleFor = g
                                                        stParticipantId = p.id
                                                        stToParticipantId = null
                                                        stAmount = formatPaiseInput(-p.netPaise)
                                                        stDirection = "received"
                                                        stMethod = "upi"
                                                        stAccountId = state.accounts.firstOrNull()?.id
                                                    }
                                                }
                                            )
                                        }
                                    } else if (!p.isSelf && abs(p.net) <= 0.5 && (p.paid > 0.5 || p.owed > 0.5)) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PocketBtn(
                                                text = "Send Thank You / Receipt",
                                                size = BtnSize.XS,
                                                variant = BtnVariant.PRIMARY,
                                                testTag = "split_receipt_member_${p.id}",
                                                onClick = {
                                                    splitDraftOverride = null
                                                    remindSplitTarget = g to p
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
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = e.title,
                                                        fontFamily = PlusJakartaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = c.ink900
                                                    )
                                                    PocketBadge(
                                                        text = if (e.paidByIsSelf) "Paid by You" else "Paid by ${e.paidByName ?: "Member"}",
                                                        tone = if (e.paidByIsSelf) BadgeTone.GOOD else BadgeTone.WARN
                                                    )
                                                    PocketBadge(
                                                        text = splitModeBadge,
                                                        tone = if (e.splitMode == "percentage") BadgeTone.BRAND else if (excludedCount > 0) BadgeTone.WARN else BadgeTone.NEUTRAL
                                                    )
                                                }
                                                val accountMeta = when {
                                                    !e.paidByIsSelf -> "External payer · accounts unchanged"
                                                    e.affectAccountBalance && !e.accountName.isNullOrBlank() -> "From ${e.accountName}"
                                                    else -> "No account deducted"
                                                }
                                                Text(
                                                    text = "$accountMeta · ${FormatUtils.shortDate(e.date)}",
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
                                                    text = MemberExpenseReportEngine.formatMinorUnits(e.amountPaise),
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
                                                    onClick = { viewModel.requestDeleteGroupExpense(e.id) },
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
                                                                "${ms.participantName}: ${MemberExpenseReportEngine.formatMinorUnits(ms.amountPaise)} (${formatSplitPct(ms.percent)}%)"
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

                                        if (e.obligationLines.isNotEmpty()) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(c.paper50)
                                                    .border(1.dp, c.ink900.copy(alpha = 0.06f), RoundedCornerShape(9.dp))
                                                    .padding(horizontal = 9.dp, vertical = 7.dp),
                                                verticalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                e.obligationLines.forEach { ob ->
                                                    val obAmt = MemberExpenseReportEngine.formatMinorUnits(ob.amountPaise)
                                                    val obLabel = when {
                                                        ob.debtorIsSelf -> "You owe ${ob.creditorName} $obAmt"
                                                        ob.creditorIsSelf -> "${ob.debtorName} owes You $obAmt"
                                                        else -> "${ob.debtorName} owes ${ob.creditorName} $obAmt"
                                                    }
                                                    val obColor = when {
                                                        ob.debtorIsSelf -> c.coral
                                                        ob.creditorIsSelf -> c.brand700
                                                        else -> c.ink700
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = obLabel,
                                                            fontFamily = PlusJakartaFontFamily,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 11.sp,
                                                            color = obColor,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(999.dp))
                                                                .background(obColor.copy(alpha = 0.1f))
                                                                .border(1.dp, obColor.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                                                .clickable {
                                                                    openSettleFromLine(
                                                                        g = g,
                                                                        fromId = ob.debtorParticipantId,
                                                                        fromIsSelf = ob.debtorIsSelf,
                                                                        toId = ob.creditorParticipantId,
                                                                        toIsSelf = ob.creditorIsSelf,
                                                                        amountPaise = ob.amountPaise
                                                                    )
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                        ) {
                                                            Text(
                                                                text = "Settle",
                                                                fontFamily = PlusJakartaFontFamily,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 10.sp,
                                                                color = obColor
                                                            )
                                                        }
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
                                    val settleTitle = when (st.direction) {
                                        "received" -> "Received from ${st.participantName}"
                                        "peer" -> "${st.participantName} paid ${st.toParticipantName ?: "Member"}"
                                        else -> "Paid to ${st.participantName}"
                                    }
                                    val settleColor = when (st.direction) {
                                        "received" -> c.brand600
                                        "peer" -> Color(0xFF9A6700)
                                        else -> c.coral
                                    }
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
                                                text = settleTitle,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.5.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${FormatUtils.formatDate(st.date)} · ${FormatUtils.methodLabel(st.method)}${
                                                    if (st.direction == "peer") " · External (accounts unchanged)"
                                                    else st.accountName?.let { " · $it" } ?: ""
                                                }",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 10.5.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Text(
                                            text = MemberExpenseReportEngine.formatMinorUnits(st.amountPaise),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = settleColor
                                        )
                                        IconButton(onClick = { viewModel.requestDeleteSettlement(st.id) }, modifier = Modifier.size(28.dp)) {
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
                                        val firstLine = g.netPairwiseSettlements.firstOrNull()
                                        if (firstLine != null) {
                                            openSettleFromLine(
                                                g = g,
                                                fromId = firstLine.fromParticipantId,
                                                fromIsSelf = firstLine.fromIsSelf,
                                                toId = firstLine.toParticipantId,
                                                toIsSelf = firstLine.toIsSelf,
                                                amountPaise = firstLine.amountPaise
                                            )
                                        } else {
                                            settleFor = g
                                            stParticipantId = g.participants.find { !it.isSelf }?.id ?: g.participants.firstOrNull()?.id
                                            stToParticipantId = null
                                            stDirection = "received"
                                            stAccountId = state.accounts.firstOrNull()?.id
                                            stAmount = ""
                                        }
                                    }
                                )
                                PocketBtn(
                                    text = "Delete group",
                                    size = BtnSize.SM,
                                    variant = BtnVariant.GHOST,
                                    onClick = { viewModel.requestDeleteSplitGroup(g.id) }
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
                            val eq = FinanceEngine.round2(100.0 / max(1, gPeople.size))
                            val eqText = formatSplitPct(eq)
                            gPeople = gPeople.map { it.copy(sharePercent = eq) }
                            gPeoplePctInputs = List(gPeople.size) { eqText }
                        }
                    )
                    PocketBtn(
                        text = "+ Add",
                        size = BtnSize.XS,
                        variant = BtnVariant.OUTLINE,
                        onClick = {
                            gPeople = gPeople + PocketManagerViewModel.ParticipantInput("", "", 0.0, false)
                            gPeoplePctInputs = gPeoplePctInputs + ""
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            gPeople.forEachIndexed { idx, p ->
                val pctStr = gPeoplePctInputs.getOrElse(idx) {
                    if (p.sharePercent > 0.0) formatSplitPct(p.sharePercent) else ""
                }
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
                        value = pctStr,
                        onValueChange = { v ->
                            val clean = sanitizePercentInput(v)
                            gPeoplePctInputs = gPeople.indices.map { i ->
                                if (i == idx) clean else gPeoplePctInputs.getOrElse(i) { "" }
                            }
                            gPeople = gPeople.mapIndexed { i, item ->
                                if (i == idx) item.copy(sharePercent = clean.toDoubleOrNull() ?: 0.0) else item
                            }
                        },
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

    // Add / Edit Expense Modal with Multi-Mode Split (Equal, Percentage %, Exclude Member) & Paid By Account Rule
    val modalGroup = expenseFor?.let { ef -> state.groups.find { it.id == ef.id } ?: ef }
    val modalParticipants = modalGroup?.participants ?: emptyList()
    val selectedPayerParticipant = modalParticipants.find { it.id == exPaidBy }
        ?: modalParticipants.find { it.isSelf }
    val isPayerSelf = selectedPayerParticipant?.isSelf ?: true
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
                    val effectiveAffect = isPayerSelf && exAffectAccountBalance && exAccount != null
                    val effectiveAccountId = if (effectiveAffect) exAccount else null
                    viewModel.saveGroupExpense(
                        editId = editExpenseId,
                        groupId = g.id,
                        title = exTitle,
                        amount = parsedExpenseAmt,
                        paidByParticipantId = exPaidBy,
                        accountId = effectiveAccountId,
                        categoryId = exCategory,
                        note = exNote,
                        splitMode = effectiveMode,
                        splitSharesJson = FinanceEngine.encodeExpenseSplitConfig(splitEntries),
                        affectAccountBalance = effectiveAffect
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
            PocketField(label = "Paid By (Who Paid)", modifier = Modifier.weight(1f)) {
                CustomizableDropdownField(
                    value = exPaidBy,
                    onValueChange = { newPayerId ->
                        exPaidBy = newPayerId
                        val nextPayer = modalParticipants.find { it.id == newPayerId }
                        if (nextPayer != null && !nextPayer.isSelf) {
                            exAffectAccountBalance = false
                            exAccount = null
                        }
                    },
                    options = modalParticipants.map {
                        SelectOption<Int?>(it.id, if (it.isSelf) "Me (You)" else it.name)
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
                            exAffectAccountBalance = false
                            exAccount = null
                            exIncludedMap = exIncludedMap.toMutableMap().apply { put(newId, true) }
                        }
                    },
                    testTag = "split_expense_paid_by_dropdown"
                )
            }
        }

        // Paid By Account Balance Guard (only shown for Me; hidden with info pill when another member paid)
        if (isPayerSelf) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.brand50.copy(alpha = 0.65f))
                    .border(1.dp, c.brand600.copy(alpha = 0.22f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Affect Account Balance",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = c.ink900
                    )
                    Text(
                        text = if (exAffectAccountBalance) "Deducts full bill from your selected account" else "Track split only — your accounts stay unchanged",
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.5.sp,
                        color = c.ink600
                    )
                }
                Switch(
                    checked = exAffectAccountBalance,
                    onCheckedChange = { enabled ->
                        exAffectAccountBalance = enabled
                        if (enabled && exAccount == null) {
                            exAccount = state.accounts.firstOrNull()?.id
                        }
                    },
                    modifier = Modifier.testTag("split_expense_affect_account_switch")
                )
            }
            if (exAffectAccountBalance) {
                PocketField(label = "Paid From Account") {
                    PocketSelect(
                        value = exAccount,
                        onValueChange = { exAccount = it },
                        options = state.accounts.map { SelectOption<Int?>(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") },
                        placeholder = "Choose source account"
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(c.amberGlow.copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFB4791B).copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = Color(0xFF9A6700),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Paid externally by ${selectedPayerParticipant?.name ?: "Member"} — your account balances will not be affected.",
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = c.ink900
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

        PocketField(label = "Note") {
            PocketInput(value = exNote, onValueChange = { exNote = it }, placeholder = "Details...")
        }
    }

    // Settle Modal (supports I received, I paid, and Peer-to-Peer member settlements)
    val activeSettleGroup = settleFor?.let { sf -> state.groups.find { it.id == sf.id } ?: sf }
    val settleGroupParticipants = activeSettleGroup?.participants ?: emptyList()
    PocketModal(
        open = activeSettleGroup != null,
        onClose = { settleFor = null },
        title = "Record settlement",
        sub = "Mark dues as paid between you and group members",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { settleFor = null })
            PocketBtn(
                text = "Record",
                testTag = "split_settle_confirm_button",
                onClick = {
                    val g = activeSettleGroup ?: return@PocketBtn
                    val pId = stParticipantId ?: return@PocketBtn
                    val enteredAmount = stAmount.toDoubleOrNull() ?: 0.0
                    if (enteredAmount <= 0.0) {
                        viewModel.showToast("Please enter a valid settlement amount", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    if (stDirection == "peer" && (stToParticipantId == null || stToParticipantId == pId)) {
                        viewModel.showToast("Select both paying and receiving members", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val participant = g.participants.find { it.id == pId }
                    val enteredPaise = MemberExpenseReportEngine.toMinorUnits(enteredAmount)
                    val settlesMember = stDirection != "peer" && participant != null && !participant.isSelf && when (stDirection) {
                        "received" -> participant.netPaise < -50L && (participant.netPaise + enteredPaise) >= -50L
                        "paid" -> participant.netPaise > 50L && (participant.netPaise - enteredPaise) <= 50L
                        else -> false
                    }
                    val priorDirPaise = g.settlements
                        .filter { it.entity.participantId == pId && it.direction == stDirection }
                        .sumOf { it.amountPaise }
                    val settledTotalPaise = when {
                        participant == null -> enteredPaise
                        stDirection == "paid" -> priorDirPaise + enteredPaise
                        else -> max(participant.owedPaise, priorDirPaise + enteredPaise)
                    }
                    val settledTotal = settledTotalPaise / 100.0
                    val today = FormatUtils.todayStr()
                    viewModel.recordGroupSettlement(
                        groupId = g.id,
                        participantId = pId,
                        amount = enteredAmount,
                        direction = stDirection,
                        method = stMethod,
                        accountId = if (stDirection == "peer") null else stAccountId,
                        toParticipantId = if (stDirection == "peer") stToParticipantId else null
                    )
                    settleFor = null
                    if (settlesMember && participant != null) {
                        val purposeNote = buildString {
                            append("Split share — ${g.name}")
                            if (!g.description.isNullOrBlank()) {
                                append(" (${g.description})")
                            }
                        }
                        val receiptDraft = ReminderDraftContext(
                            recipientName = participant.name,
                            phone = participant.phone.orEmpty(),
                            amount = settledTotal,
                            dueDate = null,
                            purpose = purposeNote,
                            isOverdue = false,
                            isDueToday = false,
                            isPayable = stDirection == "paid",
                            debtId = null,
                            splitGroupName = g.name,
                            isSettled = true,
                            settledAmount = settledTotal,
                            settledDate = today
                        )
                        settledPromptSplit = Triple(g, participant, receiptDraft)
                    }
                }
            )
        }
    ) {
        PocketField(label = "Settlement type") {
            SegmentedControl(
                value = stDirection,
                onChange = { nextDir ->
                    stDirection = nextDir
                    if (nextDir == "peer") {
                        stAccountId = null
                        val nonSelf = settleGroupParticipants.filter { !it.isSelf }
                        if (stParticipantId == null || settleGroupParticipants.find { it.id == stParticipantId }?.isSelf == true) {
                            stParticipantId = nonSelf.firstOrNull()?.id ?: settleGroupParticipants.firstOrNull()?.id
                        }
                        if (stToParticipantId == null || stToParticipantId == stParticipantId) {
                            stToParticipantId = nonSelf.firstOrNull { it.id != stParticipantId }?.id
                                ?: settleGroupParticipants.firstOrNull { it.id != stParticipantId }?.id
                        }
                    } else {
                        stToParticipantId = null
                    }
                },
                options = listOf(
                    SegmentOption("received", "I received"),
                    SegmentOption("paid", "I paid"),
                    SegmentOption("peer", "Member → Member")
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("split_settle_direction_selector")
            )
        }

        PocketField(label = if (stDirection == "peer") "Paid by (From member)" else "Member") {
            CustomizableDropdownField(
                value = stParticipantId,
                onValueChange = { nextId ->
                    stParticipantId = nextId
                    if (stDirection == "peer" && stToParticipantId == nextId) {
                        stToParticipantId = settleGroupParticipants.firstOrNull { it.id != nextId }?.id
                    }
                },
                options = settleGroupParticipants.map {
                    SelectOption<Int?>(it.id, if (it.isSelf) "Me (You)" else it.name)
                },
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

        if (stDirection == "peer") {
            PocketField(label = "Paid to (Receiving member)") {
                PocketSelect(
                    value = stToParticipantId,
                    onValueChange = { stToParticipantId = it },
                    options = settleGroupParticipants
                        .filter { it.id != stParticipantId }
                        .map { SelectOption<Int?>(it.id, if (it.isSelf) "Me (You)" else it.name) },
                    placeholder = "Select receiving member"
                )
            }
        }

        PocketField(label = "Amount") {
            PocketMoneyInput(value = stAmount, onValueChange = { stAmount = it })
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

        if (stDirection == "peer") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.amberGlow.copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFFB4791B).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = Color(0xFF9A6700),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Direct settlement between group members — your account balances will not be affected.",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink900
                )
            }
        } else {
            PocketField(
                label = if (stDirection == "received") "Deposit to account (optional)" else "Paid from account (optional)"
            ) {
                PocketSelect(
                    value = stAccountId,
                    onValueChange = { stAccountId = it },
                    options = listOf(SelectOption<Int?>(null, "Without an account")) +
                        state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
                )
            }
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
                    autoCapitalize = false,
                    trailingIcon = {
                        ContactPickerIconButton(
                            onClick = launchMemberContactPicker,
                            testTag = "split_member_pick_contact_btn"
                        )
                    }
                )
            }
            PocketField(label = "Share (%)", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = newMemShare,
                    onValueChange = { newMemShare = sanitizePercentInput(it) },
                    placeholder = "25",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    autoCapitalize = false
                )
            }
        }
    }

    // Multi-Language Payment Reminder / Thank You Receipt Preview Modal (Split & Share settlements)
    val splitReminderDraft = splitDraftOverride ?: remindSplitTarget?.let { (group, participant) ->
        val isSettled = abs(participant.netPaise) <= 50L
        val latestSettlement = group.settlements
            .filter { it.entity.participantId == participant.id || it.entity.toParticipantId == participant.id }
            .maxByOrNull { it.date }
        val settledAsPayable = isSettled && latestSettlement?.direction == "paid"
        val pendingAsPayable = !isSettled && participant.netPaise > 50L
        val totalDirSettledPaise = group.settlements
            .filter { it.entity.participantId == participant.id && it.direction == (latestSettlement?.direction ?: "received") }
            .sumOf { it.amountPaise }
        val settledAmtPaise = when {
            settledAsPayable && totalDirSettledPaise > 0L -> totalDirSettledPaise
            participant.owedPaise > 50L -> max(participant.owedPaise, totalDirSettledPaise)
            totalDirSettledPaise > 0L -> totalDirSettledPaise
            else -> participant.paidPaise
        }
        val settledAmt = settledAmtPaise / 100.0
        val settledDate = latestSettlement?.date ?: FormatUtils.todayStr()
        val purposeNote = buildString {
            append("Split share — ${group.name}")
            if (!group.description.isNullOrBlank()) {
                append(" (${group.description})")
            }
        }
        ReminderDraftContext(
            recipientName = participant.name,
            phone = participant.phone.orEmpty(),
            amount = if (isSettled) settledAmt else (abs(participant.netPaise) / 100.0),
            dueDate = null,
            purpose = purposeNote,
            isOverdue = false,
            isDueToday = false,
            isPayable = if (isSettled) settledAsPayable else pendingAsPayable,
            debtId = null,
            splitGroupName = group.name,
            isSettled = isSettled,
            settledAmount = settledAmt,
            settledDate = if (isSettled) settledDate else null
        )
    }
    PaymentReminderPreviewModal(
        draft = splitReminderDraft,
        state = state,
        viewModel = viewModel,
        onClose = {
            remindSplitTarget = null
            splitDraftOverride = null
        },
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
            splitDraftOverride = null
        }
    )

    // Quick Post-Settlement Prompt ("Send Thank You Receipt")
    PostSettlementReceiptPromptModal(
        draft = settledPromptSplit?.third,
        onDismiss = { settledPromptSplit = null },
        onSendThankYou = {
            val target = settledPromptSplit ?: return@PostSettlementReceiptPromptModal
            settledPromptSplit = null
            remindSplitTarget = target.first to target.second
            splitDraftOverride = target.third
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
    val launchReminderContactPicker = rememberContactPickerLauncher { _, pickedPhone ->
        if (pickedPhone.isNotBlank()) {
            phoneInput = pickedPhone
        }
    }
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

    val isSettledMode = draft?.isSettled == true
    val effectiveSettledAmt = draft?.let { if (it.settledAmount > 0.0) it.settledAmount else it.amount } ?: 0.0
    val effectiveSettledDate = draft?.settledDate?.trim()?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()

    val subtitleText = draft?.let { d ->
        buildString {
            append(d.recipientName)
            append(" · ")
            if (d.isSettled) {
                append("Settled ")
                append(FormatUtils.money(effectiveSettledAmt))
            } else {
                append(FormatUtils.money(d.amount))
            }
            if (!d.purpose.isNullOrBlank()) {
                append(" · ")
                append(d.purpose.trim())
            }
        }
    }

    PocketModal(
        open = draft != null,
        onClose = onClose,
        title = if (isSettledMode) "Payment Thank You & Receipt Preview" else "Payment Reminder Preview",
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
                        viewModel.showToast(
                            if (isSettledMode) "Thank You / Receipt message cannot be empty" else "Reminder message cannot be empty",
                            com.example.viewmodel.ToastKind.ERROR
                        )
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
                        viewModel.showToast(
                            if (isSettledMode) "Thank You / Receipt message cannot be empty" else "Reminder message cannot be empty",
                            com.example.viewmodel.ToastKind.ERROR
                        )
                        return@PocketBtn
                    }
                    onSend(cleanPhone, messageText.trim(), true)
                }
            )
        }
    ) {
        val currentDraft = draft ?: return@PocketModal

        // 1. Sender / Workspace Identity & Purpose / Settlement Summary Banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(
                    when {
                        currentDraft.isSettled -> c.brand50.copy(alpha = 0.85f)
                        senderIdentity.isBusinessWorkspace -> c.amberGlow.copy(alpha = 0.14f)
                        else -> c.brand50.copy(alpha = 0.7f)
                    }
                )
                .border(
                    1.dp,
                    when {
                        currentDraft.isSettled -> c.brand600.copy(alpha = 0.35f)
                        senderIdentity.isBusinessWorkspace -> c.amberGlow.copy(alpha = 0.35f)
                        else -> c.brand600.copy(alpha = 0.24f)
                    },
                    RoundedCornerShape(13.dp)
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                currentDraft.isSettled -> c.brand600
                                senderIdentity.isBusinessWorkspace -> Color(0xFFB4791B)
                                else -> c.brand600
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            currentDraft.isSettled -> Icons.Default.CheckCircle
                            senderIdentity.isBusinessWorkspace -> Icons.Default.Storefront
                            else -> Icons.Default.Person
                        },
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
                        if (currentDraft.isSettled) {
                            PocketBadge(text = "Settled Receipt", tone = BadgeTone.GOOD)
                        }
                        PocketBadge(
                            text = if (senderIdentity.isBusinessWorkspace) "Business / Shop" else "Personal",
                            tone = if (senderIdentity.isBusinessWorkspace) BadgeTone.WARN else BadgeTone.BRAND
                        )
                    }
                    if (!currentDraft.isSettled) {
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
            }

            if (currentDraft.isSettled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.paper50)
                            .border(1.dp, c.brand600.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "SETTLED TOTAL",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            color = c.ink600
                        )
                        Text(
                            text = FormatUtils.money(effectiveSettledAmt),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = c.brand700
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.paper50)
                            .border(1.dp, c.brand600.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "SETTLED DATE",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            color = c.ink600
                        )
                        Text(
                            text = FormatUtils.formatDate(effectiveSettledDate),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = c.ink900
                        )
                    }
                }
                if (!currentDraft.purpose.isNullOrBlank()) {
                    Text(
                        text = "Purpose: ${currentDraft.purpose.trim()}",
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = c.ink800
                    )
                }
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
                trailingIcon = {
                    ContactPickerIconButton(
                        onClick = launchReminderContactPicker,
                        testTag = "reminder_pick_contact_btn"
                    )
                },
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
                    text = if (currentDraft.isSettled) "RECEIPT LANGUAGE (8 OFFLINE TEMPLATES)" else "LANGUAGE (8 OFFLINE TEMPLATES)",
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
                text = when {
                    currentDraft.isSettled -> "RECEIPT STYLE & CUSTOM PRESETS"
                    currentDraft.isPayable -> "TEMPLATE & CUSTOM PRESETS"
                    else -> "TEMPLATE STYLE"
                },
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
            val visibleStyles = remember(currentDraft.isSettled) {
                if (currentDraft.isSettled) {
                    listOf(ReminderTemplateStyle.PERSONAL, ReminderTemplateStyle.BUSINESS)
                } else {
                    ReminderTemplateStyle.entries
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("reminder_style_chip_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleStyles.forEach { style ->
                    val isSelected = selectedCustomId == null && selectedStyle == style
                    val accent = when (style) {
                        ReminderTemplateStyle.PERSONAL -> c.brand600
                        ReminderTemplateStyle.BUSINESS -> Color(0xFF1D4ED8)
                        ReminderTemplateStyle.URGENT -> c.coral
                    }
                    val styleLabel = if (currentDraft.isSettled) {
                        when (style) {
                            ReminderTemplateStyle.PERSONAL -> "Personal Thank You"
                            ReminderTemplateStyle.BUSINESS -> "Business / Shop Receipt"
                            ReminderTemplateStyle.URGENT -> style.shortLabel
                        }
                    } else {
                        style.shortLabel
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
                            text = styleLabel,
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
            label = if (currentDraft.isSettled) "Editable Thank You / Receipt preview" else "Editable message preview",
            hint = "Tweak any wording before opening WhatsApp or SMS"
        ) {
            PocketInput(
                value = messageText,
                onValueChange = { messageText = it },
                placeholder = if (currentDraft.isSettled) "Write your thank you / receipt message..." else "Write your payment reminder message...",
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
                            placeholder = if (currentDraft.isSettled) "e.g. Shop Payment Receipt, Friendly Thanks" else "e.g. Monthly Shop Bill, Friendly Follow-up",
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
                            placeholder = if (currentDraft.isSettled) {
                                "Thank you {Recipient}, received {SettledAmount} on {SettledDate} at {Sender}..."
                            } else {
                                "Hi {Recipient}, please pay {Amount} to {Sender} for {Purpose}..."
                            },
                            singleLine = false,
                            autoCapitalize = false,
                            modifier = Modifier
                                .heightIn(min = 84.dp)
                                .testTag("custom_template_body_input")
                        )
                    }
                    val placeholderChips = if (currentDraft.isSettled) {
                        ReminderTemplates.SUPPORTED_RECEIPT_PLACEHOLDERS
                    } else {
                        ReminderTemplates.SUPPORTED_PLACEHOLDERS
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        placeholderChips.forEach { ph ->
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

@Composable
fun PostSettlementReceiptPromptModal(
    draft: ReminderDraftContext?,
    onDismiss: () -> Unit,
    onSendThankYou: () -> Unit
) {
    val c = PocketTheme.colors
    val settledAmt = draft?.let { if (it.settledAmount > 0.0) it.settledAmount else it.amount } ?: 0.0
    val settledDate = draft?.settledDate?.trim()?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()

    PocketModal(
        open = draft != null,
        onClose = onDismiss,
        title = "Payment Settled!",
        sub = draft?.let { "${it.recipientName} · Balance cleared (${FormatUtils.money(0.0)} remaining)" },
        footer = {
            PocketBtn(
                text = "Done / Later",
                variant = BtnVariant.GHOST,
                testTag = "post_settlement_dismiss_button",
                onClick = onDismiss
            )
            PocketBtn(
                text = "Send Thank You / Receipt",
                size = BtnSize.SM,
                variant = BtnVariant.PRIMARY,
                testTag = "post_settlement_send_receipt_button",
                onClick = onSendThankYou
            )
        }
    ) {
        val current = draft ?: return@PocketModal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.brand50.copy(alpha = 0.85f))
                .border(1.dp, c.brand600.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.brand600),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Settled",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Settled ${FormatUtils.money(settledAmt)}",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = c.ink900
                )
                Text(
                    text = "Date: ${FormatUtils.formatDate(settledDate)}${current.purpose?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink700,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = "Would you like to send ${current.recipientName} a quick Thank You message or payment receipt on WhatsApp or SMS in your preferred language?",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.5.sp,
            color = c.ink700
        )
    }
}
