package com.yoke.gainful.network

import com.yoke.gainful.ksafe.TokenStorage
import com.yoke.gainful.network.server.DefaultSessionTokens
import com.yoke.gainful.network.server.SessionTokenPair
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultSessionTokensTest {
    @Test
    fun `pending tokens stay invisible to the committed token view`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)

            assertFalse(tokens.hasPendingTokens)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("stored-access", tokens.accessToken)
            assertEquals("stored-refresh", tokens.refreshToken)
            assertEquals("stored-access", persistent.accessToken)
            assertEquals("stored-refresh", persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
        }

    @Test
    fun `savePendingTokens works without a stored session`() =
        runTest {
            val persistent = FakeTokenStorage()
            val tokens = DefaultSessionTokens(persistent)

            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
        }

    @Test
    fun `saveTokens does not touch storage or pending tokens while a session is staged`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            tokens.saveTokens("rotated-access", "rotated-refresh")

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertEquals("stored-access", tokens.accessToken)
            assertEquals("stored-refresh", tokens.refreshToken)
            assertEquals("stored-access", persistent.accessToken)
            assertEquals("stored-refresh", persistent.refreshToken)
            assertEquals(0, persistent.saveCalls)
        }

    @Test
    fun `saveTokens persists directly when no session is staged`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)

            tokens.saveTokens("rotated-access", "rotated-refresh")

            assertFalse(tokens.hasPendingTokens)
            assertEquals("rotated-access", tokens.accessToken)
            assertEquals("rotated-refresh", tokens.refreshToken)
            assertEquals("rotated-access", persistent.accessToken)
            assertEquals("rotated-refresh", persistent.refreshToken)
            assertEquals(1, persistent.saveCalls)
        }

    @Test
    fun `commitPendingTokens persists staged tokens and then clears pending`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            tokens.commitPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.accessToken)
            assertEquals("pending-refresh", tokens.refreshToken)
            assertEquals("pending-access", persistent.accessToken)
            assertEquals("pending-refresh", persistent.refreshToken)
            assertEquals(1, persistent.saveCalls)
        }

    @Test
    fun `commitPendingTokens without staged tokens does not touch storage`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)

            tokens.commitPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("stored-access", tokens.accessToken)
            assertEquals("stored-refresh", tokens.refreshToken)
            assertEquals(0, persistent.saveCalls)
        }

    @Test
    fun `commit failure keeps pending tokens staged`() =
        runTest {
            val tokens = DefaultSessionTokens(FailingTokenStorage())

            tokens.savePendingTokens("pending-access", "pending-refresh")
            assertFailsWith<IllegalStateException> { tokens.commitPendingTokens() }

            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
        }

    @Test
    fun `discardPendingTokens drops only the staged session`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            tokens.discardPendingTokens()

            assertFalse(tokens.hasPendingTokens)
            assertEquals("stored-access", tokens.accessToken)
            assertEquals("stored-refresh", tokens.refreshToken)
            assertEquals("stored-access", persistent.accessToken)
            assertEquals("stored-refresh", persistent.refreshToken)
            assertEquals(0, persistent.clearCalls)
        }

    @Test
    fun `clearTokens clears both staged and persistent tokens`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            tokens.clearTokens()

            assertFalse(tokens.hasPendingTokens)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertEquals(1, persistent.clearCalls)
        }

    @Test
    fun `clearTokens still drops pending tokens when persistent cleanup fails`() =
        runTest {
            val tokens = DefaultSessionTokens(FailingTokenStorage())
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertFailsWith<IllegalStateException> { tokens.clearTokens() }

            assertFalse(tokens.hasPendingTokens)
            assertNull(tokens.accessToken)
            assertNull(tokens.refreshToken)
        }

    @Test
    fun `rotateTokens applies only when the expected refresh token is current`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)

            assertFalse(tokens.rotateTokens("other-refresh", "new-access", "new-refresh"))
            assertEquals("old-access", persistent.accessToken)
            assertEquals("old-refresh", persistent.refreshToken)

            assertTrue(tokens.rotateTokens("old-refresh", "new-access", "new-refresh"))
            assertEquals("new-access", persistent.accessToken)
            assertEquals("new-refresh", persistent.refreshToken)
        }

    @Test
    fun `rotateTokens persists the committed session while another session is staged`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertTrue(tokens.rotateTokens("old-refresh", "new-access", "new-refresh"))

            assertEquals("new-access", persistent.accessToken)
            assertEquals("new-refresh", persistent.refreshToken)
            assertEquals("pending-access", tokens.pendingAccessToken)
            assertTrue(tokens.hasPendingTokens)
        }

    @Test
    fun `clearCommittedTokensIfCurrent clears only matching committed tokens`() =
        runTest {
            val persistent = FakeTokenStorage("old-access", "old-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertFalse(tokens.clearCommittedTokensIfCurrent("other-refresh"))
            assertEquals("old-access", persistent.accessToken)

            assertTrue(tokens.clearCommittedTokensIfCurrent("old-refresh"))
            assertNull(persistent.accessToken)
            assertNull(persistent.refreshToken)
            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
        }

    @Test
    fun `clearCommittedTokensIfCurrent does not clear a newer staged session`() =
        runTest {
            val tokens = DefaultSessionTokens(FakeTokenStorage())
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertFalse(tokens.clearCommittedTokensIfCurrent("old-refresh"))
            assertTrue(tokens.hasPendingTokens)
            assertEquals("pending-access", tokens.pendingAccessToken)
        }

    @Test
    fun `currentTokens returns the committed pair atomically`() =
        runTest {
            val persistent = FakeTokenStorage("stored-access", "stored-refresh")
            val tokens = DefaultSessionTokens(persistent)
            tokens.savePendingTokens("pending-access", "pending-refresh")

            assertEquals(
                SessionTokenPair("stored-access", "stored-refresh"),
                tokens.currentTokens(),
            )
        }

    private class FailingTokenStorage : TokenStorage {
        override val accessToken: String? = null
        override val refreshToken: String? = null

        override suspend fun saveTokens(
            accessToken: String,
            refreshToken: String,
        ) {
            error("persistent storage unavailable")
        }

        override suspend fun clearTokens() {
            error("persistent storage unavailable")
        }
    }
}
