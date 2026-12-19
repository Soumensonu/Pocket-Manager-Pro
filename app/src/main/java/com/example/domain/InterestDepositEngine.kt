package com.example.domain

import com.example.data.RecurringPaymentEntity
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

data class InterestPostingPreview(
    val periodKey: String,
    val principalPaise: Long,
    val postingAmountPaise: Long,
    val newPrincipalPaise: Long,
    val isInterest: Boolean,
    val isCompound: Boolean,
    val alreadyPostedForPeriod: Boolean,
    val shouldPost: Boolean
)

data class InterestProjectionSummary(
    val monthlyInterestPaise: Long,
    val nextPrincipalPaise: Long,
    val totalInterest12MonthsPaise: Long,
    val endingPrincipal12MonthsPaise: Long
)

/**
 * Exact Long minor-unit (paise) calculation engine for Recurring Income
 * and Interest-Bearing Deposits (Simple / Flat vs. Compound across Per Month / Per Year).
 *
 * Uses basis points (1% = 100 bps) and BigInteger intermediate division with HALF_UP
 * rounding so monthly posting amounts never suffer floating-point drift or overflow.
 */
object InterestDepositEngine {

    private const val BPS_DENOMINATOR = 10_000L
    private const val YEARLY_TO_MONTHLY_DENOMINATOR = 120_000L // 10_000 * 12

    fun toMinorUnits(amount: Double): Long = MemberExpenseReportEngine.toMinorUnits(amount)

    fun toMajorUnits(paise: Long): Double = paise / 100.0

    fun formatPaise(paise: Long): String = MemberExpenseReportEngine.formatMinorUnits(paise)

    /** Parses a percentage string like "7.5" into integer basis points (750). */
    fun percentToBps(input: String): Int {
        val cleaned = input.trim().replace("%", "").replace(",", "")
        if (cleaned.isBlank()) return 0
        return try {
            val bd = BigDecimal(cleaned)
                .max(BigDecimal.ZERO)
                .min(BigDecimal("1000")) // cap at 1000%
            bd.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact()
        } catch (_: Exception) {
            0
        }
    }

    /** Formats basis points like 750 -> "7.5", 1200 -> "12", 725 -> "7.25". */
    fun bpsToDisplay(bps: Int): String {
        if (bps <= 0) return "0"
        val bd = BigDecimal(bps).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    /** Normalizes any YYYY-MM-DD (or YYYY-MM) string into a strict "YYYY-MM" period key. */
    fun periodKeyFor(dateStr: String): String {
        val trimmed = dateStr.trim()
        return if (trimmed.length >= 7) trimmed.substring(0, 7) else FormatUtils.todayStr().substring(0, 7)
    }

    /** Strict check preventing double-posting for the same YYYY-MM month. */
    fun isAlreadyPostedForPeriod(lastPostedPeriodKey: String?, targetDate: String): Boolean {
        val last = lastPostedPeriodKey?.trim()?.take(7) ?: return false
        if (last.length != 7) return false
        return last == periodKeyFor(targetDate)
    }

    /**
     * Integer HALF_UP division: round(abs(numerator) / denominator) preserving sign.
     */
    private fun divideHalfUp(numerator: BigInteger, denominator: BigInteger): Long {
        if (denominator == BigInteger.ZERO) return 0L
        val negative = numerator.signum() < 0
        val absNum = numerator.abs()
        val (quotient, remainder) = absNum.divideAndRemainder(denominator)
        val rounded = if (remainder.shiftLeft(1) >= denominator) quotient + BigInteger.ONE else quotient
        return (if (negative) rounded.negate() else rounded).toLong()
    }

    /**
     * Calculates exact 1-month interest in paise for the given principal, basis-point rate,
     * and rate period ("monthly" or "yearly").
     */
    fun computeMonthlyInterestPaise(
        principalPaise: Long,
        interestRateBps: Int,
        ratePeriod: String
    ): Long {
        if (principalPaise <= 0L || interestRateBps <= 0) return 0L
        val numerator = BigInteger.valueOf(principalPaise).multiply(BigInteger.valueOf(interestRateBps.toLong()))
        val denominator = if (ratePeriod == "monthly") {
            BigInteger.valueOf(BPS_DENOMINATOR)
        } else {
            BigInteger.valueOf(YEARLY_TO_MONTHLY_DENOMINATOR)
        }
        return divideHalfUp(numerator, denominator).coerceAtLeast(0L)
    }

    /**
     * Builds an exact posting preview for a recurring income / interest-bearing deposit.
     */
    fun previewPosting(
        plan: RecurringPaymentEntity,
        postingDate: String = FormatUtils.todayStr()
    ): InterestPostingPreview {
        val periodKey = periodKeyFor(postingDate)
        val principalPaise = toMinorUnits(plan.amount)
        val alreadyPosted = isAlreadyPostedForPeriod(plan.lastPostedPeriodKey, postingDate)
        val isInterest = plan.direction == "income" && plan.hasInterest && plan.interestRateBps > 0
        val isCompound = isInterest && plan.interestMethod == "compound"
        val postingAmountPaise = if (isInterest) {
            computeMonthlyInterestPaise(principalPaise, plan.interestRateBps, plan.ratePeriod)
        } else {
            principalPaise
        }
        val newPrincipalPaise = if (isCompound) {
            principalPaise + postingAmountPaise
        } else {
            principalPaise
        }
        return InterestPostingPreview(
            periodKey = periodKey,
            principalPaise = principalPaise,
            postingAmountPaise = postingAmountPaise,
            newPrincipalPaise = newPrincipalPaise,
            isInterest = isInterest,
            isCompound = isCompound,
            alreadyPostedForPeriod = alreadyPosted,
            shouldPost = plan.isActive && !alreadyPosted && postingAmountPaise > 0L
        )
    }

    /**
     * Projects exact 1-month and 12-month interest earnings in minor units (paise).
     */
    fun projectSummary(
        principalPaise: Long,
        interestRateBps: Int,
        ratePeriod: String,
        interestMethod: String,
        months: Int = 12
    ): InterestProjectionSummary {
        if (principalPaise <= 0L || interestRateBps <= 0) {
            return InterestProjectionSummary(0L, principalPaise.coerceAtLeast(0L), 0L, principalPaise.coerceAtLeast(0L))
        }
        val isCompound = interestMethod == "compound"
        var runningPrincipal = principalPaise
        var totalInterest = 0L
        var firstMonthInterest = 0L
        repeat(months.coerceAtLeast(1)) { idx ->
            val earned = computeMonthlyInterestPaise(runningPrincipal, interestRateBps, ratePeriod)
            if (idx == 0) firstMonthInterest = earned
            totalInterest += earned
            if (isCompound) {
                runningPrincipal += earned
            }
        }
        val nextPrincipal = if (isCompound) principalPaise + firstMonthInterest else principalPaise
        return InterestProjectionSummary(
            monthlyInterestPaise = firstMonthInterest,
            nextPrincipalPaise = nextPrincipal,
            totalInterest12MonthsPaise = totalInterest,
            endingPrincipal12MonthsPaise = runningPrincipal
        )
    }

    /** True when an active income/interest plan with Auto-Post ON is due and not yet posted for today's YYYY-MM. */
    fun isDueForAutoPost(
        plan: RecurringPaymentEntity,
        today: String = FormatUtils.todayStr()
    ): Boolean {
        val cleanToday = today.take(10)
        if (!plan.isActive || plan.direction != "income" || !plan.autoPost) return false
        if (plan.nextDueDate.take(10) > cleanToday) return false
        if (isAlreadyPostedForPeriod(plan.lastPostedPeriodKey, cleanToday)) return false
        val preview = previewPosting(plan, cleanToday)
        return preview.postingAmountPaise > 0L
    }

    /** True when an active income/interest plan with Auto-Post OFF is due and awaits manual confirmation. */
    fun isDueForManualReview(
        plan: RecurringPaymentEntity,
        today: String = FormatUtils.todayStr()
    ): Boolean {
        val cleanToday = today.take(10)
        if (!plan.isActive || plan.direction != "income" || plan.autoPost) return false
        if (plan.nextDueDate.take(10) > cleanToday) return false
        return !isAlreadyPostedForPeriod(plan.lastPostedPeriodKey, cleanToday)
    }

    /** Compact label describing interest terms, e.g., "7.5% p.a. · Compound". */
    fun formatRateBadge(plan: RecurringPaymentEntity): String {
        val rate = bpsToDisplay(plan.interestRateBps)
        val per = if (plan.ratePeriod == "monthly") "p.m." else "p.a."
        val method = if (plan.interestMethod == "compound") "Compound" else "Simple"
        return "$rate% $per · $method"
    }
}
