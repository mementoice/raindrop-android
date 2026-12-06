package com.dinesh.raindrop.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry

/*
 * Material 3 Expressive motion for moving between screens: springs instead of fixed durations,
 * so a transition that starts mid-gesture keeps its momentum and settles naturally. Shared axis X
 * for going deeper and coming back, fade through for switching tabs, and a shared element that
 * carries a bookmark's cover from its row into the detail screen.
 *
 * The NavHost's transition lambdas aren't composable, so the springs repeat the Expressive
 * scheme's values: spatial (0.8 damping, 380 stiffness; a small, lively overshoot) for movement,
 * effects (no bounce) for fades and scale.
 */

private fun <T> spatial(visibilityThreshold: T? = null) =
    spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = visibilityThreshold)

private fun <T> effects() = spring<T>(dampingRatio = 1f, stiffness = 1600f)
private fun <T> fastEffects() = spring<T>(dampingRatio = 1f, stiffness = 3800f)

private fun axisOffset(width: Int) = width / 10

typealias Transitions<T> = AnimatedContentTransitionScope<NavBackStackEntry>.() -> T

/** Builds the four transitions, given a way to tell whether an entry is one of the bottom-bar tabs. */
class ScreenMotion(private val isTab: (NavBackStackEntry) -> Boolean) {
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
        isTab(initialState) && isTab(targetState)

    val enter: Transitions<EnterTransition> = {
        if (betweenTabs()) {
            fadeIn(effects()) + scaleIn(spatial(), initialScale = 0.94f)
        } else {
            slideInHorizontally(spatial(IntOffset.VisibilityThreshold)) { axisOffset(it) } + fadeIn(effects())
        }
    }

    val exit: Transitions<ExitTransition> = {
        if (betweenTabs()) {
            fadeOut(fastEffects())
        } else {
            slideOutHorizontally(spatial(IntOffset.VisibilityThreshold)) { -axisOffset(it) } + fadeOut(fastEffects())
        }
    }

    val popEnter: Transitions<EnterTransition> = {
        slideInHorizontally(spatial(IntOffset.VisibilityThreshold)) { -axisOffset(it) } + fadeIn(effects())
    }

    val popExit: Transitions<ExitTransition> = {
        slideOutHorizontally(spatial(IntOffset.VisibilityThreshold)) { axisOffset(it) } + fadeOut(fastEffects())
    }
}

/** The SharedTransitionLayout around the NavHost, when there is one. */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The current destination's enter/exit scope, provided by each NavHost destination. */
val LocalNavAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Marks a bookmark's cover so it travels between the list row and the detail screen. Outside a
 * NavHost (the share sheet, previews) it does nothing.
 */
@Composable
fun Modifier.sharedCover(bookmarkId: Long, cornerRadius: Dp): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sharedCover.sharedElement(
            sharedContentState = rememberSharedContentState(key = "cover-$bookmarkId"),
            animatedVisibilityScope = animated,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(cornerRadius)),
        )
    }
}
