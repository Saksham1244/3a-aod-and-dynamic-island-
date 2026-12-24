package com.glyph3a.aod.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.glyph3a.aod.GlyphPulseApplication
import com.glyph3a.aod.MainActivity
import com.glyph3a.aod.R
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothBrand
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.ChargingSpeedTier
import com.glyph3a.aod.data.NotificationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class GlyphBatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as GlyphPulseApplication
        app.batteryRepository.refresh()
        app.bluetoothBatteryRepository.refresh()
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as GlyphPulseApplication
        when (intent.action) {
            ACTION_REFRESH -> {
                app.batteryRepository.refresh()
                app.bluetoothBatteryRepository.refresh(forceNothingSpp = true)
                requestWidgetUpdate(context)
            }

            ACTION_PULSE_GLYPH -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Main.immediate).launch {
                    try {
                        val settings = runCatching { app.settingsRepository.settingsFlow.first() }
                            .getOrDefault(AppSettings())
                        app.batteryRepository.refresh()
                        app.glyphController.pulseBattery(
                            snapshot = app.batteryRepository.snapshot.value,
                            hasUnreadNotifications = NotificationRepository.notifications.value.isNotEmpty(),
                            settings = settings,
                            reason = "Home Widget"
                        )
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private data class BtWidgetRowIds(
        val rowId: Int,
        val kindId: Int,
        val nameId: Int,
        val pctId: Int,
        val splitContainerId: Int,
        val leftId: Int,
        val rightId: Int,
        val caseId: Int
    )

    companion object {
        const val ACTION_REFRESH = "com.glyph3a.aod.WIDGET_REFRESH"
        const val ACTION_PULSE_GLYPH = "com.glyph3a.aod.WIDGET_PULSE_GLYPH"

        private val BT_ROWS = listOf(
            BtWidgetRowIds(
                R.id.widget_bt_row_0, R.id.widget_bt_kind_0, R.id.widget_bt_name_0, R.id.widget_bt_pct_0,
                R.id.widget_bt_split_0, R.id.widget_bt_left_0, R.id.widget_bt_right_0, R.id.widget_bt_case_0
            ),
            BtWidgetRowIds(
                R.id.widget_bt_row_1, R.id.widget_bt_kind_1, R.id.widget_bt_name_1, R.id.widget_bt_pct_1,
                R.id.widget_bt_split_1, R.id.widget_bt_left_1, R.id.widget_bt_right_1, R.id.widget_bt_case_1
            ),
            BtWidgetRowIds(
                R.id.widget_bt_row_2, R.id.widget_bt_kind_2, R.id.widget_bt_name_2, R.id.widget_bt_pct_2,
                R.id.widget_bt_split_2, R.id.widget_bt_left_2, R.id.widget_bt_right_2, R.id.widget_bt_case_2
            )
        )

        fun requestWidgetUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, GlyphBatteryWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                updateWidgets(appContext, manager, ids)
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as GlyphPulseApplication
            val battery = app.batteryRepository.snapshot.value
            val btHasPermission = app.bluetoothBatteryRepository.hasPermission.value
            val btDevices = app.bluetoothBatteryRepository.devices.value

            appWidgetIds.forEach { widgetId ->
                val views = buildRemoteViews(context, battery, btHasPermission, btDevices)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            battery: BatterySnapshot,
            btHasPermission: Boolean,
            btDevices: List<BluetoothDeviceBattery>
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_glyph_battery)

            views.setTextViewText(R.id.widget_phone_percent, "${battery.percent}%")
            val wattsText = if (battery.isCharging && battery.displayWatts > 0.5f) {
                " • ${battery.displayWatts}W"
            } else ""
            val etaText = if (battery.isCharging && battery.timeToFullMinutes != null) {
                " • ~${battery.timeToFullMinutes}m"
            } else ""
            views.setTextViewText(
                R.id.widget_phone_status,
                "${battery.statusLabel}$wattsText$etaText"
            )

            views.setTextViewText(R.id.widget_speed_badge, battery.speedTier.badgeLabel)
            val badgeColor = when (battery.speedTier) {
                ChargingSpeedTier.SUPERFAST -> Color.parseColor("#4ADE80")
                ChargingSpeedTier.RAPID, ChargingSpeedTier.FAST -> Color.parseColor("#38BDF8")
                ChargingSpeedTier.WIRELESS -> Color.parseColor("#A78BFA")
                ChargingSpeedTier.SLOW -> Color.parseColor("#FBBF24")
                ChargingSpeedTier.CHARGED -> Color.parseColor("#4ADE80")
                ChargingSpeedTier.DISCHARGING -> if (battery.percent <= 20) {
                    Color.parseColor("#D71921")
                } else {
                    Color.parseColor("#D4D4DC")
                }
            }
            views.setTextColor(R.id.widget_speed_badge, badgeColor)

            views.setImageViewBitmap(
                R.id.widget_dots_bar,
                renderDotMatrixBarBitmap(battery.percent, battery.isCharging)
            )

            // Bluetooth rows (up to 3 visible; Nothing & CMF products prioritized)
            if (!btHasPermission) {
                views.setViewVisibility(R.id.widget_bt_empty, View.VISIBLE)
                views.setTextViewText(R.id.widget_bt_empty, "Tap widget to grant Bluetooth access")
                BT_ROWS.forEach { views.setViewVisibility(it.rowId, View.GONE) }
                views.setViewVisibility(R.id.widget_bt_more, View.GONE)
            } else if (btDevices.isEmpty()) {
                views.setViewVisibility(R.id.widget_bt_empty, View.VISIBLE)
                views.setTextViewText(R.id.widget_bt_empty, "No connected Bluetooth devices")
                BT_ROWS.forEach { views.setViewVisibility(it.rowId, View.GONE) }
                views.setViewVisibility(R.id.widget_bt_more, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_bt_empty, View.GONE)
                BT_ROWS.forEachIndexed { idx, row ->
                    val device = btDevices.getOrNull(idx)
                    if (device == null) {
                        views.setViewVisibility(row.rowId, View.GONE)
                    } else {
                        bindBluetoothRow(views, row, device)
                    }
                }
                if (btDevices.size > 3) {
                    views.setViewVisibility(R.id.widget_bt_more, View.VISIBLE)
                    views.setTextViewText(
                        R.id.widget_bt_more,
                        "+${btDevices.size - 3} more Bluetooth device(s)"
                    )
                } else {
                    views.setViewVisibility(R.id.widget_bt_more, View.GONE)
                }
            }

            // Click actions
            val openAppIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

            val refreshIntent = PendingIntent.getBroadcast(
                context,
                11,
                Intent(context, GlyphBatteryWidgetProvider::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshIntent)

            val pulseIntent = PendingIntent.getBroadcast(
                context,
                12,
                Intent(context, GlyphBatteryWidgetProvider::class.java).setAction(ACTION_PULSE_GLYPH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_pulse_btn, pulseIntent)

            return views
        }

        private fun bindBluetoothRow(
            views: RemoteViews,
            row: BtWidgetRowIds,
            device: BluetoothDeviceBattery
        ) {
            views.setViewVisibility(row.rowId, View.VISIBLE)
            val badgeColor = when (device.brand) {
                BluetoothBrand.CMF -> Color.parseColor("#FF6B2B")
                BluetoothBrand.NOTHING -> Color.parseColor("#D71921")
                BluetoothBrand.NONE -> Color.parseColor("#D71921")
            }
            views.setTextViewText(row.kindId, device.productBadge)
            views.setTextColor(row.kindId, badgeColor)
            views.setTextViewText(row.nameId, device.displayName)

            val split = device.budsSplit
            val showSplit = device.isTwsBuds || (split != null && split.hasAnyValue())
            if (showSplit) {
                views.setViewVisibility(row.splitContainerId, View.VISIBLE)
                bindBudsSlot(views, row.leftId, "L", split?.leftPercent, split?.leftCharging == true)
                bindBudsSlot(views, row.rightId, "R", split?.rightPercent, split?.rightCharging == true)
                bindBudsSlot(views, row.caseId, "CASE", split?.casePercent, split?.caseCharging == true)

                if (split == null || !split.hasAnyValue()) {
                    val pctText = device.batteryPercent?.let { "$it%" } ?: "--%"
                    views.setViewVisibility(row.pctId, View.VISIBLE)
                    views.setTextViewText(row.pctId, pctText)
                    views.setTextColor(row.pctId, batteryColor(device.batteryPercent))
                } else {
                    views.setViewVisibility(row.pctId, View.GONE)
                }
            } else {
                views.setViewVisibility(row.splitContainerId, View.GONE)
                views.setViewVisibility(row.pctId, View.VISIBLE)
                val pctText = device.batteryPercent?.let { "$it%" } ?: "--%"
                views.setTextViewText(row.pctId, pctText)
                views.setTextColor(row.pctId, batteryColor(device.batteryPercent))
            }
        }

        private fun bindBudsSlot(
            views: RemoteViews,
            viewId: Int,
            label: String,
            percent: Int?,
            charging: Boolean
        ) {
            val text = percent?.let {
                "$label $it%${if (charging) "+" else ""}"
            } ?: "$label --%"
            val color = when {
                percent == null -> Color.parseColor("#9494A0")
                charging -> Color.parseColor("#38BDF8")
                percent <= 20 -> Color.parseColor("#D71921")
                else -> Color.parseColor("#4ADE80")
            }
            views.setTextViewText(viewId, text)
            views.setTextColor(viewId, color)
        }

        private fun batteryColor(percent: Int?): Int = when {
            percent == null -> Color.parseColor("#9494A0")
            percent <= 20 -> Color.parseColor("#D71921")
            else -> Color.parseColor("#4ADE80")
        }

        private fun renderDotMatrixBarBitmap(percent: Int, isCharging: Boolean): Bitmap {
            val segments = 20
            val w = 440
            val h = 24
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val litCount = ((percent.coerceIn(0, 100) / 100f) * segments).roundToInt()

            val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when {
                    isCharging -> Color.parseColor("#4ADE80")
                    percent <= 20 -> Color.parseColor("#D71921")
                    else -> Color.WHITE
                }
            }
            val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#25252D")
            }

            val step = w.toFloat() / segments
            val radius = 7.5f
            val cy = h / 2f
            for (i in 0 until segments) {
                val cx = i * step + step / 2f
                val isLit = i < litCount || (percent > 0 && i == 0)
                canvas.drawCircle(cx, cy, radius, if (isLit) activePaint else dimPaint)
            }
            return bmp
        }
    }
}
