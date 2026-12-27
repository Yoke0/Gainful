package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.back_to_calendar
import gainful.core.ui.generated.resources.next_year
import gainful.core.ui.generated.resources.previous_year
import gainful.core.ui.generated.resources.select_month
import gainful.core.ui.generated.resources.year_format
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun MonthPickerPanel(
    year: Int,
    selectedMonth: Int,
    today: LocalDate,
    monthNames: List<String>,
    selectableToTodayOnly: Boolean,
    onPrevYear: () -> Unit,
    onNextYear: () -> Unit,
    onSelectMonth: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val canGoNextYear = !selectableToTodayOnly || year < today.year
    val canGoPrevYear = year > 1

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PickerSectionLabel(stringResource(Res.string.select_month))
            Row(
                modifier =
                    Modifier
                        .gainfulClickable(shape = MaterialTheme.shapes.small, onClick = onBack)
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(DsRes.drawable.ic_chevron_left),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.back_to_calendar),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PickerNavButton(
                    icon = painterResource(DsRes.drawable.ic_chevron_left),
                    contentDescription = stringResource(Res.string.previous_year),
                    enabled = canGoPrevYear,
                    onClick = onPrevYear,
                )
                Text(
                    text = stringResource(Res.string.year_format, year),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                PickerNavButton(
                    icon = painterResource(DsRes.drawable.ic_chevron_right),
                    contentDescription = stringResource(Res.string.next_year),
                    enabled = canGoNextYear,
                    onClick = onNextYear,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(4) { col ->
                            val month = row * 4 + col
                            val enabled =
                                !selectableToTodayOnly ||
                                    year < today.year ||
                                    (year == today.year && month <= today.month.number - 1)
                            MonthPickerCell(
                                label = monthNames[month],
                                selected = month == selectedMonth && enabled,
                                enabled = enabled,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectMonth(month) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthPickerCell(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier =
            modifier
                .height(72.dp)
                .clip(shape)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                )
                .border(
                    width = 1.dp,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    shape = shape,
                ).gainfulClickable(shape = shape, enabled = enabled, onClick = onClick)
                .semantics {
                    this.selected = selected
                    if (!enabled) disabled()
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color =
                when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
        )
    }
}
