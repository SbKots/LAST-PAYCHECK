package com.lastpaycheck.data.reminders

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.ReminderRepository
import com.lastpaycheck.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AndroidReminderRepository(
    private val preferences: DataStore<Preferences>,
    private val scheduler: ReminderScheduler,
    private val notifier: ReminderNotifier,
    private val settings: SettingsRepository
) : ReminderRepository {
    private val gate = Mutex()
    override fun observeEnabled(): Flow<DomainResult<Boolean>> = preferences.data
        .map<Preferences, DomainResult<Boolean>> { DomainResult.Success(it[enabledKey] ?: false) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(DomainResult.Failure(GameError.StorageFailure))
        }

    override fun access() = notifier.access()

    override suspend fun setEnabled(enabled: Boolean): DomainResult<Unit> = guarded {
        preferences.edit { it[enabledKey] = enabled }
        if (enabled) {
            scheduler.schedule()
        } else {
            notifier.cancel()
            scheduler.cancel()
        }
    }

    override suspend fun reconcile(): DomainResult<Unit> = guarded {
        if (preferences.data.first()[enabledKey] == true) {
            scheduler.schedule()
        } else {
            notifier.cancel()
            scheduler.cancel()
        }
    }

    override suspend fun deliver(): DomainResult<Unit> = guarded {
        if (preferences.data.first()[enabledKey] != true || !notifier.access().deliveryAllowed) {
            return@guarded
        }
        val language = when (val value = settings.observe().first()) {
            is DomainResult.Success -> value.value.language
            is DomainResult.Failure -> throw java.io.IOException("Settings unavailable")
        }
        currentCoroutineContext().ensureActive()
        notifier.post(language)
    }

    private suspend fun guarded(block: suspend () -> Unit): DomainResult<Unit> = withContext(
        Dispatchers.IO
    ) {
        gate.withLock {
            try {
                block()
                DomainResult.Success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                DomainResult.Failure(GameError.StorageFailure)
            }
        }
    }

    companion object {
        private val enabledKey = booleanPreferencesKey("enabled")
    }
}

interface ReminderScheduler {
    suspend fun schedule()
    suspend fun cancel()
}

interface ReminderNotifier {
    fun access(): NotificationAccess
    fun post(language: AppLanguage)
    fun cancel()
}
