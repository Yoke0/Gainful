package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.model.WatchlistItem
import com.yoke.gainful.timeago.rememberTimeAgoText
import gainful.core.designsystem.generated.resources.ic_drag_handle
import gainful.core.designsystem.generated.resources.ic_minus
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.drag_handle_description
import gainful.feature.watchlist.generated.resources.holding_badge
import gainful.feature.watchlist.generated.resources.remove_description
import gainful.feature.watchlist.generated.resources.watchlist_followed_ago
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

/** Row background that flashes when a newly added quote scrolls into view. */
@Composable
internal fun rememberWatchlistRowBackground(highlighted: Boolean): () -> Color {
    val background =
        animateColorAsState(
            targetValue =
                if (highlighted) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            animationSpec = tween(durationMillis = if (highlighted) 600 else 150),
            label = "watchlistRowBackground",
        )
    return { background.value }
}

@Composable
internal fun WatchlistHoldingBadge() {
    Text(
        text = stringResource(Res.string.holding_badge),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 8.dp),
    )
}

@Composable
internal fun WatchlistBadges(item: WatchlistItem) {
    if (!item.isHolding && item.followedAt <= 0L) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.isHolding) WatchlistHoldingBadge()
        if (item.followedAt > 0L) WatchlistFollowedBadge(item.followedAt)
    }
}

@Composable
internal fun WatchlistFollowedBadge(followedAt: Long) {
    if (followedAt <= 0L) return
    Text(
        text = stringResource(Res.string.watchlist_followed_ago, rememberTimeAgoText(followedAt)),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 8.dp),
    )
}

@Composable
internal fun WatchlistDragHandle(
    item: WatchlistItem,
    dragging: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.width(26.dp).height(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_drag_handle),
            contentDescription = stringResource(Res.string.drag_handle_description, item.name),
            modifier = Modifier.size(width = 14.dp, height = 20.dp),
            tint =
                if (dragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
internal fun WatchlistRemoveButton(
    item: WatchlistItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_minus),
            contentDescription = stringResource(Res.string.remove_description, item.name),
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}
