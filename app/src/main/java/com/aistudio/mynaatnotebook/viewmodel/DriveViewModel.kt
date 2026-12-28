package com.aistudio.mynaatnotebook.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.data.DriveSyncInterval
import com.aistudio.mynaatnotebook.data.SettingsStore
import com.aistudio.mynaatnotebook.data.shouldAutoSync
import com.aistudio.mynaatnotebook.data.drive.DriveBackupInfo
import com.aistudio.mynaatnotebook.data.drive.DriveException
import com.aistudio.mynaatnotebook.data.drive.DriveSyncAuthBridge
import com.aistudio.mynaatnotebook.data.drive.DriveSyncManager
import com.aistudio.mynaatnotebook.data.drive.DriveSyncScheduler
import com.aistudio.mynaatnotebook.data.drive.DriveSyncWorker
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/**
 * Google Drive backup state for Settings: connection, WorkManager-backed sync
 * (manual + foreground + periodic Daily/Weekly background auto-sync), restore
 * (download, then the shared merge/replace dialog takes over), and disconnect.
 *
 * Sync execution lives in [DriveSyncWorker] (WorkManager + `dataSync` foreground
 * service) so uploads survive screen-off, backgrounding, and process death.
 */
@HiltViewModel
class DriveViewModel @Inject constructor(
    private val driveManager: DriveSyncManager,
    private val driveScheduler: DriveSyncScheduler,
    private val authBridge: DriveSyncAuthBridge,
    private val settingsStore: SettingsStore,
    private val statusReporter: StatusReporter
) : ViewModel() {

    private val _connectedEmail = MutableStateFlow<String?>(null)
    val connectedEmail: StateFlow<String?> = _connectedEmail.asStateFlow()

    private val _lastSyncText = MutableStateFlow<String?>(null)
    /** Formatted last-sync time; null = connected but never synced. */
    val lastSyncText: StateFlow<String?> = _lastSyncText.asStateFlow()

    private val _autoSync = MutableStateFlow(false)
    val autoSync: StateFlow<Boolean> = _autoSync.asStateFlow()

    private val _syncInterval = MutableStateFlow(DriveSyncInterval.WEEKLY)
    val syncInterval: StateFlow<DriveSyncInterval> = _syncInterval.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    /**
     * Nine-fixes (flaw 6): Drive is connected but the last sync is over a
     * week old (or never happened) — the Settings Drive card shows a gentle
     * "sync now" nudge. The auto-sync default stays off; this only reminds.
     */
    private val _staleReminder = MutableStateFlow(false)
    val staleReminder: StateFlow<Boolean> = _staleReminder.asStateFlow()

    companion object {
        /** A Drive backup older than this counts as stale (flaw 6). */
        const val STALE_SYNC_THRESHOLD_MS = 7L * 24L * 60L * 60L * 1000L

        /**
         * Nine-fixes (flaw 6): true when Drive has never synced, or the
         * last sync is older than [STALE_SYNC_THRESHOLD_MS]. Pure, so the
         * rule is unit-testable.
         */
        fun isSyncStale(lastSyncAtMs: Long, nowMs: Long): Boolean =
            lastSyncAtMs <= 0L || nowMs - lastSyncAtMs >= STALE_SYNC_THRESHOLD_MS
    }

    private val _progress = MutableStateFlow<Float?>(null)
    val progress: StateFlow<Float?> = _progress.asStateFlow()

    /** The in-flight operation, so the progress row names it (not just %). */
    enum class DriveOp { SYNC, DOWNLOAD }

    private val _operation = MutableStateFlow<DriveOp?>(null)
    val operation: StateFlow<DriveOp?> = _operation.asStateFlow()

    private val _syncWaitingNetwork = MutableStateFlow(false)
    /** True when a manual/foreground sync is queued waiting for internet connectivity. */
    val syncWaitingNetwork: StateFlow<Boolean> = _syncWaitingNetwork.asStateFlow()

    private val _syncRetrying = MutableStateFlow(false)
    /** True when WorkManager is backing off to retry a transient sync failure. */
    val syncRetrying: StateFlow<Boolean> = _syncRetrying.asStateFlow()

    private val _consentNeeded = MutableStateFlow(false)
    /** True when background Drive sync paused awaiting Google permission (tap banner to allow). */
    val consentNeeded: StateFlow<Boolean> = _consentNeeded.asStateFlow()

    private var backgroundConsentIntent: Intent? = null

    private val _pendingRestoreUri = MutableStateFlow<Uri?>(null)
    /** Downloaded Drive backup awaiting the merge/replace choice. */
    val pendingRestoreUri: StateFlow<Uri?> = _pendingRestoreUri.asStateFlow()

    private val _restoreChoices = MutableStateFlow<List<DriveBackupInfo>?>(null)
    /**
     * UX batch 1 (audit B1): when Drive holds several backups, restore
     * shows them (newest first, with dates and entry counts) instead of
     * silently downloading the newest one.
     */
    val restoreChoices: StateFlow<List<DriveBackupInfo>?> = _restoreChoices.asStateFlow()

    private val _consentIntent = MutableStateFlow<Intent?>(null)
    /** Google permission screen to show so an interrupted action can retry. */
    val consentIntent: StateFlow<Intent?> = _consentIntent.asStateFlow()

    private enum class PendingAction { NONE, SYNC, DOWNLOAD }
    private var pendingAction = PendingAction.NONE

    /** The in-flight Drive restore download coroutine (sync runs in WorkManager). */
    private var downloadJob: Job? = null
    private var isDownloading: Boolean = false
    private var activeSyncWorkId: UUID? = null
    private var workerSyncActive: Boolean = false

    /** Stop an in-progress Drive sync (WorkManager) or restore download. */
    fun cancelDriveWork() {
        if (isDownloading) {
            downloadJob?.cancel()
            return
        }
        val workId = activeSyncWorkId
        viewModelScope.launch {
            driveScheduler.cancelActiveSync(workId)
        }
    }

    init {
        viewModelScope.launch { settingsStore.driveEmail.collect { _connectedEmail.value = it } }
        viewModelScope.launch { settingsStore.driveAutoSync.collect { _autoSync.value = it } }
        viewModelScope.launch { settingsStore.driveSyncInterval.collect { _syncInterval.value = it } }
        viewModelScope.launch {
            settingsStore.driveLastSyncAt.collect { at ->
                _lastSyncText.value = if (at > 0L) {
                    SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(at))
                } else null
            }
        }
        // Nine-fixes (flaw 6): the stale-sync nudge follows the connection
        // and the last-sync time together.
        viewModelScope.launch {
            combine(settingsStore.driveEmail, settingsStore.driveLastSyncAt) { email, at ->
                email != null && isSyncStale(at, System.currentTimeMillis())
            }.collect { _staleReminder.value = it }
        }
        // Surface background worker consent prompts as an explicit banner instead
        // of unexpectedly launching Google's OAuth dialog on opening Settings.
        viewModelScope.launch {
            authBridge.consentIntent.collect { intent ->
                if (intent != null) {
                    backgroundConsentIntent = intent
                    _consentNeeded.value = true
                    authBridge.consumeConsentIntent()
                }
            }
        }
        // Observe WorkManager sync state so progress survives screen-off, rotation, and restarts.
        viewModelScope.launch {
            driveScheduler.observeSyncWork().collect { infos ->
                // Ignore idle periodic schedules waiting for their next day/week window.
                val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
                val queuedOneTime = infos.firstOrNull {
                    DriveSyncScheduler.TAG_PERIODIC !in it.tags &&
                        (it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED)
                }
                val active = running ?: queuedOneTime
                activeSyncWorkId = active?.id
                workerSyncActive = active != null

                if (isDownloading) return@collect
                if (active != null) {
                    _isSyncing.value = true
                    _operation.value = DriveOp.SYNC
                    val waiting = active.state == WorkInfo.State.ENQUEUED ||
                        active.state == WorkInfo.State.BLOCKED
                    val retryAttempt = maxOf(
                        active.runAttemptCount,
                        active.progress.getInt(DriveSyncWorker.KEY_RETRY_ATTEMPT, 0)
                    )
                    val retrying = waiting && retryAttempt > 0
                    _syncRetrying.value = retrying
                    _syncWaitingNetwork.value = waiting && !retrying
                    _progress.value = if (!waiting) {
                        active.progress.getFloat(DriveSyncWorker.KEY_PROGRESS, 0f).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                } else {
                    _syncRetrying.value = false
                    _syncWaitingNetwork.value = false
                    _operation.value = null
                    _progress.value = null
                    _isSyncing.value = false
                }
            }
        }
        // The Google sign-in cache is the source of truth; mirror it into
        // the store and reconcile the background periodic schedule.
        viewModelScope.launch {
            val accountEmail = driveManager.signedInAccount()?.email
            val stored = settingsStore.driveEmail.first()
            val connected = when {
                accountEmail != null -> {
                    if (stored != accountEmail) settingsStore.setDriveEmail(accountEmail)
                    true
                }
                stored != null -> {
                    settingsStore.clearDriveState()
                    driveManager.clearPendingUpload()
                    false
                }
                else -> false
            }
            driveScheduler.reconcilePeriodicAutoSync(
                connected = connected,
                autoSyncEnabled = settingsStore.driveAutoSync.first(),
                interval = settingsStore.driveSyncInterval.first()
            )
        }
    }

    fun signInIntent(): Intent = driveManager.signInClient().signInIntent

    fun onSignInResult(data: Intent?) {
        val account = runCatching {
            GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        }.getOrNull()
        val email = account?.email
        if (email == null) {
            statusReporter.show(R.string.status_drive_sign_in_failed)
            return
        }
        viewModelScope.launch {
            settingsStore.setDriveEmail(email)
            driveScheduler.reconcilePeriodicAutoSync(
                connected = true,
                autoSyncEnabled = settingsStore.driveAutoSync.first(),
                interval = settingsStore.driveSyncInterval.first()
            )
        }
        statusReporter.show(R.string.status_drive_connected, email)
        // Audit round 2 (S1): never upload blindly on sign-in.
        viewModelScope.launch {
            driveManager.remoteBackups()
                .onSuccess { existing ->
                    if (existing.isEmpty()) {
                        enqueueManualSync()
                    } else {
                        statusReporter.show(R.string.status_drive_restore_available)
                    }
                }
                .onFailure { error ->
                    if (error !is CancellationException) {
                        statusReporter.show(R.string.status_drive_check_failed)
                    }
                }
        }
    }

    fun syncNow() = enqueueManualSync()

    /** Opens Google's consent screen when the user taps the permission banner. */
    fun launchPendingConsent() {
        val intent = backgroundConsentIntent ?: return
        backgroundConsentIntent = null
        _consentNeeded.value = false
        pendingAction = PendingAction.SYNC
        _consentIntent.value = intent
    }

    private fun enqueueManualSync() {
        if (_isSyncing.value || isDownloading || workerSyncActive) return
        _isSyncing.value = true
        _operation.value = DriveOp.SYNC
        _progress.value = 0f
        viewModelScope.launch {
            val enqueued = driveScheduler.enqueueManualSync()
            if (enqueued) {
                statusReporter.show(R.string.status_drive_sync_queued)
            } else if (!workerSyncActive) {
                _operation.value = null
                _progress.value = null
                _isSyncing.value = false
            }
        }
    }

    /**
     * Restore entry point (UX batch 1, audit B1): list the Drive backups
     * first. Exactly one backup downloads straight away; several open the
     * chooser — restore never silently means "the newest".
     */
    fun restoreLatest() {
        if (_isSyncing.value || isDownloading || workerSyncActive) return
        isDownloading = true
        _isSyncing.value = true
        _operation.value = DriveOp.DOWNLOAD
        _progress.value = 0f
        downloadJob = viewModelScope.launch {
            try {
                driveManager.remoteBackups()
                    .onSuccess { backups ->
                        when {
                            backups.isEmpty() ->
                                statusReporter.show(R.string.status_drive_no_backup)
                            backups.size == 1 -> downloadById(backups.first().fileId)
                            else -> {
                                val enriched = backups.map { info ->
                                    val titles = driveManager.peekBackupTitles(info.fileId)
                                        .getOrNull() ?: emptyList()
                                    info.copy(previewTitles = titles)
                                }
                                _restoreChoices.value = enriched
                            }
                        }
                    }
                    .onFailure { error ->
                        if (error is CancellationException) {
                            statusReporter.show(R.string.status_cancelled)
                        } else {
                            handleDriveError(error, PendingAction.DOWNLOAD)
                        }
                    }
            } finally {
                isDownloading = false
                downloadJob = null
                if (!workerSyncActive) {
                    _operation.value = null
                    _progress.value = null
                    _isSyncing.value = false
                }
            }
        }
    }

    /** The user picked one backup in the restore chooser: download it. */
    fun chooseRestoreBackup(info: DriveBackupInfo) {
        _restoreChoices.value = null
        if (_isSyncing.value || isDownloading || workerSyncActive) return
        isDownloading = true
        _isSyncing.value = true
        _operation.value = DriveOp.DOWNLOAD
        _progress.value = 0f
        downloadJob = viewModelScope.launch {
            try {
                downloadById(info.fileId)
            } finally {
                isDownloading = false
                downloadJob = null
                if (!workerSyncActive) {
                    _operation.value = null
                    _progress.value = null
                    _isSyncing.value = false
                }
            }
        }
    }

    fun dismissRestoreChoices() {
        _restoreChoices.value = null
    }

    /** Download one backup and hand it to the shared import dialog. */
    private suspend fun downloadById(fileId: String) {
        _progress.value = 0f
        statusReporter.show(R.string.status_drive_downloading)
        driveManager.downloadBackup(fileId) { p -> _progress.value = p.coerceIn(0f, 1f) }
            .onSuccess { file -> _pendingRestoreUri.value = Uri.fromFile(file) }
            .onFailure { error ->
                if (error is CancellationException) {
                    statusReporter.show(R.string.status_cancelled)
                } else {
                    handleDriveError(error, PendingAction.DOWNLOAD)
                }
            }
    }

    fun consumeRestoreUri() {
        _pendingRestoreUri.value = null
    }

    fun consumeConsentIntent() {
        _consentIntent.value = null
    }

    fun onConsentResult(granted: Boolean) {
        val action = pendingAction
        pendingAction = PendingAction.NONE
        if (!granted) {
            statusReporter.show(R.string.status_drive_consent_declined)
            return
        }
        when (action) {
            PendingAction.SYNC -> enqueueManualSync()
            PendingAction.DOWNLOAD -> restoreLatest()
            PendingAction.NONE -> Unit
        }
    }

    fun setAutoSync(enabled: Boolean) {
        _autoSync.value = enabled
        viewModelScope.launch {
            settingsStore.setDriveAutoSync(enabled)
            driveScheduler.reconcilePeriodicAutoSync(
                connected = settingsStore.driveEmail.first() != null,
                autoSyncEnabled = enabled,
                interval = settingsStore.driveSyncInterval.first()
            )
        }
    }

    fun setSyncInterval(interval: DriveSyncInterval) {
        _syncInterval.value = interval
        viewModelScope.launch {
            settingsStore.setDriveSyncInterval(interval)
            driveScheduler.reconcilePeriodicAutoSync(
                connected = settingsStore.driveEmail.first() != null,
                autoSyncEnabled = settingsStore.driveAutoSync.first(),
                interval = interval
            )
        }
    }

    /**
     * Foreground auto-sync check (called on app open): if auto-sync is on and
     * the library changed + interval elapsed, enqueue background WorkManager sync
     * (silent, resumable, survives screen-off). Periodic Daily/Weekly schedules
     * also run independently via WorkManager even when the app stays closed.
     */
    fun maybeAutoSync() {
        if (_isSyncing.value || isDownloading || workerSyncActive) return
        viewModelScope.launch {
            if (settingsStore.driveEmail.first() == null) return@launch
            if (!settingsStore.driveAutoSync.first()) return@launch
            val current = runCatching { driveManager.contentHash() }.getOrNull() ?: return@launch
            if (shouldAutoSync(
                    interval = settingsStore.driveSyncInterval.first(),
                    connected = true,
                    autoSyncOn = true,
                    hashChanged = current != settingsStore.driveLastHash.first(),
                    lastSyncAtMs = settingsStore.driveLastSyncAt.first(),
                    nowMs = System.currentTimeMillis()
                )
            ) {
                driveScheduler.enqueueAutoSync()
            }
        }
    }

    fun disconnect() {
        backgroundConsentIntent = null
        _consentNeeded.value = false
        viewModelScope.launch {
            driveScheduler.cancelAllSyncWork()
            driveManager.signOut()
            driveManager.clearPendingUpload()
            settingsStore.clearDriveState()
            statusReporter.show(R.string.status_drive_disconnected)
        }
    }

    private fun handleDriveError(error: Throwable, action: PendingAction) {
        val driveError = error as? DriveException
        when {
            driveError?.consentIntent != null -> {
                pendingAction = action
                _consentIntent.value = driveError.consentIntent
                statusReporter.show(R.string.status_drive_consent_needed)
            }
            driveError?.noBackup == true ->
                statusReporter.show(R.string.status_drive_no_backup)
            driveError?.needsReconnect == true -> {
                viewModelScope.launch {
                    driveScheduler.cancelAllSyncWork()
                    driveManager.clearPendingUpload()
                    settingsStore.clearDriveState()
                }
                statusReporter.show(R.string.status_drive_reconnect_needed)
            }
            action == PendingAction.DOWNLOAD -> statusReporter.show(
                R.string.status_drive_download_failed,
                StatusMessage.Res(driveError?.resId ?: R.string.status_error_unknown)
            )
            else -> statusReporter.show(
                R.string.status_drive_sync_failed,
                StatusMessage.Res(driveError?.resId ?: R.string.status_error_unknown)
            )
        }
    }
}
