package com.example.domain

import com.example.data.BudgetEntity

/**
 * Deduplicated active budget plan chip option for a selected expense date.
 */
data class ActiveBudgetPlanOption(
    val planKey: String,
    val label: String,
    val iconKey: String?,
    val isEvent: Boolean,
    val startDate: String,
    val endDate: String
)

/**
 * Single source of truth for multi-budget plan keys, event-period detection,
 * and active plan option building across Engine, ViewModel, and UI.
 */
object BudgetPlanKeys {

    fun planKeyFor(b: BudgetEntity): String {
        val tid = b.templateId
        return if (tid != null) {
            "group:$tid:${b.startDate}:${b.endDate}"
        } else {
            "single:${b.id}"
        }
    }

    fun isEventBudget(b: BudgetEntity): Boolean {
        return b.period.equals("event", ignoreCase = true)
    }

    fun isEventBudget(period: String?): Boolean {
        return period.equals("event", ignoreCase = true)
    }

    /**
     * Returns deduplicated budget plan options whose date range covers [date].
     * Event plans are listed first, followed by regular/monthly plans.
     */
    fun activePlanOptionsForDate(
        budgets: List<BudgetDetail>,
        date: String,
        templateNamesById: Map<Int, String> = emptyMap(),
        templateIconsById: Map<Int, String> = emptyMap(),
        defaultGroupLabel: String = "Budget Plan"
    ): List<ActiveBudgetPlanOption> {
        if (date.isBlank()) return emptyList()
        val matching = budgets.filter { date in it.startDate..it.endDate }
        if (matching.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, MutableList<BudgetDetail>>()
        matching.forEach { b ->
            val key = planKeyFor(b.entity)
            grouped.getOrPut(key) { mutableListOf() }.add(b)
        }

        return grouped.entries.map { (key, rows) ->
            val first = rows.first()
            val tid = first.entity.templateId
            val label = if (tid != null) {
                templateNamesById[tid]?.takeIf { it.isNotBlank() }
                    ?: first.name.takeIf { it.isNotBlank() }
                    ?: defaultGroupLabel
            } else {
                first.name
            }
            val iconKey = if (tid != null) {
                templateIconsById[tid] ?: first.entity.iconKey
            } else {
                first.entity.iconKey
            }
            val isEvent = rows.any { isEventBudget(it.entity) }
            val minStart = rows.minOf { it.startDate }
            val maxEnd = rows.maxOf { it.endDate }
            ActiveBudgetPlanOption(
                planKey = key,
                label = label,
                iconKey = iconKey,
                isEvent = isEvent,
                startDate = minStart,
                endDate = maxEnd
            )
        }.sortedWith(
            compareByDescending<ActiveBudgetPlanOption> { it.isEvent }
                .thenBy { it.label.lowercase() }
        )
    }
}
