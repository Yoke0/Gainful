package com.yoke.gainful.feature.watchlist.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Gold
import com.yoke.gainful.designsystem.theme.Surface
import com.yoke.gainful.designsystem.theme.TextSecondary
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
                .padding(top = 14.dp, bottom = 10.dp),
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = Gold,
        )
        Text(
            text = stringResource(Res.string.watchlist_count_label),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
        )
    }
}

@Composable
private fun EditChip(
    editMode: Boolean,
    onClick: () -> Unit,
) {
    ToolbarChip(
        background = if (editMode) Gold else Surface,
        borderColor = if (editMode) Gold else Border,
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
            tint = if (editMode) Background else TextSecondary,
        )
        Text(
            text =
                if (editMode) {
                    stringResource(Res.string.done)
                } else {
                    stringResource(Res.string.edit)
                },
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (editMode) Background else TextSecondary,
        )
    }
}

@Composable
private fun ToolbarChip(
    modifier: Modifier = Modifier,
    background: Color = Surface,
    borderColor: Color = Border,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val base =
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(50))

    Row(
        modifier =
            (if (onClick != null) base.clickable(onClick = onClick) else base)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}
