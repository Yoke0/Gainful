package com.yoke.gainful.ui

internal data class LineChartAxis(
    val minimum: Float,
    val maximum: Float,
    val includesBaseline: Boolean,
) {
    fun normalize(value: Float): Float =
        if (maximum > minimum) (value - minimum) / (maximum - minimum) else 0.5f
}

/** Include a nearby baseline in the actual axis range, never clamp it to a chart edge. */
internal fun calculateLineChartAxis(
    values: List<Float>,
    showBaseline: Boolean,
    baseline: Float = 0f,
): LineChartAxis {
    require(values.isNotEmpty())

    val dataMinimum = values.min()
    val dataMaximum = values.max()
    val dataRange = dataMaximum - dataMinimum
    val baselineDistance =
        when {
            baseline < dataMinimum -> dataMinimum - baseline
            baseline > dataMaximum -> baseline - dataMaximum
            else -> 0f
        }
    val includesBaseline =
        showBaseline &&
            (
                baseline in dataMinimum..dataMaximum ||
                    (dataRange > 0f && baselineDistance / dataRange <= 0.05f)
            )

    return LineChartAxis(
        minimum = if (includesBaseline) minOf(dataMinimum, baseline) else dataMinimum,
        maximum = if (includesBaseline) maxOf(dataMaximum, baseline) else dataMaximum,
        includesBaseline = includesBaseline,
    )
}
