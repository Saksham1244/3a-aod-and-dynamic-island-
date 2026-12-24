package com.glyph3a.aod.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.glyph3a.aod.data.GlyphBatteryStyle
import com.glyph3a.aod.glyph.FocusTimerState
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import com.glyph3a.aod.ui.components.Phone3aGlyphVisualizer
import com.glyph3a.aod.ui.components.SectionCard
import com.glyph3a.aod.ui.components.SelectablePill
import com.glyph3a.aod.ui.components.SettingSliderRow
import com.glyph3a.aod.ui.components.SettingToggleRow
import com.glyph3a.aod.ui.theme.NothingBorder
import com.glyph3a.aod.ui.theme.NothingGreen
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlyphStudioScreen(
    settings: AppSettings,
    battery: BatterySnapshot,
    visualIntensities: List<Float>,
    focusTimerState: FocusTimerState,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onPreviewPercent: (Int, Boolean) -> Unit,
    onRunZoneTest: (Phone3aGlyphLayout.GlyphZoneTest) -> Unit,
    onToggleSegment: (Int) -> Unit,
    onStartTorch: () -> Unit,
    onUpdateTorchBrightness: (Float) -> Unit,
    onForceResetGlyph: () -> Unit,
    onStartFocusTimer: (Int) -> Unit,
    onStopFocusTimer: () -> Unit,
    onTurnOff: () -> Unit
) {
    var previewPercent by remember(battery.percent) { mutableIntStateOf(battery.percent) }
    var simulateCharging by remember(battery.isCharging) { mutableStateOf(battery.isCharging) }
    var selectedFocusMinutes by remember { mutableIntStateOf(25) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionCard(
                title = "Interactive 36-LED Studio",
                subtitle = "Tap any segment on the Phone (3a) rear diagram or sweep battery %"
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Phone3aGlyphVisualizer(
                        intensities = visualIntensities,
                        size = 225.dp,
                        onSegmentTap = onToggleSegment
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                SettingSliderRow(
                    title = "Battery Sweep Test",
                    valueText = "$previewPercent%",
                    value = previewPercent.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { v ->
                        previewPercent = v.roundToInt()
                        onPreviewPercent(previewPercent, simulateCharging)
                    }
                )
                SettingToggleRow(
                    title = "Simulate Charging Wave",
                    subtitle = "Preview Zone A charging flow & Zone C shimmer",
                    checked = simulateCharging,
                    onCheckedChange = { checked ->
                        simulateCharging = checked
                        onPreviewPercent(previewPercent, simulateCharging)
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectablePill("Zone C Sweep", false, { onRunZoneTest(Phone3aGlyphLayout.GlyphZoneTest.ZONE_C_SWEEP) })
                    SelectablePill("Zone A Wave", false, { onRunZoneTest(Phone3aGlyphLayout.GlyphZoneTest.ZONE_A_WAVE) })
                    SelectablePill("Zone B Pulse", false, { onRunZoneTest(Phone3aGlyphLayout.GlyphZoneTest.ZONE_B_PULSE) })
                    SelectablePill("All Breathe", false, { onRunZoneTest(Phone3aGlyphLayout.GlyphZoneTest.ALL_BREATHE) })
                    OutlinedButton(
                        onClick = onTurnOff,
                        border = BorderStroke(1.dp, NothingBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Turn Off", color = NothingWhite, fontSize = 12.sp)
                    }
                }
            }
        }

        // Reddit Fix #2: Stepless Glyph Torch + Emergency Sticky-LED Reset
        item {
            SectionCard(
                title = "Glyph Ring Torch & Stuck-LED Fix",
                subtitle = "Soft 36-LED studio fill light + instant fix for stuck Glyph lights"
            ) {
                SettingSliderRow(
                    title = "Torch Ring Brightness",
                    valueText = "${(settings.glyphTorchBrightness * 100).roundToInt()}%",
                    value = settings.glyphTorchBrightness,
                    valueRange = 0.1f..1.0f,
                    onValueChange = onUpdateTorchBrightness
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartTorch,
                        colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FlashlightOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Torch On")
                    }
                    OutlinedButton(
                        onClick = onForceResetGlyph,
                        border = BorderStroke(1.dp, NothingBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = NothingWhite, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Stuck LEDs", color = NothingWhite, fontSize = 12.sp)
                    }
                }
            }
        }

        // Reddit Fix #4: Reliable Built-In Zone C Focus / Countdown Timer
        item {
            SectionCard(
                title = "Zone C Focus Timer (20 LEDs)",
                subtitle = "Reliable countdown directly on Zone C + live AOD badge"
            ) {
                if (focusTimerState.isRunning) {
                    val mins = focusTimerState.remainingSeconds / 60
                    val secs = focusTimerState.remainingSeconds % 60
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E0E12))
                            .border(1.dp, NothingGreen.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ACTIVE TIMER", color = NothingGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                text = "%02d:%02d".format(mins, secs),
                                color = NothingWhite,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        OutlinedButton(
                            onClick = onStopFocusTimer,
                            border = BorderStroke(1.dp, NothingRed),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Stop", color = NothingWhite)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 25, 45).forEach { min ->
                            SelectablePill(
                                label = "${min}m",
                                selected = selectedFocusMinutes == min,
                                onClick = { selectedFocusMinutes = min },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onStartFocusTimer(selectedFocusMinutes) },
                        colors = ButtonDefaults.buttonColors(containerColor = NothingRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start ${selectedFocusMinutes}m Glyph Focus Timer")
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Battery Gauge Style",
                subtitle = "How battery % maps onto Phone (3a) Zones A, B, and C"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlyphBatteryStyle.entries.forEach { style ->
                        val selected = settings.glyphBatteryStyle == style
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) Color(0xFF1F1416) else Color(0xFF0E0E12))
                                .border(1.dp, if (selected) NothingRed else NothingBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    onUpdateSettings { it.copy(glyphBatteryStyle = style) }
                                }
                                .padding(12.dp)
                        ) {
                            Column {
                                Text(style.label, color = NothingWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(style.description, color = NothingMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                SettingSliderRow(
                    title = "LED Brightness",
                    valueText = "${(settings.glyphBrightness * 100).roundToInt()}%",
                    value = settings.glyphBrightness,
                    valueRange = 0.15f..1.0f,
                    onValueChange = { b -> onUpdateSettings { it.copy(glyphBrightness = b) } }
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "TRIGGER DURATION",
                    color = NothingMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 5, 10, 15, 30).forEach { sec ->
                        SelectablePill(
                            label = "${sec}s",
                            selected = !settings.glyphContinuousMode && settings.glyphDurationSeconds == sec,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(glyphContinuousMode = false, glyphDurationSeconds = sec)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Smart Triggers & Phone (3a) Protections",
                subtitle = "Pocket guard, thermal protection, and unread reminders"
            ) {
                SettingToggleRow(
                    title = "Pocket Guard (Proximity Filter)",
                    subtitle = "Blocks accidental Shake & notification flashes inside pockets while keeping desk Flip-to-Glyph active",
                    checked = settings.glyphPocketGuardEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphPocketGuardEnabled = c) } }
                )
                SettingToggleRow(
                    title = "Essential Unread Reminder Pulse",
                    subtitle = "Gently breathes Zone B every ${settings.essentialReminderIntervalSec}s while main messages are unread on desk",
                    checked = settings.essentialReminderEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(essentialReminderEnabled = c) } }
                )
                SettingToggleRow(
                    title = "Battery Thermal Overheat Guard",
                    subtitle = "Alerts & flashes Glyph if Phone (3a) heats up while charging or idle",
                    checked = settings.thermalAlertEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(thermalAlertEnabled = c) } }
                )
                if (settings.thermalAlertEnabled) {
                    SettingSliderRow(
                        title = "Thermal Warning Threshold",
                        valueText = "${settings.thermalThresholdC.roundToInt()}°C",
                        value = settings.thermalThresholdC,
                        valueRange = 37f..45f,
                        onValueChange = { t -> onUpdateSettings { it.copy(thermalThresholdC = t.roundToInt().toFloat()) } }
                    )
                }
                SettingToggleRow(
                    title = "Trigger on Charger Connect",
                    subtitle = "Pulse battery level when plugged into AC, USB, or Wireless",
                    checked = settings.glyphTriggerOnCharging,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphTriggerOnCharging = c) } }
                )
                SettingToggleRow(
                    title = "Shake to Show Battery",
                    subtitle = "Quick wrist shake illuminates rear battery arc",
                    checked = settings.glyphTriggerOnShake,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphTriggerOnShake = c) } }
                )
                SettingToggleRow(
                    title = "Flip Face-Down to Glyph",
                    subtitle = "Laying Phone (3a) screen-down displays battery gauge",
                    checked = settings.glyphTriggerOnFlip,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphTriggerOnFlip = c) } }
                )
                SettingToggleRow(
                    title = "Zone B Notification Alert",
                    subtitle = "Pulse top-left 5-LED bar when main notifications arrive",
                    checked = settings.glyphNotifyZoneB,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphNotifyZoneB = c) } }
                )
                SettingToggleRow(
                    title = "Low Battery Warning (<= 20%)",
                    subtitle = "Flash Zone A arc when battery drops below 20%",
                    checked = settings.glyphLowBatteryAlert,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(glyphLowBatteryAlert = c) } }
                )
            }
        }
    }
}
