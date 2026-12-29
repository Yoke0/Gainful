package com.yoke.gainful.server.feature.account

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi
import com.yoke.gainful.server.infra.http.PayloadTooLargeException
import com.yoke.gainful.server.infra.http.UnsupportedMediaTypeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.spi.IIORegistry
import javax.imageio.spi.ImageReaderSpi
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.min

data class AvatarImageProcessingConfig(
    val targetSize: Int = 512,
    val jpegQuality: Int = 90,
    val maxPixels: Long = 16_777_216L,
    val maxDimension: Int = 4096,
    val maxConcurrentDecodes: Int = 2,
)

data class NormalizedAvatar(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val sha256: String,
)

class AvatarImageProcessor(
    private val config: AvatarImageProcessingConfig = AvatarImageProcessingConfig(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val decodeSlots = Semaphore(config.maxConcurrentDecodes)

    init {
        // Fat-jar service merging can keep only one ImageReaderSpi file; register WebP explicitly.
        val registry = IIORegistry.getDefaultInstance()
        val webpRegistered =
            registry.getServiceProviders(ImageReaderSpi::class.java, true)
                .asSequence()
                .any { it is WebPImageReaderSpi }
        if (!webpRegistered) {
            registry.registerServiceProvider(WebPImageReaderSpi())
        }
    }

    suspend fun normalize(bytes: ByteArray): NormalizedAvatar =
        withContext(ioDispatcher) {
            if (bytes.isEmpty()) {
                throw UnsupportedMediaTypeException("No valid image file provided")
            }
            decodeSlots.withPermit {
                val input = MemoryCacheImageInputStream(ByteArrayInputStream(bytes))
                try {
                    val readers = ImageIO.getImageReaders(input)
                    if (!readers.hasNext()) {
                        throw UnsupportedMediaTypeException("Image could not be decoded")
                    }
                    val reader = readers.next()
                    try {
                        reader.setInput(input, true, true)
                        val format = reader.formatName.lowercase()
                        if (format !in ALLOWED_READER_FORMATS) {
                            throw UnsupportedMediaTypeException("Only JPEG, PNG, and WEBP images are allowed")
                        }
                        val width = reader.getWidth(0)
                        val height = reader.getHeight(0)
                        if (
                            width <= 0 ||
                            height <= 0 ||
                            width > config.maxDimension ||
                            height > config.maxDimension
                        ) {
                            throw PayloadTooLargeException("Image dimensions exceed the allowed limit")
                        }
                        if (width.toLong() * height.toLong() > config.maxPixels) {
                            throw PayloadTooLargeException("Image pixel count exceeds the allowed limit")
                        }
                        if (isAnimated(bytes, format)) {
                            throw UnsupportedMediaTypeException("Animated images are not supported")
                        }
                        val source =
                            try {
                                reader.read(0)
                            } catch (_: Exception) {
                                throw UnsupportedMediaTypeException("Image could not be decoded")
                            }
                        val output = render(source)
                        val encoded = encodeJpeg(output)
                        NormalizedAvatar(
                            bytes = encoded,
                            width = config.targetSize,
                            height = config.targetSize,
                            sha256 = sha256(encoded),
                        )
                    } finally {
                        reader.dispose()
                    }
                } catch (cause: CancellationException) {
                    throw cause
                } catch (cause: UnsupportedMediaTypeException) {
                    throw cause
                } catch (cause: PayloadTooLargeException) {
                    throw cause
                } catch (_: Exception) {
                    throw UnsupportedMediaTypeException("Image could not be decoded")
                } finally {
                    input.close()
                }
            }
        }

    private fun render(source: BufferedImage): BufferedImage {
        val target = config.targetSize
        val sourceSize = min(source.width, source.height)
        val sourceX = (source.width - sourceSize) / 2
        val sourceY = (source.height - sourceSize) / 2
        val output = BufferedImage(target, target, BufferedImage.TYPE_INT_RGB)
        val graphics = output.createGraphics()
        try {
            graphics.color = Color(BACKGROUND_RGB)
            graphics.fillRect(0, 0, target, target)
            graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC,
            )
            graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY,
            )
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON,
            )
            graphics.drawImage(
                source,
                0,
                0,
                target,
                target,
                sourceX,
                sourceY,
                sourceX + sourceSize,
                sourceY + sourceSize,
                null,
            )
        } finally {
            graphics.dispose()
        }
        return output
    }

    private fun encodeJpeg(image: BufferedImage): ByteArray {
        val writers = ImageIO.getImageWritersByFormatName("jpeg")
        if (!writers.hasNext()) {
            throw UnsupportedMediaTypeException("JPEG encoder is not available")
        }
        val writer = writers.next()
        val output = ByteArrayOutputStream()
        val imageOutput = MemoryCacheImageOutputStream(output)
        try {
            val parameters = writer.defaultWriteParam
            if (parameters.canWriteCompressed()) {
                parameters.compressionMode = ImageWriteParam.MODE_EXPLICIT
                parameters.compressionQuality = config.jpegQuality / 100f
            }
            writer.output = imageOutput
            writer.write(null, IIOImage(image, null, null), parameters)
            imageOutput.flush()
        } finally {
            writer.dispose()
            imageOutput.close()
        }
        return output.toByteArray()
    }

    private fun isAnimated(bytes: ByteArray, format: String): Boolean =
        when (format) {
            "png" -> hasPngChunk(bytes, "acTL")
            "webp" -> hasWebpChunk(bytes, "ANIM") || hasWebpChunk(bytes, "ANMF")
            else -> false
        }

    private fun hasPngChunk(bytes: ByteArray, expectedType: String): Boolean {
        var offset = PNG_SIGNATURE_SIZE
        while (offset + PNG_CHUNK_HEADER_SIZE <= bytes.size) {
            val length = readInt(bytes, offset)
            if (length < 0) return false
            val typeOffset = offset + 4
            val type = String(bytes, typeOffset, 4, Charsets.US_ASCII)
            if (type == expectedType) return true
            val nextOffset = typeOffset.toLong() + 4 + length.toLong() + PNG_CRC_SIZE
            if (nextOffset <= offset || nextOffset > bytes.size) return false
            offset = nextOffset.toInt()
            if (type == "IEND") return false
        }
        return false
    }

    private fun hasWebpChunk(bytes: ByteArray, expectedType: String): Boolean {
        if (
            bytes.size < WEBP_HEADER_SIZE ||
            !bytes.matchesAscii(0, "RIFF") ||
            !bytes.matchesAscii(8, "WEBP")
        ) {
            return false
        }
        var offset = WEBP_HEADER_SIZE
        while (offset + WEBP_CHUNK_HEADER_SIZE <= bytes.size) {
            val type = String(bytes, offset, 4, Charsets.US_ASCII)
            if (type == expectedType) return true
            val size = readIntLe(bytes, offset + 4)
            if (size < 0) return false
            val nextOffset = offset.toLong() + WEBP_CHUNK_HEADER_SIZE + size.toLong() + (size and 1)
            if (nextOffset <= offset || nextOffset > bytes.size) return false
            offset = nextOffset.toInt()
        }
        return false
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun readIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun ByteArray.matchesAscii(offset: Int, value: String): Boolean {
        if (offset + value.length > size) return false
        return value.indices.all { index -> this[offset + index] == value[index].code.toByte() }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> byte.toUByte().toString(16).padStart(2, '0') }

    private companion object {
        private const val BACKGROUND_RGB = 0x0E1422
        private const val PNG_SIGNATURE_SIZE = 8
        private const val PNG_CHUNK_HEADER_SIZE = 8
        private const val PNG_CRC_SIZE = 4L
        private const val WEBP_HEADER_SIZE = 12
        private const val WEBP_CHUNK_HEADER_SIZE = 8
        private val ALLOWED_READER_FORMATS = setOf("jpeg", "jpg", "png", "webp")
    }
}
