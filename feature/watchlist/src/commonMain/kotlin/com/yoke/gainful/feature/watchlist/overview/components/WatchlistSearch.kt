package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.GoldDim
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_search
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.clear_search
import gainful.feature.watchlist.generated.resources.follow_add
import gainful.feature.watchlist.generated.resources.follow_added
import gainful.feature.watchlist.generated.resources.search_empty
import gainful.feature.watchlist.generated.resources.search_placeholder
import gainful.feature.watchlist.generated.resources.search_result_count
import gainful.feature.watchlist.generated.resources.search_results
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

// MVI String state is authoritative; defer state-based migration until the ViewModel owns
// TextFieldState, because an asynchronous two-way bridge can lose newer edits.
@Suppress("DEPRECATION")
@Composable
internal fun WatchlistSearchBar(
    query: String,
    focusRequester: FocusRequester,
    onQueryChanged: (String) -> Unit,
    onClear: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(Surface)
                .border(1.dp, if (focused) Gold.copy(alpha = 0.5f) else Border, shape)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = TextMuted,
        )

        BasicTextField(
            value = query,
            onValueChange = onQueryChanged,
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            textStyle = TextStyle(fontSize = 14.sp, color = TextPrimary),
            cursorBrush = SolidColor(Gold),
            singleLine = true,
            decorationBox = { innerTextField ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.search_placeholder),
                            fontSize = 14.sp,
                            color = TextMuted,
                        )
                    }
                    innerTextField()
                }
            },
        )

        if (query.isNotEmpty()) {
            Box(
                modifier =
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(TextSecondary.copy(alpha = 0.14f))
                        .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_close),
                    contentDescription = stringResource(Res.string.clear_search),
                    modifier = Modifier.size(10.dp),
                    tint = TextSecondary,
                )
            }
        }
    }
}

@Composable
internal fun WatchlistSearchPanel(
    results: List<Asset>,
    quotes: Map<String, StockQuote>,
    followedQuoteIds: Set<String>,
    isSearching: Boolean,
    onResultClick: (Asset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayed = results.take(MAX_SEARCH_RESULTS)
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .shadow(elevation = 24.dp, shape = shape, clip = false)
                .clip(shape)
                .background(Card)
                .border(1.dp, Border, shape),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.search_results),
                fontSize = 10.5.sp,
                letterSpacing = 0.8.sp,
                color = TextMuted,
            )
            if (isSearching) {
                LoadingDots(size = 4.dp, spacing = 3.dp)
            } else {
                Text(
                    text = stringResource(Res.string.search_result_count, results.size),
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Gold,
                )
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 330.dp)
                    .verticalScroll(rememberScrollState()),
        ) {
            if (displayed.isEmpty()) {
                if (!isSearching) {
                    Text(
                        text = stringResource(Res.string.search_empty),
                        fontSize = 11.5.sp,
                        color = TextMuted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 20.dp),
                    )
                }
            } else {
                displayed.forEachIndexed { index, asset ->
                    SearchResultRow(
                        asset = asset,
                        quote = quotes[asset.code],
                        isFollowed = asset.quoteId in followedQuoteIds,
                        showDivider = index > 0,
                        onClick = { onResultClick(asset) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    asset: Asset,
    quote: StockQuote?,
    isFollowed: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val changeColor =
        when {
            quote == null -> TextMuted
            quote.changePercent >= 0 -> gainColor
            else -> lossColor
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (showDivider) {
                        Modifier.drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(
                                color = TextMuted.copy(alpha = 0.09f),
                                start = Offset(0f, stroke / 2f),
                                end = Offset(size.width, stroke / 2f),
                                strokeWidth = stroke,
                            )
                        }
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = asset.name,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = asset.pinYin.ifBlank { asset.code },
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted,
                letterSpacing = 0.2.sp,
                maxLines = 1,
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = quote?.latestPrice?.formatLocalized() ?: "--",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = TextPrimary,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = quote?.let { it.changePercent.formatSigned() + "%" } ?: "--",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = changeColor,
                maxLines = 1,
            )
        }

        AddPill(isFollowed = isFollowed)
    }
}

@Composable
private fun AddPill(isFollowed: Boolean) {
    Box(
        modifier =
            Modifier
                .widthIn(min = 56.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .background(if (isFollowed) Color.Transparent else GoldDim)
                .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text =
                if (isFollowed) {
                    stringResource(Res.string.follow_added)
                } else {
                    stringResource(Res.string.follow_add)
                },
            fontSize = 11.sp,
            fontWeight = if (isFollowed) FontWeight.Medium else FontWeight.Bold,
            color = if (isFollowed) TextMuted else Gold,
            maxLines = 1,
        )
    }
}

private const val MAX_SEARCH_RESULTS = 6
