package com.yoke.gainful.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val ChartIndicatorRowHeight = 16.dp
internal val ChartHeaderGap = 8.dp
internal val ChartHeaderHeight =
    ChartIndicatorRowHeight + ChartHeaderGap + ChartIndicatorRowHeight + ChartHeaderGap

@Composable
fun ChartPlaceholder(
    plotHeight: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Column(modifier = modifier) {
        Spacer(modifier = Modifier.height(ChartHeaderHeight))
        Box(
            modifier = Modifier.fillMaxWidth().height(plotHeight),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}
