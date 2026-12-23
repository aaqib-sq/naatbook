package com.aistudio.mynaatnotebook.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Theme-aware secondary text color. Resolves to [HighContrastGray] in dark
 * theme and [HighContrastGrayLight] in light theme (the dark value alone
 * failed WCAG AA small-text contrast on white).
 */
private val LocalSecondaryText = staticCompositionLocalOf { HighContrastGray }
private val LocalDestructiveText = staticCompositionLocalOf { HighContrastRed }
private val LocalSearchHighlight = staticCompositionLocalOf { SearchHighlightBlueDark }

@Composable
fun secondaryTextColor(): Color = LocalSecondaryText.current

@Composable
fun destructiveTextColor(): Color = LocalDestructiveText.current

@Composable
fun searchHighlightColor(): Color = LocalSearchHighlight.current

private val DarkColorScheme = darkColorScheme(
    primary = DarkText,
    onPrimary = DarkBg,
    primaryContainer = DarkContainerHighest,
    onPrimaryContainer = DarkText,
    secondary = DarkAccent,
    onSecondary = DarkBg,
    secondaryContainer = DarkContainerHighest,
    onSecondaryContainer = DarkText,
    tertiary = DarkAccent,
    onTertiary = DarkBg,
    tertiaryContainer = DarkContainerHighest,
    onTertiaryContainer = DarkText,
    error = HighContrastRed,
    onError = DarkBg,
    errorContainer = DarkContainerHigh,
    onErrorContainer = HighContrastRed,
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkBg,
    onSurface = DarkText,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkAccent,
    outline = DarkBorder,
    outlineVariant = DarkBorderVariant,
    // Tonal elevation must not wash surfaces toward white (primary):
    // tint stays the ground itself, so raised sheets keep the ladder.
    surfaceTint = DarkBg,
    // Audit 04 H1/M1/M2: pin every tonal role Material3 would otherwise
    // fill with its purple-grey defaults (dialogs = surfaceContainerHigh,
    // menus = surfaceContainer, snackbar/hint = inverseSurface).
    // surfaceContainer uses DarkContainerHigh (#090909) so GrowMenu separates
    // clearly from #0E0E0E cards (I2).
    surfaceContainerLowest = DarkContainerLowest,
    surfaceContainerLow = DarkContainerLow,
    surfaceContainer = DarkContainerHigh,
    surfaceContainerHigh = DarkContainerHigh,
    surfaceContainerHighest = DarkContainerHighest,
    surfaceDim = DarkDim,
    surfaceBright = DarkBright,
    inverseSurface = DarkAccent,
    inverseOnSurface = DarkSurface,
    inversePrimary = DarkBg
)

private val LightColorScheme = lightColorScheme(
    primary = LightText,
    onPrimary = LightBg,
    primaryContainer = LightContainerHigh,
    onPrimaryContainer = LightText,
    secondary = LightAccent,
    onSecondary = LightBg,
    secondaryContainer = LightContainerHigh,
    onSecondaryContainer = LightText,
    tertiary = LightAccent,
    onTertiary = LightBg,
    tertiaryContainer = LightContainerHigh,
    onTertiaryContainer = LightText,
    error = HighContrastRedLight,
    onError = LightBg,
    errorContainer = LightContainerHigh,
    onErrorContainer = HighContrastRedLight,
    background = LightBg,
    onBackground = LightText,
    surface = LightBg,
    onSurface = LightText,
    surfaceVariant = LightSurface,
    onSurfaceVariant = LightAccent,
    outline = LightBorder,
    outlineVariant = LightBorderVariant,
    surfaceTint = LightBg,
    // Audit 04 H1/M1/M2: same pinning as the dark scheme — neutral greys
    // only, so dialogs, menus and the snackbar stay monochrome.
    surfaceContainerLowest = LightBg,
    surfaceContainerLow = LightContainerLow,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = LightContainerHighest,
    surfaceDim = LightContainerHighest,
    surfaceBright = LightBg,
    inverseSurface = LightAccent,
    inverseOnSurface = LightBg,
    inversePrimary = LightBg
)

/**
 * One corner-radius scale for the whole app (audit: radii were a mix of
 * 12/16/18/24dp chosen per screen, so nothing quite matched). Cards use
 * medium (16dp), sheets/dialogs/floating pills use large (24dp), chips
 * and small tiles use small (12dp). Pills that are fully round keep
 * CircleShape / RoundedCornerShape(50) at the call site.
 */
val NaatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val target = if (darkTheme) DarkColorScheme else LightColorScheme
    // Theme switch crossfades (jerk audit 2026-12-21): flipping
    // White/Black/System used to repaint every surface in one frame.
    // Each role tweens 260ms; first composition starts AT the target,
    // so cold start never animates. Reduced-motion (animator scale 0)
    // is honoured by the platform tween clock itself.
    val colorScheme = animatedColorScheme(target)
    val secondaryText by animateColorAsState(
        targetValue = if (darkTheme) HighContrastGray else HighContrastGrayLight,
        animationSpec = tween(durationMillis = 260),
        label = "secondary_text"
    )
    val destructiveText by animateColorAsState(
        targetValue = if (darkTheme) HighContrastRed else HighContrastRedLight,
        animationSpec = tween(durationMillis = 260),
        label = "destructive_text"
    )
    val searchHighlight by animateColorAsState(
        targetValue = if (darkTheme) SearchHighlightBlueDark else SearchHighlightBlueLight,
        animationSpec = tween(durationMillis = 260),
        label = "search_highlight"
    )

    CompositionLocalProvider(
        LocalSecondaryText provides secondaryText,
        LocalDestructiveText provides destructiveText,
        LocalSearchHighlight provides searchHighlight
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = NaatShapes,
            content = content
        )
    }
}

/** Every role of [target], tweened from the currently shown scheme. */
@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    @Composable
    fun role(color: Color, label: String): Color {
        val animated by animateColorAsState(
            targetValue = color,
            animationSpec = tween(durationMillis = 260),
            label = label
        )
        return animated
    }
    return target.copy(
        primary = role(target.primary, "primary"),
        onPrimary = role(target.onPrimary, "onPrimary"),
        primaryContainer = role(target.primaryContainer, "primaryContainer"),
        onPrimaryContainer = role(target.onPrimaryContainer, "onPrimaryContainer"),
        secondary = role(target.secondary, "secondary"),
        onSecondary = role(target.onSecondary, "onSecondary"),
        secondaryContainer = role(target.secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = role(target.onSecondaryContainer, "onSecondaryContainer"),
        tertiary = role(target.tertiary, "tertiary"),
        onTertiary = role(target.onTertiary, "onTertiary"),
        tertiaryContainer = role(target.tertiaryContainer, "tertiaryContainer"),
        onTertiaryContainer = role(target.onTertiaryContainer, "onTertiaryContainer"),
        error = role(target.error, "error"),
        onError = role(target.onError, "onError"),
        errorContainer = role(target.errorContainer, "errorContainer"),
        onErrorContainer = role(target.onErrorContainer, "onErrorContainer"),
        background = role(target.background, "background"),
        onBackground = role(target.onBackground, "onBackground"),
        surface = role(target.surface, "surface"),
        onSurface = role(target.onSurface, "onSurface"),
        surfaceVariant = role(target.surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = role(target.onSurfaceVariant, "onSurfaceVariant"),
        outline = role(target.outline, "outline"),
        outlineVariant = role(target.outlineVariant, "outlineVariant"),
        surfaceTint = role(target.surfaceTint, "surfaceTint"),
        surfaceContainerLowest = role(target.surfaceContainerLowest, "containerLowest"),
        surfaceContainerLow = role(target.surfaceContainerLow, "containerLow"),
        surfaceContainer = role(target.surfaceContainer, "container"),
        surfaceContainerHigh = role(target.surfaceContainerHigh, "containerHigh"),
        surfaceContainerHighest = role(target.surfaceContainerHighest, "containerHighest"),
        surfaceDim = role(target.surfaceDim, "surfaceDim"),
        surfaceBright = role(target.surfaceBright, "surfaceBright"),
        inverseSurface = role(target.inverseSurface, "inverseSurface"),
        inverseOnSurface = role(target.inverseOnSurface, "inverseOnSurface"),
        inversePrimary = role(target.inversePrimary, "inversePrimary")
    )
}
