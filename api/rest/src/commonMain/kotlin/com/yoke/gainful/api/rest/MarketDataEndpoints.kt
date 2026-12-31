package com.yoke.gainful.api.rest

/**
 * Upstream market-data endpoints shared by native clients and the browser proxy allowlist.
 */
object MarketDataEndpoints {
    const val QUOTE = "https://push2.eastmoney.com/api/qt/stock/get"
    const val BATCH_QUOTES = "https://push2.eastmoney.com/api/qt/ulist.np/get"
    const val TRENDS = "https://push2.eastmoney.com/api/qt/stock/trends/get"
    const val KLINES = "https://push2his.eastmoney.com/api/qt/stock/kline/get"
    const val SEARCH = "https://searchapi.eastmoney.com/api/suggest/get"

    val proxyTargets: Set<String> = setOf(QUOTE, BATCH_QUOTES, TRENDS, KLINES, SEARCH)
}
