package com.example.domain.statement

import android.net.Uri
import com.example.data.AccountEntity
import com.example.data.TransactionEntity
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
 * arithmetic (RoundingMode.HALF_UP). Never crashes on malformed rows.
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

    private val LINE_START_DATE_REGEX = Regex(
        """^\s*(\d{4}-\d{2}-\d{2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4}|\d{1,2}[\s\-][A-Za-z]{3}[\s\-]\d{2,4})\s+(.+)$"""
    )
    private val TRAILING_AMOUNT_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(dr|cr)?\.?\s*$"""
    )
    private val DUE_DATE_META_REGEX = Regex(
        """(?i)(?:payment\s+due\s+date|due\s+date)\s*[:\-]?\s*(\d{4}-\d{2}-\d{2}|\d{1,2}[/\-]\d{1,2}[/\-]\d{2,4}|\d{1,2}[\s\-][A-Za-z]{3}[\s\-]\d{2,4})"""
    )
    private val TOTAL_DUE_META_REGEX = Regex(
        """(?i)total\s+amount\s+due\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )
    private val MIN_DUE_META_REGEX = Regex(
        """(?i)(?:minimum|min\.?)\s+amount\s+due\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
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

        // Find header row in first 10 non-blank lines (banks often place account summary rows above header)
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

        val dateCol = headers.indexOfFirst { it == "txn date" || it == "transaction date" || it == "date" }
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
     * Heuristic line parser for extracted bank/credit card PDF text supporting
     * multi-line narration continuation and summary metadata extraction.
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
        val lines = rawText.replace('\r', '\n').lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.isEmpty()) {
            return StatementParseResult(
                rows = emptyList(),
                metadata = metadata,
                warnings = listOf("No readable text found in statement.")
            )
        }

        // Collapse multi-line narrations onto the dated line above when appropriate
        val groupedLines = mutableListOf<String>()
        for (line in lines) {
            if (LINE_START_DATE_REGEX.matches(line)) {
                groupedLines.add(line)
            } else if (groupedLines.isNotEmpty() && !looksLikeHeaderOrFooter(line)) {
                val prev = groupedLines.last()
                if (!TRAILING_AMOUNT_REGEX.containsMatchIn(prev) || TRAILING_AMOUNT_REGEX.containsMatchIn(line)) {
                    groupedLines[groupedLines.lastIndex] = "$prev $line"
                }
            }
        }

        val rawRows = mutableListOf<StatementDraftRow>()
        var skipped = 0

        for (entry in groupedLines) {
            val match = LINE_START_DATE_REGEX.matchEntire(entry)
            if (match == null) {
                skipped++
                continue
            }
            val dateStr = normalizeDateToYmd(match.groupValues[1])
            val rest = match.groupValues[2].trim()
            if (dateStr == null || rest.isBlank()) {
                skipped++
                continue
            }

            val amtMatch = TRAILING_AMOUNT_REGEX.find(rest)
            if (amtMatch == null) {
                skipped++
                continue
            }
            val amountPaise = parseAmountToPaise(amtMatch.groupValues[1])
            if (amountPaise == null || amountPaise <= 0L) {
                skipped++
                continue
            }
            val dirHint = amtMatch.groupValues[2].uppercase(Locale.ROOT)
            val narration = rest.substring(0, amtMatch.range.first).trim()
            if (narration.isBlank()) {
                skipped++
                continue
            }

            val direction = when {
                dirHint == "CR" -> "CR"
                dirHint == "DR" -> "DR"
                sourceType == StatementSourceType.CREDIT_CARD &&
                    narration.contains("refund", ignoreCase = true) -> "CR"
                sourceType == StatementSourceType.CREDIT_CARD &&
                    narration.contains("cashback", ignoreCase = true) -> "CR"
                sourceType == StatementSourceType.CREDIT_CARD &&
                    narration.contains("payment received", ignoreCase = true) -> "CR"
                else -> "DR"
            }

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
        return StatementParseResult(
            rows = deduped,
            metadata = metadata,
            skippedLineCount = skipped
        )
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
            lower.contains("end of statement") ||
            lower.contains("computer generated") ||
            lower.contains("date narration") ||
            lower.contains("txn date description")
    }
}
