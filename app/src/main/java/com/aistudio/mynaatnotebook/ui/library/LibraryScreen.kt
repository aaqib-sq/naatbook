package com.aistudio.mynaatnotebook.ui.library

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import com.aistudio.mynaatnotebook.R
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.mynaatnotebook.audio.RecordingState
import com.aistudio.mynaatnotebook.data.NaatCategories
import com.aistudio.mynaatnotebook.ui.components.GrowMenu
import com.aistudio.mynaatnotebook.ui.components.GrowMenuItem
import com.aistudio.mynaatnotebook.ui.components.CategoryDisplay
import com.aistudio.mynaatnotebook.ui.components.flatBorder
import com.aistudio.mynaatnotebook.ui.components.searchGlassBorder
import com.aistudio.mynaatnotebook.ui.components.pressScale
import com.aistudio.mynaatnotebook.ui.components.rememberReducedMotion
import com.aistudio.mynaatnotebook.ui.components.raisedTileColor
import com.aistudio.mynaatnotebook.ui.components.usesArabicScript
import com.aistudio.mynaatnotebook.ui.theme.FontChoices
import com.aistudio.mynaatnotebook.data.NaatSummary
import com.aistudio.mynaatnotebook.ui.theme.MyApplicationTheme
import com.aistudio.mynaatnotebook.ui.theme.NastaliqFamily
import com.aistudio.mynaatnotebook.ui.theme.HighContrastRed
import com.aistudio.mynaatnotebook.ui.theme.SearchHighlightBlue
import com.aistudio.mynaatnotebook.ui.theme.secondaryTextColor
import com.aistudio.mynaatnotebook.viewmodel.NaatViewModel
import com.aistudio.mynaatnotebook.viewmodel.normalizeSearchText
import com.aistudio.mynaatnotebook.viewmodel.findFoldedMatchRange
import com.aistudio.mynaatnotebook.viewmodel.lyricsSnippet
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import com.aistudio.mynaatnotebook.util.Haptics

/** Which library body is on screen, snapshotted for the body
 *  AnimatedContent: mode 0 = home grid, 1 = results (favorites /
 *  legacy query list), 2 = inside a folder, 3 = dedicated search.
 *  The snapshot carries the folder/favorites the body was opened
 *  with, so the outgoing body keeps its own header and list during
 *  the exit slide instead of blanking when live state flips first. */
private data class LibraryBodyState(
    val mode: Int,
    val folder: String?,
    val favorites: Boolean
)

@Composable
fun LibraryScreen(
    viewModel: NaatViewModel,
    onOpenReader: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onAddEntry: () -> Unit,
    foldersWithEntries: Set<String>,
    onFoldersSeen: (Set<String>) -> Unit,
    // Raw title choice + custom families: every title surface resolves
    // per-entry from its own title's script (Audit fix M7). The old
    // global titleFontFamily (resolved with urduScript = false) fell
    // back to SansSerif for Urdu titles whenever the choice was AUTO.
    titleFontChoice: String,
    customFamilies: Map<String, FontFamily>
) {
    val context = LocalContext.current
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchMode by viewModel.searchMode.collectAsStateWithLifecycle()
    val debouncedSearchQuery by viewModel.debouncedSearchQuery.collectAsStateWithLifecycle()
    val selectedFolder by viewModel.selectedFolder.collectAsStateWithLifecycle()
    val libraryResults by viewModel.libraryResults.collectAsStateWithLifecycle()
    val recentNaats by viewModel.recentSummaries.collectAsStateWithLifecycle()
    val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.showFavoritesOnly.collectAsStateWithLifecycle()
    val searchWholeLibrary by viewModel.searchWholeLibrary.collectAsStateWithLifecycle()
    // The filter the lists on screen were asked for — folder scope follows
    // the same whole-library resolution as the ViewModel pipeline. A list
    // renders ONLY when it was fetched for exactly this filter; anything
    // else is stale and shows as blank, never as a wrong list, not even
    // for one frame (owner-caught 2026-10-28: the debounce fix only shrank
    // the stale window, it did not close it).
    val displayedFolder = if (searchWholeLibrary && debouncedSearchQuery.isNotBlank()) null else selectedFolder
    val listMatchesFilter = normalizeSearchText(debouncedSearchQuery) == libraryResults.query &&
        displayedFolder == libraryResults.folder &&
        favoritesOnly == libraryResults.favoritesOnly
    val bodyState = when {
        searchMode -> LibraryBodyState(3, null, false)
        selectedFolder != null -> LibraryBodyState(2, selectedFolder, false)
        favoritesOnly || debouncedSearchQuery.isNotBlank() ->
            LibraryBodyState(1, null, favoritesOnly)
        else -> LibraryBodyState(0, null, false)
    }
    val isDeleting by viewModel.isDeleting.collectAsStateWithLifecycle()
    // Arena E8: a deliberately parked draft waits here as a banner instead
    // of reopening the editor on every cold start.
    val keptDraftInfo by viewModel.keptDraftInfo.collectAsStateWithLifecycle()
    // Now-playing highlight: the entry whose audio is currently loaded.
    val nowPlaying by viewModel.playbackController.nowPlaying.collectAsStateWithLifecycle()
    val hasPlaybackSession by viewModel.playbackController.hasActiveSession.collectAsStateWithLifecycle()

    // Remember every folder that currently holds entries, so an emptied
    // folder can later show "deleted" copy instead of "first entry" copy.
    LaunchedEffect(categoryCounts) {
        val nonEmpty = categoryCounts.filterValues { it > 0 }.keys
        if (nonEmpty.isNotEmpty()) onFoldersSeen(nonEmpty)
    }

    // Entry pending deletion - deletions also remove attached audio, so confirm first
    var deleteCandidate by remember { mutableStateOf<NaatSummary?>(null) }

    // Speech-to-Text Voice input launcher
    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                val results = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spokenText = results?.firstOrNull() ?: ""
                viewModel.setSearchQuery(spokenText)
            }
        }
    )

    fun launchVoiceSearch() {
        viewModel.enterSearchMode()
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.library_voice_prompt))
            }
            speechRecognizerLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, context.getString(R.string.library_stt_unsupported), Toast.LENGTH_SHORT).show()
        }
    }

    // Dedicated search mode (owner order 2026-12-21): entering it focuses
    // the field and raises the keyboard; leaving it drops both. The
    // library underneath keeps its folder, filter and scroll untouched.
    // Device report same night: opening search jerked twice — the header
    // and body swapped with no animation (height snapped), and the
    // keyboard arrived on top of that swap. Now header and body
    // crossfade/slide (240ms AnimatedContent below) and focus+keyboard
    // wait until that motion has settled, so entry is one smooth move
    // and the keyboard slides up over a still screen.
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(searchMode) {
        if (searchMode) {
            delay(if (reducedMotion) 60 else 260)
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {
                // Field not placed yet; the tap that entered search mode
                // still leaves a clean, tappable search screen.
            }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header crossfades and its height animates (wordmark + entry
        // pill <-> back arrow + field) instead of snapping ~40dp in one
        // frame — half of the search-opening jerk the owner caught.
        AnimatedContent(
            targetState = searchMode,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    val direction = if (targetState) 1 else -1
                    (fadeIn(tween(240)) + slideInVertically(tween(240)) { direction * it / 6 })
                        .togetherWith(
                            fadeOut(tween(160)) +
                                slideOutVertically(tween(200)) { -direction * it / 6 }
                        )
                        .using(SizeTransform(clip = false) { _, _ -> tween(240) })
                }
            },
            label = "search_header",
            modifier = Modifier.fillMaxWidth()
        ) { inSearchMode ->
        if (!inSearchMode) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Home wordmark: the app name as the screen's top-left header
            // title, WhatsApp-style — text only (no logo image), monochrome
            // (onBackground, so white on dark / black on light), and the
            // same title typography as the Settings identity header.
            Text(
                text = "NaatBook",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("home_wordmark")
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Search entry pill: NOT a live text field. Tapping it opens
            // the dedicated search screen below (Instagram-style, owner
            // order 2026-12-21) — the old always-live field just made the
            // folders vanish under the typing and felt empty and broken.
            val searchEntryInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .pressScale(searchEntryInteraction, pressedScale = 0.985f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .searchGlassBorder(RoundedCornerShape(26.dp))
                    .clickable(
                        interactionSource = searchEntryInteraction,
                        indication = ripple()
                    ) {
                        Haptics.tapTick(context)
                        viewModel.enterSearchMode()
                    }
                    .padding(start = 16.dp, end = 4.dp)
                    .testTag("search_entry"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.library_search_cd),
                    tint = secondaryTextColor(),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.library_search_hint),
                    color = secondaryTextColor(),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 20.sp,
                        // The hint is always Urdu — always Nastaliq, and
                        // never letter-tracked (tracking breaks joining).
                        fontFamily = NastaliqFamily,
                        letterSpacing = 0.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { launchVoiceSearch() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("speech_to_text_mic")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = stringResource(R.string.library_voice_search_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Dedicated search screen header: back arrow + focused field
            // + clear + voice. Nothing else — no wordmark, no folders.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.exitSearchMode() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("search_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.library_search_back_cd),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .searchGlassBorder(RoundedCornerShape(26.dp))
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.library_search_cd),
                        tint = secondaryTextColor(),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    // BasicTextField, not OutlinedTextField: the M3 field
                    // enforces a 56.dp minimum height and clipped text in
                    // this pill; here padding/line-height are ours.
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onBackground,
                            lineHeight = 20.sp,
                            fontFamily = if (usesArabicScript(searchQuery)) {
                                NastaliqFamily
                            } else {
                                FontFamily.Default
                            },
                            letterSpacing = 0.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .wrapContentHeight(Alignment.CenterVertically)
                            .focusRequester(searchFocusRequester)
                            .testTag("global_search_input"),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.library_search_hint),
                                        color = secondaryTextColor(),
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            lineHeight = 20.sp,
                                            fontFamily = NastaliqFamily,
                                            letterSpacing = 0.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.setSearchQuery("") },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("search_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.library_clear_search),
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { launchVoiceSearch() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("speech_to_text_mic")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = stringResource(R.string.library_voice_search_cd),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            // Scope caption: search started inside a folder (or Favorites)
            // stays scoped, and the screen says so instead of silently
            // searching less than the whole library.
            val scopeText = when {
                searchWholeLibrary && debouncedSearchQuery.isNotBlank() ->
                    stringResource(R.string.library_search_whole)
                selectedFolder != null -> stringResource(
                    R.string.library_search_in_folder,
                    stringResource(CategoryDisplay.displayNameRes(selectedFolder ?: ""))
                )
                favoritesOnly -> stringResource(R.string.library_favorites_title)
                else -> null
            }
            AnimatedVisibility(
                visible = scopeText != null,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Text(
                    text = scopeText ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryTextColor(),
                    modifier = Modifier.padding(start = 56.dp, top = 8.dp)
                )
            }
          }
        }

        }

        Spacer(modifier = Modifier.height(16.dp))

        // Body motion (jerk audit 2026-12-21): keyed by the whole
        // body state, not just searchMode — folder open/back and the
        // favorites toggle used to swap bodies in a single frame
        // inside this container. Search keeps its vertical move;
        // home <-> results/folder slides horizontally in the
        // direction of travel. All scroll states live in the
        // ViewModel, so disposing the outgoing body after the
        // transition loses no scroll position.
        AnimatedContent(
            targetState = bodyState,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else if (targetState.mode == 3 || initialState.mode == 3) {
                    val direction = if (targetState.mode == 3) 1 else -1
                    (fadeIn(tween(240)) + slideInVertically(tween(240)) { direction * it / 24 })
                        .togetherWith(
                            fadeOut(tween(160)) +
                                slideOutVertically(tween(200)) { -direction * it / 24 }
                        )
                } else {
                    val direction = if (targetState.mode > initialState.mode) 1 else -1
                    (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { direction * it / 8 })
                        .togetherWith(
                            fadeOut(tween(180)) +
                                slideOutHorizontally(tween(240)) { -direction * it / 8 }
                        )
                }
            },
            label = "library_body",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { body ->
        if (body.mode == 3) {
            SearchResultsContent(
                viewModel = viewModel,
                debouncedSearchQuery = debouncedSearchQuery,
                listMatchesFilter = listMatchesFilter,
                favoritesOnly = favoritesOnly,
                selectedFolder = selectedFolder,
                searchWholeLibrary = searchWholeLibrary,
                hasPlaybackSession = hasPlaybackSession,
                nowPlayingId = nowPlaying?.naatId,
                titleFontChoice = titleFontChoice,
                customFamilies = customFamilies,
                onOpenReader = onOpenReader,
                onEdit = onEdit,
                onAddEntry = onAddEntry,
                onDeleteCandidate = { deleteCandidate = it }
            )
        } else if (body.mode == 0) {
            // Main Folder System Grid View with Recent entries
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(viewModel.libraryHomeScrollState)
            ) {
                // Parked-draft banner: the draft the user deliberately saved
                // for later stays reachable (and discardable) from Home.
                AnimatedVisibility(
                    visible = keptDraftInfo != null,
                    enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                ) {
                keptDraftInfo?.let { info ->
                    val draftLabel = info.label
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 16.dp)
                            .flatBorder(RoundedCornerShape(16.dp)),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (draftLabel != null) {
                                    stringResource(R.string.library_draft_banner, draftLabel)
                                } else {
                                    stringResource(R.string.library_draft_banner_untitled)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(onClick = { viewModel.resumeKeptDraft() }) {
                                    Text(stringResource(R.string.editor_kept_draft_continue))
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                var confirmDiscardDraft by remember { mutableStateOf(false) }
                                TextButton(onClick = { confirmDiscardDraft = true }) {
                                    Text(
                                        stringResource(R.string.common_discard),
                                        color = HighContrastRed
                                    )
                                }
                                if (confirmDiscardDraft) {
                                    AlertDialog(
                                        onDismissRequest = { confirmDiscardDraft = false },
                                        title = { Text(stringResource(R.string.library_discard_draft_title)) },
                                        text = { Text(stringResource(R.string.library_discard_draft_message)) },
                                        confirmButton = {
                                            TextButton(onClick = {
                                                confirmDiscardDraft = false
                                                viewModel.discardKeptDraft()
                                            }) {
                                                Text(
                                                    stringResource(R.string.common_discard),
                                                    color = HighContrastRed
                                                )
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { confirmDiscardDraft = false }) {
                                                Text(stringResource(R.string.common_cancel))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                }
                // Recents first (approved design): the entries a user returns
                // to most sit at the top as swipeable cards; the full lists
                // stay inside the folder cards below.
                // Owner order 2026-10-28: an empty Recents section renders
                // nothing at all — no header, no guide card. The home reflows
                // to search bar + LIBRARY FOLDERS, and the first-run guide
                // lives on the + button instead.
                AnimatedVisibility(
                    visible = recentNaats.isNotEmpty(),
                    enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                ) {
                  Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.library_recent_title),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = secondaryTextColor()
                        )
                    }
                    // Room already applies updatedAt DESC and strict LIMIT 10,
                    // so this strip stays bounded however large the library gets.
                    LazyRow(
                        state = viewModel.libraryRecentsListState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(recentNaats, key = { it.id }) { naat ->
                            RecentNaatCard(
                                naat = naat,
                                isPlaying = hasPlaybackSession && nowPlaying?.naatId == naat.id,
                                onClick = { onOpenReader(naat.id) },
                                // Per-entry title: the entry's own override wins;
                                // AUTO is script-aware on this title's script.
                                titleFontFamily = FontChoices.resolveTitle(
                                    FontChoices.effectiveTitleChoice(
                                        naat.titleFontOverride, titleFontChoice
                                    ),
                                    usesArabicScript(naat.title),
                                    customFamilies
                                )
                            )
                        }
                    }
                  }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp, bottom = 12.dp, start = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.library_folders_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = secondaryTextColor()
                    )
                    // Quick filter: show only starred/favorite entries (across all folders)
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { viewModel.toggleFavoritesOnly() },
                        label = { Text(stringResource(R.string.library_favorites_label), fontSize = 11.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        modifier = Modifier.testTag("favorites_filter_chip")
                    )
                }

                // Taxonomy is defined once in NaatCategories: content types only,
                // never media formats (the old mixed list had an "Audio Only"
                // folder; audio attachments now live inside any category).
                // Folder glyphs (Clean Minimal, owner-final 2026-10-28):
                // hand-crafted vectors (Gumbad/masjid-skyline/Zulfiqar/ode
                // scroll/voice waveform) + pen for My Kalam + the reference's
                // open book for Hamd. Others deliberately uses NO folder
                // glyph (a folder says "file manager"; this app is a notebook
                // of kalam) — the neutral MoreHoriz mark instead. All
                // painters are tinted onBackground by the card.
                val bookPainter = rememberVectorPainter(Icons.Default.MenuBook)
                val domePainter = painterResource(R.drawable.ic_cat_dome)
                val skylinePainter = painterResource(R.drawable.ic_cat_skyline)
                val zulfiqarPainter = painterResource(R.drawable.ic_cat_zulfiqar)
                val scrollPainter = painterResource(R.drawable.ic_cat_scroll)
                val wavesPainter = painterResource(R.drawable.ic_cat_waves)
                // Nazm: a written poem (one theme, connected couplets) — no new
                // custom vector needed. Like Hamd (MenuBook), My Kalam (Edit)
                // and Others (MoreHoriz), it uses a Material icon: Article, a
                // page of text. Nasheed keeps its music-waveform vector.
                val nazmPainter = rememberVectorPainter(Icons.Default.Article)
                val editPainter = rememberVectorPainter(Icons.Default.Edit)
                val moreHorizPainter = rememberVectorPainter(Icons.Default.MoreHoriz)
                // Audit 05 L3: the icon map is stable — don't rebuild
                // it on every recomposition of the home list.
                val folderIcons: Map<String, Painter> = remember {
                    mapOf(
                    NaatCategories.NAAT to domePainter,
                    NaatCategories.HAMD to bookPainter,
                    NaatCategories.MANQABAT to zulfiqarPainter,
                    NaatCategories.SALAM to skylinePainter,
                    NaatCategories.QASIDA to scrollPainter,
                    NaatCategories.NASHEED to wavesPainter,
                    NaatCategories.NAZM to nazmPainter,
                    NaatCategories.MY_KALAM to editPainter,
                    NaatCategories.OTHERS to moreHorizPainter
                    )
                }

                // Grid layout (using nested Rows to avoid nested scrolling parent errors)
                val folderRows = NaatCategories.ALL.chunked(2)
                folderRows.forEachIndexed { rowIndex, rowFolders ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowFolders.forEachIndexed { index, folder ->
                            FolderSleekCard(
                                folder = folder,
                                iconPainter = folderIcons[folder] ?: moreHorizPainter,
                                count = categoryCounts[folder] ?: 0,
                                onClick = { viewModel.selectFolder(folder) },
                                modifier = Modifier.weight(1f)
                            )
                            if (index < rowFolders.lastIndex) {
                                Spacer(modifier = Modifier.width(9.dp))
                            }
                        }
                        // Keep the grid rectangular if the taxonomy ever gains an odd count
                        if (rowFolders.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    if (rowIndex < folderRows.lastIndex) {
                        Spacer(modifier = Modifier.height(15.dp))
                    }
                }

                // Content spacing buffer
                Spacer(modifier = Modifier.height(80.dp))
            }
        } else if (body.mode == 1) {
            // Results list: global search across folders, and/or the
            // favorites filter. Favorites get the same header as a
            // folder: a back button plus the name in big bold type —
            // never a tappable label that acts as the way back.
            // This branch MUST be one Column: as bare siblings inside
            // AnimatedContent they stacked in its Box, which put the
            // Favorites header under the entry cards (owner screenshot
            // 2026-12-21).
            Column(modifier = Modifier.fillMaxSize()) {
                if (body.favorites) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.setFavoritesOnly(false) },
                            modifier = Modifier.testTag("back_from_favorites")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.library_back_cd),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val favoritesTitle =
                            stringResource(R.string.library_favorites_title)
                        Text(
                            text = favoritesTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (usesArabicScript(favoritesTitle)) {
                                FontWeight.Normal
                            } else {
                                FontWeight.Bold
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (debouncedSearchQuery.isNotBlank()) {
                    Text(
                        // The query is user-typed text and can be Urdu — it is
                        // shown as typed, never uppercased or letter-tracked.
                        text = if (body.favorites) {
                            stringResource(
                                R.string.library_favorites_query_title,
                                debouncedSearchQuery.trim()
                            )
                        } else {
                            stringResource(
                                R.string.library_results_title,
                                debouncedSearchQuery.trim()
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                    )
                }
                // Audit L7: the results say how many they are, not just
                // what was typed.
                if (debouncedSearchQuery.isNotBlank() && listMatchesFilter && libraryResults.summaries.isNotEmpty()) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.library_results_count,
                            libraryResults.summaries.size,
                            libraryResults.summaries.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                }
                // Match against this body's snapshot, not live state:
                // during the exit slide live favorites is already off,
                // and the outgoing list must not blank mid-motion. A
                // stale list still never renders on entry.
                val resultsMatch = libraryResults.folder == null &&
                    libraryResults.favoritesOnly == body.favorites &&
                    (debouncedSearchQuery.isBlank() ||
                        normalizeSearchText(debouncedSearchQuery) == libraryResults.query)
                AnimatedContent(
                    targetState = when {
                        !resultsMatch -> 0
                        libraryResults.summaries.isEmpty() -> 1
                        else -> 2
                    },
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    },
                    label = "results_state",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { resultsState ->
                if (resultsState == 0) {
                    Spacer(modifier = Modifier.fillMaxSize())
                } else if (resultsState == 1) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateGuide(
                            titleText = stringResource(R.string.empty_guide_title),
                            bodyText = if (body.favorites && debouncedSearchQuery.isBlank()) {
                                stringResource(R.string.library_empty_favorites)
                            } else {
                                stringResource(R.string.library_empty_search)
                            },
                            // Audit #7: an empty result caused by a search
                            // query used to be a dead end — offer clearing it.
                            buttonText = if (debouncedSearchQuery.isNotBlank()) {
                                stringResource(R.string.library_clear_search)
                            } else null,
                            onAddEntry = onAddEntry,
                            onButtonClick = if (debouncedSearchQuery.isNotBlank()) {
                                { viewModel.setSearchQuery("") }
                            } else null
                        )
                    }
                } else {
                    LazyColumn(
                        state = viewModel.librarySearchListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(libraryResults.summaries, key = { it.id }) { naat ->
                        NaatRowItem(
                            naat = naat,
                            isPlaying = hasPlaybackSession && nowPlaying?.naatId == naat.id,
                            onItemClick = { onOpenReader(naat.id) },
                            onDeleteClick = { deleteCandidate = naat },
                            onFavoriteClick = { viewModel.toggleFavorite(naat.id) },
                            onEditClick = { onEdit(naat.id) },
                            titleFontChoice = titleFontChoice,
                            customFamilies = customFamilies,
                            searchQuery = debouncedSearchQuery,
                            modifier = Modifier.animateItem()
                        )
                        }
                    }
                }
                }
            }
        } else {
            // Inside Folder List-View
            Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.selectFolder(null) },
                    modifier = Modifier.testTag("back_to_folders")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.library_back_cd),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    // Audit T1: the folder heading follows the app language,
                    // like the folder cards on Home already do.
                    text = stringResource(CategoryDisplay.displayNameRes(body.folder ?: "")),
                    style = MaterialTheme.typography.titleLarge,
                    // Audit fix M7: synthetic Bold muddies Arabic-script
                    // joins; the heading is Bold only for Latin names.
                    fontWeight = if (usesArabicScript(
                        stringResource(CategoryDisplay.displayNameRes(body.folder ?: ""))
                    )) {
                        FontWeight.Normal
                    } else {
                        FontWeight.Bold
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            // Show when search is active inside a folder, so the user knows
            // the results are scoped and not global. Audit S1: once the
            // whole-library escape is active the caption says so instead.
            if (debouncedSearchQuery.isNotBlank()) {
                Text(
                    text = if (searchWholeLibrary) {
                        stringResource(R.string.library_search_whole)
                    } else {
                        stringResource(
                            R.string.library_search_in_folder,
                            stringResource(CategoryDisplay.displayNameRes(body.folder ?: ""))
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryTextColor(),
                    modifier = Modifier.padding(start = 48.dp, bottom = 8.dp)
                )
                // Audit L7: the results say how many they are.
                if (listMatchesFilter && libraryResults.summaries.isNotEmpty()) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.library_results_count,
                            libraryResults.summaries.size,
                            libraryResults.summaries.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(start = 48.dp, bottom = 8.dp)
                    )
                }
            }

            // Audit #8: the favorites filter used to stay silently active
            // inside folders (its chip only exists on Home). Show a removable
            // indicator here so a partial list is never a mystery.
            AnimatedVisibility(
                visible = favoritesOnly,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Row(
                    modifier = Modifier
                        .padding(start = 48.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { viewModel.setFavoritesOnly(false) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                        .testTag("folder_favorites_chip"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = HighContrastRed,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.library_favorites_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.library_favorites_filter_off_cd),
                        tint = secondaryTextColor(),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Snapshot match (see results branch): the outgoing
            // folder keeps its list through the exit slide; a stale
            // list still never renders on entry. Blank/empty/list
            // crossfade instead of cutting.
            val folderMatch = libraryResults.folder == body.folder &&
                libraryResults.favoritesOnly == favoritesOnly &&
                (debouncedSearchQuery.isBlank() ||
                    normalizeSearchText(debouncedSearchQuery) == libraryResults.query)
            AnimatedContent(
                targetState = when {
                    !folderMatch -> 0
                    libraryResults.summaries.isEmpty() -> 1
                    else -> 2
                },
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                },
                label = "folder_state",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { folderState ->
            if (folderState == 0) {
                Box(modifier = Modifier.fillMaxSize()) {}
            } else if (folderState == 1) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Copy depends on the folder's history: a folder that once
                    // held entries gets "deleted" copy; a brand-new folder
                    // gets the first-entry copy.
                    val folderHadEntries = body.folder != null && body.folder in foldersWithEntries &&
                        debouncedSearchQuery.isBlank()
                    if (debouncedSearchQuery.isNotBlank()) {
                        // Audit #7: the emptiness is caused by the search
                        // filter, not by an empty folder — the honest action
                        // is clearing the search (an entry added here would
                        // stay invisible under the stale query).
                        EmptyStateGuide(
                            titleText = stringResource(R.string.empty_guide_title),
                            bodyText = stringResource(R.string.library_empty_search),
                            buttonText = stringResource(R.string.library_clear_search),
                            onAddEntry = onAddEntry,
                            onButtonClick = { viewModel.setSearchQuery("") },
                            // Audit S1: the match may live in another folder —
                            // offer the escape right where the dead end is.
                            secondaryButtonText = if (!searchWholeLibrary) {
                                stringResource(R.string.library_search_whole_action)
                            } else {
                                null
                            },
                            onSecondaryButtonClick = { viewModel.setSearchWholeLibrary(true) }
                        )
                    } else {
                        EmptyStateGuide(
                            titleText = stringResource(
                                if (folderHadEntries) R.string.library_empty_folder_deleted_title
                                else R.string.empty_guide_title
                            ),
                            bodyText = stringResource(
                                if (folderHadEntries) R.string.library_empty_folder_deleted_body
                                else R.string.library_empty_folder
                            ),
                            buttonText = stringResource(
                                if (folderHadEntries) R.string.empty_guide_add_new
                                else R.string.empty_guide_add
                            ),
                            onAddEntry = onAddEntry
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = viewModel.libraryFolderListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(libraryResults.summaries, key = { it.id }) { naat ->
                        NaatRowItem(
                            naat = naat,
                            isPlaying = hasPlaybackSession && nowPlaying?.naatId == naat.id,
                            onItemClick = { onOpenReader(naat.id) },
                            onDeleteClick = { deleteCandidate = naat },
                            onFavoriteClick = { viewModel.toggleFavorite(naat.id) },
                            onEditClick = { onEdit(naat.id) },
                            titleFontChoice = titleFontChoice,
                            customFamilies = customFamilies,
                            searchQuery = debouncedSearchQuery,
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
            }
            }
        }
        }
    }

    // Delete confirmation — deletions also remove attached audio files permanently.
    deleteCandidate?.let { candidate ->
        AlertDialog(
            onDismissRequest = { if (!isDeleting) deleteCandidate = null },
            title = { Text(stringResource(R.string.library_delete_title)) },
            text = {
                // Long titles are capped: the title is printed as-is,
                // so a multi-line title once filled this whole dialog.
                Text(
                    stringResource(
                        R.string.library_delete_message,
                        candidate.title,
                        if (candidate.audioType != "none" || candidate.secondaryAudioType != "none")
                            stringResource(R.string.library_delete_with_audio)
                        else "."
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        Haptics.deleteConfirm(context)
                        viewModel.deleteNaat(candidate.id) { deleteCandidate = null }
                    },
                    enabled = !isDeleting,
                    modifier = Modifier.testTag("confirm_delete_btn")
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.library_deleting))
                    } else {
                        Text(stringResource(R.string.common_delete), color = HighContrastRed)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }, enabled = !isDeleting) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

// --- Folder card (home grid) ---
/**
 * Clean Minimal folder card (owner-final 2026-10-28, from the ChatGPT
 * reference image): a quiet matte card — bold name + tracked count on
 * the LEFT, one small monochrome icon in a soft disc on the RIGHT, and
 * a small chevron at the bottom-right. No ghost, no split, no divider,
 * no bleed: the vector never fights the text, so the card reads the
 * same in dark and light themes.
 *
 * Proportions are measured from the reference (1024px wide): card
 * 466x294px (ratio 1.585), 26px gutter, 43px row gap, ~48dp icon disc,
 * ~34dp icon, ~14dp chevron. The card keeps its ratio on any screen
 * width via aspectRatio; the grid gaps are the reference's 9dp/15dp
 * equivalents. Corner radius 12dp is approximated from the reference
 * corner arc.
 *
 * Owner exception: the Others folder does NOT use a folder glyph —
 * a folder says "file manager" and this app is a notebook of kalam,
 * so Others uses the neutral MoreHoriz mark (see the icon map above).
 * Theme from app background luminance (app theme, not system).
 */
@Composable
fun FolderSleekCard(
    folder: String,
    iconPainter: Painter,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Card base is the app's own neutral surface (same as the recent cards):
    // the old 0xFF1A1A1E was blue-tinted (26,26,30) and read as a cool cast
    // next to the neutral black bar and neutral recent cards (owner-caught
    // 2026-10-28). surfaceVariant is neutral in both themes.
    val cardBg = MaterialTheme.colorScheme.surfaceVariant
    // Hoisted for the icon gradient below: drawWithCache is not a
    // @Composable scope, so no MaterialTheme read may live inside it.
    val iconTop = MaterialTheme.colorScheme.onBackground
    val cardShape = RoundedCornerShape(16.dp)
    val folderContext = LocalContext.current
    val folderInteraction = remember { MutableInteractionSource() }
    val folderName = stringResource(CategoryDisplay.displayNameRes(folder))
    // Reference count style: plural counts are tracked capitals
    // ("15 ENTRIES"); the singular stays title-case ("1 Entry").
    // uppercase() is a no-op on Urdu script, so this is safe in both
    // locales; the count itself still comes from plurals, never hardcoded.
    val countText = pluralStringResource(
        R.plurals.library_folder_entries,
        count,
        count
    )
    val displayCount = if (count == 1) countText else countText.uppercase()

    Card(
        modifier = modifier
            .aspectRatio(1.585f)
            .clip(cardShape)
            .flatBorder(cardShape)
            .pressScale(folderInteraction)
            .clickable(
                interactionSource = folderInteraction,
                indication = ripple()
            ) {
                Haptics.tapTick(folderContext)
                onClick()
            }
            .testTag("folder_card_${folder.replace(" ", "_")}"),
        colors = CardDefaults.cardColors(
            containerColor = cardBg
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = cardShape
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(cardShape)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 8.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = folderName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp
                        ),
                        // Audit fix M7: synthetic Bold muddies Arabic-script
                        // joins; the folder name is Bold only for Latin names.
                        fontWeight = if (usesArabicScript(folderName)) {
                            FontWeight.Normal
                        } else {
                            FontWeight.Bold
                        },
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = displayCount,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.0.sp,
                            color = secondaryTextColor()
                        )
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // Icon disc + gradient icon (reference, measured
                // 2026-10-28): the icon spans ~51% of the card height
                // (ours was ~32%), and it carries a vertical gradient —
                // bright at the top, dissolving into the card toward the
                // bottom — so the name stays the hero and the icon sits
                // behind it (reference text ~96% white, icon mean ~61%).
                // SrcIn replaces the icon's color with the gradient inside
                // the icon's own alpha mask: shape and disc untouched.
                // The old flat 85% tint read as equal to the text; the
                // gradient + bigger size restore the reference hierarchy.
                // CORRECTION 2026-10-28: SrcIn WITHOUT an offscreen layer
                // composites against the whole opaque card beneath, so
                // every icon rendered as a solid gradient rectangle on
                // device. The graphicsLayer below isolates the glyph, so
                // the gradient fills the glyph alone. Disc 60dp (not 64dp)
                // plus tighter row padding: at 64dp the names truncated
                // ("Manqa...", "My Kal...") on a phone-width card.
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        // Raised disc, not a sunk alpha wash (audit:
                        // inverted depth made the icon tile look recessed).
                        .background(raisedTileColor())
                        .flatBorder(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = iconTop,
                        modifier = Modifier
                            .size(54.dp)
                            // Offscreen layer is MANDATORY for SrcIn (see
                            // the correction note above): without it the
                            // gradient rectangle covers the whole box.
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithCache {
                                val gradient = Brush.verticalGradient(
                                    colors = listOf(
                                        iconTop,
                                        cardBg
                                    ),
                                    startY = 0f,
                                    endY = size.height
                                )
                                onDrawWithContent {
                                    drawContent()
                                    drawRect(brush = gradient, blendMode = BlendMode.SrcIn)
                                }
                            }
                    )
                }
            }
            // Navigation chevron, bottom-right, as in the reference.
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.40f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 8.dp)
                    .size(14.dp)
            )
        }
    }
}

// --- Recent entry card (home strip) ---
/**
 * Compact card for the Recents strip at the top of the home screen. A tap
 * opens the reader; favorite/edit/delete stay in the folder lists, where
 * the full rows live. Plain solid fill with a flat outline, like the
 * folder cards: the old glass sheen gradient was removed at the owner's
 * order (2026-12-21, glass only on the search bar). Playing state keeps
 * the solid white border.
 *
 * The title is the hero (big, bold, centered): the card's job is to let the
 * user spot the naat and tap it. The poet line was removed by user order.
 */
@Composable
fun RecentNaatCard(
    naat: NaatSummary,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleFontFamily: FontFamily = FontFamily.SansSerif
) {
    val cardBorder = if (isPlaying) MaterialTheme.colorScheme.onBackground
                     else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
    // Sheen effect restored exactly as on main (owner order 2026-12-21):
    // light catching the top of the card, fading downward.
    // onBackground-based alphas keep it monochrome in both themes, and
    // it still reads on the dark-grey experiment ground (near-black
    // card, white 13% -> 3% wash), so no value adjustment was needed.
    val glassBrush = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.13f),
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.03f)
        )
    )
    val recentContext = LocalContext.current
    val recentInteraction = remember { MutableInteractionSource() }
    Card(
        modifier = modifier
            .width(210.dp)
            .height(124.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (isPlaying) {
                    Modifier.border(1.5.dp, cardBorder, RoundedCornerShape(16.dp))
                } else {
                    Modifier.flatBorder(RoundedCornerShape(16.dp))
                }
            )
            .pressScale(recentInteraction)
            .clickable(
                interactionSource = recentInteraction,
                indication = ripple()
            ) {
                Haptics.tapTick(recentContext)
                onClick()
            }
            .testTag("recent_card_${naat.id}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(glassBrush)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val audioTypes = setOf(naat.audioType, naat.secondaryAudioType)
                Icon(
                    imageVector = if ("recorded" in audioTypes) Icons.Default.Mic else Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = secondaryTextColor(),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                val categoryName = stringResource(CategoryDisplay.displayNameRes(naat.category))
                Text(
                    // Category names localize into Urdu — shown as-is, never
                    // uppercased or letter-tracked (both break Arabic joining).
                    text = categoryName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        // Audit 06 L4: synthetic Bold muddies Arabic-script
                        // joins; the chip is Bold only for Latin names.
                        fontWeight = if (usesArabicScript(categoryName)) {
                            FontWeight.Normal
                        } else {
                            FontWeight.Bold
                        }
                    ),
                    color = secondaryTextColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isPlaying) {
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.testTag("now_playing_indicator_${naat.id}")
                    ) {
                        listOf(6.dp, 10.dp, 5.dp).forEach { barHeight ->
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barHeight)
                                    .background(
                                        MaterialTheme.colorScheme.onBackground,
                                        RoundedCornerShape(1.dp)
                                    )
                            )
                        }
                    }
                }
            }
            // The recognition block: centered in the remaining space so the
            // card stays composed whether the title runs one line or two and
            // whether or not there is a lyrics preview below it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = naat.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                    // Audit fix M7: synthetic Bold muddies Nastaliq joins;
                    // the card title is Bold only for Latin titles.
                    fontWeight = if (usesArabicScript(naat.title)) {
                        FontWeight.Normal
                    } else {
                        FontWeight.Bold
                    },
                    fontFamily = titleFontFamily,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    // Never letter-space the title: it breaks Nastaliq joining.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                remember(naat.id, naat.lyrics) { firstLyricsLine(naat.lyrics) }?.let { preview ->
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * First displayable line of the lyrics for the recent-card preview.
 * Returns null when there is nothing worth showing (null, blank, or
 * whitespace-only lyrics). CRLF input is handled by trimming each line.
 */
internal fun firstLyricsLine(lyrics: String?): String? =
    lyrics?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotEmpty() }

// --- Row Item representation inside a folder list ---
/**
 * Guided empty state (approved preview): circular icon badge, a title, the
 * explanatory body text, and — where adding makes sense — a filled
 * "add first entry" button plus an import hint. Monochrome, matching the
 * app's identity.
 */
@Composable
private fun EmptyStateGuide(
    titleText: String,
    bodyText: String,
    buttonText: String?,
    onAddEntry: () -> Unit,
    modifier: Modifier = Modifier,
    onButtonClick: (() -> Unit)? = null,
    secondaryButtonText: String? = null,
    onSecondaryButtonClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .background(raisedTileColor(), CircleShape)
                .flatBorder(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.LibraryMusic,
                contentDescription = null,
                tint = secondaryTextColor(),
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = bodyText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = secondaryTextColor()
        )
        if (buttonText != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onButtonClick ?: onAddEntry,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.onBackground,
                    contentColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.testTag("empty_add_first_btn")
            ) {
                Text(
                    text = if (onButtonClick == null) "+ " + buttonText else buttonText,
                    fontWeight = FontWeight.Bold
                )
            }
            if (secondaryButtonText != null && onSecondaryButtonClick != null) {
                TextButton(onClick = onSecondaryButtonClick) {
                    Text(secondaryButtonText)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.empty_guide_import_hint),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor()
            )
        }
    }
}

/**
 * Builds the text with only [range] drawn in [highlightColor]; a null
 * range returns the plain text. Used for the search highlight: only the
 * exact searched span is coloured, never the whole title or line.
 */
private fun highlightedText(
    text: String,
    range: IntRange?,
    highlightColor: Color
): AnnotatedString {
    if (range == null) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, range.first))
        withStyle(SpanStyle(color = highlightColor)) {
            append(text.substring(range.first, range.last + 1))
        }
        if (range.last + 1 < text.length) {
            append(text.substring(range.last + 1))
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun NaatRowItem(
    naat: NaatSummary,
    isPlaying: Boolean = false,
    onItemClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onEditClick: () -> Unit,
    // Audit fix M7: the row resolves its title font from this title's
    // script (like the recents strip already did) — the old global
    // family, resolved with urduScript = false, fell back to SansSerif
    // for Urdu titles whenever the choice was AUTO.
    titleFontChoice: String,
    customFamilies: Map<String, FontFamily>,
    // Active search query (debounced). Blank outside search: the row
    // renders exactly as before. While searching, the exact searched
    // span is highlighted in SearchHighlightBlue, and a lyrics-only
    // match shows its matching lyrics line as the second line.
    searchQuery: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rowTitleFamily = FontChoices.resolveTitle(
        FontChoices.effectiveTitleChoice(naat.titleFontOverride, titleFontChoice),
        usesArabicScript(naat.title),
        customFamilies
    )
    val cardBg = MaterialTheme.colorScheme.surfaceVariant
    // Playing entry: white (onBackground) border in the app's monochrome
    // identity — no accent colors, per the approved preview.
    val cardBorder = if (isPlaying) MaterialTheme.colorScheme.onBackground
                     else MaterialTheme.colorScheme.outline
    // Search highlight + lyrics snippet (owner order 2026-11-12).
    // Title match: only the exact searched span is coloured
    // SearchHighlightBlue (#0074FF). Lyrics-only match: the second line
    // shows the matching lyrics line (same small size as the poet)
    // instead of the poet, with the searched word highlighted. The
    // card stays two lines either way.
    val titleRange = remember(searchQuery, naat.title) {
        if (searchQuery.isNotBlank()) findFoldedMatchRange(naat.title, searchQuery) else null
    }
    val titleText = remember(searchQuery, naat.title, titleRange) {
        highlightedText(naat.title, titleRange, SearchHighlightBlue)
    }
    val lyricsSnippetText = remember(searchQuery, naat.lyrics, titleRange) {
        if (searchQuery.isNotBlank() && titleRange == null) {
            naat.lyrics?.let { lyricsSnippet(it, searchQuery) }
        } else null
    }
    // Entry actions live behind one very small overflow menu (owner order
    // 2026-10-27): the pencil/heart/trash buttons are gone from the card.
    // Long-press on the card opens the same menu.
    var menuOpen by remember { mutableStateOf(false) }

    val rowInteraction = remember { MutableInteractionSource() }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (isPlaying) {
                    Modifier.border(1.5.dp, cardBorder, RoundedCornerShape(16.dp))
                } else {
                    Modifier.flatBorder(RoundedCornerShape(16.dp))
                }
            )
            .pressScale(rowInteraction, pressedScale = 0.985f)
            .combinedClickable(
                interactionSource = rowInteraction,
                indication = ripple(),
                onClick = {
                    Haptics.tapTick(context)
                    onItemClick()
                },
                onLongClick = { Haptics.longPress(context); menuOpen = true }
            )
            .testTag("naat_row_item_${naat.id}"),
        colors = CardDefaults.cardColors(
            containerColor = cardBg
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        // Audit fix M7: synthetic SemiBold muddies
                        // Nastaliq joins; Bold-family weights apply only
                        // to Latin titles.
                        fontWeight = if (usesArabicScript(naat.title)) {
                            FontWeight.Normal
                        } else {
                            FontWeight.SemiBold
                        },
                        fontFamily = rowTitleFamily,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPlaying) {
                        Spacer(modifier = Modifier.width(8.dp))
                        // Equalizer bars (static trio) + "Playing" label
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.testTag("now_playing_indicator_${naat.id}")
                        ) {
                            listOf(6.dp, 10.dp, 5.dp).forEach { barHeight ->
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(barHeight)
                                        .background(
                                            MaterialTheme.colorScheme.onBackground,
                                            RoundedCornerShape(1.dp)
                                        )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.library_now_playing),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                if (lyricsSnippetText != null) {
                    Text(
                        text = highlightedText(
                            lyricsSnippetText.first,
                            lyricsSnippetText.second,
                            SearchHighlightBlue
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else if (!naat.poet.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.library_by_poet, naat.poet),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // Independent voice-note and linked-file indicators.
                val audioTypes = setOf(naat.audioType, naat.secondaryAudioType)
                if ("recorded" in audioTypes) {
                    Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.library_recorded_cd),
                        tint = secondaryTextColor(), modifier = Modifier.padding(end = 4.dp).size(20.dp))
                }
                if ("local_file" in audioTypes) {
                    Icon(Icons.Default.MusicNote, contentDescription = stringResource(R.string.library_linked_cd),
                        tint = secondaryTextColor(), modifier = Modifier.padding(end = 4.dp).size(20.dp))
                }

                // One very small overflow menu: tap the dots, or
                // long-press the card — both open Edit / Favorite / Delete.
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_row_menu_cd),
                            tint = secondaryTextColor(),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    GrowMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {
                        GrowMenuItem(
                            index = 0,
                            text = { Text(stringResource(R.string.common_edit_entry)) },
                            leadingIcon = {
                                Icon(Icons.Default.Edit, contentDescription = null)
                            },
                            onClick = { menuOpen = false; onEditClick() }
                        )
                        GrowMenuItem(
                            index = 1,
                            text = { Text(stringResource(R.string.library_favorite_toggle_cd)) },
                            leadingIcon = {
                                Icon(
                                    if (naat.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (naat.isFavorite) HighContrastRed else MaterialTheme.colorScheme.onBackground
                                )
                            },
                            onClick = { menuOpen = false; Haptics.favoriteTick(context); onFavoriteClick() }
                        )
                        // Delete sits apart, red below a divider — the
                        // reference menu's anatomy, and the one
                        // destructive row never blends with the rest.
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                        GrowMenuItem(
                            index = 2,
                            text = {
                                Text(
                                    stringResource(R.string.library_delete_cd),
                                    color = HighContrastRed
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = HighContrastRed
                                )
                            },
                            onClick = { menuOpen = false; onDeleteClick() }
                        )
                    }
                }
            }
        }
    }
}

// --- Tab B: Add New Modal Window (Full Screen Overlay) ---

/**
 * Body of the dedicated search screen. Three calm states only:
 * nothing typed yet (a hint, no clutter), results (animated in, with
 * the count), and no matches (clear-search, plus the whole-library
 * escape when the search is folder-scoped). All filtering, debounce,
 * ranking and highlighting stay in the ViewModel pipeline — this is
 * presentation only.
 */
@Composable
private fun SearchResultsContent(
    viewModel: NaatViewModel,
    debouncedSearchQuery: String,
    listMatchesFilter: Boolean,
    favoritesOnly: Boolean,
    selectedFolder: String?,
    searchWholeLibrary: Boolean,
    hasPlaybackSession: Boolean,
    nowPlayingId: Int?,
    titleFontChoice: String,
    customFamilies: Map<String, FontFamily>,
    onOpenReader: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onAddEntry: () -> Unit,
    onDeleteCandidate: (NaatSummary) -> Unit
) {
    val libraryResults by viewModel.libraryResults.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = when {
            debouncedSearchQuery.isBlank() -> 0
            !listMatchesFilter -> 1
            libraryResults.summaries.isEmpty() -> 2
            else -> 3
        },
        transitionSpec = {
            (fadeIn(animationSpec = tween(220)) +
                slideInVertically(animationSpec = tween(220)) { it / 24 })
                .togetherWith(fadeOut(animationSpec = tween(160)))
        },
        label = "search_state",
        modifier = Modifier.fillMaxSize()
    ) { state ->
        when (state) {
            0 -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .background(raisedTileColor(), CircleShape)
                            .flatBorder(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = secondaryTextColor(),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.library_search_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.library_search_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryTextColor(),
                        textAlign = TextAlign.Center
                    )
                }
            }
            1 -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onBackground,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp)
                )
            }
            2 -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateGuide(
                    titleText = stringResource(R.string.empty_guide_title),
                    bodyText = stringResource(R.string.library_empty_search),
                    buttonText = stringResource(R.string.library_clear_search),
                    onAddEntry = onAddEntry,
                    onButtonClick = { viewModel.setSearchQuery("") },
                    secondaryButtonText = if (selectedFolder != null && !searchWholeLibrary) {
                        stringResource(R.string.library_search_whole_action)
                    } else {
                        null
                    },
                    onSecondaryButtonClick = { viewModel.setSearchWholeLibrary(true) }
                )
            }
            else -> Column(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = pluralStringResource(
                        R.plurals.library_results_count,
                        libraryResults.summaries.size,
                        libraryResults.summaries.size
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = secondaryTextColor(),
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                LazyColumn(
                    state = viewModel.librarySearchListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(libraryResults.summaries, key = { it.id }) { naat ->
                        NaatRowItem(
                            naat = naat,
                            isPlaying = hasPlaybackSession && nowPlayingId == naat.id,
                            onItemClick = { onOpenReader(naat.id) },
                            onDeleteClick = { onDeleteCandidate(naat) },
                            onFavoriteClick = { viewModel.toggleFavorite(naat.id) },
                            onEditClick = { onEdit(naat.id) },
                            titleFontChoice = titleFontChoice,
                            customFamilies = customFamilies,
                            searchQuery = debouncedSearchQuery,
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}
