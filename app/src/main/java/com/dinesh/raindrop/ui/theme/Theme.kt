package com.dinesh.raindrop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dinesh.raindrop.R
import kotlin.math.absoluteValue

/*
 * Raindrop for Android, visual design v2 (6 Dec 2026): paper, ink and one vermilion, on
 * Material 3 Expressive (spring motion, expressive shapes and components).
 *
 * Every colour, type style and shape the app uses lives in this file. Screens read them through
 * MaterialTheme or the few named values below and never hard-code their own.
 *
 * Rules the screens follow:
 * - Vermilion (primary) only marks things you press: the + button, Open page, Save, the cursor.
 * - Newsreader sets screen titles and what people wrote; Inter does the interface;
 *   JetBrains Mono capitals mark machine text (domains, dates, counts, tags).
 * - Dynamic colour is off on purpose: the vermilion accent is the identity.
 */

// ---- Colour -------------------------------------------------------------------------------------

private val LightColors = lightColorScheme(
    primary = Color(0xFFB8401A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCF),
    onPrimaryContainer = Color(0xFF3A0B00),
    inversePrimary = Color(0xFFFFB59D),
    secondary = Color(0xFF5E5A52),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8E1D4),
    onSecondaryContainer = Color(0xFF1F1C17),
    tertiary = Color(0xFF2F6B5E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEBE2),
    onTertiaryContainer = Color(0xFF00201A),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF7F4EE),
    onBackground = Color(0xFF1B1A17),
    surface = Color(0xFFF7F4EE),
    onSurface = Color(0xFF1B1A17),
    surfaceVariant = Color(0xFFECE6DA),
    onSurfaceVariant = Color(0xFF57524A),
    surfaceTint = Color(0xFFB8401A),
    inverseSurface = Color(0xFF302E2A),
    inverseOnSurface = Color(0xFFF4F0E8),
    outline = Color(0xFF8A8478),
    outlineVariant = Color(0xFFD6CFC2),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF7F4EE),
    surfaceDim = Color(0xFFDCD6CB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2EEE6),
    surfaceContainer = Color(0xFFEDE8DF),
    surfaceContainerHigh = Color(0xFFE7E2D8),
    surfaceContainerHighest = Color(0xFFE1DBD0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB59D),
    onPrimary = Color(0xFF5C1A04),
    primaryContainer = Color(0xFF7E2C12),
    onPrimaryContainer = Color(0xFFFFDBCF),
    inversePrimary = Color(0xFFB8401A),
    secondary = Color(0xFFCEC6B8),
    onSecondary = Color(0xFF353027),
    secondaryContainer = Color(0xFF4B463D),
    onSecondaryContainer = Color(0xFFEAE2D4),
    tertiary = Color(0xFF93D3C3),
    onTertiary = Color(0xFF00382E),
    tertiaryContainer = Color(0xFF135045),
    onTertiaryContainer = Color(0xFFAFF0DF),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF121211),
    onBackground = Color(0xFFE7E3DB),
    surface = Color(0xFF121211),
    onSurface = Color(0xFFE7E3DB),
    surfaceVariant = Color(0xFF3A3731),
    onSurfaceVariant = Color(0xFFCBC5B9),
    surfaceTint = Color(0xFFFFB59D),
    inverseSurface = Color(0xFFE7E3DB),
    inverseOnSurface = Color(0xFF302E2A),
    outline = Color(0xFF959084),
    outlineVariant = Color(0xFF48443D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF383633),
    surfaceDim = Color(0xFF121211),
    surfaceContainerLowest = Color(0xFF0D0D0C),
    surfaceContainerLow = Color(0xFF1A1918),
    surfaceContainer = Color(0xFF1E1D1B),
    surfaceContainerHigh = Color(0xFF282725),
    surfaceContainerHighest = Color(0xFF33312E),
)

/** Colours outside the Material roles: the collection tints and the marker. */
data class RaindropExtras(
    val dark: Boolean,
    /** The soft marker behind search matches and saved highlights. */
    val marker: Color,
)

private val LightExtras = RaindropExtras(dark = false, marker = Color(0xFFFFDBCF))
private val DarkExtras = RaindropExtras(dark = true, marker = Color(0xFF5A2412))

val LocalRaindropExtras = staticCompositionLocalOf { LightExtras }

/**
 * Each collection gets one of five muted tints for its icon tile and for covers without a picture.
 * Container first, content second.
 */
enum class CollectionTint(
    private val light: Pair<Color, Color>,
    private val dark: Pair<Color, Color>,
) {
    Teal(Color(0xFFD3E9E2) to Color(0xFF1F5A4D), Color(0xFF173B34) to Color(0xFF9BD8C8)),
    Slate(Color(0xFFDCE2F1) to Color(0xFF344A7A), Color(0xFF26304A) to Color(0xFFBAC7EC)),
    Green(Color(0xFFDDE8C9) to Color(0xFF3F5A1C), Color(0xFF2C3A1A) to Color(0xFFBFD89A)),
    Plum(Color(0xFFF1DCE9) to Color(0xFF6B3A5C), Color(0xFF40243A) to Color(0xFFEDB8DA)),
    Ember(Color(0xFFFFDBCF) to Color(0xFF8A2E10), Color(0xFF4A1D0E) to Color(0xFFFFB59D));

    val container: Color
        @Composable @ReadOnlyComposable get() = if (LocalRaindropExtras.current.dark) dark.first else light.first

    val content: Color
        @Composable @ReadOnlyComposable get() = if (LocalRaindropExtras.current.dark) dark.second else light.second

    companion object {
        /** A collection keeps its tint everywhere: the same id always gives the same tint. */
        fun forCollection(id: Long): CollectionTint = entries[(id % entries.size).toInt().absoluteValue]
    }
}

// ---- Type ---------------------------------------------------------------------------------------

// Bundled under res/font (see third_party/fonts), so the first frame already has the right type.
val Newsreader = FontFamily(
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic),
)
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)
val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = Newsreader, fontWeight = FontWeight.Medium,
        fontSize = 30.sp, lineHeight = 32.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = Newsreader, fontWeight = FontWeight.Medium,
        fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Newsreader, fontWeight = FontWeight.Medium,
        fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = Newsreader, fontWeight = FontWeight.Medium,
        fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Newsreader, fontWeight = FontWeight.Medium,
        fontSize = 24.sp, lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp, lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp,
    ),
)

/** Machine text: domains, dates and counts, set in capitals. Callers uppercase the string. */
val MetaStyle = TextStyle(
    fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium,
    fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp,
)

/** A count beside a row, such as a collection's number of links. */
val CountStyle = MetaStyle.copy(fontSize = 12.sp, lineHeight = 16.sp)

/** The Newsreader italic that saved highlights are quoted in. */
val QuoteStyle = TextStyle(
    fontFamily = Newsreader, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Italic,
    fontSize = 15.sp, lineHeight = 23.sp,
)

// ---- Shape --------------------------------------------------------------------------------------

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), // tag chips
    small = RoundedCornerShape(8.dp), // filter chips
    medium = RoundedCornerShape(14.dp), // covers, cards
    large = RoundedCornerShape(18.dp), // FAB, tiles
    extraLarge = RoundedCornerShape(28.dp), // sheets
)

// ---- Theme --------------------------------------------------------------------------------------

@Composable
fun RaindropTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalRaindropExtras provides if (darkTheme) DarkExtras else LightExtras) {
        // Material 3 Expressive: spring-based motion everywhere (MaterialTheme.motionScheme),
        // with the paper, ink and vermilion colours, the type and the shapes below.
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
