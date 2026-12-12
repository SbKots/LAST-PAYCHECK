package com.lastpaycheck.data.local

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.lastpaycheck.data.catalog.TrainingGameCatalogRepository
import com.lastpaycheck.data.promo.AndroidQrImageDecoder
import com.lastpaycheck.domain.engine.GameEngine
import com.lastpaycheck.domain.engine.GameSessionCoordinator
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import com.lastpaycheck.domain.usecase.ContinueGameUseCase
import com.lastpaycheck.domain.usecase.RedeemPromoUseCase
import com.lastpaycheck.domain.usecase.StartNewGameUseCase
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PromoPersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @get:Rule val migration = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LocalDatabase::class.java
    )

    @Test fun signatureJpegRotationsAndInvalidFramesUseActualDecoder() = runBlocking {
        val token = context.assets.open("promos/WELCOME100.token.txt")
            .bufferedReader().use { it.readText().trim() }
        val bits = QRCodeWriter().encode(token, BarcodeFormat.QR_CODE, 720, 720)
        val bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        for (inverted in listOf(false, true)) {
            for (y in 0 until 720) {
                for (x in 0 until 720) {
                    bitmap.setPixel(x, y, if (bits[x, y] xor inverted) -16777216 else -1)
                }
            }
            for (rotation in listOf(0f, 90f, 180f, 270f)) {
                val rotated = Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    720,
                    720,
                    Matrix().apply { postRotate(rotation) },
                    true
                )
                val bytes = ByteArrayOutputStream().use {
                    rotated.compress(Bitmap.CompressFormat.JPEG, 85, it)
                    it.toByteArray()
                }
                assertEquals(token, AndroidQrImageDecoder().decode(bytes))
                if (rotated !== bitmap) rotated.recycle()
            }
        }
        bitmap.recycle()
        assertEquals(null, AndroidQrImageDecoder().decode(byteArrayOf(1, 2, 3)))
        val blank = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val noQr = ByteArrayOutputStream().use {
            blank.compress(Bitmap.CompressFormat.JPEG, 90, it)
            it.toByteArray()
        }
        blank.recycle()
        assertEquals(null, AndroidQrImageDecoder().decode(noQr))
    }

    @Test fun atomicRewardFailureRetryReopenAndNewGameDoNotDuplicateMoney() = runBlocking {
        val name = "promo-qa-${UUID.randomUUID()}"
        try {
            var db = LocalDatabase.open(context, name)
            var repository = RoomGameSessionRepository(db)
            var coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            val catalog = TrainingGameCatalogRepository()
            val game = StartNewGameUseCase(catalog, coordinator)(
                "PromoQA",
                "training-rus",
                catalog.getVersion()
            ).value()
            var promos = RoomPromoRepository(context, db.promos())
            var redeem = RedeemPromoUseCase(coordinator, promos)
            val before = game.player.moneyMinor
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER fail_promo BEFORE INSERT ON operation_receipt " +
                    "BEGIN SELECT RAISE(ABORT, 'qa-write-failure'); END"
            )
            assertEquals(
                DomainResult.Failure(GameError.StorageFailure),
                redeem(OperationKey(game.id, "failed"), "WELCOME100")
            )
            assertEquals(
                before,
                repository.load(
                    com.lastpaycheck.domain.repository.CheckpointChoice.LATEST
                ).value().player.moneyMinor
            )
            assertTrue(promos.history().value().isEmpty())
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_promo")
            coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            ContinueGameUseCase(coordinator)().value()
            redeem = RedeemPromoUseCase(coordinator, promos)
            val key = OperationKey(game.id, "award")
            assertTrue(redeem(key, "WELCOME100") is DomainResult.Success)
            assertTrue(redeem(key, "WELCOME100") is DomainResult.Success)
            assertEquals(
                before + 10000,
                repository.load(
                    com.lastpaycheck.domain.repository.CheckpointChoice.LATEST
                ).value().player.moneyMinor
            )
            assertEquals(
                1,
                repository.readTransactions(
                    repository.load(
                        com.lastpaycheck.domain.repository.CheckpointChoice.LATEST
                    ).value().identity
                ).value().size
            )
            assertEquals(1, promos.history().value().size)
            db.close()
            db = LocalDatabase.open(context, name)
            repository = RoomGameSessionRepository(db)
            coordinator = GameSessionCoordinator(GameEngine(), repository) { 0L }
            ContinueGameUseCase(coordinator)().value()
            promos = RoomPromoRepository(context, db.promos())
            redeem = RedeemPromoUseCase(coordinator, promos)
            assertTrue(redeem(key, "WELCOME100") is DomainResult.Success)
            assertTrue(
                redeem(OperationKey(game.id, "duplicate"), "WELCOME100") is DomainResult.Failure
            )
            val saved = repository.load(
                com.lastpaycheck.domain.repository.CheckpointChoice.LATEST
            ).value()
            StartNewGameUseCase(catalog, coordinator)(
                "SecondQA",
                "training-rus",
                catalog.getVersion(),
                saved.id
            ).value()
            assertEquals(
                PromoCheck.Rejected(PromoFailure.ALREADY_USED),
                promos.verify("WELCOME100")
            )
            assertEquals(1, promos.history().value().size)
            db.close()
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun versionTwoUpgradeKeepsSnapshotAndAddsEmptyPromoLedger() {
        val name = "promo-migration-${UUID.randomUUID()}"
        try {
            migration.createDatabase(name, 2).use { db ->
                db.execSQL(
                    "INSERT INTO session_snapshot VALUES " +
                        "(0, 'old-save', 9, 1, 'payload', 'checksum')"
                )
            }
            migration.runMigrationsAndValidate(
                name,
                3,
                true,
                LocalDatabase.migration2To3
            ).use { db ->
                db.query("SELECT sessionId FROM session_snapshot WHERE slot = 0").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("old-save", it.getString(0))
                }
                db.query("SELECT COUNT(*) FROM promo_redemption").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(0, it.getInt(0))
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun <T> DomainResult<T>.value(): T = (this as DomainResult.Success).value
}
