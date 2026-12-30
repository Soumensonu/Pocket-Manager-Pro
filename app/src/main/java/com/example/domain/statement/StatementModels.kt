package com.example.domain.statement

import java.util.UUID

enum class StatementSourceType {
    BANK,
    CREDIT_CARD
}

enum class MerchantRuleMode {
    AUTO,
    ALWAYS_ASK
}

enum class StatementTriageBucket {
    READY_RULE,
    AI_SUGGESTED,
    NEEDS_REVIEW
}

enum class StatementRowKind {
    EXPENSE,
    INCOME,
    TRANSFER,
    REFUND,
    CASHBACK,
    CARD_BILL_PAYMENT,
    FEE_OR_INTEREST,
    EMI_REVIEW,
    NON_TRANSACTION_SUMMARY
}

data class MerchantRule(
    val id: String = UUID.randomUUID().toString(),
    val pattern: String,
    val displayName: String,
    val mode: MerchantRuleMode = MerchantRuleMode.AUTO,
    val txType: String = "expense", // "expense", "income", "transfer"
    val categoryId: Int? = null,
    val toAccountId: Int? = null,
    val feeKind: String? = null, // "card_fee", "loan_interest", "late_fee", "card_bill_payment" or null
    val markRefund: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

data class StatementDraftRow(
    val rowId: String = UUID.randomUUID().toString(),
    val sourceType: StatementSourceType,
    val sourceAccountId: Int,
    val date: String, // YYYY-MM-DD
    val rawNarration: String,
    val scrubbedNarration: String,
    val merchantKey: String,
    val displayMerchant: String,
    val referenceNumber: String? = null, // Kept locally only for dedup; never sent to AI
    val amountPaise: Long,
    val direction: String, // "DR" or "CR"
    val inferredKind: StatementRowKind,
    val txType: String, // "expense", "income", "transfer"
    val toAccountId: Int? = null,
    val categoryId: Int? = null,
    val feeKind: String? = null,
    val note: String = "",
    val triageBucket: StatementTriageBucket = StatementTriageBucket.NEEDS_REVIEW,
    val matchedRuleId: String? = null,
    val confidence: String = "low", // "high", "medium", "low"
    val isDuplicateSuspect: Boolean = false,
    val duplicateReason: String? = null,
    val crossStatementPairRowId: String? = null,
    val selected: Boolean = true
)

data class UniqueMerchantGroup(
    val merchantKey: String,
    val displayName: String,
    val sampleNarration: String,
    val direction: String,
    val count: Int,
    val totalAmountPaise: Long,
    val rowIds: List<String>
)

data class StatementMetadata(
    val sourceType: StatementSourceType,
    val dueDate: String? = null, // YYYY-MM-DD
    val totalDuePaise: Long? = null,
    val minimumDuePaise: Long? = null
)

data class ImportedStatementBatchIds(
    val transactionIds: List<Int> = emptyList(),
    val reminderIds: List<Int> = emptyList()
) {
    val isEmpty: Boolean
        get() = transactionIds.isEmpty() && reminderIds.isEmpty()
}

data class StatementParseResult(
    val rows: List<StatementDraftRow>,
    val metadata: StatementMetadata,
    val skippedLineCount: Int = 0,
    val warnings: List<String> = emptyList()
)

sealed interface PdfExtractResult {
    data class Success(
        val text: String,
        val pageCount: Int = 1,
        val truncated: Boolean = false
    ) : PdfExtractResult
    data class ScannedOrEmpty(
        val pageCount: Int = 0,
        val extractedChars: Int = 0
    ) : PdfExtractResult
    data object PasswordRequired : PdfExtractResult
    data object InvalidPassword : PdfExtractResult
    data class Error(val message: String) : PdfExtractResult
}
