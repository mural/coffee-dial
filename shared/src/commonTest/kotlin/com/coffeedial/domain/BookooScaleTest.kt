package com.coffeedial.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookooScaleTest {
    @Test
    fun commandsUseThePublishedXorChecksum() {
        assertEquals(
            byteArrayOf(0x03, 0x0A, 0x01, 0, 0, 0x08).asList(),
            bookooCommand(BookooScale.TARE).asList()
        )
        assertEquals(
            byteArrayOf(0x03, 0x0A, 0x04, 0, 0, 0x0D).asList(),
            bookooCommand(BookooScale.START_TIMER).asList()
        )
        assertEquals(
            byteArrayOf(0x03, 0x0A, 0x05, 0, 0, 0x0C).asList(),
            bookooCommand(BookooScale.STOP_TIMER).asList()
        )
        assertEquals(
            byteArrayOf(0x03, 0x0A, 0x06, 0, 0, 0x0F).asList(),
            bookooCommand(BookooScale.RESET_TIMER).asList()
        )
    }

    @Test
    fun weightPacketDecodesTimeGramsFlowAndBattery() {
        val packet = bookooPacket(
            0x03, 0x0B,
            0x00, 0x1D, 0x4C,
            0x01,
            '+'.code,
            0x00, 0x07, 0x21,
            '+'.code,
            0x00, 0x7D,
            80,
            0x00, 0x00,
            0x00,
            0x00,
            0x00
        )
        val weight = packet.decodeBookooWeight()
        assertEquals(7500L, weight?.elapsedMillis)
        assertEquals(18.25, weight?.grams)
        assertEquals(1.25, weight?.flowGramsPerSecond)
        assertEquals(80, weight?.batteryPercent)
        assertEquals("1.2", weight?.flowText())
    }

    @Test
    fun minusSignMakesTheWeightNegativeAndABadChecksumIsIgnored() {
        val negative = bookooPacket(
            0x03, 0x0B,
            0, 0, 0,
            0x01,
            '-'.code,
            0, 0, 100,
            '+'.code,
            0, 0,
            40,
            0, 0, 0, 0, 0
        )
        assertEquals(-1.0, negative.decodeBookooWeight()?.grams)
        val broken = negative.copyOf()
        broken[19] = (broken[19].toInt() xor 0xFF).toByte()
        assertNull(broken.decodeBookooWeight())
        assertNull(byteArrayOf(0x03, 0x0F).decodeBookooWeight())
        assertNull(ByteArray(20).decodeBookooWeight())
    }

    @Test
    fun namesAndUuidsMatchMiniAndUltra() {
        assertTrue("BOOKOO_SC U 1A2B".isBookooScaleName())
        assertTrue("bookoo_sc mini".isBookooScaleName())
        assertFalse("Acaia Lunar".isBookooScaleName())
        assertFalse(null.isBookooScaleName())
        assertTrue(bleUuidMatches("0000FF11-0000-1000-8000-00805F9B34FB", BookooScale.WEIGHT))
        assertTrue(bleUuidMatches("FF11", BookooScale.WEIGHT))
        assertTrue(bleUuidMatches(BookooScale.SERVICE, "0FFE"))
        assertFalse(bleUuidMatches("FF12", BookooScale.WEIGHT))
    }

    @Test
    fun fieldTextStaysInsideTheShotLimits() {
        assertEquals("18.2", doseFromScale(18.16))
        assertEquals("100", doseFromScale(100.0))
        assertNull(doseFromScale(0.0))
        assertNull(doseFromScale(-1.0))
        assertNull(doseFromScale(100.06))
        assertEquals("250.5", yieldFromScale(250.46))
        assertNull(yieldFromScale(1000.06))
        assertEquals("-1.2", formatScaleGrams(-1.16))
    }

    @Test
    fun scaleClockIsAdoptedWhileItRunsAndWhenItResets() {
        assertFalse(adoptScaleMillis(null, 0))
        assertFalse(adoptScaleMillis(0, 0))
        assertTrue(adoptScaleMillis(0, 1500))
        assertTrue(adoptScaleMillis(1500, 0))
        assertFalse(scaleDrivesClock(phoneOwnsClock = true, previous = 0, current = 1500))
        assertTrue(scaleDrivesClock(phoneOwnsClock = false, previous = 0, current = 1500))
        assertTrue(scaleDrivesClock(phoneOwnsClock = false, previous = 1500, current = 0))
    }

    @Test
    fun typedTimeWinsOnlyInsideTheShotRange() {
        assertEquals(ManualTime.Empty, manualShotTime(""))
        assertEquals(ManualTime.Empty, manualShotTime("  "))
        assertEquals(ManualTime.Ready, manualShotTime("28,5"))
        assertEquals(ManualTime.Ready, manualShotTime("0.1"))
        assertEquals(ManualTime.Ready, manualShotTime("600"))
        assertEquals(ManualTime.Invalid, manualShotTime("0"))
        assertEquals(ManualTime.Invalid, manualShotTime("600.1"))
        assertEquals(ManualTime.Invalid, manualShotTime("abc"))
    }

    private fun bookooPacket(vararg body: Int): ByteArray {
        val bytes = body.map { it.toByte() }.toByteArray()
        val sum = bytes.fold(0) { acc, byte -> acc xor (byte.toInt() and 0xFF) }
        return bytes + sum.toByte()
    }
}
