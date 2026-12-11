package com.lastpaycheck.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CatalogRow::class,
        SnapshotRow::class,
        TransactionRow::class,
        ReceiptRow::class,
        PromoRow::class
    ],
    version = 3
)
/**
 * Versioned local schema. Migration 1 to 2 adds catalog refresh metadata without deleting sessions.
 * Unknown upgrade paths fail instead of using destructive fallback.
 */
internal abstract class LocalDatabase : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun sessions(): SessionDao
    abstract fun promos(): PromoDao

    companion object {
        val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE catalog_manifest ADD COLUMN refreshedAtMillis INTEGER")
            }
        }

        val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS promo_redemption (" +
                        "campaignId TEXT NOT NULL PRIMARY KEY, sessionId TEXT NOT NULL, " +
                        "amountMinor INTEGER NOT NULL, gameMillis INTEGER NOT NULL)"
                )
            }
        }

        fun open(context: Context, name: String) =
            Room.databaseBuilder(context, LocalDatabase::class.java, name)
                .addMigrations(migration1To2, migration2To3)
                .build()
    }
}
