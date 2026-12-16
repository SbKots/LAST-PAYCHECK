package com.lastpaycheck.data.local

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.lastpaycheck.data.remote.SupabaseNetwork
import com.lastpaycheck.domain.repository.CatalogManifestRepository
import com.lastpaycheck.domain.repository.GameSessionRepository
import com.lastpaycheck.domain.repository.SettingsRepository

val Context.reminderStore by preferencesDataStore(name = "last_paycheck_reminders")

private val Context.settingsStore by preferencesDataStore(name = "last_paycheck_settings")

/**
 * Application-context entry point for Room sessions, catalog cache and DataStore preferences. Opening
 * this facade does not create a replacement GameSession or clear existing Auth data.
 */
class LocalPersistence(context: Context) {
    private val appContext = context.applicationContext
    private val database by lazy { LocalDatabase.open(appContext, "last_paycheck.db") }

    internal val backupStorage by lazy {
        RoomBackupStorage(
            database,
            BackupRecoveryArchive(java.io.File(appContext.noBackupFilesDir, "before-cloud-restore"))
        )
    }

    val sessions: GameSessionRepository by lazy { RoomGameSessionRepository(database) }
    val promos: com.lastpaycheck.domain.repository.PromoRepository by lazy {
        RoomPromoRepository(appContext, database.promos())
    }
    val settings: SettingsRepository by lazy {
        DataStoreSettingsRepository(
            appContext.settingsStore
        )
    }

    fun catalogRepository(network: SupabaseNetwork): CatalogManifestRepository =
        network.catalogRepository(RoomCatalogCache(database.catalog()))
}
