package com.yoke.gainful.designsystem.interaction

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GainfulInteractionTest {
    @Test
    fun idleHasNoStateLayer() {
        assertEquals(0f, gainfulStateLayerAlpha(pressed = false, hovered = false, focused = false, showFocusRing = false))
    }

    @Test
    fun hoverUsesHoverAlpha() {
        assertEquals(
            GainfulInteractionTokens.HOVER_ALPHA,
            gainfulStateLayerAlpha(pressed = false, hovered = true, focused = false, showFocusRing = false),
        )
    }

    @Test
    fun pressedTakesPrecedenceOverHoverAndFocus() {
        assertEquals(
            GainfulInteractionTokens.PRESS_ALPHA,
            gainfulStateLayerAlpha(pressed = true, hovered = true, focused = true, showFocusRing = true),
        )
    }

    @Test
    fun keyboardFocusUsesFocusAlpha() {
        assertEquals(
            GainfulInteractionTokens.FOCUS_ALPHA,
            gainfulStateLayerAlpha(pressed = false, hovered = false, focused = true, showFocusRing = true),
        )
    }

    @Test
    fun focusWithoutKeyboardInputHasNoStateLayer() {
        assertEquals(
            0f,
            gainfulStateLayerAlpha(pressed = false, hovered = false, focused = true, showFocusRing = false),
        )
    }

    @Test
    fun focusRingRequiresKeyboardInputAndFocus() {
        assertFalse(gainfulFocusRingVisible(showFocusRing = false, focused = true))
        assertFalse(gainfulFocusRingVisible(showFocusRing = true, focused = false))
        assertTrue(gainfulFocusRingVisible(showFocusRing = true, focused = true))
    }
}
