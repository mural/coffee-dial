package com.coffeedial.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.coffeedial.domain.Cup
import com.coffeedial.domain.MilkFoam
import com.coffeedial.domain.ShotDraft
import com.coffeedial.domain.decimal
import com.coffeedial.ui.components.CoffeeLook
import com.coffeedial.ui.components.coffeeLookDark

@Composable
internal fun ShotFormOverview(
    draft: ShotDraft,
    cups: List<Cup>,
    simpleMode: Boolean,
    saving: Boolean,
    errors: Map<String, String>,
    onSimpleModeChange: (Boolean) -> Unit,
    onOpenBean: () -> Unit,
    onOpenMeasures: () -> Unit,
    onOpenGrind: () -> Unit,
    onOpenEquipment: () -> Unit,
    onOpenDrink: () -> Unit,
    onOpenTaste: () -> Unit,
    onOpenTimer: (() -> Unit)?,
    onRatingChange: (Int) -> Unit
) {
    val strings = LocalStrings.current
    val dark = coffeeLookDark()
    val ink = if (dark) MaterialTheme.colorScheme.onSurface else CoffeeLook.ink
    val muted = if (dark) CoffeeLook.latte else CoffeeLook.muted
    val dose = draft.dose.decimal()
    val output = draft.output.decimal()
    val ratioValue = if (dose != null && dose > 0.0 && output != null) {
        output / dose
    } else {
        null
    }
    val ratio = ratioValue?.pretty() ?: "-"
    val extractionLabel = ratioValue?.let { extractionStyle(it, strings) }
    val selectedCup = cups.firstOrNull { it.name == draft.cup }
    val waterMl = draft.extraWater.decimal()?.let { "${it.pretty()} ml" } ?: "0 ml"
    val milkMl = draft.milk.decimal()?.let { "${it.pretty()} ml" } ?: "0 ml"
    val foamLabel = draft.milkFoam?.label(strings) ?: strings.notRecorded
    val drinkTitle = draft.style.takeIf { it.isNotBlank() }?.let(strings::knownDrinkName)
        ?: strings.yourDrink
    val grindValue = buildString {
        append(strings.grindLevelLabel(draft.grind).ifBlank { strings.notRecorded })
        if (!simpleMode && draft.grinder.isNotBlank()) {
            append(" · ")
            append(draft.grinder)
        }
        append("   ›")
    }
    val tasteValue = draft.taste?.impression?.label(strings) ?: strings.notRecorded
    val tasteNumbers = draft.taste?.takeUnless { it.isEmpty() }?.let { taste ->
        listOfNotNull(
            taste.body?.let { "${strings.body} $it" },
            taste.acidity?.let { "${strings.acidity} $it" },
            taste.bitterness?.let { "${strings.bitterness} $it" }
        ).joinToString(" · ")
    }
    val tagsValue = draft.tags.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "#$it" }
        ?: strings.notRecorded

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShotModeToggle(
                simpleMode = simpleMode,
                enabled = !saving,
                onSelect = onSimpleModeChange
            )
        }
        if (simpleMode) {
            Text(
                strings.shotModeSimpleHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OverviewRow(
            label = strings.beanSection,
            value = draft.beanName.ifBlank { strings.notRecorded },
            enabled = !saving,
            onClick = onOpenBean
        )
        errors["beanName"]?.let { OverviewError(it) }
        HorizontalDivider(color = if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MeasureCard(
                label = strings.dose,
                value = "${dose?.pretty() ?: draft.dose} g",
                enabled = !saving,
                onClick = onOpenMeasures,
                modifier = Modifier.weight(1f)
            )
            MeasureCard(
                label = strings.yield,
                value = "${output?.pretty() ?: draft.output} g",
                enabled = !saving,
                onClick = onOpenMeasures,
                modifier = Modifier.weight(1f)
            )
            MeasureCard(
                label = strings.time,
                value = "${draft.seconds.decimal()?.pretty() ?: draft.seconds} s",
                enabled = !saving,
                onClick = onOpenMeasures,
                modifier = Modifier.weight(1f)
            )
        }
        errors["dose"]?.let { OverviewError(it) }
        errors["output"]?.let { OverviewError(it) }
        errors["seconds"]?.let { OverviewError(it) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (extractionLabel != null) {
                    "Ratio 1:$ratio · $extractionLabel"
                } else {
                    "Ratio 1:$ratio"
                },
                color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            val firstDrop = draft.firstDrop.takeIf { it.isNotBlank() }?.let {
                "${strings.firstDrop} ${it.replace('.', ',')} s"
            } ?: if (!simpleMode) {
                "${strings.firstDrop} ${strings.notRecorded.lowercase()}"
            } else {
                null
            }
            firstDrop?.let {
                Text(
                    it,
                    color = muted,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(enabled = !saving, onClick = onOpenMeasures)
                )
            }
        }

        OverviewRow(
            label = strings.grind,
            value = grindValue,
            enabled = !saving,
            onClick = onOpenGrind
        )
        errors["grind"]?.let { OverviewError(it) }

        if (!simpleMode) {
            OverviewRow(
                label = strings.machine,
                value = draft.machine.ifBlank { strings.notRecorded },
                enabled = !saving,
                onClick = onOpenEquipment
            )
            OverviewRow(
                label = strings.grinder,
                value = draft.grinder.ifBlank { strings.notRecorded },
                enabled = !saving,
                onClick = onOpenEquipment
            )
            OverviewRow(
                label = strings.cup,
                value = selectedCup?.let { cup ->
                    cup.capacity?.let { "${cup.name} · ${it.pretty()} ml" } ?: cup.name
                } ?: draft.cup.ifBlank { strings.notRecorded },
                enabled = !saving,
                onClick = onOpenEquipment
            )
            OverviewRow(
                label = strings.temperatureC.substringBefore(" ·"),
                value = draft.temperature.takeIf { it.isNotBlank() }?.let { "$it °C" }
                    ?: strings.notRecorded,
                enabled = !saving,
                onClick = onOpenMeasures
            )
            errors["temperature"]?.let { OverviewError(it) }
            errors["firstDrop"]?.let { OverviewError(it) }
        }

        onOpenTimer?.let { open ->
            Text(
                strings.measureWithTimer,
                color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(enabled = !saving, onClick = open)
            )
        }

        Surface(
            onClick = onOpenDrink,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = if (dark) CoffeeLook.heroDark else CoffeeLook.cream
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    drinkTitle,
                    color = ink,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 26.sp
                )
                DrinkLine(strings.yield, "${output?.pretty() ?: draft.output} g", ink)
                DrinkLine(strings.addedWater, waterMl, ink)
                DrinkLine(strings.milk, milkMl, ink)
                DrinkLine(strings.rowMilkFoam, foamLabel, ink)
                selectedCup?.let { DrinkLine(strings.cup, it.name, ink) }
            }
        }
        errors["extraWater"]?.let { OverviewError(it) }
        errors["milk"]?.let { OverviewError(it) }

        Text(
            strings.howItCameOut,
            color = ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp
        )
        CoffeeRating(draft.rating, onChange = onRatingChange, enabled = !saving)

        OverviewRow(
            label = strings.tags,
            value = tagsValue,
            enabled = !saving,
            onClick = onOpenTaste
        )
        errors["tags"]?.let { OverviewError(it) }
        OverviewRow(
            label = strings.flavorProfile,
            value = "$tasteValue   ›",
            enabled = !saving,
            onClick = onOpenTaste
        )
        tasteNumbers?.let {
            Text(it, color = muted, fontSize = 13.sp)
        }
        if (draft.notes.isNotBlank()) {
            Text(draft.notes, color = muted, style = MaterialTheme.typography.bodyMedium)
        }
        if (!simpleMode) {
            OverviewRow(
                label = strings.nextAttempt,
                value = strings.adjustEspresso,
                enabled = !saving,
                onClick = onOpenTaste
            )
            errors["dialIn"]?.let { OverviewError(it) }
            errors["taste"]?.let { OverviewError(it) }
        }
    }
}

@Composable
internal fun ShotFormPanelHeader(
    title: String,
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            strings.shotPanelDone,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(enabled = enabled, onClick = onBack)
        )
    }
}

@Composable
private fun OverviewRow(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    val dark = coffeeLookDark()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
            fontSize = 15.sp
        )
        Text(
            if (value.endsWith("›")) value else "$value   ›",
            color = if (dark) MaterialTheme.colorScheme.onSurface else CoffeeLook.ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        )
    }
}

@Composable
private fun MeasureCard(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = coffeeLookDark()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (dark) CoffeeLook.cardDark else CoffeeLook.cardLight
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                label,
                color = if (dark) CoffeeLook.latte else CoffeeLook.muted,
                fontSize = 13.sp
            )
            Text(
                value,
                color = if (dark) MaterialTheme.colorScheme.onSurface else CoffeeLook.ink,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp
            )
        }
    }
}

@Composable
private fun DrinkLine(label: String, value: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, color = color, fontSize = 15.sp)
        Text(value, color = color, fontSize = 15.sp)
    }
}

@Composable
private fun OverviewError(message: String) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall
    )
}
