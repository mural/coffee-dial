package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.Grinder
import com.coffeedial.domain.GrinderDraft
import com.coffeedial.ui.CoffeeButton as Button
import com.coffeedial.ui.CoffeeCard as Card
import com.coffeedial.ui.CoffeeTextButton as TextButton
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun GrindersScreen(
    grinders: List<Grinder>,
    saving: Boolean,
    saveError: String?,
    onSaveGrinder: (String?, GrinderDraft, () -> Unit) -> Unit,
    onDeleteGrinder: (String) -> Unit,
    defaultId: String? = null,
    onDefault: ((String?) -> Unit)? = null
) {
    val strings = LocalStrings.current
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("Eléctrico") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    fun closeEditor() {
        focusManager.clearFocus(force = true)
        editorOpen = false
    }
    var adjustmentMode by rememberSaveable { mutableStateOf<String?>(null) }
    var calibration by rememberSaveable { mutableStateOf("") }
    val draft = GrinderDraft(name, type, adjustmentMode, calibration)
    val errors = if (submitted) draft.errors(strings) else emptyMap()

    fun open(grinder: Grinder?) {
        editingId = grinder?.id
        name = grinder?.name.orEmpty()
        type = grinder?.type ?: "Eléctrico"
        adjustmentMode = grinder?.adjustmentMode
        calibration = grinder?.calibration.orEmpty()
        submitted = false
        editorOpen = true
    }

    if (!editorOpen) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.savedGrinders, style = MaterialTheme.typography.headlineSmall)
                    Button(onClick = {
                        open(null)
                    }, enabled = !saving) { Text(strings.addGrinder) }
                }
            }
            if (grinders.isEmpty()) item { Text(strings.noGrindersYet) }
            items(grinders, key = { it.id }) { grinder ->
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(grinder.name, style = MaterialTheme.typography.titleMedium)
                        Text(strings.grinderTypeLabel(grinder.type))
                        com.coffeedial.domain.GrindAdjustmentMode.entries.find {
                            it.name ==
                                grinder.adjustmentMode
                        }?.let { Text(strings.grindModes[it.ordinal]) }
                        grinder.calibration?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        onDefault?.let { choose ->
                            androidx.compose.material3.FilterChip(
                                selected = defaultId == grinder.id,
                                onClick = {
                                    choose(
                                        if (defaultId ==
                                            grinder.id
                                        ) {
                                            null
                                        } else {
                                            grinder.id
                                        }
                                    )
                                },
                                enabled = !saving,
                                label = {
                                    Text(
                                        if (defaultId ==
                                            grinder.id
                                        ) {
                                            strings.defaultLabel
                                        } else {
                                            strings.useByDefault
                                        }
                                    )
                                }
                            )
                        }
                        FlowRow {
                            TextButton(onClick = { open(grinder) }, enabled = !saving) {
                                Text(strings.actionEdit)
                            }
                            TextButton(onClick = {
                                onDeleteGrinder(grinder.id)
                            }, enabled = !saving) {
                                Text(strings.actionDelete, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            if (saveError != null && !editorOpen) {
                item {
                    Text(strings.userMessage(saveError), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (editorOpen) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (editingId == null) strings.addGrinder else strings.editGrinder,
                style = MaterialTheme.typography.headlineSmall
            )
            CoffeeSection {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(strings.nameField) },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = errors["name"] != null,
                    supportingText = errors["name"]?.let { { Text(it) } }
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Eléctrico", "Manual").forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            enabled = !saving,
                            label = { Text(strings.grinderTypeLabel(option)) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.coffeedial.domain.GrindAdjustmentMode.entries.forEach { mode ->
                        FilterChip(selected = adjustmentMode == mode.name, onClick = {
                            adjustmentMode =
                                if (adjustmentMode ==
                                    mode.name
                                ) {
                                    null
                                } else {
                                    mode.name
                                }
                        }, enabled = !saving, label = { Text(strings.grindModes[mode.ordinal]) })
                    }
                }
                OutlinedTextField(value = calibration, onValueChange = {
                    if (it.length <=
                        1000
                    ) {
                        calibration = it
                    }
                }, label = {
                    Text(strings.grinderCalibration)
                }, enabled = !saving, modifier = Modifier.fillMaxWidth())
                if (submitted && saveError != null) {
                    Text(strings.userMessage(saveError), color = MaterialTheme.colorScheme.error)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !saving, onClick = {
                    submitted = true
                    if (draft.errors().isEmpty()) onSaveGrinder(editingId, draft) { closeEditor() }
                }) { Text(strings.actionSave) }
                TextButton(onClick = {
                    closeEditor()
                }, enabled = !saving) { Text(strings.actionCancel) }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GrindersPreview() {
    MaterialTheme { GrindersScreen(mockGrinders, false, null, { _, _, _ -> }, {}) }
}
