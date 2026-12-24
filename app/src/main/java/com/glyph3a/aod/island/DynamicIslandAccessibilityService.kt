package com.glyph3a.aod.island

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.glyph3a.aod.service.GlyphMonitorService

/**
 * Privacy-minimal AccessibilityService whose sole purpose is providing a trusted
 * TYPE_ACCESSIBILITY_OVERLAY window so the Dynamic Island wraps directly around the
 * Nothing Phone (3a) selfie camera punch-hole and receives touches above the status bar.
 * Window content reading is explicitly disabled in XML (canRetrieveWindowContent="false").
 */
class DynamicIslandAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        GlyphMonitorService.refreshIsland(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        GlyphMonitorService.refreshIsland(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        GlyphMonitorService.refreshIsland(this)
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: DynamicIslandAccessibilityService? = null
            private set

        fun isServiceEnabled(context: Context): Boolean {
            if (instance != null) return true
            val expected = ComponentName(context, DynamicIslandAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
