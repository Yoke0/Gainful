package com.yoke.gainful.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NavIconMotionTest {
    @Test
    fun newlyComposedIconStartsAtItsSelectedState() =
        runTest {
            for (selected in listOf(false, true)) {
                val harness = IconComposition(this, selected)
                try {
                    assertEquals(if (selected) 1f else 0f, harness.progress.value)
                    harness.frames(60)
                    assertEquals(if (selected) 1f else 0f, harness.progress.value)
                    assertFalse(harness.progress.isRunning)
                } finally {
                    harness.dispose()
                }
            }
        }

    @Test
    fun reversingEntryPreservesPositionAndSpringVelocity() =
        runTest {
            val harness = IconComposition(this, false)
            try {
                harness.select(true)
                harness.frames(6)
                val progress = harness.progress
                val position = progress.value
                val velocity = progress.velocity
                assertTrue(position > 0f && position < 1f)
                assertTrue(velocity > 0f)

                harness.select(false)
                assertSame(progress, harness.progress)
                assertEquals(position, progress.value)
                assertEquals(velocity, progress.velocity, 1e-3f)
                assertEquals(0f, progress.targetValue)
                harness.frames(80)
                assertEquals(0f, progress.value)
                assertFalse(progress.isRunning)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun cancelledEntryDelayCannotSelectAnOldTabLater() =
        runTest {
            val harness = IconComposition(this, false)
            try {
                harness.select(true)
                advanceTimeBy((NavMotion.ENTER_DELAY_MS - 1).milliseconds)
                runCurrent()
                assertEquals(0f, harness.progress.value)
                harness.select(false)
                harness.frames(80)
                assertEquals(0f, harness.progress.value)
                assertEquals(0f, harness.progress.targetValue)
                assertFalse(harness.progress.isRunning)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun rapidRetargetingEventuallySettlesAtTheLatestSelection() =
        runTest {
            val harness = IconComposition(this, false)
            try {
                repeat(8) { index ->
                    harness.select(index % 2 == 0)
                    harness.frames(3)
                }
                harness.select(true)
                harness.frames(80)
                assertEquals(1f, harness.progress.value)
                assertEquals(1f, harness.progress.targetValue)
                assertFalse(harness.progress.isRunning)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun removingIconCancelsItsRunningAnimation() =
        runTest {
            val harness = IconComposition(this, false)
            harness.select(true)
            harness.frames(6)
            val progress = harness.progress
            assertTrue(progress.isRunning)
            harness.dispose()
            runCurrent()
            val position = progress.value
            harness.frames(60)
            assertEquals(position, progress.value)
            assertFalse(progress.isRunning)
        }

    @Test
    fun disabledAnimationsSkipTheEntryDelay() =
        runTest {
            val harness = IconComposition(this, false, motionScale = 0f)
            try {
                harness.select(true)
                assertEquals(1f, harness.progress.targetValue)
                harness.frames(1)
                assertEquals(1f, harness.progress.value)
                assertFalse(harness.progress.isRunning)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun entryDelayUsesTheSameDurationScaleAsTheSpring() =
        runTest {
            val harness = IconComposition(this, false, motionScale = 10f)
            try {
                harness.select(true)
                advanceTimeBy((NavMotion.ENTER_DELAY_MS * 10 - 1).milliseconds)
                runCurrent()
                assertEquals(0f, harness.progress.targetValue)
                advanceTimeBy(1.milliseconds)
                runCurrent()
                assertEquals(1f, harness.progress.targetValue)
            } finally {
                harness.dispose()
            }
        }

    /** Runs the actual progress composable and its effects without a native window. */
    private class IconComposition(
        private val scope: TestScope,
        initiallySelected: Boolean,
        motionScale: Float = 1f,
    ) {
        private val selected = mutableStateOf(initiallySelected)
        private val clock = BroadcastFrameClock()
        private val durationScale =
            object : MotionDurationScale {
                override val scaleFactor = motionScale
            }
        private val recomposer = Recomposer(scope.coroutineContext + clock + durationScale)
        private val composition = Composition(NoOpApplier(), recomposer)
        private val runner = scope.launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        lateinit var progress: Animatable<Float, AnimationVector1D>
            private set

        init {
            composition.setContent { progress = rememberNavIconProgress(selected.value) }
            scope.runCurrent()
        }

        fun select(value: Boolean) {
            selected.value = value
            Snapshot.sendApplyNotifications()
            scope.runCurrent()
            clock.sendFrame(scope.testScheduler.currentTime * 1_000_000L)
            scope.runCurrent()
        }

        fun frames(count: Int) {
            repeat(count) {
                scope.runCurrent()
                scope.advanceTimeBy(16.milliseconds)
                clock.sendFrame(scope.testScheduler.currentTime * 1_000_000L)
                scope.runCurrent()
            }
        }

        fun dispose() {
            composition.dispose()
            recomposer.cancel()
            runner.cancel()
        }
    }

    private class NoOpApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = error("UI nodes are not supported")

        override fun insertBottomUp(index: Int, instance: Unit) = error("UI nodes are not supported")

        override fun remove(index: Int, count: Int) = error("UI nodes are not supported")

        override fun move(from: Int, to: Int, count: Int) = error("UI nodes are not supported")

        override fun onClear() = Unit
    }
}
