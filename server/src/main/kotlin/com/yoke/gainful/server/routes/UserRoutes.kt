package com.yoke.gainful.server.routes

import com.yoke.gainful.api.ApiPaths
import com.yoke.gainful.api.AvatarResponse
import com.yoke.gainful.api.USERS_AVATAR
import com.yoke.gainful.api.USERS_ME
import com.yoke.gainful.api.USERS_SESSIONS
import com.yoke.gainful.api.UpdateProfileRequest
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.UserPrincipal
import com.yoke.gainful.server.plugins.ValidationException
import com.yoke.gainful.server.service.AvatarService
import com.yoke.gainful.server.service.SessionService
import com.yoke.gainful.server.service.UserService
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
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

    authenticate("auth-jwt") {
        get(USERS_ME) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val user = userService.getProfile(principal.userId)
            call.respond(user)
        }

        put(USERS_ME) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<UpdateProfileRequest>()
            val user = userService.updateProfile(principal.userId, request)
            call.respond(user)
        }

        post(USERS_AVATAR) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val multipart = call.receiveMultipart()
            val avatarUrl = avatarService.uploadAvatar(principal.userId, multipart)
            call.respond(AvatarResponse(avatarUrl))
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
            sessionService.revokeSession(principal.userId, sessionId)
            call.respond(mapOf("message" to "Session revoked"))
        }

        delete(USERS_SESSIONS) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            sessionService.revokeSession(principal.userId, principal.sessionId)
            call.respond(mapOf("message" to "Session revoked"))
        }
    }
}
