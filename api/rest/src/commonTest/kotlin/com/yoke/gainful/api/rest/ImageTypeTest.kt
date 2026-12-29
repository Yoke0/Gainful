package com.yoke.gainful.api.rest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageTypeTest {
    @Test
    fun `detects JPEG PNG and WEBP magic bytes`() {
        assertEquals(ImageType.JPEG, ImageType.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertEquals(
            ImageType.PNG,
            ImageType.detect(
                byteArrayOf(
                    0x89.toByte(),
                    0x50,
                    0x4E,
                    0x47,
                    0x0D,
                    0x0A,
                    0x1A,
                    0x0A,
                ),
            ),
        )
        assertEquals(ImageType.WEBP, ImageType.detect(webpBytes()))
    }

    @Test
    fun `rejects unknown or truncated signatures`() {
        assertNull(ImageType.detect(byteArrayOf()))
        assertNull(ImageType.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertNull(ImageType.detect(byteArrayOf(1, 2, 3, 4)))
        assertNull(ImageType.detect(webpBytes().copyOf(11)))
    }

    @Test
    fun `maps declared mime types case insensitively and strips parameters`() {
        assertEquals(ImageType.JPEG, ImageType.fromMimeType("IMAGE/JPEG; charset=binary"))
        assertEquals(ImageType.PNG, ImageType.fromMimeType("image/png"))
        assertEquals(ImageType.WEBP, ImageType.fromMimeType("image/webp"))
        assertNull(ImageType.fromMimeType("image/gif"))
        assertNull(ImageType.fromMimeType(null))
    }

    private fun webpBytes(): ByteArray =
        ByteArray(16).also { bytes ->
            "RIFF".encodeToByteArray().copyInto(bytes, 0)
            "WEBP".encodeToByteArray().copyInto(bytes, 8)
        }
}
