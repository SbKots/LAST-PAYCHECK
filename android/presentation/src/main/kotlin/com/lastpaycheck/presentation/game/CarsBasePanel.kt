package com.lastpaycheck.presentation.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.lastpaycheck.domain.model.ReferenceState
import com.lastpaycheck.domain.model.VehicleCatalog
import com.lastpaycheck.domain.model.VehicleIdentity
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption

internal val LocalVehicleIdentities = staticCompositionLocalOf<Map<String, VehicleIdentity>> {
    emptyMap()
}

@Composable
internal fun CarsBaseSource(catalog: VehicleCatalog, refresh: () -> Unit) {
    SectionCard("CarsBase") {
        CarsBaseStatus(catalog)
        LpCaption(stringResource(R.string.cars_stylized))
        if (catalog.identityRefreshFailed) LpCaption(stringResource(R.string.cars_retry_hint))
        LpButton(stringResource(R.string.reference_refresh), refresh)
    }
}

@Composable
internal fun CarsBaseStatus(catalog: VehicleCatalog) {
    LpCaption(
        stringResource(
            when (catalog.identitySource) {
                ReferenceState.DEMO -> R.string.cars_live_demo
                ReferenceState.CACHED -> R.string.cars_cached_demo
                else -> R.string.cars_bundled_demo
            }
        )
    )
}

@Composable
internal fun VehicleIdentityDetails(identity: VehicleIdentity?) {
    identity ?: return
    val body = when (identity.body) {
        "HATCHBACK_5_DOORS" -> R.string.vehicle_hatch
        "WAGON_5_DOORS" -> R.string.vehicle_wagon
        else -> R.string.vehicle_coupe
    }
    LpCaption(
        stringResource(
            R.string.cars_identity_details,
            stringResource(body),
            identity.doors,
            identity.modelYearFrom,
            identity.modelYearTo
        )
    )
    LpCaption("CarsBase: ${identity.modelId} · ${identity.configurationId}")
}
