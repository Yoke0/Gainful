package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.PasswordStrength
import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.api.rest.UserResponse
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.NotFoundException
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.util.UserValidation
import com.yoke.gainful.server.sync.NoOpSyncHintRecorder
import com.yoke.gainful.server.sync.SyncHintRecorder
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import kotlin.time.Clock
import kotlin.uuid.Uuid

class UserService(
    private val syncHints: SyncHintRecorder = NoOpSyncHintRecorder,
) {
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
            createdAt =
                user[Users.createdAt].toInstant(
                    TimeZoneContext.System.currentTimeZone(),
                    TransitionHandler.USE_OFFSET_BEFORE,
                ).toEpochMilliseconds(),
            emailVerifiedAt =
                user[Users.emailVerifiedAt]
                    ?.toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
                    ?.toEpochMilliseconds(),
            passwordUpdatedAt =
                user[Users.passwordUpdatedAt]
                    ?.toInstant(TimeZoneContext.System.currentTimeZone(), TransitionHandler.USE_OFFSET_BEFORE)
                    ?.toEpochMilliseconds(),
            passwordStrength =
                user[Users.passwordStrength]?.let { value ->
                    runCatching { PasswordStrength.valueOf(value) }.getOrNull()
                },
        )
    }

    fun updateProfile(
        userId: Uuid,
        request: UpdateProfileRequest,
        originSessionId: Uuid? = null,
    ): UserResponse {
        if (request.email != null) {
            throw ValidationException("Email cannot be updated here")
        }
        val nickname = request.nickname?.let { UserValidation.validateNickname(it) }

        transaction {
            if (Users.selectAll().where { Users.id eq userId }.singleOrNull() == null) {
                throw NotFoundException("User not found")
            }

            Users.update({ Users.id eq userId }) {
                if (nickname != null) it[this.nickname] = nickname
                it[updatedAt] = Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone())
            }
            if (nickname != null) {
                syncHints.recordProfileChanged(userId, originSessionId)
            }
        }

        return getProfile(userId)
    }
}
