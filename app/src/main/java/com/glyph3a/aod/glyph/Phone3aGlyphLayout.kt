package com.glyph3a.aod.glyph

import com.glyph3a.aod.data.GlyphBatteryStyle
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware LED mapping for Nothing Phone (3a) / (3a) Pro (model code 24111, Build.MODEL "A059").
 * Verified against com.nothing.ketchum.Glyph$Code_24111 in glyph-matrix-sdk-2.0.aar:
 * - Zone C (Main ring / doughnut): C_1..C_20 -> indices 0..19
 * - Zone A (Right vertical arc):   A_1..A_11 -> indices 20..30 (top to bottom)
 * - Zone B (Top-left short strip): B_1..B_5  -> indices 31..35 (bottom-right to top-left)
 */
object Phone3aGlyphLayout {
    const val TOTAL_LEDS = 36
    const val MAX_BRIGHTNESS = 4000

    const val C_START = 0
    const val C_COUNT = 20

    const val A_START = 20
    const val A_COUNT = 11

    const val B_START = 31
    const val B_COUNT = 5

    enum class GlyphZoneTest {
        ALL_OFF,
        ZONE_C_SWEEP,
        ZONE_A_WAVE,
        ZONE_B_PULSE,
        ALL_BREATHE
    }

    /**
     * Builds the 36-element brightness array (0..4000) representing current battery, charging,
     * and unread notification states on Nothing Phone (3a).
     */
    fun computeBatteryFrame(
        percent: Int,
        isCharging: Boolean,
        hasUnreadNotifications: Boolean,
        style: GlyphBatteryStyle,
        brightnessFraction: Float,
        notifyZoneB: Boolean,
        lowBatteryAlert: Boolean,
        animationTick: Int = 0
    ): IntArray {
        val frame = IntArray(TOTAL_LEDS)
        val clampedPercent = percent.coerceIn(0, 100)
        val maxLevel = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()

        when (style) {
            GlyphBatteryStyle.C_ARC_ONLY -> {
                fillProgressZone(frame, C_START, C_COUNT, clampedPercent, maxLevel, reverse = false)
                if (isCharging && clampedPercent > 0) {
                    applyChargingShimmer(frame, C_START, C_COUNT, clampedPercent, maxLevel, animationTick)
                }
            }

            GlyphBatteryStyle.FULL_36_GAUGE -> {
                fillProgressZone(frame, C_START, C_COUNT, clampedPercent, maxLevel, reverse = false)
                if (isCharging) {
                    applyChargingShimmer(frame, C_START, C_COUNT, clampedPercent, maxLevel, animationTick)
                    applyZoneAChargingWave(frame, maxLevel, animationTick)
                } else if (lowBatteryAlert && clampedPercent <= 20) {
                    val pulse = if (animationTick % 2 == 0) maxLevel else (maxLevel * 0.25f).roundToInt()
                    for (i in 0 until A_COUNT) {
                        frame[A_START + i] = pulse
                    }
                } else {
                    // Subtle top/bottom anchor dots on Zone A scaled mildly so user sees battery range
                    val aLitCount = ((clampedPercent / 100f) * A_COUNT).roundToInt().coerceAtLeast(if (clampedPercent > 0) 1 else 0)
                    for (i in 0 until aLitCount) {
                        // A_11 (index 30) is bottom -> fill bottom-to-top
                        frame[A_START + (A_COUNT - 1 - i)] = (maxLevel * 0.45f).roundToInt()
                    }
                }

                if (notifyZoneB && hasUnreadNotifications) {
                    val bPulse = ((0.35 + 0.65 * (0.5 + 0.5 * sin(animationTick * 0.9))) * maxLevel)
                        .roundToInt()
                        .coerceIn(0, MAX_BRIGHTNESS)
                    for (i in 0 until B_COUNT) {
                        frame[B_START + i] = bPulse
                    }
                }
            }

            GlyphBatteryStyle.ALL_ZONES_SYNC -> {
                fillProgressZone(frame, C_START, C_COUNT, clampedPercent, maxLevel, reverse = false)
                fillProgressZone(frame, A_START, A_COUNT, clampedPercent, maxLevel, reverse = true)
                fillProgressZone(frame, B_START, B_COUNT, clampedPercent, maxLevel, reverse = false)
                if (isCharging && clampedPercent > 0) {
                    applyChargingShimmer(frame, C_START, C_COUNT, clampedPercent, maxLevel, animationTick)
                }
            }
        }

        return frame
    }

    /**
     * Fills a contiguous LED zone with 1%-smooth fractional precision on the leading LED.
     * When reverse=true, fills from the end of the zone backwards (used for Zone A bottom-to-top).
     */
    fun fillProgressZone(
        out: IntArray,
        startIdx: Int,
        count: Int,
        percent: Int,
        maxLevel: Int,
        reverse: Boolean = false
    ) {
        if (percent <= 0 || count <= 0 || maxLevel <= 0) return

        val exactSegments = (percent / 100f) * count
        val fullCount = exactSegments.toInt().coerceAtMost(count)
        val remainder = exactSegments - fullCount

        for (step in 0 until count) {
            val targetIdx = if (reverse) startIdx + (count - 1 - step) else startIdx + step
            if (targetIdx !in out.indices) continue
            out[targetIdx] = when {
                step < fullCount -> maxLevel
                step == fullCount && remainder > 0f -> {
                    val minVisible = (maxLevel * 0.18f).roundToInt()
                    (maxLevel * remainder).roundToInt().coerceAtLeast(minVisible)
                }
                step == 0 && fullCount == 0 && percent > 0 -> (maxLevel * 0.25f).roundToInt()
                else -> 0
            }
        }
    }

    fun computeZoneTestFrame(
        test: GlyphZoneTest,
        tick: Int,
        brightnessFraction: Float
    ): IntArray {
        val frame = IntArray(TOTAL_LEDS)
        val maxLevel = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()
        when (test) {
            GlyphZoneTest.ALL_OFF -> Unit
            GlyphZoneTest.ZONE_C_SWEEP -> {
                val active = tick % C_COUNT
                for (i in 0 until C_COUNT) {
                    val dist = ((active - i) + C_COUNT) % C_COUNT
                    frame[C_START + i] = when (dist) {
                        0 -> maxLevel
                        1 -> (maxLevel * 0.65f).roundToInt()
                        2 -> (maxLevel * 0.30f).roundToInt()
                        else -> (maxLevel * 0.08f).roundToInt()
                    }
                }
            }
            GlyphZoneTest.ZONE_A_WAVE -> {
                applyZoneAChargingWave(frame, maxLevel, tick)
            }
            GlyphZoneTest.ZONE_B_PULSE -> {
                val level = ((0.25 + 0.75 * (0.5 + 0.5 * sin(tick * 0.8))) * maxLevel).roundToInt()
                for (i in 0 until B_COUNT) {
                    frame[B_START + i] = level
                }
            }
            GlyphZoneTest.ALL_BREATHE -> {
                val level = ((0.18 + 0.82 * (0.5 + 0.5 * sin(tick * 0.6))) * maxLevel).roundToInt()
                for (i in 0 until TOTAL_LEDS) {
                    frame[i] = level
                }
            }
        }
        return frame
    }

    /**
     * Soft 36-LED studio ring-light / night torch (Reddit #2 fix: stepless Glyph Torch).
     */
    fun computeTorchFrame(brightnessFraction: Float): IntArray {
        val level = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()
        return IntArray(TOTAL_LEDS) { level }
    }

    /**
     * Zone C (20 LEDs) focus/countdown progress gauge (Reddit #4 fix: reliable Glyph Timer).
     */
    fun computeTimerFrame(remainingFraction: Float, brightnessFraction: Float): IntArray {
        val frame = IntArray(TOTAL_LEDS)
        val pct = (remainingFraction.coerceIn(0f, 1f) * 100f).roundToInt()
        val maxLevel = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()
        fillProgressZone(frame, C_START, C_COUNT, pct, maxLevel, reverse = false)
        // Subtle B_1 anchor dot showing timer is active
        if (remainingFraction > 0f) {
            frame[B_START] = (maxLevel * 0.45f).roundToInt()
        }
        return frame
    }

    /**
     * Gentle Zone B (B_1..B_5) Essential unread-message pulse (Reddit #5 fix).
     */
    fun computeEssentialReminderFrame(tick: Int, brightnessFraction: Float): IntArray {
        val frame = IntArray(TOTAL_LEDS)
        val maxLevel = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()
        val level = ((0.25 + 0.75 * (0.5 + 0.5 * sin(tick * 0.65))) * maxLevel).roundToInt()
        for (i in 0 until B_COUNT) {
            frame[B_START + i] = level
        }
        return frame
    }

    /**
     * High-visibility thermal overheat alert pattern on Zone A + Zone B (Reddit #3 fix).
     */
    fun computeThermalAlertFrame(tick: Int, brightnessFraction: Float): IntArray {
        val frame = IntArray(TOTAL_LEDS)
        val maxLevel = (MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.2f, 1.0f)).roundToInt()
        val on = tick % 2 == 0
        if (on) {
            for (i in 0 until A_COUNT) frame[A_START + i] = maxLevel
            for (i in 0 until B_COUNT) frame[B_START + i] = maxLevel
        } else {
            for (i in 0 until A_COUNT) frame[A_START + i] = (maxLevel * 0.15f).roundToInt()
        }
        return frame
    }

    private fun applyChargingShimmer(
        frame: IntArray,
        startIdx: Int,
        count: Int,
        percent: Int,
        maxLevel: Int,
        tick: Int
    ) {
        val litLimit = ceil((percent / 100f) * count).toInt().coerceIn(1, count)
        val runner = tick % litLimit
        for (i in 0 until litLimit) {
            val idx = startIdx + i
            if (i == runner) {
                frame[idx] = MAX_BRIGHTNESS
            } else {
                frame[idx] = (frame[idx] * 0.65f).roundToInt().coerceAtLeast((maxLevel * 0.25f).roundToInt())
            }
        }
    }

    private fun applyZoneAChargingWave(frame: IntArray, maxLevel: Int, tick: Int) {
        // Wave flows upward from bottom (A_11 at A_START + 10) to top (A_1 at A_START)
        val waveHead = tick % A_COUNT
        for (step in 0 until A_COUNT) {
            val idx = A_START + (A_COUNT - 1 - step)
            val dist = ((waveHead - step) + A_COUNT) % A_COUNT
            frame[idx] = when (dist) {
                0 -> maxLevel
                1 -> (maxLevel * 0.60f).roundToInt()
                2 -> (maxLevel * 0.28f).roundToInt()
                else -> (maxLevel * 0.10f).roundToInt()
            }
        }
    }
}
