package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.QuoteSnapshot
import com.yoke.gainful.model.StockQuote
import com.yoke.gainful.model.StockTrend
import com.yoke.gainful.model.WatchlistEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GetWatchlistUseCaseTest {
    @Test
    fun mergeWatchlist_keepsPersistedOrder() {
        val result =
            mergeWatchlist(
                entries = entries("1.600519", "0.000858", "1.601318"),
                assets = listOf(asset("1.601318", "601318", "中国平安"), asset("1.600519", "600519", "贵州茅台")),
                snapshots = listOf(snapshot("0.000858", "000858", "五粮液")),
                holdingAssetIds = emptySet(),
            )

        assertEquals(listOf("600519", "000858", "601318"), result.map { it.code })
    }

    @Test
    fun mergeWatchlist_usesSnapshotNameAndAssetPinyin() {
        val result =
            mergeWatchlist(
                entries = entries("1.600519"),
                assets = listOf(asset("1.600519", "600519", "贵州茅台", pinYin = "gzmt")),
                snapshots = listOf(snapshot("1.600519", "600519", "贵州茅台")),
                holdingAssetIds = emptySet(),
            )

        assertEquals("gzmt", result.single().pinYin)
        assertTrue(result.single().hasQuote)
        assertEquals(1588.0, result.single().price)
        assertEquals(42L, result.single().lastUpdated)
    }

    @Test
    fun mergeWatchlist_resolvesEntryFromSnapshotOnly() {
        val result =
            mergeWatchlist(
                entries = entries("105.AAPL"),
                assets = emptyList(),
                snapshots = listOf(snapshot("105.AAPL", "AAPL", "苹果")),
                holdingAssetIds = emptySet(),
            )

        val item = result.single()
        assertEquals("AAPL", item.code)
        assertEquals("苹果", item.name)
        assertEquals("", item.pinYin)
        assertTrue(item.hasQuote)
    }

    @Test
    fun mergeWatchlist_keepsAssetWithoutQuote() {
        val result =
            mergeWatchlist(
                entries = entries("1.600519"),
                assets = listOf(asset("1.600519", "600519", "贵州茅台", pinYin = "gzmt")),
                snapshots = emptyList(),
                holdingAssetIds = emptySet(),
            )

        val item = result.single()
        assertEquals("贵州茅台", item.name)
        assertFalse(item.hasQuote)
        assertEquals(0.0, item.price)
    }

    @Test
    fun mergeWatchlist_marksHoldingsByUnifiedCodeOrCode() {
        val result =
            mergeWatchlist(
                entries = entries("1.600519", "1.601318"),
                assets =
                    listOf(
                        asset("1.600519", "600519", "贵州茅台", unifiedCode = "sh600519"),
                        asset("1.601318", "601318", "中国平安", unifiedCode = ""),
                    ),
                snapshots = emptyList(),
                holdingAssetIds = setOf("sh600519", "601318"),
            )

        assertEquals(listOf(true, true), result.map { it.isHolding })
    }

    @Test
    fun mergeWatchlist_dropsUnresolvableIds() {
        val result =
            mergeWatchlist(
                entries = entries("1.600519", "999.XXX"),
                assets = listOf(asset("1.600519", "600519", "贵州茅台")),
                snapshots = emptyList(),
                holdingAssetIds = emptySet(),
            )

        assertEquals(listOf("600519"), result.map { it.code })
    }

    private fun asset(
        quoteId: String,
        code: String,
        name: String,
        pinYin: String = "",
        unifiedCode: String = "",
        innerCode: String = code,
    ) = Asset(
        innerCode = innerCode,
        code = code,
        name = name,
        pinYin = pinYin,
        id = code,
        jys = "",
        classify = "",
        marketType = "",
        typeName = "",
        securityType = "",
        market = 1,
        typeUS = "",
        quoteId = quoteId,
        unifiedCode = unifiedCode,
    )

    private fun entries(vararg quoteIds: String): List<WatchlistEntry> =
        quoteIds.map { WatchlistEntry(it) }

    private fun snapshot(
        quoteId: String,
        code: String,
        name: String,
    ) = QuoteSnapshot(
        quoteId = quoteId,
        code = code,
        name = name,
        quote =
            StockQuote(
                code = code,
                market = 1,
                name = name,
                latestPrice = 1588.0,
                changePercent = 1.19,
                changeAmount = 18.6,
                volume = 0,
                turnover = 0.0,
                amplitude = 0.0,
                turnoverRate = 0.0,
                peDynamic = 0.0,
                pb = 0.0,
                high = 0.0,
                low = 0.0,
                open = 0.0,
                preClose = 1569.4,
                totalMarketCap = 0.0,
                circulatingMarketCap = 0.0,
                industry = "",
            ),
        trends = listOf(StockTrend(time = "09:30", price = 1569.4)),
        lastUpdated = 42L,
    )
}
