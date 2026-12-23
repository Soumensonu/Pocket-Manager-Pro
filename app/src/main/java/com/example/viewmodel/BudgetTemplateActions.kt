package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.R
import com.example.data.BudgetEntity
import com.example.data.BudgetTemplateEntity
import com.example.data.BudgetTemplateItemEntity
import com.example.data.PocketDatabase
import com.example.domain.BudgetPlanKeys
import com.example.domain.BudgetTemplatePctPrefs
import com.example.domain.MemberExpenseReportEngine
import com.example.widget.PocketWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

/**
 * The 8 default main expense categories seeded into the default monthly budget template.
 * Explicitly excludes "Personal Expenses".
 */
val DEFAULT_BUDGET_TEMPLATE_CATEGORY_NAMES: List<String> = listOf(
    "Food & Dining",
    "Housing & Bills",
    "Travel & Vehicle",
    "Shopping & Personal",
    "Health & Medical",
    "Events & Celebrations",
    "Family & Education",
    "EMI, Tax & Others"
)

/**
 * Realistic suggested percentage defaults (basis points, 10000 = 100%) for the default
 * "Monthly Household" template, matched safely by normalized category name.
 */
val MONTHLY_HOUSEHOLD_SUGGESTED_BPS: Map<String, Int> = mapOf(
    "housing & bills" to 3000,       // 30%
    "food & dining" to 2500,         // 25%
    "emi, tax & others" to 1500,     // 15%
    "travel & vehicle" to 1000,      // 10%
    "family & education" to 800,     // 8%
    "shopping & personal" to 500,    // 5%
    "health & medical" to 400,       // 4%
    "events & celebrations" to 300   // 3%
)

fun monthlyHouseholdSuggestedBps(categoryName: String?): Int {
    val key = categoryName?.trim()?.lowercase() ?: return 0
    return MONTHLY_HOUSEHOLD_SUGGESTED_BPS[key] ?: 0
}

fun isMonthlyHouseholdTemplate(template: BudgetTemplateEntity): Boolean {
    return template.isDefault &&
        !template.period.equals("event", ignoreCase = true) &&
        systemEventPresetFor(template) == null
}

private const val EXCLUDED_DEFAULT_CATEGORY_NAME = "Personal Expenses"
const val SYSTEM_EVENT_PRESET_PREFIX = "system_preset:"

/**
 * One standalone line inside a system Event Template preset.
 * Uses exact integer basis points ([suggestedBps], where 10000 = 100.00%)
 * and maps onto an existing main expense category without polluting global categories.
 */
data class EventTemplatePresetLine(
    val labelRes: Int,
    val fallbackCategoryName: String,
    val suggestedBps: Int,
    val colorHex: String
)

/**
 * Metadata + flat standalone line list for one of the 5 inclusive system Event Templates.
 */
data class SystemEventTemplatePreset(
    val key: String,
    val nameRes: Int,
    val iconKey: String = "event",
    val lines: List<EventTemplatePresetLine>
) {
    val noteTag: String get() = "$SYSTEM_EVENT_PRESET_PREFIX$key"
}

/**
 * 5 inclusive standalone Event Templates seeded once per workspace without global category duplication.
 * Notice: strictly uses "Festival" (no "Puja") and zero parent-child inheritance.
 */
val SYSTEM_EVENT_TEMPLATE_PRESETS: List<SystemEventTemplatePreset> = listOf(
    SystemEventTemplatePreset(
        key = "general_event",
        nameRes = R.string.budget_tpl_event_general_name,
        iconKey = "event",
        lines = listOf(
            EventTemplatePresetLine(R.string.budget_tpl_item_venue_setup, "Events & Celebrations", 2500, "#7C3AED"),
            EventTemplatePresetLine(R.string.budget_tpl_item_food_catering, "Food & Dining", 3000, "#0B6B54"),
            EventTemplatePresetLine(R.string.budget_tpl_item_decor_essentials, "Events & Celebrations", 1500, "#E8A33D"),
            EventTemplatePresetLine(R.string.budget_tpl_item_gifts_clothing, "Shopping & Personal", 1000, "#BE123C"),
            EventTemplatePresetLine(R.string.budget_tpl_item_travel_guests, "Travel & Vehicle", 1000, "#1D4ED8"),
            EventTemplatePresetLine(R.string.budget_tpl_item_misc, "EMI, Tax & Others", 1000, "#475569")
        )
    ),
    SystemEventTemplatePreset(
        key = "wedding",
        nameRes = R.string.budget_tpl_event_wedding_name,
        iconKey = "event",
        lines = listOf(
            EventTemplatePresetLine(R.string.budget_tpl_item_bridal_wear, "Shopping & Personal", 1500, "#DB2777"),
            EventTemplatePresetLine(R.string.budget_tpl_item_groom_wear, "Shopping & Personal", 1000, "#1D4ED8"),
            EventTemplatePresetLine(R.string.budget_tpl_item_jewellery, "Shopping & Personal", 3000, "#D97706"),
            EventTemplatePresetLine(R.string.budget_tpl_item_cosmetics, "Shopping & Personal", 500, "#EC4899"),
            EventTemplatePresetLine(R.string.budget_tpl_item_photography, "Events & Celebrations", 500, "#0E7490"),
            EventTemplatePresetLine(R.string.budget_tpl_item_videography, "Events & Celebrations", 500, "#0284C7"),
            EventTemplatePresetLine(R.string.budget_tpl_item_registration, "EMI, Tax & Others", 100, "#475569"),
            EventTemplatePresetLine(R.string.budget_tpl_item_reception, "Events & Celebrations", 1500, "#7C3AED"),
            EventTemplatePresetLine(R.string.budget_tpl_item_guests_procession, "Travel & Vehicle", 500, "#0B6B54"),
            EventTemplatePresetLine(R.string.budget_tpl_item_honeymoon, "Travel & Vehicle", 500, "#059669"),
            EventTemplatePresetLine(R.string.budget_tpl_item_wedding_gifts, "Events & Celebrations", 400, "#E8A33D")
        )
    ),
    SystemEventTemplatePreset(
        key = "birthday",
        nameRes = R.string.budget_tpl_event_birthday_name,
        iconKey = "event",
        lines = listOf(
            EventTemplatePresetLine(R.string.budget_tpl_item_cake_food, "Food & Dining", 3000, "#0B6B54"),
            EventTemplatePresetLine(R.string.budget_tpl_item_decoration, "Events & Celebrations", 1500, "#E8A33D"),
            EventTemplatePresetLine(R.string.budget_tpl_item_gifts, "Events & Celebrations", 1500, "#DB2777"),
            EventTemplatePresetLine(R.string.budget_tpl_item_venue, "Events & Celebrations", 2000, "#7C3AED"),
            EventTemplatePresetLine(R.string.budget_tpl_item_photography, "Events & Celebrations", 1000, "#0E7490"),
            EventTemplatePresetLine(R.string.budget_tpl_item_entertainment, "Events & Celebrations", 1000, "#1D4ED8")
        )
    ),
    SystemEventTemplatePreset(
        key = "festival",
        nameRes = R.string.budget_tpl_event_festival_name,
        iconKey = "event",
        lines = listOf(
            EventTemplatePresetLine(R.string.budget_tpl_item_festival_decor, "Events & Celebrations", 2000, "#D97706"),
            EventTemplatePresetLine(R.string.budget_tpl_item_flowers_essentials, "Events & Celebrations", 1000, "#EC4899"),
            EventTemplatePresetLine(R.string.budget_tpl_item_food_sweets_prasad, "Food & Dining", 2500, "#0B6B54"),
            EventTemplatePresetLine(R.string.budget_tpl_item_clothes_gifts, "Shopping & Personal", 2500, "#7C3AED"),
            EventTemplatePresetLine(R.string.budget_tpl_item_cultural_events, "Events & Celebrations", 1000, "#0E7490"),
            EventTemplatePresetLine(R.string.budget_tpl_item_misc, "EMI, Tax & Others", 1000, "#475569")
        )
    ),
    SystemEventTemplatePreset(
        key = "funeral",
        nameRes = R.string.budget_tpl_event_funeral_name,
        iconKey = "event",
        lines = listOf(
            EventTemplatePresetLine(R.string.budget_tpl_item_rituals_arrangements, "Events & Celebrations", 3000, "#334155"),
            EventTemplatePresetLine(R.string.budget_tpl_item_ceremony_venue, "Events & Celebrations", 2000, "#475569"),
            EventTemplatePresetLine(R.string.budget_tpl_item_food_hospitality, "Food & Dining", 2500, "#0B6B54"),
            EventTemplatePresetLine(R.string.budget_tpl_item_travel, "Travel & Vehicle", 1500, "#1D4ED8"),
            EventTemplatePresetLine(R.string.budget_tpl_item_legal_misc, "EMI, Tax & Others", 1000, "#64748B")
        )
    )
)

/**
 * Resolves the [SystemEventTemplatePreset] for a saved [BudgetTemplateEntity], if any.
 */
fun systemEventPresetFor(template: BudgetTemplateEntity): SystemEventTemplatePreset? {
    val note = template.note ?: return null
    if (!note.startsWith(SYSTEM_EVENT_PRESET_PREFIX)) return null
    val key = note.removePrefix(SYSTEM_EVENT_PRESET_PREFIX).trim()
    return SYSTEM_EVENT_TEMPLATE_PRESETS.find { it.key == key }
}

/**
 * Combined read model pairing a saved [BudgetTemplateEntity] header with its sorted main-category items.
 */
data class BudgetTemplateWithItems(
    val template: BudgetTemplateEntity,
    val items: List<BudgetTemplateItemEntity>
) {
    val preset: SystemEventTemplatePreset? get() = systemEventPresetFor(template)
    val categoryCount: Int get() = preset?.lines?.size ?: items.size
    val totalDefaultPaise: Long get() = items.sumOf { it.defaultAmountPaise }
}

/**
 * Allocation line item entered when applying a budget template to create concurrent [BudgetEntity] plans.
 */
data class BudgetTemplateAllocationInput(
    val categoryId: Int,
    val categoryName: String,
    val amountPaise: Long
)

/**
 * Decimal-safe parser converting user input into exact Long minor units (paise).
 * Blank input returns 0L; invalid/negative input returns null.
 */
fun parseBudgetTemplateAmountPaise(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "").replace("₹", "").trim()
    if (cleaned.isEmpty()) return 0L
    if (cleaned.startsWith("-")) return null
    val validRegex = Regex("""^\d+(\.\d{0,2})?$""")
    if (!validRegex.matches(cleaned)) return null
    return runCatching {
        BigDecimal(cleaned)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }.getOrNull()
}

/**
 * Decimal-safe parser converting percentage input (e.g. "15", "12.5") into basis points (10000 = 100%).
 * Blank returns 0; negative/invalid returns null. Allows values > 100% (non-blocking UX).
 */
fun parseBudgetPercentBps(raw: String): Int? {
    val cleaned = raw.trim().replace("%", "").replace(",", "").trim()
    if (cleaned.isEmpty()) return 0
    if (cleaned.startsWith("-")) return null
    val validRegex = Regex("""^\d+(\.\d{0,2})?$""")
    if (!validRegex.matches(cleaned)) return null
    return runCatching {
        val bps = BigDecimal(cleaned)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        if (bps > 100_000L) null else bps.toInt()
    }.getOrNull()
}

/**
 * Formats integer basis points (10000 = 100%) into an editable string (blank for 0).
 */
fun formatBudgetBpsForInput(bps: Int): String {
    if (bps <= 0) return ""
    val whole = bps / 100
    val frac = bps % 100
    return if (frac == 0) {
        whole.toString()
    } else {
        "$whole.${frac.toString().padStart(2, '0')}".trimEnd('0')
    }
}

/**
 * Formats integer basis points for compact display (e.g. 1500 -> "15", 1250 -> "12.5", 0 -> "0").
 */
fun formatBudgetBpsDisplay(bps: Int): String {
    if (bps == 0) return "0"
    val absBps = kotlin.math.abs(bps)
    val sign = if (bps < 0) "-" else ""
    val whole = absBps / 100
    val frac = absBps % 100
    return if (frac == 0) {
        "$sign$whole"
    } else {
        "$sign$whole.${frac.toString().padStart(2, '0')}".trimEnd('0')
    }
}

/**
 * Computes exact minor units (paise) from [totalPaise] and basis points [bps] using HALF_UP integer math.
 */
fun amountPaiseFromPercentBps(totalPaise: Long, bps: Int): Long {
    if (totalPaise <= 0L || bps <= 0) return 0L
    val divisor = BigInteger.valueOf(10_000L)
    val half = BigInteger.valueOf(5_000L)
    return (BigInteger.valueOf(totalPaise) * BigInteger.valueOf(bps.toLong()) + half)
        .divide(divisor)
        .toLong()
}

/**
 * Computes basis points (10000 = 100%) from [amountPaise] relative to [totalPaise] using HALF_UP integer math.
 */
fun percentBpsFromAmountPaise(totalPaise: Long, amountPaise: Long): Int {
    if (totalPaise <= 0L || amountPaise <= 0L) return 0
    val totalBi = BigInteger.valueOf(totalPaise)
    val half = totalBi.divide(BigInteger.valueOf(2L))
    val raw = (BigInteger.valueOf(amountPaise) * BigInteger.valueOf(10_000L) + half)
        .divide(totalBi)
        .toLong()
    return raw.coerceIn(0L, 100_000L).toInt()
}

/**
 * Distributes [totalPaise] across rows according to [basisPointsList] with exact Long paise arithmetic.
 * When weights sum to 10000 (100%), uses largest-remainder allocation so the sum matches [totalPaise]
 * to the exact paisa.
 */
fun allocateTotalByBasisPoints(totalPaise: Long, basisPointsList: List<Int>): List<Long> {
    if (totalPaise <= 0L || basisPointsList.isEmpty()) return basisPointsList.map { 0L }
    val divisor = BigInteger.valueOf(10_000L)
    val totalBi = BigInteger.valueOf(totalPaise)
    val rawProducts = basisPointsList.map { totalBi * BigInteger.valueOf(it.coerceAtLeast(0).toLong()) }
    val floors = rawProducts.map { it.divide(divisor).toLong() }.toMutableList()
    val remainders = rawProducts.map { it.remainder(divisor) }
    val sumBps = basisPointsList.sumOf { it.coerceAtLeast(0) }

    if (sumBps == 10_000) {
        val leftover = totalPaise - floors.sum()
        if (leftover != 0L) {
            val largestIdx = floors.indices.maxByOrNull { floors[it] } ?: 0
            floors[largestIdx] = (floors[largestIdx] + leftover).coerceAtLeast(0L)
        }
    } else {
        val half = BigInteger.valueOf(5_000L)
        for (i in floors.indices) {
            if (remainders[i] >= half) floors[i] = floors[i] + 1L
        }
    }
    return floors
}

/**
 * Divides [totalPaise] evenly across [count] rows using exact Long paise math,
 * placing any rounding remainder paise onto the first row so the sum matches [totalPaise] exactly.
 */
fun allocateEqualTotalPaise(totalPaise: Long, count: Int): List<Long> {
    if (count <= 0) return emptyList()
    if (totalPaise <= 0L) return List(count) { 0L }
    val base = totalPaise / count.toLong()
    val rem = totalPaise % count.toLong()
    return List(count) { idx -> if (idx == 0) base + rem else base }
}

/**
 * Formats exact Long minor units (paise) into a clean editable input with blank string for 0.
 */
fun formatBudgetPaiseForInput(paise: Long): String {
    if (paise <= 0L) return ""
    val whole = paise / 100L
    val frac = paise % 100L
    return if (frac == 0L) {
        whole.toString()
    } else {
        "$whole.${frac.toString().padStart(2, '0')}".trimEnd('0')
    }
}

/**
 * Converts exact Long minor units (paise) to the exact 2-decimal Double representation stored in [BudgetEntity].
 */
fun budgetPaiseToExactDouble(paise: Long): Double {
    return BigDecimal.valueOf(paise, 2).toDouble()
}

/**
 * Formats exact Long minor units (paise) with active currency symbol and integer arithmetic.
 */
fun formatBudgetTemplatePaise(paise: Long): String {
    return MemberExpenseReportEngine.formatMinorUnits(paise)
}

/**
 * Idempotently seeds:
 * 1) The default 8-category "Monthly Household" template (only when no templates exist yet), AND
 * 2) All 5 inclusive system Event Templates (General Event, Wedding, Birthday, Festival, Funeral)
 *    if missing by their `system_preset:<key>` tag — without creating duplicate global categories.
 */
fun PocketManagerViewModel.ensureDefaultBudgetTemplate() {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val pocketDao = db.pocketDao()

        db.withTransaction {
            val allCats = pocketDao.getCategoriesList().filter {
                it.kind.equals("expense", ignoreCase = true) && it.parentId == null
            }
            if (allCats.isEmpty()) return@withTransaction

            val existingTemplates = tplDao.getBudgetTemplatesList()
            val fallbackCat = allCats.find {
                it.name.trim().equals("Events & Celebrations", ignoreCase = true)
            } ?: allCats.first()

            // 1) Default Monthly Household template (only when table is initially empty)
            if (existingTemplates.isEmpty()) {
                val mainExpenseCats = allCats.filter {
                    !it.name.trim().equals(EXCLUDED_DEFAULT_CATEGORY_NAME, ignoreCase = true)
                }
                val matchedCats = DEFAULT_BUDGET_TEMPLATE_CATEGORY_NAMES.mapNotNull { targetName ->
                    mainExpenseCats.find { it.name.trim().equals(targetName, ignoreCase = true) }
                }
                if (matchedCats.isNotEmpty()) {
                    val templateId = tplDao.insertBudgetTemplate(
                        BudgetTemplateEntity(
                            name = appCtx.getString(R.string.budget_tpl_default_name),
                            iconKey = "home",
                            period = "monthly",
                            isDefault = true,
                            note = null,
                            createdAt = System.currentTimeMillis()
                        )
                    ).toInt()
                    tplDao.insertBudgetTemplateItems(
                        matchedCats.mapIndexed { idx, cat ->
                            BudgetTemplateItemEntity(
                                templateId = templateId,
                                categoryId = cat.id,
                                defaultAmountPaise = 0L,
                                sortOrder = idx
                            )
                        }
                    )
                }
            }

            // 2) Ensure all 5 system Event Templates exist cleanly (matched by noteTag)
            val existingNoteTags = existingTemplates.mapNotNull { it.note }.toSet()
            val baseTime = System.currentTimeMillis()
            SYSTEM_EVENT_TEMPLATE_PRESETS.forEachIndexed { presetIdx, preset ->
                if (preset.noteTag in existingNoteTags) return@forEachIndexed
                val templateId = tplDao.insertBudgetTemplate(
                    BudgetTemplateEntity(
                        name = appCtx.getString(preset.nameRes),
                        iconKey = preset.iconKey,
                        period = "event",
                        isDefault = true,
                        note = preset.noteTag,
                        createdAt = baseTime + presetIdx + 1L
                    )
                ).toInt()
                val items = preset.lines.mapIndexed { idx, line ->
                    val matchedCat = allCats.find {
                        it.name.trim().equals(line.fallbackCategoryName, ignoreCase = true)
                    } ?: fallbackCat
                    BudgetTemplateItemEntity(
                        templateId = templateId,
                        categoryId = matchedCat.id,
                        defaultAmountPaise = 0L,
                        sortOrder = idx
                    )
                }
                tplDao.insertBudgetTemplateItems(items)
            }
        }
    }
}

/**
 * Observes all saved budget templates paired with their sorted main-category items for the active workspace.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun PocketManagerViewModel.observeBudgetTemplatesWithItems(): Flow<List<BudgetTemplateWithItems>> {
    val appCtx = appContextInternal()
    return activeProfileFlowInternal()
        .map { it.dbName }
        .distinctUntilChanged()
        .flatMapLatest { dbName ->
            val tplDao = PocketDatabase.getDatabase(appCtx, dbName).templateAndInvestmentDao()
            combine(
                tplDao.observeBudgetTemplates(),
                tplDao.observeAllBudgetTemplateItems()
            ) { templates, allItems ->
                val grouped = allItems.groupBy { it.templateId }
                templates.map { template ->
                    BudgetTemplateWithItems(
                        template = template,
                        items = grouped[template.id].orEmpty()
                            .sortedWith(compareBy<BudgetTemplateItemEntity> { it.sortOrder }.thenBy { it.id })
                    )
                }
            }
        }
}

/**
 * Atomically creates or updates a budget template header and replaces its main-category items.
 */
fun PocketManagerViewModel.saveBudgetTemplate(
    editingTemplate: BudgetTemplateEntity?,
    name: String,
    iconKey: String,
    period: String,
    selectedCategoryIds: List<Int>,
    existingDefaultsByCatId: Map<Int, Long> = emptyMap(),
    preservePresetNote: Boolean = false,
    suggestedBpsByCatId: Map<Int, Int>? = null,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanName = name.trim()
    val distinctCatIds = selectedCategoryIds.distinct()

    when {
        cleanName.isEmpty() -> {
            showToast(appCtx.getString(R.string.budget_tpl_err_name_required), ToastKind.ERROR)
            return
        }
        distinctCatIds.isEmpty() -> {
            showToast(appCtx.getString(R.string.budget_tpl_err_categories_empty), ToastKind.ERROR)
            return
        }
    }

    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val isUpdate = editingTemplate != null && editingTemplate.id > 0

        db.withTransaction {
            val targetId = if (isUpdate) {
                val nextNote = if (preservePresetNote) editingTemplate!!.note else {
                    editingTemplate!!.note?.takeUnless { it.startsWith(SYSTEM_EVENT_PRESET_PREFIX) }
                }
                val updated = editingTemplate.copy(
                    name = cleanName,
                    iconKey = iconKey,
                    period = period,
                    note = nextNote
                )
                tplDao.updateBudgetTemplate(updated)
                if (!preservePresetNote) {
                    tplDao.deleteBudgetItemsByTemplate(editingTemplate.id)
                }
                editingTemplate.id
            } else {
                tplDao.insertBudgetTemplate(
                    BudgetTemplateEntity(
                        name = cleanName,
                        iconKey = iconKey,
                        period = period,
                        isDefault = false,
                        note = null,
                        createdAt = System.currentTimeMillis()
                    )
                ).toInt()
            }

            if (!isUpdate || !preservePresetNote) {
                val entities = distinctCatIds.mapIndexed { idx, catId ->
                    BudgetTemplateItemEntity(
                        templateId = targetId,
                        categoryId = catId,
                        defaultAmountPaise = existingDefaultsByCatId[catId] ?: 0L,
                        sortOrder = idx
                    )
                }
                tplDao.insertBudgetTemplateItems(entities)
            }
            if (suggestedBpsByCatId != null && !preservePresetNote) {
                val validSet = distinctCatIds.toSet()
                val filteredPct = suggestedBpsByCatId.filterKeys { it in validSet }.filterValues { it > 0 }
                BudgetTemplatePctPrefs.saveSuggestedBpsMap(appCtx, profile.dbName, targetId, filteredPct)
            }
        }

        withContext(Dispatchers.Main) {
            val msgRes = if (isUpdate) R.string.budget_tpl_updated_toast else R.string.budget_tpl_saved_toast
            showToast(appCtx.getString(msgRes, cleanName), ToastKind.SUCCESS)
            onSuccess()
        }
    }
}

/**
 * Editable row passed to [saveGroupedBudgetPlan] for atomic whole-plan edits.
 */
data class GroupedBudgetEditRow(
    val existingBudget: BudgetEntity?,
    val categoryId: Int,
    val name: String,
    val amountPaise: Long
)

/**
 * Atomically updates a grouped budget plan:
 * - Updates kept/modified [BudgetEntity] rows
 * - Inserts newly added category rows matching templateId/period/iconKey/dates
 * - Deletes removed rows
 * - Renames `transactions.budgetPlanKey` if startDate or endDate changed so linked expenses stay attached
 */
fun PocketManagerViewModel.saveGroupedBudgetPlan(
    originalRows: List<BudgetEntity>,
    templateId: Int,
    planTitle: String,
    period: String,
    iconKey: String?,
    oldStartDate: String,
    oldEndDate: String,
    newStartDate: String,
    newEndDate: String,
    note: String?,
    rows: List<GroupedBudgetEditRow>,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanTitle = planTitle.trim().ifBlank { appCtx.getString(R.string.budget_tpl_default_group_name) }
    val cleanStart = newStartDate.trim()
    val cleanEnd = newEndDate.trim()
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val positiveRows = rows.filter { it.amountPaise > 0L && it.name.trim().isNotEmpty() }
    if (positiveRows.isEmpty()) {
        showToast(appCtx.getString(R.string.budget_tpl_err_no_positive_amount), ToastKind.WARN)
        return
    }
    val profile = activeProfileSnapshotInternal()
    val oldKey = BudgetPlanKeys.planKeyFor(
        BudgetEntity(
            id = 0,
            name = cleanTitle,
            period = period,
            startDate = oldStartDate.trim(),
            endDate = oldEndDate.trim(),
            templateId = templateId
        )
    )
    val newKey = BudgetPlanKeys.planKeyFor(
        BudgetEntity(
            id = 0,
            name = cleanTitle,
            period = period,
            startDate = cleanStart,
            endDate = cleanEnd,
            templateId = templateId
        )
    )
    val datesChanged = oldKey != newKey
    val baseTime = System.currentTimeMillis()

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val pocketDao = db.pocketDao()
        var relinkedCount = 0

        db.withTransaction {
            val keptExistingIds = positiveRows.mapNotNull { it.existingBudget?.id }.toSet()
            originalRows.forEach { oldRow ->
                if (oldRow.id !in keptExistingIds) {
                    pocketDao.deleteBudgetItemsByBudget(oldRow.id)
                    pocketDao.deleteBudget(oldRow.id)
                }
            }

            positiveRows.forEachIndexed { idx, row ->
                val existing = row.existingBudget
                if (existing != null) {
                    pocketDao.insertBudget(
                        existing.copy(
                            name = row.name.trim(),
                            period = period,
                            categoryId = row.categoryId,
                            amount = budgetPaiseToExactDouble(row.amountPaise),
                            startDate = cleanStart,
                            endDate = cleanEnd,
                            note = cleanNote,
                            iconKey = iconKey ?: existing.iconKey,
                            templateId = templateId
                        )
                    )
                } else {
                    pocketDao.insertBudget(
                        BudgetEntity(
                            name = row.name.trim(),
                            period = period,
                            categoryId = row.categoryId,
                            amount = budgetPaiseToExactDouble(row.amountPaise),
                            startDate = cleanStart,
                            endDate = cleanEnd,
                            note = cleanNote,
                            isLocked = false,
                            createdAt = baseTime + idx,
                            iconKey = iconKey,
                            templateId = templateId
                        )
                    )
                }
            }

            if (datesChanged) {
                relinkedCount = pocketDao.renameTransactionBudgetPlanKey(oldKey, newKey)
            }
        }

        PocketWidgetUpdater.refreshAllWidgets(appCtx)

        withContext(Dispatchers.Main) {
            val msg = if (relinkedCount > 0) {
                appCtx.getString(R.string.budget_group_edit_relinked_toast, cleanTitle, relinkedCount)
            } else {
                appCtx.getString(R.string.budget_group_edit_updated_toast, cleanTitle, positiveRows.size)
            }
            showToast(msg, ToastKind.SUCCESS)
            onSuccess()
        }
    }
}

/**
 * Updates the name and exact planned minor-unit limit of an existing [BudgetEntity] row
 * (used from grouped and standalone cards on `BudgetsScreen`).
 */
fun PocketManagerViewModel.updateBudgetLimit(
    budget: BudgetEntity,
    newName: String,
    newAmountPaise: Long,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanName = newName.trim()
    if (cleanName.isEmpty() || newAmountPaise <= 0L) {
        showToast(appCtx.getString(R.string.budget_edit_err_invalid), ToastKind.ERROR)
        return
    }
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        db.pocketDao().insertBudget(
            budget.copy(
                name = cleanName,
                amount = budgetPaiseToExactDouble(newAmountPaise)
            )
        )
        PocketWidgetUpdater.refreshAllWidgets(appCtx)
        withContext(Dispatchers.Main) {
            showToast(appCtx.getString(R.string.budget_edit_updated_toast, cleanName), ToastKind.SUCCESS)
            onSuccess()
        }
    }
}

/**
 * Deletes a budget template and its items atomically, emitting a global Snackbar UNDO snapshot.
 */
fun PocketManagerViewModel.deleteBudgetTemplateWithUndo(bundle: BudgetTemplateWithItems) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val capturedItems = db.withTransaction {
            val existingItems = tplDao.getBudgetItemsByTemplate(bundle.template.id)
            tplDao.deleteBudgetItemsByTemplate(bundle.template.id)
            tplDao.deleteBudgetTemplate(bundle.template.id)
            existingItems
        }
        BudgetTemplatePctPrefs.deleteTemplatePct(appCtx, profile.dbName, bundle.template.id)

        withContext(Dispatchers.Main) {
            emitPendingUndoEventInternal(
                PendingUndoEvent(
                    message = appCtx.getString(R.string.budget_tpl_deleted_toast, bundle.template.name),
                    snapshot = UndoableDeleteSnapshot.BudgetTemplate(
                        dbName = profile.dbName,
                        label = bundle.template.name,
                        template = bundle.template,
                        items = capturedItems
                    )
                )
            )
        }
    }
}

/**
 * Applies a budget template inside a single atomic DB transaction:
 * - Creates one concurrent main-category [BudgetEntity] per row with `amountPaise > 0L`
 *   (with NO `BudgetItemEntity` sub-category breakdown rows so sub-category expenses roll up automatically).
 * - Optionally saves inline-added main categories back to the template.
 */
fun PocketManagerViewModel.applyBudgetTemplate(
    template: BudgetTemplateEntity,
    period: String,
    startDate: String,
    endDate: String,
    note: String?,
    allocations: List<BudgetTemplateAllocationInput>,
    addedCategoryIdsToSave: List<Int> = emptyList(),
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val positiveRows = allocations.filter { it.amountPaise > 0L }
    if (positiveRows.isEmpty()) {
        showToast(appCtx.getString(R.string.budget_tpl_err_no_positive_amount), ToastKind.WARN)
        return
    }

    val cleanStart = startDate.trim()
    val cleanEnd = endDate.trim()
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val totalPaise = positiveRows.sumOf { it.amountPaise }
    val baseTime = System.currentTimeMillis()
    val profile = activeProfileSnapshotInternal()

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val pocketDao = db.pocketDao()
        val tplDao = db.templateAndInvestmentDao()

        db.withTransaction {
            val budgetsToInsert = positiveRows.mapIndexed { idx, row ->
                BudgetEntity(
                    name = row.categoryName,
                    period = period,
                    categoryId = row.categoryId,
                    amount = budgetPaiseToExactDouble(row.amountPaise),
                    startDate = cleanStart,
                    endDate = cleanEnd,
                    note = cleanNote,
                    isLocked = false,
                    createdAt = baseTime + idx,
                    iconKey = template.iconKey,
                    templateId = template.id
                )
            }
            pocketDao.insertBudgets(budgetsToInsert)

            if (addedCategoryIdsToSave.isNotEmpty()) {
                val existingItems = tplDao.getBudgetItemsByTemplate(template.id)
                val existingCatIds = existingItems.map { it.categoryId }.toSet()
                var nextOrder = (existingItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
                val newItems = addedCategoryIdsToSave
                    .distinct()
                    .filter { it !in existingCatIds }
                    .map { catId ->
                        BudgetTemplateItemEntity(
                            templateId = template.id,
                            categoryId = catId,
                            defaultAmountPaise = 0L,
                            sortOrder = nextOrder++
                        )
                    }
                if (newItems.isNotEmpty()) {
                    tplDao.insertBudgetTemplateItems(newItems)
                }
            }
        }

        PocketWidgetUpdater.refreshAllWidgets(appCtx)

        withContext(Dispatchers.Main) {
            val totalStr = formatBudgetTemplatePaise(totalPaise)
            val msg = if (positiveRows.size == 1) {
                appCtx.getString(R.string.budget_tpl_applied_one, totalStr)
            } else {
                appCtx.getString(R.string.budget_tpl_applied_many, positiveRows.size, totalStr)
            }
            showToast(msg, ToastKind.SUCCESS)
            onSuccess()
        }
    }
}
