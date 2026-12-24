package com.glyph3a.aod

import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothBrand
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.BluetoothDeviceKind
import com.glyph3a.aod.data.BudsBatterySplit
import com.glyph3a.aod.data.MediaPlaybackInfo
import com.glyph3a.aod.glyph.FocusTimerState
import com.glyph3a.aod.island.DynamicIslandEngine
import com.glyph3a.aod.island.IslandActivityType
import com.glyph3a.aod.island.IslandMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicIslandTest {

    @Test
    fun `island hides on AOD lockscreen landscape or missing overlay`() {
        assertEquals(
            IslandMode.HIDDEN,
            DynamicIslandEngine.resolveMode(
                enabled = true,
                hasOverlayPermission = true,
                isInteractive = true,
                isKeyguardLocked = false,
                isAodVisible = true,
                isLandscape = false,
                hideInLandscape = true,
                showWhenIdle = true,
                isExpanded = true,
                isPeekingNotification = false,
                hasLiveActivity = true
            )
        )

        assertEquals(
            IslandMode.HIDDEN,
            DynamicIslandEngine.resolveMode(
                enabled = true,
                hasOverlayPermission = true,
                isInteractive = true,
                isKeyguardLocked = false,
                isAodVisible = false,
                isLandscape = true,
                hideInLandscape = true,
                showWhenIdle = true,
                isExpanded = false,
                isPeekingNotification = false,
                hasLiveActivity = true
            )
        )

        assertEquals(
            IslandMode.HIDDEN,
            DynamicIslandEngine.resolveMode(
                enabled = true,
                hasOverlayPermission = false,
                isInteractive = true,
                isKeyguardLocked = false,
                isAodVisible = false,
                isLandscape = false,
                hideInLandscape = true,
                showWhenIdle = true,
                isExpanded = false,
                isPeekingNotification = false,
                hasLiveActivity = false
            )
        )
    }

    @Test
    fun `island builds live music and CMF buds state accurately`() {
        val state = DynamicIslandEngine.buildState(
            settings = AppSettings(),
            battery = BatterySnapshot(percent = 90, isCharging = false),
            bluetoothDevices = listOf(
                BluetoothDeviceBattery(
                    address = "AA:BB:CC:DD:EE:FF",
                    name = "SAKSHAM BHUSHAN's CMF Buds Pro 2",
                    batteryPercent = 55,
                    kind = BluetoothDeviceKind.AUDIO,
                    brand = BluetoothBrand.CMF,
                    productBadge = "CMF BUDS",
                    displayName = "CMF Buds Pro 2",
                    isTwsBuds = true,
                    budsSplit = BudsBatterySplit(55, 80, 10, caseCharging = true)
                )
            ),
            mediaInfo = MediaPlaybackInfo(
                title = "Midnight City",
                artist = "M83",
                isPlaying = true,
                packageName = "com.spotify.music",
                appName = "Spotify",
                durationMs = 240_000L,
                positionMs = 60_000L,
                positionUpdateElapsedMs = 1_000L,
                playbackSpeed = 1.0f
            ),
            focusTimer = FocusTimerState(isRunning = false),
            isGlyphActive = false,
            glyphModeLabel = "Idle",
            latestNotification = AodNotificationItem(
                key = "1",
                packageName = "com.whatsapp",
                appName = "WhatsApp",
                title = "Alex",
                text = "Ping me!",
                postTime = 1000L
            ),
            hasOverlayPermission = true,
            isInteractive = true,
            isKeyguardLocked = false,
            isAodVisible = false,
            isLandscape = false,
            isExpanded = true,
            isPeekingNotification = false,
            nowElapsedMs = 31_000L // +30s -> 90s elapsed = 38% (90_000 / 240_000)
        )

        assertEquals(IslandMode.EXPANDED, state.mode)
        assertEquals(IslandActivityType.MEDIA, state.activityType)
        assertTrue(state.hasMedia)
        assertEquals("Midnight City", state.trackTitle)
        assertEquals("1:30", state.elapsedText)
        assertEquals("4:00", state.durationText)
        assertEquals(38, state.progressPercent)
        assertEquals("CMF Buds Pro 2: L 55% • R 80% • C 10%+", state.budsSummary)
    }

    @Test
    fun `focus timer overrides idle and formats remaining time`() {
        val state = DynamicIslandEngine.buildState(
            settings = AppSettings(dynamicIslandShowWhenIdle = false),
            battery = BatterySnapshot(percent = 75, isCharging = false),
            bluetoothDevices = emptyList(),
            mediaInfo = null,
            focusTimer = FocusTimerState(isRunning = true, remainingSeconds = 125, totalSeconds = 1500),
            isGlyphActive = true,
            glyphModeLabel = "Focus 02:05",
            latestNotification = null,
            hasOverlayPermission = true,
            isInteractive = true,
            isKeyguardLocked = false,
            isAodVisible = false,
            isLandscape = false,
            isExpanded = false,
            isPeekingNotification = false,
            nowElapsedMs = 0L
        )

        assertEquals(IslandMode.LIVE_PILL, state.mode)
        assertEquals(IslandActivityType.FOCUS_TIMER, state.activityType)
        assertEquals("⏱ 02:05", state.leftWingText)
        assertEquals("FOCUS", state.rightWingText)
    }
}
