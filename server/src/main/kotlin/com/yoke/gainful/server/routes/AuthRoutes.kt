package com.yoke.gainful.server.routes

import com.yoke.gainful.api.AUTH_LOGIN
import com.yoke.gainful.api.AUTH_PASSWORD_FORGOT
import com.yoke.gainful.api.AUTH_PASSWORD_RESET
import com.yoke.gainful.api.AUTH_PASSWORD_RESET_RESEND
import com.yoke.gainful.api.AUTH_PASSWORD_RESET_VERIFY
import com.yoke.gainful.api.AUTH_REFRESH
import com.yoke.gainful.api.AUTH_REGISTER
import com.yoke.gainful.api.AUTH_REGISTER_RESEND
import com.yoke.gainful.api.AUTH_REGISTER_START
import com.yoke.gainful.api.AUTH_REGISTER_VERIFY
import com.yoke.gainful.api.ForgotPasswordRequest
import com.yoke.gainful.api.LoginRequest
import com.yoke.gainful.api.PasswordResetRequest
import com.yoke.gainful.api.RefreshTokenRequest
import com.yoke.gainful.api.RegisterStartRequest
import com.yoke.gainful.api.ResendCodeRequest
import com.yoke.gainful.api.VerifyCodeRequest
import com.yoke.gainful.server.plugins.AuthPasswordResetRateLimit
import com.yoke.gainful.server.plugins.AuthRefreshRateLimit
import com.yoke.gainful.server.plugins.AuthRegisterRateLimit
import com.yoke.gainful.server.plugins.AuthVerificationRateLimit
import com.yoke.gainful.server.plugins.ClientUpdateRequiredException
import com.yoke.gainful.server.plugins.clientIp
import com.yoke.gainful.server.service.AuthService
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.receive
import io.ktor.server.request.userAgent
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import org.koin.ktor.ext.inject

fun Route.authRoutes() {
    val authService by inject<AuthService>()

    // Legacy clients must update; accepting this endpoint would bypass email verification.
    post(AUTH_REGISTER) {
        throw ClientUpdateRequiredException("Registration requires an app update")
    }

    rateLimit(AuthRegisterRateLimit) {
        post(AUTH_REGISTER_START) {
            val request = call.receive<RegisterStartRequest>()
            val response =
                authService.registerStart(
                    username = request.username,
                    email = request.email,
                    password = request.password,
                    device = request.device,
                    userAgent = call.request.userAgent(),
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }
    }

    rateLimit(AuthVerificationRateLimit) {
        post(AUTH_REGISTER_VERIFY) {
            val request = call.receive<VerifyCodeRequest>()
            val response =
                authService.registerVerify(
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                )
            call.respond(HttpStatusCode.Created, response)
        }

        post(AUTH_REGISTER_RESEND) {
            val request = call.receive<ResendCodeRequest>()
            val response =
                authService.registerResend(
                    challengeId = parseChallengeId(request.challengeId),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(AUTH_PASSWORD_RESET_VERIFY) {
            val request = call.receive<VerifyCodeRequest>()
            val response =
                authService.verifyPasswordReset(
                    challengeId = parseChallengeId(request.challengeId),
                    code = request.code,
                )
            call.respond(response)
        }

        post(AUTH_PASSWORD_RESET) {
            val request = call.receive<PasswordResetRequest>()
            authService.resetPassword(
                ticketId = parseResetTicket(request.resetTicket),
                newPassword = request.newPassword,
                locale = call.requestLocale(),
            )
            call.respond(HttpStatusCode.NoContent)
        }
    }

    rateLimit(AuthPasswordResetRateLimit) {
        post(AUTH_PASSWORD_FORGOT) {
            val request = call.receive<ForgotPasswordRequest>()
            val response =
                authService.forgotPassword(
                    email = request.email,
                    ipAddress = call.clientIp(),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }

        post(AUTH_PASSWORD_RESET_RESEND) {
            val request = call.receive<ResendCodeRequest>()
            val response =
                authService.resendPasswordReset(
                    challengeId = parseChallengeId(request.challengeId),
                    locale = call.requestLocale(),
                )
            call.respond(HttpStatusCode.Accepted, response)
        }
    }

    post(AUTH_LOGIN) {
        val request = call.receive<LoginRequest>()
        val userAgent = call.request.userAgent()
        val ipAddress = call.clientIp()

        val response =
            authService.login(
                identifier = request.username,
                password = request.password,
                device = request.device,
                userAgent = userAgent,
                ipAddress = ipAddress,
            )
        call.respond(response)
    }

    rateLimit(AuthRefreshRateLimit) {
        post(AUTH_REFRESH) {
            val request = call.receive<RefreshTokenRequest>()
            val response = authService.refreshAccessToken(request.refreshToken)
            call.respond(response)
        }
    }
}
