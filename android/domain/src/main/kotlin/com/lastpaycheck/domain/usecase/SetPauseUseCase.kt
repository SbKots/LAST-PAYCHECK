package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.PauseReason

/**
 * Checkpoints a manual or lifecycle pause reason without charging background time. Storage-failure
 * pauses belong to the coordinator and cannot be cleared as an ordinary user pause request.
 */
class SetPauseUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(reason: PauseReason, enabled: Boolean): DomainResult<GameSession> =
        coordinator.setPause(reason, enabled)
}
