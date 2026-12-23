package com.yoke.gainful.server.service

import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.server.db.Transactions
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.testPasswordHash
import kotlinx.datetime.TimeZone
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

    @BeforeTest
    fun setup() {
        database = Database.connect("jdbc:h2:mem:test_${Uuid.random()};DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
        transaction(database) {
            SchemaUtils.create(Users, Transactions, UserSessions)
        }

        userService = UserService()

        testUserId = Uuid.random()
        val seededAt = Instant.parse("2026-01-01T00:00:00.123Z").toLocalDateTime(TimeZone.currentSystemDefault())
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
            storedUpdatedAt.toInstant(TimeZone.currentSystemDefault()) >= Instant.parse("2026-01-01T00:00:00.123Z"),
        )
    }

    @Test
    fun `updateProfile updates email`() {
        val updated = userService.updateProfile(testUserId, UpdateProfileRequest(email = "new@test.com"))
        assertEquals("new@test.com", updated.email)
    }

    @Test
    fun `updateProfile with duplicate email throws ConflictException`() {
        // Create another user
        val otherId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = otherId
                it[username] = "other"
                it[usernameNormalized] = "other"
                it[email] = "other@test.com"
                it[emailNormalized] = "other@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }

        assertFailsWith<ConflictException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(email = "other@test.com"))
        }
    }

    @Test
    fun `updateProfile normalizes email and detects normalized duplicates`() {
        val otherId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = otherId
                it[username] = "other"
                it[usernameNormalized] = "other"
                it[email] = "other@test.com"
                it[emailNormalized] = "other@test.com"
                it[passwordHash] = testPasswordHash()
            }
        }

        val updated = userService.updateProfile(testUserId, UpdateProfileRequest(email = "  New@Test.COM  "))
        assertEquals("new@test.com", updated.email)

        assertFailsWith<ConflictException> {
            userService.updateProfile(testUserId, UpdateProfileRequest(email = " OTHER@TEST.COM "))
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
}
