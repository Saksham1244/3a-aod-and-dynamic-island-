package com.glyph3a.aod.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class ChargePlugType(val label: String) {
    NONE("Battery"),
    AC("AC"),
    USB("USB"),
    WIRELESS("Wireless")
}

enum class ChargingSpeedTier(val label: String, val badgeLabel: String) {
    DISCHARGING("Discharging", "BATTERY"),
    CHARGED("Fully Charged", "FULL"),
    SLOW("Charging Slowly", "SLOW"),
    FAST("Fast Charging", "FAST"),
    RAPID("Charging Rapidly", "RAPIDLY"),
    SUPERFAST("Superfast Charging", "SUPERFAST"),
    WIRELESS("Wireless Charging", "WIRELESS")
}

data class BatterySnapshot(
    val percent: Int = 80,
    val isCharging: Boolean = false,
    val isFull: Boolean = false,
    val plugType: ChargePlugType = ChargePlugType.NONE,
    val temperatureC: Float = 30.0f,
    val voltageMv: Int = 4150,
    val currentMa: Int = 0,
    val maxChargingWatts: Float = 0f,
    val healthLabel: String = "Good",
    val speedTier: ChargingSpeedTier = ChargingSpeedTier.DISCHARGING,
    val statusLabel: String = "Discharging",
    val timeToFullMinutes: Int? = null
) {
    val estimatedWatts: Float
        get() = ((abs(currentMa) / 1000f) * (voltageMv / 1000f) * 10f).roundToInt() / 10f

    val displayWatts: Float
        get() = max(estimatedWatts, maxChargingWatts)
}

object ChargingSpeedClassifier {
    // Match Nothing OS "Charging rapidly" up through 27W-33W PD/PPS and reserve Superfast for ~45W-50W peak handshakes.
    private const val SUPERFAST_THRESHOLD_WATTS = 40f

    fun classify(
        isCharging: Boolean,
        isFull: Boolean,
        plugType: ChargePlugType,
        liveWatts: Float,
        maxChargingWatts: Float
    ): ChargingSpeedTier {
        if (!isCharging) return ChargingSpeedTier.DISCHARGING
        if (isFull) return ChargingSpeedTier.CHARGED
        if (plugType == ChargePlugType.WIRELESS) return ChargingSpeedTier.WIRELESS

        val effectiveWatts = max(liveWatts, maxChargingWatts)
        return when {
            effectiveWatts >= SUPERFAST_THRESHOLD_WATTS -> ChargingSpeedTier.SUPERFAST
            effectiveWatts >= 15f -> ChargingSpeedTier.RAPID
            effectiveWatts >= 7.5f -> ChargingSpeedTier.FAST
            else -> ChargingSpeedTier.SLOW
        }
    }
}

class BatteryRepository(private val context: Context) {
    private val batteryManager = context.getSystemService(BatteryManager::class.java)
    private val _snapshot = MutableStateFlow(readStickyBattery())
    val snapshot: StateFlow<BatterySnapshot> = _snapshot.asStateFlow()

    var onBatteryUpdated: ((BatterySnapshot) -> Unit)? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent != null) {
                val parsed = parseBatteryIntent(intent)
                _snapshot.value = parsed
                onBatteryUpdated?.invoke(parsed)
            }
        }
    }

    init {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(receiver, filter)
    }

    fun refresh() {
        val parsed = readStickyBattery()
        _snapshot.value = parsed
        onBatteryUpdated?.invoke(parsed)
    }

    private fun readStickyBattery(): BatterySnapshot {
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return if (sticky != null) parseBatteryIntent(sticky) else BatterySnapshot()
    }

    private fun parseBatteryIntent(intent: Intent): BatterySnapshot {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 80

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val plugType = when {
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> ChargePlugType.AC
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ChargePlugType.WIRELESS
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> ChargePlugType.USB
            else -> ChargePlugType.NONE
        }

        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4150)

        // Framework populates max_charging_current (uA) & max_charging_voltage (uV)
        // e.g. Nothing Phone 3a 50W charger reports 2,500,000 uA * 20,000,000 uV = 50.0W
        val maxCurrentUa = intent.getIntExtra("max_charging_current", -1)
        val maxVoltageUv = intent.getIntExtra("max_charging_voltage", -1)
        val maxChargingWatts = if (maxCurrentUa > 0 && maxVoltageUv > 0) {
            val rawW = (maxCurrentUa / 1_000_000f) * (maxVoltageUv / 1_000_000f)
            (rawW * 10f).roundToInt() / 10f
        } else 0f

        val rawCurrent = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val currentMa = if (abs(rawCurrent) > 10_000) rawCurrent / 1000 else rawCurrent
        val liveWatts = ((abs(currentMa) / 1000f) * (voltageMv / 1000f) * 10f).roundToInt() / 10f

        val chargeTimeMs = if (isCharging && !isFull) {
            runCatching { batteryManager?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
        } else -1L
        val timeToFullMinutes = if (chargeTimeMs > 0L) {
            (chargeTimeMs / 60_000L).toInt().coerceAtLeast(1)
        } else null

        val health = when (intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val speedTier = ChargingSpeedClassifier.classify(
            isCharging = isCharging,
            isFull = isFull,
            plugType = plugType,
            liveWatts = liveWatts,
            maxChargingWatts = maxChargingWatts
        )

        val statusLabel = when {
            !isCharging -> "Discharging"
            isFull -> "Fully Charged"
            else -> speedTier.label
        }

        return BatterySnapshot(
            percent = percent,
            isCharging = isCharging,
            isFull = isFull,
            plugType = plugType,
            temperatureC = tempTenths / 10f,
            voltageMv = voltageMv,
            currentMa = currentMa,
            maxChargingWatts = maxChargingWatts,
            healthLabel = health,
            speedTier = speedTier,
            statusLabel = statusLabel,
            timeToFullMinutes = timeToFullMinutes
        )
    }
}
