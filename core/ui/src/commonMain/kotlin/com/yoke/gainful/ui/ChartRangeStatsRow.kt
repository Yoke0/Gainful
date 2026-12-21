package com.yoke.gainful.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.range_change
import gainful.core.ui.generated.resources.range_high
import gainful.core.ui.generated.resources.range_low
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChartRangeStatsRow(stats: ChartRangeStats) {
    val changeColor = if (stats.changePercent >= 0) gainColor else lossColor
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        modifier = Modifier.fillMaxWidth().heightIn(min = ChartIndicatorRowHeight),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.range_change, "${stats.changePercent.formatSigned()}%"),
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = changeColor,
            maxLines = 1,
        )
        Text(text = "·", fontSize = 10.5.sp, lineHeight = 13.sp, color = muted)
        Text(
            text = stringResource(Res.string.range_high, stats.high.formatLocalized()),
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontFamily = FontFamily.Monospace,
            color = muted,
            maxLines = 1,
        )
        Text(text = "·", fontSize = 10.5.sp, lineHeight = 13.sp, color = muted)
        Text(
            text = stringResource(Res.string.range_low, stats.low.formatLocalized()),
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontFamily = FontFamily.Monospace,
            color = muted,
            maxLines = 1,
        )
    }
}
