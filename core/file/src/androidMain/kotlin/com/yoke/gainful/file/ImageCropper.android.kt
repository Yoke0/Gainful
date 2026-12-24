package com.yoke.gainful.file

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val JPEG_QUALITY = 90
private const val BACKGROUND_COLOR = 0xFF0E1422.toInt()

actual fun prepareImage(bytes: ByteArray, maxDimension: Int): ByteArray {
    val bounds =
        BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unable to decode image" }

    var sampleSize = 1
    while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimension) {
        sampleSize *= 2
    }
    val decoded =
        BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: error("Unable to decode image")

    val oriented = applyOrientation(decoded, readOrientation(bytes))
    if (oriented !== decoded) decoded.recycle()
    val longestEdge = max(oriented.width, oriented.height)
    val scaled =
        if (longestEdge > maxDimension) {
            val scale = maxDimension.toFloat() / longestEdge
            Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * scale).roundToInt().coerceAtLeast(1),
                (oriented.height * scale).roundToInt().coerceAtLeast(1),
                true,
            ).also { scaled ->
                if (scaled !== oriented) oriented.recycle()
            }
        } else {
            oriented
        }

    val output = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
    Canvas(output).apply {
        drawColor(BACKGROUND_COLOR)
        drawBitmap(scaled, 0f, 0f, null)
    }
    val result =
        ByteArrayOutputStream().use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            stream.toByteArray()
        }
    scaled.recycle()
    output.recycle()
    return result
}

actual fun cropImage(bytes: ByteArray, crop: ImageCrop, targetSize: Int): ByteArray {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Unable to decode image")
    val left = (crop.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
    val top = (crop.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
    val width = (crop.width * bitmap.width).roundToInt().coerceAtLeast(1).coerceAtMost(bitmap.width - left)
    val height = (crop.height * bitmap.height).roundToInt().coerceAtLeast(1).coerceAtMost(bitmap.height - top)

    val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
    Canvas(output).apply {
        drawColor(BACKGROUND_COLOR)
        drawBitmap(
            bitmap,
            Rect(left, top, left + width, top + height),
            Rect(0, 0, targetSize, targetSize),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
    }
    val result =
        ByteArrayOutputStream().use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            stream.toByteArray()
        }
    output.recycle()
    bitmap.recycle()
    return result
}

private fun readOrientation(bytes: ByteArray): Int =
    try {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
            matrix.setScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_180 -> {
            matrix.setRotate(180f)
        }

        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.setScale(1f, -1f)
        }

        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_90 -> {
            matrix.setRotate(90f)
        }

        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }

        ExifInterface.ORIENTATION_ROTATE_270 -> {
            matrix.setRotate(270f)
        }

        else -> {
            return bitmap
        }
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
