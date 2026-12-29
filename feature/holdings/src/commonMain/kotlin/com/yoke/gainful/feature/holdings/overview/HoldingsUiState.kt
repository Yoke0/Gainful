package com.yoke.gainful.feature.holdings.overview

import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.model.ClosedPosition
import com.yoke.gainful.model.HoldingDisplay
import com.yoke.gainful.model.Transaction

sealed interface SelectedDetail {
    val assetId: String

    data class Holding(override val assetId: String) : SelectedDetail

    data class Closed(override val assetId: String) : SelectedDetail
}

sealed interface HoldingsEvent {
    data object Refreshed : HoldingsEvent

    data object RefreshFailed : HoldingsEvent
}

data class HoldingsUiState(
    val holdings: List<HoldingDisplay> = emptyList(),
    val loadError: Failure? = null,
    val closedPositions: List<ClosedPosition> = emptyList(),
    val totalValue: Double = 0.0,
    val holdingPnl: Double = 0.0,
    val holdingPnlPct: Double = 0.0,
    val totalDayPnl: Double = 0.0,
    val totalDayPnlPct: Double = 0.0,
    val sort: HoldingsSort = HoldingsSort.Quantity,
    val isRefreshing: Boolean = false,
    val isAllocationOpen: Boolean = false,
    val selectedDetail: SelectedDetail? = null,
    val detailTransactions: List<Transaction> = emptyList(),
)
