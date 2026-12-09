package com.yoke.gainful.feature.holdings.overview

import androidx.compose.runtime.Composable
import com.yoke.gainful.model.HoldingDisplay
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.sort_change
import gainful.feature.holdings.generated.resources.sort_day_pnl
import gainful.feature.holdings.generated.resources.sort_market_value
import gainful.feature.holdings.generated.resources.sort_quantity
import org.jetbrains.compose.resources.stringResource

enum class HoldingsSort {
    Quantity,
    MarketValue,
    DayPnl,
    ChangePercent,
}

@Composable
internal fun HoldingsSort.label(): String =
    when (this) {
        HoldingsSort.Quantity -> stringResource(Res.string.sort_quantity)
        HoldingsSort.MarketValue -> stringResource(Res.string.sort_market_value)
        HoldingsSort.DayPnl -> stringResource(Res.string.sort_day_pnl)
        HoldingsSort.ChangePercent -> stringResource(Res.string.sort_change)
    }

internal fun List<HoldingDisplay>.sortedBySort(sort: HoldingsSort): List<HoldingDisplay> {
    val nameOf: (HoldingDisplay) -> String = { it.pinYin.ifBlank { it.name } }
    return when (sort) {
        HoldingsSort.Quantity -> {
            sortedWith(compareByDescending<HoldingDisplay> { it.quantity }.thenBy(nameOf))
        }

        HoldingsSort.MarketValue -> {
            sortedWith(compareByDescending<HoldingDisplay> { it.totalMarketValue }.thenBy(nameOf))
        }

        HoldingsSort.DayPnl -> {
            sortedWith(compareByDescending<HoldingDisplay> { it.dayPnl }.thenBy(nameOf))
        }

        HoldingsSort.ChangePercent -> {
            sortedWith(compareByDescending<HoldingDisplay> { it.changePercent }.thenBy(nameOf))
        }
    }
}
