package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulDropdownMenu
import com.yoke.gainful.designsystem.components.GainfulDropdownMenuItem
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.feature.holdings.overview.HoldingsSort
import com.yoke.gainful.feature.holdings.overview.label
import gainful.core.designsystem.generated.resources.ic_chevron_down
import gainful.feature.holdings.generated.resources.Res
import gainful.feature.holdings.generated.resources.closed_count
import gainful.feature.holdings.generated.resources.closed_positions
import gainful.feature.holdings.generated.resources.count_unit
import gainful.feature.holdings.generated.resources.holdings_detail_header
import gainful.feature.holdings.generated.resources.sort_by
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
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                GainfulDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    width = 184.dp,
                    header = stringResource(Res.string.sort_by),
                ) {
                    HoldingsSort.entries.forEach { option ->
                        GainfulDropdownMenuItem(
                            label = option.label(),
                            selected = option == sort,
                            onClick = {
                                expanded = false
                                onSortSelected(option)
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
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(Res.string.closed_count, count),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CountPill(count: Int) {
    Row(
        modifier =
            Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(Res.string.count_unit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SortChip(
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val containerColor =
        if (expanded) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    val borderColor =
        if (expanded) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    val contentColor =
        if (expanded) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Row(
        modifier =
            Modifier
                .height(32.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape)
                .gainfulClickable(
                    shape = CircleShape,
                    onClickLabel = stringResource(Res.string.sort_content_description, label),
                    onClick = onClick,
                ).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
        Icon(
            painter = painterResource(DsRes.drawable.ic_chevron_down),
            contentDescription = null,
            modifier =
                Modifier
                    .size(10.dp)
                    .rotate(if (expanded) 180f else 0f),
            tint = contentColor,
        )
    }
}
