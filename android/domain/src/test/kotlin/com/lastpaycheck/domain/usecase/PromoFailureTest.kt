package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.PromoCampaign
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import com.lastpaycheck.domain.repository.PromoRedemption
import com.lastpaycheck.domain.repository.PromoRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromoFailureTest {
    private val promos = object : PromoRepository {
        override suspend fun verify(raw: String): PromoCheck = when (raw) {
            "WELCOME100" -> PromoCheck.Verified(
                PromoCampaign("welcome100-v1", raw, 10000, 0, Long.MAX_VALUE)
            )
            "storage" -> PromoCheck.Rejected(PromoFailure.UNAVAILABLE)
            else -> PromoCheck.Rejected(PromoFailure.MALFORMED)
        }
        override suspend fun history(): DomainResult<List<PromoRedemption>> =
            DomainResult.Success(emptyList())
    }

    @Test fun failedWriteLeavesBalanceAndClaimUnchangedAndCanBeRetried() = runTest {
        val original = sampleSession()
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val key = OperationKey(original.id, "promo")
        store.writeError = GameError.StorageFailure
        assertEquals(
            DomainResult.Failure(GameError.StorageFailure),
            RedeemPromoUseCase(coordinator, promos)(key, "WELCOME100")
        )
        assertEquals(original.player.moneyMinor, store.persisted!!.player.moneyMinor)
        assertTrue(store.persisted!!.redeemedPromos.isEmpty())
        store.writeError = null
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        assertTrue(
            RedeemPromoUseCase(coordinator, promos)(key, "WELCOME100") is DomainResult.Success
        )
        assertEquals(original.player.moneyMinor + 10000, store.persisted!!.player.moneyMinor)
        assertEquals(1, store.transactions.size)
    }

    @Test fun pauseBusyInvalidAndUnavailableCannotAwardMoney() = runTest {
        val original = sampleSession()
        for (state in listOf(
            original.copy(clock = original.clock.copy(pauseReasons = setOf(PauseReason.MANUAL))),
            original.copy(activeActivity = sampleShift()),
            original
        )) {
            val store = FakeSessions(state)
            val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
            ContinueGameUseCase(coordinator)()
            val redeem = RedeemPromoUseCase(coordinator, promos)
            for (raw in listOf("bad", "storage")) {
                assertTrue(redeem(OperationKey(state.id, raw), raw) is DomainResult.Failure)
            }
            if (state !== original) {
                assertTrue(
                    redeem(OperationKey(state.id, "busy"), "WELCOME100") is DomainResult.Failure
                )
            }
            assertEquals(original.player.moneyMinor, store.persisted!!.player.moneyMinor)
            assertTrue(store.transactions.isEmpty())
        }
    }

    @Test fun overflowRejectsAwardWithoutMarkingCampaign() = runTest {
        val original = sampleSession().let {
            it.copy(player = it.player.copy(moneyMinor = Long.MAX_VALUE - 10))
        }
        val store = FakeSessions(original)
        val coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        assertEquals(
            DomainResult.Failure(GameError.LimitExceeded),
            RedeemPromoUseCase(
                coordinator,
                promos
            )(OperationKey(original.id, "limit"), "WELCOME100")
        )
        assertTrue(store.persisted!!.redeemedPromos.isEmpty())
    }
}
