package com.example.domain.statement

import android.net.Uri
import com.example.data.AccountEntity
import com.example.data.TransactionEntity
import com.example.domain.FormatUtils
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Clean contract for PDF text extraction so Step 2 can plug in a PDF reader
 * (e.g., PDFBox-Android or ML Kit) without modifying parsing, rules, or save logic.
 */
interface StatementPdfTextExtractor {
    suspend fun extractText(uri: Uri, password: String? = null): PdfExtractResult
}

/**
 * Crash-safe CSV and extracted-statement-text parser using BigDecimal → Long paise
 * arithmetic (RoundingMode.HALF_UP). Handles Axis Bank & Indian bank multi-column PDFs
 * (Tran Date | Chq No | Particulars | Debit | Credit | Balance | Init.Br), stacked rows,
 * running-balance delta direction detection, and optional reconciliation checks.
 */
object StatementImportParser {

    private val DATE_FORMATS = listOf(
        "yyyy-MM-dd",
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "dd/MM/yy",
        "dd-MM-yy",
        "dd MMM yyyy",
        "dd-MMM-yyyy",
        "dd MMM yy"
    )

    private val DATE_TOKEN_PATTERN = """(?:\d{4}-\d{2}-\d{2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4}|\d{1,2}[\s\-][A-Za-z]{3}[\s\-]\d{2,4})"""
    private val LINE_START_DATE_REGEX = Regex("""^\s*($DATE_TOKEN_PATTERN)\s*(.*)$""")
    private val LEADING_CHQ_REGEX = Regex("""^\s*(?:-|NA|N/A|\d{4,8})\s+""")

    // Decimal money token: strictly requires .XX cents/paise so branch codes like 1482/248 never match
    private val DECIMAL_MONEY_REGEX = Regex(
        """(?<!\d)(?:₹|Rs\.?|INR)?\s*((?:\d{1,3}(?:,\d{2,3})+|\d+)\.\d{2})(?!\d)(?:\s*(dr|cr)\.?)?""",
        RegexOption.IGNORE_CASE
    )
    // Bare trailing branch code (Init.Br: 1–5 digits after a decimal balance token)
    private val TRAILING_BRANCH_CODE_REGEX = Regex("""\s+\d{1,5}(?=\s*$)""")

    // Legacy fallback trailing amount (only used when no decimal money tokens exist on a pasted line)
    private val TRAILING_AMOUNT_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(dr|cr)?\.?\s*$"""
    )

    // Statement stop / non-transaction section markers
    private val STOP_SECTION_REGEX = Regex(
        """(?i)^\s*(?:disclaimer|legends?|abbreviations|important\s+notes?\s*:?|terms\s+and\s+conditions|end\s+of\s+statement)\b"""
    )
    private val OPENING_BALANCE_REGEX = Regex("""(?i)\bopening\s+balance\b""")
    private val CLOSING_BALANCE_REGEX = Regex("""(?i)\bclosing\s+balance\b""")
    private val TRANSACTION_TOTAL_REGEX = Regex("""(?i)\btransaction\s+total\b|\btotal\s+debit\b""")

    private val DUE_DATE_META_REGEX = Regex(
        """(?i)(?:payment\s+due\s+date|due\s+date)\s*[:\-]?\s*($DATE_TOKEN_PATTERN)"""
    )
    private val TOTAL_DUE_META_REGEX = Regex(
        """(?i)total\s+amount\s+due\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val MIN_DUE_META_REGEX = Regex(
        """(?i)(?:minimum|min\.?)\s+amount\s+due\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val KNOWN_CREDIT_REGEX = Regex(
        """(?i)(?:\bsb\s*:\s*[^:\s]*\s*:\s*int\.?\s*pd\b|\bint\.?\s*pd\b|\binterest\s+paid\b|\bach[\s/\-]*cr\b|\bneft[\s/\-]*cr\b|\bimps[\s/\-]*cr\b|\bepfo\b|\bsalary\b|\brefund\b|\bcash\s*back\b|\bpayment\s+received\b|\breversal\b)"""
    )
    private val KNOWN_DEBIT_REGEX = Regex(
        """(?i)(?:\bavg\s+bal\s+chg|\bdebit\s+card\s+annual\s+ch|\bchgs?\s+incl\s+gst\b|\bannual\s+fee\b|\bsms\s+chg|\bfolio\s+chg|\bach[\s/\-]*dr\b|\batm[\s/\-]*wdl\b)"""
    )

    private val DELTA_TOLERANCE = BigDecimal("0.02")
    private val RECONCILE_TOLERANCE = BigDecimal("0.05")

    private data class RawParsedCandidate(
        val date: String,
        val narration: String,
        val amountBd: BigDecimal,
        val runningBalanceBd: BigDecimal?,
        val explicitDir: String?
    )

    fun parseCsv(
        csvText: String,
        sourceType: StatementSourceType,
        sourceAccountId: Int,
        rules: List<MerchantRule> = emptyList(),
        rulesStore: MerchantRulesStore? = null,
        activeAccounts: List<AccountEntity> = emptyList(),
        existingTransactions: List<TransactionEntity> = emptyList()
    ): StatementParseResult {
        val warnings = mutableListOf<String>()
        val cleanText = csvText.removePrefix("\uFEFF")
        val allLines = cleanText.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .toList()

        if (allLines.isEmpty()) {
            return StatementParseResult(
                rows = emptyList(),
                metadata = StatementMetadata(sourceType = sourceType),
                warnings = listOf("Empty CSV file.")
            )
        }

        var headerIndex = -1
        var headers = emptyList<String>()
        for (i in 0 until minOf(allLines.size, 10)) {
            val cols = parseCsvLine(allLines[i]).map { it.trim().lowercase(Locale.ROOT) }
            val hasDate = cols.any { it.contains("date") }
            val hasDesc = cols.any {
                it.contains("description") || it.contains("narration") ||
                    it.contains("particular") || it.contains("detail") || it.contains("merchant")
            }
            val hasAmt = cols.any {
                it.contains("debit") || it.contains("withdrawal") || it.contains("credit") ||
                    it.contains("deposit") || it.contains("amount") || it == "dr" || it == "cr"
            }
            if (hasDate && hasDesc && hasAmt) {
                headerIndex = i
                headers = cols
                break
            }
        }

        if (headerIndex < 0) {
            return StatementParseResult(
                rows = emptyList(),
                metadata = extractMetadataFromText(cleanText, sourceType),
                skippedLineCount = allLines.size,
                warnings = listOf("Could not detect Date / Narration / Amount CSV header row.")
            )
        }

        val dateCol = headers.indexOfFirst { it == "txn date" || it == "transaction date" || it == "tran date" || it == "date" }
            .takeIf { it >= 0 } ?: headers.indexOfFirst { it.contains("date") }
        val descCol = headers.indexOfFirst {
            it.contains("narration") || it.contains("description") || it.contains("particular") ||
                it.contains("detail") || it.contains("merchant")
        }
        val debitCol = headers.indexOfFirst { it.contains("debit") || it.contains("withdrawal") || it == "dr" }
        val creditCol = headers.indexOfFirst { it.contains("credit") || it.contains("deposit") || it == "cr" }
        val amountCol = headers.indexOfFirst { it.contains("amount") || it == "amt" }
        val typeCol = headers.indexOfFirst {
            it == "type" || it == "dr/cr" || it == "cr/dr" || it.contains("debit/credit") || it == "indicator"
        }

        val rawRows = mutableListOf<StatementDraftRow>()
        var skipped = 0

        for (i in (headerIndex + 1) until allLines.size) {
            val cols = parseCsvLine(allLines[i])
            if (cols.size <= maxOf(dateCol, descCol)) {
                skipped++
                continue
            }
            val dateStr = normalizeDateToYmd(cols.getOrNull(dateCol).orEmpty())
            val narration = cols.getOrNull(descCol)?.trim().orEmpty()
            if (dateStr == null || narration.isBlank()) {
                skipped++
                continue
            }

            val parsedAmountPair = resolveCsvAmountAndDirection(
                cols = cols,
                debitCol = debitCol,
                creditCol = creditCol,
                amountCol = amountCol,
                typeCol = typeCol,
                sourceType = sourceType
            )
            if (parsedAmountPair == null || parsedAmountPair.first <= 0L) {
                skipped++
                continue
            }

            val (amountPaise, direction) = parsedAmountPair
            val cleaned = StatementNarrationCleaner.clean(narration)
            val draft = StatementDraftRow(
                sourceType = sourceType,
                sourceAccountId = sourceAccountId,
                date = dateStr,
                rawNarration = narration,
                scrubbedNarration = cleaned.scrubbedNarration,
                merchantKey = cleaned.merchantKey,
                displayMerchant = cleaned.displayMerchant,
                referenceNumber = cleaned.referenceNumber,
                amountPaise = amountPaise,
                direction = direction,
                inferredKind = if (direction == "CR") StatementRowKind.INCOME else StatementRowKind.EXPENSE,
                txType = if (direction == "CR") "income" else "expense"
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

        val deduped = StatementDuplicateMatcher.matchDuplicatesAndPairs(rawRows, existingTransactions)
        val metadata = extractMetadataFromText(cleanText, sourceType)
        return StatementParseResult(
            rows = deduped,
            metadata = metadata,
            skippedLineCount = skipped,
            warnings = warnings
        )
    }

    /**
     * Multi-column Indian bank & credit card PDF text parser.
     * - Stops at DISCLAIMER / LEGENDS.
     * - Extracts OPENING BALANCE, TRANSACTION TOTAL, and CLOSING BALANCE for delta direction & sanity checks.
     * - Strips trailing Init.Br integer branch codes (never mistakes them for amounts).
     * - Splits stacked rows when multiple (txnAmount, runningBalance) decimal pairs appear in one block.
     * - Uses running-balance delta (±0.02 BigDecimal tolerance) to determine CR vs DR accurately.
     */
    fun parseStatementTextLines(
        rawText: String,
        sourceType: StatementSourceType,
        sourceAccountId: Int,
        rules: List<MerchantRule> = emptyList(),
        rulesStore: MerchantRulesStore? = null,
        activeAccounts: List<AccountEntity> = emptyList(),
        existingTransactions: List<TransactionEntity> = emptyList()
    ): StatementParseResult {
        val metadata = extractMetadataFromText(rawText, sourceType)
        val rawLines = rawText.replace('\r', '\n').lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (rawLines.isEmpty()) {
            return StatementParseResult(
                rows = emptyList(),
                metadata = metadata,
                warnings = listOf("No readable text found in statement.")
            )
        }

        var openingBalance: BigDecimal? = null
        var closingBalance: BigDecimal? = null
        var statementTotalDebit: BigDecimal? = null
        var statementTotalCredit: BigDecimal? = null

        val groupedBlocks = mutableListOf<String>()
        var skipped = 0

        for (line in rawLines) {
            // Stop parsing completely once disclaimer / legends footer starts
            if (STOP_SECTION_REGEX.containsMatchIn(line)) {
                break
            }

            // Capture statement control rows & NEVER treat them as transactions
            if (OPENING_BALANCE_REGEX.containsMatchIn(line)) {
                val decimals = extractDecimalAmounts(line)
                if (decimals.isNotEmpty() && openingBalance == null) {
                    openingBalance = decimals.last().amountBd
                }
                skipped++
                continue
            }
            if (TRANSACTION_TOTAL_REGEX.containsMatchIn(line)) {
                val decimals = extractDecimalAmounts(line)
                if (decimals.size >= 2) {
                    statementTotalDebit = decimals[0].amountBd
                    statementTotalCredit = decimals[1].amountBd
                }
                skipped++
                continue
            }
            if (CLOSING_BALANCE_REGEX.containsMatchIn(line)) {
                val decimals = extractDecimalAmounts(line)
                if (decimals.isNotEmpty()) {
                    closingBalance = decimals.last().amountBd
                }
                skipped++
                continue
            }

            if (looksLikeHeaderOrFooter(line)) {
                skipped++
                continue
            }

            if (LINE_START_DATE_REGEX.matches(line)) {
                groupedBlocks.add(line)
            } else if (groupedBlocks.isNotEmpty()) {
                // Multi-line continuation (e.g. NEFT/IMPS/UPI wrapping across 2-3 lines before amounts)
                groupedBlocks[groupedBlocks.lastIndex] = "${groupedBlocks.last()} $line"
            } else {
                skipped++
            }
        }

        val candidates = mutableListOf<RawParsedCandidate>()
        for (block in groupedBlocks) {
            val extracted = parseTransactionBlock(block)
            if (extracted.isEmpty()) {
                skipped++
            } else {
                candidates.addAll(extracted)
            }
        }

        if (candidates.isEmpty()) {
            return StatementParseResult(
                rows = emptyList(),
                metadata = metadata,
                skippedLineCount = skipped,
                warnings = listOf("No dated transaction rows with decimal amounts were detected.")
            )
        }

        // Detect descending (newest-first) vs ascending (oldest-first) order
        val isDescending = run {
            val firstDay = StatementDuplicateMatcher.parseEpochDay(candidates.first().date)
            val lastDay = StatementDuplicateMatcher.parseEpochDay(candidates.last().date)
            firstDay != null && lastDay != null && firstDay > lastDay
        }

        val orderedIndices = if (isDescending) candidates.indices.reversed() else candidates.indices
        val directions = arrayOfNulls<String>(candidates.size)
        var prevBalance: BigDecimal? = openingBalance

        for (idx in orderedIndices) {
            val cand = candidates[idx]
            val inferredDir = resolveDirectionFromBalanceDelta(
                candidate = cand,
                prevBalance = prevBalance,
                sourceType = sourceType
            )
            directions[idx] = inferredDir
            if (cand.runningBalanceBd != null) {
                prevBalance = cand.runningBalanceBd
            }
        }

        var parsedDebitSum = BigDecimal.ZERO
        var parsedCreditSum = BigDecimal.ZERO
        val rawRows = mutableListOf<StatementDraftRow>()

        for (idx in candidates.indices) {
            val cand = candidates[idx]
            val direction = directions[idx] ?: inferDirectionFromNarration(cand.narration, cand.explicitDir, sourceType)
            val amountPaise = toPaiseExact(cand.amountBd) ?: continue
            if (amountPaise <= 0L) continue

            if (direction == "CR") {
                parsedCreditSum = parsedCreditSum.add(cand.amountBd)
            } else {
                parsedDebitSum = parsedDebitSum.add(cand.amountBd)
            }

            val cleaned = StatementNarrationCleaner.clean(cand.narration)
            val draft = StatementDraftRow(
                sourceType = sourceType,
                sourceAccountId = sourceAccountId,
                date = cand.date,
                rawNarration = cand.narration,
                scrubbedNarration = cleaned.scrubbedNarration,
                merchantKey = cleaned.merchantKey,
                displayMerchant = cleaned.displayMerchant,
                referenceNumber = cleaned.referenceNumber,
                amountPaise = amountPaise,
                direction = direction,
                inferredKind = if (direction == "CR") StatementRowKind.INCOME else StatementRowKind.EXPENSE,
                txType = if (direction == "CR") "income" else "expense"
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

        // Optional reconciliation sanity check against statement control totals
        val warnings = mutableListOf<String>()
        if (statementTotalDebit != null && statementTotalCredit != null) {
            val drDiff = parsedDebitSum.subtract(statementTotalDebit).abs()
            val crDiff = parsedCreditSum.subtract(statementTotalCredit).abs()
            if (drDiff > RECONCILE_TOLERANCE || crDiff > RECONCILE_TOLERANCE) {
                warnings.add(
                    "Reconciliation check: parsed DR ${FormatUtils.money(parsedDebitSum.toDouble())} / " +
                        "CR ${FormatUtils.money(parsedCreditSum.toDouble())} vs statement DR " +
                        "${FormatUtils.money(statementTotalDebit.toDouble())} / CR " +
                        "${FormatUtils.money(statementTotalCredit.toDouble())}."
                )
            }
        } else if (openingBalance != null && closingBalance != null) {
            val expectedClosing = openingBalance.add(parsedCreditSum).subtract(parsedDebitSum)
            val closeDiff = expectedClosing.subtract(closingBalance).abs()
            if (closeDiff > RECONCILE_TOLERANCE) {
                warnings.add(
                    "Balance check: computed ${FormatUtils.money(expectedClosing.toDouble())} vs " +
                        "statement closing ${FormatUtils.money(closingBalance.toDouble())} (check merged rows)."
                )
            }
        }

        val deduped = StatementDuplicateMatcher.matchDuplicatesAndPairs(rawRows, existingTransactions)
        return StatementParseResult(
            rows = deduped,
            metadata = metadata,
            skippedLineCount = skipped,
            warnings = warnings
        )
    }

    private data class DecimalMatch(
        val start: Int,
        val end: Int,
        val amountBd: BigDecimal,
        val dirHint: String?
    )

    private fun extractDecimalAmounts(text: String): List<DecimalMatch> {
        return DECIMAL_MONEY_REGEX.findAll(text).mapNotNull { m ->
            val cleanNum = m.groupValues[1].replace(",", "")
            val bd = runCatching { BigDecimal(cleanNum).setScale(2, RoundingMode.HALF_UP) }.getOrNull()
                ?: return@mapNotNull null
            val hint = m.groupValues.getOrNull(2)?.uppercase(Locale.ROOT)?.takeIf { it == "DR" || it == "CR" }
            DecimalMatch(start = m.range.first, end = m.range.last + 1, amountBd = bd, dirHint = hint)
        }.toList()
    }

    /**
     * Parses a dated block into 1 or more [RawParsedCandidate] items.
     * Handles:
     * - Trailing Init.Br integer branch codes (stripped cleanly after each decimal balance)
     * - Stacked rows where 2+ (txnAmount, runningBalance) decimal pairs merged inside one block
     */
    private fun parseTransactionBlock(block: String): List<RawParsedCandidate> {
        val startMatch = LINE_START_DATE_REGEX.matchEntire(block.trim()) ?: return emptyList()
        val baseDate = normalizeDateToYmd(startMatch.groupValues[1]) ?: return emptyList()
        val body = startMatch.groupValues[2].trim()
        if (body.isEmpty()) return emptyList()

        val decimals = extractDecimalAmounts(body)
        if (decimals.isEmpty()) {
            // Legacy fallback when a pasted line uses whole numbers without decimals
            val legacy = TRAILING_AMOUNT_REGEX.find(body) ?: return emptyList()
            val bd = runCatching {
                BigDecimal(legacy.groupValues[1].replace(",", "")).abs().setScale(2, RoundingMode.HALF_UP)
            }.getOrNull() ?: return emptyList()
            if (bd <= BigDecimal.ZERO) return emptyList()
            val narr = cleanBlockNarration(body.substring(0, legacy.range.first))
            if (narr.isEmpty()) return emptyList()
            val hint = legacy.groupValues[2].uppercase(Locale.ROOT).takeIf { it == "DR" || it == "CR" }
            return listOf(RawParsedCandidate(baseDate, narr, bd, null, hint))
        }

        // Single transaction with (txnAmount, runningBalance)
        if (decimals.size == 2 || decimals.size == 3) {
            val txnDec = decimals[decimals.size - 2]
            val balDec = decimals[decimals.size - 1]
            if (txnDec.amountBd <= BigDecimal.ZERO) return emptyList()
            val narr = cleanBlockNarration(body.substring(0, txnDec.start))
            if (narr.isEmpty()) return emptyList()
            return listOf(
                RawParsedCandidate(
                    date = baseDate,
                    narration = narr,
                    amountBd = txnDec.amountBd,
                    runningBalanceBd = balDec.amountBd,
                    explicitDir = txnDec.dirHint ?: balDec.dirHint
                )
            )
        }

        // Single decimal token (e.g. Credit Card PDF line without running balance)
        if (decimals.size == 1) {
            val only = decimals[0]
            if (only.amountBd <= BigDecimal.ZERO) return emptyList()
            val narr = cleanBlockNarration(body.substring(0, only.start))
            if (narr.isEmpty()) return emptyList()
            return listOf(
                RawParsedCandidate(
                    date = baseDate,
                    narration = narr,
                    amountBd = only.amountBd,
                    runningBalanceBd = null,
                    explicitDir = only.dirHint
                )
            )
        }

        // Stacked rows (4+ decimal tokens => split per (txnAmount, runningBalance) pair)
        val out = mutableListOf<RawParsedCandidate>()
        var pairIdx = 0
        var prevEnd = 0
        while (pairIdx + 1 < decimals.size) {
            val txnDec = decimals[pairIdx]
            val balDec = decimals[pairIdx + 1]
            pairIdx += 2

            var slice = body.substring(prevEnd, txnDec.start).trim()
            // Skip any trailing Init.Br branch code left over from the preceding pair
            if (prevEnd > 0) {
                slice = slice.replace(Regex("""^\d{1,5}\s+"""), "").trim()
            }
            var rowDate = baseDate
            val embeddedDate = LINE_START_DATE_REGEX.matchEntire(slice)
            if (embeddedDate != null) {
                val parsed = normalizeDateToYmd(embeddedDate.groupValues[1])
                if (parsed != null) {
                    rowDate = parsed
                    slice = embeddedDate.groupValues[2].trim()
                }
            }
            val narr = cleanBlockNarration(slice)
            prevEnd = balDec.end

            if (txnDec.amountBd > BigDecimal.ZERO && narr.isNotEmpty()) {
                out.add(
                    RawParsedCandidate(
                        date = rowDate,
                        narration = narr,
                        amountBd = txnDec.amountBd,
                        runningBalanceBd = balDec.amountBd,
                        explicitDir = txnDec.dirHint ?: balDec.dirHint
                    )
                )
            }
        }
        return out
    }

    private fun cleanBlockNarration(raw: String): String {
        var text = raw.trim()
        text = TRAILING_BRANCH_CODE_REGEX.replace(text, "").trim()
        text = LEADING_CHQ_REGEX.replace(text, "").trim()
        return text.replace(Regex("""\s+"""), " ").trim(' ', '-', '|')
    }

    private fun resolveDirectionFromBalanceDelta(
        candidate: RawParsedCandidate,
        prevBalance: BigDecimal?,
        sourceType: StatementSourceType
    ): String {
        if (prevBalance != null && candidate.runningBalanceBd != null) {
            val delta = candidate.runningBalanceBd.subtract(prevBalance)
            val diffIfCredit = delta.subtract(candidate.amountBd).abs()
            val diffIfDebit = delta.add(candidate.amountBd).abs()
            when {
                diffIfCredit <= DELTA_TOLERANCE && diffIfDebit > DELTA_TOLERANCE -> return "CR"
                diffIfDebit <= DELTA_TOLERANCE && diffIfCredit > DELTA_TOLERANCE -> return "DR"
            }
        }
        return inferDirectionFromNarration(candidate.narration, candidate.explicitDir, sourceType)
    }

    private fun inferDirectionFromNarration(
        narration: String,
        explicitDir: String?,
        sourceType: StatementSourceType
    ): String {
        if (explicitDir == "CR" || explicitDir == "DR") return explicitDir
        return when {
            KNOWN_DEBIT_REGEX.containsMatchIn(narration) -> "DR"
            KNOWN_CREDIT_REGEX.containsMatchIn(narration) -> "CR"
            sourceType == StatementSourceType.CREDIT_CARD &&
                narration.contains("refund", ignoreCase = true) -> "CR"
            else -> "DR"
        }
    }

    internal fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    out.add(sb.toString().trim())
                    sb.setLength(0)
                }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString().trim())
        return out
    }

    private fun resolveCsvAmountAndDirection(
        cols: List<String>,
        debitCol: Int,
        creditCol: Int,
        amountCol: Int,
        typeCol: Int,
        sourceType: StatementSourceType
    ): Pair<Long, String>? {
        val drPaise = if (debitCol >= 0) parseAmountToPaise(cols.getOrNull(debitCol).orEmpty()) else null
        val crPaise = if (creditCol >= 0) parseAmountToPaise(cols.getOrNull(creditCol).orEmpty()) else null

        if (drPaise != null && drPaise > 0L) return drPaise to "DR"
        if (crPaise != null && crPaise > 0L) return crPaise to "CR"

        if (amountCol >= 0) {
            val rawAmt = cols.getOrNull(amountCol).orEmpty().trim()
            val isNegative = rawAmt.startsWith("-") || (rawAmt.startsWith("(") && rawAmt.endsWith(")"))
            val trailingCr = rawAmt.endsWith("cr", ignoreCase = true)
            val trailingDr = rawAmt.endsWith("dr", ignoreCase = true)
            val amtPaise = parseAmountToPaise(rawAmt) ?: return null
            if (amtPaise <= 0L) return null

            val typeVal = if (typeCol >= 0) cols.getOrNull(typeCol).orEmpty().trim().uppercase(Locale.ROOT) else ""
            val direction = when {
                trailingCr || typeVal == "CR" || typeVal == "CREDIT" || typeVal == "C" -> "CR"
                trailingDr || typeVal == "DR" || typeVal == "DEBIT" || typeVal == "D" -> "DR"
                isNegative -> "DR"
                sourceType == StatementSourceType.CREDIT_CARD -> "DR"
                else -> "DR"
            }
            return amtPaise to direction
        }
        return null
    }

    private fun toPaiseExact(bd: BigDecimal): Long? = runCatching {
        bd.abs().setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
    }.getOrNull()

    internal fun parseAmountToPaise(raw: String): Long? {
        val cleaned = raw
            .replace("₹", "")
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .replace("(", "")
            .replace(")", "")
            .replace(Regex("""(?i)\s*(dr|cr)\.?\s*$"""), "")
            .trim()
            .removePrefix("+")
            .removePrefix("-")
            .trim()

        if (cleaned.isEmpty()) return null
        return runCatching {
            val bd = BigDecimal(cleaned)
                .abs()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
            bd.longValueExact()
        }.getOrNull()
    }

    internal fun normalizeDateToYmd(raw: String): String? {
        val clean = raw.trim().replace(Regex("""\s+"""), " ")
        if (clean.isEmpty()) return null
        val outFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        for (pattern in DATE_FORMATS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
            }.getOrNull()
            if (parsed != null) return outFmt.format(parsed)
        }
        return null
    }

    private fun extractMetadataFromText(text: String, sourceType: StatementSourceType): StatementMetadata {
        val dueDate = DUE_DATE_META_REGEX.find(text)?.groupValues?.getOrNull(1)?.let(::normalizeDateToYmd)
        val totalDue = TOTAL_DUE_META_REGEX.find(text)?.groupValues?.getOrNull(1)?.let(::parseAmountToPaise)
        val minDue = MIN_DUE_META_REGEX.find(text)?.groupValues?.getOrNull(1)?.let(::parseAmountToPaise)
        return StatementMetadata(
            sourceType = sourceType,
            dueDate = dueDate,
            totalDuePaise = totalDue,
            minimumDuePaise = minDue
        )
    }

    private fun looksLikeHeaderOrFooter(line: String): Boolean {
        val lower = line.lowercase(Locale.ROOT)
        return lower.startsWith("page ") ||
            lower.contains("page ") && lower.contains(" of ") ||
            lower.contains("end of statement") ||
            lower.contains("computer generated") ||
            lower.startsWith("tran date") ||
            lower.startsWith("date narration") ||
            lower.startsWith("txn date description") ||
            lower.contains("particulars") && lower.contains("debit") && lower.contains("balance") ||
            lower.startsWith("statement of account") ||
            lower.startsWith("joint holder") ||
            lower.startsWith("customer id") ||
            lower.startsWith("ifsc code") ||
            lower.startsWith("micr code") ||
            lower.startsWith("branch address") ||
            lower.startsWith("registered mobile") ||
            lower.startsWith("nominee registered") ||
            lower.startsWith("account no")
    }
}
