package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorState
import com.yoke.gainful.designsystem.interaction.LocalGainfulPointerCursorState
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds

@OptIn(InternalComposeUiApi::class)
class SheetDragCursorSceneTest {
    @Test
    fun changingMeasuredHeightCancelsActiveDragBeforeRelease() {
        var bodyHeight by mutableStateOf(100.dp)
        var headerTop = Float.NaN
        lateinit var cursorState: GainfulPointerCursorState
        val dispatcher = StandardTestDispatcher()
        ImageComposeScene(width = 320, height = 480, coroutineContext = dispatcher) {
            GainfulBottomSheet(
                onDismissRequest = { error("Interrupted drag must not dismiss") },
                showCloseButton = false,
                header = {
                    Box(Modifier.size(8.dp).onGloballyPositioned { headerTop = it.positionInWindow().y })
                },
            ) {
                cursorState = checkNotNull(LocalGainfulPointerCursorState.current)
                Spacer(Modifier.height(bodyHeight))
            }
        }.use { scene ->
            var time = 0.milliseconds

            fun frames(count: Int) {
                repeat(count) {
                    time += 16.milliseconds
                    dispatcher.scheduler.runCurrent()
                    scene.render(time.inWholeNanoseconds).close()
                }
            }

            frames(32)
            // The 28dp grab handle sits immediately above the header.
            val down = Offset(160f, headerTop - 16f)
            val moved = down + Offset(0f, 28f)
            scene.sendPointerEvent(PointerEventType.Press, down, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, moved)
            frames(3)
            assertEquals(GainfulPointerCursor.DragActive, cursorState.cursor)

            bodyHeight = 140.dp
            frames(4)
            assertNull(cursorState.cursor, "Changing a positive panel height must release the cursor")
            scene.sendPointerEvent(PointerEventType.Release, moved, button = PointerButton.Primary)
        }
        dispatcher.scheduler.runCurrent()
    }
}
