package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulTextButton
import com.yoke.gainful.designsystem.components.GainfulTextField
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.interaction.gainfulListRowClickable
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_alert
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_search
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.clear_search
import gainful.feature.watchlist.generated.resources.follow_add
import gainful.feature.watchlist.generated.resources.follow_added
import gainful.feature.watchlist.generated.resources.search_empty
import gainful.feature.watchlist.generated.resources.search_failed
import gainful.feature.watchlist.generated.resources.search_placeholder
import gainful.feature.watchlist.generated.resources.search_result_count
import gainful.feature.watchlist.generated.resources.search_results
import gainful.feature.watchlist.generated.resources.search_retry
import gainful.feature.watchlist.generated.resources.watchlist_limit_reached_pill
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun WatchlistSearchBar(
    state: TextFieldState,
    focusRequester: FocusRequester,
    clearFocusRequester: FocusRequester,
    previousFocusRequester: FocusRequester,
    firstResultFocusRequester: FocusRequester?,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    val focusManager = LocalFocusManager.current
    val hasText = state.text.isNotEmpty()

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
                    .focusProperties {
                        if (hasText) {
                            previous = previousFocusRequester
                        }
                    }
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

        if (hasText) {
            val clearLabel = stringResource(Res.string.clear_search)
            GainfulPlainTooltip(text = clearLabel) {
                Box(
                    modifier =
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .focusRequester(clearFocusRequester)
                            .focusProperties {
                                // With no focusable result, keep Tab on the search field.
                                if (firstResultFocusRequester == null) {
                                    next = focusRequester
                                }
                            }
                            .gainfulClickable(shape = CircleShape) {
                                state.clearText()
                                // The clear button disappears once the field is empty; return
                                // focus to the field instead of letting focus fall through to the
                                // page behind the search panel.
                                focusRequester.requestFocus()
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(DsRes.drawable.ic_close),
                        contentDescription = clearLabel,
                        modifier = Modifier.size(10.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Search result dropdown. The caller must provide a bounded height; the list fills the available
 * space and scrolls when it overflows.
 */
@Composable
internal fun WatchlistSearchPanel(
    query: String,
    results: List<Asset>,
    quotes: Map<String, StockQuote>,
    followedQuoteIds: Set<String>,
    atLimit: Boolean,
    isSearching: Boolean,
    searchFailed: Boolean,
    onRetrySearch: () -> Unit,
    onResultClick: (Asset) -> Unit,
    listState: LazyListState,
    firstResultFocusRequester: FocusRequester,
    lastResultFocusRequester: FocusRequester,
    searchFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val canScrollForward by remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }
    val canScrollBackward by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    var lastResetQuery by rememberSaveable { mutableStateOf("") }
    val firstFocusableIndex = results.indexOfFirst { it.quoteId !in followedQuoteIds && !atLimit }
    val lastFocusableIndex = results.indexOfLast { it.quoteId !in followedQuoteIds && !atLimit }

    // A new query starts at the top instead of inheriting the previous scroll position. The last
    // reset query is saved so a configuration change does not overwrite the restored scroll.
    LaunchedEffect(query, results.isNotEmpty()) {
        if (results.isNotEmpty() && lastResetQuery != query) {
            listState.scrollToItem(0)
            lastResetQuery = query
        }
    }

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

        if (results.isEmpty()) {
            if (!isSearching) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                ) {
                    if (searchFailed) {
                        SearchErrorState(onRetry = onRetrySearch)
                    } else {
                        SearchEmptyState()
                    }
                }
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 4.dp),
                ) {
                    itemsIndexed(results) { index, asset ->
                        SearchResultRow(
                            asset = asset,
                            quote = quotes[asset.code],
                            isFollowed = asset.quoteId in followedQuoteIds,
                            canAdd = !atLimit,
                            showDivider = index > 0,
                            isFirstFocusable = index == firstFocusableIndex,
                            isLastFocusable = index == lastFocusableIndex,
                            firstResultFocusRequester = firstResultFocusRequester,
                            lastResultFocusRequester = lastResultFocusRequester,
                            searchFocusRequester = searchFocusRequester,
                            onClick = { onResultClick(asset) },
                        )
                    }
                }
                if (canScrollBackward) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(24.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                                Color.Transparent,
                                            ),
                                    ),
                                ),
                    )
                }
                if (canScrollForward) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(24.dp)
                                .background(
                                    Brush.verticalGradient(
                                        colors =
                                            listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ),
                                    ),
                                ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchEmptyState() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_search),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.search_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SearchErrorState(onRetry: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_alert),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.search_failed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        GainfulTextButton(
            label = stringResource(Res.string.search_retry),
            onClick = onRetry,
        )
    }
}

@Composable
private fun SearchResultRow(
    asset: Asset,
    quote: StockQuote?,
    isFollowed: Boolean,
    canAdd: Boolean,
    showDivider: Boolean,
    isFirstFocusable: Boolean,
    isLastFocusable: Boolean,
    firstResultFocusRequester: FocusRequester,
    lastResultFocusRequester: FocusRequester,
    searchFocusRequester: FocusRequester,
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
                ).then(
                    if (isFirstFocusable) {
                        Modifier.focusRequester(firstResultFocusRequester)
                    } else {
                        Modifier
                    },
                ).then(
                    if (isLastFocusable) {
                        Modifier.focusRequester(lastResultFocusRequester)
                    } else {
                        Modifier
                    },
                ).then(
                    if (isLastFocusable) {
                        // Wrap Tab back to the field instead of entering the page behind the panel.
                        Modifier.focusProperties { next = searchFocusRequester }
                    } else {
                        Modifier
                    },
                ).gainfulListRowClickable(enabled = !isFollowed && canAdd, onClick = onClick)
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

        AddPill(isFollowed = isFollowed, enabled = canAdd)
    }
}

@Composable
private fun AddPill(
    isFollowed: Boolean,
    enabled: Boolean,
) {
    Box(
        modifier =
            Modifier
                .widthIn(min = 56.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(
                    if (isFollowed || !enabled) {
                        Color.Transparent
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                )
                .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text =
                if (isFollowed) {
                    stringResource(Res.string.follow_added)
                } else if (!enabled) {
                    stringResource(Res.string.watchlist_limit_reached_pill)
                } else {
                    stringResource(Res.string.follow_add)
                },
            style = MaterialTheme.typography.labelSmall,
            color =
                if (isFollowed || !enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            maxLines = 1,
        )
    }
}
