package com.coffeedial.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal val FavoriteOutlineIcon = ImageVector.Builder(
    "Favorite outline",
    24.dp,
    24.dp,
    24f,
    24f
).apply {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ) {
        moveTo(12f, 3.4f)
        lineTo(14.47f, 8.4f)
        lineTo(20f, 9.21f)
        lineTo(16f, 13.11f)
        lineTo(16.94f, 18.63f)
        lineTo(12f, 16.03f)
        lineTo(7.06f, 18.63f)
        lineTo(8f, 13.11f)
        lineTo(4f, 9.21f)
        lineTo(9.53f, 8.4f)
        close()
    }
}.build()

internal val FavoriteFilledIcon = ImageVector.Builder(
    "Favorite filled",
    24.dp,
    24.dp,
    24f,
    24f
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 3.4f)
        lineTo(14.47f, 8.4f)
        lineTo(20f, 9.21f)
        lineTo(16f, 13.11f)
        lineTo(16.94f, 18.63f)
        lineTo(12f, 16.03f)
        lineTo(7.06f, 18.63f)
        lineTo(8f, 13.11f)
        lineTo(4f, 9.21f)
        lineTo(9.53f, 8.4f)
        close()
    }
}.build()
