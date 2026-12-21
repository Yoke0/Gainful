package com.yoke.gainful.feature.holdings.detail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatCompact
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.feature.holdings.detail.StockDetailUiState
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.amplitude
import gainful.feature.holdings.generated.resources.circulating_market_cap
import gainful.feature.holdings.generated.resources.no_data
import gainful.feature.holdings.generated.resources.pb_ratio
import gainful.feature.holdings.generated.resources.pe_dynamic
import gainful.feature.holdings.generated.resources.quote_data
import gainful.feature.holdings.generated.resources.quote_trade_group
import gainful.feature.holdings.generated.resources.quote_valuation_group
import gainful.feature.holdings.generated.resources.total_market_cap
import gainful.feature.holdings.generated.resources.turnover
import gainful.feature.holdings.generated.resources.turnover_rate
import gainful.feature.holdings.generated.resources.volume
import gainful.feature.holdings.generated.resources.volume_lot_format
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
        Spacer(modifier = Modifier.height(8.dp))

        if (!state.hasQuote) {
            Text(
                text = stringResource(Res.string.no_data),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            return@Column
        }

        MetricGroup(title = stringResource(Res.string.quote_trade_group)) {
            MetricRow(
                firstLabel = stringResource(Res.string.volume),
                firstValue =
                    stringResource(
                        Res.string.volume_lot_format,
                        state.volume.toDouble().formatCompact(),
                    ),
                secondLabel = stringResource(Res.string.turnover),
                secondValue = state.turnover.formatCompact(),
            )
            MetricDivider()
            MetricRow(
                firstLabel = stringResource(Res.string.turnover_rate),
                firstValue = "${state.turnoverRate.formatLocalized()}%",
                secondLabel = stringResource(Res.string.amplitude),
                secondValue = "${state.amplitude.formatLocalized()}%",
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        MetricGroup(title = stringResource(Res.string.quote_valuation_group)) {
            MetricRow(
                firstLabel = stringResource(Res.string.total_market_cap),
                firstValue = state.totalMarketCap.compactOrDash(),
                secondLabel = stringResource(Res.string.circulating_market_cap),
                secondValue = state.circulatingMarketCap.compactOrDash(),
            )
            MetricDivider()
            MetricRow(
                firstLabel = stringResource(Res.string.pe_dynamic),
                firstValue = state.peDynamic.takeIf { it.isFinite() && it != 0.0 }?.formatLocalized() ?: "--",
                secondLabel = stringResource(Res.string.pb_ratio),
                secondValue = state.pb.takeIf { it.isFinite() && it > 0.0 }?.formatLocalized() ?: "--",
            )
        }
    }
}

private fun Double.compactOrDash(): String = if (isFinite() && this > 0.0) formatCompact() else "--"

@Composable
private fun MetricGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun MetricRow(
    firstLabel: String,
    firstValue: String,
    secondLabel: String,
    secondValue: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MetricCell(
            label = firstLabel,
            value = firstValue,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier =
                Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        )
        MetricCell(
            label = secondLabel,
            value = secondValue,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
