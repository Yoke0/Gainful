package com.yoke.gainful.server.service

import com.yoke.gainful.api.PasswordStrength
import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.api.UserResponse
import com.yoke.gainful.server.db.Users
import com.yoke.gainful.server.plugins.NotFoundException
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.util.UserValidation
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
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

        // User timestamps are local wall-clock time (matching createdAt) and are read with the
        // server's current system zone. Registration/security writes must use the same zone.
        return UserResponse(
            id = user[Users.id].toString(),
            username = user[Users.username],
            email = user[Users.email],
            nickname = user[Users.nickname],
            avatarUrl = user[Users.avatarUrl],
            createdAt = user[Users.createdAt].toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds(),
            emailVerifiedAt =
                user[Users.emailVerifiedAt]
                    ?.toInstant(TimeZone.currentSystemDefault())
                    ?.toEpochMilliseconds(),
            passwordUpdatedAt =
                user[Users.passwordUpdatedAt]
                    ?.toInstant(TimeZone.currentSystemDefault())
                    ?.toEpochMilliseconds(),
            passwordStrength =
                user[Users.passwordStrength]?.let { value ->
                    runCatching { PasswordStrength.valueOf(value) }.getOrNull()
                },
        )
    }

    fun updateProfile(userId: Uuid, request: UpdateProfileRequest): UserResponse {
        if (request.email != null) {
            throw ValidationException("Email cannot be updated here")
        }
        val nickname = request.nickname?.let { UserValidation.validateNickname(it) }

        transaction {
            Users.selectAll().where { Users.id eq userId }.singleOrNull()
                ?: throw NotFoundException("User not found")

            Users.update({ Users.id eq userId }) {
                if (nickname != null) it[this.nickname] = nickname
                it[updatedAt] = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            }
        }

        return getProfile(userId)
    }
}
