package com.yoke.gainful.feature.holdings.overview

sealed interface HoldingsIntent {
    data object Refresh : HoldingsIntent

    data object RetryLoad : HoldingsIntent

    data class SetSort(val sort: HoldingsSort) : HoldingsIntent

    data class OpenHoldingDetail(val assetId: String) : HoldingsIntent

    data class OpenClosedDetail(val assetId: String) : HoldingsIntent

    data object DismissDetail : HoldingsIntent

    data object OpenAllocation : HoldingsIntent

    data object DismissAllocation : HoldingsIntent
}
