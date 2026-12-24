package com.glyph3a.aod

import com.glyph3a.aod.data.AodScheduleHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AodScheduleHelperTest {

    @Test
    fun `disabled schedule always returns false`() {
        val now = millisAt(23, 30)
        assertFalse(AodScheduleHelper.isWithinQuietWindow(now, false, 23, 0, 7, 0))
    }

    @Test
    fun `overnight quiet window 23_00 to 07_00 wraps across midnight`() {
        assertTrue(AodScheduleHelper.isWithinQuietWindow(millisAt(23, 0), true, 23, 0, 7, 0))
        assertTrue(AodScheduleHelper.isWithinQuietWindow(millisAt(2, 15), true, 23, 0, 7, 0))
        assertTrue(AodScheduleHelper.isWithinQuietWindow(millisAt(6, 59), true, 23, 0, 7, 0))
        assertFalse(AodScheduleHelper.isWithinQuietWindow(millisAt(7, 0), true, 23, 0, 7, 0))
        assertFalse(AodScheduleHelper.isWithinQuietWindow(millisAt(22, 59), true, 23, 0, 7, 0))
    }

    @Test
    fun `same day quiet window 13_00 to 15_30 matches strictly inside range`() {
        assertFalse(AodScheduleHelper.isWithinQuietWindow(millisAt(12, 59), true, 13, 0, 15, 30))
        assertTrue(AodScheduleHelper.isWithinQuietWindow(millisAt(13, 0), true, 13, 0, 15, 30))
        assertTrue(AodScheduleHelper.isWithinQuietWindow(millisAt(14, 45), true, 13, 0, 15, 30))
        assertFalse(AodScheduleHelper.isWithinQuietWindow(millisAt(15, 30), true, 13, 0, 15, 30))
    }

    @Test
    fun `equal start and end returns false`() {
        assertFalse(AodScheduleHelper.isWithinQuietWindow(millisAt(10, 0), true, 10, 0, 10, 0))
    }

    @Test
    fun `nextOccurrenceMs is always strictly in the future`() {
        val now = millisAt(23, 15)
        val next = AodScheduleHelper.nextOccurrenceMs(now, 23, 0)
        assertTrue(next > now)
    }

    private fun millisAt(hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
