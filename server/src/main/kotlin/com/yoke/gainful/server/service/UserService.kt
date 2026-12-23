package com.yoke.gainful.server.service

import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.api.UserResponse
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.ConflictException
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.util.UserValidation
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.neq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.uuid.Uuid

class UserService {
    fun getProfile(userId: Uuid): UserResponse {
        val user: ResultRow? =
            transaction {
                Users.selectAll().where { Users.id eq userId }.singleOrNull()
            }
        if (user == null) throw NotFoundException("User not found")

        return UserResponse(
            id = user[Users.id].toString(),
            username = user[Users.username],
            email = user[Users.email],
            nickname = user[Users.nickname],
            avatarUrl = user[Users.avatarUrl],
            createdAt = user[Users.createdAt].toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds(),
        )
    }

    fun updateProfile(userId: Uuid, request: UpdateProfileRequest): UserResponse {
        val nickname = request.nickname?.let { UserValidation.validateNickname(it) }
        val normalizedEmail = request.email?.let { UserValidation.validateEmail(it) }

        try {
            transaction {
                Users.selectAll().where { Users.id eq userId }.singleOrNull()
                    ?: throw NotFoundException("User not found")

                if (normalizedEmail != null) {
                    val existing: ResultRow? =
                        Users
                            .selectAll()
                            .where {
                                (Users.emailNormalized eq normalizedEmail) and (Users.id neq userId)
                            }.firstOrNull()
                    if (existing != null) throw ConflictException("Email already in use")
                }

                Users.update({ Users.id eq userId }) {
                    if (nickname != null) it[this.nickname] = nickname
                    if (normalizedEmail != null) {
                        it[email] = normalizedEmail
                        it[emailNormalized] = normalizedEmail
                    }
                    it[updatedAt] = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                }
            }
        } catch (cause: ExposedSQLException) {
            if (cause.sqlState == UNIQUE_VIOLATION_SQL_STATE) {
                throw ConflictException("Email already in use")
            }
            throw cause
        }

        return getProfile(userId)
    }

    private companion object {
        const val UNIQUE_VIOLATION_SQL_STATE = "23505"
    }
}
