package com.glyph3a.aod.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.data.AodMode
import com.glyph3a.aod.data.AodScheduleHelper
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.BluetoothBrand
import com.glyph3a.aod.data.BluetoothDeviceBattery
import com.glyph3a.aod.data.BluetoothDeviceKind
import com.glyph3a.aod.data.ChargingSpeedTier
import com.glyph3a.aod.glyph.GlyphConnectionState
import com.glyph3a.aod.ui.components.DotMatrixBatteryBar
import com.glyph3a.aod.ui.components.Phone3aGlyphVisualizer
import com.glyph3a.aod.ui.theme.NothingAmber
import com.glyph3a.aod.ui.theme.NothingBorder
import com.glyph3a.aod.ui.theme.NothingCard
import com.glyph3a.aod.ui.theme.NothingGreen
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite

@Composable
fun DashboardScreen(
    settings: AppSettings,
    battery: BatterySnapshot,
    bluetoothDevices: List<BluetoothDeviceBattery>,
    bluetoothGranted: Boolean,
    unreadCount: Int,
    connectionState: GlyphConnectionState,
    visualIntensities: List<Float>,
    isGlyphActive: Boolean,
    activeModeLabel: String,
    deviceModelLabel: String,
    overlayGranted: Boolean,
    islandAccessibilityGranted: Boolean,
    listenerGranted: Boolean,
    onPulseBattery: () -> Unit,
    onTurnOffGlyph: () -> Unit,
    onToggleContinuous: (Boolean) -> Unit,
    onToggleDynamicIsland: (Boolean) -> Unit,
    onExpandDynamicIsland: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSelectAodMode: (AodMode) -> Unit,
    onLaunchAodPreview: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onPinWidget: () -> Boolean,
    onOpenSetup: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "GLYPHPULSE 3A",
                        color = NothingWhite,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = deviceModelLabel.uppercase(),
                        color = NothingMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                StatusBadge(
                    text = if (connectionState == GlyphConnectionState.READY) "3A GLYPH OK" else "SIMULATOR",
                    color = if (connectionState == GlyphConnectionState.READY) NothingGreen else NothingAmber,
                    onClick = onOpenSetup
                )
            }
        }

        if (!overlayGranted || !listenerGranted) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1213)),
                    border = BorderStroke(1.dp, NothingRed.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSetup() }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = NothingRed
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Complete AOD Permissions",
                                color = NothingWhite,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            val missing = buildList {
                                if (!overlayGranted) add("Overlay for screen-off AOD")
                                if (!listenerGranted) add("Notification Access")
                            }.joinToString(" + ")
                            Text(
                                text = "Tap Setup to grant: $missing",
                                color = NothingMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // Live Glyph & Battery Hero Card
        item {
            val speedColor = when (battery.speedTier) {
                ChargingSpeedTier.SUPERFAST, ChargingSpeedTier.CHARGED -> NothingGreen
                ChargingSpeedTier.RAPID, ChargingSpeedTier.FAST -> Color(0xFF38BDF8)
                ChargingSpeedTier.WIRELESS -> Color(0xFFA78BFA)
                ChargingSpeedTier.SLOW -> NothingAmber
                ChargingSpeedTier.DISCHARGING -> NothingMuted
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = NothingCard),
                border = BorderStroke(1.dp, NothingBorder),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${battery.percent}%",
                                    color = NothingWhite,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (battery.isCharging) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = "Charging",
                                        tint = speedColor,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            val wattsPart = if (battery.isCharging && battery.displayWatts > 0.5f) {
                                "${battery.displayWatts}W • "
                            } else ""
                            Text(
                                text = "$wattsPart${battery.statusLabel} • ${battery.temperatureC}°C",
                                color = speedColor,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            StatusBadge(
                                text = battery.speedTier.badgeLabel,
                                color = speedColor
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isGlyphActive) "GLYPH: $activeModeLabel" else "GLYPH IDLE",
                                color = if (isGlyphActive) NothingGreen else NothingMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    DotMatrixBatteryBar(
                        percent = battery.percent,
                        isCharging = battery.isCharging,
                        segments = 20,
                        dotSize = 7.dp
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Phone3aGlyphVisualizer(
                        intensities = visualIntensities,
                        size = 205.dp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Phone (3a) 36-LED Glyph: C (20) Battery • A (11) Charge • B (5) Alerts ($unreadCount)",
                        color = NothingMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPulseBattery,
                            colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Show Battery on Glyph")
                        }
                        if (isGlyphActive) {
                            OutlinedButton(
                                onClick = onTurnOffGlyph,
                                border = BorderStroke(1.dp, NothingBorder),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Off", tint = NothingWhite, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E0E12))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Continuous Glyph Battery", color = NothingWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Keep rear LEDs showing battery level continuously", color = NothingMuted, fontSize = 12.sp)
                        }
                        Switch(
                            checked = settings.glyphContinuousMode,
                            onCheckedChange = onToggleContinuous,
                            colors = SwitchDefaults.colors(checkedTrackColor = NothingRed)
                        )
                    }
                }
            }
        }

        // Unified Phone + Bluetooth Devices Widget Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingCard),
                border = BorderStroke(1.dp, NothingBorder),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = NothingRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Bluetooth & Home Widget", color = NothingWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("Phone + all connected BT batteries in one widget", color = NothingMuted, fontSize = 12.sp)
                            }
                        }
                        IconButton(onClick = onRefreshBluetooth) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Bluetooth", tint = NothingWhite)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (!bluetoothGranted) {
                        OutlinedButton(
                            onClick = onRequestBluetoothPermission,
                            border = BorderStroke(1.dp, NothingRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Bluetooth Access for Device Batteries", color = NothingWhite, fontSize = 12.sp)
                        }
                    } else if (bluetoothDevices.isEmpty()) {
                        Text(
                            text = "No connected Bluetooth devices detected right now.",
                            color = NothingMuted,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E0E12))
                                .padding(12.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            bluetoothDevices.forEach { dev ->
                                val badgeColor = when (dev.brand) {
                                    BluetoothBrand.CMF -> Color(0xFFFF6B2B)
                                    BluetoothBrand.NOTHING -> NothingRed
                                    BluetoothBrand.NONE -> NothingMuted
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0E0E12))
                                        .border(1.dp, NothingBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val icon = when {
                                            dev.isTwsBuds -> Icons.Rounded.Headphones
                                            dev.kind == BluetoothDeviceKind.AUDIO -> Icons.Rounded.Headphones
                                            dev.kind == BluetoothDeviceKind.WEARABLE -> Icons.Rounded.Watch
                                            else -> Icons.Rounded.Bluetooth
                                        }
                                        Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = dev.displayName,
                                                color = NothingWhite,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = dev.productBadge,
                                                color = badgeColor,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        val split = dev.budsSplit
                                        if (split == null || !split.hasAnyValue()) {
                                            val pctText = dev.batteryPercent?.let { "$it%" } ?: "--%"
                                            val pctColor = when {
                                                dev.batteryPercent == null -> NothingMuted
                                                dev.batteryPercent <= 20 -> NothingRed
                                                else -> NothingGreen
                                            }
                                            Text(
                                                text = pctText,
                                                color = pctColor,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    val split = dev.budsSplit
                                    if (dev.isTwsBuds || (split != null && split.hasAnyValue())) {
                                        val slots = listOf(
                                            Triple("L", split?.leftPercent, split?.leftCharging == true),
                                            Triple("R", split?.rightPercent, split?.rightCharging == true),
                                            Triple("CASE", split?.casePercent, split?.caseCharging == true)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            slots.forEach { (slotLabel, pct, charging) ->
                                                val slotColor = when {
                                                    pct == null -> NothingMuted
                                                    charging -> Color(0xFF38BDF8)
                                                    pct <= 20 -> NothingRed
                                                    else -> NothingGreen
                                                }
                                                val valueText = pct?.let {
                                                    "$slotLabel $it%${if (charging) " ⚡" else ""}"
                                                } ?: "$slotLabel --%"
                                                Text(
                                                    text = valueText,
                                                    color = slotColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFF15151C))
                                                        .border(1.dp, Color(0xFF24242E), RoundedCornerShape(8.dp))
                                                        .padding(vertical = 5.dp),
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val pinned = onPinWidget()
                            if (!pinned) {
                                Toast.makeText(
                                    context,
                                    "Long-press your Nothing home screen -> Widgets -> GlyphPulse 3a",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F1F26)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.AddToHomeScreen, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Phone + BT Battery Widget to Home", color = NothingWhite, fontSize = 13.sp)
                    }
                }
            }
        }

        // Dynamic Island Hub Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingCard),
                border = BorderStroke(1.dp, NothingBorder),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = NothingRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Nothing Dynamic Island", color = NothingWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("Music player, volume, Glyph torch, timer & buds at cutout", color = NothingMuted, fontSize = 12.sp)
                            }
                        }
                        Switch(
                            checked = settings.dynamicIslandEnabled,
                            onCheckedChange = onToggleDynamicIsland,
                            colors = SwitchDefaults.colors(checkedTrackColor = NothingRed)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    if (!overlayGranted && !islandAccessibilityGranted) {
                        OutlinedButton(
                            onClick = onOpenSetup,
                            border = BorderStroke(1.dp, NothingRed),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Overlay or Accessibility Permission for Island", color = NothingWhite, fontSize = 12.sp)
                        }
                    } else {
                        if (!islandAccessibilityGranted) {
                            OutlinedButton(
                                onClick = onOpenAccessibilitySettings,
                                border = BorderStroke(1.dp, Color(0xFFFF6B2B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Wrap Around Selfie Camera (Enable Accessibility)", color = Color(0xFFFFB28B), fontSize = 12.sp)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        } else {
                            StatusBadge(
                                text = "ALIGNED ON SELFIE CAMERA CUTOUT",
                                color = NothingGreen
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onExpandDynamicIsland,
                                enabled = settings.dynamicIslandEnabled,
                                colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Expand Dynamic Island", color = NothingWhite, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onOpenSetup,
                                border = BorderStroke(1.dp, NothingBorder),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Options", color = NothingWhite, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Always-On Display Quick Control Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NothingCard),
                border = BorderStroke(1.dp, NothingBorder),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.NightlightRound, contentDescription = null, tint = NothingRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Always-On Display", color = NothingWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onLaunchAodPreview,
                            border = BorderStroke(1.dp, NothingBorder),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Preview", color = NothingWhite, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (settings.aodScheduleOffEnabled) {
                        val quietNow = AodScheduleHelper.isWithinQuietWindow(System.currentTimeMillis(), settings)
                        val fmt = java.text.SimpleDateFormat(
                            if (settings.use24HourClock) "HH:mm" else "hh:mm a",
                            java.util.Locale.getDefault()
                        )
                        val sCal = java.util.Calendar.getInstance().apply {
                            set(java.util.Calendar.HOUR_OF_DAY, settings.aodOffStartHour)
                            set(java.util.Calendar.MINUTE, settings.aodOffStartMinute)
                        }
                        val eCal = java.util.Calendar.getInstance().apply {
                            set(java.util.Calendar.HOUR_OF_DAY, settings.aodOffEndHour)
                            set(java.util.Calendar.MINUTE, settings.aodOffEndMinute)
                        }
                        StatusBadge(
                            text = if (quietNow) {
                                "AOD AUTO-OFF UNTIL ${fmt.format(eCal.time)}"
                            } else {
                                "AUTO-OFF: ${fmt.format(sCal.time)} -> ${fmt.format(eCal.time)}"
                            },
                            color = if (quietNow) NothingAmber else NothingMuted
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AodMode.entries.forEach { mode ->
                            val selected = settings.aodMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Color(0xFF1F1416) else Color(0xFF0E0E12))
                                    .border(
                                        1.dp,
                                        if (selected) NothingRed else NothingBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectAodMode(mode) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) NothingRed else Color(0xFF3A3A44))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(mode.label, color = NothingWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text(mode.description, color = NothingMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    onClick: () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}
