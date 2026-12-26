package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.sheet_close
import org.jetbrains.compose.resources.stringResource

/**
 * Centered variant of the app-wide sheet for wide windows.
 *
 * It keeps the same header, scrollable content, and pinned footer slots as [GainfulBottomSheet],
 * but renders as an extra-large rounded card in the middle of the window. There is no grab handle
 * or drag-to-dismiss; dismissal comes from the close button, the scrim, or the platform back
 * gesture. The dialog host's own transition animates the card in and out. The card is capped at
 * [maxWidth], which defaults to [SheetMaxWidth].
 */
@Composable
fun GainfulCenteredSheet(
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
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentDismissEnabled by rememberUpdatedState(dismissEnabled)
    val dismissGuard = remember { SheetDismissGuard() }
    val requestDismiss: () -> Unit = {
        dismissGuard.requestDismiss(currentDismissEnabled) { currentOnDismiss() }
    }

    LaunchedEffect(dismissRequested, dismissEnabled) {
        if (dismissRequested) requestDismiss()
    }

    PlatformSheetDialog(onDismissRequest = requestDismiss) {
        val density = LocalDensity.current
        val composeImeInset = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val imeInset = maxOf(LocalSheetImeInset.current, composeImeInset)
        val cardShape = MaterialTheme.shapes.extraLarge

        Box(
            modifier = modifier.fillMaxSize().padding(bottom = imeInset),
        ) {
            // Transparent scrim tap target; the dialog itself already dims the content behind it.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = stringResource(Res.string.sheet_close),
                            onClick = requestDismiss,
                        ),
            )

            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val panelMaxHeight = maxHeight * 0.84f
                val compact = maxHeight < 500.dp

                Column(
                    modifier =
                        Modifier
                            .widthIn(max = maxWidth)
                            .fillMaxWidth()
                            .heightIn(max = panelMaxHeight)
                            .clip(cardShape)
                            .background(sheetPanelBrush())
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                            // Keep taps on the card from reaching the scrim below it.
                            .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    if (!compact) {
                        SheetHeader(
                            header = header,
                            showCloseButton = showCloseButton && dismissEnabled,
                            onDismiss = requestDismiss,
                            modifier =
                                Modifier.padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 22.dp,
                                ),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp)
                                .padding(bottom = if (footer == null) 24.dp else 0.dp),
                    ) {
                        if (compact) {
                            SheetHeader(
                                header = header,
                                showCloseButton = showCloseButton && dismissEnabled,
                                onDismiss = requestDismiss,
                                modifier = Modifier.padding(top = 22.dp),
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                        content()
                    }

                    if (footer != null) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(bottom = 24.dp),
                        ) {
                            footer()
                        }
                    }
                }
            }
        }
    }
}
