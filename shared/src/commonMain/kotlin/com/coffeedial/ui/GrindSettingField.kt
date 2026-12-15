package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.coffeedial.domain.BASIC_GRIND_SYSTEM
import com.coffeedial.domain.GrindAdjustmentMode
import com.coffeedial.domain.ProGrindSetting
import com.coffeedial.domain.activeGrindSystemName
import com.coffeedial.domain.basicGrindLevels
import com.coffeedial.ui.CoffeeTextButton as TextButton

@Composable
fun GrindSettingField(
    grind: String,
    error: String?,
    saving: Boolean,
    profileMode: String? = null,
    grinderKey: String? = null,
    showTitle: Boolean = true,
    onChange: (String) -> Unit
) {
    val strings = LocalStrings.current
    val initial = activeGrindSystemName(grind, profileMode)
    var systemName by rememberSaveable(grinderKey, initial) { mutableStateOf(initial) }
    val system = GrindAdjustmentMode.entries.find { it.name == systemName }
    val parsed = ProGrindSetting.parse(grind)
    val enabled = !saving
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) {
            Text(strings.grind, style = MaterialTheme.typography.titleMedium)
        }
        Text(strings.proGrindTitle, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = system == null,
                onClick = {
                    systemName = BASIC_GRIND_SYSTEM
                    if (basicGrindLevels.none { it.equals(grind.trim(), ignoreCase = true) }) {
                        onChange("Medio")
                    }
                },
                enabled = enabled,
                label = { Text(strings.grindBasic) }
            )
            GrindAdjustmentMode.entries.forEach { option ->
                FilterChip(
                    selected = system == option,
                    onClick = { systemName = option.name },
                    enabled = enabled,
                    label = { Text(strings.grindModes[option.ordinal]) }
                )
            }
        }
        if (system == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                basicGrindLevels.forEach { level ->
                    val label = strings.grindLevelLabel(level)
                    FilterChip(
                        selected = level.equals(grind.trim(), ignoreCase = true) ||
                            label.equals(grind.trim(), ignoreCase = true),
                        onClick = { onChange(level) },
                        enabled = enabled,
                        label = { Text(label) }
                    )
                }
            }
            Field(strings.millAdjustment, grind, error, saving) { onChange(it) }
            Text(strings.grindHint, style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                strings.grindModeHints[system.ordinal],
                style = MaterialTheme.typography.bodySmall
            )
            if (system == GrindAdjustmentMode.TURNS) {
                val pro = parsed ?: ProGrindSetting(0, 0, 0)
                GrindTuner(strings.rotations, pro.rotations, enabled) {
                    onChange(pro.copy(rotations = it).notation())
                }
                GrindTuner(strings.dial, pro.dial, enabled) {
                    onChange(pro.copy(dial = it).notation())
                }
                GrindTuner(strings.clicks, pro.clicks, enabled) {
                    onChange(pro.copy(clicks = it).notation())
                }
            } else if (system != GrindAdjustmentMode.FREE) {
                Field(strings.grindModes[system.ordinal], system.value(grind), error, saving) {
                    onChange(system.notation(it))
                }
            } else {
                Field(strings.millAdjustment, grind, error, saving) { onChange(it) }
            }
            Text(
                if (GrindAdjustmentMode.detect(grind) == system &&
                    (system != GrindAdjustmentMode.TURNS || parsed != null)
                ) {
                    strings.savedAdjustment(grind)
                } else {
                    strings.tapToApplyPro
                },
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun GrindTuner(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val strings = LocalStrings.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(
            onClick = { onChange(value - 1) },
            enabled = enabled && value > 0,
            modifier = Modifier.semantics { contentDescription = strings.decreaseLabel(label) }
        ) { Text("-") }
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { text ->
                if (text.isEmpty()) {
                    onChange(0)
                } else if (text.length <= 4 && text.all { it in '0'..'9' }) {
                    onChange(text.toInt())
                }
            },
            label = { Text(label) },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = { onChange(value + 1) },
            enabled = enabled && value < 9999,
            modifier = Modifier.semantics { contentDescription = strings.increaseLabel(label) }
        ) { Text("+") }
    }
}
