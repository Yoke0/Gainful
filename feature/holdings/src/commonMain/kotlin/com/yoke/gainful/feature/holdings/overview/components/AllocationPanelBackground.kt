package com.yoke.gainful.feature.holdings.overview.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.yoke.gainful.designsystem.theme.Background
import com.yoke.gainful.designsystem.theme.Border
import com.yoke.gainful.designsystem.theme.Card

@Composable
internal fun rememberAllocationProgress(open: Boolean): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec =
                tween(
                    durationMillis = ALLOCATION_MORPH_DURATION,
                    easing = AllocationMorphEasing,
                ),
        )
    }
    return progress.value
}

/**
 * The card/full-screen surface. At 0 it is the card (14dp, Card, 1dp border); at 1 it is the
 * full-screen background (0dp, Background, no border).
 */
@Composable
internal fun AllocationPanelSurface(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(lerp(14.dp, 0.dp, progress))
    val borderWidth = lerp(1.dp, 0.dp, progress)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clip(shape)
                .background(lerp(Card, Background, progress))
                .then(
                    if (borderWidth > 0.01.dp) {
                        Modifier.border(
                            width = borderWidth,
                            color = Border.copy(alpha = 1f - progress),
                            shape = shape,
                        )
                    } else {
                        Modifier
                    },
                ),
    )
}
