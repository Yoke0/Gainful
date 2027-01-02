package com.yoke.gainful.server.feature.admin

import com.yoke.gainful.server.infra.http.UnauthorizedException
import com.yoke.gainful.server.infra.http.UserPrincipal
import com.yoke.gainful.server.infra.http.ValidationException
import com.yoke.gainful.server.infra.http.WEB_COOKIE_AUTH
import com.yoke.gainful.server.infra.http.clientIp
import com.yoke.gainful.server.infra.http.pathUuid
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject

fun Route.adminRoutes() {
    val guard by inject<AdminGuard>()
    val adminService by inject<AdminService>()

    route("/api/admin") {
        authenticate("auth-jwt", WEB_COOKIE_AUTH) {
            get("/me") {
                val actor = call.adminIdentity(guard)
                call.respond(
                    AdminMeResponse(
                        id = actor.userId.toString(),
                        username = actor.username,
                        nickname = actor.nickname,
                        emailMasked = actor.emailMasked,
                    ),
                )
            }

            get("/overview") {
                call.adminIdentity(guard)
                call.respond(adminService.overview())
            }

            get("/users") {
                call.adminIdentity(guard)
                call.respond(
                    adminService.listUsers(
                        filters =
                            AdminUserFilters(
                                q = call.queryParam("q"),
                                verified = call.queryParam("verified") ?: "all",
                                active = call.queryParam("active") ?: "all",
                            ),
                        paging = call.pageRequest(),
                    ),
                )
            }

            get("/users/{userId}") {
                val actor = call.adminIdentity(guard)
                val userId = call.pathUuid("userId", "user id")
                call.respond(adminService.userDetail(actor, userId, call.clientIp()))
            }

            get("/sessions") {
                val actor = call.adminIdentity(guard)
                call.respond(
                    adminService.listSessions(
                        actor = actor,
                        filters =
                            AdminSessionFilters(
                                q = call.queryParam("q"),
                                status = call.queryParam("status") ?: "all",
                                platform = call.queryParam("platform") ?: "all",
                            ),
                        paging = call.pageRequest(),
                    ),
                )
            }

            post("/sessions/{sessionId}/revoke") {
                val actor = call.adminIdentity(guard)
                val sessionId = call.pathUuid("sessionId", "session id")
                val request = call.receive<AdminRevokeRequest>()
                adminService.revokeSession(actor, sessionId, request.reason, call.clientIp())
                call.respond(HttpStatusCode.NoContent)
            }

            post("/users/{userId}/sessions/revoke-all") {
                val actor = call.adminIdentity(guard)
                val userId = call.pathUuid("userId", "user id")
                val request = call.receive<AdminRevokeRequest>()
                val result = adminService.revokeAllUserSessions(actor, userId, request.reason, call.clientIp())
                call.respond(result)
            }

            get("/transactions/summary") {
                call.adminIdentity(guard)
                call.respond(adminService.transactionSummary())
            }

            get("/email-outbox") {
                call.adminIdentity(guard)
                call.respond(
                    adminService.listEmailOutbox(
                        filters =
                            AdminEmailFilters(
                                q = call.queryParam("q"),
                                status = call.queryParam("status") ?: "all",
                            ),
                        paging = call.pageRequest(),
                    ),
                )
            }

            get("/audit") {
                call.adminIdentity(guard)
                call.respond(
                    adminService.listAudit(
                        filters =
                            AdminAuditFilters(
                                q = call.queryParam("q"),
                                category = call.queryParam("category") ?: "all",
                                action = call.queryParam("action"),
                            ),
                        paging = call.pageRequest(),
                    ),
                )
            }

            get("/system") {
                call.adminIdentity(guard)
                call.respond(adminService.system())
            }
        }
    }
}

private fun ApplicationCall.adminIdentity(guard: AdminGuard): AdminIdentity {
    val principal = principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
    return guard.authorize(principal)
}

private fun ApplicationCall.queryParam(name: String): String? =
    request.queryParameters[name]?.trim()?.takeIf { it.isNotEmpty() }

private fun ApplicationCall.pageRequest(): AdminPageRequest {
    val pageRaw = queryParam("page")
    val page =
        pageRaw?.let { raw ->
            raw.toIntOrNull() ?: throw ValidationException("page must be an integer")
        } ?: AdminPageRequest.DEFAULT_PAGE
    val pageSizeRaw = queryParam("pageSize")
    val pageSize =
        pageSizeRaw?.let { raw ->
            raw.toIntOrNull() ?: throw ValidationException("pageSize must be an integer")
        } ?: AdminPageRequest.DEFAULT_PAGE_SIZE
    return AdminPageRequest(page = page, pageSize = pageSize)
}
