package com.example.domain.statement

import com.example.domain.SmartSmsParser
import java.util.Locale

data class CleanedNarration(
    val scrubbedNarration: String,
    val merchantKey: String,
    val displayMerchant: String,
    val referenceNumber: String?
)

/**
 * Narration cleaner and privacy scrubber for bank & credit card statements.
 * Reuses [SmartSmsParser.extractReferenceNumber] directly and strips sensitive
 * identifiers (card numbers, account runs, UTR/RRN, IFSC, phones, emails, UPI handles)
 * so scrubbed narrations are safe for display and optional future AI suggestions.
 */
object StatementNarrationCleaner {

    private val RAIL_PREFIX_REGEX = Regex(
        """(?i)\b(?:upi|imps|neft|rtgs|pos|ecom|bil|ach|nach|mmt|tpt|wdl|dep|dr|cr|inb|mb|atm|card)\s*[/:\-]\s*"""
    )
    private val PAYMENT_NOISE_TOKENS = Regex(
        """(?i)\b(?:upi|imps|neft|rtgs|pos|ecom|bil|ach|nach|mmt|tpt|dr|cr|pay|payment|to|from|by|at|on|via|ref|utr|rrn|txn|transaction|trf|transfer|p2a|p2m|vpa|ok)\b"""
    )
    // Email / UPI VPA handle: keep non-numeric readable prefix before '@', drop bank handle
    private val EMAIL_OR_VPA_REGEX = Regex("""([A-Za-z0-9._%+\-]+)@[A-Za-z0-9.\-]+""")
    // IFSC code (e.g. HDFC0001234, SBIN0004321)
    private val IFSC_REGEX = Regex("""(?i)\b[A-Z]{4}0[A-Z0-9]{6}\b""")
    // Masked card / account fragments (e.g. XXXX 1234, **4321, XX9876)
    private val MASKED_CARD_REGEX = Regex("""(?i)(?:\b(?:x{2,}|\*{2,}|#+)[\s\-]*\d{3,6}\b|\b\d{4}[\s\-]*[x*]{4,}[\s\-]*\d{4}\b)""")
    // Phone numbers (+91 / 91 followed by 10 digits or standalone 10-digit Indian mobile starting 6-9)
    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?91[\s\-]?)?[6-9]\d{9}(?!\d)""")
    // Long numeric runs (UTR / RRN / full card numbers: 10..20 digits, including grouped 4-4-4-4)
    private val GROUPED_CARD_REGEX = Regex("""(?<!\d)\d{4}[\s\-]\d{4}[\s\-]\d{4}(?:[\s\-]\d{4})?(?!\d)""")
    private val LONG_DIGITS_REGEX = Regex("""(?<!\d)\d{8,22}(?!\d)""")
    // Fallback UTR/RRN extractor when narration uses raw slash-delimited bank format (e.g. UPI/432112345678/...)
    private val SLASH_UTR_REGEX = Regex("""(?:^|[/\-\s])(\d{10,18})(?:$|[/\-\s])""")
    // Inline punctuation cleanup
    private val SEP_REGEX = Regex("""[/\\|_*:;,]+""")
    private val NON_ALPHA_NUM_SPACE = Regex("""[^A-Za-z0-9\s&'.-]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val KEY_COLLAPSE_REGEX = Regex("""[^a-z0-9]+""")

    fun clean(rawNarration: String): CleanedNarration {
        val original = rawNarration.replace('\n', ' ').replace('\r', ' ').trim()
        if (original.isEmpty()) {
            return CleanedNarration(
                scrubbedNarration = "",
                merchantKey = "",
                displayMerchant = "Unknown",
                referenceNumber = null
            )
        }

        // Reuse existing SmartSmsParser reference extractor locally (never sent to AI)
        val extractedRef = SmartSmsParser.extractReferenceNumber(original)
            ?: SLASH_UTR_REGEX.find(original)?.groupValues?.getOrNull(1)

        var text = original
        // 1. Replace email / UPI VPAs: keep readable non-numeric local part (e.g. swiggy@okicici -> swiggy)
        text = EMAIL_OR_VPA_REGEX.replace(text) { m ->
            val local = m.groupValues[1]
            val lettersOnly = local.count { it.isLetter() }
            if (lettersOnly >= 3 && !local.contains('.') || (lettersOnly >= 3 && !isLikelyEmailLocal(m.value))) {
                " ${local.replace('.', ' ')} "
            } else {
                " "
            }
        }
        // 2. Strip IFSC, masked cards, grouped cards, phone numbers, and long UTR/RRN/account digit runs
        text = IFSC_REGEX.replace(text, " ")
        text = MASKED_CARD_REGEX.replace(text, " ")
        text = GROUPED_CARD_REGEX.replace(text, " ")
        text = PHONE_REGEX.replace(text, " ")
        text = LONG_DIGITS_REGEX.replace(text, " ")
        // 3. Strip payment rail prefixes (UPI/, IMPS/, NEFT/, RTGS/, POS/, ECOM/, BIL/, ACH/)
        text = RAIL_PREFIX_REGEX.replace(text, " ")
        // 4. Normalize separators & punctuation
        text = SEP_REGEX.replace(text, " ")
        text = NON_ALPHA_NUM_SPACE.replace(text, " ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()

        val scrubbed = text.trim(' ', '-', '.', '\'')

        // Build merchant candidate by stripping standalone noise tokens & pure short numbers
        val merchantTokens = scrubbed
            .split(' ')
            .map { it.trim('-', '.', '\'') }
            .filter { tok ->
                tok.isNotEmpty() &&
                    !tok.all { ch -> ch.isDigit() } &&
                    !PAYMENT_NOISE_TOKENS.matches(tok)
            }

        val displayBase = merchantTokens
            .take(4)
            .joinToString(" ")
            .ifBlank { scrubbed.take(36) }
            .ifBlank { "Transaction" }

        val displayMerchant = displayBase
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.length <= 3 && word.all { it.isUpperCase() }) word
                else word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }

        val merchantKey = KEY_COLLAPSE_REGEX.replace(
            merchantTokens.take(3).joinToString(" ").lowercase(Locale.ROOT),
            ""
        ).ifBlank {
            KEY_COLLAPSE_REGEX.replace(scrubbed.lowercase(Locale.ROOT), "").take(24)
        }

        return CleanedNarration(
            scrubbedNarration = scrubbed.ifBlank { displayMerchant },
            merchantKey = merchantKey,
            displayMerchant = displayMerchant,
            referenceNumber = extractedRef
        )
    }

    /**
     * Groups unmatched draft rows by (merchantKey, direction) so Step 2 can send
     * 1 entry per unique unknown merchant to Gemini instead of hundreds of rows.
     */
    fun groupUnmatchedMerchants(rows: List<StatementDraftRow>): List<UniqueMerchantGroup> {
        return rows
            .filter {
                it.inferredKind != StatementRowKind.NON_TRANSACTION_SUMMARY &&
                    it.triageBucket == StatementTriageBucket.NEEDS_REVIEW &&
                    it.matchedRuleId == null &&
                    it.merchantKey.isNotBlank()
            }
            .groupBy { it.merchantKey to it.direction }
            .map { (keyPair, groupedRows) ->
                val sample = groupedRows.first()
                UniqueMerchantGroup(
                    merchantKey = keyPair.first,
                    displayName = sample.displayMerchant,
                    sampleNarration = sample.scrubbedNarration,
                    direction = keyPair.second,
                    count = groupedRows.size,
                    totalAmountPaise = groupedRows.sumOf { it.amountPaise },
                    rowIds = groupedRows.map { it.rowId }
                )
            }
            .sortedWith(
                compareByDescending<UniqueMerchantGroup> { it.count }
                    .thenByDescending { it.totalAmountPaise }
            )
    }

    private fun isLikelyEmailLocal(fullMatch: String): Boolean {
        val domain = fullMatch.substringAfter('@', "").lowercase(Locale.ROOT)
        return domain.contains('.')
    }
}
