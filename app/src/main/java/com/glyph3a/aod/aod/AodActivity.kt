package com.glyph3a.aod.aod

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AodScheduleHelper
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.service.GlyphMonitorService
import com.glyph3a.aod.ui.components.AodDisplayContent
import com.glyph3a.aod.ui.theme.GlyphPulseTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object DisplayRefreshHelper {
    data class RefreshSummary(
        val minModeHz: Int,
        val maxModeHz: Int,
        val minVrrHz: Int?,
        val has1HzLtpo: Boolean
    )

    fun inspectDisplay(context: Context): RefreshSummary {
        val display = runCatching { context.display }.getOrNull()
        val modes = display?.supportedModes?.toList().orEmpty()
        val minMode = modes.minOfOrNull { it.refreshRate }?.roundToInt() ?: 60
        val maxMode = modes.maxOfOrNull { it.refreshRate }?.roundToInt() ?: 60
        return RefreshSummary(
            minModeHz = minMode,
            maxModeHz = maxMode,
            minVrrHz = null,
            has1HzLtpo = minMode <= 1
        )
    }

    fun applyLowestDisplayMode(window: android.view.Window, display: Display?, enabled: Boolean) {
        val attrs = window.attributes
        if (enabled) {
            val lowestMode = display?.supportedModes?.minByOrNull { it.refreshRate }
            if (lowestMode != null) {
                attrs.preferredDisplayModeId = lowestMode.modeId
                attrs.preferredRefreshRate = lowestMode.refreshRate
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setFrameRatePowerSavingsBalanced(true)
                window.setFrameRateBoostOnTouchEnabled(false)
                window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_LOW
            }
        } else {
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setFrameRateBoostOnTouchEnabled(true)
                window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
            }
        }
        window.attributes = attrs
    }
}

class AodActivity : ComponentActivity(), SensorEventListener {
    private lateinit var app: GlyphPulseApplication
    private lateinit var sensorManager: SensorManager
    private var proximitySensor: Sensor? = null

    private var isPreviewMode = false
    private var exitingExplicitly = false
    private var lowHzEnabled = true
    private var pocketCovered by mutableStateOf(false)
    private var ecoTimeoutJob: Job? = null

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            finishAndRemoveTaskSafely()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as GlyphPulseApplication
        isPreviewMode = intent.getBooleanExtra(EXTRA_PREVIEW_MODE, false)

        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        sensorManager = getSystemService(SensorManager::class.java)
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        registerReceiver(
            dismissReceiver,
            IntentFilter().apply {
                addAction(ACTION_DISMISS_AOD)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            RECEIVER_NOT_EXPORTED
        )

        scheduleEcoTimeoutIfNeeded(intent.getIntExtra(EXTRA_ECO_TIMEOUT_SEC, 0))

        setContent {
            val settings by app.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
            val battery by app.batteryRepository.snapshot.collectAsState()
            val bluetoothDevices by app.bluetoothBatteryRepository.devices.collectAsState()
            val focusTimer by app.glyphController.focusTimerState.collectAsState()
            val notifications by NotificationRepository.notifications.collectAsState()
            val mediaInfo by NotificationRepository.mediaInfo.collectAsState()

            LaunchedEffect(pocketCovered, settings.aodBrightness, settings.aodPocketMode) {
                val targetBrightness = if (pocketCovered && settings.aodPocketMode) {
                    0.01f
                } else {
                    settings.aodBrightness
                }
                applyAodBrightness(targetBrightness)
            }

            LaunchedEffect(settings.aodLowRefreshRate) {
                lowHzEnabled = settings.aodLowRefreshRate
                DisplayRefreshHelper.applyLowestDisplayMode(window, display, settings.aodLowRefreshRate)
            }

            LaunchedEffect(
                isPreviewMode,
                settings.aodScheduleOffEnabled,
                settings.aodOffStartHour,
                settings.aodOffStartMinute,
                settings.aodOffEndHour,
                settings.aodOffEndMinute
            ) {
                if (!isPreviewMode && settings.aodScheduleOffEnabled) {
                    while (true) {
                        if (AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), settings)) {
                            finishAndRemoveTaskSafely()
                            break
                        }
                        delay(30_000L)
                    }
                }
            }

            GlyphPulseTheme {
                AodDisplayContent(
                    settings = settings,
                    battery = battery,
                    notifications = notifications,
                    bluetoothDevices = bluetoothDevices,
                    focusTimer = focusTimer,
                    mediaInfo = mediaInfo,
                    isPreview = isPreviewMode,
                    isPocketCovered = pocketCovered && settings.aodPocketMode,
                    onDismiss = { wakeToLockScreen() },
                    onFingerprintUnlock = { handoffToFingerprintUnlock() },
                    onNotificationClick = { item -> openNotification(item) },
                    onMediaPlayPause = { NotificationRepository.mediaControlDelegate?.togglePlayPause() },
                    onMediaNext = { NotificationRepository.mediaControlDelegate?.skipNext() },
                    onMediaPrevious = { NotificationRepository.mediaControlDelegate?.skipPrevious() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        isPreviewMode = intent.getBooleanExtra(EXTRA_PREVIEW_MODE, false)
        scheduleEcoTimeoutIfNeeded(intent.getIntExtra(EXTRA_ECO_TIMEOUT_SEC, 0))
    }

    override fun onResume() {
        super.onResume()
        exitingExplicitly = false
        isAodVisible = true
        lastAodResumeMs = System.currentTimeMillis()
        GlyphMonitorService.refreshIsland(this)
        hideSystemBars()
        DisplayRefreshHelper.applyLowestDisplayMode(window, display, lowHzEnabled)
        if (!isPreviewMode && proximitySensor != null) {
            sensorManager.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        isAodVisible = false
        if (!exitingExplicitly) {
            lastAodPauseMs = System.currentTimeMillis()
        }
        GlyphMonitorService.refreshIsland(this)
        runCatching { sensorManager.unregisterListener(this) }
        super.onPause()
    }

    override fun onDestroy() {
        isAodVisible = false
        ecoTimeoutJob?.cancel()
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_PROXIMITY) return
        val maxRange = event.sensor.maximumRange
        pocketCovered = event.values[0] < maxRange && event.values[0] < 5f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun scheduleEcoTimeoutIfNeeded(timeoutSec: Int) {
        ecoTimeoutJob?.cancel()
        if (timeoutSec > 0 && !isPreviewMode) {
            ecoTimeoutJob = lifecycleScope.launch {
                delay(timeoutSec * 1000L)
                finishAndRemoveTaskSafely()
            }
        }
    }

    private fun openNotification(item: AodNotificationItem) {
        runCatching {
            item.contentIntent?.send()
        }
        wakeToLockScreen()
    }

    /**
     * Exits AOD and immediately restores normal display brightness so Nothing OS's native
     * optical under-display fingerprint scanner and lock screen engage instantaneously.
     */
    private fun handoffToFingerprintUnlock() {
        if (isPreviewMode) {
            finishAndRemoveTaskSafely()
            return
        }
        applyAodBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        val kgm = getSystemService(KeyguardManager::class.java)
        if (kgm != null && !kgm.isDeviceLocked) {
            kgm.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = finishAndRemoveTaskSafely()
                override fun onDismissCancelled() = finishAndRemoveTaskSafely()
                override fun onDismissError() = finishAndRemoveTaskSafely()
            })
        } else {
            // Leaving Keyguard intact immediately reveals the Nothing OS lock screen
            // with the live optical UDFPS sensor ready at the exact bottom-center location.
            finishAndRemoveTaskSafely()
        }
    }

    private fun wakeToLockScreen() {
        applyAodBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        finishAndRemoveTaskSafely()
    }

    private fun applyAodBrightness(brightness: Float) {
        val attrs = window.attributes
        val clamped = if (brightness < 0f) {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        } else {
            brightness.coerceIn(0.01f, 0.85f)
        }
        if (attrs.screenBrightness != clamped) {
            attrs.screenBrightness = clamped
            window.attributes = attrs
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun finishAndRemoveTaskSafely() {
        exitingExplicitly = true
        isAodVisible = false
        lastAodPauseMs = 0L
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val ACTION_DISMISS_AOD = "com.glyph3a.aod.ACTION_DISMISS_AOD"
        const val EXTRA_PREVIEW_MODE = "extra_preview_mode"
        const val EXTRA_ECO_TIMEOUT_SEC = "extra_eco_timeout_sec"

        @Volatile
        var isAodVisible: Boolean = false
            private set

        @Volatile
        var lastAodResumeMs: Long = 0L
            private set

        @Volatile
        var lastAodPauseMs: Long = 0L
            private set

        fun launchPreview(context: Context) {
            val intent = Intent(context, AodActivity::class.java).apply {
                putExtra(EXTRA_PREVIEW_MODE, true)
                putExtra(EXTRA_ECO_TIMEOUT_SEC, 0)
            }
            context.startActivity(intent)
        }
    }
}
