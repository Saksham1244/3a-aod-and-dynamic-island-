package com.glyph3a.aod.data

import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

enum class ChargePlanStatus {
    NO_PLAN,
    AT_CAP_UNPLUG,
    WILL_FINISH_EARLY,
    PLUG_IN_LATER,
    ON_TRACK,
    TARGET_READY
}

data class ChargePlanResult(
    val capPercent: Int,
    val estimatedMinutesToCap: Int,
    val estimatedMinutesToFull: Int,
    val targetReadyEpochMs: Long,
    val recommendedPlugInEpochMs: Long,
    val estimatedFinishEpochMs: Long,
    val minutesEarly: Long,
    val status: ChargePlanStatus
)

object ChargePlannerEngine {
    // Nothing Phone (3a) battery energy ~ 5000mAh * 3.85V ~= 19.25 Wh
    private const val BATTERY_CAPACITY_WH = 19.25f

    fun nextTargetEpochMs(nowMs: Long, targetHour: Int, targetMinute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(0, 23))
            set(Calendar.MINUTE, targetMinute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /**
     * Estimates minutes needed to charge from [fromPercent] to [toPercent]
     * accounting for Li-ion CV taper above 80% when [watts] is high.
     */
    fun estimateMinutesToPercent(
        fromPercent: Int,
        toPercent: Int,
        effectiveWatts: Float,
        androidFullMinutes: Int? = null
    ): Int {
        val start = fromPercent.coerceIn(0, 100)
        val end = toPercent.coerceIn(0, 100)
        if (end <= start) return 0

        if (end == 100 && androidFullMinutes != null && androidFullMinutes > 0) {
            return androidFullMinutes
        }

        // Effective average power into the cell (accounting for thermal/conversion overhead)
        val watts = effectiveWatts.coerceIn(2.5f, 50f)
        val ccPct = (minOf(end, 80) - start).coerceAtLeast(0)
        val cvPct = (end - max(start, 80)).coerceAtLeast(0)

        // CC phase runs near ~78% of negotiated watts; CV phase (>80%) tapers down to ~35%
        val ccMinutes = (ccPct / 100f) * (BATTERY_CAPACITY_WH / (watts * 0.78f)) * 60f
        val cvMinutes = (cvPct / 100f) * (BATTERY_CAPACITY_WH / (minOf(watts, 22f) * 0.42f)) * 60f
        return (ccMinutes + cvMinutes).roundToInt().coerceAtLeast(1)
    }

    fun computePlan(
        battery: BatterySnapshot,
        cap: ChargeLimitCap,
        targetTimeEnabled: Boolean,
        targetReadyEpochMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): ChargePlanResult {
        val capPct = cap.percent
        val effectiveWatts = when {
            battery.displayWatts >= 2.5f -> battery.displayWatts
            battery.plugType == ChargePlugType.AC -> 25f
            battery.plugType == ChargePlugType.WIRELESS -> 10f
            battery.plugType == ChargePlugType.USB -> 4.5f
            else -> 18f // Typical PD/fast estimate when currently unplugged
        }

        val minsToCap = estimateMinutesToPercent(
            fromPercent = battery.percent,
            toPercent = capPct,
            effectiveWatts = effectiveWatts,
            androidFullMinutes = if (capPct == 100) battery.timeToFullMinutes else null
        )
        val minsToFull = estimateMinutesToPercent(
            fromPercent = battery.percent,
            toPercent = 100,
            effectiveWatts = effectiveWatts,
            androidFullMinutes = battery.timeToFullMinutes
        )

        val finishMs = nowMs + minsToFull * 60_000L
        val recommendedPlugInMs = (targetReadyEpochMs - minsToFull * 60_000L).coerceAtLeast(nowMs)
        val minutesEarly = ((targetReadyEpochMs - finishMs) / 60_000L)

        val status = when {
            cap != ChargeLimitCap.OFF && battery.isCharging && battery.percent >= capPct -> {
                ChargePlanStatus.AT_CAP_UNPLUG
            }
            !targetTimeEnabled && cap == ChargeLimitCap.OFF -> {
                ChargePlanStatus.NO_PLAN
            }
            targetTimeEnabled && battery.percent >= 100 -> {
                ChargePlanStatus.TARGET_READY
            }
            targetTimeEnabled && battery.isCharging && minutesEarly > 15L -> {
                ChargePlanStatus.WILL_FINISH_EARLY
            }
            targetTimeEnabled && !battery.isCharging && recommendedPlugInMs > nowMs + 60_000L -> {
                ChargePlanStatus.PLUG_IN_LATER
            }
            targetTimeEnabled -> {
                ChargePlanStatus.ON_TRACK
            }
            else -> {
                ChargePlanStatus.ON_TRACK
            }
        }

        return ChargePlanResult(
            capPercent = capPct,
            estimatedMinutesToCap = minsToCap,
            estimatedMinutesToFull = minsToFull,
            targetReadyEpochMs = targetReadyEpochMs,
            recommendedPlugInEpochMs = recommendedPlugInMs,
            estimatedFinishEpochMs = finishMs,
            minutesEarly = minutesEarly,
            status = status
        )
    }
}
