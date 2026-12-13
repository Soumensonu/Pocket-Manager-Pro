package com.example.domain

import com.example.data.FamilyMemberEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportPeriodPreset(val label: String, val tag: String) {
    THIS_MONTH("This Month", "this_month"),
    LAST_MONTH("Last Month", "last_month"),
    QUARTERLY("Quarterly", "quarterly"),
    THIS_YEAR("This Year", "this_year"),
    ALL_TIME("All Time", "all_time"),
    CUSTOM("Custom", "custom")
}

data class ReportDateRange(
    val startDate: String?, // YYYY-MM-DD inclusive, null means unbounded (All Time)
    val endDate: String?,   // YYYY-MM-DD inclusive, null means unbounded (All Time)
    val displayLabel: String
)

data class MemberComparisonRow(
    val memberId: Int,
    val name: String,
    val relationship: String,
    val isActive: Boolean,
    val totalPaise: Long,
    val txCount: Int,
    val shareOfSpecificBp: Long // basis points (0..10000 => 0.0%..100.0%)
)

data class MemberCategoryBreakdownRow(
    val categoryName: String,
    val colorHex: String,
    val totalPaise: Long,
    val txCount: Int,
    val shareBp: Long // basis points (0..10000)
)

data class MemberDetailedReport(
    val memberId: Int,
    val name: String,
    val relationship: String,
    val isActive: Boolean,
    val periodTotalPaise: Long,
    val periodTxCount: Int,
    val shareOfSpecificBp: Long,
    val thisMonthPaise: Long,
    val lastMonthPaise: Long,
    val thisYearPaise: Long,
    val categoryBreakdown: List<MemberCategoryBreakdownRow>,
    val transactions: List<TxRow>
)

data class ExpenseAttributionSummary(
    val range: ReportDateRange,
    val totalExpensePaise: Long,
    val totalExpenseCount: Int,
    val generalExpensePaise: Long,
    val generalExpenseCount: Int,
    val specificExpensePaise: Long,
    val specificExpenseCount: Int,
    val generalShareBp: Long,
    val specificShareBp: Long,
    val rankedMembers: List<MemberComparisonRow>,
    val selectableMembers: List<MemberComparisonRow>
)

/**
 * Pure integer/Long minor-unit (paise/cents) expense attribution aggregator.
 * Aggregates directly from existing stored TransactionEntity / TxRow records with zero
 * floating-point accumulation and zero double-counting of workspace totals.
 */
object MemberExpenseReportEngine {

    /**
     * Converts a stored numeric amount cleanly into exact integer minor units (paise/cents)
     * using BigDecimal string representation to avoid binary floating-point drift.
     */
    fun toMinorUnits(amount: Double): Long {
        if (!amount.isFinite()) return 0L
        return try {
            BigDecimal.valueOf(amount)
                .movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            0L
        }
    }

    /**
     * Formats exact Long minor units (paise/cents) with the active currency symbol and digit style,
     * without converting back to Float/Double.
     */
    fun formatMinorUnits(paise: Long, compact: Boolean = false): String {
        val negative = paise < 0L
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(paise)
        val whole = absPaise / 100L
        val frac = (absPaise % 100L).toInt()
        val symbol = FormatUtils.currencySymbol()
        val prefix = if (negative) "−" else ""

        if (compact && whole >= 1_000L) {
            val compactBody = formatCompactWhole(whole)
            return "$prefix$symbol${FormatUtils.bn(compactBody)}"
        }

        val groupedWhole = if (FormatUtils.currentCurrency == CurrencyCode.INR) {
            groupIndianLong(whole)
        } else {
            groupUsLong(whole)
        }
        val decSuffix = if (frac != 0) ".${frac.toString().padStart(2, '0')}" else ""
        return "$prefix$symbol${FormatUtils.bn(groupedWhole + decSuffix)}"
    }

    private fun formatCompactWhole(whole: Long): String {
        return if (FormatUtils.currentCurrency == CurrencyCode.USD) {
            when {
                whole >= 1_000_000_000L -> formatScaled(whole, 1_000_000_000L, 100L, "B")
                whole >= 1_000_000L -> formatScaled(whole, 1_000_000L, 100L, "M")
                whole >= 1_000L -> formatScaled(whole, 1_000L, 10L, "K")
                else -> groupUsLong(whole)
            }
        } else {
            when {
                whole >= 10_000_000L -> formatScaled(whole, 10_000_000L, 100L, "Cr")
                whole >= 100_000L -> formatScaled(whole, 100_000L, 100L, "L")
                whole >= 1_000L -> formatScaled(whole, 1_000L, 10L, "K")
                else -> groupIndianLong(whole)
            }
        }
    }

    private fun formatScaled(value: Long, unit: Long, decimalScale: Long, suffix: String): String {
        val scaled = (value * decimalScale + unit / 2L) / unit
        val major = scaled / decimalScale
        val minor = scaled % decimalScale
        return if (minor == 0L) {
            "$major$suffix"
        } else {
            val decimals = if (decimalScale == 100L) minor.toString().padStart(2, '0').trimEnd('0') else minor.toString()
            "$major.$decimals$suffix"
        }
    }

    private fun groupIndianLong(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val rest = str.substring(0, str.length - 3)
        val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
        return "$groupedRest,$lastThree"
    }

    private fun groupUsLong(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        return str.reversed().chunked(3).joinToString(",").reversed()
    }

    /**
     * Computes percentage in basis points (0..10000 where 10000 == 100.0%) using exact Long math.
     */
    fun shareBasisPoints(partPaise: Long, totalPaise: Long): Long {
        if (totalPaise <= 0L || partPaise <= 0L) return 0L
        return ((partPaise * 10_000L) + (totalPaise / 2L)) / totalPaise
    }

    /**
     * Formats basis points (0..10000) into e.g. "34.5%" or "35%" using active regional digits.
     */
    fun formatBasisPointsPct(bp: Long, showOneDecimal: Boolean = true): String {
        val clamped = bp.coerceIn(0L, 10_000L)
        if (!showOneDecimal) {
            val wholePct = (clamped + 50L) / 100L
            return "${FormatUtils.bn(wholePct)}%"
        }
        val tenths = (clamped + 5L) / 10L // 0..1000 => 0.0..100.0
        val whole = tenths / 10L
        val dec = tenths % 10L
        return if (dec == 0L) {
            "${FormatUtils.bn(whole)}%"
        } else {
            "${FormatUtils.bn(whole)}.${FormatUtils.bn(dec)}%"
        }
    }

    fun resolveDateRange(
        preset: ReportPeriodPreset,
        customStart: String,
        customEnd: String,
        now: Date = Date()
    ): ReportDateRange {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance().apply { time = now }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0-based

        return when (preset) {
            ReportPeriodPreset.THIS_MONTH -> {
                val startCal = Calendar.getInstance().apply { set(year, month, 1, 0, 0, 0) }
                val endCal = Calendar.getInstance().apply {
                    set(year, month, startCal.getActualMaximum(Calendar.DAY_OF_MONTH), 0, 0, 0)
                }
                val start = sdf.format(startCal.time)
                val end = sdf.format(endCal.time)
                val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.US).format(startCal.time)
                ReportDateRange(start, end, FormatUtils.bn(monthLabel))
            }

            ReportPeriodPreset.LAST_MONTH -> {
                val prevCal = Calendar.getInstance().apply {
                    set(year, month, 1, 0, 0, 0)
                    add(Calendar.MONTH, -1)
                }
                val start = sdf.format(prevCal.time)
                val endCal = Calendar.getInstance().apply {
                    time = prevCal.time
                    set(Calendar.DAY_OF_MONTH, prevCal.getActualMaximum(Calendar.DAY_OF_MONTH))
                }
                val end = sdf.format(endCal.time)
                val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.US).format(prevCal.time)
                ReportDateRange(start, end, FormatUtils.bn(monthLabel))
            }

            ReportPeriodPreset.QUARTERLY -> {
                val quarterIdx = month / 3 // 0..3
                val qStartMonth = quarterIdx * 3
                val qEndMonth = qStartMonth + 2
                val startCal = Calendar.getInstance().apply { set(year, qStartMonth, 1, 0, 0, 0) }
                val endCal = Calendar.getInstance().apply {
                    set(year, qEndMonth, 1, 0, 0, 0)
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                }
                val start = sdf.format(startCal.time)
                val end = sdf.format(endCal.time)
                val qNum = quarterIdx + 1
                ReportDateRange(
                    startDate = start,
                    endDate = end,
                    displayLabel = "Q${FormatUtils.bn(qNum)} ${FormatUtils.bn(year)} · ${FormatUtils.shortDate(start)} – ${FormatUtils.shortDate(end)}"
                )
            }

            ReportPeriodPreset.THIS_YEAR -> {
                val start = String.format(Locale.US, "%04d-01-01", year)
                val end = String.format(Locale.US, "%04d-12-31", year)
                ReportDateRange(start, end, "Year ${FormatUtils.bn(year)}")
            }

            ReportPeriodPreset.ALL_TIME -> {
                ReportDateRange(null, null, "All recorded expenses")
            }

            ReportPeriodPreset.CUSTOM -> {
                val validStart = customStart.takeIf { it.length == 10 }
                val validEnd = customEnd.takeIf { it.length == 10 }
                val (s, e) = if (validStart != null && validEnd != null && validStart > validEnd) {
                    validEnd to validStart
                } else {
                    validStart to validEnd
                }
                val label = when {
                    s != null && e != null -> "${FormatUtils.formatDate(s)} – ${FormatUtils.formatDate(e)}"
                    s != null -> "From ${FormatUtils.formatDate(s)}"
                    e != null -> "Up to ${FormatUtils.formatDate(e)}"
                    else -> "Select custom dates"
                }
                ReportDateRange(s, e, label)
            }
        }
    }

    private fun isInRange(dateStr: String, range: ReportDateRange): Boolean {
        val clean = dateStr.take(10)
        if (clean.length < 10) return range.startDate == null && range.endDate == null
        val s = range.startDate
        val e = range.endDate
        if (s != null && clean < s) return false
        if (e != null && clean > e) return false
        return true
    }

    fun buildSummary(
        txs: List<TxRow>,
        members: List<FamilyMemberEntity>,
        range: ReportDateRange
    ): ExpenseAttributionSummary {
        val memberById = members.associateBy { it.id }

        var generalPaise = 0L
        var generalCount = 0
        var specificPaise = 0L
        var specificCount = 0

        val memberTotals = LinkedHashMap<Int, Long>()
        val memberCounts = LinkedHashMap<Int, Int>()

        for (t in txs) {
            if (t.type != "expense") continue
            if (!isInRange(t.date, range)) continue

            val paise = toMinorUnits(t.amount)
            val bId = t.beneficiaryMemberId
            if (bId == null) {
                generalPaise += paise
                generalCount += 1
            } else {
                specificPaise += paise
                specificCount += 1
                memberTotals[bId] = (memberTotals[bId] ?: 0L) + paise
                memberCounts[bId] = (memberCounts[bId] ?: 0) + 1
            }
        }

        val totalExpensePaise = generalPaise + specificPaise
        val totalExpenseCount = generalCount + specificCount

        // Ranked comparison rows: every member with expenses in the selected period
        // (including deactivated members with historical expenses), sorted highest-first.
        val rankedWithSpend = memberTotals.entries
            .map { (id, paise) ->
                val meta = memberById[id]
                MemberComparisonRow(
                    memberId = id,
                    name = meta?.name ?: "Member #$id",
                    relationship = meta?.relationship ?: "Other",
                    isActive = meta?.isActive ?: false,
                    totalPaise = paise,
                    txCount = memberCounts[id] ?: 0,
                    shareOfSpecificBp = shareBasisPoints(paise, specificPaise)
                )
            }
            .sortedWith(
                compareByDescending<MemberComparisonRow> { it.totalPaise }
                    .thenBy { it.name.lowercase() }
            )

        // Selectable members for Section C: all members with spend in period, plus remaining active members
        // (and any inactive members who have expenses in all-time history so users can still inspect them).
        val historicalMemberIds = txs
            .asSequence()
            .filter { it.type == "expense" && it.beneficiaryMemberId != null }
            .mapNotNull { it.beneficiaryMemberId }
            .toSet()

        val includedIds = rankedWithSpend.map { it.memberId }.toHashSet()
        val extraSelectable = members
            .filter { m -> m.id !in includedIds && (m.isActive || m.id in historicalMemberIds) }
            .sortedWith(compareByDescending<FamilyMemberEntity> { it.isActive }.thenBy { it.name.lowercase() })
            .map { m ->
                MemberComparisonRow(
                    memberId = m.id,
                    name = m.name,
                    relationship = m.relationship,
                    isActive = m.isActive,
                    totalPaise = 0L,
                    txCount = 0,
                    shareOfSpecificBp = 0L
                )
            }

        return ExpenseAttributionSummary(
            range = range,
            totalExpensePaise = totalExpensePaise,
            totalExpenseCount = totalExpenseCount,
            generalExpensePaise = generalPaise,
            generalExpenseCount = generalCount,
            specificExpensePaise = specificPaise,
            specificExpenseCount = specificCount,
            generalShareBp = shareBasisPoints(generalPaise, totalExpensePaise),
            specificShareBp = shareBasisPoints(specificPaise, totalExpensePaise),
            rankedMembers = rankedWithSpend,
            selectableMembers = rankedWithSpend + extraSelectable
        )
    }

    fun buildMemberDetail(
        memberId: Int,
        txs: List<TxRow>,
        members: List<FamilyMemberEntity>,
        range: ReportDateRange,
        periodSpecificTotalPaise: Long,
        now: Date = Date()
    ): MemberDetailedReport? {
        val meta = members.find { it.id == memberId }
        val thisMonthRange = resolveDateRange(ReportPeriodPreset.THIS_MONTH, "", "", now)
        val lastMonthRange = resolveDateRange(ReportPeriodPreset.LAST_MONTH, "", "", now)
        val thisYearRange = resolveDateRange(ReportPeriodPreset.THIS_YEAR, "", "", now)

        var periodTotalPaise = 0L
        var thisMonthPaise = 0L
        var lastMonthPaise = 0L
        var thisYearPaise = 0L

        val periodTxs = ArrayList<TxRow>()
        val catTotals = LinkedHashMap<String, Long>()
        val catCounts = LinkedHashMap<String, Int>()
        val catColors = LinkedHashMap<String, String>()

        for (t in txs) {
            if (t.type != "expense" || t.beneficiaryMemberId != memberId) continue
            val paise = toMinorUnits(t.amount)

            if (isInRange(t.date, thisMonthRange)) thisMonthPaise += paise
            if (isInRange(t.date, lastMonthRange)) lastMonthPaise += paise
            if (isInRange(t.date, thisYearRange)) thisYearPaise += paise

            if (isInRange(t.date, range)) {
                periodTotalPaise += paise
                periodTxs.add(t)

                val catLabel = t.categoryName ?: t.parentName ?: "Uncategorised"
                catTotals[catLabel] = (catTotals[catLabel] ?: 0L) + paise
                catCounts[catLabel] = (catCounts[catLabel] ?: 0) + 1
                if (!catColors.containsKey(catLabel)) {
                    catColors[catLabel] = t.categoryColor
                }
            }
        }

        if (meta == null && periodTxs.isEmpty() && thisYearPaise == 0L) return null

        val categoryBreakdown = catTotals.entries
            .map { (catName, paise) ->
                MemberCategoryBreakdownRow(
                    categoryName = catName,
                    colorHex = catColors[catName] ?: "#0b6b54",
                    totalPaise = paise,
                    txCount = catCounts[catName] ?: 0,
                    shareBp = shareBasisPoints(paise, periodTotalPaise)
                )
            }
            .sortedByDescending { it.totalPaise }

        val chronologicalTxs = periodTxs.sortedWith(
            compareByDescending<TxRow> { it.date }
                .thenByDescending { it.id }
        )

        return MemberDetailedReport(
            memberId = memberId,
            name = meta?.name ?: "Member #$memberId",
            relationship = meta?.relationship ?: "Other",
            isActive = meta?.isActive ?: false,
            periodTotalPaise = periodTotalPaise,
            periodTxCount = chronologicalTxs.size,
            shareOfSpecificBp = shareBasisPoints(periodTotalPaise, periodSpecificTotalPaise),
            thisMonthPaise = thisMonthPaise,
            lastMonthPaise = lastMonthPaise,
            thisYearPaise = thisYearPaise,
            categoryBreakdown = categoryBreakdown,
            transactions = chronologicalTxs
        )
    }
}
