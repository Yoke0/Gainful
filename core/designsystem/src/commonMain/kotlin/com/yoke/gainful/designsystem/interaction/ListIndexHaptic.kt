package com.yoke.gainful.designsystem.interaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Returns a callback that plays a light tick when a list index (slot) changes.
 *
 * The platform decides how the tick feels and whether it is enabled: on Android this delegates to
 * `View.performHapticFeedback`, which needs no VIBRATE permission and honours the system haptic
 * setting; iOS maps it to selection feedback; desktop is a no-op.
 */
@Composable
fun rememberListIndexHaptic(): () -> Unit {
    // Gestures and auto-scroll effects can retain this callback across provider changes.
    val hapticFeedback by rememberUpdatedState(LocalHapticFeedback.current)
    return remember {
        {
            hapticFeedback.performHapticFeedback(listIndexHapticType())
        }
    }
}

/** `SEGMENT_TICK` is available on Android 14+; older devices use supported feedback constants. */
internal expect fun listIndexHapticType(): HapticFeedbackType
