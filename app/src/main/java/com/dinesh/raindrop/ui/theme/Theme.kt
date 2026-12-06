package com.dinesh.raindrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Every colour, type style and shape the app uses lives in this file. Screens read them through
 * MaterialTheme and never hard-code their own, so a new visual design means editing only this file.
 * The values below are a neutral placeholder.
 */

// ---- Colour -------------------------------------------------------------------------------------

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E6FD9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF555F71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E3F8),
    onSecondaryContainer = Color(0xFF121C2B),
    tertiary = Color(0xFFB4610C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC3),
    onTertiaryContainer = Color(0xFF2F1500),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFFDFBFF),
    onBackground = Color(0xFF1A1B1F),
    surface = Color(0xFFFDFBFF),
    onSurface = Color(0xFF1A1B1F),
    surfaceVariant = Color(0xFFE0E2EC),
    onSurfaceVariant = Color(0xFF44474E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FC),
    surfaceContainer = Color(0xFFF1F3F8),
    surfaceContainerHigh = Color(0xFFEBEDF3),
    surfaceContainerHighest = Color(0xFFE5E7ED),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA9C7FF),
    onPrimary = Color(0xFF003064),
    primaryContainer = Color(0xFF00468C),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBDC7DC),
    onSecondary = Color(0xFF273141),
    secondaryContainer = Color(0xFF3E4758),
    onSecondaryContainer = Color(0xFFD9E3F8),
    tertiary = Color(0xFFFFB77C),
    onTertiary = Color(0xFF4D2600),
    tertiaryContainer = Color(0xFF6E3900),
    onTertiaryContainer = Color(0xFFFFDCC3),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E2E6),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E2E6),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6D0),
    surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474E),
)

/**
 * Raindrop's named highlight colours. They come from the API as names ("yellow", "blue" and so on),
 * so they sit outside the Material colour scheme but still belong to the design.
 */
object HighlightColors {
    private val byName = mapOf(
        "yellow" to Color(0xFFFFD54F),
        "blue" to Color(0xFF4A90E2),
        "brown" to Color(0xFF8D6E63),
        "cyan" to Color(0xFF26C6DA),
        "gray" to Color(0xFF9E9E9E),
        "green" to Color(0xFF66BB6A),
        "indigo" to Color(0xFF5C6BC0),
        "orange" to Color(0xFFFFA726),
        "pink" to Color(0xFFEC407A),
        "purple" to Color(0xFFAB47BC),
        "red" to Color(0xFFEF5350),
        "teal" to Color(0xFF26A69A),
    )

    fun of(name: String): Color = byName[name] ?: byName.getValue("yellow")
}

// ---- Type ---------------------------------------------------------------------------------------

/** Swap FontFamily.Default for the design's font once it's added under res/font. */
private val BodyFont = FontFamily.Default
private val DisplayFont = FontFamily.Default

private val AppTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontFamily = BodyFont),
        bodyMedium = bodyMedium.copy(fontFamily = BodyFont),
        bodySmall = bodySmall.copy(fontFamily = BodyFont),
        labelLarge = labelLarge.copy(fontFamily = BodyFont),
        labelMedium = labelMedium.copy(fontFamily = BodyFont),
        labelSmall = labelSmall.copy(fontFamily = BodyFont),
    )
}

/** Monospace style for links and tokens. */
val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)

// ---- Shape --------------------------------------------------------------------------------------

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// ---- Theme --------------------------------------------------------------------------------------

@Composable
fun RaindropTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors: ColorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
