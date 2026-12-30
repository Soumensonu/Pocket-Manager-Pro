package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.AccountBalance
import com.example.domain.CustomDropdownKeys
import com.example.domain.FormatUtils
import com.example.domain.TxRow
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import com.example.viewmodel.requestDeleteAccount
import com.example.viewmodel.requestDeletePerson
import com.example.viewmodel.requestDeleteTransaction
import java.util.Date
import kotlin.math.max

private val ACCOUNT_COLORS = listOf("#0b6b54", "#e2574c", "#e8a33d", "#7c3aed", "#0e7490", "#2b5049", "#be123c", "#1d4ed8")
private val ACCOUNT_ICONS = listOf("wallet", "banknote", "landmark", "smartphone", "credit-card")
private val ACCOUNT_TYPES = listOf("cash", "bank", "mobile", "wallet", "card")

private enum class AccountHistoryFilter(val key: String, val label: String) {
    ALL("all", "All"),
    MONEY_IN("in", "Money In"),
    MONEY_OUT("out", "Money Out"),
    TRANSFERS("transfers", "Transfers")
}

private data class AccountLedgerItem(
    val key: String,
    val date: String,
    val sortTimestamp: Long,
    val title: String,
    val subtitle: String,
    val note: String?,
    val badge: String,
    val badgeTone: BadgeTone,
    val amount: Double,
    val isCredit: Boolean,
    val isTransfer: Boolean,
    val iconName: String,
    val accentHex: String,
    val sourceTx: TxRow? = null
)

private fun buildAccountLedgerItems(
    accountId: Int,
    state: AppUiState
): List<AccountLedgerItem> {
    val items = ArrayList<AccountLedgerItem>()

    // 1. Standard Transactions & Transfers
    state.txs.forEach { t ->
        when (t.type) {
            "income" -> if (t.accountId == accountId) {
                val subParts = listOfNotNull(
                    t.parentName?.takeIf { it.isNotBlank() && it != t.categoryName },
                    t.personName?.takeIf { it.isNotBlank() } ?: t.party?.takeIf { it.isNotBlank() }
                )
                items.add(
                    AccountLedgerItem(
                        key = "tx_inc_${t.id}",
                        date = t.date,
                        sortTimestamp = t.entity.createdAt,
                        title = t.categoryName ?: t.party ?: "Income",
                        subtitle = subParts.joinToString(" · "),
                        note = t.note?.takeIf { it.isNotBlank() },
                        badge = "Income",
                        badgeTone = BadgeTone.GOOD,
                        amount = t.amount,
                        isCredit = true,
                        isTransfer = false,
                        iconName = t.categoryIcon.ifBlank { "arrow-down-left" },
                        accentHex = t.categoryColor.ifBlank { "#0b6b54" },
                        sourceTx = t
                    )
                )
            }

            "expense" -> if (t.accountId == accountId) {
                val subParts = listOfNotNull(
                    t.parentName?.takeIf { it.isNotBlank() && it != t.categoryName },
                    t.personName?.takeIf { it.isNotBlank() } ?: t.party?.takeIf { it.isNotBlank() }
                )
                items.add(
                    AccountLedgerItem(
                        key = "tx_exp_${t.id}",
                        date = t.date,
                        sortTimestamp = t.entity.createdAt,
                        title = t.categoryName ?: t.party ?: "Expense",
                        subtitle = subParts.joinToString(" · "),
                        note = t.note?.takeIf { it.isNotBlank() },
                        badge = "Expense",
                        badgeTone = BadgeTone.BAD,
                        amount = t.amount,
                        isCredit = false,
                        isTransfer = false,
                        iconName = t.categoryIcon.ifBlank { "arrow-up-right" },
                        accentHex = t.categoryColor.ifBlank { "#e2574c" },
                        sourceTx = t
                    )
                )
            }

            else -> {
                if (t.accountId == accountId) {
                    items.add(
                        AccountLedgerItem(
                            key = "tx_tr_out_${t.id}",
                            date = t.date,
                            sortTimestamp = t.entity.createdAt,
                            title = "Transfer to ${t.toAccountName ?: "Account"}",
                            subtitle = listOfNotNull(
                                t.personName?.takeIf { it.isNotBlank() } ?: t.party?.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            note = t.note?.takeIf { it.isNotBlank() },
                            badge = "Transfer Out",
                            badgeTone = BadgeTone.WARN,
                            amount = t.amount,
                            isCredit = false,
                            isTransfer = true,
                            iconName = "arrow-left-right",
                            accentHex = "#0e7490",
                            sourceTx = t
                        )
                    )
                }
                if (t.toAccountId == accountId) {
                    items.add(
                        AccountLedgerItem(
                            key = "tx_tr_in_${t.id}",
                            date = t.date,
                            sortTimestamp = t.entity.createdAt,
                            title = "Transfer from ${t.accountName ?: "Account"}",
                            subtitle = listOfNotNull(
                                t.personName?.takeIf { it.isNotBlank() } ?: t.party?.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            note = t.note?.takeIf { it.isNotBlank() },
                            badge = "Transfer In",
                            badgeTone = BadgeTone.BRAND,
                            amount = t.amount,
                            isCredit = true,
                            isTransfer = true,
                            iconName = "arrow-left-right",
                            accentHex = "#0b6b54",
                            sourceTx = t
                        )
                    )
                }
            }
        }
    }

    // 2. Goal Deposits & Withdrawals
    state.goals.forEach { goal ->
        goal.txns.forEach { g ->
            if (g.type == "deposit" && g.entity.fromAccountId == accountId) {
                items.add(
                    AccountLedgerItem(
                        key = "goal_dep_${g.id}",
                        date = g.date,
                        sortTimestamp = g.entity.createdAt,
                        title = "Goal Deposit · ${goal.name}",
                        subtitle = "Savings goal contribution",
                        note = g.note?.takeIf { it.isNotBlank() },
                        badge = "Goal Deposit",
                        badgeTone = BadgeTone.WARN,
                        amount = g.amount,
                        isCredit = false,
                        isTransfer = false,
                        iconName = goal.icon.ifBlank { "target" },
                        accentHex = goal.color.ifBlank { "#b45309" }
                    )
                )
            } else if (g.type == "withdraw" && g.entity.toAccountId == accountId) {
                items.add(
                    AccountLedgerItem(
                        key = "goal_wd_${g.id}",
                        date = g.date,
                        sortTimestamp = g.entity.createdAt,
                        title = "Goal Withdrawal · ${goal.name}",
                        subtitle = "Returned from savings goal",
                        note = g.note?.takeIf { it.isNotBlank() },
                        badge = "Goal Withdraw",
                        badgeTone = BadgeTone.GOOD,
                        amount = g.amount,
                        isCredit = true,
                        isTransfer = false,
                        iconName = goal.icon.ifBlank { "target" },
                        accentHex = "#0b6b54"
                    )
                )
            }
        }
    }

    // 3. Debts (Initial Disbursement + Debt Settlements)
    state.debts.forEach { debt ->
        if (debt.affectAccountBalance && debt.accountId == accountId) {
            val debtDate = FormatUtils.todayStr(Date(debt.entity.createdAt))
            val isReceivable = debt.kind == "receivable"
            items.add(
                AccountLedgerItem(
                    key = "debt_init_${debt.id}",
                    date = debtDate,
                    sortTimestamp = debt.entity.createdAt,
                    title = if (isReceivable) "Lent to ${debt.partyName}" else "Borrowed from ${debt.partyName}",
                    subtitle = if (isReceivable) "Receivable created" else "Payable recorded",
                    note = debt.reason?.takeIf { it.isNotBlank() },
                    badge = if (isReceivable) "Lent" else "Borrowed",
                    badgeTone = if (isReceivable) BadgeTone.BAD else BadgeTone.GOOD,
                    amount = debt.amount,
                    isCredit = !isReceivable,
                    isTransfer = false,
                    iconName = "hand-coins",
                    accentHex = if (isReceivable) "#e2574c" else "#0b6b54"
                )
            )
        }
        debt.payments.forEach { p ->
            if (p.entity.accountId == accountId) {
                val isReceivable = debt.kind == "receivable"
                items.add(
                    AccountLedgerItem(
                        key = "debt_pay_${p.id}",
                        date = p.date,
                        sortTimestamp = 0L,
                        title = if (isReceivable) "Debt Collected · ${debt.partyName}" else "Debt Repaid · ${debt.partyName}",
                        subtitle = "Via ${p.method.uppercase()}",
                        note = p.note?.takeIf { it.isNotBlank() },
                        badge = "Debt Settlement",
                        badgeTone = if (isReceivable) BadgeTone.GOOD else BadgeTone.BAD,
                        amount = p.amount,
                        isCredit = isReceivable,
                        isTransfer = false,
                        iconName = "hand-coins",
                        accentHex = if (isReceivable) "#0b6b54" else "#e2574c"
                    )
                )
            }
        }
    }

    // 4. Split Group Expenses & Settlements
    state.groups.forEach { group ->
        group.expenses.forEach { ge ->
            if (ge.paidByIsSelf && ge.entity.affectAccountBalance && ge.entity.accountId == accountId) {
                val subParts = listOfNotNull(
                    group.name,
                    ge.categoryName?.takeIf { it.isNotBlank() },
                    ge.paidByName?.takeIf { it.isNotBlank() }?.let { "Paid by $it" }
                )
                items.add(
                    AccountLedgerItem(
                        key = "grp_exp_${ge.id}",
                        date = ge.date,
                        sortTimestamp = ge.entity.createdAt,
                        title = ge.title,
                        subtitle = subParts.joinToString(" · "),
                        note = ge.note?.takeIf { it.isNotBlank() },
                        badge = "Split Expense",
                        badgeTone = BadgeTone.BAD,
                        amount = ge.amount,
                        isCredit = false,
                        isTransfer = false,
                        iconName = "users",
                        accentHex = "#7c3aed"
                    )
                )
            }
        }
        group.settlements.forEach { s ->
            if (s.direction != "peer" && s.entity.accountId == accountId) {
                val isReceived = s.direction == "received"
                items.add(
                    AccountLedgerItem(
                        key = "grp_stl_${s.id}",
                        date = s.date,
                        sortTimestamp = 0L,
                        title = if (isReceived) "Split Received · ${s.participantName}" else "Split Paid · ${s.participantName}",
                        subtitle = "${group.name} · ${s.method.uppercase()}",
                        note = s.entity.note?.takeIf { it.isNotBlank() },
                        badge = "Split Settlement",
                        badgeTone = if (isReceived) BadgeTone.GOOD else BadgeTone.BAD,
                        amount = s.amount,
                        isCredit = isReceived,
                        isTransfer = false,
                        iconName = "users",
                        accentHex = if (isReceived) "#0b6b54" else "#e2574c"
                    )
                )
            }
        }
    }

    return items.sortedWith(
        compareByDescending<AccountLedgerItem> { it.date }
            .thenByDescending { it.sortTimestamp }
            .thenByDescending { it.key }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("mobile") }
    var institution by remember { mutableStateOf("") }
    var openingBalance by remember { mutableStateOf("") }
    var openingBalanceSign by remember { mutableStateOf("due") } // "due" (-), "credit" (+) for Credit Cards
    var color by remember { mutableStateOf("#0b6b54") }
    var icon by remember { mutableStateOf("smartphone") }
    var creditLimit by remember { mutableStateOf("") }
    var statementDate by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf("") }
    var selectedHistoryAccountId by remember { mutableStateOf<Int?>(null) }
    val searchOpenAccountId by viewModel.searchOpenAccountId.collectAsStateWithLifecycle()
    LaunchedEffect(searchOpenAccountId) {
        val targetId = searchOpenAccountId
        if (targetId != null) {
            selectedHistoryAccountId = targetId
            viewModel.consumeSearchOpenAccountId()
        }
    }

    // 1-Tap Pay Credit Card Bill modal state
    var payCardFor by remember { mutableStateOf<AccountBalance?>(null) }
    var payCardFromAccountId by remember { mutableStateOf<Int?>(null) }
    var payCardAmount by remember { mutableStateOf("") }
    var payCardDate by remember { mutableStateOf(FormatUtils.todayStr()) }
    var payCardFee by remember { mutableStateOf("") }
    var payCardFeeBearer by remember { mutableStateOf("self") }
    var payCardFeeParty by remember { mutableStateOf("") }
    var payCardNote by remember { mutableStateOf("") }

    val selectedHistoryAccount = remember(state.accounts, selectedHistoryAccountId) {
        selectedHistoryAccountId?.let { id -> state.accounts.find { it.id == id } }
    }

    val total = state.accounts.sumOf { com.example.domain.MemberExpenseReportEngine.toMinorUnits(it.balance) } / 100.0
    val monthIn = state.accounts.sumOf { com.example.domain.MemberExpenseReportEngine.toMinorUnits(it.monthIn) } / 100.0
    val monthOut = state.accounts.sumOf { com.example.domain.MemberExpenseReportEngine.toMinorUnits(it.monthOut) } / 100.0
    val maxPositive = max(1.0, state.accounts.maxOfOrNull { max(0.0, it.balance) } ?: 1.0)

    fun openCreate() {
        editId = null
        name = ""
        type = "mobile"
        institution = ""
        openingBalance = ""
        openingBalanceSign = "due"
        color = "#0b6b54"
        icon = "smartphone"
        creditLimit = ""
        statementDate = ""
        dueDate = ""
        modalOpen = true
    }

    fun openEdit(a: AccountBalance) {
        editId = a.id
        name = a.name
        type = a.type
        institution = a.institution ?: ""
        val obPaise = com.example.domain.MemberExpenseReportEngine.toMinorUnits(a.openingBalance)
        openingBalanceSign = if (a.isCreditCard && obPaise > 0L) "credit" else "due"
        val absObPaise = if (a.isCreditCard) kotlin.math.abs(obPaise) else obPaise
        openingBalance = when {
            absObPaise == 0L -> ""
            absObPaise % 100L == 0L -> (absObPaise / 100L).toString()
            else -> String.format(java.util.Locale.US, "%.2f", absObPaise / 100.0)
        }
        val limPaise = a.creditLimitPaise
        creditLimit = when {
            limPaise <= 0L -> ""
            limPaise % 100L == 0L -> (limPaise / 100L).toString()
            else -> String.format(java.util.Locale.US, "%.2f", limPaise / 100.0)
        }
        statementDate = a.statementDate?.toString() ?: ""
        dueDate = a.dueDate?.toString() ?: ""
        color = a.color
        icon = a.icon
        modalOpen = true
    }

    fun openPayCardBill(card: AccountBalance) {
        payCardFor = card
        payCardFromAccountId = state.accounts.firstOrNull { it.id != card.id && !it.isCreditCard }?.id
            ?: state.accounts.firstOrNull { it.id != card.id }?.id
        val dueP = card.currentDuePaise
        payCardAmount = when {
            dueP <= 0L -> ""
            dueP % 100L == 0L -> (dueP / 100L).toString()
            else -> String.format(java.util.Locale.US, "%.2f", dueP / 100.0)
        }
        payCardDate = FormatUtils.todayStr()
        payCardFee = ""
        payCardFeeBearer = "self"
        payCardFeeParty = ""
        payCardNote = ""
    }

    PocketSpeedDialFab(
        fabTestTag = "accounts_speed_dial_fab",
        contentDescription = "Account actions",
        actions = listOf(
            SpeedDialAction(
                label = "New Account",
                subLabel = "Add bank, wallet, card or cash",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = Color(0xFF0B6B54),
                testTag = "new_account_button",
                onClick = { openCreate() }
            ),
            SpeedDialAction(
                label = "Account Transfer",
                subLabel = "Move money between accounts",
                icon = Icons.Default.SwapHoriz,
                accentColor = Color(0xFF0E7490),
                testTag = "account_transfer_button",
                onClick = { viewModel.openQuickAdd(QuickMode.TRANSFER) }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Total balance",
                value = FormatUtils.money(total),
                sub = "${FormatUtils.bn(state.accounts.size)} Accounts",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Income this month",
                value = FormatUtils.money(monthIn, compact = true),
                sub = "Across all accounts",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Expense this month",
            value = FormatUtils.money(monthOut, compact = true),
            sub = "Across all accounts",
            tone = BadgeTone.BAD,
            modifier = Modifier.fillMaxWidth()
        )

        // Account cards
        state.accounts.forEach { a ->
            val share = if (total > 0) (max(0.0, a.balance) / maxPositive) * 100.0 else 0.0
            val count = remember(a.id, state.txs, state.goals, state.debts, state.groups) {
                buildAccountLedgerItems(a.id, state).size
            }
            val accColor = parseHexColor(a.color)

            Panel(
                modifier = Modifier.testTag("account_card_${a.id}"),
                padded = false,
                onClick = { selectedHistoryAccountId = a.id }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(accColor.copy(alpha = 0.12f), Color.Transparent)
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accColor),
                                contentAlignment = Alignment.Center
                            ) {
                                PocketIco(name = a.icon, size = 20.dp, tint = Color.White)
                            }
                            Column {
                                Text(
                                    text = a.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = c.ink900
                                )
                                val typeLabel = FormatUtils.accountTypeLabel(a.type)
                                Text(
                                    text = if (!a.institution.isNullOrBlank()) "$typeLabel · ${a.institution}" else typeLabel,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = { openEdit(a) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("edit_account_${a.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit account", tint = c.ink600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (selectedHistoryAccountId == a.id) {
                                        selectedHistoryAccountId = null
                                    }
                                    viewModel.requestDeleteAccount(a.id)
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("delete_account_${a.id}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete account", tint = c.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (a.isCreditCard && state.featureFlags.creditCards) {
                        val dueFormatted = com.example.domain.MemberExpenseReportEngine.formatMinorUnits(a.currentDuePaise)
                        val availFormatted = com.example.domain.MemberExpenseReportEngine.formatMinorUnits(a.availableLimitPaise)
                        val limitFormatted = com.example.domain.MemberExpenseReportEngine.formatMinorUnits(a.creditLimitPaise)
                        val utilPct = if (a.creditLimitPaise > 0L) {
                            ((a.currentDuePaise.toDouble() / a.creditLimitPaise.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                        } else 0.0

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "CURRENT DUE",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.8.sp,
                                    color = c.ink600
                                )
                                Text(
                                    text = dueFormatted,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    color = if (a.currentDuePaise > 0L) c.coral else c.brand600
                                )
                            }
                            if (a.creditLimitPaise > 0L) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "AVAILABLE LIMIT",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        letterSpacing = 0.8.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = availFormatted,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp,
                                        color = if (a.availableLimitPaise >= 0L) c.brand600 else c.coral
                                    )
                                }
                            }
                        }

                        if (a.creditLimitPaise > 0L) {
                            Spacer(modifier = Modifier.height(8.dp))
                            PocketBar(
                                value = utilPct,
                                color = if (utilPct >= 80.0) c.coral else if (utilPct >= 50.0) Color(0xFFD9911E) else accColor,
                                height = 6.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append("Limit $limitFormatted · ${FormatUtils.pct(utilPct)} used")
                                    a.statementDate?.let { append(" · Bill Day $it") }
                                    a.dueDate?.let { append(" · Due Day $it") }
                                },
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        } else if (a.statementDate != null || a.dueDate != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = listOfNotNull(
                                    a.statementDate?.let { "Statement day: $it" },
                                    a.dueDate?.let { "Due day: $it" }
                                ).joinToString(" · "),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        PocketBtn(
                            text = if (a.currentDuePaise > 0L) "Pay Card Bill ($dueFormatted)" else "Pay Card Bill",
                            size = BtnSize.SM,
                            variant = BtnVariant.PRIMARY,
                            block = true,
                            testTag = "pay_card_bill_btn_${a.id}",
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.CreditCard,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            onClick = { openPayCardBill(a) }
                        )
                    } else {
                        Text(
                            text = FormatUtils.money(a.balance),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            color = c.ink900
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        PocketBar(value = share, color = accColor, height = 6.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Of total savings ${FormatUtils.pct(if (total > 0) (max(0.0, a.balance) / total) * 100.0 else 0.0)} share",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.5.sp,
                            color = c.ink600
                        )
                    }
                }

                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.paper100.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "In ${FormatUtils.money(a.monthIn, compact = true)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 11.5.sp,
                            color = c.brand600
                        )
                        Text(
                            text = "Out ${FormatUtils.money(a.monthOut, compact = true)}",
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 11.5.sp,
                            color = c.coral
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PocketBadge(text = "${FormatUtils.bn(count)} Transactions")
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "View account history",
                            tint = c.ink600,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (selectedHistoryAccount != null) {
        AccountTransactionHistoryDialog(
            account = selectedHistoryAccount,
            state = state,
            viewModel = viewModel,
            onDismiss = { selectedHistoryAccountId = null }
        )
    }

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit account" else "New account",
        sub = "See every account balance in one place",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = "Save",
                testTag = "account_save_button",
                onClick = {
                    val rawObPaise = kotlin.math.abs(
                        com.example.domain.MemberExpenseReportEngine.toMinorUnits(openingBalance.toDoubleOrNull() ?: 0.0)
                    )
                    val signedObPaise = if (type.equals("card", true) && openingBalanceSign == "due") {
                        -rawObPaise
                    } else {
                        rawObPaise
                    }
                    viewModel.saveAccount(
                        editId = editId,
                        name = name,
                        type = type,
                        institution = institution,
                        openingBalance = signedObPaise / 100.0,
                        color = color,
                        icon = icon,
                        creditLimit = creditLimit.toDoubleOrNull() ?: 0.0,
                        statementDate = statementDate.toIntOrNull(),
                        dueDate = dueDate.toIntOrNull()
                    )
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Account name") {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "e.g. PhonePe (Personal)",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Type", modifier = Modifier.weight(1f)) {
                val (accountTypeOptions, customAccountTypes) = buildStringDropdownOptions(
                    standard = FormatUtils.STANDARD_ACCOUNT_TYPES,
                    customValues = state.settings.customDropdownOptions[CustomDropdownKeys.ACCOUNT_TYPE].orEmpty(),
                    currentValue = type,
                    labelResolver = FormatUtils::accountTypeLabel
                )
                CustomizableDropdownField(
                    value = type,
                    onValueChange = { type = it },
                    options = accountTypeOptions,
                    customValues = customAccountTypes,
                    onDeleteCustomOption = { removed ->
                        viewModel.removeCustomDropdownOption(CustomDropdownKeys.ACCOUNT_TYPE, removed)
                        if (type.equals(removed, ignoreCase = true)) {
                            type = "bank_savings"
                        }
                    },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Account Type",
                    addDialogSubtitle = "Save a custom account type for future accounts",
                    addInputLabel = "Account Type Name",
                    addInputPlaceholder = "e.g. Demat / Investment, Forex Card",
                    onAddCustom = { label, _ ->
                        viewModel.addCustomDropdownOption(CustomDropdownKeys.ACCOUNT_TYPE, label)?.let { created ->
                            type = created
                        }
                    },
                    testTag = "account_type_dropdown"
                )
            }
            PocketField(label = "Institution / Note", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = institution,
                    onValueChange = { institution = it },
                    placeholder = "e.g. HDFC Bank",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                )
            }
        }
        if (type.equals("card", true)) {
            val absObPaisePreview = kotlin.math.abs(
                com.example.domain.MemberExpenseReportEngine.toMinorUnits(openingBalance.toDoubleOrNull() ?: 0.0)
            )
            val signedObPaisePreview = if (openingBalanceSign == "due") -absObPaisePreview else absObPaisePreview
            val limPaisePreview = com.example.domain.MemberExpenseReportEngine.toMinorUnits(creditLimit.toDoubleOrNull() ?: 0.0)
            val availPreviewText = if (limPaisePreview > 0L) {
                " · Avail Limit: ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(limPaisePreview + signedObPaisePreview)}"
            } else ""
            PocketField(
                label = "Opening balance type",
                hint = if (openingBalanceSign == "due") "Amount you currently owe on this card (saved as negative)" else "Extra credit / overpayment held on this card (saved as positive)"
            ) {
                SegmentedControl(
                    value = openingBalanceSign,
                    onChange = { openingBalanceSign = it },
                    options = listOf(
                        SegmentOption("due", "Due (−)"),
                        SegmentOption("credit", "Credit (+)")
                    ),
                    modifier = Modifier.testTag("card_opening_balance_sign_toggle")
                )
            }
            PocketField(
                label = if (openingBalanceSign == "due") "Opening due amount (−)" else "Opening credit balance (+)",
                hint = "Saved as ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(signedObPaisePreview)}$availPreviewText"
            ) {
                PocketMoneyInput(value = openingBalance, onValueChange = { openingBalance = it })
            }
        } else {
            PocketField(
                label = "Opening balance",
                hint = "Enter any amount already held"
            ) {
                PocketMoneyInput(value = openingBalance, onValueChange = { openingBalance = it })
            }
        }
        if (type.equals("card", true)) {
            WellBox(padding = 12.dp) {
                Text(
                    text = "CREDIT CARD SETTINGS",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = c.brand700
                )
                Spacer(modifier = Modifier.height(6.dp))
                PocketField(label = "Credit limit", hint = "Available Limit = Limit + Balance (negative due)") {
                    PocketMoneyInput(value = creditLimit, onValueChange = { creditLimit = it }, placeholder = "e.g. 100000")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PocketField(label = "Statement day (1–31)", modifier = Modifier.weight(1f)) {
                        PocketInput(
                            value = statementDate,
                            onValueChange = { raw -> statementDate = raw.filter { it.isDigit() }.take(2) },
                            placeholder = "e.g. 15",
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        )
                    }
                    PocketField(label = "Due day (1–31)", modifier = Modifier.weight(1f)) {
                        PocketInput(
                            value = dueDate,
                            onValueChange = { raw -> dueDate = raw.filter { it.isDigit() }.take(2) },
                            placeholder = "e.g. 5",
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        )
                    }
                }
            }
        }
        PocketField(label = "Colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ACCOUNT_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parseHexColor(hex))
                            .border(
                                width = if (color == hex) 2.5.dp else 0.dp,
                                color = if (color == hex) c.ink900 else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { color = hex }
                    )
                }
            }
        }
        PocketField(label = "Icon") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ACCOUNT_ICONS.forEach { ic ->
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (icon == ic) c.brand50 else c.paper200)
                            .border(1.dp, if (icon == ic) c.brand400 else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable { icon = ic },
                        contentAlignment = Alignment.Center
                    ) {
                        PocketIco(name = ic, size = 16.dp, tint = if (icon == ic) c.brand700 else c.ink600)
                    }
                }
            }
        }
    }

    // 1-Tap Pay Credit Card Bill Modal (Bank -> Card Transfer)
    val cardTarget = payCardFor
    PocketModal(
        open = cardTarget != null,
        onClose = { payCardFor = null },
        title = "Pay Credit Card Bill",
        sub = cardTarget?.let {
            "${it.name} · Current Due ${com.example.domain.MemberExpenseReportEngine.formatMinorUnits(it.currentDuePaise)}"
        },
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { payCardFor = null })
            PocketBtn(
                text = "Pay as Transfer",
                testTag = "pay_card_bill_confirm_btn",
                onClick = {
                    val target = cardTarget ?: return@PocketBtn
                    val srcId = payCardFromAccountId ?: run {
                        viewModel.showToast("Select a source bank account", com.example.viewmodel.ToastKind.ERROR)
                        return@PocketBtn
                    }
                    val amt = payCardAmount.toDoubleOrNull() ?: 0.0
                    val fee = payCardFee.toDoubleOrNull() ?: 0.0
                    viewModel.payCreditCardBill(
                        cardAccountId = target.id,
                        fromAccountId = srcId,
                        amount = amt,
                        date = payCardDate,
                        feeAmount = fee,
                        feeBearer = payCardFeeBearer,
                        feePartyName = payCardFeeParty,
                        note = payCardNote,
                        onSuccess = { payCardFor = null }
                    )
                }
            )
        }
    ) {
        Text(
            text = "Recorded as a Bank → Card transfer so credit card bills are never double-counted as expenses.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 11.5.sp,
            color = c.brand700,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.brand50)
                .border(1.dp, c.brand600.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        PocketField(label = "Pay from account") {
            val sources = state.accounts.filter { it.id != cardTarget?.id }
            PocketSelect(
                value = payCardFromAccountId,
                onValueChange = { payCardFromAccountId = it },
                options = sources.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Bill amount", modifier = Modifier.weight(1f)) {
                PocketMoneyInput(value = payCardAmount, onValueChange = { payCardAmount = it })
            }
            PocketField(label = "Payment date", modifier = Modifier.weight(1f)) {
                PocketDateInput(value = payCardDate, onValueChange = { payCardDate = it })
            }
        }
        WellBox(padding = 10.dp) {
            PocketField(label = "Processing / Convenience Fee (optional)") {
                PocketMoneyInput(value = payCardFee, onValueChange = { payCardFee = it }, placeholder = "0")
            }
            if ((payCardFee.toDoubleOrNull() ?: 0.0) > 0.0) {
                Spacer(modifier = Modifier.height(6.dp))
                PocketField(label = "Who bears this fee?") {
                    SegmentedControl(
                        value = payCardFeeBearer,
                        onChange = { payCardFeeBearer = it },
                        options = listOf(
                            SegmentOption("self", "I bear it (Expense)"),
                            SegmentOption("recoverable", "Recoverable")
                        )
                    )
                }
                if (payCardFeeBearer == "recoverable") {
                    Spacer(modifier = Modifier.height(6.dp))
                    PocketField(label = "Recover from (Person)") {
                        PocketInput(
                            value = payCardFeeParty,
                            onValueChange = { payCardFeeParty = it },
                            placeholder = "Person name",
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
                        )
                    }
                }
            }
        }
        PocketField(label = "Note (optional)") {
            PocketInput(value = payCardNote, onValueChange = { payCardNote = it }, placeholder = "e.g. Monthly statement cleared")
        }
    }
}

@Composable
private fun AccountTransactionHistoryDialog(
    account: AccountBalance,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onDismiss: () -> Unit
) {
    val c = PocketTheme.colors
    val accColor = parseHexColor(account.color)
    val typeLabel = FormatUtils.ACCOUNT_TYPE_LABEL[account.type] ?: account.type

    var activeFilter by remember(account.id) { mutableStateOf(AccountHistoryFilter.ALL) }
    var detailTx by remember(account.id) { mutableStateOf<TxRow?>(null) }

    val allItems = remember(account.id, state.txs, state.goals, state.debts, state.groups) {
        buildAccountLedgerItems(account.id, state)
    }

    val totalIn = remember(allItems) { allItems.filter { it.isCredit }.sumOf { it.amount } }
    val totalOut = remember(allItems) { allItems.filter { !it.isCredit }.sumOf { it.amount } }
    val inCount = remember(allItems) { allItems.count { it.isCredit } }
    val outCount = remember(allItems) { allItems.count { !it.isCredit } }
    val transferCount = remember(allItems) { allItems.count { it.isTransfer } }

    val filteredItems = remember(allItems, activeFilter) {
        when (activeFilter) {
            AccountHistoryFilter.ALL -> allItems
            AccountHistoryFilter.MONEY_IN -> allItems.filter { it.isCredit }
            AccountHistoryFilter.MONEY_OUT -> allItems.filter { !it.isCredit }
            AccountHistoryFilter.TRANSFERS -> allItems.filter { it.isTransfer }
        }
    }

    val groupedByDate = remember(filteredItems) {
        filteredItems.groupBy { it.date }.entries.toList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = c.paper100
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar with Back & Close controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.paper100)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("account_history_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Accounts",
                            tint = c.ink900
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.name,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (!account.institution.isNullOrBlank()) {
                                "$typeLabel · ${account.institution}"
                            } else {
                                "$typeLabel · Account History"
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("account_history_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close account history",
                            tint = c.ink700
                        )
                    }
                }

                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Account Summary Hero Card
                    item(key = "account_summary_hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF0E2C24),
                                            Color(0xFF071612),
                                            accColor.copy(alpha = 0.45f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    Color(0xFF4EE0B0).copy(alpha = 0.24f),
                                    RoundedCornerShape(20.dp)
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PocketIco(name = account.icon, size = 20.dp, tint = Color.White)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "CURRENT BALANCE",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 1.1.sp,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                    Text(
                                        text = FormatUtils.money(account.balance),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 28.sp,
                                        color = Color.White
                                    )
                                }
                                PocketBadge(
                                    text = "${FormatUtils.bn(allItems.size)} Entries",
                                    tone = BadgeTone.BRAND
                                )
                            }

                            if (account.openingBalance != 0.0) {
                                Text(
                                    text = "Opening balance: ${FormatUtils.money(account.openingBalance)}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                            contentDescription = null,
                                            tint = Color(0xFF4EE0B0),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "TOTAL MONEY IN",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp,
                                            letterSpacing = 0.7.sp,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                    Text(
                                        text = "+${FormatUtils.money(totalIn)}",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp,
                                        color = Color(0xFF4EE0B0),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.TrendingDown,
                                            contentDescription = null,
                                            tint = Color(0xFFFF8A80),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "TOTAL MONEY OUT",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp,
                                            letterSpacing = 0.7.sp,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                    Text(
                                        text = "−${FormatUtils.money(totalOut)}",
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.5.sp,
                                        color = Color(0xFFFF8A80),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Quick Filter Chips
                    item(key = "account_filter_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccountHistoryFilter.entries.forEach { filter ->
                                val selected = activeFilter == filter
                                val chipCount = when (filter) {
                                    AccountHistoryFilter.ALL -> allItems.size
                                    AccountHistoryFilter.MONEY_IN -> inCount
                                    AccountHistoryFilter.MONEY_OUT -> outCount
                                    AccountHistoryFilter.TRANSFERS -> transferCount
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) c.brand600 else c.paper50)
                                        .border(
                                            1.dp,
                                            if (selected) c.brand600 else c.ink900.copy(alpha = 0.12f),
                                            RoundedCornerShape(999.dp)
                                        )
                                        .clickable { activeFilter = filter }
                                        .testTag("account_history_filter_${filter.key}")
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = "${filter.label} (${FormatUtils.bn(chipCount)})",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (selected) Color.White else c.ink700
                                    )
                                }
                            }
                        }
                    }

                    if (filteredItems.isEmpty()) {
                        item(key = "account_empty_history") {
                            EmptyStateBox(
                                title = if (allItems.isEmpty()) {
                                    "No activity recorded yet"
                                } else {
                                    "No matching ${activeFilter.label.lowercase()} entries"
                                },
                                sub = if (allItems.isEmpty()) {
                                    "Transactions, transfers, goal movements, and debt settlements using ${account.name} will appear here."
                                } else {
                                    "Switch to All above to see every movement for ${account.name}."
                                }
                            )
                        }
                    } else {
                        groupedByDate.forEach { (dateStr, dayEntries) ->
                            item(key = "date_header_$dateStr") {
                                val rel = FormatUtils.relativeDay(dateStr)
                                val formatted = FormatUtils.formatDate(dateStr, withDay = true)
                                val headerText = if (rel == "Today" || rel == "Yesterday") {
                                    "$rel · $formatted"
                                } else {
                                    formatted
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = headerText.uppercase(),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        letterSpacing = 0.9.sp,
                                        color = c.ink600
                                    )
                                    Text(
                                        text = "${FormatUtils.bn(dayEntries.size)} ${if (dayEntries.size == 1) "entry" else "entries"}",
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.5.sp,
                                        color = c.ink600
                                    )
                                }
                            }

                            items(items = dayEntries, key = { it.key }) { item ->
                                val itemColor = parseHexColor(item.accentHex)
                                val linkedSourceTx = item.sourceTx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(c.paper50)
                                        .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                        .then(
                                            if (linkedSourceTx != null) {
                                                Modifier
                                                    .clickable { detailTx = linkedSourceTx }
                                                    .testTag("account_history_tx_${linkedSourceTx.id}")
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(itemColor.copy(alpha = 0.14f))
                                            .border(1.dp, itemColor.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketIco(
                                            name = item.iconName,
                                            size = 18.dp,
                                            tint = itemColor
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = item.title,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                color = c.ink900,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (state.featureFlags.notesAndChecklists && linkedSourceTx?.linkedNoteId != null) {
                                                LinkedNoteCardChip()
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            PocketBadge(text = item.badge, tone = item.badgeTone)
                                            if (item.subtitle.isNotBlank()) {
                                                Text(
                                                    text = item.subtitle,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 11.sp,
                                                    color = c.ink600,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (!item.note.isNullOrBlank()) {
                                            Text(
                                                text = item.note,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${if (item.isCredit) "+" else "−"}${FormatUtils.money(item.amount)}",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = if (item.isCredit) c.brand600 else c.coral
                                        )
                                        Text(
                                            text = FormatUtils.shortDate(item.date),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.sp,
                                            color = c.ink600
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "history_bottom_spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
        TransactionDetailSheet(
            tx = detailTx,
            state = state,
            viewModel = viewModel,
            onDismiss = { detailTx = null },
            onBeforeModify = { onDismiss() }
        )
    }
}

// ============================================================================
// TRANSACTIONS SCREEN
// ============================================================================

@Composable
fun TransactionsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    var typeFilter by remember { mutableStateOf("all") }
    var accountFilter by remember { mutableStateOf<Int?>(null) }
    var categoryFilter by remember { mutableStateOf<Int?>(null) }
    var query by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf("list") } // list, category

    val filtered = remember(state.txs, typeFilter, accountFilter, categoryFilter, query, state.categories) {
        val needle = query.trim().lowercase()
        state.txs.filter { t ->
            if (typeFilter != "all" && t.type != typeFilter) return@filter false
            if (accountFilter != null && t.accountId != accountFilter && t.toAccountId != accountFilter) return@filter false
            if (categoryFilter != null) {
                val main = state.categories.find { it.id == categoryFilter }
                val ids = if (main != null) listOf(main.id) + main.children.map { it.id } else listOf(categoryFilter!!)
                if (t.categoryId == null || !ids.contains(t.categoryId)) return@filter false
            }
            if (needle.isNotEmpty()) {
                val hay = "${t.note ?: ""} ${t.party ?: ""} ${t.personName ?: ""} ${t.beneficiaryMemberName ?: ""} ${t.categoryName ?: ""} ${t.parentName ?: ""} ${t.accountName ?: ""}".lowercase()
                if (!hay.contains(needle)) return@filter false
            }
            true
        }
    }

    val income = filtered.filter { it.type == "income" }.sumOf { it.amount }
    val expense = filtered.filter { it.type == "expense" }.sumOf { it.amount }
    val groupedByDate = remember(filtered) {
        filtered.groupBy { it.date }.entries.take(40)
    }

    val byCategory = remember(filtered) {
        data class CatAgg(val name: String, val color: String, val total: Double, val count: Int)
        val map = LinkedHashMap<String, CatAgg>()
        filtered.filter { it.type == "expense" }.forEach { t ->
            val key = t.parentName ?: t.categoryName ?: "Other"
            val cur = map[key]
            if (cur == null) {
                map[key] = CatAgg(key, t.categoryColor, t.amount, 1)
            } else {
                map[key] = cur.copy(total = cur.total + t.amount, count = cur.count + 1)
            }
        }
        map.values.sortedByDescending { it.total }
    }

    PocketSpeedDialFab(
        fabTestTag = "transactions_speed_dial_fab",
        contentDescription = "New transaction",
        actions = listOf(
            SpeedDialAction(
                label = "Income",
                subLabel = "Record money received",
                icon = Icons.AutoMirrored.Filled.TrendingUp,
                accentColor = Color(0xFF12866A),
                onClick = { viewModel.openQuickAdd(QuickMode.INCOME) }
            ),
            SpeedDialAction(
                label = "Expense",
                subLabel = "Record money spent",
                icon = Icons.AutoMirrored.Filled.TrendingDown,
                accentColor = Color(0xFFDC4C3F),
                testTag = "new_transaction_button",
                onClick = { viewModel.openQuickAdd(QuickMode.EXPENSE) }
            ),
            SpeedDialAction(
                label = "Transfer",
                subLabel = "Move between accounts",
                icon = Icons.Default.SwapHoriz,
                accentColor = Color(0xFF0E7490),
                onClick = { viewModel.openQuickAdd(QuickMode.TRANSFER) }
            )
        )
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Income in filter",
                value = FormatUtils.money(income, compact = true),
                sub = "${FormatUtils.bn(filtered.count { it.type == "income" })} entries",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Expense in filter",
                value = FormatUtils.money(expense, compact = true),
                sub = "${FormatUtils.bn(filtered.count { it.type == "expense" })} entries",
                tone = BadgeTone.BAD,
                modifier = Modifier.weight(1f)
            )
        }
        StatCard(
            label = "Net",
            value = FormatUtils.money(income - expense, compact = true),
            sub = if (income > 0) "Savings ${FormatUtils.pct(((income - expense) / income) * 100.0)}" else "—",
            tone = if (income - expense >= 0) BadgeTone.GOOD else BadgeTone.BAD,
            modifier = Modifier.fillMaxWidth()
        )

        // 1-tap Expense Attribution Report Entry Card (Family Member Report / Staff & Asset Report)
        MemberReportShortcutCard(
            state = state,
            testTag = "transactions_member_report_card",
            compact = true,
            onClick = { viewModel.navigateTo(AppScreen.MEMBER_REPORT) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onOpenStatementImport,
                shape = RoundedCornerShape(12.dp),
                color = c.brand500.copy(alpha = 0.08f),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .border(1.dp, c.brand500.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                    .testTag("transactions_statement_import_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.statement_entry_short),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = c.brand600
                    )
                }
            }
            CompactAiImportButton(
                onClick = onOpenAiImport,
                testTag = "transactions_ai_import_button"
            )
        }

        // Pending SMS Review Queue Banner
        if (state.featureFlags.smartSmsGmailReader && state.detectedPayments.isNotEmpty()) {
            Panel {
                PanelHead(
                    title = "Pending SMS Review (${FormatUtils.bn(state.detectedPayments.size)} New)",
                    sub = "Review & process via guided 4-step wizard before updating balances",
                    icon = { Icon(Icons.Default.Sms, contentDescription = null, tint = c.brand600, modifier = Modifier.size(18.dp)) }
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.detectedPayments.take(4).forEach { dp ->
                        PendingSmsQueueItemCard(
                            detected = dp,
                            onDecline = { viewModel.declineDetectedPayment(dp) },
                            onApproveAndProcess = { viewModel.openSmsReviewWizard(dp) }
                        )
                    }
                }
            }
        }

        // Filter Panel
        Panel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentedControl(
                    value = typeFilter,
                    onChange = { typeFilter = it },
                    options = listOf(
                        SegmentOption("all", "All"),
                        SegmentOption("income", "Income"),
                        SegmentOption("expense", "Expense"),
                        SegmentOption("transfer", "Transfer")
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentedControl(
                    value = viewMode,
                    onChange = { viewMode = it },
                    options = listOf(
                        SegmentOption("list", "By date"),
                        SegmentOption("category", "By category")
                    )
                )
                PocketBtn(
                    text = "Reset filters",
                    size = BtnSize.XS,
                    variant = BtnVariant.GHOST,
                    onClick = {
                        typeFilter = "all"
                        accountFilter = null
                        categoryFilter = null
                        query = ""
                    }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            PocketInput(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search notes, merchants or people..."
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PocketSelect(
                    value = accountFilter,
                    onValueChange = { accountFilter = it },
                    options = listOf(SelectOption<Int?>(null, "All accounts")) +
                        state.accounts.map { SelectOption(it.id, it.name) },
                    modifier = Modifier.weight(1f)
                )
                PocketSelect(
                    value = categoryFilter,
                    onValueChange = { categoryFilter = it },
                    options = listOf(SelectOption<Int?>(null, "All categories")) +
                        state.categories.map { SelectOption(it.id, it.name) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (viewMode == "category") {
            Panel {
                PanelHead(title = "Expense by category", sub = "Figures for the filtered period")
                if (byCategory.isNotEmpty()) {
                    val topTotal = max(1.0, byCategory.first().total)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        byCategory.forEach { cat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(parseHexColor(cat.color).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PocketIco(name = "folder", size = 16.dp, tint = parseHexColor(cat.color))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat.name, fontFamily = PlusJakartaFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = c.ink900)
                                        Text(FormatUtils.money(cat.total), fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink900)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PocketBar(value = (cat.total / topTotal) * 100.0, color = parseHexColor(cat.color), height = 6.dp)
                                }
                                PocketBadge(text = "${FormatUtils.bn(cat.count)}x")
                            }
                        }
                    }
                } else {
                    EmptyStateBox(title = "No expenses found", sub = "Change the filters or add a new expense")
                }
            }
        } else {
            if (groupedByDate.isEmpty()) {
                Panel {
                    EmptyStateBox(
                        title = "No transactions found",
                        sub = "Change the filters, or add a new income or expense entry"
                    )
                }
            } else {
                groupedByDate.forEach { (date, items) ->
                    val dayIncome = items.filter { it.type == "income" }.sumOf { it.amount }
                    val dayExpense = items.filter { it.type == "expense" }.sumOf { it.amount }
                    Panel(padded = false) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.paper100.copy(alpha = 0.65f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = FormatUtils.formatDate(date, withDay = true),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = c.ink900
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (dayIncome > 0) {
                                    Text("+${FormatUtils.money(dayIncome, compact = true)}", fontFamily = SpaceGroteskFontFamily, fontSize = 11.5.sp, color = c.brand600)
                                }
                                if (dayExpense > 0) {
                                    Text("−${FormatUtils.money(dayExpense, compact = true)}", fontFamily = SpaceGroteskFontFamily, fontSize = 11.5.sp, color = c.coral)
                                }
                                PocketBadge(text = FormatUtils.bn(items.size))
                            }
                        }
                        items.forEachIndexed { idx, t ->
                            if (idx > 0) HorizontalDivider(color = c.ink900.copy(alpha = 0.06f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.openTransactionDetail(t) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("transaction_row_${t.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val tint = when (t.type) {
                                    "income" -> c.brand600
                                    "expense" -> parseHexColor(t.categoryColor, c.coral)
                                    else -> c.ink700
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (t.type) {
                                            "income" -> Icons.AutoMirrored.Filled.TrendingDown
                                            "expense" -> Icons.AutoMirrored.Filled.TrendingUp
                                            else -> Icons.Default.SwapHoriz
                                        },
                                        contentDescription = t.type,
                                        tint = tint,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = t.categoryName ?: if (t.type == "transfer") "Account transfer" else (t.party ?: "Transaction"),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (t.type == "expense" && !t.beneficiaryMemberName.isNullOrBlank()) {
                                            PocketBadge(
                                                text = "For: ${t.beneficiaryMemberName}",
                                                tone = BadgeTone.BRAND
                                            )
                                        }
                                        if (state.featureFlags.notesAndChecklists && t.linkedNoteId != null) {
                                            LinkedNoteCardChip()
                                        }
                                    }
                                    val sub = buildString {
                                        if (t.parentName != null && t.categoryName != null) append("${t.parentName} › ")
                                        append(t.accountName ?: "")
                                        if (t.type == "transfer" && t.toAccountName != null) append(" → ${t.toAccountName}")
                                        t.party?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                        t.note?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                    }
                                    Text(
                                        text = sub,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${if (t.type == "income") "+" else if (t.type == "expense") "−" else ""}${FormatUtils.money(t.amount)}",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = if (t.type == "income") c.brand600 else if (t.type == "expense") c.coral else c.ink700
                                )
                                IconButton(
                                    onClick = { viewModel.openEditTransaction(t) },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .testTag("edit_transaction_${t.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit transaction", tint = c.brand600.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.requestDeleteTransaction(t.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.ink600.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// PEOPLE SCREEN (WITH INTERACTIVE CONTACT PROFILE VIEW)
// ============================================================================

@Composable
fun PeopleScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by remember { mutableStateOf("") }
    var modalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("person") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val launchPersonContactPicker = rememberContactPickerLauncher { pickedName, pickedPhone ->
        if (pickedPhone.isNotBlank()) {
            phone = pickedPhone
        }
        if (name.isBlank() && pickedName.isNotBlank()) {
            name = pickedName
        }
    }

    // Selected Contact Profile Detail Modal
    var selectedProfileId by remember { mutableStateOf<Int?>(null) }
    val selectedProfile = state.people.find { it.id == selectedProfileId }
    var profileTab by remember { mutableStateOf("txs") } // txs, debts, recurring

    val filtered = remember(state.people, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) state.people
        else state.people.filter {
            "${it.name} ${it.company ?: ""} ${it.phone ?: ""} ${it.email ?: ""}".lowercase().contains(q)
        }
    }
    val totalVolume = state.people.sumOf { it.transactionVolume }

    PocketSpeedDialFab(
        fabTestTag = "add_contact_button",
        contentDescription = "Add contact profile",
        onDirectClick = {
            editId = null
            name = ""; kind = "person"; phone = ""; email = ""; company = ""; notes = ""
            modalOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Contact profiles",
                value = FormatUtils.bn(state.people.size),
                sub = "Tap any contact to open profile",
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Linked volume",
                value = FormatUtils.money(totalVolume, compact = true),
                sub = "Across profiles",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
        }

        Panel {
            PanelHead(
                title = "People & businesses",
                sub = "Tap any card to open their dedicated Contact Profile, ledger history & dues"
            )
            PocketInput(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search name, company, email or phone..."
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                EmptyStateBox(
                    title = if (query.isNotBlank()) "No matching contacts" else "Your contact book is empty",
                    sub = "Add a person or business here to track spending and dues by counterparty.",
                    iconName = "users"
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { p ->
                        WellBox(
                            padding = 12.dp,
                            modifier = Modifier.clickable {
                                profileTab = "txs"
                                selectedProfileId = p.id
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.brand50),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PocketIco(
                                        name = if (p.kind == "business") "briefcase" else "users",
                                        tint = c.brand600
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(p.name, fontFamily = SoraFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = c.ink900)
                                        PocketBadge(
                                            text = if (p.kind == "business") "Business" else "Person",
                                            tone = if (p.kind == "business") BadgeTone.WARN else BadgeTone.NEUTRAL
                                        )
                                    }
                                    val subInfo = listOfNotNull(p.company, p.phone, p.email).joinToString(" · ")
                                    if (subInfo.isNotBlank()) {
                                        Text(subInfo, fontFamily = PlusJakartaFontFamily, fontSize = 11.5.sp, color = c.ink600)
                                    }
                                }
                                PocketBtn(
                                    text = "Profile",
                                    size = BtnSize.XS,
                                    variant = BtnVariant.OUTLINE,
                                    onClick = {
                                        profileTab = "txs"
                                        selectedProfileId = p.id
                                    }
                                )
                                IconButton(
                                    onClick = {
                                        editId = p.id
                                        name = p.name; kind = p.kind
                                        phone = p.phone ?: ""; email = p.email ?: ""
                                        company = p.company ?: ""; notes = p.notes ?: ""
                                        modalOpen = true
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = c.ink600, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.requestDeletePerson(p.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = c.coral, modifier = Modifier.size(16.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Entries: ${FormatUtils.bn(p.transactionCount)} · In: ${FormatUtils.money(p.totalIncomeFromPerson, compact = true)} · Out: ${FormatUtils.money(p.totalExpenseToPerson, compact = true)}",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 11.sp,
                                    color = c.ink700
                                )
                                Text(
                                    text = "Vol: ${FormatUtils.money(p.transactionVolume, compact = true)}",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = c.ink900
                                )
                            }
                            if (p.openReceivable > 0 || p.openPayable > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (p.openReceivable > 0) {
                                        PocketBadge(text = "Owes you ${FormatUtils.money(p.openReceivable, compact = true)}", tone = BadgeTone.GOOD)
                                    }
                                    if (p.openPayable > 0) {
                                        PocketBadge(text = "You owe ${FormatUtils.money(p.openPayable, compact = true)}", tone = BadgeTone.BAD)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Contact Profile Detail Modal
    if (selectedProfile != null) {
        val phoneVal = selectedProfile.phone.orEmpty()
        val notesVal = selectedProfile.notes.orEmpty()
        val linkedTxs = remember(state.txs, selectedProfile) {
            state.txs.filter {
                it.personId == selectedProfile.id ||
                    it.party?.equals(selectedProfile.name, ignoreCase = true) == true
            }
        }
        val linkedDebts = remember(state.debts, selectedProfile) {
            state.debts.filter {
                it.personId == selectedProfile.id ||
                    it.partyName.equals(selectedProfile.name, ignoreCase = true)
            }
        }
        val linkedRecurring = remember(state.recurringPayments, selectedProfile) {
            state.recurringPayments.filter {
                it.personId == selectedProfile.id ||
                    it.personName?.equals(selectedProfile.name, ignoreCase = true) == true
            }
        }

        PocketModal(
            open = true,
            onClose = { selectedProfileId = null },
            title = selectedProfile.name,
            sub = listOfNotNull(
                if (selectedProfile.kind == "business") "Business Profile" else "Personal Contact Profile",
                selectedProfile.company,
                selectedProfile.phone,
                selectedProfile.email
            ).joinToString(" · "),
            footer = {
                PocketBtn(
                    text = "+ Add Entry for ${selectedProfile.name.split(" ").first()}",
                    variant = BtnVariant.AMBER,
                    onClick = {
                        val pid = selectedProfile.id
                        selectedProfileId = null
                        viewModel.openQuickAdd(QuickMode.EXPENSE, prefillPersonId = pid)
                    }
                )
                PocketBtn(
                    text = "Close",
                    variant = BtnVariant.PRIMARY,
                    onClick = { selectedProfileId = null }
                )
            }
        ) {
            // Contact Quick Action Strip (Call / WhatsApp / Edit)
            if (phoneVal.isNotBlank() || notesVal.isNotBlank()) {
                WellBox(padding = 10.dp) {
                    if (notesVal.isNotBlank()) {
                        Text(
                            text = "Notes: $notesVal",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = c.ink700
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    if (phoneVal.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PocketBtn(
                                text = "Call $phoneVal",
                                size = BtnSize.XS,
                                variant = BtnVariant.OUTLINE,
                                onClick = {
                                    try {
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_DIAL,
                                            android.net.Uri.parse("tel:$phoneVal")
                                        )
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            )
                            PocketBtn(
                                text = "WhatsApp",
                                size = BtnSize.XS,
                                variant = BtnVariant.OUTLINE,
                                onClick = {
                                    try {
                                        val clean = phoneVal.replace("[^0-9]".toRegex(), "")
                                        val intent = android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse("https://wa.me/$clean")
                                        )
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            )
                        }
                    }
                }
            }

            // 4 Financial Summary Cards for this Contact
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(
                    label = "Received from",
                    value = FormatUtils.money(selectedProfile.totalIncomeFromPerson, compact = true),
                    sub = "Total inflow",
                    tone = BadgeTone.GOOD,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Paid to",
                    value = FormatUtils.money(selectedProfile.totalExpenseToPerson, compact = true),
                    sub = "Total outflow",
                    tone = BadgeTone.BAD,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(
                    label = "Owes you",
                    value = FormatUtils.money(selectedProfile.openReceivable, compact = true),
                    sub = "Open receivable",
                    tone = if (selectedProfile.openReceivable > 0) BadgeTone.GOOD else BadgeTone.NEUTRAL,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "You owe",
                    value = FormatUtils.money(selectedProfile.openPayable, compact = true),
                    sub = "Open payable",
                    tone = if (selectedProfile.openPayable > 0) BadgeTone.BAD else BadgeTone.NEUTRAL,
                    modifier = Modifier.weight(1f)
                )
            }

            // Tabs for Transactions, Debts, Recurring
            SegmentedControl(
                value = profileTab,
                onChange = { profileTab = it },
                options = listOf(
                    SegmentOption("txs", "Transactions (${linkedTxs.size})"),
                    SegmentOption("debts", "Debts (${linkedDebts.size})"),
                    SegmentOption("recurring", "Recurring (${linkedRecurring.size})")
                ),
                modifier = Modifier.fillMaxWidth()
            )

            when (profileTab) {
                "txs" -> {
                    if (linkedTxs.isEmpty()) {
                        EmptyStateBox(
                            title = "No transactions linked yet",
                            sub = "Tap '+ Add Entry' below to record income or expense with ${selectedProfile.name}"
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            linkedTxs.forEach { t ->
                                WellBox(padding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = t.categoryName ?: t.party ?: "Entry",
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${t.date} · ${t.accountName ?: ""} ${t.note?.let { "· $it" } ?: ""}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Text(
                                            text = "${if (t.type == "income") "+" else "−"}${FormatUtils.money(t.amount)}",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = if (t.type == "income") c.brand600 else c.coral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "debts" -> {
                    if (linkedDebts.isEmpty()) {
                        EmptyStateBox(
                            title = "No debts or dues for ${selectedProfile.name}",
                            sub = "Any lending or borrowing with this contact appears here"
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            linkedDebts.forEach { d ->
                                val statusLabel = if (d.remaining <= 0.01) "SETTLED" else if (d.isOverdue) "OVERDUE" else "OPEN"
                                WellBox(padding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (d.kind == "receivable") "Lent to ${d.partyName}" else "Borrowed from ${d.partyName}",
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "Due: ${d.dueDate ?: "—"} · Status: $statusLabel",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Text(
                                            text = FormatUtils.money(d.remaining),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = if (d.kind == "receivable") c.brand600 else c.coral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "recurring" -> {
                    if (linkedRecurring.isEmpty()) {
                        EmptyStateBox(
                            title = "No recurring payments linked",
                            sub = "Link ${selectedProfile.name} to a subscription, salary, or EMI in Recurring"
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            linkedRecurring.forEach { rp ->
                                WellBox(padding = 10.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rp.name,
                                                fontFamily = SoraFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = c.ink900
                                            )
                                            Text(
                                                text = "${rp.frequency.uppercase()} · Next due: ${rp.nextDueDate}",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                color = c.ink600
                                            )
                                        }
                                        Text(
                                            text = FormatUtils.money(rp.amount),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = c.ink900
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

    PocketModal(
        open = modalOpen,
        onClose = { modalOpen = false },
        title = if (editId != null) "Edit contact profile" else "New contact profile",
        sub = "This profile can be linked to transactions, debts and scheduled payments",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { modalOpen = false })
            PocketBtn(
                text = if (editId != null) "Save changes" else "Create profile",
                onClick = {
                    viewModel.savePerson(editId, name, kind, phone, email, company, notes)
                    modalOpen = false
                }
            )
        }
    ) {
        PocketField(label = "Name") {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "Contact or business name",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        PocketField(label = "Profile type") {
            PocketSelect(
                value = kind,
                onValueChange = { kind = it },
                options = listOf(SelectOption("person", "Person"), SelectOption("business", "Business"))
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PocketField(label = "Phone", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = "+91...",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                    autoCapitalize = false,
                    trailingIcon = {
                        ContactPickerIconButton(
                            onClick = launchPersonContactPicker,
                            testTag = "person_pick_contact_btn"
                        )
                    }
                )
            }
            PocketField(label = "Email", modifier = Modifier.weight(1f)) {
                PocketInput(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = "name@example.com",
                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                    autoCapitalize = false
                )
            }
        }
        PocketField(label = "Company or relationship") {
            PocketInput(
                value = company,
                onValueChange = { company = it },
                placeholder = "Employer, shop, or friend",
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words
            )
        }
        PocketField(label = "Private notes") {
            PocketInput(value = notes, onValueChange = { notes = it }, placeholder = "Optional context", singleLine = false)
        }
    }
}

