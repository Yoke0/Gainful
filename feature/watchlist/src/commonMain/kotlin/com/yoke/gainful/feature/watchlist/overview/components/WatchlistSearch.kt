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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulTextField
import com.yoke.gainful.designsystem.components.LoadingDots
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

@Composable
internal fun WatchlistSearchBar(
    state: TextFieldState,
    focusRequester: FocusRequester,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    val focusManager = LocalFocusManager.current

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    1.dp,
                    if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape,
                )
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(DsRes.drawable.ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        GainfulTextField(
            state = state,
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
            placeholder = stringResource(Res.string.search_placeholder),
            textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = KeyboardActionHandler { focusManager.clearFocus() },
        )

        if (state.text.isNotEmpty()) {
            Box(
                modifier =
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { state.clearText() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_close),
                    contentDescription = stringResource(Res.string.clear_search),
                    modifier = Modifier.size(10.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val shape = MaterialTheme.shapes.large

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .shadow(elevation = 24.dp, shape = shape, clip = false)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.search_results),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isSearching) {
                LoadingDots(size = 4.dp, spacing = 4.dp)
            } else {
                Text(
                    text = stringResource(Res.string.search_result_count, results.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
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
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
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
            quote == null -> MaterialTheme.colorScheme.onSurfaceVariant
            quote.changePercent >= 0 -> gainColor
            else -> lossColor
        }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (showDivider) {
                        Modifier.drawBehind {
                            val stroke = 1.dp.toPx()
                            drawLine(
                                color = dividerColor,
                                start = Offset(0f, stroke / 2f),
                                end = Offset(size.width, stroke / 2f),
                                strokeWidth = stroke,
                            )
                        }
                    } else {
                        Modifier
                    },
                ).clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = asset.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = asset.pinYin.ifBlank { asset.code },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = quote?.latestPrice?.formatLocalized() ?: "--",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = quote?.let { it.changePercent.formatSigned() + "%" } ?: "--",
                style = MaterialTheme.typography.labelSmall,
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
                .clip(CircleShape)
                .background(
                    if (isFollowed) Color.Transparent else MaterialTheme.colorScheme.primaryContainer,
                )
                .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text =
                if (isFollowed) {
                    stringResource(Res.string.follow_added)
                } else {
                    stringResource(Res.string.follow_add)
                },
            style = MaterialTheme.typography.labelSmall,
            color =
                if (isFollowed) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            maxLines = 1,
        )
    }
}

private const val MAX_SEARCH_RESULTS = 6
