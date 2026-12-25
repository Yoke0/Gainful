package com.yoke.gainful.domain.usecase.watchlist

import com.yoke.gainful.data.repository.AssetRepository
import com.yoke.gainful.data.repository.WatchlistRepository
import com.yoke.gainful.model.Asset
import com.yoke.gainful.model.WatchlistAddResult
import com.yoke.gainful.model.WatchlistEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AddToWatchlistUseCaseTest {
    @Test
    fun invoke_persistsAssetBeforeAddingMembership() =
        runTest {
            val events = mutableListOf<String>()
            val assets = FakeAssetRepository(events)
            val watchlist = FakeWatchlistRepository(events)

            AddToWatchlistUseCase(watchlist, assets)(asset())

            assertEquals(listOf("asset", "add:1.600519"), events)
            assertEquals(asset(), assets.inserted.single())
        }

    @Test
    fun invoke_keepsCompleteCachedMetadataForExistingQuote() =
        runTest {
            val events = mutableListOf<String>()
            val existing = asset().copy(jys = "上海证券交易所", classify = "A股", typeName = "股票")
            val incompleteSearchResult = existing.copy(pinYin = "", unifiedCode = "", jys = "", classify = "", typeName = "")
            val assets = FakeAssetRepository(events, existingAsset = existing)

            AddToWatchlistUseCase(FakeWatchlistRepository(events), assets)(incompleteSearchResult)

            assertEquals(listOf("add:1.600519"), events)
            assertTrue(assets.inserted.isEmpty())
            assertEquals(existing, assets.getAssetByInnerCode(existing.innerCode))
        }

    @Test
    fun invoke_insertsReplacementWhenCachedQuoteIdDiffers() =
        runTest {
            val events = mutableListOf<String>()
            val requested = asset()
            val assets = FakeAssetRepository(events, existingAsset = requested.copy(quoteId = "old.quote"))

            AddToWatchlistUseCase(FakeWatchlistRepository(events), assets)(requested)

            assertEquals(listOf("asset", "add:1.600519"), events)
            assertEquals(requested, assets.inserted.single())
        }

    @Test
    fun invoke_doesNotAddInvisibleEntryWhenAssetPersistenceFails() =
        runTest {
            val events = mutableListOf<String>()
            val assets = FakeAssetRepository(events, IllegalStateException("disk unavailable"))
            val watchlist = FakeWatchlistRepository(events)

            assertFailsWith<IllegalStateException> {
                AddToWatchlistUseCase(watchlist, assets)(asset())
            }
            assertEquals(listOf("asset"), events)
        }

    @Test
    fun invoke_propagatesCancellationWithoutAddingMembership() =
        runTest {
            val events = mutableListOf<String>()
            val assets = FakeAssetRepository(events, CancellationException("cancelled"))

            assertFailsWith<CancellationException> {
                AddToWatchlistUseCase(FakeWatchlistRepository(events), assets)(asset())
            }
            assertEquals(listOf("asset"), events)
        }

    @Test
    fun invoke_ignoresAssetWithoutQuoteId() =
        runTest {
            val events = mutableListOf<String>()

            AddToWatchlistUseCase(FakeWatchlistRepository(events), FakeAssetRepository(events))(asset().copy(quoteId = " "))

            assertTrue(events.isEmpty())
        }

    private class FakeWatchlistRepository(private val events: MutableList<String>) : WatchlistRepository {
        override val entries: Flow<List<WatchlistEntry>> = flowOf(emptyList())

        override suspend fun add(quoteId: String): WatchlistAddResult {
            events += "add:$quoteId"
            return WatchlistAddResult.Added
        }

        override suspend fun remove(quoteId: String) = error("unused")

        override suspend fun setOrder(quoteIds: List<String>) = error("unused")
    }

    private class FakeAssetRepository(
        private val events: MutableList<String>,
        private val failure: Exception? = null,
        private val existingAsset: Asset? = null,
    ) : AssetRepository {
        val inserted = mutableListOf<Asset>()

        override suspend fun insertAsset(asset: Asset) {
            events += "asset"
            failure?.let { throw it }
            inserted += asset
        }

        override fun getAssets(): Flow<List<Asset>> = flowOf(emptyList())

        override suspend fun getAssetByInnerCode(innerCode: String): Asset? = existingAsset?.takeIf { it.innerCode == innerCode }

        override suspend fun searchAssets(keyword: String): List<Asset> = error("unused")

        override suspend fun insertAssets(assets: List<Asset>) = error("unused")
    }

    private fun asset() =
        Asset(
            innerCode = "600519",
            code = "600519",
            name = "贵州茅台",
            pinYin = "gzmt",
            id = "600519",
            jys = "",
            classify = "",
            marketType = "",
            typeName = "",
            securityType = "",
            market = 1,
            typeUS = "",
            quoteId = "1.600519",
            unifiedCode = "sh600519",
        )
}
