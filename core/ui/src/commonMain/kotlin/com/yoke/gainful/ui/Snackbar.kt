package com.yoke.gainful.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import com.yoke.gainful.designsystem.theme.Card
import com.yoke.gainful.designsystem.theme.GainRed
import com.yoke.gainful.designsystem.theme.TextPrimary
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

sealed interface SnackbarEvent {
    val duration: SnackbarDuration
    val message: String? get() = null

    data class Error(
        override val message: String? = null,
        override val duration: SnackbarDuration = SnackbarDuration.Short,
    ) : SnackbarEvent

    data class Success(
        override val duration: SnackbarDuration = SnackbarDuration.Short,
    ) : SnackbarEvent
}

class EventChannel<T> {
    private val channel = Channel<T>(Channel.BUFFERED)
    val events = channel.receiveAsFlow()

    suspend fun send(event: T) {
        channel.send(event)
    }
}

val LocalSnackbarHostState =
    compositionLocalOf<SnackbarHostState> {
        error("No SnackbarHostState provided. Wrap content with CompositionLocalProvider.")
    }

@Composable
fun GainfulSnackbar(snackbarData: SnackbarData) {
    // Keep the Material3 layout/shape untouched (it already adds its own margins); only
    // override the colors so the snackbar matches the dark theme.
    Snackbar(
        snackbarData = snackbarData,
        containerColor = Card,
        contentColor = TextPrimary,
        actionColor = GainRed,
    )
}

@Composable
fun ObserveSnackbarEvents(
    events: Flow<SnackbarEvent>,
    snackbarHostState: SnackbarHostState,
    fallbackMessage: String,
) {
    LaunchedEffect(Unit) {
        events.collect { event ->
            if (snackbarHostState.currentSnackbarData == null) {
                snackbarHostState.showSnackbar(
                    message = event.message ?: fallbackMessage,
                    duration = event.duration,
                )
            }
        }
    }
}
