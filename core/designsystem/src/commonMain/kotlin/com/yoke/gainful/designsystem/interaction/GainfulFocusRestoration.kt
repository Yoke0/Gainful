package com.yoke.gainful.designsystem.interaction

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo

/**
 * Remembers the last keyboard-focused control and restores focus when the window regains focus.
 *
 * Compose Desktop releases focus when its window loses focus. Native desktop apps keep the focused
 * control and show its focus ring again when the window is reactivated, so the shared interaction
 * modifiers report focus changes to this host. Pass [enabled] as false on platforms whose focus
 * behavior should stay unchanged. Attach the supplied modifier to the existing window content root
 * to observe focus taken by controls outside the shared modifiers, including text fields.
 */
@Composable
fun GainfulFocusRestorationHost(
    enabled: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    if (!enabled) {
        content(Modifier)
        return
    }

    val windowInfo = LocalWindowInfo.current
    val restoration = remember(windowInfo) { GainfulFocusRestoration(windowInfo) }
    val inputModeManager = LocalInputModeManager.current
    val windowFocused = windowInfo.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (windowFocused) {
            restoration.restoreFocus()
        } else if (inputModeManager.inputMode == InputMode.Keyboard) {
            restoration.rememberKeyboardRing()
        }
    }
    CompositionLocalProvider(LocalGainfulFocusRestoration provides restoration) {
        content(Modifier.onFocusChanged { restoration.contentHasFocus = it.hasFocus }.focusGroup())
    }
}

@Stable
internal class GainfulFocusRestoration(
    private val windowInfo: WindowInfo,
) {
    private var focusedOwner: Any? = null
    private var restore: (() -> Unit)? = null
    private var awaitingReactivation = false
    var contentHasFocus = false
    private var keepKeyboardRing by mutableStateOf(false)

    // A mouse click used to activate the window changes Compose's input mode, not the
    // origin of the existing focus. Keep its ring until focus moves to a different control.
    fun rememberKeyboardRing() {
        keepKeyboardRing = focusedOwner != null
    }

    fun keepsKeyboardRingFor(ownerWindowInfo: WindowInfo): Boolean = ownerWindowInfo === windowInfo && keepKeyboardRing

    fun onFocusEnter(
        owner: Any,
        ownerWindowInfo: WindowInfo,
        restoreFocus: () -> Unit,
    ) {
        if (ownerWindowInfo !== windowInfo) return
        if (focusedOwner !== owner) keepKeyboardRing = false
        focusedOwner = owner
        restore = restoreFocus
        awaitingReactivation = false
    }

    fun onFocusExit(owner: Any, retainForReactivation: Boolean = false) {
        if (focusedOwner !== owner) return
        awaitingReactivation = retainForReactivation
        if (awaitingReactivation) return
        keepKeyboardRing = false
        focusedOwner = null
        restore = null
    }

    fun restoreFocus() {
        if (!awaitingReactivation) return
        // A click used to reactivate the window may already have focused a text field.
        // Consume the old target even in that case so a later activation cannot resurrect it.
        if (!contentHasFocus) restore?.invoke()
        if (awaitingReactivation) focusedOwner?.let { onFocusExit(it) }
    }
}

internal val LocalGainfulFocusRestoration =
    staticCompositionLocalOf<GainfulFocusRestoration?> { null }
