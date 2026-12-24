package com.glyph3a.aod

import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.ChargeLimitCap
import com.glyph3a.aod.data.ChargePlanStatus
import com.glyph3a.aod.data.ChargePlannerEngine
import com.glyph3a.aod.data.ChargePlugType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargePlannerEngineTest {

    @Test
    fun `nextTargetEpochMs rolls to next day when time already passed today`() {
        val now = 1_700_000_000_000L
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val pastHour = (cal.get(java.util.Calendar.HOUR_OF_DAY) + 23) % 24
        val nextTarget = ChargePlannerEngine.nextTargetEpochMs(now, pastHour, 0)
        assertTrue("Target timestamp must be strictly in the future", nextTarget > now)
        assertTrue("Target timestamp should be within 24 hours", nextTarget - now <= 24 * 60 * 60_000L)
    }

    @Test
    fun `reaching 80 percent cap while charging triggers AT_CAP_UNPLUG`() {
        val battery = BatterySnapshot(
            percent = 80,
            isCharging = true,
            plugType = ChargePlugType.AC,
            maxChargingWatts = 50f
        )
        val now = 1_700_000_000_000L
        val plan = ChargePlannerEngine.computePlan(
            battery = battery,
            cap = ChargeLimitCap.CAP_80,
            targetTimeEnabled = false,
            targetReadyEpochMs = now + 3_600_000L,
            nowMs = now
        )
        assertEquals(ChargePlanStatus.AT_CAP_UNPLUG, plan.status)
    }

    @Test
    fun `plugged in 6 hours early at 50W triggers WILL_FINISH_EARLY`() {
        val battery = BatterySnapshot(
            percent = 40,
            isCharging = true,
            plugType = ChargePlugType.AC,
            maxChargingWatts = 50f
        )
        val now = 1_700_000_000_000L
        val target6HoursLater = now + 6 * 60 * 60_000L
        val plan = ChargePlannerEngine.computePlan(
            battery = battery,
            cap = ChargeLimitCap.OFF,
            targetTimeEnabled = true,
            targetReadyEpochMs = target6HoursLater,
            nowMs = now
        )
        assertEquals(ChargePlanStatus.WILL_FINISH_EARLY, plan.status)
        assertTrue("Should warn it finishes well over 4 hours early", plan.minutesEarly > 240)
        assertTrue("Recommended plug-in time should be later than now", plan.recommendedPlugInEpochMs > now)
    }

    @Test
    fun `unplugged with 6 hours until target computes PLUG_IN_LATER window`() {
        val battery = BatterySnapshot(
            percent = 50,
            isCharging = false,
            plugType = ChargePlugType.NONE
        )
        val now = 1_700_000_000_000L
        val target6HoursLater = now + 6 * 60 * 60_000L
        val plan = ChargePlannerEngine.computePlan(
            battery = battery,
            cap = ChargeLimitCap.OFF,
            targetTimeEnabled = true,
            targetReadyEpochMs = target6HoursLater,
            nowMs = now
        )
        assertEquals(ChargePlanStatus.PLUG_IN_LATER, plan.status)
        assertTrue(plan.recommendedPlugInEpochMs > now)
        assertTrue(plan.recommendedPlugInEpochMs < target6HoursLater)
    }
}
