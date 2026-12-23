package com.aistudio.mynaatnotebook.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.MoreVert
import com.aistudio.mynaatnotebook.ui.components.GrowMenu
import com.aistudio.mynaatnotebook.ui.components.GrowMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.viewmodel.DriveViewModel
import com.aistudio.mynaatnotebook.viewmodel.LockViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.aistudio.mynaatnotebook.util.Haptics

/**
 * Lock 12 (owner-confirmed 2026-11-11): grey key/dot rings, matching the
 * Meta AI preview the owner liked — bright white rings looked harsh.
 */
private val LockRingGrey = Color(0xFF888888)

/**
 * Combined PIN + biometric lock screen (owner-confirmed variant, 2026-10-30).
 *
 * Covers the whole app while locked: library content is never composed
 * underneath in a readable way (this overlay is opaque and consumes all
 * input), and Back is swallowed. The keypad is ALWAYS the fallback —
 * biometric-only mode is forbidden by design.
 *
 * No scrolling, ever (owner order): the content is sized adaptively with
 * BoxWithConstraints so compact heights never clip while preserving the
 * no-scroll contract. Emergency options live in the top-right three-dot menu.
 */
@Composable
fun LockScreen(
    lockViewModel: LockViewModel,
    driveViewModel: DriveViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lockoutUntilMs by lockViewModel.lockoutUntilMs.collectAsStateWithLifecycle()
    val biometricEnabled by lockViewModel.biometricEnabled.collectAsStateWithLifecycle()
    val biometricError by lockViewModel.biometricError.collectAsStateWithLifecycle()
    val emergencyWorking by lockViewModel.emergencyWorking.collectAsStateWithLifecycle()
    val emergencyResult by lockViewModel.emergencyResult.collectAsStateWithLifecycle()
    val driveEmail by driveViewModel.connectedEmail.collectAsStateWithLifecycle()
    val driveSyncing by driveViewModel.isSyncing.collectAsStateWithLifecycle()

    // Typed digits survive a rotation: retyping a half-entered PIN
    // after turning the phone is the kind of small paper-cut this
    // screen must not have.
    var pin by rememberSaveable { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var pinSubmitting by remember { mutableStateOf(false) }
    var pressedKey by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    // 1s ticker so the lockout countdown moves immediately and accurately.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockoutUntilMs) {
        nowMs = System.currentTimeMillis()
        while (System.currentTimeMillis() < lockoutUntilMs) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    val remainingSec = ((lockoutUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    val lockedOut = remainingSec > 0L
    val keypadEnabled = !lockedOut && !pinSubmitting

    val keyInteractionSource = remember { MutableInteractionSource() }

    // Survives rotation so cancelling the prompt once doesn't re-prompt on rotate (B52).
    var biometricAutoPrompted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(biometricEnabled, lockedOut) {
        if (biometricEnabled && lockViewModel.biometricAvailable && !lockedOut && !biometricAutoPrompted) {
            biometricAutoPrompted = true
            (context as? FragmentActivity)?.let {
                lockViewModel.requestBiometric(it) { Haptics.confirm(context) }
            }
        }
    }

    // Back must never escape the lock screen into the library.
    BackHandler(enabled = true) { }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Consume every touch so nothing reaches the library underneath,
            // with NO ripple on empty background.
            .clickable(
                enabled = true,
                onClick = {},
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .testTag("lock_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val compact = maxHeight < 650.dp
            val keySize = if (maxHeight < 560.dp) 60.dp else if (compact) 68.dp else 78.dp
            val rowVPadding = if (compact) 5.dp else 9.dp
            val keyGap = if (compact) 14.dp else 20.dp
            val sectionGap = if (compact) 10.dp else 16.dp
            val logoSize = if (compact) 44.dp else 56.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = if (compact) 12.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(logoSize)
                )
                Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
                Text(
                    text = stringResource(R.string.lock_app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))
                Text(
                    text = when {
                        lockedOut -> stringResource(
                            R.string.lock_try_again_in,
                            if (remainingSec < 60) "${remainingSec}s"
                            else "${remainingSec / 60}:${(remainingSec % 60).toString().padStart(2, '0')}"
                        )
                        pinError -> stringResource(R.string.lock_wrong_pin)
                        biometricError != null -> stringResource(R.string.lock_use_pin_instead)
                        else -> stringResource(R.string.lock_enter_pin)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(sectionGap))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { index ->
                        key(index) {
                            val dotFilled = index < pin.length
                            val dotScale by animateFloatAsState(
                                targetValue = if (dotFilled) 1.2f else 1f,
                                animationSpec = tween(180),
                                label = "dotScale"
                            )
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 20.dp else 24.dp)
                                    .graphicsLayer {
                                        scaleX = dotScale
                                        scaleY = dotScale
                                    }
                                    .clip(CircleShape)
                                    .border(
                                        2.dp,
                                        LockRingGrey,
                                        CircleShape
                                    )
                                    .background(MaterialTheme.colorScheme.background)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(if (compact) 12.dp else 20.dp))
                // Fixed 4x3 keypad geometry, keyed by row/key identity so
                // recomposition can never duplicate, drop, or reshape a
                // slot (owner screenshot 2026-12-23 showed a build where
                // the biometric button repeated between rows and the
                // last row stretched into pills — this composition makes
                // that structurally impossible: rows contain keys only,
                // and the single biometric button lives below the pad).
                val keys = remember {
                    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
                }
                keys.chunked(3).forEach { rowKeys ->
                    key(rowKeys.joinToString(separator = ",")) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(keyGap),
                        modifier = Modifier.padding(vertical = rowVPadding)
                    ) {
                        rowKeys.forEach { key ->
                          androidx.compose.runtime.key(if (key.isEmpty()) "empty" else key) {
                            if (key.isEmpty()) {
                                // Empty slot keeps exact circle geometry.
                                Box(modifier = Modifier.size(keySize))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(keySize)
                                        .clip(CircleShape)
                                        .border(
                                            2.dp,
                                            LockRingGrey,
                                            CircleShape
                                        )
                                        .background(
                                            if (pressedKey == key) {
                                                MaterialTheme.colorScheme.onBackground
                                                    .copy(alpha = 0.18f)
                                            } else {
                                                Color.Transparent
                                            },
                                            CircleShape
                                        )
                                        .clickable(
                                            enabled = keypadEnabled,
                                            role = Role.Button,
                                            indication = null,
                                            interactionSource = keyInteractionSource
                                        ) {
                                        Haptics.keypadTick(context)
                                        pinError = false
                                        lockViewModel.clearBiometricError()
                                        pressedKey = key
                                        if (key == "<") {
                                            pin = pin.dropLast(1)
                                            scope.launch {
                                                delay(150L)
                                                if (pressedKey == key) pressedKey = null
                                            }
                                        } else if (pin.length < 4) {
                                            pin += key
                                            if (pin.length == 4) {
                                                // Last digit: let the press
                                                // effect (and 4th dot) show
                                                // before auto-submit runs.
                                                val typed = pin
                                                pinSubmitting = true
                                                scope.launch {
                                                    delay(150L)
                                                    if (pressedKey == key) pressedKey = null
                                                    if (!lockViewModel.checkPin(typed)) {
                                                        pin = ""
                                                        pinError = true
                                                        Haptics.wrongPin(context)
                                                    } else {
                                                        Haptics.confirm(context)
                                                    }
                                                    pinSubmitting = false
                                                }
                                            } else {
                                                scope.launch {
                                                    delay(150L)
                                                    if (pressedKey == key) pressedKey = null
                                                }
                                            }
                                        }
                                    }
                                    .testTag("lock_key_$key"),
                                contentAlignment = Alignment.Center
                            ) {
                                // Press glow: a soft radial halo while
                                // the key is held, on top of the fill.
                                if (pressedKey == key) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                brush = Brush.radialGradient(
                                                    0.0f to MaterialTheme.colorScheme.onBackground.copy(alpha = 0.20f),
                                                    1.0f to Color.Transparent
                                                ),
                                                shape = CircleShape
                                            )
                                    )
                                }
                                // Delete is a standard backspace mark,
                                // not a "<" glyph pretending to be one.
                                if (key == "<") {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = stringResource(R.string.lock_backspace_desc),
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                                    )
                                } else {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                          }
                        }
                    }
                    }
                }
                Spacer(modifier = Modifier.height(sectionGap))
                // Exactly one biometric button, below the keypad only.
                key("lock_biometric") {
                if (biometricEnabled && lockViewModel.biometricAvailable && !lockedOut) {
                    OutlinedButton(
                        onClick = {
                            (context as? FragmentActivity)?.let {
                                lockViewModel.requestBiometric(it) {
                                    Haptics.confirm(context)
                                }
                            }
                        },
                        modifier = Modifier.testTag("lock_biometric_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.lock_biometric_btn))
                    }
                    Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))
                }
                }
                emergencyResult?.let { result ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = result,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.lock_emergency_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        // Emergency options: three-dot overflow menu, top-right.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopEnd
        ) {
            Column {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        // Clear of the status bar (was 8dp from the
                        // screen edge, jammed into the status zone).
                        .statusBarsPadding()
                        .padding(top = 8.dp, end = 16.dp)
                        .testTag("lock_menu_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.lock_menu_desc),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                GrowMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    GrowMenuItem(
                        index = 0,
                        text = {
                            Text(
                                text = if (driveEmail != null) {
                                    stringResource(R.string.lock_emergency_drive_btn)
                                } else {
                                    stringResource(R.string.lock_emergency_drive_not_connected)
                                }
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            driveViewModel.syncNow()
                        },
                        enabled = driveEmail != null && !driveSyncing,
                        modifier = Modifier.testTag("lock_menu_drive")
                    )
                    GrowMenuItem(
                        index = 1,
                        text = { Text(text = stringResource(R.string.lock_emergency_local_btn)) },
                        onClick = {
                            menuExpanded = false
                            lockViewModel.emergencyExport()
                        },
                        enabled = !emergencyWorking,
                        modifier = Modifier.testTag("lock_menu_local")
                    )
                }
            }
        }
    }
}
}
