package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fixed width of the secondary action in a two-action sheet footer. */
val SheetFooterSecondaryWidth = 96.dp

/**
 * Shared bottom action bar for modal sheets.
 *
 * A single action spans the full footer width. With both actions, the secondary action keeps
 * [SheetFooterSecondaryWidth] and the primary action fills the remaining space. Both actions stack
 * vertically when the footer is narrow or the font scale is large.
 */
@Composable
fun GainfulSheetFooter(
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    primaryLoading: Boolean = false,
    primaryDanger: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
    supportingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val buttonHeight = maxOf(48.dp, with(density) { 24.sp.toDp() } + 16.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(modifier = Modifier.height(12.dp))
        supportingContent?.invoke()
        if (supportingContent != null) {
            Spacer(modifier = Modifier.height(8.dp))
        }

        val primary = primaryLabel
        val primaryAction = onPrimary
        val secondary = secondaryLabel
        val secondaryAction = onSecondary
        if (primary != null && primaryAction != null && secondary != null && secondaryAction != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stacked = maxWidth / density.fontScale < 250.dp
                val secondaryButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                    SecondaryButton(
                        label = secondary,
                        modifier = buttonModifier,
                        height = buttonHeight,
                        enabled = secondaryEnabled,
                        onClick = secondaryAction,
                    )
                }
                val primaryButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                    PrimaryButton(
                        label = primary,
                        modifier = buttonModifier,
                        color =
                            if (primaryDanger) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        contentColor =
                            if (primaryDanger) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            },
                        enabled = primaryEnabled,
                        height = buttonHeight,
                        loading = primaryLoading,
                        onClick = primaryAction,
                    )
                }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        secondaryButton(Modifier.fillMaxWidth())
                        primaryButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        secondaryButton(Modifier.width(SheetFooterSecondaryWidth))
                        primaryButton(Modifier.weight(1f))
                    }
                }
            }
        } else if (primary != null && primaryAction != null) {
            PrimaryButton(
                label = primary,
                modifier = Modifier.fillMaxWidth(),
                color =
                    if (primaryDanger) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                contentColor =
                    if (primaryDanger) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                enabled = primaryEnabled,
                height = buttonHeight,
                loading = primaryLoading,
                onClick = primaryAction,
            )
        } else if (secondary != null && secondaryAction != null) {
            SecondaryButton(
                label = secondary,
                modifier = Modifier.fillMaxWidth(),
                height = buttonHeight,
                enabled = secondaryEnabled,
                onClick = secondaryAction,
            )
        }
    }
}
