@file:Suppress("ktlint:standard:filename")

package com.yoke.gainful

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.yoke.gainful.app.AppWindowChrome
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.di.initKoin
import com.yoke.gainful.window.MIN_WINDOW_HEIGHT
import com.yoke.gainful.window.MIN_WINDOW_WIDTH
import com.yoke.gainful.window.detectWindowPlatform
import com.yoke.gainful.window.rememberWindowController
import java.awt.Color
import java.awt.Dimension

private val WindowBackground = Color(7, 11, 21)

fun main() {
    initKoin()
    val platform = detectWindowPlatform()

    application {
        var title by remember { mutableStateOf("") }
        val windowController = rememberWindowController()
        val state = windowController.state

        Window(
            onCloseRequest = {
                windowController.saveWindowState()
                exitApplication()
            },
            title = title,
            state = state,
        ) {
            DisposableEffect(window, platform, windowController.toggleMaximized) {
                val cleanup =
                    platform.installHooks(
                        window = window,
                        state = state,
                        onToggleMaximized = windowController.toggleMaximized,
                    )
                onDispose(cleanup)
            }

            SideEffect {
                window.minimumSize = Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
                // Match the app background while Compose renders the first frame.
                window.background = WindowBackground
                window.contentPane.background = WindowBackground
                platform.configure(window)
            }

            CompositionLocalProvider(
                LocalAppWindowChrome provides
                    AppWindowChrome(
                        isDesktop = true,
                        titleBarHeight = platform.titleBarHeight(state.placement),
                    ),
            ) {
                App(onTitleReady = { title = it })
            }
        }
    }
}
