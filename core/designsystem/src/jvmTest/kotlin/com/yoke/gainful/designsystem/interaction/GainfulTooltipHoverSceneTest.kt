package com.yoke.gainful.designsystem.interaction

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(InternalComposeUiApi::class)
class GainfulTooltipHoverSceneTest {
    @Test
    fun hoverAfterActivationRequiresLeavingTheAnchor() {
        var focused by mutableStateOf(true)
        val dispatcher = StandardTestDispatcher()
        val tooltip = "Hover label"
        ImageComposeScene(200, 200, coroutineContext = dispatcher) {
            val sceneWindow = LocalWindowInfo.current
            val window =
                remember(sceneWindow) {
                    object : WindowInfo by sceneWindow {
                        override val isWindowFocused: Boolean get() = focused
                    }
                }
            CompositionLocalProvider(LocalWindowInfo provides window) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GainfulPlainTooltip(tooltip) { Box(Modifier.size(48.dp)) }
                }
            }
        }.use { scene ->
            var time = 0.milliseconds

            fun assertTooltip(visible: Boolean) {
                repeat(20) {
                    time += 16.milliseconds
                    dispatcher.scheduler.runCurrent()
                    scene.render(time.inWholeNanoseconds).close()
                }
                val present =
                    scene.semanticsOwners.any { owner ->
                        owner.getAllSemanticsNodes(mergingEnabled = false).any { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == tooltip } == true
                        }
                    }
                assertEquals(visible, present)
            }

            fun move(x: Float) = scene.sendPointerEvent(PointerEventType.Move, Offset(x, 100f), type = PointerType.Mouse)

            assertTooltip(false)
            move(100f)
            assertTooltip(true)
            focused = false
            assertTooltip(false)
            focused = true
            assertTooltip(false)
            move(101f)
            assertTooltip(false)
            move(10f)
            move(100f)
            assertTooltip(true)
        }
    }
}
