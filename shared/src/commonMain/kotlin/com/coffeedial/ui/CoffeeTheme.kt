package com.coffeedial.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal fun coffeeLightColorScheme() = lightColorScheme(
    primary = Color(0xFF704A32),
    background = Color(0xFFFCF8F3),
    surface = Color(0xFFFCF8F3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF0E1D1),
    onPrimaryContainer = Color(0xFF302117),
    secondary = Color(0xFF66584D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE0CF),
    onSecondaryContainer = Color(0xFF302117),
    tertiary = Color(0xFF385C4C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCEADF),
    onTertiaryContainer = Color(0xFF173C32),
    onBackground = Color(0xFF29231F),
    onSurface = Color(0xFF29231F),
    surfaceVariant = Color(0xFFEDE5DB),
    onSurfaceVariant = Color(0xFF65594F),
    outline = Color(0xFF827366),
    outlineVariant = Color(0xFFD6CABE),
    surfaceDim = Color(0xFFE7DED4),
    surfaceBright = Color(0xFFFFFCF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFCF8),
    surfaceContainer = Color(0xFFF5EFE7),
    surfaceContainerHigh = Color(0xFFEDE5DB),
    surfaceContainerHighest = Color(0xFFE5DACE)
)

internal fun coffeeDarkColorScheme() = darkColorScheme(
    primary = Color(0xFFE4C4A8),
    onPrimary = Color(0xFF3F2616),
    primaryContainer = Color(0xFF704A32),
    onPrimaryContainer = Color(0xFFF6E6D6),
    secondary = Color(0xFFD7C6B6),
    onSecondary = Color(0xFF3A2C22),
    secondaryContainer = Color(0xFF3A2C22),
    onSecondaryContainer = Color(0xFFF6EFE6),
    tertiary = Color(0xFFCEE8DC),
    onTertiary = Color(0xFF173C32),
    background = Color(0xFF1C1612),
    onBackground = Color(0xFFF6EFE6),
    surface = Color(0xFF1C1612),
    onSurface = Color(0xFFF6EFE6),
    surfaceVariant = Color(0xFF2A221C),
    onSurfaceVariant = Color(0xFFD7C6B6),
    outline = Color(0xFFA8907C),
    outlineVariant = Color(0xFF5C4A3C),
    surfaceDim = Color(0xFF140F0C),
    surfaceBright = Color(0xFF3A2F27),
    surfaceContainerLowest = Color(0xFF120E0B),
    surfaceContainerLow = Color(0xFF221B16),
    surfaceContainer = Color(0xFF2A221C),
    surfaceContainerHigh = Color(0xFF332922),
    surfaceContainerHighest = Color(0xFF3A2F27)
)
