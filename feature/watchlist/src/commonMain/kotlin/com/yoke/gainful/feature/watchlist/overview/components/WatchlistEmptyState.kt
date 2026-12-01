package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.components.WatchlistIcon
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import gainful.core.designsystem.generated.resources.ic_filter
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.empty_action
import gainful.feature.watchlist.generated.resources.empty_desc
import gainful.feature.watchlist.generated.resources.empty_title
import gainful.feature.watchlist.generated.resources.filtered_empty_action
import gainful.feature.watchlist.generated.resources.filtered_empty_desc
import gainful.feature.watchlist.generated.resources.filtered_empty_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun WatchlistEmptyState(onSearch: () -> Unit) {
    WatchlistEmptyCard(
        icon = {
            WatchlistIcon(isSelected = true, iconSize = 28.dp)
        },
        title = stringResource(Res.string.empty_title),
        description = stringResource(Res.string.empty_desc),
        actionLabel = stringResource(Res.string.empty_action),
        onAction = onSearch,
    )
}

@Composable
internal fun WatchlistFilteredEmptyState(onShowHoldings: () -> Unit) {
    WatchlistEmptyCard(
        icon = {
            Icon(
                painter = painterResource(DsRes.drawable.ic_filter),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = Gold,
            )
        },
        title = stringResource(Res.string.filtered_empty_title),
        description = stringResource(Res.string.filtered_empty_desc),
        actionLabel = stringResource(Res.string.filtered_empty_action),
        onAction = onShowHoldings,
    )
}

@Composable
private fun WatchlistEmptyCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
                .clip(shape)
                .background(Card)
                .border(1.dp, Color.White.copy(alpha = 0.04f), shape)
                .padding(horizontal = 24.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(GoldDim),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = description,
            fontSize = 12.sp,
            lineHeight = 21.sp,
            color = TextMuted,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier =
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(GoldDim)
                    .border(1.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Gold,
            )
        }
    }
}
