package com.yoke.gainful.designsystem.components

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ENTER_DURATION_MS = 320
private const val EXIT_DURATION_MS = 300
private const val DISMISS_DRAG_FRACTION = 0.3f

/** One motion owner prevents entry, drag rebound and dismissal from racing over panel position. */
internal class SheetMotion(private val scope: CoroutineScope) {
    var offsetFraction by mutableFloatStateOf(1f)
        private set
    var entered by mutableStateOf(false)
        private set
    private var closing = false
    var isDragging by mutableStateOf(false)
        private set
    private var animation: Job? = null

    val isClosing: Boolean get() = closing

    fun enter() {
        if (entered || closing) return
        entered = true
        animation =
            scope.launch {
                animate(
                    initialValue = offsetFraction,
                    targetValue = 0f,
                    animationSpec = tween(ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                ) { value, _ -> offsetFraction = value }
            }
    }

    fun dismiss(onDismiss: () -> Unit) {
        if (closing) return
        closing = true
        isDragging = false
        animation?.cancel()
        animation =
            scope.launch {
                animate(
                    initialValue = offsetFraction,
                    targetValue = 1f,
                    animationSpec = tween(EXIT_DURATION_MS, easing = FastOutLinearInEasing),
                ) { value, _ -> offsetFraction = value }
                onDismiss()
            }
    }

    fun startDrag() {
        if (!entered || closing) return
        animation?.cancel()
        isDragging = true
    }

    fun dragBy(deltaFraction: Float): Boolean {
        if (!isDragging) return false
        offsetFraction = (offsetFraction + deltaFraction).coerceIn(0f, 1f)
        return true
    }

    fun endDrag(
        onCloseRequest: (() -> Unit)? = null,
        onDismiss: () -> Unit,
    ) {
        if (!isDragging) return
        if (offsetFraction > DISMISS_DRAG_FRACTION) {
            if (onCloseRequest != null) {
                cancelDrag()
                onCloseRequest()
            } else {
                dismiss(onDismiss)
            }
        } else {
            cancelDrag()
        }
    }

    fun cancelDrag() {
        if (!isDragging) return
        isDragging = false
        animation?.cancel()
        animation =
            scope.launch {
                animate(
                    initialValue = offsetFraction,
                    targetValue = 0f,
                    animationSpec =
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                ) { value, _ -> offsetFraction = value }
            }
    }
}
