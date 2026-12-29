package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.ImageType
import com.yoke.gainful.server.TestImages
import com.yoke.gainful.server.infra.config.UploadConfig
import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.PayloadTooLargeException
import com.yoke.gainful.server.infra.http.UnsupportedMediaTypeException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.storage.LocalFileStorage
import com.yoke.gainful.server.sync.SyncHintRecorder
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
import java.awt.Color
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class AvatarServiceTest {
    private lateinit var database: Database
    private lateinit var avatarService: AvatarService
    private lateinit var testUserId: Uuid
    private lateinit var uploadDir: File
    private lateinit var syncHints: RecordingSyncHints

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Files, Transactions, UserSessions)
        }

        uploadDir = File("test-uploads-${Uuid.random()}").apply { mkdirs() }
        syncHints = RecordingSyncHints()
        avatarService = serviceFor(UploadConfig(uploadDir.absolutePath, 2 * 1024 * 1024))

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
            SchemaUtils.drop(Files, Transactions, UserSessions, Users)
        }
        uploadDir.deleteRecursively()
    }

    private fun serviceFor(
        config: UploadConfig,
        processingConfig: AvatarImageProcessingConfig = AvatarImageProcessingConfig(),
    ): AvatarService =
        AvatarService(
            uploadConfig = config,
            fileStorage = LocalFileStorage(config.dir),
            imageProcessor = AvatarImageProcessor(processingConfig),
            syncHints = syncHints,
        )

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

    private fun currentAvatarUrl(): String? =
        transaction(database) {
            Users.selectAll().where { Users.id eq testUserId }.single()[Users.avatarUrl]
        }

    @Test
    fun `uploads a valid image and stores normalized jpeg metadata`() =
        runTest {
            val input = TestImages.jpeg(width = 100, height = 60)
            val service = serviceFor(UploadConfig(uploadDir.absolutePath, input.size.toLong()))
            var releases = 0
            val part = imagePart({ ByteReadChannel(input) }, contentType = "image/jpeg") { releases++ }

            val url = service.uploadAvatar(testUserId, multipartOf(part))

            val fileName = url.substringAfterLast("/")
            assertTrue(url.startsWith("/avatars/"))
            assertTrue(fileName.endsWith(".jpg"))
            assertTrue(
                Regex("""^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.jpg$""")
                    .matches(fileName),
            )
            val stored = File(uploadDir, fileName).readBytes()
            val decoded = TestImages.decode(stored)
            assertEquals(512, decoded.width)
            assertEquals(512, decoded.height)
            assertFalse(stored.contentEquals(input))
            assertEquals(1, releases)
            assertEquals(url, currentAvatarUrl())
            val row = transaction(database) { Files.selectAll().single() }
            assertEquals(testUserId, row[Files.userId])
            assertEquals(AVATAR_PURPOSE, row[Files.purpose])
            assertEquals(fileName, row[Files.storageKey])
            assertEquals(ImageType.JPEG.mimeType, row[Files.mimeType])
            assertEquals(stored.size.toLong(), row[Files.sizeBytes])
            assertEquals(512, row[Files.width])
            assertEquals(512, row[Files.height])
            assertEquals(64, row[Files.sha256].length)
            assertNull(row[Files.supersededAt])
        }

    @Test
    fun `normalizes jpeg png and webp input to jpeg`() =
        runTest {
            val inputs =
                listOf(
                    "jpeg" to TestImages.imageBytes("jpeg"),
                    "png" to TestImages.imageBytes("png"),
                    "webp" to TestImages.imageBytes("webp"),
                )
            for ((format, input) in inputs) {
                val part = imagePart({ ByteReadChannel(input) }, contentType = "image/$format") {}
                val url = avatarService.uploadAvatar(testUserId, multipartOf(part))
                val stored = File(uploadDir, url.substringAfterLast("/")).readBytes()
                assertEquals(512, TestImages.decode(stored).width)
                assertTrue(url.endsWith(".jpg"))
            }
            assertEquals(3, filesRowCount())
            assertEquals(3, uploadDir.listFiles()?.count { it.isFile })
        }

    @Test
    fun `strips exif metadata during re-encoding`() =
        runTest {
            val input = TestImages.exifJpeg()
            assertTrue(TestImages.containsAscii(input, "Exif"))
            assertTrue(TestImages.containsAscii(input, "GainfulTestMaker"))
            val part = imagePart({ ByteReadChannel(input) }) {}

            val url = avatarService.uploadAvatar(testUserId, multipartOf(part))

            val stored = File(uploadDir, url.substringAfterLast("/")).readBytes()
            assertFalse(TestImages.containsAscii(stored, "Exif"))
            assertFalse(TestImages.containsAscii(stored, "GainfulTestMaker"))
            assertEquals(512, TestImages.decode(stored).width)
        }

    @Test
    fun `rejects animated png and webp`() =
        runTest {
            for (input in listOf(TestImages.animatedPng(), TestImages.animatedWebp())) {
                val part = imagePart({ ByteReadChannel(input) }) {}
                assertFailsWith<UnsupportedMediaTypeException> {
                    avatarService.uploadAvatar(testUserId, multipartOf(part))
                }
            }
            assertEquals(0, uploadDir.listFiles()?.size)
            assertNull(currentAvatarUrl())
        }

    @Test
    fun `oversized uploads read at most limit plus one bytes and leave no file`() =
        runTest {
            val service = serviceFor(UploadConfig(uploadDir.absolutePath, 8))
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
                assertNull(currentAvatarUrl())
            }
        }

    @Test
    fun `accepts a file exactly at the size limit`() =
        runTest {
            val input = TestImages.jpeg()
            val service = serviceFor(UploadConfig(uploadDir.absolutePath, input.size.toLong()))
            val part = imagePart({ ByteReadChannel(input) }) {}

            val url = service.uploadAvatar(testUserId, multipartOf(part))

            assertTrue(File(uploadDir, url.substringAfterLast("/")).isFile)
        }

    @Test
    fun `rejects content type that does not match image magic`() =
        runTest {
            val mismatched =
                imagePart(
                    { ByteReadChannel(TestImages.png()) },
                    contentType = "image/jpeg",
                ) {}

            assertFailsWith<UnsupportedMediaTypeException> {
                avatarService.uploadAvatar(testUserId, multipartOf(mismatched))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
            assertNull(currentAvatarUrl())
        }

    @Test
    fun `rejects allowed content type with unknown image magic`() =
        runTest {
            val unknown =
                imagePart(
                    { ByteReadChannel(ByteArray(16) { 1 }) },
                    contentType = "image/png",
                ) {}

            assertFailsWith<UnsupportedMediaTypeException> {
                avatarService.uploadAvatar(testUserId, multipartOf(unknown))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `rejects corrupt image content`() =
        runTest {
            val corrupt = TestImages.jpeg().copyOfRange(0, 20)
            val part = imagePart({ ByteReadChannel(corrupt) }) {}

            assertFailsWith<UnsupportedMediaTypeException> {
                avatarService.uploadAvatar(testUserId, multipartOf(part))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `rejects images over the configured pixel limit before decoding`() =
        runTest {
            val input = TestImages.png(width = 100, height = 100)
            val service =
                serviceFor(
                    UploadConfig(uploadDir.absolutePath, input.size.toLong()),
                    AvatarImageProcessingConfig(maxPixels = 1_000),
                )
            val part = imagePart({ ByteReadChannel(input) }, contentType = "image/png") {}

            assertFailsWith<PayloadTooLargeException> {
                service.uploadAvatar(testUserId, multipartOf(part))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `rejects images over the configured dimension limit`() =
        runTest {
            val input = TestImages.jpeg(width = 100, height = 100)
            val service =
                serviceFor(
                    UploadConfig(uploadDir.absolutePath, input.size.toLong()),
                    AvatarImageProcessingConfig(maxDimension = 64),
                )
            val part = imagePart({ ByteReadChannel(input) }) {}

            assertFailsWith<PayloadTooLargeException> {
                service.uploadAvatar(testUserId, multipartOf(part))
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
    fun `parts are released when storage write fails`() =
        runTest {
            val blocker = File(uploadDir, "not-a-directory").apply { writeText("blocked") }
            val service = serviceFor(UploadConfig(blocker.absolutePath, 2 * 1024 * 1024))
            var releases = 0
            val part = imagePart({ ByteReadChannel(TestImages.jpeg()) }) { releases++ }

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
    fun `rejects too many multipart parts`() =
        runTest {
            val parts =
                Array(9) { index ->
                    PartData.FormItem("field-$index", {}, Headers.Empty, release = {})
                }
            assertFailsWith<ValidationException> {
                avatarService.uploadAvatar(testUserId, multipartOf(*parts))
            }
            assertEquals(0, uploadDir.listFiles()?.size)
        }

    @Test
    fun `replaces avatar and retains previous version as history`() =
        runTest {
            val firstPart = imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.RED)) }) {}
            val firstUrl = avatarService.uploadAvatar(testUserId, multipartOf(firstPart))
            val firstKey = firstUrl.substringAfterLast("/")
            val secondPart = imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.BLUE)) }) {}
            val secondUrl = avatarService.uploadAvatar(testUserId, multipartOf(secondPart))
            val secondKey = secondUrl.substringAfterLast("/")

            val rows =
                transaction(database) {
                    Files.selectAll().associateBy { it[Files.storageKey] }
                }
            assertEquals(2, rows.size)
            assertNotNull(rows[firstKey]?.get(Files.supersededAt))
            assertNull(rows[secondKey]?.get(Files.supersededAt))
            assertTrue(File(uploadDir, firstKey).isFile)
            assertTrue(File(uploadDir, secondKey).isFile)
            assertEquals(secondUrl, currentAvatarUrl())
        }

    @Test
    fun `uploads and restores record profile change hints`() =
        runTest {
            val originSessionId = Uuid.random()
            val firstUrl =
                avatarService.uploadAvatar(
                    userId = testUserId,
                    multipart = multipartOf(imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.RED)) }) {}),
                    originSessionId = originSessionId,
                )
            avatarService.uploadAvatar(
                userId = testUserId,
                multipart = multipartOf(imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.BLUE)) }) {}),
                originSessionId = originSessionId,
            )
            val history = avatarService.listAvatarHistory(testUserId)
            val firstFileId = history.items.first { it.avatarUrl == firstUrl }.fileId

            avatarService.restoreAvatar(
                userId = testUserId,
                fileId = Uuid.parse(firstFileId),
                originSessionId = originSessionId,
            )

            val expected: List<Pair<Uuid, Uuid?>> = List(3) { testUserId to originSessionId }
            assertEquals(expected, syncHints.profileChanges)
        }

    @Test
    fun `lists avatar history and restores a previous version`() =
        runTest {
            val firstPart = imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.RED)) }) {}
            val firstUrl = avatarService.uploadAvatar(testUserId, multipartOf(firstPart))
            val secondPart = imagePart({ ByteReadChannel(TestImages.jpeg(color = Color.BLUE)) }) {}
            val secondUrl = avatarService.uploadAvatar(testUserId, multipartOf(secondPart))

            val history = avatarService.listAvatarHistory(testUserId)

            assertEquals(secondUrl, history.currentAvatarUrl)
            assertEquals(2, history.items.size)
            assertEquals(secondUrl, history.items.first().avatarUrl)
            assertTrue(history.items.first().isCurrent)
            assertEquals(firstUrl, history.items.last().avatarUrl)
            assertFalse(history.items.last().isCurrent)
            assertTrue(history.items.all { it.createdAt > 0 })
            assertTrue(history.items.all { it.lastUsedAt > 0 })

            val firstFileId = history.items.first { it.avatarUrl == firstUrl }.fileId
            val restoredUrl = avatarService.restoreAvatar(testUserId, Uuid.parse(firstFileId))

            assertEquals(firstUrl, restoredUrl)
            assertEquals(firstUrl, currentAvatarUrl())
            val restoredHistory = avatarService.listAvatarHistory(testUserId)
            assertEquals(firstUrl, restoredHistory.items.first().avatarUrl)
            assertTrue(restoredHistory.items.first().isCurrent)
            assertFalse(restoredHistory.items.first { it.avatarUrl == secondUrl }.isCurrent)
            assertEquals(2, filesRowCount())
            assertTrue(File(uploadDir, firstUrl.substringAfterLast("/")).exists())
            assertTrue(File(uploadDir, secondUrl.substringAfterLast("/")).exists())
        }

    @Test
    fun `orders history by last used time after restore`() =
        runTest {
            val colors = listOf(Color.RED, Color.BLUE, Color.GREEN)
            val urls =
                colors.map { color ->
                    val part = imagePart({ ByteReadChannel(TestImages.jpeg(color = color)) }) {}
                    avatarService.uploadAvatar(testUserId, multipartOf(part))
                }
            val (redUrl, blueUrl, greenUrl) = urls

            val beforeRestore = avatarService.listAvatarHistory(testUserId)
            val redFileId = beforeRestore.items.first { it.avatarUrl == redUrl }.fileId
            avatarService.restoreAvatar(testUserId, Uuid.parse(redFileId))

            val afterRestoringRed = avatarService.listAvatarHistory(testUserId)
            assertEquals(redUrl, afterRestoringRed.items.first().avatarUrl)
            assertTrue(afterRestoringRed.items.first().isCurrent)
            assertEquals(greenUrl, afterRestoringRed.items[1].avatarUrl)
            assertEquals(blueUrl, afterRestoringRed.items[2].avatarUrl)

            val blueFileId = afterRestoringRed.items.first { it.avatarUrl == blueUrl }.fileId
            avatarService.restoreAvatar(testUserId, Uuid.parse(blueFileId))

            val afterRestoringBlue = avatarService.listAvatarHistory(testUserId)
            assertEquals(blueUrl, afterRestoringBlue.items.first().avatarUrl)
            assertEquals(redUrl, afterRestoringBlue.items[1].avatarUrl)
            assertEquals(greenUrl, afterRestoringBlue.items[2].avatarUrl)
        }

    @Test
    fun `restore rejects another users avatar and missing files`() =
        runTest {
            val firstPart = imagePart({ ByteReadChannel(TestImages.jpeg()) }) {}
            val url = avatarService.uploadAvatar(testUserId, multipartOf(firstPart))
            val fileId = avatarService.listAvatarHistory(testUserId).items.single().fileId
            val otherUserId = Uuid.random()
            transaction(database) {
                Users.insert {
                    it[id] = otherUserId
                    it[username] = "other-user"
                    it[usernameNormalized] = "other-user"
                    it[email] = "other@test.com"
                    it[emailNormalized] = "other@test.com"
                    it[passwordHash] = testPasswordHash()
                }
            }

            assertFailsWith<NotFoundException> {
                avatarService.restoreAvatar(otherUserId, Uuid.parse(fileId))
            }

            File(uploadDir, url.substringAfterLast("/")).delete()
            assertFailsWith<NotFoundException> {
                avatarService.restoreAvatar(testUserId, Uuid.parse(fileId))
            }
            assertEquals(url, currentAvatarUrl())
        }

    @Test
    fun `history exposes a legacy current avatar without tracked items`() =
        runTest {
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[avatarUrl] = "https://example.com/legacy.jpg"
                }
            }

            val history = avatarService.listAvatarHistory(testUserId)

            assertEquals("https://example.com/legacy.jpg", history.currentAvatarUrl)
            assertTrue(history.items.isEmpty())
        }

    @Test
    fun `old external avatar url is left untouched`() =
        runTest {
            val localFile = File(uploadDir, "shared.jpg").apply { writeBytes(TestImages.jpeg()) }
            transaction(database) {
                Users.update({ Users.id eq testUserId }) {
                    it[avatarUrl] = "https://example.com/shared.jpg"
                }
            }
            val part = imagePart({ ByteReadChannel(TestImages.jpeg()) }) {}

            val url = avatarService.uploadAvatar(testUserId, multipartOf(part))

            assertTrue(localFile.exists())
            assertTrue(File(uploadDir, url.substringAfterLast("/")).exists())
            assertEquals(1, filesRowCount())
        }

    @Test
    fun `concurrent uploads leave one current avatar and valid history`() =
        runTest {
            val input = TestImages.jpeg()
            val uploads =
                (1..8).map {
                    launch {
                        val part = imagePart({ ByteReadChannel(input) }) {}
                        avatarService.uploadAvatar(testUserId, multipartOf(part))
                    }
                }

            uploads.forEach { it.join() }

            val rows = transaction(database) { Files.selectAll().toList() }
            assertEquals(8, rows.size)
            assertEquals(1, rows.count { it[Files.supersededAt] == null })
            assertEquals(8, uploadDir.listFiles()?.count { it.isFile })
            val current = rows.single { it[Files.supersededAt] == null }
            assertEquals("/avatars/${current[Files.storageKey]}", currentAvatarUrl())
        }

    @Test
    fun `old avatar path traversal does not escape the upload directory`() =
        runTest {
            val parentDir = File("test-avatar-root-${Uuid.random()}").apply { mkdirs() }
            val uploads = File(parentDir, "avatars").apply { mkdirs() }
            val outsideFile = File(parentDir, "outside.jpg").apply { writeText("outside") }
            try {
                val service = serviceFor(UploadConfig(uploads.absolutePath, 2 * 1024 * 1024))
                transaction(database) {
                    Users.update({ Users.id eq testUserId }) {
                        it[avatarUrl] = "/avatars/../outside.jpg"
                    }
                }
                val part = imagePart({ ByteReadChannel(TestImages.jpeg()) }) {}

                val url = service.uploadAvatar(testUserId, multipartOf(part))

                assertTrue(outsideFile.exists())
                assertEquals("outside", outsideFile.readText())
                assertTrue(File(uploads, url.substringAfterLast("/")).exists())
            } finally {
                parentDir.deleteRecursively()
            }
        }

    @Test
    fun `missing user removes the newly written file`() =
        runTest {
            val part = imagePart({ ByteReadChannel(TestImages.jpeg()) }) {}
            val missingUser = Uuid.random()

            assertFailsWith<NotFoundException> {
                avatarService.uploadAvatar(missingUser, multipartOf(part))
            }

            assertEquals(0, uploadDir.listFiles()?.size)
            assertEquals(0, filesRowCount())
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

    private fun filesRowCount(): Int = transaction(database) { Files.selectAll().count().toInt() }

    private class RecordingSyncHints : SyncHintRecorder {
        val profileChanges = mutableListOf<Pair<Uuid, Uuid?>>()

        override fun recordTransactionChanged(
            userId: Uuid,
            transactionId: String,
            originSessionId: Uuid?,
        ) = Unit

        override fun recordWatchlistChanged(
            userId: Uuid,
            version: Long,
            originSessionId: Uuid?,
        ) = Unit

        override fun recordProfileChanged(
            userId: Uuid,
            originSessionId: Uuid?,
        ) {
            profileChanges += userId to originSessionId
        }
    }
}
