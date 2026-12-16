package com.coffeedial.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.DailyActivity
import com.coffeedial.domain.RatingPoint
import com.coffeedial.domain.Shot
import com.coffeedial.domain.analyzeHistory
import com.coffeedial.ui.CoffeeCard as Card
import kotlin.math.roundToInt
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
internal fun AnalysisScreen(shots: List<Shot>) {
    val strings = LocalStrings.current
    val data = remember(shots) { analyzeHistory(shots) }
    LazyColumn(
        contentPadding = PaddingValues(bottom = LocalNavigationSpace.current + 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(strings.navAnalysis, style = MaterialTheme.typography.headlineSmall)
            Text(
                strings.shotCount(data.count),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (data.count == 0) {
            item {
                Text(strings.homeNoShotsYet)
            }
        } else {
            item {
                AnalysisCard(strings.coffeeInNumbers) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiTile(
                            label = strings.averageRating,
                            value = "${data.averageRating?.pretty() ?: "-"} / 5",
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            label = strings.totalCoffeeUsed,
                            value = "${data.totalDose.pretty()} g",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiTile(
                            label = strings.averageRatio,
                            value = "1:${data.averageRatio?.pretty() ?: "-"}",
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            label = strings.averageFlow,
                            value = "${data.averageFlow?.pretty() ?: "-"} g/s",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Metric(strings.differentCoffees, "${data.coffees.size}")
                    Metric(
                        strings.averageRecipe,
                        "${data.averageDose?.pretty() ?: "-"} g → " +
                            "${data.averageOutput?.pretty() ?: "-"} g · " +
                            "${data.averageSeconds?.pretty() ?: "-"} s"
                    )
                }
            }

            item {
                AnalysisCard(strings.activityLast14Days) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiTile(
                            label = strings.shotsThisWeek,
                            value = "${data.shotsLast7Days}",
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            label = strings.streakLabel,
                            value = strings.daysCount(data.currentStreakDays),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DailyActivityChart(data.dailyActivity)
                    if (data.dailyActivity.size >= 2) {
                        val first = data.dailyActivity.first().date
                        val last = data.dailyActivity.last().date
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${first.day}/${first.month.ordinal + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${last.day}/${last.month.ordinal + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (data.recentRatings.size >= 2) {
                item {
                    AnalysisCard(strings.ratingTrendTitle) {
                        Text(
                            strings.ratingTrendSubtitle(data.recentRatings.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        RatingTrendChart(data.recentRatings)
                    }
                }
            }

            item {
                AnalysisCard(strings.sweetSpotTitle) {
                    val sweet = data.sweetSpot
                    if (sweet == null) {
                        Text(
                            strings.sweetSpotEmpty,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            strings.shotCount(sweet.count),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiTile(
                                label = strings.dose,
                                value = "${sweet.averageDose.pretty()} g",
                                modifier = Modifier.weight(1f)
                            )
                            KpiTile(
                                label = strings.yield,
                                value = "${sweet.averageOutput.pretty()} g",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiTile(
                                label = strings.time,
                                value = "${sweet.averageSeconds.pretty()} s",
                                modifier = Modifier.weight(1f)
                            )
                            KpiTile(
                                label = strings.averageRatio,
                                value = "1:${sweet.averageRatio.pretty()}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                AnalysisCard(strings.shotBreakdownTitle) {
                    (5 downTo 1).forEach { score ->
                        val count = data.ratings.getValue(score)
                        val fraction = count.toFloat() / data.count
                        val pct = (fraction * 100f).roundToInt()
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoffeeRating(score)
                            Text(
                                "${strings.shotCount(count)} · $pct%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ProportionBar(fraction = fraction)
                    }
                }
            }

            if (data.styles.isNotEmpty()) {
                item {
                    AnalysisCard(strings.stylesBreakdownTitle) {
                        val maxStyle = data.styles.maxOf { it.count }.coerceAtLeast(1)
                        data.styles.take(5).forEach { item ->
                            val pct = ((item.count.toFloat() / data.count) * 100f).roundToInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    strings.knownDrinkName(item.style),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "${strings.shotCount(item.count)} · $pct%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ProportionBar(fraction = item.count.toFloat() / maxStyle)
                        }
                    }
                }
            }

            item {
                AnalysisCard(strings.topCoffees) {
                    val maxCoffee = data.coffees.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
                    data.coffees.take(5).forEach { coffee ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        coffee.name,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (coffee.roaster.isNotBlank()) {
                                        Text(
                                            coffee.roaster,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    "${strings.shotCount(coffee.count)} · " +
                                        "${coffee.averageRating.pretty()}★ · " +
                                        "${coffee.totalGrams.pretty()} g",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ProportionBar(fraction = coffee.count.toFloat() / maxCoffee)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DailyActivityChart(days: List<DailyActivity>, modifier: Modifier = Modifier) {
    val activeColor = MaterialTheme.colorScheme.primary
    val todayColor = MaterialTheme.colorScheme.tertiary
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val maxCount = (days.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

    Canvas(modifier = modifier.fillMaxWidth().height(92.dp)) {
        if (days.isEmpty()) return@Canvas
        val slotWidth = size.width / days.size
        val barWidth = (slotWidth * 0.62f).coerceAtLeast(4f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        days.forEachIndexed { index, day ->
            val x = index * slotWidth + (slotWidth - barWidth) / 2f
            val isToday = index == days.lastIndex
            if (day.count == 0) {
                val minHeight = 4.dp.toPx()
                drawRoundRect(
                    color = emptyColor,
                    topLeft = Offset(x, size.height - minHeight),
                    size = Size(barWidth, minHeight),
                    cornerRadius = radius
                )
            } else {
                val barHeight = ((day.count.toFloat() / maxCount) * (size.height - 6.dp.toPx()))
                    .coerceAtLeast(8.dp.toPx())
                drawRoundRect(
                    color = if (isToday) todayColor else activeColor,
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius
                )
            }
        }
    }
}

@Composable
private fun RatingTrendChart(points: List<RatingPoint>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val guideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val highColor = MaterialTheme.colorScheme.tertiary
    val lowColor = MaterialTheme.colorScheme.error

    Canvas(modifier = modifier.fillMaxWidth().height(112.dp)) {
        if (points.size < 2) return@Canvas
        val padX = 8.dp.toPx()
        val padY = 10.dp.toPx()
        val chartW = (size.width - padX * 2).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2).coerceAtLeast(1f)

        (1..5).forEach { level ->
            val y = padY + chartH * (1f - (level - 1) / 4f)
            drawLine(
                color = guideColor,
                start = Offset(padX, y),
                end = Offset(size.width - padX, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        val coords = points.mapIndexed { index, point ->
            val x = padX + chartW * (index.toFloat() / (points.size - 1))
            val normY = ((point.rating.coerceIn(1, 5) - 1) / 4f)
            val y = padY + chartH * (1f - normY)
            Offset(x, y) to point.rating
        }

        val linePath = Path().apply {
            coords.forEachIndexed { idx, (pos, _) ->
                if (idx == 0) moveTo(pos.x, pos.y) else lineTo(pos.x, pos.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().first.x, padY + chartH)
            lineTo(coords.first().first.x, padY + chartH)
            close()
        }

        drawPath(path = fillPath, color = fillColor)
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        coords.forEach { (pos, rating) ->
            val dotColor = when {
                rating >= 4 -> highColor
                rating <= 2 -> lowColor
                else -> lineColor
            }
            drawCircle(color = dotColor, radius = 4.5.dp.toPx(), center = pos)
        }
    }
}

@Composable
private fun ProportionBar(fraction: Float, modifier: Modifier = Modifier) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val barColor = MaterialTheme.colorScheme.primary
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, size = size, cornerRadius = r)
        if (clamped > 0f) {
            val fillW = (size.width * clamped).coerceAtLeast(size.height)
            drawRoundRect(
                color = barColor,
                size = Size(fillW, size.height),
                cornerRadius = r
            )
        }
    }
}

@Composable
private fun AnalysisCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Preview(showBackground = true)
@Composable
private fun AnalysisPreview() {
    MaterialTheme(colorScheme = coffeeLightColorScheme()) {
        AnalysisScreen(listOf(mockShot, mockShot.copy(id = "2", rating = 5, style = "Espresso")))
    }
}
