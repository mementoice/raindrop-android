package com.dinesh.raindrop.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Builds one Phosphor icon from its SVG path data. Phosphor draws on a 256 unit grid with filled
 * shapes only, so every icon is a few filled paths; Icon() tints them like any Material icon.
 */
internal fun phosphor(name: String, autoMirror: Boolean, vararg pathData: String): ImageVector =
    ImageVector.Builder(
        name = "Phosphor.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 256f,
        viewportHeight = 256f,
        autoMirror = autoMirror,
    ).apply {
        pathData.forEach { addPath(pathData = addPathNodes(it), fill = SolidColor(Color.Black)) }
    }.build()
