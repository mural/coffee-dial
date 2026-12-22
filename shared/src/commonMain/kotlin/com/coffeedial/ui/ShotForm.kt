package com.coffeedial.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.Bean
import com.coffeedial.domain.Cup
import com.coffeedial.domain.Grinder
import com.coffeedial.domain.Machine
import com.coffeedial.domain.ShotDraft
import com.coffeedial.domain.decimal
import com.coffeedial.domain.normalizeShotTags
import com.coffeedial.domain.prepareDrinks
import com.coffeedial.ui.CoffeeButton as Button
import com.coffeedial.ui.CoffeeTextButton as TextButton
import kotlin.math.roundToInt
import org.jetbrains.compose.ui.tooling.preview.Preview

private val simpleVisibleErrorKeys = setOf(
    "beanName",
    "grind",
    "dose",
    "output",
    "seconds",
    "extraWater",
    "milk",
    "tags"
)

@Composable
fun ShotForm(
    draft: ShotDraft,
    machines: List<Machine>,
    beans: List<Bean>,
    cups: List<Cup>,
    grinders: List<Grinder>,
    onChange: (ShotDraft) -> Unit,
    saving: Boolean,
    saveError: String?,
    modifier: Modifier = Modifier,
    isEditing: Boolean = false,
    simpleMode: Boolean = false,
    onSimpleModeChange: (Boolean) -> Unit = {},
    history: List<com.coffeedial.domain.Shot> = emptyList(),
    onOpenTimer: (() -> Unit)? = null,
    onNavigateToMachines: () -> Unit,
    onNavigateToBeans: () -> Unit,
    onNavigateToCups: () -> Unit,
    onNavigateToGrinders: () -> Unit,
    onSave: () -> Unit,
    panel: String? = null,
    onPanelChange: ((String) -> Unit)? = null
) {
    var submitted by rememberSaveable { mutableStateOf(false) }
    var localPanel by rememberSaveable { mutableStateOf("overview") }
    val currentPanel = panel ?: localPanel
    fun updatePanel(next: String) {
        if (onPanelChange != null) {
            onPanelChange(next)
        } else {
            localPanel = next
        }
    }
    val overview = currentPanel == "overview"
    Column(modifier = modifier.fillMaxHeight()) {
        if (!overview) {
            ShotFormPanelHeader(
                title = shotPanelTitle(currentPanel, LocalStrings.current),
                enabled = !saving,
                onBack = { updatePanel("overview") },
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)
        ) {
            ShotFormContent(
                draft = draft,
                machines = machines,
                beans = beans,
                cups = cups,
                grinders = grinders,
                onChange = onChange,
                saving = saving,
                saveError = null,
                isEditing = isEditing,
                simpleMode = simpleMode,
                onSimpleModeChange = onSimpleModeChange,
                history = history,
                showSaveButton = false,
                submitted = submitted,
                onOpenTimer = onOpenTimer,
                onNavigateToMachines = onNavigateToMachines,
                onNavigateToBeans = onNavigateToBeans,
                onNavigateToCups = onNavigateToCups,
                onNavigateToGrinders = onNavigateToGrinders,
                onSave = onSave,
                panel = currentPanel,
                onPanelChange = { updatePanel(it) },
                showPanelHeader = false
            )
        }
        if (overview) {
            HorizontalDivider()
            SaveShotButton(
                saving = saving,
                isEditing = isEditing,
                saveError = saveError,
                showFieldError = submitted && draft.errors().isNotEmpty(),
                onClick = {
                    submitted = true
                    val errors = draft.errors()
                    if (errors.isEmpty()) {
                        onSave()
                    } else if (simpleMode && errors.keys.any { it !in simpleVisibleErrorKeys }) {
                        onSimpleModeChange(false)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
fun ShotFormContent(
    draft: ShotDraft,
    machines: List<Machine>,
    beans: List<Bean>,
    cups: List<Cup>,
    grinders: List<Grinder>,
    onChange: (ShotDraft) -> Unit,
    saving: Boolean,
    saveError: String?,
    modifier: Modifier = Modifier,
    isEditing: Boolean = false,
    simpleMode: Boolean = false,
    onSimpleModeChange: (Boolean) -> Unit = {},
    history: List<com.coffeedial.domain.Shot> = emptyList(),
    onOpenTimer: (() -> Unit)? = null,
    onNavigateToMachines: () -> Unit,
    onNavigateToBeans: () -> Unit,
    onNavigateToCups: () -> Unit,
    onNavigateToGrinders: () -> Unit,
    onSave: () -> Unit,
    showSaveButton: Boolean = true,
    submitted: Boolean = false,
    panel: String? = null,
    onPanelChange: ((String) -> Unit)? = null,
    showPanelHeader: Boolean = true
) {
    var localSubmitted by rememberSaveable { mutableStateOf(false) }
    var localPanel by rememberSaveable { mutableStateOf("overview") }
    val currentPanel = panel ?: localPanel
    fun updatePanel(next: String) {
        if (onPanelChange != null) {
            onPanelChange(next)
        } else {
            localPanel = next
        }
    }
    val strings = LocalStrings.current
    val activeSubmitted = if (showSaveButton) localSubmitted else submitted
    val errors = if (activeSubmitted) draft.errors(strings) else emptyMap()

    LaunchedEffect(activeSubmitted, errors.keys, simpleMode) {
        if (activeSubmitted && errors.isNotEmpty()) {
            if (simpleMode && errors.keys.any { it !in simpleVisibleErrorKeys }) {
                onSimpleModeChange(false)
            }
            updatePanel(panelForShotErrors(errors.keys, simpleMode))
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (showSaveButton) {
            Text(
                if (isEditing) strings.editShotTitle else strings.newShotTitle,
                style = MaterialTheme.typography.headlineSmall
            )
        }
        if (currentPanel == "overview") {
            ShotFormOverview(
                draft = draft,
                cups = cups,
                simpleMode = simpleMode,
                saving = saving,
                errors = errors,
                onSimpleModeChange = onSimpleModeChange,
                onOpenBean = { updatePanel("bean") },
                onOpenMeasures = { updatePanel("measures") },
                onOpenGrind = { updatePanel(if (simpleMode) "grind" else "equipment") },
                onOpenEquipment = { updatePanel("equipment") },
                onOpenDrink = { updatePanel("drink") },
                onOpenTaste = { updatePanel("taste") },
                onOpenTimer = onOpenTimer,
                onRatingChange = { onChange(draft.copy(rating = it)) }
            )
        } else if (showPanelHeader) {
            ShotFormPanelHeader(
                title = shotPanelTitle(currentPanel, strings),
                enabled = !saving,
                onBack = { updatePanel("overview") }
            )
        }

        if (currentPanel == "bean") {
            CoffeeSection(strings.beans) {
                var choosingBean by rememberSaveable { mutableStateOf(false) }
                if (draft.beanName.isNotBlank() && !choosingBean && errors["beanName"] == null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(draft.beanName, style = MaterialTheme.typography.titleMedium)
                            if (draft.roaster.isNotBlank()) {
                                Text(
                                    draft.roaster,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { choosingBean = true }, enabled = !saving) {
                            Text(strings.changeSelection)
                        }
                    }
                } else {
                    if (beans.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = onNavigateToBeans, enabled = !saving) {
                                    Text(strings.manageBeans)
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                beans.forEach { b ->
                                    FilterChip(
                                        selected =
                                            draft.beanName == b.name && draft.roaster == b.roaster,
                                        onClick = {
                                            onChange(
                                                draft.copy(
                                                    beanName = b.name,
                                                    roaster = b.roaster
                                                )
                                            )
                                        },
                                        label = {
                                            Text(
                                                if (b.roaster.isNotBlank()) {
                                                    "${b.name} (${b.roaster})"
                                                } else {
                                                    b.name
                                                }
                                            )
                                        },
                                        enabled = !saving
                                    )
                                }
                            }
                            Field(
                                strings.beanNameField,
                                draft.beanName,
                                errors["beanName"],
                                saving
                            ) {
                                onChange(draft.copy(beanName = it))
                            }
                        }
                    } else {
                        Column {
                            Field(strings.beanSection, draft.beanName, errors["beanName"], saving) {
                                onChange(draft.copy(beanName = it))
                            }
                            TextButton(onClick = onNavigateToBeans, enabled = !saving) {
                                Text(strings.addSavedBean)
                            }
                        }
                    }

                    Field(strings.roasterOptionalField, draft.roaster, null, saving) {
                        onChange(draft.copy(roaster = it))
                    }

                    if (draft.beanName.isNotBlank()) {
                        TextButton(onClick = { choosingBean = false }, enabled = !saving) {
                            Text(strings.actionConfirm)
                        }
                    }
                }
            }
        }

        if (currentPanel == "grind" && simpleMode) {
            SimpleGrindSection(
                draft = draft,
                beans = beans,
                grinders = grinders,
                history = history,
                isEditing = isEditing,
                error = errors["grind"],
                saving = saving,
                onChange = onChange
            )
        }

        if (currentPanel == "measures") {
            CoffeeSection(strings.extractionSection, strings.extractionHint) {
                if (simpleMode) {
                    DoseSliderField(draft.dose, errors["dose"], saving) {
                        onChange(draft.copy(dose = it))
                    }
                    OutputSliderField(draft.output, errors["output"], saving) {
                        onChange(draft.copy(output = it))
                    }
                    TimeSliderField(draft.seconds, errors["seconds"], saving) {
                        onChange(draft.copy(seconds = it))
                    }
                    onOpenTimer?.let { open ->
                        TextButton(onClick = open, enabled = !saving) {
                            Text(strings.measureWithTimer)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Field(
                                "${strings.doseIn} · g",
                                draft.dose,
                                errors["dose"],
                                saving,
                                true
                            ) {
                                onChange(draft.copy(dose = it))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Field(
                                "${strings.outputField} · g",
                                draft.output,
                                errors["output"],
                                saving,
                                true
                            ) {
                                onChange(draft.copy(output = it))
                            }
                        }
                    }
                    Field("${strings.time} · s", draft.seconds, errors["seconds"], saving, true) {
                        onChange(draft.copy(seconds = it))
                    }
                    var showSliders by rememberSaveable { mutableStateOf(true) }
                    TextButton(onClick = { showSliders = !showSliders }) {
                        Text(if (showSliders) strings.hideDetails else strings.showDetails)
                    }
                    if (showSliders) {
                        DoseSliderField(draft.dose, null, saving) {
                            onChange(draft.copy(dose = it))
                        }
                        OutputSliderField(draft.output, null, saving) {
                            onChange(draft.copy(output = it))
                        }
                        TimeSliderField(draft.seconds, null, saving) {
                            onChange(draft.copy(seconds = it))
                        }
                    }

                    onOpenTimer?.let { open ->
                        TextButton(onClick = open, enabled = !saving) {
                            Text(strings.measureWithTimer)
                        }
                    }
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        value = draft.firstDrop,
                        onValueChange = { onChange(draft.copy(firstDrop = it)) },
                        label = { Text(strings.firstDropOptional) },
                        enabled = !saving,
                        singleLine = true,
                        isError = errors["firstDrop"] != null,
                        supportingText = errors["firstDrop"]?.let { { Text(it) } }
                    )

                    Field(
                        strings.temperatureOptional,
                        draft.temperature,
                        errors["temperature"],
                        saving,
                        true
                    ) {
                        onChange(draft.copy(temperature = it))
                    }
                }
            }
        }

        if (currentPanel == "equipment" && !simpleMode) {
            CoffeeSection(strings.equipmentAndGrind) {
                if (machines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.machine, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onNavigateToMachines, enabled = !saving) {
                                Text(strings.manageMachines)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            machines.forEach { m ->
                                FilterChip(
                                    selected = draft.machine == m.name,
                                    onClick = {
                                        onChange(
                                            draft.copy(
                                                machine = if (draft.machine ==
                                                    m.name
                                                ) {
                                                    ""
                                                } else {
                                                    m.name
                                                }
                                            )
                                        )
                                    },
                                    label = { Text(m.name) },
                                    enabled = !saving
                                )
                            }
                        }
                        Field(strings.orTypeMachine, draft.machine, null, saving) {
                            onChange(draft.copy(machine = it))
                        }
                    }
                } else {
                    Column {
                        Field(strings.machineOptional, draft.machine, null, saving) {
                            onChange(draft.copy(machine = it))
                        }
                        TextButton(onClick = onNavigateToMachines, enabled = !saving) {
                            Text(strings.addSavedMachine)
                        }
                    }
                }

                if (grinders.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                strings.grinderOptionalField,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = onNavigateToGrinders, enabled = !saving) {
                                Text(strings.manageGrinders)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            grinders.forEach { grinder ->
                                val selected = draft.grinderId == grinder.id ||
                                    (draft.grinderId == null && draft.grinder == grinder.name)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onChange(
                                            if (draft.grinderId == grinder.id) {
                                                draft.copy(grinder = "", grinderId = null)
                                            } else {
                                                draft.copy(
                                                    grinder = grinder.name,
                                                    grinderId = grinder.id
                                                )
                                            }
                                        )
                                    },
                                    label = { Text(grinder.name) },
                                    enabled = !saving
                                )
                            }
                        }
                        Field(strings.orTypeGrinder, draft.grinder, null, saving) {
                            onChange(
                                draft.copy(
                                    grinder = it,
                                    grinderId = grinders.find { item ->
                                        item.id == draft.grinderId && item.name == it
                                    }?.id
                                )
                            )
                        }
                    }
                } else {
                    Column {
                        Field(strings.grinderOptionalField, draft.grinder, null, saving) {
                            onChange(draft.copy(grinder = it, grinderId = null))
                        }
                        TextButton(onClick = onNavigateToGrinders, enabled = !saving) {
                            Text(strings.addSavedGrinder)
                        }
                    }
                }

                if (cups.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.cup, style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onNavigateToCups, enabled = !saving) {
                                Text(strings.manageCups)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cups.forEach { c ->
                                FilterChip(
                                    selected = draft.cup == c.name,
                                    onClick = {
                                        onChange(
                                            draft.copy(
                                                cup = if (draft.cup == c.name) "" else c.name
                                            )
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (c.weight != null) {
                                                "${c.name} (${c.weight.pretty()} g)"
                                            } else {
                                                c.name
                                            }
                                        )
                                    },
                                    enabled = !saving
                                )
                            }
                        }
                        Field(strings.orTypeCup, draft.cup, null, saving) {
                            onChange(draft.copy(cup = it))
                        }
                    }
                } else {
                    Column {
                        Field(strings.cupOptional, draft.cup, null, saving) {
                            onChange(draft.copy(cup = it))
                        }
                        TextButton(onClick = onNavigateToCups, enabled = !saving) {
                            Text(strings.addSavedCup)
                        }
                    }
                }

                val grinderProfile = grinders.find { it.id == draft.grinderId }
                grinderProfile?.calibration?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
                val remembered = com.coffeedial.domain.rememberedGrind(draft, beans, history)
                if (!isEditing && remembered != null && remembered != draft.grind) {
                    TextButton(onClick = {
                        onChange(draft.copy(grind = remembered))
                    }, enabled = !saving) {
                        Text("${strings.useLastGrind}: $remembered")
                    }
                }
                GrindSettingField(
                    draft.grind,
                    errors["grind"],
                    saving,
                    grinderProfile?.adjustmentMode,
                    draft.grinderId
                ) {
                    onChange(draft.copy(grind = it))
                }
            }
        }

        if (currentPanel == "drink") {
            CoffeeSection(strings.yourDrink, if (simpleMode) null else strings.drinkHint) {
                if (!simpleMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Field(
                            strings.styleOptional,
                            strings.knownDrinkName(draft.style),
                            errors["style"],
                            saving
                        ) {
                            onChange(draft.copy(style = styleToStore(it, strings)))
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            prepareDrinks.forEach { option ->
                                val style = option.name
                                FilterChip(
                                    selected = draft.style == style,
                                    onClick = {
                                        onChange(
                                            draft.copy(
                                                style = if (draft.style == style) "" else style
                                            )
                                        )
                                    },
                                    enabled = !saving,
                                    label = { Text(strings.knownDrinkName(style)) }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MlSliderField(
                        strings.addedWater,
                        draft.extraWater,
                        errors["extraWater"],
                        saving,
                        listOf(40, 80)
                    ) {
                        onChange(draft.copy(extraWater = it))
                    }
                    if (!simpleMode) {
                        Text(
                            strings.waterAfterExtraction,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                MlSliderField(
                    strings.milk,
                    draft.milk,
                    errors["milk"],
                    saving,
                    listOf(80, 120, 160)
                ) {
                    onChange(draft.copy(milk = it))
                }
                MilkFoamChoices(draft.milkFoam, !saving) { onChange(draft.copy(milkFoam = it)) }
                if (!simpleMode) {
                    val selectedCup = cups.firstOrNull { it.name == draft.cup }
                    var showCup by rememberSaveable { mutableStateOf(true) }
                    TextButton(onClick = { showCup = !showCup }) {
                        Text(
                            strings.inTheCup + " · " +
                                if (showCup) strings.hideDetails else strings.showDetails
                        )
                    }
                    if (showCup) {
                        DrinkCupChart(
                            dose = draft.dose.decimal() ?: 0.0,
                            output = draft.output.decimal() ?: 0.0,
                            water = draft.extraWater.decimal() ?: 0.0,
                            milk = draft.milk.decimal() ?: 0.0,
                            capacityCm3 = selectedCup?.capacity,
                            milkFoam = draft.milkFoam,
                            canUseGenericFill = true
                        )
                    }
                }
            }
        }

        if (currentPanel == "taste") {
            if (!simpleMode) {
                CoffeeSection(strings.howItTasted) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(strings.ratingQuestion)
                        CoffeeRating(draft.rating, onChange = {
                            onChange(draft.copy(rating = it))
                        }, enabled = !saving)
                    }
                    ShotNotes(draft, errors["tags"], saving, onChange)
                }

                TasteProfileEditor(draft.taste, enabled = !saving) {
                    onChange(draft.copy(taste = it))
                }

                CoffeeSection(strings.nextAttempt) {
                    DialInFormContext(draft.dialIn, enabled = !saving) {
                        onChange(draft.copy(dialIn = it))
                    }
                }
            } else {
                SimpleTasteSection(draft, errors["tags"], saving, onChange)
            }
        }

        if (showSaveButton && currentPanel == "overview") {
            SaveShotButton(
                saving = saving,
                isEditing = isEditing,
                saveError = saveError,
                showFieldError = errors.isNotEmpty(),
                onClick = {
                    localSubmitted = true
                    val currentErrors = draft.errors()
                    if (currentErrors.isEmpty()) {
                        onSave()
                    } else if (simpleMode &&
                        currentErrors.keys.any { it !in simpleVisibleErrorKeys }
                    ) {
                        onSimpleModeChange(false)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            )
        }
    }
}

private fun shotPanelTitle(panel: String, strings: AppStrings): String = when (panel) {
    "bean" -> strings.beanSection
    "measures" -> strings.extractionSection
    "grind" -> strings.grind
    "equipment" -> strings.equipmentAndGrind
    "drink" -> strings.yourDrink
    else -> strings.howItTasted
}

private fun panelForShotErrors(keys: Set<String>, simpleMode: Boolean): String = when {
    keys.any { it == "beanName" } -> "bean"
    keys.any { it == "grind" } -> if (simpleMode) "grind" else "equipment"
    keys.any { it in setOf("dose", "output", "seconds", "firstDrop", "temperature") } -> "measures"
    keys.any { it in setOf("extraWater", "milk", "style") } -> "drink"
    keys.any { it in setOf("tags", "taste", "dialIn") } -> "taste"
    else -> "overview"
}

@Composable
private fun SimpleGrindSection(
    draft: ShotDraft,
    beans: List<Bean>,
    grinders: List<Grinder>,
    history: List<com.coffeedial.domain.Shot>,
    isEditing: Boolean,
    error: String?,
    saving: Boolean,
    onChange: (ShotDraft) -> Unit
) {
    val strings = LocalStrings.current
    var changing by rememberSaveable { mutableStateOf(false) }
    val grinderProfile = grinders.find { it.id == draft.grinderId }
    val shown = strings.grindLevelLabel(draft.grind)
    CoffeeSection(strings.grind) {
        if (draft.grind.isNotBlank() && !changing && error == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    shown,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { changing = true }, enabled = !saving) {
                    Text(strings.changeSelection)
                }
            }
        } else {
            GrindSettingField(
                draft.grind,
                error,
                saving,
                grinderProfile?.adjustmentMode,
                draft.grinderId,
                showTitle = false
            ) {
                onChange(draft.copy(grind = it))
            }
            val remembered = com.coffeedial.domain.rememberedGrind(draft, beans, history)
            if (!isEditing && remembered != null && remembered != draft.grind) {
                TextButton(onClick = {
                    onChange(draft.copy(grind = remembered))
                }, enabled = !saving) {
                    Text("${strings.useLastGrind}: $remembered")
                }
            }
            if (draft.grind.isNotBlank()) {
                TextButton(onClick = { changing = false }, enabled = !saving) {
                    Text(strings.actionConfirm)
                }
            }
        }
    }
}

@Composable
private fun SimpleTasteSection(
    draft: ShotDraft,
    tagsError: String?,
    saving: Boolean,
    onChange: (ShotDraft) -> Unit
) {
    val strings = LocalStrings.current
    var more by rememberSaveable { mutableStateOf(false) }
    CoffeeSection(strings.howItTasted) {
        CoffeeRating(draft.rating, onChange = {
            onChange(draft.copy(rating = it))
        }, enabled = !saving)
        TagEditor(draft.tags, tagsError, !saving) { onChange(draft.copy(tags = it)) }
        TextButton(onClick = { more = !more }, enabled = !saving) {
            Text(if (more) strings.less else strings.more)
        }
        if (more) {
            ShotNotes(draft, tagsError, saving, onChange, includeTags = false)
        }
    }
    if (more) {
        TasteProfileEditor(draft.taste, enabled = !saving) {
            onChange(draft.copy(taste = it))
        }
    }
}

@Composable
private fun ShotNotes(
    draft: ShotDraft,
    tagsError: String?,
    saving: Boolean,
    onChange: (ShotDraft) -> Unit,
    includeTags: Boolean = true
) {
    val strings = LocalStrings.current
    OutlinedTextField(
        value = draft.notes,
        onValueChange = { onChange(draft.copy(notes = it)) },
        label = { Text(strings.notesOptional) },
        enabled = !saving,
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        trailingIcon = if (draft.notes.isNotEmpty() && !saving) {
            {
                IconButton(onClick = { onChange(draft.copy(notes = "")) }) {
                    ClearIcon(strings.notes)
                }
            }
        } else {
            null
        }
    )
    if (includeTags) {
        TagEditor(draft.tags, tagsError, !saving) { onChange(draft.copy(tags = it)) }
    }
}

@Composable
private fun AmountChips(
    amounts: List<Int>,
    current: Int?,
    unit: String,
    saving: Boolean,
    onChange: (String) -> Unit
) {
    amounts.forEach { amount ->
        FilterChip(
            selected = current == amount,
            onClick = { onChange(amount.toString()) },
            enabled = !saving,
            label = { Text("$amount $unit") }
        )
    }
}

@Composable
private fun TagEditor(
    tags: List<String>,
    error: String?,
    enabled: Boolean,
    onChange: (List<String>) -> Unit
) {
    val strings = LocalStrings.current
    var pending by rememberSaveable { mutableStateOf("") }
    fun commit(raw: String) {
        val pieces = raw.split(',', '\n')
        val finished = pieces.dropLast(1)
        onChange(normalizeShotTags(tags + finished))
        pending = pieces.last()
    }
    if (tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                FilterChip(
                    selected = true,
                    onClick = { onChange(tags.filterNot { it.equals(tag, ignoreCase = true) }) },
                    enabled = enabled,
                    label = { Text(tag) }
                )
            }
        }
    }
    OutlinedTextField(
        value = pending,
        onValueChange = { value ->
            if (value.contains(',') || value.contains('\n')) commit(value) else pending = value
        },
        label = { Text(strings.tags) },
        placeholder = { Text(strings.tagsHint) },
        enabled = enabled,
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            if (pending.isNotBlank()) {
                onChange(normalizeShotTags(tags + pending))
                pending = ""
            }
        }),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SaveShotButton(
    saving: Boolean,
    isEditing: Boolean,
    saveError: String?,
    showFieldError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (saveError != null) {
            Text(strings.userMessage(saveError), color = MaterialTheme.colorScheme.error)
        }
        if (showFieldError) {
            Text(
                strings.checkMarkedFields,
                color = MaterialTheme.colorScheme.error
            )
        }
        Button(onClick = onClick, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
            Text(
                when {
                    isEditing -> strings.actionSave
                    else -> strings.saveShotLabel
                }
            )
        }
    }
}

@Composable
internal fun ShotModeToggle(
    simpleMode: Boolean,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShotModeOption(
                label = strings.shotModeSimple,
                selected = simpleMode,
                enabled = enabled,
                onClick = { onSelect(true) }
            )
            ShotModeOption(
                label = strings.shotModePro,
                selected = !simpleMode,
                enabled = enabled,
                onClick = { onSelect(false) }
            )
        }
    }
}

@Composable
private fun ShotModeOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            Color.Transparent
        },
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Text(
            text = label,
            modifier = Modifier
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun DoseSliderField(
    dose: String,
    error: String?,
    saving: Boolean,
    onChange: (String) -> Unit
) {
    val strings = LocalStrings.current
    val current = dose.decimal()?.roundToInt()
    DecimalSliderField(
        label = strings.doseIn,
        unit = "g",
        value = dose,
        defaultValue = 18f,
        valueRange = 10f..40f,
        steps = 29,
        validRange = 0.1..100.0,
        minLabel = "10 g",
        maxLabel = "40 g",
        error = error,
        saving = saving,
        onChange = onChange,
        quickChips = {
            AmountChips(listOf(17, 18, 19), current, "g", saving, onChange)
        }
    )
}

@Composable
private fun OutputSliderField(
    output: String,
    error: String?,
    saving: Boolean,
    onChange: (String) -> Unit
) {
    val strings = LocalStrings.current
    val current = output.decimal()?.roundToInt()
    DecimalSliderField(
        label = strings.outputField,
        unit = "g",
        value = output,
        defaultValue = 36f,
        valueRange = 10f..100f,
        steps = 89,
        validRange = 0.1..1000.0,
        minLabel = "10 g",
        maxLabel = "100 g",
        error = error,
        saving = saving,
        onChange = onChange,
        quickChips = {
            AmountChips(listOf(35, 40, 45), current, "g", saving, onChange)
        }
    )
}

@Composable
private fun MlSliderField(
    label: String,
    value: String,
    error: String?,
    saving: Boolean,
    quickAmounts: List<Int> = emptyList(),
    onChange: (String) -> Unit
) {
    val strings = LocalStrings.current
    val actualMl = value.decimal()?.roundToInt() ?: 0
    val currentMlFloat = actualMl.toFloat().coerceIn(0f, 250f)
    var editing by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (editing) {
                OutlinedTextField(
                    value = pending,
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all { it in '0'..'9' }) pending = input
                    },
                    suffix = { Text("ml") },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("0–999 ml") },
                    modifier = Modifier.width(120.dp)
                )
            } else {
                Text(
                    "$actualMl ml",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (actualMl > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                IconButton(onClick = {
                    pending = actualMl.toString()
                    editing = true
                }, enabled = !saving) {
                    EditAmountIcon(strings.editAmount)
                }
            }
        }
        if (editing) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { editing = false }, enabled = !saving) {
                    Text(strings.cancelAmount)
                }
                TextButton(onClick = {
                    val amount = pending.toIntOrNull()
                    if (amount != null && amount in 0..999) {
                        onChange(if (amount == 0) "" else amount.toString())
                        editing = false
                    }
                }, enabled = !saving && pending.toIntOrNull() in 0..999) {
                    Text(strings.acceptAmount)
                }
            }
        }

        Slider(
            value = currentMlFloat,
            onValueChange = { newValue ->
                val rounded = newValue.roundToInt()
                onChange(if (rounded == 0) "" else rounded.toString())
            },
            valueRange = 0f..250f,
            steps = 49,
            enabled = !saving && !editing,
            modifier = Modifier.fillMaxWidth()
        )

        SliderRangeRow(
            minLabel = "0 ml",
            maxLabel = "250 ml",
            chips = if (quickAmounts.isEmpty()) {
                null
            } else {
                { AmountChips(quickAmounts, actualMl, "ml", saving, onChange) }
            }
        )

        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun TimeSliderField(
    seconds: String,
    error: String?,
    saving: Boolean,
    onChange: (String) -> Unit
) {
    val strings = LocalStrings.current
    val current = seconds.decimal()?.roundToInt()
    DecimalSliderField(
        label = strings.time,
        unit = "s",
        value = seconds,
        defaultValue = 20f,
        valueRange = 5f..40f,
        steps = 34,
        validRange = 0.1..600.0,
        minLabel = "5 s",
        maxLabel = "40 s",
        error = error,
        saving = saving,
        onChange = onChange,
        quickChips = {
            AmountChips(listOf(20, 25, 30), current, "s", saving, onChange)
        }
    )
}

@Composable
private fun DecimalSliderField(
    label: String,
    unit: String,
    value: String,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    validRange: ClosedFloatingPointRange<Double>,
    minLabel: String,
    maxLabel: String,
    error: String?,
    saving: Boolean,
    onChange: (String) -> Unit,
    quickChips: (@Composable () -> Unit)? = null
) {
    val strings = LocalStrings.current
    val parsed = value.decimal()
    val sliderFloat = parsed?.toFloat()?.coerceIn(valueRange.start, valueRange.endInclusive)
        ?: defaultValue
    var editing by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf("") }
    val pendingDecimal = pending.decimal()
    val pendingValid = pendingDecimal != null && pendingDecimal.isFinite() &&
        pendingDecimal in validRange

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (editing) {
                OutlinedTextField(
                    value = pending,
                    onValueChange = { pending = it },
                    suffix = { Text(unit) },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(120.dp)
                )
            } else {
                Text(
                    "${parsed?.pretty() ?: value} $unit",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = {
                    pending = value
                    editing = true
                }, enabled = !saving) {
                    EditAmountIcon(strings.editAmount)
                }
            }
        }
        if (editing) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { editing = false }, enabled = !saving) {
                    Text(strings.cancelAmount)
                }
                TextButton(
                    onClick = {
                        if (pendingValid) {
                            onChange(pending.trim())
                            editing = false
                        }
                    },
                    enabled = !saving && pendingValid
                ) {
                    Text(strings.acceptAmount)
                }
            }
        }

        Slider(
            value = sliderFloat,
            onValueChange = { newValue ->
                onChange(newValue.roundToInt().toString())
            },
            valueRange = valueRange,
            steps = steps,
            enabled = !saving && !editing,
            modifier = Modifier.fillMaxWidth()
        )

        SliderRangeRow(minLabel, maxLabel, quickChips)

        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SliderRangeRow(minLabel: String, maxLabel: String, chips: (@Composable () -> Unit)?) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    if (chips == null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(minLabel, style = labelStyle, color = labelColor)
            Text(maxLabel, style = labelStyle, color = labelColor)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(minLabel, style = labelStyle, color = labelColor)
        FlowRow(
            Modifier.weight(1f).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) { chips() }
        Text(maxLabel, style = labelStyle, color = labelColor)
    }
}

@Composable
fun Field(
    label: String,
    value: String,
    error: String?,
    saving: Boolean,
    decimal: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), enabled = !saving, singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Text
        ),
        isError = error != null, supportingText = error?.let { { Text(it) } },
        trailingIcon = if (value.isNotEmpty() && !saving) {
            {
                IconButton(onClick = { onChange("") }) {
                    ClearIcon(label)
                }
            }
        } else {
            null
        }
    )
}

private const val CONTENT_HEIGHT_DP = 5000

@Preview(
    name = "Formulario - Vacío",
    group = "Formulario completo",
    showBackground = true,
    widthDp = 400,
    heightDp = CONTENT_HEIGHT_DP
)
@Composable
private fun ShotFormEmptyPreview() {
    MaterialTheme {
        ShotFormContent(
            modifier = Modifier.fillMaxWidth().wrapContentHeight().padding(16.dp),
            draft = ShotDraft(),
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = {},
            saving = false,
            saveError = null,
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

@Preview(
    name = "Formulario - Con Datos",
    group = "Formulario completo",
    showBackground = true,
    widthDp = 400,
    heightDp = CONTENT_HEIGHT_DP
)
@Composable
private fun ShotFormFilledPreview() {
    MaterialTheme {
        ShotFormContent(
            modifier = Modifier.fillMaxWidth().wrapContentHeight().padding(16.dp),
            draft = mockDraft,
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = {},
            saving = false,
            saveError = null,
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

@Preview(
    name = "Formulario - Guardando (Loading)",
    group = "Formulario completo",
    showBackground = true,
    widthDp = 400,
    heightDp = CONTENT_HEIGHT_DP
)
@Composable
private fun ShotFormSavingPreview() {
    MaterialTheme {
        ShotFormContent(
            modifier = Modifier.fillMaxWidth().wrapContentHeight().padding(16.dp),
            draft = mockDraft,
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = {},
            saving = true,
            saveError = null,
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

@Preview(
    name = "Formulario - Con Error de Guardado",
    group = "Formulario completo",
    showBackground = true,
    widthDp = 400,
    heightDp = CONTENT_HEIGHT_DP
)
@Composable
private fun ShotFormErrorPreview() {
    MaterialTheme {
        ShotFormContent(
            modifier = Modifier.fillMaxWidth().wrapContentHeight().padding(16.dp),
            draft = mockDraft,
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = {},
            saving = false,
            saveError = "No pudimos guardar el shot. Tus datos siguen acá; intentá otra vez.",
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

// Use Interactive mode to exercise scrolling within a real viewport.
@Preview(
    name = "Formulario - Pantalla con scroll",
    showBackground = true,
    widthDp = 400,
    heightDp = 800
)
@Composable
private fun ShotFormScrollablePreview() {
    var draft by remember { mutableStateOf(mockDraft) }
    MaterialTheme {
        ShotForm(
            draft = draft,
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = { draft = it },
            saving = false,
            saveError = null,
            modifier = Modifier.padding(16.dp),
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

@Preview(name = "Formulario Simple", showBackground = true)
@Composable
private fun ShotFormSimplePreview() {
    MaterialTheme(colorScheme = coffeeLightColorScheme()) {
        var draft by remember { mutableStateOf(ShotDraft()) }
        var simple by remember { mutableStateOf(true) }
        ShotForm(
            draft = draft,
            machines = mockMachines,
            beans = listOf(mockBean),
            cups = emptyList(),
            grinders = mockGrinders,
            onChange = { draft = it },
            saving = false,
            saveError = null,
            simpleMode = simple,
            onSimpleModeChange = { simple = it },
            modifier = Modifier.padding(16.dp),
            onNavigateToMachines = {},
            onNavigateToBeans = {},
            onNavigateToCups = {},
            onNavigateToGrinders = {},
            onSave = {}
        )
    }
}

@Preview(name = "Campo de Texto Individual", showBackground = true)
@Composable
private fun FieldPreview() {
    MaterialTheme {
        Field(
            label = "Dosis de entrada · g",
            value = "18.5",
            error = null,
            saving = false,
            decimal = true,
            onChange = {}
        )
    }
}
