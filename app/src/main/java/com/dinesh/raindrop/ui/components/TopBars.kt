@file:OptIn(ExperimentalMaterial3Api::class)

package com.dinesh.raindrop.ui.components

import com.dinesh.raindrop.ui.common.pressHaptic
import androidx.compose.ui.Modifier
import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.offset
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazePerformanceMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/** True once the list has scrolled past its first item, where each screen keeps its large title. */
@Composable
fun LazyListState.rememberScrolledPastHeader(): State<Boolean> = remember(this) {
    derivedStateOf { firstVisibleItemIndex > 0 }
}

/**
 * The one sheet of glass state the whole app frosts with, provided by the NavHost. Each screen
 * marks its own scrolling content as a source under its own key; the floating nav bar blurs every
 * source, and a screen's header blurs only its own screen's. No source sits inside another.
 */
val LocalScreenHaze = staticCompositionLocalOf<HazeState?> { null }

/** One screen's part of the glass: its source key, and a header selection of only that source. */
@Stable
class ScreenFrost internal constructor(val state: HazeState, val key: Any) {
    val selection: HazeSourceSelection = HazeSourceSelection.All.where { it.key === key }
}

/** This screen's frost. Outside the NavHost (the share sheet, previews) it gets glass of its own. */
@Composable
fun rememberScreenFrost(): ScreenFrost {
    val state = LocalScreenHaze.current ?: rememberHazeState()
    return remember(state) { ScreenFrost(state, Any()) }
}

/** Marks a screen's scrolling content as what its header (and the nav bar) blur. */
fun Modifier.frostSource(frost: ScreenFrost): Modifier = hazeSource(frost.state, key = frost.key)

/** True inside [FrostedHeader]: the bars there leave their background to the frost. */
private val LocalFrostedHeader = staticCompositionLocalOf { false }

/**
 * The top of a screen as frosted glass, the way chat apps on iOS do it: the list scrolls on
 * underneath and shows through, blurred and washed toward the page colour, and the buttons float
 * on top as glass pills. Give the screen's scrolling content `Modifier.frostSource(frost)` and pad
 * its top by the Scaffold's top padding, so it starts below the header but can run up behind it.
 *
 * The glass has no hard bottom line. The blur runs [HeaderFade] past the header's bottom edge and
 * thins out there, both in strength and in how much it covers, so the list fades into it. That
 * strip takes no layout space (the screen's content padding is the header without it) and catches
 * no touches, and it only shows once something has scrolled under the header, so at rest the
 * first row sits exactly where it did and nothing over it is blurred. At rest the glass is the
 * page colour, so the header looks like the page itself until content moves under it.
 *
 * Android 12 and later blur; older phones get a near-solid page colour instead.
 */
@Composable
fun FrostedHeader(
    frost: ScreenFrost,
    /** True once anything has scrolled up under the header. */
    lifted: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val lift = animateFloatAsState(
        if (lifted) 1f else 0f,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "frost-lift",
    )
    val colors = MaterialTheme.colorScheme
    val dark = LocalRaindropExtras.current.dark
    val surface = colors.surface
    val fadePx = with(LocalDensity.current) { HeaderFade.toPx() }
    // One instance, so the blur keeps its falloff shader from frame to frame.
    val falloff = remember(fadePx) { HeaderBlurFalloff(fadePx) }
    // Remembered, because a Haze style compares by identity. It reads the lift as it animates, so
    // the fading edge comes in without recomposing anything.
    val style = remember(surface, dark, lift, falloff, fadePx) {
        HazeBlurStyle {
            val l = lift.value
            blurRadius(24.dp)
            backgroundColor(surface)
            // A wash of the page colour over the blur: frosted and fairly opaque, so the rows
            // behind read as soft shapes rather than as text under the title.
            colorEffects(listOf(HazeColorEffect.tint(surface.copy(alpha = if (dark) 0.76f else 0.8f))))
            fallbackColorEffect(HazeColorEffect.tint(surface.copy(alpha = 0.96f)))
            noiseFactor(0.05f * l)
            // Full blur through the header, easing off to none at the end of the fading strip.
            progressive(falloff)
            // And the strip itself only shows once something is under it.
            mask(HeaderFadeMask(fadePx, l))
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            // Report the header without its fading strip, so the content padding stays as it was.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val strip = fadePx.roundToInt().coerceAtMost(placeable.height)
                layout(placeable.width, placeable.height - strip) { placeable.place(0, 0) }
            }
            // Blurred from a half-size copy: a 24dp blur looks the same, at a quarter of the work.
            .hazeBlur(
                input = HazeInput.Sources(frost.state, selection = frost.selection),
                style = style,
                performanceMode = HazePerformanceMode.Performance,
            ),
    ) {
        CompositionLocalProvider(LocalFrostedHeader provides true) { content() }
        Spacer(Modifier.height(HeaderFade))
    }
}

/** How far the header's glass runs past its bottom edge, thinning out to clear. */
private val HeaderFade = 56.dp

/**
 * The fade down the strip under the header, from 1 at its top to 0 at its bottom, sampled at
 * [FadeSteps] + 1 stops. A cosine ease: flat where it meets the header and flat where it ends,
 * so neither end of the strip shows as a line, the way a straight ramp's ends do.
 */
private const val FadeSteps = 12
private val FadeCurve = FloatArray(FadeSteps + 1) { i ->
    val t = i / FadeSteps.toFloat()
    (0.5f * (1f + cos(PI * t))).toFloat()
}

/** Gradient stops: opaque down to the strip, then [FadeCurve] across it, scaled by [strength]. */
private fun fadeStops(height: Float, fadePx: Float, strength: Float): Pair<List<Color>, List<Float>> {
    val h = height.coerceAtLeast(1f)
    val start = ((h - fadePx) / h).coerceIn(0f, 1f)
    val colors = ArrayList<Color>(FadeSteps + 2)
    val stops = ArrayList<Float>(FadeSteps + 2)
    colors += Color.Black
    stops += 0f
    for (i in 0..FadeSteps) {
        colors += Color.Black.copy(alpha = (strength * FadeCurve[i]).coerceIn(0f, 1f))
        stops += start + (1f - start) * i / FadeSteps
    }
    return colors to stops
}

/**
 * The header glass at full strength down to the header's own bottom edge, then easing to clear
 * across the strip below it. [edge] scales the strip: at rest it is 0, so the strip shows nothing.
 */
private class HeaderFadeMask(private val fadePx: Float, private val edge: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val (colors, stops) = fadeStops(size.height, fadePx, edge)
        return LinearGradientShader(
            from = Offset(0f, 0f),
            to = Offset(0f, size.height.coerceAtLeast(1f)),
            colors = colors,
            colorStops = stops,
        )
    }

    override fun equals(other: Any?): Boolean =
        other is HeaderFadeMask && other.fadePx == fadePx && other.edge == edge

    override fun hashCode(): Int = 31 * fadePx.hashCode() + edge.hashCode()
}

/**
 * How strong the blur is down the header: full over the bar itself, then easing to nothing across
 * the fading strip on the same eased curve as the wash, so the line where the glass ends can't
 * be seen.
 */
@Suppress("FunctionName")
private fun HeaderBlurFalloff(fadePx: Float): HazeProgressive = HazeProgressive.forShader { size ->
    val (colors, stops) = fadeStops(size.height, fadePx, 1f)
    LinearGradientShader(
        from = Offset(0f, 0f),
        to = Offset(0f, size.height.coerceAtLeast(1f)),
        colors = colors,
        colorStops = stops,
    )
}

/**
 * The surface for controls that float on the header: the same fill and rim as the floating nav
 * bar at the bottom, so the controls at the top and the bar at the bottom read as one set. The
 * fill is the bar's wash laid over the plain surface, which is how the bar looks over the plain
 * page, and it is solid, so the controls stand clear of whatever scrolls under the header.
 */
@Composable
private fun Modifier.glassControl(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = LocalRaindropExtras.current.dark
    // The wash and the rim are the ones rememberFrost and the bar use in FloatingNavBar.kt.
    val fill = lerp(colors.surface, colors.surfaceContainerHigh, if (dark) 0.58f else 0.5f)
    return this
        .clip(shape)
        .background(fill, shape)
        .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), shape)
}

/** The back arrow as a round glass button. */
@Composable
fun GlassBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.padding(start = 8.dp).glassControl(CircleShape), contentAlignment = Alignment.Center) {
        IconButton(onClick = onBack, modifier = Modifier.pressHaptic()) {
            Icon(Ph.ArrowLeft, contentDescription = "Back")
        }
    }
}

/**
 * A bar's action buttons grouped in one glass pill. With no visible buttons in it (a screen still
 * loading), the pill takes no space and draws nothing.
 */
@Composable
fun GlassActions(modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .padding(end = 8.dp)
            .glassControl(CircleShape)
            // The pill's inner margin, dropped entirely when the row has nothing to show.
            .layout { measurable, constraints ->
                val pad = 4.dp.roundToPx()
                val placeable = measurable.measure(constraints.offset(horizontal = -2 * pad))
                if (placeable.width == 0) {
                    layout(0, 0) {}
                } else {
                    layout(placeable.width + 2 * pad, placeable.height) { placeable.place(pad, 0) }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
    )
}

/**
 * The bar above a screen. The back arrow floats as a round glass button and the actions share a
 * glass pill; the title sits straight on the frost between them. Screens that carry their own
 * large title in the content show a small title only once the large one has scrolled away.
 */
@Composable
fun ScreenTopBar(
    title: String,
    scrolled: Boolean,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    // Pages that keep their title in the bar, beside the actions, all the time.
    pinnedTitle: Boolean = false,
) {
    val motion = MaterialTheme.motionScheme
    val lift by animateFloatAsState(if (scrolled) 1f else 0f, motion.defaultEffectsSpec(), label = "lift")
    val colors = MaterialTheme.colorScheme
    val frosted = LocalFrostedHeader.current
    TopAppBar(
        title = {
            if (pinnedTitle) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else AnimatedVisibility(
                visible = scrolled,
                enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 2 },
                exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it / 2 },
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            if (onBack != null) GlassBackButton(onBack)
        },
        actions = { GlassActions(actions = actions) },
        colors = TopAppBarDefaults.topAppBarColors(
            // Inside a frosted header the glass behind is the background.
            containerColor = if (frosted) Color.Transparent else lerp(colors.surface, colors.surfaceContainer, lift),
            scrolledContainerColor = if (frosted) Color.Transparent else colors.surfaceContainer,
            navigationIconContentColor = colors.onSurface,
            actionIconContentColor = colors.onSurface,
        ),
    )
}
