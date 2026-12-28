@file:Suppress("ktlint:standard:filename")

package com.yoke.gainful

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import com.yoke.gainful.app.AppWindowChrome
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.app.WindowTitleBarActions
import com.yoke.gainful.common.DesktopOs
import com.yoke.gainful.common.desktopAppDataDirectory
import com.yoke.gainful.di.initKoin
import com.yoke.gainful.window.MIN_WINDOW_HEIGHT
import com.yoke.gainful.window.MIN_WINDOW_WIDTH
import com.yoke.gainful.window.WindowShapeController
import com.yoke.gainful.window.detectWindowPlatform
import com.yoke.gainful.window.rememberWindowController
import java.awt.Color
import java.awt.Dimension
import java.awt.Image
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

private val WindowBackground = Color(7, 11, 21)

private class SidebarWidthHolder {
    var value: Dp = 0.dp
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    if (
        DesktopOs.current().isWindows &&
        System.getProperty("skiko.rendering.windows.direct3DSynchronousLiveResize") == null
    ) {
        // Synchronize Skiko's Direct3D live-resize path with the native window so
        // maximize/restore transitions render smoothly.
        System.setProperty("skiko.rendering.windows.direct3DSynchronousLiveResize", "true")
    }
    val dataDir = desktopAppDataDirectory()
    val activationCount = mutableStateOf(0)
    val instance =
        DesktopInstance(
            lockFile = File(dataDir, "instance.lock"),
            portFile = File(dataDir, "instance.port"),
            onActivate = {
                SwingUtilities.invokeLater { activationCount.value += 1 }
            },
        )
    if (!instance.tryAcquire()) return

    try {
        initKoin()
        val platform = detectWindowPlatform()

        application {
            var title by remember { mutableStateOf("") }
            val windowController = rememberWindowController()
            val state = windowController.state

            // Use the lower-level window so platform chrome can be installed before the native
            // window becomes displayable.
            SwingWindow(
                onCloseRequest = {
                    windowController.saveWindowState()
                    exitApplication()
                },
                title = title,
                state = state,
                decoration =
                    if (platform.undecorated) {
                        WindowDecoration.Undecorated()
                    } else {
                        WindowDecoration.SystemDefault
                    },
                init = platform::prepareWindow,
            ) {
                val windowScope = this
                val sidebarWidth = remember { SidebarWidthHolder() }
                val windowIcon = remember { loadWindowIcon() }
                val shapeController =
                    remember(window, platform) {
                        WindowShapeController(
                            window = window,
                            platform = platform,
                        )
                    }
                val toggleMaximized =
                    remember(window, platform, windowController) {
                        {
                            platform.prepareMaximize(window)
                            windowController.toggleMaximized()
                        }
                    }
                DisposableEffect(window, platform, toggleMaximized) {
                    val cleanup =
                        platform.installHooks(
                            window = window,
                            state = state,
                            onToggleMaximized = toggleMaximized,
                            sidebarWidth = { sidebarWidth.value },
                        )
                    onDispose(cleanup)
                }
                DisposableEffect(shapeController) {
                    shapeController.install(state.placement)
                    onDispose(shapeController::dispose)
                }
                LaunchedEffect(shapeController, state.placement) {
                    shapeController.update(state.placement)
                }
                LaunchedEffect(activationCount.value) {
                    if (activationCount.value > 0) {
                        windowController.state.isMinimized = false
                        window.toFront()
                        window.requestFocus()
                    }
                }

                SideEffect {
                    window.minimumSize = Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
                    // Match the app background while Compose renders the first frame.
                    window.background = WindowBackground
                    window.contentPane.background = WindowBackground
                    windowIcon?.let { window.iconImage = it }
                    platform.configure(window)
                }

                val isMaximized =
                    platform.customTitleBar && state.placement == WindowPlacement.Maximized
                val titleBarHeight = platform.titleBarHeight(state.placement)
                val titleBarActions =
                    if (platform.customTitleBar) {
                        remember(state, windowController, platform, toggleMaximized) {
                            WindowTitleBarActions(
                                onMinimize = { state.isMinimized = true },
                                onToggleMaximize = toggleMaximized,
                                onClose = {
                                    windowController.saveWindowState()
                                    exitApplication()
                                },
                            )
                        }
                    } else {
                        null
                    }
                val windowChrome =
                    remember(isMaximized, titleBarHeight, titleBarActions) {
                        AppWindowChrome(
                            isDesktop = true,
                            titleBarHeight = titleBarHeight,
                            isMaximized = isMaximized,
                            titleBarActions = titleBarActions,
                        )
                    }

                CompositionLocalProvider(
                    LocalAppWindowChrome provides windowChrome,
                ) {
                    App(
                        onTitleReady = { title = it },
                        onSidebarWidthChanged = { sidebarWidth.value = it },
                        titleBarDragArea =
                            if (platform.customTitleBar) {
                                {
                                    windowScope.WindowTitleBarDragArea(
                                        onDoubleClick = toggleMaximized,
                                    )
                                }
                            } else {
                                {}
                            },
                    )
                }
            }
        }
    } finally {
        instance.close()
    }
}

private fun loadWindowIcon(): Image? =
    runCatching {
        Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("icon.png")
            ?.use { ImageIO.read(it) }
    }.getOrNull()

/**
 * Transparent drag target for the Compose title bar. The title bar places it below its controls,
 * so the empty area drags the window and double-clicks to toggle maximize while controls keep
 * their own clicks.
 */
@Composable
private fun WindowScope.WindowTitleBarDragArea(
    onDoubleClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(onDoubleClick) {
                    detectTapGestures(
                        onDoubleTap = { onDoubleClick() },
                    )
                },
    ) {
        WindowDraggableArea(modifier = Modifier.fillMaxSize())
    }
}
