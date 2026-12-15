package com.coffeedial.domain

val grindLevels =
    listOf("Muy fino", "Fino", "Medio fino", "Medio", "Medio grueso", "Grueso", "Muy grueso")

/** Fine, Medium and Coarse. A grinder without its own system uses these. */
val basicGrindLevels = listOf("Fino", "Medio", "Grueso")

/** A notation helper, not a conversion between grinders or grind sizes. */
data class ProGrindSetting(val rotations: Int, val dial: Int, val clicks: Int) {
    fun notation(): String = "$rotations.$dial.$clicks"

    companion object {
        fun parse(value: String): ProGrindSetting? {
            val parts = value.trim().split('.')
            if (parts.size != 3 ||
                parts.any { it.isEmpty() || it.any { c -> c !in '0'..'9' } }
            ) {
                return null
            }
            val numbers = parts.map { it.toIntOrNull() ?: return null }
            if (numbers.any { it !in 0..9999 }) return null
            return ProGrindSetting(numbers[0], numbers[1], numbers[2])
        }
    }
}

/** Explicit prefixes keep the adjustment portable in the existing text field. */
enum class GrindAdjustmentMode(val prefix: String) {
    TURNS(""),
    CLICKS("Clicks: "),
    STEPLESS("Stepless: "),
    MACRO_MICRO("Macro/micro: "),
    FREE("");

    fun value(grind: String): String = if (prefix.isNotEmpty() && grind.startsWith(prefix)) {
        grind.removePrefix(prefix)
    } else {
        ""
    }

    fun notation(value: String): String = if (value.isBlank()) "" else prefix + value

    companion object {
        fun detect(grind: String): GrindAdjustmentMode = entries.firstOrNull {
            it.prefix.isNotEmpty() && grind.startsWith(it.prefix)
        } ?: if (ProGrindSetting.parse(grind) != null) TURNS else FREE
    }
}

/** Shown when the grinder has no adjustment system of its own. */
const val BASIC_GRIND_SYSTEM = "BASIC"

/**
 * One system is always active. A value that already names a system wins.
 * A bare number follows the grinder profile. Anything else is Basic.
 */
fun activeGrindSystemName(grind: String, profileMode: String?): String {
    val trimmed = grind.trim()
    val detected = GrindAdjustmentMode.detect(trimmed)
    if (detected != GrindAdjustmentMode.FREE) return detected.name
    val profile = GrindAdjustmentMode.entries.find { it.name == profileMode }
        ?.takeUnless { it == GrindAdjustmentMode.FREE }
    if (profile != null && (trimmed.isEmpty() || matchesSystem(profile, trimmed))) {
        return profile.name
    }
    return BASIC_GRIND_SYSTEM
}

/** Latest detailed setting for this grinder, or Medium when the system is Basic. */
fun startingGrind(grinder: Grinder?, beanId: String?, shots: List<Shot>): String {
    val profile = GrindAdjustmentMode.entries.find { it.name == grinder?.adjustmentMode }
        ?.takeUnless { it == GrindAdjustmentMode.FREE }
    if (grinder == null || profile == null) return "Medio"
    val matching = shots.filter { shot ->
        shot.grinderId == grinder.id && shot.grind.isNotBlank() &&
            matchesSystem(profile, shot.grind)
    }
    val forBean = if (beanId == null) {
        matching
    } else {
        matching.filter { it.bean.id == beanId }.ifEmpty { matching }
    }
    val chosen = forBean.maxWithOrNull(compareBy<Shot> { it.createdAt }.thenBy { it.id })
        ?: return ""
    val raw = profile.value(chosen.grind).ifBlank { chosen.grind.trim() }
    return profile.notation(raw)
}

private fun matchesSystem(mode: GrindAdjustmentMode, grind: String): Boolean {
    if (GrindAdjustmentMode.detect(grind) == mode) return true
    if (mode == GrindAdjustmentMode.TURNS || mode == GrindAdjustmentMode.FREE) return false
    val trimmed = grind.trim()
    return trimmed.none { it.isLetter() } && trimmed.any { it.isDigit() }
}
