package com.yoke.gainful

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.yoke.gainful.api.Failure
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.account.LOCAL_ACCOUNT_ID
import com.yoke.gainful.data.account.LegacyAccountDataMigrator
import com.yoke.gainful.data.repository.AppSettingsRepository
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthNoticeMessage
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.data.repository.canStartSync
import com.yoke.gainful.data.time.TimeZoneMonitor
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.designsystem.theme.GainfulTheme
import com.yoke.gainful.feature.account.navigation.AuthEntryCoordinator
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.LoginWithIdentifierNavKey
import com.yoke.gainful.feature.account.navigation.ProfileNavKey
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
import com.yoke.gainful.navigation.GainfulNavGraph
import com.yoke.gainful.navigation.Navigator
import com.yoke.gainful.navigation.TOP_LEVEL_NAV_ITEMS
import com.yoke.gainful.navigation.ViewModelStoreRegistry
import com.yoke.gainful.navigation.rememberNavigationState
import com.yoke.gainful.navigation.serializersConfig
import com.yoke.gainful.session.ProfileRetryScreen
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.sync.SyncPromptDialog
import com.yoke.gainful.sync.TransactionSyncService
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.LocalTimeZone
import com.yoke.gainful.ui.PrefetchUserAvatar
import com.yoke.gainful.ui.ProvideGainLossColors
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.widget.clearWidgetData
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.account_switch_server_session_notice
import gainful.shared.generated.resources.app_name
import gainful.shared.generated.resources.logout_account_data_clear_failed
import gainful.shared.generated.resources.logout_server_session_notice
import gainful.shared.generated.resources.sync_retry_action
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private const val LOCAL_SESSION_KEY = -1L

@Composable
fun App(onTitleReady: (String) -> Unit = {}) {
    val title = stringResource(Res.string.app_name)
    SideEffect(title) { onTitleReady(title) }

    val transactionSyncService = koinInject<TransactionSyncService>()
    val syncCoordinator = koinInject<SyncCoordinator>()
    val authRepository = koinInject<AuthRepository>()
    val accountSessionManager = koinInject<AccountSessionManager>()
    val authEntryCoordinator = koinInject<AuthEntryCoordinator>()
    val legacyAccountDataMigrator = koinInject<LegacyAccountDataMigrator>()
    val timeZoneMonitor = koinInject<TimeZoneMonitor>()
    val viewModelStoreRegistry = koinInject<ViewModelStoreRegistry>()
    val currentTimeZone by timeZoneMonitor.currentTimeZone.collectAsState(initial = TimeZone.currentSystemDefault())

    val authState by authRepository.authState.collectAsState()
    val pendingLoginEmail by authEntryCoordinator.pendingLoginEmail.collectAsState()
    val currentScope by accountSessionManager.currentScope.collectAsState()
    val syncPrompt by transactionSyncService.syncPrompt.collectAsState()
    val authenticatedSessionKey = (authState as? AuthState.Authenticated)?.sessionEpoch
    val authenticatedAccountId = (authState as? AuthState.Authenticated)?.profile?.id
    val canStartSync =
        authState.canStartSync &&
            authenticatedAccountId != null &&
            currentScope?.accountId == authenticatedAccountId
    val mainSessionKey =
        authenticatedSessionKey
            ?: if (currentScope?.accountId == LOCAL_ACCOUNT_ID) LOCAL_SESSION_KEY else null
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var sessionReady by remember { mutableStateOf(authRepository.isSessionRestored) }
    var lastAccountId by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { isForeground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { isForeground = false }

    LaunchedEffect(authState) {
        val accountId = (authState as? AuthState.Authenticated)?.profile?.id
        if (lastAccountId != null && lastAccountId != accountId) {
            clearWidgetData()
        }
        lastAccountId = accountId
    }

    LaunchedEffect(authState, sessionReady) {
        if (sessionReady && authState !is AuthState.Authenticated) {
            accountSessionManager.ensureLocalMode()
        }
    }

    GainfulTheme {
        PrefetchUserAvatar((authState as? AuthState.Authenticated)?.profile?.avatarUrl)
        val snackbarHostState = remember { SnackbarHostState() }
        val serverSessionNotice = stringResource(Res.string.logout_server_session_notice)
        val accountSwitchSessionNotice = stringResource(Res.string.account_switch_server_session_notice)
        val accountDataClearFailed = stringResource(Res.string.logout_account_data_clear_failed)
        val syncRetryAction = stringResource(Res.string.sync_retry_action)
        var syncErrorEvent by remember { mutableStateOf<SyncErrorEvent?>(null) }
        val syncErrorText = failureMessageText(syncErrorEvent?.failure)
        LaunchedEffect(authRepository) {
            authRepository.notice.filterNotNull().collect { current ->
                authRepository.consumeNotice(current.id)
                snackbarHostState.showSnackbar(
                    current.toNoticeMessage(
                        serverSessionNotice = serverSessionNotice,
                        accountSwitchSessionNotice = accountSwitchSessionNotice,
                        accountDataClearFailed = accountDataClearFailed,
                    ),
                )
            }
        }
        LaunchedEffect(syncCoordinator) {
            var nextEventId = 0L
            syncCoordinator.syncErrors.collect { failure ->
                nextEventId += 1
                syncErrorEvent = SyncErrorEvent(id = nextEventId, failure = failure)
            }
        }
        LaunchedEffect(syncErrorEvent?.id) {
            val event = syncErrorEvent ?: return@LaunchedEffect
            val result =
                snackbarHostState.showSnackbar(
                    message = syncErrorText,
                    actionLabel = syncRetryAction,
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) {
                syncCoordinator.retrySync()
            }
        }
        CompositionLocalProvider(
            LocalSnackbarHostState provides snackbarHostState,
            LocalTimeZone provides currentTimeZone,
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
                    LaunchedEffect(sessionReady, showSplash, canStartSync, isForeground) {
                        when {
                            !sessionReady || showSplash -> syncCoordinator.pausePeriodicSync()
                            !canStartSync -> syncCoordinator.stopPeriodicSync()
                            isForeground -> syncCoordinator.startPeriodicSync()
                            else -> syncCoordinator.pausePeriodicSync()
                        }
                    }

                    LaunchedEffect(mainSessionKey) {
                        viewModelStoreRegistry.beginSession(mainSessionKey)
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            syncCoordinator.stopPeriodicSync()
                        }
                    }

                    Crossfade(
                        targetState = !sessionReady || showSplash,
                        animationSpec = tween(durationMillis = 300),
                        label = "splash",
                    ) { isSplash ->
                        if (isSplash) {
                            SplashScreen(
                                onInit = {
                                    try {
                                        legacyAccountDataMigrator.migrate()
                                        accountSessionManager.restore()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        try {
                                            accountSessionManager.ensureLocalMode()
                                        } catch (_: Exception) {
                                            // Keep startup moving even if the local fallback fails.
                                        }
                                    }
                                    sessionReady = true
                                },
                                onSplashFinished = {
                                    showSplash = false
                                },
                            )
                        } else {
                            val authenticated = authState as? AuthState.Authenticated
                            if (authenticated != null) {
                                val profile = authenticated.profile
                                if (profile == null) {
                                    ProfileRetryScreen(
                                        profileSync = authenticated.profileSync,
                                        onRetry = { authRepository.refreshProfile() },
                                    )
                                } else if (currentScope?.accountId != profile.id) {
                                    SessionLoadingScreen()
                                } else {
                                    AuthenticatedContent(
                                        sessionKey = authenticated.sessionEpoch,
                                        isForeground = isForeground,
                                    )
                                }
                            } else if (currentScope?.accountId == LOCAL_ACCOUNT_ID) {
                                AuthenticatedContent(
                                    sessionKey = LOCAL_SESSION_KEY,
                                    isForeground = isForeground,
                                    pendingLoginEmail = pendingLoginEmail,
                                    onPendingLoginConsumed = authEntryCoordinator::consumeLoginRequest,
                                )
                            } else {
                                SessionLoadingScreen()
                            }
                        }
                    }

                    val prompt = syncPrompt
                    if (prompt != null) {
                        SyncPromptDialog(
                            prompt = prompt,
                            onConfirmMigration = transactionSyncService::confirmMigration,
                            onRetryMigration = transactionSyncService::retryMigration,
                            onCancelMigration = transactionSyncService::cancelMigration,
                            onConfirmCursorResync = transactionSyncService::confirmCursorResync,
                            onRetryCursorResync = transactionSyncService::retryCursorResync,
                            onCancelCursorResync = transactionSyncService::cancelCursorResync,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedContent(
    sessionKey: Long?,
    isForeground: Boolean,
    pendingLoginEmail: String? = null,
    onPendingLoginConsumed: () -> Unit = {},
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
                        onNavigateToLogin = { navigator.navigate(LoginNavKey) },
                        onNavigateToProfile = { navigator.navigate(ProfileNavKey) },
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
        }
    }
}

private fun NavKey.isTransactionDataDestination(): Boolean =
    this is DashboardNavKey ||
        this is HoldingsNavKey ||
        this is TransactionsNavKey ||
        this is StockDetailNavKey

private data class SyncErrorEvent(
    val id: Long,
    val failure: Failure?,
)

@Composable
private fun SessionLoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingSpinner()
    }
}

private fun AuthNotice.toNoticeMessage(
    serverSessionNotice: String,
    accountSwitchSessionNotice: String,
    accountDataClearFailed: String,
): String =
    messages.joinToString("\n") { message ->
        when (message) {
            AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN -> serverSessionNotice
            AuthNoticeMessage.ACCOUNT_SWITCH_SERVER_SESSION_MAY_REMAIN -> accountSwitchSessionNotice
            AuthNoticeMessage.ACCOUNT_DATA_CLEAR_FAILED -> accountDataClearFailed
        }
    }
