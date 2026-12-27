package com.yoke.gainful.app

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Desktop shell background shared by the app-drawn title bar and the navigation shell. */
@Composable
internal fun Modifier.desktopShellBackground(): Modifier {
    val accent = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    return this
        .background(
            Brush.verticalGradient(
                colors =
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
            ),
        )
        .drawBehind {
            drawRect(
                brush =
                    Brush.radialGradient(
                        colors = listOf(accent, Color.Transparent),
                        center = Offset(size.width * 0.08f, 0f),
                        radius = 420.dp.toPx(),
                    ),
            )
        }
}
