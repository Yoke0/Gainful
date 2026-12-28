package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.yoke.gainful.app.DesktopWindowTitleBarHeight

/**
 * Windows draws its title bar in Compose so the brand can sit at the top-left while window
 * controls stay on the right. Title-bar dragging is handled by the shared Compose draggable area.
 */
internal object WindowsPlatform : WindowPlatform {
    override val customTitleBar: Boolean = true

    override fun configure(window: ComposeWindow) {
        WindowsWindowShape.updateMaximizedBounds(window)
    }

    override fun prepareMaximize(window: ComposeWindow) {
        WindowsWindowShape.updateMaximizedBounds(window)
    }

    override fun installHooks(
        window: ComposeWindow,
        state: WindowState,
        onToggleMaximized: () -> Unit,
        sidebarWidth: () -> Dp,
    ): () -> Unit {
        WindowsWindowShape.normalizeMaximizedBounds(window)
        return {}
    }

    override fun titleBarHeight(placement: WindowPlacement): Dp = DesktopWindowTitleBarHeight

    override fun applyWindowShape(
        window: ComposeWindow,
        placement: WindowPlacement,
    ) = WindowsWindowShape.apply(window, placement)

    override fun clearWindowShape(window: ComposeWindow) = WindowsWindowShape.clear(window)
}
