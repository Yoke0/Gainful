package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorEffect
import com.yoke.gainful.designsystem.interaction.gainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.rememberListIndexHaptic
import com.yoke.gainful.model.WatchlistItem
import com.yoke.gainful.ui.StockRow
import com.yoke.gainful.ui.StockRowData
import com.yoke.gainful.ui.StockRowHeight
import com.yoke.gainful.ui.StockRowTrend
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/**
 * Fixed-height watchlist card: rows scroll inside it while the dragged row is rendered in a
 * sibling overlay, outside the card clip, so its scale, shadow and outline can exceed the card.
 */
@Composable
internal fun ReorderableWatchlist(
    items: List<WatchlistItem>,
    editMode: Boolean,
    highlightedQuoteId: String?,
    scrollState: ScrollState,
    onRemove: (String) -> Unit,
    onCommitOrder: (List<String>) -> Unit,
    onItemClick: (WatchlistItem) -> Unit,
) {
    val density = LocalDensity.current
    val rowHeightPx = watchlistRowHeightPx(density)
    val autoScrollBandPx = with(density) { AutoScrollBand.toPx() }
    val autoScrollHysteresisPx = with(density) { AutoScrollHysteresis.toPx() }
    val cardShape = MaterialTheme.shapes.large
    val itemIds = items.map { it.quoteId }
    val currentItemIds by rememberUpdatedState(itemIds)
    val currentEditMode by rememberUpdatedState(editMode)
    val currentOnCommitOrder by rememberUpdatedState(onCommitOrder)
    val listIndexHaptic = rememberListIndexHaptic()

    var viewportTop by remember { mutableFloatStateOf(0f) }
    var viewportBottom by remember { mutableFloatStateOf(0f) }
    var dragState by remember { mutableStateOf<WatchlistDrag?>(null) }
    var dragSession by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf(false) }
    var settleProgressReady by remember { mutableStateOf(false) }
    val settleProgress = remember { Animatable(0f) }
    val settleScope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var pendingOrder by remember { mutableStateOf<List<String>?>(null) }

    fun clearDrag() {
        val job = settleJob
        settleJob = null
        job?.cancel()
        dragState = null
        settling = false
        settleProgressReady = false
        pendingOrder = null
    }

    fun settleDrag(drag: WatchlistDrag, session: Int) {
        val newOrder = drag.reorderedIds()
        pendingOrder = newOrder
        settleProgressReady = false
        settling = true
        settleJob =
            settleScope.launch {
                try {
                    settleProgress.snapTo(0f)
                    settleProgressReady = true
                    settleProgress.animateTo(1f, tween(180))
                    currentOnCommitOrder(newOrder)
                    // A rejected/stale commit must not lock the handles forever.
                    withTimeoutOrNull(ORDER_ACK_TIMEOUT_MS.milliseconds) {
                        snapshotFlow { currentItemIds }.first { it == newOrder }
                    }
                } finally {
                    if (session == dragSession) clearDrag()
                }
            }
    }

    val orderApplied = pendingOrder != null && itemIds == pendingOrder
    // Drop offsets disappear in the exact composition that applies the new layout order.
    // External reorders/removals also invalidate the old indices immediately, before effects run.
    val activeDrag = dragState?.takeIf { editMode && !orderApplied && it.isCompatible(itemIds) }
    val draggingIndex = activeDrag?.fromIndex ?: -1
    val targetIndex = activeDrag?.targetIndex ?: -1

    GainfulPointerCursorEffect(
        active = activeDrag != null && !settling,
        cursor = GainfulPointerCursor.DragActive,
    )

    LaunchedEffect(itemIds, editMode, pendingOrder) {
        val drag = dragState
        if (drag != null && (!currentEditMode || !drag.isCompatible(currentItemIds) || currentItemIds == pendingOrder)) {
            clearDrag()
        }
    }

    val autoScrollSession = dragSession
    LaunchedEffect(autoScrollSession) {
        val session = autoScrollSession
        var direction = 0
        var lastFrameNanos = 0L
        while (session == dragSession && dragState != null && !settling) {
            val frameNanos = withFrameNanos { it }
            // The gesture may end, settle or be invalidated while awaiting the next frame.
            val drag = dragState ?: break
            if (session != dragSession || settling || !currentEditMode || !drag.isCompatible(currentItemIds)) break
            val frameScale = if (lastFrameNanos == 0L) 1f else autoScrollFrameScale(frameNanos - lastFrameNanos)
            lastFrameNanos = frameNanos

            // A press alone must not scroll, even when a moved row's offset is clamped to zero.
            if (!drag.hasMoved || viewportBottom <= viewportTop) continue

            val rowTop = viewportTop + drag.fromIndex * rowHeightPx + drag.offset - scrollState.value
            val center = rowTop + rowHeightPx / 2f
            val distanceToTop = center - viewportTop
            val distanceToBottom = viewportBottom - center
            direction = autoScrollDirection(direction, distanceToTop, distanceToBottom, autoScrollBandPx, autoScrollHysteresisPx)

            if (direction != 0) {
                val distance = if (direction < 0) distanceToTop else distanceToBottom
                val stepPx = with(density) { autoScrollStepDp(autoScrollIntensity(distance, autoScrollBandPx)).dp.toPx() }
                val consumed = scrollState.scrollBy(direction * stepPx * frameScale)
                // Pointer movement and scrolling must update both offset and target slot.
                val currentDrag = dragState
                if (session == dragSession && !settling && currentEditMode && currentDrag?.isCompatible(currentItemIds) == true) {
                    val nextDrag = currentDrag.moveBy(consumed, rowHeightPx)
                    if (nextDrag.targetIndex != currentDrag.targetIndex) listIndexHaptic()
                    dragState = nextDrag
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                    // Window-relative bounds change when the page scrolls, but a throttled
                    // layout-rect callback avoids the per-frame onGloballyPositioned traffic.
                    .onLayoutRectChanged(throttleMillis = 100L) {
                        val bounds = it.boundsInWindow
                        viewportTop = bounds.top.toFloat()
                        viewportBottom = bounds.bottom.toFloat()
                    },
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        items.forEachIndexed { index, item ->
                            key(item.quoteId) {
                                val currentIndex by rememberUpdatedState(index)
                                val isDragging = index == draggingIndex
                                val shift =
                                    when {
                                        draggingIndex < 0 || isDragging -> 0f
                                        draggingIndex < targetIndex && index > draggingIndex && index <= targetIndex -> -rowHeightPx
                                        draggingIndex > targetIndex && index >= targetIndex && index < draggingIndex -> rowHeightPx
                                        else -> 0f
                                    }
                                // Only the displacement animation is restarted when the layout slot changes.
                                val animatedShift =
                                    key(index) {
                                        animateFloatAsState(
                                            targetValue = shift,
                                            animationSpec = if (draggingIndex >= 0) tween(180) else snap(),
                                            label = "watchlistRowShift",
                                        )
                                    }
                                // Capture the animation value when settling starts without reading
                                // it during composition; the draw lambda owns the per-frame read.
                                var settleStartShift by remember { mutableFloatStateOf(0f) }
                                LaunchedEffect(settling) {
                                    if (settling) settleStartShift = animatedShift.value
                                }

                                Box(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .graphicsLayer {
                                                // The floating overlay renders the dragged row instead.
                                                alpha = if (isDragging) 0f else 1f
                                                val progress = if (settleProgressReady) settleProgress.value else 0f
                                                translationY =
                                                    when {
                                                        draggingIndex < 0 || isDragging -> 0f
                                                        settling -> settleStartShift + (shift - settleStartShift) * progress
                                                        else -> animatedShift.value
                                                    }
                                            },
                                ) {
                                    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                    val rowData = item.toStockRowData()
                                    val dragHandleModifier =
                                        Modifier
                                            .then(
                                                if (editMode) {
                                                    Modifier.gainfulPointerCursor(GainfulPointerCursor.DragIdle)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            // Coordinates are only needed while edit mode can start a
                                            // drag; keep the callback out of the normal scroll path.
                                            .then(
                                                if (editMode) {
                                                    Modifier.onGloballyPositioned { handleCoordinates = it }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .pointerInput(item.quoteId, editMode) {
                                                if (!editMode) return@pointerInput
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    // Different row handlers must not start overlapping multi-touch drags.
                                                    if (dragState != null || settling) {
                                                        down.consume()
                                                        return@awaitEachGesture
                                                    }
                                                    val coordinates = handleCoordinates?.takeIf { it.isAttached }
                                                    if (coordinates == null) return@awaitEachGesture
                                                    val rowIndex = currentIndex
                                                    val order = currentItemIds
                                                    if (!currentEditMode || order.getOrNull(rowIndex) != item.quoteId) {
                                                        return@awaitEachGesture
                                                    }
                                                    down.consume()
                                                    val session = ++dragSession
                                                    var lastWindowY = coordinates.localToWindow(down.position).y
                                                    dragState = WatchlistDrag(order, rowIndex)
                                                    try {
                                                        val completed =
                                                            drag(down.id) { change ->
                                                                change.consume()
                                                                val drag = dragState
                                                                if (session != dragSession || drag == null || !currentEditMode ||
                                                                    !drag.isCompatible(currentItemIds) || !coordinates.isAttached
                                                                ) {
                                                                    return@drag
                                                                }
                                                                val windowY = coordinates.localToWindow(change.position).y
                                                                val nextDrag = drag.moveBy(windowY - lastWindowY, rowHeightPx)
                                                                if (nextDrag.targetIndex != drag.targetIndex) listIndexHaptic()
                                                                dragState = nextDrag
                                                                lastWindowY = windowY
                                                            }
                                                        val drag = dragState
                                                        if (completed && session == dragSession && currentEditMode && drag != null &&
                                                            drag.isCompatible(currentItemIds) && drag.fromIndex != drag.targetIndex
                                                        ) {
                                                            settleDrag(drag, session)
                                                        }
                                                    } finally {
                                                        // pointerInput can be cancelled without drag() returning false.
                                                        if (session == dragSession && !settling) clearDrag()
                                                    }
                                                }
                                            }
                                    StockRow(
                                        data = rowData,
                                        showDivider = index < items.lastIndex,
                                        onClick =
                                            if (editMode) {
                                                null
                                            } else {
                                                { onItemClick(item) }
                                            },
                                        containerColorProvider =
                                            rememberWatchlistRowBackground(highlightedQuoteId == item.quoteId),
                                        leading =
                                            if (editMode) {
                                                { WatchlistRemoveButton(item = item, onClick = { onRemove(item.quoteId) }) }
                                            } else {
                                                null
                                            },
                                        badge =
                                            if (item.isHolding) {
                                                { WatchlistHoldingBadge() }
                                            } else {
                                                null
                                            },
                                        trailing =
                                            if (editMode) {
                                                { WatchlistDragHandle(item = item, dragging = false, modifier = dragHandleModifier) }
                                            } else {
                                                { StockRowTrend(rowData) }
                                            },
                                    )
                                }
                            }
                        }
                    }

                    if (draggingIndex >= 0) {
                        WatchlistDropSlot(targetIndex = targetIndex, rowHeightPx = rowHeightPx)
                    }
                }
            }

            // matchParentSize keeps the cover from forcing the card to grow.
            WatchlistEdgeCovers(
                scrollState = scrollState,
                rowHeightPx = rowHeightPx,
                modifier = Modifier.matchParentSize(),
            )
        }

        val draggedItem = activeDrag?.let { items.getOrNull(it.fromIndex) }
        if (activeDrag != null && draggedItem != null) {
            WatchlistDragOverlay(
                drag = activeDrag,
                item = draggedItem,
                scrollState = scrollState,
                rowHeightPx = rowHeightPx,
                settling = settling,
                settleProgressReady = settleProgressReady,
                settleProgress = { settleProgress.value },
            )
        }
    }
}

@Composable
private fun WatchlistDragOverlay(
    drag: WatchlistDrag,
    item: WatchlistItem,
    scrollState: ScrollState,
    rowHeightPx: Float,
    settling: Boolean,
    settleProgressReady: Boolean,
    settleProgress: () -> Float,
) {
    val shape = MaterialTheme.shapes.medium
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                // Placement only: scrolling and the drop animation must not recompose the list.
                .offset {
                    val progress = if (settleProgressReady) settleProgress() else 0f
                    val draggedOffset =
                        if (settling) {
                            drag.offset + ((drag.targetIndex - drag.fromIndex) * rowHeightPx - drag.offset) * progress
                        } else {
                            drag.offset
                        }
                    IntOffset(0, (drag.fromIndex * rowHeightPx + draggedOffset - scrollState.value).roundToInt())
                }
                .graphicsLayer {
                    scaleX = DRAG_SCALE
                    scaleY = DRAG_SCALE
                }
                .shadow(elevation = 18.dp, shape = shape, clip = false)
                .clip(shape)
                .border(width = 1.dp, color = primary.copy(alpha = 0.5f), shape = shape),
    ) {
        StockRow(
            data = item.toStockRowData(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            leading = { WatchlistRemoveButton(item = item, onClick = {}) },
            badge =
                if (item.isHolding) {
                    { WatchlistHoldingBadge() }
                } else {
                    null
                },
            trailing = { WatchlistDragHandle(item = item, dragging = true) },
        )
    }
}

@Composable
private fun WatchlistDropSlot(
    targetIndex: Int,
    rowHeightPx: Float,
) {
    val shape = MaterialTheme.shapes.medium
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .offset { IntOffset(0, (targetIndex * rowHeightPx).roundToInt() + 2.dp.roundToPx()) }
                .height(StockRowHeight - 4.dp)
                .clip(shape)
                .background(primary.copy(alpha = 0.05f))
                .drawBehind {
                    drawOutline(
                        outline = shape.createOutline(size, layoutDirection, this),
                        color = primary.copy(alpha = 0.45f),
                        style =
                            Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                            ),
                    )
                },
    )
}

private const val ORDER_ACK_TIMEOUT_MS = 1_000L
private const val DRAG_SCALE = 1.04f

private fun WatchlistItem.toStockRowData(): StockRowData =
    StockRowData(
        id = quoteId,
        name = name,
        code = code,
        subtitle = pinYin.ifBlank { code },
        price = price,
        changeAmount = changeAmount,
        changePercent = changePercent,
        preClose = preClose,
        trends = trends,
        hasQuote = hasQuote,
    )
