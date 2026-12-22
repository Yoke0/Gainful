package com.yoke.gainful.server.service

import com.yoke.gainful.api.ImageType
import com.yoke.gainful.server.config.UploadConfig
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.PayloadTooLargeException
import com.yoke.gainful.server.plugins.UnsupportedMediaTypeException
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.io.File
import kotlin.uuid.Uuid

class AvatarService(private val uploadConfig: UploadConfig) {
    // Serializes uploads per user in this process. The current deployment is single-instance;
    // multi-instance deployments need a shared lock or a compare-and-set update.
    private val uploadLocks = Array(UPLOAD_LOCK_STRIPES) { Mutex() }

    suspend fun uploadAvatar(userId: Uuid, multipart: MultiPartData): String =
        uploadLocks[Math.floorMod(userId.hashCode(), uploadLocks.size)].withLock {
            uploadAvatarLocked(userId, multipart)
        }

    private suspend fun uploadAvatarLocked(userId: Uuid, multipart: MultiPartData): String {
        var avatarUrl: String? = null

        multipart.forEachPart { part ->
            try {
                if (part is PartData.FileItem) {
                    val declaredType =
                        ImageType.fromMimeType(part.contentType?.toString())
                            ?: throw UnsupportedMediaTypeException("Only JPEG, PNG, and WEBP images are allowed")

                    // Read one extra byte to distinguish an exact-limit upload from an oversized one.
                    // Never buffer the rest of an oversized upload in application memory.
                    val buffer = part.provider().readBuffer(uploadConfig.maxFileSizeBytes + 1)
                    if (buffer.size > uploadConfig.maxFileSizeBytes) {
                        throw PayloadTooLargeException("File size exceeds maximum of ${uploadConfig.maxFileSizeBytes / 1024 / 1024}MB")
                    }
                    val bytes = buffer.readByteArray()

                    val detectedType = ImageType.detect(bytes)
                    if (detectedType == null || detectedType != declaredType) {
                        throw UnsupportedMediaTypeException("File content does not match the declared image type")
                    }

                    val uploadDir = File(uploadConfig.dir).canonicalFile
                    uploadDir.mkdirs()
                    val fileName = "${Uuid.random()}.${detectedType.extension}"
                    val file = File(uploadDir, fileName)

                    val oldAvatarUrl =
                        transaction {
                            val user =
                                Users.selectAll().where { Users.id eq userId }.singleOrNull()
                                    ?: throw NotFoundException("User not found")
                            user[Users.avatarUrl]
                        }

                    file.writeBytes(bytes)
                    val newAvatarUrl = "/avatars/$fileName"
                    try {
                        transaction {
                            Users.update({ Users.id eq userId }) {
                                it[Users.avatarUrl] = newAvatarUrl
                            }
                        }
                    } catch (cause: Exception) {
                        file.delete()
                        throw cause
                    }

                    if (oldAvatarUrl != null && oldAvatarUrl != newAvatarUrl) {
                        deleteOldAvatar(uploadDir, oldAvatarUrl)
                    }
                    avatarUrl = newAvatarUrl
                }
            } finally {
                withContext(NonCancellable) {
                    part.release()
                }
            }
        }

        return avatarUrl ?: throw UnsupportedMediaTypeException("No valid image file provided")
    }

    private fun deleteOldAvatar(
        uploadDir: File,
        oldAvatarUrl: String,
    ) {
        if (!oldAvatarUrl.startsWith(AVATAR_URL_PREFIX)) return
        val fileName = oldAvatarUrl.removePrefix(AVATAR_URL_PREFIX)
        if (
            fileName.isBlank() ||
            fileName == "." ||
            fileName == ".." ||
            fileName.contains('/') ||
            fileName.contains('\\')
        ) {
            return
        }
        val oldFile = File(uploadDir, fileName).canonicalFile
        if (oldFile.parentFile != uploadDir) return
        if (oldFile.isFile) oldFile.delete()
    }

    private companion object {
        private const val AVATAR_URL_PREFIX = "/avatars/"
        private const val UPLOAD_LOCK_STRIPES = 64
    }
}
