package com.yoke.gainful.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.LoginWithIdentifierNavKey
import com.yoke.gainful.feature.account.navigation.ProfileNavKey
import com.yoke.gainful.feature.account.navigation.accountEntry
import com.yoke.gainful.feature.dashboard.navigation.DashboardNavKey
import com.yoke.gainful.feature.dashboard.navigation.dashboardEntry
import com.yoke.gainful.feature.holdings.navigation.HoldingsFeatureHost
import com.yoke.gainful.feature.holdings.navigation.HoldingsNavKey
import com.yoke.gainful.feature.holdings.navigation.StockDetailNavKey
import com.yoke.gainful.feature.legal.navigation.LegalDocumentNavKey
import com.yoke.gainful.feature.legal.navigation.legalEntry
import com.yoke.gainful.feature.settings.navigation.settingsEntry
import com.yoke.gainful.feature.transactions.navigation.AddTransactionNavKey
import com.yoke.gainful.feature.transactions.navigation.TransactionsNavKey
import com.yoke.gainful.feature.transactions.navigation.transactionsEntry
import com.yoke.gainful.feature.watchlist.navigation.watchlistEntry
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.session.SessionExpiredDialogHost
import com.yoke.gainful.sync.SyncCoordinator
import org.koin.compose.koinInject

@Composable
internal fun MainNavigationHost(
    sessionKey: Long,
    isForeground: Boolean,
    pendingLoginEmail: String? = null,
    onPendingLoginConsumed: () -> Unit = {},
    profile: UserProfile? = null,
) {
    key(sessionKey) {
        val viewModelStoreRegistry = koinInject<ViewModelStoreRegistry>()
        val syncCoordinator = koinInject<SyncCoordinator>()
        viewModelStoreRegistry.beginSession(sessionKey)
        val navigationState =
            rememberNavigationState(
                startKey = DashboardNavKey,
                topLevelKeys = TOP_LEVEL_NAV_ITEMS.keys,
                configuration = serializersConfig,
            )
        val navigator = remember { Navigator(navigationState) }
        val currentKey = navigationState.currentKey
        LaunchedEffect(currentKey, isForeground) {
            if (isForeground && currentKey.isTransactionDataDestination()) {
                syncCoordinator.requestTransactionSyncIfStale()
            }
        }
        LaunchedEffect(pendingLoginEmail) {
            val email = pendingLoginEmail
            if (!email.isNullOrBlank()) {
                navigator.navigate(LoginWithIdentifierNavKey(email, exitRegistration = true))
                onPendingLoginConsumed()
            }
        }

        HoldingsFeatureHost(
            isHoldingsActive = navigationState.currentKey == HoldingsNavKey,
        ) { registerHoldings, allocationOverlay, allocationOverlayMounted ->
            val entryProvider =
                entryProvider {
                    dashboardEntry(
                        onViewAllHoldings = { navigator.navigate(HoldingsNavKey) },
                        onAddTransaction = { navigator.navigate(AddTransactionNavKey) },
                    )
                    watchlistEntry(
                        onStockClick = { code, name, pinYin ->
                            navigator.navigate(StockDetailNavKey(code, name, pinYin))
                        },
                    )
                    transactionsEntry(navigator)
                    registerHoldings(this, navigator)
                    settingsEntry(
                        onNavigateToTransactions = { navigator.navigate(TransactionsNavKey) },
                        onNavigateToLogin = { navigator.navigate(LoginNavKey()) },
                        onNavigateToProfile = { navigator.navigate(ProfileNavKey) },
                        onNavigateToLegal = { navigator.navigate(LegalDocumentNavKey(it)) },
                    )
                    accountEntry(navigator)
                    legalEntry(navigator)
                }

            GainfulNavGraph(
                navigationState = navigationState,
                navigator = navigator,
                entryProvider = entryProvider,
                allocationOverlay = allocationOverlay,
                allocationOverlayMounted = allocationOverlayMounted,
                profile = profile,
            )
        }
        SessionExpiredDialogHost(
            onRelogin = { username ->
                navigator.navigate(
                    LoginWithIdentifierNavKey(
                        identifier = username.orEmpty(),
                        sessionExpired = true,
                        exitRegistration = true,
                    ),
                )
            },
        )
    }
}

private fun NavKey.isTransactionDataDestination(): Boolean =
    this is DashboardNavKey ||
        this is HoldingsNavKey ||
        this is TransactionsNavKey ||
        this is StockDetailNavKey
