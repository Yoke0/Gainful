package com.yoke.gainful.session

import com.yoke.gainful.data.account.LOCAL_ACCOUNT_ID
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.model.UserProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppSessionStateTest {
    private val profile = UserProfile(id = "active", username = "user", email = "user@example.com")
    private val authenticated = AuthState.Authenticated(profile = profile, sessionEpoch = 7L)

    @Test
    fun syncWaitsForBothRestorationAndSplashCompletion() {
        for (ready in listOf(false, true)) {
            for (finished in listOf(false, true)) {
                val state = resolveAppSession(authenticated, profile.id, ready, finished)
                assertEquals(!(ready && finished), state.showSplash)
                assertEquals(ready && finished, state.periodicSyncEnabled)
                assertEquals(7L, state.sessionKey)
                assertEquals(SessionContent.Account(7L), state.content)
            }
        }
    }

    @Test
    fun authenticatedSessionWithMissingProfileUsesRetryEvenInLocalScope() {
        val auth = authenticated.copy(profile = null, profileSync = ProfileSyncState.Refreshing)
        val state = resolveAppSession(auth, LOCAL_ACCOUNT_ID, sessionReady = true, splashFinished = true)
        assertEquals(7L, state.sessionKey)
        assertEquals(SessionContent.ProfileRetry(ProfileSyncState.Refreshing), state.content)
        assertFalse(state.periodicSyncEnabled)
    }

    @Test
    fun authenticatedSessionWithMismatchedScopeWaitsWithoutDroppingItsEpoch() {
        for (scope in listOf(null, LOCAL_ACCOUNT_ID, "previous")) {
            val state = resolveAppSession(authenticated, scope, sessionReady = true, splashFinished = true)
            assertEquals(7L, state.sessionKey)
            assertEquals(SessionContent.Loading, state.content)
            assertFalse(state.periodicSyncEnabled)
        }
        val next = authenticated.copy(sessionEpoch = 8L)
        val state = resolveAppSession(next, profile.id, sessionReady = true, splashFinished = true)
        assertEquals(8L, state.sessionKey)
        assertEquals(SessionContent.Account(8L), state.content)
        assertTrue(state.periodicSyncEnabled)
    }

    @Test
    fun signedOutAndExpiredSessionsOnlyOpenNavigationInLocalScope() {
        for (auth in listOf(AuthState.LoggedOut, AuthState.Expired())) {
            for (scope in listOf(null, profile.id)) {
                val state = resolveAppSession(auth, scope, sessionReady = true, splashFinished = true)
                assertNull(state.sessionKey)
                assertEquals(SessionContent.Loading, state.content)
                assertFalse(state.periodicSyncEnabled)
            }
            val local = resolveAppSession(auth, LOCAL_ACCOUNT_ID, sessionReady = true, splashFinished = true)
            assertEquals(-1L, local.sessionKey)
            assertEquals(SessionContent.Local, local.content)
            assertFalse(local.periodicSyncEnabled)
        }
    }
}
