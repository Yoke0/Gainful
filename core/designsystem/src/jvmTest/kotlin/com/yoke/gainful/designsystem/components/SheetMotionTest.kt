package com.yoke.gainful.designsystem.components

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SheetMotionTest {
    @Test
    fun dismissDuringEntryDoesNotResumeEntryOrInvokeCallbackEarly() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            var dismissed = 0
            motion.enter()
            frames(clock, 8)
            val before = motion.offsetFraction
            assertTrue(before in 0f..1f && before != 1f)
            motion.dismiss { dismissed++ }
            assertEquals(before, motion.offsetFraction)
            assertEquals(0, dismissed)
            motion.enter()
            repeat(24) {
                val previous = motion.offsetFraction
                frames(clock, 1)
                assertTrue(motion.offsetFraction >= previous)
            }
            assertEquals(1f, motion.offsetFraction)
            assertEquals(1, dismissed)
        }

    @Test
    fun dismissWhileDraggingContinuesFromCurrentOffsetAndRunsOnce() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            var dismissed = 0
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            assertTrue(motion.dragBy(0.4f))
            motion.dismiss { dismissed++ }
            motion.dismiss { dismissed++ }
            motion.endDrag { dismissed++ }
            assertFalse(motion.dragBy(0.2f))
            assertEquals(0.4f, motion.offsetFraction)
            assertEquals(0, dismissed)
            frames(clock, 24)
            assertEquals(1f, motion.offsetFraction)
            assertEquals(1, dismissed)
        }

    @Test
    fun regrabbingReboundPreservesPositionAndCancelsOldAnimation() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.2f)
            motion.endDrag { error("Short drag must rebound") }
            frames(clock, 4)
            val before = motion.offsetFraction
            assertTrue(before > 0f && before < 0.2f)
            motion.startDrag()
            assertEquals(before, motion.offsetFraction)
            frames(clock, 4)
            assertEquals(before, motion.offsetFraction)
            motion.dragBy(0.05f)
            assertEquals(before + 0.05f, motion.offsetFraction)
            motion.cancelDrag()
            frames(clock, 80)
            assertEquals(0f, motion.offsetFraction)
        }

    @Test
    fun dismissDuringReboundCancelsSpringWithoutJumping() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            var dismissed = false
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.2f)
            motion.endDrag { error("Short drag must rebound") }
            frames(clock, 4)
            val before = motion.offsetFraction
            motion.dismiss { dismissed = true }
            assertEquals(before, motion.offsetFraction)
            repeat(24) {
                val previous = motion.offsetFraction
                frames(clock, 1)
                assertTrue(motion.offsetFraction >= previous)
            }
            assertEquals(1f, motion.offsetFraction)
            assertTrue(dismissed)
        }

    @Test
    fun longDragDismissesAndPositionStaysWithinPanelHeight() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            var dismissed = false
            assertFalse(motion.dragBy(0.5f))
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(-2f)
            assertEquals(0f, motion.offsetFraction)
            motion.dragBy(2f)
            assertEquals(1f, motion.offsetFraction)
            motion.endDrag { dismissed = true }
            frames(clock, 24)
            assertTrue(dismissed)
            assertEquals(1f, motion.offsetFraction)
        }

    @Test
    fun dragPastThresholdRequestsCloseAndReboundsWhenCloseIsIntercepted() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            var closeRequests = 0
            var dismissed = 0
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.4f)

            motion.endDrag(
                onCloseRequest = { closeRequests++ },
                onDismiss = { dismissed++ },
            )
            assertEquals(1, closeRequests)
            assertEquals(0, dismissed)
            frames(clock, 80)
            assertEquals(0f, motion.offsetFraction)
        }

    @Test
    fun isDraggingTracksDragLifecycle() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = SheetMotion(CoroutineScope(coroutineContext + clock))
            assertFalse(motion.isDragging)

            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            assertTrue(motion.isDragging)
            motion.dragBy(0.2f)
            motion.endDrag { error("Short drag must rebound") }
            assertFalse(motion.isDragging)

            motion.startDrag()
            assertTrue(motion.isDragging)
            motion.cancelDrag()
            assertFalse(motion.isDragging)

            motion.startDrag()
            assertTrue(motion.isDragging)
            motion.dismiss { }
            assertFalse(motion.isDragging)
            frames(clock, 24)
        }

    private fun TestScope.frames(clock: BroadcastFrameClock, count: Int) {
        repeat(count) {
            runCurrent()
            advanceTimeBy(16.milliseconds)
            clock.sendFrame(testScheduler.currentTime * 1_000_000L)
            runCurrent()
        }
    }
}
