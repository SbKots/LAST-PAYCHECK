package com.lastpaycheck.app

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.lastpaycheck.data.providers.DefaultReferenceDataRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.TransactionCategory
import com.lastpaycheck.domain.model.saleQuote
import com.lastpaycheck.presentation.R as PresentationR
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WorldEconomyScenarioTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun confirm(id: Int) = compose.onNode(
        hasText(compose.activity.getString(id)) and hasClickAction() and
            hasAnyAncestor(isDialog())
    ).performClick()

    @Test fun garageSaleRepurchaseAndRecreationPreserveHistoryAndOtherCars() {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        check(ui.saved().id.startsWith("adaptive-qa-"))
        ui.openExistingOrFirstGame()
        if (ui.exists("pause.resume")) ui.click("pause.resume")
        WorkTestPreparation(ui).prepare()
        ui.click("home.city")
        ui.waitFor("screen.city")
        ui.click("city.${PresentationR.string.city_garage}")
        ui.waitFor("screen.garage")
        val before = ui.saved()
        val car = before.vehicles.activeVehicle!!
        val id = car.definition.id
        val offer = before.saleQuote(car)
        val beforeIds = ui.transactions().map { it.id }.toSet()
        ui.click("vehicle.sell.$id")
        ui.screenshot("v23-sale-confirmation")
        confirm(PresentationR.string.vehicle_sell)
        ui.await { ui.saved().vehicles.garage.none { it.definition.id == id } }
        val after = ui.saved()
        val records = ui.transactions().filter { it.id !in beforeIds }
        assertEquals(
            offer.payoutMinor,
            records.single {
                it.category == TransactionCategory.CAR_SALE
            }.amountMinor
        )
        assertEquals(
            before.player.moneyMinor + records.sumOf { it.amountMinor },
            after.player.moneyMinor
        )
        assertEquals(before.vehicles.history, after.vehicles.history)
        assertEquals(before.expansion.achievements, after.expansion.achievements)
        assertFalse(id in after.customization.cars)
        assertEquals(before.customization.owned, after.customization.owned)
        compose.activityRule.scenario.recreate()
        ui.waitFor("screen.garage")
        assertTrue(ui.saved().vehicles.garage.none { it.definition.id == id })
        ui.screenshot("v23-garage-after-sale")
        ui.click("garage.dealership")
        ui.waitFor("screen.dealership")
        ui.screenshot("v23-dealership")
        ui.click("vehicle.details.$id")
        ui.waitFor("vehicle.buy.$id")
        ui.click("vehicle.buy.$id")
        confirm(PresentationR.string.vehicle_confirm)
        ui.await { ui.saved().vehicles.garage.any { it.definition.id == id } }
        val newCar = ui.saved().vehicles.garage.single { it.definition.id == id }
        assertTrue(newCar.purchaseId != car.purchaseId)
        assertEquals(before.vehicles.history, ui.saved().vehicles.history)
        assertEquals(before.vehicles.collectedModels, ui.saved().vehicles.collectedModels)
        assertTrue(ui.saved().isValid())
        ui.screenshot("v23-car-repurchased")
    }

    @Test fun realProviderRefreshCachesParsedReferencesWithoutChangingTheSave() = runBlocking {
        val ui = HardwareScenarioUi(compose)
        check(ui.context.packageName == "com.lastpaycheck.hardwaretest")
        val before = ui.saved()
        val repo = DefaultReferenceDataRepository(ui.context, { null })
        val result = repo.refresh().value()
        assertEquals("RUS", result.inflation.country)
        assertEquals(2025, result.inflation.year)
        assertTrue(result.cars.isNotEmpty())
        assertTrue(result.statuses.none { it.failure == "CACHE_WRITE_FAILED" })
        val reopened = DefaultReferenceDataRepository(ui.context, { null }).get().value()
        assertEquals(result.inflation, reopened.inflation)
        assertEquals(result.cars, reopened.cars)
        assertEquals(before.player, ui.saved().player)
        assertEquals(before.market, ui.saved().market)
        assertEquals(before.bank, ui.saved().bank)
        val status = result.statuses.joinToString("\n") {
            "${it.provider}: ${it.state}; reason=${it.failure}; fetched=${it.fetchedAtMillis}"
        }
        File(ui.context.getExternalFilesDir(null), "v23-provider-status.txt").writeText(status)
        val cache = File(ui.context.filesDir, "provider-reference-v1.json").readText()
        assertFalse(cache.contains("Bearer "))
        ui.openExistingOrFirstGame()
        ui.click("tab.${PresentationR.string.game_character_section}")
        compose.onNodeWithText(compose.activity.getString(PresentationR.string.reference_title))
            .performScrollTo()
        ui.screenshot("v23-sources")
    }

    private fun <T> DomainResult<T>.value(): T = (this as DomainResult.Success).value
}
