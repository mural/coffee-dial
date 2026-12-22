package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coffeedial.data.ShotRepository
import com.coffeedial.domain.BrewAmounts
import com.coffeedial.domain.BrewAmountsDraft
import com.coffeedial.domain.toDraft

@Composable
internal fun BrewAmountsScreen(
    repository: ShotRepository,
    saving: Boolean,
    saveError: String?,
    onSave: (BrewAmounts, () -> Unit) -> Unit
) {
    val strings = LocalStrings.current
    val amounts by repository.brewAmounts.collectAsState(BrewAmounts())
    val initial = amounts.toDraft()
    var dose by rememberSaveable(amounts) { mutableStateOf(initial.doseGrams) }
    var water by rememberSaveable(amounts) { mutableStateOf(initial.waterMl) }
    var milk by rememberSaveable(amounts) { mutableStateOf(initial.milkMl) }
    var submitted by rememberSaveable(amounts) { mutableStateOf(false) }
    val draft = BrewAmountsDraft(dose, water, milk)
    val errors = draft.errors()
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(strings.brewAmountsLabel, style = MaterialTheme.typography.headlineSmall)
        Text(strings.brewAmountsHint, style = MaterialTheme.typography.bodyMedium)
        CoffeeSection {
            OutlinedTextField(
                dose,
                { if (it.length <= 8) dose = it },
                label = { Text(strings.defaultDoseField) },
                enabled = !saving,
                singleLine = true,
                isError = submitted && errors.containsKey("doseGrams"),
                supportingText = {
                    if (submitted && errors.containsKey("doseGrams")) Text(strings.errDose)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                water,
                { if (it.length <= 8) water = it },
                label = { Text(strings.defaultWaterField) },
                enabled = !saving,
                singleLine = true,
                isError = submitted && errors.containsKey("waterMl"),
                supportingText = {
                    if (submitted && errors.containsKey("waterMl")) Text(strings.errWater)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                milk,
                { if (it.length <= 8) milk = it },
                label = { Text(strings.defaultMilkField) },
                enabled = !saving,
                singleLine = true,
                isError = submitted && errors.containsKey("milkMl"),
                supportingText = {
                    if (submitted && errors.containsKey("milkMl")) Text(strings.errMilk)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Text(strings.brewAmountsEmptyHint, style = MaterialTheme.typography.bodySmall)
            saveError?.let {
                Text(strings.userMessage(it), color = MaterialTheme.colorScheme.error)
            }
        }
        CoffeeButton(
            onClick = {
                submitted = true
                draft.toAmounts()?.let { onSave(it) {} }
            },
            enabled = !saving
        ) { Text(strings.actionSave) }
    }
}
