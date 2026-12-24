package com.glyph3a.aod.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.glyph3a.aod.aod.DisplayRefreshHelper
import com.glyph3a.aod.data.AodAccentTheme
import com.glyph3a.aod.data.AodMode
import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.AodScheduleHelper
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.ClockStyle
import com.glyph3a.aod.data.MediaPlaybackInfo
import com.glyph3a.aod.data.NotificationFilterEngine
import com.glyph3a.aod.data.NotificationFilterMode
import com.glyph3a.aod.data.NotificationPrivacyMode
import com.glyph3a.aod.data.SeenAppEntry
import com.glyph3a.aod.glyph.FocusTimerState
import com.glyph3a.aod.ui.components.AodDisplayContent
import com.glyph3a.aod.ui.components.SectionCard
import com.glyph3a.aod.ui.components.SelectablePill
import com.glyph3a.aod.ui.components.SettingSliderRow
import com.glyph3a.aod.ui.components.SettingToggleRow
import com.glyph3a.aod.ui.theme.NothingAmber
import com.glyph3a.aod.ui.theme.NothingBorder
import com.glyph3a.aod.ui.theme.NothingGreen
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AodDesignerScreen(
    settings: AppSettings,
    battery: BatterySnapshot,
    bluetoothDevices: List<BluetoothDeviceBattery>,
    focusTimer: FocusTimerState,
    notifications: List<AodNotificationItem>,
    seenApps: List<SeenAppEntry>,
    mediaInfo: MediaPlaybackInfo?,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onToggleCustomPackage: (String) -> Unit,
    onToggleDemoNotifications: () -> Unit,
    onLaunchFullscreenPreview: () -> Unit
) {
    val context = LocalContext.current
    val displayRateInfo = androidx.compose.runtime.remember {
        DisplayRefreshHelper.inspectDisplay(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Live AMOLED AOD Preview",
                subtitle = "Pure #000000 canvas with charging speed & distraction-free messages"
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(2.dp, NothingBorder, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AodDisplayContent(
                        settings = settings,
                        battery = battery,
                        notifications = notifications,
                        bluetoothDevices = bluetoothDevices,
                        focusTimer = focusTimer,
                        mediaInfo = mediaInfo,
                        isPreview = true,
                        onDismiss = onLaunchFullscreenPreview
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onLaunchFullscreenPreview,
                        colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fullscreen AOD")
                    }
                    OutlinedButton(
                        onClick = onToggleDemoNotifications,
                        border = BorderStroke(1.dp, NothingBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = NothingWhite)
                        Spacer(modifier = Modifier.width(6.dp))
                        val hasDemo = notifications.any { it.isDemo }
                        Text(if (hasDemo) "Clear Demo" else "Demo Msg", color = NothingWhite, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Distraction-Free Notification Filter",
                subtitle = "Only main notifications (WhatsApp, Messages, Calls) or customize"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotificationFilterMode.entries.forEach { mode ->
                        val selected = settings.notificationFilterMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color(0xFF1F1416) else Color(0xFF0E0E12))
                                .border(1.dp, if (selected) NothingRed else NothingBorder, RoundedCornerShape(14.dp))
                                .clickable { onUpdateSettings { it.copy(notificationFilterMode = mode) } }
                                .padding(12.dp)
                        ) {
                            Column {
                                Text(mode.label, color = NothingWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(mode.description, color = NothingMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (settings.notificationFilterMode == NotificationFilterMode.MAIN_MESSAGES_ONLY) {
                    val extraApps = seenApps.filterNot { it.packageName in NotificationFilterEngine.CORE_MESSAGE_PACKAGES }
                    if (extraApps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "ALLOW EXTRA APPS ON AOD (OPTIONAL)",
                            color = NothingMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            extraApps.forEach { entry ->
                                SelectablePill(
                                    label = entry.appName,
                                    selected = entry.packageName in settings.customAllowedPackages,
                                    onClick = { onToggleCustomPackage(entry.packageName) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "NOTIFICATION PRIVACY",
                    color = NothingMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NotificationPrivacyMode.entries.forEach { mode ->
                        SelectablePill(
                            label = mode.label,
                            selected = settings.notificationPrivacyMode == mode,
                            onClick = { onUpdateSettings { it.copy(notificationPrivacyMode = mode) } }
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Clock Design & Accent Color",
                subtitle = "Choose from 6 Nothing-style AOD layouts & accent colors"
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClockStyle.entries.forEach { style ->
                        SelectablePill(
                            label = style.label,
                            selected = settings.aodClockStyle == style,
                            onClick = { onUpdateSettings { it.copy(aodClockStyle = style) } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "ACCENT THEME",
                    color = NothingMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AodAccentTheme.entries.forEach { theme ->
                        val selected = settings.aodAccentTheme == theme
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(0xFF241316) else Color(0xFF0E0E12))
                                .border(1.dp, if (selected) Color(theme.colorHex) else NothingBorder, RoundedCornerShape(12.dp))
                                .clickable { onUpdateSettings { it.copy(aodAccentTheme = theme) } }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(theme.colorHex))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = theme.label,
                                color = if (selected) NothingWhite else NothingMuted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "24-Hour Clock Format",
                    subtitle = "Use 24h time (e.g., 23:25 instead of 11:25 PM)",
                    checked = settings.use24HourClock,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(use24HourClock = c) } }
                )
                SettingToggleRow(
                    title = "Show Developer / Owner Tag on AOD",
                    subtitle = "Displays your name cleanly on the Always-On Display",
                    checked = settings.aodShowOwnerTag,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodShowOwnerTag = c) } }
                )
                if (settings.aodShowOwnerTag) {
                    OutlinedTextField(
                        value = settings.ownerDisplayName,
                        onValueChange = { txt -> onUpdateSettings { it.copy(ownerDisplayName = txt) } },
                        label = { Text("AOD Owner / Signature Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Battery, Bluetooth & Power",
                subtitle = "Charging speed (Superfast/Rapidly), watts, BT & AMOLED burn-in protection"
            ) {
                SettingToggleRow(
                    title = "Charging Speed, Watts & ETA",
                    subtitle = "Shows SUPERFAST / RAPIDLY + wattage & time left on AOD",
                    checked = settings.aodShowBatteryDetails,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodShowBatteryDetails = c) } }
                )
                SettingToggleRow(
                    title = "Show Connected Bluetooth Batteries",
                    subtitle = "Displays connected earbuds/watch % cleanly under battery bar",
                    checked = settings.aodShowBluetoothBatteries,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodShowBluetoothBatteries = c) } }
                )
                SettingToggleRow(
                    title = "Now Playing Media Controls",
                    subtitle = "Off by default for distraction-free AOD",
                    checked = settings.aodShowMediaControls,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodShowMediaControls = c) } }
                )
                SettingSliderRow(
                    title = "AOD Screen Brightness",
                    valueText = "${(settings.aodBrightness * 100).roundToInt()}%",
                    value = settings.aodBrightness,
                    valueRange = 0.05f..0.75f,
                    onValueChange = { b -> onUpdateSettings { it.copy(aodBrightness = b) } }
                )
                SettingToggleRow(
                    title = "Drop AOD Refresh Rate to Minimum (${displayRateInfo.minModeHz} Hz)",
                    subtitle = if (displayRateInfo.has1HzLtpo) {
                        "Drops panel to 1 Hz LTPO + 1-min clock ticks"
                    } else {
                        "Drops AOD render rate to ${displayRateInfo.minModeHz} Hz (of ${displayRateInfo.maxModeHz} Hz max) + 1-min clock frames. Note: while locked with optical fingerprint armed, Nothing OS locks physical panel VSync at 120 Hz (PRIORITY_UDFPS)."
                    },
                    checked = settings.aodLowRefreshRate,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodLowRefreshRate = c) } }
                )
                SettingToggleRow(
                    title = "OLED Burn-In Pixel Shift",
                    subtitle = "Subtly shifts clock & widgets every 60 seconds",
                    checked = settings.aodPixelShift,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodPixelShift = c) } }
                )
                SettingToggleRow(
                    title = "Pocket / Face-Down Blackout",
                    subtitle = "Proximity sensor turns display black inside pockets",
                    checked = settings.aodPocketMode,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodPocketMode = c) } }
                )
                SettingToggleRow(
                    title = "Sync Rear Glyph with AOD",
                    subtitle = "Keep rear Phone (3a) Glyph battery active whenever AOD shows",
                    checked = settings.aodSyncGlyph,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodSyncGlyph = c) } }
                )

                if (settings.aodMode == AodMode.ECO_SMART) {
                    Spacer(modifier = Modifier.height(6.dp))
                    SettingToggleRow(
                        title = "Eco: Show While Charging",
                        subtitle = "Keep custom AOD active when phone is plugged in",
                        checked = settings.ecoShowOnCharging,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(ecoShowOnCharging = c) } }
                    )
                    SettingToggleRow(
                        title = "Eco: Wake on Main Notification",
                        subtitle = "Briefly display AOD when a main message arrives",
                        checked = settings.ecoShowOnNotification,
                        onCheckedChange = { c -> onUpdateSettings { it.copy(ecoShowOnNotification = c) } }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ECO NOTIFICATION TIMEOUT",
                        color = NothingMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30, 60).forEach { sec ->
                            SelectablePill(
                                label = "${sec}s",
                                selected = settings.ecoTimeoutSeconds == sec,
                                onClick = { onUpdateSettings { it.copy(ecoTimeoutSeconds = sec) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            val timePattern = if (settings.use24HourClock) "HH:mm" else "hh:mm a"
            val fmt = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }
            val startLabel = remember(settings.aodOffStartHour, settings.aodOffStartMinute, timePattern) {
                val c = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, settings.aodOffStartHour)
                    set(Calendar.MINUTE, settings.aodOffStartMinute)
                }
                fmt.format(c.time)
            }
            val endLabel = remember(settings.aodOffEndHour, settings.aodOffEndMinute, timePattern) {
                val c = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, settings.aodOffEndHour)
                    set(Calendar.MINUTE, settings.aodOffEndMinute)
                }
                fmt.format(c.time)
            }
            val isQuietNow = AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), settings)

            SectionCard(
                title = "AOD Auto-Off Schedule",
                subtitle = "Set hours when AOD doesn't matter so it turns off automatically"
            ) {
                SettingToggleRow(
                    title = "Enable AOD Auto-Off Window",
                    subtitle = "Automatically turns off AOD and keeps screen dark during selected hours",
                    checked = settings.aodScheduleOffEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(aodScheduleOffEnabled = c) } }
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E0E12))
                            .border(1.dp, NothingBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        onUpdateSettings {
                                            it.copy(
                                                aodScheduleOffEnabled = true,
                                                aodOffStartHour = h,
                                                aodOffStartMinute = m
                                            )
                                        }
                                    },
                                    settings.aodOffStartHour,
                                    settings.aodOffStartMinute,
                                    settings.use24HourClock
                                ).show()
                            }
                            .padding(12.dp)
                    ) {
                        Text("TURN OFF AT", color = NothingMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(startLabel, color = NothingWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E0E12))
                            .border(1.dp, NothingBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        onUpdateSettings {
                                            it.copy(
                                                aodScheduleOffEnabled = true,
                                                aodOffEndHour = h,
                                                aodOffEndMinute = m
                                            )
                                        }
                                    },
                                    settings.aodOffEndHour,
                                    settings.aodOffEndMinute,
                                    settings.use24HourClock
                                ).show()
                            }
                            .padding(12.dp)
                    ) {
                        Text("RESUME AT", color = NothingMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(endLabel, color = NothingWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }

                if (settings.aodScheduleOffEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isQuietNow) {
                            "STATUS: AOD CURRENTLY AUTO-OFF UNTIL $endLabel"
                        } else {
                            "STATUS: AOD ACTIVE • AUTO-OFF AT $startLabel"
                        },
                        color = if (isQuietNow) NothingAmber else NothingGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
