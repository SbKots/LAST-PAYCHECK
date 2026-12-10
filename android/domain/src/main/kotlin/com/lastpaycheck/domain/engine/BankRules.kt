package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.BankEntry
import com.lastpaycheck.domain.model.BankEntryKind
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.LoanQuotation
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.failure

internal object BankRules {
    fun handle(
        session: GameSession,
        key: OperationKey,
        action: BankAction,
        ledger: Ledger
    ): DomainResult<GameTransition> {
        if (session.activeActivity != null) return failure(GameError.Busy)
        var bank = session.bank
        var cash = session.player.moneyMinor
        fun invalid() = failure(GameError.InvalidInput("bank"))
        fun entry(kind: BankEntryKind, amount: Long) {
            bank = bank.copy(
                entries = (
                    bank.entries + BankEntry(
                        "${key.id}:${bank.entries.lastOrNull()?.id.orEmpty().hashCode()}:$kind",
                        session.clock.gameMillis, kind, amount
                    )
                    ).takeLast(200)
            )
        }
        if (!bank.opened && action != BankAction.Open) return invalid()
        when (action) {
            BankAction.Open -> {
                if (bank.opened) return invalid()
                bank = bank.copy(opened = true)
            }
            is BankAction.Deposit -> {
                if (action.amountMinor <= 0) return invalid()
                if (action.amountMinor > cash) {
                    return failure(
                        GameError.InsufficientFunds(action.amountMinor, cash)
                    )
                }
                cash -= action.amountMinor
                bank = bank.copy(
                    balanceMinor = Math.addExact(bank.balanceMinor, action.amountMinor)
                )
                entry(BankEntryKind.DEPOSIT, action.amountMinor)
            }
            is BankAction.Withdraw -> {
                if (action.amountMinor <= 0) return invalid()
                if (action.amountMinor > bank.balanceMinor) {
                    return failure(
                        GameError.InsufficientFunds(action.amountMinor, bank.balanceMinor)
                    )
                }
                bank = bank.copy(balanceMinor = bank.balanceMinor - action.amountMinor)
                cash = Math.addExact(cash, action.amountMinor)
                entry(BankEntryKind.WITHDRAWAL, action.amountMinor)
            }
            is BankAction.Borrow -> {
                if (action.quotedRateBps != bank.rateBps) return invalid()
                val loan = LoanQuotation.create(
                    bank, action.amountMinor, action.weeks,
                    session.clock.day
                )?.copy(id = key.id) ?: return invalid()
                if (loan.remaining > Long.MAX_VALUE - session.player.rentDebtMinor) {
                    return failure(GameError.LimitExceeded)
                }
                bank = bank.copy(
                    balanceMinor = Math.addExact(bank.balanceMinor, loan.principalMinor),
                    loans = bank.loans + loan
                )
                ledger.record(session, TransactionCategory.LOAN_RECEIVED, loan.principalMinor)
                entry(BankEntryKind.LOAN, loan.principalMinor)
            }
            is BankAction.Repay -> {
                val loan = bank.activeLoan ?: return invalid()
                if (action.amountMinor <= 0) return invalid()
                val amount = loan.repaymentQuote(action.amountMinor, session.clock.day)
                if (amount > bank.balanceMinor) {
                    return failure(
                        GameError.InsufficientFunds(amount, bank.balanceMinor)
                    )
                }
                var budget = amount
                var interestPaid = 0L
                var principalPaid = 0L
                val payments = loan.payments.map { payment ->
                    val interest = if (payment.dueDay <= session.clock.day) {
                        minOf(budget, payment.remainingInterest)
                    } else {
                        0
                    }
                    budget -= interest
                    interestPaid += interest
                    val principal = minOf(budget, payment.remainingPrincipal)
                    budget -= principal
                    principalPaid += principal
                    val newPrincipal = payment.principalPaid + principal
                    val futureInterest = if (payment.dueDay > session.clock.day) {
                        val weeklyInterest = (loan.principalMinor * loan.weeklyRateBps + 9_999) /
                            10_000
                        val numerator = weeklyInterest * (payment.principalMinor - newPrincipal)
                        (numerator + payment.principalMinor - 1) / payment.principalMinor
                    } else {
                        payment.interestMinor
                    }
                    payment.copy(
                        principalPaid = newPrincipal,
                        interestMinor = futureInterest,
                        interestPaid = payment.interestPaid + interest
                    )
                }
                val nextLoan = loan.copy(payments = payments)
                bank = bank.copy(
                    balanceMinor = bank.balanceMinor - principalPaid - interestPaid,
                    loans = bank.loans.map { if (it.id == loan.id) nextLoan else it },
                    closedLoans = bank.closedLoans + if (nextLoan.closed) 1 else 0,
                    score = (
                        bank.score + if (nextLoan.closed &&
                            session.clock.day >= loan.issuedDay + 7
                        ) {
                            20
                        } else {
                            0
                        }
                        ).coerceAtMost(850)
                )
                ledger.record(session, TransactionCategory.LOAN_PRINCIPAL, -principalPaid)
                ledger.record(session, TransactionCategory.LOAN_INTEREST, -interestPaid)
                entry(BankEntryKind.PRINCIPAL, principalPaid)
                if (interestPaid > 0) entry(BankEntryKind.INTEREST, interestPaid)
                if (nextLoan.closed) entry(BankEntryKind.CLOSED, 0)
            }
        }
        val next = session.copy(bank = bank, player = session.player.copy(moneyMinor = cash))
        return DomainResult.Success(GameTransition(advance(next, ledger), ledger.transactions))
    }

    fun advance(session: GameSession, ledger: Ledger): GameSession {
        var bank = session.bank
        val loan = bank.activeLoan ?: return session
        val payments = loan.payments.mapIndexed { index, payment ->
            if (payment.dueDay > session.clock.day || payment.remaining == 0L) {
                return@mapIndexed payment
            }
            val paid = bank.balanceMinor >= payment.remaining
            val kind = if (paid) BankEntryKind.PRINCIPAL else BankEntryKind.OVERDUE
            if (!paid && payment.overdue) return@mapIndexed payment
            bank = bank.copy(
                balanceMinor = bank.balanceMinor - if (paid) payment.remaining else 0,
                score = (bank.score + if (paid) 5 else -30).coerceIn(300, 850),
                onTimePayments = bank.onTimePayments + if (paid && !payment.overdue) 1 else 0,
                latePayments = bank.latePayments + if (!paid) 1 else 0,
                entries = (
                    bank.entries + BankEntry(
                        "${loan.id}:$index:${if (paid) "paid" else "late"}",
                        session.clock.gameMillis, kind, if (paid) payment.remaining else 0
                    )
                    ).takeLast(200)
            )
            if (paid) {
                ledger.record(
                    session,
                    TransactionCategory.LOAN_PRINCIPAL,
                    -payment.remainingPrincipal
                )
                ledger.record(
                    session,
                    TransactionCategory.LOAN_INTEREST,
                    -payment.remainingInterest
                )
                payment.copy(
                    principalPaid = payment.principalMinor,
                    interestPaid = payment.interestMinor
                )
            } else {
                payment.copy(overdue = true)
            }
        }
        val updated = loan.copy(payments = payments)
        bank = bank.copy(loans = bank.loans.map { if (it.id == loan.id) updated else it })
        if (updated.closed) {
            bank = bank.copy(
                closedLoans = bank.closedLoans + 1, score = (bank.score + 20).coerceAtMost(850),
                entries = (
                    bank.entries + BankEntry(
                        "${loan.id}:closed",
                        session.clock.gameMillis, BankEntryKind.CLOSED, 0
                    )
                    ).takeLast(200)
            )
        }
        return session.copy(bank = bank)
    }
}
