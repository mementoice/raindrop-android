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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow

/** True once the list has scrolled past its first item, where each screen keeps its large title. */
@Composable
fun LazyListState.rememberScrolledPastHeader(): State<Boolean> = remember(this) {
    derivedStateOf { firstVisibleItemIndex > 0 }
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
            containerColor = lerp(colors.surface, colors.surfaceContainer, lift),
            scrolledContainerColor = colors.surfaceContainer,
            navigationIconContentColor = colors.onSurfaceVariant,
            actionIconContentColor = colors.onSurfaceVariant,
        ),
    )
}
