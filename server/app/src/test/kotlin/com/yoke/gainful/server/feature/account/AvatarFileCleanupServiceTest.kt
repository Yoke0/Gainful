package com.yoke.gainful.server.feature.account

import com.yoke.gainful.server.TestImages
import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.storage.LocalFileStorage
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

class AvatarFileCleanupServiceTest {
    private lateinit var database: Database
    private lateinit var root: File
    private lateinit var service: AvatarFileCleanupService
    private lateinit var userId: Uuid

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Files)
        }
        root = File("test-avatar-cleanup-${Uuid.random()}").apply { mkdirs() }
        service = AvatarFileCleanupService(LocalFileStorage(root.absolutePath))
        userId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "cleanup-user"
                it[usernameNormalized] = "cleanup-user"
                it[email] = "cleanup@test.com"
                it[emailNormalized] = "cleanup@test.com"
                it[passwordHash] = "hash"
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Files, Users)
        }
        root.deleteRecursively()
    }

    @Test
    fun `prunes history beyond the limit and keeps current plus latest history`() =
        runTest {
            val now = Clock.System.now()
            val currentKey = "current.jpg"
            setAvatarUrl(currentKey)
            writeFile(currentKey, now)
            insertFile(currentKey, now, current = true)
            repeat(MAX_AVATAR_HISTORY + 2) { index ->
                val key = "history-$index.jpg"
                writeFile(key, now)
                insertFile(key, now.minus((index + 1).hours), current = false)
            }

            service.cleanup(now, 24.hours)

            val remainingKeys = transaction(database) { Files.selectAll().map { it[Files.storageKey] }.toSet() }
            assertEquals(MAX_AVATAR_HISTORY + 1, remainingKeys.size)
            assertTrue(currentKey in remainingKeys)
            assertTrue("history-0.jpg" in remainingKeys)
            assertTrue("history-${MAX_AVATAR_HISTORY - 1}.jpg" in remainingKeys)
            assertFalse("history-${MAX_AVATAR_HISTORY}.jpg" in remainingKeys)
            assertFalse("history-${MAX_AVATAR_HISTORY + 1}.jpg" in remainingKeys)
            assertEquals(MAX_AVATAR_HISTORY + 1, root.listFiles()?.count { it.isFile })
        }

    @Test
    fun `deletes old unreferenced files but keeps referenced and new files`() =
        runTest {
            val now = Clock.System.now()
            val currentKey = "current.jpg"
            val oldOrphan = "old-orphan.jpg"
            val newOrphan = "new-orphan.jpg"
            setAvatarUrl(currentKey)
            writeFile(currentKey, now)
            insertFile(currentKey, now, current = true)
            writeFile(oldOrphan, now.minus(48.hours))
            writeFile(newOrphan, now)

            service.cleanup(now, 24.hours)

            assertTrue(File(root, currentKey).exists())
            assertFalse(File(root, oldOrphan).exists())
            assertTrue(File(root, newOrphan).exists())
        }

    @Test
    fun `retains history by last used time rather than creation time`() =
        runTest {
            val now = Clock.System.now()
            val currentKey = "current.jpg"
            setAvatarUrl(currentKey)
            writeFile(currentKey, now)
            insertFile(currentKey, now, current = true)
            repeat(MAX_AVATAR_HISTORY + 1) { index ->
                val key = "history-$index.jpg"
                val createdAt = now.minus((index + 1).hours)
                val supersededAt =
                    when (index) {
                        MAX_AVATAR_HISTORY -> now.minus(1.minutes)
                        MAX_AVATAR_HISTORY - 1 -> now.minus(100.hours)
                        else -> createdAt
                    }
                writeFile(key, now)
                insertFile(key, createdAt, current = false, supersededAt = supersededAt)
            }

            service.cleanup(now, 24.hours)

            val remainingKeys = transaction(database) { Files.selectAll().map { it[Files.storageKey] }.toSet() }
            assertTrue("history-${MAX_AVATAR_HISTORY}.jpg" in remainingKeys)
            assertFalse("history-${MAX_AVATAR_HISTORY - 1}.jpg" in remainingKeys)
            assertEquals(MAX_AVATAR_HISTORY + 1, remainingKeys.size)
        }

    @Test
    fun `keeps a legacy avatar referenced only by users avatar url`() =
        runTest {
            val now = Clock.System.now()
            val legacyKey = "legacy.jpg"
            setAvatarUrl(legacyKey)
            writeFile(legacyKey, now.minus(48.hours))

            service.cleanup(now, 24.hours)

            assertTrue(File(root, legacyKey).exists())
        }

    private fun setAvatarUrl(key: String) {
        transaction(database) {
            Users.update({ Users.id eq userId }) {
                it[Users.avatarUrl] = avatarUrl(key)
            }
        }
    }

    private fun insertFile(
        key: String,
        createdAt: Instant,
        current: Boolean,
        supersededAt: Instant? = if (current) null else createdAt,
    ) {
        val ownerId = userId
        transaction(database) {
            Files.insert {
                it[id] = Uuid.random()
                it[Files.userId] = ownerId
                it[purpose] = AVATAR_PURPOSE
                it[storageKey] = key
                it[mimeType] = "image/jpeg"
                it[sizeBytes] = 1
                it[width] = 512
                it[height] = 512
                it[sha256] = "a".repeat(64)
                it[Files.createdAt] = createdAt.toLocalDateTime(TimeZone.UTC)
                it[Files.supersededAt] = supersededAt?.toLocalDateTime(TimeZone.UTC)
            }
        }
    }

    private fun writeFile(key: String, lastModified: Instant) {
        val file = File(root, key)
        file.writeBytes(TestImages.jpeg())
        check(file.setLastModified(lastModified.toEpochMilliseconds()))
    }
}
