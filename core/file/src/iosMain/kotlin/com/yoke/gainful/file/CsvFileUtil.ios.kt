@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.yoke.gainful.file

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeCommaSeparatedText
import platform.UniformTypeIdentifiers.UTTypeUTF8PlainText
import platform.darwin.NSObject

@Composable
actual fun rememberCsvFileUtil(accountId: String?): CsvFileUtil {
    val viewController = LocalUIViewController.current
    return remember(viewController, accountId) { IosFileUtil(viewController, accountId) }
}

private class IosFileUtil(
    private val viewController: UIViewController,
    private val accountId: String?,
) : CsvFileUtil {
    override fun saveFile(
        fileName: String,
        content: String,
        title: String?,
        onResult: (CsvSaveResult) -> Unit,
    ) {
        val tempDir = accountTempDirectory(accountId)
        val filePath = "$tempDir/$fileName"
        val nsString = NSString.create(string = content)
        val success =
            nsString.writeToFile(
                path = filePath,
                atomically = true,
                encoding = NSUTF8StringEncoding,
                error = null,
            )
        if (!success) {
            onResult(CsvSaveResult.Failed)
            return
        }

        val fileUrl = NSURL.fileURLWithPath(filePath)
        val activityVC =
            UIActivityViewController(
                activityItems = listOf(fileUrl),
                applicationActivities = null,
            )
        activityVC.completionWithItemsHandler = { _, completed, _, _ ->
            // The settings success sheet must not present until the native share sheet is gone.
            activityVC.dismissViewControllerAnimated(true) {
                NSFileManager.defaultManager.removeItemAtPath(filePath, error = null)
                onResult(if (completed) CsvSaveResult.Saved else CsvSaveResult.Cancelled)
            }
        }
        viewController.presentViewController(activityVC, animated = true, completion = null)
    }

    private fun accountTempDirectory(accountId: String?): String {
        val base = NSTemporaryDirectory()
        val safeAccountId =
            accountId?.takeIf { id ->
                id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
            }
        if (safeAccountId == null) return base
        val directory = "$base/accounts/$safeAccountId"
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = directory,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        return directory
    }

    override fun pickFile(onResult: (CsvPickResult) -> Unit) {
        val contentTypes = listOf(UTTypeCommaSeparatedText, UTTypeUTF8PlainText)
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = contentTypes, asCopy = true)
        val delegate =
            object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    val url =
                        didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: run {
                            onResult(CsvPickResult.Cancelled)
                            return
                        }
                    val filePath =
                        url.path ?: run {
                            onResult(CsvPickResult.Failed)
                            return
                        }
                    val fileManager = NSFileManager.defaultManager
                    val data = fileManager.contentsAtPath(filePath)
                    if (data == null) {
                        onResult(CsvPickResult.Failed)
                        return
                    }
                    val content = NSString.create(data = data, encoding = NSUTF8StringEncoding).toString()
                    val fileName = url.lastPathComponent ?: "trades.csv"
                    onResult(CsvPickResult.Success(content, fileName))
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    onResult(CsvPickResult.Cancelled)
                }
            }
        picker.delegate = delegate
        viewController.presentViewController(picker, animated = true, completion = null)
    }
}
