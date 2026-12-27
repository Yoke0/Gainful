package com.yoke.gainful.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.common.extensions.formatLocalized
import com.yoke.gainful.common.extensions.formatSigned
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.model.StockTrend

/** Height of every [StockRow]; reorderable lists use it to map drag offsets to row slots. */
val StockRowHeight = 68.dp

private val StockRowValueWidth = 100.dp
private val StockRowTrendWidth = 52.dp
private val StockRowTrendHeight = 38.dp

/**
 * Content of a [StockRow]: identity, two-line label and the latest quote.
 *
 * [id] is the stable identity callers use for click handling. The row renders [subtitle] under
 * [name] and derives the right-hand numbers through [toStockRowValues]; screens that show a
 * different pair of numbers pass explicit [StockRowValues]. Each feature maps its own model to
 * this type, so the shared component stays independent of domain models.
 */
@Immutable
data class StockRowData(
    val id: String,
    val name: String,
    val code: String,
    val subtitle: String = code,
    val price: Double = 0.0,
    val changeAmount: Double = 0.0,
    val changePercent: Double = 0.0,
    val preClose: Double = 0.0,
    val trends: List<StockTrend> = emptyList(),
    val hasQuote: Boolean = false,
)

/** The two right-aligned numbers of a [StockRow], pre-formatted for display. */
@Immutable
data class StockRowValues(
    val primary: String,
    val secondary: String,
    val primaryColor: Color = Color.Unspecified,
    val secondaryColor: Color = Color.Unspecified,
)

/** Default quote values: the latest price and the day's signed change. */
@Composable
fun StockRowData.toStockRowValues(): StockRowValues {
    if (!hasQuote) {
        return StockRowValues(
            primary = "--",
            secondary = "--",
            primaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
            secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    return StockRowValues(
        primary = price.formatLocalized(),
        secondary = "${changeAmount.formatSigned()} ${changePercent.formatSigned()}%",
        secondaryColor = if (changeAmount >= 0) gainColor else lossColor,
    )
}

/**
 * Stock item shared by the dashboard, holdings and watchlist lists.
 *
 * Layout, typography and the trailing trend sparkline are fixed so the three screens stay
 * consistent. [leading], [badge], [trailing] and [containerColor] cover the per-screen extras
 * such as the watchlist remove button, holding badge, drag handle and highlight animation.
 *
 * @param values right-hand numbers; defaults to price and day change.
 * @param contentPadding horizontal inset inside the row, also used to inset the divider;
 *   pass zero when the parent already pads.
 * @param containerColor static row background.
 * @param containerColorProvider optional animated background read in the draw phase, for rows
 *   whose highlight fades over time.
 * @param trailing content of the fixed 52x38dp trailing area, replacing [StockRowTrend].
 */
@Composable
fun StockRow(
    data: StockRowData,
    modifier: Modifier = Modifier,
    values: StockRowValues = data.toStockRowValues(),
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    containerColor: Color = Color.Transparent,
    containerColorProvider: (() -> Color)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    leading: (@Composable () -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {
        val strokeColor =
            if (values.secondaryColor == Color.Unspecified) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                values.secondaryColor
            }
        StockRowTrend(data, strokeColor = strokeColor)
    },
) {
    val primaryColor =
        if (values.primaryColor == Color.Unspecified) {
            MaterialTheme.colorScheme.onSurface
        } else {
            values.primaryColor
        }
    val secondaryColor =
        if (values.secondaryColor == Color.Unspecified) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            values.secondaryColor
        }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(StockRowHeight)
                .then(
                    if (containerColorProvider != null) {
                        // Read the animated colour while drawing so the highlight fade does not
                        // recompose the row on every frame.
                        Modifier.drawBehind { drawRect(containerColorProvider()) }
                    } else {
                        Modifier.background(containerColor)
                    },
                )
                .then(
                    if (onClick != null) {
                        Modifier.gainfulClickable(
                            shape = RectangleShape,
                            onClickLabel = onClickLabel,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                )
                // Padding first so the divider is inset with the text instead of touching the card edge.
                .padding(contentPadding)
                .drawBehind {
                    if (showDivider) {
                        val stroke = 1.dp.toPx()
                        drawLine(
                            color = dividerColor,
                            start = Offset(0f, size.height - stroke / 2f),
                            end = Offset(size.width, size.height - stroke / 2f),
                            strokeWidth = stroke,
                        )
                    }
                },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()

        Column(modifier = Modifier.weight(1f)) {
            // Both lines live in the same two grid rows, so name/price and code/change share
            // one line box and one right edge regardless of their font sizes.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badge == null) {
                    StockRowName(data.name, modifier = Modifier.weight(1f))
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StockRowName(data.name, modifier = Modifier.weight(1f, fill = false))
                        badge()
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                StockRowValue(text = values.primary, color = primaryColor, primary = true)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = data.subtitle,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                StockRowValue(text = values.secondary, color = secondaryColor, primary = false)
            }
        }

        Box(
            modifier =
                Modifier
                    .width(StockRowTrendWidth)
                    .height(StockRowTrendHeight)
                    .clipToBounds(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            trailing()
        }
    }
}

/**
 * Default trailing sparkline of a [StockRow]: the intraday trend against the previous close.
 *
 * Renders nothing when the quote or trend is missing, so it can be used unconditionally.
 */
@Composable
fun StockRowTrend(
    data: StockRowData,
    modifier: Modifier = Modifier,
    strokeColor: Color = if (data.changeAmount >= 0) gainColor else lossColor,
) {
    if (!data.hasQuote || data.trends.size < 2 || data.preClose <= 0.0) return

    Sparkline(
        trends = data.trends,
        preClose = data.preClose,
        modifier = modifier.fillMaxSize(),
        strokeColor = strokeColor,
    )
}

@Composable
private fun StockRowName(
    name: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = name,
        modifier = modifier,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun StockRowValue(
    text: String,
    color: Color,
    primary: Boolean,
) {
    Text(
        text = text,
        modifier = Modifier.width(StockRowValueWidth),
        // Keep long market values inside the fixed column instead of clipping them.
        autoSize =
            if (primary) {
                TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp)
            } else {
                TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp)
            },
        style =
            if (primary) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.bodySmall
            },
        fontFamily = FontFamily.Monospace,
        color = color,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
    )
}
