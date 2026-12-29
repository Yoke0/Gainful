package com.yoke.gainful.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * IME inset reported by the platform dialog hosting an overlay. Platform dialogs are edge-to-edge
 * and do not always expose keyboard insets to Compose, so the Android host publishes them here.
 */
internal val LocalDialogImeInset = compositionLocalOf { 0.dp }

/**
 * Hosts an overlay panel in a platform dialog that draws edge-to-edge, so the panel can use the
 * full window instead of stopping at the navigation bar.
 */
@Composable
internal expect fun PlatformDialog(
    onDismissRequest: () -> Unit,
    animateHostTransition: Boolean = true,
    content: @Composable () -> Unit,
)
