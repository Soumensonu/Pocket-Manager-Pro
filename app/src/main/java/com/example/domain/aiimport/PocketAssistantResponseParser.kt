package com.example.domain.aiimport

import com.example.data.AccountEntity
import com.example.data.BudgetEntity
import com.example.data.CategoryEntity
import com.example.data.DebtEntity
import com.example.data.PersonEntity
import com.example.data.ReminderEntity
import com.example.data.TransactionEntity
import com.example.domain.FormatUtils
import com.example.domain.MemberExpenseReportEngine
import com.example.viewmodel.AppScreen
import com.example.viewmodel.AppUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Crash-safe parser for Pocket AI Assistant v1/v2 JSON responses.
 * - Delegates any non-empty importPayload directly to [AiImportParser].
 * - Validates every proposed command in `commands` strictly against the live
 *   [AppUiState] snapshot and an explicit allowlist. Any unknown, blocked,
 *   invented-ID, or invalid command is dropped and counted in blockedCommandCount.
 */
object PocketAssistantResponseParser {
    private val MODULE_KEYS = listOf(
        "checklists",
        "transactions",
        "notes",
        "reminders",
        "budgetPlans",
        "budgets",
        "debts"
    )
    private val ALLOWED_ROUTES: Map<String, AppScreen> = AppScreen.entries.associateBy { it.route.lowercase() }
    private val FENCE_REGEX = Regex("^```(?:json)?\\s*|\\s*```$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private const val MAX_COMMANDS_PER_REPLY = 20

    suspend fun parse(
        rawResponse: String,
        activeAccounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        existingTransactions: List<TransactionEntity>,
        existingReminders: List<ReminderEntity>,
        existingBudgets: List<BudgetEntity>,
        existingDebts: List<DebtEntity>,
        existingPeople: List<PersonEntity>,
        liveState: AppUiState? = null
    ): AssistantParsedResponse = withContext(Dispatchers.Default) {
        val cleaned = stripBomAndFences(rawResponse)
        if (cleaned.isBlank()) {
            return@withContext AssistantParsedResponse(
                mode = AssistantResponseMode.ANSWER,
                reply = ""
            )
        }

        val jsonCandidate = extractTopLevelJson(cleaned)
        val root = jsonCandidate?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (root == null) {
            return@withContext AssistantParsedResponse(
                mode = AssistantResponseMode.ANSWER,
                reply = cleaned
            )
        }

        val hasEnvelope = root.has("reply") || root.has("mode") || root.has("importPayload") || root.has("commands")
        if (!hasEnvelope && hasAnyNonEmptyModule(root)) {
            val normalizedRaw = ensureFormatEnvelope(root)
            val parseRes = AiImportParser.parse(
                rawInput = normalizedRaw,
                activeAccounts = activeAccounts,
                categories = categories,
                existingTransactions = existingTransactions,
                existingReminders = existingReminders,
                existingBudgets = existingBudgets,
                existingDebts = existingDebts,
                existingPeople = existingPeople
            )
            return@withContext when (parseRes) {
                is AiImportParseResult.Success -> AssistantParsedResponse(
                    mode = AssistantResponseMode.IMPORT,
                    reply = "",
                    actionBatch = parseRes.batch.takeIf { it.totalCount > 0 },
                    rawImportJson = normalizedRaw
                )
                is AiImportParseResult.Error -> AssistantParsedResponse(
                    mode = AssistantResponseMode.ANSWER,
                    reply = cleaned,
                    rawImportJson = normalizedRaw,
                    importParseError = parseRes
                )
            }
        }

        val reply = root.optString("reply", "").trim()
        val modeStr = root.optString("mode", "answer").trim().lowercase()
        val baseMode = when (modeStr) {
            "import" -> AssistantResponseMode.IMPORT
            "action" -> AssistantResponseMode.ACTION
            "both" -> AssistantResponseMode.BOTH
            else -> AssistantResponseMode.ANSWER
        }

        val (parsedCommands, blockedCount) = if (liveState != null) {
            parseCommands(root.optJSONArray("commands"), liveState, activeAccounts)
        } else {
            val rawArr = root.optJSONArray("commands")
            emptyList<AssistantCommandEntry>() to (rawArr?.length() ?: 0)
        }

        val payloadObj = root.optJSONObject("importPayload")
        if (payloadObj == null || !hasAnyNonEmptyModule(payloadObj)) {
            val effectiveMode = when {
                parsedCommands.isNotEmpty() && baseMode == AssistantResponseMode.BOTH -> AssistantResponseMode.BOTH
                parsedCommands.isNotEmpty() -> AssistantResponseMode.ACTION
                else -> AssistantResponseMode.ANSWER
            }
            return@withContext AssistantParsedResponse(
                mode = effectiveMode,
                reply = reply.ifBlank { if (parsedCommands.isEmpty()) cleaned else "" },
                commands = parsedCommands,
                blockedCommandCount = blockedCount
            )
        }

        val normalizedPayload = ensureFormatEnvelope(payloadObj)
        val parseRes = AiImportParser.parse(
            rawInput = normalizedPayload,
            activeAccounts = activeAccounts,
            categories = categories,
            existingTransactions = existingTransactions,
            existingReminders = existingReminders,
            existingBudgets = existingBudgets,
            existingDebts = existingDebts,
            existingPeople = existingPeople
        )
        return@withContext when (parseRes) {
            is AiImportParseResult.Success -> {
                val batch = parseRes.batch.takeIf { it.totalCount > 0 }
                val effectiveMode = when {
                    batch != null && parsedCommands.isNotEmpty() -> AssistantResponseMode.BOTH
                    batch != null -> baseMode
                    parsedCommands.isNotEmpty() -> AssistantResponseMode.ACTION
                    else -> AssistantResponseMode.ANSWER
                }
                AssistantParsedResponse(
                    mode = effectiveMode,
                    reply = reply,
                    actionBatch = batch,
                    rawImportJson = if (batch != null) normalizedPayload else null,
                    commands = parsedCommands,
                    blockedCommandCount = blockedCount
                )
            }
            is AiImportParseResult.Error -> AssistantParsedResponse(
                mode = if (parsedCommands.isNotEmpty()) AssistantResponseMode.ACTION else AssistantResponseMode.ANSWER,
                reply = reply,
                rawImportJson = normalizedPayload,
                importParseError = parseRes,
                commands = parsedCommands,
                blockedCommandCount = blockedCount
            )
        }
    }

    /**
     * Low-risk auto-save eligibility check (applies ONLY to importPayload, NEVER to commands).
     */
    fun isLowRiskBatch(batch: AiImportBatch): Boolean {
        if (batch.totalCount == 0) return false
        if (batch.transactions.isNotEmpty()) return false
        if (batch.budgetPlans.isNotEmpty()) return false
        if (batch.debts.isNotEmpty()) return false
        if (batch.checklists.any { it.trackCost }) return false
        if (batch.reminders.any { it.isLikelyDuplicate }) return false
        return true
    }

    private fun parseCommands(
        arr: JSONArray?,
        state: AppUiState,
        activeAccounts: List<AccountEntity>
    ): Pair<List<AssistantCommandEntry>, Int> {
        if (arr == null || arr.length() == 0) return emptyList<AssistantCommandEntry>() to 0

        val checklistsById = state.checklists.associateBy { it.entity.id }
        val checklistItemsById = buildMap {
            state.checklists.forEach { cl ->
                cl.items.forEach { item -> put(item.id, cl to item) }
            }
        }
        val remindersById = state.reminders.associateBy { it.id }
        val debtsById = state.debts.associateBy { it.entity.id }
        val goalsById = state.goals.associateBy { it.entity.id }
        val notesById = state.notes.associateBy { it.id }
        val todosById = state.todos.associateBy { it.id }
        val activeAccountsById = activeAccounts.associateBy { it.id }

        val out = mutableListOf<AssistantCommandEntry>()
        val seenNavRoutes = mutableSetOf<String>()
        var blocked = 0
        val today = FormatUtils.todayStr()

        for (i in 0 until minOf(arr.length(), MAX_COMMANDS_PER_REPLY)) {
            val obj = arr.optJSONObject(i)
            if (obj == null) {
                blocked++
                continue
            }
            val action = obj.optString("action", "").trim().lowercase()
            val command: AssistantCommand? = when (action) {
                "navigate" -> {
                    val rawRoute = obj.optString("route", "").trim().lowercase()
                    val screen = ALLOWED_ROUTES[rawRoute]
                    if (screen != null && state.featureFlags.isScreenEnabled(screen) && seenNavRoutes.add(screen.route)) {
                        AssistantCommand.Navigate(route = screen.route, targetScreen = screen)
                    } else null
                }

                "toggle_checklist_item" -> {
                    val itemId = obj.optPositiveInt("itemId")
                    val pair = itemId?.let { checklistItemsById[it] }
                    if (pair != null) {
                        val (cl, item) = pair
                        val targetChecked = if (obj.has("checked") && !obj.isNull("checked")) {
                            obj.optBoolean("checked", !item.isChecked)
                        } else !item.isChecked
                        AssistantCommand.ToggleChecklistItem(
                            itemId = item.id,
                            checklistId = cl.entity.id,
                            targetChecked = targetChecked,
                            label = if (item.quantity.isNotBlank()) "${item.title} (${item.quantity})" else item.title,
                            checklistTitle = cl.title
                        )
                    } else null
                }

                "add_checklist_item" -> {
                    val clId = obj.optPositiveInt("checklistId")
                    val cl = clId?.let { checklistsById[it] }
                    val title = obj.optString("title", "").trim()
                    val qty = obj.optString("quantity", "").trim()
                    val costPaise = obj.optDouble("estimatedCost", 0.0)
                        .takeIf { it.isFinite() && it >= 0.0 }
                        ?.let { MemberExpenseReportEngine.toMinorUnits(it) } ?: 0L
                    if (cl != null && title.isNotEmpty()) {
                        AssistantCommand.AddChecklistItem(
                            checklistId = cl.entity.id,
                            title = title,
                            quantity = qty,
                            estimatedCostPaise = costPaise,
                            checklistTitle = cl.title
                        )
                    } else null
                }

                "update_checklist_item" -> {
                    val itemId = obj.optPositiveInt("itemId")
                    val pair = itemId?.let { checklistItemsById[it] }
                    if (pair != null) {
                        val (cl, item) = pair
                        val nextTitle = if (obj.has("title") && !obj.isNull("title")) {
                            obj.optString("title", "").trim().takeIf { it.isNotEmpty() }
                        } else null
                        val nextQty = if (obj.has("quantity") && !obj.isNull("quantity")) {
                            obj.optString("quantity", "").trim()
                        } else null
                        val nextCostPaise = if (obj.has("estimatedCost") && !obj.isNull("estimatedCost")) {
                            obj.optDouble("estimatedCost", Double.NaN)
                                .takeIf { it.isFinite() && it >= 0.0 }
                                ?.let { MemberExpenseReportEngine.toMinorUnits(it) }
                        } else null
                        if (nextTitle != null || nextQty != null || nextCostPaise != null) {
                            AssistantCommand.UpdateChecklistItem(
                                itemId = item.id,
                                checklistId = cl.entity.id,
                                title = nextTitle,
                                quantity = nextQty,
                                estimatedCostPaise = nextCostPaise,
                                label = item.title,
                                checklistTitle = cl.title
                            )
                        } else null
                    } else null
                }

                "delete_checklist_item" -> {
                    val itemId = obj.optPositiveInt("itemId")
                    val pair = itemId?.let { checklistItemsById[it] }
                    if (pair != null) {
                        val (cl, item) = pair
                        AssistantCommand.DeleteChecklistItem(
                            itemId = item.id,
                            checklistId = cl.entity.id,
                            label = if (item.quantity.isNotBlank()) "${item.title} (${item.quantity})" else item.title,
                            checklistTitle = cl.title
                        )
                    } else null
                }

                "complete_reminder" -> {
                    val remId = obj.optPositiveInt("reminderId")
                    val rem = remId?.let { remindersById[it] }
                    if (rem != null && !rem.isDone) {
                        AssistantCommand.CompleteReminder(reminderId = rem.id, title = rem.title)
                    } else null
                }

                "reopen_reminder" -> {
                    val remId = obj.optPositiveInt("reminderId")
                    val rem = remId?.let { remindersById[it] }
                    if (rem != null && rem.isDone) {
                        AssistantCommand.ReopenReminder(reminderId = rem.id, title = rem.title)
                    } else null
                }

                "snooze_reminder" -> {
                    val remId = obj.optPositiveInt("reminderId")
                    val rem = remId?.let { remindersById[it] }
                    val minutes = obj.optInt("minutes", 15).coerceIn(5, 1440)
                    if (rem != null) {
                        AssistantCommand.SnoozeReminder(
                            reminderId = rem.id,
                            title = rem.title,
                            minutes = minutes
                        )
                    } else null
                }

                "record_debt_payment" -> {
                    val debtId = obj.optPositiveInt("debtId")
                    val debt = debtId?.let { debtsById[it] }
                    val amountPaise = obj.optDouble("amount", Double.NaN)
                        .takeIf { it.isFinite() && it > 0.0 }
                        ?.let { MemberExpenseReportEngine.toMinorUnits(it) } ?: 0L
                    val rawAccId = obj.optPositiveInt("accountId")
                    val verifiedAcc = rawAccId?.let { activeAccountsById[it] }
                    val date = obj.optString("date", today).trim().takeIf { it.matches(DATE_REGEX) } ?: today
                    val note = obj.optString("note", "").trim()
                    if (debt != null && amountPaise > 0L) {
                        AssistantCommand.RecordDebtPayment(
                            debtId = debt.entity.id,
                            partyName = debt.partyName,
                            kind = debt.kind,
                            amountPaise = amountPaise,
                            accountId = verifiedAcc?.id,
                            accountNameHint = verifiedAcc?.name,
                            date = date,
                            note = note
                        )
                    } else null
                }

                "record_goal_transaction" -> {
                    val goalId = obj.optPositiveInt("goalId")
                    val goal = goalId?.let { goalsById[it] }
                    val mode = obj.optString("mode", "deposit").trim().lowercase()
                    val validMode = mode in setOf("deposit", "withdraw", "spend")
                    val amountPaise = obj.optDouble("amount", Double.NaN)
                        .takeIf { it.isFinite() && it > 0.0 }
                        ?.let { MemberExpenseReportEngine.toMinorUnits(it) } ?: 0L
                    val rawAccId = obj.optPositiveInt("accountId")
                    val verifiedAcc = rawAccId?.let { activeAccountsById[it] }
                    val date = obj.optString("date", today).trim().takeIf { it.matches(DATE_REGEX) } ?: today
                    val note = obj.optString("note", "").trim()
                    if (goal != null && validMode && amountPaise > 0L) {
                        AssistantCommand.RecordGoalTransaction(
                            goalId = goal.entity.id,
                            goalName = goal.name,
                            mode = mode,
                            amountPaise = amountPaise,
                            accountId = verifiedAcc?.id,
                            accountNameHint = verifiedAcc?.name,
                            date = date,
                            note = note
                        )
                    } else null
                }

                "toggle_goal_complete" -> {
                    val goalId = obj.optPositiveInt("goalId")
                    val goal = goalId?.let { goalsById[it] }
                    if (goal != null) {
                        val targetCompleted = if (obj.has("completed") && !obj.isNull("completed")) {
                            obj.optBoolean("completed", !goal.isCompleted)
                        } else !goal.isCompleted
                        AssistantCommand.ToggleGoalComplete(
                            goalId = goal.entity.id,
                            goalName = goal.name,
                            targetCompleted = targetCompleted
                        )
                    } else null
                }

                "toggle_note_pin" -> {
                    val noteId = obj.optPositiveInt("noteId")
                    val note = noteId?.let { notesById[it] }
                    if (note != null) {
                        val targetPinned = if (obj.has("pinned") && !obj.isNull("pinned")) {
                            obj.optBoolean("pinned", !note.isPinned)
                        } else !note.isPinned
                        AssistantCommand.ToggleNotePin(
                            noteId = note.id,
                            title = note.title,
                            targetPinned = targetPinned
                        )
                    } else null
                }

                "toggle_note_archive" -> {
                    val noteId = obj.optPositiveInt("noteId")
                    val note = noteId?.let { notesById[it] }
                    if (note != null) {
                        val targetArchived = if (obj.has("archived") && !obj.isNull("archived")) {
                            obj.optBoolean("archived", !note.isArchived)
                        } else !note.isArchived
                        AssistantCommand.ToggleNoteArchive(
                            noteId = note.id,
                            title = note.title,
                            targetArchived = targetArchived
                        )
                    } else null
                }

                "toggle_todo" -> {
                    val todoId = obj.optPositiveInt("todoId")
                    val todo = todoId?.let { todosById[it] }
                    if (todo != null) {
                        val targetDone = if (obj.has("done") && !obj.isNull("done")) {
                            obj.optBoolean("done", !todo.isDone)
                        } else !todo.isDone
                        AssistantCommand.ToggleTodo(
                            todoId = todo.id,
                            title = todo.title,
                            targetDone = targetDone
                        )
                    } else null
                }

                else -> null // Unknown or hard-blocked action
            }

            if (command != null) {
                out.add(AssistantCommandEntry(id = UUID.randomUUID().toString(), command = command))
            } else {
                blocked++
            }
        }
        if (arr.length() > MAX_COMMANDS_PER_REPLY) {
            blocked += (arr.length() - MAX_COMMANDS_PER_REPLY)
        }
        return out to blocked
    }

    private fun JSONObject.optPositiveInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        val raw = opt(key)
        val parsed = when (raw) {
            is Int -> raw
            is Long -> if (raw in 1..Int.MAX_VALUE) raw.toInt() else return null
            is Double -> if (raw.isFinite() && raw > 0 && raw % 1.0 == 0.0) raw.toInt() else return null
            is String -> raw.trim().toIntOrNull()
            else -> null
        }
        return parsed?.takeIf { it > 0 }
    }

    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun hasAnyNonEmptyModule(obj: JSONObject): Boolean {
        return MODULE_KEYS.any { key ->
            val arr = obj.optJSONArray(key)
            arr != null && arr.length() > 0
        }
    }

    private fun ensureFormatEnvelope(obj: JSONObject): String {
        val copy = JSONObject(obj.toString())
        if (!copy.has("format")) copy.put("format", "pocket_manager_ai_import")
        if (!copy.has("schemaVersion")) copy.put("schemaVersion", 1)
        return copy.toString()
    }

    private fun stripBomAndFences(raw: String): String {
        val noBom = raw.trim().removePrefix("\uFEFF").trim()
        return noBom.replace(FENCE_REGEX, "").trim()
    }

    private fun extractTopLevelJson(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }
}
