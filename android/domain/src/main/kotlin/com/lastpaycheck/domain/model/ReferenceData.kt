package com.lastpaycheck.domain.model

import java.math.BigDecimal

enum class ReferenceProvider { WORLD_BANK, CARS_BASE, ONET }
enum class ReferenceState { LIVE, DEMO, CACHED, FALLBACK, AUTH_REQUIRED, UNAVAILABLE }

data class InflationReference(val country: String, val year: Int, val annualPercent: BigDecimal)
data class CarReference(val id: String, val brand: String, val name: String, val year: Int?)
data class OccupationReference(val code: String, val title: String)
data class ReferenceStatus(
    val provider: ReferenceProvider,
    val state: ReferenceState,
    val fetchedAtMillis: Long?,
    val failure: String? = null
)
data class ReferenceData(
    val inflation: InflationReference,
    val cars: List<CarReference>,
    val occupations: List<OccupationReference>,
    val statuses: List<ReferenceStatus>
)
