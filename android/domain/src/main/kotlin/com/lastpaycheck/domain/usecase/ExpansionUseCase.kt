package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt

/** Applies rewards through the same durable receipt/transaction boundary as purchases. */
class ExpansionUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(
        key: OperationKey,
        action: ExpansionAction
    ): DomainResult<OperationReceipt> = coordinator.submit(key) {
        DomainResult.Success(GameCommand.Expansion(action))
    }
}
