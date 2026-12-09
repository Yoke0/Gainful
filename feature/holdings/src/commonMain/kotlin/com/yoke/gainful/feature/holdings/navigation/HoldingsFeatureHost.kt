package com.yoke.gainful.feature.holdings.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.holdings.overview.HoldingsAllocationOverlay
import com.yoke.gainful.feature.holdings.overview.HoldingsIntent
import com.yoke.gainful.feature.holdings.overview.HoldingsViewModel
import com.yoke.gainful.feature.holdings.overview.LocalAllocationOverlayState
import com.yoke.gainful.feature.holdings.overview.rememberAllocationOverlayState
import com.yoke.gainful.navigation.Navigator
import org.koin.compose.viewmodel.koinViewModel

/** The app shell wires feature slots and modal visibility without depending on the ViewModel. */
@Composable
fun HoldingsFeatureHost(
    isHoldingsActive: Boolean,
    content: @Composable (
        registerHoldings: (EntryProviderScope<NavKey>, Navigator) -> Unit,
        allocationOverlay: @Composable () -> Unit,
        allocationOverlayMounted: Boolean,
    ) -> Unit,
) {
    val viewModel = koinViewModel<HoldingsViewModel>()
    val uiState by viewModel.uiState.collectAsState()
    val overlayState = rememberAllocationOverlayState(uiState, isHoldingsActive)

    LaunchedEffect(isHoldingsActive, uiState.isAllocationOpen) {
        if (!isHoldingsActive && uiState.isAllocationOpen) {
            viewModel.onIntent(HoldingsIntent.DismissAllocation)
        }
    }

    CompositionLocalProvider(LocalAllocationOverlayState provides overlayState) {
        content(
            { scope, navigator -> with(scope) { holdingsEntry(navigator, viewModel) } },
            {
                HoldingsAllocationOverlay(
                    state = overlayState,
                    onDismiss = { viewModel.onIntent(HoldingsIntent.DismissAllocation) },
                )
            },
            overlayState.mounted,
        )
    }
}
