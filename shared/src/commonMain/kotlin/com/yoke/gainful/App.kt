package com.yoke.gainful

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import com.yoke.gainful.common.time.TimeProvider
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.datastore.UserDataSource
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.feature.account.navigation.AvatarNavKey
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.LoginWithUsernameNavKey
import com.yoke.gainful.feature.account.navigation.accountEntry
import com.yoke.gainful.feature.dashboard.navigation.DashboardNavKey
import com.yoke.gainful.feature.dashboard.navigation.dashboardEntry
import com.yoke.gainful.feature.holdings.navigation.HoldingsFeatureHost
import com.yoke.gainful.feature.holdings.navigation.HoldingsNavKey
import com.yoke.gainful.feature.holdings.navigation.StockDetailNavKey
import com.yoke.gainful.feature.settings.navigation.settingsEntry
import com.yoke.gainful.feature.transactions.navigation.AddTransactionNavKey
import com.yoke.gainful.feature.transactions.navigation.TransactionsNavKey
import com.yoke.gainful.feature.transactions.navigation.transactionsEntry
import com.yoke.gainful.feature.watchlist.navigation.watchlistEntry
import com.yoke.gainful.model.AppSettings
import com.yoke.gainful.model.UserState
import com.yoke.gainful.navigation.GainfulNavGraph
import com.yoke.gainful.navigation.Navigator
import com.yoke.gainful.navigation.TOP_LEVEL_NAV_ITEMS
import com.yoke.gainful.navigation.rememberNavigationState
import com.yoke.gainful.navigation.serializersConfig
import com.yoke.gainful.network.exception.RefreshProfileResult
import com.yoke.gainful.sync.KLineFetchService
import com.yoke.gainful.sync.StockPriceFetchService
import com.yoke.gainful.sync.TransactionSyncService
import com.yoke.gainful.time.rememberSystemTimeZone
import com.yoke.gainful.ui.LocalCurrentTimeZone
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeProvider
import com.yoke.gainful.ui.ProvideGainLossColors
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.app_name
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun App(onTitleReady: (String) -> Unit = {}) {
    val title = stringResource(Res.string.app_name)
    SideEffect(title) { onTitleReady(title) }

    val fetchService = koinInject<StockPriceFetchService>()
    val kLineFetchService = koinInject<KLineFetchService>()
    val transactionSyncService = koinInject<TransactionSyncService>()
    val authRepository = koinInject<AuthRepository>()
    val userDataSource = koinInject<UserDataSource>()
    val timeProvider = koinInject<TimeProvider>()
    val systemTimeZone by rememberSystemTimeZone()

    GainfulTheme {
        val snackbarHostState = remember { SnackbarHostState() }
        CompositionLocalProvider(
            LocalSnackbarHostState provides snackbarHostState,
            LocalTimeProvider provides timeProvider,
            LocalCurrentTimeZone provides systemTimeZone,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
            ) {
                val repository = koinInject<AppSettingsRepository>()
                val appSettings by repository.appSettings.collectAsState(
                    initial = AppSettings(),
                )

                ProvideGainLossColors(scheme = appSettings.gainLossColorScheme) {
                    var showSplash by rememberSaveable { mutableStateOf(true) }
                    var navigateToLoginWithUsername by remember { mutableStateOf<String?>(null) }

                    // Redirect to login whenever the session can no longer be renewed
                    // (refresh token expired/revoked), including mid-session detection.
                    LaunchedEffect(Unit) {
                        authRepository.sessionExpired.collect { username ->
                            navigateToLoginWithUsername = username
                        }
                    }

                    val userState by userDataSource.userState.collectAsState(initial = UserState())

                    LaunchedEffect(userState.isLoggedIn) {
                        if (!userState.isLoggedIn) {
                            transactionSyncService.stopPeriodicSync()
                        }
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            transactionSyncService.stopPeriodicSync()
                        }
                    }

                    Crossfade(
                        targetState = showSplash,
                        animationSpec = tween(durationMillis = 300),
                        label = "splash",
                    ) { isSplash ->
                        if (isSplash) {
                            SplashScreen(
                                onInit = {
                                    fetchService.fetchAllHoldings()
                                    kLineFetchService.fetchAll()
                                    // Validate token and sync transactions on startup
                                    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                                        val isLoggedIn = userDataSource.userState.first().isLoggedIn
                                        if (!isLoggedIn) return@launch

                                        val result = authRepository.refreshProfile()
                                        when (result) {
                                            is RefreshProfileResult.Unauthorized -> {
                                                val username = userDataSource.userState.first().username
                                                if (username != null) {
                                                    navigateToLoginWithUsername = username
                                                }
                                            }

                                            is RefreshProfileResult.Success -> {
                                                transactionSyncService.sync()
                                            }

                                            is RefreshProfileResult.Error -> { /* transient, ignore */ }
                                        }
                                    }
                                },
                                onSplashFinished = {
                                    showSplash = false
                                    transactionSyncService.startPeriodicSync()
                                },
                            )
                        } else {
                            val navigationState =
                                rememberNavigationState(
                                    startKey = DashboardNavKey,
                                    topLevelKeys = TOP_LEVEL_NAV_ITEMS.keys,
                                    configuration = serializersConfig,
                                )
                            val navigator = remember { Navigator(navigationState) }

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
                                            onNavigateToLogin = { navigator.navigate(LoginNavKey) },
                                            onNavigateToAvatar = { navigator.navigate(AvatarNavKey) },
                                        )
                                        accountEntry(navigator)
                                    }

                                GainfulNavGraph(
                                    navigationState = navigationState,
                                    navigator = navigator,
                                    entryProvider = entryProvider,
                                    allocationOverlay = allocationOverlay,
                                    allocationOverlayMounted = allocationOverlayMounted,
                                )

                                // Navigate to login on token expiry. Keep the read/write out of
                                // the composition pass so a discarded pass cannot trigger it.
                                LaunchedEffect(navigateToLoginWithUsername) {
                                    val username = navigateToLoginWithUsername ?: return@LaunchedEffect
                                    navigateToLoginWithUsername = null
                                    navigator.navigate(
                                        LoginWithUsernameNavKey(
                                            username,
                                            sessionExpired = true,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
