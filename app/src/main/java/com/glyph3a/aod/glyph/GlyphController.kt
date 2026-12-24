package com.glyph3a.aod.glyph

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
import com.glyph3a.aod.data.AppSettings
import com.glyph3a.aod.data.BatterySnapshot
import com.nothing.ketchum.Common
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphException
import com.nothing.ketchum.GlyphManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class GlyphConnectionState(val label: String, val isHardwareActive: Boolean) {
    SIMULATOR_ONLY("Simulator Mode (Non-3a / No Service)", false),
    CONNECTING("Connecting to Nothing Glyph Service...", false),
    CONNECTED_UNAUTHORIZED("Connected — Authorization Needed (Enable Debug Mode)", false),
    READY("Nothing Phone (3a) Glyph Ready", true)
}

data class FocusTimerState(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0
)

class GlyphController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var glyphManager: GlyphManager? = null
    private var sessionOpen = false
    private var activeJob: Job? = null
    private var focusTimerJob: Job? = null
    private val manualFrame = IntArray(Phone3aGlyphLayout.TOTAL_LEDS)

    private val _connectionState = MutableStateFlow(GlyphConnectionState.CONNECTING)
    val connectionState: StateFlow<GlyphConnectionState> = _connectionState.asStateFlow()

    private val _visualIntensities = MutableStateFlow(List(Phone3aGlyphLayout.TOTAL_LEDS) { 0f })
    val visualIntensities: StateFlow<List<Float>> = _visualIntensities.asStateFlow()

    private val _isGlyphActive = MutableStateFlow(false)
    val isGlyphActive: StateFlow<Boolean> = _isGlyphActive.asStateFlow()

    private val _activeModeLabel = MutableStateFlow("Idle")
    val activeModeLabel: StateFlow<String> = _activeModeLabel.asStateFlow()

    private val _focusTimerState = MutableStateFlow(FocusTimerState())
    val focusTimerState: StateFlow<FocusTimerState> = _focusTimerState.asStateFlow()

    val isPhone3aHardware: Boolean
        get() = runCatching { Common.is24111() }.getOrDefault(false)

    val deviceModelLabel: String
        get() = "${Build.MANUFACTURER} ${Build.MODEL}"

    private val callback = object : GlyphManager.Callback {
        override fun onServiceConnected(componentName: ComponentName?) {
            val gm = glyphManager ?: return
            val registered = runCatching {
                when {
                    Common.is24111() -> gm.register(Glyph.DEVICE_24111)
                    Common.is20111() -> gm.register(Glyph.DEVICE_20111)
                    Common.is22111() -> gm.register(Glyph.DEVICE_22111)
                    Common.is23111() -> gm.register(Glyph.DEVICE_23111)
                    Common.is23113() -> gm.register(Glyph.DEVICE_23113)
                    Common.is25111() -> gm.register(Glyph.DEVICE_25111)
                    Common.is25131() -> gm.register(Glyph.DEVICE_25131)
                    else -> gm.register()
                }
            }.getOrDefault(false)

            _connectionState.value = if (registered) {
                GlyphConnectionState.READY
            } else {
                GlyphConnectionState.CONNECTED_UNAUTHORIZED
            }
            Log.i(TAG, "GlyphService connected. registered=$registered model=${Build.MODEL}")
        }

        override fun onServiceDisconnected(componentName: ComponentName?) {
            sessionOpen = false
            _connectionState.value = if (isAnyNothingDevice()) {
                GlyphConnectionState.CONNECTING
            } else {
                GlyphConnectionState.SIMULATOR_ONLY
            }
        }
    }

    init {
        initSdk()
    }

    fun initSdk() {
        runCatching {
            if (glyphManager == null) {
                glyphManager = GlyphManager.getInstance(appContext)
            }
            _connectionState.value = GlyphConnectionState.CONNECTING
            glyphManager?.init(callback)
            scope.launch {
                delay(1500)
                if (_connectionState.value == GlyphConnectionState.CONNECTING) {
                    _connectionState.value = GlyphConnectionState.SIMULATOR_ONLY
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Glyph SDK init unavailable, using simulator mode: ${err.message}")
            _connectionState.value = GlyphConnectionState.SIMULATOR_ONLY
        }
    }

    fun pulseBattery(
        snapshot: BatterySnapshot,
        hasUnreadNotifications: Boolean,
        settings: AppSettings,
        durationSecondsOverride: Int? = null,
        reason: String = "Battery Gauge"
    ) {
        if (_focusTimerState.value.isRunning) return
        val durationSec = (durationSecondsOverride ?: settings.glyphDurationSeconds).coerceIn(2, 60)
        startAnimatedBatteryJob(
            snapshotProvider = { snapshot },
            unreadProvider = { hasUnreadNotifications },
            settingsProvider = { settings },
            durationMillis = durationSec * 1000L,
            label = "$reason (${snapshot.percent}%)"
        )
    }

    fun startContinuousBattery(
        snapshotProvider: () -> BatterySnapshot,
        unreadProvider: () -> Boolean,
        settingsProvider: () -> AppSettings,
        label: String = "Continuous Battery"
    ) {
        if (_focusTimerState.value.isRunning) return
        startAnimatedBatteryJob(
            snapshotProvider = snapshotProvider,
            unreadProvider = unreadProvider,
            settingsProvider = settingsProvider,
            durationMillis = null,
            label = label
        )
    }

    fun previewBatteryPercent(
        percent: Int,
        isCharging: Boolean,
        hasUnreadNotifications: Boolean,
        settings: AppSettings
    ) {
        activeJob?.cancel()
        _activeModeLabel.value = "Preview $percent%"
        _isGlyphActive.value = true
        ensureSessionOpen()
        val frame = Phone3aGlyphLayout.computeBatteryFrame(
            percent = percent,
            isCharging = isCharging,
            hasUnreadNotifications = hasUnreadNotifications,
            style = settings.glyphBatteryStyle,
            brightnessFraction = settings.glyphBrightness,
            notifyZoneB = settings.glyphNotifyZoneB,
            lowBatteryAlert = settings.glyphLowBatteryAlert,
            animationTick = 0
        )
        applyHardwareFrame(frame)
    }

    /**
     * Reddit Fix #2a: Stepless 36-LED Soft Ring Torch.
     */
    fun startTorch(brightnessFraction: Float) {
        focusTimerJob?.cancel()
        _focusTimerState.value = FocusTimerState()
        activeJob?.cancel()
        _activeModeLabel.value = "Glyph Torch ${(brightnessFraction * 100).roundToInt()}%"
        _isGlyphActive.value = true
        ensureSessionOpen()
        applyHardwareFrame(Phone3aGlyphLayout.computeTorchFrame(brightnessFraction))
    }

    /**
     * Reddit Fix #2b: Sticky-Glyph Emergency Reset (clears hung LEDs without reboot).
     */
    fun forceResetAllLeds() {
        focusTimerJob?.cancel()
        _focusTimerState.value = FocusTimerState()
        activeJob?.cancel()
        activeJob = null
        manualFrame.fill(0)
        _isGlyphActive.value = false
        _activeModeLabel.value = "Reset Complete"
        _visualIntensities.value = List(Phone3aGlyphLayout.TOTAL_LEDS) { 0f }

        if (_connectionState.value == GlyphConnectionState.READY) {
            runCatching {
                ensureSessionOpen()
                glyphManager?.setFrameColors(IntArray(Phone3aGlyphLayout.TOTAL_LEDS))
                glyphManager?.turnOff()
            }.onFailure { err ->
                Log.w(TAG, "forceResetAllLeds error: ${err.message}")
            }
            closeSessionSafely()
        }
    }

    /**
     * Reddit Fix #4: Reliable Zone C (20-LED) Focus / Pomodoro Countdown Timer.
     */
    fun startFocusTimer(minutes: Int, brightnessFraction: Float, onComplete: () -> Unit = {}) {
        val totalSec = (minutes.coerceIn(1, 180)) * 60
        activeJob?.cancel()
        focusTimerJob?.cancel()
        ensureSessionOpen()

        focusTimerJob = scope.launch {
            var remaining = totalSec
            try {
                while (isActive && remaining > 0) {
                    _focusTimerState.value = FocusTimerState(
                        isRunning = true,
                        remainingSeconds = remaining,
                        totalSeconds = totalSec
                    )
                    val m = remaining / 60
                    val s = remaining % 60
                    _activeModeLabel.value = "Focus %02d:%02d".format(m, s)
                    _isGlyphActive.value = true
                    val frame = Phone3aGlyphLayout.computeTimerFrame(
                        remainingFraction = remaining / totalSec.toFloat(),
                        brightnessFraction = brightnessFraction
                    )
                    applyHardwareFrame(frame)
                    delay(1000L)
                    remaining--
                }

                // Completion celebration flash across all 36 LEDs
                if (isActive) {
                    _focusTimerState.value = FocusTimerState()
                    _activeModeLabel.value = "Focus Complete!"
                    repeat(4) { idx ->
                        val flash = if (idx % 2 == 0) {
                            Phone3aGlyphLayout.computeTorchFrame(brightnessFraction)
                        } else {
                            IntArray(Phone3aGlyphLayout.TOTAL_LEDS)
                        }
                        applyHardwareFrame(flash)
                        delay(260L)
                    }
                    onComplete()
                    turnOff()
                }
            } finally {
                if (!isActive) {
                    _focusTimerState.value = FocusTimerState()
                }
            }
        }
    }

    fun stopFocusTimer() {
        focusTimerJob?.cancel()
        focusTimerJob = null
        _focusTimerState.value = FocusTimerState()
        turnOff()
    }

    /**
     * Reddit Fix #3: Thermal warning flash pattern on Zone A + Zone B.
     */
    fun pulseThermalAlert(brightnessFraction: Float) {
        if (_focusTimerState.value.isRunning) return
        activeJob?.cancel()
        _activeModeLabel.value = "Thermal Alert"
        _isGlyphActive.value = true
        ensureSessionOpen()

        activeJob = scope.launch {
            try {
                repeat(12) { tick ->
                    applyHardwareFrame(Phone3aGlyphLayout.computeThermalAlertFrame(tick, brightnessFraction))
                    delay(220L)
                }
            } finally {
                turnOff()
            }
        }
    }

    /**
     * Reddit Fix #5: Gentle Zone B Essential unread message pulse.
     */
    fun pulseEssentialReminder(brightnessFraction: Float) {
        if (_focusTimerState.value.isRunning || _isGlyphActive.value) return
        activeJob?.cancel()
        _activeModeLabel.value = "Essential Message"
        _isGlyphActive.value = true
        ensureSessionOpen()

        activeJob = scope.launch {
            try {
                repeat(14) { tick ->
                    applyHardwareFrame(Phone3aGlyphLayout.computeEssentialReminderFrame(tick, brightnessFraction))
                    delay(150L)
                }
            } finally {
                turnOff()
            }
        }
    }

    fun runZoneTest(test: Phone3aGlyphLayout.GlyphZoneTest, brightnessFraction: Float) {
        focusTimerJob?.cancel()
        _focusTimerState.value = FocusTimerState()
        activeJob?.cancel()
        if (test == Phone3aGlyphLayout.GlyphZoneTest.ALL_OFF) {
            turnOff()
            return
        }
        _activeModeLabel.value = test.name.replace('_', ' ')
        _isGlyphActive.value = true
        ensureSessionOpen()

        activeJob = scope.launch {
            var tick = 0
            while (isActive) {
                val frame = Phone3aGlyphLayout.computeZoneTestFrame(test, tick, brightnessFraction)
                applyHardwareFrame(frame)
                tick++
                delay(110)
            }
        }
    }

    fun toggleManualSegment(index: Int, brightnessFraction: Float) {
        if (index !in 0 until Phone3aGlyphLayout.TOTAL_LEDS) return
        focusTimerJob?.cancel()
        _focusTimerState.value = FocusTimerState()
        activeJob?.cancel()
        ensureSessionOpen()

        val maxLevel = (Phone3aGlyphLayout.MAX_BRIGHTNESS * brightnessFraction.coerceIn(0.1f, 1.0f)).roundToInt()
        manualFrame[index] = if (manualFrame[index] > 0) 0 else maxLevel
        val hasAnyLit = manualFrame.any { it > 0 }
        _isGlyphActive.value = hasAnyLit
        _activeModeLabel.value = if (hasAnyLit) "Manual Segment #${index + 1}" else "Idle"
        applyHardwareFrame(manualFrame.copyOf())
        if (!hasAnyLit) {
            closeSessionSafely()
        }
    }

    fun turnOff() {
        activeJob?.cancel()
        activeJob = null
        manualFrame.fill(0)
        _isGlyphActive.value = false
        _activeModeLabel.value = "Idle"
        _visualIntensities.value = List(Phone3aGlyphLayout.TOTAL_LEDS) { 0f }

        if (_connectionState.value == GlyphConnectionState.READY) {
            runCatching {
                glyphManager?.turnOff()
            }.onFailure { err ->
                Log.w(TAG, "turnOff error: ${err.message}")
            }
        }
        closeSessionSafely()
    }

    fun release() {
        focusTimerJob?.cancel()
        turnOff()
        runCatching { glyphManager?.unInit() }
        glyphManager = null
    }

    private fun startAnimatedBatteryJob(
        snapshotProvider: () -> BatterySnapshot,
        unreadProvider: () -> Boolean,
        settingsProvider: () -> AppSettings,
        durationMillis: Long?,
        label: String
    ) {
        activeJob?.cancel()
        _activeModeLabel.value = label
        _isGlyphActive.value = true
        ensureSessionOpen()

        activeJob = scope.launch {
            val startMs = System.currentTimeMillis()
            var tick = 0
            try {
                while (isActive) {
                    val snap = snapshotProvider()
                    val settings = settingsProvider()
                    val unread = unreadProvider()

                    val frame = Phone3aGlyphLayout.computeBatteryFrame(
                        percent = snap.percent,
                        isCharging = snap.isCharging,
                        hasUnreadNotifications = unread,
                        style = settings.glyphBatteryStyle,
                        brightnessFraction = settings.glyphBrightness,
                        notifyZoneB = settings.glyphNotifyZoneB,
                        lowBatteryAlert = settings.glyphLowBatteryAlert,
                        animationTick = tick
                    )
                    applyHardwareFrame(frame)
                    tick++

                    if (durationMillis != null && System.currentTimeMillis() - startMs >= durationMillis) {
                        break
                    }
                    val needsFastAnim = snap.isCharging ||
                        (settings.glyphNotifyZoneB && unread) ||
                        (settings.glyphLowBatteryAlert && snap.percent <= 20)
                    delay(if (needsFastAnim) 160L else 450L)
                }
            } finally {
                if (durationMillis != null) {
                    turnOff()
                }
            }
        }
    }

    private fun ensureSessionOpen() {
        if (_connectionState.value != GlyphConnectionState.READY || sessionOpen) return
        runCatching {
            glyphManager?.openSession()
            sessionOpen = true
        }.onFailure { err ->
            Log.w(TAG, "openSession failed: ${err.message}")
        }
    }

    private fun closeSessionSafely() {
        if (!sessionOpen) return
        runCatching {
            glyphManager?.closeSession()
        }.onFailure { err ->
            Log.w(TAG, "closeSession failed: ${err.message}")
        }
        sessionOpen = false
    }

    private fun applyHardwareFrame(frame: IntArray) {
        _visualIntensities.value = frame.map { (it / Phone3aGlyphLayout.MAX_BRIGHTNESS.toFloat()).coerceIn(0f, 1f) }
        if (_connectionState.value != GlyphConnectionState.READY) return

        val gm = glyphManager ?: return
        try {
            if (!sessionOpen) {
                gm.openSession()
                sessionOpen = true
            }
            if (isPhone3aHardware) {
                gm.setFrameColors(frame)
            } else {
                val builder = gm.glyphFrameBuilder
                val channelSize = builder.build().channel.size
                for (i in 0 until minOf(channelSize, frame.size)) {
                    if (frame[i] > 0) builder.buildChannel(i, frame[i])
                }
                gm.toggle(builder.build())
            }
        } catch (e: GlyphException) {
            Log.w(TAG, "GlyphException while setting frame: ${e.message}")
            sessionOpen = false
        } catch (t: Throwable) {
            Log.w(TAG, "Unexpected Glyph error: ${t.message}")
        }
    }

    private fun isAnyNothingDevice(): Boolean = runCatching {
        Common.is24111() || Common.is20111() || Common.is22111() ||
            Common.is23111() || Common.is23113() || Common.is25111() || Common.is25131()
    }.getOrDefault(false)

    companion object {
        private const val TAG = "GlyphController"
    }
}
