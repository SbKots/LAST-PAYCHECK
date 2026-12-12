package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.BankEntry
import com.lastpaycheck.domain.model.BankEntryKind
import com.lastpaycheck.domain.model.BankLoan
import com.lastpaycheck.domain.model.BankPayment
import com.lastpaycheck.domain.model.BankingState
import kotlinx.serialization.Serializable

@Serializable
internal data class StoredBank(
    val opened: Boolean = false,
    val balance: Long = 0,
    val loans: List<StoredLoan> = emptyList(),
    val entries: List<StoredBankEntry> = emptyList(),
    val score: Int = 600,
    val onTime: Long = 0,
    val late: Long = 0,
    val closed: Long = 0
)

@Serializable
internal data class StoredLoan(
    val id: String,
    val principal: Long,
    val rate: Int,
    val day: Long,
    val payments: List<StoredBankPayment>
)

@Serializable
internal data class StoredBankPayment(
    val day: Long,
    val principal: Long,
    val interest: Long,
    val principalPaid: Long,
    val interestPaid: Long,
    val overdue: Boolean
)

@Serializable
internal data class StoredBankEntry(
    val id: String,
    val time: Long,
    val kind: BankEntryKind,
    val amount: Long
)

internal fun BankingState.toStoredBank() = StoredBank(
    opened,
    balanceMinor,
    loans.map { loan ->
        StoredLoan(
            loan.id,
            loan.principalMinor,
            loan.weeklyRateBps,
            loan.issuedDay,
            loan.payments.map {
                StoredBankPayment(
                    it.dueDay,
                    it.principalMinor,
                    it.interestMinor,
                    it.principalPaid,
                    it.interestPaid,
                    it.overdue
                )
            }
        )
    },
    entries.map { StoredBankEntry(it.id, it.gameMillis, it.kind, it.amountMinor) },
    score,
    onTimePayments,
    latePayments,
    closedLoans
)

internal fun StoredBank.toBank() = BankingState(
    opened,
    balance,
    loans.map { loan ->
        BankLoan(
            loan.id,
            loan.principal,
            loan.rate,
            loan.day,
            loan.payments.map {
                BankPayment(
                    it.day,
                    it.principal,
                    it.interest,
                    it.principalPaid,
                    it.interestPaid,
                    it.overdue
                )
            }
        )
    },
    entries.map { BankEntry(it.id, it.time, it.kind, it.amount) },
    score,
    onTime,
    late,
    closed
)
