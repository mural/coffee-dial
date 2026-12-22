package com.coffeedial.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coffeedial.ui.components.CoffeeCard as ComponentCard
import com.coffeedial.ui.components.CoffeeSection as ComponentSection

/** Screens not yet moved to components still call these. */
@Composable
internal fun CoffeeSection(
    title: String? = null,
    description: String? = null,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ComponentSection(title, description, modifier, accent, onClick, content)
}

@Composable
internal fun CoffeeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ComponentCard(modifier, onClick, content)
}
