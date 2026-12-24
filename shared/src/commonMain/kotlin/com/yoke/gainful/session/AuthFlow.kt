package com.yoke.gainful.session

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.data.repository.AuthState
import com.yoke.gainful.designsystem.components.LocalWideLayout
import com.yoke.gainful.designsystem.components.platformNavigationBarsPadding
import com.yoke.gainful.feature.account.login.LoginScreen
import com.yoke.gainful.feature.account.login.LoginViewModel
import com.yoke.gainful.feature.account.register.RegisterScreen
import com.yoke.gainful.feature.account.register.RegisterViewModel
import com.yoke.gainful.navigation.SessionViewModelStoreRegistry
import com.yoke.gainful.navigation.ViewModelStoreRegistry
import com.yoke.gainful.ui.GainfulSnackbar
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AuthFlow(
    authState: AuthState,
    snackbarHostState: SnackbarHostState,
    onBack: (() -> Unit)? = null,
) {
    val sessionKey =
        when (authState) {
            is AuthState.Expired -> "expired-${authState.sessionExpiredEventId}"
            AuthState.LoggedOut -> "logged-out"
            is AuthState.Authenticated -> error("AuthFlow is only shown when signed out")
        }
    val authViewModelStoreRegistry = koinInject<SessionViewModelStoreRegistry>()
    val viewModelStoreOwner = rememberAuthViewModelStoreOwner(sessionKey, authViewModelStoreRegistry)
    val viewModelStoreRegistry = koinInject<ViewModelStoreRegistry>()
    viewModelStoreRegistry.beginSession(null)
    var showRegister by rememberSaveable(sessionKey) { mutableStateOf(false) }

    BackHandler(enabled = showRegister) { showRegister = false }

    val isLargeScreen =
        currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
        )

    CompositionLocalProvider(LocalWideLayout provides isLargeScreen) {
        Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            if (showRegister) {
                val viewModel = koinViewModel<RegisterViewModel>(viewModelStoreOwner = viewModelStoreOwner)
                RegisterScreen(
                    viewModel = viewModel,
                    onBack = { showRegister = false },
                    onNavigateToLogin = { showRegister = false },
                    onRegisterSuccess = {},
                )
            } else {
                val viewModel = koinViewModel<LoginViewModel>(viewModelStoreOwner = viewModelStoreOwner)
                val expired = authState as? AuthState.Expired
                LaunchedEffect(expired?.sessionExpiredEventId) {
                    if (expired != null) {
                        viewModel.showSessionExpired(expired.sessionExpiredEventId)
                    }
                }
                LoginScreen(
                    viewModel = viewModel,
                    onBack = { onBack?.invoke() },
                    onNavigateToRegister = { showRegister = true },
                    onLoginSuccess = {},
                    initialUsername = expired?.lastUsername.orEmpty(),
                    showBack = onBack != null,
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .platformNavigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                snackbar = { GainfulSnackbar(it) },
            )
        }
    }
}

@Composable
private fun rememberAuthViewModelStoreOwner(
    sessionKey: String,
    registry: SessionViewModelStoreRegistry,
): ViewModelStoreOwner {
    return remember(sessionKey, registry) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore
                get() = registry.storeFor(sessionKey)
        }
    }
}
