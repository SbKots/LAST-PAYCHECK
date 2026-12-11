package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.CharacterCreation
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.flatMap
import com.lastpaycheck.domain.repository.CatalogRepository

/**
 * Creates a validated session through the coordinator. Replacing an existing game requires its
 * explicit identity; callers must obtain user confirmation instead of silently resetting a save.
 */
class StartNewGameUseCase(
    catalog: CatalogRepository,
    private val coordinator: GameSessionCoordinator
) {
    private val preview = PreviewNewGameUseCase(catalog)

    suspend operator fun invoke(
        sessionId: String,
        scenarioId: String,
        catalogVersion: String,
        replaceSessionId: String? = null,
        randomSeed: Long = sessionId.hashCode().toLong(),
        character: CharacterCreation? = null
    ): DomainResult<GameSession> {
        if (character != null && !character.isValid()) {
            return failure(
                GameError.InvalidInput("character")
            )
        }
        if (sessionId.isBlank()) return failure(GameError.InvalidInput("sessionId"))
        if (replaceSessionId?.isBlank() == true || replaceSessionId == sessionId) {
            return failure(GameError.InvalidInput("replaceSessionId"))
        }
        return preview(scenarioId, catalogVersion).flatMap { (initial, scenario) ->
            val session = GameSession(
                id = sessionId,
                catalogVersion = scenario.version,
                player = PlayerState(
                    initial.moneyMinor,
                    initial.needs,
                    initial.jobId,
                    name = character?.name?.trim().orEmpty(),
                    age = character?.age ?: 25
                ),
                customization = character?.customization() ?: CustomizationState(),
                scenario = scenario,
                dailyRentMinor = initial.dailyRentMinor,
                randomState = randomSeed
            )
            coordinator.start(
                if (scenario.id == "training-rus") {
                    session.copy(
                        market = com.lastpaycheck.domain.model.MarketState.pin(session),
                        wageIndexation = com.lastpaycheck.domain.model.WageIndexation()
                    )
                } else {
                    session
                },
                replaceSessionId
            )
        }
    }
}
