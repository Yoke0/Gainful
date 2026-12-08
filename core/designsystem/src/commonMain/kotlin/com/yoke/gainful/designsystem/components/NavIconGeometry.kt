package com.yoke.gainful.designsystem.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Icons are authored on a 24×24 grid; every coordinate below is in grid units. */
internal const val GRID_SIZE = 24f

/** Stroke weight in grid units — 1.8 at 26dp renders as ~1.95dp. */
internal const val GRID_STROKE = 1.8f

internal fun polar(
    cx: Float,
    cy: Float,
    radius: Float,
    degrees: Float,
): Offset {
    val radians = degrees * PI.toFloat() / 180f
    return Offset(cx + radius * cos(radians), cy + radius * sin(radians))
}

/** Star outline: [points] tips starting at 12 o'clock, alternating [outer] and [inner] radius. */
internal fun starPoints(
    cx: Float,
    cy: Float,
    outer: Float,
    inner: Float,
    points: Int = 5,
): List<Offset> =
    List(points * 2) { index ->
        val radius = if (index % 2 == 0) outer else inner
        polar(cx, cy, radius, -90f + index * 180f / points)
    }

/** Gear outline: root→tip→tip→root per tooth, closed by a chord across each valley. */
internal fun gearPoints(
    cx: Float,
    cy: Float,
    outer: Float,
    root: Float,
    teeth: Int,
    tipHalfAngle: Float,
    rootHalfAngle: Float,
): List<Offset> =
    buildList {
        for (index in 0 until teeth) {
            val center = index * 360f / teeth
            add(polar(cx, cy, root, center - rootHalfAngle))
            add(polar(cx, cy, outer, center - tipHalfAngle))
            add(polar(cx, cy, outer, center + tipHalfAngle))
            add(polar(cx, cy, root, center + rootHalfAngle))
        }
    }

/** Turns grid-unit points into a closed path scaled by [unit] (pixels per grid unit). */
internal fun List<Offset>.toClosedPath(unit: Float = 1f): Path =
    Path().apply {
        forEachIndexed { index, point ->
            if (index == 0) moveTo(point.x * unit, point.y * unit) else lineTo(point.x * unit, point.y * unit)
        }
        close()
    }
