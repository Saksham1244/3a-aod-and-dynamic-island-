package com.glyph3a.aod.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

enum class BluetoothDeviceKind(val label: String) {
    AUDIO("Audio"),
    WEARABLE("Watch"),
    INPUT("Input"),
    OTHER("Device")
}

data class BluetoothDeviceBattery(
    val address: String,
    val name: String,
    val batteryPercent: Int?, // null if connected device doesn't report battery yet
    val kind: BluetoothDeviceKind,
    val isConnected: Boolean = true,
    val brand: BluetoothBrand = BluetoothBrand.NONE,
    val productBadge: String = kind.label.uppercase(),
    val displayName: String = name,
    val isTwsBuds: Boolean = false,
    val budsSplit: BudsBatterySplit? = null
)

class BluetoothBatteryRepository(private val context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val prefs = appContext.getSharedPreferences("bt_battery_cache", Context.MODE_PRIVATE)

    private val _devices = MutableStateFlow<List<BluetoothDeviceBattery>>(emptyList())
    val devices: StateFlow<List<BluetoothDeviceBattery>> = _devices.asStateFlow()

    private val _hasPermission = MutableStateFlow(checkBluetoothPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private val connectedFromProfiles = ConcurrentHashMap<String, BluetoothDevice>()
    private val batteryCache = ConcurrentHashMap<String, Int>()
    private val splitCache = ConcurrentHashMap<String, BudsBatterySplit>()
    private val sessionCaseCache = ConcurrentHashMap<String, Pair<Int, Boolean>>()
    private val gattQueriedThisSession = ConcurrentHashMap.newKeySet<String>()
    private val lastSppQueryMs = ConcurrentHashMap<String, Long>()
    private val sppInFlight = ConcurrentHashMap.newKeySet<String>()
    private val sppExecutor = Executors.newSingleThreadExecutor()

    var onDevicesUpdated: ((List<BluetoothDeviceBattery>) -> Unit)? = null

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!checkBluetoothPermission()) return
            val action = intent?.action ?: return
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }

            when (action) {
                ACTION_BATTERY_LEVEL_CHANGED -> {
                    val lvl = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    if (device != null && lvl in 0..100) {
                        cacheBattery(device.address, lvl)
                    }
                }

                BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                    val cmd = intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
                    @Suppress("DEPRECATION")
                    val rawArgs = intent.getSerializableExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS)
                    val args = (rawArgs as? Array<*>)?.mapNotNull { it }?.toTypedArray()
                    if (device != null && cmd != null && args != null) {
                        parseHeadsetBatteryEvent(cmd, args)?.let { pct ->
                            cacheBattery(device.address, pct)
                        }
                    }
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (device != null) {
                        connectedFromProfiles.remove(device.address)
                        gattQueriedThisSession.remove(device.address)
                        sessionCaseCache.remove(device.address)
                        lastSppQueryMs.remove(device.address)
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (device != null) {
                        connectedFromProfiles[device.address] = device
                        lastSppQueryMs.remove(device.address)
                    }
                }
            }
            refresh()
        }
    }

    init {
        loadPersistedCache()
        registerReceiverSafely()
        refresh()
    }

    fun checkBluetoothPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun refresh(forceNothingSpp: Boolean = false) {
        refreshInternal(triggerAsyncProbes = true, forceNothingSpp = forceNothingSpp)
    }

    @SuppressLint("MissingPermission")
    private fun refreshInternal(
        triggerAsyncProbes: Boolean,
        forceNothingSpp: Boolean = false
    ) {
        val granted = checkBluetoothPermission()
        _hasPermission.value = granted
        if (!granted) {
            _devices.value = emptyList()
            onDevicesUpdated?.invoke(emptyList())
            return
        }

        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            _devices.value = emptyList()
            onDevicesUpdated?.invoke(emptyList())
            return
        }

        if (triggerAsyncProbes) {
            queryProfileConnected(btAdapter, BluetoothProfile.HEADSET)
            queryProfileConnected(btAdapter, BluetoothProfile.A2DP)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                queryProfileConnected(btAdapter, BluetoothProfile.LE_AUDIO)
            }
        }

        val gattDevices = runCatching {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
        }.getOrDefault(emptyList())

        val bondedConnected = runCatching {
            btAdapter.bondedDevices.orEmpty().filter { isDeviceConnected(it) }
        }.getOrDefault(emptyList())

        val allConnected = linkedMapOf<String, BluetoothDevice>()
        bondedConnected.forEach { allConnected[it.address] = it }
        gattDevices.forEach { allConnected[it.address] = it }
        connectedFromProfiles.values.forEach {
            if (isDeviceConnected(it)) {
                allConnected[it.address] = it
            }
        }

        val items = sortBluetoothDevices(
            allConnected.values.map { device ->
                buildDeviceBatteryItem(
                    device = device,
                    triggerAsyncProbes = triggerAsyncProbes,
                    forceNothingSpp = forceNothingSpp
                )
            }
        )

        _devices.value = items
        onDevicesUpdated?.invoke(items)
    }

    @SuppressLint("MissingPermission")
    private fun buildDeviceBatteryItem(
        device: BluetoothDevice,
        triggerAsyncProbes: Boolean,
        forceNothingSpp: Boolean
    ): BluetoothDeviceBattery {
        val rawName = runCatching { device.name }.getOrNull().takeUnless { it.isNullOrBlank() }
            ?: device.address
        val kind = classifyKind(device)
        val uuidStrings = runCatching {
            device.uuids?.map { it.uuid.toString().lowercase() }.orEmpty()
        }.getOrDefault(emptyList())
        val hasNothingSppUuid = uuidStrings.contains(NothingSppBatteryProtocol.NOTHING_SPP_UUID.toString())
        val productProfile = NothingProductDetector.classify(
            name = rawName,
            kind = kind,
            hasNothingSppUuid = hasNothingSppUuid
        )

        val split = resolveBudsSplit(device, productProfile)
        val pct = resolveBatteryPercent(device) ?: split?.summaryPercent()

        if (triggerAsyncProbes) {
            if (productProfile.supportsNothingSpp) {
                maybeQueryNothingSpp(device, forceNothingSpp)
            } else if (pct == null && !gattQueriedThisSession.contains(device.address)) {
                gattQueriedThisSession.add(device.address)
                tryReadGattBattery(device)
            }
        }

        return BluetoothDeviceBattery(
            address = device.address,
            name = rawName,
            batteryPercent = pct,
            kind = kind,
            isConnected = true,
            brand = productProfile.brand,
            productBadge = productProfile.badgeText,
            displayName = productProfile.displayName,
            isTwsBuds = productProfile.isTwsBuds,
            budsSplit = split
        )
    }

    private fun sortBluetoothDevices(items: List<BluetoothDeviceBattery>): List<BluetoothDeviceBattery> {
        return items.sortedWith(
            compareByDescending<BluetoothDeviceBattery> { it.brand != BluetoothBrand.NONE }
                .thenByDescending { it.isTwsBuds }
                .thenBy { it.displayName }
        )
    }

    private fun queryProfileConnected(btAdapter: BluetoothAdapter, profile: Int) {
        runCatching {
            btAdapter.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
                @SuppressLint("MissingPermission")
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile?) {
                    if (proxy != null && checkBluetoothPermission()) {
                        val list = runCatching { proxy.connectedDevices }.getOrDefault(emptyList())
                        var changed = false
                        list.forEach { dev ->
                            if (!connectedFromProfiles.containsKey(dev.address)) {
                                connectedFromProfiles[dev.address] = dev
                                changed = true
                            }
                        }
                        btAdapter.closeProfileProxy(p, proxy)
                        if (changed) publishSnapshotFromCurrentState()
                    } else if (proxy != null) {
                        btAdapter.closeProfileProxy(p, proxy)
                    }
                }

                override fun onServiceDisconnected(p: Int) = Unit
            }, profile)
        }
    }

    @SuppressLint("MissingPermission")
    private fun publishSnapshotFromCurrentState() {
        val btAdapter = adapter ?: return
        if (!checkBluetoothPermission() || !btAdapter.isEnabled) return
        val items = connectedFromProfiles.values
            .filter { isDeviceConnected(it) }
            .distinctBy { it.address }
            .map { dev -> buildDeviceBatteryItem(dev, triggerAsyncProbes = true, forceNothingSpp = false) }

        if (items.isNotEmpty() || _devices.value.isNotEmpty()) {
            val merged = sortBluetoothDevices((items + _devices.value).distinctBy { it.address })
            _devices.value = merged
            onDevicesUpdated?.invoke(merged)
        }
    }

    private fun resolveBudsSplit(
        device: BluetoothDevice,
        productProfile: NothingProductProfile
    ): BudsBatterySplit? {
        if (!productProfile.isTwsBuds) return null

        val metadataSplit = readUntetheredMetadataSplit(device)
        if (metadataSplit != null && metadataSplit.hasAnyValue()) {
            val enriched = enrichCaseFromSession(device.address, metadataSplit)
            cacheBudsSplit(device.address, enriched)
            return enriched
        }
        return splitCache[device.address]?.let { enrichCaseFromSession(device.address, it) }
    }

    private fun readUntetheredMetadataSplit(device: BluetoothDevice): BudsBatterySplit? {
        fun readIntMeta(key: Int): Int? = runCatching {
            val m = device.javaClass.getMethod("getMetadata", Int::class.javaPrimitiveType)
            val bytes = m.invoke(device, key) as? ByteArray ?: return@runCatching null
            String(bytes).trim().toIntOrNull()?.takeIf { it in 0..100 }
        }.getOrNull()

        fun readBoolMeta(key: Int): Boolean = runCatching {
            val m = device.javaClass.getMethod("getMetadata", Int::class.javaPrimitiveType)
            val bytes = m.invoke(device, key) as? ByteArray ?: return@runCatching false
            String(bytes).trim().equals("true", ignoreCase = true)
        }.getOrNull() ?: false

        val left = readIntMeta(10)
        val right = readIntMeta(11)
        val casePct = readIntMeta(12)
        if (left == null && right == null && casePct == null) return null

        return BudsBatterySplit(
            leftPercent = left,
            rightPercent = right,
            casePercent = casePct,
            leftCharging = readBoolMeta(13),
            rightCharging = readBoolMeta(14),
            caseCharging = readBoolMeta(15)
        )
    }

    private fun enrichCaseFromSession(address: String, split: BudsBatterySplit): BudsBatterySplit {
        return if (split.casePercent != null) {
            sessionCaseCache[address] = split.casePercent to split.caseCharging
            split
        } else {
            val cachedCase = sessionCaseCache[address]
            if (cachedCase != null) {
                split.copy(casePercent = cachedCase.first, caseCharging = cachedCase.second)
            } else {
                split
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun maybeQueryNothingSpp(device: BluetoothDevice, force: Boolean) {
        if (!checkBluetoothPermission()) return
        val address = device.address
        val now = SystemClock.elapsedRealtime()
        val last = lastSppQueryMs[address] ?: 0L
        if (!force && now - last < SPP_POLL_COOLDOWN_MS) return
        if (!sppInFlight.add(address)) return

        lastSppQueryMs[address] = now
        sppExecutor.execute {
            try {
                val result = queryNothingSppBattery(device)
                if (result != null) {
                    result.split?.let { rawSplit ->
                        val enriched = enrichCaseFromSession(address, rawSplit)
                        cacheBudsSplit(address, enriched)
                        enriched.summaryPercent()?.let { summary -> cacheBattery(address, summary) }
                    }
                    if (result.split == null && result.singlePercent != null) {
                        cacheBattery(address, result.singlePercent)
                    }
                    refreshInternal(triggerAsyncProbes = false)
                }
            } finally {
                sppInFlight.remove(address)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun queryNothingSppBattery(device: BluetoothDevice): NothingSppBatteryProtocol.BatteryParseResult? {
        if (!checkBluetoothPermission()) return null
        if (runCatching { adapter?.isDiscovering == true }.getOrDefault(false)) {
            runCatching { adapter?.cancelDiscovery() }
        }

        val uuid = NothingSppBatteryProtocol.NOTHING_SPP_UUID
        val socket = runCatching { device.createRfcommSocketToServiceRecord(uuid) }.getOrNull()
            ?: runCatching { device.createInsecureRfcommSocketToServiceRecord(uuid) }.getOrNull()
            ?: return null

        return try {
            try {
                socket.connect()
            } catch (primaryErr: Throwable) {
                runCatching { socket.close() }
                val fallback = device.createInsecureRfcommSocketToServiceRecord(uuid)
                fallback.connect()
                return readBatteryOverConnectedSocket(fallback, device.name ?: device.address)
            }
            readBatteryOverConnectedSocket(socket, device.name ?: device.address)
        } catch (t: Throwable) {
            Log.d(TAG, "SPP battery query failed for ${device.address}: ${t.message}")
            null
        }
    }

    private fun readBatteryOverConnectedSocket(
        socket: android.bluetooth.BluetoothSocket,
        label: String
    ): NothingSppBatteryProtocol.BatteryParseResult? {
        return try {
            val out = socket.outputStream
            val input = socket.inputStream
            val req = NothingSppBatteryProtocol.buildGetBatteryPacket(seq = 0x02)
            out.write(req)
            out.flush()

            val collected = ByteArrayOutputStream()
            val chunk = ByteArray(128)
            val deadline = SystemClock.elapsedRealtime() + 2_200L
            while (SystemClock.elapsedRealtime() < deadline) {
                val avail = runCatching { input.available() }.getOrDefault(0)
                if (avail > 0) {
                    val count = input.read(chunk, 0, minOf(chunk.size, avail))
                    if (count > 0) {
                        collected.write(chunk, 0, count)
                        val bytes = collected.toByteArray()
                        val parsed = NothingSppBatteryProtocol.parseBatteryFromBuffer(bytes)
                        if (parsed != null) {
                            Log.d(
                                TAG,
                                "SPP battery [$label]: L=${parsed.split?.leftPercent}, R=${parsed.split?.rightPercent}, C=${parsed.split?.casePercent}, single=${parsed.singlePercent}"
                            )
                            return parsed
                        }
                    }
                } else {
                    Thread.sleep(60L)
                }
            }
            val remaining = collected.toByteArray()
            if (remaining.isNotEmpty()) {
                val hex = remaining.joinToString(" ") { "%02X".format(it) }
                Log.d(TAG, "SPP unparsed frame [$label]: $hex")
                NothingSppBatteryProtocol.parseBatteryFromBuffer(remaining)
            } else {
                Log.d(TAG, "SPP timeout without response [$label]")
                null
            }
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        if (connectedFromProfiles.containsKey(device.address)) return true
        val gattList = runCatching {
            bluetoothManager?.getConnectedDevices(BluetoothProfile.GATT).orEmpty()
        }.getOrDefault(emptyList())
        if (gattList.any { it.address == device.address }) return true

        return runCatching {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        }.getOrDefault(false)
    }

    private fun resolveBatteryPercent(device: BluetoothDevice): Int? {
        val reflected = runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            method.invoke(device) as? Int
        }.getOrNull()
        if (reflected != null && reflected in 0..100) {
            cacheBattery(device.address, reflected)
            return reflected
        }
        return batteryCache[device.address]
    }

    @SuppressLint("MissingPermission")
    private fun tryReadGattBattery(device: BluetoothDevice) {
        if (!checkBluetoothPermission()) return
        val type = runCatching { device.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        if (type != BluetoothDevice.DEVICE_TYPE_LE && type != BluetoothDevice.DEVICE_TYPE_DUAL) {
            return
        }

        runCatching {
            device.connectGatt(appContext, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        gatt.close()
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val service = gatt.getService(BATTERY_SERVICE_UUID)
                    val char = service?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                    if (char != null) {
                        gatt.readCharacteristic(char)
                    } else {
                        gatt.disconnect()
                    }
                }

                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray,
                    status: Int
                ) {
                    if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) {
                        val level = value[0].toInt() and 0xFF
                        if (level in 0..100) {
                            cacheBattery(device.address, level)
                            refresh()
                        }
                    }
                    gatt.disconnect()
                }
            }, BluetoothDevice.TRANSPORT_LE)
        }
    }

    @SuppressLint("MissingPermission")
    private fun classifyKind(device: BluetoothDevice): BluetoothDeviceKind {
        val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        return when (major) {
            BluetoothClass.Device.Major.AUDIO_VIDEO -> BluetoothDeviceKind.AUDIO
            BluetoothClass.Device.Major.WEARABLE -> BluetoothDeviceKind.WEARABLE
            BluetoothClass.Device.Major.PERIPHERAL -> BluetoothDeviceKind.INPUT
            else -> BluetoothDeviceKind.OTHER
        }
    }

    private fun registerReceiverSafely() {
        val filter = IntentFilter().apply {
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
            addAction(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun cacheBattery(address: String, percent: Int) {
        batteryCache[address] = percent
        prefs.edit().putInt("lvl_$address", percent).apply()
    }

    private fun cacheBudsSplit(address: String, split: BudsBatterySplit) {
        splitCache[address] = split
        val packed = listOf(
            split.leftPercent ?: -1,
            split.rightPercent ?: -1,
            split.casePercent ?: -1,
            if (split.leftCharging) 1 else 0,
            if (split.rightCharging) 1 else 0,
            if (split.caseCharging) 1 else 0
        ).joinToString(",")
        prefs.edit().putString("split_$address", packed).apply()
    }

    private fun loadPersistedCache() {
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("lvl_") && value is Int && value in 0..100) {
                batteryCache[key.removePrefix("lvl_")] = value
            } else if (key.startsWith("split_") && value is String) {
                val parts = value.split(",").mapNotNull { it.toIntOrNull() }
                if (parts.size == 6) {
                    val split = BudsBatterySplit(
                        leftPercent = parts[0].takeIf { it in 0..100 },
                        rightPercent = parts[1].takeIf { it in 0..100 },
                        casePercent = parts[2].takeIf { it in 0..100 },
                        leftCharging = parts[3] == 1,
                        rightCharging = parts[4] == 1,
                        caseCharging = parts[5] == 1
                    )
                    if (split.hasAnyValue()) {
                        splitCache[key.removePrefix("split_")] = split
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "GlyphBt"
        private const val SPP_POLL_COOLDOWN_MS = 12_000L
        private const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private val BATTERY_SERVICE_UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        private val BATTERY_LEVEL_CHAR_UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

        /**
         * Parses AT+IPHONEACCEV and AT+XEVENT headset battery reports.
         */
        fun parseHeadsetBatteryEvent(cmd: String, args: Array<Any>): Int? {
            return when {
                cmd.equals("+IPHONEACCEV", ignoreCase = true) && args.size >= 3 -> {
                    // Format: count, key1, val1, ... where key=1 is battery level (0..9 -> 10..100%)
                    for (i in 1 until args.size - 1 step 2) {
                        val key = (args[i] as? Number)?.toInt()
                        val value = (args[i + 1] as? Number)?.toInt()
                        if (key == 1 && value != null && value in 0..9) {
                            return ((value + 1) * 10).coerceIn(10, 100)
                        }
                    }
                    null
                }
                cmd.equals("+XEVENT", ignoreCase = true) && args.size >= 3 -> {
                    val eventName = args[0]?.toString().orEmpty()
                    val level = (args[1] as? Number)?.toInt()
                    val max = (args[2] as? Number)?.toInt()
                    if (eventName.equals("BATTERY", ignoreCase = true) &&
                        level != null && max != null && max > 0
                    ) {
                        ((level * 100f) / max).toInt().coerceIn(0, 100)
                    } else null
                }
                else -> null
            }
        }
    }
}
