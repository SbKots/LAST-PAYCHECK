package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession

/**
 * Persists the current session after clock advancement. A failed write is returned explicitly;
 * callers must retain the existing game and offer retry instead of creating a replacement session.
 */
class SaveProgressUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(): DomainResult<GameSession> = coordinator.save()
}
