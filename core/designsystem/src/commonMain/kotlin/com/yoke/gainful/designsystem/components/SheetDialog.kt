package com.yoke.gainful.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * IME inset reported by the platform dialog hosting the sheet. Platform dialogs are edge-to-edge
 * and do not always expose keyboard insets to Compose, so the Android host publishes them here.
 */
internal val LocalSheetImeInset = compositionLocalOf { 0.dp }

/**
 * Hosts [GainfulBottomSheet] in a platform dialog that draws edge-to-edge, so the sheet panel can
 * reach (and slide off) the very bottom of the screen instead of stopping at the navigation bar.
 */
@Composable
internal expect fun PlatformSheetDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
)
