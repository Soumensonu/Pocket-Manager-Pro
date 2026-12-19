package com.example.domain

import com.example.data.ClientEntity
import com.example.data.ClientProjectEntity
import com.example.data.ProjectExpenseEntity
import com.example.data.ProjectPartnerEntity
import com.example.data.ProjectPaymentEntity
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

data class PartnerSettlementLine(
    val partner: ProjectPartnerEntity,
    val outOfPocketOverheadPaise: Long,
    val outOfPocketRecoverablePaise: Long,
    val totalReimbursementPaise: Long,
    val profitSharePaise: Long,
    val totalPayoutPaise: Long
)

data class ProjectFinancialSummary(
    val project: ClientProjectEntity,
    val client: ClientEntity?,
    val payments: List<ProjectPaymentEntity>,
    val expenses: List<ProjectExpenseEntity>,
    val partners: List<ProjectPartnerEntity>,
    val totalReceivedPaise: Long,
    val totalRefundedPaise: Long,
    val recoverableTotalPaise: Long,
    val overheadTotalPaise: Long,
    val remainingReceivablePaise: Long,
    val netProfitPaise: Long,
    val projectedProfitPaise: Long,
    val partnerShareTotalBps: Int,
    val partnerSettlements: List<PartnerSettlementLine>
) {
    val hasValidPartnerSplit: Boolean
        get() = !project.hasPartners || partners.isEmpty() || partnerShareTotalBps == ClientProjectEngine.TOTAL_SHARE_BPS
}

data class ClientRollupSummary(
    val client: ClientEntity,
    val projectCount: Int,
    val activeCount: Int,
    val totalContractPaise: Long,
    val totalReceivedPaise: Long,
    val totalRemainingPaise: Long,
    val totalProfitPaise: Long
)

/**
 * Pure exact Long minor-unit (paise) calculation engine for Client Profiles,
 * Projects, Overhead vs Recoverable expenses, and Partner % Share settlements.
 */
object ClientProjectEngine {

    const val TOTAL_SHARE_BPS = 10_000 // 100.00%

    fun toMinorUnits(amount: Double): Long = MemberExpenseReportEngine.toMinorUnits(amount)

    fun parsePaiseInput(raw: String): Long {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isBlank()) return 0L
        return try {
            BigDecimal(cleaned)
                .max(BigDecimal.ZERO)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            0L
        }
    }

    fun formatPaise(paise: Long, signed: Boolean = false): String {
        val absStr = MemberExpenseReportEngine.formatMinorUnits(kotlin.math.abs(paise))
        return when {
            paise < 0L -> "−$absStr"
            signed && paise > 0L -> "+$absStr"
            else -> absStr
        }
    }

    fun paiseToEditableString(paise: Long): String {
        if (paise == 0L) return ""
        val absP = kotlin.math.abs(paise)
        return if (absP % 100L == 0L) (absP / 100L).toString()
        else String.format(java.util.Locale.US, "%.2f", absP / 100.0)
    }

    /** Parses a percentage string like "60" or "33.33" into integer basis points (6000 / 3333). */
    fun percentToShareBps(raw: String): Int {
        val cleaned = raw.trim().replace("%", "").replace(",", "")
        if (cleaned.isBlank()) return 0
        return try {
            BigDecimal(cleaned)
                .max(BigDecimal.ZERO)
                .min(BigDecimal(100))
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .intValueExact()
        } catch (_: Exception) {
            0
        }
    }

    fun shareBpsToDisplay(bps: Int): String {
        val bd = BigDecimal(bps.coerceAtLeast(0)).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return "${bd.toPlainString()}%"
    }

    fun shareBpsToInput(bps: Int): String {
        if (bps <= 0) return ""
        return BigDecimal(bps).divide(BigDecimal(100), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    /** Exact BigInteger HALF_UP allocation: round(amountPaise * shareBps / totalBps). */
    private fun proportionalShare(amountPaise: Long, shareBps: Int, totalBps: Int): Long {
        if (amountPaise == 0L || shareBps == 0 || totalBps <= 0) return 0L
        val neg = amountPaise < 0L
        val absAmt = BigInteger.valueOf(kotlin.math.abs(amountPaise))
        val num = absAmt.multiply(BigInteger.valueOf(shareBps.toLong()))
        val den = BigInteger.valueOf(totalBps.toLong())
        val (q, r) = num.divideAndRemainder(den)
        val rounded = if (r.shiftLeft(1) >= den) q + BigInteger.ONE else q
        return (if (neg) rounded.negate() else rounded).toLong()
    }

    fun computeProjectSummary(
        project: ClientProjectEntity,
        client: ClientEntity?,
        allPayments: List<ProjectPaymentEntity>,
        allExpenses: List<ProjectExpenseEntity>,
        allPartners: List<ProjectPartnerEntity>
    ): ProjectFinancialSummary {
        val payments = allPayments.filter { it.projectId == project.id }.sortedByDescending { it.dateMillis }
        val expenses = allExpenses.filter { it.projectId == project.id }.sortedByDescending { it.dateMillis }
        val partners = allPartners.filter { it.projectId == project.id }.sortedWith(
            compareByDescending<ProjectPartnerEntity> { it.isSelf }.thenBy { it.id }
        )

        var grossReceivedPaise = 0L
        var refundedPaise = 0L
        for (p in payments) {
            if (p.paymentType == "refund") refundedPaise += p.amountPaise
            else grossReceivedPaise += p.amountPaise
        }
        val totalReceivedPaise = grossReceivedPaise - refundedPaise

        val recoverableTotalPaise = expenses
            .filter { it.expenseKind == "recoverable" }
            .sumOf { it.amountPaise }
        val overheadTotalPaise = expenses
            .filter { it.expenseKind != "recoverable" }
            .sumOf { it.amountPaise }

        val remainingReceivablePaise = (project.contractValuePaise + recoverableTotalPaise) - totalReceivedPaise
        val netProfitPaise = totalReceivedPaise - overheadTotalPaise
        val projectedProfitPaise = project.contractValuePaise - overheadTotalPaise

        val shareTotalBps = partners.sumOf { it.shareBps.coerceAtLeast(0) }
        val settlements = if (project.hasPartners && partners.isNotEmpty()) {
            computePartnerSettlements(
                partners = partners,
                expenses = expenses,
                netProfitPaise = netProfitPaise
            )
        } else {
            emptyList()
        }

        return ProjectFinancialSummary(
            project = project,
            client = client,
            payments = payments,
            expenses = expenses,
            partners = partners,
            totalReceivedPaise = totalReceivedPaise,
            totalRefundedPaise = refundedPaise,
            recoverableTotalPaise = recoverableTotalPaise,
            overheadTotalPaise = overheadTotalPaise,
            remainingReceivablePaise = remainingReceivablePaise,
            netProfitPaise = netProfitPaise,
            projectedProfitPaise = projectedProfitPaise,
            partnerShareTotalBps = shareTotalBps,
            partnerSettlements = settlements
        )
    }

    /**
     * Reimburses each partner's out-of-pocket expenses first, then distributes netProfitPaise
     * by shareBps (10000 = 100%). Any 1-paisa rounding residual is assigned to the self
     * partner (or largest-share partner) so profit shares ALWAYS sum identically to netProfitPaise.
     */
    fun computePartnerSettlements(
        partners: List<ProjectPartnerEntity>,
        expenses: List<ProjectExpenseEntity>,
        netProfitPaise: Long
    ): List<PartnerSettlementLine> {
        if (partners.isEmpty()) return emptyList()
        val denominatorBps = partners.sumOf { it.shareBps.coerceAtLeast(0) }.takeIf { it > 0 } ?: TOTAL_SHARE_BPS
        val selfPartnerId = partners.firstOrNull { it.isSelf }?.id

        // Allocate profit share with exact remainder correction
        val rawShares = partners.map { p -> proportionalShare(netProfitPaise, p.shareBps.coerceAtLeast(0), denominatorBps) }
        val allocatedSum = rawShares.sum()
        val remainder = netProfitPaise - allocatedSum
        val residualIdx = partners.indexOfFirst { it.isSelf }
            .takeIf { it >= 0 }
            ?: partners.indices.maxByOrNull { partners[it].shareBps } ?: 0

        return partners.mapIndexed { idx, partner ->
            val partnerExpenses = expenses.filter { e ->
                if (e.paidByPartnerId != null) {
                    e.paidByPartnerId == partner.id
                } else {
                    selfPartnerId != null && partner.id == selfPartnerId
                }
            }
            val oopOverhead = partnerExpenses.filter { it.expenseKind != "recoverable" }.sumOf { it.amountPaise }
            val oopRecoverable = partnerExpenses.filter { it.expenseKind == "recoverable" }.sumOf { it.amountPaise }
            val reimbursement = oopOverhead + oopRecoverable
            val profitShare = if (idx == residualIdx) rawShares[idx] + remainder else rawShares[idx]
            PartnerSettlementLine(
                partner = partner,
                outOfPocketOverheadPaise = oopOverhead,
                outOfPocketRecoverablePaise = oopRecoverable,
                totalReimbursementPaise = reimbursement,
                profitSharePaise = profitShare,
                totalPayoutPaise = reimbursement + profitShare
            )
        }
    }

    fun computeClientRollups(
        clients: List<ClientEntity>,
        projectSummaries: List<ProjectFinancialSummary>
    ): List<ClientRollupSummary> {
        return clients.map { client ->
            val list = projectSummaries.filter { it.project.clientId == client.id }
            ClientRollupSummary(
                client = client,
                projectCount = list.size,
                activeCount = list.count { it.project.status == "active" },
                totalContractPaise = list.sumOf { it.project.contractValuePaise },
                totalReceivedPaise = list.sumOf { it.totalReceivedPaise },
                totalRemainingPaise = list.sumOf { it.remainingReceivablePaise },
                totalProfitPaise = list.sumOf { it.netProfitPaise }
            )
        }
    }

    fun formatDateMillis(millis: Long): String {
        return try {
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(millis))
        } catch (_: Exception) {
            FormatUtils.todayStr()
        }
    }
}
