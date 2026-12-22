package com.aistudio.mynaatnotebook.data.drive

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aistudio.mynaatnotebook.MainActivity
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.data.DriveSyncInterval
import com.aistudio.mynaatnotebook.data.LocaleHelper
import com.aistudio.mynaatnotebook.data.SettingsStore
import com.aistudio.mynaatnotebook.data.shouldAutoSync
import com.aistudio.mynaatnotebook.viewmodel.StatusMessage
import com.aistudio.mynaatnotebook.viewmodel.StatusReporter
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

/**
 * WorkManager worker running Google Drive backup sync as a `dataSync` foreground
 * service so uploads survive screen-off, app backgrounding, and OS process kills.
 *
 * Uses a Hilt [EntryPoint] rather than `hilt-work` to keep the dependency surface
 * minimal and compatible with default WorkManager initialization.
 */
class DriveSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DriveSyncEntryPoint {
        fun driveSyncManager(): DriveSyncManager
        fun settingsStore(): SettingsStore
        fun statusReporter(): StatusReporter
        fun authBridge(): DriveSyncAuthBridge
    }

    companion object {
        const val CHANNEL_ID = "drive_sync"
        const val NOTIFICATION_ID = 4102
        const val KEY_PROGRESS = "progress"
        const val KEY_STAGE = "stage"
        const val KEY_ERROR_RES_ID = "error_res_id"
        const val KEY_NEEDS_RECONNECT = "needs_reconnect"
        const val KEY_NEEDS_CONSENT = "needs_consent"
        private const val MAX_RETRY_ATTEMPTS = 4
        private const val TAG = "DriveSyncWorker"
    }

    private fun entryPoint(): DriveSyncEntryPoint =
        EntryPointAccessors.fromApplication(applicationContext, DriveSyncEntryPoint::class.java)

    private fun localizedContext(): Context = LocaleHelper.wrap(applicationContext)

    override suspend fun getForegroundInfo(): ForegroundInfo =
        buildForegroundInfo(progress = 0f, stage = SyncStage.PREPARING)

    override suspend fun doWork(): Result {
        val deps = entryPoint()
        val driveManager = deps.driveSyncManager()
        val settingsStore = deps.settingsStore()
        val statusReporter = deps.statusReporter()
        val authBridge = deps.authBridge()

        val manual = inputData.getBoolean(DriveSyncScheduler.INPUT_MANUAL, false)
        val periodic = inputData.getBoolean(DriveSyncScheduler.INPUT_PERIODIC, false)

        if (settingsStore.isDriveCancelRequested()) {
            driveManager.clearPendingUpload()
            settingsStore.setDriveCancelRequested(false)
            return Result.failure()
        }

        val email = settingsStore.driveEmail.first()
        if (email == null) {
            return Result.success()
        }

        var precomputedHash: String? = null
        if (!manual) {
            if (!settingsStore.driveAutoSync.first()) return Result.success()
            val currentHash = runCatching { driveManager.contentHash() }.getOrNull()
                ?: return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            val lastHash = settingsStore.driveLastHash.first()
            val lastSyncAt = settingsStore.driveLastSyncAt.first()
            // Periodic WorkManager runs already enforce the daily/weekly window (with flex),
            // so pass OPEN to avoid skipping a flex-early run by an hour or two.
            val effectiveInterval = if (periodic) DriveSyncInterval.OPEN
            else settingsStore.driveSyncInterval.first()
            if (!shouldAutoSync(
                    interval = effectiveInterval,
                    connected = true,
                    autoSyncOn = true,
                    hashChanged = currentHash != lastHash,
                    lastSyncAtMs = lastSyncAt,
                    nowMs = System.currentTimeMillis()
                )
            ) {
                return Result.success()
            }
            precomputedHash = currentHash
        }

        // Promote to a dataSync foreground service so Android keeps the process
        // and network alive when the screen turns off or the user leaves the app.
        tryPromoteForeground(progress = 0f, stage = SyncStage.PREPARING)
        setProgress(workDataOf(KEY_PROGRESS to 0f, KEY_STAGE to SyncStage.PREPARING.name))

        var lastProgress = 0f
        var lastStage = SyncStage.PREPARING
        val updates = Channel<Pair<Float, SyncStage>>(Channel.CONFLATED)

        val result = supervisorScope {
            val reporterJob = launch(Dispatchers.IO) {
                var lastNotifTimeMs = 0L
                var lastNotifPct = -1
                var lastNotifStage: SyncStage? = null
                for ((progress, stage) in updates) {
                    val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
                    val now = System.currentTimeMillis()
                    if (pct != lastNotifPct || stage != lastNotifStage || now - lastNotifTimeMs >= 250L) {
                        lastNotifPct = pct
                        lastNotifStage = stage
                        lastNotifTimeMs = now
                        runCatching {
                            setProgress(workDataOf(KEY_PROGRESS to progress.coerceIn(0f, 1f), KEY_STAGE to stage.name))
                        }
                        tryPromoteForeground(progress.coerceIn(0f, 1f), stage)
                    }
                }
            }

            try {
                if (manual && runAttemptCount == 0) {
                    statusReporter.show(R.string.status_drive_syncing)
                }
                driveManager.syncNow(
                    knownHash = precomputedHash,
                    onProgress = { p ->
                        lastProgress = p.coerceIn(0f, 1f)
                        updates.trySend(lastProgress to lastStage)
                    },
                    onStage = { stage ->
                        lastStage = stage
                        updates.trySend(lastProgress to stage)
                    },
                    isUserCancel = { isUserCancelled(settingsStore) }
                )
            } finally {
                updates.close()
                reporterJob.join()
            }
        }

        return result.fold(
            onSuccess = { outcome ->
                when (outcome) {
                    is SyncOutcome.Uploaded -> {
                        statusReporter.showPlural(
                            R.plurals.status_drive_sync_success, outcome.count, outcome.count
                        )
                        if (outcome.skippedAudio > 0) {
                            statusReporter.showPlural(
                                R.plurals.status_export_audio_skipped,
                                outcome.skippedAudio, outcome.skippedAudio
                            )
                        }
                    }
                    SyncOutcome.SkippedEmpty -> {
                        if (manual) statusReporter.show(R.string.status_drive_empty_skipped)
                    }
                }
                Result.success()
            },
            onFailure = { error ->
                if (error is CancellationException) {
                    if (isUserCancelled(settingsStore)) {
                        runCatching { driveManager.clearPendingUpload() }
                        runCatching { settingsStore.setDriveCancelRequested(false) }
                        statusReporter.show(R.string.status_cancelled)
                    }
                    throw error
                }
                val driveError = error as? DriveException
                when {
                    driveError?.consentIntent != null -> {
                        authBridge.publishConsentIntent(driveError.consentIntent)
                        if (manual) statusReporter.show(R.string.status_drive_consent_needed)
                        Result.failure(workDataOf(KEY_NEEDS_CONSENT to true))
                    }
                    driveError?.needsReconnect == true -> {
                        settingsStore.clearDriveState()
                        driveManager.clearPendingUpload()
                        statusReporter.show(R.string.status_drive_reconnect_needed)
                        Result.failure(workDataOf(KEY_NEEDS_RECONNECT to true))
                    }
                    (driveError?.isRetryable == true || driveError == null) &&
                        runAttemptCount < MAX_RETRY_ATTEMPTS -> {
                        if (manual && runAttemptCount == 0) {
                            statusReporter.show(R.string.status_drive_sync_retrying)
                        }
                        Result.retry()
                    }
                    else -> {
                        val resId = driveError?.resId ?: R.string.status_error_unknown
                        statusReporter.show(
                            R.string.status_drive_sync_failed,
                            StatusMessage.Res(resId)
                        )
                        Result.failure(workDataOf(KEY_ERROR_RES_ID to resId))
                    }
                }
            }
        )
    }

    private suspend fun isUserCancelled(settingsStore: SettingsStore): Boolean {
        if (settingsStore.isDriveCancelRequested()) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP
    }

    private suspend fun tryPromoteForeground(progress: Float, stage: SyncStage) {
        try {
            setForeground(buildForegroundInfo(progress, stage))
        } catch (e: Exception) {
            // Android 12+ may deny FGS promotion during background periodic runs;
            // keep running as a standard WorkManager job instead of crashing.
            Log.w(TAG, "Foreground promotion unavailable; continuing in WorkManager", e)
        }
    }

    private fun buildForegroundInfo(progress: Float, stage: SyncStage): ForegroundInfo {
        val ctx = localizedContext()
        ensureChannel(ctx)
        val pct = (progress.coerceIn(0f, 1f) * 100f).toInt()
        val indeterminate = stage == SyncStage.PREPARING && pct == 0 || stage == SyncStage.VERIFYING
        val contentText = when (stage) {
            SyncStage.PREPARING -> ctx.getString(R.string.drive_sync_notif_preparing)
            SyncStage.UPLOADING -> ctx.getString(R.string.drive_sync_notif_uploading, pct)
            SyncStage.RESUMING -> ctx.getString(R.string.drive_sync_notif_resuming, pct)
            SyncStage.VERIFYING -> ctx.getString(R.string.drive_sync_notif_verifying)
        }
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_naatbook)
            .setContentTitle(ctx.getString(R.string.drive_sync_notif_title))
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, pct, indeterminate)
            .addAction(
                0,
                ctx.getString(R.string.common_cancel),
                cancelIntent
            )
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.drive_sync_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = ctx.getString(R.string.drive_sync_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
