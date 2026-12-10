package com.yoke.gainful.data.repository

import com.yoke.gainful.datastore.ImportDataSource
import com.yoke.gainful.model.LastImportSummary
import kotlinx.coroutines.flow.Flow

class OfflineImportRepository(
    private val dataSource: ImportDataSource,
) : ImportRepository {
    override val lastImport: Flow<LastImportSummary> = dataSource.lastImport

    override suspend fun setLastImport(summary: LastImportSummary) {
        dataSource.setLastImport(summary)
    }
}
