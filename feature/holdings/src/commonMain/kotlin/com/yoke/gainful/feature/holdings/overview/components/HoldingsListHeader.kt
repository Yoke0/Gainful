package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.Surface2
import com.yoke.gainful.designsystem.theme.TextMuted
import com.yoke.gainful.designsystem.theme.TextPrimary
import com.yoke.gainful.designsystem.theme.TextSecondary
import com.yoke.gainful.feature.holdings.overview.HoldingsSort
import com.yoke.gainful.feature.holdings.overview.label
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.closed_count
import gainful.feature.holdings.generated.resources.closed_positions
import gainful.feature.holdings.generated.resources.count_unit
import gainful.feature.holdings.generated.resources.holdings_detail_header
import gainful.feature.holdings.generated.resources.sort_content_description
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun HoldingsListHeader(
    count: Int,
    sort: HoldingsSort,
    onSortSelected: (HoldingsSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.holdings_detail_header),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            letterSpacing = 0.35.sp,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CountPill(count = count)
            Box {
                SortChip(
                    label = sort.label(),
                    expanded = expanded,
                    onClick = { expanded = true },
                )
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Surface2)
                            .border(1.dp, Border, RoundedCornerShape(12.dp)),
                ) {
                    HoldingsSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label(),
                                    fontSize = 12.sp,
                                    color = if (option == sort) Gold else TextPrimary,
                                )
                            },
                            onClick = {
                                expanded = false
                                onSortSelected(option)
                            },
                            trailingIcon =
                                if (option == sort) {
                                    {
                                        Icon(
                                            painter = painterResource(DsRes.drawable.ic_check),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = Gold,
                                        )
                                    }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClosedListHeader(count: Int) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.closed_positions),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            letterSpacing = 0.35.sp,
        )
        Text(
            text = stringResource(Res.string.closed_count, count),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextMuted,
        )
    }
}

@Composable
private fun CountPill(count: Int) {
    Row(
        modifier =
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(50))
                .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = count.toString(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = Gold,
        )
        Text(
            text = stringResource(Res.string.count_unit),
            fontSize = 10.sp,
            color = TextSecondary,
        )
    }
}

@Composable
private fun SortChip(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(Surface)
                .border(1.dp, Border, RoundedCornerShape(50))
                .clickable(
                    onClickLabel = stringResource(Res.string.sort_content_description, label),
                    onClick = onClick,
                ).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            maxLines = 1,
        )
        Icon(
            painter = painterResource(DsRes.drawable.ic_chevron_down),
            contentDescription = null,
            modifier =
                Modifier
                    .size(10.dp)
                    .rotate(if (expanded) 180f else 0f),
            tint = TextSecondary,
        )
    }
}
