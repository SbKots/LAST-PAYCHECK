package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt
import com.lastpaycheck.domain.model.failure

/**
 * Submits placement for a specific session and box identity. A retry must reuse its operation key;
 * the engine rejects already processed boxes so rotation cannot credit the same box twice.
 */
class PlaceBoxUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(
        key: OperationKey,
        boxId: String,
        zone: BoxCategory
    ): DomainResult<OperationReceipt> {
        if (boxId.isBlank()) return failure(GameError.InvalidInput("boxId"))
        return coordinator.submit(key) { DomainResult.Success(GameCommand.PlaceBox(boxId, zone)) }
    }
}
