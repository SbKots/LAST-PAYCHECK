package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.BankRules
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.engine.Ledger
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.BankingState
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GAME_DAY_MILLIS
import com.lastpaycheck.domain.model.GameClock
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.LoanQuotation
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PaymentSource
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankUseCaseTest {
    @Test fun splittingEarlyRepaymentCannotEraseExtraInterestOrFarmCreditScore() = runTest {
        val once = Setup()
        val split = Setup()
        for (s in listOf(once, split)) {
            s.open()
            s.apply(BankAction.Borrow(10_000, 2, s.saved.bank.rateBps))
        }
        once.apply(BankAction.Repay(1000))
        repeat(10) { split.apply(BankAction.Repay(100)) }
        assertEquals(once.saved.bank.debtMinor, split.saved.bank.debtMinor)
        assertEquals(once.saved.bank.balanceMinor, split.saved.bank.balanceMinor)
        val score = split.saved.bank.score
        split.apply(BankAction.Repay(Long.MAX_VALUE))
        assertNull(split.saved.bank.activeLoan)
        assertEquals(score, split.saved.bank.score)
    }

    @Test fun failedWeeklyCommitRestoresConfirmedFundsAndRetryChargesOnce() = runTest {
        val bank = BankingState(opened = true, balanceMinor = 10_000)
        val loan = checkNotNull(LoanQuotation.create(bank, 10_000, 2, 1))
        val original = sampleSession().copy(
            bank = bank.copy(loans = listOf(loan)),
            clock = GameClock(gameMillis = 7 * GAME_DAY_MILLIS - 1000),
            lastRentDay = 7
        )
        val store = FakeSessions(original)
        val clock = FakeClock()
        val coordinator = GameSessionCoordinator(GameEngine(), store, clock)
        ContinueGameUseCase(coordinator)()
        store.writeError = GameError.StorageFailure
        clock.now += 1000
        assertTrue(UpdateGameTimeUseCase(coordinator)() is DomainResult.Failure)
        assertEquals(original.bank, store.persisted!!.bank)
        store.writeError = null
        SaveProgressUseCase(coordinator)()
        clock.now += 1000
        assertTrue(UpdateGameTimeUseCase(coordinator)() is DomainResult.Success)
        val saved = store.persisted!!
        assertEquals(4850L, saved.bank.balanceMinor)
        assertEquals(1L, saved.bank.onTimePayments)
        val restarted = GameSessionCoordinator(GameEngine(), store, clock)
        ContinueGameUseCase(restarted)()
        clock.now += 1000
        UpdateGameTimeUseCase(restarted)()
        assertEquals(4850L, store.persisted!!.bank.balanceMinor)
    }

    @Test fun majorPurchaseUsesOnlyTheExplicitBankSourceAndReplaysOnce() = runTest {
        val s = Setup()
        s.open()
        s.apply(BankAction.Deposit(10_000))
        val catalog = VehicleCatalog(
            "test",
            listOf(
                VehicleDefinition("car", 6000, 100, 3.0, 0.7, 40, 6.0, 10)
            ),
            emptyList()
        )
        val key = OperationKey("game", "bank-car")
        val command = com.lastpaycheck.domain.engine.GameCommand.Vehicle(
            VehicleAction.Buy("car", PaymentSource.BANK),
            catalog
        )
        val result = s.coordinator.submit(key) { DomainResult.Success(command) }
        assertTrue(result is DomainResult.Success)
        s.coordinator.submit(key) { DomainResult.Success(command) }
        assertEquals(90_000L, s.saved.player.moneyMinor)
        assertEquals(4000L, s.saved.bank.balanceMinor)
        assertEquals(1, s.saved.vehicles.garage.size)
        assertEquals(
            1,
            s.store.transactions.count { it.category == TransactionCategory.CAR_PURCHASE }
        )
        assertEquals(
            6000L,
            (GetGameStatisticsUseCase(s.store)() as DomainResult.Success).value.expenseMinor
        )
    }

    private class Setup {
        val original = sampleSession().let {
            it.copy(
                player = it.player.copy(moneyMinor = 100_000)
            )
        }
        val store = FakeSessions(original)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        val useCase = BankUseCase(coordinator)
        var index = 0
        val saved get() = checkNotNull(store.persisted)
        suspend fun open() {
            ContinueGameUseCase(coordinator)()
            apply(BankAction.Open)
        }
        suspend fun apply(action: BankAction) =
            useCase(OperationKey("game", "bank-${index++}"), action)
    }

    @Test fun oldCashBecomesCashAndOpeningNeverDuplicatesIt() = runTest {
        val s = Setup()
        s.open()
        assertEquals(100_000L, s.saved.player.moneyMinor)
        assertEquals(0L, s.saved.bank.balanceMinor)
        assertTrue(s.apply(BankAction.Open) is DomainResult.Failure)
        assertTrue(s.store.transactions.isEmpty())
    }

    @Test fun transfersAreAtomicIdempotentAndNotIncome() = runTest {
        val s = Setup()
        s.open()
        val key = OperationKey("game", "deposit")
        assertTrue(s.useCase(key, BankAction.Deposit(12_345)) is DomainResult.Success)
        s.useCase(key, BankAction.Deposit(12_345))
        assertEquals(87_655L, s.saved.player.moneyMinor)
        assertEquals(12_345L, s.saved.bank.balanceMinor)
        assertEquals(1, s.saved.bank.entries.size)
        s.apply(BankAction.Withdraw(345))
        assertEquals(100_000L, s.saved.bank.totalFunds(s.saved.player.moneyMinor))
        assertEquals(
            0L,
            (GetGameStatisticsUseCase(s.store)() as DomainResult.Success).value.incomeMinor
        )
        val restored =
            ContinueGameUseCase(GameSessionCoordinator(GameEngine(), s.store, FakeClock()))()
        assertEquals(s.saved.bank, (restored as DomainResult.Success).value.bank)
    }

    @Test fun invalidAmountsFundsAndWriteFailureNeverMutateMoney() = runTest {
        val s = Setup()
        s.open()
        val before = s.saved
        for (action in listOf(
            BankAction.Deposit(0),
            BankAction.Deposit(-1),
            BankAction.Withdraw(1),
            BankAction.Deposit(100_001)
        )) {
            assertTrue(s.apply(action) is DomainResult.Failure)
            assertEquals(before, s.saved)
        }
        s.store.writeError = GameError.StorageFailure
        assertTrue(s.apply(BankAction.Deposit(500)) is DomainResult.Failure)
        assertEquals(before, s.saved)
    }

    @Test fun loanQuotationDistributesRemaindersAndBoundsCredit() {
        val bank = BankingState(opened = true)
        val quote = checkNotNull(LoanQuotation.create(bank, 10_001, 4, 1))
        assertEquals(10_001L, quote.payments.sumOf { it.principalMinor })
        assertEquals(listOf(8L, 15L, 22L, 29L), quote.payments.map { it.dueDay })
        assertEquals(10_605L, quote.totalRepayable)
        assertTrue(quote.isValid())
        assertNull(LoanQuotation.create(bank, bank.limitMinor + 1, 4, 1))
        assertNull(LoanQuotation.create(bank, 1000, 13, 1))
        assertNull(LoanQuotation.create(bank.copy(opened = false), 1000, 4, 1))
    }

    @Test fun weeklyPaymentsAndRestartNeverChargeTwiceAndPrincipalIsNotIncome() = runTest {
        val s = Setup()
        s.open()
        val key = OperationKey("game", "loan")
        val action = BankAction.Borrow(10_000, 2, s.saved.bank.rateBps)
        s.useCase(key, action)
        s.useCase(key, action)
        assertEquals(1, s.saved.bank.loans.size)
        assertTrue(s.apply(action) is DomainResult.Failure)
        assertEquals(
            0L,
            (GetGameStatisticsUseCase(s.store)() as DomainResult.Success).value.incomeMinor
        )
        val due = s.saved.copy(clock = s.saved.clock.copy(gameMillis = 7 * GAME_DAY_MILLIS))
        val ledger = Ledger(OperationKey("game", "week"))
        val paid = BankRules.advance(due, ledger)
        assertEquals(4_850L, paid.bank.balanceMinor)
        assertEquals(1L, paid.bank.onTimePayments)
        assertEquals(2, ledger.transactions.size)
        assertEquals(TransactionCategory.LOAN_INTEREST, ledger.transactions.last().category)
        assertEquals(paid, BankRules.advance(paid, Ledger(OperationKey("game", "replay-week"))))
    }

    @Test fun skippedWeeksMarkArrearsOnceAndDepositRecoversWithoutPenalties() = runTest {
        val s = Setup()
        s.open()
        s.apply(BankAction.Borrow(10_000, 2, s.saved.bank.rateBps))
        s.apply(BankAction.Withdraw(10_000))
        val due = s.saved.copy(clock = s.saved.clock.copy(gameMillis = 30 * GAME_DAY_MILLIS))
        val late = BankRules.advance(due, Ledger(OperationKey("game", "late")))
        assertEquals(2L, late.bank.latePayments)
        assertEquals(10_300L, late.bank.debtMinor)
        assertEquals(late, BankRules.advance(late, Ledger(OperationKey("game", "repeat"))))
        val funded = late.copy(bank = late.bank.copy(balanceMinor = 10_300))
        val recovered = BankRules.advance(funded, Ledger(OperationKey("game", "recovered")))
        assertNull(recovered.bank.activeLoan)
        assertEquals(0L, recovered.bank.balanceMinor)
        assertEquals(1L, recovered.bank.closedLoans)
        assertTrue(recovered.bank.score > late.bank.score)
    }

    @Test fun earlyPartialAndFullRepaymentReduceFutureInterestWithoutOverspending() = runTest {
        val s = Setup()
        s.open()
        s.apply(BankAction.Borrow(10_000, 2, s.saved.bank.rateBps))
        val debt = s.saved.bank.debtMinor
        s.apply(BankAction.Repay(2500))
        assertTrue(s.saved.bank.debtMinor < debt - 2500)
        assertEquals(7500L, s.saved.bank.balanceMinor)
        s.apply(BankAction.Repay(Long.MAX_VALUE))
        assertNull(s.saved.bank.activeLoan)
        assertEquals(0L, s.saved.bank.balanceMinor)
        assertEquals(1L, s.saved.bank.closedLoans)
        assertFalse(s.saved.bank.loans.single().payments.any { it.remaining > 0 })
    }

    @Test fun parseMoneyRejectsRoundingAndInvalidInput() {
        val parse = ParseBankAmount()
        assertEquals(12345L, parse("123,45"))
        assertEquals(1L, parse("0.01"))
        listOf("-1", "0", "NaN", "1.001", "1e9", "").forEach { assertNull(parse(it)) }
    }
}
