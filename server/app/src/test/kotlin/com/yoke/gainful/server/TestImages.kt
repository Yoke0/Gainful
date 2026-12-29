package com.yoke.gainful.server

import java.awt.Color
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

internal object TestImages {
    fun jpeg(
        width: Int = 80,
        height: Int = 80,
        color: Color = Color(80, 140, 200),
    ): ByteArray =
        encode(
            image = image(width, height, color),
            format = "jpeg",
        )

    fun png(
        width: Int = 80,
        height: Int = 80,
        alpha: Boolean = false,
    ): ByteArray {
        val image =
            if (alpha) {
                BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also { canvas ->
                    val graphics = canvas.createGraphics()
                    try {
                        graphics.color = Color(0, 0, 0, 0)
                        graphics.fillRect(0, 0, width, height)
                        graphics.color = Color(60, 150, 90, 255)
                        graphics.fillOval(0, 0, width, height)
                    } finally {
                        graphics.dispose()
                    }
                }
            } else {
                image(width, height, Color(60, 150, 90))
            }
        return encode(image, "png")
    }

    fun webp(): ByteArray = resource("avatar.webp")

    fun exifJpeg(): ByteArray = resource("avatar-exif.jpg")

    fun animatedPng(): ByteArray = resource("avatar.apng")

    fun animatedWebp(): ByteArray = resource("avatar-animated.webp")

    fun decode(bytes: ByteArray): BufferedImage =
        ImageIO.read(ByteArrayInputStream(bytes))
            ?: error("Test image could not be decoded")

    fun imageBytes(
        format: String,
        width: Int = 80,
        height: Int = 80,
    ): ByteArray =
        when (format) {
            "jpeg" -> jpeg(width, height)
            "png" -> png(width, height)
            "webp" -> webp()
            else -> error("Unsupported test image format $format")
        }

    fun containsAscii(bytes: ByteArray, value: String): Boolean {
        val needle = value.encodeToByteArray()
        if (needle.isEmpty() || needle.size > bytes.size) return false
        return (0..bytes.size - needle.size).any { start ->
            needle.indices.all { index -> bytes[start + index] == needle[index] }
        }
    }

    private fun image(
        width: Int,
        height: Int,
        color: Color,
    ): BufferedImage =
        BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { image ->
            val graphics: Graphics2D = image.createGraphics()
            try {
                graphics.color = color
                graphics.fillRect(0, 0, width, height)
                graphics.color = Color.WHITE
                graphics.fillOval(width / 4, height / 4, width / 2, height / 2)
            } finally {
                graphics.dispose()
            }
        }

    private fun encode(image: BufferedImage, format: String): ByteArray {
        val output = ByteArrayOutputStream()
        check(ImageIO.write(image, format, output)) { "No writer for $format" }
        return output.toByteArray()
    }

    private fun resource(name: String): ByteArray =
        TestImages::class.java.classLoader
            .getResourceAsStream("test-images/$name")
            ?.use { it.readBytes() }
            ?: error("Missing test image $name")
}
