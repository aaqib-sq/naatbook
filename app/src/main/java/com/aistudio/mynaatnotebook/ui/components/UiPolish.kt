package com.aistudio.mynaatnotebook.ui.components

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Shared premium-feel primitives (UI/UX audit 2026-12-19, owner-approved
 * branch 2026-12-21): one press response, one flat outline, one floating
 * chrome surface — so every tappable thing answers a tap the same way
 * instead of each screen inventing (or forgetting) its own feedback.
 *
 * Glass order (owner, device test 2026-12-21): the glass look stays
 * ONLY on the search bar. Everywhere else there is no translucency, no
 * gradient light edge and no sheen — solid opaque fills with a plain
 * flat 1dp outline. The first removal round only made the fill solid
 * and kept the gradient edge, which still read as glass on device;
 * this round removes the edge gradient and sheen too. Search keeps
 * its gradient edge via [searchGlassBorder], values unchanged.
 */

private fun readReducedMotion(context: android.content.Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
} catch (_: Exception) {
    false
}

/** True when the system animator duration scale is 0; updates live when toggled (B64). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(readReducedMotion(context)) }
    DisposableEffect(context) {
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readReducedMotion(context)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(uri, false, observer)
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }
    return reduced
}

/** Shared selected-row wash: 16% on dark cards, 8% on light cards (I16). */
@Composable
fun selectedRowAlpha(): Float =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.16f else 0.08f

/**
 * Spring shrink while pressed. Pair with
 * `clickable(interactionSource = source, indication = ripple())` using
 * the same [interactionSource], after clipping to the element's shape
 * so the ripple never spills past the rounded corners.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = 0.65f,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Plain flat 1dp outline for cards and floating surfaces. No gradient,
 * no light edge — the owner ordered every glass cue removed outside
 * the search bar (device test 2026-12-21), and the top-edge gradient
 * was exactly what still read as glass after the fill went solid.
 * Layer separation comes from the surface ladder in the theme.
 */
@Composable
fun Modifier.flatBorder(shape: Shape): Modifier {
    return this.border(
        width = 1.dp,
        color = MaterialTheme.colorScheme.outline,
        shape = shape
    )
}

/**
 * The search bar's glass edge — the ONE place the owner kept the glass
 * look (2026-12-21): light catches the top edge and fades down the
 * sides. Values are exactly what the old shared depth border used, so
 * the search entry pill and search field render unchanged.
 */
@Composable
fun Modifier.searchGlassBorder(shape: Shape): Modifier {
    val onBackground = MaterialTheme.colorScheme.onBackground
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val topAlpha = if (dark) 0.30f else 0.16f
    val bottomAlpha = if (dark) 0.08f else 0.05f
    return this.border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                onBackground.copy(alpha = topAlpha),
                onBackground.copy(alpha = bottomAlpha)
            )
        ),
        shape = shape
    )
}

/**
 * Floating chrome surface: SOLID opaque raised fill, plain flat
 * outline and a modest plain shadow. No glass anywhere here — no
 * translucency, no gradient edge (owner order after device test
 * 2026-12-21; only the search bar keeps its glass look). Content
 * must be clipped by the caller only if it can overflow; this
 * modifier already clips to [shape].
 */
@Composable
fun Modifier.floatingChrome(shape: Shape): Modifier {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    return this
        .shadow(
            elevation = 6.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.20f),
            spotColor = Color.Black.copy(alpha = 0.20f)
        )
        .clip(shape)
        .background(container)
        .flatBorder(shape)
}

/**
 * A tile that sits ON a card (icon discs, settings icon wells) must be
 * one step RAISED from the card, never sunk into it: lighter charcoal
 * on dark cards, plain white on light grey cards. The old treatment
 * (surfaceVariant on a surfaceVariant card, or a dark alpha wash)
 * inverted the depth — raised things looked recessed (audit finding).
 */
@Composable
fun raisedTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background.luminance() < 0.5f) {
        scheme.surfaceContainerHighest
    } else {
        scheme.background
    }
}
