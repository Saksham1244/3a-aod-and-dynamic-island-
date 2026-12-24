package com.glyph3a.aod.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "glyph_pulse_settings")

enum class AodMode(val label: String, val description: String) {
    FULL_SCREEN_OFF(
        "Full AMOLED AOD",
        "Auto-shows pure-black AOD whenever the screen turns off"
    ),
    ECO_SMART(
        "Eco / Smart AOD",
        "Shows AOD while charging or when a main notification arrives"
    ),
    OFF(
        "Off (Glyph Only)",
        "Uses Nothing OS stock AOD while keeping Glyph battery triggers active"
    )
}

enum class ClockStyle(val label: String) {
    DOT_MATRIX_DIGITAL("Dot-Matrix Digital"),
    GLYPH_ORBIT_RING("Glyph Orbit Ring"),
    STACKED_EDITORIAL("Stacked N-OS"),
    DOT_HORIZON("Dot Horizon"),
    DOT_MATRIX_ANALOG("Dot-Matrix Analog"),
    MINIMAL_SANS("Minimal Sans")
}

enum class AodAccentTheme(val label: String, val colorHex: Long) {
    NOTHING_RED("Nothing Red", 0xFFD71921),
    PURE_MONO("Pure Mono", 0xFFFFFFFF),
    EMERALD_PULSE("Emerald", 0xFF4ADE80),
    AMBER_RETRO("Warm Amber", 0xFFF59E0B),
    CYBER_CYAN("Ice Cyan", 0xFF38BDF8)
}

enum class GlyphBatteryStyle(val label: String, val description: String) {
    C_ARC_ONLY(
        "C-Arc Gauge (20 LEDs)",
        "Clean 20-segment battery meter along the main curved ring"
    ),
    FULL_36_GAUGE(
        "36-LED Hybrid Gauge",
        "C-Arc shows battery %, A-Arc pulses when charging, B-Strip alerts notifications"
    ),
    ALL_ZONES_SYNC(
        "All 3 Zones Scaled",
        "Mirrors battery percentage across C, A, and B LED strips simultaneously"
    )
}

enum class NotificationPrivacyMode(val label: String) {
    ICONS_AND_PREVIEWS("Icons + Previews"),
    ICONS_ONLY("Icons Only"),
    HIDDEN("Hidden")
}

enum class NotificationFilterMode(val label: String, val description: String) {
    MAIN_MESSAGES_ONLY(
        "Main Messages Only (No Distraction)",
        "Shows only WhatsApp, Messages, Calls, Telegram, Gmail & custom pinned apps"
    ),
    ALL_NOTIFICATIONS(
        "All App Notifications",
        "Shows all non-system notifications on the Always-On Display"
    )
}

enum class ChargeLimitCap(val percent: Int, val label: String) {
    OFF(100, "No Cap (100%)"),
    CAP_70(70, "70% Cap"),
    CAP_80(80, "80% Cap"),
    CAP_90(90, "90% Cap")
}

data class AppSettings(
    val monitorServiceEnabled: Boolean = true,
    val aodMode: AodMode = AodMode.FULL_SCREEN_OFF,
    val ecoShowOnCharging: Boolean = true,
    val ecoShowOnNotification: Boolean = true,
    val ecoTimeoutSeconds: Int = 20,
    val aodClockStyle: ClockStyle = ClockStyle.GLYPH_ORBIT_RING,
    val aodAccentTheme: AodAccentTheme = AodAccentTheme.NOTHING_RED,
    val use24HourClock: Boolean = false,
    val aodBrightness: Float = 0.22f,
    val aodLowRefreshRate: Boolean = true,
    val aodPixelShift: Boolean = true,
    val aodPocketMode: Boolean = true,
    val aodShowBatteryDetails: Boolean = true,
    val aodShowBluetoothBatteries: Boolean = true,
    val aodShowMediaControls: Boolean = false,
    val aodSyncGlyph: Boolean = false,
    val aodScheduleOffEnabled: Boolean = false,
    val aodOffStartHour: Int = 23,
    val aodOffStartMinute: Int = 0,
    val aodOffEndHour: Int = 7,
    val aodOffEndMinute: Int = 0,
    val notificationPrivacyMode: NotificationPrivacyMode = NotificationPrivacyMode.ICONS_AND_PREVIEWS,
    val notificationFilterMode: NotificationFilterMode = NotificationFilterMode.MAIN_MESSAGES_ONLY,
    val customAllowedPackages: Set<String> = emptySet(),
    val chargeLimitCap: ChargeLimitCap = ChargeLimitCap.OFF,
    val chargeTargetTimeEnabled: Boolean = false,
    val chargeTargetHour: Int = 7,
    val chargeTargetMinute: Int = 0,
    val chargeCapVibrateAlert: Boolean = true,
    val chargeCapGlyphAlert: Boolean = true,
    val aodShowOwnerTag: Boolean = true,
    val ownerDisplayName: String = "Saksham Bhuhsan Asthana",
    val glyphPocketGuardEnabled: Boolean = true,
    val thermalAlertEnabled: Boolean = true,
    val thermalThresholdC: Float = 40.0f,
    val essentialReminderEnabled: Boolean = true,
    val essentialReminderIntervalSec: Int = 30,
    val glyphTorchBrightness: Float = 0.65f,
    val glyphBatteryStyle: GlyphBatteryStyle = GlyphBatteryStyle.FULL_36_GAUGE,
    val glyphBrightness: Float = 0.78f,
    val glyphDurationSeconds: Int = 5,
    val glyphContinuousMode: Boolean = false,
    val glyphTriggerOnCharging: Boolean = true,
    val glyphTriggerOnShake: Boolean = true,
    val glyphTriggerOnFlip: Boolean = true,
    val glyphNotifyZoneB: Boolean = true,
    val glyphLowBatteryAlert: Boolean = true,
    val dynamicIslandEnabled: Boolean = true,
    val dynamicIslandShowWhenIdle: Boolean = true,
    val dynamicIslandShowMedia: Boolean = true,
    val dynamicIslandShowNotifications: Boolean = true,
    val dynamicIslandHideInLandscape: Boolean = true
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val MONITOR_ENABLED = booleanPreferencesKey("monitor_enabled")
        val AOD_MODE = stringPreferencesKey("aod_mode")
        val ECO_CHARGING = booleanPreferencesKey("eco_charging")
        val ECO_NOTIFICATION = booleanPreferencesKey("eco_notification")
        val ECO_TIMEOUT = intPreferencesKey("eco_timeout")
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val AOD_ACCENT = stringPreferencesKey("aod_accent_theme")
        val USE_24H = booleanPreferencesKey("use_24h")
        val AOD_BRIGHTNESS = floatPreferencesKey("aod_brightness")
        val AOD_LOW_HZ = booleanPreferencesKey("aod_low_hz")
        val AOD_PIXEL_SHIFT = booleanPreferencesKey("aod_pixel_shift")
        val AOD_POCKET_MODE = booleanPreferencesKey("aod_pocket_mode")
        val AOD_BATTERY_DETAILS = booleanPreferencesKey("aod_battery_details")
        val AOD_BLUETOOTH_BATTERIES = booleanPreferencesKey("aod_bluetooth_batteries")
        val AOD_MEDIA_CONTROLS = booleanPreferencesKey("aod_media_controls")
        val AOD_SYNC_GLYPH = booleanPreferencesKey("aod_sync_glyph")
        val AOD_SCHED_OFF_ENABLED = booleanPreferencesKey("aod_sched_off_enabled")
        val AOD_OFF_START_HOUR = intPreferencesKey("aod_off_start_hour")
        val AOD_OFF_START_MIN = intPreferencesKey("aod_off_start_min")
        val AOD_OFF_END_HOUR = intPreferencesKey("aod_off_end_hour")
        val AOD_OFF_END_MIN = intPreferencesKey("aod_off_end_min")
        val NOTIF_PRIVACY = stringPreferencesKey("notif_privacy")
        val NOTIF_FILTER = stringPreferencesKey("notif_filter")
        val CUSTOM_ALLOWED_PKGS = stringSetPreferencesKey("custom_allowed_pkgs")
        val CHARGE_CAP = stringPreferencesKey("charge_cap")
        val CHARGE_TARGET_ENABLED = booleanPreferencesKey("charge_target_enabled")
        val CHARGE_TARGET_HOUR = intPreferencesKey("charge_target_hour")
        val CHARGE_TARGET_MINUTE = intPreferencesKey("charge_target_minute")
        val CHARGE_CAP_VIBRATE = booleanPreferencesKey("charge_cap_vibrate")
        val CHARGE_CAP_GLYPH = booleanPreferencesKey("charge_cap_glyph")
        val AOD_SHOW_OWNER = booleanPreferencesKey("aod_show_owner")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val POCKET_GUARD = booleanPreferencesKey("glyph_pocket_guard")
        val THERMAL_ENABLED = booleanPreferencesKey("thermal_alert_enabled")
        val THERMAL_THRESHOLD = floatPreferencesKey("thermal_threshold_c")
        val ESSENTIAL_REMINDER = booleanPreferencesKey("essential_reminder")
        val ESSENTIAL_INTERVAL = intPreferencesKey("essential_interval")
        val TORCH_BRIGHTNESS = floatPreferencesKey("torch_brightness")
        val GLYPH_STYLE = stringPreferencesKey("glyph_style")
        val GLYPH_BRIGHTNESS = floatPreferencesKey("glyph_brightness")
        val GLYPH_DURATION = intPreferencesKey("glyph_duration")
        val GLYPH_CONTINUOUS = booleanPreferencesKey("glyph_continuous")
        val GLYPH_TRIGGER_CHARGING = booleanPreferencesKey("glyph_trigger_charging")
        val GLYPH_TRIGGER_SHAKE = booleanPreferencesKey("glyph_trigger_shake")
        val GLYPH_TRIGGER_FLIP = booleanPreferencesKey("glyph_trigger_flip")
        val GLYPH_NOTIFY_ZONE_B = booleanPreferencesKey("glyph_notify_zone_b")
        val GLYPH_LOW_BATTERY_ALERT = booleanPreferencesKey("glyph_low_battery_alert")
        val ISLAND_ENABLED = booleanPreferencesKey("dynamic_island_enabled")
        val ISLAND_SHOW_IDLE = booleanPreferencesKey("dynamic_island_show_idle")
        val ISLAND_SHOW_MEDIA = booleanPreferencesKey("dynamic_island_show_media")
        val ISLAND_SHOW_NOTIFS = booleanPreferencesKey("dynamic_island_show_notifs")
        val ISLAND_HIDE_LANDSCAPE = booleanPreferencesKey("dynamic_island_hide_landscape")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        readSettings(prefs)
    }

    suspend fun update(block: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = readSettings(prefs)
            val updated = block(current)
            prefs[Keys.MONITOR_ENABLED] = updated.monitorServiceEnabled
            prefs[Keys.AOD_MODE] = updated.aodMode.name
            prefs[Keys.ECO_CHARGING] = updated.ecoShowOnCharging
            prefs[Keys.ECO_NOTIFICATION] = updated.ecoShowOnNotification
            prefs[Keys.ECO_TIMEOUT] = updated.ecoTimeoutSeconds
            prefs[Keys.CLOCK_STYLE] = updated.aodClockStyle.name
            prefs[Keys.AOD_ACCENT] = updated.aodAccentTheme.name
            prefs[Keys.USE_24H] = updated.use24HourClock
            prefs[Keys.AOD_BRIGHTNESS] = updated.aodBrightness.coerceIn(0.05f, 0.8f)
            prefs[Keys.AOD_LOW_HZ] = updated.aodLowRefreshRate
            prefs[Keys.AOD_PIXEL_SHIFT] = updated.aodPixelShift
            prefs[Keys.AOD_POCKET_MODE] = updated.aodPocketMode
            prefs[Keys.AOD_BATTERY_DETAILS] = updated.aodShowBatteryDetails
            prefs[Keys.AOD_BLUETOOTH_BATTERIES] = updated.aodShowBluetoothBatteries
            prefs[Keys.AOD_MEDIA_CONTROLS] = updated.aodShowMediaControls
            prefs[Keys.AOD_SYNC_GLYPH] = updated.aodSyncGlyph
            prefs[Keys.AOD_SCHED_OFF_ENABLED] = updated.aodScheduleOffEnabled
            prefs[Keys.AOD_OFF_START_HOUR] = updated.aodOffStartHour.coerceIn(0, 23)
            prefs[Keys.AOD_OFF_START_MIN] = updated.aodOffStartMinute.coerceIn(0, 59)
            prefs[Keys.AOD_OFF_END_HOUR] = updated.aodOffEndHour.coerceIn(0, 23)
            prefs[Keys.AOD_OFF_END_MIN] = updated.aodOffEndMinute.coerceIn(0, 59)
            prefs[Keys.NOTIF_PRIVACY] = updated.notificationPrivacyMode.name
            prefs[Keys.NOTIF_FILTER] = updated.notificationFilterMode.name
            prefs[Keys.CUSTOM_ALLOWED_PKGS] = updated.customAllowedPackages
            prefs[Keys.CHARGE_CAP] = updated.chargeLimitCap.name
            prefs[Keys.CHARGE_TARGET_ENABLED] = updated.chargeTargetTimeEnabled
            prefs[Keys.CHARGE_TARGET_HOUR] = updated.chargeTargetHour.coerceIn(0, 23)
            prefs[Keys.CHARGE_TARGET_MINUTE] = updated.chargeTargetMinute.coerceIn(0, 59)
            prefs[Keys.CHARGE_CAP_VIBRATE] = updated.chargeCapVibrateAlert
            prefs[Keys.CHARGE_CAP_GLYPH] = updated.chargeCapGlyphAlert
            prefs[Keys.AOD_SHOW_OWNER] = updated.aodShowOwnerTag
            prefs[Keys.OWNER_NAME] = updated.ownerDisplayName
            prefs[Keys.POCKET_GUARD] = updated.glyphPocketGuardEnabled
            prefs[Keys.THERMAL_ENABLED] = updated.thermalAlertEnabled
            prefs[Keys.THERMAL_THRESHOLD] = updated.thermalThresholdC.coerceIn(36f, 46f)
            prefs[Keys.ESSENTIAL_REMINDER] = updated.essentialReminderEnabled
            prefs[Keys.ESSENTIAL_INTERVAL] = updated.essentialReminderIntervalSec.coerceIn(15, 120)
            prefs[Keys.TORCH_BRIGHTNESS] = updated.glyphTorchBrightness.coerceIn(0.1f, 1.0f)
            prefs[Keys.GLYPH_STYLE] = updated.glyphBatteryStyle.name
            prefs[Keys.GLYPH_BRIGHTNESS] = updated.glyphBrightness.coerceIn(0.1f, 1.0f)
            prefs[Keys.GLYPH_DURATION] = updated.glyphDurationSeconds.coerceIn(2, 60)
            prefs[Keys.GLYPH_CONTINUOUS] = updated.glyphContinuousMode
            prefs[Keys.GLYPH_TRIGGER_CHARGING] = updated.glyphTriggerOnCharging
            prefs[Keys.GLYPH_TRIGGER_SHAKE] = updated.glyphTriggerOnShake
            prefs[Keys.GLYPH_TRIGGER_FLIP] = updated.glyphTriggerOnFlip
            prefs[Keys.GLYPH_NOTIFY_ZONE_B] = updated.glyphNotifyZoneB
            prefs[Keys.GLYPH_LOW_BATTERY_ALERT] = updated.glyphLowBatteryAlert
            prefs[Keys.ISLAND_ENABLED] = updated.dynamicIslandEnabled
            prefs[Keys.ISLAND_SHOW_IDLE] = updated.dynamicIslandShowWhenIdle
            prefs[Keys.ISLAND_SHOW_MEDIA] = updated.dynamicIslandShowMedia
            prefs[Keys.ISLAND_SHOW_NOTIFS] = updated.dynamicIslandShowNotifications
            prefs[Keys.ISLAND_HIDE_LANDSCAPE] = updated.dynamicIslandHideInLandscape
        }
    }

    private fun readSettings(prefs: Preferences): AppSettings = AppSettings(
        monitorServiceEnabled = prefs[Keys.MONITOR_ENABLED] ?: true,
        aodMode = enumOrDefault(prefs[Keys.AOD_MODE], AodMode.FULL_SCREEN_OFF),
        ecoShowOnCharging = prefs[Keys.ECO_CHARGING] ?: true,
        ecoShowOnNotification = prefs[Keys.ECO_NOTIFICATION] ?: true,
        ecoTimeoutSeconds = prefs[Keys.ECO_TIMEOUT] ?: 20,
        aodClockStyle = enumOrDefault(prefs[Keys.CLOCK_STYLE], ClockStyle.GLYPH_ORBIT_RING),
        aodAccentTheme = enumOrDefault(prefs[Keys.AOD_ACCENT], AodAccentTheme.NOTHING_RED),
        use24HourClock = prefs[Keys.USE_24H] ?: false,
        aodBrightness = prefs[Keys.AOD_BRIGHTNESS] ?: 0.22f,
        aodLowRefreshRate = prefs[Keys.AOD_LOW_HZ] ?: true,
        aodPixelShift = prefs[Keys.AOD_PIXEL_SHIFT] ?: true,
        aodPocketMode = prefs[Keys.AOD_POCKET_MODE] ?: true,
        aodShowBatteryDetails = prefs[Keys.AOD_BATTERY_DETAILS] ?: true,
        aodShowBluetoothBatteries = prefs[Keys.AOD_BLUETOOTH_BATTERIES] ?: true,
        aodShowMediaControls = prefs[Keys.AOD_MEDIA_CONTROLS] ?: false,
        aodSyncGlyph = prefs[Keys.AOD_SYNC_GLYPH] ?: false,
        aodScheduleOffEnabled = prefs[Keys.AOD_SCHED_OFF_ENABLED] ?: false,
        aodOffStartHour = prefs[Keys.AOD_OFF_START_HOUR] ?: 23,
        aodOffStartMinute = prefs[Keys.AOD_OFF_START_MIN] ?: 0,
        aodOffEndHour = prefs[Keys.AOD_OFF_END_HOUR] ?: 7,
        aodOffEndMinute = prefs[Keys.AOD_OFF_END_MIN] ?: 0,
        notificationPrivacyMode = enumOrDefault(
            prefs[Keys.NOTIF_PRIVACY],
            NotificationPrivacyMode.ICONS_AND_PREVIEWS
        ),
        notificationFilterMode = enumOrDefault(
            prefs[Keys.NOTIF_FILTER],
            NotificationFilterMode.MAIN_MESSAGES_ONLY
        ),
        customAllowedPackages = prefs[Keys.CUSTOM_ALLOWED_PKGS] ?: emptySet(),
        chargeLimitCap = enumOrDefault(prefs[Keys.CHARGE_CAP], ChargeLimitCap.OFF),
        chargeTargetTimeEnabled = prefs[Keys.CHARGE_TARGET_ENABLED] ?: false,
        chargeTargetHour = prefs[Keys.CHARGE_TARGET_HOUR] ?: 7,
        chargeTargetMinute = prefs[Keys.CHARGE_TARGET_MINUTE] ?: 0,
        chargeCapVibrateAlert = prefs[Keys.CHARGE_CAP_VIBRATE] ?: true,
        chargeCapGlyphAlert = prefs[Keys.CHARGE_CAP_GLYPH] ?: true,
        aodShowOwnerTag = prefs[Keys.AOD_SHOW_OWNER] ?: true,
        ownerDisplayName = prefs[Keys.OWNER_NAME] ?: "Saksham Bhuhsan Asthana",
        glyphPocketGuardEnabled = prefs[Keys.POCKET_GUARD] ?: true,
        thermalAlertEnabled = prefs[Keys.THERMAL_ENABLED] ?: true,
        thermalThresholdC = prefs[Keys.THERMAL_THRESHOLD] ?: 40.0f,
        essentialReminderEnabled = prefs[Keys.ESSENTIAL_REMINDER] ?: true,
        essentialReminderIntervalSec = prefs[Keys.ESSENTIAL_INTERVAL] ?: 30,
        glyphTorchBrightness = prefs[Keys.TORCH_BRIGHTNESS] ?: 0.65f,
        glyphBatteryStyle = enumOrDefault(
            prefs[Keys.GLYPH_STYLE],
            GlyphBatteryStyle.FULL_36_GAUGE
        ),
        glyphBrightness = prefs[Keys.GLYPH_BRIGHTNESS] ?: 0.78f,
        glyphDurationSeconds = prefs[Keys.GLYPH_DURATION] ?: 5,
        glyphContinuousMode = prefs[Keys.GLYPH_CONTINUOUS] ?: false,
        glyphTriggerOnCharging = prefs[Keys.GLYPH_TRIGGER_CHARGING] ?: true,
        glyphTriggerOnShake = prefs[Keys.GLYPH_TRIGGER_SHAKE] ?: true,
        glyphTriggerOnFlip = prefs[Keys.GLYPH_TRIGGER_FLIP] ?: true,
        glyphNotifyZoneB = prefs[Keys.GLYPH_NOTIFY_ZONE_B] ?: true,
        glyphLowBatteryAlert = prefs[Keys.GLYPH_LOW_BATTERY_ALERT] ?: true,
        dynamicIslandEnabled = prefs[Keys.ISLAND_ENABLED] ?: true,
        dynamicIslandShowWhenIdle = prefs[Keys.ISLAND_SHOW_IDLE] ?: true,
        dynamicIslandShowMedia = prefs[Keys.ISLAND_SHOW_MEDIA] ?: true,
        dynamicIslandShowNotifications = prefs[Keys.ISLAND_SHOW_NOTIFS] ?: true,
        dynamicIslandHideInLandscape = prefs[Keys.ISLAND_HIDE_LANDSCAPE] ?: true
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
