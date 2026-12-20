package com.example.domain

import com.example.data.InvestmentEntity
import com.example.data.InvestmentValuationEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

data class InvestmentValuationRow(
    val entity: InvestmentValuationEntity,
    val investmentName: String,
    val assetType: String,
    val gainLossPaise: Long,
    val gainLossPercent: Double,
    val deltaPaise: Long,
    val deltaPercent: Double,
    val hasPrevious: Boolean
)

data class InvestmentSummary(
    val investment: InvestmentEntity,
    val gainLossPaise: Long,
    val gainLossPercent: Double,
    val valuationsAsc: List<InvestmentValuationRow>,
    val valuationsDesc: List<InvestmentValuationRow>
)

data class PortfolioSummary(
    val totalInvestedPaise: Long,
    val totalCurrentValuePaise: Long,
    val netGainLossPaise: Long,
    val netGainLossPercent: Double,
    val bestPerformer: InvestmentSummary?,
    val worstPerformer: InvestmentSummary?
)

data class TimelinePoint(
    val date: String,
    val valuePaise: Long,
    val investedPaise: Long,
    val isPeak: Boolean,
    val isDip: Boolean
)

object InvestmentEngine {

    val ASSET_TYPES: List<String> = listOf(
        "stock",
        "mutual_fund",
        "gold",
        "property",
        "fd_rd",
        "other"
    )

    val TIMEFRAMES: List<String> = listOf("1M", "3M", "6M", "1Y", "ALL")

    fun computeGainLossPaise(currentValuePaise: Long, investedPaise: Long): Long =
        currentValuePaise - investedPaise

    fun computeGainLossPercent(currentValuePaise: Long, investedPaise: Long): Double {
        if (investedPaise <= 0L) return 0.0
        val diff = currentValuePaise - investedPaise
        return BigDecimal.valueOf(diff)
            .multiply(BigDecimal.valueOf(100L))
            .divide(BigDecimal.valueOf(investedPaise), 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    fun buildSummary(
        investment: InvestmentEntity,
        rawValuations: List<InvestmentValuationEntity>
    ): InvestmentSummary {
        val sortedAsc = rawValuations.sortedWith(
            compareBy<InvestmentValuationEntity> { it.date }.thenBy { it.createdAt }.thenBy { it.id }
        )
        val rowsAsc = mutableListOf<InvestmentValuationRow>()
        var prevValuePaise: Long? = null
        for (v in sortedAsc) {
            val glPaise = computeGainLossPaise(v.valuePaise, v.investedPaise)
            val glPct = computeGainLossPercent(v.valuePaise, v.investedPaise)
            val hasPrev = prevValuePaise != null
            val deltaPaise = if (prevValuePaise != null) v.valuePaise - prevValuePaise else 0L
            val deltaPct = if (prevValuePaise != null && prevValuePaise > 0L) {
                BigDecimal.valueOf(deltaPaise)
                    .multiply(BigDecimal.valueOf(100L))
                    .divide(BigDecimal.valueOf(prevValuePaise), 2, RoundingMode.HALF_UP)
                    .toDouble()
            } else 0.0
            rowsAsc += InvestmentValuationRow(
                entity = v,
                investmentName = investment.name,
                assetType = investment.assetType,
                gainLossPaise = glPaise,
                gainLossPercent = glPct,
                deltaPaise = deltaPaise,
                deltaPercent = deltaPct,
                hasPrevious = hasPrev
            )
            prevValuePaise = v.valuePaise
        }

        val gainLossPaise = computeGainLossPaise(investment.currentValuePaise, investment.investedPaise)
        val gainLossPercent = computeGainLossPercent(investment.currentValuePaise, investment.investedPaise)
        return InvestmentSummary(
            investment = investment,
            gainLossPaise = gainLossPaise,
            gainLossPercent = gainLossPercent,
            valuationsAsc = rowsAsc,
            valuationsDesc = rowsAsc.asReversed()
        )
    }

    fun computePortfolioSummary(summaries: List<InvestmentSummary>): PortfolioSummary {
        val totalInvested = summaries.sumOf { it.investment.investedPaise }
        val totalCurrent = summaries.sumOf { it.investment.currentValuePaise }
        val netGl = computeGainLossPaise(totalCurrent, totalInvested)
        val netPct = computeGainLossPercent(totalCurrent, totalInvested)

        val eligible = summaries.filter { it.investment.investedPaise > 0L || it.investment.currentValuePaise > 0L }
        val best = eligible.maxWithOrNull(compareBy<InvestmentSummary> { it.gainLossPercent }.thenBy { it.gainLossPaise })
        val worst = eligible.minWithOrNull(compareBy<InvestmentSummary> { it.gainLossPercent }.thenBy { it.gainLossPaise })

        return PortfolioSummary(
            totalInvestedPaise = totalInvested,
            totalCurrentValuePaise = totalCurrent,
            netGainLossPaise = netGl,
            netGainLossPercent = netPct,
            bestPerformer = best,
            worstPerformer = if (eligible.size >= 2) worst else worst
        )
    }

    fun filterSummaries(
        summaries: List<InvestmentSummary>,
        assetType: String = "all",
        performance: String = "all"
    ): List<InvestmentSummary> {
        return summaries.filter { s ->
            val assetMatch = assetType == "all" || s.investment.assetType.equals(assetType, ignoreCase = true)
            val perfMatch = when (performance) {
                "profit" -> s.gainLossPaise > 0L
                "loss" -> s.gainLossPaise < 0L
                else -> true
            }
            assetMatch && perfMatch
        }
    }

    fun cutoffDateForTimeframe(timeframe: String, today: LocalDate = LocalDate.now()): String? {
        return when (timeframe.uppercase(Locale.US)) {
            "1M" -> today.minusMonths(1).toString()
            "3M" -> today.minusMonths(3).toString()
            "6M" -> today.minusMonths(6).toString()
            "1Y" -> today.minusYears(1).toString()
            else -> null
        }
    }

    fun filterValuationsByTimeframe(
        summaries: List<InvestmentSummary>,
        timeframe: String,
        today: LocalDate = LocalDate.now()
    ): List<InvestmentValuationRow> {
        val cutoff = cutoffDateForTimeframe(timeframe, today)
        return summaries
            .flatMap { it.valuationsAsc }
            .filter { row -> cutoff == null || row.entity.date >= cutoff }
            .sortedWith(compareByDescending<InvestmentValuationRow> { it.entity.date }.thenByDescending { it.entity.createdAt }.thenByDescending { it.entity.id })
    }

    /**
     * Builds an aggregated portfolio valuation timeline across [summaries] within [timeframe].
     * Carries forward each investment's most recent known valuation on every checkpoint date
     * so Peak and Dip markers accurately represent combined portfolio performance.
     */
    fun buildTimelinePoints(
        summaries: List<InvestmentSummary>,
        timeframe: String,
        today: LocalDate = LocalDate.now()
    ): List<TimelinePoint> {
        if (summaries.isEmpty()) return emptyList()
        val cutoff = cutoffDateForTimeframe(timeframe, today)
        val allDates = summaries
            .flatMap { it.valuationsAsc }
            .map { it.entity.date }
            .filter { cutoff == null || it >= cutoff }
            .distinct()
            .sorted()

        if (allDates.isEmpty()) return emptyList()

        val rawPoints = allDates.map { date ->
            var valueSum = 0L
            var investedSum = 0L
            for (s in summaries) {
                val latestOnOrBefore = s.valuationsAsc.lastOrNull { it.entity.date <= date }
                if (latestOnOrBefore != null) {
                    valueSum += latestOnOrBefore.entity.valuePaise
                    investedSum += latestOnOrBefore.entity.investedPaise
                }
            }
            Triple(date, valueSum, investedSum)
        }

        val maxVal = rawPoints.maxOf { it.second }
        val minVal = rawPoints.minOf { it.second }
        var peakMarked = false
        var dipMarked = false

        return rawPoints.map { (date, valP, invP) ->
            val markPeak = !peakMarked && valP == maxVal && maxVal != minVal
            if (markPeak) peakMarked = true
            val markDip = !dipMarked && valP == minVal && maxVal != minVal
            if (markDip) dipMarked = true
            TimelinePoint(
                date = date,
                valuePaise = valP,
                investedPaise = invP,
                isPeak = markPeak,
                isDip = markDip
            )
        }
    }

    fun parseAmountPaise(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "").replace("₹", "").trim()
        if (cleaned.isEmpty()) return 0L
        if (cleaned.startsWith("-")) return null
        val regex = Regex("""^\d+(\.\d{0,2})?$""")
        if (!regex.matches(cleaned)) return null
        return runCatching {
            BigDecimal(cleaned)
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    fun parseUnitsMilli(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return 0L
        if (cleaned.startsWith("-")) return null
        val regex = Regex("""^\d+(\.\d{0,3})?$""")
        if (!regex.matches(cleaned)) return null
        return runCatching {
            BigDecimal(cleaned)
                .movePointRight(3)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    fun formatPaiseForInput(paise: Long): String {
        if (paise <= 0L) return ""
        val whole = paise / 100L
        val frac = paise % 100L
        return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(2, '0')}".trimEnd('0')
    }

    fun formatUnitsForInput(unitsMilli: Long): String {
        if (unitsMilli <= 0L) return ""
        val whole = unitsMilli / 1000L
        val frac = unitsMilli % 1000L
        return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(3, '0')}".trimEnd('0')
    }

    fun paiseToExactDouble(paise: Long): Double = BigDecimal.valueOf(paise, 2).toDouble()

    fun formatPaise(paise: Long, compact: Boolean = false): String =
        MemberExpenseReportEngine.formatMinorUnits(paise, compact = compact)

    fun formatSignedPaise(paise: Long): String {
        return when {
            paise > 0L -> "+${formatPaise(paise)}"
            paise < 0L -> formatPaise(paise)
            else -> formatPaise(0L)
        }
    }

    fun formatSignedPercent(pct: Double): String {
        val formatted = String.format(Locale.US, "%.2f", kotlin.math.abs(pct)).trimEnd('0').trimEnd('.')
        val num = if (formatted.isEmpty()) "0" else formatted
        return when {
            pct > 0.0 -> "+$num%"
            pct < 0.0 -> "−$num%"
            else -> "0%"
        }
    }
}
