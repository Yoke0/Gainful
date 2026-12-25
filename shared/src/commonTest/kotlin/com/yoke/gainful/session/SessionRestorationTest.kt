package com.yoke.gainful.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame

class SessionRestorationTest {
    @Test
    fun restoreFailureFallsBackToLocalMode() =
        runTest {
            val calls = mutableListOf<String>()
            restoreSession(
                restoreAccount = {
                    calls += "restore"
                    error("Account unavailable")
                },
                ensureLocalMode = { calls += "local" },
            )
            assertEquals(listOf("restore", "local"), calls)
        }

    @Test
    fun cancelledFallbackDoesNotCompleteRestoration() =
        runTest {
            val cancelled = CancellationException("Local fallback cancelled")
            val failure =
                assertFailsWith<CancellationException> {
                    restoreSession(
                        restoreAccount = { error("Account unavailable") },
                        ensureLocalMode = { throw cancelled },
                    )
                }
            assertSame(cancelled, failure)
        }

    @Test
    fun completedFallbackDoesNotMarkACancelledHostReady() =
        runTest {
            var ready = false
            launch {
                restoreSession(
                    restoreAccount = { error("Account unavailable") },
                    ensureLocalMode = { cancel() },
                )
                ready = true
            }.join()
            assertFalse(ready)
        }
}
