package com.yoke.gainful.designsystem.interaction

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ListIndexHapticTest {
    @Test
    fun retainedCallbackUsesUpdatedProviderWithoutAutomaticFeedback() =
        runTest {
            val original = RecordingHapticFeedback()
            val updated = RecordingHapticFeedback()
            val provider = mutableStateOf<HapticFeedback>(original)
            val clock = BroadcastFrameClock()
            val recomposer = Recomposer(coroutineContext + clock)
            val composition = Composition(NoOpApplier(), recomposer)
            val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
            var callback: () -> Unit = {}
            try {
                composition.setContent {
                    CompositionLocalProvider(LocalHapticFeedback provides provider.value) {
                        callback = rememberListIndexHaptic()
                    }
                }
                runCurrent()
                val retainedCallback = callback
                assertTrue(original.events.isEmpty())

                retainedCallback()
                assertEquals(listOf(HapticFeedbackType.SegmentTick), original.events)

                provider.value = updated
                Snapshot.sendApplyNotifications()
                runCurrent()
                clock.sendFrame(16_000_000L)
                runCurrent()

                assertSame(retainedCallback, callback)
                assertTrue(updated.events.isEmpty())
                retainedCallback()
                retainedCallback()
                assertEquals(listOf(HapticFeedbackType.SegmentTick), original.events)
                assertEquals(List(2) { HapticFeedbackType.SegmentTick }, updated.events)
            } finally {
                composition.dispose()
                recomposer.cancel()
                runner.cancel()
            }
        }

    private class RecordingHapticFeedback : HapticFeedback {
        val events = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events += hapticFeedbackType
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
