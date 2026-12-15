package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.RedDim
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.model.WatchlistItem
import gainful.core.designsystem.generated.resources.ic_drag_handle
import gainful.core.designsystem.generated.resources.ic_minus
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.drag_handle_description
import gainful.feature.watchlist.generated.resources.holding_badge
import gainful.feature.watchlist.generated.resources.remove_description
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

/** Background of the floating row while it is being dragged. */
internal val DraggingRowBackground = Color(0xFF18213A)

/** Row background that flashes when a newly added quote scrolls into view. */
@Composable
internal fun watchlistRowBackground(highlighted: Boolean): Color {
    val background by
        animateColorAsState(
            targetValue = if (highlighted) Gold.copy(alpha = 0.18f) else Card,
            animationSpec = tween(durationMillis = if (highlighted) 600 else 150),
            label = "watchlistRowBackground",
        )
    return background
}

@Composable
internal fun WatchlistHoldingBadge() {
    Text(
        text = stringResource(Res.string.holding_badge),
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = Gold,
        lineHeight = 14.sp,
        modifier =
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(GoldDim)
                .padding(horizontal = 7.dp, vertical = 1.dp),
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
            tint = if (dragging) Gold else TextMuted,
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
                .background(RedDim)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_minus),
            contentDescription = stringResource(Res.string.remove_description, item.name),
            modifier = Modifier.size(12.dp),
            tint = GainRed,
        )
    }
}
