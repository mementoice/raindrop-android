package com.dinesh.raindrop.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dinesh.raindrop.R
import com.dinesh.raindrop.data.settings.Appearance
import com.dinesh.raindrop.data.settings.DarkMode
import com.dinesh.raindrop.data.settings.Palette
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
 * - Wide Google Sans Flex sets the page titles at the top of each screen, and nothing else;
 *   Inter does everything below them. There is no serif anywhere;
 *   JetBrains Mono capitals mark machine text (domains, dates, counts, tags).
 * - Vermilion on paper is the default. Settings offers other accents (each with its own
 *   neutrals), the wallpaper's colours on Android 12 and later, and a pure black dark mode.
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

/** The accent roles one palette changes; everything else comes from its neutrals. */
private class Accent(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val inversePrimary: Color,
)

private class PaletteColors(val light: Accent, val dark: Accent, val coolNeutrals: Boolean)

private fun ColorScheme.with(a: Accent) = copy(
    primary = a.primary,
    onPrimary = a.onPrimary,
    primaryContainer = a.primaryContainer,
    onPrimaryContainer = a.onPrimaryContainer,
    inversePrimary = a.inversePrimary,
    surfaceTint = a.primary,
)

// Cooler neutrals, for the blue, plum and grey palettes; warm paper suits the others.
private val CoolLight = LightColors.copy(
    secondary = Color(0xFF575E71), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE2F9), onSecondaryContainer = Color(0xFF141B2C),
    background = Color(0xFFF8F9FC), onBackground = Color(0xFF1A1C1F),
    surface = Color(0xFFF8F9FC), onSurface = Color(0xFF1A1C1F),
    surfaceVariant = Color(0xFFE1E2E8), onSurfaceVariant = Color(0xFF44474E),
    inverseSurface = Color(0xFF2E3034), inverseOnSurface = Color(0xFFF0F0F4),
    outline = Color(0xFF74777F), outlineVariant = Color(0xFFC4C6CF),
    surfaceBright = Color(0xFFF8F9FC), surfaceDim = Color(0xFFD8DADF),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF2F3F7),
    surfaceContainer = Color(0xFFECEEF2), surfaceContainerHigh = Color(0xFFE6E8EC),
    surfaceContainerHighest = Color(0xFFE1E2E6),
)

private val CoolDark = DarkColors.copy(
    secondary = Color(0xFFBFC6DC), onSecondary = Color(0xFF293041),
    secondaryContainer = Color(0xFF3F4759), onSecondaryContainer = Color(0xFFDBE2F9),
    background = Color(0xFF111316), onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF111316), onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF44474E), onSurfaceVariant = Color(0xFFC4C6CF),
    inverseSurface = Color(0xFFE2E2E6), inverseOnSurface = Color(0xFF2E3034),
    outline = Color(0xFF8E9099), outlineVariant = Color(0xFF44474E),
    surfaceBright = Color(0xFF37393C), surfaceDim = Color(0xFF111316),
    surfaceContainerLowest = Color(0xFF0C0E11), surfaceContainerLow = Color(0xFF1A1C1F),
    surfaceContainer = Color(0xFF1E2023), surfaceContainerHigh = Color(0xFF282A2D),
    surfaceContainerHighest = Color(0xFF333538),
)

private val Palettes = mapOf(
    Palette.Vermilion to PaletteColors(
        light = Accent(Color(0xFFB8401A), Color(0xFFFFFFFF), Color(0xFFFFDBCF), Color(0xFF3A0B00), Color(0xFFFFB59D)),
        dark = Accent(Color(0xFFFFB59D), Color(0xFF5C1A04), Color(0xFF7E2C12), Color(0xFFFFDBCF), Color(0xFFB8401A)),
        coolNeutrals = false,
    ),
    Palette.Ocean to PaletteColors(
        light = Accent(Color(0xFF2B5EA7), Color(0xFFFFFFFF), Color(0xFFD6E3FF), Color(0xFF001B3E), Color(0xFFA9C7FF)),
        dark = Accent(Color(0xFFA9C7FF), Color(0xFF003063), Color(0xFF0D4689), Color(0xFFD6E3FF), Color(0xFF2B5EA7)),
        coolNeutrals = true,
    ),
    Palette.Forest to PaletteColors(
        light = Accent(Color(0xFF2E6B3A), Color(0xFFFFFFFF), Color(0xFFB2F1B6), Color(0xFF00210A), Color(0xFF96D59B)),
        dark = Accent(Color(0xFF96D59B), Color(0xFF003915), Color(0xFF135225), Color(0xFFB2F1B6), Color(0xFF2E6B3A)),
        coolNeutrals = false,
    ),
    Palette.Plum to PaletteColors(
        light = Accent(Color(0xFF8B4A7A), Color(0xFFFFFFFF), Color(0xFFFFD7F1), Color(0xFF390033), Color(0xFFFFADE6)),
        dark = Accent(Color(0xFFFFADE6), Color(0xFF55124A), Color(0xFF702F61), Color(0xFFFFD7F1), Color(0xFF8B4A7A)),
        coolNeutrals = true,
    ),
    Palette.Amber to PaletteColors(
        light = Accent(Color(0xFF8A5100), Color(0xFFFFFFFF), Color(0xFFFFDCBE), Color(0xFF2C1600), Color(0xFFFFB870)),
        dark = Accent(Color(0xFFFFB870), Color(0xFF4A2800), Color(0xFF693C00), Color(0xFFFFDCBE), Color(0xFF8A5100)),
        coolNeutrals = false,
    ),
    Palette.Graphite to PaletteColors(
        light = Accent(Color(0xFF2F3033), Color(0xFFFFFFFF), Color(0xFFE2E2E5), Color(0xFF1A1B1E), Color(0xFFC6C6C9)),
        dark = Accent(Color(0xFFE3E2E6), Color(0xFF2F3033), Color(0xFF46474A), Color(0xFFE3E2E6), Color(0xFF5D5E61)),
        coolNeutrals = true,
    ),
)

/** A palette's swatch for the picker in Settings. */
fun Palette.swatch(dark: Boolean): Color? = Palettes[this]?.let { if (dark) it.dark.primary else it.light.primary }

/** The wallpaper palette needs Android 12 or later. */
val wallpaperColoursAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private fun ColorScheme.pureBlack() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0E0E0E),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
)

/** Whether [Appearance] means dark right now. */
@Composable
@ReadOnlyComposable
fun Appearance.isDark(): Boolean = when (mode) {
    DarkMode.System -> isSystemInDarkTheme()
    DarkMode.Light -> false
    DarkMode.Dark -> true
}

/** Colours outside the Material roles: the collection tints and the marker. */
data class RaindropExtras(
    val dark: Boolean,
    /** The soft marker behind search matches and saved highlights. */
    val marker: Color,
)

val LocalRaindropExtras = staticCompositionLocalOf { RaindropExtras(dark = false, marker = Color(0xFFFFDBCF)) }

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
// Google Sans Flex cut wide (wdth 125), for the page titles at the top of each screen only.
val GoogleSansWide = FontFamily(
    Font(R.font.google_sans_flex_wide_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_wide_semibold, FontWeight.SemiBold),
)
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)
val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = GoogleSansWide, fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp, lineHeight = 30.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = GoogleSansWide, fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = GoogleSansWide, fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp,
    ),
    // A bookmark's own title on its page: long text, so it stays in Inter.
    headlineSmall = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Inter, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = (-0.2).sp,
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

/** The italic that saved highlights are quoted in. */
val QuoteStyle = TextStyle(
    fontFamily = Inter, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Italic,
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
    appearance: Appearance = Appearance(),
    content: @Composable () -> Unit,
) {
    val darkTheme = appearance.isDark()
    val context = LocalContext.current
    // Keyed on the parts that change colours, so changing the card options rebuilds nothing.
    val colors = remember(appearance.palette, appearance.pureBlack, darkTheme) {
        val base = if (appearance.palette == Palette.Wallpaper && wallpaperColoursAvailable) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            val p = Palettes[appearance.palette] ?: Palettes.getValue(Palette.Vermilion)
            val neutrals = when {
                darkTheme && p.coolNeutrals -> CoolDark
                darkTheme -> DarkColors
                p.coolNeutrals -> CoolLight
                else -> LightColors
            }
            neutrals.with(if (darkTheme) p.dark else p.light)
        }
        if (darkTheme && appearance.pureBlack) base.pureBlack() else base
    }
    val extras = RaindropExtras(
        dark = darkTheme,
        // The marker follows the accent, a little quieter than its container.
        marker = if (darkTheme) lerp(colors.primaryContainer, colors.surface, 0.3f) else colors.primaryContainer,
    )
    CompositionLocalProvider(LocalRaindropExtras provides extras) {
        // Material 3 Expressive: spring-based motion everywhere (MaterialTheme.motionScheme),
        // with the chosen colours, the type and the shapes above.
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
