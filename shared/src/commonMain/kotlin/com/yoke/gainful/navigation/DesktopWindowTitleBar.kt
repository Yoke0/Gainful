package com.yoke.gainful.navigation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.app.WindowTitleBarActions
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.window_close
import gainful.shared.generated.resources.window_maximize
import gainful.shared.generated.resources.window_minimize
import gainful.shared.generated.resources.window_restore
import org.jetbrains.compose.resources.stringResource

private val WindowControlWidth = 46.dp
private val WindowControlHeight = 32.dp
private val WindowControlEndInset = 8.dp
private val WindowControlGlyphSize = 10.dp
private val WindowControlShape = RoundedCornerShape(6.dp)
private val WindowCloseHover = Color(0xFFC42B1C)
private val WindowClosePressed = Color(0xFFA5261A)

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
    dragArea: @Composable () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxWidth().height(height)) {
        // The drag layer sits below the title-bar controls but inside the app's pointer-input
        // subtree, so hit testing can still reach it through the window-wide cursor host.
        dragArea()

        Row(
            modifier = Modifier.fillMaxSize(),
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
}

@Composable
private fun WindowTitleBarControls(
    isMaximized: Boolean,
    actions: WindowTitleBarActions,
) {
    Row(
        modifier = Modifier.fillMaxHeight().padding(end = WindowControlEndInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WindowTitleBarButton(
            icon = WindowControlIcon.Minimize,
            contentDescription = stringResource(Res.string.window_minimize),
            onClick = actions.onMinimize,
        )
        WindowTitleBarButton(
            icon =
                if (isMaximized) {
                    WindowControlIcon.Restore
                } else {
                    WindowControlIcon.Maximize
                },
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
            icon = WindowControlIcon.Close,
            contentDescription = stringResource(Res.string.window_close),
            onClick = actions.onClose,
            isClose = true,
        )
    }
}

@Composable
private fun WindowTitleBarButton(
    icon: WindowControlIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isClose: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val hoveredActive = hovered && windowFocused
    val pressedActive = pressed && windowFocused
    val containerColor =
        when {
            isClose && pressedActive -> WindowClosePressed
            isClose && hoveredActive -> WindowCloseHover
            pressedActive -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            hoveredActive -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
            else -> Color.Transparent
        }
    val contentColor =
        when {
            isClose && (hoveredActive || pressedActive) -> Color.White
            hoveredActive || pressedActive -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .width(WindowControlWidth)
                .height(WindowControlHeight)
                .background(containerColor, WindowControlShape)
                .semantics { this.contentDescription = contentDescription }
                .gainfulClickable(
                    shape = WindowControlShape,
                    interactionSource = interactionSource,
                    stateLayerColor = contentColor,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        WindowControlGlyph(
            icon = icon,
            tint = contentColor,
        )
    }
}

@Composable
private fun WindowControlGlyph(
    icon: WindowControlIcon,
    tint: Color,
) {
    Canvas(modifier = Modifier.size(WindowControlGlyphSize)) {
        val strokeWidth = 1.dp.toPx()
        val stroke =
            Stroke(
                width = strokeWidth,
                cap = StrokeCap.Butt,
                join = StrokeJoin.Miter,
            )
        val halfStroke = strokeWidth / 2f

        when (icon) {
            WindowControlIcon.Minimize -> {
                val y = size.height / 2f + halfStroke
                drawLine(
                    color = tint,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Butt,
                )
            }

            WindowControlIcon.Maximize -> {
                drawRect(
                    color = tint,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    style = stroke,
                )
            }

            WindowControlIcon.Restore -> {
                val backPath =
                    Path().apply {
                        moveTo(2.5.dp.toPx(), halfStroke)
                        lineTo(size.width - halfStroke, halfStroke)
                        lineTo(size.width - halfStroke, 7.5.dp.toPx())
                    }
                drawPath(
                    path = backPath,
                    color = tint,
                    style = stroke,
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(halfStroke, 2.5.dp.toPx()),
                    size = Size(7.dp.toPx(), 7.dp.toPx()),
                    style = stroke,
                )
            }

            WindowControlIcon.Close -> {
                drawLine(
                    color = tint,
                    start = Offset(halfStroke, halfStroke),
                    end = Offset(size.width - halfStroke, size.height - halfStroke),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Butt,
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width - halfStroke, halfStroke),
                    end = Offset(halfStroke, size.height - halfStroke),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Butt,
                )
            }
        }
    }
}
