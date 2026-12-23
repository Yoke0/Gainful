package com.yoke.gainful.file

/**
 * A crop rectangle expressed in normalized source-image coordinates (0..1).
 */
data class ImageCrop(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/**
 * Decode [bytes], normalize EXIF orientation, and downscale so the longest edge is at most
 * [maxDimension]. The returned bytes are always JPEG.
 */
expect fun prepareImage(bytes: ByteArray, maxDimension: Int): ByteArray

/**
 * Crop [bytes] to [crop] and scale the result to [targetSize] x [targetSize] JPEG.
 */
expect fun cropImage(bytes: ByteArray, crop: ImageCrop, targetSize: Int): ByteArray
