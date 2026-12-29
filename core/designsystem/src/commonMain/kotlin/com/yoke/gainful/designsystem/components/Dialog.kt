package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulScrimClickable
import com.yoke.gainful.designsystem.platform.LocalDialogImeInset
import com.yoke.gainful.designsystem.platform.PlatformDialog
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.sheet_close
import org.jetbrains.compose.resources.stringResource

/**
 * Standard modal dialog with a card capped at [OverlayMaxWidth].
 *
 * The card scrolls when its content exceeds the available height, and dismisses from the scrim,
 * back/escape, or [onDismiss].
 */
@Composable
fun GainfulDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String,
    titleAlign: TextAlign = TextAlign.Start,
    content: @Composable ColumnScope.() -> Unit = {},
    buttons: @Composable () -> Unit,
    feedback: (@Composable () -> Unit)? = null,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    // Callers may ignore a dismissal while a dialog action is in progress, so retry later.
    val requestDismiss: () -> Unit = { currentOnDismiss() }

    PlatformDialog(onDismissRequest = requestDismiss) {
        val density = LocalDensity.current
        val composeImeInset = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val imeInset = maxOf(LocalDialogImeInset.current, composeImeInset)

        Box(
            modifier = Modifier.fillMaxSize().padding(bottom = imeInset),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .gainfulScrimClickable(
                            onClickLabel = stringResource(Res.string.sheet_close),
                            onClick = requestDismiss,
                        ),
            )

            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))
                        .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val cardShape = MaterialTheme.shapes.extraLarge
                val panelMaxHeight = maxHeight * 0.84f

                Column(
                    modifier =
                        modifier
                            .widthIn(max = OverlayMaxWidth)
                            .fillMaxWidth()
                            .heightIn(max = panelMaxHeight)
                            .clip(cardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = titleAlign,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Column { content() }

                    buttons()
                }
            }

            feedback?.let {
                Box(
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    it()
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmColor: Color = MaterialTheme.colorScheme.error,
    confirmContentColor: Color = MaterialTheme.colorScheme.onError,
    content: @Composable () -> Unit,
) {
    GainfulDialog(
        onDismiss = onDismiss,
        title = title,
        content = { content() },
        buttons = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryButton(
                    label = dismissText,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                PrimaryButton(
                    label = confirmText,
                    modifier = Modifier.weight(1f),
                    color = confirmColor,
                    contentColor = confirmContentColor,
                    onClick = onConfirm,
                )
            }
        },
    )
}
