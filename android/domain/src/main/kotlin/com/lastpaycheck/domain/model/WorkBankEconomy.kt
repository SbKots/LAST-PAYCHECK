package com.lastpaycheck.domain.model

object WorkBankEconomy {
    const val VERSION = "training-3"

    fun catalog(previous: GameCatalog) = previous.copy(
        version = VERSION,
        courses = previous.courses.map { it.copy(experienceGain = 35) },
        scenarios = previous.scenarios.map { it.copy(version = VERSION) }
    )

    fun upgrade(session: GameSession): GameSession = if (
        session.catalogVersion == ProgressionEconomy.VERSION &&
        session.scenario.version == ProgressionEconomy.VERSION &&
        session.scenario.id == "training-rus" && session.scenario.source == CatalogSource.TRAINING
    ) {
        session.copy(catalogVersion = VERSION, scenario = session.scenario.copy(version = VERSION))
    } else {
        session
    }
}
