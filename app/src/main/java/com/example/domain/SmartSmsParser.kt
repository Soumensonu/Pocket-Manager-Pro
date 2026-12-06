package com.example.domain

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.DetectedPaymentEntity
import com.example.data.PocketDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class ParsedPaymentMessage(
    val type: String, // "income" or "expense"
    val amount: Double,
    val partyOrMerchant: String,
    val accountHint: String?,
    val rawText: String
)

object SmartSmsParser {
    private val AMOUNT_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr|usd|\$|tk\.?|bdt)\s*([0-9,]+(?:\.[0-9]{1,2})?)|([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:₹|rs\.?|inr)"""
    )
    private val DEBIT_KEYWORDS = Regex("""(?i)\b(debited|spent|paid|sent|withdrawn|purchase|charged|deducted|dr|transfer to)\b""")
    private val CREDIT_KEYWORDS = Regex("""(?i)\b(credited|received|deposited|refund|cashback|added|cr|transfer from)\b""")
    private val MERCHANT_REGEX = Regex("""(?i)(?:to|at|from|by|towards|info:?|vpa)\s+([A-Za-z0-9@._\-\s]{2,28}?)(?:\s+on|\s+ref|\s+utr|\s+txn|\.|$)""")
    private val ACCOUNT_HINT_REGEX = Regex("""(?i)(?:a/c|acct|account|card|upi|xx+|\*\*+)\s*([0-9xX*]{3,8})""")

    fun parsePaymentText(rawText: String, senderOrApp: String = "Bank / UPI"): ParsedPaymentMessage? {
        val clean = rawText.trim().replace("\n", " ")
        if (clean.length < 8) return null

        val hasDebit = DEBIT_KEYWORDS.containsMatchIn(clean)
        val hasCredit = CREDIT_KEYWORDS.containsMatchIn(clean)
        if (!hasDebit && !hasCredit) return null

        val match = AMOUNT_REGEX.find(clean) ?: return null
        val numStr = (match.groupValues[1].ifBlank { match.groupValues[2] }).replace(",", "")
        val amount = numStr.toDoubleOrNull() ?: return null
        if (amount <= 0.0) return null

        val type = if (hasCredit && !hasDebit) "income" else "expense"

        val merchantMatch = MERCHANT_REGEX.find(clean)
        val rawParty = merchantMatch?.groupValues?.getOrNull(1)?.trim()
            ?.replace(Regex("""(?i)\b(upi|ref|no|utr|id)\b.*"""), "")
            ?.trim()
            ?.takeIf { it.length >= 2 }
            ?: senderOrApp

        val partyCapitalized = rawParty.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val accHint = ACCOUNT_HINT_REGEX.find(clean)?.groupValues?.getOrNull(1)

        return ParsedPaymentMessage(
            type = type,
            amount = amount,
            partyOrMerchant = partyCapitalized,
            accountHint = accHint,
            rawText = clean
        )
    }
}

class PaymentNotificationListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: ""
        // Ignore our own app notifications
        if (pkg == applicationContext.packageName) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        val combined = "$title $text".trim()
        val parsed = SmartSmsParser.parsePaymentText(combined, title.ifBlank { "UPI / Bank Alert" }) ?: return

        scope.launch {
            try {
                val dao = PocketDatabase.getInstance(applicationContext).pocketDao()
                val existing = dao.getDetectedPaymentsList()
                // Deduplicate identical messages within 2 minutes
                val now = System.currentTimeMillis()
                val isDuplicate = existing.any {
                    it.amount == parsed.amount &&
                        it.rawMessage == parsed.rawText &&
                        (now - it.receivedAt) < 120_000L
                }
                if (!isDuplicate) {
                    dao.insertDetectedPayment(
                        DetectedPaymentEntity(
                            senderOrApp = title.ifBlank { pkg.substringAfterLast('.') },
                            rawMessage = parsed.rawText,
                            detectedType = parsed.type,
                            amount = parsed.amount,
                            partyOrMerchant = parsed.partyOrMerchant,
                            accountHint = parsed.accountHint,
                            date = FormatUtils.todayStr()
                        )
                    )
                }
            } catch (_: Exception) {
            }
        }
    }
}
