package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

internal val DashboardCardPadding = 16.dp
internal val DashboardCardHeaderHeight = 28.dp
internal val DashboardCardHeaderSpacing = 12.dp

/**
 * Shared shell for dashboard cards.
 *
 * Every dashboard card uses the same radius, background, border and header rhythm. [contentPadding]
 * defaults to [DashboardCardPadding] on all sides; cards with a full-bleed footer row can pass a
 * vertical-only padding and inset their own content horizontally. [decoration] draws behind the
 * content, so callers can cache gradients and strokes in `drawWithCache` instead of adding a
 * decoration canvas node.
 */
@Composable
internal fun DashboardCard(
    modifier: Modifier = Modifier,
    fillContentHeight: Boolean = false,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    decoration: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(DashboardCardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                .then(decoration),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (fillContentHeight) Modifier.fillMaxHeight() else Modifier)
                    .padding(contentPadding),
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

/**
 * Fixed 28dp header row used by every dashboard card.
 *
 * The trailing slot is intended for a [DashboardHeaderPill], so the top-right
 * element has the same height and shape across the dashboard.
 */
@Composable
internal fun DashboardCardHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(DashboardCardHeaderHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        trailing?.invoke()
    }
    Spacer(modifier = Modifier.height(DashboardCardHeaderSpacing))
}

@Composable
internal fun DashboardHeaderPill(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .height(DashboardCardHeaderHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}
