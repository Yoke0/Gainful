package com.yoke.gainful.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.app.LocalDesktopTitleBarNavigationEnabled
import com.yoke.gainful.app.desktopShellBackground
import com.yoke.gainful.designsystem.components.BottomBar
import com.yoke.gainful.designsystem.components.BottomBarItem
import com.yoke.gainful.designsystem.components.ContentAreaBounds
import com.yoke.gainful.designsystem.components.LocalBottomBarVisible
import com.yoke.gainful.designsystem.components.LocalContentAreaBounds
import com.yoke.gainful.designsystem.components.LocalIsDesktopPlatform
import com.yoke.gainful.designsystem.components.LocalWindowTitleBarHeight
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.components.NavigationRail
import com.yoke.gainful.designsystem.components.NavigationRailItem
import com.yoke.gainful.designsystem.platform.platformNavigationBarsPadding
import com.yoke.gainful.designsystem.transition.LocalSharedLabelOverlay
import com.yoke.gainful.designsystem.transition.LocalSharedTransitionScope
import com.yoke.gainful.designsystem.transition.SharedLabelOverlayState
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.ProfileNavKey
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.ui.GainfulSnackbarHost
import com.yoke.gainful.ui.LocalSnackbarHostState
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GainfulNavGraph(
    navigationState: NavigationState,
    navigator: Navigator,
    entryProvider: (NavKey) -> NavEntry<NavKey>,
    allocationOverlay: @Composable () -> Unit = {},
    allocationOverlayMounted: Boolean = false,
    profile: UserProfile? = null,
) {
    val focusManager = LocalFocusManager.current
    val labelOverlay = remember { SharedLabelOverlayState() }
    val contentAreaBounds = remember { mutableStateOf<ContentAreaBounds?>(null) }
    val contentAreaBoundsModifier =
        Modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInRoot()
            val updated =
                ContentAreaBounds(
                    leftPx = bounds.left.roundToInt(),
                    topPx = bounds.top.roundToInt(),
                    widthPx = bounds.width.roundToInt(),
                    heightPx = bounds.height.roundToInt(),
                )
            if (contentAreaBounds.value != updated) {
                contentAreaBounds.value = updated
            }
        }
    LaunchedEffect(allocationOverlayMounted) {
        if (allocationOverlayMounted) {
            focusManager.clearFocus(force = true)
        }
    }

    val keys = TOP_LEVEL_NAV_ITEMS.keys.toList()
    val navItems = TOP_LEVEL_NAV_ITEMS.values.toList()
    val isTopLevel = navigationState.currentKey == navigationState.currentTopLevelKey
    val selectedIndex = keys.indexOf(navigationState.currentTopLevelKey).coerceAtLeast(0)
    val windowChrome = LocalAppWindowChrome.current
    val titleBarNavigationEnabled = LocalDesktopTitleBarNavigationEnabled.current
    SideEffect { titleBarNavigationEnabled?.value = !allocationOverlayMounted }
    val isDesktop = windowChrome.isDesktop
    val customTitleBarActions = windowChrome.titleBarActions
    val titleBarInset =
        if (customTitleBarActions == null) {
            windowChrome.titleBarHeight
        } else {
            0.dp
        }
    val providedSidebarLayout = LocalDesktopSidebarLayout.current
    val sidebarState = providedSidebarLayout?.state ?: remember { SidebarResizeState() }
    val sidebarWidth =
        providedSidebarLayout?.width
            ?: animateDpAsState(
                targetValue = sidebarState.targetWidth,
                animationSpec = if (sidebarState.dragging) snap() else NavMotion.MoveDp,
                label = "sidebarWidth",
            ).value
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isLargeScreen = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val bottomBarAvailable = !isDesktop && !isLargeScreen
    val bottomBarVisible = bottomBarAvailable && isTopLevel
    // Reserve the bar's space per destination rather than from the current destination: an
    // exiting top-level page is still composed during the transition and would otherwise lose
    // its bottom padding, clamping the saved scroll offset before the page is disposed.
    val currentBottomBarAvailable by rememberUpdatedState(bottomBarAvailable)
    val entries =
        navigationState.toEntries { key ->
            val entry = entryProvider(key)
            val isTopLevelEntry = key in TOP_LEVEL_NAV_ITEMS
            NavEntry(
                navEntry = entry,
                content = {
                    CompositionLocalProvider(
                        LocalBottomBarVisible provides (currentBottomBarAvailable && isTopLevelEntry),
                    ) {
                        entry.Content()
                    }
                },
            )
        }
    val selectedLabelColor = MaterialTheme.colorScheme.primary
    val unselectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val overlayBlockingModifier =
        Modifier
            .semantics {
                if (allocationOverlayMounted) hideFromAccessibility()
            }
            .focusProperties {
                onEnter = {
                    if (allocationOverlayMounted) cancelFocusChange()
                }
            }
            .focusGroup()
            .onPreviewKeyEvent { allocationOverlayMounted }

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalSharedLabelOverlay provides labelOverlay,
            LocalBottomBarVisible provides bottomBarVisible,
            LocalContentAreaBounds provides contentAreaBounds.value,
            LocalIsDesktopPlatform provides isDesktop,
            // Overlays keep clear of native title-bar chrome while the content panel stays immersive.
            LocalWindowTitleBarHeight provides titleBarInset,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            when {
                                customTitleBarActions != null -> Modifier
                                isDesktop -> Modifier.desktopShellBackground()
                                else -> Modifier.background(MaterialTheme.colorScheme.background)
                            },
                        ),
            ) {
                if (isDesktop) {
                    DesktopContentRow(
                        profile = profile,
                        selectedKey = navigationState.currentTopLevelKey,
                        entries = entries,
                        navigator = navigator,
                        navItems = navItems,
                        keys = keys,
                        selectedIndex = selectedIndex,
                        allocationOverlayMounted = allocationOverlayMounted,
                        overlayBlockingModifier = overlayBlockingModifier,
                        sidebarState = sidebarState,
                        sidebarWidth = sidebarWidth,
                        sidebarTitleBarHeight = titleBarInset,
                        showSidebarHeader = customTitleBarActions == null,
                        contentAreaBoundsModifier = contentAreaBoundsModifier,
                    )
                } else {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .then(overlayBlockingModifier),
                    ) {
                        // Wide layouts keep the rail visible on secondary destinations too;
                        // compact widths use the bottom bar instead.
                        if (isLargeScreen) {
                            NavigationRail {
                                navItems.forEachIndexed { index, item ->
                                    val selected = index == selectedIndex
                                    val labelColor by animateColorAsState(
                                        targetValue = if (selected) selectedLabelColor else unselectedLabelColor,
                                        animationSpec = NavMotion.LabelColor,
                                        label = "railLabelColor",
                                    )
                                    NavigationRailItem(
                                        onClick = {
                                            if (!allocationOverlayMounted) navigator.navigate(keys[index])
                                        },
                                        isSelected = selected,
                                        icon = { item.icon(selected) },
                                        label = {
                                            Text(
                                                text = item.label(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = labelColor,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(contentAreaBoundsModifier),
                        ) {
                            NavContentHost(
                                entries = entries,
                                navigator = navigator,
                                navItems = navItems,
                                keys = keys,
                                selectedIndex = selectedIndex,
                                bottomBarVisible = bottomBarVisible,
                                showBottomBar = bottomBarVisible,
                                wideLayout = isLargeScreen,
                                allocationOverlayMounted = allocationOverlayMounted,
                            )
                        }
                    }
                }

                allocationOverlay()
            }
        }
    }
}

@Composable
private fun DesktopContentRow(
    profile: UserProfile?,
    selectedKey: NavKey,
    entries: List<NavEntry<NavKey>>,
    navigator: Navigator,
    navItems: List<TopLevelNavItem>,
    keys: List<NavKey>,
    selectedIndex: Int,
    allocationOverlayMounted: Boolean,
    overlayBlockingModifier: Modifier,
    sidebarState: SidebarResizeState,
    sidebarWidth: Dp,
    sidebarTitleBarHeight: Dp,
    showSidebarHeader: Boolean,
    contentAreaBoundsModifier: Modifier,
) {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .then(overlayBlockingModifier),
    ) {
        DesktopSidebar(
            profile = profile,
            selectedKey = selectedKey,
            titleBarHeight = sidebarTitleBarHeight,
            sidebarState = sidebarState,
            sidebarWidth = sidebarWidth,
            navigationEnabled = !allocationOverlayMounted,
            onNavigate = { key ->
                if (!allocationOverlayMounted) navigator.navigate(key)
            },
            onProfileClick = {
                if (!allocationOverlayMounted) {
                    navigator.navigate(
                        if (profile == null) LoginNavKey() else ProfileNavKey,
                    )
                }
            },
            showHeader = showSidebarHeader,
        )

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(contentAreaBoundsModifier)
                    .clip(RoundedCornerShape(topStart = 20.dp))
                    .background(MaterialTheme.colorScheme.background),
        ) {
            NavContentHost(
                entries = entries,
                navigator = navigator,
                navItems = navItems,
                keys = keys,
                selectedIndex = selectedIndex,
                bottomBarVisible = false,
                showBottomBar = false,
                wideLayout = true,
                allocationOverlayMounted = allocationOverlayMounted,
            )
        }
    }
}

@Composable
private fun NavContentHost(
    entries: List<NavEntry<NavKey>>,
    navigator: Navigator,
    navItems: List<TopLevelNavItem>,
    keys: List<NavKey>,
    selectedIndex: Int,
    bottomBarVisible: Boolean,
    showBottomBar: Boolean,
    wideLayout: Boolean,
    allocationOverlayMounted: Boolean,
    modifier: Modifier = Modifier,
) {
    val selectedLabelColor = MaterialTheme.colorScheme.primary
    val unselectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(modifier = modifier.fillMaxSize()) {
        NavDisplay(
            modifier = Modifier.fillMaxSize(),
            onBack = {
                if (!allocationOverlayMounted) navigator.goBack()
            },
            entries = entries,
        )

        if (showBottomBar) {
            BottomBar(
                itemCount = navItems.size,
                selectedIndex = selectedIndex,
                visible = bottomBarVisible,
                modifier =
                    Modifier
                        .padding(horizontal = 16.dp)
                        .platformNavigationBarsPadding()
                        .align(Alignment.BottomCenter),
            ) {
                navItems.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) selectedLabelColor else unselectedLabelColor,
                        animationSpec = NavMotion.LabelColor,
                        label = "barLabelColor",
                    )
                    BottomBarItem(
                        onClick = {
                            if (!allocationOverlayMounted) navigator.navigate(keys[index])
                        },
                        modifier = Modifier.weight(1f),
                        icon = { item.icon(selected) },
                        label = {
                            Text(
                                text = item.label(),
                                style = MaterialTheme.typography.labelMedium,
                                color = labelColor,
                            )
                        },
                    )
                }
            }
        }

        val snackbarHostState = LocalSnackbarHostState.current
        GainfulSnackbarHost(
            hostState = snackbarHostState,
            bottomBarVisible = bottomBarVisible,
            wideLayout = wideLayout,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
