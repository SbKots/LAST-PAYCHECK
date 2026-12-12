package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PaymentSource
import com.lastpaycheck.domain.model.VehicleAction
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.failure
import com.lastpaycheck.domain.model.flatMap
import com.lastpaycheck.domain.model.map
import com.lastpaycheck.domain.repository.VehicleCatalogRepository

class GetVehicleCatalogUseCase(private val repository: VehicleCatalogRepository) {
    suspend operator fun invoke(refresh: Boolean = false) =
        (if (refresh) repository.refresh() else repository.get()).flatMap {
            if (it.isValid()) DomainResult.Success(it) else failure(GameError.InvalidCatalog)
        }
}

/**
 * Purchases a catalog model through the durable operation-key boundary. Ownership, funds and current
 * activity are domain preconditions; replay returns a receipt instead of buying the model twice.
 */
class BuyVehicleUseCase(
    private val catalog: GetVehicleCatalogUseCase,
    private val coordinator: GameSessionCoordinator
) {
    suspend operator fun invoke(
        key: OperationKey,
        modelId: String,
        source: PaymentSource = PaymentSource.CASH,
        quotedPriceMinor: Long? = null
    ) = coordinator.submit(key) {
        if (modelId.isBlank()) {
            failure(GameError.InvalidInput("modelId"))
        } else {
            catalog().map {
                GameCommand.Vehicle(
                    VehicleAction.Buy(modelId, source, quotedPriceMinor),
                    it
                )
            }
        }
    }
}

class SelectActiveVehicleUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(key: OperationKey, modelId: String) = coordinator.submit(key) {
        if (modelId.isBlank()) {
            failure(GameError.InvalidInput("modelId"))
        } else {
            DomainResult.Success(GameCommand.Vehicle(VehicleAction.Select(modelId)))
        }
    }
}

/**
 * Requests an upgrade of an owned model and part. Domain rules derive the minor-unit price and
 * enforce the level cap; UI must not pre-subtract money or change the upgrade map.
 */
class UpgradeVehicleUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(
        key: OperationKey,
        modelId: String,
        part: VehicleUpgrade,
        source: PaymentSource = PaymentSource.CASH,
        quotedPriceMinor: Long? = null
    ) = coordinator.submit(key) {
        if (modelId.isBlank()) {
            failure(GameError.InvalidInput("modelId"))
        } else {
            DomainResult.Success(
                GameCommand.Vehicle(VehicleAction.Upgrade(modelId, part, source, quotedPriceMinor))
            )
        }
    }
}

/**
 * Repairs an owned vehicle using its domain-derived price. Cost, condition and journal changes
 * commit together; retry must reuse the operation key to avoid another charge.
 */
class RepairVehicleUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(
        key: OperationKey,
        modelId: String,
        quotedPriceMinor: Long? = null
    ) = coordinator.submit(key) {
        if (modelId.isBlank()) {
            failure(GameError.InvalidInput("modelId"))
        } else {
            DomainResult.Success(
                GameCommand.Vehicle(VehicleAction.Repair(modelId, quotedPriceMinor))
            )
        }
    }
}

/**
 * Starts an eligible catalog event and commits its entry fee with the active race. Reuse the key
 * when retrying; recreating a preparation screen must not submit another start command.
 */
class StartRaceUseCase(
    private val catalog: GetVehicleCatalogUseCase,
    private val coordinator: GameSessionCoordinator
) {
    suspend operator fun invoke(key: OperationKey, eventId: String) = coordinator.submit(key) {
        if (eventId.isBlank()) {
            failure(GameError.InvalidInput("eventId"))
        } else {
            catalog().map { GameCommand.Vehicle(VehicleAction.StartRace(eventId), it) }
        }
    }
}

/**
 * Submits steering (-1..1 lane delta) and braking for a specific active race identity. The engine
 * enforces steering cooldown and bounds independently of Canvas dimensions; stale races are failures.
 */
class DriveRaceUseCase(private val coordinator: GameSessionCoordinator) {
    suspend fun steer(key: OperationKey, raceId: String, normalized: Double) =
        coordinator.submit(key) {
            if (raceId.isBlank() || normalized !in -1.0..1.0) {
                failure(GameError.InvalidInput("steering"))
            } else {
                DomainResult.Success(GameCommand.Vehicle(VehicleAction.Steer(raceId, normalized)))
            }
        }

    suspend operator fun invoke(
        key: OperationKey,
        raceId: String,
        laneDelta: Int,
        braking: Boolean
    ) = coordinator.submit(key) {
        if (raceId.isBlank() || laneDelta !in -1..1) {
            failure(GameError.InvalidInput("raceInput"))
        } else {
            DomainResult.Success(
                GameCommand.Vehicle(VehicleAction.Drive(raceId, laneDelta, braking))
            )
        }
    }
}

/**
 * Finalizes the identified active race without a prize or entry-fee refund. Persisted damage remains;
 * reopening the resulting receipt must not finalize or charge the race again.
 */
class AbandonRaceUseCase(private val coordinator: GameSessionCoordinator) {
    suspend operator fun invoke(key: OperationKey, raceId: String) = coordinator.submit(key) {
        if (raceId.isBlank()) {
            failure(GameError.InvalidInput("raceId"))
        } else {
            DomainResult.Success(GameCommand.Vehicle(VehicleAction.Abandon(raceId)))
        }
    }
}
