package com.yoke.gainful.feature.account.profile

import com.yoke.gainful.file.ImageCrop
import kotlin.math.max

/**
 * Maps a square crop viewport and its pan/zoom transform into normalized source-image
 * coordinates. The viewport is always fully covered by the image.
 */
internal data class CropGeometry(
    val imageLeft: Float,
    val imageTop: Float,
    val displayWidth: Float,
    val displayHeight: Float,
    val crop: ImageCrop,
    val maxOffsetX: Float,
    val maxOffsetY: Float,
)

internal data class CropGestureResult(
    val zoom: Float,
    val offsetX: Float,
    val offsetY: Float,
)

/**
 * Applies a pinch/pan gesture around the gesture centroid while keeping the image covering
 * the square viewport. [centroidX]/[centroidY] and [panX]/[panY] use viewport pixels.
 */
internal fun applyCropGesture(
    viewportPx: Float,
    imageWidth: Int,
    imageHeight: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    centroidX: Float,
    centroidY: Float,
    panX: Float,
    panY: Float,
    zoomChange: Float,
    minZoom: Float,
    maxZoom: Float,
): CropGestureResult {
    val safeViewport = if (viewportPx.isFinite() && viewportPx > 0f) viewportPx else 1f
    val safeZoom = if (zoom.isFinite() && zoom > 0f) zoom else 1f
    val safeZoomChange = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val safeOffsetX = if (offsetX.isFinite()) offsetX else 0f
    val safeOffsetY = if (offsetY.isFinite()) offsetY else 0f
    val safeCentroidX = if (centroidX.isFinite()) centroidX else safeViewport / 2f
    val safeCentroidY = if (centroidY.isFinite()) centroidY else safeViewport / 2f
    val safePanX = if (panX.isFinite()) panX else 0f
    val safePanY = if (panY.isFinite()) panY else 0f
    val safeMinZoom = if (minZoom.isFinite() && minZoom > 0f) minZoom else 1f
    val safeMaxZoom = if (maxZoom.isFinite() && maxZoom >= safeMinZoom) maxZoom else safeMinZoom
    val newZoom = (safeZoom * safeZoomChange).coerceIn(safeMinZoom, safeMaxZoom)
    val appliedZoom = newZoom / safeZoom
    val centerX = safeViewport / 2f
    val centerY = safeViewport / 2f
    val maxGeometry =
        cropGeometry(
            viewportPx = safeViewport,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            zoom = newZoom,
            offsetX = 0f,
            offsetY = 0f,
        )
    val newOffsetX =
        (
            safePanX +
                (safeCentroidX - centerX) * (1f - appliedZoom) +
                safeOffsetX * appliedZoom
        ).coerceIn(-maxGeometry.maxOffsetX, maxGeometry.maxOffsetX)
    val newOffsetY =
        (
            safePanY +
                (safeCentroidY - centerY) * (1f - appliedZoom) +
                safeOffsetY * appliedZoom
        ).coerceIn(-maxGeometry.maxOffsetY, maxGeometry.maxOffsetY)
    return CropGestureResult(
        zoom = newZoom,
        offsetX = newOffsetX,
        offsetY = newOffsetY,
    )
}

internal fun cropGeometry(
    viewportPx: Float,
    imageWidth: Int,
    imageHeight: Int,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
): CropGeometry {
    val safeViewport = if (viewportPx.isFinite() && viewportPx > 0f) viewportPx else 1f
    val safeWidth = imageWidth.coerceAtLeast(1)
    val safeHeight = imageHeight.coerceAtLeast(1)
    val baseScale = max(safeViewport / safeWidth, safeViewport / safeHeight)
    val safeZoom = if (zoom.isFinite()) zoom.coerceAtLeast(1f) else 1f
    val displayWidth = safeWidth * baseScale * safeZoom
    val displayHeight = safeHeight * baseScale * safeZoom
    val maxOffsetX = max(0f, (displayWidth - safeViewport) / 2f)
    val maxOffsetY = max(0f, (displayHeight - safeViewport) / 2f)
    val safeOffsetX = if (offsetX.isFinite()) offsetX else 0f
    val safeOffsetY = if (offsetY.isFinite()) offsetY else 0f
    val clampedX = safeOffsetX.coerceIn(-maxOffsetX, maxOffsetX)
    val clampedY = safeOffsetY.coerceIn(-maxOffsetY, maxOffsetY)
    val imageLeft = safeViewport / 2f + clampedX - displayWidth / 2f
    val imageTop = safeViewport / 2f + clampedY - displayHeight / 2f
    val cropLeft = (-imageLeft / displayWidth).coerceIn(0f, 1f)
    val cropTop = (-imageTop / displayHeight).coerceIn(0f, 1f)
    return CropGeometry(
        imageLeft = imageLeft,
        imageTop = imageTop,
        displayWidth = displayWidth,
        displayHeight = displayHeight,
        crop =
            ImageCrop(
                left = cropLeft,
                top = cropTop,
                width = (safeViewport / displayWidth).coerceIn(0f, 1f - cropLeft),
                height = (safeViewport / displayHeight).coerceIn(0f, 1f - cropTop),
            ),
        maxOffsetX = maxOffsetX,
        maxOffsetY = maxOffsetY,
    )
}
