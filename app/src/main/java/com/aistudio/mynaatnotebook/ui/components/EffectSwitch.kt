package com.aistudio.mynaatnotebook.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.aistudio.mynaatnotebook.util.Haptics
import kotlin.math.abs

/**
 * Switch with the liquid-switch EFFECT and no glass material (owner
 * pick 2026-12-21): the stock switch jerked with no animation; here
 * the knob springs across with a slight bounce and swells wider and
 * taller mid-crossing, then settles — solid monochrome fills, flat
 * outline, no translucency or sheen.
 *
 * State grammar without colour: ON = light track with a dark knob,
 * OFF = grey track with a light knob (inverted in light theme by the
 * same theme roles). The knob always follows the [checked] prop, so a
 * switch whose change is refused (app-lock PIN gate) springs back
 * instead of lying. Tap toggles; drag/flick across also works.
 */
@Composable
fun EffectSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val touchSlop = LocalViewConfiguration.current.touchSlop
    // While dragging, the knob follows the finger (0..1); otherwise it
    // springs to the checked side.
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dragMoved by remember { mutableFloatStateOf(0f) }
    val target = dragFraction ?: if (checked) 1f else 0f
    val position by animateFloatAsState(
        targetValue = target,
        animationSpec = when {
            reducedMotion -> tween(durationMillis = 0)
            dragFraction != null -> tween(durationMillis = 0)
            else -> spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
        },
        label = "switch_position"
    )
    // Swell peaks mid-crossing, zero at both ends.
    val swell = if (reducedMotion) 0f else {
        val p = position.coerceIn(0f, 1f)
        1f - abs(2f * p - 1f)
    }
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "switch_track"
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.background
        } else {
            MaterialTheme.colorScheme.onBackground
        },
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 180),
        label = "switch_knob"
    )
    val density = LocalDensity.current
    val travelPx = with(density) { 24.dp.toPx() }
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier
            .size(width = 56.dp, height = 48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                if (!enabled) {
                    disabled()
                } else {
                    onClick {
                        Haptics.tapTick(context)
                        currentOnChange(!currentChecked)
                        true
                    }
                }
            }
            .pointerInput(enabled, touchSlop) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragMoved = 0f
                    var lastX = down.position.x
                    val startFraction = if (currentChecked) 1f else 0f
                    val completed = drag(down.id) { change ->
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        dragMoved += abs(dx)
                        if (dragMoved > touchSlop) {
                            val base = dragFraction ?: startFraction
                            dragFraction = (base + dx / travelPx).coerceIn(0f, 1f)
                        }
                        change.consume()
                    }
                    val endFraction = dragFraction
                    dragFraction = null
                    if (!completed) return@awaitEachGesture
                    if (dragMoved <= touchSlop) {
                        Haptics.tapTick(context)
                        currentOnChange(!currentChecked)
                    } else if (endFraction != null) {
                        val want = endFraction > 0.5f
                        if (want != currentChecked) {
                            Haptics.tapTick(context)
                            currentOnChange(want)
                        }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(shape)
                .background(trackColor)
                .flatBorder(shape)
        )
        Box(
            Modifier
                .offset {
                    IntOffset(
                        x = (4.dp.toPx() + position.coerceIn(0f, 1f) * travelPx).toInt(),
                        y = 0
                    )
                }
                .size(
                    width = lerp(24f, 36f, swell).dp,
                    height = lerp(24f, 28f, swell).dp
                )
                .shadow(
                    elevation = 3.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.20f),
                    spotColor = Color.Black.copy(alpha = 0.20f)
                )
                .clip(shape)
                .background(knobColor)
                .flatBorder(shape)
        )
    }
}
