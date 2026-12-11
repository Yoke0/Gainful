package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatCompact
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.amplitude
import gainful.feature.holdings.generated.resources.circulating_market_cap
import gainful.feature.holdings.generated.resources.high_price
import gainful.feature.holdings.generated.resources.low_price
import gainful.feature.holdings.generated.resources.open_price
import gainful.feature.holdings.generated.resources.pb_ratio
import gainful.feature.holdings.generated.resources.pre_close
import gainful.feature.holdings.generated.resources.quote_data
import gainful.feature.holdings.generated.resources.total_market_cap
import gainful.feature.holdings.generated.resources.turnover
import gainful.feature.holdings.generated.resources.turnover_rate
import gainful.feature.holdings.generated.resources.volume
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuoteDataCard(state: StockDetailUiState.Success) {
    Column(
        modifier =
            Modifier
                .detailCard()
                .padding(16.dp),
    ) {
        SectionTitle(stringResource(Res.string.quote_data))
        Spacer(modifier = Modifier.height(14.dp))

        val items =
            listOf(
                stringResource(Res.string.open_price) to if (state.hasQuote) state.open.formatLocalized() else "--",
                stringResource(Res.string.pre_close) to if (state.hasQuote) state.preClose.formatLocalized() else "--",
                stringResource(Res.string.high_price) to if (state.hasQuote) state.high.formatLocalized() else "--",
                stringResource(Res.string.low_price) to if (state.hasQuote) state.low.formatLocalized() else "--",
                stringResource(Res.string.volume) to
                    if (state.hasQuote) state.volume.toDouble().formatCompact() else "--",
                stringResource(Res.string.turnover) to if (state.hasQuote) state.turnover.formatCompact() else "--",
                stringResource(Res.string.turnover_rate) to
                    if (state.hasQuote) "${state.turnoverRate.formatLocalized()}%" else "--",
                stringResource(Res.string.amplitude) to
                    if (state.hasQuote) "${state.amplitude.formatLocalized()}%" else "--",
                stringResource(Res.string.total_market_cap) to
                    if (state.hasQuote) state.totalMarketCap.formatCompact() else "--",
                stringResource(Res.string.circulating_market_cap) to
                    if (state.hasQuote) state.circulatingMarketCap.formatCompact() else "--",
                stringResource(Res.string.pb_ratio) to
                    (state.quote?.pb?.takeIf { it > 0.0 }?.formatLocalized() ?: "--"),
            )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { (label, value) ->
                        QuoteCell(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = TextMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
