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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dinesh.raindrop.ui.common.pressHaptic
import com.dinesh.raindrop.ui.theme.LocalRaindropExtras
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
 * The bottom navigation: a floating, fully rounded, see-through pill of icon-only tabs, inset
 * from the edges, with a round Add button beside it. Content scrolls behind it.
 *
 * The selected tab sits on a soft accent pill that glides to the tab you pick. It starts moving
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalRaindropExtras.current.dark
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
                .background(colors.surfaceContainerHigh.copy(alpha = BarAlpha))
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape)
                .padding(BarPadding),
        ) {
            if (selectedIndex >= 0) {
                Box(
                    Modifier
                        .offset { IntOffset((position.value * SlotWidth.toPx()).roundToInt(), 0) }
                        .size(SlotWidth, BarHeight - BarPadding * 2)
                        .clip(CircleShape)
                        .background(colors.primary.copy(alpha = if (dark) 0.24f else 0.14f)),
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
                .background(colors.surfaceContainerHigh.copy(alpha = BarAlpha))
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

/** How see-through the bar is: enough to show rows passing behind, not enough to fight the icons. */
private const val BarAlpha = 0.74f

/** The pill's slide: quick, and settles without overshooting. */
private val Glide = spring<Float>(dampingRatio = 0.9f, stiffness = 520f)

@Composable
private fun NavSlot(item: NavBarItem, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) 0.86f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tabScale",
    )
    Box(
        Modifier
            .size(SlotWidth, BarHeight - BarPadding * 2)
            .clip(CircleShape)
            .then(if (selected) Modifier else Modifier.pressHaptic(HapticFeedbackType.SegmentTick))
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        )
    }
}
