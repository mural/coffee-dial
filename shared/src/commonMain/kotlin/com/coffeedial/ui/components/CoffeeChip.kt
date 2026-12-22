package com.coffeedial.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Selectable chip for drinks, filters and short choices. */
@Composable
internal fun CoffeeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val dark = coffeeLookDark()
    val background = when {
        selected && dark -> CoffeeLook.latte
        selected -> CoffeeLook.cacao
        dark -> CoffeeLook.heroDark
        else -> CoffeeLook.sand
    }
    val foreground = when {
        selected && dark -> CoffeeLook.onPrimaryDark
        selected -> Color.White
        dark -> Color(0xFFF6EFE6)
        else -> CoffeeLook.ink
    }
    Box(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) background else background.copy(alpha = 0.45f))
            .semantics {
                this.selected = selected
                role = Role.Button
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = foreground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
