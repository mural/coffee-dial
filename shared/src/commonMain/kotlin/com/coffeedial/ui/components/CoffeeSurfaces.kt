package com.coffeedial.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Grouped block with an optional title and supporting line. */
@Composable
internal fun CoffeeSection(
    title: String? = null,
    description: String? = null,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = coffeeLookDark()
    val shape = RoundedCornerShape(if (accent) 24.dp else 16.dp)
    val color = when {
        accent && dark -> CoffeeLook.heroDark
        accent -> CoffeeLook.cream
        dark -> CoffeeLook.cardDark
        else -> CoffeeLook.cardLight
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            title?.let {
                if (accent) {
                    Text(
                        it,
                        color = if (dark) CoffeeLook.latte else CoffeeLook.cacao,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 22.sp
                        )
                    )
                }
            }
            description?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = color,
            content = body
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = color,
            content = body
        )
    }
}

/** Surface without automatic padding, for cards that bring their own content. */
@Composable
internal fun CoffeeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = coffeeLookDark()
    val color = if (dark) CoffeeLook.cardDark else CoffeeLook.cardLight
    val shape = RoundedCornerShape(16.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color) {
            Column(content = content)
        }
    } else {
        Surface(modifier = modifier, shape = shape, color = color) {
            Column(content = content)
        }
    }
}
