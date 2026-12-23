package com.aistudio.mynaatnotebook.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aistudio.mynaatnotebook.viewmodel.StatusMessage
import com.aistudio.mynaatnotebook.viewmodel.resolve
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.aistudio.mynaatnotebook.R
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aistudio.mynaatnotebook.data.NaatEntity
import com.aistudio.mynaatnotebook.ui.components.GlobalMiniPlayer
import com.aistudio.mynaatnotebook.ui.components.NaatBottomNavigation
import com.aistudio.mynaatnotebook.ui.components.rememberReducedMotion
import com.aistudio.mynaatnotebook.ui.editor.NonDismissibleEditorSheet
import com.aistudio.mynaatnotebook.ui.library.LibraryScreen
import com.aistudio.mynaatnotebook.ui.onboarding.OnboardingScreen
import com.aistudio.mynaatnotebook.ui.reader.LyricsReaderScreen
import com.aistudio.mynaatnotebook.ui.settings.ContactUsScreen
import com.aistudio.mynaatnotebook.ui.settings.PrivacyPolicyScreen
import com.aistudio.mynaatnotebook.ui.settings.SettingsScreen
import com.aistudio.mynaatnotebook.ui.theme.FontChoices
import com.aistudio.mynaatnotebook.ui.theme.MyApplicationTheme
import com.aistudio.mynaatnotebook.ui.theme.destructiveTextColor
import kotlinx.coroutines.flow.collectLatest
import com.aistudio.mynaatnotebook.ui.lock.LockScreen
import com.aistudio.mynaatnotebook.viewmodel.BackupViewModel
import com.aistudio.mynaatnotebook.viewmodel.DriveViewModel
import com.aistudio.mynaatnotebook.viewmodel.LockViewModel
import com.aistudio.mynaatnotebook.viewmodel.NaatViewModel
import com.aistudio.mynaatnotebook.viewmodel.SettingsViewModel

/**
 * Audit TOP 3: which editor-open request is waiting on the parked-draft
 * resume question. A transient question, never data.
 */
sealed interface KeptDraftPrompt {
    /** The + button was tapped while a draft was parked for later. */
    data object NewEntry : KeptDraftPrompt

    /** Editing [naat] was requested while a draft for another entry was parked. */
    data class EditEntry(val naat: NaatEntity) : KeptDraftPrompt
}

private object NaatRoutes {
    const val HOME = "home"
    const val READER = "reader"
    const val PRIVACY = "privacy_policy"
    const val CONTACT = "contact_us"
}

@Composable
fun NaatApp(
    viewModel: NaatViewModel,
    settingsViewModel: SettingsViewModel,
    backupViewModel: BackupViewModel,
    driveViewModel: DriveViewModel,
    lockViewModel: LockViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val tabStateHolder = rememberSaveableStateHolder()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val reducedMotion = rememberReducedMotion()
    // Floating bottom chrome only reserves space when it will actually
    // draw: the nav pill at Home, or the mini-player while audio lives.
    val miniPlayerSession by viewModel.playbackController.hasActiveSession
        .collectAsStateWithLifecycle()
    val miniPlayerEntry by viewModel.playbackController.nowPlaying
        .collectAsStateWithLifecycle()
    // First-run pulse gate: the live category counts, summed. Empty map =
    // empty library = pulse on; the moment the first entry lands, the sum
    // goes above zero and the pulse stops by itself.
    val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
    val showAddModal by viewModel.showAddModal.collectAsStateWithLifecycle()
    val selectedNaat by viewModel.selectedNaat.collectAsStateWithLifecycle()
    val themeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    // First-launch intro gate: null = store has not answered yet (splash),
    // false = show the intro, true = straight into the app. introRequested
    // is the Settings "App intro" replay.
    val onboardingSeen by settingsViewModel.onboardingSeen.collectAsStateWithLifecycle()
    var introRequested by rememberSaveable { mutableStateOf(false) }
    val foldersWithEntries by settingsViewModel.foldersWithEntries.collectAsStateWithLifecycle()
    // Raw title choice + custom families for the title surfaces. Every
    // surface resolves per-entry from its title's script (Audit fix M7);
    // the old single global family (urduScript = false) fell back to
    // SansSerif for Urdu titles whenever the choice was AUTO.
    val titleFontChoice by settingsViewModel.titleFont.collectAsStateWithLifecycle()
    val customFamilies by settingsViewModel.customFamilies.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isAttaching by viewModel.isAttachingFile.collectAsStateWithLifecycle()
    // Arena E1: the parked-draft prompt names the draft it asks about.
    val keptDraftInfo by viewModel.keptDraftInfo.collectAsStateWithLifecycle()

    var showDiscardConfirmation by rememberSaveable { mutableStateOf(false) }
    // Audit TOP 3: which parked-draft resume prompt is showing, if any. Not
    // saveable on purpose — it is a transient question, never data.
    var keptDraftPrompt by remember { mutableStateOf<KeptDraftPrompt?>(null) }
    // Navigation debounce: time-based, can never get stuck. The old boolean
    // guard (detailNavigationPending) could stick at true and silently kill all
    // taps. A timestamp simply expires — no reset logic to fail.
    var lastNavigationAttempt by remember { mutableStateOf(0L) }
    fun navigationDebouncePassed(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastNavigationAttempt < 500) return false
        lastNavigationAttempt = now
        return true
    }
    LaunchedEffect(currentRoute, showAddModal) {
        if (!showAddModal) showDiscardConfirmation = false
    }

    val darkThemeEnabled = when (themeMode) {
        "white" -> false
        "black" -> true
        else -> isSystemInDarkTheme()
    }

    // App lock: the grace clock starts on background, and the foreground
    // decision runs through AutoLockPolicy (Immediate / grace timer).
    // One atomic read of the lock gate: enabled + unlocked arrive
    // together, so the overlay can never flash on a half-updated pair.
    val lockState by lockViewModel.lockState.collectAsStateWithLifecycle()
    // The gate starts (enabled=false) until the store answers: the
    // splash below stays up until it does, so a locked library can
    // never flash for a frame on cold start.
    val lockLoaded by lockViewModel.lockLoaded.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> lockViewModel.onBackgrounded()
                Lifecycle.Event.ON_START -> lockViewModel.onForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Audit 03 M13: status messages arrive on a queue — every receipt is
    // shown, even when two land back to back.
    LaunchedEffect(Unit) {
        viewModel.statusMessages.collect { message ->
            Toast.makeText(context, message.resolve(context), Toast.LENGTH_LONG).show()
        }
    }

    // Reader closure remains state-driven. Editor closure is sheet state-driven, so
    // there is no second NavHost pop authority for add/edit requests.
    LaunchedEffect(currentRoute, selectedNaat) {
        if (currentRoute == NaatRoutes.READER && selectedNaat == null) navController.popBackStack()
    }

    // Audit #21: one-shot resume-point restore after process death.
    LaunchedEffect(Unit) { viewModel.restoreLastPlaybackIfNeeded() }

    AppBackHandler(
        currentRoute,
        currentTab,
        showAddModal,
        // Audit 03 L2: while the intro overlay is up (first run or a
        // Settings replay), Back belongs to the intro — the handler used
        // to reset the library state underneath it.
        overlayVisible = onboardingSeen == false || introRequested,
        viewModel,
        onReaderBack = {
            viewModel.selectNaat(null)
            navController.popBackStack()
        }
    )

    fun openReader(id: Int) {
        if (showAddModal) return
        if (!navigationDebouncePassed()) return
        // Do NOT require currentRoute == HOME. The back-stack pop when leaving
        // the reader can fail silently, leaving currentRoute stuck at READER
        // while the UI shows the list. In that state the old route check
        // silently killed every tap. Navigating with launchSingleTop is safe
        // from any route: it never duplicates the reader, and selectNaat
        // updates the displayed entry.
        viewModel.loadNaat(
            id = id,
            onLoaded = { naat ->
                viewModel.recordEntryOpened(naat.id)
                viewModel.selectNaat(naat)
                navController.navigate(NaatRoutes.READER) { launchSingleTop = true }
            },
            onFailure = { /* debounce expires on its own; nothing to reset */ }
        )
    }

    fun openEditorEntry(naat: NaatEntity) {
        if (showAddModal) return
        if (!navigationDebouncePassed()) return
        // Audit TOP 3: a parked "keep for later" draft for a DIFFERENT entry
        // would be destroyed by startEditNaat — offer the resume instead.
        // (The same entry resumes silently inside startEditNaat already.)
        if (viewModel.keptDraftPending && viewModel.editorDraft.value.editingId != naat.id) {
            keptDraftPrompt = KeptDraftPrompt.EditEntry(naat)
            return
        }
        viewModel.startEditNaat(naat)
    }

    fun openEditorById(id: Int) {
        if (showAddModal || currentRoute != NaatRoutes.HOME) return
        if (!navigationDebouncePassed()) return
        viewModel.loadNaat(
            id = id,
            // Audit fix H2: the same parked-draft guard as openEditorEntry.
            // Without it, tapping Edit on a Library row silently destroyed
            // a parked "Save draft for later" draft and its audio.
            onLoaded = { naat ->
                if (viewModel.keptDraftPending && viewModel.editorDraft.value.editingId != naat.id) {
                    keptDraftPrompt = KeptDraftPrompt.EditEntry(naat)
                } else {
                    viewModel.startEditNaat(naat)
                }
            },
            onFailure = { /* debounce expires on its own; nothing to reset */ }
        )
    }

    fun openAdd() {
        if (showAddModal || currentRoute != NaatRoutes.HOME) return
        if (!navigationDebouncePassed()) return
        // Audit TOP 3: the FAB always meant "deliberately fresh", but a
        // parked "keep for later" draft must not die silently — ask first.
        if (viewModel.keptDraftPending) {
            keptDraftPrompt = KeptDraftPrompt.NewEntry
            return
        }
        // A FAB press always represents a deliberately fresh new entry, never a
        // dormant edit draft. startAddDraft handles recorder/file cleanup off-main.
        // Arena L1: started from inside a folder, the entry is pre-filed there.
        viewModel.startAddDraft(
            forceFresh = true,
            initialCategory = viewModel.selectedFolder.value
        )
    }

    fun requestEditorClose() {
        if (isSaving) {
            // Audit 03 L7: a back press during save used to be swallowed
            // without a trace, reading as a frozen app.
            Toast.makeText(context, R.string.status_busy_wait, Toast.LENGTH_SHORT).show()
            return
        }
        // Audit #18: an in-progress attach no longer traps the editor —
        // closing cancels the attach and proceeds as usual.
        if (isAttaching) viewModel.cancelAttach()
        if (viewModel.hasUnsavedEditorChanges()) {
            showDiscardConfirmation = true
        } else {
            viewModel.setShowAddModal(false)
        }
    }

    MyApplicationTheme(darkTheme = darkThemeEnabled) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                // Audit TOP 1: the undo-delete snackbar host. The toast bus
                // (StatusReporter) cannot carry actions, so delete undo offers
                // travel on their own one-shot flow and are shown here.
                val snackbarHostState = remember { SnackbarHostState() }
                val undoDeletedMessage = stringResource(R.string.status_entry_deleted)
                val undoActionLabel = stringResource(R.string.common_undo)
                // A stale token (window already expired) is a no-op inside
                // the viewmodel, so a late tap can never resurrect a
                // finalized deletion.
                LaunchedEffect(Unit) {
                    // collectLatest: a newer delete replaces the visible
                    // snackbar instead of queueing behind it (only the
                    // newest deletion is undoable anyway — a fresh delete
                    // finalizes the previous one inside the viewmodel).
                    viewModel.undoDeleteOffers.collectLatest { offer ->
                        if (offer == null || !viewModel.isUndoOfferLive(offer.token)) {
                            return@collectLatest
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = undoDeletedMessage,
                            actionLabel = undoActionLabel,
                            duration = SnackbarDuration.Long
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.undoDelete(offer.token)
                        }
                    }
                }
                // The non-draggable editor sheet owns the full available height below
                // the status bar, while its LazyColumn remains the only inner scroller.
                val atHome = currentRoute == null || currentRoute == NaatRoutes.HOME

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            // Themed to the monochrome identity (audit:
                            // stock snackbar/dialog surfaces broke it).
                            Snackbar(
                                snackbarData = data,
                                shape = MaterialTheme.shapes.large,
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                actionColor = MaterialTheme.colorScheme.inverseOnSurface
                            )
                        }
                    },
                    bottomBar = {
                        // The mini player shows on Home and on the Privacy /
                        // Contact screens (Arena X5): opening those used to
                        // make the bar vanish while the audio kept playing.
                        // The bottom navigation stays home-only, and the
                        // reader is still excluded — it has its own audio
                        // controls, and the anti-bleed rule stops playback
                        // when switching entries.
                        val showMiniPlayer = (atHome ||
                            currentRoute == NaatRoutes.PRIVACY ||
                            currentRoute == NaatRoutes.CONTACT) &&
                            miniPlayerSession && miniPlayerEntry != null
                        // Floating chrome: inset from the screen edges
                        // so the nav pill and mini-player hover above
                        // the page instead of forming two solid bars
                        // stacked edge to edge (audit finding).
                        // Jerk audit 2026-12-21: the pills used to pop
                        // in/out and the Scaffold content padding
                        // jumped with them (mini-player start/stop,
                        // reader open/back). Each pill now expands/
                        // shrinks + fades and the chrome padding
                        // tweens, so content glides instead of jumping.
                        val chromeVisible = showMiniPlayer || atHome
                        val chromeTopPad by animateDpAsState(
                            targetValue = if (chromeVisible) 6.dp else 0.dp,
                            animationSpec = tween(if (reducedMotion) 0 else 240),
                            label = "chrome_top_pad"
                        )
                        val chromeBottomPad by animateDpAsState(
                            targetValue = if (chromeVisible) 12.dp else 0.dp,
                            animationSpec = tween(if (reducedMotion) 0 else 240),
                            label = "chrome_bottom_pad"
                        )
                        val pillEnter = if (reducedMotion) {
                            fadeIn(tween(0))
                        } else {
                            expandVertically(tween(240)) + fadeIn(tween(240))
                        }
                        val pillExit = if (reducedMotion) {
                            fadeOut(tween(0))
                        } else {
                            shrinkVertically(tween(220)) + fadeOut(tween(160))
                        }
                        Column(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(
                                    start = 16.dp, end = 16.dp,
                                    top = chromeTopPad, bottom = chromeBottomPad
                                )
                        ) {
                            AnimatedVisibility(
                                visible = showMiniPlayer,
                                enter = pillEnter,
                                exit = pillExit
                            ) {
                              Column {
                                GlobalMiniPlayer(
                                    viewModel = viewModel,
                                    titleFontChoice = titleFontChoice,
                                    customFamilies = customFamilies,
                                    onOpen = {
                                        viewModel.openNowPlayingEntry { found ->
                                            if (found && !showAddModal && navigationDebouncePassed()) {
                                                navController.navigate(NaatRoutes.READER) {
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    }
                                )
                                // Gap to the nav pill, animated with it.
                                val gap by animateDpAsState(
                                    targetValue = if (atHome) 8.dp else 0.dp,
                                    animationSpec = tween(if (reducedMotion) 0 else 240),
                                    label = "chrome_gap"
                                )
                                Spacer(modifier = Modifier.height(gap))
                              }
                            }
                            AnimatedVisibility(
                                visible = atHome,
                                enter = pillEnter,
                                exit = pillExit
                            ) {
                                    NaatBottomNavigation(
                                        currentTab = currentTab,
                                        onTabSelected = { tab ->
                                            if (tab != currentTab) viewModel.selectTab(tab)
                                        },
                                        onAddRequested = ::openAdd,
                                        showAddPulse = categoryCounts.values.sum() == 0
                                    )
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = NaatRoutes.HOME,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(MaterialTheme.colorScheme.background),
                        // Motion system (audit: every navigation was a
                        // hard cut — the main "jerky, not premium" cause).
                        // Forward: new screen slides in from the right
                        // with a fade; Back reverses it, so the spatial
                        // relationship list -> reader -> back is visible.
                        // Animator scale 0 keeps the old instant cuts.
                        enterTransition = {
                            if (reducedMotion) EnterTransition.None
                            else slideInHorizontally(
                                animationSpec = tween(260),
                                initialOffsetX = { it / 6 }
                            ) + fadeIn(animationSpec = tween(260))
                        },
                        exitTransition = {
                            if (reducedMotion) ExitTransition.None
                            else slideOutHorizontally(
                                animationSpec = tween(260),
                                targetOffsetX = { -it / 10 }
                            ) + fadeOut(animationSpec = tween(200))
                        },
                        popEnterTransition = {
                            if (reducedMotion) EnterTransition.None
                            else slideInHorizontally(
                                animationSpec = tween(260),
                                initialOffsetX = { -it / 10 }
                            ) + fadeIn(animationSpec = tween(260))
                        },
                        popExitTransition = {
                            if (reducedMotion) ExitTransition.None
                            else slideOutHorizontally(
                                animationSpec = tween(260),
                                targetOffsetX = { it / 6 }
                            ) + fadeOut(animationSpec = tween(200))
                        }
                    ) {
                        composable(NaatRoutes.HOME) {
                            // Top-level tabs switch in-place (no back-stack
                            // transaction), with a short directional
                            // fade+slide so the switch has a defined
                            // behaviour instead of a hard cut. Direction
                            // follows tab order; SaveableStateProvider
                            // keeps each tab's scroll/state alive.
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    if (reducedMotion) {
                                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    } else {
                                        val direction =
                                            if (targetState > initialState) 1 else -1
                                        (slideInHorizontally(
                                            animationSpec = tween(240),
                                            initialOffsetX = { direction * it / 8 }
                                        ) + fadeIn(animationSpec = tween(240))) togetherWith
                                            (slideOutHorizontally(
                                                animationSpec = tween(240),
                                                targetOffsetX = { -direction * it / 8 }
                                            ) + fadeOut(animationSpec = tween(180)))
                                    }
                                },
                                label = "tab_switch"
                            ) { tab ->
                            tabStateHolder.SaveableStateProvider(tab) {
                                when (tab) {
                                    2 -> SettingsScreen(
                                        settingsViewModel,
                                        backupViewModel,
                                        driveViewModel,
                                        lockViewModel,
                                        viewModel,
                                        onShowIntro = { introRequested = true },
                                        onOpenPrivacyPolicy = {
                                            navController.navigate(NaatRoutes.PRIVACY) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenContactUs = {
                                            navController.navigate(NaatRoutes.CONTACT) {
                                                launchSingleTop = true
                                            }
                                        }
                                    )
                                    else -> LibraryScreen(
                                        viewModel = viewModel,
                                        onOpenReader = ::openReader,
                                        onEdit = ::openEditorById,
                                        onAddEntry = ::openAdd,
                                        foldersWithEntries = foldersWithEntries,
                                        onFoldersSeen = settingsViewModel::markFoldersWithEntries,
                                        titleFontChoice = titleFontChoice,
                                        customFamilies = customFamilies
                                    )
                                }
                            }
                            }
                        }
                        composable(NaatRoutes.PRIVACY) {
                            PrivacyPolicyScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(NaatRoutes.CONTACT) {
                            ContactUsScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(NaatRoutes.READER) {
                            selectedNaat?.let { naat ->
                                LyricsReaderScreen(
                                    naat = naat,
                                    viewModel = viewModel,
                                    settingsViewModel = settingsViewModel,
                                    onClose = {
                                        viewModel.selectNaat(null)
                                        navController.popBackStack()
                                    },
                                    onEdit = ::openEditorEntry
                                )
                            }
                        }
                    }
                }

                // Editor sheet slides up/down (jerk audit: it used
                // to teleport in and out). Keep it composed for the
                // exit slide after showAddModal flips off.
                var editorRendered by remember { mutableStateOf(false) }
                LaunchedEffect(showAddModal) {
                    if (showAddModal) {
                        editorRendered = true
                    } else if (editorRendered) {
                        kotlinx.coroutines.delay(if (reducedMotion) 60L else 260L)
                        editorRendered = false
                    }
                }
                if (editorRendered) {
                    NonDismissibleEditorSheet(
                        viewModel = viewModel,
                        settingsViewModel = settingsViewModel,
                        discardConfirmationVisible = showDiscardConfirmation,
                        visible = showAddModal,
                        onRequestClose = ::requestEditorClose
                    )
                }

                if (showDiscardConfirmation) {
                    AlertDialog(
                        onDismissRequest = { showDiscardConfirmation = false },
                        title = { Text(stringResource(R.string.discard_title)) },
                        // Audit 04 L3: the message slot holds the message
                        // only — "Save draft for later" used to be embedded
                        // in it as a full-width button, breaking the
                        // anatomy every other dialog follows. It is the
                        // dialog's primary (confirm) action now.
                        text = { Text(stringResource(R.string.discard_message)) },
                        confirmButton = {
                            // Audit TOP 3: park the draft instead of
                            // destroying it — text, fonts, recording and
                            // attachment stay on disk for later.
                            TextButton(
                                onClick = {
                                    showDiscardConfirmation = false
                                    viewModel.keepEditorDraftForLater()
                                }
                            ) { Text(stringResource(R.string.editor_keep_draft)) }
                        },
                        dismissButton = {
                            Row {
                                TextButton(
                                    onClick = {
                                        showDiscardConfirmation = false
                                        viewModel.setShowAddModal(false)
                                    }
                                ) {
                                    Text(
                                        stringResource(R.string.common_discard),
                                        color = destructiveTextColor()
                                    )
                                }
                                TextButton(onClick = { showDiscardConfirmation = false }) {
                                    Text(stringResource(R.string.discard_keep_editing))
                                }
                            }
                        }
                    )
                }

                // Audit TOP 3: a parked "keep for later" draft must not die
                // silently when the user taps + or edits a different entry.
                keptDraftPrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = { keptDraftPrompt = null },
                        title = { Text(stringResource(R.string.editor_kept_draft_title)) },
                        text = {
                            val label = keptDraftInfo?.label
                            Text(
                                if (label != null) {
                                    stringResource(R.string.editor_kept_draft_message, label)
                                } else {
                                    stringResource(R.string.editor_kept_draft_message_unnamed)
                                }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    keptDraftPrompt = null
                                    viewModel.resumeKeptDraft()
                                }
                            ) { Text(stringResource(R.string.editor_kept_draft_continue)) }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    keptDraftPrompt = null
                                    when (prompt) {
                                        is KeptDraftPrompt.NewEntry ->
                                            viewModel.startAddDraft(
                                                forceFresh = true,
                                                initialCategory = viewModel.selectedFolder.value
                                            )
                                        is KeptDraftPrompt.EditEntry ->
                                            viewModel.startEditNaat(prompt.naat)
                                    }
                                }
                            ) {
                                Text(
                                    stringResource(
                                        if (prompt is KeptDraftPrompt.NewEntry)
                                            R.string.editor_kept_draft_fresh
                                        else
                                            R.string.editor_kept_draft_edit_anyway
                                    )
                                )
                            }
                        }
                    )
                }

                // Audit #19: exact-duplicate warning for a brand-new entry.
                val duplicateSavePrompt by viewModel.duplicateSavePrompt
                    .collectAsStateWithLifecycle()
                duplicateSavePrompt?.let { existingTitle ->
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissDuplicateSavePrompt() },
                        title = { Text(stringResource(R.string.editor_duplicate_title)) },
                        text = {
                            Text(stringResource(R.string.editor_duplicate_message, existingTitle))
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.dismissDuplicateSavePrompt()
                                    viewModel.saveDraft(forceSave = true)
                                }
                            ) { Text(stringResource(R.string.editor_duplicate_save_anyway)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { viewModel.dismissDuplicateSavePrompt() }) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                    )
                }

                // First-launch intro overlay (covers everything until done
                // or skipped). While the store has not answered, a plain
                // splash with the app mark avoids any flash of either UI.
                // The lock gate loads from the same store: until it has
                // answered too, the library stays behind the splash even
                // when the intro is already known.
                AnimatedVisibility(
                    visible = onboardingSeen == null || !lockLoaded,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 200)),
                    exit = fadeOut(tween(if (reducedMotion) 0 else 220))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_app_logo),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(84.dp)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = onboardingSeen == false || introRequested,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 240)) +
                        slideInVertically(tween(if (reducedMotion) 0 else 240)) { it / 24 },
                    exit = fadeOut(tween(if (reducedMotion) 0 else 220)) +
                        slideOutVertically(tween(if (reducedMotion) 0 else 220)) { it / 24 }
                ) {
                    OnboardingScreen(
                        onDone = {
                            introRequested = false
                            settingsViewModel.setOnboardingSeen()
                        }
                    )
                }
                // App lock: opaque topmost overlay. Drawn last in the Box
                // so it covers the library, reader, and settings alike.
                // Back is swallowed inside LockScreen itself.
                AnimatedVisibility(
                    visible = lockState.enabled && !lockState.unlocked,
                    enter = fadeIn(tween(if (reducedMotion) 0 else 200)),
                    exit = fadeOut(tween(if (reducedMotion) 0 else 240))
                ) {
                    LockScreen(
                        lockViewModel = lockViewModel,
                        driveViewModel = driveViewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun AppBackHandler(
    currentRoute: String?,
    currentTab: Int,
    editorModalVisible: Boolean,
    overlayVisible: Boolean,
    viewModel: NaatViewModel,
    onReaderBack: () -> Unit
) {
    val selectedFolder by viewModel.selectedFolder.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.showFavoritesOnly.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val canHandleAppBack = !editorModalVisible && !overlayVisible && (
        currentRoute == NaatRoutes.READER ||
            (currentRoute == NaatRoutes.HOME && currentTab == 2) ||
            (currentRoute == NaatRoutes.HOME && currentTab == 0 &&
                (searchMode || selectedFolder != null || favoritesOnly ||
                    searchQuery.isNotBlank()))
    )
    BackHandler(enabled = canHandleAppBack) {
        when {
            // Pop explicitly AND clear selection atomically. Relying on the
            // LaunchedEffect to pop after selectNaat(null) was unreliable: the
            // pop sometimes never happened, leaving currentRoute stuck at
            // READER while the list was shown, which silently blocked all
            // subsequent entry taps.
            currentRoute == NaatRoutes.READER -> onReaderBack()
            currentRoute == NaatRoutes.HOME && currentTab == 2 -> {
                viewModel.selectTab(0)
                viewModel.resetLibraryToHome()
            }
            // Search mode exits first, before folder/favorites: Back
            // leaves the search screen and restores the library as it
            // was (folder, filter, scroll), query cleared.
            searchMode -> viewModel.exitSearchMode()
            selectedFolder != null -> viewModel.selectFolder(null)
            favoritesOnly -> viewModel.setFavoritesOnly(false)
            else -> viewModel.setSearchQuery("")
        }
    }
}

