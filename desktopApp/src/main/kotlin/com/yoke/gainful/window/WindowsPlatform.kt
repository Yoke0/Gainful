package com.yoke.gainful.window

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowPlacement
import com.yoke.gainful.app.DesktopWindowTitleBarHeight

/**
 * Windows draws its title bar in Compose so the brand can sit at the top-left while window
 * controls stay on the right. Title-bar dragging is handled by the shared Compose draggable area.
 */
internal object WindowsPlatform : WindowPlatform {
    override val customTitleBar: Boolean = true

    override fun titleBarHeight(placement: WindowPlacement): Dp = DesktopWindowTitleBarHeight
}
