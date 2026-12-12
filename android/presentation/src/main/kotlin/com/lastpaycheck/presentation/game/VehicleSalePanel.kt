package com.lastpaycheck.presentation.game

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.saleQuote
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import java.util.UUID

@Composable
internal fun VehicleSalePanel(session: GameSession, car: OwnedVehicle, game: MainViewModel) {
    val quote = session.saleQuote(car)
    var confirmation by rememberSaveable(car.purchaseId) { mutableStateOf(false) }
    val operation =
        rememberSaveable(car.purchaseId, quote.payoutMinor) { UUID.randomUUID().toString() }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    val enabled = !busy && !session.clock.isPaused && session.activeActivity == null &&
        session.vehicles.race == null
    LpCaption(stringResource(R.string.vehicle_sale_offer, gameMoney(quote.payoutMinor)))
    LpButton(
        stringResource(R.string.vehicle_sell),
        { confirmation = true },
        Modifier.fillMaxWidth().testTag("vehicle.sell.${car.definition.id}"),
        LpButtonStyle.Secondary,
        enabled
    )
    if (confirmation) {
        GameConfirmation(
            title = stringResource(R.string.vehicle_sell),
            message = vehicleName(car.definition.id) + "\n" + stringResource(
                R.string.vehicle_sale_breakdown, quote.condition,
                gameMoney(quote.marketMinor),
                gameMoney(quote.stockOfferMinor + quote.wearDiscountMinor),
                gameMoney(quote.wearDiscountMinor), gameMoney(quote.tuningResidualMinor),
                gameMoney(quote.payoutMinor)
            ) + if (session.vehicles.garage.size == 1) {
                "\n" + stringResource(R.string.vehicle_sale_last)
            } else {
                ""
            },
            action = stringResource(R.string.vehicle_sell),
            onDismiss = { confirmation = false },
            onConfirm = {
                confirmation = false
                if (enabled) {
                    game.vehicleAction(
                        VehicleAction.Sell(car.definition.id, quote.payoutMinor, car.purchaseId),
                        operation
                    )
                }
            }
        )
    }
}

@Composable
internal fun MarketPanel(session: GameSession) {
    session.market?.let { market ->
        SectionCard(stringResource(R.string.market_title)) {
            LpCaption(
                stringResource(
                    R.string.market_details,
                    gameDecimal(market.annualPercent),
                    market.year,
                    market.weeksApplied,
                    market.scale,
                    gameDecimal(java.math.BigDecimal.valueOf(market.price(1_000_000), 6), 4),
                    gameDecimal(
                        java.math.BigDecimal.valueOf(market.price(1_000_000) - 1_000_000, 4)
                    ),
                    7 - (session.clock.day - market.anchorDay) % 7
                )
            )
            LpCaption(
                stringResource(
                    if (market.source.startsWith(
                            "worldbank"
                        )
                    ) {
                        R.string.market_worldbank
                    } else {
                        R.string.market_training
                    }
                )
            )
        }
    }
}
