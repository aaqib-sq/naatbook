package com.aistudio.mynaatnotebook.ui.components

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.aistudio.mynaatnotebook.ui.reader.sliderFraction
import com.aistudio.mynaatnotebook.ui.reader.sliderStepIndex
import com.aistudio.mynaatnotebook.ui.reader.sliderThumbGrabbed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure math behind the effect slider and grow menu (2026-12-21). */
class EffectComponentsTest {

    @Test
    fun sliderFractionClamps() {
        assertEquals(0f, sliderFraction(-50f, 200), 0.001f)
        assertEquals(0.5f, sliderFraction(100f, 200), 0.001f)
        assertEquals(1f, sliderFraction(999f, 200), 0.001f)
        assertEquals(0f, sliderFraction(10f, 0), 0.001f)
    }

    @Test
    fun sliderStepIndexSteps() {
        assertEquals(0, sliderStepIndex(0f, 24))
        assertEquals(12, sliderStepIndex(0.5f, 24))
        assertEquals(24, sliderStepIndex(1f, 24))
        assertEquals(0, sliderStepIndex(0.9f, 0))
    }

    @Test
    fun sliderThumbGrabZone() {
        // width 400, thumb 60 wide, grab zone 96: fraction 0.5 -> centre 200.
        assertTrue(sliderThumbGrabbed(200f, 400, 0.5f, 60f, 96f))
        assertTrue(sliderThumbGrabbed(152f, 400, 0.5f, 60f, 96f))
        assertTrue(sliderThumbGrabbed(248f, 400, 0.5f, 60f, 96f))
        // Track taps away from the thumb must not grab (scroll jump bug).
        assertFalse(sliderThumbGrabbed(151f, 400, 0.5f, 60f, 96f))
        assertFalse(sliderThumbGrabbed(400f, 400, 0.5f, 60f, 96f))
        assertFalse(sliderThumbGrabbed(0f, 400, 0.5f, 60f, 96f))
        // Ends: centre clamps inside, grab still works at the edge.
        assertTrue(sliderThumbGrabbed(0f, 400, 0f, 60f, 96f))
        assertTrue(sliderThumbGrabbed(400f, 400, 1f, 60f, 96f))
        assertFalse(sliderThumbGrabbed(200f, 0, 0.5f, 60f, 96f))
    }

    @Test
    fun menuBelowAnchorRightAligned() {
        // Button top-right; plenty of room below. The menu covers the
        // button it grows from: top edges aligned, origin at the
        // button centre, start scale = button size / menu size.
        val p = growMenuPlacement(
            anchor = IntRect(900, 100, 1000, 200),
            window = IntSize(1080, 2400),
            content = IntSize(600, 500),
            marginPx = 24
        )
        assertTrue(p.below)
        assertEquals(100, p.offset.y) // top edge on the button top edge
        assertEquals(400, p.offset.x) // right edge aligned to anchor
        assertEquals(0.1f, p.originY, 0.001f) // button centre: (150-100)/500
        assertTrue(p.originX in 0.8f..1f)
        assertEquals(0.22f, p.startScaleX, 0.001f) // 100/600 clamped up
        assertEquals(100f / 500f, p.startScaleY, 0.001f)
    }

    @Test
    fun menuFlipsAboveNearBottom() {
        // Player menu button near the bottom pill: menu grows upward,
        // bottom edge on the button bottom edge.
        val p = growMenuPlacement(
            anchor = IntRect(900, 2200, 1000, 2300),
            window = IntSize(1080, 2400),
            content = IntSize(600, 400),
            marginPx = 24
        )
        assertFalse(p.below)
        assertEquals(1900, p.offset.y) // 2300 - 400
        assertEquals(0.875f, p.originY, 0.001f) // button centre: (2250-1900)/400
    }

    @Test
    fun menuStartScaleClampsForWideMenus() {
        // A wide menu on a small button must not start as a sliver.
        val p = growMenuPlacement(
            anchor = IntRect(900, 100, 948, 148),
            window = IntSize(1080, 2400),
            content = IntSize(840, 900),
            marginPx = 24
        )
        assertEquals(0.22f, p.startScaleX, 0.001f)
        assertEquals(0.16f, p.startScaleY, 0.001f)
    }

    @Test
    fun menuClampsInsideWindow() {
        val p = growMenuPlacement(
            anchor = IntRect(0, 100, 100, 200),
            window = IntSize(1080, 2400),
            content = IntSize(600, 500),
            marginPx = 24
        )
        assertEquals(24, p.offset.x)
        assertTrue(p.offset.y >= 24)
    }
}
