package com.yoke.gainful.network.server

import com.yoke.gainful.api.PutWatchlistRequest
import com.yoke.gainful.api.WatchlistResponse

interface WatchlistApi {
    suspend fun getWatchlist(): WatchlistResponse

    suspend fun putWatchlist(request: PutWatchlistRequest): WatchlistResponse
}
