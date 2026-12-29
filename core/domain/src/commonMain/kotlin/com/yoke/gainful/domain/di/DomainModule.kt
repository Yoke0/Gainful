package com.yoke.gainful.domain.di

import com.yoke.gainful.data.repository.AuthRepository
import com.yoke.gainful.data.repository.SyncRequestSink
import com.yoke.gainful.data.repository.TransactionWriteCoordinator
import com.yoke.gainful.domain.usecase.asset.InsertAssetUseCase
import com.yoke.gainful.domain.usecase.asset.SearchAssetsUseCase
import com.yoke.gainful.domain.usecase.dashboard.ComputePnlUseCase
import com.yoke.gainful.domain.usecase.dashboard.GetPnlDataUseCase
import com.yoke.gainful.domain.usecase.holding.GetClosedPositionsUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsDisplayUseCase
import com.yoke.gainful.domain.usecase.holding.GetHoldingsUseCase
import com.yoke.gainful.domain.usecase.holding.GetStockDetailUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureKLinesUseCase
import com.yoke.gainful.domain.usecase.quote.EnsureQuotesUseCase
import com.yoke.gainful.domain.usecase.quote.GetQuoteUniverseUseCase
import com.yoke.gainful.domain.usecase.transaction.AddTransactionUseCase
import com.yoke.gainful.domain.usecase.transaction.DeleteTransactionUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsByAssetUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsOnceUseCase
import com.yoke.gainful.domain.usecase.transaction.GetTransactionsWithAssetsUseCase
import com.yoke.gainful.domain.usecase.watchlist.AddToWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.GetWatchlistEntryCountUseCase
import com.yoke.gainful.domain.usecase.watchlist.GetWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.RemoveFromWatchlistUseCase
import com.yoke.gainful.domain.usecase.watchlist.ReorderWatchlistUseCase
import org.koin.dsl.module

val domainModule =
    module {
        factory {
            ComputePnlUseCase(
                transactionRepository = get(),
                kLineCacheRepository = get(),
                pnlCacheRepository = get(),
                accountDataGeneration = { get<AuthRepository>().accountDataGeneration },
            )
        }
        factory { GetPnlDataUseCase(get(), get()) }
        factory { GetHoldingsUseCase(get()) }
        factory { GetHoldingsDisplayUseCase(get(), get(), get(), get()) }
        factory { GetClosedPositionsUseCase(get(), get(), get(), get()) }
        factory { GetStockDetailUseCase(get(), get(), get(), get(), get()) }
        single { EnsureQuotesUseCase(get(), get()) }
        factory { GetQuoteUniverseUseCase(get(), get(), get()) }
        factory { EnsureKLinesUseCase(get(), get()) }
        factory { GetWatchlistUseCase(get(), get(), get(), get(), get()) }
        factory { GetWatchlistEntryCountUseCase(get()) }
        factory { AddToWatchlistUseCase(get(), get()) }
        factory { RemoveFromWatchlistUseCase(get()) }
        factory { ReorderWatchlistUseCase(get()) }
        factory { GetTransactionsUseCase(get()) }
        factory { GetTransactionsByAssetUseCase(get()) }
        factory { GetTransactionsWithAssetsUseCase(get(), get()) }
        factory { GetTransactionsWithAssetsOnceUseCase(get(), get()) }
        factory { SearchAssetsUseCase(get()) }
        factory { InsertAssetUseCase(get()) }
        factory {
            AddTransactionUseCase(
                transactionRepository = get(),
                syncQueueRepository = get(),
                transactionSyncRepository = get(),
                authRepository = get(),
                writeCoordinator = get<TransactionWriteCoordinator>(),
                syncRequests = get<SyncRequestSink>(),
            )
        }
        factory {
            DeleteTransactionUseCase(
                transactionRepository = get(),
                syncQueueRepository = get(),
                transactionSyncRepository = get(),
                authRepository = get(),
                writeCoordinator = get<TransactionWriteCoordinator>(),
                syncRequests = get<SyncRequestSink>(),
            )
        }
    }
