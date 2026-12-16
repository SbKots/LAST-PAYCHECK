package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt

/**
 * Requests settlement of the active shift through the serialized command boundary. The result receipt
 * is safe to reopen; displaying it must not submit another wage operation.
 */
class FinishShiftUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(key: OperationKey): DomainResult<OperationReceipt> {
        return coordinator.submit(key) { DomainResult.Success(GameCommand.FinishShift) }
    }
}
