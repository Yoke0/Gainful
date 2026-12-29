package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorEffect
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorHost
import com.yoke.gainful.designsystem.interaction.gainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.gainfulScrimClickable
import com.yoke.gainful.designsystem.platform.LocalDialogImeInset
import com.yoke.gainful.designsystem.platform.PlatformDialog
import com.yoke.gainful.designsystem.theme.GainfulSheetShape
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.sheet_close
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * App-wide bottom sheet.
 *
 * Built on top of a plain platform dialog (not Material3) so every platform gets the same dark-gold
 * panel: rounded top corners, gradient surface, grab handle, optional header row with a close button
 * and a scrollable or caller-managed content area. A [footer] stays pinned below the content, which
 * is useful for primary actions that must remain reachable while the body scrolls.
 *
 * The panel is edge-to-edge (background reaches the bottom of the screen) and slides fully off the
 * bottom before [onDismissRequest] is invoked. The grab handle can be dragged down to dismiss.
 * Set [dismissRequested] for programmatic dismissal through the same exit animation. When
 * [onCloseRequest] is provided, close button, scrim, back/escape and drag requests are routed there
 * and the host waits for [dismissRequested] before running the exit animation.
 */
@Composable
fun GainfulBottomSheet(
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
    var panelHeightPx by remember { mutableIntStateOf(0) }
    // With a footer, the footer owns the bottom inset; otherwise the scrolling content does.
    val contentWindowInsets =
        if (footer == null) {
            WindowInsets.safeDrawing.exclude(WindowInsets.ime).only(WindowInsetsSides.Bottom)
        } else {
            null
        }
    val footerWindowInsets =
        if (footer == null) {
            null
        } else {
            WindowInsets.safeDrawing.exclude(WindowInsets.ime).only(WindowInsetsSides.Bottom)
        }
    val scope = rememberCoroutineScope()
    val motion = remember(scope) { SheetMotion(scope) }
    val sheetBrush = sheetPanelBrush()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentOnCloseRequest by rememberUpdatedState(onCloseRequest)
    val currentDismissEnabled by rememberUpdatedState(dismissEnabled)
    val requestDismiss: () -> Unit = {
        if (currentDismissEnabled) {
            motion.dismiss { currentOnDismiss() }
        }
    }
    val requestClose: () -> Unit = {
        if (currentDismissEnabled) {
            val closeRequest = currentOnCloseRequest
            if (closeRequest != null) {
                closeRequest()
            } else {
                motion.dismiss { currentOnDismiss() }
            }
        }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { panelHeightPx }.first { it > 0 }
        motion.enter()
    }
    LaunchedEffect(dismissRequested, dismissEnabled) {
        if (dismissRequested && dismissEnabled) requestDismiss()
    }

    val dragModifier =
        Modifier
            .gainfulPointerCursor(
                if (dismissEnabled) {
                    GainfulPointerCursor.DragIdle
                } else {
                    GainfulPointerCursor.Default
                },
            ).pointerInput(panelHeightPx, dismissEnabled) {
                if (panelHeightPx <= 0 || !dismissEnabled) return@pointerInput
                try {
                    detectVerticalDragGestures(
                        onDragStart = { motion.startDrag() },
                        onVerticalDrag = { change, dragAmount ->
                            if (motion.dragBy(dragAmount / panelHeightPx)) change.consume()
                        },
                        onDragEnd = {
                            if (currentDismissEnabled) {
                                motion.endDrag(
                                    onDismiss = { currentOnDismiss() },
                                    onCloseRequest = currentOnCloseRequest,
                                )
                            } else {
                                motion.cancelDrag()
                            }
                        },
                        onDragCancel = motion::cancelDrag,
                    )
                } finally {
                    // A remeasured or detached handle cancels the detector, not the gesture callback.
                    motion.cancelDrag()
                }
            }

    PlatformDialog(onDismissRequest = requestClose) {
        GainfulPointerCursorHost(modifier = Modifier.fillMaxSize()) {
            SheetDragCursorEffect(motion = motion, dismissEnabled = dismissEnabled)
            val density = LocalDensity.current
            // Reserve the keyboard before measuring the panel, not in an unweighted child that may
            // itself be clipped when the header is taller than the remaining landscape viewport.
            val composeImeInset = with(density) { WindowInsets.ime.getBottom(this).toDp() }
            val imeInset = maxOf(LocalDialogImeInset.current, composeImeInset)
            BoxWithConstraints(modifier = modifier.fillMaxSize().padding(bottom = imeInset)) {
                // The panel only reaches the window edges when it fills the available width. On wider
                // windows it is centered, so window horizontal insets (for example a landscape cutout)
                // must not be added to its content or the left and right margins become asymmetric.
                val panelFillsWidth = maxWidth <= OverlayMaxWidth
                val topInsetPx = WindowInsets.safeDrawing.getTop(density)
                // Base this on the window height before IME avoidance. Switching the header's parent
                // when the keyboard opens detaches its text field and drops focus on Android.
                val compact = maxHeight + imeInset - with(density) { topInsetPx.toDp() } < 500.dp
                // Once the sheet reaches the top of the screen its content must clear the status bar.
                val isFullHeight = panelHeightPx > 0 && panelHeightPx >= constraints.maxHeight - topInsetPx
                val topInset = if (isFullHeight) with(density) { topInsetPx.toDp() } else 0.dp

                // Transparent scrim tap target; the dialog itself already dims the content behind it.
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .gainfulScrimClickable(
                                onClickLabel = stringResource(Res.string.sheet_close),
                                onClick = requestClose,
                            ),
                )

                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = OverlayMaxWidth)
                            .fillMaxWidth()
                            .heightIn(max = maxHeight)
                            .graphicsLayer { alpha = if (motion.entered) 1f else 0f }
                            .onSizeChanged { panelHeightPx = it.height }
                            // Read the motion state inside the layout lambda so drag/enter/exit only
                            // invalidates Layout instead of recomposing the whole sheet content.
                            .offset { IntOffset(0, (motion.offsetFraction * panelHeightPx).roundToInt()) }
                            .clip(GainfulSheetShape)
                            .background(sheetBrush)
                            // Consume panel input while the sheet is sliding out so taps cannot reach
                            // the content during the exit animation.
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (motion.isClosing) {
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            }
                            // Keep taps on the panel from reaching the scrim below it.
                            .pointerInput(Unit) { detectTapGestures { } }
                            .then(
                                if (panelFillsWidth) {
                                    Modifier.windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                ) {
                    SheetPanelContent(
                        header = header,
                        showCloseButton = showCloseButton && dismissEnabled,
                        onClose = requestClose,
                        footer = footer,
                        contentScrollable = contentScrollable,
                        compact = compact,
                        topInset = topInset,
                        fillContentHeight = false,
                        fixedHeaderModifier = Modifier.padding(horizontal = 24.dp),
                        contentWindowInsets = contentWindowInsets,
                        contentBottomPadding = if (footer == null) SheetBottomPadding else 0.dp,
                        footerWindowInsets = footerWindowInsets,
                        feedback = feedback,
                        footerModifier =
                            Modifier
                                .padding(horizontal = 24.dp)
                                .padding(bottom = SheetBottomPadding),
                        leading = { SheetGrabHandle(modifier = dragModifier) },
                        content = content,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetDragCursorEffect(
    motion: SheetMotion,
    dismissEnabled: Boolean,
) {
    GainfulPointerCursorEffect(
        active = motion.isDragging && dismissEnabled,
        cursor = GainfulPointerCursor.DragActive,
    )
}
