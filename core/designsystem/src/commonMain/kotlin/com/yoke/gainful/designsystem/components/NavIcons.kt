package com.yoke.gainful.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/*
 * Navigation icons are authored on a 24×24 grid and driven by a single progress value per icon.
 *
 * This is the cross-platform stand-in for an Android animated vector drawable: the AVD approach
 * (`AnimatedImageVector` + `<objectAnimator propertyName="pathData">`) needs `res/drawable`, which
 * iOS and Desktop do not have. One [Animatable] per icon feeds every derived value — colour, fill,
 * geometry — so the whole morph can run backwards and can be interrupted mid-flight.
 */

private const val GRID_CENTER = 12f

private const val LIFT_UNITS = 0.7f

private const val POP_SCALE = 1.045f

private val DashboardTileOrigins =
    listOf(
        Offset(2.6f, 2.6f),
        Offset(13.2f, 2.6f),
        Offset(2.6f, 13.2f),
        Offset(13.2f, 13.2f),
    )

private const val DASHBOARD_TILE_SIZE = 8.2f

private const val DASHBOARD_TILE_CORNER = 2.3f

private const val DASHBOARD_FILL_STAGGER = 0.10f

private const val DASHBOARD_FILL_SPAN = 0.70f

/** One progress per icon: seeded at the target so a freshly composed icon never animates. */
@Composable
internal fun rememberNavIconProgress(isSelected: Boolean): Animatable<Float, AnimationVector1D> {
    val progress = remember { Animatable(if (isSelected) 1f else 0f) }
    val animationScope = rememberCoroutineScope()
    LaunchedEffect(isSelected) {
        if (isSelected) {
            val durationScale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
            delay((NavMotion.ENTER_DELAY_MS * durationScale).toLong().milliseconds)
        }
        // The keyed effect owns only the pending delay. Animatable must interrupt the old spring
        // itself: cancelling its coroutine first resets velocity and makes rapid switches stutter.
        // This composition-scoped job is still cancelled when the icon leaves the composition.
        animationScope.launch {
            progress.animateTo(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = if (isSelected) NavMotion.Enter else NavMotion.Exit,
            )
        }
    }
    return progress
}

private fun lerpOffset(
    start: Offset,
    end: Offset,
    fraction: Float,
): Offset = Offset(start.x + (end.x - start.x) * fraction, start.y + (end.y - start.y) * fraction)

/** Colour arrives ahead of the geometry, so the icon is already gold while it is still moving. */
private fun mixNavColor(
    progress: Float,
    muted: Color,
    primary: Color,
): Color = lerp(muted, primary, (progress * 1.3f).coerceIn(0f, 1f))

private fun navStroke(
    unit: Float,
    width: Float = GRID_STROKE,
): Stroke = Stroke(width = width * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** The shared "selected" body language: lift 0.7, grow 4.5% around the grid centre. */
private fun DrawScope.drawNavGlyph(
    progress: Float,
    unit: Float,
    block: DrawScope.() -> Unit,
) {
    withTransform(
        transformBlock = {
            translate(0f, -LIFT_UNITS * progress * unit)
            val pop = 1f + (POP_SCALE - 1f) * progress
            scale(pop, pop, pivot = Offset(GRID_CENTER * unit, GRID_CENTER * unit))
        },
        drawBlock = block,
    )
}

@Composable
fun DashboardIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val progress = rememberNavIconProgress(isSelected)
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / GRID_SIZE
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        val color = mixNavColor(p, muted, primary)
        val stroke = navStroke(unit)
        val tileSize = Size(DASHBOARD_TILE_SIZE * unit, DASHBOARD_TILE_SIZE * unit)
        val corner = CornerRadius(DASHBOARD_TILE_CORNER * unit)

        drawNavGlyph(q, unit) {
            DashboardTileOrigins.forEachIndexed { index, origin ->
                val topLeft = Offset(origin.x * unit, origin.y * unit)
                val filled = ((q - index * DASHBOARD_FILL_STAGGER) / DASHBOARD_FILL_SPAN).coerceIn(0f, 1f)
                if (filled > 0f) {
                    drawRoundRect(
                        color = primary,
                        topLeft = topLeft,
                        size = tileSize,
                        cornerRadius = corner,
                        alpha = filled,
                    )
                }
                drawRoundRect(
                    color = color,
                    topLeft = topLeft,
                    size = tileSize,
                    cornerRadius = corner,
                    style = stroke,
                )
            }
        }
    }
}

@Composable
fun RecordsIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val progress = rememberNavIconProgress(isSelected)
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / GRID_SIZE
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        val color = mixNavColor(p, muted, primary)
        val stroke = navStroke(unit)
        val checkStroke = navStroke(unit, GRID_STROKE + 0.5f * q)

        val receipt =
            Path().apply {
                moveTo(6.4f * unit, 4.0f * unit)
                quadraticTo(6.4f * unit, 3.0f * unit, 7.4f * unit, 3.0f * unit)
                lineTo(16.6f * unit, 3.0f * unit)
                quadraticTo(17.6f * unit, 3.0f * unit, 17.6f * unit, 4.0f * unit)
                lineTo(17.6f * unit, 21.0f * unit)
                lineTo(14.9f * unit, 19.5f * unit)
                lineTo(12.0f * unit, 21.0f * unit)
                lineTo(9.1f * unit, 19.5f * unit)
                lineTo(6.4f * unit, 21.0f * unit)
                close()
            }

        drawNavGlyph(q, unit) {
            drawPath(receipt, color = primary, alpha = 0.16f * q)
            drawPath(receipt, color = color, style = stroke)

            // The first two rules fold into the two strokes of a check mark.
            val downStart = lerpOffset(Offset(8.8f, 8.2f) * unit, Offset(9.2f, 12.5f) * unit, q)
            val downEnd = lerpOffset(Offset(15.2f, 8.2f) * unit, Offset(11.3f, 14.5f) * unit, q)
            val upStart = lerpOffset(Offset(8.8f, 11.6f) * unit, Offset(11.3f, 14.5f) * unit, q)
            val upEnd = lerpOffset(Offset(14.4f, 11.6f) * unit, Offset(14.7f, 10.5f) * unit, q)

            drawLine(color, downStart, downEnd, strokeWidth = checkStroke.width, cap = StrokeCap.Round)
            drawLine(color, upStart, upEnd, strokeWidth = checkStroke.width, cap = StrokeCap.Round)
            drawLine(
                color = color,
                start = Offset(8.8f, 15.0f) * unit,
                end = Offset(12.4f, 15.0f) * unit,
                strokeWidth = stroke.width,
                cap = StrokeCap.Round,
                alpha = (1f - 2.2f * q).coerceIn(0f, 1f),
            )
        }
    }
}

@Composable
fun HoldingsIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val progress = rememberNavIconProgress(isSelected)
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / GRID_SIZE
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        val color = mixNavColor(p, muted, primary)
        val stroke = navStroke(unit)

        val body =
            Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 2.4f * unit,
                        top = 7.4f * unit,
                        right = 21.6f * unit,
                        bottom = 20.8f * unit,
                        cornerRadius = CornerRadius(3.0f * unit),
                    ),
                )
            }
        val clasp =
            Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 9.2f * unit,
                        top = 10.9f * unit,
                        right = 14.8f * unit,
                        bottom = 14.1f * unit,
                        cornerRadius = CornerRadius(1.0f * unit),
                    ),
                )
            }
        val fill =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addPath(body)
                addPath(clasp)
                addPath(seamSlot(unit, left = true))
                addPath(seamSlot(unit, left = false))
            }
        val handle =
            Path().apply {
                moveTo(9.4f * unit, 7.4f * unit)
                lineTo(9.4f * unit, 6.0f * unit)
                quadraticTo(9.4f * unit, 3.9f * unit, 11.5f * unit, 3.9f * unit)
                lineTo(12.5f * unit, 3.9f * unit)
                quadraticTo(14.6f * unit, 3.9f * unit, 14.6f * unit, 6.0f * unit)
                lineTo(14.6f * unit, 7.4f * unit)
            }

        drawNavGlyph(q, unit) {
            // Fill rises from the bottom edge, so the case reads as "filling up".
            clipRect(top = (20.8f - 13.4f * q) * unit) {
                drawPath(fill, color = primary, alpha = q)
            }

            withTransform({ translate(0f, -1.2f * q * unit) }) {
                drawPath(handle, color = color, style = stroke)
            }

            val seamAlpha = (1f - 2.2f * q).coerceIn(0f, 1f)
            if (seamAlpha > 0f) {
                drawLine(
                    color = color,
                    start = Offset(2.4f * unit, 12.5f * unit),
                    end = Offset(9.2f * unit, 12.5f * unit),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round,
                    alpha = seamAlpha,
                )
                drawLine(
                    color = color,
                    start = Offset(14.8f * unit, 12.5f * unit),
                    end = Offset(21.6f * unit, 12.5f * unit),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round,
                    alpha = seamAlpha,
                )
            }

            drawPath(body, color = color, style = stroke)
            val claspAlpha = (1f - 3f * q).coerceIn(0f, 1f)
            if (claspAlpha > 0f) {
                drawPath(clasp, color = color, style = stroke, alpha = claspAlpha)
            }
        }
    }
}

/** Negative-space notch that keeps the seam line visible once the case is filled. */
private fun seamSlot(
    unit: Float,
    left: Boolean,
): Path =
    Path().apply {
        if (left) {
            moveTo(2.4f * unit, 11.6f * unit)
            lineTo(9.2f * unit, 11.6f * unit)
            arcTo(
                rect = Rect(8.3f * unit, 11.6f * unit, 10.1f * unit, 13.4f * unit),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false,
            )
            lineTo(2.4f * unit, 13.4f * unit)
        } else {
            moveTo(21.6f * unit, 11.6f * unit)
            lineTo(14.8f * unit, 11.6f * unit)
            arcTo(
                rect = Rect(13.9f * unit, 11.6f * unit, 15.7f * unit, 13.4f * unit),
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false,
            )
            lineTo(21.6f * unit, 13.4f * unit)
        }
        close()
    }

@Composable
fun SettingsIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val progress = rememberNavIconProgress(isSelected)
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / GRID_SIZE
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        val color = mixNavColor(p, muted, primary)
        val stroke = navStroke(unit)
        val center = Offset(GRID_CENTER * unit, GRID_CENTER * unit)
        val holeRadius = 3.1f * unit

        val gear =
            gearPoints(
                cx = GRID_CENTER,
                cy = GRID_CENTER,
                outer = 9.5f,
                root = 6.3f + 0.15f * q,
                teeth = 6,
                tipHalfAngle = 9f,
                rootHalfAngle = 13f,
            ).toClosedPath(unit)
        val filled =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addPath(gear)
                addOval(Rect(center, holeRadius))
            }

        withTransform(
            transformBlock = {
                translate(0f, -LIFT_UNITS * q * unit)
                val pop = 1f + (POP_SCALE - 1f) * q
                scale(pop, pop, pivot = center)
                rotate(30f * q, pivot = center)
            },
        ) {
            drawPath(filled, color = primary, alpha = q)
            drawPath(gear, color = color, style = stroke)
            drawCircle(
                color = color,
                radius = holeRadius,
                center = center,
                alpha = (1f - 2.5f * q).coerceIn(0f, 1f),
                style = stroke,
            )
        }
    }
}

@Composable
fun WatchlistIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    val progress = rememberNavIconProgress(isSelected)
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / GRID_SIZE
        val p = progress.value
        val q = p.coerceIn(0f, 1f)
        val color = mixNavColor(p, muted, primary)
        val stroke = navStroke(unit)
        val center = Offset(GRID_CENTER * unit, 12.4f * unit)
        val star = starPoints(GRID_CENTER, 12.4f, outer = 9.0f, inner = 4.0f).toClosedPath(unit)

        withTransform(
            transformBlock = {
                translate(0f, -LIFT_UNITS * q * unit)
                val pop = 1f + (POP_SCALE - 1f) * q
                scale(pop, pop, pivot = Offset(GRID_CENTER * unit, GRID_CENTER * unit))
                rotate(-8f * sin(PI.toFloat() * q), pivot = center)
            },
        ) {
            val fillScale = 0.35f + 0.65f * NavMotion.Overshoot.transform(q)
            scale(fillScale, fillScale, pivot = center) {
                drawPath(star, color = primary, alpha = (p * 1.8f).coerceIn(0f, 1f))
            }
            drawPath(star, color = color, style = stroke)
        }
    }
}
