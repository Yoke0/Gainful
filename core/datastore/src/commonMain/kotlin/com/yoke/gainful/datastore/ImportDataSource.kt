package com.yoke.gainful.datastore

import androidx.datastore.core.DataStore
import com.yoke.gainful.model.LastImportSummary
import com.yoke.gainful.proto.GainfulDataProto
import com.yoke.gainful.proto.ImportStateProto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ImportDataSource(
    private val dataStore: DataStore<GainfulDataProto>,
) {
    val lastImport: Flow<LastImportSummary> =
        dataStore.data.map { data ->
            val state = data.import_state ?: ImportStateProto()
            LastImportSummary(
                at = state.last_import_at,
                fileName = state.last_import_file_name,
                imported = state.last_import_count,
                skipped = state.last_import_skipped,
            )
        }

    suspend fun setLastImport(summary: LastImportSummary) {
        dataStore.updateData { data ->
            val state = data.import_state ?: ImportStateProto()
            data.copy(
                import_state =
                    state.copy(
                        last_import_at = summary.at,
                        last_import_file_name = summary.fileName,
                        last_import_count = summary.imported,
                        last_import_skipped = summary.skipped,
                    ),
            )
        }
    }

    suspend fun clear() {
        dataStore.updateData { data ->
            data.copy(import_state = ImportStateProto())
        }
    }
}
