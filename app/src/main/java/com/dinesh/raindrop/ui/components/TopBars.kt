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
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** True once the list has scrolled past its first item, where each screen keeps its large title. */
@Composable
fun LazyListState.rememberScrolledPastHeader(): State<Boolean> = remember(this) {
    derivedStateOf { firstVisibleItemIndex > 0 }
}

/** True inside [FrostedHeader]: the bars there leave their background to the frost. */
private val LocalFrostedHeader = staticCompositionLocalOf { false }

/**
 * The top of a screen as frosted glass, the same glass as the floating nav bar: the list scrolls
 * on underneath it and shows through, blurred. Give the screen's scrolling content
 * `Modifier.hazeSource(hazeState)` and pad its top by the Scaffold's top padding, so it starts
 * below the header but can run up behind it.
 *
 * At the top of the list the header is the plain page colour, as before; once the list has
 * scrolled under it, the nav bar's tint fades in on top of the blur. Android 12 and later blur;
 * older phones get a near-solid tint instead.
 */
@Composable
fun FrostedHeader(
    hazeState: HazeState,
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
    // Remembered, because a Haze style compares by identity. It reads the lift as it animates, so
    // the tint fades without recomposing anything.
    val style = remember(surface, container, dark, lift) {
        HazeBlurStyle {
            val l = lift.value
            blurRadius(22.dp)
            backgroundColor(surface)
            colorEffects(listOf(HazeColorEffect.tint(container.copy(alpha = (if (dark) 0.58f else 0.5f) * l))))
            fallbackColorEffect(HazeColorEffect.tint(lerp(surface, container, l).copy(alpha = 0.96f)))
            noiseFactor(0.08f * l)
        }
    }
    Column(modifier.fillMaxWidth().hazeBlur(input = HazeInput.Sources(hazeState), style = style)) {
        CompositionLocalProvider(LocalFrostedHeader provides true) { content() }
    }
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
