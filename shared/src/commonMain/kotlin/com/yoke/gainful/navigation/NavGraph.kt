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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.designsystem.components.BottomBar
import com.yoke.gainful.designsystem.components.BottomBarItem
import com.yoke.gainful.designsystem.components.LocalSharedLabelOverlay
import com.yoke.gainful.designsystem.components.LocalSharedTransitionScope
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.components.NavigationRail
import com.yoke.gainful.designsystem.components.NavigationRailItem
import com.yoke.gainful.designsystem.components.SharedLabelOverlayState
import com.yoke.gainful.designsystem.components.platformNavigationBarsPadding
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.TextMuted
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
    val visible = navigationState.currentKey == navigationState.currentTopLevelKey
    val selectedIndex = keys.indexOf(navigationState.currentTopLevelKey).coerceAtLeast(0)
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isLargeScreen = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalSharedLabelOverlay provides labelOverlay,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Background)
                        .onGloballyPositioned { rootCoordinates[0] = it },
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .semantics {
                                if (allocationOverlayMounted) hideFromAccessibility()
                            }
                            .focusProperties {
                                onEnter = {
                                    if (allocationOverlayMounted) cancelFocusChange()
                                }
                            }
                            .focusGroup()
                            .onPreviewKeyEvent { allocationOverlayMounted },
                ) {
                    // On compact widths the rail animates to zero width; skip composing its five
                    // items (and their icon morphs) entirely instead of keeping a hidden copy of
                    // the bottom bar's destinations.
                    if (isLargeScreen) {
                        NavigationRail(visible = visible) {
                            navItems.forEachIndexed { index, item ->
                                val selected = index == selectedIndex
                                val labelColor by animateColorAsState(
                                    targetValue = if (selected) Gold else TextMuted,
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
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = labelColor,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavDisplay(
                            modifier = Modifier.fillMaxSize(),
                            onBack = {
                                if (!allocationOverlayMounted) navigator.goBack()
                            },
                            entries = entries,
                        )

                        BottomBar(
                            itemCount = navItems.size,
                            selectedIndex = selectedIndex,
                            visible = isLargeScreen.not() && visible,
                            modifier =
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .platformNavigationBarsPadding()
                                    .align(Alignment.BottomCenter),
                        ) {
                            navItems.forEachIndexed { index, item ->
                                val selected = index == selectedIndex
                                val labelColor by animateColorAsState(
                                    targetValue = if (selected) Gold else TextMuted,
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
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = labelColor,
                                        )
                                    },
                                )
                            }
                        }

                        val snackbarHostState = LocalSnackbarHostState.current
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier =
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 80.dp),
                            snackbar = { GainfulSnackbar(it) },
                        )
                    }
                }

                allocationOverlay()
            }
        }
    }
}
