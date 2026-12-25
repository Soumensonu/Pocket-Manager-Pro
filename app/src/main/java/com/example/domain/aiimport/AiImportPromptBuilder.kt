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

    /**
     * Builds an opinion-free technical JSON contract matching every key, type,
     * alias, default, and enum value accepted by [AiImportParser], allowing the
     * user to supply arbitrary Custom Instructions for grouping, naming, and rules.
     */
    fun buildBaseSchemaPrompt(
        context: AiImportWorkspaceContext,
        targetModule: AiImportModule = AiImportModule.ALL,
        customInstructions: String = "",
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
            appendLine("Pocket Manager — Base JSON Import Schema (Contract Only)")
            appendLine("Today's date: $todayDate")
            appendLine()
            appendLine("Envelope & Output Format:")
            appendLine("- \"format\": string (required) -> \"pocket_manager_ai_import\"")
            appendLine("- \"schemaVersion\": number (required) -> 1")
            appendLine("- Output strictly valid JSON only (no trailing commas, no comments). Return either a downloadable file named pocket_import.json OR a single ```json code block.")
            appendLine("- Preserve the input's language unless the user's Custom Instructions specify otherwise.")
            appendLine()
            appendLine("Accepted Schema Fields:")

            if (includeChecklists) {
                appendLine()
                appendLine("\"checklists\": array of objects (max 50 lists, 500 items per list)")
                appendLine("- \"title\": string (required; blank lists are skipped)")
                appendLine("- \"category\": string (optional; default \"General List\"; known values: ${checklistCats.joinToString(", ") { "\"$it\"" }})")
                appendLine("- \"trackCost\": boolean (optional; auto-inferred true for Shopping/Bazar/Travel categories)")
                appendLine("- \"color\": string (optional; \"#RRGGBB\" hex)")
                appendLine("- \"icon\": string (optional)")
                appendLine("- \"items\": array of objects")
                appendLine("  * \"title\": string (required; blank items are skipped)")
                appendLine("  * \"qty\" (alias \"quantity\"): number or string (optional)")
                appendLine("  * \"unitPrice\" (alias \"price\"): number >= 0 (optional; when trackCost=true, multiplies by qty)")
                appendLine("  * \"totalPrice\" (alias \"estimatedCost\"): number >= 0 (optional; when trackCost=true, used as-is if unitPrice is omitted)")
                appendLine("  * \"note\" (alias \"duration\"): string (optional; when trackCost=false, quantity/time/details go here)")
                appendLine("  * \"isChecked\": boolean (optional; default false)")
            }

            if (includeTransactions) {
                appendLine()
                appendLine("\"transactions\": array of objects (max 200)")
                appendLine("- \"type\": string (required; allowed: \"income\" | \"expense\" | \"transfer\")")
                appendLine("- \"amount\": number > 0 (required; plain number, no currency symbol)")
                appendLine("- \"date\": string (required; valid calendar date \"YYYY-MM-DD\")")
                if (accountNames.isNotEmpty()) {
                    appendLine("- \"account\" (alias \"accountName\"): string (optional; active names: ${accountNames.joinToString(", ") { "\"$it\"" }})")
                } else {
                    appendLine("- \"account\" (alias \"accountName\"): string (optional)")
                }
                appendLine("- \"toAccount\" (alias \"toAccountName\"): string (required for \"transfer\", omit otherwise)")
                val catHints = buildList {
                    if (expenseCats.isNotEmpty()) add("expense: ${expenseCats.joinToString(", ") { "\"$it\"" }}")
                    if (incomeCats.isNotEmpty()) add("income: ${incomeCats.joinToString(", ") { "\"$it\"" }}")
                }
                if (catHints.isNotEmpty()) {
                    appendLine("- \"category\" (alias \"categoryName\"): string (optional for income/expense; ${catHints.joinToString("; ")})")
                } else {
                    appendLine("- \"category\" (alias \"categoryName\"): string (optional for income/expense)")
                }
                appendLine("- \"party\" (aliases \"merchant\", \"payee\"): string (optional)")
                appendLine("- \"note\" (alias \"description\"): string (optional)")
            }

            if (includeNotes) {
                appendLine()
                appendLine("\"notes\": array of objects (max 100)")
                appendLine("- \"title\": string (optional if \"content\" is non-empty)")
                appendLine("- \"content\": string (optional if \"title\" is non-empty)")
                appendLine("- \"tags\": array of strings (or comma-separated string; optional; max 20 unique tags)")
                appendLine("- \"color\": string (optional; \"#RRGGBB\", default \"#ffffff\")")
                appendLine("- \"isPinned\": boolean (optional; default false)")
            }

            if (includeReminders) {
                appendLine()
                appendLine("\"reminders\": array of objects (max 100)")
                appendLine("- \"title\": string (required)")
                appendLine("- \"description\" (alias \"note\"): string (optional)")
                appendLine("- \"remindAt\": string (required; \"YYYY-MM-DDTHH:mm\" 24-hour; date-only \"YYYY-MM-DD\" defaults to 09:00)")
                appendLine("- \"recurrence\": string (optional; allowed: \"none\" | \"daily\" | \"weekly\" | \"monthly\" | \"yearly\"; default \"none\")")
                appendLine("- \"intervalCount\": integer >= 1 (optional; default 1)")
                appendLine("- \"advanceMinutes\": integer >= 0 (optional; default 0)")
            }

            if (includeBudgets) {
                appendLine()
                appendLine("\"budgetPlans\": array of objects (max 20 plans, 100 category rows, 300 sub-items; flat \"budgets\" array also accepted)")
                appendLine("- \"name\" (alias \"title\"): string (required)")
                appendLine("- \"period\": string (optional; allowed: \"monthly\" | \"weekly\" | \"yearly\" | \"event\"; default \"monthly\")")
                appendLine("- \"startDate\": string (required; \"YYYY-MM-DD\")")
                appendLine("- \"endDate\": string (required; \"YYYY-MM-DD\", must be >= startDate)")
                appendLine("- \"note\": string (optional)")
                appendLine("- \"iconKey\": string (optional)")
                appendLine("- \"categories\": array of objects (at least 1 valid row required)")
                if (expenseCats.isNotEmpty()) {
                    appendLine("  * \"category\" (aliases \"categoryName\", \"name\"): string (optional; expense names: ${expenseCats.joinToString(", ") { "\"$it\"" }})")
                } else {
                    appendLine("  * \"category\" (aliases \"categoryName\", \"name\"): string (optional)")
                }
                appendLine("  * \"amount\" (aliases \"planned\", \"limit\"): number > 0 (required)")
                appendLine("  * \"note\": string (optional)")
                appendLine("  * \"items\": array of objects (optional)")
                appendLine("    - \"label\" (aliases \"title\", \"name\"): string (required)")
                appendLine("    - \"planned\" (alias \"amount\"): number >= 0 (optional; default 0)")
                appendLine("    - \"note\": string (optional)")
            }

            if (includeDebts) {
                appendLine()
                appendLine("\"debts\": array of objects (max 100; imported as status \"open\", ledger-only by default)")
                if (personNames.isNotEmpty()) {
                    appendLine("- \"partyName\" (aliases \"party\", \"name\"): string (required; known names: ${personNames.joinToString(", ") { "\"$it\"" }})")
                } else {
                    appendLine("- \"partyName\" (aliases \"party\", \"name\"): string (required)")
                }
                appendLine("- \"kind\": string (required; allowed: \"receivable\" | \"payable\"; aliases: \"lent\"/\"lend\", \"borrowed\"/\"borrow\")")
                appendLine("- \"amount\": number > 0 (required)")
                appendLine("- \"reason\" (alias \"note\"): string (optional)")
                appendLine("- \"dueDate\": string (optional; \"YYYY-MM-DD\" or \"\")")
                appendLine("- \"phone\": string (optional)")
                appendLine("- Optional interest fields (all optional):")
                appendLine("  * \"hasInterest\": boolean (default false)")
                appendLine("  * \"interestRate\": number >= 0")
                appendLine("  * \"ratePeriod\": \"monthly\" | \"yearly\" (default \"yearly\")")
                appendLine("  * \"interestMethod\": \"flat\" | \"reducing\" (default \"reducing\")")
                appendLine("  * \"durationMonths\": integer > 0")
                appendLine("  * \"lenderType\": \"bank\" | \"govt_group\" | \"local_group\" | \"individual\"")
            }

            appendLine()
            appendLine("Minimal JSON Skeleton:")
            appendLine("```json")
            appendLine("{")
            appendLine("  \"format\": \"pocket_manager_ai_import\",")
            appendLine("  \"schemaVersion\": 1,")
            val skeletonParts = mutableListOf<String>()
            if (includeChecklists) {
                skeletonParts.add(
                    """  "checklists": [{ "title": "string", "category": "string", "trackCost": true, "items": [{ "title": "string", "qty": 1, "unitPrice": 0, "totalPrice": 0, "note": "", "isChecked": false }] }]"""
                )
            }
            if (includeTransactions) {
                skeletonParts.add(
                    """  "transactions": [{ "type": "expense", "amount": 0, "date": "$todayDate", "account": "", "toAccount": "", "category": "", "party": "", "note": "" }]"""
                )
            }
            if (includeNotes) {
                skeletonParts.add(
                    """  "notes": [{ "title": "string", "content": "string", "tags": ["tag"], "isPinned": false }]"""
                )
            }
            if (includeReminders) {
                skeletonParts.add(
                    """  "reminders": [{ "title": "string", "description": "", "remindAt": "${todayDate}T09:00", "recurrence": "none", "intervalCount": 1, "advanceMinutes": 0 }]"""
                )
            }
            if (includeBudgets) {
                skeletonParts.add(
                    """  "budgetPlans": [{ "name": "string", "period": "monthly", "startDate": "$todayDate", "endDate": "$todayDate", "note": "", "categories": [{ "category": "", "amount": 0, "note": "", "items": [{ "label": "string", "planned": 0, "note": "" }] }] }]"""
                )
            }
            if (includeDebts) {
                skeletonParts.add(
                    """  "debts": [{ "partyName": "string", "kind": "receivable", "amount": 0, "reason": "", "dueDate": "" }]"""
                )
            }
            appendLine(skeletonParts.joinToString(",\n"))
            appendLine("}")
            appendLine("```")
            appendLine()
            appendLine("Instruction Priority:")
            appendLine("Follow the user's Custom Instructions below for how to group, name, filter, format, and interpret the input data, while keeping the output strictly valid against the schema above.")
            appendLine()
            val trimmedCustom = customInstructions.trim()
            if (trimmedCustom.isNotEmpty()) {
                appendLine("User's Custom Instructions:")
                appendLine(trimmedCustom)
            } else {
                appendLine("User's Custom Instructions (add yours here):")
            }
            appendLine()
            appendLine("Input Data / Notes to Convert:")
        }.trimEnd()
    }
}
