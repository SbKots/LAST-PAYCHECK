package com.lastpaycheck.data.simulation

import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.data.providers.DefaultReferenceDataRepository
import com.lastpaycheck.data.providers.ReferenceCache
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.CharacterCreation
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.QuickQuests
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.StyleCatalog
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleUpgrade
import com.lastpaycheck.domain.model.WorkAction
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.domain.model.marketPrice
import com.lastpaycheck.domain.model.repairCost
import com.lastpaycheck.domain.model.saleQuote
import com.lastpaycheck.domain.model.upgradeCost
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.usecase.BankUseCase
import com.lastpaycheck.domain.usecase.BuyProductUseCase
import com.lastpaycheck.domain.usecase.BuyVehicleUseCase
import com.lastpaycheck.domain.usecase.ContinueGameUseCase
import com.lastpaycheck.domain.usecase.DriveRaceUseCase
import com.lastpaycheck.domain.usecase.ExpansionUseCase
import com.lastpaycheck.domain.usecase.GetGameStatisticsUseCase
import com.lastpaycheck.domain.usecase.GetVehicleCatalogUseCase
import com.lastpaycheck.domain.usecase.PlaceBoxUseCase
import com.lastpaycheck.domain.usecase.QuoteProductUseCase
import com.lastpaycheck.domain.usecase.RepairVehicleUseCase
import com.lastpaycheck.domain.usecase.SaveProgressUseCase
import com.lastpaycheck.domain.usecase.SellVehicleUseCase
import com.lastpaycheck.domain.usecase.StartActivityUseCase
import com.lastpaycheck.domain.usecase.StartNewGameUseCase
import com.lastpaycheck.domain.usecase.StartRaceUseCase
import com.lastpaycheck.domain.usecase.StartShiftUseCase
import com.lastpaycheck.domain.usecase.UpdateGameTimeUseCase
import com.lastpaycheck.domain.usecase.UpgradeVehicleUseCase
import com.lastpaycheck.domain.usecase.WorkScenarioUseCase
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongGameSimulationTest {
    @Test fun economicalPlayerSurvivesSixtyDays() = runBlocking { simulate("economical") }

    @Test fun activeWorkerSurvivesSixtyDays() = runBlocking { simulate("worker") }

    @Test fun carEnthusiastBuysRacesRepairsSellsAndRebuys() = runBlocking { simulate("cars") }

    @Test fun borrowerSurvivesArrearsAndStartsRepayment() = runBlocking { simulate("arrears") }

    private suspend fun simulate(profile: String) {
        val references = DefaultReferenceDataRepository(
            object : ReferenceCache {
                override fun read(): String? = null
                override fun write(text: String) = Unit
            },
            File("src/main/assets/providers/worldbank.json").readText(),
            File("src/main/assets/providers/cars-demo.json").readText(),
            { null }
        )
        val catalogRepository = TrainingGameCatalogRepository(references)
        val catalog = catalogRepository.get().value()
        val vehicleCatalog = GetVehicleCatalogUseCase(DemoVehicleCatalogRepository())
        val vehicles = vehicleCatalog().value()
        val store = SimulationStore()
        var now = 0L
        var coordinator = GameSessionCoordinator(GameEngine(), store) { now }
        val initial = StartNewGameUseCase(catalogRepository, coordinator)(
            "simulation-$profile",
            "training-rus",
            catalog.version,
            character = CharacterCreation("Mira", if (profile == "worker") 34 else 25)
        ).value()
        assertEquals(5000L, initial.player.moneyMinor)
        var sequence = 0
        fun key() = OperationKey(initial.id, "$profile-${sequence++}")
        fun state() = checkNotNull(coordinator.session.value)
        suspend fun bank(action: BankAction) = BankUseCase(coordinator)(key(), action).value()
        suspend fun expansion(action: ExpansionAction) =
            ExpansionUseCase(coordinator)(key(), action).value()
        val rows = StringBuilder(
            "profile,day,cash,bank,debt,rentDebt,xp,job,satiety,energy,mood,health," +
                "wages,rewards,food,rent,learning,cars,repair,interest,sale,index,wageFactor," +
                "late,quests,achievements,raceIncome,upgrades,furniture,loanReceived,principal\n"
        )
        var reported = 0L
        val restored = mutableSetOf<Long>()
        var learned = false
        var loanTaken = false
        var repaid = false
        var bought = false
        var sold = false
        var rebought = false
        var raced = false
        var upgraded = false
        var renovated = false
        var gift = false
        var jobs = mutableSetOf<String>()
        var repaired = false
        var ledgerOffset = 0
        var reached = false
        val output = File(System.getenv("LP23_QA_OUTPUT") ?: "build/reports/gameplay23")
        output.mkdirs()
        for (second in 0 until 90_000) {
            var s = state()
            if (s.activeActivity == null && s.vehicles.race == null) {
                if (!gift) {
                    val operation = key()
                    val action = ExpansionAction.OpenGift(20798)
                    ExpansionUseCase(coordinator)(operation, action).value()
                    val after = state().player
                    ExpansionUseCase(coordinator)(operation, action).value()
                    assertEquals(after, state().player)
                    assertTrue(ExpansionUseCase(coordinator)(key(), action) is DomainResult.Failure)
                    gift = true
                }
                for (quest in QuickQuests.all) {
                    val progress = state().expansion
                    if (quest.id !in progress.claimedQuests &&
                        progress.count(quest.metric) >= quest.target
                    ) {
                        val operation = key()
                        val action = ExpansionAction.ClaimQuest(quest.id)
                        ExpansionUseCase(coordinator)(operation, action).value()
                        val money = state().player.moneyMinor
                        ExpansionUseCase(coordinator)(operation, action).value()
                        assertEquals(money, state().player.moneyMinor)
                        assertTrue(
                            ExpansionUseCase(coordinator)(key(), action) is DomainResult.Failure
                        )
                    }
                }
                s = state()
                if (profile == "arrears" && !loanTaken) {
                    bank(BankAction.Open)
                    bank(BankAction.Borrow(30000, 4, state().bank.rateBps))
                    bank(BankAction.Withdraw(30000))
                    loanTaken = true
                }
                if (profile == "cars" && s.clock.day >= 8 && !loanTaken) {
                    bank(BankAction.Open)
                    bank(BankAction.Borrow(80000, 4, state().bank.rateBps))
                    bank(BankAction.Withdraw(80000))
                    loanTaken = true
                }
                if (profile == "cars" && loanTaken) {
                    val due = state().bank.activeLoan?.payments?.firstOrNull { it.remaining > 0 }
                    if (due != null && state().bank.balanceMinor < due.remaining &&
                        state().player.moneyMinor > due.remaining + 10000
                    ) {
                        bank(BankAction.Deposit(due.remaining - state().bank.balanceMinor))
                    }
                }
                if (profile == "arrears" && state().clock.day >= 17 && !repaid &&
                    state().player.moneyMinor > 30000
                ) {
                    bank(BankAction.Deposit(20000))
                    bank(BankAction.Repay(minOf(15000, state().bank.balanceMinor)))
                    repaid = true
                }
                s = state()
                val needs = s.player.needs
                when {
                    needs.satiety < 65 -> {
                        val product = catalog.products.first()
                        if (s.inventory.quantity(product.id) == 0) {
                            val quote = QuoteProductUseCase(
                                catalogRepository,
                                coordinator
                            )(product.id).value()
                            BuyProductUseCase(catalogRepository, coordinator)(
                                key(),
                                product.id,
                                1,
                                quote.unitPriceMinor
                            ).value()
                        }
                        StartActivityUseCase(catalogRepository, coordinator)(
                            key(),
                            ActivityRequest.Food(product.id)
                        ).value()
                    }
                    needs.energy < (
                        if (s.player.level >= 2 && profile != "economical") {
                            65
                        } else {
                            if (s.player.level >= 1 && profile != "economical") 55 else 45
                        }
                        ) ->
                        StartActivityUseCase(
                            catalogRepository,
                            coordinator
                        )(key(), ActivityRequest.Sleep).value()
                    needs.mood < 45 -> StartActivityUseCase(
                        catalogRepository,
                        coordinator
                    )(key(), ActivityRequest.Rest).value()
                    !learned && s.clock.day >= 3 && s.player.moneyMinor > 7000 -> {
                        StartActivityUseCase(
                            catalogRepository,
                            coordinator
                        )(key(), ActivityRequest.Course("logistics")).value()
                        learned = true
                    }
                    profile == "cars" && s.clock.day >= 8 && !bought &&
                        s.player.moneyMinor >
                        s.marketPrice(vehicles.vehicles.first().priceMinor) + 10000 -> {
                        BuyVehicleUseCase(vehicleCatalog, coordinator)(key(), "city-hatch").value()
                        bought = true
                    }
                    bought && !raced && s.vehicles.garage.isNotEmpty() -> {
                        StartRaceUseCase(
                            vehicleCatalog,
                            coordinator
                        )(key(), "night-standard").value()
                    }
                    raced && !repaired &&
                        s.vehicles.activeVehicle?.condition?.let { it < 100 } == true &&
                        s.player.moneyMinor > s.repairCost(s.vehicles.activeVehicle!!) + 5000 -> {
                        RepairVehicleUseCase(coordinator)(key(), "city-hatch").value()
                        repaired = true
                    }
                    bought && raced && !upgraded && s.clock.day >= 15 &&
                        s.player.moneyMinor > s.upgradeCost(
                            s.vehicles.activeVehicle!!, VehicleUpgrade.ENGINE
                        ) + 10000 -> {
                        UpgradeVehicleUseCase(
                            coordinator
                        )(key(), "city-hatch", VehicleUpgrade.ENGINE).value()
                        upgraded = true
                    }
                    profile == "cars" && bought && !sold && s.clock.day >= 17 && upgraded -> {
                        val car = s.vehicles.activeVehicle!!
                        SellVehicleUseCase(
                            coordinator
                        )(
                            key(),
                            car.definition.id,
                            s.saleQuote(car).payoutMinor,
                            car.purchaseId
                        ).value()
                        sold = true
                    }
                    sold && !rebought && s.clock.day >= 18 &&
                        s.player.moneyMinor >
                        s.marketPrice(vehicles.vehicles.first().priceMinor) + 5000 -> {
                        BuyVehicleUseCase(vehicleCatalog, coordinator)(key(), "city-hatch").value()
                        rebought = true
                    }
                    !renovated && s.clock.day >= 15 && s.player.moneyMinor > 20000 -> {
                        val item = StyleCatalog.find("wall_mint")!!
                        if (!StyleCatalog.owns(s.customization, item)) {
                            expansion(ExpansionAction.Customize(CustomizationAction.Buy(item.id)))
                        }
                        expansion(ExpansionAction.Customize(CustomizationAction.Equip(item.id)))
                        renovated = true
                    }
                    else -> {
                        val job = if (profile == "economical") {
                            catalog.jobs.first()
                        } else {
                            catalog.jobs.last { it.requiredLevel <= s.player.level }
                        }
                        StartShiftUseCase(catalogRepository, coordinator)(key(), job.id).value()
                        jobs.add(job.id)
                    }
                }
            }
            s = state()
            val shift = s.activeActivity as? WorkShift
            if (shift != null && (profile != "economical" || second % 2 == 0) &&
                s.clock.gameMillis >= shift.boxReadyAtGameMillis
            ) {
                val order = shift.work.picking
                if (order != null) {
                    val missing = order.required.entries.firstOrNull {
                        (order.basket[it.key] ?: 0) < it.value
                    }
                    val action = if (missing == null) {
                        WorkAction.ConfirmOrder(order.id)
                    } else {
                        WorkAction.Pick(order.id, missing.key, 1)
                    }
                    WorkScenarioUseCase(coordinator)(key(), shift.id, action).value()
                } else if (shift.work.flows?.lanes?.all { it.isEmpty() } != true) {
                    val flows = shift.work.flows
                    if (flows != null) {
                        val lane = flows.lanes.indices.filter { flows.lanes[it].isNotEmpty() }
                            .maxBy { flows.lanes[it].size }
                        WorkScenarioUseCase(
                            coordinator
                        )(key(), shift.id, WorkAction.SelectFlow(lane)).value()
                    }
                    val current = state().activeActivity as WorkShift
                    PlaceBoxUseCase(
                        coordinator
                    )(key(), current.selectedBox.id, current.selectedBox.category).value()
                }
            }
            val race = state().vehicles.race
            if (race != null) {
                val obstacle = race.definition.obstacles.firstOrNull {
                    it.distanceMeters > race.distanceMeters
                }
                val allowOneHit = race.collisions == 0 && race.distanceMeters < 250
                val target = if (obstacle != null &&
                    obstacle.distanceMeters - race.distanceMeters < 90
                ) {
                    if (allowOneHit) obstacle.lane else (obstacle.lane + 1) % 3
                } else {
                    race.lane
                }
                DriveRaceUseCase(coordinator).steer(key(), race.id, target - 1.0).value()
            }
            now += 1000
            UpdateGameTimeUseCase(coordinator)().value()
            s = state()
            if (s.vehicles.completed > 0) raced = true
            assertEquals("$profile second=$second", SessionStatus.ACTIVE, s.status)
            assertTrue("$profile snapshot", s.isValid())
            assertEquals(
                initial.player.moneyMinor + store.records.sumOf { it.amountMinor },
                s.bank.totalFunds(s.player.moneyMinor)
            )
            val completedDay = s.clock.day - 1
            if (completedDay > reported) {
                val records = store.records.drop(ledgerOffset)
                fun amount(category: TransactionCategory) =
                    records.filter { it.category == category }.sumOf { it.amountMinor }
                val n = s.player.needs
                rows.append(
                    listOf(
                        profile, completedDay, s.player.moneyMinor, s.bank.balanceMinor,
                        s.bank.debtMinor, s.player.rentDebtMinor, s.player.experience,
                        s.player.selectedJobId,
                        n.satiety.toInt(), n.energy.toInt(), n.mood.toInt(), n.health.toInt(),
                        amount(TransactionCategory.WAGE), amount(TransactionCategory.REWARD),
                        -amount(TransactionCategory.PURCHASE), -amount(TransactionCategory.RENT),
                        -amount(
                            TransactionCategory.COURSE
                        ),
                        -amount(TransactionCategory.CAR_PURCHASE),
                        -amount(
                            TransactionCategory.CAR_REPAIR
                        ),
                        -amount(TransactionCategory.LOAN_INTEREST),
                        amount(
                            TransactionCategory.CAR_SALE
                        ),
                        s.market!!.price(1_000_000) / 1_000_000.0,
                        s.wageIndexation!!.factor.toPlainString(),
                        s.bank.latePayments, s.expansion.claimedQuests.size,
                        s.expansion.achievements.size,
                        amount(TransactionCategory.RACE_PRIZE),
                        -amount(TransactionCategory.CAR_UPGRADE),
                        -amount(TransactionCategory.FURNITURE),
                        amount(TransactionCategory.LOAN_RECEIVED),
                        -amount(TransactionCategory.LOAN_PRINCIPAL)
                    ).joinToString(",")
                ).append('\n')
                ledgerOffset = store.records.size
                reported = completedDay
                File(output, "simulation-$profile.csv").writeText(rows.toString())
                if (completedDay in setOf(7L, 14L, 21L, 30L, 60L)) {
                    SaveProgressUseCase(coordinator)().value()
                    File(
                        output,
                        "simulation-$profile-$completedDay.json"
                    ).writeText(store.snapshotJson)
                    val before = store.load(CheckpointChoice.LATEST).value()
                    coordinator = GameSessionCoordinator(GameEngine(), store) { now }
                    val after = ContinueGameUseCase(coordinator)().value()
                    assertEquals(before.player, after.player)
                    assertEquals(before.market, after.market)
                    assertEquals(before.wageIndexation, after.wageIndexation)
                    assertEquals(before.vehicles, after.vehicles)
                    assertEquals(before.bank, after.bank)
                    restored.add(completedDay)
                    println(
                        "GAME23,$profile,$completedDay,${s.player.moneyMinor}," +
                            "${s.bank.balanceMinor},${s.bank.debtMinor}," +
                            "${s.player.level},${s.bank.latePayments}"
                    )
                }
                if (completedDay >= 60) {
                    reached = true
                    break
                }
            }
        }
        File(output, "simulation-$profile.csv").writeText(rows.toString())
        val final = state()
        assertTrue("$profile reached 60 days", reached)
        assertEquals(setOf(7L, 14L, 21L, 30L, 60L), restored)
        assertTrue(learned)
        assertTrue(renovated)
        assertTrue(GetGameStatisticsUseCase(store)() is DomainResult.Success)
        if (profile != "economical") assertEquals(3, jobs.size)
        if (profile == "cars") {
            assertTrue(
                "bought=$bought raced=$raced repaired=$repaired upgraded=$upgraded " +
                    "sold=$sold rebought=$rebought",
                bought && raced && repaired && upgraded && sold && rebought
            )
            assertTrue(final.vehicles.history.any { it.rewardMinor > 0 })
            assertTrue(final.bank.onTimePayments > 0)
        }
        if (profile == "arrears") {
            assertTrue(final.bank.latePayments > 0)
            assertTrue(repaid)
        }
    }

    private fun <T> DomainResult<T>.value(): T {
        check(this is DomainResult.Success) { toString() }
        return value
    }
}
