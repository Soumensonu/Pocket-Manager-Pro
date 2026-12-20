package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.R
import com.example.data.BudgetEntity
import com.example.data.BudgetTemplateEntity
import com.example.data.BudgetTemplateItemEntity
import com.example.data.PocketDatabase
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

private const val EXCLUDED_DEFAULT_CATEGORY_NAME = "Personal Expenses"

/**
 * Combined read model pairing a saved [BudgetTemplateEntity] header with its sorted main-category items.
 */
data class BudgetTemplateWithItems(
    val template: BudgetTemplateEntity,
    val items: List<BudgetTemplateItemEntity>
) {
    val categoryCount: Int get() = items.size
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
 * Seeds exactly 1 default monthly budget template if `budget_templates` is currently empty,
 * matching the 8 requested main expense categories by name and explicitly excluding "Personal Expenses".
 */
fun PocketManagerViewModel.ensureDefaultBudgetTemplate() {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val pocketDao = db.pocketDao()

        db.withTransaction {
            if (tplDao.getBudgetTemplatesList().isNotEmpty()) return@withTransaction

            val mainExpenseCats = pocketDao.getCategoriesList().filter {
                it.kind.equals("expense", ignoreCase = true) &&
                    it.parentId == null &&
                    !it.name.trim().equals(EXCLUDED_DEFAULT_CATEGORY_NAME, ignoreCase = true)
            }
            val matchedCats = DEFAULT_BUDGET_TEMPLATE_CATEGORY_NAMES.mapNotNull { targetName ->
                mainExpenseCats.find { it.name.trim().equals(targetName, ignoreCase = true) }
            }
            if (matchedCats.isEmpty()) return@withTransaction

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

            val items = matchedCats.mapIndexed { idx, cat ->
                BudgetTemplateItemEntity(
                    templateId = templateId,
                    categoryId = cat.id,
                    defaultAmountPaise = 0L,
                    sortOrder = idx
                )
            }
            tplDao.insertBudgetTemplateItems(items)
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
                val updated = editingTemplate!!.copy(
                    name = cleanName,
                    iconKey = iconKey,
                    period = period
                )
                tplDao.updateBudgetTemplate(updated)
                tplDao.deleteBudgetItemsByTemplate(editingTemplate.id)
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

        withContext(Dispatchers.Main) {
            val msgRes = if (isUpdate) R.string.budget_tpl_updated_toast else R.string.budget_tpl_saved_toast
            showToast(appCtx.getString(msgRes, cleanName), ToastKind.SUCCESS)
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
