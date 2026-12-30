package com.coffeedial.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.coffeedial.ui.CoffeeTextButton as TextButton

@Composable
internal fun AppHeader(
    screen: String,
    roots: Set<String>,
    saving: Boolean,
    busy: Boolean,
    headerOffset: Float,
    onHeightMeasured: (Int) -> Unit,
    onGoBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBack: Boolean = screen !in roots,
    detailFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onEditShot: (() -> Unit)? = null,
    detailBackLabel: String? = null
) {
    val strings = LocalStrings.current
    val actionsEnabled = !saving && !busy
    val detailHeader = detailFavorite != null && onToggleFavorite != null && onEditShot != null
    Row(
        modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            onHeightMeasured(placeable.height)
            val offset = if (screen in roots) headerOffset.toInt() else 0
            layout(
                placeable.width,
                (placeable.height + offset).coerceAtLeast(0)
            ) {
                placeable.placeRelative(0, offset)
            }
        },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (detailHeader) {
            TextButton(enabled = actionsEnabled, onClick = onGoBack) {
                Text("‹ ${detailBackLabel ?: strings.actionBack}")
            }
        } else {
            Text(
                when (screen) {
                    "new" -> strings.newShotTitle
                    "edit" -> strings.editShotTitle
                    "timer" -> strings.extractionHeading
                    else -> strings.appName
                },
                color = MaterialTheme.colorScheme.primary,
                style = if (screen in
                    roots
                ) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.titleLarge
                },
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (detailFavorite != null && onToggleFavorite != null) {
                IconButton(
                    onClick = onToggleFavorite,
                    enabled = actionsEnabled,
                    modifier = Modifier.semantics { selected = detailFavorite }
                ) {
                    Icon(
                        if (detailFavorite) FavoriteFilledIcon else FavoriteOutlineIcon,
                        contentDescription = if (detailFavorite) {
                            strings.removeFavorite
                        } else {
                            strings.markFavorite
                        },
                        tint = if (detailFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
            if (onEditShot != null) {
                IconButton(onClick = onEditShot, enabled = actionsEnabled) {
                    Icon(
                        EditMark,
                        contentDescription = strings.editShot,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (showBack && !detailHeader) {
                TextButton(enabled = actionsEnabled, onClick = onGoBack) {
                    Text(strings.actionBack)
                }
            }
        }
    }
}
