package com.example.domain.aiimport

import com.example.data.BudgetEntity
import com.example.data.DebtEntity
import com.example.data.ReminderEntity
import com.example.data.TransactionEntity
import com.example.domain.FinanceEngine
import java.util.Locale

object AiImportDuplicateDetector {

    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")
    }

    private data class TxFingerprint(
        val type: String,
        val amountPaise: Long,
        val date: String,
        val normParty: String,
        val normNote: String,
        val accountId: Int?
    ) {
        fun matches(other: TxFingerprint): Boolean {
            if (type != other.type || amountPaise != other.amountPaise || date != other.date) {
                return false
            }
            return when {
                normParty.isNotEmpty() && other.normParty.isNotEmpty() -> normParty == other.normParty
                normParty.isEmpty() && other.normParty.isEmpty() &&
                    normNote.isNotEmpty() && other.normNote.isNotEmpty() -> normNote == other.normNote
                normParty.isEmpty() && other.normParty.isEmpty() &&
                    normNote.isEmpty() && other.normNote.isEmpty() ->
                    accountId != null && other.accountId != null && accountId == other.accountId
                else -> false
            }
        }
    }

    private data class ReminderFingerprint(
        val normTitle: String,
        val remindAt: String,
        val recurrence: String
    )

    private data class BudgetPlanFingerprint(
        val normName: String,
        val period: String,
        val startDate: String,
        val endDate: String
    )

    private data class SingleBudgetFingerprint(
        val period: String,
        val startDate: String,
        val endDate: String,
        val categoryId: Int,
        val amountPaise: Long
    )

    private data class DebtFingerprint(
        val normParty: String,
        val kind: String,
        val amountPaise: Long,
        val dueDate: String,
        val normReason: String
    ) {
        fun matches(other: DebtFingerprint): Boolean {
            if (normParty != other.normParty || kind != other.kind || amountPaise != other.amountPaise) {
                return false
            }
            val dueMatch = dueDate.isNotEmpty() && other.dueDate.isNotEmpty() && dueDate == other.dueDate
            val reasonMatch = normReason.isNotEmpty() && other.normReason.isNotEmpty() && normReason == other.normReason
            return dueMatch || reasonMatch
        }
    }

    fun flagTransactionDuplicates(
        candidates: List<ParsedImportTransaction>,
        existingTransactions: List<TransactionEntity>
    ): List<ParsedImportTransaction> {
        if (candidates.isEmpty()) return candidates

        val existingFps = existingTransactions.map { tx ->
            TxFingerprint(
                type = tx.type.trim().lowercase(Locale.ROOT),
                amountPaise = FinanceEngine.toPaise(tx.amount),
                date = tx.date.trim(),
                normParty = normalizeText(tx.party),
                normNote = normalizeText(tx.note),
                accountId = tx.accountId
            )
        }
        val seenInBatch = mutableListOf<TxFingerprint>()

        return candidates.map { item ->
            val fp = TxFingerprint(
                type = item.type,
                amountPaise = item.amountPaise,
                date = item.date,
                normParty = normalizeText(item.party),
                normNote = normalizeText(item.note),
                accountId = item.resolvedAccountId
            )
            val matchExisting = existingFps.any { it.matches(fp) }
            val matchBatch = !matchExisting && seenInBatch.any { it.matches(fp) }
            seenInBatch.add(fp)

            when {
                matchExisting -> item.copy(
                    isLikelyDuplicate = true,
                    duplicateReasonKey = AiImportReasonKey.DUPLICATE_EXISTING
                )
                matchBatch -> item.copy(
                    isLikelyDuplicate = true,
                    duplicateReasonKey = AiImportReasonKey.DUPLICATE_IN_BATCH
                )
                else -> item
            }
        }
    }

    fun flagReminderDuplicates(
        candidates: List<ParsedImportReminder>,
        existingReminders: List<ReminderEntity>
    ): List<ParsedImportReminder> {
        if (candidates.isEmpty()) return candidates

        val existingSet = existingReminders.map { r ->
            ReminderFingerprint(
                normTitle = normalizeText(r.title),
                remindAt = r.remindAt.trim(),
                recurrence = r.recurrence.trim().lowercase(Locale.ROOT)
            )
        }.toSet()
        val seenInBatch = mutableSetOf<ReminderFingerprint>()

        return candidates.map { item ->
            val fp = ReminderFingerprint(
                normTitle = normalizeText(item.title),
                remindAt = item.remindAt.trim(),
                recurrence = item.recurrence.trim().lowercase(Locale.ROOT)
            )
            val isDup = fp in existingSet || fp in seenInBatch
            seenInBatch.add(fp)
            if (isDup) item.copy(isLikelyDuplicate = true) else item
        }
    }

    fun flagBudgetPlanDuplicates(
        candidates: List<ParsedImportBudgetPlan>,
        existingBudgets: List<BudgetEntity>
    ): List<ParsedImportBudgetPlan> {
        if (candidates.isEmpty()) return candidates

        val existingPlanFps = existingBudgets.map { b ->
            BudgetPlanFingerprint(
                normName = normalizeText(b.name),
                period = b.period.trim().lowercase(Locale.ROOT),
                startDate = b.startDate.trim(),
                endDate = b.endDate.trim()
            )
        }.toSet()

        val existingSingleFps = existingBudgets.mapNotNull { b ->
            val cid = b.categoryId ?: return@mapNotNull null
            SingleBudgetFingerprint(
                period = b.period.trim().lowercase(Locale.ROOT),
                startDate = b.startDate.trim(),
                endDate = b.endDate.trim(),
                categoryId = cid,
                amountPaise = FinanceEngine.toPaise(b.amount)
            )
        }.toSet()

        val seenPlansInBatch = mutableSetOf<BudgetPlanFingerprint>()
        val seenSinglesInBatch = mutableSetOf<SingleBudgetFingerprint>()

        return candidates.map { plan ->
            val planFp = BudgetPlanFingerprint(
                normName = normalizeText(plan.name),
                period = plan.period.trim().lowercase(Locale.ROOT),
                startDate = plan.startDate.trim(),
                endDate = plan.endDate.trim()
            )
            val singleCat = plan.categories.singleOrNull()
            val singleFp = if (singleCat?.resolvedCategoryId != null) {
                SingleBudgetFingerprint(
                    period = plan.period.trim().lowercase(Locale.ROOT),
                    startDate = plan.startDate.trim(),
                    endDate = plan.endDate.trim(),
                    categoryId = singleCat.resolvedCategoryId,
                    amountPaise = singleCat.amountPaise
                )
            } else null

            val dupExisting = planFp in existingPlanFps || (singleFp != null && singleFp in existingSingleFps)
            val dupBatch = !dupExisting && (planFp in seenPlansInBatch || (singleFp != null && singleFp in seenSinglesInBatch))

            seenPlansInBatch.add(planFp)
            if (singleFp != null) seenSinglesInBatch.add(singleFp)

            if (dupExisting || dupBatch) plan.copy(isLikelyDuplicate = true) else plan
        }
    }

    fun flagDebtDuplicates(
        candidates: List<ParsedImportDebt>,
        existingDebts: List<DebtEntity>
    ): List<ParsedImportDebt> {
        if (candidates.isEmpty()) return candidates

        val existingFps = existingDebts.map { d ->
            DebtFingerprint(
                normParty = normalizeText(d.partyName),
                kind = d.kind.trim().lowercase(Locale.ROOT),
                amountPaise = FinanceEngine.toPaise(d.amount),
                dueDate = d.dueDate?.trim().orEmpty(),
                normReason = normalizeText(d.reason)
            )
        }
        val seenInBatch = mutableListOf<DebtFingerprint>()

        return candidates.map { debt ->
            val fp = DebtFingerprint(
                normParty = normalizeText(debt.partyName),
                kind = debt.kind.trim().lowercase(Locale.ROOT),
                amountPaise = debt.amountPaise,
                dueDate = debt.dueDate?.trim().orEmpty(),
                normReason = normalizeText(debt.reason)
            )
            val matchExisting = existingFps.any { it.matches(fp) }
            val matchBatch = !matchExisting && seenInBatch.any { it.matches(fp) }
            seenInBatch.add(fp)

            if (matchExisting || matchBatch) debt.copy(isLikelyDuplicate = true) else debt
        }
    }
}
