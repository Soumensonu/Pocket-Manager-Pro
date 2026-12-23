package com.example.domain

import android.content.Context
import org.json.JSONObject

/**
 * Lightweight SharedPreferences + org.json store for custom budget template suggested percentages
 * (basis points: 10000 = 100.00%), keeping Room DB strictly on version 15 with zero schema changes.
 */
object BudgetTemplatePctPrefs {
    private const val PREFS_NAME = "budget_template_pct_prefs"

    private fun keyFor(dbName: String, templateId: Int): String {
        val cleanDb = dbName.trim().ifBlank { "default" }
        return "${cleanDb}_tpl_$templateId"
    }

    fun getSuggestedBpsMap(context: Context, dbName: String, templateId: Int): Map<Int, Int> {
        if (templateId <= 0) return emptyMap()
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(keyFor(dbName, templateId), null)
            ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<Int, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val catId = k.toIntOrNull() ?: continue
                val bps = obj.optInt(k, 0)
                if (bps > 0) result[catId] = bps.coerceAtMost(100_000)
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveSuggestedBpsMap(
        context: Context,
        dbName: String,
        templateId: Int,
        bpsByCategoryId: Map<Int, Int>
    ) {
        if (templateId <= 0) return
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleaned = bpsByCategoryId.filterValues { it > 0 }
        if (cleaned.isEmpty()) {
            prefs.edit().remove(keyFor(dbName, templateId)).apply()
            return
        }
        val obj = JSONObject()
        cleaned.forEach { (catId, bps) ->
            obj.put(catId.toString(), bps.coerceIn(1, 100_000))
        }
        prefs.edit().putString(keyFor(dbName, templateId), obj.toString()).apply()
    }

    fun deleteTemplatePct(context: Context, dbName: String, templateId: Int) {
        if (templateId <= 0) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyFor(dbName, templateId))
            .apply()
    }
}
