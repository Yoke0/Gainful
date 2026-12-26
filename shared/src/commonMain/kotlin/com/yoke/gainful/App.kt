package com.yoke.gainful

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.yoke.gainful.app.AppEnvironment
import com.yoke.gainful.app.AppNoticeEffects
import com.yoke.gainful.app.AppSyncPrompt
import com.yoke.gainful.app.PeriodicSyncEffect
import com.yoke.gainful.app.rememberIsForeground
import com.yoke.gainful.navigation.MainNavigationHost
import com.yoke.gainful.session.AppSessionHost
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.app_name
import org.jetbrains.compose.resources.stringResource

@Composable
fun App(onTitleReady: (String) -> Unit = {}) {
    val title = stringResource(Res.string.app_name)
    SideEffect(title) { onTitleReady(title) }

    AppEnvironment {
        val isForeground = rememberIsForeground()
        AppNoticeEffects()
        AppSessionHost(
            syncLifecycle = { session ->
                PeriodicSyncEffect(session.showSplash, session.periodicSyncEnabled, isForeground)
            },
        ) { key, email, onConsumed, profile ->
            MainNavigationHost(
                sessionKey = key,
                isForeground = isForeground,
                pendingLoginEmail = email,
                onPendingLoginConsumed = onConsumed,
                profile = profile,
            )
        }
        AppSyncPrompt()
    }
}
