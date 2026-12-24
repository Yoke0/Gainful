package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.AccountImportDataSource
import com.yoke.gainful.model.LastImportSummary
import kotlinx.coroutines.flow.Flow

class OfflineAccountImportRepository(
    private val dataSource: AccountImportDataSource,
) : ImportRepository {
    override val lastImport: Flow<LastImportSummary> = dataSource.lastImport

    override suspend fun setLastImport(summary: LastImportSummary) {
        dataSource.setLastImport(summary)
    }
}
