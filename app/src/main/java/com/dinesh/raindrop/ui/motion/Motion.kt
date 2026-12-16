package com.dinesh.raindrop.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
 * Moving between screens. Going deeper, the new screen slides in a short way from the right and
 * fades in on top of the old one, which drifts left without fading. Going back is the mirror: the
 * screen you leave slides right and fades out on top, while the one underneath drifts back into
 * place fully drawn. Only one screen is ever see-through, so nothing flickers through a half-faded
 * gap, and a back gesture can scrub the same motion with a finger.
 *
 * Screen motion uses critically damped springs (no overshoot): a whole screen that bounces reads
 * as a stutter. Small things keep the Expressive scheme's lively springs. Tabs fade through.
 *
 * The NavHost's transition lambdas aren't composable, so the values are spelled out here.
 */

private fun <T> slide(visibilityThreshold: T? = null) =
    spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = visibilityThreshold)

private fun <T> fade() = spring<T>(dampingRatio = 1f, stiffness = 1200f)
private fun <T> quickFade() = spring<T>(dampingRatio = 1f, stiffness = 3000f)

/** How far a screen travels: a hint of direction, not a full push. */
private fun nearOffset(width: Int) = width / 8
private fun farOffset(width: Int) = width / 4

typealias Transitions<T> = AnimatedContentTransitionScope<NavBackStackEntry>.() -> T

/** Builds the four transitions, given a way to tell whether an entry is one of the bottom-bar tabs. */
class ScreenMotion(private val isTab: (NavBackStackEntry) -> Boolean) {
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.betweenTabs() =
        isTab(initialState) && isTab(targetState)

    val enter: Transitions<EnterTransition> = {
        if (betweenTabs()) {
            // A plain fade: scaling the whole screen redrew every layer and the glass over it on
            // each frame, which is what made tab changes stutter.
            fadeIn(fade())
        } else {
            slideInHorizontally(slide(IntOffset.VisibilityThreshold)) { farOffset(it) } + fadeIn(fade())
        }
    }

    val exit: Transitions<ExitTransition> = {
        if (betweenTabs()) {
            fadeOut(quickFade())
        } else {
            // Stays opaque under the incoming screen, which fades in over it.
            slideOutHorizontally(slide(IntOffset.VisibilityThreshold)) { -nearOffset(it) }
        }
    }

    val popEnter: Transitions<EnterTransition> = {
        if (betweenTabs()) {
            fadeIn(fade())
        } else {
            // Already fully drawn underneath; it only drifts back into place.
            slideInHorizontally(slide(IntOffset.VisibilityThreshold)) { -nearOffset(it) }
        }
    }

    val popExit: Transitions<ExitTransition> = {
        if (betweenTabs()) {
            fadeOut(quickFade())
        } else {
            slideOutHorizontally(slide(IntOffset.VisibilityThreshold)) { farOffset(it) } + fadeOut(fade())
        }
    }

    val predictivePopEnter: GestureTransitions<EnterTransition> = {
        if (betweenTabs()) {
            fadeIn(gesture())
        } else {
            slideInHorizontally(gesture()) { -nearOffset(it) }
        }
    }

    val predictivePopExit: GestureTransitions<ExitTransition> = {
        if (betweenTabs()) {
            fadeOut(gesture())
        } else {
            slideOutHorizontally(gesture()) { farOffset(it) } + fadeOut(gesture())
        }
    }
}

/**
 * The back gesture's versions of [ScreenMotion.popEnter] and [ScreenMotion.popExit]. The gesture
 * seeks through these as the finger moves, so they run on time, not springs: progress maps
 * straight onto the motion, and once the finger lifts the rest plays out at once instead of
 * waiting for a spring to settle.
 */
private const val GestureMillis = 300

private fun <T> gesture() = tween<T>(GestureMillis, easing = LinearEasing)

typealias GestureTransitions<T> = AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> T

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
