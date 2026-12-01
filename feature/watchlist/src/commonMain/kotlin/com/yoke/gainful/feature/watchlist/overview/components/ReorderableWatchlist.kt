package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yoke.gainful.model.WatchlistItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Fixed-height rows keep their layout order stable during dragging and share one drop animation. */
@Composable
internal fun ReorderableWatchlist(
    items: List<WatchlistItem>,
    editMode: Boolean,
    highlightedQuoteId: String?,
    scrollState: ScrollState,
    viewportTopPx: Float,
    viewportBottomPx: Float,
    onRemove: (String) -> Unit,
    onCommitOrder: (List<String>) -> Unit,
    onItemClick: (WatchlistItem) -> Unit,
) {
    val density = LocalDensity.current
    val rowHeightPx = with(density) { WatchlistRowHeight.toPx() }
    val autoScrollEdgePx = with(density) { 56.dp.toPx() }
    val autoScrollStepPx = with(density) { 8.dp.toPx() }
    val itemIds = items.map { it.quoteId }
    val currentItemIds by rememberUpdatedState(itemIds)
    val currentEditMode by rememberUpdatedState(editMode)
    val currentViewportTop by rememberUpdatedState(viewportTopPx)
    val currentViewportBottom by rememberUpdatedState(viewportBottomPx)
    val currentOnCommitOrder by rememberUpdatedState(onCommitOrder)

    var listTopInWindow by remember { mutableFloatStateOf(0f) }
    var dragState by remember { mutableStateOf<WatchlistDrag?>(null) }
    var dragSession by remember { mutableIntStateOf(0) }
    var dragStartScroll by remember { mutableIntStateOf(0) }
    var dragListTop by remember { mutableFloatStateOf(0f) }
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
                    withTimeoutOrNull(ORDER_ACK_TIMEOUT_MS) {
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

    LaunchedEffect(itemIds, editMode, pendingOrder) {
        val drag = dragState
        if (drag != null && (!currentEditMode || !drag.isCompatible(currentItemIds) || currentItemIds == pendingOrder)) {
            clearDrag()
        }
    }

    val autoScrollSession = dragSession
    LaunchedEffect(autoScrollSession) {
        val session = autoScrollSession
        while (session == dragSession && dragState != null && !settling) {
            val drag = dragState ?: break
            if (!currentEditMode || !drag.isCompatible(currentItemIds)) break
            val rowTop = dragListTop + drag.fromIndex * rowHeightPx + drag.offset - (scrollState.value - dragStartScroll)
            val direction =
                when {
                    rowTop < currentViewportTop + autoScrollEdgePx -> -1f
                    rowTop + rowHeightPx > currentViewportBottom - autoScrollEdgePx -> 1f
                    else -> 0f
                }
            if (direction != 0f) {
                val consumed = scrollState.scrollBy(direction * autoScrollStepPx)
                // Pointer movement and scrolling must update both offset and target slot.
                val currentDrag = dragState
                if (session == dragSession && !settling && currentEditMode && currentDrag?.isCompatible(currentItemIds) == true) {
                    dragState = currentDrag.moveBy(consumed, rowHeightPx)
                }
            }
            withFrameNanos { }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { listTopInWindow = it.boundsInWindow().top },
    ) {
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
                val animatedShift by key(index) {
                    animateFloatAsState(
                        targetValue = shift,
                        animationSpec = if (draggingIndex >= 0) tween(180) else snap(),
                        label = "watchlistRowShift",
                    )
                }
                val settleStartShift = remember(settling) { animatedShift }

                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                val progress = if (settleProgressReady) settleProgress.value else 0f
                                val offset = activeDrag?.offset ?: 0f
                                translationY =
                                    when {
                                        draggingIndex < 0 -> 0f
                                        isDragging && settling -> offset + ((targetIndex - draggingIndex) * rowHeightPx - offset) * progress
                                        isDragging -> offset
                                        settling -> settleStartShift + (shift - settleStartShift) * progress
                                        else -> animatedShift
                                    }
                                scaleX = if (isDragging) 1.012f else 1f
                                scaleY = if (isDragging) 1.012f else 1f
                            },
                ) {
                    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    WatchlistRow(
                        item = item,
                        editMode = editMode,
                        highlighted = highlightedQuoteId == item.quoteId,
                        dragging = isDragging,
                        showDivider = index < items.lastIndex,
                        onClick = { onItemClick(item) },
                        onRemove = { onRemove(item.quoteId) },
                        dragModifier =
                            Modifier.onGloballyPositioned { handleCoordinates = it }
                                .pointerInput(item.quoteId, editMode) {
                                    if (!editMode) return@pointerInput
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        // Different row handlers must not start overlapping multi-touch drags.
                                        if (dragState != null || settling) {
                                            down.consume()
                                            return@awaitEachGesture
                                        }
                                        val coordinates = handleCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                                        val rowIndex = currentIndex
                                        val order = currentItemIds
                                        if (order.getOrNull(rowIndex) != item.quoteId || !currentEditMode) return@awaitEachGesture
                                        down.consume()
                                        val session = ++dragSession
                                        var lastWindowY = coordinates.localToWindow(down.position).y
                                        dragState = WatchlistDrag(order, rowIndex)
                                        dragStartScroll = scrollState.value
                                        dragListTop = listTopInWindow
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
                                                    dragState = drag.moveBy(windowY - lastWindowY, rowHeightPx)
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
                                },
                    )
                }
            }
        }
    }
}

private const val ORDER_ACK_TIMEOUT_MS = 1_000L
