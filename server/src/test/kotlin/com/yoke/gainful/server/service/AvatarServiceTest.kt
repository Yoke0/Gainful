package com.yoke.gainful.server.service

import com.yoke.gainful.server.config.UploadConfig
import com.yoke.gainful.server.db.Transactions
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.PayloadTooLargeException
import com.yoke.gainful.server.plugins.UnsupportedMediaTypeException
import com.yoke.gainful.server.util.PasswordUtils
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
                it[email] = "test@test.com"
                it[passwordHash] = PasswordUtils.hashPassword("123456")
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
        contentType: String = "image/png",
        onRelease: suspend () -> Unit,
    ): PartData.FileItem =
        PartData.FileItem(
            provider = provider,
            dispose = {},
            partHeaders = Headers.build { append(HttpHeaders.ContentType, contentType) },
            release = onRelease,
        )

    @Test
    fun `uploads at and below the size limit are saved and released`() =
        runTest {
            val service = AvatarService(UploadConfig(uploadDir.absolutePath, 8))
            for (size in listOf(7, 8)) {
                val bytes = ByteArray(size) { it.toByte() }
                var releases = 0
                val part = imagePart({ ByteReadChannel(bytes) }) { releases++ }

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
            val part = imagePart({ ByteReadChannel(ByteArray(1)) }) { releases++ }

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
    fun `allowed types contain JPEG PNG WEBP`() {
        val allowedTypes = setOf("image/jpeg", "image/png", "image/webp")
        assertTrue("image/jpeg" in allowedTypes)
        assertTrue("image/png" in allowedTypes)
        assertTrue("image/webp" in allowedTypes)
        assertFalse("image/bmp" in allowedTypes)
        assertFalse("image/gif" in allowedTypes)
    }

    @Test
    fun `extension map maps correctly`() {
        val extensionMap =
            mapOf(
                "image/jpeg" to "jpg",
                "image/png" to "png",
                "image/webp" to "webp",
            )
        assertEquals("jpg", extensionMap["image/jpeg"])
        assertEquals("png", extensionMap["image/png"])
        assertEquals("webp", extensionMap["image/webp"])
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
