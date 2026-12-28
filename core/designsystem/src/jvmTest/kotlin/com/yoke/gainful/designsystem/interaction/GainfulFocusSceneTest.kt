package com.yoke.gainful.designsystem.interaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import kotlinx.coroutines.test.StandardTestDispatcher
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(InternalComposeUiApi::class)
class GainfulFocusSceneTest {
    @Test
    fun retainedKeyboardFocusRestoresRingAndTooltip() = checkWindowFocusCycle(releaseFocus = false)

    @Test
    fun releasedKeyboardFocusRestoresRingAndTooltip() = checkWindowFocusCycle(releaseFocus = true)

    @Test
    fun clickingWindowRestoresRetainedKeyboardRing() = checkWindowFocusCycle(releaseFocus = false, clickWindow = true)

    @Test
    fun clickingWindowRestoresReleasedKeyboardRing() = checkWindowFocusCycle(releaseFocus = true, clickWindow = true)

    @Test
    fun clickingTextFieldOnActivationKeepsTextFieldFocus() = checkWindowFocusCycle(releaseFocus = true, clickTextField = true)

    private fun checkWindowFocusCycle(
        releaseFocus: Boolean,
        clickWindow: Boolean = false,
        clickTextField: Boolean = false,
    ) {
        var windowFocused by mutableStateOf(true)
        var anchorFocused = false
        var fieldFocused = false
        var anchorClicks = 0
        lateinit var focusManager: FocusManager
        val ringColor = Color.Magenta
        val tooltip = "Keyboard shortcut"
        val dispatcher = StandardTestDispatcher()
        ImageComposeScene(width = 200, height = 200, coroutineContext = dispatcher) {
            val sceneWindow = LocalWindowInfo.current
            val window =
                remember(sceneWindow) {
                    object : WindowInfo by sceneWindow {
                        override val isWindowFocused: Boolean get() = windowFocused
                    }
                }
            focusManager = LocalFocusManager.current
            CompositionLocalProvider(LocalWindowInfo provides window) {
                MaterialTheme(colorScheme = darkColorScheme(primary = ringColor)) {
                    GainfulFocusRestorationHost { focusRoot ->
                        Box(focusRoot.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                            GainfulPlainTooltip(tooltip) {
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .onFocusChanged { anchorFocused = it.isFocused }
                                        .gainfulClickable(shape = RectangleShape) { anchorClicks++ },
                                )
                            }
                            if (clickTextField) {
                                BasicTextField(
                                    state = rememberTextFieldState(),
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomStart)
                                            .size(80.dp, 44.dp)
                                            .onFocusChanged { fieldFocused = it.isFocused },
                                )
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            var frameTime = 0.milliseconds

            fun assertFeedback(visible: Boolean) {
                // Advance composition, popup transitions and indication animation without wall-clock sleeps.
                repeat(20) {
                    frameTime += 16.milliseconds
                    dispatcher.scheduler.runCurrent()
                    scene.render(frameTime.inWholeNanoseconds).close()
                }
                scene.render(frameTime.inWholeNanoseconds).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        // Midpoint of the left edge of the centered 48px rectangular anchor.
                        assertEquals(
                            if (visible) ringColor.toArgb() else Color.Black.toArgb(),
                            bitmap.getColor(76, 100),
                            "Rendered focus ring",
                        )
                    }
                }
                val tooltipPresent =
                    scene.semanticsOwners.any { owner ->
                        owner.getAllSemanticsNodes(mergingEnabled = false).any { node ->
                            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == tooltip } == true
                        }
                    }
                assertEquals(visible, tooltipPresent, "Tooltip popup")
            }

            assertFeedback(visible = false)
            scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Tab, KeyEventType.KeyUp))
            assertFeedback(visible = true)
            assertTrue(anchorFocused, "Tab should focus the tooltip anchor")

            windowFocused = false
            if (releaseFocus) focusManager.clearFocus(force = true)
            assertFeedback(visible = false)
            assertEquals(!releaseFocus, anchorFocused, "Anchor focus while the window is inactive")

            windowFocused = true
            if (clickWindow || clickTextField) {
                // Reactivate on the field or empty space, never on the anchor.
                val click = Offset(12f, 160f)
                scene.sendPointerEvent(PointerEventType.Press, click, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, click, button = PointerButton.Primary)
            }
            if (clickTextField) {
                assertFeedback(visible = false)
                assertTrue(fieldFocused, "Focus taken by a text field on activation must win")
                return@use
            }
            assertFeedback(visible = true)
            assertTrue(anchorFocused, "Window activation should restore the keyboard-focused anchor")
            assertEquals(0, anchorClicks, "Focus restoration must not activate the anchor")
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            assertEquals(1, anchorClicks, "Enter should activate the restored anchor")
            windowFocused = false
            assertFeedback(visible = false)
        }
        dispatcher.scheduler.runCurrent()
    }
}
