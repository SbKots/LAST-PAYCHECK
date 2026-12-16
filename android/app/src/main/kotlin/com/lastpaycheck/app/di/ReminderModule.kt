package com.lastpaycheck.app.di

import android.content.Context
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import com.lastpaycheck.data.local.reminderStore
import com.lastpaycheck.data.reminders.AndroidReminderNotifier
import com.lastpaycheck.data.reminders.AndroidReminderRepository
import com.lastpaycheck.data.reminders.ReminderWorkerFactory
import com.lastpaycheck.data.reminders.WorkManagerReminderScheduler
import com.lastpaycheck.domain.repository.ReminderRepository
import com.lastpaycheck.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Provides notification scheduling and the worker factory. Workers resolve repository dependencies
 * without retaining an Activity; permission and delivery availability remain explicit repository state.
 */
@Module
@InstallIn(SingletonComponent::class)
object ReminderModule {
    @Provides @Singleton
    fun reminders(
        @ApplicationContext context: Context,
        settings: SettingsRepository
    ): ReminderRepository = AndroidReminderRepository(
        context.reminderStore,
        WorkManagerReminderScheduler { WorkManager.getInstance(context) },
        AndroidReminderNotifier(context),
        settings
    )

    @Provides @Singleton
    fun workerFactory(repository: Provider<ReminderRepository>): WorkerFactory =
        ReminderWorkerFactory { repository.get() }
}
