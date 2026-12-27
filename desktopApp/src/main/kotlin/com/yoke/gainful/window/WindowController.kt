package com.yoke.gainful.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration.Companion.milliseconds

private const val WINDOW_STATE_SAVE_DELAY_MILLIS = 300L

internal class WindowController(
    val state: WindowState,
    val toggleMaximized: () -> Unit,
    val saveWindowState: () -> Unit,
)

private class FloatingWindowGeometry(
    var size: DpSize,
    var position: WindowPosition,
)

private data class WindowStateSnapshot(
    val placement: WindowPlacement,
    val size: DpSize,
    val position: WindowPosition,
)

@Composable
internal fun rememberWindowController(): WindowController {
    val store = remember { WindowStateStore() }
    val initial = remember { store.load() }
    val state =
        rememberWindowState(
            placement = initial.placement,
            position = initial.position,
            size = initial.size,
        )
    val floatingGeometry =
        remember {
            FloatingWindowGeometry(
                size = initial.size,
                position = initial.position,
            )
        }
    LaunchedEffect(state) {
        snapshotFlow {
            WindowStateSnapshot(
                placement = state.placement,
                size = state.size,
                position = state.position,
            )
        }.collectLatest { snapshot ->
            if (snapshot.placement == WindowPlacement.Floating) {
                floatingGeometry.size = snapshot.size
                floatingGeometry.position = snapshot.position
            }
            delay(WINDOW_STATE_SAVE_DELAY_MILLIS.milliseconds)
            store.save(
                SavedWindowState(
                    placement = snapshot.placement,
                    size = floatingGeometry.size,
                    position = floatingGeometry.position,
                ),
            )
        }
    }
    val toggleMaximized =
        remember(state) {
            {
                if (state.placement != WindowPlacement.Fullscreen) {
                    state.placement =
                        if (state.placement == WindowPlacement.Maximized) {
                            WindowPlacement.Floating
                        } else {
                            WindowPlacement.Maximized
                        }
                }
            }
        }
    val saveWindowState =
        remember(state, store, floatingGeometry) {
            {
                if (state.placement == WindowPlacement.Floating) {
                    floatingGeometry.size = state.size
                    floatingGeometry.position = state.position
                }
                store.save(
                    SavedWindowState(
                        placement = state.placement,
                        size = floatingGeometry.size,
                        position = floatingGeometry.position,
                    ),
                )
            }
        }
    return remember(state, toggleMaximized, saveWindowState) {
        WindowController(
            state = state,
            toggleMaximized = toggleMaximized,
            saveWindowState = saveWindowState,
        )
    }
}
