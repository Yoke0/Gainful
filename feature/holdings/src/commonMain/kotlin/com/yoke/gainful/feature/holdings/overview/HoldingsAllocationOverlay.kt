package com.yoke.gainful.feature.holdings.overview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.yoke.gainful.designsystem.components.LocalSharedTransitionScope
import com.yoke.gainful.feature.holdings.overview.components.ALLOCATION_OVERLAY_HOLD_DURATION
import com.yoke.gainful.feature.holdings.overview.components.AllocationFullscreen
import com.yoke.gainful.feature.holdings.overview.components.AllocationItem
import com.yoke.gainful.feature.holdings.overview.components.AllocationPanelBounds
import com.yoke.gainful.feature.holdings.overview.components.buildAllocationItems
import kotlinx.coroutines.flow.first

internal data class AllocationOverlayState(
    val items: List<AllocationItem>,
    val visibility: MutableTransitionState<Boolean>,
    val panelBounds: MutableState<AllocationPanelBounds?>,
) {
    val mounted: Boolean
        get() = visibility.currentState || visibility.targetState || !visibility.isIdle
}

internal val LocalAllocationOverlayState = staticCompositionLocalOf<AllocationOverlayState?> { null }

/** One snapshot for both shared-element endpoints, retained until the overlay actually exits. */
@Composable
internal fun rememberAllocationOverlayState(
    uiState: HoldingsUiState,
    isHoldingsActive: Boolean,
): AllocationOverlayState {
    val liveItems =
        remember(uiState.holdings, uiState.totalValue) {
            buildAllocationItems(uiState.holdings, uiState.totalValue)
        }
    val visibility = remember { MutableTransitionState(false) }
    val panelBounds = remember { mutableStateOf<AllocationPanelBounds?>(null) }
    var frozenItems by remember { mutableStateOf<List<AllocationItem>?>(null) }
    val open = uiState.isAllocationOpen && isHoldingsActive
    visibility.targetState = open

    LaunchedEffect(open) {
        if (open) {
            // Reversing an unfinished exit must retain the same shared-element keys and geometry.
            if (frozenItems == null) frozenItems = liveItems
        } else {
            snapshotFlow { visibility.isIdle && !visibility.currentState }.first { it }
            frozenItems = null
        }
    }
    return AllocationOverlayState(
        items = frozenItems ?: liveItems,
        visibility = visibility,
        panelBounds = panelBounds,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun HoldingsAllocationOverlay(
    state: AllocationOverlayState,
    onDismiss: () -> Unit,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return
    val focusRequester = remember { FocusRequester() }

    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = state.mounted,
        onBackCompleted = onDismiss,
    )

    AnimatedVisibility(
        visibleState = state.visibility,
        enter = EnterTransition.None,
        exit = fadeOut(tween(durationMillis = 1, delayMillis = ALLOCATION_OVERLAY_HOLD_DURATION)),
    ) {
        LaunchedEffect(Unit) { focusRequester.requestFocus() }
        Box(modifier = Modifier.focusRequester(focusRequester).focusable()) {
            AllocationFullscreen(
                items = state.items,
                allocationOpen = state.visibility.targetState,
                panelBounds = state.panelBounds.value,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = this@AnimatedVisibility,
                onDismiss = onDismiss,
            )
        }
    }
}
