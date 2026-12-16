package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.CargoFlows
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.PickingOrder
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.ShelfItem
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkScenarioSnapshotTest {
    @Test fun orderBasketDeadlineAndThreeFlowsKeepExactStateAcrossSerialization() = runBlocking {
        val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
        for (job in catalog.jobs.drop(1)) {
            val box = WarehouseBox("cargo", BoxCategory.FRAGILE)
            val progress = if (job.id == "warehouse-picker") {
                WorkProgress(
                    version = 2,
                    picking = PickingOrder(
                        box.id,
                        mapOf(ShelfItem.BOLTS to 2, ShelfItem.TAPE to 1),
                        mapOf(ShelfItem.BOLTS to 1),
                        6_000_000
                    )
                )
            } else {
                WorkProgress(
                    version = 2,
                    flows = CargoFlows(
                        listOf(listOf(box), emptyList(), emptyList()),
                        priority = setOf(box.id),
                        paused = 1,
                        pausedUntil = 5000,
                        pauseReadyAt = 10000
                    )
                )
            }
            val session = GameSession(
                "work-snapshot",
                catalog.version,
                PlayerState(5000, catalog.initial.needs, job.id, experience = 200),
                catalog.scenarios.first(),
                catalog.initial.dailyRentMinor,
                activeActivity = WorkShift("shift", job, box, compact = true, work = progress)
            )
            assertTrue(session.isValid())
            val text = Json.encodeToString(StoredGameSession.serializer(), session.toStored())
            val restored = Json.decodeFromString<StoredGameSession>(text).toDomain()
            assertEquals(session, restored)
            assertTrue(restored.isValid())
        }
    }
}
