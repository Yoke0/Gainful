package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import gainful.core.designsystem.generated.resources.ic_check
import gainful.core.designsystem.generated.resources.ic_edit_pen
import gainful.feature.watchlist.generated.resources.Res
import gainful.feature.watchlist.generated.resources.done
import gainful.feature.watchlist.generated.resources.edit
import gainful.feature.watchlist.generated.resources.watchlist_count_label
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import gainful.core.designsystem.generated.resources.Res as DsRes

@Composable
internal fun WatchlistToolbar(
    count: Int,
    editMode: Boolean,
    onToggleEdit: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CountChip(count = count)

        EditChip(
            editMode = editMode,
            onClick = onToggleEdit,
        )
    }
}

@Composable
private fun CountChip(count: Int) {
    ToolbarChip {
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(Res.string.watchlist_count_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EditChip(
    editMode: Boolean,
    onClick: () -> Unit,
) {
    ToolbarChip(
        background = if (editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        borderColor = if (editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        onClick = onClick,
    ) {
        Icon(
            painter =
                painterResource(
                    if (editMode) {
                        DsRes.drawable.ic_check
                    } else {
                        DsRes.drawable.ic_edit_pen
                    },
                ),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint =
                if (editMode) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Text(
            text =
                if (editMode) {
                    stringResource(Res.string.done)
                } else {
                    stringResource(Res.string.edit)
                },
            style = MaterialTheme.typography.labelLarge,
            color =
                if (editMode) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
private fun ToolbarChip(
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val base =
        modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)

    Row(
        modifier =
            (if (onClick != null) base.gainfulClickable(shape = CircleShape, onClick = onClick) else base)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
