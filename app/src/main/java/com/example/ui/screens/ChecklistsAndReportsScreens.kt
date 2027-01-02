package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ChecklistItemEntity
import com.example.domain.ChecklistDetail
import com.example.domain.ChecklistPricing
import com.example.domain.CustomDropdownKeys
import com.example.domain.FinanceEngine
import com.example.domain.FormatUtils
import java.math.BigDecimal
import com.example.ui.components.*
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.requestDeleteChecklist
import com.example.viewmodel.requestDeleteChecklistItem

private val CHECKLIST_COLORS = listOf("#0b6b54", "#e39a2c", "#0e7490", "#7c3aed", "#dc4c3f", "#1d4ed8")

@Composable
private fun checklistCategoryOptions(): List<Pair<String, String>> = listOf(
    "Shopping / Bazar" to stringResource(R.string.checklist_cat_shopping),
    "Study Plan" to stringResource(R.string.checklist_cat_study),
    "Travel / Packing" to stringResource(R.string.checklist_cat_travel),
    "Work / Project" to stringResource(R.string.checklist_cat_work),
    "Daily Routine" to stringResource(R.string.checklist_cat_routine),
    "General List" to stringResource(R.string.checklist_cat_general)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChecklistsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onOpenAiImport: () -> Unit = {}
) {
    val c = PocketTheme.colors
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val catOptions = checklistCategoryOptions()

    // In-screen Overview (null) vs Detail (non-null) navigation
    var selectedChecklistId by remember { mutableStateOf<Int?>(null) }

    // Create / Edit Checklist modal state
    var createModalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Shopping / Bazar") }
    var color by remember { mutableStateOf("#0b6b54") }
    var trackCost by remember { mutableStateOf(true) }

    // Add item input states
    var newItemText by remember { mutableStateOf("") }
    var newItemQty by remember { mutableStateOf("") }
    var newItemCost by remember { mutableStateOf("") }

    // Edit item modal state
    var editingItem by remember { mutableStateOf<ChecklistItemEntity?>(null) }

    // Convert to expense modal state
    var convertModalOpen by remember { mutableStateOf(false) }
    var convertAccountId by remember(state.accounts) { mutableStateOf(state.accounts.firstOrNull()?.id) }
    var convertCategoryId by remember { mutableStateOf<Int?>(null) }
    var convertAmountInput by remember { mutableStateOf("") }
    var convertAmountError by remember { mutableStateOf(false) }

    val pinnedWidgetChecklistId by viewModel.pinnedWidgetChecklistId.collectAsStateWithLifecycle()
    val pendingOpenChecklistId by viewModel.pendingOpenChecklistId.collectAsStateWithLifecycle()

    // Deep-link from Home Widget tap directly to that checklist
    LaunchedEffect(pendingOpenChecklistId, state.checklists) {
        val targetId = pendingOpenChecklistId ?: return@LaunchedEffect
        if (state.checklists.any { it.id == targetId && !it.isArchived }) {
            newItemText = ""
            newItemQty = ""
            newItemCost = ""
            selectedChecklistId = targetId
        }
        viewModel.consumePendingOpenChecklistId()
    }

    // Safely return to Overview if the currently open checklist is deleted
    LaunchedEffect(state.checklists, selectedChecklistId) {
        if (selectedChecklistId != null && state.checklists.none { it.id == selectedChecklistId }) {
            selectedChecklistId = null
            editingItem = null
            convertModalOpen = false
        }
    }

    val selectedChecklist: ChecklistDetail? = remember(state.checklists, selectedChecklistId) {
        selectedChecklistId?.let { id -> state.checklists.find { it.id == id } }
    }

    // Intercept system back when inside Detail view
    BackHandler(
        enabled = selectedChecklistId != null &&
            !createModalOpen &&
            !convertModalOpen &&
            editingItem == null
    ) {
        selectedChecklistId = null
    }

    val nonArchivedChecklists = remember(state.checklists) {
        state.checklists.filter { !it.isArchived }
    }
    val activeChecklists = remember(nonArchivedChecklists) {
        nonArchivedChecklists.filter { it.totalCount == 0 || it.checkedCount < it.totalCount }
    }
    val completedChecklists = remember(nonArchivedChecklists) {
        nonArchivedChecklists.filter { it.totalCount > 0 && it.checkedCount == it.totalCount }
    }

    val activeItemsTotal = remember(activeChecklists) { activeChecklists.sumOf { it.totalCount } }
    val activeItemsDone = remember(activeChecklists) { activeChecklists.sumOf { it.checkedCount } }
    val activeEstimatedPaise = remember(activeChecklists) {
        activeChecklists
            .filter { it.trackCost }
            .sumOf { FinanceEngine.toPaise(it.totalEstimatedCost) }
    }

    val openCreateModal: () -> Unit = {
        editId = null
        title = ""
        category = "Shopping / Bazar"
        color = "#0b6b54"
        trackCost = true
        createModalOpen = true
    }

    val openEditChecklistModal: (ChecklistDetail) -> Unit = { cl ->
        editId = cl.id
        title = cl.title
        category = cl.category
        color = cl.color
        trackCost = cl.trackCost
        createModalOpen = true
    }

    PocketSpeedDialFab(
        fabTestTag = "new_checklist_button",
        contentDescription = stringResource(R.string.checklist_new_cd),
        onDirectClick = openCreateModal
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (selectedChecklist == null) {
            // ==================== OVERVIEW MODE ====================
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = stringResource(R.string.checklist_stat_active_label),
                    value = FormatUtils.bn(activeChecklists.size),
                    sub = stringResource(
                        R.string.checklist_stat_items_done,
                        FormatUtils.bn(activeItemsDone),
                        FormatUtils.bn(activeItemsTotal)
                    ),
                    tone = BadgeTone.GOOD,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = stringResource(R.string.checklist_stat_est_label),
                    value = FormatUtils.money(FinanceEngine.fromPaise(activeEstimatedPaise), compact = true),
                    sub = stringResource(R.string.checklist_stat_est_sub),
                    tone = BadgeTone.WARN,
                    modifier = Modifier.weight(1f)
                )
            }

            if (nonArchivedChecklists.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    CompactAiImportButton(onClick = onOpenAiImport)
                }
                Panel {
                    EmptyStateBox(
                        title = stringResource(R.string.checklist_empty_title),
                        sub = stringResource(R.string.checklist_empty_sub)
                    )
                }
            } else {
                // Top Section: Active Checklists
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.checklist_section_active),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.ink900
                            )
                            PocketBadge(
                                text = stringResource(R.string.checklist_section_active_count, activeChecklists.size),
                                tone = if (activeChecklists.isNotEmpty()) BadgeTone.BRAND else BadgeTone.NEUTRAL
                            )
                        }
                        CompactAiImportButton(onClick = onOpenAiImport)
                    }

                    if (activeChecklists.isEmpty()) {
                        Panel {
                            EmptyStateBox(
                                title = stringResource(R.string.checklist_active_empty_title),
                                sub = stringResource(R.string.checklist_active_empty_sub)
                            )
                        }
                    } else {
                        activeChecklists.forEach { cl ->
                            ChecklistOverviewCard(
                                checklist = cl,
                                categoryLabel = catOptions.find { it.first == cl.category }?.second ?: cl.category,
                                isCompleted = false,
                                isPinnedToWidget = cl.id == pinnedWidgetChecklistId,
                                onTogglePinWidget = { viewModel.togglePinChecklistToWidget(cl.id, cl.title) },
                                onOpen = {
                                    newItemText = ""
                                    newItemQty = ""
                                    newItemCost = ""
                                    selectedChecklistId = cl.id
                                },
                                onEdit = { openEditChecklistModal(cl) },
                                onDelete = { viewModel.requestDeleteChecklist(cl.id) }
                            )
                        }
                    }
                }

                // Bottom Section: Completed / Achieved Checklists
                if (completedChecklists.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.checklist_section_completed),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.ink900
                            )
                            PocketBadge(
                                text = stringResource(
                                    R.string.checklist_section_completed_count,
                                    completedChecklists.size
                                ),
                                tone = BadgeTone.GOOD
                            )
                        }

                        completedChecklists.forEach { cl ->
                            ChecklistOverviewCard(
                                checklist = cl,
                                categoryLabel = catOptions.find { it.first == cl.category }?.second ?: cl.category,
                                isCompleted = true,
                                isPinnedToWidget = cl.id == pinnedWidgetChecklistId,
                                onTogglePinWidget = { viewModel.togglePinChecklistToWidget(cl.id, cl.title) },
                                onOpen = {
                                    newItemText = ""
                                    newItemQty = ""
                                    newItemCost = ""
                                    selectedChecklistId = cl.id
                                },
                                onEdit = null,
                                onDelete = { viewModel.requestDeleteChecklist(cl.id) }
                            )
                        }
                    }
                }
            }
        } else {
            // ==================== DETAIL MODE ====================
            val accent = parseHexColor(selectedChecklist.color)
            val isStudyList = selectedChecklist.category.contains("Study", ignoreCase = true)
            val categoryLabel = catOptions.find { it.first == selectedChecklist.category }?.second
                ?: selectedChecklist.category
            val addNameFocus = remember { FocusRequester() }
            val addQtyFocus = remember { FocusRequester() }
            val addCostFocus = remember { FocusRequester() }

            val parsedAddQty = if (selectedChecklist.trackCost) ChecklistPricing.parseDecimal(newItemQty) else null
            val parsedAddUnitPrice = if (selectedChecklist.trackCost) ChecklistPricing.parseDecimal(newItemCost) else null
            val effectiveAddQty = parsedAddQty?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
            val addUnitPricePaise = parsedAddUnitPrice?.let { ChecklistPricing.toPaise(it) } ?: 0L
            val addTotalPaise = if (selectedChecklist.trackCost && addUnitPricePaise > 0L) {
                ChecklistPricing.computeTotalPaise(effectiveAddQty, addUnitPricePaise)
            } else {
                0L
            }

            val submitAddItem: () -> Unit = {
                val (savedQty, savedCostDouble) = if (selectedChecklist.trackCost) {
                    val qtyVal = parsedAddQty?.takeIf { it > BigDecimal.ZERO }
                    val priceVal = parsedAddUnitPrice?.takeIf { it > BigDecimal.ZERO }
                    when {
                        priceVal != null && qtyVal != null -> {
                            val totalP = ChecklistPricing.computeTotalPaise(qtyVal, ChecklistPricing.toPaise(priceVal))
                            ChecklistPricing.encodeUnitPricing(qtyVal, priceVal) to FinanceEngine.fromPaise(totalP)
                        }
                        priceVal != null -> {
                            val totalP = ChecklistPricing.computeTotalPaise(BigDecimal.ONE, ChecklistPricing.toPaise(priceVal))
                            "" to FinanceEngine.fromPaise(totalP)
                        }
                        else -> {
                            newItemQty.trim() to 0.0
                        }
                    }
                } else {
                    newItemQty.trim() to 0.0
                }
                viewModel.addChecklistItem(
                    checklistId = selectedChecklist.id,
                    title = newItemText,
                    quantity = savedQty,
                    estimatedCost = savedCostDouble
                )
                if (newItemText.isNotBlank()) {
                    newItemText = ""
                    newItemQty = ""
                    newItemCost = ""
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }

            Panel {
                // Detail Header with Back arrow, Title, Category badge, Edit & Delete (48dp touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedChecklistId = null },
                        modifier = Modifier.testTag("checklist_detail_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.checklist_back_cd),
                            tint = c.ink900
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedChecklist.title,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink900,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PocketBadge(
                                text = categoryLabel,
                                tone = if (selectedChecklist.totalCount > 0 &&
                                    selectedChecklist.checkedCount == selectedChecklist.totalCount
                                ) BadgeTone.GOOD else BadgeTone.BRAND
                            )
                            if (selectedChecklist.id == pinnedWidgetChecklistId) {
                                PocketBadge(
                                    text = stringResource(R.string.checklist_widget_badge),
                                    tone = BadgeTone.GOOD
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.checklist_detail_sub,
                                categoryLabel,
                                selectedChecklist.checkedCount,
                                selectedChecklist.totalCount
                            ),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600
                        )
                    }
                    val detailPinned = selectedChecklist.id == pinnedWidgetChecklistId
                    IconButton(
                        onClick = { viewModel.togglePinChecklistToWidget(selectedChecklist.id, selectedChecklist.title) },
                        modifier = Modifier.testTag("checklist_detail_pin_widget_btn")
                    ) {
                        Icon(
                            imageVector = if (detailPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = stringResource(
                                if (detailPinned) R.string.checklist_widget_unpin else R.string.checklist_widget_pin
                            ),
                            tint = if (detailPinned) c.brand600 else c.ink600
                        )
                    }
                    IconButton(
                        onClick = { openEditChecklistModal(selectedChecklist) },
                        modifier = Modifier.testTag("checklist_detail_edit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.checklist_edit_cd),
                            tint = c.ink600
                        )
                    }
                    IconButton(
                        onClick = { viewModel.requestDeleteChecklist(selectedChecklist.id) },
                        modifier = Modifier.testTag("checklist_detail_delete_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.checklist_delete_cd),
                            tint = c.coral
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                PocketBar(value = selectedChecklist.progress, color = accent, height = 8.dp)

                if (selectedChecklist.trackCost) {
                    val estPaise = FinanceEngine.toPaise(selectedChecklist.totalEstimatedCost)
                    val checkedPaise = FinanceEngine.toPaise(selectedChecklist.checkedCost)
                    Spacer(modifier = Modifier.height(10.dp))
                    WellBox(padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.checklist_total_estimate,
                                        FormatUtils.money(FinanceEngine.fromPaise(estPaise))
                                    ),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900
                                )
                                Text(
                                    text = stringResource(
                                        R.string.checklist_checked_total,
                                        FormatUtils.money(FinanceEngine.fromPaise(checkedPaise))
                                    ),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.brand600
                                )
                            }
                            if (checkedPaise > 0L || estPaise > 0L) {
                                Spacer(modifier = Modifier.width(8.dp))
                                PocketBtn(
                                    text = stringResource(R.string.checklist_record_expense_cta),
                                    size = BtnSize.SM,
                                    variant = BtnVariant.AMBER,
                                    onClick = {
                                        val defaultPaise = if (checkedPaise > 0L) checkedPaise else estPaise
                                        convertAmountInput = formatPaiseForDecimalInput(defaultPaise)
                                        convertAmountError = false
                                        convertAccountId = convertAccountId ?: state.accounts.firstOrNull()?.id
                                        convertModalOpen = true
                                    },
                                    modifier = Modifier.testTag("checklist_record_expense_btn")
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Add Item Box with Next -> Next -> Done Focus Chain
                WellBox(padding = 12.dp) {
                    Text(
                        text = stringResource(R.string.checklist_add_item_title, selectedChecklist.title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = c.ink900
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PocketInput(
                        value = newItemText,
                        onValueChange = { newItemText = it },
                        placeholder = if (isStudyList) {
                            stringResource(R.string.checklist_item_name_study_ph)
                        } else {
                            stringResource(R.string.checklist_item_name_ph)
                        },
                        imeAction = ImeAction.Next,
                        onImeAction = { runCatching { addQtyFocus.requestFocus() } },
                        modifier = Modifier
                            .focusRequester(addNameFocus)
                            .testTag("checklist_add_item_name_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedChecklist.trackCost) {
                            Box(modifier = Modifier.weight(0.4f)) {
                                PocketInput(
                                    value = newItemQty,
                                    onValueChange = { newItemQty = sanitizeQtyDecimalInput(it) },
                                    placeholder = stringResource(R.string.checklist_qty_ph),
                                    keyboardType = KeyboardType.Decimal,
                                    autoCapitalize = false,
                                    imeAction = ImeAction.Next,
                                    onImeAction = { runCatching { addCostFocus.requestFocus() } },
                                    modifier = Modifier
                                        .focusRequester(addQtyFocus)
                                        .testTag("checklist_add_item_qty_input")
                                )
                            }
                            Box(modifier = Modifier.weight(0.6f)) {
                                PocketMoneyInput(
                                    value = newItemCost,
                                    onValueChange = { newItemCost = it },
                                    placeholder = stringResource(R.string.checklist_unit_price_ph),
                                    imeAction = ImeAction.Done,
                                    onImeAction = submitAddItem,
                                    modifier = Modifier
                                        .focusRequester(addCostFocus)
                                        .testTag("checklist_add_item_cost_input")
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f)) {
                                PocketInput(
                                    value = newItemQty,
                                    onValueChange = { newItemQty = it },
                                    placeholder = if (isStudyList) {
                                        stringResource(R.string.checklist_item_duration_ph)
                                    } else {
                                        stringResource(R.string.checklist_item_qty_ph)
                                    },
                                    imeAction = ImeAction.Done,
                                    onImeAction = submitAddItem,
                                    modifier = Modifier
                                        .focusRequester(addQtyFocus)
                                        .testTag("checklist_add_item_qty_input")
                                )
                            }
                        }
                        PocketBtn(
                            text = stringResource(R.string.checklist_add_btn),
                            size = BtnSize.MD,
                            onClick = submitAddItem,
                            modifier = Modifier.testTag("checklist_add_item_btn")
                        )
                    }
                    if (selectedChecklist.trackCost) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.checklist_unit_price_hint),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.sp,
                            color = c.ink600
                        )
                        if (addUnitPricePaise > 0L && parsedAddUnitPrice != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.brand500.copy(alpha = 0.12f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = ChecklistPricing.formatPreview(
                                        qty = effectiveAddQty,
                                        unitPrice = parsedAddUnitPrice,
                                        totalPaise = addTotalPaise
                                    ),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = c.brand600
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Checklist Items List
                if (selectedChecklist.items.isEmpty()) {
                    EmptyStateBox(
                        title = stringResource(R.string.checklist_items_empty_title),
                        sub = stringResource(R.string.checklist_items_empty_sub)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedChecklist.items.forEach { item ->
                            val isDone = item.isChecked
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isDone) c.paper200.copy(alpha = 0.5f) else c.paper50)
                                    .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                    .padding(start = 4.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isDone,
                                    onCheckedChange = { viewModel.toggleChecklistItem(item) },
                                    colors = CheckboxDefaults.colors(checkedColor = accent),
                                    modifier = Modifier.testTag("checklist_item_toggle_${item.id}")
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { editingItem = item }
                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = if (isDone) c.ink600 else c.ink900,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (item.quantity.isNotBlank()) {
                                        val displayQty = ChecklistPricing.formatDisplayQuantity(item.quantity)
                                        val isUnitPriced = ChecklistPricing.parseUnitPricing(item.quantity) != null
                                        Text(
                                            text = when {
                                                isUnitPriced -> displayQty
                                                isStudyList -> stringResource(R.string.checklist_item_duration_prefix, displayQty)
                                                else -> stringResource(R.string.checklist_item_qty_prefix, displayQty)
                                            },
                                            fontFamily = if (isUnitPriced) SpaceGroteskFontFamily else PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink600
                                        )
                                    }
                                    if (selectedChecklist.trackCost && item.estimatedCost > 0.0) {
                                        Text(
                                            text = FormatUtils.money(item.estimatedCost),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp,
                                            color = if (isDone) c.brand600 else c.ink900
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { editingItem = item },
                                    modifier = Modifier.testTag("checklist_item_edit_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.checklist_item_edit_cd),
                                        tint = c.ink600,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.requestDeleteChecklistItem(item.id) },
                                    modifier = Modifier.testTag("checklist_item_delete_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.checklist_item_delete_cd),
                                        tint = c.ink600,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Checklist Modal
    PocketModal(
        open = createModalOpen,
        onClose = { createModalOpen = false },
        title = if (editId != null) {
            stringResource(R.string.checklist_modal_edit_title)
        } else {
            stringResource(R.string.checklist_modal_new_title)
        },
        sub = stringResource(R.string.checklist_modal_sub),
        footer = {
            PocketBtn(
                text = stringResource(R.string.checklist_modal_cancel),
                variant = BtnVariant.GHOST,
                onClick = { createModalOpen = false }
            )
            PocketBtn(
                text = stringResource(R.string.checklist_modal_save),
                onClick = {
                    viewModel.saveChecklist(
                        editId = editId,
                        title = title,
                        category = category,
                        icon = "check-square",
                        color = color,
                        trackCost = trackCost
                    )
                    createModalOpen = false
                },
                modifier = Modifier.testTag("checklist_save_btn")
            )
        }
    ) {
        PocketField(label = stringResource(R.string.checklist_field_title)) {
            PocketInput(
                value = title,
                onValueChange = { title = it },
                placeholder = stringResource(R.string.checklist_field_title_ph),
                imeAction = ImeAction.Done,
                onImeAction = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.testTag("checklist_title_input")
            )
        }
        PocketField(label = stringResource(R.string.checklist_field_type)) {
            val (clCatOptions, customClCats) = buildStringDropdownOptions(
                standard = catOptions,
                customValues = state.settings.customDropdownOptions[CustomDropdownKeys.CHECKLIST_CATEGORY].orEmpty(),
                currentValue = category
            )
            CustomizableDropdownField(
                value = category,
                onValueChange = {
                    category = it
                    trackCost = (it.contains("Shopping", ignoreCase = true) || it.contains("Travel", ignoreCase = true))
                },
                options = clCatOptions,
                customValues = customClCats,
                onDeleteCustomOption = { removed ->
                    viewModel.removeCustomDropdownOption(CustomDropdownKeys.CHECKLIST_CATEGORY, removed)
                    if (category.equals(removed, ignoreCase = true)) {
                        category = "General List"
                    }
                },
                addActionLabel = stringResource(R.string.checklist_add_custom),
                addDialogTitle = stringResource(R.string.checklist_add_type_title),
                addDialogSubtitle = stringResource(R.string.checklist_add_type_sub),
                addInputLabel = stringResource(R.string.checklist_add_type_label),
                addInputPlaceholder = stringResource(R.string.checklist_add_type_ph),
                onAddCustom = { label, _ ->
                    viewModel.addCustomDropdownOption(CustomDropdownKeys.CHECKLIST_CATEGORY, label)?.let { created ->
                        category = created
                    }
                },
                testTag = "checklist_category_dropdown"
            )
        }
        PocketField(label = stringResource(R.string.checklist_field_track_cost)) {
            SegmentedControl(
                value = trackCost,
                onChange = { trackCost = it },
                options = listOf(
                    SegmentOption(true, stringResource(R.string.checklist_track_cost_yes)),
                    SegmentOption(false, stringResource(R.string.checklist_track_cost_no))
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        PocketField(label = stringResource(R.string.checklist_field_color)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CHECKLIST_COLORS.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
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
    }

    // Edit Checklist Item Bottom Sheet
    val itemToEdit = editingItem
    if (itemToEdit != null && selectedChecklist != null) {
        EditChecklistItemModal(
            item = itemToEdit,
            trackCost = selectedChecklist.trackCost,
            isStudyList = selectedChecklist.category.contains("Study", ignoreCase = true),
            onDismiss = { editingItem = null },
            onSave = { updatedTitle, updatedQty, updatedCostPaise ->
                viewModel.updateChecklistItem(
                    itemId = itemToEdit.id,
                    title = updatedTitle,
                    quantity = updatedQty,
                    estimatedCostPaise = updatedCostPaise,
                    onSuccess = { editingItem = null }
                )
            }
        )
    }

    // Convert Checklist Cost to Ledger Expense Modal (with editable decimal amount)
    if (selectedChecklist != null) {
        val parsedOverridePaise = parseDecimalInputToPaise(convertAmountInput)
        PocketModal(
            open = convertModalOpen,
            onClose = { convertModalOpen = false },
            title = stringResource(R.string.checklist_convert_title),
            sub = stringResource(R.string.checklist_convert_sub, selectedChecklist.title),
            footer = {
                PocketBtn(
                    text = stringResource(R.string.checklist_modal_cancel),
                    variant = BtnVariant.GHOST,
                    onClick = { convertModalOpen = false }
                )
                PocketBtn(
                    text = stringResource(R.string.checklist_convert_confirm),
                    onClick = {
                        if (parsedOverridePaise <= 0L) {
                            convertAmountError = true
                            return@PocketBtn
                        }
                        val accId = convertAccountId ?: state.accounts.firstOrNull()?.id ?: 1
                        viewModel.convertChecklistToExpense(
                            checklist = selectedChecklist,
                            accountId = accId,
                            categoryId = convertCategoryId,
                            overrideAmount = FinanceEngine.fromPaise(parsedOverridePaise)
                        )
                        convertModalOpen = false
                    },
                    modifier = Modifier.testTag("checklist_convert_confirm_btn")
                )
            }
        ) {
            PocketField(label = stringResource(R.string.checklist_convert_amount_label)) {
                PocketMoneyInput(
                    value = convertAmountInput,
                    onValueChange = {
                        convertAmountInput = it
                        if (convertAmountError && parseDecimalInputToPaise(it) > 0L) {
                            convertAmountError = false
                        }
                    },
                    placeholder = stringResource(R.string.checklist_convert_amount_ph),
                    imeAction = ImeAction.Done,
                    onImeAction = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                    modifier = Modifier.testTag("checklist_convert_amount_input")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (convertAmountError) {
                        stringResource(R.string.checklist_convert_amount_err)
                    } else {
                        stringResource(R.string.checklist_convert_amount_hint)
                    },
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = if (convertAmountError) c.coral else c.ink600
                )
            }
            PocketField(label = stringResource(R.string.checklist_convert_account_label)) {
                PocketSelect(
                    value = convertAccountId,
                    onValueChange = { convertAccountId = it },
                    options = state.accounts.map {
                        SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}")
                    }
                )
            }
            val expCats = state.categories.filter { it.kind == "expense" }
            PocketField(label = stringResource(R.string.checklist_convert_category_label)) {
                CustomizableDropdownField(
                    value = convertCategoryId,
                    onValueChange = { convertCategoryId = it },
                    options = listOf(
                        SelectOption<Int?>(null, stringResource(R.string.checklist_convert_cat_default))
                    ) + expCats.map { SelectOption<Int?>(it.id, it.name) },
                    addActionLabel = stringResource(R.string.checklist_add_custom),
                    addDialogTitle = stringResource(R.string.checklist_convert_add_cat_title),
                    addDialogSubtitle = stringResource(R.string.checklist_convert_add_cat_sub),
                    addInputLabel = stringResource(R.string.checklist_convert_add_cat_label),
                    addInputPlaceholder = stringResource(R.string.checklist_convert_add_cat_ph),
                    onAddCustom = { catName, _ ->
                        viewModel.addQuickCategory(
                            name = catName,
                            kind = "expense",
                            parentId = null
                        ) { newId ->
                            convertCategoryId = newId
                        }
                    },
                    testTag = "checklist_convert_category_dropdown"
                )
            }
        }
    }
}

@Composable
private fun ChecklistOverviewCard(
    checklist: ChecklistDetail,
    categoryLabel: String,
    isCompleted: Boolean,
    isPinnedToWidget: Boolean,
    onTogglePinWidget: () -> Unit,
    onOpen: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: () -> Unit
) {
    val c = PocketTheme.colors
    val accent = parseHexColor(checklist.color)
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCompleted) c.paper100.copy(alpha = 0.85f) else c.paper50)
            .border(
                width = if (isPinnedToWidget) 1.25.dp else 1.dp,
                color = when {
                    isPinnedToWidget -> c.brand500.copy(alpha = 0.65f)
                    isCompleted -> c.brand400.copy(alpha = 0.25f)
                    else -> c.ink900.copy(alpha = 0.1f)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("checklist_card_${checklist.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.Checklist,
                contentDescription = null,
                tint = if (isCompleted) c.brand500 else accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PocketBadge(
                        text = categoryLabel,
                        tone = if (isCompleted) BadgeTone.GOOD else BadgeTone.BRAND
                    )
                    if (isPinnedToWidget) {
                        PocketBadge(
                            text = stringResource(R.string.checklist_widget_badge),
                            tone = BadgeTone.GOOD
                        )
                    }
                    if (isCompleted) {
                        PocketBadge(
                            text = stringResource(R.string.checklist_completed_pill),
                            tone = BadgeTone.GOOD
                        )
                    }
                    Text(
                        text = "${checklist.checkedCount}/${checklist.totalCount}",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = if (isCompleted) c.brand600 else accent
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = checklist.title,
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = c.ink900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("checklist_card_menu_${checklist.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.checklist_more_options_cd),
                        tint = c.ink600,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    if (isPinnedToWidget) R.string.checklist_widget_unpin
                                    else R.string.checklist_widget_pin
                                ),
                                fontFamily = PlusJakartaFontFamily
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isPinnedToWidget) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = if (isPinnedToWidget) c.brand600 else c.ink600,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePinWidget()
                        },
                        modifier = Modifier.testTag("checklist_card_pin_widget_${checklist.id}")
                    )
                    if (onEdit != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.checklist_edit_menu_item),
                                    fontFamily = PlusJakartaFontFamily
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = c.ink600,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                            modifier = Modifier.testTag("checklist_card_edit_${checklist.id}")
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.checklist_delete_menu_item),
                                fontFamily = PlusJakartaFontFamily,
                                color = c.coral
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = c.coral,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("checklist_card_delete_${checklist.id}")
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PocketBar(
                value = checklist.progress,
                color = if (isCompleted) c.brand500 else accent,
                height = 6.dp
            )
            if (checklist.trackCost) {
                Text(
                    text = stringResource(
                        R.string.checklist_card_cost_summary,
                        FormatUtils.money(checklist.totalEstimatedCost),
                        FormatUtils.money(checklist.checkedCost)
                    ),
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    color = c.ink600
                )
            }
        }
    }
}

@Composable
internal fun CompactAiImportButton(
    onClick: () -> Unit,
    testTag: String = "checklists_ai_import_button"
) {
    val c = PocketTheme.colors
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.brand500.copy(alpha = 0.14f))
            .border(1.dp, c.brand500.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = c.brand600,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = stringResource(R.string.ai_import_btn_short),
            fontFamily = SoraFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = c.brand600
        )
    }
}
