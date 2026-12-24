package com.glyph3a.aod.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.BuildConfig
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.glyph.GlyphConnectionState
import com.glyph3a.aod.ui.components.SectionCard
import com.glyph3a.aod.ui.components.SettingToggleRow
import com.glyph3a.aod.ui.theme.NothingAmber
import com.glyph3a.aod.ui.theme.NothingBorder
import com.glyph3a.aod.ui.theme.NothingCard
import com.glyph3a.aod.ui.theme.NothingGreen
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite

@Composable
fun SetupScreen(
    settings: AppSettings,
    connectionState: GlyphConnectionState,
    isPhone3aHardware: Boolean,
    deviceModelLabel: String,
    overlayGranted: Boolean,
    islandAccessibilityGranted: Boolean,
    listenerGranted: Boolean,
    postNotifGranted: Boolean,
    bluetoothGranted: Boolean,
    batteryOptIgnored: Boolean,
    onRequestPostNotifications: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onReinitGlyphSdk: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val adbDebugCmd = "adb shell settings put global nt_glyph_interface_debug_enable 1"
    var showLegalDialog by remember { mutableStateOf(false) }

    if (showLegalDialog) {
        AlertDialog(
            onDismissRequest = { showLegalDialog = false },
            containerColor = NothingCard,
            title = {
                Text(
                    text = "LEGAL, PRIVACY & CAPABILITIES",
                    color = NothingWhite,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LegalBlock(
                        title = "DEVELOPER & VERSION",
                        body = "GlyphPulse 3a v${BuildConfig.VERSION_NAME}\nDeveloped by Saksham Bhuhsan Asthana\nIndependent companion app built specifically for Nothing Phone (3a) (model A059)."
                    )
                    LegalBlock(
                        title = "PRIVACY POLICY (100% LOCAL)",
                        body = "All battery telemetry, Bluetooth device names/levels, notification previews, schedules, and sensor events stay strictly in device memory and local DataStore. This app has zero internet permissions, zero analytics, zero ads, and transmits nothing off your phone."
                    )
                    LegalBlock(
                        title = "WHAT THIS APP CAN DO",
                        body = "• Control all 36 addressable rear LEDs (C1–C20, A1–A11, B1–B5) via Nothing's official Glyph SDK.\n" +
                            "• Show phone + connected Bluetooth device batteries in a unified home-screen widget.\n" +
                            "• Run a pure-black AMOLED Always-On Display at your panel's lowest supported hardware mode (30 Hz on Phone 3a) with 1-min idle redraws, burn-in pixel shift, and Quiet Hours Auto-Off.\n" +
                            "• Filter AOD notifications to main messages only (WhatsApp, Calls, SMS, Gmail), detect charging speed (up to 50W Superfast), warn on overheating, and run Zone C focus timers with Pocket Guard."
                    )
                    LegalBlock(
                        title = "ANDROID 17 OS LIMITATIONS (UNROOTED)",
                        body = "• Hardware Refresh Rate: Nothing Phone (3a) supports 30/60/90/120 Hz modes (no 1 Hz LTPO). AOD drops render rate to 30 Hz + 1-min idle frames, though Nothing OS locks physical panel VSync at 120 Hz (PRIORITY_UDFPS) while the optical fingerprint sensor is armed on lock screen.\n" +
                            "• Optical Fingerprint: SystemUI disables passive UDFPS while a third-party lock-screen Activity occludes Keyguard; touching the AOD Fingerprint Ring hands off immediately to Nothing OS's native scanner.\n" +
                            "• Charging Cut-Off: Unrooted Android apps cannot cut USB-C hardware current directly — electrical stop at 70/80/90% is handled by Nothing OS Charging Assistant while GlyphPulse 3a manages target-time planning and alerts."
                    )
                    LegalBlock(
                        title = "OPEN SOURCE & SDK ATTRIBUTION",
                        body = "Uses Nothing Glyph Developer Kit (com.nothing.ketchum / glyph-matrix-sdk-2.0.aar), Kotlin, and AndroidX Jetpack Compose (Apache License 2.0). Nothing and Glyph are trademarks of Nothing Technology Limited; this project is an independent creation and is not affiliated with or endorsed by Nothing Technology Limited."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLegalDialog = false }) {
                    Text("CLOSE", color = NothingRed, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Background Monitor Service",
                subtitle = "Required for screen-off AOD, charger alerts & shake/flip triggers"
            ) {
                SettingToggleRow(
                    title = "Enable GlyphPulse Monitor Service",
                    subtitle = "Runs low-overhead listener for screen-off AOD and sensors",
                    checked = settings.monitorServiceEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(monitorServiceEnabled = c) } }
                )
            }
        }

        item {
            SectionCard(
                title = "Android & AOD Permissions",
                subtitle = "Grant these on your Nothing Phone (3a) for full AOD + notifications"
            ) {
                PermissionRow(
                    title = "Display Over Other Apps",
                    description = "Required so custom AMOLED AOD auto-launches when screen turns off",
                    granted = overlayGranted,
                    onGrant = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }
                    }
                )
                PermissionRow(
                    title = "Selfie Camera Island (Accessibility)",
                    description = "Lets Dynamic Island wrap directly on the selfie cutout above StatusBar (reads zero content)",
                    granted = islandAccessibilityGranted,
                    onGrant = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                )
                if (!islandAccessibilityGranted) {
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        border = BorderStroke(1.dp, NothingBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("If Greyed Out: App Info -> ⋮ -> Allow Restricted Settings", color = NothingMuted, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                PermissionRow(
                    title = "Notification Access",
                    description = "Reads unread notifications, icons & media controls for AOD & Zone B",
                    granted = listenerGranted,
                    onGrant = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    }
                )
                PermissionRow(
                    title = "Unrestricted Battery Optimization",
                    description = "Prevents Nothing OS from killing the screen-off AOD monitor",
                    granted = batteryOptIgnored,
                    onGrant = {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }
                    }
                )
                PermissionRow(
                    title = "Foreground Service Notification",
                    description = "Android ${Build.VERSION.RELEASE} permission for persistent monitor status",
                    granted = postNotifGranted,
                    onGrant = onRequestPostNotifications
                )
                PermissionRow(
                    title = "Bluetooth Devices Access",
                    description = "Reads battery levels of connected earbuds, watches & BT devices for widget + AOD",
                    granted = bluetoothGranted,
                    onGrant = onRequestBluetoothPermission
                )

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS)) }
                    },
                    border = BorderStroke(1.dp, NothingBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Android Screen Saver (Dream) Settings", color = NothingWhite, fontSize = 12.sp)
                }
            }
        }

        item {
            SectionCard(
                title = "Nothing Dynamic Island",
                subtitle = "Floating cutout pill for music, volume, Glyph torch, timer & CMF/Nothing buds"
            ) {
                SettingToggleRow(
                    title = "Enable Dynamic Island Overlay",
                    subtitle = "Draws interactive pill around the Phone (3a) punch-hole camera",
                    checked = settings.dynamicIslandEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(dynamicIslandEnabled = enabled) }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Keep Pill Accessible When Idle",
                    subtitle = "Shows subtle battery/3a pill even when no music or timer is active",
                    checked = settings.dynamicIslandShowWhenIdle,
                    onCheckedChange = { idle ->
                        onUpdateSettings { it.copy(dynamicIslandShowWhenIdle = idle) }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Live Music Player & Seek Bar",
                    subtitle = "Controls play/pause, skip, progress & media volume from any screen",
                    checked = settings.dynamicIslandShowMedia,
                    onCheckedChange = { media ->
                        onUpdateSettings { it.copy(dynamicIslandShowMedia = media) }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Notification Peek Banners",
                    subtitle = "Temporarily expands filtered WhatsApp/SMS/Call previews at the notch",
                    checked = settings.dynamicIslandShowNotifications,
                    onCheckedChange = { notifs ->
                        onUpdateSettings { it.copy(dynamicIslandShowNotifications = notifs) }
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Auto-Hide in Landscape",
                    subtitle = "Stays out of the way during fullscreen videos & gaming",
                    checked = settings.dynamicIslandHideInLandscape,
                    onCheckedChange = { hide ->
                        onUpdateSettings { it.copy(dynamicIslandHideInLandscape = hide) }
                    }
                )
            }
        }

        item {
            SectionCard(
                title = "Nothing Phone (3a) Glyph SDK",
                subtitle = "Hardware status & debug authorization guide"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0E12))
                        .border(1.dp, NothingBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isOk = connectionState == GlyphConnectionState.READY
                    Icon(
                        imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (isOk) NothingGreen else NothingAmber
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(connectionState.label, color = NothingWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Device: $deviceModelLabel • Phone (3a) 24111 Match: $isPhone3aHardware",
                            color = NothingMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "If running Nothing OS on Android 14/15 without a production Nothing Developer Key, enable Glyph Debug Mode via ADB (expires every 48h). On Android 16+, Nothing lifted the key restriction automatically.",
                    color = NothingMuted,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0A0C))
                        .border(1.dp, NothingBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = adbDebugCmd,
                        color = NothingWhite,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(ClipboardManager::class.java)
                            cb?.setPrimaryClip(ClipData.newPlainText("ADB Command", adbDebugCmd))
                            Toast.makeText(context, "Copied ADB command", Toast.LENGTH_SHORT).show()
                        },
                        border = BorderStroke(1.dp, NothingBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = NothingWhite, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onReinitGlyphSdk,
                    colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reconnect Nothing Glyph Service")
                }
            }
        }

        item {
            SectionCard(
                title = "About, Legal & Capabilities",
                subtitle = "Developer credit, privacy policy & Android 17 disclosures"
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0E12))
                        .border(1.dp, NothingBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "DEVELOPED BY SAKSHAM BHUHSAN ASTHANA",
                        color = NothingWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "GlyphPulse 3a v${BuildConfig.VERSION_NAME} • 100% On-Device • Zero Tracking",
                        color = NothingMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showLegalDialog = true },
                    border = BorderStroke(1.dp, NothingRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Gavel, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Legal, Privacy & What We Can Do", color = NothingWhite, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun LegalBlock(title: String, body: String) {
    Column {
        Text(
            text = title,
            color = NothingRed,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = body,
            color = Color(0xFFD4D4DF),
            fontSize = 12.sp
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = if (granted) NothingGreen else NothingAmber,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = NothingWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(description, color = NothingMuted, fontSize = 12.sp)
        }
        if (!granted) {
            OutlinedButton(
                onClick = onGrant,
                border = BorderStroke(1.dp, NothingRed),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Grant", color = NothingWhite, fontSize = 12.sp)
            }
        } else {
            Text(
                text = "OK",
                color = NothingGreen,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun isNotificationListenerEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    ) ?: return false
    return enabled.contains(context.packageName)
}

fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
