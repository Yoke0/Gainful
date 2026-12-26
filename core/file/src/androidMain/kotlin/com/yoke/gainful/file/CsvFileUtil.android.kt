package com.yoke.gainful.file

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberCsvFileUtil(accountId: String?): CsvFileUtil {
    val context = LocalContext.current

    var saveContent by remember { mutableStateOf<String?>(null) }
    var saveCallback by remember { mutableStateOf<((CsvSaveResult) -> Unit)?>(null) }
    var pickCallback by remember { mutableStateOf<((CsvPickResult) -> Unit)?>(null) }

    val saveLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri: Uri? ->
            val result =
                if (uri != null) {
                    try {
                        val content = saveContent ?: error("Missing CSV content")
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { os ->
                            os.write(content.toByteArray(Charsets.UTF_8))
                        }
                        CsvSaveResult.Saved
                    } catch (_: Exception) {
                        CsvSaveResult.Failed
                    }
                } else {
                    CsvSaveResult.Cancelled
                }
            saveCallback?.invoke(result)
            saveContent = null
            saveCallback = null
        }

    val pickLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            val result =
                if (uri != null) {
                    try {
                        val content =
                            checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                                input.bufferedReader().readText()
                            }
                        val fileName = displayName(context, uri) ?: "trades.csv"
                        CsvPickResult.Success(content, fileName)
                    } catch (_: Exception) {
                        CsvPickResult.Failed
                    }
                } else {
                    CsvPickResult.Cancelled
                }
            pickCallback?.invoke(result)
            pickCallback = null
        }

    return remember {
        object : CsvFileUtil {
            override fun saveFile(
                fileName: String,
                content: String,
                title: String?,
                onResult: (CsvSaveResult) -> Unit,
            ) {
                saveContent = content
                saveCallback = onResult
                saveLauncher.launch(fileName)
            }

            override fun pickFile(onResult: (CsvPickResult) -> Unit) {
                pickCallback = onResult
                pickLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*"))
            }
        }
    }
}

private fun displayName(
    context: Context,
    uri: Uri,
): String? {
    context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) {
                return cursor.getString(index)
            }
        }
    return uri.lastPathSegment
}
