package com.glyph3a.aod.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.NotificationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class GlyphBatteryTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = application as GlyphPulseApplication
        scope.launch {
            val settings = runCatching { app.settingsRepository.settingsFlow.first() }
                .getOrDefault(AppSettings())
            val battery = app.batteryRepository.snapshot.value
            val hasUnread = NotificationRepository.notifications.value.isNotEmpty()
            if (app.glyphController.isGlyphActive.value) {
                app.glyphController.turnOff()
            } else {
                app.glyphController.pulseBattery(
                    snapshot = battery,
                    hasUnreadNotifications = hasUnread,
                    settings = settings,
                    reason = "Quick Tile"
                )
            }
            updateTileState()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val app = application as GlyphPulseApplication
        val battery = app.batteryRepository.snapshot.value
        val active = app.glyphController.isGlyphActive.value

        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Glyph Battery"
        tile.subtitle = "${battery.percent}% • ${if (battery.isCharging) "Charging" else "Tap to show"}"
        tile.updateTile()
    }
}
