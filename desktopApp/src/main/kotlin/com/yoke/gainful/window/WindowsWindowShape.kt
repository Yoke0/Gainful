package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit

/**
 * Applies the Windows window outline. Native-frame windows use the DWM corner preference once;
 * undecorated windows keep square corners because Windows has no anti-aliased custom outline.
 */
internal object WindowsWindowShape {
    private const val DWM_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWCP_ROUND = 2
    private const val ROUND_CORNERS_APPLIED = "gainful.roundCornersApplied"

    private val dwmapi = NativeLibrary.getInstance("dwmapi")
    private val setWindowAttribute = dwmapi.getFunction("DwmSetWindowAttribute")

    /** Keeps an undecorated Windows maximize inside the work area instead of over the taskbar. */
    fun updateMaximizedBounds(window: ComposeWindow) {
        val graphicsConfiguration = window.graphicsConfiguration ?: return
        val insets = Toolkit.getDefaultToolkit().getScreenInsets(graphicsConfiguration)
        val bounds = graphicsConfiguration.bounds
        window.maximizedBounds =
            Rectangle(
                bounds.x + insets.left,
                bounds.y + insets.top,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom,
            )
    }

    fun normalizeMaximizedBounds(window: ComposeWindow) {
        updateMaximizedBounds(window)
        if (window.extendedState and Frame.MAXIMIZED_BOTH == 0) {
            return
        }
        val target = window.maximizedBounds ?: return
        if (window.bounds == target) {
            return
        }
        window.extendedState = window.extendedState and Frame.MAXIMIZED_BOTH.inv()
        window.extendedState = window.extendedState or Frame.MAXIMIZED_BOTH
    }

    fun applyRoundCorners(window: ComposeWindow) {
        if (window.rootPane.getClientProperty(ROUND_CORNERS_APPLIED) == true) {
            return
        }
        val hwnd = runCatching { Native.getWindowPointer(window) }.getOrNull() ?: return
        val value = Memory(Int.SIZE_BYTES.toLong()).apply { setInt(0, DWMWCP_ROUND) }
        try {
            setWindowAttribute.invoke(
                Int::class.java,
                arrayOf(hwnd, DWM_WINDOW_CORNER_PREFERENCE, value, Int.SIZE_BYTES),
            )
            window.rootPane.putClientProperty(ROUND_CORNERS_APPLIED, true)
        } catch (_: RuntimeException) {
            // Windows 10 and older builds ignore the corner preference.
        }
    }
}
