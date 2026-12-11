package com.lastpaycheck.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.usecase.BankUseCase
import com.lastpaycheck.domain.usecase.ContinueGameUseCase
import com.lastpaycheck.domain.usecase.ExpansionUseCase
import com.lastpaycheck.domain.usecase.StartNewGameUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudRoomRestoreTest {
    @Test fun realRoomRestoresReceiptsJournalAndBlocksRepeatedRewardsWithoutClearingPromoClaims() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val first = Room.inMemoryDatabaseBuilder(context, LocalDatabase::class.java).build()
            val second = Room.inMemoryDatabaseBuilder(context, LocalDatabase::class.java).build()
            try {
                val catalog = TrainingGameCatalogRepository()
                val definition = (catalog.get() as DomainResult.Success).value
                val version = definition.version
                val coordinator =
                    GameSessionCoordinator(GameEngine(), RoomGameSessionRepository(first)) { 0 }
                val started = (
                    StartNewGameUseCase(catalog, coordinator)(
                        "cloud-room",
                        "training-rus",
                        version
                    ) as DomainResult.Success
                    ).value
                assertTrue(
                    BankUseCase(coordinator)(
                        OperationKey(started.id, "bank"),
                        BankAction.Open
                    ) is DomainResult.Success
                )
                assertTrue(
                    BankUseCase(coordinator)(
                        OperationKey(started.id, "deposit"),
                        BankAction.Deposit(1000)
                    ) is DomainResult.Success
                )
                val product = definition.products.first()
                assertTrue(
                    com.lastpaycheck.domain.usecase.BuyProductUseCase(catalog, coordinator)(
                        OperationKey(started.id, "food"),
                        product.id,
                        1,
                        product.basePriceMinor
                    ) is DomainResult.Success
                )
                val key = OperationKey(started.id, "daily-gift")
                val action = ExpansionAction.OpenGift(20798)
                assertTrue(ExpansionUseCase(coordinator)(key, action) is DomainResult.Success)
                val source = RoomBackupStorage(first).read()!!
                assertTrue(source.transactions.isNotEmpty())
                assertTrue(source.receipts.isNotEmpty())
                second.promos().insert(PromoRow("already-used", "older-game", 10000, 0))
                val target = RoomBackupStorage(second)
                target.restore(
                    BackupCodec.decode("owner", BackupCodec.encode("owner", source)),
                    null
                )
                val restored = target.read()!!
                assertEquals(source.transactions, restored.transactions)
                assertEquals(source.receipts, restored.receipts)
                assertNotNull(second.promos().find("already-used"))
                val repo = RoomGameSessionRepository(second)
                val reopened = GameSessionCoordinator(GameEngine(), repo) { 0 }
                val loaded = (ContinueGameUseCase(reopened)() as DomainResult.Success).value
                assertEquals(source.session().player, loaded.player)
                // Replaying the original receipt must return its result without adding a reward.
                assertTrue(ExpansionUseCase(reopened)(key, action) is DomainResult.Success)
                val after = (repo.load(CheckpointChoice.LATEST) as DomainResult.Success).value
                assertEquals(loaded.player.moneyMinor, after.player.moneyMinor)
                assertEquals(loaded.inventory, after.inventory)
                assertEquals(loaded.expansion, after.expansion)
                com.lastpaycheck.domain.usecase.SetPauseUseCase(reopened)(
                    com.lastpaycheck.domain.model.PauseReason.MANUAL,
                    false
                )
                assertTrue(
                    ExpansionUseCase(reopened)(
                        OperationKey(loaded.id, "gift-again"),
                        action
                    ) is DomainResult.Failure
                )
                assertEquals(source.transactions, target.read()!!.transactions)
                assertNotNull(second.promos().find("already-used"))
            } finally {
                first.close()
                second.close()
            }
        }

    @Test fun writeFailureRollsBackSnapshotReceiptsAndJournalTogether() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LocalDatabase::class.java).build()
        try {
            val catalog = TrainingGameCatalogRepository()
            val definition = (catalog.get() as DomainResult.Success).value
            val version = definition.version
            val coordinator =
                GameSessionCoordinator(GameEngine(), RoomGameSessionRepository(db)) { 0 }
            val session = (
                StartNewGameUseCase(catalog, coordinator)(
                    "cloud-rollback",
                    "training-rus",
                    version
                ) as DomainResult.Success
                ).value
            BankUseCase(coordinator)(OperationKey(session.id, "bank"), BankAction.Open)
            BankUseCase(coordinator)(OperationKey(session.id, "deposit"), BankAction.Deposit(1000))
            ExpansionUseCase(
                coordinator
            )(OperationKey(session.id, "gift"), ExpansionAction.OpenGift(20798))
            val product = definition.products.first()
            assertTrue(
                com.lastpaycheck.domain.usecase.BuyProductUseCase(catalog, coordinator)(
                    OperationKey(session.id, "food"),
                    product.id,
                    1,
                    product.basePriceMinor
                ) is DomainResult.Success
            )
            val storage = RoomBackupStorage(db)
            val before = storage.read()!!
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER test_fail_cloud BEFORE INSERT ON financial_transaction " +
                    "BEGIN SELECT RAISE(ABORT, 'test rollback'); END"
            )
            assertTrue(runCatching { storage.restore(before, BackupCodec.hash(before)) }.isFailure)
            assertEquals(before, storage.read())
        } finally {
            db.close()
        }
    }
}
