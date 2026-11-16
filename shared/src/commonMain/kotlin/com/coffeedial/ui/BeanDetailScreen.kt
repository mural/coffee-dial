package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.Bean
import com.coffeedial.domain.BeanDraft
import com.coffeedial.domain.Recipe
import com.coffeedial.domain.Shot
import com.coffeedial.domain.bagBalance
import com.coffeedial.domain.beanRecord
import com.coffeedial.domain.decimal
import com.coffeedial.domain.recipesForBean
import com.coffeedial.photos.BeanPhoto
import com.coffeedial.ui.CoffeeButton as Button
import com.coffeedial.ui.CoffeeCard as Card
import com.coffeedial.ui.CoffeeTextButton as TextButton
import kotlin.time.Clock
import org.jetbrains.compose.ui.tooling.preview.Preview

internal fun Bean.draftForEdit(externalDose: String = externalDoseGrams?.pretty().orEmpty()) =
    BeanDraft(
        name = name,
        roaster = roaster,
        photo = photo,
        roastDate = roastDate,
        origin = origin.orEmpty(),
        process = process.orEmpty(),
        bagWeightGrams = bagWeightGrams?.pretty().orEmpty(),
        externalDoseGrams = externalDose
    )

@Composable
internal fun BeanDetailScreen(
    bean: Bean,
    shots: List<Shot>,
    recipes: List<Recipe>,
    saving: Boolean,
    saveError: String?,
    onPrepareBean: () -> Unit,
    onRepeatShot: (Shot) -> Unit,
    onOpenShot: (Shot) -> Unit,
    onPrepareRecipe: (Recipe, Boolean) -> Unit,
    onSave: (BeanDraft) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val record = beanRecord(shots, bean.id)
    val balance = bagBalance(bean, shots)
    val savedRecipes = recipesForBean(recipes, bean)
    var outside by rememberSaveable(bean.id, bean.externalDoseGrams) {
        mutableStateOf(bean.externalDoseGrams?.pretty().orEmpty())
    }
    var submitted by rememberSaveable(bean.id) { mutableStateOf(false) }
    var enlarged by remember { mutableStateOf<BeanPhoto?>(null) }
    val draft = bean.draftForEdit(outside)
    val fieldErrors = if (submitted) draft.errors(strings) else emptyMap()
    val parsedOutside = outside.decimal()
    val unchanged = if (outside.isBlank()) {
        bean.externalDoseGrams == null
    } else {
        parsedOutside != null && parsedOutside == bean.externalDoseGrams
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(bean.name, style = MaterialTheme.typography.headlineSmall)
        BeanPhotoImage(bean.photo, 160) { enlarged = bean.photo }
        if (bean.roaster.isNotBlank()) Text(strings.roasterLabelText(bean.roaster))
        val originProcess = listOfNotNull(
            bean.origin?.takeIf { it.isNotBlank() },
            bean.process?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (originProcess.isNotBlank()) {
            Text(originProcess, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        bean.roastAgeSummary(Clock.System.now().toEpochMilliseconds(), strings)?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
        Button(onClick = onPrepareBean, enabled = !saving) { Text(strings.prepareAction) }
        CoffeeSection(strings.gramsUsed) {
            Text("${strings.usedInApp}: ${balance.loggedGrams.pretty()} g")
            Text("${strings.usedOutside}: ${balance.outsideGrams.pretty()} g")
            val remaining = balance.remainingGrams
            if (balance.bagGrams == null || remaining == null) {
                Text(strings.addBagWeight)
            } else {
                Text(strings.bagSizeLabelText(balance.bagGrams.pretty()))
                Text("${strings.remainingEstimate}: ${remaining.pretty()} g")
                if (remaining < 0) Text(strings.bagUseExceeds)
            }
            OutlinedTextField(
                value = outside,
                onValueChange = {
                    outside = it
                    submitted = false
                },
                label = { Text(strings.outsideDoseLabel) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = fieldErrors["externalDoseGrams"] != null,
                supportingText = fieldErrors["externalDoseGrams"]?.let { { Text(it) } }
            )
            TextButton(onClick = {
                submitted = true
                if (draft.errors(strings).isEmpty()) onSave(draft)
            }, enabled = !saving && !unchanged) { Text(strings.saveAdjustment) }
            saveError?.let {
                Text(strings.userMessage(it), color = MaterialTheme.colorScheme.error)
            }
        }
        CoffeeSection(strings.lastBrew) {
            val latest = record.latest
            if (latest == null) {
                Text(strings.noShotsForBean)
            } else {
                ShotSummary(latest, strings.viewAttempt) { onOpenShot(latest) }
                TextButton(onClick = { onRepeatShot(latest) }, enabled = !saving) {
                    Text(strings.repeatAction)
                }
            }
        }
        CoffeeSection(strings.bestRated) {
            val best = record.best
            when {
                best == null -> Text(strings.noShotsForBean)
                best.id == record.latest?.id -> Text(strings.bestIsLatest)
                else -> ShotSummary(best, strings.viewAttempt) { onOpenShot(best) }
            }
        }
        CoffeeSection(strings.recipesForBean) {
            if (savedRecipes.isEmpty()) {
                Text(strings.noRecipesForBean)
            }
            savedRecipes.forEach { recipe ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(recipe.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${recipe.dose.pretty()} g -> ${recipe.output.pretty()} g · " +
                            strings.grindLevelLabel(recipe.grind)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onPrepareRecipe(recipe, false) }, enabled = !saving) {
                            Text(strings.prepareAction)
                        }
                        TextButton(onClick = {
                            onPrepareRecipe(recipe, true)
                        }, enabled = !saving) { Text(strings.repeatAction) }
                    }
                }
            }
        }
        CoffeeSection(strings.tasteEvolutionTitle) {
            if (record.taste.isEmpty()) {
                Text(strings.noTasteForBean)
            }
            record.taste.forEach { shot ->
                Column {
                    Text(timestamp(shot.createdAt, strings = strings))
                    Text(tasteLine(shot, strings))
                    TextButton(onClick = { onOpenShot(shot) }, enabled = !saving) {
                        Text(strings.viewAttempt)
                    }
                }
            }
        }
        if (record.history.isNotEmpty()) {
            CoffeeSection(strings.historyHeader(record.history.size)) {
                record.history.forEach { shot ->
                    ShotSummary(shot, strings.viewAttempt) { onOpenShot(shot) }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onEdit, enabled = !saving) { Text(strings.actionEdit) }
            TextButton(onClick = onDelete, enabled = !saving) {
                Text(strings.actionDelete, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    enlarged?.let { image ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { enlarged = null }) {
            Card {
                Column(Modifier.padding(16.dp)) {
                    BeanPhotoImage(image, 320) { enlarged = null }
                    TextButton(onClick = { enlarged = null }) { Text(strings.actionCancel) }
                }
            }
        }
    }
}

@Composable
private fun ShotSummary(shot: Shot, openLabel: String, onOpen: () -> Unit) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(timestamp(shot.createdAt, strings = strings))
        Text(
            "${shot.dose.pretty()} g -> ${shot.output.pretty()} g · ${shot.seconds.pretty()} s · " +
                "${shot.rating}/5"
        )
        shot.style?.takeIf { it.isNotBlank() }?.let { Text(strings.knownDrinkName(it)) }
        TextButton(onClick = onOpen) { Text(openLabel) }
    }
}

private fun tasteLine(shot: Shot, strings: AppStrings): String {
    val taste = shot.taste
    return listOfNotNull(
        taste?.impression?.label(strings),
        taste?.body?.let { "${strings.body} $it" },
        taste?.acidity?.let { "${strings.acidity} $it" },
        taste?.bitterness?.let { "${strings.bitterness} $it" }
    ).joinToString(" · ").ifBlank { strings.notRecorded }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun BeanDetailPreview() {
    MaterialTheme {
        BeanDetailScreen(
            bean = mockBean.copy(bagWeightGrams = 250.0, origin = "Cerrado", process = "Natural"),
            shots = listOf(mockShot),
            recipes = listOf(
                Recipe(
                    id = "r",
                    name = "Espresso",
                    beanName = mockBean.name,
                    roaster = mockBean.roaster,
                    dose = 18.0,
                    output = 36.0,
                    grind = "Medio"
                )
            ),
            saving = false,
            saveError = null,
            onPrepareBean = {},
            onRepeatShot = {},
            onOpenShot = {},
            onPrepareRecipe = { _, _ -> },
            onSave = {},
            onEdit = {},
            onDelete = {}
        )
    }
}
