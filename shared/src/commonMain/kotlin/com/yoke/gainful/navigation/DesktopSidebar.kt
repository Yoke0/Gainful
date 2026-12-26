package com.yoke.gainful.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.yoke.gainful.designsystem.components.NavMotion
import com.yoke.gainful.designsystem.components.SidebarCollapsedWidth
import com.yoke.gainful.designsystem.components.SidebarItem
import com.yoke.gainful.designsystem.components.SidebarWidth
import com.yoke.gainful.feature.settings.navigation.SettingsNavKey
import com.yoke.gainful.model.UserProfile
import com.yoke.gainful.ui.ProfileAvatar
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.sidebar_collapse
import gainful.shared.generated.resources.sidebar_expand
import gainful.shared.generated.resources.sidebar_local_account
import gainful.shared.generated.resources.sidebar_sign_in_to_sync
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun DesktopSidebar(
    profile: UserProfile?,
    selectedKey: NavKey,
    titleBarHeight: Dp,
    navigationEnabled: Boolean,
    onNavigate: (NavKey) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var collapsed by remember { mutableStateOf(false) }
    val sidebarWidth by animateDpAsState(
        targetValue = if (collapsed) SidebarCollapsedWidth else SidebarWidth,
        animationSpec = NavMotion.MoveDp,
        label = "sidebarWidth",
    )

    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .width(sidebarWidth)
                .padding(
                    start = 12.dp,
                    top = titleBarHeight,
                    end = 12.dp,
                    bottom = 12.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SidebarProfile(
            profile = profile,
            enabled = navigationEnabled,
            collapsed = collapsed,
            onProfileClick = onProfileClick,
            onToggleCollapsed = { collapsed = !collapsed },
        )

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
                showLabel = !collapsed,
                onNavigate = onNavigate,
            )
        }

        if (!collapsed) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }

        val settings = TOP_LEVEL_NAV_ITEMS[SettingsNavKey]
        if (settings != null) {
            val selected = selectedKey == SettingsNavKey
            SidebarItem(
                label = settings.label(),
                selected = selected,
                onClick = { onNavigate(SettingsNavKey) },
                enabled = navigationEnabled,
                showLabel = !collapsed,
                icon = { settings.icon(selected) },
            )
        }
    }
}

@Composable
private fun SidebarProfile(
    profile: UserProfile?,
    enabled: Boolean,
    collapsed: Boolean,
    onProfileClick: () -> Unit,
    onToggleCollapsed: () -> Unit,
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

    if (collapsed) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                    size = 40.dp,
                )
            }

            SidebarIconButton(
                icon = painterResource(DsRes.drawable.ic_chevron_right),
                contentDescription = stringResource(Res.string.sidebar_expand),
                enabled = enabled,
                onClick = onToggleCollapsed,
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ProfileClickTarget(
                enabled = enabled,
                onClick = onProfileClick,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            ) {
                ProfileAvatar(
                    avatarUrl = profile?.avatarUrl,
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

            SidebarIconButton(
                icon = painterResource(DsRes.drawable.ic_chevron_left),
                contentDescription = stringResource(Res.string.sidebar_collapse),
                enabled = enabled,
                onClick = onToggleCollapsed,
            )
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
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val containerColor by animateColorAsState(
        targetValue =
            if (hovered && enabled) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            } else {
                Color.Transparent
            },
        animationSpec = NavMotion.LabelColor,
        label = "sidebarProfileContainer",
    )

    Row(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .background(containerColor)
                .then(
                    if (description != null) {
                        Modifier.semantics { this.contentDescription = description }
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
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
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val containerColor by animateColorAsState(
        targetValue =
            if (hovered && enabled) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            } else {
                Color.Transparent
            },
        animationSpec = NavMotion.LabelColor,
        label = "sidebarIconButtonContainer",
    )

    Box(
        modifier =
            modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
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
