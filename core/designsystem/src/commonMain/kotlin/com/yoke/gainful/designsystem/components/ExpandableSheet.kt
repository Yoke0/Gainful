package com.yoke.gainful.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yoke.gainful.designsystem.theme.GainfulSheetShape
import gainful.core.designsystem.generated.resources.Res
import gainful.core.designsystem.generated.resources.sheet_close
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * A workspace sheet that grows from a content-sized half sheet into a full-height workspace.
 *
 * On compact widths this is an expandable bottom sheet; on expanded widths it becomes a large
 * centered dialog with the same header, progress and content. The host is fixed while the sheet is
 * open. Both the entry sheet and the expanded workspace use [OverlayMaxWidth]. Secondary sheets
 * should be rendered through [overlay] inside this dialog instead of opening nested dialogs, which
 * is unreliable on iOS.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GainfulExpandableSheet(
    expanded: Boolean,
    dismissRequested: Boolean,
    onCloseRequest: () -> Unit,
    onDismissed: () -> Unit,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    progress: (@Composable () -> Unit)? = null,
    onCollapseRequest: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable SharedTransitionScope.(expanded: Boolean, animatedVisibilityScope: AnimatedVisibilityScope) -> Unit,
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val centered = remember { sheetHostFor(windowSizeClass) == SheetHost.CenteredDialog }
    if (centered) {
        ExpandableCenteredSheet(
            expanded = expanded,
            dismissRequested = dismissRequested,
            onCloseRequest = onCloseRequest,
            onDismissed = onDismissed,
            header = header,
            modifier = modifier,
            progress = progress,
            overlay = overlay,
            content = content,
        )
    } else {
        ExpandableBottomSheet(
            expanded = expanded,
            dismissRequested = dismissRequested,
            onCloseRequest = onCloseRequest,
            onDismissed = onDismissed,
            header = header,
            modifier = modifier,
            progress = progress,
            onCollapseRequest = onCollapseRequest,
            overlay = overlay,
            content = content,
        )
    }
}

/**
 * A bottom sheet that grows from a content-sized half sheet into a full-height workspace.
 *
 * The collapsed panel is measured from its content (capped at 82% of the window); the expanded
 * panel reaches the status bar. Header, progress and panel chrome are shared by both states, so
 * only the body crossfades and resizes. Secondary sheets should be rendered through [overlay]
 * inside this dialog instead of opening nested dialogs, which is unreliable on iOS.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ExpandableBottomSheet(
    expanded: Boolean,
    dismissRequested: Boolean,
    onCloseRequest: () -> Unit,
    onDismissed: () -> Unit,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    progress: (@Composable () -> Unit)? = null,
    onCollapseRequest: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable SharedTransitionScope.(expanded: Boolean, animatedVisibilityScope: AnimatedVisibilityScope) -> Unit,
) {
    var panelHeightPx by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val motion = remember(scope) { BottomSheetMotion(scope) }
    val sheetBrush = sheetPanelBrush()
    val currentOnClose by rememberUpdatedState(onCloseRequest)
    val currentOnDismissed by rememberUpdatedState(onDismissed)
    val requestClose: () -> Unit = { currentOnClose() }

    LaunchedEffect(panelHeightPx) {
        if (panelHeightPx > 0) motion.enter()
    }
    LaunchedEffect(dismissRequested) {
        if (dismissRequested) motion.dismiss { currentOnDismissed() }
    }

    PlatformSheetDialog(onDismissRequest = requestClose) {
        val density = LocalDensity.current
        val composeImeInset = with(density) { WindowInsets.ime.getBottom(this).toDp() }
        val imeInset = maxOf(LocalSheetImeInset.current, composeImeInset)
        BoxWithConstraints(
            modifier =
                modifier
                    .fillMaxSize()
                    .padding(bottom = imeInset),
        ) {
            // Only a full-width panel reaches the window edges; a centered panel must not inherit
            // window horizontal insets or its left and right content margins become asymmetric.
            val panelFillsWidth = maxWidth <= OverlayMaxWidth
            val topInsetPx = WindowInsets.safeDrawing.getTop(density)

            val dragModifier =
                Modifier.pointerInput(panelHeightPx, expanded) {
                    if (panelHeightPx <= 0) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { motion.startDrag() },
                        onVerticalDrag = { change, dragAmount ->
                            if (motion.dragBy(dragAmount / panelHeightPx)) change.consume()
                        },
                        onDragEnd = {
                            motion.finishExpandableSheetDrag(
                                expanded = expanded,
                                onCollapseRequest = onCollapseRequest,
                                onCloseRequest = requestClose,
                            )
                        },
                        onDragCancel = motion::cancelDrag,
                    )
                }

            val scrimAlpha by animateFloatAsState(
                targetValue = if (expanded) 0.72f else 0.46f,
                label = "sheetScrim",
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        // Keep the animated alpha in the draw phase.
                        .graphicsLayer { alpha = scrimAlpha }
                        .background(MaterialTheme.colorScheme.scrim)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = requestClose,
                        ),
            )

            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = OverlayMaxWidth)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = if (motion.entered) 1f else 0f }
                        .onSizeChanged { panelHeightPx = it.height }
                        .offset { IntOffset(0, (motion.offsetFraction * panelHeightPx).roundToInt()) }
                        .clip(GainfulSheetShape)
                        .background(sheetBrush)
                        // Keep taps on the panel from reaching the scrim below it.
                        .pointerInput(Unit) { detectTapGestures { } }
                        .then(
                            if (panelFillsWidth) {
                                Modifier.windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                                )
                            } else {
                                Modifier
                            },
                        ),
            ) {
                Column {
                    SheetGrabHandle(modifier = dragModifier)
                    SheetHeader(
                        header = header,
                        showCloseButton = true,
                        onDismiss = requestClose,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    if (progress != null) {
                        Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                            progress()
                        }
                    }
                }

                ExpandableSheetContent(
                    expanded = expanded,
                    contentModifier = { isExpanded ->
                        Modifier.sheetContentHeight(expanded = isExpanded, topInsetPx = topInsetPx)
                    },
                    content = content,
                )
            }

            overlay()
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ExpandableCenteredSheet(
    expanded: Boolean,
    dismissRequested: Boolean,
    onCloseRequest: () -> Unit,
    onDismissed: () -> Unit,
    header: @Composable () -> Unit,
    modifier: Modifier,
    progress: (@Composable () -> Unit)?,
    overlay: @Composable BoxScope.() -> Unit,
    content: @Composable SharedTransitionScope.(expanded: Boolean, animatedVisibilityScope: AnimatedVisibilityScope) -> Unit,
) {
    val currentOnClose by rememberUpdatedState(onCloseRequest)
    val currentOnDismissed by rememberUpdatedState(onDismissed)
    val dismissGuard = remember { SheetDismissGuard() }
    val requestClose: () -> Unit = { currentOnClose() }

    LaunchedEffect(dismissRequested) {
        if (dismissRequested) dismissGuard.requestDismiss(true) { currentOnDismissed() }
    }

    PlatformSheetDialog(onDismissRequest = requestClose) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClickLabel = stringResource(Res.string.sheet_close),
                            onClick = requestClose,
                        ),
            )

            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val panelMaxHeight = maxHeight * 0.84f
                val cardShape = MaterialTheme.shapes.extraLarge

                Column(
                    modifier =
                        Modifier
                            .widthIn(max = OverlayMaxWidth)
                            .fillMaxWidth()
                            .heightIn(max = panelMaxHeight)
                            .clip(cardShape)
                            .background(sheetPanelBrush())
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                            // Keep taps on the card from reaching the scrim below it.
                            .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    SheetHeader(
                        header = header,
                        showCloseButton = true,
                        onDismiss = requestClose,
                        modifier =
                            Modifier.padding(
                                start = 24.dp,
                                end = 24.dp,
                                top = 22.dp,
                            ),
                    )
                    if (progress != null) {
                        Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                            progress()
                        }
                    }
                    ExpandableSheetContent(
                        expanded = expanded,
                        contentModifier = { Modifier },
                        content = content,
                    )
                }
            }

            overlay()
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ExpandableSheetContent(
    expanded: Boolean,
    contentModifier: (Boolean) -> Modifier,
    content: @Composable SharedTransitionScope.(expanded: Boolean, animatedVisibilityScope: AnimatedVisibilityScope) -> Unit,
) {
    SharedTransitionLayout {
        val sharedScope = this
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically { it / 24 }) togetherWith
                    fadeOut(tween(140)) using
                    SizeTransform(clip = false) { _, _ ->
                        tween(320, easing = FastOutSlowInEasing)
                    }
            },
            label = "expandableSheetContent",
        ) { isExpanded ->
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(contentModifier(isExpanded)),
            ) {
                with(sharedScope) {
                    content(isExpanded, this@AnimatedContent)
                }
            }
        }
    }
}

/**
 * Caps the sheet body to the space the panel actually offers.
 *
 * The parent Column already subtracts the chrome (grab handle, header, progress) from the
 * incoming height, so the cap is computed during layout instead of feeding a measured chrome
 * height back into composition. Expanded content stops below the status bar; the collapsed
 * sheet keeps its 82% window cap.
 */
private fun Modifier.sheetContentHeight(
    expanded: Boolean,
    topInsetPx: Int,
): Modifier =
    layout { measurable, constraints ->
        val maxHeight =
            if (expanded) {
                (constraints.maxHeight - topInsetPx).coerceAtLeast(0)
            } else {
                (constraints.maxHeight * 0.82f).roundToInt().coerceAtLeast(0)
            }
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxHeight))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/** A drag requests a state change; only an accepted dismissal may start the exit animation. */
internal fun BottomSheetMotion.finishExpandableSheetDrag(
    expanded: Boolean,
    onCollapseRequest: () -> Unit,
    onCloseRequest: () -> Unit,
) {
    val requestCollapse = expanded && offsetFraction > 0.2f
    val requestClose = !expanded && offsetFraction > 0.3f
    cancelDrag()
    when {
        requestCollapse -> onCollapseRequest()
        requestClose -> onCloseRequest()
    }
}
