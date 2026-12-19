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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class ReportModule(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconKey: String,
    val supportsFilter: Boolean = false
) {
    EXECUTIVE(
        id = "executive",
        title = "Executive Summary Report",
        subtitle = "Complete cross-module financial health overview",
        iconKey = "executive"
    ),
    TRANSACTIONS(
        id = "transactions",
        title = "Transactions Ledger Report",
        subtitle = "Chronological income, expense & transfer ledger",
        iconKey = "transactions",
        supportsFilter = true
    ),
    CATEGORY_SUBCATEGORY(
        id = "categories",
        title = "Category & Sub-Category Report",
        subtitle = "Income, expense, count & % share by category",
        iconKey = "categories",
        supportsFilter = true
    ),
    ACCOUNT_STATEMENT(
        id = "account_statement",
        title = "Account-wise Statement",
        subtitle = "Bank-passbook opening, debit, credit & running balance",
        iconKey = "account_statement",
        supportsFilter = true
    ),
    MEMBER_BENEFICIARY(
        id = "member_beneficiary",
        title = "Member / Staff / Beneficiary Report",
        subtitle = "Expense For attribution & general spend breakdown",
        iconKey = "member_beneficiary",
        supportsFilter = true
    ),
    MONTHLY_CASHFLOW(
        id = "monthly_cashflow",
        title = "Monthly Cash-Flow & Comparison",
        subtitle = "Month-by-month income, expense, savings & MoM %",
        iconKey = "monthly_cashflow"
    ),
    MERCHANT_PARTY(
        id = "merchant_party",
        title = "Merchant / Party-wise Summary",
        subtitle = "Aggregated paid, received, volume & last tx date",
        iconKey = "merchant_party"
    ),
    TAX_EMI_INSURANCE(
        id = "tax_emi_insurance",
        title = "Tax, EMI & Insurance Report",
        subtitle = "Date-wise Loan EMIs, insurance premiums & bank taxes",
        iconKey = "tax_emi_insurance"
    ),
    SAVINGS_GOAL_LIFECYCLE(
        id = "goals_lifecycle",
        title = "Savings Goal Full Lifecycle Ledger",
        subtitle = "Creation, deposits, target achieved, withdrawals & spend",
        iconKey = "goals_lifecycle",
        supportsFilter = true
    ),
    SPLIT_SETTLEMENT(
        id = "split_settlement",
        title = "Split & Share Settlement Ledger",
        subtitle = "Group spend, member shares, settlements & pending dues",
        iconKey = "split_settlement"
    ),
    BUDGETS_VS_ACTUAL(
        id = "budgets_actual",
        title = "Budgets vs. Actual Report",
        subtitle = "Planned vs. actual spend, remaining & over-limit alerts",
        iconKey = "budgets_actual"
    ),
    DEBTS_DUES(
        id = "debts_dues",
        title = "Debts & Dues Report",
        subtitle = "Receivables & payables with paid, remaining & overdue",
        iconKey = "debts_dues"
    ),
    RECURRING_BILLS(
        id = "recurring_bills",
        title = "Recurring Bills & EMIs Report",
        subtitle = "Active schedules, frequency, cycle amount & next due",
        iconKey = "recurring_bills"
    ),
    CHECKLISTS_TASKS(
        id = "checklists_tasks",
        title = "Checklists & Tasks Report",
        subtitle = "Active lists, completion progress & estimated costs",
        iconKey = "checklists_tasks"
    ),
    CREDIT_CARD_FEES(
        id = "credit_card_fees",
        title = "Credit Card & Fees Report",
        subtitle = "Card limits, current due, bill transfers & processing fees",
        iconKey = "credit_card_fees"
    ),
    LOAN_INTEREST_LEDGER(
        id = "loan_interest_ledger",
        title = "Loan & Interest Ledger Report",
        subtitle = "Principal vs. interest vs. late fee installments & remaining",
        iconKey = "loan_interest_ledger"
    ),
    MEDIATOR_LOANS(
        id = "mediator_loans",
        title = "Mediator / Back-to-Back Loan Report",
        subtitle = "Side-by-side lender payable vs. borrower receivable & on-behalf payouts",
        iconKey = "mediator_loans"
    ),
    CLIENT_PROJECTS(
        id = "client_projects",
        title = "Client & Project Ledger",
        subtitle = "Contract value, milestones, overhead vs. recoverable & partner settlements",
        iconKey = "client_projects"
    );

    fun displayTitle(isBusinessWorkspace: Boolean): String = when (this) {
        MEMBER_BENEFICIARY -> if (isBusinessWorkspace) {
            "Staff, Assets & Projects Report"
        } else {
            "Family Member Report (Expense For)"
        }
        else -> title
    }

    fun displaySubtitle(isBusinessWorkspace: Boolean): String = when (this) {
        MEMBER_BENEFICIARY -> if (isBusinessWorkspace) {
            "Breakdown by Staff, Equipment, Projects & General Spend"
        } else {
            "Breakdown by Family Member & General Household Expense"
        }
        else -> subtitle
    }
}

enum class ReportKpiTone {
    BRAND,
    GOOD,
    BAD,
    WARN,
    NEUTRAL
}

data class ReportKpiCard(
    val title: String,
    val value: String,
    val subtitle: String,
    val tone: ReportKpiTone = ReportKpiTone.BRAND
)

data class ReportFilterState(
    val accountId: Int? = null,
    val categoryId: Int? = null,
    val memberId: Int? = null, // null = All, -1 = General Expense only, >0 = specific member/staff ID
    val goalId: Int? = null
)

data class ReportRow(
    val cells: List<String>,
    val isHighlight: Boolean = false,
    val isSectionHeader: Boolean = false,
    val isTotalsRow: Boolean = false
) {
    val col1: String get() = cells.getOrElse(0) { "" }
    val col2: String get() = cells.getOrElse(1) { "" }
    val col3: String get() = cells.getOrElse(2) { "" }
    val col4: String get() = cells.getOrElse(3) { "" }
    val col5: String get() = cells.getOrElse(4) { "" }
}

data class GeneratedReportData(
    val module: ReportModule,
    val displayTitle: String,
    val displaySubtitle: String,
    val workspaceLabel: String,
    val periodLabel: String,
    val filterSummary: String,
    val generatedDate: String,
    val kpiCards: List<ReportKpiCard>,
    val headers: List<String>,
    val rows: List<ReportRow>
) {
    val summaryMetrics: List<Pair<String, String>>
        get() = kpiCards.map { it.title to it.value }
}

/**
 * Pure integer/Long minor-unit (paise/cents) multi-module report generator,
 * CSV exporter, and A4 PDF generator for all 14 Pocket Manager modules.
 */
object ReportPdfGenerator {

    private fun toPaise(amount: Double): Long = MemberExpenseReportEngine.toMinorUnits(amount)

    private fun fmtMoney(paise: Long, sign: Boolean = false, compact: Boolean = false): String {
        val formatted = MemberExpenseReportEngine.formatMinorUnits(paise, compact)
        return if (sign && paise > 0L) "+$formatted" else formatted
    }

    private fun fmtBpPct(bp: Long, showOneDecimal: Boolean = true): String =
        MemberExpenseReportEngine.formatBasisPointsPct(bp, showOneDecimal)

    private fun fmtSignedChangePct(deltaPaise: Long, baseAbsPaise: Long): String {
        if (baseAbsPaise <= 0L) {
            return if (deltaPaise == 0L) "0%" else if (deltaPaise > 0L) "+New" else "−New"
        }
        val absDelta = if (deltaPaise == Long.MIN_VALUE) Long.MAX_VALUE else abs(deltaPaise)
        val bp = ((absDelta * 10_000L) + (baseAbsPaise / 2L)) / baseAbsPaise
        val tenths = (bp + 5L) / 10L
        val whole = tenths / 10L
        val dec = tenths % 10L
        val prefix = when {
            deltaPaise > 0L -> "+"
            deltaPaise < 0L -> "−"
            else -> ""
        }
        return if (dec == 0L) {
            "$prefix${FormatUtils.bn(whole)}%"
        } else {
            "$prefix${FormatUtils.bn(whole)}.${FormatUtils.bn(dec)}%"
        }
    }

    private fun epochMillisToIsoDate(ms: Long): String {
        if (ms <= 0L) return FormatUtils.todayStr()
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
        } catch (_: Exception) {
            FormatUtils.todayStr()
        }
    }

    private fun formatMonthKey(yyyyMm: String): String {
        return try {
            val parts = yyyyMm.split("-")
            val year = parts.getOrNull(0)?.toIntOrNull() ?: return yyyyMm
            val month = parts.getOrNull(1)?.toIntOrNull() ?: return yyyyMm
            val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            val mName = months.getOrElse(month - 1) { yyyyMm }
            "$mName ${FormatUtils.bn(year)}"
        } catch (_: Exception) {
            yyyyMm
        }
    }

    private fun inDateRange(date: String, fromDate: String, toDate: String): Boolean {
        val clean = date.take(10)
        if (fromDate.isNotBlank() && clean < fromDate) return false
        if (toDate.isNotBlank() && clean > toDate) return false
        return true
    }

    private fun resolvePeriodLabel(fromDate: String, toDate: String): String = when {
        fromDate.isBlank() && toDate.isBlank() -> "All time"
        fromDate.isNotBlank() && toDate.isNotBlank() ->
            "${FormatUtils.shortDate(fromDate)} – ${FormatUtils.shortDate(toDate)}"
        fromDate.isNotBlank() -> "From ${FormatUtils.shortDate(fromDate)}"
        else -> "Up to ${FormatUtils.shortDate(toDate)}"
    }

    fun buildReportData(
        module: ReportModule,
        state: AppUiState,
        fromDate: String = "",
        toDate: String = "",
        filter: ReportFilterState = ReportFilterState()
    ): GeneratedReportData {
        val today = FormatUtils.todayStr()
        val isBusiness = state.activeProfile.isBusinessOrWorkWorkspace()
        val workspaceLabel = "${state.activeProfile.name} (${if (isBusiness) "Business / Work" else "Personal"})"
        val periodLabel = resolvePeriodLabel(fromDate, toDate)
        val generatedDate = FormatUtils.formatDate(today, true)
        val displayTitle = module.displayTitle(isBusiness)
        val displaySubtitle = module.displaySubtitle(isBusiness)

        val filteredTxs = state.txs.filter { inDateRange(it.date, fromDate, toDate) }

        return when (module) {
            ReportModule.EXECUTIVE -> buildExecutiveReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs, isBusiness
            )
            ReportModule.TRANSACTIONS -> buildTransactionsReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs, filter
            )
            ReportModule.CATEGORY_SUBCATEGORY -> buildCategorySubCategoryReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs, filter
            )
            ReportModule.ACCOUNT_STATEMENT -> buildAccountStatementReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate, filter
            )
            ReportModule.MEMBER_BENEFICIARY -> buildMemberBeneficiaryReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate, filter, isBusiness
            )
            ReportModule.MONTHLY_CASHFLOW -> buildMonthlyCashflowReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, filteredTxs
            )
            ReportModule.MERCHANT_PARTY -> buildMerchantPartyReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs
            )
            ReportModule.TAX_EMI_INSURANCE -> buildTaxEmiInsuranceReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs
            )
            ReportModule.SAVINGS_GOAL_LIFECYCLE -> buildSavingsGoalLifecycleReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate, filter
            )
            ReportModule.SPLIT_SETTLEMENT -> buildSplitSettlementReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate
            )
            ReportModule.BUDGETS_VS_ACTUAL -> buildBudgetsVsActualReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state
            )
            ReportModule.DEBTS_DUES -> buildDebtsDuesReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state
            )
            ReportModule.RECURRING_BILLS -> buildRecurringBillsReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state
            )
            ReportModule.CHECKLISTS_TASKS -> buildChecklistsTasksReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state
            )
            ReportModule.CREDIT_CARD_FEES -> buildCreditCardFeesReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, filteredTxs
            )
            ReportModule.LOAN_INTEREST_LEDGER -> buildLoanInterestLedgerReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate
            )
            ReportModule.MEDIATOR_LOANS -> buildMediatorLoansReport(
                module, displayTitle, displaySubtitle, workspaceLabel, periodLabel, generatedDate, state, fromDate, toDate
            )
            ReportModule.CLIENT_PROJECTS -> ClientProjectReportBuilder.buildReport(
                module = module,
                displayTitle = displayTitle,
                displaySubtitle = displaySubtitle,
                workspaceLabel = workspaceLabel,
                periodLabel = periodLabel,
                generatedDate = generatedDate,
                snapshot = com.example.viewmodel.ClientProjectsSnapshot()
            )
        }
    }

    // ------------------------------------------------------------------------
    // 1. EXECUTIVE SUMMARY REPORT
    // ------------------------------------------------------------------------
    private fun buildExecutiveReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>,
        isBusiness: Boolean
    ): GeneratedReportData {
        val totalBalPaise = state.accounts.sumOf { toPaise(it.balance) }
        val incTxs = filteredTxs.filter { it.type == "income" }
        val expTxs = filteredTxs.filter { it.type == "expense" }
        val incPaise = incTxs.sumOf { toPaise(it.amount) }
        val expPaise = expTxs.sumOf { toPaise(it.amount) }
        val netFlowPaise = incPaise - expPaise

        val budgetPlannedPaise = state.budgets.sumOf { toPaise(it.amount) }
        val budgetSpentPaise = state.budgets.sumOf { toPaise(it.spent) }
        val overBudgetCount = state.budgets.count { toPaise(it.spent) > toPaise(it.amount) && toPaise(it.amount) > 0L }

        val groupSpendPaise = state.groups.sumOf { it.totalExpensePaise }
        val groupUnsettledPaise = state.groups.sumOf { it.unsettledPaise }

        val recPaise = state.debts.filter { it.kind == "receivable" }.sumOf { toPaise(it.remaining) }
        val payPaise = state.debts.filter { it.kind == "payable" }.sumOf { toPaise(it.remaining) }
        val overdueDebts = state.debts.count { it.isOverdue }

        val activeRec = state.recurringPayments.filter { it.isActive }
        val activeRecPaise = activeRec.sumOf { toPaise(it.amount) }
        val overdueRec = activeRec.count { it.overdue }

        val goalTargetPaise = state.goals.sumOf { toPaise(it.targetAmount) }
        val goalSavedPaise = state.goals.sumOf { toPaise(it.saved) }

        val specificExpPaise = expTxs.filter { it.beneficiaryMemberId != null }.sumOf { toPaise(it.amount) }
        val generalExpPaise = expPaise - specificExpPaise

        val peopleVolPaise = state.people.sumOf { toPaise(it.transactionVolume) }
        val peopleDuesPaise = state.people.sumOf { toPaise(it.openDues) }
        val checklistCostPaise = state.checklists.sumOf { toPaise(it.totalEstimatedCost) }
        val openTasks = state.todos.count { !it.isDone }

        val attrModuleLabel = if (isBusiness) "Staff & Asset Spend" else "Family Attribution"

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "All Modules",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "CURRENT BALANCE",
                    value = fmtMoney(totalBalPaise),
                    subtitle = "Across ${FormatUtils.bn(state.accounts.size)} active account(s)",
                    tone = if (totalBalPaise >= 0L) ReportKpiTone.BRAND else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY IN",
                    value = fmtMoney(incPaise),
                    subtitle = "${FormatUtils.bn(incTxs.size)} credit(s) · $periodLabel",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY OUT",
                    value = fmtMoney(expPaise),
                    subtitle = "${FormatUtils.bn(expTxs.size)} debit(s) · $periodLabel",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "NET CASH FLOW",
                    value = fmtMoney(netFlowPaise, sign = true),
                    subtitle = "${FormatUtils.bn(filteredTxs.size)} entries · $periodLabel",
                    tone = if (netFlowPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
                )
            ),
            headers = listOf("Module", "Active Records", "Primary Metric", "Health / Status"),
            rows = listOf(
                ReportRow(listOf("Accounts", "${FormatUtils.bn(state.accounts.size)} active", fmtMoney(totalBalPaise), if (totalBalPaise >= 0L) "Balanced" else "Negative"), isHighlight = totalBalPaise < 0L),
                ReportRow(listOf("Transactions", "${FormatUtils.bn(filteredTxs.size)} entries", "Net ${fmtMoney(netFlowPaise, sign = true)}", "${FormatUtils.bn(incTxs.size)} in / ${FormatUtils.bn(expTxs.size)} out")),
                ReportRow(listOf(attrModuleLabel, "${FormatUtils.bn(state.familyMembers.count { it.isActive })} tagged profiles", "Tagged ${fmtMoney(specificExpPaise)}", "General ${fmtMoney(generalExpPaise)}")),
                ReportRow(listOf("Budgets", "${FormatUtils.bn(state.budgets.size)} plans", "${fmtMoney(budgetSpentPaise)} / ${fmtMoney(budgetPlannedPaise)}", if (overBudgetCount > 0) "${FormatUtils.bn(overBudgetCount)} over limit" else "On track"), isHighlight = overBudgetCount > 0),
                ReportRow(listOf("Split & Share", "${FormatUtils.bn(state.groups.size)} groups", "Spend ${fmtMoney(groupSpendPaise)}", if (groupUnsettledPaise > 0L) "Unsettled ${fmtMoney(groupUnsettledPaise)}" else "All settled"), isHighlight = groupUnsettledPaise > 0L),
                ReportRow(listOf("Debts & Dues", "${FormatUtils.bn(state.debts.size)} records", "Rec ${fmtMoney(recPaise)} · Pay ${fmtMoney(payPaise)}", if (overdueDebts > 0) "${FormatUtils.bn(overdueDebts)} overdue" else "No overdue"), isHighlight = overdueDebts > 0),
                ReportRow(listOf("Recurring Bills/EMIs", "${FormatUtils.bn(activeRec.size)} active", "${fmtMoney(activeRecPaise)} / cycle", if (overdueRec > 0) "${FormatUtils.bn(overdueRec)} overdue" else "Scheduled"), isHighlight = overdueRec > 0),
                ReportRow(listOf("Savings Goals", "${FormatUtils.bn(state.goals.size)} goals", "Saved ${fmtMoney(goalSavedPaise)}", "Target ${fmtMoney(goalTargetPaise)}")),
                ReportRow(listOf("People Directory", "${FormatUtils.bn(state.people.size)} contacts", "Vol ${fmtMoney(peopleVolPaise)}", if (peopleDuesPaise > 0L) "Dues ${fmtMoney(peopleDuesPaise)}" else "Clear")),
                ReportRow(listOf("Checklists & Tasks", "${FormatUtils.bn(state.checklists.size)} lists · ${FormatUtils.bn(state.todos.size)} tasks", "Est. ${fmtMoney(checklistCostPaise)}", "${FormatUtils.bn(openTasks)} open task(s)"))
            )
        )
    }

    // ------------------------------------------------------------------------
    // 2. TRANSACTIONS LEDGER REPORT
    // ------------------------------------------------------------------------
    private fun buildTransactionsReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>,
        filter: ReportFilterState
    ): GeneratedReportData {
        val selectedAcct = filter.accountId?.let { id -> state.accounts.find { it.id == id } }
        val scopedTxs = if (selectedAcct != null) {
            filteredTxs.filter { it.accountId == selectedAcct.id || it.toAccountId == selectedAcct.id }
        } else {
            filteredTxs
        }.sortedWith(compareBy<TxRow> { it.date }.thenBy { it.id })

        var incPaise = 0L
        var expPaise = 0L
        var incCount = 0
        var expCount = 0
        var transferCount = 0

        for (t in scopedTxs) {
            val amtP = toPaise(t.amount)
            when (t.type) {
                "income" -> {
                    incPaise += amtP
                    incCount++
                }
                "expense" -> {
                    expPaise += amtP
                    expCount++
                }
                else -> {
                    transferCount++
                    if (selectedAcct != null) {
                        if (t.toAccountId == selectedAcct.id) {
                            incPaise += amtP
                            incCount++
                        } else if (t.accountId == selectedAcct.id) {
                            expPaise += amtP
                            expCount++
                        }
                    }
                }
            }
        }
        val netPaise = incPaise - expPaise
        val balPaise = selectedAcct?.let { toPaise(it.balance) } ?: state.accounts.sumOf { toPaise(it.balance) }

        val rows = scopedTxs.map { t ->
            val amtP = toPaise(t.amount)
            val sign = when (t.type) {
                "income" -> "+"
                "expense" -> "−"
                else -> "⇄ "
            }
            val typeLabel = when (t.type) {
                "income" -> "Income"
                "expense" -> "Expense"
                else -> "Transfer"
            }
            val catPart = listOfNotNull(
                t.categoryName?.takeIf { it.isNotBlank() },
                (t.personName ?: t.party)?.takeIf { it.isNotBlank() },
                t.note?.takeIf { it.isNotBlank() }?.take(28)
            ).distinct().joinToString(" · ").ifBlank { typeLabel }
            val acctLabel = if (t.type == "transfer" && !t.toAccountName.isNullOrBlank()) {
                "${t.accountName ?: "—"} → ${t.toAccountName}"
            } else {
                t.accountName ?: "—"
            }
            ReportRow(
                cells = listOf(
                    FormatUtils.formatDate(t.date),
                    catPart,
                    acctLabel,
                    typeLabel,
                    "$sign${fmtMoney(amtP)}"
                ),
                isHighlight = t.type == "expense" && amtP >= 500_000L
            )
        }.toMutableList()

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL",
                        "${FormatUtils.bn(scopedTxs.size)} entries (${FormatUtils.bn(incCount)} in / ${FormatUtils.bn(expCount)} out)",
                        selectedAcct?.name ?: "All Accounts",
                        "Net Flow",
                        fmtMoney(netPaise, sign = true)
                    ),
                    isTotalsRow = true
                )
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = selectedAcct?.name ?: "All Accounts",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "CURRENT BALANCE",
                    value = fmtMoney(balPaise),
                    subtitle = selectedAcct?.let { "${it.name} balance" }
                        ?: "Across ${FormatUtils.bn(state.accounts.size)} active account(s)",
                    tone = if (balPaise >= 0L) ReportKpiTone.BRAND else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY IN",
                    value = fmtMoney(incPaise),
                    subtitle = "${FormatUtils.bn(incCount)} credit(s) · $periodLabel",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY OUT",
                    value = fmtMoney(expPaise),
                    subtitle = "${FormatUtils.bn(expCount)} debit(s) · $periodLabel",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "NET CASH FLOW",
                    value = fmtMoney(netPaise, sign = true),
                    subtitle = "${FormatUtils.bn(scopedTxs.size)} entries (${FormatUtils.bn(transferCount)} transfers)",
                    tone = if (netPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
                )
            ),
            headers = listOf("Date", "Category / Party", "Account", "Type", "Amount"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 3. CATEGORY & SUB-CATEGORY REPORT
    // ------------------------------------------------------------------------
    private fun buildCategorySubCategoryReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>,
        filter: ReportFilterState
    ): GeneratedReportData {
        val catById = state.allCategoriesFlat.associateBy { it.id }
        val selectedMainCat = filter.categoryId?.let { catById[it] }

        data class SubAgg(
            val subId: Int?,
            val name: String,
            var incPaise: Long = 0L,
            var expPaise: Long = 0L,
            var count: Int = 0
        )

        data class MainAgg(
            val mainId: Int?,
            val name: String,
            var incPaise: Long = 0L,
            var expPaise: Long = 0L,
            var count: Int = 0,
            val subs: LinkedHashMap<Int?, SubAgg> = LinkedHashMap()
        )

        val mainMap = LinkedHashMap<Int?, MainAgg>()
        var grandIncPaise = 0L
        var grandExpPaise = 0L
        var grandCount = 0

        for (t in filteredTxs) {
            if (t.type != "income" && t.type != "expense") continue
            val cat = t.categoryId?.let { catById[it] }
            val parent = cat?.parentId?.let { catById[it] }
            val mainId = parent?.id ?: cat?.id
            val mainName = parent?.name ?: cat?.name ?: t.parentName ?: t.categoryName ?: "Uncategorised"

            if (selectedMainCat != null && mainId != selectedMainCat.id) continue

            val subId = if (parent != null) cat.id else null
            val subName = if (parent != null) cat.name else null

            val amtP = toPaise(t.amount)
            val mAgg = mainMap.getOrPut(mainId) { MainAgg(mainId, mainName) }
            if (t.type == "income") {
                mAgg.incPaise += amtP
                grandIncPaise += amtP
            } else {
                mAgg.expPaise += amtP
                grandExpPaise += amtP
            }
            mAgg.count++
            grandCount++

            if (subId != null && subName != null) {
                val sAgg = mAgg.subs.getOrPut(subId) { SubAgg(subId, subName) }
                if (t.type == "income") sAgg.incPaise += amtP else sAgg.expPaise += amtP
                sAgg.count++
            }
        }

        val sortedMains = mainMap.values.sortedWith(
            compareByDescending<MainAgg> { it.expPaise }.thenByDescending { it.incPaise }.thenBy { it.name.lowercase() }
        )

        val rows = mutableListOf<ReportRow>()
        for (m in sortedMains) {
            val shareStr = if (m.expPaise > 0L) {
                fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(m.expPaise, grandExpPaise))
            } else {
                "—"
            }
            rows.add(
                ReportRow(
                    cells = listOf(
                        m.name,
                        if (m.incPaise > 0L) fmtMoney(m.incPaise) else "—",
                        if (m.expPaise > 0L) fmtMoney(m.expPaise) else "—",
                        FormatUtils.bn(m.count),
                        shareStr
                    ),
                    isSectionHeader = m.subs.isNotEmpty()
                )
            )
            val sortedSubs = m.subs.values.sortedWith(
                compareByDescending<SubAgg> { it.expPaise }.thenByDescending { it.incPaise }.thenBy { it.name.lowercase() }
            )
            for (s in sortedSubs) {
                val subShareStr = if (s.expPaise > 0L) {
                    fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(s.expPaise, grandExpPaise))
                } else {
                    "—"
                }
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  ↳ ${s.name}",
                            if (s.incPaise > 0L) fmtMoney(s.incPaise) else "—",
                            if (s.expPaise > 0L) fmtMoney(s.expPaise) else "—",
                            FormatUtils.bn(s.count),
                            subShareStr
                        )
                    )
                )
            }
        }

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL (${FormatUtils.bn(sortedMains.size)} categories)",
                        fmtMoney(grandIncPaise),
                        fmtMoney(grandExpPaise),
                        FormatUtils.bn(grandCount),
                        if (grandExpPaise > 0L) "100%" else "—"
                    ),
                    isTotalsRow = true
                )
            )
        }

        val topExpCat = sortedMains.firstOrNull { it.expPaise > 0L }
        val topShare = topExpCat?.let {
            fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(it.expPaise, grandExpPaise))
        } ?: "0%"

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = selectedMainCat?.name ?: "All Categories",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL MONEY IN",
                    value = fmtMoney(grandIncPaise),
                    subtitle = "${FormatUtils.bn(sortedMains.count { it.incPaise > 0L })} income categories",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY OUT",
                    value = fmtMoney(grandExpPaise),
                    subtitle = "${FormatUtils.bn(sortedMains.count { it.expPaise > 0L })} expense categories",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "NET CASH FLOW",
                    value = fmtMoney(grandIncPaise - grandExpPaise, sign = true),
                    subtitle = "${FormatUtils.bn(grandCount)} entries · $periodLabel",
                    tone = if (grandIncPaise >= grandExpPaise) ReportKpiTone.GOOD else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "TOP SPEND CATEGORY",
                    value = topExpCat?.let { fmtMoney(it.expPaise) } ?: fmtMoney(0L),
                    subtitle = topExpCat?.let { "${it.name} ($topShare)" } ?: "No expenses in window",
                    tone = ReportKpiTone.WARN
                )
            ),
            headers = listOf("Category / Sub-Cat", "Income", "Expense", "Count", "% Share"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 4. ACCOUNT-WISE STATEMENT (BANK PASSBOOK STYLE)
    // ------------------------------------------------------------------------
    private fun buildAccountStatementReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String,
        filter: ReportFilterState
    ): GeneratedReportData {
        val targetAccounts = if (filter.accountId != null) {
            state.accounts.filter { it.id == filter.accountId }
        } else {
            state.accounts
        }

        data class PassbookEntry(
            val date: String,
            val sortOrder: Long,
            val particulars: String,
            val debitPaise: Long,
            val creditPaise: Long
        )

        val rows = mutableListOf<ReportRow>()
        var grandOpeningPaise = 0L
        var grandDebitPaise = 0L
        var grandCreditPaise = 0L
        var grandClosingPaise = 0L
        var totalDebitCount = 0
        var totalCreditCount = 0

        for (acct in targetAccounts) {
            val allEntries = mutableListOf<PassbookEntry>()

            // 1. Standard ledger transactions
            for (t in state.txs) {
                val amtP = toPaise(t.amount)
                when (t.type) {
                    "income" -> if (t.accountId == acct.id) {
                        val desc = listOfNotNull(t.categoryName, t.personName ?: t.party, t.note)
                            .filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "Income" }
                        allEntries.add(PassbookEntry(t.date, t.id.toLong(), desc, 0L, amtP))
                    }
                    "expense" -> if (t.accountId == acct.id) {
                        val desc = listOfNotNull(t.categoryName, t.personName ?: t.party, t.note)
                            .filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "Expense" }
                        allEntries.add(PassbookEntry(t.date, t.id.toLong(), desc, amtP, 0L))
                    }
                    else -> {
                        if (t.accountId == acct.id) {
                            allEntries.add(
                                PassbookEntry(
                                    t.date,
                                    t.id.toLong(),
                                    "Transfer to ${t.toAccountName ?: "Account"}${t.note?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                                    amtP,
                                    0L
                                )
                            )
                        }
                        if (t.toAccountId == acct.id) {
                            allEntries.add(
                                PassbookEntry(
                                    t.date,
                                    t.id.toLong() + 1_000_000L,
                                    "Transfer from ${t.accountName ?: "Account"}${t.note?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
                                    0L,
                                    amtP
                                )
                            )
                        }
                    }
                }
            }

            // 2. Savings Goal deposits / withdrawals affecting account
            for (g in state.goals) {
                for (gt in g.txns) {
                    val amtP = toPaise(gt.amount)
                    if (gt.type == "deposit" && gt.entity.fromAccountId == acct.id) {
                        allEntries.add(
                            PassbookEntry(gt.date, 2_000_000L + gt.id, "Goal Deposit: ${g.name}", amtP, 0L)
                        )
                    } else if (gt.type == "withdraw" && gt.entity.toAccountId == acct.id) {
                        allEntries.add(
                            PassbookEntry(gt.date, 2_000_000L + gt.id, "Goal Withdrawal: ${g.name}", 0L, amtP)
                        )
                    }
                }
            }

            // 3. Debts principal & repayments affecting account
            for (d in state.debts) {
                if (d.affectAccountBalance && d.accountId == acct.id) {
                    val amtP = toPaise(d.amount)
                    val dDate = epochMillisToIsoDate(d.entity.createdAt)
                    if (d.kind == "receivable") {
                        allEntries.add(PassbookEntry(dDate, 3_000_000L + d.id, "Lent to ${d.partyName}", amtP, 0L))
                    } else {
                        allEntries.add(PassbookEntry(dDate, 3_000_000L + d.id, "Borrowed from ${d.partyName}", 0L, amtP))
                    }
                }
                for (p in d.payments) {
                    if (p.entity.accountId == acct.id) {
                        val amtP = toPaise(p.amount)
                        if (d.kind == "receivable") {
                            allEntries.add(PassbookEntry(p.date, 4_000_000L + p.id, "Repayment from ${d.partyName}", 0L, amtP))
                        } else {
                            allEntries.add(PassbookEntry(p.date, 4_000_000L + p.id, "Debt Paid to ${d.partyName}", amtP, 0L))
                        }
                    }
                }
            }

            // 4. Split group expenses (only Paid By Me & affectAccountBalance) & settlements
            for (grp in state.groups) {
                for (ge in grp.expenses) {
                    if (ge.paidByIsSelf && ge.affectAccountBalance && ge.entity.accountId == acct.id) {
                        val amtP = if (ge.amountPaise > 0L) ge.amountPaise else toPaise(ge.amount)
                        allEntries.add(
                            PassbookEntry(ge.date, 5_000_000L + ge.id, "Split: ${grp.name} — ${ge.title}", amtP, 0L)
                        )
                    }
                }
                for (st in grp.settlements) {
                    if (st.direction == "peer" || st.entity.accountId != acct.id) continue
                    val amtP = if (st.amountPaise > 0L) st.amountPaise else toPaise(st.amount)
                    if (st.direction == "received") {
                        allEntries.add(
                            PassbookEntry(st.date, 6_000_000L + st.id, "Split Received: ${st.participantName} (${grp.name})", 0L, amtP)
                        )
                    } else {
                        allEntries.add(
                            PassbookEntry(st.date, 6_000_000L + st.id, "Split Paid: ${st.participantName} (${grp.name})", amtP, 0L)
                        )
                    }
                }
            }

            allEntries.sortWith(compareBy<PassbookEntry> { it.date }.thenBy { it.sortOrder })

            var openingPaise = toPaise(acct.openingBalance)
            val windowEntries = mutableListOf<PassbookEntry>()
            for (e in allEntries) {
                when {
                    fromDate.isNotBlank() && e.date < fromDate -> {
                        openingPaise += e.creditPaise - e.debitPaise
                    }
                    toDate.isNotBlank() && e.date > toDate -> Unit
                    else -> windowEntries.add(e)
                }
            }

            var runningPaise = openingPaise
            var acctDebitPaise = 0L
            var acctCreditPaise = 0L

            rows.add(
                ReportRow(
                    cells = listOf(
                        acct.name,
                        FormatUtils.accountTypeLabel(acct.type) + (acct.institution?.let { " · $it" } ?: ""),
                        "—",
                        "—",
                        "Live ${fmtMoney(toPaise(acct.balance))}"
                    ),
                    isSectionHeader = true
                )
            )
            rows.add(
                ReportRow(
                    cells = listOf(
                        if (fromDate.isNotBlank()) FormatUtils.formatDate(fromDate) else "Opening",
                        "Opening Balance Brought Forward",
                        "—",
                        "—",
                        fmtMoney(openingPaise)
                    )
                )
            )

            for (e in windowEntries) {
                runningPaise += e.creditPaise - e.debitPaise
                acctDebitPaise += e.debitPaise
                acctCreditPaise += e.creditPaise
                if (e.debitPaise > 0L) totalDebitCount++
                if (e.creditPaise > 0L) totalCreditCount++
                rows.add(
                    ReportRow(
                        cells = listOf(
                            FormatUtils.formatDate(e.date),
                            e.particulars,
                            if (e.debitPaise > 0L) fmtMoney(e.debitPaise) else "—",
                            if (e.creditPaise > 0L) fmtMoney(e.creditPaise) else "—",
                            fmtMoney(runningPaise)
                        ),
                        isHighlight = runningPaise < 0L
                    )
                )
            }

            rows.add(
                ReportRow(
                    cells = listOf(
                        if (toDate.isNotBlank()) FormatUtils.formatDate(toDate) else FormatUtils.formatDate(FormatUtils.todayStr()),
                        "Closing Balance (${acct.name})",
                        fmtMoney(acctDebitPaise),
                        fmtMoney(acctCreditPaise),
                        fmtMoney(runningPaise)
                    ),
                    isTotalsRow = true
                )
            )

            grandOpeningPaise += openingPaise
            grandDebitPaise += acctDebitPaise
            grandCreditPaise += acctCreditPaise
            grandClosingPaise += runningPaise
        }

        val filterName = filter.accountId?.let { id -> state.accounts.find { it.id == id }?.name } ?: "All Accounts"

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = filterName,
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "OPENING BALANCE",
                    value = fmtMoney(grandOpeningPaise),
                    subtitle = "Start of $periodLabel",
                    tone = ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY IN",
                    value = fmtMoney(grandCreditPaise),
                    subtitle = "${FormatUtils.bn(totalCreditCount)} credit(s) · $filterName",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY OUT",
                    value = fmtMoney(grandDebitPaise),
                    subtitle = "${FormatUtils.bn(totalDebitCount)} debit(s) · $filterName",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "CLOSING BALANCE",
                    value = fmtMoney(grandClosingPaise),
                    subtitle = "Across ${FormatUtils.bn(targetAccounts.size)} account(s)",
                    tone = if (grandClosingPaise >= 0L) ReportKpiTone.BRAND else ReportKpiTone.BAD
                )
            ),
            headers = listOf("Date", "Particulars", "Debit", "Credit", "Balance"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 5. MEMBER / STAFF / BENEFICIARY REPORT (EXPENSE FOR)
    // ------------------------------------------------------------------------
    private fun buildMemberBeneficiaryReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String,
        filter: ReportFilterState,
        isBusiness: Boolean
    ): GeneratedReportData {
        val range = ReportDateRange(
            startDate = fromDate.takeIf { it.isNotBlank() },
            endDate = toDate.takeIf { it.isNotBlank() },
            displayLabel = periodLabel
        )
        val summary = MemberExpenseReportEngine.buildSummary(state.txs, state.familyMembers, range)
        val memberById = state.familyMembers.associateBy { it.id }

        val periodExpenseTxs = state.txs
            .filter { it.type == "expense" && inDateRange(it.date, fromDate, toDate) }
            .sortedWith(compareBy<TxRow> { it.date }.thenBy { it.id })

        val scopedTxs = when (filter.memberId) {
            null -> periodExpenseTxs
            -1 -> periodExpenseTxs.filter { it.beneficiaryMemberId == null }
            else -> periodExpenseTxs.filter { it.beneficiaryMemberId == filter.memberId }
        }

        val scopedTotalPaise = scopedTxs.sumOf { toPaise(it.amount) }
        val specificLabel = if (isBusiness) "STAFF & ASSET" else "MEMBER-SPECIFIC"
        val generalLabel = if (isBusiness) "General Operating" else "General Household"

        val filterLabel = when (filter.memberId) {
            null -> if (isBusiness) "All Staff, Assets & General" else "All Members & General"
            -1 -> "$generalLabel Only"
            else -> memberById[filter.memberId]?.let { "${it.name} (${it.relationship})" } ?: "Selected #${filter.memberId}"
        }

        val rows = mutableListOf<ReportRow>()

        // Summary breakdown section when viewing All
        if (filter.memberId == null && summary.totalExpenseCount > 0) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "SUMMARY BY ${if (isBusiness) "STAFF / ASSET" else "MEMBER"}",
                        "Classification",
                        "Txns",
                        "% Share",
                        "Total Spend"
                    ),
                    isSectionHeader = true
                )
            )
            rows.add(
                ReportRow(
                    cells = listOf(
                        generalLabel,
                        "Unassigned / Shared",
                        FormatUtils.bn(summary.generalExpenseCount),
                        fmtBpPct(summary.generalShareBp),
                        fmtMoney(summary.generalExpensePaise)
                    )
                )
            )
            for (m in summary.rankedMembers) {
                val shareOfAll = fmtBpPct(
                    MemberExpenseReportEngine.shareBasisPoints(m.totalPaise, summary.totalExpensePaise)
                )
                rows.add(
                    ReportRow(
                        cells = listOf(
                            m.name,
                            m.relationship,
                            FormatUtils.bn(m.txCount),
                            shareOfAll,
                            fmtMoney(m.totalPaise)
                        )
                    )
                )
            }
        }

        // Date-wise detail section
        if (scopedTxs.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "DATE-WISE DETAILS",
                        filterLabel,
                        "${FormatUtils.bn(scopedTxs.size)} entries",
                        "Expense For",
                        fmtMoney(scopedTotalPaise)
                    ),
                    isSectionHeader = true
                )
            )
            for (t in scopedTxs) {
                val bLabel = t.beneficiaryMemberId?.let { id ->
                    t.beneficiaryMemberName ?: memberById[id]?.name ?: "Member #$id"
                } ?: generalLabel
                val catParty = listOfNotNull(
                    t.categoryName,
                    (t.personName ?: t.party)?.takeIf { it.isNotBlank() },
                    t.note?.takeIf { it.isNotBlank() }?.take(24)
                ).distinct().joinToString(" · ").ifBlank { "Expense" }
                rows.add(
                    ReportRow(
                        cells = listOf(
                            FormatUtils.formatDate(t.date),
                            catParty,
                            t.accountName ?: "—",
                            bLabel,
                            fmtMoney(toPaise(t.amount))
                        )
                    )
                )
            }
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL",
                        "${FormatUtils.bn(scopedTxs.size)} expense entries",
                        filterLabel,
                        "100% Scope",
                        fmtMoney(scopedTotalPaise)
                    ),
                    isTotalsRow = true
                )
            )
        }

        val topMember = summary.rankedMembers.firstOrNull()
        val fourthCard = when (filter.memberId) {
            null -> ReportKpiCard(
                title = if (isBusiness) "TOP STAFF / ASSET" else "TOP FAMILY MEMBER",
                value = topMember?.let { fmtMoney(it.totalPaise) } ?: fmtMoney(0L),
                subtitle = topMember?.let { "${it.name} · ${FormatUtils.bn(it.txCount)} txns" } ?: "No tagged expenses",
                tone = ReportKpiTone.WARN
            )
            else -> ReportKpiCard(
                title = "SELECTED SCOPE",
                value = fmtMoney(scopedTotalPaise),
                subtitle = "${FormatUtils.bn(scopedTxs.size)} entries · ${fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(scopedTotalPaise, summary.totalExpensePaise))} of total",
                tone = ReportKpiTone.WARN
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = filterLabel,
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL EXPENSES",
                    value = fmtMoney(summary.totalExpensePaise),
                    subtitle = "${FormatUtils.bn(summary.totalExpenseCount)} entries · $periodLabel",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "GENERAL EXPENSE",
                    value = fmtMoney(summary.generalExpensePaise),
                    subtitle = "${fmtBpPct(summary.generalShareBp)} · ${FormatUtils.bn(summary.generalExpenseCount)} entries",
                    tone = ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = specificLabel,
                    value = fmtMoney(summary.specificExpensePaise),
                    subtitle = "${fmtBpPct(summary.specificShareBp)} · ${FormatUtils.bn(summary.rankedMembers.size)} tagged",
                    tone = ReportKpiTone.BRAND
                ),
                fourthCard
            ),
            headers = listOf("Date / Entity", "Category / Details", "Account / Txns", "Expense For", "Amount"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 6. MONTHLY CASH-FLOW & COMPARISON REPORT
    // ------------------------------------------------------------------------
    private fun buildMonthlyCashflowReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        filteredTxs: List<TxRow>
    ): GeneratedReportData {
        data class MonthBucket(
            val ym: String,
            var incPaise: Long = 0L,
            var expPaise: Long = 0L,
            var count: Int = 0
        )

        val map = LinkedHashMap<String, MonthBucket>()
        for (t in filteredTxs) {
            if (t.type != "income" && t.type != "expense") continue
            val ym = t.date.take(7)
            if (ym.length < 7) continue
            val b = map.getOrPut(ym) { MonthBucket(ym) }
            val amtP = toPaise(t.amount)
            if (t.type == "income") b.incPaise += amtP else b.expPaise += amtP
            b.count++
        }

        val sorted = map.values.sortedBy { it.ym }
        val rows = mutableListOf<ReportRow>()
        var totalIncPaise = 0L
        var totalExpPaise = 0L
        var prevNetPaise: Long? = null
        var bestMonth: MonthBucket? = null
        var bestNetPaise = Long.MIN_VALUE

        for (m in sorted) {
            val netPaise = m.incPaise - m.expPaise
            totalIncPaise += m.incPaise
            totalExpPaise += m.expPaise
            if (netPaise > bestNetPaise) {
                bestNetPaise = netPaise
                bestMonth = m
            }
            val momChange = if (prevNetPaise == null) {
                "Base"
            } else {
                fmtSignedChangePct(netPaise - prevNetPaise, abs(prevNetPaise))
            }
            prevNetPaise = netPaise

            rows.add(
                ReportRow(
                    cells = listOf(
                        formatMonthKey(m.ym),
                        fmtMoney(m.incPaise),
                        fmtMoney(m.expPaise),
                        fmtMoney(netPaise, sign = true),
                        momChange
                    ),
                    isHighlight = netPaise < 0L
                )
            )
        }

        val totalNetPaise = totalIncPaise - totalExpPaise
        val monthCount = sorted.size
        val avgExpPaise = if (monthCount > 0) totalExpPaise / monthCount else 0L
        val savingsRate = if (totalIncPaise > 0L) {
            fmtSignedChangePct(totalNetPaise, totalIncPaise)
        } else {
            "0%"
        }

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL (${FormatUtils.bn(monthCount)} mo)",
                        fmtMoney(totalIncPaise),
                        fmtMoney(totalExpPaise),
                        fmtMoney(totalNetPaise, sign = true),
                        "Avg ${fmtMoney(if (monthCount > 0) totalNetPaise / monthCount else 0L, sign = true)}"
                    ),
                    isTotalsRow = true
                )
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(monthCount)} Active Month(s)",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL MONEY IN",
                    value = fmtMoney(totalIncPaise),
                    subtitle = "Across ${FormatUtils.bn(monthCount)} month(s)",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL MONEY OUT",
                    value = fmtMoney(totalExpPaise),
                    subtitle = "Avg ${fmtMoney(avgExpPaise)} / month",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "NET SAVINGS",
                    value = fmtMoney(totalNetPaise, sign = true),
                    subtitle = "Savings rate $savingsRate · $periodLabel",
                    tone = if (totalNetPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "BEST SAVINGS MONTH",
                    value = if (bestMonth != null) fmtMoney(bestNetPaise, sign = true) else fmtMoney(0L),
                    subtitle = bestMonth?.let { formatMonthKey(it.ym) } ?: "No monthly data",
                    tone = ReportKpiTone.BRAND
                )
            ),
            headers = listOf("Month", "Income", "Expense", "Net Savings", "vs Prev Mo"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 7. MERCHANT / PARTY-WISE SUMMARY REPORT
    // ------------------------------------------------------------------------
    private fun buildMerchantPartyReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>
    ): GeneratedReportData {
        data class PartyAgg(
            val displayName: String,
            var paidPaise: Long = 0L,
            var receivedPaise: Long = 0L,
            var txCount: Int = 0,
            var lastDate: String = ""
        ) {
            val volumePaise: Long get() = paidPaise + receivedPaise
        }

        val map = LinkedHashMap<String, PartyAgg>()
        var grandPaidPaise = 0L
        var grandReceivedPaise = 0L
        var totalTxCount = 0

        for (t in filteredTxs) {
            if (t.type != "income" && t.type != "expense") continue
            val rawName = t.personName?.trim()?.takeIf { it.isNotBlank() }
                ?: t.party?.trim()?.takeIf { it.isNotBlank() }
                ?: "Unspecified Merchant"
            val key = rawName.lowercase(Locale.US)
            val agg = map.getOrPut(key) { PartyAgg(rawName) }
            val amtP = toPaise(t.amount)
            if (t.type == "expense") {
                agg.paidPaise += amtP
                grandPaidPaise += amtP
            } else {
                agg.receivedPaise += amtP
                grandReceivedPaise += amtP
            }
            agg.txCount++
            totalTxCount++
            if (t.date > agg.lastDate) agg.lastDate = t.date
        }

        val sorted = map.values.sortedWith(
            compareByDescending<PartyAgg> { it.volumePaise }.thenBy { it.displayName.lowercase() }
        )

        val rows = sorted.map { p ->
            ReportRow(
                cells = listOf(
                    "${p.displayName} (${FormatUtils.bn(p.txCount)})",
                    if (p.paidPaise > 0L) fmtMoney(p.paidPaise) else "—",
                    if (p.receivedPaise > 0L) fmtMoney(p.receivedPaise) else "—",
                    fmtMoney(p.volumePaise),
                    FormatUtils.formatDate(p.lastDate)
                )
            )
        }.toMutableList()

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL (${FormatUtils.bn(sorted.size)} parties)",
                        fmtMoney(grandPaidPaise),
                        fmtMoney(grandReceivedPaise),
                        fmtMoney(grandPaidPaise + grandReceivedPaise),
                        periodLabel
                    ),
                    isTotalsRow = true
                )
            )
        }

        val topParty = sorted.firstOrNull()
        val openDuesPaise = state.people.sumOf { toPaise(it.openDues) }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(sorted.size)} Merchants / Parties",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL PAID OUT",
                    value = fmtMoney(grandPaidPaise),
                    subtitle = "${FormatUtils.bn(sorted.count { it.paidPaise > 0L })} payee(s) · $periodLabel",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "TOTAL RECEIVED",
                    value = fmtMoney(grandReceivedPaise),
                    subtitle = "${FormatUtils.bn(sorted.count { it.receivedPaise > 0L })} payer(s) · $periodLabel",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL NET VOLUME",
                    value = fmtMoney(grandPaidPaise + grandReceivedPaise),
                    subtitle = "${FormatUtils.bn(totalTxCount)} txns · Dues ${fmtMoney(openDuesPaise)}",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "TOP MERCHANT / PARTY",
                    value = topParty?.let { fmtMoney(it.volumePaise) } ?: fmtMoney(0L),
                    subtitle = topParty?.let { "${it.displayName} (${FormatUtils.bn(it.txCount)} txns)" } ?: "No party entries",
                    tone = ReportKpiTone.WARN
                )
            ),
            headers = listOf("Merchant / Party", "Paid", "Received", "Net Volume", "Last Tx Date"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 8. TAX, EMI & INSURANCE REPORT
    // ------------------------------------------------------------------------
    private fun buildTaxEmiInsuranceReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>
    ): GeneratedReportData {
        val recurringKindById = state.recurringPayments.associate { it.id to it.kind.lowercase(Locale.US) }

        val emiKeys = listOf("emi", "loan", "installment", "instalment", "mortgage", "car finance", "home finance", "credit card bill")
        val insKeys = listOf("insurance", "premium", "lic", "policy", "mediclaim", "health cover", "term plan", "motor cover", "ulip")
        val taxKeys = listOf(
            "tax", "gst", "tds", "cess", "surcharge", "bank charge", "service charge", "annual fee",
            "maintenance fee", "late fee", "penalty", "interest charge", "stamp duty", "sms charge",
            "atm fee", "forex fee", "processing fee", "convenience fee", "brokerage"
        )

        fun classifyTx(t: TxRow): String? {
            val recKind = t.entity.recurringPaymentId?.let { recurringKindById[it] }
            if (recKind == "emi") return "Loan EMI"
            if (recKind == "premium") return "Insurance"

            val haystack = listOfNotNull(
                t.categoryName,
                t.parentName,
                t.party,
                t.personName,
                t.note
            ).joinToString(" ").lowercase(Locale.US)

            if (insKeys.any { haystack.contains(it) }) return "Insurance"
            if (emiKeys.any { haystack.contains(it) }) return "Loan EMI"
            if (taxKeys.any { haystack.contains(it) }) return "Tax / Bank Fee"
            return null
        }

        val matched = mutableListOf<Pair<TxRow, String>>()
        var emiPaise = 0L
        var insPaise = 0L
        var taxPaise = 0L
        var emiCount = 0
        var insCount = 0
        var taxCount = 0

        for (t in filteredTxs.sortedWith(compareBy<TxRow> { it.date }.thenBy { it.id })) {
            if (t.type != "expense") continue
            val bucket = classifyTx(t) ?: continue
            val amtP = toPaise(t.amount)
            matched.add(t to bucket)
            when (bucket) {
                "Loan EMI" -> {
                    emiPaise += amtP
                    emiCount++
                }
                "Insurance" -> {
                    insPaise += amtP
                    insCount++
                }
                else -> {
                    taxPaise += amtP
                    taxCount++
                }
            }
        }

        val totalPaise = emiPaise + insPaise + taxPaise
        val rows = mutableListOf<ReportRow>()

        for ((t, bucket) in matched) {
            val particulars = listOfNotNull(
                t.categoryName,
                (t.personName ?: t.party)?.takeIf { it.isNotBlank() },
                t.note?.takeIf { it.isNotBlank() }?.take(28)
            ).distinct().joinToString(" · ").ifBlank { bucket }
            rows.add(
                ReportRow(
                    cells = listOf(
                        FormatUtils.formatDate(t.date),
                        bucket,
                        particulars,
                        t.accountName ?: "—",
                        fmtMoney(toPaise(t.amount))
                    )
                )
            )
        }

        if (matched.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL PAID",
                        "${FormatUtils.bn(matched.size)} statement entries",
                        "EMI ${fmtMoney(emiPaise)} · Ins ${fmtMoney(insPaise)}",
                        "Tax/Fee ${fmtMoney(taxPaise)}",
                        fmtMoney(totalPaise)
                    ),
                    isTotalsRow = true
                )
            )
        }

        // Also include scheduled active EMIs & Insurance policies for complete financial visibility
        val scheduledEmiIns = state.recurringPayments.filter {
            it.isActive && (it.kind.equals("emi", true) || it.kind.equals("premium", true))
        }
        if (scheduledEmiIns.isNotEmpty()) {
            val schedTotalPaise = scheduledEmiIns.sumOf { toPaise(it.amount) }
            rows.add(
                ReportRow(
                    cells = listOf(
                        "ACTIVE SCHEDULES",
                        "Upcoming EMIs & Insurance",
                        "${FormatUtils.bn(scheduledEmiIns.size)} active policies/EMIs",
                        "Cycle Total",
                        fmtMoney(schedTotalPaise)
                    ),
                    isSectionHeader = true
                )
            )
            for (r in scheduledEmiIns) {
                val inst = r.totalInstallments?.let { " (${r.paidInstallments}/$it)" } ?: ""
                rows.add(
                    ReportRow(
                        cells = listOf(
                            FormatUtils.formatDate(r.nextDueDate),
                            if (r.kind.equals("emi", true)) "Scheduled EMI" else "Scheduled Ins.",
                            "${r.name}$inst",
                            FormatUtils.RECURRING_FREQ_LABEL[r.frequency] ?: r.frequency,
                            fmtMoney(toPaise(r.amount))
                        ),
                        isHighlight = r.overdue
                    )
                )
            }
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "EMIs, Insurance & Taxes",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL PAID (EMI/INS/TAX)",
                    value = fmtMoney(totalPaise),
                    subtitle = "${FormatUtils.bn(matched.size)} entries · $periodLabel",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "LOAN EMIs PAID",
                    value = fmtMoney(emiPaise),
                    subtitle = "${FormatUtils.bn(emiCount)} EMI transaction(s)",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "INSURANCE PREMIUMS",
                    value = fmtMoney(insPaise),
                    subtitle = "${FormatUtils.bn(insCount)} policy payment(s)",
                    tone = ReportKpiTone.WARN
                ),
                ReportKpiCard(
                    title = "TAX & BANK CHARGES",
                    value = fmtMoney(taxPaise),
                    subtitle = "${FormatUtils.bn(taxCount)} tax / fee charge(s)",
                    tone = ReportKpiTone.NEUTRAL
                )
            ),
            headers = listOf("Date", "Classification", "Particulars", "Account / Freq", "Amount"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 9. SAVINGS GOAL FULL LIFECYCLE LEDGER
    // ------------------------------------------------------------------------
    private fun buildSavingsGoalLifecycleReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String,
        filter: ReportFilterState
    ): GeneratedReportData {
        val targetGoals = if (filter.goalId != null) {
            state.goals.filter { it.id == filter.goalId }
        } else {
            state.goals
        }

        var sumTargetPaise = 0L
        var sumSavedPaise = 0L
        var sumDepositedPaise = 0L
        var sumWithdrawnPaise = 0L
        var sumSpentPaise = 0L
        var sumRemainingPaise = 0L
        var achievedCount = 0
        var fulfilledCount = 0

        val rows = mutableListOf<ReportRow>()

        for (g in targetGoals) {
            val targetPaise = toPaise(g.targetAmount)
            val savedPaise = toPaise(g.saved)
            val depPaise = toPaise(g.deposited)
            val wdPaise = toPaise(g.withdrawn)
            val spPaise = toPaise(g.spent)
            val remPaise = maxOf(0L, targetPaise - savedPaise)

            sumTargetPaise += targetPaise
            sumSavedPaise += savedPaise
            sumDepositedPaise += depPaise
            sumWithdrawnPaise += wdPaise
            sumSpentPaise += spPaise
            sumRemainingPaise += remPaise

            val sortedTxns = g.txns.sortedWith(compareBy<GoalTxnDetail> { it.date }.thenBy { it.id })
            val createdIso = epochMillisToIsoDate(g.entity.createdAt)
            val earliestDate = sortedTxns.firstOrNull()?.date?.takeIf { it < createdIso } ?: createdIso

            val goalHeaderStatus = when {
                spPaise > 0L && (g.isCompleted || savedPaise <= 0L) -> "Fulfilled / Purchased"
                g.isCompleted || (targetPaise > 0L && (savedPaise >= targetPaise || depPaise - wdPaise >= targetPaise)) -> "Target Achieved"
                else -> "Active · ${fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(savedPaise, targetPaise))}"
            }

            rows.add(
                ReportRow(
                    cells = listOf(
                        g.name,
                        "Target ${fmtMoney(targetPaise)}",
                        g.deadline?.let { "Due ${FormatUtils.formatDate(it)}" } ?: "Open deadline",
                        "Saved ${fmtMoney(savedPaise)}",
                        goalHeaderStatus
                    ),
                    isSectionHeader = true
                )
            )

            // 1. Goal Created audit row
            if (inDateRange(earliestDate, fromDate, toDate) || fromDate.isBlank()) {
                rows.add(
                    ReportRow(
                        cells = listOf(
                            FormatUtils.formatDate(earliestDate),
                            "${g.name} — Plan: ${FormatUtils.fulfillmentLabel(g.fulfillmentPlan)}",
                            "Goal Created",
                            fmtMoney(targetPaise),
                            "Opening ${fmtMoney(0L)}"
                        )
                    )
                )
            }

            var runningBalPaise = 0L
            var achievedDate: String? = null
            var lastSpendDate: String? = null

            for (t in sortedTxns) {
                val amtP = toPaise(t.amount)
                val showInWindow = inDateRange(t.date, fromDate, toDate)
                when (t.type) {
                    "deposit" -> {
                        runningBalPaise += amtP
                        if (showInWindow) {
                            val src = t.fromAccount?.let { "From $it" } ?: "Manual deposit"
                            val noteSuffix = t.note?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                            rows.add(
                                ReportRow(
                                    cells = listOf(
                                        FormatUtils.formatDate(t.date),
                                        "$src$noteSuffix",
                                        "Deposit",
                                        "+${fmtMoney(amtP)}",
                                        "Bal ${fmtMoney(runningBalPaise)}"
                                    )
                                )
                            )
                        }
                        if (achievedDate == null && targetPaise > 0L && runningBalPaise >= targetPaise) {
                            achievedDate = t.date
                            if (showInWindow) {
                                rows.add(
                                    ReportRow(
                                        cells = listOf(
                                            FormatUtils.formatDate(t.date),
                                            "${g.name} reached 100% target",
                                            "Target Achieved",
                                            fmtMoney(targetPaise),
                                            "Milestone Reached"
                                        ),
                                        isHighlight = false
                                    )
                                )
                            }
                        }
                    }
                    "withdraw" -> {
                        runningBalPaise -= amtP
                        if (showInWindow) {
                            val dst = t.toAccount?.let { "To $it" } ?: "To Account"
                            val noteSuffix = t.note?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                            rows.add(
                                ReportRow(
                                    cells = listOf(
                                        FormatUtils.formatDate(t.date),
                                        "$dst$noteSuffix",
                                        "Withdrawal",
                                        "−${fmtMoney(amtP)}",
                                        "Bal ${fmtMoney(runningBalPaise)}"
                                    ),
                                    isHighlight = true
                                )
                            )
                        }
                    }
                    "spend" -> {
                        runningBalPaise -= amtP
                        lastSpendDate = t.date
                        if (showInWindow) {
                            val catNote = listOfNotNull(t.category, t.note).filter { it.isNotBlank() }
                                .joinToString(" · ").ifBlank { "Goal purchase executed" }
                            rows.add(
                                ReportRow(
                                    cells = listOf(
                                        FormatUtils.formatDate(t.date),
                                        catNote,
                                        "Goal Purchase / Spend",
                                        "−${fmtMoney(amtP)}",
                                        "Bal ${fmtMoney(runningBalPaise)}"
                                    )
                                )
                            )
                        }
                    }
                }
            }

            if (achievedDate != null || g.isCompleted) achievedCount++
            if (lastSpendDate != null) fulfilledCount++

            val summaryDate = lastSpendDate ?: achievedDate ?: FormatUtils.todayStr()
            val statusDetail = buildString {
                if (achievedDate != null) append("Achieved ${FormatUtils.shortDate(achievedDate)}")
                if (lastSpendDate != null) {
                    if (isNotEmpty()) append(" · ")
                    append("Purchased ${FormatUtils.shortDate(lastSpendDate)}")
                }
                if (isEmpty()) {
                    append("Remaining ${fmtMoney(remPaise)}")
                }
            }

            rows.add(
                ReportRow(
                    cells = listOf(
                        FormatUtils.formatDate(summaryDate),
                        "Dep ${fmtMoney(depPaise)} · Wd ${fmtMoney(wdPaise)} · Spent ${fmtMoney(spPaise)}",
                        "Lifecycle Summary",
                        fmtMoney(savedPaise),
                        statusDetail
                    ),
                    isTotalsRow = true
                )
            )
        }

        val overallPct = fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(sumSavedPaise, sumTargetPaise))
        val filterName = filter.goalId?.let { id -> state.goals.find { it.id == id }?.name } ?: "All Goals"

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = filterName,
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL TARGET",
                    value = fmtMoney(sumTargetPaise),
                    subtitle = "Across ${FormatUtils.bn(targetGoals.size)} savings goal(s)",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "CURRENTLY SAVED",
                    value = fmtMoney(sumSavedPaise),
                    subtitle = "$overallPct funded · ${FormatUtils.bn(achievedCount)} achieved",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "LIFECYCLE FLOW",
                    value = fmtMoney(sumDepositedPaise),
                    subtitle = "Wd ${fmtMoney(sumWithdrawnPaise)} · Spent ${fmtMoney(sumSpentPaise)}",
                    tone = ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = "REMAINING TO SAVE",
                    value = fmtMoney(sumRemainingPaise),
                    subtitle = "${FormatUtils.bn(fulfilledCount)} goal purchase(s) recorded",
                    tone = if (sumRemainingPaise > 0L) ReportKpiTone.WARN else ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Date", "Goal & Particulars", "Lifecycle Event", "Amount", "Balance / Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 10. SPLIT & SHARE SETTLEMENT LEDGER
    // ------------------------------------------------------------------------
    private fun buildSplitSettlementReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String
    ): GeneratedReportData {
        val totalSpendPaise = state.groups.sumOf { it.totalExpensePaise }
        val myNetPaise = state.groups.sumOf { it.myNetPaise }
        val unsettledPaise = state.groups.sumOf { it.unsettledPaise }
        val allSettlements = state.groups.flatMap { g ->
            g.settlements.filter { inDateRange(it.date, fromDate, toDate) }
        }
        val settledTotalPaise = allSettlements.sumOf { if (it.amountPaise > 0L) it.amountPaise else toPaise(it.amount) }
        val pendingTransfersCount = state.groups.sumOf { it.netPairwiseSettlements.size }

        val rows = mutableListOf<ReportRow>()

        for (g in state.groups) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        g.name,
                        "${FormatUtils.bn(g.participants.size)} members · ${FormatUtils.bn(g.expenses.size)} bills",
                        "Total ${fmtMoney(g.totalExpensePaise)}",
                        if (g.unsettledPaise > 0L) fmtMoney(g.unsettledPaise) else fmtMoney(0L),
                        if (g.unsettledPaise > 0L) "Unsettled" else "Settled"
                    ),
                    isSectionHeader = true,
                    isHighlight = g.unsettledPaise > 0L
                )
            )
            for (p in g.participants) {
                val statusText = when {
                    p.netPaise > 0L -> "Gets ${fmtMoney(p.netPaise)}"
                    p.netPaise < 0L -> "Pays ${fmtMoney(-p.netPaise)}"
                    else -> "Clear"
                }
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  • ${p.name}${if (p.isSelf) " (Me)" else ""}",
                            "Fair Share ${fmtMoney(p.owedPaise)}",
                            "Paid ${fmtMoney(p.paidPaise)}",
                            fmtMoney(p.netPaise, sign = true),
                            statusText
                        ),
                        isHighlight = p.netPaise < 0L
                    )
                )
            }
            val grpSettlements = g.settlements.filter { inDateRange(it.date, fromDate, toDate) }
            for (st in grpSettlements) {
                val amtP = if (st.amountPaise > 0L) st.amountPaise else toPaise(st.amount)
                val desc = when (st.direction) {
                    "peer" -> "${st.participantName} → ${st.toParticipantName ?: "Member"}"
                    "received" -> "${st.participantName} → Me"
                    else -> "Me → ${st.participantName}"
                }
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  ✓ ${FormatUtils.formatDate(st.date)}",
                            desc,
                            FormatUtils.methodLabel(st.method),
                            fmtMoney(amtP),
                            "Settled"
                        )
                    )
                )
            }
            for (line in g.netPairwiseSettlements) {
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  → Pending Transfer",
                            "${line.fromName} → ${line.toName}",
                            "Smart Net Due",
                            fmtMoney(line.amountPaise),
                            "Pending"
                        ),
                        isHighlight = true
                    )
                )
            }
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(state.groups.size)} Split Group(s)",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL GROUP SPEND",
                    value = fmtMoney(totalSpendPaise),
                    subtitle = "Across ${FormatUtils.bn(state.groups.size)} split group(s)",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "COMPLETED SETTLEMENTS",
                    value = fmtMoney(settledTotalPaise),
                    subtitle = "${FormatUtils.bn(allSettlements.size)} recorded payment(s)",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "MY NET POSITION",
                    value = fmtMoney(myNetPaise, sign = true),
                    subtitle = if (myNetPaise >= 0L) "Net amount you get back" else "Net amount you owe",
                    tone = if (myNetPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "UNSETTLED / REMAINING",
                    value = fmtMoney(unsettledPaise),
                    subtitle = "${FormatUtils.bn(pendingTransfersCount)} pending settlement(s)",
                    tone = if (unsettledPaise > 0L) ReportKpiTone.WARN else ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Group / Member", "Share / Transfer", "Paid / Method", "Amount / Net", "Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 11. BUDGETS VS. ACTUAL REPORT
    // ------------------------------------------------------------------------
    private fun buildBudgetsVsActualReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState
    ): GeneratedReportData {
        val plannedPaise = state.budgets.sumOf { toPaise(it.amount) }
        val spentPaise = state.budgets.sumOf { toPaise(it.spent) }
        val remPaise = plannedPaise - spentPaise
        val overCount = state.budgets.count { toPaise(it.spent) > toPaise(it.amount) && toPaise(it.amount) > 0L }
        val overallUsage = fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(spentPaise, plannedPaise))

        val rows = mutableListOf<ReportRow>()
        for (b in state.budgets) {
            val bPlanP = toPaise(b.amount)
            val bSpentP = toPaise(b.spent)
            val bRemP = bPlanP - bSpentP
            val isOver = bSpentP > bPlanP && bPlanP > 0L
            val pctStr = fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(bSpentP, bPlanP))
            val statusStr = if (isOver) "Over by ${fmtMoney(-bRemP)}" else "${fmtMoney(bRemP)} left ($pctStr)"

            rows.add(
                ReportRow(
                    cells = listOf(
                        b.name,
                        "${FormatUtils.PERIOD_LABEL[b.period] ?: b.period} · ${b.categoryName ?: "All"}",
                        fmtMoney(bPlanP),
                        fmtMoney(bSpentP),
                        statusStr
                    ),
                    isHighlight = isOver,
                    isSectionHeader = b.items.isNotEmpty()
                )
            )
            for (item in b.items) {
                val iPlanP = toPaise(item.planned)
                val iActP = toPaise(item.actual)
                val iRemP = iPlanP - iActP
                val itemOver = iActP > iPlanP && iPlanP > 0L
                val iPctStr = fmtBpPct(MemberExpenseReportEngine.shareBasisPoints(iActP, iPlanP))
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  ↳ ${item.label}",
                            "Sub-category bucket",
                            fmtMoney(iPlanP),
                            fmtMoney(iActP),
                            if (itemOver) "Over by ${fmtMoney(-iRemP)}" else "${fmtMoney(iRemP)} ($iPctStr)"
                        ),
                        isHighlight = itemOver
                    )
                )
            }
        }

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL (${FormatUtils.bn(state.budgets.size)} plans)",
                        "All active budgets",
                        fmtMoney(plannedPaise),
                        fmtMoney(spentPaise),
                        if (remPaise >= 0L) "${fmtMoney(remPaise)} left" else "Over ${fmtMoney(-remPaise)}"
                    ),
                    isTotalsRow = true,
                    isHighlight = remPaise < 0L
                )
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(state.budgets.size)} Budget Plan(s)",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "PLANNED BUDGET",
                    value = fmtMoney(plannedPaise),
                    subtitle = "Across ${FormatUtils.bn(state.budgets.size)} active plan(s)",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "ACTUAL SPENT",
                    value = fmtMoney(spentPaise),
                    subtitle = "$overallUsage of planned total",
                    tone = if (spentPaise > plannedPaise && plannedPaise > 0L) ReportKpiTone.BAD else ReportKpiTone.WARN
                ),
                ReportKpiCard(
                    title = "REMAINING BUDGET",
                    value = fmtMoney(remPaise, sign = true),
                    subtitle = if (remPaise >= 0L) "Headroom left to spend" else "Exceeded total budget",
                    tone = if (remPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "OVER-LIMIT PLANS",
                    value = FormatUtils.bn(overCount),
                    subtitle = if (overCount > 0) "Need immediate review" else "All plans within limit",
                    tone = if (overCount > 0) ReportKpiTone.BAD else ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Budget / Bucket", "Period & Category", "Planned", "Actual Spent", "Remaining / Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 12. DEBTS & DUES REPORT
    // ------------------------------------------------------------------------
    private fun buildDebtsDuesReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState
    ): GeneratedReportData {
        val recRemPaise = state.debts.filter { it.kind == "receivable" }.sumOf { toPaise(it.remaining) }
        val payRemPaise = state.debts.filter { it.kind == "payable" }.sumOf { toPaise(it.remaining) }
        val overdueDebts = state.debts.filter { it.isOverdue }
        val overdueRemPaise = overdueDebts.sumOf { toPaise(it.remaining) }
        val openRecCount = state.debts.count { it.kind == "receivable" && toPaise(it.remaining) > 0L }
        val openPayCount = state.debts.count { it.kind == "payable" && toPaise(it.remaining) > 0L }

        val rows = state.debts.map { d ->
            val amtP = toPaise(d.amount)
            val paidP = toPaise(d.paid)
            val remP = toPaise(d.remaining)
            val statusText = when {
                remP <= 0L -> "Settled"
                d.isOverdue -> "Overdue (${FormatUtils.relativeDay(d.dueDate)})"
                else -> d.dueDate?.let { FormatUtils.relativeDay(it) } ?: "Open"
            }
            ReportRow(
                cells = listOf(
                    d.partyName + (d.phone?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                    "${FormatUtils.DEBT_KIND_LABEL[d.kind] ?: d.kind} · ${d.dueDate?.let { FormatUtils.formatDate(it) } ?: "No due date"}",
                    "${fmtMoney(paidP)} / ${fmtMoney(amtP)}",
                    fmtMoney(remP),
                    statusText
                ),
                isHighlight = d.isOverdue
            )
        }.toMutableList()

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL (${FormatUtils.bn(state.debts.size)} records)",
                        "Rec ${fmtMoney(recRemPaise)} · Pay ${fmtMoney(payRemPaise)}",
                        "Paid ${fmtMoney(state.debts.sumOf { toPaise(it.paid) })}",
                        fmtMoney(recRemPaise - payRemPaise, sign = true),
                        "${FormatUtils.bn(overdueDebts.size)} overdue"
                    ),
                    isTotalsRow = true
                )
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(state.debts.size)} Debt / Due Record(s)",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL RECEIVABLE",
                    value = fmtMoney(recRemPaise),
                    subtitle = "${FormatUtils.bn(openRecCount)} open receivable(s)",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL PAYABLE",
                    value = fmtMoney(payRemPaise),
                    subtitle = "${FormatUtils.bn(openPayCount)} open payable(s)",
                    tone = ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "NET DEBT POSITION",
                    value = fmtMoney(recRemPaise - payRemPaise, sign = true),
                    subtitle = "Receivable minus payable",
                    tone = if (recRemPaise >= payRemPaise) ReportKpiTone.BRAND else ReportKpiTone.BAD
                ),
                ReportKpiCard(
                    title = "OVERDUE DUES",
                    value = fmtMoney(overdueRemPaise),
                    subtitle = "${FormatUtils.bn(overdueDebts.size)} overdue record(s)",
                    tone = if (overdueDebts.isNotEmpty()) ReportKpiTone.BAD else ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Party", "Type & Due Date", "Paid / Total", "Remaining", "Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 13. RECURRING BILLS & EMIS REPORT
    // ------------------------------------------------------------------------
    private fun buildRecurringBillsReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState
    ): GeneratedReportData {
        val active = state.recurringPayments.filter { it.isActive }
        val activeTotalPaise = active.sumOf { toPaise(it.amount) }
        val overdueList = active.filter { it.overdue }
        val overduePaise = overdueList.sumOf { toPaise(it.amount) }
        val pausedCount = state.recurringPayments.count { !it.isActive }

        val rows = state.recurringPayments.map { p ->
            val inst = p.totalInstallments?.let { " (${p.paidInstallments}/$it)" } ?: ""
            val statusStr = when {
                !p.isActive -> "Paused / Done"
                p.overdue -> "Overdue"
                p.dueToday -> "Due Today"
                else -> "Active"
            }
            ReportRow(
                cells = listOf(
                    "${p.name}$inst",
                    "${FormatUtils.recurringKindLabel(p.kind)} · ${FormatUtils.RECURRING_FREQ_LABEL[p.frequency] ?: p.frequency}",
                    FormatUtils.formatDate(p.nextDueDate),
                    fmtMoney(toPaise(p.amount)),
                    statusStr
                ),
                isHighlight = p.isActive && (p.overdue || p.dueToday)
            )
        }.toMutableList()

        if (rows.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TOTAL ACTIVE",
                        "${FormatUtils.bn(active.size)} active / ${FormatUtils.bn(pausedCount)} paused",
                        "Per cycle total",
                        fmtMoney(activeTotalPaise),
                        "${FormatUtils.bn(overdueList.size)} overdue"
                    ),
                    isTotalsRow = true
                )
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(active.size)} Active Schedule(s)",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "ACTIVE SCHEDULES",
                    value = FormatUtils.bn(active.size),
                    subtitle = "${FormatUtils.bn(state.recurringPayments.size)} total bills & EMIs",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "AMOUNT PER CYCLE",
                    value = fmtMoney(activeTotalPaise),
                    subtitle = "Combined active schedules",
                    tone = ReportKpiTone.WARN
                ),
                ReportKpiCard(
                    title = "OVERDUE BILLS",
                    value = fmtMoney(overduePaise),
                    subtitle = "${FormatUtils.bn(overdueList.size)} past due schedule(s)",
                    tone = if (overdueList.isNotEmpty()) ReportKpiTone.BAD else ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "PAUSED / FINISHED",
                    value = FormatUtils.bn(pausedCount),
                    subtitle = "Inactive recurring items",
                    tone = ReportKpiTone.NEUTRAL
                )
            ),
            headers = listOf("Schedule Name", "Type & Frequency", "Next Due Date", "Amount / Cycle", "Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 14. CHECKLISTS & TASKS REPORT
    // ------------------------------------------------------------------------
    private fun buildChecklistsTasksReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState
    ): GeneratedReportData {
        val totalEstPaise = state.checklists.filter { it.trackCost }.sumOf { toPaise(it.totalEstimatedCost) }
        val checkedEstPaise = state.checklists.filter { it.trackCost }.sumOf { toPaise(it.checkedCost) }
        val totalItems = state.checklists.sumOf { it.totalCount }
        val checkedItems = state.checklists.sumOf { it.checkedCount }
        val openTasks = state.todos.count { !it.isDone }
        val doneTasks = state.todos.count { it.isDone }
        val urgentTasks = state.todos.count { !it.isDone && (it.priority == "urgent" || it.priority == "high") }

        val rows = mutableListOf<ReportRow>()

        if (state.checklists.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "CHECKLISTS (${FormatUtils.bn(state.checklists.size)})",
                        "Category",
                        "Items Done",
                        "Est. Cost",
                        "Progress"
                    ),
                    isSectionHeader = true
                )
            )
            for (cl in state.checklists) {
                val pctStr = fmtBpPct(
                    MemberExpenseReportEngine.shareBasisPoints(cl.checkedCount.toLong(), cl.totalCount.toLong()),
                    showOneDecimal = false
                )
                rows.add(
                    ReportRow(
                        cells = listOf(
                            cl.title,
                            cl.category,
                            "${FormatUtils.bn(cl.checkedCount)} / ${FormatUtils.bn(cl.totalCount)}",
                            if (cl.trackCost) fmtMoney(toPaise(cl.totalEstimatedCost)) else "—",
                            "$pctStr done"
                        )
                    )
                )
            }
        }

        if (state.todos.isNotEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf(
                        "TASKS (${FormatUtils.bn(state.todos.size)})",
                        "Priority",
                        "Due Date",
                        "Est. Cost",
                        "Status"
                    ),
                    isSectionHeader = true
                )
            )
            for (td in state.todos) {
                val prio = FormatUtils.PRIORITY_LABEL[td.priority] ?: td.priority
                val isHighOpen = !td.isDone && (td.priority == "urgent" || td.priority == "high")
                rows.add(
                    ReportRow(
                        cells = listOf(
                            td.title,
                            prio,
                            td.dueAt?.take(10)?.let { FormatUtils.formatDate(it) } ?: "No due date",
                            "—",
                            if (td.isDone) "Completed" else "Open"
                        ),
                        isHighlight = isHighOpen
                    )
                )
            }
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "${FormatUtils.bn(state.checklists.size)} Lists · ${FormatUtils.bn(state.todos.size)} Tasks",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "ACTIVE CHECKLISTS",
                    value = FormatUtils.bn(state.checklists.size),
                    subtitle = "${FormatUtils.bn(checkedItems)}/${FormatUtils.bn(totalItems)} items checked",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "ESTIMATED COST",
                    value = fmtMoney(totalEstPaise),
                    subtitle = "Checked items: ${fmtMoney(checkedEstPaise)}",
                    tone = ReportKpiTone.WARN
                ),
                ReportKpiCard(
                    title = "OPEN TASKS",
                    value = FormatUtils.bn(openTasks),
                    subtitle = "${FormatUtils.bn(urgentTasks)} high / urgent priority",
                    tone = if (urgentTasks > 0) ReportKpiTone.BAD else ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = "COMPLETED TASKS",
                    value = FormatUtils.bn(doneTasks),
                    subtitle = "Out of ${FormatUtils.bn(state.todos.size)} total task(s)",
                    tone = ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Checklist / Task", "Category / Priority", "Progress / Due", "Est. Cost", "Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 15. CREDIT CARD & FEES REPORT
    // ------------------------------------------------------------------------
    private fun buildCreditCardFeesReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        filteredTxs: List<TxRow>
    ): GeneratedReportData {
        val cards = state.accounts.filter { it.isCreditCard }
        val totalLimitPaise = cards.sumOf { it.creditLimitPaise }
        val totalDuePaise = cards.sumOf { it.currentDuePaise }
        val totalAvailPaise = cards.sumOf { it.availableLimitPaise }

        val billPayments = filteredTxs.filter {
            it.type == "transfer" && it.entity.feeKind == "card_bill_payment"
        }
        val selfFeeTxs = filteredTxs.filter {
            it.type == "expense" && (it.entity.feeKind == "card_fee" || it.entity.feeKind == "processing_fee")
        }
        val recoverableFeeDebts = state.debts.filter {
            it.kind == "receivable" && (it.reason?.contains("Processing fee", ignoreCase = true) == true ||
                it.reason?.contains("Convenience fee", ignoreCase = true) == true)
        }
        val totalSelfFeesPaise = selfFeeTxs.sumOf { toPaise(it.amount) }
        val totalRecoverableFeesPaise = recoverableFeeDebts.sumOf { toPaise(it.amount) }
        val totalFeesPaise = totalSelfFeesPaise + totalRecoverableFeesPaise
        val totalBillsPaidPaise = billPayments.sumOf { toPaise(it.amount) }

        val rows = mutableListOf<ReportRow>()
        if (cards.isNotEmpty()) {
            rows += ReportRow(
                listOf("CREDIT CARDS SUMMARY (${cards.size})", "", "", "", ""),
                isSectionHeader = true
            )
            cards.forEach { card ->
                val cycleInfo = buildString {
                    card.statementDate?.let { append("Stmt: ${it}th") }
                    if (card.statementDate != null && card.dueDate != null) append(" / ")
                    card.dueDate?.let { append("Due: ${it}th") }
                    if (isEmpty()) append("—")
                }
                rows += ReportRow(
                    listOf(
                        card.name,
                        fmtMoney(card.creditLimitPaise),
                        fmtMoney(card.currentDuePaise),
                        fmtMoney(card.availableLimitPaise),
                        cycleInfo
                    ),
                    isHighlight = card.currentDuePaise > 0L
                )
            }
            rows += ReportRow(
                listOf(
                    "Cards Total",
                    fmtMoney(totalLimitPaise),
                    fmtMoney(totalDuePaise),
                    fmtMoney(totalAvailPaise),
                    ""
                ),
                isTotalsRow = true
            )
        } else {
            rows += ReportRow(listOf("No credit card accounts found", "—", "—", "—", "Add Type = Card"))
        }

        if (billPayments.isNotEmpty()) {
            rows += ReportRow(
                listOf("CARD BILL PAYMENTS (TRANSFERS, NOT EXPENSE)", "", "", "", ""),
                isSectionHeader = true
            )
            billPayments.sortedByDescending { it.date }.forEach { tx ->
                rows += ReportRow(
                    listOf(
                        "${FormatUtils.shortDate(tx.date)} · ${tx.toAccountName ?: "Card"}",
                        tx.accountName ?: "Bank",
                        "Transfer",
                        fmtMoney(toPaise(tx.amount)),
                        tx.note?.take(22) ?: "Bill Payment"
                    )
                )
            }
            rows += ReportRow(
                listOf("Total Bill Payments", "", "", fmtMoney(totalBillsPaidPaise), "${billPayments.size} txns"),
                isTotalsRow = true
            )
        }

        if (selfFeeTxs.isNotEmpty() || recoverableFeeDebts.isNotEmpty()) {
            rows += ReportRow(
                listOf("PROCESSING & CONVENIENCE FEES", "", "", "", ""),
                isSectionHeader = true
            )
            selfFeeTxs.sortedByDescending { it.date }.forEach { tx ->
                rows += ReportRow(
                    listOf(
                        "${FormatUtils.shortDate(tx.date)} · ${tx.accountName ?: "Card"}",
                        tx.categoryName ?: "Bank Charges",
                        "My Expense",
                        fmtMoney(toPaise(tx.amount)),
                        tx.note?.take(22) ?: "Fee"
                    )
                )
            }
            recoverableFeeDebts.forEach { d ->
                rows += ReportRow(
                    listOf(
                        d.partyName,
                        d.accountName ?: "Card",
                        "Recoverable",
                        fmtMoney(toPaise(d.amount)),
                        if (d.remaining < 0.5) "Collected" else "Due ${fmtMoney(toPaise(d.remaining))}"
                    )
                )
            }
            rows += ReportRow(
                listOf(
                    "Total Fees",
                    "Self ${fmtMoney(totalSelfFeesPaise)}",
                    "Rec. ${fmtMoney(totalRecoverableFeesPaise)}",
                    fmtMoney(totalFeesPaise),
                    ""
                ),
                isTotalsRow = true
            )
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "Credit Cards, Bill Transfers & Fees",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "CREDIT LIMIT",
                    value = fmtMoney(totalLimitPaise),
                    subtitle = "${FormatUtils.bn(cards.size)} active card(s)",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "CURRENT DUE",
                    value = fmtMoney(totalDuePaise),
                    subtitle = "Bills paid: ${fmtMoney(totalBillsPaidPaise)}",
                    tone = if (totalDuePaise > 0L) ReportKpiTone.BAD else ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "AVAILABLE LIMIT",
                    value = fmtMoney(totalAvailPaise),
                    subtitle = "Limit minus current due",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "TOTAL FEES",
                    value = fmtMoney(totalFeesPaise),
                    subtitle = "Exp ${fmtMoney(totalSelfFeesPaise)} · Rec ${fmtMoney(totalRecoverableFeesPaise)}",
                    tone = if (totalFeesPaise > 0L) ReportKpiTone.WARN else ReportKpiTone.NEUTRAL
                )
            ),
            headers = listOf("Card / Date / Party", "Limit / Source", "Due / Type", "Avail / Amount", "Cycle / Status"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 16. LOAN & INTEREST LEDGER REPORT
    // ------------------------------------------------------------------------
    private fun buildLoanInterestLedgerReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String
    ): GeneratedReportData {
        val loans = state.debts.filter {
            it.hasInterest || it.interestPaidPaise > 0L || it.lateFeePaidPaise > 0L || it.kind == "payable"
        }
        val totalPrincipalPaise = loans.sumOf { toPaise(it.amount) }
        val totalPrincipalPaidPaise = loans.sumOf { it.principalPaidPaise }
        val totalInterestPaidPaise = loans.sumOf { it.interestPaidPaise }
        val totalLateFeePaise = loans.sumOf { it.lateFeePaidPaise }
        val totalRemainingPaise = loans.sumOf { toPaise(it.remaining) }

        val rows = mutableListOf<ReportRow>()
        if (loans.isEmpty()) {
            rows += ReportRow(listOf("No loans recorded yet", "—", "—", "—", "Add in Debts"))
        } else {
            rows += ReportRow(
                listOf("LOAN SUMMARY (${loans.size})", "", "", "", ""),
                isSectionHeader = true
            )
            loans.forEach { d ->
                val rateLabel = if (d.hasInterest && d.interestRate > 0.0) {
                    val rStr = if (d.interestRate % 1.0 == 0.0) d.interestRate.toLong().toString() else d.interestRate.toString()
                    "$rStr%${if (d.ratePeriod == "monthly") "/mo" else " p.a."} ${if (d.interestMethod == "flat") "Flat" else "Red."}"
                } else {
                    d.lenderType ?: if (d.kind == "payable") "Payable" else "Receivable"
                }
                rows += ReportRow(
                    listOf(
                        "${d.partyName} ($rateLabel)",
                        fmtMoney(toPaise(d.amount)),
                        fmtMoney(d.principalPaidPaise),
                        fmtMoney(d.interestPaidPaise + d.lateFeePaidPaise),
                        fmtMoney(toPaise(d.remaining))
                    ),
                    isHighlight = d.isOverdue
                )
            }
            rows += ReportRow(
                listOf(
                    "Loans Total",
                    fmtMoney(totalPrincipalPaise),
                    fmtMoney(totalPrincipalPaidPaise),
                    fmtMoney(totalInterestPaidPaise + totalLateFeePaise),
                    fmtMoney(totalRemainingPaise)
                ),
                isTotalsRow = true
            )

            val allPayments = loans.flatMap { d ->
                d.payments
                    .filter { inDateRange(it.date, fromDate, toDate) }
                    .map { p -> d to p }
            }.sortedByDescending { it.second.date }

            if (allPayments.isNotEmpty()) {
                rows += ReportRow(
                    listOf("DATE-WISE INSTALLMENT LEDGER (${allPayments.size})", "", "", "", ""),
                    isSectionHeader = true
                )
                allPayments.forEach { (d, p) ->
                    val intAndFeePaise = p.interestPaidPaise + p.lateFeePaidPaise
                    val statusTag = if (p.paidOnBehalfOfBorrower) "On Behalf (Exp ₹0)" else FormatUtils.METHOD_LABEL[p.method] ?: p.method
                    rows += ReportRow(
                        listOf(
                            "${FormatUtils.shortDate(p.date)} · ${d.partyName}",
                            fmtMoney(p.principalPaidPaise),
                            fmtMoney(intAndFeePaise),
                            fmtMoney(p.totalCashOutPaise),
                            statusTag
                        )
                    )
                }
            }
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "Principal vs. Interest & Late Fee Ledger",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "TOTAL PRINCIPAL",
                    value = fmtMoney(totalPrincipalPaise),
                    subtitle = "${FormatUtils.bn(loans.size)} loan account(s)",
                    tone = ReportKpiTone.BRAND
                ),
                ReportKpiCard(
                    title = "PRINCIPAL PAID",
                    value = fmtMoney(totalPrincipalPaidPaise),
                    subtitle = "Reduces loan balance",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "INTEREST + FEES",
                    value = fmtMoney(totalInterestPaidPaise + totalLateFeePaise),
                    subtitle = "Int ${fmtMoney(totalInterestPaidPaise)} · Fee ${fmtMoney(totalLateFeePaise)}",
                    tone = if (totalInterestPaidPaise + totalLateFeePaise > 0L) ReportKpiTone.WARN else ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = "REMAINING PRINCIPAL",
                    value = fmtMoney(totalRemainingPaise),
                    subtitle = "Open balance across loans",
                    tone = if (totalRemainingPaise > 0L) ReportKpiTone.BAD else ReportKpiTone.GOOD
                )
            ),
            headers = listOf("Loan / Date", "Principal", "Paid / Int.", "Int+Fee / Total", "Remaining / Mode"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // 17. MEDIATOR / BACK-TO-BACK LOAN REPORT
    // ------------------------------------------------------------------------
    private fun buildMediatorLoansReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        state: AppUiState,
        fromDate: String,
        toDate: String
    ): GeneratedReportData {
        val mediatorDebts = state.debts.filter { it.isMediatorLoan || it.linkedDebtId != null }
        val payables = mediatorDebts.filter { it.kind == "payable" }
        val receivables = mediatorDebts.filter { it.kind == "receivable" }

        val lenderLeftPaise = payables.sumOf { toPaise(it.remaining) }
        val borrowerLeftPaise = receivables.sumOf { toPaise(it.remaining) }
        val outOfPocketPaise = payables.sumOf { it.outOfPocketOnBehalfPaise }
        val extraChargesPaise = payables.sumOf {
            it.payments.filter { p -> p.paidOnBehalfOfBorrower }.sumOf { p -> p.interestPaidPaise + p.lateFeePaidPaise }
        }

        val rows = mutableListOf<ReportRow>()
        val handledRecIds = mutableSetOf<Int>()

        if (mediatorDebts.isEmpty()) {
            rows += ReportRow(listOf("No mediator / pass-through loans", "—", "—", "—", "Toggle in Debts"))
        } else {
            rows += ReportRow(
                listOf("BACK-TO-BACK PAIRED LOANS", "", "", "", ""),
                isSectionHeader = true
            )
            payables.forEach { pay ->
                val rec = receivables.find { it.id == pay.linkedDebtId || it.linkedDebtId == pay.id }
                if (rec != null) handledRecIds += rec.id
                val recPaidPaise = rec?.principalPaidPaise ?: 0L
                val recLeftPaise = rec?.let { toPaise(it.remaining) } ?: 0L
                rows += ReportRow(
                    listOf(
                        "${pay.partyName} ↔ ${rec?.partyName ?: pay.borrowerName ?: "Borrower"}",
                        "Owed ${fmtMoney(toPaise(pay.remaining))}",
                        "Paid by B. ${fmtMoney(recPaidPaise)}",
                        "My Pocket ${fmtMoney(pay.outOfPocketOnBehalfPaise)}",
                        "Rec. ${fmtMoney(recLeftPaise)}"
                    ),
                    isHighlight = pay.outOfPocketOnBehalfPaise > 0L
                )
            }
            receivables.filter { it.id !in handledRecIds }.forEach { rec ->
                rows += ReportRow(
                    listOf(
                        rec.partyName,
                        "Unlinked Rec.",
                        "Paid ${fmtMoney(rec.principalPaidPaise)}",
                        "Charges ${fmtMoney(rec.extraRecoverableChargesPaise)}",
                        "Rec. ${fmtMoney(toPaise(rec.remaining))}"
                    )
                )
            }
            rows += ReportRow(
                listOf(
                    "Mediator Totals",
                    fmtMoney(lenderLeftPaise),
                    fmtMoney(receivables.sumOf { it.principalPaidPaise }),
                    fmtMoney(outOfPocketPaise),
                    fmtMoney(borrowerLeftPaise)
                ),
                isTotalsRow = true
            )

            val onBehalfPayments = payables.flatMap { pay ->
                pay.payments
                    .filter { it.paidOnBehalfOfBorrower && inDateRange(it.date, fromDate, toDate) }
                    .map { p -> pay to p }
            }.sortedByDescending { it.second.date }

            if (onBehalfPayments.isNotEmpty()) {
                rows += ReportRow(
                    listOf("OUT-OF-POCKET ON-BEHALF PAYMENTS (EXPENSE = ₹0)", "", "", "", ""),
                    isSectionHeader = true
                )
                onBehalfPayments.forEach { (pay, p) ->
                    rows += ReportRow(
                        listOf(
                            "${FormatUtils.shortDate(p.date)} · ${pay.partyName}",
                            "P: ${fmtMoney(p.principalPaidPaise)}",
                            "Int: ${fmtMoney(p.interestPaidPaise)}",
                            "Fee: ${fmtMoney(p.lateFeePaidPaise)}",
                            "Total ${fmtMoney(p.totalCashOutPaise)}"
                        )
                    )
                }
            }
        }

        return GeneratedReportData(
            module = module,
            displayTitle = displayTitle,
            displaySubtitle = displaySubtitle,
            workspaceLabel = workspaceLabel,
            periodLabel = periodLabel,
            filterSummary = "Mediator / Pass-Through Loan Pairing",
            generatedDate = generatedDate,
            kpiCards = listOf(
                ReportKpiCard(
                    title = "LENDER PAYABLE LEFT",
                    value = fmtMoney(lenderLeftPaise),
                    subtitle = "${FormatUtils.bn(payables.size)} lender loan(s)",
                    tone = if (lenderLeftPaise > 0L) ReportKpiTone.BAD else ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "BORROWER RECEIVABLE",
                    value = fmtMoney(borrowerLeftPaise),
                    subtitle = "Includes recoverable charges",
                    tone = ReportKpiTone.GOOD
                ),
                ReportKpiCard(
                    title = "PAID OUT-OF-POCKET",
                    value = fmtMoney(outOfPocketPaise),
                    subtitle = "Expense logged = ₹0",
                    tone = if (outOfPocketPaise > 0L) ReportKpiTone.WARN else ReportKpiTone.NEUTRAL
                ),
                ReportKpiCard(
                    title = "RECOVERABLE INT / FEE",
                    value = fmtMoney(extraChargesPaise),
                    subtitle = "Added to borrower balance",
                    tone = ReportKpiTone.BRAND
                )
            ),
            headers = listOf("Lender ↔ Borrower", "Lender Left", "Borrower Paid", "Out-of-Pocket", "Total Recoverable"),
            rows = rows
        )
    }

    // ------------------------------------------------------------------------
    // CSV EXPORT (ALL ROWS, UTF-8 BOM)
    // ------------------------------------------------------------------------
    fun exportReportCsv(report: GeneratedReportData): String {
        fun cell(s: String): String =
            if (s.contains(",") || s.contains("\"") || s.contains("\n")) "\"${s.replace("\"", "\"\"")}\"" else s

        val sb = StringBuilder("\uFEFF")
        sb.appendLine(cell(report.displayTitle))
        sb.appendLine("Workspace,${cell(report.workspaceLabel)}")
        sb.appendLine("Period,${cell(report.periodLabel)}")
        sb.appendLine("Filter,${cell(report.filterSummary)}")
        sb.appendLine("Generated,${cell(report.generatedDate)}")
        sb.appendLine()
        sb.appendLine("Summary Metric,Value,Context")
        report.kpiCards.forEach { card ->
            sb.appendLine("${cell(card.title)},${cell(card.value)},${cell(card.subtitle)}")
        }
        sb.appendLine()
        sb.appendLine(report.headers.joinToString(",") { cell(it) })
        val colCount = report.headers.size
        report.rows.forEach { r ->
            val padded = List(colCount) { idx -> r.cells.getOrElse(idx) { "" } }
            sb.appendLine(padded.joinToString(",") { cell(it) })
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------------
    // A4 PDF GENERATOR (4 & 5 COLUMN DYNAMIC LAYOUT + LABELED KPI CARDS)
    // ------------------------------------------------------------------------
    fun generatePdfFile(context: Context, report: GeneratedReportData): File {
        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width in points
        val pageHeight = 842 // A4 height in points
        val marginX = 32f
        val contentWidth = pageWidth - (marginX * 2f) // 531pt

        val bannerBgPaint = Paint().apply { color = Color.rgb(11, 46, 36) } // #0B2E24
        val bannerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bannerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(163, 232, 200)
            textSize = 9f
        }
        val cardBgPaint = Paint().apply { color = Color.rgb(236, 247, 242) }
        val cardBorderPaint = Paint().apply {
            color = Color.rgb(192, 224, 210)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val metricLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 107, 84)
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metricValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 28, 24)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metricSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 114, 105)
            textSize = 7.5f
        }
        val headerBgPaint = Paint().apply { color = Color.rgb(226, 242, 235) }
        val sectionBgPaint = Paint().apply { color = Color.rgb(240, 248, 244) }
        val totalsBgPaint = Paint().apply { color = Color.rgb(230, 245, 238) }
        val zebraBgPaint = Paint().apply { color = Color.rgb(249, 251, 250) }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 88, 68)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 34, 29)
            textSize = 8.2f
        }
        val boldRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 72, 56)
            textSize = 8.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val highlightTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(204, 58, 46)
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(218, 228, 223)
            strokeWidth = 0.6f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(110, 130, 122)
            textSize = 7.5f
        }

        val colCount = report.headers.size.coerceIn(4, 5)
        val colWeights = if (colCount == 5) {
            floatArrayOf(0.18f, 0.30f, 0.18f, 0.17f, 0.17f)
        } else {
            floatArrayOf(0.24f, 0.32f, 0.24f, 0.20f)
        }
        val colWidths = FloatArray(colCount) { i -> contentWidth * colWeights[i] }
        val colXs = FloatArray(colCount).apply {
            var cursor = marginX
            for (i in 0 until colCount) {
                this[i] = cursor
                cursor += colWidths[i]
            }
        }

        fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
            if (paint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            val avail = (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(8f)
            var end = text.length
            while (end > 1 && paint.measureText(text, 0, end) > avail) {
                end--
            }
            return text.substring(0, end) + ellipsis
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdf.startPage(pageInfo)
        var canvas: Canvas = page.canvas

        // Top Banner
        canvas.drawRect(marginX, 24f, pageWidth - marginX, 78f, bannerBgPaint)
        canvas.drawText(
            ellipsizeToWidth("Pocket Manager — ${report.displayTitle}", bannerTitlePaint, contentWidth - 20f),
            marginX + 10f,
            45f,
            bannerTitlePaint
        )
        canvas.drawText(
            ellipsizeToWidth(
                "${report.workspaceLabel}  •  ${report.periodLabel}  •  Filter: ${report.filterSummary}  •  ${report.generatedDate}",
                bannerSubPaint,
                contentWidth - 20f
            ),
            marginX + 10f,
            64f,
            bannerSubPaint
        )

        // 4 Labeled KPI Summary Cards
        var y = 88f
        val gap = 6f
        val cardWidth = (contentWidth - gap * 3f) / 4f
        val cardHeight = 48f
        val toneBarPaint = Paint()
        report.kpiCards.take(4).forEachIndexed { idx, card ->
            val left = marginX + idx * (cardWidth + gap)
            val right = left + cardWidth
            val toneColor = when (card.tone) {
                ReportKpiTone.GOOD -> Color.rgb(11, 122, 89)
                ReportKpiTone.BAD -> Color.rgb(196, 54, 42)
                ReportKpiTone.WARN -> Color.rgb(184, 115, 11)
                ReportKpiTone.BRAND -> Color.rgb(11, 88, 68)
                ReportKpiTone.NEUTRAL -> Color.rgb(44, 62, 56)
            }
            toneBarPaint.color = toneColor
            metricValuePaint.color = toneColor
            canvas.drawRect(left, y, right, y + cardHeight, cardBgPaint)
            canvas.drawRect(left, y, right, y + 2.5f, toneBarPaint)
            canvas.drawRect(left, y, right, y + cardHeight, cardBorderPaint)
            canvas.drawText(
                ellipsizeToWidth(card.title.uppercase(), metricLabelPaint, cardWidth - 10f),
                left + 6f,
                y + 14f,
                metricLabelPaint
            )
            canvas.drawText(
                ellipsizeToWidth(card.value, metricValuePaint, cardWidth - 10f),
                left + 6f,
                y + 30f,
                metricValuePaint
            )
            canvas.drawText(
                ellipsizeToWidth(card.subtitle, metricSubPaint, cardWidth - 10f),
                left + 6f,
                y + 42f,
                metricSubPaint
            )
        }
        y += cardHeight + 14f

        fun drawTableHeader(c: Canvas, topY: Float): Float {
            c.drawRect(marginX, topY, pageWidth - marginX, topY + 21f, headerBgPaint)
            for (i in 0 until colCount) {
                val text = report.headers.getOrElse(i) { "" }.uppercase()
                c.drawText(
                    ellipsizeToWidth(text, headerTextPaint, colWidths[i] - 8f),
                    colXs[i] + 4f,
                    topY + 14f,
                    headerTextPaint
                )
            }
            return topY + 24f
        }

        fun drawFooter(c: Canvas, pg: Int) {
            c.drawLine(marginX, pageHeight - 32f, pageWidth - marginX, pageHeight - 32f, linePaint)
            c.drawText("Pocket Manager • ${report.displayTitle} • ${report.workspaceLabel}", marginX, pageHeight - 19f, footerPaint)
            val pgText = "Page $pg"
            c.drawText(pgText, pageWidth - marginX - footerPaint.measureText(pgText), pageHeight - 19f, footerPaint)
        }

        y = drawTableHeader(canvas, y)

        report.rows.forEachIndexed { rIdx, row ->
            val rowHeight = if (row.isSectionHeader || row.isTotalsRow) 19f else 17f
            if (y + rowHeight > pageHeight - 44f) {
                drawFooter(canvas, pageNumber)
                pdf.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = 32f
                y = drawTableHeader(canvas, y)
            }

            when {
                row.isTotalsRow -> canvas.drawRect(marginX, y - 2f, pageWidth - marginX, y + rowHeight - 2f, totalsBgPaint)
                row.isSectionHeader -> canvas.drawRect(marginX, y - 2f, pageWidth - marginX, y + rowHeight - 2f, sectionBgPaint)
                rIdx % 2 == 1 -> canvas.drawRect(marginX, y - 2f, pageWidth - marginX, y + rowHeight - 2f, zebraBgPaint)
            }

            for (i in 0 until colCount) {
                val cellText = row.cells.getOrElse(i) { "" }
                val paint = when {
                    row.isHighlight && i >= colCount - 2 -> highlightTextPaint
                    row.isSectionHeader || row.isTotalsRow || i == 0 -> boldRowPaint
                    else -> rowTextPaint
                }
                canvas.drawText(
                    ellipsizeToWidth(cellText, paint, colWidths[i] - 8f),
                    colXs[i] + 4f,
                    y + 11f,
                    paint
                )
            }

            y += rowHeight
            canvas.drawLine(marginX, y - 2f, pageWidth - marginX, y - 2f, linePaint)
        }

        drawFooter(canvas, pageNumber)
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
        val pdfFile = try {
            generatePdfFile(context, report)
        } catch (_: Exception) {
            return
        }

        val defaultAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()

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
            defaultAttrs
        )
    }
}
