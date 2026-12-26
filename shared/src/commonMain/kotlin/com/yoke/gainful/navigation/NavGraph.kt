package com.yoke.gainful.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.app.LocalAppWindowChrome
import com.yoke.gainful.designsystem.components.BottomBar
import com.yoke.gainful.designsystem.components.BottomBarItem
import com.yoke.gainful.designsystem.components.CompactTopAppBarHeight
import com.yoke.gainful.designsystem.components.DefaultTopAppBarHeight
import com.yoke.gainful.designsystem.components.LocalBottomBarVisible
import com.yoke.gainful.designsystem.components.LocalSharedLabelOverlay
import com.yoke.gainful.designsystem.components.LocalSharedTransitionScope
import com.yoke.gainful.designsystem.components.LocalTopAppBarHeight
import com.yoke.gainful.designsystem.components.LocalTopAppBarTitleOffset
import com.yoke.gainful.designsystem.components.LocalWideLayout
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.components.NavigationRail
import com.yoke.gainful.designsystem.components.NavigationRailItem
import com.yoke.gainful.designsystem.components.SharedLabelOverlayState
import com.yoke.gainful.designsystem.components.pageBottomPadding
import com.yoke.gainful.designsystem.components.platformNavigationBarsPadding
import com.yoke.gainful.feature.account.navigation.LoginNavKey
import com.yoke.gainful.feature.account.navigation.ProfileNavKey
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.ui.GainfulSnackbar
import com.yoke.gainful.ui.LocalSnackbarHostState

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
    val entries = navigationState.toEntries(entryProvider)
    val focusManager = LocalFocusManager.current
    val labelOverlay = remember { SharedLabelOverlayState() }
    // Keep the root coordinates in a plain holder: the shared-label clip only needs the bounds
    // when a morph starts, so tracking them must not write snapshot state on every root layout.
    val rootCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(allocationOverlayMounted) {
        if (allocationOverlayMounted) {
            focusManager.clearFocus(force = true)
            rootCoordinates[0]?.let { labelOverlay.fullBounds = it.boundsInRoot() }
        }
    }

    val keys = TOP_LEVEL_NAV_ITEMS.keys.toList()
    val navItems = TOP_LEVEL_NAV_ITEMS.values.toList()
    val isTopLevel = navigationState.currentKey == navigationState.currentTopLevelKey
    val selectedIndex = keys.indexOf(navigationState.currentTopLevelKey).coerceAtLeast(0)
    val windowChrome = LocalAppWindowChrome.current
    val isDesktop = windowChrome.isDesktop
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isLargeScreen = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val bottomBarVisible = !isDesktop && !isLargeScreen && isTopLevel
    val selectedLabelColor = MaterialTheme.colorScheme.primary
    val unselectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val desktopAccent = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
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
    val desktopBackgroundModifier =
        Modifier
            .background(
                Brush.verticalGradient(
                    colors =
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainer,
                            MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                ),
            )
            .drawBehind {
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(desktopAccent, Color.Transparent),
                            center = Offset(size.width * 0.08f, 0f),
                            radius = 420.dp.toPx(),
                        ),
                )
            }

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalSharedLabelOverlay provides labelOverlay,
            LocalBottomBarVisible provides bottomBarVisible,
            LocalWideLayout provides (isLargeScreen || isDesktop),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isDesktop) {
                                desktopBackgroundModifier
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.background)
                            },
                        )
                        .onGloballyPositioned { rootCoordinates[0] = it },
            ) {
                if (isDesktop) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(overlayBlockingModifier),
                    ) {
                        DesktopSidebar(
                            profile = profile,
                            selectedKey = navigationState.currentTopLevelKey,
                            titleBarHeight = windowChrome.titleBarHeight,
                            navigationEnabled = !allocationOverlayMounted,
                            onNavigate = { key ->
                                if (!allocationOverlayMounted) navigator.navigate(key)
                            },
                            onProfileClick = {
                                if (!allocationOverlayMounted) {
                                    navigator.navigate(
                                        if (profile == null) LoginNavKey else ProfileNavKey,
                                    )
                                }
                            },
                        )

                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(topStart = 20.dp))
                                    .background(MaterialTheme.colorScheme.background),
                        ) {
                            CompositionLocalProvider(
                                LocalTopAppBarHeight provides
                                    if (windowChrome.titleBarHeight > 0.dp) {
                                        CompactTopAppBarHeight
                                    } else {
                                        DefaultTopAppBarHeight
                                    },
                                LocalTopAppBarTitleOffset provides
                                    if (windowChrome.titleBarHeight > 0.dp) {
                                        // Center the title in the combined title-bar and top-bar
                                        // height while keeping controls below the native title bar.
                                        -(windowChrome.titleBarHeight * 0.5f)
                                    } else {
                                        0.dp
                                    },
                            ) {
                                NavContentHost(
                                    entries = entries,
                                    navigator = navigator,
                                    navItems = navItems,
                                    keys = keys,
                                    selectedIndex = selectedIndex,
                                    bottomBarVisible = false,
                                    showBottomBar = false,
                                    allocationOverlayMounted = allocationOverlayMounted,
                                    modifier = Modifier.padding(top = windowChrome.titleBarHeight),
                                )
                            }
                        }
                    }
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
                                    .fillMaxHeight(),
                        ) {
                            NavContentHost(
                                entries = entries,
                                navigator = navigator,
                                navItems = navItems,
                                keys = keys,
                                selectedIndex = selectedIndex,
                                bottomBarVisible = bottomBarVisible,
                                showBottomBar = bottomBarVisible,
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
private fun NavContentHost(
    entries: List<NavEntry<NavKey>>,
    navigator: Navigator,
    navItems: List<TopLevelNavItem>,
    keys: List<NavKey>,
    selectedIndex: Int,
    bottomBarVisible: Boolean,
    showBottomBar: Boolean,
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .pageBottomPadding(bottomBarVisible = bottomBarVisible),
            snackbar = { GainfulSnackbar(it) },
        )
    }
}
