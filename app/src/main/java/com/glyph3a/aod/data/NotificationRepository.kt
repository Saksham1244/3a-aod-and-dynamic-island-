package com.glyph3a.aod.data

import android.app.PendingIntent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AodNotificationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val category: String? = null,
    val isMessagingStyle: Boolean = false,
    val isOngoing: Boolean = false,
    val isLowImportance: Boolean = false,
    val iconBitmap: ImageBitmap? = null,
    val contentIntent: PendingIntent? = null,
    val isDemo: Boolean = false
)

data class SeenAppEntry(
    val packageName: String,
    val appName: String
)

data class MediaPlaybackInfo(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val packageName: String,
    val appName: String = "",
    val artworkBitmap: Bitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val positionUpdateElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val sessionActivity: PendingIntent? = null
)

interface MediaControlDelegate {
    fun togglePlayPause()
    fun skipNext()
    fun skipPrevious()
    fun seekTo(positionMs: Long) {}
    fun openMediaApp() {}
}

object NotificationFilterEngine {
    val CORE_CATEGORIES = setOf("msg", "call", "alarm")

    val CORE_MESSAGE_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.nothing.dialer",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "org.thoughtcrime.securesms",
        "com.discord",
        "com.Slack",
        "com.microsoft.teams",
        "com.facebook.orca",
        "com.google.android.gm",
        "com.microsoft.office.outlook",
        "com.google.android.calendar"
    )

    fun shouldShowOnAod(
        item: AodNotificationItem,
        filterMode: NotificationFilterMode,
        customAllowedPackages: Set<String>
    ): Boolean {
        if (item.isDemo) return true
        if (item.isLowImportance) return false
        if (item.isOngoing && item.category != "call") return false

        if (filterMode == NotificationFilterMode.ALL_NOTIFICATIONS) {
            return true
        }

        if (item.packageName in customAllowedPackages) return true
        if (item.isMessagingStyle) return true
        if (item.category != null && item.category in CORE_CATEGORIES) return true
        return item.packageName in CORE_MESSAGE_PACKAGES
    }

    fun filterList(
        items: List<AodNotificationItem>,
        filterMode: NotificationFilterMode,
        customAllowedPackages: Set<String>
    ): List<AodNotificationItem> {
        return items.filter { shouldShowOnAod(it, filterMode, customAllowedPackages) }
    }
}

object NotificationRepository {
    private val _allNotifications = MutableStateFlow<List<AodNotificationItem>>(emptyList())
    val allNotifications: StateFlow<List<AodNotificationItem>> = _allNotifications.asStateFlow()

    private val _notifications = MutableStateFlow<List<AodNotificationItem>>(emptyList())
    val notifications: StateFlow<List<AodNotificationItem>> = _notifications.asStateFlow()

    private val _seenApps = MutableStateFlow<List<SeenAppEntry>>(emptyList())
    val seenApps: StateFlow<List<SeenAppEntry>> = _seenApps.asStateFlow()

    private val _lastNewNotificationTimestamp = MutableStateFlow(0L)
    val lastNewNotificationTimestamp: StateFlow<Long> = _lastNewNotificationTimestamp.asStateFlow()

    private val _mediaInfo = MutableStateFlow<MediaPlaybackInfo?>(null)
    val mediaInfo: StateFlow<MediaPlaybackInfo?> = _mediaInfo.asStateFlow()

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    @Volatile
    private var currentFilterMode: NotificationFilterMode = NotificationFilterMode.MAIN_MESSAGES_ONLY

    @Volatile
    private var currentCustomPackages: Set<String> = emptySet()

    @Volatile
    var mediaControlDelegate: MediaControlDelegate? = null

    fun setListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
    }

    fun updateFilterPolicy(
        filterMode: NotificationFilterMode,
        customAllowedPackages: Set<String>
    ) {
        currentFilterMode = filterMode
        currentCustomPackages = customAllowedPackages
        _notifications.value = NotificationFilterEngine.filterList(
            _allNotifications.value,
            filterMode,
            customAllowedPackages
        )
    }

    fun updateFromSystem(items: List<AodNotificationItem>, newlyPostedItems: List<AodNotificationItem>) {
        val currentDemos = _allNotifications.value.filter { it.isDemo }
        val combined = items + currentDemos
        _allNotifications.value = combined

        val filtered = NotificationFilterEngine.filterList(
            combined,
            currentFilterMode,
            currentCustomPackages
        )
        _notifications.value = filtered

        val seenMap = _seenApps.value.associateBy { it.packageName }.toMutableMap()
        items.forEach { item ->
            seenMap[item.packageName] = SeenAppEntry(item.packageName, item.appName)
        }
        _seenApps.value = seenMap.values.sortedBy { it.appName }

        val hasMainNewArrival = newlyPostedItems.any {
            NotificationFilterEngine.shouldShowOnAod(it, currentFilterMode, currentCustomPackages)
        }
        if (hasMainNewArrival) {
            _lastNewNotificationTimestamp.value = System.currentTimeMillis()
        }
    }

    fun updateMedia(info: MediaPlaybackInfo?) {
        _mediaInfo.value = info
    }

    fun toggleDemoNotifications() {
        val current = _allNotifications.value
        val hasDemo = current.any { it.isDemo }
        if (hasDemo) {
            _allNotifications.value = current.filterNot { it.isDemo }
        } else {
            val now = System.currentTimeMillis()
            val demoItems = listOf(
                AodNotificationItem(
                    key = "demo_1",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    title = "Alex Chen",
                    text = "Hey! Meet at 7 PM? Only main messages show on AOD.",
                    postTime = now - 60_000L,
                    category = "msg",
                    isMessagingStyle = true,
                    isDemo = true
                ),
                AodNotificationItem(
                    key = "demo_2",
                    packageName = "com.google.android.apps.messaging",
                    appName = "Messages",
                    title = "Samira",
                    text = "Reached home safely.",
                    postTime = now - 300_000L,
                    category = "msg",
                    isMessagingStyle = true,
                    isDemo = true
                )
            )
            _allNotifications.value = current + demoItems
            _lastNewNotificationTimestamp.value = now
        }
        _notifications.value = NotificationFilterEngine.filterList(
            _allNotifications.value,
            currentFilterMode,
            currentCustomPackages
        )
    }
}
