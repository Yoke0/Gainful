package com.yoke.gainful.designsystem.components

import androidx.compose.runtime.Composable

/**
 * Hosts [GainfulBottomSheet] in a platform dialog that draws edge-to-edge, so the sheet panel can
 * reach (and slide off) the very bottom of the screen instead of stopping at the navigation bar.
 */
@Composable
internal expect fun PlatformSheetDialog(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
)
