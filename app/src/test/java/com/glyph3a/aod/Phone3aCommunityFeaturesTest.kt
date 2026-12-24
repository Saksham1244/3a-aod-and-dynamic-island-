package com.glyph3a.aod

import com.glyph3a.aod.data.AodAccentTheme
import com.glyph3a.aod.data.ClockStyle
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phone3aCommunityFeaturesTest {

    @Test
    fun `glyph torch illuminates all 36 LEDs uniformly`() {
        val frame = Phone3aGlyphLayout.computeTorchFrame(0.5f)
        assertEquals(36, frame.size)
        val expected = Phone3aGlyphLayout.MAX_BRIGHTNESS / 2
        assertTrue(frame.all { it == expected })
    }

    @Test
    fun `focus timer lights Zone C proportionally and anchors B_1`() {
        val half = Phone3aGlyphLayout.computeTimerFrame(remainingFraction = 0.5f, brightnessFraction = 1.0f)
        for (i in 0 until 10) {
            assertEquals(Phone3aGlyphLayout.MAX_BRIGHTNESS, half[Phone3aGlyphLayout.C_START + i])
        }
        for (i in 10 until 20) {
            assertEquals(0, half[Phone3aGlyphLayout.C_START + i])
        }
        assertTrue(half[Phone3aGlyphLayout.B_START] > 0)
    }

    @Test
    fun `essential reminder only drives Zone B segments`() {
        val frame = Phone3aGlyphLayout.computeEssentialReminderFrame(tick = 2, brightnessFraction = 1.0f)
        for (i in 0 until Phone3aGlyphLayout.B_START) {
            assertEquals(0, frame[i])
        }
        for (i in Phone3aGlyphLayout.B_START until Phone3aGlyphLayout.TOTAL_LEDS) {
            assertTrue(frame[i] > 0)
        }
    }

    @Test
    fun `thermal alert flashes Zone A and Zone B leaving Zone C off`() {
        val frame = Phone3aGlyphLayout.computeThermalAlertFrame(tick = 0, brightnessFraction = 1.0f)
        for (i in 0 until Phone3aGlyphLayout.C_COUNT) {
            assertEquals(0, frame[i])
        }
        for (i in Phone3aGlyphLayout.A_START until Phone3aGlyphLayout.TOTAL_LEDS) {
            assertEquals(Phone3aGlyphLayout.MAX_BRIGHTNESS, frame[i])
        }
    }

    @Test
    fun `all 6 AOD clock designs and 5 accent themes are available`() {
        assertEquals(6, ClockStyle.entries.size)
        assertEquals(5, AodAccentTheme.entries.size)
        assertTrue(ClockStyle.entries.contains(ClockStyle.GLYPH_ORBIT_RING))
        assertTrue(ClockStyle.entries.contains(ClockStyle.STACKED_EDITORIAL))
        assertTrue(ClockStyle.entries.contains(ClockStyle.DOT_HORIZON))
    }
}
