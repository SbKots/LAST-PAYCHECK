package com.lastpaycheck.data.local

import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.model.BankEntry
import com.lastpaycheck.domain.model.BankEntryKind
import com.lastpaycheck.domain.model.BankingState
import com.lastpaycheck.domain.model.BoxCategory
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.LoanQuotation
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.WarehouseBox
import com.lastpaycheck.domain.model.WorkProgress
import com.lastpaycheck.domain.model.WorkRecords
import com.lastpaycheck.domain.model.WorkShift
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkBankSnapshotTest {
    @Test fun activeWorkBankAndLoanRoundTripAndLegacyDefaultsNeverDuplicateCash() = runBlocking {
        val catalog = (TrainingGameCatalogRepository().get() as DomainResult.Success).value
        val bank = BankingState(opened = true, balanceMinor = 10_000)
        val session = GameSession(
            "work-bank",
            catalog.version,
            PlayerState(5000, catalog.initial.needs, catalog.initial.jobId),
            catalog.scenarios.first(),
            catalog.initial.dailyRentMinor,
            bank = bank.copy(
                loans = listOf(checkNotNull(LoanQuotation.create(bank, 10_000, 4, 1))),
                entries = listOf(BankEntry("borrow", 0, BankEntryKind.LOAN, 10_000))
            ),
            activeActivity = WorkShift(
                "shift",
                catalog.jobs.first(),
                WarehouseBox("next", BoxCategory.FOOD),
                compact = true,
                correct = 5,
                processedBoxIds = (0..4).map { "placed:$it" }.toSet(),
                work = WorkProgress(version = 1, streak = 5, peakStreak = 5, premiumMinor = 100)
            ),
            workRecords = WorkRecords(1, 50, 9000, 15, 2)
        )
        val json = Json.encodeToString(StoredGameSession.serializer(), session.toStored())
        val restored = Json.decodeFromString<StoredGameSession>(json).toDomain()
        assertEquals(session, restored)
        assertTrue(restored.isValid())
        val oldJson = JsonObject(
            (Json.parseToJsonElement(json) as JsonObject).filterKeys {
                it !in setOf("bank", "workRecords")
            }
        )
        val legacy = Json.decodeFromString<StoredGameSession>(oldJson.toString()).toDomain()
        assertEquals(5000L, legacy.player.moneyMinor)
        assertEquals(BankingState(), legacy.bank)
        assertEquals(WorkRecords(), legacy.workRecords)
    }
}
