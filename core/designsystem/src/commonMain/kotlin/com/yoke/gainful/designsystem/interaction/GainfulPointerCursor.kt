package com.yoke.gainful.designsystem.interaction

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Semantic desktop pointer cursor.
 *
 * Drag cursors are named by intent so their platform rendering can change without updating call
 * sites. Non-desktop targets ignore the cursor modifier.
 */
enum class GainfulPointerCursor {
    /** Platform default arrow. */
    Default,

    /** Hover over a draggable handle (grab). */
    DragIdle,

    /** Active drag gesture (grabbing). */
    DragActive,

    /** Horizontal resize handle. */
    HorizontalResize,

    /** Generic clickable hand affordance. */
    Hand,

    /** Precise inspection, such as a chart crosshair. */
    Crosshair,
}

/** Priority of an active cursor entry. Active gestures outrank hover-only affordances. */
enum class GainfulPointerCursorPriority {
    Hover,
    Gesture,
}

/** Applies [cursor] while the pointer hovers this modifier node. */
expect fun Modifier.gainfulPointerCursor(
    cursor: GainfulPointerCursor,
    overrideDescendants: Boolean = false,
): Modifier

/**
 * Hosts the window-level cursor override used by hover and active drag gestures.
 *
 * The host always mounts a cursor node: when no cursor is active it uses [GainfulPointerCursor.Default]
 * without overriding descendants, which lets Compose restore a child's own pointer icon after an
 * override ends.
 */
@Composable
fun GainfulPointerCursorHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = remember { GainfulPointerCursorState() }
    CompositionLocalProvider(LocalGainfulPointerCursorState provides state) {
        val activeCursor = state.cursor
        Box(
            modifier =
                modifier.then(
                    Modifier.gainfulPointerCursor(
                        cursor = activeCursor ?: GainfulPointerCursor.Default,
                        overrideDescendants = activeCursor != null,
                    ),
                ),
        ) {
            content()
        }
    }
}

/**
 * Publishes [cursor] to the nearest [GainfulPointerCursorHost] while [active] is true.
 *
 * Higher-priority entries win over lower-priority ones; within the same priority the most
 * recently published entry wins. Use [GainfulPointerCursorPriority.Hover] for hover-only
 * affordances so they cannot override an active drag.
 *
 * The effect is cleaned up when the composable leaves composition or when any key changes, so
 * cancelled and externally invalidated gestures cannot leave a cursor behind.
 */
@Composable
fun GainfulPointerCursorEffect(
    active: Boolean,
    cursor: GainfulPointerCursor,
    priority: GainfulPointerCursorPriority = GainfulPointerCursorPriority.Gesture,
) {
    val state = LocalGainfulPointerCursorState.current ?: return
    val owner = remember { Any() }
    DisposableEffect(state, owner, active, cursor, priority) {
        if (active) state.show(owner, cursor, priority)
        onDispose {
            if (active) state.clear(owner)
        }
    }
}

@Stable
internal class GainfulPointerCursorState {
    private val activeCursors = mutableStateListOf<ActiveCursor>()

    val cursor: GainfulPointerCursor?
        get() {
            val highestPriority = activeCursors.maxOfOrNull { it.priority } ?: return null
            return activeCursors.lastOrNull { it.priority == highestPriority }?.cursor
        }

    fun show(
        owner: Any,
        cursor: GainfulPointerCursor,
        priority: GainfulPointerCursorPriority = GainfulPointerCursorPriority.Gesture,
    ) {
        activeCursors.removeAll { it.owner === owner }
        activeCursors.add(ActiveCursor(owner = owner, cursor = cursor, priority = priority))
    }

    fun clear(owner: Any) {
        activeCursors.removeAll { it.owner === owner }
    }

    private class ActiveCursor(
        val owner: Any,
        val cursor: GainfulPointerCursor,
        val priority: GainfulPointerCursorPriority,
    )
}

internal val LocalGainfulPointerCursorState =
    staticCompositionLocalOf<GainfulPointerCursorState?> { null }
