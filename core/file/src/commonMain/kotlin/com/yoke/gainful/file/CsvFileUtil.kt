package com.yoke.gainful.file

import androidx.compose.runtime.Composable

sealed interface CsvSaveResult {
    data object Saved : CsvSaveResult

    data object Cancelled : CsvSaveResult

    data object Failed : CsvSaveResult
}

sealed interface CsvPickResult {
    data class Success(val content: String, val fileName: String) : CsvPickResult

    data object Cancelled : CsvPickResult

    data object Failed : CsvPickResult
}

@Composable
expect fun rememberCsvFileUtil(accountId: String? = null): CsvFileUtil

interface CsvFileUtil {
    fun saveFile(
        fileName: String,
        content: String,
        title: String? = null,
        onResult: (CsvSaveResult) -> Unit,
    )

    fun pickFile(onResult: (CsvPickResult) -> Unit)
}
