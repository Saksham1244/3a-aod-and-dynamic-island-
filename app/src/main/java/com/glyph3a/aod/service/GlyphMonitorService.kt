package com.glyph3a.aod.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.MainActivity
import com.glyph3a.aod.R
import com.glyph3a.aod.aod.AodActivity
import com.glyph3a.aod.data.AodMode
import com.glyph3a.aod.data.AodScheduleHelper
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.ChargeLimitCap
import com.glyph3a.aod.data.ChargePlanStatus
import com.glyph3a.aod.data.ChargePlannerEngine
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.island.DynamicIslandAccessibilityService
import com.glyph3a.aod.island.DynamicIslandOverlayManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

class GlyphMonitorService : Service(), SensorEventListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var app: GlyphPulseApplication
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var sensorManager: SensorManager
    private lateinit var dynamicIsland: DynamicIslandOverlayManager
    private var accelerometer: Sensor? = null
    private var proximitySensor: Sensor? = null

    private var currentSettings = AppSettings()
    private var lastTriggerMs = 0L
    private var faceDownSinceMs = 0L
    private var wasFaceDown = false
    private var isProximityNear = false
    private var isFlatFaceDown = false
    private var lastNotifHandledMs = 0L
    private var alertedCapForPercent = -1
    private var thermalAlertActive = false
    private var settingsJob: Job? = null
    private var pendingAodLaunchJob: Job? = null
    private var essentialReminderJob: Job? = null

    private val isInPocket: Boolean
        get() = currentSettings.glyphPocketGuardEnabled && isProximityNear && !isFlatFaceDown

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenTurnedOff()
                Intent.ACTION_SCREEN_ON -> onScreenTurnedOn()
                Intent.ACTION_USER_PRESENT -> onDeviceUnlocked()
                Intent.ACTION_POWER_CONNECTED -> onPowerConnected()
                Intent.ACTION_POWER_DISCONNECTED -> onPowerDisconnected()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as GlyphPulseApplication
        powerManager = getSystemService(PowerManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        sensorManager = getSystemService(SensorManager::class.java)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        dynamicIsland = DynamicIslandOverlayManager(this, app)

        startForegroundSafely()
        registerReceivers()
        observeState()
        pushIslandState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                app.glyphController.turnOff()
                dynamicIsland.destroy()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PULSE_GLYPH -> {
                triggerGlyphBattery("Quick Trigger")
            }
            ACTION_EXPAND_ISLAND -> {
                pushIslandState()
                dynamicIsland.triggerPreviewExpand()
            }
            ACTION_REFRESH_ISLAND -> {
                pushIslandState()
            }
            ACTION_PEEK_NOTIFICATION -> {
                pushIslandState()
                dynamicIsland.triggerNotificationPeek()
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        pushIslandState(isLandscapeOverride = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemReceiver) }
        runCatching { sensorManager.unregisterListener(this) }
        runCatching { dynamicIsland.destroy() }
        essentialReminderJob?.cancel()
        settingsJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafely() {
        val notification = buildMonitorNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                GlyphPulseApplication.MONITOR_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(GlyphPulseApplication.MONITOR_NOTIFICATION_ID, notification)
        }
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        registerReceiver(systemReceiver, filter)
    }

    private fun observeState() {
        settingsJob = serviceScope.launch {
            launch {
                combine(
                    app.settingsRepository.settingsFlow,
                    app.batteryRepository.snapshot
                ) { settings, battery ->
                    settings to battery
                }.collectLatest { (settings, battery) ->
                    val prev = currentSettings
                    currentSettings = settings
                    updateSensorRegistration(settings)

                    if (!settings.monitorServiceEnabled) {
                        app.glyphController.turnOff()
                        ChargeReminderReceiver.cancel(this@GlyphMonitorService)
                        AodScheduleReceiver.cancel(this@GlyphMonitorService)
                        stopSelf()
                        return@collectLatest
                    }

                    AodScheduleReceiver.syncSchedule(this@GlyphMonitorService, settings)
                    if (AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), settings) &&
                        AodActivity.isAodVisible
                    ) {
                        sendBroadcast(Intent(AodActivity.ACTION_DISMISS_AOD).setPackage(packageName))
                    }

                    if (settings.glyphContinuousMode && !prev.glyphContinuousMode) {
                        app.glyphController.startContinuousBattery(
                            snapshotProvider = { app.batteryRepository.snapshot.value },
                            unreadProvider = { NotificationRepository.notifications.value.isNotEmpty() },
                            settingsProvider = { currentSettings },
                            label = "Continuous Battery (${battery.percent}%)"
                        )
                    } else if (!settings.glyphContinuousMode && prev.glyphContinuousMode) {
                        app.glyphController.turnOff()
                    }

                    evaluateChargePlanAndCap(settings, battery)
                    evaluateThermalGuard(settings, battery)
                    syncEssentialReminderLoop(settings)
                    refreshMonitorNotification()
                    pushIslandState()
                }
            }

            launch {
                app.bluetoothBatteryRepository.devices.collectLatest { pushIslandState() }
            }
            launch {
                NotificationRepository.mediaInfo.collectLatest { pushIslandState() }
            }
            launch {
                NotificationRepository.notifications.collectLatest { pushIslandState() }
            }
            launch {
                app.glyphController.focusTimerState.collectLatest { pushIslandState() }
            }
            launch {
                app.glyphController.isGlyphActive.collectLatest { pushIslandState() }
            }

            launch {
                NotificationRepository.lastNewNotificationTimestamp.collectLatest { ts ->
                    if (ts <= 0L || ts == lastNotifHandledMs) return@collectLatest
                    lastNotifHandledMs = ts

                    val isScreenOff = !powerManager.isInteractive
                    val isQuietHours = AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), currentSettings)
                    if (isScreenOff &&
                        !isQuietHours &&
                        currentSettings.aodMode == AodMode.ECO_SMART &&
                        currentSettings.ecoShowOnNotification
                    ) {
                        launchAod(ecoTimeoutSec = currentSettings.ecoTimeoutSeconds)
                    } else if (!isScreenOff && !keyguardManager.isKeyguardLocked && !AodActivity.isAodVisible) {
                        pushIslandState()
                        dynamicIsland.triggerNotificationPeek()
                    }

                    if (currentSettings.glyphNotifyZoneB && !currentSettings.glyphContinuousMode && !isInPocket && !isQuietHours) {
                        triggerGlyphBattery("New Notification")
                    }
                }
            }
        }
    }

    private fun pushIslandState(
        isLandscapeOverride: Boolean = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    ) {
        if (!::dynamicIsland.isInitialized) return
        dynamicIsland.updateInputs(
            settings = currentSettings,
            battery = app.batteryRepository.snapshot.value,
            bluetoothDevices = app.bluetoothBatteryRepository.devices.value,
            focusTimer = app.glyphController.focusTimerState.value,
            isGlyphActive = app.glyphController.isGlyphActive.value,
            glyphLabel = app.glyphController.activeModeLabel.value,
            latestNotification = NotificationRepository.notifications.value.firstOrNull(),
            hasOverlayPermission = Settings.canDrawOverlays(this) ||
                DynamicIslandAccessibilityService.instance != null,
            isInteractive = powerManager.isInteractive,
            isKeyguardLocked = keyguardManager.isKeyguardLocked,
            isAodVisible = AodActivity.isAodVisible,
            isLandscape = isLandscapeOverride
        )
    }

    private fun evaluateThermalGuard(settings: AppSettings, battery: BatterySnapshot) {
        if (!settings.thermalAlertEnabled) {
            thermalAlertActive = false
            return
        }
        if (battery.temperatureC >= settings.thermalThresholdC) {
            if (!thermalAlertActive) {
                thermalAlertActive = true
                val manager = getSystemService(NotificationManager::class.java)
                val openIntent = PendingIntent.getActivity(
                    this,
                    209,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val notif = NotificationCompat.Builder(this, GlyphPulseApplication.CHARGE_ALERT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_glyph_tile)
                    .setContentTitle("Phone Heating Alert (${battery.temperatureC}°C)")
                    .setContentText("Battery reached ${battery.temperatureC}°C. Remove case or pause fast charging.")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openIntent)
                    .build()
                manager?.notify(GlyphPulseApplication.THERMAL_ALERT_NOTIFICATION_ID, notif)

                if (!isInPocket && !app.glyphController.isGlyphActive.value) {
                    app.glyphController.pulseThermalAlert(settings.glyphBrightness)
                }
            }
        } else if (battery.temperatureC <= settings.thermalThresholdC - 1.5f) {
            thermalAlertActive = false
        }
    }

    private fun syncEssentialReminderLoop(settings: AppSettings) {
        if (!settings.essentialReminderEnabled) {
            essentialReminderJob?.cancel()
            essentialReminderJob = null
            return
        }
        if (essentialReminderJob?.isActive == true) return
        essentialReminderJob = serviceScope.launch {
            while (true) {
                val intervalMs = (currentSettings.essentialReminderIntervalSec.coerceIn(15, 120)) * 1000L
                delay(intervalMs)
                val hasMainUnread = NotificationRepository.notifications.value.isNotEmpty()
                val quiet = AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), currentSettings)
                if (hasMainUnread &&
                    !powerManager.isInteractive &&
                    !isInPocket &&
                    !quiet &&
                    !currentSettings.glyphContinuousMode &&
                    !app.glyphController.isGlyphActive.value
                ) {
                    app.glyphController.pulseEssentialReminder(currentSettings.glyphBrightness)
                }
            }
        }
    }

    private fun evaluateChargePlanAndCap(settings: AppSettings, battery: BatterySnapshot) {
        val cap = settings.chargeLimitCap
        if (!battery.isCharging || cap == ChargeLimitCap.OFF || battery.percent < cap.percent) {
            if (!battery.isCharging || cap == ChargeLimitCap.OFF || battery.percent <= cap.percent - 2) {
                alertedCapForPercent = -1
            }
        } else if (alertedCapForPercent != cap.percent) {
            alertedCapForPercent = cap.percent
            fireChargeCapAlert(battery.percent, cap)
        }

        if (settings.chargeTargetTimeEnabled && !battery.isCharging && battery.percent < 100) {
            val now = System.currentTimeMillis()
            val targetMs = ChargePlannerEngine.nextTargetEpochMs(
                now,
                settings.chargeTargetHour,
                settings.chargeTargetMinute
            )
            val plan = ChargePlannerEngine.computePlan(
                battery = battery,
                cap = cap,
                targetTimeEnabled = true,
                targetReadyEpochMs = targetMs,
                nowMs = now
            )
            if (plan.status == ChargePlanStatus.PLUG_IN_LATER) {
                val pattern = if (settings.use24HourClock) "HH:mm" else "hh:mm a"
                val label = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(targetMs))
                ChargeReminderReceiver.schedule(this, plan.recommendedPlugInEpochMs, label)
            } else {
                ChargeReminderReceiver.cancel(this)
            }
        } else {
            ChargeReminderReceiver.cancel(this)
        }
    }

    private fun fireChargeCapAlert(currentPercent: Int, cap: ChargeLimitCap) {
        val manager = getSystemService(NotificationManager::class.java)
        val openIntent = PendingIntent.getActivity(
            this,
            205,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, GlyphPulseApplication.CHARGE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glyph_tile)
            .setContentTitle("${cap.label} Reached ($currentPercent%)")
            .setContentText("Unplug your charger now or confirm limit in Nothing OS Charging Assistant.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        manager?.notify(GlyphPulseApplication.CHARGE_CAP_NOTIFICATION_ID, notif)

        if (currentSettings.chargeCapVibrateAlert) {
            runCatching {
                val vm = getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 220), -1)
                )
            }
        }

        if (currentSettings.chargeCapGlyphAlert && !currentSettings.glyphContinuousMode) {
            app.glyphController.pulseBattery(
                snapshot = app.batteryRepository.snapshot.value,
                hasUnreadNotifications = true,
                settings = currentSettings,
                durationSecondsOverride = 10,
                reason = "Cap ${cap.percent}% Reached"
            )
        }
    }

    private fun updateSensorRegistration(settings: AppSettings) {
        sensorManager.unregisterListener(this)
        if ((settings.glyphTriggerOnShake || settings.glyphTriggerOnFlip) && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        }
        if ((settings.glyphPocketGuardEnabled || settings.essentialReminderEnabled) && proximitySensor != null) {
            sensorManager.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    private fun onScreenTurnedOff() {
        pendingAodLaunchJob?.cancel()

        // If the user pressed the Power Button while AOD was already on screen (or just paused by sleep),
        // dismiss AOD and let the phone genuinely sleep without re-opening AOD in a loop.
        // The next Power Button press will wake straight to the Nothing OS lock screen & fingerprint.
        val now = System.currentTimeMillis()
        val wasAodActiveBeforeSleep = AodActivity.isAodVisible ||
            (now - AodActivity.lastAodPauseMs in 0L..1500L) ||
            (now - AodActivity.lastAodResumeMs in 0L..1200L)
        if (wasAodActiveBeforeSleep) {
            sendBroadcast(Intent(AodActivity.ACTION_DISMISS_AOD).setPackage(packageName))
            if (currentSettings.aodSyncGlyph && !currentSettings.glyphContinuousMode) {
                app.glyphController.turnOff()
            }
            return
        }

        if (AodScheduleHelper.isWithinQuietWindow(now, currentSettings)) {
            return
        }

        val battery = app.batteryRepository.snapshot.value
        val shouldLaunchFull = currentSettings.aodMode == AodMode.FULL_SCREEN_OFF
        val shouldLaunchEcoCharge = currentSettings.aodMode == AodMode.ECO_SMART &&
            currentSettings.ecoShowOnCharging &&
            battery.isCharging

        if (shouldLaunchFull || shouldLaunchEcoCharge) {
            pendingAodLaunchJob = serviceScope.launch {
                // Allow PowerManager's sleep transition to settle before bringing up AOD
                delay(320L)
                if (!powerManager.isInteractive) {
                    launchAod(ecoTimeoutSec = 0)
                }
            }
        }

        if (currentSettings.aodSyncGlyph && (shouldLaunchFull || shouldLaunchEcoCharge)) {
            app.glyphController.startContinuousBattery(
                snapshotProvider = { app.batteryRepository.snapshot.value },
                unreadProvider = { NotificationRepository.notifications.value.isNotEmpty() },
                settingsProvider = { currentSettings },
                label = "AOD Synced Battery"
            )
        }
        pushIslandState()
    }

    private fun onScreenTurnedOn() {
        pendingAodLaunchJob?.cancel()
        pushIslandState()
    }

    private fun onDeviceUnlocked() {
        if (currentSettings.aodSyncGlyph && !currentSettings.glyphContinuousMode) {
            app.glyphController.turnOff()
        }
        pushIslandState()
    }

    private fun onPowerConnected() {
        app.batteryRepository.refresh()
        ChargeReminderReceiver.cancel(this)
        if (currentSettings.glyphTriggerOnCharging) {
            triggerGlyphBattery("Charging Connected")
        }
        if (!powerManager.isInteractive &&
            !AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), currentSettings) &&
            currentSettings.aodMode == AodMode.ECO_SMART &&
            currentSettings.ecoShowOnCharging
        ) {
            launchAod(ecoTimeoutSec = 0)
        }
    }

    private fun onPowerDisconnected() {
        app.batteryRepository.refresh()
        alertedCapForPercent = -1
        getSystemService(NotificationManager::class.java)?.cancel(
            GlyphPulseApplication.CHARGE_CAP_NOTIFICATION_ID
        )
        if (currentSettings.aodMode == AodMode.ECO_SMART) {
            sendBroadcast(Intent(AodActivity.ACTION_DISMISS_AOD).setPackage(packageName))
            if (currentSettings.aodSyncGlyph && !currentSettings.glyphContinuousMode) {
                app.glyphController.turnOff()
            }
        }
    }

    private fun launchAod(ecoTimeoutSec: Int) {
        if (!Settings.canDrawOverlays(this)) return
        if (AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), currentSettings)) return
        val intent = Intent(this, AodActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(AodActivity.EXTRA_PREVIEW_MODE, false)
            putExtra(AodActivity.EXTRA_ECO_TIMEOUT_SEC, ecoTimeoutSec)
        }
        runCatching { startActivity(intent) }
    }

    private fun triggerGlyphBattery(reason: String) {
        if (currentSettings.glyphContinuousMode) return
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < 1500L) return
        lastTriggerMs = now

        val battery = app.batteryRepository.snapshot.value
        val hasUnread = NotificationRepository.notifications.value.isNotEmpty()
        app.glyphController.pulseBattery(
            snapshot = battery,
            hasUnreadNotifications = hasUnread,
            settings = currentSettings,
            reason = reason
        )
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val sensorType = event?.sensor?.type ?: return
        if (sensorType == Sensor.TYPE_PROXIMITY) {
            val maxRange = event.sensor.maximumRange
            isProximityNear = event.values[0] < maxRange && event.values[0] < 5f
            return
        }
        if (sensorType != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val now = System.currentTimeMillis()

        isFlatFaceDown = z < -8.8f && kotlin.math.abs(x) < 3.0f && kotlin.math.abs(y) < 3.0f

        // Shake trigger is blocked inside pockets by Pocket Guard
        if (currentSettings.glyphTriggerOnShake && !isInPocket) {
            val gForce = sqrt((x * x + y * y + z * z) / (SensorManager.GRAVITY_EARTH * SensorManager.GRAVITY_EARTH))
            if (gForce > 2.35f) {
                triggerGlyphBattery("Shake Trigger")
                return
            }
        }

        // Flip-to-Glyph still works flat face-down on a desk
        if (currentSettings.glyphTriggerOnFlip) {
            if (isFlatFaceDown) {
                if (faceDownSinceMs == 0L) {
                    faceDownSinceMs = now
                } else if (!wasFaceDown && now - faceDownSinceMs > 450L) {
                    wasFaceDown = true
                    triggerGlyphBattery("Flip-to-Glyph")
                }
            } else {
                faceDownSinceMs = 0L
                wasFaceDown = false
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun refreshMonitorNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(GlyphPulseApplication.MONITOR_NOTIFICATION_ID, buildMonitorNotification())
    }

    private fun buildMonitorNotification(): Notification {
        val battery = app.batteryRepository.snapshot.value
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pulseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GlyphMonitorService::class.java).setAction(ACTION_PULSE_GLYPH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val capPart = if (currentSettings.chargeLimitCap != ChargeLimitCap.OFF) {
            " • Cap ${currentSettings.chargeLimitCap.percent}%"
        } else ""
        val aodPart = if (AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), currentSettings)) {
            "Quiet Off"
        } else {
            currentSettings.aodMode.label
        }
        return NotificationCompat.Builder(this, GlyphPulseApplication.MONITOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glyph_tile)
            .setContentTitle("GlyphPulse 3a • ${battery.percent}% ${if (battery.isCharging) battery.speedTier.badgeLabel else ""}".trim())
            .setContentText("AOD: $aodPart$capPart")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(R.drawable.ic_glyph_tile, "Pulse Glyph", pulseIntent)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.glyph3a.aod.ACTION_STOP_MONITOR"
        const val ACTION_PULSE_GLYPH = "com.glyph3a.aod.ACTION_PULSE_GLYPH"
        const val ACTION_EXPAND_ISLAND = "com.glyph3a.aod.ACTION_EXPAND_ISLAND"
        const val ACTION_REFRESH_ISLAND = "com.glyph3a.aod.ACTION_REFRESH_ISLAND"
        const val ACTION_PEEK_NOTIFICATION = "com.glyph3a.aod.ACTION_PEEK_NOTIFICATION"

        fun start(context: Context) {
            val intent = Intent(context, GlyphMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun expandIsland(context: Context) {
            val intent = Intent(context, GlyphMonitorService::class.java).setAction(ACTION_EXPAND_ISLAND)
            runCatching { context.startService(intent) }
        }

        fun refreshIsland(context: Context) {
            val intent = Intent(context, GlyphMonitorService::class.java).setAction(ACTION_REFRESH_ISLAND)
            runCatching { context.startService(intent) }
        }

        fun peekIslandNotification(context: Context) {
            val intent = Intent(context, GlyphMonitorService::class.java).setAction(ACTION_PEEK_NOTIFICATION)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GlyphMonitorService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
