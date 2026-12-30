package com.example.domain.statement

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Local SharedPreferences-backed store for user-defined Merchant Rules.
 * Keeps Room DB strictly on version = 15 with zero schema migrations.
 * Never logs or persists sensitive account/card numbers or passwords.
 */
class MerchantRulesStore(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    companion object {
        const val PREFS_NAME = "merchant_rules_prefs"
        private const val KEY_RULES_JSON = "rules_json_v1"
        private const val EXPORT_FORMAT = "pocket_manager_merchant_rules"
        private const val EXPORT_SCHEMA_VERSION = 1

        private val VALID_TX_TYPES = setOf("expense", "income", "transfer")
        private val VALID_FEE_KINDS = setOf("card_fee", "loan_interest", "late_fee", "card_bill_payment")
        private val NON_ALNUM_SPACE = Regex("""[^a-z0-9\s]+""")
        private val MULTI_SPACE = Regex("""\s+""")

        fun normalizePattern(raw: String): String {
            return raw.trim()
                .lowercase(Locale.ROOT)
                .replace(NON_ALNUM_SPACE, " ")
                .replace(MULTI_SPACE, " ")
                .trim()
        }
    }

    fun loadRules(): List<MerchantRule> {
        val raw = prefs.getString(KEY_RULES_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return parseRulesArray(raw)
    }

    fun upsertRule(rule: MerchantRule): MerchantRule? {
        val cleanPattern = normalizePattern(rule.pattern)
        if (cleanPattern.length < 2) return null

        val cleanTxType = rule.txType.trim().lowercase(Locale.ROOT)
            .takeIf { it in VALID_TX_TYPES } ?: "expense"
        val cleanFeeKind = rule.feeKind?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it in VALID_FEE_KINDS }
        val cleanId = rule.id.trim().ifBlank { UUID.randomUUID().toString() }
        val cleanDisplay = rule.displayName.trim().ifBlank { cleanPattern }

        val normalizedRule = rule.copy(
            id = cleanId,
            pattern = cleanPattern,
            displayName = cleanDisplay,
            txType = cleanTxType,
            feeKind = cleanFeeKind,
            updatedAt = System.currentTimeMillis()
        )

        val current = loadRules().toMutableList()
        val existingIdx = current.indexOfFirst { it.id == cleanId || it.pattern == cleanPattern }
        if (existingIdx >= 0) {
            val keepId = current[existingIdx].id
            current[existingIdx] = normalizedRule.copy(id = keepId)
        } else {
            current.add(normalizedRule)
        }
        persistRules(current)
        return if (existingIdx >= 0) current[existingIdx] else normalizedRule
    }

    fun deleteRule(id: String): Boolean {
        if (id.isBlank()) return false
        val current = loadRules()
        val next = current.filterNot { it.id == id }
        if (next.size == current.size) return false
        persistRules(next)
        return true
    }

    /**
     * Finds the best matching rule, preferring the longest normalized pattern first
     * so specific merchant rules always outrank generic tokens.
     */
    fun findMatchingRule(
        merchantKey: String,
        scrubbedNarration: String,
        rules: List<MerchantRule> = loadRules()
    ): MerchantRule? {
        if (rules.isEmpty()) return null
        val normKey = normalizePattern(merchantKey)
        val normKeyCollapsed = normKey.replace(" ", "")
        val normNarr = normalizePattern(scrubbedNarration)
        val normNarrTokens = normNarr.split(' ').filter { it.isNotEmpty() }.toSet()

        return rules
            .sortedWith(
                compareByDescending<MerchantRule> { it.pattern.length }
                    .thenByDescending { it.updatedAt }
            )
            .firstOrNull { rule ->
                val pat = normalizePattern(rule.pattern)
                if (pat.length < 2) return@firstOrNull false
                val patCollapsed = pat.replace(" ", "")
                when {
                    normKey.isNotEmpty() && (normKey == pat || normKeyCollapsed == patCollapsed) -> true
                    normKey.isNotEmpty() && normKeyCollapsed.contains(patCollapsed) -> true
                    pat.contains(' ') -> normNarr.contains(pat)
                    else -> pat in normNarrTokens || (pat.length >= 4 && normNarr.contains(pat))
                }
            }
    }

    fun exportRulesJson(): String {
        val rules = loadRules()
        val arr = serializeRulesArray(rules)
        return JSONObject().apply {
            put("format", EXPORT_FORMAT)
            put("schemaVersion", EXPORT_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("rules", arr)
        }.toString(2)
    }

    /**
     * Imports rules from JSON string (either wrapped export object or raw JSON array).
     * Crash-safe on malformed input. Returns count of imported/updated rules.
     */
    fun importRulesJson(raw: String, merge: Boolean = true): Int {
        val cleaned = raw.trim().removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return 0

        val rulesJsonText = runCatching {
            if (cleaned.startsWith("[")) {
                cleaned
            } else {
                val obj = JSONObject(cleaned)
                val arr = obj.optJSONArray("rules") ?: return 0
                arr.toString()
            }
        }.getOrNull() ?: return 0

        val incoming = parseRulesArray(rulesJsonText)
        if (incoming.isEmpty()) return 0

        val target = if (merge) loadRules().toMutableList() else mutableListOf()
        var applied = 0
        for (rule in incoming) {
            val cleanPat = normalizePattern(rule.pattern)
            if (cleanPat.length < 2) continue
            val cleanRule = rule.copy(pattern = cleanPat)
            val idx = target.indexOfFirst { it.id == cleanRule.id || it.pattern == cleanPat }
            if (idx >= 0) {
                target[idx] = cleanRule.copy(id = target[idx].id, updatedAt = System.currentTimeMillis())
            } else {
                target.add(cleanRule.copy(updatedAt = System.currentTimeMillis()))
            }
            applied++
        }
        persistRules(target)
        return applied
    }

    private fun persistRules(rules: List<MerchantRule>) {
        prefs.edit().putString(KEY_RULES_JSON, serializeRulesArray(rules).toString()).apply()
    }

    private fun serializeRulesArray(rules: List<MerchantRule>): JSONArray {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("pattern", r.pattern)
                    put("displayName", r.displayName)
                    put("mode", r.mode.name)
                    put("txType", r.txType)
                    r.categoryId?.let { put("categoryId", it) }
                    r.toAccountId?.let { put("toAccountId", it) }
                    r.feeKind?.let { put("feeKind", it) }
                    put("markRefund", r.markRefund)
                    put("updatedAt", r.updatedAt)
                }
            )
        }
        return arr
    }

    private fun parseRulesArray(rawJson: String): List<MerchantRule> {
        return runCatching {
            val arr = JSONArray(rawJson)
            val out = mutableListOf<MerchantRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pattern = normalizePattern(obj.optString("pattern", ""))
                if (pattern.length < 2) continue
                val id = obj.optString("id", "").trim().ifBlank { UUID.randomUUID().toString() }
                val displayName = obj.optString("displayName", pattern).trim().ifBlank { pattern }
                val modeStr = obj.optString("mode", MerchantRuleMode.AUTO.name).trim().uppercase(Locale.ROOT)
                val mode = if (modeStr == MerchantRuleMode.ALWAYS_ASK.name) {
                    MerchantRuleMode.ALWAYS_ASK
                } else {
                    MerchantRuleMode.AUTO
                }
                val txType = obj.optString("txType", "expense").trim().lowercase(Locale.ROOT)
                    .takeIf { it in VALID_TX_TYPES } ?: "expense"
                val categoryId = if (obj.has("categoryId") && !obj.isNull("categoryId")) {
                    obj.optInt("categoryId", 0).takeIf { it > 0 }
                } else null
                val toAccountId = if (obj.has("toAccountId") && !obj.isNull("toAccountId")) {
                    obj.optInt("toAccountId", 0).takeIf { it > 0 }
                } else null
                val feeKind = if (obj.has("feeKind") && !obj.isNull("feeKind")) {
                    obj.optString("feeKind", "").trim().lowercase(Locale.ROOT)
                        .takeIf { it in VALID_FEE_KINDS }
                } else null
                val markRefund = obj.optBoolean("markRefund", false)
                val updatedAt = obj.optLong("updatedAt", 0L)
                out.add(
                    MerchantRule(
                        id = id,
                        pattern = pattern,
                        displayName = displayName,
                        mode = mode,
                        txType = txType,
                        categoryId = categoryId,
                        toAccountId = toAccountId,
                        feeKind = feeKind,
                        markRefund = markRefund,
                        updatedAt = updatedAt
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
