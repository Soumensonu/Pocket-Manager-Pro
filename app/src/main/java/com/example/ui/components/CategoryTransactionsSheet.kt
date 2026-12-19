package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CategoryEntity
import com.example.domain.CategorySlice
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.domain.TxRow
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.moveTransactionCategory
import com.example.viewmodel.undoLastDelete

const val CATEGORY_SHEET_ALL_ID = -1
const val CATEGORY_SHEET_UNCATEGORIZED_ID = -2

private val CatSheetBg = Color(0xFF0B1A16)
private val CatSheetCard = Color(0xFF102620)
private val CatSheetMint = Color(0xFF52E0A1)
private val CatSheetMintSoft = Color(0xFFA7EED0)
private val CatSheetCoral = Color(0xFFFF7A6E)
private val CatSheetAmber = Color(0xFFF3B755)
private val CatSheetBorder = Color(0xFF21463B)

/**
 * Interactive dark-emerald & mint ModalBottomSheet for exploring and managing
 * current-month expenses from the Home Dashboard "Where it went" breakdown.
 *
 * - Supports specific root category mode (`selectedCategoryId > 0`),
 *   "All Categories" mode (`selectedCategoryId == CATEGORY_SHEET_ALL_ID`),
 *   and "Uncategorized" mode (`selectedCategoryId == CATEGORY_SHEET_UNCATEGORIZED_ID`).
 * - Tapping any transaction row opens [TransactionDetailSheet] for Details / Modify / Split / Delete.
 * - Tapping the compact Move button opens a category picker for 1-tap reassignment + UNDO.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryTransactionsSheet(
    selectedCategoryId: Int?,
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onSelectCategoryId: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (selectedCategoryId == null) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pendingUndoEvent by viewModel.pendingUndoEvent.collectAsStateWithLifecycle()
    var moveTargetTx by remember { mutableStateOf<TxRow?>(null) }

    val dash = state.dash
    val today = dash?.today?.takeIf { it.isNotBlank() } ?: FormatUtils.todayStr()
    val monthStart = "${today.take(7)}-01"

    val parentMap = remember(state.allCategoriesFlat) {
        state.allCategoriesFlat.associate { it.id to it.parentId }
    }
    val categoryById = remember(state.allCategoriesFlat) {
        state.allCategoriesFlat.associateBy { it.id }
    }

    fun resolveRootCategoryId(catId: Int?): Int? {
        var cur = catId ?: return null
        var guard = 0
        while (parentMap[cur] != null && guard++ < 5) {
            cur = parentMap[cur] ?: break
        }
        return cur
    }

    // Current-month expense transactions (matches FinanceEngine.computeDashboard monthTx window)
    val monthExpenseTxs = remember(state.txs, monthStart, today) {
        state.txs
            .filter { it.type == "expense" && it.date in monthStart..today }
            .sortedWith(compareByDescending<TxRow> { it.date }.thenByDescending { it.id })
    }

    val uncategorizedTxs = remember(monthExpenseTxs) {
        monthExpenseTxs.filter { it.categoryId == null }
    }
    val uncategorizedPaise = remember(uncategorizedTxs) {
        uncategorizedTxs.sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
    }

    val slices: List<CategorySlice> = dash?.categorySplit ?: emptyList()
    val monthTotalPaise = remember(dash, monthExpenseTxs) {
        val dashPaise = dash?.let { MemberExpenseReportEngine.toMinorUnits(it.monthExpense) } ?: 0L
        if (dashPaise > 0L) dashPaise
        else monthExpenseTxs.sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
    }

    val isAllMode = selectedCategoryId == CATEGORY_SHEET_ALL_ID
    val isUncategorizedMode = selectedCategoryId == CATEGORY_SHEET_UNCATEGORIZED_ID
    val selectedSlice = remember(slices, selectedCategoryId) {
        if (selectedCategoryId > 0) slices.find { it.id == selectedCategoryId } else null
    }
    val selectedCategoryEntity = remember(categoryById, selectedCategoryId) {
        if (selectedCategoryId > 0) categoryById[selectedCategoryId] else null
    }

    val filteredTxs = remember(monthExpenseTxs, selectedCategoryId, parentMap) {
        when (selectedCategoryId) {
            CATEGORY_SHEET_ALL_ID -> monthExpenseTxs
            CATEGORY_SHEET_UNCATEGORIZED_ID -> monthExpenseTxs.filter { it.categoryId == null }
            else -> monthExpenseTxs.filter { resolveRootCategoryId(it.categoryId) == selectedCategoryId }
        }
    }

    val txFilteredPaise = remember(filteredTxs) {
        filteredTxs.sumOf { MemberExpenseReportEngine.toMinorUnits(it.amount) }
    }
    // Slice value can include account-backed Split & Share group expenses in FinanceEngine
    val slicePaise = remember(selectedSlice, txFilteredPaise, monthTotalPaise, isAllMode, uncategorizedPaise) {
        when {
            isAllMode -> monthTotalPaise
            isUncategorizedMode -> uncategorizedPaise
            selectedSlice != null -> MemberExpenseReportEngine.toMinorUnits(selectedSlice.value)
            else -> txFilteredPaise
        }
    }
    val splitExtraPaise = remember(slicePaise, txFilteredPaise, isAllMode, isUncategorizedMode) {
        if (!isAllMode && !isUncategorizedMode && slicePaise > txFilteredPaise) {
            slicePaise - txFilteredPaise
        } else 0L
    }

    val shareBp = remember(slicePaise, monthTotalPaise) {
        MemberExpenseReportEngine.shareBasisPoints(slicePaise, monthTotalPaise)
    }

    val headerTitle = when {
        isAllMode -> "All Categories"
        isUncategorizedMode -> "Uncategorized"
        else -> selectedSlice?.name ?: selectedCategoryEntity?.name ?: "Category"
    }
    val headerDotColor = when {
        isAllMode -> CatSheetMint
        isUncategorizedMode -> CatSheetAmber
        else -> parseHexColor(selectedSlice?.color ?: selectedCategoryEntity?.color ?: "#52E0A1")
    }

    val notesMap = remember(state.notes) { state.notes.associateBy { it.id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CatSheetBg,
        contentColor = Color.White,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = CatSheetMintSoft.copy(alpha = 0.4f))
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .navigationBarsPadding()
                .testTag("category_transactions_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(headerDotColor)
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("cat_sheet_title")
                        )
                        Text(
                            text = "This month · ${FormatUtils.formatDate(monthStart)} – ${FormatUtils.formatDate(today)}",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = CatSheetMintSoft.copy(alpha = 0.72f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cat_sheet_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close category transactions",
                            tint = CatSheetMintSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Summary Metric Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CatSheetCard)
                        .border(1.dp, CatSheetBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TOTAL SPENT",
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            color = CatSheetMintSoft.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = MemberExpenseReportEngine.formatMinorUnits(slicePaise),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = CatSheetCoral,
                            modifier = Modifier.testTag("cat_sheet_total_spent")
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CatSheetMint.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CatSheetMint.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = MemberExpenseReportEngine.formatBasisPointsPct(shareBp),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = CatSheetMint,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("cat_sheet_share_pct")
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, CatSheetBorder)
                        ) {
                            val countText = if (filteredTxs.size == 1) "1 entry" else "${filteredTxs.size} entries"
                            Text(
                                text = countText,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("cat_sheet_tx_count")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Category Filter Strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item(key = "all") {
                        CategoryFilterChip(
                            label = "All Categories",
                            dotColor = CatSheetMint,
                            selected = isAllMode,
                            tag = "cat_sheet_filter_all",
                            onClick = { onSelectCategoryId(CATEGORY_SHEET_ALL_ID) }
                        )
                    }
                    items(slices, key = { it.id }) { slice ->
                        CategoryFilterChip(
                            label = slice.name,
                            dotColor = parseHexColor(slice.color),
                            selected = selectedCategoryId == slice.id,
                            tag = "cat_sheet_filter_${slice.id}",
                            onClick = { onSelectCategoryId(slice.id) }
                        )
                    }
                    if (uncategorizedTxs.isNotEmpty()) {
                        item(key = "uncategorized") {
                            CategoryFilterChip(
                                label = "Uncategorized (${uncategorizedTxs.size})",
                                dotColor = CatSheetAmber,
                                selected = isUncategorizedMode,
                                tag = "cat_sheet_filter_uncat",
                                onClick = { onSelectCategoryId(CATEGORY_SHEET_UNCATEGORIZED_ID) }
                            )
                        }
                    }
                }

                if (splitExtraPaise > 0L) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CatSheetMint.copy(alpha = 0.08f))
                            .border(1.dp, CatSheetMint.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Includes Split & Share expenses",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = CatSheetMintSoft
                        )
                        Text(
                            text = MemberExpenseReportEngine.formatMinorUnits(splitExtraPaise),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = CatSheetMint
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Transaction List
                if (filteredTxs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CatSheetCard)
                            .border(1.dp, CatSheetBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No transactions in $headerTitle this month",
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Move entries from another category or add an expense to see them here.",
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = CatSheetMintSoft.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(
                            bottom = if (pendingUndoEvent != null) 76.dp else 18.dp
                        )
                    ) {
                        items(filteredTxs, key = { it.id }) { tx ->
                            val linkedNote = tx.linkedNoteId?.let { notesMap[it] }
                            CategoryTxRowCard(
                                tx = tx,
                                linkedNoteTitle = linkedNote?.title,
                                showLinkedNoteChip = state.featureFlags.notesAndChecklists && linkedNote != null,
                                showCategoryBadge = isAllMode || tx.parentName != null || tx.categoryId == null,
                                onOpenDetail = { viewModel.openTransactionDetail(tx) },
                                onOpenMovePicker = { moveTargetTx = tx }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Floating In-Sheet UNDO Banner (mirrors global UndoSnackbarHost while sheet is open)
            androidx.compose.animation.AnimatedVisibility(
                visible = pendingUndoEvent != null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                pendingUndoEvent?.let { evt ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF071511),
                        border = BorderStroke(1.dp, CatSheetMint.copy(alpha = 0.45f)),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = "Undo available",
                                tint = CatSheetMint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = evt.message,
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.5.sp,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    viewModel.undoLastDelete(evt.snapshot)
                                    viewModel.consumeUndoEvent(evt.eventId)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cat_sheet_undo_btn")
                            ) {
                                Text(
                                    text = "UNDO",
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = CatSheetMint
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 1-Tap Category Picker Dialog for Move action
    moveTargetTx?.let { tx ->
        MoveTransactionCategoryDialog(
            tx = tx,
            expenseCategories = remember(state.categories) {
                state.categories.filter { it.kind == "expense" }
            },
            onDismiss = { moveTargetTx = null },
            onSelectCategory = { newCatId ->
                moveTargetTx = null
                viewModel.moveTransactionCategory(tx.id, newCatId)
            }
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CatSheetMint.copy(alpha = 0.16f) else CatSheetCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) CatSheetMint.copy(alpha = 0.65f) else CatSheetBorder
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                color = if (selected) CatSheetMint else Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryTxRowCard(
    tx: TxRow,
    linkedNoteTitle: String?,
    showLinkedNoteChip: Boolean,
    showCategoryBadge: Boolean,
    onOpenDetail: () -> Unit,
    onOpenMovePicker: () -> Unit
) {
    val txPaise = remember(tx.amount) { MemberExpenseReportEngine.toMinorUnits(tx.amount) }
    val amountText = remember(txPaise) { MemberExpenseReportEngine.formatMinorUnits(txPaise) }
    val title = remember(tx) {
        tx.party?.takeIf { it.isNotBlank() }
            ?: tx.categoryName?.takeIf { it.isNotBlank() }
            ?: tx.note?.takeIf { it.isNotBlank() }
            ?: "Expense"
    }
    val catDotColor = remember(tx.categoryColor) { parseHexColor(tx.categoryColor) }
    val catLabel = when {
        tx.categoryId == null -> "Uncategorized"
        !tx.parentName.isNullOrBlank() && !tx.categoryName.isNullOrBlank() && tx.parentName != tx.categoryName ->
            "${tx.parentName} › ${tx.categoryName}"
        !tx.categoryName.isNullOrBlank() -> tx.categoryName!!
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CatSheetCard)
            .border(1.dp, CatSheetBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenDetail)
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("cat_sheet_tx_row_${tx.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(catDotColor)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${FormatUtils.formatDate(tx.date)} · ${tx.accountName ?: "Account"}",
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.5.sp,
                color = CatSheetMintSoft.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if ((showCategoryBadge && catLabel != null) || (showLinkedNoteChip && !linkedNoteTitle.isNullOrBlank())) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showCategoryBadge && catLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(1.dp, CatSheetBorder)
                        ) {
                            Text(
                                text = catLabel,
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp,
                                color = if (tx.categoryId == null) CatSheetAmber else CatSheetMintSoft,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (showLinkedNoteChip && !linkedNoteTitle.isNullOrBlank()) {
                        LinkedNoteCardChip(label = linkedNoteTitle)
                    }
                }
            }
        }

        Text(
            text = "−$amountText",
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.5.sp,
            color = CatSheetCoral
        )

        IconButton(
            onClick = onOpenMovePicker,
            modifier = Modifier.testTag("cat_sheet_move_tx_${tx.id}")
        ) {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = "Move transaction to another category",
                tint = CatSheetMint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun MoveTransactionCategoryDialog(
    tx: TxRow,
    expenseCategories: List<com.example.domain.CategoryNode>,
    onDismiss: () -> Unit,
    onSelectCategory: (Int?) -> Unit
) {
    val txPaise = remember(tx.amount) { MemberExpenseReportEngine.toMinorUnits(tx.amount) }
    val amountFormatted = remember(txPaise) { MemberExpenseReportEngine.formatMinorUnits(txPaise) }
    val flatOptions = remember(expenseCategories) {
        buildList<Pair<CategoryEntity, Boolean>> {
            expenseCategories.forEach { node ->
                add(node.entity to false)
                node.children.forEach { child ->
                    add(child to true)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CatSheetBg,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Move to Category",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White
                )
                Text(
                    text = "${tx.party?.takeIf { it.isNotBlank() } ?: tx.note?.takeIf { it.isNotBlank() } ?: "Expense"} · $amountFormatted",
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    color = CatSheetMintSoft.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(flatOptions, key = { it.first.id }) { (cat, isChild) ->
                    val isCurrent = tx.categoryId == cat.id
                    val dotColor = parseHexColor(cat.color)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (isChild) 14.dp else 0.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) CatSheetMint.copy(alpha = 0.16f) else CatSheetCard)
                            .border(
                                1.dp,
                                if (isCurrent) CatSheetMint.copy(alpha = 0.65f) else CatSheetBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !isCurrent) { onSelectCategory(cat.id) }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("cat_picker_option_${cat.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isChild) 8.dp else 10.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = cat.name,
                            fontFamily = if (isChild) PlusJakartaFontFamily else SoraFontFamily,
                            fontWeight = if (isCurrent || !isChild) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = if (isChild) 12.5.sp else 13.5.sp,
                            color = if (isCurrent) CatSheetMint else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCurrent) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Current category",
                                tint = CatSheetMint,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = CatSheetMintSoft.copy(alpha = 0.55f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = "Cancel",
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = CatSheetMintSoft
                )
            }
        }
    )
}
