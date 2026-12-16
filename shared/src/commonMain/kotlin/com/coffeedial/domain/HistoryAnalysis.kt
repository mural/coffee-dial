package com.coffeedial.domain

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

data class CoffeeUsage(
    val name: String,
    val roaster: String,
    val count: Int,
    val averageRating: Double = 0.0,
    val totalGrams: Double = 0.0
)

data class StyleUsage(val style: String, val count: Int)

data class DailyActivity(val date: LocalDate, val count: Int)

data class RatingPoint(
    val createdAt: Long,
    val rating: Int,
    val ratio: Double,
    val seconds: Double
)

data class SweetSpotSummary(
    val count: Int,
    val averageDose: Double,
    val averageOutput: Double,
    val averageSeconds: Double,
    val averageRatio: Double
)

data class HistoryAnalysis(
    val count: Int,
    val averageRating: Double?,
    val averageDose: Double?,
    val averageOutput: Double?,
    val averageSeconds: Double?,
    val averageRatio: Double?,
    val totalDose: Double,
    val ratings: Map<Int, Int>,
    val coffees: List<CoffeeUsage>,
    val averageFlow: Double? = null,
    val sweetSpot: SweetSpotSummary? = null,
    val recentRatings: List<RatingPoint> = emptyList(),
    val dailyActivity: List<DailyActivity> = emptyList(),
    val shotsLast7Days: Int = 0,
    val currentStreakDays: Int = 0,
    val styles: List<StyleUsage> = emptyList()
)

fun analyzeHistory(
    shots: List<Shot>,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    zone: TimeZone = TimeZone.currentSystemDefault()
): HistoryAnalysis {
    fun average(list: List<Shot> = shots, value: (Shot) -> Double): Double? =
        if (list.isEmpty()) null else list.map(value).average()

    val highRated = shots.filter { it.rating >= 4 }
    val sweetSpot = if (highRated.isEmpty()) {
        null
    } else {
        SweetSpotSummary(
            count = highRated.size,
            averageDose = highRated.map { it.dose }.average(),
            averageOutput = highRated.map { it.output }.average(),
            averageSeconds = highRated.map { it.seconds }.average(),
            averageRatio = highRated.map { it.ratio }.average()
        )
    }

    val chronological = shots.sortedBy { it.createdAt }
    val recentRatings = chronological.takeLast(12).map {
        RatingPoint(
            createdAt = it.createdAt,
            rating = it.rating,
            ratio = it.ratio,
            seconds = it.seconds
        )
    }

    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
    val countsByDate = shots.groupingBy {
        Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(zone).date
    }.eachCount()

    val dailyActivity = (13 downTo 0).map { daysAgo ->
        val date = today.minus(daysAgo, DateTimeUnit.DAY)
        DailyActivity(date = date, count = countsByDate[date] ?: 0)
    }

    val shotsLast7Days = (0..6).sumOf { daysAgo ->
        countsByDate[today.minus(daysAgo, DateTimeUnit.DAY)] ?: 0
    }

    var streak = 0
    var cursor = if ((countsByDate[today] ?: 0) > 0) {
        today
    } else {
        today.minus(1, DateTimeUnit.DAY)
    }
    while ((countsByDate[cursor] ?: 0) > 0) {
        streak++
        cursor = cursor.minus(1, DateTimeUnit.DAY)
    }

    val coffees = shots.groupBy { it.bean.name to it.bean.roaster }.map { (bean, group) ->
        CoffeeUsage(
            name = bean.first,
            roaster = bean.second,
            count = group.size,
            averageRating = group.map { it.rating.toDouble() }.average(),
            totalGrams = group.sumOf { it.dose }
        )
    }.sortedWith(
        compareByDescending<CoffeeUsage> { it.count }
            .thenByDescending { it.averageRating }
            .thenBy { it.name }
            .thenBy { it.roaster }
    )

    val styles = shots.mapNotNull { it.style?.trim()?.takeIf(String::isNotEmpty) }
        .groupingBy { it }
        .eachCount()
        .map { (style, count) -> StyleUsage(style, count) }
        .sortedWith(compareByDescending<StyleUsage> { it.count }.thenBy { it.style })

    val validFlowShots = shots.filter { it.seconds > 0.0 }
    val averageFlow = average(validFlowShots) { it.output / it.seconds }

    return HistoryAnalysis(
        count = shots.size,
        averageRating = average { it.rating.toDouble() },
        averageDose = average { it.dose },
        averageOutput = average { it.output },
        averageSeconds = average { it.seconds },
        averageRatio = average { it.ratio },
        totalDose = shots.sumOf { it.dose },
        ratings = (1..5).associateWith { rating -> shots.count { it.rating == rating } },
        coffees = coffees,
        averageFlow = averageFlow,
        sweetSpot = sweetSpot,
        recentRatings = recentRatings,
        dailyActivity = dailyActivity,
        shotsLast7Days = shotsLast7Days,
        currentStreakDays = streak,
        styles = styles
    )
}
