package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.R
import com.example.data.InvestmentEntity
import com.example.data.InvestmentValuationEntity
import com.example.data.PocketDatabase
import com.example.data.TransactionEntity
import com.example.domain.FormatUtils
import com.example.domain.InvestmentEngine
import com.example.domain.InvestmentSummary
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

/**
 * Observes all investments paired with their chronological valuation checkpoints
 * and exact Long minor-unit P&L summaries for the active workspace.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun PocketManagerViewModel.observeInvestmentsWithValuations(): Flow<List<InvestmentSummary>> {
    val appCtx = appContextInternal()
    return activeProfileFlowInternal()
        .map { it.dbName }
        .distinctUntilChanged()
        .flatMapLatest { dbName ->
            val tplDao = PocketDatabase.getDatabase(appCtx, dbName).templateAndInvestmentDao()
            combine(
                tplDao.observeInvestments(),
                tplDao.observeAllInvestmentValuations()
            ) { investments, allValuations ->
                val grouped = allValuations.groupBy { it.investmentId }
                investments.map { inv ->
                    InvestmentEngine.buildSummary(inv, grouped[inv.id].orEmpty())
                }
            }
        }
}

/**
 * Atomically creates or updates an investment holding.
 * When creating with a positive invested/market value, logs an initial valuation checkpoint
 * so Insights and deltas work immediately.
 */
fun PocketManagerViewModel.saveInvestment(
    editing: InvestmentEntity?,
    name: String,
    assetType: String,
    linkedAccountId: Int?,
    recurringPaymentId: Int?,
    investedPaise: Long,
    currentValuePaise: Long,
    unitsMilli: Long,
    note: String?,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    val cleanName = name.trim()
    if (cleanName.isEmpty()) {
        showToast(appCtx.getString(R.string.inv_err_name_required), ToastKind.ERROR)
        return
    }
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val resolvedValue = if (editing == null && currentValuePaise == 0L && investedPaise > 0L) {
        investedPaise
    } else currentValuePaise
    val now = System.currentTimeMillis()
    val today = FormatUtils.todayStr()
    val profile = activeProfileSnapshotInternal()
    val isUpdate = editing != null && editing.id > 0

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()

        db.withTransaction {
            if (isUpdate) {
                tplDao.updateInvestment(
                    editing!!.copy(
                        name = cleanName,
                        assetType = assetType,
                        linkedAccountId = linkedAccountId,
                        recurringPaymentId = recurringPaymentId,
                        unitsMilli = unitsMilli,
                        investedPaise = investedPaise,
                        currentValuePaise = resolvedValue,
                        note = cleanNote,
                        updatedAt = now
                    )
                )
            } else {
                val newId = tplDao.insertInvestment(
                    InvestmentEntity(
                        name = cleanName,
                        assetType = assetType,
                        linkedAccountId = linkedAccountId,
                        recurringPaymentId = recurringPaymentId,
                        unitsMilli = unitsMilli,
                        investedPaise = investedPaise,
                        currentValuePaise = resolvedValue,
                        lastValuationDate = if (resolvedValue > 0L || investedPaise > 0L) today else null,
                        status = "active",
                        note = cleanNote,
                        createdAt = now,
                        updatedAt = now
                    )
                ).toInt()
                if (resolvedValue > 0L || investedPaise > 0L) {
                    tplDao.insertInvestmentValuation(
                        InvestmentValuationEntity(
                            investmentId = newId,
                            date = today,
                            valuePaise = resolvedValue,
                            investedPaise = investedPaise,
                            note = cleanNote,
                            createdAt = now
                        )
                    )
                }
            }
        }

        withContext(Dispatchers.Main) {
            val msgRes = if (isUpdate) R.string.inv_updated_toast else R.string.inv_saved_toast
            showToast(appCtx.getString(msgRes, cleanName), ToastKind.SUCCESS)
            onSuccess()
        }
    }
}

/**
 * Deletes an investment and its valuation checkpoints atomically, emitting a global UNDO snapshot.
 */
fun PocketManagerViewModel.deleteInvestmentWithUndo(summary: InvestmentSummary) {
    val appCtx = appContextInternal()
    val profile = activeProfileSnapshotInternal()
    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val capturedVals = db.withTransaction {
            val existingVals = tplDao.getValuationsByInvestment(summary.investment.id)
            tplDao.deleteValuationsByInvestment(summary.investment.id)
            tplDao.deleteInvestment(summary.investment.id)
            existingVals
        }
        withContext(Dispatchers.Main) {
            emitPendingUndoEventInternal(
                PendingUndoEvent(
                    message = appCtx.getString(R.string.inv_deleted_toast, summary.investment.name),
                    snapshot = UndoableDeleteSnapshot.Investment(
                        dbName = profile.dbName,
                        label = summary.investment.name,
                        investment = summary.investment,
                        valuations = capturedVals
                    )
                )
            )
        }
    }
}

/**
 * Logs a dated market valuation checkpoint atomically and updates the investment's
 * current value & lastValuationDate.
 */
fun PocketManagerViewModel.logInvestmentValuation(
    investment: InvestmentEntity,
    date: String,
    marketValuePaise: Long,
    note: String?,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    if (marketValuePaise < 0L) {
        showToast(appCtx.getString(R.string.inv_err_invalid_amount), ToastKind.ERROR)
        return
    }
    val cleanDate = date.trim().take(10)
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val now = System.currentTimeMillis()
    val profile = activeProfileSnapshotInternal()

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()

        db.withTransaction {
            val latest = tplDao.getInvestmentById(investment.id) ?: investment
            tplDao.insertInvestmentValuation(
                InvestmentValuationEntity(
                    investmentId = latest.id,
                    date = cleanDate,
                    valuePaise = marketValuePaise,
                    investedPaise = latest.investedPaise,
                    note = cleanNote,
                    createdAt = now
                )
            )
            val nextLastDate = if (latest.lastValuationDate == null || cleanDate >= latest.lastValuationDate) {
                cleanDate
            } else {
                latest.lastValuationDate
            }
            val nextCurrent = if (latest.lastValuationDate == null || cleanDate >= latest.lastValuationDate) {
                marketValuePaise
            } else {
                latest.currentValuePaise
            }
            tplDao.updateInvestment(
                latest.copy(
                    currentValuePaise = nextCurrent,
                    lastValuationDate = nextLastDate,
                    updatedAt = now
                )
            )
        }

        withContext(Dispatchers.Main) {
            showToast(
                appCtx.getString(
                    R.string.inv_valuation_saved_toast,
                    investment.name,
                    InvestmentEngine.formatPaise(marketValuePaise)
                ),
                ToastKind.SUCCESS
            )
            onSuccess()
        }
    }
}

/**
 * Adds a contribution/lump-sum or records a withdrawal on an investment.
 * When [accountId] is provided, logs a matching `transfer` transaction (NEVER double-counted as an expense).
 */
fun PocketManagerViewModel.adjustInvestmentCashFlow(
    investment: InvestmentEntity,
    isWithdraw: Boolean,
    amountPaise: Long,
    accountId: Int?,
    date: String,
    note: String?,
    onSuccess: () -> Unit = {}
) {
    val appCtx = appContextInternal()
    if (amountPaise <= 0L) {
        showToast(appCtx.getString(R.string.inv_err_positive_amount), ToastKind.ERROR)
        return
    }
    val cleanDate = date.trim().take(10)
    val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
    val now = System.currentTimeMillis()
    val profile = activeProfileSnapshotInternal()

    viewModelScope.launch(Dispatchers.IO) {
        val db = PocketDatabase.getDatabase(appCtx, profile.dbName)
        val tplDao = db.templateAndInvestmentDao()
        val pocketDao = db.pocketDao()

        db.withTransaction {
            val latest = tplDao.getInvestmentById(investment.id) ?: investment
            val newInvested = if (isWithdraw) {
                (latest.investedPaise - amountPaise).coerceAtLeast(0L)
            } else {
                latest.investedPaise + amountPaise
            }
            val newValue = if (isWithdraw) {
                (latest.currentValuePaise - amountPaise).coerceAtLeast(0L)
            } else {
                latest.currentValuePaise + amountPaise
            }

            tplDao.updateInvestment(
                latest.copy(
                    investedPaise = newInvested,
                    currentValuePaise = newValue,
                    lastValuationDate = cleanDate,
                    updatedAt = now
                )
            )
            tplDao.insertInvestmentValuation(
                InvestmentValuationEntity(
                    investmentId = latest.id,
                    date = cleanDate,
                    valuePaise = newValue,
                    investedPaise = newInvested,
                    note = cleanNote ?: if (isWithdraw) "Withdrawal" else "Contribution",
                    createdAt = now
                )
            )

            if (accountId != null) {
                val tx = if (isWithdraw) {
                    // Transfer back into bank account without counting as income or expense
                    TransactionEntity(
                        type = "transfer",
                        amount = InvestmentEngine.paiseToExactDouble(amountPaise),
                        accountId = -1,
                        toAccountId = accountId,
                        party = latest.name,
                        note = cleanNote ?: "${latest.name} withdrawal",
                        date = cleanDate,
                        createdAt = now
                    )
                } else {
                    // Transfer out of bank account into investment without counting as expense
                    TransactionEntity(
                        type = "transfer",
                        amount = InvestmentEngine.paiseToExactDouble(amountPaise),
                        accountId = accountId,
                        toAccountId = null,
                        party = latest.name,
                        note = cleanNote ?: "${latest.name} contribution",
                        date = cleanDate,
                        createdAt = now
                    )
                }
                pocketDao.insertTransaction(tx)
            }
        }

        PocketWidgetUpdater.refreshAllWidgets(appCtx)

        withContext(Dispatchers.Main) {
            val formatted = InvestmentEngine.formatPaise(amountPaise)
            val msg = if (isWithdraw) {
                appCtx.getString(R.string.inv_withdrawn_toast, formatted, investment.name)
            } else {
                appCtx.getString(R.string.inv_added_toast, formatted, investment.name)
            }
            showToast(msg, ToastKind.SUCCESS)
            onSuccess()
        }
    }
}
