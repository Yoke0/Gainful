package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yoke.gainful.api.rest.Failure
import com.yoke.gainful.ui.LocalSnackbarHostState
import com.yoke.gainful.ui.SnackbarTone
import com.yoke.gainful.ui.failureMessageText
import com.yoke.gainful.ui.showGainfulSnackbar
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_alert
import org.jetbrains.compose.resources.painterResource

/** Narrow phone-like content width used by authentication forms. */
internal val AuthContentMaxWidth = 420.dp

@Composable
internal fun AuthCard(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainer,
                            MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ),
                    shape,
                ).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(16.dp),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

@Composable
internal fun AuthErrorRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Assertive },
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_alert),
            contentDescription = null,
            modifier = Modifier.padding(top = 2.dp).size(14.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun AuthFailureSnackbarEffect(
    failure: Failure?,
    onConsumed: () -> Unit,
) {
    val snackbarHostState = LocalSnackbarHostState.current
    val message = failure?.let { failureMessageText(it) }

    LaunchedEffect(failure) {
        if (failure != null && message != null) {
            snackbarHostState.showGainfulSnackbar(
                message = message,
                tone = SnackbarTone.Error,
            )
            onConsumed()
        }
    }
}

@Composable
internal fun AuthFieldError(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Assertive
                    error(text)
                },
    )
}
