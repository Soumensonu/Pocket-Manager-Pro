package com.example.domain.aiimport

import com.example.data.AccountEntity
import com.example.data.BudgetEntity
import com.example.data.CategoryEntity
import com.example.data.DebtEntity
import com.example.data.PersonEntity
import com.example.data.ReminderEntity
import com.example.data.TransactionEntity
import com.example.domain.ChecklistPricing
import com.example.domain.FinanceEngine
import com.example.viewmodel.budgetPaiseToExactDouble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.util.Locale

object AiImportParser {
    const val MAX_PAYLOAD_BYTES = 1_048_576 // 1 MB UTF-8
    const val MAX_CHECKLISTS = 50
    const val MAX_ITEMS_PER_CHECKLIST = 500
    const val MAX_TRANSACTIONS = 200
    const val MAX_NOTES = 100
    const val MAX_REMINDERS = 100
    const val MAX_BUDGET_PLANS = 20
    const val MAX_BUDGET_CATEGORIES_TOTAL = 100
    const val MAX_BUDGET_ITEMS_TOTAL = 300
    const val MAX_DEBTS = 100

    private const val FORMAT_AI_IMPORT = "pocket_manager_ai_import"
    private const val FORMAT_LEGACY_CHECKLISTS = "pocket_manager_checklists"
    private const val DEFAULT_NOTE_COLOR = "#ffffff"

    private val FENCE_REGEX = Regex("""```(?:json)?\s*([\s\S]*?)\s*```""", RegexOption.IGNORE_CASE)
    private val HEX_COLOR_REGEX = Regex("""^#[0-9a-fA-F]{6}$""")
    private val YMD_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
    private val YMD_HM_REGEX = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})$""")
    private val VALID_TX_TYPES = setOf("income", "expense", "transfer")
    private val VALID_RECURRENCES = setOf("none", "daily", "weekly", "monthly", "yearly")
    private val VALID_BUDGET_PERIODS = setOf("monthly", "weekly", "yearly", "event")
    private val VALID_RATE_PERIODS = setOf("monthly", "yearly")
    private val VALID_INTEREST_METHODS = setOf("flat", "reducing")
    private val VALID_LENDER_TYPES = setOf("bank", "govt_group", "local_group", "individual")

    suspend fun parse(
        rawInput: String,
        activeAccounts: List<AccountEntity> = emptyList(),
        categories: List<CategoryEntity> = emptyList(),
        existingTransactions: List<TransactionEntity> = emptyList(),
        existingReminders: List<ReminderEntity> = emptyList(),
        existingBudgets: List<BudgetEntity> = emptyList(),
        existingDebts: List<DebtEntity> = emptyList(),
        existingPeople: List<PersonEntity> = emptyList()
    ): AiImportParseResult = withContext(Dispatchers.IO) {
        val stripped = stripBomAndCodeFence(rawInput)
        if (stripped.isEmpty()) {
            return@withContext AiImportParseResult.Error(AiImportErrorType.EMPTY_INPUT)
        }
        val byteLen = stripped.toByteArray(Charsets.UTF_8).size
        if (byteLen > MAX_PAYLOAD_BYTES) {
            return@withContext AiImportParseResult.Error(
                AiImportErrorType.PAYLOAD_TOO_LARGE,
                detail = "${byteLen / 1024} KB"
            )
        }

        val root = runCatching { JSONObject(stripped) }.getOrNull()
            ?: return@withContext AiImportParseResult.Error(AiImportErrorType.INVALID_JSON)

        val format = root.optString("format", "").trim()

        // Full-backup safety guard: never accidentally import a full Pocket Manager backup JSON here
        val looksLikeFullBackup = root.has("exportedAt") ||
            root.has("dbVersion") ||
            (root.has("accounts") && root.has("transactions"))
        if (looksLikeFullBackup && format != FORMAT_AI_IMPORT) {
            return@withContext AiImportParseResult.Error(AiImportErrorType.FULL_BACKUP_DETECTED)
        }

        val hasAnyModuleKey = root.has("checklists") ||
            root.has("transactions") ||
            root.has("notes") ||
            root.has("reminders") ||
            root.has("budgetPlans") ||
            root.has("budgets") ||
            root.has("debts")

        val acceptedFormat = format.isEmpty() ||
            format == FORMAT_AI_IMPORT ||
            format == FORMAT_LEGACY_CHECKLISTS
        if (!acceptedFormat || !hasAnyModuleKey) {
            return@withContext AiImportParseResult.Error(AiImportErrorType.INVALID_JSON)
        }

        val warnings = mutableListOf<String>()
        val nonArchivedAccounts = activeAccounts.filter { !it.isArchived }

        val checklists = if (root.has("checklists")) {
            parseChecklists(root.optJSONArray("checklists"), warnings)
        } else emptyList()

        val rawTransactions = if (root.has("transactions")) {
            parseTransactions(root.optJSONArray("transactions"), nonArchivedAccounts, categories, warnings)
        } else emptyList()
        val transactions = AiImportDuplicateDetector.flagTransactionDuplicates(
            candidates = rawTransactions,
            existingTransactions = existingTransactions
        )

        val notes = if (root.has("notes")) {
            parseNotes(root.optJSONArray("notes"), warnings)
        } else emptyList()

        val rawReminders = if (root.has("reminders")) {
            parseReminders(root.optJSONArray("reminders"), warnings)
        } else emptyList()
        val reminders = AiImportDuplicateDetector.flagReminderDuplicates(
            candidates = rawReminders,
            existingReminders = existingReminders
        )

        val rawBudgetPlans = if (root.has("budgetPlans") || root.has("budgets")) {
            parseBudgetPlans(
                plansArray = root.optJSONArray("budgetPlans"),
                flatBudgetsArray = root.optJSONArray("budgets"),
                categories = categories,
                warnings = warnings
            )
        } else emptyList()
        val budgetPlans = AiImportDuplicateDetector.flagBudgetPlanDuplicates(
            candidates = rawBudgetPlans,
            existingBudgets = existingBudgets
        )

        val rawDebts = if (root.has("debts")) {
            parseDebts(
                debtsArray = root.optJSONArray("debts"),
                existingPeople = existingPeople,
                warnings = warnings
            )
        } else emptyList()
        val debts = AiImportDuplicateDetector.flagDebtDuplicates(
            candidates = rawDebts,
            existingDebts = existingDebts
        )

        if (
            checklists.isEmpty() &&
            transactions.isEmpty() &&
            notes.isEmpty() &&
            reminders.isEmpty() &&
            budgetPlans.isEmpty() &&
            debts.isEmpty()
        ) {
            return@withContext AiImportParseResult.Error(AiImportErrorType.NO_VALID_ITEMS)
        }

        AiImportParseResult.Success(
            AiImportBatch(
                checklists = checklists,
                transactions = transactions,
                notes = notes,
                reminders = reminders,
                budgetPlans = budgetPlans,
                debts = debts,
                warnings = warnings
            )
        )
    }

    private fun parseChecklists(
        checklistsArray: JSONArray?,
        warnings: MutableList<String>
    ): List<ParsedImportChecklist> {
        if (checklistsArray == null) return emptyList()
        val parsedChecklists = mutableListOf<ParsedImportChecklist>()
        var skippedBlankChecklists = 0
        var skippedBlankItems = 0

        val listLimit = minOf(checklistsArray.length(), MAX_CHECKLISTS)
        if (checklistsArray.length() > MAX_CHECKLISTS) {
            warnings.add("Only the first $MAX_CHECKLISTS checklists were loaded (${checklistsArray.length()} found).")
        }

        for (i in 0 until listLimit) {
            val obj = checklistsArray.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) {
                skippedBlankChecklists++
                continue
            }

            val category = obj.optString("category", "").trim().ifEmpty { "General List" }
            val trackCost = if (obj.has("trackCost") && !obj.isNull("trackCost")) {
                obj.optBoolean("trackCost", false)
            } else {
                category.contains("Shopping", ignoreCase = true) ||
                    category.contains("Bazar", ignoreCase = true) ||
                    category.contains("Travel", ignoreCase = true)
            }

            val rawColor = obj.optString("color", "").trim()
            val color = if (HEX_COLOR_REGEX.matches(rawColor)) rawColor else defaultColorForCategory(category)
            val icon = obj.optString("icon", "").trim().ifEmpty { defaultIconForCategory(category) }

            val itemsArray = obj.optJSONArray("items") ?: JSONArray()
            val itemLimit = minOf(itemsArray.length(), MAX_ITEMS_PER_CHECKLIST)
            if (itemsArray.length() > MAX_ITEMS_PER_CHECKLIST) {
                warnings.add("\"$title\" capped at $MAX_ITEMS_PER_CHECKLIST items.")
            }

            val parsedItems = mutableListOf<ParsedImportChecklistItem>()
            var checklistTotalPaise = 0L

            for (j in 0 until itemLimit) {
                val itemObj = itemsArray.optJSONObject(j) ?: continue
                val itemTitle = itemObj.optString("title", "").trim()
                if (itemTitle.isEmpty()) {
                    skippedBlankItems++
                    continue
                }
                val isChecked = itemObj.optBoolean("isChecked", false)
                val (quantityStr, estimatedCostDouble, itemPaise) = parseChecklistItemPricing(itemObj, trackCost)
                checklistTotalPaise += itemPaise

                parsedItems.add(
                    ParsedImportChecklistItem(
                        title = itemTitle,
                        quantity = quantityStr,
                        estimatedCost = estimatedCostDouble,
                        isChecked = isChecked
                    )
                )
            }

            parsedChecklists.add(
                ParsedImportChecklist(
                    localKey = "ai_cl_${i}_${title.hashCode()}",
                    title = title,
                    category = category,
                    trackCost = trackCost,
                    color = color,
                    icon = icon,
                    items = parsedItems,
                    estimatedTotalPaise = checklistTotalPaise
                )
            )
        }

        if (skippedBlankChecklists > 0) {
            warnings.add("Skipped $skippedBlankChecklists checklist(s) with blank titles.")
        }
        if (skippedBlankItems > 0) {
            warnings.add("Skipped $skippedBlankItems checklist item(s) with blank titles.")
        }
        return parsedChecklists
    }

    private fun parseTransactions(
        txArray: JSONArray?,
        activeAccounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        warnings: MutableList<String>
    ): List<ParsedImportTransaction> {
        if (txArray == null) return emptyList()
        val results = mutableListOf<ParsedImportTransaction>()
        var skippedInvalid = 0

        val limit = minOf(txArray.length(), MAX_TRANSACTIONS)
        if (txArray.length() > MAX_TRANSACTIONS) {
            warnings.add("Only the first $MAX_TRANSACTIONS transactions were loaded (${txArray.length()} found).")
        }

        for (i in 0 until limit) {
            val obj = txArray.optJSONObject(i) ?: continue
            val rawType = obj.optString("type", "").trim().lowercase(Locale.ROOT)
            if (rawType !in VALID_TX_TYPES) {
                skippedInvalid++
                continue
            }

            val amountBd = firstNonNullDecimal(obj, "amount")
            val amountPaise = amountBd?.let { ChecklistPricing.toPaise(it) } ?: 0L
            if (amountPaise <= 0L) {
                skippedInvalid++
                continue
            }

            val dateStr = obj.optString("date", "").trim()
            if (!isValidCalendarYmd(dateStr)) {
                skippedInvalid++
                continue
            }

            val accountHint = firstNonBlankString(obj, "account", "accountName")
            val toAccountHint = if (rawType == "transfer") {
                firstNonBlankString(obj, "toAccount", "toAccountName")
            } else ""
            val categoryHint = if (rawType != "transfer") {
                firstNonBlankString(obj, "category", "categoryName")
            } else ""

            val resolvedAccountId = if (accountHint.isNotEmpty()) {
                activeAccounts.firstOrNull { it.name.trim().equals(accountHint, ignoreCase = true) }?.id
            } else null

            val resolvedToAccountId = if (rawType == "transfer" && toAccountHint.isNotEmpty()) {
                activeAccounts.firstOrNull { it.name.trim().equals(toAccountHint, ignoreCase = true) }?.id
            } else null

            val resolvedCategoryId = if (rawType != "transfer" && categoryHint.isNotEmpty()) {
                categories.firstOrNull {
                    it.kind.equals(rawType, ignoreCase = true) &&
                        it.name.trim().equals(categoryHint, ignoreCase = true)
                }?.id
            } else null

            val validationWarning = when {
                rawType == "transfer" && resolvedToAccountId == null -> AiImportReasonKey.MISSING_TRANSFER_DEST
                rawType == "transfer" && resolvedAccountId != null && resolvedAccountId == resolvedToAccountId ->
                    AiImportReasonKey.SAME_TRANSFER_ACCOUNTS
                resolvedAccountId == null -> AiImportReasonKey.MISSING_ACCOUNT
                else -> null
            }

            val party = firstNonBlankString(obj, "party", "merchant", "payee")
            val note = firstNonBlankString(obj, "note", "description")

            results.add(
                ParsedImportTransaction(
                    localKey = "ai_tx_${i}_${dateStr}_$amountPaise",
                    type = rawType,
                    amount = FinanceEngine.fromPaise(amountPaise),
                    amountPaise = amountPaise,
                    date = dateStr,
                    accountNameHint = accountHint,
                    toAccountNameHint = toAccountHint,
                    resolvedAccountId = resolvedAccountId,
                    resolvedToAccountId = resolvedToAccountId,
                    categoryNameHint = categoryHint,
                    resolvedCategoryId = resolvedCategoryId,
                    party = party,
                    note = note,
                    validationWarningKey = validationWarning
                )
            )
        }

        if (skippedInvalid > 0) {
            warnings.add("Skipped $skippedInvalid invalid transaction row(s) (bad type, amount, or date).")
        }
        return results
    }

    private fun parseNotes(
        notesArray: JSONArray?,
        warnings: MutableList<String>
    ): List<ParsedImportNote> {
        if (notesArray == null) return emptyList()
        val results = mutableListOf<ParsedImportNote>()
        var skippedBlank = 0

        val limit = minOf(notesArray.length(), MAX_NOTES)
        if (notesArray.length() > MAX_NOTES) {
            warnings.add("Only the first $MAX_NOTES notes were loaded (${notesArray.length()} found).")
        }

        for (i in 0 until limit) {
            val obj = notesArray.optJSONObject(i) ?: continue
            val rawTitle = obj.optString("title", "").trim()
            val content = obj.optString("content", "").trim()
            if (rawTitle.isEmpty() && content.isEmpty()) {
                skippedBlank++
                continue
            }

            val title = rawTitle.ifEmpty {
                content.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(60) ?: "Untitled note"
            }

            val tagsList = when {
                obj.optJSONArray("tags") != null -> {
                    val arr = obj.optJSONArray("tags")!!
                    (0 until arr.length()).mapNotNull { idx ->
                        arr.optString(idx, "").trim().takeIf { it.isNotEmpty() }
                    }
                }
                obj.has("tags") && !obj.isNull("tags") -> {
                    obj.optString("tags", "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
                }
                else -> emptyList()
            }
            val tagsCsv = tagsList.distinctBy { it.lowercase(Locale.ROOT) }.take(20).joinToString(",")

            val rawColor = obj.optString("color", "").trim()
            val color = if (HEX_COLOR_REGEX.matches(rawColor)) rawColor else DEFAULT_NOTE_COLOR
            val isPinned = obj.optBoolean("isPinned", false)

            results.add(
                ParsedImportNote(
                    localKey = "ai_note_${i}_${title.hashCode()}",
                    title = title,
                    content = content,
                    tagsCsv = tagsCsv,
                    color = color,
                    isPinned = isPinned
                )
            )
        }

        if (skippedBlank > 0) {
            warnings.add("Skipped $skippedBlank blank note(s).")
        }
        return results
    }

    private fun parseReminders(
        remindersArray: JSONArray?,
        warnings: MutableList<String>
    ): List<ParsedImportReminder> {
        if (remindersArray == null) return emptyList()
        val results = mutableListOf<ParsedImportReminder>()
        var skippedInvalid = 0
        var normalizedDateOnlyCount = 0

        val limit = minOf(remindersArray.length(), MAX_REMINDERS)
        if (remindersArray.length() > MAX_REMINDERS) {
            warnings.add("Only the first $MAX_REMINDERS reminders were loaded (${remindersArray.length()} found).")
        }

        for (i in 0 until limit) {
            val obj = remindersArray.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) {
                skippedInvalid++
                continue
            }

            val rawRemindAt = obj.optString("remindAt", "").trim()
            val remindAt = when {
                isValidCalendarYmdHm(rawRemindAt) -> {
                    val m = YMD_HM_REGEX.matchEntire(rawRemindAt)!!
                    "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}T${m.groupValues[4]}:${m.groupValues[5]}"
                }
                isValidCalendarYmd(rawRemindAt) -> {
                    normalizedDateOnlyCount++
                    "${rawRemindAt}T09:00"
                }
                else -> {
                    skippedInvalid++
                    continue
                }
            }

            val rawRec = obj.optString("recurrence", "none").trim().lowercase(Locale.ROOT)
            val recurrence = if (rawRec in VALID_RECURRENCES) rawRec else "none"
            val intervalCount = obj.optInt("intervalCount", 1).coerceAtLeast(1)
            val advanceMinutes = obj.optInt("advanceMinutes", 0).coerceAtLeast(0)
            val description = firstNonBlankString(obj, "description", "note")

            results.add(
                ParsedImportReminder(
                    localKey = "ai_rem_${i}_${remindAt}_${title.hashCode()}",
                    title = title,
                    description = description,
                    remindAt = remindAt,
                    recurrence = recurrence,
                    intervalCount = intervalCount,
                    advanceMinutes = advanceMinutes
                )
            )
        }

        if (normalizedDateOnlyCount > 0) {
            warnings.add("Set default time 09:00 on $normalizedDateOnlyCount date-only reminder(s).")
        }
        if (skippedInvalid > 0) {
            warnings.add("Skipped $skippedInvalid reminder(s) with blank title or invalid date/time.")
        }
        return results
    }

    private fun parseBudgetPlans(
        plansArray: JSONArray?,
        flatBudgetsArray: JSONArray?,
        categories: List<CategoryEntity>,
        warnings: MutableList<String>
    ): List<ParsedImportBudgetPlan> {
        val expenseCats = categories.filter { it.kind.equals("expense", ignoreCase = true) }
        val results = mutableListOf<ParsedImportBudgetPlan>()
        var totalCategoriesLoaded = 0
        var totalItemsLoaded = 0
        var skippedInvalidPlans = 0
        var skippedInvalidCats = 0
        var cappedHit = false

        fun parseItems(itemsArray: JSONArray?): List<ParsedImportBudgetItem> {
            if (itemsArray == null) return emptyList()
            val out = mutableListOf<ParsedImportBudgetItem>()
            for (k in 0 until itemsArray.length()) {
                if (totalItemsLoaded >= MAX_BUDGET_ITEMS_TOTAL) {
                    cappedHit = true
                    break
                }
                val itemObj = itemsArray.optJSONObject(k) ?: continue
                val label = firstNonBlankString(itemObj, "label", "title", "name")
                if (label.isEmpty()) continue
                val plannedBd = firstNonNullDecimal(itemObj, "planned", "amount")
                val plannedPaise = (plannedBd?.let { ChecklistPricing.toPaise(it) } ?: 0L).coerceAtLeast(0L)
                val note = firstNonBlankString(itemObj, "note").ifEmpty { null }
                out.add(
                    ParsedImportBudgetItem(
                        label = label,
                        planned = budgetPaiseToExactDouble(plannedPaise),
                        plannedPaise = plannedPaise,
                        note = note
                    )
                )
                totalItemsLoaded++
            }
            return out
        }

        fun resolveExpenseCategoryId(hint: String): Int? {
            if (hint.isBlank()) return null
            return expenseCats.firstOrNull { it.name.trim().equals(hint.trim(), ignoreCase = true) }?.id
        }

        if (plansArray != null) {
            for (i in 0 until plansArray.length()) {
                if (results.size >= MAX_BUDGET_PLANS || totalCategoriesLoaded >= MAX_BUDGET_CATEGORIES_TOTAL) {
                    cappedHit = true
                    break
                }
                val obj = plansArray.optJSONObject(i) ?: continue
                val name = firstNonBlankString(obj, "name", "title")
                if (name.isEmpty()) {
                    skippedInvalidPlans++
                    continue
                }
                val rawPeriod = obj.optString("period", "monthly").trim().lowercase(Locale.ROOT)
                val period = if (rawPeriod in VALID_BUDGET_PERIODS) rawPeriod else "monthly"
                val startDate = obj.optString("startDate", "").trim()
                val endDate = obj.optString("endDate", "").trim()
                if (!isValidCalendarYmd(startDate) || !isValidCalendarYmd(endDate) || startDate > endDate) {
                    skippedInvalidPlans++
                    continue
                }
                val planNote = firstNonBlankString(obj, "note").ifEmpty { null }
                val rawIconKey = firstNonBlankString(obj, "iconKey").ifEmpty { null }
                val iconKey = rawIconKey ?: if (period == "event") "event" else "folder"

                val catsArray = obj.optJSONArray("categories") ?: JSONArray()
                val parsedCats = mutableListOf<ParsedImportBudgetCategory>()
                var totalPlannedPaise = 0L

                for (j in 0 until catsArray.length()) {
                    if (totalCategoriesLoaded >= MAX_BUDGET_CATEGORIES_TOTAL) {
                        cappedHit = true
                        break
                    }
                    val catObj = catsArray.optJSONObject(j) ?: continue
                    val catHint = firstNonBlankString(catObj, "category", "categoryName", "name")
                    val amtBd = firstNonNullDecimal(catObj, "amount", "planned", "limit")
                    val amtPaise = amtBd?.let { ChecklistPricing.toPaise(it) } ?: 0L
                    if (amtPaise <= 0L) {
                        skippedInvalidCats++
                        continue
                    }
                    val catNote = firstNonBlankString(catObj, "note").ifEmpty { null }
                    val items = parseItems(catObj.optJSONArray("items"))
                    val resolvedId = resolveExpenseCategoryId(catHint)
                    totalPlannedPaise += amtPaise
                    totalCategoriesLoaded++

                    parsedCats.add(
                        ParsedImportBudgetCategory(
                            localKey = "ai_bc_${i}_${j}_${catHint.hashCode()}",
                            categoryNameHint = catHint.ifEmpty { name },
                            resolvedCategoryId = resolvedId,
                            amount = budgetPaiseToExactDouble(amtPaise),
                            amountPaise = amtPaise,
                            note = catNote,
                            items = items
                        )
                    )
                }

                if (parsedCats.isEmpty()) {
                    skippedInvalidPlans++
                    continue
                }

                val shouldGroup = parsedCats.size > 1 || period == "event"
                results.add(
                    ParsedImportBudgetPlan(
                        localKey = "ai_bp_${i}_${startDate}_${name.hashCode()}",
                        name = name,
                        period = period,
                        startDate = startDate,
                        endDate = endDate,
                        note = planNote,
                        iconKey = iconKey,
                        categories = parsedCats,
                        totalPlannedPaise = totalPlannedPaise,
                        shouldGroupWithTemplate = shouldGroup
                    )
                )
            }
        }

        // Tolerate flat "budgets" entries by wrapping each valid row into a 1-category plan
        if (flatBudgetsArray != null) {
            for (i in 0 until flatBudgetsArray.length()) {
                if (results.size >= MAX_BUDGET_PLANS || totalCategoriesLoaded >= MAX_BUDGET_CATEGORIES_TOTAL) {
                    cappedHit = true
                    break
                }
                val obj = flatBudgetsArray.optJSONObject(i) ?: continue
                val name = firstNonBlankString(obj, "name", "title")
                val rawPeriod = obj.optString("period", "monthly").trim().lowercase(Locale.ROOT)
                val period = if (rawPeriod in VALID_BUDGET_PERIODS) rawPeriod else "monthly"
                val startDate = obj.optString("startDate", "").trim()
                val endDate = obj.optString("endDate", "").trim()
                val amtBd = firstNonNullDecimal(obj, "amount", "limit")
                val amtPaise = amtBd?.let { ChecklistPricing.toPaise(it) } ?: 0L
                if (name.isEmpty() || !isValidCalendarYmd(startDate) || !isValidCalendarYmd(endDate) || startDate > endDate || amtPaise <= 0L) {
                    skippedInvalidPlans++
                    continue
                }
                val catHint = firstNonBlankString(obj, "category", "categoryName").ifEmpty { name }
                val note = firstNonBlankString(obj, "note").ifEmpty { null }
                val iconKey = firstNonBlankString(obj, "iconKey").ifEmpty { null }
                    ?: if (period == "event") "event" else "folder"
                val items = parseItems(obj.optJSONArray("items"))
                totalCategoriesLoaded++

                val singleCat = ParsedImportBudgetCategory(
                    localKey = "ai_fb_c_${i}_${catHint.hashCode()}",
                    categoryNameHint = catHint,
                    resolvedCategoryId = resolveExpenseCategoryId(catHint),
                    amount = budgetPaiseToExactDouble(amtPaise),
                    amountPaise = amtPaise,
                    note = note,
                    items = items
                )
                results.add(
                    ParsedImportBudgetPlan(
                        localKey = "ai_fb_${i}_${startDate}_${name.hashCode()}",
                        name = name,
                        period = period,
                        startDate = startDate,
                        endDate = endDate,
                        note = note,
                        iconKey = iconKey,
                        categories = listOf(singleCat),
                        totalPlannedPaise = amtPaise,
                        shouldGroupWithTemplate = period == "event"
                    )
                )
            }
        }

        if (cappedHit) {
            warnings.add("Budget import capped at $MAX_BUDGET_PLANS plans / $MAX_BUDGET_CATEGORIES_TOTAL categories / $MAX_BUDGET_ITEMS_TOTAL sub-items.")
        }
        if (skippedInvalidPlans > 0) {
            warnings.add("Skipped $skippedInvalidPlans invalid budget plan(s) (missing name, bad dates, or no positive category rows).")
        }
        if (skippedInvalidCats > 0) {
            warnings.add("Skipped $skippedInvalidCats budget category row(s) with zero or invalid amount.")
        }
        return results
    }

    private fun parseDebts(
        debtsArray: JSONArray?,
        existingPeople: List<PersonEntity>,
        warnings: MutableList<String>
    ): List<ParsedImportDebt> {
        if (debtsArray == null) return emptyList()
        val results = mutableListOf<ParsedImportDebt>()
        var skippedInvalid = 0
        var badDueDates = 0

        val limit = minOf(debtsArray.length(), MAX_DEBTS)
        if (debtsArray.length() > MAX_DEBTS) {
            warnings.add("Only the first $MAX_DEBTS borrow/lend records were loaded (${debtsArray.length()} found).")
        }

        for (i in 0 until limit) {
            val obj = debtsArray.optJSONObject(i) ?: continue
            val partyName = firstNonBlankString(obj, "partyName", "party", "name")
            if (partyName.isEmpty()) {
                skippedInvalid++
                continue
            }

            val rawKind = obj.optString("kind", "").trim().lowercase(Locale.ROOT)
            val kind = when (rawKind) {
                "receivable", "lent", "lend" -> "receivable"
                "payable", "borrowed", "borrow" -> "payable"
                else -> {
                    skippedInvalid++
                    continue
                }
            }

            val amtBd = firstNonNullDecimal(obj, "amount")
            val amtPaise = amtBd?.let { ChecklistPricing.toPaise(it) } ?: 0L
            if (amtPaise <= 0L) {
                skippedInvalid++
                continue
            }

            val rawDueDate = firstNonBlankString(obj, "dueDate")
            val dueDate = when {
                rawDueDate.isEmpty() -> null
                isValidCalendarYmd(rawDueDate) -> rawDueDate
                else -> {
                    badDueDates++
                    null
                }
            }

            val reason = firstNonBlankString(obj, "reason", "note").ifEmpty { null }
            val phone = firstNonBlankString(obj, "phone").ifEmpty { null }

            val rawStatus = obj.optString("status", "open").trim().lowercase(Locale.ROOT)
            val statusAdjusted = rawStatus == "partial" || rawStatus == "paid"

            val hasInterest = obj.optBoolean("hasInterest", false)
            val rawRate = firstNonNullDecimal(obj, "interestRate")?.toDouble() ?: 0.0
            val interestRate = if (hasInterest && rawRate > 0.0) rawRate else 0.0
            val rawRatePeriod = obj.optString("ratePeriod", "yearly").trim().lowercase(Locale.ROOT)
            val ratePeriod = if (rawRatePeriod in VALID_RATE_PERIODS) rawRatePeriod else "yearly"
            val rawMethod = obj.optString("interestMethod", "reducing").trim().lowercase(Locale.ROOT)
            val interestMethod = if (rawMethod in VALID_INTEREST_METHODS) rawMethod else "reducing"
            val rawDuration = if (obj.has("durationMonths") && !obj.isNull("durationMonths")) {
                obj.optInt("durationMonths", 0)
            } else 0
            val durationMonths = if (hasInterest && rawDuration > 0) rawDuration else null
            val rawLenderType = obj.optString("lenderType", "").trim().lowercase(Locale.ROOT)
            val lenderType = if (hasInterest && rawLenderType in VALID_LENDER_TYPES) rawLenderType else null

            val matchedPersonId = existingPeople.firstOrNull {
                it.name.trim().equals(partyName, ignoreCase = true)
            }?.id

            results.add(
                ParsedImportDebt(
                    localKey = "ai_debt_${i}_${kind}_${amtPaise}_${partyName.hashCode()}",
                    partyName = partyName,
                    matchedPersonId = matchedPersonId,
                    kind = kind,
                    amount = FinanceEngine.fromPaise(amtPaise),
                    amountPaise = amtPaise,
                    reason = reason,
                    dueDate = dueDate,
                    phone = phone,
                    hasInterest = hasInterest && interestRate > 0.0,
                    interestRate = interestRate,
                    ratePeriod = ratePeriod,
                    interestMethod = interestMethod,
                    durationMonths = durationMonths,
                    lenderType = lenderType,
                    affectAccountBalance = false,
                    resolvedAccountId = null,
                    statusAdjustedNote = statusAdjusted
                )
            )
        }

        if (badDueDates > 0) {
            warnings.add("Cleared $badDueDates malformed due date(s) on borrow/lend records.")
        }
        if (skippedInvalid > 0) {
            warnings.add("Skipped $skippedInvalid invalid borrow/lend row(s) (missing name, bad type, or zero/negative amount).")
        }
        return results
    }

    private fun isValidCalendarYmd(raw: String): Boolean {
        val m = YMD_REGEX.matchEntire(raw) ?: return false
        val y = m.groupValues[1].toIntOrNull() ?: return false
        val mo = m.groupValues[2].toIntOrNull() ?: return false
        val d = m.groupValues[3].toIntOrNull() ?: return false
        return isRealCalendarDate(y, mo, d)
    }

    private fun isValidCalendarYmdHm(raw: String): Boolean {
        val m = YMD_HM_REGEX.matchEntire(raw) ?: return false
        val y = m.groupValues[1].toIntOrNull() ?: return false
        val mo = m.groupValues[2].toIntOrNull() ?: return false
        val d = m.groupValues[3].toIntOrNull() ?: return false
        val h = m.groupValues[4].toIntOrNull() ?: return false
        val min = m.groupValues[5].toIntOrNull() ?: return false
        return isRealCalendarDate(y, mo, d) && h in 0..23 && min in 0..59
    }

    private fun isRealCalendarDate(year: Int, month: Int, day: Int): Boolean {
        if (year !in 1900..2199 || month !in 1..12 || day < 1) return false
        val isLeap = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
        val maxDay = when (month) {
            2 -> if (isLeap) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        return day <= maxDay
    }

    private fun parseChecklistItemPricing(
        itemObj: JSONObject,
        trackCost: Boolean
    ): Triple<String, Double, Long> {
        if (!trackCost) {
            val note = firstNonBlankString(itemObj, "note", "duration", "quantity", "qty")
            return Triple(note, 0.0, 0L)
        }

        val rawQtyText = firstNonBlankString(itemObj, "qty", "quantity")
        val parsedQty = ChecklistPricing.parseDecimal(rawQtyText)
        val unitPrice = firstNonNullDecimal(itemObj, "unitPrice", "price")
        val totalPrice = firstNonNullDecimal(itemObj, "totalPrice", "estimatedCost")

        return when {
            unitPrice != null && unitPrice > BigDecimal.ZERO -> {
                val hasPositiveQty = parsedQty != null && parsedQty > BigDecimal.ZERO
                val effectiveQty = if (hasPositiveQty) parsedQty!! else BigDecimal.ONE
                val unitPaise = ChecklistPricing.toPaise(unitPrice)
                val totalPaise = ChecklistPricing.computeTotalPaise(effectiveQty, unitPaise)
                val encodedQty = if (hasPositiveQty) {
                    ChecklistPricing.encodeUnitPricing(effectiveQty, unitPrice)
                } else {
                    ""
                }
                Triple(encodedQty, FinanceEngine.fromPaise(totalPaise), totalPaise)
            }
            totalPrice != null && totalPrice > BigDecimal.ZERO -> {
                val totalPaise = ChecklistPricing.toPaise(totalPrice)
                Triple(rawQtyText, FinanceEngine.fromPaise(totalPaise), totalPaise)
            }
            else -> {
                Triple(rawQtyText, 0.0, 0L)
            }
        }
    }

    private fun firstNonBlankString(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.opt(key)?.toString()?.trim().orEmpty()
            if (value.isNotEmpty() && value != "null") return value
        }
        return ""
    }

    private fun firstNonNullDecimal(obj: JSONObject, vararg keys: String): BigDecimal? {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val raw = obj.opt(key)?.toString() ?: continue
            val parsed = ChecklistPricing.parseDecimal(raw)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun stripBomAndCodeFence(raw: String): String {
        val cleaned = raw.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return ""
        val fencedMatch = FENCE_REGEX.find(cleaned)
        if (fencedMatch != null) {
            return fencedMatch.groupValues[1].trim()
        }
        return cleaned
    }

    private fun defaultColorForCategory(category: String): String = when {
        category.contains("Shopping", ignoreCase = true) || category.contains("Bazar", ignoreCase = true) -> "#0b6b54"
        category.contains("Study", ignoreCase = true) -> "#1d4ed8"
        category.contains("Travel", ignoreCase = true) -> "#0e7490"
        category.contains("Routine", ignoreCase = true) -> "#e39a2c"
        category.contains("Work", ignoreCase = true) -> "#7c3aed"
        else -> "#0b6b54"
    }

    private fun defaultIconForCategory(category: String): String = when {
        category.contains("Shopping", ignoreCase = true) || category.contains("Bazar", ignoreCase = true) -> "shopping-basket"
        category.contains("Study", ignoreCase = true) -> "book"
        category.contains("Travel", ignoreCase = true) -> "luggage"
        category.contains("Routine", ignoreCase = true) -> "sun"
        category.contains("Work", ignoreCase = true) -> "briefcase"
        else -> "check-square"
    }
}
