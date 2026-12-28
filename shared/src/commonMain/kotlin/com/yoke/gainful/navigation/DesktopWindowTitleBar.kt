package com.yoke.gainful.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.app.WindowTitleBarActions
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_minus
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.ic_window_maximize
import gainful.shared.generated.resources.ic_window_restore
import gainful.shared.generated.resources.window_close
import gainful.shared.generated.resources.window_maximize
import gainful.shared.generated.resources.window_minimize
import gainful.shared.generated.resources.window_restore
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private val WindowControlWidth = 46.dp

/**
 * App-drawn title bar used by hosts that hide their native decorations.
 *
 * The brand header stays in the sidebar column on the left while the window controls sit at the
 * right, matching the platform layout without changing the rest of the desktop shell.
 */
@Composable
internal fun DesktopWindowTitleBar(
    height: Dp,
    sidebarWidth: Dp,
    sidebarExpanded: Boolean,
    navigationEnabled: Boolean,
    isMaximized: Boolean,
    onCollapseSidebar: () -> Unit,
    onExpandSidebar: () -> Unit,
    actions: WindowTitleBarActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .width(sidebarWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            SidebarHeader(
                expanded = sidebarExpanded,
                enabled = navigationEnabled,
                onCollapse = onCollapseSidebar,
                onExpand = onExpandSidebar,
            )
        }

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
        )

        WindowTitleBarControls(
            isMaximized = isMaximized,
            actions = actions,
        )
    }
}

@Composable
private fun WindowTitleBarControls(
    isMaximized: Boolean,
    actions: WindowTitleBarActions,
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        WindowTitleBarButton(
            systemIcon = WindowControlIcon.Minimize,
            fallbackIcon = painterResource(DsRes.drawable.ic_minus),
            contentDescription = stringResource(Res.string.window_minimize),
            onClick = actions.onMinimize,
        )
        WindowTitleBarButton(
            systemIcon =
                if (isMaximized) {
                    WindowControlIcon.Restore
                } else {
                    WindowControlIcon.Maximize
                },
            fallbackIcon =
                painterResource(
                    if (isMaximized) {
                        Res.drawable.ic_window_restore
                    } else {
                        Res.drawable.ic_window_maximize
                    },
                ),
            contentDescription =
                stringResource(
                    if (isMaximized) {
                        Res.string.window_restore
                    } else {
                        Res.string.window_maximize
                    },
                ),
            onClick = actions.onToggleMaximize,
        )
        WindowTitleBarButton(
            systemIcon = WindowControlIcon.Close,
            fallbackIcon = painterResource(DsRes.drawable.ic_close),
            contentDescription = stringResource(Res.string.window_close),
            onClick = actions.onClose,
            isClose = true,
        )
    }
}

@Composable
private fun WindowTitleBarButton(
    systemIcon: WindowControlIcon,
    fallbackIcon: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isClose: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val hoveredActive = hovered && windowFocused
    val containerColor =
        when {
            isClose && hoveredActive -> MaterialTheme.colorScheme.error
            hoveredActive -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        }
    val contentColor =
        if (isClose && hoveredActive) {
            MaterialTheme.colorScheme.onError
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .width(WindowControlWidth)
                .background(containerColor)
                .semantics { this.contentDescription = contentDescription }
                .gainfulClickable(
                    shape = RectangleShape,
                    interactionSource = interactionSource,
                    stateLayerColor = contentColor,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        val systemIconRendered =
            SystemWindowControlIcon(
                icon = systemIcon,
                tint = contentColor,
            )
        if (!systemIconRendered) {
            Icon(
                painter = fallbackIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
