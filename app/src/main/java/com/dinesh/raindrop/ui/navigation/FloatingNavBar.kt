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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.HazePerformanceMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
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
 * The selected tab sits on a tinted accent pill with a fine accent outline that glides to the tab
 * you pick, stretching a little along the way as it picks up speed. A tab has no press animation
 * of its own: tapping one only slides the pill. Each tab ticks as the finger lands, not when it
 * lifts.
 *
 * The slide starts on the first frame after the next screen has been built, not on the tap. That
 * build is the one long frame of a tab change; a slide already under way would lose a step to it
 * and visibly jump, while one that starts after it runs every frame. The slide and the stretch
 * run in the layout phase (a layout lambda), so moving the pill never recomposes the bar.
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
    val position = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    // Taps, back navigation and restored state all move the pill from here, once the screen they
    // lead to is in place.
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
                        .layout { measurable, _ ->
                            val slot = SlotWidth.toPx()
                            // Velocity is in tabs per second; the pill grows with it, centred on
                            // where it is, and is back to one tab wide as it comes to rest.
                            val stretch = (abs(position.velocity) * slot * 0.035f).coerceAtMost(slot * 0.28f)
                            val width = (slot + stretch).roundToInt()
                            val height = (BarHeight - BarPadding * 2).roundToPx()
                            val placeable = measurable.measure(Constraints.fixed(width, height))
                            // Kept inside the row of tabs, so the stretch never reaches the bar's rim.
                            val left = (position.value * slot - stretch / 2f).coerceIn(0f, items.size * slot - width)
                            layout(slot.roundToInt(), height) { placeable.place(left.roundToInt(), 0) }
                        }
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = if (dark) 0.32f else 0.22f))
                        .border(1.dp, colors.primary.copy(alpha = if (dark) 0.56f else 0.44f), CircleShape),
                )
            }
            Row(Modifier.selectableGroup()) {
                items.forEachIndexed { index, item ->
                    NavSlot(
                        item = item,
                        selected = index == selectedIndex,
                        onClick = { onSelect(index) },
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
        // Blurred from a half-size copy: a 22dp blur looks the same, at a quarter of the work.
        Modifier.hazeBlur(input = HazeInput.Sources(state), style = style, performanceMode = HazePerformanceMode.Performance)
    }
}

/** The pill's slide: quick, and settles without a visible overshoot. */
private val Glide = spring<Float>(dampingRatio = 0.86f, stiffness = 460f)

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
