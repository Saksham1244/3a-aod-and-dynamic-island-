package com.glyph3a.aod.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.aod.AodActivity
import com.glyph3a.aod.data.AodScheduleHelper
import com.glyph3a.aod.data.AppSettings

class AodScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_AOD_QUIET_START) return
        context.sendBroadcast(Intent(AodActivity.ACTION_DISMISS_AOD).setPackage(context.packageName))
        val app = context.applicationContext as? GlyphPulseApplication
        app?.glyphController?.turnOff()
    }

    companion object {
        private const val ACTION_AOD_QUIET_START = "com.glyph3a.aod.ACTION_AOD_QUIET_START"

        fun syncSchedule(context: Context, settings: AppSettings) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = buildPendingIntent(context)
            if (!settings.aodScheduleOffEnabled || !settings.monitorServiceEnabled) {
                am.cancel(pi)
                return
            }
            val now = System.currentTimeMillis()
            val nextStart = AodScheduleHelper.nextOccurrenceMs(
                now,
                settings.aodOffStartHour,
                settings.aodOffStartMinute
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextStart, pi)
        }

        fun cancel(context: Context) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            am.cancel(buildPendingIntent(context))
        }

        private fun buildPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, AodScheduleReceiver::class.java).setAction(ACTION_AOD_QUIET_START)
            return PendingIntent.getBroadcast(
                context,
                210,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
