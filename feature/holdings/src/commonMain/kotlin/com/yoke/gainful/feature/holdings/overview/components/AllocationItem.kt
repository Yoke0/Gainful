package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.ui.graphics.Color
import com.yoke.gainful.designsystem.theme.Amber
import com.yoke.gainful.designsystem.theme.Blue
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Orange
import com.yoke.gainful.designsystem.theme.Pink
import com.yoke.gainful.designsystem.theme.Purple
import com.yoke.gainful.designsystem.theme.SkyBlue
import com.yoke.gainful.designsystem.theme.Teal
import com.yoke.gainful.model.HoldingDisplay
import kotlin.math.roundToInt

internal val AllocationColors =
    listOf(
        Blue,
        Gold,
        Purple,
        Teal,
        Orange,
        SkyBlue,
        Pink,
        Amber,
    )

internal data object AllocationContainerKey

internal data object AllocationTitleKey

internal data object AllocationButtonKey

internal data class AllocationSharedKey(val assetId: String)

internal data class AllocationNameKey(val assetId: String)

internal data class AllocationPctKey(val assetId: String)

internal data class AllocationItem(
    val assetId: String,
    val name: String,
    val percentage: Float,
    val color: Color,
)

internal fun buildAllocationItems(
    holdings: List<HoldingDisplay>,
    totalValue: Double,
): List<AllocationItem> {
    if (totalValue <= 0.0) return emptyList()

    return holdings
        .map { holding -> holding to (holding.totalMarketValue / totalValue * 100.0).toFloat() }
        .filter { (_, percentage) -> percentage > 0f }
        .sortedByDescending { (_, percentage) -> percentage }
        .mapIndexed { index, (holding, percentage) ->
            AllocationItem(
                assetId = holding.assetId,
                name = holding.name,
                percentage = percentage,
                color = AllocationColors[index % AllocationColors.size],
            )
        }
}

internal fun Float.formatPercentage(): String {
    val scaled = (this * 100).roundToInt()
    return "${scaled / 100}.${(scaled % 100).toString().padStart(2, '0')}"
}
