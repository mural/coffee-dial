package com.coffeedial.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Figma look tokens. Light and dark follow the current Coffee Dial scheme. */
internal object CoffeeLook {
    val cacao = Color(0xFF79462E)
    val latte = Color(0xFFE4C4A8)
    val sand = Color(0xFFEDE2D5)
    val cream = Color(0xFFF1DFCA)
    val ink = Color(0xFF30251F)
    val muted = Color(0xFF716052)
    val cardLight = Color(0xFFFFFFFF)
    val cardDark = Color(0xFF2A221C)
    val heroDark = Color(0xFF483326)
    val secondaryDark = Color(0xFF493B31)
    val onPrimaryDark = Color(0xFF2A221C)
    val nav = Color(0xFF264C41)
    val navSelected = Color(0xFFCEE8DC)
    val disabledFill = Color(0xFFF6EFE6)
}

@Composable
internal fun coffeeLookDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.4f
