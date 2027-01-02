package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.infra.config.AdminConfig
import com.yoke.gainful.server.infra.database.Users
import com.yoke.gainful.server.infra.http.ForbiddenException
import com.yoke.gainful.server.infra.http.UserPrincipal
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.uuid.Uuid

data class AdminIdentity(
    val userId: Uuid,
    val sessionId: Uuid,
    val username: String,
    val nickname: String?,
    val emailMasked: String,
)

class AdminGuard(
    private val adminConfig: AdminConfig,
    private val sessionService: SessionService,
) {
    fun authorize(principal: UserPrincipal): AdminIdentity {
        val user =
            transaction {
                Users.selectAll().where { Users.id eq principal.userId }.singleOrNull()
            } ?: throw ForbiddenException("Admin access required")
        val emailNormalized = user[Users.emailNormalized]
        if (user[Users.emailVerifiedAt] == null || emailNormalized !in adminConfig.emails) {
            throw ForbiddenException("Admin access required")
        }
        if (sessionService.findActiveSession(principal.userId, principal.sessionId) == null) {
            throw ForbiddenException("Admin session is not active")
        }
        return AdminIdentity(
            userId = principal.userId,
            sessionId = principal.sessionId,
            username = user[Users.username],
            nickname = user[Users.nickname],
            emailMasked = AdminMasking.maskEmail(user[Users.email]),
        )
    }
}
