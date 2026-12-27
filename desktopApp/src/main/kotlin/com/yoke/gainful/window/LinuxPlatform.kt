package com.yoke.gainful.window

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowPlacement
import com.yoke.gainful.app.DesktopWindowTitleBarHeight

/**
 * Linux draws its title bar in Compose so the brand stays at the top-left while window controls
 * sit on the right. Title-bar dragging is handled by the shared Compose draggable area.
 */
internal object LinuxPlatform : WindowPlatform {
    override val customTitleBar: Boolean = true

    override fun titleBarHeight(placement: WindowPlacement): Dp = DesktopWindowTitleBarHeight
}
