package com.yoke.gainful.network.eastmoney

import com.yoke.gainful.api.rest.MARKET_PROXY
import com.yoke.gainful.common.serverBaseUrl
import io.ktor.http.encodeURLParameter

internal actual fun marketDataUrl(upstream: String): String =
    "${serverBaseUrl().trimEnd('/')}$MARKET_PROXY?target=${upstream.encodeURLParameter()}"
