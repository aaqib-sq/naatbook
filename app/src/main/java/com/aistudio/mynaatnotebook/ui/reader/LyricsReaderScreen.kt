package com.aistudio.mynaatnotebook.ui.reader

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import com.aistudio.mynaatnotebook.ui.components.GrowMenu
import com.aistudio.mynaatnotebook.ui.components.GrowMenuItem
import com.aistudio.mynaatnotebook.ui.components.flatBorder
import com.aistudio.mynaatnotebook.ui.components.rememberReducedMotion
import androidx.compose.material3.Surface
import com.aistudio.mynaatnotebook.ui.components.EffectSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import com.aistudio.mynaatnotebook.viewmodel.clampedRestoreOffset
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.data.NaatEntity
import com.aistudio.mynaatnotebook.ui.components.floatingChrome
import com.aistudio.mynaatnotebook.ui.components.formatTime
import com.aistudio.mynaatnotebook.ui.components.usesArabicScript
import com.aistudio.mynaatnotebook.ui.theme.secondaryTextColor
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import com.aistudio.mynaatnotebook.ui.theme.destructiveTextColor
import com.aistudio.mynaatnotebook.ui.theme.FontChoices
import com.aistudio.mynaatnotebook.viewmodel.NaatViewModel
import com.aistudio.mynaatnotebook.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import com.aistudio.mynaatnotebook.util.Haptics

private val ReaderBottomBreathingRoom = 24.dp

@Composable
fun LyricsReaderScreen(
    naat: NaatEntity,
    viewModel: NaatViewModel,
    settingsViewModel: SettingsViewModel,
    onClose: () -> Unit,
    onEdit: (NaatEntity) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()

    // Audit TOP 2: reader scroll memory — reopen where the user stopped.
    // Saved when the reader closes (one write, not per-pixel); restored after
    // the first layout pass, clamped so a shortened entry never overshoots.
    DisposableEffect(naat.id) {
        onDispose {
            settingsViewModel.saveReaderScrollOffset(naat.id, scrollState.value)
        }
    }
    // Restore must ALWAYS settle at this entry's own offset (0 = top):
    // skipping the scroll when nothing was saved used to leave an in-place
    // entry switch (same reader instance, new naat) sitting at the previous
    // entry's leftover position, mid-text (reader audit H1).
    var restoreSettled by remember(naat.id) { mutableStateOf(false) }
    LaunchedEffect(naat.id) {
        // The finally matters: if the saved-offset read ever fails, the
        // lyrics must still appear (at the top) instead of staying hidden
        // behind the first-paint gate below.
        try {
            val saved = settingsViewModel.getReaderScrollOffset(naat.id)
            withFrameNanos { }
            val target = clampedRestoreOffset(saved, scrollState.maxValue)
            if (scrollState.value != target) scrollState.scrollTo(target)
        } finally {
            restoreSettled = true
        }
    }
    // The dispose-save above loses the position when the process dies
    // mid-reading (reader audit M1): also save while reading — collectLatest
    // restarts the delay on every change, so a write lands about a second
    // after scrolling pauses, never per pixel. The restore gate keeps a
    // stale pre-restore position from being written under this entry's id.
    LaunchedEffect(naat.id) {
        snapshotFlow { scrollState.value }.collectLatest { offset ->
            delay(1_000)
            if (restoreSettled) {
                settingsViewModel.saveReaderScrollOffset(naat.id, offset)
            }
        }
    }

    // Keep the screen on while reciting — the reader must never dim mid-performance.
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // The full-screen state is intentionally local to this reader entry. It survives
    // a rotation but never leaks into a different entry.
    var immersive by rememberSaveable(naat.id) { mutableStateOf(false) }
    var immersiveChromeVisible by rememberSaveable(naat.id) { mutableStateOf(false) }
    var showImmersiveHint by rememberSaveable(naat.id) { mutableStateOf(false) }
    // Audit 03 L11: the hint teaches once per entry, not on every hide.
    var immersiveHintShown by rememberSaveable(naat.id) { mutableStateOf(false) }
    var topChromeHeightPx by remember { mutableIntStateOf(0) }
    var hasMeasuredTopChrome by remember { mutableStateOf(false) }
    var bottomChromeHeightPx by remember { mutableIntStateOf(0) }
    var hasMeasuredBottomChrome by remember { mutableStateOf(false) }

    // Auto-scroll engine configuration. Keyed per entry like the immersive
    // state above: an unkeyed rememberSaveable leaked "auto-scroll ON at
    // A's speed" into the next entry on an in-place switch (reader audit H2).
    var autoScrollActive by rememberSaveable(naat.id) { mutableStateOf(false) }
    // Audit 03 L12: while a finger is on the lyrics, the auto-scroll
    // engine must not fight the reader's own drag.
    var viewportPressed by remember { mutableStateOf(false) }
    var scrollSpeed by rememberSaveable(naat.id) { mutableFloatStateOf(1f) }

    // Sizing controls.
    val defaultFontSize by settingsViewModel.globalFontSize.collectAsStateWithLifecycle()
    // Audit R1: the Aa size is remembered per entry (same pattern as the
    // reader scroll memory) — the Settings default only seeds entries the
    // user has never sized.
    val savedEntryFontSize by settingsViewModel.readerFontSize(naat.id)
        .collectAsStateWithLifecycle(initialValue = null)
    var localFontSize by remember(naat.id) { mutableStateOf<Float?>(null) }
    val effectiveFontSize = localFontSize ?: savedEntryFontSize ?: defaultFontSize

    // Font choices (Settings → Typography): reader lyrics + header title.
    val readerFontChoice by settingsViewModel.readerFont.collectAsStateWithLifecycle()
    /** Per-entry override wins; null follows the global Settings reader font. */
    val effectiveReaderChoice = FontChoices.effectiveReaderChoice(naat.readerFontOverride, readerFontChoice)
    val titleFontChoice by settingsViewModel.titleFont.collectAsStateWithLifecycle()
    val customFamilies by settingsViewModel.customFamilies.collectAsStateWithLifecycle()
    // Reader top-bar title: the entry's own font override wins, else the
    // global title font; AUTO is script-aware on this title's script.
    val perEntryTitleFamily = FontChoices.resolveTitle(
        FontChoices.effectiveTitleChoice(naat.titleFontOverride, titleFontChoice),
        usesArabicScript(naat.title),
        customFamilies
    )


    val readerChromeVisible = !immersive || immersiveChromeVisible

    /*
     * The lyric viewport always fills the entire reader window; chrome is an
     * overlay and only the scroll-content padding changes. Padding changes
     * are animated (see the padding block below) and a follower shifts
     * ScrollState by the same per-frame delta, so the line being read stays
     * glued to its screen position. The old instant compensation also aimed
     * at 0 instead of the real hidden-state padding, overshooting by the
     * whole safe-top gap on every flip — the visible jerk on toggles.
     */

    fun enterImmersive() {
        if (immersive) return
        immersive = true
        immersiveChromeVisible = false
        if (!immersiveHintShown) {
            showImmersiveHint = true
            immersiveHintShown = true
        }
    }

    fun exitImmersive() {
        if (!immersive) return
        immersive = false
        immersiveChromeVisible = false
        showImmersiveHint = false
    }

    // Double-tap on the lyrics toggles the whole immersive mode, so the
    // reader never has to reach for the top-bar button (owner request
    // 2026-10-17). Single taps keep their existing meaning.
    fun toggleImmersiveMode() {
        if (immersive) exitImmersive() else enterImmersive()
    }

    fun toggleImmersiveChrome() {
        if (!immersive) return
        // Inside immersive mode the content padding never changes (the
        // chrome floats over a constant gap), so this flip moves no text.
        immersiveChromeVisible = !immersiveChromeVisible
        showImmersiveHint = false
    }

    fun updateTopChromeHeight(heightPx: Int) {
        if (heightPx == topChromeHeightPx) return
        topChromeHeightPx = heightPx
        // Padding follows this measurement through the animated target
        // below; the anchor follower keeps the read line steady meanwhile.
        hasMeasuredTopChrome = true
    }

    // A full-screen back press returns to normal Reader first; it never closes
    // the entry or stops the service-owned audio session by accident.
    BackHandler(enabled = immersive) { exitImmersive() }
    ApplyImmersiveSystemBars(enabled = immersive)

    // Frame-paced auto-scroll loop (A5): smooth on 60Hz, 90Hz, and 120Hz displays.
    LaunchedEffect(autoScrollActive, scrollSpeed) {
        if (autoScrollActive) {
            val pxPerSecond = with(density) { (50f * scrollSpeed).dp.toPx() }
            var lastFrameNs = 0L
            while (isActive) {
                val frameNs = withFrameNanos { it }
                if (lastFrameNs != 0L && !viewportPressed) {
                    val dtSec = ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    scrollState.scrollBy(pxPerSecond * dtSec)
                }
                lastFrameNs = frameNs
                if (scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue) {
                    autoScrollActive = false
                }
            }
        }
    }

    LaunchedEffect(showImmersiveHint) {
        if (showImmersiveHint) {
            delay(2_200)
            showImmersiveHint = false
        }
    }

    // In full screen the chrome is hidden, so lyrics would start at the very
    // top edge — under the camera notch/punch-hole. Start them below the
    // cutout (or status bar, whichever reaches further) plus a small margin.
    val safeTopPx = maxOf(
        WindowInsets.displayCutout.getTop(density),
        WindowInsets.statusBars.getTop(density)
    ) + with(density) { 12.dp.toPx() }.toInt()
    // Full screen keeps ONE constant top gap whether the chrome is summoned
    // or not — the chrome floats over it, so showing/hiding controls inside
    // immersive mode never moves the text at all. The gap itself starts the
    // lyrics a little lower than before (owner request 2026-10-18: +24dp
    // under the safe top). Only entering/leaving immersive changes the
    // target, and that change is animated; the follower below shifts the
    // scroll by the same per-frame delta so the read line glides instead
    // of teleporting.
    val immersiveTopPx = safeTopPx + with(density) { 24.dp.toPx() }.toInt()
    val targetTopPaddingPx = if (immersive) immersiveTopPx else topChromeHeightPx
    val targetBottomPaddingPx = if (immersive) 0 else bottomChromeHeightPx
    val reducedMotion = rememberReducedMotion()
    val topPaddingAnim = remember { androidx.compose.animation.core.Animatable(targetTopPaddingPx.toFloat()) }
    var topSnappedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(hasMeasuredTopChrome, targetTopPaddingPx, reducedMotion) {
        if (!hasMeasuredTopChrome) {
            topPaddingAnim.snapTo(targetTopPaddingPx.toFloat())
        } else if (!topSnappedOnce) {
            topPaddingAnim.snapTo(targetTopPaddingPx.toFloat())
            topSnappedOnce = true
        } else if (reducedMotion) {
            topPaddingAnim.snapTo(targetTopPaddingPx.toFloat())
        } else {
            topPaddingAnim.animateTo(targetTopPaddingPx.toFloat(), tween(durationMillis = 300))
        }
    }
    val bottomPaddingAnim = remember { androidx.compose.animation.core.Animatable(targetBottomPaddingPx.toFloat()) }
    var bottomSnappedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(hasMeasuredBottomChrome, targetBottomPaddingPx, reducedMotion) {
        if (!hasMeasuredBottomChrome) {
            bottomPaddingAnim.snapTo(targetBottomPaddingPx.toFloat())
        } else if (!bottomSnappedOnce) {
            bottomPaddingAnim.snapTo(targetBottomPaddingPx.toFloat())
            bottomSnappedOnce = true
        } else if (reducedMotion) {
            bottomPaddingAnim.snapTo(targetBottomPaddingPx.toFloat())
        } else {
            bottomPaddingAnim.animateTo(targetBottomPaddingPx.toFloat(), tween(durationMillis = 300))
        }
    }
    val animatedTopPaddingPx = topPaddingAnim.value.roundToInt()
    val animatedBottomPaddingPx = bottomPaddingAnim.value.roundToInt()
    var lastAnimatedTopPx by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { animatedTopPaddingPx }.collect { current ->
            val last = lastAnimatedTopPx
            lastAnimatedTopPx = current
            if (last != null && restoreSettled) {
                scrollState.dispatchRawDelta(
                    ReaderImmersivePolicy.scrollCompensationPx(last, current)
                )
            }
        }
    }
    val topContentPaddingPx = if (hasMeasuredTopChrome) animatedTopPaddingPx else targetTopPaddingPx
    val bottomContentPaddingPx =
        if (hasMeasuredBottomChrome) animatedBottomPaddingPx else targetBottomPaddingPx

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("reader_root")
    ) {
        // First paint must already be settled: rendering the lyrics before
        // the scroll restore lands and before the top chrome is measured
        // showed one frame at the top with zero padding, then a jump to
        // the saved position plus a 300ms padding glide (owner-caught
        // 2026-10-28: a visible jolt on every open, worst from Recents
        // where a saved offset always exists). The lyrics still compose
        // underneath at alpha 0 — so scroll extents are real and the
        // restore lands on invisible content — and only become visible
        // once both are settled. The chrome itself renders ungated above,
        // so its measurement proceeds.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (restoreSettled && hasMeasuredTopChrome) 1f else 0f)
        ) {
            ReaderLyricsViewport(
                naat = naat,
                scrollState = scrollState,
                fontSize = effectiveFontSize,
                topChromePaddingPx = topContentPaddingPx,
                bottomChromePaddingPx = bottomContentPaddingPx,
                immersive = immersive,
                onIntentionalTap = ::toggleImmersiveChrome,
                onDoubleTap = ::toggleImmersiveMode,
                onPressChanged = { viewportPressed = it },
                readerFontChoice = effectiveReaderChoice,
                customFamilies = customFamilies
            )
        }

        // Top chrome glides like the bottom card always did (jerk
        // audit 2026-12-21: this was a plain `if`, so the top pill
        // teleported in/out on immersive toggle while the bottom
        // card and paddings animated around it).
        AnimatedVisibility(
            visible = readerChromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            // Soft fade scrim: Urdu lines dissolve under the floating
            // pill instead of hard-cutting at a solid block's edge
            // (audit finding). Purely visual, never intercepts touches.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background,
                                Color.Transparent
                            )
                        )
                    )
            )
            // Floating pill (solid raised surface + flat outline; no
            // glass — owner order after device test 2026-12-21, glass
            // only on the search bar). Lyrics stay on the solid page
            // background, exactly as before.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // Measured outermost so the content padding covers
                    // status bar + margins + pill, not just the pill.
                    .onSizeChanged { updateTopChromeHeight(it.height) }
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .floatingChrome(RoundedCornerShape(24.dp))
                    .testTag("reader_chrome_top")
            ) {
                ReaderTopBar(
                    naat = naat,
                    immersive = immersive,
                    onClose = onClose,
                    onToggleFavorite = { viewModel.toggleFavorite(naat) },
                    onEdit = { onEdit(naat) },
                    onEnterImmersive = ::enterImmersive,
                    onExitImmersive = ::exitImmersive,
                    titleFontFamily = perEntryTitleFamily,
                    fontSize = effectiveFontSize,
                    onFontSizeChange = { size ->
                        localFontSize = size
                        settingsViewModel.saveReaderFontSize(naat.id, size)
                    },
                    autoScrollActive = autoScrollActive,
                    onAutoScrollToggle = { autoScrollActive = !autoScrollActive },
                    scrollSpeed = scrollSpeed,
                    onScrollSpeedChange = { scrollSpeed = it },
                )
            }
          }
        }

        // The audio card glides in/out like every other moving part of
        // this screen. It used to sit inside the plain chrome `if` above,
        // teleporting in and out while the paddings and system bars
        // animated around it — on audio entries the card visibly arrived
        // with a jerk. The bottom padding also snapped on first
        // measurement (see bottomContentPaddingPx), like the top has
        // always done, so opening an audio entry no longer tweens the
        // scroll area from zero while the card is already fully drawn.
        AnimatedVisibility(
            visible = readerChromeVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }
        AnimatedVisibility(
            visible = readerChromeVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            ReaderAudioControls(
                naat = naat,
                viewModel = viewModel,
                modifier = Modifier
                    .onSizeChanged {
                        bottomChromeHeightPx = it.height
                        hasMeasuredBottomChrome = true
                    }
                    .testTag("reader_chrome_bottom")
            )
        }

        AnimatedVisibility(
            visible = immersive && !immersiveChromeVisible && showImmersiveHint,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.large,
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("immersive_reader_hint")
            ) {
                Text(
                    text = stringResource(R.string.reader_tap_hint),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    naat: NaatEntity,
    immersive: Boolean,
    onClose: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onEnterImmersive: () -> Unit,
    onExitImmersive: () -> Unit,
    titleFontFamily: FontFamily,
    fontSize: Float,
    onFontSizeChange: (Float) -> Unit,
    autoScrollActive: Boolean,
    onAutoScrollToggle: () -> Unit,
    scrollSpeed: Float,
    onScrollSpeedChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(48.dp).testTag("close_reader")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.reader_close_cd),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            // Arabic-script titles get the same care as the lyrics surface:
            // Nastaliq has no Bold cut (synthetic bold muddies the joins),
            // its tall glyphs need a roomier line height than the Latin
            // default, and a long title must ellipsize — the old default
            // Clip cut it mid-glyph inside a joined word (reader audit).
            val titleIsArabic = remember(naat.title) { usesArabicScript(naat.title) }
            Text(
                text = naat.title,
                style =
                    if (titleIsArabic) {
                        MaterialTheme.typography.titleMedium.copy(lineHeight = 30.sp)
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                fontWeight = if (titleIsArabic) FontWeight.Normal else FontWeight.Bold,
                fontFamily = titleFontFamily,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // The poet line exists only when the entry has a poet — a blank
            // poet no longer renders a noisy "Unknown" placeholder.
            if (!naat.poet.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.reader_poet, naat.poet),
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryTextColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // The bar's only job now: back, the title, and two compact controls.
        // Everything the old crowded bar carried (favorite, copy, share,
        // share-audio, edit) lives in the overflow menu, one labeled tap away.
        val readerContext = LocalContext.current
        val hasLyrics = !naat.lyrics.isNullOrBlank()
        val clipboard = LocalClipboardManager.current
        // Audit 05 M6+L1: the share text (a full copy of the lyrics) and
        // the audio-file probe (disk stats) used to be rebuilt on every
        // recomposition of this bar — playback progress recomposes it
        // several times a second. Both depend only on the entry.
        val shareText = remember(naat.id, naat.title, naat.poet, naat.lyrics) {
            if (hasLyrics) buildString {
                append(naat.title)
                if (!naat.poet.isNullOrBlank()) append("\n— ").append(naat.poet)
                append("\n\n").append(naat.lyrics)
            } else ""
        }
        val audioShareFile = remember(naat.id, naat.audioPath, naat.secondaryAudioPath) {
            shareableAudioFile(naat)
        }

        if (!immersive) {
            // "Aa" text-size panel: the permanent font strip is gone. Text
            // size, auto-scroll and its speed live here, one tap away.
            var textSizePanelOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { textSizePanelOpen = true },
                    modifier = Modifier.testTag("reader_text_size_btn")
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                GrowMenu(
                    expanded = textSizePanelOpen,
                    onDismissRequest = { textSizePanelOpen = false }
                ) {
                    // Compact panel (owner device report 2026-12-21:
                    // the menu area had swollen everywhere). 208dp of
                    // controls + 16dp sides = a 240dp box, and the
                    // auto-scroll section grows/shrinks the box with
                    // animateContentSize instead of snapping it.
                    Column(
                        modifier = Modifier
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .widthIn(min = 208.dp, max = 248.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.reader_text_size_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = secondaryTextColor()
                        )
                        ThinSeekBar(
                            fraction = (fontSize - 12f) / 24f,
                            onFractionChange = { f ->
                                val raw = 12f + f * 24f
                                onFontSizeChange((raw * 2f).roundToInt() / 2f)
                            },
                            stepCount = 48,
                            thumbOnlyDrag = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.reader_autoscroll_label),
                                modifier = Modifier.weight(1f)
                            )
                            EffectSwitch(
                                checked = autoScrollActive,
                                onCheckedChange = { onAutoScrollToggle() },
                                modifier = Modifier.testTag("auto_scroll_toggle")
                            )
                        }
                        if (autoScrollActive) {
                            Text(
                                text = stringResource(R.string.reader_scroll_speed_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = secondaryTextColor()
                            )
                            ThinSeekBar(
                                fraction = (scrollSpeed - 1f) / 1f,
                                onFractionChange = { f ->
                                    onScrollSpeedChange(((1f + f * 1f) * 2f).roundToInt() / 2f)
                                },
                                stepCount = 2,
                                thumbOnlyDrag = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            // Audit 03 L13: the slider had no readout —
                            // name the speed it is set to.
                            Text(
                                text = "${scrollSpeed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = secondaryTextColor()
                            )
                        }
                    }
                }
            }
        }

            // Fullscreen sits before the overflow menu: Aa, fullscreen,
            // three-dot, in that order.
            IconButton(
                onClick = if (immersive) onExitImmersive else onEnterImmersive,
                modifier = Modifier.testTag(
                    if (immersive) "reader_exit_fullscreen" else "reader_enter_fullscreen"
                )
            ) {
                Icon(
                    imageVector = if (immersive) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = if (immersive) stringResource(R.string.reader_immersive_exit_cd) else stringResource(R.string.reader_immersive_enter_cd),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            // Overflow menu: favorite, copy, share, share-audio, edit.
            // Auto-scroll lives only in the "Aa" panel above.
            var overflowOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { overflowOpen = true },
                    modifier = Modifier.testTag("reader_overflow_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.player_more_cd),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                GrowMenu(
                    expanded = overflowOpen,
                    onDismissRequest = { overflowOpen = false }
                ) {
                    GrowMenuItem(
                        index = 0,
                        text = { Text(stringResource(R.string.reader_favorite_cd)) },
                        leadingIcon = {
                            Icon(
                                if (naat.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (naat.isFavorite) destructiveTextColor() else MaterialTheme.colorScheme.onBackground
                            )
                        },
                        onClick = { overflowOpen = false; Haptics.favoriteTick(readerContext); onToggleFavorite() },
                        modifier = Modifier.testTag("reader_favorite_toggle")
                    )
                    if (hasLyrics) {
                        GrowMenuItem(
                            index = 1,
                            text = { Text(stringResource(R.string.reader_copy_cd)) },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                clipboard.setText(AnnotatedString(shareText))
                                Toast.makeText(
                                    readerContext, readerContext.getString(R.string.reader_copied), Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.testTag("reader_copy_btn")
                        )
                        GrowMenuItem(
                            index = 2,
                            text = { Text(stringResource(R.string.reader_share_cd)) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                overflowOpen = false
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                readerContext.startActivity(
                                    Intent.createChooser(send, readerContext.getString(R.string.reader_share_cd))
                                )
                            },
                            modifier = Modifier.testTag("reader_share_btn")
                        )
                    }
                    // Audit fix M6: share-audio keeps PR #63's exact
                    // condition (primary file first, else secondary), but
                    // it must NOT hide inside hasLyrics — audio-only
                    // entries never showed it even though the file exists.
                    if (audioShareFile != null) {
                        GrowMenuItem(
                            index = 3,
                            text = { Text(stringResource(R.string.reader_share_audio_cd)) },
                            leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = null) },
                            onClick = { overflowOpen = false; shareAudioFile(readerContext, audioShareFile) },
                            modifier = Modifier.testTag("reader_share_audio_btn")
                        )
                    }
                    GrowMenuItem(
                        index = 4,
                        text = { Text(stringResource(R.string.common_edit_entry)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = { overflowOpen = false; onEdit() },
                        modifier = Modifier.testTag("reader_edit_btn")
                    )
                }
            }

    }
}

/**
 * Seek bar with the liquid-slider EFFECT and no glass material (owner
 * pick 2026-12-21): at rest a calm solid pill thumb on a rounded
 * track; while held the thumb springs open into a wider, taller solid
 * "lens" pill, stretches a little with drag velocity, and springs
 * back on release. Solid monochrome fills and a plain flat outline
 * only — no translucency, no sheen (glass stays on the search bar).
 * Shared by the reader audio seek, the reader text-size / auto-scroll
 * sliders and the settings font-size slider, so all four answer a
 * touch the same way. Touch height stays a full 48dp and the
 * fraction callback fires live exactly as before.
 *
 * [thumbOnlyDrag] (owner device feedback 2026-12-22): stepped
 * sliders in scrollable screens must NOT jump when a scrolling
 * finger lands on the track — only a grab on the thumb itself
 * (48dp grab zone) starts a drag, relative to the grab point, and
 * a track touch is left unconsumed so the page keeps scrolling.
 * The audio seekbar keeps tap-to-seek (thumbOnlyDrag = false).
 *
 * [stepCount] > 0 marks a stepped slider (font size): a light haptic
 * tick fires when the step changes mid-drag instead of on release.
 */
@Composable
fun ThinSeekBar(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    stepCount: Int = 0,
    thumbOnlyDrag: Boolean = false,
    enabled: Boolean = true
) {
    var widthPx by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var stretchTarget by remember { mutableFloatStateOf(0f) }
    val clamped = fraction.coerceIn(0f, 1f)
    val active = MaterialTheme.colorScheme.onBackground
    val context = LocalContext.current
    val currentOnFractionChange by rememberUpdatedState(onFractionChange)
    val currentFraction by rememberUpdatedState(clamped)
    val reducedMotion = rememberReducedMotion()
    val hold by animateFloatAsState(
        targetValue = if (held) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium)
        },
        label = "slider_hold"
    )
    val stretch by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else stretchTarget,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "slider_stretch"
    )
    val trackHeight = lerp(6f, 10f, hold).dp
    val thumbWidth = lerp(30f, 68f, hold).dp
    val thumbHeight = lerp(18f, 34f, hold).dp
    val thumbShape = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .onSizeChanged { widthPx = it.width }
            .semantics {
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(
                    current = clamped,
                    range = 0f..1f,
                    steps = if (stepCount > 1) stepCount - 1 else 0
                )
                if (enabled) {
                    setProgress { target ->
                        currentOnFractionChange(target.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .pointerInput(stepCount, thumbOnlyDrag, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (widthPx <= 0) return@awaitEachGesture
                    // Thumb-only mode: a touch off the thumb is not ours —
                    // leave it unconsumed so scrolling/tapping the track
                    // never moves the value.
                    val grabOffset = if (thumbOnlyDrag) {
                        val thumbPx = 30.dp.toPx()
                        if (!sliderThumbGrabbed(
                                down.position.x, widthPx, currentFraction, thumbPx, 48.dp.toPx()
                            )
                        ) return@awaitEachGesture
                        down.position.x - sliderThumbCenterPx(widthPx, currentFraction, thumbPx)
                    } else 0f
                    held = true
                    Haptics.tapTick(context)
                    var lastStep = sliderStepIndex(
                        sliderFraction(down.position.x - grabOffset, widthPx), stepCount
                    )
                    if (!thumbOnlyDrag) {
                        currentOnFractionChange(sliderFraction(down.position.x, widthPx))
                    }
                    var lastX = down.position.x
                    var lastTime = down.uptimeMillis
                    try {
                        drag(down.id) { change ->
                            val dt = (change.uptimeMillis - lastTime).coerceAtLeast(1L)
                            val velocity = kotlin.math.abs(change.position.x - lastX) / dt
                            stretchTarget = (velocity / 6f).coerceIn(0f, 0.16f)
                            lastX = change.position.x
                            lastTime = change.uptimeMillis
                            val f = sliderFraction(change.position.x - grabOffset, widthPx)
                            if (stepCount > 0) {
                                val step = sliderStepIndex(f, stepCount)
                                if (step != lastStep) {
                                    lastStep = step
                                    Haptics.tapTick(context)
                                }
                            }
                            currentOnFractionChange(f)
                        }
                    } finally {
                        held = false
                        stretchTarget = 0f
                        if (stepCount <= 0) Haptics.tapTick(context)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .background(active.copy(alpha = 0.25f), RoundedCornerShape(percent = 50))
        )
        if (clamped > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(clamped)
                    .height(trackHeight)
                    .background(active, RoundedCornerShape(percent = 50))
            )
        }
        Box(
            Modifier
                .offset {
                    val thumbPx = thumbWidth.toPx()
                    val center = (widthPx * clamped)
                        .coerceIn(thumbPx / 2f, maxOf(thumbPx / 2f, widthPx - thumbPx / 2f))
                    IntOffset((center - thumbPx / 2f).toInt(), 0)
                }
                .size(width = thumbWidth, height = thumbHeight)
                .graphicsLayer {
                    scaleX = 1f + stretch
                    scaleY = 1f - stretch * 0.4f
                }
                .shadow(
                    elevation = lerp(2f, 6f, hold).dp,
                    shape = thumbShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.20f),
                    spotColor = Color.Black.copy(alpha = 0.20f)
                )
                .clip(thumbShape)
                .background(active)
                .flatBorder(thumbShape),
            contentAlignment = Alignment.Center
        ) {
            // Solid centre mark so the held lens reads as a grip, not
            // a blank blob — background colour on the solid thumb.
            Box(
                Modifier
                    .size(width = lerp(10f, 22f, hold).dp, height = 3.dp)
                    .background(
                        MaterialTheme.colorScheme.background,
                        RoundedCornerShape(percent = 50)
                    )
            )
        }
    }
}

/** Touch x -> 0..1 fraction, clamped. Pure, unit-tested. */
internal fun sliderFraction(xPx: Float, widthPx: Int): Float =
    if (widthPx <= 0) 0f else (xPx / widthPx).coerceIn(0f, 1f)

/** Thumb centre x, clamped so the thumb never leaves the track. Pure. */
internal fun sliderThumbCenterPx(widthPx: Int, fraction: Float, thumbWidthPx: Float): Float =
    (widthPx * fraction.coerceIn(0f, 1f))
        .coerceIn(thumbWidthPx / 2f, maxOf(thumbWidthPx / 2f, widthPx - thumbWidthPx / 2f))

/** True when a touch lands inside the thumb grab zone. Pure, unit-tested. */
internal fun sliderThumbGrabbed(
    xPx: Float,
    widthPx: Int,
    fraction: Float,
    thumbWidthPx: Float,
    grabWidthPx: Float
): Boolean {
    if (widthPx <= 0) return false
    val center = sliderThumbCenterPx(widthPx, fraction, thumbWidthPx)
    return kotlin.math.abs(xPx - center) <= grabWidthPx / 2f
}

/** Which step a fraction falls in, for stepped-slider haptics. */
internal fun sliderStepIndex(fraction: Float, stepCount: Int): Int =
    if (stepCount <= 0) 0 else (fraction.coerceIn(0f, 1f) * stepCount).toInt()
        .coerceIn(0, stepCount)

@Composable
private fun ReaderLyricsViewport(
    naat: NaatEntity,
    scrollState: androidx.compose.foundation.ScrollState,
    fontSize: Float,
    topChromePaddingPx: Int,
    bottomChromePaddingPx: Int,
    immersive: Boolean,
    onIntentionalTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onPressChanged: (Boolean) -> Unit,
    readerFontChoice: String,
    customFamilies: Map<String, FontFamily>
) {
    val density = LocalDensity.current
    val topPadding = with(density) { topChromePaddingPx.toDp() }
    val bottomPadding = with(density) { bottomChromePaddingPx.toDp() } + ReaderBottomBreathingRoom
    val horizontalPadding = if (immersive) 24.dp else 20.dp
    val tapLabel = if (immersive) stringResource(R.string.reader_tap_label) else ""
    val tapModifier = Modifier.toggleReaderImmersiveOnTap(
        onTap = onIntentionalTap,
        onDoubleTap = onDoubleTap,
        onPressChanged = onPressChanged
    )

    if (naat.lyrics.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(tapModifier)
                .semantics {
                    if (immersive) {
                        onClick(label = tapLabel) {
                            onIntentionalTap()
                            true
                        }
                    }
                }
                .padding(
                    start = horizontalPadding,
                    top = topPadding,
                    end = horizontalPadding,
                    bottom = bottomPadding
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.reader_no_lyrics),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryTextColor()
            )
        }
        return
    }

    val urduLyrics = remember(naat.lyrics) { usesArabicScript(naat.lyrics) }
    CompositionLocalProvider(
        LocalLayoutDirection provides if (urduLyrics) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .then(tapModifier)
                .semantics {
                    if (immersive) {
                        onClick(label = tapLabel) {
                            onIntentionalTap()
                            true
                        }
                    }
                }
                .padding(
                    start = horizontalPadding,
                    top = topPadding,
                    end = horizontalPadding,
                    bottom = bottomPadding
                )
                .testTag("reader_lyrics_surface")
        ) {
            Text(
                text = naat.lyrics,
                fontSize = fontSize.sp,
                // Per-entry override (or the global reader font); AUTO
                // resolves to the original Nastaliq-for-Urdu / Serif rule.
                fontFamily = FontChoices.resolveReader(readerFontChoice, urduLyrics, customFamilies),
                // Tall scripts (Nastaliq, and imported fonts which are
                // usually Nastaliq-style) need the roomier line height.
                lineHeight = (fontSize * if (
                    urduLyrics || readerFontChoice == FontChoices.NASTALIQ ||
                    FontChoices.customId(readerFontChoice) != null
                ) 2.0f else 1.6f).sp,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_lyrics_text")
            )
        }
    }
}

@Composable
private fun ReaderAudioControls(
    naat: NaatEntity,
    viewModel: NaatViewModel,
    modifier: Modifier = Modifier
) {
    val controller = viewModel.playbackController
    val switchContext = LocalContext.current
    val nowPlaying by controller.nowPlaying.collectAsStateWithLifecycle()
    val hasSession by controller.hasActiveSession.collectAsStateWithLifecycle()
    val playerIsPlaying by controller.isPlaying.collectAsStateWithLifecycle()
    val playerPosition by controller.currentPosition.collectAsStateWithLifecycle()
    val playerDuration by controller.duration.collectAsStateWithLifecycle()
    val attachments = remember(naat.id, naat.audioPath, naat.secondaryAudioPath) {
        listOfNotNull(
            naat.audioPath?.let { naat.audioType to it },
            naat.secondaryAudioPath?.let { naat.secondaryAudioType to it }
        ).filter { (type, path) ->
            // Audit 03 H2: a path whose file was deleted outside the app
            // used to render a complete player that could only fail with a
            // generic toast. Only attachments present on disk get a card.
            type != "none" && (path.startsWith("content://") || File(path).isFile)
        }
    }
    if (attachments.isEmpty()) return

    var selectedPath by rememberSaveable(naat.id) { mutableStateOf(attachments.first().second) }
    LaunchedEffect(attachments, nowPlaying?.audioPath) {
        if (nowPlaying?.naatId == naat.id) selectedPath = nowPlaying?.audioPath ?: selectedPath
        else if (attachments.none { it.second == selectedPath }) selectedPath = attachments.first().second
    }
    val ownsSelected = nowPlaying?.naatId == naat.id && nowPlaying?.audioPath == selectedPath && hasSession
    val playing = ownsSelected && playerIsPlaying
    val position = if (ownsSelected) playerPosition else 0
    // Audit 03 M10: when a track ends, the session clears and the length
    // used to vanish with it ("0:00 / 0:00"). Keep the last known length
    // for the file it belonged to. (Engine positions/durations are Int
    // milliseconds in this codebase.)
    var lastDuration by remember(naat.id) { mutableStateOf(0) }
    var lastDurationPath by remember(naat.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(playerDuration, nowPlaying?.audioPath) {
        if (playerDuration > 0 && nowPlaying?.naatId == naat.id) {
            lastDuration = playerDuration
            lastDurationPath = nowPlaying?.audioPath
        }
    }
    val duration = when {
        ownsSelected && playerDuration > 0 -> playerDuration
        lastDurationPath == selectedPath -> lastDuration
        else -> 0
    }
    // Audit fix M1: per-entry audio position persistence now lives in
    // PlaybackController (its position collector + pause()), not in this
    // screen — the old effects never ran while listening via the
    // mini-player or with the screen off, so background progress was lost
    // and finished tracks resumed mid-way. Nothing is needed here anymore;
    // the controller saves every ~5 s and forgets the point at track end.
    val selectedType = attachments.firstOrNull { it.second == selectedPath }?.first ?: attachments.first().first

    val speed by controller.playbackSpeed.collectAsStateWithLifecycle()
    val sleepRemaining by controller.sleepTimerRemainingMs.collectAsStateWithLifecycle()
    // Audit #11: while Media3 prepares a file the play tap used to
    // look ignored for a second or two — spinner in the button instead.
    val preparing by controller.isPreparing.collectAsStateWithLifecycle()
    var showSleepDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val speedLabel = "${if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()}x"
    val sleepLabel = sleepRemaining?.let { ms ->
        val mins = (ms / 60_000L).toInt()
        val secs = ((ms % 60_000L) / 1000L).toInt()
        "%d:%02d".format(mins, secs)
    }
    Column(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .floatingChrome(RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Two-line player (audit 2026-12-19, superseding the slim
        // single row): the seek line was squeezed to ~60dp between the
        // transport buttons, so landing on a spot in a 5-minute naat
        // was near impossible, and every button was under the 48dp
        // touch minimum. Line one is the full-width seek bar with the
        // times; line two is switch / transport / overflow, all 48dp+.
        // The attachment switch keeps its exact old behaviour: one tap
        // selects the other file, never starts playback, and a live
        // session of this entry's other file stops on the spot.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThinSeekBar(
                fraction = if (duration > 0) position.toFloat() / duration.toFloat() else 0f,
                enabled = ownsSelected && duration > 0,
                onFractionChange = { f ->
                    if (ownsSelected && duration > 0) controller.seekTo((f * duration).toInt())
                },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).testTag("reader_audio_seekbar")
            )
            Text(
                "${formatTime(position)} / ${formatTime(duration)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = secondaryTextColor()
            )
            if (sleepLabel != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = sleepLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = secondaryTextColor()
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (attachments.size > 1) {
                // Audit 03 H1: the bare type icon never read as a switch.
                // A small swap badge marks it as tappable, and the switch
                // names what is now selected (its display name when it has
                // one — two files of the same type are otherwise identical).
                Box {
                    IconButton(
                        onClick = {
                            val next = attachments.firstOrNull { it.second != selectedPath }
                            if (next != null) {
                                if (nowPlaying?.naatId == naat.id &&
                                    nowPlaying?.audioPath != next.second
                                ) {
                                    controller.stop()
                                }
                                selectedPath = next.second
                                val nextName = when (next.second) {
                                    naat.audioPath -> naat.audioDisplayName
                                    naat.secondaryAudioPath -> naat.secondaryAudioDisplayName
                                    else -> null
                                }?.takeIf { it.isNotBlank() }
                                    ?: switchContext.getString(
                                        if (next.first == "recorded") R.string.reader_voice_note
                                        else R.string.reader_linked_audio
                                    )
                                Toast.makeText(
                                    switchContext,
                                    switchContext.getString(R.string.reader_switched_audio, nextName),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.size(48.dp).testTag("reader_audio_switch")
                    ) {
                        Icon(
                            if (selectedType == "recorded") Icons.Default.Mic else Icons.Default.MusicNote,
                            contentDescription = stringResource(R.string.reader_switch_audio_cd),
                            tint = secondaryTextColor(),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = secondaryTextColor(),
                        modifier = Modifier.size(12.dp).align(Alignment.BottomEnd)
                    )
                }
            } else {
                Icon(
                    if (selectedType == "recorded") Icons.Default.Mic else Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = secondaryTextColor(),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            Spacer(Modifier.weight(1f))
            // Skip backward 10s. Gated on session ownership: the seekbar
            // shows 0:00 when the live session belongs to another entry,
            // but the skip buttons used to seek THAT entry's audio anyway
            // (reader audit M3).
            IconButton(
                onClick = { controller.skipBackward() },
                enabled = ownsSelected,
                modifier = Modifier.size(48.dp).testTag("reader_skip_back")
            ) {
                Icon(
                    Icons.Default.Replay10,
                    contentDescription = stringResource(R.string.player_skip_back_cd),
                    modifier = Modifier.size(24.dp)
                )
            }
            // Filled play/pause
            IconButton(
                onClick = {
                    if (playing) {
                        controller.pause()
                        // Pin the exact stop point for this entry (A14).
                        viewModel.saveAudioPosition(
                            naat.id, selectedPath, playerPosition.toLong()
                        )
                    }
                    else if (ownsSelected) controller.resume()
                    else viewModel.startEntryPlaybackResuming(naat, selectedPath)
                },
                modifier = Modifier
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.onBackground, CircleShape)
                    .testTag("reader_play_pause")
            ) {
                AnimatedContent(
                    targetState = when {
                        preparing && !playing -> 0
                        playing -> 1
                        else -> 2
                    },
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(tween(160), initialScale = 0.8f))
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "reader_play_state"
                ) { playState ->
                    when (playState) {
                        0 -> CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.background,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        1 -> Icon(
                            Icons.Default.Pause,
                            contentDescription = stringResource(R.string.common_pause),
                            tint = MaterialTheme.colorScheme.background,
                            modifier = Modifier.size(26.dp)
                        )
                        else -> Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.common_play),
                            tint = MaterialTheme.colorScheme.background,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
            // Skip forward 10s (same ownership gate as skip-back).
            IconButton(
                onClick = { controller.skipForward() },
                enabled = ownsSelected,
                modifier = Modifier.size(48.dp).testTag("reader_skip_forward")
            ) {
                Icon(
                    Icons.Default.Forward10,
                    contentDescription = stringResource(R.string.player_skip_forward_cd),
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp).testTag("reader_more_btn")
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.player_more_cd)
                    )
                }
                GrowMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    GrowMenuItem(
                        index = 0,
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.player_menu_speed))
                                Text(speedLabel, fontWeight = FontWeight.Bold)
                            }
                        },
                        onClick = { controller.cyclePlaybackSpeed() },
                        modifier = Modifier.testTag("reader_speed_btn")
                    )
                    GrowMenuItem(
                        index = 1,
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Bedtime,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.player_sleep_timer_title))
                                if (sleepLabel != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(sleepLabel, color = secondaryTextColor())
                                }
                            }
                        },
                        onClick = {
                            menuExpanded = false
                            showSleepDialog = true
                        },
                        modifier = Modifier.testTag("reader_sleep_timer_btn")
                    )
                }
            }
        }
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            currentRemainingMs = sleepRemaining,
            onSelect = { minutes ->
                if (minutes <= 0) controller.cancelSleepTimer()
                else controller.setSleepTimer(minutes)
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false }
        )
    }
}

/**
 * Sleep timer duration picker dialog.
 */
@Composable
private fun SleepTimerDialog(
    currentRemainingMs: Long?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(0, 5, 10, 15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_sleep_timer_title)) },
        text = {
            Column {
                options.forEach { minutes ->
                    val label = if (minutes == 0) stringResource(R.string.player_sleep_timer_off)
                                else stringResource(R.string.player_sleep_timer_minutes, minutes)
                    // Audit 04 L1: options are start-aligned rows, like
                    // every other picker list in the app — a TextButton's
                    // centered content read as a centered list.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(minutes) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                if (currentRemainingMs != null) {
                    Text(
                        text = stringResource(
                            R.string.player_sleep_timer_active,
                            (currentRemainingMs / 60_000L).toInt()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        },
        // Audit 04 L1: an empty confirmButton still rendered the buttons
        // row's padding, leaving a dead gap under the options. A real
        // Cancel fills the slot honestly.
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun ApplyImmersiveSystemBars(enabled: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(enabled, context, view) {
        val controller = (context as? Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view)
        }
        if (enabled) {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (enabled) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * A non-consuming detector layered beside verticalScroll. It only invokes
 * the callbacks for a short, one-finger tap within touch slop; drags,
 * swipes, long presses, and multi-touch gestures continue to belong to
 * lyric scrolling. Two intentional taps released within the double-tap
 * window fire [onDoubleTap] instead of a second [onTap] — in immersive
 * mode the first tap still toggles the chrome immediately, so a
 * double-tap briefly shows the bars on its way out; outside immersive a
 * single tap stays a no-op and only the pair enters full screen.
 */
private fun Modifier.toggleReaderImmersiveOnTap(
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onPressChanged: (Boolean) -> Unit = {}
): Modifier = pointerInput(onTap, onDoubleTap, onPressChanged) {
    var lastTapReleaseMs = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Audit 03 L12: report the press so auto-scroll can yield to the
        // reader's finger; the finally keeps the flag honest even when
        // the gesture is cancelled mid-drag.
        onPressChanged(true)
        try {
            val origin = down.position
            val startedAt = down.uptimeMillis
            var maxTravel = 0f
            var maxPointers = 1
            var released = false
            var releasedAt = startedAt

            do {
                val event = awaitPointerEvent()
                maxPointers = maxOf(maxPointers, event.changes.count { it.pressed })
                event.changes.firstOrNull { it.id == down.id }?.let { change ->
                    maxTravel = maxOf(maxTravel, (change.position - origin).getDistance())
                    if (change.changedToUpIgnoreConsumed()) {
                        released = true
                        releasedAt = change.uptimeMillis
                    }
                }
            } while (event.changes.any { it.pressed })

            if (released && ReaderImmersivePolicy.isIntentionalSingleTap(
                    travelPx = maxTravel,
                    touchSlopPx = viewConfiguration.touchSlop,
                    pointerCount = maxPointers,
                    durationMs = releasedAt - startedAt
                )
            ) {
                if (ReaderImmersivePolicy.isDoubleTap(lastTapReleaseMs, releasedAt)) {
                    lastTapReleaseMs = 0L
                    onDoubleTap()
                } else {
                    lastTapReleaseMs = releasedAt
                    onTap()
                }
            }
        } finally {
            onPressChanged(false)
        }
    }
}

/**
 * Stage-2 UX audit: share-audio support. Returns the entry's primary audio
 * file when it exists on disk, else the secondary one, else null.
 */
private fun shareableAudioFile(naat: NaatEntity): File? {
    naat.audioPath?.let { File(it) }?.takeIf { it.isFile }?.let { return it }
    return naat.secondaryAudioPath?.let { File(it) }?.takeIf { it.isFile }
}

/** Best-effort audio MIME from the file extension; never null. */
private fun audioMimeType(file: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        ?: "audio/*"

/**
 * Shares an entry's audio file through a FileProvider scoped to the app's
 * audio directories (see audio_file_paths.xml). A file that vanished between
 * the button showing and the tap shows a toast instead of crashing — and a
 * file outside the provider's roots is refused by getUriForFile the same way.
 */
private fun shareAudioFile(context: Context, file: File) {
    val uri = try {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: IllegalArgumentException) {
        Toast.makeText(
            context, context.getString(R.string.reader_audio_missing), Toast.LENGTH_SHORT
        ).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = audioMimeType(file)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(send, context.getString(R.string.reader_share_audio_cd))
    )
}
