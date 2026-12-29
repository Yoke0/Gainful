package com.yoke.gainful.feature.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yoke.gainful.ui.UserAvatar
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.ic_check
import org.jetbrains.compose.resources.painterResource

private data class AvatarPalette(
    val start: Color,
    val end: Color,
    val content: Color,
)

@Composable
internal fun AccountAvatar(
    username: String,
    avatarUrl: String?,
    accountId: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val palettes =
        listOf(
            AvatarPalette(scheme.primary, scheme.primary.copy(alpha = 0.62f), scheme.onPrimary),
            AvatarPalette(scheme.tertiary, scheme.tertiary.copy(alpha = 0.62f), scheme.onTertiary),
            AvatarPalette(scheme.secondary, scheme.secondary.copy(alpha = 0.62f), scheme.onSecondary),
            AvatarPalette(scheme.inversePrimary, scheme.primary, scheme.onPrimary),
            AvatarPalette(scheme.primary.copy(alpha = 0.72f), scheme.secondary, scheme.onPrimary),
        )
    val palette = palettes[username.hashCode().mod(palettes.size)]
    val initial = username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(modifier = modifier.size(58.dp)) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            scheme.primary.copy(alpha = 0.1f)
                        } else {
                            scheme.surfaceContainer
                        },
                    ).border(
                        1.dp,
                        if (selected) scheme.primary else scheme.outlineVariant,
                        CircleShape,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            UserAvatar(
                avatarUrl = avatarUrl,
                accountId = accountId,
                size = 52.dp,
                fallback = {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Brush.radialGradient(listOf(palette.start, palette.end))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.content,
                        )
                    }
                },
            )
        }
        if (selected) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.primary)
                        .border(2.dp, scheme.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_check),
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                    tint = scheme.onPrimary,
                )
            }
        }
    }
}
