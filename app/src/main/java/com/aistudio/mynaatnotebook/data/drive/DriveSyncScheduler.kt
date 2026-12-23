package com.aistudio.mynaatnotebook.data.drive

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.aistudio.mynaatnotebook.data.DriveSyncInterval
import com.aistudio.mynaatnotebook.data.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure policy rule for whether background periodic WorkManager sync should
 * be registered. Only DAILY and WEEKLY use periodic background work; OPEN
 * triggers on app open (and manual "Sync now" uses one-time expedited work).
 */
internal fun shouldSchedulePeriodicDriveSync(
    connected: Boolean,
    autoSyncEnabled: Boolean,
    interval: DriveSyncInterval
): Boolean = connected && autoSyncEnabled &&
    (interval == DriveSyncInterval.DAILY || interval == DriveSyncInterval.WEEKLY)

/**
 * Schedules, reconciles, observes, and cancels Google Drive sync work via
 * WorkManager so uploads finish reliably across screen-off, backgrounding,
 * and process death.
 */
@Singleton
class DriveSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsStore: SettingsStore
) {
    companion object {
        const val UNIQUE_SYNC_WORK = "naatbook_drive_sync"
        const val UNIQUE_PERIODIC_WORK = "naatbook_drive_periodic_sync"
        const val TAG_SYNC = "drive_sync"
        const val TAG_PERIODIC = "drive_sync_periodic"
        const val INPUT_MANUAL = "manual"
        const val INPUT_PERIODIC = "periodic"
        const val INPUT_ENQUEUED_AT_MS = "enqueued_at_ms"
        private const val BACKOFF_SECONDS = 30L
    }

    private fun workManager(): WorkManager = WorkManager.getInstance(context)

    private fun networkConstraint(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Enqueue a user-initiated "Sync now" backup (expedited, network-aware, resumable).
     * Returns true only if a new run was queued; false when a sync is already running or waiting.
     */
    suspend fun enqueueManualSync(): Boolean {
        val wm = workManager()
        val existing = runCatching { wm.getWorkInfosForUniqueWork(UNIQUE_SYNC_WORK).get() }
            .getOrNull()
            .orEmpty()
        if (existing.any {
                it.state == WorkInfo.State.RUNNING ||
                    it.state == WorkInfo.State.ENQUEUED ||
                    it.state == WorkInfo.State.BLOCKED
            }
        ) {
            return false
        }
        val enqueuedAt = System.currentTimeMillis()
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(networkConstraint())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(TAG_SYNC)
            .setInputData(
                workDataOf(
                    INPUT_MANUAL to true,
                    INPUT_PERIODIC to false,
                    INPUT_ENQUEUED_AT_MS to enqueuedAt
                )
            )
            .build()
        wm.enqueueUniqueWork(UNIQUE_SYNC_WORK, ExistingWorkPolicy.KEEP, request)
        return true
    }

    /** Enqueue a silent foreground-triggered auto-sync check (network-aware, resumable). */
    suspend fun enqueueAutoSync(): UUID {
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setConstraints(networkConstraint())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(TAG_SYNC)
            .setInputData(
                workDataOf(
                    INPUT_MANUAL to false,
                    INPUT_PERIODIC to false,
                    INPUT_ENQUEUED_AT_MS to System.currentTimeMillis()
                )
            )
            .build()
        workManager().enqueueUniqueWork(UNIQUE_SYNC_WORK, ExistingWorkPolicy.KEEP, request)
        return request.id
    }

    /**
     * Keep WorkManager's periodic background schedule aligned with Settings.
     * DAILY runs about once a day (2h flex); WEEKLY about once a week (6h flex).
     */
    fun reconcilePeriodicAutoSync(
        connected: Boolean,
        autoSyncEnabled: Boolean,
        interval: DriveSyncInterval
    ) {
        val wm = workManager()
        if (!shouldSchedulePeriodicDriveSync(connected, autoSyncEnabled, interval)) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }
        val (repeatDays, flexHours) = when (interval) {
            DriveSyncInterval.DAILY -> 1L to 2L
            DriveSyncInterval.WEEKLY -> 7L to 6L
            DriveSyncInterval.OPEN -> return
        }
        val request = PeriodicWorkRequestBuilder<DriveSyncWorker>(
            repeatDays, TimeUnit.DAYS,
            flexHours, TimeUnit.HOURS
        )
            .setConstraints(networkConstraint())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .addTag(TAG_SYNC)
            .addTag(TAG_PERIODIC)
            .setInputData(workDataOf(INPUT_MANUAL to false, INPUT_PERIODIC to true))
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    /**
     * Cancels the currently active sync run without tearing down future
     * Daily/Weekly periodic schedules.
     */
    suspend fun cancelActiveSync(activeWorkId: UUID? = null) {
        settingsStore.recordDriveCancel(activeWorkId?.toString(), System.currentTimeMillis())
        val wm = workManager()
        if (activeWorkId != null) {
            // Cancelling a specific periodic WorkInfo ID would cancel its recurrence;
            // only target it directly when it is a one-time sync, and otherwise stop
            // the unique one-time queue while the worker exits on cancel token.
            wm.cancelUniqueWork(UNIQUE_SYNC_WORK)
            val info = runCatching { wm.getWorkInfoById(activeWorkId).get() }.getOrNull()
            if (info != null && TAG_PERIODIC !in info.tags) {
                wm.cancelWorkById(activeWorkId)
            }
        } else {
            wm.cancelUniqueWork(UNIQUE_SYNC_WORK)
        }
    }

    /** Cancels all Drive sync work (used on account disconnect). */
    suspend fun cancelAllSyncWork() {
        settingsStore.recordDriveCancel(null, System.currentTimeMillis())
        val wm = workManager()
        wm.cancelUniqueWork(UNIQUE_SYNC_WORK)
        wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
    }

    fun observeSyncWork(): Flow<List<WorkInfo>> = workManager().getWorkInfosByTagFlow(TAG_SYNC)
}
