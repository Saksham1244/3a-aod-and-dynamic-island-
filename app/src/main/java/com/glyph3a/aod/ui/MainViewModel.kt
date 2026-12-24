package com.glyph3a.aod.ui

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.data.AodMode
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import com.glyph3a.aod.service.GlyphMonitorService
import com.glyph3a.aod.widget.GlyphBatteryWidgetProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GlyphPulseApplication

    val settings: StateFlow<AppSettings> = app.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val battery = app.batteryRepository.snapshot
    val bluetoothDevices = app.bluetoothBatteryRepository.devices
    val bluetoothHasPermission = app.bluetoothBatteryRepository.hasPermission

    val notifications = NotificationRepository.notifications
    val seenApps = NotificationRepository.seenApps
    val mediaInfo = NotificationRepository.mediaInfo
    val listenerConnected = NotificationRepository.listenerConnected

    val glyphConnectionState = app.glyphController.connectionState
    val visualIntensities = app.glyphController.visualIntensities
    val isGlyphActive = app.glyphController.isGlyphActive
    val activeModeLabel = app.glyphController.activeModeLabel
    val focusTimerState = app.glyphController.focusTimerState

    val isPhone3aHardware: Boolean
        get() = app.glyphController.isPhone3aHardware

    val deviceModelLabel: String
        get() = app.glyphController.deviceModelLabel

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            app.settingsRepository.update(transform)
            val current = settings.value
            val updated = transform(current)
            if (updated.monitorServiceEnabled && !current.monitorServiceEnabled) {
                GlyphMonitorService.start(app)
            } else if (!updated.monitorServiceEnabled && current.monitorServiceEnabled) {
                GlyphMonitorService.stop(app)
            }
        }
    }

    fun toggleCustomAllowedPackage(packageName: String) {
        updateSettings { s ->
            val next = s.customAllowedPackages.toMutableSet()
            if (!next.add(packageName)) {
                next.remove(packageName)
            }
            s.copy(customAllowedPackages = next)
        }
    }

    fun setAodMode(mode: AodMode) {
        updateSettings { it.copy(aodMode = mode) }
    }

    fun pulseBatteryNow() {
        app.glyphController.pulseBattery(
            snapshot = battery.value,
            hasUnreadNotifications = notifications.value.isNotEmpty(),
            settings = settings.value,
            reason = "Manual Gauge"
        )
    }

    fun turnOffGlyph() {
        if (settings.value.glyphContinuousMode) {
            updateSettings { it.copy(glyphContinuousMode = false) }
        }
        app.glyphController.turnOff()
    }

    fun previewBatteryPercent(percent: Int, simulateCharging: Boolean) {
        app.glyphController.previewBatteryPercent(
            percent = percent,
            isCharging = simulateCharging,
            hasUnreadNotifications = notifications.value.isNotEmpty(),
            settings = settings.value
        )
    }

    fun runZoneTest(test: Phone3aGlyphLayout.GlyphZoneTest) {
        app.glyphController.runZoneTest(test, settings.value.glyphBrightness)
    }

    fun toggleManualSegment(index: Int) {
        app.glyphController.toggleManualSegment(index, settings.value.glyphBrightness)
    }

    fun startTorch() {
        app.glyphController.startTorch(settings.value.glyphTorchBrightness)
    }

    fun updateTorchBrightness(brightness: Float) {
        updateSettings { it.copy(glyphTorchBrightness = brightness) }
        app.glyphController.startTorch(brightness)
    }

    fun forceResetGlyph() {
        if (settings.value.glyphContinuousMode) {
            updateSettings { it.copy(glyphContinuousMode = false) }
        }
        app.glyphController.forceResetAllLeds()
    }

    fun startFocusTimer(minutes: Int) {
        app.glyphController.startFocusTimer(minutes, settings.value.glyphBrightness)
    }

    fun stopFocusTimer() {
        app.glyphController.stopFocusTimer()
    }

    fun toggleDemoNotifications() {
        NotificationRepository.toggleDemoNotifications()
    }

    fun refreshBluetooth() {
        app.bluetoothBatteryRepository.refresh(forceNothingSpp = true)
        GlyphBatteryWidgetProvider.requestWidgetUpdate(app)
    }

    fun requestPinWidget(): Boolean {
        val manager = AppWidgetManager.getInstance(app) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(app, GlyphBatteryWidgetProvider::class.java)
        return manager.requestPinAppWidget(provider, null, null)
    }

    fun reinitGlyphSdk() {
        app.glyphController.initSdk()
    }
}
