package com.aistudio.mynaatnotebook.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.aistudio.mynaatnotebook.data.LocaleHelper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import com.aistudio.mynaatnotebook.BuildConfig
import com.aistudio.mynaatnotebook.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.mynaatnotebook.audio.RecordingState
import com.aistudio.mynaatnotebook.data.CustomFont
import com.aistudio.mynaatnotebook.data.DriveSyncInterval
import com.aistudio.mynaatnotebook.data.ImportMode
import com.aistudio.mynaatnotebook.data.NaatCategories
import com.aistudio.mynaatnotebook.data.NaatEntity
import com.aistudio.mynaatnotebook.data.PendingFontImport
import com.aistudio.mynaatnotebook.ui.theme.FontChoices
import com.aistudio.mynaatnotebook.ui.components.EffectSwitch
import com.aistudio.mynaatnotebook.ui.components.FontPickerDialog
import com.aistudio.mynaatnotebook.ui.components.flatBorder
import com.aistudio.mynaatnotebook.ui.components.raisedTileColor
import com.aistudio.mynaatnotebook.ui.components.selectedRowAlpha
import com.aistudio.mynaatnotebook.ui.components.fontChoiceLabel
import com.aistudio.mynaatnotebook.ui.theme.MyApplicationTheme
import com.aistudio.mynaatnotebook.ui.reader.ThinSeekBar
import com.aistudio.mynaatnotebook.ui.theme.NastaliqFamily
import com.aistudio.mynaatnotebook.ui.theme.destructiveTextColor
import com.aistudio.mynaatnotebook.ui.theme.secondaryTextColor
import com.aistudio.mynaatnotebook.data.CustomFontStore
import com.aistudio.mynaatnotebook.data.drive.driveBackupEntryCount
import com.aistudio.mynaatnotebook.viewmodel.BackupViewModel
import com.aistudio.mynaatnotebook.viewmodel.DriveViewModel
import com.aistudio.mynaatnotebook.viewmodel.LockViewModel
import com.aistudio.mynaatnotebook.viewmodel.NaatViewModel
import com.aistudio.mynaatnotebook.viewmodel.resolve
import com.aistudio.mynaatnotebook.viewmodel.SettingsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.io.File
import com.aistudio.mynaatnotebook.util.Haptics

/** Which manual export destination opened the backup-type chooser dialog. */
private enum class ExportTarget { APP_FOLDER, CHOOSE_PLACE }

@Composable
fun SettingsScreen(
    settingsViewModel: SettingsViewModel,
    backupViewModel: BackupViewModel,
    driveViewModel: DriveViewModel,
    lockViewModel: LockViewModel,
    naatViewModel: NaatViewModel,
    onShowIntro: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenContactUs: () -> Unit = {}
) {
    val context = LocalContext.current
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    val appLanguage by settingsViewModel.appLanguage.collectAsStateWithLifecycle()
    val globalFontSize by settingsViewModel.globalFontSize.collectAsStateWithLifecycle()
    val readerFont by settingsViewModel.readerFont.collectAsStateWithLifecycle()
    val titleFont by settingsViewModel.titleFont.collectAsStateWithLifecycle()
    val customFonts by settingsViewModel.customFonts.collectAsStateWithLifecycle()
    val customFamilies by settingsViewModel.customFamilies.collectAsStateWithLifecycle()
    val customFontCategories by settingsViewModel.customFontCategories.collectAsStateWithLifecycle()
    val pendingFontImport by settingsViewModel.pendingFontImport.collectAsStateWithLifecycle()
    val fontError by settingsViewModel.fontError.collectAsStateWithLifecycle()
    val backupProgress by backupViewModel.progress.collectAsStateWithLifecycle()
    val backupOperation by backupViewModel.operation.collectAsStateWithLifecycle()
    val backupWorking by backupViewModel.isWorking.collectAsStateWithLifecycle()
    val lastBackupText by settingsViewModel.lastBackupText.collectAsStateWithLifecycle()
    val lastImportUri by settingsViewModel.lastImportUri.collectAsStateWithLifecycle()
    val lastExportUri by settingsViewModel.lastExportUri.collectAsStateWithLifecycle()
    val driveEmail by driveViewModel.connectedEmail.collectAsStateWithLifecycle()
    val driveLastSyncText by driveViewModel.lastSyncText.collectAsStateWithLifecycle()
    val driveAutoSync by driveViewModel.autoSync.collectAsStateWithLifecycle()
    val driveSyncInterval by driveViewModel.syncInterval.collectAsStateWithLifecycle()
    val driveSyncing by driveViewModel.isSyncing.collectAsStateWithLifecycle()
    val driveProgress by driveViewModel.progress.collectAsStateWithLifecycle()
    val driveOperation by driveViewModel.operation.collectAsStateWithLifecycle()
    val driveWaitingNetwork by driveViewModel.syncWaitingNetwork.collectAsStateWithLifecycle()
    val driveSyncRetrying by driveViewModel.syncRetrying.collectAsStateWithLifecycle()
    val driveConsentNeeded by driveViewModel.consentNeeded.collectAsStateWithLifecycle()
    val drivePendingRestoreUri by driveViewModel.pendingRestoreUri.collectAsStateWithLifecycle()
    val driveConsentIntent by driveViewModel.consentIntent.collectAsStateWithLifecycle()
    val driveStaleReminder by driveViewModel.staleReminder.collectAsStateWithLifecycle()
    val driveRestoreChoices by driveViewModel.restoreChoices.collectAsStateWithLifecycle()
    var driveDisconnectConfirm by rememberSaveable { mutableStateOf(false) }
    var showClearDataConfirm by rememberSaveable { mutableStateOf(false) }

    // Non-blocking notification permission request on API 33+ for background sync progress.
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Sync proceeds either way; notifications appear when allowed. */ }
    )
    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                runCatching { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }

    // App lock dialog state: PIN setup (set or change) and the
    // backup-mandatory block. Neither is saveable across process death —
    // both are transient questions, never data.
    var showPinDialog by rememberSaveable { mutableStateOf(false) }
    var showLockBlockedDialog by rememberSaveable { mutableStateOf(false) }
    var showAutoLockDialog by rememberSaveable { mutableStateOf(false) }
    // Verifies the current PIN (change-PIN flow) without blocking the UI.
    val lockPinScope = rememberCoroutineScope()

    // App lock state: one atomic read — enabled is derived from the same
    // LockState value the gate uses, never from a second flow.
    val lockState by lockViewModel.lockState.collectAsStateWithLifecycle()
    val lockEnabled = lockState.enabled
    val lockBusy by lockViewModel.lockBusy.collectAsStateWithLifecycle()
    val lockPinSet by lockViewModel.pinSet.collectAsStateWithLifecycle()
    val lockBiometricEnabled by lockViewModel.biometricEnabled.collectAsStateWithLifecycle()
    val lockAutoLockMinutes by lockViewModel.autoLockMinutes.collectAsStateWithLifecycle()
    val lockLockoutUntilMs by lockViewModel.lockoutUntilMs.collectAsStateWithLifecycle()

    // Which font picker is open: "reader", "title", or null.
    var fontPickerTarget by rememberSaveable { mutableStateOf<String?>(null) }
    // Picker to return to after the font-delete dialog closes (audit #14:
    // deleting several fonts used to mean reopening the picker every time).
    var pickerTargetBeforeDelete by rememberSaveable { mutableStateOf<String?>(null) }
    // Custom font awaiting delete confirmation. Only the id is saved
    // across rotation (Audit fix L3) — CustomFont itself is neither
    // Parcelable nor Serializable, so the dialog resolves it from the
    // live font list below instead of holding the object.
    var fontToDeleteId by rememberSaveable { mutableStateOf<String?>(null) }

    // Font file picker — any file is offered; CustomFontStore validates
    // strictly (extension + magic + real parse) before anything is kept.
    val importFontLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) settingsViewModel.beginFontImport(uri)
        }
    )

    // Export to a user-chosen place (SAF). The intent carries a starting-
    // point hint: Android can't be forced to open a folder, but DocumentsUI
    // honors EXTRA_INITIAL_URI on most devices (incl. Samsung).
    // The backup type (full vs entries-only) is chosen in the export chooser
    // dialog and remembered here for the SAF result callback.
    var pendingExportEntriesOnly by rememberSaveable { mutableStateOf(false) }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            val uri = result.data?.data
            if (result.resultCode == Activity.RESULT_OK && uri != null) {
                backupViewModel.backupNotebook(uri, pendingExportEntriesOnly)
            }
        }
    )

    var pendingImportUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    // Backup type chooser state: which export row opened it (one-tap into
    // Download/NaatBook, or the choose-another-place icon).
    var exportChoiceTarget by rememberSaveable { mutableStateOf<ExportTarget?>(null) }

    // Open zip backup launcher (same starting-point hint as export).
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            val uri = result.data?.data
            if (result.resultCode == Activity.RESULT_OK && uri != null) {
                // Show confirmation before importing (prevents accidental duplicates)
                pendingImportUri = uri
            }
        }
    )

    // Google Drive sign-in: the system account picker; the ViewModel reads
    // the chosen account (or the failure) from the result intent.
    val driveSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            // Audit 03 M12: backing out of the account picker is a cancel,
            // not a failure — only a completed result reaches the ViewModel.
            if (result.resultCode == Activity.RESULT_OK) {
                driveViewModel.onSignInResult(result.data)
            }
        }
    )

    // Google permission screen shown when a sync/download needs fresh
    // consent; on success the interrupted action retries itself.
    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            driveViewModel.onConsentResult(result.resultCode == Activity.RESULT_OK)
        }
    )
    LaunchedEffect(driveConsentIntent) {
        driveConsentIntent?.let { intent ->
            driveViewModel.consumeConsentIntent()
            driveConsentLauncher.launch(intent)
        }
    }

    // A finished Drive download joins the exact same merge/replace import
    // dialog flow as a locally picked backup file.
    LaunchedEffect(drivePendingRestoreUri) {
        drivePendingRestoreUri?.let { uri ->
            driveViewModel.consumeRestoreUri()
            pendingImportUri = uri
        }
    }

    // Import dialog: choose merge vs replace first. Replace is destructive,
    // so it needs a second, explicit warning confirmation before anything runs.
    // --- Font dialogs (picker / naming / delete / error) ---
    fontPickerTarget?.let { target ->
        val isReader = target == "reader"
        FontPickerDialog(
            title = stringResource(
                if (isReader) R.string.settings_reader_font_picker else R.string.settings_title_font_picker
            ),
            builtinKeys = if (isReader) FontChoices.READER_KEYS else FontChoices.TITLE_KEYS,
            currentChoice = if (isReader) readerFont else titleFont,
            customFonts = customFonts,
            customFamilies = customFamilies,
            customFontCategories = customFontCategories,
            onPick = { choice ->
                if (isReader) settingsViewModel.setReaderFont(choice)
                else settingsViewModel.setTitleFont(choice)
                fontPickerTarget = null
            },
            onDeleteRequest = { font ->
                pickerTargetBeforeDelete = fontPickerTarget
                fontPickerTarget = null
                fontToDeleteId = font.id
            },
            onImport = {
                fontPickerTarget = null
                importFontLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = { fontPickerTarget = null }
        )
    }

    pendingFontImport?.let { pending ->
        FontNameDialog(
            pending = pending,
            onSave = { name -> settingsViewModel.confirmFontImport(name) },
            onCancel = { settingsViewModel.cancelFontImport() }
        )
    }

    customFonts.firstOrNull { it.id == fontToDeleteId }?.let { font ->
        val inUse = readerFont == FontChoices.customKey(font.id) ||
            titleFont == FontChoices.customKey(font.id)
        // Closing this dialog (either way) returns to the picker it came
        // from, so removing several fonts doesn't need repeated reopening.
        val closeDelete: () -> Unit = {
            fontToDeleteId = null
            fontPickerTarget = pickerTargetBeforeDelete
            pickerTargetBeforeDelete = null
        }
        AlertDialog(
            onDismissRequest = closeDelete,
            title = { Text(stringResource(R.string.settings_font_delete_title)) },
            text = {
                Text(
                    stringResource(
                        if (inUse) R.string.settings_font_delete_in_use else R.string.settings_font_delete_message,
                        font.name
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    settingsViewModel.deleteCustomFont(font.id)
                    closeDelete()
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = closeDelete) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    fontError?.let { message ->
        AlertDialog(
            onDismissRequest = { settingsViewModel.clearFontError() },
            title = { Text(stringResource(R.string.settings_font_error_title)) },
            text = { Text(message.resolve(context)) },
            confirmButton = {
                TextButton(onClick = { settingsViewModel.clearFontError() }) {
                    Text(stringResource(R.string.common_ok))
                }
            }
        )
    }

    pendingImportUri?.let { uri ->
        // Audit fix L3: dialog state survives rotation (rememberSaveable,
        // still keyed on the uri so a new import starts fresh — an
        // unkeyed saveable could carry a stale REPLACE choice over).
        var importMode by rememberSaveable(uri) { mutableStateOf(ImportMode.MERGE) }
        var confirmReplace by rememberSaveable(uri) { mutableStateOf(false) }
        // Audit 02 M1: the dialogs name the backup's entry count, so an
        // empty backup can never look identical to a full one.
        var backupEntryCount by rememberSaveable(uri) { mutableStateOf<Int?>(null) }
        LaunchedEffect(uri) {
            backupEntryCount = backupViewModel.peekEntryCount(uri)
        }
        if (!confirmReplace) {
            AlertDialog(
                // Audit fix M4: dismissing here must delete the downloaded
                // drive-restore.zip — the restore path's finally block
                // never runs when the dialog is dismissed.
                onDismissRequest = {
                    backupViewModel.deleteDriveRestoreCopy(uri)
                    pendingImportUri = null
                },
                title = { Text(stringResource(R.string.settings_import_confirm_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.settings_import_confirm_message))
                        backupEntryCount?.let { count ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.settings_import_backup_count, count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (count == 0) {
                                Text(
                                    stringResource(R.string.settings_import_backup_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = destructiveTextColor()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        listOf(
                            ImportMode.MERGE to (R.string.settings_import_mode_merge to R.string.settings_import_mode_merge_desc),
                            ImportMode.REPLACE to (R.string.settings_import_mode_replace to R.string.settings_import_mode_replace_desc)
                        ).forEach { (mode, texts) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (importMode == mode) {
                                            MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha())
                                        } else {
                                            Color.Transparent
                                        },
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { importMode = mode }
                                    .padding(vertical = 4.dp)
                                    .testTag("import_mode_${mode.name.lowercase()}")
                            ) {
                                RadioButton(
                                    selected = importMode == mode,
                                    onClick = { importMode = mode }
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(texts.first),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (mode == ImportMode.REPLACE) destructiveTextColor()
                                                else MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        stringResource(texts.second),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (importMode == ImportMode.REPLACE) {
                                confirmReplace = true
                            } else {
                                pendingImportUri = null
                                backupViewModel.restoreNotebook(uri, ImportMode.MERGE)
                            }
                        },
                        modifier = Modifier.testTag("import_confirm_btn")
                    ) {
                        Text(
                            stringResource(
                                if (importMode == ImportMode.REPLACE) R.string.settings_import_mode_replace
                                else R.string.settings_import_confirm_import
                            )
                        )
                    }
                },
                dismissButton = {
                    // Audit fix M4: cancelling must delete the downloaded
                    // drive-restore.zip, not just close the dialog.
                    TextButton(onClick = {
                        backupViewModel.deleteDriveRestoreCopy(uri)
                        pendingImportUri = null
                    }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        } else {
            AlertDialog(
                // Audit fix M4: same cleanup as the first dialog — a
                // dismissed replace confirmation must not strand the file.
                onDismissRequest = {
                    backupViewModel.deleteDriveRestoreCopy(uri)
                    pendingImportUri = null
                },
                title = { Text(stringResource(R.string.settings_import_replace_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.settings_import_replace_message))
                        backupEntryCount?.let { count ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.settings_import_backup_count, count),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (count == 0) {
                                Text(
                                    stringResource(R.string.settings_import_backup_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = destructiveTextColor()
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingImportUri = null
                            backupViewModel.restoreNotebook(uri, ImportMode.REPLACE)
                        },
                        modifier = Modifier.testTag("import_replace_confirm_btn")
                    ) {
                        Text(
                            stringResource(R.string.settings_import_replace_confirm),
                            color = destructiveTextColor()
                        )
                    }
                },
                dismissButton = {
                    // Audit fix M4: cancelling must delete the downloaded
                    // drive-restore.zip, not just close the dialog.
                    TextButton(onClick = {
                        backupViewModel.deleteDriveRestoreCopy(uri)
                        pendingImportUri = null
                    }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
                modifier = Modifier.testTag("import_replace_dialog")
            )
        }
    }

    // Backup type chooser: shown when a manual export is triggered — either
    // the one-tap row (Download/NaatBook) or the choose-another-place icon.
    // The choice travels into the ZIP itself, so the file name is only a
    // label; "-entries" keeps entries-only files recognizable.
    exportChoiceTarget?.let { target ->
        var entriesOnly by remember(target) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { exportChoiceTarget = null },
            title = { Text(stringResource(R.string.settings_export_choice_title)) },
            text = {
                Column {
                    listOf(
                        false to (
                            R.string.settings_export_choice_full to
                                R.string.settings_export_choice_full_desc
                            ),
                        true to (
                            R.string.settings_export_choice_entries to
                                R.string.settings_export_choice_entries_desc
                            )
                    ).forEach { (value, texts) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (entriesOnly == value) {
                                        MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha())
                                    } else {
                                        Color.Transparent
                                    },
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { entriesOnly = value }
                                .padding(vertical = 4.dp)
                                .testTag("export_choice_${if (value) "entries_only" else "full"}")
                        ) {
                            RadioButton(
                                selected = entriesOnly == value,
                                onClick = { entriesOnly = value }
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(texts.first),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    stringResource(texts.second),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        exportChoiceTarget = null
                        // UX batch 1 (audit B4): a human date in the name,
                        // so the right file can be found months later.
                        val stamp = java.text.SimpleDateFormat(
                            "yyyy-MM-dd_HHmm", java.util.Locale.US
                        ).format(java.util.Date())
                        val fileName = "NaatBook_backup_$stamp" +
                            (if (entriesOnly) "_entries" else "") + ".zip"
                        when (target) {
                            ExportTarget.APP_FOLDER ->
                                backupViewModel.backupNotebookToAppFolder(fileName, entriesOnly)
                            ExportTarget.CHOOSE_PLACE -> {
                                pendingExportEntriesOnly = entriesOnly
                                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "application/zip"
                                    putExtra(Intent.EXTRA_TITLE, fileName)
                                    runCatching {
                                        putExtra(
                                            android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                                            backupInitialUri(lastExportUri)
                                        )
                                    }
                                }
                                exportBackupLauncher.launch(intent)
                            }
                        }
                    },
                    modifier = Modifier.testTag("export_choice_confirm_btn")
                ) { Text(stringResource(R.string.settings_export_cd)) }
            },
            dismissButton = {
                TextButton(onClick = { exportChoiceTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            modifier = Modifier.testTag("export_choice_dialog")
        )
    }

    if (driveDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { driveDisconnectConfirm = false },
            title = { Text(stringResource(R.string.settings_drive_disconnect_title)) },
            text = { Text(stringResource(R.string.settings_drive_disconnect_message)) },
            confirmButton = {
                TextButton(onClick = {
                    driveDisconnectConfirm = false
                    driveViewModel.disconnect()
                }) { Text(stringResource(R.string.settings_drive_disconnect)) }
            },
            dismissButton = {
                TextButton(onClick = { driveDisconnectConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Settings "Delete all data": the only destructive action on this page
    // that is not a backup operation. The dialog is the safety — there is
    // no undo window for wiping the whole library (unlike single delete).
    if (showClearDataConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDataConfirm = false },
            title = { Text(stringResource(R.string.settings_clear_data_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_data_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDataConfirm = false
                        naatViewModel.clearAllData()
                    },
                    modifier = Modifier.testTag("clear_data_confirm")
                ) {
                    Text(
                        stringResource(R.string.settings_clear_data_confirm),
                        color = destructiveTextColor()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("clear_data_dialog")
        )
    }

    // App lock: PIN setup (set or change). On a match the PIN is stored
    // (salted hash only) and, when the lock is still off, the enable
    // attempt runs again — a backup that vanished in between still blocks.
    // Changing a PIN proves the current one first: without that, anyone
    // holding the unlocked phone could set a new PIN and lock the
    // owner out.
    if (showPinDialog) {
        PinSetupDialog(
            title = if (lockPinSet) {
                stringResource(R.string.lock_change_pin)
            } else {
                stringResource(R.string.lock_pin_set_title)
            },
            requireCurrentPin = lockPinSet,
            lockoutUntilMs = lockLockoutUntilMs,
            onVerifyCurrentPin = { pin, onResult ->
                lockPinScope.launch { onResult(lockViewModel.verifyPin(pin)) }
            },
            onDismiss = { showPinDialog = false },
            onConfirm = { pin ->
                showPinDialog = false
                lockViewModel.setPin(pin) {
                    Haptics.confirm(context)
                    if (!lockEnabled) {
                        lockViewModel.tryEnableLock { result ->
                            if (result is LockViewModel.EnableResult.BlockedNoBackup) {
                                showLockBlockedDialog = true
                            }
                        }
                    }
                }
            }
        )
    }

    // App lock: backup-mandatory block. Plain message, no jargon.
    if (showLockBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showLockBlockedDialog = false },
            title = { Text(stringResource(R.string.lock_blocked_title)) },
            text = { Text(stringResource(R.string.lock_blocked_message)) },
            confirmButton = {
                TextButton(
                    onClick = { showLockBlockedDialog = false },
                    modifier = Modifier.testTag("lock_blocked_ok")
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            modifier = Modifier.testTag("lock_blocked_dialog")
        )
    }

    // App lock: auto-lock timer choice (Immediate / 10 / 20 / 30 min).
    if (showAutoLockDialog) {
        AlertDialog(
            onDismissRequest = { showAutoLockDialog = false },
            title = { Text(stringResource(R.string.lock_autolock_title)) },
            text = {
                Column {
                    listOf(
                        0 to R.string.lock_autolock_immediate,
                        10 to R.string.lock_autolock_10,
                        20 to R.string.lock_autolock_20,
                        30 to R.string.lock_autolock_30
                    ).forEach { (minutes, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    lockViewModel.setAutoLockMinutes(minutes)
                                    showAutoLockDialog = false
                                }
                                .padding(vertical = 4.dp)
                                .testTag("lock_autolock_$minutes")
                        ) {
                            RadioButton(
                                selected = lockAutoLockMinutes == minutes,
                                onClick = {
                                    lockViewModel.setAutoLockMinutes(minutes)
                                    showAutoLockDialog = false
                                }
                            )
                            Text(
                                stringResource(label),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAutoLockDialog = false },
                    modifier = Modifier.testTag("lock_autolock_cancel")
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            modifier = Modifier.testTag("lock_autolock_dialog")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // Audit 03 L17: a language switch recreates the activity;
            // a saveable scroll state keeps the user's place through it.
            .verticalScroll(rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) })
    ) {
        // Identity zone (top of page): the app's Noon mark + name only.
        // Owner order 2026-10-28 (reversing the PR #55 removal): the
        // tagline line is gone from here and the version lives in the
        // footer at the bottom of this page instead.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
                .testTag("settings_identity_header"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    // Same tile treatment as every other settings row (PR #55):
                    // theme-colored surface so it follows light/dark like the rest.
                    .background(raisedTileColor()),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NaatBook",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 20.dp)
        )

        // 1. Theme Configuration
        SettingsGroupHeading(stringResource(R.string.settings_theme_title))
        Spacer(modifier = Modifier.height(8.dp))

        SettingsGroupCard {
            // Theme choices as three rows in one card (approved design):
            // a color dot shows the theme, a subtitle says what it means,
            // and the selected row carries a check. (The visual swatch
            // cards were rejected as cheap-looking; rows match the
            // settings page's own grouped-row language.)
            val themeChoices = listOf(
                Triple(
                    "system",
                    stringResource(R.string.settings_theme_system),
                    stringResource(R.string.settings_theme_system_sub)
                ),
                Triple(
                    "white",
                    stringResource(R.string.settings_theme_white),
                    stringResource(R.string.settings_theme_white_sub)
                ),
                Triple(
                    "black",
                    stringResource(R.string.settings_theme_black),
                    stringResource(R.string.settings_theme_black_sub)
                )
            )
            themeChoices.forEachIndexed { index, (mode, title, subtitle) ->
                val selected = themeMode == mode
                // Selected row is highlighted as a whole, not only by its
                // radio button (audit finding).
                val rowBg by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha())
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "theme_row_bg"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .clickable { settingsViewModel.setThemeMode(mode) }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_theme_$mode"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Same tile treatment as every other settings row; the
                    // radio indicator moved to the trailing end.
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(raisedTileColor()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (mode) {
                                "white" -> Icons.Default.Brightness7
                                "black" -> Icons.Default.Brightness2
                                else -> Icons.Default.Contrast
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RadioButton(selected = selected, onClick = null)
                }
                if (index < themeChoices.lastIndex) {
                    SettingsRowDivider(68.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))


        // 2. App Language
        SettingsGroupHeading(stringResource(R.string.settings_language_title))
        Spacer(modifier = Modifier.height(8.dp))

        SettingsGroupCard {
            // Same grouped-row language as the theme card: title, subtitle,
            // check on the selected row. Picking a row stores the choice and
            // recreates the activity so every string re-resolves at once.
            // Layout direction stays LTR in every language (user decision
            // 2026-10-15): choosing Urdu swaps strings only, never mirrors.
            val languageChoices = listOf(
                Triple(
                    "system",
                    stringResource(R.string.settings_language_system),
                    stringResource(R.string.settings_language_system_sub)
                ),
                Triple(
                    "en",
                    stringResource(R.string.settings_language_english),
                    stringResource(R.string.settings_language_english_sub)
                ),
                Triple(
                    "ur",
                    stringResource(R.string.settings_language_urdu),
                    stringResource(R.string.settings_language_urdu_sub)
                )
            )
            languageChoices.forEachIndexed { index, (mode, title, subtitle) ->
                val selected = appLanguage == mode
                val rowBg by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha())
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 220),
                    label = "language_row_bg"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .clickable {
                            if (!selected) {
                                LocaleHelper.writeChoice(context, mode)
                                settingsViewModel.setAppLanguage(mode)
                                (context as? Activity)?.recreate()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("settings_language_$mode"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Same tile treatment as every other settings row; the
                    // radio indicator moved to the trailing end.
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(raisedTileColor()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RadioButton(selected = selected, onClick = null)
                }
                if (index < languageChoices.lastIndex) {
                    SettingsRowDivider(68.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 3. Default Font Sizing adjustment
        SettingsGroupHeading(stringResource(R.string.settings_typography_title))
        Spacer(modifier = Modifier.height(8.dp))

        SettingsGroupCard {
            Column(modifier = Modifier.padding(16.dp)) {
                // Drag updates a LOCAL pending value (label & preview follow
                // live); the DataStore write fires exactly once, on release.
                // Committing on every tick was a disk write-storm per drag.
                var pendingFontSize by remember { mutableFloatStateOf(globalFontSize) }
                LaunchedEffect(globalFontSize) { pendingFontSize = globalFontSize }
                Text(
                    text = stringResource(R.string.settings_font_size_label, pendingFontSize.toInt()),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Same thin seek line as the reader (approved design); the
                // stock slider's thick track and stick thumb are gone. The
                // drag moves the local pending value in exact 1-sp steps and
                // the DataStore commit is debounced, so a drag still writes
                // once — never a write-storm.
                LaunchedEffect(pendingFontSize) {
                    if (pendingFontSize != globalFontSize) {
                        delay(350)
                        settingsViewModel.setGlobalFontSize(pendingFontSize)
                    }
                }
                ThinSeekBar(
                    fraction = (pendingFontSize - 12f) / 24f,
                    onFractionChange = { fraction ->
                        pendingFontSize = (12f + fraction * 24f).roundToInt().toFloat()
                    },
                    stepCount = 24,
                    thumbOnlyDrag = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_font_slider")
                )
                Spacer(modifier = Modifier.height(4.dp))
                // Sample preview — real salam text in authentic Nastaliq + RTL
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = "اللَّهُمَّ صَلِّ عَلَىٰ مُحَمَّدٍ وَعَلَىٰ آلِ مُحَمَّدٍ",
                        fontSize = pendingFontSize.sp,
                        fontFamily = NastaliqFamily,
                        lineHeight = (pendingFontSize * 2.0f).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                SettingsRowDivider(0.dp)
                // Font choice rows (approved design): current choice as the
                // subtitle; tapping opens the picker with live samples.
                FontChoiceRow(
                    title = stringResource(R.string.settings_reader_font),
                    choiceLabel = fontChoiceLabel(readerFont, customFonts),
                    testTag = "reader_font_btn",
                    onClick = { fontPickerTarget = "reader" }
                )
                // Audit 04 L2: 70dp lines the divider up with the
                // font rows' text start (16 padding + 40 icon + 14 gap).
                SettingsRowDivider(70.dp)
                FontChoiceRow(
                    title = stringResource(R.string.settings_title_font),
                    choiceLabel = fontChoiceLabel(titleFont, customFonts),
                    testTag = "title_font_btn",
                    onClick = { fontPickerTarget = "title" }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // App lock (PIN + biometric, fully offline). Sits above Backup
        // on purpose: the lock guards the library that backups protect.
        // PIN is always available — biometric is an extra, never the
        // only way in.
        SettingsGroupHeading(stringResource(R.string.lock_title))
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .flatBorder(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                SettingsActionRow(
                    icon = Icons.Default.Lock,
                    title = stringResource(R.string.lock_title),
                    subtitle = stringResource(R.string.lock_subtitle),
                    contentDescription = stringResource(R.string.lock_title),
                    enabled = true,
                    testTag = "lock_toggle",
                    onClick = {
                        if (lockBusy) {
                            // A tap mid-flight is dropped (the ViewModel
                            // serialises enable/disable); no second flip.
                        } else if (lockEnabled) {
                            lockViewModel.disableLock()
                        } else {
                            lockViewModel.tryEnableLock { result ->
                                when (result) {
                                    is LockViewModel.EnableResult.NeedsPin ->
                                        showPinDialog = true
                                    is LockViewModel.EnableResult.BlockedNoBackup ->
                                        showLockBlockedDialog = true
                                    is LockViewModel.EnableResult.Enabled -> Unit
                                }
                            }
                        }
                    },
                    trailing = {
                        EffectSwitch(
                            checked = lockEnabled,
                            enabled = !lockBusy,
                            onCheckedChange = { checked ->
                                if (!checked) {
                                    lockViewModel.disableLock()
                                } else {
                                    lockViewModel.tryEnableLock { result ->
                                        when (result) {
                                            is LockViewModel.EnableResult.NeedsPin ->
                                                showPinDialog = true
                                            is LockViewModel.EnableResult.BlockedNoBackup ->
                                                showLockBlockedDialog = true
                                            is LockViewModel.EnableResult.Enabled -> Unit
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("lock_switch")
                        )
                    }
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.Password,
                    title = stringResource(R.string.lock_pin_title),
                    subtitle = if (lockPinSet) {
                        stringResource(R.string.lock_change_pin)
                    } else {
                        stringResource(R.string.lock_set_pin)
                    },
                    contentDescription = stringResource(R.string.lock_pin_title),
                    enabled = true,
                    testTag = "lock_pin_btn",
                    onClick = { showPinDialog = true },
                    trailing = {}
                )
                if (lockViewModel.biometricAvailable) {
                    SettingsRowDivider()
                    SettingsActionRow(
                        icon = Icons.Default.Fingerprint,
                        title = stringResource(R.string.lock_biometric_setting),
                        subtitle = null,
                        contentDescription = stringResource(R.string.lock_biometric_setting),
                        enabled = lockEnabled,
                        testTag = "lock_biometric_row",
                        onClick = {
                            if (lockEnabled) {
                                lockViewModel.setBiometricEnabled(!lockBiometricEnabled)
                            }
                        },
                        trailing = {
                            EffectSwitch(
                                checked = lockBiometricEnabled,
                                onCheckedChange = { lockViewModel.setBiometricEnabled(it) },
                                enabled = lockEnabled,
                                modifier = Modifier.testTag("lock_biometric_switch")
                            )
                        }
                    )
                }
                // Auto-lock timer: how long the app may stay backgrounded
                // before it locks again. Immediate = lock at once.
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.Timer,
                    title = stringResource(R.string.lock_autolock_title),
                    subtitle = stringResource(
                        R.string.lock_autolock_subtitle,
                        when (lockAutoLockMinutes) {
                            10 -> stringResource(R.string.lock_autolock_10)
                            20 -> stringResource(R.string.lock_autolock_20)
                            30 -> stringResource(R.string.lock_autolock_30)
                            else -> stringResource(R.string.lock_autolock_immediate)
                        }
                    ),
                    contentDescription = stringResource(R.string.lock_autolock_title),
                    enabled = lockEnabled,
                    testTag = "lock_autolock_row",
                    onClick = { if (lockEnabled) showAutoLockDialog = true },
                    trailing = {}
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 3. Local Backup & Restore (offline)
        SettingsGroupHeading(stringResource(R.string.settings_backup_title))
        Spacer(modifier = Modifier.height(8.dp))

        // Grouped rows in one card (approved design) instead of two loose
        // buttons: icon well, title + subtitle, chevron.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .flatBorder(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                SettingsActionRow(
                    icon = Icons.Default.Download,
                    title = stringResource(R.string.settings_export_zip),
                    subtitle = stringResource(R.string.settings_export_subtitle),
                    contentDescription = stringResource(R.string.settings_export_cd),
                    enabled = !backupWorking,
                    testTag = "export_backup_btn",
                    onClick = {
                        // One-tap export into Download/NaatBook (approved
                        // design) — no picker for the common case. The type
                        // chooser dialog decides full vs entries-only.
                        // Audit fix M2: the app-folder destination needs
                        // Android 10+, so older devices go straight to
                        // the place chooser instead of failing later.
                        exportChoiceTarget = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            ExportTarget.APP_FOLDER
                        } else {
                            ExportTarget.CHOOSE_PLACE
                        }
                    },
                    trailing = {
                        // Separate tap target (not part of the row's tap):
                        // lets the user choose another place instead of the
                        // one-tap Download/NaatBook export. The function is
                        // preserved; the icon is restyled to the row's
                        // secondary tone so the trailing grammar stays quiet.
                        IconButton(
                            onClick = { exportChoiceTarget = ExportTarget.CHOOSE_PLACE },
                            enabled = !backupWorking,
                            modifier = Modifier.testTag("export_choose_place_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = stringResource(R.string.settings_export_choose_place_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
                SettingsRowDivider()
                SettingsActionRow(
                    icon = Icons.Default.Upload,
                    title = stringResource(R.string.settings_import_zip),
                    contentDescription = stringResource(R.string.settings_import_cd),
                    enabled = !backupWorking,
                    testTag = "import_backup_btn",
                    // Pure action row: no trailing glyph (trailing grammar).
                    trailing = {},
                    onClick = {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            putExtra(
                                Intent.EXTRA_MIME_TYPES,
                                arrayOf("application/zip", "application/octet-stream")
                            )
                            runCatching {
                                putExtra(
                                    android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                                    backupInitialUri(lastImportUri)
                                )
                            }
                        }
                        importBackupLauncher.launch(intent)
                    }
                )
                if (lastBackupText != null) {
                    SettingsRowDivider()
                    Text(
                        text = stringResource(R.string.settings_last_backup, lastBackupText!!),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 68.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)
                            .testTag("last_backup_text")
                    )
                }
            }
        }

        // Backup progress indicator
        backupProgress?.let { progress ->
            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .testTag("backup_progress_bar"),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (backupOperation == BackupViewModel.BackupOp.IMPORT)
                                R.string.settings_progress_importing
                            else
                                R.string.settings_progress_exporting
                        ) + " — ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // Audit TOP 4: stop an in-progress export/import. The
                    // work is cooperative — staging is cleaned and nothing
                    // partial is committed.
                    TextButton(
                        onClick = { backupViewModel.cancelBackupWork() },
                        modifier = Modifier.testTag("backup_cancel_btn")
                    ) { Text(stringResource(R.string.common_cancel)) }
                }
            }
        }

        // Nine-fixes (flaw 2): the empty-sync confirm dialog is gone — an
        // empty library never syncs, and the user is simply told nothing
        // was backed up. No forced path remains.

        // UX batch 1 (audit B1): with several backups in Drive, restore
        // asks which one — date and entry count per backup, newest first —
        // instead of blindly downloading the newest. Nine-fixes (flaw 9):
        // each backup also previews its first few entry titles, so the
        // chooser names what's inside.
        driveRestoreChoices?.let { choices ->
            AlertDialog(
                onDismissRequest = { driveViewModel.dismissRestoreChoices() },
                title = { Text(stringResource(R.string.drive_restore_choose_title)) },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        choices.forEach { info ->
                            val dateText = info.createdAtMs?.let { ms ->
                                java.text.SimpleDateFormat(
                                    "d MMM yyyy, h:mm a", java.util.Locale.getDefault()
                                ).format(java.util.Date(ms))
                            } ?: stringResource(R.string.drive_restore_date_unknown)
                            val count = driveBackupEntryCount(info.name)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { driveViewModel.chooseRestoreBackup(info) }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(dateText, fontWeight = FontWeight.SemiBold)
                                if (count != null) {
                                    Text(
                                        pluralStringResource(
                                            R.plurals.drive_restore_backup_count, count, count
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                // Nine-fixes (flaw 9): first few titles inside
                                // this backup, so the chooser names its contents.
                                if (info.previewTitles.isNotEmpty()) {
                                    Text(
                                        info.previewTitles.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { driveViewModel.dismissRestoreChoices() }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
                modifier = Modifier.testTag("drive_restore_chooser")
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 4. Google Drive Backup (online, opt-in)
        SettingsGroupHeading(stringResource(R.string.settings_drive_title))
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .flatBorder(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                if (driveEmail == null) {
                    SettingsActionRow(
                        icon = Icons.Default.CloudSync,
                        title = stringResource(R.string.settings_drive_connect),
                        subtitle = stringResource(R.string.settings_drive_connect_subtitle),
                        contentDescription = stringResource(R.string.settings_drive_connect),
                        enabled = !driveSyncing && !backupWorking,
                        testTag = "drive_connect_btn",
                        // Pure action row: no trailing glyph (trailing grammar).
                        trailing = {},
                        onClick = {
                            driveSignInLauncher.launch(driveViewModel.signInIntent())
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = driveEmail!!,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (driveLastSyncText != null) {
                                stringResource(
                                    R.string.settings_drive_last_sync, driveLastSyncText!!
                                )
                            } else {
                                stringResource(R.string.settings_drive_never_synced)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("drive_last_sync_text")
                        )
                        // Nine-fixes (flaw 6): gentle nudge when Drive is
                        // connected but nothing has synced for a week or more.
                        if (driveStaleReminder) {
                            Text(
                                text = stringResource(R.string.settings_drive_stale_reminder),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("drive_stale_reminder_text")
                            )
                        }
                        if (driveConsentNeeded) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha()),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { driveViewModel.launchPendingConsent() }
                                    .testTag("drive_consent_banner")
                            ) {
                                Text(
                                    text = stringResource(R.string.drive_sync_consent_banner),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    SettingsRowDivider(14.dp)
                    SettingsActionRow(
                        icon = Icons.Default.CloudUpload,
                        title = stringResource(R.string.settings_drive_sync_now),
                        contentDescription = stringResource(R.string.settings_drive_sync_now),
                        enabled = !driveSyncing && !backupWorking,
                        testTag = "drive_sync_btn",
                        // Pure action row: no trailing glyph (trailing grammar).
                        trailing = {},
                        onClick = {
                            requestNotificationsIfNeeded()
                            driveViewModel.syncNow()
                        }
                    )
                    SettingsRowDivider()
                    SettingsActionRow(
                        icon = Icons.Default.CloudDownload,
                        title = stringResource(R.string.settings_drive_restore),
                        contentDescription = stringResource(R.string.settings_drive_restore),
                        enabled = !driveSyncing && !backupWorking,
                        testTag = "drive_restore_btn",
                        // Pure action row: no trailing glyph (trailing grammar).
                        trailing = {},
                        onClick = { driveViewModel.restoreLatest() }
                        // (restoreLatest now lists the backups first — see DriveViewModel)
                    )
                    SettingsRowDivider()
                    SettingsActionRow(
                        icon = Icons.Default.CloudSync,
                        title = stringResource(R.string.settings_drive_auto),
                        subtitle = stringResource(R.string.settings_drive_auto_subtitle),
                        contentDescription = stringResource(R.string.settings_drive_auto),
                        enabled = !driveSyncing,
                        testTag = "drive_auto_row",
                        onClick = {
                            val next = !driveAutoSync
                            if (next) requestNotificationsIfNeeded()
                            driveViewModel.setAutoSync(next)
                        },
                        trailing = {
                            EffectSwitch(
                                checked = driveAutoSync,
                                enabled = !driveSyncing,
                                onCheckedChange = { next ->
                                    if (next) requestNotificationsIfNeeded()
                                    driveViewModel.setAutoSync(next)
                                },
                                modifier = Modifier.testTag("drive_auto_switch")
                            )
                        }
                    )
                    SettingsRowDivider()
                    // Auto-sync schedule: shown only while auto-sync is on.
                    // Same grouped-row language as the rest of the card (title
                    // row + a check on the selected interval); monochrome.
                    AnimatedVisibility(
                        visible = driveAutoSync,
                        enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                      Column {
                        Column(
                            modifier = Modifier.padding(
                                start = 68.dp,
                                end = 14.dp,
                                top = 10.dp,
                                bottom = 4.dp
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.settings_drive_interval_title),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val intervalChoices = listOf(
                                DriveSyncInterval.OPEN to
                                    stringResource(R.string.settings_drive_interval_open),
                                DriveSyncInterval.DAILY to
                                    stringResource(R.string.settings_drive_interval_daily),
                                DriveSyncInterval.WEEKLY to
                                    stringResource(R.string.settings_drive_interval_weekly)
                            )
                            intervalChoices.forEach { (interval, label) ->
                                val selected = driveSyncInterval == interval
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !driveSyncing) {
                                            if (!selected) {
                                                driveViewModel.setSyncInterval(interval)
                                            }
                                        }
                                        .padding(vertical = 9.dp)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("drive_interval_${interval.key}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                }
                            }
                        }
                        SettingsRowDivider()
                      }
                    }
                    SettingsActionRow(
                        icon = Icons.Default.CloudOff,
                        title = stringResource(R.string.settings_drive_disconnect),
                        subtitle = stringResource(R.string.settings_drive_disconnect_subtitle),
                        contentDescription = stringResource(R.string.settings_drive_disconnect),
                        enabled = !driveSyncing && !backupWorking,
                        testTag = "drive_disconnect_btn",
                        // Pure action row: no trailing glyph (trailing grammar).
                        trailing = {},
                        onClick = { driveDisconnectConfirm = true }
                    )
                }
            }
        }

        // Drive sync/download progress indicator
        driveProgress?.let { progress ->
            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                val retrying = driveOperation == DriveViewModel.DriveOp.SYNC && driveSyncRetrying
                val waiting = driveOperation == DriveViewModel.DriveOp.SYNC && driveWaitingNetwork
                if (waiting || retrying) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .testTag("drive_progress_bar"),
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .testTag("drive_progress_bar"),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            retrying -> stringResource(R.string.status_drive_sync_retrying_short)
                            waiting -> stringResource(R.string.status_drive_sync_waiting_network)
                            driveOperation == DriveViewModel.DriveOp.DOWNLOAD ->
                                stringResource(R.string.settings_progress_downloading) + " — ${(progress * 100).toInt()}%"
                            else ->
                                stringResource(R.string.settings_progress_syncing) + " — ${(progress * 100).toInt()}%"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // Audit TOP 4: stop an in-progress Drive sync/download.
                    TextButton(
                        onClick = { driveViewModel.cancelDriveWork() },
                        modifier = Modifier.testTag("drive_cancel_btn")
                    ) { Text(stringResource(R.string.common_cancel)) }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // App intro replay (the first-launch pages, on demand).
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .flatBorder(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            SettingsActionRow(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                title = stringResource(R.string.settings_intro_title),
                subtitle = stringResource(R.string.settings_intro_subtitle),
                contentDescription = stringResource(R.string.settings_intro_cd),
                enabled = true,
                testTag = "settings_intro_btn",
                onClick = onShowIntro
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Destructive data action, kept apart from Backup: wiping the
        // library is not a backup operation, and it must never sit next
        // to the one-tap export/import rows.
        SettingsGroupHeading(stringResource(R.string.settings_data_title))
        Spacer(modifier = Modifier.height(8.dp))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .flatBorder(RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column {
                SettingsActionRow(
                    icon = Icons.Default.Delete,
                    title = stringResource(R.string.settings_clear_data_title),
                    subtitle = stringResource(R.string.settings_clear_data_subtitle),
                    contentDescription = stringResource(R.string.settings_clear_data_cd),
                    enabled = !backupWorking && !driveSyncing,
                    testTag = "clear_data_btn",
                    onClick = { showClearDataConfirm = true },
                    trailing = {}
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // About group: privacy policy + contact info. The app identity
        // lives in the header at the top of this page.
        SettingsGroupHeading(stringResource(R.string.settings_about_group))
        Spacer(modifier = Modifier.height(8.dp))

        SettingsGroupCard {
            SettingsActionRow(
                icon = Icons.Default.Description,
                title = stringResource(R.string.settings_privacy_row),
                subtitle = stringResource(R.string.settings_privacy_row_sub),
                contentDescription = stringResource(R.string.settings_privacy_row),
                enabled = true,
                testTag = "about_privacy_row",
                onClick = onOpenPrivacyPolicy
            )
            SettingsRowDivider()
            SettingsActionRow(
                icon = Icons.Default.MailOutline,
                title = stringResource(R.string.settings_contact_row),
                subtitle = stringResource(R.string.settings_contact_row_sub),
                contentDescription = stringResource(R.string.settings_contact_row),
                enabled = true,
                testTag = "about_contact_row",
                onClick = onOpenContactUs
            )
        }

        // Version footer (owner order 2026-10-28): the version lives
        // here at the bottom now, not in the identity header.
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = BuildConfig.VERSION_NAME,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_version_footer"),
            textAlign = TextAlign.Center
        )
    }
}

/** Uniform bordered card shared by every settings group (matches the
 * Drive/Export card treatment: visible border, 12dp corners, slightly
 * grey fill — surfaceVariant on the widened depth ladder — so each
 * section reads as a grey
 * card against the page background in both themes). */
@Composable
private fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .flatBorder(RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(content = content)
    }
}

/** Uniform small grey heading above every settings group, shown as-is —
 * the titles localize into Urdu, where uppercasing is meaningless and
 * letter-tracking breaks Arabic joining. */
@Composable
private fun SettingsGroupHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Uniform hairline divider between rows inside a group card. */
@Composable
private fun SettingsRowDivider(start: Dp = 68.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    )
}

/** One tappable font-choice row inside the typography card: name + current
 * value at the trailing end (Telegram-Language-row style), no chevron and no
 * duplicated subtitle. */
@Composable
private fun FontChoiceRow(
    title: String,
    choiceLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(raisedTileColor()),
            contentAlignment = Alignment.Center
        ) {
            Text("Aa", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = choiceLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Naming step after a font file validates: shows the real file, an editable name, and a live sample. */
@Composable
private fun FontNameDialog(
    pending: PendingFontImport,
    onSave: (String) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(pending) { mutableStateOf(pending.suggestedName) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.settings_font_new_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.settings_font_file_label, pending.sourceName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= CustomFontStore.MAX_FONT_NAME_LENGTH) name = it },
                    label = { Text(stringResource(R.string.settings_font_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("font_name_field")
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = com.aistudio.mynaatnotebook.ui.theme.FontScriptDetector.sampleText(
                        selectedCategory = com.aistudio.mynaatnotebook.ui.theme.FontCategory.ALL,
                        detectedCategories = pending.detectedCategories
                    ),
                    fontFamily = pending.family,
                    fontSize = 26.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.settings_font_sample_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("font_save_btn")
            ) { Text(stringResource(R.string.settings_font_save)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

/** One tappable row inside the Settings data card: icon well, title + subtitle, chevron. */
@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    // Display-only rows (e.g. a status line): no click target, no
    // ripple, but the row keeps its normal colours (unlike enabled=false).
    clickable: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (clickable) Modifier.clickable(enabled = enabled, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(raisedTileColor()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) MaterialTheme.colorScheme.onBackground else secondaryTextColor(),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else secondaryTextColor()
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    // A disabled row dims as a whole: the old code left
                    // the subtitle at full strength while the title and
                    // icon faded, which read as a half-broken row.
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else secondaryTextColor()
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Starting-point hint for the system document picker: the document the user
 * picked last time, else the app's own Download/NaatBook folder. Android
 * treats EXTRA_INITIAL_URI as a hint — most DocumentsUI builds (incl.
 * Samsung's) open there, but nothing can force it.
 */
private fun backupInitialUri(persisted: String?): Uri =
    persisted?.let { runCatching { Uri.parse(it) }.getOrNull() }
        ?: android.provider.DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Download/NaatBook"
        )

/** App-lock PIN setup: 4 digits + confirm. Mismatch is shown in place
 * and the confirm field is cleared — nothing is stored until both agree.
 * When a PIN already exists (change flow), the current PIN must be
 * proven first and the new PIN is only saved after that check passes. */
@Composable
private fun PinSetupDialog(
    title: String,
    requireCurrentPin: Boolean = false,
    lockoutUntilMs: Long = 0L,
    onVerifyCurrentPin: ((String, (Boolean) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var mismatch by rememberSaveable { mutableStateOf(false) }
    var current by rememberSaveable { mutableStateOf("") }
    var currentError by rememberSaveable { mutableStateOf(false) }
    var currentVerified by rememberSaveable { mutableStateOf(false) }
    var verifyingPin by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockoutUntilMs) {
        while (System.currentTimeMillis() < lockoutUntilMs) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowMs = System.currentTimeMillis()
    }
    val remainingSec = ((lockoutUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    val isLockedOut = requireCurrentPin && !currentVerified && remainingSec > 0L
    val pinKeyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (requireCurrentPin && !currentVerified) R.string.lock_pin_change_message
                        else R.string.lock_pin_set_message
                    )
                )
                if (isLockedOut) {
                    Text(
                        text = stringResource(
                            R.string.lock_try_again_in,
                            stringResource(R.string.lock_seconds_short, remainingSec.toInt())
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (requireCurrentPin && !currentVerified) {
                    OutlinedTextField(
                        value = current,
                        onValueChange = {
                            current = it.filter { ch -> ch.isDigit() }.take(4)
                            currentError = false
                        },
                        enabled = !isLockedOut && !verifyingPin,
                        label = { Text(stringResource(R.string.lock_pin_current)) },
                        singleLine = true,
                        keyboardOptions = pinKeyboard,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = currentError,
                        supportingText = if (currentError) {
                            { Text(stringResource(R.string.lock_pin_wrong_current)) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("lock_pin_current_field")
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter { ch -> ch.isDigit() }.take(4)
                        mismatch = false
                    },
                    enabled = !verifyingPin,
                    label = { Text(stringResource(R.string.lock_pin_title)) },
                    singleLine = true,
                    keyboardOptions = pinKeyboard,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("lock_pin_field")
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = it.filter { ch -> ch.isDigit() }.take(4)
                        mismatch = false
                    },
                    enabled = !verifyingPin,
                    label = { Text(stringResource(R.string.lock_pin_confirm)) },
                    singleLine = true,
                    keyboardOptions = pinKeyboard,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = mismatch,
                    supportingText = if (mismatch) {
                        { Text(stringResource(R.string.lock_pin_mismatch)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("lock_pin_confirm_field")
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !verifyingPin && !isLockedOut &&
                    pin.length == 4 && confirm.length == 4 &&
                    (!requireCurrentPin || currentVerified || current.length == 4),
                onClick = {
                    val trySave = {
                        if (pin == confirm) {
                            onConfirm(pin)
                        } else {
                            mismatch = true
                            confirm = ""
                        }
                    }
                    if (requireCurrentPin && !currentVerified) {
                        verifyingPin = true
                        onVerifyCurrentPin?.invoke(current) { ok ->
                            verifyingPin = false
                            if (ok) {
                                currentVerified = true
                                trySave()
                            } else {
                                currentError = true
                                current = ""
                            }
                        }
                    } else {
                        trySave()
                    }
                },
                modifier = Modifier.testTag("lock_pin_save")
            ) {
                Text(stringResource(R.string.common_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        modifier = Modifier.testTag("lock_pin_dialog")
    )
}
