package com.glyph3a.aod.island

import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.MediaPlaybackInfo
import com.glyph3a.aod.glyph.FocusTimerState
import kotlin.math.roundToInt

enum class IslandMode {
    HIDDEN,
    IDLE_PILL,
    LIVE_PILL,
    NOTIF_PEEK,
    EXPANDED
}

enum class IslandActivityType {
    NONE,
    MEDIA,
    FOCUS_TIMER,
    CHARGING,
    BUDS,
    GLYPH,
    NOTIFICATION
}

data class IslandState(
    val mode: IslandMode = IslandMode.HIDDEN,
    val activityType: IslandActivityType = IslandActivityType.NONE,
    val leftWingText: String = "",
    val rightWingText: String = "",
    val accentHex: Int = 0xFFD71921.toInt(),
    val statusSubtext: String = "",
    val hasMedia: Boolean = false,
    val trackTitle: String = "",
    val trackSubtitle: String = "",
    val mediaAppName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progressPercent: Int = 0,
    val elapsedText: String = "0:00",
    val durationText: String = "0:00",
    val budsSummary: String = "",
    val focusRemainingText: String = "",
    val isFocusRunning: Boolean = false,
    val isGlyphActive: Boolean = false,
    val glyphModeLabel: String = "",
    val notifAppName: String = "",
    val notifTitle: String = "",
    val notifText: String = "",
    val hasNotification: Boolean = false
)

object DynamicIslandEngine {

    fun resolveMode(
        enabled: Boolean,
        hasOverlayPermission: Boolean,
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
        isAodVisible: Boolean,
        isLandscape: Boolean,
        hideInLandscape: Boolean,
        showWhenIdle: Boolean,
        isExpanded: Boolean,
        isPeekingNotification: Boolean,
        hasLiveActivity: Boolean
    ): IslandMode {
        if (!enabled || !hasOverlayPermission || !isInteractive || isKeyguardLocked || isAodVisible) {
            return IslandMode.HIDDEN
        }
        if (isLandscape && hideInLandscape) {
            return IslandMode.HIDDEN
        }
        if (isExpanded) return IslandMode.EXPANDED
        if (isPeekingNotification) return IslandMode.NOTIF_PEEK
        if (hasLiveActivity) return IslandMode.LIVE_PILL
        return if (showWhenIdle) IslandMode.IDLE_PILL else IslandMode.HIDDEN
    }

    fun computeTrackPositionMs(media: MediaPlaybackInfo, nowElapsedMs: Long): Long {
        if (media.durationMs <= 0L) return media.positionMs.coerceAtLeast(0L)
        if (!media.isPlaying) return media.positionMs.coerceIn(0L, media.durationMs)
        val delta = (nowElapsedMs - media.positionUpdateElapsedMs).coerceAtLeast(0L)
        val estimated = media.positionMs + (delta * media.playbackSpeed).toLong()
        return estimated.coerceIn(0L, media.durationMs)
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%d:%02d".format(mins, secs)
        }
    }

    fun buildState(
        settings: AppSettings,
        battery: BatterySnapshot,
        bluetoothDevices: List<BluetoothDeviceBattery>,
        mediaInfo: MediaPlaybackInfo?,
        focusTimer: FocusTimerState,
        isGlyphActive: Boolean,
        glyphModeLabel: String,
        latestNotification: AodNotificationItem?,
        hasOverlayPermission: Boolean,
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
        isAodVisible: Boolean,
        isLandscape: Boolean,
        isExpanded: Boolean,
        isPeekingNotification: Boolean,
        nowElapsedMs: Long
    ): IslandState {
        val media = if (settings.dynamicIslandShowMedia) mediaInfo else null
        val topNotif = if (settings.dynamicIslandShowNotifications) latestNotification else null
        val primaryBt = bluetoothDevices.firstOrNull()

        val hasLiveActivity = (media != null && media.isPlaying) ||
            focusTimer.isRunning ||
            battery.isCharging ||
            isGlyphActive ||
            (primaryBt != null && primaryBt.budsSplit?.hasAnyValue() == true)

        val mode = resolveMode(
            enabled = settings.dynamicIslandEnabled,
            hasOverlayPermission = hasOverlayPermission,
            isInteractive = isInteractive,
            isKeyguardLocked = isKeyguardLocked,
            isAodVisible = isAodVisible,
            isLandscape = isLandscape,
            hideInLandscape = settings.dynamicIslandHideInLandscape,
            showWhenIdle = settings.dynamicIslandShowWhenIdle,
            isExpanded = isExpanded,
            isPeekingNotification = isPeekingNotification && topNotif != null,
            hasLiveActivity = hasLiveActivity
        )

        val activityType = when {
            isPeekingNotification && topNotif != null -> IslandActivityType.NOTIFICATION
            media != null && media.isPlaying -> IslandActivityType.MEDIA
            focusTimer.isRunning -> IslandActivityType.FOCUS_TIMER
            isGlyphActive -> IslandActivityType.GLYPH
            battery.isCharging -> IslandActivityType.CHARGING
            primaryBt?.budsSplit?.hasAnyValue() == true -> IslandActivityType.BUDS
            media != null -> IslandActivityType.MEDIA
            else -> IslandActivityType.NONE
        }

        val focusLabel = if (focusTimer.isRunning) {
            "%02d:%02d".format(focusTimer.remainingSeconds / 60, focusTimer.remainingSeconds % 60)
        } else {
            ""
        }

        val posMs = if (media != null) computeTrackPositionMs(media, nowElapsedMs) else 0L
        val durMs = media?.durationMs ?: 0L
        val progressPct = if (durMs > 0L) ((posMs * 100f) / durMs).roundToInt().coerceIn(0, 100) else 0

        val (leftWing, rightWing, accent) = when (activityType) {
            IslandActivityType.MEDIA -> {
                val trackShort = media?.title?.take(8)?.trim().orEmpty()
                val left = if (media?.isPlaying == true) "♫ $trackShort" else "❚❚"
                val right = if (media?.isPlaying == true) "PLAY" else "${battery.percent}%"
                Triple(left, right, 0xFFD71921.toInt())
            }
            IslandActivityType.FOCUS_TIMER -> {
                Triple("⏱ $focusLabel", "FOCUS", 0xFF38BDF8.toInt())
            }
            IslandActivityType.GLYPH -> {
                Triple("◉ LED", "${battery.percent}%", 0xFFD71921.toInt())
            }
            IslandActivityType.CHARGING -> {
                val w = if (battery.displayWatts > 0.5f) "${battery.displayWatts.roundToInt()}W" else "CHG"
                Triple("⚡ ${battery.percent}%", w, 0xFF4ADE80.toInt())
            }
            IslandActivityType.BUDS -> {
                val split = primaryBt?.budsSplit
                val lText = split?.leftPercent?.let { "L$it" } ?: primaryBt?.displayName?.take(5).orEmpty()
                val rText = split?.rightPercent?.let { "R$it" } ?: primaryBt?.batteryPercent?.let { "$it%" }.orEmpty()
                Triple("🎧 $lText", rText.ifBlank { "${battery.percent}%" }, 0xFFFF6B2B.toInt())
            }
            IslandActivityType.NOTIFICATION -> {
                Triple("● ${topNotif?.appName?.take(6).orEmpty()}", "MSG", 0xFFD71921.toInt())
            }
            IslandActivityType.NONE -> {
                Triple("● 3A", "${battery.percent}%", 0xFF9494A0.toInt())
            }
        }

        val budsSummary = if (primaryBt != null) {
            val split = primaryBt.budsSplit
            if (split != null && split.hasAnyValue()) {
                "${primaryBt.displayName}: ${split.formatCompactParts()}"
            } else {
                val pct = primaryBt.batteryPercent?.let { "$it%" } ?: "--%"
                "${primaryBt.displayName}: $pct"
            }
        } else {
            ""
        }

        val wattsStr = if (battery.isCharging && battery.displayWatts > 0.5f) {
            " • ${battery.displayWatts}W"
        } else ""

        return IslandState(
            mode = mode,
            activityType = activityType,
            leftWingText = leftWing,
            rightWingText = rightWing,
            accentHex = accent,
            statusSubtext = "${battery.percent}% • ${battery.statusLabel}$wattsStr",
            hasMedia = media != null,
            trackTitle = media?.title.orEmpty(),
            trackSubtitle = media?.artist?.ifBlank { media.appName }.orEmpty(),
            mediaAppName = media?.appName.orEmpty(),
            isPlaying = media?.isPlaying == true,
            positionMs = posMs,
            durationMs = durMs,
            progressPercent = progressPct,
            elapsedText = formatDurationMs(posMs),
            durationText = formatDurationMs(durMs),
            budsSummary = budsSummary,
            focusRemainingText = focusLabel,
            isFocusRunning = focusTimer.isRunning,
            isGlyphActive = isGlyphActive,
            glyphModeLabel = glyphModeLabel,
            notifAppName = topNotif?.appName.orEmpty(),
            notifTitle = topNotif?.title.orEmpty(),
            notifText = topNotif?.text.orEmpty(),
            hasNotification = topNotif != null
        )
    }
}
