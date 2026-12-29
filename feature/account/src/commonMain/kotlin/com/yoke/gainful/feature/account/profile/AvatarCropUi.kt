package com.yoke.gainful.feature.account.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yoke.gainful.designsystem.components.GainfulTopAppBar
import com.yoke.gainful.designsystem.components.OverlayMaxWidth
import com.yoke.gainful.designsystem.components.PrimaryButton
import com.yoke.gainful.designsystem.components.SecondaryButton
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursor
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorEffect
import com.yoke.gainful.designsystem.interaction.GainfulPointerCursorHost
import com.yoke.gainful.designsystem.interaction.gainfulClickable
import com.yoke.gainful.designsystem.interaction.gainfulPointerCursor
import com.yoke.gainful.designsystem.platform.platformNavigationBarsPadding
import com.yoke.gainful.feature.account.components.AccountDivider
import com.yoke.gainful.file.ImageCrop
import com.yoke.gainful.file.decodeImageBitmap
import gainful.core.designsystem.generated.resources.ic_close
import gainful.core.designsystem.generated.resources.ic_minus
import gainful.core.designsystem.generated.resources.ic_plus
import gainful.feature.account.generated.resources.Res
import gainful.feature.account.generated.resources.avatar_crop_close
import gainful.feature.account.generated.resources.avatar_crop_confirm
import gainful.feature.account.generated.resources.avatar_crop_reset
import gainful.feature.account.generated.resources.avatar_crop_retake
import gainful.feature.account.generated.resources.avatar_crop_title
import gainful.feature.account.generated.resources.avatar_crop_uploading
import gainful.feature.account.generated.resources.avatar_crop_zoom
import gainful.feature.account.generated.resources.avatar_crop_zoom_in
import gainful.feature.account.generated.resources.avatar_crop_zoom_out
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import gainful.core.designsystem.generated.resources.Res as DsRes

private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 3f
private const val ZOOM_STEP = 0.25f

@Composable
internal fun AvatarCropHost(
    isWide: Boolean,
    sourceBytes: ByteArray,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    isUploading: Boolean,
    error: AvatarError?,
    imageSource: AvatarImageSource?,
    onDismiss: () -> Unit,
    onRetake: () -> Unit,
    onZoom: (Float) -> Unit,
    onOffset: (Float, Float) -> Unit,
    onReset: () -> Unit,
    onConfirm: (ImageCrop) -> Unit,
    onImageLoadFailed: () -> Unit,
) {
    val decoded by
        produceState<DecodedAvatar?>(initialValue = null, sourceBytes) {
            value =
                withContext(Dispatchers.Default) {
                    try {
                        DecodedAvatar(bitmap = decodeImageBitmap(sourceBytes))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        DecodedAvatar(bitmap = null, failed = true)
                    }
                }
        }

    LaunchedEffect(decoded?.failed) {
        if (decoded?.failed == true) {
            onImageLoadFailed()
        }
    }

    val dismiss = {
        if (!isUploading) {
            onDismiss()
        }
    }

    if (isWide) {
        Dialog(
            onDismissRequest = dismiss,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = !isUploading,
                    dismissOnClickOutside = !isUploading,
                ),
        ) {
            GainfulPointerCursorHost(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val cardWidth = minOf(maxWidth, OverlayMaxWidth)
                    val cardHeight = minOf(maxHeight, 780.dp)
                    Box(
                        modifier =
                            Modifier
                                .size(cardWidth, cardHeight)
                                .shadow(
                                    elevation = 24.dp,
                                    shape = MaterialTheme.shapes.extraLarge,
                                    clip = false,
                                )
                                .clip(MaterialTheme.shapes.extraLarge)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    MaterialTheme.shapes.extraLarge,
                                ),
                    ) {
                        AvatarCropContent(
                            isWide = true,
                            image = decoded?.bitmap,
                            imageFailed = decoded?.failed == true,
                            zoom = zoom,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            isUploading = isUploading,
                            error = error,
                            imageSource = imageSource,
                            onDismiss = dismiss,
                            onRetake = onRetake,
                            onZoom = onZoom,
                            onOffset = onOffset,
                            onReset = onReset,
                            onConfirm = onConfirm,
                        )
                    }
                }
            }
        }
    } else {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
        ) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
            )
            AvatarCropContent(
                isWide = false,
                image = decoded?.bitmap,
                imageFailed = decoded?.failed == true,
                zoom = zoom,
                offsetX = offsetX,
                offsetY = offsetY,
                isUploading = isUploading,
                error = error,
                imageSource = imageSource,
                onDismiss = dismiss,
                onRetake = onRetake,
                onZoom = onZoom,
                onOffset = onOffset,
                onReset = onReset,
                onConfirm = onConfirm,
            )
        }
    }
}

@Composable
private fun AvatarCropContent(
    isWide: Boolean,
    image: ImageBitmap?,
    imageFailed: Boolean,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    isUploading: Boolean,
    error: AvatarError?,
    imageSource: AvatarImageSource?,
    onDismiss: () -> Unit,
    onRetake: () -> Unit,
    onZoom: (Float) -> Unit,
    onOffset: (Float, Float) -> Unit,
    onReset: () -> Unit,
    onConfirm: (ImageCrop) -> Unit,
) {
    var viewportPx by remember { mutableStateOf(0) }
    val horizontalPadding = if (isWide) 24.dp else 16.dp
    val topPadding = if (isWide) 32.dp else 20.dp
    val canvasShape =
        if (isWide) {
            MaterialTheme.shapes.extraLarge
        } else {
            MaterialTheme.shapes.large
        }
    val canvasModifier =
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(canvasShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, canvasShape)
    Column(modifier = Modifier.fillMaxSize()) {
        CropHeader(
            isWide = isWide,
            isUploading = isUploading,
            onDismiss = onDismiss,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = horizontalPadding, end = horizontalPadding, top = topPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val maxCanvas = if (isWide) 512.dp else 300.dp
                val canvasSize = minOf(maxWidth, maxCanvas)
                Column(
                    modifier = Modifier.width(canvasSize),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (image != null) {
                        CropCanvas(
                            image = image,
                            zoom = zoom,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            modifier = canvasModifier,
                            onViewportSize = { viewportPx = it },
                            onZoom = onZoom,
                            onOffsetChange = onOffset,
                        )
                    } else {
                        Box(
                            modifier = canvasModifier,
                            contentAlignment = Alignment.Center,
                        ) {
                            if (imageFailed) {
                                Text(
                                    text = avatarErrorText(AvatarError.ImageLoad),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    CropControls(
                        zoom = zoom,
                        offsetX = offsetX,
                        offsetY = offsetY,
                        enabled = !isUploading,
                        onZoom = onZoom,
                        onReset = onReset,
                    )
                }
            }
            if (error != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = avatarErrorText(error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        CropFooter(
            isWide = isWide,
            isUploading = isUploading,
            canConfirm = image != null && viewportPx > 0 && !imageFailed,
            showRetake = imageSource == AvatarImageSource.Camera,
            onRetake = onRetake,
            onConfirm = {
                if (image != null && viewportPx > 0) {
                    onConfirm(
                        cropGeometry(
                            viewportPx = viewportPx.toFloat(),
                            imageWidth = image.width,
                            imageHeight = image.height,
                            zoom = zoom,
                            offsetX = offsetX,
                            offsetY = offsetY,
                        ).crop,
                    )
                }
            },
        )
    }
}

@Composable
private fun CropHeader(
    isWide: Boolean,
    isUploading: Boolean,
    onDismiss: () -> Unit,
) {
    if (isWide) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProfileIconButton(
                    icon = DsRes.drawable.ic_close,
                    contentDescription = stringResource(Res.string.avatar_crop_close),
                    onClick = { if (!isUploading) onDismiss() },
                    enabled = !isUploading,
                )
                Text(
                    text = stringResource(Res.string.avatar_crop_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            AccountDivider()
        }
    } else {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            GainfulTopAppBar(
                title = stringResource(Res.string.avatar_crop_title),
                navigationIcon = {
                    ProfileBackButton(
                        onClick = { if (!isUploading) onDismiss() },
                        enabled = !isUploading,
                    )
                },
            )
        }
    }
}

@Composable
private fun CropCanvas(
    image: ImageBitmap,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    modifier: Modifier = Modifier,
    onViewportSize: (Int) -> Unit,
    onZoom: (Float) -> Unit,
    onOffsetChange: (Float, Float) -> Unit,
) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)
    val ring = MaterialTheme.colorScheme.primary
    val currentZoom = rememberUpdatedState(zoom)
    val currentOffsetX = rememberUpdatedState(offsetX)
    val currentOffsetY = rememberUpdatedState(offsetY)
    val currentOnZoom = rememberUpdatedState(onZoom)
    val currentOnOffsetChange = rememberUpdatedState(onOffsetChange)
    val currentOnViewportSize = rememberUpdatedState(onViewportSize)
    var viewportPx by remember { mutableStateOf(0) }

    Canvas(
        modifier =
            modifier
                .clipToBounds()
                .onSizeChanged {
                    viewportPx = it.width
                    currentOnViewportSize.value(it.width)
                }.pointerInput(image, viewportPx) {
                    awaitEachGesture {
                        var pastTouchSlop = false
                        var zoomAccumulator = 1f
                        var panAccumulator = Offset.Zero
                        val touchSlop = viewConfiguration.touchSlop
                        awaitFirstDown(requireUnconsumed = false)
                        var gestureZoom = currentZoom.value
                        var gestureOffsetX = currentOffsetX.value
                        var gestureOffsetY = currentOffsetY.value
                        do {
                            val event = awaitPointerEvent()
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pastTouchSlop) {
                                    zoomAccumulator *= zoomChange
                                    panAccumulator += panChange
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val zoomMotion = abs(1f - zoomAccumulator) * centroidSize
                                    val panMotion = panAccumulator.getDistance()
                                    if (zoomMotion > touchSlop || panMotion > touchSlop) {
                                        pastTouchSlop = true
                                    }
                                }
                                if (
                                    pastTouchSlop &&
                                    event.changes.any { it.pressed } &&
                                    (zoomChange != 1f || panChange != Offset.Zero)
                                ) {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (centroid.x.isFinite() && centroid.y.isFinite()) {
                                        val gesture =
                                            applyCropGesture(
                                                viewportPx = viewportPx.toFloat(),
                                                imageWidth = image.width,
                                                imageHeight = image.height,
                                                zoom = gestureZoom,
                                                offsetX = gestureOffsetX,
                                                offsetY = gestureOffsetY,
                                                centroidX = centroid.x,
                                                centroidY = centroid.y,
                                                panX = panChange.x,
                                                panY = panChange.y,
                                                zoomChange = zoomChange,
                                                minZoom = MIN_ZOOM,
                                                maxZoom = MAX_ZOOM,
                                            )
                                        gestureZoom = gesture.zoom
                                        gestureOffsetX = gesture.offsetX
                                        gestureOffsetY = gesture.offsetY
                                        currentOnZoom.value(gesture.zoom)
                                        currentOnOffsetChange.value(gesture.offsetX, gesture.offsetY)
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) {
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                            }
                        } while (!canceled && event.changes.any { it.pressed })
                    }
                },
    ) {
        val drawZoom = zoom.takeIf { it.isFinite() } ?: MIN_ZOOM
        val drawOffsetX = offsetX.takeIf { it.isFinite() } ?: 0f
        val drawOffsetY = offsetY.takeIf { it.isFinite() } ?: 0f
        val geometry =
            cropGeometry(
                viewportPx = size.width,
                imageWidth = image.width,
                imageHeight = image.height,
                zoom = drawZoom,
                offsetX = drawOffsetX,
                offsetY = drawOffsetY,
            )
        drawImage(
            image = image,
            dstOffset =
                IntOffset(
                    geometry.imageLeft.roundToInt(),
                    geometry.imageTop.roundToInt(),
                ),
            dstSize =
                IntSize(
                    geometry.displayWidth.roundToInt(),
                    geometry.displayHeight.roundToInt(),
                ),
            filterQuality = FilterQuality.High,
        )
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringWidth = 2.dp.toPx()
        val radius = size.minDimension / 2f - ringWidth / 2f
        val mask =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                addOval(
                    Rect(
                        center.x - radius,
                        center.y - radius,
                        center.x + radius,
                        center.y + radius,
                    ),
                )
            }
        drawPath(mask, scrim)
        drawCircle(
            color = ring,
            radius = radius,
            center = center,
            style = Stroke(width = ringWidth),
        )
    }
}

@Composable
private fun CropControls(
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    enabled: Boolean,
    onZoom: (Float) -> Unit,
    onReset: () -> Unit,
) {
    val canReset = zoom > MIN_ZOOM + 0.001f || offsetX != 0f || offsetY != 0f
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProfileIconButton(
            icon = DsRes.drawable.ic_minus,
            contentDescription = stringResource(Res.string.avatar_crop_zoom_out),
            onClick = { if (enabled) onZoom((zoom - ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)) },
            enabled = enabled,
            bordered = true,
            iconSize = 14.dp,
        )
        CropSlider(
            value = zoom,
            enabled = enabled,
            onValueChange = onZoom,
            modifier = Modifier.weight(1f),
        )
        ProfileIconButton(
            icon = DsRes.drawable.ic_plus,
            contentDescription = stringResource(Res.string.avatar_crop_zoom_in),
            onClick = { if (enabled) onZoom((zoom + ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)) },
            enabled = enabled,
            bordered = true,
            iconSize = 14.dp,
        )
        Text(
            text = stringResource(Res.string.avatar_crop_reset),
            style = MaterialTheme.typography.labelMedium,
            color =
                if (enabled && canReset) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
            modifier =
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .gainfulClickable(shape = MaterialTheme.shapes.small, enabled = enabled && canReset, onClick = onReset)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun CropSlider(
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val description = stringResource(Res.string.avatar_crop_zoom)
    var widthPx by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    val fraction = ((value - MIN_ZOOM) / (MAX_ZOOM - MIN_ZOOM)).coerceIn(0f, 1f)
    GainfulPointerCursorEffect(
        active = dragging && enabled,
        cursor = GainfulPointerCursor.DragActive,
    )
    Canvas(
        modifier =
            modifier
                .height(24.dp)
                .gainfulPointerCursor(
                    when {
                        !enabled -> GainfulPointerCursor.Default
                        dragging -> GainfulPointerCursor.DragActive
                        else -> GainfulPointerCursor.DragIdle
                    },
                )
                .semantics {
                    contentDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(value, MIN_ZOOM..MAX_ZOOM)
                    setProgress { target ->
                        if (enabled) {
                            currentOnValueChange.value(target.coerceIn(MIN_ZOOM, MAX_ZOOM))
                            true
                        } else {
                            false
                        }
                    }
                }.onSizeChanged { widthPx = it.width }
                .pointerInput(enabled, widthPx) {
                    if (!enabled || widthPx <= 0) return@pointerInput
                    val thumbRadius = 5.dp.toPx()
                    detectTapGestures { offset ->
                        val fraction =
                            ((offset.x - thumbRadius) / (widthPx - thumbRadius * 2f))
                                .coerceIn(0f, 1f)
                        currentOnValueChange.value(
                            MIN_ZOOM + fraction * (MAX_ZOOM - MIN_ZOOM),
                        )
                    }
                }.pointerInput(enabled, widthPx) {
                    if (!enabled || widthPx <= 0) return@pointerInput
                    val thumbRadius = 5.dp.toPx()
                    try {
                        detectHorizontalDragGestures(
                            onDragStart = { dragging = true },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, _ ->
                            change.consume()
                            val fraction =
                                ((change.position.x - thumbRadius) / (widthPx - thumbRadius * 2f))
                                    .coerceIn(0f, 1f)
                            currentOnValueChange.value(
                                MIN_ZOOM + fraction * (MAX_ZOOM - MIN_ZOOM),
                            )
                        }
                    } finally {
                        dragging = false
                    }
                },
    ) {
        val thumbRadius = 5.dp.toPx()
        val startX = thumbRadius
        val endX = size.width - thumbRadius
        val centerY = size.height / 2f
        val thumbX = startX + (endX - startX) * fraction
        drawLine(
            color = track,
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = primary,
            start = Offset(startX, centerY),
            end = Offset(thumbX, centerY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = primary,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

@Composable
private fun CropFooter(
    isWide: Boolean,
    isUploading: Boolean,
    canConfirm: Boolean,
    showRetake: Boolean,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
) {
    val horizontalPadding = if (isWide) 24.dp else 16.dp
    Column(modifier = Modifier.fillMaxWidth().platformNavigationBarsPadding()) {
        AccountDivider()
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            val confirmButton: @Composable (Modifier) -> Unit = { modifier ->
                PrimaryButton(
                    label =
                        stringResource(
                            if (isUploading) Res.string.avatar_crop_uploading else Res.string.avatar_crop_confirm,
                        ),
                    modifier = modifier,
                    height = 44.dp,
                    enabled = !isUploading && canConfirm,
                    onClick = onConfirm,
                )
            }
            if (showRetake) {
                Row(
                    modifier = Modifier.widthIn(max = 488.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton(
                        label = stringResource(Res.string.avatar_crop_retake),
                        modifier = Modifier.weight(1f),
                        height = 44.dp,
                        enabled = !isUploading,
                        onClick = onRetake,
                    )
                    confirmButton(Modifier.weight(1f))
                }
            } else {
                confirmButton(Modifier.widthIn(max = 488.dp).fillMaxWidth())
            }
        }
    }
}

private data class DecodedAvatar(
    val bitmap: ImageBitmap?,
    val failed: Boolean = false,
)
