package com.aistudio.mynaatnotebook.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/**
 * Menu that GROWS out of its button (owner pick 2026-12-21, from the
 * liquid-glass menu reference) — effect only, no glass material: the
 * surface is a solid monochrome fill with a plain flat outline, exactly
 * like every other surface outside the search bar.
 *
 * Faithfulness fix (owner device report, same night): the first round
 * was a big popup scaling up from below the button. Now the button
 * itself becomes the menu — the box is placed OVER the button (its
 * top edge on the button's top edge when opening downward, its
 * bottom edge on the button's bottom edge when opening upward), it
 * starts at roughly the button's own size (per-axis start scale =
 * button size / menu size) with the transform origin at the button's
 * centre, and springs to a COMPACT menu: content-width within
 * 168-280dp, 44dp rows, 28dp corners, icon+label rows. Items settle
 * in staggered as it grows; closing shrinks back into the button.
 * Reduced motion = plain fade, no growth.
 *
 * Drop-in placement: put it inside the same Box as the anchor button,
 * exactly where DropdownMenu used to sit.
 */

/** Pure placement math, unit-tested: where the menu lands, which
 *  point it grows from, and how small it starts (button-sized).
 *  Prefers opening downward over the anchor, flips upward when there
 *  is not enough room, right-aligns to the anchor and clamps inside
 *  the window with [marginPx] to spare. */
internal data class GrowMenuPlacement(
    val offset: IntOffset,
    val originX: Float,
    val originY: Float,
    val below: Boolean,
    val startScaleX: Float,
    val startScaleY: Float
)

internal fun growMenuPlacement(
    anchor: IntRect,
    window: IntSize,
    content: IntSize,
    marginPx: Int
): GrowMenuPlacement {
    val spaceBelow = window.height - anchor.top - marginPx
    val spaceAbove = anchor.bottom - marginPx
    val below = content.height <= spaceBelow || spaceBelow >= spaceAbove
    // The menu covers the button it grows from: top edges aligned
    // opening down, bottom edges aligned opening up.
    val y = if (below) {
        anchor.top
    } else {
        anchor.bottom - content.height
    }.coerceIn(marginPx, maxOf(marginPx, window.height - content.height - marginPx))
    val x = (anchor.right - content.width)
        .coerceIn(marginPx, maxOf(marginPx, window.width - content.width - marginPx))
    val originX = if (content.width > 0) {
        ((anchor.center.x - x).toFloat() / content.width).coerceIn(0f, 1f)
    } else {
        1f
    }
    val originY = if (content.height > 0) {
        ((anchor.center.y - y).toFloat() / content.height).coerceIn(0f, 1f)
    } else {
        0f
    }
    return GrowMenuPlacement(
        offset = IntOffset(x, y),
        originX = originX,
        originY = originY,
        below = below,
        // Start at the button's own size, clamped so a wide menu on a
        // small button still reads as a box, not a sliver.
        startScaleX = if (content.width > 0) {
            (anchor.width.toFloat() / content.width).coerceIn(0.22f, 0.65f)
        } else {
            0.4f
        },
        startScaleY = if (content.height > 0) {
            (anchor.height.toFloat() / content.height).coerceIn(0.16f, 0.55f)
        } else {
            0.3f
        }
    )
}

@Composable
fun GrowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    // Keep the popup composed through the shrink-back exit.
    var rendered by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            rendered = true
        } else if (rendered) {
            delay(if (reducedMotion) 90L else 170L)
            rendered = false
        }
    }
    if (!rendered) return

    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = when {
            reducedMotion -> tween(durationMillis = 90)
            expanded -> spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            )
            else -> tween(durationMillis = 150)
        },
        label = "grow_menu"
    )

    val density = LocalDensity.current
    val marginPx = with(density) { 8.dp.roundToPx() }
    // Origin and start scale are decided by the position provider (it
    // knows the anchor); they are read during layout, after the
    // provider has run.
    var placement by remember { mutableStateOf<GrowMenuPlacement?>(null) }
    val provider = remember(marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val next = growMenuPlacement(
                    anchorBounds, windowSize, popupContentSize, marginPx
                )
                if (next != placement) placement = next
                return next.offset
            }
        }
    }

    val shape = RoundedCornerShape(28.dp)
    val maxHeight = (LocalConfiguration.current.screenHeightDp - 32).dp
    Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = false
        )
    ) {
        val startX = placement?.startScaleX ?: 0.4f
        val startY = placement?.startScaleY ?: 0.3f
        val scaleX = if (reducedMotion) 1f else startX + (1f - startX) * progress
        val scaleY = if (reducedMotion) 1f else startY + (1f - startY) * progress
        Column(
            modifier = modifier
                .widthIn(min = 168.dp, max = 280.dp)
                .heightIn(max = maxHeight)
                .graphicsLayer {
                    this.scaleX = scaleX
                    this.scaleY = scaleY
                    alpha = progress.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(
                        placement?.originX ?: 1f,
                        placement?.originY ?: 0f
                    )
                }
                .shadow(
                    elevation = 8.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.20f),
                    spotColor = Color.Black.copy(alpha = 0.20f)
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .flatBorder(shape)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            content = content
        )
    }
}

/**
 * One compact menu row: 44dp tall, 20dp icon slot, body-medium label
 * (the reference menu's proportions — the first round's 48dp rows,
 * 16dp side padding and body-large text made every menu feel
 * swollen). [index] staggers the settle-in (0, 1, 2, ... in visual
 * order); conditional rows just keep their natural number.
 */
@Composable
fun GrowMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = 0,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val reducedMotion = rememberReducedMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val settle by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = 160, delayMillis = index * 20)
        },
        label = "grow_menu_item"
    )
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .alpha((if (enabled) 1f else 0.38f) * settle)
            .offset(y = ((1f - settle) * 4).dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) { leadingIcon() }
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.bodyMedium
            ) { text() }
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            trailingIcon()
        }
    }
}
