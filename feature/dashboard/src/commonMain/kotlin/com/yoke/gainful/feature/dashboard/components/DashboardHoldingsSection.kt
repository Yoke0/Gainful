package com.yoke.gainful.feature.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.interaction.gainfulListRowClickable
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.ui.PnlSparkline
import com.yoke.gainful.ui.StockRow
import com.yoke.gainful.ui.StockRowData
import com.yoke.gainful.ui.StockRowHeight
import com.yoke.gainful.ui.StockRowValues
import com.yoke.gainful.ui.gainColor
import com.yoke.gainful.ui.lossColor
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.holdings_count_unit
import gainful.feature.dashboard.generated.resources.holdings_overview
import gainful.feature.dashboard.generated.resources.view_all_holdings
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

/** Number of holdings the dashboard card shows before linking to the full list. */
internal val DashboardHoldingRowLimit = 5

/** Fixed height of the "view all holdings" footer row, including its top divider. */
internal val DashboardViewAllRowHeight = 41.dp

/**
 * Deterministic height of [DashboardHoldingsSection].
 *
 * Every part of the card is fixed (header rhythm, 68dp stock rows, footer row), so the expanded
 * dashboard row can size both cards from this value instead of measuring intrinsic heights.
 */
internal fun dashboardHoldingsSectionHeight(count: Int): Dp {
    if (count <= 0) return 0.dp
    val rows = minOf(count, DashboardHoldingRowLimit)
    val footer = if (count > rows) DashboardViewAllRowHeight else 0.dp
    return DashboardCardPadding * 2f +
        DashboardCardHeaderHeight +
        DashboardCardHeaderSpacing +
        StockRowHeight * rows.toFloat() +
        footer
}

@Composable
internal fun DashboardHoldingsSection(
    holdings: List<HoldingDisplay>,
    dailyPnl: Map<String, List<Double>>,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (holdings.isEmpty()) return

    val sorted = remember(holdings) { holdings.sortedByDescending { it.totalMarketValue } }
    val visible = sorted.take(DashboardHoldingRowLimit)

    DashboardCard(
        modifier = modifier,
        contentPadding = PaddingValues(vertical = DashboardCardPadding),
    ) {
        DashboardCardHeader(
            title = stringResource(Res.string.holdings_overview),
            modifier = Modifier.padding(horizontal = DashboardCardPadding),
            trailing = { CountPill(count = holdings.size) },
        )

        visible.forEachIndexed { index, holding ->
            DashboardHoldingRow(
                holding = holding,
                dailyPnl = dailyPnl[holding.assetId].orEmpty(),
                showDivider = index != visible.lastIndex,
            )
        }

        if (sorted.size > visible.size) {
            ViewAllRow(onClick = onViewAll)
        }
    }
}

/**
 * The dashboard keeps portfolio numbers (market value and total gain) on the shared row shell,
 * so only the values and the trailing daily-PnL sparkline differ from the holdings list.
 */
@Composable
private fun DashboardHoldingRow(
    holding: HoldingDisplay,
    dailyPnl: List<Double>,
    showDivider: Boolean,
) {
    val pnlColor = if (holding.totalGain >= 0) gainColor else lossColor
    val values =
        StockRowValues(
            primary = if (holding.hasQuote) holding.totalMarketValue.formatLocalized() else "--",
            secondary = if (holding.hasQuote) holding.totalGain.formatSigned() else "--",
            primaryColor =
                if (holding.hasQuote) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            secondaryColor =
                if (holding.hasQuote) {
                    pnlColor
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    val trailing: @Composable () -> Unit = {
        if (dailyPnl.size >= 2) {
            PnlSparkline(
                values = dailyPnl,
                modifier = Modifier.fillMaxSize(),
                positiveColor = pnlColor,
                negativeColor = pnlColor,
            )
        }
    }

    StockRow(
        data = holding.toStockRowData(),
        values = values,
        showDivider = showDivider,
        contentPadding = PaddingValues(horizontal = DashboardCardPadding),
        trailing = trailing,
    )
}

@Composable
private fun ViewAllRow(onClick: () -> Unit) {
    Column {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DashboardCardPadding)
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .gainfulListRowClickable(onClick = onClick)
                    .padding(horizontal = DashboardCardPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.view_all_holdings),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun CountPill(count: Int) {
    DashboardHeaderPill {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(Res.string.holdings_count_unit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun HoldingDisplay.toStockRowData(): StockRowData =
    StockRowData(
        id = assetId,
        name = name,
        code = code,
        price = currentPrice,
        changeAmount = changeAmount,
        changePercent = changePercent,
        preClose = preClose,
        trends = trends,
        hasQuote = hasQuote,
    )
