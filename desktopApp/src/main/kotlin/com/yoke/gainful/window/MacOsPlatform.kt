package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

internal object MacOsPlatform : WindowPlatform {
    private val TitleBarHeight = 28.dp
    private val TitleBarControlsWidth = 80.dp

    override fun titleBarHeight(placement: WindowPlacement): Dp =
        if (placement == WindowPlacement.Fullscreen) {
            0.dp
        } else {
            TitleBarHeight
        }

    override fun configure(window: ComposeWindow) {
        // Keep the native traffic lights while letting Compose paint under them.
        window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
    }

    override fun installHooks(
        window: ComposeWindow,
        state: WindowState,
        onToggleMaximized: () -> Unit,
        sidebarWidth: () -> Dp,
    ): () -> Unit {
        // The macOS title bar is native chrome, so observe its clicks at the AWT level.
        val listener =
            AWTEventListener { event ->
                if (event !is MouseEvent || event.id != MouseEvent.MOUSE_CLICKED) {
                    return@AWTEventListener
                }
                if (event.clickCount != 2 || state.placement == WindowPlacement.Fullscreen) {
                    return@AWTEventListener
                }
                val component = event.component ?: return@AWTEventListener
                if (component !== window && !SwingUtilities.isDescendingFrom(component, window)) {
                    return@AWTEventListener
                }
                val point = SwingUtilities.convertPoint(component, event.point, window)
                val sidebarWidthPx = sidebarWidth().value.toInt()
                if (
                    point.y in 0 until TitleBarHeight.value.toInt() &&
                    point.x >= TitleBarControlsWidth.value.toInt() &&
                    point.x < sidebarWidthPx
                ) {
                    onToggleMaximized()
                }
            }
        Toolkit.getDefaultToolkit().addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK)
        return { Toolkit.getDefaultToolkit().removeAWTEventListener(listener) }
    }
}
