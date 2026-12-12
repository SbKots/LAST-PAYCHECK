package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.failure

class WorkScenarioUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(key: OperationKey, shiftId: String, action: WorkAction) =
        coordinator.submit(key) {
            if (shiftId.isBlank()) {
                failure(GameError.InvalidInput("shiftId"))
            } else {
                DomainResult.Success(GameCommand.Work(shiftId, action))
            }
        }
}
