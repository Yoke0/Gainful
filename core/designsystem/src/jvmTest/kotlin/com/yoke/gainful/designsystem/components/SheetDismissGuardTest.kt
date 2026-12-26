package com.yoke.gainful.designsystem.components

import kotlin.test.Test
import kotlin.test.assertEquals

class SheetDismissGuardTest {
    @Test
    fun repeatedRequestsInvokeTheCallbackOnce() {
        val guard = SheetDismissGuard()
        var dismissals = 0
        val onDismiss: () -> Unit = { dismissals++ }

        guard.requestDismiss(enabled = true, onDismiss = onDismiss)
        guard.requestDismiss(enabled = true, onDismiss = onDismiss)

        assertEquals(1, dismissals)
    }

    @Test
    fun disabledRequestDoesNotConsumeTheDismissal() {
        val guard = SheetDismissGuard()
        var dismissals = 0
        val onDismiss: () -> Unit = { dismissals++ }

        guard.requestDismiss(enabled = false, onDismiss = onDismiss)
        guard.requestDismiss(enabled = true, onDismiss = onDismiss)

        assertEquals(1, dismissals)
    }
}
