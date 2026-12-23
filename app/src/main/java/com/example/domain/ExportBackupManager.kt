package com.example.domain

import com.example.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ExportBackupManager {

    fun parseSettingsJson(rawJson: String?): AppSettingsModel {
        if (rawJson.isNullOrBlank()) return AppSettingsModel()
        return try {
            val root = JSONObject(rawJson)
            val profile = root.optJSONObject("profile")
            val appearance = root.optJSONObject("appearance")
            val locale = root.optJSONObject("locale")
            val sms = root.optJSONObject("sms")
            val customObj = root.optJSONObject("customDropdownOptions")
            val customMap = linkedMapOf<String, List<String>>()
            if (customObj != null) {
                val keys = customObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = customObj.optJSONArray(key)
                    if (arr != null) {
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val item = arr.optString(i, "").trim()
                            if (item.isNotBlank() && list.none { it.equals(item, ignoreCase = true) }) {
                                list.add(item)
                            }
                        }
                        if (list.isNotEmpty()) {
                            customMap[key] = list
                        }
                    }
                }
            }
            val customTemplatesArr = root.optJSONArray("customReminderTemplates")
            val customTemplates = if (customTemplatesArr != null) {
                ReminderTemplates.decodeCustomTemplatesJson(customTemplatesArr.toString())
            } else {
                emptyList()
            }
            AppSettingsModel(
                profileName = profile?.optString("name", "") ?: "",
                profileEmail = profile?.optString("email", "") ?: "",
                profilePhone = profile?.optString("phone", "") ?: "",
                businessSubtitle = profile?.optString("businessSubtitle", "") ?: "",
                avatarColor = profile?.optString("avatarColor", "#0b6b54")?.takeIf { it.isNotBlank() } ?: "#0b6b54",
                theme = appearance?.optString("theme", "light") ?: "light",
                accent = appearance?.optString("accent", "emerald") ?: "emerald",
                currency = locale?.optString("currency", "INR") ?: "INR",
                digits = locale?.optString("digits", "western") ?: "western",
                smsAlertDaysBefore = sms?.optInt("alertDaysBefore", 3) ?: 3,
                autoAlerts = sms?.optBoolean("autoAlerts", true) ?: true,
                defaultReminderLanguage = ReminderLanguage.fromCode(
                    sms?.optString("defaultReminderLanguage", "en")
                ).code,
                customReminderTemplates = customTemplates,
                customDropdownOptions = customMap
            )
        } catch (_: Exception) {
            AppSettingsModel()
        }
    }

    fun serializeSettingsJson(model: AppSettingsModel): String {
        val root = JSONObject()
        root.put("profile", JSONObject().apply {
            put("name", model.profileName)
            put("email", model.profileEmail)
            put("phone", model.profilePhone)
            put("businessSubtitle", model.businessSubtitle)
            put("avatarColor", model.avatarColor)
        })
        root.put("appearance", JSONObject().apply {
            put("theme", model.theme)
            put("accent", model.accent)
        })
        root.put("locale", JSONObject().apply {
            put("currency", model.currency)
            put("digits", model.digits)
        })
        root.put("sms", JSONObject().apply {
            put("provider", "Native SMS & WhatsApp")
            put("senderId", "")
            put("alertDaysBefore", model.smsAlertDaysBefore)
            put("autoAlerts", model.autoAlerts)
            put("defaultReminderLanguage", ReminderLanguage.fromCode(model.defaultReminderLanguage).code)
        })
        if (model.customReminderTemplates.isNotEmpty()) {
            root.put(
                "customReminderTemplates",
                JSONArray(ReminderTemplates.encodeCustomTemplatesJson(model.customReminderTemplates))
            )
        }
        if (model.customDropdownOptions.isNotEmpty()) {
            val customObj = JSONObject()
            model.customDropdownOptions.forEach { (key, values) ->
                val cleaned = values.map { it.trim() }.filter { it.isNotBlank() }
                if (cleaned.isNotEmpty()) {
                    val arr = JSONArray()
                    cleaned.forEach { arr.put(it) }
                    customObj.put(key, arr)
                }
            }
            root.put("customDropdownOptions", customObj)
        }
        return root.toString()
    }

    suspend fun createEmailBackupFile(
        cacheDir: java.io.File,
        dao: PocketDao,
        profileName: String,
        today: String
    ): java.io.File {
        val safeProfName = profileName.trim().ifBlank { "Personal" }
            .replace(" ", "_")
            .replace(Regex("[^A-Za-z0-9_-]"), "")
            .ifBlank { "Personal" }
        val filename = "PocketManager_${safeProfName}_Backup_${today}.json"
        val jsonContent = exportBackupJson(dao)
        val outFile = java.io.File(cacheDir, filename)
        outFile.writeText(jsonContent, Charsets.UTF_8)
        return outFile
    }

    fun formatBackupTimestamp(): String {
        return try {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        } catch (_: Exception) {
            FormatUtils.todayStr()
        }
    }

    private fun csvCell(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            "\"${s.replace("\"", "\"\"")}\""
        } else {
            s
        }
    }

    fun exportTransactionsCsv(rows: List<TxRow>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine(listOf("Date", "Type", "Amount", "Account", "Category", "Party", "Note").joinToString(","))
        for (r in rows) {
            sb.appendLine(
                listOf(
                    r.date,
                    r.type,
                    r.amount,
                    r.accountName ?: "",
                    r.categoryName ?: "",
                    r.party ?: r.personName ?: "",
                    r.note ?: ""
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    fun exportDebtsCsv(debts: List<DebtDetail>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine(listOf("Party", "Type", "Amount", "Paid", "Remaining", "Reason", "Due date", "Phone", "Alerts").joinToString(","))
        for (d in debts) {
            sb.appendLine(
                listOf(
                    d.partyName,
                    d.kind,
                    d.amount,
                    d.paid,
                    d.remaining,
                    d.reason ?: "",
                    d.dueDate ?: "",
                    d.phone ?: "",
                    if (d.alertEnabled) "on" else "off"
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    fun exportGoalsCsv(goals: List<GoalDetail>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine(listOf("Goal", "Target", "Deadline", "Plan", "Deposited", "Withdrawn", "Spent", "Saved").joinToString(","))
        for (g in goals) {
            sb.appendLine(
                listOf(
                    g.name,
                    g.targetAmount,
                    g.deadline ?: "",
                    g.fulfillmentPlan,
                    g.deposited,
                    g.withdrawn,
                    g.spent,
                    g.saved
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    private fun escapeIcs(v: String): String =
        v.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun icsDateTime(isoDateOrDateTime: String): String {
        val clean = isoDateOrDateTime.replace("-", "").replace(":", "")
        return if (clean.contains("T")) {
            "${clean.take(13)}00Z"
        } else {
            "${clean.take(8)}T090000Z"
        }
    }

    fun exportCalendarIcs(reminders: List<ReminderEntity>, payments: List<RecurringPaymentEntity>): String {
        val nowStamp = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Pocket Manager//Personal Calendar//EN",
            "CALSCALE:GREGORIAN"
        )

        for (r in reminders.filter { !it.isDone }) {
            lines.addAll(
                listOf(
                    "BEGIN:VEVENT",
                    "UID:reminder-${r.id}@pocket-manager",
                    "DTSTAMP:$nowStamp",
                    "DTSTART:${icsDateTime(r.remindAt)}",
                    "SUMMARY:${escapeIcs(r.title)}",
                    "DESCRIPTION:${escapeIcs(r.description ?: "Personal reminder")}",
                    "END:VEVENT"
                )
            )
        }

        for (p in payments.filter { it.isActive }) {
            val dt = "${p.nextDueDate}T${p.dueTime.ifBlank { "09:00" }}"
            lines.addAll(
                listOf(
                    "BEGIN:VEVENT",
                    "UID:payment-${p.id}-${p.nextDueDate}@pocket-manager",
                    "DTSTAMP:$nowStamp",
                    "DTSTART:${icsDateTime(dt)}",
                    "SUMMARY:${escapeIcs("${p.name} payment")}",
                    "DESCRIPTION:${escapeIcs("${p.kind.uppercase()} - ${FormatUtils.money(p.amount)}")}",
                    "END:VEVENT"
                )
            )
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString("\r\n")
    }

    suspend fun exportBackupJson(
        dao: PocketDao,
        clientProjectDao: ClientProjectDao? = null,
        templateAndInvestmentDao: TemplateAndInvestmentDao? = null
    ): String {
        val data = JSONObject()

        data.put("accounts", JSONArray().apply {
            dao.getAccountsList().forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("type", a.type)
                    put("institution", a.institution ?: JSONObject.NULL)
                    put("openingBalance", a.openingBalance)
                    put("color", a.color)
                    put("icon", a.icon)
                    put("isArchived", a.isArchived)
                    put("createdAt", a.createdAt)
                    put("creditLimit", a.creditLimit)
                    put("statementDate", a.statementDate ?: JSONObject.NULL)
                    put("dueDate", a.dueDate ?: JSONObject.NULL)
                })
            }
        })

        data.put("categories", JSONArray().apply {
            dao.getCategoriesList().forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("kind", c.kind)
                    put("parentId", c.parentId ?: JSONObject.NULL)
                    put("color", c.color)
                    put("icon", c.icon)
                    put("sortOrder", c.sortOrder)
                    put("createdAt", c.createdAt)
                })
            }
        })

        data.put("people", JSONArray().apply {
            dao.getPeopleList().forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("kind", p.kind)
                    put("phone", p.phone ?: JSONObject.NULL)
                    put("email", p.email ?: JSONObject.NULL)
                    put("company", p.company ?: JSONObject.NULL)
                    put("notes", p.notes ?: JSONObject.NULL)
                })
            }
        })

        data.put("familyMembers", JSONArray().apply {
            dao.getFamilyMembersList().forEach { fm ->
                put(JSONObject().apply {
                    put("id", fm.id)
                    put("workspaceId", fm.workspaceId)
                    put("name", fm.name)
                    put("relationship", fm.relationship)
                    put("isActive", fm.isActive)
                    put("createdAt", fm.createdAt)
                })
            }
        })

        data.put("recurringPayments", JSONArray().apply {
            dao.getRecurringPaymentsList().forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("kind", r.kind)
                    put("amount", r.amount)
                    put("frequency", r.frequency)
                    put("intervalCount", r.intervalCount)
                    put("nextDueDate", r.nextDueDate)
                    put("dueTime", r.dueTime)
                    put("alertDaysBefore", r.alertDaysBefore)
                    put("accountId", r.accountId ?: JSONObject.NULL)
                    put("categoryId", r.categoryId ?: JSONObject.NULL)
                    put("personId", r.personId ?: JSONObject.NULL)
                    put("totalInstallments", r.totalInstallments ?: JSONObject.NULL)
                    put("paidInstallments", r.paidInstallments)
                    put("isActive", r.isActive)
                    put("note", r.note ?: JSONObject.NULL)
                    put("direction", r.direction)
                    put("hasInterest", r.hasInterest)
                    put("interestMethod", r.interestMethod)
                    put("interestRateBps", r.interestRateBps)
                    put("ratePeriod", r.ratePeriod)
                    put("autoPost", r.autoPost)
                    put("lastPostedPeriodKey", r.lastPostedPeriodKey ?: JSONObject.NULL)
                    put("toAccountId", r.toAccountId ?: JSONObject.NULL)
                })
            }
        })

        data.put("transactions", JSONArray().apply {
            dao.getTransactionsList().forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("type", t.type)
                    put("amount", t.amount)
                    put("accountId", t.accountId)
                    put("toAccountId", t.toAccountId ?: JSONObject.NULL)
                    put("categoryId", t.categoryId ?: JSONObject.NULL)
                    put("personId", t.personId ?: JSONObject.NULL)
                    put("recurringPaymentId", t.recurringPaymentId ?: JSONObject.NULL)
                    put("party", t.party ?: JSONObject.NULL)
                    put("note", t.note ?: JSONObject.NULL)
                    put("date", t.date)
                    put("beneficiaryMemberId", t.beneficiaryMemberId ?: JSONObject.NULL)
                    put("feeAmount", t.feeAmount)
                    put("feeBearer", t.feeBearer ?: JSONObject.NULL)
                    put("feeKind", t.feeKind ?: JSONObject.NULL)
                    put("linkedDebtId", t.linkedDebtId ?: JSONObject.NULL)
                    put("linkedNoteId", t.linkedNoteId ?: JSONObject.NULL)
                    put("budgetPlanKey", t.budgetPlanKey ?: JSONObject.NULL)
                })
            }
        })

        data.put("budgets", JSONArray().apply {
            dao.getBudgetsList().forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("period", b.period)
                    put("categoryId", b.categoryId ?: JSONObject.NULL)
                    put("amount", b.amount)
                    put("startDate", b.startDate)
                    put("endDate", b.endDate)
                    put("note", b.note ?: JSONObject.NULL)
                    put("isLocked", b.isLocked)
                    put("iconKey", b.iconKey ?: JSONObject.NULL)
                    put("templateId", b.templateId ?: JSONObject.NULL)
                })
            }
        })

        data.put("budgetItems", JSONArray().apply {
            dao.getBudgetItemsList().forEach { bi ->
                put(JSONObject().apply {
                    put("id", bi.id)
                    put("budgetId", bi.budgetId)
                    put("subCategoryId", bi.subCategoryId ?: JSONObject.NULL)
                    put("label", bi.label)
                    put("planned", bi.planned)
                    put("note", bi.note ?: JSONObject.NULL)
                })
            }
        })

        data.put("splitGroups", JSONArray().apply {
            dao.getSplitGroupsList().forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("type", g.type)
                    put("description", g.description ?: JSONObject.NULL)
                    put("eventDate", g.eventDate)
                })
            }
        })

        data.put("groupParticipants", JSONArray().apply {
            dao.getGroupParticipantsList().forEach { gp ->
                put(JSONObject().apply {
                    put("id", gp.id)
                    put("groupId", gp.groupId)
                    put("name", gp.name)
                    put("phone", gp.phone ?: JSONObject.NULL)
                    put("sharePercent", gp.sharePercent)
                    put("isSelf", gp.isSelf)
                    put("initialPaid", gp.initialPaid)
                })
            }
        })

        data.put("groupExpenses", JSONArray().apply {
            dao.getGroupExpensesList().forEach { ge ->
                put(JSONObject().apply {
                    put("id", ge.id)
                    put("groupId", ge.groupId)
                    put("title", ge.title)
                    put("amount", ge.amount)
                    put("paidByParticipantId", ge.paidByParticipantId ?: JSONObject.NULL)
                    put("accountId", ge.accountId ?: JSONObject.NULL)
                    put("categoryId", ge.categoryId ?: JSONObject.NULL)
                    put("date", ge.date)
                    put("note", ge.note ?: JSONObject.NULL)
                    put("splitMode", ge.splitMode)
                    put("splitSharesJson", ge.splitSharesJson ?: JSONObject.NULL)
                    put("affectAccountBalance", ge.affectAccountBalance)
                })
            }
        })

        data.put("settlements", JSONArray().apply {
            dao.getSettlementsList().forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("groupId", s.groupId)
                    put("participantId", s.participantId)
                    put("amount", s.amount)
                    put("direction", s.direction)
                    put("method", s.method)
                    put("accountId", s.accountId ?: JSONObject.NULL)
                    put("date", s.date)
                    put("note", s.note ?: JSONObject.NULL)
                    put("toParticipantId", s.toParticipantId ?: JSONObject.NULL)
                })
            }
        })

        data.put("debts", JSONArray().apply {
            dao.getDebtsList().forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("partyName", d.partyName)
                    put("personId", d.personId ?: JSONObject.NULL)
                    put("phone", d.phone ?: JSONObject.NULL)
                    put("kind", d.kind)
                    put("amount", d.amount)
                    put("accountId", d.accountId ?: JSONObject.NULL)
                    put("reason", d.reason ?: JSONObject.NULL)
                    put("dueDate", d.dueDate ?: JSONObject.NULL)
                    put("status", d.status)
                    put("alertEnabled", d.alertEnabled)
                    put("alertDaysBefore", d.alertDaysBefore)
                    put("affectAccountBalance", d.affectAccountBalance)
                    put("hasInterest", d.hasInterest)
                    put("lenderType", d.lenderType ?: JSONObject.NULL)
                    put("interestRate", d.interestRate)
                    put("ratePeriod", d.ratePeriod)
                    put("interestMethod", d.interestMethod)
                    put("durationMonths", d.durationMonths ?: JSONObject.NULL)
                    put("isMediatorLoan", d.isMediatorLoan)
                    put("linkedDebtId", d.linkedDebtId ?: JSONObject.NULL)
                    put("borrowerName", d.borrowerName ?: JSONObject.NULL)
                })
            }
        })

        data.put("debtPayments", JSONArray().apply {
            dao.getDebtPaymentsList().forEach { dp ->
                put(JSONObject().apply {
                    put("id", dp.id)
                    put("debtId", dp.debtId)
                    put("amount", dp.amount)
                    put("method", dp.method)
                    put("accountId", dp.accountId ?: JSONObject.NULL)
                    put("date", dp.date)
                    put("note", dp.note ?: JSONObject.NULL)
                    put("principalPaid", dp.principalPaid ?: JSONObject.NULL)
                    put("interestPaid", dp.interestPaid)
                    put("lateFeePaid", dp.lateFeePaid)
                    put("paidOnBehalfOfBorrower", dp.paidOnBehalfOfBorrower)
                })
            }
        })

        data.put("smsLogs", JSONArray().apply {
            dao.getSmsLogsList().forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("debtId", l.debtId ?: JSONObject.NULL)
                    put("phone", l.phone)
                    put("message", l.message)
                    put("status", l.status)
                    put("provider", l.provider ?: JSONObject.NULL)
                })
            }
        })

        data.put("goals", JSONArray().apply {
            dao.getGoalsList().forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    put("targetAmount", g.targetAmount)
                    put("deadline", g.deadline ?: JSONObject.NULL)
                    put("accountId", g.accountId ?: JSONObject.NULL)
                    put("color", g.color)
                    put("icon", g.icon)
                    put("fulfillmentPlan", g.fulfillmentPlan)
                    put("note", g.note ?: JSONObject.NULL)
                    put("status", g.status)
                    put("isCompleted", g.isCompleted)
                    put("createdAt", g.createdAt)
                })
            }
        })

        data.put("goalTransactions", JSONArray().apply {
            dao.getGoalTransactionsList().forEach { gt ->
                put(JSONObject().apply {
                    put("id", gt.id)
                    put("goalId", gt.goalId)
                    put("type", gt.type)
                    put("amount", gt.amount)
                    put("fromAccountId", gt.fromAccountId ?: JSONObject.NULL)
                    put("toAccountId", gt.toAccountId ?: JSONObject.NULL)
                    put("categoryId", gt.categoryId ?: JSONObject.NULL)
                    put("note", gt.note ?: JSONObject.NULL)
                    put("date", gt.date)
                    put("createdAt", gt.createdAt)
                })
            }
        })

        data.put("reminders", JSONArray().apply {
            dao.getRemindersList().forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("description", r.description ?: JSONObject.NULL)
                    put("remindAt", r.remindAt)
                    put("recurrence", r.recurrence)
                    put("intervalCount", r.intervalCount)
                    put("advanceMinutes", r.advanceMinutes)
                    put("relatedType", r.relatedType ?: JSONObject.NULL)
                    put("relatedId", r.relatedId ?: JSONObject.NULL)
                    put("isDone", r.isDone)
                })
            }
        })

        data.put("todos", JSONArray().apply {
            dao.getTodosList().forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("description", t.description ?: JSONObject.NULL)
                    put("dueAt", t.dueAt ?: JSONObject.NULL)
                    put("priority", t.priority)
                    put("reminderEnabled", t.reminderEnabled)
                    put("isDone", t.isDone)
                    put("sortOrder", t.sortOrder)
                })
            }
        })

        data.put("notes", JSONArray().apply {
            dao.getNotesList().forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("content", n.content)
                    put("tags", JSONArray(n.tags))
                    put("color", n.color)
                    put("isPinned", n.isPinned)
                    put("isArchived", n.isArchived)
                })
            }
        })

        data.put("checklists", JSONArray().apply {
            dao.getChecklistsList().forEach { cl ->
                put(JSONObject().apply {
                    put("id", cl.id)
                    put("title", cl.title)
                    put("category", cl.category)
                    put("color", cl.color)
                    put("icon", cl.icon)
                    put("trackCost", cl.trackCost)
                    put("isArchived", cl.isArchived)
                })
            }
        })

        data.put("checklistItems", JSONArray().apply {
            dao.getChecklistItemsList().forEach { ci ->
                put(JSONObject().apply {
                    put("id", ci.id)
                    put("checklistId", ci.checklistId)
                    put("title", ci.title)
                    put("quantity", ci.quantity)
                    put("estimatedCost", ci.estimatedCost)
                    put("isChecked", ci.isChecked)
                    put("sortOrder", ci.sortOrder)
                })
            }
        })

        data.put("appSettings", JSONArray().apply {
            dao.getSettingsList().forEach { s ->
                put(JSONObject().apply {
                    put("key", s.key)
                    put("value", s.value)
                })
            }
        })

        clientProjectDao?.let { cpDao ->
            data.put("clients", JSONArray().apply {
                cpDao.getClientsList().forEach { cl ->
                    put(JSONObject().apply {
                        put("id", cl.id)
                        put("name", cl.name)
                        put("phone", cl.phone ?: JSONObject.NULL)
                        put("notes", cl.notes ?: JSONObject.NULL)
                        put("createdAt", cl.createdAt)
                    })
                }
            })
            data.put("clientProjects", JSONArray().apply {
                cpDao.getProjectsList().forEach { pr ->
                    put(JSONObject().apply {
                        put("id", pr.id)
                        put("clientId", pr.clientId)
                        put("title", pr.title)
                        put("contractValuePaise", pr.contractValuePaise)
                        put("status", pr.status)
                        put("hasPartners", pr.hasPartners)
                        put("notes", pr.notes ?: JSONObject.NULL)
                        put("createdAt", pr.createdAt)
                    })
                }
            })
            data.put("projectPayments", JSONArray().apply {
                cpDao.getProjectPaymentsList().forEach { pp ->
                    put(JSONObject().apply {
                        put("id", pp.id)
                        put("projectId", pp.projectId)
                        put("accountId", pp.accountId)
                        put("amountPaise", pp.amountPaise)
                        put("paymentType", pp.paymentType)
                        put("dateMillis", pp.dateMillis)
                        put("note", pp.note ?: JSONObject.NULL)
                    })
                }
            })
            data.put("projectExpenses", JSONArray().apply {
                cpDao.getProjectExpensesList().forEach { pe ->
                    put(JSONObject().apply {
                        put("id", pe.id)
                        put("projectId", pe.projectId)
                        put("accountId", pe.accountId ?: JSONObject.NULL)
                        put("paidByPartnerId", pe.paidByPartnerId ?: JSONObject.NULL)
                        put("amountPaise", pe.amountPaise)
                        put("expenseKind", pe.expenseKind)
                        put("dateMillis", pe.dateMillis)
                        put("note", pe.note ?: JSONObject.NULL)
                    })
                }
            })
            data.put("projectPartners", JSONArray().apply {
                cpDao.getProjectPartnersList().forEach { pt ->
                    put(JSONObject().apply {
                        put("id", pt.id)
                        put("projectId", pt.projectId)
                        put("name", pt.name)
                        put("phone", pt.phone ?: JSONObject.NULL)
                        put("shareBps", pt.shareBps)
                        put("isSelf", pt.isSelf)
                    })
                }
            })
        }

        templateAndInvestmentDao?.let { tiDao ->
            data.put("expenseTemplates", JSONArray().apply {
                tiDao.getExpenseTemplatesList().forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("name", t.name)
                        put("iconKey", t.iconKey)
                        put("defaultAccountId", t.defaultAccountId ?: JSONObject.NULL)
                        put("note", t.note ?: JSONObject.NULL)
                        put("createdAt", t.createdAt)
                    })
                }
            })
            data.put("expenseTemplateItems", JSONArray().apply {
                tiDao.getExpenseTemplateItemsList().forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("templateId", item.templateId)
                        put("categoryId", item.categoryId ?: JSONObject.NULL)
                        put("label", item.label)
                        put("amountPaise", item.amountPaise)
                        put("personId", item.personId ?: JSONObject.NULL)
                        put("beneficiaryMemberId", item.beneficiaryMemberId ?: JSONObject.NULL)
                        put("note", item.note ?: JSONObject.NULL)
                        put("sortOrder", item.sortOrder)
                    })
                }
            })
            data.put("budgetTemplates", JSONArray().apply {
                tiDao.getBudgetTemplatesList().forEach { bt ->
                    put(JSONObject().apply {
                        put("id", bt.id)
                        put("name", bt.name)
                        put("iconKey", bt.iconKey)
                        put("period", bt.period)
                        put("isDefault", bt.isDefault)
                        put("note", bt.note ?: JSONObject.NULL)
                        put("createdAt", bt.createdAt)
                    })
                }
            })
            data.put("budgetTemplateItems", JSONArray().apply {
                tiDao.getBudgetTemplateItemsList().forEach { bi ->
                    put(JSONObject().apply {
                        put("id", bi.id)
                        put("templateId", bi.templateId)
                        put("categoryId", bi.categoryId)
                        put("defaultAmountPaise", bi.defaultAmountPaise)
                        put("sortOrder", bi.sortOrder)
                    })
                }
            })
            data.put("investments", JSONArray().apply {
                tiDao.getInvestmentsList().forEach { inv ->
                    put(JSONObject().apply {
                        put("id", inv.id)
                        put("name", inv.name)
                        put("assetType", inv.assetType)
                        put("linkedAccountId", inv.linkedAccountId ?: JSONObject.NULL)
                        put("recurringPaymentId", inv.recurringPaymentId ?: JSONObject.NULL)
                        put("unitsMilli", inv.unitsMilli)
                        put("investedPaise", inv.investedPaise)
                        put("currentValuePaise", inv.currentValuePaise)
                        put("lastValuationDate", inv.lastValuationDate ?: JSONObject.NULL)
                        put("status", inv.status)
                        put("note", inv.note ?: JSONObject.NULL)
                        put("createdAt", inv.createdAt)
                        put("updatedAt", inv.updatedAt)
                    })
                }
            })
            data.put("investmentValuations", JSONArray().apply {
                tiDao.getInvestmentValuationsList().forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("investmentId", v.investmentId)
                        put("date", v.date)
                        put("valuePaise", v.valuePaise)
                        put("investedPaise", v.investedPaise)
                        put("note", v.note ?: JSONObject.NULL)
                        put("createdAt", v.createdAt)
                    })
                }
            })
        }

        val root = JSONObject().apply {
            put("app", "Pocket Manager")
            put("version", 6)
            put("exportedAt", FormatUtils.nowDateTimeStr())
            put("data", data)
        }
        return root.toString(2)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (isNull(key)) return null
        val v = optString(key, "")
        return v.takeIf { it.isNotBlank() && it != "null" }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (isNull(key)) return null
        val v = optInt(key, -1)
        return if (v > 0) v else null
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN() || v.isInfinite()) null else v
    }

    suspend fun restoreBackupJson(
        dao: PocketDao,
        jsonContent: String,
        isBusinessWorkspace: Boolean = false,
        clientProjectDao: ClientProjectDao? = null,
        templateAndInvestmentDao: TemplateAndInvestmentDao? = null
    ): Int {
        val parsed = JSONObject(jsonContent)
        val data = parsed.optJSONObject("data") ?: parsed
        val accountsArr = data.optJSONArray("accounts")
            ?: throw IllegalArgumentException("This file is not a valid Pocket Manager backup")

        templateAndInvestmentDao?.let { tiDao ->
            tiDao.clearAllInvestmentValuations()
            tiDao.clearAllInvestments()
            tiDao.clearAllBudgetTemplateItems()
            tiDao.clearAllBudgetTemplates()
            tiDao.clearAllExpenseTemplateItems()
            tiDao.clearAllExpenseTemplates()
        }
        clientProjectDao?.let { cpDao ->
            cpDao.clearAllPayments()
            cpDao.clearAllExpenses()
            cpDao.clearAllPartners()
            cpDao.clearAllProjects()
            cpDao.clearAllClients()
        }
        dao.clearDetectedPayments()
        dao.clearChecklistItems()
        dao.clearChecklists()
        dao.clearSmsLogs()
        dao.clearDebtPayments()
        dao.clearDebts()
        dao.clearSettlements()
        dao.clearGroupExpenses()
        dao.clearGroupParticipants()
        dao.clearSplitGroups()
        dao.clearGoalTransactions()
        dao.clearGoals()
        dao.clearBudgetItems()
        dao.clearBudgets()
        dao.clearTransactions()
        dao.clearRecurringPayments()
        dao.clearPeople()
        dao.clearFamilyMembers()
        dao.clearCategories()
        dao.clearAccounts()
        dao.clearReminders()
        dao.clearTodos()
        dao.clearNotes()
        dao.clearAppSettings()

        var totalImported = 0

        val accounts = (0 until accountsArr.length()).map { i ->
            val o = accountsArr.getJSONObject(i)
            AccountEntity(
                id = o.optInt("id", 0),
                name = o.optString("name", "Account"),
                type = o.optString("type", "cash"),
                institution = o.optNullableString("institution"),
                openingBalance = o.optDouble("openingBalance", 0.0),
                color = o.optString("color", "#0b6b54"),
                icon = o.optString("icon", "wallet"),
                isArchived = o.optBoolean("isArchived", false),
                creditLimit = o.optDouble("creditLimit", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
                statementDate = o.optNullableInt("statementDate")?.takeIf { it in 1..31 },
                dueDate = o.optNullableInt("dueDate")?.takeIf { it in 1..31 }
            )
        }
        dao.insertAccounts(accounts)
        totalImported += accounts.size

        data.optJSONArray("categories")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CategoryEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Category"),
                    kind = o.optString("kind", "expense"),
                    parentId = o.optNullableInt("parentId"),
                    color = o.optString("color", "#0b6b54"),
                    icon = o.optString("icon", "tag"),
                    sortOrder = o.optInt("sortOrder", i)
                )
            }
            dao.insertCategories(list)
            totalImported += list.size
        }

        data.optJSONArray("people")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PersonEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Contact"),
                    kind = o.optString("kind", "person"),
                    phone = o.optNullableString("phone"),
                    email = o.optNullableString("email"),
                    company = o.optNullableString("company"),
                    notes = o.optNullableString("notes")
                )
            }
            dao.insertPeople(list)
            totalImported += list.size
        }

        val familyMembersArr = data.optJSONArray("familyMembers")
        if (familyMembersArr != null) {
            val list = (0 until familyMembersArr.length()).map { i ->
                val o = familyMembersArr.getJSONObject(i)
                FamilyMemberEntity(
                    id = o.optInt("id", 0),
                    workspaceId = o.optString("workspaceId", "default").ifBlank { "default" },
                    name = o.optString("name", "Member").ifBlank { "Member" },
                    relationship = o.optString("relationship", "Other").ifBlank { "Other" },
                    isActive = o.optBoolean("isActive", true),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            dao.insertFamilyMembers(list)
            totalImported += list.size
        } else if (!isBusinessWorkspace) {
            PocketDatabase.seedDefaultFamilyMembersIfEmpty(dao)
        }

        data.optJSONArray("recurringPayments")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RecurringPaymentEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Schedule"),
                    kind = o.optString("kind", "subscription"),
                    amount = o.optDouble("amount", 0.0),
                    frequency = o.optString("frequency", "monthly"),
                    intervalCount = o.optInt("intervalCount", 1),
                    nextDueDate = o.optString("nextDueDate", FormatUtils.todayStr()).take(10),
                    dueTime = o.optString("dueTime", "09:00"),
                    alertDaysBefore = o.optInt("alertDaysBefore", 3),
                    accountId = o.optNullableInt("accountId"),
                    categoryId = o.optNullableInt("categoryId"),
                    personId = o.optNullableInt("personId"),
                    totalInstallments = o.optNullableInt("totalInstallments"),
                    paidInstallments = o.optInt("paidInstallments", 0),
                    isActive = o.optBoolean("isActive", true),
                    note = o.optNullableString("note"),
                    direction = o.optString("direction", "expense").ifBlank { "expense" },
                    hasInterest = o.optBoolean("hasInterest", false),
                    interestMethod = o.optString("interestMethod", "simple").ifBlank { "simple" },
                    interestRateBps = o.optInt("interestRateBps", 0).coerceAtLeast(0),
                    ratePeriod = o.optString("ratePeriod", "yearly").ifBlank { "yearly" },
                    autoPost = o.optBoolean("autoPost", false),
                    lastPostedPeriodKey = o.optNullableString("lastPostedPeriodKey"),
                    toAccountId = o.optNullableInt("toAccountId")
                )
            }
            dao.insertRecurringPayments(list)
            totalImported += list.size
        }

        data.optJSONArray("transactions")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TransactionEntity(
                    id = o.optInt("id", 0),
                    type = o.optString("type", "expense"),
                    amount = o.optDouble("amount", 0.0),
                    accountId = o.optInt("accountId", 1),
                    toAccountId = o.optNullableInt("toAccountId"),
                    categoryId = o.optNullableInt("categoryId"),
                    personId = o.optNullableInt("personId"),
                    recurringPaymentId = o.optNullableInt("recurringPaymentId"),
                    party = o.optNullableString("party"),
                    note = o.optNullableString("note"),
                    date = o.optString("date", FormatUtils.todayStr()).take(10),
                    beneficiaryMemberId = o.optNullableInt("beneficiaryMemberId"),
                    feeAmount = o.optDouble("feeAmount", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
                    feeBearer = o.optNullableString("feeBearer"),
                    feeKind = o.optNullableString("feeKind"),
                    linkedDebtId = o.optNullableInt("linkedDebtId"),
                    linkedNoteId = o.optNullableInt("linkedNoteId"),
                    budgetPlanKey = o.optNullableString("budgetPlanKey")
                )
            }
            dao.insertTransactions(list)
            totalImported += list.size
        }

        data.optJSONArray("budgets")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BudgetEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Budget"),
                    period = o.optString("period", "monthly"),
                    categoryId = o.optNullableInt("categoryId"),
                    amount = o.optDouble("amount", 0.0),
                    startDate = o.optString("startDate", FormatUtils.todayStr()).take(10),
                    endDate = o.optString("endDate", FormatUtils.todayStr()).take(10),
                    note = o.optNullableString("note"),
                    isLocked = o.optBoolean("isLocked", false),
                    iconKey = o.optNullableString("iconKey"),
                    templateId = o.optNullableInt("templateId")
                )
            }
            dao.insertBudgets(list)
            totalImported += list.size
        }

        data.optJSONArray("budgetItems")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BudgetItemEntity(
                    id = o.optInt("id", 0),
                    budgetId = o.optInt("budgetId", 1),
                    subCategoryId = o.optNullableInt("subCategoryId"),
                    label = o.optString("label", "Bucket"),
                    planned = o.optDouble("planned", 0.0),
                    note = o.optNullableString("note")
                )
            }
            dao.insertBudgetItems(list)
            totalImported += list.size
        }

        data.optJSONArray("splitGroups")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SplitGroupEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Group"),
                    type = o.optString("type", "family"),
                    description = o.optNullableString("description"),
                    eventDate = o.optString("eventDate", FormatUtils.todayStr()).take(10)
                )
            }
            dao.insertSplitGroups(list)
            totalImported += list.size
        }

        val restoredSelfPartIds = mutableSetOf<Int>()
        data.optJSONArray("groupParticipants")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val part = GroupParticipantEntity(
                    id = o.optInt("id", 0),
                    groupId = o.optInt("groupId", 1),
                    name = o.optString("name", "Member"),
                    phone = o.optNullableString("phone"),
                    sharePercent = o.optDouble("sharePercent", 50.0),
                    isSelf = o.optBoolean("isSelf", false),
                    initialPaid = o.optDouble("initialPaid", 0.0)
                )
                if (part.isSelf && part.id > 0) {
                    restoredSelfPartIds.add(part.id)
                }
                part
            }
            dao.insertGroupParticipants(list)
            totalImported += list.size
        }

        data.optJSONArray("groupExpenses")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val paidById = o.optNullableInt("paidByParticipantId")
                val acctId = o.optNullableInt("accountId")
                val isPaidBySelf = paidById == null ||
                    restoredSelfPartIds.isEmpty() ||
                    paidById in restoredSelfPartIds
                val safeAffectBalance = if (o.has("affectAccountBalance")) {
                    o.optBoolean("affectAccountBalance", false) && isPaidBySelf && acctId != null
                } else {
                    isPaidBySelf && acctId != null
                }
                GroupExpenseEntity(
                    id = o.optInt("id", 0),
                    groupId = o.optInt("groupId", 1),
                    title = o.optString("title", "Expense"),
                    amount = o.optDouble("amount", 0.0),
                    paidByParticipantId = paidById,
                    accountId = if (isPaidBySelf) acctId else null,
                    categoryId = o.optNullableInt("categoryId"),
                    date = o.optString("date", FormatUtils.todayStr()).take(10),
                    note = o.optNullableString("note"),
                    splitMode = o.optString("splitMode", "legacy").ifBlank { "legacy" },
                    splitSharesJson = o.optNullableString("splitSharesJson"),
                    affectAccountBalance = safeAffectBalance
                )
            }
            dao.insertGroupExpenses(list)
            totalImported += list.size
        }

        data.optJSONArray("settlements")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SettlementEntity(
                    id = o.optInt("id", 0),
                    groupId = o.optInt("groupId", 1),
                    participantId = o.optInt("participantId", 1),
                    amount = o.optDouble("amount", 0.0),
                    direction = o.optString("direction", "received"),
                    method = o.optString("method", "cash"),
                    accountId = o.optNullableInt("accountId"),
                    date = o.optString("date", FormatUtils.todayStr()).take(10),
                    note = o.optNullableString("note"),
                    toParticipantId = o.optNullableInt("toParticipantId")
                )
            }
            dao.insertSettlements(list)
            totalImported += list.size
        }

        data.optJSONArray("debts")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val acctId = o.optNullableInt("accountId")
                val safeAffectBalance = if (o.has("affectAccountBalance")) {
                    o.optBoolean("affectAccountBalance", true)
                } else {
                    acctId != null
                }
                DebtEntity(
                    id = o.optInt("id", 0),
                    partyName = o.optString("partyName", "Contact"),
                    personId = o.optNullableInt("personId"),
                    phone = o.optNullableString("phone"),
                    kind = o.optString("kind", "receivable"),
                    amount = o.optDouble("amount", 0.0),
                    accountId = acctId,
                    reason = o.optNullableString("reason"),
                    dueDate = o.optNullableString("dueDate")?.take(10),
                    status = o.optString("status", "open"),
                    alertEnabled = o.optBoolean("alertEnabled", true),
                    alertDaysBefore = o.optInt("alertDaysBefore", 3),
                    affectAccountBalance = safeAffectBalance,
                    hasInterest = o.optBoolean("hasInterest", false),
                    lenderType = o.optNullableString("lenderType"),
                    interestRate = o.optDouble("interestRate", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
                    ratePeriod = o.optString("ratePeriod", "yearly").ifBlank { "yearly" },
                    interestMethod = o.optString("interestMethod", "reducing").ifBlank { "reducing" },
                    durationMonths = o.optNullableInt("durationMonths"),
                    isMediatorLoan = o.optBoolean("isMediatorLoan", false),
                    linkedDebtId = o.optNullableInt("linkedDebtId"),
                    borrowerName = o.optNullableString("borrowerName")
                )
            }
            dao.insertDebts(list)
            totalImported += list.size
        }

        data.optJSONArray("debtPayments")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DebtPaymentEntity(
                    id = o.optInt("id", 0),
                    debtId = o.optInt("debtId", 1),
                    amount = o.optDouble("amount", 0.0),
                    method = o.optString("method", "cash"),
                    accountId = o.optNullableInt("accountId"),
                    date = o.optString("date", FormatUtils.todayStr()).take(10),
                    note = o.optNullableString("note"),
                    principalPaid = o.optNullableDouble("principalPaid"),
                    interestPaid = o.optDouble("interestPaid", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
                    lateFeePaid = o.optDouble("lateFeePaid", 0.0).let { if (it.isNaN() || it.isInfinite()) 0.0 else it },
                    paidOnBehalfOfBorrower = o.optBoolean("paidOnBehalfOfBorrower", false)
                )
            }
            dao.insertDebtPayments(list)
            totalImported += list.size
        }

        data.optJSONArray("smsLogs")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SmsLogEntity(
                    id = o.optInt("id", 0),
                    debtId = o.optNullableInt("debtId"),
                    phone = o.optString("phone", ""),
                    message = o.optString("message", ""),
                    status = o.optString("status", "sent"),
                    provider = o.optNullableString("provider")
                )
            }
            dao.insertSmsLogs(list)
            totalImported += list.size
        }

        data.optJSONArray("goals")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val completed = o.optBoolean("isCompleted", false)
                val defaultStatus = if (completed) "achieved" else "active"
                GoalEntity(
                    id = o.optInt("id", 0),
                    name = o.optString("name", "Goal"),
                    targetAmount = o.optDouble("targetAmount", 0.0),
                    deadline = o.optNullableString("deadline")?.take(10),
                    accountId = o.optNullableInt("accountId"),
                    color = o.optString("color", "#b45309"),
                    icon = o.optString("icon", "target"),
                    fulfillmentPlan = o.optString("fulfillmentPlan", "goal_spend"),
                    note = o.optNullableString("note"),
                    status = o.optString("status", defaultStatus).ifBlank { defaultStatus },
                    isCompleted = completed,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            dao.insertGoals(list)
            totalImported += list.size
        }

        data.optJSONArray("goalTransactions")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                GoalTransactionEntity(
                    id = o.optInt("id", 0),
                    goalId = o.optInt("goalId", 1),
                    type = o.optString("type", "deposit"),
                    amount = o.optDouble("amount", 0.0),
                    fromAccountId = o.optNullableInt("fromAccountId"),
                    toAccountId = o.optNullableInt("toAccountId"),
                    categoryId = o.optNullableInt("categoryId"),
                    note = o.optNullableString("note"),
                    date = o.optString("date", FormatUtils.todayStr()).take(10),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
            dao.insertGoalTransactions(list)
            totalImported += list.size
        }

        data.optJSONArray("reminders")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ReminderEntity(
                    id = o.optInt("id", 0),
                    title = o.optString("title", "Reminder"),
                    description = o.optNullableString("description"),
                    remindAt = o.optString("remindAt", FormatUtils.nowDateTimeStr()).take(16),
                    recurrence = o.optString("recurrence", "none"),
                    intervalCount = o.optInt("intervalCount", 1),
                    advanceMinutes = o.optInt("advanceMinutes", 0),
                    relatedType = o.optNullableString("relatedType"),
                    relatedId = o.optNullableInt("relatedId"),
                    isDone = o.optBoolean("isDone", false)
                )
            }
            dao.insertReminders(list)
            totalImported += list.size
        }

        data.optJSONArray("todos")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TodoEntity(
                    id = o.optInt("id", 0),
                    title = o.optString("title", "Task"),
                    description = o.optNullableString("description"),
                    dueAt = o.optNullableString("dueAt")?.take(16),
                    priority = o.optString("priority", "normal"),
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    isDone = o.optBoolean("isDone", false),
                    sortOrder = o.optInt("sortOrder", i)
                )
            }
            dao.insertTodos(list)
            totalImported += list.size
        }

        data.optJSONArray("notes")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val tagsArr = o.optJSONArray("tags")
                val tagsCsv = if (tagsArr != null) {
                    (0 until tagsArr.length()).mapNotNull { tagsArr.optString(it) }.joinToString(",")
                } else {
                    o.optString("tagsCsv", "")
                }
                NoteEntity(
                    id = o.optInt("id", 0),
                    title = o.optString("title", "Untitled note"),
                    content = o.optString("content", ""),
                    tagsCsv = tagsCsv,
                    color = o.optString("color", "#ffffff"),
                    isPinned = o.optBoolean("isPinned", false),
                    isArchived = o.optBoolean("isArchived", false)
                )
            }
            dao.insertNotes(list)
            totalImported += list.size
        }

        data.optJSONArray("checklists")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChecklistEntity(
                    id = o.optInt("id", 0),
                    title = o.optString("title", "Checklist"),
                    category = o.optString("category", "shopping"),
                    color = o.optString("color", "#0b6b54"),
                    icon = o.optString("icon", "list"),
                    trackCost = o.optBoolean("trackCost", true),
                    isArchived = o.optBoolean("isArchived", false)
                )
            }
            dao.insertChecklists(list)
            totalImported += list.size
        }

        data.optJSONArray("checklistItems")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ChecklistItemEntity(
                    id = o.optInt("id", 0),
                    checklistId = o.optInt("checklistId", 1),
                    title = o.optString("title", "Item"),
                    quantity = o.optString("quantity", ""),
                    estimatedCost = o.optDouble("estimatedCost", 0.0),
                    isChecked = o.optBoolean("isChecked", false),
                    sortOrder = o.optInt("sortOrder", i)
                )
            }
            dao.insertChecklistItems(list)
            totalImported += list.size
        }

        data.optJSONArray("appSettings")?.let { arr ->
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AppSettingEntity(
                    key = o.optString("key", "app"),
                    value = o.optString("value", "{}")
                )
            }
            dao.insertSettings(list)
            totalImported += list.size
        }

        clientProjectDao?.let { cpDao ->
            data.optJSONArray("clients")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ClientEntity(
                        id = o.optInt("id", 0),
                        name = o.optString("name", "Client"),
                        phone = o.optNullableString("phone"),
                        notes = o.optNullableString("notes"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                cpDao.insertClients(list)
                totalImported += list.size
            }
            data.optJSONArray("clientProjects")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ClientProjectEntity(
                        id = o.optInt("id", 0),
                        clientId = o.optInt("clientId", 0),
                        title = o.optString("title", "Project"),
                        contractValuePaise = o.optLong("contractValuePaise", 0L).coerceAtLeast(0L),
                        status = o.optString("status", "active").ifBlank { "active" },
                        hasPartners = o.optBoolean("hasPartners", false),
                        notes = o.optNullableString("notes"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                cpDao.insertProjects(list)
                totalImported += list.size
            }
            data.optJSONArray("projectPartners")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ProjectPartnerEntity(
                        id = o.optInt("id", 0),
                        projectId = o.optInt("projectId", 0),
                        name = o.optString("name", "Partner"),
                        phone = o.optNullableString("phone"),
                        shareBps = o.optInt("shareBps", 0).coerceIn(0, 10_000),
                        isSelf = o.optBoolean("isSelf", false)
                    )
                }
                cpDao.insertPartners(list)
                totalImported += list.size
            }
            data.optJSONArray("projectPayments")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ProjectPaymentEntity(
                        id = o.optInt("id", 0),
                        projectId = o.optInt("projectId", 0),
                        accountId = o.optInt("accountId", 1),
                        amountPaise = o.optLong("amountPaise", 0L).coerceAtLeast(0L),
                        paymentType = o.optString("paymentType", "milestone").ifBlank { "milestone" },
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        note = o.optNullableString("note")
                    )
                }
                cpDao.insertPayments(list)
                totalImported += list.size
            }
            data.optJSONArray("projectExpenses")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ProjectExpenseEntity(
                        id = o.optInt("id", 0),
                        projectId = o.optInt("projectId", 0),
                        accountId = o.optNullableInt("accountId"),
                        paidByPartnerId = o.optNullableInt("paidByPartnerId"),
                        amountPaise = o.optLong("amountPaise", 0L).coerceAtLeast(0L),
                        expenseKind = o.optString("expenseKind", "overhead").ifBlank { "overhead" },
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        note = o.optNullableString("note")
                    )
                }
                cpDao.insertExpenses(list)
                totalImported += list.size
            }
        }

        templateAndInvestmentDao?.let { tiDao ->
            data.optJSONArray("expenseTemplates")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ExpenseTemplateEntity(
                        id = o.optInt("id", 0),
                        name = o.optString("name", "Template"),
                        iconKey = o.optString("iconKey", "receipt").ifBlank { "receipt" },
                        defaultAccountId = o.optNullableInt("defaultAccountId"),
                        note = o.optNullableString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                tiDao.insertExpenseTemplates(list)
                totalImported += list.size
            }
            data.optJSONArray("expenseTemplateItems")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    ExpenseTemplateItemEntity(
                        id = o.optInt("id", 0),
                        templateId = o.optInt("templateId", 0),
                        categoryId = o.optNullableInt("categoryId"),
                        label = o.optString("label", "Item"),
                        amountPaise = o.optLong("amountPaise", 0L).coerceAtLeast(0L),
                        personId = o.optNullableInt("personId"),
                        beneficiaryMemberId = o.optNullableInt("beneficiaryMemberId"),
                        note = o.optNullableString("note"),
                        sortOrder = o.optInt("sortOrder", 0)
                    )
                }
                tiDao.insertExpenseTemplateItems(list)
                totalImported += list.size
            }
            data.optJSONArray("budgetTemplates")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    BudgetTemplateEntity(
                        id = o.optInt("id", 0),
                        name = o.optString("name", "Budget Template"),
                        iconKey = o.optString("iconKey", "folder").ifBlank { "folder" },
                        period = o.optString("period", "monthly").ifBlank { "monthly" },
                        isDefault = o.optBoolean("isDefault", false),
                        note = o.optNullableString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                tiDao.insertBudgetTemplates(list)
                totalImported += list.size
            }
            data.optJSONArray("budgetTemplateItems")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    BudgetTemplateItemEntity(
                        id = o.optInt("id", 0),
                        templateId = o.optInt("templateId", 0),
                        categoryId = o.optInt("categoryId", 0),
                        defaultAmountPaise = o.optLong("defaultAmountPaise", 0L).coerceAtLeast(0L),
                        sortOrder = o.optInt("sortOrder", 0)
                    )
                }
                tiDao.insertBudgetTemplateItems(list)
                totalImported += list.size
            }
            data.optJSONArray("investments")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    InvestmentEntity(
                        id = o.optInt("id", 0),
                        name = o.optString("name", "Investment"),
                        assetType = o.optString("assetType", "mutual_fund").ifBlank { "mutual_fund" },
                        linkedAccountId = o.optNullableInt("linkedAccountId"),
                        recurringPaymentId = o.optNullableInt("recurringPaymentId"),
                        unitsMilli = o.optLong("unitsMilli", 0L).coerceAtLeast(0L),
                        investedPaise = o.optLong("investedPaise", 0L).coerceAtLeast(0L),
                        currentValuePaise = o.optLong("currentValuePaise", 0L).coerceAtLeast(0L),
                        lastValuationDate = o.optNullableString("lastValuationDate"),
                        status = o.optString("status", "active").ifBlank { "active" },
                        note = o.optNullableString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                    )
                }
                tiDao.insertInvestments(list)
                totalImported += list.size
            }
            data.optJSONArray("investmentValuations")?.let { arr ->
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    InvestmentValuationEntity(
                        id = o.optInt("id", 0),
                        investmentId = o.optInt("investmentId", 0),
                        date = o.optString("date", FormatUtils.todayStr()).take(10),
                        valuePaise = o.optLong("valuePaise", 0L).coerceAtLeast(0L),
                        investedPaise = o.optLong("investedPaise", 0L).coerceAtLeast(0L),
                        note = o.optNullableString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                tiDao.insertInvestmentValuations(list)
                totalImported += list.size
            }
        }

        return totalImported
    }
}
