package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TextFieldStateTest {
    @Test
    fun initialSeed_isReportedWithoutAnEdit() =
        runTest {
            val changes = mutableListOf<String>()
            val harness = TextFieldComposition(this, "seed", changes::add)
            try {
                harness.flush()

                assertEquals("seed", harness.state.text.toString())
                assertEquals(listOf("seed"), changes)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun externalSeedRecompositions_preserveLocalTextAndSelection() =
        runTest {
            val changes = mutableListOf<String>()
            val harness = TextFieldComposition(this, "seed", changes::add)
            try {
                harness.flush()
                val originalState = harness.state
                originalState.edit {
                    replace(0, length, "local edit")
                    selection = TextRange(2, 7)
                }
                harness.flush()

                for (externalText in listOf("stale seed", "", "server update")) {
                    harness.initialText.value = externalText
                    harness.flush()

                    assertSame(originalState, harness.state)
                    assertEquals("local edit", harness.state.text.toString())
                    assertEquals(TextRange(2, 7), harness.state.selection)
                }

                originalState.edit { selection = TextRange(4) }
                harness.flush()
                assertEquals(TextRange(4), harness.state.selection)
                assertEquals(listOf("seed", "local edit"), changes)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun callbackRecomposition_usesUpdatedCallbackForLaterEdits() =
        runTest {
            val originalChanges = mutableListOf<String>()
            val updatedChanges = mutableListOf<String>()
            val harness = TextFieldComposition(this, "seed", originalChanges::add)
            try {
                harness.flush()
                val originalState = harness.state
                harness.onTextChanged.value = { updatedChanges += it }
                harness.flush()

                assertSame(originalState, harness.state)
                assertTrue(updatedChanges.isEmpty())
                harness.state.edit { replace(0, length, "new edit") }
                harness.flush()

                assertEquals(listOf("seed"), originalChanges)
                assertEquals(listOf("new edit"), updatedChanges)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun directClear_reportsEmptyText() =
        runTest {
            val changes = mutableListOf<String>()
            val harness = TextFieldComposition(this, "query", changes::add)
            try {
                harness.flush()
                harness.state.clearText()
                harness.flush()

                assertEquals("", harness.state.text.toString())
                assertEquals(TextRange.Zero, harness.state.selection)
                assertEquals(listOf("query", ""), changes)
            } finally {
                harness.dispose()
            }
        }

    @Test
    fun saveableRestoration_reportsRestoredTextInsteadOfNewSeed() =
        runTest {
            val original = TextFieldComposition(this, "seed", {})
            val savedState: Map<String, List<Any?>>
            val originalState: TextFieldState
            try {
                original.flush()
                originalState = original.state
                original.state.edit {
                    replace(0, length, "saved draft")
                    selection = TextRange(1, 5)
                }
                original.flush()
                savedState = original.registry.performSave()
                assertTrue(savedState.isNotEmpty())
            } finally {
                original.dispose()
            }

            val changes = mutableListOf<String>()
            val restored = TextFieldComposition(this, "different seed", changes::add, savedState)
            try {
                restored.flush()

                assertNotSame(originalState, restored.state)
                assertEquals("saved draft", restored.state.text.toString())
                assertEquals(TextRange(1, 5), restored.state.selection)
                assertEquals(listOf("saved draft"), changes)
            } finally {
                restored.dispose()
            }
        }

    /** Exercises the real composable and its effects without a window, UI nodes or a UI test rule. */
    private class TextFieldComposition(
        private val scope: TestScope,
        seed: String,
        callback: (String) -> Unit,
        restoredValues: Map<String, List<Any?>>? = null,
    ) {
        val initialText = mutableStateOf(seed)
        val onTextChanged = mutableStateOf(callback)
        val registry = SaveableStateRegistry(restoredValues) { true }
        lateinit var state: TextFieldState
            private set

        private val clock = BroadcastFrameClock()
        private val recomposer = Recomposer(scope.coroutineContext + clock)
        private val composition = Composition(NoOpApplier(), recomposer)
        private val runner = scope.launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        private var frameTimeNanos = 0L

        init {
            // Keep the saveable call site identical across recreation so its generated key is stable.
            composition.setContent {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    state = rememberTextFieldStateWithCallback(initialText.value, onTextChanged.value)
                }
            }
        }

        fun flush() {
            Snapshot.sendApplyNotifications()
            scope.runCurrent()
            clock.sendFrame(frameTimeNanos)
            frameTimeNanos += 16_000_000L
            scope.runCurrent()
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
