package com.yoke.gainful.server.app

import com.yoke.gainful.api.push.v1.PushCloseCodes
import com.yoke.gainful.api.push.v1.PushProtocol
import com.yoke.gainful.server.feature.account.SessionService
import com.yoke.gainful.server.infra.http.UserPrincipal
import com.yoke.gainful.server.infra.http.WEB_COOKIE_AUTH
import com.yoke.gainful.server.sync.SyncPushHandler
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.close
import org.koin.ktor.ext.inject

fun Route.syncRoutes() {
    val syncPushHandler by inject<SyncPushHandler>()
    val sessionService by inject<SessionService>()

    authenticate("auth-jwt", WEB_COOKIE_AUTH) {
        webSocket(PushProtocol.EVENTS_PATH, protocol = PushProtocol.SUBPROTOCOL) {
            val principal = call.principal<UserPrincipal>()
            if (principal == null) {
                close(CloseReason(PushCloseCodes.SESSION_INVALID.toShort(), "Session invalid"))
                return@webSocket
            }
            val activeSession = sessionService.findActiveSession(principal.userId, principal.sessionId)
            if (activeSession == null) {
                close(CloseReason(PushCloseCodes.SESSION_INVALID.toShort(), "Session invalid"))
                return@webSocket
            }
            syncPushHandler.handle(this, principal.userId, principal.sessionId, activeSession.expiresAt)
        }
    }
}
