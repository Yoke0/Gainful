package com.yoke.gainful.server.routes

import com.yoke.gainful.api.PutWatchlistRequest
import com.yoke.gainful.api.WATCHLIST
import com.yoke.gainful.server.plugins.UnauthorizedException
import com.yoke.gainful.server.plugins.UserPrincipal
import com.yoke.gainful.server.service.WatchlistService
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import org.koin.ktor.ext.inject

fun Route.watchlistRoutes() {
    val watchlistService by inject<WatchlistService>()

    authenticate("auth-jwt") {
        get(WATCHLIST) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            call.respond(watchlistService.getWatchlist(principal.userId))
        }

        put(WATCHLIST) {
            val principal = call.principal<UserPrincipal>() ?: throw UnauthorizedException("Not authenticated")
            val request = call.receive<PutWatchlistRequest>()
            call.respond(watchlistService.putWatchlist(principal.userId, request))
        }
    }
}
