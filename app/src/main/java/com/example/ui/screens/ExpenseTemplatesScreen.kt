package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.FormatUtils
import com.example.ui.components.BtnSize
import com.example.ui.components.BtnVariant
import com.example.ui.components.EXPENSE_TEMPLATE_ICON_KEYS
import com.example.ui.components.ExpenseTemplateApplySheet
import com.example.ui.components.Panel
import com.example.ui.components.PocketBtn
import com.example.ui.components.PocketField
import com.example.ui.components.PocketInput
import com.example.ui.components.PocketModal
import com.example.ui.components.PocketSelect
import com.example.ui.components.SelectOption
import com.example.ui.components.expenseTemplateIcon
import com.example.ui.components.expenseTemplateIconLabelRes
import com.example.ui.components.resolveExpenseTemplateCategoryBadge
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.AppUiState
import com.example.viewmodel.ExpenseTemplateItemInput
import com.example.viewmodel.ExpenseTemplateWithItems
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import com.example.viewmodel.applyExpenseTemplate
import com.example.viewmodel.deleteExpenseTemplateWithUndo
import com.example.viewmodel.formatPaiseForInput
import com.example.viewmodel.formatTemplatePaise
import com.example.viewmodel.observeExpenseTemplatesWithItems
import com.example.viewmodel.parseExpenseTemplateAmountPaise
import com.example.viewmodel.saveExpenseTemplate

private data class TemplateItemEditorDraft(
    val localId: Long,
    val label: String = "",
    val amountText: String = "",
    val categoryId: Int? = null,
    val beneficiaryMemberId: Int? = null,
    val personId: Int? = null,
    val note: String = ""
)

@Composable
fun ExpenseTemplatesScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel
) {
    BackHandler { viewModel.navigateBack() }

    val c = PocketTheme.colors
    val templatesFlow = remember(viewModel) { viewModel.observeExpenseTemplatesWithItems() }
    val templates by templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var editorOpen by remember { mutableStateOf(false) }
    var editingBundle by remember { mutableStateOf<ExpenseTemplateWithItems?>(null) }
    var applyingBundle by remember { mutableStateOf<ExpenseTemplateWithItems?>(null) }
    var deleteCandidate by remember { mutableStateOf<ExpenseTemplateWithItems?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = if (c.isDark) {
                            listOf(Color(0xFF102A21), Color(0xFF0A1D16))
                        } else {
                            listOf(c.brand600, c.brand800)
                        }
                    )
                )
                .border(
                    1.dp,
                    if (c.isDark) c.mint.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.16f),
                    RoundedCornerShape(22.dp)
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.navigateBack() },
                            modifier = Modifier.testTag("expense_tpl_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.expense_tpl_close_desc),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.expense_tpl_screen_title),
                                fontFamily = SoraFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.expense_tpl_screen_subtitle),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                PocketBtn(
                    text = stringResource(R.string.expense_tpl_new_button),
                    variant = BtnVariant.AMBER,
                    size = BtnSize.SM,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        editingBundle = null
                        editorOpen = true
                    },
                    testTag = "expense_tpl_new_button"
                )
            }
        }

        if (templates.isEmpty()) {
            Panel {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(c.brand600.copy(alpha = if (c.isDark) 0.22f else 0.12f))
                            .border(1.dp, c.mint.copy(alpha = 0.3f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = if (c.isDark) c.mint else c.brand600,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.expense_tpl_empty_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = c.ink900,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.expense_tpl_empty_body),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.5.sp,
                        color = c.ink600,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PocketBtn(
                        text = stringResource(R.string.expense_tpl_empty_cta),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            editingBundle = null
                            editorOpen = true
                        },
                        testTag = "expense_tpl_empty_cta"
                    )
                }
            }
        } else {
            templates.forEach { bundle ->
                val defaultAccName = bundle.template.defaultAccountId?.let { aid ->
                    state.accounts.find { it.id == aid }?.name
                }
                val itemCountLabel = if (bundle.itemCount == 1) {
                    stringResource(R.string.expense_tpl_item_count_one)
                } else {
                    stringResource(R.string.expense_tpl_item_count_many, bundle.itemCount)
                }

                Panel(
                    modifier = Modifier.testTag("expense_tpl_card_${bundle.template.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.12f))
                                    .border(1.dp, c.mint.copy(alpha = 0.28f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = expenseTemplateIcon(bundle.template.iconKey),
                                    contentDescription = null,
                                    tint = if (c.isDark) c.mint else c.brand600,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bundle.template.name,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = c.ink900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = itemCountLabel,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600
                                    )
                                    if (!defaultAccName.isNullOrBlank()) {
                                        Text(
                                            text = "· ${stringResource(R.string.expense_tpl_default_tag, defaultAccName)}",
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink600,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Text(
                                text = formatTemplatePaise(bundle.totalPaise),
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = if (c.isDark) c.mint else c.brand700
                            )
                        }

                        // Compact preview of items
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            bundle.items.forEach { item ->
                                val (catLabel, catColor) = resolveExpenseTemplateCategoryBadge(
                                    categoryId = item.categoryId,
                                    allCategoriesFlat = state.allCategoriesFlat,
                                    fallbackColor = c.brand600
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(catColor)
                                        )
                                        Text(
                                            text = item.label,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 12.sp,
                                            color = c.ink800,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (catLabel != null) {
                                            Text(
                                                text = "($catLabel)",
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 10.5.sp,
                                                color = c.ink600,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatTemplatePaise(item.amountPaise),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = c.ink700
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PocketBtn(
                                text = stringResource(R.string.expense_tpl_use_button),
                                size = BtnSize.SM,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.FlashOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                onClick = { applyingBundle = bundle },
                                testTag = "expense_tpl_use_${bundle.template.id}"
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = {
                                        editingBundle = bundle
                                        editorOpen = true
                                    },
                                    modifier = Modifier.testTag("expense_tpl_edit_${bundle.template.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.expense_tpl_edit_desc),
                                        tint = c.ink700,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deleteCandidate = bundle },
                                    modifier = Modifier.testTag("expense_tpl_delete_${bundle.template.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = stringResource(R.string.expense_tpl_delete_desc),
                                        tint = c.coral,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        ExpenseTemplateEditorModal(
            editingBundle = editingBundle,
            state = state,
            onClose = {
                editorOpen = false
                editingBundle = null
            },
            onSave = { name, iconKey, defaultAccountId, note, items ->
                viewModel.saveExpenseTemplate(
                    editingTemplateId = editingBundle?.template?.id,
                    name = name,
                    iconKey = iconKey,
                    defaultAccountId = defaultAccountId,
                    note = note,
                    items = items,
                    onSuccess = {
                        editorOpen = false
                        editingBundle = null
                    }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    applyingBundle?.let { bundle ->
        ExpenseTemplateApplySheet(
            bundle = bundle,
            state = state,
            onDismiss = { applyingBundle = null },
            onSaveAll = { accountId, date, checkedItems ->
                viewModel.applyExpenseTemplate(
                    templateName = bundle.template.name,
                    accountId = accountId,
                    date = date,
                    checkedItems = checkedItems,
                    onSuccess = { applyingBundle = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    deleteCandidate?.let { bundle ->
        val countText = if (bundle.itemCount == 1) {
            stringResource(R.string.expense_tpl_item_count_one)
        } else {
            stringResource(R.string.expense_tpl_item_count_many, bundle.itemCount)
        }
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = if (c.isDark) Color(0xFF10211B) else c.paper50,
            title = {
                Text(
                    text = stringResource(R.string.expense_tpl_delete_confirm_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = c.ink900
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.expense_tpl_delete_confirm_body,
                        bundle.template.name,
                        countText,
                        formatTemplatePaise(bundle.totalPaise)
                    ),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = c.ink700
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteExpenseTemplateWithUndo(bundle)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("expense_tpl_confirm_delete_button")
                ) {
                    Text(
                        text = stringResource(R.string.expense_tpl_delete_confirm_cta),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(
                        text = stringResource(R.string.expense_tpl_cancel_button),
                        fontFamily = PlusJakartaFontFamily,
                        color = c.ink600
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseTemplateEditorModal(
    editingBundle: ExpenseTemplateWithItems?,
    state: AppUiState,
    onClose: () -> Unit,
    onSave: (
        name: String,
        iconKey: String,
        defaultAccountId: Int?,
        note: String?,
        items: List<ExpenseTemplateItemInput>
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val isEditing = editingBundle != null
    val formKey = editingBundle?.template?.id ?: -1

    var name by remember(formKey) { mutableStateOf(editingBundle?.template?.name ?: "") }
    var iconKey by remember(formKey) { mutableStateOf(editingBundle?.template?.iconKey ?: "receipt") }
    var defaultAccountId by remember(formKey) { mutableStateOf(editingBundle?.template?.defaultAccountId) }
    var note by remember(formKey) { mutableStateOf(editingBundle?.template?.note ?: "") }
    var nextLocalId by remember(formKey) { mutableLongStateOf(100L) }
    var drafts by remember(formKey) {
        mutableStateOf(
            if (editingBundle != null && editingBundle.items.isNotEmpty()) {
                editingBundle.items.mapIndexed { idx, item ->
                    TemplateItemEditorDraft(
                        localId = idx + 1L,
                        label = item.label,
                        amountText = formatPaiseForInput(item.amountPaise),
                        categoryId = item.categoryId,
                        beneficiaryMemberId = item.beneficiaryMemberId,
                        personId = item.personId,
                        note = item.note ?: ""
                    )
                }
            } else {
                listOf(TemplateItemEditorDraft(localId = 1L))
            }
        )
    }

    val liveTotalPaise by remember(drafts) {
        derivedStateOf {
            drafts.sumOf { parseExpenseTemplateAmountPaise(it.amountText) ?: 0L }
        }
    }

    val askEveryTimeLabel = stringResource(R.string.expense_tpl_account_none)
    val uncategorizedLabel = stringResource(R.string.expense_tpl_category_none)
    val generalExpenseLabel = stringResource(R.string.expense_tpl_member_none)
    val noneLabel = stringResource(R.string.expense_tpl_person_none)

    val errNameRequired = stringResource(R.string.expense_tpl_err_name_required)
    val errItemsEmpty = stringResource(R.string.expense_tpl_err_items_empty)
    val errItemLabel = stringResource(R.string.expense_tpl_err_item_label)
    val errItemAmount = stringResource(R.string.expense_tpl_err_item_amount)

    val accountOptions = remember(state.accounts, askEveryTimeLabel) {
        buildList {
            add(SelectOption<Int?>(null, askEveryTimeLabel))
            state.accounts.forEach { acc ->
                add(SelectOption<Int?>(acc.id, acc.name))
            }
        }
    }

    val expenseCategoryOptions = remember(state.categories, uncategorizedLabel) {
        buildList {
            add(SelectOption<Int?>(null, uncategorizedLabel))
            state.categories.filter { it.kind == "expense" }.forEach { main ->
                add(SelectOption<Int?>(main.id, main.name))
                main.children.forEach { child ->
                    add(SelectOption<Int?>(child.id, "${main.name} › ${child.name}"))
                }
            }
        }
    }

    val memberOptions = remember(state.familyMembers, generalExpenseLabel) {
        buildList {
            add(SelectOption<Int?>(null, generalExpenseLabel))
            state.familyMembers.filter { it.isActive }.forEach { m ->
                val label = if (m.relationship.equals(m.name, ignoreCase = true)) m.name else "${m.name} (${m.relationship})"
                add(SelectOption<Int?>(m.id, label))
            }
        }
    }

    val personOptions = remember(state.people, noneLabel) {
        buildList {
            add(SelectOption<Int?>(null, noneLabel))
            state.people.forEach { p ->
                add(SelectOption<Int?>(p.id, p.name))
            }
        }
    }

    PocketModal(
        open = true,
        onClose = onClose,
        title = stringResource(if (isEditing) R.string.expense_tpl_edit_title else R.string.expense_tpl_create_title),
        sub = stringResource(R.string.expense_tpl_modal_subtitle),
        footer = {
            PocketBtn(
                text = stringResource(R.string.expense_tpl_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = stringResource(if (isEditing) R.string.expense_tpl_update_button else R.string.expense_tpl_save_button),
                testTag = "expense_tpl_save_button",
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        onValidationError(errNameRequired)
                        return@PocketBtn
                    }
                    if (drafts.isEmpty()) {
                        onValidationError(errItemsEmpty)
                        return@PocketBtn
                    }
                    val parsedItems = mutableListOf<ExpenseTemplateItemInput>()
                    for (draft in drafts) {
                        val cleanLabel = draft.label.trim()
                        if (cleanLabel.isEmpty()) {
                            onValidationError(errItemLabel)
                            return@PocketBtn
                        }
                        val paise = parseExpenseTemplateAmountPaise(draft.amountText)
                        if (paise == null || paise <= 0L) {
                            onValidationError(errItemAmount)
                            return@PocketBtn
                        }
                        parsedItems += ExpenseTemplateItemInput(
                            label = cleanLabel,
                            amountPaise = paise,
                            categoryId = draft.categoryId,
                            personId = draft.personId,
                            beneficiaryMemberId = draft.beneficiaryMemberId,
                            note = draft.note.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                    onSave(
                        cleanName,
                        iconKey,
                        defaultAccountId,
                        note.trim().takeIf { it.isNotEmpty() },
                        parsedItems
                    )
                }
            )
        }
    ) {
        PocketField(label = stringResource(R.string.expense_tpl_name_label)) {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.expense_tpl_name_placeholder),
                modifier = Modifier.testTag("expense_tpl_name_input")
            )
        }

        PocketField(label = stringResource(R.string.expense_tpl_icon_label)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                EXPENSE_TEMPLATE_ICON_KEYS.forEach { key ->
                    val selected = key == iconKey
                    val label = stringResource(expenseTemplateIconLabelRes(key))
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) c.brand600.copy(alpha = if (c.isDark) 0.28f else 0.14f)
                                else c.paper200.copy(alpha = 0.6f)
                            )
                            .border(
                                1.dp,
                                if (selected) {
                                    if (c.isDark) c.mint else c.brand600
                                } else c.ink900.copy(alpha = 0.10f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { iconKey = key }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                            .semantics { contentDescription = label },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = expenseTemplateIcon(key),
                            contentDescription = null,
                            tint = if (selected) (if (c.isDark) c.mint else c.brand600) else c.ink700,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = label,
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (selected) c.ink900 else c.ink700
                        )
                    }
                }
            }
        }

        PocketField(label = stringResource(R.string.expense_tpl_default_account_label)) {
            PocketSelect(
                value = defaultAccountId,
                onValueChange = { defaultAccountId = it },
                options = accountOptions
            )
        }

        PocketField(label = stringResource(R.string.expense_tpl_note_label)) {
            PocketInput(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(R.string.expense_tpl_note_placeholder)
            )
        }

        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.expense_tpl_items_section_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = c.ink900
            )
            Text(
                text = stringResource(
                    R.string.expense_tpl_items_section_hint,
                    drafts.size,
                    formatTemplatePaise(liveTotalPaise)
                ),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = if (c.isDark) c.mint else c.brand700
            )
        }

        drafts.forEachIndexed { idx, draft ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (c.isDark) Color(0xFF14241E) else c.brand50.copy(alpha = 0.55f))
                    .border(1.dp, c.ink900.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.expense_tpl_item_header, idx + 1),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (c.isDark) c.mint else c.brand700
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                if (idx > 0) {
                                    drafts = drafts.toMutableList().also { list ->
                                        val moved = list.removeAt(idx)
                                        list.add(idx - 1, moved)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowUpward,
                                contentDescription = stringResource(R.string.expense_tpl_move_up_desc),
                                tint = if (idx > 0) c.ink700 else c.ink600.copy(alpha = 0.3f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            enabled = idx < drafts.lastIndex,
                            onClick = {
                                if (idx < drafts.lastIndex) {
                                    drafts = drafts.toMutableList().also { list ->
                                        val moved = list.removeAt(idx)
                                        list.add(idx + 1, moved)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowDownward,
                                contentDescription = stringResource(R.string.expense_tpl_move_down_desc),
                                tint = if (idx < drafts.lastIndex) c.ink700 else c.ink600.copy(alpha = 0.3f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (drafts.size > 1) {
                            IconButton(
                                onClick = {
                                    drafts = drafts.toMutableList().also { it.removeAt(idx) }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.expense_tpl_remove_item_desc),
                                    tint = c.coral,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PocketField(
                        label = stringResource(R.string.expense_tpl_item_label_field),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        PocketInput(
                            value = draft.label,
                            onValueChange = { next ->
                                drafts = drafts.toMutableList().also { list ->
                                    list[idx] = draft.copy(label = next)
                                }
                            },
                            placeholder = stringResource(R.string.expense_tpl_item_label_placeholder),
                            modifier = Modifier.testTag("expense_tpl_item_label_$idx")
                        )
                    }
                    PocketField(
                        label = stringResource(R.string.expense_tpl_item_amount_field),
                        modifier = Modifier.weight(1f)
                    ) {
                        PocketInput(
                            value = draft.amountText,
                            onValueChange = { next ->
                                drafts = drafts.toMutableList().also { list ->
                                    list[idx] = draft.copy(amountText = next)
                                }
                            },
                            placeholder = stringResource(R.string.expense_tpl_item_amount_placeholder),
                            leadingText = FormatUtils.currencySymbol(),
                            keyboardType = KeyboardType.Decimal,
                            autoCapitalize = false,
                            modifier = Modifier.testTag("expense_tpl_item_amount_$idx")
                        )
                    }
                }

                PocketField(label = stringResource(R.string.expense_tpl_item_category_field)) {
                    PocketSelect(
                        value = draft.categoryId,
                        onValueChange = { next ->
                            drafts = drafts.toMutableList().also { list ->
                                list[idx] = draft.copy(categoryId = next)
                            }
                        },
                        options = expenseCategoryOptions
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PocketField(
                        label = stringResource(R.string.expense_tpl_item_member_field),
                        modifier = Modifier.weight(1f)
                    ) {
                        PocketSelect(
                            value = draft.beneficiaryMemberId,
                            onValueChange = { next ->
                                drafts = drafts.toMutableList().also { list ->
                                    list[idx] = draft.copy(beneficiaryMemberId = next)
                                }
                            },
                            options = memberOptions
                        )
                    }
                    PocketField(
                        label = stringResource(R.string.expense_tpl_item_person_field),
                        modifier = Modifier.weight(1f)
                    ) {
                        PocketSelect(
                            value = draft.personId,
                            onValueChange = { next ->
                                drafts = drafts.toMutableList().also { list ->
                                    list[idx] = draft.copy(personId = next)
                                }
                            },
                            options = personOptions
                        )
                    }
                }

                PocketField(label = stringResource(R.string.expense_tpl_item_note_field)) {
                    PocketInput(
                        value = draft.note,
                        onValueChange = { next ->
                            drafts = drafts.toMutableList().also { list ->
                                list[idx] = draft.copy(note = next)
                            }
                        },
                        placeholder = stringResource(R.string.expense_tpl_item_note_placeholder)
                    )
                }
            }
        }

        PocketBtn(
            text = stringResource(R.string.expense_tpl_add_item_button),
            variant = BtnVariant.OUTLINE,
            size = BtnSize.SM,
            block = true,
            icon = {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            onClick = {
                val id = nextLocalId
                nextLocalId += 1L
                drafts = drafts + TemplateItemEditorDraft(localId = id)
            },
            testTag = "expense_tpl_add_item_button"
        )
    }
}
