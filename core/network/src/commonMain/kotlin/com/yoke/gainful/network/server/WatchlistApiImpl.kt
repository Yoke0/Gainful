package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WATCHLIST
import com.yoke.gainful.api.rest.WatchlistResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

internal class WatchlistApiImpl(
    private val client: HttpClient,
) : WatchlistApi {
    override suspend fun getWatchlist(): WatchlistResponse = client.get(WATCHLIST).body()

    override suspend fun putWatchlist(request: PutWatchlistRequest): WatchlistResponse =
        client.put(WATCHLIST) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
}
