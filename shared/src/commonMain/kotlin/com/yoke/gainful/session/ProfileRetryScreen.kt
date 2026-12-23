package com.yoke.gainful.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.yoke.gainful.data.repository.ProfileSyncState
import com.yoke.gainful.designsystem.components.LoadingDots
import com.yoke.gainful.designsystem.components.PageContentMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.platformNavigationBarsPadding
import com.yoke.gainful.ui.FailureMessage
import gainful.shared.generated.resources.Res
import gainful.shared.generated.resources.profile_loading
import gainful.shared.generated.resources.profile_retry_action
import gainful.shared.generated.resources.profile_retry_description
import gainful.shared.generated.resources.profile_retry_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ProfileRetryScreen(
    profileSync: ProfileSyncState,
    onRetry: suspend () -> Unit,
) {
    val isLargeScreen =
        currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
        )
    val scope = rememberCoroutineScope()
    var retrying by remember { mutableStateOf(false) }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .platformNavigationBarsPadding()
                .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (isLargeScreen) Modifier.widthIn(max = PageContentMaxWidth) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (profileSync is ProfileSyncState.Refreshing) {
                LoadingDots()
                Text(
                    text = stringResource(Res.string.profile_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(Res.string.profile_retry_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(Res.string.profile_retry_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                profileSync.failure?.let { failure ->
                    FailureMessage(failure = failure)
                }
                PrimaryButton(
                    label = stringResource(Res.string.profile_retry_action),
                    modifier = Modifier.fillMaxWidth(),
                    height = 48.dp,
                    enabled = !retrying,
                    onClick = {
                        if (!retrying) {
                            retrying = true
                            scope.launch {
                                try {
                                    onRetry()
                                } finally {
                                    retrying = false
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}
