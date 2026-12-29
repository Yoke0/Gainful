package com.yoke.gainful.app

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.data.repository.AuthNotice
import com.yoke.gainful.data.repository.AuthNoticeMessage
import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.logout_server_session_notice
import gainful.shared.generated.resources.sync_retry_action
import kotlinx.coroutines.flow.filterNotNull
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun AppNoticeEffects() {
    AuthNoticeEffect()
    SyncErrorEffect()
}

@Composable
private fun AuthNoticeEffect() {
    val authRepository = koinInject<AuthRepository>()
    val snackbarHostState = LocalSnackbarHostState.current
    val serverSessionNotice by rememberUpdatedState(stringResource(Res.string.logout_server_session_notice))

    LaunchedEffect(authRepository) {
        authRepository.notice.filterNotNull().collect { notice ->
            authRepository.consumeNotice(notice.id)
            snackbarHostState.showGainfulSnackbar(
                message = notice.toNoticeMessage(serverSessionNotice),
                tone = SnackbarTone.Info,
            )
        }
    }
}

private fun AuthNotice.toNoticeMessage(
    serverSessionNotice: String,
): String =
    messages.joinToString("\n") { message ->
        when (message) {
            AuthNoticeMessage.SERVER_SESSION_MAY_REMAIN -> serverSessionNotice
        }
    }

private data class SyncErrorEvent(
    val id: Long,
    val failure: Failure?,
)

@Composable
private fun SyncErrorEffect() {
    val syncCoordinator = koinInject<SyncCoordinator>()
    val snackbarHostState = LocalSnackbarHostState.current
    val syncRetryAction = stringResource(Res.string.sync_retry_action)
    var syncErrorEvent by remember { mutableStateOf<SyncErrorEvent?>(null) }
    val syncErrorText = failureMessageText(syncErrorEvent?.failure)

    LaunchedEffect(syncCoordinator) {
        var nextEventId = 0L
        syncCoordinator.syncErrors.collect { failure ->
            nextEventId += 1
            syncErrorEvent = SyncErrorEvent(id = nextEventId, failure = failure)
        }
    }
    LaunchedEffect(syncErrorEvent?.id) {
        if (syncErrorEvent == null) return@LaunchedEffect
        val result =
            snackbarHostState.showGainfulSnackbar(
                message = syncErrorText,
                tone = SnackbarTone.Error,
                actionLabel = syncRetryAction,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
        if (result == SnackbarResult.ActionPerformed) {
            syncCoordinator.retrySync()
        }
    }
}
