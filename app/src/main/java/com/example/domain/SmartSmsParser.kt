package com.example.domain

import android.Manifest
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.DetectedPaymentEntity
import com.example.data.PocketDatabase
import com.example.widget.PocketWidgetUpdater
import com.example.data.TransactionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

data class ParsedPaymentMessage(
    val type: String, // "income" or "expense"
    val amount: Double,
    val partyOrMerchant: String,
    val accountHint: String?,
    val rawText: String
)

/**
 * Preferences & live permission status helper for the Auto Payment Detector.
 */
object AutoPaymentDetectorConfig {
    private const val PREFS_NAME = "pocket_auto_payment_prefs"
    private const val KEY_ENABLED = "auto_detector_enabled"
    private const val KEY_AUTO_LOG = "auto_detector_auto_log"

    fun isDetectorEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setDetectorEnabled(context: Context, enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isAutoLogEnabled(@Suppress("UNUSED_PARAMETER") context: Context): Boolean {
        // Silent auto-entry is permanently disabled: all detected SMS must pass through the Pending SMS Review Queue.
        return false
    }

    fun setAutoLogEnabled(context: Context, @Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AUTO_LOG, false).apply()
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val appCtx = context.applicationContext
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(appCtx)
        if (enabledPackages.contains(appCtx.packageName)) return true
        val flat = Settings.Secure.getString(appCtx.contentResolver, "enabled_notification_listeners")
            .orEmpty()
        val expectedComponent = ComponentName(appCtx, PaymentNotificationListenerService::class.java)
        return flat.contains(expectedComponent.flattenToString()) ||
            flat.contains(expectedComponent.flattenToShortString())
    }

    fun hasSmsPermissions(context: Context): Boolean {
        val appCtx = context.applicationContext
        val receiveGranted = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        return receiveGranted && readGranted
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }
}

/**
 * Thread-safe, persistent deduplicator that blocks duplicate bank SMS / notification bursts
 * across NotificationListenerService updates, group summaries, and SMS_RECEIVED broadcasts.
 */
object AutoPaymentDeduplicator {
    private const val PREFS_NAME = "pocket_auto_payment_dedup"
    private const val KEY_FINGERPRINTS = "fingerprints_v2"
    private const val KEY_SEMANTIC = "semantic_window_v2"
    private const val KEY_NOTIF_KEYS = "notif_keys_v2"

    private const val CONTENT_HASH_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours
    private const val SEMANTIC_WINDOW_MS = 5L * 60L * 1000L        // 5 minutes
    private const val NOTIF_KEY_TTL_MS = 10L * 60L * 1000L         // 10 minutes
    private const val MAX_STORED_ENTRIES = 250

    private val lock = Any()

    /**
     * Atomically checks whether this event is a duplicate and records its hashes if new.
     * Must be called synchronously BEFORE launching async Room writes to eliminate race conditions.
     *
     * @return true if this is a brand-new payment event that should be ingested; false if duplicate.
     */
    fun checkAndMarkIfNew(
        context: Context,
        parsed: ParsedPaymentMessage,
        senderOrApp: String,
        eventTimeMillis: Long,
        notifKeyAndPostTime: String? = null
    ): Boolean {
        val now = System.currentTimeMillis()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val normalizedBody = normalizeForFingerprint(parsed.rawText)
        val amountFormatted = String.format(Locale.US, "%.2f", parsed.amount)
        val accClean = parsed.accountHint.orEmpty().filter { it.isDigit() }.takeLast(4)
        val cleanParty = normalizeToken(parsed.partyOrMerchant)
        val cleanSender = normalizeToken(senderOrApp)
        val refClean = SmartSmsParser.extractReferenceNumber(parsed.rawText)?.let(::normalizeToken)

        // Layer 1: Exact Notification key + postTime + body hash (catches rapid OS notification re-posts)
        val notifHash = notifKeyAndPostTime?.takeIf { it.isNotBlank() }?.let {
            sha256("$it|$normalizedBody")
        }

        // Layer 2: Deterministic Content Fingerprint (SHA-256 of type + amount + accountLast4 + cleaned body)
        val contentHash = sha256(
            "${parsed.type}|$amountFormatted|$accClean|${normalizedBody.take(160)}"
        )

        // Layer 2b: 24-hour Reference / UTR / RRN fingerprint (catches SMS + Gmail email alerts arriving hours apart)
        val refHash = refClean?.takeIf { it.length >= 6 }?.let {
            "ref|${parsed.type}|$amountFormatted|$it"
        }

        // Layer 3: Cross-Channel 5-Minute Semantic Signatures
        // Catches SMS_RECEIVED + NotificationListenerService + GPay/PhonePe/Navi + Bank SMS/Email for the same payment.
        val semanticKeys = buildList {
            // Exact amount + type + account last-4 (strongest cross-channel match when bank SMS & notif/email both fire)
            if (accClean.length >= 3 && refClean == null) {
                add("acc|${parsed.type}|$amountFormatted|$accClean")
            }
            // Exact amount + type + merchant/party (catches UPI app notif + Bank SMS mentioning same merchant)
            if (cleanParty.length >= 3 && refClean == null) {
                add("party|${parsed.type}|$amountFormatted|$cleanParty")
            }
            // Exact amount + type + sender (catches Messaging/Email app updating text/summary for same sender)
            if (cleanSender.length >= 3 && refClean == null) {
                add("sender|${parsed.type}|$amountFormatted|$cleanSender")
            }
            // Exact amount + type + normalized body prefix (catches minor suffix/truncation differences)
            if (normalizedBody.length >= 12) {
                add("body|${parsed.type}|$amountFormatted|${sha256(normalizedBody.take(48)).take(16)}")
            }
            // Fallback strict 90-second amount+type guard when SMS & notification have completely different sender titles
            // (skipped if an explicit unique UPI/UTR ref was extracted so back-to-back payments aren't blocked)
            if (refClean == null) {
                add("burst|${parsed.type}|$amountFormatted")
            }
        }

        synchronized(lock) {
            val notifMap = loadTimestampMap(prefs.getString(KEY_NOTIF_KEYS, null), now, NOTIF_KEY_TTL_MS)
            val contentMap = loadTimestampMap(prefs.getString(KEY_FINGERPRINTS, null), now, CONTENT_HASH_TTL_MS)
            val semanticMap = loadTimestampMap(prefs.getString(KEY_SEMANTIC, null), now, SEMANTIC_WINDOW_MS)

            // 1. Check Notification instance hash
            if (notifHash != null) {
                val prev = notifMap[notifHash]
                if (prev != null && (now - prev) < NOTIF_KEY_TTL_MS) {
                    return false
                }
            }

            // 2. Check 24-hour deterministic content fingerprint
            val prevContent = contentMap[contentHash]
            if (prevContent != null && (now - prevContent) < CONTENT_HASH_TTL_MS) {
                return false
            }

            // 2b. Check 24-hour explicit transaction reference / UTR / RRN fingerprint
            if (refHash != null) {
                val prevRef = contentMap[refHash]
                if (prevRef != null && (now - prevRef) < CONTENT_HASH_TTL_MS) {
                    return false
                }
            }

            // 3. Check 5-minute cross-channel semantic window (and 90-second identical-amount burst window)
            for (key in semanticKeys) {
                val prevTs = semanticMap[key] ?: continue
                val window = if (key.startsWith("burst|")) 90_000L else SEMANTIC_WINDOW_MS
                if ((now - prevTs) < window) {
                    return false
                }
            }

            // Record all fingerprints atomically so concurrent callbacks immediately see them
            val stamp = maxOf(now, eventTimeMillis).coerceAtMost(now + 60_000L)
            if (notifHash != null) {
                notifMap[notifHash] = stamp
            }
            contentMap[contentHash] = stamp
            if (refHash != null) {
                contentMap[refHash] = stamp
            }
            for (key in semanticKeys) {
                semanticMap[key] = stamp
            }

            prefs.edit()
                .putString(KEY_NOTIF_KEYS, serializeTimestampMap(notifMap))
                .putString(KEY_FINGERPRINTS, serializeTimestampMap(contentMap))
                .putString(KEY_SEMANTIC, serializeTimestampMap(semanticMap))
                .apply()

            return true
        }
    }

    private fun loadTimestampMap(rawJson: String?, now: Long, ttlMs: Long): MutableMap<String, Long> {
        val result = LinkedHashMap<String, Long>()
        if (rawJson.isNullOrBlank()) return result
        try {
            val obj = JSONObject(rawJson)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ts = obj.optLong(k, 0L)
                if (ts > 0L && (now - ts) < ttlMs) {
                    result[k] = ts
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun serializeTimestampMap(map: MutableMap<String, Long>): String {
        val entries = if (map.size > MAX_STORED_ENTRIES) {
            map.entries.sortedByDescending { it.value }.take(MAX_STORED_ENTRIES)
        } else {
            map.entries
        }
        val obj = JSONObject()
        for ((k, v) in entries) {
            obj.put(k, v)
        }
        return obj.toString()
    }

    private fun normalizeForFingerprint(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("""(?:avl\.?\s*bal|avail(?:able)?\s*bal(?:ance)?|bal(?:ance)?\s*(?:is|:)).*"""), "")
            .replace(Regex("""\b\d+\s*(?:sec|min|hr|m|h)s?\s*ago\b"""), "")
            .replace(Regex("""[^a-z0-9.@]+"""), " ")
            .trim()
    }

    private fun normalizeToken(raw: String): String {
        return raw.lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9@.]"""), "")
            .trim()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }
}

/**
 * Indian Bank & UPI Transaction SMS / Notification Parser.
 * Supports HDFC, SBI, ICICI, Axis, Kotak, Kerala Gramin Bank, Federal Bank,
 * Google Pay (GPay), PhonePe, Paytm, BHIM, and standard IMPS/NEFT/UPI/Card alerts.
 */
object SmartSmsParser {
    // Strip available/closing balance clauses so balance numbers are never mistaken for transaction amount
    private val BALANCE_CLAUSE_REGEX = Regex(
        """(?i)(?:avl\.?\s*bal|avail(?:able)?\s*bal(?:ance)?|updated\s*bal(?:ance)?|clear\s*bal(?:ance)?|closing\s*bal(?:ance)?|total\s*bal(?:ance)?|curr(?:ent)?\s*bal(?:ance)?|bal(?:ance)?\s*(?:is|:|rs|inr|₹)|available\s*limit|avl\s*lmt|credit\s*limit).*"""
    )

    // False-positive filters: OTPs, failed/declined transactions, payment requests, due reminders, promos
    private val NON_TXN_EXCLUSION_REGEX = Regex(
        """(?i)\b(otp|one\s*time\s*password|verification\s*code|cvv|mpin|tpin|failed|declined|unsuccessful|could\s+not\s+be\s+processed|insufficient\s+(?:funds|balance)|rejected|has\s+requested|requested\s+(?:money|rs|₹|inr)|collect\s+request|approve\s+request|is\s+due|due\s+on|due\s+date|pay\s+before|pre-approved|eligible\s+for|apply\s+now|loan\s+up\s*to|win\s+up\s*to|offer\s+valid|click\s+here\s+to\s+avail)\b"""
    )

    // Stricter exclusion filter applied to Gmail / Email notifications to reject promos, newsletters & account alerts
    private val EMAIL_PROMO_EXCLUSION_REGEX = Regex(
        """(?i)\b(unsubscribe|newsletter|promo\s*code|coupon\s*code|flat\s+\d+%?\s*off|up\s*to\s+\d+%\s*off|sale\s+ends|limited\s*time\s+offer|shop\s+now|buy\s+now|e-?statement|monthly\s+statement|view\s+(?:your\s+)?statement|statement\s+is\s+ready|password\s+reset|reset\s+your\s+password|verify\s+your\s+email|new\s+sign-?in|login\s+alert|two-?step\s+verification|2fa)\b"""
    )

    // Email notifications must explicitly mention at least one bank / UPI transaction keyword or known bank/UPI name
    private val EMAIL_BANK_UPI_KEYWORD_REGEX = Regex(
        """(?i)\b(debited|credited|spent|paid|upi|neft|imps|rtgs|a/c|a\.c\.|acct|account\s+no|card|axis|sbi|hdfc|icici|kotak|kgb|federal|pnb|bob|canara|union\s+bank|indusind|yes\s*bank|idfc|navi|phonepe|gpay|google\s*pay|paytm|bhim)\b"""
    )

    // Explicit INR / Rupee currency amount patterns required for email alerts
    private val EMAIL_EXPLICIT_PREFIX_AMOUNT = Regex(
        """(?i)(?:₹|rs\.?|inr|rupees?)\s*[:.]?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )
    private val EMAIL_EXPLICIT_SUFFIX_AMOUNT = Regex(
        """(?i)\b([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:₹|rs\.?|inr|/-)"""
    )

    // Transaction Reference / UTR / RRN / UPI Ref extractor for reliable cross-channel SMS <-> Email dedup
    private val REFERENCE_NUMBER_REGEX = Regex(
        """(?i)\b(?:upi\s*ref(?:\s*no\.?)?|utr(?:\s*no\.?)?|rrn(?:\s*no\.?)?|txn\s*(?:id|ref|no\.?)|transaction\s*(?:id|ref)|ref(?:erence)?(?:\s*no\.?|\s*id)?|imps\s*ref|neft\s*ref)\s*[:#\-]?\s*([A-Za-z0-9]{6,22})\b"""
    )

    // Amount matchers (currency prefix, currency suffix, and SBI/UPI verb-adjacent amounts like "debited by 500.0")
    private val CURRENCY_PREFIX_AMOUNT = Regex(
        """(?i)(?:₹|rs\.?|inr|rupees?|usd|\$|tk\.?|bdt)\s*[:.]?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )
    private val CURRENCY_SUFFIX_AMOUNT = Regex(
        """(?i)\b([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:₹|rs\.?|inr|/-)"""
    )
    private val VERB_ADJACENT_AMOUNT = Regex(
        """(?i)\b(?:debited\s+(?:by|with|for|of)|credited\s+(?:by|with|for|of)|spent|paid|sent|received|withdrawn|transferred|txn\s+of|amt)\s+(?:rs\.?|inr|₹)?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )

    // Explicit income phrases (checked before generic debit verbs to catch "Rahul paid you ₹500")
    private val STRONG_CREDIT_REGEX = Regex(
        """(?i)\b(credited|credit\s+alert|received|deposited|refund(?:ed)?|cashback|paid\s+you|sent\s+you|added\s+to|salary\s+credited|upi/cr|imps\s*cr|neft\s*cr|trf\s+from|transferred\s+from|has\s+been\s+credited|is\s+credited)\b"""
    )

    private val STRONG_DEBIT_REGEX = Regex(
        """(?i)\b(debited|debit\s+alert|spent|paid\s+to|you\s+paid|sent\s+to|you\s+sent|withdrawn|withdrew|purchase(?:d)?|charged|deducted|auto-?debited|upi/dr|imps\s*dr|neft\s*dr|trf\s+to|transferred\s+to|has\s+been\s+debited|is\s+debited|paid\s+(?:₹|rs\.?|inr)|sent\s+(?:₹|rs\.?|inr))\b"""
    )

    // Account / Card last 4 digits extractor
    private val ACCOUNT_LAST4_REGEX = Regex(
        """(?i)(?:a/?\.?c\.?|acct|account|card(?:\s*no\.?)?)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:[xX*•]+)?(\d{3,6})\b"""
    )
    private val MASKED_DIGITS_REGEX = Regex("""(?:[xX*•]{2,})(\d{3,4})\b""")

    // UPI VPA extractor (e.g., swiggy@axisbank, rahul@okicici, paytmqr123@paytm)
    private val UPI_VPA_REGEX = Regex("""\b([A-Za-z0-9._\-]{2,40}@[a-zA-Z]{2,20})\b""")

    // Merchant / Counterparty extractors ordered by specificity
    private val PAID_YOU_SENDER_REGEX = Regex("""(?i)^([A-Za-z0-9._\-\s]{2,32}?)\s+(?:paid|sent)\s+you\b""")
    private val ICICI_RECEIVER_REGEX = Regex("""(?i);\s*([A-Za-z0-9@._\-\s&]{2,36}?)\s+credited\b""")
    private val MERCHANT_PREP_REGEX = Regex(
        """(?i)\b(?:trf\s+to|transferred\s+to|paid\s+to|sent\s+to|to\s+vpa|vpa|received\s+from|from|at|towards|merchant|info\s*:?|to)\s+([A-Za-z0-9@._\-\s&']{2,38}?)(?=\s+(?:on\s+\d|on\s+[A-Za-z]{3}|ref|utr|upi|txn|via|avl|bal|call|not\s+you|if\s+not)|\.|,|;|\(|$)"""
    )

    private val BANK_SENDER_LABELS = listOf(
        "HDFC" to "HDFC Bank",
        "SBI" to "SBI",
        "ICICI" to "ICICI Bank",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Bank",
        "KGB" to "Kerala Gramin Bank",
        "KERALG" to "Kerala Gramin Bank",
        "FEDBNK" to "Federal Bank",
        "FEDERL" to "Federal Bank",
        "FEDERAL" to "Federal Bank",
        "PNB" to "PNB",
        "BOB" to "Bank of Baroda",
        "CANARA" to "Canara Bank",
        "UNION" to "Union Bank",
        "INDUS" to "IndusInd Bank",
        "YESBNK" to "Yes Bank",
        "IDFC" to "IDFC First Bank",
        "PAYTM" to "Paytm",
        "PHONEPE" to "PhonePe",
        "GPAY" to "Google Pay",
        "PAISA" to "Google Pay",
        "NAVI" to "Navi",
        "BHIM" to "BHIM UPI"
    )

    private val WORD_BOUNDARY_SENDER_TOKENS = setOf("NAVI", "BOB", "PNB", "SBI", "KGB")

    fun resolveFriendlySender(
        senderOrApp: String,
        packageName: String = "",
        fallbackText: String = ""
    ): String {
        val primary = "$senderOrApp $packageName".uppercase(Locale.ROOT)
        for ((token, label) in BANK_SENDER_LABELS) {
            val matched = if (token in WORD_BOUNDARY_SENDER_TOKENS) {
                Regex("""\b$token\b""").containsMatchIn(primary)
            } else {
                primary.contains(token)
            }
            if (matched) return label
        }
        if (fallbackText.isNotBlank()) {
            val bodyUpper = fallbackText.uppercase(Locale.ROOT)
            for ((token, label) in BANK_SENDER_LABELS) {
                val matched = if (token in WORD_BOUNDARY_SENDER_TOKENS) {
                    Regex("""\b$token\b""").containsMatchIn(bodyUpper)
                } else {
                    bodyUpper.contains(token)
                }
                if (matched) return label
            }
        }
        return senderOrApp.trim().ifBlank { "Bank / UPI" }
    }

    fun extractReferenceNumber(rawText: String): String? {
        return REFERENCE_NUMBER_REGEX.find(rawText)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.length in 6..22 && it.any { ch -> ch.isDigit() } }
    }

    fun parsePaymentText(
        rawText: String,
        senderOrApp: String = "Bank / UPI",
        isEmailSource: Boolean = false
    ): ParsedPaymentMessage? {
        val clean = rawText
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (clean.length < 8) return null

        // 1. Reject OTPs, failed/declined, payment requests, and promotional messages
        if (NON_TXN_EXCLUSION_REGEX.containsMatchIn(clean)) return null
        if (isEmailSource) {
            if (EMAIL_PROMO_EXCLUSION_REGEX.containsMatchIn(clean)) return null
            if (!EMAIL_BANK_UPI_KEYWORD_REGEX.containsMatchIn(clean)) return null
        }

        // 2. Mask out "debit card" / "credit card" before determining debit vs credit direction
        val directionText = clean
            .replace(Regex("""(?i)\b(?:debit|credit)\s+card\b"""), "card")
            .replace(Regex("""(?i)\bcredit\s+limit\b"""), "limit")
            .replace(Regex("""(?i)\bblock\s+card\b"""), "")

        val debitMatch = STRONG_DEBIT_REGEX.find(directionText)
        val creditMatch = STRONG_CREDIT_REGEX.find(directionText)
        if (debitMatch == null && creditMatch == null) return null

        // Determine Income vs Expense accurately:
        // - "Rahul paid you ₹500" / "sent you" -> income
        // - "Acct XX1234 debited ...; ZOMATO credited" -> user's account was debited first -> expense
        // - "Rs 500 credited to A/c XX1234" -> income
        val type = when {
            Regex("""(?i)\b(?:paid|sent)\s+you\b""").containsMatchIn(directionText) -> "income"
            debitMatch != null && creditMatch == null -> "expense"
            creditMatch != null && debitMatch == null -> "income"
            debitMatch != null && creditMatch != null -> {
                // Both appear (e.g., ICICI "Acct XX123 debited ...; Merchant credited") ->
                // whichever primary verb applies first to the user's account wins.
                if (debitMatch.range.first <= creditMatch.range.first) "expense" else "income"
            }
            else -> return null
        }

        // 3. Extract transaction amount (strip balance clause first so Avl Bal is never picked up)
        // Gmail/Email alerts strictly require an explicit ₹ / Rs. / INR / Rupees currency marker.
        val amountSearchText = clean.replace(BALANCE_CLAUSE_REGEX, "").ifBlank { clean }
        val amount = if (isEmailSource) {
            extractExplicitCurrencyAmount(amountSearchText)
        } else {
            extractAmount(amountSearchText) ?: extractAmount(clean)
        } ?: return null
        if (amount <= 0.0 || amount > 100_000_000.0) return null

        // 4. Extract Account / Card last 4 digits
        val accountHint = extractAccountLast4(clean)

        // 5. Extract Merchant / Counterparty / UPI VPA
        val party = extractMerchantOrParty(clean, senderOrApp)

        return ParsedPaymentMessage(
            type = type,
            amount = amount,
            partyOrMerchant = party,
            accountHint = accountHint,
            rawText = clean
        )
    }

    private fun extractExplicitCurrencyAmount(text: String): Double? {
        val m1 = EMAIL_EXPLICIT_PREFIX_AMOUNT.find(text)
        if (m1 != null) {
            val v = m1.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        val m2 = EMAIL_EXPLICIT_SUFFIX_AMOUNT.find(text)
        if (m2 != null) {
            val v = m2.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        return null
    }

    private fun extractAmount(text: String): Double? {
        val m1 = CURRENCY_PREFIX_AMOUNT.find(text)
        if (m1 != null) {
            val v = m1.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        val m2 = CURRENCY_SUFFIX_AMOUNT.find(text)
        if (m2 != null) {
            val v = m2.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        val m3 = VERB_ADJACENT_AMOUNT.find(text)
        if (m3 != null) {
            val v = m3.groupValues[1].replace(",", "").toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        return null
    }

    private fun extractAccountLast4(text: String): String? {
        val m1 = ACCOUNT_LAST4_REGEX.find(text)?.groupValues?.getOrNull(1)
        if (!m1.isNullOrBlank()) return m1.takeLast(4)
        val m2 = MASKED_DIGITS_REGEX.find(text)?.groupValues?.getOrNull(1)
        if (!m2.isNullOrBlank()) return m2.takeLast(4)
        return null
    }

    private fun extractMerchantOrParty(clean: String, senderOrApp: String): String {
        val fallback = resolveFriendlySender(senderOrApp)

        // 1. GPay / PhonePe incoming: "Rahul Sharma paid you ₹500"
        PAID_YOU_SENDER_REGEX.find(clean)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.length in 2..32 && !it.equals("you", ignoreCase = true) }
            ?.let { return cleanPartyLabel(it) }

        // 2. ICICI format: "Acct XX123 debited for Rs 500; ZOMATO credited."
        ICICI_RECEIVER_REGEX.find(clean)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.length in 2..36 && !it.contains("a/c", ignoreCase = true) }
            ?.let { return cleanPartyLabel(it) }

        // 3. Explicit UPI VPA if present (e.g., swiggy@axisbank), ignoring standard email addresses
        val emailDomains = setOf("gmail", "googlemail", "yahoo", "ymail", "outlook", "hotmail", "live", "icloud", "proton", "protonmail", "rediffmail", "aol", "zoho")
        val vpa = UPI_VPA_REGEX.findAll(clean)
            .firstOrNull { match ->
                val rawVpa = match.groupValues[1].trim()
                val handle = rawVpa.substringAfter('@', "").lowercase(Locale.ROOT)
                val endIdx = match.range.last + 1
                val followedByDotTld = endIdx < clean.length && clean[endIdx] == '.'
                handle !in emailDomains && !followedByDotTld
            }
            ?.groupValues?.getOrNull(1)?.trim()

        // 4. Preposition-based merchant extraction ("trf to ...", "paid to ...", "at ...", "from ...")
        val candidate = MERCHANT_PREP_REGEX.findAll(clean)
            .map { it.groupValues[1].trim() }
            .map {
                it.replace(Regex("""(?i)\b(upi|ref|refno|no|utr|txn|id|a/c|acct|account|your|bank)\b.*"""), "")
                    .trim(' ', '-', ':', '.', ',', '/')
            }
            .firstOrNull { cand ->
                cand.length >= 2 &&
                    !cand.all { ch -> ch.isDigit() || ch == 'x' || ch == 'X' || ch == '*' } &&
                    !cand.equals("your", ignoreCase = true) &&
                    !cand.equals("account", ignoreCase = true) &&
                    !cand.equals("card", ignoreCase = true) &&
                    !cand.equals("upi", ignoreCase = true) &&
                    !cand.equals("bank", ignoreCase = true)
            }

        val chosen = when {
            !candidate.isNullOrBlank() -> candidate
            !vpa.isNullOrBlank() -> vpa
            else -> fallback
        }
        return cleanPartyLabel(chosen).ifBlank { fallback }
    }

    private fun cleanPartyLabel(raw: String): String {
        val trimmed = raw.trim(' ', '-', ':', '.', ',', '/', '*')
        if (trimmed.isBlank()) return ""
        // Keep UPI IDs lowercase/readable; title-case regular merchant names
        if (trimmed.contains("@")) return trimmed
        return trimmed.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }
}

/**
 * Unified, Mutex-guarded ingestion manager used by both NotificationListenerService and BankSmsBroadcastReceiver.
 */
object AutoPaymentIngestionManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dbMutex = Mutex()

    fun ingest(
        context: Context,
        senderOrApp: String,
        rawText: String,
        eventTimeMillis: Long = System.currentTimeMillis(),
        notifKeyAndPostTime: String? = null,
        isEmailSource: Boolean = false,
        onComplete: (() -> Unit)? = null
    ) {
        val appCtx = context.applicationContext
        if (!AutoPaymentDetectorConfig.isDetectorEnabled(appCtx)) {
            onComplete?.invoke()
            return
        }

        val parsed = SmartSmsParser.parsePaymentText(
            rawText = rawText,
            senderOrApp = senderOrApp,
            isEmailSource = isEmailSource
        )
        if (parsed == null) {
            onComplete?.invoke()
            return
        }

        // Synchronous, atomic deduplication gate BEFORE launching coroutine (eliminates 10x race conditions)
        val isNew = AutoPaymentDeduplicator.checkAndMarkIfNew(
            context = appCtx,
            parsed = parsed,
            senderOrApp = senderOrApp,
            eventTimeMillis = eventTimeMillis,
            notifKeyAndPostTime = notifKeyAndPostTime
        )
        if (!isNew) {
            onComplete?.invoke()
            return
        }

        val friendlySender = SmartSmsParser.resolveFriendlySender(
            senderOrApp = senderOrApp,
            fallbackText = parsed.rawText
        )
        val exactAmountPaise = MemberExpenseReportEngine.toMinorUnits(parsed.amount)
        if (exactAmountPaise <= 0L) {
            onComplete?.invoke()
            return
        }
        val normalizedRaw = parsed.rawText.trim().lowercase(Locale.ROOT)
        val exactDate = FormatUtils.todayStr()
        val parsedRef = SmartSmsParser.extractReferenceNumber(parsed.rawText)?.lowercase(Locale.ROOT)

        scope.launch {
            try {
                dbMutex.withLock {
                    val dao = PocketDatabase.getInstance(appCtx).pocketDao()
                    val now = System.currentTimeMillis()
                    val existing = dao.getDetectedPaymentsList()

                    // Strict Room DB duplicate guard across pending, approved, and declined history:
                    // Matches amount, date, direction, and reference / account hint so SMS + Gmail email
                    // alerts for the same transaction are queued only once even if arriving hours apart.
                    val alreadyInDb = existing.any { row ->
                        val rowPaise = MemberExpenseReportEngine.toMinorUnits(row.amount)
                        val sameAmtType = rowPaise == exactAmountPaise && row.detectedType == parsed.type
                        val exactSameBodyToday = row.date == exactDate &&
                            row.rawMessage.trim().lowercase(Locale.ROOT) == normalizedRaw
                        if (exactSameBodyToday) return@any true
                        if (!sameAmtType) return@any false

                        val rowRef = SmartSmsParser.extractReferenceNumber(row.rawMessage)?.lowercase(Locale.ROOT)
                        if (parsedRef != null && rowRef != null) {
                            return@any parsedRef == rowRef
                        }

                        val sameDate = row.date == exactDate
                        val sameAccount = !parsed.accountHint.isNullOrBlank() &&
                            !row.accountHint.isNullOrBlank() &&
                            row.accountHint.takeLast(4) == parsed.accountHint.takeLast(4)
                        val sameParty = row.partyOrMerchant.isNotBlank() &&
                            row.partyOrMerchant.equals(parsed.partyOrMerchant, ignoreCase = true)
                        val within5Min = kotlin.math.abs(now - row.receivedAt) < 300_000L

                        (sameDate && sameAccount) || (within5Min && (sameAccount || sameParty))
                    }

                    if (!alreadyInDb) {
                        // NEVER auto-save silently to TransactionEntity or alter account balances.
                        // Always queue in detected_payments for explicit 4-step user review & approval.
                        val detectedId = insertPendingDetected(
                            dao = dao,
                            friendlySender = friendlySender,
                            parsed = parsed.copy(amount = exactAmountPaise / 100.0),
                            date = exactDate,
                            now = now
                        )
                        PocketWidgetUpdater.refreshAllWidgets(appCtx)
                        PocketNotificationManager.showDetectedSmsNotification(
                            context = appCtx,
                            detectedId = detectedId,
                            senderOrApp = friendlySender,
                            partyOrMerchant = parsed.partyOrMerchant,
                            amountPaise = exactAmountPaise,
                            detectedType = parsed.type,
                            rawMessage = parsed.rawText
                        )
                    }
                }
            } catch (_: Exception) {
            } finally {
                onComplete?.invoke()
            }
        }
    }

    private suspend fun insertPendingDetected(
        dao: com.example.data.PocketDao,
        friendlySender: String,
        parsed: ParsedPaymentMessage,
        date: String,
        now: Long
    ): Int {
        return dao.insertDetectedPayment(
            DetectedPaymentEntity(
                senderOrApp = friendlySender,
                rawMessage = parsed.rawText,
                detectedType = parsed.type,
                amount = parsed.amount,
                partyOrMerchant = parsed.partyOrMerchant,
                accountHint = parsed.accountHint,
                date = date,
                isImported = false,
                isDismissed = false,
                receivedAt = now
            )
        ).toInt()
    }
}

class PaymentNotificationListenerService : NotificationListenerService() {
    companion object {
        private val IGNORED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.providers.downloads",
            "com.android.vending",
            "com.google.android.gms",
            "com.android.incallui",
            "com.samsung.android.incallui",
            "com.android.dialer",
            "com.google.android.dialer"
        )

        private val EMAIL_PACKAGES = setOf(
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "com.yahoo.mobile.client.android.mail",
            "com.samsung.android.email.provider",
            "ch.protonmail.android",
            "com.fsck.k9",
            "ru.mail.mailapp"
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName.orEmpty()

        // 1. Ignore our own app & noisy system packages
        if (pkg.isBlank() || pkg == applicationContext.packageName || pkg in IGNORED_PACKAGES) return

        // 2. Strictly ignore group summaries, ongoing, and foreground-service notifications
        val flags = notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return

        val extras = notification.extras ?: return
        val isEmailApp = pkg in EMAIL_PACKAGES
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()

        // 3. Extract full combined text for Gmail/email alerts, or latest message + extras for SMS/UPI apps
        val combined = if (isEmailApp) {
            extractCombinedEmailNotificationText(extras)
        } else {
            val body = extractLatestNotificationBody(extras)
            combineUniqueParts(listOf(title, body))
        }
        if (combined.isBlank()) return

        val senderFallback = if (isEmailApp) "Bank Email" else pkg.substringAfterLast('.')
        val resolvedSender = SmartSmsParser.resolveFriendlySender(
            senderOrApp = title.ifBlank { senderFallback },
            packageName = pkg,
            fallbackText = combined
        )

        val notifInstanceKey = "${sbn.key}|${sbn.postTime}"
        AutoPaymentIngestionManager.ingest(
            context = applicationContext,
            senderOrApp = resolvedSender,
            rawText = combined,
            eventTimeMillis = sbn.postTime,
            notifKeyAndPostTime = notifInstanceKey,
            isEmailSource = isEmailApp
        )
    }

    private fun extractCombinedEmailNotificationText(extras: Bundle): String {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        return combineUniqueParts(listOf(title, text, bigText, subText))
    }

    @Suppress("DEPRECATION")
    private fun extractLatestNotificationBody(extras: Bundle): String {
        // Prefer MessagingStyle EXTRA_MESSAGES (used by Google Messages & Samsung Messages):
        // Take ONLY the most recent message so older SMS history is never re-ingested.
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!messages.isNullOrEmpty()) {
            val latestBundle = messages.lastOrNull() as? Bundle
            val latestText = latestBundle?.getCharSequence("text")?.toString()?.trim()
            if (!latestText.isNullOrBlank()) {
                return latestText
            }
        }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val joined = combineUniqueParts(listOf(text, bigText, subText))
        if (joined.isNotBlank()) return joined

        // InboxStyle fallback: take ONLY the latest line
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!lines.isNullOrEmpty()) {
            val lastLine = lines.lastOrNull()?.toString()?.trim()
            if (!lastLine.isNullOrBlank()) return lastLine
        }

        return ""
    }

    private fun combineUniqueParts(rawParts: List<String>): String {
        val cleaned = rawParts
            .map { it.replace('\n', ' ').replace('\r', ' ').replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return ""

        val kept = mutableListOf<String>()
        for (part in cleaned) {
            val alreadyContained = kept.any { it.contains(part, ignoreCase = true) }
            if (alreadyContained) continue
            // If the new part fully expands an earlier shorter preview, replace the shorter one
            val idxContained = kept.indexOfFirst { part.contains(it, ignoreCase = true) }
            if (idxContained >= 0) {
                kept[idxContained] = part
            } else {
                kept.add(part)
            }
        }
        return kept.joinToString(" ").trim()
    }
}

class BankSmsBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        if (!AutoPaymentDetectorConfig.isDetectorEnabled(context)) return

        val smsMessages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (_: Exception) {
            null
        } ?: return
        if (smsMessages.isEmpty()) return

        // Reassemble multi-part SMS PDUs grouped by sender so long bank alerts are parsed as one message
        val groupedBySender = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (msg in smsMessages) {
            val sender = msg.displayOriginatingAddress?.trim().orEmpty().ifBlank { "Bank SMS" }
            val bodyPart = msg.displayMessageBody.orEmpty()
            val ts = msg.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val entry = groupedBySender.getOrPut(sender) { StringBuilder() to ts }
            entry.first.append(bodyPart)
        }

        val pendingResult = goAsync()
        val entriesList = groupedBySender.entries.toList()
        if (entriesList.isEmpty()) {
            pendingResult.finish()
            return
        }

        var remaining = entriesList.size
        val finishLock = Any()
        for ((sender, bodyAndTime) in entriesList) {
            val fullBody = bodyAndTime.first.toString().trim()
            val ts = bodyAndTime.second
            AutoPaymentIngestionManager.ingest(
                context = context.applicationContext,
                senderOrApp = sender,
                rawText = fullBody,
                eventTimeMillis = ts,
                notifKeyAndPostTime = null
            ) {
                synchronized(finishLock) {
                    remaining -= 1
                    if (remaining <= 0) {
                        runCatching { pendingResult.finish() }
                    }
                }
            }
        }
    }
}
