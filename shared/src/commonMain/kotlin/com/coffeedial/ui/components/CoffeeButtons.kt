package com.coffeedial.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Primary action. One per block. */
@Composable
internal fun CoffeeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit
) {
    val dark = coffeeLookDark()
    val resolved = ButtonDefaults.buttonColors(
        containerColor = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
        contentColor = if (dark) CoffeeLook.onPrimaryDark else Color.White,
        disabledContainerColor = if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand,
        disabledContentColor = CoffeeLook.muted
    )
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 54.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = resolved
    ) {
        ProvideTextStyle(
            MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp
            )
        ) {
            content()
        }
    }
}

/** Secondary action. Filled sand or cocoa, matching Figma. */
@Composable
internal fun CoffeeOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    content: @Composable RowScope.() -> Unit
) {
    val dark = coffeeLookDark()
    val resolved = if (colors.containerColor == Color.Transparent) {
        ButtonDefaults.buttonColors(
            containerColor = if (dark) CoffeeLook.secondaryDark else CoffeeLook.sand,
            contentColor = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
            disabledContainerColor = if (dark) CoffeeLook.cardDark else CoffeeLook.disabledFill,
            disabledContentColor = CoffeeLook.muted
        )
    } else {
        colors
    }
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = resolved
    ) {
        ProvideTextStyle(
            MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        ) {
            content()
        }
    }
}

/** Text action, including Volver. */
@Composable
internal fun CoffeeTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val dark = coffeeLookDark()
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
            disabledContentColor = CoffeeLook.muted
        )
    ) {
        ProvideTextStyle(
            MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        ) {
            content()
        }
    }
}
