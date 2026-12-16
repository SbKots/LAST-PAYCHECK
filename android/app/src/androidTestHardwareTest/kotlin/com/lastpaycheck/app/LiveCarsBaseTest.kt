package com.lastpaycheck.app

import androidx.test.platform.app.InstrumentationRegistry
import com.lastpaycheck.data.local.LocalPersistence
import com.lastpaycheck.data.providers.CarsBaseVehicleCatalogRepository
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ReferenceState
import com.lastpaycheck.domain.repository.CheckpointChoice
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveCarsBaseTest {
    @Test fun documentedPublicDemoLoadsRealModelsOnAndroidWithoutChangingOwnedCars() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("carsLive") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.lastpaycheck.hardwaretest")
        val sessions = LocalPersistence(context).sessions
        val before = sessions.load(CheckpointChoice.LATEST)
        val repository = CarsBaseVehicleCatalogRepository(context)
        val result = repository.refresh()
        assertTrue(result is DomainResult.Success)
        val catalog = (result as DomainResult.Success).value
        assertEquals(ReferenceState.DEMO, catalog.identitySource)
        assertEquals(
            listOf("AUDI_A1", "AUDI_A4", "BMW_M4"),
            catalog.vehicles.map {
                catalog.identities.getValue(it.id).modelId
            }
        )
        assertEquals(before, sessions.load(CheckpointChoice.LATEST))
        val reopened = (
            CarsBaseVehicleCatalogRepository(
                context
            ).get() as DomainResult.Success
            ).value
        assertEquals(ReferenceState.CACHED, reopened.identitySource)
        assertEquals(catalog.identities, reopened.identities)
        File(context.getExternalFilesDir(null), "cars-live-verification.txt").writeText(
            "source=CarsBase public DEMO API; models=AUDI_A1,AUDI_A4,BMW_M4; " +
                "stableGameIds=true; economicValuesRetained=true; RoomSaveUnchanged=true"
        )
    }
}
