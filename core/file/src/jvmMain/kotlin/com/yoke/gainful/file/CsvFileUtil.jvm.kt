package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import gainful.core.file.generated.resources.Res
import gainful.core.file.generated.resources.csv_pick_title
import gainful.core.file.generated.resources.csv_save_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.awt.FileDialog
import java.io.File

@Composable
actual fun rememberCsvFileUtil(accountId: String?): CsvFileUtil {
    val saveTitle = stringResource(Res.string.csv_save_title)
    val pickTitle = stringResource(Res.string.csv_pick_title)
    val scope = rememberCoroutineScope()
    return remember(saveTitle, pickTitle, scope) {
        DesktopFileUtil(saveTitle, pickTitle, scope)
    }
}

private class DesktopFileUtil(
    private val defaultSaveTitle: String,
    private val pickTitle: String,
    private val scope: CoroutineScope,
) : CsvFileUtil {
    private var dialogOpen = false

    override fun saveFile(
        fileName: String,
        content: String,
        title: String?,
        onResult: (CsvSaveResult) -> Unit,
    ) {
        if (dialogOpen) return
        dialogOpen = true
        scope.launch {
            try {
                val result =
                    try {
                        val dialog = createFileDialog(title ?: defaultSaveTitle, FileDialog.SAVE)
                        dialog.file = fileName
                        dialog.setExtensionFilter(CSV_SAVE_EXTENSIONS)
                        dialog.isVisible = true
                        val selectedFile = dialog.selectedFile()
                        if (selectedFile == null) {
                            CsvSaveResult.Cancelled
                        } else {
                            val target =
                                selectedFile.parentFile?.let { File(it, csvFileName(selectedFile.name)) }
                                    ?: File(csvFileName(selectedFile.name))
                            withContext(Dispatchers.IO) {
                                try {
                                    target.writeText(content)
                                    CsvSaveResult.Saved
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    CsvSaveResult.Failed
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        CsvSaveResult.Failed
                    }
                onResult(result)
            } finally {
                dialogOpen = false
            }
        }
    }

    override fun pickFile(onResult: (CsvPickResult) -> Unit) {
        if (dialogOpen) return
        dialogOpen = true
        scope.launch {
            try {
                val result =
                    try {
                        val dialog = createFileDialog(pickTitle, FileDialog.LOAD)
                        dialog.setExtensionFilter(CSV_EXTENSIONS)
                        dialog.isVisible = true
                        val selectedFile = dialog.selectedFile()
                        if (selectedFile == null) {
                            CsvPickResult.Cancelled
                        } else {
                            withContext(Dispatchers.IO) {
                                if (!selectedFile.isFile) {
                                    CsvPickResult.Failed
                                } else {
                                    try {
                                        CsvPickResult.Success(selectedFile.readText(), selectedFile.name)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        CsvPickResult.Failed
                                    }
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        CsvPickResult.Failed
                    }
                onResult(result)
            } finally {
                dialogOpen = false
            }
        }
    }
}
