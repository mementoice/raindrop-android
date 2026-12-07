package com.dinesh.raindrop.ui.navigation

import com.dinesh.raindrop.ui.icons.Ph
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Immutable
data class NavBarItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val BarHeight = 60.dp
private val BarPadding = 5.dp
private val SlotWidth = 84.dp
private val BarBottomGap = 12.dp

/**
 * How far a tab screen's list must reach past the bottom of the screen, above the system
 * navigation bar, so its last row can scroll clear of the floating bar.
 */
val FloatingBarClearance = BarHeight + BarBottomGap + 16.dp

/** [FloatingBarClearance] on the tab screens, 0 elsewhere. */
val LocalFloatingBarClearance = staticCompositionLocalOf { 0.dp }

/**
 * The bottom navigation: a floating, fully rounded pill of icon-only tabs, inset from the edges,
 * with a round Add button beside it. Content scrolls behind it, frosted: the bar blurs what passes
 * under it (Android 12 and later; older phones get a near-solid tint instead).
 *
 * The selected tab sits on a soft accent pill with a fine accent outline that glides to the tab
 * you pick. A tab has no press animation of its own: tapping one only slides the pill. It starts moving
 * the moment the tab is tapped, before the next screen is built, on a spring with no bounce, and
 * the slide runs in the layout phase (an offset lambda), so moving it never recomposes the bar.
 * Each tab ticks as the finger lands, not when it lifts.
 */
@Composable
fun FloatingNavBar(
    items: List<NavBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalRaindropExtras.current.dark
    val frost = rememberFrost(hazeState, colors.surface, colors.surfaceContainerHigh, dark)
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    // Back navigation and restored state move the pill too; a tap has already sent it on its way.
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0 && position.targetValue != selectedIndex.toFloat()) {
            position.animateTo(selectedIndex.toFloat(), Glide)
        }
    }

    Row(
        modifier
            .navigationBarsPadding()
            .padding(bottom = BarBottomGap),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .height(BarHeight)
                .clip(CircleShape)
                .then(frost)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape)
                .padding(BarPadding),
        ) {
            if (selectedIndex >= 0) {
                Box(
                    Modifier
                        .offset { IntOffset((position.value * SlotWidth.toPx()).roundToInt(), 0) }
                        .size(SlotWidth, BarHeight - BarPadding * 2)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = if (dark) 0.24f else 0.14f))
                        .border(1.dp, colors.primary.copy(alpha = if (dark) 0.5f else 0.38f), CircleShape),
                )
            }
            Row(Modifier.selectableGroup()) {
                items.forEachIndexed { index, item ->
                    NavSlot(
                        item = item,
                        selected = index == selectedIndex,
                        onClick = {
                            if (index != selectedIndex) {
                                scope.launch { position.animateTo(index.toFloat(), Glide) }
                            }
                            onSelect(index)
                        },
                    )
                }
            }
        }

        val addInteraction = remember { MutableInteractionSource() }
        val addPressed by addInteraction.collectIsPressedAsState()
        val addScale = animateFloatAsState(
            if (addPressed) 0.88f else 1f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "addScale",
        )
        Box(
            Modifier
                .size(BarHeight)
                .graphicsLayer {
                    scaleX = addScale.value
                    scaleY = addScale.value
                }
                .clip(CircleShape)
                .then(frost)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape)
                .pressHaptic(HapticFeedbackType.Confirm)
                .clickable(
                    interactionSource = addInteraction,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onAdd,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ph.Plus, contentDescription = "Add bookmark", tint = colors.primary)
        }
    }
}

/**
 * The frosted glass behind the bar and the Add button: what scrolls under them, blurred, under a
 * thin wash of the bar's colour so the icons stay readable over busy covers. Remembered, because
 * a Haze style compares by identity.
 */
@Composable
private fun rememberFrost(state: HazeState, surface: Color, container: Color, dark: Boolean): Modifier {
    val style = remember(surface, container, dark) {
        HazeBlurStyle {
            blurRadius(22.dp)
            backgroundColor(surface)
            colorEffects(listOf(HazeColorEffect.tint(container.copy(alpha = if (dark) 0.58f else 0.5f))))
            fallbackColorEffect(HazeColorEffect.tint(container.copy(alpha = 0.94f)))
            noiseFactor(0.08f)
        }
    }
    return remember(state, style) {
        Modifier.hazeBlur(input = HazeInput.Sources(state), style = style)
    }
}

/** The pill's slide: quick, and settles without overshooting. */
private val Glide = spring<Float>(dampingRatio = 0.9f, stiffness = 520f)

@Composable
private fun NavSlot(item: NavBarItem, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(SlotWidth, BarHeight - BarPadding * 2)
            .then(if (selected) Modifier else Modifier.pressHaptic(HapticFeedbackType.SegmentTick))
            // No ripple and no shrink: the gliding pill is the only response to a tap.
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
        )
    }
}
