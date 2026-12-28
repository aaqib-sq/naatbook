package com.aistudio.mynaatnotebook.data.drive

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.data.BackupManager
import com.aistudio.mynaatnotebook.data.SettingsStore
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A Drive sync failure with enough structure for the UI and WorkManager to react:
 * reconnect the account, ask for consent, retry transient errors, or report "no backup yet".
 */
class DriveException(
    message: String,
    val needsReconnect: Boolean = false,
    val noBackup: Boolean = false,
    val consentIntent: Intent? = null,
    val isRetryable: Boolean = false,
    /**
     * Audit fix M3: the LOCALIZED string for the UI. The raw [message] is
     * English (sometimes raw API/IO text) and must never reach a toast —
     * DriveViewModel renders only this resId now, so Urdu mode never
     * shows raw English errors.
     */
    @StringRes val resId: Int = R.string.status_error_unknown
) : IOException(message)

/** High-level stage reported while syncing so UI/notification copy stays accurate. */
enum class SyncStage { PREPARING, UPLOADING, RESUMING, VERIFYING }

/** One backup file stored in the Drive folder. */
data class DriveBackupInfo(
    val fileId: String,
    val name: String,
    val createdAtMs: Long?,
    /** Nine-fixes (flaw 9): first few entry titles, for the restore chooser preview. */
    val previewTitles: List<String> = emptyList()
)

/**
 * Entry count encoded in a Drive backup file name ("...-n42.zip", written
 * by sync since the count-in-name change); null for older names.
 */
fun driveBackupEntryCount(fileName: String): Int? =
    Regex("""-n(\d+)\.zip$""").find(fileName)?.groupValues?.get(1)?.toIntOrNull()

/**
 * Nine-fixes (flaw 5): the fileId rotation must never delete — the
 * OLDEST backup that actually holds entries. An empty backup is never a
 * safe copy; a backup whose name carries no count (pre-count names) is
 * treated as holding entries. Null when no backup qualifies. Pure, so
 * the pinning rule is unit-testable without Drive.
 */
fun selectPinnedBackupId(backupsNewestFirst: List<DriveBackupInfo>): String? =
    backupsNewestFirst.asReversed()
        .firstOrNull { info ->
            val n = driveBackupEntryCount(info.name)
            n == null || n > 0
        }?.fileId

/** Outcome of a sync attempt (audit round 2, S1/S2). */
sealed interface SyncOutcome {
    /**
     * A backup was uploaded; [count] entries went up. [skippedAudio] is
     * how many of those entries lost their audio to missing files
     * (nine-fixes flaw 3) — the backup is saved, but the user is told.
     */
    data class Uploaded(val count: Int, val skippedAudio: Int = 0) : SyncOutcome

    /**
     * Nothing was uploaded: the local library is empty. An empty library
     * never syncs (nine-fixes flaw 2) — there is nothing to back up, and
     * an empty upload could evict real backups through rotation.
     */
    data object SkippedEmpty : SyncOutcome
}

private class DriveHttpException(
    val code: Int,
    message: String,
    val reason: String? = null
) : IOException(message) {
    val isRetryable: Boolean get() = code == 408 || code == 429 || code in 500..599
    val isQuotaExceeded: Boolean
        get() = code == 403 && (
            reason.equals("storageQuotaExceeded", ignoreCase = true) ||
                reason.equals("quotaExceeded", ignoreCase = true) ||
                message?.contains("quota", ignoreCase = true) == true
            )
}

private class SessionExpiredException : IOException("Resumable upload session expired")

private data class UploadedFileMeta(val id: String, val md5Checksum: String?)

private sealed interface SessionStatus {
    data class Complete(val meta: UploadedFileMeta) : SessionStatus
    data class Incomplete(val nextOffset: Long) : SessionStatus
    data object Expired : SessionStatus
}

/**
 * Google Drive sync for the same backup ZIP the local export produces.
 *
 * Sign-in is the system Google account picker (play-services-auth); file
 * access uses the Drive REST API directly with an OAuth token for the
 * drive.file scope, so backups land in a normal, user-visible folder the
 * user can inspect in their own Drive app. Only the newest [KEEP_BACKUPS]
 * backups are kept (plus one pinned safe copy); older ones are deleted
 * after each successful upload.
 *
 * Performance & reliability:
 * - Reuses a cached folderId per account (invalidated on 404 or sign-out).
 * - Streams uploads in 4 MiB chunks with a 64 KiB buffer (low memory, far fewer round-trips).
 * - Drains/closes every HTTP response stream so keep-alive sockets are reused.
 * - Uses a shared daemon ExecutorService instead of spawning a thread per chunk.
 * - Requests `fields=id,md5Checksum` on upload completion to skip the extra GET.
 * - Persists the resumable session URI + staged ZIP so transient drops and OS
 *   worker restarts resume from the server-acknowledged byte offset.
 */
@Singleton
class DriveSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupManager: BackupManager,
    private val settingsStore: SettingsStore
) {
    companion object {
        const val FOLDER_NAME = "NaatBook Backup"
        /**
         * Audit fix (stage 1): a Drive restore downloads the newest backup
         * here in app-private cache; [com.aistudio.mynaatnotebook.viewmodel.BackupViewModel]
         * deletes it once the import no longer needs it (success or failure).
         */
        const val RESTORE_ZIP_NAME = "drive-restore.zip"
        const val STAGED_UPLOAD_ZIP_NAME = "drive-sync-upload.zip"
        const val BACKUP_FILE_PREFIX = "naatbook-backup-"
        private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val TOKEN_SCOPE = "oauth2:$DRIVE_FILE_SCOPE"
        private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        // 4 MiB: multiple of 256 KiB; uploads <= 4 MiB complete in a single PUT,
        // while still finishing comfortably within readTimeout on slow mobile links.
        private const val CHUNK_SIZE = 4 * 1024 * 1024
        private const val KEEP_BACKUPS = 3
        private const val BUFFER_SIZE = 64 * 1024
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MAX_CHUNK_RETRIES = 3
        private val RETRY_BACKOFFS_MS = longArrayOf(1_000L, 2_000L, 4_000L)
    }

    private val threadCounter = AtomicInteger(1)
    private val httpExecutor: ExecutorService = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "drive-http-${threadCounter.getAndIncrement()}").apply { isDaemon = true }
    }

    fun signInClient(): GoogleSignInClient {
        val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DRIVE_FILE_SCOPE))
            .build()
        return GoogleSignIn.getClient(context, options)
    }

    fun signedInAccount(): GoogleSignInAccount? = GoogleSignIn.getLastSignedInAccount(context)

    /** Local sign-out only; backups already in Drive are untouched. */
    fun signOut() {
        runCatching { signInClient().signOut() }
    }

    /** Clears any saved resumable upload session and deletes the staged upload ZIP. */
    suspend fun clearPendingUpload() = withContext(Dispatchers.IO) {
        settingsStore.setDrivePendingSessionJson(null)
        runCatching { File(context.cacheDir, STAGED_UPLOAD_ZIP_NAME).delete() }
    }

    /** Fingerprint of the current library, for change detection. */
    suspend fun contentHash(): String = backupManager.contentHash()

    /**
     * Build (or resume) the backup ZIP and upload it to Drive, verify MD5,
     * prune old backups, and record the sync bookkeeping.
     *
     * Empty-library guard: an empty local library NEVER uploads.
     *
     * When [knownHash] is supplied (e.g. by auto-sync after checking change detection),
     * we avoid reading Room + fonts a second time.
     *
     * [isUserCancel] distinguishes an explicit user cancel (which discards the staged
     * ZIP, resumable session, and any orphan remote file) from an OS worker stop
     * (which preserves the session so WorkManager's retry resumes where it left off).
     */
    suspend fun syncNow(
        onProgress: (Float) -> Unit,
        knownHash: String? = null,
        onStage: (SyncStage) -> Unit = {},
        isUserCancel: suspend () -> Boolean = { settingsStore.isDriveCancelRequested() }
    ): Result<SyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            // Best-effort cleanup of abandoned staging files from prior process kills.
            backupManager.pruneStaleBackupTemps()

            val account = signedInAccount()
                ?: throw DriveException("Not connected", needsReconnect = true)
            val accountEmail = account.email
                ?: throw DriveException("Google account unavailable", needsReconnect = true)

            val hash = knownHash ?: backupManager.contentHash()
            val staged = File(context.cacheDir, STAGED_UPLOAD_ZIP_NAME)
            val existingSession = ResumableUploadSession.fromJson(
                settingsStore.getDrivePendingSessionJson()
            )
            val nowMs = System.currentTimeMillis()
            val canReuseSession = existingSession != null && existingSession.isUsableFor(
                currentEmail = accountEmail,
                currentHash = hash,
                nowMs = nowMs,
                stagedExists = staged.isFile,
                stagedLength = if (staged.isFile) staged.length() else -1L
            ) && md5Hex(staged).equals(existingSession.stagedMd5, ignoreCase = true)

            var activeSession: ResumableUploadSession?
            val stagedMd5: String
            val entryCount: Int
            val skippedAudio: Int
            val backupFileName: String

            if (canReuseSession && existingSession != null) {
                activeSession = existingSession
                stagedMd5 = existingSession.stagedMd5
                entryCount = existingSession.entryCount
                skippedAudio = existingSession.skippedAudio
                backupFileName = existingSession.fileName
                onStage(SyncStage.RESUMING)
            } else {
                // Any old session no longer matches the library or file — clear it.
                if (existingSession != null) {
                    settingsStore.setDrivePendingSessionJson(null)
                }
                // Empty-library pre-check before zipping custom fonts or staging a ZIP.
                if (DriveSyncPolicy.decideUpload(backupManager.entryCount()) ==
                    UploadDecision.SKIP_EMPTY_OVER_EXISTING
                ) {
                    clearPendingUpload()
                    return@runCatching SyncOutcome.SkippedEmpty
                }
                activeSession = null
                onStage(SyncStage.PREPARING)
                onProgress(0f)
                val exportResult = try {
                    backupManager.exportBackupToFile(staged) { p ->
                        onProgress((p * 0.25f).coerceIn(0f, 0.25f))
                    }.getOrThrow()
                } catch (e: Throwable) {
                    runCatching { clearPendingUpload() }
                    throw e
                }
                entryCount = exportResult.count
                skippedAudio = exportResult.skippedAudio
                if (DriveSyncPolicy.decideUpload(entryCount) ==
                    UploadDecision.SKIP_EMPTY_OVER_EXISTING
                ) {
                    clearPendingUpload()
                    return@runCatching SyncOutcome.SkippedEmpty
                }
                stagedMd5 = md5Hex(staged)
                backupFileName = BACKUP_FILE_PREFIX +
                    SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) +
                    "-n$entryCount.zip"
                onProgress(0.25f)
            }

            var uploadedMeta: UploadedFileMeta? = null
            var clearOnFailure = false
            try {
                // Token refresh inside withApi never rebuilds the staged ZIP.
                uploadedMeta = withApi(account) { token ->
                    // 1. Try resuming the persisted session if we have one.
                    var session = activeSession
                    if (session != null) {
                        when (val status = querySessionStatusWithRetry(token, session.sessionUri, session.totalBytes)) {
                            is SessionStatus.Complete -> return@withApi status.meta
                            is SessionStatus.Incomplete -> {
                                onStage(SyncStage.RESUMING)
                                onProgress(uploadMappedProgress(status.nextOffset, session.totalBytes))
                                try {
                                    return@withApi uploadFromOffset(
                                        token = token,
                                        session = session,
                                        file = staged,
                                        initialOffset = status.nextOffset,
                                        onProgress = onProgress
                                    )
                                } catch (_: SessionExpiredException) {
                                    settingsStore.setDrivePendingSessionJson(null)
                                    session = null
                                    activeSession = null
                                }
                            }
                            SessionStatus.Expired -> {
                                settingsStore.setDrivePendingSessionJson(null)
                                session = null
                                activeSession = null
                            }
                        }
                    }

                    // 2. Start a fresh resumable upload session using the cached folderId when available.
                    onStage(SyncStage.UPLOADING)
                    val sessionUri = createResumableSessionWithCachedFolder(
                        token = token,
                        accountEmail = accountEmail,
                        file = staged,
                        fileName = backupFileName
                    )
                    val freshSession = ResumableUploadSession(
                        sessionUri = sessionUri,
                        fileName = backupFileName,
                        contentHash = hash,
                        entryCount = entryCount,
                        skippedAudio = skippedAudio,
                        totalBytes = staged.length(),
                        stagedFileName = staged.name,
                        stagedMd5 = stagedMd5,
                        accountEmail = accountEmail,
                        createdAtMs = System.currentTimeMillis()
                    )
                    settingsStore.setDrivePendingSessionJson(freshSession.toJson())
                    activeSession = freshSession

                    uploadFromOffset(
                        token = token,
                        session = freshSession,
                        file = staged,
                        initialOffset = 0L,
                        onProgress = onProgress
                    )
                }

                // 3. Verify integrity using inline md5Checksum first (fallback GET only if absent).
                onStage(SyncStage.VERIFYING)
                onProgress(0.95f)
                val meta = uploadedMeta
                withApi(account) { token ->
                    // Let IOException/DriveHttpException propagate so verification never silently skips.
                    val remoteMd5 = meta.md5Checksum ?: remoteMd5(token, meta.id)
                    if (remoteMd5 != null && !remoteMd5.equals(stagedMd5, ignoreCase = true)) {
                        clearOnFailure = true
                        runCatching { deleteFile(token, meta.id) }
                        throw DriveException(
                            "Upload verification failed — please sync again",
                            isRetryable = false,
                            resId = R.string.status_drive_error_verify
                        )
                    }

                    // Once verified, cancelling during old-backup rotation must never delete this backup.
                    uploadedMeta = null

                    // 4. Rotation: keep newest KEEP_BACKUPS + oldest non-empty pinned backup.
                    if (entryCount > 0) {
                        val folderId = resolveCachedOrFindFolder(token, accountEmail)
                        val all = listBackups(token, folderId)
                        val pinnedId = selectPinnedBackupId(all)
                        all.drop(KEEP_BACKUPS)
                            .filter { it.fileId != pinnedId }
                            .forEach { old ->
                                currentCoroutineContext().ensureActive()
                                runCatching { deleteFile(token, old.fileId) }
                            }
                    }
                }

                settingsStore.recordDriveSync(System.currentTimeMillis(), hash)
                clearPendingUpload()
                onProgress(1f)
                SyncOutcome.Uploaded(entryCount, skippedAudio)
            } catch (e: CancellationException) {
                val userCancelled = runCatching {
                    withContext(NonCancellable) { isUserCancel() }
                }.getOrDefault(false)
                if (userCancelled) {
                    // Explicit user cancel: discard session, staged ZIP, and orphan upload.
                    uploadedMeta?.let { meta ->
                        runCatching {
                            withContext(NonCancellable) {
                                val token = accessToken(account)
                                deleteFile(token, meta.id)
                            }
                        }
                    }
                    withContext(NonCancellable) { clearPendingUpload() }
                }
                // OS worker preemption: keep session + staged ZIP so retry resumes.
                throw e
            } catch (e: Throwable) {
                if (clearOnFailure) {
                    runCatching { clearPendingUpload() }
                }
                throw e
            }
        }
    }

    /**
     * Metadata of the backups currently in the Drive folder (newest first);
     * an absent folder reads as an empty list. Cheap — no file downloads.
     * Used to decide whether a sign-in should upload anything at all.
     */
    suspend fun remoteBackups(): Result<List<DriveBackupInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val account = signedInAccount()
                ?: throw DriveException("Not connected", needsReconnect = true)
            withApi(account) { token ->
                val folderId = findFolder(token)
                if (folderId == null) emptyList() else listBackups(token, folderId)
            }
        }
    }

    /** Download the newest Drive backup into the cache dir for restore. */
    suspend fun downloadLatest(onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = signedInAccount()
                    ?: throw DriveException("Not connected", needsReconnect = true)
                withApi(account) { token ->
                    val folderId = findFolder(token)
                        ?: throw DriveException("No backup found in Drive", noBackup = true)
                    val newest = listBackups(token, folderId).firstOrNull()
                        ?: throw DriveException("No backup found in Drive", noBackup = true)
                    val target = File(context.cacheDir, RESTORE_ZIP_NAME)
                    downloadFile(token, newest.fileId, target, onProgress)
                    target
                }
            }
        }

    /** Download one chosen Drive backup into the cache dir for restore. */
    suspend fun downloadBackup(fileId: String, onProgress: (Float) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = signedInAccount()
                    ?: throw DriveException("Not connected", needsReconnect = true)
                withApi(account) { token ->
                    val target = File(context.cacheDir, RESTORE_ZIP_NAME)
                    downloadFile(token, fileId, target, onProgress)
                    target
                }
            }
        }

    /**
     * Nine-fixes (flaw 9): the first [maxTitles] entry titles of one Drive
     * backup, for the restore chooser preview. Streams only the leading
     * manifest entry directly from the HTTP response (B4).
     */
    suspend fun peekBackupTitles(fileId: String, maxTitles: Int = 3): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = signedInAccount()
                    ?: throw DriveException("Not connected", needsReconnect = true)
                withApi(account) { token ->
                    val conn = openConnection("$FILES_URL/$fileId?alt=media", token, "GET")
                    cancellableExchange(conn) { c ->
                        val code = c.responseCode
                        if (code !in 200..299) {
                            val (msg, reason) = errorDetail(c)
                            drainAndClose(c)
                            throw DriveHttpException(code, msg, reason)
                        }
                        try {
                            c.inputStream.use { input ->
                                backupManager.peekEntryTitlesSync(input, maxTitles).getOrThrow()
                            }
                        } finally {
                            // Stop reading immediately after the leading manifest entry.
                            runCatching { c.disconnect() }
                        }
                    }
                }
            }
        }

    // --- Auth plumbing -------------------------------------------------

    private suspend fun accessToken(account: GoogleSignInAccount): String =
        withContext(Dispatchers.IO) {
            val acct = account.account
                ?: throw DriveException("Google account unavailable", needsReconnect = true)
            try {
                GoogleAuthUtil.getToken(context, acct, TOKEN_SCOPE)
            } catch (e: UserRecoverableAuthException) {
                throw DriveException("Google permission needed", consentIntent = e.intent)
            } catch (e: IOException) {
                throw DriveException(
                    e.message ?: "Network error",
                    isRetryable = true,
                    resId = R.string.status_drive_error_network
                )
            } catch (e: Exception) {
                throw DriveException(
                    e.message ?: "Could not get Google permission", needsReconnect = true
                )
            }
        }

    /**
     * Run [block] with a valid token. A 401 gets exactly one retry with a
     * fresh token (the cached one may have been revoked or expired); a
     * second 401 means the connection itself is broken.
     */
    private suspend fun <T> withApi(account: GoogleSignInAccount, block: suspend (String) -> T): T {
        fun mapHttpError(e: DriveHttpException): DriveException = when {
            e.isQuotaExceeded -> DriveException(
                e.message ?: "Google Drive storage is full",
                isRetryable = false,
                resId = R.string.status_drive_error_quota
            )
            e.isRetryable -> DriveException(
                e.message ?: "Drive error ${e.code}",
                isRetryable = true,
                resId = R.string.status_drive_error_network
            )
            else -> DriveException(
                e.message ?: "Drive error ${e.code}",
                isRetryable = false,
                resId = R.string.status_drive_error_generic
            )
        }
        var token = accessToken(account)
        try {
            return block(token)
        } catch (e: DriveHttpException) {
            if (e.code != 401) throw mapHttpError(e)
        } catch (e: IOException) {
            if (e is DriveException || e is CancellationException) throw e
            throw DriveException(
                e.message ?: "Network error",
                isRetryable = true,
                resId = R.string.status_drive_error_network
            )
        }
        runCatching { GoogleAuthUtil.invalidateToken(context, token) }
        token = accessToken(account)
        try {
            return block(token)
        } catch (e: DriveHttpException) {
            if (e.code == 401) {
                throw DriveException("Session expired — connect again", needsReconnect = true)
            }
            throw mapHttpError(e)
        } catch (e: IOException) {
            if (e is DriveException || e is CancellationException) throw e
            throw DriveException(
                e.message ?: "Network error",
                isRetryable = true,
                resId = R.string.status_drive_error_network
            )
        }
    }

    // --- Drive REST ----------------------------------------------------

    private fun openConnection(url: String, token: String, method: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.setRequestProperty("Authorization", "Bearer $token")
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.useCaches = false
        return conn
    }

    private fun errorDetail(conn: HttpURLConnection): Pair<String, String?> {
        val body = runCatching {
            conn.errorStream?.bufferedReader()?.use { it.readText() }
        }.getOrNull().orEmpty()
        val parsed = runCatching {
            val errObj = JSONObject(body).optJSONObject("error")
            val msg = errObj?.optString("message")?.takeIf { it.isNotBlank() }
            val reason = errObj?.optJSONArray("errors")
                ?.optJSONObject(0)
                ?.optString("reason")
                ?.takeIf { it.isNotBlank() }
            msg to reason
        }.getOrNull()
        val message = parsed?.first ?: "Google Drive error (${conn.responseCode})"
        return message to parsed?.second
    }

    private fun errorMessage(conn: HttpURLConnection): String = errorDetail(conn).first

    private fun checkedBody(conn: HttpURLConnection): String {
        val code = conn.responseCode
        if (code !in 200..299) {
            val (msg, reason) = errorDetail(conn)
            drainAndClose(conn)
            throw DriveHttpException(code, msg, reason)
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    /**
     * Drains and closes the response stream so Android's HttpURLConnection can
     * return the underlying TCP/TLS socket to its keep-alive pool.
     */
    private fun drainAndClose(conn: HttpURLConnection) {
        val stream = runCatching {
            if (conn.responseCode in 200..399) conn.inputStream else conn.errorStream
        }.getOrNull() ?: return
        runCatching {
            stream.use { input ->
                val discard = ByteArray(4 * 1024)
                while (input.read(discard) >= 0) {
                    // Drain so keep-alive socket stays reusable.
                }
            }
        }
    }

    private suspend fun resolveCachedOrFindFolder(token: String, accountEmail: String): String {
        settingsStore.driveFolderIdFor(accountEmail)?.let { return it }
        val folderId = ensureFolder(token)
        settingsStore.setDriveFolderId(accountEmail, folderId)
        return folderId
    }

    private suspend fun findFolder(token: String): String? {
        val query = URLEncoder.encode(
            "name = '$FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false", "UTF-8"
        )
        val conn = openConnection("$FILES_URL?q=$query&fields=files(id,name)&spaces=drive", token, "GET")
        val body = cancellableExchange(conn) { c -> checkedBody(c) }
        currentCoroutineContext().ensureActive()
        val files = JSONObject(body).optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    private suspend fun createFolder(token: String): String {
        val bodyBytes = JSONObject()
            .put("name", FOLDER_NAME)
            .put("mimeType", FOLDER_MIME)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val conn = openConnection(FILES_URL, token, "POST")
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(bodyBytes.size)
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        val body = cancellableExchange(conn) { c ->
            c.outputStream.use { it.write(bodyBytes) }
            checkedBody(c)
        }
        currentCoroutineContext().ensureActive()
        return JSONObject(body).getString("id")
    }

    private suspend fun ensureFolder(token: String): String = findFolder(token) ?: createFolder(token)

    private suspend fun listBackups(token: String, folderId: String): List<DriveBackupInfo> {
        val query = URLEncoder.encode(
            "'$folderId' in parents and name contains '$BACKUP_FILE_PREFIX' and trashed = false",
            "UTF-8"
        )
        val conn = openConnection(
            "$FILES_URL?q=$query&fields=files(id,name,createdTime)&orderBy=createdTime%20desc",
            token, "GET"
        )
        val body = cancellableExchange(conn) { c -> checkedBody(c) }
        currentCoroutineContext().ensureActive()
        val files = JSONObject(body).optJSONArray("files") ?: return emptyList()
        return buildList {
            for (i in 0 until files.length()) {
                val file = files.getJSONObject(i)
                add(
                    DriveBackupInfo(
                        file.getString("id"),
                        file.getString("name"),
                        parseDriveTime(file.optString("createdTime"))
                    )
                )
            }
        }
    }

    private fun parseDriveTime(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val normalized = value.replace("Z", "+00:00")
        for (pattern in listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")) {
            try {
                return SimpleDateFormat(pattern, Locale.US).parse(normalized)?.time
            } catch (e: Exception) {
                // Try the next pattern.
            }
        }
        return null
    }

    /**
     * Runs a blocking [HttpURLConnection] exchange on the shared daemon pool,
     * tearing down the socket immediately on coroutine cancellation so Cancel
     * stops mid-transfer instead of hanging until timeout.
     */
    private suspend fun <T> cancellableExchange(
        conn: HttpURLConnection,
        block: (HttpURLConnection) -> T
    ): T = suspendCancellableCoroutine { cont ->
        val future = httpExecutor.submit {
            try {
                cont.resumeWith(Result.success(block(conn)))
            } catch (t: Throwable) {
                cont.resumeWith(Result.failure(t))
            }
        }
        cont.invokeOnCancellation {
            runCatching { conn.disconnect() }
            future.cancel(true)
        }
    }

    private suspend fun createResumableSessionWithCachedFolder(
        token: String,
        accountEmail: String,
        file: File,
        fileName: String
    ): String {
        val cachedId = settingsStore.driveFolderIdFor(accountEmail)
        val folderId = cachedId ?: ensureFolder(token).also {
            settingsStore.setDriveFolderId(accountEmail, it)
        }
        return try {
            createResumableSession(token, folderId, file, fileName)
        } catch (e: DriveHttpException) {
            // If the user deleted the Drive folder since we cached it, clear cache and re-create once.
            if (cachedId != null && e.code == 404) {
                settingsStore.clearDriveFolderId()
                val freshId = ensureFolder(token)
                settingsStore.setDriveFolderId(accountEmail, freshId)
                createResumableSession(token, freshId, file, fileName)
            } else {
                throw e
            }
        }
    }

    private suspend fun createResumableSession(
        token: String,
        folderId: String,
        file: File,
        fileName: String
    ): String {
        val metaBytes = JSONObject()
            .put("name", fileName)
            .put("parents", JSONArray().put(folderId))
            .toString()
            .toByteArray(Charsets.UTF_8)
        // Request id + md5Checksum on completion to skip the separate remoteMd5 GET.
        val init = openConnection("$UPLOAD_URL?uploadType=resumable&fields=id,md5Checksum", token, "POST")
        init.doOutput = true
        init.setFixedLengthStreamingMode(metaBytes.size)
        init.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        init.setRequestProperty("X-Upload-Content-Type", "application/zip")
        init.setRequestProperty("X-Upload-Content-Length", file.length().toString())
        val (initCode, sessionUri, errDetail) = cancellableExchange(init) { c ->
            c.outputStream.use { it.write(metaBytes) }
            val code = c.responseCode
            val uri = c.getHeaderField("Location")
            val detail = if (code !in 200..299) errorDetail(c) else ("" to null)
            drainAndClose(c)
            Triple(code, uri, detail)
        }
        currentCoroutineContext().ensureActive()
        if (initCode !in 200..299) throw DriveHttpException(initCode, errDetail.first, errDetail.second)
        return sessionUri ?: throw DriveException(
            "Drive did not start the upload",
            isRetryable = true,
            resId = R.string.status_drive_error_upload
        )
    }

    private suspend fun querySessionStatusWithRetry(
        token: String,
        sessionUri: String,
        total: Long
    ): SessionStatus {
        var lastError: IOException? = null
        for (attempt in 0..MAX_CHUNK_RETRIES) {
            currentCoroutineContext().ensureActive()
            try {
                return querySessionStatus(token, sessionUri, total)
            } catch (e: IOException) {
                if (e is DriveHttpException || e is CancellationException) throw e
                lastError = e
                if (attempt < MAX_CHUNK_RETRIES) {
                    delay(RETRY_BACKOFFS_MS.getOrElse(attempt) { 4_000L })
                }
            }
        }
        throw lastError ?: IOException("Could not check upload session status")
    }

    private suspend fun querySessionStatus(
        token: String,
        sessionUri: String,
        total: Long
    ): SessionStatus {
        val status = openConnection(sessionUri, token, "PUT")
        status.doOutput = true
        status.setFixedLengthStreamingMode(0)
        status.setRequestProperty("Content-Range", "bytes */$total")
        val result = cancellableExchange(status) { c ->
            val code = c.responseCode
            when (code) {
                200, 201 -> {
                    val body = c.inputStream.bufferedReader().use { it.readText() }
                    SessionStatus.Complete(parseUploadedMeta(body))
                }
                308 -> {
                    val nextOffset = ResumableUploadSession.parseRangeNextOffset(
                        c.getHeaderField("Range")
                    ) ?: 0L
                    drainAndClose(c)
                    SessionStatus.Incomplete(nextOffset.coerceIn(0L, total))
                }
                404, 410 -> {
                    drainAndClose(c)
                    SessionStatus.Expired
                }
                else -> {
                    val (msg, reason) = errorDetail(c)
                    drainAndClose(c)
                    throw DriveHttpException(code, msg, reason)
                }
            }
        }
        currentCoroutineContext().ensureActive()
        return result
    }

    private suspend fun uploadFromOffset(
        token: String,
        session: ResumableUploadSession,
        file: File,
        initialOffset: Long,
        onProgress: (Float) -> Unit
    ): UploadedFileMeta {
        val total = file.length()
        var offset = initialOffset.coerceIn(0L, total)
        var lastReportedProgress = uploadMappedProgress(offset, total)
        var lastReportedTimeMs = 0L
        var consecutiveRetries = 0
        val streamBuffer = ByteArray(BUFFER_SIZE)

        while (offset < total) {
            currentCoroutineContext().ensureActive()
            val want = minOf(CHUNK_SIZE.toLong(), total - offset).toInt()
            val conn = openConnection(session.sessionUri, token, "PUT")
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(want)
            conn.setRequestProperty(
                "Content-Range", "bytes $offset-${offset + want - 1}/$total"
            )
            try {
                // Keep RandomAccessFile scoped strictly inside cancellableExchange so
                // cancellation cannot close the FD while the HTTP thread is reading it.
                val chunkResult = cancellableExchange(conn) { c ->
                    RandomAccessFile(file, "r").use { raf ->
                        raf.seek(offset)
                        var sent = 0
                        c.outputStream.use { out ->
                            while (sent < want) {
                                if (Thread.currentThread().isInterrupted) {
                                    throw IOException("Upload interrupted")
                                }
                                val toRead = minOf(streamBuffer.size, want - sent)
                                val n = raf.read(streamBuffer, 0, toRead)
                                if (n < 0) {
                                    throw DriveException(
                                        "Could not read the backup file",
                                        isRetryable = false,
                                        resId = R.string.status_drive_error_upload
                                    )
                                }
                                out.write(streamBuffer, 0, n)
                                sent += n
                                val now = System.currentTimeMillis()
                                val mapped = uploadMappedProgress(offset + sent, total)
                                if (mapped - lastReportedProgress >= 0.01f || now - lastReportedTimeMs >= 120L) {
                                    lastReportedProgress = mapped
                                    lastReportedTimeMs = now
                                    onProgress(mapped)
                                }
                            }
                        }
                        val code = c.responseCode
                        when (code) {
                            200, 201 -> {
                                val body = c.inputStream.bufferedReader().use { it.readText() }
                                SessionStatus.Complete(parseUploadedMeta(body))
                            }
                            308 -> {
                                val nextOffset = ResumableUploadSession.parseRangeNextOffset(
                                    c.getHeaderField("Range")
                                ) ?: (offset + sent)
                                drainAndClose(c)
                                SessionStatus.Incomplete(nextOffset.coerceIn(0L, total))
                            }
                            404, 410 -> {
                                drainAndClose(c)
                                SessionStatus.Expired
                            }
                            else -> {
                                val (msg, reason) = errorDetail(c)
                                drainAndClose(c)
                                throw DriveHttpException(code, msg, reason)
                            }
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                when (chunkResult) {
                    is SessionStatus.Complete -> {
                        onProgress(0.95f)
                        return chunkResult.meta
                    }
                    is SessionStatus.Incomplete -> {
                        consecutiveRetries = 0
                        offset = chunkResult.nextOffset
                        lastReportedProgress = uploadMappedProgress(offset, total)
                        onProgress(lastReportedProgress)
                    }
                    SessionStatus.Expired -> throw SessionExpiredException()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                throw e
            } catch (e: DriveException) {
                throw e
            } catch (e: DriveHttpException) {
                if (e.isRetryable && consecutiveRetries < MAX_CHUNK_RETRIES) {
                    delay(RETRY_BACKOFFS_MS.getOrElse(consecutiveRetries) { 4_000L })
                    consecutiveRetries++
                    when (val status = querySessionStatusWithRetry(token, session.sessionUri, total)) {
                        is SessionStatus.Complete -> {
                            onProgress(0.95f)
                            return status.meta
                        }
                        is SessionStatus.Incomplete -> {
                            offset = status.nextOffset
                            lastReportedProgress = uploadMappedProgress(offset, total)
                            onProgress(lastReportedProgress)
                        }
                        SessionStatus.Expired -> throw SessionExpiredException()
                    }
                } else {
                    throw e
                }
            } catch (e: IOException) {
                if (consecutiveRetries < MAX_CHUNK_RETRIES) {
                    delay(RETRY_BACKOFFS_MS.getOrElse(consecutiveRetries) { 4_000L })
                    consecutiveRetries++
                    when (val status = querySessionStatusWithRetry(token, session.sessionUri, total)) {
                        is SessionStatus.Complete -> {
                            onProgress(0.95f)
                            return status.meta
                        }
                        is SessionStatus.Incomplete -> {
                            offset = status.nextOffset
                            lastReportedProgress = uploadMappedProgress(offset, total)
                            onProgress(lastReportedProgress)
                        }
                        SessionStatus.Expired -> throw SessionExpiredException()
                    }
                } else {
                    throw e
                }
            }
        }

        // All bytes sent without a completion response yet: ask the session.
        return when (val status = querySessionStatusWithRetry(token, session.sessionUri, total)) {
            is SessionStatus.Complete -> {
                onProgress(0.95f)
                status.meta
            }
            SessionStatus.Expired -> throw SessionExpiredException()
            is SessionStatus.Incomplete -> throw DriveException(
                "Upload did not complete",
                isRetryable = true,
                resId = R.string.status_drive_error_upload
            )
        }
    }

    private fun parseUploadedMeta(body: String): UploadedFileMeta {
        val obj = JSONObject(body)
        return UploadedFileMeta(
            id = obj.getString("id"),
            md5Checksum = obj.optString("md5Checksum").takeIf { it.isNotBlank() }
        )
    }

    private fun uploadMappedProgress(uploadedBytes: Long, totalBytes: Long): Float {
        if (totalBytes <= 0L) return 0.25f
        val fraction = (uploadedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        return 0.25f + fraction * 0.70f
    }

    private suspend fun downloadFile(
        token: String,
        fileId: String,
        target: File,
        onProgress: (Float) -> Unit
    ) {
        val conn = openConnection("$FILES_URL/$fileId?alt=media", token, "GET")
        try {
            cancellableExchange(conn) { c ->
                val code = c.responseCode
                if (code !in 200..299) {
                    val (msg, reason) = errorDetail(c)
                    drainAndClose(c)
                    throw DriveHttpException(code, msg, reason)
                }
                val total = c.contentLengthLong
                FileOutputStream(target).use { output ->
                    c.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var copied = 0L
                        while (true) {
                            if (Thread.currentThread().isInterrupted) {
                                throw IOException("Download interrupted")
                            }
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            copied += n
                            if (total > 0) onProgress(copied.toFloat() / total)
                        }
                    }
                    output.fd.sync()
                }
            }
            currentCoroutineContext().ensureActive()
            val remoteMd5 = remoteMd5(token, fileId)
            if (remoteMd5 != null && !remoteMd5.equals(md5Hex(target), ignoreCase = true)) {
                throw DriveException(
                    "Download verification failed — please try again",
                    resId = R.string.status_drive_error_download_verify
                )
            }
            onProgress(1f)
        } catch (t: Throwable) {
            runCatching { target.delete() }
            throw t
        }
    }

    /** MD5 of a Drive file's stored bytes, as reported by the API. */
    private suspend fun remoteMd5(token: String, fileId: String): String? {
        val conn = openConnection("$FILES_URL/$fileId?fields=md5Checksum", token, "GET")
        val body = cancellableExchange(conn) { c -> checkedBody(c) }
        currentCoroutineContext().ensureActive()
        return JSONObject(body).optString("md5Checksum").takeIf { it.isNotBlank() }
    }

    private suspend fun md5Hex(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private suspend fun deleteFile(token: String, fileId: String) {
        val conn = openConnection("$FILES_URL/$fileId", token, "DELETE")
        val (code, detail) = cancellableExchange(conn) { c ->
            val status = c.responseCode
            val err = if (status !in 200..299 && status != 404) errorDetail(c) else ("" to null)
            drainAndClose(c)
            status to err
        }
        if (code !in 200..299 && code != 404) throw DriveHttpException(code, detail.first, detail.second)
    }
}
