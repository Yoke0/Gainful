package com.yoke.gainful.window

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.jetbrains.JBR
import com.jetbrains.WindowDecorations
import com.yoke.gainful.app.DesktopWindowTitleBarHeight
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/**
 * Windows draws its title bar in Compose so the brand can sit at the top-left while window
 * controls stay on the right. When JBR is available the native frame styles are kept and JBR's
 * custom title bar removes the native caption, which lets Windows 11 round the window and draw the
 * system shadow while Compose still owns the title-bar content. Title-bar dragging is handled by
 * the shared Compose draggable area.
 */
internal object WindowsPlatform : WindowPlatform {
    private const val CUSTOM_TITLE_BAR_INSTALLED = "gainful.customTitleBarInstalled"

    private val windowDecorations: WindowDecorations? =
        runCatching {
            if (JBR.isWindowDecorationsSupported()) JBR.getWindowDecorations() else null
        }.getOrNull()

    override val customTitleBar: Boolean = true

    override val undecorated: Boolean get() = windowDecorations == null

    override fun configure(window: ComposeWindow) {
        if (undecorated) {
            WindowsWindowShape.updateMaximizedBounds(window)
        }
    }

    override fun prepareWindow(window: ComposeWindow) {
        installCustomTitleBar(window)
    }

    override fun prepareMaximize(window: ComposeWindow) {
        if (undecorated) {
            WindowsWindowShape.updateMaximizedBounds(window)
        }
    }

    override fun installHooks(
        window: ComposeWindow,
        state: WindowState,
        onToggleMaximized: () -> Unit,
        sidebarWidth: () -> Dp,
    ): () -> Unit {
        if (undecorated) {
            WindowsWindowShape.normalizeMaximizedBounds(window)
            return {}
        }
        installCustomTitleBar(window)
        // The DWM corner preference can only be applied once the native window exists.
        val shapeListener =
            object : WindowAdapter() {
                override fun windowOpened(event: WindowEvent) {
                    applyShape(window)
                }
            }
        window.addWindowListener(shapeListener)
        return { window.removeWindowListener(shapeListener) }
    }

    override fun titleBarHeight(placement: WindowPlacement): Dp = DesktopWindowTitleBarHeight

    private fun installCustomTitleBar(window: ComposeWindow) {
        val decorations = windowDecorations ?: return
        if (window.rootPane.getClientProperty(CUSTOM_TITLE_BAR_INSTALLED) == true) return
        val titleBar = decorations.createCustomTitleBar()
        // JBR scales this height by the window's device scale, so pass logical pixels.
        titleBar.setHeight(DesktopWindowTitleBarHeight.value)
        titleBar.putProperty("controls.visible", false)
        decorations.setCustomTitleBar(window, titleBar)
        // Compose owns title-bar input, so never let the native caption start a drag first.
        titleBar.forceHitTest(true)
        window.rootPane.putClientProperty(CUSTOM_TITLE_BAR_INSTALLED, true)
    }

    override fun applyWindowShape(
        window: ComposeWindow,
        placement: WindowPlacement,
    ) = applyShape(window)

    private fun applyShape(window: ComposeWindow) {
        if (!undecorated) {
            WindowsWindowShape.applyRoundCorners(window)
        }
    }
}
