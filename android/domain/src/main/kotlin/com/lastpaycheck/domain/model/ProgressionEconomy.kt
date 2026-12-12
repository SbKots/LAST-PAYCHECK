package com.lastpaycheck.domain.model

/**
 * Local gameplay economy v2. One main currency unit is 100 minor units; this is a price revision,
 * never a redenomination. Existing cash, debt, receipts and asset purchase bases remain unchanged.
 */
object ProgressionEconomy {
    const val VERSION = "training-2"
    const val DAILY_RENT_MINOR = 2_000L

    fun catalog(legacy: GameCatalog): GameCatalog = legacy.copy(
        version = VERSION,
        initial = legacy.initial.copy(moneyMinor = 5_000, dailyRentMinor = DAILY_RENT_MINOR),
        jobs = legacy.jobs.mapIndexed { index, job ->
            job.copy(
                basePayMinor = listOf(8_000L, 11_000L, 15_000L)[index],
                bonusCapMinor = listOf(2_000L, 3_000L, 5_000L)[index]
            )
        },
        products = legacy.products.map { it.copy(basePriceMinor = 500) },
        courses = legacy.courses.map { it.copy(priceMinor = 4_000) },
        scenarios = legacy.scenarios.map { it.copy(version = VERSION) }
    )

    /** Upgrades only the known local v1 scenario. In-flight contracts retain their quoted terms. */
    fun upgrade(session: GameSession): GameSession = if (
        session.catalogVersion == "training-1" && session.scenario.version == "training-1" &&
        session.scenario.id == "training-rus" && session.scenario.source == CatalogSource.TRAINING
    ) {
        session.copy(
            catalogVersion = VERSION,
            scenario = session.scenario.copy(version = VERSION),
            dailyRentMinor = DAILY_RENT_MINOR
        )
    } else {
        session
    }
}
