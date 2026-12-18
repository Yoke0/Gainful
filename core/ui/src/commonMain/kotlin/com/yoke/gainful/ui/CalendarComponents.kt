package com.yoke.gainful.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.swipe_months
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun WeekdayHeader(weekdays: List<String>) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 20.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEachIndexed { index, day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (index >= 5) 0.62f else 1f,
                        ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp),
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

@Composable
internal fun SwipeMonthHint() {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(11.dp)) {
            val color = primary.copy(alpha = 0.75f)
            val stroke = 1.1.dp.toPx()
            drawLine(
                color = color,
                start = Offset(size.width * 0.18f, size.height * 0.4f),
                end = Offset(size.width * 0.5f, size.height * 0.16f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.16f),
                end = Offset(size.width * 0.82f, size.height * 0.4f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.18f, size.height * 0.6f),
                end = Offset(size.width * 0.5f, size.height * 0.84f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.84f),
                end = Offset(size.width * 0.82f, size.height * 0.6f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        Text(
            text = stringResource(Res.string.swipe_months),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
