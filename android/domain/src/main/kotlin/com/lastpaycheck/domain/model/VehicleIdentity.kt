package com.lastpaycheck.domain.model

/** Verified CarsBase labels; gameplay prices and physics remain in VehicleDefinition. */
data class VehicleIdentity(
    val modelId: String,
    val configurationId: String,
    val brand: String,
    val model: String,
    val body: String,
    val doors: Int,
    val modelYearFrom: Int,
    val modelYearTo: Int
) {
    val displayName get() = "$brand $model"
    fun isValid() = modelId.isNotBlank() && configurationId.isNotBlank() &&
        brand.isNotBlank() && model.isNotBlank() && body.isNotBlank() && doors in 2..5 &&
        modelYearFrom in 1886..2100 && modelYearTo in modelYearFrom..2100
}
