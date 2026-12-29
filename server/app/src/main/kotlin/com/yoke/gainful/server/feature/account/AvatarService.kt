package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.AvatarHistoryItem
import com.yoke.gainful.api.rest.AvatarHistoryResponse
import com.yoke.gainful.api.rest.ImageType
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.PayloadTooLargeException
import com.yoke.gainful.server.infra.http.UnsupportedMediaTypeException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.storage.FileStorage
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncHintRecorder
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.io.readByteArray
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.uuid.Uuid

class AvatarService(
    private val uploadConfig: UploadConfig,
    private val fileStorage: FileStorage,
    private val imageProcessor: AvatarImageProcessor,
    private val syncHints: SyncHintRecorder = NoOpSyncHintRecorder,
) {
    private val log = LoggerFactory.getLogger(AvatarService::class.java)

    // Serializes the database swap per user in this process. The current deployment is
    // single-instance; multi-instance deployments need a shared lock or a compare-and-set update.
    private val uploadLocks = Array(UPLOAD_LOCK_STRIPES) { Mutex() }

    suspend fun uploadAvatar(
        userId: Uuid,
        multipart: MultiPartData,
        originSessionId: Uuid? = null,
    ): String {
        val uploadedBytes = readUpload(multipart)
        val normalized = imageProcessor.normalize(uploadedBytes)
        val fileId = Uuid.random()
        val storageKey = "$fileId.jpg"
        fileStorage.put(storageKey, normalized.bytes)

        return uploadLocks[Math.floorMod(userId.hashCode(), uploadLocks.size)].withLock {
            swapAvatar(
                userId = userId,
                fileId = fileId,
                storageKey = storageKey,
                normalized = normalized,
                originSessionId = originSessionId,
            )
        }
    }

    suspend fun listAvatarHistory(userId: Uuid): AvatarHistoryResponse =
        transaction {
            val user =
                Users.selectAll().where { Users.id eq userId }.singleOrNull()
                    ?: throw NotFoundException("User not found")
            val currentKey = avatarStorageKey(user[Users.avatarUrl])
            val rows =
                Files.selectAll()
                    .where { Files.userId eq userId }
                    .filter { it[Files.purpose] == AVATAR_PURPOSE }
            val currentRows = rows.filter { it[Files.storageKey] == currentKey }
            val historyRows =
                rows.filter { it[Files.storageKey] != currentKey }
                    .sortedByDescending { avatarLastUsedAt(it) }
                    .take(MAX_AVATAR_HISTORY)
            AvatarHistoryResponse(
                currentAvatarUrl = user[Users.avatarUrl],
                items =
                    (currentRows + historyRows).map { row ->
                        AvatarHistoryItem(
                            fileId = row[Files.id].toString(),
                            avatarUrl = avatarUrl(row[Files.storageKey]),
                            createdAt =
                                row[Files.createdAt]
                                    .toInstant(
                                        TimeZoneContext.System.currentTimeZone(),
                                        TransitionHandler.USE_OFFSET_BEFORE,
                                    )
                                    .toEpochMilliseconds(),
                            lastUsedAt = avatarLastUsedAtMillis(row),
                            isCurrent = row[Files.storageKey] == currentKey,
                        )
                    },
            )
        }

    suspend fun restoreAvatar(
        userId: Uuid,
        fileId: Uuid,
        originSessionId: Uuid? = null,
    ): String =
        uploadLocks[Math.floorMod(userId.hashCode(), uploadLocks.size)].withLock {
            val target =
                transaction {
                    val user =
                        Users.selectAll().where { Users.id eq userId }.singleOrNull()
                            ?: throw NotFoundException("User not found")
                    val file = avatarFile(userId, fileId)
                    val targetKey = file[Files.storageKey]
                    Triple(user[Users.avatarUrl], targetKey, avatarUrl(targetKey))
                }
            if (fileStorage.read(target.second) == null) {
                throw NotFoundException("Avatar file not found")
            }
            val targetUrl = target.third
            transaction {
                val user =
                    Users.selectAll().where { Users.id eq userId }.singleOrNull()
                        ?: throw NotFoundException("User not found")
                val targetKey = avatarFile(userId, fileId)[Files.storageKey]
                if (targetKey != target.second) {
                    throw NotFoundException("Avatar not found")
                }
                val currentKey = avatarStorageKey(user[Users.avatarUrl])
                val now =
                    Clock.System.now()
                        .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                if (currentKey != null && currentKey != targetKey) {
                    Files.update({ Files.storageKey eq currentKey }) {
                        it[Files.supersededAt] = now
                    }
                }
                Files.update({ Files.id eq fileId }) {
                    it[Files.supersededAt] = null
                }
                Users.update({ Users.id eq userId }) {
                    it[Users.avatarUrl] = targetUrl
                }
                syncHints.recordProfileChanged(userId, originSessionId)
            }
            targetUrl
        }

    private fun avatarFile(userId: Uuid, fileId: Uuid) =
        Files.selectAll()
            .where { Files.id eq fileId }
            .singleOrNull()
            ?.takeIf { it[Files.userId] == userId && it[Files.purpose] == AVATAR_PURPOSE }
            ?: throw NotFoundException("Avatar not found")

    private suspend fun readUpload(multipart: MultiPartData): ByteArray {
        var bytes: ByteArray? = null
        var partCount = 0
        multipart.forEachPart { part ->
            partCount++
            try {
                if (partCount > MAX_MULTIPART_PARTS) {
                    throw ValidationException("Too many multipart parts")
                }
                if (part is PartData.FileItem) {
                    if (part.name != AVATAR_FORM_FIELD) {
                        throw ValidationException("Avatar file field must be named \"$AVATAR_FORM_FIELD\"")
                    }
                    if (bytes != null) {
                        throw ValidationException("Only one avatar file is allowed")
                    }
                    val declaredType =
                        ImageType.fromMimeType(part.contentType?.toString())
                            ?: throw UnsupportedMediaTypeException("Only JPEG, PNG, and WEBP images are allowed")

                    // Read one extra byte to distinguish an exact-limit upload from an oversized one.
                    // Never buffer the rest of an oversized upload in application memory.
                    val buffer = part.provider().readBuffer(uploadConfig.maxFileSizeBytes + 1)
                    if (buffer.size > uploadConfig.maxFileSizeBytes) {
                        throw PayloadTooLargeException(
                            "File size exceeds maximum of ${uploadConfig.maxFileSizeBytes / 1024 / 1024}MB",
                        )
                    }
                    val fileBytes = buffer.readByteArray()
                    val fileType = ImageType.detect(fileBytes)
                    if (fileType == null || fileType != declaredType) {
                        throw UnsupportedMediaTypeException("File content does not match the declared image type")
                    }
                    bytes = fileBytes
                }
            } finally {
                withContext(NonCancellable) {
                    part.release()
                }
            }
        }
        return bytes ?: throw UnsupportedMediaTypeException("No valid image file provided")
    }

    private suspend fun swapAvatar(
        userId: Uuid,
        fileId: Uuid,
        storageKey: String,
        normalized: NormalizedAvatar,
        originSessionId: Uuid?,
    ): String {
        val newAvatarUrl = avatarUrl(storageKey)
        try {
            transaction {
                val user =
                    Users.selectAll().where { Users.id eq userId }.singleOrNull()
                        ?: throw NotFoundException("User not found")
                val previousKey = avatarStorageKey(user[Users.avatarUrl])
                Files.insert {
                    it[Files.id] = fileId
                    it[Files.userId] = userId
                    it[Files.purpose] = AVATAR_PURPOSE
                    it[Files.storageKey] = storageKey
                    it[Files.mimeType] = ImageType.JPEG.mimeType
                    it[Files.sizeBytes] = normalized.bytes.size.toLong()
                    it[Files.width] = normalized.width
                    it[Files.height] = normalized.height
                    it[Files.sha256] = normalized.sha256
                }
                if (previousKey != null && previousKey != storageKey) {
                    val now =
                        Clock.System.now()
                            .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
                    Files.update({ Files.storageKey eq previousKey }) {
                        it[Files.supersededAt] = now
                    }
                }
                Users.update({ Users.id eq userId }) {
                    it[Users.avatarUrl] = newAvatarUrl
                }
                syncHints.recordProfileChanged(userId, originSessionId)
            }
        } catch (cause: CancellationException) {
            throw cause
        } catch (cause: Exception) {
            withContext(NonCancellable) { deleteQuietly(storageKey) }
            throw cause
        }
        return newAvatarUrl
    }

    private suspend fun deleteQuietly(storageKey: String) {
        try {
            fileStorage.delete(storageKey)
        } catch (cause: Exception) {
            log.warn("Failed to remove rejected avatar file {}", storageKey, cause)
        }
    }

    private companion object {
        private const val AVATAR_FORM_FIELD = "file"
        private const val MAX_MULTIPART_PARTS = 8
        private const val UPLOAD_LOCK_STRIPES = 64
    }
}
