package com.example.domain

import com.example.viewmodel.ClientProjectsSnapshot

/**
 * Modular report builder for the "Client & Project Ledger" module in Reports & PDF.
 * Produces standard GeneratedReportData so Save PDF, Print PDF, Export CSV, and on-screen
 * KPI + table rendering work seamlessly without bloating ReportPdfGenerator.kt.
 */
object ClientProjectReportBuilder {

    fun buildReport(
        module: ReportModule,
        displayTitle: String,
        displaySubtitle: String,
        workspaceLabel: String,
        periodLabel: String,
        generatedDate: String,
        snapshot: ClientProjectsSnapshot,
        filterClientId: Int? = null
    ): GeneratedReportData {
        val summaries = snapshot.projectSummaries.filter { s ->
            filterClientId == null || s.project.clientId == filterClientId
        }
        val filterSummary = filterClientId?.let { cid ->
            snapshot.clients.find { it.id == cid }?.let { "Client: ${it.name}" } ?: "Filtered Client"
        } ?: "All Clients (${FormatUtils.bn(snapshot.clients.size)})"

        val totalContractPaise = summaries.sumOf { it.project.contractValuePaise }
        val totalReceivedPaise = summaries.sumOf { it.totalReceivedPaise }
        val totalRecoverablePaise = summaries.sumOf { it.recoverableTotalPaise }
        val totalOverheadPaise = summaries.sumOf { it.overheadTotalPaise }
        val totalRemainingPaise = summaries.sumOf { it.remainingReceivablePaise }
        val totalNetProfitPaise = summaries.sumOf { it.netProfitPaise }

        val kpiCards = listOf(
            ReportKpiCard(
                title = "Contract Value",
                value = ClientProjectEngine.formatPaise(totalContractPaise),
                subtitle = "${FormatUtils.bn(summaries.size)} projects",
                tone = ReportKpiTone.BRAND
            ),
            ReportKpiCard(
                title = "Total Received",
                value = ClientProjectEngine.formatPaise(totalReceivedPaise),
                subtitle = "Recov. ${ClientProjectEngine.formatPaise(totalRecoverablePaise)}",
                tone = ReportKpiTone.GOOD
            ),
            ReportKpiCard(
                title = "Remaining Due",
                value = ClientProjectEngine.formatPaise(totalRemainingPaise),
                subtitle = "Contract + Recoverable − Recd",
                tone = if (totalRemainingPaise > 0L) ReportKpiTone.WARN else ReportKpiTone.GOOD
            ),
            ReportKpiCard(
                title = "Net Profit",
                value = ClientProjectEngine.formatPaise(totalNetProfitPaise, signed = true),
                subtitle = "Overhead ${ClientProjectEngine.formatPaise(totalOverheadPaise)}",
                tone = if (totalNetProfitPaise >= 0L) ReportKpiTone.GOOD else ReportKpiTone.BAD
            )
        )

        val headers = listOf("Project / Partner", "Client / Role", "Contract / OOP", "Received / Share", "Due / Net Payout")
        val rows = mutableListOf<ReportRow>()

        if (summaries.isEmpty()) {
            rows.add(
                ReportRow(
                    cells = listOf("No client projects yet", "Add clients & projects first", "—", "—", "—")
                )
            )
        } else {
            summaries.forEach { s ->
                val statusTag = s.project.status.replaceFirstChar { it.titlecase() }
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "${s.project.title} [$statusTag]",
                            s.client?.name ?: "Unassigned",
                            ClientProjectEngine.formatPaise(s.project.contractValuePaise),
                            ClientProjectEngine.formatPaise(s.totalReceivedPaise),
                            ClientProjectEngine.formatPaise(s.remainingReceivablePaise)
                        ),
                        isHighlight = true
                    )
                )
                rows.add(
                    ReportRow(
                        cells = listOf(
                            "  ↳ Expenses & Profit",
                            "Recov: ${ClientProjectEngine.formatPaise(s.recoverableTotalPaise)}",
                            "Ovh: ${ClientProjectEngine.formatPaise(s.overheadTotalPaise)}",
                            "Proj: ${ClientProjectEngine.formatPaise(s.projectedProfitPaise, signed = true)}",
                            "Net: ${ClientProjectEngine.formatPaise(s.netProfitPaise, signed = true)}"
                        )
                    )
                )
                if (s.project.hasPartners && s.partnerSettlements.isNotEmpty()) {
                    rows.add(
                        ReportRow(
                            cells = listOf(
                                "  Partner Settlements (${ClientProjectEngine.shareBpsToDisplay(s.partnerShareTotalBps)})",
                                "Share %",
                                "Out-of-Pocket",
                                "Profit Share",
                                "Total Payout"
                            ),
                            isSectionHeader = true
                        )
                    )
                    s.partnerSettlements.forEach { line ->
                        val roleLabel = if (line.partner.isSelf) "Me · ${ClientProjectEngine.shareBpsToDisplay(line.partner.shareBps)}"
                        else ClientProjectEngine.shareBpsToDisplay(line.partner.shareBps)
                        rows.add(
                            ReportRow(
                                cells = listOf(
                                    "    • ${line.partner.name}",
                                    roleLabel,
                                    ClientProjectEngine.formatPaise(line.totalReimbursementPaise),
                                    ClientProjectEngine.formatPaise(line.profitSharePaise, signed = true),
                                    ClientProjectEngine.formatPaise(line.totalPayoutPaise, signed = true)
                                )
                            )
                        )
                    }
                }
            }
            rows.add(
                ReportRow(
                    cells = listOf(
                        "GRAND TOTAL (${summaries.size} projects)",
                        "Profit: ${ClientProjectEngine.formatPaise(totalNetProfitPaise, signed = true)}",
                        ClientProjectEngine.formatPaise(totalContractPaise),
                        ClientProjectEngine.formatPaise(totalReceivedPaise),
                        ClientProjectEngine.formatPaise(totalRemainingPaise)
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
            filterSummary = filterSummary,
            generatedDate = generatedDate,
            kpiCards = kpiCards,
            headers = headers,
            rows = rows
        )
    }
}
