package com.glyph3a.aod.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.glyph3a.aod.GlyphPulseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        val app = context.applicationContext as GlyphPulseApplication
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settingsRepository.settingsFlow.first()
                if (settings.monitorServiceEnabled) {
                    GlyphMonitorService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
