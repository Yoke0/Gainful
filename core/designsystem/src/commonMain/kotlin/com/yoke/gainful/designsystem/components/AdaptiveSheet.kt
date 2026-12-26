package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.window.core.layout.WindowSizeClass

internal enum class SheetHost {
    BottomSheet,
    CenteredDialog,
}

/**
 * Width-aware sheet host.
 *
 * Uses the bottom sheet below the expanded width breakpoint and [GainfulCenteredSheet] at expanded
 * widths. The host is chosen when the sheet enters composition and stays stable while it is open,
 * so resizing across the breakpoint does not discard local draft state; close and reopen the sheet
 * to pick up the new host.
 *
 * [maxWidth] only applies to the centered host; the compact bottom sheet keeps its existing width
 * behavior. The decision follows the window width instead of the platform, so a narrow desktop
 * window and a wide tablet follow the same rule.
 */
@Composable
fun GainfulAdaptiveSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    showCloseButton: Boolean = true,
    dismissRequested: Boolean = false,
    dismissEnabled: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    maxWidth: Dp = SheetMaxWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val host = remember { sheetHostFor(windowSizeClass) }

    when (host) {
        SheetHost.BottomSheet -> {
            GainfulBottomSheet(
                onDismissRequest = onDismissRequest,
                modifier = modifier,
                header = header,
                showCloseButton = showCloseButton,
                dismissRequested = dismissRequested,
                dismissEnabled = dismissEnabled,
                footer = footer,
                content = content,
            )
        }

        SheetHost.CenteredDialog -> {
            GainfulCenteredSheet(
                onDismissRequest = onDismissRequest,
                modifier = modifier,
                header = header,
                showCloseButton = showCloseButton,
                dismissRequested = dismissRequested,
                dismissEnabled = dismissEnabled,
                footer = footer,
                maxWidth = maxWidth,
                content = content,
            )
        }
    }
}

internal fun sheetHostFor(windowSizeClass: WindowSizeClass): SheetHost =
    if (windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)) {
        SheetHost.CenteredDialog
    } else {
        SheetHost.BottomSheet
    }
