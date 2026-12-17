package com.yoke.gainful.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

val BottomBarHeight = 80.dp
val PageBottomPadding = 16.dp

/** True while the navigation host shows the floating bottom bar. */
val LocalBottomBarVisible = compositionLocalOf { false }

/** The pill is placed at logical Start, but graphics-layer translation uses physical coordinates. */
internal fun bottomBarPillTranslation(
    progress: Float,
    tabWidth: Float,
    layoutDirection: LayoutDirection,
): Float = progress * tabWidth * if (layoutDirection == LayoutDirection.Rtl) -1f else 1f

@Composable
fun Modifier.pageBottomPadding(
    bottomBarVisible: Boolean = LocalBottomBarVisible.current,
    tail: Dp = PageBottomPadding,
): Modifier =
    this
        .padding(bottom = tail + if (bottomBarVisible) BottomBarHeight else 0.dp)
        .platformNavigationBarsPadding()

@Composable
fun BottomBar(
    itemCount: Int,
    selectedIndex: Int,
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val enterTransition: EnterTransition =
        fadeIn(animationSpec = tween(150)) +
            slideInVertically(animationSpec = NavMotion.MoveOffset, initialOffsetY = { it })

    val exitTransition: ExitTransition =
        slideOutVertically(animationSpec = NavMotion.MoveOffset, targetOffsetY = { it }) +
            fadeOut(animationSpec = tween(150))

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier,
    ) {
        // Animating the tab index (not an absolute offset) keeps the pill correct on the very first
        // frame — the old implementation measured the row first and slid in from the left.
        val pillProgress by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = NavMotion.Move,
            label = "bottomBarPill",
        )

        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(BottomBarHeight)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                        MaterialTheme.shapes.extraLarge,
                    )
                    .padding(8.dp),
        ) {
            val tabWidth = maxWidth / itemCount.coerceAtLeast(1)
            val layoutDirection = LocalLayoutDirection.current

            Box(
                modifier =
                    Modifier
                        .width(tabWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = bottomBarPillTranslation(pillProgress, size.width, layoutDirection)
                        }
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                            MaterialTheme.shapes.large,
                        ),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

@Composable
fun BottomBarItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val iconScale by animateFloatAsState(
        targetValue = if (pressed) NavMotion.PRESS_SCALE else 1f,
        animationSpec = NavMotion.Press,
        label = "bottomBarPress",
    )

    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier =
                Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        ) {
            icon()
        }
        label()
    }
}
