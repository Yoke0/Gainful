package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.components.WatchlistIcon
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.empty_action
import gainful.feature.watchlist.generated.resources.empty_desc
import gainful.feature.watchlist.generated.resources.empty_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun WatchlistEmptyState(onSearch: () -> Unit) {
    WatchlistEmptyCard(
        icon = {
            WatchlistIcon(isSelected = true, iconSize = 28.dp)
        },
        title = stringResource(Res.string.empty_title),
        description = stringResource(Res.string.empty_desc),
        actionLabel = stringResource(Res.string.empty_action),
        onAction = onSearch,
    )
}

@Composable
private fun WatchlistEmptyCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 24.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier =
                Modifier
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        CircleShape,
                    )
                    .gainfulClickable(shape = CircleShape, onClick = onAction)
                    .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
