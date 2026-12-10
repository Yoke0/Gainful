package com.yoke.gainful.data.repository

import com.yoke.gainful.model.LastImportSummary
import kotlinx.coroutines.flow.Flow

interface ImportRepository {
    val lastImport: Flow<LastImportSummary>

    suspend fun setLastImport(summary: LastImportSummary)
}
