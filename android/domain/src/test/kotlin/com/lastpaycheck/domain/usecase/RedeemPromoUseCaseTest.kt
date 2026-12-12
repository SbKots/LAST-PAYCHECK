package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PromoCampaign
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import com.lastpaycheck.domain.repository.PromoRedemption
import com.lastpaycheck.domain.repository.PromoRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RedeemPromoUseCaseTest {
    @Test fun awardIsDurableReplayIsFreeAndDifferentKeysCannotRepeatTheReward() = runTest {
        val original = sampleSession()
        val store = FakeSessions(original)
        var coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        val promos = object : PromoRepository {
            override suspend fun verify(raw: String): PromoCheck = if (raw == "WELCOME100") {
                PromoCheck.Verified(PromoCampaign("welcome100-v1", raw, 10000, 0, Long.MAX_VALUE))
            } else {
                PromoCheck.Rejected(PromoFailure.INVALID_SIGNATURE)
            }
            override suspend fun history(): DomainResult<List<PromoRedemption>> =
                DomainResult.Success(
                    emptyList()
                )
        }
        var redeem = RedeemPromoUseCase(coordinator, promos)
        assertTrue(redeem(OperationKey(original.id, "invalid"), "bad") is DomainResult.Failure)
        assertEquals(original.player.moneyMinor, store.persisted!!.player.moneyMinor)
        val key = OperationKey(original.id, "promo")
        assertTrue(redeem(key, "WELCOME100") is DomainResult.Success)
        assertTrue(redeem(key, "WELCOME100") is DomainResult.Success)
        assertEquals(original.player.moneyMinor + 10000, store.persisted!!.player.moneyMinor)
        coordinator = GameSessionCoordinator(GameEngine(), store, FakeClock())
        ContinueGameUseCase(coordinator)()
        redeem = RedeemPromoUseCase(coordinator, promos)
        assertTrue(redeem(OperationKey(original.id, "again"), "WELCOME100") is DomainResult.Failure)
        assertEquals(1, store.transactions.size)
        assertEquals(setOf("welcome100-v1"), store.persisted!!.redeemedPromos)
    }
}
