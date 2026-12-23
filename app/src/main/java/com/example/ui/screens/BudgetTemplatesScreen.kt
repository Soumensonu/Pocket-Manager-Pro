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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.BudgetTemplatePctPrefs
import com.example.domain.FormatUtils
import com.example.ui.components.BadgeTone
import com.example.ui.components.BtnSize
import com.example.ui.components.BtnVariant
import com.example.ui.components.BudgetAllocationControlsRow
import com.example.ui.components.Panel
import com.example.ui.components.PocketBadge
import com.example.ui.components.PocketBtn
import com.example.ui.components.PocketDateInput
import com.example.ui.components.PocketField
import com.example.ui.components.PocketInput
import com.example.ui.components.PocketSelect
import com.example.ui.components.SegmentOption
import com.example.ui.components.SegmentedControl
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
import com.example.viewmodel.allocateEqualTotalPaise
import com.example.viewmodel.allocateTotalByBasisPoints
import com.example.viewmodel.amountPaiseFromPercentBps
import com.example.viewmodel.applyBudgetTemplate
import com.example.viewmodel.deleteBudgetTemplateWithUndo
import com.example.viewmodel.ensureDefaultBudgetTemplate
import com.example.viewmodel.formatBudgetBpsDisplay
import com.example.viewmodel.formatBudgetBpsForInput
import com.example.viewmodel.formatBudgetPaiseForInput
import com.example.viewmodel.formatBudgetTemplatePaise
import com.example.viewmodel.isMonthlyHouseholdTemplate
import com.example.viewmodel.monthlyHouseholdSuggestedBps
import com.example.viewmodel.observeBudgetTemplatesWithItems
import com.example.viewmodel.parseBudgetPercentBps
import com.example.viewmodel.parseBudgetTemplateAmountPaise
import com.example.viewmodel.percentBpsFromAmountPaise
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

/**
 * Pre-filled payload used by 1-tap "Repeat" (Next Month) on BudgetsScreen to open
 * [BudgetTemplateApplySheet] with the exact same categories, amounts, and next calendar month dates.
 */
data class RepeatBudgetPrefill(
    val period: String,
    val startDate: String,
    val endDate: String,
    val note: String?,
    val allocations: List<BudgetTemplateAllocationInput>
)

private fun resolveSuggestedBpsForTemplate(
    context: android.content.Context,
    dbName: String,
    bundle: BudgetTemplateWithItems,
    mainExpenseCats: List<com.example.domain.CategoryNode>
): Map<Int, Int> {
    val saved = BudgetTemplatePctPrefs.getSuggestedBpsMap(context, dbName, bundle.template.id)
    if (saved.isNotEmpty()) return saved
    if (isMonthlyHouseholdTemplate(bundle.template)) {
        val result = LinkedHashMap<Int, Int>()
        bundle.items.forEach { item ->
            val cat = mainExpenseCats.find { it.id == item.categoryId }
            val bps = monthlyHouseholdSuggestedBps(cat?.name)
            if (bps > 0) result[item.categoryId] = bps
        }
        return result
    }
    return emptyMap()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetTemplatesScreen(
    state: AppUiState,
    viewModel: PocketManagerViewModel,
    initialTab: String = "monthly", // "monthly", "event", "all"
    onOpenSingleCustom: (() -> Unit)? = null,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val c = PocketTheme.colors
    val context = LocalContext.current
    val templatesFlow = remember(viewModel) { viewModel.observeBudgetTemplatesWithItems() }
    val templates by templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var pctPrefsVersion by remember { mutableIntStateOf(0) }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }

    // Ensure default Monthly Household + 5 system Event Templates are seeded once per workspace
    LaunchedEffect(state.activeProfile.dbName, state.categories.size) {
        if (state.categories.isNotEmpty()) {
            viewModel.ensureDefaultBudgetTemplate()
        }
    }

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    val filteredTemplates = remember(templates, activeTab) {
        when (activeTab) {
            "event" -> templates.filter { it.template.period.equals("event", ignoreCase = true) }
            "monthly" -> templates.filter { !it.template.period.equals("event", ignoreCase = true) }
            else -> templates
        }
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
                            text = when (activeTab) {
                                "event" -> stringResource(R.string.budget_tpl_subtitle_event)
                                "monthly" -> stringResource(R.string.budget_tpl_subtitle_monthly)
                                else -> stringResource(R.string.budget_tpl_screen_subtitle)
                            },
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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

                    if (onOpenSingleCustom != null) {
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                                .clickable { onOpenSingleCustom() }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("budget_tpl_single_custom_link"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.budget_tpl_single_custom_link),
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Focus Filter Tabs (Monthly & Custom / Events / All)
        SegmentedControl(
            value = activeTab,
            onChange = { activeTab = it },
            options = listOf(
                SegmentOption("monthly", stringResource(R.string.budget_tpl_tab_monthly)),
                SegmentOption("event", stringResource(R.string.budget_tpl_tab_event)),
                SegmentOption("all", stringResource(R.string.budget_tpl_tab_all))
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (filteredTemplates.isEmpty()) {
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
                        text = stringResource(
                            if (templates.isEmpty()) R.string.budget_tpl_empty_title
                            else R.string.budget_tpl_filter_empty_title
                        ),
                        fontFamily = SoraFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = c.ink900,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(
                            if (templates.isEmpty()) R.string.budget_tpl_empty_body
                            else R.string.budget_tpl_filter_empty_body
                        ),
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
            filteredTemplates.forEach { bundle ->
                val catCountLabel = if (bundle.categoryCount == 1) {
                    stringResource(R.string.budget_tpl_cat_count_one)
                } else {
                    stringResource(R.string.budget_tpl_cat_count_many, bundle.categoryCount)
                }
                val preset = bundle.preset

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
                                    if (preset != null) {
                                        PocketBadge(
                                            text = stringResource(R.string.budget_tpl_preset_badge),
                                            tone = BadgeTone.WARN
                                        )
                                    } else if (bundle.template.isDefault) {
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

                        // Compact category pills preview (preset lines show suggested % defaults)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (preset != null) {
                                preset.lines.forEach { line ->
                                    val dotColor = parseHexColor(line.colorHex, c.brand600)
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
                                            text = stringResource(line.labelRes),
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 11.sp,
                                            color = c.ink800
                                        )
                                        if (line.suggestedBps > 0) {
                                            Text(
                                                text = stringResource(
                                                    R.string.budget_tpl_suggested_pct_tag,
                                                    formatBudgetBpsDisplay(line.suggestedBps)
                                                ),
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                                color = dotColor
                                            )
                                        }
                                    }
                                }
                            } else {
                                val suggestedMap = remember(
                                    bundle.template.id,
                                    bundle.items,
                                    mainExpenseCats,
                                    state.activeProfile.dbName,
                                    pctPrefsVersion
                                ) {
                                    resolveSuggestedBpsForTemplate(context, state.activeProfile.dbName, bundle, mainExpenseCats)
                                }
                                bundle.items.forEach { item ->
                                    val cat = mainExpenseCats.find { it.id == item.categoryId }
                                    if (cat != null) {
                                        val dotColor = parseHexColor(cat.color, c.brand600)
                                        val itemBps = suggestedMap[cat.id] ?: 0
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
                                            if (itemBps > 0) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.budget_tpl_suggested_pct_tag,
                                                        formatBudgetBpsDisplay(itemBps)
                                                    ),
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp,
                                                    color = dotColor
                                                )
                                            }
                                        }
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
        BudgetTemplateEditorSheet(
            editingBundle = editingBundle,
            defaultPeriod = if (activeTab == "event") "event" else "monthly",
            state = state,
            onClose = {
                editorOpen = false
                editingBundle = null
            },
            onSave = { name, iconKey, period, selectedCatIds, preservePreset, suggestedBpsMap ->
                val defaultsMap = editingBundle?.items?.associate { it.categoryId to it.defaultAmountPaise }
                    ?: emptyMap()
                viewModel.saveBudgetTemplate(
                    editingTemplate = editingBundle?.template,
                    name = name,
                    iconKey = iconKey,
                    period = period,
                    selectedCategoryIds = selectedCatIds,
                    existingDefaultsByCatId = defaultsMap,
                    preservePresetNote = preservePreset,
                    suggestedBpsByCatId = suggestedBpsMap,
                    onSuccess = {
                        pctPrefsVersion += 1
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

@Composable
private fun DiscardChangesDialog(
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit
) {
    val c = PocketTheme.colors
    AlertDialog(
        onDismissRequest = onKeepEditing,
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
                onClick = onDiscard,
                modifier = Modifier.testTag("budget_tpl_discard_confirm_button")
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
            TextButton(
                onClick = onKeepEditing,
                modifier = Modifier.testTag("budget_tpl_keep_editing_button")
            ) {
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

/**
 * Full-height non-swipe-dismissible modal dialog for creating/editing a budget template.
 * Protects against accidental drag/back dismissal with an unsaved-changes confirmation dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetTemplateEditorSheet(
    editingBundle: BudgetTemplateWithItems?,
    defaultPeriod: String,
    state: AppUiState,
    onClose: () -> Unit,
    onSave: (
        name: String,
        iconKey: String,
        period: String,
        selectedCatIds: List<Int>,
        preservePresetNote: Boolean,
        suggestedBpsByCatId: Map<Int, Int>?
    ) -> Unit,
    onValidationError: (String) -> Unit
) {
    val c = PocketTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isEditing = editingBundle != null
    val formKey = editingBundle?.template?.id ?: -1

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    val initialName = editingBundle?.template?.name ?: ""
    val initialPeriod = editingBundle?.template?.period ?: defaultPeriod
    val initialIconKey = editingBundle?.template?.iconKey ?: if (defaultPeriod == "event") "event" else "home"
    val initialCatIds = remember(formKey, editingBundle) {
        editingBundle?.items?.map { it.categoryId }?.distinct() ?: emptyList()
    }
    val initialPctBpsMap = remember(formKey, editingBundle, mainExpenseCats, state.activeProfile.dbName) {
        if (editingBundle != null && editingBundle.preset == null) {
            resolveSuggestedBpsForTemplate(context, state.activeProfile.dbName, editingBundle, mainExpenseCats)
        } else {
            emptyMap()
        }
    }

    var name by remember(formKey) { mutableStateOf(initialName) }
    var period by remember(formKey) { mutableStateOf(initialPeriod) }
    var iconKey by remember(formKey) { mutableStateOf(initialIconKey) }
    var selectedCatIds by remember(formKey) { mutableStateOf<List<Int>>(initialCatIds) }
    var pctTextByCatId by remember(formKey, initialPctBpsMap) {
        mutableStateOf(
            initialPctBpsMap.mapValues { (_, bps) -> formatBudgetBpsForInput(bps) }
        )
    }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val isSystemEventPreset = editingBundle?.preset != null
    val errInvalidPercent = stringResource(R.string.budget_tpl_err_invalid_percent)

    val hasUnsavedChanges by remember(name, period, iconKey, selectedCatIds, initialCatIds, pctTextByCatId, initialPctBpsMap) {
        derivedStateOf {
            val pctChanged = !isSystemEventPreset && selectedCatIds.any { cid ->
                val curBps = parseBudgetPercentBps(pctTextByCatId[cid] ?: "") ?: -1
                val origBps = initialPctBpsMap[cid] ?: 0
                curBps != origBps
            }
            name != initialName ||
                period != initialPeriod ||
                iconKey != initialIconKey ||
                selectedCatIds.distinct() != initialCatIds ||
                pctChanged
        }
    }

    val requestClose: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onClose()
        }
    }

    val errNameRequired = stringResource(R.string.budget_tpl_err_name_required)
    val errCatsEmpty = stringResource(R.string.budget_tpl_err_categories_empty)

    val periodOptions = listOf(
        SelectOption("monthly", stringResource(R.string.budget_tpl_period_monthly)),
        SelectOption("weekly", stringResource(R.string.budget_tpl_period_weekly)),
        SelectOption("yearly", stringResource(R.string.budget_tpl_period_yearly)),
        SelectOption("event", stringResource(R.string.budget_tpl_period_event))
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
                .padding(horizontal = 10.dp, vertical = 12.dp),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(if (isEditing) R.string.budget_tpl_edit_title else R.string.budget_tpl_create_title),
                            fontFamily = SoraFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = c.ink900
                        )
                        Text(
                            text = stringResource(R.string.budget_tpl_modal_subtitle),
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 11.5.sp,
                            color = c.ink600
                        )
                    }
                    IconButton(
                        onClick = requestClose,
                        modifier = Modifier.testTag("budget_tpl_editor_close_button")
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

                // Scrollable Body (no swipe-to-dismiss gesture)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    if (isChecked && !isSystemEventPreset) {
                                        PocketInput(
                                            value = pctTextByCatId[cat.id] ?: "",
                                            onValueChange = { nextPct ->
                                                pctTextByCatId = pctTextByCatId.toMutableMap().apply {
                                                    put(cat.id, nextPct)
                                                }
                                            },
                                            placeholder = stringResource(R.string.budget_tpl_custom_pct_placeholder),
                                            trailingIcon = {
                                                Text(
                                                    text = stringResource(R.string.budget_tpl_mode_percent),
                                                    fontFamily = SpaceGroteskFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.5.sp,
                                                    color = if (c.isDark) c.mint else c.brand700,
                                                    modifier = Modifier.padding(end = 6.dp)
                                                )
                                            },
                                            keyboardType = KeyboardType.Decimal,
                                            autoCapitalize = false,
                                            modifier = Modifier
                                                .width(86.dp)
                                                .testTag("budget_tpl_editor_pct_${cat.id}")
                                        )
                                    }
                                }
                            }
                            if (!isSystemEventPreset && selectedCatIds.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.budget_tpl_custom_pct_helper),
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.5.sp,
                                    color = c.ink600
                                )
                            }
                        }
                    }
                }

                // Sticky Footer (outside scroll column)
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
                            val parsedPctMap = if (!isSystemEventPreset) {
                                val out = LinkedHashMap<Int, Int>()
                                for (cid in selectedCatIds.distinct()) {
                                    val raw = pctTextByCatId[cid].orEmpty()
                                    if (raw.isNotBlank()) {
                                        val bps = parseBudgetPercentBps(raw)
                                        if (bps == null) {
                                            onValidationError(errInvalidPercent)
                                            return@PocketBtn
                                        }
                                        if (bps > 0) out[cid] = bps
                                    }
                                }
                                out
                            } else null
                            val catsUnchanged = selectedCatIds.distinct() == initialCatIds
                            val preservePreset = editingBundle?.preset != null && catsUnchanged
                            onSave(cleanName, iconKey, period, selectedCatIds, preservePreset, parsedPctMap)
                        },
                        modifier = Modifier.weight(1.6f)
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onClose()
            }
        )
    }
}

private data class AllocationRowDraft(
    val rowKey: String,
    val categoryId: Int,
    val categoryName: String,
    val colorHex: String,
    val amountText: String,
    val percentText: String,
    val suggestedBps: Int = 0,
    val lastEdited: String = "amt", // "amt" or "pct"
    val addedInline: Boolean = false
)

/**
 * Full-height non-swipe-dismissible modal sheet for applying a budget template with:
 * - Optional Total Budget input + "Auto-fill by suggested %" button (exact Long paise math)
 * - Dual ₹ & % manual entry fields on every row with live two-way sync
 * - Non-blocking allocation summary badge (balanced / remaining / over)
 * - Internal vertical scroll + imePadding() + Unsaved Changes discard guard
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetTemplateApplySheet(
    bundle: BudgetTemplateWithItems,
    state: AppUiState,
    repeatPrefill: RepeatBudgetPrefill? = null,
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
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val preset = bundle.preset

    val mainExpenseCats = remember(state.categories) {
        state.categories.filter { it.kind.equals("expense", ignoreCase = true) }
    }

    val initialDates = remember(bundle.template.id, repeatPrefill) {
        if (repeatPrefill != null) {
            repeatPrefill.startDate to repeatPrefill.endDate
        } else {
            defaultDateRangeForPeriod(bundle.template.period)
        }
    }
    val initialPeriod = repeatPrefill?.period ?: bundle.template.period
    val initialNote = repeatPrefill?.note ?: ""
    val initialRepeatTotalPaise = remember(repeatPrefill) {
        repeatPrefill?.allocations?.sumOf { it.amountPaise } ?: 0L
    }

    var period by remember(bundle.template.id, repeatPrefill) { mutableStateOf(initialPeriod) }
    var startDate by remember(bundle.template.id, repeatPrefill) { mutableStateOf(initialDates.first) }
    var endDate by remember(bundle.template.id, repeatPrefill) { mutableStateOf(initialDates.second) }
    var note by remember(bundle.template.id, repeatPrefill) { mutableStateOf(initialNote) }
    var totalBudgetText by remember(bundle.template.id, repeatPrefill) {
        mutableStateOf(formatBudgetPaiseForInput(initialRepeatTotalPaise))
    }
    var noSuggestedHint by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    // Resolve localized preset labels outside remember lambda
    val presetLabels: List<String> = preset?.lines?.map { stringResource(it.labelRes) } ?: emptyList()

    val templateSuggestedBpsMap = remember(bundle.template.id, bundle.items, mainExpenseCats, state.activeProfile.dbName) {
        resolveSuggestedBpsForTemplate(context, state.activeProfile.dbName, bundle, mainExpenseCats)
    }

    var rows by remember(bundle.template.id, bundle.items, mainExpenseCats, presetLabels, repeatPrefill, templateSuggestedBpsMap) {
        val initialRows = if (repeatPrefill != null) {
            repeatPrefill.allocations.mapIndexed { idx, alloc ->
                val cat = mainExpenseCats.find { it.id == alloc.categoryId }
                val pctBps = percentBpsFromAmountPaise(initialRepeatTotalPaise, alloc.amountPaise)
                AllocationRowDraft(
                    rowKey = "repeat_${alloc.categoryId}_$idx",
                    categoryId = alloc.categoryId,
                    categoryName = alloc.categoryName,
                    colorHex = cat?.color ?: "#0B6B54",
                    amountText = formatBudgetPaiseForInput(alloc.amountPaise),
                    percentText = formatBudgetBpsForInput(pctBps),
                    suggestedBps = templateSuggestedBpsMap[alloc.categoryId] ?: 0,
                    lastEdited = "amt",
                    addedInline = false
                )
            }
        } else if (preset != null) {
            val fallbackCat = mainExpenseCats.find {
                it.name.trim().equals("Events & Celebrations", ignoreCase = true)
            } ?: mainExpenseCats.firstOrNull()
            preset.lines.mapIndexedNotNull { idx, line ->
                val storedItem = bundle.items.getOrNull(idx)
                val cat = (storedItem?.let { item -> mainExpenseCats.find { it.id == item.categoryId } })
                    ?: mainExpenseCats.find { it.name.trim().equals(line.fallbackCategoryName, ignoreCase = true) }
                    ?: fallbackCat
                    ?: return@mapIndexedNotNull null
                AllocationRowDraft(
                    rowKey = "preset_${preset.key}_$idx",
                    categoryId = cat.id,
                    categoryName = presetLabels.getOrElse(idx) { cat.name },
                    colorHex = line.colorHex,
                    amountText = "",
                    percentText = "",
                    suggestedBps = line.suggestedBps,
                    lastEdited = "amt",
                    addedInline = false
                )
            }
        } else {
            bundle.items.mapIndexedNotNull { idx, item ->
                val cat = mainExpenseCats.find { it.id == item.categoryId } ?: return@mapIndexedNotNull null
                AllocationRowDraft(
                    rowKey = "item_${cat.id}_$idx",
                    categoryId = cat.id,
                    categoryName = cat.name,
                    colorHex = cat.color,
                    amountText = formatBudgetPaiseForInput(item.defaultAmountPaise),
                    percentText = "",
                    suggestedBps = templateSuggestedBpsMap[cat.id] ?: 0,
                    lastEdited = "amt",
                    addedInline = false
                )
            }
        }
        mutableStateOf(initialRows)
    }

    var showAddCategoryPicker by remember { mutableStateOf(false) }
    var saveAddedToTemplate by remember { mutableStateOf(false) }

    val availableToAdd = remember(mainExpenseCats, rows, preset) {
        if (preset != null) {
            val usedNames = rows.map { it.categoryName.lowercase() }.toSet()
            mainExpenseCats.filter { it.name.lowercase() !in usedNames }
        } else {
            val usedIds = rows.map { it.categoryId }.toSet()
            mainExpenseCats.filter { it.id !in usedIds }
        }
    }

    val hasInlineAdditions by remember(rows) {
        derivedStateOf { rows.any { it.addedInline } }
    }

    val totalBudgetPaise by remember(totalBudgetText) {
        derivedStateOf { parseBudgetTemplateAmountPaise(totalBudgetText) ?: 0L }
    }

    val liveTotalPaise by remember(rows) {
        derivedStateOf {
            rows.sumOf { parseBudgetTemplateAmountPaise(it.amountText) ?: 0L }
        }
    }

    val totalAllocatedBps by remember(rows, totalBudgetPaise) {
        derivedStateOf {
            if (totalBudgetPaise > 0L) {
                percentBpsFromAmountPaise(totalBudgetPaise, liveTotalPaise)
            } else {
                rows.sumOf { parseBudgetPercentBps(it.percentText) ?: 0 }
            }
        }
    }

    val positiveCount by remember(rows) {
        derivedStateOf {
            rows.count { (parseBudgetTemplateAmountPaise(it.amountText) ?: 0L) > 0L }
        }
    }

    val hasUnsavedChanges by remember(
        totalBudgetText, note, rows, period, startDate, endDate, initialDates, initialPeriod, initialNote, initialRepeatTotalPaise, repeatPrefill
    ) {
        derivedStateOf {
            if (repeatPrefill != null) {
                period != initialPeriod ||
                    startDate != initialDates.first ||
                    endDate != initialDates.second ||
                    note != initialNote ||
                    liveTotalPaise != initialRepeatTotalPaise
            } else {
                totalBudgetText.isNotBlank() ||
                    note.isNotBlank() ||
                    period != initialPeriod ||
                    startDate != initialDates.first ||
                    endDate != initialDates.second ||
                    rows.any { row ->
                        val amt = parseBudgetTemplateAmountPaise(row.amountText) ?: 1L
                        val pct = parseBudgetPercentBps(row.percentText) ?: 1
                        row.addedInline || amt > 0L || pct > 0 || row.amountText.isNotBlank() || row.percentText.isNotBlank()
                    }
            }
        }
    }

    val requestClose: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val errInvalidDates = stringResource(R.string.budget_tpl_err_invalid_dates)
    val errDateOrder = stringResource(R.string.budget_tpl_err_date_order)
    val errInvalidAmount = stringResource(R.string.budget_tpl_err_invalid_amount)
    val errInvalidPercent = stringResource(R.string.budget_tpl_err_invalid_percent)
    val errNoPositive = stringResource(R.string.budget_tpl_err_no_positive_amount)
    val noSuggestedMsg = stringResource(R.string.budget_tpl_alloc_no_suggested_hint)
    val currSymbol = FormatUtils.currencySymbol()

    val periodOptions = listOf(
        SelectOption("monthly", stringResource(R.string.budget_tpl_period_monthly)),
        SelectOption("weekly", stringResource(R.string.budget_tpl_period_weekly)),
        SelectOption("yearly", stringResource(R.string.budget_tpl_period_yearly)),
        SelectOption("event", stringResource(R.string.budget_tpl_period_event))
    )

    // Non-blocking allocation summary badge
    val summaryText: String?
    val summaryTone: BadgeTone
    when {
        totalBudgetPaise > 0L && liveTotalPaise == totalBudgetPaise -> {
            summaryText = stringResource(R.string.budget_tpl_alloc_summary_exact)
            summaryTone = BadgeTone.GOOD
        }
        totalBudgetPaise > 0L && liveTotalPaise < totalBudgetPaise -> {
            val remPaise = totalBudgetPaise - liveTotalPaise
            summaryText = stringResource(
                R.string.budget_tpl_alloc_summary_remaining,
                formatBudgetBpsDisplay(totalAllocatedBps),
                formatBudgetTemplatePaise(remPaise)
            )
            summaryTone = BadgeTone.BRAND
        }
        totalBudgetPaise > 0L && liveTotalPaise > totalBudgetPaise -> {
            val overPaise = liveTotalPaise - totalBudgetPaise
            val overBps = (totalAllocatedBps - 10_000).coerceAtLeast(0)
            summaryText = stringResource(
                R.string.budget_tpl_alloc_summary_over,
                formatBudgetBpsDisplay(overBps),
                formatBudgetTemplatePaise(overPaise)
            )
            summaryTone = BadgeTone.BAD
        }
        totalAllocatedBps > 10_000 -> {
            summaryText = stringResource(
                R.string.budget_tpl_alloc_summary_pct_over,
                formatBudgetBpsDisplay(totalAllocatedBps - 10_000)
            )
            summaryTone = BadgeTone.WARN
        }
        totalAllocatedBps > 0 -> {
            summaryText = stringResource(
                R.string.budget_tpl_alloc_summary_pct_only,
                formatBudgetBpsDisplay(totalAllocatedBps)
            )
            summaryTone = BadgeTone.BRAND
        }
        else -> {
            summaryText = null
            summaryTone = BadgeTone.NEUTRAL
        }
    }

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
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.96f)
                    .widthIn(max = 600.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (c.isDark) Color(0xFF0E1B16) else c.paper50)
                    .border(
                        1.dp,
                        if (c.isDark) c.mint.copy(alpha = 0.22f) else c.ink900.copy(alpha = 0.08f),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                // Sheet Header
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
                                text = stringResource(
                                    if (repeatPrefill != null) R.string.budget_tpl_repeat_subtitle
                                    else R.string.budget_tpl_apply_subtitle
                                ),
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 11.5.sp,
                                color = c.ink600
                            )
                        }
                    }
                    IconButton(
                        onClick = requestClose,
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

                // Live Total & Non-Blocking Allocation Status Banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (c.isDark) Color(0xFF132A22) else c.brand50)
                        .border(1.dp, c.mint.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                    if (summaryText != null) {
                        PocketBadge(
                            text = summaryText,
                            tone = summaryTone
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Scrollable form body (zero swipe-to-dismiss conflict with IME/scroll)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Optional Total Budget + Auto-fill by suggested %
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
                                autoCapitalize = false,
                                modifier = Modifier.testTag("budget_tpl_total_budget_input")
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
                                val allocatedPaise = allocateTotalByBasisPoints(totalBudgetPaise, weights)
                                rows = rows.mapIndexed { idx, row ->
                                    val paise = allocatedPaise.getOrElse(idx) { 0L }
                                    val bps = weights.getOrElse(idx) { 0 }
                                    row.copy(
                                        amountText = formatBudgetPaiseForInput(paise),
                                        percentText = formatBudgetBpsForInput(bps),
                                        lastEdited = "pct"
                                    )
                                }
                            },
                            onSplitEqually = {
                                if (totalBudgetPaise <= 0L || rows.isEmpty()) return@BudgetAllocationControlsRow
                                noSuggestedHint = null
                                val allocatedPaise = allocateEqualTotalPaise(totalBudgetPaise, rows.size)
                                rows = rows.mapIndexed { idx, row ->
                                    val paise = allocatedPaise.getOrElse(idx) { 0L }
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
                                rows = rows.map { row ->
                                    row.copy(amountText = "", percentText = "", lastEdited = "amt")
                                }
                            }
                        )
                    }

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

                    // Category allocation rows with paired ₹ and % live-synced inputs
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
                                    text = row.categoryName,
                                    fontFamily = SoraFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = c.ink900,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (row.suggestedBps > 0) {
                                    Text(
                                        text = stringResource(
                                            R.string.budget_tpl_suggested_pct_tag,
                                            formatBudgetBpsDisplay(row.suggestedBps)
                                        ),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp,
                                        color = if (c.isDark) c.mint else c.brand700,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(dotColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (row.addedInline) {
                                    IconButton(
                                        onClick = {
                                            rows = rows.filterNot { it.rowKey == row.rowKey }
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
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .testTag("budget_tpl_apply_amount_${row.rowKey}")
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
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .testTag("budget_tpl_apply_percent_${row.rowKey}")
                                )
                            }
                        }
                    }

                    // Inline + Add Category button & picker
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
                                                        rowKey = "inline_${cat.id}_${rows.size}",
                                                        categoryId = cat.id,
                                                        categoryName = cat.name,
                                                        colorHex = cat.color,
                                                        amountText = "",
                                                        percentText = "",
                                                        suggestedBps = 0,
                                                        lastEdited = "amt",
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

                    if (hasInlineAdditions && preset == null) {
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
                            placeholder = stringResource(
                                if (period.equals("event", ignoreCase = true)) {
                                    R.string.budget_tpl_apply_note_placeholder_event
                                } else {
                                    R.string.budget_tpl_apply_note_placeholder
                                }
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Sticky Footer Actions (outside scroll column, never clipped on gesture-nav devices)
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
                            val addedIds = if (saveAddedToTemplate && preset == null) {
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

    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            }
        )
    }
}
