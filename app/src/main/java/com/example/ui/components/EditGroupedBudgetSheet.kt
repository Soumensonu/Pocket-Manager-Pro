package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.BudgetEntity
import com.example.domain.BudgetDetail
import com.example.domain.FormatUtils
import com.example.ui.screens.budgetTemplateIcon
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.GroupedBudgetEditRow
import com.example.viewmodel.allocateEqualTotalPaise
import com.example.viewmodel.allocateTotalByBasisPoints
import com.example.viewmodel.amountPaiseFromPercentBps
import com.example.viewmodel.formatBudgetBpsForInput
import com.example.viewmodel.formatBudgetPaiseForInput
import com.example.viewmodel.formatBudgetTemplatePaise
import com.example.viewmodel.parseBudgetPercentBps
import com.example.viewmodel.parseBudgetTemplateAmountPaise
import com.example.viewmodel.percentBpsFromAmountPaise
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Shared 3-button allocation bar ("Auto-fill %", "Split Equally", "Reset")
 * used by both Apply Template and Edit Grouped Budget sheets.
 */
@Composable
fun BudgetAllocationControlsRow(
    enabled: Boolean,
    hasSuggestedHint: String?,
    onAutoFillSuggested: () -> Unit,
    onSplitEqually: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PocketBtn(
                text = stringResource(R.string.budget_tpl_alloc_autofill_short),
                variant = BtnVariant.AMBER,
                size = BtnSize.SM,
                enabled = enabled,
                icon = {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                },
                onClick = onAutoFillSuggested,
                testTag = "budget_alloc_autofill_button",
                modifier = Modifier.weight(1.15f)
            )
            PocketBtn(
                text = stringResource(R.string.budget_tpl_alloc_split_equally),
                variant = BtnVariant.OUTLINE,
                size = BtnSize.SM,
                enabled = enabled,
                icon = {
                    Icon(
                        imageVector = Icons.Default.PieChart,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                },
                onClick = onSplitEqually,
                testTag = "budget_alloc_split_equally_button",
                modifier = Modifier.weight(1.15f)
            )
            PocketBtn(
                text = stringResource(R.string.budget_tpl_alloc_reset),
                variant = BtnVariant.GHOST,
                size = BtnSize.SM,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                },
                onClick = onReset,
                testTag = "budget_alloc_reset_button",
                modifier = Modifier.weight(0.75f)
            )
        }
        if (!hasSuggestedHint.isNullOrBlank()) {
            Text(
                text = hasSuggestedHint,
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                color = if (c.isDark) Color(0xFFF2B455) else Color(0xFFB45309),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_alloc_no_suggested_hint")
            )
        }
    }
}

private data class EditGroupRowDraft(
    val rowKey: String,
    val existingBudget: BudgetEntity?,
    val categoryId: Int,
    val name: String,
    val colorHex: String,
    val amountText: String,
    val percentText: String,
    val suggestedBps: Int = 0,
    val lastEdited: String = "amt"
)

private fun doubleToPaiseExact(amount: Double): Long {
    if (!amount.isFinite()) return 0L
    return runCatching {
        BigDecimal.valueOf(amount)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }.getOrDefault(0L)
}

/**
 * Full-height non-swipe-dismissible sheet for editing an entire grouped budget plan at once:
 * - Pre-filled title, dates, note, and all category rows with dual ₹ / % inputs
 * - Allocation controls (Auto-fill %, Split Equally, Reset)
 * - Per-row remove (when > 1 row) and inline + Add Category
 * - Sticky bottom footer outside the scroll column with navigationBarsPadding() + imePadding()
 * - Unsaved-changes discard guard on back/close
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditGroupedBudgetSheet(
    planTitle: String,
    iconKey: String?,
    period: String,
    rowsInput: List<BudgetDetail>,
    suggestedBpsByCatId: Map<Int, Int>,
    state: AppUiState,
    onClose: () -> Unit,
    onSave: (
        planTitle: String,
        newStartDate: String,
        newEndDate: String,
        newNote: String?,
        rows: List<GroupedBudgetEditRow>
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }
    val currSymbol = FormatUtils.currencySymbol()
    val first = rowsInput.firstOrNull() ?: return

    val initialStart = first.startDate
    val initialEnd = first.endDate
    val initialNote = first.note ?: ""
    val initialTotalPaise = remember(rowsInput) {
        rowsInput.sumOf { doubleToPaiseExact(it.amount) }
    }
    val initialRowKeys = remember(rowsInput) { rowsInput.map { "existing_${it.id}" } }

    var editableTitle by remember(first.planKey) { mutableStateOf(planTitle) }
    var startDate by remember(first.planKey) { mutableStateOf(initialStart) }
    var endDate by remember(first.planKey) { mutableStateOf(initialEnd) }
    var note by remember(first.planKey) { mutableStateOf(initialNote) }
    var totalBudgetText by remember(first.planKey) {
        mutableStateOf(formatBudgetPaiseForInput(initialTotalPaise))
    }
    var noSuggestedHint by remember { mutableStateOf<String?>(null) }
    var showAddCategoryPicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    var rows by remember(first.planKey, rowsInput, mainExpenseCats, suggestedBpsByCatId) {
        mutableStateOf(
            rowsInput.map { b ->
                val cat = mainExpenseCats.find { it.id == b.categoryId }
                val amtPaise = doubleToPaiseExact(b.amount)
                val pctBps = percentBpsFromAmountPaise(initialTotalPaise, amtPaise)
                val cid = b.categoryId ?: mainExpenseCats.firstOrNull()?.id ?: 0
                EditGroupRowDraft(
                    rowKey = "existing_${b.id}",
                    existingBudget = b.entity,
                    categoryId = cid,
                    name = b.name,
                    colorHex = cat?.color ?: "#0B6B54",
                    amountText = formatBudgetPaiseForInput(amtPaise),
                    percentText = formatBudgetBpsForInput(pctBps),
                    suggestedBps = suggestedBpsByCatId[cid] ?: 0,
                    lastEdited = "amt"
                )
            }
        )
    }

    val totalBudgetPaise by remember(totalBudgetText) {
        derivedStateOf { parseBudgetTemplateAmountPaise(totalBudgetText) ?: 0L }
    }
    val liveTotalPaise by remember(rows) {
        derivedStateOf { rows.sumOf { parseBudgetTemplateAmountPaise(it.amountText) ?: 0L } }
    }
    val positiveCount by remember(rows) {
        derivedStateOf { rows.count { (parseBudgetTemplateAmountPaise(it.amountText) ?: 0L) > 0L } }
    }

    val hasUnsavedChanges by remember(
        editableTitle, startDate, endDate, note, rows, initialStart, initialEnd, initialNote, planTitle
    ) {
        derivedStateOf {
            editableTitle != planTitle ||
                startDate != initialStart ||
                endDate != initialEnd ||
                note != initialNote ||
                rows.map { it.rowKey } != initialRowKeys ||
                rows.any { row ->
                    val orig = row.existingBudget ?: return@any true
                    val origPaise = doubleToPaiseExact(orig.amount)
                    val curPaise = parseBudgetTemplateAmountPaise(row.amountText) ?: -1L
                    row.name.trim() != orig.name.trim() || curPaise != origPaise
                }
        }
    }

    val requestClose: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (hasUnsavedChanges) showDiscardDialog = true else onClose()
    }

    val availableToAdd = remember(mainExpenseCats, rows) {
        val usedNames = rows.map { it.name.trim().lowercase() }.toSet()
        mainExpenseCats.filter { it.name.trim().lowercase() !in usedNames }
    }

    val errInvalidDates = stringResource(R.string.budget_tpl_err_invalid_dates)
    val errDateOrder = stringResource(R.string.budget_tpl_err_date_order)
    val errInvalidAmount = stringResource(R.string.budget_tpl_err_invalid_amount)
    val errInvalidPercent = stringResource(R.string.budget_tpl_err_invalid_percent)
    val errNoPositive = stringResource(R.string.budget_tpl_err_no_positive_amount)
    val noSuggestedMsg = stringResource(R.string.budget_tpl_alloc_no_suggested_hint)
    val notePlaceholder = stringResource(
        if (period.equals("event", ignoreCase = true)) {
            R.string.budget_tpl_apply_note_placeholder_event
        } else {
            R.string.budget_tpl_apply_note_placeholder
        }
    )

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler(onBack = requestClose)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.95f)
                    .widthIn(max = 600.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (c.isDark) Color(0xFF0E1B16) else c.paper50)
                    .border(
                        1.dp,
                        if (c.isDark) c.mint.copy(alpha = 0.22f) else c.ink900.copy(alpha = 0.08f),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.14f))
                                .border(1.dp, c.mint.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = budgetTemplateIcon(iconKey),
                                contentDescription = null,
                                tint = if (c.isDark) c.mint else c.brand600,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.budget_group_edit_title),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = c.ink900
                            )
                            Text(
                                text = stringResource(R.string.budget_group_edit_subtitle),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                    IconButton(
                        onClick = requestClose,
                        modifier = Modifier.testTag("edit_grouped_budget_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.budget_tpl_close_desc),
                            tint = c.ink600,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PocketField(label = stringResource(R.string.budget_group_edit_plan_name_label)) {
                        PocketInput(
                            value = editableTitle,
                            onValueChange = { editableTitle = it },
                            placeholder = stringResource(R.string.budget_tpl_default_group_name),
                            modifier = Modifier.testTag("edit_grouped_budget_title_input")
                        )
                    }

                    // Live total summary banner
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (c.isDark) Color(0xFF132A22) else c.brand50)
                            .border(1.dp, c.mint.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.budget_tpl_apply_total_label),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = c.ink600
                            )
                            Text(
                                text = stringResource(R.string.budget_tpl_apply_count_hint, positiveCount),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.sp,
                                color = if (c.isDark) c.mint else c.brand700
                            )
                        }
                        Text(
                            text = formatBudgetTemplatePaise(liveTotalPaise),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = if (c.isDark) c.mint else c.brand700
                        )
                    }

                    // Total Budget + 3-button allocation controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (c.isDark) Color(0xFF14241E) else c.paper200.copy(alpha = 0.45f))
                            .border(1.dp, c.brand500.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PocketField(
                            label = stringResource(R.string.budget_tpl_total_budget_label, currSymbol)
                        ) {
                            PocketInput(
                                value = totalBudgetText,
                                onValueChange = { nextTotal ->
                                    totalBudgetText = nextTotal
                                    noSuggestedHint = null
                                    val newTotalPaise = parseBudgetTemplateAmountPaise(nextTotal) ?: 0L
                                    rows = rows.map { row ->
                                        if (newTotalPaise <= 0L) {
                                            row
                                        } else if (row.lastEdited == "pct") {
                                            val bps = parseBudgetPercentBps(row.percentText) ?: 0
                                            val amt = amountPaiseFromPercentBps(newTotalPaise, bps)
                                            row.copy(amountText = formatBudgetPaiseForInput(amt))
                                        } else {
                                            val amt = parseBudgetTemplateAmountPaise(row.amountText) ?: 0L
                                            val bps = percentBpsFromAmountPaise(newTotalPaise, amt)
                                            row.copy(percentText = formatBudgetBpsForInput(bps))
                                        }
                                    }
                                },
                                placeholder = stringResource(R.string.budget_tpl_total_budget_placeholder),
                                leadingText = currSymbol,
                                keyboardType = KeyboardType.Decimal,
                                autoCapitalize = false
                            )
                        }

                        BudgetAllocationControlsRow(
                            enabled = totalBudgetPaise > 0L && rows.isNotEmpty(),
                            hasSuggestedHint = noSuggestedHint,
                            onAutoFillSuggested = {
                                if (totalBudgetPaise <= 0L || rows.isEmpty()) return@BudgetAllocationControlsRow
                                val weights = rows.map { it.suggestedBps }
                                if (weights.none { it > 0 }) {
                                    noSuggestedHint = noSuggestedMsg
                                    return@BudgetAllocationControlsRow
                                }
                                noSuggestedHint = null
                                val allocated = allocateTotalByBasisPoints(totalBudgetPaise, weights)
                                rows = rows.mapIndexed { idx, row ->
                                    row.copy(
                                        amountText = formatBudgetPaiseForInput(allocated.getOrElse(idx) { 0L }),
                                        percentText = formatBudgetBpsForInput(weights.getOrElse(idx) { 0 }),
                                        lastEdited = "pct"
                                    )
                                }
                            },
                            onSplitEqually = {
                                if (totalBudgetPaise <= 0L || rows.isEmpty()) return@BudgetAllocationControlsRow
                                noSuggestedHint = null
                                val allocated = allocateEqualTotalPaise(totalBudgetPaise, rows.size)
                                rows = rows.mapIndexed { idx, row ->
                                    val paise = allocated.getOrElse(idx) { 0L }
                                    val bps = percentBpsFromAmountPaise(totalBudgetPaise, paise)
                                    row.copy(
                                        amountText = formatBudgetPaiseForInput(paise),
                                        percentText = formatBudgetBpsForInput(bps),
                                        lastEdited = "amt"
                                    )
                                }
                            },
                            onReset = {
                                noSuggestedHint = null
                                rows = rows.map { it.copy(amountText = "", percentText = "", lastEdited = "amt") }
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PocketField(
                            label = stringResource(R.string.budget_tpl_apply_start_label),
                            modifier = Modifier.weight(1f)
                        ) {
                            PocketDateInput(
                                value = startDate,
                                onValueChange = { startDate = it },
                                modifier = Modifier.testTag("edit_grouped_budget_start_input")
                            )
                        }
                        PocketField(
                            label = stringResource(R.string.budget_tpl_apply_end_label),
                            modifier = Modifier.weight(1f)
                        ) {
                            PocketDateInput(
                                value = endDate,
                                onValueChange = { endDate = it },
                                modifier = Modifier.testTag("edit_grouped_budget_end_input")
                            )
                        }
                    }

                    HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                    rows.forEachIndexed { idx, row ->
                        val dotColor = parseHexColor(row.colorHex, c.brand600)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (c.isDark) Color(0xFF152720) else c.brand50.copy(alpha = 0.5f))
                                .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = row.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = c.ink900,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (rows.size > 1) {
                                    IconButton(
                                        onClick = {
                                            rows = rows.filterNot { it.rowKey == row.rowKey }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.budget_tpl_apply_remove_row_desc),
                                            tint = c.coral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PocketInput(
                                    value = row.amountText,
                                    onValueChange = { nextAmt ->
                                        val amtPaise = parseBudgetTemplateAmountPaise(nextAmt)
                                        val nextPctText = if (totalBudgetPaise > 0L && amtPaise != null) {
                                            formatBudgetBpsForInput(percentBpsFromAmountPaise(totalBudgetPaise, amtPaise))
                                        } else {
                                            row.percentText
                                        }
                                        rows = rows.toMutableList().also { list ->
                                            list[idx] = row.copy(
                                                amountText = nextAmt,
                                                percentText = nextPctText,
                                                lastEdited = "amt"
                                            )
                                        }
                                    },
                                    placeholder = stringResource(R.string.budget_tpl_apply_amount_placeholder),
                                    leadingText = currSymbol,
                                    keyboardType = KeyboardType.Decimal,
                                    autoCapitalize = false,
                                    modifier = Modifier.weight(1.35f)
                                )
                                PocketInput(
                                    value = row.percentText,
                                    onValueChange = { nextPct ->
                                        val bps = parseBudgetPercentBps(nextPct)
                                        val nextAmtText = if (totalBudgetPaise > 0L && bps != null) {
                                            formatBudgetPaiseForInput(amountPaiseFromPercentBps(totalBudgetPaise, bps))
                                        } else {
                                            row.amountText
                                        }
                                        rows = rows.toMutableList().also { list ->
                                            list[idx] = row.copy(
                                                percentText = nextPct,
                                                amountText = nextAmtText,
                                                lastEdited = "pct"
                                            )
                                        }
                                    },
                                    placeholder = stringResource(R.string.budget_tpl_percent_placeholder),
                                    trailingIcon = {
                                        Text(
                                            text = stringResource(R.string.budget_tpl_mode_percent),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (c.isDark) c.mint else c.brand700,
                                            modifier = Modifier.padding(end = 10.dp)
                                        )
                                    },
                                    keyboardType = KeyboardType.Decimal,
                                    autoCapitalize = false,
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }
                    }

                    PocketBtn(
                        text = stringResource(R.string.budget_tpl_apply_add_category),
                        variant = BtnVariant.OUTLINE,
                        size = BtnSize.SM,
                        block = true,
                        onClick = { showAddCategoryPicker = !showAddCategoryPicker },
                        testTag = "edit_grouped_budget_add_category_button"
                    )

                    if (showAddCategoryPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (c.isDark) Color(0xFF13241D) else c.paper200.copy(alpha = 0.55f))
                                .border(1.dp, c.brand500.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.budget_tpl_apply_pick_category),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = c.ink800
                            )
                            if (availableToAdd.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.budget_tpl_apply_no_more_categories),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.ink600
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    availableToAdd.forEach { cat ->
                                        val dotColor = parseHexColor(cat.color, c.brand600)
                                        Row(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(c.paper50)
                                                .border(1.dp, c.ink900.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    rows = rows + EditGroupRowDraft(
                                                        rowKey = "new_${cat.id}_${rows.size}",
                                                        existingBudget = null,
                                                        categoryId = cat.id,
                                                        name = cat.name,
                                                        colorHex = cat.color,
                                                        amountText = "",
                                                        percentText = "",
                                                        suggestedBps = suggestedBpsByCatId[cat.id] ?: 0,
                                                        lastEdited = "amt"
                                                    )
                                                    showAddCategoryPicker = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Text(
                                                text = cat.name,
                                                fontFamily = PlusJakartaFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                color = c.ink900
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    PocketField(label = stringResource(R.string.budget_tpl_apply_note_label)) {
                        PocketInput(
                            value = note,
                            onValueChange = { note = it },
                            placeholder = notePlaceholder
                        )
                    }
                }

                // Sticky Bottom Footer (outside scroll column)
                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (c.isDark) Color(0xFF0E1B16) else c.paper50)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PocketBtn(
                        text = stringResource(R.string.budget_tpl_cancel_button),
                        variant = BtnVariant.GHOST,
                        onClick = requestClose,
                        modifier = Modifier.weight(1f)
                    )
                    PocketBtn(
                        text = stringResource(R.string.budget_group_edit_save_cta),
                        enabled = positiveCount > 0,
                        onClick = {
                            if (!isValidYmdDate(startDate) || !isValidYmdDate(endDate)) {
                                onValidationError(errInvalidDates)
                                return@PocketBtn
                            }
                            if (endDate.trim() < startDate.trim()) {
                                onValidationError(errDateOrder)
                                return@PocketBtn
                            }
                            val parsedRows = mutableListOf<GroupedBudgetEditRow>()
                            for (row in rows) {
                                if (row.percentText.isNotBlank() && parseBudgetPercentBps(row.percentText) == null) {
                                    onValidationError(errInvalidPercent)
                                    return@PocketBtn
                                }
                                val paise = parseBudgetTemplateAmountPaise(row.amountText)
                                if (paise == null) {
                                    onValidationError(errInvalidAmount)
                                    return@PocketBtn
                                }
                                if (paise > 0L) {
                                    parsedRows += GroupedBudgetEditRow(
                                        existingBudget = row.existingBudget,
                                        categoryId = row.categoryId,
                                        name = row.name,
                                        amountPaise = paise
                                    )
                                }
                            }
                            if (parsedRows.isEmpty()) {
                                onValidationError(errNoPositive)
                                return@PocketBtn
                            }
                            onSave(
                                editableTitle.trim().ifBlank { planTitle },
                                startDate.trim(),
                                endDate.trim(),
                                note.trim().takeIf { it.isNotEmpty() },
                                parsedRows
                            )
                        },
                        testTag = "edit_grouped_budget_save_button",
                        modifier = Modifier.weight(1.7f)
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = if (c.isDark) Color(0xFF10211B) else c.paper50,
            title = {
                Text(
                    text = stringResource(R.string.budget_tpl_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = c.ink900
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.budget_tpl_discard_body),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = c.ink700
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onClose()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.budget_tpl_discard_button),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(
                        text = stringResource(R.string.budget_tpl_keep_editing_button),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = if (c.isDark) c.mint else c.brand700
                    )
                }
            }
        )
    }
}
