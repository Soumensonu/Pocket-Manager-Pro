package com.example.domain.aiimport

import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure in-memory, privacy-safe live workspace snapshot and prompt builder for
 * Pocket AI Assistant v2. Zero Room DB queries, zero phone numbers, emails,
 * account numbers, institutions, raw bank SMS bodies, PINs, or API keys.
 * Includes compact integer IDs so Gemini can propose verified allowlisted actions.
 */
object PocketAssistantContextBuilder {
    const val MAX_SNAPSHOT_CHARS = 20_000
    const val MAX_HISTORY_TURNS = 6
    private const val MAX_CHECKLISTS = 12
    private const val MAX_ITEMS_PER_CHECKLIST = 60
    private const val MAX_RECENT_TXS = 30
    private const val MAX_BUDGETS = 15
    private const val MAX_DEBTS = 25
    private const val MAX_GOALS = 15
    private const val MAX_REMINDERS = 25
    private const val MAX_DONE_REMINDERS = 8
    private const val MAX_NOTES = 15
    private const val MAX_NOTE_PREVIEW_CHARS = 140
    private const val MAX_TODOS = 20
    private const val MAX_DONE_TODOS = 8

    fun buildWorkspaceContext(state: AppUiState): AiImportWorkspaceContext {
        val customChecklistCats = state.settings.customDropdownOptions["checklist_category"].orEmpty()
        return AiImportWorkspaceContext(
            checklistCategories = (DEFAULT_CHECKLIST_CATEGORIES + customChecklistCats).distinct(),
            accountNames = state.accounts
                .filter { !it.entity.isArchived }
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct(),
            expenseCategoryNames = state.allCategoriesFlat
                .filter { it.kind == "expense" }
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct(),
            incomeCategoryNames = state.allCategoriesFlat
                .filter { it.kind == "income" }
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct(),
            knownPersonNames = state.people
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        )
    }

    fun buildSnapshotJson(
        state: AppUiState,
        shareLiveAmounts: Boolean,
        todayDate: String = FormatUtils.todayStr()
    ): String {
        val currentMonthPrefix = todayDate.take(7) // YYYY-MM
        val root = JSONObject()
        root.put("todayDate", todayDate)
        root.put("currency", state.settings.currency)
        root.put("shareLiveAmounts", shareLiveAmounts)

        // Non-sensitive workspace name lists + compact category IDs
        val wsCtx = buildWorkspaceContext(state)
        val categoriesArr = JSONArray()
        state.allCategoriesFlat.forEach { cat ->
            categoriesArr.put(
                JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("kind", cat.kind)
                }
            )
        }
        root.put("workspaceNames", JSONObject().apply {
            put("accounts", JSONArray(wsCtx.accountNames))
            put("expenseCategories", JSONArray(wsCtx.expenseCategoryNames))
            put("incomeCategories", JSONArray(wsCtx.incomeCategoryNames))
            put("checklistCategories", JSONArray(wsCtx.checklistCategories))
            put("knownPeople", JSONArray(wsCtx.knownPersonNames))
            put("categories", categoriesArr)
        })

        // Non-archived accounts with integer IDs (balances strictly gated by shareLiveAmounts)
        val activeAccountsArr = JSONArray()
        state.accounts.filter { !it.entity.isArchived }.forEach { acc ->
            activeAccountsArr.put(
                JSONObject().apply {
                    put("id", acc.entity.id)
                    put("name", acc.name)
                    put("type", acc.type)
                    if (shareLiveAmounts) {
                        put("balance", roundMoney(acc.balance))
                    }
                }
            )
        }
        root.put("accounts", activeAccountsArr)

        // Active checklists with integer IDs on both parent and items
        val activeChecklists = state.checklists
            .filter { !it.isArchived }
            .sortedWith(
                compareBy<com.example.domain.ChecklistDetail> { it.checkedCount >= it.totalCount && it.totalCount > 0 }
                    .thenByDescending { it.entity.updatedAt }
            )
            .take(MAX_CHECKLISTS)

        val checklistsArr = JSONArray()
        activeChecklists.forEach { cl ->
            val itemsArr = JSONArray()
            cl.items.take(MAX_ITEMS_PER_CHECKLIST).forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        if (item.quantity.isNotBlank()) put("quantity", item.quantity)
                        put("isChecked", item.isChecked)
                        if (shareLiveAmounts && cl.trackCost && item.estimatedCost > 0.0) {
                            put("estimatedCost", roundMoney(item.estimatedCost))
                        }
                    }
                )
            }
            checklistsArr.put(
                JSONObject().apply {
                    put("id", cl.entity.id)
                    put("title", cl.title)
                    put("category", cl.category)
                    put("trackCost", cl.trackCost)
                    put("checkedCount", cl.checkedCount)
                    put("totalCount", cl.totalCount)
                    put("items", itemsArr)
                }
            )
        }
        root.put("activeChecklists", checklistsArr)

        // Open/partial debts (ID + party/kind always included for actions; amounts gated by shareLiveAmounts; strictly NO phone numbers)
        val debtsArr = JSONArray()
        state.debts
            .filter { it.status == "open" || it.status == "partial" }
            .take(MAX_DEBTS)
            .forEach { d ->
                debtsArr.put(
                    JSONObject().apply {
                        put("id", d.entity.id)
                        put("partyName", d.partyName)
                        put("kind", d.kind)
                        put("status", d.status)
                        d.dueDate?.takeIf { it.isNotBlank() }?.let { put("dueDate", it) }
                        d.reason?.takeIf { it.isNotBlank() }?.let { put("reason", it.take(70)) }
                        if (shareLiveAmounts) {
                            put("amount", roundMoney(d.entity.amount))
                            put("remaining", roundMoney(d.remaining))
                        }
                    }
                )
            }
        root.put("openDebts", debtsArr)

        // Goals (ID + name + completion always included; amounts gated by shareLiveAmounts)
        val goalsArr = JSONArray()
        state.goals.take(MAX_GOALS).forEach { g ->
            goalsArr.put(
                JSONObject().apply {
                    put("id", g.entity.id)
                    put("name", g.name)
                    put("completed", g.isCompleted)
                    if (shareLiveAmounts) {
                        put("target", roundMoney(g.targetAmount))
                        put("saved", roundMoney(g.saved))
                    }
                }
            )
        }
        root.put("goals", goalsArr)

        // Live financial summaries & recent transactions strictly gated behind shareLiveAmounts
        if (shareLiveAmounts) {
            var monthIncomePaise = 0L
            var monthExpensePaise = 0L
            val expenseByCatPaise = linkedMapOf<String, Long>()
            val incomeByCatPaise = linkedMapOf<String, Long>()
            state.txs.forEach { tx ->
                if (tx.date.startsWith(currentMonthPrefix)) {
                    val paise = MemberExpenseReportEngine.toMinorUnits(tx.amount)
                    when (tx.type) {
                        "income" -> {
                            monthIncomePaise += paise
                            val key = tx.categoryName?.takeIf { it.isNotBlank() } ?: "Uncategorized"
                            incomeByCatPaise[key] = (incomeByCatPaise[key] ?: 0L) + paise
                        }
                        "expense" -> {
                            monthExpensePaise += paise
                            val key = tx.categoryName?.takeIf { it.isNotBlank() } ?: "Uncategorized"
                            expenseByCatPaise[key] = (expenseByCatPaise[key] ?: 0L) + paise
                        }
                    }
                }
            }
            root.put("currentMonthSummary", JSONObject().apply {
                put("month", currentMonthPrefix)
                put("totalIncome", paiseToMoney(monthIncomePaise))
                put("totalExpense", paiseToMoney(monthExpensePaise))
                put("expenseByCategory", JSONObject().apply {
                    expenseByCatPaise.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                        put(k, paiseToMoney(v))
                    }
                })
                put("incomeByCategory", JSONObject().apply {
                    incomeByCatPaise.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                        put(k, paiseToMoney(v))
                    }
                })
            })

            val recentTxsArr = JSONArray()
            state.txs
                .sortedWith(compareByDescending<com.example.domain.TxRow> { it.date }.thenByDescending { it.id })
                .take(MAX_RECENT_TXS)
                .forEach { tx ->
                    recentTxsArr.put(
                        JSONObject().apply {
                            put("id", tx.id)
                            put("date", tx.date)
                            put("type", tx.type)
                            put("amount", roundMoney(tx.amount))
                            tx.categoryName?.takeIf { it.isNotBlank() }?.let { put("category", it) }
                            tx.accountName?.takeIf { it.isNotBlank() }?.let { put("account", it) }
                            tx.party?.takeIf { it.isNotBlank() }?.let { put("party", it) }
                            tx.note?.takeIf { it.isNotBlank() }?.let { put("note", it.take(70)) }
                        }
                    )
                }
            root.put("recentTransactions", recentTxsArr)

            val budgetsArr = JSONArray()
            state.budgets.take(MAX_BUDGETS).forEach { b ->
                budgetsArr.put(
                    JSONObject().apply {
                        put("id", b.entity.id)
                        put("name", b.name)
                        put("period", b.period)
                        put("dateRange", "${b.startDate}..${b.endDate}")
                        b.categoryName?.takeIf { it.isNotBlank() }?.let { put("category", it) }
                        put("planned", roundMoney(b.totalPlanned))
                        put("spent", roundMoney(b.spent))
                    }
                )
            }
            root.put("budgets", budgetsArr)
        }

        // Undone reminders + recent done reminders (for reopen_reminder)
        val remindersArr = JSONArray()
        state.reminders
            .filter { !it.isDone }
            .sortedBy { it.remindAt }
            .take(MAX_REMINDERS)
            .forEach { r ->
                remindersArr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("title", r.title)
                        put("remindAt", r.remindAt)
                        put("recurrence", r.recurrence)
                        put("isDone", false)
                        r.description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(90)) }
                    }
                )
            }
        root.put("upcomingReminders", remindersArr)

        val doneRemindersArr = JSONArray()
        state.reminders
            .filter { it.isDone }
            .sortedByDescending { it.updatedAt }
            .take(MAX_DONE_REMINDERS)
            .forEach { r ->
                doneRemindersArr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("title", r.title)
                        put("remindAt", r.remindAt)
                        put("isDone", true)
                    }
                )
            }
        root.put("recentDoneReminders", doneRemindersArr)

        // Non-archived notes with ID (preview only, first 140 chars)
        val notesArr = JSONArray()
        state.notes
            .filter { !it.isArchived }
            .sortedWith(compareByDescending<com.example.data.NoteEntity> { it.isPinned }.thenByDescending { it.updatedAt })
            .take(MAX_NOTES)
            .forEach { n ->
                notesArr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        if (n.tagsCsv.isNotBlank()) put("tagsCsv", n.tagsCsv)
                        put("isPinned", n.isPinned)
                        if (n.content.isNotBlank()) put("contentPreview", n.content.take(MAX_NOTE_PREVIEW_CHARS))
                    }
                )
            }
        root.put("notes", notesArr)

        // Undone to-dos + recent done to-dos with ID
        val todosArr = JSONArray()
        state.todos
            .filter { !it.isDone }
            .take(MAX_TODOS)
            .forEach { t ->
                todosArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("isDone", false)
                        t.dueAt?.takeIf { it.isNotBlank() }?.let { put("dueAt", it) }
                    }
                )
            }
        root.put("openTodos", todosArr)

        val doneTodosArr = JSONArray()
        state.todos
            .filter { it.isDone }
            .sortedByDescending { it.updatedAt }
            .take(MAX_DONE_TODOS)
            .forEach { t ->
                doneTodosArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("isDone", true)
                    }
                )
            }
        root.put("recentDoneTodos", doneTodosArr)

        val serialized = root.toString()
        if (serialized.length <= MAX_SNAPSHOT_CHARS) return serialized

        // Gracefully trim lower-priority sections to respect hard 20k char cap
        val trimOrder = listOf(
            "recentTransactions",
            "recentDoneReminders",
            "recentDoneTodos",
            "notes",
            "openTodos",
            "upcomingReminders",
            "goals",
            "budgets"
        )
        for (key in trimOrder) {
            val arr = root.optJSONArray(key) ?: continue
            while (arr.length() > 0 && root.toString().length > MAX_SNAPSHOT_CHARS) {
                arr.remove(arr.length() - 1)
            }
            if (root.toString().length <= MAX_SNAPSHOT_CHARS) break
        }
        val finalJson = root.toString()
        return if (finalJson.length <= MAX_SNAPSHOT_CHARS) finalJson else finalJson.take(MAX_SNAPSHOT_CHARS)
    }

    fun buildAssistantPrompt(
        state: AppUiState,
        shareLiveAmounts: Boolean,
        activeChecklistPreset: AiPromptPreset?,
        chatHistory: List<AssistantChatMessage>,
        userMessage: String,
        hasAttachedImage: Boolean,
        todayDate: String = FormatUtils.todayStr()
    ): String {
        val wsCtx = buildWorkspaceContext(state)
        val schemaContract = AiImportPromptBuilder.buildBaseSchemaPrompt(
            context = wsCtx,
            targetModule = AiImportModule.ALL,
            customInstructions = activeChecklistPreset?.text.orEmpty(),
            todayDate = todayDate
        )
        val snapshotJson = buildSnapshotJson(
            state = state,
            shareLiveAmounts = shareLiveAmounts,
            todayDate = todayDate
        )
        val enabledRoutes = AppScreen.entries
            .filter { state.featureFlags.isScreenEnabled(it) }
            .joinToString(", ") { "\"${it.route}\"" }

        val recentTurns = chatHistory
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_TURNS)

        return buildString {
            appendLine("You are Pocket Manager AI Assistant inside a personal finance & productivity Android app.")
            appendLine("Today's date is $todayDate.")
            appendLine()
            appendLine("Core Rules:")
            appendLine("1. Reply in the EXACT language of the user's message (e.g., Bengali, English, Hindi). Preserve original-language item/title/party names.")
            appendLine("2. NEVER invent IDs, amounts, prices, account IDs, phone numbers, bank numbers, or records not present in the live snapshot, user message, or attached image.")
            appendLine("3. For commands targeting existing records, ONLY emit integer \"id\" values that appear verbatim in the Live App Snapshot below.")
            appendLine("4. If the user mentions a debt payment or goal deposit/withdrawal without naming which account to use, set \"accountId\": null so the confirmation card lets the user pick an account (or choose Ledger-only).")
            appendLine("5. If live numbers are hidden (shareLiveAmounts=false) and the user asks about balances/expenses/debts, politely say live numbers sharing is currently turned off in the Assistant menu.")
            appendLine("6. HARD-BLOCKED: Never propose bulk deletes, deleting whole checklists/transactions/debts/goals/notes/reminders/accounts, editing API keys/PIN/biometrics, backups/restores, or database resets. Politely decline in \"reply\".")
            if (activeChecklistPreset != null) {
                appendLine("7. Active Checklist Rule (\"${activeChecklistPreset.name}\") — ALWAYS follow this rule when extracting/creating matching checklists:")
                appendLine(activeChecklistPreset.text.trim())
            }
            appendLine()
            appendLine("Output Format — Return STRICTLY valid JSON only (no markdown fences, no text outside JSON):")
            appendLine("{")
            appendLine("  \"mode\": \"answer\" | \"import\" | \"action\" | \"both\",")
            appendLine("  \"reply\": \"Concise explanation in user's language\",")
            appendLine("  \"importPayload\": {")
            appendLine("    \"format\": \"pocket_manager_ai_import\",")
            appendLine("    \"schemaVersion\": 1,")
            appendLine("    \"checklists\": [],")
            appendLine("    \"transactions\": [],")
            appendLine("    \"notes\": [],")
            appendLine("    \"reminders\": [],")
            appendLine("    \"budgetPlans\": [],")
            appendLine("    \"debts\": []")
            appendLine("  },")
            appendLine("  \"commands\": []")
            appendLine("}")
            appendLine("- Read-only Q&A: mode=\"answer\", empty importPayload arrays, empty commands.")
            appendLine("- Creating NEW items: mode=\"import\" with importPayload.")
            appendLine("- Updating existing items or navigating: mode=\"action\" with commands.")
            appendLine("- Mix of answer/import/action: mode=\"both\".")
            appendLine()
            appendLine("Allowlisted \"commands\" Actions (STRICTLY these only; every action awaits user confirmation):")
            appendLine("- { \"action\": \"navigate\", \"route\": one of [$enabledRoutes] }")
            appendLine("- { \"action\": \"toggle_checklist_item\", \"itemId\": <int>, \"checked\": true|false }")
            appendLine("- { \"action\": \"add_checklist_item\", \"checklistId\": <int>, \"title\": \"...\", \"quantity\": \"\", \"estimatedCost\": 0 }")
            appendLine("- { \"action\": \"update_checklist_item\", \"itemId\": <int>, \"title\": \"optional\", \"quantity\": \"optional\", \"estimatedCost\": <optional number> }")
            appendLine("- { \"action\": \"delete_checklist_item\", \"itemId\": <int> }  (single item inside a checklist ONLY)")
            appendLine("- { \"action\": \"complete_reminder\", \"reminderId\": <int> }")
            appendLine("- { \"action\": \"reopen_reminder\", \"reminderId\": <int> }")
            appendLine("- { \"action\": \"snooze_reminder\", \"reminderId\": <int>, \"minutes\": 15 }  (5..1440)")
            appendLine("- { \"action\": \"record_debt_payment\", \"debtId\": <int>, \"amount\": <number>, \"accountId\": <int|null>, \"date\": \"$todayDate\", \"note\": \"\" }")
            appendLine("- { \"action\": \"record_goal_transaction\", \"goalId\": <int>, \"mode\": \"deposit\"|\"withdraw\"|\"spend\", \"amount\": <number>, \"accountId\": <int|null>, \"date\": \"$todayDate\", \"note\": \"\" }")
            appendLine("- { \"action\": \"toggle_goal_complete\", \"goalId\": <int>, \"completed\": true|false }")
            appendLine("- { \"action\": \"toggle_note_pin\", \"noteId\": <int>, \"pinned\": true|false }")
            appendLine("- { \"action\": \"toggle_note_archive\", \"noteId\": <int>, \"archived\": true|false }")
            appendLine("- { \"action\": \"toggle_todo\", \"todoId\": <int>, \"done\": true|false }")
            appendLine()
            appendLine("importPayload Field Schema (same contract as AI Import Hub):")
            appendLine(schemaContract)
            appendLine()
            appendLine("Live App Snapshot (read-only):")
            appendLine(snapshotJson)
            if (recentTurns.isNotEmpty()) {
                appendLine()
                appendLine("Recent Conversation:")
                recentTurns.forEach { msg ->
                    val speaker = if (msg.role == AssistantMessageRole.USER) "User" else "Assistant"
                    appendLine("$speaker: ${msg.text.trim().take(500)}")
                }
            }
            appendLine()
            appendLine("Current User Message:")
            val trimmed = userMessage.trim()
            if (trimmed.isNotEmpty()) {
                appendLine(trimmed)
            }
            if (hasAttachedImage) {
                appendLine("[An image is attached. Carefully read all visible text/items/prices from it.]")
            }
        }.trimEnd()
    }

    private fun roundMoney(value: Double): Double =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

    private fun paiseToMoney(paise: Long): Double =
        BigDecimal.valueOf(paise, 2).setScale(2, RoundingMode.HALF_UP).toDouble()
}
