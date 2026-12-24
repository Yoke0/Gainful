package com.yoke.gainful.file

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageCropperTest {
    @Test
    fun `prepareImage downscales large JPEG and cropImage produces square JPEG`() {
        val source = jpegBytes(3000, 2000)

        val prepared = prepareImage(source, 2048)
        val preparedImage = ImageIO.read(ByteArrayInputStream(prepared)) ?: error("Unable to decode prepared image")

        assertTrue(max(preparedImage.width, preparedImage.height) <= 2048)
        assertTrue(preparedImage.width > preparedImage.height)

        val cropped = cropImage(prepared, ImageCrop(0.25f, 0.25f, 0.5f, 0.5f), 512)
        val croppedImage = ImageIO.read(ByteArrayInputStream(cropped)) ?: error("Unable to decode cropped image")

        assertEquals(512, croppedImage.width)
        assertEquals(512, croppedImage.height)
    }

    @Test
    fun `prepareImage applies EXIF orientation to non-square image`() {
        val source =
            javaClass.getResourceAsStream("/exif-orientation-6.jpg")?.use { it.readBytes() }
                ?: error("Missing orientation fixture")

        val prepared = prepareImage(source, 2048)
        val image = ImageIO.read(ByteArrayInputStream(prepared)) ?: error("Unable to decode prepared image")

        assertEquals(100, image.width)
        assertEquals(200, image.height)
        assertColor(image.getRGB(25, 50), 0, 0, 255)
        assertColor(image.getRGB(75, 50), 255, 0, 0)
        assertColor(image.getRGB(25, 150), 255, 255, 0)
        assertColor(image.getRGB(75, 150), 0, 255, 0)
    }

    private fun jpegBytes(
        width: Int,
        height: Int,
    ): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = Color(180, 40, 40)
            graphics.fillRect(0, 0, width, height)
            graphics.color = Color(40, 180, 40)
            graphics.fillRect(width / 2, 0, width / 2, height / 2)
        } finally {
            graphics.dispose()
        }
        return ByteArrayOutputStream().use { output ->
            ImageIO.write(image, "jpg", output)
            output.toByteArray()
        }
    }

    private fun assertColor(
        rgb: Int,
        red: Int,
        green: Int,
        blue: Int,
    ) {
        assertTrue(abs(((rgb shr 16) and 0xFF) - red) <= 30)
        assertTrue(abs(((rgb shr 8) and 0xFF) - green) <= 30)
        assertTrue(abs((rgb and 0xFF) - blue) <= 30)
    }
}
