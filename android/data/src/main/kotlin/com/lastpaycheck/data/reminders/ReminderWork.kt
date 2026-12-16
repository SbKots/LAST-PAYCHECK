package com.lastpaycheck.data.reminders

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.repository.ReminderRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Schedules one uniquely named periodic reminder using KEEP, avoiding duplicate notifications when
 * initialization or settings reconciliation repeats. WorkManager waits run on Dispatchers.IO.
 */
class WorkManagerReminderScheduler(private val manager: () -> WorkManager) : ReminderScheduler {
    override suspend fun schedule() = withContext(Dispatchers.IO) {
        val request = PeriodicWorkRequestBuilder<ReturnToGameWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(24, TimeUnit.HOURS)
            .addTag(WORK_NAME)
            .build()
        manager().enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            .result.get(10, TimeUnit.SECONDS)
        Unit
    }
    override suspend fun cancel() = withContext(Dispatchers.IO) {
        manager().cancelUniqueWork(WORK_NAME).result.get(10, TimeUnit.SECONDS)
        Unit
    }
    companion object {
        const val WORK_NAME = "last-paycheck-return-reminder"
    }
}

/**
 * Delivers an opt-in reminder through the repository. Transient failures retry only while the attempt
 * count is below three; the worker does not simulate elapsed gameplay or grant rewards.
 */
class ReturnToGameWorker(
    context: Context,
    parameters: WorkerParameters,
    private val reminders: ReminderRepository
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = when (reminders.deliver()) {
        is DomainResult.Success -> Result.success()
        is DomainResult.Failure -> if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

/**
 * Creates only the known reminder worker with repository injection; returns null for worker classes
 * owned by other factories. Does not retain an Activity or user navigation state.
 */
class ReminderWorkerFactory(private val repository: () -> ReminderRepository) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? = if (workerClassName == ReturnToGameWorker::class.java.name) {
        ReturnToGameWorker(appContext, workerParameters, repository())
    } else {
        null
    }
}
