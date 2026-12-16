package com.coffeedial.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class HistoryAnalysisTest {
    @Test fun emptyHistoryHasNoInventedAverages() {
        val summary = analyzeHistory(emptyList())
        assertEquals(0, summary.count)
        assertNull(summary.averageRating)
        assertNull(summary.averageRatio)
        assertNull(summary.averageFlow)
        assertNull(summary.sweetSpot)
        assertEquals(0.0, summary.totalDose)
        assertEquals(0, summary.ratings.values.sum())
        assertEquals(0, summary.shotsLast7Days)
        assertEquals(0, summary.currentStreakDays)
    }

    @Test fun averagesAndCoffeeGroupsUseAllRecords() {
        val a = Shot(
            "a", Bean("b1", "Brasil", "Tostador"), 1, 18.0, 36.0, 28.0,
            "12", null, null, null, "", 5, style = "Espresso"
        )
        val b = a.copy(
            id = "b",
            bean = a.bean.copy(id = "other-device-id"),
            dose = 20.0,
            output = 60.0,
            seconds = 32.0,
            rating = 3,
            style = "Latte"
        )
        val summary = analyzeHistory(listOf(a, b))
        assertEquals(4.0, summary.averageRating)
        assertEquals(19.0, summary.averageDose)
        assertEquals(48.0, summary.averageOutput)
        assertEquals(30.0, summary.averageSeconds)
        assertEquals(2.5, summary.averageRatio)
        assertEquals(38.0, summary.totalDose)
        assertEquals(2, summary.coffees.single().count)
        assertEquals(4.0, summary.coffees.single().averageRating)
        assertEquals(38.0, summary.coffees.single().totalGrams)
        assertEquals(1, summary.ratings[5])
        assertEquals(1, summary.ratings[3])
        assertEquals(18.0, summary.sweetSpot?.averageDose)
        assertEquals(2, summary.styles.size)
    }

    @Test fun dailyActivityStreakAndRecentRatingsUseChronologicalWindow() {
        val now = Instant.parse("2026-12-15T18:00:00Z").toEpochMilliseconds()
        val day0 = Instant.parse("2026-12-15T10:00:00Z").toEpochMilliseconds()
        val day1 = Instant.parse("2026-12-14T10:00:00Z").toEpochMilliseconds()
        val day2 = Instant.parse("2026-12-13T10:00:00Z").toEpochMilliseconds()
        val old = Instant.parse("2026-12-01T10:00:00Z").toEpochMilliseconds()

        val base = Shot(
            "s",
            Bean("b1", "Huila", "Local"),
            day0,
            18.0,
            36.0,
            30.0,
            "12",
            null,
            null,
            null,
            "",
            4
        )
        val summary = analyzeHistory(
            shots = listOf(
                base.copy(id = "1", createdAt = day0, rating = 5),
                base.copy(id = "2", createdAt = day0 + 3600_000, rating = 4),
                base.copy(id = "3", createdAt = day1, rating = 5),
                base.copy(id = "4", createdAt = day2, rating = 3),
                base.copy(id = "5", createdAt = old, rating = 2)
            ),
            nowMillis = now,
            zone = TimeZone.UTC
        )

        assertEquals(14, summary.dailyActivity.size)
        assertEquals(2, summary.dailyActivity.last().count)
        assertEquals(4, summary.shotsLast7Days)
        assertEquals(3, summary.currentStreakDays)
        assertEquals(listOf(2, 3, 5, 4, 5), summary.recentRatings.map { it.rating })
    }
}
