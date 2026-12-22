package com.coffeedial.domain

import kotlin.math.round
import kotlinx.serialization.Serializable

/** Optional starting amounts for a new shot. Null means the field has no default. */
@Serializable
data class BrewAmounts(
    val doseGrams: Double? = null,
    val waterMl: Double? = null,
    val milkMl: Double? = null
) {
    fun isEmpty() = doseGrams == null && waterMl == null && milkMl == null

    fun isValid() =
        inRange(doseGrams, 0.1..100.0) &&
            inRange(waterMl, 1.0..1000.0) &&
            inRange(milkMl, 1.0..999.0)
}

data class BrewAmountsDraft(
    val doseGrams: String = "",
    val waterMl: String = "",
    val milkMl: String = ""
) {
    fun errors(): Map<String, String> = buildMap {
        if (doseGrams.isNotBlank() && !doseGrams.isAmountIn(0.1..100.0)) {
            put("doseGrams", "dose")
        }
        if (waterMl.isNotBlank() && !waterMl.isAmountIn(1.0..1000.0)) {
            put("waterMl", "water")
        }
        if (milkMl.isNotBlank() && !milkMl.isAmountIn(1.0..999.0)) {
            put("milkMl", "milk")
        }
    }

    fun toAmounts(): BrewAmounts? {
        if (errors().isNotEmpty()) return null
        return BrewAmounts(
            doseGrams.blankToAmount(),
            waterMl.blankToAmount(),
            milkMl.blankToAmount()
        )
    }
}

fun BrewAmounts.toDraft() = BrewAmountsDraft(
    doseGrams = doseGrams?.formatAmount().orEmpty(),
    waterMl = waterMl?.formatAmount().orEmpty(),
    milkMl = milkMl?.formatAmount().orEmpty()
)

fun ShotDraft.withBrewAmounts(amounts: BrewAmounts): ShotDraft {
    if (!amounts.isValid() || amounts.isEmpty()) return this
    val currentDose = dose.decimal() ?: 18.0
    val currentOutput = output.decimal() ?: 36.0
    val nextDose = amounts.doseGrams
    val nextOutput = if (nextDose != null && currentDose > 0.0) {
        currentOutput * (nextDose / currentDose)
    } else {
        currentOutput
    }
    return copy(
        dose = nextDose?.formatAmount() ?: dose,
        output = if (nextDose != null) nextOutput.formatAmount() else output,
        extraWater = amounts.waterMl?.formatAmount() ?: extraWater,
        milk = amounts.milkMl?.formatAmount() ?: milk
    )
}

private fun inRange(value: Double?, range: ClosedFloatingPointRange<Double>) =
    value == null || (value.isFinite() && value in range)

private fun String.isAmountIn(range: ClosedFloatingPointRange<Double>) =
    decimal()?.let { it.isFinite() && it in range } == true

private fun String.blankToAmount() = takeIf { it.isNotBlank() }?.decimal()

internal fun Double.formatAmount(): String = (round(this * 10) / 10).toString().removeSuffix(".0")
