package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class CurrencyCode(val symbol: String) {
    INR("₹"),
    USD("$")
}

enum class DigitStyle(val label: String, val zeroChar: Char) {
    WESTERN("Western — 1234", '0'),
    BENGALI("Bengali — ১২৩৪", '০'),
    HINDI("Hindi — १२३४", '०'),
    ODIA("Odia — ୧୨୩୪", '୦'),
    MALAYALAM("Malayalam — ൧൨൩൪", '൦'),
    TAMIL("Tamil — ௧௨௩௪", '௦'),
    TELUGU("Telugu — ౧౨౩౪", '౦'),
    KANNADA("Kannada — ೧೨೩೪", '೦');

    companion object {
        fun fromCode(code: String): DigitStyle = when (code.lowercase()) {
            "bengali" -> BENGALI
            "hindi" -> HINDI
            "odia", "oriya" -> ODIA
            "malayalam" -> MALAYALAM
            "tamil" -> TAMIL
            "telugu" -> TELUGU
            "kannada" -> KANNADA
            else -> WESTERN
        }
    }
}

object FormatUtils {
    @Volatile
    var currentCurrency: CurrencyCode = CurrencyCode.INR

    @Volatile
    var currentDigits: DigitStyle = DigitStyle.WESTERN

    fun setConfig(currency: String, digits: String) {
        currentCurrency = if (currency.equals("USD", ignoreCase = true)) CurrencyCode.USD else CurrencyCode.INR
        currentDigits = DigitStyle.fromCode(digits)
    }

    fun currencySymbol(): String = currentCurrency.symbol

    fun bn(value: Any?): String {
        val raw = value?.toString() ?: ""
        val zero = currentDigits.zeroChar
        if (zero == '0') return raw
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in '0'..'9') {
                sb.append((zero.code + (ch - '0')).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun formatIndianGrouping(absVal: Double, showDecimals: Boolean): String {
        val rounded = if (showDecimals) String.format(Locale.US, "%.2f", absVal) else absVal.roundToInt().toString()
        val parts = rounded.split(".")
        val intPart = parts[0]
        val decPart = if (parts.size > 1 && showDecimals && parts[1] != "00") ".${parts[1]}" else ""
        if (intPart.length <= 3) return intPart + decPart
        val lastThree = intPart.substring(intPart.length - 3)
        val otherNumbers = intPart.substring(0, intPart.length - 3)
        val grouped = otherNumbers.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$lastThree$decPart"
    }

    private fun formatUsGrouping(absVal: Double, showDecimals: Boolean): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = if (showDecimals && absVal % 1.0 != 0.0) "#,##0.00" else "#,##0"
        return DecimalFormat(pattern, symbols).format(absVal)
    }

    private fun compactize(absVal: Double): String {
        return if (currentCurrency == CurrencyCode.USD) {
            when {
                absVal >= 1e9 -> String.format(Locale.US, "%.2fB", absVal / 1e9)
                absVal >= 1e6 -> String.format(Locale.US, "%.2fM", absVal / 1e6)
                absVal >= 1e3 -> String.format(Locale.US, "%.1fK", absVal / 1e3)
                else -> formatUsGrouping(absVal, false)
            }
        } else {
            when {
                absVal >= 1e7 -> String.format(Locale.US, "%.2fCr", absVal / 1e7)
                absVal >= 1e5 -> String.format(Locale.US, "%.2fL", absVal / 1e5)
                absVal >= 1e3 -> String.format(Locale.US, "%.1fK", absVal / 1e3)
                else -> formatIndianGrouping(absVal, false)
            }
        }
    }

    fun money(n: Double?, sign: Boolean = false, compact: Boolean = false): String {
        val v = n ?: 0.0
        val absVal = abs(v)
        val hasFraction = abs(absVal - absVal.roundToInt()) > 0.005
        val body = if (compact && absVal >= 1000.0) {
            compactize(absVal)
        } else if (currentCurrency == CurrencyCode.INR) {
            formatIndianGrouping(absVal, hasFraction)
        } else {
            formatUsGrouping(absVal, hasFraction)
        }
        val prefix = when {
            sign && v > 0 -> "+"
            sign && v < 0 -> "−"
            v < 0 -> "−"
            else -> ""
        }
        return "$prefix${currencySymbol()}${bn(body)}"
    }

    fun pct(n: Double, digits: Int = 0): String {
        if (!n.isFinite()) return bn("0%")
        val fmt = if (digits <= 0) n.roundToInt().toString() else String.format(Locale.US, "%.${digits}f", n)
        return "${bn(fmt)}%"
    }

    fun todayStr(date: Date = Date()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
    }

    fun nowDateTimeStr(date: Date = Date()): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).format(date)
    }

    fun addDays(dateStr: String, days: Int): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(dateStr.take(10)) ?: Date()
            val cal = Calendar.getInstance()
            cal.time = parsed
            cal.add(Calendar.DAY_OF_MONTH, days)
            sdf.format(cal.time)
        } catch (_: Exception) {
            todayStr()
        }
    }

    fun daysBetween(fromDateStr: String, toDateStr: String): Int {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d1 = sdf.parse(fromDateStr.take(10)) ?: return 0
            val d2 = sdf.parse(toDateStr.take(10)) ?: return 0
            ((d2.time - d1.time) / 86_400_000.0).roundToInt()
        } catch (_: Exception) {
            0
        }
    }

    private val MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val DAYS = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

    fun formatDate(dateStr: String?, withDay: Boolean = false): String {
        if (dateStr.isNullOrBlank()) return "—"
        return try {
            val clean = dateStr.take(10)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = sdf.parse(clean) ?: return dateStr
            val cal = Calendar.getInstance().apply { time = d }
            val day = bn(cal.get(Calendar.DAY_OF_MONTH))
            val month = MONTHS[cal.get(Calendar.MONTH)]
            val year = bn(cal.get(Calendar.YEAR))
            val base = "$day $month $year"
            if (withDay) {
                val dow = DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1]
                "$dow, $base"
            } else {
                base
            }
        } catch (_: Exception) {
            dateStr
        }
    }

    fun shortDate(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return "—"
        return try {
            val clean = dateStr.take(10)
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = sdf.parse(clean) ?: return dateStr
            val cal = Calendar.getInstance().apply { time = d }
            "${bn(cal.get(Calendar.DAY_OF_MONTH))} ${MONTHS[cal.get(Calendar.MONTH)]}"
        } catch (_: Exception) {
            dateStr
        }
    }

    fun relativeDay(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return ""
        val diff = daysBetween(todayStr(), dateStr.take(10))
        return when {
            diff == 0 -> "Today"
            diff == 1 -> "Tomorrow"
            diff == -1 -> "Yesterday"
            diff > 1 -> "${bn(diff)} days left"
            else -> "${bn(abs(diff))} days overdue"
        }
    }

    fun advanceDate(dateStr: String, frequency: String, interval: Int = 1): String {
        return try {
            val clean = dateStr.take(10)
            val parts = clean.split("-").map { it.toInt() }
            val year = parts[0]
            val monthZero = parts[1] - 1
            val originalDay = parts[2]
            val step = max(1, interval)
            val cal = Calendar.getInstance()
            cal.set(year, monthZero, originalDay, 12, 0, 0)

            when (frequency) {
                "weekly" -> cal.add(Calendar.DAY_OF_MONTH, 7 * step)
                "monthly" -> addMonthsClamped(cal, step, originalDay)
                "quarterly" -> addMonthsClamped(cal, 3 * step, originalDay)
                "yearly" -> addMonthsClamped(cal, 12 * step, originalDay)
                else -> addMonthsClamped(cal, step, originalDay)
            }
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        } catch (_: Exception) {
            todayStr()
        }
    }

    fun stepBackDate(dateStr: String, frequency: String, interval: Int = 1): String {
        return try {
            val clean = dateStr.take(10)
            val parts = clean.split("-").map { it.toInt() }
            val year = parts[0]
            val monthZero = parts[1] - 1
            val originalDay = parts[2]
            val step = max(1, interval)
            val cal = Calendar.getInstance()
            cal.set(year, monthZero, originalDay, 12, 0, 0)

            when (frequency) {
                "weekly" -> cal.add(Calendar.DAY_OF_MONTH, -7 * step)
                "monthly" -> addMonthsClamped(cal, -step, originalDay)
                "quarterly" -> addMonthsClamped(cal, -3 * step, originalDay)
                "yearly" -> addMonthsClamped(cal, -12 * step, originalDay)
                else -> addMonthsClamped(cal, -step, originalDay)
            }
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        } catch (_: Exception) {
            dateStr.take(10)
        }
    }

    fun advanceReminderDateTime(remindAt: String, recurrence: String, interval: Int = 1): String {
        val datePart = remindAt.take(10)
        val timePart = if (remindAt.length >= 16) remindAt.substring(11, 16) else "09:00"
        val step = max(1, interval)
        val nextDate = when (recurrence) {
            "daily" -> addDays(datePart, step)
            "weekly" -> addDays(datePart, 7 * step)
            "monthly" -> advanceDate(datePart, "monthly", step)
            "yearly" -> advanceDate(datePart, "yearly", step)
            else -> datePart
        }
        return "${nextDate}T$timePart"
    }

    private fun addMonthsClamped(cal: Calendar, monthsToAdd: Int, originalDay: Int) {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, monthsToAdd)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, minOf(originalDay, maxDay))
    }

    val ACCOUNT_TYPE_LABEL = mapOf(
        "cash" to "Cash",
        "bank_savings" to "Bank - Savings",
        "bank_current" to "Bank - Current",
        "bank" to "Bank",
        "mobile" to "Mobile Wallet",
        "wallet" to "Wallet",
        "card" to "Credit Card",
        "fd_rd" to "Fixed / Recurring Deposit"
    )

    val STANDARD_ACCOUNT_TYPES = listOf(
        "cash" to "Cash",
        "bank_savings" to "Bank - Savings",
        "bank_current" to "Bank - Current",
        "mobile" to "Mobile Wallet",
        "card" to "Credit Card",
        "fd_rd" to "Fixed / Recurring Deposit"
    )

    fun accountTypeLabel(key: String): String =
        ACCOUNT_TYPE_LABEL[key] ?: key.ifBlank { "Account" }

    val PERIOD_LABEL = mapOf(
        "monthly" to "Monthly",
        "weekly" to "Weekly",
        "yearly" to "Yearly",
        "event" to "Event"
    )

    val GROUP_TYPE_LABEL = mapOf(
        "family" to "Family",
        "friends" to "Friends",
        "trip" to "Travel",
        "office" to "Office",
        "other" to "Other"
    )

    fun groupTypeLabel(key: String): String =
        GROUP_TYPE_LABEL[key] ?: key.ifBlank { "Group" }

    val DEBT_KIND_LABEL = mapOf(
        "receivable" to "Receivable",
        "payable" to "Debt"
    )

    val METHOD_LABEL = mapOf(
        "upi" to "UPI",
        "cash" to "Cash",
        "debit_card" to "Debit Card",
        "credit_card" to "Credit Card",
        "net_banking" to "Net Banking",
        "bank_transfer" to "Bank Transfer",
        "cheque" to "Cheque",
        "bank" to "Bank Transfer",
        "mobile" to "UPI / Mobile Wallet",
        "other" to "Other"
    )

    val STANDARD_PAYMENT_METHODS = listOf(
        "upi" to "UPI",
        "cash" to "Cash",
        "debit_card" to "Debit Card",
        "credit_card" to "Credit Card",
        "net_banking" to "Net Banking",
        "bank_transfer" to "Bank Transfer",
        "cheque" to "Cheque"
    )

    fun methodLabel(key: String): String =
        METHOD_LABEL[key] ?: key.ifBlank { "Cash" }

    val FULFILLMENT_LABEL = mapOf(
        "goal_spend" to "Spend it on the goal",
        "withdraw" to "Move back to an account",
        "both" to "Partly spend, partly withdraw"
    )

    fun fulfillmentLabel(key: String): String =
        FULFILLMENT_LABEL[key] ?: key.ifBlank { "Spend it on the goal" }

    val STANDARD_GOAL_CATEGORIES = listOf(
        "Emergency Fund",
        "Travel & Vacation",
        "Gadgets & Tech",
        "Home & Property",
        "Education",
        "Wedding & Events",
        "Vehicle",
        "Investments",
        "Other"
    )

    val STANDARD_NOTE_TAGS = listOf(
        "Personal",
        "Work",
        "Finance",
        "Idea",
        "Renewal",
        "Home",
        "Health"
    )

    val RECURRING_KIND_LABEL = mapOf(
        "subscription" to "Subscription",
        "emi" to "EMI",
        "premium" to "Insurance premium",
        "bill" to "Household bill",
        "rent" to "Rent / Lease",
        "sip" to "SIP / Investment",
        "tuition" to "School / Tuition Fee",
        "maintenance" to "Maintenance / Service",
        "other" to "Other"
    )

    fun recurringKindLabel(key: String): String =
        RECURRING_KIND_LABEL[key] ?: key.ifBlank { "Other" }

    val RECURRING_FREQ_LABEL = mapOf(
        "weekly" to "Weekly",
        "monthly" to "Monthly",
        "quarterly" to "Quarterly",
        "yearly" to "Yearly",
        "custom" to "Custom interval"
    )

    val RECURRENCE_LABEL = mapOf(
        "none" to "Does not repeat",
        "daily" to "Daily",
        "weekly" to "Weekly",
        "monthly" to "Monthly",
        "yearly" to "Yearly"
    )

    val PRIORITY_LABEL = mapOf(
        "urgent" to "Urgent",
        "high" to "High",
        "normal" to "Normal",
        "low" to "Low"
    )
}
