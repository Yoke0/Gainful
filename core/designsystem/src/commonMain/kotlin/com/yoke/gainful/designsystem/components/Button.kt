package com.yoke.gainful.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.theme.GainfulTheme
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_chevron_left
import gainful.core.designsystem.generated.resources.ic_chevron_right
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_coin_dollar
import gainful.core.designsystem.generated.resources.ic_search
import gainful.core.designsystem.generated.resources.ic_trending_down
import gainful.core.designsystem.generated.resources.ic_trending_up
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
fun PrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    enabled: Boolean = true,
    height: Dp = 40.dp,
    shape: Shape = CircleShape,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .height(height)
                .clip(shape)
                .background(color.copy(alpha = if (enabled) 1f else 0.4f))
                .gainfulClickable(
                    shape = shape,
                    enabled = enabled && !loading,
                    stateLayerColor = contentColor,
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = contentColor.copy(alpha = if (enabled) 1f else 0.6f),
                    strokeWidth = 2.dp,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor.copy(alpha = if (enabled) 1f else 0.6f),
            )
        }
    }
}

@Composable
fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    shape: Shape = CircleShape,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .height(height)
                .clip(shape)
                .background(
                    MaterialTheme.colorScheme.surfaceContainer.copy(
                        alpha = if (enabled) 1f else 0.5f,
                    ),
                )
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (enabled) 1f else 0.5f,
                    ),
                    shape,
                )
                .gainfulClickable(shape = shape, enabled = enabled, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color =
                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (enabled) 1f else 0.5f,
                ),
        )
    }
}

/** Text-only action with the shared button label, touch target, and interaction feedback. */
@Composable
fun GainfulTextButton(
    label: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    height: Dp = 40.dp,
    shape: Shape = CircleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = height)
                .gainfulClickable(
                    shape = shape,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = textStyle,
            color = color.copy(alpha = if (enabled) 1f else 0.38f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SelectChip(
    label: String,
    icon: Painter,
    iconTint: Color,
    isSelected: Boolean,
    activeColor: Color,
    activeBackground: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bgColor = if (isSelected) activeBackground else MaterialTheme.colorScheme.surfaceContainer
    val borderColor = if (isSelected) activeColor else MaterialTheme.colorScheme.outlineVariant
    val textColor = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            modifier
                .clip(CircleShape)
                .border(1.dp, borderColor, CircleShape)
                .background(bgColor)
                .gainfulClickable(shape = CircleShape, onClick = onClick)
                .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (isSelected) activeColor else iconTint,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
        )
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
private fun ButtonPreview() {
    var selectedType by remember { mutableStateOf(0) }

    GainfulTheme {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "NavIconButton",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NavIconButton(painterResource(Res.drawable.ic_chevron_left)) {}
                NavIconButton(painterResource(Res.drawable.ic_chevron_right)) {}
            }

            Text(
                text = "PrimaryButton / SecondaryButton",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(label = "Confirm", modifier = Modifier.weight(1f), onClick = {})
                SecondaryButton(label = "Cancel", modifier = Modifier.weight(1f), onClick = {})
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    label = "Danger",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    onClick = {},
                )
                PrimaryButton(label = "Disabled", modifier = Modifier.weight(1f), enabled = false, onClick = {})
            }

            Text(
                text = "SelectChip",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectChip(
                    label = "Buy",
                    icon = painterResource(Res.drawable.ic_trending_up),
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    isSelected = selectedType == 0,
                    activeColor = MaterialTheme.colorScheme.primary,
                    activeBackground = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = 0 },
                )
                SelectChip(
                    label = "Sell",
                    icon = painterResource(Res.drawable.ic_trending_down),
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    isSelected = selectedType == 1,
                    activeColor = MaterialTheme.colorScheme.error,
                    activeBackground = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = 1 },
                )
                SelectChip(
                    label = "Dividend",
                    icon = painterResource(Res.drawable.ic_coin_dollar),
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    isSelected = selectedType == 2,
                    activeColor = MaterialTheme.colorScheme.primary,
                    activeBackground = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedType = 2 },
                )
            }

            Text(
                text = "SquareIconButton",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SquareIconButton(icon = painterResource(Res.drawable.ic_search)) {}
                SquareIconButton(icon = painterResource(Res.drawable.ic_close)) {}
            }
        }
    }
}
