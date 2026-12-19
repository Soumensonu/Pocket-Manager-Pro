package com.example.ui.screens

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
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ChecklistDetail
import com.example.domain.CustomDropdownKeys
import com.example.domain.FormatUtils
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

private val CHECKLIST_CATEGORIES = listOf(
    "Shopping / Bazar" to "Shopping / Bazar",
    "Study Plan" to "Study / Academic",
    "Travel / Packing" to "Travel / Packing",
    "Work / Project" to "Work / Project",
    "Daily Routine" to "Daily Routine",
    "General List" to "General List"
)

private val CHECKLIST_COLORS = listOf("#0b6b54", "#e39a2c", "#0e7490", "#7c3aed", "#dc4c3f", "#1d4ed8")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChecklistsScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    val c = PocketTheme.colors
    var selectedChecklistId by remember(state.checklists) {
        mutableStateOf(state.checklists.firstOrNull()?.id)
    }
    val activeChecklist: ChecklistDetail? = state.checklists.find { it.id == selectedChecklistId }
        ?: state.checklists.firstOrNull()

    var createModalOpen by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Shopping / Bazar") }
    var color by remember { mutableStateOf("#0b6b54") }
    var trackCost by remember { mutableStateOf(true) }

    // Item input states
    var newItemText by remember { mutableStateOf("") }
    var newItemQty by remember { mutableStateOf("") }
    var newItemCost by remember { mutableStateOf("") }

    // Convert to expense modal
    var convertModalOpen by remember { mutableStateOf(false) }
    var convertAccountId by remember(state.accounts) { mutableStateOf(state.accounts.firstOrNull()?.id) }
    var convertCategoryId by remember { mutableStateOf<Int?>(null) }

    val totalLists = state.checklists.size
    val totalItemsCount = state.checklists.sumOf { it.totalCount }
    val checkedItemsCount = state.checklists.sumOf { it.checkedCount }
    val totalEstimatedBazar = state.checklists.filter { it.trackCost }.sumOf { it.totalEstimatedCost }

    PocketSpeedDialFab(
        fabTestTag = "new_checklist_button",
        contentDescription = "New Checklist",
        onDirectClick = {
            editId = null
            title = ""
            category = "Shopping / Bazar"
            color = "#0b6b54"
            trackCost = true
            createModalOpen = true
        }
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Active checklists",
                value = FormatUtils.bn(totalLists),
                sub = "${FormatUtils.bn(checkedItemsCount)}/${FormatUtils.bn(totalItemsCount)} items done",
                tone = BadgeTone.GOOD,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Estimated bazar/cost",
                value = FormatUtils.money(totalEstimatedBazar, compact = true),
                sub = "Across cost-tracked lists",
                tone = BadgeTone.WARN,
                modifier = Modifier.weight(1f)
            )
        }

        // Horizontal Selector of Checklists
        if (state.checklists.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.checklists.forEach { cl ->
                    val selected = cl.id == activeChecklist?.id
                    val accent = parseHexColor(cl.color)
                    Column(
                        modifier = Modifier
                            .widthIn(min = 190.dp, max = 230.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) accent.copy(alpha = 0.14f) else c.paper50)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) accent else c.ink900.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { selectedChecklistId = cl.id }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PocketBadge(
                                text = CHECKLIST_CATEGORIES.find { it.first == cl.category }?.second ?: cl.category,
                                tone = if (selected) BadgeTone.BRAND else BadgeTone.NEUTRAL
                            )
                            Text(
                                text = "${cl.checkedCount}/${cl.totalCount}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = accent
                            )
                        }
                        Text(
                            text = cl.title,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = c.ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        PocketBar(value = cl.progress, color = accent, height = 5.dp)
                        if (cl.trackCost) {
                            Text(
                                text = "Est: ${FormatUtils.money(cl.totalEstimatedCost)} · Checked: ${FormatUtils.money(cl.checkedCost)}",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 10.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                }
            }
        }

        // Active Checklist Detail Panel
        if (activeChecklist == null) {
            Panel {
                EmptyStateBox(
                    title = "No checklists yet",
                    sub = "Create separate checklists for Bazar/Groceries, Study sessions, Travel packing, or Daily routines."
                )
            }
        } else {
            val accent = parseHexColor(activeChecklist.color)
            Panel {
                PanelHead(
                    title = activeChecklist.title,
                    sub = "${CHECKLIST_CATEGORIES.find { it.first == activeChecklist.category }?.second ?: activeChecklist.category} · ${activeChecklist.checkedCount} of ${activeChecklist.totalCount} completed",
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    right = {
                        Row {
                            IconButton(
                                onClick = {
                                    editId = activeChecklist.id
                                    title = activeChecklist.title
                                    category = activeChecklist.category
                                    color = activeChecklist.color
                                    trackCost = activeChecklist.trackCost
                                    createModalOpen = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit checklist", tint = c.ink600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { viewModel.requestDeleteChecklist(activeChecklist.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete checklist", tint = c.coral, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                )

                PocketBar(value = activeChecklist.progress, color = accent, height = 8.dp)

                if (activeChecklist.trackCost) {
                    Spacer(modifier = Modifier.height(10.dp))
                    WellBox(padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total List Estimate: ${FormatUtils.money(activeChecklist.totalEstimatedCost)}",
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = c.ink900
                                )
                                Text(
                                    text = "Checked items total: ${FormatUtils.money(activeChecklist.checkedCost)}",
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp,
                                    color = c.brand600
                                )
                            }
                            if (activeChecklist.checkedCost > 0 || activeChecklist.totalEstimatedCost > 0) {
                                PocketBtn(
                                    text = "Record as Expense",
                                    size = BtnSize.SM,
                                    variant = BtnVariant.AMBER,
                                    onClick = { convertModalOpen = true }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Add New Item Row
                WellBox(padding = 12.dp) {
                    Text(
                        text = "Add item to ${activeChecklist.title}",
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = c.ink900
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PocketInput(
                        value = newItemText,
                        onValueChange = { newItemText = it },
                        placeholder = if (activeChecklist.category.contains("Study", ignoreCase = true)) "e.g. Revise Chapter 4 — Organic Chemistry" else "e.g. Basmati Rice / Fresh Milk"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            PocketInput(
                                value = newItemQty,
                                onValueChange = { newItemQty = it },
                                placeholder = if (activeChecklist.category.contains("Study", ignoreCase = true)) "Duration (e.g. 45m)" else "Qty (e.g. 2 kg)"
                            )
                        }
                        if (activeChecklist.trackCost) {
                            Box(modifier = Modifier.weight(1f)) {
                                PocketMoneyInput(
                                    value = newItemCost,
                                    onValueChange = { newItemCost = it },
                                    placeholder = "Est. price"
                                )
                            }
                        }
                        PocketBtn(
                            text = "Add",
                            size = BtnSize.MD,
                            onClick = {
                                viewModel.addChecklistItem(
                                    checklistId = activeChecklist.id,
                                    title = newItemText,
                                    quantity = newItemQty,
                                    estimatedCost = newItemCost.toDoubleOrNull() ?: 0.0
                                )
                                newItemText = ""
                                newItemQty = ""
                                newItemCost = ""
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Checklist Items List
                if (activeChecklist.items.isEmpty()) {
                    EmptyStateBox(
                        title = "Checklist is empty",
                        sub = "Add items above and tick them off as you complete them"
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeChecklist.items.forEach { item ->
                            val isDone = item.isChecked
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isDone) c.paper200.copy(alpha = 0.5f) else c.paper50)
                                    .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                    .clickable { viewModel.toggleChecklistItem(item) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isDone,
                                    onCheckedChange = { viewModel.toggleChecklistItem(item) },
                                    colors = CheckboxDefaults.colors(checkedColor = accent)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = if (isDone) c.ink600 else c.ink900,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (item.quantity.isNotBlank()) {
                                        Text(
                                            text = "Qty / Note: ${item.quantity}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink600
                                        )
                                    }
                                }
                                if (activeChecklist.trackCost && item.estimatedCost > 0) {
                                    Text(
                                        text = FormatUtils.money(item.estimatedCost),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isDone) c.brand600 else c.ink900
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.requestDeleteChecklistItem(item.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Delete item", tint = c.ink600, modifier = Modifier.size(15.dp))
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
        title = if (editId != null) "Edit Checklist" else "New Checklist",
        sub = "Create a dedicated list for bazar/shopping, study topics, travel packing, or work",
        footer = {
            PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { createModalOpen = false })
            PocketBtn(
                text = "Save Checklist",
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
                }
            )
        }
    ) {
        PocketField(label = "Checklist title") {
            PocketInput(
                value = title,
                onValueChange = { title = it },
                placeholder = "e.g. Friday Bazar List / Today's Study Plan"
            )
        }
        PocketField(label = "Purpose / Type") {
            val (clCatOptions, customClCats) = buildStringDropdownOptions(
                standard = CHECKLIST_CATEGORIES,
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
                addActionLabel = "+ Add Custom",
                addDialogTitle = "Add Checklist Type",
                addDialogSubtitle = "Save a custom checklist category for reuse",
                addInputLabel = "Checklist Type Name",
                addInputPlaceholder = "e.g. Festival Prep, Home Maintenance",
                onAddCustom = { label, _ ->
                    viewModel.addCustomDropdownOption(CustomDropdownKeys.CHECKLIST_CATEGORY, label)?.let { created ->
                        category = created
                    }
                },
                testTag = "checklist_category_dropdown"
            )
        }
        PocketField(label = "Track item prices & total cost?") {
            SegmentedControl(
                value = trackCost,
                onChange = { trackCost = it },
                options = listOf(
                    SegmentOption(true, "Yes (Bazar / Shopping)"),
                    SegmentOption(false, "No (Study / Tasks)")
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        PocketField(label = "Accent colour") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CHECKLIST_COLORS.forEach { hex ->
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
    }

    // Convert Checklist Cost to Ledger Expense Modal
    if (activeChecklist != null) {
        val defaultAmt = if (activeChecklist.checkedCost > 0) activeChecklist.checkedCost else activeChecklist.totalEstimatedCost
        PocketModal(
            open = convertModalOpen,
            onClose = { convertModalOpen = false },
            title = "Record Checklist as Expense",
            sub = "Deduct ${FormatUtils.money(defaultAmt)} for '${activeChecklist.title}' from an account",
            footer = {
                PocketBtn(text = "Cancel", variant = BtnVariant.GHOST, onClick = { convertModalOpen = false })
                PocketBtn(
                    text = "Confirm Expense",
                    onClick = {
                        val accId = convertAccountId ?: state.accounts.firstOrNull()?.id ?: 1
                        viewModel.convertChecklistToExpense(
                            checklist = activeChecklist,
                            accountId = accId,
                            categoryId = convertCategoryId
                        )
                        convertModalOpen = false
                    }
                )
            }
        ) {
            PocketField(label = "Pay from account") {
                PocketSelect(
                    value = convertAccountId,
                    onValueChange = { convertAccountId = it },
                    options = state.accounts.map { SelectOption(it.id, "${it.name} — ${FormatUtils.money(it.balance)}") }
                )
            }
            val expCats = state.categories.filter { it.kind == "expense" }
            PocketField(label = "Expense category") {
                CustomizableDropdownField(
                    value = convertCategoryId,
                    onValueChange = { convertCategoryId = it },
                    options = listOf(SelectOption<Int?>(null, "General / Shopping")) +
                        expCats.map { SelectOption<Int?>(it.id, it.name) },
                    addActionLabel = "+ Add Custom",
                    addDialogTitle = "Add Expense Category",
                    addDialogSubtitle = "Creates a new expense category and selects it",
                    addInputLabel = "Category Name",
                    addInputPlaceholder = "e.g. Groceries, Home Supplies",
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
