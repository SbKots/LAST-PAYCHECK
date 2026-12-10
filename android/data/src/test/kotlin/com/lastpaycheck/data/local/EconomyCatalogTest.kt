package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.DemoVehicleCatalogRepository
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomyCatalogTest {
    @Test fun legacyRemainsAddressableAndCurrentHasSustainablePriceRatios() = runBlocking {
        val repository = TrainingGameCatalogRepository()
        val old = (repository.get("training-1") as DomainResult.Success).value
        val current = (repository.get() as DomainResult.Success).value
        assertTrue(old.isValid())
        assertTrue(current.isValid())
        assertEquals("training-3", repository.getVersion())
        val previous = (repository.get("training-2") as DomainResult.Success).value
        assertEquals(
            old.courses.map { it.experienceGain },
            previous.courses.map { it.experienceGain }
        )
        assertEquals(400L, old.jobs.first().basePayMinor)
        assertEquals(5_000L, old.products.first().basePriceMinor)
        assertEquals(10_000L, old.initial.dailyRentMinor)
        assertEquals(8_000L, current.jobs.first().basePayMinor)
        assertEquals(500L, current.products.first().basePriceMinor)
        assertEquals(2_000L, current.initial.dailyRentMinor)
        assertEquals(old.jobs.map { it.id }, current.jobs.map { it.id })
        assertEquals(
            old.courses.map { 35 },
            current.courses.map { it.experienceGain }
        )
        assertTrue(repository.get("unavailable") is DomainResult.Failure)
        val vehicles = (DemoVehicleCatalogRepository().get() as DomainResult.Success).value
        assertEquals(listOf(150_000L, 320_000L, 700_000L), vehicles.vehicles.map { it.priceMinor })
        assertTrue(vehicles.races.all { it.rewardMinor > it.entryFeeMinor })
    }
}
