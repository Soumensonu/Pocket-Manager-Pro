package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.CategoryEntity
import com.example.domain.FormatUtils
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.ExpenseTemplateApplyItem
import com.example.viewmodel.ExpenseTemplateWithItems
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import com.example.viewmodel.applyExpenseTemplate
import com.example.viewmodel.formatPaiseForInput
import com.example.viewmodel.formatTemplatePaise
import com.example.viewmodel.observeExpenseTemplatesWithItems
import com.example.viewmodel.parseExpenseTemplateAmountPaise

val EXPENSE_TEMPLATE_ICON_KEYS: List<String> = listOf(
    "coffee",
    "fuel",
    "bus",
    "food",
    "shopping",
    "health",
    "home",
    "receipt"
)

fun expenseTemplateIcon(iconKey: String): ImageVector = when (iconKey.lowercase()) {
    "coffee" -> Icons.Default.LocalCafe
    "fuel" -> Icons.Default.LocalGasStation
    "bus" -> Icons.Default.DirectionsBus
    "food" -> Icons.Default.Restaurant
    "shopping" -> Icons.Default.ShoppingBag
    "health" -> Icons.Default.MedicalServices
    "home" -> Icons.Default.Home
    else -> Icons.Default.ReceiptLong
}

fun expenseTemplateIconLabelRes(iconKey: String): Int = when (iconKey.lowercase()) {
    "coffee" -> R.string.expense_tpl_icon_coffee
    "fuel" -> R.string.expense_tpl_icon_fuel
    "bus" -> R.string.expense_tpl_icon_bus
    "food" -> R.string.expense_tpl_icon_food
    "shopping" -> R.string.expense_tpl_icon_shopping
    "health" -> R.string.expense_tpl_icon_health
    "home" -> R.string.expense_tpl_icon_home
    else -> R.string.expense_tpl_icon_receipt
}

fun resolveExpenseTemplateCategoryBadge(
    categoryId: Int?,
    allCategoriesFlat: List<CategoryEntity>,
    fallbackColor: Color
): Pair<String?, Color> {
    if (categoryId == null) return null to fallbackColor
    val entity = allCategoriesFlat.find { it.id == categoryId } ?: return null to fallbackColor
    val parent = entity.parentId?.let { pid -> allCategoriesFlat.find { it.id == pid } }
    val label = if (parent != null) "${parent.name} › ${entity.name}" else entity.name
    val color = parseHexColor(entity.color.ifBlank { parent?.color }, fallbackColor)
    return label to color
}

/**
 * Horizontal chip row shown inside [QuickAddModal] when adding an individual expense.
 * Displays saved templates plus a compact "Manage" chip to open [ExpenseTemplatesScreen].
 */
@Composable
fun QuickTemplatesChipRow(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onManageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PocketTheme.colors
    val templatesFlow = remember(viewModel) { viewModel.observeExpenseTemplatesWithItems() }
    val templates by templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedBundle by remember { mutableStateOf<ExpenseTemplateWithItems?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.expense_tpl_quick_row_title),
                fontFamily = SoraFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = c.ink700
            )
            if (templates.isEmpty()) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.brand50)
                        .border(1.dp, c.brand400.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onManageClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("quick_templates_manage_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = c.brand600,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.expense_tpl_manage_chip),
                        fontFamily = PlusJakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = c.brand600
                    )
                }
            }
        }

        if (templates.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(templates, key = { it.template.id }) { bundle ->
                    val totalFormatted = formatTemplatePaise(bundle.totalPaise)
                    val chipDesc = stringResource(
                        R.string.expense_tpl_quick_chip_desc,
                        bundle.template.name,
                        totalFormatted
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (c.isDark) c.brand50 else c.brand50.copy(alpha = 0.88f))
                            .border(
                                1.dp,
                                if (c.isDark) c.mint.copy(alpha = 0.28f) else c.brand400.copy(alpha = 0.35f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { selectedBundle = bundle }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .semantics { contentDescription = chipDesc }
                            .testTag("quick_template_chip_${bundle.template.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = expenseTemplateIcon(bundle.template.iconKey),
                                contentDescription = null,
                                tint = if (c.isDark) c.mint else c.brand600,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = bundle.template.name,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = c.ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = totalFormatted,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (c.isDark) c.mint else c.brand700
                        )
                    }
                }

                item(key = "manage_templates") {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.paper200.copy(alpha = 0.7f))
                            .border(1.dp, c.ink900.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onManageClick)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("quick_templates_manage_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = c.ink700,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.expense_tpl_manage_chip),
                            fontFamily = PlusJakartaFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = c.ink800
                        )
                    }
                }
            }
        }
    }

    selectedBundle?.let { bundle ->
        ExpenseTemplateApplySheet(
            bundle = bundle,
            state = state,
            onDismiss = { selectedBundle = null },
            onSaveAll = { accountId, date, checkedItems ->
                viewModel.applyExpenseTemplate(
                    templateName = bundle.template.name,
                    accountId = accountId,
                    date = date,
                    checkedItems = checkedItems,
                    onSuccess = { selectedBundle = null }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }
}

private data class ApplyLineDraft(
    val id: Int,
    val checked: Boolean,
    val label: String,
    val amountText: String,
    val categoryId: Int?,
    val personId: Int?,
    val beneficiaryMemberId: Int?,
    val note: String?
)

/**
 * Compact ModalBottomSheet to review, toggle, adjust amounts, choose account & date,
 * and atomically save all checked items from an [ExpenseTemplateWithItems] bundle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseTemplateApplySheet(
    bundle: ExpenseTemplateWithItems,
    state: AppUiState,
    onDismiss: () -> Unit,
    onSaveAll: (accountId: Int, date: String, checkedItems: List<ExpenseTemplateApplyItem>) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    var showDiscardDialog by remember(bundle.template.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden }
    )

    val defaultAccountId = remember(bundle.template.defaultAccountId, state.accounts) {
        val preferred = bundle.template.defaultAccountId
        if (preferred != null && state.accounts.any { it.id == preferred }) {
            preferred
        } else {
            state.accounts.firstOrNull()?.id
        }
    }
    var selectedAccountId by remember(bundle.template.id, defaultAccountId) {
        mutableStateOf(defaultAccountId)
    }
    var dateText by remember(bundle.template.id) { mutableStateOf(FormatUtils.todayStr()) }
    var drafts by remember(bundle.template.id, bundle.items) {
        mutableStateOf(
            bundle.items.map { item ->
                ApplyLineDraft(
                    id = item.id,
                    checked = true,
                    label = item.label,
                    amountText = formatPaiseForInput(item.amountPaise),
                    categoryId = item.categoryId,
                    personId = item.personId,
                    beneficiaryMemberId = item.beneficiaryMemberId,
                    note = item.note
                )
            }
        )
    }

    val checkedTotalPaise by remember(drafts) {
        derivedStateOf {
            drafts.sumOf { line ->
                if (!line.checked) 0L
                else parseExpenseTemplateAmountPaise(line.amountText) ?: 0L
            }
        }
    }
    val checkedCount by remember(drafts) {
        derivedStateOf { drafts.count { it.checked } }
    }

    val invalidDateMsg = stringResource(R.string.expense_tpl_apply_invalid_date)
    val noAccountMsg = stringResource(R.string.expense_tpl_apply_no_account)
    val noCheckedMsg = stringResource(R.string.expense_tpl_apply_no_checked)
    val invalidAmountMsg = stringResource(R.string.expense_tpl_apply_invalid_amount)
    val uncategorizedLabel = stringResource(R.string.expense_tpl_uncategorized_badge)

    val accountOptions = remember(state.accounts) {
        state.accounts.map { acc ->
            val sub = if (acc.isCreditCard) {
                FormatUtils.money(acc.availableLimit)
            } else {
                FormatUtils.money(acc.balance)
            }
            SelectOption(acc.id, "${acc.name} ($sub)")
        }
    }

    val itemCountLabel = if (bundle.itemCount == 1) {
        stringResource(R.string.expense_tpl_item_count_one)
    } else {
        stringResource(R.string.expense_tpl_item_count_many, bundle.itemCount)
    }

    val initialDateText = remember(bundle.template.id) { FormatUtils.todayStr() }
    val initialDraftSnapshot = remember(bundle.template.id, bundle.items) {
        bundle.items.map { item ->
            Triple(item.id, true, formatPaiseForInput(item.amountPaise))
        }
    }
    val isDirty = remember(selectedAccountId, defaultAccountId, dateText, initialDateText, drafts, initialDraftSnapshot) {
        selectedAccountId != defaultAccountId ||
            dateText != initialDateText ||
            drafts.map { Triple(it.id, it.checked, it.amountText) } != initialDraftSnapshot
    }
    val attemptDismiss: () -> Unit = {
        if (isDirty) showDiscardDialog = true else onDismiss()
    }
    BackHandler(enabled = !showDiscardDialog) { attemptDismiss() }

    ModalBottomSheet(
        onDismissRequest = attemptDismiss,
        sheetState = sheetState,
        containerColor = if (c.isDark) Color(0xFF0E1B16) else c.paper50,
        contentColor = c.ink900,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.brand600.copy(alpha = if (c.isDark) 0.24f else 0.14f))
                            .border(1.dp, c.mint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = expenseTemplateIcon(bundle.template.iconKey),
                            contentDescription = null,
                            tint = if (c.isDark) c.mint else c.brand600,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = bundle.template.name,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = c.ink900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$itemCountLabel · ${stringResource(R.string.expense_tpl_apply_subtitle)}",
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = attemptDismiss,
                    modifier = Modifier.testTag("tpl_apply_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.expense_tpl_close_desc),
                        tint = c.ink600,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable line items + Account/Date
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (drafts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.expense_tpl_apply_no_items),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 13.sp,
                        color = c.ink600,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    drafts.forEachIndexed { idx, line ->
                        val (catLabel, catColor) = resolveExpenseTemplateCategoryBadge(
                            categoryId = line.categoryId,
                            allCategoriesFlat = state.allCategoriesFlat,
                            fallbackColor = c.brand600
                        )
                        val memberName = line.beneficiaryMemberId?.let { mid ->
                            state.familyMembers.find { it.id == mid }?.name
                        }
                        val personName = line.personId?.let { pid ->
                            state.people.find { it.id == pid }?.name
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (line.checked) {
                                        if (c.isDark) Color(0xFF152821) else c.brand50.copy(alpha = 0.65f)
                                    } else {
                                        c.paper200.copy(alpha = 0.45f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (line.checked) c.brand500.copy(alpha = 0.35f) else c.ink900.copy(alpha = 0.08f),
                                    RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = line.checked,
                                onCheckedChange = { checked ->
                                    drafts = drafts.toMutableList().also { list ->
                                        list[idx] = line.copy(checked = checked)
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = if (c.isDark) c.mint else c.brand600,
                                    checkmarkColor = if (c.isDark) c.ink950 else Color.White,
                                    uncheckedColor = c.ink600
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tpl_apply_check_${line.id}")
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = line.label,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = if (line.checked) c.ink900 else c.ink600,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(catColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(catColor)
                                        )
                                        Text(
                                            text = catLabel ?: uncategorizedLabel,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.sp,
                                            color = c.ink800,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val extraMeta = listOfNotNull(memberName, personName).joinToString(" · ")
                                    if (extraMeta.isNotEmpty()) {
                                        Text(
                                            text = extraMeta,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 10.sp,
                                            color = c.ink600,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            PocketInput(
                                value = line.amountText,
                                onValueChange = { next ->
                                    drafts = drafts.toMutableList().also { list ->
                                        list[idx] = line.copy(amountText = next)
                                    }
                                },
                                placeholder = stringResource(R.string.expense_tpl_item_amount_placeholder),
                                leadingText = FormatUtils.currencySymbol(),
                                keyboardType = KeyboardType.Decimal,
                                autoCapitalize = false,
                                modifier = Modifier
                                    .width(106.dp)
                                    .testTag("tpl_apply_amount_${line.id}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (state.accounts.isEmpty()) {
                    Text(
                        text = noAccountMsg,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        color = c.coral
                    )
                } else {
                    PocketField(label = stringResource(R.string.expense_tpl_apply_account_label)) {
                        PocketSelect(
                            value = selectedAccountId,
                            onValueChange = { selectedAccountId = it },
                            options = accountOptions,
                            modifier = Modifier.testTag("tpl_apply_account_select")
                        )
                    }
                }

                PocketField(label = stringResource(R.string.expense_tpl_apply_date_label)) {
                    PocketDateInput(
                        value = dateText,
                        onValueChange = { dateText = it },
                        modifier = Modifier.testTag("tpl_apply_date_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketBtn(
                    text = stringResource(R.string.expense_tpl_cancel_button),
                    variant = BtnVariant.GHOST,
                    onClick = attemptDismiss,
                    modifier = Modifier.weight(1f)
                )
                PocketBtn(
                    text = stringResource(
                        R.string.expense_tpl_apply_save_all,
                        formatTemplatePaise(checkedTotalPaise)
                    ),
                    enabled = checkedCount > 0 && selectedAccountId != null,
                    onClick = {
                        val accId = selectedAccountId
                        if (accId == null) {
                            onValidationError(noAccountMsg)
                            return@PocketBtn
                        }
                        if (!isValidYmdDate(dateText)) {
                            onValidationError(invalidDateMsg)
                            return@PocketBtn
                        }
                        val checked = drafts.filter { it.checked }
                        if (checked.isEmpty()) {
                            onValidationError(noCheckedMsg)
                            return@PocketBtn
                        }
                        val parsedItems = mutableListOf<ExpenseTemplateApplyItem>()
                        for (line in checked) {
                            val paise = parseExpenseTemplateAmountPaise(line.amountText)
                            if (paise == null || paise <= 0L) {
                                onValidationError(invalidAmountMsg)
                                return@PocketBtn
                            }
                            parsedItems += ExpenseTemplateApplyItem(
                                label = line.label,
                                amountPaise = paise,
                                categoryId = line.categoryId,
                                personId = line.personId,
                                beneficiaryMemberId = line.beneficiaryMemberId,
                                note = line.note
                            )
                        }
                        onSaveAll(accId, dateText.trim(), parsedItems)
                    },
                    testTag = "tpl_apply_save_all_button",
                    modifier = Modifier.weight(1.8f)
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sheet_discard_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sheet_discard_body),
                    fontFamily = PlusJakartaFontFamily
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sheet_discard_confirm_btn),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sheet_discard_keep_btn),
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
        )
    }
}
