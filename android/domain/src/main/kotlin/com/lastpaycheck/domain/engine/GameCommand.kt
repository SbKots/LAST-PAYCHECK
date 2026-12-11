package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.GameCatalog
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.VehicleCatalog

internal sealed interface GameCommand {
    data class Work(
        val shiftId: String,
        val action: com.lastpaycheck.domain.model.WorkAction
    ) : GameCommand
    data class RedeemPromo(val campaign: com.lastpaycheck.domain.model.PromoCampaign) : GameCommand
    data class Bank(val action: com.lastpaycheck.domain.model.BankAction) : GameCommand
    data class Expansion(val action: com.lastpaycheck.domain.model.ExpansionAction) : GameCommand
    data class Vehicle(
        val action: VehicleAction,
        val catalog: VehicleCatalog? = null
    ) : GameCommand
    data class Buy(
        val catalog: GameCatalog,
        val productId: String,
        val quantity: Int,
        val quotedUnitPriceMinor: Long
    ) : GameCommand

    data class SelectJob(val catalog: GameCatalog, val jobId: String) : GameCommand
    data class StartShift(val catalog: GameCatalog, val jobId: String) : GameCommand
    data class MoveBox(val direction: Double) : GameCommand
    data class PlaceBox(val boxId: String, val zone: BoxCategory) : GameCommand
    data object FinishShift : GameCommand
    data class StartActivity(val catalog: GameCatalog?, val request: ActivityRequest) : GameCommand
}
