package com.yoke.gainful.server.infra.task

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.slf4j.LoggerFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class PeriodicTaskTest {
    private val logger = LoggerFactory.getLogger(PeriodicTaskTest::class.java)

    @Test
    fun `runs after the initial delay and continues after a failure`() =
        runTest {
            var calls = 0
            backgroundScope.launchPeriodicTask(
                name = "test-task",
                interval = 1.seconds,
                logger = logger,
                initialDelay = 1.seconds,
            ) {
                calls++
                if (calls == 1) {
                    error("first iteration fails")
                }
            }

            advanceTimeBy(999.milliseconds)
            runCurrent()
            assertEquals(0, calls)

            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(1, calls)

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(2, calls)
        }

    @Test
    fun `stops after cancellation`() =
        runTest {
            var calls = 0
            val job =
                backgroundScope.launchPeriodicTask(
                    name = "cancelled-task",
                    interval = 1.seconds,
                    logger = logger,
                ) {
                    calls++
                }

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(1, calls)

            job.cancel()
            advanceTimeBy(3.seconds)
            runCurrent()
            assertEquals(1, calls)
        }

    @Test
    fun `rejects invalid intervals and delays`() =
        runTest {
            assertFailsWith<IllegalArgumentException> {
                backgroundScope.launchPeriodicTask(
                    name = "zero-interval",
                    interval = Duration.ZERO,
                    logger = logger,
                ) {}
            }
            assertFailsWith<IllegalArgumentException> {
                backgroundScope.launchPeriodicTask(
                    name = "negative-delay",
                    interval = 1.seconds,
                    initialDelay = (-1).seconds,
                    logger = logger,
                ) {}
            }
        }

    @Test
    fun `registry launches every registered task`() =
        runTest {
            val calls = mutableMapOf("first" to 0, "second" to 0)
            val registry =
                PeriodicTaskRegistry(
                    listOf(
                        PeriodicTask(name = "first", interval = 1.seconds) { calls["first"] = calls.getValue("first") + 1 },
                        PeriodicTask(name = "second", interval = 2.seconds) { calls["second"] = calls.getValue("second") + 1 },
                    ),
                )

            val jobs = registry.launchAll(backgroundScope, logger)
            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(mapOf("first" to 1, "second" to 0), calls)

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(mapOf("first" to 2, "second" to 1), calls)
            assertEquals(2, jobs.size)
        }

    @Test
    fun `registry rejects duplicate task names`() {
        assertFailsWith<IllegalArgumentException> {
            PeriodicTaskRegistry(
                listOf(
                    PeriodicTask(name = "same", interval = 1.seconds) {},
                    PeriodicTask(name = "same", interval = 2.seconds) {},
                ),
            )
        }
    }

    @Test
    fun `registry rejects invalid task configuration`() {
        assertFailsWith<IllegalArgumentException> {
            PeriodicTaskRegistry(
                listOf(PeriodicTask(name = " ", interval = 1.seconds) {}),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            PeriodicTaskRegistry(
                listOf(PeriodicTask(name = "zero-interval", interval = Duration.ZERO) {}),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            PeriodicTaskRegistry(
                listOf(
                    PeriodicTask(
                        name = "negative-delay",
                        interval = 1.seconds,
                        initialDelay = (-1).seconds,
                    ) {},
                ),
            )
        }
    }
}
