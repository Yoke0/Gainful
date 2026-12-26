package com.yoke.gainful.window

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.prefs.Preferences
import kotlin.math.roundToInt

internal const val DEFAULT_WINDOW_WIDTH = 1120
internal const val DEFAULT_WINDOW_HEIGHT = 700
internal const val MIN_WINDOW_WIDTH = 960
internal const val MIN_WINDOW_HEIGHT = 640

internal data class SavedWindowState(
    val placement: WindowPlacement,
    val size: DpSize,
    val position: WindowPosition,
)

internal class WindowStateStore(
    private val preferences: Preferences = Preferences.userRoot().node(PREFERENCES_NODE),
) {
    fun load(): SavedWindowState {
        val size = loadSize()
        return SavedWindowState(
            placement = loadPlacement(),
            size = size,
            position = loadPosition(size),
        )
    }

    fun save(state: SavedWindowState) {
        preferences.put(KEY_PLACEMENT, state.placement.name)
        preferences.putFloat(KEY_WIDTH, state.size.width.value)
        preferences.putFloat(KEY_HEIGHT, state.size.height.value)
        if (state.position.isSpecified) {
            preferences.putFloat(KEY_X, state.position.x.value)
            preferences.putFloat(KEY_Y, state.position.y.value)
        } else {
            preferences.remove(KEY_X)
            preferences.remove(KEY_Y)
        }
        val _ = runCatching { preferences.flush() }
    }

    private fun loadPlacement(): WindowPlacement =
        preferences.get(KEY_PLACEMENT, null)?.let { value ->
            runCatching { WindowPlacement.valueOf(value) }.getOrNull()
        } ?: WindowPlacement.Floating

    private fun loadSize(): DpSize {
        val width =
            preferences
                .get(KEY_WIDTH, null)
                ?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.coerceAtLeast(MIN_WINDOW_WIDTH.toFloat())
                ?: DEFAULT_WINDOW_WIDTH.toFloat()
        val height =
            preferences
                .get(KEY_HEIGHT, null)
                ?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.coerceAtLeast(MIN_WINDOW_HEIGHT.toFloat())
                ?: DEFAULT_WINDOW_HEIGHT.toFloat()
        return DpSize(width.dp, height.dp)
    }

    private fun loadPosition(size: DpSize): WindowPosition {
        val x = preferences.get(KEY_X, null)?.toFloatOrNull() ?: return WindowPosition.PlatformDefault
        val y = preferences.get(KEY_Y, null)?.toFloatOrNull() ?: return WindowPosition.PlatformDefault
        if (!x.isFinite() || !y.isFinite()) {
            return WindowPosition.PlatformDefault
        }
        val position = WindowPosition(x.dp, y.dp)
        return if (isVisibleOnAnyScreen(position, size)) position else WindowPosition.PlatformDefault
    }

    private fun isVisibleOnAnyScreen(
        position: WindowPosition,
        size: DpSize,
    ): Boolean {
        val windowBounds =
            Rectangle(
                position.x.value.roundToInt(),
                position.y.value.roundToInt(),
                size.width.value.roundToInt(),
                size.height.value.roundToInt(),
            )
        return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { device ->
            windowBounds.intersects(device.defaultConfiguration.bounds)
        }
    }

    private companion object {
        const val PREFERENCES_NODE = "com/yoke/gainful/desktop"
        const val KEY_PLACEMENT = "window.placement"
        const val KEY_WIDTH = "window.width"
        const val KEY_HEIGHT = "window.height"
        const val KEY_X = "window.x"
        const val KEY_Y = "window.y"
    }
}
