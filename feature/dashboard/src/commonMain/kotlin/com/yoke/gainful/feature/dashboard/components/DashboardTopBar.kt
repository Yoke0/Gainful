package com.yoke.gainful.feature.dashboard.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.GainfulTooltipPlacement
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.NavIconButton
import com.yoke.gainful.designsystem.theme.Green
import gainful.core.designsystem.generated.resources.ic_refresh
import gainful.feature.dashboard.generated.resources.Res
import gainful.feature.dashboard.generated.resources.countdown_badge
import gainful.feature.dashboard.generated.resources.dashboard_countdown_tooltip
import gainful.feature.dashboard.generated.resources.dashboard_syncing_tooltip
import gainful.feature.dashboard.generated.resources.dashboard_title
import gainful.feature.dashboard.generated.resources.refresh_data
import gainful.feature.dashboard.generated.resources.refresh_unavailable
import gainful.feature.dashboard.generated.resources.syncing_badge
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun DashboardTopBar(
    countdown: StateFlow<Int>,
    isRefreshing: StateFlow<Boolean>,
    refreshEnabled: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seconds by countdown.collectAsState()
    val refreshing by isRefreshing.collectAsState()

    GainfulTopAppBar(
        title = stringResource(Res.string.dashboard_title),
        modifier = modifier,
        actions = {
            SyncCountdown(seconds = seconds, refreshing = refreshing)
            RefreshButton(
                refreshing = refreshing,
                enabled = refreshEnabled,
                onClick = onRefresh,
            )
        },
    )
}

@Composable
private fun SyncCountdown(
    seconds: Int,
    refreshing: Boolean,
) {
    val tooltipText =
        if (refreshing) {
            stringResource(Res.string.dashboard_syncing_tooltip)
        } else {
            stringResource(Res.string.dashboard_countdown_tooltip, seconds)
        }

    GainfulPlainTooltip(
        text = tooltipText,
        placement = GainfulTooltipPlacement.Below,
    ) {
        Row(
            modifier =
                Modifier
                    .height(24.dp)
                    .padding(horizontal = 2.dp)
                    .clearAndSetSemantics { contentDescription = tooltipText },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (refreshing) MaterialTheme.colorScheme.primary else Green,
                        ),
            )
            Text(
                text =
                    if (refreshing) {
                        stringResource(Res.string.syncing_badge)
                    } else {
                        stringResource(Res.string.countdown_badge, seconds)
                    },
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color =
                    if (refreshing) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
private fun RefreshButton(
    refreshing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rotation =
        if (refreshing) {
            val transition = rememberInfiniteTransition(label = "dashboardRefresh")
            val angle by
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 650),
                            repeatMode = RepeatMode.Restart,
                        ),
                    label = "dashboardRefreshRotation",
                )
            angle
        } else {
            0f
        }

    NavIconButton(
        icon = painterResource(DsRes.drawable.ic_refresh),
        contentDescription = stringResource(Res.string.refresh_data),
        tooltip =
            when {
                refreshing -> stringResource(Res.string.dashboard_syncing_tooltip)
                !enabled -> stringResource(Res.string.refresh_unavailable)
                else -> stringResource(Res.string.refresh_data)
            },
        tooltipPlacement = GainfulTooltipPlacement.Below,
        containerColor =
            if (refreshing) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        contentColor =
            if (refreshing) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        borderColor =
            if (refreshing) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        modifier =
            Modifier.graphicsLayer {
                rotationZ = rotation
                alpha = if (enabled) 1f else 0.5f
            },
        onClick = {
            if (enabled && !refreshing) onClick()
        },
    )
}
