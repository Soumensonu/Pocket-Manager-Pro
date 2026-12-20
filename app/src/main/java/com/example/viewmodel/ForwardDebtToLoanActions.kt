package com.example.viewmodel

import com.example.data.AccountEntity
import com.example.data.DebtEntity
import com.example.data.PocketDao
import com.example.data.TransactionEntity
import com.example.domain.AccountBalance
import com.example.domain.MemberExpenseReportEngine

/**
 * Modular ViewModel helper for forwarding a collected receivable debt directly
 * to an active Loan or Credit Card account via a linked `transfer` transaction.
 *
 * Designed to execute inside the SAME `db.withTransaction { ... }` block as
 * [PocketManagerViewModel.recordDebtPayment] so partial state is never persisted.
 */
object ForwardDebtToLoanHelper {

    /**
     * Returns true when [account] is an active Loan / Credit / Card account and
     * is not the same as [sourceAccountId] (prevents self-transfers).
     */
    fun isEligibleTarget(account: AccountBalance, sourceAccountId: Int?): Boolean {
        if (account.entity.isArchived) return false
        if (sourceAccountId != null && account.id == sourceAccountId) return false
        return isLoanOrCreditType(account.type)
    }

    fun isLoanOrCreditType(type: String): Boolean {
        val normalized = type.trim().lowercase()
        return normalized == "card" ||
            normalized.contains("loan") ||
            normalized.contains("credit") ||
            normalized.contains("card") ||
            normalized.contains("emi")
    }

    sealed class Outcome {
        data class Forwarded(
            val targetAccountName: String,
            val forwardedPaise: Long,
            val transactionId: Int
        ) : Outcome()

        data class Rejected(val message: String) : Outcome()
    }

    /**
     * Validates and inserts a linked `transfer` transaction moving [forwardPaise]
     * from [sourceAccountId] to [targetAccountId].
     *
     * Must be invoked inside the active `db.withTransaction { ... }` block.
     */
    suspend fun executeInsideTransaction(
        dao: PocketDao,
        debt: DebtEntity,
        sourceAccountId: Int?,
        targetAccountId: Int,
        forwardPaise: Long,
        maxCollectedPaise: Long,
        date: String,
        note: String?,
        notePrefix: String
    ): Outcome {
        if (debt.kind != "receivable") {
            return Outcome.Rejected("Forwarding is only available for receivable collections.")
        }
        if (sourceAccountId == null || sourceAccountId <= 0) {
            return Outcome.Rejected("Choose a receiving account to forward funds from.")
        }
        if (sourceAccountId == targetAccountId) {
            return Outcome.Rejected("Target account must be different from the receiving account.")
        }
        if (forwardPaise <= 0L || forwardPaise > maxCollectedPaise) {
            return Outcome.Rejected("Forward amount must be greater than 0 and not exceed the collected amount.")
        }

        val targetAccount: AccountEntity = dao.getAccountsList()
            .firstOrNull { it.id == targetAccountId && !it.isArchived }
            ?: return Outcome.Rejected("Selected Loan / Credit account is no longer available.")

        if (targetAccount.id == sourceAccountId) {
            return Outcome.Rejected("Target account must be different from the receiving account.")
        }

        val transferNote = buildString {
            append(notePrefix)
            if (!note.isNullOrBlank()) {
                append(" · ")
                append(note)
            }
        }
        val feeKind = if (targetAccount.type.equals("card", ignoreCase = true)) {
            "card_bill_payment"
        } else {
            "debt_forward_transfer"
        }

        val insertedId = dao.insertTransaction(
            TransactionEntity(
                type = "transfer",
                amount = forwardPaise / 100.0,
                accountId = sourceAccountId,
                toAccountId = targetAccount.id,
                party = targetAccount.name,
                note = transferNote,
                date = date,
                feeKind = feeKind,
                linkedDebtId = debt.id
            )
        ).toInt()

        return Outcome.Forwarded(
            targetAccountName = targetAccount.name,
            forwardedPaise = forwardPaise,
            transactionId = insertedId
        )
    }

    /** Exact minor-unit formatting helper matching existing monetary arithmetic. */
    fun formatMinorUnits(paise: Long): String = MemberExpenseReportEngine.formatMinorUnits(paise)
}

/**
 * Thrown strictly inside `db.withTransaction { ... }` when forwarding validation
 * fails so Room rolls back both the debt payment and the linked transfer atomically.
 */
internal class ForwardTransferRollbackException(val userMessage: String) : RuntimeException(userMessage)
