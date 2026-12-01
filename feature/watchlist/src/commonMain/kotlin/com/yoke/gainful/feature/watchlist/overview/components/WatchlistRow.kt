package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.RedDim
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.model.WatchlistItem
import com.yoke.gainful.ui.Sparkline
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_drag_handle
import gainful.core.designsystem.generated.resources.ic_minus
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.drag_handle_description
import gainful.feature.watchlist.generated.resources.holding_badge
import gainful.feature.watchlist.generated.resources.remove_description
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

internal val WatchlistRowHeight = 68.dp

private val DraggingRowBackground = Color(0xFF18213A)

@Composable
internal fun WatchlistRow(
    item: WatchlistItem,
    editMode: Boolean,
    highlighted: Boolean,
    dragging: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    dragModifier: Modifier = Modifier,
) {
    val isPositive = item.changeAmount >= 0
    val changeColor =
        when {
            !item.hasQuote -> TextMuted
            isPositive -> gainColor
            else -> lossColor
        }

    val background by animateColorAsState(
        targetValue =
            when {
                dragging -> DraggingRowBackground
                highlighted -> Gold.copy(alpha = 0.18f)
                else -> Card
            },
        animationSpec = tween(durationMillis = if (highlighted) 600 else 150),
        label = "watchlistRowBackground",
    )

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(WatchlistRowHeight)
                .then(
                    if (dragging) {
                        Modifier.shadow(elevation = 14.dp, shape = RoundedCornerShape(10.dp), clip = false)
                    } else {
                        Modifier
                    },
                )
                .background(background)
                .then(
                    if (showDivider) {
                        Modifier.drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(
                                color = TextMuted.copy(alpha = 0.10f),
                                start = Offset(0f, size.height - stroke / 2f),
                                end = Offset(size.width, size.height - stroke / 2f),
                                strokeWidth = stroke,
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (editMode) 46.dp else 14.dp,
                        end = if (editMode) 10.dp else 14.dp,
                    ).clickable(enabled = !editMode, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isHolding) {
                        HoldingBadge()
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = item.pinYin.ifBlank { item.code },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextMuted,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            QuoteColumn(item = item, changeColor = changeColor)

            if (editMode) {
                DragHandle(item = item, dragging = dragging, modifier = dragModifier)
            } else if (item.hasQuote && item.trends.size >= 2) {
                Sparkline(
                    trends = item.trends,
                    preClose = item.preClose,
                    modifier = Modifier.width(54.dp).height(28.dp),
                    strokeColor = changeColor,
                    gradientFill = true,
                )
            } else {
                Spacer(modifier = Modifier.width(54.dp).height(28.dp))
            }
        }

        if (editMode) {
            RemoveButton(
                item = item,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
                onClick = onRemove,
            )
        }
    }
}

@Composable
private fun QuoteColumn(
    item: WatchlistItem,
    changeColor: Color,
) {
    Column(
        modifier = Modifier.width(96.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = if (item.hasQuote) item.price.formatLocalized() else "--",
            fontSize = 16.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = if (item.hasQuote) item.changeAmount.formatSigned() else "--",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = changeColor,
                maxLines = 1,
            )
            if (item.hasQuote) {
                Text(
                    text = item.changePercent.formatSigned() + "%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = changeColor.copy(alpha = 0.92f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HoldingBadge() {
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
private fun DragHandle(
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
private fun RemoveButton(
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
