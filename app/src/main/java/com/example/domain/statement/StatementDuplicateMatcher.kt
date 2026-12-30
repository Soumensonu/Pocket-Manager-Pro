package com.example.domain.statement

import com.example.data.AccountEntity
import com.example.data.TransactionEntity
import com.example.domain.FinanceEngine
import com.example.domain.SmartSmsParser
import com.example.domain.aiimport.AiImportDuplicateDetector
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Classifies bank & credit card draft rows using exact FinanceEngine signed-ledger
 * semantics, applies user MerchantRules FIRST, detects exact & ±3-day drift duplicates
 * against existing transactions, and links Bank DR ↔ Credit Card CR bill-payment pairs
 * across statements uploaded in the same session.
 */
object StatementDuplicateMatcher {

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val DRIFT_DAYS = 3L

    private val SUMMARY_LINE_REGEX = Regex(
        """(?i)\b(total\s+amount\s+due|minimum\s+amount\s+due|min\.?\s*amount\s+due|available\s+credit\s+limit|credit\s+limit|opening\s+balance|closing\s+balance|statement\s+summary|previous\s+balance|brought\s+forward|carried\s+forward)\b"""
    )
    private val EMI_REGEX = Regex(
        """(?i)\b(merchant\s+emi|loan\s+conversion|convert(?:ed)?\s+to\s+emi|emi\s+principal|emi\s+interest|installment|instalment|\bemi\b)\b"""
    )
    private val LATE_FEE_REGEX = Regex(
        """(?i)\b(late\s+payment\s+fee|late\s+fee|late\s+charge|over\s*limit\s+fee)\b"""
    )
    private val INTEREST_FEE_REGEX = Regex(
        """(?i)\b(finance\s+charge|interest\s+charge|interest\s+debit|interest\b|loan\s+interest)\b"""
    )
    private val CARD_FEE_REGEX = Regex(
        """(?i)\b(annual\s+fee|joining\s+fee|renewal\s+fee|membership\s+fee|gst|igst|cgst|sgst|markup|forex\s+fee|convenience\s+fee|surcharge|processing\s+fee)\b"""
    )
    private val BANK_FEE_REGEX = Regex(
        """(?i)\b(avg\s+bal\s+chg\w*|debit\s+card\s+annual\s+ch\w*|chgs?\s+incl\s+gst|annual\s+chrgs?|bank\s+charge|sms\s+chg\w*|folio\s+chg\w*)\b"""
    )
    private val CARD_BILL_PAYMENT_CR_REGEX = Regex(
        """(?i)\b(payment\s+received|billdesk|cred\b|neft|imps|autopay|auto\s*pay|bbps|thank\s+you\s+for\s+(?:your\s+)?payment|payment\s+credit)\b"""
    )
    private val CARD_BILL_PAYMENT_BANK_REGEX = Regex(
        """(?i)\b(credit\s+card|cc\s+bill|cred\s+club|billdesk\s+cc|card\s+payment|cc\s+payment|hdfc\s+card|icici\s+card|sbi\s+card|axis\s+card|kotak\s+card)\b"""
    )
    private val ATM_WDL_REGEX = Regex(
        """(?i)\b(atm\s*wdl|atm\s*cash|cash\s+withdrawal|atm\s+withdrawal|self\s+cash)\b"""
    )
    private val REFUND_REGEX = Regex(
        """(?i)\b(refund|reversal|rev\s*/|chargeback|merchant\s+credit|return\s+credit)\b"""
    )
    private val CASHBACK_REGEX = Regex(
        """(?i)\b(cash\s*back|reward\s+credit|reward\s+redemption|cb\s+credit|cashback\s+earned)\b"""
    )

    fun classifyAndApplyRules(
        rawRow: StatementDraftRow,
        rules: List<MerchantRule>,
        rulesStore: MerchantRulesStore?,
        activeAccounts: List<AccountEntity>
    ): StatementDraftRow {
        val normCombined = "${rawRow.rawNarration} ${rawRow.scrubbedNarration}"
        val nonArchivedCashAcc = activeAccounts.firstOrNull {
            !it.isArchived && it.type.equals("cash", ignoreCase = true)
        }

        // 1. Summary lines never become transactions
        if (SUMMARY_LINE_REGEX.containsMatchIn(normCombined)) {
            return rawRow.copy(
                inferredKind = StatementRowKind.NON_TRANSACTION_SUMMARY,
                triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                confidence = "high",
                selected = false
            )
        }

        // 2. Apply user MerchantRule FIRST (longest pattern match wins)
        val matchedRule = if (rules.isNotEmpty()) {
            rulesStore?.findMatchingRule(rawRow.merchantKey, rawRow.scrubbedNarration, rules)
                ?: matchRuleInline(rawRow.merchantKey, rawRow.scrubbedNarration, rules)
        } else null

        if (matchedRule != null) {
            return when (matchedRule.mode) {
                MerchantRuleMode.AUTO -> {
                    val refundNote = if (matchedRule.markRefund && !rawRow.note.startsWith("[Refund]")) {
                        "[Refund] ${rawRow.note}".trim()
                    } else rawRow.note
                    val kind = when {
                        matchedRule.markRefund -> StatementRowKind.REFUND
                        matchedRule.feeKind == "card_bill_payment" -> StatementRowKind.CARD_BILL_PAYMENT
                        matchedRule.feeKind != null -> StatementRowKind.FEE_OR_INTEREST
                        matchedRule.txType == "transfer" -> StatementRowKind.TRANSFER
                        matchedRule.txType == "income" -> StatementRowKind.INCOME
                        else -> StatementRowKind.EXPENSE
                    }
                    rawRow.copy(
                        displayMerchant = matchedRule.displayName,
                        txType = matchedRule.txType,
                        categoryId = if (matchedRule.txType == "transfer") null else matchedRule.categoryId,
                        toAccountId = if (matchedRule.txType == "transfer") matchedRule.toAccountId else null,
                        feeKind = matchedRule.feeKind,
                        note = refundNote,
                        inferredKind = kind,
                        matchedRuleId = matchedRule.id,
                        triageBucket = StatementTriageBucket.READY_RULE,
                        confidence = "high"
                    )
                }
                MerchantRuleMode.ALWAYS_ASK -> {
                    // Prefill displayName only; do NOT force category
                    val base = classifyHeuristic(rawRow, nonArchivedCashAcc?.id)
                    base.copy(
                        displayMerchant = matchedRule.displayName,
                        matchedRuleId = matchedRule.id,
                        triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                        confidence = "low"
                    )
                }
            }
        }

        // 3. Built-in non-category heuristic classifier
        return classifyHeuristic(rawRow, nonArchivedCashAcc?.id)
    }

    private fun classifyHeuristic(
        row: StatementDraftRow,
        defaultCashAccountId: Int?
    ): StatementDraftRow {
        val text = "${row.rawNarration} ${row.scrubbedNarration}"
        val dir = row.direction.uppercase(Locale.ROOT)

        return if (row.sourceType == StatementSourceType.CREDIT_CARD) {
            when {
                EMI_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.EMI_REVIEW,
                    txType = if (dir == "CR") "income" else "expense",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium",
                    selected = false
                )
                dir == "CR" && REFUND_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.REFUND,
                    txType = "income",
                    note = ensurePrefix(row.note, "[Refund] "),
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium"
                )
                dir == "CR" && CASHBACK_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.CASHBACK,
                    txType = "income",
                    note = ensurePrefix(row.note, "[Cashback] "),
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium"
                )
                dir == "CR" && CARD_BILL_PAYMENT_CR_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.CARD_BILL_PAYMENT,
                    txType = "transfer",
                    feeKind = "card_bill_payment",
                    toAccountId = row.sourceAccountId,
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium"
                )
                dir == "DR" && LATE_FEE_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.FEE_OR_INTEREST,
                    txType = "expense",
                    feeKind = "late_fee",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "high"
                )
                dir == "DR" && INTEREST_FEE_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.FEE_OR_INTEREST,
                    txType = "expense",
                    feeKind = "loan_interest",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "high"
                )
                dir == "DR" && CARD_FEE_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.FEE_OR_INTEREST,
                    txType = "expense",
                    feeKind = "card_fee",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "high"
                )
                dir == "CR" -> row.copy(
                    inferredKind = StatementRowKind.INCOME,
                    txType = "income",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "low"
                )
                else -> row.copy(
                    inferredKind = StatementRowKind.EXPENSE,
                    txType = "expense",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "low"
                )
            }
        } else {
            // BANK source
            when {
                dir == "DR" && ATM_WDL_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.TRANSFER,
                    txType = "transfer",
                    toAccountId = defaultCashAccountId,
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "high"
                )
                dir == "DR" && CARD_BILL_PAYMENT_BANK_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.CARD_BILL_PAYMENT,
                    txType = "transfer",
                    feeKind = "card_bill_payment",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium"
                )
                dir == "DR" && BANK_FEE_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.FEE_OR_INTEREST,
                    txType = "expense",
                    feeKind = "card_fee",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "high"
                )
                dir == "CR" && REFUND_REGEX.containsMatchIn(text) -> row.copy(
                    inferredKind = StatementRowKind.REFUND,
                    txType = "income",
                    note = ensurePrefix(row.note, "[Refund] "),
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "medium"
                )
                dir == "CR" -> row.copy(
                    inferredKind = StatementRowKind.INCOME,
                    txType = "income",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "low"
                )
                else -> row.copy(
                    inferredKind = StatementRowKind.EXPENSE,
                    txType = "expense",
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = "low"
                )
            }
        }
    }

    /**
     * Runs existing-transaction duplicate checks (exact + ±3-day settlement drift)
     * and cross-statement Bank DR ↔ Credit Card CR bill-payment pairing.
     */
    fun matchDuplicatesAndPairs(
        candidates: List<StatementDraftRow>,
        existingTransactions: List<TransactionEntity>
    ): List<StatementDraftRow> {
        if (candidates.isEmpty()) return candidates

        data class ExistingFp(
            val type: String,
            val amountPaise: Long,
            val date: String,
            val epochDay: Long?,
            val normParty: String,
            val normNote: String,
            val ref: String?
        )

        val existingFps = existingTransactions.map { tx ->
            val ref = SmartSmsParser.extractReferenceNumber(tx.note.orEmpty())
                ?.lowercase(Locale.ROOT)
            ExistingFp(
                type = tx.type.trim().lowercase(Locale.ROOT),
                amountPaise = FinanceEngine.toPaise(tx.amount),
                date = tx.date.trim(),
                epochDay = parseEpochDay(tx.date),
                normParty = AiImportDuplicateDetector.normalizeText(tx.party),
                normNote = AiImportDuplicateDetector.normalizeText(tx.note),
                ref = ref
            )
        }

        val afterExisting = candidates.map { row ->
            if (row.inferredKind == StatementRowKind.NON_TRANSACTION_SUMMARY) return@map row

            val rowRef = row.referenceNumber?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            val rowDay = parseEpochDay(row.date)
            val normMerchant = AiImportDuplicateDetector.normalizeText(row.displayMerchant)
            val normKey = row.merchantKey.lowercase(Locale.ROOT)

            val exactMatch = existingFps.any { ex ->
                if (ex.type != row.txType || ex.amountPaise != row.amountPaise || ex.date != row.date) {
                    return@any false
                }
                val refHit = rowRef != null && ex.ref != null && rowRef == ex.ref
                val partyHit = normMerchant.isNotEmpty() && ex.normParty.isNotEmpty() && normMerchant == ex.normParty
                val noteHit = normMerchant.isNotEmpty() && ex.normNote.contains(normMerchant)
                refHit || partyHit || noteHit
            }

            if (exactMatch) {
                return@map row.copy(
                    isDuplicateSuspect = true,
                    selected = false,
                    duplicateReason = "Exact match with existing transaction"
                )
            }

            val driftMatch = if (rowDay != null) {
                existingFps.any { ex ->
                    val exDay = ex.epochDay ?: return@any false
                    if (ex.amountPaise != row.amountPaise) return@any false
                    if (abs(rowDay - exDay) > DRIFT_DAYS) return@any false
                    val refHit = rowRef != null && ex.ref != null && rowRef == ex.ref
                    val keyHit = normKey.length >= 3 && (
                        ex.normParty.replace(" ", "").contains(normKey) ||
                            ex.normNote.replace(" ", "").contains(normKey)
                        )
                    refHit || keyHit
                }
            } else false

            if (driftMatch) {
                row.copy(
                    isDuplicateSuspect = true,
                    selected = false,
                    duplicateReason = "Possible match (±3 days drift)"
                )
            } else {
                row
            }
        }.toMutableList()

        // Cross-statement Bank DR ↔ Credit Card CR bill-payment pair detection (±3 days, same amountPaise)
        val bankDrIndices = afterExisting.indices.filter { idx ->
            val r = afterExisting[idx]
            r.sourceType == StatementSourceType.BANK &&
                r.direction == "DR" &&
                r.inferredKind != StatementRowKind.NON_TRANSACTION_SUMMARY &&
                r.crossStatementPairRowId == null
        }
        val cardCrIndices = afterExisting.indices.filter { idx ->
            val r = afterExisting[idx]
            r.sourceType == StatementSourceType.CREDIT_CARD &&
                r.direction == "CR" &&
                r.inferredKind == StatementRowKind.CARD_BILL_PAYMENT &&
                r.crossStatementPairRowId == null
        }

        val usedCardIndices = mutableSetOf<Int>()
        for (bIdx in bankDrIndices) {
            val bankRow = afterExisting[bIdx]
            val bankDay = parseEpochDay(bankRow.date) ?: continue
            val matchCIdx = cardCrIndices.firstOrNull { cIdx ->
                if (cIdx in usedCardIndices) return@firstOrNull false
                val cardRow = afterExisting[cIdx]
                if (cardRow.amountPaise != bankRow.amountPaise) return@firstOrNull false
                val cardDay = parseEpochDay(cardRow.date) ?: return@firstOrNull false
                abs(bankDay - cardDay) <= DRIFT_DAYS && (
                    bankRow.inferredKind == StatementRowKind.CARD_BILL_PAYMENT ||
                        cardRow.inferredKind == StatementRowKind.CARD_BILL_PAYMENT
                    )
            } ?: continue

            val cardRow = afterExisting[matchCIdx]
            usedCardIndices.add(matchCIdx)

            // Keep ONE transfer (Bank -> Credit Card), mark Card CR counterpart unselected
            afterExisting[bIdx] = bankRow.copy(
                txType = "transfer",
                inferredKind = StatementRowKind.CARD_BILL_PAYMENT,
                feeKind = "card_bill_payment",
                toAccountId = cardRow.sourceAccountId,
                crossStatementPairRowId = cardRow.rowId,
                triageBucket = StatementTriageBucket.READY_RULE,
                confidence = "high"
            )
            afterExisting[matchCIdx] = cardRow.copy(
                crossStatementPairRowId = bankRow.rowId,
                isDuplicateSuspect = true,
                selected = false,
                duplicateReason = "Paired with Bank/Card transfer"
            )
        }

        return afterExisting
    }

    private fun matchRuleInline(
        merchantKey: String,
        scrubbedNarration: String,
        rules: List<MerchantRule>
    ): MerchantRule? {
        val normKey = MerchantRulesStore.normalizePattern(merchantKey)
        val normKeyCollapsed = normKey.replace(" ", "")
        val normNarr = MerchantRulesStore.normalizePattern(scrubbedNarration)
        val tokens = normNarr.split(' ').filter { it.isNotEmpty() }.toSet()
        return rules
            .sortedWith(compareByDescending<MerchantRule> { it.pattern.length }.thenByDescending { it.updatedAt })
            .firstOrNull { rule ->
                val pat = MerchantRulesStore.normalizePattern(rule.pattern)
                if (pat.length < 2) return@firstOrNull false
                val patCollapsed = pat.replace(" ", "")
                when {
                    normKey.isNotEmpty() && (normKey == pat || normKeyCollapsed == patCollapsed) -> true
                    normKey.isNotEmpty() && normKeyCollapsed.contains(patCollapsed) -> true
                    pat.contains(' ') -> normNarr.contains(pat)
                    else -> pat in tokens || (pat.length >= 4 && normNarr.contains(pat))
                }
            }
    }

    private fun ensurePrefix(existing: String, prefix: String): String {
        val clean = existing.trim()
        return if (clean.startsWith(prefix.trim(), ignoreCase = true)) clean else "$prefix$clean".trim()
    }

    internal fun parseEpochDay(ymd: String): Long? {
        val clean = ymd.trim()
        if (clean.length < 10) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = fmt.parse(clean.take(10)) ?: return null
            parsed.time / DAY_MS
        }.getOrNull()
    }
}
