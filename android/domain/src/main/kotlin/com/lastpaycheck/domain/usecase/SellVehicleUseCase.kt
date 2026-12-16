package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.failure

class SellVehicleUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(
        key: OperationKey,
        modelId: String,
        quotedPayoutMinor: Long,
        purchaseId: String? = null
    ) = coordinator.submit(key) {
        if (modelId.isBlank() || quotedPayoutMinor < 0) {
            failure(GameError.InvalidInput("saleQuote"))
        } else {
            DomainResult.Success(
                GameCommand.Vehicle(VehicleAction.Sell(modelId, quotedPayoutMinor, purchaseId))
            )
        }
    }
}
