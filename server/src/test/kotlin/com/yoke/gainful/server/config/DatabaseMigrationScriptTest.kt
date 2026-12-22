package com.yoke.gainful.server.config

import com.yoke.gainful.server.db.LoginAttempts
import com.yoke.gainful.server.db.UserSessions
import com.yoke.gainful.server.db.Users
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.uuid.Uuid

class DatabaseMigrationScriptTest {
    @Test
    fun `migration scripts create schema and add refresh token version`() {
        val database =
            Database.connect(
                "jdbc:h2:mem:migration_${Uuid.random()};DB_CLOSE_DELAY=-1",
                driver = "org.h2.Driver",
            )

        executeMigration(database, "V1__baseline.sql")
        executeMigration(database, "V2__add_refresh_token_version.sql")
        executeMigration(database, "V3__add_login_attempts.sql")

        val userId = Uuid.random()
        val sessionId = Uuid.random()
        transaction(database) {
            Users.insert {
                it[id] = userId
                it[username] = "migration-user"
                it[email] = "migration@test.com"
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
