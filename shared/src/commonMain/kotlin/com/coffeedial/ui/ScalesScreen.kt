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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.coffeedial.data.ShotRepository
import com.coffeedial.domain.Scale
import com.coffeedial.domain.ScaleDraft

@Composable
internal fun ScalesScreen(
    repository: ShotRepository,
    saving: Boolean,
    saveError: String?,
    onSaveScale: (String?, ScaleDraft, () -> Unit) -> Unit,
    onDeleteScale: (String) -> Unit
) {
    val strings = LocalStrings.current
    val scales by repository.scales.collectAsState(emptyList())
    var open by rememberSaveable { mutableStateOf(false) }
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun edit(scale: Scale?) {
        id = scale?.id
        name = scale?.name.orEmpty()
        model = scale?.brandModel.orEmpty()
        notes = scale?.notes.orEmpty()
        submitted = false
        open = true
    }
    fun close() {
        focus.clearFocus(force = true)
        open = false
    }
    val draft = ScaleDraft(name, model, notes)
    if (open) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (id ==
                    null
                ) {
                    strings.addScale
                } else {
                    strings.editScale
                },
                style = MaterialTheme.typography.headlineSmall
            )
            CoffeeSection {
                OutlinedTextField(name, {
                    if (it.length <=
                        200
                    ) {
                        name = it
                    }
                }, label = {
                    Text(strings.nameField)
                }, enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(model, {
                    if (it.length <=
                        200
                    ) {
                        model = it
                    }
                }, label = {
                    Text(strings.brandModel)
                }, enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, {
                    if (it.length <=
                        2000
                    ) {
                        notes = it
                    }
                }, label = {
                    Text(strings.notesOptional)
                }, enabled = !saving, modifier = Modifier.fillMaxWidth())
                if (submitted &&
                    !draft.isValid()
                ) {
                    Text(strings.scaleInvalid, color = MaterialTheme.colorScheme.error)
                }
                saveError?.let {
                    Text(strings.userMessage(it), color = MaterialTheme.colorScheme.error)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoffeeButton(onClick = {
                    submitted = true
                    if (draft.isValid()) onSaveScale(id, draft) { close() }
                }, enabled = !saving) { Text(strings.actionSave) }
                CoffeeTextButton(onClick = {
                    close()
                }, enabled = !saving) { Text(strings.actionCancel) }
            }
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Text(strings.scalesLabel, style = MaterialTheme.typography.headlineSmall)
                CoffeeButton(onClick = { edit(null) }, enabled = !saving) { Text(strings.addScale) }
            }
            items(scales, key = { it.id }) { scale ->
                CoffeeCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(scale.name, style = MaterialTheme.typography.titleMedium)
                        if (scale.brandModel.isNotBlank()) Text(scale.brandModel)
                        if (scale.notes.isNotBlank()) Text(scale.notes)
                        FlowRow {
                            CoffeeTextButton(onClick = {
                                edit(scale)
                            }, enabled = !saving) { Text(strings.actionEdit) }
                            CoffeeTextButton(onClick = {
                                onDeleteScale(scale.id)
                            }, enabled = !saving) {
                                Text(strings.actionDelete, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            saveError?.let {
                item { Text(strings.userMessage(it), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
