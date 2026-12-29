package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulScrimClickable
import com.yoke.gainful.designsystem.platform.LocalDialogImeInset
import com.yoke.gainful.designsystem.platform.PlatformDialog
import com.yoke.gainful.designsystem.theme.GainfulSideSheetShape
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.sheet_close
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Width of a standard end-anchored modal side sheet. */
val SideSheetWidth = 400.dp

/**
 * App-wide modal side sheet for expanded windows.
 *
 * The panel is anchored to the window's end edge, spans the available height, and slides in
 * horizontally. It shares the header, scrollable body, pinned footer, close button and safe-area
 * handling of [GainfulBottomSheet]. It has no grab handle or drag-to-dismiss; close it through the
 * close button, the scrim, or the platform back/escape gesture. [contentScrollable] and
 * [onCloseRequest] follow the same contract as [GainfulBottomSheet].
 */
@Composable
fun GainfulSideSheet(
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
    var panelWidthPx by remember { mutableIntStateOf(0) }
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
        snapshotFlow { panelWidthPx }.first { it > 0 }
        motion.enter()
    }
    LaunchedEffect(dismissRequested, dismissEnabled) {
        if (dismissRequested && dismissEnabled) requestDismiss()
    }

    PlatformDialog(
        onDismissRequest = requestClose,
        animateHostTransition = false,
    ) {
        val density = LocalDensity.current
        val composeImeInset = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val imeInset = maxOf(LocalDialogImeInset.current, composeImeInset)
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

        BoxWithConstraints(modifier = modifier.fillMaxSize().padding(bottom = imeInset)) {
            val panelFillsWidth = maxWidth <= SideSheetWidth
            val topInset = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }
            val compact = maxHeight < 500.dp
            val directionSign =
                if (LocalLayoutDirection.current == LayoutDirection.Ltr) {
                    1f
                } else {
                    -1f
                }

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
                        .align(Alignment.CenterEnd)
                        .widthIn(max = SideSheetWidth)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .graphicsLayer { alpha = if (motion.entered) 1f else 0f }
                        .onSizeChanged { panelWidthPx = it.width }
                        .offset {
                            IntOffset(
                                x = (motion.offsetFraction * panelWidthPx * directionSign).roundToInt(),
                                y = 0,
                            )
                        }.clip(GainfulSideSheetShape)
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
                                Modifier.windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.End),
                                )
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
                    fillContentHeight = true,
                    fixedHeaderModifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp),
                    scrollHeaderModifier = Modifier.padding(top = 22.dp),
                    contentWindowInsets = contentWindowInsets,
                    contentBottomPadding = if (footer == null) 24.dp else 0.dp,
                    footerWindowInsets = footerWindowInsets,
                    feedback = feedback,
                    footerModifier =
                        Modifier
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 24.dp),
                    content = content,
                )
            }
        }
    }
}
