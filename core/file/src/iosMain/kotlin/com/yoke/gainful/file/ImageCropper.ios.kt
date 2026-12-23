package com.yoke.gainful.file

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.EncodedOrigin
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.max
import kotlin.math.roundToInt

private const val JPEG_QUALITY = 90
private const val BACKGROUND_COLOR = 0xFF0E1422.toInt()

actual fun prepareImage(bytes: ByteArray, maxDimension: Int): ByteArray {
    val image = decodeOriented(bytes, maxDimension)
    try {
        val surface = Surface.makeRasterN32Premul(image.width, image.height)
        try {
            surface.canvas.apply {
                clear(BACKGROUND_COLOR)
                drawImage(image, 0f, 0f)
            }
            val flattened = surface.makeImageSnapshot()
            try {
                val encoded = flattened.encodeToData(EncodedImageFormat.JPEG, JPEG_QUALITY)
                try {
                    return encoded?.bytes ?: error("Unable to encode image")
                } finally {
                    encoded?.close()
                }
            } finally {
                flattened.close()
            }
        } finally {
            surface.close()
        }
    } finally {
        image.close()
    }
}

actual fun cropImage(bytes: ByteArray, crop: ImageCrop, targetSize: Int): ByteArray {
    val image = decodeOriented(bytes, Int.MAX_VALUE)
    try {
        val left = (crop.left * image.width).roundToInt().coerceIn(0, image.width - 1)
        val top = (crop.top * image.height).roundToInt().coerceIn(0, image.height - 1)
        val width = (crop.width * image.width).roundToInt().coerceAtLeast(1).coerceAtMost(image.width - left)
        val height = (crop.height * image.height).roundToInt().coerceAtLeast(1).coerceAtMost(image.height - top)
        val surface = Surface.makeRasterN32Premul(targetSize, targetSize)
        try {
            surface.canvas.apply {
                clear(BACKGROUND_COLOR)
                drawImageRect(
                    image,
                    Rect.makeXYWH(left.toFloat(), top.toFloat(), width.toFloat(), height.toFloat()),
                    Rect.makeWH(targetSize.toFloat(), targetSize.toFloat()),
                    SamplingMode.LINEAR,
                    null,
                    true,
                )
            }
            val output = surface.makeImageSnapshot()
            try {
                val encoded = output.encodeToData(EncodedImageFormat.JPEG, JPEG_QUALITY)
                try {
                    return encoded?.bytes ?: error("Unable to encode image")
                } finally {
                    encoded?.close()
                }
            } finally {
                output.close()
            }
        } finally {
            surface.close()
        }
    } finally {
        image.close()
    }
}

private fun decodeOriented(bytes: ByteArray, maxDimension: Int): Image {
    val data = Data.makeFromBytes(bytes)
    try {
        val codec = Codec.makeFromData(data)
        try {
            val sourceWidth = codec.width
            val sourceHeight = codec.height
            val sample = sampleFor(sourceWidth, sourceHeight)
            val sourceBitmap =
                try {
                    decodeBitmap(codec, sourceWidth, sourceHeight, sample)
                } catch (e: Exception) {
                    if (sample == 1) throw e
                    decodeBitmap(codec, sourceWidth, sourceHeight, 1)
                }
            try {
                val sourceImage = Image.makeFromBitmap(sourceBitmap)
                try {
                    val decodedWidth = sourceBitmap.width
                    val decodedHeight = sourceBitmap.height
                    val longest = max(decodedWidth, decodedHeight)
                    val scale = if (longest > maxDimension) maxDimension.toFloat() / longest else 1f
                    val targetWidth = (decodedWidth * scale).roundToInt().coerceAtLeast(1)
                    val targetHeight = (decodedHeight * scale).roundToInt().coerceAtLeast(1)
                    val origin = codec.encodedOrigin
                    val outputWidth = if (origin.swapsWidthHeight()) targetHeight else targetWidth
                    val outputHeight = if (origin.swapsWidthHeight()) targetWidth else targetHeight
                    val surface = Surface.makeRasterN32Premul(outputWidth, outputHeight)
                    try {
                        surface.canvas.apply {
                            if (origin != EncodedOrigin.TOP_LEFT && origin != EncodedOrigin.UNUSED) {
                                concat(origin.toMatrix(outputWidth, outputHeight))
                            }
                            drawImageRect(
                                sourceImage,
                                Rect.makeWH(decodedWidth.toFloat(), decodedHeight.toFloat()),
                                Rect.makeWH(targetWidth.toFloat(), targetHeight.toFloat()),
                                SamplingMode.LINEAR,
                                null,
                                true,
                            )
                        }
                        return surface.makeImageSnapshot()
                    } finally {
                        surface.close()
                    }
                } finally {
                    sourceImage.close()
                }
            } finally {
                sourceBitmap.close()
            }
        } finally {
            codec.close()
        }
    } finally {
        data.close()
    }
}

private fun decodeBitmap(
    codec: Codec,
    width: Int,
    height: Int,
    sample: Int,
): Bitmap {
    val targetWidth = (width / sample).coerceAtLeast(1)
    val targetHeight = (height / sample).coerceAtLeast(1)
    val bitmap =
        Bitmap().apply {
            allocN32Pixels(targetWidth, targetHeight, true)
        }
    return try {
        codec.readPixels(bitmap)
        bitmap
    } catch (e: Exception) {
        bitmap.close()
        throw e
    }
}

private fun sampleFor(width: Int, height: Int): Int {
    val longest = max(width, height)
    var sample = 1
    while (sample < 8 && longest / (sample * 2) > 1024) {
        sample *= 2
    }
    return sample
}
