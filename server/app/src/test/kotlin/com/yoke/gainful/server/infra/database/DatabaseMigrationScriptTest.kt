package com.yoke.gainful.server.infra.database

import com.yoke.gainful.server.infra.database.AdminAuditLogs
import com.yoke.gainful.server.infra.database.EmailOutbox
import com.yoke.gainful.server.infra.database.EmailVerificationChallenges
import com.yoke.gainful.server.infra.database.Files
import com.yoke.gainful.server.infra.database.LoginAttempts
import com.yoke.gainful.server.infra.database.PasswordResetTickets
import com.yoke.gainful.server.infra.database.RegistrationIntents
import com.yoke.gainful.server.infra.database.UserSessions
import com.yoke.gainful.server.infra.database.UserWatchlists
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.migration.UserNormalizationBackfill
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.uuid.Uuid

class DatabaseMigrationScriptTest {
    private var databaseUrl: String = ""

    @Test
    fun `migration scripts create schema and add refresh token version`() {
        val database = newDatabase()
        migrateToLatest(database)

        val userId = Uuid.random()
        val sessionId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "migration-user"
                it[usernameNormalized] = "migration-user"
                it[email] = "migration@test.com"
                it[emailNormalized] = "migration@test.com"
                it[passwordHash] = "hash"
            }
            UserSessions.insert {
                it[id] = sessionId
                it[UserSessions.userId] = userId
            }
            LoginAttempts.insert {
                it[scope] = "login_ip"
                it[key] = "127.0.0.1"
                it[windowStartedAt] = Clock.System.now().toLocalDateTime(TimeZone.UTC)
                it[failureCount] = 1
            }
        }

        transaction(database) {
            val session = UserSessions.selectAll().single()
            assertEquals(sessionId, session[UserSessions.id])
            assertEquals(1, session[UserSessions.refreshTokenVersion])
            assertEquals(1, LoginAttempts.selectAll().single()[LoginAttempts.failureCount])
        }
    }

    @Test
    fun `migration scripts create the files table`() {
        val database = newDatabase()
        migrateToLatest(database)

        transaction(database) {
            assertEquals(0, Files.selectAll().count())
        }
    }

    @Test
    fun `migration scripts create the admin audit table`() {
        val database = newDatabase()
        migrateToLatest(database)

        transaction(database) {
            assertEquals(0, AdminAuditLogs.selectAll().count().toInt())
            AdminAuditLogs.insert {
                it[actorUserId] = null
                it[actorUsername] = "admin"
                it[action] = "admin.login"
                it[targetType] = "admin"
                it[targetId] = "system"
                it[reason] = null
                it[metadata] = null
                it[sourceIp] = "127.0.0.1"
            }
            val row = AdminAuditLogs.selectAll().single()
            assertNotNull(row[AdminAuditLogs.id])
            assertEquals("admin.login", row[AdminAuditLogs.action])
        }
    }

    @Test
    fun `V5 backfills normalized columns and normalizes existing emails`() {
        val database = newDatabase()
        executeBaseMigrations(database)

        val aliceId = Uuid.random()
        val bobId = Uuid.random()
        transaction(database) {
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('$aliceId' AS UUID), 'Alice', ' Alice@Example.COM ', 'hash')",
            )
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('$bobId' AS UUID), '张三', 'bob@example.com', 'hash')",
            )
        }

        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V10__account_verification.sql")

        transaction(database) {
            val alice = Users.selectAll().where { Users.id eq aliceId }.single()
            assertEquals("Alice", alice[Users.username])
            assertEquals("alice", alice[Users.usernameNormalized])
            assertEquals("alice@example.com", alice[Users.email])
            assertEquals("alice@example.com", alice[Users.emailNormalized])

            val bob = Users.selectAll().where { Users.id eq bobId }.single()
            assertEquals("张三", bob[Users.username])
            assertEquals("张三", bob[Users.usernameNormalized])
            assertEquals("bob@example.com", bob[Users.email])
        }

        assertFailsWith<Exception> {
            transaction(database) {
                Users.insert {
                    it[id] = Uuid.random()
                    it[username] = "alice"
                    it[usernameNormalized] = "alice"
                    it[email] = "another@example.com"
                    it[emailNormalized] = "another@example.com"
                    it[passwordHash] = "hash"
                }
            }
        }
    }

    @Test
    fun `V5 detects normalized username conflicts`() {
        val database = newDatabase()
        executeBaseMigrations(database)

        transaction(database) {
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), 'Alice', 'alice1@example.com', 'hash')",
            )
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), 'alice', 'alice2@example.com', 'hash')",
            )
        }

        val failure =
            assertFailsWith<IllegalStateException> {
                executeMigration(database, "V4__add_normalized_user_columns.sql")
                runV5()
            }
        assertTrue(failure.message.orEmpty().contains("duplicate normalized usernames"))
        assertTrue(failure.message.orEmpty().contains("'alice'"))
    }

    @Test
    fun `V8 adds nullable session device columns without backfilling`() {
        val database = newDatabase()
        executeBaseMigrations(database)
        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V7__backfill_nickname.sql")

        val userId = Uuid.random()
        val sessionId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "device-migration-user"
                it[usernameNormalized] = "device-migration-user"
                it[email] = "device-migration@test.com"
                it[emailNormalized] = "device-migration@test.com"
                it[passwordHash] = "hash"
            }
            UserSessions.insert {
                it[id] = sessionId
                it[UserSessions.userId] = userId
                it[UserSessions.deviceInfo] = "Legacy UA"
            }
        }

        executeMigration(database, "V8__add_session_device_columns.sql")
        executeMigration(database, "V9__add_session_last_active.sql")
        executeMigration(database, "V10__account_verification.sql")

        transaction(database) {
            val session = UserSessions.selectAll().single()
            assertEquals("Legacy UA", session[UserSessions.deviceInfo])
            assertNull(session[UserSessions.devicePlatform])
            assertNull(session[UserSessions.deviceModel])
            assertNull(session[UserSessions.deviceOsVersion])
            assertNull(session[UserSessions.deviceAppVersion])
            assertNull(session[UserSessions.deviceInstallationId])
        }
    }

    @Test
    fun `V9 backfills session last active time from created time`() {
        val database = newDatabase()
        executeBaseMigrations(database)
        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V7__backfill_nickname.sql")
        executeMigration(database, "V8__add_session_device_columns.sql")

        val userId = Uuid.random()
        val sessionId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "last-active-migration-user"
                it[usernameNormalized] = "last-active-migration-user"
                it[email] = "last-active-migration@test.com"
                it[emailNormalized] = "last-active-migration@test.com"
                it[passwordHash] = "hash"
            }
            UserSessions.insert {
                it[id] = sessionId
                it[UserSessions.userId] = userId
            }
        }

        executeMigration(database, "V9__add_session_last_active.sql")

        transaction(database) {
            val session = UserSessions.selectAll().single()
            assertNotNull(session[UserSessions.lastActiveAt])
            assertEquals(session[UserSessions.createdAt], session[UserSessions.lastActiveAt])
        }
    }

    @Test
    fun `V5 detects normalized email conflicts`() {
        val database = newDatabase()
        executeBaseMigrations(database)

        transaction(database) {
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), 'UserOne', 'Test@Example.com', 'hash')",
            )
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), 'UserTwo', 'test@example.com', 'hash')",
            )
        }

        val failure =
            assertFailsWith<IllegalStateException> {
                executeMigration(database, "V4__add_normalized_user_columns.sql")
                runV5()
            }
        assertTrue(failure.message.orEmpty().contains("duplicate normalized emails"))
        assertTrue(failure.message.orEmpty().contains("'test@example.com'"))
    }

    @Test
    fun `V12 creates one watchlist row per user`() {
        val database = newDatabase()
        migrateToLatest(database)

        val userId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "watchlist-migration"
                it[usernameNormalized] = "watchlist-migration"
                it[email] = "watchlist-migration@test.com"
                it[emailNormalized] = "watchlist-migration@test.com"
                it[passwordHash] = "hash"
            }
            UserWatchlists.insert {
                it[UserWatchlists.userId] = userId
                it[UserWatchlists.version] = 0L
                it[UserWatchlists.items] = "[]"
            }
        }

        transaction(database) {
            assertEquals(1L, UserWatchlists.selectAll().count())
        }
        assertFailsWith<Exception> {
            transaction(database) {
                UserWatchlists.insert {
                    it[UserWatchlists.userId] = userId
                    it[UserWatchlists.version] = 0L
                    it[UserWatchlists.items] = "[]"
                }
            }
        }
    }

    @Test
    fun `V5 trims all whitespace when detecting username conflicts`() {
        val database = newDatabase()
        executeBaseMigrations(database)

        transaction(database) {
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), ' alice\t ', 'tab1@example.com', 'hash')",
            )
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('${Uuid.random()}' AS UUID), 'Alice', 'tab2@example.com', 'hash')",
            )
        }

        val failure =
            assertFailsWith<IllegalStateException> {
                executeMigration(database, "V4__add_normalized_user_columns.sql")
                runV5()
            }
        assertTrue(failure.message.orEmpty().contains("duplicate normalized usernames"))
        assertTrue(failure.message.orEmpty().contains("'alice'"))
    }

    @Test
    fun `V5 uses application Unicode normalization and widened columns`() {
        val database = newDatabase()
        executeBaseMigrations(database)

        val userId = Uuid.random()
        val username = "\u0130".repeat(50)
        val email = "\u0130".repeat(50) + "@example.com"
        transaction(database) {
            exec(
                "INSERT INTO users (id, username, email, password_hash) " +
                    "VALUES (CAST('$userId' AS UUID), '$username', '$email', 'hash')",
            )
        }

        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V10__account_verification.sql")

        transaction(database) {
            val user = Users.selectAll().where { Users.id eq userId }.single()
            assertEquals(username, user[Users.username])
            assertEquals("i\u0307".repeat(50), user[Users.usernameNormalized])
            assertEquals("i\u0307".repeat(50) + "@example.com", user[Users.email])
            assertEquals("i\u0307".repeat(50) + "@example.com", user[Users.emailNormalized])
        }
    }

    @Test
    fun `V7 backfills missing nicknames without overwriting existing values`() {
        val database = newDatabase()
        executeBaseMigrations(database)
        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")

        val missingId = Uuid.random()
        val blankId = Uuid.random()
        val whitespaceId = Uuid.random()
        val existingId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = missingId
                it[username] = "missing-nickname"
                it[usernameNormalized] = "missing-nickname"
                it[email] = "missing@test.com"
                it[emailNormalized] = "missing@test.com"
                it[passwordHash] = "hash"
                it[nickname] = null
            }
            Users.insert {
                it[id] = blankId
                it[username] = "blank-nickname"
                it[usernameNormalized] = "blank-nickname"
                it[email] = "blank@test.com"
                it[emailNormalized] = "blank@test.com"
                it[passwordHash] = "hash"
                it[nickname] = "   "
            }
            Users.insert {
                it[id] = whitespaceId
                it[username] = "whitespace-nickname"
                it[usernameNormalized] = "whitespace-nickname"
                it[email] = "whitespace@test.com"
                it[emailNormalized] = "whitespace@test.com"
                it[passwordHash] = "hash"
                it[nickname] = " \t\n "
            }
            Users.insert {
                it[id] = existingId
                it[username] = "existing-nickname"
                it[usernameNormalized] = "existing-nickname"
                it[email] = "existing@test.com"
                it[emailNormalized] = "existing@test.com"
                it[passwordHash] = "hash"
                it[nickname] = "Custom Name"
            }
        }

        executeMigration(database, "V7__backfill_nickname.sql")
        executeMigration(database, "V10__account_verification.sql")

        transaction(database) {
            assertEquals("missing-nickname", Users.selectAll().where { Users.id eq missingId }.single()[Users.nickname])
            assertEquals("blank-nickname", Users.selectAll().where { Users.id eq blankId }.single()[Users.nickname])
            assertEquals(
                "whitespace-nickname",
                Users.selectAll().where { Users.id eq whitespaceId }.single()[Users.nickname],
            )
            assertEquals("Custom Name", Users.selectAll().where { Users.id eq existingId }.single()[Users.nickname])
        }
    }

    @Test
    fun `V10 adds account verification tables and backfills password timestamp`() {
        val database = newDatabase()
        executeBaseMigrations(database)
        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V7__backfill_nickname.sql")
        executeMigration(database, "V8__add_session_device_columns.sql")
        executeMigration(database, "V9__add_session_last_active.sql")

        val userId = Uuid.random()
        transaction(database) {
            exec(
                "INSERT INTO users (id, username, username_normalized, email, email_normalized, password_hash) " +
                    "VALUES (CAST('$userId' AS UUID), 'verify-user', 'verify-user', 'verify@test.com', 'verify@test.com', 'hash')",
            )
        }

        executeMigration(database, "V10__account_verification.sql")

        transaction(database) {
            val user = Users.selectAll().where { Users.id eq userId }.single()
            assertNull(user[Users.emailVerifiedAt])
            assertNotNull(user[Users.passwordUpdatedAt])
            assertEquals(user[Users.createdAt], user[Users.passwordUpdatedAt])
            assertNull(user[Users.passwordStrength])
            assertEquals(0, RegistrationIntents.selectAll().count().toInt())
            assertEquals(0, EmailVerificationChallenges.selectAll().count().toInt())
            assertEquals(0, PasswordResetTickets.selectAll().count().toInt())
            assertEquals(0, EmailOutbox.selectAll().count().toInt())
        }
    }

    private fun newDatabase(): Database {
        databaseUrl = "jdbc:h2:mem:migration_${Uuid.random()};DB_CLOSE_DELAY=-1"
        return Database.connect(databaseUrl, driver = "org.h2.Driver", user = "sa", password = "")
    }

    private fun executeBaseMigrations(database: Database) {
        executeMigration(database, "V1__baseline.sql")
        executeMigration(database, "V2__add_refresh_token_version.sql")
        executeMigration(database, "V3__add_login_attempts.sql")
    }

    private fun migrateToLatest(database: Database) {
        executeBaseMigrations(database)
        executeMigration(database, "V4__add_normalized_user_columns.sql")
        runV5()
        executeMigration(database, "V6__enforce_normalized_user_constraints.sql")
        executeMigration(database, "V7__backfill_nickname.sql")
        executeMigration(database, "V8__add_session_device_columns.sql")
        executeMigration(database, "V9__add_session_last_active.sql")
        executeMigration(database, "V10__account_verification.sql")
        executeMigration(database, "V11__verification_resend_limit.sql")
        executeMigration(database, "V12__add_watchlist.sql")
        executeMigration(database, "V13__add_sync_outbox.sql")
        executeMigration(database, "V14__add_files.sql")
        executeMigration(database, "V15__add_admin_audit_logs.sql")
    }

    private fun runV5() {
        DriverManager.getConnection(databaseUrl, "sa", "").use { connection ->
            connection.autoCommit = false
            try {
                UserNormalizationBackfill.migrate(connection)
                connection.commit()
            } catch (cause: Exception) {
                connection.rollback()
                throw cause
            }
        }
    }

    private fun executeMigration(database: Database, name: String) {
        val sql =
            checkNotNull(javaClass.classLoader.getResource("db/migration/$name")) {
                "Missing migration script: $name"
            }.readText()
        val statements =
            sql
                .lineSequence()
                .filterNot { it.trim().startsWith("--") }
                .joinToString("\n")
                .split(";")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        transaction(database) {
            statements.forEach { exec(it) }
        }
    }
}
