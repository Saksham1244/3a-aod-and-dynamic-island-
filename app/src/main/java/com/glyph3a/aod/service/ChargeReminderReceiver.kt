package com.glyph3a.aod.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.MainActivity
import com.glyph3a.aod.R

class ChargeReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_PLUG_IN_REMINDER) return
        val targetLabel = intent.getStringExtra(EXTRA_TARGET_LABEL).orEmpty()

        val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            context,
            200,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(context, GlyphPulseApplication.CHARGE_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glyph_tile)
            .setContentTitle("Plug In Charger Now")
            .setContentText(
                if (targetLabel.isNotBlank()) {
                    "Plug in now so your Nothing Phone (3a) hits 100% around $targetLabel."
                } else {
                    "Optimal plug-in window reached for your scheduled 100% target."
                }
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        manager.notify(GlyphPulseApplication.PLUG_IN_REMINDER_ID, notif)
    }

    companion object {
        private const val ACTION_PLUG_IN_REMINDER = "com.glyph3a.aod.ACTION_PLUG_IN_REMINDER"
        private const val EXTRA_TARGET_LABEL = "extra_target_label"

        fun schedule(context: Context, triggerAtMs: Long, targetLabel: String) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = buildPendingIntent(context, targetLabel)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }

        fun cancel(context: Context) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            am.cancel(buildPendingIntent(context, ""))
        }

        private fun buildPendingIntent(context: Context, targetLabel: String): PendingIntent {
            val intent = Intent(context, ChargeReminderReceiver::class.java).apply {
                action = ACTION_PLUG_IN_REMINDER
                putExtra(EXTRA_TARGET_LABEL, targetLabel)
            }
            return PendingIntent.getBroadcast(
                context,
                201,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
