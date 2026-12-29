package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.sheet_close
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal val SheetBottomPadding = 12.dp

@Composable
internal fun sheetPanelBrush(): Brush =
    Brush.verticalGradient(
        colors =
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.colorScheme.surface,
            ),
    )

/**
 * Shared header, body and footer layout for the bottom and side sheet hosts.
 *
 * The host owns panel geometry, shape, motion and any drag handle. This function owns the slots,
 * scroll behavior, safe-area padding and compact-header placement.
 */
@Composable
internal fun ColumnScope.SheetPanelContent(
    header: (@Composable () -> Unit)?,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    footer: (@Composable () -> Unit)?,
    contentScrollable: Boolean,
    compact: Boolean,
    topInset: Dp,
    fillContentHeight: Boolean,
    fixedHeaderModifier: Modifier,
    contentWindowInsets: WindowInsets?,
    contentBottomPadding: Dp,
    footerWindowInsets: WindowInsets?,
    feedback: (@Composable () -> Unit)? = null,
    footerModifier: Modifier,
    scrollHeaderModifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val headerInScroll = compact && contentScrollable
    Spacer(modifier = Modifier.height(topInset))
    leading?.invoke()
    if (!headerInScroll) {
        SheetHeader(
            header = header,
            showCloseButton = showCloseButton,
            onDismiss = onClose,
            modifier = fixedHeaderModifier,
        )
        Spacer(modifier = Modifier.height(14.dp))
    }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = fillContentHeight),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (contentScrollable) {
                            Modifier.verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        },
                    ).padding(horizontal = 24.dp)
                    // Reserve IME space outside the scroll area, preserving other safe
                    // insets without adding a keyboard-sized empty scroll tail.
                    .then(
                        contentWindowInsets?.let { Modifier.windowInsetsPadding(it) } ?: Modifier,
                    ).padding(bottom = contentBottomPadding),
        ) {
            if (headerInScroll) {
                // In short windows the header must scroll too, so search and results remain
                // reachable even when the keyboard leaves less space than the header needs.
                SheetHeader(
                    header = header,
                    showCloseButton = showCloseButton,
                    onDismiss = onClose,
                    modifier = scrollHeaderModifier,
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
            content()
        }

        feedback?.let {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .padding(bottom = if (footer != null) SheetBottomPadding else contentBottomPadding),
                contentAlignment = Alignment.BottomCenter,
            ) {
                it()
            }
        }
    }

    if (footer != null) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        footerWindowInsets?.let { Modifier.windowInsetsPadding(it) } ?: Modifier,
                    ).then(footerModifier),
        ) {
            footer()
        }
    }
}

@Composable
internal fun SheetHeader(
    header: (@Composable () -> Unit)?,
    showCloseButton: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            header?.invoke()
        }
        if (showCloseButton) {
            Spacer(modifier = Modifier.width(10.dp))
            SheetCloseButton(onClick = onDismiss)
        }
    }
}

@Composable
internal fun SheetGrabHandle(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)),
        )
    }
}

@Composable
private fun SheetCloseButton(onClick: () -> Unit) {
    val closeLabel = stringResource(Res.string.sheet_close)
    GainfulPlainTooltip(text = closeLabel, placement = GainfulTooltipPlacement.Below) {
        Box(
            modifier =
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .gainfulClickable(shape = CircleShape, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_close),
                contentDescription = closeLabel,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
