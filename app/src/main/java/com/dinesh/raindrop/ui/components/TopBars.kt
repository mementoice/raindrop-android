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
 * The top of a screen as frosted glass, the same glass as the floating nav bar: the list scrolls
 * on underneath it and shows through, blurred. Give the screen's scrolling content
 * `Modifier.frostSource(frost)` and pad its top by the Scaffold's top padding, so it starts
 * below the header but can run up behind it.
 *
 * At the top of the list the header is the plain page colour, as before; once the list has
 * scrolled under it, the nav bar's tint fades in on top of the blur. Android 12 and later blur;
 * older phones get a near-solid tint instead.
 *
 * The glass doesn't stop at a hard line: it runs [HeaderFade] past the header's bottom edge and
 * thins out to clear there. That strip takes no layout space (the screen's content padding is
 * the header without it) and catches no touches, and it only shows once something has scrolled
 * under the header, so at rest the first row sits exactly where it did.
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
    val container = colors.surfaceContainerHigh
    val fadePx = with(LocalDensity.current) { HeaderFade.toPx() }
    // Remembered, because a Haze style compares by identity. It reads the lift as it animates, so
    // the tint and the fading edge come in without recomposing anything.
    val style = remember(surface, container, dark, lift, fadePx) {
        HazeBlurStyle {
            val l = lift.value
            blurRadius(22.dp)
            backgroundColor(surface)
            colorEffects(listOf(HazeColorEffect.tint(container.copy(alpha = (if (dark) 0.58f else 0.5f) * l))))
            fallbackColorEffect(HazeColorEffect.tint(lerp(surface, container, l).copy(alpha = 0.96f)))
            noiseFactor(0.08f * l)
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
            .hazeBlur(input = HazeInput.Sources(frost.state, selection = frost.selection), style = style),
    ) {
        CompositionLocalProvider(LocalFrostedHeader provides true) { content() }
        Spacer(Modifier.height(HeaderFade))
    }
}

/** How far the header's glass runs past its bottom edge, thinning out to clear. */
private val HeaderFade = 20.dp

/**
 * The header glass at full strength down to the header's own bottom edge, then fading from
 * [edge] to clear over the last [fadePx]. At rest [edge] is 0, so the strip shows nothing.
 */
private class HeaderFadeMask(private val fadePx: Float, private val edge: Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val height = size.height.coerceAtLeast(1f)
        val start = ((height - fadePx) / height).coerceIn(0f, 1f)
        return LinearGradientShader(
            from = Offset(0f, 0f),
            to = Offset(0f, height),
            colors = listOf(Color.Black, Color.Black, Color.Black.copy(alpha = edge), Color.Transparent),
            colorStops = listOf(0f, start, start, 1f),
        )
    }

    override fun equals(other: Any?): Boolean =
        other is HeaderFadeMask && other.fadePx == fadePx && other.edge == edge

    override fun hashCode(): Int = 31 * fadePx.hashCode() + edge.hashCode()
}

/**
 * The bar above screens that carry their own large title in the content. The small
 * title fades in once the large one has scrolled away, and the bar lifts onto a container tone.
 */
@Composable
fun ScreenTopBar(
    title: String,
    scrolled: Boolean,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    // The home screen keeps its page title in the bar, beside the actions, all the time.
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
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.pressHaptic()) {
                    Icon(Ph.ArrowLeft, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            // Inside a frosted header the glass behind is the background.
            containerColor = if (frosted) Color.Transparent else lerp(colors.surface, colors.surfaceContainer, lift),
            scrolledContainerColor = if (frosted) Color.Transparent else colors.surfaceContainer,
            navigationIconContentColor = colors.onSurfaceVariant,
            actionIconContentColor = colors.onSurfaceVariant,
        ),
    )
}
