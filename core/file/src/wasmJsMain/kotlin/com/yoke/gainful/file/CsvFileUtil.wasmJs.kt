package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.events.Event
import org.w3c.files.Blob
import org.w3c.files.FileReader
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny

@Composable
actual fun rememberCsvFileUtil(accountId: String?): CsvFileUtil = remember { WebCsvFileUtil() }

private class WebCsvFileUtil : CsvFileUtil {
    override fun saveFile(
        fileName: String,
        content: String,
        title: String?,
        onResult: (CsvSaveResult) -> Unit,
    ) {
        try {
            val url = createObjectUrl(csvBlob(content))
            val anchor =
                (document.createElement("a") as HTMLAnchorElement).apply {
                    href = url
                    download = fileName
                }
            document.body?.appendChild(anchor)
            anchor.click()
            anchor.remove()
            window.setTimeout({ revokeObjectUrl(url) }, 1_000)
            onResult(CsvSaveResult.Saved)
        } catch (_: Throwable) {
            onResult(CsvSaveResult.Failed)
        }
    }

    override fun pickFile(onResult: (CsvPickResult) -> Unit) {
        val input =
            (document.createElement("input") as HTMLInputElement).apply {
                type = "file"
                accept = ".csv,text/csv"
                style.display = "none"
            }
        var settled = false

        fun settle(result: CsvPickResult) {
            if (settled) return
            settled = true
            input.remove()
            onResult(result)
        }
        input.onchange = {
            val file = input.files?.item(0)
            input.remove()
            if (file == null) {
                settle(CsvPickResult.Cancelled)
            } else {
                val reader = FileReader()
                reader.onload = {
                    val content = readTextResult(reader)
                    settle(
                        if (content == null) {
                            CsvPickResult.Failed
                        } else {
                            CsvPickResult.Success(content, file.name)
                        },
                    )
                    Unit
                }
                reader.onerror = {
                    settle(CsvPickResult.Failed)
                    Unit
                }
                reader.readAsText(file, "UTF-8")
            }
            Unit
        }
        input.addEventListener(
            "cancel",
            { _: Event -> settle(CsvPickResult.Cancelled) },
        )
        document.body?.appendChild(input)
        input.click()
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun csvBlob(content: String): Blob =
    js("new Blob([content], { type: 'text/csv;charset=utf-8' })")

@OptIn(ExperimentalWasmJsInterop::class)
private fun createObjectUrl(blob: Blob): String = js("URL.createObjectURL(blob)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun revokeObjectUrl(url: String): JsAny? = js("URL.revokeObjectURL(url)")

@OptIn(ExperimentalWasmJsInterop::class)
private fun readTextResult(reader: FileReader): String = js("reader.result")
