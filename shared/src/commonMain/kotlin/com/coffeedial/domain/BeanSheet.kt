package com.coffeedial.domain

/** Grams brewed outside the app. Blank means unset; the estimate treats that as zero. */
const val MAX_EXTERNAL_DOSE_GRAMS = 100_000.0

fun String.isValidExternalDose(): Boolean {
    if (isBlank()) return true
    val value = decimal() ?: return false
    return value.isFinite() && value in 0.0..MAX_EXTERNAL_DOSE_GRAMS
}

/** Recipes keep a name snapshot, not the catalog id. */
fun Recipe.matchesBean(bean: Bean): Boolean =
    beanName.trim() == bean.name.trim() && roaster.trim() == bean.roaster.trim()

fun recipesForBean(recipes: List<Recipe>, bean: Bean): List<Recipe> =
    recipes.filter { it.matchesBean(bean) }.sortedBy { it.name }

data class BeanRecord(
    val latest: Shot?,
    val best: Shot?,
    val history: List<Shot>,
    val taste: List<Shot>
)

/** Latest brew, best rating, newest-first history, and oldest-first taste points for one coffee. */
fun beanRecord(shots: List<Shot>, beanId: String): BeanRecord {
    val history = shots.filter { it.bean.id == beanId }.sortedWith(
        compareByDescending<Shot> { it.createdAt }.thenByDescending { it.id }
    )
    val best = history.maxWithOrNull(
        compareBy<Shot> { it.rating }.thenBy { it.createdAt }.thenBy { it.id }
    )
    val taste = history.filter { it.taste?.isEmpty() == false }.sortedWith(
        compareBy<Shot> { it.createdAt }.thenBy { it.id }
    )
    return BeanRecord(history.firstOrNull(), best, history, taste)
}

data class BagBalance(
    val loggedGrams: Double,
    val outsideGrams: Double,
    val usedGrams: Double,
    val bagGrams: Double?,
    val remainingGrams: Double?
)

/** Remaining is bag weight minus logged doses minus coffee brewed outside the app. */
fun bagBalance(bean: Bean, shots: List<Shot>): BagBalance {
    val logged = shots.filter { it.bean.id == bean.id }.sumOf { it.dose }
    val outside = bean.externalDoseGrams ?: 0.0
    val used = logged + outside
    return BagBalance(
        loggedGrams = logged,
        outsideGrams = outside,
        usedGrams = used,
        bagGrams = bean.bagWeightGrams,
        remainingGrams = bean.bagWeightGrams?.minus(used)
    )
}
