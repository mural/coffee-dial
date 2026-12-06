package com.coffeedial.domain

import kotlin.math.abs
import kotlin.math.round

/** Bookoo Themis Mini and Ultra notify weight on this service. The session is not stored. */
object BookooScale {
    const val SERVICE = "00000ffe-0000-1000-8000-00805f9b34fb"
    const val WEIGHT = "0000ff11-0000-1000-8000-00805f9b34fb"
    const val COMMAND = "0000ff12-0000-1000-8000-00805f9b34fb"
    const val NAME_PREFIX = "BOOKOO_SC"
    const val TARE = 0x01
    const val START_TIMER = 0x04
    const val STOP_TIMER = 0x05
    const val RESET_TIMER = 0x06
}

data class BookooWeight(
    val elapsedMillis: Long,
    val grams: Double,
    val flowGramsPerSecond: Double,
    val batteryPercent: Int
)

fun String?.isBookooScaleName(): Boolean =
    this?.trim()?.startsWith(BookooScale.NAME_PREFIX, ignoreCase = true) == true

fun bookooCommand(operation: Int): ByteArray {
    val body = byteArrayOf(0x03, 0x0A, operation.toByte(), 0, 0)
    return body + body.bookooChecksum().toByte()
}

/**
 * A 20-byte weight notification. The sign byte is ASCII '-' when the value is negative.
 * Other packet types and a bad checksum are ignored.
 */
fun ByteArray.decodeBookooWeight(): BookooWeight? {
    if (size != 20 || this[0] != 0x03.toByte() || this[1] != 0x0B.toByte()) return null
    if (copyOf(19).bookooChecksum() != (this[19].toInt() and 0xFF)) return null
    return BookooWeight(
        elapsedMillis = u24(2),
        grams = signedHundredths(this[6], u24(7)),
        flowGramsPerSecond = signedHundredths(this[10], u16(11)),
        batteryPercent = this[13].toInt() and 0xFF
    )
}

/** Replace the local clock when the scale timer is running, or when it just reset to zero. */
fun adoptScaleMillis(previous: Long?, current: Long): Boolean =
    current > 0L || (previous != null && previous > 0L && current == 0L)

/** The phone clock wins once the person starts, pauses, or resets it. */
fun scaleDrivesClock(phoneOwnsClock: Boolean, previous: Long?, current: Long): Boolean =
    !phoneOwnsClock && adoptScaleMillis(previous, current)

enum class ManualTime { Empty, Invalid, Ready }

/** A typed shot time. Blank leaves the stopwatch in charge. Anything else must be 0.1–600 s. */
fun manualShotTime(typed: String): ManualTime {
    if (typed.isBlank()) return ManualTime.Empty
    val value = typed.decimal()
    return if (value != null && value.isFinite() && value in 0.1..600.0) {
        ManualTime.Ready
    } else {
        ManualTime.Invalid
    }
}

fun doseFromScale(grams: Double): String? = gramsForField(grams, 100.0)

fun yieldFromScale(grams: Double): String? = gramsForField(grams, 1000.0)

fun formatScaleGrams(grams: Double): String {
    if (!grams.isFinite()) return ""
    val tenths = round(abs(grams) * 10.0) / 10.0
    val body = tenths.toString().removeSuffix(".0")
    return if (grams < 0 && tenths != 0.0) "-$body" else body
}

fun BookooWeight.flowText(): String? {
    if (!flowGramsPerSecond.isFinite() || abs(flowGramsPerSecond) >= 50.0) return null
    return formatScaleGrams(flowGramsPerSecond)
}

fun bleUuidMatches(actual: String, expected: String): Boolean {
    val left = actual.replace("-", "").lowercase()
    val right = expected.replace("-", "").lowercase()
    if (left == right) return true
    val short = when {
        right.length == 4 -> right
        right.length == 32 && right.startsWith("0000") && right.endsWith("00805f9b34fb") ->
            right.substring(4, 8)
        else -> return false
    }
    return left == short || (left.length == 32 && left.substring(4, 8) == short)
}

private fun gramsForField(grams: Double, max: Double): String? {
    if (!grams.isFinite() || grams < 0) return null
    val tenths = round(grams * 10.0) / 10.0
    if (tenths !in 0.1..max) return null
    return tenths.toString().removeSuffix(".0")
}

private fun ByteArray.bookooChecksum(): Int =
    fold(0) { acc, byte -> acc xor (byte.toInt() and 0xFF) }

private fun ByteArray.u24(at: Int): Long =
    ((this[at].toInt() and 0xFF).toLong() shl 16) or
        ((this[at + 1].toInt() and 0xFF).toLong() shl 8) or
        (this[at + 2].toInt() and 0xFF).toLong()

private fun ByteArray.u16(at: Int): Long =
    ((this[at].toInt() and 0xFF).toLong() shl 8) or (this[at + 1].toInt() and 0xFF).toLong()

private fun signedHundredths(sign: Byte, magnitude: Long): Double {
    val value = magnitude / 100.0
    return if ((sign.toInt() and 0xFF) == '-'.code) -value else value
}
