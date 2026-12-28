package com.yoke.gainful

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.yoke.gainful.app.AppEnvironment
import com.yoke.gainful.app.AppNoticeEffects
import com.yoke.gainful.app.AppSyncPrompt
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.app.LocalDesktopTitleBarNavigationEnabled
import com.yoke.gainful.app.PeriodicSyncEffect
import com.yoke.gainful.app.desktopShellBackground
import com.yoke.gainful.app.rememberIsForeground
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.interaction.GainfulFocusRestorationHost
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorHost
import com.yoke.gainful.navigation.DesktopSidebarLayout
import com.yoke.gainful.navigation.DesktopWindowTitleBar
import com.yoke.gainful.navigation.LocalDesktopSidebarLayout
import com.yoke.gainful.navigation.MainNavigationHost
import com.yoke.gainful.navigation.SidebarResizeState
import com.yoke.gainful.session.AppSessionHost
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.app_name
import org.jetbrains.compose.resources.stringResource

@Composable
fun App(
    onTitleReady: (String) -> Unit = {},
    onSidebarWidthChanged: (Dp) -> Unit = {},
    titleBarDragArea: @Composable () -> Unit = {},
) {
    val title = stringResource(Res.string.app_name)
    SideEffect(title) { onTitleReady(title) }

    AppEnvironment {
        val windowChrome = LocalAppWindowChrome.current
        val titleBarActions = windowChrome.titleBarActions
        val shellModifier =
            if (titleBarActions != null) {
                Modifier.desktopShellBackground()
            } else {
                Modifier
            }

        // Keep the app-drawn title bar above the session host so window controls stay available
        // during the splash, loading, and retry states.
        GainfulFocusRestorationHost(enabled = windowChrome.isDesktop) { focusRoot ->
            GainfulPointerCursorHost(modifier = Modifier.fillMaxSize().then(shellModifier).then(focusRoot)) {
                if (windowChrome.isDesktop) {
                    val sidebarState = remember { SidebarResizeState() }
                    val titleBarNavigationEnabled = remember { mutableStateOf(true) }
                    val sidebarWidth by
                        animateDpAsState(
                            targetValue = sidebarState.targetWidth,
                            animationSpec = if (sidebarState.dragging) snap() else NavMotion.MoveDp,
                            label = "sidebarWidth",
                        )
                    SideEffect { onSidebarWidthChanged(sidebarWidth) }
                    CompositionLocalProvider(
                        LocalDesktopSidebarLayout provides
                            DesktopSidebarLayout(
                                state = sidebarState,
                                width = sidebarWidth,
                            ),
                        LocalDesktopTitleBarNavigationEnabled provides titleBarNavigationEnabled,
                    ) {
                        if (titleBarActions != null) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                DesktopWindowTitleBar(
                                    height = windowChrome.titleBarHeight,
                                    sidebarWidth = sidebarWidth,
                                    sidebarExpanded = sidebarState.isExpanded,
                                    navigationEnabled = titleBarNavigationEnabled.value,
                                    isMaximized = windowChrome.isMaximized,
                                    onCollapseSidebar = sidebarState::collapse,
                                    onExpandSidebar = sidebarState::expand,
                                    actions = titleBarActions,
                                    dragArea = titleBarDragArea,
                                )
                                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    AppContent()
                                }
                            }
                        } else {
                            AppContent()
                        }
                    }
                } else {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    Box(modifier = Modifier.fillMaxSize()) {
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
