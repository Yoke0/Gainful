package com.yoke.gainful.session

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.yoke.gainful.data.account.AccountSessionManager
import com.yoke.gainful.data.account.LegacyAccountDataMigrator
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.designsystem.components.LoadingSpinner
import com.yoke.gainful.feature.account.navigation.AuthEntryCoordinator
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.navigation.ViewModelStoreRegistry
import com.yoke.gainful.ui.PrefetchUserAvatar
import com.yoke.gainful.widget.clearWidgetData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.koin.compose.koinInject

@Composable
internal fun AppSessionHost(
    syncLifecycle: @Composable (AppSessionState) -> Unit,
    navigation: @Composable (Long, String?, () -> Unit, UserProfile?) -> Unit,
) {
    val authRepository = koinInject<AuthRepository>()
    val accountSessionManager = koinInject<AccountSessionManager>()
    val authEntryCoordinator = koinInject<AuthEntryCoordinator>()
    val legacyAccountDataMigrator = koinInject<LegacyAccountDataMigrator>()
    val viewModelStoreRegistry = koinInject<ViewModelStoreRegistry>()

    val authState by authRepository.authState.collectAsState()
    val currentScope by accountSessionManager.currentScope.collectAsState()
    val pendingLoginEmail by authEntryCoordinator.pendingLoginEmail.collectAsState()
    var splashFinished by rememberSaveable { mutableStateOf(false) }
    var sessionReady by remember { mutableStateOf(authRepository.isSessionRestored) }
    val session = resolveAppSession(authState, currentScope?.accountId, sessionReady, splashFinished)

    val profile = (authState as? AuthState.Authenticated)?.profile
    PrefetchUserAvatar(profile?.avatarUrl, profile?.id)
    var lastAccountId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(authState) {
        if (lastAccountId != null && lastAccountId != profile?.id) {
            clearWidgetData()
        }
        lastAccountId = profile?.id
    }
    LaunchedEffect(authState, sessionReady) {
        if (sessionReady && authState !is AuthState.Authenticated) {
            accountSessionManager.ensureLocalMode()
        }
    }
    syncLifecycle(session)
    LaunchedEffect(session.sessionKey) {
        viewModelStoreRegistry.beginSession(session.sessionKey)
    }

    Crossfade(
        targetState = session.showSplash,
        animationSpec = tween(durationMillis = 300),
        label = "splash",
    ) { isSplash ->
        if (isSplash) {
            SplashScreen(
                onInit = {
                    restoreSession(
                        restoreAccount = {
                            legacyAccountDataMigrator.migrate()
                            accountSessionManager.restore()
                        },
                        ensureLocalMode = accountSessionManager::ensureLocalMode,
                    )
                    sessionReady = true
                },
                onSplashFinished = { splashFinished = true },
            )
        } else {
            when (val content = session.content) {
                SessionContent.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingSpinner()
                    }
                }

                is SessionContent.ProfileRetry -> {
                    ProfileRetryScreen(
                        profileSync = content.profileSync,
                        onRetry = authRepository::refreshProfile,
                    )
                }

                SessionContent.Local -> {
                    navigation(
                        LOCAL_SESSION_KEY,
                        pendingLoginEmail,
                        authEntryCoordinator::consumeLoginRequest,
                        null,
                    )
                }

                is SessionContent.Account -> {
                    navigation(content.sessionKey, null, {}, profile)
                }
            }
        }
    }
}

internal suspend fun restoreSession(
    restoreAccount: suspend () -> Unit,
    ensureLocalMode: suspend () -> Unit,
) {
    try {
        restoreAccount()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        try {
            ensureLocalMode()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep startup moving even if the local fallback fails.
        }
    }
    // Account writes can finish in NonCancellable; never mark a disposed host ready.
    currentCoroutineContext().ensureActive()
}
