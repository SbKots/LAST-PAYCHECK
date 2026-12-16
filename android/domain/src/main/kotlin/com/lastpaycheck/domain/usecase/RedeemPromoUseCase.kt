package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.repository.PromoRepository

class RedeemPromoUseCase(
    private val coordinator: GameSessionCoordinator,
    private val promos: PromoRepository
) {
    suspend operator fun invoke(key: OperationKey, raw: String): DomainResult<OperationReceipt> =
        coordinator.submit(key) {
            when (val check = promos.verify(raw)) {
                is PromoCheck.Verified -> DomainResult.Success(
                    GameCommand.RedeemPromo(check.campaign)
                )
                is PromoCheck.Rejected -> DomainResult.Failure(
                    if (check.reason == com.lastpaycheck.domain.model.PromoFailure.UNAVAILABLE) {
                        GameError.StorageFailure
                    } else {
                        GameError.InvalidInput("promo:${check.reason}")
                    }
                )
            }
        }
}
