package com.example.domain

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.viewmodel.AppUiState
import java.io.File
import java.io.FileOutputStream

enum class ReportModule(val id: String, val title: String, val subtitle: String) {
    EXECUTIVE("executive", "Executive Summary Report", "Complete overview across all modules"),
    TRANSACTIONS("transactions", "Transactions Ledger Report", "Income, expenses, and transfers"),
    ACCOUNTS("accounts", "Accounts & Balances Report", "Opening balances, monthly inflows/outflows, and net worth"),
    BUDGETS("budgets", "Budgets & Overrun Report", "Planned vs actual spending and sub-category buckets"),
    SPLIT("split", "Split Groups & Shares Report", "Group spending, member shares, and unsettled balances"),
    DEBTS("debts", "Debts & Receivables Report", "Lent/borrowed records, partial payments, and overdue status"),
    RECURRING("recurring", "Recurring Payments & EMIs Report", "Subscriptions, EMIs, installments, and due dates"),
    GOALS("goals", "Savings Goals Report", "Targets, saved progress, and daily required savings"),
    PEOPLE("people", "People & Counterparty Report", "Transaction volume and open dues per contact"),
    CHECKLISTS_TASKS("checklists", "Checklists & Tasks Report", "Bazar/Study checklists, estimated costs, and tasks")
}

data class ReportRow(
    val col1: String,
    val col2: String,
    val col3: String,
    val col4: String,
    val isHighlight: Boolean = false
)

data class GeneratedReportData(
    val module: ReportModule,
    val generatedDate: String,
    val summaryMetrics: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<ReportRow>
)

object ReportPdfGenerator {

    fun buildReportData(
        module: ReportModule,
        state: AppUiState,
        fromDate: String = "",
        toDate: String = ""
    ): GeneratedReportData {
        val today = FormatUtils.todayStr()
        val filteredTxs = state.txs.filter { t ->
            (fromDate.isBlank() || t.date >= fromDate) && (toDate.isBlank() || t.date <= toDate)
        }

        return when (module) {
            ReportModule.EXECUTIVE -> {
                val dash = state.dash
                val inc = filteredTxs.filter { it.type == "income" }.sumOf { it.amount }
                val exp = filteredTxs.filter { it.type == "expense" }.sumOf { it.amount }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Net Worth" to FormatUtils.money(dash?.totalBalance ?: 0.0),
                        "Period Income" to FormatUtils.money(inc),
                        "Period Expense" to FormatUtils.money(exp),
                        "Net Receivable / Debt" to FormatUtils.money(dash?.summary?.netDebt ?: 0.0)
                    ),
                    headers = listOf("Module", "Active Records", "Primary Metric", "Status"),
                    rows = listOf(
                        ReportRow("Accounts", "${state.accounts.size} linked", FormatUtils.money(state.accounts.sumOf { it.balance }), "Healthy"),
                        ReportRow("Transactions", "${filteredTxs.size} entries", "Net ${FormatUtils.money(inc - exp, sign = true)}", "${filteredTxs.count { it.type == "expense" }} expenses"),
                        ReportRow("Budgets", "${state.budgets.size} plans", "Spent ${FormatUtils.money(state.budgets.sumOf { it.spent })}", "${state.budgets.count { it.progress > 100 }} over limit", state.budgets.any { it.progress > 100 }),
                        ReportRow("Split Groups", "${state.groups.size} groups", "Spend ${FormatUtils.money(state.groups.sumOf { it.totalExpense })}", "Unsettled ${FormatUtils.money(state.groups.sumOf { it.unsettled })}"),
                        ReportRow("Debts & Dues", "${state.debts.size} records", "Rec ${FormatUtils.money(dash?.summary?.receivable ?: 0.0)}", "${dash?.summary?.overdueCount ?: 0} overdue", (dash?.summary?.overdueCount ?: 0) > 0),
                        ReportRow("Recurring Bills/EMIs", "${state.recurringPayments.count { it.isActive }} active", "${FormatUtils.money(state.recurringPayments.filter { it.isActive }.sumOf { it.amount })}/cycle", "${state.recurringPayments.count { it.overdue }} overdue"),
                        ReportRow("Savings Goals", "${state.goals.size} goals", "Saved ${FormatUtils.money(state.goals.sumOf { it.saved })}", "Target ${FormatUtils.money(state.goals.sumOf { it.targetAmount })}"),
                        ReportRow("People Directory", "${state.people.size} contacts", "Vol ${FormatUtils.money(state.people.sumOf { it.transactionVolume })}", "Dues ${FormatUtils.money(state.people.sumOf { it.openDues })}"),
                        ReportRow("Checklists & Tasks", "${state.checklists.size} lists / ${state.todos.size} tasks", "Est. ${FormatUtils.money(state.checklists.sumOf { it.totalEstimatedCost })}", "${state.todos.count { !it.isDone }} open tasks")
                    )
                )
            }

            ReportModule.TRANSACTIONS -> {
                val inc = filteredTxs.filter { it.type == "income" }.sumOf { it.amount }
                val exp = filteredTxs.filter { it.type == "expense" }.sumOf { it.amount }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Income" to FormatUtils.money(inc),
                        "Total Expense" to FormatUtils.money(exp),
                        "Net Cashflow" to FormatUtils.money(inc - exp, sign = true),
                        "Total Entries" to FormatUtils.bn(filteredTxs.size)
                    ),
                    headers = listOf("Date", "Category / Party", "Account", "Amount"),
                    rows = filteredTxs.map { t ->
                        val sign = if (t.type == "income") "+" else if (t.type == "expense") "−" else "⇄ "
                        ReportRow(
                            col1 = FormatUtils.formatDate(t.date),
                            col2 = t.categoryName ?: t.party ?: t.type.uppercase(),
                            col3 = t.accountName ?: "—",
                            col4 = "$sign${FormatUtils.money(t.amount)}",
                            isHighlight = t.type == "expense" && t.amount >= 5000.0
                        )
                    }
                )
            }

            ReportModule.ACCOUNTS -> {
                val total = state.accounts.sumOf { it.balance }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Net Worth" to FormatUtils.money(total),
                        "Month Inflow" to FormatUtils.money(state.accounts.sumOf { it.monthIn }),
                        "Month Outflow" to FormatUtils.money(state.accounts.sumOf { it.monthOut }),
                        "Total Accounts" to FormatUtils.bn(state.accounts.size)
                    ),
                    headers = listOf("Account", "Type / Institution", "Month In / Out", "Current Balance"),
                    rows = state.accounts.map { a ->
                        ReportRow(
                            col1 = a.name,
                            col2 = "${FormatUtils.ACCOUNT_TYPE_LABEL[a.type] ?: a.type}${a.institution?.let { " · $it" } ?: ""}",
                            col3 = "+${FormatUtils.money(a.monthIn, compact = true)} / −${FormatUtils.money(a.monthOut, compact = true)}",
                            col4 = FormatUtils.money(a.balance),
                            isHighlight = a.balance < 0
                        )
                    }
                )
            }

            ReportModule.BUDGETS -> {
                val planned = state.budgets.sumOf { it.amount }
                val spent = state.budgets.sumOf { it.spent }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Planned" to FormatUtils.money(planned),
                        "Total Spent" to FormatUtils.money(spent),
                        "Remaining" to FormatUtils.money(planned - spent),
                        "Over-Limit Plans" to FormatUtils.bn(state.budgets.count { it.progress > 100.0 })
                    ),
                    headers = listOf("Budget / Bucket", "Period & Category", "Spent vs Planned", "Usage %"),
                    rows = state.budgets.flatMap { b ->
                        val mainRow = ReportRow(
                            col1 = b.name,
                            col2 = "${FormatUtils.PERIOD_LABEL[b.period] ?: b.period} · ${b.categoryName ?: "All"}",
                            col3 = "${FormatUtils.money(b.spent)} / ${FormatUtils.money(b.amount)}",
                            col4 = FormatUtils.pct(b.progress, 1),
                            isHighlight = b.progress > 100.0
                        )
                        val subRows = b.items.map { item ->
                            ReportRow(
                                col1 = "  ↳ ${item.label}",
                                col2 = "Sub-bucket",
                                col3 = "${FormatUtils.money(item.actual)} / ${FormatUtils.money(item.planned)}",
                                col4 = FormatUtils.pct(item.progress, 0),
                                isHighlight = item.actual > item.planned && item.planned > 0
                            )
                        }
                        listOf(mainRow) + subRows
                    }
                )
            }

            ReportModule.SPLIT -> {
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Group Spend" to FormatUtils.money(state.groups.sumOf { it.totalExpense }),
                        "My Net Position" to FormatUtils.money(state.groups.sumOf { it.myNet }, sign = true),
                        "Unsettled Amount" to FormatUtils.money(state.groups.sumOf { it.unsettled }),
                        "Total Groups" to FormatUtils.bn(state.groups.size)
                    ),
                    headers = listOf("Group / Member", "Share / Role", "Paid / Owed", "Net Status"),
                    rows = state.groups.flatMap { g ->
                        val head = ReportRow(
                            col1 = g.name,
                            col2 = "${g.participants.size} members",
                            col3 = "Total ${FormatUtils.money(g.totalExpense)}",
                            col4 = if (g.unsettled < 0.5) "Settled" else "Due ${FormatUtils.money(g.unsettled)}",
                            isHighlight = g.unsettled > 0.5
                        )
                        val mems = g.participants.map { p ->
                            ReportRow(
                                col1 = "  • ${p.name}${if (p.isSelf) " (Me)" else ""}",
                                col2 = "${FormatUtils.pct(p.sharePercent, 1)} share",
                                col3 = "Paid ${FormatUtils.money(p.paid)} / Owes ${FormatUtils.money(p.owed)}",
                                col4 = if (p.net < -0.5) "Pays ${FormatUtils.money(-p.net)}" else if (p.net > 0.5) "Gets ${FormatUtils.money(p.net)}" else "Clear"
                            )
                        }
                        listOf(head) + mems
                    }
                )
            }

            ReportModule.DEBTS -> {
                val rec = state.debts.filter { it.kind == "receivable" }.sumOf { it.remaining }
                val pay = state.debts.filter { it.kind == "payable" }.sumOf { it.remaining }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Receivable" to FormatUtils.money(rec),
                        "Total Debt Payable" to FormatUtils.money(pay),
                        "Net Position" to FormatUtils.money(rec - pay, sign = true),
                        "Overdue Records" to FormatUtils.bn(state.debts.count { it.isOverdue })
                    ),
                    headers = listOf("Party", "Kind & Due Date", "Paid / Total", "Remaining"),
                    rows = state.debts.map { d ->
                        ReportRow(
                            col1 = "${d.partyName}${d.phone?.let { " ($it)" } ?: ""}",
                            col2 = "${FormatUtils.DEBT_KIND_LABEL[d.kind] ?: d.kind} · ${d.dueDate?.let { FormatUtils.formatDate(it) } ?: "No deadline"}",
                            col3 = "${FormatUtils.money(d.paid)} / ${FormatUtils.money(d.amount)}",
                            col4 = FormatUtils.money(d.remaining),
                            isHighlight = d.isOverdue
                        )
                    }
                )
            }

            ReportModule.RECURRING -> {
                val active = state.recurringPayments.filter { it.isActive }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Active Schedules" to FormatUtils.bn(active.size),
                        "Scheduled Total" to FormatUtils.money(active.sumOf { it.amount }),
                        "Overdue Count" to FormatUtils.bn(active.count { it.overdue }),
                        "Paused / Done" to FormatUtils.bn(state.recurringPayments.count { !it.isActive })
                    ),
                    headers = listOf("Schedule Name", "Type & Frequency", "Next Due Date", "Amount & Status"),
                    rows = state.recurringPayments.map { p ->
                        val inst = if (p.totalInstallments != null) " (${p.paidInstallments}/${p.totalInstallments})" else ""
                        ReportRow(
                            col1 = "${p.name}$inst",
                            col2 = "${FormatUtils.RECURRING_KIND_LABEL[p.kind] ?: p.kind} · ${FormatUtils.RECURRING_FREQ_LABEL[p.frequency] ?: p.frequency}",
                            col3 = FormatUtils.formatDate(p.nextDueDate),
                            col4 = "${FormatUtils.money(p.amount)} (${if (!p.isActive) "Paused" else if (p.overdue) "Overdue" else "Active"})",
                            isHighlight = p.isActive && p.overdue
                        )
                    }
                )
            }

            ReportModule.GOALS -> {
                val target = state.goals.sumOf { it.targetAmount }
                val saved = state.goals.sumOf { it.saved }
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Target" to FormatUtils.money(target),
                        "Total Saved" to FormatUtils.money(saved),
                        "Remaining to Save" to FormatUtils.money(kotlin.math.max(0.0, target - saved)),
                        "Completed Goals" to FormatUtils.bn(state.goals.count { it.saved >= it.targetAmount && it.targetAmount > 0 })
                    ),
                    headers = listOf("Goal Name", "Deadline & Plan", "Saved / Target", "Progress"),
                    rows = state.goals.map { g ->
                        ReportRow(
                            col1 = g.name,
                            col2 = "${g.deadline?.let { FormatUtils.formatDate(it) } ?: "Open"} · ${FormatUtils.FULFILLMENT_LABEL[g.fulfillmentPlan] ?: g.fulfillmentPlan}",
                            col3 = "${FormatUtils.money(g.saved)} / ${FormatUtils.money(g.targetAmount)}",
                            col4 = FormatUtils.pct(g.progress, 1)
                        )
                    }
                )
            }

            ReportModule.PEOPLE -> {
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Contacts" to FormatUtils.bn(state.people.size),
                        "Total Volume" to FormatUtils.money(state.people.sumOf { it.transactionVolume }),
                        "Total Receivable" to FormatUtils.money(state.people.sumOf { it.openReceivable }),
                        "Total Payable" to FormatUtils.money(state.people.sumOf { it.openPayable })
                    ),
                    headers = listOf("Contact / Business", "Phone / Company", "Tx Count & Volume", "Open Dues"),
                    rows = state.people.map { p ->
                        ReportRow(
                            col1 = p.name,
                            col2 = listOfNotNull(p.company, p.phone).joinToString(" · ").ifBlank { p.kind },
                            col3 = "${p.transactionCount} txns · ${FormatUtils.money(p.transactionVolume)}",
                            col4 = if (p.openDues > 0) FormatUtils.money(p.openDues) else "Clear",
                            isHighlight = p.openDues > 0
                        )
                    }
                )
            }

            ReportModule.CHECKLISTS_TASKS -> {
                GeneratedReportData(
                    module = module,
                    generatedDate = FormatUtils.formatDate(today, true),
                    summaryMetrics = listOf(
                        "Total Checklists" to FormatUtils.bn(state.checklists.size),
                        "Checklist Est. Cost" to FormatUtils.money(state.checklists.sumOf { it.totalEstimatedCost }),
                        "Open Tasks" to FormatUtils.bn(state.todos.count { !it.isDone }),
                        "Completed Tasks" to FormatUtils.bn(state.todos.count { it.isDone })
                    ),
                    headers = listOf("Checklist / Task", "Category / Priority", "Items / Due Date", "Cost / Status"),
                    rows = state.checklists.map { cl ->
                        ReportRow(
                            col1 = "📋 ${cl.title}",
                            col2 = cl.category,
                            col3 = "${cl.checkedCount}/${cl.totalCount} items checked",
                            col4 = if (cl.trackCost) FormatUtils.money(cl.totalEstimatedCost) else "${FormatUtils.pct(cl.progress)} done"
                        )
                    } + state.todos.map { td ->
                        ReportRow(
                            col1 = "☑ ${td.title}",
                            col2 = "Task (${FormatUtils.PRIORITY_LABEL[td.priority] ?: td.priority})",
                            col3 = td.dueAt?.take(10)?.let { FormatUtils.formatDate(it) } ?: "No due date",
                            col4 = if (td.isDone) "Completed" else "Open"
                        )
                    }
                )
            }
        }
    }

    fun exportReportCsv(report: GeneratedReportData): String {
        fun cell(s: String): String =
            if (s.contains(",") || s.contains("\"") || s.contains("\n")) "\"${s.replace("\"", "\"\"")}\"" else s

        val sb = StringBuilder("\uFEFF")
        sb.appendLine(cell(report.module.title))
        sb.appendLine("Generated,${cell(report.generatedDate)}")
        sb.appendLine()
        report.summaryMetrics.forEach { (k, v) ->
            sb.appendLine("${cell(k)},${cell(v)}")
        }
        sb.appendLine()
        sb.appendLine(report.headers.joinToString(",") { cell(it) })
        report.rows.forEach { r ->
            sb.appendLine(listOf(r.col1, r.col2, r.col3, r.col4).joinToString(",") { cell(it) })
        }
        return sb.toString()
    }

    fun generatePdfFile(context: Context, report: GeneratedReportData): File {
        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width in points
        val pageHeight = 842 // A4 height in points

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 107, 84)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(93, 122, 113)
            textSize = 10f
        }
        val metricLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(93, 122, 113)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metricValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 28, 24)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(234, 246, 241)
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 107, 84)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 28, 24)
            textSize = 9f
        }
        val highlightTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 76, 63)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 228, 222)
            strokeWidth = 0.8f
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdf.startPage(pageInfo)
        var canvas: Canvas = page.canvas
        var y = 42f

        // Header Banner
        canvas.drawText("Pocket Manager — ${report.module.title}", 36f, y, titlePaint)
        y += 16f
        canvas.drawText("${report.module.subtitle}  |  Generated: ${report.generatedDate}", 36f, y, subPaint)
        y += 20f

        // Summary metrics row
        val boxWidth = (pageWidth - 72f) / 4f
        report.summaryMetrics.take(4).forEachIndexed { idx, (label, value) ->
            val x = 36f + idx * boxWidth
            canvas.drawRect(x, y, x + boxWidth - 8f, y + 38f, headerBgPaint)
            canvas.drawText(label.uppercase(), x + 8f, y + 14f, metricLabelPaint)
            canvas.drawText(value.take(20), x + 8f, y + 30f, metricValuePaint)
        }
        y += 54f

        val colX = floatArrayOf(36f, 195f, 345f, 475f)
        val colMaxChars = intArrayOf(26, 25, 22, 18)

        fun drawTableHeader(c: Canvas, topY: Float): Float {
            c.drawRect(36f, topY, pageWidth - 36f, topY + 22f, headerBgPaint)
            report.headers.take(4).forEachIndexed { idx, h ->
                c.drawText(h.take(colMaxChars[idx]), colX[idx] + 4f, topY + 15f, headerTextPaint)
            }
            return topY + 28f
        }

        y = drawTableHeader(canvas, y)

        for (row in report.rows) {
            if (y > pageHeight - 52f) {
                pdf.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = 42f
                y = drawTableHeader(canvas, y)
            }
            val cols = listOf(row.col1, row.col2, row.col3, row.col4)
            cols.forEachIndexed { idx, text ->
                val p = if (row.isHighlight && idx == 3) highlightTextPaint else rowTextPaint
                canvas.drawText(text.take(colMaxChars[idx]), colX[idx] + 4f, y + 11f, p)
            }
            y += 18f
            canvas.drawLine(36f, y, pageWidth - 36f, y, linePaint)
            y += 4f
        }

        pdf.finishPage(page)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "pocket-manager-${report.module.id}-${FormatUtils.todayStr()}.pdf")
        FileOutputStream(file).use { out ->
            pdf.writeTo(out)
        }
        pdf.close()
        return file
    }

    fun printReport(context: Context, report: GeneratedReportData) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "PocketManager_${report.module.id}_Report"
        val pdfFile = generatePdfFile(context, report)

        printManager.print(
            jobName,
            object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder(pdfFile.name)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    try {
                        if (destination != null) {
                            pdfFile.inputStream().use { input ->
                                FileOutputStream(destination.fileDescriptor).use { output ->
                                    input.copyTo(output)
                                }
                            }
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message)
                    }
                }
            },
            null
        )
    }
}
