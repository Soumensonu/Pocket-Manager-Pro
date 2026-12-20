package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.R
import com.example.data.ExpenseTemplateEntity
import com.example.data.ExpenseTemplateItemEntity
import com.example.data.PocketDatabase
import com.example.data.TransactionEntity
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
 * Combined read model pairing a saved [ExpenseTemplateEntity] header with its sorted line items.
 */
data class ExpenseTemplateWithItems(
    val template: ExpenseTemplateEntity,
    val items: List<ExpenseTemplateItemEntity>
) {
    val itemCount: Int get() = items.size
    val totalPaise: Long get() = items.sumOf { it.amountPaise }
}

/**
 * Editable line item payload passed from the Add/Edit Expense Template modal.
 */
data class ExpenseTemplateItemInput(
    val label: String,
    val amountPaise: Long,
    val categoryId: Int? = null,
    val personId: Int? = null,
    val beneficiaryMemberId: Int? = null,
    val note: String? = null
)

/**
 * Checked line item payload passed when applying a template from the quick picker sheet.
 */
data class ExpenseTemplateApplyItem(
    val label: String,
    val amountPaise: Long,
    val categoryId: Int? = null,
    val personId: Int? = null,
    val beneficiaryMemberId: Int? = null,
    val note: String? = null
)

/**
 * Decimal-safe parser converting user input (e.g. "45", "12.5", "12.50") into exact Long minor units (paise).
 * Returns null if the string cannot be parsed as a non-negative amount with at most 2 decimals.
 */
fun parseExpenseTemplateAmountPaise(raw: String): Long? {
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
 * Formats exact Long minor units (paise) into a clean editable text input without leading zero for 0.
 */
fun formatPaiseForInput(paise: Long): String {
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
 * Converts exact Long minor units (paise) to the exact 2-decimal Double representation stored in [TransactionEntity].
 */
fun paiseToExactTransactionDouble(paise: Long): Double {
    return BigDecimal.valueOf(paise, 2).toDouble()
}

/**
 * Formats exact Long minor units (paise) using the app's currency-aware integer formatter.
 */
fun formatTemplatePaise(paise: Long): String {
    return MemberExpenseReportEngine.formatMinorUnits(paise)
}

/**
 * Observes all saved expense templates paired with their sorted line items for the active workspace.
 * Automatically re-subscribes when the user switches workspace profiles.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun PocketManagerViewModel.observeExpenseTemplatesWithItems(): Flow<List<ExpenseTemplateWithItems>> {
    val appCtx = appContextInternal()
    return activeProfileFlowInternal()
        .map { it.dbName }
        .distinctUntilChanged()
        .flatMapLatest { dbName ->
            val tplDao = PocketDatabase.getDatabase(appCtx, dbName).templateAndInvestmentDao()
            combine(
                tplDao.observeExpenseTemplates(),
                tplDao.observeAllExpenseTemplateItems()
            ) { templates, allItems ->
                val grouped = allItems.groupBy { it.templateId }
                templates.map { template ->
                    ExpenseTemplateWithItems(
                        template = template,
                        items = grouped[template.id].orEmpty()
                            .sortedWith(compareBy<ExpenseTemplateItemEntity> { it.sortOrder }.thenBy { it.id })
                    )
                }
            }
        }
}

/**
 * Atomically creates or updates an expense template header and replaces its sorted line items.
 */
fun PocketManagerViewModel.saveExpenseTemplate(
    editingTemplateId: Int?,
    name: String,
    iconKey: String,
    defaultAccountId: Int?,
    note: String?,
    items: List<ExpenseTemplateItemInput>,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanName = name.trim()
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val cleanItems = items.map {
        it.copy(
            label = it.label.trim(),
            note = it.note?.trim()?.takeIf { n -> n.isNotEmpty() }
        )
    }

    when {
        cleanName.isEmpty() -> {
            showToast(appCtx.getString(R.string.expense_tpl_err_name_required), ToastKind.ERROR)
            return
        }
        cleanItems.isEmpty() -> {
            showToast(appCtx.getString(R.string.expense_tpl_err_items_empty), ToastKind.ERROR)
            return
        }
        cleanItems.any { it.label.isEmpty() } -> {
            showToast(appCtx.getString(R.string.expense_tpl_err_item_label), ToastKind.ERROR)
            return
        }
        cleanItems.any { it.amountPaise <= 0L } -> {
            showToast(appCtx.getString(R.string.expense_tpl_err_item_amount), ToastKind.ERROR)
            return
        }
    }

    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val isUpdate = editingTemplateId != null && editingTemplateId > 0

        db.withTransaction {
            val targetId = if (isUpdate) {
                val existing = tplDao.getExpenseTemplateById(editingTemplateId!!)
                val updated = ExpenseTemplateEntity(
                    id = editingTemplateId,
                    name = cleanName,
                    iconKey = iconKey,
                    defaultAccountId = defaultAccountId,
                    note = cleanNote,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
                tplDao.updateExpenseTemplate(updated)
                tplDao.deleteExpenseItemsByTemplate(editingTemplateId)
                editingTemplateId
            } else {
                tplDao.insertExpenseTemplate(
                    ExpenseTemplateEntity(
                        name = cleanName,
                        iconKey = iconKey,
                        defaultAccountId = defaultAccountId,
                        note = cleanNote,
                        createdAt = System.currentTimeMillis()
                    )
                ).toInt()
            }

            val entities = cleanItems.mapIndexed { idx, draft ->
                ExpenseTemplateItemEntity(
                    templateId = targetId,
                    categoryId = draft.categoryId,
                    label = draft.label,
                    amountPaise = draft.amountPaise,
                    personId = draft.personId,
                    beneficiaryMemberId = draft.beneficiaryMemberId,
                    note = draft.note,
                    sortOrder = idx
                )
            }
            tplDao.insertExpenseTemplateItems(entities)
        }

        withContext(Dispatchers.Main) {
            val msgRes = if (isUpdate) R.string.expense_tpl_updated_toast else R.string.expense_tpl_saved_toast
            showToast(appCtx.getString(msgRes, cleanName), ToastKind.SUCCESS)
            onSuccess()
        }
    }
}

/**
 * Deletes an expense template and its line items atomically, emitting a global UNDO snapshot
 * so the user can restore the full bundle from the snackbar.
 */
fun PocketManagerViewModel.deleteExpenseTemplateWithUndo(bundle: ExpenseTemplateWithItems) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val capturedItems = db.withTransaction {
            val existingItems = tplDao.getExpenseItemsByTemplate(bundle.template.id)
            tplDao.deleteExpenseItemsByTemplate(bundle.template.id)
            tplDao.deleteExpenseTemplate(bundle.template.id)
            existingItems
        }

        withContext(Dispatchers.Main) {
            emitPendingUndoEventInternal(
                PendingUndoEvent(
                    message = appCtx.getString(R.string.expense_tpl_deleted_toast, bundle.template.name),
                    snapshot = UndoableDeleteSnapshot.ExpenseTemplate(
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
 * Applies a template by inserting every checked item as an `expense` [TransactionEntity]
 * inside a single atomic [PocketDatabase.withTransaction] block.
 */
fun PocketManagerViewModel.applyExpenseTemplate(
    templateName: String,
    accountId: Int,
    date: String,
    checkedItems: List<ExpenseTemplateApplyItem>,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    if (checkedItems.isEmpty()) {
        showToast(appCtx.getString(R.string.expense_tpl_apply_no_checked), ToastKind.WARN)
        return
    }
    if (checkedItems.any { it.amountPaise <= 0L }) {
        showToast(appCtx.getString(R.string.expense_tpl_apply_invalid_amount), ToastKind.ERROR)
        return
    }

    val profile = activeProfileSnapshotInternal()
    val cleanDate = date.trim()
    val totalPaise = checkedItems.sumOf { it.amountPaise }
    val baseTimestamp = System.currentTimeMillis()

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val pocketDao = db.pocketDao()

        db.withTransaction {
            val txEntities = checkedItems.mapIndexed { idx, item ->
                val cleanNote = item.note?.trim()?.takeIf { it.isNotEmpty() }
                    ?: templateName
                TransactionEntity(
                    type = "expense",
                    amount = paiseToExactTransactionDouble(item.amountPaise),
                    accountId = accountId,
                    toAccountId = null,
                    categoryId = item.categoryId,
                    personId = item.personId,
                    party = item.label.trim().ifEmpty { templateName },
                    note = cleanNote,
                    date = cleanDate,
                    createdAt = baseTimestamp + idx,
                    beneficiaryMemberId = item.beneficiaryMemberId
                )
            }
            pocketDao.insertTransactions(txEntities)
        }

        PocketWidgetUpdater.refreshAllWidgets(appCtx)

        withContext(Dispatchers.Main) {
            val formattedTotal = formatTemplatePaise(totalPaise)
            val toastText = if (checkedItems.size == 1) {
                appCtx.getString(R.string.expense_tpl_apply_success_one, formattedTotal, templateName)
            } else {
                appCtx.getString(
                    R.string.expense_tpl_apply_success_many,
                    checkedItems.size,
                    formattedTotal,
                    templateName
                )
            }
            showToast(toastText, ToastKind.SUCCESS)
            onSuccess()
        }
    }
}
