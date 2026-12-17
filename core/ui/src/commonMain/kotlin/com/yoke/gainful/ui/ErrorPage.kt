package com.yoke.gainful.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton

@Composable
fun GainfulErrorPage(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    errorCode: String? = null,
    onRetry: (() -> Unit)? = null,
    retryLabel: String,
    onBack: (() -> Unit)? = null,
    backLabel: String,
) {
    val errorColor = MaterialTheme.colorScheme.error
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(errorColor.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(40.dp)) {
                    val stroke =
                        Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                    drawCircle(color = errorColor, style = stroke)
                    drawLine(
                        color = errorColor,
                        start = Offset(size.width / 2, size.height * 0.33f),
                        end = Offset(size.width / 2, size.height * 0.58f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = errorColor,
                        radius = 1.2.dp.toPx(),
                        center = Offset(size.width / 2, size.height * 0.73f),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 260.dp),
                )
            }

            if (errorCode != null) {
                Text(
                    text = errorCode,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }

            if (onRetry != null || onBack != null) {
                Column(
                    modifier = Modifier.widthIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onRetry != null) {
                        PrimaryButton(
                            label = retryLabel,
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp,
                            onClick = onRetry,
                        )
                    }
                    if (onBack != null) {
                        SecondaryButton(
                            label = backLabel,
                            modifier = Modifier.fillMaxWidth(),
                            height = 48.dp,
                            onClick = onBack,
                        )
                    }
                }
            }
        }
    }
}
