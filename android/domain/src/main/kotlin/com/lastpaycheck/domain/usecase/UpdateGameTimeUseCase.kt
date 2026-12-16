package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession

/**
 * Advances from the injected monotonic clock through the coordinator. Callers must respect lifecycle
 * pauses; durable effects such as rent and race completion are committed before publication.
 */
class UpdateGameTimeUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(): DomainResult<GameSession> = coordinator.advance()
}
