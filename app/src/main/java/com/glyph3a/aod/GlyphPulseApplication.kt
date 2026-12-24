package com.glyph3a.aod

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.glyph3a.aod.data.BatteryRepository
import com.glyph3a.aod.data.BluetoothBatteryRepository
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.data.SettingsRepository
import com.glyph3a.aod.glyph.GlyphController
import com.glyph3a.aod.widget.GlyphBatteryWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GlyphPulseApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var batteryRepository: BatteryRepository
        private set
    lateinit var bluetoothBatteryRepository: BluetoothBatteryRepository
        private set
    lateinit var glyphController: GlyphController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        batteryRepository = BatteryRepository(this)
        bluetoothBatteryRepository = BluetoothBatteryRepository(this)
        glyphController = GlyphController(this)
        createNotificationChannels()

        batteryRepository.onBatteryUpdated = {
            GlyphBatteryWidgetProvider.requestWidgetUpdate(this)
        }
        bluetoothBatteryRepository.onDevicesUpdated = {
            GlyphBatteryWidgetProvider.requestWidgetUpdate(this)
        }

        applicationScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                NotificationRepository.updateFilterPolicy(
                    filterMode = settings.notificationFilterMode,
                    customAllowedPackages = settings.customAllowedPackages
                )
            }
        }
    }

    override fun onTerminate() {
        glyphController.release()
        super.onTerminate()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val monitorChannel = NotificationChannel(
            MONITOR_CHANNEL_ID,
            getString(R.string.monitor_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.monitor_channel_desc)
            setShowBadge(false)
        }
        val chargeAlertChannel = NotificationChannel(
            CHARGE_ALERT_CHANNEL_ID,
            "Charge Cap & Schedule Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when battery reaches your 70/80/90% cap or scheduled plug-in time"
            enableVibration(true)
        }
        manager.createNotificationChannel(monitorChannel)
        manager.createNotificationChannel(chargeAlertChannel)
    }

    companion object {
        const val MONITOR_CHANNEL_ID = "glyph_pulse_monitor"
        const val CHARGE_ALERT_CHANNEL_ID = "glyph_pulse_charge_alerts"
        const val MONITOR_NOTIFICATION_ID = 3001
        const val CHARGE_CAP_NOTIFICATION_ID = 3002
        const val PLUG_IN_REMINDER_ID = 3003
        const val THERMAL_ALERT_NOTIFICATION_ID = 3004
    }
}
