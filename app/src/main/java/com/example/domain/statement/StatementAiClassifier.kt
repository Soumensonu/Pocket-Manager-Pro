package com.example.domain.statement

import com.example.data.AccountEntity
import com.example.data.CategoryEntity
import com.example.domain.aiimport.GeminiApiClient
import com.example.domain.aiimport.GeminiApiError
import com.example.domain.aiimport.GeminiGenerateResult
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class MerchantAiClassification(
    val merchantKey: String,
    val txType: String, // "expense", "income", "transfer"
    val categoryName: String,
    val matchedCategoryId: Int?,
    val confidence: String, // "high", "medium", "low"
    val isMixedMerchant: Boolean,
    val feeKind: String?, // "card_fee", "late_fee", "loan_interest", "card_bill_payment", or null
    val suggestedDisplayName: String
) {
    val autoRoutedToSuggested: Boolean
        get() = confidence == "high" &&
            !isMixedMerchant &&
            txType != "transfer" &&
            matchedCategoryId != null
}

sealed interface StatementAiClassifyResult {
    data class Success(
        val classifications: List<MerchantAiClassification>,
        val partialFailure: GeminiApiError? = null
    ) : StatementAiClassifyResult
    data class Failure(val error: GeminiApiError) : StatementAiClassifyResult
}

/**
 * Privacy-first batch classifier for unique unknown statement merchants.
 * - Never sends all 400+ rows or raw narrations/reference numbers/account numbers.
 * - Caps each Gemini request to 35 unique merchants and loops sequentially.
 * - Routes only high-confidence, non-mixed, exact-category matches into AI_SUGGESTED.
 */
object StatementAiClassifier {

    const val BATCH_SIZE = 35
    private val VALID_TX_TYPES = setOf("expense", "income", "transfer")
    private val VALID_CONFIDENCE = setOf("high", "medium", "low")
    private val VALID_FEE_KINDS = setOf("card_fee", "late_fee", "loan_interest", "card_bill_payment")
    private val FENCE_REGEX = Regex("""```(?:json)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)

    fun buildClassificationPrompt(
        groups: List<UniqueMerchantGroup>,
        categories: List<CategoryEntity>,
        activeAccounts: List<AccountEntity>
    ): String {
        val expenseCats = categories.filter { it.kind.equals("expense", ignoreCase = true) }
            .map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
        val incomeCats = categories.filter { it.kind.equals("income", ignoreCase = true) }
            .map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
        val accountHints = activeAccounts.filter { !it.isArchived }
            .map { "${it.name.trim()} (${it.type})" }.distinct()

        val merchantsArray = JSONArray()
        groups.forEach { g ->
            val approxRupees = BigDecimal(g.totalAmountPaise)
                .movePointLeft(2)
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
            merchantsArray.put(
                JSONObject()
                    .put("merchantKey", g.merchantKey)
                    .put("displayName", g.displayName)
                    .put("sample", g.sampleNarration.take(90))
                    .put("direction", g.direction)
                    .put("count", g.count)
                    .put("totalAmount", approxRupees)
            )
        }

        return buildString {
            appendLine("Classify these unique privacy-scrubbed bank/credit-card merchants into JSON.")
            appendLine("Rules:")
            appendLine("- Return STRICT JSON object: {\"classifications\":[...]}.")
            appendLine("- Each item must have: merchantKey, txType (\"expense\"|\"income\"|\"transfer\"), categoryName (exact name from lists below, or \"\" if unsure), confidence (\"high\"|\"medium\"|\"low\"), isMixedMerchant (boolean), feeKind (\"card_fee\"|\"late_fee\"|\"loan_interest\"|\"card_bill_payment\"|null), suggestedDisplayName (clean short name).")
            appendLine("- Mark isMixedMerchant=true for multi-category stores (e.g. Amazon, Flipkart, DMart, Reliance Smart, Nykaa, Meesho, Walmart, Target) or P2P personal names where items vary by order.")
            appendLine("- Never invent categories outside the allowed lists. If unsure, return categoryName=\"\" and confidence=\"low\". Never dump uncertain merchants into \"Others\".")
            appendLine("- Use txType=\"transfer\" for ATM cash withdrawals, own-account transfers, or credit card bill payments.")
            appendLine()
            appendLine("Expense Categories: ${expenseCats.joinToString(", ").ifBlank { "(none)" }}")
            appendLine("Income Categories: ${incomeCats.joinToString(", ").ifBlank { "(none)" }}")
            appendLine("Active Accounts (for transfer/bill-pay context only): ${accountHints.joinToString(", ").ifBlank { "(none)" }}")
            appendLine()
            appendLine("Merchants JSON:")
            append(merchantsArray.toString())
        }
    }

    fun buildScannedPageExtractionPrompt(
        sourceType: StatementSourceType
    ): String {
        val kindLabel = if (sourceType == StatementSourceType.CREDIT_CARD) "credit card" else "bank account"
        return buildString {
            appendLine("Extract transaction rows and summary due details from the attached $kindLabel statement page image(s).")
            appendLine("Rules:")
            appendLine("- Return STRICT JSON object: {\"dueDate\":\"YYYY-MM-DD\"|null, \"totalDue\":number|null, \"transactions\":[{\"date\":\"YYYY-MM-DD\",\"description\":\"...\",\"amount\":number,\"direction\":\"DR\"|\"CR\"}]}.")
            appendLine("- Do NOT include full card numbers, account numbers, IFSC, or phone numbers in description.")
            appendLine("- Skip opening/closing balance, available limit, and page footer rows.")
            appendLine("- Keep amounts positive numbers in decimal format (e.g. 1249.50). For credit card purchases use DR; for payments/refunds/cashback use CR.")
        }
    }

    suspend fun classifyMerchantsInBatches(
        apiKey: String,
        modelId: String,
        fallbackModelId: String?,
        groups: List<UniqueMerchantGroup>,
        categories: List<CategoryEntity>,
        activeAccounts: List<AccountEntity>,
        onProgress: (fromIndex: Int, toIndex: Int, total: Int) -> Unit
    ): StatementAiClassifyResult {
        if (groups.isEmpty()) return StatementAiClassifyResult.Success(emptyList())

        val batches = groups.chunked(BATCH_SIZE)
        val total = groups.size
        val collected = mutableListOf<MerchantAiClassification>()
        var processed = 0

        for (batch in batches) {
            val from = processed + 1
            val to = (processed + batch.size).coerceAtMost(total)
            onProgress(from, to, total)

            val prompt = buildClassificationPrompt(
                groups = batch,
                categories = categories,
                activeAccounts = activeAccounts
            )
            when (
                val res = GeminiApiClient.generateStatementJson(
                    apiKey = apiKey,
                    modelId = modelId,
                    promptText = prompt,
                    fallbackModelId = fallbackModelId
                )
            ) {
                is GeminiGenerateResult.Success -> {
                    collected.addAll(parseClassificationJson(res.text, categories))
                    processed += batch.size
                }
                is GeminiGenerateResult.Failure -> {
                    return if (collected.isNotEmpty()) {
                        StatementAiClassifyResult.Success(
                            classifications = collected,
                            partialFailure = res.error
                        )
                    } else {
                        StatementAiClassifyResult.Failure(res.error)
                    }
                }
            }
        }

        return StatementAiClassifyResult.Success(collected)
    }

    fun parseClassificationJson(
        rawText: String,
        categories: List<CategoryEntity>
    ): List<MerchantAiClassification> {
        val cleaned = extractJsonPayload(rawText)
        if (cleaned.isEmpty()) return emptyList()

        val catLookupByKindAndName = categories.associateBy {
            it.kind.trim().lowercase(Locale.ROOT) to it.name.trim().lowercase(Locale.ROOT)
        }
        val catLookupAnyName = categories.associateBy { it.name.trim().lowercase(Locale.ROOT) }

        return runCatching {
            val arr: JSONArray = if (cleaned.startsWith("[")) {
                JSONArray(cleaned)
            } else {
                val obj = JSONObject(cleaned)
                obj.optJSONArray("classifications")
                    ?: obj.optJSONArray("merchants")
                    ?: obj.optJSONArray("items")
                    ?: JSONArray()
            }

            val out = mutableListOf<MerchantAiClassification>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val key = obj.optString("merchantKey", "").trim().lowercase(Locale.ROOT)
                if (key.isEmpty()) continue

                val txType = obj.optString("txType", "expense").trim().lowercase(Locale.ROOT)
                    .takeIf { it in VALID_TX_TYPES } ?: "expense"
                val rawCatName = obj.optString("categoryName", "").trim()
                val rawCatLower = rawCatName.lowercase(Locale.ROOT)
                val confidence = obj.optString("confidence", "low").trim().lowercase(Locale.ROOT)
                    .takeIf { it in VALID_CONFIDENCE } ?: "low"
                val isMixed = obj.optBoolean("isMixedMerchant", false)
                val feeKind = if (obj.has("feeKind") && !obj.isNull("feeKind")) {
                    obj.optString("feeKind", "").trim().lowercase(Locale.ROOT)
                        .takeIf { it in VALID_FEE_KINDS }
                } else null
                val display = obj.optString("suggestedDisplayName", "").trim()

                val isGenericOthers = rawCatLower == "others" || rawCatLower == "other" || rawCatLower == "misc"
                val matchedCat = if (txType == "transfer" || rawCatLower.isEmpty() || isGenericOthers) {
                    null
                } else {
                    catLookupByKindAndName[txType to rawCatLower] ?: catLookupAnyName[rawCatLower]
                        ?.takeIf { it.kind.equals(txType, ignoreCase = true) }
                }

                out.add(
                    MerchantAiClassification(
                        merchantKey = key,
                        txType = txType,
                        categoryName = matchedCat?.name.orEmpty(),
                        matchedCategoryId = matchedCat?.id,
                        confidence = if (isGenericOthers && confidence == "high") "low" else confidence,
                        isMixedMerchant = isMixed,
                        feeKind = feeKind,
                        suggestedDisplayName = display
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    /**
     * Parses Gemini's vision output from 1-2 rendered scanned PDF pages into
     * standard statement CSV text so it flows through the exact same parser,
     * rules engine, cleaner, and duplicate matcher.
     */
    fun parseScannedExtractionToResult(
        rawJson: String,
        sourceType: StatementSourceType,
        sourceAccountId: Int,
        rules: List<MerchantRule>,
        rulesStore: MerchantRulesStore?,
        activeAccounts: List<AccountEntity>,
        existingTransactions: List<com.example.data.TransactionEntity>
    ): StatementParseResult? {
        val cleaned = extractJsonPayload(rawJson)
        if (cleaned.isEmpty()) return null

        return runCatching {
            val obj = JSONObject(cleaned)
            val arr = obj.optJSONArray("transactions") ?: return null
            val dueDate = obj.optString("dueDate", "").takeIf { it.isNotBlank() && it != "null" }
                ?.let(StatementImportParser::normalizeDateToYmd)
            val totalDuePaise = if (obj.has("totalDue") && !obj.isNull("totalDue")) {
                StatementImportParser.parseAmountToPaise(obj.opt("totalDue")?.toString().orEmpty())
            } else null

            val rawRows = mutableListOf<StatementDraftRow>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val date = StatementImportParser.normalizeDateToYmd(item.optString("date", "")) ?: continue
                val desc = item.optString("description", "").trim()
                val amountPaise = StatementImportParser.parseAmountToPaise(item.opt("amount")?.toString().orEmpty())
                if (desc.isEmpty() || amountPaise == null || amountPaise <= 0L) continue
                val dir = item.optString("direction", "DR").trim().uppercase(Locale.ROOT)
                    .let { if (it == "CR" || it == "CREDIT") "CR" else "DR" }

                val cleanedNarr = StatementNarrationCleaner.clean(desc)
                val draft = StatementDraftRow(
                    sourceType = sourceType,
                    sourceAccountId = sourceAccountId,
                    date = date,
                    rawNarration = desc,
                    scrubbedNarration = cleanedNarr.scrubbedNarration,
                    merchantKey = cleanedNarr.merchantKey,
                    displayMerchant = cleanedNarr.displayMerchant,
                    referenceNumber = cleanedNarr.referenceNumber,
                    amountPaise = amountPaise,
                    direction = dir,
                    inferredKind = if (dir == "CR") StatementRowKind.INCOME else StatementRowKind.EXPENSE,
                    txType = if (dir == "CR") "income" else "expense"
                )
                rawRows.add(
                    StatementDuplicateMatcher.classifyAndApplyRules(
                        rawRow = draft,
                        rules = rules,
                        rulesStore = rulesStore,
                        activeAccounts = activeAccounts
                    )
                )
            }

            StatementParseResult(
                rows = StatementDuplicateMatcher.matchDuplicatesAndPairs(rawRows, existingTransactions),
                metadata = StatementMetadata(
                    sourceType = sourceType,
                    dueDate = dueDate,
                    totalDuePaise = totalDuePaise
                )
            )
        }.getOrNull()
    }

    /**
     * Applies AI classifications onto unmatched draft rows strictly enforcing the routing rule:
     * - high confidence && !isMixedMerchant && non-transfer && valid live category -> AI_SUGGESTED
     * - everything else -> NEEDS_REVIEW (never silently dumped into "Others")
     */
    fun applyAiClassifications(
        rows: List<StatementDraftRow>,
        classifications: List<MerchantAiClassification>
    ): Pair<List<StatementDraftRow>, Set<String>> {
        if (classifications.isEmpty()) return rows to emptySet()
        val byKey = classifications.associateBy { it.merchantKey.lowercase(Locale.ROOT) }
        val autoRememberKeys = mutableSetOf<String>()

        val updated = rows.map { row ->
            // Never overwrite user MerchantRules or summary lines
            if (row.matchedRuleId != null ||
                row.inferredKind == StatementRowKind.NON_TRANSACTION_SUMMARY ||
                row.triageBucket == StatementTriageBucket.READY_RULE
            ) {
                return@map row
            }

            val cls = byKey[row.merchantKey.lowercase(Locale.ROOT)] ?: return@map row
            val newDisplay = cls.suggestedDisplayName.ifBlank { row.displayMerchant }

            if (cls.autoRoutedToSuggested) {
                autoRememberKeys.add(row.merchantKey)
                val newKind = when {
                    cls.feeKind == "card_bill_payment" -> StatementRowKind.CARD_BILL_PAYMENT
                    cls.feeKind != null -> StatementRowKind.FEE_OR_INTEREST
                    cls.txType == "income" -> if (row.inferredKind == StatementRowKind.REFUND || row.inferredKind == StatementRowKind.CASHBACK) row.inferredKind else StatementRowKind.INCOME
                    else -> StatementRowKind.EXPENSE
                }
                row.copy(
                    displayMerchant = newDisplay,
                    txType = cls.txType,
                    categoryId = cls.matchedCategoryId,
                    feeKind = cls.feeKind ?: row.feeKind,
                    inferredKind = newKind,
                    triageBucket = StatementTriageBucket.AI_SUGGESTED,
                    confidence = "high"
                )
            } else {
                // Keep in NEEDS_REVIEW; never force mixed/low-confidence into AI_SUGGESTED or "Others"
                val safeKind = when {
                    row.inferredKind == StatementRowKind.EMI_REVIEW -> StatementRowKind.EMI_REVIEW
                    cls.feeKind == "card_bill_payment" -> StatementRowKind.CARD_BILL_PAYMENT
                    cls.feeKind != null -> StatementRowKind.FEE_OR_INTEREST
                    cls.txType == "transfer" -> StatementRowKind.TRANSFER
                    else -> row.inferredKind
                }
                row.copy(
                    displayMerchant = newDisplay,
                    txType = if (row.inferredKind == StatementRowKind.EMI_REVIEW) row.txType else cls.txType,
                    categoryId = if (!cls.isMixedMerchant && cls.txType != "transfer") cls.matchedCategoryId ?: row.categoryId else null,
                    feeKind = cls.feeKind ?: row.feeKind,
                    inferredKind = safeKind,
                    triageBucket = StatementTriageBucket.NEEDS_REVIEW,
                    confidence = cls.confidence
                )
            }
        }
        return updated to autoRememberKeys
    }

    private fun extractJsonPayload(raw: String): String {
        val trimmed = raw.trim().removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return ""
        val fenced = FENCE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        val candidate = fenced ?: trimmed
        val firstObj = candidate.indexOf('{')
        val firstArr = candidate.indexOf('[')
        return when {
            firstObj >= 0 && (firstArr < 0 || firstObj < firstArr) -> {
                val lastObj = candidate.lastIndexOf('}')
                if (lastObj > firstObj) candidate.substring(firstObj, lastObj + 1) else candidate
            }
            firstArr >= 0 -> {
                val lastArr = candidate.lastIndexOf(']')
                if (lastArr > firstArr) candidate.substring(firstArr, lastArr + 1) else candidate
            }
            else -> candidate
        }
    }
}
