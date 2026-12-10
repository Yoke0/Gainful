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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ExpandableSheetDragTest {
    @Test
    fun acceptedHalfSheetCloseCanStillRunTheDismissedCallback() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = BottomSheetMotion(CoroutineScope(coroutineContext + clock))
            var closeRequests = 0
            var dismissed = 0
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.4f)

            motion.finishExpandableSheetDrag(
                expanded = false,
                onCollapseRequest = { error("Half sheet must not collapse") },
                onCloseRequest = { closeRequests++ },
            )
            assertEquals(1, closeRequests)
            assertEquals(0, dismissed)
            motion.dismiss { dismissed++ }
            frames(clock, 24)
            assertEquals(1, dismissed)
            assertEquals(1f, motion.offsetFraction)
        }

    @Test
    fun rejectedHalfSheetCloseReboundsAndRemainsDraggable() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = BottomSheetMotion(CoroutineScope(coroutineContext + clock))
            var closeRequests = 0
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.4f)

            motion.finishExpandableSheetDrag(
                expanded = false,
                onCollapseRequest = { error("Half sheet must not collapse") },
                onCloseRequest = { closeRequests++ },
            )
            frames(clock, 80)
            assertEquals(1, closeRequests)
            assertEquals(0f, motion.offsetFraction)
            motion.startDrag()
            assertTrue(motion.dragBy(0.1f))
            motion.cancelDrag()
            frames(clock, 80)
        }

    @Test
    fun expandedSheetCollapseRequestsImmediatelyAndRebounds() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = BottomSheetMotion(CoroutineScope(coroutineContext + clock))
            var collapseRequests = 0
            motion.enter()
            frames(clock, 24)
            motion.startDrag()
            motion.dragBy(0.4f)

            motion.finishExpandableSheetDrag(
                expanded = true,
                onCollapseRequest = { collapseRequests++ },
                onCloseRequest = { error("Expanded sheet must collapse before closing") },
            )
            assertEquals(1, collapseRequests)
            frames(clock, 80)
            assertEquals(0f, motion.offsetFraction)
        }

    @Test
    fun shortDragsReboundWithoutRequestingAStateChange() =
        runTest {
            val clock = BroadcastFrameClock()
            val motion = BottomSheetMotion(CoroutineScope(coroutineContext + clock))
            motion.enter()
            frames(clock, 24)
            for (expanded in listOf(false, true)) {
                motion.startDrag()
                motion.dragBy(0.1f)
                motion.finishExpandableSheetDrag(
                    expanded = expanded,
                    onCollapseRequest = { error("Short drag must not collapse") },
                    onCloseRequest = { error("Short drag must not close") },
                )
                frames(clock, 80)
                assertEquals(0f, motion.offsetFraction)
            }
        }

    private fun TestScope.frames(clock: BroadcastFrameClock, count: Int) {
        repeat(count) {
            runCurrent()
            advanceTimeBy(16)
            clock.sendFrame(testScheduler.currentTime * 1_000_000L)
            runCurrent()
        }
    }
}
