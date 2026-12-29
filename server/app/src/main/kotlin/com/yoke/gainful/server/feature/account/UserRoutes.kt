package com.yoke.gainful.server.feature.account

import com.yoke.gainful.api.rest.ApiPaths
import com.yoke.gainful.api.rest.AvatarResponse
import com.yoke.gainful.api.rest.ChangePasswordRequest
import com.yoke.gainful.api.rest.EmailChangeStartRequest
import com.yoke.gainful.api.rest.ResendCodeRequest
import com.yoke.gainful.api.rest.USERS_AVATAR
import com.yoke.gainful.api.rest.USERS_AVATAR_HISTORY
import com.yoke.gainful.api.rest.USERS_ME
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_RESEND
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_START
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_NEW
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_OLD
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_RESEND
import com.yoke.gainful.api.rest.USERS_ME_EMAIL_VERIFY_START
import com.yoke.gainful.api.rest.USERS_ME_PASSWORD
import com.yoke.gainful.api.rest.USERS_SESSIONS
import com.yoke.gainful.api.rest.UpdateProfileRequest
import com.yoke.gainful.api.rest.VerifyCodeRequest
import com.yoke.gainful.server.feature.account.AccountSecurityService
import com.yoke.gainful.server.feature.account.AvatarService
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.feature.account.UserService
import com.yoke.gainful.server.infra.http.AvatarUploadRateLimit
import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.UserPrincipal
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.http.clientIp
import com.yoke.gainful.server.infra.http.parseChallengeId
import com.yoke.gainful.server.infra.http.pathUuid
import com.yoke.gainful.server.infra.http.requestLocale
import com.yoke.gainful.server.sync.SessionRevokeReason
import com.yoke.gainful.server.sync.SyncEventPublisher
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import org.koin.ktor.ext.inject

fun Route.userRoutes() {
    val userService by inject<UserService>()
    val sessionService by inject<SessionService>()
    val avatarService by inject<AvatarService>()
    val accountSecurityService by inject<AccountSecurityService>()
    val syncEvents by inject<SyncEventPublisher>()

    authenticate("auth-jwt") {
        get(USERS_ME) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val user = userService.getProfile(principal.userId)
            call.respond(user)
        }

        put(USERS_ME) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<UpdateProfileRequest>()
            val user =
                userService.updateProfile(
                    userId = principal.userId,
                    request = request,
                    originSessionId = principal.sessionId,
                )
            call.respond(user)
        }

        post(USERS_ME_EMAIL_START) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<EmailChangeStartRequest>()
            val response =
                accountSecurityService.startEmailChange(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    username = principal.username,
                    currentPassword = request.currentPassword,
                    newEmail = request.newEmail,
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(USERS_ME_EMAIL_VERIFY_OLD) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<VerifyCodeRequest>()
            val response =
                accountSecurityService.verifyEmailChangeOld(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(response)
        }

        post(USERS_ME_EMAIL_VERIFY_NEW) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<VerifyCodeRequest>()
            val response =
                accountSecurityService.verifyEmailChangeNew(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(response)
        }

        post(USERS_ME_EMAIL_RESEND) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<ResendCodeRequest>()
            val response =
                accountSecurityService.resendEmailChange(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    challengeId = parseChallengeId(request.challengeId),
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(USERS_ME_EMAIL_VERIFY_START) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val response =
                accountSecurityService.startVerifyCurrentEmail(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(USERS_ME_EMAIL_VERIFY) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<VerifyCodeRequest>()
            val response =
                accountSecurityService.verifyCurrentEmail(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                )
            call.respond(response)
        }

        post(USERS_ME_EMAIL_VERIFY_RESEND) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<ResendCodeRequest>()
            val response =
                accountSecurityService.resendVerifyCurrentEmail(
                    userId = principal.userId,
                    currentSessionId = principal.sessionId,
                    challengeId = parseChallengeId(request.challengeId),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(USERS_ME_PASSWORD) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<ChangePasswordRequest>()
            accountSecurityService.changePassword(
                userId = principal.userId,
                currentSessionId = principal.sessionId,
                username = principal.username,
                currentPassword = request.currentPassword,
                newPassword = request.newPassword,
                ipAddress = call.clientIp(),
                locale = call.requestLocale(),
            )
            call.respond(HttpStatusCode.NoContent)
        }

        rateLimit(AvatarUploadRateLimit) {
            post(USERS_AVATAR) {
                val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
                val multipart = call.receiveMultipart()
                val avatarUrl =
                    avatarService.uploadAvatar(
                        userId = principal.userId,
                        multipart = multipart,
                        originSessionId = principal.sessionId,
                    )
                call.respond(AvatarResponse(avatarUrl))
            }
        }

        get(USERS_AVATAR_HISTORY) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            call.respond(avatarService.listAvatarHistory(principal.userId))
        }

        post("$USERS_AVATAR_HISTORY/{fileId}/restore") {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val fileId = call.pathUuid("fileId", "file id")
            call.respond(
                AvatarResponse(
                    avatarService.restoreAvatar(
                        userId = principal.userId,
                        fileId = fileId,
                        originSessionId = principal.sessionId,
                    ),
                ),
            )
        }

        get(USERS_SESSIONS) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val sessions = sessionService.getSessions(principal.userId, principal.sessionId)
            call.respond(sessions)
        }

        delete(ApiPaths.session("{sessionId}")) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val sessionId = call.pathUuid("sessionId", "session id")
            if (sessionId == principal.sessionId) {
                throw ValidationException("Cannot revoke the current session from the device list")
            }
            val revoked =
                sessionService.revokeSession(
                    principal.userId,
                    sessionId,
                    SessionRevokeReason.USER_REVOKED,
                )
            if (revoked != null) {
                syncEvents.sessionRevoked(principal.userId, revoked.sessionId, SessionRevokeReason.USER_REVOKED)
            }
            call.respond(mapOf("message" to "Session revoked"))
        }

        delete(USERS_SESSIONS) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val revoked =
                sessionService.revokeSession(
                    principal.userId,
                    principal.sessionId,
                    SessionRevokeReason.USER_REVOKED,
                )
            if (revoked != null) {
                syncEvents.sessionRevoked(principal.userId, revoked.sessionId, SessionRevokeReason.USER_REVOKED)
            }
            call.respond(mapOf("message" to "Session revoked"))
        }
    }
}
