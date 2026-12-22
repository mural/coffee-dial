package com.coffeedial.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CoffeeScreenTitle(text: String, modifier: Modifier = Modifier) {
    val dark = coffeeLookDark()
    Text(
        text,
        modifier = modifier,
        color = if (dark) Color(0xFFF6EFE6) else CoffeeLook.ink,
        fontSize = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.96).sp,
        lineHeight = 39.sp
    )
}

@Composable
internal fun CoffeeBlockTitle(text: String, modifier: Modifier = Modifier) {
    val dark = coffeeLookDark()
    Text(
        text,
        modifier = modifier,
        color = if (dark) Color(0xFFF6EFE6) else CoffeeLook.ink,
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 27.sp
    )
}

@Composable
internal fun CoffeeSupportingText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun CoffeeErrorText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error
    )
}

@Composable
internal fun CoffeeGreeting(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CoffeeScreenTitle(text)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun CoffeeBlock(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CoffeeBlockTitle(title)
        content()
    }
}
