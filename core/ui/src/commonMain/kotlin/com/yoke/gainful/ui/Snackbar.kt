package com.yoke.gainful.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.BottomBarHeight
import com.yoke.gainful.designsystem.components.GainfulPlainTooltip
import com.yoke.gainful.designsystem.components.PageBottomPadding
import com.yoke.gainful.designsystem.theme.Green
import gainful.core.designsystem.generated.resources.ic_alert
import gainful.core.designsystem.generated.resources.ic_check_circle
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_info
import gainful.core.ui.generated.resources.Res
import gainful.core.ui.generated.resources.snackbar_dismiss
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

private val SnackbarMaxWidth = 560.dp
private val SnackbarHorizontalMargin = 16.dp
private val SnackbarMinHeight = 56.dp
private val SnackbarImeGap = 12.dp
private val SnackbarWideGap = 24.dp

enum class SnackbarTone {
    Info,
    Success,
    Error,
}

sealed interface SnackbarEvent {
    val duration: SnackbarDuration
    val message: String? get() = null
    val tone: SnackbarTone get() = SnackbarTone.Info

    data class Error(
        override val message: String? = null,
        override val duration: SnackbarDuration = SnackbarDuration.Short,
    ) : SnackbarEvent {
        override val tone: SnackbarTone get() = SnackbarTone.Error
    }

    data class Success(
        override val duration: SnackbarDuration = SnackbarDuration.Short,
    ) : SnackbarEvent {
        override val tone: SnackbarTone get() = SnackbarTone.Success
    }
}

internal data class GainfulSnackbarVisuals(
    override val message: String,
    override val actionLabel: String?,
    override val withDismissAction: Boolean,
    override val duration: SnackbarDuration,
    val tone: SnackbarTone,
) : SnackbarVisuals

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

suspend fun SnackbarHostState.showGainfulSnackbar(
    message: String,
    tone: SnackbarTone = SnackbarTone.Info,
    actionLabel: String? = null,
    withDismissAction: Boolean = false,
    duration: SnackbarDuration =
        if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Indefinite,
): SnackbarResult =
    showSnackbar(
        GainfulSnackbarVisuals(
            message = message,
            actionLabel = actionLabel,
            withDismissAction = withDismissAction,
            duration = duration,
            tone = tone,
        ),
    )

@Composable
fun GainfulSnackbar(snackbarData: SnackbarData) {
    val visuals = snackbarData.visuals
    val tone = (visuals as? GainfulSnackbarVisuals)?.tone ?: SnackbarTone.Info
    val actionLabel = visuals.actionLabel
    val hasDismissAction = visuals.withDismissAction
    val hasTrailingAction = actionLabel != null || hasDismissAction
    val contentColor = MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = snackbarContainerColor(),
        contentColor = contentColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.16f)),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SnackbarMinHeight)
                    .padding(
                        start = 14.dp,
                        end = if (hasTrailingAction) 8.dp else 14.dp,
                        top = 4.dp,
                        bottom = 4.dp,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(toneIcon(tone)),
                contentDescription = null,
                tint = toneColor(tone),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = visuals.message,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                color = contentColor,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (actionLabel != null) {
                SnackbarActionButton(
                    label = actionLabel,
                    onClick = snackbarData::performAction,
                )
            }
            if (hasDismissAction) {
                SnackbarCloseButton(onClick = snackbarData::dismiss)
            }
        }
    }
}

@Composable
private fun snackbarContainerColor(): Color =
    lerp(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.colorScheme.onSurface,
        0.06f,
    )

@Composable
private fun toneColor(tone: SnackbarTone): Color =
    when (tone) {
        SnackbarTone.Info -> MaterialTheme.colorScheme.primary
        SnackbarTone.Success -> Green
        SnackbarTone.Error -> MaterialTheme.colorScheme.error
    }

private fun toneIcon(tone: SnackbarTone) =
    when (tone) {
        SnackbarTone.Info -> DsRes.drawable.ic_info
        SnackbarTone.Success -> DsRes.drawable.ic_check_circle
        SnackbarTone.Error -> DsRes.drawable.ic_alert
    }

@Composable
private fun SnackbarActionButton(
    label: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val feedbackColor =
        when {
            pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            hovered || focused -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            else -> Color.Transparent
        }
    Box(
        modifier =
            Modifier
                .height(48.dp)
                .clip(MaterialTheme.shapes.small)
                .background(feedbackColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
private fun SnackbarCloseButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val feedbackColor =
        when {
            pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            hovered || focused -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            else -> Color.Transparent
        }
    GainfulPlainTooltip(text = stringResource(Res.string.snackbar_dismiss)) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(feedbackColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(DsRes.drawable.ic_close),
                contentDescription = stringResource(Res.string.snackbar_dismiss),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun GainfulSnackbarHost(
    hostState: SnackbarHostState,
    bottomBarVisible: Boolean,
    wideLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val navigationBarsBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val bottomInset =
        snackbarBottomInset(
            bottomBarVisible = bottomBarVisible,
            wideLayout = wideLayout,
            imeBottom = imeBottom,
            navigationBarsBottom = navigationBarsBottom,
        )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                // Landscape Android navigation bars can sit on the sides; keep the old
                // navigationBarsPadding behavior while the bottom inset is computed separately.
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = SnackbarHorizontalMargin)
                .padding(bottom = bottomInset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        SnackbarHost(
            hostState = hostState,
            modifier = Modifier.widthIn(max = SnackbarMaxWidth).fillMaxWidth(),
            snackbar = { GainfulSnackbar(it) },
        )
    }
}

internal fun snackbarBottomInset(
    bottomBarVisible: Boolean,
    wideLayout: Boolean,
    imeBottom: Dp,
    navigationBarsBottom: Dp,
): Dp =
    when {
        imeBottom > 0.dp -> imeBottom + SnackbarImeGap
        bottomBarVisible -> BottomBarHeight + PageBottomPadding + navigationBarsBottom
        wideLayout -> SnackbarWideGap + navigationBarsBottom
        else -> PageBottomPadding + navigationBarsBottom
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
                snackbarHostState.showGainfulSnackbar(
                    message = event.message ?: fallbackMessage,
                    tone = event.tone,
                    duration = event.duration,
                )
            }
        }
    }
}
