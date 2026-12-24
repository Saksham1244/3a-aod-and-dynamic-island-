package com.glyph3a.aod.ui.screens

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.ChargeLimitCap
import com.glyph3a.aod.data.ChargePlanStatus
import com.glyph3a.aod.data.ChargePlannerEngine
import com.glyph3a.aod.ui.components.SectionCard
import com.glyph3a.aod.ui.components.SelectablePill
import com.glyph3a.aod.ui.components.SettingToggleRow
import com.glyph3a.aod.ui.theme.NothingAmber
import com.glyph3a.aod.ui.theme.NothingBorder
import com.glyph3a.aod.ui.theme.NothingGreen
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ChargePlanScreen(
    settings: AppSettings,
    battery: BatterySnapshot,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val nowMs = remember(battery.percent, battery.isCharging, settings) { System.currentTimeMillis() }
    val targetMs = remember(nowMs, settings.chargeTargetHour, settings.chargeTargetMinute) {
        ChargePlannerEngine.nextTargetEpochMs(nowMs, settings.chargeTargetHour, settings.chargeTargetMinute)
    }
    val plan = remember(battery, settings, nowMs, targetMs) {
        ChargePlannerEngine.computePlan(
            battery = battery,
            cap = settings.chargeLimitCap,
            targetTimeEnabled = settings.chargeTargetTimeEnabled,
            targetReadyEpochMs = targetMs,
            nowMs = nowMs
        )
    }

    val timePattern = if (settings.use24HourClock) "HH:mm" else "hh:mm a"
    val timeFormat = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }
    val targetFormatted = remember(settings.chargeTargetHour, settings.chargeTargetMinute, timePattern) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.chargeTargetHour)
            set(Calendar.MINUTE, settings.chargeTargetMinute)
        }
        timeFormat.format(cal.time)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Live Charge Plan Status",
                subtitle = "${battery.percent}% • ${battery.statusLabel}" +
                    if (battery.isCharging && battery.displayWatts > 0.5f) " (${battery.displayWatts}W)" else ""
            ) {
                val (headline, subtext, badgeColor) = when (plan.status) {
                    ChargePlanStatus.AT_CAP_UNPLUG -> Triple(
                        "CAP ${plan.capPercent}% REACHED — UNPLUG",
                        "Battery is at ${battery.percent}%. Unplug charger or confirm Nothing OS Charging Assistant cut off power.",
                        NothingRed
                    )
                    ChargePlanStatus.WILL_FINISH_EARLY -> Triple(
                        "FINISHES ${formatDuration(plan.minutesEarly)} EARLY",
                        "At current speed (${battery.displayWatts.takeIf { it > 0.5f } ?: 25f}W), 100% completes around ${timeFormat.format(Date(plan.estimatedFinishEpochMs))}, before your $targetFormatted target. Enable Nothing Smart Charging or plug in at ${timeFormat.format(Date(plan.recommendedPlugInEpochMs))}.",
                        NothingAmber
                    )
                    ChargePlanStatus.PLUG_IN_LATER -> Triple(
                        "PLUG IN AT ${timeFormat.format(Date(plan.recommendedPlugInEpochMs))}",
                        "Needs ~${plan.estimatedMinutesToFull} min to reach 100%. Plugging in around ${timeFormat.format(Date(plan.recommendedPlugInEpochMs))} avoids finishing before $targetFormatted (reminder scheduled).",
                        NothingGreen
                    )
                    ChargePlanStatus.TARGET_READY -> Triple(
                        "100% TARGET READY",
                        "Battery is already at 100% for your $targetFormatted schedule.",
                        NothingGreen
                    )
                    ChargePlanStatus.ON_TRACK -> Triple(
                        if (settings.chargeLimitCap != ChargeLimitCap.OFF) {
                            "TARGETING ${plan.capPercent}% CAP (~${plan.estimatedMinutesToCap}m)"
                        } else {
                            "CHARGING TOWARD $targetFormatted"
                        },
                        "Estimated 100% completion: ${timeFormat.format(Date(plan.estimatedFinishEpochMs))}.",
                        NothingGreen
                    )
                    ChargePlanStatus.NO_PLAN -> Triple(
                        "NO CAP OR SCHEDULE SET",
                        "Pick a 70/80/90% charge cap or set a 100% ready time below.",
                        NothingMuted
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0E12))
                        .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = headline,
                        color = badgeColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = subtext, color = Color(0xFFD0D0DC), fontSize = 12.sp)
                }
            }
        }

        item {
            SectionCard(
                title = "Stop Charging Cap (70 / 80 / 90%)",
                subtitle = "Alerts & flashes Glyph when target % is reached"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChargeLimitCap.entries.forEach { cap ->
                        SelectablePill(
                            label = if (cap == ChargeLimitCap.OFF) "Off" else "${cap.percent}%",
                            selected = settings.chargeLimitCap == cap,
                            onClick = { onUpdateSettings { it.copy(chargeLimitCap = cap) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "Vibrate & High-Priority Unplug Alert",
                    subtitle = "Vibrate and post unplug alert when cap is reached",
                    checked = settings.chargeCapVibrateAlert,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(chargeCapVibrateAlert = c) } }
                )
                SettingToggleRow(
                    title = "Flash Rear Phone (3a) Glyph at Cap",
                    subtitle = "Pulses rear LEDs when battery hits 70/80/90%",
                    checked = settings.chargeCapGlyphAlert,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(chargeCapGlyphAlert = c) } }
                )
            }
        }

        item {
            SectionCard(
                title = "100% Ready Time (Not Earlier)",
                subtitle = "Schedule the exact time you want 100% ready"
            ) {
                SettingToggleRow(
                    title = "Enable Target 100% Time",
                    subtitle = "Calculates plug-in window and warns if charging will finish too early",
                    checked = settings.chargeTargetTimeEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(chargeTargetTimeEnabled = c) } }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0E12))
                        .border(1.dp, NothingBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    onUpdateSettings {
                                        it.copy(
                                            chargeTargetTimeEnabled = true,
                                            chargeTargetHour = hour,
                                            chargeTargetMinute = minute
                                        )
                                    }
                                },
                                settings.chargeTargetHour,
                                settings.chargeTargetMinute,
                                settings.use24HourClock
                            ).show()
                        }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = NothingRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Target 100% Time", color = NothingMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                text = targetFormatted,
                                color = NothingWhite,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Text("CHANGE", color = NothingRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            SectionCard(
                title = "Nothing OS Hardware Cut-Off",
                subtitle = "Required for electrical power cut-off on unrooted Android"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0E0E12))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = NothingAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Android blocks third-party apps from electrically cutting off USB-C charging. Enable Custom Charging Mode (70% / 80% / 90%) or Smart Charging in Nothing OS Battery Settings below so the system cuts power automatically while GlyphPulse 3a tracks your target time, AOD banner, and Glyph alerts.",
                        color = Color(0xFFD0D0DC),
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { openNothingChargingAssistant(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Nothing OS Charging Assistant")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { openBatteryHealth(context) },
                    border = BorderStroke(1.dp, NothingBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Nothing Battery Health", color = NothingWhite, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun formatDuration(totalMinutes: Long): String {
    val mins = totalMinutes.coerceAtLeast(0)
    val h = mins / 60
    val m = mins % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun openNothingChargingAssistant(context: Context) {
    val candidates = listOf(
        Intent("com.nothing.settings.ACTION_CHARGING_ASSISTANT"),
        Intent("com.android.settings.fuelgauge.ACTION_BATTERY_HEALTH"),
        Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
        Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
    )
    for (intent in candidates) {
        val ok = runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
        if (ok) return
    }
}

private fun openBatteryHealth(context: Context) {
    val candidates = listOf(
        Intent("com.android.settings.fuelgauge.ACTION_BATTERY_HEALTH"),
        Intent("com.nothing.settings.fuelgauge.information.ACTION_BATTERY_INFORMATION"),
        Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
    )
    for (intent in candidates) {
        val ok = runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
        if (ok) return
    }
}
