package com.lastpaycheck.presentation.game

import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.Course
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.GameCatalog
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.InitialConditions
import com.lastpaycheck.domain.model.Job
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.Product
import java.math.BigDecimal

internal object UiGameFixture {
    val scenario = EconomicScenario(
        "qa",
        "demo-1",
        "RUS",
        2026,
        BigDecimal.ZERO,
        CatalogSource.TRAINING
    )
    val session = GameSession(
        "navigation-qa",
        "demo-1",
        PlayerState(12_000, Needs.of(90, 90, 90, 100), "warehouse-helper"),
        scenario,
        100
    )
    val catalog = GameCatalog(
        "demo-1",
        CatalogSource.TRAINING,
        InitialConditions(12_000, session.player.needs, "warehouse-helper", 100),
        listOf(
            Job("warehouse-helper", "Helper", 0, 1, 400, 100, 40, 2),
            Job("warehouse-picker", "Picker", 1, 1, 600, 150, 40, 2),
            Job("warehouse-senior", "Senior", 2, 1, 800, 200, 40, 2)
        ),
        listOf(Product("meal", 100, 30, 10)),
        listOf(Course("course", 100, 1, 100)),
        listOf(scenario)
    )
}
