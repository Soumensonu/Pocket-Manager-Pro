package com.example.domain.aiimport

import com.example.domain.FormatUtils

object AiImportPromptBuilder {

    fun buildPrompt(
        context: AiImportWorkspaceContext,
        targetModule: AiImportModule = AiImportModule.ALL,
        todayDate: String = FormatUtils.todayStr()
    ): String {
        val includeChecklists = targetModule == AiImportModule.ALL || targetModule == AiImportModule.CHECKLISTS
        val includeTransactions = targetModule == AiImportModule.ALL || targetModule == AiImportModule.TRANSACTIONS
        val includeNotes = targetModule == AiImportModule.ALL || targetModule == AiImportModule.NOTES
        val includeReminders = targetModule == AiImportModule.ALL || targetModule == AiImportModule.REMINDERS
        val includeBudgets = targetModule == AiImportModule.ALL || targetModule == AiImportModule.BUDGETS
        val includeDebts = targetModule == AiImportModule.ALL || targetModule == AiImportModule.DEBTS

        val checklistCats = context.checklistCategories
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { DEFAULT_CHECKLIST_CATEGORIES }
        val accountNames = context.accountNames
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val expenseCats = context.expenseCategoryNames
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val incomeCats = context.incomeCategoryNames
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val personNames = context.knownPersonNames
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        return buildString {
            appendLine("You are converting messy personal notes, messages, or lists into structured JSON for Pocket Manager.")
            appendLine("Today's date is $todayDate.")
            appendLine()
            appendLine("General Rules:")
            appendLine("1. Preserve the EXACT original language of titles, notes, parties, and items (e.g., Bengali, English, Hindi). Do NOT translate.")
            appendLine("2. Output STRICTLY valid JSON using \"format\": \"pocket_manager_ai_import\" and \"schemaVersion\": 1.")
            appendLine("3. Provide either a downloadable file named pocket_import.json OR a single ```json code block.")
            appendLine("4. No trailing commas, no comments, and no markdown outside the single JSON block.")
            appendLine("5. NEVER invent amounts, prices, phone numbers, interest rates, or bank account numbers/names.")

            if (includeTransactions) {
                appendLine()
                appendLine("Transactions Rules (\"transactions\": [...]):")
                appendLine("- \"type\": \"expense\" | \"income\" | \"transfer\".")
                appendLine("- \"amount\": positive number only (no currency symbol).")
                appendLine("- \"date\": \"YYYY-MM-DD\" (use $todayDate if no date is mentioned).")
                if (accountNames.isNotEmpty()) {
                    appendLine("- \"account\": pick source account name from: ${accountNames.joinToString(", ") { "\"$it\"" }} (or \"\" if unsure).")
                } else {
                    appendLine("- \"account\": account name if mentioned, otherwise \"\".")
                }
                appendLine("- \"toAccount\": destination account name ONLY for \"transfer\" (otherwise omit or \"\").")
                if (expenseCats.isNotEmpty()) {
                    appendLine("- Expense \"category\" options: ${expenseCats.joinToString(", ") { "\"$it\"" }}.")
                }
                if (incomeCats.isNotEmpty()) {
                    appendLine("- Income \"category\" options: ${incomeCats.joinToString(", ") { "\"$it\"" }}.")
                }
                appendLine("- \"party\": merchant or person name (or \"\"). \"note\": short extra detail (or \"\").")
            }

            if (includeBudgets) {
                appendLine()
                appendLine("Budgets / Event Plans Rules (\"budgetPlans\": [...]):")
                appendLine("- \"name\": concise plan or event title (e.g., \"3-Day Trip\" or \"Monthly Household\").")
                appendLine("- \"period\": \"monthly\" | \"weekly\" | \"yearly\" | \"event\".")
                appendLine("- \"startDate\" and \"endDate\": \"YYYY-MM-DD\" (never invent arbitrary dates without context; ensure startDate <= endDate).")
                appendLine("- \"note\": optional plan summary.")
                appendLine("- \"categories\": array of objects:")
                if (expenseCats.isNotEmpty()) {
                    appendLine("  * \"category\": pick matching expense category name from: ${expenseCats.joinToString(", ") { "\"$it\"" }}.")
                } else {
                    appendLine("  * \"category\": expense category name.")
                }
                appendLine("  * \"amount\": positive number (no currency symbol).")
                appendLine("  * \"note\": optional detail.")
                appendLine("  * \"items\": optional array of sub-items: { \"label\", \"planned\" (number >= 0), \"note\" }.")
                appendLine("- Never invent arbitrary amounts without context. If the user provides a single total budget (e.g., \"₹40,000 for 3-day trip\"), split realistic category amounts that sum cleanly to that exact total.")
            }

            if (includeDebts) {
                appendLine()
                appendLine("Borrow / Lend Rules (\"debts\": [...]):")
                if (personNames.isNotEmpty()) {
                    appendLine("- \"partyName\": reuse a matching name from known contacts when applicable: ${personNames.joinToString(", ") { "\"$it\"" }}.")
                } else {
                    appendLine("- \"partyName\": person or lender name.")
                }
                appendLine("- \"kind\": \"receivable\" (someone owes the user / lent) OR \"payable\" (the user owes someone / borrowed).")
                appendLine("- \"amount\": positive number only (no currency symbol).")
                appendLine("- \"reason\": optional short reason. \"dueDate\": \"YYYY-MM-DD\" or \"\".")
                appendLine("- Optional interest fields (include ONLY if explicitly stated by the user): \"hasInterest\" (boolean), \"interestRate\" (number >= 0), \"ratePeriod\" (\"monthly\" | \"yearly\"), \"interestMethod\" (\"flat\" | \"reducing\"), \"durationMonths\" (integer > 0), \"lenderType\" (\"bank\" | \"govt_group\" | \"local_group\" | \"individual\").")
                appendLine("- NEVER invent phone numbers, interest rates, or bank account names. Imported debts default safely to ledger-only (no account balance change until the user opts in inside the app).")
            }

            if (includeChecklists) {
                appendLine()
                appendLine("Checklists Rules (\"checklists\": [...]):")
                appendLine("- Split distinct topics into separate objects.")
                appendLine("- \"category\" options: ${checklistCats.joinToString(", ") { "\"$it\"" }}.")
                appendLine("- Use \"trackCost\": true for shopping/bazar/purchase/travel-cost lists:")
                appendLine("  * Numeric \"qty\" and per-unit \"unitPrice\" (use 0 if no price is mentioned — never invent prices).")
                appendLine("  * If only a combined total is mentioned, put it in \"totalPrice\" instead of \"unitPrice\".")
                appendLine("- Use \"trackCost\": false for study/routine/work/task lists (put optional duration/details in \"note\").")
            }

            if (includeNotes) {
                appendLine()
                appendLine("Notes Rules (\"notes\": [...]):")
                appendLine("- \"title\": concise heading.")
                appendLine("- \"content\": preserve original language and line breaks.")
                appendLine("- \"tags\": array of short tag strings (optional). \"isPinned\": boolean (default false).")
            }

            if (includeReminders) {
                appendLine()
                appendLine("Reminders Rules (\"reminders\": [...]):")
                appendLine("- \"title\": concise reminder title.")
                appendLine("- \"description\": optional detail.")
                appendLine("- \"remindAt\": \"YYYY-MM-DDTHH:mm\" (24-hour clock; default time 09:00 if only date is given).")
                appendLine("- \"recurrence\": \"none\" | \"daily\" | \"weekly\" | \"monthly\" | \"yearly\".")
                appendLine("- \"intervalCount\": integer >= 1 (default 1). \"advanceMinutes\": integer >= 0 (default 0).")
            }

            appendLine()
            appendLine("Example output:")
            appendLine("```json")
            appendLine("{")
            appendLine("  \"format\": \"pocket_manager_ai_import\",")
            appendLine("  \"schemaVersion\": 1,")

            val sections = mutableListOf<String>()
            if (includeTransactions) {
                val sampleAcc = accountNames.firstOrNull() ?: "Cash"
                val sampleExpCat = expenseCats.firstOrNull() ?: "Groceries"
                sections.add(
                    """  "transactions": [
    { "type": "expense", "amount": 450, "date": "$todayDate", "account": "$sampleAcc", "category": "$sampleExpCat", "party": "Local Market", "note": "Vegetables" }
  ]"""
                )
            }
            if (includeBudgets) {
                val sampleCat1 = expenseCats.getOrNull(0) ?: "Travel"
                val sampleCat2 = expenseCats.getOrNull(1) ?: "Food"
                sections.add(
                    """  "budgetPlans": [
    {
      "name": "3-Day Trip",
      "period": "event",
      "startDate": "$todayDate",
      "endDate": "$todayDate",
      "note": "Weekend getaway plan",
      "categories": [
        { "category": "$sampleCat1", "amount": 12000, "note": "Transit & stay", "items": [{ "label": "Hotel", "planned": 9000, "note": "2 nights" }] },
        { "category": "$sampleCat2", "amount": 6000, "note": "Meals" }
      ]
    }
  ]"""
                )
            }
            if (includeDebts) {
                val samplePerson = personNames.firstOrNull() ?: "Rahul"
                sections.add(
                    """  "debts": [
    { "partyName": "$samplePerson", "kind": "receivable", "amount": 2500, "reason": "Shared dinner", "dueDate": "" }
  ]"""
                )
            }
            if (includeChecklists) {
                sections.add(
                    """  "checklists": [
    {
      "title": "Friday Bazar",
      "category": "Shopping / Bazar",
      "trackCost": true,
      "items": [
        { "title": "Basmati Rice", "qty": 5, "unitPrice": 120 },
        { "title": "Mixed Vegetables", "qty": 1, "totalPrice": 250 }
      ]
    },
    {
      "title": "Weekend Study Plan",
      "category": "Study Plan",
      "trackCost": false,
      "items": [
        { "title": "Revise Chapter 4", "note": "45m" }
      ]
    }
  ]"""
                )
            }
            if (includeNotes) {
                sections.add(
                    """  "notes": [
    { "title": "Policy Reference", "content": "Annual renewal due next month.", "tags": ["insurance", "important"], "isPinned": false }
  ]"""
                )
            }
            if (includeReminders) {
                sections.add(
                    """  "reminders": [
    { "title": "Pay electricity bill", "description": "Check meter reading", "remindAt": "${todayDate}T09:00", "recurrence": "monthly", "intervalCount": 1, "advanceMinutes": 60 }
  ]"""
                )
            }
            appendLine(sections.joinToString(",\n"))
            appendLine("}")
            appendLine("```")
            appendLine()
            appendLine("Now convert my text/list(s) below:")
        }.trimEnd()
    }
}
