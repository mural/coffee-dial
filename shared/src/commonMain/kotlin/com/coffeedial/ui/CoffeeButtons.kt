package com.coffeedial.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coffeedial.ui.components.CoffeeButton as ComponentButton
import com.coffeedial.ui.components.CoffeeOutlinedButton as ComponentOutlinedButton
import com.coffeedial.ui.components.CoffeeTextButton as ComponentTextButton

/** Screens not yet moved to components still call these. */
@Composable
internal fun CoffeeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit
) {
    ComponentButton(onClick, modifier, enabled, colors, content)
}

@Composable
internal fun CoffeeOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    content: @Composable RowScope.() -> Unit
) {
    ComponentOutlinedButton(onClick, modifier, enabled, colors, content)
}

@Composable
internal fun CoffeeTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    ComponentTextButton(onClick, modifier, enabled, content)
}
