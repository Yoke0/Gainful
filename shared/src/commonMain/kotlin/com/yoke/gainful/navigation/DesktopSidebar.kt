package com.yoke.gainful.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.app.DesktopWindowTitleBarHeight
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulTooltipPlacement
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.components.SidebarItem
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorEffect
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorPriority
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.interaction.gainfulPointerCursor
import com.yoke.gainful.feature.settings.navigation.SettingsNavKey
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.ui.ProfileAvatar
import gainful.core.designsystem.generated.resources.app_icon
import gainful.core.designsystem.generated.resources.ic_side_navigation
import gainful.core.designsystem.generated.resources.ic_side_navigation_off
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.app_name
import gainful.shared.generated.resources.sidebar_collapse
import gainful.shared.generated.resources.sidebar_expand
import gainful.shared.generated.resources.sidebar_local_account
import gainful.shared.generated.resources.sidebar_resize
import gainful.shared.generated.resources.sidebar_sign_in_to_sync
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private val BrandLogoShape = RoundedCornerShape(8.dp)
private val SidebarHeaderButtonShape = RoundedCornerShape(8.dp)

@Composable
internal fun DesktopSidebar(
    profile: UserProfile?,
    selectedKey: NavKey,
    titleBarHeight: Dp,
    sidebarState: SidebarResizeState,
    sidebarWidth: Dp,
    navigationEnabled: Boolean,
    onNavigate: (NavKey) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
) {
    val currentWidth = rememberUpdatedState(sidebarWidth)
    val density = LocalDensity.current
    val resizeLabel = stringResource(Res.string.sidebar_resize)
    val handleInteraction = remember { MutableInteractionSource() }
    val handleHovered by handleInteraction.collectIsHoveredAsState()
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val handleHoverActive = handleHovered && windowFocused
    val handleColor by animateColorAsState(
        targetValue =
            if (handleHoverActive || sidebarState.dragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
            },
        animationSpec = NavMotion.LabelColor,
        label = "sidebarResizeHandle",
    )
    GainfulPointerCursorEffect(
        active = handleHoverActive,
        cursor = GainfulPointerCursor.HorizontalResize,
        priority = GainfulPointerCursorPriority.Hover,
    )
    GainfulPointerCursorEffect(
        active = sidebarState.dragging,
        cursor = GainfulPointerCursor.HorizontalResize,
    )

    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .width(sidebarWidth)
                .zIndex(1f),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = 12.dp,
                        top = titleBarHeight,
                        end = 12.dp,
                        bottom = 12.dp,
                    ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showHeader) {
                SidebarHeader(
                    expanded = sidebarState.isExpanded,
                    enabled = navigationEnabled,
                    onCollapse = sidebarState::collapse,
                    onExpand = sidebarState::expand,
                )
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SidebarNavItems(
                    keys = TOP_LEVEL_NAV_ITEMS.keys.filter { it != SettingsNavKey },
                    selectedKey = selectedKey,
                    enabled = navigationEnabled,
                    showLabel = sidebarState.isExpanded,
                    onNavigate = onNavigate,
                )
            }

            if (sidebarState.isExpanded) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }

            SidebarAccount(
                profile = profile,
                enabled = navigationEnabled,
                expanded = sidebarState.isExpanded,
                onProfileClick = onProfileClick,
            )

            val settings = TOP_LEVEL_NAV_ITEMS[SettingsNavKey]
            if (settings != null) {
                val selected = selectedKey == SettingsNavKey
                SidebarItem(
                    label = settings.label(),
                    selected = selected,
                    onClick = { onNavigate(SettingsNavKey) },
                    enabled = navigationEnabled,
                    showLabel = sidebarState.isExpanded,
                    icon = { settings.icon(selected) },
                )
            }
        }

        GainfulPlainTooltip(
            text = resizeLabel,
            placement = GainfulTooltipPlacement.End,
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 6.dp)
                    .fillMaxHeight()
                    .width(12.dp)
                    .then(
                        if (windowFocused) {
                            Modifier.gainfulPointerCursor(GainfulPointerCursor.HorizontalResize)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .hoverable(handleInteraction)
                        .semantics { contentDescription = resizeLabel }
                        .pointerInput(sidebarState) {
                            try {
                                detectHorizontalDragGestures(
                                    onDragStart = { sidebarState.startDrag(currentWidth.value) },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        sidebarState.dragBy(with(density) { dragAmount.toDp() })
                                    },
                                    onDragEnd = sidebarState::endDrag,
                                    onDragCancel = sidebarState::cancelDrag,
                                )
                            } finally {
                                // The window owns this state and can outlive the sidebar handle.
                                sidebarState.cancelDrag()
                            }
                        },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(4.dp)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(handleColor),
                )
            }
        }
    }
}

@Composable
internal fun SidebarHeader(
    expanded: Boolean,
    enabled: Boolean,
    onCollapse: () -> Unit,
    onExpand: () -> Unit,
) {
    val appName = stringResource(Res.string.app_name)
    val collapseLabel = stringResource(Res.string.sidebar_collapse)
    val expandLabel = stringResource(Res.string.sidebar_expand)

    Row(
        modifier = Modifier.fillMaxWidth().height(DesktopWindowTitleBarHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (expanded) {
            BrandLabel(
                appName = appName,
                modifier = Modifier.weight(1f),
            )
            SidebarIconButton(
                icon = painterResource(DsRes.drawable.ic_side_navigation_off),
                contentDescription = collapseLabel,
                enabled = enabled,
                onClick = onCollapse,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                BrandExpandButton(
                    expandLabel = expandLabel,
                    enabled = enabled,
                    onExpand = onExpand,
                )
            }
        }
    }
}

@Composable
private fun BrandLabel(
    appName: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandLogo()
        Text(
            text = appName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BrandExpandButton(
    expandLabel: String,
    enabled: Boolean,
    onExpand: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val showExpand = enabled && windowFocused && (hovered || focused)
    val logoAlpha by animateFloatAsState(
        targetValue = if (showExpand) 0f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "sidebarBrandLogoAlpha",
    )
    val expandAlpha by animateFloatAsState(
        targetValue = if (showExpand) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "sidebarExpandIconAlpha",
    )

    GainfulPlainTooltip(
        text = expandLabel,
        placement = GainfulTooltipPlacement.End,
    ) {
        Box(
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = expandLabel }
                    .onFocusChanged { focused = it.isFocused }
                    .gainfulClickable(
                        shape = CircleShape,
                        interactionSource = interaction,
                        enabled = enabled,
                        onClick = onExpand,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            BrandLogo(
                modifier =
                    Modifier.graphicsLayer {
                        alpha = logoAlpha
                    },
            )
            Icon(
                painter = painterResource(DsRes.drawable.ic_side_navigation),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            alpha = expandAlpha
                        },
            )
        }
    }
}

@Composable
private fun BrandLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(DsRes.drawable.app_icon),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .size(28.dp)
                .clip(BrandLogoShape)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    shape = BrandLogoShape,
                ),
    )
}

@Composable
private fun SidebarAccount(
    profile: UserProfile?,
    enabled: Boolean,
    expanded: Boolean,
    onProfileClick: () -> Unit,
) {
    val nickname = profile?.nickname?.takeIf { it.isNotBlank() }
    val username = profile?.username?.takeIf { it.isNotBlank() }
    val name =
        nickname
            ?: username
            ?: stringResource(Res.string.sidebar_local_account)
    val detail =
        when {
            profile == null -> stringResource(Res.string.sidebar_sign_in_to_sync)
            nickname != null && username != null && username != nickname -> username
            else -> null
        }

    if (expanded) {
        ProfileClickTarget(
            enabled = enabled,
            onClick = onProfileClick,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            ProfileAvatar(
                avatarUrl = profile?.avatarUrl,
                accountId = profile?.id,
                size = 40.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail != null) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    } else {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            GainfulPlainTooltip(
                text = listOfNotNull(name, detail).joinToString(" · "),
                placement = GainfulTooltipPlacement.End,
            ) {
                ProfileClickTarget(
                    enabled = enabled,
                    onClick = onProfileClick,
                    modifier = Modifier.size(48.dp),
                    description = name,
                    centerContent = true,
                ) {
                    ProfileAvatar(
                        avatarUrl = profile?.avatarUrl,
                        accountId = profile?.id,
                        size = 40.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileClickTarget(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    centerContent: Boolean = false,
    description: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .then(
                    if (description != null) {
                        Modifier.semantics { this.contentDescription = description }
                    } else {
                        Modifier
                    },
                )
                .gainfulClickable(
                    shape = MaterialTheme.shapes.medium,
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement =
            if (centerContent) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(10.dp)
            },
        content = content,
    )
}

@Composable
private fun SidebarIconButton(
    icon: Painter,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GainfulPlainTooltip(
        text = contentDescription,
        placement = GainfulTooltipPlacement.End,
    ) {
        Box(
            modifier =
                modifier
                    .size(30.dp)
                    .clip(SidebarHeaderButtonShape)
                    .gainfulClickable(
                        shape = SidebarHeaderButtonShape,
                        enabled = enabled,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SidebarNavItems(
    keys: List<NavKey>,
    selectedKey: NavKey,
    enabled: Boolean,
    showLabel: Boolean,
    onNavigate: (NavKey) -> Unit,
) {
    keys.forEach { key ->
        val item = TOP_LEVEL_NAV_ITEMS[key] ?: return@forEach
        val selected = key == selectedKey
        SidebarItem(
            label = item.label(),
            selected = selected,
            onClick = { onNavigate(key) },
            enabled = enabled,
            showLabel = showLabel,
            icon = { item.icon(selected) },
        )
    }
}
