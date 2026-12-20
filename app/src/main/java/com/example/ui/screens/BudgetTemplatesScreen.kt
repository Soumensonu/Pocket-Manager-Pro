package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.components.BadgeTone
import com.example.ui.components.BtnSize
import com.example.ui.components.BtnVariant
import com.example.ui.components.Panel
import com.example.ui.components.PocketBadge
import com.example.ui.components.PocketBtn
import com.example.ui.components.PocketDateInput
import com.example.ui.components.PocketField
import com.example.ui.components.PocketInput
import com.example.ui.components.PocketModal
import com.example.ui.components.PocketSelect
import com.example.ui.components.SelectOption
import com.example.ui.components.isValidYmdDate
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PocketTheme
import com.example.ui.theme.SoraFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.AppUiState
import com.example.viewmodel.BudgetTemplateAllocationInput
import com.example.viewmodel.BudgetTemplateWithItems
import com.example.viewmodel.PocketManagerViewModel
import com.example.viewmodel.ToastKind
import com.example.viewmodel.applyBudgetTemplate
import com.example.viewmodel.deleteBudgetTemplateWithUndo
import com.example.viewmodel.ensureDefaultBudgetTemplate
import com.example.viewmodel.formatBudgetPaiseForInput
import com.example.viewmodel.formatBudgetTemplatePaise
import com.example.viewmodel.observeBudgetTemplatesWithItems
import com.example.viewmodel.parseBudgetTemplateAmountPaise
import com.example.viewmodel.saveBudgetTemplate
import java.time.LocalDate

val BUDGET_TEMPLATE_ICON_KEYS: List<String> = listOf(
    "home",
    "shopping",
    "health",
    "travel",
    "education",
    "event",
    "fuel",
    "food",
    "office",
    "wallet"
)

fun budgetTemplateIcon(iconKey: String?): ImageVector = when (iconKey?.lowercase()) {
    "home" -> Icons.Default.Home
    "shopping" -> Icons.Default.ShoppingBag
    "health" -> Icons.Default.MedicalServices
    "travel" -> Icons.Default.FlightTakeoff
    "education" -> Icons.Default.School
    "event" -> Icons.Default.Celebration
    "fuel" -> Icons.Default.DirectionsCar
    "food" -> Icons.Default.Restaurant
    "office" -> Icons.Default.Work
    else -> Icons.Default.AccountBalanceWallet
}

fun budgetTemplateIconLabelRes(iconKey: String?): Int = when (iconKey?.lowercase()) {
    "home" -> R.string.budget_tpl_icon_home
    "shopping" -> R.string.budget_tpl_icon_shopping
    "health" -> R.string.budget_tpl_icon_health
    "travel" -> R.string.budget_tpl_icon_travel
    "education" -> R.string.budget_tpl_icon_education
    "event" -> R.string.budget_tpl_icon_event
    "fuel" -> R.string.budget_tpl_icon_fuel
    "food" -> R.string.budget_tpl_icon_food
    "office" -> R.string.budget_tpl_icon_office
    else -> R.string.budget_tpl_icon_wallet
}

@Composable
private fun budgetPeriodLabel(period: String): String = when (period.lowercase()) {
    "weekly" -> stringResource(R.string.budget_tpl_period_weekly)
    "yearly" -> stringResource(R.string.budget_tpl_period_yearly)
    "event" -> stringResource(R.string.budget_tpl_period_event)
    else -> stringResource(R.string.budget_tpl_period_monthly)
}

private fun defaultDateRangeForPeriod(period: String): Pair<String, String> {
    val today = runCatching { LocalDate.now() }.getOrElse { return FormatUtils.todayStr() to FormatUtils.todayStr() }
    return when (period.lowercase()) {
        "weekly" -> today.toString() to today.plusDays(6).toString()
        "yearly" -> LocalDate.of(today.year, 1, 1).toString() to LocalDate.of(today.year, 12, 31).toString()
        "event" -> today.toString() to today.plusDays(21).toString()
        else -> {
            val start = today.withDayOfMonth(1)
            val end = start.withDayOfMonth(start.lengthOfMonth())
            start.toString() to end.toString()
        }
    }
}

@Composable
fun BudgetTemplatesScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val c = PocketTheme.colors
    val templatesFlow = remember(viewModel) { viewModel.observeBudgetTemplatesWithItems() }
    val templates by templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    // Ensure the single default 8-category template is seeded once on first visit
    LaunchedEffect(state.activeProfile.dbName, state.categories.size) {
        if (state.categories.isNotEmpty()) {
            viewModel.ensureDefaultBudgetTemplate()
        }
    }

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    var editorOpen by remember { mutableStateOf(false) }
    var editingBundle by remember { mutableStateOf<BudgetTemplateWithItems?>(null) }
    var applyingBundle by remember { mutableStateOf<BudgetTemplateWithItems?>(null) }
    var deleteCandidate by remember { mutableStateOf<BudgetTemplateWithItems?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Banner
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("budget_tpl_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.budget_tpl_back_desc),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.budget_tpl_screen_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.budget_tpl_screen_subtitle),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                PocketBtn(
                    text = stringResource(R.string.budget_tpl_new_button),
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
                    testTag = "budget_tpl_new_button"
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
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = if (c.isDark) c.mint else c.brand600,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.budget_tpl_empty_title),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = c.ink900,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.budget_tpl_empty_body),
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.5.sp,
                        color = c.ink600,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    PocketBtn(
                        text = stringResource(R.string.budget_tpl_empty_cta),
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
                        testTag = "budget_tpl_empty_cta"
                    )
                }
            }
        } else {
            templates.forEach { bundle ->
                val catCountLabel = if (bundle.categoryCount == 1) {
                    stringResource(R.string.budget_tpl_cat_count_one)
                } else {
                    stringResource(R.string.budget_tpl_cat_count_many, bundle.categoryCount)
                }

                Panel(modifier = Modifier.testTag("budget_tpl_card_${bundle.template.id}")) {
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
                                    imageVector = budgetTemplateIcon(bundle.template.iconKey),
                                    contentDescription = null,
                                    tint = if (c.isDark) c.mint else c.brand600,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = bundle.template.name,
                                        fontFamily = SoraFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = c.ink900,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (bundle.template.isDefault) {
                                        PocketBadge(
                                            text = stringResource(R.string.budget_tpl_default_badge),
                                            tone = BadgeTone.GOOD
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PocketBadge(
                                        text = budgetPeriodLabel(bundle.template.period),
                                        tone = if (bundle.template.period == "event") BadgeTone.WARN else BadgeTone.BRAND
                                    )
                                    Text(
                                        text = catCountLabel,
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        color = c.ink600
                                    )
                                }
                            }
                        }

                        // Compact category pills preview
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            bundle.items.forEach { item ->
                                val cat = mainExpenseCats.find { it.id == item.categoryId }
                                if (cat != null) {
                                    val dotColor = parseHexColor(cat.color, c.brand600)
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(dotColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = cat.name,
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink800
                                        )
                                    }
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
                                text = stringResource(R.string.budget_tpl_use_button),
                                size = BtnSize.SM,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.FlashOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                onClick = { applyingBundle = bundle },
                                testTag = "budget_tpl_use_${bundle.template.id}"
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = {
                                        editingBundle = bundle
                                        editorOpen = true
                                    },
                                    modifier = Modifier.testTag("budget_tpl_edit_${bundle.template.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.budget_tpl_edit_desc),
                                        tint = c.ink700,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                if (!bundle.template.isDefault) {
                                    IconButton(
                                        onClick = { deleteCandidate = bundle },
                                        modifier = Modifier.testTag("budget_tpl_delete_${bundle.template.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.budget_tpl_delete_desc),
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
    }

    if (editorOpen) {
        BudgetTemplateEditorModal(
            editingBundle = editingBundle,
            state = state,
            onClose = {
                editorOpen = false
                editingBundle = null
            },
            onSave = { name, iconKey, period, selectedCatIds ->
                val defaultsMap = editingBundle?.items?.associate { it.categoryId to it.defaultAmountPaise }
                    ?: emptyMap()
                viewModel.saveBudgetTemplate(
                    editingTemplate = editingBundle?.template,
                    name = name,
                    iconKey = iconKey,
                    period = period,
                    selectedCategoryIds = selectedCatIds,
                    existingDefaultsByCatId = defaultsMap,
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
        BudgetTemplateApplySheet(
            bundle = bundle,
            state = state,
            onDismiss = { applyingBundle = null },
            onApply = { period, startDate, endDate, note, allocations, addedCatIds ->
                viewModel.applyBudgetTemplate(
                    template = bundle.template,
                    period = period,
                    startDate = startDate,
                    endDate = endDate,
                    note = note,
                    allocations = allocations,
                    addedCategoryIdsToSave = addedCatIds,
                    onSuccess = {
                        applyingBundle = null
                        onClose()
                    }
                )
            },
            onValidationError = { msg -> viewModel.showToast(msg, ToastKind.ERROR) }
        )
    }

    deleteCandidate?.let { bundle ->
        val countText = if (bundle.categoryCount == 1) {
            stringResource(R.string.budget_tpl_cat_count_one)
        } else {
            stringResource(R.string.budget_tpl_cat_count_many, bundle.categoryCount)
        }
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = if (c.isDark) Color(0xFF10211B) else c.paper50,
            title = {
                Text(
                    text = stringResource(R.string.budget_tpl_delete_confirm_title),
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = c.ink900
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.budget_tpl_delete_confirm_body,
                        bundle.template.name,
                        countText
                    ),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 13.sp,
                    color = c.ink700
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteBudgetTemplateWithUndo(bundle)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("budget_tpl_confirm_delete_button")
                ) {
                    Text(
                        text = stringResource(R.string.budget_tpl_delete_confirm_cta),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.coral
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(
                        text = stringResource(R.string.budget_tpl_cancel_button),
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
private fun BudgetTemplateEditorModal(
    editingBundle: BudgetTemplateWithItems?,
    state: AppUiState,
    onClose: () -> Unit,
    onSave: (name: String, iconKey: String, period: String, selectedCatIds: List<Int>) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val isEditing = editingBundle != null
    val formKey = editingBundle?.template?.id ?: -1

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    var name by remember(formKey) { mutableStateOf(editingBundle?.template?.name ?: "") }
    var period by remember(formKey) { mutableStateOf(editingBundle?.template?.period ?: "monthly") }
    var iconKey by remember(formKey) { mutableStateOf(editingBundle?.template?.iconKey ?: "home") }
    var selectedCatIds by remember(formKey) {
        mutableStateOf<List<Int>>(
            editingBundle?.items?.map { it.categoryId } ?: emptyList()
        )
    }

    val errNameRequired = stringResource(R.string.budget_tpl_err_name_required)
    val errCatsEmpty = stringResource(R.string.budget_tpl_err_categories_empty)

    val periodOptions = listOf(
        SelectOption("monthly", stringResource(R.string.budget_tpl_period_monthly)),
        SelectOption("weekly", stringResource(R.string.budget_tpl_period_weekly)),
        SelectOption("yearly", stringResource(R.string.budget_tpl_period_yearly)),
        SelectOption("event", stringResource(R.string.budget_tpl_period_event))
    )

    PocketModal(
        open = true,
        onClose = onClose,
        title = stringResource(if (isEditing) R.string.budget_tpl_edit_title else R.string.budget_tpl_create_title),
        sub = stringResource(R.string.budget_tpl_modal_subtitle),
        footer = {
            PocketBtn(
                text = stringResource(R.string.budget_tpl_cancel_button),
                variant = BtnVariant.GHOST,
                onClick = onClose
            )
            PocketBtn(
                text = stringResource(if (isEditing) R.string.budget_tpl_update_button else R.string.budget_tpl_save_button),
                testTag = "budget_tpl_save_button",
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        onValidationError(errNameRequired)
                        return@PocketBtn
                    }
                    if (selectedCatIds.isEmpty()) {
                        onValidationError(errCatsEmpty)
                        return@PocketBtn
                    }
                    onSave(cleanName, iconKey, period, selectedCatIds)
                }
            )
        }
    ) {
        PocketField(label = stringResource(R.string.budget_tpl_name_label)) {
            PocketInput(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.budget_tpl_name_placeholder),
                modifier = Modifier.testTag("budget_tpl_name_input")
            )
        }

        PocketField(label = stringResource(R.string.budget_tpl_period_label)) {
            PocketSelect(
                value = period,
                onValueChange = { period = it },
                options = periodOptions,
                modifier = Modifier.testTag("budget_tpl_period_select")
            )
        }

        PocketField(label = stringResource(R.string.budget_tpl_icon_label)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BUDGET_TEMPLATE_ICON_KEYS.forEach { key ->
                    val selected = key == iconKey
                    val label = stringResource(budgetTemplateIconLabelRes(key))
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
                                if (selected) (if (c.isDark) c.mint else c.brand600) else c.ink900.copy(alpha = 0.10f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { iconKey = key }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                            .semantics { contentDescription = label },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = budgetTemplateIcon(key),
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

        HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

        PocketField(
            label = stringResource(R.string.budget_tpl_categories_label),
            hint = stringResource(R.string.budget_tpl_categories_hint, selectedCatIds.size)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.budget_tpl_categories_helper),
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    color = c.ink600
                )
                mainExpenseCats.forEach { cat ->
                    val isChecked = cat.id in selectedCatIds
                    val catColor = parseHexColor(cat.color, c.brand600)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isChecked) {
                                    if (c.isDark) Color(0xFF152A22) else c.brand50
                                } else {
                                    c.paper200.copy(alpha = 0.4f)
                                }
                            )
                            .border(
                                1.dp,
                                if (isChecked) c.brand500.copy(alpha = 0.4f) else c.ink900.copy(alpha = 0.08f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                selectedCatIds = if (isChecked) {
                                    selectedCatIds.filterNot { it == cat.id }
                                } else {
                                    selectedCatIds + cat.id
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selectedCatIds = if (checked) {
                                    (selectedCatIds + cat.id).distinct()
                                } else {
                                    selectedCatIds.filterNot { it == cat.id }
                                }
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = if (c.isDark) c.mint else c.brand600,
                                checkmarkColor = if (c.isDark) c.ink950 else Color.White,
                                uncheckedColor = c.ink600
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(catColor)
                        )
                        Text(
                            text = cat.name,
                            fontFamily = SoraFontFamily,
                            fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 13.sp,
                            color = c.ink900,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private data class AllocationRowDraft(
    val categoryId: Int,
    val categoryName: String,
    val colorHex: String,
    val amountText: String,
    val addedInline: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BudgetTemplateApplySheet(
    bundle: BudgetTemplateWithItems,
    state: AppUiState,
    onDismiss: () -> Unit,
    onApply: (
        period: String,
        startDate: String,
        endDate: String,
        note: String?,
        allocations: List<BudgetTemplateAllocationInput>,
        addedCategoryIdsToSave: List<Int>
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    var period by remember(bundle.template.id) { mutableStateOf(bundle.template.period) }
    val initialDates = remember(bundle.template.id) { defaultDateRangeForPeriod(bundle.template.period) }
    var startDate by remember(bundle.template.id) { mutableStateOf(initialDates.first) }
    var endDate by remember(bundle.template.id) { mutableStateOf(initialDates.second) }
    var note by remember(bundle.template.id) { mutableStateOf("") }

    var rows by remember(bundle.template.id, bundle.items, mainExpenseCats) {
        mutableStateOf(
            bundle.items.mapNotNull { item ->
                val cat = mainExpenseCats.find { it.id == item.categoryId } ?: return@mapNotNull null
                AllocationRowDraft(
                    categoryId = cat.id,
                    categoryName = cat.name,
                    colorHex = cat.color,
                    amountText = formatBudgetPaiseForInput(item.defaultAmountPaise),
                    addedInline = false
                )
            }
        )
    }

    var showAddCategoryPicker by remember { mutableStateOf(false) }
    var saveAddedToTemplate by remember { mutableStateOf(false) }

    val availableToAdd = remember(mainExpenseCats, rows) {
        val usedIds = rows.map { it.categoryId }.toSet()
        mainExpenseCats.filter { it.id !in usedIds }
    }

    val hasInlineAdditions by remember(rows) {
        derivedStateOf { rows.any { it.addedInline } }
    }

    val liveTotalPaise by remember(rows) {
        derivedStateOf {
            rows.sumOf { parseBudgetTemplateAmountPaise(it.amountText) ?: 0L }
        }
    }
    val positiveCount by remember(rows) {
        derivedStateOf {
            rows.count { (parseBudgetTemplateAmountPaise(it.amountText) ?: 0L) > 0L }
        }
    }

    val errInvalidDates = stringResource(R.string.budget_tpl_err_invalid_dates)
    val errDateOrder = stringResource(R.string.budget_tpl_err_date_order)
    val errInvalidAmount = stringResource(R.string.budget_tpl_err_invalid_amount)
    val errNoPositive = stringResource(R.string.budget_tpl_err_no_positive_amount)

    val periodOptions = listOf(
        SelectOption("monthly", stringResource(R.string.budget_tpl_period_monthly)),
        SelectOption("weekly", stringResource(R.string.budget_tpl_period_weekly)),
        SelectOption("yearly", stringResource(R.string.budget_tpl_period_yearly)),
        SelectOption("event", stringResource(R.string.budget_tpl_period_event))
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            // Sheet Header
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
                            imageVector = budgetTemplateIcon(bundle.template.iconKey),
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
                            text = stringResource(R.string.budget_tpl_apply_subtitle),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("budget_tpl_apply_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.budget_tpl_close_desc),
                        tint = c.ink600,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live Total Banner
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
                    fontSize = 20.sp,
                    color = if (c.isDark) c.mint else c.brand700
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Scrollable form body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketField(label = stringResource(R.string.budget_tpl_period_label)) {
                    PocketSelect(
                        value = period,
                        onValueChange = { nextPeriod ->
                            period = nextPeriod
                            val range = defaultDateRangeForPeriod(nextPeriod)
                            startDate = range.first
                            endDate = range.second
                        },
                        options = periodOptions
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
                            modifier = Modifier.testTag("budget_tpl_apply_start_input")
                        )
                    }
                    PocketField(
                        label = stringResource(R.string.budget_tpl_apply_end_label),
                        modifier = Modifier.weight(1f)
                    ) {
                        PocketDateInput(
                            value = endDate,
                            onValueChange = { endDate = it },
                            modifier = Modifier.testTag("budget_tpl_apply_end_input")
                        )
                    }
                }

                HorizontalDivider(color = c.ink900.copy(alpha = 0.08f))

                // Main-category allocation rows (blank numeric inputs, no leading zeros)
                rows.forEachIndexed { idx, row ->
                    val dotColor = parseHexColor(row.colorHex, c.brand600)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (c.isDark) Color(0xFF152720) else c.brand50.copy(alpha = 0.5f))
                            .border(1.dp, c.ink900.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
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
                            text = row.categoryName,
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = c.ink900,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        PocketInput(
                            value = row.amountText,
                            onValueChange = { next ->
                                rows = rows.toMutableList().also { list ->
                                    list[idx] = row.copy(amountText = next)
                                }
                            },
                            placeholder = stringResource(R.string.budget_tpl_apply_amount_placeholder),
                            leadingText = FormatUtils.currencySymbol(),
                            keyboardType = KeyboardType.Decimal,
                            autoCapitalize = false,
                            modifier = Modifier
                                .width(114.dp)
                                .testTag("budget_tpl_apply_amount_${row.categoryId}")
                        )
                        if (row.addedInline) {
                            IconButton(
                                onClick = {
                                    rows = rows.filterNot { it.categoryId == row.categoryId }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.budget_tpl_apply_remove_row_desc),
                                    tint = c.coral,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Inline + Add Category button & picker right inside this sheet
                PocketBtn(
                    text = stringResource(R.string.budget_tpl_apply_add_category),
                    variant = BtnVariant.OUTLINE,
                    size = BtnSize.SM,
                    block = true,
                    onClick = { showAddCategoryPicker = !showAddCategoryPicker },
                    testTag = "budget_tpl_apply_add_category_button"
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
                                                rows = rows + AllocationRowDraft(
                                                    categoryId = cat.id,
                                                    categoryName = cat.name,
                                                    colorHex = cat.color,
                                                    amountText = "",
                                                    addedInline = true
                                                )
                                                showAddCategoryPicker = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("budget_tpl_inline_cat_${cat.id}"),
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

                if (hasInlineAdditions) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { saveAddedToTemplate = !saveAddedToTemplate }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = saveAddedToTemplate,
                            onCheckedChange = { saveAddedToTemplate = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = if (c.isDark) c.mint else c.brand600,
                                checkmarkColor = if (c.isDark) c.ink950 else Color.White,
                                uncheckedColor = c.ink600
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(
                            text = stringResource(R.string.budget_tpl_apply_save_added_to_tpl),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = c.ink800
                        )
                    }
                }

                PocketField(label = stringResource(R.string.budget_tpl_apply_note_label)) {
                    PocketInput(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = stringResource(R.string.budget_tpl_apply_note_placeholder)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketBtn(
                    text = stringResource(R.string.budget_tpl_cancel_button),
                    variant = BtnVariant.GHOST,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                PocketBtn(
                    text = stringResource(
                        R.string.budget_tpl_apply_create_cta,
                        formatBudgetTemplatePaise(liveTotalPaise)
                    ),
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
                        val parsedAllocations = mutableListOf<BudgetTemplateAllocationInput>()
                        for (row in rows) {
                            val paise = parseBudgetTemplateAmountPaise(row.amountText)
                            if (paise == null) {
                                onValidationError(errInvalidAmount)
                                return@PocketBtn
                            }
                            if (paise > 0L) {
                                parsedAllocations += BudgetTemplateAllocationInput(
                                    categoryId = row.categoryId,
                                    categoryName = row.categoryName,
                                    amountPaise = paise
                                )
                            }
                        }
                        if (parsedAllocations.isEmpty()) {
                            onValidationError(errNoPositive)
                            return@PocketBtn
                        }
                        val addedIds = if (saveAddedToTemplate) {
                            rows.filter { it.addedInline }.map { it.categoryId }
                        } else emptyList()

                        onApply(
                            period,
                            startDate.trim(),
                            endDate.trim(),
                            note.trim().takeIf { it.isNotEmpty() },
                            parsedAllocations,
                            addedIds
                        )
                    },
                    testTag = "budget_tpl_apply_submit_button",
                    modifier = Modifier.weight(1.9f)
                )
            }
        }
    }
}
