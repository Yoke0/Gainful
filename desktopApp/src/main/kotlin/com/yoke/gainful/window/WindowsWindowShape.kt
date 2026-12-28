package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.WindowPlacement
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit

/** Uses Windows 11's native DWM corner preference instead of drawing a custom window shape. */
internal object WindowsWindowShape {
    private const val DWM_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWCP_DO_NOT_ROUND = 1
    private const val DWMWCP_ROUND = 2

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

    fun apply(
        window: ComposeWindow,
        placement: WindowPlacement,
    ) {
        val hwnd = runCatching { Native.getWindowPointer(window) }.getOrNull() ?: return
        val preference = if (placement == WindowPlacement.Floating) DWMWCP_ROUND else DWMWCP_DO_NOT_ROUND
        val value = Memory(Int.SIZE_BYTES.toLong()).apply { setInt(0, preference) }
        try {
            setWindowAttribute.invoke(
                Int::class.java,
                arrayOf(hwnd, DWM_WINDOW_CORNER_PREFERENCE, value, Int.SIZE_BYTES),
            )
        } catch (_: RuntimeException) {
            // Windows 10 and older builds ignore the corner preference.
        }
    }

    fun clear(window: ComposeWindow) {
        apply(window, WindowPlacement.Maximized)
    }
}
