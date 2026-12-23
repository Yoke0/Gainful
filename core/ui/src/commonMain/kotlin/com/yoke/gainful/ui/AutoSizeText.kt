package com.yoke.gainful.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Single-line text that shrinks from [maxFontSize] down to [minFontSize] to fit the available width.
 *
 * Delegates to Compose's built-in [TextAutoSize] so no `SubcomposeLayout` or manual
 * `TextMeasurer` binary search is needed per call site (the P&L calendar creates two per cell).
 * Set [fillWidth] to false when the text should keep its intrinsic width inside a row.
 */
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    maxFontSize: TextUnit = 12.sp,
    minFontSize: TextUnit = 6.sp,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Center,
    fillWidth: Boolean = true,
) {
    Text(
        text = text,
        modifier = if (fillWidth) modifier.fillMaxWidth() else modifier,
        autoSize = TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = maxFontSize),
        // Keep the compact line box even when the text is shrunk to fit.
        style = style.copy(lineHeight = maxFontSize),
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
}
