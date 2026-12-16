package com.lastpaycheck.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.lastpaycheck.data.reminders.AndroidReminderRepository
import com.lastpaycheck.data.reminders.ReminderNotifier
import com.lastpaycheck.data.reminders.ReminderScheduler
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.model.ControlMode
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSettings
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ReminderRepositoryTest {
    private class Store : DataStore<Preferences> {
        val values = MutableStateFlow(emptyPreferences())
        var fail = false
        override val data get() = if (fail) {
            kotlinx.coroutines.flow.flow { throw IOException() }
        } else {
            values
        }
        override suspend fun updateData(
            transform: suspend (Preferences) -> Preferences
        ): Preferences {
            if (fail) throw IOException()
            return transform(values.value).also { values.value = it }
        }
    }
    private class Scheduler : ReminderScheduler {
        var scheduled = false
        var calls = 0
        override suspend fun schedule() {
            scheduled = true
            calls++
        }
        override suspend fun cancel() {
            scheduled = false
        }
    }
    private class Notifier : ReminderNotifier {
        var allowed = true
        var posts = 0
        var visible = false
        var language: AppLanguage? = null
        override fun access() = NotificationAccess(allowed, allowed)
        override fun post(language: AppLanguage) {
            posts++
            visible = true
            this.language = language
        }
        override fun cancel() {
            visible = false
        }
    }
    private class Settings : SettingsRepository {
        override fun observe() = flowOf(
            DomainResult.Success(
                GameSettings(ControlMode.TOUCH, 0.0, true, true, language = AppLanguage.RUSSIAN)
            )
        )
        override suspend fun update(settings: GameSettings) = DomainResult.Success(settings)
    }

    @Test fun defaultsOffPersistsOptInAndReconcilesAfterRecreation() = runBlocking {
        val prefs = Store()
        val schedule = Scheduler()
        val notifier = Notifier()
        val repo = AndroidReminderRepository(prefs, schedule, notifier, Settings())
        assertEquals(DomainResult.Success(false), repo.observeEnabled().first())
        repo.deliver()
        assertEquals(0, notifier.posts)
        assertEquals(DomainResult.Success(Unit), repo.setEnabled(true))
        val reopened = AndroidReminderRepository(prefs, schedule, notifier, Settings())
        assertEquals(DomainResult.Success(true), reopened.observeEnabled().first())
        reopened.reconcile()
        assertTrue(schedule.scheduled)
        reopened.deliver()
        assertEquals(AppLanguage.RUSSIAN, notifier.language)
        assertEquals(1, notifier.posts)
    }

    @Test fun turningOffCancelsWorkAndNotificationAndPreventsLaterDelivery() = runBlocking {
        val schedule = Scheduler()
        val notifier = Notifier()
        val repo = AndroidReminderRepository(Store(), schedule, notifier, Settings())
        repo.setEnabled(true)
        repo.deliver()
        assertTrue(notifier.visible)
        repo.setEnabled(false)
        assertFalse(schedule.scheduled)
        assertFalse(notifier.visible)
        repo.deliver()
        assertEquals(1, notifier.posts)
    }

    @Test fun deniedPermissionSkipsDeliveryWithoutChangingOptIn() = runBlocking {
        val notifier = Notifier().apply { allowed = false }
        val repo = AndroidReminderRepository(Store(), Scheduler(), notifier, Settings())
        repo.setEnabled(true)
        assertEquals(DomainResult.Success(Unit), repo.deliver())
        assertEquals(0, notifier.posts)
        assertEquals(DomainResult.Success(true), repo.observeEnabled().first())
        notifier.allowed = true
        repo.deliver()
        assertEquals(1, notifier.posts)
    }

    @Test fun storageFailurePreservesChoice() = runBlocking {
        val prefs = Store()
        val schedule = Scheduler()
        val repo = AndroidReminderRepository(prefs, schedule, Notifier(), Settings())
        repo.setEnabled(true)
        val before = prefs.values.value
        prefs.fail = true
        assertEquals(DomainResult.Failure(GameError.StorageFailure), repo.setEnabled(false))
        assertEquals(DomainResult.Failure(GameError.StorageFailure), repo.reconcile())
        assertEquals(DomainResult.Failure(GameError.StorageFailure), repo.observeEnabled().first())
        assertEquals(before, prefs.values.value)
        assertTrue(schedule.scheduled)
    }
}
