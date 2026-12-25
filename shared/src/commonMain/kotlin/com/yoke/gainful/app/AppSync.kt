package com.yoke.gainful.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yoke.gainful.sync.SyncCoordinator
import com.yoke.gainful.sync.SyncPromptDialog
import com.yoke.gainful.sync.TransactionSyncService
import org.koin.compose.koinInject

@Composable
internal fun rememberIsForeground(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { isForeground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { isForeground = false }
    return isForeground
}

@Composable
internal fun PeriodicSyncEffect(
    showSplash: Boolean,
    enabled: Boolean,
    isForeground: Boolean,
) {
    val syncCoordinator = koinInject<SyncCoordinator>()
    LaunchedEffect(showSplash, enabled, isForeground, syncCoordinator) {
        when {
            showSplash -> syncCoordinator.pausePeriodicSync()
            !enabled -> syncCoordinator.stopPeriodicSync()
            isForeground -> syncCoordinator.startPeriodicSync()
            else -> syncCoordinator.pausePeriodicSync()
        }
    }
    DisposableEffect(syncCoordinator) {
        // Recreating the UI does not end the account session or cancel a confirmed migration.
        onDispose { syncCoordinator.pausePeriodicSync() }
    }
}

@Composable
internal fun AppSyncPrompt() {
    val service = koinInject<TransactionSyncService>()
    val syncPrompt by service.syncPrompt.collectAsState()
    val prompt = syncPrompt ?: return
    SyncPromptDialog(
        prompt = prompt,
        onConfirmMigration = service::confirmMigration,
        onRetryMigration = service::retryMigration,
        onCancelMigration = service::cancelMigration,
        onConfirmCursorResync = service::confirmCursorResync,
        onRetryCursorResync = service::retryCursorResync,
        onCancelCursorResync = service::cancelCursorResync,
    )
}
