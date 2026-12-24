package com.glyph3a.aod

import com.glyph3a.aod.data.AodNotificationItem
import com.glyph3a.aod.data.BluetoothBatteryRepository
import com.glyph3a.aod.data.BluetoothBrand
import com.glyph3a.aod.data.BluetoothDeviceKind
import com.glyph3a.aod.data.ChargePlugType
import com.glyph3a.aod.data.ChargingSpeedClassifier
import com.glyph3a.aod.data.ChargingSpeedTier
import com.glyph3a.aod.data.NothingProductDetector
import com.glyph3a.aod.data.NothingSppBatteryProtocol
import com.glyph3a.aod.data.NotificationFilterEngine
import com.glyph3a.aod.data.NotificationFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySpeedAndFilterTest {

    @Test
    fun `50W Nothing Phone 3a charger classifies as SUPERFAST`() {
        val tier = ChargingSpeedClassifier.classify(
            isCharging = true,
            isFull = false,
            plugType = ChargePlugType.AC,
            liveWatts = 24.0f,
            maxChargingWatts = 50.0f
        )
        assertEquals(ChargingSpeedTier.SUPERFAST, tier)
    }

    @Test
    fun `27W 9V 3A charger classifies as RAPID matching Nothing OS`() {
        val tier = ChargingSpeedClassifier.classify(
            isCharging = true,
            isFull = false,
            plugType = ChargePlugType.AC,
            liveWatts = 24.0f,
            maxChargingWatts = 27.0f
        )
        assertEquals(ChargingSpeedTier.RAPID, tier)
    }

    @Test
    fun `18W PD charger classifies as RAPID`() {
        val tier = ChargingSpeedClassifier.classify(
            isCharging = true,
            isFull = false,
            plugType = ChargePlugType.AC,
            liveWatts = 18.0f,
            maxChargingWatts = 18.0f
        )
        assertEquals(ChargingSpeedTier.RAPID, tier)
    }

    @Test
    fun `10W charger classifies as FAST and 2_5W USB as SLOW`() {
        assertEquals(
            ChargingSpeedTier.FAST,
            ChargingSpeedClassifier.classify(true, false, ChargePlugType.AC, 10.0f, 10.0f)
        )
        assertEquals(
            ChargingSpeedTier.SLOW,
            ChargingSpeedClassifier.classify(true, false, ChargePlugType.USB, 2.5f, 2.5f)
        )
    }

    @Test
    fun `wireless charger classifies as WIRELESS`() {
        val tier = ChargingSpeedClassifier.classify(
            isCharging = true,
            isFull = false,
            plugType = ChargePlugType.WIRELESS,
            liveWatts = 15.0f,
            maxChargingWatts = 15.0f
        )
        assertEquals(ChargingSpeedTier.WIRELESS, tier)
    }

    @Test
    fun `bluetooth headset battery AT events parse accurately`() {
        val iphoneEvent = BluetoothBatteryRepository.parseHeadsetBatteryEvent(
            "+IPHONEACCEV",
            arrayOf(1, 1, 6) // val 6 -> (6+1)*10 = 70%
        )
        assertEquals(70, iphoneEvent)

        val xEvent = BluetoothBatteryRepository.parseHeadsetBatteryEvent(
            "+XEVENT",
            arrayOf("BATTERY", 8, 10)
        )
        assertEquals(80, xEvent)

        assertNull(BluetoothBatteryRepository.parseHeadsetBatteryEvent("+UNKNOWN", arrayOf(1, 2)))
    }

    @Test
    fun `main messages filter keeps WhatsApp and SMS while hiding distractions`() {
        val whatsapp = sampleNotif("com.whatsapp", "WhatsApp", category = "msg", isMessaging = true)
        val whatsappOngoingBackup = sampleNotif("com.whatsapp", "WhatsApp", isOngoing = true)
        val promoApp = sampleNotif("com.amazon.mShop.android.shopping", "Amazon", category = "promo")
        val weatherSilent = sampleNotif("com.nothing.weather", "Weather", isLowImportance = true)
        val customPinned = sampleNotif("com.Slack", "Slack")
        val customUserAllowed = sampleNotif("com.ubercab", "Uber", category = "status")

        assertTrue(
            NotificationFilterEngine.shouldShowOnAod(
                whatsapp,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                emptySet()
            )
        )
        assertFalse(
            NotificationFilterEngine.shouldShowOnAod(
                whatsappOngoingBackup,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                emptySet()
            )
        )
        assertFalse(
            NotificationFilterEngine.shouldShowOnAod(
                promoApp,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                emptySet()
            )
        )
        assertFalse(
            NotificationFilterEngine.shouldShowOnAod(
                weatherSilent,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                emptySet()
            )
        )
        assertTrue(
            NotificationFilterEngine.shouldShowOnAod(
                customPinned,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                emptySet()
            )
        )
        assertTrue(
            NotificationFilterEngine.shouldShowOnAod(
                customUserAllowed,
                NotificationFilterMode.MAIN_MESSAGES_ONLY,
                setOf("com.ubercab")
            )
        )
    }

    @Test
    fun `Nothing and CMF product classifier tags buds watches and cleans Fast Pair prefix`() {
        val cmfBuds = NothingProductDetector.classify(
            name = "SAKSHAM BHUSHAN's CMF Buds Pro 2",
            kind = BluetoothDeviceKind.AUDIO,
            hasNothingSppUuid = true
        )
        assertEquals(BluetoothBrand.CMF, cmfBuds.brand)
        assertTrue(cmfBuds.isTwsBuds)
        assertTrue(cmfBuds.supportsNothingSpp)
        assertEquals("CMF BUDS", cmfBuds.badgeText)
        assertEquals("CMF Buds Pro 2", cmfBuds.displayName)

        val nothingEar = NothingProductDetector.classify(
            name = "Nothing Ear (a)",
            kind = BluetoothDeviceKind.AUDIO,
            hasNothingSppUuid = true
        )
        assertEquals(BluetoothBrand.NOTHING, nothingEar.brand)
        assertTrue(nothingEar.isTwsBuds)
        assertEquals("NOTHING EAR", nothingEar.badgeText)

        val cmfWatch = NothingProductDetector.classify(
            name = "CMF Watch Pro 2",
            kind = BluetoothDeviceKind.WEARABLE,
            hasNothingSppUuid = false
        )
        assertEquals(BluetoothBrand.CMF, cmfWatch.brand)
        assertFalse(cmfWatch.isTwsBuds)
        assertEquals("CMF WATCH", cmfWatch.badgeText)

        val genericBuds = NothingProductDetector.classify(
            name = "OnePlus Nord Buds 3",
            kind = BluetoothDeviceKind.AUDIO,
            hasNothingSppUuid = false
        )
        assertEquals(BluetoothBrand.NONE, genericBuds.brand)
        assertFalse(genericBuds.isTwsBuds)
        assertEquals("AUDIO", genericBuds.badgeText)
    }

    @Test
    fun `Nothing SPP battery packet builder and L R Case response parser match protocol`() {
        val req = NothingSppBatteryProtocol.buildGetBatteryPacket(seq = 0x02)
        val expectedHex = byteArrayOf(
            0x55, 0x60, 0x01, 0x07, 0xC0.toByte(), 0x00, 0x00, 0x02, 0xEC.toByte(), 0xDE.toByte()
        )
        assertEquals(expectedHex.toList(), req.toList())

        // Build simulated response: Left = 80% charging (0x80 | 80 = 0xD0), Right = 75% (0x4B), Case = 90% (0x5A)
        val payload = byteArrayOf(
            0x03,
            0x02, (0x80 or 80).toByte(),
            0x03, 75.toByte(),
            0x04, 90.toByte()
        )
        val body = byteArrayOf(
            0x55, 0x60, 0x01, 0x07, 0xC0.toByte(), payload.size.toByte(), 0x00, 0x02
        ) + payload
        val crc = NothingSppBatteryProtocol.crc16Modbus(body)
        val packet = body + byteArrayOf((crc and 0xFF).toByte(), ((crc ushr 8) and 0xFF).toByte())

        val parsed = NothingSppBatteryProtocol.parseBatteryFromBuffer(byteArrayOf(0x00, 0x11) + packet)
        assertEquals(80, parsed?.split?.leftPercent)
        assertTrue(parsed?.split?.leftCharging == true)
        assertEquals(75, parsed?.split?.rightPercent)
        assertFalse(parsed?.split?.rightCharging == true)
        assertEquals(90, parsed?.split?.casePercent)
        assertEquals(75, parsed?.singlePercent)
    }

    private fun sampleNotif(
        pkg: String,
        app: String,
        category: String? = null,
        isMessaging: Boolean = false,
        isOngoing: Boolean = false,
        isLowImportance: Boolean = false
    ) = AodNotificationItem(
        key = pkg,
        packageName = pkg,
        appName = app,
        title = "Title",
        text = "Body",
        postTime = 1000L,
        category = category,
        isMessagingStyle = isMessaging,
        isOngoing = isOngoing,
        isLowImportance = isLowImportance
    )
}
