package com.lastpaycheck.data.local

import com.lastpaycheck.domain.model.Activity
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CatalogSource
import com.lastpaycheck.domain.model.Course
import com.lastpaycheck.domain.model.CustomizationState
import com.lastpaycheck.domain.model.EconomicScenario
import com.lastpaycheck.domain.model.FinishReason
import com.lastpaycheck.domain.model.GameClock
import com.lastpaycheck.domain.model.GameEffect
import com.lastpaycheck.domain.model.GameEvent
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.Inventory
import com.lastpaycheck.domain.model.Job
import com.lastpaycheck.domain.model.Needs
import com.lastpaycheck.domain.model.PauseReason
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.Product
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.ShiftResult
import com.lastpaycheck.domain.model.TimedActivity
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class StoredNeeds(
    val satietyUnits: Long,
    val energyUnits: Long,
    val moodUnits: Long,
    val healthUnits: Long
)

private fun Needs.toStored() = StoredNeeds(
    satietyUnits = satietyUnits,
    energyUnits = energyUnits,
    moodUnits = moodUnits,
    healthUnits = healthUnits
)

private fun StoredNeeds.toDomain() = Needs(
    satietyUnits = satietyUnits,
    energyUnits = energyUnits,
    moodUnits = moodUnits,
    healthUnits = healthUnits
)

@Serializable
internal data class StoredPlayerState(
    val moneyMinor: Long,
    val needs: StoredNeeds,
    val selectedJobId: String,
    val rentDebtMinor: Long,
    val experience: Int,
    val taskRemainder: Int,
    val name: String = "",
    val age: Int = 25
)

private fun PlayerState.toStored() = StoredPlayerState(
    moneyMinor = moneyMinor,
    needs = needs.toStored(),
    selectedJobId = selectedJobId,
    rentDebtMinor = rentDebtMinor,
    experience = experience,
    taskRemainder = taskRemainder,
    name = name,
    age = age
)

private fun StoredPlayerState.toDomain() = PlayerState(
    moneyMinor = moneyMinor,
    needs = needs.toDomain(),
    selectedJobId = selectedJobId,
    rentDebtMinor = rentDebtMinor,
    experience = experience,
    taskRemainder = taskRemainder,
    name = name,
    age = age
)

@Serializable
internal data class StoredEconomicScenario(
    val id: String,
    val version: String,
    val country: String,
    val year: Int,
    val annualInflationPercent: String,
    val source: CatalogSource,
    val inflationSource: String = "training-fallback"
)

private fun EconomicScenario.toStored() = StoredEconomicScenario(
    id = id,
    version = version,
    country = country,
    year = year,
    annualInflationPercent = annualInflationPercent.toString(),
    source = source,
    inflationSource = inflationSource
)

private fun StoredEconomicScenario.toDomain() = EconomicScenario(
    id = id,
    version = version,
    country = country,
    year = year,
    annualInflationPercent = annualInflationPercent.toBigDecimal(),
    source = source,
    inflationSource = inflationSource
)

@Serializable
internal data class StoredGameClock(
    val gameMillis: Long,
    val pauseReasons: Set<PauseReason>,
    val fractionalRemainder: Int
)

private fun GameClock.toStored() = StoredGameClock(
    gameMillis = gameMillis,
    pauseReasons = pauseReasons,
    fractionalRemainder = fractionalRemainder
)

private fun StoredGameClock.toDomain() = GameClock(
    gameMillis = gameMillis,
    pauseReasons = pauseReasons,
    fractionalRemainder = fractionalRemainder
)

@Serializable
internal data class StoredGameEvent(
    val definitionId: String,
    val description: String,
    val occurredAt: Long,
    val moneyLostMinor: Long,
    val healthLost: Int,
    val durationGameMillis: Long,
    val extraWorkEnergyPerHour: Int
)

private fun GameEvent.toStored() = StoredGameEvent(
    definitionId = definitionId,
    description = description,
    occurredAt = occurredAt,
    moneyLostMinor = moneyLostMinor,
    healthLost = healthLost,
    durationGameMillis = durationGameMillis,
    extraWorkEnergyPerHour = extraWorkEnergyPerHour
)

private fun StoredGameEvent.toDomain() = GameEvent(
    definitionId = definitionId,
    description = description,
    occurredAt = occurredAt,
    moneyLostMinor = moneyLostMinor,
    healthLost = healthLost,
    durationGameMillis = durationGameMillis,
    extraWorkEnergyPerHour = extraWorkEnergyPerHour
)

@Serializable
internal data class StoredShiftResult(
    val correct: Int,
    val errors: Int,
    val workedGameMillis: Long,
    val wageMinor: Long,
    val debtPaidMinor: Long,
    val experienceGained: Int
)

private fun ShiftResult.toStored() = StoredShiftResult(
    correct = correct,
    errors = errors,
    workedGameMillis = workedGameMillis,
    wageMinor = wageMinor,
    debtPaidMinor = debtPaidMinor,
    experienceGained = experienceGained
)

private fun StoredShiftResult.toDomain() = ShiftResult(
    correct = correct,
    errors = errors,
    workedGameMillis = workedGameMillis,
    wageMinor = wageMinor,
    debtPaidMinor = debtPaidMinor,
    experienceGained = experienceGained
)

@Serializable
internal data class StoredJob(
    val id: String,
    val title: String,
    val requiredLevel: Int,
    val durationHours: Int,
    val basePayMinor: Long,
    val bonusCapMinor: Long,
    val plan: Int,
    val extraEnergyPerHour: Int
)

private fun Job.toStored() = StoredJob(
    id = id,
    title = title,
    requiredLevel = requiredLevel,
    durationHours = durationHours,
    basePayMinor = basePayMinor,
    bonusCapMinor = bonusCapMinor,
    plan = plan,
    extraEnergyPerHour = extraEnergyPerHour
)

private fun StoredJob.toDomain() = Job(
    id = id,
    title = title,
    requiredLevel = requiredLevel,
    durationHours = durationHours,
    basePayMinor = basePayMinor,
    bonusCapMinor = bonusCapMinor,
    plan = plan,
    extraEnergyPerHour = extraEnergyPerHour
)

@Serializable
internal data class StoredProduct(
    val id: String,
    val basePriceMinor: Long,
    val satietyGain: Int,
    val durationMinutes: Int
)

private fun Product.toStored() = StoredProduct(
    id = id,
    basePriceMinor = basePriceMinor,
    satietyGain = satietyGain,
    durationMinutes = durationMinutes
)

private fun StoredProduct.toDomain() = Product(
    id = id,
    basePriceMinor = basePriceMinor,
    satietyGain = satietyGain,
    durationMinutes = durationMinutes
)

@Serializable
internal data class StoredCourse(
    val id: String,
    val priceMinor: Long,
    val durationHours: Int,
    val experienceGain: Int
)

private fun Course.toStored() = StoredCourse(
    id = id,
    priceMinor = priceMinor,
    durationHours = durationHours,
    experienceGain = experienceGain
)

private fun StoredCourse.toDomain() = Course(
    id = id,
    priceMinor = priceMinor,
    durationHours = durationHours,
    experienceGain = experienceGain
)

@Serializable
internal data class StoredWarehouseBox(
    val id: String,
    val category: BoxCategory
)

private fun WarehouseBox.toStored() = StoredWarehouseBox(
    id = id,
    category = category
)

private fun StoredWarehouseBox.toDomain() = WarehouseBox(
    id = id,
    category = category
)

/**
 * Serialization schema separate from domain models. Defaults preserve older valid snapshots; decoding
 * and validation must complete before a snapshot can be used or promoted to the latest slot.
 */
@Serializable
internal data class StoredGameSession(
    val id: String,
    val catalogVersion: String,
    val player: StoredPlayerState,
    val scenario: StoredEconomicScenario,
    val dailyRentMinor: Long,
    val revision: Long,
    val clock: StoredGameClock,
    val inventory: Map<String, Int>,
    val activeActivity: StoredActivity?,
    val status: SessionStatus,
    val finishReason: FinishReason?,
    val lastRentDay: Long,
    val workMillis: Long,
    val randomState: Long,
    val events: List<StoredGameEvent>,
    val lastShiftResult: StoredShiftResult?,
    val vehicles: StoredVehicles = StoredVehicles(),
    val expansion: StoredExpansion = StoredExpansion(),
    val customization: StoredCustomization = StoredCustomization(),
    val bank: StoredBank = StoredBank(),
    val workRecords: StoredWorkRecords = StoredWorkRecords(),
    val lastPuzzleResult: StoredPuzzleResult? = null,
    val redeemedPromos: Set<String> = emptySet(),
    val market: StoredMarket? = null,
    val wageIndexation: StoredWageIndexation? = null
)

@Serializable
internal data class StoredWageIndexation(val period: Long, val factor: String)

internal fun GameSession.toStored() = StoredGameSession(
    wageIndexation = wageIndexation?.let {
        StoredWageIndexation(
            it.period,
            it.factor.toPlainString()
        )
    },
    market = market?.let {
        StoredMarket(
            it.anchorDay,
            it.annualPercent.toString(),
            it.source,
            it.year,
            it.legacyDays,
            it.weeksApplied,
            it.scale
        )
    },
    bank = bank.toStoredBank(),
    workRecords = workRecords.toStoredRecords(),
    lastPuzzleResult = lastPuzzleResult?.toStoredResult(),
    redeemedPromos = redeemedPromos,
    id = id,
    catalogVersion = catalogVersion,
    player = player.toStored(),
    scenario = scenario.toStored(),
    dailyRentMinor = dailyRentMinor,
    revision = revision,
    clock = clock.toStored(),
    inventory = inventory.quantities,
    activeActivity = activeActivity?.toStored(),
    status = status,
    finishReason = finishReason,
    lastRentDay = lastRentDay,
    workMillis = workMillis,
    randomState = randomState,
    events = events.map(GameEvent::toStored),
    lastShiftResult = lastShiftResult?.toStored(),
    vehicles = vehicles.toStoredVehicles(),
    customization = StoredCustomization(
        customization.owned,
        customization.layout,
        customization.character,
        customization.cars,
        customization.finishes
    ),
    expansion = StoredExpansion(
        expansion.metrics,
        expansion.claimedQuests,
        expansion.achievements,
        expansion.lastGiftDay,
        expansion.lastGiftReward
    )
)

internal fun StoredGameSession.toDomain() = GameSession(
    wageIndexation = wageIndexation?.let {
        com.lastpaycheck.domain.model.WageIndexation(it.period, it.factor.toBigDecimal())
    },
    market = market?.let {
        com.lastpaycheck.domain.model.MarketState(
            it.anchorDay,
            it.annualPercent.toBigDecimal(),
            it.source,
            it.year,
            it.legacyDays,
            it.weeksApplied,
            it.scale
        )
    },
    bank = bank.toBank(),
    workRecords = workRecords.toWorkRecords(),
    lastPuzzleResult = lastPuzzleResult?.toResult(),
    redeemedPromos = redeemedPromos,
    id = id,
    catalogVersion = catalogVersion,
    player = player.toDomain(),
    scenario = scenario.toDomain(),
    dailyRentMinor = dailyRentMinor,
    revision = revision,
    clock = clock.toDomain(),
    inventory = Inventory(inventory),
    activeActivity = activeActivity?.toDomain(),
    status = status,
    finishReason = finishReason,
    lastRentDay = lastRentDay,
    workMillis = workMillis,
    randomState = randomState,
    events = events.map(StoredGameEvent::toDomain),
    lastShiftResult = lastShiftResult?.toDomain(),
    vehicles = vehicles.toVehicleProgress(),
    customization = CustomizationState(
        customization.owned,
        customization.layout,
        customization.character,
        customization.cars,
        customization.finishes
    ),
    expansion = com.lastpaycheck.domain.model.ExpansionProgress(
        expansion.metrics,
        expansion.claimedQuests,
        expansion.achievements,
        expansion.lastGiftDay,
        expansion.lastGiftReward
    )
)

@Serializable
internal sealed interface StoredActivity {
    @Serializable
    @SerialName("work")
    data class Work(
        val id: String,
        val job: StoredJob,
        val selectedBox: StoredWarehouseBox,
        val remainingGameMillis: Long,
        val correct: Int,
        val errors: Int,
        val processedBoxIds: Set<String>,
        val boxPosition: Double,
        val targetBoxes: Int = job.plan,
        val compact: Boolean = false,
        val boxReadyAtGameMillis: Long = 0,
        val work: StoredWorkProgress = StoredWorkProgress(),
        val wageFactor: String = "1"
    ) : StoredActivity

    @Serializable
    @SerialName("food")
    data class Food(
        val id: String,
        val product: StoredProduct,
        val remainingGameMillis: Long
    ) : StoredActivity

    @Serializable
    @SerialName("sleep")
    data class Sleep(val id: String, val remainingGameMillis: Long) : StoredActivity

    @Serializable
    @SerialName("rest")
    data class Rest(val id: String, val remainingGameMillis: Long) : StoredActivity

    @Serializable
    @SerialName("puzzle")
    data class Puzzle(
        val id: String,
        val board: StoredMatchBoard,
        val remainingGameMillis: Long
    ) : StoredActivity

    @Serializable
    @SerialName("course")
    data class Course(
        val id: String,
        val course: StoredCourse,
        val remainingGameMillis: Long
    ) : StoredActivity
}

private fun Activity.toStored(): StoredActivity = when (this) {
    is WorkShift -> StoredActivity.Work(
        id,
        job.toStored(),
        selectedBox.toStored(),
        remainingGameMillis,
        correct,
        errors,
        processedBoxIds,
        boxPosition,
        targetBoxes,
        compact,
        boxReadyAtGameMillis,
        work.toStoredWork(),
        wageFactor.toPlainString()
    )
    is TimedActivity.Food -> StoredActivity.Food(id, product.toStored(), remainingGameMillis)
    is TimedActivity.Sleep -> StoredActivity.Sleep(id, remainingGameMillis)
    is TimedActivity.Rest -> StoredActivity.Rest(id, remainingGameMillis)
    is TimedActivity.Puzzle -> StoredActivity.Puzzle(
        id,
        board.toStoredPuzzle(),
        remainingGameMillis
    )
    is TimedActivity.Course -> StoredActivity.Course(id, course.toStored(), remainingGameMillis)
}

private fun StoredActivity.toDomain(): Activity = when (this) {
    is StoredActivity.Work -> WorkShift(
        id,
        job.toDomain(),
        selectedBox.toDomain(),
        remainingGameMillis,
        correct,
        errors,
        processedBoxIds,
        boxPosition,
        targetBoxes,
        compact,
        boxReadyAtGameMillis,
        work.toWork(),
        wageFactor.toBigDecimal()
    )
    is StoredActivity.Food -> TimedActivity.Food(id, product.toDomain(), remainingGameMillis)
    is StoredActivity.Sleep -> TimedActivity.Sleep(id, remainingGameMillis)
    is StoredActivity.Rest -> TimedActivity.Rest(id, remainingGameMillis)
    is StoredActivity.Puzzle -> TimedActivity.Puzzle(id, board.toPuzzle(), remainingGameMillis)
    is StoredActivity.Course -> TimedActivity.Course(id, course.toDomain(), remainingGameMillis)
}

@Serializable
internal sealed interface StoredEffect {
    @Serializable
    @SerialName("applied")
    data object Applied : StoredEffect

    @Serializable
    @SerialName("purchase")
    data class Purchase(
        val productId: String,
        val quantity: Int,
        val costMinor: Long
    ) : StoredEffect

    @Serializable
    @SerialName("placement")
    data class Placement(
        val correct: Boolean,
        val expected: BoxCategory? = null,
        val actual: BoxCategory? = null
    ) : StoredEffect

    @Serializable
    @SerialName("shift")
    data class Shift(val result: StoredShiftResult) : StoredEffect
}

internal fun GameEffect.toStored(): StoredEffect = when (this) {
    GameEffect.Applied -> StoredEffect.Applied
    is GameEffect.Purchase -> StoredEffect.Purchase(productId, quantity, costMinor)
    is GameEffect.Placement -> StoredEffect.Placement(correct, expected, actual)
    is GameEffect.ShiftFinished -> StoredEffect.Shift(result.toStored())
}

internal fun StoredEffect.toDomain(): GameEffect = when (this) {
    StoredEffect.Applied -> GameEffect.Applied
    is StoredEffect.Purchase -> GameEffect.Purchase(productId, quantity, costMinor)
    is StoredEffect.Placement -> GameEffect.Placement(correct, expected, actual)
    is StoredEffect.Shift -> GameEffect.ShiftFinished(result.toDomain())
}

@Serializable
internal data class StoredExpansion(
    val metrics: Map<String, Long> = emptyMap(),
    val claimedQuests: Set<String> = emptySet(),
    val achievements: Map<String, Long> = emptyMap(),
    val lastGiftDay: Long = -1,
    val lastGiftReward: String = ""
)

@Serializable
internal data class StoredCustomization(
    val owned: Set<String> = CustomizationState().owned,
    val layout: Map<Int, String> = CustomizationState().layout,
    val character: Map<String, String> = CustomizationState().character,
    val cars: Map<String, Map<String, String>> = emptyMap(),
    val finishes: Map<String, String> = CustomizationState().finishes
)

@kotlinx.serialization.Serializable
internal data class StoredMarket(
    val anchorDay: Long,
    val annualPercent: String,
    val source: String,
    val year: Int,
    val legacyDays: Long,
    val weeksApplied: Long,
    val scale: Int
)
