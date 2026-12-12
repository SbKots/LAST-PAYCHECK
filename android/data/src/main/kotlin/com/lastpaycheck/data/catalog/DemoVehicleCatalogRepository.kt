package com.lastpaycheck.data.catalog

import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.RaceDefinition
import com.lastpaycheck.domain.model.RaceObstacle
import com.lastpaycheck.domain.model.RacePickup
import com.lastpaycheck.domain.model.RaceStyle
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleDefinition
import com.lastpaycheck.domain.repository.VehicleCatalogRepository

class DemoVehicleCatalogRepository : VehicleCatalogRepository {
    override suspend fun get() = DomainResult.Success(
        VehicleCatalog(
            "demo-1+tracks-3+economy-2",
            listOf(
                VehicleDefinition("city-hatch", 150000, 140, 3.0, 0.7, 40, 6.0, 10),
                VehicleDefinition("family-wagon", 320000, 160, 3.0, 0.7, 50, 7.5, 10),
                VehicleDefinition("sport-coupe", 700000, 200, 3.0, 0.7, 60, 10.0, 10)
            ),
            listOf(
                track("night-standard", 1200, 120, 90, 0, 1500, 20, 0, RaceStyle.NIGHT),
                track("city-circuit", 3600, 240, 100, 500, 4000, 40, 1, RaceStyle.CITY),
                track("industrial-run", 6000, 300, 125, 2000, 9000, 60, 2, RaceStyle.INDUSTRIAL),
                RaceDefinition(
                    "courier-dash", 700, 40, 0, 2000, 30,
                    (0..4).map { RaceObstacle(150 + it * 100, (it + 1) % 3) },
                    (0..4).map { RacePickup("dash-$it", 100 + it * 100, it % 3) },
                    20, 110, 3, 0, RaceStyle.CITY, requiredPickups = 5
                ),
                RaceDefinition(
                    "precision-run", 1100, 90, 200, 2800, 40,
                    (0..5).map { RaceObstacle(180 + it * 150, (it + 1) % 3) },
                    (0..5).map { RacePickup("precision-$it", 110 + it * 150, it % 3) },
                    30, 95, 3, 1, RaceStyle.INDUSTRIAL,
                    requiredClean = true, requiredStreak = 3, requiredSteers = 3
                )
            )
        )
    )
}

private fun track(
    id: String,
    length: Int,
    limit: Int,
    speed: Int,
    fee: Long,
    prize: Long,
    token: Long,
    wins: Long,
    style: RaceStyle
): RaceDefinition {
    val barriers = mutableListOf<RaceObstacle>()
    val pickups = mutableListOf<RacePickup>()
    var distance = 0
    var index = 0
    while (true) {
        val gap = when (style) {
            RaceStyle.NIGHT -> 150
            RaceStyle.CITY -> if (distance < length / 2) 140 else 115
            RaceStyle.INDUSTRIAL -> when {
                distance < length / 3 -> 140
                distance < length * 2 / 3 -> 110
                else -> 90
            }
        }
        val next = distance + gap
        if (next >= length) break
        val lane = listOf(1, 0, 2, 0, 1, 2, 1)[index % 7]
        barriers += RaceObstacle(next, lane)
        pickups += RacePickup("$id-token-$index", distance + gap / 2, (lane + 1 + index % 2) % 3)
        distance = next
        index++
    }
    return RaceDefinition(
        id, length, limit, fee, prize, 30, barriers, pickups, token, speed,
        if (style == RaceStyle.NIGHT) 3 else if (style == RaceStyle.CITY) 4 else 5,
        wins, style, if (style == RaceStyle.NIGHT) 0 else if (style == RaceStyle.CITY) 3 else 8
    )
}
