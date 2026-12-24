package com.glyph3a.aod.data

import java.util.UUID

enum class BluetoothBrand(val badge: String) {
    NONE(""),
    NOTHING("NOTHING"),
    CMF("CMF")
}

data class BudsBatterySplit(
    val leftPercent: Int? = null,
    val rightPercent: Int? = null,
    val casePercent: Int? = null,
    val leftCharging: Boolean = false,
    val rightCharging: Boolean = false,
    val caseCharging: Boolean = false
) {
    fun hasAnyValue(): Boolean =
        leftPercent != null || rightPercent != null || casePercent != null

    fun summaryPercent(): Int? {
        val budLevels = listOfNotNull(leftPercent, rightPercent)
        return budLevels.minOrNull() ?: casePercent
    }

    fun formatCompactParts(): String {
        val parts = mutableListOf<String>()
        leftPercent?.let { parts.add("L $it%${if (leftCharging) "+" else ""}") }
        rightPercent?.let { parts.add("R $it%${if (rightCharging) "+" else ""}") }
        casePercent?.let { parts.add("C $it%${if (caseCharging) "+" else ""}") }
        return parts.joinToString(" • ")
    }
}

data class NothingProductProfile(
    val brand: BluetoothBrand,
    val isTwsBuds: Boolean,
    val supportsNothingSpp: Boolean,
    val badgeText: String,
    val displayName: String
)

object NothingProductDetector {
    private val ownerPrefixRegex = Regex("^.+?['’]s\\s+", RegexOption.IGNORE_CASE)
    private val nothingEarModelRegex = Regex("\\bear\\s*\\((?:1|2|3|a|open|stick|2024)\\b", RegexOption.IGNORE_CASE)

    fun classify(
        name: String,
        kind: BluetoothDeviceKind,
        hasNothingSppUuid: Boolean
    ): NothingProductProfile {
        val lower = name.lowercase()
        val isWatch = lower.contains("watch") || kind == BluetoothDeviceKind.WEARABLE
        val isNeckband = lower.contains("neckband")
        val isOverEarHeadphone = lower.contains("headphone")
        val isCmfName = lower.contains("cmf")
        val isNothingName = lower.contains("nothing") ||
            nothingEarModelRegex.containsMatchIn(lower) ||
            lower.trim() == "ear"

        val brand = when {
            isCmfName -> BluetoothBrand.CMF
            isNothingName -> BluetoothBrand.NOTHING
            hasNothingSppUuid && lower.contains("buds") -> BluetoothBrand.CMF
            hasNothingSppUuid -> BluetoothBrand.NOTHING
            else -> BluetoothBrand.NONE
        }

        val isTwsBuds = !isWatch && !isNeckband && !isOverEarHeadphone && (
            brand != BluetoothBrand.NONE || hasNothingSppUuid
            ) && (
            lower.contains("buds") ||
                lower.contains("ear") ||
                hasNothingSppUuid
            )

        val supportsSpp = hasNothingSppUuid || (brand != BluetoothBrand.NONE && (isTwsBuds || isNeckband))

        val badgeText = when {
            brand == BluetoothBrand.CMF && isTwsBuds -> "CMF BUDS"
            brand == BluetoothBrand.CMF && isWatch -> "CMF WATCH"
            brand == BluetoothBrand.CMF -> "CMF AUDIO"
            brand == BluetoothBrand.NOTHING && isTwsBuds -> "NOTHING EAR"
            brand == BluetoothBrand.NOTHING && isOverEarHeadphone -> "NOTHING AUDIO"
            brand == BluetoothBrand.NOTHING -> "NOTHING"
            else -> kind.label.uppercase()
        }

        val displayName = if (brand != BluetoothBrand.NONE) {
            stripFastPairOwnerPrefix(name)
        } else {
            name
        }

        return NothingProductProfile(
            brand = brand,
            isTwsBuds = isTwsBuds,
            supportsNothingSpp = supportsSpp,
            badgeText = badgeText,
            displayName = displayName
        )
    }

    fun stripFastPairOwnerPrefix(rawName: String): String {
        val candidate = ownerPrefixRegex.replaceFirst(rawName, "").trim()
        val lower = candidate.lowercase()
        val looksLikeProduct = lower.contains("cmf") ||
            lower.contains("nothing") ||
            lower.contains("ear") ||
            lower.contains("buds") ||
            lower.contains("watch") ||
            lower.contains("neckband") ||
            lower.contains("headphone")
        return if (looksLikeProduct && candidate.isNotBlank()) candidate else rawName
    }
}

/**
 * Wire protocol helpers for Nothing / CMF NT Link RFCOMM SPP service.
 * Packet framing: [0x55, 0x60, 0x01, cmd0, cmd1, payloadLen, 0x00, seq, ...payload, crcLo, crcHi]
 */
object NothingSppBatteryProtocol {
    val NOTHING_SPP_UUID: UUID = UUID.fromString("aeac4a03-dff5-498f-843a-34487cf133eb")

    const val DEVICE_SINGLE = 0x01
    const val DEVICE_LEFT = 0x02
    const val DEVICE_RIGHT = 0x03
    const val DEVICE_CASE = 0x04

    fun crc16Modbus(bytes: ByteArray, length: Int = bytes.size): Int {
        var crc = 0xFFFF
        for (i in 0 until length.coerceAtMost(bytes.size)) {
            crc = crc xor (bytes[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) {
                    (crc ushr 1) xor 0xA001
                } else {
                    crc ushr 1
                }
            }
        }
        return crc and 0xFFFF
    }

    fun buildGetBatteryPacket(seq: Byte = 0x02): ByteArray {
        val body = byteArrayOf(
            0x55.toByte(),
            0x60.toByte(),
            0x01.toByte(),
            0x07.toByte(),
            0xC0.toByte(),
            0x00.toByte(),
            0x00.toByte(),
            seq
        )
        val crc = crc16Modbus(body)
        return body + byteArrayOf(
            (crc and 0xFF).toByte(),
            ((crc ushr 8) and 0xFF).toByte()
        )
    }

    data class Frame(
        val cmdByte3: Int,
        val cmdByte4: Int,
        val payload: ByteArray
    )

    data class BatteryParseResult(
        val split: BudsBatterySplit? = null,
        val singlePercent: Int? = null
    )

    fun extractValidFrames(buffer: ByteArray): List<Frame> {
        val frames = mutableListOf<Frame>()
        var i = 0
        while (i + 10 <= buffer.size) {
            if ((buffer[i].toInt() and 0xFF) == 0x55 &&
                (buffer[i + 1].toInt() and 0xFF) == 0x60
            ) {
                val payloadLen = buffer[i + 5].toInt() and 0xFF
                val frameLen = 8 + payloadLen + 2
                if (payloadLen <= 64 && i + frameLen <= buffer.size) {
                    val expectedCrc = crc16Modbus(
                        buffer.copyOfRange(i, i + 8 + payloadLen),
                        8 + payloadLen
                    )
                    val actualLo = buffer[i + 8 + payloadLen].toInt() and 0xFF
                    val actualHi = buffer[i + 8 + payloadLen + 1].toInt() and 0xFF
                    val actualCrc = actualLo or (actualHi shl 8)
                    if (expectedCrc == actualCrc) {
                        frames.add(
                            Frame(
                                cmdByte3 = buffer[i + 3].toInt() and 0xFF,
                                cmdByte4 = buffer[i + 4].toInt() and 0xFF,
                                payload = buffer.copyOfRange(i + 8, i + 8 + payloadLen)
                            )
                        )
                        i += frameLen
                        continue
                    }
                }
            }
            i++
        }
        return frames
    }

    fun parseBatteryFromBuffer(buffer: ByteArray): BatteryParseResult? {
        for (frame in extractValidFrames(buffer)) {
            val parsed = parseBatteryFrame(frame)
            if (parsed != null) {
                return parsed
            }
        }
        return null
    }

    fun parseBatteryFrame(frame: Frame): BatteryParseResult? {
        val isBatteryCommand = (frame.cmdByte3 == 0x07 && frame.cmdByte4 in setOf(0xC0, 0x40, 0xE0)) ||
            (frame.cmdByte3 == 0x01 && frame.cmdByte4 == 0xE0) ||
            (frame.cmdByte3 == 0xE0 && frame.cmdByte4 == 0x01)
        if (!isBatteryCommand) return null

        val payload = frame.payload
        if (payload.isEmpty()) return null

        val declaredCount = payload[0].toInt() and 0xFF
        if (declaredCount == 0 || declaredCount > 6) return null

        var leftPct: Int? = null
        var rightPct: Int? = null
        var casePct: Int? = null
        var singlePct: Int? = null
        var leftCharging = false
        var rightCharging = false
        var caseCharging = false

        var idx = 1
        var pairsRead = 0
        while (idx + 1 < payload.size && pairsRead < declaredCount) {
            val devId = payload[idx].toInt() and 0xFF
            val status = payload[idx + 1].toInt() and 0xFF
            val charging = (status and 0x80) != 0
            val rawLevel = status and 0x7F
            val level = if (rawLevel in 0..100) rawLevel else null

            when (devId) {
                DEVICE_LEFT -> {
                    leftPct = level
                    leftCharging = charging
                }
                DEVICE_RIGHT -> {
                    rightPct = level
                    rightCharging = charging
                }
                DEVICE_CASE -> {
                    casePct = level
                    caseCharging = charging
                }
                DEVICE_SINGLE -> {
                    singlePct = level
                }
            }
            idx += 2
            pairsRead++
        }

        val split = BudsBatterySplit(
            leftPercent = leftPct,
            rightPercent = rightPct,
            casePercent = casePct,
            leftCharging = leftCharging,
            rightCharging = rightCharging,
            caseCharging = caseCharging
        )
        return when {
            split.hasAnyValue() -> BatteryParseResult(split = split, singlePercent = split.summaryPercent())
            singlePct != null -> BatteryParseResult(split = null, singlePercent = singlePct)
            else -> null
        }
    }
}
