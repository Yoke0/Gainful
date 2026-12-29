package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.window.core.layout.WindowSizeClass

internal enum class SheetHost {
    BottomSheet,
    SideSheet,
}

/**
 * Width-aware sheet host.
 *
 * Uses the official Material 3 adaptive width size class. Compact and medium widths use the bottom
 * sheet; expanded and larger widths use the end-anchored [GainfulSideSheet]. The host is chosen
 * when the sheet enters composition and stays stable while it is open, so resizing across the
 * breakpoint does not discard local draft state; close and reopen the sheet to pick up the new
 * host.
 *
 * The decision follows the window width class instead of the platform, so a narrow desktop window
 * and a wide tablet follow the same rule. This policy is documented in AGENTS.md.
 */
@Composable
fun GainfulAdaptiveSheet(
    onDismissRequest: () -> Unit,
    onCloseRequest: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    showCloseButton: Boolean = true,
    dismissRequested: Boolean = false,
    dismissEnabled: Boolean = true,
    contentScrollable: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    feedback: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val host = remember { sheetHostFor(windowSizeClass) }

    when (host) {
        SheetHost.BottomSheet -> {
            GainfulBottomSheet(
                onDismissRequest = onDismissRequest,
                onCloseRequest = onCloseRequest,
                modifier = modifier,
                header = header,
                showCloseButton = showCloseButton,
                dismissRequested = dismissRequested,
                dismissEnabled = dismissEnabled,
                contentScrollable = contentScrollable,
                footer = footer,
                feedback = feedback,
                content = content,
            )
        }

        SheetHost.SideSheet -> {
            GainfulSideSheet(
                onDismissRequest = onDismissRequest,
                onCloseRequest = onCloseRequest,
                modifier = modifier,
                header = header,
                showCloseButton = showCloseButton,
                dismissRequested = dismissRequested,
                dismissEnabled = dismissEnabled,
                contentScrollable = contentScrollable,
                footer = footer,
                feedback = feedback,
                content = content,
            )
        }
    }
}

internal fun sheetHostFor(windowSizeClass: WindowSizeClass): SheetHost =
    if (windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)) {
        SheetHost.SideSheet
    } else {
        SheetHost.BottomSheet
    }
