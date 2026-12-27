package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.back
import gainful.core.designsystem.generated.resources.ic_arrow_back
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

val DefaultTopAppBarHeight = 56.dp
val CompactTopAppBarHeight = 40.dp

/**
 * Height of the current top app bar.
 *
 * Desktop hosts with overlay title-bar chrome can provide [CompactTopAppBarHeight] so the header
 * sits closer to the native title bar.
 */
val LocalTopAppBarHeight = compositionLocalOf { DefaultTopAppBarHeight }

/**
 * Height of the native window title bar that app content must keep clear of.
 *
 * Desktop hosts with overlay title-bar chrome provide their title-bar height so app surfaces can
 * align below the native window controls. Mobile keeps the default.
 */
val LocalWindowTitleBarHeight = compositionLocalOf { 0.dp }

@Composable
fun GainfulTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigationIcon: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val topAppBarHeight = LocalTopAppBarHeight.current

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(topAppBarHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (navigationIcon != null) {
            navigationIcon()
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alignByBaseline(),
            )

            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }

        actions()
    }
}

@Composable
fun BackNavigationIcon(
    onClick: () -> Unit,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val label = contentDescription ?: stringResource(Res.string.back)

    GainfulPlainTooltip(text = label, placement = GainfulTooltipPlacement.Below) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .gainfulClickable(shape = CircleShape, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_back),
                contentDescription = label,
                modifier = Modifier.size(18.dp),
                tint =
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (enabled) 1f else 0.4f,
                    ),
            )
        }
    }
}

@Preview
@Composable
private fun GainfulTopAppBarPreview() {
    GainfulTheme {
        GainfulTopAppBar(
            title = "Dashboard",
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
        )
    }
}

@Preview
@Composable
private fun GainfulTopAppBarWithBackPreview() {
    GainfulTheme {
        GainfulTopAppBar(
            title = "Stock Detail",
            navigationIcon = { BackNavigationIcon(onClick = {}) },
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
        )
    }
}

@Preview
@Composable
private fun GainfulTopAppBarWithSubtitlePreview() {
    GainfulTheme {
        GainfulTopAppBar(
            title = "AAPL",
            subtitle = "Apple Inc.",
            navigationIcon = { BackNavigationIcon(onClick = {}) },
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
        )
    }
}

@Preview
@Composable
private fun GainfulTopAppBarWithActionsPreview() {
    GainfulTheme {
        GainfulTopAppBar(
            title = "Transactions",
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            actions = {
                Box(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
        )
    }
}
