package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Bottom padding that clears the IME as well as the platform navigation bar.
 *
 * `safeDrawing` includes the IME and consumes the platform insets for the inner padding, so the
 * platform-specific extra margin (12dp on desktop) is still added without double-counting the
 * mobile navigation bar.
 */
@Composable
fun Modifier.platformImePadding(): Modifier =
    this
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
        .platformNavigationBarsPadding()
