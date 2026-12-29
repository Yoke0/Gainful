package com.yoke.gainful.network.server

import com.yoke.gainful.api.rest.PutWatchlistRequest
import com.yoke.gainful.api.rest.WatchlistResponse

interface WatchlistApi {
    suspend fun getWatchlist(): WatchlistResponse

    suspend fun putWatchlist(request: PutWatchlistRequest): WatchlistResponse
}
