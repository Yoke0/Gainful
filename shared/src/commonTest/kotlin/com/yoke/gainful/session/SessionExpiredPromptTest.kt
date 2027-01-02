package com.yoke.gainful.session

import com.yoke.gainful.data.repository.AuthState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionExpiredPromptTest {
    @Test
    fun freshExpiryShowsPrompt() {
        assertTrue(
            shouldShowSessionExpiredPrompt(
                AuthState.Expired(lastUsername = "alice", sessionExpiredEventId = 1L),
                handledEventId = -1L,
            ),
        )
    }

    @Test
    fun handledExpiryDoesNotShowAgain() {
        assertFalse(
            shouldShowSessionExpiredPrompt(
                AuthState.Expired(sessionExpiredEventId = 1L),
                handledEventId = 1L,
            ),
        )
    }

    @Test
    fun laterExpiryShowsPromptAgain() {
        assertTrue(
            shouldShowSessionExpiredPrompt(
                AuthState.Expired(sessionExpiredEventId = 2L),
                handledEventId = 1L,
            ),
        )
    }

    @Test
    fun nonExpiredStatesDoNotShowPrompt() {
        assertFalse(shouldShowSessionExpiredPrompt(AuthState.LoggedOut, handledEventId = -1L))
        assertFalse(
            shouldShowSessionExpiredPrompt(
                AuthState.Authenticated(profile = null),
                handledEventId = -1L,
            ),
        )
    }
}
