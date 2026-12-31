package com.yoke.gainful.network.eastmoney

/**
 * Native clients call the market data provider directly. Browsers cannot read the provider's
 * cross-origin responses, so they route the same requests through the same-origin app proxy.
 */
internal expect fun marketDataUrl(upstream: String): String
