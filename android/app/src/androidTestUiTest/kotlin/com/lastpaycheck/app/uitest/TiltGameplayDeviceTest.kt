package com.lastpaycheck.app.uitest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.lastpaycheck.app.MainActivity
import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.domain.model.AccelerationSample
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.MotionEvent
import com.lastpaycheck.domain.model.OwnedVehicle
import com.lastpaycheck.domain.model.RaceState
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.VehicleProgress
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import com.lastpaycheck.presentation.R
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@HiltAndroidTest
class TiltGameplayDeviceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val fixture = object : TestWatcher() {
        override fun starting(description: Description) {
            UiFixtures.reset()
            UiFixtures.settings.value = DomainResult.Success(
                UiFixtures.defaultSettings().copy(controls = ControlMode.TILT, raceTilt = true)
            )
            val seed = if (description.methodName.startsWith("race")) {
                val catalog = runBlocking { DemoVehicleCatalogRepository().get() }.value
                val car = catalog.vehicles.first()
                UiFixtures.session().copy(
                    vehicles = VehicleProgress(
                        garage = listOf(OwnedVehicle(car)),
                        activeVehicleId = car.id,
                        race = RaceState("ui-qa-race", catalog.races.first(), car.id).let {
                            if (description.methodName.contains("Prize")) {
                                it.copy(
                                    distanceMeters = 1199.9,
                                    speedMps = 30.0,
                                    elapsedMillis = 1000
                                )
                            } else {
                                it
                            }
                        }
                    )
                )
            } else {
                val shift = WorkShift(
                    "ui-qa-shift",
                    UiFixtures.gameCatalog.jobs.first(),
                    WarehouseBox("ui-qa-box", BoxCategory.FOOD),
                    compact = true,
                    work = WorkProgress(version = 1)
                )
                val prepared = if (description.methodName.contains("Finish")) {
                    shift.copy(
                        correct = 10,
                        remainingGameMillis = 1_800_000,
                        processedBoxIds = (0..9).map { "processed-$it" }.toSet(),
                        work = shift.work.copy(premiumMinor = 100)
                    )
                } else {
                    shift
                }
                val worked = prepared.job.durationHours * 3_600_000L - prepared.remainingGameMillis
                UiFixtures.session().copy(
                    activeActivity = prepared,
                    workMillis = worked,
                    clock = UiFixtures.session().clock.copy(gameMillis = worked)
                )
            }
            check(seed.isValid()) { "Invalid UI test fixture: ${description.methodName}" }
            UiFixtures.sessions = UiSessions(seed)
        }
    }

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule(order = 3)
    val evidence = DeviceEvidenceRule(compose)
    private var timestamp = 0L

    @Test fun warehouseTiltSortsOneBoxAndHoldingDoesNotRepeatOrPaySalary() {
        click("start.continue")
        click("tab.${R.string.game_work_section}")
        waitFor("work.tilt.calibrate")
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions > 0 }
        samples(0.55, 35)
        compose.onNodeWithTag("work.tilt.calibrate").assertIsEnabled().performClick()
        samples(0.55, 35)
        samples(4.5, 40)
        compose.waitUntil(5_000) { shift().correct == 1 }
        val money = UiFixtures.sessions.persisted!!.player.moneyMinor
        samples(4.5, 40)
        assertEquals(1, shift().correct)
        assertEquals(money, UiFixtures.sessions.persisted!!.player.moneyMinor)
        compose.activityRule.scenario.recreate()
        waitFor("work.tilt.calibrate")
        assertEquals(1, shift().correct)
    }

    @Test fun raceTiltChangesTargetAndInterpolatesPositionWithoutInstantLaneJump() {
        click("start.continue")
        waitFor("screen.race")
        waitFor("race.tilt.calibrate")
        compose.waitUntil(5_000) { UiFixtures.motion.subscriptions > 0 }
        samples(0.55, 35)
        compose.onNodeWithTag(
            "race.tilt.calibrate"
        ).scrollToIfNeeded().assertIsEnabled().performClick()
        click("motion.debug.toggle")
        samples(0.55, 35)
        samples(4.5, 30)
        compose.waitUntil(5_000) { race().targetPosition < 0.9 }
        assertEquals(1.0, race().position, 0.001)
        compose.runOnIdle { UiFixtures.now += 50 }
        compose.waitUntil(5_000) { displayedPosition() < 1.0 }
        assertTrue("Steering must interpolate", displayedPosition() > race().targetPosition)
        samples(0.55, 35)
        samples(-4.0, 40)
        compose.waitUntil(5_000) { race().targetPosition > 1.1 }
        val before = UiFixtures.sessions.persisted!!.vehicles
        compose.activityRule.scenario.recreate()
        waitFor("race.tilt.calibrate")
        assertEquals(before, UiFixtures.sessions.persisted!!.vehicles)
        assertEquals(0, UiFixtures.sessions.transactions.size)
    }

    @Test fun warehouseFinishPaysSalaryOnceDespiteReplayedConfirmation() {
        click("start.continue")
        click("tab.${R.string.game_work_section}")
        waitFor("work.box")
        val before = UiFixtures.sessions.persisted!!.player.moneyMinor
        compose.onNode(
            hasText(compose.activity.getString(R.string.game_finish_shift)) and hasClickAction()
        ).scrollToIfNeeded().performClick()
        val confirmation = compose.onNode(
            hasText(compose.activity.getString(R.string.game_finish_shift)) and hasClickAction() and
                hasAnyAncestor(isDialog())
        )
        val replay =
            checkNotNull(confirmation.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        confirmation.performClick()
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.activeActivity == null }
        compose.onNodeWithText(compose.activity.getString(R.string.game_shift_complete))
            .scrollToIfNeeded().assertIsDisplayed()
        val after = UiFixtures.sessions.persisted!!.player.moneyMinor
        assertTrue(after > before)
        compose.runOnIdle { replay() }
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(
                "tab.${R.string.game_home_section}"
            ).fetchSemanticsNodes().isEmpty()
        ) {
            compose.onNodeWithText(compose.activity.getString(R.string.catalog_retry))
                .scrollToIfNeeded().performClick()
        }
        click("tab.${R.string.game_home_section}")
        click("tab.${R.string.game_work_section}")
        assertEquals(after, UiFixtures.sessions.persisted!!.player.moneyMinor)
        assertEquals(
            1,
            UiFixtures.sessions.transactions.count { it.category == TransactionCategory.WAGE }
        )
    }

    @Test fun racePrizeAppearsOnceAndReopeningResultsCannotPayAgain() {
        click("start.continue")
        waitFor("screen.race")
        val before = UiFixtures.sessions.persisted!!.player.moneyMinor
        compose.runOnIdle { UiFixtures.now += 50 }
        compose.waitUntil(5_000) { UiFixtures.sessions.persisted!!.vehicles.history.size == 1 }
        waitFor("screen.race.result")
        val won = UiFixtures.sessions.persisted!!
        assertEquals(before + won.vehicles.history.single().rewardMinor, won.player.moneyMinor)
        assertTrue(won.vehicles.history.single().rewardMinor > 0)
        compose.activityRule.scenario.recreate()
        waitFor("screen.race.result")
        assertEquals(won.player.moneyMinor, UiFixtures.sessions.persisted!!.player.moneyMinor)
        assertEquals(
            1,
            UiFixtures.sessions.transactions.count {
                it.category == TransactionCategory.RACE_PRIZE
            }
        )
    }

    private fun shift() = UiFixtures.sessions.persisted!!.activeActivity as WorkShift
    private fun race() = UiFixtures.sessions.persisted!!.vehicles.race!!
    private fun displayedPosition(): Double {
        val text = compose.onNodeWithTag("motion.debug.values").fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString { it.text }
        return checkNotNull(Regex("\\bposition=([0-9.]+)").find(text)).groupValues[1].toDouble()
    }
    private fun samples(x: Double, count: Int) {
        repeat(count) {
            timestamp += 50_000_000
            compose.runOnIdle {
                check(
                    UiFixtures.motion.events.tryEmit(
                        MotionEvent.Sample(
                            AccelerationSample(x, 0.76, 9.5, timestamp)
                        )
                    )
                )
            }
            compose.waitForIdle()
        }
    }
    private fun waitFor(tag: String) {
        compose.waitUntil(
            10_000
        ) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(tag: String) {
        waitFor(tag)
        compose.onNodeWithTag(tag).scrollToIfNeeded().performClick()
    }
}
