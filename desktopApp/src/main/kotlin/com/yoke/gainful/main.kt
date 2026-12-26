@file:Suppress("ktlint:standard:filename")

package com.yoke.gainful

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.yoke.gainful.app.AppWindowChrome
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.di.initKoin
import java.awt.Color
import java.awt.Dimension

private val MacOsTitleBarHeight = 28.dp

fun main() {
    initKoin()
    val isMacOs = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)

    application {
        var title by remember { mutableStateOf("") }
        val state = rememberWindowState(size = DpSize(1120.dp, 700.dp))
        Window(
            onCloseRequest = ::exitApplication,
            title = title,
            state = state,
        ) {
            SideEffect {
                window.minimumSize = Dimension(960, 640)
                // Match the app background while Compose renders the first frame.
                val windowBackground = Color(7, 11, 21)
                window.background = windowBackground
                window.contentPane.background = windowBackground
                if (isMacOs) {
                    // Keep the native traffic lights while letting Compose paint under them.
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                }
            }

            val titleBarHeight =
                if (isMacOs && state.placement != WindowPlacement.Fullscreen) {
                    MacOsTitleBarHeight
                } else {
                    0.dp
                }

            CompositionLocalProvider(
                LocalAppWindowChrome provides
                    AppWindowChrome(
                        isDesktop = true,
                        titleBarHeight = titleBarHeight,
                    ),
            ) {
                App(onTitleReady = { title = it })
            }
        }
    }
}
