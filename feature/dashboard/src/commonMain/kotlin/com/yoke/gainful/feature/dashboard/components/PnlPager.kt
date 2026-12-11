package com.yoke.gainful.feature.dashboard.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.yoke.gainful.feature.dashboard.PnlPeriodRequest
import com.yoke.gainful.feature.dashboard.matches
import com.yoke.gainful.model.PnlCell
import com.yoke.gainful.model.PnlData
import com.yoke.gainful.model.PnlPeriod
import com.yoke.gainful.model.PnlPeriodType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Horizontal pager for the P&L periods.
 *
 * The previous and next periods are preloaded by the ViewModel, so both pages are rendered while
 * the user drags. A completed swipe snaps the adjacent page into place and only then commits the
 * period change, which avoids the visible reset that a post-release data reload used to cause.
 */
@Composable
internal fun PnlPager(
    current: PnlData,
    selection: PnlPeriodRequest,
    previous: PnlData?,
    next: PnlData?,
    navigation: PnlNavigationState,
    expanded: Boolean,
    firstYear: Int,
    firstMonth: Int,
    cellsEnabled: Boolean,
    onCellClick: (PnlCell, PnlPeriodType) -> Unit,
    onNavigate: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { PnlSwipeThreshold.toPx() }
    val scope = rememberCoroutineScope()
    val currentOnNavigate by rememberUpdatedState(onNavigate)
    val currentPrevious by rememberUpdatedState(previous)
    val currentNext by rememberUpdatedState(next)
    val currentNavigation by rememberUpdatedState(navigation)
    val currentSelection by rememberUpdatedState(selection)
    val currentPeriod by rememberUpdatedState(current.period)

    var dragging by remember { mutableStateOf(false) }
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var visualOffsetPx by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var committedPeriod by remember { mutableStateOf<PnlPeriod?>(null) }
    var previousPeriod by remember { mutableStateOf(current.period) }

    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        var previousWidthPx by remember { mutableFloatStateOf(widthPx) }

        LaunchedEffect(current.period, selection, widthPx) {
            val oldPeriod = previousPeriod
            previousPeriod = current.period
            dragging = false
            val widthChanged = previousWidthPx != widthPx
            previousWidthPx = widthPx
            if (widthChanged || !selection.matches(current.period)) {
                // A tab or uncached arrow request can change selection while the old grid stays mounted.
                settleJob?.cancel()
                settleJob = null
                committedPeriod = null
                rawDragPx = 0f
                visualOffsetPx = 0f
                settling = false
                return@LaunchedEffect
            }
            if (oldPeriod == current.period && committedPeriod == null) return@LaunchedEffect

            val committed = committedPeriod
            committedPeriod = null
            if (committed == current.period) {
                // Our own swipe already snapped the adjacent page to the centre.
                settleJob?.cancel()
                settleJob = null
                rawDragPx = 0f
                visualOffsetPx = 0f
                settling = false
                return@LaunchedEffect
            }

            val direction = pnlPeriodDirection(oldPeriod, current.period)
            val oldPage =
                when {
                    direction > 0 -> previous
                    direction < 0 -> next
                    else -> null
                }
            if (direction == 0 || oldPage?.period != oldPeriod || widthPx <= 0f) {
                // Tab switch or a fallback without the old page: let the type transition handle it.
                settleJob?.cancel()
                settleJob = null
                rawDragPx = 0f
                visualOffsetPx = 0f
                settling = false
                return@LaunchedEffect
            }

            // Programmatic arrow navigation: slide the old page out and the new one in.
            settleJob?.cancel()
            settling = true
            rawDragPx = 0f
            visualOffsetPx = direction * widthPx
            settleJob =
                scope.launch {
                    animate(
                        initialValue = direction * widthPx,
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                    ) { value, _ ->
                        visualOffsetPx = value
                    }
                    visualOffsetPx = 0f
                    settling = false
                    settleJob = null
                }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(thresholdPx, widthPx, current.period, selection) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                if (settling || !currentSelection.matches(currentPeriod)) return@detectHorizontalDragGestures
                                dragging = true
                                settleJob?.cancel()
                                settleJob = null
                                rawDragPx = visualOffsetPx
                                visualOffsetPx = pnlDragOffset(rawDragPx, currentNavigation, widthPx)
                                settling = false
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                if (dragging && !settling) {
                                    rawDragPx += dragAmount
                                    visualOffsetPx = pnlDragOffset(rawDragPx, currentNavigation, widthPx)
                                }
                            },
                            onDragEnd = {
                                if (!dragging) return@detectHorizontalDragGestures
                                dragging = false
                                val gesturePeriod = currentPeriod
                                val gestureSelection = currentSelection
                                val direction = resolvePnlSwipe(rawDragPx, thresholdPx, currentNavigation)
                                val adjacent =
                                    when (direction) {
                                        1 -> currentNext
                                        -1 -> currentPrevious
                                        else -> null
                                    }
                                settleJob?.cancel()
                                settling = true
                                settleJob =
                                    if (direction != null && adjacent != null) {
                                        scope.launch {
                                            settling = true
                                            animate(
                                                initialValue = visualOffsetPx,
                                                targetValue = -direction * widthPx,
                                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
                                            ) { value, _ ->
                                                visualOffsetPx = value
                                            }
                                            val navigationStillAllowed =
                                                if (direction > 0) currentNavigation.canNext else currentNavigation.canPrevious
                                            val availableAdjacent = if (direction > 0) currentNext else currentPrevious
                                            if (
                                                !navigationStillAllowed || availableAdjacent?.period != adjacent.period ||
                                                !pnlSwipeCanCommit(gesturePeriod, currentPeriod, gestureSelection, currentSelection)
                                            ) {
                                                rawDragPx = 0f
                                                visualOffsetPx = 0f
                                                settling = false
                                                settleJob = null
                                                return@launch
                                            }
                                            committedPeriod = adjacent.period
                                            // Keep the snapped neighbour visible until current changes. Rendering
                                            // derives zero offset as soon as that committed page becomes current.
                                            currentOnNavigate(direction)
                                            rawDragPx = 0f
                                            settleJob = null
                                        }
                                    } else {
                                        scope.launch {
                                            settling = true
                                            animate(
                                                initialValue = visualOffsetPx,
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                                            ) { value, _ ->
                                                visualOffsetPx = value
                                            }
                                            rawDragPx = 0f
                                            visualOffsetPx = 0f
                                            settling = false
                                            settleJob = null
                                        }
                                    }
                            },
                            onDragCancel = {
                                if (!dragging) return@detectHorizontalDragGestures
                                dragging = false
                                settleJob?.cancel()
                                settleJob = null
                                settling = false
                                rawDragPx = 0f
                                visualOffsetPx = 0f
                            },
                        )
                    },
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = pnlRenderedOffset(current.period, committedPeriod, visualOffsetPx)
                        },
            ) {
                if (previous != null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = -widthPx
                                },
                    ) {
                        PnlPeriodContent(
                            data = previous,
                            expanded = expanded,
                            firstYear = firstYear,
                            firstMonth = firstMonth,
                            cellsEnabled = false,
                            onCellClick = onCellClick,
                        )
                    }
                }

                if (next != null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = widthPx
                                },
                    ) {
                        PnlPeriodContent(
                            data = next,
                            expanded = expanded,
                            firstYear = firstYear,
                            firstMonth = firstMonth,
                            cellsEnabled = false,
                            onCellClick = onCellClick,
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    PnlPeriodContent(
                        data = current,
                        expanded = expanded,
                        firstYear = firstYear,
                        firstMonth = firstMonth,
                        cellsEnabled =
                            pnlCellsInteractive(
                                enabled = cellsEnabled,
                                matchesSelection = selection.matches(current.period),
                                dragging = dragging,
                                settling = settling,
                                awaitingCommit = committedPeriod != null,
                            ),
                        onCellClick = onCellClick,
                    )
                }
            }
        }
    }
}
