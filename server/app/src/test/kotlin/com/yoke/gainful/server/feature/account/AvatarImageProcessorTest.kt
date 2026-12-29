package com.yoke.gainful.server.feature.account

import com.yoke.gainful.server.TestImages
import com.yoke.gainful.server.infra.http.PayloadTooLargeException
import com.yoke.gainful.server.infra.http.UnsupportedMediaTypeException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AvatarImageProcessorTest {
    private val processor = AvatarImageProcessor()

    @Test
    fun `normalizes a jpeg to 512 square and hashes the output`() =
        runTest {
            val input = TestImages.jpeg(width = 120, height = 60)
            val result = processor.normalize(input)

            assertEquals(512, result.width)
            assertEquals(512, result.height)
            assertEquals(64, result.sha256.length)
            val decoded = TestImages.decode(result.bytes)
            assertEquals(512, decoded.width)
            assertEquals(512, decoded.height)
            assertFalse(result.bytes.contentEquals(input))
        }

    @Test
    fun `decodes webp and png input`() =
        runTest {
            for (bytes in listOf(TestImages.webp(), TestImages.png(alpha = true))) {
                val result = processor.normalize(bytes)
                assertEquals(512, TestImages.decode(result.bytes).width)
            }
        }

    @Test
    fun `strips exif metadata`() =
        runTest {
            val input = TestImages.exifJpeg()
            assertTrue(TestImages.containsAscii(input, "Exif"))
            assertTrue(TestImages.containsAscii(input, "GainfulTestMaker"))

            val result = processor.normalize(input)

            assertFalse(TestImages.containsAscii(result.bytes, "Exif"))
            assertFalse(TestImages.containsAscii(result.bytes, "GainfulTestMaker"))
        }

    @Test
    fun `flattens transparent pixels onto the avatar background`() =
        runTest {
            val result = processor.normalize(TestImages.png(alpha = true))
            val decoded = TestImages.decode(result.bytes)

            assertEquals(0x0E1422, decoded.getRGB(0, 0) and 0xFFFFFF)
        }

    @Test
    fun `rejects animated png and webp`() =
        runTest {
            for (bytes in listOf(TestImages.animatedPng(), TestImages.animatedWebp())) {
                assertFailsWith<UnsupportedMediaTypeException> {
                    processor.normalize(bytes)
                }
            }
        }

    @Test
    fun `rejects corrupt image data`() =
        runTest {
            assertFailsWith<UnsupportedMediaTypeException> {
                processor.normalize(TestImages.jpeg().copyOfRange(0, 20))
            }
        }

    @Test
    fun `rejects images over the pixel or dimension limits`() =
        runTest {
            val input = TestImages.png(width = 100, height = 100)
            assertFailsWith<PayloadTooLargeException> {
                AvatarImageProcessor(AvatarImageProcessingConfig(maxPixels = 1_000)).normalize(input)
            }
            assertFailsWith<PayloadTooLargeException> {
                AvatarImageProcessor(AvatarImageProcessingConfig(maxDimension = 64)).normalize(input)
            }
        }
}
