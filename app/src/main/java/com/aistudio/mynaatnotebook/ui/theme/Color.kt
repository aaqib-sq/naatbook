package com.aistudio.mynaatnotebook.ui.theme

import androidx.compose.ui.graphics.Color

// Light Colors (Total White Mode)
val LightBg = Color(0xFFFFFFFF)
val LightText = Color(0xFF000000)
val LightAccent = Color(0xFF121212)
val LightSurface = Color(0xFFF4F4F4)
val LightBorder = Color(0xFFB5B5B5)
val LightBorderVariant = Color(0xFFD0D0D0)

// Container steps (audit 04): Material3's default surfaceContainer* and
// inverseSurface roles carry a purple/warm-grey tint that broke the
// monochrome identity in dialogs, menus and the snackbar. These neutral
// greys are the theme's own container ladder in both modes.
// Depth ladder (UI/UX audit 2026-12-19): the old steps sat so close
// together (#000/#0A0A0A/#121212/#1A1A1A in dark) that cards dissolved
// into the background and only the 1dp border did any separating.
// Steps are now wide enough to read as layers at a glance:
// background -> card (surfaceVariant) -> raised -> floating.
val LightContainerLow = Color(0xFFF7F7F7)
val LightContainer = Color(0xFFECECEC)
val LightContainerHigh = Color(0xFFE2E2E2)
val LightContainerHighest = Color(0xFFD6D6D6)
val DarkContainerLow = Color(0xFF151515)
val DarkContainerHigh = Color(0xFF090909)
val DarkContainerHighest = Color(0xFF303030)
val DarkBright = Color(0xFF3A3A3A)

// Dark Colors — DARK GREY (owner verdict 2026-12-21: grey ground is
// better than pure black, keep it; but ground/cards/buttons merged
// into one another, so the steps were widened the same night).
// GROUND is a clearly lighter dark grey #1E1E1E, boxes/menus/pills
// stay near-black and DARKER than the ground (#0E0E0E cards,
// #090909 floating/dialogs — a 16-21 level step instead of the old
// 8), flat outline #4D4D4D keeps every edge reading at a glance,
// and raised tiles / selected states sit one clear step ABOVE the
// ground (#303030, bright #3A3A3A) so they never sink into a card.
// Still monochrome, still no glass outside the search bar.
val DarkBg = Color(0xFF1E1E1E)
val DarkText = Color(0xFFFFFFFF)
val DarkAccent = Color(0xFFE5E5E5)
val DarkSurface = Color(0xFF0E0E0E)
val DarkBorder = Color(0xFF4D4D4D)
val DarkBorderVariant = Color(0xFF333333)
val DarkContainerLowest = Color(0xFF060606)
val DarkDim = Color(0xFF171717)

// Favorite tint and destructive red (same red hue; darker step on light
// surfaces so text/icons pass WCAG AA contrast — B13).
val HighContrastRed = Color(0xFFFF3B30)
val HighContrastRedLight = Color(0xFFC60013)

// Search highlight (owner-chosen 2026-11-12): Brandeis Blue hue.
// Slightly deeper on light (#005AD1, 5.6:1 on #F4F4F4) and brighter on dark
// (#3D94FF, 5.5:1 on #1E1E1E) so matches stay AA-legible in both themes (B13).
val SearchHighlightBlue = Color(0xFF0074FF)
val SearchHighlightBlueLight = Color(0xFF005AD1)
val SearchHighlightBlueDark = Color(0xFF3D94FF)

// Secondary text: theme-aware. The single dark value (#8E8E93) passed on
// black but failed AA on white, so light theme gets a darker step while
// dark keeps the original. Use secondaryTextColor() at call sites.
val HighContrastGray = Color(0xFF8E8E93)
val HighContrastGrayLight = Color(0xFF636366)
