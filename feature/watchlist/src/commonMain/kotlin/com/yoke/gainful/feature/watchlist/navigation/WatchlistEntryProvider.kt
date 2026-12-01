package com.yoke.gainful.feature.watchlist.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.feature.watchlist.overview.WatchlistScreen
import com.yoke.gainful.feature.watchlist.overview.WatchlistViewModel
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.watchlistEntry(
    onStockClick: (code: String, name: String, pinYin: String) -> Unit,
) {
    entry<WatchlistNavKey> {
        val viewModel = koinViewModel<WatchlistViewModel>()
        WatchlistScreen(
            viewModel = viewModel,
            onStockClick = onStockClick,
        )
    }
}
