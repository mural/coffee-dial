package com.coffeedial.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BeanSheetTest {
    private val bean = Bean(
        id = "b",
        name = "Brasil",
        roaster = "Fuego",
        bagWeightGrams = 250.0
    )

    @Test
    fun highlightsPickLatestAndBestAndKeepTasteInBrewOrder() {
        val other = shot("other", 50, 5).copy(bean = bean.copy(id = "other"))
        val olderHigh = shot("old", 10, 5, taste = TasteProfile(body = 2))
        val newerLow = shot("new", 20, 3, taste = TasteProfile())
        val sour = shot("sour", 15, 4, taste = TasteProfile(impression = TasteImpression.TOO_SOUR))
        val record = beanRecord(listOf(newerLow, other, sour, olderHigh), bean.id)
        assertEquals("new", record.latest?.id)
        assertEquals("old", record.best?.id)
        assertEquals(listOf("new", "sour", "old"), record.history.map { it.id })
        assertEquals(listOf("old", "sour"), record.taste.map { it.id })
        assertNull(beanRecord(listOf(other), bean.id).latest)
    }

    @Test
    fun tiedRatingAndMomentUseTheLaterId() {
        val first = shot("a", 10, 5)
        val second = shot("b", 10, 5)
        assertEquals("b", beanRecord(listOf(first, second), bean.id).best?.id)
        assertEquals("b", beanRecord(listOf(first, second), bean.id).latest?.id)
    }

    @Test
    fun bagRemainingSubtractsLoggedDosesAndOutsideUse() {
        val shots = listOf(shot("a", 1, 4, dose = 18.0), shot("b", 2, 5, dose = 18.5))
        val balance = bagBalance(bean.copy(externalDoseGrams = 20.0), shots)
        assertEquals(36.5, balance.loggedGrams)
        assertEquals(20.0, balance.outsideGrams)
        assertEquals(56.5, balance.usedGrams)
        assertEquals(193.5, balance.remainingGrams)
        val unset = bagBalance(bean, shots)
        assertEquals(0.0, unset.outsideGrams)
        assertEquals(213.5, unset.remainingGrams)
        val openBag = bagBalance(bean.copy(bagWeightGrams = null), shots)
        assertNull(openBag.remainingGrams)
        assertEquals(36.5, openBag.loggedGrams)
        val over = bagBalance(bean.copy(bagWeightGrams = 30.0), shots)
        assertEquals(-6.5, over.remainingGrams)
    }

    @Test
    fun recipesMatchTheCurrentNameAndRoaster() {
        val recipe = Recipe(
            id = "r",
            name = "Corto",
            beanName = " Brasil ",
            roaster = "Fuego",
            dose = 18.0,
            output = 36.0,
            grind = "Medio"
        )
        assertTrue(recipe.matchesBean(bean))
        assertEquals(listOf(recipe), recipesForBean(listOf(recipe), bean))
        assertTrue(recipesForBean(listOf(recipe), bean.copy(roaster = "Otro")).isEmpty())
    }

    @Test
    fun outsideDoseAcceptsZeroAndRejectsBlankAsValidUnset() {
        assertTrue("".isValidExternalDose())
        assertTrue("0".isValidExternalDose())
        assertTrue("18,5".isValidExternalDose())
        assertFalse("-1".isValidExternalDose())
        assertFalse("100001".isValidExternalDose())
        assertFalse("no".isValidExternalDose())
        val draft = BeanDraft(name = "Brasil", externalDoseGrams = "-2")
        assertTrue("externalDoseGrams" in draft.errors())
        val zero = BeanDraft(name = "Brasil", externalDoseGrams = "0")
        assertFalse("externalDoseGrams" in zero.errors())
    }

    private fun shot(
        id: String,
        at: Long,
        rating: Int,
        dose: Double = 18.0,
        taste: TasteProfile? = null
    ) = Shot(
        id = id,
        bean = bean,
        createdAt = at,
        dose = dose,
        output = 36.0,
        seconds = 28.0,
        grind = "12",
        temperature = null,
        milk = null,
        machine = null,
        notes = "",
        rating = rating,
        taste = taste
    )
}
