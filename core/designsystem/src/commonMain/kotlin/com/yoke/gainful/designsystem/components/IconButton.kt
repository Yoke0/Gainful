package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_search
import org.jetbrains.compose.resources.painterResource

@Composable
fun NavIconButton(
    icon: Painter,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    tooltip: String? = null,
    tooltipPlacement: GainfulTooltipPlacement = GainfulTooltipPlacement.Above,
    onClick: () -> Unit,
) {
    val resolvedContentDescription = contentDescription ?: tooltip
    val button: @Composable () -> Unit = {
        Box(
            modifier =
                modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .gainfulClickable(shape = CircleShape, onClick = onClick)
                    .background(containerColor)
                    .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = resolvedContentDescription,
                modifier = Modifier.size(16.dp),
                tint = contentColor,
            )
        }
    }

    if (tooltip != null) {
        GainfulPlainTooltip(text = tooltip, placement = tooltipPlacement) {
            button()
        }
    } else {
        button()
    }
}

@Composable
fun SquareIconButton(
    icon: Painter,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .width(44.dp)
                .height(44.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                .gainfulClickable(shape = MaterialTheme.shapes.small, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = iconTint,
        )
    }
}

@Preview
@Composable
private fun IconButtonPreview() {
    GainfulTheme {
        Row {
            NavIconButton(painterResource(Res.drawable.ic_chevron_left)) {}
            NavIconButton(painterResource(Res.drawable.ic_chevron_right)) {}
            SquareIconButton(icon = painterResource(Res.drawable.ic_search)) {}
            SquareIconButton(icon = painterResource(Res.drawable.ic_close)) {}
        }
    }
}
