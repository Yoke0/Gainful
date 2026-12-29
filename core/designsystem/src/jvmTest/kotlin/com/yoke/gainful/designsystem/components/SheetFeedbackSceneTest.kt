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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(InternalComposeUiApi::class)
class SheetFeedbackSceneTest {
    @Test
    fun feedbackFloatsWithoutChangingSheetLayout() {
        var showFeedback by mutableStateOf(false)
        var headerTop = Float.NaN
        val dispatcher = StandardTestDispatcher()
        ImageComposeScene(width = 320, height = 480, coroutineContext = dispatcher) {
            GainfulBottomSheet(
                onDismissRequest = {},
                showCloseButton = false,
                header = {
                    Box(
                        Modifier
                            .size(8.dp)
                            .onGloballyPositioned { headerTop = it.positionInWindow().y },
                    )
                },
                feedback =
                    if (showFeedback) {
                        {
                            Box(Modifier.size(40.dp))
                        }
                    } else {
                        null
                    },
            ) {
                Spacer(Modifier.height(100.dp))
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
            val initialHeaderTop = headerTop

            showFeedback = true
            frames(4)

            assertEquals(initialHeaderTop, headerTop)
        }
        dispatcher.scheduler.runCurrent()
    }
}
