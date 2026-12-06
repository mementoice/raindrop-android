package com.dinesh.raindrop.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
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
import androidx.navigation.NavBackStackEntry

/*
 * Material 3 motion for moving between screens: shared axis X for going deeper and coming back,
 * fade through for switching tabs, and a shared element that carries a bookmark's cover from its
 * row into the detail screen.
 */

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

private const val AXIS_MS = 350
private fun axisOffset(width: Int) = width / 10

typealias Transitions<T> = AnimatedContentTransitionScope<NavBackStackEntry>.() -> T

/** Builds the four transitions, given a way to tell whether an entry is one of the bottom-bar tabs. */
class ScreenMotion(private val isTab: (NavBackStackEntry) -> Boolean) {
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
        isTab(initialState) && isTab(targetState)

    val enter: Transitions<EnterTransition> = {
        if (betweenTabs()) {
            fadeIn(tween(210, delayMillis = 90, easing = EmphasizedDecelerate)) +
                scaleIn(tween(210, delayMillis = 90, easing = EmphasizedDecelerate), initialScale = 0.96f)
        } else {
            slideInHorizontally(tween(AXIS_MS, easing = Emphasized)) { axisOffset(it) } +
                fadeIn(tween(210, delayMillis = 60, easing = EmphasizedDecelerate))
        }
    }

    val exit: Transitions<ExitTransition> = {
        if (betweenTabs()) {
            fadeOut(tween(90, easing = EmphasizedAccelerate))
        } else {
            slideOutHorizontally(tween(AXIS_MS, easing = Emphasized)) { -axisOffset(it) } +
                fadeOut(tween(90, easing = EmphasizedAccelerate))
        }
    }

    val popEnter: Transitions<EnterTransition> = {
        slideInHorizontally(tween(AXIS_MS, easing = Emphasized)) { -axisOffset(it) } +
            fadeIn(tween(210, delayMillis = 60, easing = EmphasizedDecelerate))
    }

    val popExit: Transitions<ExitTransition> = {
        slideOutHorizontally(tween(AXIS_MS, easing = Emphasized)) { axisOffset(it) } +
            fadeOut(tween(90, easing = EmphasizedAccelerate))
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
