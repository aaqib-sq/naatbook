package com.aistudio.mynaatnotebook.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App settings backed by Preferences DataStore.
 *
 * Replaces the legacy "naat_notebook_prefs" SharedPreferences file; existing
 * installs keep their values through a one-time SharedPreferencesMigration
 * (the old file is then deleted). Reads are cold Flows, so the ViewModel no
 * longer blocks the main thread on disk during startup.
 */

private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
private val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
private val KEY_FONT_SIZE = floatPreferencesKey("font_size")
private val KEY_FOLDERS_WITH_ENTRIES = stringSetPreferencesKey("folders_with_entries")
private val KEY_READER_FONT = stringPreferencesKey("reader_font")
private val KEY_TITLE_FONT = stringPreferencesKey("title_font")
private val KEY_CUSTOM_FONTS = stringPreferencesKey("custom_fonts")
private val KEY_LAST_BACKUP_AT = androidx.datastore.preferences.core.longPreferencesKey("last_backup_at")
private val KEY_LAST_BACKUP_LABEL = stringPreferencesKey("last_backup_label")
private val KEY_LAST_IMPORT_URI = stringPreferencesKey("last_import_uri")
private val KEY_LAST_EXPORT_URI = stringPreferencesKey("last_export_uri")
private val KEY_ONBOARDING_SEEN = androidx.datastore.preferences.core.booleanPreferencesKey("onboarding_seen")
private val KEY_LAST_PLAYBACK_NAAT_ID = androidx.datastore.preferences.core.intPreferencesKey("last_playback_naat_id")
private val KEY_PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
private val KEY_DRIVE_EMAIL = stringPreferencesKey("drive_email")
private val KEY_DRIVE_LAST_SYNC_AT = androidx.datastore.preferences.core.longPreferencesKey("drive_last_sync_at")
private val KEY_DRIVE_AUTO_SYNC = androidx.datastore.preferences.core.booleanPreferencesKey("drive_auto_sync")
private val KEY_DRIVE_SYNC_INTERVAL = stringPreferencesKey("drive_sync_interval")
private val KEY_DRIVE_LAST_HASH = stringPreferencesKey("drive_last_hash")
private val KEY_DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
private val KEY_DRIVE_FOLDER_EMAIL = stringPreferencesKey("drive_folder_email")
private val KEY_DRIVE_PENDING_SESSION = stringPreferencesKey("drive_pending_session")
private val KEY_DRIVE_CANCEL_REQUESTED = androidx.datastore.preferences.core.booleanPreferencesKey("drive_cancel_requested")
private val KEY_DRIVE_CANCELLED_WORK_ID = stringPreferencesKey("drive_cancelled_work_id")
private val KEY_DRIVE_CANCEL_BEFORE_MS = longPreferencesKey("drive_cancel_before_ms")
private val KEY_LAST_PLAYBACK_POSITION_MS = androidx.datastore.preferences.core.longPreferencesKey("last_playback_position_ms")
private val KEY_LAST_PLAYBACK_AUDIO_PATH = androidx.datastore.preferences.core.stringPreferencesKey("last_playback_audio_path")
private val KEY_LOCK_ENABLED = androidx.datastore.preferences.core.booleanPreferencesKey("lock_enabled")
private val KEY_LOCK_PIN_HASH = stringPreferencesKey("lock_pin_hash")
private val KEY_LOCK_PIN_SALT = stringPreferencesKey("lock_pin_salt")
private val KEY_LOCK_BIOMETRIC_ENABLED = androidx.datastore.preferences.core.booleanPreferencesKey("lock_biometric_enabled")
private val KEY_LOCK_AUTO_LOCK_MINUTES = androidx.datastore.preferences.core.intPreferencesKey("lock_auto_lock_minutes")
private val KEY_LOCK_FAILED_ATTEMPTS = androidx.datastore.preferences.core.intPreferencesKey("lock_failed_attempts")
private val KEY_LOCK_LOCKOUT_UNTIL_MS = androidx.datastore.preferences.core.longPreferencesKey("lock_lockout_until_ms")

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    produceMigrations = { context ->
        listOf(SharedPreferencesMigration(context, "naat_notebook_prefs"))
    }
)

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {

    val themeMode: Flow<String> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_THEME_MODE] ?: "system" }

    val fontSize: Flow<Float> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_FONT_SIZE] ?: NaatViewModelDefaults.DEFAULT_FONT_SIZE }

    suspend fun setThemeMode(mode: String) {
        context.settingsDataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    /** App language override: a LocaleHelper choice ("system" / "en" / "ur"). */
    val appLanguage: Flow<String> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_APP_LANGUAGE] ?: LocaleHelper.SYSTEM }

    suspend fun setAppLanguage(choice: String) {
        // Mirror synchronously-readable copy first: attachBaseContext depends on it.
        LocaleHelper.writeChoice(context, choice)
        context.settingsDataStore.edit { it[KEY_APP_LANGUAGE] = choice }
    }

    suspend fun setFontSize(size: Float) {
        context.settingsDataStore.edit { it[KEY_FONT_SIZE] = size }
    }

    /** Reader lyrics font choice: a FontChoices key, or "custom:<id>". */
    val readerFont: Flow<String> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_READER_FONT] ?: "auto" }

    suspend fun setReaderFont(choice: String) {
        context.settingsDataStore.edit { it[KEY_READER_FONT] = choice }
    }

    /** Entry-title font choice: a FontChoices key, or "custom:<id>". */
    val titleFont: Flow<String> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_TITLE_FONT] ?: "sans" }

    suspend fun setTitleFont(choice: String) {
        context.settingsDataStore.edit { it[KEY_TITLE_FONT] = choice }
    }

    /** Imported-font registry as a JSON array string (see CustomFontStore). */
    val customFontsJson: Flow<String> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_CUSTOM_FONTS] ?: "[]" }

    suspend fun setCustomFontsJson(json: String) {
        context.settingsDataStore.edit { it[KEY_CUSTOM_FONTS] = json }
    }

    /**
     * Names of folders that have contained at least one entry at some point.
     * Lets the library distinguish "brand-new folder, show first-entry copy"
     * from "folder emptied by deletions, show deleted copy".
     */
    val foldersWithEntries: Flow<Set<String>> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_FOLDERS_WITH_ENTRIES] ?: emptySet() }

    suspend fun markFoldersWithEntries(names: Set<String>) {
        if (names.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_FOLDERS_WITH_ENTRIES] ?: emptySet()
            if (!current.containsAll(names)) {
                prefs[KEY_FOLDERS_WITH_ENTRIES] = current + names
            }
        }
    }

    // --- Backup bookkeeping (audit #12 + picker starting-point hints) ---

    /** When the last successful export happened (epoch ms; 0 = never). */
    val lastBackupAt: Flow<Long> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LAST_BACKUP_AT] ?: 0L }

    /** Where the last successful export went (folder label or file name). */
    val lastBackupLabel: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LAST_BACKUP_LABEL] }

    suspend fun recordBackup(atMs: Long, label: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_LAST_BACKUP_AT] = atMs
            prefs[KEY_LAST_BACKUP_LABEL] = label
        }
    }

    /** Last document the user picked for import; used as the picker's start hint. */
    val lastImportUri: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LAST_IMPORT_URI] }

    suspend fun setLastImportUri(uri: String) {
        context.settingsDataStore.edit { it[KEY_LAST_IMPORT_URI] = uri }
    }

    /** Last document the user picked for export; used as the picker's start hint. */
    val lastExportUri: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LAST_EXPORT_URI] }

    suspend fun setLastExportUri(uri: String) {
        context.settingsDataStore.edit { it[KEY_LAST_EXPORT_URI] = uri }
    }

    /** First-launch intro (onboarding) completion flag. */
    val onboardingSeen: Flow<Boolean> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_ONBOARDING_SEEN] ?: false }

    suspend fun setOnboardingSeen() {
        context.settingsDataStore.edit { it[KEY_ONBOARDING_SEEN] = true }
    }

    /** Last entry playback point, for resume-after-process-death (audit #21). */
    // Audit 03 M7: the saved point also remembers WHICH of the entry's
    // files was playing — restoring always used to rebuild the session
    // on the primary file, silently dropping a secondary selection.
    data class LastPlayback(val naatId: Int, val positionMs: Long, val audioPath: String? = null)

    val lastPlayback: Flow<LastPlayback?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val id = prefs[KEY_LAST_PLAYBACK_NAAT_ID] ?: 0
            if (id > 0) LastPlayback(
                id,
                prefs[KEY_LAST_PLAYBACK_POSITION_MS] ?: 0L,
                prefs[KEY_LAST_PLAYBACK_AUDIO_PATH]
            ) else null
        }

    suspend fun setLastPlayback(naatId: Int, positionMs: Long, audioPath: String? = null) {
        context.settingsDataStore.edit {
            it[KEY_LAST_PLAYBACK_NAAT_ID] = naatId
            it[KEY_LAST_PLAYBACK_POSITION_MS] = positionMs
            if (audioPath != null) it[KEY_LAST_PLAYBACK_AUDIO_PATH] = audioPath
            else it.remove(KEY_LAST_PLAYBACK_AUDIO_PATH)
        }
    }

    suspend fun clearLastPlayback() {
        context.settingsDataStore.edit {
            it.remove(KEY_LAST_PLAYBACK_NAAT_ID)
            it.remove(KEY_LAST_PLAYBACK_POSITION_MS)
            it.remove(KEY_LAST_PLAYBACK_AUDIO_PATH)
        }
    }

    /**
     * Per-entry audio position memory (UX batch 4, Arena A14): where this
     * entry's audio was last stopped, per attached file. The single-slot
     * [lastPlayback] above only remembers the most recent entry (for the
     * process-death restore); this map covers every entry, so returning to
     * a half-heard kalam weeks later resumes it where it stopped. Same
     * per-entry DataStore pattern as the reader scroll memory: never in
     * the DB, and deleted entries' keys are dropped when the delete
     * finalizes.
     */
    private fun audioPositionKey(naatId: Int) = longPreferencesKey("audio_pos_$naatId")

    private fun audioPositionPathKey(naatId: Int) = stringPreferencesKey("audio_pos_path_$naatId")

    /** The saved (positionMs, audioPath) for [naatId], or null when unset. */
    suspend fun getAudioPosition(naatId: Int): Pair<Long, String?>? =
        context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { prefs ->
                val pos = prefs[audioPositionKey(naatId)] ?: 0L
                if (pos > 0L) pos to prefs[audioPositionPathKey(naatId)] else null
            }
            .first()

    suspend fun setAudioPosition(naatId: Int, audioPath: String, positionMs: Long) {
        context.settingsDataStore.edit {
            it[audioPositionKey(naatId)] = positionMs.coerceAtLeast(0L)
            it[audioPositionPathKey(naatId)] = audioPath
        }
    }

    suspend fun clearAudioPosition(naatId: Int) {
        context.settingsDataStore.edit {
            it.remove(audioPositionKey(naatId))
            it.remove(audioPositionPathKey(naatId))
        }
    }

    /** Persisted playback speed: the reader's speed choice survives app restarts. */
    val playbackSpeed: Flow<Float> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_PLAYBACK_SPEED] ?: 1.0f }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.settingsDataStore.edit { it[KEY_PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    /**
     * Per-entry reader scroll memory (audit TOP 2): where the user stopped
     * reading, in pixels. Stored as one key per entry id — never in the DB,
     * so it can't disturb updatedAt/lastOpenedAt semantics, and old backups
     * simply don't carry it. Deleted entries' keys are dropped when the
     * delete finalizes (see NaatViewModel.finalizePendingDelete).
     */
    private fun readerScrollKey(naatId: Int) = intPreferencesKey("reader_scroll_$naatId")

    fun readerScrollOffset(naatId: Int): Flow<Int> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[readerScrollKey(naatId)] ?: 0 }

    suspend fun getReaderScrollOffset(naatId: Int): Int =
        context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { it[readerScrollKey(naatId)] ?: 0 }
            .first()

    suspend fun setReaderScrollOffset(naatId: Int, offsetPx: Int) {
        context.settingsDataStore.edit { it[readerScrollKey(naatId)] = offsetPx.coerceAtLeast(0) }
    }

    suspend fun clearReaderScrollOffset(naatId: Int) {
        context.settingsDataStore.edit { it.remove(readerScrollKey(naatId)) }
    }

    /**
     * Per-entry reader text-size memory (audit R1): the Aa size the user last
     * chose for this entry, or null when they never sized it — the Settings
     * default then applies. Same per-entry DataStore pattern as the scroll
     * memory above: never in the DB, and deleted entries' keys are dropped
     * when the delete finalizes.
     */
    private fun readerFontSizeKey(naatId: Int) = floatPreferencesKey("reader_font_$naatId")

    fun readerFontSize(naatId: Int): Flow<Float?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[readerFontSizeKey(naatId)] }

    suspend fun setReaderFontSize(naatId: Int, size: Float) {
        context.settingsDataStore.edit { it[readerFontSizeKey(naatId)] = size.coerceIn(12f, 36f) }
    }

    suspend fun clearReaderFontSize(naatId: Int) {
        context.settingsDataStore.edit { it.remove(readerFontSizeKey(naatId)) }
    }

    /**
     * Audit fix L4: all three per-entry keys for one entry, as a single
     * call — the same clears finalizePendingDelete already performs.
     */
    suspend fun clearPerEntryKeys(naatId: Int) {
        clearReaderScrollOffset(naatId)
        clearReaderFontSize(naatId)
        clearAudioPosition(naatId)
    }

    /**
     * Audit fix L4: drop per-entry keys (scroll, font size, audio
     * position + path) whose entry no longer exists in Room. Keys for
     * missing ids are inert — no UI path ever reads them — so this is
     * bloat cleanup, and the safety net for the paths that never had an
     * entry id in hand (process-death sweep) and any REPLACE gap.
     */
    suspend fun pruneOrphanPerEntryKeys(existingIds: Set<Int>) {
        context.settingsDataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { key ->
                    val name = key.name
                    val id = name.substringAfterLast("_").toIntOrNull()
                    id != null && id !in existingIds &&
                        (name.startsWith("reader_scroll_") ||
                            name.startsWith("reader_font_") ||
                            name.startsWith("audio_pos_"))
                }
                .forEach { prefs.remove(it) }
        }
    }

    // --- Google Drive sync state ---

    /** Connected Google account email for Drive sync; null = not connected. */
    val driveEmail: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_EMAIL] }

    suspend fun setDriveEmail(email: String) {
        context.settingsDataStore.edit { it[KEY_DRIVE_EMAIL] = email }
    }

    /** When the last successful Drive sync finished (epoch ms; 0 = never). */
    val driveLastSyncAt: Flow<Long> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_LAST_SYNC_AT] ?: 0L }

    /** Content fingerprint captured at the last successful Drive sync. */
    val driveLastHash: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_LAST_HASH] }

    suspend fun recordDriveSync(atMs: Long, hash: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DRIVE_LAST_SYNC_AT] = atMs
            prefs[KEY_DRIVE_LAST_HASH] = hash
        }
    }

    /** Whether Drive auto-sync (on app open, when content changed) is on. */
    val driveAutoSync: Flow<Boolean> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_AUTO_SYNC] ?: false }

    suspend fun setDriveAutoSync(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_DRIVE_AUTO_SYNC] = enabled }
    }

    /** How often auto-sync may fire; persisted by key, default WEEKLY. */
    val driveSyncInterval: Flow<DriveSyncInterval> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { DriveSyncInterval.fromKey(it[KEY_DRIVE_SYNC_INTERVAL]) }

    suspend fun setDriveSyncInterval(interval: DriveSyncInterval) {
        context.settingsDataStore.edit { it[KEY_DRIVE_SYNC_INTERVAL] = interval.key }
    }

    /** Cached Drive backup folder id scoped to [email], so sync skips findFolder on warm runs. */
    suspend fun driveFolderIdFor(email: String): String? {
        val prefs = context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        val storedEmail = prefs[KEY_DRIVE_FOLDER_EMAIL]
        val storedId = prefs[KEY_DRIVE_FOLDER_ID]
        return if (storedEmail == email && !storedId.isNullOrBlank()) storedId else null
    }

    suspend fun setDriveFolderId(email: String, folderId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DRIVE_FOLDER_EMAIL] = email
            prefs[KEY_DRIVE_FOLDER_ID] = folderId
        }
    }

    suspend fun clearDriveFolderId() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(KEY_DRIVE_FOLDER_EMAIL)
            prefs.remove(KEY_DRIVE_FOLDER_ID)
        }
    }

    /** Serialized Drive resumable upload session (null = no pending upload). */
    suspend fun getDrivePendingSessionJson(): String? = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_PENDING_SESSION] }
        .first()

    suspend fun setDrivePendingSessionJson(json: String?) {
        context.settingsDataStore.edit { prefs ->
            if (json.isNullOrBlank()) prefs.remove(KEY_DRIVE_PENDING_SESSION)
            else prefs[KEY_DRIVE_PENDING_SESSION] = json
        }
    }

    /** Distinguishes explicit user cancellation from OS worker preemption. */
    suspend fun isDriveCancelRequested(): Boolean = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_DRIVE_CANCEL_REQUESTED] ?: false }
        .first()

    suspend fun setDriveCancelRequested(requested: Boolean) {
        context.settingsDataStore.edit { it[KEY_DRIVE_CANCEL_REQUESTED] = requested }
    }

    /** Records an explicit user cancel scoped to [workId] and/or requests created before [cancelBeforeMs]. */
    suspend fun recordDriveCancel(workId: String?, cancelBeforeMs: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DRIVE_CANCEL_REQUESTED] = true
            prefs[KEY_DRIVE_CANCEL_BEFORE_MS] = cancelBeforeMs
            if (!workId.isNullOrBlank()) {
                prefs[KEY_DRIVE_CANCELLED_WORK_ID] = workId
            }
        }
    }

    /** True when the given sync run matches an explicit user cancel token. */
    suspend fun isDriveRunCancelled(workId: String, enqueuedAtMs: Long): Boolean {
        val prefs = context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        if (prefs[KEY_DRIVE_CANCELLED_WORK_ID] == workId) return true
        val cancelBeforeMs = prefs[KEY_DRIVE_CANCEL_BEFORE_MS] ?: 0L
        if (enqueuedAtMs > 0L && cancelBeforeMs > 0L && enqueuedAtMs <= cancelBeforeMs) return true
        // Fallback for legacy periodic jobs scheduled before per-run metadata existed.
        return prefs[KEY_DRIVE_CANCEL_REQUESTED] == true && enqueuedAtMs <= 0L
    }

    suspend fun clearDriveCancelTokenFor(workId: String) {
        context.settingsDataStore.edit { prefs ->
            if (prefs[KEY_DRIVE_CANCELLED_WORK_ID] == workId) {
                prefs.remove(KEY_DRIVE_CANCELLED_WORK_ID)
            }
            prefs[KEY_DRIVE_CANCEL_REQUESTED] = false
        }
    }

    /** Forget the Drive connection entirely (local state only). */
    suspend fun clearDriveState() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(KEY_DRIVE_EMAIL)
            prefs.remove(KEY_DRIVE_LAST_SYNC_AT)
            prefs.remove(KEY_DRIVE_AUTO_SYNC)
            prefs.remove(KEY_DRIVE_SYNC_INTERVAL)
            prefs.remove(KEY_DRIVE_LAST_HASH)
            prefs.remove(KEY_DRIVE_FOLDER_ID)
            prefs.remove(KEY_DRIVE_FOLDER_EMAIL)
            prefs.remove(KEY_DRIVE_PENDING_SESSION)
            prefs.remove(KEY_DRIVE_CANCEL_REQUESTED)
            prefs.remove(KEY_DRIVE_CANCELLED_WORK_ID)
            prefs.remove(KEY_DRIVE_CANCEL_BEFORE_MS)
        }
    }

    // --- App lock (privacy gate; LOCAL ONLY, never in any backup/export) ---

    /** Whether the app lock screen gates the library. */
    val lockEnabled: Flow<Boolean> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_ENABLED] ?: false }

    suspend fun setLockEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_LOCK_ENABLED] = enabled }
    }

    /** SHA-256 hash of the PIN + per-install salt. The PIN itself is never stored. */
    val lockPinHash: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_PIN_HASH] }

    /** Per-install random salt for the PIN hash. */
    val lockPinSalt: Flow<String?> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_PIN_SALT] }

    suspend fun setLockPin(hash: String, salt: String) {
        context.settingsDataStore.edit {
            it[KEY_LOCK_PIN_HASH] = hash
            it[KEY_LOCK_PIN_SALT] = salt
        }
    }

    /** Whether the biometric unlock option is on (only meaningful with the lock). */
    val lockBiometricEnabled: Flow<Boolean> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_BIOMETRIC_ENABLED] ?: false }

    suspend fun setLockBiometricEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_LOCK_BIOMETRIC_ENABLED] = enabled }
    }

    /**
     * Auto-lock grace in minutes after the app goes to background.
     * 0 = Immediate (lock as soon as the app is backgrounded, the
     * pre-refinement behaviour). 10 / 20 / 30 = lock only if the app
     * stays backgrounded longer than that. LOCAL ONLY, like all lock state.
     */
    val lockAutoLockMinutes: Flow<Int> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_AUTO_LOCK_MINUTES] ?: 0 }

    suspend fun setLockAutoLockMinutes(minutes: Int) {
        context.settingsDataStore.edit { it[KEY_LOCK_AUTO_LOCK_MINUTES] = minutes }
    }

    /**
     * Wrong-PIN lockout state. Persisted (LOCAL ONLY, like all lock state)
     * so force-stopping the app cannot reset the delay ladder: the
     * countdown survives process death, and only a correct PIN (or
     * disabling the lock) clears it.
     */
    val lockFailedAttempts: Flow<Int> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_FAILED_ATTEMPTS] ?: 0 }

    val lockLockoutUntilMs: Flow<Long> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[KEY_LOCK_LOCKOUT_UNTIL_MS] ?: 0L }

    suspend fun setLockoutState(failedAttempts: Int, lockoutUntilMs: Long) {
        context.settingsDataStore.edit {
            it[KEY_LOCK_FAILED_ATTEMPTS] = failedAttempts
            it[KEY_LOCK_LOCKOUT_UNTIL_MS] = lockoutUntilMs
        }
    }

    /**
     * Backup-mandatory gate: true when ANY backup exists — a Drive sync, a
     * manual export, or a picked export document. A Drive connection alone
     * (no sync yet) does NOT count: the lock may only be enabled when
     * something restorable actually exists.
     *
     * Nine-fixes (flaw 4): a timestamp alone is not proof — a deleted ZIP
     * used to leave the app claiming a backup exists. The local evidence
     * is now verified: a picked export document must still open, and an
     * app-folder export must still have a file in Download/NaatBook. The
     * Drive timestamp is kept as evidence — that file was MD5-verified at
     * upload and lives on Google's servers, and verifying it would need a
     * network round-trip (SettingsStore owns no Drive client). When a
     * local check itself errors, the old timestamp-based answer is kept
     * rather than blocking the user on a failed check.
     */
    suspend fun hasAnyBackup(): Boolean {
        val prefs = context.settingsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()
        // Drive: a recorded sync means a backup was uploaded (MD5-verified).
        if ((prefs[KEY_DRIVE_LAST_SYNC_AT] ?: 0L) > 0L) return true
        val exportUri = prefs[KEY_LAST_EXPORT_URI]
        val lastBackupAt = prefs[KEY_LAST_BACKUP_AT] ?: 0L
        // Local checks touch the filesystem — keep them off the main thread.
        return withContext(Dispatchers.IO) {
            if (exportUri != null && documentExists(exportUri)) return@withContext true
            if (lastBackupAt > 0L && appFolderBackupExists()) return@withContext true
            false
        }
    }

    /** True when the SAF document at [uriString] still exists and opens. */
    private fun documentExists(uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openFileDescriptor(uri, "r")?.close()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** True when any backup file still sits in the Download/NaatBook folder. */
    private fun appFolderBackupExists(): Boolean {
        return try {
            val uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(MediaStore.Downloads._ID)
            // MediaStore stores the path with a trailing slash; match both
            // spellings so a device quirk never reports "no backup" when a
            // file is really there.
            val selection = "${MediaStore.Downloads.RELATIVE_PATH} IN (?, ?)"
            val selectionArgs = arrayOf("Download/NaatBook", "Download/NaatBook/")
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)
                ?.use { cursor -> cursor.moveToFirst() } == true
        } catch (e: Exception) {
            // A failed check must not block the user — fall back to the
            // timestamp (the old behaviour) by reporting a backup exists.
            true
        }
    }

}

/** Shared preference defaults (kept here so ViewModel and store can never drift). */
object NaatViewModelDefaults {
    const val DEFAULT_THEME_MODE = "system"
    const val DEFAULT_FONT_SIZE = 18f
}
