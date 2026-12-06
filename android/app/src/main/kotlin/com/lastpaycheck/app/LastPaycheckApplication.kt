package com.lastpaycheck.app

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkerFactory
import com.lastpaycheck.domain.repository.ReminderRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Initializes application-wide services and supplies WorkManager configuration. The default Startup
 * initializer is removed in the manifest so the custom worker factory is used.
 */
@HiltAndroidApp
class LastPaycheckApplication : Application(), Configuration.Provider {
    @Inject lateinit var factory: WorkerFactory

    @Inject lateinit var reminders: ReminderRepository
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(factory).build()

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch { reminders.reconcile() }
    }
}
