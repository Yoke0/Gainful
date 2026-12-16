package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextPrimary

internal val DashboardCardShape = RoundedCornerShape(16.dp)
internal val DashboardCardPadding = 16.dp
internal val DashboardCardHeaderHeight = 28.dp
internal val DashboardCardHeaderSpacing = 12.dp

/**
 * Shared shell for dashboard cards.
 *
 * Every dashboard card uses the same radius, background, border, padding and header
 * rhythm. [decoration] draws behind the content, so callers can cache gradients and strokes
 * in `drawWithCache` instead of adding a decoration canvas node.
 */
@Composable
internal fun DashboardCard(
    modifier: Modifier = Modifier,
    fillContentHeight: Boolean = false,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    decoration: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(DashboardCardShape)
                .background(Card)
                .border(1.dp, Border, DashboardCardShape)
                .then(decoration),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (fillContentHeight) Modifier.fillMaxHeight() else Modifier)
                    .padding(DashboardCardPadding),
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
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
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
                .clip(RoundedCornerShape(50))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(50))
                .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}
