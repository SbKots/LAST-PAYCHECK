package com.lastpaycheck.data.reminders

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.repository.NotificationAccess
import com.lastpaycheck.domain.repository.ReminderRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderWorkTest {
    private class Delivery : ReminderRepository {
        var deliveries = 0
        var fail = false
        override fun observeEnabled() = flowOf(DomainResult.Success(true))
        override fun access() = NotificationAccess(true, true)
        override suspend fun setEnabled(enabled: Boolean) = DomainResult.Success(Unit)
        override suspend fun reconcile() = DomainResult.Success(Unit)
        override suspend fun deliver(): DomainResult<Unit> {
            deliveries++
            return if (fail) {
                DomainResult.Failure(
                    GameError.StorageFailure
                )
            } else {
                DomainResult.Success(Unit)
            }
        }
    }

    @Test fun periodicWorkKeepsItsIdAcrossReconciliationRunsOfflineAndCancels() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val delivery = Delivery()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setExecutor(SynchronousExecutor())
                .setWorkerFactory(ReminderWorkerFactory { delivery }).build()
        )
        val manager = WorkManager.getInstance(context)
        val scheduler = WorkManagerReminderScheduler { manager }
        fun active() = manager.getWorkInfosForUniqueWork(WorkManagerReminderScheduler.WORK_NAME)
            .get(10, TimeUnit.SECONDS).filter { !it.state.isFinished }
        try {
            scheduler.schedule()
            val first = active().single()
            assertEquals(
                androidx.work.NetworkType.NOT_REQUIRED,
                first.constraints.requiredNetworkType
            )
            scheduler.schedule()
            assertEquals(first.id, active().single().id)
            val driver = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))
            driver.setInitialDelayMet(first.id)
            val deadline = android.os.SystemClock.uptimeMillis() + 10_000
            while (delivery.deliveries == 0) {
                assertTrue(android.os.SystemClock.uptimeMillis() < deadline)
                android.os.SystemClock.sleep(20)
            }
            assertEquals(1, delivery.deliveries)
            scheduler.cancel()
            assertTrue(active().isEmpty())
            assertEquals(WorkInfo.State.CANCELLED, manager.getWorkInfoById(first.id).get()?.state)
        } finally {
            scheduler.cancel()
        }
    }

    @Test fun workerUsesTheInjectedContractAndRetriesStorageErrorsOnlyABoundedNumberOfTimes() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val delivery = Delivery().apply { fail = true }
            val factory = ReminderWorkerFactory { delivery }
            val worker = TestListenableWorkerBuilder<ReturnToGameWorker>(
                context
            ).setWorkerFactory(factory).build()
            assertEquals(ListenableWorker.Result.retry(), worker.doWork())
            val exhausted = TestListenableWorkerBuilder<ReturnToGameWorker>(context)
                .setWorkerFactory(factory).setRunAttemptCount(3).build()
            assertEquals(ListenableWorker.Result.failure(), exhausted.doWork())
            assertEquals(2, delivery.deliveries)
        }
}
