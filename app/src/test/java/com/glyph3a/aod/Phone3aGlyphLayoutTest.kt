package com.glyph3a.aod

import com.glyph3a.aod.data.GlyphBatteryStyle
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phone3aGlyphLayoutTest {

    @Test
    fun `frame always has exactly 36 LEDs matching Nothing Phone 3a`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 50,
            isCharging = false,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.C_ARC_ONLY,
            brightnessFraction = 1.0f,
            notifyZoneB = true,
            lowBatteryAlert = true
        )
        assertEquals(36, frame.size)
    }

    @Test
    fun `zero percent leaves battery LEDs off when not charging`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 0,
            isCharging = false,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.C_ARC_ONLY,
            brightnessFraction = 1.0f,
            notifyZoneB = false,
            lowBatteryAlert = false
        )
        assertTrue(frame.all { it == 0 })
    }

    @Test
    fun `one percent visibly lights first C segment`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 1,
            isCharging = false,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.C_ARC_ONLY,
            brightnessFraction = 1.0f,
            notifyZoneB = false,
            lowBatteryAlert = false
        )
        assertTrue("First C segment should be lit for 1%", frame[Phone3aGlyphLayout.C_START] > 0)
        assertEquals(0, frame[Phone3aGlyphLayout.C_START + 1])
    }

    @Test
    fun `50 percent lights first 10 of 20 C segments in C_ARC_ONLY mode`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 50,
            isCharging = false,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.C_ARC_ONLY,
            brightnessFraction = 1.0f,
            notifyZoneB = false,
            lowBatteryAlert = false
        )
        for (i in 0 until 10) {
            assertEquals(Phone3aGlyphLayout.MAX_BRIGHTNESS, frame[Phone3aGlyphLayout.C_START + i])
        }
        for (i in 10 until 20) {
            assertEquals(0, frame[Phone3aGlyphLayout.C_START + i])
        }
        // A and B stay off in C_ARC_ONLY
        for (i in Phone3aGlyphLayout.A_START until Phone3aGlyphLayout.TOTAL_LEDS) {
            assertEquals(0, frame[i])
        }
    }

    @Test
    fun `100 percent fills all 20 C segments`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 100,
            isCharging = false,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.C_ARC_ONLY,
            brightnessFraction = 0.5f,
            notifyZoneB = false,
            lowBatteryAlert = false
        )
        val expected = Phone3aGlyphLayout.MAX_BRIGHTNESS / 2
        for (i in 0 until 20) {
            assertEquals(expected, frame[Phone3aGlyphLayout.C_START + i])
        }
    }

    @Test
    fun `hybrid gauge pulses Zone B when unread notifications exist`() {
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 75,
            isCharging = false,
            hasUnreadNotifications = true,
            style = GlyphBatteryStyle.FULL_36_GAUGE,
            brightnessFraction = 1.0f,
            notifyZoneB = true,
            lowBatteryAlert = true,
            animationTick = 1
        )
        for (i in 0 until Phone3aGlyphLayout.B_COUNT) {
            assertTrue(
                "Zone B segment $i should light up for unread notifications",
                frame[Phone3aGlyphLayout.B_START + i] > 0
            )
        }
    }

    @Test
    fun `hybrid gauge drives Zone A wave while charging`() {
        val tick0 = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 40,
            isCharging = true,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.FULL_36_GAUGE,
            brightnessFraction = 1.0f,
            notifyZoneB = false,
            lowBatteryAlert = true,
            animationTick = 0
        )
        val tick1 = Phone3aGlyphLayout.computeBatteryFrame(
            percent = 40,
            isCharging = true,
            hasUnreadNotifications = false,
            style = GlyphBatteryStyle.FULL_36_GAUGE,
            brightnessFraction = 1.0f,
            notifyZoneB = false,
            lowBatteryAlert = true,
            animationTick = 1
        )
        val aSlice0 = tick0.slice(Phone3aGlyphLayout.A_START until Phone3aGlyphLayout.B_START)
        val aSlice1 = tick1.slice(Phone3aGlyphLayout.A_START until Phone3aGlyphLayout.B_START)
        assertTrue(aSlice0.any { it == Phone3aGlyphLayout.MAX_BRIGHTNESS })
        assertTrue(aSlice0 != aSlice1)
    }

    @Test
    fun `zone test ALL_OFF returns zeroed frame`() {
        val off = Phone3aGlyphLayout.computeZoneTestFrame(
            Phone3aGlyphLayout.GlyphZoneTest.ALL_OFF,
            tick = 5,
            brightnessFraction = 1.0f
        )
        assertTrue(off.all { it == 0 })
    }
}
