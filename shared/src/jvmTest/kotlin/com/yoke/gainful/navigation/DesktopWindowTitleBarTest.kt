package com.yoke.gainful.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.yoke.gainful.app.WindowTitleBarActions
import com.yoke.gainful.designsystem.theme.GainfulTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalComposeUiApi::class)
class DesktopWindowTitleBarTest {
    @Test
    fun dragAreaReceivesEmptyTitleBarPressesOnly() {
        var dragPresses = 0
        var minimizeClicks = 0
        ImageComposeScene(width = 400, height = 44) {
            GainfulTheme {
                DesktopWindowTitleBar(
                    height = 44.dp,
                    sidebarWidth = 100.dp,
                    sidebarExpanded = true,
                    navigationEnabled = true,
                    isMaximized = false,
                    onCollapseSidebar = {},
                    onExpandSidebar = {},
                    actions =
                        WindowTitleBarActions(
                            onMinimize = { minimizeClicks++ },
                            onToggleMaximize = {},
                            onClose = {},
                        ),
                    dragArea = {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.type == PointerEventType.Press) {
                                                    dragPresses++
                                                }
                                            }
                                        }
                                    },
                        )
                    },
                )
            }
        }.use { scene ->
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                position = Offset(180f, 22f),
                type = PointerType.Mouse,
                button = PointerButton.Primary,
            )
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                position = Offset(180f, 22f),
                type = PointerType.Mouse,
                button = PointerButton.Primary,
            )
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                position = Offset(270f, 22f),
                type = PointerType.Mouse,
                button = PointerButton.Primary,
            )
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                position = Offset(270f, 22f),
                type = PointerType.Mouse,
                button = PointerButton.Primary,
            )
            assertEquals(1, dragPresses)
            assertEquals(1, minimizeClicks)
        }
    }
}
