package com.yoke.gainful.app

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Window information the shared app shell needs from its host platform.
 *
 * The desktop entry point provides this local. Mobile keeps the default so its navigation
 * remains unchanged.
 *
 * @property titleBarHeight Height of the native title bar that the shell must keep clear of
 * native window controls.
 */
@Immutable
data class AppWindowChrome(
    val isDesktop: Boolean = false,
    val titleBarHeight: Dp = 0.dp,
)

val LocalAppWindowChrome = staticCompositionLocalOf { AppWindowChrome() }
