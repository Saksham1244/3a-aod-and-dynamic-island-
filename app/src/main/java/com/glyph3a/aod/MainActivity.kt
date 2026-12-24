package com.glyph3a.aod

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glyph3a.aod.aod.AodActivity
import com.glyph3a.aod.island.DynamicIslandAccessibilityService
import com.glyph3a.aod.service.GlyphMonitorService
import com.glyph3a.aod.ui.MainViewModel
import com.glyph3a.aod.ui.components.SplashOverlay
import com.glyph3a.aod.ui.screens.AodDesignerScreen
import com.glyph3a.aod.ui.screens.ChargePlanScreen
import com.glyph3a.aod.ui.screens.DashboardScreen
import com.glyph3a.aod.ui.screens.GlyphStudioScreen
import com.glyph3a.aod.ui.screens.SetupScreen
import com.glyph3a.aod.ui.screens.isBatteryOptimizationIgnored
import com.glyph3a.aod.ui.screens.isNotificationListenerEnabled
import com.glyph3a.aod.ui.theme.GlyphPulseTheme
import com.glyph3a.aod.ui.theme.NothingBlack
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingSurface
import com.glyph3a.aod.ui.theme.NothingWhite

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current

            val settings by viewModel.settings.collectAsState()
            val battery by viewModel.battery.collectAsState()
            val bluetoothDevices by viewModel.bluetoothDevices.collectAsState()
            val bluetoothGranted by viewModel.bluetoothHasPermission.collectAsState()
            val notifications by viewModel.notifications.collectAsState()
            val seenApps by viewModel.seenApps.collectAsState()
            val mediaInfo by viewModel.mediaInfo.collectAsState()
            val glyphConnectionState = viewModel.glyphConnectionState.collectAsState()
            val connectionState by glyphConnectionState
            val visualIntensities by viewModel.visualIntensities.collectAsState()
            val isGlyphActive by viewModel.isGlyphActive.collectAsState()
            val activeModeLabel by viewModel.activeModeLabel.collectAsState()
            val focusTimerState by viewModel.focusTimerState.collectAsState()

            var showSplash by rememberSaveable { mutableStateOf(true) }
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
            var islandAccessibilityGranted by remember {
                mutableStateOf(DynamicIslandAccessibilityService.isServiceEnabled(context))
            }
            var listenerGranted by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
            var batteryOptIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
            var postNotifGranted by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            val postNotifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                postNotifGranted = granted
                if (granted && settings.monitorServiceEnabled) {
                    GlyphMonitorService.start(context)
                }
            }

            val bluetoothPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.refreshBluetooth()
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        overlayGranted = Settings.canDrawOverlays(context)
                        islandAccessibilityGranted = DynamicIslandAccessibilityService.isServiceEnabled(context)
                        listenerGranted = isNotificationListenerEnabled(context)
                        batteryOptIgnored = isBatteryOptimizationIgnored(context)
                        postNotifGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.refreshBluetooth()
                        GlyphMonitorService.refreshIsland(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(settings.monitorServiceEnabled) {
                if (settings.monitorServiceEnabled) {
                    runCatching { GlyphMonitorService.start(context) }
                }
            }

            GlyphPulseTheme {
                Scaffold(
                    containerColor = NothingBlack,
                    bottomBar = {
                        NavigationBar(containerColor = NothingSurface) {
                            val tabs = listOf(
                                "Dash" to Icons.Rounded.Dashboard,
                                "Glyph" to Icons.Rounded.AutoAwesome,
                                "Charge" to Icons.Rounded.BatteryChargingFull,
                                "AOD" to Icons.Rounded.NightlightRound,
                                "Setup" to Icons.Rounded.Settings
                            )
                            tabs.forEachIndexed { idx, (title, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = { Icon(icon, contentDescription = title) },
                                    label = {
                                        Text(
                                            text = title,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NothingRed,
                                        selectedTextColor = NothingWhite,
                                        unselectedIconColor = NothingMuted,
                                        unselectedTextColor = NothingMuted,
                                        indicatorColor = Color(0xFF241316)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            0 -> DashboardScreen(
                                settings = settings,
                                battery = battery,
                                bluetoothDevices = bluetoothDevices,
                                bluetoothGranted = bluetoothGranted,
                                unreadCount = notifications.size,
                                connectionState = connectionState,
                                visualIntensities = visualIntensities,
                                isGlyphActive = isGlyphActive,
                                activeModeLabel = activeModeLabel,
                                deviceModelLabel = viewModel.deviceModelLabel,
                                overlayGranted = overlayGranted,
                                islandAccessibilityGranted = islandAccessibilityGranted,
                                listenerGranted = listenerGranted,
                                onPulseBattery = { viewModel.pulseBatteryNow() },
                                onTurnOffGlyph = { viewModel.turnOffGlyph() },
                                onToggleContinuous = { enabled ->
                                    viewModel.updateSettings { it.copy(glyphContinuousMode = enabled) }
                                },
                                onToggleDynamicIsland = { enabled ->
                                    viewModel.updateSettings { it.copy(dynamicIslandEnabled = enabled) }
                                },
                                onExpandDynamicIsland = {
                                    GlyphMonitorService.expandIsland(context)
                                },
                                onOpenAccessibilitySettings = {
                                    runCatching {
                                        context.startActivity(android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                },
                                onSelectAodMode = { mode -> viewModel.setAodMode(mode) },
                                onLaunchAodPreview = { AodActivity.launchPreview(context) },
                                onRequestBluetoothPermission = {
                                    bluetoothPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                },
                                onRefreshBluetooth = { viewModel.refreshBluetooth() },
                                onPinWidget = { viewModel.requestPinWidget() },
                                onOpenSetup = { selectedTab = 4 }
                            )

                            1 -> GlyphStudioScreen(
                                settings = settings,
                                battery = battery,
                                visualIntensities = visualIntensities,
                                focusTimerState = focusTimerState,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onPreviewPercent = { pct, charging ->
                                    viewModel.previewBatteryPercent(pct, charging)
                                },
                                onRunZoneTest = { test -> viewModel.runZoneTest(test) },
                                onToggleSegment = { idx -> viewModel.toggleManualSegment(idx) },
                                onStartTorch = { viewModel.startTorch() },
                                onUpdateTorchBrightness = { b -> viewModel.updateTorchBrightness(b) },
                                onForceResetGlyph = { viewModel.forceResetGlyph() },
                                onStartFocusTimer = { min -> viewModel.startFocusTimer(min) },
                                onStopFocusTimer = { viewModel.stopFocusTimer() },
                                onTurnOff = { viewModel.turnOffGlyph() }
                            )

                            2 -> ChargePlanScreen(
                                settings = settings,
                                battery = battery,
                                onUpdateSettings = { viewModel.updateSettings(it) }
                            )

                            3 -> AodDesignerScreen(
                                settings = settings,
                                battery = battery,
                                bluetoothDevices = bluetoothDevices,
                                focusTimer = focusTimerState,
                                notifications = notifications,
                                seenApps = seenApps,
                                mediaInfo = mediaInfo,
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onToggleCustomPackage = { pkg -> viewModel.toggleCustomAllowedPackage(pkg) },
                                onToggleDemoNotifications = { viewModel.toggleDemoNotifications() },
                                onLaunchFullscreenPreview = { AodActivity.launchPreview(context) }
                            )

                            else -> SetupScreen(
                                settings = settings,
                                connectionState = connectionState,
                                isPhone3aHardware = viewModel.isPhone3aHardware,
                                deviceModelLabel = viewModel.deviceModelLabel,
                                overlayGranted = overlayGranted,
                                islandAccessibilityGranted = islandAccessibilityGranted,
                                listenerGranted = listenerGranted,
                                postNotifGranted = postNotifGranted,
                                bluetoothGranted = bluetoothGranted,
                                batteryOptIgnored = batteryOptIgnored,
                                onRequestPostNotifications = {
                                    postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                onRequestBluetoothPermission = {
                                    bluetoothPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                },
                                onReinitGlyphSdk = { viewModel.reinitGlyphSdk() },
                                onUpdateSettings = { viewModel.updateSettings(it) }
                            )
                        }
                    }
                }

                SplashOverlay(
                    visible = showSplash,
                    developerName = settings.ownerDisplayName.ifBlank { "Saksham Bhuhsan Asthana" },
                    onFinished = { showSplash = false }
                )
            }
        }
    }
}
