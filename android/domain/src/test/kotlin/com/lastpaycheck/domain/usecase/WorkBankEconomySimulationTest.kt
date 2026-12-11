package com.lastpaycheck.domain.usecase

import com.lastpaycheck.domain.engine.GameCommand
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.PricePolicy
import com.lastpaycheck.domain.model.ActivityRequest
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CustomizationAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.ExpansionProgress
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.ProgressionEconomy
import com.lastpaycheck.domain.model.QuickQuests
import com.lastpaycheck.domain.model.SessionStatus
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.WorkBankEconomy
import com.lastpaycheck.domain.model.WorkShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkBankEconomySimulationTest {
    @Test fun eightDeterministicProfilesCoverSessionHorizonsAndThirtyGameDays() {
        listOf(
            "novice",
            "average",
            "expert",
            "veteran",
            "perfect",
            "borrower",
            "arrears",
            "no-credit"
        ).forEach(::simulate)
    }

    private fun simulate(profile: String) {
        val ids = listOf("warehouse-helper", "warehouse-picker", "warehouse-senior")
        val legacy = sampleCatalog("training-1", inflation = "5").let {
            it.copy(
                jobs = it.jobs.mapIndexed { index, job -> job.copy(id = ids[index]) },
                initial = it.initial.copy(jobId = ids.first()),
                courses = it.courses.map { course -> course.copy(durationHours = 2) }
            )
        }
        val catalog = WorkBankEconomy.catalog(ProgressionEconomy.catalog(legacy))
        var session = sampleSession(catalog).let {
            it.copy(
                player = it.player.copy(selectedJobId = ids.first()),
                expansion = if (profile == "veteran") {
                    ExpansionProgress(achievements = mapOf("veteran" to 0))
                } else {
                    ExpansionProgress()
                }
            )
        }
        val engine = GameEngine()
        val records = mutableListOf<FinancialTransaction>()
        var operation = 0
        var attempts = 0
        var levelAt = 0
        var secondJobAt = 0
        var thirdJobAt = 0
        val reportedDays = mutableSetOf<Long>()
        fun apply(result: DomainResult<GameTransition>) {
            assertTrue("$profile: $result", result is DomainResult.Success)
            val transition = (result as DomainResult.Success).value
            session = transition.session
            records += transition.transactions
        }
        fun command(action: GameCommand) = apply(
            engine.handle(
                session,
                OperationKey(session.id, "sim21-${operation++}"),
                action
            )
        )
        if (profile in setOf("borrower", "arrears")) {
            command(GameCommand.Bank(BankAction.Open))
            command(GameCommand.Bank(BankAction.Borrow(30_000, 4, session.bank.rateBps)))
            command(GameCommand.Bank(BankAction.Withdraw(30_000)))
            command(
                GameCommand.Expansion(
                    ExpansionAction.Customize(
                        CustomizationAction.Buy("bed_comfort")
                    )
                )
            )
            command(
                GameCommand.Expansion(
                    ExpansionAction.Customize(
                        CustomizationAction.Equip("bed_comfort", 0)
                    )
                )
            )
        }
        val interval = when (profile) {
            "novice" -> 3
            "expert", "perfect", "veteran" -> 1
            else -> 2
        }
        val failEvery = when (profile) {
            "novice" -> 4
            "perfect" -> Int.MAX_VALUE
            "expert", "veteran" -> 50
            else -> 10
        }
        var completed = false
        for (second in 1..12_000) {
            if (session.activeActivity == null) {
                QuickQuests.all.filter {
                    it.id !in session.expansion.claimedQuests &&
                        session.expansion.count(it.metric) >= it.target
                }.forEach {
                    command(GameCommand.Expansion(ExpansionAction.ClaimQuest(it.id)))
                }
                if (profile == "borrower") {
                    val due = session.bank.activeLoan?.payments?.firstOrNull { it.remaining > 0 }
                    if (due != null && session.bank.balanceMinor < due.remaining &&
                        session.player.moneyMinor > 3000
                    ) {
                        val deposit = minOf(
                            due.remaining - session.bank.balanceMinor,
                            session.player.moneyMinor - 3000
                        )
                        command(GameCommand.Bank(BankAction.Deposit(deposit)))
                    }
                }
                when {
                    session.player.needs.satiety < 65 -> {
                        val product = catalog.products.first()
                        val price = PricePolicy().price(
                            product.basePriceMinor,
                            session.scenario,
                            session.clock.day - 1
                        )
                        command(GameCommand.Buy(catalog, product.id, 1, price))
                        command(
                            GameCommand.StartActivity(catalog, ActivityRequest.Food(product.id))
                        )
                    }
                    session.player.needs.energy < 65 -> command(
                        GameCommand.StartActivity(
                            catalog,
                            ActivityRequest.Sleep
                        )
                    )
                    session.player.needs.mood < 45 -> command(
                        GameCommand.StartActivity(
                            catalog,
                            ActivityRequest.Rest
                        )
                    )
                    second >= 120 && session.expansion.count("courses") == 0L &&
                        session.player.moneyMinor >= 4000 -> command(
                        GameCommand.StartActivity(
                            catalog,
                            ActivityRequest.Course(catalog.courses.first().id)
                        )
                    )
                    else -> command(
                        GameCommand.StartShift(
                            catalog,
                            catalog.jobs.last { it.requiredLevel <= session.player.level }.id
                        )
                    )
                }
            }
            val shift = session.activeActivity as? WorkShift
            if (shift != null && second % interval == 0 &&
                session.clock.gameMillis >= shift.boxReadyAtGameMillis
            ) {
                attempts++
                val category = if (attempts % failEvery == 0) {
                    BoxCategory.entries.first { it != shift.selectedBox.category }
                } else {
                    shift.selectedBox.category
                }
                val order = shift.work.picking
                if (order != null) {
                    val missing = order.required.entries.firstOrNull {
                        (order.basket[it.key] ?: 0) < it.value
                    }
                    val action = if (missing == null || attempts % failEvery == 0) {
                        com.lastpaycheck.domain.model.WorkAction.ConfirmOrder(order.id)
                    } else {
                        com.lastpaycheck.domain.model.WorkAction.Pick(order.id, missing.key, 1)
                    }
                    command(GameCommand.Work(shift.id, action))
                } else if (shift.work.flows?.lanes?.all { it.isEmpty() } != true) {
                    command(GameCommand.PlaceBox(shift.selectedBox.id, category))
                }
            }
            apply(engine.advance(session, OperationKey(session.id, "sim21-${operation++}"), 1000))
            assertEquals("$profile", SessionStatus.ACTIVE, session.status)
            assertTrue("$profile snapshot", session.isValid())
            assertEquals(
                catalog.initial.moneyMinor + records.sumOf { it.amountMinor },
                session.bank.totalFunds(session.player.moneyMinor)
            )
            if (levelAt == 0 && session.player.level >= 1) levelAt = second
            if (secondJobAt == 0 && session.player.selectedJobId == ids[1]) secondJobAt = second
            if (thirdJobAt == 0 && session.player.selectedJobId == ids[2]) thirdJobAt = second
            val day = session.clock.day
            if (second in setOf(300, 600, 900, 1800, 3600) ||
                day in setOf(7L, 14L, 30L) && reportedDays.add(day)
            ) {
                val earned = records.filter {
                    it.category == TransactionCategory.WAGE ||
                        it.category == TransactionCategory.REWARD
                }.sumOf { it.amountMinor }
                println(
                    "WORK_BANK,$profile,$second,$day,${session.player.level},$levelAt," +
                        "$secondJobAt,$thirdJobAt,${session.player.moneyMinor}," +
                        "${session.bank.balanceMinor}," +
                        "${session.bank.debtMinor},$earned,${session.bank.latePayments}"
                )
            }
            if (second >= 3600 && day >= 30) {
                completed = true
                break
            }
        }
        assertTrue("$profile reached 30 days", completed)
        assertTrue("$profile unlocks second job within 15 minutes", secondJobAt in 1..900)
        if (profile == "borrower") assertEquals(0L, session.bank.latePayments)
        if (profile == "arrears") assertTrue(session.bank.latePayments > 0)
    }
}
