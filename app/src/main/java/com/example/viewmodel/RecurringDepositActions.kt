package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.example.data.CategoryEntity
import com.example.data.NoteEntity
import com.example.data.PocketDao
import com.example.data.RecurringPaymentEntity
import com.example.data.TransactionEntity
import com.example.domain.FormatUtils
import com.example.domain.InterestDepositEngine
import com.example.widget.PocketWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Modular ViewModel extension actions for Group B:
 * - Recurring Income & Interest-Bearing Deposit CRUD
 * - Auto-Post toggle and atomic monthly posting guarded by strict YYYY-MM period keys
 * - Linking, creating, and unlinking long Notes on transactions
 */

fun PocketManagerViewModel.saveRecurringIncomeOrDeposit(
    editId: Int?,
    name: String,
    kind: String,
    direction: String,
    amountPaise: Long,
    frequency: String,
    intervalCount: Int,
    nextDueDate: String,
    dueTime: String,
    alertDaysBefore: Int,
    accountId: Int?,
    categoryId: Int?,
    totalInstallments: Int?,
    note: String,
    hasInterest: Boolean,
    interestMethod: String,
    interestRateBps: Int,
    ratePeriod: String,
    autoPost: Boolean,
    toAccountId: Int? = null,
    onSaved: () -> Unit = {}
) {
    val cleanName = name.trim()
    if (cleanName.isBlank() || amountPaise <= 0L) {
        showToast(
            if (hasInterest) "Enter a deposit name and a valid principal amount"
            else "Enter a name and a valid amount",
            ToastKind.ERROR
        )
        return
    }
    val effectiveDirection = if (direction == "income") "income" else "expense"
    val effectiveHasInterest = effectiveDirection == "income" && hasInterest
    if (effectiveHasInterest && interestRateBps <= 0) {
        showToast("Enter a valid interest rate (%)", ToastKind.ERROR)
        return
    }
    val cleanDate = nextDueDate.trim().take(10).ifBlank { FormatUtils.todayStr() }
    val cleanMethod = if (interestMethod == "compound") "compound" else "simple"
    val cleanPeriod = if (ratePeriod == "monthly") "monthly" else "yearly"
    val effectiveAutoPost = effectiveDirection == "income" && autoPost

    viewModelScope.launch {
        val dao = activeDaoInternal()
        if (editId != null) {
            val existing = dao.getRecurringById(editId)
            dao.updateRecurring(
                RecurringPaymentEntity(
                    id = editId,
                    name = capitalizeLeading(cleanName),
                    kind = kind.ifBlank { if (effectiveHasInterest) "deposit" else if (effectiveDirection == "income") "income" else "subscription" },
                    amount = InterestDepositEngine.toMajorUnits(amountPaise),
                    frequency = frequency,
                    intervalCount = max(1, intervalCount),
                    startDate = existing?.startDate ?: cleanDate,
                    nextDueDate = cleanDate,
                    dueTime = dueTime.ifBlank { "09:00" },
                    alertDaysBefore = max(0, alertDaysBefore),
                    accountId = accountId,
                    categoryId = categoryId,
                    personId = existing?.personId,
                    totalInstallments = totalInstallments?.takeIf { it > 0 },
                    paidInstallments = existing?.paidInstallments ?: 0,
                    status = existing?.status ?: "active",
                    isActive = existing?.isActive ?: true,
                    note = note.trim().ifBlank { null }?.let { capitalizeLeading(it) },
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    direction = effectiveDirection,
                    hasInterest = effectiveHasInterest,
                    interestMethod = if (effectiveHasInterest) cleanMethod else "simple",
                    interestRateBps = if (effectiveHasInterest) interestRateBps else 0,
                    ratePeriod = if (effectiveHasInterest) cleanPeriod else "yearly",
                    autoPost = effectiveAutoPost,
                    lastPostedPeriodKey = existing?.lastPostedPeriodKey,
                    toAccountId = if (effectiveDirection == "expense") toAccountId else null
                )
            )
            showToast(if (effectiveDirection == "income") "Income schedule updated" else "Payment schedule updated")
        } else {
            dao.insertRecurring(
                RecurringPaymentEntity(
                    name = capitalizeLeading(cleanName),
                    kind = kind.ifBlank { if (effectiveHasInterest) "deposit" else if (effectiveDirection == "income") "income" else "subscription" },
                    amount = InterestDepositEngine.toMajorUnits(amountPaise),
                    frequency = frequency,
                    intervalCount = max(1, intervalCount),
                    startDate = cleanDate,
                    nextDueDate = cleanDate,
                    dueTime = dueTime.ifBlank { "09:00" },
                    alertDaysBefore = max(0, alertDaysBefore),
                    accountId = accountId,
                    categoryId = categoryId,
                    totalInstallments = totalInstallments?.takeIf { it > 0 },
                    status = "active",
                    isActive = true,
                    note = note.trim().ifBlank { null }?.let { capitalizeLeading(it) },
                    direction = effectiveDirection,
                    hasInterest = effectiveHasInterest,
                    interestMethod = if (effectiveHasInterest) cleanMethod else "simple",
                    interestRateBps = if (effectiveHasInterest) interestRateBps else 0,
                    ratePeriod = if (effectiveHasInterest) cleanPeriod else "yearly",
                    autoPost = effectiveAutoPost,
                    lastPostedPeriodKey = null,
                    toAccountId = if (effectiveDirection == "expense") toAccountId else null
                )
            )
            showToast(
                when {
                    effectiveHasInterest -> "Interest-bearing deposit added"
                    effectiveDirection == "income" -> "Recurring income added"
                    else -> "Recurring payment added"
                }
            )
        }
        PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
        if (effectiveAutoPost) {
            processDueAutoPostDeposits()
        }
        onSaved()
    }
}

fun PocketManagerViewModel.toggleRecurringAutoPost(id: Int, enabled: Boolean) {
    viewModelScope.launch {
        val dao = activeDaoInternal()
        val plan = dao.getRecurringById(id) ?: return@launch
        if (plan.direction != "income") return@launch
        dao.updateRecurring(
            plan.copy(
                autoPost = enabled,
                updatedAt = System.currentTimeMillis()
            )
        )
        showToast(
            if (enabled) "Auto-Post enabled for ${plan.name}"
            else "Auto-Post turned off — manual review required",
            ToastKind.INFO
        )
        if (enabled) {
            processDueAutoPostDeposits()
        }
    }
}

fun PocketManagerViewModel.postRecurringIncomeOrInterest(
    id: Int,
    overrideAmountPaise: Long? = null,
    overrideAccountId: Int? = null,
    note: String = "",
    postingDate: String = FormatUtils.todayStr(),
    silentIfAlreadyPosted: Boolean = false,
    onDone: () -> Unit = {}
) {
    viewModelScope.launch {
        val db = activeDatabaseInternal()
        val outcome = db.withTransaction {
            val dao = db.pocketDao()
            val plan = dao.getRecurringById(id) ?: return@withTransaction PostOutcome.NOT_FOUND
            if (plan.direction != "income") return@withTransaction PostOutcome.NOT_INCOME

            val preview = InterestDepositEngine.previewPosting(plan, postingDate)
            if (preview.alreadyPostedForPeriod) {
                return@withTransaction PostOutcome.ALREADY_POSTED(preview.periodKey)
            }

            val resolvedAccountId = overrideAccountId
                ?: plan.accountId
                ?: dao.getAccountsList().firstOrNull { !it.isArchived }?.id
                ?: return@withTransaction PostOutcome.NO_ACCOUNT

            val postPaise = overrideAmountPaise?.takeIf { it > 0L } ?: preview.postingAmountPaise
            if (postPaise <= 0L) return@withTransaction PostOutcome.INVALID_AMOUNT

            val allCats = dao.getCategoriesList()
            val validPlanCategoryId = plan.categoryId?.takeIf { cid -> allCats.any { it.id == cid } }
            val resolvedCategoryId = if (preview.isInterest) {
                validPlanCategoryId ?: ensureInterestEarnedCategoryId(dao)
            } else {
                validPlanCategoryId
            }

            val txNote = note.trim().ifBlank {
                if (preview.isInterest) {
                    val rateLabel = InterestDepositEngine.formatRateBadge(plan)
                    "${plan.name} · Interest Earned ($rateLabel)"
                } else {
                    "${plan.name} (Recurring Income)"
                }
            }

            dao.insertTransaction(
                TransactionEntity(
                    type = "income",
                    amount = InterestDepositEngine.toMajorUnits(postPaise),
                    accountId = resolvedAccountId,
                    categoryId = resolvedCategoryId,
                    personId = plan.personId,
                    recurringPaymentId = plan.id,
                    party = plan.name,
                    note = txNote,
                    date = postingDate.take(10)
                )
            )

            val newPrincipalPaise = if (preview.isCompound) {
                preview.principalPaise + postPaise
            } else {
                preview.principalPaise
            }
            val nextPaid = plan.paidInstallments + 1
            val complete = plan.totalInstallments != null && nextPaid >= plan.totalInstallments
            val nextDue = FormatUtils.advanceDate(plan.nextDueDate, plan.frequency, plan.intervalCount)

            dao.updateRecurringPayment(
                plan.copy(
                    amount = InterestDepositEngine.toMajorUnits(newPrincipalPaise),
                    paidInstallments = nextPaid,
                    nextDueDate = nextDue,
                    status = if (complete) "completed" else "active",
                    isActive = !complete,
                    lastPostedPeriodKey = preview.periodKey,
                    updatedAt = System.currentTimeMillis()
                )
            )
            PostOutcome.POSTED(
                name = plan.name,
                postedPaise = postPaise,
                isInterest = preview.isInterest,
                isCompound = preview.isCompound,
                newPrincipalPaise = newPrincipalPaise
            )
        }

        when (outcome) {
            is PostOutcome.POSTED -> {
                PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
                val amtLabel = InterestDepositEngine.formatPaise(outcome.postedPaise)
                val msg = when {
                    outcome.isCompound -> "Interest $amtLabel posted — principal updated to ${InterestDepositEngine.formatPaise(outcome.newPrincipalPaise)}"
                    outcome.isInterest -> "Interest $amtLabel posted to Interest Earned"
                    else -> "Recurring income $amtLabel posted"
                }
                showToast(msg)
            }
            is PostOutcome.ALREADY_POSTED -> {
                if (!silentIfAlreadyPosted) {
                    showToast("Already posted for ${outcome.periodKey} — skipped duplicate", ToastKind.INFO)
                }
            }
            PostOutcome.NO_ACCOUNT -> showToast("Choose a destination account first", ToastKind.ERROR)
            PostOutcome.INVALID_AMOUNT -> showToast("Calculated amount must be greater than zero", ToastKind.ERROR)
            else -> Unit
        }
        onDone()
    }
}

/**
 * Automatically posts any due recurring income / interest deposits whose Auto-Post switch is ON.
 * Strictly guarded by lastPostedPeriodKey (YYYY-MM) inside a Room transaction so duplicates
 * can never happen even across app restarts or workspace switches.
 */
fun PocketManagerViewModel.processDueAutoPostDeposits(today: String = FormatUtils.todayStr()) {
    viewModelScope.launch(Dispatchers.IO) {
        val db = activeDatabaseInternal()
        val postedSummary = db.withTransaction {
            val dao = db.pocketDao()
            val plans = dao.getRecurringPaymentsList()
            val duePlans = plans.filter { InterestDepositEngine.isDueForAutoPost(it, today) }
            if (duePlans.isEmpty()) return@withTransaction emptyList<Pair<String, Long>>()

            val fallbackAccountId = dao.getAccountsList().firstOrNull { !it.isArchived }?.id
            val allCats = dao.getCategoriesList()
            val interestCatId = if (duePlans.any { it.hasInterest }) {
                ensureInterestEarnedCategoryId(dao)
            } else null

            val results = mutableListOf<Pair<String, Long>>()
            for (plan in duePlans) {
                val targetAccountId = plan.accountId ?: fallbackAccountId ?: continue
                val preview = InterestDepositEngine.previewPosting(plan, today)
                if (!preview.shouldPost) continue

                val validPlanCategoryId = plan.categoryId?.takeIf { cid -> allCats.any { it.id == cid } }
                val txCategoryId = if (preview.isInterest) {
                    validPlanCategoryId ?: interestCatId
                } else {
                    validPlanCategoryId
                }
                val txNote = if (preview.isInterest) {
                    "${plan.name} · Auto-posted Interest (${InterestDepositEngine.formatRateBadge(plan)})"
                } else {
                    "${plan.name} · Auto-posted Income"
                }

                dao.insertTransaction(
                    TransactionEntity(
                        type = "income",
                        amount = InterestDepositEngine.toMajorUnits(preview.postingAmountPaise),
                        accountId = targetAccountId,
                        categoryId = txCategoryId,
                        personId = plan.personId,
                        recurringPaymentId = plan.id,
                        party = plan.name,
                        note = txNote,
                        date = today.take(10)
                    )
                )

                val nextPaid = plan.paidInstallments + 1
                val complete = plan.totalInstallments != null && nextPaid >= plan.totalInstallments
                val nextDue = FormatUtils.advanceDate(plan.nextDueDate, plan.frequency, plan.intervalCount)

                dao.updateRecurringPayment(
                    plan.copy(
                        amount = InterestDepositEngine.toMajorUnits(preview.newPrincipalPaise),
                        paidInstallments = nextPaid,
                        nextDueDate = nextDue,
                        status = if (complete) "completed" else "active",
                        isActive = !complete,
                        lastPostedPeriodKey = preview.periodKey,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                results.add(plan.name to preview.postingAmountPaise)
            }
            results
        }

        if (postedSummary.isNotEmpty()) {
            PocketWidgetUpdater.refreshAllWidgets(appContextInternal())
            val totalPaise = postedSummary.sumOf { it.second }
            val msg = if (postedSummary.size == 1) {
                "Auto-posted ${postedSummary.first().first}: +${InterestDepositEngine.formatPaise(totalPaise)}"
            } else {
                "Auto-posted ${postedSummary.size} deposits: +${InterestDepositEngine.formatPaise(totalPaise)}"
            }
            showToast(msg, ToastKind.SUCCESS)
        }
    }
}

/** Links or unlinks an existing NoteEntity to a transaction and refreshes the open detail sheet. */
fun PocketManagerViewModel.linkNoteToTransaction(
    txId: Int,
    noteId: Int?,
    onDone: () -> Unit = {}
) {
    viewModelScope.launch {
        val dao = activeDaoInternal()
        dao.updateTransactionLinkedNoteId(txId, noteId)
        refreshSelectedDetailTxNoteLink(txId, noteId)
        showToast(if (noteId != null) "Note linked to transaction" else "Note unlinked")
        onDone()
    }
}

/** Creates a brand-new NoteEntity in the Notes module and returns its generated ID. */
fun PocketManagerViewModel.createNoteAndReturnId(
    title: String,
    content: String,
    tagsCsv: String = "",
    onCreated: (Int) -> Unit
) {
    val cleanTitle = title.trim().ifBlank { "Transaction note" }
    val cleanTags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20).joinToString(",")
    viewModelScope.launch {
        val dao = activeDaoInternal()
        val newId = dao.insertNote(
            NoteEntity(
                title = capitalizeLeading(cleanTitle),
                content = content.trim(),
                tagsCsv = cleanTags,
                color = "#102620"
            )
        ).toInt()
        showToast("Note created")
        onCreated(newId)
    }
}

/** Creates a new NoteEntity and links it atomically to the given transaction. */
fun PocketManagerViewModel.createAndLinkNoteToTransaction(
    txId: Int,
    title: String,
    content: String,
    tagsCsv: String = "",
    onDone: (Int) -> Unit = {}
) {
    val cleanTitle = title.trim().ifBlank { "Transaction note" }
    val cleanTags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(20).joinToString(",")
    viewModelScope.launch {
        val db = activeDatabaseInternal()
        val newId = db.withTransaction {
            val dao = db.pocketDao()
            val id = dao.insertNote(
                NoteEntity(
                    title = capitalizeLeading(cleanTitle),
                    content = content.trim(),
                    tagsCsv = cleanTags,
                    color = "#102620"
                )
            ).toInt()
            dao.updateTransactionLinkedNoteId(txId, id)
            id
        }
        refreshSelectedDetailTxNoteLink(txId, newId)
        showToast("Note created & linked")
        onDone(newId)
    }
}

private suspend fun ensureInterestEarnedCategoryId(dao: PocketDao): Int? {
    val cats = dao.getCategoriesList()
    val incomeCats = cats.filter { it.kind == "income" }
    val exact = incomeCats.firstOrNull {
        it.name.trim().equals("Interest Earned", ignoreCase = true) ||
            it.name.trim().equals("Interest & Dividends", ignoreCase = true)
    }
    if (exact != null) return exact.id
    val otherIncomeParent = incomeCats.firstOrNull {
        it.parentId == null && it.name.trim().equals("Other Income", ignoreCase = true)
    }
    return dao.insertCategory(
        CategoryEntity(
            name = "Interest Earned",
            kind = "income",
            parentId = otherIncomeParent?.id,
            color = "#2f9e7d",
            icon = "coins",
            sortOrder = (cats.maxOfOrNull { it.sortOrder } ?: 0) + 1
        )
    ).toInt()
}

private fun capitalizeLeading(s: String): String {
    val t = s.trim()
    return if (t.isEmpty()) t else t.replaceFirstChar { it.titlecase() }
}

private sealed class PostOutcome {
    data object NOT_FOUND : PostOutcome()
    data object NOT_INCOME : PostOutcome()
    data object NO_ACCOUNT : PostOutcome()
    data object INVALID_AMOUNT : PostOutcome()
    data class ALREADY_POSTED(val periodKey: String) : PostOutcome()
    data class POSTED(
        val name: String,
        val postedPaise: Long,
        val isInterest: Boolean,
        val isCompound: Boolean,
        val newPrincipalPaise: Long
    ) : PostOutcome()
}
