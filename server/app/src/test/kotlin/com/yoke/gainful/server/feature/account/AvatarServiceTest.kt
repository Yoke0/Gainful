package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.ImageType
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.PayloadTooLargeException
import com.yoke.gainful.server.infra.http.UnsupportedMediaTypeException
import com.yoke.gainful.server.testPasswordHash
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.io.readByteArray
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class AvatarServiceTest {
    private lateinit var database: Database
    private lateinit var avatarService: AvatarService
    private lateinit var testUserId: Uuid
    private lateinit var uploadDir: File

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions)
        }

        uploadDir = File("test-uploads-${Uuid.random()}")
        uploadDir.mkdirs()

        avatarService = AvatarService(UploadConfig(uploadDir.absolutePath, 2 * 1024 * 1024))

        testUserId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions)
        }
        uploadDir.deleteRecursively()
    }

    private fun multipartOf(vararg parts: PartData): MultiPartData {
        val iterator = parts.iterator()
        return object : MultiPartData {
            override suspend fun readPart(): PartData? = if (iterator.hasNext()) iterator.next() else null
        }
    }

    private fun imagePart(
        provider: () -> ByteReadChannel,
        contentType: String = "image/jpeg",
        onRelease: suspend () -> Unit,
    ): PartData.FileItem =
        PartData.FileItem(
            provider = provider,
            dispose = {},
            partHeaders =
                Headers.build {
                    append(HttpHeaders.ContentType, contentType)
                    append(HttpHeaders.ContentDisposition, "form-data; name=\"file\"; filename=\"avatar.jpg\"")
                },
            release = onRelease,
        )

    private fun jpegBytes(size: Int = 8): ByteArray =
        ByteArray(size).also { bytes ->
            require(size >= 3)
            bytes[0] = 0xFF.toByte()
            bytes[1] = 0xD8.toByte()
            bytes[2] = 0xFF.toByte()
        }

    private fun pngBytes(size: Int = 16): ByteArray =
        ByteArray(size).also { bytes ->
            require(size >= 8)
            byteArrayOf(
                0x89.toByte(),
                0x50,
                0x4E,
                0x47,
                0x0D,
                0x0A,
                0x1A,
                0x0A,
            ).copyInto(bytes)
        }

    private fun webpBytes(size: Int = 16): ByteArray =
        ByteArray(size).also { bytes ->
            require(size >= 12)
            "RIFF".encodeToByteArray().copyInto(bytes, 0)
            "WEBP".encodeToByteArray().copyInto(bytes, 8)
        }

    private fun bytesFor(type: ImageType): ByteArray =
        when (type) {
            ImageType.JPEG -> jpegBytes()
            ImageType.PNG -> pngBytes()
            ImageType.WEBP -> webpBytes()
        }

    @Test
    fun `uploads at and below the size limit are saved and released`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 8))
            for (size in listOf(7, 8)) {
                val bytes = jpegBytes(size)
                var releases = 0
                val part = imagePart({ ByteReadChannel(bytes) }, contentType = "image/jpeg") { releases++ }

                val url = service.uploadAvatar(testUserId, multipartOf(part))

                assertContentEquals(bytes, File(uploadDir, url.substringAfterLast("/")).readBytes())
                assertEquals(1, releases)
                assertEquals(
                    url,
                    transaction(database) { Users.selectAll().where { Users.id eq testUserId }.single()[Users.avatarUrl] },
                )
                assertEquals(1, uploadDir.listFiles()?.size)
            }
        }

    @Test
    fun `uploads JPEG PNG WEBP using detected extension and server generated filename`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 1024))
            for (type in ImageType.entries) {
                val bytes = bytesFor(type)
                val part = imagePart({ ByteReadChannel(bytes) }, contentType = type.mimeType) {}

                val url = service.uploadAvatar(testUserId, multipartOf(part))

                val fileName = url.substringAfterLast("/")
                assertTrue(url.startsWith("/avatars/"))
                assertTrue(fileName.endsWith(".${type.extension}"))
                assertTrue(
                    Regex("""^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.[a-z]+$""")
                        .matches(fileName),
                )
                assertContentEquals(bytes, File(uploadDir, fileName).readBytes())
                assertEquals(1, uploadDir.listFiles()?.size)
            }
        }

    @Test
    fun `oversized uploads read at most limit plus one bytes and leave no file`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 8))
            for (size in listOf(9, 128)) {
                val channel = ByteReadChannel(ByteArray(size))
                var releases = 0
                val part = imagePart({ channel }) { releases++ }

                assertFailsWith<PayloadTooLargeException> {
                    service.uploadAvatar(testUserId, multipartOf(part))
                }

                assertEquals(size - 9, channel.readBuffer().readByteArray().size)
                assertEquals(1, releases)
                assertEquals(0, uploadDir.listFiles()?.size)
                assertEquals(
                    null,
                    transaction(database) { Users.selectAll().where { Users.id eq testUserId }.single()[Users.avatarUrl] },
                )
            }
        }

    @Test
    fun `rejects content type that does not match image magic`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 1024))
            val mismatched =
                imagePart(
                    { ByteReadChannel(pngBytes()) },
                    contentType = "image/jpeg",
                ) {}

            assertFailsWith<UnsupportedMediaTypeException> {
                service.uploadAvatar(testUserId, multipartOf(mismatched))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
            assertEquals(
                null,
                transaction(database) { Users.selectAll().where { Users.id eq testUserId }.single()[Users.avatarUrl] },
            )
        }

    @Test
    fun `rejects allowed content type with unknown image magic`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 1024))
            val unknown =
                imagePart(
                    { ByteReadChannel(ByteArray(16) { 1 }) },
                    contentType = "image/png",
                ) {}

            assertFailsWith<UnsupportedMediaTypeException> {
                service.uploadAvatar(testUserId, multipartOf(unknown))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `unsupported uploads are released without reading their content`() =
        runTest {
            var releases = 0
            var reads = 0
            val part =
                imagePart(
                    provider = {
                        reads++
                        ByteReadChannel(ByteArray(1))
                    },
                    contentType = "image/gif",
                ) { releases++ }

            assertFailsWith<UnsupportedMediaTypeException> {
                avatarService.uploadAvatar(testUserId, multipartOf(part))
            }

            assertEquals(0, reads)
            assertEquals(1, releases)
        }

    @Test
    fun `parts are released when the provider fails or is cancelled`() =
        runTest {
            for (failure in listOf(IOException("read failed"), CancellationException("upload cancelled"))) {
                var releases = 0
                val part = imagePart({ throw failure }) { releases++ }

                val caught =
                    assertFailsWith<Exception> {
                        avatarService.uploadAvatar(testUserId, multipartOf(part))
                    }

                assertEquals(failure, caught)
                assertEquals(1, releases)
                assertEquals(0, uploadDir.listFiles()?.size)
            }
        }

    @Test
    fun `suspending release completes when the upload coroutine is cancelled`() =
        runTest {
            val channel = ByteChannel()
            var releases = 0
            val part =
                imagePart({ channel }) {
                    yield()
                    releases++
                    channel.cancel(CancellationException("released"))
                }
            val upload =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    avatarService.uploadAvatar(testUserId, multipartOf(part))
                }

            upload.cancelAndJoin()

            assertEquals(1, releases)
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `parts are released when writing the image fails`() =
        runTest {
            val blocker = File(uploadDir, "not-a-directory").apply { writeText("blocked") }
            val service = AvatarService(UploadConfig(blocker.absolutePath, 8))
            var releases = 0
            val part = imagePart({ ByteReadChannel(jpegBytes(4)) }, contentType = "image/jpeg") { releases++ }

            assertFailsWith<IOException> {
                service.uploadAvatar(testUserId, multipartOf(part))
            }

            assertEquals(1, releases)
        }

    @Test
    fun `ignored form fields are released when no image is supplied`() =
        runTest {
            var releases = 0
            val part = PartData.FormItem("ignored", {}, Headers.Empty, release = { releases++ })

            assertFailsWith<UnsupportedMediaTypeException> {
                avatarService.uploadAvatar(testUserId, multipartOf(part))
            }

            assertEquals(1, releases)
        }

    @Test
    fun `old avatar inside the upload directory is deleted`() =
        runTest {
            val oldFile = File(uploadDir, "old.jpg").apply { writeBytes(jpegBytes()) }
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[avatarUrl] = "/avatars/old.jpg"
                }
            }
            val part = imagePart({ ByteReadChannel(jpegBytes()) }, contentType = "image/jpeg") {}

            val url = avatarService.uploadAvatar(testUserId, multipartOf(part))

            assertFalse(oldFile.exists())
            assertTrue(File(uploadDir, url.substringAfterLast("/")).exists())
        }

    @Test
    fun `old avatar cleanup ignores URLs outside the avatar path`() =
        runTest {
            val localFile = File(uploadDir, "shared.jpg").apply { writeBytes(jpegBytes()) }
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[avatarUrl] = "https://example.com/shared.jpg"
                }
            }
            val part = imagePart({ ByteReadChannel(jpegBytes()) }, contentType = "image/jpeg") {}

            val url = avatarService.uploadAvatar(testUserId, multipartOf(part))

            assertTrue(localFile.exists())
            assertTrue(File(uploadDir, url.substringAfterLast("/")).exists())
        }

    @Test
    fun `concurrent uploads for the same user leave one avatar`() =
        runTest {
            val uploads =
                (1..8).map {
                    launch {
                        val part = imagePart({ ByteReadChannel(jpegBytes()) }, contentType = "image/jpeg") {}
                        avatarService.uploadAvatar(testUserId, multipartOf(part))
                    }
                }

            uploads.forEach { it.join() }

            assertEquals(1, uploadDir.listFiles()?.size)
        }

    @Test
    fun `old avatar cleanup does not escape the upload directory`() =
        runTest {
            val parentDir = File("test-avatar-root-${Uuid.random()}").apply { mkdirs() }
            val uploads = File(parentDir, "avatars").apply { mkdirs() }
            val outsideFile = File(parentDir, "outside.jpg").apply { writeText("outside") }
            try {
                val service = AvatarService(UploadConfig(uploads.absolutePath, 1024))
                transaction(database) {
                    Users.update({ Users.id eq testUserId }) {
                        it[avatarUrl] = "/avatars/../outside.jpg"
                    }
                }
                val part = imagePart({ ByteReadChannel(jpegBytes()) }, contentType = "image/jpeg") {}

                val url = service.uploadAvatar(testUserId, multipartOf(part))

                assertTrue(outsideFile.exists())
                assertEquals("outside", outsideFile.readText())
                assertTrue(File(uploads, url.substringAfterLast("/")).exists())
            } finally {
                parentDir.deleteRecursively()
            }
        }

    @Test
    fun `allowed types contain JPEG PNG WEBP`() {
        assertEquals(
            setOf("image/jpeg", "image/png", "image/webp"),
            ImageType.entries.map { it.mimeType }.toSet(),
        )
        assertEquals(null, ImageType.fromMimeType("image/gif"))
        assertEquals(null, ImageType.fromMimeType(null))
    }

    @Test
    fun `extension map maps correctly`() {
        assertEquals("jpg", ImageType.JPEG.extension)
        assertEquals("png", ImageType.PNG.extension)
        assertEquals("webp", ImageType.WEBP.extension)
    }

    @Test
    fun `upload dir is created`() {
        assertTrue(uploadDir.exists())
        assertTrue(uploadDir.isDirectory)
    }

    @Test
    fun `max file size is 2MB`() {
        val config = UploadConfig(uploadDir.absolutePath, 2 * 1024 * 1024)
        assertEquals(2 * 1024 * 1024L, config.maxFileSizeBytes)
    }
}
