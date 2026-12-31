package com.yoke.gainful.feature.account.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.designsystem.components.GainfulAdaptiveSheet
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.transition.GainfulSharedElementMotion
import com.yoke.gainful.model.AvatarHistoryEntry
import com.yoke.gainful.ui.GainfulModalSnackbarHost
import com.yoke.gainful.ui.ProfileAvatar
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessage
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.avatar_history_current
import gainful.feature.account.generated.resources.avatar_history_empty_body
import gainful.feature.account.generated.resources.avatar_history_empty_title
import gainful.feature.account.generated.resources.avatar_history_load_failed
import gainful.feature.account.generated.resources.avatar_history_retry
import gainful.feature.account.generated.resources.avatar_history_switch
import gainful.feature.account.generated.resources.avatar_history_switched
import gainful.feature.account.generated.resources.avatar_history_title
import gainful.feature.account.generated.resources.avatar_history_versions
import gainful.feature.account.generated.resources.profile_avatar_change
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private data class AvatarHistorySnapshot(
    val isLoading: Boolean,
    val loadFailure: Failure?,
    val currentAvatarUrl: String?,
    val currentEntry: AvatarHistoryEntry?,
    val history: List<AvatarHistoryEntry>,
)

@Composable
fun AvatarHistorySheet(
    viewModel: AvatarHistoryViewModel,
    accountId: String?,
    onChangeAvatar: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    if (!state.isOpen) return

    AvatarHistorySheetHost(
        viewModel = viewModel,
        state = state,
        accountId = accountId,
        onChangeAvatar = onChangeAvatar,
    )
}

@Composable
private fun AvatarHistorySheetHost(
    viewModel: AvatarHistoryViewModel,
    state: AvatarHistoryUiState,
    accountId: String?,
    onChangeAvatar: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AvatarHistoryEvent.Restored -> {
                    snackbarHostState.showGainfulSnackbar(
                        message = getString(Res.string.avatar_history_switched),
                        tone = SnackbarTone.Success,
                    )
                }

                is AvatarHistoryEvent.RestoreFailed -> {
                    snackbarHostState.showGainfulSnackbar(
                        message = failureMessage(event.failure),
                        tone = SnackbarTone.Error,
                    )
                }
            }
        }
    }

    AvatarHistorySheetContent(
        state = state,
        accountId = accountId,
        snackbarHostState = snackbarHostState,
        onDismiss = { viewModel.onIntent(AvatarHistoryIntent.Dismiss) },
        onRetry = { viewModel.onIntent(AvatarHistoryIntent.Retry) },
        onRestore = { fileId -> viewModel.onIntent(AvatarHistoryIntent.Restore(fileId)) },
        onChangeAvatar = onChangeAvatar,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AvatarHistorySheetContent(
    state: AvatarHistoryUiState,
    accountId: String?,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onRestore: (String) -> Unit,
    onChangeAvatar: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val snapshot =
        AvatarHistorySnapshot(
            isLoading = state.isLoading,
            loadFailure = state.loadFailure,
            currentAvatarUrl = state.currentAvatarUrl,
            currentEntry = state.currentEntry,
            history = state.history,
        )
    val title = stringResource(Res.string.avatar_history_title)

    GainfulAdaptiveSheet(
        onDismissRequest = onDismiss,
        dismissEnabled = state.restoringFileId == null,
        contentScrollable = false,
        header = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        feedback = { GainfulModalSnackbarHost(snackbarHostState) },
    ) {
        SharedTransitionLayout(modifier = Modifier.fillMaxWidth()) {
            val sharedTransitionScope = this
            AnimatedContent(
                targetState = snapshot,
                transitionSpec = {
                    fadeIn(
                        animationSpec =
                            tween(
                                durationMillis = GainfulSharedElementMotion.DURATION_MILLIS,
                                easing = FastOutSlowInEasing,
                            ),
                    ) togetherWith
                        fadeOut(
                            animationSpec =
                                tween(
                                    durationMillis = GainfulSharedElementMotion.DURATION_MILLIS,
                                    easing = FastOutSlowInEasing,
                                ),
                        )
                },
                label = "avatarHistoryContent",
            ) { target ->
                when {
                    target.isLoading -> {
                        AvatarHistoryLoading()
                    }

                    target.loadFailure != null -> {
                        AvatarHistoryError(
                            failure = target.loadFailure,
                            onRetry = onRetry,
                        )
                    }

                    else -> {
                        AvatarHistoryLoadedContent(
                            snapshot = target,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = this,
                            scrollState = scrollState,
                            accountId = accountId,
                            restoringFileId = state.restoringFileId,
                            onRestore = onRestore,
                            onChangeAvatar = onChangeAvatar,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarHistoryLoading() {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingDots()
    }
}

@Composable
private fun AvatarHistoryError(
    failure: Failure,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.avatar_history_load_failed),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = failureMessageText(failure),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(
            label = stringResource(Res.string.avatar_history_retry),
            onClick = onRetry,
            modifier = Modifier.widthIn(max = 240.dp),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AvatarHistoryLoadedContent(
    snapshot: AvatarHistorySnapshot,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    scrollState: ScrollState,
    accountId: String?,
    restoringFileId: String?,
    onRestore: (String) -> Unit,
    onChangeAvatar: () -> Unit,
) {
    val allowSharedElements by remember(scrollState) { derivedStateOf { scrollState.value == 0 } }

    LaunchedEffect(snapshot.currentEntry?.fileId) {
        if (scrollState.value > 0) {
            scrollState.animateScrollTo(0)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        AvatarHistoryCurrentCard(
            avatarUrl = snapshot.currentAvatarUrl,
            entry = snapshot.currentEntry,
            accountId = accountId,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
            allowSharedElements = allowSharedElements,
        )
        if (snapshot.history.isEmpty()) {
            AvatarHistoryEmptyState(onChangeAvatar = onChangeAvatar)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.avatar_history_versions),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
                AvatarHistoryGrid(
                    history = snapshot.history,
                    accountId = accountId,
                    restoringFileId = restoringFileId,
                    onRestore = onRestore,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    allowSharedElements = allowSharedElements,
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AvatarHistoryCurrentCard(
    avatarUrl: String?,
    entry: AvatarHistoryEntry?,
    accountId: String?,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    allowSharedElements: Boolean,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = MaterialTheme.shapes.large,
                ).padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            shape = CircleShape,
                        ).padding(3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .avatarHistorySharedElement(
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                key = entry?.fileId,
                                zIndexInOverlay = 2f,
                                enabled = allowSharedElements && entry != null,
                            ).size(58.dp)
                            .clip(CircleShape),
                ) {
                    ProfileAvatar(
                        avatarUrl = avatarUrl,
                        size = 58.dp,
                        accountId = accountId,
                    )
                }
            }
            Text(
                text = stringResource(Res.string.avatar_history_current),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AvatarHistoryEmptyState(onChangeAvatar: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.avatar_history_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(Res.string.avatar_history_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        PrimaryButton(
            label = stringResource(Res.string.profile_avatar_change),
            onClick = onChangeAvatar,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AvatarHistoryGrid(
    history: List<AvatarHistoryEntry>,
    accountId: String?,
    restoringFileId: String?,
    onRestore: (String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    allowSharedElements: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        history.chunked(3).forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowEntries.forEach { entry ->
                    AvatarHistoryTile(
                        entry = entry,
                        accountId = accountId,
                        restoringFileId = restoringFileId,
                        onRestore = onRestore,
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        allowSharedElements = allowSharedElements,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowEntries.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun AvatarHistoryTile(
    entry: AvatarHistoryEntry,
    accountId: String?,
    restoringFileId: String?,
    onRestore: (String) -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    allowSharedElements: Boolean,
    modifier: Modifier = Modifier,
) {
    val isRestoring = restoringFileId == entry.fileId
    val enabled = restoringFileId == null
    val switchLabel = stringResource(Res.string.avatar_history_switch)
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = MaterialTheme.shapes.medium,
                ).gainfulClickable(
                    shape = MaterialTheme.shapes.medium,
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = switchLabel,
                    onClick = { onRestore(entry.fileId) },
                ).padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .avatarHistorySharedElement(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        key = entry.fileId,
                        zIndexInOverlay = 1f,
                        enabled = allowSharedElements,
                    ).size(58.dp)
                    .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            ProfileAvatar(
                avatarUrl = entry.avatarUrl,
                size = 58.dp,
                modifier =
                    Modifier.graphicsLayer {
                        alpha =
                            when {
                                isRestoring -> 0.3f
                                restoringFileId != null -> 0.4f
                                else -> 1f
                            }
                    },
                accountId = accountId,
            )
            if (isRestoring) {
                LoadingDots()
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.avatarHistorySharedElement(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    key: String?,
    zIndexInOverlay: Float,
    enabled: Boolean,
): Modifier {
    if (!enabled || key == null) return this
    val base = this
    return with(sharedTransitionScope) {
        base.sharedElement(
            sharedContentState = rememberSharedContentState(key = "avatar-history-$key"),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = GainfulSharedElementMotion.BoundsTransform,
            zIndexInOverlay = zIndexInOverlay,
        )
    }
}
