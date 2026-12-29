package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.server.infra.database.Transactions
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.sync.SyncHintRecorder
import com.yoke.gainful.server.testPasswordHash
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid

class UserServiceTest {
    private lateinit var database: Database
    private lateinit var userService: UserService
    private lateinit var testUserId: Uuid
    private lateinit var syncHints: RecordingSyncHints

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions)
        }

        syncHints = RecordingSyncHints()
        userService = UserService(syncHints)

        testUserId = Uuid.random()
        val seededAt = Instant.parse("2026-01-01T00:00:00.123Z").toLocalDateTime(TimeZoneContext.System.currentTimeZone())
        transaction(database) {
            Users.insert {
                it[id] = testUserId
                it[username] = "testuser"
                it[usernameNormalized] = "testuser"
                it[email] = "test@test.com"
                it[emailNormalized] = "test@test.com"
                it[passwordHash] = testPasswordHash()
                it[createdAt] = seededAt
                it[updatedAt] = seededAt
            }
        }
    }

    @AfterTest
    fun teardown() {
        transaction(database) {
            SchemaUtils.drop(Users, Transactions, UserSessions)
        }
    }

    @Test
    fun `getProfile returns user info`() {
        val profile = userService.getProfile(testUserId)
        assertEquals("testuser", profile.username)
        assertEquals("test@test.com", profile.email)
        assertEquals(1767225600123L, profile.createdAt)
    }

    @Test
    fun `getProfile for non-existent user throws NotFoundException`() {
        assertFailsWith<NotFoundException> {
            userService.getProfile(Uuid.random())
        }
    }

    @Test
    fun `updateProfile updates nickname`() {
        val updated = userService.updateProfile(testUserId, UpdateProfileRequest(nickname = "New Nickname"))
        assertEquals("New Nickname", updated.nickname)
        val storedUpdatedAt = transaction { Users.selectAll().single()[Users.updatedAt] }
        assertTrue(
            storedUpdatedAt.toInstant(
                TimeZoneContext.System.currentTimeZone(),
                TransitionHandler.USE_OFFSET_BEFORE,
            ) >= Instant.parse("2026-01-01T00:00:00.123Z"),
        )
    }

    @Test
    fun `updateProfile records a profile change hint`() {
        val originSessionId = Uuid.random()

        userService.updateProfile(
            userId = testUserId,
            request = UpdateProfileRequest(nickname = "New Nickname"),
            originSessionId = originSessionId,
        )

        val expected: List<Pair<Uuid, Uuid?>> = listOf(testUserId to originSessionId)
        assertEquals(expected, syncHints.profileChanges)
    }

    @Test
    fun `updateProfile rejects email updates`() {
        assertFailsWith<ValidationException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(email = "new@test.com"))
        }
        transaction(database) {
            assertEquals("test@test.com", Users.selectAll().single()[Users.email])
        }
    }

    @Test
    fun `updateProfile validates nickname and email`() {
        assertFailsWith<ValidationException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(nickname = " "))
        }
        assertFailsWith<ValidationException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(nickname = "n".repeat(51)))
        }
        assertFailsWith<ValidationException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(email = "not-an-email"))
        }
        assertFailsWith<ValidationException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(email = "a@b.com".repeat(20)))
        }
    }

    @Test
    fun `updateProfile for non-existent user throws NotFoundException`() {
        assertFailsWith<NotFoundException> {
            userService.updateProfile(Uuid.random(), UpdateProfileRequest(nickname = "Missing"))
        }
    }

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
