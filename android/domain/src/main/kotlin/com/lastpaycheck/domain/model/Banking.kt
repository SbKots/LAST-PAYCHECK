package com.lastpaycheck.domain.model

data class BankPayment(
    val dueDay: Long,
    val principalMinor: Long,
    val interestMinor: Long,
    val principalPaid: Long = 0,
    val interestPaid: Long = 0,
    val overdue: Boolean = false
) {
    val remainingPrincipal get() = principalMinor - principalPaid
    val remainingInterest get() = interestMinor - interestPaid
    val remaining get() = Math.addExact(remainingPrincipal, remainingInterest)
    fun isValid() = dueDay >= 1 && principalMinor > 0 && interestMinor >= 0 &&
        principalPaid in 0..principalMinor && interestPaid in 0..interestMinor
}

data class BankLoan(
    val id: String,
    val principalMinor: Long,
    val weeklyRateBps: Int,
    val issuedDay: Long,
    val payments: List<BankPayment>
) {
    val totalRepayable get() = payments.sumOf { it.principalMinor + it.interestMinor }
    val remaining get() = payments.fold(0L) { total, payment ->
        Math.addExact(total, payment.remaining)
    }
    val principalRemaining get() = payments.sumOf { it.remainingPrincipal }
    fun payoffMinor(day: Long) = principalRemaining +
        payments.filter { it.dueDay <= day }.sumOf { it.remainingInterest }
    fun repaymentQuote(amountMinor: Long, day: Long) = minOf(amountMinor, payoffMinor(day))
    val closed get() = remaining == 0L
    fun isValid() = id.isNotBlank() && principalMinor in 1..1_000_000 &&
        weeklyRateBps in 0..1000 && issuedDay >= 1 && payments.size in 2..12 &&
        payments.all { it.isValid() } &&
        payments.mapIndexed { index, p -> p.dueDay == issuedDay + (index + 1) * 7 }.all { it } &&
        payments.sumOf { it.principalMinor } == principalMinor
}

data class BankEntry(
    val id: String,
    val gameMillis: Long,
    val kind: BankEntryKind,
    val amountMinor: Long
)

enum class BankEntryKind {
    DEPOSIT,
    WITHDRAWAL,
    LOAN,
    PRINCIPAL,
    INTEREST,
    OVERDUE,
    CLOSED,
    PURCHASE
}

data class BankingState(
    val opened: Boolean = false,
    val balanceMinor: Long = 0,
    val loans: List<BankLoan> = emptyList(),
    val entries: List<BankEntry> = emptyList(),
    val score: Int = 600,
    val onTimePayments: Long = 0,
    val latePayments: Long = 0,
    val closedLoans: Long = 0
) {
    fun totalFunds(cashMinor: Long) = Math.addExact(cashMinor, balanceMinor)
    fun netWorth(cashMinor: Long, rentDebtMinor: Long = 0) =
        Math.subtractExact(totalFunds(cashMinor), Math.addExact(debtMinor, rentDebtMinor))
    val activeLoan get() = loans.lastOrNull { !it.closed }
    val displayScore get() = (
        score - ((activeLoan?.principalRemaining ?: 0L) * 40 / limitMinor)
            .coerceAtMost(40).toInt()
        ).coerceAtLeast(300)
    val availableLoanMinor get() = if (activeLoan == null && loans.size < 100) limitMinor else 0L
    val debtMinor get() = loans.sumOf { it.remaining }
    val limitMinor get() = when {
        score < 400 -> 20_000L
        score < 600 -> 50_000L
        score < 750 -> 150_000L
        else -> 300_000L
    }
    val rateBps get() = when {
        score < 400 -> 350
        score < 600 -> 250
        score < 750 -> 150
        else -> 100
    }
    val maxWeeks get() = if (score < 400) 4 else if (score < 750) 8 else 12
    fun isValid() = balanceMinor in 0..Long.MAX_VALUE && score in 300..850 &&
        loans.size <= 100 && loans.all { it.isValid() } && loans.count { !it.closed } <= 1 &&
        loans.map { it.id }.distinct().size == loans.size &&
        onTimePayments >= 0 && latePayments >= 0 && closedLoans >= 0 &&
        entries.size <= 200 && entries.all {
            it.id.isNotBlank() && it.gameMillis >= 0 && it.amountMinor >= 0
        } && entries.map { it.id }.distinct().size == entries.size &&
        (opened || balanceMinor == 0L && loans.isEmpty() && entries.isEmpty())
}

sealed interface BankAction {
    data object Open : BankAction
    data class Deposit(val amountMinor: Long) : BankAction
    data class Withdraw(val amountMinor: Long) : BankAction
    data class Borrow(val amountMinor: Long, val weeks: Int, val quotedRateBps: Int) : BankAction
    data class Repay(val amountMinor: Long) : BankAction
}

object LoanQuotation {
    fun create(bank: BankingState, amountMinor: Long, weeks: Int, day: Long): BankLoan? {
        if (!bank.opened || bank.activeLoan != null || bank.loans.size >= 100 ||
            amountMinor !in 1_000..bank.limitMinor || weeks !in 2..bank.maxWeeks || day < 1
        ) {
            return null
        }
        val principal = amountMinor / weeks
        val extra = amountMinor % weeks
        val interest = (amountMinor * bank.rateBps + 9_999) / 10_000
        return BankLoan(
            "quote",
            amountMinor,
            bank.rateBps,
            day,
            (0 until weeks).map { index ->
                BankPayment(
                    day + (index + 1) * 7,
                    principal + if (index.toLong() < extra) 1 else 0,
                    interest
                )
            }
        )
    }
}
