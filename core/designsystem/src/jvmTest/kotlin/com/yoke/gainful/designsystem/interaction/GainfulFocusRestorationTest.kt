package com.yoke.gainful.designsystem.interaction

import androidx.compose.ui.platform.WindowInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GainfulFocusRestorationTest {
    private class FakeWindowInfo : WindowInfo {
        override val isWindowFocused: Boolean = true
    }

    @Test
    fun restoresTheLastFocusedControl() {
        val window = FakeWindowInfo()
        val state = GainfulFocusRestoration(window)
        var restores = 0

        val owner = Any()
        state.onFocusEnter(owner, window) { restores++ }
        state.onFocusExit(owner, retainForReactivation = true)
        state.restoreFocus()

        assertEquals(1, restores)
    }

    @Test
    fun ignoresFocusFromAnotherWindow() {
        val window = FakeWindowInfo()
        val otherWindow = FakeWindowInfo()
        val state = GainfulFocusRestoration(window)
        var restores = 0

        state.onFocusEnter(Any(), otherWindow) { restores++ }
        state.restoreFocus()

        assertEquals(0, restores)
    }

    @Test
    fun reactivationKeepsTheRingOnlyForTheOriginalControlInItsWindow() {
        val window = FakeWindowInfo()
        val state = GainfulFocusRestoration(window)
        val owner = Any()
        state.onFocusEnter(owner, window) {}
        assertFalse(state.keepsKeyboardRingFor(window))

        state.rememberKeyboardRing()
        state.onFocusEnter(owner, window) {}
        assertTrue(state.keepsKeyboardRingFor(window))
        assertFalse(state.keepsKeyboardRingFor(FakeWindowInfo()))

        state.onFocusEnter(Any(), window) {}
        assertFalse(state.keepsKeyboardRingFor(window))
    }

    @Test
    fun focusExitClearsOnlyTheCurrentOwner() {
        val window = FakeWindowInfo()
        val state = GainfulFocusRestoration(window)
        val first = Any()
        val second = Any()
        var firstRestores = 0
        var secondRestores = 0

        state.onFocusEnter(first, window) { firstRestores++ }
        state.onFocusEnter(second, window) { secondRestores++ }
        state.onFocusExit(second, retainForReactivation = true)
        state.onFocusExit(first)
        state.restoreFocus()

        assertEquals(0, firstRestores)
        assertEquals(1, secondRestores)

        state.onFocusExit(second)
        state.restoreFocus()

        assertEquals(1, secondRestores)
    }
}
