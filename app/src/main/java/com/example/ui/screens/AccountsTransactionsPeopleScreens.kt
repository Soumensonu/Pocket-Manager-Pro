package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AccountBalance
import com.example.domain.FormatUtils
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.QuickMode
import kotlin.math.max

private val ACCOUNT_COLORS = listOf("#0b6b54", "#e2574c", "#e8a33d", "#7c3aed", "#0e7490", "#2b5049", "#be123c", "#1d4ed8")
private val ACCOUNT_ICONS = listOf("wallet", "banknote", "landmark", "smartphone", "credit-card")
private val ACCOUNT_TYPES = listOf("cash", "bank", "mobile", "wallet", "card")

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
    var color by remember { mutableStateOf("#0b6b54") }
    var icon by remember { mutableStateOf("smartphone") }

    val total = state.accounts.sumOf { it.balance }
    val monthIn = state.accounts.sumOf { it.monthIn }
    val monthOut = state.accounts.sumOf { it.monthOut }
    val maxPositive = max(1.0, state.accounts.maxOfOrNull { max(0.0, it.balance) } ?: 1.0)

    fun openCreate() {
        editId = null
        name = ""
        type = "mobile"
        institution = ""
        openingBalance = ""
        color = "#0b6b54"
        icon = "smartphone"
        modalOpen = true
    }

    fun openEdit(a: AccountBalance) {
        editId = a.id
        name = a.name
        type = a.type
        institution = a.institution ?: ""
        openingBalance = a.openingBalance.toString()
        color = a.color
        icon = a.icon
        modalOpen = true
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
            val count = state.txs.count { it.accountId == a.id || it.toAccountId == a.id }
            val accColor = parseHexColor(a.color)

            Panel(padded = false) {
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
                                val typeLabel = FormatUtils.ACCOUNT_TYPE_LABEL[a.type] ?: a.type
                                Text(
                                    text = if (!a.institution.isNullOrBlank()) "$typeLabel · ${a.institution}" else typeLabel,
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            }
                        }
                        Row {
                            IconButton(onClick = { openEdit(a) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit account", tint = c.ink600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { viewModel.deleteAccount(a.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete account", tint = c.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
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
                    PocketBadge(text = "${FormatUtils.bn(count)} Transactions")
                }
            }
        }

        // Account Guide
        Panel {
            PanelHead(
                title = "Account guide",
                sub = "How balances are calculated",
                icon = { PocketIco(name = "wallet", tint = c.brand600) }
            )
            val rules = listOf(
                "Opening balance + Income − Expense = Account Balance",
                "A transfer debits the source account and credits the destination",
                "A goal deposit lowers the account balance, a withdrawal raises it",
                "Collecting a receivable credits an account, repaying a debt debits it",
                "A group expense is deducted from whichever account paid for it"
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rules.forEach { r ->
                    WellBox(padding = 10.dp) {
                        Text(text = "• $r", fontFamily = PlusJakartaFontFamily, fontSize = 12.sp, color = c.ink700)
                    }
                }
            }
        }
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
                onClick = {
                    viewModel.saveAccount(
                        editId = editId,
                        name = name,
                        type = type,
                        institution = institution,
                        openingBalance = openingBalance.toDoubleOrNull() ?: 0.0,
                        color = color,
                        icon = icon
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
                PocketSelect(
                    value = type,
                    onValueChange = { type = it },
                    options = ACCOUNT_TYPES.map { SelectOption(it, FormatUtils.ACCOUNT_TYPE_LABEL[it] ?: it) }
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
        PocketField(label = "Opening balance", hint = "Enter any amount already held") {
            PocketMoneyInput(value = openingBalance, onValueChange = { openingBalance = it })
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
}

// ============================================================================
// TRANSACTIONS SCREEN
// ============================================================================

@Composable
fun TransactionsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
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
                val hay = "${t.note ?: ""} ${t.party ?: ""} ${t.personName ?: ""} ${t.categoryName ?: ""} ${t.parentName ?: ""} ${t.accountName ?: ""}".lowercase()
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

        // Auto-Detected Bank / UPI Payments Banner
        if (state.detectedPayments.isNotEmpty()) {
            Panel {
                PanelHead(
                    title = "Auto-Detected Bank / UPI SMS (${state.detectedPayments.size})",
                    sub = "Tap Confirm to add directly to your transaction ledger",
                    icon = { Icon(Icons.Default.Sms, contentDescription = null, tint = c.brand600, modifier = Modifier.size(18.dp)) }
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.detectedPayments.take(4).forEach { dp ->
                        WellBox(padding = 10.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PocketBadge(
                                            text = if (dp.detectedType == "income") "CREDIT" else "DEBIT",
                                            tone = if (dp.detectedType == "income") BadgeTone.GOOD else BadgeTone.BAD
                                        )
                                        Text(
                                            text = FormatUtils.money(dp.amount),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = c.ink900
                                        )
                                        Text(
                                            text = "· ${dp.partyOrMerchant}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = c.ink700
                                        )
                                    }
                                    Text(
                                        text = dp.rawMessage,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.sp,
                                        color = c.ink600,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PocketBtn(
                                    text = "Confirm",
                                    size = BtnSize.XS,
                                    onClick = {
                                        val accId = state.accounts.firstOrNull()?.id ?: 1
                                        viewModel.confirmDetectedPayment(
                                            detected = dp,
                                            accountId = accId,
                                            categoryId = null
                                        )
                                    }
                                )
                                IconButton(
                                    onClick = { viewModel.dismissDetectedPayment(dp) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = c.ink600, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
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
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t.categoryName ?: if (t.type == "transfer") "Account transfer" else (t.party ?: "Transaction"),
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = c.ink900,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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
                                    onClick = { viewModel.deleteTransaction(t.id) },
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
                                    onClick = { viewModel.deletePerson(p.id) },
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
                    autoCapitalize = false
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

