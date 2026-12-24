package com.glyph3a.aod.aod

import android.service.dreams.DreamService
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.NotificationRepository
import com.glyph3a.aod.ui.components.AodDisplayContent
import com.glyph3a.aod.ui.theme.GlyphPulseTheme

/**
 * Android DreamService (Screen Saver) integration so users can also select GlyphPulse 3a AOD
 * in Android Settings -> Display -> Screen Saver while charging or docked.
 */
class AodDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = false

        val app = application as GlyphPulseApplication
        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AodDreamService)
            setViewTreeSavedStateRegistryOwner(this@AodDreamService)
            setContent {
                val settings by app.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
                val battery by app.batteryRepository.snapshot.collectAsState()
                val bluetoothDevices by app.bluetoothBatteryRepository.devices.collectAsState()
                val focusTimer by app.glyphController.focusTimerState.collectAsState()
                val notifications by NotificationRepository.notifications.collectAsState()
                val mediaInfo by NotificationRepository.mediaInfo.collectAsState()

                LaunchedEffect(settings.aodLowRefreshRate) {
                    window?.let { w ->
                        DisplayRefreshHelper.applyLowestDisplayMode(w, w.decorView.display, settings.aodLowRefreshRate)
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
                        isPreview = false,
                        onDismiss = { finish() },
                        onNotificationClick = { item ->
                            runCatching { item.contentIntent?.send() }
                            finish()
                        },
                        onMediaPlayPause = { NotificationRepository.mediaControlDelegate?.togglePlayPause() },
                        onMediaNext = { NotificationRepository.mediaControlDelegate?.skipNext() },
                        onMediaPrevious = { NotificationRepository.mediaControlDelegate?.skipPrevious() }
                    )
                }
            }
        }
        setContentView(composeView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDreamingStopped()
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }
}
