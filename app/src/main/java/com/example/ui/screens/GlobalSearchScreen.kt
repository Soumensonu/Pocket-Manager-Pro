package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.FeatureFlags
import com.example.domain.ClientProjectEngine
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import com.example.viewmodel.ClientProjectsSnapshot
import com.example.viewmodel.PocketManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val GsBgTop = Color(0xFF071511)
private val GsBgBottom = Color(0xFF0C201A)
private val GsCard = Color(0xFF102620)
private val GsBorder = Color(0xFF21463B)
private val GsMint = Color(0xFF52E0A1)
private val GsMintSoft = Color(0xFFA7EED0)
private val GsAmber = Color(0xFFF3B755)
private val GsCoral = Color(0xFFFF7A6E)

private enum class SearchFilter(
    val key: String,
    val label: String
) {
    ALL("all", "All"),
    TRANSACTIONS("transactions", "Transactions"),
    NOTES("notes", "Notes"),
    DEBTS("debts", "Debts"),
    PROJECTS("projects", "Projects"),
    GOALS("goals", "Goals"),
    RECURRING("recurring", "Recurring"),
    ACCOUNTS("accounts", "Accounts");

    fun isAvailable(flags: FeatureFlags): Boolean = when (this) {
        NOTES -> flags.notesAndChecklists
        DEBTS -> flags.debtsAndLoans
        PROJECTS -> flags.clientProjects
        GOALS -> flags.goalsAndBudgets
        RECURRING -> flags.recurringAndDeposits
        else -> true
    }
}

private enum class SearchSectionKey(val title: String) {
    TRANSACTIONS("Transactions"),
    ACCOUNTS("Accounts"),
    NOTES("Notes"),
    DEBTS("Debts & Loans"),
    PROJECTS("Clients & Projects"),
    GOALS("Goals & Budgets"),
    RECURRING("Recurring & Deposits"),
    SPLITS("Split & Share"),
    CHECKLISTS("Checklists"),
    OTHER("Contacts, Reminders & Tasks")
}

private data class GlobalSearchItem(
    val stableId: String,
    val section: SearchSectionKey,
    val badge: String,
    val title: String,
    val subtitle: String,
    val rightValue: String?,
    val rightTone: Color,
    val icon: ImageVector,
    val action: () -> Unit
)

private data class SearchResultSection(
    val key: SearchSectionKey,
    val items: List<GlobalSearchItem>
)

@Composable
fun GlobalSearchScreen(
    open: Boolean,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    if (!open) return

    BackHandler(onBack = onClose)

    val flags = state.featureFlags
    val cpSnapshot by viewModel.clientProjectController.snapshot.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(SearchFilter.ALL) }

    LaunchedEffect(flags) {
        if (!activeFilter.isAvailable(flags)) {
            activeFilter = SearchFilter.ALL
        }
    }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(200)
            debouncedQuery = query
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(open) {
        if (open) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val visibleFilters = remember(flags) {
        SearchFilter.entries.filter { it.isAvailable(flags) }
    }

    val sections by produceState<List<SearchResultSection>>(
        initialValue = emptyList(),
        key1 = debouncedQuery,
        key2 = activeFilter,
        key3 = Triple(state, cpSnapshot, flags)
    ) {
        val raw = debouncedQuery.trim()
        if (raw.isEmpty()) {
            value = emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            runGlobalSearch(
                rawQuery = raw,
                filter = activeFilter,
                state = state,
                cpSnapshot = cpSnapshot,
                flags = flags,
                viewModel = viewModel,
                onClose = onClose
            )
        }
    }

    val totalHits = remember(sections) { sections.sumOf { it.items.size } }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(GsBgTop, GsBgBottom)))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("global_search_screen")
        ) {
            // Top Search Bar Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("global_search_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Close global search",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(GsCard)
                        .border(1.dp, if (query.isNotBlank()) GsMint.copy(alpha = 0.65f) else GsBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = GsMint,
                        modifier = Modifier.size(19.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search entries, notes, ₹amounts, projects...",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 13.5.sp,
                                color = GsMintSoft.copy(alpha = 0.45f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            cursorBrush = SolidColor(GsMint),
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 14.sp,
                                color = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("global_search_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(32.dp)
                                .testTag("global_search_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search query",
                                tint = GsMintSoft.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Horizontal Module Filter Chips (respects FeatureFlags)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleFilters.forEach { filter ->
                    val selected = activeFilter == filter
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { activeFilter = filter }
                            .testTag("search_filter_chip_${filter.key}"),
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) GsMint.copy(alpha = 0.22f) else GsCard,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) GsMint else GsBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter.label,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = if (selected) GsMint else GsMintSoft.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = GsBorder.copy(alpha = 0.6f))

            // Main Results / Quick Jump / Empty State
            if (query.isBlank()) {
                QuickJumpModuleGrid(
                    flags = flags,
                    isBusiness = state.activeProfile.isBusinessOrWorkWorkspace(),
                    onNavigate = { screen ->
                        onClose()
                        viewModel.navigateTo(screen)
                    }
                )
            } else if (debouncedQuery.isNotBlank() && totalHits == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(GsCard)
                            .border(1.dp, GsBorder, RoundedCornerShape(20.dp))
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SearchOff,
                            contentDescription = "No search matches",
                            tint = GsMintSoft.copy(alpha = 0.65f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No matches for \"$debouncedQuery\"",
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                        Text(
                            text = "Try a shorter keyword, a numeric amount like 5500, or switch the filter above to All.",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = GsMintSoft.copy(alpha = 0.72f),
                            lineHeight = 17.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                query = ""
                                activeFilter = SearchFilter.ALL
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GsMint,
                                contentColor = Color(0xFF042219)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("global_search_clear_empty_btn")
                        ) {
                            Text(
                                text = "Clear search",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (totalHits > 0) {
                        item(key = "summary_header") {
                            Text(
                                text = "${FormatUtils.bn(totalHits)} match${if (totalHits == 1) "" else "es"} across ${sections.size} module${if (sections.size == 1) "" else "s"}",
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = GsMintSoft.copy(alpha = 0.72f),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    sections.forEach { section ->
                        item(key = "header_${section.key.name}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = section.key.title.uppercase(),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    letterSpacing = 1.sp,
                                    color = GsMint
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(GsMint.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = FormatUtils.bn(section.items.size),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        color = GsMintSoft
                                    )
                                }
                            }
                        }

                        items(
                            items = section.items,
                            key = { it.stableId }
                        ) { hit ->
                            SearchResultCard(
                                hit = hit,
                                highlightQuery = debouncedQuery
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    hit: GlobalSearchItem,
    highlightQuery: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable { hit.action() }
            .testTag("search_hit_${hit.stableId}"),
        shape = RoundedCornerShape(15.dp),
        color = GsCard,
        border = BorderStroke(1.dp, GsBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(GsMint.copy(alpha = 0.12f))
                    .border(1.dp, GsMint.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = hit.icon,
                    contentDescription = hit.badge,
                    tint = GsMint,
                    modifier = Modifier.size(18.dp)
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(GsMint.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = hit.badge,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            color = GsMintSoft
                        )
                    }
                    Text(
                        text = highlightMatch(hit.title, highlightQuery),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hit.subtitle.isNotBlank()) {
                    Text(
                        text = highlightMatch(hit.subtitle, highlightQuery),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.5.sp,
                        color = GsMintSoft.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 15.5.sp
                    )
                }
            }

            if (!hit.rightValue.isNullOrBlank()) {
                Text(
                    text = hit.rightValue,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = hit.rightTone,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = GsMintSoft.copy(alpha = 0.45f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickJumpModuleGrid(
    flags: FeatureFlags,
    isBusiness: Boolean,
    onNavigate: (AppScreen) -> Unit
) {
    val jumpScreens = remember(flags) {
        listOf(
            AppScreen.TRANSACTIONS,
            AppScreen.ACCOUNTS,
            AppScreen.NOTES,
            AppScreen.DEBTS,
            AppScreen.CLIENT_PROJECTS,
            AppScreen.GOALS,
            AppScreen.BUDGETS,
            AppScreen.RECURRING,
            AppScreen.SPLIT,
            AppScreen.CHECKLISTS,
            AppScreen.REPORTS,
            AppScreen.PEOPLE,
            AppScreen.REMINDERS,
            AppScreen.TASKS
        ).filter { flags.isScreenEnabled(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "QUICK JUMP & SEARCH SCOPE",
            fontFamily = PlusJakartaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            letterSpacing = 1.sp,
            color = GsMint
        )
        Text(
            text = "Type a keyword, merchant, client, note body, category, or exact amount (like 5500) to search all enabled modules.",
            fontFamily = PlusJakartaFontFamily,
            fontSize = 12.sp,
            color = GsMintSoft.copy(alpha = 0.72f),
            lineHeight = 17.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            jumpScreens.forEach { screen ->
                Surface(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(screen) }
                        .testTag("search_jump_${screen.route}"),
                    shape = RoundedCornerShape(12.dp),
                    color = GsCard,
                    border = BorderStroke(1.dp, GsBorder)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = screen.displayLabel(isBusiness),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun highlightMatch(text: String, query: String): AnnotatedString {
    val cleanQuery = query.trim()
    if (cleanQuery.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        val lowerText = text.lowercase()
        val lowerQuery = cleanQuery.lowercase()
        var startIndex = 0
        while (startIndex < lowerText.length) {
            val found = lowerText.indexOf(lowerQuery, startIndex)
            if (found < 0) break
            addStyle(
                style = SpanStyle(
                    background = GsMint.copy(alpha = 0.28f),
                    color = GsMintSoft,
                    fontWeight = FontWeight.Bold
                ),
                start = found,
                end = found + lowerQuery.length
            )
            startIndex = found + lowerQuery.length.coerceAtLeast(1)
        }
    }
}

private fun matchesTextOrNumber(
    qLower: String,
    qDigits: String,
    textBlob: String,
    vararg numericAmounts: Double
): Boolean {
    if (textBlob.lowercase().contains(qLower)) return true
    if (qDigits.isEmpty()) return false
    return numericAmounts.any { amt ->
        val paise = MemberExpenseReportEngine.toMinorUnits(amt)
        val whole = (paise / 100L).toString()
        val twoDec = String.format(java.util.Locale.US, "%.2f", paise / 100.0)
        val compact = twoDec.trimEnd('0').trimEnd('.')
        whole.contains(qDigits) || twoDec.replace(".", "").contains(qDigits) ||
            twoDec.contains(qDigits) || compact.contains(qDigits)
    }
}

private fun runGlobalSearch(
    rawQuery: String,
    filter: SearchFilter,
    state: AppUiState,
    cpSnapshot: ClientProjectsSnapshot,
    flags: FeatureFlags,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
): List<SearchResultSection> {
    val qLower = rawQuery.lowercase()
    val qDigits = rawQuery
        .replace(",", "")
        .replace("₹", "")
        .replace("$", "")
        .replace("৳", "")
        .replace("€", "")
        .replace("£", "")
        .replace(" ", "")
        .trim()
        .takeIf { s -> s.isNotEmpty() && s.all { ch -> ch.isDigit() || ch == '.' } }
        .orEmpty()

    val sections = ArrayList<SearchResultSection>()

    fun include(sectionFilter: SearchFilter): Boolean =
        filter == SearchFilter.ALL || filter == sectionFilter

    // 1. Transactions
    if (include(SearchFilter.TRANSACTIONS)) {
        val txHits = state.txs.filter { t ->
            val blob = buildString {
                append(t.categoryName.orEmpty()).append(' ')
                append(t.parentName.orEmpty()).append(' ')
                append(t.party.orEmpty()).append(' ')
                append(t.personName.orEmpty()).append(' ')
                append(t.note.orEmpty()).append(' ')
                append(t.accountName.orEmpty()).append(' ')
                append(t.toAccountName.orEmpty()).append(' ')
                append(t.entity.feeKind.orEmpty()).append(' ')
                append(t.beneficiaryMemberName.orEmpty()).append(' ')
                append(t.date)
            }
            matchesTextOrNumber(qLower, qDigits, blob, t.amount, t.entity.feeAmount)
        }.take(25).map { t ->
            val valueColor = when (t.type) {
                "income" -> GsMint
                "transfer" -> GsMintSoft
                else -> GsCoral
            }
            val sign = when (t.type) {
                "income" -> "+"
                "transfer" -> ""
                else -> "−"
            }
            GlobalSearchItem(
                stableId = "tx_${t.id}",
                section = SearchSectionKey.TRANSACTIONS,
                badge = t.type.replaceFirstChar { it.uppercase() },
                title = t.party?.takeIf { it.isNotBlank() }
                    ?: t.categoryName?.takeIf { it.isNotBlank() }
                    ?: t.note?.takeIf { it.isNotBlank() }
                    ?: "Entry",
                subtitle = listOfNotNull(
                    t.date,
                    t.accountName?.takeIf { it.isNotBlank() },
                    t.categoryName?.takeIf { it.isNotBlank() },
                    t.note?.takeIf { it.isNotBlank() }
                ).joinToString(" · "),
                rightValue = "$sign${FormatUtils.money(t.amount)}",
                rightTone = valueColor,
                icon = Icons.Default.SwapHoriz,
                action = {
                    onClose()
                    viewModel.openTransactionDetail(t)
                }
            )
        }
        if (txHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.TRANSACTIONS, txHits))
    }

    // 2. Accounts
    if (include(SearchFilter.ACCOUNTS)) {
        val accHits = state.accounts.filter { a ->
            val blob = "${a.name} ${a.institution.orEmpty()} ${a.type}"
            matchesTextOrNumber(qLower, qDigits, blob, a.balance, a.creditLimit, a.currentDue)
        }.map { a ->
            GlobalSearchItem(
                stableId = "acc_${a.id}",
                section = SearchSectionKey.ACCOUNTS,
                badge = if (a.isCreditCard) "Card" else a.type.uppercase(),
                title = a.name,
                subtitle = if (a.isCreditCard) {
                    "Limit ${FormatUtils.money(a.creditLimit)} · Avail ${FormatUtils.money(a.availableLimit)}"
                } else {
                    listOfNotNull(a.type.uppercase(), a.institution?.takeIf { it.isNotBlank() }).joinToString(" · ")
                },
                rightValue = if (a.isCreditCard && a.currentDue > 0) {
                    "Due ${FormatUtils.money(a.currentDue)}"
                } else {
                    FormatUtils.money(a.balance)
                },
                rightTone = if (a.isCreditCard && a.currentDue > 0) GsAmber else GsMint,
                icon = Icons.Default.AccountBalanceWallet,
                action = {
                    onClose()
                    viewModel.openAccountFromSearch(a.id)
                }
            )
        }
        if (accHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.ACCOUNTS, accHits))
    }

    // 3. Notes & Checklists (if featureFlags.notesAndChecklists)
    if (flags.notesAndChecklists && include(SearchFilter.NOTES)) {
        val noteHits = state.notes.filter { n ->
            "${n.title} ${n.content} ${n.tagsCsv}".lowercase().contains(qLower)
        }.map { n ->
            GlobalSearchItem(
                stableId = "note_${n.id}",
                section = SearchSectionKey.NOTES,
                badge = if (n.isPinned) "Pinned Note" else "Note",
                title = n.title.ifBlank { "Untitled Note" },
                subtitle = n.content.replace("\n", " ").trim().take(110) +
                    (if (n.tagsCsv.isNotBlank()) " · #${n.tagsCsv}" else ""),
                rightValue = null,
                rightTone = GsMintSoft,
                icon = Icons.Default.StickyNote2,
                action = {
                    onClose()
                    viewModel.openNoteFromSearch(n.id)
                }
            )
        }
        if (noteHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.NOTES, noteHits))
    }

    if (flags.notesAndChecklists && filter == SearchFilter.ALL) {
        val checklistHits = state.checklists.filter { cl ->
            val blob = "${cl.title} ${cl.category} ${cl.items.joinToString(" ") { it.title }}"
            matchesTextOrNumber(qLower, qDigits, blob, cl.totalEstimatedCost)
        }.map { cl ->
            GlobalSearchItem(
                stableId = "chk_${cl.id}",
                section = SearchSectionKey.CHECKLISTS,
                badge = "Checklist",
                title = cl.title,
                subtitle = "${cl.checkedCount}/${cl.totalCount} checked · ${cl.category}",
                rightValue = if (cl.trackCost) FormatUtils.money(cl.totalEstimatedCost) else null,
                rightTone = GsMintSoft,
                icon = Icons.Default.Checklist,
                action = {
                    onClose()
                    viewModel.navigateTo(AppScreen.CHECKLISTS)
                }
            )
        }
        if (checklistHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.CHECKLISTS, checklistHits))
    }

    // 4. Debts & Loans (if featureFlags.debtsAndLoans)
    if (flags.debtsAndLoans && include(SearchFilter.DEBTS)) {
        val debtHits = state.debts.filter { d ->
            val blob = "${d.partyName} ${d.entity.borrowerName.orEmpty()} ${d.phone.orEmpty()} ${d.reason.orEmpty()} ${d.entity.lenderType.orEmpty()}"
            matchesTextOrNumber(qLower, qDigits, blob, d.amount, d.remaining)
        }.map { d ->
            val isRec = d.kind == "receivable"
            GlobalSearchItem(
                stableId = "debt_${d.id}",
                section = SearchSectionKey.DEBTS,
                badge = if (d.entity.isMediatorLoan) "Mediator" else if (isRec) "Receivable" else "Payable",
                title = d.partyName,
                subtitle = listOfNotNull(
                    d.entity.borrowerName?.let { "Borrower: $it" },
                    d.dueDate?.let { "Due $it" },
                    d.reason?.takeIf { it.isNotBlank() }
                ).joinToString(" · "),
                rightValue = FormatUtils.money(d.remaining),
                rightTone = if (isRec) GsMint else GsAmber,
                icon = Icons.Default.Payments,
                action = {
                    onClose()
                    viewModel.openDebtFromSearch(d.id)
                }
            )
        }
        if (debtHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.DEBTS, debtHits))
    }

    // 5. Clients & Projects (if featureFlags.clientProjects)
    if (flags.clientProjects && include(SearchFilter.PROJECTS)) {
        val clientHits = cpSnapshot.clientRollups.filter { rollup ->
            val blob = "${rollup.client.name} ${rollup.client.phone.orEmpty()} ${rollup.client.notes.orEmpty()}"
            matchesTextOrNumber(
                qLower,
                qDigits,
                blob,
                rollup.totalContractPaise / 100.0,
                rollup.totalRemainingPaise / 100.0
            )
        }.map { rollup ->
            GlobalSearchItem(
                stableId = "client_${rollup.client.id}",
                section = SearchSectionKey.PROJECTS,
                badge = "Client",
                title = rollup.client.name,
                subtitle = "${FormatUtils.bn(rollup.projectCount)} project(s) · Contract ${ClientProjectEngine.formatPaise(rollup.totalContractPaise)}",
                rightValue = ClientProjectEngine.formatPaise(rollup.totalRemainingPaise),
                rightTone = GsMint,
                icon = Icons.Default.BusinessCenter,
                action = {
                    onClose()
                    viewModel.openClientFromSearch(rollup.client.id)
                }
            )
        }

        val projectHits = cpSnapshot.projectSummaries.filter { ps ->
            val blob = "${ps.project.title} ${ps.client?.name.orEmpty()} ${ps.project.status} ${ps.project.notes.orEmpty()}"
            matchesTextOrNumber(
                qLower,
                qDigits,
                blob,
                ps.project.contractValuePaise / 100.0,
                ps.totalReceivedPaise / 100.0,
                ps.remainingReceivablePaise / 100.0
            )
        }.map { ps ->
            GlobalSearchItem(
                stableId = "project_${ps.project.id}",
                section = SearchSectionKey.PROJECTS,
                badge = "Project",
                title = ps.project.title,
                subtitle = listOfNotNull(
                    ps.client?.name,
                    ps.project.status.replaceFirstChar { it.uppercase() },
                    "Profit ${ClientProjectEngine.formatPaise(ps.netProfitPaise)}"
                ).joinToString(" · "),
                rightValue = ClientProjectEngine.formatPaise(ps.project.contractValuePaise),
                rightTone = GsMintSoft,
                icon = Icons.Default.WorkOutline,
                action = {
                    onClose()
                    viewModel.openProjectFromSearch(ps.project.clientId, ps.project.id)
                }
            )
        }
        val combinedProjects = clientHits + projectHits
        if (combinedProjects.isNotEmpty()) {
            sections.add(SearchResultSection(SearchSectionKey.PROJECTS, combinedProjects))
        }
    }

    // 6. Goals & Budgets (if featureFlags.goalsAndBudgets)
    if (flags.goalsAndBudgets && include(SearchFilter.GOALS)) {
        val goalHits = state.goals.filter { g ->
            val blob = "${g.name} ${g.note.orEmpty()}"
            matchesTextOrNumber(qLower, qDigits, blob, g.saved, g.targetAmount)
        }.map { g ->
            GlobalSearchItem(
                stableId = "goal_${g.id}",
                section = SearchSectionKey.GOALS,
                badge = "Savings Goal",
                title = g.name,
                subtitle = "Target ${FormatUtils.money(g.targetAmount)} · ${FormatUtils.pct(g.progress)}",
                rightValue = FormatUtils.money(g.saved),
                rightTone = GsMint,
                icon = Icons.Default.TrackChanges,
                action = {
                    onClose()
                    viewModel.openGoalFromSearch(g.id)
                }
            )
        }
        val budgetHits = if (filter == SearchFilter.ALL) {
            state.budgets.filter { b ->
                val blob = "${b.name} ${b.items.joinToString(" ") { it.label }}"
                matchesTextOrNumber(qLower, qDigits, blob, b.amount, b.spent)
            }.map { b ->
                GlobalSearchItem(
                    stableId = "budget_${b.id}",
                    section = SearchSectionKey.GOALS,
                    badge = "Budget",
                    title = b.name,
                    subtitle = "${FormatUtils.pct(b.progress)} used of ${FormatUtils.money(b.amount)}",
                    rightValue = FormatUtils.money(b.spent),
                    rightTone = GsAmber,
                    icon = Icons.Default.Speed,
                    action = {
                        onClose()
                        viewModel.navigateTo(AppScreen.BUDGETS)
                    }
                )
            }
        } else emptyList()

        val combinedGoals = goalHits + budgetHits
        if (combinedGoals.isNotEmpty()) {
            sections.add(SearchResultSection(SearchSectionKey.GOALS, combinedGoals))
        }
    }

    // 7. Recurring Bills & Deposits (if featureFlags.recurringAndDeposits)
    if (flags.recurringAndDeposits && include(SearchFilter.RECURRING)) {
        val recHits = state.recurringPayments.filter { rp ->
            val blob = "${rp.name} ${rp.kind} ${rp.personName.orEmpty()} ${rp.note.orEmpty()} ${rp.entity.direction}"
            matchesTextOrNumber(qLower, qDigits, blob, rp.amount)
        }.map { rp ->
            GlobalSearchItem(
                stableId = "rec_${rp.id}",
                section = SearchSectionKey.RECURRING,
                badge = if (rp.isIncome) "Deposit / Income" else "Recurring",
                title = rp.name,
                subtitle = "${rp.frequency} · Next ${rp.nextDueDate}",
                rightValue = FormatUtils.money(rp.amount),
                rightTone = if (rp.isIncome) GsMint else GsAmber,
                icon = Icons.Default.Repeat,
                action = {
                    onClose()
                    viewModel.openRecurringFromSearch(rp.id)
                }
            )
        }
        if (recHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.RECURRING, recHits))
    }

    // 8. Split & Share (if featureFlags.splitAndShare & All)
    if (flags.splitAndShare && filter == SearchFilter.ALL) {
        val splitHits = state.groups.filter { g ->
            val blob = "${g.name} ${g.participants.joinToString(" ") { it.name }} ${g.expenses.joinToString(" ") { "${it.title} ${it.note.orEmpty()}" }}"
            matchesTextOrNumber(qLower, qDigits, blob, g.totalExpense)
        }.map { g ->
            GlobalSearchItem(
                stableId = "split_${g.id}",
                section = SearchSectionKey.SPLITS,
                badge = "Split Group",
                title = g.name,
                subtitle = "${g.participants.size} members · ${g.expenses.size} bills",
                rightValue = FormatUtils.money(g.totalExpense, compact = true),
                rightTone = GsMintSoft,
                icon = Icons.Default.Groups,
                action = {
                    onClose()
                    viewModel.navigateTo(AppScreen.SPLIT)
                }
            )
        }
        if (splitHits.isNotEmpty()) sections.add(SearchResultSection(SearchSectionKey.SPLITS, splitHits))
    }

    // 9. Contacts, Reminders & Tasks (when All is selected)
    if (filter == SearchFilter.ALL) {
        val peopleHits = state.people.filter { p ->
            val blob = "${p.name} ${p.company.orEmpty()} ${p.phone.orEmpty()} ${p.email.orEmpty()} ${p.notes.orEmpty()}"
            matchesTextOrNumber(qLower, qDigits, blob, p.transactionVolume)
        }.map { p ->
            GlobalSearchItem(
                stableId = "person_${p.id}",
                section = SearchSectionKey.OTHER,
                badge = "Contact",
                title = p.name,
                subtitle = listOfNotNull(p.company, p.phone, p.email).joinToString(" · ").ifBlank { p.kind },
                rightValue = if (p.transactionVolume > 0) FormatUtils.money(p.transactionVolume, compact = true) else null,
                rightTone = GsMintSoft,
                icon = Icons.Default.Person,
                action = {
                    onClose()
                    viewModel.navigateTo(AppScreen.PEOPLE)
                }
            )
        }

        val remHits = state.reminders.filter { r ->
            "${r.title} ${r.description.orEmpty()}".lowercase().contains(qLower)
        }.map { r ->
            GlobalSearchItem(
                stableId = "rem_${r.id}",
                section = SearchSectionKey.OTHER,
                badge = "Reminder",
                title = r.title,
                subtitle = "${r.remindAt.replace("T", " ")} · ${r.recurrence}",
                rightValue = null,
                rightTone = GsMintSoft,
                icon = Icons.Default.Event,
                action = {
                    onClose()
                    viewModel.navigateTo(AppScreen.REMINDERS)
                }
            )
        }

        val todoHits = state.todos.filter { td ->
            "${td.title} ${td.description.orEmpty()}".lowercase().contains(qLower)
        }.map { td ->
            GlobalSearchItem(
                stableId = "todo_${td.id}",
                section = SearchSectionKey.OTHER,
                badge = "Task",
                title = td.title,
                subtitle = "${td.priority.uppercase()} ${td.dueAt?.let { "· Due ${it.take(10)}" } ?: ""}",
                rightValue = null,
                rightTone = GsMintSoft,
                icon = Icons.Default.TaskAlt,
                action = {
                    onClose()
                    viewModel.navigateTo(AppScreen.TASKS)
                }
            )
        }

        val otherCombined = peopleHits + remHits + todoHits
        if (otherCombined.isNotEmpty()) {
            sections.add(SearchResultSection(SearchSectionKey.OTHER, otherCombined))
        }
    }

    return sections
}
