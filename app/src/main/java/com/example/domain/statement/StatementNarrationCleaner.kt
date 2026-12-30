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
 * identifiers (card numbers, account runs, UTR/RRN, IFSC, phones, emails, UPI handles),
 * Axis/Indian bank UPI prefixes, "/Paid ..." markers, and trailing bank suffixes.
 */
object StatementNarrationCleaner {

    private val UPI_PREFIX_REGEX = Regex(
        """(?i)\bupi\s*/\s*(?:p2m|p2a|cr|dr)\s*/\s*(?:\d+\s*/\s*)?"""
    )
    private val RAIL_PREFIX_REGEX = Regex(
        """(?i)\b(?:upi|imps|neft|rtgs|pos|ecom|bil|ach|nach|mmt|tpt|wdl|dep|dr|cr|inb|mb|atm|card)\s*[/:\-]\s*"""
    )
    private val PAID_MARKER_REGEX = Regex(
        """(?i)(?:/|\s)\s*paid\s+(?:i|v|s|via|on|by|to|through|using|from)\b[^/]*"""
    )
    private val TRAILING_BANK_SUFFIX_REGEX = Regex(
        """(?i)(?:/|\s)+\b(?:hdfc|icici|axis|sbi|state bank(?: of india)?|kotak(?: mahindra)?|yes bank|indusind|canara|federal|bank of baroda|idfc(?: first)?|punjab national|union bank|paytm payments|airtel payments|jio payments|yesb|utib|kkbk|icic|hdfc|sbin|fdrl|cnrb|barb|idfb|punb)(?:\s+bank(?:\s+ltd\.?)?)?\s*$"""
    )
    private val NOT_ELIGIBLE_NOISE_REGEX = Regex(
        """(?i)\bnot\s+eligible\s+for\s+nre\b|\bprivate\s+limited\b|\bpvt\.?\s*ltd\.?\b"""
    )
    private val PAYMENT_NOISE_TOKENS = Regex(
        """(?i)\b(?:upi|imps|neft|rtgs|pos|ecom|bil|ach|nach|mmt|tpt|dr|cr|pay|payment|paid|to|from|by|at|on|via|ref|utr|rrn|txn|transaction|trf|transfer|p2a|p2m|vpa|ok|bank|ltd|limited|private|pvt)\b"""
    )
    private val SB_INT_PD_REGEX = Regex("""(?i)\bsb\s*:\s*[^:\s]*\s*:\s*int\.?\s*pd\b|\bint\.?\s*pd\b""")
    private val EPFO_REGEX = Regex("""(?i)\bach[\s/\-]*cr[\s/\-]*payment\s+from\s+epfo\b|\bepfo\b""")
    private val AVG_BAL_CHGS_REGEX = Regex("""(?i)\bavg\s+bal\s+chg\w*\b""")
    private val DEBIT_CARD_ANNUAL_REGEX = Regex("""(?i)\bdebit\s+card\s+annual\s+ch\w*\b""")
    private val CHGS_INCL_GST_REGEX = Regex("""(?i)\bchgs?\s+incl\s+gst\b""")

    private val EMAIL_OR_VPA_REGEX = Regex("""([A-Za-z0-9._%+\-]+)@[A-Za-z0-9.\-]+""")
    private val IFSC_REGEX = Regex("""(?i)\b[A-Z]{4}0[A-Z0-9]{6}\b""")
    private val MASKED_CARD_REGEX = Regex("""(?i)(?:\b(?:x{2,}|\*{2,}|#+)[\s\-]*\d{3,6}\b|\b\d{4}[\s\-]*[x*]{4,}[\s\-]*\d{4}\b)""")
    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?91[\s\-]?)?[6-9]\d{9}(?!\d)""")
    private val GROUPED_CARD_REGEX = Regex("""(?<!\d)\d{4}[\s\-]\d{4}[\s\-]\d{4}(?:[\s\-]\d{4})?(?!\d)""")
    private val LONG_DIGITS_REGEX = Regex("""(?<!\d)\d{8,22}(?!\d)""")
    private val SLASH_UTR_REGEX = Regex("""(?:^|[/\-\s])(\d{10,18})(?:$|[/\-\s])""")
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

        // Friendly clear names for common Indian bank charges & credits
        val friendlyBankLabel = when {
            SB_INT_PD_REGEX.containsMatchIn(original) -> "Bank Interest"
            EPFO_REGEX.containsMatchIn(original) -> "EPFO Credit"
            DEBIT_CARD_ANNUAL_REGEX.containsMatchIn(original) -> "Debit Card Annual Charges"
            AVG_BAL_CHGS_REGEX.containsMatchIn(original) -> "Avg Balance Charges"
            CHGS_INCL_GST_REGEX.containsMatchIn(original) -> "Bank Charges Incl GST"
            else -> null
        }

        var text = original
        // 1. Strip UPI/P2M/<ref>/ and UPI/P2A/<ref>/ wrappers + "/Paid i|v|s/..." tails
        text = UPI_PREFIX_REGEX.replace(text, " ")
        text = PAID_MARKER_REGEX.replace(text, " ")
        text = NOT_ELIGIBLE_NOISE_REGEX.replace(text, " ")
        // 2. Replace email / UPI VPAs: keep readable non-numeric local part (e.g. swiggy@okicici -> swiggy)
        text = EMAIL_OR_VPA_REGEX.replace(text) { m ->
            val local = m.groupValues[1]
            val lettersOnly = local.count { it.isLetter() }
            if (lettersOnly >= 3 && !local.contains('.') || (lettersOnly >= 3 && !isLikelyEmailLocal(m.value))) {
                " ${local.replace('.', ' ')} "
            } else {
                " "
            }
        }
        // 3. Strip IFSC, masked cards, grouped cards, phone numbers, and long UTR/RRN/account digit runs
        text = IFSC_REGEX.replace(text, " ")
        text = MASKED_CARD_REGEX.replace(text, " ")
        text = GROUPED_CARD_REGEX.replace(text, " ")
        text = PHONE_REGEX.replace(text, " ")
        text = LONG_DIGITS_REGEX.replace(text, " ")
        // 4. Strip trailing bank names & payment rail prefixes
        text = TRAILING_BANK_SUFFIX_REGEX.replace(text, " ")
        text = RAIL_PREFIX_REGEX.replace(text, " ")
        // 5. Normalize separators & punctuation
        text = SEP_REGEX.replace(text, " ")
        text = NON_ALPHA_NUM_SPACE.replace(text, " ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        text = TRAILING_BANK_SUFFIX_REGEX.replace(text, " ").trim()

        val scrubbed = text.trim(' ', '-', '.', '\'')

        val merchantTokens = scrubbed
            .split(' ')
            .map { it.trim('-', '.', '\'') }
            .filter { tok ->
                tok.isNotEmpty() &&
                    !tok.all { ch -> ch.isDigit() } &&
                    !PAYMENT_NOISE_TOKENS.matches(tok)
            }

        val displayBase = friendlyBankLabel ?: merchantTokens
            .take(4)
            .joinToString(" ")
            .ifBlank { scrubbed.take(36) }
            .ifBlank { "Transaction" }

        val displayMerchant = friendlyBankLabel ?: displayBase
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.length <= 4 && word.all { it.isUpperCase() }) word
                else word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }

        val keyBase = friendlyBankLabel ?: merchantTokens.take(3).joinToString(" ")
        val merchantKey = KEY_COLLAPSE_REGEX.replace(
            keyBase.lowercase(Locale.ROOT),
            ""
        ).ifBlank {
            KEY_COLLAPSE_REGEX.replace(scrubbed.lowercase(Locale.ROOT), "").take(24)
        }

        return CleanedNarration(
            scrubbedNarration = friendlyBankLabel ?: scrubbed.ifBlank { displayMerchant },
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
