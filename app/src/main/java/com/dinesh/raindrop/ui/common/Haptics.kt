package com.dinesh.raindrop.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * A light tick the moment a finger lands on a control, straight from the touch handler, so it
 * never waits for the finger to lift or for the screen to redraw.
 *
 * Only for controls that don't sit in a scrolling list: there a touch may turn into a scroll,
 * and those keep their tick on the click instead.
 */
@Composable
fun Modifier.pressHaptic(type: HapticFeedbackType = HapticFeedbackType.VirtualKey): Modifier {
    val haptics = LocalHapticFeedback.current
    return pointerInput(haptics, type) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            haptics.performHapticFeedback(type)
        }
    }
}

/** The on or off tick for a switch, by the state it's moving to. */
fun HapticFeedback.toggle(on: Boolean) =
    performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
