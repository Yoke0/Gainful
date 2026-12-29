package com.yoke.gainful.api.rest

/**
 * Supported avatar image formats, detected from their file signatures.
 */
enum class ImageType(
    val mimeType: String,
    val extension: String,
) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp"),
    ;

    companion object {
        private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private val PNG_MAGIC =
            byteArrayOf(
                0x89.toByte(),
                0x50,
                0x4E,
                0x47,
                0x0D,
                0x0A,
                0x1A,
                0x0A,
            )
        private val RIFF_MAGIC = "RIFF".encodeToByteArray()
        private val WEBP_MAGIC = "WEBP".encodeToByteArray()

        fun fromMimeType(value: String?): ImageType? {
            val normalized = value?.substringBefore(';')?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.mimeType == normalized }
        }

        fun detect(bytes: ByteArray): ImageType? =
            when {
                bytes.startsWith(JPEG_MAGIC) -> JPEG

                bytes.startsWith(PNG_MAGIC) -> PNG

                bytes.size >= 12 &&
                    bytes.startsWith(RIFF_MAGIC) &&
                    bytes.matchesAt(8, WEBP_MAGIC) -> WEBP

                else -> null
            }

        private fun ByteArray.startsWith(prefix: ByteArray): Boolean = size >= prefix.size && matchesAt(0, prefix)

        private fun ByteArray.matchesAt(offset: Int, bytesToMatch: ByteArray): Boolean =
            size >= offset + bytesToMatch.size &&
                bytesToMatch.indices.all { index -> this[offset + index] == bytesToMatch[index] }
    }
}
