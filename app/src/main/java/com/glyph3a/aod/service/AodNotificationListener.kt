package com.glyph3a.aod.service

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.MediaControlDelegate
import com.glyph3a.aod.data.MediaPlaybackInfo
import com.glyph3a.aod.data.NotificationRepository

class AodNotificationListener : NotificationListenerService() {
    private var mediaSessionManager: MediaSessionManager? = null
    private var activeMediaController: MediaController? = null
    private val iconCache = mutableMapOf<String, ImageBitmap>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindMediaController(controllers?.firstOrNull())
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishMediaInfo()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishMediaInfo()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationRepository.setListenerConnected(true)
        setupMediaObserver()
        syncNotifications(newlyPosted = null)
    }

    override fun onListenerDisconnected() {
        NotificationRepository.setListenerConnected(false)
        teardownMediaObserver()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = if (sbn != null && !isHardIgnored(sbn)) toAodItem(sbn) else null
        syncNotifications(newlyPosted = posted)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        syncNotifications(newlyPosted = null)
    }

    override fun onDestroy() {
        teardownMediaObserver()
        super.onDestroy()
    }

    private fun setupMediaObserver() {
        runCatching {
            val component = ComponentName(this, AodNotificationListener::class.java)
            mediaSessionManager = getSystemService(MediaSessionManager::class.java)
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, component)
            val current = mediaSessionManager?.getActiveSessions(component)?.firstOrNull()
            bindMediaController(current)
            NotificationRepository.mediaControlDelegate = object : MediaControlDelegate {
                override fun togglePlayPause() {
                    val controller = activeMediaController ?: return
                    val state = controller.playbackState?.state
                    if (state == PlaybackState.STATE_PLAYING) {
                        controller.transportControls.pause()
                    } else {
                        controller.transportControls.play()
                    }
                }

                override fun skipNext() {
                    activeMediaController?.transportControls?.skipToNext()
                }

                override fun skipPrevious() {
                    activeMediaController?.transportControls?.skipToPrevious()
                }

                override fun seekTo(positionMs: Long) {
                    activeMediaController?.transportControls?.seekTo(positionMs.coerceAtLeast(0L))
                }

                override fun openMediaApp() {
                    val controller = activeMediaController ?: return
                    val pending = controller.sessionActivity
                    if (pending != null) {
                        runCatching { pending.send() }
                        return
                    }
                    val launch = packageManager.getLaunchIntentForPackage(controller.packageName)
                    if (launch != null) {
                        launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { startActivity(launch) }
                    }
                }
            }
        }
    }

    private fun teardownMediaObserver() {
        runCatching {
            activeMediaController?.unregisterCallback(mediaCallback)
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        }
        activeMediaController = null
        NotificationRepository.mediaControlDelegate = null
        NotificationRepository.updateMedia(null)
    }

    private fun bindMediaController(controller: MediaController?) {
        if (activeMediaController?.sessionToken == controller?.sessionToken) {
            publishMediaInfo()
            return
        }
        activeMediaController?.unregisterCallback(mediaCallback)
        activeMediaController = controller
        controller?.registerCallback(mediaCallback)
        publishMediaInfo()
    }

    private fun publishMediaInfo() {
        val controller = activeMediaController
        if (controller == null) {
            NotificationRepository.updateMedia(null)
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        if (title.isBlank()) {
            NotificationRepository.updateMedia(null)
            return
        }
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val playbackState = controller.playbackState
        val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val positionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L
        val lastPosTime = playbackState?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()
        val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1.0f

        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: resolveAppRawBitmap(controller.packageName)
        val scaledArt = rawArt?.let { scaleSquareBitmap(it, 96) }

        val appName = runCatching {
            val info = packageManager.getApplicationInfo(controller.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(controller.packageName.substringAfterLast('.'))

        NotificationRepository.updateMedia(
            MediaPlaybackInfo(
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                packageName = controller.packageName,
                appName = appName,
                artworkBitmap = scaledArt,
                durationMs = durationMs,
                positionMs = positionMs,
                positionUpdateElapsedMs = lastPosTime,
                playbackSpeed = speed,
                sessionActivity = controller.sessionActivity
            )
        )
    }

    private fun resolveAppRawBitmap(pkg: String): Bitmap? {
        val drawable = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull() ?: return null
        return drawableToBitmap(drawable, 72)
    }

    private fun scaleSquareBitmap(src: Bitmap, maxDim: Int): Bitmap? = runCatching {
        if (src.width <= maxDim && src.height <= maxDim) src
        else {
            val ratio = minOf(maxDim.toFloat() / src.width, maxDim.toFloat() / src.height)
            Bitmap.createScaledBitmap(
                src,
                (src.width * ratio).toInt().coerceAtLeast(1),
                (src.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        }
    }.getOrNull()

    private fun syncNotifications(newlyPosted: AodNotificationItem?) {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val items = active
            .asSequence()
            .filterNot { isHardIgnored(it) }
            .sortedByDescending { it.postTime }
            .take(20)
            .map { sbn -> toAodItem(sbn) }
            .toList()
        NotificationRepository.updateFromSystem(
            items = items,
            newlyPostedItems = listOfNotNull(newlyPosted)
        )
    }

    private fun isHardIgnored(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == applicationContext.packageName &&
            sbn.id == GlyphPulseApplication.MONITOR_NOTIFICATION_ID
        ) {
            return true
        }
        val flags = sbn.notification.flags
        return (flags and Notification.FLAG_GROUP_SUMMARY) != 0
    }

    private fun toAodItem(sbn: StatusBarNotification): AodNotificationItem {
        val notif = sbn.notification
        val extras = notif.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = (bigText ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()).orEmpty()

        val template = extras?.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val hasMessages = extras?.containsKey(Notification.EXTRA_MESSAGES) == true
        val isMessagingStyle = hasMessages || template.contains("MessagingStyle")
        val isOngoing = (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0
        @Suppress("DEPRECATION")
        val isLowImportance = notif.priority <= Notification.PRIORITY_MIN

        val appName = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName.substringAfterLast('.'))

        val iconBitmap = resolveIcon(sbn)

        return AodNotificationItem(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            text = text,
            postTime = sbn.postTime,
            category = notif.category,
            isMessagingStyle = isMessagingStyle,
            isOngoing = isOngoing,
            isLowImportance = isLowImportance,
            iconBitmap = iconBitmap,
            contentIntent = notif.contentIntent
        )
    }

    private fun resolveIcon(sbn: StatusBarNotification): ImageBitmap? {
        val cacheKey = sbn.packageName
        iconCache[cacheKey]?.let { return it }

        val drawable = runCatching {
            packageManager.getApplicationIcon(sbn.packageName)
        }.getOrNull() ?: return null

        val bmp = drawableToBitmap(drawable, 64) ?: return null
        val imageBitmap = bmp.asImageBitmap()
        if (iconCache.size < 40) {
            iconCache[cacheKey] = imageBitmap
        }
        return imageBitmap
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap? = runCatching {
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()
}
