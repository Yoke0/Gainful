package com.yoke.gainful.data.di

import com.yoke.gainful.data.account.ActiveTransactionSyncDataSource
import com.yoke.gainful.datastore.TransactionSyncDataSource
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertIs

class DataModuleTest {
    @Test
    fun transactionSyncDataSourceUsesTheActiveAccountScope() {
        val app = koinApplication { modules(dataModule) }
        try {
            assertIs<ActiveTransactionSyncDataSource>(app.koin.get<TransactionSyncDataSource>())
        } finally {
            app.close()
        }
    }
}
