package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.infra.config.AdminConfig
import com.yoke.gainful.server.infra.database.AdminAuditLogs
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.ValidationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

const val ADMIN_ACTION_LOGIN = "admin.login"
const val ADMIN_ACTION_LOGOUT = "admin.logout"
const val ADMIN_ACTION_USER_VIEWED = "user.viewed"
const val ADMIN_ACTION_SESSION_REVOKED = "session.revoked"
const val ADMIN_ACTION_USER_SESSIONS_REVOKED = "user.sessions_revoked"

class AdminAuditService(
    private val adminConfig: AdminConfig,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    fun requireReason(raw: String?): String {
        val reason = raw?.trim().orEmpty()
        if (reason.isEmpty()) throw ValidationException("Reason is required")
        if (reason.length > MAX_REASON_LENGTH) {
            throw ValidationException("Reason must be at most $MAX_REASON_LENGTH characters")
        }
        return reason
    }

    fun insertAudit(
        actorUserId: Uuid,
        actorUsername: String,
        action: String,
        targetType: String,
        targetId: String?,
        reason: String?,
        sourceIp: String?,
        metadata: String? = null,
    ) {
        AdminAuditLogs.insert {
            it[AdminAuditLogs.actorUserId] = actorUserId
            it[AdminAuditLogs.actorUsername] = actorUsername
            it[AdminAuditLogs.action] = action
            it[AdminAuditLogs.targetType] = targetType
            it[AdminAuditLogs.targetId] = targetId
            it[AdminAuditLogs.reason] = reason
            it[AdminAuditLogs.metadata] = metadata
            it[AdminAuditLogs.sourceIp] = sourceIp
            it[AdminAuditLogs.createdAt] = clock().toLocalDateTime(TimeZone.UTC)
        }
    }

    fun recordInTransaction(
        actor: AdminIdentity,
        action: String,
        targetType: String,
        targetId: String?,
        reason: String?,
        sourceIp: String?,
        metadata: String? = null,
    ) {
        insertAudit(
            actorUserId = actor.userId,
            actorUsername = actor.username,
            action = action,
            targetType = targetType,
            targetId = targetId,
            reason = reason,
            sourceIp = sourceIp,
            metadata = metadata,
        )
    }

    fun recordIfAdmin(
        userId: Uuid,
        action: String,
        targetType: String,
        targetId: String?,
        sourceIp: String?,
    ) {
        transaction {
            val user =
                Users.selectAll().where { Users.id eq userId }.singleOrNull() ?: return@transaction
            if (user[Users.emailVerifiedAt] == null || user[Users.emailNormalized] !in adminConfig.emails) {
                return@transaction
            }
            insertAudit(
                actorUserId = userId,
                actorUsername = user[Users.username],
                action = action,
                targetType = targetType,
                targetId = targetId,
                reason = null,
                sourceIp = sourceIp,
            )
        }
    }

    private companion object {
        const val MAX_REASON_LENGTH = 500
    }
}
